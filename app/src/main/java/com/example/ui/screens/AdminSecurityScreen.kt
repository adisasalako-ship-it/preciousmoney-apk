package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.local.SecurityEventEntity
import com.example.domain.Formatters
import com.example.security.RemoteSecurityEvent
import com.example.ui.AdminSecurityState
import com.example.ui.components.RoyalBlueButton
import com.example.ui.theme.DarkNavyText
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedSoftBg
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IceBlueHighlight
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalBlueSoft
import com.example.ui.theme.RoyalNavyDeep
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateText
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenSoftBg
import com.example.ui.theme.WarningAmberSoftBg
import com.example.ui.theme.WarningAmberText

@Composable
fun AdminSecurityGateScreen(
    adminEmail: String,
    securityState: AdminSecurityState,
    isBusy: Boolean,
    onConnectFirebase: () -> Unit,
    onConnectBackend: (String, String) -> Unit,
    onRefreshMasterPassword: () -> Unit,
    onRotateMasterPassword: () -> Unit,
    onVerifyMasterPassword: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var backendIdentifier by rememberSaveable(adminEmail) {
        mutableStateOf(adminEmail.ifBlank { "abdulwarithsalako@gmail.com" })
    }
    var backendSecret by rememberSaveable { mutableStateOf("") }
    var showBackendSecret by rememberSaveable { mutableStateOf(false) }
    var showLegacyHttps by rememberSaveable { mutableStateOf(!securityState.isFirebaseSecurityBacked) }

    var candidateInput by rememberSaveable { mutableStateOf("") }
    var showCandidate by rememberSaveable { mutableStateOf(false) }
    var showLiveMasterPlaintext by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        val wideLayout = maxWidth >= 720.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (wideLayout) 1080.dp else 560.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Security Hero Header
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = RoyalBluePrimary),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(RoyalBluePrimary, RoyalNavyDeep)))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PureWhite.copy(alpha = 0.14f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = "Master Security Gate",
                                tint = PureWhite,
                                modifier = Modifier.padding(10.dp).size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Firebase Security Vault",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "100-Character Cryptographic Rotation • Every 10s",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceBlueHighlight
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PureWhite.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Https, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                                Text("FIREBASE", style = MaterialTheme.typography.labelSmall, color = PureWhite, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        text = "Administrative dashboards, approvals, treasury accounts, and exports require active Firebase Zero-Trust clearance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceBlueHighlight
                    )
                }
            }

            if (wideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        BackendConnectionCard(
                            securityState = securityState,
                            backendIdentifier = backendIdentifier,
                            onIdentifierChange = { backendIdentifier = it },
                            backendSecret = backendSecret,
                            onSecretChange = { backendSecret = it },
                            showSecret = showBackendSecret,
                            onToggleShowSecret = { showBackendSecret = !showBackendSecret },
                            showLegacyHttps = showLegacyHttps,
                            onToggleLegacyHttps = { showLegacyHttps = !showLegacyHttps },
                            isBusy = isBusy,
                            onConnectFirebase = onConnectFirebase,
                            onConnect = { onConnectBackend(backendIdentifier, backendSecret) },
                            onRefreshMasterPassword = onRefreshMasterPassword,
                            onRotateMasterPassword = onRotateMasterPassword,
                            showLivePlaintext = showLiveMasterPlaintext,
                            onToggleLivePlaintext = { showLiveMasterPlaintext = !showLiveMasterPlaintext },
                            onCopyPassword = { pwd ->
                                copyToClipboard(context, pwd)
                                onShowMessage("Copied 100-character master password (expires in ${securityState.passwordRemainingSeconds}s).")
                            }
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        MasterVerificationCard(
                            securityState = securityState,
                            candidateInput = candidateInput,
                            onCandidateChange = { candidateInput = it },
                            showCandidate = showCandidate,
                            onToggleShowCandidate = { showCandidate = !showCandidate },
                            isBusy = isBusy,
                            onVerify = { onVerifyMasterPassword(candidateInput) }
                        )
                        RecentLocalEventsCard(events = securityState.localEvents.take(5))
                    }
                }
            } else {
                BackendConnectionCard(
                    securityState = securityState,
                    backendIdentifier = backendIdentifier,
                    onIdentifierChange = { backendIdentifier = it },
                    backendSecret = backendSecret,
                    onSecretChange = { backendSecret = it },
                    showSecret = showBackendSecret,
                    onToggleShowSecret = { showBackendSecret = !showBackendSecret },
                    showLegacyHttps = showLegacyHttps,
                    onToggleLegacyHttps = { showLegacyHttps = !showLegacyHttps },
                    isBusy = isBusy,
                    onConnectFirebase = onConnectFirebase,
                    onConnect = { onConnectBackend(backendIdentifier, backendSecret) },
                    onRefreshMasterPassword = onRefreshMasterPassword,
                    onRotateMasterPassword = onRotateMasterPassword,
                    showLivePlaintext = showLiveMasterPlaintext,
                    onToggleLivePlaintext = { showLiveMasterPlaintext = !showLiveMasterPlaintext },
                    onCopyPassword = { pwd ->
                        copyToClipboard(context, pwd)
                        onShowMessage("Copied 100-character master password (expires in ${securityState.passwordRemainingSeconds}s).")
                    }
                )
                MasterVerificationCard(
                    securityState = securityState,
                    candidateInput = candidateInput,
                    onCandidateChange = { candidateInput = it },
                    showCandidate = showCandidate,
                    onToggleShowCandidate = { showCandidate = !showCandidate },
                    isBusy = isBusy,
                    onVerify = { onVerifyMasterPassword(candidateInput) }
                )
                if (securityState.localEvents.isNotEmpty()) {
                    RecentLocalEventsCard(events = securityState.localEvents.take(4))
                }
            }
        }
    }
}

