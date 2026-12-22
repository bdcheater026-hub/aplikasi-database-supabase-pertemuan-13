// =====================================================================
// scripts/tes-live.mjs
// Skrip tes otomatis menyeluruh untuk menguji Autentikasi (Register, Login,
// Password Hashing, JWT Bearer Token, Refresh Token Rotation, Logout),
// Autorisasi (401 Unauthorized vs 403 Forbidden RBAC & Anti-IDOR),
// serta seluruh endpoint CRUD Cloudflare Workers + Supabase 028!
// =====================================================================

const BASE = process.env.API_URL || "https://api-tugas-kuliah-028.rafli-tugas.workers.dev";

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

// 1) Akses endpoint terproteksi TANPA token -> wajib ditolak 401 Unauthorized
r = await panggil("/api/tugas");
cek("1. GET /api/tugas tanpa token ditolak (401)", r.status === 401);

// 2) Register User A (Mahasiswa)
r = await panggil("/api/auth/register", { method: "POST", body: userA });
cek("2. POST /api/auth/register User A (201 + JWT)", r.status === 201 && !!r.data.access_token && !!r.data.refresh_token);

// 3) Login salah password -> wajib ditolak 401
r = await panggil("/api/auth/login", {
  method: "POST",
  body: { identifier: userA.username, password: "SalahPassword999" },
});
cek("3. POST /api/auth/login password salah ditolak (401)", r.status === 401);

// 4) Login benar pakai username -> dapat Access Token & Refresh Token
r = await panggil("/api/auth/login", {
  method: "POST",
  body: { identifier: userA.username, password: userA.password },
});
cek("4. POST /api/auth/login pakai username sukses (200)", r.status === 200 && !!r.data.access_token);
let accessA = r.data.access_token;
let refreshA = r.data.refresh_token;

// 5) Cek profil dengan Bearer Token
r = await panggil("/api/auth/profile", { token: accessA });
cek("5. GET /api/auth/profile dengan Bearer Token (200)", r.status === 200 && r.data.username === userA.username);

// 6) Tes pemalsuan JWT (ubah payload role jadi Admin tanpa JWT_SECRET) -> wajib ditolak 401
const parts = accessA.split(".");
const fakePayload = Buffer.from(JSON.stringify({ sub: "1", role: "Admin", exp: 9999999999 })).toString("base64url");
const tamperedToken = `${parts[0]}.${fakePayload}.${parts[2]}`;
r = await panggil("/api/auth/profile", { token: tamperedToken });
cek("6. Token JWT dimodifikasi hacker ditolak Signature (401)", r.status === 401);

// 7) Tes Autorisasi RBAC: Role Mahasiswa akses /api/admin/statistik -> wajib 403 Forbidden
r = await panggil("/api/admin/statistik", { token: accessA });
cek("7. Role Mahasiswa akses /api/admin/statistik ditolak (403 Forbidden)", r.status === 403);

// 8) Tes Refresh Token Rotation
r = await panggil("/api/auth/refresh", {
  method: "POST",
  body: { refresh_token: refreshA },
});
cek("8. POST /api/auth/refresh memperbarui Access Token (200)", r.status === 200 && !!r.data.access_token);
const oldRefreshA = refreshA;
accessA = r.data.access_token;
refreshA = r.data.refresh_token;

// Refresh token lama yang sudah dipakai tidak boleh dipakai ulang (anti-replay)
r = await panggil("/api/auth/refresh", {
  method: "POST",
  body: { refresh_token: oldRefreshA },
});
cek("9. Refresh Token lama tidak bisa dipakai ulang / anti-replay (401)", r.status === 401);

// 9) CRUD Terproteksi milik User A
r = await panggil("/api/mata-kuliah", {
  method: "POST",
  token: accessA,
  body: { nama: "Keamanan Mobile", dosen: "Pak Dosen" },
});
cek("10. POST /api/mata-kuliah dengan Bearer Token (201)", r.status === 201 && !!r.data.id);
const mkId = r.data.id;

r = await panggil("/api/tugas", {
  method: "POST",
  token: accessA,
  body: { nama: "Implementasi JWT & Keystore", mata_kuliah_id: mkId },
});
cek("11. POST /api/tugas (+ JOIN mata_kuliah) (201)", r.status === 201 && r.data.mata_kuliah?.nama === "Keamanan Mobile");
const tgId = r.data.id;

// 10) Tes Autorisasi Anti-IDOR: User B mencoba menghapus tugas milik User A -> wajib 403 Forbidden!
r = await panggil("/api/auth/register", { method: "POST", body: userB });
const accessB = r.data.access_token;
const refreshB = r.data.refresh_token;

r = await panggil(`/api/tugas?id=${tgId}`, { method: "DELETE", token: accessB });
cek("12. Anti-IDOR: User B hapus tugas milik User A ditolak (403 Forbidden)", r.status === 403);

// 11) Bersihkan data tes & Logout
r = await panggil(`/api/mata-kuliah?id=${mkId}`, { method: "DELETE", token: accessA });
cek("13. DELETE /api/mata-kuliah oleh pemilik asli sukses (200)", r.status === 200);

r = await panggil("/api/auth/logout", { method: "POST", body: { refresh_token: refreshA } });
r = await panggil("/api/auth/logout", { method: "POST", body: { refresh_token: refreshB } });
cek("14. POST /api/auth/logout mencabut sesi (200)", r.status === 200);

r = await panggil("/api/auth/refresh", { method: "POST", body: { refresh_token: refreshA } });
cek("15. Refresh token setelah logout ditolak (401)", r.status === 401);

console.log(process.exitCode ? "\nAda tes keamanan yang GAGAL." : "\nSEMUA 15 TES KEAMANAN, AUTH, JWT & CRUD LULUS 100%!");
