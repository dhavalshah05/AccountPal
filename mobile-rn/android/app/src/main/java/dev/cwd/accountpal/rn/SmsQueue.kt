package dev.cwd.accountpal.rn

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

object ExpenseFilter {
    private val sensitive = Regex("""(?i)\b(otp|one[ -]?time|verification code|passcode|password|pin|failed|declined|unsuccessful|reversed|refund\w*|request\w*|due|offer)\b""")
    private val spend = Regex("""(?i)\b(debit(?:ed)?|spent|paid|purchase[d]?|sent|withdrawn|transferred|used|payment|txn|transaction|dr)\b""")
    private val rupees = Regex("""(?i)(?:₹|rs\.?|inr)\s*[\d,]""")

    fun accepts(text: String) = text.length in 1..2000 && !sensitive.containsMatchIn(text) &&
        spend.containsMatchIn(text) && rupees.containsMatchIn(text)
}

class SmsQueue(private val context: Context) {
    private val settings = context.getSharedPreferences("sms-settings", Context.MODE_PRIVATE)
    private val cipher = SessionStore(context)
    private val owner get() = settings.getString("owner", null)

    private fun alerts(user: String) = context.getSharedPreferences("sms-$user", Context.MODE_PRIVATE)

    fun signIn(user: String) {
        if (owner != user) settings.edit().clear().putString("owner", user).commit()
        if (waiting() > 0) schedule()
    }

    fun signOut() {
        settings.edit().clear().commit()
    }

    fun enable(enabled: Boolean) = settings.edit().putBoolean("live", enabled).apply()
    fun live() = settings.getBoolean("live", false)
    fun waiting() = owner?.let { alerts(it).all.size } ?: 0

    fun takeNotice(): String {
        val notice = settings.getString("notice", "").orEmpty()
        settings.edit().remove("notice").apply()
        return notice
    }

    fun receive(text: String, receivedAtMillis: Long? = null): String {
        val shared = receivedAtMillis == null
        val user = owner ?: return "Sign in to AccountPal, then share the alert again."
        if (!shared && !live()) return ""
        if (!ExpenseFilter.accepts(text)) return "Share a completed INR expense without an OTP."
        val received = receivedAtMillis?.let { Date(it) } ?: Date()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(received)
        val body = JSONObject().put("owner", user).put("text", text).put("received", date)
        if (receivedAtMillis != null) body.put("receivedAtMillis", receivedAtMillis)
        val id = UUID.randomUUID().toString()
        check(alerts(user).edit().putString(id, cipher.encrypt(body.toString())).commit())
        if (shared) settings.edit().putString("notice", "Expense queued").apply()
        schedule()
        return "Expense queued"
    }

    private fun schedule() {
        val work = OneTimeWorkRequestBuilder<SmsUpload>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("sms-upload", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }

    fun upload(): Boolean {
        val user = owner ?: return true
        val queue = alerts(user)
        for ((id, encrypted) in queue.all) {
            if (owner != user || !cipher.hasCredentials()) return true
            val csrf = LedgerHttp.request(context, "GET", "/csrf")
            if (csrf.status != 200) return false
            val token = JSONObject(csrf.text).getString("token")
            val reply = LedgerHttp.request(context, "POST", "/inbox", cipher.decrypt(encrypted as String), token)
            if (reply.status == 401) return true
            if (reply.status != 200) return false
            if (!JSONObject(reply.text).getBoolean("accepted")) {
                settings.edit().putString("notice", "Already received this alert").apply()
            }
            queue.edit().remove(id).commit()
        }
        return true
    }
}

class SmsUpload(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        if (SmsQueue(applicationContext).upload()) Result.success() else Result.retry()
    } catch (_: Exception) {
        Result.retry()
    }
}
