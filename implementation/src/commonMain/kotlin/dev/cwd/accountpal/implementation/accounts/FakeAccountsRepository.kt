package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Each instance holds one user's accounts for the lifetime of the session. */
class FakeAccountsRepository(initialAccounts: List<Account> = emptyList()) : AccountsRepository {
    private val mutableAccountChanges = MutableSharedFlow<Unit>()
    override val accountChanges = mutableAccountChanges.asSharedFlow()

    private val accounts = initialAccounts.associateBy { it.id }.toMutableMap()
    private val mutex = Mutex()

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> = mutex.withLock {
        RepositoryResult.Success(accounts.values.sortedBy { it.name })
    }

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        val error = account.validate()
        if (error != null) return RepositoryResult.Failure(error)

        val name = account.trimmedName
        mutex.withLock {
            if (accounts.values.any { it.name.equals(name, ignoreCase = true) }) {
                return RepositoryResult.Failure(AccountError.DUPLICATE_NAME)
            }

            val id = Uuid.random().toString()
            accounts[id] = Account(id, name, account.accountType, account.enabled, account.usage)
        }
        mutableAccountChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError> {
        val result = mutex.withLock {
            val account = accounts[accountId]
                ?: return RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND)
            if (account.accountType != changes.previousType) {
                return@withLock RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT)
            }

            accounts[accountId] = account.copy(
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
