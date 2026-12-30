package dev.cwd.accountpal.implementation.auth

import dev.cwd.accountpal.api.auth.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

internal class SessionState {
    private val mutableState = MutableStateFlow<AuthState>(AuthState.Loading)
    val state = mutableState.asStateFlow()

    fun beginRestore(): AuthState = mutableState.getAndUpdate { AuthState.Loading }

    fun finishRestore(result: AuthState) {
        // A logout or session expiry while the profile was loading takes precedence.
        mutableState.compareAndSet(AuthState.Loading, result)
    }

    fun signOut() {
        mutableState.value = AuthState.SignedOut
    }
}
