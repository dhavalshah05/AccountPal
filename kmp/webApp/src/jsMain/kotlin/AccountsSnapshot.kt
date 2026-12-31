@file:OptIn(ExperimentalJsExport::class, ExperimentalJsCollectionsApi::class)

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.feature.accounts.listing.AccountCounts
import dev.cwd.accountpal.feature.accounts.listing.AccountsContent
import dev.cwd.accountpal.feature.accounts.listing.AccountsScreenState

@JsExport
enum class WebAccountType { ASSET, LIABILITY, INCOME, EXPENSE, EQUITY }

@JsExport
enum class WebAccountFilter { ALL, ENABLED, DISABLED }

@JsExport
enum class WebAccountUsage { CREDIT_ONLY, DEBIT_ONLY, CREDIT_AND_DEBIT }

@JsExport
enum class WebAccountError { EMPTY_NAME, DUPLICATE_NAME, ACCOUNT_NOT_FOUND, ACCOUNT_CONFLICT }

@JsExport
enum class WebCommonError { NETWORK_UNAVAILABLE, TIMEOUT, UNAUTHORIZED, SERVER_ERROR, UNKNOWN }

@JsExport
enum class WebEmptyReason { NO_ACCOUNTS, NO_ENABLED_ACCOUNTS, NO_DISABLED_ACCOUNTS, NO_FILTER_MATCHES, NO_SEARCH_RESULTS }

@JsExport
class WebAccountCounts internal constructor(counts: AccountCounts) {
    val total = counts.total
    val enabled = counts.enabled
    val disabled = counts.disabled
}

@JsExport
class WebAccount internal constructor(internal val account: Account) {
    val id = account.id
    val name = account.name
    val accountType = WebAccountType.valueOf(account.accountType.name)
    val enabled = account.enabled
    val usage = WebAccountUsage.valueOf(account.usage.name)
}

@JsExport
sealed class WebAccountsContent {
    object Loading : WebAccountsContent()

    class Error internal constructor(error: AccountsContent.Error) : WebAccountsContent() {
        val error = WebCommonError.valueOf(error.error.name)
    }

    class Loaded internal constructor(content: AccountsContent.Loaded) : WebAccountsContent() {
        val accounts = content.accounts.map(::WebAccount).asJsReadonlyArrayView()
        val counts = WebAccountCounts(content.counts)
        val emptyReason = content.emptyReason?.let { WebEmptyReason.valueOf(it.name) }
        val isRefreshing = content.isRefreshing
        val refreshError = content.refreshError?.let { WebCommonError.valueOf(it.name) }
    }
}

@JsExport
class AccountsSnapshot internal constructor(state: AccountsScreenState) {
    internal val accountTypes = state.accountTypes
    val searchQuery = state.searchQuery
    val selectedFilter = WebAccountFilter.valueOf(state.selectedFilter.name)
    val showFilters = state.showFilters
    val content = when (val value = state.content) {
        AccountsContent.Loading -> WebAccountsContent.Loading
        is AccountsContent.Error -> WebAccountsContent.Error(value)
        is AccountsContent.Loaded -> WebAccountsContent.Loaded(value)
    }
}
