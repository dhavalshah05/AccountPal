package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.implementation.database.InMemoryDatabase
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.withLock

internal class FakeTransactionsRepository(private val database: InMemoryDatabase) : TransactionsRepository {
    private val mutableTransactionChanges = MutableSharedFlow<Unit>()
    override val transactionChanges = mutableTransactionChanges.asSharedFlow()

    private val newestFirst = compareByDescending<TransactionRecord> { it.input.date }
        .thenByDescending { it.createdAt }
        .thenByDescending { it.id }

    override suspend fun getTransactions(
        range: DateRange,
    ): RepositoryResult<List<Transaction>, TransactionError> {
        if (!range.isValid()) return RepositoryResult.Failure(TransactionError.INVALID_DATE_RANGE)

        return database.mutex.withLock {
            val transactions = database.transactions.values
                .filter { it.deletedAt == null && range.includes(it.input.date) }
                .sortedWith(newestFirst)
                .map { it.toTransaction(database.accounts) }
            RepositoryResult.Success(transactions)
        }
    }

    override suspend fun createTransaction(
        transaction: TransactionInput,
    ): RepositoryResult<Unit, TransactionError> = write {
        val error = transaction.validate() ?: eligibilityError(transaction)
        if (error != null) return@write RepositoryResult.Failure(error)

        val id = Uuid.random().toString()
        database.transactions[id] = TransactionRecord(
            id = id,
            input = transaction.copy(description = transaction.trimmedDescription),
            createdAt = database.nextTimestamp(),
        )
        RepositoryResult.Success(Unit)
    }

    override suspend fun updateTransaction(
        original: Transaction,
        changes: TransactionInput,
    ): RepositoryResult<Unit, TransactionError> = write {
        val error = changes.validate() ?: snapshotError(original) ?: eligibilityError(changes, original)
        if (error != null) return@write RepositoryResult.Failure(error)

        val record = database.transactions.getValue(original.id)
        database.transactions[original.id] = record.copy(
            input = changes.copy(description = changes.trimmedDescription),
        )
        RepositoryResult.Success(Unit)
    }

    override suspend fun deleteTransaction(
        original: Transaction,
    ): RepositoryResult<TransactionDeletion, TransactionError> = write {
        val error = snapshotError(original)
        if (error != null) return@write RepositoryResult.Failure(error)

        val record = database.transactions.getValue(original.id)
        val deletedAt = database.nextTimestamp()
        database.transactions[original.id] = record.copy(deletedAt = deletedAt)
        RepositoryResult.Success(TransactionDeletion(original.id, deletedAt.toString()))
    }

    override suspend fun restoreTransaction(
        deletion: TransactionDeletion,
    ): RepositoryResult<Unit, TransactionError> = write {
        val record = database.transactions[deletion.transactionId]
        if (record?.deletedAt == null || record.deletedAt.toString() != deletion.deletedAt) {
            return@write RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE)
        }

        database.transactions[record.id] = record.copy(deletedAt = null)
        RepositoryResult.Success(Unit)
    }

    private fun eligibilityError(input: TransactionInput, original: Transaction? = null): TransactionError? {
        val accounts = database.accounts
        if (input.creditAccountId != original?.creditAccountId && accounts[input.creditAccountId]?.canCredit != true) {
            return TransactionError.INVALID_CREDIT_ACCOUNT
        }
        if (input.debitAccountId != original?.debitAccountId && accounts[input.debitAccountId]?.canDebit != true) {
            return TransactionError.INVALID_DEBIT_ACCOUNT
        }
        return null
    }

    private fun snapshotError(original: Transaction): TransactionError? {
        val record = database.transactions[original.id]
        if (record == null || record.deletedAt != null) return TransactionError.TRANSACTION_NOT_FOUND
        if (record.toTransaction(database.accounts) != original) return TransactionError.TRANSACTION_CONFLICT
        return null
    }

    private suspend fun <T> write(
        change: () -> RepositoryResult<T, TransactionError>,
    ): RepositoryResult<T, TransactionError> {
        val result = database.mutex.withLock { change() }
        // Observers can immediately read the list, including after a stale write attempt.
        val error = (result as? RepositoryResult.Failure)?.error
        if (result is RepositoryResult.Success ||
            error == TransactionError.TRANSACTION_CONFLICT ||
            error == TransactionError.TRANSACTION_NOT_FOUND
        ) {
            mutableTransactionChanges.emit(Unit)
        }
        return result
    }
}
