package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.formatting.label
import kotlinx.datetime.LocalDate

@Composable
internal fun ReportPeriodPicker(
    period: ReportPeriod,
    onMonth: () -> Unit,
    onLifetime: () -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(period is ReportPeriod.ThisMonth, onMonth, label = { Text("This month") })
        FilterChip(period is ReportPeriod.Lifetime, onLifetime, label = { Text("Lifetime") })
        FilterChip(period is ReportPeriod.Custom, { choosing = true }, label = { Text("Custom") })
    }
    val caption = when (period) {
        is ReportPeriod.ThisMonth -> "As of ${period.today.label()}"
        is ReportPeriod.Custom -> "As of ${period.end.label()} · Ledger from ${period.start.label()}"
        ReportPeriod.Lifetime -> "All dates"
    }
    Text(
        caption,
        Modifier.padding(bottom = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (choosing) {
        DateRangeSheet(
            range = period.range,
            requireBothDates = true,
            onApply = { range ->
                choosing = false
                val start = range.start
                val end = range.end
                if (start != null && end != null) onCustom(start, end) else onLifetime()
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
internal fun BalanceSortPicker(order: BalanceSortOrder, onSort: (BalanceSortOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Box {
            TextButton(onClick = { expanded = true }) {
                Text("Sort: ${order.label()}")
                Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                BalanceSortOrder.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label()) },
                        leadingIcon = { RadioButton(selected = order == option, onClick = null) },
                        onClick = {
                            expanded = false
                            onSort(option)
                        },
                    )
                }
            }
        }
    }
}

private fun BalanceSortOrder.label(): String = when (this) {
    BalanceSortOrder.NAME_ASC -> "Name A–Z"
    BalanceSortOrder.NAME_DESC -> "Name Z–A"
    BalanceSortOrder.HIGHEST_BALANCE -> "Highest balance"
    BalanceSortOrder.LOWEST_BALANCE -> "Lowest balance"
}
