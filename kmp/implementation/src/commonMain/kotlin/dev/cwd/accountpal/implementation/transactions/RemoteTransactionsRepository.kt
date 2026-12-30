package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import dev.cwd.accountpal.implementation.transactions.dto.TransactionDeletionDto
import dev.cwd.accountpal.implementation.transactions.dto.TransactionDto
import dev.cwd.accountpal.implementation.transactions.dto.TransactionEditDto
import dev.cwd.accountpal.implementation.transactions.dto.TransactionInputDto
import dev.cwd.accountpal.implementation.transactions.dto.toDomain
import dev.cwd.accountpal.implementation.transactions.dto.toDto
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal class RemoteTransactionsRepository(
    private val apiClient: ApiClient,
    private val accountsRepository: AccountsRepository,
    private val mutableTransactionChanges: MutableSharedFlow<Unit> = MutableSharedFlow(),
) : TransactionsRepository {
    override val transactionChanges = mutableTransactionChanges.asSharedFlow()

    override suspend fun getTransactions(
        range: DateRange,
    ): RepositoryResult<List<Transaction>, TransactionError> {
        if (!range.isValid()) return RepositoryResult.Failure(TransactionError.INVALID_DATE_RANGE)
        val query = mapOf("start" to range.start?.toString(), "end" to range.end?.toString())
        return when (val result = apiClient.get<List<TransactionDto>>("transactions", query)) {
            is ApiResult.Success -> mapTransactions(result.data)
            is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
        }
    }

    private fun mapTransactions(rows: List<TransactionDto>): RepositoryResult<List<Transaction>, TransactionError> {
        val transactions = rows.map { it.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN) }
        return RepositoryResult.Success(transactions)
    }

    override suspend fun createTransaction(
        transaction: TransactionInput,
    ): RepositoryResult<Unit, TransactionError> {
        val error = transaction.validate()
        if (error != null) return RepositoryResult.Failure(error)

        return when (val result = apiClient.post<TransactionInputDto, Unit>("transactions", transaction.toDto())) {
            is ApiResult.Success -> saved(Unit)
            is ApiResult.Failure -> writeFailure(result.error, changes = transaction)
        }
    }

    override suspend fun updateTransaction(
        original: Transaction,
        changes: TransactionInput,
    ): RepositoryResult<Unit, TransactionError> {
        val error = changes.validate()
        if (error != null) return RepositoryResult.Failure(error)

        val edit = TransactionEditDto(original.toDto(), changes.toDto())
        val path = "transactions/${original.id}/edit"
        return when (val result = apiClient.post<TransactionEditDto, Unit>(path, edit)) {
            is ApiResult.Success -> saved(Unit)
            is ApiResult.Failure -> writeFailure(result.error, original, changes)
        }
    }

    override suspend fun deleteTransaction(
        original: Transaction,
    ): RepositoryResult<TransactionDeletion, TransactionError> {
        val path = "transactions/${original.id}/delete"
        return when (val result = apiClient.post<TransactionDto, TransactionDeletionDto>(path, original.toDto())) {
            is ApiResult.Success -> deleted(original.id, result.data)
            is ApiResult.Failure -> writeFailure(result.error, original)
        }
    }

    private suspend fun deleted(
        id: String,
        receipt: TransactionDeletionDto,
    ): RepositoryResult<TransactionDeletion, TransactionError> {
        val deletion = receipt.toDomain(id) ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
        return saved(deletion)
    }

    override suspend fun restoreTransaction(
        deletion: TransactionDeletion,
    ): RepositoryResult<Unit, TransactionError> {
        val path = "transactions/${deletion.transactionId}/restore"
        return when (val result = apiClient.post<TransactionDeletionDto, Unit>(path, deletion.toDto())) {
            is ApiResult.Success -> saved(Unit)
            is ApiResult.Failure -> restoreFailure(result.error)
        }
    }

    private fun restoreFailure(error: ApiError): RepositoryResult<Nothing, TransactionError> {
        if (error == ApiError.Http(400)) return RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE)
        return RepositoryResult.CommonFailure(error.toCommonError())
    }

    private suspend fun <T> saved(value: T): RepositoryResult.Success<T> {
        mutableTransactionChanges.emit(Unit)
        return RepositoryResult.Success(value)
    }

    // Spring returns the same uncoded 400 for stale snapshots and ineligible accounts.
    // Only recheck the data on rejection, in the same order as Spring.
    private suspend fun writeFailure(
        error: ApiError,
        original: Transaction? = null,
        changes: TransactionInput? = null,
    ): RepositoryResult<Nothing, TransactionError> {
        if (error != ApiError.Http(400)) return RepositoryResult.CommonFailure(error.toCommonError())
        if (original != null) {
            val failure = snapshotFailure(original)
            if (failure != null) return failure
        }
        if (changes != null) return accountFailure(changes, original)
        return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
    }

    private suspend fun snapshotFailure(original: Transaction): RepositoryResult<Nothing, TransactionError>? {
        val result = getTransactions()
        val current = when (result) {
            is RepositoryResult.Success -> result.data.find { it.id == original.id }
            is RepositoryResult.Failure -> return result
            is RepositoryResult.CommonFailure -> return result
        }
        if (current == original) return null
        mutableTransactionChanges.emit(Unit)
        if (current == null) return RepositoryResult.Failure(TransactionError.TRANSACTION_NOT_FOUND)
        return RepositoryResult.Failure(TransactionError.TRANSACTION_CONFLICT)
    }

    private suspend fun accountFailure(
        changes: TransactionInput,
        original: Transaction?,
    ): RepositoryResult<Nothing, TransactionError> {
        val result = accountsRepository.getAccounts()
        val accounts = when (result) {
            is RepositoryResult.Success -> result.data
            is RepositoryResult.CommonFailure -> return result
            is RepositoryResult.Failure -> result.error
        }
        if (changes.creditAccountId != original?.creditAccountId &&
            accounts.none { it.id == changes.creditAccountId && it.canCredit }
        ) return RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT)
        if (changes.debitAccountId != original?.debitAccountId &&
            accounts.none { it.id == changes.debitAccountId && it.canDebit }
        ) return RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT)
        return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
    }
}
