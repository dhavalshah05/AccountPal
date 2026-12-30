package dev.cwd.accountpal.api.auth

import dev.cwd.accountpal.api.common.RepositoryResult
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val authState: StateFlow<AuthState>

    /** Check the current session on startup, after sign-in or when retrying a failed check. */
    suspend fun restoreSession()

    /** An expired session counts as success. Other failures preserve the last confirmed state. */
    suspend fun logout(): RepositoryResult<Unit, Nothing>
}
