package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionGroup
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.formatting.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionList(
    state: TransactionsScreenState,
    onFilter: () -> Unit,
    onClear: () -> Unit,
    onRefresh: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
) {
    val loaded = state.content as? TransactionsContent.Loaded
    PullToRefreshBox(isRefreshing = loaded?.isRefreshing == true, onRefresh = onRefresh) {
        key(state.dateRange) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item(key = "filter") {
                    ListHeader(state.dateRange.label(), loaded?.count, onFilter, state.deletion == TransactionDeletionState.Idle, onCreate)
                }
                transactionContent(state, onClear, onRefresh, onEdit, onDelete)
            }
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
    stickyHeader(key = "date-${group.date}") { DateHeader(group) }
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
private fun ListHeader(range: String, count: Int?, onFilter: () -> Unit, enabled: Boolean, onCreate: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Transactions", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            Button(onClick = onCreate, enabled = enabled, shape = MaterialTheme.shapes.medium) {
                Text("+ New")
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onFilter,
                shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(18.dp))
                Text(range, Modifier.padding(start = 8.dp))
            }
            if (count != null) {
                Text(transactionCount(count), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DateHeader(group: TransactionGroup) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    Row(
        Modifier.fillMaxWidth().background(colors.background).padding(top = 12.dp)
            .background(colors.primaryContainer, shape).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.date.label(), Modifier.weight(1f), color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleSmall)
        Text(transactionCount(group.count), color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
    }
}

private fun transactionCount(count: Int) = if (count == 1) "1 transaction" else "$count transactions"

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
