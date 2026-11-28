import { Router, type NextFunction, type Request, type Response } from 'express';
import { requireAuth } from '../middleware/auth.middleware.js';
import {
  createSecurityRateLimiter,
  getClientIp,
  getUserAgent,
} from '../middleware/security.middleware.js';
import { BetterSqliteLedgerRepository } from '../repositories/ledger.repository.js';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import { AuthService } from '../services/auth.service.js';
import { MasterSecurityService } from '../services/masterSecurity.service.js';
import { BadRequestError, UnauthorizedError } from '../utils/errors.js';
import { createContributionSchema } from '../validators/ledger.validators.js';

export function createContributionsRouter(params: {
  authService: AuthService;
  ledgerRepo: BetterSqliteLedgerRepository;
  securityRepo: BetterSqliteSecurityRepository;
  masterSecurityService: MasterSecurityService;
}): Router {
  const { authService, ledgerRepo, securityRepo, masterSecurityService } = params;
  const router = Router();
  const authRequired = requireAuth(authService);

  const contributionLimiter = createSecurityRateLimiter({
    name: 'contributions',
    windowMs: 60_000,
    maxRequests: 40,
    securityRepo,
  });

  router.get('/programmes', authRequired, (_req: Request, res: Response) => {
    const programmes = ledgerRepo.listProgrammes(false);
    res.status(200).json({ success: true, data: { programmes } });
  });

  router.get('/bank-accounts', authRequired, (_req: Request, res: Response) => {
    const bankAccounts = ledgerRepo.listBankAccounts(true);
    res.status(200).json({ success: true, data: { bankAccounts } });
  });

  router.get('/streak', authRequired, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const streak = ledgerRepo.getMemberStreakSummary(req.auth.userId);
      res.status(200).json({ success: true, data: { streak } });
    } catch (err) {
      next(err);
    }
  });

  router.get('/', authRequired, contributionLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();

      const statusParam = typeof req.query.status === 'string' ? req.query.status : undefined;
      const validStatus =
        statusParam === 'pending' || statusParam === 'approved' || statusParam === 'rejected'
          ? statusParam
          : undefined;
      const scopeAllRequested = req.query.scope === 'all';

      if (scopeAllRequested && req.auth.role === 'admin') {
        const rawClearance = req.headers['x-admin-security-token'];
        const token = (Array.isArray(rawClearance) ? rawClearance[0] : rawClearance)?.trim();
        if (token) {
          masterSecurityService.verifyAdminClearanceToken(token, req.auth.userId);
          const records = ledgerRepo.listContributions({ status: validStatus });
          res.status(200).json({ success: true, data: { contributions: records } });
          return;
        }
      }

      const records = ledgerRepo.listContributions({
        userId: req.auth.userId,
        status: validStatus,
      });
      const streak = ledgerRepo.getMemberStreakSummary(req.auth.userId);
      res.status(200).json({
        success: true,
        data: {
          contributions: records,
          streak,
        },
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/', authRequired, contributionLimiter, (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) throw new UnauthorizedError();
      const parsed = createContributionSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const created = ledgerRepo.createContributionWithPayment({
        userId: req.auth.userId,
        programmeId: parsed.data.programmeId,
        amountKobo: parsed.data.amountKobo,
        contributionDate: parsed.data.contributionDate,
        transferReference: parsed.data.transferReference,
        transferBankName: parsed.data.transferBankName,
        receiptImage: parsed.data.receiptImage,
      });

      securityRepo.recordSecurityEvent({
        eventType: 'CONTRIBUTION_SUBMITTED',
        severity: 'INFO',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl,
        details: `Submitted pending contribution ${created.transaction.transactionReference} (${created.contribution.amountKobo} kobo).`,
      });

      res.status(201).json({
        success: true,
        message: 'Contribution submitted and awaiting administrator payment verification.',
        data: created,
      });
    } catch (err) {
      next(err);
    }
  });

  return router;
}
