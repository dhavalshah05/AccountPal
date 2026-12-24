package dev.cwd.accountpal.rn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TestSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "dev.cwd.accountpal.TEST_SMS") return
        val message = intent.getStringExtra("message").orEmpty()
        val receivedAtMillis = intent.getLongExtra("receivedAtMillis", System.currentTimeMillis())
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        Thread {
            try {
                val result = simulate(context, message, receivedAtMillis)
                if (ordered) pending.resultData = result
            } catch (_: Exception) {
                if (ordered) pending.resultData = "Could not queue test SMS."
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun simulate(context: Context, message: String, receivedAtMillis: Long): String {
        if (receivedAtMillis <= 0) return "Use a positive timestamp in milliseconds."
        val queue = SmsQueue(context)
        if (!queue.live()) return "Live SMS detection is off."
        return queue.receive(message, receivedAtMillis)
    }
}
