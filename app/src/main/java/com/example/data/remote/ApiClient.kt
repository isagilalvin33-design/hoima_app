package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.SecureSessionPreferences
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    private var apiServiceInstance: MuniverseApiService? = null

    fun getApiService(context: Context): MuniverseApiService {
        if (apiServiceInstance == null) {
            synchronized(this) {
                if (apiServiceInstance == null) {
                    apiServiceInstance = createApiService(context.applicationContext)
                }
            }
        }
        return apiServiceInstance!!
    }

    private fun createApiService(context: Context): MuniverseApiService {
        val sessionPrefs = SecureSessionPreferences(context)
        val moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        val okHttpClientBuilder = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(sessionPrefs))
            .authenticator(TokenAuthenticator(sessionPrefs, moshi))

        if (BuildConfig.DEBUG) {
            val loggingInterceptor = HttpLoggingInterceptor { message ->
                if (!message.contains("authorization", true) &&
                    !message.contains("password", true) &&
                    !message.contains("token", true)) {
                    Log.d("OkHttp", message)
                }
            }.apply {
                level = HttpLoggingInterceptor.Level.BODY
            }
            okHttpClientBuilder.addInterceptor(loggingInterceptor)
        }

        val baseUrl = BuildConfig.BASE_URL
        val normalizedBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

        val retrofit = Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(okHttpClientBuilder.build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        return retrofit.create(MuniverseApiService::class.java)
    }
}
