package dev.cwd.accountpal.feature.reports.balances

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.BalanceSide
import dev.cwd.accountpal.feature.reports.common.ReportPeriod

data class BalancesScreenState(
    val period: ReportPeriod,
    val selectedSide: BalanceSide = BalanceSide.CREDIT,
    val showZeroBalances: Boolean = false,
    val sortOrder: BalanceSortOrder = BalanceSortOrder.NAME_ASC,
    val content: BalancesContent = BalancesContent.Loading,
)

sealed interface BalancesContent {
    data object Loading : BalancesContent
    data class Error(val error: CommonError) : BalancesContent
    data class Loaded(
        val balances: List<AccountBalance>,
        val counts: BalanceCounts,
        val emptyReason: BalancesEmptyReason?,
        val isRefreshing: Boolean = false,
        val refreshError: CommonError? = null,
    ) : BalancesContent
}

data class BalanceCounts(val credit: Int, val debit: Int, val settled: Int)

enum class BalancesEmptyReason {
    NO_ACCOUNTS,
    NO_CREDIT_ACCOUNTS,
    NO_DEBIT_ACCOUNTS,
    NO_SETTLED_ACCOUNTS,
}
