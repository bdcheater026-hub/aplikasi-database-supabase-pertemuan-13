package com.example.aplikasidatabasesupabasa028.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.aplikasidatabasesupabasa028.data.UserProfile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * TokenManager.kt
 *
 * File ini tugasnya jadi "brankas penyimpanan" di HP buat nyimpan Access Token,
 * Refresh Token, dan data profil dasar user setelah berhasil login/register.
 *
 * Kenapa tidak pakai SharedPreferences biasa?
 * - SharedPreferences biasa nyimpan data dalam bentuk file XML teks polos (plaintext).
 *   Kalau HP di-root atau kena backup ADB, isi token bisa langsung dibaca.
 * - Di sini kita pakai EncryptedSharedPreferences (Jetpack Security Crypto) supaya:
 *   1. Kunci utama (MasterKey) dibuat dan dikunci di Android Keystore System (chip hardware/TEE),
 *      jadi kuncinya tidak pernah keluar ke memori aplikasi.
 *   2. Nama key dienkripsi pakai algoritma AES256_SIV.
 *   3. Isi value (token) dienkripsi pakai algoritma AES256_GCM.
 *
 * Catatan penting sesuai materi Pertemuan 13:
 * Di sini kita SAMA SEKALI TIDAK menyimpan password user, yang disimpan cuma token hasil login.
 */
class TokenManager private constructor(context: Context) {

    // Pakai applicationContext supaya tidak bikin memory leak saat dipakai lintas layar
    private val appContext = context.applicationContext

    // Membuat kunci utama (MasterKey) di Android Keystore dengan skema AES256_GCM
    private val masterKey: MasterKey = MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    // Membuat file penyimpanan terenkripsi bernama "secure_auth_prefs.xml"
    // Nanti kalau dicek di Device Explorer Android Studio, isi file XML-nya bakal kelihatan acak
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        appContext,
        PREFS_FILE_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    // Saluran notifikasi internal: kalau Refresh Token ikut habis (lewat 7 hari atau di-logout),
    // aliran ini mengirim pesan ke AuthViewModel supaya layar otomatis balik ke halaman Login
    private val _sessionExpiredEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val sessionExpiredEvents: SharedFlow<String> = _sessionExpiredEvents.asSharedFlow()

    // Simpan pasangan Access Token, Refresh Token, dan info profil dasar setelah login/register/refresh
    fun saveSession(accessToken: String, refreshToken: String, user: UserProfile) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putLong(KEY_USER_ID, user.id)
            .putString(KEY_USERNAME, user.username)
            .putString(KEY_EMAIL, user.email)
            .putString(KEY_NAMA, user.nama)
            .putString(KEY_ROLE, user.role)
            .apply()
    }

    // Ambil Access Token (dipakai oleh AuthInterceptor buat disisipkan ke Header Authorization)
    fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    // Ambil Refresh Token (hanya dipakai oleh TokenAuthenticator saat Access Token expired 401)
    fun getRefreshToken(): String? = prefs.getString(KEY_REFRESH_TOKEN, null)

    // Cek cepat apakah user masih punya token tersimpan (buat Session Persistence waktu app dibuka ulang)
    fun isLoggedIn(): Boolean = !getAccessToken().isNullOrBlank()

    // Ambil data profil yang tersimpan di penyimpanan terenkripsi
    fun getSavedUser(): UserProfile? {
        val id = prefs.getLong(KEY_USER_ID, -1L)
        val username = prefs.getString(KEY_USERNAME, null)
        val email = prefs.getString(KEY_EMAIL, null)
        val nama = prefs.getString(KEY_NAMA, null)
        val role = prefs.getString(KEY_ROLE, null)
        if (id <= 0L || username.isNullOrBlank() || email.isNullOrBlank() || nama.isNullOrBlank()) {
            return null
        }
        return UserProfile(
            id = id,
            username = username,
            email = email,
            nama = nama,
            role = role ?: "Mahasiswa"
        )
    }

    /**
     * Fungsi khusus buat demo/praktikum waktu presentasi:
     * Access Token sengaja diganti jadi JWT palsu yang sudah expired, tapi Refresh Token dibiarkan utuh.
     * Jadi waktu kita panggil endpoint profil, server akan balas 401, lalu TokenAuthenticator
     * otomatis menukarnya pakai Refresh Token tanpa harus nunggu 15 menit beneran.
     */
    fun simulasikanAccessTokenKedaluwarsa() {
        val expiredDummyJwt =
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9." +
                "eyJzdWIiOiIxIiwidHlwZSI6ImFjY2VzcyIsImV4cCI6MTYwMDAwMDAwMH0." +
                "signature_kedaluwarsa_simulasi"
        prefs.edit().putString(KEY_ACCESS_TOKEN, expiredDummyJwt).apply()
    }

    // Hapus semua token dan data sesi dari HP saat logout atau saat sesi benar-benar berakhir
    fun clearSession(alasanExpired: String? = null) {
        prefs.edit().clear().apply()
        if (!alasanExpired.isNullOrBlank()) {
            _sessionExpiredEvents.tryEmit(alasanExpired)
        }
    }

    companion object {
        const val PREFS_FILE_NAME = "secure_auth_prefs"
        private const val KEY_ACCESS_TOKEN = "jwt_access_token"
        private const val KEY_REFRESH_TOKEN = "jwt_refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "user_username"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_NAMA = "user_nama"
        private const val KEY_ROLE = "user_role"

        // Pola Singleton: pastikan seluruh aplikasi (Interceptor, Authenticator, Repository)
        // memakai satu objek TokenManager yang sama supaya datanya selalu sinkron
        @Volatile
        private var INSTANCE: TokenManager? = null

        fun getInstance(context: Context): TokenManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TokenManager(context).also { INSTANCE = it }
            }
        }
    }
}
