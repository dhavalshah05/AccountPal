package dev.cwd.accountpal.rn

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class SplitwiseAutofillService : AccessibilityService() {
    companion object {
        private const val PACKAGE = "com.Splitwise.SplitwiseMobile"
        private const val SCREEN = "$PACKAGE.features.expense.AddExpenseScreen"
        private var connected: SplitwiseAutofillService? = null

        // Launch and accessibility callbacks run on the main thread.
        fun share(activity: Activity, description: String, amount: String): Boolean {
            val intent = Intent().setClassName(PACKAGE, SCREEN)
            if (intent.resolveActivityInfo(activity.packageManager, 0)?.exported != true) {
                throw ActivityNotFoundException()
            }
            val service = connected ?: return false
            activity.startActivity(intent)
            service.begin(description, amount)
            return true
        }
    }

    private class Expense(val description: String, val amount: String)
    private var pending: Expense? = null
    private var formWindow: Int? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable {
        cancel()
        notifyUser("Could not find the Splitwise form. Enter the expense manually.")
    }

    override fun onServiceConnected() {
        connected = this
    }

    private fun begin(description: String, amount: String) {
        cancel()
        pending = Expense(description, amount)
        handler.postDelayed(timeout, 6000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val expense = pending ?: return
        if (event.packageName != PACKAGE) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event.className == SCREEN) {
            formWindow = event.windowId
        }
        if (event.windowId != formWindow) return

        val root = rootInActiveWindow ?: return
        if (root.packageName != PACKAGE || root.windowId != formWindow) return
        val description = root.field("descriptionView") ?: return
        val amount = root.field("amountView") ?: return

        // End the request before edits can trigger more accessibility events.
        cancel()
        if (!description.isBlankField() || !amount.isBlankField()) {
            notifyUser("Splitwise already has an entry. Nothing was changed.")
            return
        }
        val descriptionFilled = expense.description.isBlank() || description.fill(expense.description)
        val amountFilled = amount.fill(expense.amount)
        if (!descriptionFilled || !amountFilled) {
            notifyUser("Check the amount and description. Splitwise could not fill both fields.")
        }
    }

    private fun AccessibilityNodeInfo.field(name: String): AccessibilityNodeInfo? {
        val field = findAccessibilityNodeInfosByViewId("$PACKAGE:id/$name").singleOrNull() ?: return null
        return field.takeIf { it.isVisibleToUser && it.isEnabled && it.isEditable }
    }

    private fun AccessibilityNodeInfo.isBlankField(): Boolean {
        return text.isNullOrEmpty() || (Build.VERSION.SDK_INT >= 26 && isShowingHintText)
    }

    private fun AccessibilityNodeInfo.fill(value: String): Boolean {
        val arguments = Bundle()
        arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        return performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    private fun notifyUser(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun cancel() {
        handler.removeCallbacks(timeout)
        pending = null
        formWindow = null
    }

    override fun onInterrupt() = cancel()

    override fun onUnbind(intent: Intent): Boolean {
        cancel()
        connected = null
        return super.onUnbind(intent)
    }
}
