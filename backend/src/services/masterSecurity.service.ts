import crypto from 'node:crypto';
import jwt, { type JwtPayload } from 'jsonwebtoken';
import { env } from '../config/env.js';
import type { AuthTokenClaims } from './auth.service.js';
import {
  BetterSqliteSecurityRepository,
  type LockoutStatus,
  type SecurityEventRecord,
} from '../repositories/security.repository.js';
import {
  BadRequestError,
  ForbiddenError,
  LockedError,
  UnauthorizedError,
} from '../utils/errors.js';

export const MASTER_PASSWORD_LENGTH = 100;
export const DEFAULT_ROTATION_INTERVAL_MS = 10_000;

const UPPER = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
const LOWER = 'abcdefghijklmnopqrstuvwxyz';
const DIGITS = '0123456789';
const SYMBOLS = '!@#$%^&*()-_=+[]{}|;:,.<>?/~';
const MASTER_CHARSET = UPPER + LOWER + DIGITS + SYMBOLS;

interface VolatileMasterSlot {
  rotationId: string;
  password: string;
  hmacDigest: string;
  issuedAtMs: number;
  expiresAtMs: number;
}

export interface MasterPasswordView {
  rotationId: string;
  masterPassword: string;
  passwordLength: number;
  issuedAtMs: number;
  expiresAtMs: number;
  serverNowMs: number;
  remainingMs: number;
  remainingSeconds: number;
  rotationIntervalSeconds: number;
}

export interface AdminClearanceClaims extends JwtPayload {
  purpose: 'admin_security_clearance';
  userId: number;
  memberId: string;
  rotationId: string;
  jti: string;
  exp: number;
}

export interface AdminClearanceIssued {
  clearanceToken: string;
  tokenType: 'AdminSecurityClearance';
  rotationId: string;
  issuedAtMs: number;
  expiresAtMs: number;
  expiresInSeconds: number;
}

export interface MasterSecurityServiceOptions {
  rotationIntervalMs?: number;
  clearanceTtlSeconds?: number;
  maxFailedAttempts?: number;
  failureWindowMs?: number;
  baseLockoutMs?: number;
  hmacSecret?: string;
  jwtSecret?: string;
  nowFn?: () => number;
  autoStartTimer?: boolean;
}

/**
 * Generates and manages the 100-character cryptographically secure rotating master password
 * that rotates automatically every 10 seconds, enforces constant-time backend verification,
 * single-use consumption against replay attacks, rate/brute-force lockouts, and elevated
 * Admin Security Clearance sessions.
 */
export class MasterSecurityService {
  private readonly rotationIntervalMs: number;
  private readonly clearanceTtlSeconds: number;
  private readonly maxFailedAttempts: number;
  private readonly failureWindowMs: number;
  private readonly baseLockoutMs: number;
  private readonly hmacSecret: string;
  private readonly jwtSecret: string;
  private readonly now: () => number;

  private activeSlot: VolatileMasterSlot | null = null;
  private rotationTimer: ReturnType<typeof setInterval> | null = null;

  constructor(
    private readonly securityRepo: BetterSqliteSecurityRepository,
    options: MasterSecurityServiceOptions = {}
  ) {
    this.rotationIntervalMs =
      options.rotationIntervalMs ?? env.MASTER_PASSWORD_ROTATION_MS ?? DEFAULT_ROTATION_INTERVAL_MS;
    this.clearanceTtlSeconds = options.clearanceTtlSeconds ?? env.ADMIN_CLEARANCE_TTL_SECONDS;
    this.maxFailedAttempts = options.maxFailedAttempts ?? 5;
    this.failureWindowMs = options.failureWindowMs ?? 5 * 60 * 1000;
    this.baseLockoutMs = options.baseLockoutMs ?? 5 * 60 * 1000;
    this.hmacSecret = options.hmacSecret ?? env.MASTER_SECURITY_HMAC_SECRET;
    this.jwtSecret = options.jwtSecret ?? env.JWT_SECRET;
    this.now = options.nowFn ?? (() => Date.now());

    this.rotateSlot('INITIALIZED');

    if (options.autoStartTimer !== false) {
      this.startAutoRotation();
    }
  }

