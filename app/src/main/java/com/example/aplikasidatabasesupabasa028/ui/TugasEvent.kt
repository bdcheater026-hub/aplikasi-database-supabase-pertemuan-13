package com.example.aplikasidatabasesupabasa028.ui

import com.example.aplikasidatabasesupabasa028.data.Tugas

/**
 * TugasEvent.kt
 *
 * Daftar seluruh aksi (event) yang dilakukan pengguna di layar utama TugasScreen.
 * Layar Compose tinggal mengirim event ini ke TugasViewModel, lalu ViewModel yang memprosesnya.
 */
sealed interface TugasEvent {

    // ----- Aksi untuk tugas & foto lampiran -----
    data class NamaTugasBerubah(val nilai: String) : TugasEvent                  // user mengetik nama tugas
    data class MataKuliahDipilih(val id: Long) : TugasEvent                      // user memilih mata kuliah di dropdown
    data object Simpan : TugasEvent                                              // klik tombol Simpan / Perbarui
    data class ToggleSelesai(val tugas: Tugas) : TugasEvent                      // centang checkbox selesai
    data class SimpanFotoTugas(val tugasId: Long, val fotoBase64: String) : TugasEvent // simpan/hapus foto kamera tugas ke DB
    data class Hapus(val id: Long) : TugasEvent                                  // klik tombol Hapus tugas
    data class MulaiUbah(val tugas: Tugas) : TugasEvent                          // klik tombol Ubah tugas
    data object BatalUbah : TugasEvent                                           // klik Batal saat mode ubah

    // ----- Aksi untuk mata kuliah -----
    data class NamaMkBerubah(val nilai: String) : TugasEvent                     // mengetik nama mata kuliah
    data class DosenMkBerubah(val nilai: String) : TugasEvent                    // mengetik nama dosen
    data object SimpanMataKuliah : TugasEvent                                    // klik Tambah Mata Kuliah
    data class HapusMataKuliah(val id: Long) : TugasEvent                        // klik Hapus mata kuliah

    // ----- Aksi untuk catatan -----
    data class TambahCatatan(val tugasId: Long, val isi: String) : TugasEvent    // tambah catatan di bawah tugas
    data class HapusCatatan(val id: Long) : TugasEvent                           // hapus satu catatan

    // ----- Aksi untuk pengaturan lokal (DataStore) -----
    data class NamaMahasiswaBerubah(val nilai: String) : TugasEvent              // mengetik nama lokal
    data object SimpanNamaMahasiswa : TugasEvent                                 // klik Simpan Nama Lokal
    data class HanyaBelumSelesaiBerubah(val nilai: Boolean) : TugasEvent         // geser saklar filter

    // ----- Muat ulang semua data dari server -----
    data object MuatUlang : TugasEvent
}
