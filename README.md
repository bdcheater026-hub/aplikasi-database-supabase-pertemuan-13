# Aplikasi Daftar Tugas Kuliah 028 (Pertemuan 13 - Keamanan Mobile, JWT & Supabase)

Repository ini berisi project praktikum Pemrograman Mobile Pertemuan 13 menggunakan Android Studio (Kotlin & Jetpack Compose), backend serverless Cloudflare Workers, dan database PostgreSQL Supabase.

Pada versi ini, aplikasi tidak lagi mengakses API secara terbuka tanpa identitas, melainkan sudah menerapkan 7 pilar keamanan aplikasi mobile: autentikasi (Login dan Register), autorisasi (Role RBAC dan kepemilikan data), hashing password, JWT Bearer Token dengan auto-refresh, penyimpanan terenkripsi AES-256 + Keystore, runtime permission kamera, serta proteksi anti-screenshot (FLAG_SECURE).

Link Backend Live (Cloudflare Workers):
`https://api-tugas-kuliah-028.rafli-tugas.workers.dev/api`
(Alamat di atas bisa dibuka langsung lewat browser untuk melihat status server dan daftar seluruh endpoint yang tersedia.)

---

## Arsitektur Keamanan (Defense in Depth)

Aplikasi dibangun dengan pola 3 lapis agar kunci rahasia database dan JWT tidak pernah tersimpan di dalam file APK Android:

```text
Aplikasi Android (Kotlin + Jetpack Compose)
   |  - URL dibaca dari local.properties -> BuildConfig
   |  - Token disimpan di EncryptedSharedPreferences (AES-256 + Keystore)
   |  - Header Authorization: Bearer <access_token> via AuthInterceptor
   |  - Auto-refresh saat 401 via TokenAuthenticator
   |  - Wajib HTTPS (network_security_config.xml) & Anti-Screenshot (FLAG_SECURE)
   v
Backend Serverless (Cloudflare Workers - backend/src/worker.js)
   |  - SUPABASE_SECRET_KEY & JWT_SECRET tersimpan terenkripsi di Cloudflare Worker Secrets
   |  - Hashing password PBKDF2-HMAC-SHA256 (100.000 iterasi + 16-byte random salt)
   |  - Pembuatan & verifikasi JWT HS256 (Header.Payload.Signature)
   |  - Pengecekan Autentikasi (401) & Autorisasi RBAC / Anti-IDOR (403)
   v
Database PostgreSQL (Supabase - project aplikasidatabase028)
   - 5 tabel berelasi: pengguna, sesi_refresh, mata_kuliah, tugas, catatan
   - Row Level Security (RLS) aktif di seluruh tabel tanpa akses publik
```

---

## Fitur Keamanan yang Diterapkan

1. **Halaman Login dan Register Aman (`AuthScreen.kt`)**
   - Pengguna bisa mendaftar akun baru (nama, username, email, password, dan pilihan role `Mahasiswa` atau `Admin` untuk kebutuhan demo autorisasi) serta masuk memakai username atau email.
   - Kolom password menggunakan `PasswordVisualTransformation()` dan `KeyboardType.Password`, lengkap dengan tombol Lihat/Tutup password serta validasi input sebelum tombol Masuk/Daftar aktif.
   - Halaman Login, Register, dan layar aplikasi dilindungi `WindowManager.LayoutParams.FLAG_SECURE` sehingga tidak bisa di-screenshot, direkam layar, ataupun diintip melalui preview Recent Apps.

2. **Hashing Password (`PBKDF2-HMAC-SHA256` + Random Salt)**
   - Password tidak pernah disimpan mentah di HP maupun di database.
   - Saat registrasi, backend membuat 16-byte random salt unik per user lalu memproses password dengan `PBKDF2-HMAC-SHA256` sebanyak 100.000 iterasi.
   - Saat login, verifikasi hash menggunakan perbandingan waktu konstan (`crypto.subtle.timingSafeEqual`) untuk mencegah timing attack.

