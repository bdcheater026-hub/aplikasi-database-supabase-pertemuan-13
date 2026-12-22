package com.example.aplikasidatabasesupabasa028.data

import android.content.Context
import com.example.aplikasidatabasesupabasa028.security.TokenManager
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * RetrofitClient.kt
 *
 * File ini tempat merakit "mesin jaringan" (OkHttp + Retrofit) yang dipakai buat komunikasi
 * antara aplikasi Android dan backend Cloudflare Workers.
 *
 * Di sini kita punya 2 konfigurasi OkHttpClient:
 * 1. `plainOkHttp` (`refreshOnlyApi`): client polos TANPA Authenticator, khusus dipakai oleh
 *    TokenAuthenticator buat nembak `/api/auth/refresh` supaya tidak memicu 401 berulang.
 * 2. `authenticatedApi`: client utama yang sudah dipasang `AuthInterceptor` (sisipkan Bearer Token)
 *    dan `TokenAuthenticator` (otomatis refresh kalau Access Token kedaluwarsa).
 */
object RetrofitClient {

    // Pengaturan parser JSON kotlinx.serialization
    val json = Json {
        ignoreUnknownKeys = true   // kalau backend nambah field baru, aplikasi tidak langsung crash
        coerceInputValues = true   // kalau field non-null dapat null dari JSON, otomatis pakai nilai default
        explicitNulls = false      // field yang null tidak ikut dikirim di body JSON (berguna untuk PATCH)
    }

    // OkHttpClient polos khusus untuk panggilan POST /api/auth/refresh
    private val plainOkHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val refreshOnlyApi: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.BASE_URL)
            .client(plainOkHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
    }

    // Cache singleton ApiService utama supaya tidak bikin objek OkHttp berulang kali
    @Volatile
    private var authenticatedApi: ApiService? = null

    // Dipanggil oleh AuthRepository dan TugasRepository untuk dapat instance ApiService siap pakai
    fun getApi(context: Context): ApiService {
        return authenticatedApi ?: synchronized(this) {
            authenticatedApi ?: buildAuthenticatedApi(context.applicationContext).also {
                authenticatedApi = it
            }
        }
    }

    // Merakit OkHttpClient utama dengan AuthInterceptor + TokenAuthenticator
    private fun buildAuthenticatedApi(appContext: Context): ApiService {
        val tokenManager = TokenManager.getInstance(appContext)
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokenManager))
            .authenticator(TokenAuthenticator(tokenManager) { refreshOnlyApi })
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(ApiConfig.BASE_URL)
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiService::class.java)
    }
}
