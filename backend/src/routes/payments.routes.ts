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
import { BadRequestError, UnauthorizedError } from '../utils/errors.js';
import { verifyPaymentSchema } from '../validators/ledger.validators.js';

export function createPaymentsRouter(params: {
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

  const paymentLimiter = createSecurityRateLimiter({
    name: 'payments',
    windowMs: 60_000,
    maxRequests: 60,
    securityRepo,
  });

  router.get('/', authRequired, paymentLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const statusParam = typeof req.query.status === 'string' ? req.query.status : undefined;
      const validStatus =
        statusParam === 'pending' || statusParam === 'approved' || statusParam === 'rejected'
          ? statusParam
          : undefined;

      if (req.query.scope === 'all' && req.auth.role === 'admin') {
        const rawClearance = req.headers['x-admin-security-token'];
        const token = (Array.isArray(rawClearance) ? rawClearance[0] : rawClearance)?.trim();
        if (token) {
          masterSecurityService.verifyAdminClearanceToken(token, req.auth.userId);
          const payments = ledgerRepo.listPayments({ status: validStatus });
          res.status(200).json({ success: true, data: { payments } });
          return;
        }
      }

      const payments = ledgerRepo.listPayments({
        userId: req.auth.userId,
        status: validStatus,
      });
      res.status(200).json({ success: true, data: { payments } });
    } catch (err) {
      next(err);
    }
  });

  // Admin-only with 100-char rotating master password clearance
  router.get(
    '/pending',
    authRequired,
    adminOnly,
    clearanceRequired,
    paymentLimiter,
    (_req: Request, res: Response) => {
      const payments = ledgerRepo.listPayments({ status: 'pending' });
      res.status(200).json({ success: true, data: { payments } });
    }
  );

  // Admin-only with 100-char rotating master password clearance
  router.post(
    '/:receiptId/verify',
    authRequired,
    adminOnly,
    clearanceRequired,
    paymentLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        const receiptId = Number(req.params.receiptId);
        if (!Number.isInteger(receiptId) || receiptId <= 0) {
          throw new BadRequestError('Valid numeric payment receiptId parameter is required.');
        }

        const parsed = verifyPaymentSchema.safeParse(req.body);
        if (!parsed.success) {
          throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
        }

        const outcome = ledgerRepo.verifyPaymentAtomically({
          receiptId,
          adminUserId: req.auth.userId,
          decision: parsed.data.decision,
          rejectionReason: parsed.data.rejectionReason,
        });

        securityRepo.recordSecurityEvent({
          eventType:
            parsed.data.decision === 'approve' ? 'PAYMENT_VERIFIED_APPROVED' : 'PAYMENT_VERIFIED_REJECTED',
          severity: 'INFO',
          userId: req.auth.userId,
          memberId: req.auth.memberId,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
          details: `Admin ${req.auth.memberId} ${outcome.status} receipt #${outcome.receiptId} (${outcome.amountKobo} kobo).`,
        });

        res.status(200).json({
          success: true,
          message:
            outcome.status === 'approved'
              ? 'Payment approved and member wallet credited atomically.'
              : 'Payment rejected. Member wallet remains untouched.',
          data: outcome,
        });
      } catch (err) {
        next(err);
      }
    }
  );

  return router;
}
