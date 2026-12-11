package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.SecureSessionPreferences
import com.squareup.moshi.Moshi
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Route
import okhttp3.Response

class TokenAuthenticator(
    private val sessionPrefs: SecureSessionPreferences,
    private val moshi: Moshi
) : Authenticator {
    private val refreshTokenAdapter = moshi.adapter(RefreshRequest::class.java)
    private val refreshResponseAdapter = moshi.adapter(RefreshResponse::class.java)

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) {
            return null
        }
        val refreshToken = sessionPrefs.getRefreshToken() ?: return null

        val client = OkHttpClient.Builder().build()
        val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
        val bodyJson = refreshTokenAdapter.toJson(RefreshRequest(refreshToken)) ?: return null
        val body = bodyJson.toRequestBody(jsonMediaType)

        val baseUrl = BuildConfig.BASE_URL
        val normalizedBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val refreshRequest = Request.Builder()
            .url("${normalizedBaseUrl}auth/refresh")
            .post(body)
            .build()

        try {
            val refreshResponse = client.newCall(refreshRequest).execute()
            if (refreshResponse.isSuccessful) {
                val responseBody = refreshResponse.body?.string() ?: return null
                val refreshed = refreshResponseAdapter.fromJson(responseBody)
                if (refreshed != null) {
                    sessionPrefs.saveTokens(refreshed.access_token, refreshed.refresh_token)
                    return response.request.newBuilder()
                        .header("Authorization", "Bearer ${refreshed.access_token}")
                        .build()
                }
            } else {
                sessionPrefs.clearSession()
            }
        } catch (_: Exception) {
        }
        return null
    }
}
