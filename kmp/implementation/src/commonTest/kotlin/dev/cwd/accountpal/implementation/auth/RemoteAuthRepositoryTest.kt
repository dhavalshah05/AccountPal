package dev.cwd.accountpal.implementation.auth

import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class RemoteAuthRepositoryTest {
    private val engine = MockEngine.Queue()
    private val session = SessionState()
    private val client = ApiClient(
        config = ApiConfig("https://example.test/api/mobile/"),
        onSessionExpired = session::signOut,
        engine = engine,
    )
    private val repository: AuthRepository = RemoteAuthRepository(client, session)
    private val signedIn = AuthState.SignedIn(User("123", "user@example.test"))
    private val profile = """{"googleId":"123","email":"user@example.test","setupRequired":false}"""

    @AfterTest
    fun close() {
        client.close()
        engine.close()
    }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private suspend fun restoreProfile(body: String = profile) {
        engine.enqueue { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/mobile/profile", request.url.encodedPath)
            assertEquals(AuthState.Loading, repository.authState.value)
            json(body)
        }
        repository.restoreSession()
    }

    private fun csrf(authenticated: Boolean = true) {
        engine.enqueue { request ->
            assertEquals("/api/mobile/csrf", request.url.encodedPath)
            json("""{"token":"csrf-token","authenticated":$authenticated}""")
        }
    }

    @Test
    fun startsLoadingAndRestoresCurrentUser() = runTest {
        assertEquals(AuthState.Loading, repository.authState.value)
        restoreProfile()
        assertEquals(signedIn, repository.authState.value)
    }

    @Test
    fun emailCanBeNullOrAbsent() = runTest {
        val expected = AuthState.SignedIn(User("123", null))
        restoreProfile("""{"googleId":"123","email":null,"setupRequired":false}""")
        assertEquals(expected, repository.authState.value)
        restoreProfile("""{"googleId":"123","setupRequired":false}""")
        assertEquals(expected, repository.authState.value)
    }

    @Test
    fun incompleteProfilesCannotOpenTheLedger() = runTest {
        for (body in listOf(
            """{"setupRequired":false}""",
            """{"googleId":"","setupRequired":false}""",
            """{"googleId":"123"}""",
        )) {
            restoreProfile(body)
            assertEquals(AuthState.Error(CommonError.UNKNOWN), repository.authState.value)
        }
    }

    @Test
    fun requiredSetupBlocksLedgerAccess() = runTest {
        restoreProfile("""{"googleId":"123","setupRequired":true}""")
        assertEquals(AuthState.SetupRequired, repository.authState.value)
    }

    @Test
    fun expiredProfileSignsOut() = runTest {
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        repository.restoreSession()
        assertEquals(AuthState.SignedOut, repository.authState.value)
    }

    @Test
    fun offlineStartupCanRetryAndRestoreSession() = runTest {
        engine.enqueue { throw IOException("offline") }
        repository.restoreSession()
        assertEquals(AuthState.Error(CommonError.NETWORK_UNAVAILABLE), repository.authState.value)
        restoreProfile()
        assertEquals(signedIn, repository.authState.value)
    }

    @Test
    fun retryAfterTimeoutCanConfirmSessionExpired() = runTest {
        engine.enqueue { throw HttpRequestTimeoutException(it) }
        repository.restoreSession()
        assertEquals(AuthState.Error(CommonError.TIMEOUT), repository.authState.value)
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        repository.restoreSession()
        assertEquals(AuthState.SignedOut, repository.authState.value)
    }

    @Test
    fun serverFailureDoesNotMeanSignedOut() = runTest {
        engine.enqueue { respond("", HttpStatusCode.ServiceUnavailable) }
        repository.restoreSession()
        assertEquals(AuthState.Error(CommonError.SERVER_ERROR), repository.authState.value)
    }

    @Test
    fun logoutUsesCsrfAndClearsUser() = runTest {
        restoreProfile()
        csrf()
        engine.enqueue { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/mobile/logout", request.url.encodedPath)
            assertEquals("csrf-token", request.headers["X-CSRF-TOKEN"])
            respond("", HttpStatusCode.NoContent)
        }
        assertEquals(RepositoryResult.Success(Unit), repository.logout())
        assertEquals(AuthState.SignedOut, repository.authState.value)
    }

    @Test
    fun expiredSessionDuringLogoutCountsAsSuccess() = runTest {
        restoreProfile()
        csrf()
        engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
        assertEquals(RepositoryResult.Success(Unit), repository.logout())
        assertEquals(AuthState.SignedOut, repository.authState.value)
    }

    @Test
    fun anonymousCsrfResponseCompletesLogoutWithoutPosting() = runTest {
        restoreProfile()
        csrf(authenticated = false)
        assertEquals(RepositoryResult.Success(Unit), repository.logout())
        assertEquals(AuthState.SignedOut, repository.authState.value)
        assertEquals(2, engine.requestHistory.size)
    }

    @Test
    fun failedLogoutPreservesUserAndReturnsTheCause() = runTest {
        restoreProfile()
        engine.enqueue { throw IOException("offline") }
        assertLogoutFailure(CommonError.NETWORK_UNAVAILABLE)
        csrf()
        engine.enqueue { throw HttpRequestTimeoutException(it) }
        assertLogoutFailure(CommonError.TIMEOUT)
        csrf()
        engine.enqueue { respond("", HttpStatusCode.InternalServerError) }
        assertLogoutFailure(CommonError.SERVER_ERROR)
    }

    private suspend fun assertLogoutFailure(error: CommonError) {
        assertEquals(RepositoryResult.CommonFailure(error), repository.logout())
        assertEquals(signedIn, repository.authState.value)
    }

    @Test
    fun repeatedExpiryFromOtherRequestsLeavesSessionSignedOut() = runTest {
        restoreProfile()
        repeat(2) {
            engine.enqueue { respond("", HttpStatusCode.Unauthorized) }
            client.get<Unit>("accounts")
            assertEquals(AuthState.SignedOut, repository.authState.value)
        }
    }

    @Test
    fun expiredSessionCannotBeReopenedByPendingProfileResponse() = runTest {
        val requested = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        engine.enqueue {
            requested.complete(Unit)
            resume.await()
            json(profile)
        }
        val restore = launch { repository.restoreSession() }
        requested.await()
        session.signOut()
        resume.complete(Unit)
        restore.join()
        assertEquals(AuthState.SignedOut, repository.authState.value)
    }

    @Test
    fun cancelledRestorePropagatesAndRestoresPreviousState() = runTest {
        restoreProfile()
        engine.enqueue { throw CancellationException("closed") }
        assertFailsWith<CancellationException> { repository.restoreSession() }
        assertEquals(signedIn, repository.authState.value)
    }

    @Test
    fun cancelledLogoutPropagatesAndPreservesUser() = runTest {
        restoreProfile()
        csrf()
        engine.enqueue { throw CancellationException("closed") }
        assertFailsWith<CancellationException> { repository.logout() }
        assertEquals(signedIn, repository.authState.value)
    }
}
