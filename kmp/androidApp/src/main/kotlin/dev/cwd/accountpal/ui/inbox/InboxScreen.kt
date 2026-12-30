package dev.cwd.accountpal.ui.inbox

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.feature.inbox.*
import dev.cwd.accountpal.ui.components.AccountPickerSheet
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs
import dev.cwd.accountpal.ui.components.RefreshBox
import dev.cwd.accountpal.ui.components.ScreenWithActionBar
import dev.cwd.accountpal.ui.haptics.actionFeedback
import dev.cwd.accountpal.ui.message

@Composable
internal fun InboxRoute(
    inbox: InboxRepository,
    pending: PendingAlertsRepository,
    accounts: AccountsRepository,
    review: (ExpenseDraft) -> Unit,
) {
    val model = viewModel { InboxViewModel(inbox, accounts, pending) }
    val state by model.state.collectAsStateWithLifecycle()
    val submit = actionFeedback(model.state, busy = { it.activeAction != null }) {
        if (it.actionError == null && it.error == null) success() else reject()
    }
    val confirm = { submit(model::confirm) }
    LifecycleResumeEffect(model) {
        model.setVisible(true)
        onPauseOrDispose { model.setVisible(false) }
    }
    InboxScreen(
        state, model::refresh, model::selectSection, model::selectSide, model::dismissNotice, model::dismissError,
        review, model::requestIgnore, model::retryExtraction,
        change = { mapping, id -> submit { model.changeMapping(mapping, id) } },
        forget = model::requestForget,
    )
    when (state.confirmation) {
        is InboxAction.Ignore -> ConfirmAction("Ignore this alert?", "Ignore", confirm, model::cancelConfirmation)
        is InboxAction.Forget -> ConfirmAction("Forget this mapping?", "Forget", confirm, model::cancelConfirmation)
        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InboxScreen(
    state: InboxScreenState,
    refresh: () -> Unit,
    selectSection: (InboxSection) -> Unit,
    selectSide: (MappingType) -> Unit,
    dismissNotice: () -> Unit,
    dismissError: () -> Unit,
    review: (ExpenseDraft) -> Unit,
    ignore: (ExpenseDraft) -> Unit,
    retry: (ExpenseDraft) -> Unit,
    change: (AccountMapping, String) -> Unit,
    forget: (AccountMapping) -> Unit,
) {
    var pickerId by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = state.selectedSection == InboxSection.PENDING
    val draftsList = rememberLazyListState()
    val mappingsList = rememberLazyListState()
    val list = if (pending) draftsList else mappingsList
    ScreenWithActionBar(list, actions = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!pending && state.contents != null) {
                MappingTabs(state) {
                    mappingsList.requestScrollToItem(0)
                    selectSide(it)
                }
            }
            FilterTabs {
                FilterTab("Pending", state.drafts.size, pending) { selectSection(InboxSection.PENDING) }
                FilterTab("Mappings", state.mappings.size, !pending) { selectSection(InboxSection.MAPPINGS) }
            }
        }
    }) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            RefreshBox(state.isRefreshing && !state.isLoading, refresh) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                ) {
                    item { Text("Expense inbox", style = MaterialTheme.typography.headlineSmall) }
                    state.notice?.let { item { UploadMessage(it, dismissNotice) } }
                    (state.error ?: state.accountsError)?.let { item { ErrorBanner(it.message(), refresh) } }
                    state.actionError?.let { item { ErrorBanner(it.message(), onDismiss = dismissError) } }
                    if (pending && state.pendingUploadCount > 0) {
                        item { Text("${state.pendingUploadCount} on device · Waiting to upload", color = MaterialTheme.colorScheme.primary) }
                    }
                    if (state.isLoading) {
                        item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() } }
                    } else if (pending) {
                        if (state.caughtUp) item { EmptyInbox() }
                        items(state.drafts, key = { it.id }) { draft ->
                            ExpenseDraftCard(draft, state.actionsEnabled, review, retry, ignore)
                        }
                    } else if (state.contents != null) {
                        if (state.visibleMappings.isEmpty()) item { Text("No saved mappings for this side.") }
                        items(state.visibleMappings, key = { it.id }) { mapping ->
                            val account = state.eligibleAccounts.find { it.id == mapping.accountId }
                            MappingRow(mapping, account, state.actionsEnabled, { pickerId = mapping.id }, forget)
                        }
                    }
                }
            }
        }
    }
    val mapping = state.visibleMappings.find { it.id == pickerId }
    if (mapping != null) {
        AccountPickerSheet(
            title = "Change mapping",
            accounts = state.eligibleAccounts,
            selectedId = mapping.accountId,
            feedbackOnSelection = false,
            onSelect = {
                if (it != mapping.accountId) change(mapping, it)
                pickerId = null
            },
            onDismiss = { pickerId = null },
        )
    }
}

@Composable
private fun ConfirmAction(title: String, label: String, confirm: () -> Unit, cancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        text = { Text("Your ledger will stay unchanged.") },
        confirmButton = { TextButton(onClick = confirm) { Text(label, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

@Composable
private fun UploadMessage(notice: UploadNotice, dismiss: () -> Unit) {
    val message = when (notice) {
        UploadNotice.ALREADY_RECEIVED -> "Already received this alert."
        UploadNotice.REJECTED -> "The server rejected a shared alert. It was not imported."
        UploadNotice.IMPORT_DISABLED -> "Import is disabled. Your alert is saved on this device."
        UploadNotice.STORAGE_ERROR -> "Couldn’t read a saved alert. It remains on this device."
    }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f).padding(vertical = 8.dp))
            TextButton(onClick = dismiss) { Text("Dismiss") }
        }
    }
}

internal fun InboxError.message() = when (this) {
    InboxError.DRAFT_UNAVAILABLE -> "This expense is no longer available. Return to Inbox."
    InboxError.MAPPING_UNAVAILABLE -> "This mapping is no longer available."
    InboxError.DUPLICATE_EXPENSE -> "Check whether this is a separate expense."
    InboxError.SMS_IMPORT_DISABLED -> "Import is disabled."
    InboxError.OWNER_MISMATCH -> "Sign in with the original account."
    InboxError.INVALID_INPUT -> "Check the details and selected accounts."
}
