package dev.cwd.accountpal.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountsRepository
import dev.cwd.accountpal.feature.accounts.listing.AccountCounts
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsContent
import dev.cwd.accountpal.feature.accounts.listing.AccountsScreenState
import dev.cwd.accountpal.feature.accounts.listing.AccountsViewModel
import dev.cwd.accountpal.ui.components.ErrorBanner
import dev.cwd.accountpal.ui.components.RefreshBox
import dev.cwd.accountpal.ui.components.ScreenWithActionBar
import dev.cwd.accountpal.ui.components.formFieldColors
import dev.cwd.accountpal.ui.message

@Composable
internal fun AccountsRoute(
    repository: AccountsRepository,
    openForm: (Account?) -> Unit,
    openLedger: (String) -> Unit,
) {
    val model = viewModel { AccountsViewModel(repository) }
    val state by model.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    AccountsScreen(
        state = state,
        onSearch = model::onSearchQueryChanged,
        onFilter = model::onFilterChanged,
        onRefresh = model::refresh,
        onDismiss = model::dismissRefreshError,
        openLedger = {
            focus.clearFocus()
            openLedger(it)
        },
        openForm = {
            focus.clearFocus()
            openForm(it)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountsScreen(
    state: AccountsScreenState,
    onSearch: (String) -> Unit,
    onFilter: (AccountFilter) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    openForm: (Account?) -> Unit,
    openLedger: (String) -> Unit,
) {
    val loaded = state.content as? AccountsContent.Loaded
    val list = rememberLazyListState()
    ScreenWithActionBar(list, actions = {
        AccountActions(
            state,
            onSearch = {
                list.requestScrollToItem(0)
                onSearch(it)
            },
            onFilter = {
                list.requestScrollToItem(0)
                onFilter(it)
            },
            onCreate = { openForm(null) },
        )
    }, modifier = Modifier.imePadding()) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            loaded?.refreshError?.let { ErrorBanner(it.message(), onRefresh, onDismiss) }
            RefreshBox(isRefreshing = loaded?.isRefreshing == true, onRefresh = onRefresh) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = list,
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item("header") {
                        Text("Accounts", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                    }
                    accountContent(state, onRefresh, openForm, openLedger)
                }
            }
        }
    }
}

private fun LazyListScope.accountContent(
    state: AccountsScreenState,
    onRefresh: () -> Unit,
    onEdit: (Account) -> Unit,
    openLedger: (String) -> Unit,
) {
    when (val content = state.content) {
        AccountsContent.Loading -> item { LoadingAccounts() }
        is AccountsContent.Error -> item { ErrorBanner(content.error.message(), onRetry = onRefresh) }
        is AccountsContent.Loaded -> loadedAccounts(content, state, onEdit, openLedger)
    }
}

@Composable
private fun LoadingAccounts() {
    Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

private fun LazyListScope.loadedAccounts(
    content: AccountsContent.Loaded,
    state: AccountsScreenState,
    onEdit: (Account) -> Unit,
    openLedger: (String) -> Unit,
) {
    item("count") {
        val count = content.accounts.size
        Text(
            if (count == 1) "1 account" else "$count accounts",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    content.emptyReason?.let { reason ->
        item {
            Text(
                reason.message(),
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val showStatus = !state.showFilters || state.selectedFilter == AccountFilter.ALL
    items(content.accounts, key = { "account-${it.id}" }) { account ->
        AccountRow(account, showStatus, onOpenLedger = { openLedger(account.name) }, onEdit = { onEdit(account) })
    }
}

@Composable
private fun RowScope.AccountActions(
    state: AccountsScreenState,
    onSearch: (String) -> Unit,
    onFilter: (AccountFilter) -> Unit,
    onCreate: () -> Unit,
) {
    val loaded = state.content as? AccountsContent.Loaded
    AccountSearch(state.searchQuery, onSearch)
    if (loaded != null && state.showFilters) {
        AccountStatusPicker(loaded.counts, state.selectedFilter, onFilter)
    }
    Button(
        onClick = onCreate,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Add account" },
        contentPadding = PaddingValues(horizontal = 14.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Text("+ Add")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountStatusPicker(counts: AccountCounts, selected: AccountFilter, onFilter: (AccountFilter) -> Unit) {
    val focus = LocalFocusManager.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    FilledTonalButton(
        onClick = {
            focus.clearFocus()
            choosing = true
        },
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Account status" },
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 10.dp),
    ) {
        Text(selected.label())
        Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp))
    }
    if (choosing) {
        ModalBottomSheet(
            onDismissRequest = { choosing = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Account status", style = MaterialTheme.typography.headlineSmall)
                AccountFilters(counts, selected) {
                    choosing = false
                    onFilter(it)
                }
            }
        }
    }
}

@Composable
private fun RowScope.AccountSearch(query: String, onSearch: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onSearch,
        modifier = Modifier.weight(1f).semantics { contentDescription = "Search accounts" },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = formFieldColors(),
        placeholder = { Text("Search", style = MaterialTheme.typography.bodyMedium) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onSearch("") }) { Icon(painterResource(R.drawable.ic_close), "Clear search") }
            }
        },
    )
}
