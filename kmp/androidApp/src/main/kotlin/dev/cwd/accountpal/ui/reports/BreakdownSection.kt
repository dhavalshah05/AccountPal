package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.reports.BreakdownSection
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.feature.reports.breakdown.calculation

internal fun LazyListScope.breakdownSection(
    section: BreakdownSection,
    metric: FinancialMetric,
    reveal: Modifier,
    onOpenLedger: (String) -> Unit,
) {
    item("section-${section.accountType}") {
        FlowRow(
            modifier = reveal.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp)
                .semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(section.accountType.sectionTitle(), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.headlineSmall)
            if (metric == FinancialMetric.NET_WORTH) {
                Text(formatMoney(section.total), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (section.accounts.isEmpty()) {
        item {
            Box(reveal) { ReportEmpty(if (metric.isActivity) "No entries in this period." else "No accounts in this group.") }
        }
    }
    items(section.accounts, key = { "account-${it.account.id}" }) { row ->
        Box(reveal) {
            ReportAccountRow(
                name = row.account.name,
                amount = row.amount,
                calculation = row.activity?.calculation(metric),
            ) {
                onOpenLedger(row.account.name)
            }
        }
    }
}
