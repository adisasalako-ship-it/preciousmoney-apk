import crypto from 'node:crypto';
import { Router, type NextFunction, type Request, type Response } from 'express';
import { requireAuth, requireRole } from '../middleware/auth.middleware.js';
import {
  createSecurityRateLimiter,
  getClientIp,
  getUserAgent,
  requireAdminSecurityClearance,
} from '../middleware/security.middleware.js';
import { BetterSqliteLedgerRepository } from '../repositories/ledger.repository.js';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import { AuthService } from '../services/auth.service.js';
import { MasterSecurityService } from '../services/masterSecurity.service.js';
import { BadRequestError, ForbiddenError, NotFoundError, UnauthorizedError } from '../utils/errors.js';
import { createWithdrawalSchema, transactionDecisionSchema } from '../validators/ledger.validators.js';

export function createTransactionsRouter(params: {
  authService: AuthService;
  ledgerRepo: BetterSqliteLedgerRepository;
  securityRepo: BetterSqliteSecurityRepository;
  masterSecurityService: MasterSecurityService;
}): Router {
  const { authService, ledgerRepo, securityRepo, masterSecurityService } = params;
  const router = Router();
  const authRequired = requireAuth(authService);
  const adminOnly = requireRole('admin', securityRepo);
  const clearanceRequired = requireAdminSecurityClearance(masterSecurityService, securityRepo);

  const txLimiter = createSecurityRateLimiter({
    name: 'transactions',
    windowMs: 60_000,
    maxRequests: 60,
    securityRepo,
  });

  router.get('/summary', authRequired, txLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const summary = ledgerRepo.getTransactionSummary(req.auth.userId);
      res.status(200).json({ success: true, data: { summary } });
    } catch (err) {
      next(err);
    }
  });

  router.get(
    '/admin/all',
    authRequired,
    adminOnly,
    clearanceRequired,
    txLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        const statusParam = typeof req.query.status === 'string' ? req.query.status : undefined;
        const validStatus =
          statusParam === 'pending' || statusParam === 'approved' || statusParam === 'rejected'
            ? statusParam
            : undefined;
        const typeParam = typeof req.query.type === 'string' ? req.query.type : undefined;
        const userIdParam = typeof req.query.userId === 'string' ? Number(req.query.userId) : undefined;
        const transactions = ledgerRepo.listTransactions({
          userId: userIdParam && Number.isInteger(userIdParam) ? userIdParam : undefined,
          type: typeParam,
          status: validStatus,
        });
        const summary = ledgerRepo.getTransactionSummary();
        res.status(200).json({ success: true, data: { transactions, summary } });
      } catch (err) {
        next(err);
      }
    }
  );

  router.get('/', authRequired, txLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const statusParam = typeof req.query.status === 'string' ? req.query.status : undefined;
      const validStatus =
        statusParam === 'pending' || statusParam === 'approved' || statusParam === 'rejected'
          ? statusParam
          : undefined;
      const typeParam = typeof req.query.type === 'string' ? req.query.type : undefined;

      const transactions = ledgerRepo.listTransactions({
        userId: req.auth.userId,
        type: typeParam,
        status: validStatus,
      });
      const summary = ledgerRepo.getTransactionSummary(req.auth.userId);
      res.status(200).json({ success: true, data: { transactions, summary } });
    } catch (err) {
      next(err);
    }
  });

  router.get('/:id', authRequired, txLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const id = Number(req.params.id);
      if (!Number.isInteger(id) || id <= 0) {
        throw new BadRequestError('Valid numeric transaction ID is required.');
      }

      const tx = ledgerRepo.findTransactionById(id);
      if (!tx) {
        throw new NotFoundError('Transaction not found.');
      }
      if (tx.userId !== req.auth.userId) {
        if (req.auth.role === 'admin') {
          const rawClearance = req.headers['x-admin-security-token'];
          const token = (Array.isArray(rawClearance) ? rawClearance[0] : rawClearance)?.trim();
          if (!token) {
            throw new ForbiddenError('Admin clearance required to inspect another member transaction.');
          }
          masterSecurityService.verifyAdminClearanceToken(token, req.auth.userId);
        } else {
          securityRepo.recordSecurityEvent({
            eventType: 'CROSS_USER_TRANSACTION_ACCESS_BLOCKED',
            severity: 'HIGH',
            userId: req.auth.userId,
            memberId: req.auth.memberId,
            ipAddress: getClientIp(req),
            userAgent: getUserAgent(req),
            route: req.originalUrl,
            details: `Member ${req.auth.memberId} attempted to read transaction #${id} belonging to user #${tx.userId}.`,
          });
          throw new ForbiddenError('You can only inspect your own transactions.');
        }
      }

      res.status(200).json({ success: true, data: { transaction: tx } });
    } catch (err) {
      next(err);
    }
  });

  router.post(
    '/withdrawals',
    authRequired,
    txLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        const parsed = createWithdrawalSchema.safeParse(req.body);
        if (!parsed.success) {
          throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
        }

        const payoutReference = `WDR-${crypto.randomBytes(4).toString('hex').toUpperCase()}`;
        const transaction = ledgerRepo.createWithdrawalAtomically({
          userId: req.auth.userId,
          amountKobo: parsed.data.amountKobo,
          payoutReference,
          bankName: parsed.data.destinationBankName,
          accountName: parsed.data.destinationAccountName,
          accountNumber: parsed.data.destinationAccountNumber,
        });

        securityRepo.recordSecurityEvent({
          eventType: 'WITHDRAWAL_REQUESTED',
          severity: 'INFO',
          userId: req.auth.userId,
          memberId: req.auth.memberId,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
          details: `Member ${req.auth.memberId} requested withdrawal ${payoutReference} (${parsed.data.amountKobo} kobo).`,
        });

        res.status(201).json({
          success: true,
          message: 'Withdrawal request recorded and awaiting administrator approval.',
          data: { transaction },
        });
      } catch (err) {
        next(err);
      }
    }
  );

  router.post(
    '/:id/decision',
    authRequired,
    adminOnly,
    clearanceRequired,
    txLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        const transactionId = Number(req.params.id);
        if (!Number.isInteger(transactionId) || transactionId <= 0) {
          throw new BadRequestError('Valid numeric transaction ID is required.');
        }
        const parsed = transactionDecisionSchema.safeParse(req.body);
        if (!parsed.success) {
          throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
        }

        const result = ledgerRepo.decideTransactionAtomically({
          transactionId,
          adminUserId: req.auth.userId,
          decision: parsed.data.decision,
          rejectionReason: parsed.data.rejectionReason,
        });

        securityRepo.recordSecurityEvent({
          eventType:
            parsed.data.decision === 'approve'
              ? 'ADMIN_TRANSACTION_APPROVED'
              : 'ADMIN_TRANSACTION_REJECTED',
          severity: 'INFO',
          userId: req.auth.userId,
          memberId: req.auth.memberId,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
          details: `Admin ${req.auth.memberId} ${result.transaction.status} transaction #${transactionId} (${result.transaction.transactionReference}).`,
        });

        res.status(200).json({
          success: true,
          message: `Transaction ${result.transaction.status}.`,
          data: result,
        });
      } catch (err) {
        next(err);
      }
    }
  );

  return router;
}
