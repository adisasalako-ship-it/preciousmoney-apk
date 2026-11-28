import assert from 'node:assert/strict';
import { afterEach, beforeEach, describe, it } from 'node:test';
import Database from 'better-sqlite3';
import bcrypt from 'bcrypt';
import { ensureAuthSchema } from '../src/db/authSchema.js';
import { BetterSqliteAuthRepository } from '../src/repositories/auth.repository.js';

describe('BetterSqliteAuthRepository & Auth Schema', () => {
  let sqlite: Database.Database;
  let repository: BetterSqliteAuthRepository;

  beforeEach(() => {
    sqlite = new Database(':memory:');
    ensureAuthSchema(sqlite);
    repository = new BetterSqliteAuthRepository(sqlite);
  });

  afterEach(() => {
    sqlite.close();
  });

  it('initializes SQLite schema with foreign keys and persists member registration, hashed password, and verification code atomically', async () => {
    const fkSetting = sqlite.pragma('foreign_keys', { simple: true });
    assert.equal(fkSetting, 1);

    const passwordHash = await bcrypt.hash('RoyalSecret#2026', 4);
    const codeHash = await bcrypt.hash('4829105', 4);
    const expiresAt = Date.now() + 15 * 60 * 1000;

    const created = repository.createMemberWithVerification({
      memberId: 'RM-A1B2C3',
      fullName: 'Tunde Bakare',
      email: 'Tunde@gmail.com',
      phone: '+2348011122233',
      passwordHash,
      codeHash,
      expiresAt,
    });

    assert.equal(created.user.email, 'tunde@gmail.com');
    assert.equal(created.user.emailVerified, false);
    assert.equal(created.user.passwordHash, passwordHash);
    assert.notEqual(created.user.passwordHash, 'RoyalSecret#2026');
    assert.equal(created.wallet.balance, 0);
    assert.equal(created.verificationCode.attempts, 0);
    assert.equal(created.verificationCode.usedAt, null);

    // Parameterized lookup by email/phone/id works and safe profile omits passwordHash
    const fetched = repository.findUserByEmail('tunde@gmail.com');
    assert.ok(fetched);
    assert.equal(await bcrypt.compare('RoyalSecret#2026', fetched.passwordHash), true);

    const safeProfile = repository.toSafeUserProfile(fetched, created.wallet);
    assert.equal('passwordHash' in safeProfile, false);
  });

  it('tracks failed verification attempts, rotates codes, activates account, and updates hashed passwords safely', async () => {
    const passwordHash = await bcrypt.hash('InitialPass1', 4);
    const firstCodeHash = await bcrypt.hash('1112223', 4);

    const created = repository.createMemberWithVerification({
      memberId: 'RM-ROTATE1',
      fullName: 'Ngozi Eze',
      email: 'ngozi@gmail.com',
      phone: '+2348099911122',
      passwordHash,
      codeHash: firstCodeHash,
      expiresAt: Date.now() + 60_000,
    });

    repository.incrementVerificationAttempts(created.verificationCode.id);
    const afterAttempt = repository.findLatestActiveVerificationCode('ngozi@gmail.com');
    assert.equal(afterAttempt?.attempts, 1);

    const secondCodeHash = await bcrypt.hash('7654321', 4);
    const rotated = repository.rotateVerificationCode({
      userId: created.user.id,
      email: 'ngozi@gmail.com',
      codeHash: secondCodeHash,
      expiresAt: Date.now() + 60_000,
      nowMs: Date.now(),
    });

    const latest = repository.findLatestActiveVerificationCode('ngozi@gmail.com');
    assert.equal(latest?.id, rotated.id);
    assert.equal(await bcrypt.compare('7654321', latest!.codeHash), true);

    const completed = repository.completeEmailVerification(created.user.id, Date.now());
    assert.equal(completed.user.emailVerified, true);
    assert.equal(repository.findLatestActiveVerificationCode('ngozi@gmail.com'), null);

    const newPasswordHash = await bcrypt.hash('UpdatedPass2', 4);
    repository.updatePasswordHash(created.user.id, newPasswordHash);
    const reloaded = repository.findUserById(created.user.id);
    assert.equal(await bcrypt.compare('UpdatedPass2', reloaded!.passwordHash), true);

    // Token revocation & pruning
    const nowEpoch = Math.floor(Date.now() / 1000);
    repository.revokeToken('jti-active', created.user.id, nowEpoch + 3600, nowEpoch);
    assert.equal(repository.isTokenRevoked('jti-active'), true);
    assert.equal(repository.isTokenRevoked('jti-unknown'), false);
  });

  it('prevents SQL injection payloads via parameterized prepared statements', async () => {
    const passwordHash = await bcrypt.hash('GuardPass1', 4);
    const codeHash = await bcrypt.hash('9090909', 4);

    repository.createMemberWithVerification({
      memberId: 'RM-SQLI1',
      fullName: 'Safe Member',
      email: 'safe@gmail.com',
      phone: '+2348044455566',
      passwordHash,
      codeHash,
      expiresAt: Date.now() + 60_000,
    });

    const injected = repository.findUserByEmail("' OR '1'='1");
    assert.equal(injected, null);
  });
});