  /**
   * Generates a 100-character cryptographically random password using Node's CSPRNG
   * (`crypto.randomInt`) with guaranteed character-class diversity and CSPRNG shuffle.
   */
  generateCryptographicMasterPassword(): string {
    const chars: string[] = [];
    // Guarantee at least 8 uppercase, 8 lowercase, 8 digits, and 8 symbols
    for (let i = 0; i < 8; i++) {
      chars.push(UPPER[crypto.randomInt(0, UPPER.length)]!);
      chars.push(LOWER[crypto.randomInt(0, LOWER.length)]!);
      chars.push(DIGITS[crypto.randomInt(0, DIGITS.length)]!);
      chars.push(SYMBOLS[crypto.randomInt(0, SYMBOLS.length)]!);
    }
    while (chars.length < MASTER_PASSWORD_LENGTH) {
      chars.push(MASTER_CHARSET[crypto.randomInt(0, MASTER_CHARSET.length)]!);
    }
    // Fisher-Yates shuffle via CSPRNG
    for (let i = chars.length - 1; i > 0; i--) {
      const j = crypto.randomInt(0, i + 1);
      const tmp = chars[i]!;
      chars[i] = chars[j]!;
      chars[j] = tmp;
    }
    return chars.join('');
  }

  computeHmacDigest(password: string): string {
    return crypto.createHmac('sha256', this.hmacSecret).update(password, 'utf8').digest('hex');
  }

  startAutoRotation(): void {
    if (this.rotationTimer) return;
    this.rotationTimer = setInterval(() => {
      try {
        this.rotateIfExpired();
      } catch (err) {
        console.error('[ROYALMONEY MasterSecurity Rotation Error]', err);
      }
    }, this.rotationIntervalMs);
    this.rotationTimer.unref();
  }

  stop(): void {
    if (this.rotationTimer) {
      clearInterval(this.rotationTimer);
      this.rotationTimer = null;
    }
    if (this.activeSlot) {
      this.securityRepo.invalidateMasterSlot(
        this.activeSlot.rotationId,
        this.now(),
        'SERVER_SHUTDOWN'
      );
      this.activeSlot = null;
    }
  }

  private rotateSlot(previousReason: string): VolatileMasterSlot {
    const nowMs = this.now();
    if (this.activeSlot) {
      this.securityRepo.invalidateMasterSlot(
        this.activeSlot.rotationId,
        nowMs,
        previousReason
      );
      this.activeSlot = null;
    }

    const password = this.generateCryptographicMasterPassword();
    const hmacDigest = this.computeHmacDigest(password);
    const rotationId = crypto.randomUUID();
    const issuedAtMs = nowMs;
    const expiresAtMs = nowMs + this.rotationIntervalMs;

    this.securityRepo.insertMasterPasswordSlot(rotationId, hmacDigest, issuedAtMs, expiresAtMs);
    this.activeSlot = {
      rotationId,
      password,
      hmacDigest,
      issuedAtMs,
      expiresAtMs,
    };
    return this.activeSlot;
  }

  rotateIfExpired(): boolean {
    const nowMs = this.now();
    if (!this.activeSlot || nowMs >= this.activeSlot.expiresAtMs) {
      this.rotateSlot('EXPIRED');
      return true;
    }
    return false;
  }

  getActiveRotationMetadata(): {
    rotationId: string;
    issuedAtMs: number;
    expiresAtMs: number;
    remainingMs: number;
  } {
    this.rotateIfExpired();
    const slot = this.activeSlot!;
    const nowMs = this.now();
    return {
      rotationId: slot.rotationId,
      issuedAtMs: slot.issuedAtMs,
      expiresAtMs: slot.expiresAtMs,
      remainingMs: Math.max(0, slot.expiresAtMs - nowMs),
    };
  }

