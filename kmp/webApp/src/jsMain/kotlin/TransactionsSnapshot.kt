@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.listing.TransactionActionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionGroup
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.feature.transactions.listing.accountNames
import dev.cwd.accountpal.feature.transactions.listing.displayTitle
import dev.cwd.accountpal.feature.transactions.listing.spendingLabel

@JsExport
enum class WebTransactionError {
    NETWORK_UNAVAILABLE, TIMEOUT, UNAUTHORIZED, SERVER_ERROR, UNKNOWN,
    INVALID_AMOUNT, INVALID_DATE_RANGE, INVALID_CREDIT_ACCOUNT, INVALID_DEBIT_ACCOUNT,
    TRANSACTION_NOT_FOUND, TRANSACTION_CONFLICT, RESTORE_UNAVAILABLE,
}

private fun TransactionActionError.toWebError() = when (this) {
    is TransactionActionError.Common -> WebTransactionError.valueOf(error.name)
    is TransactionActionError.Business -> WebTransactionError.valueOf(error.name)
}

@JsExport
class WebTransaction internal constructor(internal val transaction: Transaction) {
    val id = transaction.id
    val date = transaction.date.toString()
    val dateLabel get() = transaction.date.label()
    val amount = formatMoney(transaction.amountInPaisa)
    val title = transaction.displayTitle()
    val accountNames = transaction.accountNames()
    val creditAccountName = transaction.creditAccountName
    val debitAccountName = transaction.debitAccountName
    val description = transaction.description
}

@JsExport
class WebTransactionGroup internal constructor(private val group: TransactionGroup) {
    val date = group.date.toString()
    val dateLabel = group.date.label()
    val transactions = group.transactions.map(::WebTransaction).asJsReadonlyArrayView()

    fun spendingLabel(accounts: AccountsSnapshot): String = group.spendingLabel(accounts.accountTypes)
}

@JsExport
sealed class WebTransactionsContent {
    object Loading : WebTransactionsContent()

    class Error internal constructor(content: TransactionsContent.Error) : WebTransactionsContent() {
        val error = content.error.toWebError()
    }

    class Loaded internal constructor(content: TransactionsContent.Loaded) : WebTransactionsContent() {
        val groups = content.groups.map(::WebTransactionGroup).asJsReadonlyArrayView()
        val count = content.count
        val isRefreshing = content.isRefreshing
        val refreshError = content.refreshError?.toWebError()
    }
}

@JsExport
class TransactionsSnapshot internal constructor(state: TransactionsScreenState) {
    val rangeLabel = state.dateRange.label()
    val start = state.dateRange.start?.toString()
    val end = state.dateRange.end?.toString()
    val hasDateFilter = state.hasDateFilter
    val content = when (val value = state.content) {
        TransactionsContent.Loading -> WebTransactionsContent.Loading
        is TransactionsContent.Error -> WebTransactionsContent.Error(value)
        is TransactionsContent.Loaded -> WebTransactionsContent.Loaded(value)
    }
    val pendingDelete = when (val deletion = state.deletion) {
        is TransactionDeletionState.Confirming -> WebTransaction(deletion.transaction)
        is TransactionDeletionState.Deleting -> WebTransaction(deletion.transaction)
        TransactionDeletionState.Idle, TransactionDeletionState.Restoring -> null
    }
    val deleting = state.deletion is TransactionDeletionState.Deleting
    val restoring = state.deletion is TransactionDeletionState.Restoring
    val hasUndo = state.undoDeletion != null
    val actionError = state.actionError?.toWebError()
}
