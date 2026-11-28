import { sql } from 'drizzle-orm';
import { index, integer, sqliteTable, text, uniqueIndex } from 'drizzle-orm/sqlite-core';

export const users = sqliteTable(
  'users',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    memberId: text('member_id').notNull().unique(),
    fullName: text('full_name').notNull(),
    email: text('email').notNull().unique(),
    phone: text('phone').notNull().unique(),
    passwordHash: text('password_hash').notNull(),
    role: text('role', { enum: ['member', 'admin'] }).notNull().default('member'),
    status: text('status', { enum: ['active', 'suspended', 'deactivated'] })
      .notNull()
      .default('active'),
    emailVerified: integer('email_verified', { mode: 'boolean' })
      .notNull()
      .default(true),
    firebaseUid: text('firebase_uid'),
    desiredDailyAmountKobo: integer('desired_daily_amount_kobo').notNull().default(100000),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    uniqueIndex('idx_users_email').on(table.email),
    uniqueIndex('idx_users_phone').on(table.phone),
    index('idx_users_role_status').on(table.role, table.status),
  ]
);

export const wallets = sqliteTable(
  'wallets',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .unique()
      .references(() => users.id, { onDelete: 'cascade' }),
    balance: integer('balance').notNull().default(0), // Stored in integer Kobo
    updatedAt: text('updated_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [uniqueIndex('idx_wallets_user_id').on(table.userId)]
);

export const contributionProgrammes = sqliteTable('contribution_programmes', {
  id: integer('id').primaryKey({ autoIncrement: true }),
  programmeName: text('programme_name').notNull(),
  dailyAmount: integer('daily_amount').notNull(), // Integer Kobo
  startDate: text('start_date').notNull(),
  closingDate: text('closing_date').notNull(),
  status: text('status', { enum: ['pending', 'active', 'closed'] })
    .notNull()
    .default('active'),
});

export const contributions = sqliteTable(
  'contributions',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    programmeId: integer('programme_id')
      .notNull()
      .references(() => contributionProgrammes.id, { onDelete: 'restrict' }),
    amount: integer('amount').notNull(),
    contributionDate: text('contribution_date').notNull(),
    status: text('status', { enum: ['pending', 'approved', 'rejected'] })
      .notNull()
      .default('pending'),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    index('idx_contributions_user_date').on(table.userId, table.contributionDate),
  ]
);

export const transactions = sqliteTable(
  'transactions',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    transactionReference: text('transaction_reference').notNull().unique(),
    amount: integer('amount').notNull(),
    transactionType: text('transaction_type').notNull().default('CONTRIBUTION'),
    status: text('status', { enum: ['pending', 'approved', 'rejected'] })
      .notNull()
      .default('pending'),
    programmeId: integer('programme_id').references(() => contributionProgrammes.id, {
      onDelete: 'set null',
    }),
    description: text('description'),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    uniqueIndex('idx_transactions_reference').on(table.transactionReference),
    index('idx_transactions_user').on(table.userId),
    index('idx_transactions_type_status').on(table.transactionType, table.status),
  ]
);

export const paymentReceipts = sqliteTable(
  'payment_receipts',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    transactionId: integer('transaction_id')
      .notNull()
      .references(() => transactions.id, { onDelete: 'cascade' }),
    contributionId: integer('contribution_id').references(() => contributions.id, {
      onDelete: 'set null',
    }),
    receiptImage: text('receipt_image').notNull(),
    verificationStatus: text('verification_status', {
      enum: ['pending', 'approved', 'rejected'],
    })
      .notNull()
      .default('pending'),
    rejectionReason: text('rejection_reason'),
    transferBankName: text('transfer_bank_name'),
    submittedAt: text('submitted_at'),
    verifiedBy: integer('verified_by').references(() => users.id, {
      onDelete: 'set null',
    }),
    verifiedAt: text('verified_at'),
  },
  (table) => [
    index('idx_receipts_status').on(table.verificationStatus),
    index('idx_receipts_contribution').on(table.contributionId),
  ]
);

export const bankAccounts = sqliteTable('bank_accounts', {
  id: integer('id').primaryKey({ autoIncrement: true }),
  bankName: text('bank_name').notNull(),
  accountName: text('account_name').notNull(),
  accountNumber: text('account_number').notNull().unique(),
  status: text('status', { enum: ['active', 'inactive'] })
    .notNull()
    .default('active'),
});

export const notifications = sqliteTable(
  'notifications',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    title: text('title').notNull(),
    message: text('message').notNull(),
    readStatus: integer('read_status', { mode: 'boolean' }).notNull().default(false),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [index('idx_notifications_user').on(table.userId, table.readStatus)]
);

