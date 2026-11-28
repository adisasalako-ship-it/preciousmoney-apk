package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:identifier) OR phone = :identifier LIMIT 1")
    suspend fun findByEmailOrPhone(identifier: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun findByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): UserEntity?

    @Query("SELECT * FROM users WHERE phone IN (:candidates) LIMIT 1")
    suspend fun findByPhoneCandidates(candidates: List<String>): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun findById(userId: Long): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeById(userId: Long): Flow<UserEntity?>

    @Query("SELECT COUNT(*) FROM users")
    suspend fun countAll(): Int

    @Query(
        """
        UPDATE users
        SET full_name = :fullName,
            phone = :phone,
            payout_bank_name = :payoutBankName,
            payout_account_name = :payoutAccountName,
            payout_account_number = :payoutAccountNumber,
            profile_image = :profileImage,
            updated_at = :updatedAt
        WHERE id = :userId
        """
    )
    suspend fun updateProfile(
        userId: Long,
        fullName: String,
        phone: String,
        payoutBankName: String,
        payoutAccountName: String,
        payoutAccountNumber: String,
        profileImage: String?,
        updatedAt: Long
    )

    @Query("UPDATE users SET password_hash = :passwordHash, updated_at = :updatedAt WHERE id = :userId")
    suspend fun updatePasswordHash(userId: Long, passwordHash: String, updatedAt: Long)

    @Query("UPDATE users SET account_status = :status, updated_at = :updatedAt WHERE id = :userId")
    suspend fun updateAccountStatus(userId: Long, status: String, updatedAt: Long)

    @Query("UPDATE users SET email_verified = 1, account_status = 'ACTIVE', updated_at = :updatedAt WHERE id = :userId")
    suspend fun activateVerifiedUser(userId: Long, updatedAt: Long)

    @Query(
        """
        SELECT u.id AS userId, u.member_id AS memberId, u.full_name AS fullName, u.email AS email,
               u.phone AS phone, u.role AS role, u.account_status AS accountStatus,
               COALESCE((SELECT SUM(wt.amount_kobo) FROM wallet_transactions wt WHERE wt.user_id = u.id AND wt.status = 'APPROVED'), 0) AS walletBalanceKobo,
               (SELECT COUNT(*) FROM contributions c WHERE c.user_id = u.id AND c.payment_status = 'APPROVED') AS approvedContributionsCount,
               u.desired_daily_amount_kobo AS desiredDailyAmountKobo,
               u.payout_bank_name AS payoutBankName,
               u.payout_account_name AS payoutAccountName,
               u.payout_account_number AS payoutAccountNumber,
               u.created_at AS createdAt
        FROM users u
        ORDER BY u.created_at DESC
        """
    )
    fun observeMembersOverview(): Flow<List<MemberOverviewRow>>

    @Query("SELECT COUNT(*) FROM users WHERE role = 'MEMBER'")
    fun observeTotalMembersCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM users WHERE role = 'MEMBER' AND account_status = 'ACTIVE'")
    fun observeActiveMembersCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM users WHERE role = 'MEMBER' AND account_status = 'SUSPENDED'")
    fun observeSuspendedMembersCount(): Flow<Int>
}

@Dao
interface WalletDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(wallet: WalletEntity): Long

    @Query("SELECT * FROM wallets WHERE user_id = :userId LIMIT 1")
    suspend fun findByUserId(userId: Long): WalletEntity?

    @Query("SELECT * FROM wallets WHERE user_id = :userId LIMIT 1")
    fun observeByUserId(userId: Long): Flow<WalletEntity?>

    @Query("UPDATE wallets SET updated_at = :updatedAt WHERE id = :walletId")
    suspend fun touchUpdated(walletId: Long, updatedAt: Long)
}

