package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.CommonError

data class AccountsScreenState(
    val searchQuery: String = "",
    val content: AccountsContent = AccountsContent.Loading,
)

sealed interface AccountsContent {
    data object Loading : AccountsContent

    data class Error(val error: CommonError) : AccountsContent

    data class Loaded(
        val accounts: List<Account>,
        val emptyReason: AccountsEmptyReason? = null,
        val isRefreshing: Boolean = false,
        val refreshError: CommonError? = null,
    ) : AccountsContent
}

enum class AccountsEmptyReason {
    NO_ACCOUNTS,
    NO_SEARCH_RESULTS,
}
