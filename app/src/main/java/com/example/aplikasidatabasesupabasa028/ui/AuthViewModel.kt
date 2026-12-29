package com.example.aplikasidatabasesupabasa028.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aplikasidatabasesupabasa028.data.AuthRepository
import com.example.aplikasidatabasesupabasa028.data.formatWaktu
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AuthViewModel.kt
 *
 * Otak pengatur seluruh siklus sesi pengguna di aplikasi Android:
 * 1. Mengecek sesi tersimpan saat aplikasi baru dibuka (Session Persistence).
 * 2. Menangani Login, Register, Update/Hapus Foto Profil ke Supabase, dan Logout.
 * 3. Menangkap sinyal `sessionExpiredEvents` kalau Refresh Token ikut kedaluwarsa (> 7 hari)
 *    supaya layar otomatis kembali ke halaman Login tanpa macet di pesan error.
 * 4. Menyediakan tombol uji Auto-Refresh Token dan uji Autorisasi RBAC Admin buat demo.
 */
class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepo = AuthRepository(application)

    // _state hanya bisa diubah di dalam ViewModel; `state` dibaca oleh UI Jetpack Compose
    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        // Pantau sinyal jika Refresh Token ikut kedaluwarsa -> otomatis kembalikan layar ke Login
        viewModelScope.launch {
            authRepo.sessionExpiredEvents.collect { alasan ->
                _state.value = AuthUiState.Unauthenticated(pesanError = alasan)
            }
        }
        // Cek apakah user sebelumnya sudah login saat aplikasi baru dibuka
        cekSesiTersimpan()
    }

    // Validasi token tersimpan ke GET /api/auth/profile (kalau Access Token habis, otomatis di-refresh)
    private fun cekSesiTersimpan() {
        if (!authRepo.isLoggedIn()) {
            _state.value = AuthUiState.Unauthenticated()
            return
        }

        viewModelScope.launch {
            authRepo.muatProfilServer()
                .onSuccess { profil ->
                    _state.value = AuthUiState.Authenticated(user = profil)
                }
                .onFailure { err ->
                    val cached = authRepo.getCachedUser()
                    if (authRepo.isLoggedIn() && cached != null) {
                        _state.value = AuthUiState.Authenticated(
                            user = cached,
                            infoKeamanan = "Mode sesi tersimpan: ${err.message}",
                            infoError = true
                        )
                    } else {
                        _state.value = AuthUiState.Unauthenticated(
                            pesanError = "Sesi telah habis, silakan login kembali."
                        )
                    }
                }
        }
    }

    // Dipanggil saat user menekan tombol "Masuk Sekarang" di AuthScreen
    fun login(identifier: String, password: String) {
        _state.value = AuthUiState.Loading
        viewModelScope.launch {
            authRepo.login(identifier, password)
                .onSuccess { user ->
                    _state.value = AuthUiState.Authenticated(
                        user = user,
                        infoKeamanan = "Login berhasil. JWT disimpan aman di EncryptedSharedPreferences (AES-256)."
                    )
                }
                .onFailure { err ->
                    _state.value = AuthUiState.Unauthenticated(
                        pesanError = err.message ?: "Login gagal"
                    )
                }
        }
    }

    // Dipanggil saat user menekan tombol "Daftar & Masuk" di AuthScreen
    fun register(
        nama: String,
        username: String,
        email: String,
        password: String,
        role: String
    ) {
        _state.value = AuthUiState.Loading
        viewModelScope.launch {
            authRepo.register(nama, username, email, password, role)
                .onSuccess { user ->
                    _state.value = AuthUiState.Authenticated(
                        user = user,
                        infoKeamanan = "Akun @${user.username} berhasil dibuat (Password di-hash PBKDF2-SHA256)."
                    )
                }
                .onFailure { err ->
                    _state.value = AuthUiState.Unauthenticated(
                        pesanError = err.message ?: "Registrasi gagal"
                    )
                }
        }
    }

    // Dipanggil setelah kamera mengembalikan foto profil (atau tombol Hapus Foto diklik)
    fun simpanFotoProfil(fotoBase64: String) {
        val current = _state.value as? AuthUiState.Authenticated ?: return
        viewModelScope.launch {
            authRepo.simpanFotoProfil(fotoBase64)
                .onSuccess { profilBaru ->
                    val pesan = if (fotoBase64.isBlank()) {
                        "Foto profil berhasil dihapus dari database."
                    } else {
                        "Foto profil berhasil disimpan ke database Supabase."
                    }
                    _state.value = AuthUiState.Authenticated(
                        user = profilBaru,
                        infoKeamanan = pesan,
                        infoError = false
                    )
                }
                .onFailure { err ->
                    _state.value = current.copy(
                        infoKeamanan = "Gagal menyimpan foto profil: ${err.message}",
                        infoError = true
                    )
                }
        }
    }

    // Dipanggil saat klik tombol "Uji Token Expired" buat membuktikan auto-refresh token bekerja
    fun ujiAutoRefreshToken() {
        val current = _state.value as? AuthUiState.Authenticated ?: return
        viewModelScope.launch {
            authRepo.ujiSimulasiAutoRefresh()
                .onSuccess { profilBaru ->
                    _state.value = AuthUiState.Authenticated(
                        user = profilBaru,
                        infoKeamanan = "Auto-Refresh berhasil. Access Token lama (401) otomatis diperbarui via /api/auth/refresh. Berlaku s.d. ${
                            formatWaktu(profilBaru.tokenExpiresAt)
                        }",
                        infoError = false
                    )
                }
                .onFailure { err ->
                    if (authRepo.isLoggedIn()) {
                        _state.value = current.copy(
                            infoKeamanan = "Gagal uji auto-refresh: ${err.message}",
                            infoError = true
                        )
                    }
                }
        }
    }

    // Dipanggil saat klik tombol "Uji Endpoint Admin" buat demo Autorisasi RBAC (200 vs 403)
    fun ujiAutorisasiAdmin() {
        val current = _state.value as? AuthUiState.Authenticated ?: return
        viewModelScope.launch {
            authRepo.ujiStatistikAdmin()
                .onSuccess { stat ->
                    _state.value = current.copy(
                        infoKeamanan = "Autorisasi RBAC Diterima (200 OK - Role ${stat.role}): " +
                            "${stat.totalPengguna} pengguna, ${stat.totalMataKuliah} MK, " +
                            "${stat.totalTugas} tugas, ${stat.totalCatatan} catatan.",
                        infoError = false
                    )
                }
                .onFailure { err ->
                    _state.value = current.copy(
                        infoKeamanan = err.message ?: "Akses ditolak (403 Forbidden)",
                        infoError = true
                    )
                }
        }
    }

    // Dipanggil saat klik Logout: cabut Refresh Token di server + hapus token lokal + balik ke Login
    fun logout() {
        viewModelScope.launch {
            authRepo.logout()
            _state.value = AuthUiState.Unauthenticated(
                pesanInfo = "Anda telah logout. Token sesi sudah dihapus secara aman."
            )
        }
    }
}
