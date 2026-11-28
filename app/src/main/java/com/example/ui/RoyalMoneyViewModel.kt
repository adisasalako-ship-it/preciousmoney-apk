package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AdminPaymentDetail
import com.example.data.local.AdminWithdrawalDetail
import com.example.data.local.AuditLogDetail
import com.example.data.local.BackupRecord
import com.example.data.local.BankAccountEntity
import com.example.data.local.ContributionHistoryRow
import com.example.data.local.ContributionProgrammeEntity
import com.example.data.local.ContributionStreakEntity
import com.example.data.local.FinancialReportRow
import com.example.data.local.MemberOverviewRow
import com.example.data.local.NotificationEntity
import com.example.data.local.SecurityEventEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.local.WalletTransactionEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.repository.PeriodReportSummary
import com.example.data.repository.RoyalMoneyRepository
import com.example.domain.EndOfMonthWindow
import com.example.domain.Formatters
import com.example.domain.StreakSummary
import com.example.security.GoogleCredentialAuthHelper
import com.example.security.RemoteSecurityEvent
import com.example.security.RotatingMasterPasswordState
import com.example.security.SecurityVerificationOutcome
import com.example.security.UserPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val user: UserEntity) : AuthState
}

data class MemberDashboardState(
    val user: UserEntity? = null,
    val verifiedBalanceKobo: Long = 0L,
    val pendingBalanceKobo: Long = 0L,
    val pendingWithdrawalsKobo: Long = 0L,
    val withdrawalWindow: EndOfMonthWindow = Formatters.endOfMonthWithdrawalWindow(),
    val withdrawals: List<WithdrawalRequestEntity> = emptyList(),
    val streak: StreakSummary = StreakSummary(0, 0, null, false),
    val programmeStreaks: List<ContributionStreakEntity> = emptyList(),
    val activeProgrammes: List<ContributionProgrammeEntity> = emptyList(),
    val assignedProgrammes: List<ContributionProgrammeEntity> = emptyList(),
    val activeBankAccounts: List<BankAccountEntity> = emptyList(),
    val contributionHistory: List<ContributionHistoryRow> = emptyList(),
    val walletTransactions: List<WalletTransactionEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val unreadNotificationCount: Int = 0
)

data class AdminDashboardState(
    val admin: UserEntity? = null,
    val totalMembersCount: Int = 0,
    val activeMembersCount: Int = 0,
    val suspendedMembersCount: Int = 0,
    val totalApprovedContributionsCount: Int = 0,
    val pendingPaymentsCount: Int = 0,
    val pendingWithdrawalsCount: Int = 0,
    val rejectedPaymentsCount: Int = 0,
    val totalMoneyReceivedKobo: Long = 0L,
    val totalPendingKobo: Long = 0L,
    val recentTransactions: List<FinancialReportRow> = emptyList(),
    val submissions: List<AdminPaymentDetail> = emptyList(),
    val withdrawalRequests: List<AdminWithdrawalDetail> = emptyList(),
    val programmes: List<ContributionProgrammeEntity> = emptyList(),
    val bankAccounts: List<BankAccountEntity> = emptyList(),
    val members: List<MemberOverviewRow> = emptyList(),
    val auditLogs: List<AuditLogDetail> = emptyList(),
    val backups: List<BackupRecord> = emptyList(),
    val periodSummary: PeriodReportSummary? = null
)

