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
 * Otak pengatur sesi autentikasi aplikasi (Login, Register, Session Persistence,
 * Auto-Refresh Token, Uji Autorisasi RBAC, Simpan/Hapus Foto Profil ke Supabase, dan Logout).
 */
class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepo = AuthRepository(application)

    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            authRepo.sessionExpiredEvents.collect { alasan ->
                _state.value = AuthUiState.Unauthenticated(pesanError = alasan)
            }
        }
        cekSesiTersimpan()
    }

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

    // Simpan foto profil hasil kamera (Base64 JPEG) ke tabel `pengguna` di Supabase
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

    fun logout() {
        viewModelScope.launch {
            authRepo.logout()
            _state.value = AuthUiState.Unauthenticated(
                pesanInfo = "Anda telah logout. Token sesi sudah dihapus secara aman."
            )
        }
    }
}
