import crypto from 'node:crypto';
import type Database from 'better-sqlite3';

export type SecuritySeverity = 'INFO' | 'WARNING' | 'HIGH' | 'CRITICAL';

export interface SecurityEventRecord {
  id: number;
  eventType: string;
  severity: SecuritySeverity;
  userId: number | null;
  memberId: string | null;
  ipAddress: string;
  userAgent: string;
  route: string;
  details: string;
  createdAt: string;
}

export interface MasterPasswordSlotRecord {
  id: number;
  rotationId: string;
  hmacDigest: string;
  issuedAtMs: number;
  expiresAtMs: number;
  consumedAtMs: number | null;
  consumedByUserId: number | null;
  invalidatedAtMs: number | null;
  invalidatedReason: string | null;
}

export interface LockoutStatus {
  scopeKey: string;
  failedAttempts: number;
  windowStartedAtMs: number;
  blockedUntilMs: number | null;
  lockoutCount: number;
  lastAttemptAtMs: number;
}

export interface AdminSecuritySessionRecord {
  jti: string;
  userId: number;
  rotationId: string;
  ipAddress: string;
  userAgent: string;
  issuedAtMs: number;
  expiresAtMs: number;
  revokedAtMs: number | null;
  revokedReason: string | null;
}

interface RawMasterSlotRow {
  id: number;
  rotation_id: string;
  hmac_digest: string;
  issued_at_ms: number;
  expires_at_ms: number;
  consumed_at_ms: number | null;
  consumed_by_user_id: number | null;
  invalidated_at_ms: number | null;
  invalidated_reason: string | null;
}

interface RawLockoutRow {
  scope_key: string;
  failed_attempts: number;
  window_started_at_ms: number;
  blocked_until_ms: number | null;
  lockout_count: number;
  last_attempt_at_ms: number;
}

interface RawAdminSessionRow {
  jti: string;
  user_id: number;
  rotation_id: string;
  ip_address: string;
  user_agent: string;
  issued_at_ms: number;
  expires_at_ms: number;
  revoked_at_ms: number | null;
  revoked_reason: string | null;
}

interface RawSecurityEventRow {
  id: number;
  event_type: string;
  severity: SecuritySeverity;
  user_id: number | null;
  member_id: string | null;
  ip_address: string;
  user_agent: string;
  route: string;
  details: string;
  created_at: string;
}

export class BetterSqliteSecurityRepository {
  private readonly stmtInsertMasterSlot: Database.Statement<
    [string, string, number, number],
    RawMasterSlotRow
  >;
  private readonly stmtFindSlotByDigest: Database.Statement<[string], RawMasterSlotRow>;
  private readonly stmtFindSlotByRotationId: Database.Statement<[string], RawMasterSlotRow>;
  private readonly stmtInvalidateSlot: Database.Statement<[number, string, string]>;
  private readonly stmtConsumeSlotIfActive: Database.Statement<
    [number, number, number, string, number]
  >;
  private readonly stmtPruneOldSlots: Database.Statement<[number]>;

  private readonly stmtGetLockout: Database.Statement<[string], RawLockoutRow>;
  private readonly stmtUpsertLockout: Database.Statement<
    [string, number, number, number | null, number, number]
  >;
  private readonly stmtClearLockout: Database.Statement<[string]>;
  private readonly stmtListActiveLockouts: Database.Statement<[number], RawLockoutRow>;

  private readonly stmtPruneExpiredNonces: Database.Statement<[number]>;
  private readonly stmtFindNonce: Database.Statement<[string], { nonce_hash: string }>;
  private readonly stmtInsertNonce: Database.Statement<[string, number, number, number]>;

  private readonly stmtInsertAdminSession: Database.Statement<
    [string, number, string, string, string, number, number]
  >;
  private readonly stmtFindAdminSession: Database.Statement<[string], RawAdminSessionRow>;
  private readonly stmtRevokeAdminSession: Database.Statement<[number, string, string]>;
  private readonly stmtRevokeAllAdminSessionsForUser: Database.Statement<
    [number, string, number]
  >;

  private readonly stmtInsertSecurityEvent: Database.Statement<
    [string, SecuritySeverity, number | null, string | null, string, string, string, string],
    RawSecurityEventRow
  >;
  private readonly stmtListSecurityEvents: Database.Statement<[number], RawSecurityEventRow>;

