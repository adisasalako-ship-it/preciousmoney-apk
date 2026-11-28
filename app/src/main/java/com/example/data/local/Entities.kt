package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object UserRole {
    const val MEMBER = "MEMBER"
    const val ADMIN = "ADMIN"
}

object AccountStatus {
    const val PENDING_VERIFICATION = "PENDING_VERIFICATION"
    const val ACTIVE = "ACTIVE"
    const val SUSPENDED = "SUSPENDED"
    const val DEACTIVATED = "DEACTIVATED"
}

object PaymentStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

object ProgrammeStatus {
    const val ACTIVE = "ACTIVE"
    const val PENDING = "PENDING"
    const val COMPLETED = "COMPLETED"
    const val CLOSED = "CLOSED"
}

object TransactionType {
    const val CONTRIBUTION_CREDIT = "CONTRIBUTION_CREDIT"
    const val WITHDRAWAL_DEBIT = "WITHDRAWAL_DEBIT"
    const val AUDIT_ADJUSTMENT = "AUDIT_ADJUSTMENT"
}

// TABLE 1: USERS
@Entity(
    tableName = "users",
    indices = [
        Index(value = ["member_id"], unique = true),
        Index(value = ["email"], unique = true),
        Index(value = ["phone"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "member_id") val memberId: String,
    @ColumnInfo(name = "full_name") val fullName: String,
    @ColumnInfo(name = "email") val email: String,
    @ColumnInfo(name = "phone") val phone: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "role") val role: String = UserRole.MEMBER,
    @ColumnInfo(name = "account_status") val accountStatus: String = AccountStatus.ACTIVE,
    @ColumnInfo(name = "email_verified") val emailVerified: Boolean = false,
    @ColumnInfo(name = "profile_image") val profileImage: String? = null,
    @ColumnInfo(name = "desired_daily_amount_kobo", defaultValue = "100000") val desiredDailyAmountKobo: Long = 100_000L,
    @ColumnInfo(name = "payout_bank_name", defaultValue = "") val payoutBankName: String = "",
    @ColumnInfo(name = "payout_account_name", defaultValue = "") val payoutAccountName: String = "",
    @ColumnInfo(name = "payout_account_number", defaultValue = "") val payoutAccountNumber: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

// TABLE 2: WALLETS
@Entity(
    tableName = "wallets",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["user_id"], unique = true)]
)
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "currency") val currency: String = "NGN",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

// TABLE 3: WALLET_TRANSACTIONS (Financial Ledger Source of Truth - INTEGER KOBO)
@Entity(
    tableName = "wallet_transactions",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["wallet_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["wallet_id"]),
        Index(value = ["user_id"]),
        Index(value = ["reference"], unique = true)
    ]
)
data class WalletTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "wallet_id") val walletId: Long,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "transaction_type") val transactionType: String = TransactionType.CONTRIBUTION_CREDIT,
    @ColumnInfo(name = "amount_kobo") val amountKobo: Long,
    @ColumnInfo(name = "reference") val reference: String,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "status") val status: String = PaymentStatus.PENDING,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "approved_at") val approvedAt: Long? = null
)

// TABLE 4: CONTRIBUTION_PROGRAMMES
@Entity(tableName = "contribution_programmes")
data class ContributionProgrammeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "programme_name") val programmeName: String,
    @ColumnInfo(name = "description") val description: String = "",
    @ColumnInfo(name = "daily_amount_kobo") val dailyAmountKobo: Long,
    @ColumnInfo(name = "start_date") val startDate: String,
    @ColumnInfo(name = "closing_date") val closingDate: String,
    @ColumnInfo(name = "contribution_frequency") val contributionFrequency: String = "DAILY",
    @ColumnInfo(name = "status") val status: String = ProgrammeStatus.ACTIVE,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

