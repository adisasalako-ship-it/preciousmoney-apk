import type { NextFunction, Request, Response } from 'express';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import { AuthService, type AuthTokenClaims } from '../services/auth.service.js';
import { ForbiddenError, UnauthorizedError } from '../utils/errors.js';
import { getClientIp, getUserAgent } from './security.middleware.js';

declare global {
  namespace Express {
    interface Request {
      auth?: AuthTokenClaims;
    }
  }
}

export function extractBearerToken(req: Request): string | null {
  const header = req.headers.authorization;
  if (!header) return null;
  const [scheme, token] = header.split(' ');
  if (!scheme || scheme.toLowerCase() !== 'bearer' || !token) {
    return null;
  }
  return token.trim();
}

export function requireAuth(authService: AuthService) {
  return (req: Request, _res: Response, next: NextFunction): void => {
    try {
      const token = extractBearerToken(req);
      if (!token) {
        throw new UnauthorizedError('Missing or malformed Authorization Bearer token.');
      }

      const claims = authService.verifyAuthToken(token);
      if (authService.isTokenRevoked(claims.jti)) {
        throw new UnauthorizedError('Session has been logged out. Please sign in again.');
      }

      // Ensure account still exists and remains active
      authService.getAuthenticatedProfile(claims.userId);

      req.auth = claims;
      next();
    } catch (err) {
      next(err);
    }
  };
}

export function requireRole(
  ...args: Array<'member' | 'admin' | BetterSqliteSecurityRepository>
) {
  const securityRepo = args.find(
    (item): item is BetterSqliteSecurityRepository => item instanceof BetterSqliteSecurityRepository
  );
  const allowedRoles = args.filter(
    (item): item is 'member' | 'admin' => item === 'member' || item === 'admin'
  );

  return (req: Request, _res: Response, next: NextFunction): void => {
    if (!req.auth) {
      next(new UnauthorizedError());
      return;
    }
    if (!allowedRoles.includes(req.auth.role)) {
      securityRepo?.recordSecurityEvent({
        eventType: 'UNAUTHORIZED_ROLE_ACCESS',
        severity: 'CRITICAL',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: `Role '${req.auth.role}' attempted unauthorized access to admin-protected route.`,
      });
      next(new ForbiddenError('Insufficient role privileges for this endpoint.'));
      return;
    }
    next();
  };
}