3. **JWT Bearer Token, Umur Token, dan Pembaruan Otomatis (`Auto-Refresh`)**
   - Server menerbitkan pasangan **Access Token** (berlaku 15 menit / 900 detik) dan **Refresh Token** (berlaku 7 hari / 604.800 detik, hash SHA-256-nya disimpan di tabel `sesi_refresh`).
   - Setiap request ke endpoint terproteksi otomatis disisipi header `Authorization: Bearer <access_token>` oleh `AuthInterceptor.kt`.
   - Jika Access Token kedaluwarsa (server membalas HTTP `401 Unauthorized`), pengguna tidak langsung ter-logout. `TokenAuthenticator.kt` (OkHttp Authenticator) otomatis menukar Refresh Token ke `POST /api/auth/refresh` (dengan mekanisme Refresh Token Rotation), menyimpan pasangan token baru, lalu mengulangi request sebelumnya tanpa mengganggu pengguna.
   - Jika Refresh Token ikut kedaluwarsa (tidak membuka aplikasi lebih dari 7 hari) atau sudah logout, sesi lokal dibersihkan dan layar otomatis kembali ke halaman Login.

4. **Autentikasi (`401`) dan Autorisasi (`403 Forbidden`)**
   - Akses endpoint CRUD tanpa Bearer Token atau memakai token yang dimodifikasi langsung ditolak `401 Unauthorized`.
   - Endpoint `/api/admin/statistik` memakai Autorisasi RBAC: akun dengan role `Mahasiswa` ditolak `403 Forbidden`, sedangkan role `Admin` menerima `200 OK`.
   - Seluruh data `mata_kuliah`, `tugas`, dan `catatan` terikat dengan kolom `pengguna_id` (Anti-IDOR), sehingga pengguna tidak bisa mengubah atau menghapus data milik pengguna lain (`403 Forbidden`).

5. **Secure Storage (`EncryptedSharedPreferences` + Android Keystore)**
   - `TokenManager.kt` menyimpan Access Token dan Refresh Token di file `secure_auth_prefs.xml` dengan enkripsi key `AES256_SIV`, enkripsi value `AES256_GCM`, dan `MasterKey` di Android Keystore System.

6. **Keamanan Konfigurasi, Jaringan, Permission, dan Privasi**
   - URL API dibaca dari `local.properties` lewat `BuildConfig.API_BASE_URL` (tidak di-hardcode di Kotlin), sedangkan secret backend disimpan di Cloudflare Worker Secrets (template lokal di `backend/.dev.vars.example`).
   - Trafik wajib HTTPS melalui `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`, pengecualian hanya untuk `10.0.2.2` saat development emulator).
   - Izin `CAMERA` diminta secara Just-in-Time melalui `CameraPermissionCard.kt` lengkap dengan tombol Buka Pengaturan apabila ditolak permanen di Android 11 ke atas.
   - Logging hanya aktif di mode Debug (`BuildConfig.DEBUG`) dan tidak pernah mencetak password maupun token JWT ke Logcat.

---

## Daftar Web Endpoint Backend

| Method | Endpoint | Hak Akses | Keterangan |
|---|---|---|---|
| `GET` | `/api` | Publik | Katalog status server dan daftar seluruh endpoint (bisa dibuka langsung di browser) |
| `POST` | `/api/auth/register` | Publik | Registrasi akun baru, hashing password, dan penerbitan JWT |
| `POST` | `/api/auth/login` | Publik | Login menggunakan username atau email + password |
| `POST` | `/api/auth/refresh` | Refresh Token | Memperbarui Access Token yang kedaluwarsa + rotasi Refresh Token |
| `POST` | `/api/auth/logout` | Refresh Token | Mencabut (revoke) Refresh Token di database |
| `GET` | `/api/auth/profile` | Bearer Token | Menampilkan profil pengguna yang sedang login dari klaim JWT |
| `GET` | `/api/admin/statistik` | Bearer + Role Admin | Contoh endpoint RBAC (403 Forbidden untuk Mahasiswa, 200 OK untuk Admin) |
| `GET/POST/DELETE` | `/api/mata-kuliah` | Bearer + Pemilik | CRUD mata kuliah milik pengguna aktif |
| `GET/POST/PATCH/DELETE` | `/api/tugas` | Bearer + Pemilik | CRUD tugas kuliah (+ JOIN mata_kuliah) milik pengguna aktif |
| `GET/POST/DELETE` | `/api/catatan` | Bearer + Pemilik | CRUD catatan pada tugas milik pengguna aktif |

---

## Struktur Folder Project

