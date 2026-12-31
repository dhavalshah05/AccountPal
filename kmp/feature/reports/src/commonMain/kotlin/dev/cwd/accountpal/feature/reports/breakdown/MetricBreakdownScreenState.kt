package dev.cwd.accountpal.feature.reports.breakdown

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.closingDateLabel
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.MetricBreakdown
import dev.cwd.accountpal.feature.reports.common.ReportLoadError

data class MetricBreakdownScreenState(
    val metric: FinancialMetric,
    val range: DateRange,
    val total: ReportAmount,
    val content: MetricBreakdownContent = MetricBreakdownContent.Loading,
) {
    val periodLabel: String get() = if (metric.isActivity) range.label() else range.closingDateLabel()
    val ledgerRange: DateRange get() = if (metric.isActivity) range else DateRange(end = range.end)
}

sealed interface MetricBreakdownContent {
    data object Loading : MetricBreakdownContent
    data class Loaded(val breakdown: MetricBreakdown) : MetricBreakdownContent
    data class Error(val error: ReportLoadError) : MetricBreakdownContent
    data object SummaryMismatch : MetricBreakdownContent
}
