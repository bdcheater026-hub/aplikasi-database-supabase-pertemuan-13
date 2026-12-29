package com.example.aplikasidatabasesupabasa028.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aplikasidatabasesupabasa028.data.Catatan
import com.example.aplikasidatabasesupabasa028.data.Tugas
import com.example.aplikasidatabasesupabasa028.data.UserProfile
import com.example.aplikasidatabasesupabasa028.data.formatWaktu

// Penanda target foto mana yang sedang diambil dari kamera: Foto Profil atau Foto Lampiran Tugas
private sealed interface TargetKamera {
    data object FotoProfil : TargetKamera
    data class FotoTugas(val tugasId: Long) : TargetKamera
}

/**
 * TugasScreen.kt
 *
 * Halaman utama setelah user berhasil login.
 * Tidak lagi menampilkan kartu izin kamera mentah di layar:
 * izin kamera (Runtime Permission) baru diminta secara Just-in-Time tepat saat pengguna
 * menekan tombol "Ambil Foto" pada Foto Profil atau pada Kartu Tugas.
 * - Jika izin kamera DISETUJUI -> langsung membuka Kamera Android lalu hasil foto dikompres
 *   dan disimpan permanen ke kolom `foto_base64` di database Supabase.
 * - Jika izin kamera DITOLAK -> kamera tidak dibuka dan muncul pesan penjelasan ramah.
 */
@Composable
fun TugasScreen(
    currentUser: UserProfile,
    infoKeamanan: String? = null,
    infoError: Boolean = false,
    onSimpanFotoProfil: (String) -> Unit,
    onUjiAutoRefresh: () -> Unit,
    onUjiAutorisasiAdmin: () -> Unit,
    onLogout: () -> Unit,
    viewModel: TugasViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Menyimpan target tombol kamera yang barusan diklik user (Foto Profil atau ID Tugas tertentu)
    var targetKamera by remember { mutableStateOf<TargetKamera?>(null) }
    // Pesan error khusus kalau user menolak izin kamera (hanya muncul bila ditolak)
    var pesanTolakKamera by remember { mutableStateOf<String?>(null) }
    var ditolakPermanen by remember { mutableStateOf(false) }

    // Launcher kamera: membuka aplikasi kamera bawaan HP/Emulator dan mengembalikan Bitmap foto
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        val target = targetKamera
        targetKamera = null
        if (bitmap != null && target != null) {
            val base64Jpeg = bitmapKeBase64Jpeg(bitmap)
            when (target) {
                TargetKamera.FotoProfil -> onSimpanFotoProfil(base64Jpeg)
                is TargetKamera.FotoTugas ->
                    viewModel.onEvent(TugasEvent.SimpanFotoTugas(target.tugasId, base64Jpeg))
            }
        }
    }

    // Launcher Runtime Permission CAMERA: hanya dipanggil saat user mau buka kamera tapi belum izinkan
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { diizinkan ->
        if (diizinkan) {
            // Akses kamera diizinkan -> langsung buka kamera sekarang juga
            pesanTolakKamera = null
            ditolakPermanen = false
            cameraLauncher.launch(null)
        } else {
            // Akses kamera tidak diizinkan -> jangan buka kamera, tampilkan pesan ramah
            targetKamera = null
            val activity = context as? Activity
            val bisaTanyaUlang = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
            } ?: false

            if (bisaTanyaUlang) {
                ditolakPermanen = false
                pesanTolakKamera = "Izin kamera ditolak. Aplikasi tidak dapat membuka kamera."
            } else {
                // Ditolak permanen (2x di Android 11+) -> sediakan tombol Buka Pengaturan
                ditolakPermanen = true
                pesanTolakKamera = "Izin kamera ditolak permanen oleh sistem. Tidak dapat membuka kamera. Aktifkan izin kamera melalui Pengaturan Aplikasi jika ingin mengambil foto."
            }
        }
    }

    // Fungsi gerbang kamera: cek izin dulu; kalau sudah boleh langsung buka kamera, kalau belum minta izin
    val bukaKameraUntuk: (TargetKamera) -> Unit = { target ->
        targetKamera = target
        val sudahDiizinkan = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (sudahDiizinkan) {
            pesanTolakKamera = null
            ditolakPermanen = false
            cameraLauncher.launch(null)
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Muat ulang data tugas khusus milik user yang sedang login setiap berganti akun
    LaunchedEffect(currentUser.id) {
        viewModel.muatDataPenggunaAktif()
    }

    TugasContent(
        currentUser = currentUser,
        infoKeamanan = infoKeamanan,
        infoError = infoError,
        pesanTolakKamera = pesanTolakKamera,
        ditolakPermanen = ditolakPermanen,
        onBukaPengaturanIzin = {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            context.startActivity(intent)
        },
        onAmbilFotoProfil = { bukaKameraUntuk(TargetKamera.FotoProfil) },
        onHapusFotoProfil = { onSimpanFotoProfil("") },
        onAmbilFotoTugas = { tugasId -> bukaKameraUntuk(TargetKamera.FotoTugas(tugasId)) },
        onHapusFotoTugas = { tugasId ->
            viewModel.onEvent(TugasEvent.SimpanFotoTugas(tugasId, ""))
        },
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
    pesanTolakKamera: String?,
    ditolakPermanen: Boolean,
    onBukaPengaturanIzin: () -> Unit,
    onAmbilFotoProfil: () -> Unit,
    onHapusFotoProfil: () -> Unit,
    onAmbilFotoTugas: (Long) -> Unit,
    onHapusFotoTugas: (Long) -> Unit,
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

        // Kartu profil user + foto profil dari database Supabase + tombol uji token & logout
        KartuProfilKeamanan(
            user = currentUser,
            infoKeamanan = infoKeamanan,
            infoError = infoError,
            onAmbilFotoProfil = onAmbilFotoProfil,
            onHapusFotoProfil = onHapusFotoProfil,
            onUjiAutoRefresh = onUjiAutoRefresh,
            onUjiAutorisasiAdmin = onUjiAutorisasiAdmin,
            onLogout = onLogout
        )

        // Banner peringatan ini HANYA muncul jika user baru saja menolak izin saat mau membuka kamera
        pesanTolakKamera?.let { pesanTolak ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = pesanTolak,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (ditolakPermanen) {
                        OutlinedButton(onClick = onBukaPengaturanIzin) {
                            Text("Buka Pengaturan Aplikasi")
                        }
                    }
                }
            }
        }

        KartuPengaturan(state = state, onEvent = onEvent)
        KartuMataKuliah(state = state, onEvent = onEvent)
        FormTugas(state = state, onEvent = onEvent)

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

        DaftarTugas(
            state = state,
            onEvent = onEvent,
            onAmbilFotoTugas = onAmbilFotoTugas,
            onHapusFotoTugas = onHapusFotoTugas
        )
    }
}

