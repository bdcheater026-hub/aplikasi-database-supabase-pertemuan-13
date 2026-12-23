// =====================================================================
// scripts/tes-live.mjs
// Skrip tes otomatis 17 skenario: Auth, Password Hashing, JWT, Refresh Rotation,
// RBAC (403), Anti-IDOR (403), CRUD 3 tabel, serta Simpan Foto Profil & Foto Tugas!
//
// Bisa dipakai untuk tes lokal `wrangler dev` maupun server live Cloudflare:
//   - Tes live:  node scripts/tes-live.mjs
//   - Tes lokal: API_URL=http://127.0.0.1:8787 node scripts/tes-live.mjs
// =====================================================================

const BASE = process.env.API_URL || "https://api-tugas-kuliah-028.rafli-tugas.workers.dev";
// PNG 1x1 pixel valid dalam Base64 untuk simulasi upload foto kamera
const DUMMY_PHOTO_BASE64 =
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

async function panggil(path, { method = "GET", body, token } = {}) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers["Authorization"] = `Bearer ${token}`;

  const res = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const data = await res.json();
  return { status: res.status, data };
}

function cek(nama, kondisi, info = "") {
  console.log(`${kondisi ? "OK   " : "GAGAL"}  ${nama} ${info}`);
  if (!kondisi) {
    console.error("   Detail:", info);
    process.exitCode = 1;
  }
}

console.log(`Menjalankan 17 tes ke target: ${BASE}\n`);

const unik = Date.now().toString().slice(-6);
const userA = {
  nama: "Mahasiswa Satu",
  username: `mhs_${unik}`,
  email: `mhs_${unik}@kampus.ac.id`,
  password: "PasswordAman123",
};
const userB = {
  nama: "Mahasiswa Dua",
  username: `mhs2_${unik}`,
  email: `mhs2_${unik}@kampus.ac.id`,
  password: "PasswordKedua123",
};

// 0) Katalog endpoint publik
let r = await panggil("/api");
cek("0. GET /api (katalog endpoint publik)", r.status === 200 && Array.isArray(r.data.daftar_endpoint));

// 1) Akses tanpa token ditolak 401
r = await panggil("/api/tugas");
cek("1. GET /api/tugas tanpa token ditolak (401)", r.status === 401);

// 2) Register User A
r = await panggil("/api/auth/register", { method: "POST", body: userA });
cek("2. POST /api/auth/register User A (201 + JWT)", r.status === 201 && !!r.data.access_token && !!r.data.refresh_token);

// 3) Login salah password -> 401
r = await panggil("/api/auth/login", {
  method: "POST",
  body: { identifier: userA.username, password: "SalahPassword999" },
});
cek("3. POST /api/auth/login password salah ditolak (401)", r.status === 401);

// 4) Login benar pakai username
r = await panggil("/api/auth/login", {
  method: "POST",
  body: { identifier: userA.username, password: userA.password },
});
cek("4. POST /api/auth/login pakai username sukses (200)", r.status === 200 && !!r.data.access_token);
let accessA = r.data.access_token;
let refreshA = r.data.refresh_token;

// 5) Simpan Foto Profil ke database (PATCH /api/auth/profile)
r = await panggil("/api/auth/profile", {
  method: "PATCH",
  token: accessA,
  body: { foto_base64: DUMMY_PHOTO_BASE64 },
});
cek("5. PATCH /api/auth/profile simpan foto profil ke DB (200)", r.status === 200 && r.data.foto_base64 === DUMMY_PHOTO_BASE64);

// 6) Cek profil dengan Bearer Token (foto profil ikut tampil)
r = await panggil("/api/auth/profile", { token: accessA });
cek("6. GET /api/auth/profile memuat foto profil tersimpan (200)", r.status === 200 && r.data.foto_base64 === DUMMY_PHOTO_BASE64);

