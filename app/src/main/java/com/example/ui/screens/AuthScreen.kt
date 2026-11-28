package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.Formatters
import com.example.domain.StreakCalculator
import com.example.ui.components.RoyalBlueButton
import com.example.ui.components.RoyalFadeSlideIn
import com.example.ui.components.RoyalSegmentedControl
import com.example.ui.theme.IceBlueHighlight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalNavyDeep
import com.example.ui.theme.RoyalSapphire

@Composable
fun RoyalSplashScreen(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "splashHalo")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalBluePrimary, RoyalNavyDeep)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.44f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IceBlueHighlight.copy(alpha = 0.22f), Color.Transparent),
                    center = c,
                    radius = 180.dp.toPx() * pulse
                ),
                radius = 180.dp.toPx() * pulse,
                center = c
            )
            drawCircle(
                color = PureWhite.copy(alpha = 0.18f),
                radius = 74.dp.toPx() * pulse,
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_precious_logo),
                contentDescription = "PRECIOUSMONEY logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(108.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, Brush.linearGradient(listOf(PureWhite, IceBlueHighlight)), CircleShape)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "PRECIOUSMONEY",
                style = MaterialTheme.typography.displayLarge,
                color = PureWhite
            )
            Text(
                text = stringResource(R.string.brand_tagline),
                style = MaterialTheme.typography.titleMedium,
                color = IceBlueHighlight
            )
            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .widthIn(max = 160.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50)),
                color = PureWhite,
                trackColor = PureWhite.copy(alpha = 0.22f)
            )
        }
    }
}

