package dev.cwd.accountpal.feature.accounts.edit

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Call from the UI thread. Keep the original account until the editor closes. */
class EditAccountViewModel internal constructor(
    account: Account,
    private val repository: AccountsRepository,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(account: Account, repository: AccountsRepository) : this(account, repository, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(EditAccountScreenState(account))
    val state = mutableState.asStateFlow()

    private fun isActiveIn(status: EditAccountStatus) = scope.isActive && state.value.status == status

    private fun edit(draft: EditAccountScreenState) {
        if (!isActiveIn(EditAccountStatus.EDITING)) return
        mutableState.value = draft.copy(accountError = null, submissionError = null)
    }

    fun onAccountTypeSelected(type: AccountType) {
        edit(state.value.copy(selectedType = type))
    }

    fun onUsageChanged(usage: AccountUsage) {
        edit(state.value.copy(usage = usage))
    }

    fun onEnabledChanged(enabled: Boolean) {
        edit(state.value.copy(enabled = enabled))
    }

    fun save() {
        if (!scope.isActive || !state.value.canSave) return
        if (state.value.hasTypeChanged) {
            mutableState.value = state.value.copy(status = EditAccountStatus.CONFIRM_TYPE_CHANGE)
            return
        }
        submit()
    }

    fun confirmTypeChange() {
        if (!isActiveIn(EditAccountStatus.CONFIRM_TYPE_CHANGE)) return
        submit()
    }

    fun cancelTypeChange() {
        if (!isActiveIn(EditAccountStatus.CONFIRM_TYPE_CHANGE)) return
        mutableState.value = state.value.copy(status = EditAccountStatus.EDITING)
    }

    private fun submit() {
        val form = state.value.copy(status = EditAccountStatus.SAVING, accountError = null, submissionError = null)
        val changes = UpdateAccount(
            accountType = form.selectedType,
            previousType = form.original.accountType,
            enabled = form.enabled,
            usage = form.usage,
        )
        mutableState.value = form
        scope.launch {
            val result = repository.updateAccount(form.original.id, changes)
            ensureActive()
            mutableState.value = when (result) {
                is RepositoryResult.Success -> form.copy(status = EditAccountStatus.SAVED)
                is RepositoryResult.Failure -> updateFailed(form, result.error)
                is RepositoryResult.CommonFailure -> form.copy(
                    status = EditAccountStatus.EDITING,
                    submissionError = result.error,
                )
            }
        }
    }

    private fun updateFailed(form: EditAccountScreenState, error: AccountError): EditAccountScreenState {
        val status = when (error) {
            AccountError.ACCOUNT_CONFLICT, AccountError.ACCOUNT_NOT_FOUND -> EditAccountStatus.CONFLICT
            AccountError.EMPTY_NAME, AccountError.DUPLICATE_NAME -> EditAccountStatus.EDITING
        }
        return form.copy(status = status, accountError = error)
    }

    fun requestClose() {
        if (isActiveIn(EditAccountStatus.CONFLICT)) {
            mutableState.value = state.value.copy(status = EditAccountStatus.DISCARDED)
            return
        }
        if (!isActiveIn(EditAccountStatus.EDITING)) return
        val status = if (state.value.isDirty) EditAccountStatus.CONFIRM_DISCARD else EditAccountStatus.DISCARDED
        mutableState.value = state.value.copy(status = status)
    }

    fun keepEditing() {
        if (!isActiveIn(EditAccountStatus.CONFIRM_DISCARD)) return
        mutableState.value = state.value.copy(status = EditAccountStatus.EDITING)
    }

    fun discardChanges() {
        if (!isActiveIn(EditAccountStatus.CONFIRM_DISCARD)) return
        mutableState.value = state.value.copy(status = EditAccountStatus.DISCARDED)
    }

    override fun close() {
        scope.cancel()
    }
}
