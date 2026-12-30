package dev.cwd.accountpal.feature.transactions.listing

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import kotlinx.coroutines.flow.MutableSharedFlow

internal class TestTransactionsRepository : TransactionsRepository {
    override val transactionChanges = MutableSharedFlow<Unit>()
    val loads = mutableListOf<DateRange>()
    val submissions = mutableListOf<TransactionInput>()
    val updates = mutableListOf<Pair<Transaction, TransactionInput>>()
    val deletes = mutableListOf<Transaction>()
    val restores = mutableListOf<TransactionDeletion>()

    var load: suspend (DateRange) -> RepositoryResult<List<Transaction>, TransactionError> = {
        RepositoryResult.Success(emptyList())
    }
    var create: suspend (TransactionInput) -> RepositoryResult<Unit, TransactionError> = {
        error("Unexpected create")
    }
    var update: suspend (Transaction, TransactionInput) -> RepositoryResult<Unit, TransactionError> = { _, _ ->
        error("Unexpected update")
    }
    var delete: suspend (Transaction) -> RepositoryResult<TransactionDeletion, TransactionError> = {
        error("Unexpected delete")
    }
    var restore: suspend (TransactionDeletion) -> RepositoryResult<Unit, TransactionError> = {
        error("Unexpected restore")
    }

    override suspend fun getTransactions(range: DateRange): RepositoryResult<List<Transaction>, TransactionError> {
        loads.add(range)
        return load(range)
    }

    override suspend fun deleteTransaction(original: Transaction): RepositoryResult<TransactionDeletion, TransactionError> {
        deletes.add(original)
        return delete(original)
    }

    override suspend fun restoreTransaction(deletion: TransactionDeletion): RepositoryResult<Unit, TransactionError> {
        restores.add(deletion)
        return restore(deletion)
    }

    override suspend fun createTransaction(transaction: TransactionInput): RepositoryResult<Unit, TransactionError> {
        submissions.add(transaction)
        return create(transaction)
    }

    override suspend fun updateTransaction(
        original: Transaction,
        changes: TransactionInput,
    ): RepositoryResult<Unit, TransactionError> {
        updates.add(original to changes)
        return update(original, changes)
    }
}