  /**
   * Strictly gated accessor: returns the active 100-character master password ONLY to
   * verified administrators. Unauthorized callers are blocked and audited.
   */
  getCurrentMasterPasswordForAdmin(params: {
    actor: AuthTokenClaims;
    ipAddress: string;
    userAgent: string;
    route: string;
  }): MasterPasswordView {
    if (params.actor.role !== 'admin') {
      this.securityRepo.recordSecurityEvent({
        eventType: 'UNAUTHORIZED_MASTER_PASSWORD_ACCESS',
        severity: 'CRITICAL',
        userId: params.actor.userId,
        memberId: params.actor.memberId,
        ipAddress: params.ipAddress,
        userAgent: params.userAgent,
        route: params.route,
        details: `Non-admin role '${params.actor.role}' attempted to read the rotating 100-character master password.`,
      });
      throw new ForbiddenError('Only authorized administrators can access the master security password.');
    }

    this.ensureNotLockedOut(params.actor.userId, params.actor.memberId, params.ipAddress, params.userAgent, params.route);
    this.rotateIfExpired();

    const slot = this.activeSlot!;
    const nowMs = this.now();
    const remainingMs = Math.max(0, slot.expiresAtMs - nowMs);

    this.securityRepo.recordSecurityEvent({
      eventType: 'MASTER_PASSWORD_ACCESSED',
      severity: 'INFO',
      userId: params.actor.userId,
      memberId: params.actor.memberId,
      ipAddress: params.ipAddress,
      userAgent: params.userAgent,
      route: params.route,
      details: `Admin accessed active rotating master password (rotation ${slot.rotationId.slice(0, 8)}).`,
    });

    return {
      rotationId: slot.rotationId,
      masterPassword: slot.password,
      passwordLength: slot.password.length,
      issuedAtMs: slot.issuedAtMs,
      expiresAtMs: slot.expiresAtMs,
      serverNowMs: nowMs,
      remainingMs,
      remainingSeconds: Math.ceil(remainingMs / 1000),
      rotationIntervalSeconds: Math.max(1, Math.round(this.rotationIntervalMs / 1000)),
    };
  }

  forceRotateByAdmin(params: {
    actor: AuthTokenClaims;
    ipAddress: string;
    userAgent: string;
    route: string;
  }): MasterPasswordView {
    if (params.actor.role !== 'admin') {
      this.securityRepo.recordSecurityEvent({
        eventType: 'UNAUTHORIZED_ROTATION_ATTEMPT',
        severity: 'CRITICAL',
        userId: params.actor.userId,
        memberId: params.actor.memberId,
        ipAddress: params.ipAddress,
        userAgent: params.userAgent,
        route: params.route,
        details: 'Unauthorized user attempted manual master password rotation.',
      });
      throw new ForbiddenError('Administrator privileges required.');
    }

    const slot = this.rotateSlot('ROTATED_MANUAL');
    const nowMs = this.now();
    const remainingMs = Math.max(0, slot.expiresAtMs - nowMs);

    this.securityRepo.recordSecurityEvent({
      eventType: 'MASTER_PASSWORD_ROTATED_MANUAL',
      severity: 'INFO',
      userId: params.actor.userId,
      memberId: params.actor.memberId,
      ipAddress: params.ipAddress,
      userAgent: params.userAgent,
      route: params.route,
      details: `Administrator manually rotated master password (new rotation ${slot.rotationId.slice(0, 8)}).`,
    });

    return {
      rotationId: slot.rotationId,
      masterPassword: slot.password,
      passwordLength: slot.password.length,
      issuedAtMs: slot.issuedAtMs,
      expiresAtMs: slot.expiresAtMs,
      serverNowMs: nowMs,
      remainingMs,
      remainingSeconds: Math.ceil(remainingMs / 1000),
      rotationIntervalSeconds: Math.max(1, Math.round(this.rotationIntervalMs / 1000)),
    };
  }

