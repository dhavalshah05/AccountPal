package dev.cwd.accountpal.ui.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.ui.components.FormError
import dev.cwd.accountpal.ui.components.FormLayout
import dev.cwd.accountpal.ui.components.SelectionField
import dev.cwd.accountpal.ui.components.focusOnOpen
import dev.cwd.accountpal.ui.components.formFieldColors
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics

@Composable
internal fun AccountForm(
    name: String,
    type: AccountType?,
    usage: AccountUsage,
    enabled: Boolean,
    saving: Boolean,
    canSave: Boolean,
    error: String?,
    onBack: () -> Unit,
    onType: (AccountType) -> Unit,
    onUsage: (AccountUsage) -> Unit,
    onEnabled: (Boolean) -> Unit,
    onSave: () -> Unit,
    onName: ((String) -> Unit)? = null,
    nameError: String? = null,
    typeRequired: Boolean = false,
) {
    val focus = LocalFocusManager.current
    val title = if (onName == null) "Edit account" else "New account"
    FormLayout(title, !saving, onBack) {
        OutlinedTextField(
            value = name,
            onValueChange = onName ?: {},
            readOnly = onName == null,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth().focusOnOpen(onName != null),
            singleLine = true,
            label = { Text("Account name") },
            placeholder = { Text("e.g. Wallet") },
            isError = nameError != null,
            supportingText = if (nameError != null) { { FormError(nameError) } } else null,
            shape = MaterialTheme.shapes.medium,
            colors = formFieldColors(),
        )
        AccountChoice(
            label = "Account type",
            selected = type,
            options = AccountType.entries,
            labelOf = AccountType::label,
            enabled = !saving,
            error = if (typeRequired) "Choose an account type." else null,
            onSelect = onType,
        )
        AccountChoice(
            label = "Allowed for",
            selected = usage,
            options = listOf(AccountUsage.CREDIT_AND_DEBIT, AccountUsage.CREDIT_ONLY, AccountUsage.DEBIT_ONLY),
            labelOf = AccountUsage::label,
            enabled = !saving,
            onSelect = onUsage,
        )
        AccountEnabled(enabled, !saving, onEnabled)
        if (error != null) FormError(error)
        Button(
            onClick = {
                focus.clearFocus()
                onSave()
            },
            enabled = canSave,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text(if (saving) "Saving…" else "Save account") }
    }
}

@Composable
private fun AccountEnabled(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalAppHaptics.current
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .toggleable(checked, enabled, Role.Switch) {
                    haptics.toggle(it)
                    onChange(it)
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Enabled", style = MaterialTheme.typography.titleMedium)
                Text("Available for new transactions", style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Any> AccountChoice(
    label: String,
    selected: T?,
    options: List<T>,
    labelOf: (T) -> String,
    enabled: Boolean,
    error: String? = null,
    onSelect: (T) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    var open by rememberSaveable { mutableStateOf(false) }
    SelectionField(
        label = label,
        value = selected?.let(labelOf) ?: "Choose type",
        icon = R.drawable.ic_dropdown,
        enabled = enabled,
        error = error,
        onClick = { open = true },
    )
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).selectableGroup()) {
            Text(label, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp))
            options.forEach { option ->
                val active = option == selected
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .selectable(active, role = Role.RadioButton) {
                            if (!active) haptics.selection()
                            onSelect(option)
                            open = false
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(labelOf(option), Modifier.weight(1f))
                    RadioButton(selected = active, onClick = null)
                }
            }
        }
    }
}
