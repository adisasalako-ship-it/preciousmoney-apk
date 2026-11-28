package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.UserRole
import com.example.security.UserPreferences
import com.example.ui.AdminDashboardState
import com.example.ui.AdminSecurityState
import com.example.ui.AuthState
import com.example.ui.MemberDashboardState
import com.example.ui.RoyalMoneyViewModel
import com.example.ui.screens.AdminBanksTab
import com.example.ui.screens.AdminMembersTab
import com.example.ui.screens.AdminOverviewTab
import com.example.ui.screens.AdminReportsTab
import com.example.ui.screens.AdminSecurityConsoleDialog
import com.example.ui.screens.AdminSecurityGateScreen
import com.example.ui.screens.AdminVerifyTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MemberContributeTab
import com.example.ui.screens.MemberHistoryTab
import com.example.ui.screens.MemberHomeTab
import com.example.ui.screens.MemberNotificationsTab
import com.example.ui.screens.MemberProfileTab
import com.example.ui.screens.RoyalSplashScreen
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.IceBlueHighlight
import com.example.ui.theme.PlayfairDisplayFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalMoneyTheme
import com.example.ui.theme.RoyalNavyDeep
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay

sealed class MemberRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Home : MemberRoute("member_home", "Home", Icons.Filled.Home)
    data object Contribute : MemberRoute("member_contribute", "Contribute", Icons.Filled.Payments)
    data object History : MemberRoute("member_history", "History", Icons.Filled.History)
    data object Notifications : MemberRoute("member_notifications", "Alerts", Icons.Filled.Notifications)
    data object Profile : MemberRoute("member_profile", "Profile", Icons.Filled.Person)
}

sealed class AdminRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Overview : AdminRoute("admin_overview", "Overview", Icons.Filled.Dashboard)
    data object Verify : AdminRoute("admin_verify", "Verify", Icons.Filled.VerifiedUser)
    data object Banks : AdminRoute("admin_banks", "Banks", Icons.Filled.AccountBalance)
    data object Members : AdminRoute("admin_members", "Members", Icons.Filled.Group)
    data object Reports : AdminRoute("admin_reports", "Reports", Icons.Filled.Assessment)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RoyalMoneyApp
        setContent {
            RoyalMoneyTheme {
                val vm: RoyalMoneyViewModel = viewModel(
                    factory = RoyalMoneyViewModel.Factory(app.repository)
                )
                RoyalMoneyRoot(viewModel = vm)
            }
        }
    }
}

@Composable
fun RoyalMoneyRoot(viewModel: RoyalMoneyViewModel) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val memberState by viewModel.memberState.collectAsStateWithLifecycle()
    val adminState by viewModel.adminState.collectAsStateWithLifecycle()
    val adminSecurityState by viewModel.adminSecurityState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val resetCodeBanner by viewModel.resetCodeBanner.collectAsStateWithLifecycle()

    var splashElapsed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(900L)
        splashElapsed = true
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val rootPhaseKey = when {
        !splashElapsed || authState is AuthState.Loading -> "splash"
        authState is AuthState.SignedOut -> "signed_out"
        (authState as? AuthState.SignedIn)?.user?.role == UserRole.ADMIN -> "admin"
        else -> "member"
    }

    AnimatedContent(
        targetState = rootPhaseKey,
        transitionSpec = {
            (fadeIn(animationSpec = tween(260)) + scaleIn(initialScale = 0.985f, animationSpec = tween(260))) togetherWith
                fadeOut(animationSpec = tween(180))
        },
        label = "rootScreenTransition"
    ) { phase ->
        when (phase) {
            "splash" -> RoyalSplashScreen()
            "signed_out" -> {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    AuthScreen(
                        initialIdentifier = preferences.rememberedIdentifier,
                        initialRememberMe = preferences.rememberMe,
                        isBusy = isBusy,
                        resetCodeBanner = resetCodeBanner,
                        onLogin = viewModel::login,
                        onRegister = viewModel::registerMember,
                        onRequestReset = viewModel::requestPasswordReset,
                        onConfirmReset = viewModel::resetPassword,
                        modifier = Modifier.padding(padding)
                    )
                }
            }
            "admin" -> {
                AdminShell(
                    state = adminState,
                    securityState = adminSecurityState,
                    isBusy = isBusy,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel
                )
            }
            else -> {
                MemberShell(
                    state = memberState,
                    preferences = preferences,
                    isBusy = isBusy,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun RoyalTopBar(
    subtitle: String,
    trailingContent: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(RoyalBluePrimary, RoyalNavyDeep)
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_precious_logo),
                    contentDescription = "PRECIOUSMONEY Crest",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, PureWhite.copy(alpha = 0.85f), CircleShape)
                )
                Column {
                    Text(
                        text = "PRECIOUSMONEY",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PlayfairDisplayFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        ),
                        color = PureWhite
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = IceBlueHighlight
                    )
                }
            }
            trailingContent()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(RoyalBlueAccent.copy(alpha = 0.45f))
        )
    }
}

