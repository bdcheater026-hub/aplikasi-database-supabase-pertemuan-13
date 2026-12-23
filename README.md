# Aplikasi Daftar Tugas Kuliah 028 (Pertemuan 13 - Keamanan Mobile, JWT, Kamera & Supabase)

Repository ini berisi project praktikum Pemrograman Mobile Pertemuan 13 menggunakan Android Studio (Kotlin & Jetpack Compose), backend Cloudflare Workers (bisa dijalankan lokal dengan `wrangler dev` maupun online), dan database PostgreSQL Supabase (`aplikasidatabase028`).

Pada versi ini, aplikasi sudah menerapkan 7 pilar keamanan aplikasi mobile secara lengkap: autentikasi (Login dan Register), autorisasi (Role RBAC dan kepemilikan data), hashing password, JWT Bearer Token dengan auto-refresh, penyimpanan terenkripsi AES-256 + Keystore, fitur kamera nyata dengan izin Just-in-Time yang menyimpan foto profil dan foto tugas ke database Supabase, koleksi Postman siap uji, serta proteksi anti-screenshot (`FLAG_SECURE`).

Link Backend Live (Cloudflare Workers):
`https://api-tugas-kuliah-028.rafli-tugas.workers.dev/api`

---

## Arsitektur Sistem (Defense in Depth)

Aplikasi dibangun dengan pola 3 lapis agar kunci rahasia database dan JWT tidak pernah tersimpan di dalam file APK Android:

```text
Aplikasi Android (Kotlin + Jetpack Compose)
   |  - URL dibaca dari local.properties -> BuildConfig
   |  - Token disimpan di EncryptedSharedPreferences (AES-256 + Keystore)
   |  - Header Authorization: Bearer <access_token> via AuthInterceptor
   |  - Auto-refresh saat 401 via TokenAuthenticator
   |  - Fitur Kamera nyata (Foto Profil & Foto Tugas) dengan izin kamera Just-in-Time
   |  - Wajib HTTPS (network_security_config.xml) & Anti-Screenshot (FLAG_SECURE)
   v
Backend Cloudflare Workers (backend/src/worker.js - bisa lewat wrangler dev atau live)
   |  - SUPABASE_SECRET_KEY & JWT_SECRET di .dev.vars (lokal) / Worker Secrets (live)
   |  - Hashing password PBKDF2-HMAC-SHA256 (100.000 iterasi + 16-byte random salt)
   |  - Pembuatan & verifikasi JWT HS256 (Header.Payload.Signature)
   |  - Pengecekan Autentikasi (401) & Autorisasi RBAC / Anti-IDOR (403)
   v
Database PostgreSQL (Supabase - project aplikasidatabase028)
   - 5 tabel berelasi: pengguna (+ foto_base64), sesi_refresh, mata_kuliah, tugas (+ foto_base64), catatan
   - Row Level Security (RLS) aktif di seluruh tabel tanpa akses publik
```

---

## Fitur Utama & Keamanan yang Diterapkan

1. **Halaman Login dan Register Anti-Screenshot (`AuthScreen.kt`)**
   - Mendukung pendaftaran akun baru (nama, username, email, password, pilihan role `Mahasiswa` atau `Admin`) serta login memakai username atau email.
   - Kolom password memakai `PasswordVisualTransformation()`, `KeyboardType.Password`, tombol Lihat/Tutup, dan validasi input sebelum tombol Masuk/Daftar aktif.
   - Halaman Login, Register, dan layar aplikasi dilindungi `WindowManager.LayoutParams.FLAG_SECURE` sehingga tidak bisa di-screenshot, direkam layar, maupun diintip lewat Recent Apps.

2. **Hashing Password (`PBKDF2-HMAC-SHA256` + Random Salt)**
   - Password tidak pernah disimpan mentah di HP maupun di database.
   - Saat registrasi, server membuat 16-byte random salt unik per pengguna dan memproses password dengan `PBKDF2-HMAC-SHA256` sebanyak 100.000 iterasi.
   - Saat login, verifikasi hash memakai perbandingan waktu konstan (`crypto.subtle.timingSafeEqual`).