  /**
   * Validates the submitted 100-character master password on the backend with:
   * - Admin RBAC verification
   * - Temporary brute-force lockout enforcement
   * - Anti-replay request nonce & timestamp window check
   * - Automatic expiry enforcement
   * - Single-use consumption + immediate post-verify password rotation
   * - Constant-time HMAC digest comparison
   */
  verifyMasterPassword(params: {
    actor: AuthTokenClaims;
    masterPassword: string;
    nonce?: string;
    timestampMs?: number;
    ipAddress: string;
    userAgent: string;
    route: string;
  }): AdminClearanceIssued {
    if (params.actor.role !== 'admin') {
      this.securityRepo.recordSecurityEvent({
        eventType: 'UNAUTHORIZED_MASTER_VERIFY_ATTEMPT',
        severity: 'CRITICAL',
        userId: params.actor.userId,
        memberId: params.actor.memberId,
        ipAddress: params.ipAddress,
        userAgent: params.userAgent,
        route: params.route,
        details: `Non-admin role '${params.actor.role}' attempted master password verification.`,
      });
      throw new ForbiddenError('Only authorized administrators can verify the master password.');
    }

    const nowMs = this.now();
    this.ensureNotLockedOut(
      params.actor.userId,
      params.actor.memberId,
      params.ipAddress,
      params.userAgent,
      params.route
    );

    if (params.timestampMs !== undefined) {
      const skew = Math.abs(nowMs - params.timestampMs);
      if (skew > 120_000) {
        this.recordFailureAndMaybeLockout(
          params.actor,
          params.ipAddress,
          params.userAgent,
          params.route,
          'STALE_REQUEST_TIMESTAMP',
          'Rejected master password verification with stale or future timestamp (possible replay attack).'
        );
        throw new UnauthorizedError('Request timestamp outside allowed replay protection window.');
      }
    }

    if (params.nonce) {
      const cleanNonce = params.nonce.trim();
      if (cleanNonce.length < 16) {
        throw new BadRequestError('Invalid security replay nonce.');
      }
      const isFresh = this.securityRepo.consumeReplayNonce(params.actor.userId, cleanNonce, nowMs);
      if (!isFresh) {
        this.recordFailureAndMaybeLockout(
          params.actor,
          params.ipAddress,
          params.userAgent,
          params.route,
          'REPLAY_NONCE_BLOCKED',
          'Blocked replayed master password verification request nonce.'
        );
        throw new UnauthorizedError('Replay attack detected: security nonce already consumed.');
      }
    }

    // Expire outdated active slot BEFORE validation so expired passwords are NEVER accepted
    this.rotateIfExpired();
    const currentSlot = this.activeSlot!;

    const candidate = params.masterPassword;
    if (typeof candidate !== 'string' || candidate.length !== MASTER_PASSWORD_LENGTH) {
      this.recordFailureAndMaybeLockout(
        params.actor,
        params.ipAddress,
        params.userAgent,
        params.route,
        'MASTER_PASSWORD_INVALID_LENGTH',
        `Rejected master password with invalid length (${candidate?.length ?? 0}).`
      );
      throw new UnauthorizedError('Invalid 100-character master password.');
    }

    const candidateDigest = this.computeHmacDigest(candidate);

    // Check historical slots first to catch explicit reuse / expired replay attempts cleanly
    const matchedHistorical = this.securityRepo.findMasterSlotByDigest(candidateDigest);
    if (
      matchedHistorical &&
      (matchedHistorical.rotationId !== currentSlot.rotationId ||
        matchedHistorical.consumedAtMs !== null ||
        matchedHistorical.invalidatedAtMs !== null ||
        nowMs >= matchedHistorical.expiresAtMs)
    ) {
      this.recordFailureAndMaybeLockout(
        params.actor,
        params.ipAddress,
        params.userAgent,
        params.route,
        'EXPIRED_OR_REUSED_PASSWORD_REJECTED',
        `Rejected expired/reused master password (rotation ${matchedHistorical.rotationId.slice(0, 8)}, reason: ${matchedHistorical.invalidatedReason ?? 'EXPIRED'}).`
      );
      throw new UnauthorizedError('Master password has expired or has already been used.');
    }

    const isMatch = crypto.timingSafeEqual(
      Buffer.from(candidateDigest, 'hex'),
      Buffer.from(currentSlot.hmacDigest, 'hex')
    );

    if (!isMatch) {
      this.recordFailureAndMaybeLockout(
        params.actor,
        params.ipAddress,
        params.userAgent,
        params.route,
        'MASTER_PASSWORD_VERIFY_FAILED',
        'Failed rotating master password verification attempt.'
      );
      throw new UnauthorizedError('Incorrect rotating master password.');
    }

    // Atomically consume this slot so the same password can never be verified a second time
    const consumed = this.securityRepo.consumeMasterSlotAtomically(
      currentSlot.rotationId,
      params.actor.userId,
      nowMs
    );
    if (!consumed) {
      this.recordFailureAndMaybeLockout(
        params.actor,
        params.ipAddress,
        params.userAgent,
        params.route,
        'CONCURRENT_REPLAY_BLOCKED',
        'Blocked concurrent replay of a single-use rotating master password.'
      );
      throw new UnauthorizedError('Master password already consumed or expired.');
    }

    const verifiedRotationId = currentSlot.rotationId;
    // Immediately rotate so a fresh 100-char password replaces the consumed one
    this.rotateSlot('CONSUMED');

    // Clear failed attempt lockouts for this admin + IP on verified success
    this.securityRepo.clearLockout(this.userLockKey(params.actor.userId));
    this.securityRepo.clearLockout(this.ipLockKey(params.ipAddress));

    // Mint elevated Admin Security Clearance session token
    const jti = crypto.randomUUID();
    const issuedAtMs = nowMs;
    const expiresAtMs = issuedAtMs + this.clearanceTtlSeconds * 1000;
    const clearanceToken = jwt.sign(
      {
        purpose: 'admin_security_clearance',
        userId: params.actor.userId,
        memberId: params.actor.memberId,
        rotationId: verifiedRotationId,
      },
      this.jwtSecret,
      {
        algorithm: 'HS256',
        issuer: env.JWT_ISSUER,
        subject: String(params.actor.userId),
        jwtid: jti,
        expiresIn: this.clearanceTtlSeconds,
      }
    );

    this.securityRepo.createAdminSecuritySession({
      jti,
      userId: params.actor.userId,
      rotationId: verifiedRotationId,
      ipAddress: params.ipAddress,
      userAgent: params.userAgent,
      issuedAtMs,
      expiresAtMs,
    });

    this.securityRepo.recordSecurityEvent({
      eventType: 'ADMIN_SECURITY_CLEARED',
      severity: 'INFO',
      userId: params.actor.userId,
      memberId: params.actor.memberId,
      ipAddress: params.ipAddress,
      userAgent: params.userAgent,
      route: params.route,
      details: `Administrator passed 100-char rotating master password verification and unlocked elevated clearance (${this.clearanceTtlSeconds}s).`,
    });

    return {
      clearanceToken,
      tokenType: 'AdminSecurityClearance',
      rotationId: verifiedRotationId,
      issuedAtMs,
      expiresAtMs,
      expiresInSeconds: this.clearanceTtlSeconds,
    };
  }

