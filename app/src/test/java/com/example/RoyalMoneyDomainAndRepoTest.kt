package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PaymentStatus
import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoyalMoneyDomainAndRepoTest {

    @Test
    fun `formatters validate strict calendar dates and kobo precision`() {
        assertEquals("₦1,000.00", Formatters.formatKobo(100_000L))
        assertEquals("₦••••••", Formatters.formatKobo(100_000L, hidden = true))
        assertEquals(150_050L, Formatters.parseNairaToKobo("1,500.50"))
        assertEquals(150_050L, Formatters.parseNairaToKobo("₦ 1,500.50"))
        assertEquals(1_999L, Formatters.parseNairaToKobo("19.99"))
        assertNull(Formatters.parseNairaToKobo("0"))
        assertNull(Formatters.parseNairaToKobo("-500"))
        assertNull(Formatters.parseNairaToKobo("1000..5"))

        assertEquals("Nov 20, 2026", Formatters.formatShortDate("2026-11-20"))
        assertNotNull(Formatters.parseIsoToEpochDay("2026-11-20"))
        assertNull(Formatters.parseIsoToEpochDay("2026-02-30"))
        assertNull(Formatters.parseIsoToEpochDay("2026-13-01"))
        assertNull(Formatters.parseIsoToEpochDay("not-a-date"))
    }

    @Test
    fun `streak calculator computes consecutive and longest runs capped at 31 days`() {
        val today = "2026-11-20"
        val summary = StreakCalculator.calculate(
            approvedDates = listOf("2026-11-14", "2026-11-15", "2026-11-16", "2026-11-19", "2026-11-20"),
            todayIso = today
        )
        assertEquals(2, summary.currentStreak)
        assertEquals(3, summary.longestStreak)
        assertEquals("2026-11-20", summary.lastApprovedDate)
        assertTrue(summary.contributedToday)

        val longRunDates = (0 until 34).map { Formatters.addDaysIso("2026-10-01", it) }
        val capped = StreakCalculator.calculate(
            approvedDates = longRunDates,
            todayIso = longRunDates.last()
        )
        assertEquals(31, capped.currentStreak)
        assertEquals(31, capped.longestStreak)
    }

    @Test
    fun `manual transfer stays pending until admin verifies and blocks duplicates`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<RoyalMoneyApp>()
        try {
            val repo = app.repository
            val today = Formatters.todayIsoDate()

        // 1. Sign in as seeded member
        val memberLogin = repo.login("member@royalmoney.app", "RoyalMember#2026")
        assertTrue(memberLogin.isSuccess)
        val member = memberLogin.getOrThrow()

        val fakeReceipt = File(app.filesDir, "test_receipt.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        }

        // 2. Submit manual payment -> must remain PENDING with ₦0.00 verified balance
        val subResult = repo.submitManualPayment(
            programmeId = 1L,
            transferReference = "NIP-TEST-001",
            transferDate = today,
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = fakeReceipt.absolutePath
        )
        assertTrue(subResult.isSuccess)
        val submissionId = subResult.getOrThrow()

        assertEquals(0L, repo.observeVerifiedBalanceKobo(member.id).first())
        assertEquals(100_000L, repo.observePendingBalanceKobo(member.id).first())

        // 3. Duplicate transfer reference & duplicate daily date must be blocked
        val dupRef = repo.submitManualPayment(
            programmeId = 1L,
            transferReference = "NIP-TEST-001",
            transferDate = today,
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = fakeReceipt.absolutePath
        )
        assertTrue(dupRef.isFailure)

        val dupDate = repo.submitManualPayment(
            programmeId = 1L,
            transferReference = "NIP-TEST-002",
            transferDate = today,
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = fakeReceipt.absolutePath
        )
        assertTrue(dupDate.isFailure)

        // 4. Invalid calendar date must be rejected
        val invalidDate = repo.submitManualPayment(
            programmeId = 1L,
            transferReference = "NIP-TEST-003",
            transferDate = "2026-02-30",
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = fakeReceipt.absolutePath
        )
        assertTrue(invalidDate.isFailure)

        // 5. Member cannot verify payments (RBAC enforcement)
        val memberVerifyAttempt = repo.verifyPaymentSubmission(submissionId, approve = true, rejectionReason = null)
        assertTrue(memberVerifyAttempt.isFailure)

        // 6. Admin logs in and approves payment -> wallet & streak update atomically
        repo.logout()
        val adminLogin = repo.login("abdulwarithsalako@gmail.com", "123456")
        assertTrue(adminLogin.isSuccess)

        val approveResult = repo.verifyPaymentSubmission(submissionId, approve = true, rejectionReason = null)
        assertTrue(approveResult.isSuccess)

        // Duplicate approval must be blocked
        val dupApprove = repo.verifyPaymentSubmission(submissionId, approve = true, rejectionReason = null)
        assertTrue(dupApprove.isFailure)

        assertEquals(100_000L, repo.observeVerifiedBalanceKobo(member.id).first())
        assertEquals(0L, repo.observePendingBalanceKobo(member.id).first())
        val streak = repo.observeOverallStreak(member.id).first()
        assertEquals(1, streak.currentStreak)
        assertEquals(PaymentStatus.APPROVED, repo.observeMemberHistory(member.id).first().first().paymentStatus)

        // 7. SQLite backup & PRAGMA integrity_check verification
        val backup = repo.createDatabaseBackup(recordAudit = true).getOrThrow()
        assertTrue(repo.verifyBackupIntegrity(backup.filePath))

        val corrupted = File(app.filesDir, "corrupted_backup.db").apply {
            writeText("SQLite format 3\u0000not-a-valid-sqlite-database-body-padding-to-exceed-100-bytes-xxxxxxxxxxxxxxxxxxxxxxxxxxxx")
        }
            assertFalse(repo.verifyBackupIntegrity(corrupted.absolutePath))
        } finally {
            app.database.close()
        }
    }

    @Test
    fun `phone and pin registration supports optional email existing users and forgot pin`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<RoyalMoneyApp>()
        try {
        val syncedCalls = mutableListOf<Triple<String?, String, String>>()
        val fakeGateway = object : com.example.security.EmailVerificationGateway {
            override suspend fun sendVerificationEmail(
                email: String,
                password: String,
                fullName: String
            ): Result<String?> = Result.success("firebase-uid-legacy")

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
                syncedCalls.add(Triple(email, memberId, fullName))
                return Result.success("firebase-uid-1")
            }

            override suspend fun signOutFirebase() = Unit
        }
        val repo = com.example.data.repository.RoyalMoneyRepository(
            database = app.database,
            backupManager = app.backupManager,
            sessionStore = app.sessionStore,
            emailVerificationGateway = fakeGateway
        )
        repo.logout()
        assertNull(repo.resolveCurrentUser())

        // 1. Register using phone + 4-digit PIN WITHOUT email (optional email omitted)
        val phoneOnly1 = repo.registerMember(
            fullName = "Adaeze Okafor",
            phone = "0801 234 5678",
            pin = "4321",
            optionalEmail = "",
            payoutBankName = "GTBank",
            payoutAccountName = "Adaeze Okafor",
            payoutAccountNumber = "0123456789"
        )
        assertTrue(phoneOnly1.isSuccess)
        val user1 = phoneOnly1.getOrThrow()
        assertEquals("08012345678", user1.phone)
        assertEquals("GTBank", user1.payoutBankName)
        assertEquals("0123456789", user1.payoutAccountNumber)
        assertEquals(com.example.data.local.AccountStatus.ACTIVE, user1.accountStatus)
        assertNull(Formatters.displayEmail(user1.email))
        assertNotNull(repo.resolveCurrentUser())

        // 2. Register a second user WITHOUT email -> must not conflict on synthetic email placeholder
        repo.logout()
        val phoneOnly2 = repo.registerMember(
            fullName = "Chinedu Bello",
            phone = "+2348098765432",
            pin = "123456",
            optionalEmail = "",
            payoutBankName = "Access Bank",
            payoutAccountName = "Chinedu Bello",
            payoutAccountNumber = "0987654321"
        )
        assertTrue(phoneOnly2.isSuccess)
        val user2 = phoneOnly2.getOrThrow()
        assertEquals("+2348098765432", user2.phone)

        // Duplicate normalized phone (+2348012345678 == 08012345678) must be rejected
        assertTrue(
            repo.registerMember(
                fullName = "Duplicate Phone",
                phone = "+2348012345678",
                pin = "9999",
                optionalEmail = "",
                payoutBankName = "Zenith Bank",
                payoutAccountName = "Duplicate Phone",
                payoutAccountNumber = "1122334455"
            ).isFailure
        )

        // 3. Register with optional email -> syncs Firebase profile cleanly
        repo.logout()
        val withEmail = repo.registerMember(
            fullName = "Tunde Bakare",
            phone = "08033344455",
            pin = "7890",
            optionalEmail = "tunde.test@gmail.com",
            payoutBankName = "Zenith Bank",
            payoutAccountName = "Tunde Bakare",
            payoutAccountNumber = "2233445566"
        )
        assertTrue(withEmail.isSuccess)
        assertEquals("tunde.test@gmail.com", Formatters.displayEmail(withEmail.getOrThrow().email))
        assertTrue(syncedCalls.any { it.first == "tunde.test@gmail.com" && it.third == "Tunde Bakare" })

        // 4. Sign in using phone + PIN (including +234 vs 080 formatting)
        repo.logout()
        assertTrue(repo.login("+2348012345678", "4321").isSuccess)
        repo.logout()
        assertTrue(repo.login("08098765432", "123456").isSuccess)
        repo.logout()
        assertTrue(repo.login("08012345678", "0000").isFailure)

        // 5. Forgot PIN flow by phone number
        val resetCode = repo.requestPasswordReset("08012345678").getOrThrow()
        assertTrue(repo.resetPassword("08012345678", "000000", "5678", "5678").isFailure)
        assertTrue(repo.resetPassword("08012345678", resetCode, "5678", "5678").isSuccess)
        assertTrue(repo.login("08012345678", "4321").isFailure)
        assertTrue(repo.login("08012345678", "5678").isSuccess)

        // 6. Existing seeded users still sign in by email OR phone + existing PIN/password
        repo.logout()
        assertTrue(repo.login("abdulwarithsalako@gmail.com", "123456").isSuccess)
        repo.logout()
        assertTrue(repo.login("08000000001", "123456").isSuccess)
        repo.logout()
        assertTrue(repo.login("member@royalmoney.app", "RoyalMember#2026").isSuccess)
            repo.logout()
            assertTrue(repo.login("08000000002", "RoyalMember#2026").isSuccess)

            // 7. Admin-registered member is enrolled in default programme and receives welcome notification
            repo.logout()
            assertTrue(repo.login("abdulwarithsalako@gmail.com", "123456").isSuccess)
            val adminCreatedId = repo.adminRegisterMember(
                fullName = "Kemi Adeyemi",
                phone = "08055566677",
                email = "",
                pinOrPassword = "4455",
                desiredDailyAmountKobo = 150_000L,
                payoutBankName = "UBA",
                payoutAccountName = "Kemi Adeyemi",
                payoutAccountNumber = "3344556677"
            ).getOrThrow()
            assertTrue(repo.observeAssignedProgrammes(adminCreatedId).first().isNotEmpty())
            assertTrue(repo.observeNotifications(adminCreatedId).first().any { it.notificationType == "WELCOME" })
        } finally {
            app.database.close()
        }
    }

    @Test
    fun `end of month withdrawal window detects last 3 days across varying month lengths`() {
        fun millisFor(year: Int, monthOneBased: Int, day: Int): Long {
            return java.util.Calendar.getInstance().apply {
                clear()
                set(year, monthOneBased - 1, day, 12, 0, 0)
            }.timeInMillis
        }

        // Nov 20 (30-day month) -> window Nov 28 - Nov 30, 8 days left
        val nov20 = Formatters.endOfMonthWithdrawalWindow(millisFor(2026, 11, 20))
        assertFalse(nov20.isEligible)
        assertEquals("2026-11-28", nov20.windowStartIso)
        assertEquals("2026-11-30", nov20.windowEndIso)
        assertEquals(8, nov20.daysUntilWindow)

        // Nov 28 -> eligible
        val nov28 = Formatters.endOfMonthWithdrawalWindow(millisFor(2026, 11, 28))
        assertTrue(nov28.isEligible)
        assertEquals(0, nov28.daysUntilWindow)

        // Feb 26, 2026 (non-leap) -> eligible (26..28)
        val feb26 = Formatters.endOfMonthWithdrawalWindow(millisFor(2026, 2, 26))
        assertTrue(feb26.isEligible)
        assertEquals("2026-02-26", feb26.windowStartIso)
        assertEquals("2026-02-28", feb26.windowEndIso)

        // Feb 26, 2024 (leap year) -> not eligible yet (27..29), 1 day left
        val leapFeb26 = Formatters.endOfMonthWithdrawalWindow(millisFor(2024, 2, 26))
        assertFalse(leapFeb26.isEligible)
        assertEquals("2024-02-27", leapFeb26.windowStartIso)
        assertEquals("2024-02-29", leapFeb26.windowEndIso)
        assertEquals(1, leapFeb26.daysUntilWindow)
    }

    @Test
    fun `withdrawals enforce end of month window available balance rbac and atomic ledger debit`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<RoyalMoneyApp>()
        try {
        val repo = app.repository
        val today = Formatters.todayIsoDate()

        val fakeReceipt = File(app.filesDir, "withdrawal_test_receipt.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        }

        // 1. Seeded member submits & admin approves a ₦1,000.00 (100,000 kobo) contribution
        val member = repo.login("member@royalmoney.app", "RoyalMember#2026").getOrThrow()
        val subId = repo.submitManualPayment(
            programmeId = 1L,
            transferReference = "NIP-WDL-SEED-01",
            transferDate = today,
            transferBankName = "GTBank",
            receiptUri = null,
            directReceiptPath = fakeReceipt.absolutePath
        ).getOrThrow()

        repo.logout()
        repo.login("abdulwarithsalako@gmail.com", "123456").getOrThrow()
        assertTrue(repo.verifyPaymentSubmission(subId, approve = true, rejectionReason = null).isSuccess)
        repo.logout()
        repo.login("member@royalmoney.app", "RoyalMember#2026").getOrThrow()
        assertEquals(100_000L, repo.observeVerifiedBalanceKobo(member.id).first())

        val midMonthMillis = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.NOVEMBER, 15, 10, 0, 0)
        }.timeInMillis
        val monthEndMillis = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, java.util.Calendar.NOVEMBER, 29, 10, 0, 0)
        }.timeInMillis

        // 2. Mid-month withdrawal must be blocked
        val midMonthAttempt = repo.submitWithdrawalRequest(
            amountKobo = 50_000L,
            destinationBankName = "GTBank",
            destinationAccountName = "Alexander Cole",
            destinationAccountNumber = "0123456789",
            nowMillis = midMonthMillis
        )
        assertTrue(midMonthAttempt.isFailure)

        // 3. Month-end withdrawal exceeding verified balance must be blocked
        val overBalanceAttempt = repo.submitWithdrawalRequest(
            amountKobo = 150_000L,
            destinationBankName = "GTBank",
            destinationAccountName = "Alexander Cole",
            destinationAccountNumber = "0123456789",
            nowMillis = monthEndMillis
        )
        assertTrue(overBalanceAttempt.isFailure)

        // 4. Valid month-end withdrawal of ₦600.00 (60,000 kobo) succeeds as PENDING
        val wdlId = repo.submitWithdrawalRequest(
            amountKobo = 60_000L,
            destinationBankName = "GTBank",
            destinationAccountName = "Alexander Cole",
            destinationAccountNumber = "0123456789",
            nowMillis = monthEndMillis
        ).getOrThrow()

        assertEquals(60_000L, repo.observePendingWithdrawalsKobo(member.id).first())
        assertEquals(100_000L, repo.observeVerifiedBalanceKobo(member.id).first())

        // 5. Overlapping second withdrawal exceeding (100k - 60k = 40k) must be blocked
        val overlapAttempt = repo.submitWithdrawalRequest(
            amountKobo = 50_000L,
            destinationBankName = "GTBank",
            destinationAccountName = "Alexander Cole",
            destinationAccountNumber = "0123456789",
            nowMillis = monthEndMillis
        )
        assertTrue(overlapAttempt.isFailure)

        // 6. Member cannot approve own withdrawal (RBAC)
        val memberApproveAttempt = repo.verifyWithdrawalRequest(wdlId, approve = true, rejectionReason = null)
        assertTrue(memberApproveAttempt.isFailure)
        assertTrue(memberApproveAttempt.exceptionOrNull() is SecurityException)

        // 7. Admin approves withdrawal -> deducts 60,000 kobo leaving 40,000 kobo, keeps gross received at 100,000 kobo
        repo.logout()
        repo.login("abdulwarithsalako@gmail.com", "123456").getOrThrow()
        assertTrue(repo.verifyWithdrawalRequest(wdlId, approve = true, rejectionReason = null).isSuccess)
        assertTrue(repo.verifyWithdrawalRequest(wdlId, approve = true, rejectionReason = null).isFailure)

        assertEquals(40_000L, repo.observeVerifiedBalanceKobo(member.id).first())
        assertEquals(0L, repo.observePendingWithdrawalsKobo(member.id).first())
        assertEquals(100_000L, repo.observeTotalMoneyReceivedKobo().first())

        val txs = repo.observeWalletTransactions(member.id).first()
        assertTrue(txs.any { it.transactionType == com.example.data.local.TransactionType.WITHDRAWAL_DEBIT && it.amountKobo == -60_000L })
        val audits = repo.observeAuditLogs().first()
        assertTrue(audits.any { it.action == "APPROVE_WITHDRAWAL" })
        } finally {
            app.database.close()
        }
    }
}
