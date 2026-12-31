package dev.cwd.accountpal.feature.accounts.listing

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.common.CommonError

data class AccountsScreenState(
    val searchQuery: String = "",
    val selectedFilter: AccountFilter = AccountFilter.ALL,
    val selectedTypes: Set<AccountType> = emptySet(),
    val allAccounts: List<Account> = emptyList(),
    val accountTypes: Map<String, AccountType> = emptyMap(),
    val content: AccountsContent = AccountsContent.Loading,
) {
    val showFilters: Boolean get() = searchQuery.isBlank()

    fun accountsOfTypes(types: Set<AccountType>): List<Account> {
        if (types.isEmpty()) return allAccounts
        return allAccounts.filter { it.accountType in types }
    }
}

enum class AccountFilter {
    ALL,
    ENABLED,
    DISABLED,
}

data class AccountCounts(val enabled: Int, val disabled: Int) {
    val total: Int get() = enabled + disabled

    fun forStatus(status: AccountFilter): Int = when (status) {
        AccountFilter.ALL -> total
        AccountFilter.ENABLED -> enabled
        AccountFilter.DISABLED -> disabled
    }
}

fun List<Account>.statusCounts(): AccountCounts {
    val enabled = count { it.enabled }
    return AccountCounts(enabled, size - enabled)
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
    NO_FILTER_MATCHES,
    NO_SEARCH_RESULTS,
}
