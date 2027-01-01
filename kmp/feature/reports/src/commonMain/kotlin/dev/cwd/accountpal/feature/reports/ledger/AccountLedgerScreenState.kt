package dev.cwd.accountpal.feature.reports.ledger

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.reports.LedgerError
import kotlinx.datetime.LocalDate

sealed interface AccountLedgerMode {
    data object FullHistory : AccountLedgerMode
    data class Report(val range: DateRange) : AccountLedgerMode
}

enum class LedgerFilter(val label: String) { ALL("All"), CREDIT("Credit"), DEBIT("Debit") }

data class AccountLedgerScreenState(
    val accountName: String,
    val mode: AccountLedgerMode,
    val range: DateRange,
    val content: AccountLedgerContent = AccountLedgerContent.Loading,
    val filter: LedgerFilter = LedgerFilter.ALL,
)

sealed interface AccountLedgerContent {
    data object Loading : AccountLedgerContent
    data class Error(val error: AccountLedgerScreenError) : AccountLedgerContent
    data class Loaded(
        val account: Account,
        val summary: LedgerSummary,
        val groups: List<LedgerDateGroup>,
        val isRefreshing: Boolean = false,
        val refreshError: AccountLedgerScreenError? = null,
    ) : AccountLedgerContent
}

sealed interface LedgerSummary {
    data class Totals(val debit: ReportAmount, val credit: ReportAmount, val net: ReportAmount) : LedgerSummary
    data class Activity(
        val debit: ReportAmount,
        val credit: ReportAmount,
        val label: String,
        val net: ReportAmount,
    ) : LedgerSummary
    data class Report(
        val opening: ReportAmount,
        val debit: ReportAmount,
        val credit: ReportAmount,
        val closing: ReportAmount,
    ) : LedgerSummary
}

data class LedgerDateGroup(val date: LocalDate, val entries: List<LedgerEntryRow>)

data class LedgerEntryRow(
    val id: String,
    val title: String,
    val subtitle: String?,
    val showSideLabels: Boolean,
    val debit: String?,
    val credit: String?,
)

sealed interface AccountLedgerScreenError {
    data class Common(val error: CommonError) : AccountLedgerScreenError
    data class Ledger(val error: LedgerError) : AccountLedgerScreenError
}
