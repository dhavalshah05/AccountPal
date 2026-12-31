package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.feature.reports.common.LedgerTotalsRange
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerContent
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerMode
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenError
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerScreenState
import dev.cwd.accountpal.feature.reports.ledger.AccountLedgerViewModel
import dev.cwd.accountpal.feature.reports.ledger.LedgerDateGroup
import dev.cwd.accountpal.ui.components.DateHeader
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.components.DeferredContent
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.ScreenHeader
import dev.cwd.accountpal.ui.components.rememberDeferredContent
import dev.cwd.accountpal.ui.components.revealModifier
import dev.cwd.accountpal.ui.message

@Composable
internal fun LedgerRoute(
    name: String,
    mode: AccountLedgerMode,
    reports: ReportsRepository,
    totalsRange: LedgerTotalsRange,
    onBack: () -> Unit,
) {
    val model = viewModel { AccountLedgerViewModel(name, mode, reports, totalsRange) }
    val state by model.state.collectAsStateWithLifecycle()
    LedgerScreen(state, model::applyTotalsRange, model::refresh, model::dismissRefreshError, onBack)
}

@Composable
private fun LedgerScreen(
    state: AccountLedgerScreenState,
    onApply: (DateRange) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
) {
    val presentation = rememberDeferredContent(state.content == AccountLedgerContent.Loading)
    val content = state.content.takeIf { presentation == DeferredContent.VISIBLE }
    val loaded = content as? AccountLedgerContent.Loaded
    val reveal = presentation.revealModifier()
    val fullHistory = state.mode == AccountLedgerMode.FullHistory
    var filtering by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            ScreenHeader("Account ledger", enabled = true, onBack = onBack)
            key(state.range) {
                ReportList(
                    loaded?.isRefreshing == true, loaded?.refreshError?.message(), onRefresh, onDismiss,
                    actions = if (fullHistory) {
                        {
                            FilledTonalButton(
                                onClick = { filtering = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = MaterialTheme.shapes.medium,
                            ) { Text("Filter totals") }
                        }
                    } else null,
                ) {
                    item("account") {
                        LedgerHeader(state.accountName, loaded?.account?.enabled, state.range, fullHistory, reveal)
                    }
                    if (presentation == DeferredContent.PLACEHOLDER) {
                        item("placeholder") {
                            ReportPlaceholder("Loading account ledger", rows = if (fullHistory) 3 else 4)
                        }
                    }
                    when (content) {
                        is AccountLedgerContent.Error -> item("error") {
                            Box(reveal) { ErrorBanner(content.error.message(), onRetry = onRefresh) }
                        }
                        is AccountLedgerContent.Loaded -> ledgerHistory(content, fullHistory, reveal)
                        AccountLedgerContent.Loading, null -> Unit
                    }
                }
            }
        }
    }
    if (filtering) {
        DateRangeSheet(
            range = state.range,
            onApply = {
                filtering = false
                onApply(it)
            },
            onDismiss = { filtering = false },
        )
    }
}

private fun LazyListScope.ledgerHistory(content: AccountLedgerContent.Loaded, fullHistory: Boolean, reveal: Modifier) {
    item("summary") { Box(reveal) { LedgerTotals(content.summary) } }
    item("history") {
        Text(
            "Transaction history",
            reveal.padding(top = 20.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
    }
    if (content.groups.isEmpty()) {
        item {
            Box(reveal) {
                ReportEmpty(if (fullHistory) "No transactions for this account yet." else "No transactions in this period.")
            }
        }
    }
    content.groups.forEach { ledgerDay(it, reveal) }
}

private fun LazyListScope.ledgerDay(group: LedgerDateGroup, reveal: Modifier) {
    val count = group.entries.size
    val summary = if (count == 1) "1 transaction" else "$count transactions"
    stickyHeader(key = "date-${group.date}") { Box(reveal) { DateHeader(group.date, summary) } }
    itemsIndexed(group.entries, key = { _, entry -> "entry-${entry.id}" }) { index, entry ->
        Box(reveal) { LedgerRow(entry, last = index == group.entries.lastIndex) }
    }
}

private fun AccountLedgerScreenError.message(): String = when (this) {
    is AccountLedgerScreenError.Common -> error.message()
    is AccountLedgerScreenError.Ledger -> when (error) {
        LedgerError.INVALID_DATE_RANGE -> "End date must be on or after start date."
        LedgerError.ACCOUNT_UNAVAILABLE -> "This account is unavailable. Go back and choose another account."
    }
}
