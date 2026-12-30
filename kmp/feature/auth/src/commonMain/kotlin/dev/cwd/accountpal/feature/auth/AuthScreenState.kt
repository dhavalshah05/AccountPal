package dev.cwd.accountpal.feature.auth

import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.common.CommonError

data class AuthScreenState(
    val authState: AuthState = AuthState.Loading,
    val isSigningIn: Boolean = false,
    val isLoggingOut: Boolean = false,
    val error: AuthError? = null,
)

sealed interface AuthError {
    data object GoogleRejected : AuthError
    data class RequestFailed(val cause: CommonError) : AuthError
}
