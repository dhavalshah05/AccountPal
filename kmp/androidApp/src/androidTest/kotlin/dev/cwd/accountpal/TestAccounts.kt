package dev.cwd.accountpal

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow

internal class TestAccounts : AccountsRepository {
    override val accountChanges = MutableSharedFlow<Unit>()
    var loads = 0
    var rows = emptyList<Account>()
    var loadGate: CompletableDeferred<Unit>? = null
    var offline = false
    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        loads++
        loadGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return RepositoryResult.Success(rows)
    }

    val created = mutableListOf<CreateAccount>()
    val updates = mutableListOf<Pair<String, UpdateAccount>>()
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        created.add(account)
        saveGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        if (rows.any { it.name.equals(account.trimmedName, ignoreCase = true) }) {
            return RepositoryResult.Failure(AccountError.DUPLICATE_NAME)
        }
        val saved = Account("new-${created.size}", account.trimmedName, account.accountType, account.enabled, account.usage)
        rows = (rows + saved).sortedBy { it.name }
        accountChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun updateAccount(accountId: String, changes: UpdateAccount): RepositoryResult<Unit, AccountError> {
        updates.add(accountId to changes)
        saveGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        val original = rows.find { it.id == accountId }
        if (original == null || original.accountType != changes.previousType) {
            accountChanges.emit(Unit)
            val error = if (original == null) AccountError.ACCOUNT_NOT_FOUND else AccountError.ACCOUNT_CONFLICT
            return RepositoryResult.Failure(error)
        }
        val saved = original.copy(accountType = changes.accountType, enabled = changes.enabled, usage = changes.usage)
        rows = rows.map { if (it.id == accountId) saved else it }
        accountChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }
}
