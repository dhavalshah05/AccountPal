@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.reports.ExpenseAccount
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import dev.cwd.accountpal.feature.reports.overview.OverviewContent
import dev.cwd.accountpal.feature.reports.overview.OverviewScreenState

@JsExport
enum class WebReportError {
    NETWORK_UNAVAILABLE, TIMEOUT, UNAUTHORIZED, SERVER_ERROR, UNKNOWN, INVALID_DATE_RANGE,
}

internal fun ReportLoadError.toWebError() = when (this) {
    is ReportLoadError.Common -> WebReportError.valueOf(error.name)
    ReportLoadError.InvalidDateRange -> WebReportError.INVALID_DATE_RANGE
}

@JsExport
class WebExpenseAccount internal constructor(row: ExpenseAccount) {
    val id = row.id
    val name = row.name
    val amount = row.amount.toRupeeDecimal()
}

@JsExport
sealed class WebOverviewContent {
    object Loading : WebOverviewContent()

    class Error internal constructor(content: OverviewContent.Error) : WebOverviewContent() {
        val error = content.error.toWebError()
    }

    class Loaded internal constructor(content: OverviewContent.Loaded) : WebOverviewContent() {
        val income = content.summary.income.toRupeeDecimal()
        val expenses = content.summary.expenses.toRupeeDecimal()
        val savings = content.summary.savings.toRupeeDecimal()
        val assets = content.summary.assets.toRupeeDecimal()
        val liabilities = content.summary.liabilities.toRupeeDecimal()
        val netWorth = content.summary.netWorth.toRupeeDecimal()
        val expensesByAccount = content.summary.expensesByAccount.map(::WebExpenseAccount).asJsReadonlyArrayView()
        val isRefreshing = content.isRefreshing
        val refreshError = content.refreshError?.toWebError()
    }
}

@JsExport
class OverviewSnapshot internal constructor(state: OverviewScreenState) {
    val period = WebReportPeriod(state.period)
    val content = when (val content = state.content) {
        OverviewContent.Loading -> WebOverviewContent.Loading
        is OverviewContent.Error -> WebOverviewContent.Error(content)
        is OverviewContent.Loaded -> WebOverviewContent.Loaded(content)
    }
}
