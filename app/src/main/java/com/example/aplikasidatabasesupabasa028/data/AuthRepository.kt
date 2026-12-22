package com.example.aplikasidatabasesupabasa028.data

import android.content.Context
import android.util.Log
import com.example.aplikasidatabasesupabasa028.BuildConfig
import com.example.aplikasidatabasesupabasa028.security.TokenManager
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/**
 * AuthRepository.kt
 *
 * Penghubung antara AuthViewModel dengan API autentikasi dan brankas TokenManager.
 * Semua proses Login, Register, Cek Profil, Simulasi Auto-Refresh Token, Uji RBAC Admin,
 * sampai Logout ditangani di sini supaya ViewModel tetap rapi.
 *
 * Penerapan Privacy by Design (Slide 11):
 * - Log hanya boleh jalan di mode Debug (`if (BuildConfig.DEBUG)`).
 * - Kita TIDAK PERNAH mencetak email, password, maupun isi token JWT ke Logcat (No Logcat Leak).
 */
class AuthRepository(context: Context) {

    private val appContext = context.applicationContext
    private val tokenManager = TokenManager.getInstance(appContext)
    private val api = RetrofitClient.getApi(appContext)

    // Diteruskan ke AuthViewModel supaya layar tahu kapan sesi habis total
    val sessionExpiredEvents = tokenManager.sessionExpiredEvents

    fun isLoggedIn(): Boolean = tokenManager.isLoggedIn()

    fun getCachedUser(): UserProfile? = tokenManager.getSavedUser()

    // Proses Register akun baru lalu otomatis menyimpan token hasil registrasi ke EncryptedSharedPreferences
    suspend fun register(
        nama: String,
        username: String,
        email: String,
        password: String,
        role: String
    ): Result<UserProfile> = eksekusiAuth {
        val res = api.register(
            RegisterRequest(
                nama = nama.trim(),
                username = username.trim(),
                email = email.trim(),
                password = password,
                role = role
            )
        )
        tokenManager.saveSession(res.accessToken, res.refreshToken, res.user)
        logAman("Registrasi berhasil untuk userId=${res.user.id} role=${res.user.role}")
        res.user
    }

    // Proses Login: kirim username/email + password via HTTPS POST Body, lalu simpan tokennya saja
    suspend fun login(identifier: String, password: String): Result<UserProfile> = eksekusiAuth {
        val res = api.login(
            LoginRequest(
                identifier = identifier.trim(),
                password = password
            )
        )
        tokenManager.saveSession(res.accessToken, res.refreshToken, res.user)
        logAman("Login berhasil untuk userId=${res.user.id} role=${res.user.role}")
        res.user
    }

    // Memastikan token yang tersimpan masih sah ke server (kalau Access Token habis, otomatis di-refresh!)
    suspend fun muatProfilServer(): Result<UserProfile> = eksekusiAuth {
        val profil = api.ambilProfil()
        val access = tokenManager.getAccessToken()
        val refresh = tokenManager.getRefreshToken()
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            tokenManager.saveSession(access, refresh, profil)
        }
        profil
    }

    /**
     * Simulasi langsung untuk mendemokan cara kerja pembaruan token kedaluwarsa:
     * 1. Access Token di HP sengaja dibuat kedaluwarsa dulu.
     * 2. Kita panggil GET /api/auth/profile -> server balas 401 -> TokenAuthenticator diam-diam
     *    memanggil POST /api/auth/refresh -> dapat token baru -> GET /api/auth/profile akhirnya sukses!
     */
    suspend fun ujiSimulasiAutoRefresh(): Result<UserProfile> = eksekusiAuth {
        tokenManager.simulasikanAccessTokenKedaluwarsa()
        val profil = api.ambilProfil()
        logAman("Auto-Refresh Token sukses untuk userId=${profil.id}")
        profil
    }

    /**
     * Uji Autorisasi RBAC (Role-Based Access Control):
     * - Jika login sebagai Admin -> balasan 200 OK (dapat statistik server).
     * - Jika login sebagai Mahasiswa -> ditolak 403 Forbidden meskipun token JWT-nya valid.
     */
    suspend fun ujiStatistikAdmin(): Result<AdminStatistikResponse> = eksekusiAuth {
        api.ambilStatistikAdmin()
    }

    // Proses Logout aman: cabut Refresh Token di server Supabase, lalu hapus semua token lokal di HP
    suspend fun logout() {
        val refresh = tokenManager.getRefreshToken()
        try {
            if (!refresh.isNullOrBlank()) {
                api.logout(LogoutRequest(refresh))
            }
        } catch (_: Exception) {
            // Biarpun HP lagi offline, token lokal tetap wajib dibersihkan
        } finally {
            tokenManager.clearSession()
            logAman("Logout selesai, token lokal sudah dibersihkan dari EncryptedSharedPreferences")
        }
    }

    // Helper logging aman: cuma jalan saat Debug, dan tidak boleh ada data sensitif yang dicetak
    private fun logAman(pesan: String) {
        if (BuildConfig.DEBUG) {
            Log.d("AUTH_SAFE", pesan)
        }
    }

    // Pembungkus try-catch supaya error jaringan / error HTTP dari backend jadi pesan yang jelas
    private suspend inline fun <T> eksekusiAuth(blok: () -> T): Result<T> = try {
        Result.success(blok())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(Exception("Tidak ada koneksi internet atau server tidak terjangkau."))
    } catch (e: HttpException) {
        val pesanServer = try {
            e.response()?.errorBody()?.string()?.let {
                RetrofitClient.json.decodeFromString<ErrorResponse>(it).error
            }
        } catch (_: Exception) {
            null
        }
        val teks = pesanServer?.takeIf { it.isNotBlank() } ?: "HTTP Error ${e.code()}"
        Result.failure(Exception(teks))
    } catch (e: Exception) {
        Result.failure(Exception(e.message ?: "Terjadi kesalahan autentikasi"))
    }
}
