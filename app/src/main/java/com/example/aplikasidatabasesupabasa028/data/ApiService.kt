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
 * Daftar seluruh endpoint REST API backend Cloudflare Workers.
 * Semua header `Authorization: Bearer <token>` disisipkan otomatis oleh `AuthInterceptor`.
 */
interface ApiService {

    // ---------------- AUTENTIKASI, PROFIL & AUTORISASI ----------------

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/auth/refresh")
    fun refreshSync(@Body request: RefreshTokenRequest): Call<AuthResponse>

    @POST("api/auth/logout")
    suspend fun logout(@Body request: LogoutRequest): SuksesResponse

    @GET("api/auth/profile")
    suspend fun ambilProfil(): UserProfile

    // Simpan atau hapus foto profil pengguna di tabel `pengguna` Supabase
    @PATCH("api/auth/profile")
    suspend fun updateProfil(@Body request: UpdateProfilRequest): UserProfile

    @GET("api/admin/statistik")
    suspend fun ambilStatistikAdmin(): AdminStatistikResponse

    // ---------------- MATA KULIAH ----------------

    @GET("api/mata-kuliah")
    suspend fun ambilMataKuliah(): List<MataKuliah>

    @POST("api/mata-kuliah")
    suspend fun tambahMataKuliah(@Body request: BuatMataKuliahRequest): MataKuliah

    @DELETE("api/mata-kuliah")
    suspend fun hapusMataKuliah(@Query("id") id: Long): SuksesResponse

    // ---------------- TUGAS KULIAH ----------------

    @GET("api/tugas")
    suspend fun ambilTugas(@Query("belum_selesai") belumSelesai: Boolean? = null): List<Tugas>

    @POST("api/tugas")
    suspend fun tambahTugas(@Body request: BuatTugasRequest): Tugas

    @PATCH("api/tugas")
    suspend fun ubahTugas(@Query("id") id: Long, @Body request: UbahTugasRequest): Tugas

    @DELETE("api/tugas")
    suspend fun hapusTugas(@Query("id") id: Long): SuksesResponse

    // ---------------- CATATAN TUGAS ----------------

    @GET("api/catatan")
    suspend fun ambilCatatan(): List<Catatan>

    @POST("api/catatan")
    suspend fun tambahCatatan(@Body request: BuatCatatanRequest): Catatan

    @DELETE("api/catatan")
    suspend fun hapusCatatan(@Query("id") id: Long): SuksesResponse
}
