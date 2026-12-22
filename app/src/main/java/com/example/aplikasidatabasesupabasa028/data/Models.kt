package com.example.aplikasidatabasesupabasa028.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Models.kt
 *
 * Kumpulan data class (DTO) yang strukturnya dicocokkan dengan format JSON dari backend.
 * - `@Serializable`: menandakan class ini bisa diubah otomatis dari/ke JSON oleh kotlinx.serialization.
 * - `@SerialName`: mencocokkan nama kolom snake_case di backend/database dengan camelCase di Kotlin.
 */

// ===================== BAGIAN 1: MODEL AUTENTIKASI & AUTORISASI =====================

// Data JSON yang dikirim saat user daftar akun baru (POST /api/auth/register)
@Serializable
data class RegisterRequest(
    val nama: String,
    val username: String,
    val email: String,
    val password: String,
    val role: String = "Mahasiswa"
)

// Data JSON yang dikirim saat user login (POST /api/auth/login)
// `identifier` fleksibel: boleh diisi username ataupun email
@Serializable
data class LoginRequest(
    val identifier: String,
    val password: String
)

// Data JSON yang dikirim oleh TokenAuthenticator saat memperbarui token (POST /api/auth/refresh)
@Serializable
data class RefreshTokenRequest(
    @SerialName("refresh_token")
    val refreshToken: String
)

// Data JSON yang dikirim saat user klik Logout agar Refresh Token dicabut di database
@Serializable
data class LogoutRequest(
    @SerialName("refresh_token")
    val refreshToken: String?
)

// Profil pengguna yang dikembalikan oleh server (GET /api/auth/profile maupun saat login)
@Serializable
data class UserProfile(
    val id: Long,
    val username: String,
    val email: String,
    val nama: String,
    val role: String = "Mahasiswa",
    @SerialName("token_expires_at")
    val tokenExpiresAt: String = ""
)

// Balasan server saat Login, Register, atau Refresh Token berhasil
@Serializable
data class AuthResponse(
    @SerialName("access_token")
    val accessToken: String,        // JWT umur pendek (15 menit) buat akses API
    @SerialName("refresh_token")
    val refreshToken: String,       // JWT umur panjang (7 hari) buat perpanjang sesi otomatis
    @SerialName("token_type")
    val tokenType: String = "Bearer",
    @SerialName("expires_in")
    val expiresIn: Long = 900,      // 900 detik = 15 menit
    val user: UserProfile
)

// Balasan khusus endpoint RBAC Admin (GET /api/admin/statistik)
// Hanya bisa diterima kalau role == "Admin"; kalau "Mahasiswa" server membalas 403 Forbidden
@Serializable
data class AdminStatistikResponse(
    @SerialName("akses_oleh")
    val aksesOleh: String,
    val role: String,
    @SerialName("total_pengguna")
    val totalPengguna: Int,
    @SerialName("total_mata_kuliah")
    val totalMataKuliah: Int,
    @SerialName("total_tugas")
    val totalTugas: Int,
    @SerialName("total_catatan")
    val totalCatatan: Int
)

// Exception khusus penanda kalau sesi benar-benar berakhir dan user harus login ulang
class SessionExpiredException(
    message: String = "Sesi login telah berakhir, silakan masuk kembali."
) : Exception(message)

// ===================== BAGIAN 2: MODEL 3 TABEL TUGAS KULIAH =====================

// Tabel 1: mata_kuliah
@Serializable
data class MataKuliah(
    val id: Long = 0,
    val nama: String,
    val dosen: String
)

// Data ringkas mata kuliah yang ikut terbawa di dalam setiap tugas (hasil JOIN di backend)
@Serializable
data class MataKuliahRingkas(
    val nama: String,
    val dosen: String
)

// Tabel 2: tugas
@Serializable
data class Tugas(
    val id: Long = 0,
    val nama: String,
    @SerialName("mata_kuliah_id")
    val mataKuliahId: Long,
    val selesai: Boolean = false,
    @SerialName("created_at")
    val dibuatPada: String = "",
    @SerialName("mata_kuliah")
    val mataKuliah: MataKuliahRingkas? = null
)

// Tabel 3: catatan
@Serializable
data class Catatan(
    val id: Long = 0,
    @SerialName("tugas_id")
    val tugasId: Long,
    val isi: String,
    @SerialName("created_at")
    val dibuatPada: String = ""
)

// ===================== BAGIAN 3: BODY REQUEST & RESPONSE UMUM =====================

@Serializable
data class BuatMataKuliahRequest(val nama: String, val dosen: String)

@Serializable
data class BuatTugasRequest(
    val nama: String,
    @SerialName("mata_kuliah_id") val mataKuliahId: Long
)

// Untuk PATCH tugas: field bernilai null tidak dikirim sehingga kita bisa ubah sebagian saja
@Serializable
data class UbahTugasRequest(
    val nama: String? = null,
    @SerialName("mata_kuliah_id") val mataKuliahId: Long? = null,
    val selesai: Boolean? = null
)

@Serializable
data class BuatCatatanRequest(
    @SerialName("tugas_id") val tugasId: Long,
    val isi: String
)

@Serializable
data class SuksesResponse(val sukses: Boolean = true, val pesan: String = "")

// Format standar pesan error JSON dari Cloudflare Worker: { "error": "...", "code": "..." }
@Serializable
data class ErrorResponse(val error: String = "", val code: String = "")

/**
 * Mengubah format tanggal ISO dari Supabase/server (misal "2026-12-23T06:00:00+00:00")
 * supaya enak dibaca sesuai zona waktu HP (misal "23 Des 2026, 13:00").
 */
fun formatWaktu(iso: String): String {
    if (iso.isBlank()) return ""
    return try {
        OffsetDateTime.parse(iso)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")))
    } catch (e: Exception) {
        iso
    }
}
