package com.example.aplikasidatabasesupabasa028.data

import android.content.Context
import com.example.aplikasidatabasesupabasa028.security.TokenManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException
import java.io.IOException

/**
 * TugasRepository.kt
 *
 * Penghubung antara TugasViewModel dengan endpoint CRUD (mata_kuliah, tugas + foto lampiran, catatan)
 * serta Jetpack DataStore lokal untuk pengaturan ringan yang tidak sensitif.
 *
 * Semua request di sini memakai `RetrofitClient.getApi(context)`, sehingga otomatis membawa
 * Header `Authorization: Bearer <access_token>` dan otomatis refresh jika Access Token expired.
 */
class TugasRepository(
    context: Context,
    private val pengaturan: PengaturanDataStore
) {
    private val appContext = context.applicationContext
    private val api: ApiService = RetrofitClient.getApi(appContext)
    private val tokenManager = TokenManager.getInstance(appContext)

    // ---------- Pengaturan lokal non-sensitif (DataStore) ----------
    val namaPengguna: Flow<String> = pengaturan.namaPengguna
    val hanyaBelumSelesai: Flow<Boolean> = pengaturan.hanyaBelumSelesai

    suspend fun simpanNama(nama: String) = pengaturan.simpanNama(nama)
    suspend fun simpanHanyaBelumSelesai(nilai: Boolean) = pengaturan.simpanHanyaBelumSelesai(nilai)

    // ---------- Operasi CRUD Mata Kuliah ----------
    suspend fun ambilMataKuliah() = panggilApi { api.ambilMataKuliah() }

    suspend fun tambahMataKuliah(nama: String, dosen: String) =
        panggilApi { api.tambahMataKuliah(BuatMataKuliahRequest(nama, dosen)) }

    suspend fun hapusMataKuliah(id: Long) = panggilApi { api.hapusMataKuliah(id) }

    // ---------- Operasi CRUD Tugas & Foto Lampiran ----------
    suspend fun ambilTugas(hanyaBelumSelesai: Boolean) =
        panggilApi { api.ambilTugas(if (hanyaBelumSelesai) true else null) }

    suspend fun tambahTugas(nama: String, mataKuliahId: Long) =
        panggilApi { api.tambahTugas(BuatTugasRequest(nama, mataKuliahId)) }

    suspend fun ubahTugas(id: Long, nama: String, mataKuliahId: Long) =
        panggilApi { api.ubahTugas(id, UbahTugasRequest(nama = nama, mataKuliahId = mataKuliahId)) }

    suspend fun ubahStatusSelesai(id: Long, selesai: Boolean) =
        panggilApi { api.ubahTugas(id, UbahTugasRequest(selesai = selesai)) }

    // Simpan foto hasil kamera (Base64 JPEG) ke kolom `foto_base64` tugas di Supabase
    // Kirim string kosong "" untuk menghapus foto lampiran
    suspend fun simpanFotoTugas(id: Long, fotoBase64: String) =
        panggilApi { api.ubahTugas(id, UbahTugasRequest(fotoBase64 = fotoBase64)) }

    suspend fun hapusTugas(id: Long) = panggilApi { api.hapusTugas(id) }

    // ---------- Operasi CRUD Catatan Tugas ----------
    suspend fun ambilCatatan() = panggilApi { api.ambilCatatan() }

    suspend fun tambahCatatan(tugasId: Long, isi: String) =
        panggilApi { api.tambahCatatan(BuatCatatanRequest(tugasId, isi)) }

    suspend fun hapusCatatan(id: Long) = panggilApi { api.hapusCatatan(id) }

    // Pembungkus try-catch jaringan: jika masih 401 setelah TokenAuthenticator mencoba refresh,
    // berarti sesi benar-benar berakhir -> hapus token lokal & arahkan kembali ke halaman Login
    private suspend inline fun <T> panggilApi(blok: () -> T): Result<T> = try {
        Result.success(blok())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(
            Exception("Tidak bisa terhubung ke server. Periksa koneksi internet perangkat Anda.")
        )
    } catch (e: HttpException) {
        val pesanServer = try {
            e.response()?.errorBody()?.string()?.let {
                RetrofitClient.json.decodeFromString<ErrorResponse>(it).error
            }
        } catch (_: Exception) {
            null
        }
        if (e.code() == 401) {
            tokenManager.clearSession("Sesi telah habis, silakan login kembali.")
            Result.failure(SessionExpiredException(pesanServer ?: "Sesi habis, silakan login kembali."))
        } else {
            Result.failure(
                Exception(pesanServer?.takeIf { it.isNotBlank() } ?: "Server error (HTTP ${e.code()})")
            )
        }
    } catch (e: Exception) {
        Result.failure(Exception(e.message ?: "Terjadi kesalahan"))
    }
}
