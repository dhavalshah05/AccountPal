package dev.cwd.accountpal.rn

import android.content.Context
import org.json.JSONObject
import javax.net.ssl.HttpsURLConnection
import java.net.HttpCookie
import java.net.URL

data class Reply(val status: Int, val text: String)

object LedgerHttp {
    @Synchronized
    fun request(context: Context, method: String, path: String, body: String = "", csrf: String = ""): Reply {
        val session = SessionStore(context)
        require(method == "GET" || method == "POST")
        require(path.startsWith("/") && !path.contains(".."))
        val connection = URL("https://localhost:8443/api/mobile$path").openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            session.read()?.let { connection.setRequestProperty("Cookie", "JSESSIONID=$it") }
            if (csrf.isNotEmpty()) connection.setRequestProperty("X-CSRF-TOKEN", csrf)
            if (body.isNotEmpty()) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            for ((header, values) in connection.headerFields) {
                if (header.equals("Set-Cookie", ignoreCase = true)) {
                    values.flatMap { HttpCookie.parse(it) }.filter { it.name == "JSESSIONID" }.forEach { session.save(it.value) }
                }
            }
            if (status == 401 || (path == "/logout" && status in 200..299)) session.clear()
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (status in 200..299) {
                when (path) {
                    "/profile" -> SmsQueue(context).signIn(JSONObject(text).getString("googleId"))
                    "/logout" -> SmsQueue(context).signOut()
                }
            }
            return Reply(status, text)
        } finally {
            connection.disconnect()
        }
    }
}
