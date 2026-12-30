package dev.cwd.accountpal.ui.transactions.form

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.feature.transactions.form.ExpenseReview
import dev.cwd.accountpal.feature.transactions.form.TransactionFormScreenState
import dev.cwd.accountpal.ui.components.FormError
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.inbox.message

@Composable
internal fun ReviewHeader(review: ExpenseReview) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(review.draft.merchant ?: "Bank alert", style = MaterialTheme.typography.titleMedium)
            Text(review.draft.source ?: "Check the payment account", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun ReviewOptions(
    review: ExpenseReview,
    state: TransactionFormScreenState,
    accountsReady: Boolean,
    enabled: Boolean,
    remember: (Boolean) -> Unit,
    confirm: (Boolean) -> Unit,
) {
    val draft = review.draft
    if (draft.hasMappingLabels) {
        Column {
            ReviewSwitch("Remember choices", review.remember, enabled, remember)
            if (review.remember) {
                draft.source?.let { MappingPreview(it, state.selectedCreditAccount?.name, accountsReady) }
                draft.merchant?.let { MappingPreview(it, state.selectedDebitAccount?.name, accountsReady) }
            }
        }
    }
    if (review.possibleDuplicate) {
        Column {
            FormError("Possible duplicate. Check the date and amount against your ledger.")
            ReviewSwitch("This is a separate expense", review.confirmed, enabled, confirm)
        }
    }
    review.error?.let { FormError(it.message()) }
}

@Composable
private fun MappingPreview(label: String, name: String?, accountsReady: Boolean) {
    val account = if (accountsReady) name ?: "Choose an account" else "—"
    Text("$label → $account", style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ReviewSwitch(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    val haptics = LocalAppHaptics.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Switch) {
            haptics.toggle(it)
            change(it)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}