export const auditLogs = sqliteTable('audit_logs', {
  id: integer('id').primaryKey({ autoIncrement: true }),
  administratorId: integer('administrator_id')
    .notNull()
    .references(() => users.id, { onDelete: 'restrict' }),
  action: text('action').notNull(),
  description: text('description').notNull(),
  createdAt: text('created_at')
    .notNull()
    .default(sql`(CURRENT_TIMESTAMP)`),
});

export const revokedTokens = sqliteTable(
  'revoked_tokens',
  {
    jti: text('jti').primaryKey(),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    expiresAt: integer('expires_at').notNull(), // Unix epoch seconds
    revokedAt: text('revoked_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [index('idx_revoked_tokens_exp').on(table.expiresAt)]
);

export const emailVerificationCodes = sqliteTable(
  'email_verification_codes',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    email: text('email').notNull(),
    codeHash: text('code_hash').notNull(),
    expiresAt: integer('expires_at').notNull(), // Unix epoch ms
    usedAt: integer('used_at'),
    attempts: integer('attempts').notNull().default(0),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    index('idx_email_verif_user').on(table.userId),
    index('idx_email_verif_email').on(table.email, table.usedAt),
  ]
);

export const rotatingMasterPasswords = sqliteTable(
  'rotating_master_passwords',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    rotationId: text('rotation_id').notNull().unique(),
    hmacDigest: text('hmac_digest').notNull().unique(),
    issuedAtMs: integer('issued_at_ms').notNull(),
    expiresAtMs: integer('expires_at_ms').notNull(),
    consumedAtMs: integer('consumed_at_ms'),
    consumedByUserId: integer('consumed_by_user_id').references(() => users.id, {
      onDelete: 'set null',
    }),
    invalidatedAtMs: integer('invalidated_at_ms'),
    invalidatedReason: text('invalidated_reason'),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    index('idx_rotating_master_exp').on(table.expiresAtMs),
    index('idx_rotating_master_digest').on(table.hmacDigest),
  ]
);

export const adminSecuritySessions = sqliteTable(
  'admin_security_sessions',
  {
    jti: text('jti').primaryKey(),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    rotationId: text('rotation_id').notNull(),
    ipAddress: text('ip_address').notNull(),
    userAgent: text('user_agent').notNull(),
    issuedAtMs: integer('issued_at_ms').notNull(),
    expiresAtMs: integer('expires_at_ms').notNull(),
    revokedAtMs: integer('revoked_at_ms'),
    revokedReason: text('revoked_reason'),
  },
  (table) => [
    index('idx_admin_sec_sess_user').on(table.userId, table.revokedAtMs),
    index('idx_admin_sec_sess_exp').on(table.expiresAtMs),
  ]
);

export const securityLockouts = sqliteTable('security_lockouts', {
  scopeKey: text('scope_key').primaryKey(),
  failedAttempts: integer('failed_attempts').notNull().default(0),
  windowStartedAtMs: integer('window_started_at_ms').notNull(),
  blockedUntilMs: integer('blocked_until_ms'),
  lockoutCount: integer('lockout_count').notNull().default(0),
  lastAttemptAtMs: integer('last_attempt_at_ms').notNull(),
});

export const securityReplayNonces = sqliteTable(
  'security_replay_nonces',
  {
    nonceHash: text('nonce_hash').primaryKey(),
    userId: integer('user_id')
      .notNull()
      .references(() => users.id, { onDelete: 'cascade' }),
    expiresAtMs: integer('expires_at_ms').notNull(),
    createdAtMs: integer('created_at_ms').notNull(),
  },
  (table) => [index('idx_replay_nonces_exp').on(table.expiresAtMs)]
);

export const securityEvents = sqliteTable(
  'security_events',
  {
    id: integer('id').primaryKey({ autoIncrement: true }),
    eventType: text('event_type').notNull(),
    severity: text('severity', { enum: ['INFO', 'WARNING', 'HIGH', 'CRITICAL'] }).notNull(),
    userId: integer('user_id').references(() => users.id, { onDelete: 'set null' }),
    memberId: text('member_id'),
    ipAddress: text('ip_address').notNull(),
    userAgent: text('user_agent').notNull(),
    route: text('route').notNull(),
    details: text('details').notNull(),
    createdAt: text('created_at')
      .notNull()
      .default(sql`(CURRENT_TIMESTAMP)`),
  },
  (table) => [
    index('idx_security_events_type').on(table.eventType, table.createdAt),
    index('idx_security_events_severity').on(table.severity, table.id),
  ]
);

