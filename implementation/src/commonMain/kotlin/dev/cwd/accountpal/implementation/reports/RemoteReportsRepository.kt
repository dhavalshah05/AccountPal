package dev.cwd.accountpal.implementation.reports

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.api.reports.ReportsRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import dev.cwd.accountpal.implementation.reports.dto.AccountBalanceDto
import dev.cwd.accountpal.implementation.reports.dto.toDomain
import kotlinx.datetime.LocalDate

internal class RemoteReportsRepository(private val apiClient: ApiClient) : ReportsRepository {
    override suspend fun getBalances(end: LocalDate?): RepositoryResult<List<AccountBalance>, Nothing> {
        val query = mapOf("end" to end?.toString())
        return when (val result = apiClient.get<List<AccountBalanceDto>>("balances", query)) {
            is ApiResult.Success -> mapBalances(result.data)
            is ApiResult.Failure -> RepositoryResult.CommonFailure(result.error.toCommonError())
        }
    }

    private fun mapBalances(rows: List<AccountBalanceDto>): RepositoryResult<List<AccountBalance>, Nothing> {
        val balances = rows.map { it.toDomain() ?: return RepositoryResult.CommonFailure(CommonError.UNKNOWN) }
        return RepositoryResult.Success(balances)
    }
}
