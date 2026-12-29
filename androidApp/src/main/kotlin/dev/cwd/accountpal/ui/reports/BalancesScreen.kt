package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.balances.BalancesContent
import dev.cwd.accountpal.feature.reports.balances.BalancesEmptyReason
import dev.cwd.accountpal.feature.reports.balances.BalancesScreenState
import dev.cwd.accountpal.feature.reports.balances.BalancesViewModel
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.ui.components.AccountAvatar
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs
import dev.cwd.accountpal.ui.formatting.formatMagnitude
import dev.cwd.accountpal.ui.message
import kotlinx.datetime.LocalDate

@Composable
internal fun BalancesRoute(
    reports: ReportsRepository,
    accounts: AccountsRepository,
    transactions: TransactionsRepository,
    periods: ReportPeriodState,
    onAddAccount: () -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    val model = viewModel { BalancesViewModel(reports, accounts, transactions, periods) }
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.onVisible() }
    BalancesScreen(
        state = state,
        onMonth = model::selectThisMonth,
        onLifetime = model::selectLifetime,
        onCustom = model::applyCustomRange,
        onSelectSide = model::onSideSelected,
        onSort = model::onSortOrderChanged,
        onRefresh = model::refresh,
        onDismiss = model::dismissRefreshError,
        onAddAccount = onAddAccount,
        onOpenLedger = onOpenLedger,
    )
}

@Composable
private fun BalancesScreen(
    state: BalancesScreenState,
    onMonth: () -> Unit,
    onLifetime: () -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    onSelectSide: (BalanceSide) -> Unit,
    onSort: (BalanceSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    val loaded = state.content as? BalancesContent.Loaded
    key(state.period, state.selectedSide, state.sortOrder) {
        ReportList(loaded?.isRefreshing == true, loaded?.refreshError?.message(), onRefresh, onDismiss) {
            item("header") {
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account balances", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                    ReportPeriodPicker(state.period, onMonth, onLifetime, onCustom)
                }
            }
            when (val content = state.content) {
                BalancesContent.Loading -> item { ReportLoading() }
                is BalancesContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRefresh) }
                is BalancesContent.Loaded -> balanceRows(content, state, onSelectSide, onSort, onAddAccount, onOpenLedger)
            }
        }
    }
}

private fun LazyListScope.balanceRows(
    content: BalancesContent.Loaded,
    state: BalancesScreenState,
    onSelectSide: (BalanceSide) -> Unit,
    onSort: (BalanceSortOrder) -> Unit,
    onAddAccount: () -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    if (content.emptyReason == BalancesEmptyReason.NO_ACCOUNTS) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ReportEmpty(BalancesEmptyReason.NO_ACCOUNTS.message())
                Button(onClick = onAddAccount, shape = MaterialTheme.shapes.medium) { Text("Add an account") }
            }
        }
        return
    }
    item("filters") {
        val counts = content.counts
        val side = state.selectedSide
        FilterTabs {
            FilterTab("Credit", counts.credit, side == BalanceSide.CREDIT) { onSelectSide(BalanceSide.CREDIT) }
            FilterTab("Debit", counts.debit, side == BalanceSide.DEBIT) { onSelectSide(BalanceSide.DEBIT) }
            FilterTab("Settled", counts.settled, side == BalanceSide.SETTLED) { onSelectSide(BalanceSide.SETTLED) }
        }
        BalanceSortPicker(state.sortOrder, onSort)
    }
    content.emptyReason?.let { reason -> item { ReportEmpty(reason.message()) } }
    items(content.balances, key = { "balance-${it.name}" }) { balance ->
        BalanceRow(balance) { onOpenLedger(balance.name) }
    }
}

private fun BalancesEmptyReason.message(): String = when (this) {
    BalancesEmptyReason.NO_ACCOUNTS -> "Your ledger has no accounts yet."
    BalancesEmptyReason.NO_CREDIT_ACCOUNTS -> "No credit accounts."
    BalancesEmptyReason.NO_DEBIT_ACCOUNTS -> "No debit accounts."
    BalancesEmptyReason.NO_SETTLED_ACCOUNTS -> "No settled accounts."
}

@Composable
private fun BalanceRow(balance: AccountBalance, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(balance.name)
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(balance.name, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                Text(formatMagnitude(balance.net), style = MaterialTheme.typography.titleMedium, color = colors.primary)
            }
            Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp).rotate(-90f), tint = colors.onSurfaceVariant)
        }
    }
}