  constructor(private readonly sqlite: Database.Database) {
    this.sqlite.pragma('foreign_keys = ON');

    this.stmtInsertMasterSlot = this.sqlite.prepare(
      `INSERT INTO rotating_master_passwords (rotation_id, hmac_digest, issued_at_ms, expires_at_ms)
       VALUES (?, ?, ?, ?)
       RETURNING id, rotation_id, hmac_digest, issued_at_ms, expires_at_ms, consumed_at_ms, consumed_by_user_id, invalidated_at_ms, invalidated_reason`
    );
    this.stmtFindSlotByDigest = this.sqlite.prepare<[string], RawMasterSlotRow>(
      `SELECT id, rotation_id, hmac_digest, issued_at_ms, expires_at_ms, consumed_at_ms, consumed_by_user_id, invalidated_at_ms, invalidated_reason
       FROM rotating_master_passwords WHERE hmac_digest = ? LIMIT 1`
    );
    this.stmtFindSlotByRotationId = this.sqlite.prepare<[string], RawMasterSlotRow>(
      `SELECT id, rotation_id, hmac_digest, issued_at_ms, expires_at_ms, consumed_at_ms, consumed_by_user_id, invalidated_at_ms, invalidated_reason
       FROM rotating_master_passwords WHERE rotation_id = ? LIMIT 1`
    );
    this.stmtInvalidateSlot = this.sqlite.prepare(
      `UPDATE rotating_master_passwords
       SET invalidated_at_ms = COALESCE(invalidated_at_ms, ?),
           invalidated_reason = COALESCE(invalidated_reason, ?)
       WHERE rotation_id = ?`
    );
    this.stmtConsumeSlotIfActive = this.sqlite.prepare(
      `UPDATE rotating_master_passwords
       SET consumed_at_ms = ?,
           consumed_by_user_id = ?,
           invalidated_at_ms = ?,
           invalidated_reason = 'CONSUMED'
       WHERE rotation_id = ?
         AND consumed_at_ms IS NULL
         AND invalidated_at_ms IS NULL
         AND expires_at_ms > ?`
    );
    this.stmtPruneOldSlots = this.sqlite.prepare(
      `DELETE FROM rotating_master_passwords WHERE expires_at_ms < ?`
    );

    this.stmtGetLockout = this.sqlite.prepare<[string], RawLockoutRow>(
      `SELECT scope_key, failed_attempts, window_started_at_ms, blocked_until_ms, lockout_count, last_attempt_at_ms
       FROM security_lockouts WHERE scope_key = ? LIMIT 1`
    );
    this.stmtUpsertLockout = this.sqlite.prepare(
      `INSERT INTO security_lockouts (scope_key, failed_attempts, window_started_at_ms, blocked_until_ms, lockout_count, last_attempt_at_ms)
       VALUES (?, ?, ?, ?, ?, ?)
       ON CONFLICT(scope_key) DO UPDATE SET
         failed_attempts = excluded.failed_attempts,
         window_started_at_ms = excluded.window_started_at_ms,
         blocked_until_ms = excluded.blocked_until_ms,
         lockout_count = excluded.lockout_count,
         last_attempt_at_ms = excluded.last_attempt_at_ms`
    );
    this.stmtClearLockout = this.sqlite.prepare(
      `DELETE FROM security_lockouts WHERE scope_key = ?`
    );
    this.stmtListActiveLockouts = this.sqlite.prepare<[number], RawLockoutRow>(
      `SELECT scope_key, failed_attempts, window_started_at_ms, blocked_until_ms, lockout_count, last_attempt_at_ms
       FROM security_lockouts WHERE blocked_until_ms IS NOT NULL AND blocked_until_ms > ?
       ORDER BY blocked_until_ms DESC`
    );

    this.stmtPruneExpiredNonces = this.sqlite.prepare(
      `DELETE FROM security_replay_nonces WHERE expires_at_ms < ?`
    );
    this.stmtFindNonce = this.sqlite.prepare<[string], { nonce_hash: string }>(
      `SELECT nonce_hash FROM security_replay_nonces WHERE nonce_hash = ? LIMIT 1`
    );
    this.stmtInsertNonce = this.sqlite.prepare(
      `INSERT INTO security_replay_nonces (nonce_hash, user_id, expires_at_ms, created_at_ms)
       VALUES (?, ?, ?, ?)`
    );

    this.stmtInsertAdminSession = this.sqlite.prepare(
      `INSERT INTO admin_security_sessions (jti, user_id, rotation_id, ip_address, user_agent, issued_at_ms, expires_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, ?)`
    );
    this.stmtFindAdminSession = this.sqlite.prepare<[string], RawAdminSessionRow>(
      `SELECT jti, user_id, rotation_id, ip_address, user_agent, issued_at_ms, expires_at_ms, revoked_at_ms, revoked_reason
       FROM admin_security_sessions WHERE jti = ? LIMIT 1`
    );
    this.stmtRevokeAdminSession = this.sqlite.prepare(
      `UPDATE admin_security_sessions
       SET revoked_at_ms = COALESCE(revoked_at_ms, ?),
           revoked_reason = COALESCE(revoked_reason, ?)
       WHERE jti = ?`
    );
    this.stmtRevokeAllAdminSessionsForUser = this.sqlite.prepare(
      `UPDATE admin_security_sessions
       SET revoked_at_ms = ?,
           revoked_reason = ?
       WHERE user_id = ? AND revoked_at_ms IS NULL`
    );

    this.stmtInsertSecurityEvent = this.sqlite.prepare(
      `INSERT INTO security_events (event_type, severity, user_id, member_id, ip_address, user_agent, route, details)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)
       RETURNING id, event_type, severity, user_id, member_id, ip_address, user_agent, route, details, created_at`
    );
    this.stmtListSecurityEvents = this.sqlite.prepare<[number], RawSecurityEventRow>(
      `SELECT id, event_type, severity, user_id, member_id, ip_address, user_agent, route, details, created_at
       FROM security_events
       ORDER BY id DESC
       LIMIT ?`
    );
  }

