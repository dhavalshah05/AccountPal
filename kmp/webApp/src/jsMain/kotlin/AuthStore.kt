@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.common.RepositoryResult

@JsExport
typealias AuthStore = ScreenStore<AuthSnapshot, AuthActions>

internal fun createAuthStore(repository: AuthRepository): AuthStore {
    return screenStore(
        state = repository.authState,
        actions = AuthActions(repository),
        onClose = {},
        toSnapshot = AuthState::toSnapshot,
    )
}

@JsExport
class AuthActions internal constructor(private val repository: AuthRepository) {
    suspend fun restoreSession() = repository.restoreSession()

    suspend fun logout(): WebCommonError? = when (val result = repository.logout()) {
        is RepositoryResult.Success -> null
        is RepositoryResult.CommonFailure -> WebCommonError.valueOf(result.error.name)
        is RepositoryResult.Failure -> result.error
    }
}
