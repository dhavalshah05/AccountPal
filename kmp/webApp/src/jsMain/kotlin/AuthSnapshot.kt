@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.api.common.CommonError

@JsExport
sealed class AuthSnapshot {
    object Loading : AuthSnapshot()
    object SignedOut : AuthSnapshot()
    object SetupRequired : AuthSnapshot()

    class SignedIn internal constructor(user: User) : AuthSnapshot() {
        val googleId = user.googleId
        val email = user.email
    }

    class Error internal constructor(error: CommonError) : AuthSnapshot() {
        val error = WebCommonError.valueOf(error.name)
    }
}

internal fun AuthState.toSnapshot(): AuthSnapshot = when (this) {
    AuthState.Loading -> AuthSnapshot.Loading
    AuthState.SignedOut -> AuthSnapshot.SignedOut
    AuthState.SetupRequired -> AuthSnapshot.SetupRequired
    is AuthState.SignedIn -> AuthSnapshot.SignedIn(user)
    is AuthState.Error -> AuthSnapshot.Error(error)
}
