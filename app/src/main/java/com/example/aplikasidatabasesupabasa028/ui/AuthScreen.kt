package com.example.aplikasidatabasesupabasa028.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * AuthScreen.kt
 *
 * Halaman Masuk (Login) dan Daftar Akun (Register) yang dibuat dengan Jetpack Compose.
 * Proteksi keamanan UI yang diterapkan di layar ini (sesuai Slide 15, 22, 26, dan 29):
 * 1. Anti-Screenshot (`FLAG_SECURE`) dikunci aktif selama halaman Login/Register dibuka,
 *    jadi tidak bisa di-screenshot maupun direkam layar.
 * 2. Input password ditutup karakter titik memakai `PasswordVisualTransformation()`, lengkap
 *    dengan tombol "Lihat" / "Tutup" supaya user bisa mengecek ketikan sendiri.
 * 3. Memakai `KeyboardType.Password` dan `KeyboardType.Email` agar keyboard HP tidak menyimpan
 *    saran kata untuk password.
 * 4. Validasi tombol aktif (`enabled = isValid`): tombol Login/Register otomatis mati kalau
 *    format email/username salah atau panjang password masih kurang dari 6 karakter.
 */
@Composable
fun AuthScreen(
    isLoading: Boolean,
    pesanInfo: String? = null,
    pesanError: String? = null,
    onLogin: (identifier: String, password: String) -> Unit,
    onRegister: (nama: String, username: String, email: String, password: String, role: String) -> Unit
) {
    val context = LocalContext.current

    // Pastikan FLAG_SECURE selalu terpasang selama layar Login/Register tampil di depan
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        onDispose {
            // FLAG_SECURE tetap dipertahankan oleh MainActivity
        }
    }

    // Penanda tab aktif: false = halaman Login, true = halaman Register
    // Pakai rememberSaveable supaya isi ketikan tidak hilang kalau layar HP diputar (rotate)
    var modeRegister by rememberSaveable { mutableStateOf(false) }

    // State isi form Login
    var loginIdentifier by rememberSaveable { mutableStateOf("") }
    var loginPassword by rememberSaveable { mutableStateOf("") }
    var showLoginPassword by rememberSaveable { mutableStateOf(false) }

    // State isi form Register
    var regNama by rememberSaveable { mutableStateOf("") }
    var regUsername by rememberSaveable { mutableStateOf("") }
    var regEmail by rememberSaveable { mutableStateOf("") }
    var regPassword by rememberSaveable { mutableStateOf("") }
    var regConfirmPassword by rememberSaveable { mutableStateOf("") }
    var regRole by rememberSaveable { mutableStateOf("Mahasiswa") }
    var showRegPassword by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding() // supaya form otomatis naik saat keyboard HP muncul
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Tugas Kuliah Supabase 028",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Keamanan Mobile: JWT Bearer Token | AES-256 Keystore | Anti-Screenshot (FLAG_SECURE)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Tombol pindah tab antara Masuk (Login) dan Daftar (Register)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!modeRegister) {
                Button(
                    onClick = { modeRegister = false },
                    modifier = Modifier.weight(1f)
                ) { Text("Masuk (Login)") }
                OutlinedButton(
                    onClick = { modeRegister = true },
                    modifier = Modifier.weight(1f)
                ) { Text("Daftar (Register)") }
            } else {
                OutlinedButton(
                    onClick = { modeRegister = false },
                    modifier = Modifier.weight(1f)
                ) { Text("Masuk (Login)") }
                Button(
                    onClick = { modeRegister = true },
                    modifier = Modifier.weight(1f)
                ) { Text("Daftar (Register)") }
            }
        }

        // Kotak pesan info (misalnya setelah berhasil logout)
        pesanInfo?.let { info ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = info,
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Kotak pesan error (misalnya password salah 401 atau email sudah terdaftar 409)
        pesanError?.let { err ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (!modeRegister) {
            // ==================== FORM LOGIN ====================
            // Validasi tombol Masuk sesuai Kuis 6: identifier minimal 3 karakter dan password >= 6 karakter
            val isLoginValid = loginIdentifier.trim().length >= 3 && loginPassword.length >= 6

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Masuk ke Akun Anda",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Gunakan username atau email kampus yang sudah terdaftar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = loginIdentifier,
                        onValueChange = { loginIdentifier = it },
                        label = { Text("Username atau Email") },
                        placeholder = { Text("contoh: rafli028 atau mhs@kampus.ac.id") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Input password dengan masking titik + tombol toggle Lihat/Tutup
                    OutlinedTextField(
                        value = loginPassword,
                        onValueChange = { loginPassword = it },
                        label = { Text("Password (min. 6 karakter)") },
                        visualTransformation = if (showLoginPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            TextButton(onClick = { showLoginPassword = !showLoginPassword }) {
                                Text(if (showLoginPassword) "Tutup" else "Lihat")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { onLogin(loginIdentifier, loginPassword) },
                        enabled = isLoginValid,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Masuk Sekarang")
                    }

                    TextButton(
                        onClick = { modeRegister = true },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Belum punya akun? Daftar akun baru")
                    }
                }
            }
        } else {
            // ==================== FORM REGISTER ====================
            val usernameTrim = regUsername.trim()
            val emailTrim = regEmail.trim()
            val usernameValid = Regex("^[a-zA-Z0-9_.]{3,30}$").matches(usernameTrim)
            val emailValid = emailTrim.contains("@") && emailTrim.contains(".")
            val passValid = regPassword.length >= 6
            val confirmValid = regPassword == regConfirmPassword && regConfirmPassword.isNotEmpty()
            val isRegisterValid = regNama.trim().isNotEmpty() &&
                usernameValid &&
                emailValid &&
                passValid &&
                confirmValid

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Registrasi Akun Baru",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Password tidak disimpan mentah di database, melainkan di-hash PBKDF2-HMAC-SHA256 + Random Salt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = regNama,
                        onValueChange = { regNama = it },
                        label = { Text("Nama Lengkap") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = regUsername,
                        onValueChange = { regUsername = it },
                        label = { Text("Username (3-30 huruf/angka/_)") },
                        singleLine = true,
                        supportingText = {
                            if (regUsername.isNotEmpty() && !usernameValid) {
                                Text("Hanya huruf, angka, titik, atau underscore (3-30 karakter)")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = regEmail,
                        onValueChange = { regEmail = it },
                        label = { Text("Email") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        supportingText = {
                            if (regEmail.isNotEmpty() && !emailValid) {
                                Text("Masukkan alamat email yang valid (mengandung @)")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = regPassword,
                        onValueChange = { regPassword = it },
                        label = { Text("Password (min. 6 karakter)") },
                        visualTransformation = if (showRegPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            TextButton(onClick = { showRegPassword = !showRegPassword }) {
                                Text(if (showRegPassword) "Tutup" else "Lihat")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = regConfirmPassword,
                        onValueChange = { regConfirmPassword = it },
                        label = { Text("Konfirmasi Password") },
                        visualTransformation = if (showRegPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        supportingText = {
                            if (regConfirmPassword.isNotEmpty() && !confirmValid) {
                                Text("Konfirmasi password belum sama")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider()

                    // Pilihan Role disediakan agar saat demo bisa menguji beda Mahasiswa (403) vs Admin (200)
                    Text(
                        text = "Role Akun (untuk uji Autorisasi RBAC):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = regRole == "Mahasiswa",
                            onClick = { regRole = "Mahasiswa" },
                            label = { Text("Mahasiswa") }
                        )
                        FilterChip(
                            selected = regRole == "Admin",
                            onClick = { regRole = "Admin" },
                            label = { Text("Admin") }
                        )
                    }

                    Button(
                        onClick = {
                            onRegister(
                                regNama.trim(),
                                usernameTrim,
                                emailTrim,
                                regPassword,
                                regRole
                            )
                        },
                        enabled = isRegisterValid,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Daftar & Masuk")
                    }

                    TextButton(
                        onClick = { modeRegister = false },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Sudah punya akun? Masuk di sini")
                    }
                }
            }
        }

        // Info ringkas lapisan proteksi yang aktif di layar Login & Register
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Proteksi Keamanan Aktif:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "- Anti-Screenshot dan Screen Record (WindowManager.LayoutParams.FLAG_SECURE)\n" +
                        "- Transmisi wajib HTTPS (network_security_config.xml)\n" +
                        "- Password tidak pernah disimpan di HP, hanya JWT di EncryptedSharedPreferences",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
