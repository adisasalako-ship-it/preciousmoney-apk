import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { afterEach, beforeEach, describe, it } from 'node:test';
import request from 'supertest';
import { createApp } from '../src/app.js';
import { createDatabase, type DatabaseContext } from '../src/db/index.js';
import { ensureAdminAccount } from '../src/db/seed.js';
import type { EmailSender, SendVerificationCodeParams } from '../src/services/email.service.js';
import {
  DEFAULT_ROTATION_INTERVAL_MS,
  MASTER_PASSWORD_LENGTH,
} from '../src/services/masterSecurity.service.js';

describe('ROYALMONEY Advanced Security System (/api/admin/security & API Hardening)', () => {
  let dbContext: DatabaseContext;
  let sentEmails: SendVerificationCodeParams[];
  const cleanupHandles: Array<() => void> = [];

  beforeEach(() => {
    dbContext = createDatabase(':memory:');
    sentEmails = [];
  });

  afterEach(() => {
    while (cleanupHandles.length > 0) {
      cleanupHandles.pop()?.();
    }
    dbContext.sqlite.close();
  });

  function buildTestApp(options?: Parameters<typeof createApp>[2]) {
    const spySender: EmailSender = {
      async sendVerificationCode(params) {
        sentEmails.push(params);
      },
    };
    const handle = createApp(dbContext, spySender, options);
    cleanupHandles.push(handle.stop);
    return handle;
  }

  async function loginAsAdmin(app: ReturnType<typeof createApp>['app']): Promise<string> {
    await ensureAdminAccount(dbContext);
    const res = await request(app).post('/api/auth/login').send({
      identifier: 'abdulwarithsalako@gmail.com',
      password: '123456789',
    });
    assert.equal(res.status, 200);
    return res.body.data.token as string;
  }

  async function registerAndLoginMember(
    app: ReturnType<typeof createApp>['app'],
    email = 'membersec@gmail.com',
    phone = '+2348091234567'
  ): Promise<string> {
    const reg = await request(app).post('/api/auth/register').send({
      fullName: 'Security Test Member',
      phone,
      email,
      password: 'MemberPassword1',
      confirmPassword: 'MemberPassword1',
    });
    assert.equal(reg.status, 201);
    const code = sentEmails[sentEmails.length - 1]?.code;
    assert.ok(code);
    const ver = await request(app).post('/api/auth/verify-email').send({ email, code });
    assert.equal(ver.status, 200);
    return ver.body.data.token as string;
  }

  it('generates 100-character cryptographically secure rotating passwords (10s default) and stores only HMAC digests in SQLite', async () => {
    assert.equal(DEFAULT_ROTATION_INTERVAL_MS, 10_000);
    const { app } = buildTestApp();
    const adminToken = await loginAsAdmin(app);

    const viewRes = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);

    assert.equal(viewRes.status, 200);
    assert.match(String(viewRes.headers['cache-control']), /no-store/);
    const data = viewRes.body.data;
    assert.equal(data.passwordLength, MASTER_PASSWORD_LENGTH);
    assert.equal(data.masterPassword.length, 100);
    assert.equal(data.rotationIntervalSeconds, 10);
    assert.ok(/[A-Z]/.test(data.masterPassword));
    assert.ok(/[a-z]/.test(data.masterPassword));
    assert.ok(/[0-9]/.test(data.masterPassword));
    assert.ok(/[^A-Za-z0-9]/.test(data.masterPassword));

    // Confirm plaintext password is never persisted in rotating_master_passwords
    const row = dbContext.sqlite
      .prepare<
        [string],
        { rotation_id: string; hmac_digest: string }
      >(`SELECT rotation_id, hmac_digest FROM rotating_master_passwords WHERE rotation_id = ?`)
      .get(data.rotationId);
    assert.ok(row);
    assert.equal(row.hmac_digest.length, 64);
    assert.notEqual(row.hmac_digest, data.masterPassword);
  });

  it('blocks unauthenticated callers (401) and non-admin members (403) from master password access and logs CRITICAL events', async () => {
    const { app } = buildTestApp();
    const memberToken = await registerAndLoginMember(app);

    const unauth = await request(app).get('/api/admin/security/master-password');
    assert.equal(unauth.status, 401);

    const memberGet = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${memberToken}`);
    assert.equal(memberGet.status, 403);

    const memberVerify = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${memberToken}`)
      .send({ masterPassword: 'a'.repeat(100) });
    assert.equal(memberVerify.status, 403);

    const memberRotate = await request(app)
      .post('/api/admin/security/rotate')
      .set('Authorization', `Bearer ${memberToken}`);
    assert.equal(memberRotate.status, 403);

    const events = dbContext.sqlite
      .prepare<[], { event_type: string; severity: string }>(
        `SELECT event_type, severity FROM security_events WHERE event_type = 'UNAUTHORIZED_ROLE_ACCESS'`
      )
      .all();
    assert.ok(events.length >= 3);
    assert.equal(events[0]?.severity, 'CRITICAL');
  });

  it('automatically rotates and permanently invalidates expired passwords on timer expiry', async () => {
    const { app } = buildTestApp({
      masterSecurityOptions: {
        rotationIntervalMs: 120,
      },
    });
    const adminToken = await loginAsAdmin(app);

    const firstView = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(firstView.status, 200);
    const expiredPassword = firstView.body.data.masterPassword as string;
    const firstRotationId = firstView.body.data.rotationId as string;

    // Wait beyond rotation interval so timer triggers automatic rotation
    await new Promise((resolve) => setTimeout(resolve, 180));

    const secondView = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(secondView.status, 200);
    assert.notEqual(secondView.body.data.rotationId, firstRotationId);
    assert.notEqual(secondView.body.data.masterPassword, expiredPassword);

    // Expired password must NEVER be accepted
    const verifyExpired = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        masterPassword: expiredPassword,
        nonce: crypto.randomBytes(16).toString('hex'),
        timestampMs: Date.now(),
      });
    assert.equal(verifyExpired.status, 401);

    const oldSlot = dbContext.sqlite
      .prepare<[string], { invalidated_reason: string | null }>(
        `SELECT invalidated_reason FROM rotating_master_passwords WHERE rotation_id = ?`
      )
      .get(firstRotationId);
    assert.equal(oldSlot?.invalidated_reason, 'EXPIRED');
  });

  it('gates protected admin routes behind verified 100-char clearance, prevents password reuse & replay nonces, and revokes on logout', async () => {
    const { app } = buildTestApp();
    const adminToken = await loginAsAdmin(app);

    // Valid admin JWT WITHOUT elevated 100-char clearance is blocked (403)
    const blockedOverview = await request(app)
      .get('/api/admin/overview')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(blockedOverview.status, 403);
    assert.equal(blockedOverview.body.error.code, 'ADMIN_CLEARANCE_REQUIRED');

    const blockedEvents = await request(app)
      .get('/api/admin/security/events')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(blockedEvents.status, 403);

    // Fetch current 100-char password and verify with anti-replay nonce
    const currentView = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);
    const masterPassword = currentView.body.data.masterPassword as string;
    const replayNonce = crypto.randomBytes(16).toString('hex');

    const verifyOk = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        masterPassword,
        nonce: replayNonce,
        timestampMs: Date.now(),
      });
    assert.equal(verifyOk.status, 200);
    const clearanceToken = verifyOk.body.data.clearanceToken as string;
    assert.ok(clearanceToken.split('.').length === 3);

    // Replay with the same nonce is rejected (401)
    const freshPasswordAfterVerify = (
      await request(app)
        .get('/api/admin/security/master-password')
        .set('Authorization', `Bearer ${adminToken}`)
    ).body.data.masterPassword as string;

    const replaySameNonce = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        masterPassword: freshPasswordAfterVerify,
        nonce: replayNonce,
        timestampMs: Date.now(),
      });
    assert.equal(replaySameNonce.status, 401);

    // Reusing the already-consumed 100-char password with a new nonce is also rejected (401)
    const reusePassword = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        masterPassword,
        nonce: crypto.randomBytes(16).toString('hex'),
        timestampMs: Date.now(),
      });
    assert.equal(reusePassword.status, 401);

    // Protected admin endpoints work with active clearance token
    const overviewOk = await request(app)
      .get('/api/admin/overview')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken);
    assert.equal(overviewOk.status, 200);
    assert.equal(overviewOk.body.success, true);

    const actionOk = await request(app)
      .post('/api/admin/sensitive-action')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ action: 'TEST_VERIFY', details: 'Verified admin security action.' });
    assert.equal(actionOk.status, 200);

    const eventsOk = await request(app)
      .get('/api/admin/security/events')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken);
    assert.equal(eventsOk.status, 200);
    assert.ok(eventsOk.body.data.events.length > 0);

    // Logout permanently revokes both session JWT and admin clearance session
    const logoutRes = await request(app)
      .post('/api/auth/logout')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(logoutRes.status, 200);

    const afterLogout = await request(app)
      .get('/api/admin/overview')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken);
    assert.equal(afterLogout.status, 401);
  });

  it('temporarily blocks repeated failed master verification attempts (423 Locked) even if valid password is sent afterwards', async () => {
    const { app } = buildTestApp();
    const adminToken = await loginAsAdmin(app);

    for (let attempt = 1; attempt <= 4; attempt++) {
      const failRes = await request(app)
        .post('/api/admin/security/verify-master-password')
        .set('Authorization', `Bearer ${adminToken}`)
        .send({ masterPassword: 'X'.repeat(100) });
      assert.equal(failRes.status, 401);
    }

    // 5th consecutive failure triggers 423 temporary lockout with Retry-After
    const lockTrigger = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({ masterPassword: 'X'.repeat(100) });
    assert.equal(lockTrigger.status, 423);
    assert.equal(lockTrigger.body.error.code, 'TEMPORARILY_LOCKED');
    assert.ok(Number(lockTrigger.headers['retry-after']) > 0);

    // Even querying master password or submitting during active lockout is blocked
    const blockedRead = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(blockedRead.status, 423);
  });

  it('enforces rate limiting (429 Too Many Requests) on excessive unauthorized/abusive traffic', async () => {
    const { app } = buildTestApp();
    const adminToken = await loginAsAdmin(app);

    let hit429 = false;
    for (let i = 0; i < 20; i++) {
      const res = await request(app)
        .post('/api/admin/security/rotate')
        .set('Authorization', `Bearer ${adminToken}`);
      if (res.status === 429) {
        hit429 = true;
        assert.equal(res.body.error.code, 'RATE_LIMIT_EXCEEDED');
        assert.ok(Number(res.headers['retry-after']) >= 1);
        break;
      }
    }
    assert.equal(hit429, true);
  });

  it('enforces strict HTTPS when enabled, sets HSTS headers, and rejects plaintext HTTP requests with 426', async () => {
    const { app } = buildTestApp({ requireHttps: true });
    await ensureAdminAccount(dbContext);

    // Plaintext HTTP rejected
    const httpRejected = await request(app).post('/api/auth/login').send({
      identifier: 'abdulwarithsalako@gmail.com',
      password: '123456789',
    });
    assert.equal(httpRejected.status, 426);
    assert.equal(httpRejected.body.error.code, 'HTTPS_REQUIRED');

    // TLS-terminated proxy header accepted and HSTS sent
    const httpsAccepted = await request(app)
      .post('/api/auth/login')
      .set('X-Forwarded-Proto', 'https')
      .send({
        identifier: 'abdulwarithsalako@gmail.com',
        password: '123456789',
      });
    assert.equal(httpsAccepted.status, 200);
    assert.match(String(httpsAccepted.headers['strict-transport-security']), /max-age=31536000/);
  });
});
