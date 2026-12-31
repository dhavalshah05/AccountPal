package dev.cwd.accountpal.ui.transactions.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.feature.transactions.form.TransactionAccountsState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.ui.components.AccountPickerSheet
import dev.cwd.accountpal.ui.components.CalendarDialog
import dev.cwd.accountpal.ui.components.DeferredContent
import dev.cwd.accountpal.ui.components.FormError
import dev.cwd.accountpal.ui.components.SelectionField
import dev.cwd.accountpal.ui.components.formFieldColors
import dev.cwd.accountpal.ui.components.revealModifier
import dev.cwd.accountpal.ui.formatting.dateFromPicker
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.formatting.pickerMillis
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.message
import kotlinx.datetime.LocalDate

@Composable
internal fun AmountField(
    amount: String,
    enabled: Boolean,
    invalid: Boolean,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = amount,
        onValueChange = onChange,
        enabled = enabled,
        label = { Text("Amount") },
        placeholder = { Text("0") },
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
        modifier = modifier.fillMaxWidth(),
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
    val haptics = LocalAppHaptics.current
    if (open) {
        CalendarDialog(date?.pickerMillis(), onDismiss = { open = false }) {
            val selected = dateFromPicker(it)
            if (date != selected) haptics.selection()
            onDate(selected)
            open = false
        }
    }
}

@Composable
internal fun AccountFields(
    state: TransactionFormScreenState,
    presentation: DeferredContent,
    enabled: Boolean,
    onCredit: (String) -> Unit,
    onDebit: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val reveal = presentation.revealModifier()
    val accounts = state.accounts.takeIf { presentation == DeferredContent.VISIBLE }
    when (accounts) {
        null, TransactionAccountsState.Loading -> PendingAccountFields(state, presentation)
        is TransactionAccountsState.Error -> Column(
            modifier = reveal.heightIn(min = 148.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            FormError(accounts.error.message())
            TextButton(onClick = onRetry, enabled = enabled) { Text("Retry") }
        }
        is TransactionAccountsState.Loaded -> {
            val original = (state.mode as? TransactionFormMode.Edit)?.original
            AccountField(
                label = "Credit account",
                accounts = state.creditAccounts,
                selected = state.selectedCreditAccount,
                originalName = original?.creditAccountName,
                reveal = reveal,
                enabled = enabled,
                invalid = state.errors.creditAccount != null,
                onSelect = onCredit,
            )
            AccountField(
                label = "Debit account",
                accounts = state.debitAccounts,
                selected = state.selectedDebitAccount,
                originalName = original?.debitAccountName,
                reveal = reveal,
                enabled = enabled,
                invalid = state.errors.debitAccount != null,
                onSelect = onDebit,
            )
        }
    }
}

@Composable
private fun PendingAccountFields(state: TransactionFormScreenState, presentation: DeferredContent) {
    val original = (state.mode as? TransactionFormMode.Edit)?.original
    val credit = remember { original?.takeIf { it.creditAccountId == state.data.creditAccountId } }
    val debit = remember { original?.takeIf { it.debitAccountId == state.data.debitAccountId } }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PendingAccountField("Credit account", credit?.creditAccountName)
            PendingAccountField("Debit account", debit?.debitAccountName)
        }
        if (presentation == DeferredContent.PLACEHOLDER) {
            LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Loading accounts" })
        }
    }
}

@Composable
private fun PendingAccountField(label: String, name: String?) {
    SelectionField(
        label = label,
        value = name.orEmpty(),
        icon = R.drawable.ic_dropdown,
        enabled = false,
        error = null,
        onClick = {},
    )
}

@Composable
private fun AccountField(
    label: String,
    accounts: List<Account>,
    selected: Account?,
    originalName: String?,
    reveal: Modifier,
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
        valueModifier = if (originalName != null && originalName == selected?.name) Modifier else reveal,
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
