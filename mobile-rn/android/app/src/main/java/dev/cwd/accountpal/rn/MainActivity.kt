package dev.cwd.accountpal.rn

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.facebook.react.ReactActivity
import com.facebook.react.ReactActivityDelegate
import com.facebook.react.defaults.DefaultNewArchitectureEntryPoint.fabricEnabled
import com.facebook.react.defaults.DefaultReactActivityDelegate

class MainActivity : ReactActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) handleShare(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleShare(intent)
  }

  private fun handleShare(intent: Intent) {
    if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") return
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    intent.removeExtra(Intent.EXTRA_TEXT)
    if (!ExpenseFilter.accepts(text)) {
      Toast.makeText(this, "Share a completed INR expense without an OTP.", Toast.LENGTH_LONG).show()
      return
    }
    AlertDialog.Builder(this)
      .setTitle("Import this expense?")
      .setMessage("AccountPal will send this alert to your backend for AI extraction. You’ll review it before saving.")
      .setNegativeButton("Cancel", null)
      .setPositiveButton("Import") { _, _ ->
        val message = SmsQueue(this).receive(text, shared = true)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        (application as MainApplication).reactHost.currentReactContext?.emitDeviceEvent("SmsShared", null)
      }.show()
  }


  /**
   * Returns the name of the main component registered from JavaScript. This is used to schedule
   * rendering of the component.
   */
  override fun getMainComponentName(): String = "AccountPalRN"

  /**
   * Returns the instance of the [ReactActivityDelegate]. We use [DefaultReactActivityDelegate]
   * which allows you to enable New Architecture with a single boolean flags [fabricEnabled]
   */
  override fun createReactActivityDelegate(): ReactActivityDelegate =
      DefaultReactActivityDelegate(this, mainComponentName, fabricEnabled)
}
