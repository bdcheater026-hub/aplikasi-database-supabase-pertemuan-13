package com.example.aplikasidatabasesupabasa028.ui

import com.example.aplikasidatabasesupabasa028.data.Tugas

/**
 * TugasEvent.kt
 *
 * Daftar seluruh aksi yang dilakukan pengguna di layar utama TugasScreen
 * (termasuk menyimpan dan menghapus foto lampiran kamera pada tugas).
 */
sealed interface TugasEvent {

    // ----- Aksi untuk tugas -----
    data class NamaTugasBerubah(val nilai: String) : TugasEvent
    data class MataKuliahDipilih(val id: Long) : TugasEvent
    data object Simpan : TugasEvent
    data class ToggleSelesai(val tugas: Tugas) : TugasEvent
    data class SimpanFotoTugas(val tugasId: Long, val fotoBase64: String) : TugasEvent
    data class Hapus(val id: Long) : TugasEvent
    data class MulaiUbah(val tugas: Tugas) : TugasEvent
    data object BatalUbah : TugasEvent

    // ----- Aksi untuk mata kuliah -----
    data class NamaMkBerubah(val nilai: String) : TugasEvent
    data class DosenMkBerubah(val nilai: String) : TugasEvent
    data object SimpanMataKuliah : TugasEvent
    data class HapusMataKuliah(val id: Long) : TugasEvent

    // ----- Aksi untuk catatan -----
    data class TambahCatatan(val tugasId: Long, val isi: String) : TugasEvent
    data class HapusCatatan(val id: Long) : TugasEvent

    // ----- Aksi untuk pengaturan -----
    data class NamaMahasiswaBerubah(val nilai: String) : TugasEvent
    data object SimpanNamaMahasiswa : TugasEvent
    data class HanyaBelumSelesaiBerubah(val nilai: Boolean) : TugasEvent

    // ----- Muat ulang data dari server -----
    data object MuatUlang : TugasEvent
}
