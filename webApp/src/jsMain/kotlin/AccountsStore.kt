@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsViewModel

@JsExport
typealias AccountsStore = ScreenStore<AccountsSnapshot, AccountsActions>

internal fun createAccountsStore(repository: SampleAccountsRepository): AccountsStore {
    val viewModel = AccountsViewModel(repository)
    return screenStore(
        state = viewModel.state,
        actions = AccountsActions(viewModel, repository),
        onClose = viewModel::close,
        toSnapshot = ::AccountsSnapshot,
    )
}

@JsExport
class AccountsActions internal constructor(
    private val viewModel: AccountsViewModel,
    private val repository: SampleAccountsRepository,
) {
    fun onSearchQueryChanged(query: String) = viewModel.onSearchQueryChanged(query)
    fun onFilterChanged(filter: WebAccountFilter) = viewModel.onFilterChanged(AccountFilter.valueOf(filter.name))
    fun refresh() = viewModel.refresh()
    fun retry() = viewModel.retry()
    fun dismissRefreshError() = viewModel.dismissRefreshError()

    fun simulateRefreshError() {
        repository.failNextLoad = true
        refresh()
    }

    fun simulateSlowRefresh() {
        repository.slowNextLoad = true
        refresh()
    }

    fun createAccountStore(): CreateAccountStore = createAccountStore(repository)

    fun editAccountStore(account: WebAccount): EditAccountStore = editAccountStore(account.account, repository)
}
