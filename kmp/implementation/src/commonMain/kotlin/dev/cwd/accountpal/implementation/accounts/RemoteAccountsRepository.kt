package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.accounts.dto.AccountDto
import dev.cwd.accountpal.implementation.accounts.dto.CreateAccountDto
import dev.cwd.accountpal.implementation.accounts.dto.UpdateAccountDto
import dev.cwd.accountpal.implementation.accounts.dto.toDomain
import dev.cwd.accountpal.implementation.accounts.dto.toDto
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal class RemoteAccountsRepository(private val apiClient: ApiClient) : AccountsRepository {
    private val mutableAccountChanges = MutableSharedFlow<Unit>()
    override val accountChanges = mutableAccountChanges.asSharedFlow()

    override suspend fun getAccounts(): RepositoryResult<List<Account>, Nothing> {
        return when (val result = apiClient.get<List<AccountDto>>("accounts")) {
            is ApiResult.Success -> mapAccounts(result.data)
            is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
        }
    }

    private fun mapAccounts(accounts: List<AccountDto>): RepositoryResult<List<Account>, Nothing> {
        val mapped = accounts.map { it.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN) }
        return RepositoryResult.Success(mapped)
    }

    override suspend fun createAccount(account: CreateAccount): RepositoryResult<Unit, AccountError> {
        val error = account.validate()
        if (error != null) return RepositoryResult.Failure(error)

        return when (val result = apiClient.post<CreateAccountDto, Unit>("accounts", account.toDto())) {
            is ApiResult.Success -> saved()
            is ApiResult.Failure -> createFailure(result.error, account.trimmedName)
        }
    }

    private suspend fun createFailure(error: ApiError, name: String): RepositoryResult<Unit, AccountError> {
        if (error != ApiError.Http(400)) return RepositoryResult.CommonFailure(error.toCommonError())

        // Spring returns an uncoded 400 for duplicate names. Confirm the name without matching message text.
        val accounts = getAccounts()
        if (accounts is RepositoryResult.CommonFailure) return accounts
        if (accounts is RepositoryResult.Success && accounts.data.any { it.name.equals(name, ignoreCase = true) }) {
            return RepositoryResult.Failure(AccountError.DUPLICATE_NAME)
        }
        return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
    }

    override suspend fun updateAccount(
        accountId: String,
        changes: UpdateAccount,
    ): RepositoryResult<Unit, AccountError> {
        val result = apiClient.post<UpdateAccountDto, Unit>("accounts/$accountId", changes.toDto())
        return when (result) {
            is ApiResult.Success -> saved()
            is ApiResult.Failure -> updateFailure(result.error, accountId)
        }
    }

    private suspend fun updateFailure(error: ApiError, accountId: String): RepositoryResult<Unit, AccountError> {
        if (error == ApiError.Http(409, "ACCOUNT_CONFLICT")) {
            return resolveConflict(accountId)
        }
        if (error is ApiError.Http && error.status == 404) {
            return RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND)
        }
        return RepositoryResult.CommonFailure(error.toCommonError())
    }

    private suspend fun resolveConflict(accountId: String): RepositoryResult.Failure<AccountError> {
        // Spring also reports ACCOUNT_CONFLICT when no row belongs to this user.
        val accounts = getAccounts()
        mutableAccountChanges.emit(Unit)
        if (accounts is RepositoryResult.Success && accounts.data.none { it.id == accountId }) {
            return RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND)
        }
        return RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT)
    }

    private suspend fun saved(): RepositoryResult.Success<Unit> {
        mutableAccountChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }
}
