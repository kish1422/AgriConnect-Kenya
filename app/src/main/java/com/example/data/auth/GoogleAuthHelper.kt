package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.FirestoreCollections
import com.example.data.firestore.SelectableRole
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val AUTH_TAG = "Auth"

const val BOOTSTRAP_ADMIN_EMAIL = "kish14@gmail.com"
val BOOTSTRAP_ADMIN_EMAILS = setOf("kish14@gmail.com", "kishmaurice14@gmail.com")

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Silent Google auto-sign-in for startup restoration.
 * Uses GetGoogleIdOption as the sole option in GetCredentialRequest.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onDone: () -> Unit = {},
) {
    if (Firebase.auth.currentUser != null) {
        onDone()
        return
    }
    val activity = context.findActivity() ?: run {
        onDone()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onDone()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silent check failed; user can use Email/Password or interactive Google Sign-In
        } finally {
            onDone()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption exclusively.
 * Single option per GetCredentialRequest keeps Android API 36 bottom sheet responsive.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to open Google Sign-In right now. Please sign up with Email & Password above.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In is not configured on this build. Please use Email & Password above.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected Google credential received. Please use Email & Password above.")
            }
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google account available for Credential Manager", e)
            onAuthError("No Google account found on this device. Please sign up using Email & Password above.")
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            val msg = e.localizedMessage.orEmpty()
            val friendly = when {
                msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                    msg.contains("10:", ignoreCase = true) ||
                    msg.contains("sha", ignoreCase = true) ->
                    "Google Sign-In key needs updating in Firebase Console for this app build. Please sign up using Email & Password above."
                else -> msg.ifBlank { "Google Sign-In failed. Please use Email & Password above." }
            }
            onAuthError(friendly)
        }
    }
}

/**
 * Registers a new customer (BUYER) or farmer (FARMER) with Email & Password in Firebase Auth,
 * saves their display name, and writes /user_accounts/{uid} under NonCancellable so transitioning
 * away from the entry screen never interrupts account creation.
 */
suspend fun signUpWithEmailPassword(
    db: FirebaseFirestore?,
    fullName: String,
    emailInput: String,
    password: String,
    role: SelectableRole,
): Result<Unit> {
    val cleanName = fullName.trim().take(100)
    val cleanEmail = emailInput.trim()
    if (cleanName.length < 2) {
        return Result.failure(IllegalArgumentException("Enter your full name (at least 2 characters)."))
    }
    if (!cleanEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
        return Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (password.length < 6) {
        return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }

    return try {
        withContext(NonCancellable) {
            val authResult = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: error("Account creation did not return a user.")
            // Write user_accounts/{uid} immediately so customer/farmer lands directly in their portal
            if (db != null) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "role" to role.name,
                    "email" to (user.email?.trim().orEmpty().ifBlank { cleanEmail }),
                    "displayName" to cleanName,
                    "emailVerified" to user.isEmailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                runCatching {
                    db.collection(FirestoreCollections.USER_ACCOUNTS)
                        .document(user.uid)
                        .set(payload)
                        .await()
                }.onFailure { err ->
                    Log.w(AUTH_TAG, "Deferred role write to RoleSelectionScreen: ${err.message}")
                }
            }
            runCatching {
                user.updateProfile(
                    userProfileChangeRequest { displayName = cleanName }
                ).await()
            }
            // Send verification email in background; never block signup if rate-limited
            runCatching { user.sendEmailVerification().await() }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is FirebaseAuthException) {
            Log.w(AUTH_TAG, "Email sign-up rejected: ${e.errorCode}")
        } else {
            Log.e(AUTH_TAG, "Email sign-up failed", e)
        }
        Result.failure(Exception(friendlyAuthError(e)))
    }
}

suspend fun signInWithEmailPassword(
    emailInput: String,
    password: String,
): Result<Unit> {
    val cleanEmail = emailInput.trim()
    if (!cleanEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
        return Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (password.isEmpty()) {
        return Result.failure(IllegalArgumentException("Enter your password."))
    }
    return try {
        Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is FirebaseAuthException) {
            Log.w(AUTH_TAG, "Email sign-in rejected: ${e.errorCode}")
        } else {
            Log.e(AUTH_TAG, "Email sign-in failed", e)
        }
        Result.failure(Exception(friendlyAuthError(e)))
    }
}

