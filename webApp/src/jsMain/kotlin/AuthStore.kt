@file:OptIn(ExperimentalJsExport::class)

import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.AppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig

@JsExport
typealias AuthStore = ScreenStore<AuthSnapshot, AuthActions>

@JsExport
fun createAuthStore(): AuthStore {
    val dependencies = AppDependencies(ApiConfig("/api/mobile/"))
    val repository = dependencies.authRepository
    return screenStore(
        state = repository.authState,
        actions = AuthActions(repository),
        onClose = dependencies::close,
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
