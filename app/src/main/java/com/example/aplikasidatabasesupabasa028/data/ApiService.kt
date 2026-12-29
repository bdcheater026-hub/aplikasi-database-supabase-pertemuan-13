package com.example.aplikasidatabasesupabasa028.data

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * ApiService.kt
 *
 * Interface Retrofit berisi daftar lengkap seluruh endpoint REST API di Cloudflare Workers.
 * Kita tidak perlu menulis `@Header("Authorization")` satu per satu di sini karena
 * `AuthInterceptor.kt` sudah otomatis menyisipkan `Authorization: Bearer <access_token>`
 * pada setiap request yang membutuhkan autentikasi.
 */
interface ApiService {

    // ---------------- AUTENTIKASI, PROFIL & AUTORISASI ----------------

    // Daftar akun baru -> password di-hash PBKDF2-SHA256 di server, balas Access + Refresh Token
    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    // Login pakai username atau email + password -> balas Access + Refresh Token
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    // Memakai `Call<AuthResponse>` (sinkron) karena dipanggil langsung oleh OkHttp TokenAuthenticator
    // tepat ketika server membalas HTTP 401 (Access Token kedaluwarsa)
    @POST("api/auth/refresh")
    fun refreshSync(@Body request: RefreshTokenRequest): Call<AuthResponse>

    // Logout: mencabut Refresh Token di tabel sesi_refresh supaya token lama tidak bisa dipakai lagi
    @POST("api/auth/logout")
    suspend fun logout(@Body request: LogoutRequest): SuksesResponse

    // Ambil profil user aktif (termasuk foto_base64 dari tabel pengguna di Supabase)
    @GET("api/auth/profile")
    suspend fun ambilProfil(): UserProfile

    // Simpan atau hapus foto profil pengguna di tabel `pengguna` Supabase
    @PATCH("api/auth/profile")
    suspend fun updateProfil(@Body request: UpdateProfilRequest): UserProfile

    // Endpoint khusus Role Admin untuk membuktikan Autorisasi RBAC (Admin 200 OK, Mahasiswa 403 Forbidden)
    @GET("api/admin/statistik")
    suspend fun ambilStatistikAdmin(): AdminStatistikResponse

    // ---------------- MATA KULIAH (WAJIB BEARER TOKEN + PEMILIK DATA) ----------------

    @GET("api/mata-kuliah")
    suspend fun ambilMataKuliah(): List<MataKuliah>

    @POST("api/mata-kuliah")
    suspend fun tambahMataKuliah(@Body request: BuatMataKuliahRequest): MataKuliah

    @DELETE("api/mata-kuliah")
    suspend fun hapusMataKuliah(@Query("id") id: Long): SuksesResponse

    // ---------------- TUGAS KULIAH + FOTO LAMPIRAN (WAJIB BEARER + PEMILIK) ----------------

    @GET("api/tugas")
    suspend fun ambilTugas(@Query("belum_selesai") belumSelesai: Boolean? = null): List<Tugas>

    @POST("api/tugas")
    suspend fun tambahTugas(@Body request: BuatTugasRequest): Tugas

    // Bisa dipakai ubah nama, mata kuliah, centang selesai, ataupun simpan/hapus foto_base64 tugas
    @PATCH("api/tugas")
    suspend fun ubahTugas(@Query("id") id: Long, @Body request: UbahTugasRequest): Tugas

    @DELETE("api/tugas")
    suspend fun hapusTugas(@Query("id") id: Long): SuksesResponse

    // ---------------- CATATAN TUGAS (WAJIB BEARER + PEMILIK) ----------------

    @GET("api/catatan")
    suspend fun ambilCatatan(): List<Catatan>

    @POST("api/catatan")
    suspend fun tambahCatatan(@Body request: BuatCatatanRequest): Catatan

    @DELETE("api/catatan")
    suspend fun hapusCatatan(@Query("id") id: Long): SuksesResponse
}
