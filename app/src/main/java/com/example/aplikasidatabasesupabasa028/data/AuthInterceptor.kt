package com.example.aplikasidatabasesupabasa028.data

import com.example.aplikasidatabasesupabasa028.security.TokenManager
import okhttp3.Interceptor
import okhttp3.Response

/**
 * AuthInterceptor.kt
 *
 * Interceptor ini ibarat "satpam keluar" di OkHttp yang mencegat setiap request Retrofit
 * sebelum dikirim ke server, lalu otomatis menyisipkan header:
 *   Authorization: Bearer <access_token>
 *
 * Kenapa pakai Interceptor?
 * - Kalau tanpa Interceptor, kita harus capek-capek nulis `@Header("Authorization")` di semua
 *   fungsi ApiService satu per satu.
 * - Dengan Interceptor, semua endpoint otomatis dapat Bearer Token dari satu file ini saja.
 */
class AuthInterceptor(
    private val tokenManager: TokenManager
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath

        // Endpoint login, register, dan refresh tidak butuh Access Token lama, jadi kita kecualikan
        val isPublicAuthEndpoint = path.endsWith("/auth/login") ||
            path.endsWith("/auth/register") ||
            path.endsWith("/auth/refresh")

        val builder = original.newBuilder()
        if (!isPublicAuthEndpoint) {
            // Ambil Access Token dari EncryptedSharedPreferences
            val token = tokenManager.getAccessToken()
            // Kalau tokennya ada (user sudah login), tempelkan di header Authorization
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
        }

        // Lanjutkan pengiriman request ke server
        return chain.proceed(builder.build())
    }
}
