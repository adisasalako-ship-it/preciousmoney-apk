import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { afterEach, beforeEach, describe, it } from 'node:test';
import request from 'supertest';
import { createApp } from '../src/app.js';
import { createDatabase, type DatabaseContext } from '../src/db/index.js';
import { ensureAdminAccount } from '../src/db/seed.js';
import type { EmailSender, SendVerificationCodeParams } from '../src/services/email.service.js';
import type {
  FirebaseIdTokenVerifier,
  FirebaseVerifiedIdentity,
} from '../src/services/firebaseAuth.service.js';
import { UnauthorizedError } from '../src/utils/errors.js';

describe('ROYALMONEY Firebase Auth, Admin Auth, Contributions, Payments & Transactions API', () => {
  let dbContext: DatabaseContext;
  let sentEmails: SendVerificationCodeParams[];
  let tokenRegistry: Map<string, FirebaseVerifiedIdentity>;
  const cleanupHandles: Array<() => void> = [];

  beforeEach(() => {
    dbContext = createDatabase(':memory:');
    sentEmails = [];
    tokenRegistry = new Map();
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
    const fakeVerifier: FirebaseIdTokenVerifier = {
      async verifyIdToken(idToken: string): Promise<FirebaseVerifiedIdentity> {
        const hit = tokenRegistry.get(idToken.trim());
        if (!hit) {
          throw new UnauthorizedError('Invalid Firebase test token.');
        }
        return hit;
      },
    };
    const handle = createApp(dbContext, spySender, {
      firebaseVerifier: fakeVerifier,
      ...options,
    });
    cleanupHandles.push(handle.stop);
    return handle;
  }

  async function registerAndLoginMember(
    app: ReturnType<typeof createApp>['app'],
    params: { fullName: string; phone: string; email: string; password: string }
  ): Promise<{ token: string; userId: number; memberId: string }> {
    const reg = await request(app).post('/api/auth/register').send({
      ...params,
      confirmPassword: params.password,
    });
    assert.equal(reg.status, 201);
    const code = sentEmails[sentEmails.length - 1]?.code;
    assert.ok(code);
    const ver = await request(app).post('/api/auth/verify-email').send({
      email: params.email,
      code,
    });
    assert.equal(ver.status, 200);
    return {
      token: ver.body.data.token as string,
      userId: ver.body.data.user.id as number,
      memberId: ver.body.data.user.memberId as string,
    };
  }

  async function loginAdminWithClearance(app: ReturnType<typeof createApp>['app']) {
    await ensureAdminAccount(dbContext);
    const loginRes = await request(app).post('/api/auth/admin/login').send({
      identifier: 'abdulwarithsalako@gmail.com',
      password: '123456789',
    });
    assert.equal(loginRes.status, 200);
    const adminToken = loginRes.body.data.token as string;

    const passRes = await request(app)
      .get('/api/admin/security/master-password')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(passRes.status, 200);
    const masterPassword = passRes.body.data.masterPassword as string;

    const verifyRes = await request(app)
      .post('/api/admin/security/verify-master-password')
      .set('Authorization', `Bearer ${adminToken}`)
      .send({
        masterPassword,
        nonce: crypto.randomBytes(12).toString('hex'),
        timestampMs: Date.now(),
      });
    assert.equal(verifyRes.status, 200);
    return {
      adminToken,
      clearanceToken: verifyRes.body.data.clearanceToken as string,
    };
  }

  it('verifies Firebase Auth ID tokens, links existing accounts preserving wallet balance, provisions new Firebase members, and enforces UID consistency on /api/auth/verify', async () => {
    const { app } = buildTestApp();
    const existing = await registerAndLoginMember(app, {
      fullName: 'Tunde Bakare',
      phone: '+2348011122233',
      email: 'tunde@gmail.com',
      password: 'MemberPass1',
    });

    // Credit wallet directly to verify preservation after Firebase linking
    dbContext.sqlite
      .prepare('UPDATE wallets SET balance = 550000 WHERE user_id = ?')
      .run(existing.userId);

    tokenRegistry.set('firebase-id-token-tunde-0001', {
      uid: 'firebase-uid-tunde-001',
      email: 'tunde@gmail.com',
      emailVerified: true,
      phoneNumber: '+2348011122233',
      name: 'Tunde Bakare',
      signInProvider: 'password',
    });

    const fbRes = await request(app).post('/api/auth/firebase/verify').send({
      idToken: 'firebase-id-token-tunde-0001',
      rememberMe: true,
    });
    assert.equal(fbRes.status, 200);
    assert.equal(fbRes.body.data.user.id, existing.userId);
    assert.equal(fbRes.body.data.user.firebaseUid, 'firebase-uid-tunde-001');
    assert.equal(fbRes.body.data.user.wallet.balance, 550000);

    // Session GET /api/auth/verify confirms claims and profile
    const sessionToken = fbRes.body.data.token as string;
    const getVerify = await request(app)
      .get('/api/auth/verify')
      .set('Authorization', `Bearer ${sessionToken}`);
    assert.equal(getVerify.status, 200);
    assert.equal(getVerify.body.data.authenticated, true);
    assert.equal(getVerify.body.data.claims.userId, existing.userId);

    // POST /api/auth/verify rejects mismatched Firebase UID & logs CRITICAL event
    tokenRegistry.set('firebase-id-token-other-0009', {
      uid: 'firebase-uid-attacker-999',
      email: 'attacker@gmail.com',
      emailVerified: true,
      phoneNumber: null,
      name: 'Other User',
      signInProvider: 'phone',
    });

    const mismatchRes = await request(app)
      .post('/api/auth/verify')
      .set('Authorization', `Bearer ${sessionToken}`)
      .send({ firebaseIdToken: 'firebase-id-token-other-0009' });
    assert.equal(mismatchRes.status, 403);

    const mismatchEvent = dbContext.sqlite
      .prepare<[], { event_type: string; severity: string }>(
        `SELECT event_type, severity FROM security_events WHERE event_type = 'FIREBASE_UID_MISMATCH' LIMIT 1`
      )
      .get();
    assert.equal(mismatchEvent?.severity, 'CRITICAL');

    // First-time Firebase phone-auth member provisioning
    tokenRegistry.set('firebase-id-token-new-phone-0002', {
      uid: 'firebase-uid-new-phone-002',
      email: null,
      emailVerified: false,
      phoneNumber: '+2348099911122',
      name: 'Ngozi Eze',
      signInProvider: 'phone',
    });

    const newProvision = await request(app).post('/api/auth/firebase/verify').send({
      idToken: 'firebase-id-token-new-phone-0002',
      desiredDailyAmountKobo: 250000,
    });
    assert.equal(newProvision.status, 200);
    assert.equal(newProvision.body.data.user.fullName, 'Ngozi Eze');
    assert.equal(newProvision.body.data.user.role, 'member');
    assert.equal(newProvision.body.data.user.firebaseUid, 'firebase-uid-new-phone-002');
    assert.equal(newProvision.body.data.user.desiredDailyAmountKobo, 250000);
  });

  it('POST /api/auth/admin/login authenticates admin via password or Firebase ID token, rejects members with CRITICAL log, and enforces brute-force lockout', async () => {
    const { app } = buildTestApp();
    await ensureAdminAccount(dbContext);
    await registerAndLoginMember(app, {
      fullName: 'Regular Member',
      phone: '+2348034445555',
      email: 'memberonly@gmail.com',
      password: 'MemberPassword1',
    });

    // Member attempting admin login -> 403 + CRITICAL event
    const memberTry = await request(app).post('/api/auth/admin/login').send({
      identifier: 'memberonly@gmail.com',
      password: 'MemberPassword1',
    });
    assert.equal(memberTry.status, 403);

    const unauthEvent = dbContext.sqlite
      .prepare<[], { event_type: string; severity: string }>(
        `SELECT event_type, severity FROM security_events WHERE event_type = 'UNAUTHORIZED_ADMIN_LOGIN_ATTEMPT' LIMIT 1`
      )
      .get();
    assert.equal(unauthEvent?.severity, 'CRITICAL');

    // Repeated wrong credentials trigger 423 lockout on the 5th failure
    for (let attempt = 1; attempt <= 4; attempt++) {
      const bad = await request(app).post('/api/auth/admin/login').send({
        identifier: 'abdulwarithsalako@gmail.com',
        password: 'wrong-password-1',
      });
      assert.equal(bad.status, 401);
    }
    const lockoutRes = await request(app).post('/api/auth/admin/login').send({
      identifier: 'abdulwarithsalako@gmail.com',
      password: 'wrong-password-1',
    });
    assert.equal(lockoutRes.status, 423);

    // Firebase ID token login works for linked admin (using a fresh IP header to avoid test-IP lockout overlap)
    tokenRegistry.set('firebase-id-token-admin-0001', {
      uid: 'firebase-admin-uid-001',
      email: 'abdulwarithsalako@gmail.com',
      emailVerified: true,
      phoneNumber: '+2348000000000',
      name: 'ROYALMONEY Admin',
      signInProvider: 'password',
    });

    const fbAdminLogin = await request(app)
      .post('/api/auth/admin/login')
      .set('X-Forwarded-For', '10.10.20.30')
      .send({
        firebaseIdToken: 'firebase-id-token-admin-0001',
      });
    assert.equal(fbAdminLogin.status, 200);
    assert.equal(fbAdminLogin.body.data.user.role, 'admin');
    assert.equal(fbAdminLogin.body.data.requiresMasterSecurityClearance, true);
  });

  it('manages contribution records, minimum ₦1,000 enforcement, duplicate guards, 31-day streak, and clearance-gated payment verification with atomic wallet credit', async () => {
    const { app } = buildTestApp();
    const member = await registerAndLoginMember(app, {
      fullName: 'Amina Yusuf',
      phone: '+2348045556666',
      email: 'amina@gmail.com',
      password: 'MemberPass1',
    });
    const { adminToken, clearanceToken } = await loginAdminWithClearance(app);

    const progsRes = await request(app)
      .get('/api/contributions/programmes')
      .set('Authorization', `Bearer ${member.token}`);
    assert.equal(progsRes.status, 200);
    assert.ok(progsRes.body.data.programmes.length >= 1);
    const programmeId = progsRes.body.data.programmes[0].id as number;

    const banksRes = await request(app)
      .get('/api/contributions/bank-accounts')
      .set('Authorization', `Bearer ${member.token}`);
    assert.equal(banksRes.status, 200);
    assert.ok(banksRes.body.data.bankAccounts.length >= 1);

    // Enforce minimum ₦1,000 (100,000 kobo)
    const tooSmall = await request(app)
      .post('/api/contributions')
      .set('Authorization', `Bearer ${member.token}`)
      .send({
        programmeId,
        amountKobo: 50_000,
        contributionDate: '2026-11-01',
        transferReference: 'RM-REF-SMALL-01',
        transferBankName: 'GTBank',
        receiptImage: 'receipt://small.png',
      });
    assert.equal(tooSmall.status, 400);

    // Submit valid contribution (₦2,500 = 250,000 kobo)
    const createRes = await request(app)
      .post('/api/contributions')
      .set('Authorization', `Bearer ${member.token}`)
      .send({
        programmeId,
        amountKobo: 250_000,
        contributionDate: '2026-11-01',
        transferReference: 'RM-REF-20261101-A',
        transferBankName: 'GTBank',
        receiptImage: 'receipt://day1.png',
      });
    assert.equal(createRes.status, 201);
    const receiptId = createRes.body.data.paymentReceipt.receiptId as number;
    assert.equal(createRes.body.data.contribution.status, 'pending');

    // Duplicate same-day contribution rejected with 409
    const dupDay = await request(app)
      .post('/api/contributions')
      .set('Authorization', `Bearer ${member.token}`)
      .send({
        programmeId,
        amountKobo: 250_000,
        contributionDate: '2026-11-01',
        transferReference: 'RM-REF-20261101-B',
        transferBankName: 'GTBank',
        receiptImage: 'receipt://day1-dup.png',
      });
    assert.equal(dupDay.status, 409);

    // Duplicate transfer reference rejected with 409
    const dupRef = await request(app)
      .post('/api/contributions')
      .set('Authorization', `Bearer ${member.token}`)
      .send({
        programmeId,
        amountKobo: 250_000,
        contributionDate: '2026-11-02',
        transferReference: 'RM-REF-20261101-A',
        transferBankName: 'GTBank',
        receiptImage: 'receipt://day2-dupref.png',
      });
    assert.equal(dupRef.status, 409);

    // Pending payments queue blocked without 100-char rotating master password clearance
    const noClearancePending = await request(app)
      .get('/api/payments/pending')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(noClearancePending.status, 403);

    const pendingQueue = await request(app)
      .get('/api/payments/pending')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken);
    assert.equal(pendingQueue.status, 200);
    assert.equal(pendingQueue.body.data.payments.length, 1);
    assert.equal(pendingQueue.body.data.payments[0].receiptId, receiptId);

    // Verify endpoint also blocked without clearance token
    const verifyNoClearance = await request(app)
      .post(`/api/payments/${receiptId}/verify`)
      .set('Authorization', `Bearer ${adminToken}`)
      .send({ decision: 'approve' });
    assert.equal(verifyNoClearance.status, 403);

    // Admin approves payment -> wallet atomically credited 250,000 kobo
    const approveRes = await request(app)
      .post(`/api/payments/${receiptId}/verify`)
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ decision: 'approve' });
    assert.equal(approveRes.status, 200);
    assert.equal(approveRes.body.data.status, 'approved');
    assert.equal(approveRes.body.data.newWalletBalanceKobo, 250_000);

    // Double verification blocked with 409 Conflict
    const doubleVerify = await request(app)
      .post(`/api/payments/${receiptId}/verify`)
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ decision: 'approve' });
    assert.equal(doubleVerify.status, 409);

    // Submit day 2 contribution and reject it (wallet must remain 250,000 kobo)
    const day2Res = await request(app)
      .post('/api/contributions')
      .set('Authorization', `Bearer ${member.token}`)
      .send({
        programmeId,
        amountKobo: 250_000,
        contributionDate: '2026-11-02',
        transferReference: 'RM-REF-20261102-A',
        transferBankName: 'GTBank',
        receiptImage: 'receipt://day2.png',
      });
    assert.equal(day2Res.status, 201);
    const day2ReceiptId = day2Res.body.data.paymentReceipt.receiptId as number;

    const rejectMissingReason = await request(app)
      .post(`/api/payments/${day2ReceiptId}/verify`)
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ decision: 'reject' });
    assert.equal(rejectMissingReason.status, 400);

    const rejectOk = await request(app)
      .post(`/api/payments/${day2ReceiptId}/verify`)
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ decision: 'reject', rejectionReason: 'Reference could not be matched.' });
    assert.equal(rejectOk.status, 200);
    assert.equal(rejectOk.body.data.status, 'rejected');
    assert.equal(rejectOk.body.data.newWalletBalanceKobo, 250_000);

    // Check streak summary (1 approved day out of 31-day cycle)
    const streakRes = await request(app)
      .get('/api/contributions/streak')
      .set('Authorization', `Bearer ${member.token}`);
    assert.equal(streakRes.status, 200);
    assert.equal(streakRes.body.data.streak.currentStreak, 1);
    assert.equal(streakRes.body.data.streak.maxCycleDays, 31);
    assert.equal(streakRes.body.data.streak.totalApprovedKobo, 250_000);
  });

  it('enforces transaction isolation, withdrawal balance checks, and clearance-gated admin transaction decisions', async () => {
    const { app } = buildTestApp();
    const memberA = await registerAndLoginMember(app, {
      fullName: 'Seyi Ogunleye',
      phone: '+2348061112222',
      email: 'seyi@gmail.com',
      password: 'MemberPass1',
    });
    const memberB = await registerAndLoginMember(app, {
      fullName: 'Bola Tinubu-Mock',
      phone: '+2348063334444',
      email: 'bola@gmail.com',
      password: 'MemberPass1',
    });
    const { adminToken, clearanceToken } = await loginAdminWithClearance(app);

    // Seed wallet balance for memberA (500,000 kobo = ₦5,000)
    dbContext.sqlite
      .prepare('UPDATE wallets SET balance = 500000 WHERE user_id = ?')
      .run(memberA.userId);

    // Over-balance withdrawal blocked
    const overdraft = await request(app)
      .post('/api/transactions/withdrawals')
      .set('Authorization', `Bearer ${memberA.token}`)
      .send({
        amountKobo: 600_000,
        destinationBankName: 'Access Bank',
        destinationAccountName: 'Seyi Ogunleye',
        destinationAccountNumber: '0123456789',
      });
    assert.equal(overdraft.status, 400);

    // Valid withdrawal request (₦3,000 = 300,000 kobo)
    const withdrawRes = await request(app)
      .post('/api/transactions/withdrawals')
      .set('Authorization', `Bearer ${memberA.token}`)
      .send({
        amountKobo: 300_000,
        destinationBankName: 'Access Bank',
        destinationAccountName: 'Seyi Ogunleye',
        destinationAccountNumber: '0123456789',
      });
    assert.equal(withdrawRes.status, 201);
    const txId = withdrawRes.body.data.transaction.id as number;
    assert.equal(withdrawRes.body.data.transaction.transactionType, 'WITHDRAWAL');
    assert.equal(withdrawRes.body.data.transaction.status, 'pending');

    // Second withdrawal exceeding available (500k - 300k pending = 200k available) blocked
    const secondOver = await request(app)
      .post('/api/transactions/withdrawals')
      .set('Authorization', `Bearer ${memberA.token}`)
      .send({
        amountKobo: 250_000,
        destinationBankName: 'Access Bank',
        destinationAccountName: 'Seyi Ogunleye',
        destinationAccountNumber: '0123456789',
      });
    assert.equal(secondOver.status, 400);

    // Cross-user GET /api/transactions/:id blocked with 403 and logged as HIGH event
    const crossRead = await request(app)
      .get(`/api/transactions/${txId}`)
      .set('Authorization', `Bearer ${memberB.token}`);
    assert.equal(crossRead.status, 403);

    const crossEvent = dbContext.sqlite
      .prepare<[], { event_type: string; severity: string }>(
        `SELECT event_type, severity FROM security_events WHERE event_type = 'CROSS_USER_TRANSACTION_ACCESS_BLOCKED' LIMIT 1`
      )
      .get();
    assert.equal(crossEvent?.severity, 'HIGH');

    // Admin global transactions & decision gated by clearance
    const unauthAdminList = await request(app)
      .get('/api/transactions/admin/all')
      .set('Authorization', `Bearer ${adminToken}`);
    assert.equal(unauthAdminList.status, 403);

    const adminList = await request(app)
      .get('/api/transactions/admin/all')
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken);
    assert.equal(adminList.status, 200);
    assert.equal(adminList.body.data.transactions.length, 1);

    const approveTx = await request(app)
      .post(`/api/transactions/${txId}/decision`)
      .set('Authorization', `Bearer ${adminToken}`)
      .set('X-Admin-Security-Token', clearanceToken)
      .send({ decision: 'approve' });
    assert.equal(approveTx.status, 200);
    assert.equal(approveTx.body.data.transaction.status, 'approved');
    assert.equal(approveTx.body.data.newWalletBalanceKobo, 200_000);

    // Member A summary reflects approved withdrawal and remaining wallet balance
    const summaryRes = await request(app)
      .get('/api/transactions/summary')
      .set('Authorization', `Bearer ${memberA.token}`);
    assert.equal(summaryRes.status, 200);
    assert.equal(summaryRes.body.data.summary.walletBalanceKobo, 200_000);
    assert.equal(summaryRes.body.data.summary.approvedWithdrawalsKobo, 300_000);
    assert.equal(summaryRes.body.data.summary.pendingWithdrawalsKobo, 0);
  });
});
