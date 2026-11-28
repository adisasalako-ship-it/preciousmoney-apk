import assert from 'node:assert/strict';
import { afterEach, beforeEach, describe, it } from 'node:test';
import request from 'supertest';
import { eq } from 'drizzle-orm';
import { createApp } from '../src/app.js';
import { createDatabase, type DatabaseContext } from '../src/db/index.js';
import { ensureAdminAccount } from '../src/db/seed.js';
import { emailVerificationCodes, notifications, users, wallets } from '../src/db/schema.js';
import type { EmailSender, SendVerificationCodeParams } from '../src/services/email.service.js';

describe('ROYALMONEY Authentication API (/api/auth)', () => {
  let dbContext: DatabaseContext;
  let app: ReturnType<typeof createApp>['app'];
  let stopApp: (() => void) | null = null;
  let sentEmails: SendVerificationCodeParams[];

  beforeEach(() => {
    dbContext = createDatabase(':memory:');
    sentEmails = [];
    const spySender: EmailSender = {
      async sendVerificationCode(params) {
        sentEmails.push(params);
      },
    };
    const created = createApp(dbContext, spySender);
    app = created.app;
    stopApp = created.stop;
  });

  afterEach(() => {
    stopApp?.();
    stopApp = null;
    dbContext.sqlite.close();
  });

  async function registerAndVerify(params: {
    fullName: string;
    phone: string;
    email: string;
    password: string;
  }): Promise<string> {
    const reg = await request(app).post('/api/auth/register').send({
      ...params,
      confirmPassword: params.password,
    });
    assert.equal(reg.status, 201);
    const code = sentEmails[sentEmails.length - 1]?.code;
    assert.ok(code && /^\d{7}$/.test(code));

    const ver = await request(app).post('/api/auth/verify-email').send({
      email: params.email,
      code,
    });
    assert.equal(ver.status, 200);
    return ver.body.data.token as string;
  }

  it('POST /api/auth/register sends 7-digit Gmail code, stores bcrypt hashes, and activates account after /verify-email', async () => {
    const res = await request(app)
      .post('/api/auth/register')
      .send({
        fullName: 'Adaeze Okafor',
        phone: '+234 801 234 5678',
        email: 'Adaeze@gmail.com',
        password: 'RoyalPassword1',
        confirmPassword: 'RoyalPassword1',
        role: 'admin', // Must be ignored; public registration always creates 'member'
      });

    assert.equal(res.status, 201);
    assert.equal(res.body.success, true);
    assert.equal(res.body.data.requiresEmailVerification, true);
    assert.equal(res.body.data.email, 'adaeze@gmail.com');
    assert.equal('token' in res.body.data, false);

    assert.equal(sentEmails.length, 1);
    const code = sentEmails[0].code;
    assert.match(code, /^\d{7}$/);

    // Unverified login must be blocked with 403 EMAIL_NOT_VERIFIED
    const unverifiedLogin = await request(app).post('/api/auth/login').send({
      identifier: 'adaeze@gmail.com',
      password: 'RoyalPassword1',
    });
    assert.equal(unverifiedLogin.status, 403);
    assert.equal(unverifiedLogin.body.error.code, 'EMAIL_NOT_VERIFIED');

    // Verify with the 7-digit code
    const verifyRes = await request(app).post('/api/auth/verify-email').send({
      email: 'adaeze@gmail.com',
      code,
    });

    assert.equal(verifyRes.status, 200);
    assert.equal(verifyRes.body.success, true);
    assert.ok(
      typeof verifyRes.body.data.token === 'string' &&
        verifyRes.body.data.token.split('.').length === 3
    );
    assert.equal(verifyRes.body.data.tokenType, 'Bearer');

    const returnedUser = verifyRes.body.data.user;
    assert.equal(returnedUser.email, 'adaeze@gmail.com');
    assert.equal(returnedUser.phone, '+2348012345678');
    assert.equal(returnedUser.role, 'member');
    assert.equal(returnedUser.status, 'active');
    assert.equal(returnedUser.emailVerified, true);
    assert.equal(returnedUser.wallet.balance, 0);
    assert.equal('passwordHash' in returnedUser, false);
    assert.equal('password_hash' in returnedUser, false);

    // Verify bcrypt hashes, wallet, and welcome notification in SQLite
    const dbUser = dbContext.db
      .select()
      .from(users)
      .where(eq(users.id, returnedUser.id))
      .get();
    assert.ok(dbUser);
    assert.equal(dbUser.emailVerified, true);
    assert.ok(dbUser.passwordHash.startsWith('$2b$') || dbUser.passwordHash.startsWith('$2a$'));

    const codeRows = dbContext.db
      .select()
      .from(emailVerificationCodes)
      .where(eq(emailVerificationCodes.userId, returnedUser.id))
      .all();
    assert.equal(codeRows.length, 1);
    assert.ok(codeRows[0].codeHash.startsWith('$2b$') || codeRows[0].codeHash.startsWith('$2a$'));
    assert.notEqual(codeRows[0].codeHash, code);
    assert.ok(codeRows[0].usedAt !== null);

    const dbWallet = dbContext.db
      .select()
      .from(wallets)
      .where(eq(wallets.userId, returnedUser.id))
      .get();
    assert.equal(dbWallet?.balance, 0);

    const welcomeNotes = dbContext.db
      .select()
      .from(notifications)
      .where(eq(notifications.userId, returnedUser.id))
      .all();
    assert.equal(welcomeNotes.length, 1);
  });

  it('POST /api/auth/verify-email and /resend-verification reject invalid codes and support resend', async () => {
    await request(app).post('/api/auth/register').send({
      fullName: 'Kemi Adeyemi',
      phone: '+2348022223333',
      email: 'kemi@gmail.com',
      password: 'StrongPassword1',
      confirmPassword: 'StrongPassword1',
    });

    const firstCode = sentEmails[0].code;
    const wrongCode = firstCode === '1000000' ? '1000001' : '1000000';

    // Non-7-digit format rejected
    const shortRes = await request(app).post('/api/auth/verify-email').send({
      email: 'kemi@gmail.com',
      code: '123456',
    });
    assert.equal(shortRes.status, 400);

    // Wrong 7-digit code rejected
    const badRes = await request(app).post('/api/auth/verify-email').send({
      email: 'kemi@gmail.com',
      code: wrongCode,
    });
    assert.equal(badRes.status, 401);

    // Resend fresh 7-digit code
    const resendRes = await request(app).post('/api/auth/resend-verification').send({
      email: 'kemi@gmail.com',
    });
    assert.equal(resendRes.status, 200);
    assert.equal(sentEmails.length, 2);
    const secondCode = sentEmails[1].code;
    assert.match(secondCode, /^\d{7}$/);

    // Old code is now invalidated; new code succeeds
    const okRes = await request(app).post('/api/auth/verify-email').send({
      email: 'kemi@gmail.com',
      code: secondCode,
    });
    assert.equal(okRes.status, 200);
  });

  it('POST /api/auth/register rejects mismatched passwords, weak passwords, and duplicate email/phone', async () => {
    const weakRes = await request(app).post('/api/auth/register').send({
      fullName: 'Weak User',
      phone: '+2348099988877',
      email: 'weak@gmail.com',
      password: 'short',
      confirmPassword: 'short',
    });
    assert.equal(weakRes.status, 400);

    const mismatchRes = await request(app).post('/api/auth/register').send({
      fullName: 'Mismatch User',
      phone: '+2348099988877',
      email: 'mismatch@gmail.com',
      password: 'StrongPassword1',
      confirmPassword: 'OtherPassword1',
    });
    assert.equal(mismatchRes.status, 400);

    const okRes = await request(app).post('/api/auth/register').send({
      fullName: 'First User',
      phone: '+2348011112222',
      email: 'first@gmail.com',
      password: 'StrongPassword1',
      confirmPassword: 'StrongPassword1',
    });
    assert.equal(okRes.status, 201);

    const dupEmailRes = await request(app).post('/api/auth/register').send({
      fullName: 'Second User',
      phone: '+2348033334444',
      email: 'first@gmail.com',
      password: 'StrongPassword1',
      confirmPassword: 'StrongPassword1',
    });
    assert.equal(dupEmailRes.status, 409);

    const dupPhoneRes = await request(app).post('/api/auth/register').send({
      fullName: 'Third User',
      phone: '+2348011112222',
      email: 'third@gmail.com',
      password: 'StrongPassword1',
      confirmPassword: 'StrongPassword1',
    });
    assert.equal(dupPhoneRes.status, 409);
  });

  it('POST /api/auth/login authenticates verified user via email or phone, respects rememberMe, and blocks suspended users', async () => {
    await registerAndVerify({
      fullName: 'Chidi Nwosu',
      phone: '+2348055566677',
      email: 'chidi@gmail.com',
      password: 'RoyalMember1',
    });

    const wrongPass = await request(app).post('/api/auth/login').send({
      identifier: 'chidi@gmail.com',
      password: 'WrongPassword1',
    });
    assert.equal(wrongPass.status, 401);

    const emailLogin = await request(app).post('/api/auth/login').send({
      identifier: 'chidi@gmail.com',
      password: 'RoyalMember1',
      rememberMe: false,
    });
    assert.equal(emailLogin.status, 200);
    assert.equal(emailLogin.body.data.expiresInSeconds, 86400);

    const phoneLogin = await request(app).post('/api/auth/login').send({
      identifier: '+234 805 556 6677',
      password: 'RoyalMember1',
      rememberMe: true,
    });
    assert.equal(phoneLogin.status, 200);
    assert.equal(phoneLogin.body.data.expiresInSeconds, 30 * 86400);

    // Suspend user in SQLite and verify login is blocked
    dbContext.db
      .update(users)
      .set({ status: 'suspended' })
      .where(eq(users.email, 'chidi@gmail.com'))
      .run();

    const suspendedLogin = await request(app).post('/api/auth/login').send({
      identifier: 'chidi@gmail.com',
      password: 'RoyalMember1',
    });
    assert.equal(suspendedLogin.status, 403);
  });

  it('GET /api/auth/me returns profile with Bearer JWT and POST /api/auth/logout permanently revokes the token in SQLite', async () => {
    const token = await registerAndVerify({
      fullName: 'Zainab Bello',
      phone: '+2348077788899',
      email: 'zainab@gmail.com',
      password: 'RoyalMember2',
    });

    // Missing token -> 401
    const unauthRes = await request(app).get('/api/auth/me');
    assert.equal(unauthRes.status, 401);

    // Valid token -> 200
    const meRes = await request(app)
      .get('/api/auth/me')
      .set('Authorization', `Bearer ${token}`);
    assert.equal(meRes.status, 200);
    assert.equal(meRes.body.data.user.email, 'zainab@gmail.com');
    assert.equal(meRes.body.data.user.emailVerified, true);
    assert.equal(meRes.body.data.user.wallet.balance, 0);

    // Logout -> 200 and revokes token in SQLite
    const logoutRes = await request(app)
      .post('/api/auth/logout')
      .set('Authorization', `Bearer ${token}`);
    assert.equal(logoutRes.status, 200);

    // Re-using revoked token -> 401
    const afterLogoutMe = await request(app)
      .get('/api/auth/me')
      .set('Authorization', `Bearer ${token}`);
    assert.equal(afterLogoutMe.status, 401);
  });

  it('ensureAdminAccount seeds verified admin abdulwarithsalako@gmail.com who can sign in via POST /api/auth/login', async () => {
    await ensureAdminAccount(dbContext);

    const adminLogin = await request(app).post('/api/auth/login').send({
      identifier: 'abdulwarithsalako@gmail.com',
      password: '123456789',
    });

    assert.equal(adminLogin.status, 200);
    assert.equal(adminLogin.body.data.user.email, 'abdulwarithsalako@gmail.com');
    assert.equal(adminLogin.body.data.user.role, 'admin');
    assert.equal(adminLogin.body.data.user.emailVerified, true);
  });
});
