package dev.cwd.accountpal.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.cwd.accountpal.feature.auth.AuthScreenState
import dev.cwd.accountpal.ui.Brand
import dev.cwd.accountpal.ui.auth.message

@Composable
internal fun LockScreen(lock: AppLock, auth: AuthScreenState, logout: () -> Unit, unlock: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Brand()
        Text("AccountPal is locked", style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
        if (lock.deviceSecure) {
            UnlockPrompt(lock, unlock)
        } else {
            Text(
                "Your phone has no screen lock. Set one in Android Settings or sign out and sign back in with Google.",
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = logout, enabled = !auth.isLoggingOut) {
                Text(if (auth.isLoggingOut) "Signing out…" else "Sign out to continue")
            }
        }
        val error = lock.error ?: auth.error?.message()
        if (error != null) Text(error, color = colors.error)
    }
}

@Composable
private fun UnlockPrompt(lock: AppLock, unlock: () -> Unit) {
    if (lock.authenticating) return
    if (!lock.promptOnReturn) {
        Button(onClick = unlock) { Text("Unlock") }
        return
    }

    // Android can reject a prompt while the returning window is still gaining focus.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (state == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused) {
        LaunchedEffect(Unit) { unlock() }
    }
}