@Composable
private fun KartuProfilKeamanan(
    user: UserProfile,
    infoKeamanan: String?,
    infoError: Boolean,
    onAmbilFotoProfil: () -> Unit,
    onHapusFotoProfil: () -> Unit,
    onUjiAutoRefresh: () -> Unit,
    onUjiAutorisasiAdmin: () -> Unit,
    onLogout: () -> Unit
) {
    // Decode foto profil Base64 dari database Supabase menjadi ImageBitmap sekali saja saat berubah
    val fotoProfilBitmap = remember(user.fotoBase64) { base64KeImageBitmap(user.fotoBase64) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avatar foto profil yang tersimpan di kolom `pengguna.foto_base64` Supabase
                if (fotoProfilBitmap != null) {
                    Image(
                        bitmap = fotoProfilBitmap,
                        contentDescription = "Foto profil pengguna",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user.nama.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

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

            // Tombol kamera langsung untuk mengambil & menyimpan Foto Profil ke database Supabase
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAmbilFotoProfil,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (fotoProfilBitmap != null) "Ganti Foto Profil" else "Ambil Foto Profil")
                }
                if (fotoProfilBitmap != null) {
                    OutlinedButton(onClick = onHapusFotoProfil) {
                        Text("Hapus Foto")
                    }
                }
            }

            // Tombol khusus Admin hanya ditampilkan di UI jika role pengguna adalah Admin
            // (di sisi server, endpoint /api/admin/statistik tetap menolak 403 jika ditembak langsung lewat Postman)
            val isAdmin = user.role.equals("Admin", ignoreCase = true)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onUjiAutoRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Uji Token Expired")
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = onUjiAutorisasiAdmin,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Statistik Admin")
                    }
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
    onEvent: (TugasEvent) -> Unit,
    onAmbilFotoTugas: (Long) -> Unit,
    onHapusFotoTugas: (Long) -> Unit
) {
    when {
        state.sedangMemuat -> CircularProgressIndicator()
        state.daftar.isEmpty() -> Text("Tidak ada tugas.")
        else -> state.daftar.forEach { tugas ->
            KartuTugas(
                tugas = tugas,
                catatan = state.catatanPerTugas[tugas.id].orEmpty(),
                onEvent = onEvent,
                onAmbilFotoTugas = { onAmbilFotoTugas(tugas.id) },
                onHapusFotoTugas = { onHapusFotoTugas(tugas.id) }
            )
        }
    }
}

@Composable
private fun KartuTugas(
    tugas: Tugas,
    catatan: List<Catatan>,
    onEvent: (TugasEvent) -> Unit,
    onAmbilFotoTugas: () -> Unit,
    onHapusFotoTugas: () -> Unit
) {
    var catatanBaru by remember(tugas.id) { mutableStateOf("") }
    val fotoTugasBitmap = remember(tugas.fotoBase64) { base64KeImageBitmap(tugas.fotoBase64) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

            // Menampilkan foto lampiran tugas yang tersimpan di kolom `tugas.foto_base64` Supabase
            if (fotoTugasBitmap != null) {
                Image(
                    bitmap = fotoTugasBitmap,
                    contentDescription = "Foto lampiran tugas ${tugas.nama}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }

            // Tombol kamera langsung untuk mengambil / mengganti / menghapus foto lampiran tugas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAmbilFotoTugas,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (fotoTugasBitmap != null) "Ganti Foto Tugas" else "Ambil Foto Tugas")
                }
                if (fotoTugasBitmap != null) {
                    TextButton(onClick = onHapusFotoTugas) {
                        Text("Hapus Foto")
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
