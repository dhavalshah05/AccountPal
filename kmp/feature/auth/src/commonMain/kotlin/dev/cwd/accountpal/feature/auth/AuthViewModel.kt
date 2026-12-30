package dev.cwd.accountpal.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.GoogleSignInRepository
import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel internal constructor(
    private val repository: AuthRepository,
    private val google: GoogleSignInRepository,
    private val onLogout: suspend () -> Unit,
    dispatcher: CoroutineDispatcher,
) : ViewModel(CoroutineScope(SupervisorJob() + dispatcher)) {
    constructor(
        repository: AuthRepository,
        google: GoogleSignInRepository,
        onLogout: suspend () -> Unit,
    ) : this(repository, google, onLogout, Dispatchers.Main)

    private val mutableState = MutableStateFlow(AuthScreenState())
    val state = mutableState.asStateFlow()
    private var action: Job? = null

    init {
        viewModelScope.launch {
            repository.authState.collect { auth ->
                mutableState.update { it.copy(authState = auth, error = null) }
            }
        }
        if (repository.authState.value == AuthState.Loading) restore()
    }

    fun retry() {
        val auth = repository.authState.value
        if (auth is AuthState.Error || auth == AuthState.SetupRequired) restore()
    }

    private fun restore() {
        if (action?.isActive == true) return
        action = viewModelScope.launch { repository.restoreSession() }
    }

    fun signIn(idToken: String) {
        if (action?.isActive == true || repository.authState.value != AuthState.SignedOut) return
        action = viewModelScope.launch {
            mutableState.update { it.copy(isSigningIn = true, error = null) }
            val error = when (val result = google.signIn(idToken)) {
                is RepositoryResult.Success -> null
                is RepositoryResult.Failure -> AuthError.GoogleRejected
                is RepositoryResult.CommonFailure -> AuthError.RequestFailed(result.error)
            }
            mutableState.update { it.copy(isSigningIn = false, error = error) }
        }
    }

    fun logout() {
        val auth = repository.authState.value
        if (action?.isActive == true || (auth !is AuthState.SignedIn && auth != AuthState.SetupRequired)) return
        action = viewModelScope.launch {
            mutableState.update { it.copy(isLoggingOut = true, error = null) }
            val result = repository.logout()
            if (result is RepositoryResult.Success) onLogout()
            val error = if (result is RepositoryResult.CommonFailure) AuthError.RequestFailed(result.error) else null
            mutableState.update { it.copy(isLoggingOut = false, error = error) }
        }
    }

    fun dismissError() {
        mutableState.update { it.copy(error = null) }
    }
}