data class AdminSecurityState(
    val isCleared: Boolean = false,
    val isFirebaseSecurityBacked: Boolean = true,
    val backendConnected: Boolean = false,
    val backendBearerToken: String? = null,
    val clearanceToken: String? = null,
    val clearanceExpiresAtMs: Long = 0L,
    val clearanceRemainingSeconds: Int = 0,
    val liveMasterPassword: RotatingMasterPasswordState? = null,
    val passwordRemainingSeconds: Int = 0,
    val isLockedOut: Boolean = false,
    val lockoutUntilMs: Long = 0L,
    val lockoutRemainingSeconds: Int = 0,
    val lastError: String? = null,
    val remoteEvents: List<RemoteSecurityEvent> = emptyList(),
    val localEvents: List<SecurityEventEntity> = emptyList(),
    val activeLockoutsCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class RoyalMoneyViewModel(
    private val repository: RoyalMoneyRepository
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _resetCodeBanner = MutableStateFlow<String?>(null)
    val resetCodeBanner: StateFlow<String?> = _resetCodeBanner.asStateFlow()

    private val _pendingVerificationEmail = MutableStateFlow<String?>(null)
    val pendingVerificationEmail: StateFlow<String?> = _pendingVerificationEmail.asStateFlow()

    private val _backups = MutableStateFlow<List<BackupRecord>>(emptyList())
    private val _periodSummary = MutableStateFlow<PeriodReportSummary?>(null)

    private val _adminSecurityCore = MutableStateFlow(
        AdminSecurityState(isFirebaseSecurityBacked = repository.isFirebaseSecurityEnabled())
    )
    private var securityTickerJob: Job? = null

    val adminSecurityState: StateFlow<AdminSecurityState> = combine(
        _adminSecurityCore,
        repository.observeSecurityEvents()
    ) { core, localEvents ->
        core.copy(localEvents = localEvents)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminSecurityState())

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val authState: StateFlow<AuthState> = repository.authTokenFlow
        .flatMapLatest { token ->
            if (token.isNullOrBlank()) {
                flowOf(AuthState.SignedOut)
            } else {
                val user = repository.resolveCurrentUser()
                if (user == null) {
                    flowOf(AuthState.SignedOut)
                } else {
                    repository.observeUser(user.id).combine(flowOf(Unit)) { liveUser, _ ->
                        if (liveUser == null || liveUser.accountStatus != "ACTIVE") {
                            AuthState.SignedOut
                        } else {
                            AuthState.SignedIn(liveUser)
                        }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthState.Loading)

    val memberState: StateFlow<MemberDashboardState> = authState
        .map { (it as? AuthState.SignedIn)?.user?.id }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) {
                flowOf(MemberDashboardState())
            } else {
                val p1 = combine(
                    repository.observeUser(userId),
                    repository.observeVerifiedBalanceKobo(userId),
                    repository.observePendingBalanceKobo(userId),
                    repository.observeOverallStreak(userId),
                    repository.observeContributionStreaks(userId)
                ) { liveUser, bal, pend, streak, progStreaks ->
                    MemberPart1(liveUser, bal, pend, streak, progStreaks)
                }
                val p2 = combine(
                    repository.observeActiveProgrammes(),
                    repository.observeAssignedProgrammes(userId),
                    repository.observeActiveBankAccounts(),
                    repository.observeMemberHistory(userId),
                    repository.observeWalletTransactions(userId)
                ) { progs, assigned, banks, history, txs ->
                    MemberPart2(progs, assigned, banks, history, txs)
                }
                val p3 = combine(
                    repository.observeNotifications(userId),
                    repository.observeUnreadNotificationCount(userId),
                    repository.observePendingWithdrawalsKobo(userId),
                    repository.observeMemberWithdrawals(userId)
                ) { notifs, unread, pendWithdraw, withdrawals ->
                    MemberPart3(notifs, unread, pendWithdraw, withdrawals)
                }
                combine(p1, p2, p3) { part1, part2, part3 ->
                    MemberDashboardState(
                        user = part1.user,
                        verifiedBalanceKobo = part1.bal,
                        pendingBalanceKobo = part1.pend,
                        pendingWithdrawalsKobo = part3.pendWithdraw,
                        withdrawalWindow = Formatters.endOfMonthWithdrawalWindow(),
                        withdrawals = part3.withdrawals,
                        streak = part1.streak,
                        programmeStreaks = part1.progStreaks,
                        activeProgrammes = part2.progs,
                        assignedProgrammes = part2.assigned,
                        activeBankAccounts = part2.banks,
                        contributionHistory = part2.history,
                        walletTransactions = part2.txs,
                        notifications = part3.notifs,
                        unreadNotificationCount = part3.unread
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MemberDashboardState())

    val adminState: StateFlow<AdminDashboardState> = authState
        .map { state ->
            val user = (state as? AuthState.SignedIn)?.user
            if (user != null && user.role == UserRole.ADMIN) user.id else null
        }
        .distinctUntilChanged()
        .flatMapLatest { adminId ->
            if (adminId == null) {
                flowOf(AdminDashboardState())
            } else {
                refreshAdminSnapshots()
                val counts1 = combine(
                    repository.observeTotalMembersCount(),
                    repository.observeActiveMembersCount(),
                    repository.observeSuspendedMembersCount(),
                    repository.observeTotalApprovedContributionsCount(),
                    repository.observePendingPaymentsCount()
                ) { tot, act, susp, appCnt, pendCnt ->
                    AdminCounts1(tot, act, susp, appCnt, pendCnt)
                }
                val counts2 = combine(
                    repository.observeRejectedPaymentsCount(),
                    repository.observeTotalMoneyReceivedKobo(),
                    repository.observeTotalPendingKobo(),
                    repository.observeRecentTransactions(),
                    repository.observeUser(adminId)
                ) { rejCnt, recKobo, pendKobo, recent, liveAdmin ->
                    AdminCounts2(rejCnt, recKobo, pendKobo, recent, liveAdmin)
                }
                val lists = combine(
                    repository.observeAllSubmissionsForAdmin(),
                    repository.observeAllProgrammes(),
                    repository.observeAllBankAccounts(),
                    repository.observeMembersOverview(),
                    repository.observeAuditLogs()
                ) { subs, progs, banks, members, audits ->
                    AdminLists(subs, progs, banks, members, audits)
                }
                val adminWithdrawals = combine(
                    repository.observeAllWithdrawalsForAdmin(),
                    repository.observePendingWithdrawalsCount()
                ) { list, pendingCnt ->
                    list to pendingCnt
                }
                combine(counts1, counts2, lists, adminWithdrawals, _backups, _periodSummary) { values ->
                    val c1 = values[0] as AdminCounts1
                    val c2 = values[1] as AdminCounts2
                    val l = values[2] as AdminLists
                    @Suppress("UNCHECKED_CAST")
                    val wPair = values[3] as Pair<List<AdminWithdrawalDetail>, Int>
                    @Suppress("UNCHECKED_CAST")
                    val bks = values[4] as List<BackupRecord>
                    val period = values[5] as PeriodReportSummary?
                    AdminDashboardState(
                        admin = c2.liveAdmin,
                        totalMembersCount = c1.tot,
                        activeMembersCount = c1.act,
                        suspendedMembersCount = c1.susp,
                        totalApprovedContributionsCount = c1.appCnt,
                        pendingPaymentsCount = c1.pendCnt,
                        pendingWithdrawalsCount = wPair.second,
                        rejectedPaymentsCount = c2.rejCnt,
                        totalMoneyReceivedKobo = c2.recKobo,
                        totalPendingKobo = c2.pendKobo,
                        recentTransactions = c2.recent,
                        submissions = l.subs,
                        withdrawalRequests = wPair.first,
                        programmes = l.progs,
                        bankAccounts = l.banks,
                        members = l.members,
                        auditLogs = l.audits,
                        backups = bks,
                        periodSummary = period
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminDashboardState())

    fun clearSnackbar() { _snackbarMessage.value = null }
    fun showMessage(msg: String) { _snackbarMessage.value = msg }
    fun clearResetCodeBanner() { _resetCodeBanner.value = null }

    fun login(identifier: String, credential: String, rememberMe: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _resetCodeBanner.value = null
            repository.login(identifier, credential, rememberMe)
                .onSuccess {
                    _pendingVerificationEmail.value = null
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Sign in failed."
                }
            _isBusy.value = false
        }
    }

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            _isBusy.value = true
            _resetCodeBanner.value = null
            val googleRes = GoogleCredentialAuthHelper.signInWithGoogle(context)
            googleRes.fold(
                onSuccess = { identity ->
                    repository.completeGoogleSignIn(identity)
                        .onSuccess { signedUser ->
                            _pendingVerificationEmail.value = null
                            if (signedUser.role == UserRole.ADMIN) {
                                _adminSecurityCore.value = _adminSecurityCore.value.copy(
                                    backendConnected = true,
                                    backendBearerToken = identity.uid,
                                    lastError = null
                                )
                                repository.restoreFirebaseAdminSession()
                                fetchLiveMasterPasswordInternal(identity.uid)
                            }
                            _snackbarMessage.value = "Welcome to PRECIOUSMONEY, ${signedUser.fullName}!"
                        }
                        .onFailure { err ->
                            _snackbarMessage.value = err.message ?: "Google Sign-In failed."
                        }
                },
                onFailure = { err ->
                    if (err !is androidx.credentials.exceptions.GetCredentialCancellationException) {
                        _snackbarMessage.value = err.message ?: "Google Sign-In cancelled or failed."
                    }
                }
            )
            _isBusy.value = false
        }
    }

    fun registerMember(
        fullName: String,
        phone: String,
        desiredAmountNaira: String,
        payoutBankName: String,
        payoutAccountName: String,
        payoutAccountNumber: String,
        pin: String,
        optionalEmail: String
    ) {
        val amountKobo = Formatters.parseNairaToKobo(desiredAmountNaira)
        if (!Formatters.isValidDesiredAmountKobo(amountKobo)) {
            _snackbarMessage.value = "Minimum desired contribution amount is ₦1,000."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.registerMember(
                fullName = fullName,
                phone = phone,
                pin = pin,
                optionalEmail = optionalEmail,
                desiredDailyAmountKobo = amountKobo!!,
                payoutBankName = payoutBankName,
                payoutAccountName = payoutAccountName,
                payoutAccountNumber = payoutAccountNumber
            )
                .onSuccess { created ->
                    _pendingVerificationEmail.value = null
                    _snackbarMessage.value = "Welcome to PRECIOUSMONEY, ${created.fullName}!"
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Registration failed." }
            _isBusy.value = false
        }
    }

    fun checkEmailVerification() {
        val email = _pendingVerificationEmail.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.verifyEmailLinkStatus(email)
                .onSuccess { verified ->
                    _pendingVerificationEmail.value = null
                    _snackbarMessage.value = "Email verified! Welcome to PRECIOUSMONEY, ${verified.fullName}."
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Verification check failed." }
            _isBusy.value = false
        }
    }

    fun resendVerificationLink() {
        val email = _pendingVerificationEmail.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.resendVerificationLink(email)
                .onSuccess { _snackbarMessage.value = "A fresh verification link was sent to $email." }
                .onFailure { _snackbarMessage.value = it.message ?: "Unable to resend verification link." }
            _isBusy.value = false
        }
    }

    fun cancelPendingVerification() {
        _pendingVerificationEmail.value = null
    }

    fun requestPasswordReset(identifier: String, onCodeReady: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.requestPasswordReset(identifier)
                .onSuccess { code ->
                    _resetCodeBanner.value = code
                    _snackbarMessage.value = "PIN reset code generated (valid 15 mins)."
                    onCodeReady()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Unable to request PIN reset." }
            _isBusy.value = false
        }
    }

    fun resetPassword(identifier: String, code: String, newPin: String, confirmPin: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.resetPassword(identifier, code, newPin, confirmPin)
                .onSuccess {
                    _resetCodeBanner.value = null
                    _snackbarMessage.value = "PIN updated successfully. Sign in with your new PIN."
                    onSuccess()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "PIN reset failed." }
            _isBusy.value = false
        }
    }

    fun logout(context: Context? = null) {
        viewModelScope.launch {
            securityTickerJob?.cancel()
            securityTickerJob = null
            val currentSec = _adminSecurityCore.value
            if (currentSec.backendBearerToken != null || currentSec.clearanceToken != null) {
                repository.revokeBackendClearanceSession(
                    currentSec.backendBearerToken,
                    currentSec.clearanceToken
                )
            }
            _adminSecurityCore.value = AdminSecurityState()
            _resetCodeBanner.value = null
            _pendingVerificationEmail.value = null
            _backups.value = emptyList()
            _periodSummary.value = null
            if (context != null) {
                GoogleCredentialAuthHelper.clearCredentialState(context)
            }
            repository.logout()
            _snackbarMessage.value = "Signed out securely."
        }
    }

    fun connectFirebaseSecurity(context: Context) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.connectFirebaseAdminSession(context)
                .onSuccess { uidToken ->
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        isFirebaseSecurityBacked = true,
                        backendConnected = true,
                        backendBearerToken = uidToken,
                        lastError = null
                    )
                    fetchLiveMasterPasswordInternal(uidToken)
                }
                .onFailure { err ->
                    if (err !is androidx.credentials.exceptions.GetCredentialCancellationException) {
                        _adminSecurityCore.value = _adminSecurityCore.value.copy(
                            lastError = err.message ?: "Firebase administrator verification failed."
                        )
                    }
                }
            _isBusy.value = false
        }
    }

    fun restoreFirebaseAdminVaultIfReady() {
        val current = _adminSecurityCore.value
        if (current.backendConnected || !current.isFirebaseSecurityBacked) return
        viewModelScope.launch {
            repository.restoreFirebaseAdminSession()
                .onSuccess { uidToken ->
                    if (!uidToken.isNullOrBlank()) {
                        _adminSecurityCore.value = _adminSecurityCore.value.copy(
                            backendConnected = true,
                            backendBearerToken = uidToken,
                            lastError = null
                        )
                        fetchLiveMasterPasswordInternal(uidToken)
                    }
                }
        }
    }

    fun connectAdminSecurityBackend(identifier: String, backendCredential: String) {
        if (identifier.isBlank() || backendCredential.isBlank()) {
            _adminSecurityCore.value = _adminSecurityCore.value.copy(
                lastError = "Enter your administrator identifier and password."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.connectBackendAdminSession(identifier, backendCredential)
                .onSuccess { bearer ->
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        backendConnected = true,
                        backendBearerToken = bearer,
                        lastError = null
                    )
                    fetchLiveMasterPasswordInternal(bearer)
                }
                .onFailure { err ->
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        lastError = err.message ?: "Unable to connect to security vault."
                    )
                }
            _isBusy.value = false
        }
    }

    fun refreshLiveMasterPassword() {
        val bearer = _adminSecurityCore.value.backendBearerToken
        if (bearer.isNullOrBlank()) {
            _adminSecurityCore.value = _adminSecurityCore.value.copy(
                lastError = "Connect to the HTTPS security server first."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            fetchLiveMasterPasswordInternal(bearer)
            _isBusy.value = false
        }
    }

    private suspend fun fetchLiveMasterPasswordInternal(bearer: String) {
        repository.fetchLiveMasterPassword(bearer)
            .onSuccess { view ->
                val remainingSec = view.remainingSeconds.coerceAtLeast(1)
                val localExpiresAt = System.currentTimeMillis() + view.remainingMs.coerceAtLeast(1000L)
                _adminSecurityCore.value = _adminSecurityCore.value.copy(
                    liveMasterPassword = view.copy(expiresAtMs = localExpiresAt),
                    passwordRemainingSeconds = remainingSec,
                    lastError = null
                )
                ensureSecurityTickerRunning()
            }
            .onFailure { err ->
                _adminSecurityCore.value = _adminSecurityCore.value.copy(
                    liveMasterPassword = null,
                    passwordRemainingSeconds = 0,
                    lastError = err.message ?: "Failed to retrieve rotating master password."
                )
            }
    }

    fun rotateLiveMasterPassword() {
        val bearer = _adminSecurityCore.value.backendBearerToken
        if (bearer.isNullOrBlank()) {
            _snackbarMessage.value = "Connect to the HTTPS security server first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.rotateMasterPasswordOnBackend(bearer)
                .onSuccess { view ->
                    val localExpiresAt = System.currentTimeMillis() + view.remainingMs.coerceAtLeast(1000L)
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        liveMasterPassword = view.copy(expiresAtMs = localExpiresAt),
                        passwordRemainingSeconds = view.remainingSeconds.coerceAtLeast(1),
                        lastError = null
                    )
                    ensureSecurityTickerRunning()
                    _snackbarMessage.value = "Generated new 100-character master password (10s window)."
                }
                .onFailure { err ->
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        lastError = err.message ?: "Rotation failed."
                    )
                }
            _isBusy.value = false
        }
    }

    fun verifyMasterPassword(candidatePassword: String) {
        val bearer = _adminSecurityCore.value.backendBearerToken
        if (bearer.isNullOrBlank()) {
            _adminSecurityCore.value = _adminSecurityCore.value.copy(
                lastError = "Connect to the HTTPS security server first."
            )
            return
        }
        if (candidatePassword.length != 100) {
            _adminSecurityCore.value = _adminSecurityCore.value.copy(
                lastError = "Master password must be exactly 100 characters (${candidatePassword.length}/100)."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            when (val outcome = repository.verifyMasterPasswordOnBackend(bearer, candidatePassword)) {
                is SecurityVerificationOutcome.Verified -> {
                    val now = System.currentTimeMillis()
                    val clearanceExpires = now + outcome.clearance.expiresInSeconds * 1000L
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        isCleared = true,
                        clearanceToken = outcome.clearance.clearanceToken,
                        clearanceExpiresAtMs = clearanceExpires,
                        clearanceRemainingSeconds = outcome.clearance.expiresInSeconds,
                        liveMasterPassword = null, // Single-use: wipe consumed password from UI state
                        passwordRemainingSeconds = 0,
                        isLockedOut = false,
                        lockoutUntilMs = 0L,
                        lockoutRemainingSeconds = 0,
                        lastError = null
                    )
                    ensureSecurityTickerRunning()
                    refreshSecurityAuditEventsInternal(bearer, outcome.clearance.clearanceToken)
                    _snackbarMessage.value = "Admin Security Clearance verified."
                }
                is SecurityVerificationOutcome.LockedOut -> {
                    val until = System.currentTimeMillis() + outcome.retryAfterSeconds * 1000L
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        isCleared = false,
                        clearanceToken = null,
                        isLockedOut = true,
                        lockoutUntilMs = until,
                        lockoutRemainingSeconds = outcome.retryAfterSeconds,
                        lastError = outcome.message
                    )
                    ensureSecurityTickerRunning()
                }
                is SecurityVerificationOutcome.RateLimited -> {
                    val until = System.currentTimeMillis() + outcome.retryAfterSeconds * 1000L
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        isLockedOut = true,
                        lockoutUntilMs = until,
                        lockoutRemainingSeconds = outcome.retryAfterSeconds,
                        lastError = outcome.message
                    )
                    ensureSecurityTickerRunning()
                }
                is SecurityVerificationOutcome.Failed -> {
                    _adminSecurityCore.value = _adminSecurityCore.value.copy(
                        lastError = outcome.message
                    )
                }
            }
            _isBusy.value = false
        }
    }

    fun lockAdminSecurityClearance() {
        viewModelScope.launch {
            val sec = _adminSecurityCore.value
            repository.revokeBackendClearanceSession(sec.backendBearerToken, sec.clearanceToken)
            _adminSecurityCore.value = sec.copy(
                isCleared = false,
                clearanceToken = null,
                clearanceExpiresAtMs = 0L,
                clearanceRemainingSeconds = 0,
                liveMasterPassword = null,
                passwordRemainingSeconds = 0,
                lastError = null
            )
            _snackbarMessage.value = "Admin console locked. Re-verify master password to unlock."
        }
    }

    fun refreshSecurityAuditEvents() {
        val sec = _adminSecurityCore.value
        val bearer = sec.backendBearerToken ?: return
        val clearance = sec.clearanceToken ?: return
        viewModelScope.launch {
            refreshSecurityAuditEventsInternal(bearer, clearance)
        }
    }

    private suspend fun refreshSecurityAuditEventsInternal(bearer: String, clearance: String) {
        repository.fetchRemoteSecurityEvents(bearer, clearance)
            .onSuccess { snapshot ->
                _adminSecurityCore.value = _adminSecurityCore.value.copy(
                    remoteEvents = snapshot.events,
                    activeLockoutsCount = snapshot.activeLockoutsCount
                )
            }
    }

    fun tickSecurityTimers(nowMs: Long = System.currentTimeMillis()) {
        val cur = _adminSecurityCore.value
        val activePwd = cur.liveMasterPassword
        val pwdRemMs = if (activePwd != null) {
            (activePwd.expiresAtMs - nowMs).coerceAtLeast(0L)
        } else 0L
        val pwdRem = if (pwdRemMs > 0L) kotlin.math.ceil(pwdRemMs / 1000.0).toInt() else 0

        val clrRemMs = if (cur.isCleared && cur.clearanceExpiresAtMs > 0L) {
            (cur.clearanceExpiresAtMs - nowMs).coerceAtLeast(0L)
        } else 0L
        val clrRem = if (clrRemMs > 0L) kotlin.math.ceil(clrRemMs / 1000.0).toInt() else 0

        val lockRemMs = if (cur.isLockedOut && cur.lockoutUntilMs > 0L) {
            (cur.lockoutUntilMs - nowMs).coerceAtLeast(0L)
        } else 0L
        val lockRem = if (lockRemMs > 0L) kotlin.math.ceil(lockRemMs / 1000.0).toInt() else 0

        val expiredPwd = activePwd != null && pwdRemMs <= 0L
        val expiredClr = cur.isCleared && clrRemMs <= 0L
        val expiredLock = cur.isLockedOut && lockRemMs <= 0L

        if (expiredClr) {
            viewModelScope.launch {
                repository.recordSecurityEvent(
                    eventType = "ADMIN_CLEARANCE_EXPIRED",
                    severity = "INFO",
                    details = "Elevated Admin Security Clearance session expired automatically."
                )
            }
        }

        _adminSecurityCore.value = cur.copy(
            liveMasterPassword = if (expiredPwd) null else activePwd,
            passwordRemainingSeconds = pwdRem,
            isCleared = if (expiredClr) false else cur.isCleared,
            clearanceToken = if (expiredClr) null else cur.clearanceToken,
            clearanceExpiresAtMs = if (expiredClr) 0L else cur.clearanceExpiresAtMs,
            clearanceRemainingSeconds = clrRem,
            isLockedOut = if (expiredLock) false else cur.isLockedOut,
            lockoutUntilMs = if (expiredLock) 0L else cur.lockoutUntilMs,
            lockoutRemainingSeconds = lockRem
        )
    }

    private fun ensureSecurityTickerRunning() {
        if (securityTickerJob?.isActive == true) return
        securityTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                tickSecurityTimers()
                val st = _adminSecurityCore.value
                if (st.liveMasterPassword == null && !st.isCleared && !st.isLockedOut) {
                    break
                }
            }
        }
    }

    private fun requireClearedAdminAction(actionLabel: String): Boolean {
        val st = _adminSecurityCore.value
        val active = st.isCleared && System.currentTimeMillis() < st.clearanceExpiresAtMs
        if (!active) {
            viewModelScope.launch {
                repository.recordSecurityEvent(
                    eventType = "UNVERIFIED_ADMIN_ACTION_BLOCKED",
                    severity = "HIGH",
                    details = "Blocked '$actionLabel' without active 100-char master security clearance."
                )
            }
            _snackbarMessage.value = "Security clearance required to $actionLabel."
            return false
        }
        return true
    }

    fun toggleHideBalance(hidden: Boolean) {
        viewModelScope.launch { repository.setHideBalance(hidden) }
    }

    fun updateNotificationPrefs(daily: Boolean, alerts: Boolean) {
        viewModelScope.launch {
            repository.setNotificationPreferences(daily, alerts)
            _snackbarMessage.value = "Notification preferences saved."
        }
    }

    fun updateProfile(
        fullName: String,
        phone: String,
        payoutBankName: String,
        payoutAccountName: String,
        payoutAccountNumber: String,
        avatarUri: Uri?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(
                fullName = fullName,
                phone = phone,
                payoutBankName = payoutBankName,
                payoutAccountName = payoutAccountName,
                payoutAccountNumber = payoutAccountNumber,
                avatarUri = avatarUri
            )
                .onSuccess {
                    _snackbarMessage.value = "Profile updated."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Profile update failed." }
            _isBusy.value = false
        }
    }

    fun changePassword(current: String, next: String, confirm: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.changePassword(current, next, confirm)
                .onSuccess {
                    _snackbarMessage.value = "PIN / password updated securely."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Update failed." }
            _isBusy.value = false
        }
    }

    fun submitManualPayment(
        programmeId: Long,
        amountNaira: String,
        reference: String,
        transferDate: String,
        transferBankName: String,
        receiptUri: Uri?,
        onSuccess: () -> Unit
    ) {
        val amountKobo = Formatters.parseNairaToKobo(amountNaira)
        if (!Formatters.isValidDesiredAmountKobo(amountKobo)) {
            _snackbarMessage.value = "Minimum contribution amount is ₦1,000."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitManualPayment(
                programmeId = programmeId,
                transferReference = reference,
                transferDate = transferDate,
                transferBankName = transferBankName,
                receiptUri = receiptUri,
                contributionAmountKobo = amountKobo
            ).onSuccess {
                _snackbarMessage.value = "Payment submitted! Status: PENDING verification."
                onSuccess()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Submission failed."
            }
            _isBusy.value = false
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            _snackbarMessage.value = "All notifications marked as read."
        }
    }

    fun submitWithdrawalRequest(
        amountNaira: String,
        bankName: String,
        accountName: String,
        accountNumber: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val amountKobo = Formatters.parseNairaToKobo(amountNaira)
            if (amountKobo == null || amountKobo <= 0L) {
                _snackbarMessage.value = "Enter a valid withdrawal amount in Naira."
                return@launch
            }
            _isBusy.value = true
            repository.submitWithdrawalRequest(
                amountKobo = amountKobo,
                destinationBankName = bankName,
                destinationAccountName = accountName,
                destinationAccountNumber = accountNumber
            ).onSuccess {
                _snackbarMessage.value = "Withdrawal request submitted for end-of-month disbursement."
                onSuccess()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Withdrawal request failed."
            }
            _isBusy.value = false
        }
    }

    fun verifyPayment(submissionId: Long, approve: Boolean, rejectionReason: String?) {
        if (!requireClearedAdminAction("verify member payments")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.verifyPaymentSubmission(submissionId, approve, rejectionReason)
                .onSuccess {
                    refreshAdminSnapshots()
                    _snackbarMessage.value = if (approve) {
                        "Payment approved. Ledger, wallet & streak updated."
                    } else {
                        "Payment rejected. Member notified."
                    }
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Verification failed." }
            _isBusy.value = false
        }
    }

    fun verifyWithdrawal(withdrawalId: Long, approve: Boolean, rejectionReason: String?) {
        if (!requireClearedAdminAction("verify withdrawal requests")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.verifyWithdrawalRequest(withdrawalId, approve, rejectionReason)
                .onSuccess {
                    refreshAdminSnapshots()
                    _snackbarMessage.value = if (approve) {
                        "Withdrawal approved and deducted from member vault."
                    } else {
                        "Withdrawal rejected. Member notified."
                    }
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Withdrawal verification failed." }
            _isBusy.value = false
        }
    }

    fun saveProgramme(
        programmeId: Long?,
        name: String,
        description: String,
        dailyAmountKobo: Long,
        startDate: String,
        closingDate: String,
        onDone: () -> Unit
    ) {
        if (!requireClearedAdminAction("save programmes")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.createOrUpdateProgramme(programmeId, name, description, dailyAmountKobo, startDate, closingDate)
                .onSuccess {
                    _snackbarMessage.value = if (programmeId == null) "Programme created." else "Programme updated."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Failed to save programme." }
            _isBusy.value = false
        }
    }

    fun updateProgrammeStatus(programmeId: Long, status: String) {
        if (!requireClearedAdminAction("update programme status")) return
        viewModelScope.launch {
            repository.updateProgrammeStatus(programmeId, status)
                .onSuccess { _snackbarMessage.value = "Programme status set to $status." }
                .onFailure { _snackbarMessage.value = it.message ?: "Update failed." }
        }
    }

    fun assignMemberToProgramme(userId: Long, programmeId: Long) {
        if (!requireClearedAdminAction("assign members")) return
        viewModelScope.launch {
            repository.assignMemberToProgramme(userId, programmeId)
                .onSuccess { _snackbarMessage.value = "Member assigned to programme." }
                .onFailure { _snackbarMessage.value = it.message ?: "Assignment failed." }
        }
    }

    fun saveBankAccount(accountId: Long?, bankName: String, accountName: String, accountNumber: String, onDone: () -> Unit) {
        if (!requireClearedAdminAction("save treasury bank accounts")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.createOrUpdateBankAccount(accountId, bankName, accountName, accountNumber)
                .onSuccess {
                    _snackbarMessage.value = if (accountId == null) "Bank account added." else "Bank account updated."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Failed to save bank account." }
            _isBusy.value = false
        }
    }

    fun toggleBankAccountActive(accountId: Long) {
        if (!requireClearedAdminAction("toggle bank account status")) return
        viewModelScope.launch {
            repository.toggleBankAccountActive(accountId)
                .onSuccess { _snackbarMessage.value = "Bank account status updated." }
                .onFailure { _snackbarMessage.value = it.message ?: "Update failed." }
        }
    }

    fun adminRegisterMember(
        fullName: String,
        phone: String,
        email: String,
        password: String,
        desiredAmountNaira: String,
        onDone: () -> Unit
    ) {
        if (!requireClearedAdminAction("register members")) return
        val amountKobo = Formatters.parseNairaToKobo(desiredAmountNaira)
        if (!Formatters.isValidDesiredAmountKobo(amountKobo)) {
            _snackbarMessage.value = "Minimum daily contribution amount is ₦1,000."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.adminRegisterMember(fullName, phone, email, password, amountKobo!!)
                .onSuccess {
                    _snackbarMessage.value = "Member registered."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Failed to register member." }
            _isBusy.value = false
        }
    }

    fun updateMemberStatus(userId: Long, status: String) {
        if (!requireClearedAdminAction("update member status")) return
        viewModelScope.launch {
            repository.updateMemberStatus(userId, status)
                .onSuccess { _snackbarMessage.value = "Member status set to $status." }
                .onFailure { _snackbarMessage.value = it.message ?: "Update failed." }
        }
    }

    fun observeMemberHistoryForAdmin(userId: Long) = repository.observeMemberHistory(userId)

    fun exportCsv(uri: Uri) {
        if (!requireClearedAdminAction("export CSV reports")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.exportFinancialCsv(uri)
                .onSuccess { _snackbarMessage.value = "CSV financial report exported." }
                .onFailure { _snackbarMessage.value = it.message ?: "CSV export failed." }
            _isBusy.value = false
        }
    }

    fun exportPdf(uri: Uri) {
        if (!requireClearedAdminAction("export PDF reports")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.exportFinancialPdf(uri)
                .onSuccess { _snackbarMessage.value = "PDF financial report exported." }
                .onFailure { _snackbarMessage.value = it.message ?: "PDF export failed." }
            _isBusy.value = false
        }
    }

    fun triggerBackupNow() {
        if (!requireClearedAdminAction("create SQLite backups")) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.createDatabaseBackup(recordAudit = true)
                .onSuccess { bk ->
                    refreshAdminSnapshots()
                    _snackbarMessage.value = "SQLite backup saved: ${bk.fileName}"
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Backup failed." }
            _isBusy.value = false
        }
    }

    fun verifyLatestBackup() {
        if (!requireClearedAdminAction("verify database backups")) return
        viewModelScope.launch {
            _isBusy.value = true
            val latest = _backups.value.firstOrNull()
            if (latest == null) {
                _snackbarMessage.value = "No SQLite backup found yet. Create a backup first."
            } else {
                val ok = repository.verifyBackupIntegrity(latest.filePath)
                _snackbarMessage.value = if (ok) {
                    "Integrity check PASSED (PRAGMA integrity_check = ok) for ${latest.fileName}"
                } else {
                    "Integrity check FAILED for ${latest.fileName}"
                }
            }
            _isBusy.value = false
        }
    }

    fun exportLatestBackup(uri: Uri) {
        if (!requireClearedAdminAction("export database backups")) return
        viewModelScope.launch {
            _isBusy.value = true
            val latest = _backups.value.firstOrNull() ?: repository.createDatabaseBackup(recordAudit = true).getOrNull()
            if (latest == null) {
                _snackbarMessage.value = "No backup available."
            } else {
                repository.exportBackupToUri(uri, latest.filePath)
                    .onSuccess {
                        refreshAdminSnapshots()
                        _snackbarMessage.value = "SQLite .db snapshot exported."
                    }
                    .onFailure { _snackbarMessage.value = it.message ?: "Export failed." }
            }
            _isBusy.value = false
        }
    }

    private fun refreshAdminSnapshots() {
        viewModelScope.launch {
            _backups.value = repository.listBackups()
            repository.buildPeriodReportSummary().onSuccess { _periodSummary.value = it }
        }
    }

    private data class MemberPart1(
        val user: UserEntity?,
        val bal: Long,
        val pend: Long,
        val streak: StreakSummary,
        val progStreaks: List<ContributionStreakEntity>
    )

    private data class MemberPart2(
        val progs: List<ContributionProgrammeEntity>,
        val assigned: List<ContributionProgrammeEntity>,
        val banks: List<BankAccountEntity>,
        val history: List<ContributionHistoryRow>,
        val txs: List<WalletTransactionEntity>
    )

    private data class MemberPart3(
        val notifs: List<NotificationEntity>,
        val unread: Int,
        val pendWithdraw: Long,
        val withdrawals: List<WithdrawalRequestEntity>
    )

    private data class AdminCounts1(val tot: Int, val act: Int, val susp: Int, val appCnt: Int, val pendCnt: Int)
    private data class AdminCounts2(
        val rejCnt: Int,
        val recKobo: Long,
        val pendKobo: Long,
        val recent: List<FinancialReportRow>,
        val liveAdmin: UserEntity?
    )
    private data class AdminLists(
        val subs: List<AdminPaymentDetail>,
        val progs: List<ContributionProgrammeEntity>,
        val banks: List<BankAccountEntity>,
        val members: List<MemberOverviewRow>,
        val audits: List<AuditLogDetail>
    )

    class Factory(private val repository: RoyalMoneyRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoyalMoneyViewModel(repository) as T
        }
    }
}
