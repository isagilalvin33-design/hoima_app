package com.example.data.remote

import com.example.data.local.SecureSessionPreferences
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val sessionPrefs: SecureSessionPreferences) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val token = sessionPrefs.getAccessToken()
        val requestBuilder = original.newBuilder()
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(requestBuilder.build())
    }
}