  insertMasterPasswordSlot(
    rotationId: string,
    hmacDigest: string,
    issuedAtMs: number,
    expiresAtMs: number
  ): MasterPasswordSlotRecord {
    const pruneBeforeMs = issuedAtMs - 10 * 60 * 1000;
    const tx = this.sqlite.transaction(() => {
      this.stmtPruneOldSlots.run(pruneBeforeMs);
      const row = this.stmtInsertMasterSlot.get(rotationId, hmacDigest, issuedAtMs, expiresAtMs);
      if (!row) {
        throw new Error('Failed to persist rotating master password digest.');
      }
      return this.mapMasterSlot(row);
    });
    return tx();
  }

  findMasterSlotByDigest(hmacDigest: string): MasterPasswordSlotRecord | null {
    const row = this.stmtFindSlotByDigest.get(hmacDigest);
    return row ? this.mapMasterSlot(row) : null;
  }

  findMasterSlotByRotationId(rotationId: string): MasterPasswordSlotRecord | null {
    const row = this.stmtFindSlotByRotationId.get(rotationId);
    return row ? this.mapMasterSlot(row) : null;
  }

  invalidateMasterSlot(rotationId: string, invalidatedAtMs: number, reason: string): void {
    this.stmtInvalidateSlot.run(invalidatedAtMs, reason, rotationId);
  }

  consumeMasterSlotAtomically(rotationId: string, userId: number, nowMs: number): boolean {
    const result = this.stmtConsumeSlotIfActive.run(nowMs, userId, nowMs, rotationId, nowMs);
    return result.changes === 1;
  }

  getLockoutStatus(scopeKey: string): LockoutStatus | null {
    const row = this.stmtGetLockout.get(scopeKey);
    return row ? this.mapLockout(row) : null;
  }

