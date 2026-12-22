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
 * Daftar seluruh "pintu" (endpoint REST API) yang disediakan backend Cloudflare Workers.
 * Perhatikan bahwa di sini TIDAK perlu menulis `@Header("Authorization")` di tiap fungsi,
 * karena semua header `Authorization: Bearer <token>` sudah otomatis disisipkan oleh `AuthInterceptor`.
 */
interface ApiService {

    // ---------------- AUTENTIKASI & AUTORISASI ----------------

    // Daftar akun baru -> password langsung di-hash PBKDF2-SHA256 di server, balas Access + Refresh Token
    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    // Login pakai username/email + password -> balas Access + Refresh Token
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    // Pakai `Call<AuthResponse>` (bukan `suspend`) karena dipanggil sinkron oleh OkHttp TokenAuthenticator
    // tepat ketika ada request yang terkena HTTP 401 Unauthorized (Access Token kedaluwarsa)
    @POST("api/auth/refresh")
    fun refreshSync(@Body request: RefreshTokenRequest): Call<AuthResponse>

    // Mencabut (revoke) Refresh Token di tabel sesi_refresh supaya sesi benar-benar mati
    @POST("api/auth/logout")
    suspend fun logout(@Body request: LogoutRequest): SuksesResponse

    // Ambil profil user yang sedang login berdasarkan klaim JWT (butuh Bearer Token)
    @GET("api/auth/profile")
    suspend fun ambilProfil(): UserProfile

    // Endpoint khusus Role Admin untuk membuktikan perbedaan Autentikasi (401) vs Autorisasi (403 Forbidden)
    @GET("api/admin/statistik")
    suspend fun ambilStatistikAdmin(): AdminStatistikResponse

    // ---------------- MATA KULIAH (TERPROTEKSI BEARER + PEMILIK) ----------------

    @GET("api/mata-kuliah")
    suspend fun ambilMataKuliah(): List<MataKuliah>

    @POST("api/mata-kuliah")
    suspend fun tambahMataKuliah(@Body request: BuatMataKuliahRequest): MataKuliah

    @DELETE("api/mata-kuliah")
    suspend fun hapusMataKuliah(@Query("id") id: Long): SuksesResponse

    // ---------------- TUGAS KULIAH (TERPROTEKSI BEARER + PEMILIK) ----------------

    @GET("api/tugas")
    suspend fun ambilTugas(@Query("belum_selesai") belumSelesai: Boolean? = null): List<Tugas>

    @POST("api/tugas")
    suspend fun tambahTugas(@Body request: BuatTugasRequest): Tugas

    @PATCH("api/tugas")
    suspend fun ubahTugas(@Query("id") id: Long, @Body request: UbahTugasRequest): Tugas

    @DELETE("api/tugas")
    suspend fun hapusTugas(@Query("id") id: Long): SuksesResponse

    // ---------------- CATATAN TUGAS (TERPROTEKSI BEARER + PEMILIK) ----------------

    @GET("api/catatan")
    suspend fun ambilCatatan(): List<Catatan>

    @POST("api/catatan")
    suspend fun tambahCatatan(@Body request: BuatCatatanRequest): Catatan

    @DELETE("api/catatan")
    suspend fun hapusCatatan(@Query("id") id: Long): SuksesResponse
}
