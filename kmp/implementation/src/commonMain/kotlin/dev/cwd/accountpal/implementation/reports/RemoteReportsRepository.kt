package dev.cwd.accountpal.implementation.reports

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.api.reports.ReportError
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import dev.cwd.accountpal.implementation.reports.dto.AccountBalanceDto
import dev.cwd.accountpal.implementation.reports.dto.AccountLedgerDto
import dev.cwd.accountpal.implementation.reports.dto.FinancialSummaryDto
import dev.cwd.accountpal.implementation.reports.dto.toDomain

internal class RemoteReportsRepository(private val apiClient: ApiClient) : ReportsRepository {
    override suspend fun getFinancialSummary(range: DateRange): RepositoryResult<FinancialSummary, ReportError> {
        if (!range.isValid()) return RepositoryResult.Failure(ReportError.INVALID_DATE_RANGE)
        val query = mapOf("start" to range.start?.toString(), "end" to range.end?.toString())
        return when (val result = apiClient.get<FinancialSummaryDto>("summary", query)) {
            is ApiResult.Success -> {
                val summary = result.data.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
                RepositoryResult.Success(summary)
            }
            is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
        }
    }

    override suspend fun getBalances(range: DateRange): RepositoryResult<List<AccountBalance>, Nothing> {
        val query = mapOf("start" to range.start?.toString(), "end" to range.end?.toString())
        return when (val result = apiClient.get<List<AccountBalanceDto>>("balances", query)) {
            is ApiResult.Success -> mapBalances(result.data)
            is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
        }
    }

    override suspend fun getAccountLedger(
        accountName: String,
        range: DateRange,
        history: LedgerHistory,
    ): RepositoryResult<AccountLedger, LedgerError> {
        if (!range.isValid()) return RepositoryResult.Failure(LedgerError.INVALID_DATE_RANGE)
        if (accountName.isBlank()) return RepositoryResult.Failure(LedgerError.ACCOUNT_UNAVAILABLE)
        val query = mapOf(
            "account" to accountName,
            "start" to range.start?.toString(),
            "end" to range.end?.toString(),
            "filterHistory" to (history == LedgerHistory.WITHIN_RANGE).toString(),
        )
        return when (val result = apiClient.get<AccountLedgerDto>("ledger", query)) {
            is ApiResult.Success -> {
                val ledger = result.data.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN)
                RepositoryResult.Success(ledger)
            }
            is ApiResult.Failure -> ledgerFailure(result.error)
        }
    }

    private fun ledgerFailure(error: ApiError): RepositoryResult<Nothing, LedgerError> {
        if (error is ApiError.Http && error.status == 400) {
            return RepositoryResult.Failure(LedgerError.ACCOUNT_UNAVAILABLE)
        }
        return RepositoryResult.CommonFailure(error.toCommonError())
    }

    private fun mapBalances(rows: List<AccountBalanceDto>): RepositoryResult<List<AccountBalance>, Nothing> {
        val balances = rows.map { it.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN) }
        return RepositoryResult.Success(balances)
    }
}
