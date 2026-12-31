@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.reports.BreakdownAccount
import dev.cwd.accountpal.api.reports.BreakdownSection
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownContent
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownScreenState
import dev.cwd.accountpal.feature.reports.breakdown.calculation
import dev.cwd.accountpal.feature.reports.breakdown.netWorthEquation

@JsExport
enum class WebFinancialMetric { INCOME, EXPENSES, ASSETS, LIABILITIES, NET_WORTH }

@JsExport
class WebBreakdownAccount internal constructor(row: BreakdownAccount, metric: FinancialMetric) {
    val id = row.account.id
    val name = row.account.name
    val amount = formatMoney(row.amount)
    val calculation = row.activity?.calculation(metric)
}

@JsExport
class WebBreakdownSection internal constructor(section: BreakdownSection, metric: FinancialMetric) {
    val accountType = WebAccountType.valueOf(section.accountType.name)
    val total = formatMoney(section.total)
    val accounts = section.accounts.map { WebBreakdownAccount(it, metric) }.asJsReadonlyArrayView()
}

@JsExport
sealed class WebBreakdownContent {
    object Loading : WebBreakdownContent()
    object SummaryMismatch : WebBreakdownContent()

    class Error internal constructor(content: MetricBreakdownContent.Error) : WebBreakdownContent() {
        val error = content.error.toWebError()
    }

    class Loaded internal constructor(content: MetricBreakdownContent.Loaded) : WebBreakdownContent() {
        private val breakdown = content.breakdown
        val sections = breakdown.sections.map { WebBreakdownSection(it, breakdown.metric) }.asJsReadonlyArrayView()
        val equation = if (breakdown.metric == FinancialMetric.NET_WORTH) {
            netWorthEquation(breakdown.sections[0].total, breakdown.sections[1].total)
        } else null
    }
}

@JsExport
class MetricBreakdownSnapshot internal constructor(state: MetricBreakdownScreenState) {
    val metric = WebFinancialMetric.valueOf(state.metric.name)
    val total = formatMoney(state.total)
    val start = state.ledgerRange.start?.toString()
    val end = state.ledgerRange.end?.toString()
    val periodLabel = state.periodLabel
    val isActivity = state.metric.isActivity
    val content = when (val content = state.content) {
        MetricBreakdownContent.Loading -> WebBreakdownContent.Loading
        MetricBreakdownContent.SummaryMismatch -> WebBreakdownContent.SummaryMismatch
        is MetricBreakdownContent.Error -> WebBreakdownContent.Error(content)
        is MetricBreakdownContent.Loaded -> WebBreakdownContent.Loaded(content)
    }
}
