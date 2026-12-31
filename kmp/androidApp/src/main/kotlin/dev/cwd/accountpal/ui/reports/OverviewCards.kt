package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.closingDateLabel
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.reports.FinancialMetric
import dev.cwd.accountpal.api.reports.FinancialSummary

private val reportGradient = Brush.linearGradient(listOf(Color(0xFF28234F), Color(0xFF443694)))

@Composable
internal fun ReportTotalCard(
    period: String,
    total: ReportAmount,
    title: String? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(reportGradient)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Text(
                period, Modifier.padding(top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelMedium, color = Color(0xFFD4CCFF),
            )
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            Text(formatMoney(total), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineLarge)
            content()
        }
    }
}

@Composable
internal fun SavingsCard(summary: FinancialSummary, range: DateRange, onMetric: (FinancialMetric) -> Unit) {
    ReportTotalCard(range.label(), summary.savings, "Savings") {
        MetricRow(FinancialMetric.INCOME, summary.income, onMetric)
        MetricRow(FinancialMetric.EXPENSES, summary.expenses, onMetric)
    }
}

@Composable
internal fun FinancialPositionCard(summary: FinancialSummary, range: DateRange, onMetric: (FinancialMetric) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 6.dp)) {
            Text("Financial position", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(
                range.closingDateLabel(), Modifier.padding(bottom = 10.dp),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            MetricRow(FinancialMetric.ASSETS, summary.assets, onMetric)
            MetricRow(FinancialMetric.LIABILITIES, summary.liabilities, onMetric)
            MetricRow(FinancialMetric.NET_WORTH, summary.netWorth, onMetric)
        }
    }
}

@Composable
private fun MetricRow(metric: FinancialMetric, amount: ReportAmount, onMetric: (FinancialMetric) -> Unit) {
    val highlight = metric == FinancialMetric.NET_WORTH
    val color = if (highlight) MaterialTheme.colorScheme.primary else LocalContentColor.current
    HorizontalDivider(color = if (metric.isActivity) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = "View calculation by account") { onMetric(metric) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                metric.label(), Modifier.padding(end = 8.dp), color = color,
                style = if (highlight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            )
            Text(formatMoney(amount), color = color, style = MaterialTheme.typography.titleMedium)
        }
        ReportChevron(color)
    }
}
