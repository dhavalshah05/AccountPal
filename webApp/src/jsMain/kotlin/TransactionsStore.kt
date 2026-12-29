@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.feature.transactions.listing.TransactionsViewModel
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
    fun createTransactionStore(): CreateTransactionStore =
        createTransactionStore(accountsRepository, repository, viewModel.state.value.dateRange)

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
