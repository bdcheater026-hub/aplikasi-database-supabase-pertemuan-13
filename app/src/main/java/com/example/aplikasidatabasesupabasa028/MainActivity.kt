package com.example.aplikasidatabasesupabasa028

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aplikasidatabasesupabasa028.ui.AuthScreen
import com.example.aplikasidatabasesupabasa028.ui.AuthUiState
import com.example.aplikasidatabasesupabasa028.ui.AuthViewModel
import com.example.aplikasidatabasesupabasa028.ui.TugasScreen
import com.example.aplikasidatabasesupabasa028.ui.theme.Aplikasidatabasesupabasa028Theme

/**
 * MainActivity.kt
 *
 * Ini adalah gerbang utama saat aplikasi pertama kali dijalankan di HP atau Emulator.
 * Ada dua hal penting yang diatur di sini:
 * 1. Memasang `FLAG_SECURE` pada window sebelum layar digambar, supaya halaman Login,
 *    Register, dan layar aplikasi tidak bisa di-screenshot, direkam layar, ataupun diintip
 *    preview-nya dari menu Recent Apps.
 * 2. Memasang `RootAppNavigation()` yang otomatis menentukan tampilan berdasarkan status sesi:
 *    - Kalau belum login -> buka halaman Login & Register (`AuthScreen`).
 *    - Kalau sudah login -> langsung masuk ke Dashboard Profil & Daftar Tugas (`TugasScreen`).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Blokir screenshot, screen recording, dan preview di Recent Apps (sesuai materi Slide 15 & 23)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        // Biar tampilan aplikasi rapi penuh sampai ke area status bar dan navigation bar
        enableEdgeToEdge()

        setContent {
            Aplikasidatabasesupabasa028Theme {
                // Scaffold memberi jarak aman (innerPadding) supaya konten tidak ketutup jam/status bar
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        RootAppNavigation()
                    }
                }
            }
        }
    }
}

/**
 * Pengatur perpindahan layar otomatis berbasis state dari AuthViewModel.
 * Begitu user berhasil login, logout, atau tokennya habis total, layar langsung berpindah sendiri.
 */
@Composable
private fun RootAppNavigation(authViewModel: AuthViewModel = viewModel()) {
    val authState by authViewModel.state.collectAsStateWithLifecycle()

    when (val s = authState) {
        // Saat aplikasi baru dibuka dan masih mengecek token tersimpan di EncryptedSharedPreferences
        AuthUiState.CheckingSession -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        // Saat tombol Login atau Register sedang mengirim request ke Cloudflare Workers
        AuthUiState.Loading -> {
            AuthScreen(
                isLoading = true,
                onLogin = authViewModel::login,
                onRegister = authViewModel::register
            )
        }

        // Saat user belum punya sesi (atau baru logout / sesi berakhir) -> tampilkan Login & Register
        is AuthUiState.Unauthenticated -> {
            AuthScreen(
                isLoading = false,
                pesanInfo = s.pesanInfo,
                pesanError = s.pesanError,
                onLogin = authViewModel::login,
                onRegister = authViewModel::register
            )
        }

        // Saat user sudah terautentikasi dengan JWT -> tampilkan Dashboard Profil & Tugas Kuliah
        is AuthUiState.Authenticated -> {
            TugasScreen(
                currentUser = s.user,
                infoKeamanan = s.infoKeamanan,
                infoError = s.infoError,
                onUjiAutoRefresh = authViewModel::ujiAutoRefreshToken,
                onUjiAutorisasiAdmin = authViewModel::ujiAutorisasiAdmin,
                onLogout = authViewModel::logout
            )
        }
    }
}
