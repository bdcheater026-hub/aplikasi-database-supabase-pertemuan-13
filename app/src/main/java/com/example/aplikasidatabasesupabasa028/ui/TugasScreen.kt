package com.example.aplikasidatabasesupabasa028.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aplikasidatabasesupabasa028.data.Catatan
import com.example.aplikasidatabasesupabasa028.data.Tugas
import com.example.aplikasidatabasesupabasa028.data.UserProfile
import com.example.aplikasidatabasesupabasa028.data.formatWaktu

/**
 * TugasScreen.kt
 *
 * Halaman utama setelah user berhasil Login/Register.
 * Isinya disusun urut dari atas ke bawah:
 * 1. KartuProfilKeamanan -> menampilkan profil dari JWT, tombol Uji Token Expired (Auto-Refresh),
 *    tombol Uji Endpoint Admin (Autorisasi RBAC 200 vs 403), dan tombol Logout.
 * 2. CameraPermissionCard -> demo Runtime Permission Kamera secara Just-in-Time.
 * 3. KartuPengaturan -> pengaturan ringan lokal memakai DataStore.
 * 4. KartuMataKuliah, FormTugas, dan DaftarTugas -> CRUD 3 tabel Supabase milik user aktif.
 */
@Composable
fun TugasScreen(
    currentUser: UserProfile,
    infoKeamanan: String? = null,
    infoError: Boolean = false,
    onUjiAutoRefresh: () -> Unit,
    onUjiAutorisasiAdmin: () -> Unit,
    onLogout: () -> Unit,
    viewModel: TugasViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Tiap kali akun yang login berubah, langsung muat ulang daftar tugas milik user tersebut
    LaunchedEffect(currentUser.id) {
        viewModel.muatDataPenggunaAktif()
    }

    TugasContent(
        currentUser = currentUser,
        infoKeamanan = infoKeamanan,
        infoError = infoError,
        onUjiAutoRefresh = onUjiAutoRefresh,
        onUjiAutorisasiAdmin = onUjiAutorisasiAdmin,
        onLogout = onLogout,
        state = state,
        onEvent = viewModel::onEvent
    )
}

@Composable
fun TugasContent(
    currentUser: UserProfile,
    infoKeamanan: String?,
    infoError: Boolean,
    onUjiAutoRefresh: () -> Unit,
    onUjiAutorisasiAdmin: () -> Unit,
    onLogout: () -> Unit,
    state: TugasUiState,
    onEvent: (TugasEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Daftar Tugas Kuliah 028", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Supabase 028 | Cloudflare Workers | JWT Bearer + AES-256 Keystore",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Kartu profil & tombol pengujian fitur keamanan Pertemuan 13
        KartuProfilKeamanan(
            user = currentUser,
            infoKeamanan = infoKeamanan,
            infoError = infoError,
            onUjiAutoRefresh = onUjiAutoRefresh,
            onUjiAutorisasiAdmin = onUjiAutorisasiAdmin,
            onLogout = onLogout
        )

        // Kartu izin kamera (Runtime Permission)
        CameraPermissionCard()

        // Kartu pengaturan lokal (DataStore)
        KartuPengaturan(state = state, onEvent = onEvent)

        // Kartu tambah & daftar mata kuliah
        KartuMataKuliah(state = state, onEvent = onEvent)

        // Form tambah / ubah tugas
        FormTugas(state = state, onEvent = onEvent)

        // Menampilkan pesan sukses/error dari operasi CRUD
        state.pesan?.let { pesan ->
            Text(
                text = pesan,
                color = if (state.pesanError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }

        HorizontalDivider()

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.sedangMemuat) "Memuat..."
                else "Jumlah Tugas Belum Selesai: ${state.jumlahBelumSelesai}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onEvent(TugasEvent.MuatUlang) }) { Text("Muat Ulang") }
        }

        DaftarTugas(state = state, onEvent = onEvent)
    }
}

