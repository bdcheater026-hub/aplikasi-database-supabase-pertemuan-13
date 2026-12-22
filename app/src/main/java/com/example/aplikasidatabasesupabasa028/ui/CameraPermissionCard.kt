package com.example.aplikasidatabasesupabasa028.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * CameraPermissionCard.kt
 *
 * Implementasi Runtime Permission Kamera di Jetpack Compose (sesuai materi Slide 9, 10, dan Kuis 3).
 * Mengikuti 3 prinsip emas Google Play Policy:
 * 1. Least Privilege: cuma minta izin CAMERA karena memang itu yang dibutuhkan, tidak minta kontak/lokasi.
 * 2. Just-in-Time: dialog izin tidak langsung muncul saat app dibuka, baru diminta saat tombol ditekan.
 * 3. Graceful Degradation: kalau user menolak izin (bahkan menolak 2x/permanen di Android 11+),
 *    aplikasi tidak crash, melainkan menampilkan pesan penjelasan ramah dan tombol "Buka Pengaturan".
 */
@Composable
fun CameraPermissionCard() {
    val context = LocalContext.current

    // Cek status awal apakah izin kamera sudah diberikan sebelumnya
    var sudahDiizinkan by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var pesanStatus by remember {
        mutableStateOf(
            if (sudahDiizinkan) "Izin Kamera aktif (siap dipakai foto lampiran tugas)."
            else "Belum diminta (prinsip Just-in-Time)."
        )
    }

    // Penanda kalau user sudah menolak 2x sehingga dialog sistem Android tidak mau muncul lagi
    var perluBukaPengaturan by remember { mutableStateOf(false) }

    // Launcher resmi Jetpack Compose untuk memunculkan popup permintaan izin sistem Android
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        sudahDiizinkan = granted
        if (granted) {
            perluBukaPengaturan = false
            pesanStatus = "Izin Kamera diberikan. Kamera siap digunakan."
        } else {
            val activity = context as? Activity
            // Cek apakah Android masih mengizinkan kita memunculkan popup lagi atau sudah diblokir permanen
            val masihBisaTanyaUlang = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: false

            if (masihBisaTanyaUlang) {
                perluBukaPengaturan = false
                pesanStatus = "Izin Kamera ditolak. Izin ini diperlukan jika Anda ingin memfoto catatan tugas."
            } else {
                // Kasus Kuis 3: ditolak 2x di Android 11+ -> arahkan user ke Pengaturan Aplikasi
                perluBukaPengaturan = true
                pesanStatus = "Izin Kamera ditolak permanen oleh sistem Android. Silakan aktifkan manual lewat Pengaturan Aplikasi."
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Runtime Permission Kamera (Pilar 4)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = pesanStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        // Selalu cek izin terbaru sebelum menjalankan launcher
                        val check = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        )
                        if (check == PackageManager.PERMISSION_GRANTED) {
                            sudahDiizinkan = true
                            perluBukaPengaturan = false
                            pesanStatus = "Kamera sudah diizinkan dan siap dipakai."
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                ) {
                    Text(if (sudahDiizinkan) "Kamera Siap Dipakai" else "Aktifkan Izin Kamera")
                }

                // Tombol jalan pintas ke halaman App Info/Settings kalau izin ditolak permanen
                if (perluBukaPengaturan || !sudahDiizinkan) {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        }
                    ) {
                        Text("Buka Pengaturan")
                    }
                }
            }
        }
    }
}
