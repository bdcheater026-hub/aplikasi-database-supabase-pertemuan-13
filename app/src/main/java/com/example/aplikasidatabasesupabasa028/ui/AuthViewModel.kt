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
 * Otak pengatur sesi autentikasi aplikasi.
 * Tugas utamanya:
 * 1. Session Persistence: Begitu aplikasi dibuka ulang dari Recent Apps, blok `init` langsung
 *    mengecek apakah masih ada token di EncryptedSharedPreferences. Kalau masih valid (atau
 *    berhasil diperbarui otomatis pakai Refresh Token), user langsung masuk ke Dashboard.
 * 2. Menangkap sinyal `sessionExpiredEvents` dari TokenAuthenticator kalau Refresh Token juga
 *    sudah kedaluwarsa, lalu otomatis mengarahkan user kembali ke layar Login (tidak macet di error).
 * 3. Memproses tombol Login, Register, Uji Token Expired, Uji Endpoint Admin (RBAC), dan Logout.
 */
class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepo = AuthRepository(application)

    // _state cuma bisa diubah di dalam ViewModel ini; `state` dibaca oleh UI Compose
    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.CheckingSession)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        // Dengarkan notifikasi jika Refresh Token ikut habis -> langsung kembalikan layar ke Login
        viewModelScope.launch {
            authRepo.sessionExpiredEvents.collect { alasan ->
                _state.value = AuthUiState.Unauthenticated(pesanError = alasan)
            }
        }
        // Cek sesi yang tersimpan saat aplikasi baru dibuka
        cekSesiTersimpan()
    }

    // Mengecek token lokal lalu memverifikasinya ke server lewat GET /api/auth/profile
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
                    // Kalau gagal cuma karena sinyal HP putus sementara dan token lokal masih ada,
                    // tampilkan profil tersimpan dulu. Tapi kalau token sudah dihapus karena 401, balik ke Login.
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

    // Dipanggil saat user menekan tombol "Masuk Sekarang" di halaman Login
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

    // Dipanggil saat user menekan tombol "Daftar & Masuk" di halaman Register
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

    // Dipanggil saat user klik tombol "Uji Token Expired" buat demo Auto-Refresh Token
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

    // Dipanggil saat user klik tombol "Uji Endpoint Admin" buat demo Autorisasi RBAC (200 OK vs 403 Forbidden)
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

    // Dipanggil saat user klik Logout: cabut token di server + bersihkan penyimpanan lokal + balik ke Login
    fun logout() {
        viewModelScope.launch {
            authRepo.logout()
            _state.value = AuthUiState.Unauthenticated(
                pesanInfo = "Anda telah logout. Token sesi sudah dihapus secara aman."
            )
        }
    }
}