@Composable
private fun MemberShell(
    state: MemberDashboardState,
    preferences: UserPreferences,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    viewModel: RoyalMoneyViewModel
) {
    val navController = rememberNavController()
    val tabs = listOf(
        MemberRoute.Home,
        MemberRoute.Contribute,
        MemberRoute.History,
        MemberRoute.Notifications,
        MemberRoute.Profile
    )
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateToTab: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                RoyalTopBar(subtitle = "PRIVATE TREASURY") {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PureWhite.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = state.user?.memberId ?: "MEMBER",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        if (tab == MemberRoute.Notifications && state.unreadNotificationCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = ErrorRed, contentColor = PureWhite) {
                                                        Text("${state.unreadNotificationCount}")
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = RoyalBluePrimary,
                                        selectedTextColor = RoyalBluePrimary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        Spacer(modifier = Modifier.height(8.dp))
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    if (tab == MemberRoute.Notifications && state.unreadNotificationCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = ErrorRed, contentColor = PureWhite) {
                                                    Text("${state.unreadNotificationCount}")
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = RoyalBluePrimary,
                                    selectedTextColor = RoyalBluePrimary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    NavHost(
                        navController = navController,
                        startDestination = MemberRoute.Home.route,
                        enterTransition = { fadeIn(animationSpec = tween(200)) },
                        exitTransition = { fadeOut(animationSpec = tween(150)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                        popExitTransition = { fadeOut(animationSpec = tween(150)) }
                    ) {
                        composable(MemberRoute.Home.route) {
                            MemberHomeTab(
                                state = state,
                                preferences = preferences,
                                isBusy = isBusy,
                                onToggleHideBalance = { viewModel.toggleHideBalance(!preferences.hideBalance) },
                                onContinueToContribute = { navigateToTab(MemberRoute.Contribute.route) },
                                onNavigateToHistory = { navigateToTab(MemberRoute.History.route) },
                                onSubmitWithdrawal = viewModel::submitWithdrawalRequest
                            )
                        }
                        composable(MemberRoute.Contribute.route) {
                            MemberContributeTab(
                                state = state,
                                isBusy = isBusy,
                                onShowMessage = viewModel::showMessage,
                                onSubmitPayment = { progId, amountNaira, ref, date, bank, uri, onDone ->
                                    viewModel.submitManualPayment(progId, amountNaira, ref, date, bank, uri) {
                                        onDone()
                                        navigateToTab(MemberRoute.History.route)
                                    }
                                }
                            )
                        }
                        composable(MemberRoute.History.route) {
                            MemberHistoryTab(state = state)
                        }
                        composable(MemberRoute.Notifications.route) {
                            MemberNotificationsTab(
                                state = state,
                                onMarkRead = viewModel::markNotificationRead,
                                onMarkAllRead = viewModel::markAllNotificationsRead
                            )
                        }
                        composable(MemberRoute.Profile.route) {
                            val context = LocalContext.current
                            MemberProfileTab(
                                state = state,
                                preferences = preferences,
                                onUpdateProfile = viewModel::updateProfile,
                                onChangePassword = viewModel::changePassword,
                                onToggleHideBalance = viewModel::toggleHideBalance,
                                onUpdateNotificationPrefs = viewModel::updateNotificationPrefs,
                                onLogout = { viewModel.logout(context) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminShell(
    state: AdminDashboardState,
    securityState: AdminSecurityState,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    viewModel: RoyalMoneyViewModel
) {
    val navController = rememberNavController()
    var showSecurityDialog by remember { mutableStateOf(false) }
    val tabs = listOf(
        AdminRoute.Overview,
        AdminRoute.Verify,
        AdminRoute.Banks,
        AdminRoute.Members,
        AdminRoute.Reports
    )
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateToTab: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                RoyalTopBar(subtitle = if (securityState.isCleared) "ADMIN CONSOLE" else "SECURITY GATE") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (securityState.isCleared) SuccessGreen.copy(alpha = 0.28f) else ErrorRed.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (securityState.isCleared) Icons.Filled.Shield else Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (securityState.isCleared) "CLEARED" else "LOCKED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (securityState.isCleared) {
                            IconButton(
                                onClick = { showSecurityDialog = true },
                                modifier = Modifier.testTag("admin_security_console_button")
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = "Security Console", tint = PureWhite)
                            }
                        }
                        val context = LocalContext.current
                        IconButton(onClick = { viewModel.logout(context) }, modifier = Modifier.testTag("admin_logout_button")) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out", tint = PureWhite)
                        }
                    }
                }
            },
            bottomBar = {
                if (securityState.isCleared && !useRail) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        val totalVerifyPending = state.pendingPaymentsCount + state.pendingWithdrawalsCount
                                        if (tab == AdminRoute.Verify && totalVerifyPending > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = ErrorRed, contentColor = PureWhite) {
                                                        Text("$totalVerifyPending")
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = RoyalBluePrimary,
                                        selectedTextColor = RoyalBluePrimary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (!securityState.isCleared) {
                val gateContext = LocalContext.current
                LaunchedEffect(state.admin?.id) {
                    viewModel.restoreFirebaseAdminVaultIfReady()
                }
                AdminSecurityGateScreen(
                    adminEmail = state.admin?.email ?: "abdulwarithsalako@gmail.com",
                    securityState = securityState,
                    isBusy = isBusy,
                    onConnectFirebase = { viewModel.connectFirebaseSecurity(gateContext) },
                    onConnectBackend = viewModel::connectAdminSecurityBackend,
                    onRefreshMasterPassword = viewModel::refreshLiveMasterPassword,
                    onRotateMasterPassword = viewModel::rotateLiveMasterPassword,
                    onVerifyMasterPassword = viewModel::verifyMasterPassword,
                    onShowMessage = viewModel::showMessage,
                    modifier = Modifier.padding(innerPadding)
                )
            } else {
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            Spacer(modifier = Modifier.height(8.dp))
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        val totalVerifyPending = state.pendingPaymentsCount + state.pendingWithdrawalsCount
                                        if (tab == AdminRoute.Verify && totalVerifyPending > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = ErrorRed, contentColor = PureWhite) {
                                                        Text("$totalVerifyPending")
                                                    }
                                                }
                                            ) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = RoyalBluePrimary,
                                        selectedTextColor = RoyalBluePrimary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        NavHost(
                            navController = navController,
                            startDestination = AdminRoute.Overview.route,
                            enterTransition = { fadeIn(animationSpec = tween(200)) },
                            exitTransition = { fadeOut(animationSpec = tween(150)) },
                            popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                            popExitTransition = { fadeOut(animationSpec = tween(150)) }
                        ) {
                            composable(AdminRoute.Overview.route) {
                                AdminOverviewTab(
                                    state = state,
                                    onNavigateToVerify = { navigateToTab(AdminRoute.Verify.route) }
                                )
                            }
                            composable(AdminRoute.Verify.route) {
                                AdminVerifyTab(
                                    state = state,
                                    isBusy = isBusy,
                                    onVerifyPayment = viewModel::verifyPayment,
                                    onVerifyWithdrawal = viewModel::verifyWithdrawal
                                )
                            }
                            composable(AdminRoute.Banks.route) {
                                AdminBanksTab(
                                    state = state,
                                    onSaveBankAccount = viewModel::saveBankAccount,
                                    onToggleBankActive = viewModel::toggleBankAccountActive
                                )
                            }
                            composable(AdminRoute.Members.route) {
                                AdminMembersTab(
                                    state = state,
                                    observeMemberHistory = viewModel::observeMemberHistoryForAdmin,
                                    onRegisterMember = viewModel::adminRegisterMember,
                                    onUpdateMemberStatus = viewModel::updateMemberStatus
                                )
                            }
                            composable(AdminRoute.Reports.route) {
                                AdminReportsTab(
                                    state = state,
                                    onExportCsv = viewModel::exportCsv,
                                    onExportPdf = viewModel::exportPdf,
                                    onTriggerBackup = viewModel::triggerBackupNow,
                                    onVerifyBackup = viewModel::verifyLatestBackup,
                                    onExportBackup = viewModel::exportLatestBackup
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSecurityDialog) {
        AdminSecurityConsoleDialog(
            securityState = securityState,
            isBusy = isBusy,
            onDismiss = { showSecurityDialog = false },
            onRotateNow = viewModel::rotateLiveMasterPassword,
            onRefreshEvents = viewModel::refreshSecurityAuditEvents,
            onLockClearance = viewModel::lockAdminSecurityClearance
        )
    }
}