@Dao
interface WalletTransactionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tx: WalletTransactionEntity): Long

    @Query("SELECT * FROM wallet_transactions WHERE reference = :reference LIMIT 1")
    suspend fun findByReference(reference: String): WalletTransactionEntity?

    @Query("SELECT * FROM wallet_transactions WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeForUser(userId: Long): Flow<List<WalletTransactionEntity>>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM wallet_transactions WHERE user_id = :userId AND status = 'APPROVED'")
    fun observeVerifiedBalanceKobo(userId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM wallet_transactions WHERE user_id = :userId AND status = 'APPROVED'")
    suspend fun getVerifiedBalanceKoboOnce(userId: Long): Long

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM wallet_transactions WHERE user_id = :userId AND status = 'PENDING'")
    fun observePendingBalanceKobo(userId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM wallet_transactions WHERE status = 'APPROVED' AND amount_kobo > 0")
    fun observeTotalMoneyReceivedKobo(): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM wallet_transactions WHERE status = 'PENDING' AND amount_kobo > 0")
    fun observeTotalPendingKobo(): Flow<Long>

    @Query("UPDATE wallet_transactions SET status = :status, approved_at = :approvedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, approvedAt: Long?)

    @Query(
        """
        SELECT wt.id AS transactionId, u.member_id AS memberId, u.full_name AS memberName,
               u.email AS memberEmail, COALESCE(p.programme_name, 'Ledger Entry') AS programmeName,
               wt.reference AS reference, wt.amount_kobo AS amountKobo,
               wt.transaction_type AS transactionType, wt.status AS status,
               COALESCE(c.contribution_date, '') AS contributionDate,
               wt.created_at AS createdAt, wt.approved_at AS approvedAt
        FROM wallet_transactions wt
        INNER JOIN users u ON u.id = wt.user_id
        LEFT JOIN contributions c ON c.transaction_id = wt.id
        LEFT JOIN contribution_programmes p ON p.id = c.programme_id
        ORDER BY wt.created_at DESC
        """
    )
    suspend fun getFinancialReportRows(): List<FinancialReportRow>

    @Query(
        """
        SELECT wt.id AS transactionId, u.member_id AS memberId, u.full_name AS memberName,
               u.email AS memberEmail, COALESCE(p.programme_name, 'Ledger Entry') AS programmeName,
               wt.reference AS reference, wt.amount_kobo AS amountKobo,
               wt.transaction_type AS transactionType, wt.status AS status,
               COALESCE(c.contribution_date, '') AS contributionDate,
               wt.created_at AS createdAt, wt.approved_at AS approvedAt
        FROM wallet_transactions wt
        INNER JOIN users u ON u.id = wt.user_id
        LEFT JOIN contributions c ON c.transaction_id = wt.id
        LEFT JOIN contribution_programmes p ON p.id = c.programme_id
        ORDER BY wt.created_at DESC
        LIMIT 10
        """
    )
    fun observeRecentTransactions(): Flow<List<FinancialReportRow>>
}

@Dao
interface ContributionProgrammeDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(programme: ContributionProgrammeEntity): Long

    @Update
    suspend fun update(programme: ContributionProgrammeEntity)

    @Query("SELECT * FROM contribution_programmes ORDER BY id DESC")
    fun observeAll(): Flow<List<ContributionProgrammeEntity>>

    @Query("SELECT * FROM contribution_programmes WHERE status IN ('ACTIVE', 'PENDING') ORDER BY id ASC")
    fun observeActive(): Flow<List<ContributionProgrammeEntity>>

    @Query("SELECT * FROM contribution_programmes WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ContributionProgrammeEntity?

    @Query("UPDATE contribution_programmes SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)
}

@Dao
interface MemberProgrammeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(enrollment: MemberProgrammeEntity): Long

    @Query(
        """
        SELECT p.* FROM contribution_programmes p
        INNER JOIN member_programmes mp ON mp.programme_id = p.id
        WHERE mp.user_id = :userId AND mp.status = 'ACTIVE'
        ORDER BY p.id ASC
        """
    )
    fun observeAssignedForUser(userId: Long): Flow<List<ContributionProgrammeEntity>>

    @Query("SELECT * FROM member_programmes WHERE user_id = :userId AND programme_id = :programmeId LIMIT 1")
    suspend fun findEnrollment(userId: Long, programmeId: Long): MemberProgrammeEntity?
}

@Dao
interface ContributionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(contribution: ContributionEntity): Long

    @Query(
        """
        SELECT COUNT(*) FROM contributions
        WHERE user_id = :userId
          AND programme_id = :programmeId
          AND contribution_date = :date
          AND payment_status IN ('PENDING', 'APPROVED')
        """
    )
    suspend fun countActiveForDate(userId: Long, programmeId: Long, date: String): Int

    @Query("SELECT * FROM contributions WHERE transaction_id = :transactionId LIMIT 1")
    suspend fun findByTransactionId(transactionId: Long): ContributionEntity?

    @Query("UPDATE contributions SET payment_status = :status, approved_at = :approvedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, approvedAt: Long?)

    @Query(
        """
        SELECT contribution_date FROM contributions
        WHERE user_id = :userId AND programme_id = :programmeId AND payment_status = 'APPROVED'
        ORDER BY contribution_date ASC
        """
    )
    suspend fun getApprovedDatesForProgramme(userId: Long, programmeId: Long): List<String>

    @Query(
        """
        SELECT contribution_date FROM contributions
        WHERE user_id = :userId AND payment_status = 'APPROVED'
        ORDER BY contribution_date ASC
        """
    )
    fun observeAllApprovedDates(userId: Long): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM contributions WHERE payment_status = 'APPROVED'")
    fun observeTotalApprovedCount(): Flow<Int>

    @Query(
        """
        SELECT c.id AS contributionId, c.programme_id AS programmeId, p.programme_name AS programmeName,
               c.contribution_date AS contributionDate, c.amount_kobo AS amountKobo,
               c.payment_status AS paymentStatus,
               COALESCE(wt.reference, '') AS transferReference,
               COALESCE(ps.transfer_bank_name, '') AS transferBankName,
               COALESCE(ps.receipt_path, '') AS receiptPath,
               ps.rejection_reason AS rejectionReason,
               c.created_at AS createdAt, c.approved_at AS approvedAt
        FROM contributions c
        INNER JOIN contribution_programmes p ON p.id = c.programme_id
        LEFT JOIN wallet_transactions wt ON wt.id = c.transaction_id
        LEFT JOIN payment_submissions ps ON ps.transfer_reference = wt.reference
        WHERE c.user_id = :userId
        ORDER BY c.created_at DESC
        """
    )
    fun observeMemberHistory(userId: Long): Flow<List<ContributionHistoryRow>>
}

@Dao
interface PaymentSubmissionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(submission: PaymentSubmissionEntity): Long

    @Query("SELECT COUNT(*) FROM payment_submissions WHERE LOWER(transfer_reference) = LOWER(:reference)")
    suspend fun countByReference(reference: String): Int

    @Query("SELECT * FROM payment_submissions WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PaymentSubmissionEntity?

    @Query(
        """
        UPDATE payment_submissions
        SET verification_status = :status,
            rejection_reason = :reason,
            verified_by = :verifiedBy,
            verified_at = :verifiedAt
        WHERE id = :id AND verification_status = 'PENDING'
        """
    )
    suspend fun markVerifiedIfPending(
        id: Long,
        status: String,
        reason: String?,
        verifiedBy: Long,
        verifiedAt: Long
    ): Int

    @Query(
        """
        SELECT ps.id AS submissionId, u.id AS userId, u.member_id AS memberId,
               u.full_name AS memberName, u.email AS memberEmail,
               p.id AS programmeId, p.programme_name AS programmeName,
               ps.amount_kobo AS amountKobo, ps.transfer_reference AS transferReference,
               ps.transfer_date AS transferDate, ps.transfer_bank_name AS transferBankName,
               ps.receipt_path AS receiptPath, ps.verification_status AS verificationStatus,
               ps.rejection_reason AS rejectionReason, ps.submitted_at AS submittedAt,
               ps.verified_at AS verifiedAt
        FROM payment_submissions ps
        INNER JOIN users u ON u.id = ps.user_id
        INNER JOIN contribution_programmes p ON p.id = ps.programme_id
        ORDER BY CASE WHEN ps.verification_status = 'PENDING' THEN 0 ELSE 1 END, ps.submitted_at DESC
        """
    )
    fun observeAllSubmissionsForAdmin(): Flow<List<AdminPaymentDetail>>

    @Query("SELECT COUNT(*) FROM payment_submissions WHERE verification_status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM payment_submissions WHERE verification_status = 'REJECTED'")
    fun observeRejectedCount(): Flow<Int>
}

@Dao
interface BankAccountDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: BankAccountEntity): Long

    @Update
    suspend fun update(account: BankAccountEntity)

    @Query("SELECT * FROM bank_accounts ORDER BY id DESC")
    fun observeAll(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts WHERE is_active = 1 ORDER BY id ASC")
    fun observeActive(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): BankAccountEntity?

    @Query("UPDATE bank_accounts SET is_active = :isActive, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateActiveState(id: Long, isActive: Boolean, updatedAt: Long)
}

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(notification: NotificationEntity): Long

    @Query("SELECT * FROM notifications WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeForUser(userId: Long): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE user_id = :userId AND is_read = 0")
    fun observeUnreadCount(userId: Long): Flow<Int>

    @Query("UPDATE notifications SET is_read = 1 WHERE id = :id AND user_id = :userId")
    suspend fun markRead(id: Long, userId: Long)

    @Query("UPDATE notifications SET is_read = 1 WHERE user_id = :userId")
    suspend fun markAllRead(userId: Long)
}

@Dao
interface AuditLogDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(log: AuditLogEntity): Long

    @Query(
        """
        SELECT a.id AS id, u.full_name AS adminName, a.`action` AS `action`,
               a.entity_type AS entityType, a.entity_id AS entityId,
               a.description AS description, a.created_at AS createdAt
        FROM audit_logs a
        INNER JOIN users u ON u.id = a.administrator_id
        ORDER BY a.created_at DESC
        """
    )
    fun observeAllWithAdmin(): Flow<List<AuditLogDetail>>
}

