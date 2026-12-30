package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.withLock

internal class FakeAccountsRepository(private val database: InMemoryDatabase) : AccountsRepository {
    private val mutableAccountChanges = MutableSharedFlow<Unit>()
    override val accountChanges = mutableAccountChanges.asSharedFlow()

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> = database.mutex.withLock {
        RepositoryResult.Success(database.accounts.values.sortedBy { it.name })
    }

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        val error = account.validate()
        if (error != null) return RepositoryResult.Failure(error)

        val name = account.trimmedName
        database.mutex.withLock {
            if (database.accounts.values.any { it.name.equals(name, ignoreCase = true) }) {
                return RepositoryResult.Failure(AccountError.DUPLICATE_NAME)
            }

            val id = Uuid.random().toString()
            database.accounts[id] = Account(id, name, account.accountType, account.enabled, account.usage)
        }
        mutableAccountChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError> {
        val result = database.mutex.withLock {
            val account = database.accounts[accountId]
                ?: return RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND)
            if (account.accountType != changes.previousType) {
                return@withLock RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT)
            }

            database.accounts[accountId] = account.copy(
                accountType = changes.accountType,
                enabled = changes.enabled,
                usage = changes.usage,
            )
            RepositoryResult.Success(Unit)
        }
        // A conflict also means observers may have a stale copy.
        mutableAccountChanges.emit(Unit)
        return result
    }
}
