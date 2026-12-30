package dev.cwd.accountpal.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.feature.accounts.create.CreateAccountStatus
import dev.cwd.accountpal.feature.accounts.create.CreateAccountViewModel
import dev.cwd.accountpal.feature.accounts.edit.EditAccountScreenState
import dev.cwd.accountpal.feature.accounts.edit.EditAccountStatus
import dev.cwd.accountpal.feature.accounts.edit.EditAccountViewModel
import dev.cwd.accountpal.ui.components.DiscardChangesDialog
import dev.cwd.accountpal.ui.haptics.actionFeedback
import dev.cwd.accountpal.ui.message

@Composable
internal fun AccountFormRoute(original: Account?, repository: AccountsRepository, onClose: (saved: Boolean) -> Unit) {
    if (original == null) {
        CreateAccountRoute(repository, onClose)
    } else {
        EditAccountRoute(original, repository, onClose)
    }
}

@Composable
private fun CreateAccountRoute(repository: AccountsRepository, onClose: (Boolean) -> Unit) {
    val model = viewModel { CreateAccountViewModel(repository) }
    val submit = actionFeedback(model.state, busy = { it.status == CreateAccountStatus.SAVING }) {
        if (it.status == CreateAccountStatus.SAVED) success() else reject()
    }
    val state by model.state.collectAsStateWithLifecycle()
    BackHandler { model.requestClose() }
    AccountForm(
        name = state.name,
        type = state.selectedType,
        usage = state.usage,
        enabled = state.enabled,
        saving = state.status == CreateAccountStatus.SAVING,
        canSave = state.status == CreateAccountStatus.EDITING,
        error = state.submissionError?.message(),
        onBack = model::requestClose,
        onName = model::onNameChanged,
        onType = model::onAccountTypeSelected,
        onUsage = model::onUsageChanged,
        onEnabled = model::onEnabledChanged,
        onSave = { submit(model::save) },
        nameError = state.nameError?.message(),
        typeRequired = state.showTypeRequiredError,
    )
    when (state.status) {
        CreateAccountStatus.CONFIRM_DISCARD -> DiscardChangesDialog(model::keepEditing, model::discardChanges)
        CreateAccountStatus.SAVED -> LaunchedEffect(Unit) { onClose(true) }
        CreateAccountStatus.DISCARDED -> LaunchedEffect(Unit) { onClose(false) }
        CreateAccountStatus.EDITING, CreateAccountStatus.SAVING -> Unit
    }
}

@Composable
private fun EditAccountRoute(original: Account, repository: AccountsRepository, onClose: (Boolean) -> Unit) {
    val model = viewModel { EditAccountViewModel(original, repository) }
    val submit = actionFeedback(model.state, busy = { it.status == EditAccountStatus.SAVING }) {
        when (it.status) {
            EditAccountStatus.SAVED -> success()
            EditAccountStatus.CONFIRM_TYPE_CHANGE -> Unit
            else -> reject()
        }
    }
    val state by model.state.collectAsStateWithLifecycle()
    BackHandler { model.requestClose() }
    AccountForm(
        name = state.original.name,
        type = state.selectedType,
        usage = state.usage,
        enabled = state.enabled,
        saving = state.status == EditAccountStatus.SAVING,
        canSave = state.canSave,
        error = state.submissionError?.message() ?: state.accountError?.message(),
        onBack = model::requestClose,
        onType = model::onAccountTypeSelected,
        onUsage = model::onUsageChanged,
        onEnabled = model::onEnabledChanged,
        onSave = { submit(model::save) },
    )
    when (state.status) {
        EditAccountStatus.CONFIRM_TYPE_CHANGE -> ConfirmTypeChange(state, model::cancelTypeChange) {
            submit(model::confirmTypeChange)
        }
        EditAccountStatus.CONFIRM_DISCARD -> DiscardChangesDialog(model::keepEditing, model::discardChanges)
        EditAccountStatus.CONFLICT -> AccountConflict(state, model::requestClose)
        EditAccountStatus.SAVED -> LaunchedEffect(Unit) { onClose(true) }
        EditAccountStatus.DISCARDED -> LaunchedEffect(Unit) { onClose(false) }
        EditAccountStatus.EDITING, EditAccountStatus.SAVING -> Unit
    }
}

@Composable
private fun ConfirmTypeChange(state: EditAccountScreenState, cancel: () -> Unit, confirm: () -> Unit) {
    val original = state.original
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("Change account type?") },
        text = {
            Text(
                "Change ${original.name} from ${original.accountType.label()} to ${state.selectedType.label()}?\n\n" +
                    "This will recalculate past reports. Your transactions will stay unchanged.",
            )
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
        confirmButton = { Button(onClick = confirm) { Text("Confirm change") } },
    )
}

@Composable
private fun AccountConflict(state: EditAccountScreenState, close: () -> Unit) {
    val error = state.accountError ?: AccountError.ACCOUNT_CONFLICT
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (error == AccountError.ACCOUNT_NOT_FOUND) "Account unavailable" else "Account has changed") },
        text = { Text("${state.original.name} — ${error.message()}") },
        confirmButton = { Button(onClick = close) { Text("Close") } },
    )
}
