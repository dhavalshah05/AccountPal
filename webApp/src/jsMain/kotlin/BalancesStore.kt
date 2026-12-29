@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.balances.BalancesViewModel
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import kotlinx.datetime.LocalDate

@JsExport
typealias BalancesStore = ScreenStore<BalancesSnapshot, BalancesActions>

internal fun createBalancesStore(
    reports: ReportsRepository,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    periods: ReportPeriodState,
): BalancesStore {
    val viewModel = BalancesViewModel(reports, accounts, transactions, periods)
    return screenStore(
        state = viewModel.state,
        actions = BalancesActions(viewModel, accounts),
        onClose = viewModel::close,
        toSnapshot = ::BalancesSnapshot,
    )
}

@JsExport
class BalancesActions internal constructor(
    private val viewModel: BalancesViewModel,
    private val accounts: AccountsRepository,
) {
    fun onSideSelected(side: WebBalanceSide) = viewModel.onSideSelected(BalanceSide.valueOf(side.name))
    fun onSortOrderChanged(order: WebBalanceSortOrder) = viewModel.onSortOrderChanged(BalanceSortOrder.valueOf(order.name))
    fun selectThisMonth() = viewModel.selectThisMonth()
    fun selectLifetime() = viewModel.selectLifetime()
    fun applyCustomRange(start: String, end: String): Boolean {
        val first = LocalDate.Formats.ISO.parseOrNull(start) ?: return false
        val last = LocalDate.Formats.ISO.parseOrNull(end) ?: return false
        return viewModel.applyCustomRange(first, last)
    }

    fun onVisible() = viewModel.onVisible()
    fun refresh() = viewModel.refresh()
    fun retry() = viewModel.retry()
    fun dismissRefreshError() = viewModel.dismissRefreshError()
    fun createAccountStore(): CreateAccountStore = createAccountStore(accounts)
}
