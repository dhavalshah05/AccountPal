package dev.cwd.accountpal.rn

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.facebook.react.ReactActivity
import com.facebook.react.ReactActivityDelegate
import com.facebook.react.defaults.DefaultNewArchitectureEntryPoint.fabricEnabled
import com.facebook.react.defaults.DefaultReactActivityDelegate
import dev.cwd.accountpal.rn.learning.LocalLearning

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
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: return
    intent.removeExtra(Intent.EXTRA_TEXT)
    if (text.isEmpty()) return

    val owner = SmsQueue(this).enqueueShare(text)
    val message = if (owner == null) "Sign in to AccountPal, then share the alert again." else "Expense queued"
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    (application as MainApplication).reactHost.currentReactContext?.emitDeviceEvent("SmsShared", null)

    // Observation is best effort, after the upload is scheduled and the UI is notified.
    if (owner != null) runCatching { LocalLearning.observe(this, owner, text) }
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
