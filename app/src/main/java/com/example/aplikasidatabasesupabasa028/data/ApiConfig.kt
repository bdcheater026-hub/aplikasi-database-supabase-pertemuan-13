package com.example.aplikasidatabasesupabasa028.data

import com.example.aplikasidatabasesupabasa028.BuildConfig

/**
 * ApiConfig.kt
 *
 * File ini tempat ngambil alamat utama (BASE_URL) backend Cloudflare Workers.
 * Supaya sesuai aturan keamanan Pertemuan 13 (tidak hardcode konfigurasi langsung di file Kotlin),
 * alamat API ditaruh di file `local.properties` (yang masuk `.gitignore`), lalu dibaca Gradle
 * menjadi `BuildConfig.API_BASE_URL`.
 *
 * Kunci rahasia berat seperti SUPABASE_SECRET_KEY dan JWT_SECRET tidak pernah ditaruh di Android,
 * semuanya disimpan terenkripsi di server Cloudflare Workers supaya aman walau APK di-decompile.
 */
object ApiConfig {
    val BASE_URL: String = BuildConfig.API_BASE_URL
}
