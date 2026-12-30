package dev.cwd.accountpal.ui.lock

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

private const val BACKGROUND_TIMEOUT_MS = 5 * 60 * 1000L

internal enum class LockAction(val title: String) {
    ENABLE("Turn on App Lock"),
    DISABLE("Turn off App Lock"),
    UNLOCK("Unlock AccountPal"),
}

internal class AppLock(
    initiallyEnabled: Boolean,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    private val saveEnabled: (Boolean) -> Unit,
) : ViewModel() {
    var enabled by mutableStateOf(initiallyEnabled)
        private set
    var deviceSecure by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var promptOnReturn by mutableStateOf(true)
        private set
    private var backgroundSince: Long? = null
    private var unlockedUser by mutableStateOf<String?>(null)
    private data class Request(val userId: String, val action: LockAction)

    private var pending by mutableStateOf<Request?>(null)
    val authenticating get() = pending != null

    fun isLocked(userId: String) = enabled && unlockedUser != userId

    fun updateDeviceSecurity(secure: Boolean) {
        if (deviceSecure && !secure) lock()
        deviceSecure = secure
    }

    fun onBackground() {
        backgroundSince = elapsedRealtime()
    }

    fun onForeground() {
        val leftAt = backgroundSince ?: return
        backgroundSince = null
        if (elapsedRealtime() - leftAt >= BACKGROUND_TIMEOUT_MS) lock()
        if (!authenticating) promptOnReturn = true
    }

    fun lock() {
        unlockedUser = null
        promptOnReturn = true
        error = null
    }

    fun onGoogleSignIn(userId: String) {
        if (enabled && !deviceSecure) unlockedUser = userId
    }

    fun request(userId: String, action: LockAction, launch: (LockAction) -> Unit) {
        if (authenticating) return
        error = null
        if (!deviceSecure) {
            // Only a fresh Google sign-in can reach Profile without a phone lock.
            if (action == LockAction.DISABLE && unlockedUser == userId) updatePreference(false)
            return
        }
        promptOnReturn = false
        pending = Request(userId, action)
        launch(action)
    }

    fun complete(success: Boolean, message: String? = null) {
        val request = pending ?: return
        pending = null
        if (!success) {
            error = message
            return
        }
        unlockedUser = request.userId
        when (request.action) {
            LockAction.ENABLE -> updatePreference(true)
            LockAction.DISABLE -> updatePreference(false)
            LockAction.UNLOCK -> Unit
        }
    }

    private fun updatePreference(value: Boolean) {
        saveEnabled(value)
        enabled = value
    }
}
