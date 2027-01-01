package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.balances.BalancesContent
import dev.cwd.accountpal.feature.reports.balances.BalancesEmptyReason
import dev.cwd.accountpal.feature.reports.balances.BalancesScreenState
import dev.cwd.accountpal.feature.reports.balances.BalancesViewModel
import dev.cwd.accountpal.feature.reports.common.ReportPeriodState
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs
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
        onShowZeroBalances = model::setShowZeroBalances,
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
    onShowZeroBalances: (Boolean) -> Unit,
    onSort: (BalanceSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenLedger: (String) -> Unit,
) {
    val loaded = state.content as? BalancesContent.Loaded
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    key(state.period, state.selectedSide, state.sortOrder) {
        ReportList(
            loaded?.isRefreshing == true, loaded?.refreshError?.message(), onRefresh, onDismiss,
            actions = { BalanceActions(loaded, state.selectedSide, onSelectSide, onAddAccount) { optionsOpen = true } },
        ) {
            item("header") {
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account balances", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                    BalancePeriodCaption(state.period)
                    if (loaded != null && loaded.emptyReason != BalancesEmptyReason.NO_ACCOUNTS) {
                        ZeroBalanceSwitch(state.showZeroBalances, loaded.counts.settled, onShowZeroBalances)
                    }
                    Text(
                        "Sort: ${state.sortOrder.label()}",
                        Modifier.padding(bottom = 10.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (val content = state.content) {
                BalancesContent.Loading -> item { ReportLoading() }
                is BalancesContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRefresh) }
                is BalancesContent.Loaded -> balanceRows(content, onOpenLedger)
            }
        }
    }
    if (optionsOpen) {
        BalanceOptions(state.period, state.sortOrder, onMonth, onLifetime, onCustom, onSort) { optionsOpen = false }
    }
}

@Composable
private fun ZeroBalanceSwitch(checked: Boolean, count: Int, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Show zero balances ($count)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun RowScope.BalanceActions(
    loaded: BalancesContent.Loaded?,
    side: BalanceSide,
    onSelectSide: (BalanceSide) -> Unit,
    onAddAccount: () -> Unit,
    onOptions: () -> Unit,
) {
    if (loaded == null) {
        Button(
            onClick = onOptions,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text("Period and sort") }
        return
    }
    if (loaded.emptyReason == BalancesEmptyReason.NO_ACCOUNTS) {
        Button(
            onClick = onAddAccount,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text("Add an account") }
    } else {
        val counts = loaded.counts
        FilterTabs(Modifier.weight(1f)) {
            FilterTab("Credit", counts.credit, side == BalanceSide.CREDIT) { onSelectSide(BalanceSide.CREDIT) }
            FilterTab("Debit", counts.debit, side == BalanceSide.DEBIT) { onSelectSide(BalanceSide.DEBIT) }
        }
    }
    FilledTonalIconButton(onClick = onOptions, modifier = Modifier.size(48.dp), shape = MaterialTheme.shapes.medium) {
        Icon(painterResource(R.drawable.ic_options), "Period and sort")
    }
}

private fun LazyListScope.balanceRows(content: BalancesContent.Loaded, onOpenLedger: (String) -> Unit) {
    content.emptyReason?.let { reason -> item { ReportEmpty(reason.message()) } }
    items(content.balances, key = { "balance-${it.name}" }) { balance ->
        ReportAccountRow(balance.name, balance.net, showMagnitude = true) { onOpenLedger(balance.name) }
    }
}

private fun BalancesEmptyReason.message(): String = when (this) {
    BalancesEmptyReason.NO_ACCOUNTS -> "Your ledger has no accounts yet."
    BalancesEmptyReason.NO_CREDIT_ACCOUNTS -> "No credit accounts."
    BalancesEmptyReason.NO_DEBIT_ACCOUNTS -> "No debit accounts."
    BalancesEmptyReason.NO_SETTLED_ACCOUNTS -> "No settled accounts."
}
