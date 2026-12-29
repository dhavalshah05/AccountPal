package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.listing.TransactionActionError
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsViewModel
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.transactions.form.todayInIndia

@Composable
internal fun TransactionsRoute(
    repository: TransactionsRepository,
    openForm: (TransactionFormMode, DateRange) -> Unit,
) {
    val model = viewModel { TransactionsViewModel(repository) }
    val state by model.state.collectAsStateWithLifecycle()
    TransactionsScreen(
        state = state,
        onApply = model::applyDateRange,
        onClear = model::clearDateRange,
        onRefresh = model::refresh,
        onDismissRefreshError = model::dismissRefreshError,
        onDismissActionError = model::dismissActionError,
        onCreate = { openForm(TransactionFormMode.Create(todayInIndia()), state.dateRange) },
        onEdit = { openForm(TransactionFormMode.Edit(it), state.dateRange) },
        onDelete = model::requestDelete,
        onUndo = model::undoDelete,
        onDismissUndo = model::dismissUndo,
    )
    val deletion = state.deletion
    if (deletion is TransactionDeletionState.Confirming) {
        DeleteTransactionDialog(deletion.transaction, model::cancelDelete, model::confirmDelete)
    }
}

@Composable
private fun TransactionsScreen(
    state: TransactionsScreenState,
    onApply: (DateRange) -> Unit,
    onClear: () -> Unit,
    onRefresh: () -> Unit,
    onDismissRefreshError: () -> Unit,
    onDismissActionError: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Transaction) -> Unit,
    onDelete: (Transaction) -> Unit,
    onUndo: () -> Unit,
    onDismissUndo: () -> Unit,
) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            if (state.deletion is TransactionDeletionState.Deleting) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            state.actionError?.let { TransactionErrorBanner(it, onDismiss = onDismissActionError) }
            val loaded = state.content as? TransactionsContent.Loaded
            loaded?.refreshError?.let { TransactionErrorBanner(it, onRefresh, onDismissRefreshError) }
            Box(Modifier.weight(1f)) {
                TransactionList(state, onFilter = { filtering = true }, onClear, onRefresh, onCreate, onEdit, onDelete)
            }
            if (state.undoDeletion != null) {
                TransactionUndoBar(state.deletion, onUndo, onDismissUndo)
            }
        }
    }
    if (filtering) {
        DateRangeSheet(
            range = state.dateRange,
            onApply = { range ->
                filtering = false
                if (range != state.dateRange) onApply(range)
            },
            onDismiss = { filtering = false },
        )
    }
}

@Composable
internal fun TransactionErrorBanner(
    error: TransactionActionError,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = colors.errorContainer,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp)) {
            Text(error.message(), color = colors.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (onDismiss != null) TextButton(onClick = onDismiss) { Text("Dismiss") }
                if (onRetry != null) TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}
