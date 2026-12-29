package dev.cwd.accountpal.ui.transactions.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.feature.transactions.form.TransactionFormStatus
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
) {
    val enabled = state.status == TransactionFormStatus.EDITING
    val focus = LocalFocusManager.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding().imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FormHeader(state.isEditingExistingTransaction, enabled, onBack)
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AmountField(state.data.amount, enabled, state.errors.amount != null, onAmount)
                TransactionDateField(state.data.date, enabled, state.errors.dateRequired, onDate)
                AccountFields(state, enabled, onCredit, onDebit, onRetryAccounts)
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
                state.submissionError?.let { FormError(it.message()) }
                state.errors.transaction?.let { FormError(it.formMessage()) }
                Button(
                    onClick = {
                        focus.clearFocus()
                        onSave()
                    },
                    enabled = state.canSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(state.saveLabel())
                }
            }
        }
    }
}

private fun TransactionFormScreenState.saveLabel() = when {
    status == TransactionFormStatus.SAVING -> "Saving…"
    isEditingExistingTransaction -> "Save changes"
    else -> "Save transaction"
}

@Composable
private fun FormHeader(editing: Boolean, enabled: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_back), "Back")
        }
        Text(
            if (editing) "Edit transaction" else "New transaction",
            style = MaterialTheme.typography.headlineSmall,
        )
    }
}

internal fun TransactionError.formMessage() = when (this) {
    TransactionError.TRANSACTION_CONFLICT -> "This transaction changed. Return to Transactions and reopen it to review the latest details."
    TransactionError.TRANSACTION_NOT_FOUND -> "This transaction no longer exists. Return to Transactions."
    else -> "Couldn’t save this transaction. Please review the details."
}
