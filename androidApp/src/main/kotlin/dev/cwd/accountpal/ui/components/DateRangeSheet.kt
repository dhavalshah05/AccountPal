package dev.cwd.accountpal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.ui.formatting.dateFromPicker
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.formatting.pickerMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateRangeSheet(
    range: DateRange,
    onApply: (DateRange) -> Unit,
    onDismiss: () -> Unit,
) {
    var start by rememberSaveable { mutableStateOf(range.start?.pickerMillis()) }
    var end by rememberSaveable { mutableStateOf(range.end?.pickerMillis()) }
    val draft = DateRange(start?.let(::dateFromPicker), end?.let(::dateFromPicker))
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Date range", style = MaterialTheme.typography.headlineSmall)
            DateField("Start date", start) { start = it }
            DateField("End date", end) { end = it }
            if (!draft.isValid()) {
                Text("End date must be on or after start date.", color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { onApply(draft) },
                enabled = draft.isValid(),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            ) { Text("Apply dates") }
            TextButton(onClick = { onApply(DateRange()) }, modifier = Modifier.fillMaxWidth()) {
                Text("Clear dates")
            }
        }
    }
}

@Composable
private fun DateField(label: String, millis: Long?, change: (Long?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (millis == null) "Any date" else dateFromPicker(millis).label())
            }
            Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp))
        }
        if (millis != null) {
            IconButton(onClick = { change(null) }) {
                Icon(painterResource(R.drawable.ic_close), "Clear ${label.lowercase()}")
            }
        }
    }
    if (open) {
        CalendarDialog(millis, onDismiss = { open = false }) {
            change(it)
            open = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDialog(millis: Long?, onDismiss: () -> Unit, onSelect: (Long) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { picker.selectedDateMillis?.let(onSelect) },
                enabled = picker.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state = picker)
    }
}
