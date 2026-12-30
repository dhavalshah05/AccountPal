package dev.cwd.accountpal.implementation.networking

import dev.cwd.accountpal.implementation.auth.SessionCredentials
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

@Serializable
private class GoogleLoginDto(val idToken: String)

internal class MobileAuthApi(private val client: HttpClient, private val config: ApiConfig) {
    suspend fun login(idToken: String) = exchange("login", idToken = idToken)

    suspend fun renew(refreshToken: String) = exchange("refresh", refreshToken = refreshToken)

    private suspend fun exchange(
        path: String,
        idToken: String? = null,
        refreshToken: String? = null,
    ): ApiResult<SessionCredentials> {
        // Both exchanges start with their own anonymous Spring session.
        val check = client.get(endpoint("csrf"))
        if (!check.status.isSuccess()) return ApiResult.Failure(check.httpError())
        val anonymousCookie = check.sessionCookie() ?: return invalidResponse()
        val token = check.body<CsrfToken>().token
        if (token.isBlank()) return invalidResponse()

        val response = client.post(endpoint(path)) {
            header(HttpHeaders.Cookie, "JSESSIONID=$anonymousCookie")
            header("X-CSRF-TOKEN", token)
            if (refreshToken != null) bearerAuth(refreshToken)
            if (idToken != null) {
                contentType(ContentType.Application.Json)
                setBody(GoogleLoginDto(idToken))
            }
        }
        if (!response.status.isSuccess()) return ApiResult.Failure(response.httpError())
        if (response.status != HttpStatusCode.NoContent) return invalidResponse()
        val cookie = response.sessionCookie() ?: return invalidResponse()
        val refresh = response.headers["X-AccountPal-Refresh"]
        if (refresh.isNullOrBlank()) return invalidResponse()
        return ApiResult.Success(SessionCredentials(cookie, refresh))
    }

    private fun endpoint(path: String) = URLBuilder(config.baseUrl).appendPathSegments(path).build()

    private fun HttpResponse.sessionCookie(): String? =
        headers.getAll(HttpHeaders.SetCookie).orEmpty()
            .map { it.substringBefore(';').trim() }
            .lastOrNull { it.startsWith("JSESSIONID=") }
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }

    private fun invalidResponse() = ApiResult.Failure(ApiError.InvalidResponse)
}
