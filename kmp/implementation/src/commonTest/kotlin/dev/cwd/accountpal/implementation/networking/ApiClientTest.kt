package dev.cwd.accountpal.implementation.networking

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.Serializable

class ApiClientTest {
    private val engine = MockEngine.Queue()
    private var expirations = 0
    private val client = ApiClient(
        config = ApiConfig("https://example.test/api/mobile/"),
        onSessionExpired = { expirations++ },
        engine = engine,
    )

    @AfterTest
    fun close() {
        client.close()
        engine.close()
    }

    @Serializable
    private data class Amount(val amountInPaisa: Long)

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun csrf(token: String = "first", authenticated: Boolean = true) {
        engine.enqueue { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/mobile/csrf", request.url.encodedPath)
            json("""{"token":"$token","authenticated":$authenticated}""")
        }
    }

    @Test
    fun getPreservesBasePathAndEncodesQueryValues() = runTest {
        engine.enqueue { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/mobile/transactions", request.url.encodedPath)
            assertEquals("Bank & Cash + ₹", request.url.parameters["account"])
            assertNull(request.url.parameters["end"])
            assertNull(request.headers["X-CSRF-TOKEN"])
            json("""[{"amountInPaisa":500,"extra":"ignored"}]""")
        }
        val query = mapOf("account" to "Bank & Cash + ₹", "end" to null)
        val result = client.get<List<Amount>>("transactions", query)
        assertEquals(ApiResult.Success(listOf(Amount(500))), result)
    }

    @Test
    fun jsonRoundTripPreservesLongMaxValue() = runTest {
        val body = """{"amountInPaisa":9223372036854775807}"""
        csrf()
        engine.enqueue { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://example.test/api/mobile/transactions/123/edit", request.url.toString())
            assertEquals("first", request.headers["X-CSRF-TOKEN"])
            assertEquals(ContentType.Application.Json, request.body.contentType?.withoutParameters())
            assertEquals(body, request.body.toByteArray().decodeToString())
            json(body)
        }
        val amount = Amount(Long.MAX_VALUE)
        assertEquals(ApiResult.Success(amount), client.post<Amount, Amount>("transactions/123/edit", amount))
    }

