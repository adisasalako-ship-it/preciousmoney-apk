package com.example.security

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

internal suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            @Suppress("UNCHECKED_CAST")
            cont.resume(task.result as T)
        } else {
            cont.resumeWithException(
                task.exception ?: IllegalStateException("Firebase task failed.")
            )
        }
    }
}

data class GoogleSignInIdentity(
    val uid: String,
    val email: String,
    val fullName: String,
    val emailVerified: Boolean = true
)

interface EmailVerificationGateway {
    suspend fun sendVerificationEmail(
        email: String,
        password: String,
        fullName: String
    ): Result<String?>

    suspend fun checkEmailVerified(expectedEmail: String): Result<Boolean>

    suspend fun resendVerificationEmail(expectedEmail: String): Result<Unit>

    suspend fun syncVerifiedProfile(
        memberId: String,
        fullName: String,
        emailVerified: Boolean
    )

    suspend fun registerMemberProfileInFirebase(
        email: String?,
        pinOrPassword: String,
        memberId: String,
        fullName: String
    ): Result<String?> = Result.success(null)

    suspend fun signOutFirebase()
}

/**
 * Integrates with Firebase Authentication (Google Sign-In) and Cloud Firestore user profiles.
 * Uses only Google Sign-In credentials cleanly without deprecated or unprovisioned email/password calls.
 */
class FirebaseEmailVerificationGateway(
    private val context: Context,
    private val firestoreDatabaseId: String = context.getString(R.string.firestore_database_id)
) : EmailVerificationGateway {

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

    override suspend fun sendVerificationEmail(
        email: String,
        password: String,
        fullName: String
    ): Result<String?> = try {
        val cleanEmail = email.trim().lowercase()
        val activeUser = auth.currentUser
        if (activeUser != null && activeUser.email.equals(cleanEmail, ignoreCase = true)) {
            activeUser.reload().awaitResult()
            if (!activeUser.isEmailVerified) {
                activeUser.sendEmailVerification().awaitResult()
            }
            Result.success(activeUser.uid)
        } else {
            Result.failure(
                IllegalStateException(
                    "Use Sign in with Google to verify your email with Firebase Authentication."
                )
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(mapFirebaseAuthError(e), e))
    }

    override suspend fun registerMemberProfileInFirebase(
        email: String?,
        pinOrPassword: String,
        memberId: String,
        fullName: String
    ): Result<String?> {
        return try {
            val activeUser = auth.currentUser ?: return Result.success(null)
            val cleanName = fullName.trim()
            if (cleanName.isNotBlank()) {
                syncVerifiedProfile(
                    memberId = memberId,
                    fullName = cleanName,
                    emailVerified = activeUser.isEmailVerified
                )
            }
            Result.success(activeUser.uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Optional Firebase profile sync skipped: ${e.message}")
            Result.success(null)
        }
    }

    override suspend fun checkEmailVerified(expectedEmail: String): Result<Boolean> = try {
        val cleanEmail = expectedEmail.trim().lowercase()
        val user = auth.currentUser
            ?: return Result.success(false)
        if (!user.email.equals(cleanEmail, ignoreCase = true)) {
            return Result.success(false)
        }
        user.reload().awaitResult()
        val refreshed = auth.currentUser
        Result.success(
            refreshed != null &&
                refreshed.email.equals(cleanEmail, ignoreCase = true) &&
                refreshed.isEmailVerified
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(mapFirebaseAuthError(e), e))
    }

    override suspend fun resendVerificationEmail(expectedEmail: String): Result<Unit> = try {
        val cleanEmail = expectedEmail.trim().lowercase()
        val user = auth.currentUser
            ?: throw IllegalStateException(
                "No active Firebase session. Sign in with Google to verify your email."
            )
        require(user.email.equals(cleanEmail, ignoreCase = true)) {
            "Signed-in Firebase account does not match $cleanEmail."
        }
        user.reload().awaitResult()
        if (!user.isEmailVerified) {
            user.sendEmailVerification().awaitResult()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(mapFirebaseAuthError(e), e))
    }

    override suspend fun syncVerifiedProfile(
        memberId: String,
        fullName: String,
        emailVerified: Boolean
    ) {
        val user = runCatching { auth.currentUser }.getOrNull() ?: return
        val uid = user.uid
        if (uid.isBlank() || firestoreDatabaseId.isBlank()) return
        val docPath = "users/$uid"
        val docRef = firestore.collection("users").document(uid)
        try {
            val existingSnap = docRef.get().awaitResult()
            if (!existingSnap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "memberId" to memberId.take(40),
                        "fullName" to fullName.trim().ifBlank { "Member" }.take(100),
                        "role" to "MEMBER",
                        "emailVerified" to emailVerified,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            } else {
                docRef.update(
                    mapOf(
                        "fullName" to fullName.trim().ifBlank { "Member" }.take(100),
                        "emailVerified" to emailVerified,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
        }
    }

    override suspend fun signOutFirebase() {
        runCatching { auth.signOut() }
    }

    private fun mapFirebaseAuthError(error: Exception): String {
        val authEx = error as? FirebaseAuthException
        val code = authEx?.errorCode.orEmpty()
        val msg = error.message.orEmpty()
        return when {
            code == "ERROR_TOO_MANY_REQUESTS" || msg.contains("TOO_MANY_ATTEMPTS", ignoreCase = true) ->
                "Too many authentication requests. Please wait a minute and try again."
            code == "ERROR_INVALID_EMAIL" ->
                "Enter a valid email address."
            else -> error.localizedMessage ?: "Unable to communicate with Firebase Authentication."
        }
    }
}

object GoogleCredentialAuthHelper {
    private const val TAG = "Auth"

    suspend fun signInWithGoogle(context: Context): Result<GoogleSignInIdentity> {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(
                IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found.", e)
            )
        }

        val activity = context as? Activity
            ?: return Result.failure(IllegalStateException("Google Sign-In requires an active screen context."))

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            exchangeGoogleCredential(context, credential)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials available on device: ${e.message}", e)
            Result.failure(
                IllegalStateException(
                    "No Google account credential found on this device. Add a Google account or use Phone & PIN.",
                    e
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Google Sign-In failed.", e))
        }
    }

    suspend fun signInSilently(context: Context): Result<GoogleSignInIdentity> {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val activity = context as? Activity
            ?: return Result.failure(IllegalStateException("Active screen context required."))

        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()

        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            exchangeGoogleCredential(context, credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun exchangeGoogleCredential(
        context: Context,
        credential: androidx.credentials.Credential
    ): Result<GoogleSignInIdentity> {
        if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
            FirebaseApp.initializeApp(context.applicationContext)
        }
        return if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).awaitResult()
            val firebaseUser = authResult.user
                ?: throw IllegalStateException("Google sign-in returned no Firebase user.")
            val email = firebaseUser.email?.trim()?.lowercase()
                ?: googleCred.id.trim().lowercase()
            val displayName = firebaseUser.displayName?.trim().orEmpty()
                .ifBlank { googleCred.displayName?.trim().orEmpty() }
                .ifBlank { email.substringBefore("@").ifBlank { "Member" } }
            Result.success(
                GoogleSignInIdentity(
                    uid = firebaseUser.uid,
                    email = email,
                    fullName = displayName,
                    emailVerified = firebaseUser.isEmailVerified
                )
            )
        } else {
            Result.failure(IllegalStateException("Unexpected Google credential type."))
        }
    }

    suspend fun clearCredentialState(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
            }
        }
    }
}