  verifyAdminClearanceToken(token: string, expectedUserId: number): {
    claims: AdminClearanceClaims;
    expiresAtMs: number;
    remainingSeconds: number;
  } {
    let decoded: AdminClearanceClaims;
    try {
      decoded = jwt.verify(token, this.jwtSecret, {
        algorithms: ['HS256'],
        issuer: env.JWT_ISSUER,
      }) as AdminClearanceClaims;
    } catch {
      throw new ForbiddenError('Invalid or expired Admin Security Clearance token.');
    }

    if (
      !decoded ||
      decoded.purpose !== 'admin_security_clearance' ||
      decoded.userId !== expectedUserId ||
      !decoded.jti
    ) {
      throw new ForbiddenError('Invalid Admin Security Clearance token binding.');
    }

    const session = this.securityRepo.findAdminSecuritySession(decoded.jti);
    const nowMs = this.now();
    if (
      !session ||
      session.userId !== expectedUserId ||
      session.revokedAtMs !== null ||
      nowMs >= session.expiresAtMs
    ) {
      throw new ForbiddenError('Admin Security Clearance session expired or revoked. Re-verify master password.');
    }

    const remainingSeconds = Math.max(0, Math.ceil((session.expiresAtMs - nowMs) / 1000));
    return { claims: decoded, expiresAtMs: session.expiresAtMs, remainingSeconds };
  }

  revokeClearanceToken(jti: string, userId: number, memberId: string, ipAddress: string, userAgent: string, route: string): void {
    const nowMs = this.now();
    this.securityRepo.revokeAdminSecuritySession(jti, nowMs, 'MANUAL_ADMIN_LOCK');
    this.securityRepo.recordSecurityEvent({
      eventType: 'ADMIN_CLEARANCE_REVOKED',
      severity: 'INFO',
      userId,
      memberId,
      ipAddress,
      userAgent,
      route,
      details: 'Administrator manually locked/revoked elevated security clearance session.',
    });
  }

