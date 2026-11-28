import { Router, type NextFunction, type Request, type Response } from 'express';
import { z } from 'zod';
import { requireAuth, requireRole } from '../middleware/auth.middleware.js';
import {
  createSecurityRateLimiter,
  getClientIp,
  getUserAgent,
  requireAdminSecurityClearance,
} from '../middleware/security.middleware.js';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import { AuthService } from '../services/auth.service.js';
import { MasterSecurityService } from '../services/masterSecurity.service.js';
import { BadRequestError, UnauthorizedError } from '../utils/errors.js';

const verifyMasterPasswordSchema = z.object({
  masterPassword: z.string().min(1, 'Master password is required.').max(200),
  nonce: z.string().min(16).max(128).optional(),
  timestampMs: z.number().int().positive().optional(),
});

export function createAdminRouter(params: {
  authService: AuthService;
  masterSecurityService: MasterSecurityService;
  securityRepo: BetterSqliteSecurityRepository;
}): Router {
  const { authService, masterSecurityService, securityRepo } = params;
  const router = Router();

  const adminReadLimiter = createSecurityRateLimiter({
    name: 'admin_security_read',
    windowMs: 60_000,
    maxRequests: 40,
    securityRepo,
  });

  const adminVerifyLimiter = createSecurityRateLimiter({
    name: 'admin_master_verify',
    windowMs: 60_000,
    maxRequests: 15,
    securityRepo,
  });

  const adminOpLimiter = createSecurityRateLimiter({
    name: 'admin_operations',
    windowMs: 60_000,
    maxRequests: 60,
    securityRepo,
  });

  const authRequired = requireAuth(authService);
  const adminOnly = requireRole('admin', securityRepo);
  const clearanceRequired = requireAdminSecurityClearance(masterSecurityService, securityRepo);

  // Authorized admin only: retrieve active 100-char rotating master password
  router.get(
    '/security/master-password',
    authRequired,
    adminOnly,
    adminReadLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate, private');
        res.setHeader('Pragma', 'no-cache');
        res.setHeader('Expires', '0');

        const view = masterSecurityService.getCurrentMasterPasswordForAdmin({
          actor: req.auth,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
        });

        res.status(200).json({
          success: true,
          data: view,
        });
      } catch (err) {
        next(err);
      }
    }
  );

  // Authorized admin only: verify 100-char master password to receive elevated clearance session
  router.post(
    '/security/verify-master-password',
    authRequired,
    adminOnly,
    adminVerifyLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        res.setHeader('Cache-Control', 'no-store');

        const parsed = verifyMasterPasswordSchema.safeParse(req.body);
        if (!parsed.success) {
          throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
        }

        const issued = masterSecurityService.verifyMasterPassword({
          actor: req.auth,
          masterPassword: parsed.data.masterPassword,
          nonce: parsed.data.nonce,
          timestampMs: parsed.data.timestampMs,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
        });

        res.status(200).json({
          success: true,
          message: 'Master security password verified. Elevated admin clearance active.',
          data: issued,
        });
      } catch (err) {
        next(err);
      }
    }
  );

  // Authorized admin only: manually force rotation to a new 100-char password
  router.post(
    '/security/rotate',
    authRequired,
    adminOnly,
    adminVerifyLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        res.setHeader('Cache-Control', 'no-store');

        const view = masterSecurityService.forceRotateByAdmin({
          actor: req.auth,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
        });

        res.status(200).json({
          success: true,
          message: 'Rotated to a new 100-character master password.',
          data: view,
        });
      } catch (err) {
        next(err);
      }
    }
  );

  // Check status of current elevated admin clearance token
  router.get(
    '/security/session-status',
    authRequired,
    adminOnly,
    adminReadLimiter,
    (req: Request, res: Response) => {
      const rawHeader = req.headers['x-admin-security-token'];
      const token = (Array.isArray(rawHeader) ? rawHeader[0] : rawHeader)?.trim();
      if (!token || !req.auth) {
        res.status(200).json({
          success: true,
          data: { cleared: false, expiresAtMs: null, remainingSeconds: 0 },
        });
        return;
      }
      try {
        const verified = masterSecurityService.verifyAdminClearanceToken(token, req.auth.userId);
        res.status(200).json({
          success: true,
          data: {
            cleared: true,
            expiresAtMs: verified.expiresAtMs,
            remainingSeconds: verified.remainingSeconds,
          },
        });
      } catch {
        res.status(200).json({
          success: true,
          data: { cleared: false, expiresAtMs: null, remainingSeconds: 0 },
        });
      }
    }
  );

  // Immediately revoke elevated admin clearance session
  router.post(
    '/security/revoke-session',
    authRequired,
    adminOnly,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        const rawHeader = req.headers['x-admin-security-token'];
        const token = (Array.isArray(rawHeader) ? rawHeader[0] : rawHeader)?.trim();
        if (token) {
          try {
            const verified = masterSecurityService.verifyAdminClearanceToken(
              token,
              req.auth.userId
            );
            masterSecurityService.revokeClearanceToken(
              verified.claims.jti,
              req.auth.userId,
              req.auth.memberId,
              getClientIp(req),
              getUserAgent(req),
              req.originalUrl
            );
          } catch {
            masterSecurityService.revokeAllUserClearances(req.auth.userId, 'MANUAL_ADMIN_LOCK');
          }
        } else {
          masterSecurityService.revokeAllUserClearances(req.auth.userId, 'MANUAL_ADMIN_LOCK');
        }
        res.status(200).json({
          success: true,
          message: 'Admin security clearance locked and revoked.',
        });
      } catch (err) {
        next(err);
      }
    }
  );

  // Protected admin pages & sensitive operational endpoints (require verified 100-char clearance!)
  router.get(
    '/security/events',
    authRequired,
    adminOnly,
    clearanceRequired,
    adminOpLimiter,
    (_req: Request, res: Response) => {
      const snapshot = masterSecurityService.listSecurityAuditSnapshot();
      res.status(200).json({
        success: true,
        data: snapshot,
      });
    }
  );

  router.get(
    '/overview',
    authRequired,
    adminOnly,
    clearanceRequired,
    adminOpLimiter,
    (_req: Request, res: Response) => {
      const summary = securityRepo.getAdminDashboardSummary();
      res.status(200).json({
        success: true,
        data: { summary },
      });
    }
  );

  router.get(
    '/audit-logs',
    authRequired,
    adminOnly,
    clearanceRequired,
    adminOpLimiter,
    (_req: Request, res: Response) => {
      const logs = securityRepo.listAdminAuditLogs();
      res.status(200).json({
        success: true,
        data: { logs },
      });
    }
  );

  router.post(
    '/sensitive-action',
    authRequired,
    adminOnly,
    clearanceRequired,
    adminOpLimiter,
    (req: Request, res: Response, next: NextFunction) => {
      try {
        if (!req.auth) throw new UnauthorizedError();
        const actionSchema = z.object({
          action: z.string().trim().min(2).max(80),
          details: z.string().trim().min(2).max(400),
        });
        const parsed = actionSchema.safeParse(req.body);
        if (!parsed.success) {
          throw new BadRequestError('Invalid action payload.', parsed.error.flatten().fieldErrors);
        }

        securityRepo.insertAdminAuditLog(
          req.auth.userId,
          parsed.data.action,
          parsed.data.details
        );
        securityRepo.recordSecurityEvent({
          eventType: 'PROTECTED_ADMIN_ACTION_EXECUTED',
          severity: 'INFO',
          userId: req.auth.userId,
          memberId: req.auth.memberId,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
          details: `Executed cleared admin action '${parsed.data.action}': ${parsed.data.details}`,
        });

        res.status(200).json({
          success: true,
          message: 'Protected admin action executed and audited.',
        });
      } catch (err) {
        next(err);
      }
    }
  );

  return router;
}
