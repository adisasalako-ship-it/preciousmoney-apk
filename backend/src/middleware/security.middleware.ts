import type { NextFunction, Request, Response } from 'express';
import { BetterSqliteSecurityRepository } from '../repositories/security.repository.js';
import {
  MasterSecurityService,
  type AdminClearanceClaims,
} from '../services/masterSecurity.service.js';
import {
  AdminClearanceRequiredError,
  ForbiddenError,
  HttpsRequiredError,
  TooManyRequestsError,
  UnauthorizedError,
} from '../utils/errors.js';

declare global {
  namespace Express {
    interface Request {
      adminClearance?: AdminClearanceClaims;
    }
  }
}

export function getClientIp(req: Request): string {
  const forwarded = req.headers['x-forwarded-for'];
  if (typeof forwarded === 'string' && forwarded.trim().length > 0) {
    return forwarded.split(',')[0]!.trim();
  }
  return req.ip || req.socket.remoteAddress || 'unknown';
}

export function getUserAgent(req: Request): string {
  const ua = req.headers['user-agent'];
  return typeof ua === 'string' && ua.trim().length > 0 ? ua : 'unknown';
}

export function requireHttps(
  strictHttps: boolean,
  securityRepo?: BetterSqliteSecurityRepository
) {
  return (req: Request, _res: Response, next: NextFunction): void => {
    if (!strictHttps) {
      next();
      return;
    }
    const protoHeader = String(req.headers['x-forwarded-proto'] ?? '')
      .split(',')[0]!
      .trim()
      .toLowerCase();
    const isHttps = req.secure || protoHeader === 'https';

    if (!isHttps) {
      securityRepo?.recordSecurityEvent({
        eventType: 'INSECURE_HTTP_BLOCKED',
        severity: 'HIGH',
        userId: req.auth?.userId ?? null,
        memberId: req.auth?.memberId ?? null,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: `Rejected insecure ${req.method} HTTP request; HTTPS is strictly required.`,
      });
      next(new HttpsRequiredError());
      return;
    }

    next();
  };
}

interface BucketEntry {
  count: number;
  resetAtMs: number;
}

export interface RateLimiterOptions {
  name: string;
  windowMs: number;
  maxRequests: number;
  securityRepo?: BetterSqliteSecurityRepository;
  nowFn?: () => number;
}

export function createSecurityRateLimiter(options: RateLimiterOptions) {
  const buckets = new Map<string, BucketEntry>();
  const now = options.nowFn ?? (() => Date.now());

  return (req: Request, res: Response, next: NextFunction): void => {
    const nowMs = now();
    if (buckets.size > 5000) {
      for (const [key, entry] of buckets.entries()) {
        if (nowMs >= entry.resetAtMs) {
          buckets.delete(key);
        }
      }
    }

    const ip = getClientIp(req);
    const userPart = req.auth ? `u:${req.auth.userId}` : 'anon';
    const key = `${options.name}:${ip}:${userPart}`;

    let bucket = buckets.get(key);
    if (!bucket || nowMs >= bucket.resetAtMs) {
      bucket = {
        count: 0,
        resetAtMs: nowMs + options.windowMs,
      };
      buckets.set(key, bucket);
    }

    bucket.count += 1;
    const remaining = Math.max(0, options.maxRequests - bucket.count);
    const retryAfterSeconds = Math.max(1, Math.ceil((bucket.resetAtMs - nowMs) / 1000));

    res.setHeader('X-RateLimit-Limit', String(options.maxRequests));
    res.setHeader('X-RateLimit-Remaining', String(remaining));

    if (bucket.count > options.maxRequests) {
      res.setHeader('Retry-After', String(retryAfterSeconds));
      options.securityRepo?.recordSecurityEvent({
        eventType: 'RATE_LIMIT_EXCEEDED',
        severity: 'HIGH',
        userId: req.auth?.userId ?? null,
        memberId: req.auth?.memberId ?? null,
        ipAddress: ip,
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: `Rate limit '${options.name}' exceeded (${bucket.count}/${options.maxRequests} within ${Math.round(options.windowMs / 1000)}s).`,
      });
      next(
        new TooManyRequestsError(
          `Rate limit exceeded. Try again in ${retryAfterSeconds} second(s).`,
          retryAfterSeconds
        )
      );
      return;
    }

    next();
  };
}

export function requireAdminSecurityClearance(
  masterSecurityService: MasterSecurityService,
  securityRepo: BetterSqliteSecurityRepository
) {
  return (req: Request, _res: Response, next: NextFunction): void => {
    if (!req.auth) {
      next(new UnauthorizedError());
      return;
    }
    if (req.auth.role !== 'admin') {
      securityRepo.recordSecurityEvent({
        eventType: 'UNAUTHORIZED_ADMIN_ENDPOINT_ACCESS',
        severity: 'CRITICAL',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: `Non-admin user (${req.auth.role}) attempted access to protected admin endpoint.`,
      });
      next(new ForbiddenError('Administrator privileges required.'));
      return;
    }

    const rawHeader = req.headers['x-admin-security-token'];
    const clearanceToken = Array.isArray(rawHeader) ? rawHeader[0] : rawHeader;
    if (!clearanceToken || !clearanceToken.trim()) {
      securityRepo.recordSecurityEvent({
        eventType: 'ADMIN_CLEARANCE_MISSING',
        severity: 'HIGH',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: 'Admin endpoint accessed without verified X-Admin-Security-Token clearance.',
      });
      next(new AdminClearanceRequiredError());
      return;
    }

    try {
      const verified = masterSecurityService.verifyAdminClearanceToken(
        clearanceToken.trim(),
        req.auth.userId
      );
      req.adminClearance = verified.claims;
      next();
    } catch (err) {
      securityRepo.recordSecurityEvent({
        eventType: 'ADMIN_CLEARANCE_INVALID',
        severity: 'HIGH',
        userId: req.auth.userId,
        memberId: req.auth.memberId,
        ipAddress: getClientIp(req),
        userAgent: getUserAgent(req),
        route: req.originalUrl || req.path,
        details: `Rejected invalid/expired Admin Security Clearance token on ${req.originalUrl || req.path}.`,
      });
      next(err);
    }
  };
}
