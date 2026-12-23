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
 * Gerbang utama aplikasi Android:
 * 1. Memasang `FLAG_SECURE` agar halaman Login, Register, dan layar aplikasi tidak bisa di-screenshot.
 * 2. Mengatur perpindahan otomatis dari `AuthScreen` (Login & Register) ke `TugasScreen`
 *    (Dashboard Profil + Foto Kamera ke Supabase + CRUD Tugas Kuliah).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Blokir screenshot, screen recording, dan preview di Recent Apps (sesuai materi Slide 15 & 23)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        enableEdgeToEdge()

        setContent {
            Aplikasidatabasesupabasa028Theme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        RootAppNavigation()
                    }
                }
            }
        }
    }
}

@Composable
private fun RootAppNavigation(authViewModel: AuthViewModel = viewModel()) {
    val authState by authViewModel.state.collectAsStateWithLifecycle()

    when (val s = authState) {
        AuthUiState.CheckingSession -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        AuthUiState.Loading -> {
            AuthScreen(
                isLoading = true,
                onLogin = authViewModel::login,
                onRegister = authViewModel::register
            )
        }

        is AuthUiState.Unauthenticated -> {
            AuthScreen(
                isLoading = false,
                pesanInfo = s.pesanInfo,
                pesanError = s.pesanError,
                onLogin = authViewModel::login,
                onRegister = authViewModel::register
            )
        }

        is AuthUiState.Authenticated -> {
            TugasScreen(
                currentUser = s.user,
                infoKeamanan = s.infoKeamanan,
                infoError = s.infoError,
                onSimpanFotoProfil = authViewModel::simpanFotoProfil,
                onUjiAutoRefresh = authViewModel::ujiAutoRefreshToken,
                onUjiAutorisasiAdmin = authViewModel::ujiAutorisasiAdmin,
                onLogout = authViewModel::logout
            )
        }
    }
}
