package dev.cwd.accountpal.implementation.networking

import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.ContentConvertException
import io.ktor.util.PlatformUtils
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

internal suspend fun <T> safeApiCall(call: suspend () -> ApiResult<T>): ApiResult<T> {
    return try {
        call()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ApiResult.Failure(error.toApiError())
    } catch (error: Error) {
        // Ktor's JS engine wraps rejected browser fetch promises in a Kotlin Error.
        if (!PlatformUtils.IS_BROWSER || error.message != "Fail to fetch") throw error
        ApiResult.Failure(ApiError.NetworkUnavailable)
    }
}

private fun Exception.toApiError(): ApiError = when (this) {
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> ApiError.Timeout
    is IOException -> ApiError.NetworkUnavailable
    is ContentConvertException, is SerializationException, is NoTransformationFoundException -> ApiError.InvalidResponse
    else -> ApiError.Unknown
}

@Serializable
private data class ErrorResponse(val code: String? = null)

internal suspend fun HttpResponse.httpError(): ApiError.Http {
    val text = bodyAsText()
    val code = try {
        HttpClientFactory.jsonFormat.decodeFromString<ErrorResponse>(text).code
    } catch (_: SerializationException) {
        null
    }
    return ApiError.Http(status.value, code)
}
