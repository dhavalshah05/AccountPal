package dev.cwd.accountpal.implementation.auth

internal class SessionCredentials(val cookie: String, val refreshToken: String)

internal interface SessionStorage {
    suspend fun read(): SessionCredentials?
    suspend fun save(credentials: SessionCredentials)
    suspend fun clear()
}