suspend fun sendPasswordReset(emailInput: String): Result<Unit> {
    val cleanEmail = emailInput.trim()
    if (!cleanEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))) {
        return Result.failure(IllegalArgumentException("Enter your account email first, then tap Forgot Password."))
    }
    return try {
        Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(Exception(friendlyAuthError(e)))
    }
}

private fun friendlyAuthError(e: Exception): String {
    val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
    val raw = e.message.orEmpty()
    return when {
        code == "ERROR_EMAIL_ALREADY_IN_USE" ->
            "An account with this email already exists. Switch to the Sign In tab instead."
        code == "ERROR_INVALID_EMAIL" ->
            "Please enter a valid email address."
        code == "ERROR_WEAK_PASSWORD" ->
            "Password is too weak. Use at least 6 characters."
        code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_CREDENTIAL" || code == "ERROR_USER_NOT_FOUND" ->
            "Email or password didn't match. Create an account, reset password, or use Google Sign-In."
        code == "ERROR_TOO_MANY_REQUESTS" ->
            "Too many attempts. Please wait a minute and try again."
        code == "ERROR_OPERATION_NOT_ALLOWED" || raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
            "Email/Password sign-up needs to be enabled in Firebase Console (Authentication → Sign-in method → Email/Password). Please try Google Sign-In below."
        else -> e.localizedMessage ?: "Authentication failed. Please check your internet connection and try again."
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onComplete()
            }
        }
    }
}

/**
 * Starts real Firebase Phone Auth SMS verification.
 * Uses NO SMS read permissions — user enters the 6-digit SMS code manually.
 * Honestly surfaces configuration errors if Phone provider is not yet enabled in Firebase Console.
 */
fun startPhoneSmsVerification(
    context: Context,
    phoneE164: String,
    onCodeSent: (verificationId: String) -> Unit,
    onInstantVerified: (credential: PhoneAuthCredential) -> Unit,
    onError: (message: String, providerNotConfigured: Boolean) -> Unit,
) {
    val activity = context.findActivity() ?: run {
        onError("Unable to launch phone verification right now.", false)
        return
    }
    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            onInstantVerified(credential)
        }

        override fun onVerificationFailed(exception: FirebaseException) {
            Log.w(AUTH_TAG, "Phone verification failed: ${exception.message}", exception)
            val errorCode = (exception as? FirebaseAuthException)?.errorCode.orEmpty()
            val messageText = exception.message.orEmpty()
            val isNotConfigured = errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
                errorCode == "ERROR_MISSING_APP_CREDENTIAL" ||
                messageText.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                messageText.contains("not enabled", ignoreCase = true) ||
                messageText.contains("BILLING_NOT_ENABLED", ignoreCase = true)
            val friendly = if (isNotConfigured) {
                "SMS verification needs the Phone sign-in provider enabled in the Firebase Console (Authentication → Sign-in method → Phone). You can still submit your profile as Pending now."
            } else {
                exception.localizedMessage ?: "Could not send SMS code. Please check the number and try again."
            }
            onError(friendly, isNotConfigured)
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken,
        ) {
            onCodeSent(verificationId)
        }
    }
    val options = PhoneAuthOptions.newBuilder(Firebase.auth)
        .setPhoneNumber(phoneE164)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
        .build()
    PhoneAuthProvider.verifyPhoneNumber(options)
}

suspend fun linkVerifiedPhoneCredential(credential: PhoneAuthCredential): Result<String> {
    return try {
        val user = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        user.updatePhoneNumber(credential).await()
        user.reload().await()
        val verifiedNumber = Firebase.auth.currentUser?.phoneNumber
            ?: return Result.failure(IllegalStateException("Phone verification did not return a number."))
        Result.success(verifiedNumber)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Linking phone number failed", e)
        Result.failure(e)
    }
}

suspend fun sendCurrentUserVerificationEmail(): Result<Unit> {
    return try {
        val user = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Please sign in first."))
        user.sendEmailVerification().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
