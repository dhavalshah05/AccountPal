package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
    private val bank = Account("1", "HDFC Bank", true, AccountUsage.CREDIT_ONLY)
    private val cash = Account("2", "Petty Cash", false, AccountUsage.CREDIT_AND_DEBIT)
    private val accounts = listOf(bank, cash)
    private val repository = TestAccountsRepository { RepositoryResult.Success(accounts) }
    private lateinit var viewModel: AccountsViewModel

    private val state get() = viewModel.state.value
    private val loaded get() = assertIs<AccountsContent.Loaded>(state.content)

    private fun runViewModelTest(test: suspend TestScope.() -> Unit) = runTest {
        viewModel = AccountsViewModel(repository, StandardTestDispatcher(testScheduler))
        try {
            test()
        } finally {
            viewModel.close()
        }
    }

    @Test
    fun automaticallyLoadsAllAccountsIncludingDisabledOnes() = runViewModelTest {
        assertEquals(AccountsScreenState(), state)
        runCurrent()

        assertEquals(1, repository.loadCount)
        assertEquals(AccountsContent.Loaded(accounts), state.content)
    }

    @Test
    fun emptyRepositoryTakesPriorityOverSearch() = runViewModelTest {
        repository.load = { RepositoryResult.Success(emptyList()) }
        runCurrent()
        assertEquals(AccountsEmptyReason.NO_ACCOUNTS, loaded.emptyReason)

        viewModel.onSearchQueryChanged("Cash")

        assertEquals(AccountsEmptyReason.NO_ACCOUNTS, loaded.emptyReason)
        assertTrue(loaded.accounts.isEmpty())
    }

    @Test
    fun searchesLocallyByPartialNameAndPreservesTypedText() = runViewModelTest {
        runCurrent()
        viewModel.onSearchQueryChanged("  cAS  ")
        runCurrent()

        assertEquals("  cAS  ", state.searchQuery)
        assertEquals(AccountsContent.Loaded(listOf(cash)), state.content)
        assertEquals(1, repository.loadCount)
    }

    @Test
    fun noMatchesCanBeClearedWithEmptyOrWhitespaceOnlySearch() = runViewModelTest {
        runCurrent()
        viewModel.onSearchQueryChanged("Wallet")
        assertEquals(AccountsEmptyReason.NO_SEARCH_RESULTS, loaded.emptyReason)
        assertTrue(loaded.accounts.isEmpty())

        viewModel.onSearchQueryChanged("")
        assertEquals(AccountsContent.Loaded(accounts), state.content)

        viewModel.onSearchQueryChanged("Bank")
        viewModel.onSearchQueryChanged("  \t")
        assertEquals(AccountsContent.Loaded(accounts), state.content)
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
        assertEquals(AccountsContent.Loaded(listOf(cash), isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(listOf(updatedCash)), state.content)
        viewModel.onSearchQueryChanged("")
        assertEquals(listOf(bank, updatedCash), loaded.accounts)
    }

    @Test
    fun refreshUsesLatestSearchWhenItCompletes() = runViewModelTest {
        runCurrent()
        viewModel.refresh()
        viewModel.onSearchQueryChanged("Bank")
        assertEquals(AccountsContent.Loaded(listOf(bank), isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(listOf(bank)), state.content)
    }

    @Test
    fun dismissingRefreshErrorKeepsFilteredAccounts() = runViewModelTest {
        runCurrent()
        repository.load = { RepositoryResult.CommonFailure(CommonError.TIMEOUT) }
        viewModel.refresh()
        runCurrent()
        assertEquals(AccountsContent.Loaded(accounts, refreshError = CommonError.TIMEOUT), state.content)

        viewModel.onSearchQueryChanged("Cash")
        assertEquals(CommonError.TIMEOUT, loaded.refreshError)
        viewModel.dismissRefreshError()

        assertEquals(AccountsContent.Loaded(listOf(cash)), state.content)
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
        assertEquals(AccountsContent.Loaded(accounts, isRefreshing = true), state.content)
        runCurrent()

        assertEquals(AccountsContent.Loaded(emptyList(), AccountsEmptyReason.NO_ACCOUNTS), state.content)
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
    fun closeCancelsPendingWorkAndIgnoresFurtherActions() = runViewModelTest {
        var cancelled = false
        repository.load = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        viewModel.close()
        runCurrent()
        assertTrue(cancelled)

        viewModel.onSearchQueryChanged("Cash")
        viewModel.refresh()
        runCurrent()
        assertEquals(1, repository.loadCount)
        assertEquals(AccountsScreenState(), state)
    }

    @Test
    fun closePreventsLateResponsesFromChangingState() = runViewModelTest {
        val response = CompletableDeferred<List<Account>>()
        repository.load = {
            val accounts = withContext(NonCancellable) { response.await() }
            RepositoryResult.Success(accounts)
        }
        runCurrent()
        viewModel.close()
        response.complete(accounts)
        runCurrent()

        assertEquals(AccountsScreenState(), state)
    }
}
