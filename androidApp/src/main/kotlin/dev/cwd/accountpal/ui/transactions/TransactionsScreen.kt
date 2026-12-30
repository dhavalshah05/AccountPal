package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsViewModel
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.haptics.actionFeedback
import dev.cwd.accountpal.ui.transactions.form.todayInIndia

@Composable
internal fun TransactionsRoute(
    repository: TransactionsRepository,
    openForm: (TransactionFormMode, DateRange) -> Unit,
) {
    val model = viewModel { TransactionsViewModel(repository) }
    val state by model.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val deletionFeedback = actionFeedback(model.state, busy = {
        it.deletion is TransactionDeletionState.Deleting || it.deletion == TransactionDeletionState.Restoring
    }) {
        if (it.actionError == null) success() else reject()
    }
    TransactionsScreen(
        state = state,
        onApply = model::applyDateRange,
        onClear = {
            haptics.selection()
            model.clearDateRange()
        },
        onRefresh = model::refresh,
        onDismissRefreshError = model::dismissRefreshError,
        onDismissActionError = model::dismissActionError,
        onCreate = {
            haptics.selection()
            openForm(TransactionFormMode.Create(todayInIndia()), state.dateRange)
        },
        onEdit = { openForm(TransactionFormMode.Edit(it), state.dateRange) },
        onDelete = model::requestDelete,
        onUndo = { deletionFeedback(model::undoDelete) },
        onDismissUndo = model::dismissUndo,
    )
    val deletion = state.deletion
    if (deletion is TransactionDeletionState.Confirming) {
        DeleteTransactionDialog(deletion.transaction, model::cancelDelete) { deletionFeedback(model::confirmDelete) }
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
            state.actionError?.let { ErrorBanner(it.message(), onDismiss = onDismissActionError) }
            val loaded = state.content as? TransactionsContent.Loaded
            loaded?.refreshError?.let { ErrorBanner(it.message(), onRefresh, onDismissRefreshError) }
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
