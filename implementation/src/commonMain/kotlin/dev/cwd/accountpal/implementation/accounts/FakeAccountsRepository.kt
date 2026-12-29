package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Each instance holds one user's accounts for the lifetime of the session. */
class FakeAccountsRepository : AccountsRepository {
    private val accounts = mutableMapOf<String, Account>()
    private val mutex = Mutex()

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> = mutex.withLock {
        RepositoryResult.Success(accounts.values.sortedBy { it.name })
    }

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        val error = account.validate()
        if (error != null) return RepositoryResult.Failure(error)

        val name = account.trimmedName
        return mutex.withLock {
            if (accounts.values.any { it.name.equals(name, ignoreCase = true) }) {
                return@withLock RepositoryResult.Failure(AccountError.DUPLICATE_NAME)
            }

            val id = Uuid.random().toString()
            accounts[id] = Account(id, name, account.accountType, account.enabled, account.usage)
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError> = mutex.withLock {
        val account = accounts[accountId]
            ?: return@withLock RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND)

        accounts[accountId] = account.copy(enabled = changes.enabled, usage = changes.usage)
        RepositoryResult.Success(Unit)
    }
}
