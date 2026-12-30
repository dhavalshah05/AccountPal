package dev.cwd.accountpal.feature.reports.overview

import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.feature.reports.common.ReportLoadError
import dev.cwd.accountpal.feature.reports.common.ReportPeriod

data class OverviewScreenState(
    val period: ReportPeriod,
    val content: OverviewContent = OverviewContent.Loading,
)

sealed interface OverviewContent {
    data object Loading : OverviewContent
    data class Error(val error: ReportLoadError) : OverviewContent
    data class Loaded(
        val summary: FinancialSummary,
        val isRefreshing: Boolean = false,
        val refreshError: ReportLoadError? = null,
    ) : OverviewContent
}
