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
 * Penghubung antara AuthViewModel dengan endpoint autentikasi di Cloudflare Workers
 * dan brankas penyimpanan lokal `TokenManager` (EncryptedSharedPreferences).
 *
 * Aturan Privacy by Design yang dijaga di file ini (materi Slide 11):
 * - Logging HANYA aktif saat mode Debug (`if (BuildConfig.DEBUG)`).
 * - Dilarang keras mencetak email, password, foto, maupun isi token JWT ke Logcat (No Logcat Leak).
 */
class AuthRepository(context: Context) {

    private val appContext = context.applicationContext
    private val tokenManager = TokenManager.getInstance(appContext)
    private val api = RetrofitClient.getApi(appContext)

    // Aliran event kalau Refresh Token ikut habis total -> ViewModel otomatis lempar balik ke Login
    val sessionExpiredEvents = tokenManager.sessionExpiredEvents

    // Cek apakah masih ada token tersimpan di HP
    fun isLoggedIn(): Boolean = tokenManager.isLoggedIn()

    // Ambil profil dasar tersimpan sebagai cadangan jika perangkat sedang offline
    fun getCachedUser(): UserProfile? = tokenManager.getSavedUser()

    // Daftar akun baru -> password di-hash di server -> simpan Access & Refresh Token di HP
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

    // Login pakai username atau email + password -> simpan tokennya saja (JANGAN simpan password)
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

    // Ambil profil terbaru + foto profil dari server (kalau Access Token habis, otomatis di-refresh!)
    suspend fun muatProfilServer(): Result<UserProfile> = eksekusiAuth {
        val profil = api.ambilProfil()
        val access = tokenManager.getAccessToken()
        val refresh = tokenManager.getRefreshToken()
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            tokenManager.saveSession(access, refresh, profil)
        }
        profil
    }

    // Simpan foto profil hasil jepretan kamera (Base64 JPEG) ke tabel `pengguna` Supabase
    // Kirim string kosong "" jika ingin menghapus foto profil
    suspend fun simpanFotoProfil(fotoBase64: String): Result<UserProfile> = eksekusiAuth {
        val profilBaru = api.updateProfil(UpdateProfilRequest(fotoBase64 = fotoBase64))
        logAman("Foto profil diperbarui untuk userId=${profilBaru.id}")
        profilBaru
    }

    // Demo praktikum: sengaja bikin Access Token lokal kedaluwarsa, lalu panggil /api/auth/profile
    // supaya kelihatan TokenAuthenticator otomatis menukarnya pakai Refresh Token tanpa logout
    suspend fun ujiSimulasiAutoRefresh(): Result<UserProfile> = eksekusiAuth {
        tokenManager.simulasikanAccessTokenKedaluwarsa()
        val profil = api.ambilProfil()
        logAman("Auto-Refresh Token sukses untuk userId=${profil.id}")
        profil
    }

    // Demo Autorisasi RBAC: Role Admin dapat 200 OK, Role Mahasiswa ditolak 403 Forbidden
    suspend fun ujiStatistikAdmin(): Result<AdminStatistikResponse> = eksekusiAuth {
        api.ambilStatistikAdmin()
    }

    // Logout aman: cabut Refresh Token di server Supabase, lalu bersihkan EncryptedSharedPreferences
    suspend fun logout() {
        val refresh = tokenManager.getRefreshToken()
        try {
            if (!refresh.isNullOrBlank()) {
                api.logout(LogoutRequest(refresh))
            }
        } catch (_: Exception) {
            // Biarpun HP sedang tidak ada sinyal, token lokal tetap wajib dihapus di blok finally
        } finally {
            tokenManager.clearSession()
            logAman("Logout selesai, token lokal sudah dibersihkan dari EncryptedSharedPreferences")
        }
    }

    // Fungsi log aman: hanya berjalan saat BuildConfig.DEBUG dan tidak boleh mencetak data sensitif
    private fun logAman(pesan: String) {
        if (BuildConfig.DEBUG) {
            Log.d("AUTH_SAFE", pesan)
        }
    }

    // Pembungkus try-catch supaya error HTTP / jaringan berubah jadi pesan yang ramah pengguna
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
