package dev.cwd.accountpal.feature.accounts.listing

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.accounts.TestAccountsRepository
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val bank = Account("1", "HDFC Bank", AccountType.ASSET, true, AccountUsage.CREDIT_ONLY)
    private val cash = Account("2", "Petty Cash", AccountType.ASSET, false, AccountUsage.CREDIT_AND_DEBIT)
    private val accounts = listOf(bank, cash)
    private val counts = AccountCounts(enabled = 1, disabled = 1)
    private val repository = TestAccountsRepository { RepositoryResult.Success(accounts) }
    private val store = ViewModelStore()
    private lateinit var viewModel: AccountsViewModel

    private val state get() = viewModel.state.value
    private val loaded get() = assertIs<AccountsContent.Loaded>(state.content)

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        viewModel = store.getOrCreate { AccountsViewModel(repository, StandardTestDispatcher(testScheduler)) }
        try {
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun automaticallyLoadsAllAccountsIncludingDisabledOnes() = runViewModelTest {
        assertEquals(AccountsScreenState(), state)
        runCurrent()

        assertEquals(1, repository.loadCount)
        assertEquals(AccountsContent.Loaded(accounts, counts), state.content)
    }

    @Test
    fun sameStoreRetainsSearchAndFilterWithoutStartingAnotherLoad() = runViewModelTest {
        runCurrent()
        viewModel.onFilterChanged(AccountFilter.DISABLED)
        viewModel.onSearchQueryChanged("Bank")

        val retained = store.getOrCreate<AccountsViewModel> { error("Expected the existing ViewModel") }
        runCurrent()

        assertSame(viewModel, retained)
        assertEquals("Bank", retained.state.value.searchQuery)
        assertEquals(AccountFilter.DISABLED, retained.state.value.selectedFilter)
        assertEquals(1, repository.loadCount)
        assertEquals(1, repository.accountChanges.subscriptionCount.value)
    }

    @Test
    fun eachChangeRefreshesOnceAndRetainsSearchAndFilterUntilCleared() = runViewModelTest {
        runCurrent()
        viewModel.onFilterChanged(AccountFilter.DISABLED)
        viewModel.onSearchQueryChanged("bank")
        val newBank = bank.copy(id = "3", name = "New Bank")
        repository.load = { RepositoryResult.Success(accounts + newBank) }
        repository.accountChanges.emit(Unit)
        runCurrent()
        assertEquals(2, repository.loadCount)
        assertEquals(listOf(bank, newBank), loaded.accounts)
        assertEquals(AccountCounts(2, 1), loaded.counts)
        viewModel.onSearchQueryChanged("")
        assertEquals(listOf(cash), loaded.accounts)

        store.clear()
        runCurrent()
        assertEquals(0, repository.accountChanges.subscriptionCount.value)
        repository.accountChanges.emit(Unit)
        runCurrent()
        assertEquals(2, repository.loadCount)
    }

    @Test
    fun activeSearchTakesPriorityOverAnEmptyRepository() = runViewModelTest {
        repository.load = { RepositoryResult.Success(emptyList()) }
        runCurrent()
        assertEquals(AccountsEmptyReason.NO_ACCOUNTS, loaded.emptyReason)

        viewModel.onSearchQueryChanged("Cash")

        assertEquals(AccountsEmptyReason.NO_SEARCH_RESULTS, loaded.emptyReason)
        assertTrue(loaded.accounts.isEmpty())
    }

    @Test
    fun filtersLocallyAndKeepsCountsForTheWholeList() = runViewModelTest {
        runCurrent()
        assertEquals(AccountFilter.ALL, state.selectedFilter)
        assertTrue(state.showFilters)
        assertEquals(2, loaded.counts.total)

        viewModel.onFilterChanged(AccountFilter.ENABLED)
        assertEquals(AccountsContent.Loaded(listOf(bank), counts), loaded)
        assertEquals(mapOf(bank.id to bank.accountType, cash.id to cash.accountType), state.accountTypes)
        viewModel.onFilterChanged(AccountFilter.DISABLED)
        assertEquals(AccountsContent.Loaded(listOf(cash), counts), loaded)
        viewModel.onFilterChanged(AccountFilter.ALL)
        runCurrent()
        assertEquals(accounts, loaded.accounts)
        assertEquals(1, repository.loadCount)
    }

    @Test
    fun typesCombineWithStatusAndGlobalSearchRestoresBothFilters() = runViewModelTest {
        val salary = bank.copy(id = "3", name = "Salary", accountType = AccountType.INCOME)
        val rent = cash.copy(id = "4", name = "Rent", accountType = AccountType.EXPENSE)
        val data = accounts + salary + rent
        repository.load = { RepositoryResult.Success(data) }
        runCurrent()

        val types = setOf(AccountType.ASSET, AccountType.INCOME)
        assertEquals(AccountCounts(2, 1), state.accountsOfTypes(types).statusCounts())
        viewModel.onFilterChanged(AccountFilter.ENABLED, types)
        assertEquals(listOf(bank, salary), loaded.accounts)
        assertEquals(AccountCounts(2, 2), loaded.counts)

        viewModel.onSearchQueryChanged("rent")
        assertEquals(listOf(rent), loaded.accounts)
        viewModel.onSearchQueryChanged("")
        assertEquals(listOf(bank, salary), loaded.accounts)
        assertEquals(types, state.selectedTypes)

        viewModel.onFilterChanged(AccountFilter.ALL, emptySet())
        assertEquals(data, loaded.accounts)
        assertEquals(1, repository.loadCount)
    }

    @Test
    fun refreshReappliesTypesAndDistinguishesAnEmptyListFromNoMatches() = runViewModelTest {
        runCurrent()
        viewModel.onFilterChanged(AccountFilter.ALL, setOf(AccountType.EQUITY))
        assertEquals(AccountsEmptyReason.NO_FILTER_MATCHES, loaded.emptyReason)

        val equity = bank.copy(accountType = AccountType.EQUITY)
        repository.load = { RepositoryResult.Success(listOf(equity, cash)) }
        viewModel.refresh()
        runCurrent()
        assertEquals(listOf(equity), loaded.accounts)

        repository.load = { RepositoryResult.Success(emptyList()) }
        viewModel.refresh()
        runCurrent()
        assertEquals(AccountsEmptyReason.NO_ACCOUNTS, loaded.emptyReason)
    }

    @Test
    fun searchSpansBothGroupsAndClearingRestoresTheSelectedFilter() = runViewModelTest {
        val wallet = bank.copy(name = "Wallet")
        val oldWallet = cash.copy(name = "Old Wallet")
        val data = listOf(bank, oldWallet, wallet)
        repository.load = { RepositoryResult.Success(data) }
        runCurrent()
        viewModel.onFilterChanged(AccountFilter.DISABLED)
        viewModel.onSearchQueryChanged(" WALLET ")
        assertEquals(false, state.showFilters)
        assertEquals(listOf(oldWallet, wallet), loaded.accounts)
        assertEquals(AccountCounts(2, 1), loaded.counts)

        viewModel.onSearchQueryChanged("nothing")
        assertEquals(AccountsEmptyReason.NO_SEARCH_RESULTS, loaded.emptyReason)
        viewModel.onSearchQueryChanged("   ")
        assertTrue(state.showFilters)
        assertEquals(AccountFilter.DISABLED, state.selectedFilter)
        assertEquals(listOf(oldWallet), loaded.accounts)
        assertEquals(1, repository.loadCount)
    }

    @Test
    fun refreshUpdatesCountsAndDistinguishesEmptyFiltersFromNoAccounts() = runViewModelTest {
        repository.load = { RepositoryResult.Success(listOf(cash)) }
        runCurrent()
        viewModel.onFilterChanged(AccountFilter.ENABLED)
        assertEquals(AccountsEmptyReason.NO_ENABLED_ACCOUNTS, loaded.emptyReason)
        assertEquals(AccountCounts(0, 1), loaded.counts)

        repository.load = { RepositoryResult.Success(listOf(bank)) }
        viewModel.refresh()
        viewModel.onFilterChanged(AccountFilter.DISABLED)
        assertTrue(loaded.isRefreshing)
        assertEquals(listOf(cash), loaded.accounts)
        runCurrent()
        assertEquals(AccountsEmptyReason.NO_DISABLED_ACCOUNTS, loaded.emptyReason)
        assertEquals(AccountCounts(1, 0), loaded.counts)

        repository.load = { RepositoryResult.Success(emptyList()) }
        viewModel.refresh()
        runCurrent()
        assertEquals(AccountsEmptyReason.NO_ACCOUNTS, loaded.emptyReason)
        assertEquals(AccountCounts(0, 0), loaded.counts)
    }

    @Test
    fun searchesLocallyByPartialNameAndPreservesTypedText() = runViewModelTest {
        runCurrent()
        viewModel.onSearchQueryChanged("  cAS  ")
        runCurrent()

        assertEquals("  cAS  ", state.searchQuery)
        assertEquals(AccountsContent.Loaded(listOf(cash), counts), state.content)
        assertEquals(1, repository.loadCount)
    }

    @Test
    fun noMatchesCanBeClearedWithEmptyOrWhitespaceOnlySearch() = runViewModelTest {
        runCurrent()
        viewModel.onSearchQueryChanged("Wallet")
        assertEquals(AccountsEmptyReason.NO_SEARCH_RESULTS, loaded.emptyReason)
        assertTrue(loaded.accounts.isEmpty())

        viewModel.onSearchQueryChanged("")
        assertEquals(AccountsContent.Loaded(accounts, counts), state.content)

        viewModel.onSearchQueryChanged("Bank")
        viewModel.onSearchQueryChanged("  \t")
        assertEquals(AccountsContent.Loaded(accounts, counts), state.content)
    }

    @Test
    fun appliesSearchEnteredBeforeInitialLoadCompletes() = runViewModelTest {
        viewModel.onSearchQueryChanged("Bank")
        assertEquals(AccountsContent.Loading, state.content)
        runCurrent()

        assertEquals(listOf(bank), loaded.accounts)
    }

    @Test
    fun failedLoadCanBeRetriedWithoutLosingSearch() = runViewModelTest {
        repository.load = { RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE) }
        runCurrent()
        assertEquals(AccountsContent.Error(CommonError.NETWORK_UNAVAILABLE), state.content)

        viewModel.onSearchQueryChanged("Cash")
        viewModel.retry()
        assertEquals(AccountsContent.Loading, state.content)
        runCurrent()
        assertEquals(AccountsContent.Error(CommonError.NETWORK_UNAVAILABLE), state.content)

        repository.load = { RepositoryResult.Success(accounts) }
        viewModel.retry()
        runCurrent()

        assertEquals("Cash", state.searchQuery)
        assertEquals(listOf(cash), loaded.accounts)
        assertEquals(3, repository.loadCount)
    }

    @Test
    fun refreshKeepsVisibleAccountsAndReappliesSearchToNewData() = runViewModelTest {
        runCurrent()
        viewModel.onSearchQueryChanged("Cash")
        val updatedCash = cash.copy(enabled = true)
        repository.load = { RepositoryResult.Success(listOf(bank, updatedCash)) }

        viewModel.refresh()
        assertEquals(AccountsContent.Loaded(listOf(cash), counts, isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(listOf(updatedCash), AccountCounts(2, 0)), state.content)
        viewModel.onSearchQueryChanged("")
        assertEquals(listOf(bank, updatedCash), loaded.accounts)
    }

    @Test
    fun refreshUsesLatestSearchWhenItCompletes() = runViewModelTest {
        runCurrent()
        viewModel.refresh()
        viewModel.onSearchQueryChanged("Bank")
        assertEquals(AccountsContent.Loaded(listOf(bank), counts, isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(listOf(bank), counts), state.content)
    }

    @Test
    fun dismissingRefreshErrorKeepsFilteredAccounts() = runViewModelTest {
        runCurrent()
        repository.load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.refresh()
        runCurrent()
        assertEquals(AccountsContent.Loaded(accounts, counts, refreshError = CommonError.TIMEOUT), state.content)

        viewModel.onSearchQueryChanged("Cash")
        assertEquals(CommonError.TIMEOUT, loaded.refreshError)
        viewModel.dismissRefreshError()

        assertEquals(AccountsContent.Loaded(listOf(cash), counts), state.content)
        assertEquals(2, repository.loadCount)
    }

    @Test
    fun retryClearsRefreshErrorAndCanReplaceListWithEmptyResult() = runViewModelTest {
        runCurrent()
        repository.load = { RepositoryResult.CommonFailure(CommonError.SERVER_ERROR) }
        viewModel.refresh()
        runCurrent()

        repository.load = { RepositoryResult.Success(emptyList()) }
        viewModel.retry()
        assertEquals(AccountsContent.Loaded(accounts, counts, isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(emptyList(), AccountCounts(0, 0), AccountsEmptyReason.NO_ACCOUNTS), state.content)
    }

    @Test
    fun lateResponseFromCancelledLoadCannotOverwriteNewerAccounts() = runViewModelTest {
        val oldResponse = CompletableDeferred<List<Account>>()
        repository.load = {
            val oldAccounts = withContext(NonCancellable) { oldResponse.await() }
            RepositoryResult.Success(oldAccounts)
        }
        runCurrent()

        repository.load = { RepositoryResult.Success(listOf(cash)) }
        viewModel.refresh()
        runCurrent()
        assertEquals(listOf(cash), loaded.accounts)

        oldResponse.complete(listOf(bank))
        runCurrent()
        assertEquals(listOf(cash), loaded.accounts)
    }

    @Test
    fun clearingStoreCancelsPendingWorkAndIgnoresFurtherActions() = runViewModelTest {
        var cancelled = false
        repository.load = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        store.clear()
        runCurrent()
        assertTrue(cancelled)

        viewModel.onSearchQueryChanged("Cash")
        viewModel.refresh()
        runCurrent()
        assertEquals(1, repository.loadCount)
        assertEquals(AccountsScreenState(), state)
    }

    @Test
    fun clearingStorePreventsLateResponsesFromChangingState() = runViewModelTest {
        val response = CompletableDeferred<List<Account>>()
        repository.load = {
            val accounts = withContext(NonCancellable) { response.await() }
            RepositoryResult.Success(accounts)
        }
        runCurrent()
        store.clear()
        response.complete(accounts)
        runCurrent()

        assertEquals(AccountsScreenState(), state)
    }
}
