package dev.cwd.accountpal.implementation.reports

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountBalance
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.implementation.reports.dto.AccountBalanceDto
import dev.cwd.accountpal.implementation.reports.dto.toDomain
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException

class RemoteReportsRepositoryTest {
    private val engine = MockEngine.Queue()
    private var expired = false
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), { expired = true }, engine)
    private val repository = RemoteReportsRepository(client)
    private val net = "-9223372036854775810"
    private val row = """{"name":"Loan","net":"$net"}"""
    private val balance = AccountBalance("Loan", requireNotNull(ReportAmount.parse(net)))

    @AfterTest
    fun close() = client.close()

    private fun json(body: String) {
        engine.enqueue { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    @Test
    fun mapsNamesAndAmountsWithoutInventingDefaults() {
        assertEquals(balance, AccountBalanceDto("Loan", net).toDomain())
        assertNull(AccountBalanceDto(" ", "0").toDomain())
        assertNull(AccountBalanceDto("Loan", "0.1").toDomain())
    }

    @Test
    fun loadsBalancesWithBothDates() = runTest {
        json("[$row]")
        val result = repository.getBalances(DateRange(LocalDate(2026, 12, 1), LocalDate(2026, 12, 15)))
        assertEquals(RepositoryResult.Success(listOf(balance)), result)
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/mobile/balances", request.url.encodedPath)
        assertEquals("start=2026-12-01&end=2026-12-15", request.url.encodedQuery)
    }

    @Test
    fun lifetimeOmitsTheQueryAndAllowsAnEmptyList() = runTest {
        json("[]")
        assertEquals(RepositoryResult.Success(emptyList<AccountBalance>()), repository.getBalances())
        assertEquals("", engine.requestHistory.single().url.encodedQuery)
    }

    @Test
    fun rejectsTheEntireReportForAnInvalidRow() = runTest {
        for (bad in listOf("""{"name":"Loan"}""", """{"name":"Cash","net":"1.2"}""", """{"name":"Cash","net":null}""")) {
            json("[$row,$bad]")
            assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.getBalances())
        }
    }

    @Test
    fun mapsTransportFailuresAndExpiresOnlyUnauthorizedSessions() = runTest {
        engine.enqueue { throw IOException("offline") }
        assertEquals(RepositoryResult.CommonFailure(CommonError.NETWORK_UNAVAILABLE), repository.getBalances())
        engine.enqueue { throw HttpRequestTimeoutException(it) }
        assertEquals(RepositoryResult.CommonFailure(CommonError.TIMEOUT), repository.getBalances())
        engine.enqueue { respond("", HttpStatusCode.ServiceUnavailable) }
        assertEquals(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR), repository.getBalances())
        assertEquals(false, expired)
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNAUTHORIZED), repository.getBalances())
        assertEquals(true, expired)
    }
}
