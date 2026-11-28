package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.PaymentStatus
import com.example.data.local.RoyalMoneyDatabase
import com.example.data.local.UserRole
import com.example.data.repository.RoyalMoneyRepository
import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import com.example.security.EmailVerificationGateway
import com.example.security.SecurityManager
import com.example.security.SessionStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class RoyalMoneyDatabaseTest {

    private lateinit var context: Context
    private lateinit var database: RoyalMoneyDatabase
    private lateinit var backupManager: DatabaseBackupManager
    private lateinit var sessionStore: SessionStore
    private lateinit var repository: RoyalMoneyRepository
    private var lastSyncedEmail: String? = null
    private var syncedCount: Int = 0

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = RoyalMoneyDatabase.build(context)
        backupManager = DatabaseBackupManager(context, database)
        sessionStore = SessionStore(context)
        lastSyncedEmail = null
        syncedCount = 0
        val testEmailGateway = object : EmailVerificationGateway {
            override suspend fun sendVerificationEmail(
                email: String,
                password: String,
                fullName: String
            ): Result<String?> = Result.success("uid-${email.hashCode()}")

            override suspend fun checkEmailVerified(expectedEmail: String): Result<Boolean> =
                Result.success(true)

            override suspend fun resendVerificationEmail(expectedEmail: String): Result<Unit> =
                Result.success(Unit)

            override suspend fun syncVerifiedProfile(
                memberId: String,
                fullName: String,
                emailVerified: Boolean
            ) = Unit

            override suspend fun registerMemberProfileInFirebase(
                email: String?,
                pinOrPassword: String,
                memberId: String,
                fullName: String
            ): Result<String?> {
                lastSyncedEmail = email
                syncedCount++
                return Result.success("firebase-uid-${memberId}")
            }

            override suspend fun signOutFirebase() = Unit
        }
        repository = RoyalMoneyRepository(database, backupManager, sessionStore, testEmailGateway)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `pbkdf2 password hashing and hmac session token verification work securely`() {
        val hash = SecurityManager.hashPassword("482910")
        assertTrue(SecurityManager.verifyPassword("482910", hash))
        assertFalse(SecurityManager.verifyPassword("111111", hash))

        val token = SecurityManager.generateSessionToken(userId = 42L, role = UserRole.MEMBER)
        val claims = SecurityManager.verifySessionToken(token)
        assertNotNull(claims)
        assertEquals(42L, claims?.userId)
        assertEquals(UserRole.MEMBER, claims?.role)
        assertNull(SecurityManager.verifySessionToken(token + "tamper"))
    }

    @Test
    fun `kobo formatting and streak calculation follow programme calendar`() {
        assertEquals("₦1,000.00", Formatters.formatKobo(100_000L))
        assertEquals("₦••••••", Formatters.formatKobo(100_000L, hidden = true))

        val summary = StreakCalculator.calculate(
            approvedDates = listOf(
                "2026-11-01",
                "2026-11-02",
                "2026-11-03",
                "2026-11-04",
                "2026-11-16",
                "2026-11-17",
                "2026-11-18"
            ),
            programmeStartDate = "2026-11-01",
            programmeClosingDate = "2026-12-31",
            todayIso = "2026-11-18"
        )
        assertEquals(3, summary.currentStreak)
        assertEquals(4, summary.longestStreak)
        assertTrue(summary.contributedToday)
    }

    @Test
    fun `full financial lifecycle registration by phone and pin forgot pin manual transfer rbac approval rejection and backup`() = runBlocking {
        // 1. Invalid PINs, desired amounts < N1,000, and missing/invalid payout bank details rejected; valid registration succeeds immediately
        assertTrue(
            repository.registerMember(
                fullName = "Eleanor Vance",
                phone = "08011122233",
                pin = "12ab",
                optionalEmail = "",
                payoutBankName = "GTBank",
                payoutAccountName = "Eleanor Vance",
                payoutAccountNumber = "0123456789"
            ).isFailure
        )
        assertTrue(
            repository.registerMember(
                fullName = "Eleanor Vance",
                phone = "08011122233",
                pin = "246810",
                optionalEmail = "",
                desiredDailyAmountKobo = 50_000L,
                payoutBankName = "GTBank",
                payoutAccountName = "Eleanor Vance",
                payoutAccountNumber = "0123456789"
            ).isFailure
        )
        assertTrue(
            repository.registerMember(
                fullName = "Eleanor Vance",
                phone = "08011122233",
                pin = "246810",
                optionalEmail = "",
                desiredDailyAmountKobo = 250_000L,
                payoutBankName = "GTBank",
                payoutAccountName = "Eleanor Vance",
                payoutAccountNumber = "123"
            ).isFailure
        )

        val regRes = repository.registerMember(
            fullName = "Eleanor Vance",
            phone = "+2348011122233",
            pin = "246810",
            optionalEmail = "eleanor@royalmoney.app",
            desiredDailyAmountKobo = 250_000L,
            payoutBankName = "GTBank",
            payoutAccountName = "Eleanor Vance",
            payoutAccountNumber = "0123456789"
        )
        assertTrue(regRes.isSuccess)
        val member = regRes.getOrThrow()
        assertEquals(250_000L, member.desiredDailyAmountKobo)
        assertEquals("GTBank", member.payoutBankName)
        assertEquals("Eleanor Vance", member.payoutAccountName)
        assertEquals("0123456789", member.payoutAccountNumber)
        assertEquals("eleanor@royalmoney.app", lastSyncedEmail)
        assertNotNull(repository.resolveCurrentUser())

        // 2. Invalid PIN fails; login works with normalized local phone number or optional email
        assertTrue(repository.login("+2348011122233", "999999", true).isFailure)
        assertTrue(repository.login("08011122233", "246810", true).isSuccess)
        assertTrue(repository.login("eleanor@royalmoney.app", "246810", true).isSuccess)

        // 3. Forgot PIN reset flow & Change PIN flow
        val resetCode = repository.requestPasswordReset("08011122233").getOrThrow()
        assertTrue(
            repository.resetPassword(
                identifier = "+2348011122233",
                resetCode = resetCode,
                newPin = "557799",
                confirmPin = "557799"
            ).isSuccess
        )
        assertTrue(repository.login("08011122233", "246810", true).isFailure)
        assertTrue(repository.login("08011122233", "557799", true).isSuccess)
        assertTrue(repository.changePassword("557799", "1357", "1357").isSuccess)
        assertTrue(repository.login("+2348011122233", "1357", true).isSuccess)

        // Initial verified balance must be 0 kobo
        assertEquals(0L, repository.observeVerifiedBalanceKobo(member.id).first())

        val programme = repository.observeActiveProgrammes().first().first()
        val today = Formatters.todayIsoDate()

        // 4. Submit Manual Bank Transfer (stays PENDING, balance unchanged)
        val submit1 = repository.submitManualPayment(
            programmeId = programme.id,
            transferReference = "NIP-100200300",
            transferDate = today,
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = "/tmp/receipt1.jpg"
        )
        assertTrue(submit1.isSuccess)
        assertEquals(0L, repository.observeVerifiedBalanceKobo(member.id).first())

        // 5. Duplicate reference & duplicate daily contribution blocked
        assertTrue(
            repository.submitManualPayment(
                programmeId = programme.id,
                transferReference = "NIP-100200300",
                transferDate = Formatters.addDaysIso(today, 1),
                transferBankName = "GTBank",
                receiptUri = null,
                directReceiptPath = "/tmp/receipt1.jpg"
            ).isFailure
        )
        assertTrue(
            repository.submitManualPayment(
                programmeId = programme.id,
                transferReference = "NIP-999888777",
                transferDate = today,
                transferBankName = "GTBank",
                receiptUri = null,
                directReceiptPath = "/tmp/receipt1.jpg"
            ).isFailure
        )

        // 6. Member RBAC restriction: cannot approve or reject own payment
        val submissions = repository.observeAllSubmissionsForAdmin().first()
        val sub1 = submissions.first { it.transferReference == "NIP-100200300" }
        val memberVerifyAttempt = repository.verifyPaymentSubmission(sub1.submissionId, approve = true, rejectionReason = null)
        assertTrue(memberVerifyAttempt.isFailure)
        assertTrue(memberVerifyAttempt.exceptionOrNull() is SecurityException)

        // 7. Submit a second payment for tomorrow to test rejection
        val tomorrow = Formatters.addDaysIso(today, 1)
        val submit2 = repository.submitManualPayment(
            programmeId = programme.id,
            transferReference = "NIP-200300400",
            transferDate = tomorrow,
            transferBankName = "Access Bank",
            receiptUri = null,
            directReceiptPath = "/tmp/receipt2.pdf"
        )
        assertTrue(submit2.isSuccess)

        // 8. Admin sign-in (with existing email OR phone) and Approve submission 1
        assertTrue(repository.login("abdulwarithsalako@gmail.com", "123456", true).isSuccess)
        assertTrue(repository.verifyPaymentSubmission(sub1.submissionId, approve = true, rejectionReason = null).isSuccess)

        // Duplicate approval prevented
        assertTrue(repository.verifyPaymentSubmission(sub1.submissionId, approve = true, rejectionReason = null).isFailure)

        // Wallet credited in kobo with member's desired daily amount (250,000 kobo), streak updated, audit log created
        assertEquals(250_000L, repository.observeVerifiedBalanceKobo(member.id).first())
        val streakRow = repository.observeContributionStreaks(member.id).first().first()
        assertEquals(1, streakRow.currentStreak)
        assertEquals(1, streakRow.longestStreak)

        // 9. Admin Reject submission 2 (requires rejection reason, leaves wallet untouched)
        val sub2 = repository.observeAllSubmissionsForAdmin().first().first { it.transferReference == "NIP-200300400" }
        assertTrue(repository.verifyPaymentSubmission(sub2.submissionId, approve = false, rejectionReason = "").isFailure)
        assertTrue(repository.verifyPaymentSubmission(sub2.submissionId, approve = false, rejectionReason = "Receipt blurry").isSuccess)
        assertEquals(250_000L, repository.observeVerifiedBalanceKobo(member.id).first())

        val history = repository.observeMemberHistory(member.id).first()
        assertTrue(history.any { it.transferReference == "NIP-100200300" && it.paymentStatus == PaymentStatus.APPROVED })
        assertTrue(history.any { it.transferReference == "NIP-200300400" && it.paymentStatus == PaymentStatus.REJECTED && it.rejectionReason == "Receipt blurry" })

        val audits = repository.observeAuditLogs().first()
        assertTrue(audits.any { it.action == "APPROVE_PAYMENT" && it.description.contains("NIP-100200300") })
        assertTrue(audits.any { it.action == "REJECT_PAYMENT" && it.description.contains("NIP-200300400") })

        // 10. SQLite Backup & Integrity Check
        val backup = repoBackup().filePath
        assertTrue(repository.verifyBackupIntegrity(backup))
    }

    private suspend fun repoBackup() = repository.createDatabaseBackup(recordAudit = true).getOrThrow()

    @Test
    fun `migration from v5 through v9 preserves existing users activates pending accounts updates admin pin and defaults desired amount`() = runBlocking {
        database.close()
        context.deleteDatabase(RoyalMoneyDatabase.DB_NAME)
        val dbFile = context.getDatabasePath(RoyalMoneyDatabase.DB_NAME)
        if (dbFile.exists()) dbFile.delete()
        java.io.File("${dbFile.absolutePath}-wal").delete()
        java.io.File("${dbFile.absolutePath}-shm").delete()

        val legacyHash = SecurityManager.hashPassword("LegacyPass#1")

        // Create a v5 database on disk with an existing PENDING_VERIFICATION user + wallet
        val rawDb = object : android.database.sqlite.SQLiteOpenHelper(context, RoyalMoneyDatabase.DB_NAME, null, 5) {
            override fun onCreate(db: android.database.sqlite.SQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `member_id` TEXT NOT NULL, `full_name` TEXT NOT NULL, `email` TEXT NOT NULL, `phone` TEXT NOT NULL, `password_hash` TEXT NOT NULL, `role` TEXT NOT NULL, `account_status` TEXT NOT NULL, `email_verified` INTEGER NOT NULL, `profile_image` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_member_id` ON `users` (`member_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_email` ON `users` (`email`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_phone` ON `users` (`phone`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `wallets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `currency` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wallets_user_id` ON `wallets` (`user_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `wallet_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `wallet_id` INTEGER NOT NULL, `user_id` INTEGER NOT NULL, `transaction_type` TEXT NOT NULL, `amount_kobo` INTEGER NOT NULL, `reference` TEXT NOT NULL, `description` TEXT NOT NULL, `status` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `approved_at` INTEGER, FOREIGN KEY(`wallet_id`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_wallet_id` ON `wallet_transactions` (`wallet_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallet_transactions_user_id` ON `wallet_transactions` (`user_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wallet_transactions_reference` ON `wallet_transactions` (`reference`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `contribution_programmes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programme_name` TEXT NOT NULL, `description` TEXT NOT NULL, `daily_amount_kobo` INTEGER NOT NULL, `start_date` TEXT NOT NULL, `closing_date` TEXT NOT NULL, `contribution_frequency` TEXT NOT NULL, `status` TEXT NOT NULL, `created_at` INTEGER NOT NULL)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `member_programmes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `programme_id` INTEGER NOT NULL, `enrollment_date` TEXT NOT NULL, `status` TEXT NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`programme_id`) REFERENCES `contribution_programmes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_member_programmes_user_id` ON `member_programmes` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_member_programmes_programme_id` ON `member_programmes` (`programme_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_member_programmes_user_id_programme_id` ON `member_programmes` (`user_id`, `programme_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `contributions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `programme_id` INTEGER NOT NULL, `contribution_date` TEXT NOT NULL, `amount_kobo` INTEGER NOT NULL, `payment_status` TEXT NOT NULL, `transaction_id` INTEGER, `created_at` INTEGER NOT NULL, `approved_at` INTEGER, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`programme_id`) REFERENCES `contribution_programmes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`transaction_id`) REFERENCES `wallet_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contributions_user_id` ON `contributions` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contributions_programme_id` ON `contributions` (`programme_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contributions_transaction_id` ON `contributions` (`transaction_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contributions_user_id_programme_id_contribution_date` ON `contributions` (`user_id`, `programme_id`, `contribution_date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `idx_unique_active_daily_contribution` ON `contributions`(`user_id`, `programme_id`, `contribution_date`) WHERE `payment_status` IN ('PENDING', 'APPROVED')")

                db.execSQL("CREATE TABLE IF NOT EXISTS `payment_submissions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `programme_id` INTEGER NOT NULL, `amount_kobo` INTEGER NOT NULL, `transfer_reference` TEXT NOT NULL, `transfer_date` TEXT NOT NULL, `transfer_bank_name` TEXT NOT NULL, `receipt_path` TEXT NOT NULL, `verification_status` TEXT NOT NULL, `rejection_reason` TEXT, `verified_by` INTEGER, `submitted_at` INTEGER NOT NULL, `verified_at` INTEGER, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`programme_id`) REFERENCES `contribution_programmes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(`verified_by`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_submissions_user_id` ON `payment_submissions` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_submissions_programme_id` ON `payment_submissions` (`programme_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_submissions_verified_by` ON `payment_submissions` (`verified_by`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_submissions_transfer_reference` ON `payment_submissions` (`transfer_reference`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `bank_accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bank_name` TEXT NOT NULL, `account_name` TEXT NOT NULL, `account_number` TEXT NOT NULL, `is_active` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `notifications` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `message` TEXT NOT NULL, `notification_type` TEXT NOT NULL, `is_read` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_user_id` ON `notifications` (`user_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `audit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `administrator_id` INTEGER NOT NULL, `action` TEXT NOT NULL, `entity_type` TEXT NOT NULL, `entity_id` INTEGER, `description` TEXT NOT NULL, `created_at` INTEGER NOT NULL, FOREIGN KEY(`administrator_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_administrator_id` ON `audit_logs` (`administrator_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `contribution_streaks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `programme_id` INTEGER NOT NULL, `current_streak` INTEGER NOT NULL, `longest_streak` INTEGER NOT NULL, `last_approved_date` TEXT, `updated_at` INTEGER NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`programme_id`) REFERENCES `contribution_programmes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contribution_streaks_user_id` ON `contribution_streaks` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contribution_streaks_programme_id` ON `contribution_streaks` (`programme_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_contribution_streaks_user_id_programme_id` ON `contribution_streaks` (`user_id`, `programme_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `password_reset_tokens` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `token_hash` TEXT NOT NULL, `expires_at` INTEGER NOT NULL, `used_at` INTEGER, `created_at` INTEGER NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_password_reset_tokens_user_id` ON `password_reset_tokens` (`user_id`)")

                db.execSQL("CREATE TABLE IF NOT EXISTS `email_verification_codes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `user_id` INTEGER NOT NULL, `email` TEXT NOT NULL, `code_hash` TEXT NOT NULL, `expires_at` INTEGER NOT NULL, `attempts` INTEGER NOT NULL, `used_at` INTEGER, `created_at` INTEGER NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_email_verification_codes_user_id` ON `email_verification_codes` (`user_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_email_verification_codes_email` ON `email_verification_codes` (`email`)")

                db.execSQL(
                    "INSERT INTO users (id, member_id, full_name, email, phone, password_hash, role, account_status, email_verified, created_at, updated_at) VALUES (1, 'RM-2026-0999', 'Legacy Member', 'legacy@royalmoney.app', '+2348099999999', ?, 'MEMBER', 'PENDING_VERIFICATION', 0, 1000, 1000)",
                    arrayOf<Any>(legacyHash)
                )
                db.execSQL("INSERT INTO wallets (id, user_id, currency, created_at, updated_at) VALUES (1, 1, 'NGN', 1000, 1000)")
                val oldAdminHash = SecurityManager.hashPassword("OldAdminPass#1")
                db.execSQL(
                    "INSERT INTO users (id, member_id, full_name, email, phone, password_hash, role, account_status, email_verified, created_at, updated_at) VALUES (2, 'RM-ADMIN-0001', 'Victoria Sterling', 'abdulwarithsalako@gmail.com', '+2348000000001', ?, 'ADMIN', 'ACTIVE', 1, 1000, 1000)",
                    arrayOf<Any>(oldAdminHash)
                )
                db.execSQL("INSERT INTO wallets (id, user_id, currency, created_at, updated_at) VALUES (2, 2, 'NGN', 1000, 1000)")
            }

            override fun onUpgrade(db: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        rawDb.writableDatabase.close()
        rawDb.close()

        // Re-open with Room at v12 — must preserve legacy user, activate PENDING_VERIFICATION -> ACTIVE, set admin PIN to 123456, default desiredDailyAmountKobo to 100_000L, add payout bank columns, add security_events, and ensure Sterling Bank treasury account exists
        database = RoyalMoneyDatabase.build(context)
        assertEquals(2, database.userDao().countAll())
        val migratedUser = database.userDao().findByEmail("legacy@royalmoney.app")
        assertNotNull(migratedUser)
        assertEquals(com.example.data.local.AccountStatus.ACTIVE, migratedUser?.accountStatus)
        assertEquals(100_000L, migratedUser?.desiredDailyAmountKobo)
        assertEquals("", migratedUser?.payoutBankName)
        val migratedAdmin = database.userDao().findByEmail("abdulwarithsalako@gmail.com")
        assertNotNull(migratedAdmin)
        assertTrue(SecurityManager.verifyPassword("123456", migratedAdmin!!.passwordHash))
        assertEquals(0, database.withdrawalRequestDao().observePendingCount().first())
        assertEquals(0, database.securityEventDao().observeRecent().first().size)
        val activeBanks = database.bankAccountDao().observeActive().first()
        assertTrue(activeBanks.any {
            it.bankName == "STERLING BANK" &&
                it.accountNumber == "0139351634" &&
                it.accountName == "CHUDIZY UNIVERSAL LTD"
        })
    }
}
