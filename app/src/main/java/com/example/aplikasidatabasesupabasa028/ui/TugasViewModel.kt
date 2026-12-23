package com.example.aplikasidatabasesupabasa028.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aplikasidatabasesupabasa028.data.PengaturanDataStore
import com.example.aplikasidatabasesupabasa028.data.Tugas
import com.example.aplikasidatabasesupabasa028.data.TugasRepository
import com.example.aplikasidatabasesupabasa028.security.TokenManager
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * TugasViewModel.kt
 *
 * Otak dari layar daftar tugas kuliah (TugasScreen).
 * Mengatur CRUD mata kuliah, tugas, foto lampiran tugas di Supabase, dan catatan.
 */
class TugasViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenManager = TokenManager.getInstance(application)
    private val repository = TugasRepository(
        context = application,
        pengaturan = PengaturanDataStore(application)
    )

    private val _uiState = MutableStateFlow(TugasUiState())
    val uiState: StateFlow<TugasUiState> = _uiState.asStateFlow()

    private var namaInputDisiapkan = false

    init {
        viewModelScope.launch {
            repository.namaPengguna.collect { nama ->
                _uiState.update { state ->
                    val namaInput = if (namaInputDisiapkan) state.namaMahasiswaInput else nama
                    namaInputDisiapkan = true
                    state.copy(namaMahasiswaTersimpan = nama, namaMahasiswaInput = namaInput)
                }
            }
        }
        viewModelScope.launch {
            repository.hanyaBelumSelesai.collect { hanyaBelum ->
                _uiState.update { it.copy(hanyaBelumSelesai = hanyaBelum) }
                if (tokenManager.isLoggedIn()) {
                    muatUlang()
                }
            }
        }
    }

    fun muatDataPenggunaAktif() {
        if (!tokenManager.isLoggedIn()) return
        _uiState.update {
            it.copy(
                sedangMemuat = true,
                pesan = null,
                tugasYangDiedit = null,
                namaTugasInput = ""
            )
        }
        viewModelScope.launch { muatUlang() }
    }

    fun onEvent(event: TugasEvent) {
        when (event) {
            is TugasEvent.NamaTugasBerubah ->
                _uiState.update { it.copy(namaTugasInput = event.nilai, pesan = null) }
            is TugasEvent.MataKuliahDipilih ->
                _uiState.update { it.copy(mataKuliahDipilihId = event.id, pesan = null) }
            TugasEvent.Simpan -> simpan()
            is TugasEvent.ToggleSelesai -> toggleSelesai(event.tugas)
            is TugasEvent.SimpanFotoTugas -> simpanFotoTugas(event.tugasId, event.fotoBase64)
            is TugasEvent.Hapus -> hapus(event.id)
            is TugasEvent.MulaiUbah -> _uiState.update {
                it.copy(
                    tugasYangDiedit = event.tugas,
                    namaTugasInput = event.tugas.nama,
                    mataKuliahDipilihId = event.tugas.mataKuliahId,
                    pesan = null
                )
            }
            TugasEvent.BatalUbah -> bersihkanForm()

            is TugasEvent.NamaMkBerubah ->
                _uiState.update { it.copy(namaMkInput = event.nilai, pesan = null) }
            is TugasEvent.DosenMkBerubah ->
                _uiState.update { it.copy(dosenMkInput = event.nilai, pesan = null) }
            TugasEvent.SimpanMataKuliah -> simpanMataKuliah()
            is TugasEvent.HapusMataKuliah -> hapusMataKuliah(event.id)

            is TugasEvent.TambahCatatan -> tambahCatatan(event.tugasId, event.isi)
            is TugasEvent.HapusCatatan -> hapusCatatan(event.id)

            is TugasEvent.NamaMahasiswaBerubah ->
                _uiState.update { it.copy(namaMahasiswaInput = event.nilai) }
            TugasEvent.SimpanNamaMahasiswa -> simpanNama()
            is TugasEvent.HanyaBelumSelesaiBerubah -> ubahFilter(event.nilai)
            TugasEvent.MuatUlang -> viewModelScope.launch { muatUlang() }
        }
    }

    private suspend fun muatUlang() {
        if (!tokenManager.isLoggedIn()) return
        val filter = _uiState.value.hanyaBelumSelesai

        val (mk, tugas, catatan) = coroutineScope {
            val a = async { repository.ambilMataKuliah() }
            val b = async { repository.ambilTugas(filter) }
            val c = async { repository.ambilCatatan() }
            Triple(a.await(), b.await(), c.await())
        }

        val error = mk.exceptionOrNull() ?: tugas.exceptionOrNull() ?: catatan.exceptionOrNull()
        if (error != null) {
            _uiState.update {
                it.copy(sedangMemuat = false, pesan = error.message, pesanError = true)
            }
            return
        }

        val daftarMk = mk.getOrThrow()
        _uiState.update { state ->
            val dipilih = state.mataKuliahDipilihId
                ?.takeIf { id -> daftarMk.any { it.id == id } }
                ?: daftarMk.firstOrNull()?.id
            state.copy(
                daftar = tugas.getOrThrow(),
                daftarMataKuliah = daftarMk,
                catatanPerTugas = catatan.getOrThrow().groupBy { it.tugasId },
                mataKuliahDipilihId = dipilih,
                sedangMemuat = false
            )
        }
    }

    private fun tampilkanPesan(teks: String, error: Boolean = false) {
        _uiState.update { it.copy(pesan = teks, pesanError = error) }
    }

    private fun simpan() {
        val sekarang = _uiState.value
        val mataKuliahId = sekarang.mataKuliahDipilihId

        if (sekarang.namaTugasInput.isBlank() || mataKuliahId == null) {
            tampilkanPesan("Nama tugas wajib diisi dan Mata Kuliah wajib dipilih!", error = true)
            return
        }
        val nama = sekarang.namaTugasInput.trim()
        val yangDiedit = sekarang.tugasYangDiedit

        viewModelScope.launch {
            if (yangDiedit == null) {
                repository.tambahTugas(nama, mataKuliahId)
                    .onSuccess {
                        _uiState.update { it.copy(namaTugasInput = "") }
                        tampilkanPesan("Tugas berhasil ditambahkan")
                        muatUlang()
                    }
                    .onFailure { tampilkanPesan(it.message ?: "Gagal menambah tugas", true) }
            } else {
                repository.ubahTugas(yangDiedit.id, nama, mataKuliahId)
                    .onSuccess {
                        _uiState.update { it.copy(namaTugasInput = "", tugasYangDiedit = null) }
                        tampilkanPesan("Tugas berhasil diperbarui")
                        muatUlang()
                    }
                    .onFailure { tampilkanPesan(it.message ?: "Gagal memperbarui tugas", true) }
            }
        }
    }

    private fun toggleSelesai(tugas: Tugas) {
        viewModelScope.launch {
            repository.ubahStatusSelesai(tugas.id, !tugas.selesai)
                .onSuccess { muatUlang() }
                .onFailure { tampilkanPesan(it.message ?: "Gagal mengubah status", true) }
        }
    }

    // Simpan atau hapus foto lampiran pada sebuah tugas ke database Supabase
    private fun simpanFotoTugas(tugasId: Long, fotoBase64: String) {
        viewModelScope.launch {
            repository.simpanFotoTugas(tugasId, fotoBase64)
                .onSuccess {
                    val info = if (fotoBase64.isBlank()) {
                        "Foto lampiran tugas berhasil dihapus."
                    } else {
                        "Foto lampiran tugas berhasil disimpan ke database Supabase."
                    }
                    tampilkanPesan(info)
                    muatUlang()
                }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menyimpan foto tugas", true) }
        }
    }

    private fun hapus(id: Long) {
        viewModelScope.launch {
            repository.hapusTugas(id)
                .onSuccess {
                    _uiState.update { state ->
                        if (state.tugasYangDiedit?.id == id) {
                            state.copy(tugasYangDiedit = null, namaTugasInput = "")
                        } else state
                    }
                    tampilkanPesan("Tugas dihapus")
                    muatUlang()
                }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menghapus tugas", true) }
        }
    }

    private fun simpanMataKuliah() {
        val state = _uiState.value
        if (state.namaMkInput.isBlank() || state.dosenMkInput.isBlank()) {
            tampilkanPesan("Nama mata kuliah dan dosen wajib diisi!", error = true)
            return
        }
        viewModelScope.launch {
            repository.tambahMataKuliah(state.namaMkInput.trim(), state.dosenMkInput.trim())
                .onSuccess {
                    _uiState.update { it.copy(namaMkInput = "", dosenMkInput = "") }
                    tampilkanPesan("Mata kuliah berhasil ditambahkan")
                    muatUlang()
                }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menambah mata kuliah", true) }
        }
    }

    private fun hapusMataKuliah(id: Long) {
        viewModelScope.launch {
            repository.hapusMataKuliah(id)
                .onSuccess {
                    _uiState.update { state ->
                        if (state.tugasYangDiedit?.mataKuliahId == id) {
                            state.copy(tugasYangDiedit = null, namaTugasInput = "")
                        } else state
                    }
                    tampilkanPesan("Mata kuliah beserta tugasnya dihapus")
                    muatUlang()
                }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menghapus mata kuliah", true) }
        }
    }

    private fun tambahCatatan(tugasId: Long, isi: String) {
        if (isi.isBlank()) return
        viewModelScope.launch {
            repository.tambahCatatan(tugasId, isi.trim())
                .onSuccess { muatUlang() }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menambah catatan", true) }
        }
    }

    private fun hapusCatatan(id: Long) {
        viewModelScope.launch {
            repository.hapusCatatan(id)
                .onSuccess { muatUlang() }
                .onFailure { tampilkanPesan(it.message ?: "Gagal menghapus catatan", true) }
        }
    }

    private fun simpanNama() {
        viewModelScope.launch { repository.simpanNama(_uiState.value.namaMahasiswaInput) }
    }

    private fun ubahFilter(hanyaBelum: Boolean) {
        viewModelScope.launch { repository.simpanHanyaBelumSelesai(hanyaBelum) }
    }

    private fun bersihkanForm() {
        _uiState.update { it.copy(namaTugasInput = "", tugasYangDiedit = null, pesan = null) }
    }
}
