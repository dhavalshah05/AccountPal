package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionGroup
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.ui.components.DateHeader
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.RefreshBox
import dev.cwd.accountpal.ui.components.transactionCount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionList(
    state: TransactionsScreenState,
    listState: LazyListState,
    onClear: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    val loaded = state.content as? TransactionsContent.Loaded
    RefreshBox(isRefreshing = loaded?.isRefreshing == true, onRefresh = onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "header") { ListHeader(loaded?.count) }
            transactionContent(state, onClear, onRefresh, onEdit, onDelete)
        }
    }
}

private fun LazyListScope.transactionContent(
    state: TransactionsScreenState,
    onClear: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    when (val content = state.content) {
        TransactionsContent.Loading -> item { Loading() }
        is TransactionsContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRefresh) }
        is TransactionsContent.Loaded -> {
            if (content.groups.isEmpty()) item { EmptyList(state.hasDateFilter, onClear) }
            val enabled = state.deletion == TransactionDeletionState.Idle
            content.groups.forEach { group -> dateGroup(group, enabled, onEdit, onDelete) }
        }
    }
}

private fun LazyListScope.dateGroup(
    group: TransactionGroup,
    enabled: Boolean,
    onEdit: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    stickyHeader(key = "date-${group.date}") { DateHeader(group.date, group.count) }
    itemsIndexed(group.transactions, key = { _, transaction -> "transaction-${transaction.id}" }) { index, transaction ->
        TransactionRow(
            transaction = transaction,
            last = index == group.transactions.lastIndex,
            enabled = enabled,
            onEdit = { onEdit(transaction) },
            onDelete = { onDelete(transaction) },
        )
    }
}

@Composable
private fun ListHeader(count: Int?) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Transactions", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        if (count != null) {
            Text(transactionCount(count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Loading() {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

@Composable
private fun EmptyList(filtered: Boolean, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (filtered) "No transactions in this period." else "No transactions yet.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (filtered) TextButton(onClick = onClear) { Text("Clear dates") }
    }
}
