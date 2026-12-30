package dev.cwd.accountpal.ui

import dev.cwd.accountpal.api.common.CommonError

internal fun CommonError.message(): String = when (this) {
    CommonError.NETWORK_UNAVAILABLE -> "Check your internet connection and try again."
    CommonError.TIMEOUT -> "The request timed out. Please try again."
    CommonError.SERVER_ERROR -> "AccountPal is temporarily unavailable. Please try again later."
    CommonError.UNAUTHORIZED -> "Your session expired. Please sign in again."
    CommonError.UNKNOWN -> "Something went wrong. Please try again."
}
