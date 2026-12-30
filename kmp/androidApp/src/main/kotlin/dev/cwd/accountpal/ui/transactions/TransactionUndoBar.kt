package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState

@Composable
internal fun TransactionUndoBar(deletion: TransactionDeletionState, onUndo: () -> Unit, onDismiss: () -> Unit) {
    val idle = deletion == TransactionDeletionState.Idle
    val restoring = deletion == TransactionDeletionState.Restoring
    val colors = MaterialTheme.colorScheme
    Snackbar(
        modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        action = {
            if (restoring) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.inversePrimary, strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onUndo, enabled = idle) { Text("Undo", color = colors.inversePrimary) }
            }
        },
        dismissAction = {
            IconButton(onClick = onDismiss, enabled = idle) {
                Icon(painterResource(R.drawable.ic_close), "Dismiss undo", tint = colors.inverseOnSurface)
            }
        },
    ) {
        Text(if (restoring) "Restoring transaction…" else "Transaction deleted")
    }
}
