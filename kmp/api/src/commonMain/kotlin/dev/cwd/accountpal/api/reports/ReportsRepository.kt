package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult

interface ReportsRepository {
    suspend fun getFinancialSummary(range: DateRange): RepositoryResult<FinancialSummary, ReportError>

    /** Period activity for income and expenses, closing balances for other accounts. */
    suspend fun getBalances(range: DateRange = DateRange()): RepositoryResult<List<AccountBalance>, Nothing>

    suspend fun getAccountLedger(
        accountName: String,
        range: DateRange,
        history: LedgerHistory,
    ): RepositoryResult<AccountLedger, LedgerError>
}
