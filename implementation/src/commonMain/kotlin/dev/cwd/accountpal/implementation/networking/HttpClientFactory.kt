package dev.cwd.accountpal.implementation.networking

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.http.ContentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

internal object HttpClientFactory {
    val jsonFormat = Json { ignoreUnknownKeys = true }

    fun create(config: ApiConfig, engine: HttpClientEngine? = null): HttpClient {
        val configure: HttpClientConfig<*>.() -> Unit = {
            followRedirects = false
            expectSuccess = false
            install(ContentNegotiation) { json(jsonFormat) }
            install(HttpTimeout) { requestTimeoutMillis = config.requestTimeoutMillis }
            defaultRequest { accept(ContentType.Application.Json) }
        }
        return if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
    }
}
