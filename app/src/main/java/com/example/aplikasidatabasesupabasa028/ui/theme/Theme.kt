package com.example.aplikasidatabasesupabasa028.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Skema warna aplikasi (mode terang). Warna Teal40 & Amber40 didefinisikan di Color.kt
private val LightColorScheme = lightColorScheme(
    primary = Teal40,                 // warna utama (tombol, judul)
    onPrimary = Color.White,          // warna tulisan di atas warna utama
    secondary = Amber40,              // warna aksen
    background = Color(0xFFF4F7FB),   // warna latar belakang layar
    surface = Color.White,            // warna latar kartu
    onBackground = Color(0xFF1E293B), // warna tulisan di atas background
    onSurface = Color(0xFF1E293B)     // warna tulisan di atas kartu
)

// Tema aplikasi: dipasang di MainActivity supaya semua komponen otomatis pakai warna & font ini
@Composable
fun Aplikasidatabasesupabasa028Theme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
