package dev.cwd.accountpal.api.auth

import dev.cwd.accountpal.api.common.CommonError

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data object SetupRequired : AuthState
    data class SignedIn(val user: User) : AuthState
    data class Error(val error: CommonError) : AuthState
}
