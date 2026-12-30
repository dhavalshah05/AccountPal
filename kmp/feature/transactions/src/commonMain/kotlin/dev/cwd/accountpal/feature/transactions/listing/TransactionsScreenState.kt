package dev.cwd.accountpal.feature.transactions.listing

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import kotlinx.datetime.LocalDate

data class TransactionsScreenState(
    val dateRange: DateRange = DateRange(),
    val content: TransactionsContent = TransactionsContent.Loading,
    val deletion: TransactionDeletionState = TransactionDeletionState.Idle,
    val undoDeletion: TransactionDeletion? = null,
    val actionError: TransactionActionError? = null,
) {
    val hasDateFilter: Boolean get() = dateRange.start != null || dateRange.end != null
}

sealed interface TransactionsContent {
    data object Loading : TransactionsContent

    data class Error(val error: TransactionActionError) : TransactionsContent

    data class Loaded(
        val groups: List<TransactionGroup>,
        val isRefreshing: Boolean = false,
        val refreshError: TransactionActionError? = null,
    ) : TransactionsContent {
        val count: Int get() = groups.sumOf { it.count }
    }
}

data class TransactionGroup(
    val date: LocalDate,
    val transactions: List<Transaction>,
) {
    val count: Int get() = transactions.size
}

sealed interface TransactionDeletionState {
    data object Idle : TransactionDeletionState
    data class Confirming(val transaction: Transaction) : TransactionDeletionState
    data class Deleting(val transaction: Transaction) : TransactionDeletionState
    data object Restoring : TransactionDeletionState
}

sealed interface TransactionActionError {
    data class Business(val error: TransactionError) : TransactionActionError
    data class Common(val error: CommonError) : TransactionActionError
}
