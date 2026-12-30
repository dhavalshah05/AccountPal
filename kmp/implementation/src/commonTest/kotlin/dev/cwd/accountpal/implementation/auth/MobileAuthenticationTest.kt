package dev.cwd.accountpal.implementation.auth

import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.GoogleSignInError
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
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
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class MobileAuthenticationTest {
    private class Storage : SessionStorage {
        var saved: SessionCredentials? = null
        override suspend fun read() = saved
        override suspend fun save(credentials: SessionCredentials) { saved = credentials }
        override suspend fun clear() { saved = null }
    }

    private val storage = Storage()
    private val session = SessionState()
    private val engine = MockEngine.Queue()
    private val client = ApiClient(ApiConfig("https://example.test/api/mobile/"), session::signOut, engine, storage)
    private val auth = RemoteAuthRepository(client, session)
    private val profile = """{"googleId":"123","setupRequired":false}"""
    private val signedIn = AuthState.SignedIn(User("123", null))
    private val expired = SessionCredentials("old", "refresh")

    @AfterTest
    fun close() {
        client.close()
        engine.close()
    }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private fun anonymousCsrf() {
        engine.enqueue { request ->
            assertEquals("/api/mobile/csrf", request.url.encodedPath)
            assertNull(request.headers[HttpHeaders.Cookie])
            assertNull(request.headers[HttpHeaders.Authorization])
            respond("""{"token":"csrf","authenticated":false}""", headers = headersOf(
                HttpHeaders.ContentType to listOf("application/json"),
                HttpHeaders.SetCookie to listOf("JSESSIONID=anonymous; HttpOnly; Secure"),
            ))
        }
    }

    private fun exchange(path: String, status: HttpStatusCode = HttpStatusCode.NoContent) {
        anonymousCsrf()
        engine.enqueue { request ->
            assertEquals("/api/mobile/$path", request.url.encodedPath)
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("JSESSIONID=anonymous", request.headers[HttpHeaders.Cookie])
            assertEquals("csrf", request.headers["X-CSRF-TOKEN"])
            if (path == "login") {
                assertNull(request.headers[HttpHeaders.Authorization])
                assertEquals("""{"idToken":"google"}""", request.body.toByteArray().decodeToString())
            } else {
                assertEquals("Bearer refresh", request.headers[HttpHeaders.Authorization])
            }
            respond("", status, headersOf(
                HttpHeaders.SetCookie to listOf("other=x", "JSESSIONID=new; Path=/; HttpOnly"),
                "X-AccountPal-Refresh" to listOf("next"),
            ))
        }
    }

    private fun profileResponse(body: String = profile) {
        engine.enqueue { request ->
            assertEquals("/api/mobile/profile", request.url.encodedPath)
            assertEquals("JSESSIONID=new", request.headers[HttpHeaders.Cookie])
            assertNull(request.headers[HttpHeaders.Authorization])
            json(body)
        }
    }

    private fun rejected() {
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
    }

    @Test
    fun freshInstallIsSignedOutWithoutNetwork() = runTest {
        auth.restoreSession()
        assertEquals(AuthState.SignedOut, auth.authState.value)
        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun loginStoresBothCredentialsAndChecksProfile() = runTest {
        auth.restoreSession()
        exchange("login")
        profileResponse()
        assertIs<RepositoryResult.Success<Unit>>(auth.signIn("google"))
        assertEquals("new", storage.saved?.cookie)
        assertEquals("next", storage.saved?.refreshToken)
        assertEquals(signedIn, auth.authState.value)
    }

    @Test
    fun rejectedGoogleTokenDoesNotAttemptRenewal() = runTest {
        auth.restoreSession()
        exchange("login", HttpStatusCode.Unauthorized)
        assertEquals(RepositoryResult.Failure(GoogleSignInError.TOKEN_REJECTED), auth.signIn("google"))
        assertEquals(AuthState.SignedOut, auth.authState.value)
        assertNull(storage.saved)
        assertEquals(2, engine.requestHistory.size)
    }

    @Test
    fun incompleteExchangeDoesNotPersistAPartialSession() = runTest {
        anonymousCsrf()
        engine.enqueue { respond("", HttpStatusCode.NoContent, headersOf("Set-Cookie", "JSESSIONID=new")) }
        assertEquals(RepositoryResult.CommonFailure(CommonError.UNKNOWN), auth.signIn("google"))
        assertNull(storage.saved)
    }

    @Test
    fun profileFailureAfterLoginRetriesWithoutAnotherGooglePrompt() = runTest {
        exchange("login")
        engine.enqueue { throw IOException("offline") }
        auth.signIn("google")
        assertEquals(AuthState.Error(CommonError.NETWORK_UNAVAILABLE), auth.authState.value)
        assertEquals("next", storage.saved?.refreshToken)
        profileResponse()
        auth.restoreSession()
        assertEquals(signedIn, auth.authState.value)
    }

    @Test
    fun coldStartWithExpiredCookieRotatesThenChecksSetup() = runTest {
        storage.saved = expired
        rejected()
        exchange("refresh")
        profileResponse("""{"googleId":"123","setupRequired":true}""")
        auth.restoreSession()
        assertEquals("next", storage.saved?.refreshToken)
        assertEquals(AuthState.SetupRequired, auth.authState.value)
    }

    @Test
    fun rejectedRenewalClearsCredentials() = runTest {
        storage.saved = expired
        rejected()
        exchange("refresh", HttpStatusCode.Unauthorized)
        auth.restoreSession()
        assertEquals(AuthState.SignedOut, auth.authState.value)
        assertNull(storage.saved)
    }

    @Test
    fun unavailableRenewalPreservesCredentialsForRetry() = runTest {
        storage.saved = expired
        rejected()
        exchange("refresh", HttpStatusCode.ServiceUnavailable)
        auth.restoreSession()
        assertEquals(AuthState.Error(CommonError.SERVER_ERROR), auth.authState.value)
        assertEquals(expired, storage.saved)
    }

    @Test
    fun secondUnauthorizedResponseStopsRecovery() = runTest {
        storage.saved = expired
        rejected()
        exchange("refresh")
        rejected()
        auth.restoreSession()
        assertEquals(AuthState.SignedOut, auth.authState.value)
        assertNull(storage.saved)
        assertEquals(4, engine.requestHistory.size)
    }

    @Test
    fun concurrentRequestsExchangeOneTokenOnly() = runTest {
        storage.saved = expired
        val bothSent = CompletableDeferred<Unit>()
        engine.enqueue {
            bothSent.await()
            respond("", HttpStatusCode.Unauthorized)
        }
        engine.enqueue {
            bothSent.complete(Unit)
            respond("", HttpStatusCode.Unauthorized)
        }
        exchange("refresh")
        repeat(2) {
            engine.enqueue { request ->
                assertEquals("JSESSIONID=new", request.headers[HttpHeaders.Cookie])
                json("42")
            }
        }
        val first = async { client.get<Int>("accounts") }
        val second = async { client.get<Int>("transactions") }
        assertEquals(ApiResult.Success(42), first.await())
        assertEquals(ApiResult.Success(42), second.await())
        assertEquals(6, engine.requestHistory.size)
    }

    @Test
    fun delayedUnauthorizedResponseCannotRenewAfterLogoutAndNewSignIn() = runTest {
        storage.saved = expired
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        engine.enqueue {
            started.complete(Unit)
            release.await()
            respond("", HttpStatusCode.Unauthorized)
        }
        val previous = async { client.get<Int>("accounts") }
        started.await()
        engine.enqueue { json("""{"token":"csrf","authenticated":true}""") }
        engine.enqueue { respond("", HttpStatusCode.NoContent) }
        auth.logout()
        exchange("login")
        profileResponse()
        auth.signIn("google")
        release.complete(Unit)
        assertEquals(ApiResult.Failure(ApiError.Http(401)), previous.await())
        assertEquals(signedIn, auth.authState.value)
        assertEquals("next", storage.saved?.refreshToken)
    }

    @Test
    fun anonymousWriteCheckRenewsAndFetchesFreshCsrfBeforePosting() = runTest {
        storage.saved = expired
        engine.enqueue { json("""{"token":"unused","authenticated":false}""") }
        exchange("refresh")
        engine.enqueue { request ->
            assertEquals("JSESSIONID=new", request.headers[HttpHeaders.Cookie])
            json("""{"token":"fresh","authenticated":true}""")
        }
        engine.enqueue { request ->
            assertEquals("/api/mobile/accounts", request.url.encodedPath)
            assertEquals("fresh", request.headers["X-CSRF-TOKEN"])
            assertEquals("JSESSIONID=new", request.headers[HttpHeaders.Cookie])
            assertNull(request.headers[HttpHeaders.Authorization])
            respond("", HttpStatusCode.NoContent)
        }
        assertEquals(ApiResult.Success(Unit), client.post<Unit>("accounts"))
    }

    @Test
    fun ambiguousWriteFailureIsNeverReplayed() = runTest {
        storage.saved = expired
        var posts = 0
        engine.enqueue { json("""{"token":"csrf","authenticated":true}""") }
        engine.enqueue { request ->
            assertEquals(HttpMethod.Post, request.method)
            posts++
            throw IOException("lost response")
        }
        assertEquals(ApiResult.Failure(ApiError.NetworkUnavailable), client.post<Unit>("accounts"))
        assertEquals(1, posts)
        assertEquals(expired, storage.saved)
    }

    @Test
    fun failedLogoutKeepsSessionUntilSuccessfulLogout() = runTest {
        storage.saved = SessionCredentials("new", "next")
        profileResponse()
        auth.restoreSession()
        engine.enqueue { throw IOException("offline") }
        assertIs<RepositoryResult.CommonFailure>(auth.logout())
        assertEquals(signedIn, auth.authState.value)
        assertEquals("next", storage.saved?.refreshToken)
        engine.enqueue { json("""{"token":"csrf","authenticated":true}""") }
        engine.enqueue { respond("", HttpStatusCode.NoContent) }
        assertEquals(RepositoryResult.Success(Unit), auth.logout())
        assertEquals(AuthState.SignedOut, auth.authState.value)
        assertNull(storage.saved)
    }
}
