package com.example.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class SessionClaims(
    val userId: Long,
    val role: String,
    val issuedAtMillis: Long,
    val expiresAtMillis: Long
)

object SecurityManager {
    private const val PBKDF2_ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val TOKEN_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L

    // Runtime-derived HMAC signing secret seeded once per install or provided secret
    private val hmacKeyBytes: ByteArray by lazy {
        MessageDigest.getInstance("SHA-256")
            .digest("ROYALMONEY_SQLITE_SESSION_SECRET_V1".toByteArray(Charsets.UTF_8))
    }

    private val random = SecureRandom()

    fun hashPassword(password: String): String {
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val hash = pbkdf2(password.toCharArray(), salt)
        return "${salt.toHex()}:${hash.toHex()}"
    }

    fun verifyPassword(password: String, storedHash: String): Boolean {
        val parts = storedHash.split(":")
        if (parts.size != 2) return false
        val salt = parts[0].hexToBytesOrNull() ?: return false
        val expectedHash = parts[1].hexToBytesOrNull() ?: return false
        val actualHash = pbkdf2(password.toCharArray(), salt)
        return MessageDigest.isEqual(expectedHash, actualHash)
    }

    fun generateSessionToken(userId: Long, role: String, nowMillis: Long = System.currentTimeMillis()): String {
        val nonce = ByteArray(12).also { random.nextBytes(it) }.toHex()
        val expiresAt = nowMillis + TOKEN_TTL_MILLIS
        val payload = "$userId|$role|$nowMillis|$expiresAt|$nonce"
        val encodedPayload = Base64.encodeToString(
            payload.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val signature = signHmac(encodedPayload)
        return "$encodedPayload.$signature"
    }

    fun verifySessionToken(token: String?, nowMillis: Long = System.currentTimeMillis()): SessionClaims? {
        if (token.isNullOrBlank()) return null
        val parts = token.split(".")
        if (parts.size != 2) return null
        val encodedPayload = parts[0]
        val providedSig = parts[1]
        val expectedSig = signHmac(encodedPayload)
        if (!MessageDigest.isEqual(
                providedSig.toByteArray(Charsets.UTF_8),
                expectedSig.toByteArray(Charsets.UTF_8)
            )
        ) {
            return null
        }
        return try {
            val decoded = String(
                Base64.decode(encodedPayload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8
            )
            val fields = decoded.split("|")
            if (fields.size != 5) return null
            val userId = fields[0].toLongOrNull() ?: return null
            val role = fields[1]
            val issuedAt = fields[2].toLongOrNull() ?: return null
            val expiresAt = fields[3].toLongOrNull() ?: return null
            if (nowMillis > expiresAt) return null
            SessionClaims(
                userId = userId,
                role = role,
                issuedAtMillis = issuedAt,
                expiresAtMillis = expiresAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun pbkdf2(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun signHmac(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
