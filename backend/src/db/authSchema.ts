import type Database from 'better-sqlite3';

export const AUTH_SCHEMA_SQL = `
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  member_id TEXT NOT NULL UNIQUE,
  full_name TEXT NOT NULL,
  email TEXT NOT NULL UNIQUE,
  phone TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  role TEXT NOT NULL DEFAULT 'member' CHECK (role IN ('member', 'admin')),
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'suspended', 'deactivated')),
  email_verified INTEGER NOT NULL DEFAULT 1,
  firebase_uid TEXT,
  desired_daily_amount_kobo INTEGER NOT NULL DEFAULT 100000,
  created_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_phone ON users(phone);
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_firebase_uid ON users(firebase_uid) WHERE firebase_uid IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_users_role_status ON users(role, status);

CREATE TABLE IF NOT EXISTS wallets (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
  balance INTEGER NOT NULL DEFAULT 0 CHECK (balance >= 0),
  updated_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_wallets_user_id ON wallets(user_id);

CREATE TABLE IF NOT EXISTS email_verification_codes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  email TEXT NOT NULL,
  code_hash TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at INTEGER,
  attempts INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX IF NOT EXISTS idx_email_verif_user ON email_verification_codes(user_id);
CREATE INDEX IF NOT EXISTS idx_email_verif_email ON email_verification_codes(email, used_at);

CREATE TABLE IF NOT EXISTS notifications (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  message TEXT NOT NULL,
  read_status INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, read_status);

CREATE TABLE IF NOT EXISTS revoked_tokens (
  jti TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  expires_at INTEGER NOT NULL,
  revoked_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX IF NOT EXISTS idx_revoked_tokens_exp ON revoked_tokens(expires_at);

CREATE TABLE IF NOT EXISTS rotating_master_passwords (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  rotation_id TEXT NOT NULL UNIQUE,
  hmac_digest TEXT NOT NULL UNIQUE,
  issued_at_ms INTEGER NOT NULL,
  expires_at_ms INTEGER NOT NULL,
  consumed_at_ms INTEGER,
  consumed_by_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  invalidated_at_ms INTEGER,
  invalidated_reason TEXT,
  created_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX IF NOT EXISTS idx_rotating_master_exp ON rotating_master_passwords(expires_at_ms);
CREATE INDEX IF NOT EXISTS idx_rotating_master_digest ON rotating_master_passwords(hmac_digest);

CREATE TABLE IF NOT EXISTS admin_security_sessions (
  jti TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  rotation_id TEXT NOT NULL,
  ip_address TEXT NOT NULL,
  user_agent TEXT NOT NULL,
  issued_at_ms INTEGER NOT NULL,
  expires_at_ms INTEGER NOT NULL,
  revoked_at_ms INTEGER,
  revoked_reason TEXT
);

CREATE INDEX IF NOT EXISTS idx_admin_sec_sess_user ON admin_security_sessions(user_id, revoked_at_ms);
CREATE INDEX IF NOT EXISTS idx_admin_sec_sess_exp ON admin_security_sessions(expires_at_ms);

CREATE TABLE IF NOT EXISTS security_lockouts (
  scope_key TEXT PRIMARY KEY,
  failed_attempts INTEGER NOT NULL DEFAULT 0,
  window_started_at_ms INTEGER NOT NULL,
  blocked_until_ms INTEGER,
  lockout_count INTEGER NOT NULL DEFAULT 0,
  last_attempt_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS security_replay_nonces (
  nonce_hash TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  expires_at_ms INTEGER NOT NULL,
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_replay_nonces_exp ON security_replay_nonces(expires_at_ms);

CREATE TABLE IF NOT EXISTS security_events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  event_type TEXT NOT NULL,
  severity TEXT NOT NULL CHECK (severity IN ('INFO', 'WARNING', 'HIGH', 'CRITICAL')),
  user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  member_id TEXT,
  ip_address TEXT NOT NULL,
  user_agent TEXT NOT NULL,
  route TEXT NOT NULL,
  details TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (CURRENT_TIMESTAMP)
);

CREATE INDEX IF NOT EXISTS idx_security_events_type ON security_events(event_type, created_at);
CREATE INDEX IF NOT EXISTS idx_security_events_severity ON security_events(severity, id);
`;

/**
 * Ensures the core Better-SQLite3 authentication and security schemas are
 * initialized with foreign key constraints and WAL journaling enabled.
 */
export function ensureAuthSchema(sqlite: Database.Database): void {
  sqlite.pragma('foreign_keys = ON');
  sqlite.pragma('journal_mode = WAL');
  sqlite.pragma('synchronous = NORMAL');
  sqlite.exec(AUTH_SCHEMA_SQL);

  // Backfill columns if migrating from an older users table created without them
  const columns = sqlite.prepare('PRAGMA table_info(users)').all() as Array<{ name: string }>;
  if (!columns.some((col) => col.name === 'email_verified')) {
    sqlite.exec('ALTER TABLE users ADD COLUMN email_verified INTEGER NOT NULL DEFAULT 1');
  }
  if (!columns.some((col) => col.name === 'firebase_uid')) {
    sqlite.exec('ALTER TABLE users ADD COLUMN firebase_uid TEXT');
    sqlite.exec('CREATE UNIQUE INDEX IF NOT EXISTS idx_users_firebase_uid ON users(firebase_uid) WHERE firebase_uid IS NOT NULL');
  }
  if (!columns.some((col) => col.name === 'desired_daily_amount_kobo')) {
    sqlite.exec('ALTER TABLE users ADD COLUMN desired_daily_amount_kobo INTEGER NOT NULL DEFAULT 100000');
  }
}
