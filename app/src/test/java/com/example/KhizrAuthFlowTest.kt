package com.example

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.auth.AuthSignInOutcome
import com.example.auth.KhizrAuthManager
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class KhizrAuthFlowTest {

    private val validWebClientId = "189239539766-jkuak52hmbhvvicn9gpc94d40r2ngd0h.apps.googleusercontent.com"

    @After
    fun tearDown() {
        KhizrAuthManager.resetStateForTesting()
    }

    @Test
    fun executeGoogleSignIn_returnsSuccessOnlyWhenFirebaseConfirmsUid() = runTest {
        var receivedToken = ""
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

        val outcome = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { credential },
            idTokenExtractor = { Result.success("sample_google_id_token") },
            firebaseSignIn = { token ->
                receivedToken = token
                null
            },
            userIdResolver = { "verified_uid_123" }
        )

        assertEquals("sample_google_id_token", receivedToken)
        assertEquals(AuthSignInOutcome.Success("verified_uid_123"), outcome)
    }

    @Test
    fun executeGoogleSignIn_returnsErrorWhenFirebaseReturnsNullUser() = runTest {
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

        val outcome = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { credential },
            idTokenExtractor = { Result.success("sample_google_id_token") },
            firebaseSignIn = { null },
            userIdResolver = { null }
        )

        assertTrue(outcome is AuthSignInOutcome.Error)
        assertTrue((outcome as AuthSignInOutcome.Error).message.contains("Firebase did not confirm"))
    }

    @Test
    fun executeGoogleSignIn_returnsErrorWhenFirebaseAuthThrows() = runTest {
        val credential = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

        val outcome = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { credential },
            idTokenExtractor = { Result.success("sample_google_id_token") },
            firebaseSignIn = {
                throw FirebaseAuthException("ERROR_INVALID_CREDENTIAL", "Credential expired")
            }
        )

        assertTrue(outcome is AuthSignInOutcome.Error)
        assertTrue((outcome as AuthSignInOutcome.Error).message.contains("ERROR_INVALID_CREDENTIAL"))
    }

    @Test
    fun executeGoogleSignIn_returnsCancelledForGenuineUserDismissal() = runTest {
        val blankCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw GetCredentialCancellationException("") },
            firebaseSignIn = { null }
        )
        assertTrue(blankCancel is AuthSignInOutcome.Cancelled)
        assertTrue((blankCancel as AuthSignInOutcome.Cancelled).message.contains("cancelled"))

        val userCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw GetCredentialCancellationException("activity is cancelled by the user.") },
            firebaseSignIn = { null }
        )
        assertTrue(userCancel is AuthSignInOutcome.Cancelled)
    }

    @Test
    fun executeGoogleSignIn_surfacesErrorWhenCancellationExceptionMasksFailure() = runTest {
        val devErrorCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = {
                throw GetCredentialCancellationException("[28444] Developer console is not set up correctly.")
            },
            firebaseSignIn = { null },
            apkSha1Provider = { "63:27:24:7C:5C:62:50:18:75:53:61:55:83:D8:1F:DB:70:38:45:93" },
            packageName = "com.aistudio.khizr.kzrmqx",
            playServicesVersionProvider = { "25.08.31" }
        )
        assertTrue(devErrorCancel is AuthSignInOutcome.Error)
        devErrorCancel as AuthSignInOutcome.Error
        assertTrue(devErrorCancel.message.contains("SHA-1"))
        val diag = devErrorCancel.diagnosticDetails.orEmpty()
        assertTrue(diag.contains("28444"))
        assertTrue(diag.contains("63:27:24:7C"))
        assertTrue(diag.contains("com.aistudio.khizr.kzrmqx"))
        assertTrue(diag.contains("25.08.31"))

        val reauthCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = {
                throw GetCredentialCancellationException("[16] Account reauth failed.")
            },
            firebaseSignIn = { null }
        )
        assertTrue(reauthCancel is AuthSignInOutcome.Error)
        reauthCancel as AuthSignInOutcome.Error
        assertTrue(reauthCancel.message.contains("reauth"))
        assertTrue(reauthCancel.message.contains("SHA-1"))
        assertTrue(reauthCancel.diagnosticDetails.orEmpty().contains("[16]"))

        val networkCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = {
                throw GetCredentialCancellationException("Network error while fetching token.")
            },
            firebaseSignIn = { null }
        )
        assertTrue(networkCancel is AuthSignInOutcome.Error)
        assertTrue((networkCancel as AuthSignInOutcome.Error).message.contains("internet connection"))

        val noCredCancel = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = {
                throw GetCredentialCancellationException("Cannot find a matching credential.")
            },
            firebaseSignIn = { null }
        )
        assertTrue(noCredCancel is AuthSignInOutcome.Error)
        assertTrue((noCredCancel as AuthSignInOutcome.Error).message.contains("No eligible Google account"))
    }

    @Test
    fun executeGoogleSignIn_returnsClearErrorForCredentialManagerFailures() = runTest {
        val noCred = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw NoCredentialException("No accounts available") },
            firebaseSignIn = { null }
        )
        assertTrue(noCred is AuthSignInOutcome.Error)
        assertTrue((noCred as AuthSignInOutcome.Error).message.contains("No eligible Google account"))

        val providerMissing = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw GetCredentialProviderConfigurationException("Provider missing") },
            firebaseSignIn = { null }
        )
        assertTrue(providerMissing is AuthSignInOutcome.Error)
        assertTrue((providerMissing as AuthSignInOutcome.Error).message.contains("Google Play Services"))

        val interrupted = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw GetCredentialInterruptedException("Interrupted") },
            firebaseSignIn = { null }
        )
        assertTrue(interrupted is AuthSignInOutcome.Error)
        assertTrue((interrupted as AuthSignInOutcome.Error).message.contains("interrupted"))

        val custom = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { throw GetCredentialCustomException("CUSTOM_ERR", "Custom error") },
            firebaseSignIn = { null }
        )
        assertTrue(custom is AuthSignInOutcome.Error)
        assertTrue((custom as AuthSignInOutcome.Error).message.contains("CUSTOM_ERR"))
    }

    @Test
    fun executeGoogleSignIn_rejectsUnexpectedCredentialEmptyTokenAndInvalidWebClientId() = runTest {
        val badClient = KhizrAuthManager.executeGoogleSignIn(
            clientId = "not-a-web-client-id",
            credentialProvider = { CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle()) },
            firebaseSignIn = { null }
        )
        assertTrue(badClient is AuthSignInOutcome.Error)
        assertTrue((badClient as AuthSignInOutcome.Error).message.contains("Web OAuth client ID"))

        val unexpectedCred = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { CustomCredential("com.example.OTHER_CREDENTIAL", Bundle()) },
            firebaseSignIn = { null }
        )
        assertTrue(unexpectedCred is AuthSignInOutcome.Error)
        assertTrue((unexpectedCred as AuthSignInOutcome.Error).message.contains("Unexpected credential"))

        val emptyToken = KhizrAuthManager.executeGoogleSignIn(
            clientId = validWebClientId,
            credentialProvider = { CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle()) },
            idTokenExtractor = { Result.failure(IllegalStateException("Google returned an empty ID token.")) },
            firebaseSignIn = { null }
        )
        assertTrue(emptyToken is AuthSignInOutcome.Error)
        assertTrue((emptyToken as AuthSignInOutcome.Error).message.contains("empty sign-in token"))
    }

    @Test
    fun authHelpers_validateWebClientIdAndCancellationClassification() {
        assertTrue(KhizrAuthManager.isValidWebClientId(validWebClientId))
        assertFalse(KhizrAuthManager.isValidWebClientId(""))
        assertFalse(KhizrAuthManager.isValidWebClientId("189239539766-android-only"))

        assertTrue(KhizrAuthManager.isGenuineUserCancellation(null, null))
        assertTrue(KhizrAuthManager.isGenuineUserCancellation(null, "activity is cancelled by the user."))
        assertTrue(KhizrAuthManager.isGenuineUserCancellation(null, "User dismissed dialog"))
        assertFalse(KhizrAuthManager.isGenuineUserCancellation(null, "10: DEVELOPER_ERROR"))
        assertFalse(KhizrAuthManager.isGenuineUserCancellation(null, "[16] Account reauth failed."))
        assertFalse(KhizrAuthManager.isGenuineUserCancellation(null, "SHA-1 mismatch"))
        assertFalse(KhizrAuthManager.isGenuineUserCancellation(null, "OAuth consent screen blocked"))
    }

    @Test
    fun sanitizeAuthDiagnostic_redactsEmailsJwtAndLongSecrets() {
        val raw = "Failed for user@example.com with eyJhbGciOi.payloadPart12.sigPart34 and ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/=="
        val sanitized = KhizrAuthManager.sanitizeAuthDiagnostic(raw)
        assertFalse(sanitized.contains("user@example.com"))
        assertFalse(sanitized.contains("eyJhbGciOi"))
        assertFalse(sanitized.contains("ABCDEFGHIJKLMNOPQRSTUVWXYZ"))
        assertTrue(sanitized.contains("[email]"))
        assertTrue(sanitized.contains("[token]"))
        assertTrue(sanitized.contains("[redacted]"))
    }
}
