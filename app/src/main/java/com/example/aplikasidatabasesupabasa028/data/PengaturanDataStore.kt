package com.example.aplikasidatabasesupabasa028.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Membuat file Jetpack DataStore bernama "pengaturan_tugas" di penyimpanan lokal HP
private val Context.pengaturanDataStore by preferencesDataStore(name = "pengaturan_tugas")

// Daftar nama key untuk pengaturan non-sensitif
private object KunciPengaturan {
    val NAMA_PENGGUNA = stringPreferencesKey("nama_pengguna")
    val HANYA_BELUM_SELESAI = booleanPreferencesKey("hanya_belum_selesai")
}

/**
 * PengaturanDataStore.kt
 *
 * Khusus untuk menyimpan pengaturan ringan yang TIDAK rahasia (catatan nama lokal dan
 * status saklar filter "Hanya Belum Selesai").
 * Untuk data sensitif seperti JWT Access Token & Refresh Token, penyimpanannya dipisah
 * di `TokenManager.kt` yang terenkripsi AES-256 + Android Keystore.
 */
class PengaturanDataStore(private val context: Context) {

    // Membaca nama mahasiswa yang tersimpan; kalau belum diisi hasilnya string kosong
    val namaPengguna: Flow<String> = context.pengaturanDataStore.data.map { preferensi ->
        preferensi[KunciPengaturan.NAMA_PENGGUNA] ?: ""
    }

    // Membaca status filter "Hanya Belum Selesai"; default-nya false (tampilkan semua)
    val hanyaBelumSelesai: Flow<Boolean> = context.pengaturanDataStore.data.map { preferensi ->
        preferensi[KunciPengaturan.HANYA_BELUM_SELESAI] ?: false
    }

    // Menyimpan nama lokal (spasi berlebih di awal/akhir dibuang pakai trim)
    suspend fun simpanNama(nama: String) {
        context.pengaturanDataStore.edit { preferensi ->
            preferensi[KunciPengaturan.NAMA_PENGGUNA] = nama.trim()
        }
    }

    // Menyimpan status saklar filter
    suspend fun simpanHanyaBelumSelesai(hanyaBelumSelesai: Boolean) {
        context.pengaturanDataStore.edit { preferensi ->
            preferensi[KunciPengaturan.HANYA_BELUM_SELESAI] = hanyaBelumSelesai
        }
    }
}
