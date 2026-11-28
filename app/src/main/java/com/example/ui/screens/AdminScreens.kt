package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AccountStatus
import com.example.data.local.AdminPaymentDetail
import com.example.data.local.AdminWithdrawalDetail
import com.example.data.local.BankAccountEntity
import com.example.data.local.ContributionHistoryRow
import com.example.data.local.MemberOverviewRow
import com.example.data.local.PaymentStatus
import com.example.data.local.UserRole
import com.example.domain.Formatters
import com.example.ui.AdminDashboardState
import com.example.ui.components.DailyInflowBar
import com.example.ui.components.EmptyLedgerState
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.RoyalBlueButton
import com.example.ui.components.RoyalFadeSlideIn
import com.example.ui.components.RoyalSegmentedControl
import com.example.ui.components.SavingsInflowChartCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedSoftBg
import com.example.ui.theme.IceBlueHighlight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBlueDeepAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalBlueSoft
import com.example.ui.theme.RoyalNavyDeep
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoftBg
import com.example.ui.theme.WarningAmberSoftBg
import com.example.ui.theme.WarningAmberText
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * ADMIN TAB 1: OVERVIEW (Treasury Hero Card + Semantic KPI Grid + Pending CTA + Recent Transactions)
 */
@Composable
fun AdminOverviewTab(
    state: AdminDashboardState,
    onNavigateToVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().widthIn(max = 700.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RoyalFadeSlideIn(delayMillis = 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, RoyalBlueAccent.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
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
                        alpha = 0.35f,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(RoyalBluePrimary.copy(alpha = 0.85f), RoyalNavyDeep.copy(alpha = 0.96f))
                                )
                            )
                    )
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(IceBlueHighlight.copy(alpha = 0.14f), Color.Transparent),
                                center = Offset(size.width * 0.9f, size.height * 0.15f),
                                radius = size.minDimension * 0.65f
                            ),
                            radius = size.minDimension * 0.65f,
                            center = Offset(size.width * 0.9f, size.height * 0.15f)
                        )
                    }
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(PureWhite.copy(alpha = 0.16f))
                                    .border(1.dp, PureWhite.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                "TOTAL TREASURY RECEIVED (VERIFIED)",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceBlueHighlight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            Formatters.formatKobo(state.totalMoneyReceivedKobo),
                            style = MaterialTheme.typography.displayLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = PureWhite
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.32f))
                            ) {
                                Column(modifier = Modifier.padding(11.dp)) {
                                    Text("Pending Queue", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.78f))
                                    Text(
                                        Formatters.formatKobo(state.totalPendingKobo),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = IceBlueHighlight
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = PureWhite.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.18f))
                            ) {
                                Column(modifier = Modifier.padding(11.dp)) {
                                    Text("Awaiting Review", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.78f))
                                    Text(
                                        "${state.pendingPaymentsCount} receipt(s)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = PureWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        item {
            RoyalFadeSlideIn(delayMillis = 45) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile("Members", state.totalMembersCount.toString(), Icons.Filled.Group, RoyalBlueSoft, RoyalBluePrimary, Modifier.weight(1f))
                    AdminKpiTile("Active", state.activeMembersCount.toString(), Icons.Filled.CheckCircle, SuccessGreenSoftBg, SuccessGreen, Modifier.weight(1f))
                    AdminKpiTile("Suspended", state.suspendedMembersCount.toString(), Icons.Filled.PauseCircle, ErrorRedSoftBg, ErrorRed, Modifier.weight(1f))
                }
            }
        }

        item {
            RoyalFadeSlideIn(delayMillis = 90) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiTile("Approved", state.totalApprovedContributionsCount.toString(), Icons.Filled.Verified, SuccessGreenSoftBg, SuccessGreen, Modifier.weight(1f))
                    AdminKpiTile("Pending", state.pendingPaymentsCount.toString(), Icons.Filled.HourglassTop, WarningAmberSoftBg, WarningAmberText, Modifier.weight(1f))
                    AdminKpiTile("Rejected", state.rejectedPaymentsCount.toString(), Icons.Filled.Cancel, ErrorRedSoftBg, ErrorRed, Modifier.weight(1f))
                }
            }
        }

        val totalPendingReviews = state.pendingPaymentsCount + state.pendingWithdrawalsCount
        if (totalPendingReviews > 0) {
            item {
                RoyalBlueButton(
                    text = "Review ${state.pendingPaymentsCount} Deposit(s) & ${state.pendingWithdrawalsCount} Withdrawal(s)",
                    onClick = onNavigateToVerify,
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            val todayIso = Formatters.todayIsoDate()
            val adminChartBars = remember(state.submissions, todayIso) {
                val dayFmt = SimpleDateFormat("EEE", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                (-6..0).map { offset ->
                    val iso = Formatters.addDaysIso(todayIso, offset)
                    val epoch = Formatters.parseIsoToEpochDay(iso)
                    val shortLbl = if (offset == 0) "Today" else if (epoch != null) dayFmt.format(Date(epoch * 86_400_000L)).take(3) else iso.takeLast(2)
                    val rows = state.submissions.filter { it.transferDate == iso }
                    DailyInflowBar(
                        isoDate = iso,
                        shortLabel = shortLbl,
                        approvedKobo = rows.filter { it.verificationStatus == PaymentStatus.APPROVED }.sumOf { it.amountKobo },
                        pendingKobo = rows.filter { it.verificationStatus == PaymentStatus.PENDING }.sumOf { it.amountKobo }
                    )
                }
            }
            SavingsInflowChartCard(
                title = "7-Day Treasury Inflow Analytics",
                subtitle = "Approved vs. pending member bank transfers",
                bars = adminChartBars
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Transactions", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
                Text("${state.recentTransactions.size} entries", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (state.recentTransactions.isEmpty()) {
            item {
                EmptyLedgerState(
                    title = "No Transactions Recorded",
                    subtitle = "Manual bank transfer submissions will appear here."
                )
            }
        } else {
            items(state.recentTransactions, key = { it.transactionId }) { row ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = row.memberName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.memberName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${row.reference} • ${row.programmeName}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                Formatters.formatKobo(row.amountKobo),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusBadge(status = row.status)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminKpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
            }
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * ADMIN TAB 2: PAYMENT VERIFICATION (Search + Date Filter + Receipt Viewer + Approve/Reject)
 */
@Composable
fun AdminVerifyTab(
    state: AdminDashboardState,
    isBusy: Boolean,
    onVerifyPayment: (submissionId: Long, approve: Boolean, rejectionReason: String?) -> Unit,
    onVerifyWithdrawal: (withdrawalId: Long, approve: Boolean, rejectionReason: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var queueTypeIndex by rememberSaveable { mutableStateOf(0) }
    var statusFilter by rememberSaveable { mutableStateOf("PENDING") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var dateFilter by rememberSaveable { mutableStateOf("") }
    var inspectedReceipt by remember { mutableStateOf<Pair<String, String>?>(null) }

    val filtered = remember(state.submissions, statusFilter, searchQuery, dateFilter) {
        state.submissions.filter { item ->
            val matchesStatus = statusFilter == "ALL" || item.verificationStatus == statusFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.transferReference.lowercase().contains(q) ||
                item.memberName.lowercase().contains(q) ||
                item.memberId.lowercase().contains(q)
            val d = dateFilter.trim()
            val matchesDate = d.isEmpty() || item.transferDate.contains(d)
            matchesStatus && matchesQuery && matchesDate
        }
    }

    val filteredWithdrawals = remember(state.withdrawalRequests, statusFilter, searchQuery) {
        state.withdrawalRequests.filter { item ->
            val matchesStatus = statusFilter == "ALL" || item.status == statusFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.payoutReference.lowercase().contains(q) ||
                item.memberName.lowercase().contains(q) ||
                item.memberId.lowercase().contains(q) ||
                item.destinationBankName.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

    Column(modifier = modifier.fillMaxSize().widthIn(max = 700.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RoyalSegmentedControl(
                options = listOf(
                    "Deposits (${state.pendingPaymentsCount})",
                    "Withdrawals (${state.pendingWithdrawalsCount})"
                ),
                selectedIndex = queueTypeIndex,
                onSelect = { queueTypeIndex = it },
                testTags = listOf("admin_verify_deposits_tab", "admin_verify_withdrawals_tab")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Ref / Member") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    modifier = Modifier.weight(1.4f).testTag("admin_payment_search")
                )
                if (queueTypeIndex == 0) {
                    OutlinedTextField(
                        value = dateFilter,
                        onValueChange = { dateFilter = it },
                        label = { Text("Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("PENDING", "APPROVED", "REJECTED", "ALL")) { tab ->
                    val selected = statusFilter == tab
                    FilterChip(
                        selected = selected,
                        onClick = { statusFilter = tab },
                        label = { Text(tab, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                        modifier = Modifier.height(48.dp).testTag("admin_queue_filter_$tab"),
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
        }

        AnimatedContent(
            targetState = queueTypeIndex,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "adminVerifyQueueSwitch"
        ) { activeQueue ->
            if (activeQueue == 0) {
                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyLedgerState(
                            title = "No Matching Submissions",
                            subtitle = "Try adjusting your status, search reference, or date filter."
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(filtered, key = { it.submissionId }) { item ->
                            AdminSubmissionCard(
                                item = item,
                                isBusy = isBusy,
                                modifier = Modifier.animateItem(),
                                onInspect = { inspectedReceipt = item.receiptPath to item.transferReference },
                                onVerify = { approve, reason -> onVerifyPayment(item.submissionId, approve, reason) }
                            )
                        }
                    }
                }
            } else {
                if (filteredWithdrawals.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyLedgerState(
                            title = "No Matching Withdrawals",
                            subtitle = "End-of-month member withdrawal requests appear here for disbursement approval."
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(filteredWithdrawals, key = { it.withdrawalId }) { item ->
                            AdminWithdrawalCard(
                                item = item,
                                isBusy = isBusy,
                                modifier = Modifier.animateItem(),
                                onVerify = { approve, reason -> onVerifyWithdrawal(item.withdrawalId, approve, reason) }
                            )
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
private fun AdminWithdrawalCard(
    item: AdminWithdrawalDetail,
    isBusy: Boolean,
    onVerify: (approve: Boolean, reason: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var reasonInput by rememberSaveable(item.withdrawalId) { mutableStateOf("") }
    val isPending = item.status == PaymentStatus.PENDING

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPending) 3.dp else 2.dp),
        border = BorderStroke(
            width = if (isPending) 1.5.dp else 1.dp,
            color = if (isPending) RoyalBluePrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(RoyalBluePrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.memberName.take(1).uppercase(), color = PureWhite, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("${item.memberName} (${item.memberId})", style = MaterialTheme.typography.titleMedium)
                        Formatters.displayEmail(item.memberEmail)?.let { cleanEmail ->
                            Text(cleanEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                StatusBadge(status = item.status)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("${item.destinationBankName} • ${item.destinationAccountNumber}", style = MaterialTheme.typography.labelLarge)
                        Text(item.destinationAccountName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Ref: ${item.payoutReference} • Period ${item.payoutMonth}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        Formatters.formatKobo(item.amountKobo),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (isPending) {
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    label = { Text("Rejection Reason (required to reject)") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("withdrawal_rejection_reason_${item.withdrawalId}")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onVerify(false, reasonInput) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_withdrawal_${item.withdrawalId}"),
                        border = BorderStroke(1.dp, ErrorRed)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = ErrorRed)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onVerify(true, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_withdrawal_${item.withdrawalId}"),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = PureWhite)
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Approve Payout", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!item.rejectionReason.isNullOrBlank()) {
                Text("Rejection Reason: ${item.rejectionReason}", style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
            }
        }
    }
}

@Composable
private fun AdminSubmissionCard(
    item: AdminPaymentDetail,
    isBusy: Boolean,
    onInspect: () -> Unit,
    onVerify: (approve: Boolean, reason: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var reasonInput by rememberSaveable(item.submissionId) { mutableStateOf("") }
    val isPending = item.verificationStatus == PaymentStatus.PENDING

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPending) 3.dp else 2.dp),
        border = BorderStroke(
            width = if (isPending) 1.5.dp else 1.dp,
            color = if (isPending) RoyalBluePrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(RoyalBluePrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.memberName.take(1).uppercase(), color = PureWhite, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("${item.memberName} (${item.memberId})", style = MaterialTheme.typography.titleMedium)
                        Formatters.displayEmail(item.memberEmail)?.let { cleanEmail ->
                            Text(cleanEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                StatusBadge(status = item.verificationStatus)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(item.programmeName, style = MaterialTheme.typography.labelLarge)
                        Text("${item.transferBankName} • ${item.transferReference}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Transfer Date: ${item.transferDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        Formatters.formatKobo(item.amountKobo),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            OutlinedButton(
                onClick = onInspect,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("inspect_receipt_${item.submissionId}")
            ) {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Uploaded Receipt")
            }

            if (isPending) {
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    label = { Text("Rejection Reason (required to reject)") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rejection_reason_${item.submissionId}")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Blurry receipt", "Reference mismatch", "Wrong amount", "Duplicate slip")) { preset ->
                        val isPresetSelected = reasonInput == preset
                        FilterChip(
                            selected = isPresetSelected,
                            onClick = { reasonInput = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBluePrimary,
                                selectedLabelColor = PureWhite,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isPresetSelected,
                                borderColor = if (isPresetSelected) RoyalBluePrimary else MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onVerify(false, reasonInput) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_receipt_${item.submissionId}"),
                        border = BorderStroke(1.dp, ErrorRed)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = ErrorRed)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onVerify(true, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_receipt_${item.submissionId}"),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = PureWhite)
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Approve", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!item.rejectionReason.isNullOrBlank()) {
                Text("Rejection Reason: ${item.rejectionReason}", style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
            }
        }
    }
}

/**
 * ADMIN TAB 3: TREASURY BANK ACCOUNTS
 */
@Composable
fun AdminBanksTab(
    state: AdminDashboardState,
    onSaveBankAccount: (id: Long?, bankName: String, accName: String, accNum: String, onDone: () -> Unit) -> Unit,
    onToggleBankActive: (id: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingBank by remember { mutableStateOf<BankAccountEntity?>(null) }
    var showCreateBank by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().widthIn(max = 700.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Treasury Bank Accounts", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
                    Text("Manual transfer destinations for member contributions", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = { showCreateBank = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("open_add_bank_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Bank", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.bankAccounts.isEmpty()) {
            item {
                EmptyLedgerState(
                    title = "No Treasury Banks Configured",
                    subtitle = "Add an active treasury bank account so members can submit transfer receipts."
                )
            }
        } else {
            items(state.bankAccounts, key = { "bank_${it.id}" }) { bank ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, if (bank.isActive) RoyalBluePrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(RoyalBluePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                }
                                Text(bank.bankName, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(bank.accountName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(bank.accountNumber, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StatusBadge(status = if (bank.isActive) "ACTIVE" else "INACTIVE")
                            Row {
                                IconButton(
                                    onClick = { editingBank = bank },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit bank")
                                }
                                TextButton(onClick = { onToggleBankActive(bank.id) }) {
                                    Text(if (bank.isActive) "Deactivate" else "Activate")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateBank || editingBank != null) {
        BankFormDialog(
            existing = editingBank,
            onDismiss = {
                showCreateBank = false
                editingBank = null
            },
            onConfirm = { bankName, accName, accNum ->
                onSaveBankAccount(editingBank?.id, bankName, accName, accNum) {
                    showCreateBank = false
                    editingBank = null
                }
            }
        )
    }
}

/**
 * ADMIN TAB 4: MEMBERS DIRECTORY
 */
@Composable
fun AdminMembersTab(
    state: AdminDashboardState,
    observeMemberHistory: (Long) -> Flow<List<ContributionHistoryRow>>,
    onRegisterMember: (fullName: String, phone: String, email: String, password: String, desiredAmountNaira: String, onDone: () -> Unit) -> Unit,
    onUpdateMemberStatus: (userId: Long, status: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showRegisterDialog by rememberSaveable { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<MemberOverviewRow?>(null) }

    val filtered = remember(state.members, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) state.members else state.members.filter {
            it.fullName.lowercase().contains(q) ||
                (Formatters.displayEmail(it.email)?.lowercase()?.contains(q) == true) ||
                it.phone.lowercase().contains(q) ||
                it.memberId.lowercase().contains(q)
        }
    }

    Column(modifier = modifier.fillMaxSize().widthIn(max = 700.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search Name, Email or Member ID") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("admin_member_search")
            )
            Button(
                onClick = { showRegisterDialog = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite),
                modifier = Modifier.height(54.dp).testTag("admin_register_member_btn")
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "Register member")
            }
        }

        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered, key = { it.userId }) { member ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (member.role == UserRole.ADMIN) RoyalNavyDeep else RoyalBluePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        member.fullName.take(1).uppercase(),
                                        color = PureWhite,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column {
                                    Text("${member.fullName} • ${member.memberId}", style = MaterialTheme.typography.titleMedium)
                                    val contactLine = listOfNotNull(
                                        member.phone.takeIf { it.isNotBlank() },
                                        Formatters.displayEmail(member.email)
                                    ).joinToString(" • ")
                                    Text(contactLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusBadge(status = member.accountStatus)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        "Wallet: ${Formatters.formatKobo(member.walletBalanceKobo)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Daily Goal: ${Formatters.formatKobo(member.desiredDailyAmountKobo)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${member.approvedContributionsCount} approved",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SuccessGreen
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { selectedMember = member }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                                Text("Inspect")
                            }
                            if (member.role != UserRole.ADMIN) {
                                if (member.accountStatus != AccountStatus.ACTIVE) {
                                    OutlinedButton(onClick = { onUpdateMemberStatus(member.userId, AccountStatus.ACTIVE) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) { Text("Activate") }
                                }
                                if (member.accountStatus == AccountStatus.ACTIVE) {
                                    OutlinedButton(onClick = { onUpdateMemberStatus(member.userId, AccountStatus.SUSPENDED) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) { Text("Suspend") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRegisterDialog) {
        AdminRegisterMemberDialog(
            onDismiss = { showRegisterDialog = false },
            onConfirm = { name, phone, email, pass, desiredAmount ->
                onRegisterMember(name, phone, email, pass, desiredAmount) { showRegisterDialog = false }
            }
        )
    }

    selectedMember?.let { member ->
        val history by observeMemberHistory(member.userId).collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { selectedMember = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = { Text("${member.fullName} (${member.memberId})", color = RoyalBluePrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Wallet Balance: ${Formatters.formatKobo(member.walletBalanceKobo)}", fontWeight = FontWeight.Bold)
                    Text("Daily Savings Goal: ${Formatters.formatKobo(member.desiredDailyAmountKobo)}", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    val emailDisplay = Formatters.displayEmail(member.email) ?: "Not provided"
                    val payoutSummary = if (member.payoutBankName.isNotBlank() && member.payoutAccountNumber.isNotBlank()) {
                        "${member.payoutBankName} • ${member.payoutAccountNumber} (${member.payoutAccountName.ifBlank { member.fullName }})"
                    } else {
                        "Not provided yet"
                    }
                    Text("Phone: ${member.phone}\nEmail: $emailDisplay\nWithdrawal Account: $payoutSummary\nStatus: ${member.accountStatus}")
                    HorizontalDivider()
                    Text("Contribution History (${history.size})", style = MaterialTheme.typography.labelLarge)
                    history.take(5).forEach { h ->
                        Text("${h.contributionDate} • ${Formatters.formatKobo(h.amountKobo)} • ${h.paymentStatus}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMember = null }) { Text("Close") } }
        )
    }
}

/**
 * ADMIN TAB 5: FINANCIAL REPORTS, CSV & PDF EXPORTS, SQLITE BACKUPS & IMMUTABLE AUDIT LOG
 */
@Composable
fun AdminReportsTab(
    state: AdminDashboardState,
    onExportCsv: (Uri) -> Unit,
    onExportPdf: (Uri) -> Unit,
    onTriggerBackup: () -> Unit,
    onVerifyBackup: () -> Unit,
    onExportBackup: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(onExportCsv) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(onExportPdf) }
    val dbLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> uri?.let(onExportBackup) }

    val summary = state.periodSummary
    LazyColumn(
        modifier = modifier.fillMaxSize().widthIn(max = 700.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Financial Reports", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
                Text("Daily, weekly & monthly verified inflows", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiTile("Daily Verified", Formatters.formatKobo(summary?.dailyApprovedKobo ?: 0L), Icons.AutoMirrored.Filled.TrendingUp, SuccessGreenSoftBg, SuccessGreen, Modifier.weight(1f))
                AdminKpiTile("Weekly Verified", Formatters.formatKobo(summary?.weeklyApprovedKobo ?: 0L), Icons.Filled.Verified, RoyalBlueSoft, RoyalBluePrimary, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiTile("Monthly Verified", Formatters.formatKobo(summary?.monthlyApprovedKobo ?: 0L), Icons.Filled.Savings, MaterialTheme.colorScheme.secondaryContainer, RoyalBlueDeepAccent, Modifier.weight(1f))
                AdminKpiTile("Total Pending", Formatters.formatKobo(state.totalPendingKobo), Icons.Filled.HourglassTop, WarningAmberSoftBg, WarningAmberText, Modifier.weight(1f))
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
                    Text("Export Reports & SQLite Backups", style = MaterialTheme.typography.titleMedium, color = RoyalBluePrimary)
                    val latestBackup = state.backups.firstOrNull()
                    Text(
                        text = if (latestBackup != null) {
                            "Latest SQLite Backup: ${latestBackup.fileName} (${latestBackup.sizeBytes / 1024} KB)"
                        } else {
                            "Automated WAL-checkpointed SQLite backups enabled."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { csvLauncher.launch("royalmoney_report_${Formatters.todayIsoDate()}.csv") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV Report")
                        }
                        Button(
                            onClick = { pdfLauncher.launch("royalmoney_report_${Formatters.todayIsoDate()}.pdf") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalNavyDeep, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF Report", fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onTriggerBackup,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("trigger_backup_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Backup SQLite")
                        }
                        OutlinedButton(
                            onClick = { dbLauncher.launch("royalmoney_backup_${Formatters.todayIsoDate()}.db") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_db_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export .db")
                        }
                    }
                    OutlinedButton(
                        onClick = onVerifyBackup,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_backup_button")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify Latest SQLite Backup Integrity")
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.HistoryEdu, contentDescription = null, tint = RoyalBluePrimary)
                Text("Immutable Financial Audit Log", style = MaterialTheme.typography.titleLarge, color = RoyalBluePrimary)
            }
        }

        items(state.auditLogs, key = { it.id }) { log ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                log.action,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(Formatters.formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(log.description, style = MaterialTheme.typography.bodyMedium)
                    Text("Admin: ${log.adminName} • Entity: ${log.entityType}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BankFormDialog(
    existing: BankAccountEntity?,
    onDismiss: () -> Unit,
    onConfirm: (bankName: String, accountName: String, accountNumber: String) -> Unit
) {
    var bankName by rememberSaveable { mutableStateOf(existing?.bankName.orEmpty()) }
    var accountName by rememberSaveable { mutableStateOf(existing?.accountName.orEmpty()) }
    var accountNumber by rememberSaveable { mutableStateOf(existing?.accountNumber.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = { Text(if (existing == null) "Add Bank Account" else "Edit Bank Account", color = RoyalBluePrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = accountName, onValueChange = { accountName = it }, label = { Text("Account Name") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it },
                    label = { Text("Account Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(bankName, accountName, accountNumber) },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AdminRegisterMemberDialog(
    onDismiss: () -> Unit,
    onConfirm: (fullName: String, phone: String, email: String, password: String, desiredAmountNaira: String) -> Unit
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var desiredAmountNaira by rememberSaveable { mutableStateOf("1000") }
    var email by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var pinVisible by rememberSaveable { mutableStateOf(false) }

    val parsedAmountKobo = Formatters.parseNairaToKobo(desiredAmountNaira)
    val amountError = desiredAmountNaira.isNotBlank() && !Formatters.isValidDesiredAmountKobo(parsedAmountKobo)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Register New Member", color = RoyalBluePrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = desiredAmountNaira,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            desiredAmountNaira = filtered
                        }
                    },
                    label = { Text("Desired Daily Amount (Min ₦1,000)") },
                    isError = amountError,
                    supportingText = if (amountError) {
                        { Text("Minimum daily amount is ₦1,000.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            pin = input
                        }
                    },
                    label = { Text("Member PIN (4–6 digits)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { pinVisible = !pinVisible },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (pinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (pinVisible) "Hide PIN" else "Show PIN"
                            )
                        }
                    },
                    visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(fullName, phone, email, pin, desiredAmountNaira) },
                enabled = Formatters.isValidDesiredAmountKobo(parsedAmountKobo),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary, contentColor = PureWhite)
            ) { Text("Register") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
