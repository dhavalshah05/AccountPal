package dev.cwd.accountpal.rn

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SplitwiseAutofillService : AccessibilityService() {
    companion object {
        private const val PACKAGE = "com.Splitwise.SplitwiseMobile"
        private const val SCREEN = "$PACKAGE.features.expense.AddExpenseScreen"
        private var connected: SplitwiseAutofillService? = null

        // Launch and accessibility callbacks run on the main thread.
        fun share(activity: Activity, description: String, amount: String, date: String): Boolean {
            val intent = Intent().setClassName(PACKAGE, SCREEN)
            if (intent.resolveActivityInfo(activity.packageManager, 0)?.exported != true) {
                throw ActivityNotFoundException()
            }
            val service = connected ?: return false
            activity.startActivity(intent)
            service.begin(description, amount, date)
            return true
        }
    }

    private var request: Job? = null
    private var formWindow: Int? = null

    override fun onServiceConnected() {
        connected = this
    }

    private fun begin(description: String, amount: String, date: String) {
        cancel()
        request = CoroutineScope(Dispatchers.Main).launch {
            try {
                val filled = withTimeoutOrNull(15_000) {
                    fillExpense(description, amount, SplitwiseDate(date))
                }
                if (filled == null) showFailure()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                showFailure()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (request?.isActive != true || formWindow != null) return
        if (event.packageName != PACKAGE || event.className != SCREEN) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            formWindow = event.windowId
        }
    }

    private suspend fun fillExpense(description: String, amount: String, date: SplitwiseDate) {
        // Wait for the new activity to finish setting up its controls before opening a picker.
        while (formWindow == null) delay(100)
        delay(250)
        val form = waitForForm()
        if (!form.isBlankForm()) {
            notifyUser("Splitwise already has an entry. Nothing was changed.")
            return
        }
        selectRupees(form)
        selectDate(date)
        val ready = waitForForm()
        check(ready.isInRupees() && ready.isBlankForm())
        val day = ready.control("dateValue")?.text
        if (!day.isNullOrBlank()) check(day.toString().toIntOrNull() == date.day)
        if (description.isNotBlank()) ready.requiredControl("descriptionView").fill(description)
        ready.requiredControl("amountView").fill(amount)
    }

    private suspend fun waitForForm(): AccessibilityNodeInfo = waitForScreen { root ->
        root.windowId == formWindow && root.control("amountView") != null &&
            root.control("descriptionView") != null && root.control("currency")?.isClickable == true &&
            root.control("dateButton")?.isClickable == true
    }

    private suspend fun waitForScreen(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        while (true) {
            delay(100)
            val root = rootInActiveWindow ?: continue
            check(root.packageName == PACKAGE)
            if (matches(root)) return root
        }
    }

    private suspend fun selectRupees(form: AccessibilityNodeInfo) {
        if (form.isInRupees()) return
        form.requiredControl("currency").click()
        val picker = waitForScreen {
            it.control("search_src_text") != null && it.control("recyclerView") != null
        }
        if (picker.rupeeCode() == null) {
            picker.requiredControl("search_src_text").fill("INR")
        }
        val results = waitForScreen { it.windowId == picker.windowId && it.rupeeCode() != null }
        val code = checkNotNull(results.rupeeCode())
        checkNotNull(code.parent).click()
    }

    private fun AccessibilityNodeInfo.rupeeCode(): AccessibilityNodeInfo? =
        findAccessibilityNodeInfosByViewId("$PACKAGE:id/currencyCode")
            .firstOrNull { it.isVisibleToUser && it.text.toString() == "INR" }

    private fun AccessibilityNodeInfo.isInRupees(): Boolean {
        val currency = control("currency")?.text.toString()
        return currency == "₹" || currency == "INR"
    }

    @Suppress("DEPRECATION") // isChecked also works on Android versions before API 36.
    private suspend fun selectDate(date: SplitwiseDate) {
        val form = waitForForm()
        check(form.isBlankForm() && form.isInRupees())
        form.requiredControl("dateButton").click()
        val calendar = navigateToMonth(date)
        val day = calendar.dayCell(date)
        if (!day.isChecked) day.click()
        waitForScreen {
            it.windowId == calendar.windowId && date.monthsFrom(it.monthHeading()) == 0 &&
                it.dayCell(date).isChecked
        }
        check(performGlobalAction(GLOBAL_ACTION_BACK))
    }

    private suspend fun navigateToMonth(date: SplitwiseDate): AccessibilityNodeInfo {
        var calendar = waitForScreen {
            it.control("month_name") != null && it.control("datePicker") != null
        }
        while (true) {
            val heading = calendar.monthHeading()
            val distance = checkNotNull(date.monthsFrom(heading))
            if (distance == 0) return calendar
            val direction = if (distance > 0) "next" else "previous"
            calendar.requiredControl(direction).click()
            // Wait for the pager animation so we never click a day on the outgoing page.
            delay(350)
            val window = calendar.windowId
            calendar = waitForScreen {
                it.windowId == window && it.monthHeading() != heading
            }
        }
    }

    private fun AccessibilityNodeInfo.monthHeading() = requiredControl("month_name").text.toString()

    private fun AccessibilityNodeInfo.dayCell(date: SplitwiseDate): AccessibilityNodeInfo {
        val pager = requiredControl("mcv_pager")
        val page = pager.children().single { it.isVisibleToUser }
        val cells = page.children().filter { it.className == "android.widget.CheckedTextView" }
        val days = cells.map { it.text.toString().toInt() }
        return cells[checkNotNull(date.indexInGrid(days))]
    }

    private fun AccessibilityNodeInfo.children(): List<AccessibilityNodeInfo> =
        (0 until childCount).mapNotNull { getChild(it) }

    private fun AccessibilityNodeInfo.control(name: String): AccessibilityNodeInfo? =
        findAccessibilityNodeInfosByViewId("$PACKAGE:id/$name").singleOrNull { it.isVisibleToUser }

    private fun AccessibilityNodeInfo.requiredControl(name: String) = checkNotNull(control(name))

    private fun AccessibilityNodeInfo.isBlankForm(): Boolean =
        requiredControl("descriptionView").isBlankField() && requiredControl("amountView").isBlankField()

    private fun AccessibilityNodeInfo.isBlankField(): Boolean {
        return text.isNullOrEmpty() || (Build.VERSION.SDK_INT >= 26 && isShowingHintText)
    }

    private fun AccessibilityNodeInfo.click() {
        check(isVisibleToUser && isEnabled && isClickable)
        check(performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun AccessibilityNodeInfo.fill(value: String) {
        check(isEnabled && isEditable)
        val arguments = Bundle()
        arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        check(performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))
    }

    private fun showFailure() {
        notifyUser("Autofill stopped. Check INR, date, description and amount before saving.")
    }

    private fun notifyUser(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun cancel() {
        request?.cancel()
        request = null
        formWindow = null
    }

    override fun onInterrupt() = cancel()

    override fun onUnbind(intent: Intent): Boolean {
        cancel()
        connected = null
        return super.onUnbind(intent)
    }
}
