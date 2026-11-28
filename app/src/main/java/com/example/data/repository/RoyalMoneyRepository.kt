package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.AccountStatus
import com.example.data.local.AdminPaymentDetail
import com.example.data.local.AdminWithdrawalDetail
import com.example.data.local.AuditLogDetail
import com.example.data.local.AuditLogEntity
import com.example.data.local.BackupRecord
import com.example.data.local.BankAccountEntity
import com.example.data.local.ContributionEntity
import com.example.data.local.ContributionHistoryRow
import com.example.data.local.ContributionProgrammeEntity
import com.example.data.local.ContributionStreakEntity
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.EmailVerificationCodeEntity
import com.example.data.local.FinancialReportRow
import com.example.data.local.MemberOverviewRow
import com.example.data.local.MemberProgrammeEntity
import com.example.data.local.NotificationEntity
import com.example.data.local.PasswordResetTokenEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentSubmissionEntity
import com.example.data.local.ProgrammeStatus
import com.example.data.local.RoyalMoneyDatabase
import com.example.data.local.SecurityEventEntity
import com.example.data.local.TransactionType
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.local.WalletEntity
import com.example.data.local.WalletTransactionEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import com.example.domain.StreakSummary
import com.example.security.EmailVerificationGateway
import com.example.security.FirebaseSecurityGateway
import com.example.security.GoogleSignInIdentity
import com.example.security.HttpsMasterSecurityGateway
import com.example.security.MasterSecurityGateway
import com.example.security.RotatingMasterPasswordState
import com.example.security.SecurityEventsSnapshot
import com.example.security.SecurityManager
import com.example.security.SecurityVerificationOutcome
import com.example.security.SessionStore
import com.example.security.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import java.util.Locale

class EmailVerificationRequiredException(
    val email: String,
    message: String = "Open the verification link sent to $email to activate your account."
) : IllegalStateException(message)

data class PeriodReportSummary(
    val dailyApprovedKobo: Long,
    val weeklyApprovedKobo: Long,
    val monthlyApprovedKobo: Long,
    val totalApprovedKobo: Long,
    val totalPendingKobo: Long,
    val totalRejectedCount: Int
)

