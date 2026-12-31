package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.common.formatMoney
import dev.cwd.accountpal.api.common.label
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.listing.accountNames

@Composable
internal fun DeleteTransactionDialog(transaction: Transaction, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Delete transaction?") },
        text = {
            Column {
                Text(
                    "${formatMoney(transaction.amountInPaisa)} · ${transaction.date.label()}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(transaction.accountNames())
                Text("This removes the transaction from both account ledgers.", Modifier.padding(top = 12.dp))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
            ) { Text("Delete transaction") }
        },
    )
}
