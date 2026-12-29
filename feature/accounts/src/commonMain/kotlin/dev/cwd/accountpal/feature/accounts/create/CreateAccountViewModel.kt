package dev.cwd.accountpal.feature.accounts.create

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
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

/** Call from the UI thread. Each form owns one instance until it closes. */
class CreateAccountViewModel internal constructor(
    private val repository: AccountsRepository,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(repository: AccountsRepository) : this(repository, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(CreateAccountScreenState())
    val state = mutableState.asStateFlow()

    private val canEdit get() = scope.isActive && state.value.status == CreateAccountStatus.EDITING

    fun onNameChanged(name: String) {
        if (!canEdit) return
        mutableState.value = state.value.copy(name = name, nameError = null, submissionError = null)
    }

    fun onAccountTypeSelected(type: AccountType) {
        if (!canEdit) return
        mutableState.value = state.value.copy(selectedType = type, showTypeRequiredError = false, submissionError = null)
    }

    fun onEnabledChanged(enabled: Boolean) {
        if (!canEdit) return
        mutableState.value = state.value.copy(enabled = enabled, submissionError = null)
    }

    fun onUsageChanged(usage: AccountUsage) {
        if (!canEdit) return
        mutableState.value = state.value.copy(usage = usage, submissionError = null)
    }

    fun save() {
        if (!canEdit) return
        val form = state.value
        val type = form.selectedType
        if (type == null) {
            mutableState.value = form.copy(showTypeRequiredError = true)
            return
        }

        val account = CreateAccount(form.name, type, form.enabled, form.usage)
        val error = account.validate()
        if (error != null) {
            mutableState.value = form.copy(nameError = error)
            return
        }
        submit(account)
    }

    private fun submit(account: CreateAccount) {
        val form = state.value.copy(nameError = null, submissionError = null)
        mutableState.value = form.copy(status = CreateAccountStatus.SAVING)
        scope.launch {
            val result = repository.createAccount(account)
            ensureActive()
            mutableState.value = when (result) {
                is RepositoryResult.Success -> form.copy(status = CreateAccountStatus.SAVED)
                is RepositoryResult.Failure -> form.copy(nameError = result.error)
                is RepositoryResult.CommonFailure -> form.copy(submissionError = result.error)
            }
        }
    }

    fun requestClose() {
        if (!canEdit) return
        val status = if (state.value.isDirty) CreateAccountStatus.CONFIRM_DISCARD else CreateAccountStatus.DISCARDED
        mutableState.value = state.value.copy(status = status)
    }

    fun keepEditing() {
        if (!scope.isActive || state.value.status != CreateAccountStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = CreateAccountStatus.EDITING)
    }

    fun discardChanges() {
        if (!scope.isActive || state.value.status != CreateAccountStatus.CONFIRM_DISCARD) return
        mutableState.value = state.value.copy(status = CreateAccountStatus.DISCARDED)
    }

    override fun close() {
        scope.cancel()
    }
}