class RoyalMoneyRepository(
    private val database: RoyalMoneyDatabase,
    private val backupManager: DatabaseBackupManager,
    private val sessionStore: SessionStore,
    private val emailVerificationGateway: EmailVerificationGateway,
    private val masterSecurityGateway: MasterSecurityGateway = HttpsMasterSecurityGateway()
) {
    private val userDao = database.userDao()
    private val walletDao = database.walletDao()
    private val walletTxDao = database.walletTransactionDao()
    private val programmeDao = database.contributionProgrammeDao()
    private val memberProgrammeDao = database.memberProgrammeDao()
    private val contributionDao = database.contributionDao()
    private val submissionDao = database.paymentSubmissionDao()
    private val bankAccountDao = database.bankAccountDao()
    private val notificationDao = database.notificationDao()
    private val auditLogDao = database.auditLogDao()
    private val streakDao = database.contributionStreakDao()
    private val resetTokenDao = database.passwordResetTokenDao()
    private val emailCodeDao = database.emailVerificationCodeDao()
    private val withdrawalDao = database.withdrawalRequestDao()
    private val securityEventDao = database.securityEventDao()

    val authTokenFlow: Flow<String?> = sessionStore.tokenFlow
    val preferencesFlow: Flow<UserPreferences> = sessionStore.preferencesFlow

    suspend fun resolveCurrentUser(): UserEntity? {
        val token = sessionStore.getToken()
        val claims = SecurityManager.verifySessionToken(token) ?: return null
        val user = userDao.findById(claims.userId) ?: return null
        if (user.accountStatus != AccountStatus.ACTIVE) {
            sessionStore.clearSessionToken()
            return null
        }
        return user
    }

    private fun validatePin(pin: String) {
        require(Formatters.isValidPin(pin)) {
            "PIN must be 4 to 6 numeric digits."
        }
    }

    private fun validatePinOrLegacyPassword(credential: String) {
        val ok = Formatters.isValidPin(credential) || Formatters.isValidLegacyPassword(credential)
        require(ok) {
            "Enter a 4 to 6 digit PIN (or an 8+ character password with uppercase letter and number)."
        }
    }

    private suspend fun findUserByPhoneNormalized(rawPhone: String): UserEntity? {
        val trimmed = rawPhone.trim()
        if (trimmed.isBlank()) return null
        val candidates = Formatters.phoneLookupCandidates(trimmed)
        return userDao.findByPhone(trimmed)
            ?: if (candidates.isNotEmpty()) userDao.findByPhoneCandidates(candidates) else null
    }

    private suspend fun findUserByIdentifier(identifier: String): UserEntity? {
        val clean = identifier.trim()
        if (clean.isBlank()) return null
        return if (clean.contains("@")) {
            if (Formatters.isSyntheticNoEmailPlaceholder(clean)) null
            else userDao.findByEmail(clean.lowercase())
        } else {
            findUserByPhoneNormalized(clean) ?: userDao.findByEmailOrPhone(clean)
        }
    }

    suspend fun registerMember(
        fullName: String,
        phone: String,
        pin: String,
        optionalEmail: String = "",
        desiredDailyAmountKobo: Long = Formatters.MIN_DAILY_CONTRIBUTION_KOBO,
        payoutBankName: String = "",
        payoutAccountName: String = "",
        payoutAccountNumber: String = ""
    ): Result<UserEntity> = runCatching {
        val cleanName = fullName.trim()
        val cleanPhone = Formatters.normalizePhoneForStorage(phone)
        val cleanEmail = optionalEmail.trim().lowercase()
        val cleanPayoutBank = payoutBankName.trim()
        val cleanPayoutAccName = payoutAccountName.trim()
        val cleanPayoutAccNum = payoutAccountNumber.trim()

        require(cleanName.length >= 2) { "Full name is required." }
        require(Formatters.isValidPhoneNumber(cleanPhone)) { "Enter a valid phone number (7–15 digits)." }
        require(Formatters.isValidDesiredAmountKobo(desiredDailyAmountKobo)) {
            "Minimum desired contribution amount is ₦1,000.00."
        }
        require(cleanPayoutBank.length >= 2) {
            "Enter your bank name for end-of-month withdrawals."
        }
        require(cleanPayoutAccName.length >= 2) {
            "Enter the bank account holder name for end-of-month withdrawals."
        }
        require(Formatters.isValidBankAccountNumber(cleanPayoutAccNum)) {
            "Enter a valid numeric withdrawal account number (6–12 digits)."
        }
        validatePin(pin)
        require(Formatters.isValidOptionalEmail(cleanEmail)) {
            "Enter a valid email address or leave it blank."
        }

        require(findUserByPhoneNormalized(cleanPhone) == null) {
            "An account with this phone number already exists."
        }
        if (cleanEmail.isNotBlank()) {
            require(userDao.findByEmail(cleanEmail) == null) {
                "An account with this email address already exists."
            }
        }

        val now = System.currentTimeMillis()
        val today = Formatters.todayIsoDate(now)
        val pinHash = SecurityManager.hashPassword(pin)
        var storedEmail = if (cleanEmail.isNotBlank()) {
            cleanEmail
        } else {
            Formatters.buildUnprovidedEmailPlaceholder(cleanPhone)
        }
        if (cleanEmail.isBlank() && userDao.findByEmail(storedEmail) != null) {
            storedEmail = Formatters.buildUnprovidedEmailPlaceholder("${cleanPhone}_$now")
        }

        val createdUser = database.withTransaction {
            val nextNumber = userDao.countAll() + 1001
            val memberCode = String.format(Locale.US, "RM-2026-%04d", nextNumber)

            val user = UserEntity(
                memberId = memberCode,
                fullName = cleanName,
                email = storedEmail,
                phone = cleanPhone,
                passwordHash = pinHash,
                role = UserRole.MEMBER,
                accountStatus = AccountStatus.ACTIVE,
                emailVerified = cleanEmail.isNotBlank(),
                desiredDailyAmountKobo = desiredDailyAmountKobo,
                payoutBankName = cleanPayoutBank,
                payoutAccountName = cleanPayoutAccName,
                payoutAccountNumber = cleanPayoutAccNum,
                createdAt = now,
                updatedAt = now
            )
            val userId = userDao.insert(user)

            walletDao.insert(
                WalletEntity(
                    userId = userId,
                    currency = "NGN",
                    createdAt = now,
                    updatedAt = now
                )
            )

            // Enroll in default programme #1 if active
            val defaultProg = programmeDao.findById(1L)?.takeIf { it.status == ProgrammeStatus.ACTIVE }
            defaultProg?.let { prog ->
                memberProgrammeDao.insert(
                    MemberProgrammeEntity(
                        userId = userId,
                        programmeId = prog.id,
                        enrollmentDate = today,
                        status = AccountStatus.ACTIVE
                    )
                )
                streakDao.upsert(
                    ContributionStreakEntity(
                        userId = userId,
                        programmeId = prog.id,
                        currentStreak = 0,
                        longestStreak = 0,
                        updatedAt = now
                    )
                )
            }

            notificationDao.insert(
                NotificationEntity(
                    userId = userId,
                    title = "Welcome to PRECIOUSMONEY",
                    message = "Save Daily, Grow Financially. Your daily goal is ${Formatters.formatKobo(desiredDailyAmountKobo)} (up to ${StreakCalculator.MAX_STREAK_DAYS}-day streak). Member ID: $memberCode.",
                    notificationType = "WELCOME",
                    isRead = false,
                    createdAt = now
                )
            )
            user.copy(id = userId)
        }

        // Maintain Firebase Auth & Firestore integration non-blockingly when optional email is provided
        runCatching {
            emailVerificationGateway.registerMemberProfileInFirebase(
                email = cleanEmail.ifBlank { null },
                pinOrPassword = pin,
                memberId = createdUser.memberId,
                fullName = createdUser.fullName
            )
        }

        val token = SecurityManager.generateSessionToken(createdUser.id, createdUser.role, now)
        sessionStore.saveSession(token, rememberMe = true, identifier = cleanPhone)

        createdUser
    }

    suspend fun verifyEmailLinkStatus(email: String): Result<UserEntity> = runCatching {
        val cleanEmail = email.trim().lowercase()
        require(cleanEmail.contains("@")) { "Valid email address is required." }

        val user = userDao.findByEmail(cleanEmail)
            ?: throw IllegalArgumentException("No account found for '$cleanEmail'.")
        if (user.emailVerified && user.accountStatus == AccountStatus.ACTIVE) {
            val token = SecurityManager.generateSessionToken(user.id, user.role)
            sessionStore.saveSession(token, rememberMe = true, identifier = cleanEmail)
            return@runCatching user
        }
        require(user.accountStatus == AccountStatus.PENDING_VERIFICATION) {
            "Account cannot be verified in its current status (${user.accountStatus})."
        }

        val isVerified = emailVerificationGateway.checkEmailVerified(cleanEmail).getOrThrow()
        if (!isVerified) {
            throw IllegalStateException(
                "Email not verified yet. Open Gmail, tap the verification link sent to $cleanEmail, then tap I Have Verified My Email."
            )
        }

        val now = System.currentTimeMillis()
        database.withTransaction {
            userDao.activateVerifiedUser(user.id, now)
        }

        val activatedUser = userDao.findById(user.id) ?: user.copy(
            accountStatus = AccountStatus.ACTIVE,
            emailVerified = true,
            updatedAt = now
        )
        emailVerificationGateway.syncVerifiedProfile(
            memberId = activatedUser.memberId,
            fullName = activatedUser.fullName,
            emailVerified = true
        )
        val token = SecurityManager.generateSessionToken(activatedUser.id, activatedUser.role, now)
        sessionStore.saveSession(token, rememberMe = true, identifier = cleanEmail)
        activatedUser
    }

    suspend fun resendVerificationLink(email: String): Result<Unit> = runCatching {
        val cleanEmail = email.trim().lowercase()
        val user = userDao.findByEmail(cleanEmail)
            ?: throw IllegalArgumentException("No account found for '$cleanEmail'.")
        require(!user.emailVerified && user.accountStatus == AccountStatus.PENDING_VERIFICATION) {
            "This email address is already verified."
        }
        emailVerificationGateway.resendVerificationEmail(cleanEmail).getOrThrow()
    }

    suspend fun completeGoogleSignIn(identity: GoogleSignInIdentity): Result<UserEntity> = runCatching {
        val cleanEmail = identity.email.trim().lowercase()
        require(cleanEmail.contains("@")) { "Google account email is missing." }
        val cleanName = identity.fullName.trim().ifBlank { cleanEmail.substringBefore("@") }
        val now = System.currentTimeMillis()
        val today = Formatters.todayIsoDate(now)

        val isAuthorizedAdmin = FirebaseSecurityGateway.isAuthorizedAdminEmail(
            email = cleanEmail,
            emailVerified = identity.emailVerified
        )
        val existing = userDao.findByEmail(cleanEmail)
        val activeUser = if (existing != null) {
            when (existing.accountStatus) {
                AccountStatus.SUSPENDED -> throw IllegalStateException("Account suspended. Contact an administrator.")
                AccountStatus.DEACTIVATED -> throw IllegalStateException("Account deactivated. Contact an administrator.")
                AccountStatus.PENDING_VERIFICATION -> {
                    database.withTransaction {
                        userDao.activateVerifiedUser(existing.id, now)
                    }
                    userDao.findById(existing.id) ?: existing.copy(
                        accountStatus = AccountStatus.ACTIVE,
                        emailVerified = true,
                        updatedAt = now
                    )
                }
                else -> existing
            }
        } else {
            val generatedPasswordHash = SecurityManager.hashPassword(
                "GoogleAuth#${identity.uid.take(12)}#${now}"
            )
            val created = database.withTransaction {
                val nextNumber = userDao.countAll() + 1001
                val assignedRole = if (isAuthorizedAdmin) UserRole.ADMIN else UserRole.MEMBER
                val memberCode = if (isAuthorizedAdmin) {
                    String.format(Locale.US, "RM-ADMIN-%04d", nextNumber)
                } else {
                    String.format(Locale.US, "RM-2026-%04d", nextNumber)
                }
                val placeholderPhone = "google-${identity.uid.take(12)}"

                val newUser = UserEntity(
                    memberId = memberCode,
                    fullName = cleanName,
                    email = cleanEmail,
                    phone = placeholderPhone,
                    passwordHash = generatedPasswordHash,
                    role = assignedRole,
                    accountStatus = AccountStatus.ACTIVE,
                    emailVerified = true,
                    createdAt = now,
                    updatedAt = now
                )
                val userId = userDao.insert(newUser)

                walletDao.insert(
                    WalletEntity(
                        userId = userId,
                        currency = "NGN",
                        createdAt = now,
                        updatedAt = now
                    )
                )

                val defaultProg = programmeDao.findById(1L)?.takeIf { it.status == ProgrammeStatus.ACTIVE }
                defaultProg?.let { prog ->
                    memberProgrammeDao.insert(
                        MemberProgrammeEntity(
                            userId = userId,
                            programmeId = prog.id,
                            enrollmentDate = today,
                            status = AccountStatus.ACTIVE
                        )
                    )
                    streakDao.upsert(
                        ContributionStreakEntity(
                            userId = userId,
                            programmeId = prog.id,
                            currentStreak = 0,
                            longestStreak = 0,
                            updatedAt = now
                        )
                    )
                }

                notificationDao.insert(
                    NotificationEntity(
                        userId = userId,
                        title = "Welcome to PRECIOUSMONEY",
                        message = "Save Daily, Grow Financially. Your member ID is $memberCode. Transfer to the treasury bank account and upload your receipt to start your streak.",
                        notificationType = "WELCOME",
                        isRead = false,
                        createdAt = now
                    )
                )
                newUser.copy(id = userId)
            }
            created
        }

        if (activeUser.role == UserRole.MEMBER) {
            emailVerificationGateway.syncVerifiedProfile(
                memberId = activeUser.memberId,
                fullName = activeUser.fullName,
                emailVerified = true
            )
        }

        val token = SecurityManager.generateSessionToken(activeUser.id, activeUser.role, now)
        sessionStore.saveSession(token, rememberMe = true, identifier = cleanEmail)
        activeUser
    }

    suspend fun login(
        identifier: String,
        credential: String,
        rememberMe: Boolean = true
    ): Result<UserEntity> = runCatching {
        val cleanId = identifier.trim()
        require(cleanId.isNotBlank() && credential.isNotBlank()) {
            "Phone number (or email) and PIN are required."
        }

        val user = findUserByIdentifier(cleanId)
            ?: throw IllegalArgumentException("Invalid phone number/email or PIN.")
        if (!SecurityManager.verifyPassword(credential, user.passwordHash)) {
            throw IllegalArgumentException("Invalid phone number/email or PIN.")
        }

        val activeUser = when (user.accountStatus) {
            AccountStatus.ACTIVE -> user
            AccountStatus.PENDING_VERIFICATION -> {
                val now = System.currentTimeMillis()
                database.withTransaction {
                    userDao.activateVerifiedUser(user.id, now)
                }
                userDao.findById(user.id) ?: user.copy(
                    accountStatus = AccountStatus.ACTIVE,
                    emailVerified = true,
                    updatedAt = now
                )
            }
            AccountStatus.SUSPENDED -> throw IllegalStateException("Account suspended. Contact an administrator.")
            AccountStatus.DEACTIVATED -> throw IllegalStateException("Account deactivated. Contact an administrator.")
            else -> throw IllegalStateException("Account is not active. Contact an administrator.")
        }

        val token = SecurityManager.generateSessionToken(activeUser.id, activeUser.role)
        sessionStore.saveSession(token, rememberMe = rememberMe, identifier = cleanId)
        activeUser
    }

    suspend fun logout() {
        sessionStore.clearSessionToken()
        emailVerificationGateway.signOutFirebase()
    }

    /**
     * Generates a time-limited 6-digit PIN reset code stored hashed in `password_reset_tokens`.
     * Supports lookup by phone number (with format normalization) or email address.
     */
    suspend fun requestPasswordReset(identifier: String): Result<String> = runCatching {
        val cleanId = identifier.trim()
        require(cleanId.isNotBlank()) { "Enter your registered phone number or email." }
        val user = findUserByIdentifier(cleanId)
            ?: throw IllegalArgumentException("No account found for '$cleanId'.")

        val code = (100_000 + SecureRandom().nextInt(900_000)).toString()
        val now = System.currentTimeMillis()
        val expiresAt = now + 15L * 60L * 1000L

        resetTokenDao.insert(
            PasswordResetTokenEntity(
                userId = user.id,
                tokenHash = SecurityManager.hashPassword(code),
                expiresAt = expiresAt,
                createdAt = now
            )
        )
        code
    }

    suspend fun resetPassword(
        identifier: String,
        resetCode: String,
        newPin: String,
        confirmPin: String
    ): Result<Unit> = runCatching {
        val cleanId = identifier.trim()
        require(newPin == confirmPin) { "PINs do not match." }
        validatePinOrLegacyPassword(newPin)

        val user = findUserByIdentifier(cleanId)
            ?: throw IllegalArgumentException("Account not found.")
        val tokenRow = resetTokenDao.findLatestUnusedForUser(user.id)
            ?: throw IllegalArgumentException("No active reset code found. Request a new code.")

        val now = System.currentTimeMillis()
        require(now <= tokenRow.expiresAt) { "Reset code expired. Request a new code." }
        require(SecurityManager.verifyPassword(resetCode.trim(), tokenRow.tokenHash)) {
            "Invalid reset verification code."
        }

        database.withTransaction {
            userDao.updatePasswordHash(user.id, SecurityManager.hashPassword(newPin), now)
            resetTokenDao.markUsed(tokenRow.id, now)
        }
    }

    // Profile & Preferences
    suspend fun updateProfile(
        fullName: String,
        phone: String,
        payoutBankName: String = "",
        payoutAccountName: String = "",
        payoutAccountNumber: String = "",
        avatarUri: Uri?
    ): Result<Unit> = runCatching {
        val user = requireAuthenticatedActiveUser()
        val cleanName = fullName.trim()
        val cleanPhone = Formatters.normalizePhoneForStorage(phone)
        val cleanBank = payoutBankName.trim()
        val cleanAccName = payoutAccountName.trim()
        val cleanAccNum = payoutAccountNumber.trim()
        require(cleanName.length >= 2) { "Full name is required." }
        require(Formatters.isValidPhoneNumber(cleanPhone)) { "Enter a valid phone number (7–15 digits)." }
        val existingPhoneUser = findUserByPhoneNormalized(cleanPhone)
        require(existingPhoneUser == null || existingPhoneUser.id == user.id) {
            "Phone number is already registered to another member."
        }
        val anyBankField = cleanBank.isNotEmpty() || cleanAccName.isNotEmpty() || cleanAccNum.isNotEmpty()
        if (anyBankField) {
            require(cleanBank.length >= 2) { "Enter your withdrawal bank name." }
            require(cleanAccName.length >= 2) { "Enter the withdrawal account holder name." }
            require(Formatters.isValidBankAccountNumber(cleanAccNum)) {
                "Enter a valid numeric withdrawal account number (6–12 digits)."
            }
        }
        val persistedAvatar = avatarUri?.let { backupManager.persistAvatarImage(it) } ?: user.profileImage
        userDao.updateProfile(
            userId = user.id,
            fullName = cleanName,
            phone = cleanPhone,
            payoutBankName = cleanBank,
            payoutAccountName = cleanAccName,
            payoutAccountNumber = cleanAccNum,
            profileImage = persistedAvatar,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun changePassword(currentCredential: String, newCredential: String, confirmCredential: String): Result<Unit> = runCatching {
        val user = requireAuthenticatedActiveUser()
        require(SecurityManager.verifyPassword(currentCredential, user.passwordHash)) {
            "Current PIN / password is incorrect."
        }
        require(newCredential == confirmCredential) { "New PINs do not match." }
        validatePinOrLegacyPassword(newCredential)
        userDao.updatePasswordHash(user.id, SecurityManager.hashPassword(newCredential), System.currentTimeMillis())
    }

    suspend fun setHideBalance(hidden: Boolean) = sessionStore.setHideBalance(hidden)
    suspend fun setNotificationPreferences(daily: Boolean, alerts: Boolean) =
        sessionStore.setNotificationPreferences(daily, alerts)

    // Member Reactive Streams
    fun observeUser(userId: Long): Flow<UserEntity?> = userDao.observeById(userId)
    fun observeVerifiedBalanceKobo(userId: Long): Flow<Long> = walletTxDao.observeVerifiedBalanceKobo(userId)
    fun observePendingBalanceKobo(userId: Long): Flow<Long> = walletTxDao.observePendingBalanceKobo(userId)
    fun observePendingWithdrawalsKobo(userId: Long): Flow<Long> = withdrawalDao.observePendingWithdrawalsKobo(userId)
    fun observeMemberWithdrawals(userId: Long): Flow<List<WithdrawalRequestEntity>> = withdrawalDao.observeForUser(userId)
    fun observeWalletTransactions(userId: Long): Flow<List<WalletTransactionEntity>> = walletTxDao.observeForUser(userId)
    fun observeActiveProgrammes(): Flow<List<ContributionProgrammeEntity>> = programmeDao.observeActive()
    fun observeAssignedProgrammes(userId: Long): Flow<List<ContributionProgrammeEntity>> = memberProgrammeDao.observeAssignedForUser(userId)
    fun observeActiveBankAccounts(): Flow<List<BankAccountEntity>> = bankAccountDao.observeActive()
    fun observeMemberHistory(userId: Long): Flow<List<ContributionHistoryRow>> = contributionDao.observeMemberHistory(userId)
    fun observeNotifications(userId: Long): Flow<List<NotificationEntity>> = notificationDao.observeForUser(userId)
    fun observeUnreadNotificationCount(userId: Long): Flow<Int> = notificationDao.observeUnreadCount(userId)
    fun observeContributionStreaks(userId: Long): Flow<List<ContributionStreakEntity>> = streakDao.observeForUser(userId)

    fun observeOverallStreak(userId: Long): Flow<StreakSummary> =
        contributionDao.observeAllApprovedDates(userId).map { dates ->
            StreakCalculator.calculate(dates)
        }

    suspend fun markNotificationRead(id: Long) {
        val user = resolveCurrentUser() ?: return
        notificationDao.markRead(id, user.id)
    }

    suspend fun markAllNotificationsRead() {
        val user = resolveCurrentUser() ?: return
        notificationDao.markAllRead(user.id)
    }

    /**
     * Submits a manual bank transfer payment & receipt.
     * Rules:
     * - Forces PENDING status on submission, contribution, and wallet_transaction.
     * - Never credits wallet before administrator approval.
     * - Prevents duplicate transfer references & duplicate daily contributions.
     */
    suspend fun submitManualPayment(
        programmeId: Long = 1L,
        transferReference: String,
        transferDate: String,
        transferBankName: String,
        receiptUri: Uri?,
        directReceiptPath: String? = null,
        contributionAmountKobo: Long? = null
    ): Result<Long> = runCatching {
        val actor = requireAuthenticatedActiveUser()
        val cleanRef = transferReference.trim().uppercase()
        val cleanDate = transferDate.trim()
        val cleanBank = transferBankName.trim()

        require(cleanRef.length >= 6) { "Enter a valid bank transfer reference (min 6 characters)." }
        require(Formatters.parseIsoToEpochDay(cleanDate) != null) { "Enter a valid transfer date (YYYY-MM-DD)." }
        require(cleanBank.length >= 2) { "Enter the sending or destination bank name." }

        val effectiveAmountKobo = contributionAmountKobo
            ?: actor.desiredDailyAmountKobo.coerceAtLeast(Formatters.MIN_DAILY_CONTRIBUTION_KOBO)
        require(Formatters.isValidDesiredAmountKobo(effectiveAmountKobo)) {
            "Minimum contribution amount is ₦1,000.00."
        }

        val programme = programmeDao.findById(programmeId) ?: programmeDao.findById(1L)
            ?: throw IllegalArgumentException("Contribution ledger account not found.")

        val hasReceipt = receiptUri != null || !directReceiptPath.isNullOrBlank()
        require(hasReceipt) { "Upload a JPG, PNG, or PDF transfer receipt before submitting." }

        val persistedPath = when {
            !directReceiptPath.isNullOrBlank() -> directReceiptPath
            receiptUri != null -> backupManager.persistReceiptDocument(receiptUri)
            else -> error("Receipt required")
        }

        val wallet = walletDao.findByUserId(actor.id)
            ?: throw IllegalStateException("Member wallet missing.")
        val now = System.currentTimeMillis()

        database.withTransaction {
            require(submissionDao.countByReference(cleanRef) == 0 && walletTxDao.findByReference(cleanRef) == null) {
                "Duplicate transfer reference '$cleanRef'. Each bank transfer must use a unique reference."
            }

            require(contributionDao.countActiveForDate(actor.id, programme.id, cleanDate) == 0) {
                "Duplicate daily contribution: you already have a pending or approved payment on $cleanDate."
            }

            // Auto-enroll member in default ledger anchor if needed
            if (memberProgrammeDao.findEnrollment(actor.id, programme.id) == null) {
                memberProgrammeDao.insert(
                    MemberProgrammeEntity(
                        userId = actor.id,
                        programmeId = programme.id,
                        enrollmentDate = Formatters.todayIsoDate(now),
                        status = AccountStatus.ACTIVE
                    )
                )
            }

            val txId = walletTxDao.insert(
                WalletTransactionEntity(
                    walletId = wallet.id,
                    userId = actor.id,
                    transactionType = TransactionType.CONTRIBUTION_CREDIT,
                    amountKobo = effectiveAmountKobo,
                    reference = cleanRef,
                    description = "Manual transfer to $cleanBank (Daily Contribution)",
                    status = PaymentStatus.PENDING,
                    createdAt = now,
                    approvedAt = null
                )
            )

            contributionDao.insert(
                ContributionEntity(
                    userId = actor.id,
                    programmeId = programme.id,
                    contributionDate = cleanDate,
                    amountKobo = effectiveAmountKobo,
                    paymentStatus = PaymentStatus.PENDING,
                    transactionId = txId,
                    createdAt = now,
                    approvedAt = null
                )
            )

            val submissionId = submissionDao.insert(
                PaymentSubmissionEntity(
                    userId = actor.id,
                    programmeId = programme.id,
                    amountKobo = effectiveAmountKobo,
                    transferReference = cleanRef,
                    transferDate = cleanDate,
                    transferBankName = cleanBank,
                    receiptPath = persistedPath,
                    verificationStatus = PaymentStatus.PENDING,
                    rejectionReason = null,
                    verifiedBy = null,
                    submittedAt = now,
                    verifiedAt = null
                )
            )

            notificationDao.insert(
                NotificationEntity(
                    userId = actor.id,
                    title = "Payment Submitted",
                    message = "Your ${Formatters.formatKobo(effectiveAmountKobo)} transfer (Ref: $cleanRef) is PENDING administrator verification.",
                    notificationType = "PAYMENT_SUBMITTED",
                    isRead = false,
                    createdAt = now
                )
            )

            submissionId
        }
    }

    /**
     * Submits a member's end-of-month withdrawal request.
     * Rules:
     * - Strictly permitted only within the end-of-month payout window (final 3 calendar days of the month).
     * - Amount must not exceed verified wallet balance minus any pending withdrawal requests.
     * - Deducts from wallet only after administrator approval (inserting WITHDRAWAL_DEBIT).
     */
    suspend fun submitWithdrawalRequest(
        amountKobo: Long,
        destinationBankName: String,
        destinationAccountName: String,
        destinationAccountNumber: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Long> = runCatching {
        val actor = requireAuthenticatedActiveUser()
        val window = Formatters.endOfMonthWithdrawalWindow(nowMillis)
        require(window.isEligible) {
            "Withdrawals are only available at the end of the month (${window.windowLabel}). Opens in ${window.daysUntilWindow} day(s)."
        }

        val cleanBank = destinationBankName.trim()
        val cleanAccName = destinationAccountName.trim()
        val cleanAccNum = destinationAccountNumber.trim()

        require(amountKobo > 0L) { "Enter a withdrawal amount greater than zero." }
        require(cleanBank.length >= 2) { "Enter your destination bank name." }
        require(cleanAccName.length >= 2) { "Enter the bank account holder name." }
        require(Formatters.isValidBankAccountNumber(cleanAccNum)) {
            "Enter a valid numeric bank account number (6–12 digits)."
        }

        val randomSuffix = (100_000 + SecureRandom().nextInt(900_000)).toString()
        val payoutRef = "WDL-${window.currentMonthKey.replace("-", "")}-$randomSuffix"

        database.withTransaction {
            val verifiedKobo = walletTxDao.getVerifiedBalanceKoboOnce(actor.id)
            val pendingWithdrawalsKobo = withdrawalDao.getPendingWithdrawalsKoboOnce(actor.id)
            val availableKobo = (verifiedKobo - pendingWithdrawalsKobo).coerceAtLeast(0L)

            require(availableKobo > 0L) {
                "You have no available verified savings to withdraw."
            }
            require(amountKobo <= availableKobo) {
                "Requested amount exceeds your available withdrawable balance (${Formatters.formatKobo(availableKobo)})."
            }

            val requestId = withdrawalDao.insert(
                WithdrawalRequestEntity(
                    userId = actor.id,
                    amountKobo = amountKobo,
                    destinationBankName = cleanBank,
                    destinationAccountName = cleanAccName,
                    destinationAccountNumber = cleanAccNum,
                    payoutReference = payoutRef,
                    payoutMonth = window.currentMonthKey,
                    status = PaymentStatus.PENDING,
                    requestedAt = nowMillis
                )
            )

            notificationDao.insert(
                NotificationEntity(
                    userId = actor.id,
                    title = "Withdrawal Requested",
                    message = "Your month-end withdrawal of ${Formatters.formatKobo(amountKobo)} to $cleanBank ($cleanAccNum) is PENDING administrator disbursement (Ref: $payoutRef).",
                    notificationType = "WITHDRAWAL_REQUESTED",
                    isRead = false,
                    createdAt = nowMillis
                )
            )

            requestId
        }
    }

    // Administrator Reactive Streams
    fun observeAllProgrammes(): Flow<List<ContributionProgrammeEntity>> = programmeDao.observeAll()
    fun observeAllBankAccounts(): Flow<List<BankAccountEntity>> = bankAccountDao.observeAll()
    fun observeAllSubmissionsForAdmin(): Flow<List<AdminPaymentDetail>> = submissionDao.observeAllSubmissionsForAdmin()
    fun observeAllWithdrawalsForAdmin(): Flow<List<AdminWithdrawalDetail>> = withdrawalDao.observeAllForAdmin()
    fun observeMembersOverview(): Flow<List<MemberOverviewRow>> = userDao.observeMembersOverview()
    fun observeAuditLogs(): Flow<List<AuditLogDetail>> = auditLogDao.observeAllWithAdmin()
    fun observeRecentTransactions(): Flow<List<FinancialReportRow>> = walletTxDao.observeRecentTransactions()
    fun observeTotalMembersCount(): Flow<Int> = userDao.observeTotalMembersCount()
    fun observeActiveMembersCount(): Flow<Int> = userDao.observeActiveMembersCount()
    fun observeSuspendedMembersCount(): Flow<Int> = userDao.observeSuspendedMembersCount()
    fun observeTotalApprovedContributionsCount(): Flow<Int> = contributionDao.observeTotalApprovedCount()
    fun observePendingPaymentsCount(): Flow<Int> = submissionDao.observePendingCount()
    fun observePendingWithdrawalsCount(): Flow<Int> = withdrawalDao.observePendingCount()
    fun observeRejectedPaymentsCount(): Flow<Int> = submissionDao.observeRejectedCount()
    fun observeTotalMoneyReceivedKobo(): Flow<Long> = walletTxDao.observeTotalMoneyReceivedKobo()
    fun observeTotalPendingKobo(): Flow<Long> = walletTxDao.observeTotalPendingKobo()

    /**
     * Administrator-only atomic payment verification.
     * Prevents duplicate approval & enforces rejection reason when rejecting.
     */
    suspend fun verifyPaymentSubmission(
        submissionId: Long,
        approve: Boolean,
        rejectionReason: String?
    ): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val cleanReason = rejectionReason?.trim()?.takeIf { it.isNotEmpty() }
        if (!approve) {
            require(!cleanReason.isNullOrBlank()) { "Please enter a rejection reason." }
        }

        val now = System.currentTimeMillis()
        val targetStatus = if (approve) PaymentStatus.APPROVED else PaymentStatus.REJECTED

        database.withTransaction {
            val submission = submissionDao.findById(submissionId)
                ?: throw IllegalArgumentException("Payment submission not found.")
            require(submission.verificationStatus == PaymentStatus.PENDING) {
                "Duplicate verification blocked: submission is already ${submission.verificationStatus}."
            }

            val updated = submissionDao.markVerifiedIfPending(
                id = submission.id,
                status = targetStatus,
                reason = if (approve) null else cleanReason,
                verifiedBy = admin.id,
                verifiedAt = now
            )
            require(updated == 1) { "Payment verification status changed concurrently." }

            val tx = walletTxDao.findByReference(submission.transferReference)
                ?: throw IllegalStateException("Linked wallet transaction record is missing.")
            val contribution = contributionDao.findByTransactionId(tx.id)
                ?: throw IllegalStateException("Linked contribution record is missing.")

            val approvedTimestamp = if (approve) now else null
            walletTxDao.updateStatus(tx.id, targetStatus, approvedTimestamp)
            contributionDao.updateStatus(contribution.id, targetStatus, approvedTimestamp)
            walletDao.touchUpdated(tx.walletId, now)

            if (approve) {
                // Recalculate and persist streak safely (capped at 31 days max streak)
                val approvedDates = contributionDao.getApprovedDatesForProgramme(submission.userId, submission.programmeId)
                val existingStreak = streakDao.find(submission.userId, submission.programmeId)
                val summary = StreakCalculator.calculate(
                    approvedDates = approvedDates
                )
                val bestLongest = maxOf(summary.longestStreak, existingStreak?.longestStreak ?: 0)
                    .coerceAtMost(StreakCalculator.MAX_STREAK_DAYS)
                streakDao.upsert(
                    ContributionStreakEntity(
                        id = existingStreak?.id ?: 0L,
                        userId = submission.userId,
                        programmeId = submission.programmeId,
                        currentStreak = summary.currentStreak,
                        longestStreak = bestLongest,
                        lastApprovedDate = summary.lastApprovedDate,
                        updatedAt = now
                    )
                )

                val amountStr = Formatters.formatKobo(submission.amountKobo)
                notificationDao.insert(
                    NotificationEntity(
                        userId = submission.userId,
                        title = "Payment Approved",
                        message = "Your $amountStr contribution (Ref: ${submission.transferReference}) was verified and credited to your vault.",
                        notificationType = "PAYMENT_APPROVED",
                        isRead = false,
                        createdAt = now
                    )
                )
                notificationDao.insert(
                    NotificationEntity(
                        userId = submission.userId,
                        title = "Contribution Streak Updated",
                        message = "Current streak: ${summary.currentStreak} day(s). Longest streak: $bestLongest / ${StreakCalculator.MAX_STREAK_DAYS} days.",
                        notificationType = "STREAK_UPDATE",
                        isRead = false,
                        createdAt = now + 1L
                    )
                )
            } else {
                val amountStr = Formatters.formatKobo(submission.amountKobo)
                notificationDao.insert(
                    NotificationEntity(
                        userId = submission.userId,
                        title = "Payment Rejected",
                        message = "Your $amountStr transfer (Ref: ${submission.transferReference}) was rejected. Reason: $cleanReason",
                        notificationType = "PAYMENT_REJECTED",
                        isRead = false,
                        createdAt = now
                    )
                )
            }

            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = if (approve) "APPROVE_PAYMENT" else "REJECT_PAYMENT",
                    entityType = "PAYMENT_SUBMISSION",
                    entityId = submission.id,
                    description = "${if (approve) "Approved" else "Rejected"} Ref ${submission.transferReference} (${Formatters.formatKobo(submission.amountKobo)}) for User #${submission.userId}.${cleanReason?.let { " Reason: $it" } ?: ""}",
                    createdAt = now
                )
            )
        }
    }

    /**
     * Administrator-only atomic month-end withdrawal approval / rejection.
     * Approval inserts a negative WITHDRAWAL_DEBIT wallet transaction so the member's ledger balance updates authoritatively.
     */
    suspend fun verifyWithdrawalRequest(
        withdrawalId: Long,
        approve: Boolean,
        rejectionReason: String?
    ): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val cleanReason = rejectionReason?.trim()?.takeIf { it.isNotEmpty() }
        if (!approve) {
            require(!cleanReason.isNullOrBlank()) { "Please enter a rejection reason." }
        }

        val now = System.currentTimeMillis()
        val targetStatus = if (approve) PaymentStatus.APPROVED else PaymentStatus.REJECTED

        database.withTransaction {
            val req = withdrawalDao.findById(withdrawalId)
                ?: throw IllegalArgumentException("Withdrawal request not found.")
            require(req.status == PaymentStatus.PENDING) {
                "Duplicate verification blocked: withdrawal is already ${req.status}."
            }

            if (approve) {
                val currentBalance = walletTxDao.getVerifiedBalanceKoboOnce(req.userId)
                require(currentBalance >= req.amountKobo) {
                    "Insufficient verified vault balance (${Formatters.formatKobo(currentBalance)}) for payout."
                }
            }

            val updated = withdrawalDao.markVerifiedIfPending(
                id = req.id,
                status = targetStatus,
                reason = if (approve) null else cleanReason,
                verifiedBy = admin.id,
                verifiedAt = now
            )
            require(updated == 1) { "Withdrawal verification status changed concurrently." }

            val amountStr = Formatters.formatKobo(req.amountKobo)
            if (approve) {
                val wallet = walletDao.findByUserId(req.userId)
                    ?: throw IllegalStateException("Member wallet missing.")
                walletTxDao.insert(
                    WalletTransactionEntity(
                        walletId = wallet.id,
                        userId = req.userId,
                        transactionType = TransactionType.WITHDRAWAL_DEBIT,
                        amountKobo = -req.amountKobo,
                        reference = req.payoutReference,
                        description = "Month-end payout to ${req.destinationBankName} • ${req.destinationAccountNumber}",
                        status = PaymentStatus.APPROVED,
                        createdAt = now,
                        approvedAt = now
                    )
                )
                walletDao.touchUpdated(wallet.id, now)

                notificationDao.insert(
                    NotificationEntity(
                        userId = req.userId,
                        title = "Withdrawal Approved",
                        message = "Your month-end withdrawal of $amountStr (Ref: ${req.payoutReference}) to ${req.destinationBankName} (${req.destinationAccountNumber}) has been disbursed.",
                        notificationType = "WITHDRAWAL_APPROVED",
                        isRead = false,
                        createdAt = now
                    )
                )
            } else {
                notificationDao.insert(
                    NotificationEntity(
                        userId = req.userId,
                        title = "Withdrawal Rejected",
                        message = "Your withdrawal request of $amountStr (Ref: ${req.payoutReference}) was rejected. Reason: $cleanReason",
                        notificationType = "WITHDRAWAL_REJECTED",
                        isRead = false,
                        createdAt = now
                    )
                )
            }

            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = if (approve) "APPROVE_WITHDRAWAL" else "REJECT_WITHDRAWAL",
                    entityType = "WITHDRAWAL_REQUEST",
                    entityId = req.id,
                    description = "${if (approve) "Approved" else "Rejected"} Withdrawal ${req.payoutReference} ($amountStr) to ${req.destinationBankName} (${req.destinationAccountNumber}) for User #${req.userId}.${cleanReason?.let { " Reason: $it" } ?: ""}",
                    createdAt = now
                )
            )
        }
    }

    // Admin Programme Management
    suspend fun createOrUpdateProgramme(
        programmeId: Long?,
        name: String,
        description: String,
        dailyAmountKobo: Long,
        startDate: String,
        closingDate: String
    ): Result<Long> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val cleanName = name.trim()
        require(cleanName.length >= 3) { "Programme name must be at least 3 characters." }
        require(dailyAmountKobo > 0L) { "Daily contribution amount must be greater than zero." }
        require(Formatters.parseIsoToEpochDay(startDate) != null) { "Start date must be a valid YYYY-MM-DD date." }
        require(Formatters.parseIsoToEpochDay(closingDate) != null) { "Closing date must be a valid YYYY-MM-DD date." }
        require(closingDate >= startDate) { "Closing date cannot precede start date." }

        val now = System.currentTimeMillis()
        database.withTransaction {
            if (programmeId == null) {
                val newId = programmeDao.insert(
                    ContributionProgrammeEntity(
                        programmeName = cleanName,
                        description = description.trim(),
                        dailyAmountKobo = dailyAmountKobo,
                        startDate = startDate,
                        closingDate = closingDate,
                        contributionFrequency = "DAILY",
                        status = ProgrammeStatus.ACTIVE,
                        createdAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        administratorId = admin.id,
                        action = "CREATE_PROGRAMME",
                        entityType = "CONTRIBUTION_PROGRAMME",
                        entityId = newId,
                        description = "Created '$cleanName' at ${Formatters.formatKobo(dailyAmountKobo)}/day ($startDate to $closingDate).",
                        createdAt = now
                    )
                )
                newId
            } else {
                val existing = programmeDao.findById(programmeId)
                    ?: throw IllegalArgumentException("Programme not found.")
                programmeDao.update(
                    existing.copy(
                        programmeName = cleanName,
                        description = description.trim(),
                        dailyAmountKobo = dailyAmountKobo,
                        startDate = startDate,
                        closingDate = closingDate
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        administratorId = admin.id,
                        action = "UPDATE_PROGRAMME",
                        entityType = "CONTRIBUTION_PROGRAMME",
                        entityId = programmeId,
                        description = "Updated '$cleanName' (${Formatters.formatKobo(dailyAmountKobo)}/day, $startDate to $closingDate).",
                        createdAt = now
                    )
                )
                programmeId
            }
        }
    }

    suspend fun updateProgrammeStatus(programmeId: Long, status: String): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val programme = programmeDao.findById(programmeId) ?: throw IllegalArgumentException("Programme not found.")
        val now = System.currentTimeMillis()
        database.withTransaction {
            programmeDao.updateStatus(programmeId, status)
            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "UPDATE_PROGRAMME_STATUS",
                    entityType = "CONTRIBUTION_PROGRAMME",
                    entityId = programmeId,
                    description = "Changed '${programme.programmeName}' status to $status.",
                    createdAt = now
                )
            )
        }
    }

    suspend fun assignMemberToProgramme(userId: Long, programmeId: Long): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val user = userDao.findById(userId) ?: throw IllegalArgumentException("Member not found.")
        val programme = programmeDao.findById(programmeId) ?: throw IllegalArgumentException("Programme not found.")
        val now = System.currentTimeMillis()
        database.withTransaction {
            if (memberProgrammeDao.findEnrollment(userId, programmeId) == null) {
                memberProgrammeDao.insert(
                    MemberProgrammeEntity(
                        userId = userId,
                        programmeId = programmeId,
                        enrollmentDate = Formatters.todayIsoDate(now),
                        status = AccountStatus.ACTIVE
                    )
                )
                streakDao.upsert(
                    ContributionStreakEntity(
                        userId = userId,
                        programmeId = programmeId,
                        currentStreak = 0,
                        longestStreak = 0,
                        updatedAt = now
                    )
                )
            }
            notificationDao.insert(
                NotificationEntity(
                    userId = userId,
                    title = "Programme Assigned",
                    message = "You have been assigned to '${programme.programmeName}' (${Formatters.formatKobo(programme.dailyAmountKobo)}/day).",
                    notificationType = "PROGRAMME_ASSIGNED",
                    isRead = false,
                    createdAt = now
                )
            )
            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "ASSIGN_PROGRAMME",
                    entityType = "MEMBER_PROGRAMME",
                    entityId = userId,
                    description = "Assigned ${user.memberId} (${user.fullName}) to '${programme.programmeName}'.",
                    createdAt = now
                )
            )
        }
    }

    // Admin Bank Account Management
    suspend fun createOrUpdateBankAccount(
        accountId: Long?,
        bankName: String,
        accountName: String,
        accountNumber: String
    ): Result<Long> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val cleanBank = bankName.trim()
        val cleanAccName = accountName.trim()
        val cleanAccNum = accountNumber.trim()
        require(cleanBank.length >= 2) { "Bank name is required." }
        require(cleanAccName.length >= 2) { "Account name is required." }
        require(cleanAccNum.length >= 6) { "Enter a valid account number." }

        val now = System.currentTimeMillis()
        database.withTransaction {
            if (accountId == null) {
                val id = bankAccountDao.insert(
                    BankAccountEntity(
                        bankName = cleanBank,
                        accountName = cleanAccName,
                        accountNumber = cleanAccNum,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        administratorId = admin.id,
                        action = "CREATE_BANK_ACCOUNT",
                        entityType = "BANK_ACCOUNT",
                        entityId = id,
                        description = "Added $cleanBank • $cleanAccNum ($cleanAccName).",
                        createdAt = now
                    )
                )
                id
            } else {
                val existing = bankAccountDao.findById(accountId)
                    ?: throw IllegalArgumentException("Bank account not found.")
                bankAccountDao.update(
                    existing.copy(
                        bankName = cleanBank,
                        accountName = cleanAccName,
                        accountNumber = cleanAccNum,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        administratorId = admin.id,
                        action = "UPDATE_BANK_ACCOUNT",
                        entityType = "BANK_ACCOUNT",
                        entityId = accountId,
                        description = "Updated $cleanBank • $cleanAccNum ($cleanAccName).",
                        createdAt = now
                    )
                )
                accountId
            }
        }
    }

    suspend fun toggleBankAccountActive(accountId: Long): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val existing = bankAccountDao.findById(accountId) ?: throw IllegalArgumentException("Bank account not found.")
        val next = !existing.isActive
        val now = System.currentTimeMillis()
        database.withTransaction {
            bankAccountDao.updateActiveState(accountId, next, now)
            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "TOGGLE_BANK_ACCOUNT",
                    entityType = "BANK_ACCOUNT",
                    entityId = accountId,
                    description = "${if (next) "Activated" else "Deactivated"} ${existing.bankName} (${existing.accountNumber}).",
                    createdAt = now
                )
            )
        }
    }

    // Admin Member Management
    suspend fun adminRegisterMember(
        fullName: String,
        phone: String,
        email: String,
        pinOrPassword: String,
        desiredDailyAmountKobo: Long = Formatters.MIN_DAILY_CONTRIBUTION_KOBO,
        payoutBankName: String = "",
        payoutAccountName: String = "",
        payoutAccountNumber: String = ""
    ): Result<Long> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val cleanName = fullName.trim()
        val cleanPhone = Formatters.normalizePhoneForStorage(phone)
        val cleanEmail = email.trim().lowercase()
        val cleanPayoutBank = payoutBankName.trim()
        val cleanPayoutAccName = payoutAccountName.trim()
        val cleanPayoutAccNum = payoutAccountNumber.trim()
        require(cleanName.length >= 2) { "Full name is required." }
        require(Formatters.isValidPhoneNumber(cleanPhone)) { "Valid phone number required (7–15 digits)." }
        require(Formatters.isValidDesiredAmountKobo(desiredDailyAmountKobo)) {
            "Minimum daily contribution amount is ₦1,000.00."
        }
        val anyBankField = cleanPayoutBank.isNotEmpty() || cleanPayoutAccName.isNotEmpty() || cleanPayoutAccNum.isNotEmpty()
        if (anyBankField) {
            require(cleanPayoutBank.length >= 2) { "Enter withdrawal bank name." }
            require(cleanPayoutAccName.length >= 2) { "Enter withdrawal account holder name." }
            require(Formatters.isValidBankAccountNumber(cleanPayoutAccNum)) {
                "Enter a valid numeric withdrawal account number (6–12 digits)."
            }
        }
        require(Formatters.isValidOptionalEmail(cleanEmail)) { "Valid email required or leave blank." }
        validatePinOrLegacyPassword(pinOrPassword)
        if (cleanEmail.isNotBlank()) {
            require(userDao.findByEmail(cleanEmail) == null) { "Email already registered." }
        }
        require(findUserByPhoneNormalized(cleanPhone) == null) { "Phone number already registered." }

        val now = System.currentTimeMillis()
        val today = Formatters.todayIsoDate(now)
        var storedEmail = cleanEmail.ifBlank { Formatters.buildUnprovidedEmailPlaceholder(cleanPhone) }
        if (cleanEmail.isBlank() && userDao.findByEmail(storedEmail) != null) {
            storedEmail = Formatters.buildUnprovidedEmailPlaceholder("${cleanPhone}_$now")
        }
        database.withTransaction {
            val code = String.format(Locale.US, "RM-2026-%04d", userDao.countAll() + 1001)
            val newId = userDao.insert(
                UserEntity(
                    memberId = code,
                    fullName = cleanName,
                    email = storedEmail,
                    phone = cleanPhone,
                    passwordHash = SecurityManager.hashPassword(pinOrPassword),
                    role = UserRole.MEMBER,
                    accountStatus = AccountStatus.ACTIVE,
                    emailVerified = cleanEmail.isNotBlank(),
                    desiredDailyAmountKobo = desiredDailyAmountKobo,
                    payoutBankName = cleanPayoutBank,
                    payoutAccountName = cleanPayoutAccName,
                    payoutAccountNumber = cleanPayoutAccNum,
                    createdAt = now,
                    updatedAt = now
                )
            )
            walletDao.insert(WalletEntity(userId = newId, currency = "NGN", createdAt = now, updatedAt = now))

            val defaultProg = programmeDao.findById(1L)?.takeIf { it.status == ProgrammeStatus.ACTIVE }
            defaultProg?.let { prog ->
                memberProgrammeDao.insert(
                    MemberProgrammeEntity(
                        userId = newId,
                        programmeId = prog.id,
                        enrollmentDate = today,
                        status = AccountStatus.ACTIVE
                    )
                )
                streakDao.upsert(
                    ContributionStreakEntity(
                        userId = newId,
                        programmeId = prog.id,
                        currentStreak = 0,
                        longestStreak = 0,
                        updatedAt = now
                    )
                )
            }

            notificationDao.insert(
                NotificationEntity(
                    userId = newId,
                    title = "Welcome to PRECIOUSMONEY",
                    message = "Save Daily, Grow Financially. Your daily goal is ${Formatters.formatKobo(desiredDailyAmountKobo)} (up to ${StreakCalculator.MAX_STREAK_DAYS}-day streak). Member ID: $code.",
                    notificationType = "WELCOME",
                    createdAt = now
                )
            )

            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "REGISTER_MEMBER",
                    entityType = "USER",
                    entityId = newId,
                    description = "Registered member $code ($cleanName • $cleanPhone • Goal: ${Formatters.formatKobo(desiredDailyAmountKobo)}/day).",
                    createdAt = now
                )
            )
            newId
        }
    }

    suspend fun updateMemberStatus(targetUserId: Long, newStatus: String): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        require(targetUserId != admin.id) { "Administrators cannot suspend or deactivate themselves." }
        val target = userDao.findById(targetUserId) ?: throw IllegalArgumentException("Member not found.")
        val now = System.currentTimeMillis()
        database.withTransaction {
            userDao.updateAccountStatus(targetUserId, newStatus, now)
            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "UPDATE_MEMBER_STATUS",
                    entityType = "USER",
                    entityId = targetUserId,
                    description = "Changed ${target.memberId} (${target.fullName}) status to $newStatus.",
                    createdAt = now
                )
            )
        }
    }

    // Reports, CSV, PDF & SQLite Backups
    suspend fun buildPeriodReportSummary(): Result<PeriodReportSummary> = runCatching {
        requireAuthenticatedAdmin()
        val rows = walletTxDao.getFinancialReportRows()
        val now = System.currentTimeMillis()
        val dayAgo = now - 86_400_000L
        val weekAgo = now - 7L * 86_400_000L
        val monthAgo = now - 30L * 86_400_000L

        val approvedInflows = rows.filter { it.status == PaymentStatus.APPROVED && it.amountKobo > 0L }
        PeriodReportSummary(
            dailyApprovedKobo = approvedInflows.filter { (it.approvedAt ?: it.createdAt) >= dayAgo }.sumOf { it.amountKobo },
            weeklyApprovedKobo = approvedInflows.filter { (it.approvedAt ?: it.createdAt) >= weekAgo }.sumOf { it.amountKobo },
            monthlyApprovedKobo = approvedInflows.filter { (it.approvedAt ?: it.createdAt) >= monthAgo }.sumOf { it.amountKobo },
            totalApprovedKobo = approvedInflows.sumOf { it.amountKobo },
            totalPendingKobo = rows.filter { it.status == PaymentStatus.PENDING && it.amountKobo > 0L }.sumOf { it.amountKobo },
            totalRejectedCount = rows.count { it.status == PaymentStatus.REJECTED }
        )
    }

    suspend fun exportFinancialCsv(uri: Uri): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val rows = walletTxDao.getFinancialReportRows()
        val sb = StringBuilder()
        sb.appendLine("TransactionID,MemberID,MemberName,MemberEmail,Programme,Reference,AmountNaira,AmountKobo,Type,Status,ContributionDate,Timestamp")
        for (row in rows) {
            sb.append(row.transactionId).append(',')
                .append(csvEscape(row.memberId)).append(',')
                .append(csvEscape(row.memberName)).append(',')
                .append(csvEscape(Formatters.displayEmail(row.memberEmail).orEmpty())).append(',')
                .append(csvEscape(row.programmeName)).append(',')
                .append(csvEscape(row.reference)).append(',')
                .append(String.format(Locale.US, "%.2f", row.amountKobo / 100.0)).append(',')
                .append(row.amountKobo).append(',')
                .append(csvEscape(row.transactionType)).append(',')
                .append(csvEscape(row.status)).append(',')
                .append(csvEscape(row.contributionDate)).append(',')
                .append(csvEscape(Formatters.formatTimestamp(row.createdAt)))
                .appendLine()
        }
        backupManager.exportCsvToUri(uri, sb.toString())
        auditLogDao.insert(
            AuditLogEntity(
                administratorId = admin.id,
                action = "EXPORT_CSV_REPORT",
                entityType = "REPORT",
                description = "Exported CSV financial report (${rows.size} rows).",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun exportFinancialPdf(uri: Uri): Result<Unit> = runCatching {
        val admin = requireAuthenticatedAdmin()
        val rows = walletTxDao.getFinancialReportRows()
        val received = rows.filter { it.status == PaymentStatus.APPROVED && it.amountKobo > 0L }.sumOf { it.amountKobo }
        val pending = rows.filter { it.status == PaymentStatus.PENDING && it.amountKobo > 0L }.sumOf { it.amountKobo }
        backupManager.exportPdfReportToUri(uri, rows, received, pending)
        auditLogDao.insert(
            AuditLogEntity(
                administratorId = admin.id,
                action = "EXPORT_PDF_REPORT",
                entityType = "REPORT",
                description = "Exported PDF financial report (${rows.size} rows).",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun createDatabaseBackup(recordAudit: Boolean = true): Result<BackupRecord> = runCatching {
        val admin = if (recordAudit) requireAuthenticatedAdmin() else null
        val backup = backupManager.createSnapshotBackup()
        if (admin != null) {
            auditLogDao.insert(
                AuditLogEntity(
                    administratorId = admin.id,
                    action = "DATABASE_BACKUP",
                    entityType = "DATABASE",
                    description = "WAL-checkpointed SQLite backup: ${backup.fileName} (${backup.sizeBytes} bytes).",
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        backup
    }

    suspend fun verifyBackupIntegrity(path: String): Boolean = backupManager.verifyBackupIntegrity(path)

    suspend fun restoreFromBackup(path: String): Result<Boolean> = runCatching {
        requireAuthenticatedAdmin()
        backupManager.restoreFromBackup(path)
    }

    suspend fun ensureAutomatedDailyBackup() {
        val latest = backupManager.listBackups().firstOrNull()
        val sixHours = 6L * 60L * 60L * 1000L
        if (latest == null || System.currentTimeMillis() - latest.createdAtMillis > sixHours) {
            runCatching { backupManager.createSnapshotBackup() }
        }
    }

    suspend fun listBackups(): List<BackupRecord> = backupManager.listBackups()

    suspend fun exportBackupToUri(uri: Uri, backupPath: String): Result<Unit> = runCatching {
        requireAuthenticatedAdmin()
        backupManager.exportBackupToUri(uri, backupPath)
    }

    // Advanced Rotating Master Security Password & Event Auditing (Admin-Only, Server-Validated)
    fun observeSecurityEvents(): Flow<List<SecurityEventEntity>> = securityEventDao.observeRecent()

    suspend fun recordSecurityEvent(
        eventType: String,
        severity: String,
        details: String
    ) {
        val current = resolveCurrentUser()
        runCatching {
            securityEventDao.insert(
                SecurityEventEntity(
                    eventType = eventType.take(80),
                    severity = severity.take(20),
                    actorUserId = current?.id,
                    actorRole = current?.role,
                    details = details.take(600),
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun isFirebaseSecurityEnabled(): Boolean = masterSecurityGateway.isFirebaseBacked()

    suspend fun restoreFirebaseAdminSession(): Result<String?> = runCatching {
        requireAdminForSecurityControl("RESTORE_FIREBASE_SECURITY")
        masterSecurityGateway.restoreExistingSession().getOrThrow()
    }

    suspend fun connectFirebaseAdminSession(context: Context): Result<String> = runCatching {
        val admin = requireAdminForSecurityControl("CONNECT_FIREBASE_SECURITY")
        val result = masterSecurityGateway.connectWithFirebase(context)
        result.onSuccess {
            recordSecurityEvent(
                eventType = "SECURITY_FIREBASE_CONNECTED",
                severity = "INFO",
                details = "Admin ${admin.memberId} connected Firebase Security Vault."
            )
        }.onFailure { err ->
            recordSecurityEvent(
                eventType = "SECURITY_FIREBASE_AUTH_FAILED",
                severity = "WARNING",
                details = "Firebase Admin authentication failed: ${err.message}"
            )
        }
        result.getOrThrow()
    }

    suspend fun connectBackendAdminSession(identifier: String, credential: String): Result<String> =
        runCatching {
            val admin = requireAdminForSecurityControl("CONNECT_SECURITY_BACKEND")
            val result = masterSecurityGateway.authenticateAdmin(identifier, credential)
            result.onSuccess {
                recordSecurityEvent(
                    eventType = "SECURITY_BACKEND_CONNECTED",
                    severity = "INFO",
                    details = "Admin ${admin.memberId} opened master security session."
                )
            }.onFailure { err ->
                recordSecurityEvent(
                    eventType = "SECURITY_BACKEND_AUTH_FAILED",
                    severity = "WARNING",
                    details = "Backend admin authentication failed: ${err.message}"
                )
            }
            result.getOrThrow()
        }

    suspend fun fetchLiveMasterPassword(bearerToken: String): Result<RotatingMasterPasswordState> =
        runCatching {
            requireAdminForSecurityControl("FETCH_MASTER_PASSWORD")
            masterSecurityGateway.fetchMasterPassword(bearerToken).getOrThrow()
        }

    suspend fun rotateMasterPasswordOnBackend(bearerToken: String): Result<RotatingMasterPasswordState> =
        runCatching {
            val admin = requireAdminForSecurityControl("ROTATE_MASTER_PASSWORD")
            val view = masterSecurityGateway.forceRotate(bearerToken).getOrThrow()
            recordSecurityEvent(
                eventType = "MASTER_PASSWORD_ROTATED",
                severity = "INFO",
                details = "Admin ${admin.memberId} manually rotated 100-char master password."
            )
            view
        }

    suspend fun verifyMasterPasswordOnBackend(
        bearerToken: String,
        candidatePassword: String
    ): SecurityVerificationOutcome {
        val admin = try {
            requireAdminForSecurityControl("VERIFY_MASTER_PASSWORD")
        } catch (se: SecurityException) {
            return SecurityVerificationOutcome.Failed(
                message = se.message ?: "Unauthorized administrator access.",
                code = "UNAUTHORIZED"
            )
        }
        val outcome = masterSecurityGateway.verifyMasterPassword(bearerToken, candidatePassword)
        when (outcome) {
            is SecurityVerificationOutcome.Verified -> {
                recordSecurityEvent(
                    eventType = "MASTER_SECURITY_VERIFIED",
                    severity = "INFO",
                    details = "Admin ${admin.memberId} verified rotating 100-char password (${outcome.clearance.expiresInSeconds}s clearance)."
                )
            }
            is SecurityVerificationOutcome.LockedOut -> {
                recordSecurityEvent(
                    eventType = "MASTER_SECURITY_LOCKOUT",
                    severity = "CRITICAL",
                    details = "Temporary lockout triggered (${outcome.retryAfterSeconds}s): ${outcome.message}"
                )
            }
            is SecurityVerificationOutcome.RateLimited -> {
                recordSecurityEvent(
                    eventType = "MASTER_SECURITY_RATE_LIMITED",
                    severity = "HIGH",
                    details = "Rate limit triggered (${outcome.retryAfterSeconds}s): ${outcome.message}"
                )
            }
            is SecurityVerificationOutcome.Failed -> {
                recordSecurityEvent(
                    eventType = "MASTER_SECURITY_VERIFY_FAILED",
                    severity = "WARNING",
                    details = "Master password verification rejected (${outcome.code}): ${outcome.message}"
                )
            }
        }
        return outcome
    }

    suspend fun revokeBackendClearanceSession(bearerToken: String?, clearanceToken: String?) {
        if (!bearerToken.isNullOrBlank()) {
            runCatching { masterSecurityGateway.revokeSession(bearerToken, clearanceToken) }
        }
        recordSecurityEvent(
            eventType = "ADMIN_CLEARANCE_LOCKED",
            severity = "INFO",
            details = "Elevated administrator security clearance session locked/revoked."
        )
    }

    suspend fun fetchRemoteSecurityEvents(
        bearerToken: String,
        clearanceToken: String
    ): Result<SecurityEventsSnapshot> = runCatching {
        requireAdminForSecurityControl("FETCH_SECURITY_EVENTS")
        masterSecurityGateway.fetchSecurityEvents(bearerToken, clearanceToken).getOrThrow()
    }

    private suspend fun requireAdminForSecurityControl(actionName: String): UserEntity {
        val user = requireAuthenticatedActiveUser()
        if (user.role != UserRole.ADMIN) {
            recordSecurityEvent(
                eventType = "UNAUTHORIZED_MEMBER_SECURITY_ACCESS",
                severity = "CRITICAL",
                details = "Non-admin user ${user.memberId} (${user.role}) blocked from $actionName."
            )
            throw SecurityException("Unauthorized: only authorized administrators can access the master security password.")
        }
        return user
    }

    private suspend fun requireAuthenticatedActiveUser(): UserEntity {
        return resolveCurrentUser()
            ?: throw SecurityException("Your session has expired. Please sign in again.")
    }

    private suspend fun requireAuthenticatedAdmin(): UserEntity {
        val user = requireAuthenticatedActiveUser()
        if (user.role != UserRole.ADMIN) {
            throw SecurityException("Unauthorized: Administrator role required.")
        }
        return user
    }

    private fun csvEscape(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
