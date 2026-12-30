package dev.cwd.accountpal.implementation.networking

import dev.cwd.accountpal.api.common.CommonError
import kotlin.test.Test
import kotlin.test.assertEquals

class ApiErrorTest {
    @Test
    fun mapsTransportFailuresToCommonErrors() {
        assertEquals(CommonError.NETWORK_UNAVAILABLE, ApiError.NetworkUnavailable.toCommonError())
        assertEquals(CommonError.TIMEOUT, ApiError.Timeout.toCommonError())
        assertEquals(CommonError.UNKNOWN, ApiError.InvalidResponse.toCommonError())
        assertEquals(CommonError.UNKNOWN, ApiError.Unknown.toCommonError())
    }

    @Test
    fun mapsUnauthorizedAndServerErrorsWithoutGuessingBusinessRules() {
        assertEquals(CommonError.UNAUTHORIZED, ApiError.Http(401).toCommonError())
        assertEquals(CommonError.SERVER_ERROR, ApiError.Http(500).toCommonError())
        assertEquals(CommonError.SERVER_ERROR, ApiError.Http(503).toCommonError())
        assertEquals(CommonError.UNKNOWN, ApiError.Http(403).toCommonError())
        assertEquals(CommonError.UNKNOWN, ApiError.Http(409, "NEW_CODE").toCommonError())
    }
}
