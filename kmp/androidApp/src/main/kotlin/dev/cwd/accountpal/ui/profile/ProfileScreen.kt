package dev.cwd.accountpal.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.haptics.LocalHapticPreferences
import dev.cwd.accountpal.ui.lock.AppLock
import dev.cwd.accountpal.ui.lock.LockAction
import dev.cwd.accountpal.ui.theme.ThemePreference
import dev.cwd.accountpal.workspace.initial

@Composable
internal fun ProfileScreen(
    user: User,
    lock: AppLock,
    authenticate: (LockAction) -> Unit,
    selected: ThemePreference,
    onSelect: (ThemePreference) -> Unit,
    signingOut: Boolean,
    error: String?,
    onBack: () -> Unit,
    onLogout: () -> Unit,
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, enabled = !signingOut) {
                Icon(painterResource(R.drawable.ic_back), "Back", tint = colors.onBackground)
            }
            Text("Profile", style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
        }
        Column(
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            AccountDetails(user)
            AppearancePicker(selected, onSelect)
            Preferences(lock, signingOut) { action -> lock.request(user.googleId, action, authenticate) }
            if (error != null) Text(error, color = colors.error)
            OutlinedButton(
                onClick = { confirm = true },
                enabled = !signingOut,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
            ) {
                Icon(painterResource(R.drawable.ic_logout), null, Modifier.size(20.dp), tint = colors.error)
                Text(if (signingOut) "Signing out…" else "Sign out", Modifier.padding(start = 10.dp), color = colors.error)
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Sign out of AccountPal?") },
            text = { Text("Your ledger will be here when you return.") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    onLogout()
                }) { Text("Sign out") }
            },
        )
    }
}

@Composable
private fun AccountDetails(user: User) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().background(colors.primaryContainer).padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).background(colors.primary, CircleShape), Alignment.Center) {
                    Text(user.initial(), color = colors.onPrimary, style = MaterialTheme.typography.titleLarge)
                }
                Column {
                    Text("Google account", color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
                    SelectionContainer {
                        Text(user.email?.takeIf { it.isNotBlank() } ?: "Email unavailable",
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            HorizontalDivider()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text("Google user ID", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SelectionContainer { Text(user.googleId, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun Preferences(lock: AppLock, signingOut: Boolean, request: (LockAction) -> Unit) {
    val preferences = LocalHapticPreferences.current
    val haptics = LocalAppHaptics.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Preferences", color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
        PreferenceSwitch("Haptic feedback", "Feel taps when selecting and confirming actions.", preferences.enabled) {
            preferences.setFeedbackEnabled(it)
            if (it) haptics.toggle(true)
        }
        val description = when {
            lock.deviceSecure -> "Use your fingerprint or screen lock at startup and after 5 minutes in the background."
            lock.enabled -> "Set a phone screen lock to use it instead of signing in again with Google."
            else -> "Set a PIN, pattern or password in Android Settings to turn on App Lock."
        }
        PreferenceSwitch(
            "App Lock", description, lock.enabled,
            enabled = (lock.deviceSecure || lock.enabled) && !signingOut && !lock.authenticating,
        ) {
            request(if (it) LockAction.ENABLE else LockAction.DISABLE)
        }
        lock.error?.let { Text(it, color = colors.error) }
    }
}

@Composable
private fun PreferenceSwitch(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onBackground, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun AppearancePicker(selected: ThemePreference, onSelect: (ThemePreference) -> Unit) {
    val haptics = LocalAppHaptics.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Appearance", color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemePreference.entries.forEach { option ->
                val active = selected == option
                val tint = if (active) colors.primary else colors.onSurfaceVariant
                Surface(
                    modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                        .selectable(active, role = Role.RadioButton) {
                            if (!active) {
                                haptics.selection()
                                onSelect(option)
                            }
                        },
                    shape = MaterialTheme.shapes.medium,
                    color = if (active) colors.primaryContainer else colors.surface,
                    border = BorderStroke(1.dp, if (active) colors.primary else colors.outlineVariant),
                ) {
                    Column(
                        Modifier.padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(painterResource(option.icon()), null, tint = tint)
                        Text(option.label, style = MaterialTheme.typography.labelLarge, color = tint)
                    }
                }
            }
        }
    }
}

private fun ThemePreference.icon() = when (this) {
    ThemePreference.SYSTEM -> R.drawable.ic_system
    ThemePreference.LIGHT -> R.drawable.ic_light
    ThemePreference.DARK -> R.drawable.ic_dark
}
