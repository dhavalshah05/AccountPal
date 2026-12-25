package dev.cwd.accountpal.rn

import dev.cwd.accountpal.rn.learning.LocalLearning
import android.app.DatePickerDialog
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.UiThreadUtil
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Executors

class LedgerModule(private val context: ReactApplicationContext) : NativeLedgerSpec(context) {
    private val requests = Executors.newSingleThreadExecutor()
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override fun getName() = "Ledger"

    override fun getThemePreference() = AppTheme(context).preference()

    override fun setThemePreference(preference: String) {
        UiThreadUtil.runOnUiThread { AppTheme(context).save(preference) }
    }

    override fun googleToken(promise: Promise) {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            return promise.reject("CONFIG", "Google sign-in is not configured for this build.")
        }
        val activity = context.currentActivity ?: return promise.reject("SCREEN", "Open AccountPal to sign in.")
        main.launch {
            try {
                val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = CredentialManager.create(activity).getCredential(activity, request)
                promise.resolve(GoogleIdTokenCredential.createFrom(result.credential.data).idToken)
            } catch (cancelled: GetCredentialCancellationException) {
                promise.reject("CANCELLED", "Google sign-in was cancelled.")
            } catch (error: Exception) {
                promise.reject("GOOGLE", error.localizedMessage ?: "Google sign-in failed.")
            }
        }
    }

    override fun request(method: String, path: String, body: String, csrf: String, promise: Promise) {
        requests.execute {
            try {
                val reply = LedgerHttp.request(context, method, path, body, csrf)
                promise.resolve(Arguments.createMap().apply {
                    putInt("status", reply.status)
                    putString("text", reply.text)
                })
            } catch (error: Exception) {
                promise.reject("NETWORK", "Could not reach AccountPal. Check your connection and try again.", error)
            }
        }
    }

    override fun inboxState(promise: Promise) {
        val queue = SmsQueue(context)
        promise.resolve(Arguments.createMap().apply {
            putInt("waiting", queue.waiting())
            putString("notice", queue.takeNotice())
        })
    }

    override fun learning(owner: String, action: String, value: String, promise: Promise) {
        LocalLearning.run(context, owner, action, value) { result ->
            if (result == null) promise.reject("LEARNING", "Could not access on-device learning.")
            else promise.resolve(result)
        }
    }

    override fun shareToSplitwise(description: String, amount: String, date: String, promise: Promise) {
        main.launch {
            val activity = context.currentActivity
                ?: return@launch promise.reject("SCREEN", "Return to AccountPal and try again.")
            try {
                promise.resolve(SplitwiseAutofillService.share(activity, description, amount, date))
            } catch (error: Exception) {
                promise.reject("SPLITWISE", "Install or update Splitwise and try again.", error)
            }
        }
    }

    override fun pickDate(initial: String, promise: Promise) {
        val activity = context.currentActivity ?: return promise.resolve("")
        UiThreadUtil.runOnUiThread {
            try {
                val parts = initial.split("-").map(String::toInt)
                val picker = DatePickerDialog(activity, { _, y, m, d ->
                    promise.resolve(String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, d))
                }, parts[0], parts[1] - 1, parts[2])
                picker.setOnCancelListener { promise.resolve("") }
                picker.show()
            } catch (error: Exception) { promise.reject("DATE", "Could not open the date picker.", error) }
        }
    }

    override fun invalidate() {
        main.cancel()
        requests.shutdown()
        super.invalidate()
    }
}
