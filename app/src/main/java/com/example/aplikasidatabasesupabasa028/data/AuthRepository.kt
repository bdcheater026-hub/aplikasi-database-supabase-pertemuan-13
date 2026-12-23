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
 * Penghubung antara AuthViewModel dengan API autentikasi, update foto profil di Supabase,
 * dan brankas TokenManager (EncryptedSharedPreferences).
 */
class AuthRepository(context: Context) {

    private val appContext = context.applicationContext
    private val tokenManager = TokenManager.getInstance(appContext)
    private val api = RetrofitClient.getApi(appContext)

    val sessionExpiredEvents = tokenManager.sessionExpiredEvents

    fun isLoggedIn(): Boolean = tokenManager.isLoggedIn()

    fun getCachedUser(): UserProfile? = tokenManager.getSavedUser()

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

    suspend fun muatProfilServer(): Result<UserProfile> = eksekusiAuth {
        val profil = api.ambilProfil()
        val access = tokenManager.getAccessToken()
        val refresh = tokenManager.getRefreshToken()
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            tokenManager.saveSession(access, refresh, profil)
        }
        profil
    }

    // Simpan foto profil hasil jepretan kamera (Base64 JPEG) ke database Supabase (kirim "" untuk hapus)
    suspend fun simpanFotoProfil(fotoBase64: String): Result<UserProfile> = eksekusiAuth {
        val profilBaru = api.updateProfil(UpdateProfilRequest(fotoBase64 = fotoBase64))
        logAman("Foto profil diperbarui untuk userId=${profilBaru.id}")
        profilBaru
    }

    suspend fun ujiSimulasiAutoRefresh(): Result<UserProfile> = eksekusiAuth {
        tokenManager.simulasikanAccessTokenKedaluwarsa()
        val profil = api.ambilProfil()
        logAman("Auto-Refresh Token sukses untuk userId=${profil.id}")
        profil
    }

    suspend fun ujiStatistikAdmin(): Result<AdminStatistikResponse> = eksekusiAuth {
        api.ambilStatistikAdmin()
    }

    suspend fun logout() {
        val refresh = tokenManager.getRefreshToken()
        try {
            if (!refresh.isNullOrBlank()) {
                api.logout(LogoutRequest(refresh))
            }
        } catch (_: Exception) {
            // Token lokal tetap wajib dibersihkan walau sedang offline
        } finally {
            tokenManager.clearSession()
            logAman("Logout selesai, token lokal sudah dibersihkan dari EncryptedSharedPreferences")
        }
    }

    private fun logAman(pesan: String) {
        if (BuildConfig.DEBUG) {
            Log.d("AUTH_SAFE", pesan)
        }
    }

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
