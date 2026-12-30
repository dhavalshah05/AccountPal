package dev.cwd.accountpal.api.auth

import dev.cwd.accountpal.api.common.RepositoryResult

enum class GoogleSignInError { TOKEN_REJECTED }

interface GoogleSignInRepository {
    /** Exchanges a one-time Google ID token, then restores the profile through AuthRepository. */
    suspend fun signIn(idToken: String): RepositoryResult<Unit, GoogleSignInError>
}