// TABLE 5: MEMBER_PROGRAMMES
@Entity(
    tableName = "member_programmes",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ContributionProgrammeEntity::class,
            parentColumns = ["id"],
            childColumns = ["programme_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["programme_id"]),
        Index(value = ["user_id", "programme_id"], unique = true)
    ]
)
data class MemberProgrammeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "programme_id") val programmeId: Long,
    @ColumnInfo(name = "enrollment_date") val enrollmentDate: String,
    @ColumnInfo(name = "status") val status: String = AccountStatus.ACTIVE
)

// TABLE 6: CONTRIBUTIONS
@Entity(
    tableName = "contributions",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ContributionProgrammeEntity::class,
            parentColumns = ["id"],
            childColumns = ["programme_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WalletTransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transaction_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["programme_id"]),
        Index(value = ["transaction_id"]),
        Index(value = ["user_id", "programme_id", "contribution_date"])
    ]
)
data class ContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "programme_id") val programmeId: Long,
    @ColumnInfo(name = "contribution_date") val contributionDate: String,
    @ColumnInfo(name = "amount_kobo") val amountKobo: Long,
    @ColumnInfo(name = "payment_status") val paymentStatus: String = PaymentStatus.PENDING,
    @ColumnInfo(name = "transaction_id") val transactionId: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "approved_at") val approvedAt: Long? = null
)

// TABLE 7: PAYMENT_SUBMISSIONS
@Entity(
    tableName = "payment_submissions",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ContributionProgrammeEntity::class,
            parentColumns = ["id"],
            childColumns = ["programme_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["verified_by"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["programme_id"]),
        Index(value = ["verified_by"]),
        Index(value = ["transfer_reference"], unique = true)
    ]
)
data class PaymentSubmissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "programme_id") val programmeId: Long,
    @ColumnInfo(name = "amount_kobo") val amountKobo: Long,
    @ColumnInfo(name = "transfer_reference") val transferReference: String,
    @ColumnInfo(name = "transfer_date") val transferDate: String,
    @ColumnInfo(name = "transfer_bank_name") val transferBankName: String,
    @ColumnInfo(name = "receipt_path") val receiptPath: String,
    @ColumnInfo(name = "verification_status") val verificationStatus: String = PaymentStatus.PENDING,
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null,
    @ColumnInfo(name = "verified_by") val verifiedBy: Long? = null,
    @ColumnInfo(name = "submitted_at") val submittedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "verified_at") val verifiedAt: Long? = null
)

// TABLE 8: BANK_ACCOUNTS
@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "bank_name") val bankName: String,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "account_number") val accountNumber: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

// TABLE 9: NOTIFICATIONS
@Entity(
    tableName = "notifications",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["user_id"])]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "message") val message: String,
    @ColumnInfo(name = "notification_type") val notificationType: String = "SYSTEM",
    @ColumnInfo(name = "is_read") val isRead: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

// TABLE 10: AUDIT_LOGS (Immutable financial & governance audit trail)
@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["administrator_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["administrator_id"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "administrator_id") val administratorId: Long,
    @ColumnInfo(name = "action") val action: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: Long? = null,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

// TABLE 11: CONTRIBUTION_STREAKS
@Entity(
    tableName = "contribution_streaks",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ContributionProgrammeEntity::class,
            parentColumns = ["id"],
            childColumns = ["programme_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["programme_id"]),
        Index(value = ["user_id", "programme_id"], unique = true)
    ]
)
data class ContributionStreakEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "programme_id") val programmeId: Long,
    @ColumnInfo(name = "current_streak") val currentStreak: Int = 0,
    @ColumnInfo(name = "longest_streak") val longestStreak: Int = 0,
    @ColumnInfo(name = "last_approved_date") val lastApprovedDate: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

// TABLE 12: PASSWORD_RESET_TOKENS
@Entity(
    tableName = "password_reset_tokens",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["user_id"])]
)
data class PasswordResetTokenEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "token_hash") val tokenHash: String,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "used_at") val usedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

// TABLE 13: EMAIL_VERIFICATION_CODES (7-digit Gmail OTP verification)
@Entity(
    tableName = "email_verification_codes",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["email"])
    ]
)
data class EmailVerificationCodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "email") val email: String,
    @ColumnInfo(name = "code_hash") val codeHash: String,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "attempts") val attempts: Int = 0,
    @ColumnInfo(name = "used_at") val usedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

