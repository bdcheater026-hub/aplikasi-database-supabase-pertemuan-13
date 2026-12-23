package com.example.aplikasidatabasesupabasa028.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

/**
 * FotoHelper.kt
 *
 * Kumpulan fungsi bantu untuk mengolah foto hasil jepretan kamera sebelum dikirim ke
 * database Supabase dan saat menampilkan kembali foto Base64 dari database ke layar Compose.
 */

/**
 * Mengecilkan ukuran foto (maksimal sisi terpanjang 480 px) dan mengompresnya ke format JPEG
 * kualitas 65%, lalu mengubahnya menjadi teks Base64 agar ringan saat dikirim ke Cloudflare Workers
 * dan disimpan di kolom `foto_base64` Supabase.
 */
fun bitmapKeBase64Jpeg(bitmap: Bitmap, maxDimensi: Int = 480, kualitas: Int = 65): String {
    val lebar = bitmap.width
    val tinggi = bitmap.height
    val skala = minOf(
        1f,
        maxDimensi.toFloat() / maxOf(lebar, tinggi).coerceAtLeast(1)
    )

    val bitmapKecil = if (skala < 1f) {
        Bitmap.createScaledBitmap(
            bitmap,
            (lebar * skala).toInt().coerceAtLeast(1),
            (tinggi * skala).toInt().coerceAtLeast(1),
            true
        )
    } else {
        bitmap
    }

    val output = ByteArrayOutputStream()
    bitmapKecil.compress(Bitmap.CompressFormat.JPEG, kualitas, output)
    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
}

/**
 * Mengubah teks Base64 dari database Supabase kembali menjadi ImageBitmap
 * supaya bisa langsung ditampilkan dengan komponen `Image(...)` Jetpack Compose.
 */
fun base64KeImageBitmap(base64: String?): ImageBitmap? {
    if (base64.isNullOrBlank()) return null
    return try {
        val bersih = base64.substringAfter("base64,", base64)
        val bytes = Base64.decode(bersih, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
