package dev.cwd.accountpal.ui.transactions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionsRepository
import dev.cwd.accountpal.feature.accounts.listing.AccountsViewModel
import dev.cwd.accountpal.feature.transactions.form.TransactionFormMode
import dev.cwd.accountpal.feature.transactions.listing.TransactionDeletionState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsContent
import dev.cwd.accountpal.feature.transactions.listing.TransactionsScreenState
import dev.cwd.accountpal.feature.transactions.listing.TransactionsViewModel
import dev.cwd.accountpal.ui.components.DateRangeSheet
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.ScreenWithActionBar
import dev.cwd.accountpal.ui.formatting.label
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics
import dev.cwd.accountpal.ui.haptics.actionFeedback
import dev.cwd.accountpal.ui.transactions.form.todayInIndia

@Composable
internal fun TransactionsRoute(
    repository: TransactionsRepository,
    accounts: AccountsRepository,
    openForm: (TransactionFormMode, DateRange) -> Unit,
) {
    val model = viewModel { TransactionsViewModel(repository) }
    val state by model.state.collectAsStateWithLifecycle()
    val accountsModel = viewModel { AccountsViewModel(accounts) }
    val accountsState by accountsModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val deletionFeedback = actionFeedback(model.state, busy = {
        it.deletion is TransactionDeletionState.Deleting || it.deletion == TransactionDeletionState.Restoring
    }) {
        if (it.actionError == null) success() else reject()
    }
    TransactionsScreen(
        state = state,
        accountTypes = accountsState.accountTypes,
        onApply = model::applyDateRange,
        onClear = {
            haptics.selection()
            model.clearDateRange()
        },
        onRefresh = {
            accountsModel.refresh()
            model.refresh()
        },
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
    accountTypes: Map<String, AccountType>,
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
    val listState = key(state.dateRange) { rememberLazyListState() }
    ScreenWithActionBar(listState, actions = {
        TransactionActions(
            range = state.dateRange,
            onFilter = { filtering = true },
            canCreate = state.deletion == TransactionDeletionState.Idle,
            onCreate = onCreate,
        )
    }) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            if (state.deletion is TransactionDeletionState.Deleting) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            state.actionError?.let { ErrorBanner(it.message(), onDismiss = onDismissActionError) }
            val loaded = state.content as? TransactionsContent.Loaded
            loaded?.refreshError?.let { ErrorBanner(it.message(), onRefresh, onDismissRefreshError) }
            Box(Modifier.weight(1f)) {
                TransactionList(state, accountTypes, listState, onClear, onRefresh, onEdit, onDelete)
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
private fun RowScope.TransactionActions(range: DateRange, onFilter: () -> Unit, canCreate: Boolean, onCreate: () -> Unit) {
    FilledTonalButton(
        onClick = onFilter,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(18.dp))
        Text(range.label(), Modifier.weight(1f, fill = false).padding(horizontal = 8.dp), textAlign = TextAlign.Center)
        Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp))
    }
    Button(
        onClick = onCreate,
        enabled = canCreate,
        modifier = Modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Text("+ New")
    }
}
