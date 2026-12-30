package dev.cwd.accountpal.implementation.networking

import dev.cwd.accountpal.api.common.CommonError

internal sealed interface ApiError {
    data class Http(val status: Int, val code: String? = null) : ApiError
    data object NetworkUnavailable : ApiError
    data object Timeout : ApiError
    data object InvalidResponse : ApiError
    data object Unknown : ApiError
}

internal fun ApiError.toCommonError(): CommonError = when (this) {
    ApiError.NetworkUnavailable -> CommonError.NETWORK_UNAVAILABLE
    ApiError.Timeout -> CommonError.TIMEOUT
    ApiError.InvalidResponse, ApiError.Unknown -> CommonError.UNKNOWN
    is ApiError.Http -> when (status) {
        401 -> CommonError.UNAUTHORIZED
        in 500..599 -> CommonError.SERVER_ERROR
        else -> CommonError.UNKNOWN
    }
}
