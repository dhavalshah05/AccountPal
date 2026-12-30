package dev.cwd.accountpal.feature.accounts.listing

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.accounts.TestAccountsRepository
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class AccountsBrowserTest {
    @Test
    fun loadsAccountsOnTheBrowserMainDispatcher() = runTest {
        val accounts = listOf(Account("1", "Cash", AccountType.ASSET, true, AccountUsage.CREDIT_AND_DEBIT))
        val repository = TestAccountsRepository { RepositoryResult.Success(accounts) }
        val store = ViewModelStore()
        try {
            val viewModel = store.getOrCreate { AccountsViewModel(repository) }
            val state = viewModel.state.first { it.content != AccountsContent.Loading }
            assertEquals(AccountsContent.Loaded(accounts, AccountCounts(1, 0)), state.content)
        } finally {
            store.clear()
        }
    }
}
