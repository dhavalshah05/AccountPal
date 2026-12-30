package dev.cwd.accountpal.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class InboxViewModel(
    private val inbox: InboxRepository,
    private val accounts: AccountsRepository,
    private val pending: PendingAlertsRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    private val mutableState = MutableStateFlow(InboxScreenState())
    val state = mutableState.asStateFlow()
    private var visible = false
    private var poll: Job? = null
    private var loading = false
    private var refreshAgain = false
    private var accountLoad: Job? = null

    init {
        viewModelScope.launch { pending.pendingCount.collect { update(state.value.copy(pendingUploadCount = it)) } }
        viewModelScope.launch { pending.notice.collect { update(state.value.copy(notice = it)) } }
        viewModelScope.launch { inbox.inboxChanges.collect { invalidate() } }
        viewModelScope.launch {
            accounts.accountChanges.collect {
                if (visible) loadAccounts()
                invalidate()
            }
        }
    }

    private fun update(value: InboxScreenState) {
        mutableState.value = value
    }

    fun setVisible(value: Boolean) {
        if (visible == value) return
        visible = value
        poll?.cancel()
        if (visible) refresh()
    }

    fun refresh() {
        if (!visible || !viewModelScope.isActive) return
        loadAccounts()
        invalidate(showProgress = true)
    }

    private fun loadAccounts() {
        accountLoad?.cancel()
        accountLoad = viewModelScope.launch {
            val result = accounts.getAccounts()
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> update(state.value.copy(accounts = result.data, accountsError = null))
                is RepositoryResult.CommonFailure -> update(state.value.copy(accountsError = result.error))
                is RepositoryResult.Failure -> result.error
            }
        }
    }

    private fun invalidate(showProgress: Boolean = false) {
        if (!visible || !viewModelScope.isActive) return
        poll?.cancel()
        if (loading) {
            refreshAgain = true
            return
        }
        loading = true
        update(state.value.copy(isRefreshing = showProgress))
        viewModelScope.launch {
            do {
                refreshAgain = false
                val result = inbox.getInbox()
                ensureActive()
                when (result) {
                    is RepositoryResult.Success -> update(state.value.copy(contents = result.data, error = null))
                    is RepositoryResult.CommonFailure -> update(state.value.copy(error = result.error))
                    is RepositoryResult.Failure -> result.error
                }
            } while (visible && refreshAgain)
            loading = false
            update(state.value.copy(isRefreshing = false))
            schedulePoll()
        }
    }

    private fun schedulePoll() {
        if (!visible || !state.value.processing) return
        poll = viewModelScope.launch {
            delay(if (state.value.error == null) 4_000L else 15_000L)
            invalidate()
        }
    }

    fun selectSection(section: InboxSection) = update(state.value.copy(selectedSection = section))
    fun selectSide(type: MappingType) = update(state.value.copy(selectedMappingSide = type))
    fun dismissNotice() = pending.dismissNotice()
    fun dismissError() = update(state.value.copy(actionError = null))

    fun requestIgnore(draft: ExpenseDraft) {
        if (state.value.actionsEnabled && draft in state.value.drafts) {
            update(state.value.copy(confirmation = InboxAction.Ignore(draft)))
        }
    }

    fun requestForget(mapping: AccountMapping) {
        if (state.value.actionsEnabled && mapping in state.value.mappings) {
            update(state.value.copy(confirmation = InboxAction.Forget(mapping)))
        }
    }

    fun cancelConfirmation() = update(state.value.copy(confirmation = null))

    fun confirm() {
        val action = state.value.confirmation ?: return
        cancelConfirmation()
        perform(action)
    }

    fun retryExtraction(draft: ExpenseDraft) {
        if (draft.status == ExpenseDraftStatus.RETRYING && draft in state.value.drafts) {
            perform(InboxAction.Retry(draft))
        }
    }

    fun changeMapping(mapping: AccountMapping, accountId: String) {
        if (mapping !in state.value.visibleMappings) return
        if (state.value.eligibleAccounts.none { it.id == accountId }) return
        perform(InboxAction.Change(mapping, accountId))
    }

    private fun perform(action: InboxAction) {
        if (!viewModelScope.isActive || !state.value.actionsEnabled) return
        update(state.value.copy(activeAction = action, actionError = null))
        viewModelScope.launch {
            val result = when (action) {
                is InboxAction.Ignore -> inbox.ignoreExpense(action.draft.id)
                is InboxAction.Retry -> inbox.retryExtraction(action.draft.id)
                is InboxAction.Forget -> inbox.forgetMapping(action.mapping.id)
                is InboxAction.Change -> inbox.changeMapping(action.mapping.id, action.accountId)
            }
            ensureActive()
            update(state.value.copy(activeAction = null))
            when (result) {
                is RepositoryResult.Success -> Unit // The repository publishes inboxChanges.
                is RepositoryResult.CommonFailure -> update(state.value.copy(error = result.error))
                is RepositoryResult.Failure -> {
                    update(state.value.copy(actionError = result.error))
                    refresh()
                }
            }
        }
    }
}
