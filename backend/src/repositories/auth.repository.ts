import type Database from 'better-sqlite3';

export type UserRole = 'member' | 'admin';
export type UserStatus = 'active' | 'suspended' | 'deactivated';

export interface UserRecord {
  id: number;
  memberId: string;
  fullName: string;
  email: string;
  phone: string;
  passwordHash: string;
  role: UserRole;
  status: UserStatus;
  emailVerified: boolean;
  firebaseUid: string | null;
  desiredDailyAmountKobo: number;
  createdAt: string;
}

export interface WalletRecord {
  id: number;
  userId: number;
  balance: number;
  updatedAt: string;
}

export interface VerificationCodeRecord {
  id: number;
  userId: number;
  email: string;
  codeHash: string;
  expiresAt: number;
  usedAt: number | null;
  attempts: number;
  createdAt: string;
}

export interface SafeUserWithWallet {
  id: number;
  memberId: string;
  fullName: string;
  email: string;
  phone: string;
  role: UserRole;
  status: UserStatus;
  emailVerified: boolean;
  firebaseUid: string | null;
  desiredDailyAmountKobo: number;
  createdAt: string;
  wallet: {
    id: number;
    balance: number;
    updatedAt: string;
  };
}

export interface CreateMemberWithVerificationInput {
  memberId: string;
  fullName: string;
  email: string;
  phone: string;
  passwordHash: string;
  codeHash: string;
  expiresAt: number;
}

export interface RotateVerificationCodeInput {
  userId: number;
  email: string;
  codeHash: string;
  expiresAt: number;
  nowMs: number;
}

interface RawUserRow {
  id: number;
  member_id: string;
  full_name: string;
  email: string;
  phone: string;
  password_hash: string;
  role: UserRole;
  status: UserStatus;
  email_verified: number;
  firebase_uid: string | null;
  desired_daily_amount_kobo: number;
  created_at: string;
}

interface RawWalletRow {
  id: number;
  user_id: number;
  balance: number;
  updated_at: string;
}

interface RawVerificationCodeRow {
  id: number;
  user_id: number;
  email: string;
  code_hash: string;
  expires_at: number;
  used_at: number | null;
  attempts: number;
  created_at: string;
}

function mapUserRow(row: RawUserRow | undefined): UserRecord | null {
  if (!row) return null;
  return {
    id: row.id,
    memberId: row.member_id,
    fullName: row.full_name,
    email: row.email,
    phone: row.phone,
    passwordHash: row.password_hash,
    role: row.role,
    status: row.status,
    emailVerified: Boolean(row.email_verified),
    firebaseUid: row.firebase_uid ?? null,
    desiredDailyAmountKobo: Number(row.desired_daily_amount_kobo ?? 100_000),
    createdAt: row.created_at,
  };
}

function mapWalletRow(row: RawWalletRow): WalletRecord {
  return {
    id: row.id,
    userId: row.user_id,
    balance: row.balance,
    updatedAt: row.updated_at,
  };
}

function mapCodeRow(row: RawVerificationCodeRow | undefined): VerificationCodeRecord | null {
  if (!row) return null;
  return {
    id: row.id,
    userId: row.user_id,
    email: row.email,
    codeHash: row.code_hash,
    expiresAt: row.expires_at,
    usedAt: row.used_at,
    attempts: row.attempts,
    createdAt: row.created_at,
  };
}

/**
 * Better-SQLite3 repository encapsulating parameterized prepared statements and atomic
 * transactions for user registration, verification codes, hashed passwords, wallets,
 * and JWT token revocation.
 */
export class BetterSqliteAuthRepository {
  private readonly stmtFindUserById: Database.Statement<[number], RawUserRow>;
  private readonly stmtFindUserByEmail: Database.Statement<[string], RawUserRow>;
  private readonly stmtFindUserByPhone: Database.Statement<[string], RawUserRow>;
  private readonly stmtFindUserByFirebaseUid: Database.Statement<[string], RawUserRow>;
  private readonly stmtFindUserByEmailOrPhone: Database.Statement<[string, string], RawUserRow>;
  private readonly stmtInsertUser: Database.Statement<
    [string, string, string, string, string, UserRole, UserStatus, number, string | null, number],
    RawUserRow
  >;
  private readonly stmtUpdatePasswordHash: Database.Statement<[string, number]>;
  private readonly stmtMarkUserVerified: Database.Statement<[number], RawUserRow>;
  private readonly stmtLinkFirebaseUid: Database.Statement<[string, number, number], RawUserRow>;

