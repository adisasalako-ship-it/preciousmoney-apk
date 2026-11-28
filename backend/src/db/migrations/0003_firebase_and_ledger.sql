PRAGMA foreign_keys = ON;

ALTER TABLE users ADD COLUMN firebase_uid TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_firebase_uid ON users(firebase_uid) WHERE firebase_uid IS NOT NULL;

ALTER TABLE users ADD COLUMN desired_daily_amount_kobo INTEGER NOT NULL DEFAULT 100000;

ALTER TABLE payment_receipts ADD COLUMN contribution_id INTEGER REFERENCES contributions(id) ON DELETE SET NULL;
ALTER TABLE payment_receipts ADD COLUMN rejection_reason TEXT;
ALTER TABLE payment_receipts ADD COLUMN transfer_bank_name TEXT;
ALTER TABLE payment_receipts ADD COLUMN submitted_at TEXT;

ALTER TABLE transactions ADD COLUMN programme_id INTEGER REFERENCES contribution_programmes(id) ON DELETE SET NULL;
ALTER TABLE transactions ADD COLUMN description TEXT;

CREATE INDEX IF NOT EXISTS idx_transactions_type_status ON transactions(transaction_type, status);
CREATE INDEX IF NOT EXISTS idx_receipts_contribution ON payment_receipts(contribution_id);

-- Seed default active Daily Contribution programme (₦1,000.00 min) only if none exist yet
INSERT INTO contribution_programmes (programme_name, daily_amount, start_date, closing_date, status)
SELECT 'Daily Contribution', 100000, date('now'), date('now', '+30 days'), 'active'
WHERE NOT EXISTS (SELECT 1 FROM contribution_programmes);

-- Seed default active treasury bank account only if none exist yet
INSERT INTO bank_accounts (bank_name, account_name, account_number, status)
SELECT 'STERLING BANK', 'CHUDIZY UNIVERSAL LTD', '0139351634', 'active'
WHERE NOT EXISTS (SELECT 1 FROM bank_accounts);
