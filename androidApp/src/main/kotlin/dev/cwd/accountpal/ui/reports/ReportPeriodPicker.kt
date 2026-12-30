package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import kotlinx.datetime.LocalDate

@Composable
internal fun ReportPeriodPicker(
    period: ReportPeriod,
    onMonth: () -> Unit,
    onLifetime: () -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(period is ReportPeriod.ThisMonth, {
            if (period !is ReportPeriod.ThisMonth) haptics.selection()
            onMonth()
        }, label = { Text("This month") })
        FilterChip(period is ReportPeriod.Lifetime, {
            if (period !is ReportPeriod.Lifetime) haptics.selection()
            onLifetime()
        }, label = { Text("Lifetime") })
        FilterChip(period is ReportPeriod.Custom, { choosing = true }, label = { Text("Custom") })
    }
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