  private readonly stmtFindWalletByUserId: Database.Statement<[number], RawWalletRow>;
  private readonly stmtInsertWallet: Database.Statement<[number, number], RawWalletRow>;

  private readonly stmtInsertVerificationCode: Database.Statement<
    [number, string, string, number],
    RawVerificationCodeRow
  >;
  private readonly stmtFindLatestActiveCode: Database.Statement<[string], RawVerificationCodeRow>;
  private readonly stmtIncrementCodeAttempts: Database.Statement<[number]>;
  private readonly stmtMarkUserCodesUsed: Database.Statement<[number, number]>;

  private readonly stmtInsertNotification: Database.Statement<[number, string, string]>;
  private readonly stmtDeleteExpiredTokens: Database.Statement<[number]>;
  private readonly stmtInsertRevokedToken: Database.Statement<[string, number, number]>;
  private readonly stmtFindRevokedToken: Database.Statement<[string], { jti: string }>;

  constructor(private readonly sqlite: Database.Database) {
    this.sqlite.pragma('foreign_keys = ON');

    this.stmtFindUserById = this.sqlite.prepare<[number], RawUserRow>(
      `SELECT id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at
       FROM users WHERE id = ?`
    );
    this.stmtFindUserByEmail = this.sqlite.prepare<[string], RawUserRow>(
      `SELECT id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at
       FROM users WHERE email = ?`
    );
    this.stmtFindUserByPhone = this.sqlite.prepare<[string], RawUserRow>(
      `SELECT id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at
       FROM users WHERE phone = ?`
    );
    this.stmtFindUserByFirebaseUid = this.sqlite.prepare<[string], RawUserRow>(
      `SELECT id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at
       FROM users WHERE firebase_uid = ?`
    );
    this.stmtFindUserByEmailOrPhone = this.sqlite.prepare<[string, string], RawUserRow>(
      `SELECT id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at
       FROM users WHERE phone = ? OR email = ?`
    );
    this.stmtInsertUser = this.sqlite.prepare(
      `INSERT INTO users (member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       RETURNING id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at`
    );
    this.stmtUpdatePasswordHash = this.sqlite.prepare(
      `UPDATE users SET password_hash = ? WHERE id = ?`
    );
    this.stmtMarkUserVerified = this.sqlite.prepare<[number], RawUserRow>(
      `UPDATE users SET email_verified = 1
       WHERE id = ?
       RETURNING id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at`
    );
    this.stmtLinkFirebaseUid = this.sqlite.prepare<[string, number, number], RawUserRow>(
      `UPDATE users
       SET firebase_uid = COALESCE(firebase_uid, ?),
           email_verified = CASE WHEN ? = 1 THEN 1 ELSE email_verified END
       WHERE id = ?
       RETURNING id, member_id, full_name, email, phone, password_hash, role, status, email_verified, firebase_uid, desired_daily_amount_kobo, created_at`
    );

    this.stmtFindWalletByUserId = this.sqlite.prepare<[number], RawWalletRow>(
      `SELECT id, user_id, balance, updated_at FROM wallets WHERE user_id = ?`
    );
    this.stmtInsertWallet = this.sqlite.prepare<[number, number], RawWalletRow>(
      `INSERT INTO wallets (user_id, balance) VALUES (?, ?)
       RETURNING id, user_id, balance, updated_at`
    );

    this.stmtInsertVerificationCode = this.sqlite.prepare(
      `INSERT INTO email_verification_codes (user_id, email, code_hash, expires_at, attempts)
       VALUES (?, ?, ?, ?, 0)
       RETURNING id, user_id, email, code_hash, expires_at, used_at, attempts, created_at`
    );
    this.stmtFindLatestActiveCode = this.sqlite.prepare<[string], RawVerificationCodeRow>(
      `SELECT id, user_id, email, code_hash, expires_at, used_at, attempts, created_at
       FROM email_verification_codes
       WHERE email = ? AND used_at IS NULL
       ORDER BY id DESC
       LIMIT 1`
    );
    this.stmtIncrementCodeAttempts = this.sqlite.prepare(
      `UPDATE email_verification_codes SET attempts = attempts + 1 WHERE id = ?`
    );
    this.stmtMarkUserCodesUsed = this.sqlite.prepare(
      `UPDATE email_verification_codes SET used_at = ? WHERE user_id = ? AND used_at IS NULL`
    );

    this.stmtInsertNotification = this.sqlite.prepare(
      `INSERT INTO notifications (user_id, title, message, read_status) VALUES (?, ?, ?, 0)`
    );

    this.stmtDeleteExpiredTokens = this.sqlite.prepare(
      `DELETE FROM revoked_tokens WHERE expires_at < ?`
    );
    this.stmtInsertRevokedToken = this.sqlite.prepare(
      `INSERT OR IGNORE INTO revoked_tokens (jti, user_id, expires_at) VALUES (?, ?, ?)`
    );
    this.stmtFindRevokedToken = this.sqlite.prepare<[string], { jti: string }>(
      `SELECT jti FROM revoked_tokens WHERE jti = ?`
    );
  }

