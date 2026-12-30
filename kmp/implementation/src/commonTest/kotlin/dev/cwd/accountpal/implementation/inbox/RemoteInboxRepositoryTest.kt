package dev.cwd.accountpal.implementation.inbox

import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.api.inbox.*
import dev.cwd.accountpal.api.transactions.TransactionInput
import dev.cwd.accountpal.implementation.accounts.RemoteAccountsRepository
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.implementation.transactions.RemoteTransactionsRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.*
import kotlin.test.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json

class RemoteInboxRepositoryTest {
    private val engine = MockEngine.Queue()
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), {}, engine)
    private val changes = MutableSharedFlow<Unit>()
    private val inbox = RemoteInboxRepository(client, changes)
    private val day = LocalDate(2026, 12, 1)
    private val input = TransactionInput(day, 12345, "bank", "food", " Lunch ")
    private val approval = ExpenseApproval(input, true, false)

    @AfterTest fun close() = client.close()

    private fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
        engine.enqueue { respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    private fun post(body: String = "", status: HttpStatusCode = HttpStatusCode.OK) {
        json("""{"authenticated":true,"token":"csrf-value"}""")
        json(body, status)
    }

    private suspend fun checkRequest(path: String, expected: String? = null) {
        val request = engine.requestHistory.last()
        assertEquals("/api/mobile/$path", request.url.encodedPath)
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("csrf-value", request.headers["X-CSRF-TOKEN"])
        if (expected != null) {
            val body = request.body.toByteArray().decodeToString()
            assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(body))
        }
    }

    @Test
    fun mapsAllStatesIncludingMissingAmountAndExactPaisa() = runTest {
        json("""
            {"drafts":[
                {"id":"1","date":"2026-12-01","duplicate":false,"readyForReview":false,"retrying":false},
                {"id":"2","date":"2026-12-01","duplicate":false,"readyForReview":false,"retrying":true},
                {"id":"3","date":"2026-12-01","duplicate":false,"readyForReview":true,"retrying":false,"amountInPaisa":null},
                {"id":"4","date":"2026-12-01","duplicate":true,"readyForReview":true,"retrying":false,"amountInPaisa":9223372036854775807}
            ],"mappings":[{"id":"m","label":"CAFE","kind":"MERCHANT","accountId":"food"}]}
        """)
        val contents = assertIs<RepositoryResult.Success<InboxContents>>(inbox.getInbox()).data
        assertEquals("/api/mobile/inbox", engine.requestHistory.single().url.encodedPath)
        assertEquals(ExpenseDraftStatus.entries.toList(), contents.drafts.take(3).map { it.status })
        assertNull(contents.drafts[2].amountInPaisa)
        assertTrue(contents.drafts.last().possibleDuplicate)
        assertEquals(Long.MAX_VALUE, contents.drafts.last().amountInPaisa)
        assertEquals(AccountMapping("m", MappingType.MERCHANT, "CAFE", "food"), contents.mappings.single())
    }

    @Test
    fun onlySuccessfulApprovalRefreshesTransactionsAndInbox() = runTest {
        val transactions = RemoteTransactionsRepository(client, RemoteAccountsRepository(client), changes)
        var writes = 0
        var refreshes = 0
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { transactions.transactionChanges.collect { writes++ } }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { inbox.inboxChanges.collect { refreshes++ } }
        post("""{"code":"DUPLICATE_EXPENSE"}""", HttpStatusCode.BadRequest)
        assertEquals(RepositoryResult.Failure(InboxError.DUPLICATE_EXPENSE), inbox.approveExpense("one", approval))
        post()
        assertEquals(RepositoryResult.Success(Unit), inbox.approveExpense("one", approval))
        checkRequest("inbox/one/approve", """
            {"entry":{"date":"2026-12-01","amountInPaisa":12345,"creditAccountId":"bank","debitAccountId":"food",
            "description":"Lunch"},"remember":true,"confirmDuplicate":false}
        """)
        assertEquals(1, writes)
        assertEquals(1, refreshes)
        assertEquals(4, engine.requestHistory.size)
    }

    @Test
    fun draftAndMappingMutationsUseExistingSpringEndpoints() = runTest {
        post()
        inbox.retryExtraction("a")
        checkRequest("inbox/a/retry")
        post()
        inbox.ignoreExpense("b")
        checkRequest("inbox/b/ignore")
        post()
        inbox.changeMapping("m", "food")
        checkRequest("mappings/m", """{"accountId":"food"}""")
        post()
        inbox.forgetMapping("m")
        checkRequest("mappings/m", """{"accountId":null}""")
        post("""{"code":"MAPPING_UNAVAILABLE"}""", HttpStatusCode.BadRequest)
        assertEquals(RepositoryResult.Failure(InboxError.MAPPING_UNAVAILABLE), inbox.forgetMapping("m"))
    }

    @Test
    fun uploadHandlesAlreadyReceivedAndDisabledImportSeparately() = runTest {
        val alert = SharedAlert("owner", "sample", day)
        post("""{"accepted":false}""")
        assertEquals(RepositoryResult.Success(AlertReceipt.ALREADY_RECEIVED), inbox.submitAlert(alert))
        checkRequest("inbox", """{"owner":"owner","text":"sample","received":"2026-12-01"}""")
        post("""{"accepted":true}""")
        assertEquals(RepositoryResult.Success(AlertReceipt.ACCEPTED), inbox.submitAlert(alert))
        post("""{"code":"SMS_IMPORT_DISABLED"}""", HttpStatusCode.ServiceUnavailable)
        assertEquals(RepositoryResult.Failure(InboxError.SMS_IMPORT_DISABLED), inbox.submitAlert(alert))
    }
}