    @Test
    fun acceptsEmptyCreatedAndNoContentAndFetchesCsrfForEveryWrite() = runTest {
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Created) }
        csrf("next")
        engine.enqueue { request ->
            assertEquals("next", request.headers["X-CSRF-TOKEN"])
            assertEquals(0, request.body.toByteArray().size)
            respond("", HttpStatusCode.NoContent)
        }
        assertEquals(ApiResult.Success(Unit), client.post<Amount, Unit>("transactions", Amount(500)))
        assertEquals(ApiResult.Success(Unit), client.post<Unit>("logout"))
    }

    @Test
    fun malformedOrIncompleteSuccessIsInvalid() = runTest {
        for (body in listOf("{", "{}", """{"amountInPaisa":null}""")) {
            engine.enqueue { json(body) }
            assertEquals(ApiResult.Failure(ApiError.InvalidResponse), client.get<Amount>("transactions"))
        }
    }

    @Test
    fun preservesHttpStatusAndBusinessCode() = runTest {
        csrf()
        engine.enqueue {
            json("""{"code":"ACCOUNT_CONFLICT","message":"Reopen"}""", HttpStatusCode.Conflict)
        }
        val result = client.post<Amount, Unit>("accounts/123", Amount(100))
        assertEquals(ApiResult.Failure(ApiError.Http(409, "ACCOUNT_CONFLICT")), result)
        assertEquals(0, expirations)
    }

    @Test
    fun keepsHttpStatusForMessageOnlyOrNonJsonErrors() = runTest {
        engine.enqueue { json("""{"message":"Check the name"}""", HttpStatusCode.BadRequest) }
        engine.enqueue { respond("Server error", HttpStatusCode.InternalServerError) }
        assertEquals(ApiResult.Failure(ApiError.Http(400)), client.get<Amount>("accounts"))
        assertEquals(ApiResult.Failure(ApiError.Http(500)), client.get<Amount>("accounts"))
    }

    @Test
    fun redirectsAreNotFollowed() = runTest {
        engine.enqueue { respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/login")) }
        assertEquals(ApiResult.Failure(ApiError.Http(302)), client.get<Amount>("profile"))
    }

    @Test
    fun unauthorizedGetReportsSessionExpiry() = runTest {
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        assertEquals(ApiResult.Failure(ApiError.Http(401)), client.get<Amount>("profile"))
        assertEquals(1, expirations)
    }

    @Test
    fun unauthorizedPostReportsSessionExpiryOnce() = runTest {
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        assertEquals(ApiResult.Failure(ApiError.Http(401)), client.post<Unit>("logout"))
        assertEquals(1, expirations)
    }

    @Test
    fun csrfFailurePreventsWrite() = runTest {
        engine.enqueue { respond("", HttpStatusCode.ServiceUnavailable) }
        assertEquals(ApiResult.Failure(ApiError.Http(503)), client.post<Unit>("logout"))
        assertEquals(1, engine.requestHistory.size)
        assertEquals(0, expirations)
    }

    @Test
    fun blankCsrfTokenPreventsWrite() = runTest {
        csrf(" ")
        assertEquals(ApiResult.Failure(ApiError.InvalidResponse), client.post<Unit>("logout"))
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun anonymousCsrfResponseReportsExpiryWithoutWriting() = runTest {
        csrf(authenticated = false)
        assertEquals(ApiResult.Failure(ApiError.Http(401)), client.post<Unit>("logout"))
        assertEquals(1, expirations)
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun forbiddenWithAnErrorBodyIsNotReplayed() = runTest {
        csrf()
        engine.enqueue { json("""{"code":"ACCESS_DENIED"}""", HttpStatusCode.Forbidden) }
        val result = client.post<Unit>("logout")
        assertEquals(ApiResult.Failure(ApiError.Http(403, "ACCESS_DENIED")), result)
        assertEquals(2, engine.requestHistory.size)
        assertEquals(0, expirations)
    }

    @Test
    fun forbiddenCsrfRequestIsNotRetried() = runTest {
        engine.enqueue { respond("", HttpStatusCode.Forbidden) }
        assertEquals(ApiResult.Failure(ApiError.Http(403)), client.post<Unit>("logout"))
        assertEquals(1, engine.requestHistory.size)
    }

    @Test
    fun unauthorizedCsrfRequestReportsExpiryOnce() = runTest {
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        assertEquals(ApiResult.Failure(ApiError.Http(401)), client.post<Unit>("logout"))
        assertEquals(1, expirations)
    }

    @Test
    fun retriesForbiddenWriteOnceWithFreshTokenAndSameBody() = runTest {
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Forbidden) }
        csrf("fresh")
        engine.enqueue { request ->
            assertEquals("fresh", request.headers["X-CSRF-TOKEN"])
            assertEquals("""{"amountInPaisa":500}""", request.body.toByteArray().decodeToString())
            respond("", HttpStatusCode.NoContent)
        }
        assertEquals(ApiResult.Success(Unit), client.post<Amount, Unit>("transactions", Amount(500)))
        assertEquals(4, engine.requestHistory.size)
        assertEquals(0, expirations)
    }

    @Test
    fun stopsAfterSecondForbiddenWrite() = runTest {
        repeat(2) {
            csrf()
            engine.enqueue { respond("", HttpStatusCode.Forbidden) }
        }
        assertEquals(ApiResult.Failure(ApiError.Http(403)), client.post<Unit>("logout"))
        assertEquals(4, engine.requestHistory.size)
        assertEquals(0, expirations)
    }

    @Test
    fun expiredSessionDuringCsrfRecoveryPreventsRetry() = runTest {
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Forbidden) }
        csrf(authenticated = false)
        assertEquals(ApiResult.Failure(ApiError.Http(401)), client.post<Unit>("logout"))
        assertEquals(3, engine.requestHistory.size)
        assertEquals(1, expirations)
    }

    @Test
    fun networkFailureKeepsSession() = runTest {
        engine.enqueue { throw IOException("offline") }
        assertEquals(ApiResult.Failure(ApiError.NetworkUnavailable), client.get<Amount>("profile"))
        assertEquals(0, expirations)
    }

    @Test
    fun appliesConfiguredRequestTimeout() = runTest {
        val config = ApiConfig("https://example.test/api/mobile/", requestTimeoutMillis = 100)
        engine.enqueue { awaitCancellation() }
        ApiClient(config, onSessionExpired = {}, engine).use { timedClient ->
            assertEquals(ApiResult.Failure(ApiError.Timeout), timedClient.get<Amount>("accounts"))
        }
    }

    @Test
    fun timedOutWriteIsNeverReplayed() = runTest {
        csrf()
        var writes = 0
        engine.enqueue { request ->
            writes++
            throw HttpRequestTimeoutException(request)
        }
        val result = client.post<Amount, Unit>("transactions", Amount(500))
        assertEquals(ApiResult.Failure(ApiError.Timeout), result)
        assertEquals(1, writes)
        assertEquals(0, expirations)
    }

    @Test
    fun cancellationPropagates() = runTest {
        engine.enqueue { throw CancellationException("leaving screen") }
        assertFailsWith<CancellationException> { client.get<Amount>("accounts") }
    }
}
