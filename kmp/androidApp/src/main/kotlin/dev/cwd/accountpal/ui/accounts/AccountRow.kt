package dev.cwd.accountpal.ui.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.feature.accounts.listing.AccountCounts
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.ui.components.AccountAvatar
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs

@Composable
internal fun AccountFilters(counts: AccountCounts, selected: AccountFilter, onFilter: (AccountFilter) -> Unit) {
    FilterTabs {
        FilterTab("All", counts.total, selected == AccountFilter.ALL) { onFilter(AccountFilter.ALL) }
        FilterTab("Enabled", counts.enabled, selected == AccountFilter.ENABLED) { onFilter(AccountFilter.ENABLED) }
        FilterTab("Disabled", counts.disabled, selected == AccountFilter.DISABLED) { onFilter(AccountFilter.DISABLED) }
    }
}

@Composable
internal fun AccountRow(account: Account, showStatus: Boolean, onOpenLedger: () -> Unit, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpenLedger,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(account.name)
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