// 7) Token JWT dimodifikasi hacker ditolak Signature
const parts = accessA.split(".");
const fakePayload = Buffer.from(JSON.stringify({ sub: "1", role: "Admin", exp: 9999999999 })).toString("base64url");
const tamperedToken = `${parts[0]}.${fakePayload}.${parts[2]}`;
r = await panggil("/api/auth/profile", { token: tamperedToken });
cek("7. Token JWT dimodifikasi hacker ditolak Signature (401)", r.status === 401);

// 8) Autorisasi RBAC: Role Mahasiswa akses /api/admin/statistik -> 403
r = await panggil("/api/admin/statistik", { token: accessA });
cek("8. Role Mahasiswa akses /api/admin/statistik ditolak (403 Forbidden)", r.status === 403);

// 9) Refresh Token Rotation
r = await panggil("/api/auth/refresh", {
  method: "POST",
  body: { refresh_token: refreshA },
});
cek("9. POST /api/auth/refresh memperbarui Access Token (200)", r.status === 200 && !!r.data.access_token);
const oldRefreshA = refreshA;
accessA = r.data.access_token;
refreshA = r.data.refresh_token;

// 10) Anti-replay Refresh Token lama
r = await panggil("/api/auth/refresh", {
  method: "POST",
  body: { refresh_token: oldRefreshA },
});
cek("10. Refresh Token lama tidak bisa dipakai ulang / anti-replay (401)", r.status === 401);

// 11) CRUD Mata Kuliah + Tugas + Simpan Foto Lampiran Tugas
r = await panggil("/api/mata-kuliah", {
  method: "POST",
  token: accessA,
  body: { nama: "Keamanan Mobile", dosen: "Pak Dosen" },
});
cek("11. POST /api/mata-kuliah dengan Bearer Token (201)", r.status === 201 && !!r.data.id);
const mkId = r.data.id;

r = await panggil("/api/tugas", {
  method: "POST",
  token: accessA,
  body: { nama: "Implementasi Kamera & JWT", mata_kuliah_id: mkId },
});
cek("12. POST /api/tugas (+ JOIN mata_kuliah) (201)", r.status === 201 && r.data.mata_kuliah?.nama === "Keamanan Mobile");
const tgId = r.data.id;

r = await panggil(`/api/tugas?id=${tgId}`, {
  method: "PATCH",
  token: accessA,
  body: { foto_base64: DUMMY_PHOTO_BASE64 },
});
cek("13. PATCH /api/tugas simpan foto lampiran ke DB (200)", r.status === 200 && r.data.foto_base64 === DUMMY_PHOTO_BASE64);

// 14) Anti-IDOR: User B mencoba hapus tugas milik User A -> 403
r = await panggil("/api/auth/register", { method: "POST", body: userB });
const accessB = r.data.access_token;
const refreshB = r.data.refresh_token;

r = await panggil(`/api/tugas?id=${tgId}`, { method: "DELETE", token: accessB });
cek("14. Anti-IDOR: User B hapus tugas milik User A ditolak (403 Forbidden)", r.status === 403);

// 15) Hapus data tes & Logout
r = await panggil(`/api/mata-kuliah?id=${mkId}`, { method: "DELETE", token: accessA });
cek("15. DELETE /api/mata-kuliah oleh pemilik asli sukses (200)", r.status === 200);

r = await panggil("/api/auth/logout", { method: "POST", body: { refresh_token: refreshA } });
await panggil("/api/auth/logout", { method: "POST", body: { refresh_token: refreshB } });
cek("16. POST /api/auth/logout mencabut sesi (200)", r.status === 200);

r = await panggil("/api/auth/refresh", { method: "POST", body: { refresh_token: refreshA } });
cek("17. Refresh token setelah logout ditolak (401)", r.status === 401);

console.log(process.exitCode ? "\nAda tes yang GAGAL." : "\nSEMUA 17 TES KEAMANAN, AUTH, JWT, FOTO & CRUD LULUS 100%!");
