package dev.cwd.accountpal.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsScreenState
import dev.cwd.accountpal.feature.accounts.listing.statusCounts
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics

@Composable
internal fun AccountFilterPicker(
    state: AccountsScreenState,
    onApply: (AccountFilter, Set<AccountType>) -> Unit,
) {
    val focus = LocalFocusManager.current
    var open by rememberSaveable { mutableStateOf(false) }
    var active = 0
    if (state.selectedFilter != AccountFilter.ALL) active++
    if (state.selectedTypes.isNotEmpty()) active++
    FilledTonalButton(
        onClick = {
            focus.clearFocus()
            open = true
        },
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Account filters" },
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 10.dp),
    ) {
        Text(if (active == 0) "Filters" else "Filters ($active)")
        Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp))
    }
    if (open) {
        AccountFilterSheet(state, onDismiss = { open = false }) { status, types ->
            open = false
            onApply(status, types)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountFilterSheet(
    state: AccountsScreenState,
    onDismiss: () -> Unit,
    onApply: (AccountFilter, Set<AccountType>) -> Unit,
) {
    var status by rememberSaveable { mutableStateOf(state.selectedFilter) }
    var types by rememberSaveable { mutableStateOf(state.selectedTypes) }
    val counts = state.accountsOfTypes(types).statusCounts()
    val matches = counts.forStatus(status)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = {
                    status = AccountFilter.ALL
                    types = emptySet()
                }) {
                    Text("Reset all")
                }
            }
            Text("Account status", style = MaterialTheme.typography.titleMedium)
            FilterTabs {
                AccountFilter.entries.forEach { option ->
                    FilterTab(option.label(), counts.forStatus(option), status == option) { status = option }
                }
            }
            Text("Account type", style = MaterialTheme.typography.titleMedium)
            AccountTypeChips(types) { types = it }
            Button(
                onClick = { onApply(status, types) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(if (matches == 1) "Show 1 account" else "Show $matches accounts")
            }
        }
    }
}

@Composable
private fun AccountTypeChips(selected: Set<AccountType>, onChange: (Set<AccountType>) -> Unit) {
    val haptics = LocalAppHaptics.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selected.isEmpty(),
            onClick = {
                if (selected.isNotEmpty()) haptics.selection()
                onChange(emptySet())
            },
            label = { Text("All") },
        )
        AccountType.entries.forEach { type ->
            val checked = type in selected
            FilterChip(
                selected = checked,
                onClick = {
                    haptics.toggle(!checked)
                    val next = if (checked) selected - type else selected + type
                    onChange(if (next.size == AccountType.entries.size) emptySet() else next)
                },
                label = { Text(type.label()) },
            )
        }
    }
}
