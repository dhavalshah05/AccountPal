package dev.cwd.accountpal.feature.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.MutableSharedFlow

internal class TestAccountsRepository(
    var load: suspend () -> RepositoryResult<List<Account>, Nothing> = { error("Unexpected load") },
) : AccountsRepository {
    override val accountChanges = MutableSharedFlow<Unit>()
    var loadCount = 0
        private set
    val updates = mutableListOf<Pair<String, UpdateAccount>>()
    var update: suspend () -> RepositoryResult<Unit, AccountError> = { RepositoryResult.Success(Unit) }
    val submissions = mutableListOf<CreateAccount>()
    var create: suspend () -> RepositoryResult<Unit, AccountError> = { RepositoryResult.Success(Unit) }

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        loadCount++
        return load()
    }

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        submissions.add(account)
        return create()
    }

    override suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError> {
        updates.add(accountId to changes)
        return update()
    }
}
