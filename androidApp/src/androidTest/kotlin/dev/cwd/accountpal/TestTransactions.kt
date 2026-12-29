package dev.cwd.accountpal

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.datetime.LocalDate

internal class TestTransactions : TransactionsRepository {
    override val transactionChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val groceries = Transaction(
        "1", LocalDate(2026, 12, 28), 125000,
        "bank", "HDFC Bank", "food", "Groceries", "Weekly shopping",
    )
    var rows = listOf(groceries)
    val loads = mutableListOf<DateRange>()
    var offline = false
    var loadGate: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var restoreGate: CompletableDeferred<Unit>? = null
    var restoreUnavailable = false
    var deletes = 0
    var restores = 0
    private var deleted: Transaction? = null
    private val timestamp = "2026-12-29T12:30:00.123456Z"

    override suspend fun getTransactions(range: DateRange): RepositoryResult<List<Transaction>, TransactionError> {
        loads.add(range)
        loadGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        return RepositoryResult.Success(rows.filter { range.includes(it.date) })
    }

    override suspend fun deleteTransaction(original: Transaction): RepositoryResult<TransactionDeletion, TransactionError> {
        deletes++
        deleteGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        check(original in rows)
        deleted = original
        rows = rows - original
        transactionChanges.emit(Unit)
        return RepositoryResult.Success(TransactionDeletion(original.id, timestamp))
    }

    override suspend fun restoreTransaction(deletion: TransactionDeletion): RepositoryResult<Unit, TransactionError> {
        restores++
        restoreGate?.await()
        if (offline) return RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE)
        if (restoreUnavailable) return RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE)
        val original = checkNotNull(deleted)
        check(deletion == TransactionDeletion(original.id, timestamp))
        rows = listOf(original) + rows
        deleted = null
        transactionChanges.emit(Unit)
        return RepositoryResult.Success(Unit)
    }

    override suspend fun createTransaction(transaction: TransactionInput) = error("Unexpected create")
    override suspend fun updateTransaction(original: Transaction, changes: TransactionInput) = error("Unexpected edit")
}
