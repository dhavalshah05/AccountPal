package dev.cwd.accountpal.ui.transactions.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.feature.transactions.form.TransactionAccountsState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormStatus
import dev.cwd.accountpal.ui.components.DeferredContent
import dev.cwd.accountpal.ui.components.FormError
import dev.cwd.accountpal.ui.components.FormLayout
import dev.cwd.accountpal.ui.components.focusOnOpen
import dev.cwd.accountpal.ui.components.formFieldColors
import dev.cwd.accountpal.ui.components.rememberDeferredContent
import dev.cwd.accountpal.ui.message
import kotlinx.datetime.LocalDate

@Composable
internal fun TransactionFormScreen(
    state: TransactionFormScreenState,
    onBack: () -> Unit,
    onAmount: (String) -> Unit,
    onDate: (LocalDate) -> Unit,
    onCredit: (String) -> Unit,
    onDebit: (String) -> Unit,
    onDescription: (String) -> Unit,
    onRetryAccounts: () -> Unit,
    onSave: () -> Unit,
    onRemember: (Boolean) -> Unit,
    onConfirmDuplicate: (Boolean) -> Unit,
) {
    val enabled = state.status == TransactionFormStatus.EDITING
    val presentation = rememberDeferredContent(state.accounts == TransactionAccountsState.Loading)
    val accountsReady = presentation == DeferredContent.VISIBLE && state.accounts is TransactionAccountsState.Loaded
    val focus = LocalFocusManager.current
    val title = when {
        state.review != null -> "Review expense"
        state.isEditingExistingTransaction -> "Edit transaction"
        else -> "New transaction"
    }
    FormLayout(title, enabled, onBack) {
        state.review?.let { ReviewHeader(it) }
        AmountField(
            state.data.amount, enabled, state.errors.amount != null, onAmount,
            modifier = Modifier.focusOnOpen(state.mode is TransactionFormMode.Create),
        )
        TransactionDateField(state.data.date, enabled, state.errors.dateRequired, onDate)
        AccountFields(state, presentation, enabled, onCredit, onDebit, onRetryAccounts)
        OutlinedTextField(
            value = state.data.description,
            onValueChange = onDescription,
            enabled = enabled,
            label = { Text("Description (optional)") },
            minLines = 3,
            colors = formFieldColors(),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        state.review?.let { ReviewOptions(it, state, accountsReady, enabled, onRemember, onConfirmDuplicate) }
        state.submissionError?.let { FormError(it.message()) }
        state.errors.transaction?.let { FormError(it.formMessage()) }
        Button(
            onClick = {
                focus.clearFocus()
                onSave()
            },
            enabled = accountsReady && state.canSave,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(state.saveLabel())
        }
    }
}

private fun TransactionFormScreenState.saveLabel() = when {
    status == TransactionFormStatus.SAVING -> "Saving…"
    review != null -> "Approve expense"
    isEditingExistingTransaction -> "Save changes"
    else -> "Save transaction"
}

internal fun TransactionError.formMessage() = when (this) {
    TransactionError.TRANSACTION_CONFLICT -> "This transaction changed. Return to Transactions and reopen it to review the latest details."
    TransactionError.TRANSACTION_NOT_FOUND -> "This transaction no longer exists. Return to Transactions."
    else -> "Couldn’t save this transaction. Please review the details."
}