```text
aplikasidatabasesupabasa028/
├── app/src/main/
│   ├── AndroidManifest.xml                   -> Izin INTERNET, CAMERA, & networkSecurityConfig
│   ├── res/xml/network_security_config.xml   -> Wajib HTTPS (cleartextTrafficPermitted=false)
│   ├── keepRules/rules.keep                  -> Aturan R8 agar class @Serializable tidak rusak
│   └── java/com/example/aplikasidatabasesupabasa028/
│       ├── MainActivity.kt                   -> Pemasangan FLAG_SECURE & navigasi Auth -> Tugas
│       ├── security/
│       │   └── TokenManager.kt               -> Penyimpanan token AES-256 + Android Keystore
│       ├── data/
│       │   ├── ApiConfig.kt                  -> Membaca BuildConfig.API_BASE_URL
│       │   ├── AuthInterceptor.kt            -> Menyisipkan Header Authorization: Bearer otomatis
│       │   ├── TokenAuthenticator.kt         -> Auto-refresh Access Token saat HTTP 401
│       │   ├── RetrofitClient.kt             -> Konfigurasi OkHttpClient, Retrofit, & JSON
│       │   ├── ApiService.kt                 -> Daftar interface seluruh endpoint REST API
│       │   ├── Models.kt                     -> Data class (DTO) Auth & 3 tabel tugas kuliah
│       │   ├── AuthRepository.kt             -> Logika login, register, uji refresh, RBAC, logout
│       │   ├── TugasRepository.kt            -> Logika CRUD tugas & penanganan sesi 401/403
│       │   └── PengaturanDataStore.kt        -> DataStore lokal untuk pengaturan non-sensitif
│       └── ui/
│           ├── AuthUiState.kt                -> State sesi autentikasi
│           ├── AuthViewModel.kt              -> Pengatur siklus sesi, login, register, logout
│           ├── AuthScreen.kt                 -> Tampilan form Login & Register (anti-screenshot)
│           ├── CameraPermissionCard.kt       -> Runtime permission CAMERA Just-in-Time
│           ├── TugasUiState.kt               -> State layar daftar tugas
│           ├── TugasEvent.kt                 -> Daftar aksi user pada layar tugas
│           ├── TugasViewModel.kt             -> Pengatur proses CRUD di background thread
│           ├── TugasScreen.kt                -> Dashboard profil keamanan & daftar tugas kuliah
│           └── theme/                        -> Pengaturan warna dan tipografi aplikasi
├── backend/
│   ├── src/worker.js                         -> Kode Cloudflare Workers (Hash, JWT, RBAC, CRUD)
│   ├── supabase/schema.sql                   -> Query SQL 5 tabel + index + RLS Supabase
│   ├── scripts/tes-live.mjs                  -> Skrip uji otomatis 15 skenario keamanan & CRUD
│   ├── wrangler.jsonc                        -> Konfigurasi deployment Cloudflare Workers
│   └── .dev.vars.example                     -> Template variabel rahasia untuk testing lokal
└── Penjelasan_Keamanan_API_dan_Autentikasi_028.docx -> Dokumentasi lengkap format Word
```

---

## Cara Menjalankan Project

1. Buka folder project di Android Studio lalu tunggu proses Gradle Sync selesai.
2. Pastikan di file `local.properties` (lokal di komputer Anda) terdapat baris:
   ```properties
   API_BASE_URL=https://api-tugas-kuliah-028.rafli-tugas.workers.dev/
   ```
   (Jika belum ditambahkan, `app/build.gradle.kts` sudah menyediakan nilai default ke URL backend live tersebut.)
3. Jalankan aplikasi pada Emulator atau HP Android menggunakan tombol Run.
4. Daftar akun baru pada tab **Daftar (Register)**, lalu coba beberapa pengujian keamanan langsung di aplikasi:
   - Coba ambil screenshot di halaman Login atau Register (akan ditolak sistem / layar hitam karena `FLAG_SECURE`).
   - Tutup aplikasi dari Recent Apps lalu buka kembali untuk menguji Session Persistence.
   - Cek file `/data/data/com.example.aplikasidatabasesupabasa028/shared_prefs/secure_auth_prefs.xml` lewat Device Explorer untuk memastikan isi token terenkripsi acak.
   - Klik tombol **Uji Token Expired** di Kartu Profil untuk melihat proses auto-refresh token secara langsung.
   - Klik tombol **Uji Endpoint Admin** untuk melihat perbedaan akses Role Mahasiswa (`403 Forbidden`) dan Role Admin (`200 OK`).
5. Untuk menjalankan skrip pengujian 15 skenario API secara otomatis dari terminal:
   ```bash
   cd backend
   node scripts/tes-live.mjs
   ```

---

## Penulis

Rafli Achmad Nalisga - Tugas Pertemuan 13 Pemrograman Mobile.