@Dao
interface ContributionStreakDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(streak: ContributionStreakEntity): Long

    @Query("SELECT * FROM contribution_streaks WHERE user_id = :userId AND programme_id = :programmeId LIMIT 1")
    suspend fun find(userId: Long, programmeId: Long): ContributionStreakEntity?

    @Query("SELECT * FROM contribution_streaks WHERE user_id = :userId ORDER BY updated_at DESC")
    fun observeForUser(userId: Long): Flow<List<ContributionStreakEntity>>
}

@Dao
interface PasswordResetTokenDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(token: PasswordResetTokenEntity): Long

    @Query("SELECT * FROM password_reset_tokens WHERE user_id = :userId AND used_at IS NULL ORDER BY created_at DESC LIMIT 1")
    suspend fun findLatestUnusedForUser(userId: Long): PasswordResetTokenEntity?

    @Query("UPDATE password_reset_tokens SET used_at = :usedAt WHERE id = :id")
    suspend fun markUsed(id: Long, usedAt: Long)
}

@Dao
interface EmailVerificationCodeDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: EmailVerificationCodeEntity): Long

    @Query(
        """
        SELECT * FROM email_verification_codes
        WHERE LOWER(email) = LOWER(:email) AND used_at IS NULL
        ORDER BY created_at DESC LIMIT 1
        """
    )
    suspend fun findLatestUnusedForEmail(email: String): EmailVerificationCodeEntity?

    @Query("UPDATE email_verification_codes SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementAttempts(id: Long)

    @Query("UPDATE email_verification_codes SET used_at = :usedAt WHERE id = :id")
    suspend fun markUsed(id: Long, usedAt: Long)

    @Query("UPDATE email_verification_codes SET used_at = :usedAt WHERE user_id = :userId AND used_at IS NULL")
    suspend fun invalidateAllForUser(userId: Long, usedAt: Long)
}

