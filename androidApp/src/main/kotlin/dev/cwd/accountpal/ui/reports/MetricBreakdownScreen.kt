package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownContent
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownScreenState
import dev.cwd.accountpal.feature.reports.breakdown.MetricBreakdownViewModel
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.ScreenHeader
import dev.cwd.accountpal.ui.formatting.label

@Composable
internal fun MetricBreakdownRoute(
    metric: FinancialMetric,
    summary: FinancialSummary,
    range: DateRange,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    onBack: () -> Unit,
    onRefreshOverview: () -> Unit,
    onOpenLedger: (String, DateRange) -> Unit,
) {
    val model = viewModel { MetricBreakdownViewModel(metric, summary, range, accounts, transactions) }
    val state by model.state.collectAsStateWithLifecycle()
    MetricBreakdownScreen(
        state = state,
        equation = if (metric == FinancialMetric.NET_WORTH) netWorthEquation(summary.assets, summary.liabilities) else null,
        onBack = onBack,
        onRetry = model::retry,
        onRefreshOverview = onRefreshOverview,
        onOpenLedger = { name -> onOpenLedger(name, state.ledgerRange) },
    )
}

@Composable
private fun MetricBreakdownScreen(
    state: MetricBreakdownScreenState,
    equation: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRefreshOverview: () -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            ScreenHeader(state.metric.label(), enabled = true, onBack = onBack)
            LazyColumn(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                item("total") { BreakdownTotal(state, equation) }
                when (val content = state.content) {
                    MetricBreakdownContent.Loading -> item { ReportLoading() }
                    is MetricBreakdownContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRetry) }
                    MetricBreakdownContent.SummaryMismatch -> item { SummaryMismatch(onRefreshOverview) }
                    is MetricBreakdownContent.Loaded -> content.breakdown.sections.forEach { section ->
                        breakdownSection(section, state.metric, onOpenLedger)
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownTotal(state: MetricBreakdownScreenState, equation: String?) {
    val period = if (state.metric.isActivity) state.range.label() else state.range.closingDateLabel()
    ReportTotalCard(period, state.total) {
        Text(state.metric.explanation(), style = MaterialTheme.typography.bodyMedium)
        if (equation != null) {
            Text(equation, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SummaryMismatch(onRefreshOverview: () -> Unit) {
    Column {
        ErrorBanner("These accounts no longer match the Overview total.")
        Button(
            onClick = onRefreshOverview,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text("Refresh Overview") }
    }
}
