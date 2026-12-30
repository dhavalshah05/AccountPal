package dev.cwd.accountpal.implementation.networking

import dev.cwd.accountpal.implementation.auth.SessionCredentials
import dev.cwd.accountpal.implementation.auth.SessionStorage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class MobileSessionManager(
    private val storage: SessionStorage,
    private val api: MobileAuthApi,
    private val onSessionExpired: () -> Unit,
) {
    private class Session(val credentials: SessionCredentials, val login: Any = Any())

    private val lock = Mutex()
    private var loaded = false
    private var current: Session? = null

    suspend fun login(idToken: String): ApiResult<Unit> = lock.withLock {
        when (val result = api.login(idToken)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                save(Session(result.data))
                ApiResult.Success(Unit)
            }
        }
    }

    suspend fun <T> execute(logout: Boolean, request: suspend (String) -> ApiResult<T>): ApiResult<T> {
        var session = lock.withLock { loadSession() } ?: return unauthorized()
        var result = request(session.credentials.cookie)
        if (result.isUnauthorized()) {
            session = when (val renewed = renew(session)) {
                is ApiResult.Failure -> return renewed
                is ApiResult.Success -> renewed.data
            }
            result = request(session.credentials.cookie)
        }
        if (result.isUnauthorized() || (logout && result is ApiResult.Success)) {
            lock.withLock {
                if (current === session || (logout && current?.login === session.login)) clear()
            }
        }
        return result
    }

    private suspend fun loadSession(): Session? {
        if (!loaded) {
            current = storage.read()?.let(::Session)
            loaded = true
        }
        return current
    }

    private suspend fun renew(sent: Session): ApiResult<Session> = lock.withLock {
        // Never replay a previous user's request after logout or a new login.
        val active = current ?: return unauthorized()
        if (active.login !== sent.login) return unauthorized()
        if (active !== sent) return ApiResult.Success(active)
        when (val result = api.renew(sent.credentials.refreshToken)) {
            is ApiResult.Success -> {
                val renewed = Session(result.data, sent.login)
                save(renewed)
                ApiResult.Success(renewed)
            }
            is ApiResult.Failure -> {
                if (result.isUnauthorized()) clear()
                result
            }
        }
    }

    private suspend fun save(session: Session) = withContext(NonCancellable) {
        storage.save(session.credentials)
        current = session
        loaded = true
    }

    private suspend fun clear() = withContext(NonCancellable) {
        storage.clear()
        current = null
        onSessionExpired()
    }

    private fun unauthorized() = ApiResult.Failure(ApiError.Http(401))
}

internal fun ApiResult<*>.isUnauthorized(): Boolean =
    this is ApiResult.Failure && (error as? ApiError.Http)?.status == 401
