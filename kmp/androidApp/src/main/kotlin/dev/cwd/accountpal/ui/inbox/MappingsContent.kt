package dev.cwd.accountpal.ui.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.inbox.AccountMapping
import dev.cwd.accountpal.api.inbox.MappingType
import dev.cwd.accountpal.feature.inbox.InboxScreenState
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs

@Composable
internal fun MappingTabs(state: InboxScreenState, select: (MappingType) -> Unit) {
    val debit = state.selectedMappingSide == MappingType.MERCHANT
    val count = state.mappings.count { it.type == MappingType.MERCHANT }
    FilterTabs {
        FilterTab("Debit", count, debit) { select(MappingType.MERCHANT) }
        FilterTab("Credit", state.mappings.size - count, !debit) { select(MappingType.SOURCE) }
    }
}

@Composable
internal fun MappingRow(
    mapping: AccountMapping,
    account: Account?,
    enabled: Boolean,
    choose: () -> Unit,
    forget: (AccountMapping) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(enabled = enabled, onClick = choose).padding(16.dp)) {
                Text(mapping.label, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(account?.name ?: "Choose an account", Modifier.weight(1f, fill = false), color = colors.primary)
                    Icon(painterResource(R.drawable.ic_dropdown), null, tint = colors.primary)
                }
            }
            TextButton(onClick = { forget(mapping) }, enabled = enabled) { Text("Forget", color = colors.error) }
        }
    }
}
