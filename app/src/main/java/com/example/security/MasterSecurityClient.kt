package com.example.security

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection

data class RotatingMasterPasswordState(
    val rotationId: String,
    val masterPassword: String,
    val passwordLength: Int,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
    val serverNowMs: Long,
    val remainingMs: Long,
    val remainingSeconds: Int,
    val rotationIntervalSeconds: Int
)

data class AdminClearanceSession(
    val clearanceToken: String,
    val rotationId: String,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
    val expiresInSeconds: Int
)

data class RemoteSecurityEvent(
    val id: Long,
    val eventType: String,
    val severity: String,
    val memberId: String?,
    val ipAddress: String,
    val route: String,
    val details: String,
    val createdAt: String
)

data class SecurityEventsSnapshot(
    val events: List<RemoteSecurityEvent>,
    val activeLockoutsCount: Int
)

sealed interface SecurityVerificationOutcome {
    data class Verified(val clearance: AdminClearanceSession) : SecurityVerificationOutcome
    data class Failed(val message: String, val code: String = "VERIFICATION_FAILED") : SecurityVerificationOutcome
    data class LockedOut(val message: String, val retryAfterSeconds: Int) : SecurityVerificationOutcome
    data class RateLimited(val message: String, val retryAfterSeconds: Int) : SecurityVerificationOutcome
}

interface MasterSecurityGateway {
    fun isFirebaseBacked(): Boolean = false
    suspend fun connectWithFirebase(context: Context): Result<String> =
        Result.failure(UnsupportedOperationException("Use FirebaseSecurityGateway to connect via Firebase Auth."))
    suspend fun restoreExistingSession(): Result<String?> = Result.success(null)
    suspend fun authenticateAdmin(identifier: String, credential: String): Result<String>
    suspend fun fetchMasterPassword(bearerToken: String): Result<RotatingMasterPasswordState>
    suspend fun forceRotate(bearerToken: String): Result<RotatingMasterPasswordState>
    suspend fun verifyMasterPassword(bearerToken: String, candidatePassword: String): SecurityVerificationOutcome
    suspend fun checkSessionStatus(bearerToken: String, clearanceToken: String): Result<AdminClearanceSession?>
    suspend fun revokeSession(bearerToken: String, clearanceToken: String?): Result<Unit>
    suspend fun fetchSecurityEvents(bearerToken: String, clearanceToken: String): Result<SecurityEventsSnapshot>
}

/**
 * Communicates exclusively over HTTPS with the ROYALMONEY backend security server.
 * Zero secret keys or password generation logic exist in client memory.
 */
