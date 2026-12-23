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

@Serializable
data class RegisterRequest(
    val nama: String,
    val username: String,
    val email: String,
    val password: String,
    val role: String = "Mahasiswa"
)

@Serializable
data class LoginRequest(
    val identifier: String,
    val password: String
)

@Serializable
data class RefreshTokenRequest(
    @SerialName("refresh_token")
    val refreshToken: String
)

@Serializable
data class LogoutRequest(
    @SerialName("refresh_token")
    val refreshToken: String?
)

// Body untuk PATCH /api/auth/profile (mengubah/menghapus foto profil di tabel pengguna)
// Kirim string kosong "" pada fotoBase64 jika ingin menghapus foto profil
@Serializable
data class UpdateProfilRequest(
    val nama: String? = null,
    @SerialName("foto_base64")
    val fotoBase64: String? = null
)

// Profil pengguna dari server (termasuk foto_base64 yang disimpan di database Supabase)
@Serializable
data class UserProfile(
    val id: Long,
    val username: String,
    val email: String,
    val nama: String,
    val role: String = "Mahasiswa",
    @SerialName("foto_base64")
    val fotoBase64: String? = null,
    @SerialName("token_expires_at")
    val tokenExpiresAt: String = ""
)

@Serializable
data class AuthResponse(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("refresh_token")
    val refreshToken: String,
    @SerialName("token_type")
    val tokenType: String = "Bearer",
    @SerialName("expires_in")
    val expiresIn: Long = 900,
    val user: UserProfile
)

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

class SessionExpiredException(
    message: String = "Sesi login telah berakhir, silakan masuk kembali."
) : Exception(message)

// ===================== BAGIAN 2: MODEL 3 TABEL TUGAS KULIAH =====================

@Serializable
data class MataKuliah(
    val id: Long = 0,
    val nama: String,
    val dosen: String
)

@Serializable
data class MataKuliahRingkas(
    val nama: String,
    val dosen: String
)

// Tabel 2: tugas (dilengkapi fotoBase64 untuk menyimpan foto lampiran kamera di database)
@Serializable
data class Tugas(
    val id: Long = 0,
    val nama: String,
    @SerialName("mata_kuliah_id")
    val mataKuliahId: Long,
    val selesai: Boolean = false,
    @SerialName("foto_base64")
    val fotoBase64: String? = null,
    @SerialName("created_at")
    val dibuatPada: String = "",
    @SerialName("mata_kuliah")
    val mataKuliah: MataKuliahRingkas? = null
)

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
    @SerialName("mata_kuliah_id") val mataKuliahId: Long,
    @SerialName("foto_base64") val fotoBase64: String? = null
)

// Untuk PATCH tugas: field bernilai null tidak dikirim sehingga kita bisa ubah sebagian saja
// Kirim fotoBase64 = "" untuk menghapus foto lampiran dari database
@Serializable
data class UbahTugasRequest(
    val nama: String? = null,
    @SerialName("mata_kuliah_id") val mataKuliahId: Long? = null,
    val selesai: Boolean? = null,
    @SerialName("foto_base64") val fotoBase64: String? = null
)

@Serializable
data class BuatCatatanRequest(
    @SerialName("tugas_id") val tugasId: Long,
    val isi: String
)

@Serializable
data class SuksesResponse(val sukses: Boolean = true, val pesan: String = "")

@Serializable
data class ErrorResponse(val error: String = "", val code: String = "")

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