  revokeAllUserClearances(userId: number, reason: string): void {
    this.securityRepo.revokeAllAdminSecuritySessions(userId, this.now(), reason);
  }

  listSecurityAuditSnapshot(): {
    events: SecurityEventRecord[];
    activeLockouts: LockoutStatus[];
  } {
    const nowMs = this.now();
    return {
      events: this.securityRepo.listSecurityEvents(100),
      activeLockouts: this.securityRepo.listActiveLockouts(nowMs),
    };
  }

  private userLockKey(userId: number): string {
    return `master:user:${userId}`;
  }

  private ipLockKey(ipAddress: string): string {
    return `master:ip:${ipAddress || 'unknown'}`;
  }

  private ensureNotLockedOut(
    userId: number,
    memberId: string,
    ipAddress: string,
    userAgent: string,
    route: string
  ): void {
    const nowMs = this.now();
    const scopes = [this.userLockKey(userId), this.ipLockKey(ipAddress)];
    for (const key of scopes) {
      const status = this.securityRepo.getLockoutStatus(key);
      if (status?.blockedUntilMs && nowMs < status.blockedUntilMs) {
        const retryAfterSeconds = Math.max(1, Math.ceil((status.blockedUntilMs - nowMs) / 1000));
        this.securityRepo.recordSecurityEvent({
          eventType: 'LOCKED_ATTEMPT_BLOCKED',
          severity: 'CRITICAL',
          userId,
          memberId,
          ipAddress,
          userAgent,
          route,
          details: `Blocked master security attempt while temporarily locked (${retryAfterSeconds}s remaining).`,
        });
        throw new LockedError(
          `Security verification temporarily locked due to repeated failed attempts. Try again in ${retryAfterSeconds} second(s).`,
          retryAfterSeconds,
          status.blockedUntilMs
        );
      }
    }
  }

  private recordFailureAndMaybeLockout(
    actor: AuthTokenClaims,
    ipAddress: string,
    userAgent: string,
    route: string,
    eventType: string,
    baseDetails: string
  ): void {
    const nowMs = this.now();
    const userStatus = this.securityRepo.recordFailedAttempt({
      scopeKey: this.userLockKey(actor.userId),
      nowMs,
      failureWindowMs: this.failureWindowMs,
      maxAttempts: this.maxFailedAttempts,
      baseLockoutMs: this.baseLockoutMs,
    });
    const ipStatus = this.securityRepo.recordFailedAttempt({
      scopeKey: this.ipLockKey(ipAddress),
      nowMs,
      failureWindowMs: this.failureWindowMs,
      maxAttempts: this.maxFailedAttempts,
      baseLockoutMs: this.baseLockoutMs,
    });

    const activeBlockUntil = Math.max(
      userStatus.blockedUntilMs ?? 0,
      ipStatus.blockedUntilMs ?? 0
    );

    if (activeBlockUntil > nowMs) {
      const retryAfterSeconds = Math.max(1, Math.ceil((activeBlockUntil - nowMs) / 1000));
      this.securityRepo.recordSecurityEvent({
        eventType: 'TEMPORARY_LOCKOUT_TRIGGERED',
        severity: 'CRITICAL',
        userId: actor.userId,
        memberId: actor.memberId,
        ipAddress,
        userAgent,
        route,
        details: `${baseDetails} Temporary lockout triggered for ${retryAfterSeconds}s after repeated failed attempts.`,
      });
      throw new LockedError(
        `Too many failed verification attempts. Access temporarily blocked for ${retryAfterSeconds} second(s).`,
        retryAfterSeconds,
        activeBlockUntil
      );
    }

    this.securityRepo.recordSecurityEvent({
      eventType,
      severity: eventType.includes('REPLAY') || eventType.includes('EXPIRED') ? 'HIGH' : 'WARNING',
      userId: actor.userId,
      memberId: actor.memberId,
      ipAddress,
      userAgent,
      route,
      details: `${baseDetails} (${userStatus.failedAttempts}/${this.maxFailedAttempts} failed attempts).`,
    });
  }
}
