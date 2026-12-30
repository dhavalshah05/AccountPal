package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.feature.reports.balances.BalanceSortOrder
import dev.cwd.accountpal.feature.reports.common.ReportPeriod
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import kotlinx.datetime.LocalDate

@Composable
internal fun BalancePeriodCaption(period: ReportPeriod) {
    val caption = when (period) {
        is ReportPeriod.ThisMonth -> "As of ${period.today.label()}"
        is ReportPeriod.Custom -> "As of ${period.end.label()} · Ledger from ${period.start.label()}"
        ReportPeriod.Lifetime -> "All dates"
    }
    Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BalanceOptions(
    period: ReportPeriod,
    order: BalanceSortOrder,
    onMonth: () -> Unit,
    onLifetime: () -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    onSort: (BalanceSortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Period", style = MaterialTheme.typography.headlineSmall)
            ReportPeriodPicker(
                period,
                onMonth = {
                    onDismiss()
                    onMonth()
                },
                onLifetime = {
                    onDismiss()
                    onLifetime()
                },
                onCustom = { start, end ->
                    onDismiss()
                    onCustom(start, end)
                },
            )
            Text("Sort by", style = MaterialTheme.typography.headlineSmall)
            BalanceSortPicker(order) {
                onDismiss()
                onSort(it)
            }
        }
    }
}

@Composable
private fun BalanceSortPicker(order: BalanceSortOrder, onSort: (BalanceSortOrder) -> Unit) {
    val haptics = LocalAppHaptics.current
    Column(Modifier.selectableGroup()) {
        BalanceSortOrder.entries.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(order == option, role = Role.RadioButton) {
                        if (order != option) haptics.selection()
                        onSort(option)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(option.label(), Modifier.weight(1f))
                RadioButton(selected = order == option, onClick = null)
            }
        }
    }
}

internal fun BalanceSortOrder.label(): String = when (this) {
    BalanceSortOrder.NAME_ASC -> "Name A–Z"
    BalanceSortOrder.NAME_DESC -> "Name Z–A"
    BalanceSortOrder.HIGHEST_BALANCE -> "Highest balance"
    BalanceSortOrder.LOWEST_BALANCE -> "Lowest balance"
}
