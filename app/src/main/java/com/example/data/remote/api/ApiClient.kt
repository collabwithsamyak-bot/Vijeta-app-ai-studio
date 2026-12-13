package com.example.data.remote.api

import com.example.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    private val normalizedBaseUrl: String
        get() {
            val raw = BuildConfig.BACKEND_BASE_URL.trim()
            if (raw.isBlank()) return "https://vijeta-api.invalid/"
            return if (raw.endsWith("/")) raw else "$raw/"
        }

    val isConfigured: Boolean
        get() {
            val url = BuildConfig.BACKEND_BASE_URL.trim()
            return url.startsWith("https://") && !url.contains("vijeta-api.invalid")
        }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val token = runCatching {
            val user = Firebase.auth.currentUser
            if (user != null) {
                Tasks.await(user.getIdToken(false), 5, TimeUnit.SECONDS)?.token
            } else {
                null
            }
        }.getOrNull()

        val requestBuilder = original.newBuilder()
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }
        chain.proceed(requestBuilder.build())
    }

    val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }
        builder.build()
    }

    val service: VijetaApiService by lazy {
        Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(VijetaApiService::class.java)
    }
}
