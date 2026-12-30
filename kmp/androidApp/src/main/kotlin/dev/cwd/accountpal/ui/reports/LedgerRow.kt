package dev.cwd.accountpal.ui.reports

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
import dev.cwd.accountpal.api.reports.AccountLedgerEntry
import dev.cwd.accountpal.ui.formatting.formatMoney

@Composable
internal fun LedgerRow(entry: AccountLedgerEntry, last: Boolean) {
    val shape = if (last) RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp) else RectangleShape
    Surface(Modifier.fillMaxWidth(), shape = shape) {
        Column {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                entry.debitInPaisa?.let { Posting(it, "Debit") }
                entry.creditInPaisa?.let { Posting(it, "Credit") }
                Text(entry.otherAccount, style = MaterialTheme.typography.bodyMedium)
                if (entry.description.isNotBlank()) {
                    Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!last) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Posting(paisa: Long, side: String) {
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        Text(formatMoney(paisa), style = MaterialTheme.typography.titleMedium)
        Text(side, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}