  toSafeUserProfile(user: UserRecord, wallet: WalletRecord): SafeUserWithWallet {
    return {
      id: user.id,
      memberId: user.memberId,
      fullName: user.fullName,
      email: user.email,
      phone: user.phone,
      role: user.role,
      status: user.status,
      emailVerified: user.emailVerified,
      firebaseUid: user.firebaseUid,
      desiredDailyAmountKobo: user.desiredDailyAmountKobo,
      createdAt: user.createdAt,
      wallet: {
        id: wallet.id,
        balance: wallet.balance,
        updatedAt: wallet.updatedAt,
      },
    };
  }

  findUserById(userId: number): UserRecord | null {
    return mapUserRow(this.stmtFindUserById.get(userId));
  }

  findUserByEmail(email: string): UserRecord | null {
    return mapUserRow(this.stmtFindUserByEmail.get(email.trim().toLowerCase()));
  }

  findUserByPhone(phone: string): UserRecord | null {
    return mapUserRow(this.stmtFindUserByPhone.get(phone.trim()));
  }

  findUserByFirebaseUid(firebaseUid: string): UserRecord | null {
    return mapUserRow(this.stmtFindUserByFirebaseUid.get(firebaseUid.trim()));
  }

  findUserByEmailOrPhone(email: string, phone: string): UserRecord | null {
    return mapUserRow(this.stmtFindUserByEmailOrPhone.get(phone.trim(), email.trim().toLowerCase()));
  }

  linkFirebaseIdentity(userId: number, firebaseUid: string, emailVerified: boolean): UserRecord {
    const updated = this.stmtLinkFirebaseUid.get(firebaseUid, emailVerified ? 1 : 0, userId);
    if (!updated) {
      throw new Error('Failed to link Firebase identity to existing user record.');
    }
    return mapUserRow(updated)!;
  }

  provisionMemberFromFirebase(params: {
    firebaseUid: string;
    memberId: string;
    fullName: string;
    email: string;
    phone: string;
    passwordHash: string;
    emailVerified: boolean;
    desiredDailyAmountKobo: number;
  }): { user: UserRecord; wallet: WalletRecord } {
    const tx = this.sqlite.transaction(() => {
      const userRow = this.stmtInsertUser.get(
        params.memberId,
        params.fullName.trim(),
        params.email.trim().toLowerCase(),
        params.phone.trim(),
        params.passwordHash,
        'member',
        'active',
        params.emailVerified ? 1 : 0,
        params.firebaseUid,
        params.desiredDailyAmountKobo
      );
      if (!userRow) {
        throw new Error('Failed to persist Firebase-verified user record.');
      }
      const walletRow = this.stmtInsertWallet.get(userRow.id, 0);
      if (!walletRow) {
        throw new Error('Failed to create member wallet.');
      }
      this.stmtInsertNotification.run(
        userRow.id,
        'Welcome to PRECIOUSMONEY',
        `Your account (${userRow.member_id}) is linked with Firebase Authentication.`
      );
      return {
        user: mapUserRow(userRow)!,
        wallet: mapWalletRow(walletRow),
      };
    });
    return tx();
  }

