package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.api.reports.balanceSide
import dev.cwd.accountpal.feature.reports.ledger.LedgerSummary
import dev.cwd.accountpal.ui.formatting.formatMagnitude
import dev.cwd.accountpal.ui.formatting.label

@Composable
internal fun LedgerHeader(
    name: String,
    enabled: Boolean?,
    range: DateRange,
    fullHistory: Boolean,
    statusModifier: Modifier,
    onFilter: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        AccountStatus(enabled, statusModifier)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(range.label(), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleSmall)
            if (fullHistory) {
                FilledTonalButton(onClick = onFilter, shape = MaterialTheme.shapes.medium) { Text("Filter totals") }
            }
        }
        if (fullHistory) {
            Text(
                "Dates apply to totals only. History shows all transactions.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountStatus(enabled: Boolean?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val (label, background) = when (enabled) {
        true -> "Active account" to colors.secondaryContainer
        false -> "Disabled account" to colors.surfaceContainerHigh
        null -> "" to Color.Transparent
    }
    // Keep one line of space for the badge even before the account arrives.
    Surface(modifier, shape = MaterialTheme.shapes.small, color = background) {
        Text(
            label,
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
internal fun LedgerPlaceholder(fullHistory: Boolean) {
    val bar = Modifier.height(14.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
    Surface(
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "Loading account ledger"
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            repeat(if (fullHistory) 3 else 4) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Spacer(bar.fillMaxWidth(0.35f))
                    Spacer(bar.fillMaxWidth(0.3f))
                }
            }
        }
    }
}

@Composable
internal fun LedgerTotals(summary: LedgerSummary) {
    Surface(shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (summary) {
                is LedgerSummary.Report -> {
                    Total("Opening balance", summary.opening.balanceLabel())
                    DebitAndCredit(summary.debit, summary.credit)
                    Total("Closing balance", summary.closing.balanceLabel(), highlight = true)
                }
                is LedgerSummary.Totals -> {
                    DebitAndCredit(summary.debit, summary.credit)
                    Total("Net balance", summary.net.balanceLabel(), highlight = true)
                }
            }
        }
    }
}

@Composable
private fun DebitAndCredit(debit: ReportAmount, credit: ReportAmount) {
    Total("Total debit", formatMagnitude(debit))
    Total("Total credit", formatMagnitude(credit))
    HorizontalDivider()
}

internal fun ReportAmount.balanceLabel(): String = when (balanceSide) {
    BalanceSide.DEBIT -> "${formatMagnitude(this)} Debit"
    BalanceSide.CREDIT -> "${formatMagnitude(this)} Credit"
    BalanceSide.SETTLED -> formatMagnitude(this)
}

@Composable
private fun Total(label: String, amount: String, highlight: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text(amount, style = MaterialTheme.typography.titleMedium, color = if (highlight) colors.primary else colors.onSurface)
    }
}
