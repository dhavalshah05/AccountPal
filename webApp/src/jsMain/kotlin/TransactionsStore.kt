@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.listing.TransactionsViewModel
import kotlin.js.Date
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDate

@JsExport
typealias TransactionsStore = ScreenStore<TransactionsSnapshot, TransactionsActions>

internal fun createTransactionsStore(
    repository: SampleTransactionsRepository,
    accountsRepository: AccountsRepository,
): TransactionsStore {
    val viewModel = TransactionsViewModel(repository)
    return screenStore(
        state = viewModel.state,
        actions = TransactionsActions(viewModel, repository, accountsRepository),
        onClose = viewModel::close,
        toSnapshot = ::TransactionsSnapshot,
    )
}

@JsExport
class TransactionsActions internal constructor(
    private val viewModel: TransactionsViewModel,
    private val repository: SampleTransactionsRepository,
    private val accountsRepository: AccountsRepository,
) {
    fun createTransactionStore(): TransactionFormStore =
        openForm(TransactionFormMode.Create(todayInIndia()))

    fun editTransactionStore(transaction: WebTransaction): TransactionFormStore =
        openForm(TransactionFormMode.Edit(transaction.transaction))

    private fun openForm(mode: TransactionFormMode): TransactionFormStore =
        transactionFormStore(mode, accountsRepository, repository, viewModel.state.value.dateRange)

    fun applyDateRange(start: String, end: String): Boolean {
        val range = try {
            DateRange(start.toOptionalDate(), end.toOptionalDate())
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (!range.isValid()) return false
        viewModel.applyDateRange(range)
        return true
    }

    fun clearDateRange() = viewModel.clearDateRange()
    fun refresh() = viewModel.refresh()
    fun retry() = viewModel.retry()
    fun dismissRefreshError() = viewModel.dismissRefreshError()
    fun requestDelete(transaction: WebTransaction) = viewModel.requestDelete(transaction.transaction)
    fun cancelDelete() = viewModel.cancelDelete()
    fun confirmDelete() = viewModel.confirmDelete()
    fun undoDelete() = viewModel.undoDelete()
    fun dismissUndo() = viewModel.dismissUndo()
    fun dismissActionError() = viewModel.dismissActionError()

    fun simulateRefreshError() {
        repository.failNextLoad = true
        refresh()
    }

    fun simulateSlowRefresh() {
        repository.slowNextLoad = true
        refresh()
    }
}

private fun String.toOptionalDate(): LocalDate? = if (isEmpty()) null else LocalDate.parse(this)

private fun todayInIndia(): LocalDate {
    val indiaOffset = 330.minutes
    val localTime = Date(Date.now() + indiaOffset.inWholeMilliseconds.toDouble())
    return LocalDate.parse(localTime.toISOString().substringBefore('T'))
}
