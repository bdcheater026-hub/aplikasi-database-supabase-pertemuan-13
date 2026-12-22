package com.example.aplikasidatabasesupabasa028.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Pengaturan gaya tulisan (font, ukuran, jarak baris) untuk seluruh aplikasi
val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, // pakai font bawaan HP
        fontWeight = FontWeight.Normal,  // ketebalan huruf standar
        fontSize = 16.sp,                // ukuran huruf 16 sp
        lineHeight = 24.sp,              // tinggi baris
        letterSpacing = 0.5.sp           // jarak antar huruf
    )
)
