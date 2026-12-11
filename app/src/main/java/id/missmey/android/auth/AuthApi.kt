package id.missmey.android.auth

import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class StaffProfile(
    val id: String,
    val username: String,
    val displayName: String,
    val role: String
)

sealed class AuthResult {
    data class Success(val token: String, val staff: StaffProfile) : AuthResult()
    data class Failure(val message: String) : AuthResult()
    data class PasswordChangeRequired(val message: String, val url: String) : AuthResult()
}

object AuthApi {
    private const val BASE_URL = "https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1"

    fun login(username: String, password: String): AuthResult {
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(100)
        val response = request(
            path = "/auth/login",
            method = "POST",
            body = JSONObject()
                .put("username", username)
                .put("password", password)
                .put("deviceName", deviceName)
        )
        val json = response.body
        if (response.status == 403 && json?.optString("code") == "PASSWORD_CHANGE_REQUIRED") {
            return AuthResult.PasswordChangeRequired(
                json.optString("message", "Ganti kata sandi melalui website terlebih dahulu."),
                json.optString("changePasswordUrl", "https://miss-mey-bms-saputra-lolaroh.vercel.app/ganti-kata-sandi")
            )
        }
        if (response.status !in 200..299 || json?.optBoolean("ok") != true) {
            return AuthResult.Failure(json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Tidak dapat masuk. Periksa koneksi dan akun staf.")
        }
        val staffJson = json.getJSONObject("staff")
        return AuthResult.Success(
            token = json.getString("accessToken"),
            staff = staffJson.toProfile()
        )
    }

    fun currentStaff(token: String): StaffProfile? {
        val response = request("/auth/me", "GET", token = token)
        if (response.status !in 200..299 || response.body?.optBoolean("ok") != true) return null
        return response.body.optJSONObject("staff")?.toProfile()
    }

    fun logout(token: String) {
        runCatching { request("/auth/logout", "POST", token = token) }
    }

    private data class ApiResponse(val status: Int, val body: JSONObject?)

    private fun request(
        path: String,
        method: String,
        body: JSONObject? = null,
        token: String? = null
    ): ApiResponse {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ApiResponse(status, text?.let { runCatching { JSONObject(it) }.getOrNull() })
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toProfile() = StaffProfile(
        id = optString("id"),
        username = optString("username"),
        displayName = optString("displayName"),
        role = optString("role")
    )
}
