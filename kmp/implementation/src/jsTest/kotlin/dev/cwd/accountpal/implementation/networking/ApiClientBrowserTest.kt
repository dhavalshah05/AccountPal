package dev.cwd.accountpal.implementation.networking

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class ApiClientBrowserTest {
    @Test
    fun relativeApiBaseUsesTheWebAppsOrigin() = runTest {
        val origin: String = js("window.location.origin")
        val engine = MockEngine { request ->
            assertEquals("$origin/api/mobile/profile", request.url.toString())
            respond("ok")
        }
        val client = ApiClient(ApiConfig("/api/mobile/"), onSessionExpired = {}, engine)
        try {
            assertEquals(ApiResult.Success("ok"), client.get<String>("profile"))
        } finally {
            client.close()
            engine.close()
        }
    }
}
