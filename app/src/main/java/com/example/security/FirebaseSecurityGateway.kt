package com.example.security

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Firebase Security Gateway powered by Firebase Authentication (Google Sign-In via Credential Manager)
 * and Cloud Firestore Zero-Trust Security Rules.
 *
 * Security Invariants:
 * 1. Only verified allowlisted Google Admin emails (validated both here and by `firestore.rules`)
 *    can mint or consume 100-character rotating master password slots.
 * 2. Plaintext 100-character master passwords NEVER touch Firestore or local disk; Firestore stores
 *    only SHA-256 hex digests in `/admin_security_vault/{adminUid}` alongside server timestamps.
 * 3. Server-side Firestore Rules strictly enforce the 10-second expiry window
 *    (`vaultBefore.issuedAt + duration.value(10, 's') >= request.time`), atomic single-use anti-replay
 *    (`/consumed_rotations/{rotationId}`), lockout enforcement (`/security_lockouts/{adminUid}`),
 *    and immutable security audit logs (`/security_events/{eventId}`).
 */
class FirebaseSecurityGateway(
    private val context: Context,
    private val firestoreDatabaseId: String = context.getString(R.string.firestore_database_id)
) : MasterSecurityGateway {

    companion object {
        const val PASSWORD_LENGTH = 100
        const val ROTATION_INTERVAL_SECONDS = 10
        const val ROTATION_WINDOW_MS = ROTATION_INTERVAL_SECONDS * 1000L
        const val CLEARANCE_TTL_SECONDS = 900
        const val MAX_FAILED_ATTEMPTS = 5
        const val RATE_LIMIT_WINDOW_MS = 60_000L
        const val RATE_LIMIT_MAX_ATTEMPTS = 10

        val AUTHORIZED_ADMIN_EMAILS: Set<String> = setOf(
            "adisasalako@gmail.com",
            "abdulwarithsalako@gmail.com"
        )

        private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
        private const val DIGITS = "23456789"
        private const val SYMBOLS = "!@#$%^&*()-_=+[]{}.,?"
        private const val ALL_CHARS = UPPER + LOWER + DIGITS + SYMBOLS

        private val secureRandom = SecureRandom()

        fun isAuthorizedAdminEmail(email: String?, emailVerified: Boolean): Boolean {
            if (!emailVerified) return false
            val clean = email?.trim()?.lowercase() ?: return false
            return clean in AUTHORIZED_ADMIN_EMAILS
        }

        /**
         * Cryptographically secure 100-character password generator guaranteeing all 4 character classes.
         */
        fun generate100CharMasterPassword(): String {
            val chars = CharArray(PASSWORD_LENGTH)
            chars[0] = UPPER[secureRandom.nextInt(UPPER.length)]
            chars[1] = LOWER[secureRandom.nextInt(LOWER.length)]
            chars[2] = DIGITS[secureRandom.nextInt(DIGITS.length)]
            chars[3] = SYMBOLS[secureRandom.nextInt(SYMBOLS.length)]
            for (i in 4 until PASSWORD_LENGTH) {
                chars[i] = ALL_CHARS[secureRandom.nextInt(ALL_CHARS.length)]
            }
            // Fisher-Yates shuffle with CSPRNG
            for (i in PASSWORD_LENGTH - 1 downTo 1) {
                val j = secureRandom.nextInt(i + 1)
                val tmp = chars[i]
                chars[i] = chars[j]
                chars[j] = tmp
            }
            return String(chars)
        }

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun constantTimeEquals(expectedHex: String, actualHex: String): Boolean {
            val a = expectedHex.toByteArray(Charsets.UTF_8)
            val b = actualHex.toByteArray(Charsets.UTF_8)
            return a.size == b.size && MessageDigest.isEqual(a, b)
        }

        private fun generateSafeId(prefix: String): String {
            val bytes = ByteArray(12)
            secureRandom.nextBytes(bytes)
            val hex = bytes.joinToString("") { "%02x".format(it) }
            return "${prefix}_$hex"
        }
    }

    private data class ActiveVolatileSlot(
        val adminUid: String,
        val rotationId: String,
        val masterPassword: String,
        val passwordDigest: String,
        val issuedAtMs: Long,
        val expiresAtMs: Long
    )

    private val auth: FirebaseAuth by lazy {
        if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
            FirebaseApp.initializeApp(context.applicationContext)
        }
        Firebase.auth
    }

    private val firestore: FirebaseFirestore by lazy {
        if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
            FirebaseApp.initializeApp(context.applicationContext)
        }
        FirebaseFirestore.getInstance(firestoreDatabaseId)
    }

    // Volatile memory ONLY — never persisted to SharedPreferences, Room, or Firestore
    private val activeSlots = ConcurrentHashMap<String, ActiveVolatileSlot>()
    private val verifyTimestampsMs = ConcurrentHashMap<String, MutableList<Long>>()

    override fun isFirebaseBacked(): Boolean = true

    override suspend fun restoreExistingSession(): Result<String?> = withContext(Dispatchers.IO) {
        try {
            val user = auth.currentUser ?: return@withContext Result.success(null)
            runCatching { user.reload().awaitResult() }
            val refreshed = auth.currentUser ?: return@withContext Result.success(null)
            if (!isAuthorizedAdminEmail(refreshed.email, refreshed.isEmailVerified)) {
                return@withContext Result.success(null)
            }
            ensureAdminRecordSynced(refreshed)
            Result.success(refreshed.uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success(null)
        }
    }

    override suspend fun connectWithFirebase(context: Context): Result<String> {
        val current = auth.currentUser
        if (current != null) {
            runCatching { current.reload().awaitResult() }
            val refreshed = auth.currentUser
            if (refreshed != null && isAuthorizedAdminEmail(refreshed.email, refreshed.isEmailVerified)) {
                return withContext(Dispatchers.IO) {
                    runCatching {
                        ensureAdminRecordSynced(refreshed)
                        logSecurityEvent(
                            actorUid = refreshed.uid,
                            memberId = "RM-ADMIN-0001",
                            eventType = "SECURITY_FIREBASE_CONNECTED",
                            severity = "INFO",
                            route = "firebase://admins/${refreshed.uid}",
                            details = "Administrator ${refreshed.email} connected via active Firebase Auth session."
                        )
                        refreshed.uid
                    }
                }
            }
        }

        // Trigger Google Sign-In via Jetpack Credential Manager
        val identityResult = GoogleCredentialAuthHelper.signInWithGoogle(context)
        val identity = identityResult.getOrElse { err ->
            return Result.failure(err)
        }

        val firebaseUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Firebase session unavailable after Google Sign-In."))

        if (!isAuthorizedAdminEmail(identity.email, firebaseUser.isEmailVerified)) {
            withContext(Dispatchers.IO) {
                logSecurityEvent(
                    actorUid = firebaseUser.uid,
                    memberId = identity.email.take(40),
                    eventType = "UNAUTHORIZED_FIREBASE_ADMIN_ACCESS",
                    severity = "CRITICAL",
                    route = "firebase://admins/${firebaseUser.uid}",
                    details = "Blocked non-admin Google account ${identity.email} from Admin Security Vault."
                )
            }
            return Result.failure(
                SecurityException(
                    "Access denied: ${identity.email} is not on the authorized PRECIOUSMONEY Firebase administrator allowlist."
                )
            )
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                ensureAdminRecordSynced(firebaseUser)
                logSecurityEvent(
                    actorUid = firebaseUser.uid,
                    memberId = "RM-ADMIN-0001",
                    eventType = "SECURITY_FIREBASE_CONNECTED",
                    severity = "INFO",
                    route = "firebase://admins/${firebaseUser.uid}",
                    details = "Administrator ${identity.email} authenticated with Google Sign-In for Firebase Security Vault."
                )
                firebaseUser.uid
            }
        }
    }

    override suspend fun authenticateAdmin(identifier: String, credential: String): Result<String> {
        return restoreExistingSession().mapCatching { uid ->
            uid ?: throw IllegalStateException(
                "Sign in with an authorized Google Admin account to connect Firebase Security."
            )
        }
    }

    override suspend fun fetchMasterPassword(bearerToken: String): Result<RotatingMasterPasswordState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = requireAuthorizedFirebaseAdmin(bearerToken)
                val now = System.currentTimeMillis()
                val existing = activeSlots[user.uid]
                if (existing != null && existing.expiresAtMs - now > 1000L) {
                    val remainingMs = (existing.expiresAtMs - now).coerceAtLeast(0L)
                    return@runCatching RotatingMasterPasswordState(
                        rotationId = existing.rotationId,
                        masterPassword = existing.masterPassword,
                        passwordLength = PASSWORD_LENGTH,
                        issuedAtMs = existing.issuedAtMs,
                        expiresAtMs = existing.expiresAtMs,
                        serverNowMs = now,
                        remainingMs = remainingMs,
                        remainingSeconds = kotlin.math.ceil(remainingMs / 1000.0).toInt().coerceAtLeast(1),
                        rotationIntervalSeconds = ROTATION_INTERVAL_SECONDS
                    )
                }
                rotateSlotInFirestore(user)
            }
        }

    override suspend fun forceRotate(bearerToken: String): Result<RotatingMasterPasswordState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = requireAuthorizedFirebaseAdmin(bearerToken)
                activeSlots.remove(user.uid)
                rotateSlotInFirestore(user)
            }
        }

    override suspend fun verifyMasterPassword(
        bearerToken: String,
        candidatePassword: String
    ): SecurityVerificationOutcome = withContext(Dispatchers.IO) {
        val user = try {
            requireAuthorizedFirebaseAdmin(bearerToken)
        } catch (e: Exception) {
            return@withContext SecurityVerificationOutcome.Failed(
                message = e.message ?: "Firebase administrator authentication required.",
                code = "UNAUTHORIZED"
            )
        }

        val uid = user.uid
        val nowMs = System.currentTimeMillis()

        // 1. Rate limiting check
        val retryAfterRate = checkAndRecordRateLimit(uid, nowMs)
        if (retryAfterRate != null) {
            logSecurityEvent(
                actorUid = uid,
                memberId = "RM-ADMIN-0001",
                eventType = "RATE_LIMIT_TRIGGERED",
                severity = "HIGH",
                route = "firebase://admin_clearances/$uid",
                details = "Rate limit triggered on Firebase vault verification (${retryAfterRate}s cooldown)."
            )
            return@withContext SecurityVerificationOutcome.RateLimited(
                message = "Too many verification requests. Slow down and retry in ${retryAfterRate}s.",
                retryAfterSeconds = retryAfterRate
            )
        }

        // 2. Check server lockout document
        val lockoutState = readLockoutState(uid)
        if (lockoutState != null && lockoutState.isLocked && lockoutState.lockedUntilMs > nowMs) {
            val remainingSec = kotlin.math.ceil((lockoutState.lockedUntilMs - nowMs) / 1000.0).toInt().coerceAtLeast(1)
            return@withContext SecurityVerificationOutcome.LockedOut(
                message = "Verification temporarily locked (${remainingSec}s remaining) due to repeated failed attempts.",
                retryAfterSeconds = remainingSec
            )
        }

        // 3. Validate candidate length & active volatile slot
        if (candidatePassword.length != PASSWORD_LENGTH) {
            return@withContext recordFailedVerification(
                uid = uid,
                previousFailures = lockoutState?.failedAttempts ?: 0,
                reason = "Master password must be exactly $PASSWORD_LENGTH characters.",
                code = "INVALID_LENGTH"
            )
        }

        val slot = activeSlots[uid]
        if (slot == null || nowMs > slot.expiresAtMs) {
            activeSlots.remove(uid)
            return@withContext recordFailedVerification(
                uid = uid,
                previousFailures = lockoutState?.failedAttempts ?: 0,
                reason = "Rotating master password expired after 10 seconds. Generate a fresh password.",
                code = "PASSWORD_EXPIRED"
            )
        }

        val candidateDigest = sha256Hex("${slot.rotationId}:$candidatePassword")
        if (!constantTimeEquals(slot.passwordDigest, candidateDigest)) {
            return@withContext recordFailedVerification(
                uid = uid,
                previousFailures = lockoutState?.failedAttempts ?: 0,
                reason = "Invalid 100-character master password.",
                code = "INVALID_MASTER_PASSWORD"
            )
        }

        // 4. Atomic Firestore WriteBatch validated server-side by firestore.rules:
        //    - Confirms vault is ACTIVE and within 10-second issuedAt + 10s window
        //    - Inserts immutable /consumed_rotations/{rotationId} (anti-replay)
        //    - Transitions /admin_security_vault/{uid} -> CONSUMED
        //    - Resets /security_lockouts/{uid} -> unlocked
        //    - Writes /admin_clearances/{uid} -> ACTIVE
        //    - Appends /security_events/{eventId}
        val clearanceToken = generateSafeId("fbclr")
        val eventId = generateSafeId("evt")
        val expiresAtDate = Date(nowMs + CLEARANCE_TTL_SECONDS * 1000L)

        try {
            val batch = firestore.batch()
            val consumedRef = firestore.collection("consumed_rotations").document(slot.rotationId)
            val vaultRef = firestore.collection("admin_security_vault").document(uid)
            val clearanceRef = firestore.collection("admin_clearances").document(uid)
            val lockoutRef = firestore.collection("security_lockouts").document(uid)
            val eventRef = firestore.collection("security_events").document(eventId)

            batch.set(
                consumedRef,
                mapOf(
                    "rotationId" to slot.rotationId,
                    "adminUid" to uid,
                    "consumedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                vaultRef,
                mapOf(
                    "status" to "CONSUMED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                lockoutRef,
                mapOf(
                    "adminUid" to uid,
                    "failedAttempts" to 0,
                    "isLocked" to false,
                    "lockDurationSeconds" to 0,
                    "lockedUntil" to Timestamp(Date(nowMs)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                clearanceRef,
                mapOf(
                    "adminUid" to uid,
                    "clearanceToken" to clearanceToken,
                    "rotationId" to slot.rotationId,
                    "status" to "ACTIVE",
                    "expiresInSeconds" to CLEARANCE_TTL_SECONDS,
                    "issuedAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to Timestamp(expiresAtDate),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                eventRef,
                mapOf(
                    "eventId" to eventId,
                    "actorUid" to uid,
                    "memberId" to "RM-ADMIN-0001",
                    "eventType" to "MASTER_SECURITY_VERIFIED",
                    "severity" to "INFO",
                    "route" to "firebase://admin_clearances/$uid",
                    "details" to "Verified 100-char rotating master password via zero-trust Firestore Rules (rotation ${slot.rotationId}).",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitResult()

            // Wipe consumed volatile secret immediately (anti-reuse)
            activeSlots.remove(uid)

            val committedAt = System.currentTimeMillis()
            SecurityVerificationOutcome.Verified(
                AdminClearanceSession(
                    clearanceToken = clearanceToken,
                    rotationId = slot.rotationId,
                    issuedAtMs = committedAt,
                    expiresAtMs = committedAt + CLEARANCE_TTL_SECONDS * 1000L,
                    expiresInSeconds = CLEARANCE_TTL_SECONDS
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            activeSlots.remove(uid)
            handleFirestoreError(e, OperationType.WRITE, "admin_clearances/$uid")
            recordFailedVerification(
                uid = uid,
                previousFailures = lockoutState?.failedAttempts ?: 0,
                reason = "Rotation window expired (>10s) or already consumed. Generate a new password and retry within 10s.",
                code = "FIRESTORE_RULES_EXPIRED_OR_REPLAY"
            )
        }
    }

    override suspend fun checkSessionStatus(
        bearerToken: String,
        clearanceToken: String
    ): Result<AdminClearanceSession?> = withContext(Dispatchers.IO) {
        runCatching {
            val user = requireAuthorizedFirebaseAdmin(bearerToken)
            val path = "admin_clearances/${user.uid}"
            val snap = try {
                firestore.collection("admin_clearances").document(user.uid).get().awaitResult()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, path)
                throw e
            }
            if (!snap.exists()) return@runCatching null
            val status = snap.getString("status")
            val storedToken = snap.getString("clearanceToken")
            val expiresAt = snap.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
            val now = System.currentTimeMillis()
            if (status == "ACTIVE" && storedToken == clearanceToken && expiresAt > now) {
                val remSec = ((expiresAt - now) / 1000L).toInt().coerceAtLeast(1)
                AdminClearanceSession(
                    clearanceToken = storedToken,
                    rotationId = snap.getString("rotationId").orEmpty(),
                    issuedAtMs = snap.getTimestamp("issuedAt")?.toDate()?.time ?: now,
                    expiresAtMs = expiresAt,
                    expiresInSeconds = remSec
                )
            } else {
                null
            }
        }
    }

    override suspend fun revokeSession(bearerToken: String, clearanceToken: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = auth.currentUser
                if (user != null) {
                    activeSlots.remove(user.uid)
                    val path = "admin_clearances/${user.uid}"
                    runCatching {
                        val ref = firestore.collection("admin_clearances").document(user.uid)
                        val snap = ref.get().awaitResult()
                        if (snap.exists() && snap.getString("status") == "ACTIVE") {
                            ref.update(
                                mapOf(
                                    "status" to "REVOKED",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).awaitResult()
                        }
                    }.onFailure { err ->
                        handleFirestoreError(err, OperationType.UPDATE, path)
                    }
                    logSecurityEvent(
                        actorUid = user.uid,
                        memberId = "RM-ADMIN-0001",
                        eventType = "ADMIN_CLEARANCE_LOCKED",
                        severity = "INFO",
                        route = "firebase://$path",
                        details = "Administrator clearance revoked and vault secret wiped."
                    )
                }
                Unit
            }
        }

    override suspend fun fetchSecurityEvents(
        bearerToken: String,
        clearanceToken: String
    ): Result<SecurityEventsSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val user = requireAuthorizedFirebaseAdmin(bearerToken)
            val listPath = "security_events"
            val docs = try {
                firestore.collection("security_events")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(30)
                    .get()
                    .awaitResult()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, listPath)
                throw e
            }

            val isoFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getDefault()
            }
            val events = docs.documents.mapIndexed { index, doc ->
                val ts = doc.getTimestamp("createdAt")?.toDate()
                RemoteSecurityEvent(
                    id = (index + 1).toLong(),
                    eventType = doc.getString("eventType") ?: "SECURITY_EVENT",
                    severity = doc.getString("severity") ?: "INFO",
                    memberId = doc.getString("memberId"),
                    ipAddress = "Firebase TLS",
                    route = doc.getString("route") ?: "firebase://firestore",
                    details = doc.getString("details").orEmpty(),
                    createdAt = ts?.let { isoFormatter.format(it) } ?: "now"
                )
            }

            val lockout = readLockoutState(user.uid)
            val activeLockouts = if (lockout != null && lockout.isLocked && lockout.lockedUntilMs > System.currentTimeMillis()) 1 else 0

            SecurityEventsSnapshot(
                events = events,
                activeLockoutsCount = activeLockouts
            )
        }
    }

    private suspend fun rotateSlotInFirestore(user: FirebaseUser): RotatingMasterPasswordState {
        val uid = user.uid
        val now = System.currentTimeMillis()
        val lockout = readLockoutState(uid)
        if (lockout != null && lockout.isLocked && lockout.lockedUntilMs > now) {
            val remSec = kotlin.math.ceil((lockout.lockedUntilMs - now) / 1000.0).toInt().coerceAtLeast(1)
            throw IllegalStateException(
                "Vault temporarily locked (${remSec}s remaining) due to repeated failed attempts."
            )
        }

        val rotationId = generateSafeId("rot")
        val password = generate100CharMasterPassword()
        val digest = sha256Hex("$rotationId:$password")
        val path = "admin_security_vault/$uid"

        val payload = mapOf(
            "adminUid" to uid,
            "rotationId" to rotationId,
            "passwordDigest" to digest,
            "passwordLength" to PASSWORD_LENGTH,
            "rotationIntervalSeconds" to ROTATION_INTERVAL_SECONDS,
            "status" to "ACTIVE",
            "issuedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val ref = firestore.collection("admin_security_vault").document(uid)
        try {
            ref.set(payload).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw IllegalStateException("Firestore security vault denied rotation: ${e.message}", e)
        }

        // Sync with server timestamp returned by Firestore so countdown matches server request.time
        val serverIssuedMs = runCatching {
            ref.get().awaitResult().getTimestamp("issuedAt")?.toDate()?.time
        }.getOrNull() ?: System.currentTimeMillis()

        val clientAfterWrite = System.currentTimeMillis()
        val effectiveIssued = if (kotlin.math.abs(clientAfterWrite - serverIssuedMs) <= 15_000L) {
            serverIssuedMs
        } else {
            clientAfterWrite
        }
        val expiresAtMs = clientAfterWrite + ROTATION_WINDOW_MS

        activeSlots[uid] = ActiveVolatileSlot(
            adminUid = uid,
            rotationId = rotationId,
            masterPassword = password,
            passwordDigest = digest,
            issuedAtMs = effectiveIssued,
            expiresAtMs = expiresAtMs
        )

        logSecurityEvent(
            actorUid = uid,
            memberId = "RM-ADMIN-0001",
            eventType = "MASTER_PASSWORD_ROTATED",
            severity = "INFO",
            route = "firebase://$path",
            details = "Rotated 100-char master password digest ($rotationId) in Firestore vault (10s TTL)."
        )

        return RotatingMasterPasswordState(
            rotationId = rotationId,
            masterPassword = password,
            passwordLength = PASSWORD_LENGTH,
            issuedAtMs = effectiveIssued,
            expiresAtMs = expiresAtMs,
            serverNowMs = clientAfterWrite,
            remainingMs = ROTATION_WINDOW_MS,
            remainingSeconds = ROTATION_INTERVAL_SECONDS,
            rotationIntervalSeconds = ROTATION_INTERVAL_SECONDS
        )
    }

    private suspend fun ensureAdminRecordSynced(user: FirebaseUser) {
        val uid = user.uid
        val email = user.email?.trim()?.lowercase()
            ?: throw SecurityException("Authenticated Google account email is missing.")
        val path = "admins/$uid"
        val ref = firestore.collection("admins").document(uid)
        try {
            val snap = ref.get().awaitResult()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "adminUid" to uid,
                        "email" to email,
                        "memberId" to "RM-ADMIN-0001",
                        "role" to "ADMIN",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            } else {
                ref.update(
                    mapOf(
                        "memberId" to "RM-ADMIN-0001",
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw SecurityException("Firebase admin authorization check failed: ${e.message}", e)
        }
    }

    private fun requireAuthorizedFirebaseAdmin(bearerToken: String): FirebaseUser {
        val user = auth.currentUser
            ?: throw SecurityException("Firebase session expired. Sign in with Google Admin account.")
        if (bearerToken.isNotBlank() && bearerToken != user.uid && !bearerToken.startsWith("fb")) {
            throw SecurityException("Invalid Firebase security session.")
        }
        if (!isAuthorizedAdminEmail(user.email, user.isEmailVerified)) {
            throw SecurityException("Unauthorized: only verified allowlisted Firebase administrators can access the master security vault.")
        }
        return user
    }

    private data class LockoutInfo(
        val failedAttempts: Int,
        val isLocked: Boolean,
        val lockedUntilMs: Long
    )

    private suspend fun readLockoutState(uid: String): LockoutInfo? {
        val path = "security_lockouts/$uid"
        return try {
            val snap = firestore.collection("security_lockouts").document(uid).get().awaitResult()
            if (!snap.exists()) return null
            LockoutInfo(
                failedAttempts = (snap.getLong("failedAttempts") ?: 0L).toInt(),
                isLocked = snap.getBoolean("isLocked") ?: false,
                lockedUntilMs = snap.getTimestamp("lockedUntil")?.toDate()?.time ?: 0L
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    private suspend fun recordFailedVerification(
        uid: String,
        previousFailures: Int,
        reason: String,
        code: String
    ): SecurityVerificationOutcome {
        val nextFailures = (previousFailures + 1).coerceAtMost(100)
        val shouldLock = nextFailures >= MAX_FAILED_ATTEMPTS
        val lockSeconds = when {
            nextFailures >= 10 -> 900
            nextFailures >= 7 -> 300
            shouldLock -> 60
            else -> 0
        }
        val nowMs = System.currentTimeMillis()
        val lockedUntilDate = Date(nowMs + lockSeconds * 1000L)
        val path = "security_lockouts/$uid"

        try {
            firestore.collection("security_lockouts").document(uid)
                .set(
                    mapOf(
                        "adminUid" to uid,
                        "failedAttempts" to nextFailures,
                        "isLocked" to shouldLock,
                        "lockDurationSeconds" to lockSeconds,
                        "lockedUntil" to Timestamp(lockedUntilDate),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }

        logSecurityEvent(
            actorUid = uid,
            memberId = "RM-ADMIN-0001",
            eventType = if (shouldLock) "MASTER_SECURITY_LOCKOUT" else "MASTER_SECURITY_VERIFY_FAILED",
            severity = if (shouldLock) "CRITICAL" else "WARNING",
            route = "firebase://$path",
            details = if (shouldLock) {
                "Locked vault for ${lockSeconds}s after $nextFailures failed attempts ($code)."
            } else {
                "Attempt $nextFailures/$MAX_FAILED_ATTEMPTS failed ($code): $reason"
            }
        )

        return if (shouldLock) {
            SecurityVerificationOutcome.LockedOut(
                message = "Too many failed verification attempts. Locked for ${lockSeconds}s.",
                retryAfterSeconds = lockSeconds
            )
        } else {
            val remaining = (MAX_FAILED_ATTEMPTS - nextFailures).coerceAtLeast(1)
            SecurityVerificationOutcome.Failed(
                message = "$reason ($remaining attempt(s) remaining before temporary lockout.)",
                code = code
            )
        }
    }

    private fun checkAndRecordRateLimit(uid: String, nowMs: Long): Int? {
        val list = verifyTimestampsMs.getOrPut(uid) { mutableListOf() }
        synchronized(list) {
            val cutoff = nowMs - RATE_LIMIT_WINDOW_MS
            list.removeAll { it < cutoff }
            if (list.size >= RATE_LIMIT_MAX_ATTEMPTS) {
                val oldest = list.firstOrNull() ?: nowMs
                return kotlin.math.ceil(((oldest + RATE_LIMIT_WINDOW_MS) - nowMs) / 1000.0).toInt().coerceAtLeast(1)
            }
            list.add(nowMs)
            return null
        }
    }

    private suspend fun logSecurityEvent(
        actorUid: String,
        memberId: String,
        eventType: String,
        severity: String,
        route: String,
        details: String
    ) {
        val eventId = generateSafeId("evt")
        val path = "security_events/$eventId"
        try {
            firestore.collection("security_events").document(eventId)
                .set(
                    mapOf(
                        "eventId" to eventId,
                        "actorUid" to actorUid,
                        "memberId" to memberId.take(64).ifBlank { "UNKNOWN" },
                        "eventType" to eventType.take(80),
                        "severity" to severity.take(20),
                        "route" to route.take(160),
                        "details" to details.take(600),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }
}
