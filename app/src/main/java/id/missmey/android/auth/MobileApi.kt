package id.missmey.android.auth

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class MobileApiException(val statusCode: Int, override val message: String) : Exception(message)

object MobileApi {
    // Endpoint ini baru aktif setelah branch backend mobile-auth-v1 digabung,
    // migrasi 0065 diterapkan, dan website dideploy.
    private const val BASE_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1"

    fun login(username: String, password: String, deviceName: String): JSONObject =
        request(
            method = "POST",
            path = "/auth/login",
            body = JSONObject()
                .put("username", username)
                .put("password", password)
                .put("deviceName", deviceName)
        )

    fun me(token: String): JSONObject =
        request(method = "GET", path = "/auth/me", token = token)

    fun dashboard(token: String): JSONObject =
        request(method = "GET", path = "/dashboard", token = token)

    fun orders(token: String, date: String? = null): JSONObject {
        val suffix = if (date == null) "" else "?date=$date"
        return request(method = "GET", path = "/orders$suffix", token = token)
    }

    fun logout(token: String) {
        request(method = "POST", path = "/auth/logout", token = token)
    }

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): JSONObject {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-store")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }

        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                throw MobileApiException(
                    status,
                    json.optString("message").ifBlank { "Server Miss Mey tidak dapat memproses permintaan." }
                )
            }
            return json
        } finally {
            connection.disconnect()
        }
    }
}
