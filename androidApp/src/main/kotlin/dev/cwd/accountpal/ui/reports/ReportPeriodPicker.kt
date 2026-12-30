package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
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
    inActionBar: Boolean = false,
) {
    val haptics = LocalAppHaptics.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PeriodOption("This month", period is ReportPeriod.ThisMonth, inActionBar) {
            if (period !is ReportPeriod.ThisMonth) haptics.selection()
            onMonth()
        }
        PeriodOption("Lifetime", period is ReportPeriod.Lifetime, inActionBar) {
            if (period !is ReportPeriod.Lifetime) haptics.selection()
            onLifetime()
        }
        PeriodOption("Custom", period is ReportPeriod.Custom, inActionBar) { choosing = true }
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

@Composable
private fun RowScope.PeriodOption(label: String, selected: Boolean, inActionBar: Boolean, onClick: () -> Unit) {
    if (!inActionBar) {
        FilterChip(selected, onClick, label = { Text(label) })
        return
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.weight(1f),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surface,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Box(Modifier.heightIn(min = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}
