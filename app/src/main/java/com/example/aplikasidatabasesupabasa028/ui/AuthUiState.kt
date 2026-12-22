package com.example.aplikasidatabasesupabasa028.ui

import com.example.aplikasidatabasesupabasa028.data.UserProfile

/**
 * AuthUiState.kt
 *
 * Daftar 4 kondisi (state) yang mungkin dialami layar autentikasi:
 * 1. CheckingSession : Lagi mengecek token tersimpan waktu app baru dibuka.
 * 2. Unauthenticated : Belum login -> tampilkan form Login & Register (plus pesan info/error kalau ada).
 * 3. Loading         : Lagi nunggu balasan login/register dari server.
 * 4. Authenticated   : Sudah login -> bawa data profil user & tampilkan dashboard tugas kuliah.
 */
sealed interface AuthUiState {
    data object CheckingSession : AuthUiState

    data class Unauthenticated(
        val pesanInfo: String? = null,
        val pesanError: String? = null
    ) : AuthUiState

    data object Loading : AuthUiState

    data class Authenticated(
        val user: UserProfile,
        val infoKeamanan: String? = null,
        val infoError: Boolean = false
    ) : AuthUiState
}
