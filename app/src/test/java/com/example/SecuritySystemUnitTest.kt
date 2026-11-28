package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.RoyalMoneyDatabase
import com.example.data.local.UserRole
import com.example.data.repository.RoyalMoneyRepository
import com.example.security.AdminClearanceSession
import com.example.security.EmailVerificationGateway
import com.example.security.FirebaseSecurityGateway
import com.example.security.GoogleSignInIdentity
import com.example.security.HttpsMasterSecurityGateway
import com.example.security.MasterSecurityGateway
import com.example.security.RemoteSecurityEvent
import com.example.security.RotatingMasterPasswordState
import com.example.security.SecurityEventsSnapshot
import com.example.security.SecurityVerificationOutcome
import com.example.security.SessionStore
import com.example.ui.RoyalMoneyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class SecuritySystemUnitTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: RoyalMoneyDatabase
    private lateinit var repository: RoyalMoneyRepository
    private lateinit var fakeGateway: FakeMasterSecurityGateway

    private class FakeMasterSecurityGateway : MasterSecurityGateway {
        var currentPassword: String = "A1!b".repeat(25) // exact 100 chars
        var currentRotationId: String = "rot-1"
        var remainingSeconds: Int = 10
        var shouldLockOutNextVerify: Boolean = false
        var shouldFailNextVerify: Boolean = false
        var revokeCalls: Int = 0
        var verifyCalls: Int = 0

        override suspend fun authenticateAdmin(identifier: String, credential: String): Result<String> {
            return Result.success("fake.jwt.bearer")
        }

        override suspend fun fetchMasterPassword(bearerToken: String): Result<RotatingMasterPasswordState> {
            val now = System.currentTimeMillis()
            return Result.success(
                RotatingMasterPasswordState(
                    rotationId = currentRotationId,
                    masterPassword = currentPassword,
                    passwordLength = currentPassword.length,
                    issuedAtMs = now,
                    expiresAtMs = now + remainingSeconds * 1000L,
                    serverNowMs = now,
                    remainingMs = remainingSeconds * 1000L,
                    remainingSeconds = remainingSeconds,
                    rotationIntervalSeconds = 10
                )
            )
        }

        override suspend fun forceRotate(bearerToken: String): Result<RotatingMasterPasswordState> {
            currentRotationId = "rot-2"
            currentPassword = "Z9@x".repeat(25)
            return fetchMasterPassword(bearerToken)
        }

        override suspend fun verifyMasterPassword(
            bearerToken: String,
            candidatePassword: String
        ): SecurityVerificationOutcome {
            verifyCalls++
            if (shouldLockOutNextVerify) {
                shouldLockOutNextVerify = false
                return SecurityVerificationOutcome.LockedOut(
                    message = "Too many failed attempts. Blocked for 300s.",
                    retryAfterSeconds = 300
                )
            }
            if (shouldFailNextVerify || candidatePassword != currentPassword) {
                shouldFailNextVerify = false
                return SecurityVerificationOutcome.Failed(
                    message = "Master password expired or invalid.",
                    code = "EXPIRED_OR_REUSED"
                )
            }
            val now = System.currentTimeMillis()
            return SecurityVerificationOutcome.Verified(
                AdminClearanceSession(
                    clearanceToken = "clearance.jwt.token",
                    rotationId = currentRotationId,
                    issuedAtMs = now,
                    expiresAtMs = now + 900_000L,
                    expiresInSeconds = 900
                )
            )
        }

        override suspend fun checkSessionStatus(
            bearerToken: String,
            clearanceToken: String
        ): Result<AdminClearanceSession?> = Result.success(null)

        override suspend fun revokeSession(bearerToken: String, clearanceToken: String?): Result<Unit> {
            revokeCalls++
            return Result.success(Unit)
        }

        override suspend fun fetchSecurityEvents(
            bearerToken: String,
            clearanceToken: String
        ): Result<SecurityEventsSnapshot> {
            return Result.success(
                SecurityEventsSnapshot(
                    events = listOf(
                        RemoteSecurityEvent(
                            id = 1L,
                            eventType = "ADMIN_SECURITY_CLEARED",
                            severity = "INFO",
                            memberId = "RM-ADMIN-0001",
                            ipAddress = "127.0.0.1",
                            route = "/api/admin/security/verify-master-password",
                            details = "Verified 100-char master password.",
                            createdAt = "2026-11-23T12:00:00Z"
                        )
                    ),
                    activeLockoutsCount = 0
                )
            )
        }
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(RoyalMoneyDatabase.DB_NAME)
        database = RoyalMoneyDatabase.build(context)
        val backupManager = DatabaseBackupManager(context, database)
        val sessionStore = SessionStore(context)
        val noOpEmail = object : EmailVerificationGateway {
            override suspend fun sendVerificationEmail(email: String, password: String, fullName: String) =
                Result.success<String?>(null)
            override suspend fun checkEmailVerified(expectedEmail: String) = Result.success(true)
            override suspend fun resendVerificationEmail(expectedEmail: String) = Result.success(Unit)
            override suspend fun syncVerifiedProfile(memberId: String, fullName: String, emailVerified: Boolean) = Unit
            override suspend fun registerMemberProfileInFirebase(
                email: String?,
                pinOrPassword: String,
                memberId: String,
                fullName: String
            ) = Result.success<String?>(null)
            override suspend fun signOutFirebase() = Unit
        }
        fakeGateway = FakeMasterSecurityGateway()
        repository = RoyalMoneyRepository(
            database = database,
            backupManager = backupManager,
            sessionStore = sessionStore,
            emailVerificationGateway = noOpEmail,
            masterSecurityGateway = fakeGateway
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `HttpsMasterSecurityGateway strictly blocks cleartext HTTP endpoints`() = runBlocking {
        val insecureGateway = HttpsMasterSecurityGateway { "http://api.royalmoney.app" }
        val authRes = insecureGateway.authenticateAdmin("abdulwarithsalako@gmail.com", "123456789")
        assertTrue(authRes.isFailure)
        assertTrue(authRes.exceptionOrNull()?.message?.contains("HTTPS", ignoreCase = true) == true)

        val verifyOutcome = insecureGateway.verifyMasterPassword("token", "A".repeat(100))
        assertTrue(verifyOutcome is SecurityVerificationOutcome.Failed)
        assertTrue((verifyOutcome as SecurityVerificationOutcome.Failed).message.contains("HTTPS", ignoreCase = true))
    }

    @Test
    fun `non-admin member cannot access master security endpoints and incident is logged`() = runBlocking {
        val loginRes = repository.login("member@royalmoney.app", "RoyalMember#2026")
        assertTrue(loginRes.isSuccess)

        val connectAttempt = repository.connectBackendAdminSession("member@royalmoney.app", "RoyalMember#2026")
        assertTrue(connectAttempt.isFailure)
        assertTrue(connectAttempt.exceptionOrNull() is SecurityException)

        val fetchAttempt = repository.fetchLiveMasterPassword("fake.token")
        assertTrue(fetchAttempt.isFailure)
        assertTrue(fetchAttempt.exceptionOrNull() is SecurityException)

        val rotateAttempt = repository.rotateMasterPasswordOnBackend("fake.token")
        assertTrue(rotateAttempt.isFailure)
        assertTrue(rotateAttempt.exceptionOrNull() is SecurityException)

        val firebaseConnectAttempt = repository.connectFirebaseAdminSession(context)
        assertTrue(firebaseConnectAttempt.isFailure)
        assertTrue(firebaseConnectAttempt.exceptionOrNull() is SecurityException)

        val events = repository.observeSecurityEvents().first()
        assertTrue(events.any { it.eventType == "UNAUTHORIZED_MEMBER_SECURITY_ACCESS" && it.severity == "CRITICAL" })
    }

    @Test
    fun `FirebaseSecurityGateway generates unique 100-char cryptographic passwords with full diversity and verifies allowlist`() = runBlocking {
        val pwd1 = FirebaseSecurityGateway.generate100CharMasterPassword()
        val pwd2 = FirebaseSecurityGateway.generate100CharMasterPassword()
        assertEquals(100, pwd1.length)
        assertEquals(100, pwd2.length)
        assertFalse(pwd1 == pwd2)
        assertTrue(pwd1.any { it.isUpperCase() })
        assertTrue(pwd1.any { it.isLowerCase() })
        assertTrue(pwd1.any { it.isDigit() })
        assertTrue(pwd1.any { !it.isLetterOrDigit() })

        val digest1 = FirebaseSecurityGateway.sha256Hex("rot-1:$pwd1")
        assertEquals(64, digest1.length)
        assertTrue(FirebaseSecurityGateway.constantTimeEquals(digest1, FirebaseSecurityGateway.sha256Hex("rot-1:$pwd1")))
        assertFalse(FirebaseSecurityGateway.constantTimeEquals(digest1, FirebaseSecurityGateway.sha256Hex("rot-1:$pwd2")))

        // Admin allowlist requires emailVerified = true
        assertTrue(FirebaseSecurityGateway.isAuthorizedAdminEmail("adisasalako@gmail.com", true))
        assertTrue(FirebaseSecurityGateway.isAuthorizedAdminEmail("abdulwarithsalako@gmail.com", true))
        assertFalse(FirebaseSecurityGateway.isAuthorizedAdminEmail("adisasalako@gmail.com", false))
        assertFalse(FirebaseSecurityGateway.isAuthorizedAdminEmail("attacker@gmail.com", true))

        // Google Sign-In assigns ADMIN only to allowlisted verified admin emails, MEMBER otherwise
        val memberUser = repository.completeGoogleSignIn(
            GoogleSignInIdentity(uid = "g_mem_1", email = "ordinary.member@gmail.com", fullName = "Ordinary Member", emailVerified = true)
        ).getOrThrow()
        assertEquals(UserRole.MEMBER, memberUser.role)

        val adminUser = repository.completeGoogleSignIn(
            GoogleSignInIdentity(uid = "g_adm_1", email = "adisasalako@gmail.com", fullName = "Adisa Salako", emailVerified = true)
        ).getOrThrow()
        assertEquals(UserRole.ADMIN, adminUser.role)
    }

    private suspend fun awaitUiCondition(timeoutMs: Long = 3000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.runCurrent()
            if (predicate()) return
            delay(15L)
        }
        testDispatcher.scheduler.runCurrent()
    }

    @Test
    fun `admin viewmodel gates privileged operations behind 100-char rotating clearance handles expiry lockout and logout`() = runBlocking {
        assertTrue(repository.login("abdulwarithsalako@gmail.com", "123456").isSuccess)
        val vm = RoyalMoneyViewModel(repository)
        val stateCollector = launch { vm.adminSecurityState.collect {} }

        try {
            // 1. Before clearance, admin operations must be blocked and logged
            vm.verifyPayment(submissionId = 1L, approve = true, rejectionReason = null)
            awaitUiCondition {
                database.securityEventDao().observeRecent().first()
                    .any { it.eventType == "UNVERIFIED_ADMIN_ACTION_BLOCKED" }
            }
            assertFalse(vm.adminSecurityState.value.isCleared)
            val blockedMsg = vm.snackbarMessage.value
            assertNotNull(blockedMsg)
            assertTrue(blockedMsg!!.contains("Security clearance required", ignoreCase = true))
            val eventsAfterBlock = database.securityEventDao().observeRecent().first()
            assertTrue(eventsAfterBlock.any { it.eventType == "UNVERIFIED_ADMIN_ACTION_BLOCKED" })

            // 2. Connect to HTTPS backend and fetch live 100-char master password
            vm.connectAdminSecurityBackend("abdulwarithsalako@gmail.com", "123456789")
            awaitUiCondition {
                vm.adminSecurityState.value.backendConnected &&
                    vm.adminSecurityState.value.liveMasterPassword != null
            }

            assertTrue(vm.adminSecurityState.value.backendConnected)
            val livePwd = vm.adminSecurityState.value.liveMasterPassword
            assertNotNull(livePwd)
            assertEquals(100, livePwd!!.masterPassword.length)

            // 3. Sub-second remaining time must NOT prematurely expire password; only expiry <= 0 clears it
            vm.tickSecurityTimers(livePwd.expiresAtMs - 999L)
            testDispatcher.scheduler.runCurrent()
            assertNotNull(vm.adminSecurityState.value.liveMasterPassword)
            assertEquals(1, vm.adminSecurityState.value.passwordRemainingSeconds)

            vm.tickSecurityTimers(livePwd.expiresAtMs)
            testDispatcher.scheduler.runCurrent()
            assertNull(vm.adminSecurityState.value.liveMasterPassword)
            assertEquals(0, vm.adminSecurityState.value.passwordRemainingSeconds)

            // 4. Re-fetch & verify valid 100-char password -> unlocks clearance & wipes password from state
            vm.refreshLiveMasterPassword()
            awaitUiCondition { vm.adminSecurityState.value.liveMasterPassword != null }
            val freshPwd = vm.adminSecurityState.value.liveMasterPassword!!.masterPassword

            vm.verifyMasterPassword(freshPwd)
            awaitUiCondition {
                vm.adminSecurityState.value.isCleared &&
                    vm.adminSecurityState.value.remoteEvents.isNotEmpty()
            }
            assertTrue(vm.adminSecurityState.value.isCleared)
            assertEquals("clearance.jwt.token", vm.adminSecurityState.value.clearanceToken)
            assertNull(vm.adminSecurityState.value.liveMasterPassword)
            assertEquals(1, vm.adminSecurityState.value.remoteEvents.size)

            // 5. Clearance expiration automatically re-locks console
            val clrExp = vm.adminSecurityState.value.clearanceExpiresAtMs
            vm.tickSecurityTimers(clrExp + 1000L)
            testDispatcher.scheduler.runCurrent()
            assertFalse(vm.adminSecurityState.value.isCleared)
            assertNull(vm.adminSecurityState.value.clearanceToken)

            // 6. Lockout triggers temporary block state cleanly
            fakeGateway.shouldLockOutNextVerify = true
            vm.verifyMasterPassword(freshPwd)
            awaitUiCondition { vm.adminSecurityState.value.isLockedOut }
            assertTrue(vm.adminSecurityState.value.isLockedOut)
            assertEquals(300, vm.adminSecurityState.value.lockoutRemainingSeconds)

            // 7. Logout revokes backend clearance session
            vm.logout()
            awaitUiCondition {
                fakeGateway.revokeCalls >= 1 && !vm.adminSecurityState.value.backendConnected
            }
            assertEquals(1, fakeGateway.revokeCalls)
            assertFalse(vm.adminSecurityState.value.backendConnected)
            assertFalse(vm.adminSecurityState.value.isCleared)
        } finally {
            stateCollector.cancel()
        }
    }
}
