package dev.cwd.accountpal.rn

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
import java.net.HttpCookie
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

class LedgerModule(private val context: ReactApplicationContext) : NativeLedgerSpec(context) {
    private val session = SessionStore(context)
    private val requests = Executors.newSingleThreadExecutor()
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override fun getName() = "Ledger"

    override fun googleToken(promise: Promise) {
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
                require(method == "GET" || method == "POST")
                require(path.startsWith("/") && !path.contains(".."))
                val connection = URL("https://localhost:8443/api/mobile$path").openConnection() as HttpsURLConnection
                try {
                    connection.requestMethod = method
                    connection.connectTimeout = 12000
                    connection.readTimeout = 20000
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Accept", "application/json")
                    session.read()?.let { connection.setRequestProperty("Cookie", "JSESSIONID=$it") }
                    if (csrf.isNotEmpty()) connection.setRequestProperty("X-CSRF-TOKEN", csrf)
                    if (body.isNotEmpty()) {
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    }
                    val status = connection.responseCode
                    for ((header, values) in connection.headerFields) {
                        if (header.equals("Set-Cookie", ignoreCase = true)) {
                            values.flatMap { HttpCookie.parse(it) }.filter { it.name == "JSESSIONID" }.forEach { session.save(it.value) }
                        }
                    }
                    if (status == 401 || (path == "/logout" && status in 200..299)) session.clear()
                    val stream = if (status >= 400) connection.errorStream else connection.inputStream
                    val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    promise.resolve(Arguments.createMap().apply { putInt("status", status); putString("text", text) })
                } finally { connection.disconnect() }
            } catch (error: Exception) {
                promise.reject("NETWORK", "Could not reach AccountPal. Check your development server and phone connection.", error)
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
