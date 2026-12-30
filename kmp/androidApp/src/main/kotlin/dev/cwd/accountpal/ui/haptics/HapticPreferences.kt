package dev.cwd.accountpal.ui.haptics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.edit

internal val LocalHapticPreferences = staticCompositionLocalOf<HapticPreferences> {
    error("Haptic preferences must be provided by AccountPalApp")
}

internal class HapticPreferences(context: Context) {
    private val storage = context.getSharedPreferences("haptics", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(storage.getBoolean("enabled", true))
        private set

    fun setFeedbackEnabled(value: Boolean) {
        enabled = value
        storage.edit { putBoolean("enabled", value) }
    }
}
