package com.example.aplikasidatabasesupabasa028.ui

import com.example.aplikasidatabasesupabasa028.data.Catatan
import com.example.aplikasidatabasesupabasa028.data.MataKuliah
import com.example.aplikasidatabasesupabasa028.data.Tugas

/**
 * UiState = "kumpulan data yang sedang tampil di layar".
 * Kalau ada isi yang berubah, layar otomatis digambar ulang (Compose).
 * Data tugas/mata kuliah/catatan di sini berasal dari Supabase (lewat backend Cloudflare Workers).
 */
data class TugasUiState(
    // Daftar tugas dari server (sudah ada info mata kuliahnya hasil JOIN)
    val daftar: List<Tugas> = emptyList(),

    // Daftar mata kuliah (buat dropdown & daftar mata kuliah)
    val daftarMataKuliah: List<MataKuliah> = emptyList(),

    // Catatan dikelompokkan per tugas: key = id tugas, value = daftar catatannya
    val catatanPerTugas: Map<Long, List<Catatan>> = emptyMap(),

    // Isi kolom input "Nama Tugas"
    val namaTugasInput: String = "",

    // id mata kuliah yang sedang dipilih di dropdown
    val mataKuliahDipilihId: Long? = null,

    // Isi kolom input form tambah mata kuliah
    val namaMkInput: String = "",
    val dosenMkInput: String = "",

    // true = sedang mengambil data dari server (loading)
    val sedangMemuat: Boolean = true,

    // Pesan info/error yang muncul di layar (null = tidak ada pesan)
    val pesan: String? = null,
    // true kalau pesan di atas adalah pesan error (supaya warnanya merah)
    val pesanError: Boolean = false,

    // Tugas yang sedang diedit (null = lagi mode tambah, bukan edit)
    val tugasYangDiedit: Tugas? = null,

    // Nama mahasiswa: yang lagi diketik vs yang sudah tersimpan
    val namaMahasiswaInput: String = "",
    val namaMahasiswaTersimpan: String = "",

    // Status saklar filter "Hanya Belum Selesai"
    val hanyaBelumSelesai: Boolean = false
) {
    // true kalau sedang mode edit
    val sedangMengedit: Boolean get() = tugasYangDiedit != null

    // Jumlah tugas yang belum selesai (dihitung dari daftar yang tampil)
    val jumlahBelumSelesai: Int get() = daftar.count { !it.selesai }

    // Mata kuliah yang sedang dipilih (dicari dari daftar berdasarkan id)
    val mataKuliahDipilih: MataKuliah?
        get() = daftarMataKuliah.firstOrNull { it.id == mataKuliahDipilihId }
}