3. **JWT Bearer Token & Auto-Refresh Saat Kedaluwarsa**
   - Server menerbitkan **Access Token** (15 menit / 900 detik) dan **Refresh Token** (7 hari / 604.800 detik, hash SHA-256-nya disimpan di tabel `sesi_refresh`).
   - `AuthInterceptor.kt` otomatis menyisipkan `Authorization: Bearer <access_token>` pada setiap request terproteksi.
   - Jika Access Token kedaluwarsa (`401 Unauthorized`), `TokenAuthenticator.kt` otomatis menukar Refresh Token ke `POST /api/auth/refresh` (dengan Refresh Token Rotation), menyimpan token baru, dan mengulangi request tanpa mengganggu pengguna.
   - Jika Refresh Token ikut habis (> 7 hari) atau pengguna logout, sesi lokal dibersihkan dan layar otomatis kembali ke halaman Login.

4. **Fitur Kamera & Penyimpanan Foto ke Database Supabase (`FotoHelper.kt` & `TugasScreen.kt`)**
   - Tidak menampilkan kartu izin kamera mentah di layar. Izin kamera (`CAMERA`) baru diminta secara Just-in-Time tepat saat pengguna menekan tombol **Ambil Foto Profil** atau **Ambil Foto Tugas**.
   - Jika akses kamera **diizinkan**, kamera Android langsung terbuka dan hasil foto otomatis dikompres (JPEG max 480px) lalu disimpan ke kolom `foto_base64` pada tabel `pengguna` atau `tugas` di Supabase, sehingga langsung tampil dan tetap tersimpan walau aplikasi ditutup.
   - Jika akses kamera **tidak diizinkan**, kamera tidak dibuka dan muncul pesan pemberitahuan yang jelas (disertai tombol Buka Pengaturan jika ditolak permanen di Android 11 ke atas).

5. **Autentikasi (`401`), Autorisasi (`403 Forbidden`), Secure Storage & Jaringan**
   - Endpoint `/api/admin/statistik` memakai Autorisasi RBAC (`Mahasiswa` ditolak `403 Forbidden`, `Admin` mendapat `200 OK`).
   - Data `mata_kuliah`, `tugas`, dan `catatan` terikat dengan kolom `pengguna_id` (Anti-IDOR).
   - `TokenManager.kt` mengenkripsi seluruh token menggunakan `EncryptedSharedPreferences` (`AES256_SIV` + `AES256_GCM`) dengan `MasterKey` di Android Keystore System.
   - `res/xml/network_security_config.xml` mewajibkan HTTPS untuk domain publik dan hanya mengizinkan HTTP untuk alamat development lokal (`10.0.2.2`, `127.0.0.1`, `localhost`) saat memakai `wrangler dev`.

---

## Cara Menjalankan Backend Lokal dengan `wrangler dev`

Backend sudah disiapkan untuk langsung dijalankan lokal menggunakan Wrangler dan tetap terhubung ke database Supabase `aplikasidatabase028`:

1. Masuk ke folder `backend`:
   ```bash
   cd backend
   npm install
   ```
2. Pastikan file `backend/.dev.vars` (file lokal, diabaikan oleh `.gitignore`) berisi `SUPABASE_SECRET_KEY` dan `JWT_SECRET` (lihat format di `backend/.dev.vars.example`).
3. Jalankan server lokal Cloudflare Workers:
   ```bash
   npm run dev
   ```
   Server akan berjalan di `http://127.0.0.1:8787` (bisa diakses dari Postman/browser) dan sekaligus bisa diakses dari Android Emulator melalui `http://10.0.2.2:8787/`.