@Composable
private fun BackendConnectionCard(
    securityState: AdminSecurityState,
    backendIdentifier: String,
    onIdentifierChange: (String) -> Unit,
    backendSecret: String,
    onSecretChange: (String) -> Unit,
    showSecret: Boolean,
    onToggleShowSecret: () -> Unit,
    showLegacyHttps: Boolean,
    onToggleLegacyHttps: () -> Unit,
    isBusy: Boolean,
    onConnectFirebase: () -> Unit,
    onConnect: () -> Unit,
    onRefreshMasterPassword: () -> Unit,
    onRotateMasterPassword: () -> Unit,
    showLivePlaintext: Boolean,
    onToggleLivePlaintext: () -> Unit,
    onCopyPassword: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, HairlineBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (securityState.backendConnected) "Live 100-Character Master Password" else "1. Authenticate Firebase Security",
                    style = MaterialTheme.typography.titleMedium,
                    color = DarkNavyText,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (securityState.backendConnected) SuccessGreenSoftBg else RoyalBlueSoft
                ) {
                    Text(
                        text = if (securityState.backendConnected) "CONNECTED" else "ZERO-TRUST",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (securityState.backendConnected) SuccessGreen else RoyalBluePrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = if (securityState.isFirebaseSecurityBacked) {
                    "Firebase Project: gen-lang-client-0730921923 • Firestore Security Rules"
                } else {
                    "Endpoint: ${BuildConfig.ROYALMONEY_API_BASE_URL}"
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = SlateText
            )

            if (!securityState.backendConnected) {
                if (securityState.isFirebaseSecurityBacked) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalBlueSoft,
                        border = BorderStroke(1.dp, RoyalBlueAccent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sign in with an authorized Google Admin account to mint and validate single-use 100-character 10-second passwords on Cloud Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkNavyText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    RoyalBlueButton(
                        text = "Sign in with Google (Firebase Vault)",
                        leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = !isBusy,
                        onClick = onConnectFirebase,
                        modifier = Modifier.testTag("security_firebase_google_button")
                    )
                    TextButton(
                        onClick = onToggleLegacyHttps,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(if (showLegacyHttps) "Hide Legacy HTTPS Login" else "Use Legacy HTTPS Server Login")
                    }
                }
                if (!securityState.isFirebaseSecurityBacked || showLegacyHttps) {
                    OutlinedTextField(
                        value = backendIdentifier,
                        onValueChange = onIdentifierChange,
                        label = { Text("Administrator Email or Phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("security_backend_identifier_input")
                    )
                    OutlinedTextField(
                        value = backendSecret,
                        onValueChange = onSecretChange,
                        label = { Text("Backend Server Password") },
                        singleLine = true,
                        visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(
                                onClick = onToggleShowSecret,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showSecret) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("security_backend_password_input")
                    )
                    RoyalBlueButton(
                        text = "Connect Over HTTPS",
                        leadingIcon = { Icon(Icons.Filled.Https, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = !isBusy,
                        onClick = onConnect,
                        modifier = Modifier.testTag("security_connect_button")
                    )
                }
            } else {
                val activePwd = securityState.liveMasterPassword
                val remSec = securityState.passwordRemainingSeconds
                val progress = if (activePwd != null && activePwd.rotationIntervalSeconds > 0) {
                    (remSec.toFloat() / activePwd.rotationIntervalSeconds.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activePwd != null && remSec > 0) "Expires in ${remSec}s" else "Expired / Rotating",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (remSec <= 3) ErrorRed else RoyalBluePrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${activePwd?.passwordLength ?: 0} chars",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = SlateText
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    color = if (remSec <= 3) ErrorRed else RoyalBluePrimary,
                    trackColor = RoyalBlueSoft,
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateSurfaceVariant,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val displayText = when {
                            activePwd == null || remSec <= 0 -> "Current 100-character slot expired. Tap Fetch Current below."
                            showLivePlaintext -> activePwd.masterPassword
                            else -> "•".repeat(24) + " (Hidden • Tap eye icon or Copy)"
                        }
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = DarkNavyText,
                            modifier = Modifier.testTag("live_master_password_text")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = onToggleLivePlaintext,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (showLivePlaintext) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showLivePlaintext) "Mask master password" else "Reveal master password",
                                    tint = RoyalBluePrimary
                                )
                            }
                            if (activePwd != null && remSec > 0) {
                                TextButton(
                                    onClick = { onCopyPassword(activePwd.masterPassword) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_master_password_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy 100-Char")
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRefreshMasterPassword,
                        enabled = !isBusy && !securityState.isLockedOut,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("fetch_master_password_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fetch Current")
                    }
                    OutlinedButton(
                        onClick = onRotateMasterPassword,
                        enabled = !isBusy && !securityState.isLockedOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBluePrimary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("rotate_master_password_button")
                    ) {
                        Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rotate Now")
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterVerificationCard(
    securityState: AdminSecurityState,
    candidateInput: String,
    onCandidateChange: (String) -> Unit,
    showCandidate: Boolean,
    onToggleShowCandidate: () -> Unit,
    isBusy: Boolean,
    onVerify: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, HairlineBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "2. Verify 100-Character Password",
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavyText,
                fontWeight = FontWeight.Bold
            )

            AnimatedVisibility(visible = securityState.isLockedOut) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorRedSoftBg,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = "Lockout warning", tint = ErrorRed)
                        Text(
                            text = "Verification temporarily blocked (${securityState.lockoutRemainingSeconds}s remaining) due to repeated failed attempts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!securityState.lastError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WarningAmberSoftBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = securityState.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmberText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            OutlinedTextField(
                value = candidateInput,
                onValueChange = onCandidateChange,
                label = { Text("Enter 100-Character Master Password (${candidateInput.length}/100)") },
                visualTransformation = if (showCandidate) VisualTransformation.None else PasswordVisualTransformation(),
                maxLines = 4,
                trailingIcon = {
                    IconButton(
                        onClick = onToggleShowCandidate,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (showCandidate) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showCandidate) "Hide input" else "Show input"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("master_password_verify_input")
            )

            RoyalBlueButton(
                text = if (securityState.isLockedOut) "Locked (${securityState.lockoutRemainingSeconds}s)" else "Verify & Unlock Console",
                leadingIcon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp)) },
                enabled = !isBusy && !securityState.isLockedOut && securityState.backendConnected,
                onClick = onVerify,
                modifier = Modifier.testTag("verify_master_password_button")
            )
        }
    }
}

@Composable
private fun RecentLocalEventsCard(events: List<SecurityEventEntity>) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Recent Security Telemetry",
                style = MaterialTheme.typography.titleSmall,
                color = DarkNavyText,
                fontWeight = FontWeight.Bold
            )
            events.forEach { ev ->
                SecurityEventRow(
                    eventType = ev.eventType,
                    severity = ev.severity,
                    details = ev.details,
                    timestampLabel = Formatters.formatTimestamp(ev.createdAt)
                )
            }
        }
    }
}

