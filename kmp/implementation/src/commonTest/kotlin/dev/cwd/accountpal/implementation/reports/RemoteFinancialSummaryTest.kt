package dev.cwd.accountpal.implementation.reports

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.reports.FinancialSummary
import dev.cwd.accountpal.api.reports.ReportError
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
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException

class RemoteFinancialSummaryTest {
    private val engine = MockEngine.Queue()
    private var expired = false
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), { expired = true }, engine)
    private val reports = RemoteReportsRepository(client)
    private val start = LocalDate(2026, 12, 1)
    private val end = LocalDate(2026, 12, 31)
    private val row = """{"id":"1","name":"Food","amount":"-5"}"""
    private val body = """
        {"income":"100","expenses":"-5","savings":"105","assets":"9223372036854775810",
        "liabilities":"1","netWorth":"9223372036854775809","breakdown":[$row],
        "balances":[{"name":"Bank","net":"9223372036854775810"},{"name":"Card","net":"-1"}]}
    """.trimIndent()

    @AfterTest
    fun close() = client.close()

    private fun json(value: String) {
        engine.enqueue { respond(value, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    @Test
    fun oneRequestMapsSignedPaisaExpensesAndBalances() = runTest {
        json(body)
        val result = reports.getFinancialSummary(DateRange(start, end))
        val summary = assertIs<RepositoryResult.Success<FinancialSummary>>(result).data
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/mobile/summary", request.url.encodedPath)
        assertEquals("start=2026-12-01&end=2026-12-31", request.url.encodedQuery)
        assertEquals("100", summary.income.paisa)
        assertEquals("-5", summary.expenses.paisa)
        assertEquals("105", summary.savings.paisa)
        assertEquals("9223372036854775810", summary.assets.paisa)
        assertEquals("1", summary.liabilities.paisa)
        assertEquals("9223372036854775809", summary.netWorth.paisa)
        assertEquals(summary.expenses, summary.expensesByAccount.single().amount)
        assertEquals("Food", summary.expensesByAccount.single().name)
        assertEquals("-1", summary.balances.last().net.paisa)
    }

    @Test
    fun rejectsInvalidRangeLocallyAndOmitsLifetimeBounds() = runTest {
        assertEquals(RepositoryResult.Failure(ReportError.INVALID_DATE_RANGE),
            reports.getFinancialSummary(DateRange(end, start)))
        json(body.replace(row, "").replace("-5", "0").replace("105", "100"))
        val result = reports.getFinancialSummary(DateRange())
        assertTrue(assertIs<RepositoryResult.Success<FinancialSummary>>(result).data.expensesByAccount.isEmpty())
        assertEquals("", engine.requestHistory.single().url.encodedQuery)
    }

    @Test
    fun rejectsInvalidTotalsRowsAndIncompleteResponses() = runTest {
        for (invalid in listOf(body.replace("netWorth", "missing"), body.replace("105", "1.05"),
            body.replace("Food", " "), body.replace("Bank", ""), body.replace("amount", "invalid"))) {
            json(invalid)
            assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), reports.getFinancialSummary(DateRange()))
        }
    }

    @Test
    fun handlesNetworkServerAndSessionErrors() = runTest {
        engine.enqueue { throw IOException("offline") }
        engine.enqueue { respond("", HttpStatusCode.ServiceUnavailable) }
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        for (error in listOf(CommonError.NETWORK_UNAVAILABLE, CommonError.SERVER_ERROR, CommonError.UNAUTHORIZED)) {
            assertEquals(RepositoryResult.CommonFailure(error), reports.getFinancialSummary(DateRange()))
        }
        assertTrue(expired)
    }
}
