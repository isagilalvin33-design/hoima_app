package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.OfficerProfile
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val code: String, message: String) : IllegalStateException(message)

data class Tokens(val access: String, val refresh: String)

/** Client for the dashboard's /api/v1 (see ANDROID_INTEGRATION.md). Calls block: use Dispatchers.IO. */
class ApiClient(private val baseUrl: String) {

    fun login(identifier: String, password: String): Pair<OfficerProfile, Tokens> {
        val json = call("POST", "/auth/login", JSONObject().put("identifier", identifier).put("password", password))
        val user = json.getJSONObject("user")
        val officer = json.optJSONObject("officer")
            ?: throw ApiException("UNAUTHORIZED", "This login is not linked to an officer profile.")
        fun text(o: JSONObject, key: String) = if (o.isNull(key)) "" else o.optString(key)
        val profile = OfficerProfile(
            id = user.getString("id"),
            username = text(user, "username"),
            fullName = text(officer, "full_name").ifBlank { text(user, "full_name") },
            badgeNumber = text(officer, "employee_id"),
            email = text(user, "email"),
            assignedZone = text(officer, "collection_area").ifBlank { text(officer, "division") }.ifBlank { "Hoima City" },
            demoPin = ""
        )
        return profile to tokens(json)
    }

    fun refresh(refreshToken: String): Tokens =
        tokens(call("POST", "/auth/refresh", JSONObject().put("refresh_token", refreshToken)))

    private fun tokens(json: JSONObject) = Tokens(json.getString("access_token"), json.getString("refresh_token"))

    fun post(path: String, body: JSONObject, token: String): JSONObject = call("POST", path, body, token)

    fun get(path: String, token: String): JSONObject = call("GET", path, null, token)

    private fun call(method: String, path: String, body: JSONObject?, token: String? = null): JSONObject {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (status !in 200..299 || json == null) {
                val error = json?.optJSONObject("error")
                throw ApiException(
                    error?.optString("code").orEmpty(),
                    error?.optString("message")?.ifBlank { null } ?: "Server error $status"
                )
            }
            return json
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        val isConfigured: Boolean
            get() = BuildConfig.API_BASE_URL.startsWith("http") && !BuildConfig.API_BASE_URL.contains("YOUR-DASHBOARD")

        fun fromBuildConfig(): ApiClient? = if (isConfigured) ApiClient(BuildConfig.API_BASE_URL) else null
    }
}
