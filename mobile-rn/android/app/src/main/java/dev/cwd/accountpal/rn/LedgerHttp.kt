package dev.cwd.accountpal.rn

import android.content.Context
import org.json.JSONObject
import java.net.HttpCookie
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class Reply(val status: Int, val text: String)

object LedgerHttp {
    // The UI and SMS worker share one rotating credential. Only one may exchange it at a time.
    @Synchronized
    fun request(context: Context, method: String, path: String, body: String = "", csrf: String = ""): Reply {
        require(method == "GET" || method == "POST")
        require(path.startsWith("/") && !path.contains("..") && path != "/refresh")
        val session = SessionStore(context)
        val client = MobileClient(session)
        var reply = client.send(method, path, body, csrf)
        val rejected = reply.status == 401 || (method == "POST" && reply.status == 403)
        if (rejected && path != "/login" && path != "/csrf") {
            reply = client.recover(method, path, body)
        }
        when {
            path == "/logout" && (reply.status in 200..299 || reply.status == 401) -> {
                session.clear()
                SmsQueue(context).signOut()
            }
            reply.status == 401 && path != "/login" -> session.clear()
            path == "/profile" && reply.status == 200 -> SmsQueue(context).signIn(JSONObject(reply.text).getString("googleId"))
        }
        return reply
    }
}

private class MobileClient(private val session: SessionStore) {
    fun recover(method: String, path: String, body: String): Reply {
        val refresh = session.refreshToken() ?: return Reply(401, "")
        val check = send("GET", "/csrf")
        if (check.status != 200) return check
        val state = JSONObject(check.text)
        var csrf = state.getString("token")
        // A different request may have already renewed the session since the caller fetched CSRF.
        if (!state.optBoolean("authenticated")) {
            val renewal = send("POST", "/refresh", csrf = csrf, bearer = refresh)
            if (renewal.status != 204) return renewal
            if (method == "POST") {
                val fresh = send("GET", "/csrf")
                if (fresh.status != 200) return fresh
                csrf = JSONObject(fresh.text).getString("token")
            }
        }
        return send(method, path, body, csrf)
    }

    fun send(method: String, path: String, body: String = "", csrf: String = "", bearer: String? = null): Reply {
        val connection = URL(BuildConfig.MOBILE_API_BASE + path).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            session.cookie()?.let { connection.setRequestProperty("Cookie", "JSESSIONID=$it") }
            if (csrf.isNotEmpty()) connection.setRequestProperty("X-CSRF-TOKEN", csrf)
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (body.isNotEmpty()) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status in 200..299) saveCredentials(connection, path)
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return Reply(status, text)
        } finally {
            connection.disconnect()
        }
    }

    private fun saveCredentials(connection: HttpsURLConnection, path: String) {
        val cookie = connection.headerFields.entries
            .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
            .flatMap { it.value }
            .flatMap { HttpCookie.parse(it) }
            .lastOrNull { it.name == "JSESSIONID" }?.value
        val refresh = when (path) {
            "/login", "/refresh" -> connection.getHeaderField("X-AccountPal-Refresh")
            else -> null
        }
        session.save(cookie, refresh)
    }
}
