package dev.cwd.accountpal.ui.lock

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.biometric.registerForAuthenticationResult

internal class DeviceAuthentication(
    private val activity: ComponentActivity,
    private val lock: AppLock,
) {
    private var confirmingCredential = false
    private val keyguard = activity.getSystemService(KeyguardManager::class.java)
    val secure get() = keyguard.isDeviceSecure

    private val credential = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        lock.complete(it.resultCode == Activity.RESULT_OK)
    }
    private val prompt = activity.registerForAuthenticationResult { result ->
        when (result) {
            is AuthenticationResult.Success -> lock.complete(true)
            is AuthenticationResult.CustomFallbackSelected -> confirmScreenLock()
            is AuthenticationResult.Error -> handleError(result)
        }
    }

    fun launch(action: LockAction) {
        confirmingCredential = false
        // Android 9 and 10 cannot combine Class 3 biometrics with device credentials.
        if (Build.VERSION.SDK_INT in 28..29) {
            launchWithSeparateFallback(action)
            return
        }
        prompt.launch(AuthenticationRequest.biometricRequest(action.title, Biometric.Fallback.DeviceCredential) {
            setMinStrength(Biometric.Strength.Class3())
        })
    }

    private fun launchWithSeparateFallback(action: LockAction) {
        val manager = BiometricManager.from(activity)
        if (manager.canAuthenticate(BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) {
            confirmScreenLock()
            return
        }
        val fallback = Biometric.Fallback.CustomOption("Use screen lock")
        prompt.launch(AuthenticationRequest.biometricRequest(action.title, fallback) {
            setMinStrength(Biometric.Strength.Class3())
        })
    }

    private fun handleError(result: AuthenticationResult.Error) {
        if (confirmingCredential) {
            lock.complete(false, result.errString.toString())
            return
        }
        when (result.errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> lock.complete(false)
            BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
            BiometricPrompt.ERROR_HW_UNAVAILABLE, BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_HW_NOT_PRESENT -> confirmScreenLock()
            else -> lock.complete(false, result.errString.toString())
        }
    }

    @Suppress("DEPRECATION")
    private fun confirmScreenLock() {
        confirmingCredential = true
        if (Build.VERSION.SDK_INT >= 30) {
            prompt.launch(AuthenticationRequest.credentialRequest("Unlock AccountPal") {})
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent("Unlock AccountPal", null)
        if (intent == null) lock.complete(false, "Screen lock unavailable.") else credential.launch(intent)
    }
}
