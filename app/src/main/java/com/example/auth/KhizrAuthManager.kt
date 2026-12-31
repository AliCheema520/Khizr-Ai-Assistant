package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "KhizrAuthManager"

/**
 * Surviving UI state for interactive Google Sign-In so progress and errors are not lost
 * if Android recreates MainActivity while the Credential Manager account chooser is open.
 */
data class AuthSignInState(
    val isSigningIn: Boolean = false,
    val errorMessage: String? = null,
    val diagnosticDetails: String? = null,
    val isCancelledNotice: Boolean = false
)

sealed interface AuthSignInOutcome {
    data class Success(val userId: String) : AuthSignInOutcome
    data class Cancelled(val message: String = DEFAULT_CANCEL_MESSAGE) : AuthSignInOutcome
    data class Error(
        val message: String,
        val diagnosticDetails: String? = null
    ) : AuthSignInOutcome
}

private const val DEFAULT_CANCEL_MESSAGE =
    "Google Sign-In was cancelled before finishing. Tap Continue with Google to try again."

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object KhizrAuthManager {

    // Process-scoped coroutine scope so an active Credential Manager -> Firebase Auth exchange
    // is NOT cancelled when AuthScreen leaves composition or MainActivity recreates on resume.
    private val signInScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val interactiveSignInInFlight = AtomicBoolean(false)
    private var autoSignInJob: Job? = null
    private var activeCredentialContextRef: WeakReference<MutableContextWrapper>? = null

    private val _signInState = MutableStateFlow(AuthSignInState())
    val signInState: StateFlow<AuthSignInState> = _signInState.asStateFlow()

    fun clearError() {
        _signInState.value = _signInState.value.copy(
            errorMessage = null,
            diagnosticDetails = null,
            isCancelledNotice = false
        )
    }

    /**
     * Keeps the active [MutableContextWrapper] synced with the latest foreground [Activity]
     * if Android recreates MainActivity while the Credential Manager sheet is displayed.
     */
    fun attachActivity(context: Context) {
        val activity = context.findActivity() ?: return
        activeCredentialContextRef?.get()?.baseContext = activity
    }

    internal fun resetStateForTesting() {
        autoSignInJob?.cancel()
        autoSignInJob = null
        activeCredentialContextRef = null
        interactiveSignInInFlight.set(false)
        _signInState.value = AuthSignInState()
    }

    internal fun isValidWebClientId(clientId: String): Boolean {
        val clean = clientId.trim()
        return clean.isNotEmpty() && clean.endsWith(".apps.googleusercontent.com")
    }

    /**
     * Redacts emails, JWT-like tokens, long opaque strings, and control characters so
     * Play Services diagnostic codes remain visible on-device without exposing PII or secrets.
     */
    internal fun sanitizeAuthDiagnostic(raw: String?, maxLen: Int = 180): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = raw
            .replace(Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""), "[email]")
            .replace(Regex("""eyJ[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+"""), "[token]")
            .replace(Regex("""[A-Za-z0-9_\-+/=]{40,}"""), "[redacted]")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length > maxLen) {
            cleaned = cleaned.take(maxLen - 1) + "…"
        }
        return cleaned
    }

    /**
     * Distinguishes true user dismissal of the Google account chooser from Play Services /
     * OAuth / SHA-1 / reauth failures that Android wraps in GetCredentialCancellationException.
     */
    internal fun isGenuineUserCancellation(errorType: String?, errorMessage: String?): Boolean {
        val combined = "${errorType.orEmpty()} ${errorMessage.orEmpty()}".trim().lowercase(Locale.ROOT)
        if (combined.isEmpty()) return true

        val failureIndicators = listOf(
            "developer",
            "28444",
            "28436",
            "28433",
            "10:",
            "[10]",
            "16:",
            "[16]",
            "reauth",
            "sha",
            "oauth",
            "consent",
            "test user",
            "unregistered",
            "misconfig",
            "configuration",
            "not set up",
            "network",
            "timeout",
            "internal error",
            "unreachable",
            "invalid",
            "token",
            "cannot find",
            "no credential",
            "credential manager",
            "permission",
            "sync account",
            "account",
            "failed"
        )
        if (failureIndicators.any { combined.contains(it) }) {
            return false
        }
        val cancelIndicators = listOf(
            "cancel",
            "dismiss",
            "user closed",
            "back"
        )
        return cancelIndicators.any { combined.contains(it) }
    }

    internal fun mapCredentialOrAuthError(err: Throwable): String {
        val detail = err.message.orEmpty().lowercase(Locale.ROOT)
        val typeText = (err as? GetCredentialException)?.type.orEmpty().lowercase(Locale.ROOT)
        val combined = "$typeText $detail"
        return when {
            err is FirebaseNetworkException ||
                combined.contains("network") ||
                combined.contains("unable to resolve host") ||
                combined.contains("unreachable") ->
                "No internet connection detected. Check your network and try Continue with Google again."
            err is FirebaseAuthException ->
                "Firebase Sign-In failed (${err.errorCode}). Please try again or verify Firebase Authentication setup."
            err is NoCredentialException ||
                combined.contains("cannot find") ||
                combined.contains("no credential") ->
                "No eligible Google account was returned by Android. Check that a Google account is signed in and 'Sign in with Google' prompts are enabled in Google Account settings."
            err is GetCredentialProviderConfigurationException ||
                err is GetCredentialUnsupportedException ->
                "Google Sign-In services are unavailable or outdated on this device. Update Google Play Services and try again."
            err is GetCredentialInterruptedException || combined.contains("timeout") ->
                "Google Sign-In was interrupted or timed out before completing. Please tap Continue with Google again."
            err is GoogleIdTokenParsingException ||
                (combined.contains("invalid") && combined.contains("token")) ->
                "Google returned an invalid or unreadable sign-in token. Please try again."
            combined.contains("[16]") || combined.contains("16:") || combined.contains("reauth") ->
                "Google Play Services aborted after account selection (reauth/authorization failed). Verify that this APK's SHA-1 fingerprint is registered in Firebase Console, that your account is allowed on the OAuth consent screen (Test Users if in Testing mode), and that your device Google account has a screen lock and active session."
            combined.contains("28444") ||
                combined.contains("developer") ||
                combined.contains("10:") ||
                combined.contains("[10]") ||
                combined.contains("not set up") ||
                combined.contains("unregistered") ||
                combined.contains("sha") ||
                combined.contains("oauth") ||
                combined.contains("consent") ||
                combined.contains("test user") ||
                combined.contains("misconfig") ||
                combined.contains("configuration") ->
                "Google Sign-In configuration mismatch (SHA-1 / OAuth). Ensure this APK's signing fingerprint is registered in Firebase Console for com.aistudio.khizr.kzrmqx and check the OAuth consent screen."
            combined.contains("internal error") || combined.contains("sync account") ->
                "Google Play Services reported an internal account error while signing in. Update Google Play Services or re-check your Google account on this device."
            err is GetCredentialCustomException ->
                "Google Sign-In could not complete (${sanitizeAuthDiagnostic(err.type, 80)}). Please try again."
            err is GetCredentialCancellationException ->
                "Google Sign-In could not finish after account selection. Check the diagnostic details below (SHA-1, OAuth consent screen, or Play Services status)."
            else ->
                "Google Sign-In failed (${err::class.java.simpleName}). Please try again."
        }
    }

    internal fun buildAuthDiagnosticSummary(
        err: Throwable,
        apkSha1: String? = null,
        packageName: String? = null,
        playServicesVersion: String? = null
    ): String {
        val parts = mutableListOf<String>()
        val excType = (err as? GetCredentialException)?.type?.takeIf { it.isNotBlank() }
        parts.add(
            if (excType != null) {
                "Error: ${err::class.java.simpleName} (${sanitizeAuthDiagnostic(excType, 90)})"
            } else {
                "Error: ${err::class.java.simpleName}"
            }
        )
        val sanitizedMsg = sanitizeAuthDiagnostic(err.message)
        if (sanitizedMsg.isNotEmpty()) {
            parts.add("Reason: $sanitizedMsg")
        }
        if (!packageName.isNullOrBlank()) {
            parts.add("Package: $packageName")
        }
        if (!apkSha1.isNullOrBlank()) {
            parts.add("APK SHA-1: $apkSha1")
        }
        if (!playServicesVersion.isNullOrBlank()) {
            parts.add("Play Services: $playServicesVersion")
        }
        return parts.joinToString("\n")
    }

    /**
     * Reads the public SHA-1 certificate fingerprint of the currently installed APK
     * (never accesses private keys or secrets) to aid on-device troubleshooting.
     */
    internal fun readInstalledApkSha1(context: Context): String? = runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return@runCatching null
            val sig = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo.signingCertificateHistory.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null

        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { byte -> "%02X".format(byte) }
    }.getOrNull()

    private fun readPlayServicesVersion(context: Context): String? = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo("com.google.android.gms", 0).versionName
    }.getOrNull()

    internal fun extractGoogleIdToken(credential: Credential): Result<String> {
        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return Result.failure(IllegalStateException("Unexpected credential returned by Credential Manager."))
        }
        return runCatching {
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken.trim()
            if (token.isEmpty()) {
                throw IllegalStateException("Google returned an empty ID token.")
            }
            token
        }
    }

    /**
     * Core testable Google Sign-In flow:
     * 1. Retrieves a Google credential from Credential Manager.
     * 2. Validates the Google ID token.
     * 3. Exchanges the ID token with Firebase Auth under [NonCancellable] so a mid-flight
     *    Activity resume/recreation cannot drop a confirmed account selection.
     * 4. Returns [AuthSignInOutcome.Success] only when Firebase confirms a non-null user UID.
     */
    internal suspend fun executeGoogleSignIn(
        clientId: String,
        credentialProvider: suspend () -> Credential,
        firebaseSignIn: suspend (String) -> FirebaseUser?,
        idTokenExtractor: (Credential) -> Result<String> = ::extractGoogleIdToken,
        userIdResolver: (FirebaseUser?) -> String? = { it?.uid },
        apkSha1Provider: () -> String? = { null },
        packageName: String? = null,
        playServicesVersionProvider: () -> String? = { null }
    ): AuthSignInOutcome {
        if (!isValidWebClientId(clientId)) {
            return AuthSignInOutcome.Error(
                message = "Google Sign-In configuration missing or invalid: default_web_client_id must be a Web OAuth client ID."
            )
        }
        val credential = try {
            credentialProvider()
        } catch (e: GetCredentialCancellationException) {
            val sanitizedDetail = sanitizeAuthDiagnostic(e.message)
            if (isGenuineUserCancellation(e.type, e.message)) {
                Log.w(TAG, "Google Sign-In cancelled by user (type=${sanitizeAuthDiagnostic(e.type, 60)}, msg=${sanitizedDetail.ifEmpty { "none" }})")
                return AuthSignInOutcome.Cancelled()
            }
            Log.w(TAG, "Google Sign-In cancellation masked a failure (type=${sanitizeAuthDiagnostic(e.type, 60)}, msg=$sanitizedDetail)")
            return AuthSignInOutcome.Error(
                message = mapCredentialOrAuthError(e),
                diagnosticDetails = buildAuthDiagnosticSummary(
                    err = e,
                    apkSha1 = apkSha1Provider(),
                    packageName = packageName,
                    playServicesVersion = playServicesVersionProvider()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Credential Manager sign-in failed (${e::class.java.simpleName}: ${sanitizeAuthDiagnostic(e.message)})")
            return AuthSignInOutcome.Error(
                message = mapCredentialOrAuthError(e),
                diagnosticDetails = buildAuthDiagnosticSummary(
                    err = e,
                    apkSha1 = apkSha1Provider(),
                    packageName = packageName,
                    playServicesVersion = playServicesVersionProvider()
                )
            )
        }

        val token = idTokenExtractor(credential).getOrElse { err ->
            Log.e(TAG, "Google ID token validation failed (${err::class.java.simpleName})")
            val message = when {
                err is GoogleIdTokenParsingException -> mapCredentialOrAuthError(err)
                err.message?.contains("empty ID token", ignoreCase = true) == true ->
                    "Google returned an empty sign-in token. Please try again."
                else -> "Unexpected credential returned by Credential Manager."
            }
            return AuthSignInOutcome.Error(
                message = message,
                diagnosticDetails = buildAuthDiagnosticSummary(
                    err = err,
                    apkSha1 = apkSha1Provider(),
                    packageName = packageName,
                    playServicesVersion = playServicesVersionProvider()
                )
            )
        }

        return try {
            val signedInUid = withContext(NonCancellable) {
                val firebaseUser = firebaseSignIn(token)
                userIdResolver(firebaseUser)?.takeIf { it.isNotBlank() }
            }
            if (signedInUid == null) {
                Log.e(TAG, "Firebase signInWithCredential completed without a confirmed user.")
                AuthSignInOutcome.Error(
                    message = "Firebase did not confirm your Google account. Please try again."
                )
            } else {
                Log.i(TAG, "Google Sign-In confirmed by Firebase.")
                AuthSignInOutcome.Success(signedInUid)
            }
        } catch (e: Exception) {
            val codeNote = if (e is FirebaseAuthException) " code=${e.errorCode}" else ""
            Log.e(TAG, "Firebase credential exchange failed (${e::class.java.simpleName}$codeNote)")
            AuthSignInOutcome.Error(
                message = mapCredentialOrAuthError(e),
                diagnosticDetails = buildAuthDiagnosticSummary(
                    err = e,
                    apkSha1 = apkSha1Provider(),
                    packageName = packageName,
                    playServicesVersion = playServicesVersionProvider()
                )
            )
        }
    }

    /**
     * Silent startup sign-in attempt using `GetGoogleIdOption` (strictly one option per request).
     * Never retries in a loop and cancels cleanly if the user taps interactive Google Sign-In.
     */
    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        if (interactiveSignInInFlight.get()) {
            onUnauthenticated()
            return
        }
        if (Firebase.auth.currentUser != null) {
            _signInState.value = AuthSignInState(isSigningIn = false)
            onAuthSuccess()
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            Log.w(TAG, "Auto sign-in skipped: default_web_client_id resource missing.")
            onUnauthenticated()
            return
        }
        if (!isValidWebClientId(clientId)) {
            Log.w(TAG, "Auto sign-in skipped: invalid default_web_client_id format.")
            onUnauthenticated()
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

        val mutableContext = MutableContextWrapper(activity)
        activeCredentialContextRef = WeakReference(mutableContext)

        autoSignInJob?.cancel()
        autoSignInJob = scope.launch {
            var completedSuccess = false
            try {
                val cred = credentialManager.getCredential(mutableContext, request).credential
                val token = extractGoogleIdToken(cred).getOrNull() ?: return@launch
                val result = withContext(NonCancellable) {
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                }
                if (result.user != null) {
                    completedSuccess = true
                    _signInState.value = AuthSignInState(isSigningIn = false)
                    onAuthSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e !is NoCredentialException) {
                    Log.w(TAG, "Silent auto sign-in did not complete (${e::class.java.simpleName}: ${sanitizeAuthDiagnostic(e.message)})")
                }
            } finally {
                if (activeCredentialContextRef?.get() === mutableContext) {
                    activeCredentialContextRef = null
                }
                autoSignInJob = null
                if (!completedSuccess) {
                    onUnauthenticated()
                }
            }
        }
    }

    /**
     * Interactive Google Sign-In using `GetSignInWithGoogleOption` (strictly one option per request).
     * Runs on [signInScope] with a [MutableContextWrapper] so Activity recreation or AuthScreen
     * recomposition while the chooser closes cannot silently cancel the sign-in flow or leak Activity.
     */
    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        if (!interactiveSignInInFlight.compareAndSet(false, true)) {
            return
        }
        // Prevent any overlapping silent auto-sign-in request from colliding in Play Services.
        autoSignInJob?.cancel()
        autoSignInJob = null

        val activity = context.findActivity() ?: run {
            interactiveSignInInFlight.set(false)
            val msg = "Unable to launch Google Sign-In without an Activity context."
            _signInState.value = AuthSignInState(isSigningIn = false, errorMessage = msg)
            onAuthError(msg)
            return
        }
        val appContext = activity.applicationContext
        val clientId = try {
            appContext.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            interactiveSignInInFlight.set(false)
            val msg = "Google Sign-In configuration missing: default_web_client_id not found."
            _signInState.value = AuthSignInState(isSigningIn = false, errorMessage = msg)
            onAuthError(msg)
            return
        }

        _signInState.value = AuthSignInState(isSigningIn = true)

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val mutableContext = MutableContextWrapper(activity)
        activeCredentialContextRef = WeakReference(mutableContext)

        // Suppress unused-parameter warning while preserving the existing call signature.
        @Suppress("UNUSED_EXPRESSION")
        scope

        signInScope.launch {
            val outcome = try {
                executeGoogleSignIn(
                    clientId = clientId,
                    credentialProvider = { credentialManager.getCredential(mutableContext, request).credential },
                    firebaseSignIn = { token ->
                        Firebase.auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(token, null)
                        ).await().user
                    },
                    apkSha1Provider = { readInstalledApkSha1(appContext) },
                    packageName = appContext.packageName,
                    playServicesVersionProvider = { readPlayServicesVersion(appContext) }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected sign-in error (${e::class.java.simpleName})")
                AuthSignInOutcome.Error(
                    message = mapCredentialOrAuthError(e),
                    diagnosticDetails = buildAuthDiagnosticSummary(
                        err = e,
                        apkSha1 = readInstalledApkSha1(appContext),
                        packageName = appContext.packageName,
                        playServicesVersion = readPlayServicesVersion(appContext)
                    )
                )
            } finally {
                if (activeCredentialContextRef?.get() === mutableContext) {
                    activeCredentialContextRef = null
                }
                interactiveSignInInFlight.set(false)
            }

            when (outcome) {
                is AuthSignInOutcome.Success -> {
                    _signInState.value = AuthSignInState(isSigningIn = false)
                    onAuthSuccess()
                }
                is AuthSignInOutcome.Cancelled -> {
                    _signInState.value = AuthSignInState(
                        isSigningIn = false,
                        errorMessage = outcome.message,
                        isCancelledNotice = true
                    )
                    onAuthCancelled()
                }
                is AuthSignInOutcome.Error -> {
                    _signInState.value = AuthSignInState(
                        isSigningIn = false,
                        errorMessage = outcome.message,
                        diagnosticDetails = outcome.diagnosticDetails,
                        isCancelledNotice = false
                    )
                    onAuthError(outcome.message)
                }
            }
        }
    }

    /**
     * Safe Sign-Out clearing Credential Manager state in `NonCancellable` before `Firebase.auth.signOut()`.
     */
    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        beforeFirebaseSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        autoSignInJob?.cancel()
        autoSignInJob = null
        scope.launch {
            withContext(NonCancellable) {
                try {
                    beforeFirebaseSignOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Pre-signout cleanup warning (${e::class.java.simpleName})")
                }
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state (${e::class.java.simpleName})")
                } finally {
                    Firebase.auth.signOut()
                    interactiveSignInInFlight.set(false)
                    _signInState.value = AuthSignInState(isSigningIn = false)
                    onSignOutComplete()
                }
            }
        }
    }
}

