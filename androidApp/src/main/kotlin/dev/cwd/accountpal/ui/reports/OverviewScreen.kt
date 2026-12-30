package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.feature.reports.overview.OverviewContent
import dev.cwd.accountpal.feature.reports.overview.OverviewScreenState
import dev.cwd.accountpal.feature.reports.overview.OverviewViewModel
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.ScreenWithActionBar
import dev.cwd.accountpal.ui.formatting.label
import kotlinx.datetime.LocalDate

@Composable
internal fun OverviewRoute(
    reports: ReportsRepository,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    periods: ReportPeriodState,
    consumeRefresh: () -> Boolean,
    onOpenBreakdown: (FinancialMetric, FinancialSummary, DateRange) -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    val model = viewModel { OverviewViewModel(reports, accounts, transactions, periods) }
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (consumeRefresh()) model.refresh() else model.onVisible()
    }
    OverviewScreen(
        state = state,
        onMonth = model::selectThisMonth,
        onLifetime = model::selectLifetime,
        onCustom = model::applyCustomRange,
        onRefresh = model::refresh,
        onDismiss = model::dismissRefreshError,
        onOpenBreakdown = onOpenBreakdown,
        onOpenLedger = onOpenLedger,
    )
}

@Composable
private fun OverviewScreen(
    state: OverviewScreenState,
    onMonth: () -> Unit,
    onLifetime: () -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onOpenBreakdown: (FinancialMetric, FinancialSummary, DateRange) -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    val loaded = state.content as? OverviewContent.Loaded
    val range = state.period.range
    val listState = key(range) { rememberLazyListState() }
    ScreenWithActionBar(listState, actions = {
        ReportPeriodPicker(state.period, onMonth, onLifetime, onCustom, inActionBar = true)
    }) {
        ReportList(loaded?.isRefreshing == true, loaded?.refreshError?.message(), onRefresh, onDismiss, listState) {
            item("header") {
                Text(
                    "Overview",
                    Modifier.padding(top = 16.dp, bottom = 10.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
            when (val content = state.content) {
                OverviewContent.Loading -> item { ReportLoading() }
                is OverviewContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRefresh) }
                is OverviewContent.Loaded -> overviewReport(content.summary, range, onOpenLedger) { metric ->
                    onOpenBreakdown(metric, content.summary, range)
                }
            }
        }
    }
}

private fun LazyListScope.overviewReport(
    summary: FinancialSummary,
    range: DateRange,
    onOpenLedger: (String) -> Unit,
    onMetric: (FinancialMetric) -> Unit,
) {
    item("savings") { SavingsCard(summary, range, onMetric) }
    item("position") { FinancialPositionCard(summary, range, onMetric) }
    item("expenses") {
        Column(Modifier.padding(top = 20.dp, bottom = 10.dp)) {
            Text("Expenses by account", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(range.label(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (summary.expensesByAccount.isEmpty()) item { ReportEmpty("No expense accounts yet.") }
    items(summary.expensesByAccount, key = { "expense-${it.id}" }) { expense ->
        ReportAccountRow(expense.name, expense.amount) { onOpenLedger(expense.name) }
    }
}
