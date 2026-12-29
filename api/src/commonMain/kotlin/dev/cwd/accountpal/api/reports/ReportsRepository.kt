package dev.cwd.accountpal.api.reports

import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.datetime.LocalDate

interface ReportsRepository {
    /** Closing balances through the inclusive end date, or all dates when omitted. */
    suspend fun getBalances(end: LocalDate? = null): RepositoryResult<List<AccountBalance>, Nothing>
}