/**
 * Downscales and JPEG-compresses an Android Photo Picker [Uri] to a crisp avatar data URI
 * under 120 KB so profile photos sync reliably between Android and CheemaAiTech web in Firestore.
 */
object AvatarImageProcessor {

    private const val MAX_DIMENSION_PX = 180
    private const val MAX_RAW_JPEG_BYTES = 85_000

    suspend fun encodeAvatarDataUri(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                } ?: error("Could not read the selected image.")

                val srcW = boundsOpts.outWidth.coerceAtLeast(1)
                val srcH = boundsOpts.outHeight.coerceAtLeast(1)
                var sampleSize = 1
                while (max(srcW / sampleSize, srcH / sampleSize) > MAX_DIMENSION_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: error("Selected file is not a valid image.")

                val scaled = scaleDownToFit(decoded, MAX_DIMENSION_PX)
                if (scaled !== decoded) {
                    decoded.recycle()
                }

                val jpegBytes = try {
                    compressUnderLimit(scaled, MAX_RAW_JPEG_BYTES)
                } finally {
                    scaled.recycle()
                }

                val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                "data:image/jpeg;base64,$base64"
            }
        }

    private fun scaleDownToFit(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val maxCurrent = max(bitmap.width, bitmap.height)
        if (maxCurrent <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / maxCurrent.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun compressUnderLimit(bitmap: Bitmap, maxBytes: Int): ByteArray {
        var quality = 86
        var output = ByteArray(0)
        while (quality >= 38) {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            output = stream.toByteArray()
            if (output.size <= maxBytes) {
                return output
            }
            quality -= 12
        }
        return output
    }
}
