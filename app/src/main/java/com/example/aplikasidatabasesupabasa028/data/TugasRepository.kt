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
 * Perantara antara TugasViewModel dengan API CRUD (mata_kuliah, tugas, catatan)
 * serta DataStore lokal untuk pengaturan non-sensitif (nama catatan lokal & filter).
 *
 * Semua panggilan jaringan di sini otomatis memakai `RetrofitClient.getApi(context)`,
 * artinya otomatis membawa Header Bearer Token dan otomatis refresh saat Access Token habis.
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

    // ---------- Operasi CRUD Tugas Kuliah ----------
    suspend fun ambilTugas(hanyaBelumSelesai: Boolean) =
        panggilApi { api.ambilTugas(if (hanyaBelumSelesai) true else null) }

    suspend fun tambahTugas(nama: String, mataKuliahId: Long) =
        panggilApi { api.tambahTugas(BuatTugasRequest(nama, mataKuliahId)) }

    suspend fun ubahTugas(id: Long, nama: String, mataKuliahId: Long) =
        panggilApi { api.ubahTugas(id, UbahTugasRequest(nama = nama, mataKuliahId = mataKuliahId)) }

    suspend fun ubahStatusSelesai(id: Long, selesai: Boolean) =
        panggilApi { api.ubahTugas(id, UbahTugasRequest(selesai = selesai)) }

    suspend fun hapusTugas(id: Long) = panggilApi { api.hapusTugas(id) }

    // ---------- Operasi CRUD Catatan Tugas ----------
    suspend fun ambilCatatan() = panggilApi { api.ambilCatatan() }

    suspend fun tambahCatatan(tugasId: Long, isi: String) =
        panggilApi { api.tambahCatatan(BuatCatatanRequest(tugasId, isi)) }

    suspend fun hapusCatatan(id: Long) = panggilApi { api.hapusCatatan(id) }

    /**
     * Pembungkus semua panggilan API CRUD:
     * - Menangkap error koneksi (IOException).
     * - Jika tetap dapat HTTP 401 (artinya Refresh Token juga sudah kedaluwarsa),
     *   langsung bersihkan sesi dan lempar `SessionExpiredException` supaya user kembali ke Login.
     * - Jika dapat error lain (misal 403 Forbidden / 400 Bad Request), baca pesan dari server.
     */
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