4. Jika ingin mengarahkan aplikasi Android di Emulator ke server lokal `wrangler dev`, ubah baris di file `local.properties` menjadi:
   ```properties
   API_BASE_URL=http://10.0.2.2:8787/
   ```
   Jika ingin kembali memakai backend online Cloudflare Workers, gunakan:
   ```properties
   API_BASE_URL=https://api-tugas-kuliah-028.rafli-tugas.workers.dev/
   ```

---

## Cara Cek Endpoint & Uji Token Menggunakan Postman

File koleksi dan environment Postman sudah disediakan di folder `backend/postman/`:

- Koleksi utama: `backend/postman/Tugas_Kuliah_028.postman_collection.json`
- Environment lokal (`wrangler dev`): `backend/postman/Local_Wrangler_Dev.postman_environment.json`
- Environment online (Cloudflare Live): `backend/postman/Cloudflare_Live.postman_environment.json`

Langkah pengujian di Postman:
1. Buka aplikasi Postman -> klik **Import** -> masukkan file koleksi dan environment di atas.
2. Pilih environment **028 - Lokal (wrangler dev)** (pastikan `npm run dev` sedang berjalan) atau **028 - Cloudflare Workers Live**.
3. Jalankan request secara berurutan dari nomor 1 sampai 13:
   - Request 2 (Register) dan Request 3 (Login) sudah dilengkapi script otomatis yang menyimpan `access_token` dan `refresh_token` ke variabel koleksi.
   - Request 4 dan 5 menguji `GET /api/auth/profile` dan `PATCH /api/auth/profile` (simpan foto profil ke Supabase).
   - Request 6 menguji pembaruan token (`POST /api/auth/refresh`) dan otomatis memperbarui variabel token.
   - Request 7 membuktikan akses tanpa token ditolak `401 Unauthorized`.
   - Request 8 membuktikan Autorisasi RBAC pada `/api/admin/statistik` (`403 Forbidden` untuk Mahasiswa, `200 OK` untuk Admin).
   - Request 9 sampai 12 menguji CRUD mata kuliah, tugas beserta foto lampiran, dan Request 13 menguji Logout.

Untuk pengujian otomatis 17 skenario lewat terminal:
```bash
cd backend
npm run test:live    # Uji ke server Cloudflare Live
npm run test:local   # Uji ke server lokal wrangler dev (http://127.0.0.1:8787)
```

---

## Daftar Web Endpoint Backend

| Method | Endpoint | Hak Akses | Keterangan |
|---|---|---|---|
| `GET` | `/api` | Publik | Katalog status server dan daftar seluruh endpoint |
| `POST` | `/api/auth/register` | Publik | Registrasi akun baru, hashing password, dan penerbitan JWT |
| `POST` | `/api/auth/login` | Publik | Login menggunakan username atau email + password |
| `POST` | `/api/auth/refresh` | Refresh Token | Memperbarui Access Token kedaluwarsa + rotasi Refresh Token |
| `POST` | `/api/auth/logout` | Refresh Token | Mencabut (revoke) Refresh Token di database |
| `GET, PATCH` | `/api/auth/profile` | Bearer Token | Melihat profil dan menyimpan/menghapus foto profil (`foto_base64`) |
| `GET` | `/api/admin/statistik` | Bearer + Role Admin | Contoh endpoint RBAC (403 Forbidden untuk Mahasiswa, 200 OK untuk Admin) |
| `GET/POST/DELETE` | `/api/mata-kuliah` | Bearer + Pemilik | CRUD mata kuliah milik pengguna aktif |
| `GET/POST/PATCH/DELETE` | `/api/tugas` | Bearer + Pemilik | CRUD tugas kuliah (+ JOIN mata_kuliah & `foto_base64` lampiran) |
| `GET/POST/DELETE` | `/api/catatan` | Bearer + Pemilik | CRUD catatan pada tugas milik pengguna aktif |

---

## Penulis

Rafli Achmad Nalisga - Tugas Pertemuan 13 Pemrograman Mobile.
