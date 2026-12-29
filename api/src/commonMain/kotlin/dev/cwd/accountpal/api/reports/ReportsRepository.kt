package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.datetime.LocalDate

interface ReportsRepository {
    suspend fun getFinancialSummary(range: DateRange): RepositoryResult<FinancialSummary, ReportError>

    /** Closing balances through the inclusive end date, or all dates when omitted. */
    suspend fun getBalances(end: LocalDate? = null): RepositoryResult<List<AccountBalance>, Nothing>

    suspend fun getAccountLedger(
        accountName: String,
        range: DateRange,
        history: LedgerHistory,
    ): RepositoryResult<AccountLedger, LedgerError>
}