class HttpsMasterSecurityGateway(
    private val baseUrlProvider: () -> String = { BuildConfig.ROYALMONEY_API_BASE_URL }
) : MasterSecurityGateway {

    private val secureRandom = SecureRandom()

    private fun requireHttpsBaseUrl(): String {
        val raw = baseUrlProvider().trim().trimEnd('/')
        require(raw.startsWith("https://", ignoreCase = true)) {
            "Insecure communication blocked: ROYALMONEY security API requires HTTPS."
        }
        return raw
    }

    private fun generateReplayNonceHex(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    override suspend fun authenticateAdmin(identifier: String, credential: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("identifier", identifier.trim())
                    put("password", credential)
                    put("rememberMe", false)
                }
                val resp = executeHttpsJson(
                    method = "POST",
                    path = "/api/auth/admin/login",
                    body = payload
                )
                if (resp.statusCode !in 200..299) {
                    throw IllegalStateException(resp.errorMessage ?: "Backend admin sign-in failed (${resp.statusCode}).")
                }
                val data = resp.json?.optJSONObject("data")
                    ?: throw IllegalStateException("Malformed backend sign-in response.")
                val userObj = data.optJSONObject("user")
                val role = userObj?.optString("role").orEmpty()
                require(role.equals("admin", ignoreCase = true)) {
                    "Access denied: administrator role required."
                }
                data.getString("token")
            }
        }

    suspend fun verifyFirebaseSessionWithBackend(
        firebaseIdToken: String,
        fullName: String? = null,
        phone: String? = null,
        desiredDailyAmountKobo: Long? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("idToken", firebaseIdToken.trim())
                if (!fullName.isNullOrBlank()) put("fullName", fullName.trim())
                if (!phone.isNullOrBlank()) put("phone", phone.trim())
                if (desiredDailyAmountKobo != null) put("desiredDailyAmountKobo", desiredDailyAmountKobo)
                put("rememberMe", true)
            }
            val resp = executeHttpsJson(
                method = "POST",
                path = "/api/auth/firebase/verify",
                body = payload
            )
            if (resp.statusCode !in 200..299) {
                throw IllegalStateException(resp.errorMessage ?: "Firebase backend verification failed (${resp.statusCode}).")
            }
            resp.json?.optJSONObject("data")?.getString("token")
                ?: throw IllegalStateException("Malformed Firebase verification response.")
        }
    }

    suspend fun verifySessionWithBackend(bearerToken: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resp = executeHttpsJson(
                    method = "GET",
                    path = "/api/auth/verify",
                    bearerToken = bearerToken
                )
                if (resp.statusCode !in 200..299) {
                    throw IllegalStateException(resp.errorMessage ?: "Session verification failed (${resp.statusCode}).")
                }
                resp.json?.optJSONObject("data")?.optBoolean("authenticated", false) ?: false
            }
        }

    override suspend fun fetchMasterPassword(bearerToken: String): Result<RotatingMasterPasswordState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resp = executeHttpsJson(
                    method = "GET",
                    path = "/api/admin/security/master-password",
                    bearerToken = bearerToken
                )
                if (resp.statusCode !in 200..299) {
                    throw IllegalStateException(resp.errorMessage ?: "Failed to fetch master password (${resp.statusCode}).")
                }
                parseMasterPasswordView(resp.json!!.getJSONObject("data"))
            }
        }

    override suspend fun forceRotate(bearerToken: String): Result<RotatingMasterPasswordState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resp = executeHttpsJson(
                    method = "POST",
                    path = "/api/admin/security/rotate",
                    bearerToken = bearerToken,
                    body = JSONObject()
                )
                if (resp.statusCode !in 200..299) {
                    throw IllegalStateException(resp.errorMessage ?: "Rotation failed (${resp.statusCode}).")
                }
                parseMasterPasswordView(resp.json!!.getJSONObject("data"))
            }
        }

    override suspend fun verifyMasterPassword(
        bearerToken: String,
        candidatePassword: String
    ): SecurityVerificationOutcome = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("masterPassword", candidatePassword)
                put("nonce", generateReplayNonceHex())
                put("timestampMs", System.currentTimeMillis())
            }
            val resp = executeHttpsJson(
                method = "POST",
                path = "/api/admin/security/verify-master-password",
                bearerToken = bearerToken,
                body = payload
            )
            when (resp.statusCode) {
                in 200..299 -> {
                    val data = resp.json!!.getJSONObject("data")
                    val clientNowMs = System.currentTimeMillis()
                    val serverIssued = data.optLong("issuedAtMs", 0L)
                    val serverExpires = data.optLong("expiresAtMs", 0L)
                    val expiresInSec = data.getInt("expiresInSeconds")
                    val ttlMs = if (serverExpires > serverIssued && serverIssued > 0L) {
                        serverExpires - serverIssued
                    } else {
                        expiresInSec.coerceAtLeast(0) * 1000L
                    }
                    SecurityVerificationOutcome.Verified(
                        AdminClearanceSession(
                            clearanceToken = data.getString("clearanceToken"),
                            rotationId = data.getString("rotationId"),
                            issuedAtMs = clientNowMs,
                            expiresAtMs = clientNowMs + ttlMs,
                            expiresInSeconds = expiresInSec
                        )
                    )
                }
                423 -> SecurityVerificationOutcome.LockedOut(
                    message = resp.errorMessage ?: "Too many failed attempts. Temporarily locked.",
                    retryAfterSeconds = resp.retryAfterSeconds ?: 60
                )
                429 -> SecurityVerificationOutcome.RateLimited(
                    message = resp.errorMessage ?: "Rate limit exceeded. Slow down and retry.",
                    retryAfterSeconds = resp.retryAfterSeconds ?: 60
                )
                else -> SecurityVerificationOutcome.Failed(
                    message = resp.errorMessage ?: "Master password verification failed (${resp.statusCode}).",
                    code = resp.errorCode ?: "VERIFICATION_FAILED"
                )
            }
        } catch (e: Exception) {
            SecurityVerificationOutcome.Failed(
                message = e.message ?: "Secure HTTPS backend unreachable.",
                code = "NETWORK_OR_TLS_ERROR"
            )
        }
    }

    override suspend fun checkSessionStatus(
        bearerToken: String,
        clearanceToken: String
    ): Result<AdminClearanceSession?> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = executeHttpsJson(
                method = "GET",
                path = "/api/admin/security/session-status",
                bearerToken = bearerToken,
                clearanceToken = clearanceToken
            )
            if (resp.statusCode !in 200..299) {
                throw IllegalStateException(resp.errorMessage ?: "Status check failed.")
            }
            val data = resp.json!!.getJSONObject("data")
            if (!data.optBoolean("cleared", false)) {
                null
            } else {
                val remainingSec = data.getInt("remainingSeconds").coerceAtLeast(0)
                val clientNowMs = System.currentTimeMillis()
                AdminClearanceSession(
                    clearanceToken = clearanceToken,
                    rotationId = "",
                    issuedAtMs = clientNowMs,
                    expiresAtMs = clientNowMs + remainingSec * 1000L,
                    expiresInSeconds = remainingSec
                )
            }
        }
    }

    override suspend fun revokeSession(bearerToken: String, clearanceToken: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                executeHttpsJson(
                    method = "POST",
                    path = "/api/admin/security/revoke-session",
                    bearerToken = bearerToken,
                    clearanceToken = clearanceToken,
                    body = JSONObject()
                )
                Unit
            }
        }

    override suspend fun fetchSecurityEvents(
        bearerToken: String,
        clearanceToken: String
    ): Result<SecurityEventsSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = executeHttpsJson(
                method = "GET",
                path = "/api/admin/security/events",
                bearerToken = bearerToken,
                clearanceToken = clearanceToken
            )
            if (resp.statusCode !in 200..299) {
                throw IllegalStateException(resp.errorMessage ?: "Failed to load security audit events (${resp.statusCode}).")
            }
            val data = resp.json!!.getJSONObject("data")
            val eventsJson = data.optJSONArray("events")
            val lockoutsJson = data.optJSONArray("activeLockouts")
            val parsed = buildList {
                if (eventsJson != null) {
                    for (i in 0 until eventsJson.length()) {
                        val obj = eventsJson.getJSONObject(i)
                        add(
                            RemoteSecurityEvent(
                                id = obj.optLong("id", 0L),
                                eventType = obj.optString("eventType", "SECURITY_EVENT"),
                                severity = obj.optString("severity", "INFO"),
                                memberId = obj.optString("memberId").takeIf { it.isNotBlank() && it != "null" },
                                ipAddress = obj.optString("ipAddress", "unknown"),
                                route = obj.optString("route", ""),
                                details = obj.optString("details", ""),
                                createdAt = obj.optString("createdAt", "")
                            )
                        )
                    }
                }
            }
            SecurityEventsSnapshot(
                events = parsed,
                activeLockoutsCount = lockoutsJson?.length() ?: 0
            )
        }
    }

    private fun parseMasterPasswordView(data: JSONObject): RotatingMasterPasswordState {
        val clientNowMs = System.currentTimeMillis()
        val remainingMs = data.getLong("remainingMs").coerceAtLeast(0L)
        return RotatingMasterPasswordState(
            rotationId = data.getString("rotationId"),
            masterPassword = data.getString("masterPassword"),
            passwordLength = data.getInt("passwordLength"),
            issuedAtMs = data.getLong("issuedAtMs"),
            expiresAtMs = clientNowMs + remainingMs,
            serverNowMs = data.getLong("serverNowMs"),
            remainingMs = remainingMs,
            remainingSeconds = data.getInt("remainingSeconds"),
            rotationIntervalSeconds = data.getInt("rotationIntervalSeconds")
        )
    }

    private data class HttpJsonResponse(
        val statusCode: Int,
        val json: JSONObject?,
        val errorCode: String?,
        val errorMessage: String?,
        val retryAfterSeconds: Int?
    )

    private fun executeHttpsJson(
        method: String,
        path: String,
        bearerToken: String? = null,
        clearanceToken: String? = null,
        body: JSONObject? = null
    ): HttpJsonResponse {
        val baseUrl = requireHttpsBaseUrl()
        val fullUrl = URL("$baseUrl$path")
        require(fullUrl.protocol.equals("https", ignoreCase = true)) {
            "Cleartext HTTP blocked: HTTPS required."
        }
        val connection = (fullUrl.openConnection() as? HttpsURLConnection)
            ?: throw SecurityException("HTTPS connection required.")

        return try {
            connection.requestMethod = method
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            if (!bearerToken.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (!clearanceToken.isNullOrBlank()) {
                connection.setRequestProperty("X-Admin-Security-Token", clearanceToken)
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val rawText = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            val json = runCatching { if (rawText.isNotBlank()) JSONObject(rawText) else null }.getOrNull()
            val errObj = json?.optJSONObject("error")
            val retryHeader = connection.getHeaderField("Retry-After")?.toIntOrNull()
            val detailsRetry = errObj?.optJSONObject("details")?.optInt("retryAfterSeconds")?.takeIf { it > 0 }
            HttpJsonResponse(
                statusCode = code,
                json = json,
                errorCode = errObj?.optString("code")?.takeIf { it.isNotBlank() },
                errorMessage = errObj?.optString("message")?.takeIf { it.isNotBlank() },
                retryAfterSeconds = retryHeader ?: detailsRetry
            )
        } finally {
            connection.disconnect()
        }
    }
}
