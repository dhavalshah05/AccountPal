package dev.cwd.accountpal.ui.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Observe only a user-initiated attempt. A restored screen or a later refresh must stay silent.
@Composable
internal fun <State> actionFeedback(
    state: StateFlow<State>,
    busy: (State) -> Boolean,
    result: AppHaptics.(State) -> Unit,
): (action: () -> Unit) -> Unit {
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    return { action ->
        if (!busy(state.value)) {
            action()
            scope.launch {
                val outcome = state.first { !busy(it) }
                haptics.result(outcome)
            }
        }
    }
}
