package dev.cwd.accountpal.ui.transactions.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.feature.transactions.form.TransactionAccountsState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.ui.components.AccountPickerSheet
import dev.cwd.accountpal.ui.components.CalendarDialog
import dev.cwd.accountpal.ui.formatting.dateFromPicker
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.formatting.pickerMillis
import dev.cwd.accountpal.ui.message
import kotlinx.datetime.LocalDate

@Composable
internal fun formFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)

@Composable
internal fun AmountField(amount: String, enabled: Boolean, invalid: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = amount,
        onValueChange = onChange,
        enabled = enabled,
        label = { Text("Amount") },
        placeholder = { Text("0.00") },
        prefix = { Text("₹ ", style = MaterialTheme.typography.headlineSmall) },
        singleLine = true,
        colors = formFieldColors(),
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = invalid,
        supportingText = if (invalid) {
            { FormError("Enter a positive amount with up to two decimal places.") }
        } else null,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun TransactionDateField(date: LocalDate?, enabled: Boolean, required: Boolean, onDate: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SelectionField(
        label = "Transaction date",
        value = date?.label() ?: "Choose a date",
        icon = R.drawable.ic_calendar,
        enabled = enabled,
        error = if (required) "Choose a transaction date." else null,
        onClick = { open = true },
    )
    if (open) {
        CalendarDialog(date?.pickerMillis(), onDismiss = { open = false }) {
            onDate(dateFromPicker(it))
            open = false
        }
    }
}

@Composable
internal fun AccountFields(
    state: TransactionFormScreenState,
    enabled: Boolean,
    onCredit: (String) -> Unit,
    onDebit: (String) -> Unit,
    onRetry: () -> Unit,
) {
    when (val accounts = state.accounts) {
        TransactionAccountsState.Loading -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Loading accounts…")
        }
        is TransactionAccountsState.Error -> Column {
            FormError(accounts.error.message())
            TextButton(onClick = onRetry, enabled = enabled) { Text("Retry") }
        }
        is TransactionAccountsState.Loaded -> {
            AccountField("Credit account", state.creditAccounts, state.selectedCreditAccount,
                enabled, state.errors.creditAccount != null, onCredit)
            AccountField("Debit account", state.debitAccounts, state.selectedDebitAccount,
                enabled, state.errors.debitAccount != null, onDebit)
        }
    }
}

@Composable
private fun AccountField(
    label: String,
    accounts: List<Account>,
    selected: Account?,
    enabled: Boolean,
    invalid: Boolean,
    onSelect: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val error = when {
        accounts.isEmpty() -> "No eligible ${label.lowercase()} is available."
        invalid -> "Select a ${label.lowercase()}."
        else -> null
    }
    SelectionField(
        label = label,
        value = selected?.name ?: "Choose an account",
        icon = R.drawable.ic_dropdown,
        enabled = enabled && accounts.isNotEmpty(),
        error = error,
        onClick = { open = true },
    )
    if (open) {
        AccountPickerSheet(
            title = label,
            accounts = accounts,
            selectedId = selected?.id,
            onSelect = {
                onSelect(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun SelectionField(
    label: String,
    value: String,
    icon: Int,
    enabled: Boolean,
    error: String?,
    onClick: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = {
                focus.clearFocus()
                onClick()
            },
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            color = colors.surface,
            border = BorderStroke(1.dp, if (error != null) colors.error else colors.outlineVariant),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.titleMedium)
                }
                Icon(painterResource(icon), null, Modifier.size(20.dp), tint = colors.primary)
            }
        }
        if (error != null) FormError(error)
    }
}

@Composable
internal fun FormError(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}
