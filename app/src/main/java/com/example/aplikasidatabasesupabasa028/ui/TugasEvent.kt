package com.example.aplikasidatabasesupabasa028.ui

import com.example.aplikasidatabasesupabasa028.data.Tugas

/**
 * Event = "aksi" yang dilakukan user di layar (ngetik, klik tombol, dll.).
 * Layar tinggal kirim event ke ViewModel, nanti ViewModel yang memproses.
 */
sealed interface TugasEvent {

    // ----- Aksi untuk tugas -----
    data class NamaTugasBerubah(val nilai: String) : TugasEvent   // user ngetik nama tugas
    data class MataKuliahDipilih(val id: Long) : TugasEvent       // user pilih mata kuliah di dropdown
    data object Simpan : TugasEvent                               // klik tombol Simpan / Perbarui
    data class ToggleSelesai(val tugas: Tugas) : TugasEvent       // centang checkbox selesai
    data class Hapus(val id: Long) : TugasEvent                   // klik tombol Hapus tugas
    data class MulaiUbah(val tugas: Tugas) : TugasEvent           // klik tombol Ubah
    data object BatalUbah : TugasEvent                            // klik Batal saat mengedit

    // ----- Aksi untuk mata kuliah -----
    data class NamaMkBerubah(val nilai: String) : TugasEvent      // ngetik nama mata kuliah
    data class DosenMkBerubah(val nilai: String) : TugasEvent     // ngetik nama dosen
    data object SimpanMataKuliah : TugasEvent                     // klik Tambah Mata Kuliah
    data class HapusMataKuliah(val id: Long) : TugasEvent         // klik Hapus mata kuliah

    // ----- Aksi untuk catatan -----
    data class TambahCatatan(val tugasId: Long, val isi: String) : TugasEvent // tambah catatan di tugas
    data class HapusCatatan(val id: Long) : TugasEvent                        // hapus 1 catatan

    // ----- Aksi untuk pengaturan -----
    data class NamaMahasiswaBerubah(val nilai: String) : TugasEvent  // ngetik nama mahasiswa
    data object SimpanNamaMahasiswa : TugasEvent                     // klik Simpan Nama
    data class HanyaBelumSelesaiBerubah(val nilai: Boolean) : TugasEvent // geser saklar filter

    // ----- Muat ulang data dari server (tombol "Muat Ulang") -----
    data object MuatUlang : TugasEvent
}