@Composable
fun AuthScreen(
    initialIdentifier: String,
    initialRememberMe: Boolean,
    isBusy: Boolean,
    resetCodeBanner: String?,
    onLogin: (identifier: String, credential: String, rememberMe: Boolean) -> Unit,
    onRegister: (
        fullName: String,
        phone: String,
        desiredAmountNaira: String,
        payoutBankName: String,
        payoutAccountName: String,
        payoutAccountNumber: String,
        pin: String,
        optionalEmail: String
    ) -> Unit,
    onRequestReset: (identifier: String, onReady: () -> Unit) -> Unit,
    onConfirmReset: (identifier: String, code: String, newPin: String, confirmPin: String, onDone: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var isRegisterMode by rememberSaveable { mutableStateOf(false) }

    // Sign In fields
    var loginIdentifier by rememberSaveable(initialIdentifier) { mutableStateOf(initialIdentifier) }
    var loginCredential by rememberSaveable { mutableStateOf("") }
    var loginPinVisible by rememberSaveable { mutableStateOf(false) }
    var rememberMe by rememberSaveable(initialRememberMe) { mutableStateOf(initialRememberMe) }

    // Sign Up fields
    var fullName by rememberSaveable { mutableStateOf("") }
    var registerPhone by rememberSaveable { mutableStateOf("") }
    var registerDesiredAmount by rememberSaveable { mutableStateOf("") }
    var registerPayoutBank by rememberSaveable { mutableStateOf("") }
    var registerPayoutAccountName by rememberSaveable { mutableStateOf("") }
    var hasEditedPayoutAccountName by rememberSaveable { mutableStateOf(false) }
    var registerPayoutAccountNumber by rememberSaveable { mutableStateOf("") }
    var registerPin by rememberSaveable { mutableStateOf("") }
    var registerPinVisible by rememberSaveable { mutableStateOf(false) }
    var optionalEmail by rememberSaveable { mutableStateOf("") }

    var showForgotDialog by rememberSaveable { mutableStateOf(false) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val fieldShape = RoundedCornerShape(16.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = RoyalBluePrimary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = RoyalBluePrimary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedLeadingIconColor = RoyalBluePrimary,
        unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedTrailingIconColor = RoyalBluePrimary,
        unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = RoyalBluePrimary
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Premium Navy-Blue & White Header Backdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 190.dp, max = 224.dp)
                .background(RoyalNavyDeep),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_blue_vault_hero_1795204621702),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                alpha = 0.25f
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                RoyalBluePrimary.copy(alpha = 0.82f),
                                RoyalNavyDeep.copy(alpha = 0.96f)
                            )
                        )
                    )
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_precious_logo),
                    contentDescription = "PRECIOUSMONEY emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .border(2.dp, PureWhite.copy(alpha = 0.9f), CircleShape)
                )
                Text(
                    text = "PRECIOUSMONEY",
                    style = MaterialTheme.typography.headlineLarge,
                    color = PureWhite
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PureWhite.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = stringResource(R.string.brand_tagline),
                        style = MaterialTheme.typography.labelMedium,
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        // Clean Navy-Bordered White Auth Card
        RoyalFadeSlideIn(delayMillis = 50) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .padding(horizontal = 18.dp)
                    .offset(y = (-24).dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = tween(durationMillis = 220))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        RoyalSegmentedControl(
                            options = listOf("Sign In", "Sign Up"),
                            selectedIndex = if (isRegisterMode) 1 else 0,
                            onSelect = { isRegisterMode = it == 1 },
                            testTags = listOf("auth_mode_login", "auth_mode_register")
                        )

                        AnimatedContent(
                            targetState = isRegisterMode,
                            transitionSpec = {
                                (fadeIn(tween(200)) + slideInVertically(tween(200)) { 14 }) togetherWith
                                    fadeOut(tween(140))
                            },
                            label = "signInSignUpSwitch"
                        ) { registerMode ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (!registerMode) {
                                    // SIGN IN PAGE
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Welcome Back",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBluePrimary
                                        )
                                        Text(
                                            text = "Sign in using your phone number and PIN",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    OutlinedTextField(
                                        value = loginIdentifier,
                                        onValueChange = { loginIdentifier = it },
                                        label = { Text("Phone Number or Email") },
                                        placeholder = { Text("e.g. 08012345678") },
                                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_email_input")
                                    )

                                    OutlinedTextField(
                                        value = loginCredential,
                                        onValueChange = { loginCredential = it },
                                        label = { Text("PIN") },
                                        placeholder = { Text("Enter 4–6 digit PIN") },
                                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { loginPinVisible = !loginPinVisible },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("auth_password_visibility_toggle")
                                            ) {
                                                Icon(
                                                    imageVector = if (loginPinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = if (loginPinVisible) "Hide PIN" else "Show PIN"
                                                )
                                            }
                                        },
                                        visualTransformation = if (loginPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                keyboardController?.hide()
                                                if (!isBusy) onLogin(loginIdentifier, loginCredential, rememberMe)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_password_input")
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = rememberMe,
                                                onCheckedChange = { rememberMe = it },
                                                colors = CheckboxDefaults.colors(checkedColor = RoyalBluePrimary)
                                            )
                                            Text(
                                                text = "Remember me",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        TextButton(
                                            onClick = { showForgotDialog = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("forgot_password_button")
                                        ) {
                                            Text(
                                                text = "Forgot PIN?",
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    if (isBusy) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = RoyalBluePrimary)
                                        }
                                    } else {
                                        RoyalBlueButton(
                                            text = "Sign In",
                                            onClick = {
                                                keyboardController?.hide()
                                                onLogin(loginIdentifier, loginCredential, rememberMe)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_submit_button")
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "New member?",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { isRegisterMode = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("switch_to_signup_link")
                                        ) {
                                            Text(
                                                text = "Create Account",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                } else {
                                    // SIGN UP PAGE
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Create Account",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = RoyalBluePrimary
                                        )
                                        Text(
                                            text = "Register quickly with your phone number and PIN",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    OutlinedTextField(
                                        value = fullName,
                                        onValueChange = { updated ->
                                            fullName = updated
                                            if (!hasEditedPayoutAccountName) {
                                                registerPayoutAccountName = updated
                                            }
                                        },
                                        label = { Text("Full Name") },
                                        placeholder = { Text("Enter your full name") },
                                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = KeyboardCapitalization.Words,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_fullname_input")
                                    )

                                    OutlinedTextField(
                                        value = registerPhone,
                                        onValueChange = { registerPhone = it },
                                        label = { Text("Phone Number") },
                                        placeholder = { Text("e.g. 08012345678") },
                                        leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_phone_input")
                                    )

                                    val parsedDesiredKobo = Formatters.parseNairaToKobo(registerDesiredAmount)
                                    val isAmountInvalid = registerDesiredAmount.isNotBlank() &&
                                        !Formatters.isValidDesiredAmountKobo(parsedDesiredKobo)

                                    OutlinedTextField(
                                        value = registerDesiredAmount,
                                        onValueChange = { input ->
                                            val filtered = input.filter { it.isDigit() || it == '.' }
                                            if (filtered.count { it == '.' } <= 1) {
                                                registerDesiredAmount = filtered
                                            }
                                        },
                                        label = { Text("Desired Daily Amount (Min ₦1,000)") },
                                        placeholder = { Text("e.g. 1000") },
                                        prefix = {
                                            Text(
                                                "₦ ",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Filled.Payments, contentDescription = null) },
                                        isError = isAmountInvalid,
                                        supportingText = {
                                            val text = when {
                                                isAmountInvalid -> "Minimum daily contribution is ₦1,000"
                                                parsedDesiredKobo != null ->
                                                    "${StreakCalculator.MAX_STREAK_DAYS}-day streak goal: ${Formatters.formatKoboCompact(parsedDesiredKobo * StreakCalculator.MAX_STREAK_DAYS)}"
                                                else -> "Choose your daily savings amount (₦1,000 minimum)"
                                            }
                                            Text(text)
                                        },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_desired_amount_input")
                                    )

                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(listOf("1000", "2000", "5000", "10000")) { preset ->
                                            val isSelected = registerDesiredAmount.trim() == preset
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { registerDesiredAmount = preset },
                                                label = {
                                                    val num = preset.toLong()
                                                    Text(
                                                        "₦${String.format(java.util.Locale.US, "%,d", num)}",
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("register_amount_preset_$preset"),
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

                                    // End-of-Month Withdrawal Account Details Section
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AccountBalance,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "End-of-Month Withdrawal Account",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = "Bank details for your month-end payout disbursements",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            OutlinedTextField(
                                                value = registerPayoutBank,
                                                onValueChange = { registerPayoutBank = it },
                                                label = { Text("Bank Name") },
                                                placeholder = { Text("e.g. GTBank / Access Bank") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.AccountBalance, contentDescription = null)
                                                },
                                                singleLine = true,
                                                shape = fieldShape,
                                                colors = fieldColors,
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = KeyboardCapitalization.Words,
                                                    imeAction = ImeAction.Next
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("register_payout_bank_input")
                                            )

                                            OutlinedTextField(
                                                value = registerPayoutAccountName,
                                                onValueChange = {
                                                    hasEditedPayoutAccountName = true
                                                    registerPayoutAccountName = it
                                                },
                                                label = { Text("Account Holder Name") },
                                                placeholder = { Text("Name on your bank account") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.Badge, contentDescription = null)
                                                },
                                                singleLine = true,
                                                shape = fieldShape,
                                                colors = fieldColors,
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = KeyboardCapitalization.Words,
                                                    imeAction = ImeAction.Next
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("register_payout_account_name_input")
                                            )

                                            val isPayoutNumInvalid = registerPayoutAccountNumber.isNotBlank() &&
                                                !Formatters.isValidBankAccountNumber(registerPayoutAccountNumber)

                                            OutlinedTextField(
                                                value = registerPayoutAccountNumber,
                                                onValueChange = { input ->
                                                    registerPayoutAccountNumber = input.filter { it.isDigit() }.take(12)
                                                },
                                                label = { Text("Account Number") },
                                                placeholder = { Text("10-digit NUBAN") },
                                                leadingIcon = {
                                                    Icon(Icons.Filled.CreditCard, contentDescription = null)
                                                },
                                                isError = isPayoutNumInvalid,
                                                supportingText = {
                                                    Text(
                                                        if (isPayoutNumInvalid) {
                                                            "Enter 6 to 12 numeric digits (10-digit NUBAN)"
                                                        } else {
                                                            "10-digit NUBAN used for month-end withdrawals"
                                                        }
                                                    )
                                                },
                                                singleLine = true,
                                                shape = fieldShape,
                                                colors = fieldColors,
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Number,
                                                    imeAction = ImeAction.Next
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("register_payout_account_number_input")
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = registerPin,
                                        onValueChange = { next ->
                                            if (next.length <= 6 && next.all { it.isDigit() }) {
                                                registerPin = next
                                            }
                                        },
                                        label = { Text("Create PIN (4–6 digits)") },
                                        placeholder = { Text("Enter 4 to 6 numeric digits") },
                                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { registerPinVisible = !registerPinVisible },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("register_pin_visibility_toggle")
                                            ) {
                                                Icon(
                                                    imageVector = if (registerPinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = if (registerPinVisible) "Hide PIN" else "Show PIN"
                                                )
                                            }
                                        },
                                        visualTransformation = if (registerPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.NumberPassword,
                                            imeAction = ImeAction.Next
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_pin_input")
                                    )

                                    OutlinedTextField(
                                        value = optionalEmail,
                                        onValueChange = { optionalEmail = it },
                                        label = { Text("Email Address (Optional)") },
                                        placeholder = { Text("name@example.com") },
                                        supportingText = {
                                            Text("Optional — leave blank to sign up with phone only")
                                        },
                                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Email,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = {
                                                keyboardController?.hide()
                                                if (!isBusy) {
                                                    onRegister(
                                                        fullName,
                                                        registerPhone,
                                                        registerDesiredAmount,
                                                        registerPayoutBank,
                                                        registerPayoutAccountName,
                                                        registerPayoutAccountNumber,
                                                        registerPin,
                                                        optionalEmail
                                                    )
                                                }
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_email_input")
                                    )

                                    if (isBusy) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(color = RoyalBluePrimary)
                                        }
                                    } else {
                                        RoyalBlueButton(
                                            text = "Create Account",
                                            onClick = {
                                                keyboardController?.hide()
                                                onRegister(
                                                    fullName,
                                                    registerPhone,
                                                    registerDesiredAmount,
                                                    registerPayoutBank,
                                                    registerPayoutAccountName,
                                                    registerPayoutAccountNumber,
                                                    registerPin,
                                                    optionalEmail
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_submit_button")
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Already have an account?",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { isRegisterMode = false },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("switch_to_signin_link")
                                        ) {
                                            Text(
                                                text = "Sign In",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Clean Navy & White Security Pill
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Encrypted PIN protection & Firebase treasury sync",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showForgotDialog) {
        ForgotPinDialog(
            initialIdentifier = loginIdentifier,
            resetCodeBanner = resetCodeBanner,
            isBusy = isBusy,
            onDismiss = { showForgotDialog = false },
            onRequestReset = onRequestReset,
            onConfirmReset = onConfirmReset
        )
    }
}

@Composable
private fun ForgotPinDialog(
    initialIdentifier: String,
    resetCodeBanner: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onRequestReset: (identifier: String, onReady: () -> Unit) -> Unit,
    onConfirmReset: (identifier: String, code: String, newPin: String, confirmPin: String, onDone: () -> Unit) -> Unit
) {
    var identifier by rememberSaveable { mutableStateOf(initialIdentifier) }
    var codeRequested by rememberSaveable { mutableStateOf(false) }
    var resetCode by rememberSaveable { mutableStateOf("") }
    var newPin by rememberSaveable { mutableStateOf("") }
    var confirmPin by rememberSaveable { mutableStateOf("") }
    var newPinVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPinVisible by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Filled.LockReset,
                    contentDescription = "Reset PIN",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp).size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Reset Your PIN",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = RoyalBluePrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (!codeRequested) {
                        "Enter your registered phone number or email address to generate a 6-digit reset code."
                    } else {
                        "Enter the 6-digit verification code and choose your new 4–6 digit PIN."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("Registered Phone or Email") },
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgot_identifier_input")
                )

                if (!codeRequested) {
                    Button(
                        onClick = { onRequestReset(identifier) { codeRequested = true } },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBluePrimary,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("forgot_request_code_button")
                    ) {
                        Text("Send Reset Code", fontWeight = FontWeight.Bold)
                    }
                } else {
                    resetCodeBanner?.let { code ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RoyalNavyDeep,
                            border = BorderStroke(1.dp, IceBlueHighlight.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "VERIFICATION CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IceBlueHighlight
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = PureWhite
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = resetCode,
                        onValueChange = { next ->
                            if (next.length <= 6 && next.all { it.isDigit() }) resetCode = next
                        },
                        label = { Text("6-Digit Code") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_code_input")
                    )

                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { next ->
                            if (next.length <= 6 && next.all { it.isDigit() }) newPin = next
                        },
                        label = { Text("New PIN (4–6 digits)") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { newPinVisible = !newPinVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (newPinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (newPinVisible) "Hide new PIN" else "Show new PIN"
                                )
                            }
                        },
                        visualTransformation = if (newPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_new_pin_input")
                    )

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { next ->
                            if (next.length <= 6 && next.all { it.isDigit() }) confirmPin = next
                        },
                        label = { Text("Confirm New PIN") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { confirmPinVisible = !confirmPinVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (confirmPinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (confirmPinVisible) "Hide confirm PIN" else "Show confirm PIN"
                                )
                            }
                        },
                        visualTransformation = if (confirmPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_confirm_pin_input")
                    )
                }
            }
        },
        confirmButton = {
            if (codeRequested) {
                Button(
                    onClick = { onConfirmReset(identifier, resetCode, newPin, confirmPin) { onDismiss() } },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalBluePrimary,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("forgot_confirm_reset_button")
                ) {
                    Text("Update PIN", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Close")
            }
        }
    )
}
