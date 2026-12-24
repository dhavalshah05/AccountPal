package dev.cwd.accountpal.rn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val receivedAtMillis = System.currentTimeMillis()
        val queue = SmsQueue(context)
        if (!queue.live()) return
        val pending = goAsync()
        Thread {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                val text = messages.joinToString("") { it.messageBody.orEmpty() }
                queue.receive(text, receivedAtMillis)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