@Dao
interface WithdrawalRequestDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(request: WithdrawalRequestEntity): Long

    @Query("SELECT * FROM withdrawal_requests WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): WithdrawalRequestEntity?

    @Query("SELECT * FROM withdrawal_requests WHERE user_id = :userId ORDER BY requested_at DESC")
    fun observeForUser(userId: Long): Flow<List<WithdrawalRequestEntity>>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM withdrawal_requests WHERE user_id = :userId AND status = 'PENDING'")
    fun observePendingWithdrawalsKobo(userId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount_kobo), 0) FROM withdrawal_requests WHERE user_id = :userId AND status = 'PENDING'")
    suspend fun getPendingWithdrawalsKoboOnce(userId: Long): Long

    @Query(
        """
        UPDATE withdrawal_requests
        SET status = :status,
            rejection_reason = :reason,
            verified_by = :verifiedBy,
            verified_at = :verifiedAt
        WHERE id = :id AND status = 'PENDING'
        """
    )
    suspend fun markVerifiedIfPending(
        id: Long,
        status: String,
        reason: String?,
        verifiedBy: Long,
        verifiedAt: Long
    ): Int

    @Query(
        """
        SELECT wr.id AS withdrawalId, u.id AS userId, u.member_id AS memberId,
               u.full_name AS memberName, u.email AS memberEmail,
               wr.amount_kobo AS amountKobo,
               wr.destination_bank_name AS destinationBankName,
               wr.destination_account_name AS destinationAccountName,
               wr.destination_account_number AS destinationAccountNumber,
               wr.payout_reference AS payoutReference,
               wr.payout_month AS payoutMonth,
               wr.status AS status,
               wr.rejection_reason AS rejectionReason,
               wr.requested_at AS requestedAt,
               wr.verified_at AS verifiedAt
        FROM withdrawal_requests wr
        INNER JOIN users u ON u.id = wr.user_id
        ORDER BY CASE WHEN wr.status = 'PENDING' THEN 0 ELSE 1 END, wr.requested_at DESC
        """
    )
    fun observeAllForAdmin(): Flow<List<AdminWithdrawalDetail>>

    @Query("SELECT COUNT(*) FROM withdrawal_requests WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface SecurityEventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: SecurityEventEntity): Long

    @Query("SELECT * FROM security_events ORDER BY created_at DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<SecurityEventEntity>>
}

