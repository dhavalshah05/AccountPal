@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.common.closingDateLabel
import dev.cwd.accountpal.api.common.formatMagnitude
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.feature.reports.balances.BalanceCounts
import dev.cwd.accountpal.feature.reports.balances.BalancesContent
import dev.cwd.accountpal.feature.reports.balances.BalancesScreenState
import dev.cwd.accountpal.feature.reports.common.ReportPeriod

@JsExport
enum class WebBalanceSide { CREDIT, DEBIT, SETTLED }

@JsExport
enum class WebBalanceSortOrder { NAME_ASC, NAME_DESC, HIGHEST_BALANCE, LOWEST_BALANCE }

@JsExport
enum class WebBalancesEmptyReason { NO_ACCOUNTS, NO_CREDIT_ACCOUNTS, NO_DEBIT_ACCOUNTS, NO_SETTLED_ACCOUNTS }

@JsExport
enum class WebReportPeriodKind { THIS_MONTH, LIFETIME, CUSTOM }

@JsExport
class WebReportPeriod internal constructor(period: ReportPeriod) {
    val kind = when (period) {
        is ReportPeriod.ThisMonth -> WebReportPeriodKind.THIS_MONTH
        ReportPeriod.Lifetime -> WebReportPeriodKind.LIFETIME
        is ReportPeriod.Custom -> WebReportPeriodKind.CUSTOM
    }
    val start = period.range.start?.toString()
    val end = period.range.end?.toString()
    val rangeLabel = period.range.label()
    val closingDateLabel = period.range.closingDateLabel()
    val balanceCaption = period.balanceCaption
}

@JsExport
class WebBalanceCounts internal constructor(counts: BalanceCounts) {
    val credit = counts.credit
    val debit = counts.debit
    val settled = counts.settled
}

@JsExport
class WebAccountBalance internal constructor(balance: AccountBalance) {
    val name = balance.name
    val amount = formatMagnitude(balance.net)
}

@JsExport
sealed class WebBalancesContent {
    object Loading : WebBalancesContent()

    class Error internal constructor(content: BalancesContent.Error) : WebBalancesContent() {
        val error = WebCommonError.valueOf(content.error.name)
    }

    class Loaded internal constructor(content: BalancesContent.Loaded) : WebBalancesContent() {
        val balances = content.balances.map(::WebAccountBalance).asJsReadonlyArrayView()
        val counts = WebBalanceCounts(content.counts)
        val emptyReason = content.emptyReason?.let { WebBalancesEmptyReason.valueOf(it.name) }
        val isRefreshing = content.isRefreshing
        val refreshError = content.refreshError?.let { WebCommonError.valueOf(it.name) }
    }
}

@JsExport
class BalancesSnapshot internal constructor(state: BalancesScreenState) {
    val period = WebReportPeriod(state.period)
    val selectedSide = WebBalanceSide.valueOf(state.selectedSide.name)
    val showZeroBalances = state.showZeroBalances
    val sortOrder = WebBalanceSortOrder.valueOf(state.sortOrder.name)
    val content = when (val content = state.content) {
        BalancesContent.Loading -> WebBalancesContent.Loading
        is BalancesContent.Error -> WebBalancesContent.Error(content)
        is BalancesContent.Loaded -> WebBalancesContent.Loaded(content)
    }
}
