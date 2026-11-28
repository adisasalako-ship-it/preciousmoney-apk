package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.Formatters
import com.example.security.SecurityManager

@Database(
    entities = [
        UserEntity::class,
        WalletEntity::class,
        WalletTransactionEntity::class,
        ContributionProgrammeEntity::class,
        MemberProgrammeEntity::class,
        ContributionEntity::class,
        PaymentSubmissionEntity::class,
        BankAccountEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        ContributionStreakEntity::class,
        PasswordResetTokenEntity::class,
        EmailVerificationCodeEntity::class,
        WithdrawalRequestEntity::class,
        SecurityEventEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class RoyalMoneyDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun walletDao(): WalletDao
    abstract fun walletTransactionDao(): WalletTransactionDao
    abstract fun contributionProgrammeDao(): ContributionProgrammeDao
    abstract fun memberProgrammeDao(): MemberProgrammeDao
    abstract fun contributionDao(): ContributionDao
    abstract fun paymentSubmissionDao(): PaymentSubmissionDao
    abstract fun bankAccountDao(): BankAccountDao
    abstract fun notificationDao(): NotificationDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun contributionStreakDao(): ContributionStreakDao
    abstract fun passwordResetTokenDao(): PasswordResetTokenDao
    abstract fun emailVerificationCodeDao(): EmailVerificationCodeDao
    abstract fun withdrawalRequestDao(): WithdrawalRequestDao
    abstract fun securityEventDao(): SecurityEventDao

    companion object {
        const val DB_NAME = "royalmoney.db"

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN email_verified INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `email_verification_codes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `user_id` INTEGER NOT NULL,
                        `email` TEXT NOT NULL,
                        `code_hash` TEXT NOT NULL,
                        `expires_at` INTEGER NOT NULL,
                        `attempts` INTEGER NOT NULL,
                        `used_at` INTEGER,
                        `created_at` INTEGER NOT NULL,
                        FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_email_verification_codes_user_id` ON `email_verification_codes` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_email_verification_codes_email` ON `email_verification_codes` (`email`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                val newHash = SecurityManager.hashPassword("123456")
                db.execSQL(
                    """
                    UPDATE users
                    SET email = ?, password_hash = ?, email_verified = 1, account_status = 'ACTIVE', updated_at = ?
                    WHERE member_id = 'RM-ADMIN-0001'
                      AND NOT EXISTS (
                        SELECT 1 FROM users
                        WHERE LOWER(email) = 'abdulwarithsalako@gmail.com'
                          AND member_id != 'RM-ADMIN-0001'
                      )
                    """.trimIndent(),
                    arrayOf<Any>("abdulwarithsalako@gmail.com", newHash, now)
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Remove unmapped partial index from earlier v3-v5 onCreate so Room TableInfo matches ContributionEntity
                db.execSQL("DROP INDEX IF EXISTS `idx_unique_active_daily_contribution`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `withdrawal_requests` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `user_id` INTEGER NOT NULL,
                        `amount_kobo` INTEGER NOT NULL,
                        `destination_bank_name` TEXT NOT NULL,
                        `destination_account_name` TEXT NOT NULL,
                        `destination_account_number` TEXT NOT NULL,
                        `payout_reference` TEXT NOT NULL,
                        `payout_month` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `rejection_reason` TEXT,
                        `verified_by` INTEGER,
                        `requested_at` INTEGER NOT NULL,
                        `verified_at` INTEGER,
                        FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`verified_by`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_withdrawal_requests_user_id` ON `withdrawal_requests` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_withdrawal_requests_verified_by` ON `withdrawal_requests` (`verified_by`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_withdrawal_requests_payout_reference` ON `withdrawal_requests` (`payout_reference`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                // Activate any existing users left in PENDING_VERIFICATION under the previous email-link gate
                db.execSQL(
                    """
                    UPDATE users
                    SET account_status = 'ACTIVE',
                        email_verified = 1,
                        updated_at = ?
                    WHERE account_status = 'PENDING_VERIFICATION'
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                val adminPinHash = SecurityManager.hashPassword("123456")
                db.execSQL(
                    """
                    UPDATE users
                    SET password_hash = ?,
                        email_verified = 1,
                        account_status = 'ACTIVE',
                        updated_at = ?
                    WHERE member_id = 'RM-ADMIN-0001'
                    """.trimIndent(),
                    arrayOf<Any>(adminPinHash, now)
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN desired_daily_amount_kobo INTEGER NOT NULL DEFAULT 100000")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN payout_bank_name TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN payout_account_name TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN payout_account_number TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `event_type` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `actor_user_id` INTEGER,
                        `actor_role` TEXT,
                        `details` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_events_created_at` ON `security_events` (`created_at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_events_event_type` ON `security_events` (`event_type`)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    UPDATE bank_accounts
                    SET bank_name = 'STERLING BANK',
                        account_name = 'CHUDIZY UNIVERSAL LTD',
                        account_number = '0139351634',
                        is_active = 1,
                        updated_at = ?
                    WHERE account_number = '1029384756' OR account_number = '0139351634'
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
                db.execSQL(
                    """
                    INSERT INTO bank_accounts (bank_name, account_name, account_number, is_active, created_at, updated_at)
                    SELECT 'STERLING BANK', 'CHUDIZY UNIVERSAL LTD', '0139351634', 1, ?, ?
                    WHERE NOT EXISTS (SELECT 1 FROM bank_accounts WHERE account_number = '0139351634')
                    """.trimIndent(),
                    arrayOf<Any>(now, now)
                )
            }
        }

        fun build(context: Context): RoyalMoneyDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                RoyalMoneyDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12
                )
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = false)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys=ON;")
                    }

                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        db.execSQL("PRAGMA foreign_keys=ON;")
                        seedInitialGovernanceData(db)
                    }
                })
                .build()
        }

        private fun seedInitialGovernanceData(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            val today = Formatters.todayIsoDate(now)
            val closingDate = Formatters.addDaysIso(today, 30)

            db.beginTransaction()
            try {
                // 1. Seed Administrator
                val adminId = db.insert(
                    "users",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("member_id", "RM-ADMIN-0001")
                        put("full_name", "Victoria Sterling")
                        put("email", "abdulwarithsalako@gmail.com")
                        put("phone", "+2348000000001")
                        put("password_hash", SecurityManager.hashPassword("123456"))
                        put("role", UserRole.ADMIN)
                        put("account_status", AccountStatus.ACTIVE)
                        put("email_verified", 1)
                        put("desired_daily_amount_kobo", 100_000L)
                        put("created_at", now)
                        put("updated_at", now)
                    }
                )
                db.insert(
                    "wallets",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("user_id", adminId)
                        put("currency", "NGN")
                        put("created_at", now)
                        put("updated_at", now)
                    }
                )

                // 2. Seed Ready Member Account (₦0.00 balance, ready for manual transfers)
                val memberId = db.insert(
                    "users",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("member_id", "RM-2026-0002")
                        put("full_name", "Alexander Cole")
                        put("email", "member@royalmoney.app")
                        put("phone", "+2348000000002")
                        put("password_hash", SecurityManager.hashPassword("RoyalMember#2026"))
                        put("role", UserRole.MEMBER)
                        put("account_status", AccountStatus.ACTIVE)
                        put("email_verified", 1)
                        put("desired_daily_amount_kobo", 100_000L)
                        put("created_at", now)
                        put("updated_at", now)
                    }
                )
                db.insert(
                    "wallets",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("user_id", memberId)
                        put("currency", "NGN")
                        put("created_at", now)
                        put("updated_at", now)
                    }
                )

                // 3. Seed Active Treasury Bank Account
                db.insert(
                    "bank_accounts",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("bank_name", "STERLING BANK")
                        put("account_name", "CHUDIZY UNIVERSAL LTD")
                        put("account_number", "0139351634")
                        put("is_active", 1)
                        put("created_at", now)
                        put("updated_at", now)
                    }
                )

                // 4. Seed Default Daily Savings Ledger Anchor (31-day streak cycle)
                val prog1Id = db.insert(
                    "contribution_programmes",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("programme_name", "Daily Contribution")
                        put("description", "Personal daily contribution ledger with 31-day streak cycle.")
                        put("daily_amount_kobo", 100_000L) // ₦1,000.00 minimum / day
                        put("start_date", today)
                        put("closing_date", closingDate)
                        put("contribution_frequency", "DAILY")
                        put("status", ProgrammeStatus.ACTIVE)
                        put("created_at", now)
                    }
                )

                // 5. Enroll seeded member in default programme + streak row
                db.insert(
                    "member_programmes",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("user_id", memberId)
                        put("programme_id", prog1Id)
                        put("enrollment_date", today)
                        put("status", AccountStatus.ACTIVE)
                    }
                )
                db.insert(
                    "contribution_streaks",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("user_id", memberId)
                        put("programme_id", prog1Id)
                        put("current_streak", 0)
                        put("longest_streak", 0)
                        put("updated_at", now)
                    }
                )

                // 6. Welcome Notification
                db.insert(
                    "notifications",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("user_id", memberId)
                        put("title", "Welcome to PRECIOUSMONEY")
                        put("message", "Save Daily, Grow Financially. Transfer to the configured treasury bank account and upload your receipt for verification.")
                        put("notification_type", "WELCOME")
                        put("is_read", 0)
                        put("created_at", now)
                    }
                )

                // 7. Immutable Bootstrap Audit Entry
                db.insert(
                    "audit_logs",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("administrator_id", adminId)
                        put("action", "SYSTEM_BOOTSTRAP")
                        put("entity_type", "SYSTEM")
                        put("description", "Initialized 12-table SQLite WAL ledger with kobo precision and treasury defaults.")
                        put("created_at", now)
                    }
                )

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
