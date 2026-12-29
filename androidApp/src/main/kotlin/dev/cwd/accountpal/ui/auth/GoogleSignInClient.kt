package dev.cwd.accountpal.ui.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import dev.cwd.accountpal.BuildConfig

internal sealed interface GoogleResult {
    class Token(val value: String) : GoogleResult
    data object Cancelled : GoogleResult
    data object MissingConfiguration : GoogleResult
    data object NoAccount : GoogleResult
    data object Failed : GoogleResult
}

internal class GoogleSignInClient(context: Context) {
    private val manager = CredentialManager.create(context.applicationContext)

    suspend fun requestToken(activity: Activity): GoogleResult {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) return GoogleResult.MissingConfiguration
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val credential = manager.getCredential(activity, request).credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return GoogleResult.Failed
            }
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } catch (_: GetCredentialCancellationException) {
            GoogleResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleResult.NoAccount
        } catch (_: GetCredentialException) {
            GoogleResult.Failed
        } catch (_: GoogleIdTokenParsingException) {
            GoogleResult.Failed
        }
    }

    suspend fun clear() {
        try {
            manager.clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // Provider cleanup is best effort once AccountPal has revoked the session.
        }
    }
}