// Kartu profil user yang login + tombol demo Auto-Refresh Token & Autorisasi RBAC Admin + Logout
@Composable
private fun KartuProfilKeamanan(
    user: UserProfile,
    infoKeamanan: String?,
    infoError: Boolean,
    onUjiAutoRefresh: () -> Unit,
    onUjiAutorisasiAdmin: () -> Unit,
    onLogout: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${user.nama} (@${user.username})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${user.email} | Role: ${user.role}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                OutlinedButton(onClick = onLogout) {
                    Text("Logout")
                }
            }

            Text(
                text = "Token: EncryptedSharedPreferences (AES256_SIV + AES256_GCM)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onUjiAutoRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Uji Token Expired")
                }
                OutlinedButton(
                    onClick = onUjiAutorisasiAdmin,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Uji Endpoint Admin")
                }
            }

            infoKeamanan?.let { info ->
                Text(
                    text = info,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (infoError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun KartuPengaturan(
    state: TugasUiState,
    onEvent: (TugasEvent) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val nama = state.namaMahasiswaTersimpan.ifBlank { "belum diatur" }
            Text("Catatan Nama Lokal (DataStore): $nama", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = state.namaMahasiswaInput,
                onValueChange = { onEvent(TugasEvent.NamaMahasiswaBerubah(it)) },
                label = { Text("Nama Mahasiswa") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = { onEvent(TugasEvent.SimpanNamaMahasiswa) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Nama Lokal")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Filter: Hanya Belum Selesai", modifier = Modifier.weight(1f))
                Switch(
                    checked = state.hanyaBelumSelesai,
                    onCheckedChange = { onEvent(TugasEvent.HanyaBelumSelesaiBerubah(it)) }
                )
            }
        }
    }
}

@Composable
private fun KartuMataKuliah(
    state: TugasUiState,
    onEvent: (TugasEvent) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Mata Kuliah Saya", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = state.namaMkInput,
                onValueChange = { onEvent(TugasEvent.NamaMkBerubah(it)) },
                label = { Text("Nama Mata Kuliah") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = state.dosenMkInput,
                onValueChange = { onEvent(TugasEvent.DosenMkBerubah(it)) },
                label = { Text("Dosen Pengampu") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Button(
                onClick = { onEvent(TugasEvent.SimpanMataKuliah) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tambah Mata Kuliah")
            }
            if (state.daftarMataKuliah.isEmpty() && !state.sedangMemuat) {
                Text("Belum ada mata kuliah. Tambahkan dulu sebelum membuat tugas.")
            }
            state.daftarMataKuliah.forEach { mk ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mk.nama, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Dosen: ${mk.dosen}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onEvent(TugasEvent.HapusMataKuliah(mk.id)) }) {
                        Text("Hapus")
                    }
                }
            }
        }
    }
}

@Composable
private fun FormTugas(
    state: TugasUiState,
    onEvent: (TugasEvent) -> Unit
) {
    var menuTerbuka by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (state.sedangMengedit) "Ubah Tugas Kuliah" else "Tambah Tugas Baru",
            style = MaterialTheme.typography.titleMedium
        )
        OutlinedTextField(
            value = state.namaTugasInput,
            onValueChange = { onEvent(TugasEvent.NamaTugasBerubah(it)) },
            label = { Text("Nama Tugas") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Box {
            OutlinedButton(
                onClick = { menuTerbuka = true },
                enabled = state.daftarMataKuliah.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    state.mataKuliahDipilih?.let { "Mata Kuliah: ${it.nama}" }
                        ?: "Pilih Mata Kuliah"
                )
            }
            DropdownMenu(expanded = menuTerbuka, onDismissRequest = { menuTerbuka = false }) {
                state.daftarMataKuliah.forEach { mk ->
                    DropdownMenuItem(
                        text = { Text("${mk.nama} - ${mk.dosen}") },
                        onClick = {
                            onEvent(TugasEvent.MataKuliahDipilih(mk.id))
                            menuTerbuka = false
                        }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onEvent(TugasEvent.Simpan) },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (state.sedangMengedit) "Perbarui" else "Simpan")
            }
            if (state.sedangMengedit) {
                TextButton(onClick = { onEvent(TugasEvent.BatalUbah) }) {
                    Text("Batal")
                }
            }
        }
    }
}

@Composable
private fun DaftarTugas(
    state: TugasUiState,
    onEvent: (TugasEvent) -> Unit
) {
    when {
        state.sedangMemuat -> CircularProgressIndicator()
        state.daftar.isEmpty() -> Text("Tidak ada tugas.")
        else -> state.daftar.forEach { tugas ->
            KartuTugas(
                tugas = tugas,
                catatan = state.catatanPerTugas[tugas.id].orEmpty(),
                onEvent = onEvent
            )
        }
    }
}

@Composable
private fun KartuTugas(
    tugas: Tugas,
    catatan: List<Catatan>,
    onEvent: (TugasEvent) -> Unit
) {
    var catatanBaru by remember(tugas.id) { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = tugas.selesai,
                    onCheckedChange = { onEvent(TugasEvent.ToggleSelesai(tugas)) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tugas.nama,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (tugas.selesai) TextDecoration.LineThrough else TextDecoration.None
                    )
                    Text(
                        text = "Mata Kuliah: ${tugas.mataKuliah?.nama ?: "-"} (${tugas.mataKuliah?.dosen ?: "-"})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = formatWaktu(tugas.dibuatPada),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    TextButton(onClick = { onEvent(TugasEvent.MulaiUbah(tugas)) }) {
                        Text("Ubah")
                    }
                    TextButton(onClick = { onEvent(TugasEvent.Hapus(tugas.id)) }) {
                        Text("Hapus")
                    }
                }
            }

            HorizontalDivider()
            Text("Catatan (${catatan.size})", fontWeight = FontWeight.Medium)
            catatan.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(c.isi)
                        Text(
                            formatWaktu(c.dibuatPada),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onEvent(TugasEvent.HapusCatatan(c.id)) }) {
                        Text("x")
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = catatanBaru,
                    onValueChange = { catatanBaru = it },
                    label = { Text("Catatan baru") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(onClick = {
                    onEvent(TugasEvent.TambahCatatan(tugas.id, catatanBaru))
                    catatanBaru = ""
                }) {
                    Text("Tambah")
                }
            }
        }
    }
}
