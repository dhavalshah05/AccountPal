package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.feature.reports.ledger.LedgerEntryRow

@Composable
internal fun LedgerRow(entry: LedgerEntryRow, last: Boolean) {
    val shape = if (last) RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp) else RectangleShape
    Surface(Modifier.fillMaxWidth(), shape = shape) {
        Column {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    entry.debit?.let { Posting(it, "Debit", entry.showSideLabels) }
                    entry.credit?.let { Posting(it, "Credit", entry.showSideLabels) }
                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                }
                entry.subtitle?.let {
                    Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!last) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Posting(amount: String, side: String, showSide: Boolean) {
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        Text(amount, style = MaterialTheme.typography.titleMedium)
        if (showSide) {
            Text(side, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
