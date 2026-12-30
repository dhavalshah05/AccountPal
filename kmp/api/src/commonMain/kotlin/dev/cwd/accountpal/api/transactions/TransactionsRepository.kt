package dev.cwd.accountpal.api.transactions

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.Flow

/** All operations are scoped to the current user. */
interface TransactionsRepository {
    /** Refresh after a successful write, a snapshot conflict or a confirmed missing transaction. */
    val transactionChanges: Flow<Unit>

    /**
     * Lists undeleted transactions in the inclusive range, newest date first.
     * Break ties by creation time then ID, both descending. Reject reversed ranges
     * with [TransactionError.INVALID_DATE_RANGE].
     */
    suspend fun getTransactions(
        range: DateRange = DateRange(),
    ): RepositoryResult<List<Transaction>, TransactionError>

    /** Validate the input and both accounts' eligibility, then save the trimmed description. */
    suspend fun createTransaction(
        transaction: TransactionInput,
    ): RepositoryResult<Unit, TransactionError>

    /**
     * Require the full [original] snapshot to match. Validate [changes] and trim the description.
     * Check account eligibility only on sides whose account ID changed.
     */
    suspend fun updateTransaction(
        original: Transaction,
        changes: TransactionInput,
    ): RepositoryResult<Unit, TransactionError>

    /** Soft-delete only if the full [original] snapshot still matches. Return the receipt for undo. */
    suspend fun deleteTransaction(
        original: Transaction,
    ): RepositoryResult<TransactionDeletion, TransactionError>

    /** Return [TransactionError.RESTORE_UNAVAILABLE] unless [deletion] matches the current deletion. */
    suspend fun restoreTransaction(
        deletion: TransactionDeletion,
    ): RepositoryResult<Unit, TransactionError>
}
