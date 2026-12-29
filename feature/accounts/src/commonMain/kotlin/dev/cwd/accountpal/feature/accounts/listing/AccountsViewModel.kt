package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Call from the UI thread and close when the screen owner is discarded. */
class AccountsViewModel internal constructor(
    private val accountsRepository: AccountsRepository,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    constructor(accountsRepository: AccountsRepository) : this(accountsRepository, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutableState = MutableStateFlow(AccountsScreenState())
    val state: StateFlow<AccountsScreenState> = mutableState.asStateFlow()

    private var allAccounts = emptyList<Account>()
    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun onSearchQueryChanged(query: String) {
        if (!scope.isActive) return
        val content = state.value.content
        val filtered = if (content is AccountsContent.Loaded) {
            filteredAccounts(query, content.isRefreshing, content.refreshError)
        } else {
            content
        }
        mutableState.value = AccountsScreenState(query, filtered)
    }

    fun refresh() {
        if (!scope.isActive) return
        loadJob?.cancel()
        val content = state.value.content
        if (content is AccountsContent.Loaded) {
            setContent(content.copy(isRefreshing = true, refreshError = null))
        } else {
            setContent(AccountsContent.Loading)
        }

        loadJob = scope.launch {
            val result = accountsRepository.getAccounts()
            ensureActive()
            when (result) {
                is RepositoryResult.Success -> showAccounts(result.data)
                is RepositoryResult.CommonFailure -> showError(result.error)
                is RepositoryResult.Failure -> result.error
            }
        }
    }

    fun retry() = refresh()

    fun dismissRefreshError() {
        if (!scope.isActive) return
        val content = state.value.content as? AccountsContent.Loaded ?: return
        setContent(content.copy(refreshError = null))
    }

    override fun close() {
        scope.cancel()
    }

    private fun showAccounts(accounts: List<Account>) {
        allAccounts = accounts.toList()
        setContent(filteredAccounts(state.value.searchQuery))
    }

    private fun filteredAccounts(
        query: String,
        isRefreshing: Boolean = false,
        refreshError: CommonError? = null,
    ): AccountsContent.Loaded {
        val term = query.trim()
        val matches = if (term.isEmpty()) allAccounts else allAccounts.filter {
            it.name.contains(term, ignoreCase = true)
        }
        val emptyReason = when {
            allAccounts.isEmpty() -> AccountsEmptyReason.NO_ACCOUNTS
            matches.isEmpty() -> AccountsEmptyReason.NO_SEARCH_RESULTS
            else -> null
        }
        return AccountsContent.Loaded(matches, emptyReason, isRefreshing, refreshError)
    }

    private fun showError(error: CommonError) {
        val content = state.value.content
        if (content is AccountsContent.Loaded) {
            setContent(content.copy(isRefreshing = false, refreshError = error))
        } else {
            setContent(AccountsContent.Error(error))
        }
    }

    private fun setContent(content: AccountsContent) {
        mutableState.value = state.value.copy(content = content)
    }
}
