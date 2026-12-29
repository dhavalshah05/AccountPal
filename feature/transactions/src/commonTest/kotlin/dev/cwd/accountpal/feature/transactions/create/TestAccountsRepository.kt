package dev.cwd.accountpal.feature.transactions.create

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.MutableSharedFlow

internal class TestAccountsRepository(
    var load: suspend () -> RepositoryResult<List<Account>, Nothing>,
) : AccountsRepository {
    override val accountChanges = MutableSharedFlow<Unit>()
    var loadCount = 0
        private set

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        loadCount++
        return load()
    }

    override suspend fun createAccount(account: CreateAccount): Nothing = error("Unexpected account creation")

    override suspend fun updateAccount(accountId: String, changes: UpdateAccount): Nothing =
        error("Unexpected account update")
}
