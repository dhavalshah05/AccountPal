package dev.cwd.accountpal.feature.auth

import androidx.lifecycle.ViewModelStore
import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.GoogleSignInError
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.feature.testing.getOrCreate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val signedIn = AuthState.SignedIn(User("42", "me@example.test"))
    private var restores = 0
    private var signIns = 0
    private var logouts = 0
    private var providerClears = 0
    private var restored: AuthState = AuthState.SignedOut
    private val exchange = CompletableDeferred<RepositoryResult<Unit, GoogleSignInError>>()
    private val logoutResult = CompletableDeferred<RepositoryResult<Unit, Nothing>>()
    private val session = MutableStateFlow<AuthState>(AuthState.Loading)
    private val repository = object : AuthRepository, GoogleSignInRepository {
        override val authState = session
        override suspend fun restoreSession() {
            restores++
            session.value = restored
        }
        override suspend fun signIn(idToken: String): RepositoryResult<Unit, GoogleSignInError> {
            signIns++
            assertEquals("google", idToken)
            val result = exchange.await()
            if (result is RepositoryResult.Success) session.value = signedIn
            return result
        }
        override suspend fun logout(): RepositoryResult<Unit, Nothing> {
            logouts++
            val result = logoutResult.await()
            if (result is RepositoryResult.Success) session.value = AuthState.SignedOut
            return result
        }
    }

    private val store = ViewModelStore()
    private lateinit var model: AuthViewModel
    private val state get() = model.state.value

    private fun testModel(test: suspend TestScope.() -> Unit) = runTest {
        model = store.getOrCreate {
            AuthViewModel(repository, repository, { providerClears++ }, StandardTestDispatcher(testScheduler))
        }
        try {
            assertEquals(AuthScreenState(), state)
            runCurrent()
            test()
        } finally {
            store.clear()
        }
    }

    @Test
    fun startupAndRotationRestoreOnlyOnce() = testModel {
        assertSame(model, store.getOrCreate<AuthViewModel> { error("Already created") })
        model.retry()
        runCurrent()
        assertEquals(1, restores)
        assertEquals(AuthState.SignedOut, state.authState)
    }

    @Test
    fun existingSessionIsReusedAndExpiryRemovesWorkspace() = testModel {
        session.value = signedIn
        runCurrent()
        assertEquals(signedIn, state.authState)
        session.value = AuthState.SignedOut
        runCurrent()
        assertEquals(AuthState.SignedOut, state.authState)
    }

    @Test
    fun failedRestoreAndSetupCanRetry() = testModel {
        session.value = AuthState.Error(CommonError.NETWORK_UNAVAILABLE)
        runCurrent()
        restored = AuthState.SetupRequired
        model.retry()
        model.retry()
        runCurrent()
        assertEquals(2, restores)
        assertEquals(AuthState.SetupRequired, state.authState)
        restored = signedIn
        model.retry()
        runCurrent()
        assertEquals(signedIn, state.authState)
    }

    @Test
    fun repeatedSignInIsIgnoredUntilExchangeCompletes() = testModel {
        model.signIn("google")
        model.signIn("google")
        runCurrent()
        assertTrue(state.isSigningIn)
        assertEquals(1, signIns)
        exchange.complete(RepositoryResult.Success(Unit))
        runCurrent()
        assertEquals(AuthScreenState(signedIn), state)
    }

    @Test
    fun rejectsBadTokenAndAllowsDismissingError() = testModel {
        exchange.complete(RepositoryResult.Failure(GoogleSignInError.TOKEN_REJECTED))
        model.signIn("google")
        runCurrent()
        assertEquals(AuthError.GoogleRejected, state.error)
        assertFalse(state.isSigningIn)
        model.dismissError()
        assertNull(state.error)
    }

    @Test
    fun signInNetworkFailureStaysOnLogin() = testModel {
        exchange.complete(RepositoryResult.CommonFailure(CommonError.TIMEOUT))
        model.signIn("google")
        runCurrent()
        assertEquals(AuthState.SignedOut, state.authState)
        assertEquals(AuthError.RequestFailed(CommonError.TIMEOUT), state.error)
    }

    @Test
    fun logoutClearsProviderOnlyAfterSuccess() = testModel {
        session.value = AuthState.SetupRequired
        runCurrent()
        model.logout()
        model.logout()
        runCurrent()
        assertTrue(state.isLoggingOut)
        assertEquals(1, logouts)
        assertEquals(0, providerClears)
        logoutResult.complete(RepositoryResult.Success(Unit))
        runCurrent()
        assertEquals(1, providerClears)
        assertEquals(AuthScreenState(AuthState.SignedOut), state)
    }

    @Test
    fun failedLogoutPreservesWorkspace() = testModel {
        session.value = signedIn
        runCurrent()
        logoutResult.complete(RepositoryResult.CommonFailure(CommonError.SERVER_ERROR))
        model.logout()
        runCurrent()
        assertEquals(0, providerClears)
        assertEquals(signedIn, state.authState)
        assertEquals(AuthError.RequestFailed(CommonError.SERVER_ERROR), state.error)
        assertFalse(state.isLoggingOut)
    }
}
