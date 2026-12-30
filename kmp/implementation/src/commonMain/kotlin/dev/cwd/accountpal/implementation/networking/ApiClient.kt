package dev.cwd.accountpal.implementation.networking

import dev.cwd.accountpal.implementation.auth.SessionStorage
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess

internal class ApiClient(
    private val config: ApiConfig,
    private val onSessionExpired: () -> Unit,
    engine: HttpClientEngine? = null,
    storage: SessionStorage? = null,
) : AutoCloseable {
    private val client = HttpClientFactory.create(config, engine)
    private val mobile = storage?.let {
        MobileSessionManager(it, MobileAuthApi(client, config), onSessionExpired)
    }

    suspend fun signIn(idToken: String): ApiResult<Unit> = safeApiCall {
        checkNotNull(mobile).login(idToken)
    }

    private suspend fun <T> authenticated(
        path: String,
        request: suspend (String?) -> ApiResult<T>,
    ): ApiResult<T> = safeApiCall {
        if (mobile != null) return@safeApiCall mobile.execute(path == "logout", request)
        val result = request(null)
        if (result.isUnauthorized()) onSessionExpired()
        result
    }

    suspend inline fun <reified Response> get(
        path: String,
        query: Map<String, String?> = emptyMap(),
    ): ApiResult<Response> = authenticated(path) { cookie ->
        val response = client.get(endpoint(path, query)) { sessionCookie(cookie) }
        readResponse<Response>(response)
    }

    suspend inline fun <reified Request : Any, reified Response> post(
        path: String,
        body: Request,
    ): ApiResult<Response> = postWithCsrf(path) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    suspend inline fun <reified Response> post(path: String): ApiResult<Response> =
        postWithCsrf(path) {}

    private suspend inline fun <reified Response> postWithCsrf(
        path: String,
        noinline setRequestBody: HttpRequestBuilder.() -> Unit,
    ): ApiResult<Response> = authenticated(path) { cookie ->
        val url = endpoint(path, emptyMap())
        val first = when (val result = sendPost(url, cookie, setRequestBody)) {
            is ApiResult.Failure -> return@authenticated result
            is ApiResult.Success -> result.data
        }
        // Spring rejects a stale CSRF token with an empty 403 before running the controller.
        if (first.status != HttpStatusCode.Forbidden || first.bodyAsText().isNotEmpty()) {
            return@authenticated readResponse<Response>(first)
        }
        when (val retry = sendPost(url, cookie, setRequestBody)) {
            is ApiResult.Failure -> retry
            is ApiResult.Success -> readResponse<Response>(retry.data)
        }
    }

    private suspend fun sendPost(
        url: Url,
        cookie: String?,
        setRequestBody: HttpRequestBuilder.() -> Unit,
    ): ApiResult<HttpResponse> {
        val check = client.get(endpoint("csrf", emptyMap())) { sessionCookie(cookie) }
        val token = when (val result = readResponse<CsrfToken>(check)) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.data
        }
        if (!token.authenticated) return ApiResult.Failure(ApiError.Http(401))
        if (token.token.isBlank()) return ApiResult.Failure(ApiError.InvalidResponse)

        val response = client.post(url) {
            sessionCookie(cookie)
            header("X-CSRF-TOKEN", token.token)
            setRequestBody()
        }
        return ApiResult.Success(response)
    }

    private suspend inline fun <reified T> readResponse(response: HttpResponse): ApiResult<T> {
        if (config.logRequests) println("AccountPal ${response.request.method.value} ${response.status.value}")
        return when {
            response.status == HttpStatusCode.Unauthorized -> ApiResult.Failure(ApiError.Http(401))
            response.status.isSuccess() -> ApiResult.Success(response.body<T>())
            else -> ApiResult.Failure(response.httpError())
        }
    }

    private fun HttpRequestBuilder.sessionCookie(cookie: String?) {
        if (cookie != null) header(HttpHeaders.Cookie, "JSESSIONID=$cookie")
    }

    private fun endpoint(path: String, query: Map<String, String?>): Url {
        val url = URLBuilder(config.baseUrl)
        url.appendPathSegments(path)
        for ((name, value) in query) {
            if (value != null) url.parameters.append(name, value)
        }
        return url.build()
    }

    override fun close() = client.close()
}
