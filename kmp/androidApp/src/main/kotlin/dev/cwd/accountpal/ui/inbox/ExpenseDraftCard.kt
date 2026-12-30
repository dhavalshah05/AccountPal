package dev.cwd.accountpal.ui.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.inbox.ExpenseDraft
import dev.cwd.accountpal.api.inbox.ExpenseDraftStatus
import dev.cwd.accountpal.ui.formatting.formatMoney
import dev.cwd.accountpal.ui.formatting.label

@Composable
internal fun ExpenseDraftCard(
    draft: ExpenseDraft,
    enabled: Boolean,
    review: (ExpenseDraft) -> Unit,
    retry: (ExpenseDraft) -> Unit,
    ignore: (ExpenseDraft) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(draft.merchant ?: "Bank alert", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                draft.amountInPaisa?.let { Text(formatMoney(it), style = MaterialTheme.typography.titleMedium) }
            }
            Text(listOfNotNull(draft.source, draft.date.label()).joinToString(" · "),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            when (draft.status) {
                ExpenseDraftStatus.PROCESSING -> Text("Processing expense details…", color = colors.primary)
                ExpenseDraftStatus.RETRYING -> Text("Waiting to retry extraction", color = colors.error)
                ExpenseDraftStatus.READY_FOR_REVIEW -> {
                    if (draft.amountInPaisa == null) Text("Enter the amount during review.")
                    if (draft.possibleDuplicate) Text("Possible duplicate · Same date and amount", color = colors.error)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ignore(draft) }, enabled = enabled) { Text("Ignore") }
                when (draft.status) {
                    ExpenseDraftStatus.PROCESSING -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    ExpenseDraftStatus.RETRYING -> OutlinedButton(onClick = { retry(draft) }, enabled = enabled) { Text("Retry") }
                    ExpenseDraftStatus.READY_FOR_REVIEW -> Button(onClick = { review(draft) }, enabled = enabled) { Text("Review") }
                }
            }
        }
    }
}

@Composable
internal fun EmptyInbox() {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(R.drawable.ic_inbox), null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Text("All caught up", style = MaterialTheme.typography.titleMedium)
        Text("Share a bank alert with AccountPal to review it here before adding it to your ledger.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
