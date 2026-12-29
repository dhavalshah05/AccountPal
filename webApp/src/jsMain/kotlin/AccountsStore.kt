@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.accounts.listing.AccountFilter
import dev.cwd.accountpal.feature.accounts.listing.AccountsViewModel

@JsExport
typealias AccountsStore = ScreenStore<AccountsSnapshot, AccountsActions>

@JsExport
fun createAccountsStore(
    startEmpty: Boolean = false,
    failFirstLoad: Boolean = false,
): AccountsStore {
    val repository = SampleAccountsRepository(!startEmpty, failFirstLoad)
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

    suspend fun saveAccount(
        id: String?,
        name: String,
        accountType: WebAccountType,
        enabled: Boolean,
        usage: WebAccountUsage,
    ): WebAccountError? {
        val accountUsage = AccountUsage.valueOf(usage.name)
        val result = if (id == null) {
            repository.createAccount(CreateAccount(name, AccountType.valueOf(accountType.name), enabled, accountUsage))
        } else {
            repository.updateAccount(id, UpdateAccount(enabled, accountUsage))
        }
        return when (result) {
            is RepositoryResult.Success -> {
                refresh()
                null
            }
            is RepositoryResult.Failure -> WebAccountError.valueOf(result.error.name)
            is RepositoryResult.CommonFailure -> error(result.error.name)
        }
    }
}