  createMemberWithVerification(input: CreateMemberWithVerificationInput): {
    user: UserRecord;
    wallet: WalletRecord;
    verificationCode: VerificationCodeRecord;
  } {
    const cleanEmail = input.email.trim().toLowerCase();
    const cleanPhone = input.phone.trim();

    const tx = this.sqlite.transaction(() => {
      const userRow = this.stmtInsertUser.get(
        input.memberId,
        input.fullName.trim(),
        cleanEmail,
        cleanPhone,
        input.passwordHash,
        'member',
        'active',
        0,
        null,
        100_000
      );
      if (!userRow) {
        throw new Error('Failed to persist registered user record.');
      }

      const walletRow = this.stmtInsertWallet.get(userRow.id, 0);
      if (!walletRow) {
        throw new Error('Failed to create member wallet.');
      }

      const codeRow = this.stmtInsertVerificationCode.get(
        userRow.id,
        cleanEmail,
        input.codeHash,
        input.expiresAt
      );
      if (!codeRow) {
        throw new Error('Failed to store hashed verification code.');
      }

      this.stmtInsertNotification.run(
        userRow.id,
        'Welcome to PRECIOUSMONEY',
        `Your account (${userRow.member_id}) is ready. Save Daily, Grow Financially.`
      );

      return {
        user: mapUserRow(userRow)!,
        wallet: mapWalletRow(walletRow),
        verificationCode: mapCodeRow(codeRow)!,
      };
    });

    return tx();
  }

  findLatestActiveVerificationCode(email: string): VerificationCodeRecord | null {
    return mapCodeRow(this.stmtFindLatestActiveCode.get(email.trim().toLowerCase()));
  }

  incrementVerificationAttempts(codeId: number): void {
    this.stmtIncrementCodeAttempts.run(codeId);
  }

  rotateVerificationCode(params: RotateVerificationCodeInput): VerificationCodeRecord {
    const cleanEmail = params.email.trim().toLowerCase();
    const tx = this.sqlite.transaction(() => {
      this.stmtMarkUserCodesUsed.run(params.nowMs, params.userId);
      const inserted = this.stmtInsertVerificationCode.get(
        params.userId,
        cleanEmail,
        params.codeHash,
        params.expiresAt
      );
      if (!inserted) {
        throw new Error('Failed to issue new verification code.');
      }
      return mapCodeRow(inserted)!;
    });

    return tx();
  }

  completeEmailVerification(
    userId: number,
    nowMs: number
  ): { user: UserRecord; wallet: WalletRecord } {
    const tx = this.sqlite.transaction(() => {
      this.stmtMarkUserCodesUsed.run(nowMs, userId);
      const updatedUserRow = this.stmtMarkUserVerified.get(userId);
      if (!updatedUserRow) {
        throw new Error('User record not found during email verification.');
      }

      const walletRow =
        this.stmtFindWalletByUserId.get(userId) ?? this.stmtInsertWallet.get(userId, 0);
      if (!walletRow) {
        throw new Error('Failed to resolve user wallet.');
      }

      return {
        user: mapUserRow(updatedUserRow)!,
        wallet: mapWalletRow(walletRow),
      };
    });

    return tx();
  }

  updatePasswordHash(userId: number, newPasswordHash: string): void {
    this.stmtUpdatePasswordHash.run(newPasswordHash, userId);
  }

  getOrCreateWallet(userId: number): WalletRecord {
    const existing = this.stmtFindWalletByUserId.get(userId);
    if (existing) {
      return mapWalletRow(existing);
    }
    const created = this.stmtInsertWallet.get(userId, 0);
    if (!created) {
      throw new Error('Failed to initialize wallet.');
    }
    return mapWalletRow(created);
  }

  revokeToken(jti: string, userId: number, expiresAt: number, nowEpoch: number): void {
    const tx = this.sqlite.transaction(() => {
      this.stmtDeleteExpiredTokens.run(nowEpoch);
      this.stmtInsertRevokedToken.run(jti, userId, expiresAt);
    });
    tx();
  }

  isTokenRevoked(jti: string): boolean {
    return Boolean(this.stmtFindRevokedToken.get(jti));
  }
}