  recordFailedAttempt(params: {
    scopeKey: string;
    nowMs: number;
    failureWindowMs: number;
    maxAttempts: number;
    baseLockoutMs: number;
  }): LockoutStatus {
    const tx = this.sqlite.transaction(() => {
      const existing = this.stmtGetLockout.get(params.scopeKey);
      const windowExpired =
        !existing || params.nowMs - existing.window_started_at_ms > params.failureWindowMs;

      const failedAttempts = windowExpired ? 1 : existing.failed_attempts + 1;
      const windowStartedAtMs = windowExpired ? params.nowMs : existing.window_started_at_ms;
      let blockedUntilMs = existing?.blocked_until_ms ?? null;
      let lockoutCount = existing?.lockout_count ?? 0;

      if (blockedUntilMs !== null && params.nowMs >= blockedUntilMs) {
        blockedUntilMs = null;
      }

      if (failedAttempts >= params.maxAttempts) {
        const multiplier = Math.pow(2, Math.min(lockoutCount, 2));
        blockedUntilMs = params.nowMs + params.baseLockoutMs * multiplier;
        lockoutCount += 1;
        this.stmtUpsertLockout.run(
          params.scopeKey,
          0, // reset attempt counter after triggering block so subsequent cycle starts fresh
          params.nowMs,
          blockedUntilMs,
          lockoutCount,
          params.nowMs
        );
        return {
          scopeKey: params.scopeKey,
          failedAttempts: params.maxAttempts,
          windowStartedAtMs,
          blockedUntilMs,
          lockoutCount,
          lastAttemptAtMs: params.nowMs,
        };
      }

      this.stmtUpsertLockout.run(
        params.scopeKey,
        failedAttempts,
        windowStartedAtMs,
        blockedUntilMs,
        lockoutCount,
        params.nowMs
      );
      return {
        scopeKey: params.scopeKey,
        failedAttempts,
        windowStartedAtMs,
        blockedUntilMs,
        lockoutCount,
        lastAttemptAtMs: params.nowMs,
      };
    });
    return tx();
  }

  clearLockout(scopeKey: string): void {
    this.stmtClearLockout.run(scopeKey);
  }

  listActiveLockouts(nowMs: number): LockoutStatus[] {
    return this.stmtListActiveLockouts.all(nowMs).map((row) => this.mapLockout(row));
  }

  /**
   * Atomically verifies and consumes a request replay nonce.
   * Returns true if fresh, false if replayed.
   */
  consumeReplayNonce(userId: number, rawNonce: string, nowMs: number, ttlMs = 120_000): boolean {
    const nonceHash = crypto
      .createHash('sha256')
      .update(`${userId}:${rawNonce.trim()}`)
      .digest('hex');

    const tx = this.sqlite.transaction(() => {
      this.stmtPruneExpiredNonces.run(nowMs);
      const seen = this.stmtFindNonce.get(nonceHash);
      if (seen) {
        return false;
      }
      this.stmtInsertNonce.run(nonceHash, userId, nowMs + ttlMs, nowMs);
      return true;
    });
    return tx();
  }

  createAdminSecuritySession(session: {
    jti: string;
    userId: number;
    rotationId: string;
    ipAddress: string;
    userAgent: string;
    issuedAtMs: number;
    expiresAtMs: number;
  }): void {
    this.stmtInsertAdminSession.run(
      session.jti,
      session.userId,
      session.rotationId,
      session.ipAddress.slice(0, 128),
      session.userAgent.slice(0, 256),
      session.issuedAtMs,
      session.expiresAtMs
    );
  }

  findAdminSecuritySession(jti: string): AdminSecuritySessionRecord | null {
    const row = this.stmtFindAdminSession.get(jti);
    return row ? this.mapAdminSession(row) : null;
  }

  revokeAdminSecuritySession(jti: string, revokedAtMs: number, reason: string): void {
    this.stmtRevokeAdminSession.run(revokedAtMs, reason, jti);
  }

  revokeAllAdminSecuritySessions(userId: number, revokedAtMs: number, reason: string): void {
    this.stmtRevokeAllAdminSessionsForUser.run(revokedAtMs, reason, userId);
  }

  recordSecurityEvent(params: {
    eventType: string;
    severity: SecuritySeverity;
    userId?: number | null;
    memberId?: string | null;
    ipAddress?: string;
    userAgent?: string;
    route?: string;
    details: string;
  }): SecurityEventRecord {
    const row = this.stmtInsertSecurityEvent.get(
      params.eventType.slice(0, 80),
      params.severity,
      params.userId ?? null,
      params.memberId ?? null,
      (params.ipAddress ?? 'unknown').slice(0, 128),
      (params.userAgent ?? 'unknown').slice(0, 256),
      (params.route ?? 'internal').slice(0, 160),
      params.details.slice(0, 1000)
    );
    if (!row) {
      throw new Error('Failed to record security event.');
    }
    return this.mapSecurityEvent(row);
  }

