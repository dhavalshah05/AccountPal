package dev.cwd.accountpal.ui.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.feature.accounts.listing.AccountCounts
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter

@Composable
internal fun AccountFilters(counts: AccountCounts, selected: AccountFilter, onFilter: (AccountFilter) -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp)) {
            Filter("All", counts.total, selected == AccountFilter.ALL) { onFilter(AccountFilter.ALL) }
            Filter("Enabled", counts.enabled, selected == AccountFilter.ENABLED) { onFilter(AccountFilter.ENABLED) }
            Filter("Disabled", counts.disabled, selected == AccountFilter.DISABLED) { onFilter(AccountFilter.DISABLED) }
        }
    }
}

@Composable
private fun RowScope.Filter(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.primaryContainer else colors.surface)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$label $count",
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun AccountRow(account: Account, showStatus: Boolean, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).background(colors.secondaryContainer, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Text(account.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium,
                    color = colors.onSecondaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${account.accountType.label()} · ${account.usage.label()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (showStatus) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (account.enabled) colors.secondaryContainer else colors.surfaceContainerHigh,
                ) {
                    Text(
                        if (account.enabled) "Enabled" else "Disabled",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = if (account.enabled) colors.onSecondaryContainer else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(painterResource(R.drawable.ic_edit), "Edit ${account.name}", Modifier.size(19.dp), tint = colors.primary)
            }
        }
    }
}