// Joined Query Projections
data class ContributionHistoryRow(
    val contributionId: Long,
    val programmeId: Long,
    val programmeName: String,
    val contributionDate: String,
    val amountKobo: Long,
    val paymentStatus: String,
    val transferReference: String,
    val transferBankName: String,
    val receiptPath: String,
    val rejectionReason: String?,
    val createdAt: Long,
    val approvedAt: Long?
)

data class AdminPaymentDetail(
    val submissionId: Long,
    val userId: Long,
    val memberId: String,
    val memberName: String,
    val memberEmail: String,
    val programmeId: Long,
    val programmeName: String,
    val amountKobo: Long,
    val transferReference: String,
    val transferDate: String,
    val transferBankName: String,
    val receiptPath: String,
    val verificationStatus: String,
    val rejectionReason: String?,
    val submittedAt: Long,
    val verifiedAt: Long?
)

data class MemberOverviewRow(
    val userId: Long,
    val memberId: String,
    val fullName: String,
    val email: String,
    val phone: String,
    val role: String,
    val accountStatus: String,
    val walletBalanceKobo: Long,
    val approvedContributionsCount: Int,
    val desiredDailyAmountKobo: Long,
    val payoutBankName: String = "",
    val payoutAccountName: String = "",
    val payoutAccountNumber: String = "",
    val createdAt: Long
)

data class AuditLogDetail(
    val id: Long,
    val adminName: String,
    val action: String,
    val entityType: String,
    val entityId: Long?,
    val description: String,
    val createdAt: Long
)

// TABLE 14: WITHDRAWAL_REQUESTS (End-of-Month Member Payout Requests)
@Entity(
    tableName = "withdrawal_requests",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["verified_by"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["verified_by"]),
        Index(value = ["payout_reference"], unique = true)
    ]
)
data class WithdrawalRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "amount_kobo") val amountKobo: Long,
    @ColumnInfo(name = "destination_bank_name") val destinationBankName: String,
    @ColumnInfo(name = "destination_account_name") val destinationAccountName: String,
    @ColumnInfo(name = "destination_account_number") val destinationAccountNumber: String,
    @ColumnInfo(name = "payout_reference") val payoutReference: String,
    @ColumnInfo(name = "payout_month") val payoutMonth: String,
    @ColumnInfo(name = "status") val status: String = PaymentStatus.PENDING,
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null,
    @ColumnInfo(name = "verified_by") val verifiedBy: Long? = null,
    @ColumnInfo(name = "requested_at") val requestedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "verified_at") val verifiedAt: Long? = null
)

data class AdminWithdrawalDetail(
    val withdrawalId: Long,
    val userId: Long,
    val memberId: String,
    val memberName: String,
    val memberEmail: String,
    val amountKobo: Long,
    val destinationBankName: String,
    val destinationAccountName: String,
    val destinationAccountNumber: String,
    val payoutReference: String,
    val payoutMonth: String,
    val status: String,
    val rejectionReason: String?,
    val requestedAt: Long,
    val verifiedAt: Long?
)

data class FinancialReportRow(
    val transactionId: Long,
    val memberId: String,
    val memberName: String,
    val memberEmail: String,
    val programmeName: String,
    val reference: String,
    val amountKobo: Long,
    val transactionType: String,
    val status: String,
    val contributionDate: String,
    val createdAt: Long,
    val approvedAt: Long?
)

// TABLE 15: SECURITY_EVENTS (Local Security & Suspicious Activity Telemetry Log)
@Entity(
    tableName = "security_events",
    indices = [
        Index(value = ["created_at"]),
        Index(value = ["event_type"])
    ]
)
data class SecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "event_type") val eventType: String,
    @ColumnInfo(name = "severity") val severity: String = "INFO",
    @ColumnInfo(name = "actor_user_id") val actorUserId: Long? = null,
    @ColumnInfo(name = "actor_role") val actorRole: String? = null,
    @ColumnInfo(name = "details") val details: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

