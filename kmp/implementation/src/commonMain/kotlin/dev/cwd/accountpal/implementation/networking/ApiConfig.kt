package dev.cwd.accountpal.implementation.networking

data class ApiConfig(
    val baseUrl: String,
    val requestTimeoutMillis: Long = 30_000,
    val logRequests: Boolean = false,
)
