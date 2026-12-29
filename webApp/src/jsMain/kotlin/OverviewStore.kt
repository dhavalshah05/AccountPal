@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownViewModel
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.reports.overview.OverviewContent
import dev.cwd.accountpal.feature.reports.overview.OverviewViewModel

@JsExport
typealias OverviewStore = ScreenStore<OverviewSnapshot, OverviewActions>

internal fun createOverviewStore(
    reports: ReportsRepository,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    periods: ReportPeriodState,
): OverviewStore {
    val model = OverviewViewModel(reports, accounts, transactions, periods)
    return screenStore(model.state, OverviewActions(model, accounts, transactions), model::close, ::OverviewSnapshot)
}

@JsExport
class OverviewActions internal constructor(
    private val model: OverviewViewModel,
    private val accounts: AccountsRepository,
    private val transactions: TransactionsRepository,
) {
    fun selectThisMonth() = model.selectThisMonth()
    fun selectLifetime() = model.selectLifetime()

    fun applyCustomRange(start: String, end: String): Boolean {
        val range = parseDateRange(start, end) ?: return false
        return model.applyCustomRange(range.start ?: return false, range.end ?: return false)
    }

    fun onVisible() = model.onVisible()
    fun refresh() = model.refresh()
    fun retry() = model.retry()
    fun dismissRefreshError() = model.dismissRefreshError()

    fun createMetricBreakdownStore(metric: WebFinancialMetric): MetricBreakdownStore? {
        val state = model.state.value
        val loaded = state.content as? OverviewContent.Loaded ?: return null
        val breakdown = MetricBreakdownViewModel(
            FinancialMetric.valueOf(metric.name), loaded.summary, state.period.range, accounts, transactions,
        )
        return createBreakdownStore(breakdown)
    }
}
