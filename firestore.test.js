const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "adisasalako@gmail.com";
const FAKE_ADMIN_UID = "fake_admin_uid_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sha256Hex(input) {
  return crypto.createHash("sha256").update(input, "utf8").digest("hex");
}

function adminContext(uid = ADMIN_UID, email = ADMIN_EMAIL, emailVerified = true) {
  return testEnv.authenticatedContext(uid, {
    email,
    email_verified: emailVerified,
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write /users or security collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("admin_security_vault").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("admin_clearances").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("security_events").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      memberId: "RM-2026-1001",
      fullName: "Alice",
      role: "MEMBER",
      emailVerified: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create and update own profile, rejects role escalation and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      memberId: "RM-2026-1001",
      fullName: "Adisa Salako",
      role: "MEMBER",
      emailVerified: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      emailVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject role escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      memberId: "RM-2026-1001",
      fullName: "Adisa Salako",
      role: "MEMBER",
      emailVerified: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user access to /users/{otherUid} is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      memberId: "RM-2026-1002",
      fullName: "Bob User",
      role: "MEMBER",
      emailVerified: true,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ fullName: "Hijack" }));
});

test("Non-admin member and unverified admin email cannot access admin vault, clearances, or admins", async () => {
  const memberDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "member@preciousmoney.app",
    email_verified: true,
  }).firestore();

  const digest = sha256Hex("rot-1:" + "A".repeat(100));
  const now = new Date(Date.now() - 1000);

  await assertFails(
    memberDb.collection("admins").doc(ALICE_UID).set({
      adminUid: ALICE_UID,
      email: "member@preciousmoney.app",
      memberId: "RM-ADMIN-999",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    memberDb.collection("admin_security_vault").doc(ALICE_UID).set({
      adminUid: ALICE_UID,
      rotationId: "rot-1",
      passwordDigest: digest,
      passwordLength: 100,
      rotationIntervalSeconds: 10,
      status: "ACTIVE",
      issuedAt: now,
      updatedAt: now,
    })
  );

  await assertFails(memberDb.collection("admin_security_vault").doc(ADMIN_UID).get());
  await assertFails(memberDb.collection("admin_clearances").doc(ADMIN_UID).get());
  await assertFails(memberDb.collection("security_lockouts").doc(ADMIN_UID).get());
  await assertFails(memberDb.collection("security_events").get());

  // Unverified allowlisted email token must ALSO be rejected!
  const unverifiedAdminDb = adminContext(FAKE_ADMIN_UID, ADMIN_EMAIL, false).firestore();
  await assertFails(
    unverifiedAdminDb.collection("admins").doc(FAKE_ADMIN_UID).set({
      adminUid: FAKE_ADMIN_UID,
      email: ADMIN_EMAIL,
      memberId: "RM-ADMIN-FAKE",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authorized admin can register vault digest, consume atomically within 10s, and anti-replay blocks reuse", async () => {
  const db = adminContext(ADMIN_UID, ADMIN_EMAIL, true).firestore();
  const t0 = new Date(Date.now() - 1500);
  const rot1 = "rot-valid-001";
  const digest1 = sha256Hex(`${rot1}:` + "X".repeat(100));

  // 1. Register admin record
  await assertSucceeds(
    db.collection("admins").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      email: ADMIN_EMAIL,
      memberId: "RM-ADMIN-0001",
      role: "ADMIN",
      active: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // 2. Create active 100-char digest slot
  await assertSucceeds(
    db.collection("admin_security_vault").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      rotationId: rot1,
      passwordDigest: digest1,
      passwordLength: 100,
      rotationIntervalSeconds: 10,
      status: "ACTIVE",
      issuedAt: t0,
      updatedAt: t0,
    })
  );

  // 3. Direct clearance write WITHOUT consuming vault + anti-replay must FAIL
  await assertFails(
    db.collection("admin_clearances").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      clearanceToken: "clr-token-bypass-123456",
      rotationId: rot1,
      status: "ACTIVE",
      expiresInSeconds: 900,
      issuedAt: t0,
      expiresAt: new Date(Date.now() + 900_000),
      updatedAt: t0,
    })
  );

  // 4. Atomic batch: consume vault + insert consumed_rotations + grant clearance + audit log
  const commitNow = new Date(Date.now() - 500);
  const batch = db.batch();
  batch.set(db.collection("consumed_rotations").doc(rot1), {
    rotationId: rot1,
    adminUid: ADMIN_UID,
    consumedAt: commitNow,
  });
  batch.update(db.collection("admin_security_vault").doc(ADMIN_UID), {
    status: "CONSUMED",
    updatedAt: commitNow,
  });
  batch.set(db.collection("admin_clearances").doc(ADMIN_UID), {
    adminUid: ADMIN_UID,
    clearanceToken: "clr-token-valid-12345678",
    rotationId: rot1,
    status: "ACTIVE",
    expiresInSeconds: 900,
    issuedAt: commitNow,
    expiresAt: new Date(Date.now() + 900_000),
    updatedAt: commitNow,
  });
  batch.set(db.collection("security_events").doc("evt-clearance-001"), {
    eventId: "evt-clearance-001",
    actorUid: ADMIN_UID,
    memberId: "RM-ADMIN-0001",
    eventType: "MASTER_SECURITY_VERIFIED",
    severity: "INFO",
    route: "firebase://admin_clearances",
    details: "Verified 100-char rotating password via Firestore atomic rules.",
    createdAt: commitNow,
  });
  await assertSucceeds(batch.commit());

  // 5. Anti-replay: reusing rot1 must FAIL
  await assertFails(
    db.collection("consumed_rotations").doc(rot1).set({
      rotationId: rot1,
      adminUid: ADMIN_UID,
      consumedAt: new Date(),
    })
  );

  // 6. Immutable audit log cannot be modified or deleted even by admin
  await assertFails(
    db.collection("security_events").doc("evt-clearance-001").update({
      details: "Tampered audit log",
    })
  );
  await assertFails(
    db.collection("security_events").doc("evt-clearance-001").delete()
  );
});

