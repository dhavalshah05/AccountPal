package dev.cwd.accountpal.implementation.auth

import dev.cwd.accountpal.api.auth.AuthRepository
import dev.cwd.accountpal.api.auth.AuthState
import dev.cwd.accountpal.api.common.CommonError
import dev.cwd.accountpal.api.common.RepositoryResult
import dev.cwd.accountpal.implementation.auth.dto.UserDto
import dev.cwd.accountpal.implementation.auth.dto.toDomain
import dev.cwd.accountpal.implementation.networking.ApiClient
import dev.cwd.accountpal.implementation.networking.ApiError
import dev.cwd.accountpal.implementation.networking.ApiResult
import dev.cwd.accountpal.implementation.networking.toCommonError
import kotlinx.coroutines.CancellationException

internal class RemoteAuthRepository(
    private val apiClient: ApiClient,
    private val sessionState: SessionState,
) : AuthRepository {
    override val authState = sessionState.state

    override suspend fun restoreSession() {
        val previous = sessionState.beginRestore()
        try {
            val state = when (val result = apiClient.get<UserDto>("profile")) {
                is ApiResult.Success -> profileState(result.data)
                is ApiResult.Failure -> failureState(result.error)
            }
            sessionState.finishRestore(state)
        } catch (cancelled: CancellationException) {
            sessionState.finishRestore(previous)
            throw cancelled
        }
    }

    private fun profileState(profile: UserDto): AuthState {
        val user = profile.toDomain() ?: return AuthState.Error(CommonError.UNKNOWN)
        if (profile.setupRequired) return AuthState.SetupRequired
        return AuthState.SignedIn(user)
    }

    private fun failureState(error: ApiError): AuthState {
        val commonError = error.toCommonError()
        if (commonError == CommonError.UNAUTHORIZED) return AuthState.SignedOut
        return AuthState.Error(commonError)
    }

    override suspend fun logout(): RepositoryResult<Unit, Nothing> {
        val result = apiClient.post<Unit>("logout")
        if (result is ApiResult.Failure) {
            val error = result.error.toCommonError()
            if (error != CommonError.UNAUTHORIZED) return RepositoryResult.CommonFailure(error)
        }
        sessionState.signOut()
        return RepositoryResult.Success(Unit)
    }
}
