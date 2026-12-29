package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult

internal class TestAccountsRepository(
    var load: suspend () -> RepositoryResult<List<Account>, Nothing>,
) : AccountsRepository {
    var loadCount = 0
        private set

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        loadCount++
        return load()
    }

    override suspend fun createAccount(account: CreateAccount): Nothing =
        error("Listing accounts should never create an account")

    override suspend fun updateAccount(accountId: String, changes: UpdateAccount): Nothing =
        error("Listing accounts should never update an account")
}
