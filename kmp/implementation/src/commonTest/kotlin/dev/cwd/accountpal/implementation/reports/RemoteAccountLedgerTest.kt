package dev.cwd.accountpal.implementation.reports

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.AccountLedger
import dev.cwd.accountpal.api.reports.LedgerError
import dev.cwd.accountpal.api.reports.LedgerHistory
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class RemoteAccountLedgerTest {
    private val engine = MockEngine.Queue()
    private var expired = false
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), { expired = true }, engine)
    private val repository = RemoteReportsRepository(client)
    private val name = "Bank + Cash & #1"
    private val first = LocalDate(2026, 12, 1)
    private val last = LocalDate(2026, 12, 15)
    private val body = """
        {
          "account":{"id":"1","name":"$name","enabled":false,"usage":"CREDIT_AND_DEBIT","accountType":"ASSET"},
          "opening":"-9223372036854775809","debit":"9223372036854775807","credit":"0","net":"9223372036854775807",
          "closing":"-2","entries":[{"id":"a","date":"2026-12-15","description":"","otherAccount":"Salary",
          "debitInPaisa":9223372036854775807,"creditInPaisa":null}]
        }
    """.trimIndent()

    @AfterTest
    fun close() = client.close()

    private fun respondWith(json: String) {
        engine.enqueue { respond(json, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    @Test
    fun reportSendsBothBoundsAndPreservesExactAmounts() = runTest {
        respondWith(body)
        val result = repository.getAccountLedger(name, DateRange(first, last), LedgerHistory.WITHIN_RANGE)
        val ledger = assertIs<RepositoryResult.Success<AccountLedger>>(result).data
        assertEquals("-9223372036854775809", ledger.opening.paisa)
        assertEquals("-2", ledger.closing.paisa)
        assertFalse(ledger.account.enabled)
        assertEquals(Long.MAX_VALUE, ledger.entries.single().debitInPaisa)
        assertEquals(last, ledger.entries.single().date)
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/mobile/ledger", request.url.encodedPath)
        assertEquals(name, request.url.parameters["account"])
        assertEquals("true", request.url.parameters["filterHistory"])
        assertEquals("2026-12-01", request.url.parameters["start"])
        assertEquals("2026-12-15", request.url.parameters["end"])
    }

    @Test
    fun sendsOnlySelectedTotalsBoundsAndAllowsLifetimeReports() = runTest {
        for (range in listOf(DateRange(first), DateRange(end = last), DateRange())) {
            respondWith(body)
            repository.getAccountLedger(name, range, LedgerHistory.ALL)
            val params = engine.requestHistory.last().url.parameters
            assertEquals("false", params["filterHistory"])
            assertEquals(range.start?.toString(), params["start"])
            assertEquals(range.end?.toString(), params["end"])
        }
        respondWith(body)
        repository.getAccountLedger(name, DateRange(), LedgerHistory.WITHIN_RANGE)
        assertEquals("true", engine.requestHistory.last().url.parameters["filterHistory"])
    }

    @Test
    fun invalidQueriesNeverReachSpring() = runTest {
        assertEquals(RepositoryResult.Failure(LedgerError.INVALID_DATE_RANGE),
            repository.getAccountLedger(name, DateRange(last, first), LedgerHistory.ALL))
        assertEquals(RepositoryResult.Failure(LedgerError.ACCOUNT_UNAVAILABLE),
            repository.getAccountLedger(" ", DateRange(), LedgerHistory.ALL))
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun rejectsMalformedAmountsAccountsAndEntries() = runTest {
        val invalid = listOf(
            body.replace("-2\"", "1.5\""),
            body.replace("ASSET", "INVALID"),
            body.replace("9223372036854775807,", "null,"),
            body.replace("\"credit\":\"0\"", "\"credit\":\"-1\""),
        )
        for (json in invalid) {
            respondWith(json)
            assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN),
                repository.getAccountLedger(name, DateRange(), LedgerHistory.ALL))
        }
    }

    @Test
    fun separatesAccountFailuresFromCommonErrors() = runTest {
        suspend fun fail(status: HttpStatusCode): RepositoryResult<*, *> {
            engine.enqueue { respond("", status) }
            return repository.getAccountLedger(name, DateRange(), LedgerHistory.ALL)
        }
        assertEquals(RepositoryResult.Failure(LedgerError.ACCOUNT_UNAVAILABLE), fail(HttpStatusCode.BadRequest))
        assertEquals(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR), fail(HttpStatusCode.ServiceUnavailable))
        assertFalse(expired)
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNAUTHORIZED), fail(HttpStatusCode.Unauthorized))
        assertTrue(expired)
    }
}
