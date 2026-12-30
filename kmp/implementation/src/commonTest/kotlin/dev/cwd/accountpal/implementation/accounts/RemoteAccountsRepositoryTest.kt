package dev.cwd.accountpal.implementation.accounts

import dev.cwd.accountpal.api.accounts.Account
import dev.cwd.accountpal.api.accounts.AccountError
import dev.cwd.accountpal.api.accounts.AccountType
import dev.cwd.accountpal.api.accounts.AccountUsage
import dev.cwd.accountpal.api.accounts.CreateAccount
import dev.cwd.accountpal.api.accounts.UpdateAccount
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class RemoteAccountsRepositoryTest {
    private val engine = MockEngine.Queue()
    private var expired = false
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), { expired = true }, engine)
    private val repository = RemoteAccountsRepository(client)
    private val id = "c9477fb2-8265-4f0e-a9c7-17be22337b17"
    private val cash = """{"id":"$id","name":"Cash","accountType":"ASSET","enabled":false,"usage":"CREDIT_ONLY","canCredit":false}"""
    private val create = CreateAccount(" cash ", AccountType.INCOME)
    private val edit = UpdateAccount(AccountType.EXPENSE, AccountType.ASSET, true, AccountUsage.DEBIT_ONLY)
    private var notifications = 0

    @AfterTest
    fun close() = client.close()

    private fun respondJson(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
        engine.enqueue { respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    private fun csrf() = respondJson("""{"authenticated":true,"token":"session-token"}""")

    private fun TestScope.observeChanges() {
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            repository.accountChanges.collect { notifications++ }
        }
    }

    @Test
    fun loadsDisabledAccountsAndReplacesTheListOnEveryRead() = runTest {
        respondJson("[$cash]")
        respondJson("[]")
        val account = Account(id, "Cash", AccountType.ASSET, false, AccountUsage.CREDIT_ONLY)
        assertEquals(RepositoryResult.Success(listOf(account)), repository.getAccounts())
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/api/mobile/accounts", request.url.encodedPath)
        assertEquals(RepositoryResult.Success(emptyList<Account>()), repository.getAccounts())
    }

    @Test
    fun rejectsTheWholeListWhenAnAccountHasNoValidTypeOrUsage() = runTest {
        val invalid = listOf(
            cash.replace("\"ASSET\"", "null"),
            cash.replace("\"accountType\":\"ASSET\",", ""),
            cash.replace("ASSET", "OTHER"),
            cash.replace("CREDIT_ONLY", "OTHER"),
        )
        for (row in invalid) {
            respondJson("[$cash,$row]")
            assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.getAccounts())
        }
    }

    @Test
    fun mapsServerErrorsAndExpiresTheSessionOnUnauthorized() = runTest {
        respondJson("{}", HttpStatusCode.ServiceUnavailable)
        assertEquals(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR), repository.getAccounts())
        assertEquals(false, expired)
        respondJson("{}", HttpStatusCode.Unauthorized)
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNAUTHORIZED), repository.getAccounts())
        assertEquals(true, expired)
    }

    @Test
    fun postsTheSpringFormsWithCsrfAndNotifiesOncePerSave() = runTest {
        observeChanges()
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Created) }
        assertEquals(RepositoryResult.Success(Unit), repository.createAccount(create))
        assertPost("/api/mobile/accounts", """{"name":"cash","enabled":true,"usage":"CREDIT_AND_DEBIT","accountType":"INCOME"}""")
        assertEquals(1, notifications)

        csrf()
        engine.enqueue { respond("", HttpStatusCode.NoContent) }
        assertEquals(RepositoryResult.Success(Unit), repository.updateAccount(id, edit))
        assertPost("/api/mobile/accounts/$id", """{"enabled":true,"usage":"DEBIT_ONLY","accountType":"EXPENSE","previousType":"ASSET"}""")
        assertEquals(2, notifications)
    }

    private suspend fun assertPost(path: String, expected: String) {
        val request = engine.requestHistory.last()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals(path, request.url.encodedPath)
        assertEquals("session-token", request.headers["X-CSRF-TOKEN"])
        val body = request.body.toByteArray().decodeToString()
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(body))
    }

    @Test
    fun rejectsBlankNamesLocallyAndConfirmsDuplicatesAgainstDisabledAccounts() = runTest {
        observeChanges()
        val blank = create.copy(name = "  ")
        assertEquals(RepositoryResult.Failure(AccountError.EMPTY_NAME), repository.createAccount(blank))
        assertEquals(0, engine.requestHistory.size)
        csrf()
        respondJson("""{"message":"An account with that name already exists."}""", HttpStatusCode.BadRequest)
        respondJson("[$cash]")
        assertEquals(RepositoryResult.Failure(AccountError.DUPLICATE_NAME), repository.createAccount(create))
        assertEquals(0, notifications)
    }

    @Test
    fun unrelatedBadRequestsAndFailedChecksAreNotDuplicates() = runTest {
        csrf()
        respondJson("{}", HttpStatusCode.BadRequest)
        respondJson("[]")
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.createAccount(create))
        csrf()
        respondJson("{}", HttpStatusCode.BadRequest)
        respondJson("{}", HttpStatusCode.ServiceUnavailable)
        assertEquals(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR), repository.createAccount(create))
    }

    @Test
    fun onlyAccountConflictsTriggerRefreshAfterFailedUpdates() = runTest {
        observeChanges()
        csrf()
        respondJson("""{"code":"SETUP_REQUIRED"}""", HttpStatusCode.Conflict)
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), repository.updateAccount(id, edit))
        csrf()
        respondJson("{}", HttpStatusCode.NotFound)
        assertEquals(RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND), repository.updateAccount(id, edit))
        assertEquals(0, notifications)
        csrf()
        respondJson("""{"code":"ACCOUNT_CONFLICT"}""", HttpStatusCode.Conflict)
        respondJson("[$cash]")
        assertEquals(RepositoryResult.Failure(AccountError.ACCOUNT_CONFLICT), repository.updateAccount(id, edit))
        assertEquals(1, notifications)
    }

    @Test
    fun conflictForAMissingAccountClearsStaleRowsAndReportsNotFound() = runTest {
        observeChanges()
        csrf()
        respondJson("""{"code":"ACCOUNT_CONFLICT"}""", HttpStatusCode.Conflict)
        respondJson("[]")
        assertEquals(RepositoryResult.Failure(AccountError.ACCOUNT_NOT_FOUND), repository.updateAccount(id, edit))
        assertEquals(1, notifications)
    }
}
