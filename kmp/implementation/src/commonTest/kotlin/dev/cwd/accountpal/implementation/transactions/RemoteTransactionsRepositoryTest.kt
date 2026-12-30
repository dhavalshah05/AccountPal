package dev.cwd.accountpal.implementation.transactions

import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.DateRange
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.transactions.Transaction
import dev.cwd.accountpal.api.transactions.TransactionDeletion
import dev.cwd.accountpal.api.transactions.TransactionError
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.implementation.accounts.RemoteAccountsRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json

class RemoteTransactionsRepositoryTest {
    private val engine = MockEngine.Queue()
    private var expired = false
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), { expired = true }, engine)
    private val repository = RemoteTransactionsRepository(client, RemoteAccountsRepository(client))
    private var notifications = 0
    private val day = LocalDate(2026, 12, 1)
    private val nextDay = LocalDate(2026, 12, 2)
    private val original = Transaction("1", day, Long.MAX_VALUE, "2", "Cash", "3", "Travel", "  Taxi  ")
    private val input = TransactionInput(nextDay, 123L, "2", "3", "  Ticket  ")
    private val receipt = TransactionDeletion("1", "2026-12-12T10:23:45.987654+05:30")
    private val row = """
        {"id":"1","date":"2026-12-01","amountInPaisa":9223372036854775807,
         "creditAccountId":"2","creditAccountName":"Cash","debitAccountId":"3",
         "debitAccountName":"Travel","description":"  Taxi  "}
    """.trimIndent()
    private val form = """
        {"date":"2026-12-02","amountInPaisa":123,"creditAccountId":"2","debitAccountId":"3","description":"Ticket"}
    """.trimIndent()
    private val accounts = """
        [{"id":"2","name":"Cash","enabled":false,"accountType":"ASSET","usage":"CREDIT_AND_DEBIT"},
         {"id":"3","name":"Travel","enabled":true,"accountType":"EXPENSE","usage":"DEBIT_ONLY"}]
    """.trimIndent()

    @AfterTest
    fun close() = client.close()

    private fun respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
        engine.enqueue { respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    private fun csrf() = respondJson("""{"authenticated":true,"token":"test-token"}""")

    private fun rejectWrite() {
        csrf()
        respondJson("""{"message":"Rejected"}""", HttpStatusCode.BadRequest)
    }

    private fun TestScope.observeChanges() {
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            repository.transactionChanges.collect { notifications++ }
        }
    }

    private suspend fun assertPost(path: String, expected: String) {
        val request = engine.requestHistory.last()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/mobile/$path", request.url.encodedPath)
        assertEquals("test-token", request.headers["X-CSRF-TOKEN"])
        val body = request.body.toByteArray().decodeToString()
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(body))
    }

    @Test
    fun passesInclusiveBoundsAndPreservesServerOrderAndExactAmounts() = runTest {
        val second = row.replace("\"id\":\"1\"", "\"id\":\"4\"")
        respondJson("[$second,$row]")
        val result = repository.getTransactions(DateRange(day, nextDay))
        assertEquals(RepositoryResult.Success(listOf(original.copy(id = "4"), original)), result)
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/mobile/transactions", request.url.encodedPath)
        assertEquals("start=2026-12-01&end=2026-12-02", request.url.encodedQuery)
    }

    @Test
    fun omitsUnsetBoundsAndRejectsReversedDatesBeforeSending() = runTest {
        val invalid = repository.getTransactions(DateRange(nextDay, day))
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_DATE_RANGE), invalid)
        assertEquals(0, engine.requestHistory.size)
        val queries = mapOf(
            DateRange() to "",
            DateRange(start = day) to "start=2026-12-01",
            DateRange(end = day) to "end=2026-12-01",
        )
        for ((range, query) in queries) {
            respondJson("[]")
            assertEquals(RepositoryResult.Success(emptyList<Transaction>()), repository.getTransactions(range))
            assertEquals(query, engine.requestHistory.last().url.encodedQuery)
        }
    }

    @Test
    fun rejectsInvalidRowsWithoutShowingPartialResults() = runTest {
        val invalid = listOf(
            row.replace("2026-12-01", "2026-02-30"),
            row.replace("9223372036854775807", "9223372036854775808"),
            row.replace("Cash", ""),
        )
        for (item in invalid) {
            respondJson("[$row,$item]")
            assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.getTransactions())
        }
    }

    @Test
    fun validatesCreateAndEditBeforeRequestingCsrf() = runTest {
        observeChanges()
        val invalidAmount = repository.createTransaction(input.copy(amountInPaisa = -1))
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_AMOUNT), invalidAmount)
        val invalidCredit = repository.updateTransaction(original, input.copy(creditAccountId = " "))
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT), invalidCredit)
        val invalidDebit = repository.createTransaction(input.copy(debitAccountId = ""))
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT), invalidDebit)
        assertEquals(0, engine.requestHistory.size)
        assertEquals(0, notifications)
    }

    @Test
    fun createsAndEditsWithTrimmedInputAndUnmodifiedOriginal() = runTest {
        observeChanges()
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Created) }
        assertEquals(RepositoryResult.Success(Unit), repository.createTransaction(input))
        assertPost("transactions", form)
        assertEquals(1, notifications)

        csrf()
        engine.enqueue { respond("", HttpStatusCode.NoContent) }
        assertEquals(RepositoryResult.Success(Unit), repository.updateTransaction(original, input))
        assertPost("transactions/1/edit", """{"original":$row,"changes":$form}""")
        assertEquals(2, notifications)
        assertEquals(4, engine.requestHistory.size)
    }

    @Test
    fun deletesWithTheOriginalAndRestoresWithTheExactTimestamp() = runTest {
        observeChanges()
        val response = """{"deletedAt":"${receipt.deletedAt}"}"""
        csrf()
        respondJson(response)
        val result = repository.deleteTransaction(original)
        val deletion = assertIs<RepositoryResult.Success<TransactionDeletion>>(result).data
        assertEquals(receipt, deletion)
        assertPost("transactions/1/delete", row)
        assertEquals(1, notifications)
        csrf()
        engine.enqueue { respond("", HttpStatusCode.NoContent) }
        assertEquals(RepositoryResult.Success(Unit), repository.restoreTransaction(deletion))
        assertPost("transactions/1/restore", response)
        assertEquals(2, notifications)
    }

    @Test
    fun invalidReceiptsAndRejectedUndoNeverReportSuccess() = runTest {
        observeChanges()
        csrf()
        respondJson("""{"deletedAt":""}""")
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.deleteTransaction(original))
        rejectWrite()
        assertEquals(RepositoryResult.Failure(TransactionError.RESTORE_UNAVAILABLE), repository.restoreTransaction(receipt))
        assertEquals(0, notifications)
    }

    @Test
    fun uncodedRejectionsCheckEligibilityOnlyForChangedSides() = runTest {
        observeChanges()
        rejectWrite()
        respondJson(accounts)
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_CREDIT_ACCOUNT), repository.createTransaction(input))
        assertEquals("/api/mobile/accounts", engine.requestHistory.last().url.encodedPath)

        rejectWrite()
        respondJson("[$row]")
        respondJson(accounts)
        val edit = repository.updateTransaction(original, input.copy(debitAccountId = "2"))
        assertEquals(RepositoryResult.Failure(TransactionError.INVALID_DEBIT_ACCOUNT), edit)
        assertEquals(0, notifications)
    }

    @Test
    fun detectsChangedAndMissingSnapshotsWithoutRelyingOnMessageWording() = runTest {
        observeChanges()
        rejectWrite()
        respondJson("[" + row.replace("2026-12-01", "2026-12-03") + "]")
        val conflict = repository.updateTransaction(original, input)
        assertEquals(RepositoryResult.Failure(TransactionError.TRANSACTION_CONFLICT), conflict)
        assertEquals("/api/mobile/transactions", engine.requestHistory.last().url.encodedPath)
        assertEquals(1, notifications)
        rejectWrite()
        respondJson("[]")
        val missing = repository.deleteTransaction(original)
        assertEquals(RepositoryResult.Failure(TransactionError.TRANSACTION_NOT_FOUND), missing)
        assertEquals(2, notifications)
    }

    @Test
    fun failedChecksAndOtherHttpErrorsKeepTheirMeaning() = runTest {
        observeChanges()
        rejectWrite()
        respondJson("{}", HttpStatusCode.ServiceUnavailable)
        assertEquals(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR), repository.deleteTransaction(original))
        csrf()
        respondJson("""{"code":"SETUP_REQUIRED"}""", HttpStatusCode.Conflict)
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.updateTransaction(original, input))
        respondJson("{}", HttpStatusCode.Unauthorized)
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNAUTHORIZED), repository.createTransaction(input))
        assertEquals(true, expired)
        assertEquals(0, notifications)
    }
}
