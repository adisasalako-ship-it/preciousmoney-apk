import { Router, type NextFunction, type Request, type Response } from 'express';
import { requireAuth } from '../middleware/auth.middleware.js';
import {
  createSecurityRateLimiter,
  getClientIp,
  getUserAgent,
} from '../middleware/security.middleware.js';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import { AuthService } from '../services/auth.service.js';
import { MasterSecurityService } from '../services/masterSecurity.service.js';
import { BadRequestError, ForbiddenError, LockedError, UnauthorizedError } from '../utils/errors.js';
import {
  loginSchema,
  registerSchema,
  resendVerificationSchema,
  verifyEmailSchema,
} from '../validators/auth.validators.js';
import { adminLoginSchema, firebaseVerifySchema } from '../validators/ledger.validators.js';

export function createAuthRouter(
  authService: AuthService,
  securityRepo?: BetterSqliteSecurityRepository,
  masterSecurityService?: MasterSecurityService
): Router {
  const router = Router();

  const authRateLimiter = createSecurityRateLimiter({
    name: 'auth_endpoints',
    windowMs: 60_000,
    maxRequests: 25,
    securityRepo,
  });

  router.post('/register', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = registerSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const pending = await authService.registerMember(parsed.data);
      securityRepo?.recordSecurityEvent({
        eventType: 'MEMBER_REGISTERED',
        severity: 'INFO',
        memberId: pending.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl,
        details: `Registered new member ${pending.memberId} (${pending.email}).`,
      });
      res.status(201).json({
        success: true,
        message: `Account created. Enter the 7-digit verification code sent to ${pending.email}.`,
        data: pending,
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/verify-email', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = verifyEmailSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const session = await authService.verifyEmail(parsed.data);
      res.status(200).json({
        success: true,
        message: 'Email verified successfully.',
        data: session,
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/resend-verification', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = resendVerificationSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const result = await authService.resendVerificationCode(parsed.data);
      res.status(200).json({
        success: true,
        message: `A fresh 7-digit verification code was sent to ${result.email}.`,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/login', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = loginSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const ip = getClientIp(req);
      const ua = getUserAgent(req);
      const cleanId = parsed.data.identifier.trim().toLowerCase();
      const scopeKey = `login:${ip}:${cleanId}`;
      const nowMs = Date.now();

      if (securityRepo) {
        const lock = securityRepo.getLockoutStatus(scopeKey);
        if (lock?.blockedUntilMs && nowMs < lock.blockedUntilMs) {
          const retryAfter = Math.max(1, Math.ceil((lock.blockedUntilMs - nowMs) / 1000));
          securityRepo.recordSecurityEvent({
            eventType: 'LOGIN_LOCKED_BLOCKED',
            severity: 'CRITICAL',
            ipAddress: ip,
            userAgent: ua,
            route: req.originalUrl,
            details: `Blocked login attempt for '${cleanId}' during active temporary lockout (${retryAfter}s remaining).`,
          });
          throw new LockedError(
            `Too many failed sign-in attempts. Try again in ${retryAfter} second(s).`,
            retryAfter,
            lock.blockedUntilMs
          );
        }
      }

      try {
        const session = await authService.login(parsed.data);
        securityRepo?.clearLockout(scopeKey);
        securityRepo?.recordSecurityEvent({
          eventType: 'LOGIN_SUCCESS',
          severity: 'INFO',
          userId: session.user.id,
          memberId: session.user.memberId,
          ipAddress: ip,
          userAgent: ua,
          route: req.originalUrl,
          details: `Authenticated ${session.user.role} (${session.user.memberId}).`,
        });

        res.status(200).json({
          success: true,
          message: 'Login successful.',
          data: session,
        });
      } catch (loginErr) {
        if (loginErr instanceof UnauthorizedError && securityRepo) {
          const updated = securityRepo.recordFailedAttempt({
            scopeKey,
            nowMs,
            failureWindowMs: 5 * 60 * 1000,
            maxAttempts: 6,
            baseLockoutMs: 5 * 60 * 1000,
          });
          if (updated.blockedUntilMs && nowMs < updated.blockedUntilMs) {
            const retryAfter = Math.max(1, Math.ceil((updated.blockedUntilMs - nowMs) / 1000));
            securityRepo.recordSecurityEvent({
              eventType: 'LOGIN_LOCKOUT_TRIGGERED',
              severity: 'CRITICAL',
              ipAddress: ip,
              userAgent: ua,
              route: req.originalUrl,
              details: `Triggered temporary ${retryAfter}s login lockout for '${cleanId}'.`,
            });
            throw new LockedError(
              `Too many failed sign-in attempts. Temporarily blocked for ${retryAfter} second(s).`,
              retryAfter,
              updated.blockedUntilMs
            );
          }
          securityRepo.recordSecurityEvent({
            eventType: 'LOGIN_FAILED',
            severity: 'WARNING',
            ipAddress: ip,
            userAgent: ua,
            route: req.originalUrl,
            details: `Failed sign-in attempt for '${cleanId}' (${updated.failedAttempts}/6).`,
          });
        }
        throw loginErr;
      }
    } catch (err) {
      next(err);
    }
  });

  router.post('/logout', requireAuth(authService), (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) {
        throw new UnauthorizedError();
      }
      authService.logout(req.auth);
      masterSecurityService?.revokeAllUserClearances(req.auth.userId, 'USER_LOGOUT');
      securityRepo?.recordSecurityEvent({
        eventType: 'SESSION_LOGOUT',
        severity: 'INFO',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl,
        details: `Revoked session token and elevated admin clearance on logout.`,
      });
      res.status(200).json({
        success: true,
        message: 'Logged out successfully. Token revoked.',
      });
    } catch (err) {
      next(err);
    }
  });

  router.get('/me', requireAuth(authService), (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) {
        throw new UnauthorizedError();
      }
      const user = authService.getAuthenticatedProfile(req.auth.userId);
      res.status(200).json({
        success: true,
        data: { user },
      });
    } catch (err) {
      next(err);
    }
  });

  // 1. User authentication verification (Bearer JWT and/or Firebase Auth ID token)
  router.get('/verify', requireAuth(authService), (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) {
        throw new UnauthorizedError();
      }
      const user = authService.getAuthenticatedProfile(req.auth.userId);
      res.status(200).json({
        success: true,
        data: {
          authenticated: true,
          claims: {
            userId: req.auth.userId,
            memberId: req.auth.memberId,
            role: req.auth.role,
            exp: req.auth.exp,
          },
          user,
        },
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/verify', requireAuth(authService), async (req: Request, res: Response, next: NextFunction) => {
    try {
      if (!req.auth) {
        throw new UnauthorizedError();
      }
      const user = authService.getAuthenticatedProfile(req.auth.userId);
      const rawFirebaseToken =
        typeof req.body?.firebaseIdToken === 'string'
          ? req.body.firebaseIdToken
          : typeof req.body?.idToken === 'string'
            ? req.body.idToken
            : null;
      const firebaseIdentity = rawFirebaseToken
        ? await authService.verifyRawFirebaseIdToken(rawFirebaseToken)
        : null;
      if (
        firebaseIdentity &&
        user.firebaseUid &&
        user.firebaseUid !== firebaseIdentity.uid
      ) {
        securityRepo?.recordSecurityEvent({
          eventType: 'FIREBASE_UID_MISMATCH',
          severity: 'CRITICAL',
          userId: req.auth.userId,
          memberId: req.auth.memberId,
          ipAddress: getClientIp(req),
          userAgent: getUserAgent(req),
          route: req.originalUrl,
          details: 'Firebase ID token UID did not match authenticated session account.',
        });
        throw new ForbiddenError('Firebase identity does not match current authenticated account.');
      }
      res.status(200).json({
        success: true,
        data: {
          authenticated: true,
          firebaseVerified: Boolean(firebaseIdentity),
          firebaseUid: firebaseIdentity?.uid ?? user.firebaseUid,
          user,
        },
      });
    } catch (err) {
      next(err);
    }
  });

  router.post('/firebase/verify', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = firebaseVerifySchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const result = await authService.verifyFirebaseTokenSession(parsed.data);
      securityRepo?.recordSecurityEvent({
        eventType: 'FIREBASE_AUTH_VERIFIED',
        severity: 'INFO',
        userId: result.user.id,
        memberId: result.user.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl,
        details: `Verified Firebase Authentication UID ${result.firebase.uid} (${result.user.role}).`,
      });
      res.status(200).json({
        success: true,
        message: 'Firebase Authentication verified successfully.',
        data: result,
      });
    } catch (err) {
      next(err);
    }
  });

  // 2. Dedicated Admin authentication endpoint (password/PIN or Firebase ID token)
  router.post('/admin/login', authRateLimiter, async (req: Request, res: Response, next: NextFunction) => {
    try {
      const parsed = adminLoginSchema.safeParse(req.body);
      if (!parsed.success) {
        throw new BadRequestError('Validation failed.', parsed.error.flatten().fieldErrors);
      }

      const ip = getClientIp(req);
      const ua = getUserAgent(req);
      const cleanId = (parsed.data.identifier ?? 'firebase-admin').trim().toLowerCase();
      const scopeKey = `admin_login:${ip}:${cleanId}`;
      const nowMs = Date.now();

      if (securityRepo) {
        const lock = securityRepo.getLockoutStatus(scopeKey);
        if (lock?.blockedUntilMs && nowMs < lock.blockedUntilMs) {
          const retryAfter = Math.max(1, Math.ceil((lock.blockedUntilMs - nowMs) / 1000));
          securityRepo.recordSecurityEvent({
            eventType: 'ADMIN_LOGIN_LOCKED',
            severity: 'CRITICAL',
            ipAddress: ip,
            userAgent: ua,
            route: req.originalUrl,
            details: `Blocked admin sign-in attempt during lockout (${retryAfter}s remaining).`,
          });
          throw new LockedError(
            `Too many failed admin authentication attempts. Try again in ${retryAfter} second(s).`,
            retryAfter,
            lock.blockedUntilMs
          );
        }
      }

      try {
        const session = await authService.authenticateAdmin(parsed.data);
        securityRepo?.clearLockout(scopeKey);
        securityRepo?.recordSecurityEvent({
          eventType: 'ADMIN_LOGIN_SUCCESS',
          severity: 'INFO',
          userId: session.user.id,
          memberId: session.user.memberId,
          ipAddress: ip,
          userAgent: ua,
          route: req.originalUrl,
          details: `Authenticated administrator ${session.user.memberId}; 100-char rotating clearance required for privileged admin endpoints.`,
        });
        res.status(200).json({
          success: true,
          message: 'Administrator authenticated. Complete rotating master security verification for elevated access.',
          data: {
            ...session,
            requiresMasterSecurityClearance: true,
          },
        });
      } catch (err) {
        if (err instanceof ForbiddenError) {
          securityRepo?.recordSecurityEvent({
            eventType: 'UNAUTHORIZED_ADMIN_LOGIN_ATTEMPT',
            severity: 'CRITICAL',
            ipAddress: ip,
            userAgent: ua,
            route: req.originalUrl,
            details: `Non-admin identity '${cleanId}' attempted administrator authentication.`,
          });
        } else if (err instanceof UnauthorizedError && securityRepo) {
          const updated = securityRepo.recordFailedAttempt({
            scopeKey,
            nowMs,
            failureWindowMs: 5 * 60 * 1000,
            maxAttempts: 5,
            baseLockoutMs: 5 * 60 * 1000,
          });
          if (updated.blockedUntilMs && nowMs < updated.blockedUntilMs) {
            const retryAfter = Math.max(1, Math.ceil((updated.blockedUntilMs - nowMs) / 1000));
            securityRepo.recordSecurityEvent({
              eventType: 'ADMIN_LOGIN_LOCKOUT_TRIGGERED',
              severity: 'CRITICAL',
              ipAddress: ip,
              userAgent: ua,
              route: req.originalUrl,
              details: `Triggered ${retryAfter}s admin login lockout for '${cleanId}'.`,
            });
            throw new LockedError(
              `Too many failed admin authentication attempts. Blocked for ${retryAfter} second(s).`,
              retryAfter,
              updated.blockedUntilMs
            );
          }
        }
        throw err;
      }
    } catch (err) {
      next(err);
    }
  });

  return router;
}