test("Expired (>10s) vault rotation is rejected by server-side Firestore Rules and lockouts cannot be bypassed", async () => {
  const db = adminContext(ADMIN_UID, ADMIN_EMAIL, true).firestore();
  const expiredIssued = new Date(Date.now() - 15_000); // 15 seconds ago (>10s)
  const rotExpired = "rot-expired-002";
  const digestExpired = sha256Hex(`${rotExpired}:` + "Y".repeat(100));

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admin_security_vault").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      rotationId: rotExpired,
      passwordDigest: digestExpired,
      passwordLength: 100,
      rotationIntervalSeconds: 10,
      status: "ACTIVE",
      issuedAt: expiredIssued,
      updatedAt: expiredIssued,
    });
  });

  // Attempting to consume expired vault slot must FAIL because issuedAt + 10s < request.time
  const now = new Date(Date.now() - 200);
  const expiredBatch = db.batch();
  expiredBatch.set(db.collection("consumed_rotations").doc(rotExpired), {
    rotationId: rotExpired,
    adminUid: ADMIN_UID,
    consumedAt: now,
  });
  expiredBatch.update(db.collection("admin_security_vault").doc(ADMIN_UID), {
    status: "CONSUMED",
    updatedAt: now,
  });
  expiredBatch.set(db.collection("admin_clearances").doc(ADMIN_UID), {
    adminUid: ADMIN_UID,
    clearanceToken: "clr-token-expired-123456",
    rotationId: rotExpired,
    status: "ACTIVE",
    expiresInSeconds: 900,
    issuedAt: now,
    expiresAt: new Date(Date.now() + 900_000),
    updatedAt: now,
  });
  await assertFails(expiredBatch.commit());

  // Lockout enforcement: once locked out, cannot clear lockout before lockedUntil or rotate vault
  await assertSucceeds(
    db.collection("security_lockouts").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      failedAttempts: 5,
      isLocked: true,
      lockDurationSeconds: 60,
      lockedUntil: new Date(Date.now() + 60_000),
      updatedAt: now,
    })
  );

  // Tampering to clear lockout early must FAIL
  await assertFails(
    db.collection("security_lockouts").doc(ADMIN_UID).update({
      failedAttempts: 0,
      isLocked: false,
      lockDurationSeconds: 0,
      lockedUntil: now,
      updatedAt: now,
    })
  );

  // Rotating vault while locked out must FAIL
  const rotBlocked = "rot-blocked-003";
  await assertFails(
    db.collection("admin_security_vault").doc(ADMIN_UID).update({
      rotationId: rotBlocked,
      passwordDigest: sha256Hex(`${rotBlocked}:` + "Z".repeat(100)),
      status: "ACTIVE",
      issuedAt: now,
      updatedAt: now,
    })
  );
});
