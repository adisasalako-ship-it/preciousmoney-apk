package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ContributionHistoryRow
import com.example.data.local.PaymentStatus
import com.example.data.local.TransactionType
import com.example.data.local.WalletTransactionEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import com.example.security.UserPreferences
import com.example.ui.MemberDashboardState
import com.example.ui.components.BankAccountTransferCard
import com.example.ui.components.ContributionPeriodCard
import com.example.ui.components.DailyInflowBar
import com.example.ui.components.DashedUploadDropZone
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.RoyalBlueButton
import com.example.ui.components.RoyalFadeSlideIn
import com.example.ui.components.RoyalIsoDatePickerDialog
import com.example.ui.components.RoyalSegmentedControl
import com.example.ui.components.SavingsInflowChartCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.StepSectionHeader
import com.example.ui.components.StreakStatCards
import com.example.ui.components.WalletBalanceCard
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedSoftBg
import com.example.ui.theme.IceBlueHighlight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBlueDeepAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalNavyDeep
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoftBg
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoftBg
import com.example.ui.theme.WarningAmberText
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * TAB 1: HOME (4 Major Dashboard Cards + 7-Day Cadence Strip + RoyalBlue CTA + Recent History)
 */
@Composable
fun MemberHomeTab(
    state: MemberDashboardState,
    preferences: UserPreferences,
    isBusy: Boolean,
    onToggleHideBalance: () -> Unit,
    onContinueToContribute: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onSubmitWithdrawal: (amountNaira: String, bankName: String, accountName: String, accountNumber: String, onDone: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val user = state.user ?: return
    val dailyGoalKobo = user.desiredDailyAmountKobo.coerceAtLeast(Formatters.MIN_DAILY_CONTRIBUTION_KOBO)
    val todayIso = Formatters.todayIsoDate()
    val todayEntry = state.contributionHistory.firstOrNull { it.contributionDate == todayIso }
    val todayStatus = todayEntry?.paymentStatus ?: "NOT PAID"
    val approvedDaysCount = state.contributionHistory
        .filter { it.paymentStatus == PaymentStatus.APPROVED }
        .map { it.contributionDate }
        .distinct()
        .count()
    var inspectedReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showWithdrawDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // CARD 1: WALLET BALANCE VAULT
        item {
            RoyalFadeSlideIn(delayMillis = 0) {
                WalletBalanceCard(
                    memberName = user.fullName,
                    memberId = user.memberId,
                    walletBalanceKobo = state.verifiedBalanceKobo,
                    pendingKobo = state.pendingBalanceKobo,
                    hideBalance = preferences.hideBalance,
                    onToggleHideBalance = onToggleHideBalance,
                    pendingWithdrawalsKobo = state.pendingWithdrawalsKobo,
                    withdrawalWindow = state.withdrawalWindow,
                    onWithdrawClick = { showWithdrawDialog = true }
                )
            }
        }

        // CARD 2: 31-DAY SAVINGS CYCLE + RING GAUGE
        item {
            RoyalFadeSlideIn(delayMillis = 45) {
                ContributionPeriodCard(
                    dailyAmountKobo = dailyGoalKobo,
                    currentStreak = state.streak.currentStreak,
                    approvedDaysCount = approvedDaysCount,
                    todayStatus = todayStatus,
                    lastPaymentDate = state.streak.lastApprovedDate
                )
            }
        }

        // CARDS 3 & 4: CURRENT STREAK & LONGEST STREAK
        item {
            RoyalFadeSlideIn(delayMillis = 90) {
                StreakStatCards(
                    currentStreak = state.streak.currentStreak,
                    longestStreak = state.streak.longestStreak,
                    contributedToday = state.streak.contributedToday
                )
            }
        }

        // 7-DAY CADENCE STRIP
        item {
            RoyalFadeSlideIn(delayMillis = 135) {
                WeeklyCadenceStrip(
                    todayIso = todayIso,
                    history = state.contributionHistory
                )
            }
        }

        // 31-DAY CYCLE TARGET PROJECTION
        item {
            val targetKobo = StreakCalculator.MAX_STREAK_DAYS.toLong() * dailyGoalKobo
            val remainingKobo = (targetKobo - state.verifiedBalanceKobo).coerceAtLeast(0L)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("31-DAY CYCLE TARGET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.formatKobo(targetKobo, hidden = preferences.hideBalance),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("REMAINING GOAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.formatKobo(remainingKobo, hidden = preferences.hideBalance),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = RoyalBlueDeepAccent
                        )
                    }
                }
            }
        }

        item {
            val chartBars = remember(state.contributionHistory, todayIso) {
                (-6..0).map { offset ->
                    val iso = Formatters.addDaysIso(todayIso, offset)
                    val dayRows = state.contributionHistory.filter { it.contributionDate == iso }
                    DailyInflowBar(
                        isoDate = iso,
                        shortLabel = if (offset == 0) "Today" else shortDayLabel(iso),
                        approvedKobo = dayRows.filter { it.paymentStatus == PaymentStatus.APPROVED }.sumOf { it.amountKobo },
                        pendingKobo = dayRows.filter { it.paymentStatus == PaymentStatus.PENDING }.sumOf { it.amountKobo }
                    )
                }
            }
            SavingsInflowChartCard(
                title = "7-Day Contribution Momentum",
                subtitle = "Verified & pending daily savings inflows",
                bars = chartBars,
                hideAmounts = preferences.hideBalance
            )
        }

        // Prominent Royal Blue CONTINUE / NEXT Button
        item {
            RoyalBlueButton(
                text = "CONTINUE / NEXT — MAKE CONTRIBUTION",
                onClick = onContinueToContribute,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = PureWhite
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cta_continue_next")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Recent Contributions", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
                    Text("Latest manual transfer submissions", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onNavigateToHistory) {
                    Text("View History", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.contributionHistory.isEmpty()) {
            item {
                EmptyLedgerState(
                    title = "Start Your Royal Savings Streak",
                    subtitle = "Tap Continue above to view the treasury bank account and submit your first receipt."
                )
            }
        } else {
            items(state.contributionHistory.take(3), key = { it.contributionId }) { row ->
                ContributionHistoryCard(
                    row = row,
                    onInspectReceipt = {
                        if (row.receiptPath.isNotBlank()) {
                            inspectedReceipt = row.receiptPath to row.transferReference
                        }
                    }
                )
            }
        }
    }

    inspectedReceipt?.let { (path, ref) ->
        ReceiptPreviewDialog(filePath = path, reference = ref, onDismiss = { inspectedReceipt = null })
    }

    if (showWithdrawDialog) {
        WithdrawRequestDialog(
            state = state,
            isBusy = isBusy,
            onDismiss = { showWithdrawDialog = false },
            onSubmit = { amountNaira, bankName, accountName, accountNumber ->
                onSubmitWithdrawal(amountNaira, bankName, accountName, accountNumber) {
                    showWithdrawDialog = false
                }
            }
        )
    }
}

@Composable
private fun WithdrawRequestDialog(
    state: MemberDashboardState,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amountNaira: String, bankName: String, accountName: String, accountNumber: String) -> Unit
) {
    val window = state.withdrawalWindow
    val availableKobo = (state.verifiedBalanceKobo - state.pendingWithdrawalsKobo).coerceAtLeast(0L)
    val savedBank = state.user?.payoutBankName.orEmpty()
    val savedAccountName = state.user?.payoutAccountName?.ifBlank { state.user.fullName } ?: ""
    val savedAccountNumber = state.user?.payoutAccountNumber.orEmpty()
    val hasSavedPayoutAccount = savedBank.isNotBlank() && savedAccountNumber.isNotBlank()

    var amountNaira by rememberSaveable { mutableStateOf("") }
    var bankName by rememberSaveable(state.user?.id, savedBank) { mutableStateOf(savedBank) }
    var accountName by rememberSaveable(state.user?.id, savedAccountName) { mutableStateOf(savedAccountName) }
    var accountNumber by rememberSaveable(state.user?.id, savedAccountNumber) { mutableStateOf(savedAccountNumber) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = RoyalBluePrimary)
                Text("End-of-Month Withdrawal", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasSavedPayoutAccount) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = null,
                                tint = RoyalBluePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Pre-filled from your saved payout account ($savedBank • $savedAccountNumber)",
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalBluePrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (window.isEligible) SuccessGreenSoftBg else WarningAmberSoftBg,
                    border = BorderStroke(1.dp, if (window.isEligible) SuccessGreen.copy(alpha = 0.4f) else WarningAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (window.isEligible) "PAYOUT WINDOW OPEN NOW" else "MONTH-END PAYOUT ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (window.isEligible) SuccessGreen else WarningAmberText,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (window.isEligible) {
                                "Withdrawals are open for ${window.windowLabel}. Submit your bank details for admin disbursement."
                            } else {
                                "You can withdraw your verified savings at the end of the month (${window.windowLabel}). Opens in ${window.daysUntilWindow} day(s)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AVAILABLE TO WITHDRAW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = Formatters.formatKobo(availableKobo),
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = RoyalBluePrimary,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.pendingWithdrawalsKobo > 0L) {
                            Text(
                                text = "Held in pending withdrawals: ${Formatters.formatKobo(state.pendingWithdrawalsKobo)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmberText
                            )
                        }
                    }
                }

                if (availableKobo > 0L) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val wholeNaira = availableKobo / 100.0
                            amountNaira = String.format(Locale.US, "%.2f", wholeNaira)
                        },
                        label = { Text("Withdraw Full Balance (${Formatters.formatKobo(availableKobo)})") },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("withdraw_full_balance_chip")
                    )
                }

                OutlinedTextField(
                    value = amountNaira,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            amountNaira = filtered
                        }
                    },
                    label = { Text("Amount (₦)") },
                    placeholder = { Text("e.g. 5000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdraw_amount_input")
                )
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Destination Bank Name") },
                    placeholder = { Text("e.g. GTBank / Access Bank") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdraw_bank_input")
                )
                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text("Account Holder Name") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdraw_account_name_input")
                )
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { input -> accountNumber = input.filter { it.isDigit() }.take(12) },
                    label = { Text("Account Number") },
                    placeholder = { Text("10-digit NUBAN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdraw_account_number_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(amountNaira, bankName, accountName, accountNumber) },
                enabled = !isBusy && window.isEligible && availableKobo > 0L,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite),
                modifier = Modifier.height(48.dp).testTag("submit_withdrawal_button")
            ) {
                Text(
                    text = when {
                        isBusy -> "Submitting..."
                        !window.isEligible -> "Opens End of Month"
                        else -> "Request Withdrawal"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun WeeklyCadenceStrip(
    todayIso: String,
    history: List<ContributionHistoryRow>
) {
    val statusByDate = remember(history) {
        history.groupBy { it.contributionDate }.mapValues { (_, rows) ->
            when {
                rows.any { it.paymentStatus == PaymentStatus.APPROVED } -> PaymentStatus.APPROVED
                rows.any { it.paymentStatus == PaymentStatus.PENDING } -> PaymentStatus.PENDING
                rows.any { it.paymentStatus == PaymentStatus.REJECTED } -> PaymentStatus.REJECTED
                else -> "NONE"
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("7-DAY SAVINGS CADENCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Daily Goal", style = MaterialTheme.typography.labelSmall, color = RoyalBluePrimary, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                (-6..0).forEach { offset ->
                    val iso = Formatters.addDaysIso(todayIso, offset)
                    val dayLabel = remember(iso) { shortDayLabel(iso) }
                    val st = statusByDate[iso]
                    val isToday = offset == 0
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val circleBg = when (st) {
                            PaymentStatus.APPROVED -> SuccessGreen
                            PaymentStatus.PENDING -> WarningAmberSoftBg
                            PaymentStatus.REJECTED -> ErrorRed
                            else -> if (isToday) RoyalBluePrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant
                        }
                        val circleBorder = when {
                            st == PaymentStatus.PENDING -> WarningAmber
                            st != null -> Color.Transparent
                            isToday -> RoyalBluePrimary
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(circleBg)
                                .border(1.5.dp, circleBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            when (st) {
                                PaymentStatus.APPROVED -> Icon(Icons.Filled.Check, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                PaymentStatus.PENDING -> Icon(Icons.Filled.Schedule, contentDescription = null, tint = WarningAmberText, modifier = Modifier.size(15.dp))
                                PaymentStatus.REJECTED -> Icon(Icons.Filled.Cancel, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                                else -> Text(
                                    text = iso.takeLast(2),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = if (isToday) RoyalBluePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (isToday) "Today" else dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun shortDayLabel(iso: String): String {
    val epoch = Formatters.parseIsoToEpochDay(iso) ?: return ""
    val sdf = SimpleDateFormat("EEE", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    return sdf.format(Date(epoch * 86_400_000L)).take(3)
}

/**
 * TAB 2: CONTRIBUTE (Manual Bank Transfer Only + Copy Account + 7 Instructions + JPG/PNG/PDF Upload)
 */
@Composable
fun MemberContributeTab(
    state: MemberDashboardState,
    isBusy: Boolean,
    onShowMessage: (String) -> Unit,
    onSubmitPayment: (
        programmeId: Long,
        amountNaira: String,
        reference: String,
        transferDate: String,
        bankName: String,
        receiptUri: Uri?,
        onSuccess: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val memberDailyGoalKobo = (state.user?.desiredDailyAmountKobo ?: Formatters.MIN_DAILY_CONTRIBUTION_KOBO)
        .coerceAtLeast(Formatters.MIN_DAILY_CONTRIBUTION_KOBO)
    val defaultGoalNaira = remember(memberDailyGoalKobo) {
        if (memberDailyGoalKobo % 100L == 0L) {
            (memberDailyGoalKobo / 100L).toString()
        } else {
            String.format(Locale.US, "%.2f", memberDailyGoalKobo / 100.0)
        }
    }
    var amountNaira by rememberSaveable(defaultGoalNaira) { mutableStateOf(defaultGoalNaira) }
    val parsedAmountKobo = Formatters.parseNairaToKobo(amountNaira)
    val isAmountValid = Formatters.isValidDesiredAmountKobo(parsedAmountKobo)
    val activeProgrammeId = state.activeProgrammes.firstOrNull()?.id ?: 1L

    var reference by rememberSaveable { mutableStateOf("") }
    var transferDate by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var transferBankName by rememberSaveable { mutableStateOf("") }
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pickedMime by rememberSaveable { mutableStateOf<String?>(null) }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                pickedUri = uri
                pickedMime = context.contentResolver.getType(uri)
            }
        }
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                pickedUri = uri
                pickedMime = context.contentResolver.getType(uri)
            }
        }
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StepSectionHeader(
                    stepNumber = 1,
                    title = "Contribution Amount",
                    subtitle = "Your desired daily savings amount (minimum ₦1,000)"
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = amountNaira,
                            onValueChange = { input ->
                                val filtered = input.filter { it.isDigit() || it == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    amountNaira = filtered
                                }
                            },
                            label = { Text("Contribution Amount (₦ Naira)") },
                            placeholder = { Text("1000") },
                            prefix = { Text("₦", fontWeight = FontWeight.Bold, color = RoyalBluePrimary) },
                            isError = amountNaira.isNotBlank() && !isAmountValid,
                            supportingText = {
                                Text(
                                    text = if (amountNaira.isNotBlank() && !isAmountValid) {
                                        "Minimum daily contribution is ₦1,000."
                                    } else {
                                        "Saved daily goal: ${Formatters.formatKobo(memberDailyGoalKobo)} • 31-day streak cycle"
                                    }
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("contribution_amount_input")
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val presets = listOf(
                                "My Goal" to defaultGoalNaira,
                                "₦1,000" to "1000",
                                "₦2,000" to "2000",
                                "₦5,000" to "5000"
                            ).distinctBy { it.second }
                            items(presets) { (label, presetValue) ->
                                val isSelected = amountNaira.trim() == presetValue
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { amountNaira = presetValue },
                                    label = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                    modifier = Modifier.height(48.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoyalBluePrimary,
                                        selectedLabelColor = PureWhite,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StepSectionHeader(
                    stepNumber = 2,
                    title = "Treasury Bank Details",
                    subtitle = "Manual bank transfer only — tap to copy account"
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.activeBankAccounts.forEach { bank ->
                        BankAccountTransferCard(
                            account = bank,
                            dailyAmountKobo = parsedAmountKobo ?: memberDailyGoalKobo,
                            onCopyAccountNumber = { num ->
                                clipboard.setText(AnnotatedString(num))
                                onShowMessage("Account number $num copied.")
                            }
                        )
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "7-Step Transfer Protocol",
                        style = MaterialTheme.typography.titleMedium,
                        color = RoyalBluePrimary,
                        fontWeight = FontWeight.Bold
                    )
                    val steps = listOf(
                        "Copy the treasury bank account number.",
                        "Open your banking application.",
                        "Transfer the exact daily contribution amount.",
                        "Return to PRECIOUSMONEY.",
                        "Upload your transfer receipt (JPG, PNG, or PDF).",
                        "Enter your bank transaction reference.",
                        "Submit for administrator verification."
                    )
                    steps.forEachIndexed { idx, step ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(RoyalBluePrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = PureWhite
                                )
                            }
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StepSectionHeader(
                    stepNumber = 3,
                    title = "Submit Transfer Proof",
                    subtitle = "Payments stay pending until verified by Admin"
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Contribution Amount", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    Formatters.formatKobo(parsedAmountKobo ?: memberDailyGoalKobo),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = reference,
                            onValueChange = { reference = it },
                            label = { Text("Transfer Reference") },
                            placeholder = { Text("e.g. NIP-89201451") },
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("contribution_reference_input")
                        )

                        var showDatePicker by rememberSaveable { mutableStateOf(false) }
                        OutlinedTextField(
                            value = transferDate,
                            onValueChange = { transferDate = it },
                            label = { Text("Transfer Date (YYYY-MM-DD)") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.CalendarMonth, contentDescription = "Pick transfer date")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("transfer_date_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val today = Formatters.todayIsoDate()
                            val yesterday = Formatters.addDaysIso(today, -1)
                            FilterChip(
                                selected = transferDate == today,
                                onClick = { transferDate = today },
                                label = { Text("Today") },
                                modifier = Modifier.height(48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RoyalBluePrimary,
                                    selectedLabelColor = PureWhite,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = transferDate == today,
                                    borderColor = if (transferDate == today) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                                )
                            )
                            FilterChip(
                                selected = transferDate == yesterday,
                                onClick = { transferDate = yesterday },
                                label = { Text("Yesterday") },
                                modifier = Modifier.height(48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RoyalBluePrimary,
                                    selectedLabelColor = PureWhite,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = transferDate == yesterday,
                                    borderColor = if (transferDate == yesterday) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                                )
                            )
                        }

                        if (showDatePicker) {
                            RoyalIsoDatePickerDialog(
                                initialIsoDate = transferDate,
                                onDismiss = { showDatePicker = false },
                                onDateSelected = { transferDate = it }
                            )
                        }

                        OutlinedTextField(
                            value = transferBankName,
                            onValueChange = { transferBankName = it },
                            label = { Text("Sender / Bank Name") },
                            placeholder = { Text("e.g. GTBank / Access Bank") },
                            shape = RoundedCornerShape(14.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("transfer_bank_input")
                        )

                        DashedUploadDropZone(
                            title = if (pickedUri == null) "Attach Transfer Receipt" else "Receipt Attached & Ready",
                            subtitle = "Supports JPG, PNG or PDF up to 10MB",
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_receipt_photo")
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("JPG / PNG")
                                }
                                OutlinedButton(
                                    onClick = {
                                        documentPickerLauncher.launch(arrayOf("image/jpeg", "image/png", "application/pdf"))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_receipt_pdf")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("PDF / File")
                                }
                            }

                            if (pickedUri != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                val isPdf = pickedMime == "application/pdf" || pickedUri.toString().lowercase().endsWith(".pdf")
                                if (isPdf) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SuccessGreenSoftBg,
                                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = SuccessGreen)
                                                Text("PDF Receipt Selected & Ready", style = MaterialTheme.typography.labelLarge, color = SuccessGreen)
                                            }
                                            IconButton(
                                                onClick = { pickedUri = null; pickedMime = null },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = "Remove receipt", tint = SuccessGreen)
                                            }
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        AsyncImage(
                                            model = pickedUri,
                                            contentDescription = "Uploaded receipt preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(170.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .border(1.dp, RoyalBlueAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = RoyalNavyDeep.copy(alpha = 0.8f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(8.dp)
                                        ) {
                                            IconButton(
                                                onClick = { pickedUri = null; pickedMime = null },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = "Remove receipt", tint = PureWhite, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onSubmitPayment(activeProgrammeId, amountNaira, reference, transferDate, transferBankName, pickedUri) {
                                    reference = ""
                                    transferBankName = ""
                                    pickedUri = null
                                    pickedMime = null
                                }
                            },
                            enabled = !isBusy && isAmountValid && state.activeBankAccounts.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("submit_contribution_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = IceBlueHighlight, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBusy) "Submitting..." else "Submit for Administrator Verification",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * TAB 3: HISTORY (Contribution History + Wallet Transaction Ledger)
 */
@Composable
fun MemberHistoryTab(
    state: MemberDashboardState,
    modifier: Modifier = Modifier
) {
    var modeIndex by rememberSaveable { mutableStateOf(0) }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var inspectedReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }

    val filteredHistory = remember(state.contributionHistory, statusFilter) {
        if (statusFilter == "ALL") state.contributionHistory else state.contributionHistory.filter { it.paymentStatus == statusFilter }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
    ) {
        RoyalSegmentedControl(
            options = listOf("Contributions", "Withdrawals", "Wallet Ledger"),
            selectedIndex = modeIndex,
            onSelect = { modeIndex = it },
            testTags = listOf("history_tab_contributions", "history_tab_withdrawals", "history_tab_ledger"),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        AnimatedContent(
            targetState = modeIndex,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "historySubTabTransition"
        ) { activeMode ->
            when (activeMode) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(listOf("ALL", "APPROVED", "PENDING", "REJECTED")) { opt ->
                                val isSelected = statusFilter == opt
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { statusFilter = opt },
                                    label = { Text(opt, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("history_filter_$opt"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoyalBluePrimary,
                                        selectedLabelColor = PureWhite,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                                    )
                                )
                            }
                        }

                        if (filteredHistory.isEmpty()) {
                            Box(modifier = Modifier.padding(16.dp)) {
                                EmptyLedgerState(
                                    title = "No $statusFilter Contributions",
                                    subtitle = "Your submitted daily contributions and verification statuses appear here."
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredHistory, key = { it.contributionId }) { row ->
                                    ContributionHistoryCard(
                                        row = row,
                                        modifier = Modifier.animateItem(),
                                        onInspectReceipt = {
                                            if (row.receiptPath.isNotBlank()) {
                                                inspectedReceipt = row.receiptPath to row.transferReference
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (state.withdrawals.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyLedgerState(
                                title = "No Withdrawal Requests",
                                subtitle = "End-of-month withdrawal requests (${state.withdrawalWindow.windowLabel}) and their payout statuses appear here."
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.withdrawals, key = { it.id }) { req ->
                                MemberWithdrawalCard(req = req, modifier = Modifier.animateItem())
                            }
                        }
                    }
                }
                else -> {
                    if (state.walletTransactions.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyLedgerState(
                                title = "Empty Wallet Ledger",
                                subtitle = "Approved contributions and month-end withdrawals generate immutable wallet ledger entries."
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.walletTransactions, key = { it.id }) { tx ->
                                WalletTransactionCard(tx = tx, modifier = Modifier.animateItem())
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedReceipt?.let { (path, ref) ->
        ReceiptPreviewDialog(filePath = path, reference = ref, onDismiss = { inspectedReceipt = null })
    }
}

@Composable
private fun ContributionHistoryCard(
    row: ContributionHistoryRow,
    onInspectReceipt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, iconBg, iconTint) = when (row.paymentStatus.uppercase()) {
        PaymentStatus.APPROVED -> Triple(Icons.Filled.CheckCircle, SuccessGreenSoftBg, SuccessGreen)
        PaymentStatus.PENDING -> Triple(Icons.Filled.Schedule, WarningAmberSoftBg, WarningAmberText)
        PaymentStatus.REJECTED -> Triple(Icons.Filled.Cancel, ErrorRedSoftBg, ErrorRed)
        else -> Triple(Icons.AutoMirrored.Filled.ReceiptLong, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            row.programmeName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatShortDate(row.contributionDate), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                StatusBadge(status = row.paymentStatus)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Formatters.formatKobo(row.amountKobo),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "${row.transferReference} • ${row.transferBankName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            row.approvedAt?.let {
                Text("Verified on ${Formatters.formatTimestamp(it)}", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
            }
            if (!row.rejectionReason.isNullOrBlank()) {
                Text("Rejection Reason: ${row.rejectionReason}", style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
            }
            if (row.receiptPath.isNotBlank()) {
                OutlinedButton(
                    onClick = onInspectReceipt,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Payment Receipt")
                }
            }
        }
    }
}

@Composable
private fun MemberWithdrawalCard(
    req: WithdrawalRequestEntity,
    modifier: Modifier = Modifier
) {
    val (icon, iconBg, iconTint) = when (req.status.uppercase()) {
        PaymentStatus.APPROVED -> Triple(Icons.Filled.CheckCircle, SuccessGreenSoftBg, SuccessGreen)
        PaymentStatus.PENDING -> Triple(Icons.Filled.Schedule, WarningAmberSoftBg, WarningAmberText)
        PaymentStatus.REJECTED -> Triple(Icons.Filled.Cancel, ErrorRedSoftBg, ErrorRed)
        else -> Triple(Icons.Filled.AccountBalanceWallet, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            "${req.destinationBankName} • ${req.destinationAccountNumber}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${req.destinationAccountName} (${req.payoutMonth})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusBadge(status = req.status)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Formatters.formatKobo(req.amountKobo),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = RoyalBluePrimary
                    )
                    Text(
                        req.payoutReference,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                "Requested ${Formatters.formatTimestamp(req.requestedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            req.verifiedAt?.let {
                val verb = if (req.status == PaymentStatus.APPROVED) "Disbursed" else "Reviewed"
                Text("$verb on ${Formatters.formatTimestamp(it)}", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
            }
            if (!req.rejectionReason.isNullOrBlank()) {
                Text("Rejection Reason: ${req.rejectionReason}", style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
            }
        }
    }
}

@Composable
private fun WalletTransactionCard(
    tx: WalletTransactionEntity,
    modifier: Modifier = Modifier
) {
    val isDebit = tx.transactionType == TransactionType.WITHDRAWAL_DEBIT || tx.amountKobo < 0L
    val badgeBg = if (isDebit) ErrorRedSoftBg else SuccessGreenSoftBg
    val badgeTint = if (isDebit) ErrorRed else SuccessGreen

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = badgeTint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("#TX-${tx.id} • ${tx.transactionType}", style = MaterialTheme.typography.labelLarge)
                    StatusBadge(status = tx.status)
                }
                Text(
                    Formatters.formatKobo(tx.amountKobo),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                    color = badgeTint
                )
                Text("Ref: ${tx.reference}", style = MaterialTheme.typography.labelMedium)
                Text(tx.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Formatters.formatTimestamp(tx.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * TAB 4: NOTIFICATIONS
 */
@Composable
fun MemberNotificationsTab(
    state: MemberDashboardState,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by rememberSaveable { mutableStateOf("ALL") }
    val filteredNotes = remember(state.notifications, filter) {
        when (filter) {
            "UNREAD" -> state.notifications.filter { !it.isRead }
            "PAYMENTS" -> state.notifications.filter { it.notificationType.contains("PAYMENT", ignoreCase = true) }
            "STREAKS" -> state.notifications.filter { it.notificationType.contains("STREAK", ignoreCase = true) }
            else -> state.notifications
        }
    }

    Column(modifier = modifier.fillMaxSize().widthIn(max = 640.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Notification Centre", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
                Text(
                    text = if (state.unreadNotificationCount > 0) "${state.unreadNotificationCount} unread alert(s)" else "All caught up",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = state.unreadNotificationCount > 0) {
                TextButton(onClick = onMarkAllRead, modifier = Modifier.testTag("mark_all_read_button")) {
                    Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mark All Read", fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("ALL", "UNREAD", "PAYMENTS", "STREAKS")) { opt ->
                val selected = filter == opt
                FilterChip(
                    selected = selected,
                    onClick = { filter = opt },
                    label = { Text(opt, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                    modifier = Modifier.height(48.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RoyalBluePrimary,
                        selectedLabelColor = PureWhite,
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = if (selected) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                    )
                )
            }
        }

        if (filteredNotes.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyLedgerState(
                    title = if (filter == "ALL") "No Notifications Yet" else "No $filter Alerts",
                    subtitle = "Welcome alerts, payment approvals, and streak milestones appear here."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredNotes, key = { it.id }) { note ->
                    val (icon, bg, tint) = when (note.notificationType.uppercase()) {
                        "PAYMENT_APPROVED" -> Triple(Icons.Filled.Verified, SuccessGreenSoftBg, SuccessGreen)
                        "PAYMENT_REJECTED" -> Triple(Icons.Filled.ReportProblem, ErrorRedSoftBg, ErrorRed)
                        "STREAK_UPDATE" -> Triple(Icons.Filled.LocalFireDepartment, MaterialTheme.colorScheme.secondaryContainer, RoyalBlueDeepAccent)
                        "PAYMENT_SUBMITTED" -> Triple(Icons.AutoMirrored.Filled.ReceiptLong, WarningAmberSoftBg, WarningAmberText)
                        "WELCOME" -> Triple(Icons.Filled.WorkspacePremium, MaterialTheme.colorScheme.primaryContainer, RoyalBluePrimary)
                        else -> Triple(Icons.Filled.Notifications, MaterialTheme.colorScheme.primaryContainer, RoyalBluePrimary)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clickable { if (!note.isRead) onMarkRead(note.id) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        border = BorderStroke(
                            width = if (note.isRead) 1.dp else 1.5.dp,
                            color = if (note.isRead) MaterialTheme.colorScheme.outline else RoyalBluePrimary.copy(alpha = 0.55f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        note.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (note.isRead) FontWeight.SemiBold else FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!note.isRead) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = RoyalBluePrimary
                                        ) {
                                            Text(
                                                "NEW",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(note.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${note.notificationType} • ${Formatters.formatTimestamp(note.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * TAB 5: PROFILE (Edit Profile, Change Password, Notification & Privacy Settings, Logout)
 */
@Composable
fun MemberProfileTab(
    state: MemberDashboardState,
    preferences: UserPreferences,
    onUpdateProfile: (
        fullName: String,
        phone: String,
        payoutBankName: String,
        payoutAccountName: String,
        payoutAccountNumber: String,
        avatarUri: Uri?,
        onDone: () -> Unit
    ) -> Unit,
    onChangePassword: (current: String, next: String, confirm: String, onDone: () -> Unit) -> Unit,
    onToggleHideBalance: (Boolean) -> Unit,
    onUpdateNotificationPrefs: (daily: Boolean, alerts: Boolean) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val user = state.user ?: return
    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                border = BorderStroke(1.dp, RoyalBlueAccent.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RoyalNavyDeep)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_blue_vault_hero_1795204621702),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.3f,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(RoyalBluePrimary.copy(alpha = 0.85f), RoyalNavyDeep.copy(alpha = 0.96f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val avatarFile = user.profileImage?.let { File(it) }?.takeIf { it.exists() }
                            if (avatarFile != null) {
                                AsyncImage(
                                    model = avatarFile,
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, PureWhite, CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(RoyalBluePrimary)
                                        .border(2.dp, PureWhite, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Person, contentDescription = null, tint = PureWhite, modifier = Modifier.size(34.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(user.fullName, style = MaterialTheme.typography.titleLarge, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    StatusBadge(status = user.accountStatus)
                                }
                                Text(user.memberId, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily), color = IceBlueHighlight)
                                Text(
                                    Formatters.displayEmail(user.email) ?: "Phone-registered member",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureWhite.copy(alpha = 0.85f)
                                )
                                Text("${user.phone} • Joined ${Formatters.formatTimestamp(user.createdAt)}", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.7f))
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.18f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("VERIFIED VAULT", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.78f))
                                    Text(
                                        Formatters.formatKobo(state.verifiedBalanceKobo, hidden = preferences.hideBalance),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = PureWhite
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("BEST STREAK", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.78f))
                                    Text(
                                        "${state.streak.longestStreak} / ${StreakCalculator.MAX_STREAK_DAYS} Days",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = IceBlueHighlight
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showEditDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("edit_profile_button")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Profile")
                }
                OutlinedButton(
                    onClick = { showPasswordDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("change_password_button")
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change PIN")
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Daily Savings Goal & 31-Day Streak", style = MaterialTheme.typography.titleMedium, color = RoyalBluePrimary)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Savings, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text("Desired Daily Contribution", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "${Formatters.formatKobo(user.desiredDailyAmountKobo)}/day • Min ₦1,000.00",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "${state.streak.currentStreak}d / ${state.streak.longestStreak}d of ${StreakCalculator.MAX_STREAK_DAYS}d",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = RoyalBlueDeepAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_payout_account_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("End-of-Month Withdrawal Account", style = MaterialTheme.typography.titleMedium, color = RoyalBluePrimary)
                        TextButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Update")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (user.payoutBankName.isNotBlank() && user.payoutAccountNumber.isNotBlank()) {
                                    Text(
                                        text = user.payoutBankName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = user.payoutAccountName.ifBlank { user.fullName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = user.payoutAccountNumber,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = RoyalBluePrimary
                                    )
                                } else {
                                    Text(
                                        text = "No withdrawal account saved yet",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "Tap Update or Edit Profile to save your bank details for month-end withdrawals.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Privacy & Notification Settings", style = MaterialTheme.typography.titleMedium, color = RoyalBluePrimary)

                    ProfileSettingRow(
                        icon = Icons.Filled.VisibilityOff,
                        title = "Hide Wallet Balance by Default",
                        subtitle = "Mask kobo/naira totals on dashboard",
                        checked = preferences.hideBalance,
                        onCheckedChange = onToggleHideBalance
                    )
                    HorizontalDivider()
                    ProfileSettingRow(
                        icon = Icons.Filled.NotificationsActive,
                        title = "Daily Contribution Reminders",
                        subtitle = "In-app alerts when daily entry is pending",
                        checked = preferences.dailyRemindersEnabled,
                        onCheckedChange = { onUpdateNotificationPrefs(it, preferences.paymentAlertsEnabled) }
                    )
                    HorizontalDivider()
                    ProfileSettingRow(
                        icon = Icons.Filled.VerifiedUser,
                        title = "Payment Verification Alerts",
                        subtitle = "Notify immediately on approval/rejection",
                        checked = preferences.paymentAlertsEnabled,
                        onCheckedChange = { onUpdateNotificationPrefs(preferences.dailyRemindersEnabled, it) }
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onLogout,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("member_logout_button"),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showEditDialog) {
        var nameInput by rememberSaveable(user.id, user.fullName) { mutableStateOf(user.fullName) }
        var phoneInput by rememberSaveable(user.id, user.phone) { mutableStateOf(user.phone) }
        var bankInput by rememberSaveable(user.id, user.payoutBankName) { mutableStateOf(user.payoutBankName) }
        var accNameInput by rememberSaveable(user.id, user.payoutAccountName) {
            mutableStateOf(user.payoutAccountName.ifBlank { user.fullName })
        }
        var accNumInput by rememberSaveable(user.id, user.payoutAccountNumber) { mutableStateOf(user.payoutAccountNumber) }
        var avatarUri by remember { mutableStateOf<Uri?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) avatarUri = uri
        }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Edit Profile & Withdrawal Bank", color = RoyalBluePrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input")
                    )
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_phone_input")
                    )
                    HorizontalDivider()
                    Text("End-of-Month Withdrawal Bank", style = MaterialTheme.typography.labelLarge, color = RoyalBluePrimary)
                    OutlinedTextField(
                        value = bankInput,
                        onValueChange = { bankInput = it },
                        label = { Text("Bank Name") },
                        placeholder = { Text("e.g. GTBank") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_bank_input")
                    )
                    OutlinedTextField(
                        value = accNameInput,
                        onValueChange = { accNameInput = it },
                        label = { Text("Account Holder Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_account_name_input")
                    )
                    OutlinedTextField(
                        value = accNumInput,
                        onValueChange = { input -> accNumInput = input.filter { it.isDigit() }.take(12) },
                        label = { Text("Account Number") },
                        placeholder = { Text("10-digit NUBAN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("edit_profile_account_number_input")
                    )
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (avatarUri == null) "Choose Profile Picture" else "Picture Selected")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(
                            nameInput,
                            phoneInput,
                            bankInput,
                            accNameInput,
                            accNumInput,
                            avatarUri
                        ) { showEditDialog = false }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite),
                    modifier = Modifier.testTag("save_profile_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPasswordDialog) {
        var current by rememberSaveable { mutableStateOf("") }
        var next by rememberSaveable { mutableStateOf("") }
        var confirm by rememberSaveable { mutableStateOf("") }
        var currentVisible by rememberSaveable { mutableStateOf(false) }
        var nextVisible by rememberSaveable { mutableStateOf(false) }
        var confirmVisible by rememberSaveable { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Change PIN / Password", color = RoyalBluePrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = current,
                        onValueChange = { current = it },
                        label = { Text("Current PIN / Password") },
                        trailingIcon = {
                            IconButton(
                                onClick = { currentVisible = !currentVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (currentVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (currentVisible) "Hide current PIN" else "Show current PIN"
                                )
                            }
                        },
                        visualTransformation = if (currentVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = next,
                        onValueChange = { input ->
                            if (input.length <= 6 && input.all { it.isDigit() }) next = input
                        },
                        label = { Text("New PIN (4–6 digits)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { nextVisible = !nextVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (nextVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (nextVisible) "Hide new PIN" else "Show new PIN"
                                )
                            }
                        },
                        visualTransformation = if (nextVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { input ->
                            if (input.length <= 6 && input.all { it.isDigit() }) confirm = input
                        },
                        label = { Text("Confirm New PIN") },
                        trailingIcon = {
                            IconButton(
                                onClick = { confirmVisible = !confirmVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (confirmVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (confirmVisible) "Hide confirm PIN" else "Show confirm PIN"
                                )
                            }
                        },
                        visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onChangePassword(current, next, confirm) { showPasswordDialog = false } },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
                ) {
                    Text("Update")
                }
            },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProfileSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