  listSecurityEvents(limit = 100): SecurityEventRecord[] {
    const clamped = Math.max(1, Math.min(limit, 500));
    return this.stmtListSecurityEvents.all(clamped).map((row) => this.mapSecurityEvent(row));
  }

  getAdminDashboardSummary(): {
    totalMembers: number;
    activeMembers: number;
    suspendedMembers: number;
    totalTransactions: number;
    securityEventsCount: number;
  } {
    const membersRow = this.sqlite
      .prepare<[], { total: number; active: number; suspended: number }>(
        `SELECT
           COUNT(*) AS total,
           SUM(CASE WHEN status = 'active' THEN 1 ELSE 0 END) AS active,
           SUM(CASE WHEN status = 'suspended' THEN 1 ELSE 0 END) AS suspended
         FROM users WHERE role = 'member'`
      )
      .get();
    const txCountRow = this.sqlite
      .prepare<[], { cnt: number }>(`SELECT COUNT(*) AS cnt FROM transactions`)
      .get();
    const eventCountRow = this.sqlite
      .prepare<[], { cnt: number }>(`SELECT COUNT(*) AS cnt FROM security_events`)
      .get();

    return {
      totalMembers: Number(membersRow?.total ?? 0),
      activeMembers: Number(membersRow?.active ?? 0),
      suspendedMembers: Number(membersRow?.suspended ?? 0),
      totalTransactions: Number(txCountRow?.cnt ?? 0),
      securityEventsCount: Number(eventCountRow?.cnt ?? 0),
    };
  }

  listAdminAuditLogs(limit = 50): Array<{
    id: number;
    administratorId: number;
    action: string;
    description: string;
    createdAt: string;
  }> {
    const clamped = Math.max(1, Math.min(limit, 200));
    return this.sqlite
      .prepare<
        [number],
        {
          id: number;
          administrator_id: number;
          action: string;
          description: string;
          created_at: string;
        }
      >(
        `SELECT id, administrator_id, action, description, created_at
         FROM audit_logs ORDER BY id DESC LIMIT ?`
      )
      .all(clamped)
      .map((r) => ({
        id: r.id,
        administratorId: r.administrator_id,
        action: r.action,
        description: r.description,
        createdAt: r.created_at,
      }));
  }

  insertAdminAuditLog(administratorId: number, action: string, description: string): void {
    this.sqlite
      .prepare(`INSERT INTO audit_logs (administrator_id, action, description) VALUES (?, ?, ?)`)
      .run(administratorId, action.slice(0, 80), description.slice(0, 500));
  }

  private mapMasterSlot(row: RawMasterSlotRow): MasterPasswordSlotRecord {
    return {
      id: row.id,
      rotationId: row.rotation_id,
      hmacDigest: row.hmac_digest,
      issuedAtMs: row.issued_at_ms,
      expiresAtMs: row.expires_at_ms,
      consumedAtMs: row.consumed_at_ms,
      consumedByUserId: row.consumed_by_user_id,
      invalidatedAtMs: row.invalidated_at_ms,
      invalidatedReason: row.invalidated_reason,
    };
  }

  private mapLockout(row: RawLockoutRow): LockoutStatus {
    return {
      scopeKey: row.scope_key,
      failedAttempts: row.failed_attempts,
      windowStartedAtMs: row.window_started_at_ms,
      blockedUntilMs: row.blocked_until_ms,
      lockoutCount: row.lockout_count,
      lastAttemptAtMs: row.last_attempt_at_ms,
    };
  }

  private mapAdminSession(row: RawAdminSessionRow): AdminSecuritySessionRecord {
    return {
      jti: row.jti,
      userId: row.user_id,
      rotationId: row.rotation_id,
      ipAddress: row.ip_address,
      userAgent: row.user_agent,
      issuedAtMs: row.issued_at_ms,
      expiresAtMs: row.expires_at_ms,
      revokedAtMs: row.revoked_at_ms,
      revokedReason: row.revoked_reason,
    };
  }

  private mapSecurityEvent(row: RawSecurityEventRow): SecurityEventRecord {
    return {
      id: row.id,
      eventType: row.event_type,
      severity: row.severity,
      userId: row.user_id,
      memberId: row.member_id,
      ipAddress: row.ip_address,
      userAgent: row.user_agent,
      route: row.route,
      details: row.details,
      createdAt: row.created_at,
    };
  }
}
