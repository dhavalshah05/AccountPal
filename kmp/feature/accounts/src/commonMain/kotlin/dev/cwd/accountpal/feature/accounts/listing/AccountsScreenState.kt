package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.CommonError

data class AccountsScreenState(
    val searchQuery: String = "",
    val selectedFilter: AccountFilter = AccountFilter.ALL,
    val accountTypes: Map<String, AccountType> = emptyMap(),
    val content: AccountsContent = AccountsContent.Loading,
) {
    val showFilters: Boolean get() = searchQuery.isBlank()
}

enum class AccountFilter {
    ALL,
    ENABLED,
    DISABLED,
}

data class AccountCounts(val enabled: Int, val disabled: Int) {
    val total: Int get() = enabled + disabled
}

sealed interface AccountsContent {
    data object Loading : AccountsContent

    data class Error(val error: CommonError) : AccountsContent

    data class Loaded(
        val accounts: List<Account>,
        val counts: AccountCounts,
        val emptyReason: AccountsEmptyReason? = null,
        val isRefreshing: Boolean = false,
        val refreshError: CommonError? = null,
    ) : AccountsContent
}

enum class AccountsEmptyReason {
    NO_ACCOUNTS,
    NO_ENABLED_ACCOUNTS,
    NO_DISABLED_ACCOUNTS,
    NO_SEARCH_RESULTS,
}