@Composable
fun AdminSecurityConsoleDialog(
    securityState: AdminSecurityState,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onRotateNow: () -> Unit,
    onRefreshEvents: () -> Unit,
    onLockClearance: () -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = RoyalBluePrimary)
                        Column {
                            Text(
                                text = "Admin Security Audit & Clearance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = DarkNavyText
                            )
                            Text(
                                text = "Clearance active • ${securityState.clearanceRemainingSeconds}s remaining",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreen
                            )
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Close")
                    }
                }

                HorizontalDivider(color = HairlineBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRotateNow,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rotate Key")
                    }
                    OutlinedButton(
                        onClick = onRefreshEvents,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh Events")
                    }
                }

                securityState.liveMasterPassword?.let { active ->
                    if (securityState.passwordRemainingSeconds > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateSurfaceVariant,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Fresh 100-char key ready (${securityState.passwordRemainingSeconds}s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DarkNavyText
                                )
                                TextButton(onClick = { copyToClipboard(context, active.masterPassword) }) {
                                    Text("Copy")
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onLockClearance()
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                    border = BorderStroke(1.dp, ErrorRed),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lock_admin_clearance_button")
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lock Admin Console Immediately")
                }

                Text(
                    text = "Backend Security Audit Events (${securityState.remoteEvents.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavyText
                )
                if (securityState.remoteEvents.isEmpty()) {
                    Text(
                        text = "No backend events fetched yet. Tap Refresh Events to load live audit log.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateText
                    )
                } else {
                    securityState.remoteEvents.take(12).forEach { ev: RemoteSecurityEvent ->
                        SecurityEventRow(
                            eventType = ev.eventType,
                            severity = ev.severity,
                            details = "${ev.details} (${ev.ipAddress})",
                            timestampLabel = ev.createdAt
                        )
                    }
                }

                if (securityState.localEvents.isNotEmpty()) {
                    Text(
                        text = "Device Security Events (${securityState.localEvents.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DarkNavyText
                    )
                    securityState.localEvents.take(8).forEach { ev ->
                        SecurityEventRow(
                            eventType = ev.eventType,
                            severity = ev.severity,
                            details = ev.details,
                            timestampLabel = Formatters.formatTimestamp(ev.createdAt)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityEventRow(
    eventType: String,
    severity: String,
    details: String,
    timestampLabel: String
) {
    val (bg, fg) = when (severity.uppercase()) {
        "CRITICAL" -> ErrorRedSoftBg to ErrorRed
        "HIGH", "WARNING" -> WarningAmberSoftBg to WarningAmberText
        else -> RoyalBlueSoft to RoyalBlueAccent
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SlateSurfaceVariant,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                    Text(
                        text = "$severity • $eventType",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateText
                )
            }
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = DarkNavyText
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("PRECIOUSMONEY Master Password", text))
}
