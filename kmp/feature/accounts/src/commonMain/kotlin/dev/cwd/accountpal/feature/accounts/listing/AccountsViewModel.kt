package dev.cwd.accountpal.feature.accounts.listing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AccountsViewModel internal constructor(
    private val accountsRepository: AccountsRepository,
    dispatcher: CoroutineDispatcher,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(accountsRepository: AccountsRepository) : this(accountsRepository, Dispatchers.Main)

    private val mutableState = MutableStateFlow(AccountsScreenState())
    val state: StateFlow<AccountsScreenState> = mutableState.asStateFlow()

    private var allAccounts = emptyList<Account>()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            accountsRepository.accountChanges.collect { refresh() }
        }
        refresh()
    }

    fun onSearchQueryChanged(query: String) {
        if (!viewModelScope.isActive) return
        applyFilters(state.value.copy(searchQuery = query))
    }

    fun onFilterChanged(filter: AccountFilter) {
        if (!viewModelScope.isActive || !state.value.showFilters) return
        applyFilters(state.value.copy(selectedFilter = filter))
    }

    fun refresh() {
        if (!viewModelScope.isActive) return
        loadJob?.cancel()
        val content = state.value.content
        if (content is AccountsContent.Loaded) {
            setContent(content.copy(isRefreshing = true, refreshError = null))
        } else {
            setContent(AccountsContent.Loading)
        }

        loadJob = viewModelScope.launch {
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
        if (!viewModelScope.isActive) return
        val content = state.value.content as? AccountsContent.Loaded ?: return
        setContent(content.copy(refreshError = null))
    }

    private fun showAccounts(accounts: List<Account>) {
        allAccounts = accounts.toList()
        val enabled = allAccounts.count { it.enabled }
        val counts = AccountCounts(enabled, allAccounts.size - enabled)
        val accountTypes = allAccounts.associate { it.id to it.accountType }
        applyFilters(state.value.copy(accountTypes = accountTypes, content = AccountsContent.Loaded(allAccounts, counts)))
    }

    private fun applyFilters(screen: AccountsScreenState) {
        val content = screen.content
        if (content !is AccountsContent.Loaded) {
            mutableState.value = screen
            return
        }

        val visible = visibleAccounts(screen)
        val reason = if (visible.isEmpty()) emptyReason(screen) else null
        mutableState.value = screen.copy(content = content.copy(accounts = visible, emptyReason = reason))
    }

    private fun visibleAccounts(screen: AccountsScreenState): List<Account> {
        val term = screen.searchQuery.trim()
        if (term.isNotEmpty()) return allAccounts.filter { it.name.contains(term, ignoreCase = true) }

        return when (screen.selectedFilter) {
            AccountFilter.ALL -> allAccounts
            AccountFilter.ENABLED -> allAccounts.filter { it.enabled }
            AccountFilter.DISABLED -> allAccounts.filterNot { it.enabled }
        }
    }

    private fun emptyReason(screen: AccountsScreenState): AccountsEmptyReason {
        if (!screen.showFilters) return AccountsEmptyReason.NO_SEARCH_RESULTS
        if (allAccounts.isEmpty()) return AccountsEmptyReason.NO_ACCOUNTS
        return when (screen.selectedFilter) {
            AccountFilter.ALL -> AccountsEmptyReason.NO_ACCOUNTS
            AccountFilter.ENABLED -> AccountsEmptyReason.NO_ENABLED_ACCOUNTS
            AccountFilter.DISABLED -> AccountsEmptyReason.NO_DISABLED_ACCOUNTS
        }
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
