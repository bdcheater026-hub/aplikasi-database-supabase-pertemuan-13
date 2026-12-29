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
 * File ini berisi semua "cetakan data" (DTO / Data Transfer Object) yang bentuknya persis
 * sama dengan format JSON yang dikirim dan diterima dari backend Cloudflare Workers.
 * - `@Serializable`: penanda biar library kotlinx.serialization bisa otomatis ubah JSON <-> object Kotlin.
 * - `@SerialName`: jembatan nama field kalau di JSON/Supabase pakai snake_case (misal `foto_base64`),
 *   sedangkan di Kotlin kita pakai gaya camelCase (`fotoBase64`).
 */

// ===================== BAGIAN 1: MODEL AUTENTIKASI, PROFIL & AUTORISASI =====================

// Body JSON untuk POST /api/auth/register (daftar akun baru)
@Serializable
data class RegisterRequest(
    val nama: String,
    val username: String,
    val email: String,
    val password: String,
    val role: String = "Mahasiswa" // default Mahasiswa, bisa pilih Admin buat uji RBAC
)

// Body JSON untuk POST /api/auth/login (identifier boleh diisi username ataupun email)
@Serializable
data class LoginRequest(
    val identifier: String,
    val password: String
)

// Body JSON untuk POST /api/auth/refresh (menukar Refresh Token saat Access Token expired 401)
@Serializable
data class RefreshTokenRequest(
    @SerialName("refresh_token")
    val refreshToken: String
)

// Body JSON untuk POST /api/auth/logout (mencabut sesi Refresh Token di tabel sesi_refresh)
@Serializable
data class LogoutRequest(
    @SerialName("refresh_token")
    val refreshToken: String?
)

// Body JSON untuk PATCH /api/auth/profile (mengubah nama atau simpan/hapus foto profil di Supabase)
// Catatan: kirim string kosong "" pada fotoBase64 kalau user mau menghapus foto profil
@Serializable
data class UpdateProfilRequest(
    val nama: String? = null,
    @SerialName("foto_base64")
    val fotoBase64: String? = null
)

// Data profil pengguna yang dikembalikan oleh server (termasuk foto profil Base64 dari Supabase)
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
    val tokenExpiresAt: String = "" // jam kapan Access Token saat ini kedaluwarsa
)

// Balasan server saat Register, Login, atau Refresh Token berhasil
@Serializable
data class AuthResponse(
    @SerialName("access_token")
    val accessToken: String,        // JWT umur pendek (15 menit) untuk akses endpoint sehari-hari
    @SerialName("refresh_token")
    val refreshToken: String,       // JWT umur panjang (7 hari) untuk memperbarui sesi otomatis
    @SerialName("token_type")
    val tokenType: String = "Bearer",
    @SerialName("expires_in")
    val expiresIn: Long = 900,      // 900 detik = 15 menit
    val user: UserProfile
)

// Balasan khusus endpoint GET /api/admin/statistik (contoh Autorisasi RBAC: hanya Role Admin)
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

// Exception khusus untuk menandakan sesi sudah habis total dan user harus kembali ke Login
class SessionExpiredException(
    message: String = "Sesi login telah berakhir, silakan masuk kembali."
) : Exception(message)

// ===================== BAGIAN 2: MODEL 3 TABEL TUGAS KULIAH =====================

// Tabel 1 di Supabase: `mata_kuliah`
@Serializable
data class MataKuliah(
    val id: Long = 0,
    val nama: String,
    val dosen: String
)

// Versi ringkas mata kuliah yang otomatis ikut terbawa di dalam setiap tugas (hasil JOIN di backend)
@Serializable
data class MataKuliahRingkas(
    val nama: String,
    val dosen: String
)

// Tabel 2 di Supabase: `tugas` (lengkap dengan foto lampiran kamera di kolom `foto_base64`)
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

// Tabel 3 di Supabase: `catatan`
@Serializable
data class Catatan(
    val id: Long = 0,
    @SerialName("tugas_id")
    val tugasId: Long,
    val isi: String,
    @SerialName("created_at")
    val dibuatPada: String = ""
)

// ===================== BAGIAN 3: BODY REQUEST & RESPONSE CRUD =====================

// Body untuk POST /api/mata-kuliah
@Serializable
data class BuatMataKuliahRequest(val nama: String, val dosen: String)

// Body untuk POST /api/tugas (fotoBase64 bersifat opsional saat membuat tugas baru)
@Serializable
data class BuatTugasRequest(
    val nama: String,
    @SerialName("mata_kuliah_id") val mataKuliahId: Long,
    @SerialName("foto_base64") val fotoBase64: String? = null
)

// Body untuk PATCH /api/tugas?id=... (field bernilai null tidak ikut dikirim, jadi bisa ubah sebagian)
// Kirim fotoBase64 = "" kalau ingin menghapus foto lampiran dari database Supabase
@Serializable
data class UbahTugasRequest(
    val nama: String? = null,
    @SerialName("mata_kuliah_id") val mataKuliahId: Long? = null,
    val selesai: Boolean? = null,
    @SerialName("foto_base64") val fotoBase64: String? = null
)

// Body untuk POST /api/catatan
@Serializable
data class BuatCatatanRequest(
    @SerialName("tugas_id") val tugasId: Long,
    val isi: String
)

// Balasan standar backend untuk DELETE dan Logout
@Serializable
data class SuksesResponse(val sukses: Boolean = true, val pesan: String = "")

// Format pesan error JSON dari Cloudflare Worker: { "error": "...", "code": "..." }
@Serializable
data class ErrorResponse(val error: String = "", val code: String = "")

/**
 * Mengubah teks tanggal format ISO dari server/Supabase (misal "2026-12-29T06:00:00+00:00")
 * menjadi format lokal Indonesia sesuai jam HP (misal "29 Des 2026, 13:00").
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
