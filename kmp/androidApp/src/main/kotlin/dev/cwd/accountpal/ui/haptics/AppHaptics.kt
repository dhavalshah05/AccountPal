package dev.cwd.accountpal.ui.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

internal val LocalAppHaptics = staticCompositionLocalOf { AppHaptics {} }

internal class AppHaptics(private val perform: (HapticFeedbackType) -> Unit) {
    fun selection() = perform(HapticFeedbackType.SegmentTick)
    fun toggle(on: Boolean) = perform(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    fun success() = perform(HapticFeedbackType.Confirm)
    fun reject() = perform(HapticFeedbackType.Reject)
    fun gestureThreshold() = perform(HapticFeedbackType.GestureThresholdActivate)
}

@Composable
internal fun ProvideAppHaptics(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { HapticPreferences(context) }
    val feedback = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = remember(preferences, feedback, lifecycle) {
        AppHaptics { type ->
            if (preferences.enabled && lifecycle.currentState == Lifecycle.State.RESUMED) {
                feedback.performHapticFeedback(type)
            }
        }
    }
    CompositionLocalProvider(
        LocalHapticPreferences provides preferences,
        LocalAppHaptics provides haptics,
        content = content,
    )
}
