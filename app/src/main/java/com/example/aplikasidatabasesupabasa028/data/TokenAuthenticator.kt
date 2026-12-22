package com.example.aplikasidatabasesupabasa028.data

import com.example.aplikasidatabasesupabasa028.security.TokenManager
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * TokenAuthenticator.kt
 *
 * File ini yang menangani masalah kalau Access Token (umur 15 menit) sudah kedaluwarsa.
 * Begitu server membalas HTTP 401 Unauthorized, OkHttp akan otomatis memanggil fungsi
 * `authenticate()` ini di belakang layar, jadi user tidak perlu login ulang manual.
 *
 * Alur kerjanya:
 * 1. Cek apakah 401 bukan dari endpoint login/register/refresh sendiri.
 * 2. Batasi maksimal 2 kali percobaan supaya tidak terjadi loop terus-menerus.
 * 3. Pakai `synchronized(lock)` supaya kalau ada 3 request jalan barengan (mata kuliah, tugas, catatan),
 *    cukup 1 request saja yang memanggil `/api/auth/refresh`, sisanya tinggal ikut pakai token baru.
 * 4. Tukar Refresh Token (umur 7 hari) ke `/api/auth/refresh` -> dapat Access Token & Refresh Token baru.
 * 5. Simpan token baru ke EncryptedSharedPreferences, lalu ulangi request yang tadi gagal 401.
 * 6. Kalau Refresh Token-nya juga sudah mati (> 7 hari atau di-logout), hapus sesi -> balik ke Login.
 */
class TokenAuthenticator(
    private val tokenManager: TokenManager,
    private val refreshApiProvider: () -> ApiService
) : Authenticator {

    // Kunci sinkronisasi agar proses refresh token tidak tabrakan antar thread
    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath

        // Kalau 401 memang datang dari salah password saat login atau gagal refresh, jangan di-retry
        if (path.endsWith("/auth/login") ||
            path.endsWith("/auth/register") ||
            path.endsWith("/auth/refresh")
        ) {
            return null
        }

        // Cegah infinite loop: kalau sudah dicoba ulang 2x masih 401, hentikan dan arahkan ke Login
        if (hitungPercobaan(response) >= 2) {
            tokenManager.clearSession("Sesi kedaluwarsa, silakan login ulang.")
            return null
        }

        synchronized(lock) {
            val tokenSaatIni = tokenManager.getAccessToken()
            val headerRequestGagal = response.request.header("Authorization")
            val tokenRequestGagal = headerRequestGagal?.removePrefix("Bearer ")?.trim()

            // Kalau request paralel lain baru saja selesai refresh token duluan,
            // langsung pakai token baru itu tanpa perlu hit endpoint /refresh dua kali
            if (!tokenSaatIni.isNullOrBlank() && tokenSaatIni != tokenRequestGagal) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $tokenSaatIni")
                    .build()
            }

            // Ambil Refresh Token yang tersimpan aman di TokenManager
            val refreshToken = tokenManager.getRefreshToken()
            if (refreshToken.isNullOrBlank()) {
                tokenManager.clearSession("Sesi login tidak ditemukan, silakan masuk kembali.")
                return null
            }

            return try {
                // Panggil POST /api/auth/refresh secara sinkron (blocking di background thread OkHttp)
                val refreshCall = refreshApiProvider().refreshSync(RefreshTokenRequest(refreshToken))
                val refreshRes = refreshCall.execute()
                val sesiBaru = refreshRes.body()

                if (refreshRes.isSuccessful && sesiBaru != null) {
                    // Berhasil! Simpan Access Token & Refresh Token hasil rotasi ke brankas terenkripsi
                    tokenManager.saveSession(
                        accessToken = sesiBaru.accessToken,
                        refreshToken = sesiBaru.refreshToken,
                        user = sesiBaru.user
                    )
                    // Ulangi request asli yang tadi gagal 401, sekarang bawa Access Token yang baru
                    response.request.newBuilder()
                        .header("Authorization", "Bearer ${sesiBaru.accessToken}")
                        .build()
                } else {
                    // Refresh Token ternyata sudah kedaluwarsa (> 7 hari) atau sudah dicabut server
                    tokenManager.clearSession("Sesi telah berakhir (token kedaluwarsa). Silakan login kembali.")
                    null
                }
            } catch (_: Exception) {
                // Kalau gagal karena HP tiba-tiba tidak ada sinyal, jangan langsung hapus sesi
                null
            }
        }
    }

    // Menghitung berapa kali request ini sudah dicoba ulang berturut-turut
    private fun hitungPercobaan(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
