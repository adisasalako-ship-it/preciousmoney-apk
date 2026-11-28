PRAGMA foreign_keys = ON;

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
