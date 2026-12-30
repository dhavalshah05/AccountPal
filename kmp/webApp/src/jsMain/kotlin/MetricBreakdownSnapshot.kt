@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.reports.BreakdownAccount
import dev.cwd.accountpal.api.reports.BreakdownSection
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownContent
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownScreenState

@JsExport
enum class WebFinancialMetric { INCOME, EXPENSES, ASSETS, LIABILITIES, NET_WORTH }

@JsExport
class WebBreakdownAccount internal constructor(row: BreakdownAccount) {
    val id = row.account.id
    val name = row.account.name
    val amount = row.amount.toRupeeDecimal()
    val debit = row.activity?.debit?.toRupeeDecimal()
    val credit = row.activity?.credit?.toRupeeDecimal()
}

@JsExport
class WebBreakdownSection internal constructor(section: BreakdownSection) {
    val accountType = WebAccountType.valueOf(section.accountType.name)
    val total = section.total.toRupeeDecimal()
    val accounts = section.accounts.map(::WebBreakdownAccount).asJsReadonlyArrayView()
}

@JsExport
sealed class WebBreakdownContent {
    object Loading : WebBreakdownContent()
    object SummaryMismatch : WebBreakdownContent()

    class Error internal constructor(content: MetricBreakdownContent.Error) : WebBreakdownContent() {
        val error = content.error.toWebError()
    }

    class Loaded internal constructor(content: MetricBreakdownContent.Loaded) : WebBreakdownContent() {
        val sections = content.breakdown.sections.map(::WebBreakdownSection).asJsReadonlyArrayView()
    }
}

@JsExport
class MetricBreakdownSnapshot internal constructor(state: MetricBreakdownScreenState) {
    val metric = WebFinancialMetric.valueOf(state.metric.name)
    val total = state.total.toRupeeDecimal()
    val start = state.ledgerRange.start?.toString()
    val end = state.ledgerRange.end?.toString()
    val isActivity = state.metric.isActivity
    val content = when (val content = state.content) {
        MetricBreakdownContent.Loading -> WebBreakdownContent.Loading
        MetricBreakdownContent.SummaryMismatch -> WebBreakdownContent.SummaryMismatch
        is MetricBreakdownContent.Error -> WebBreakdownContent.Error(content)
        is MetricBreakdownContent.Loaded -> WebBreakdownContent.Loaded(content)
    }
}
