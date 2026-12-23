// =====================================================================
// src/worker.js
// Backend Serverless di CLOUDFLARE WORKERS untuk Aplikasi Tugas Kuliah 028
// Dapat dijalankan lokal memakai `npm run dev` (wrangler dev) maupun live di Cloudflare.
//
// Fitur Keamanan Pertemuan 13:
//   1. Secret Management: SUPABASE_SECRET_KEY & JWT_SECRET di `.dev.vars` (lokal) / Worker Secrets (live)
//   2. Password Hashing: PBKDF2-HMAC-SHA256 (100.000 iterasi + 16-byte Random Salt + timingSafeEqual)
//   3. JWT (RFC 7519): Header.Payload.Signature menggunakan HMAC-SHA256 (HS256)
//   4. Token Lifecycle: Access Token (15 menit) + Refresh Token (7 hari, rotasi otomatis di DB)
//   5. Authentication (401 Unauthorized) & Authorization (403 Forbidden: RBAC Role & Ownership)
//   6. Penyimpanan Foto Kamera (Base64 JPEG) pada Profil (`pengguna`) dan Lampiran Tugas (`tugas`)
// =====================================================================

const ACCESS_TOKEN_TTL = 900;         // 15 menit (900 detik)
const REFRESH_TOKEN_TTL = 7 * 86400;  // 7 hari (604.800 detik)
const PBKDF2_ITERATIONS = 100000;     // 100.000 iterasi key stretching
const MAX_BODY_BYTES = 524288;        // 512 KB (cukup untuk foto JPEG terkompresi)
const MAX_FOTO_CHARS = 400000;        // Batas aman string base64 foto

const encoder = new TextEncoder();
const decoder = new TextDecoder();

// Header CORS (mengizinkan header Authorization untuk Bearer Token & Postman/Browser)
const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PATCH, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function kirimJson(data, status = 200) {
  return new Response(JSON.stringify(data, null, 2), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
    },
  });
}

function kirimError(status, pesan, kode = undefined) {
  const body = kode ? { error: pesan, code: kode } : { error: pesan };
  return kirimJson(body, status);
}

function teksWajib(nilai) {
  if (typeof nilai !== "string") return null;
  const hasil = nilai.trim();
  return hasil.length > 0 ? hasil : null;
}

function ambilId(url) {
  const nilai = Number(url.searchParams.get("id"));
  return Number.isInteger(nilai) && nilai > 0 ? nilai : null;
}

// Validasi string foto base64: boleh null/kosong (untuk hapus foto) atau string base64 <= 400 KB
function validasiFotoBase64(nilai) {
  if (nilai === null || nilai === "") return { valid: true, value: null };
  if (typeof nilai !== "string") return { valid: false, error: "foto_base64 harus berupa teks Base64" };
  const bersih = nilai.trim();
  if (bersih.length === 0) return { valid: true, value: null };
  if (bersih.length > MAX_FOTO_CHARS) {
    return { valid: false, error: "Ukuran foto terlalu besar (maksimal ~300 KB setelah kompresi)" };
  }
  const tanpaPrefix = bersih.replace(/^data:image\/[a-zA-Z0-9.+-]+;base64,/, "");
  if (!/^[A-Za-z0-9+/=\r\n]+$/.test(tanpaPrefix)) {
    return { valid: false, error: "Format Base64 foto tidak valid" };
  }
  return { valid: true, value: tanpaPrefix.replace(/[\r\n]/g, "") };
}

async function bacaBodyJson(request) {
  const panjang = Number(request.headers.get("content-length") || "0");
  if (panjang > MAX_BODY_BYTES) {
    throw new Error("Ukuran body request terlalu besar (maksimal 512 KB)");
  }
  try {
    return await request.json();
  } catch {
    return {};
  }
}

// =====================================================================
// UTILITAS BASE64URL & KRIPTOGRAFI (PASSWORD HASHING + JWT HS256)
// =====================================================================

function bytesToBase64Url(bytes) {
  let binary = "";
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) {
    binary += String.fromCharCode(arr[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function base64UrlToBytes(b64url) {
  if (typeof b64url !== "string" || b64url.length === 0) {
    throw new Error("Format Base64URL kosong");
  }
  let b64 = b64url.replace(/-/g, "+").replace(/_/g, "/");
  const pad = b64.length % 4;
  if (pad > 0) b64 += "=".repeat(4 - pad);
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function jsonToBase64Url(obj) {
  return bytesToBase64Url(encoder.encode(JSON.stringify(obj)));
}

async function sha256Hex(teks) {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(teks));
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

/**
 * Meng-hash password dengan PBKDF2-HMAC-SHA256 + 16-byte Random Salt (100.000 iterasi).
 * Format simpan: $pbkdf2-sha256$i=100000$<salt_b64url>$<hash_b64url>
 */
async function hashPassword(password) {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    encoder.encode(password),
    { name: "PBKDF2" },
    false,
    ["deriveBits"]
  );
  const derivedBits = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      salt,
      iterations: PBKDF2_ITERATIONS,
      hash: "SHA-256",
    },
    keyMaterial,
    256
  );
  return `$pbkdf2-sha256$i=${PBKDF2_ITERATIONS}$${bytesToBase64Url(salt)}$${bytesToBase64Url(derivedBits)}`;
}

/**
 * Memverifikasi password terhadap hash tersimpan secara constant-time (timingSafeEqual).
 */
async function verifikasiPassword(password, storedHash) {
  if (typeof storedHash !== "string" || !storedHash.startsWith("$pbkdf2-sha256$")) {
    return false;
  }
  const parts = storedHash.split("$");
  if (parts.length !== 5) return false;
  const iterMatch = /^i=(\d+)$/.exec(parts[2]);
  if (!iterMatch) return false;
  const iterations = Number(iterMatch[1]);
  if (!Number.isInteger(iterations) || iterations < 10000 || iterations > 500000) return false;

  const salt = base64UrlToBytes(parts[3]);
  const expectedHash = base64UrlToBytes(parts[4]);

  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    encoder.encode(password),
    { name: "PBKDF2" },
    false,
    ["deriveBits"]
  );
  const derivedBits = await crypto.subtle.deriveBits(
    {
      name: "PBKDF2",
      salt,
      iterations,
      hash: "SHA-256",
    },
    keyMaterial,
    expectedHash.length * 8
  );
  const actualHash = new Uint8Array(derivedBits);
  if (actualHash.length !== expectedHash.length) return false;
  return crypto.subtle.timingSafeEqual(actualHash, expectedHash);
}

/**
 * Membuat JWT (RFC 7519): Header.Payload.Signature menggunakan algoritma HS256 (HMAC-SHA256).
 */
async function buatJwt(payload, secret, ttlDetik) {
  if (!secret) throw new Error("JWT_SECRET belum diatur di server");
  const sekarang = Math.floor(Date.now() / 1000);
  const header = { alg: "HS256", typ: "JWT" };
  const isiPayload = {
    ...payload,
    iat: sekarang,
    exp: sekarang + ttlDetik,
  };

  const headerEncoded = jsonToBase64Url(header);
  const payloadEncoded = jsonToBase64Url(isiPayload);
  const signingInput = `${headerEncoded}.${payloadEncoded}`;

  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sigBuffer = await crypto.subtle.sign("HMAC", cryptoKey, encoder.encode(signingInput));
  const signatureEncoded = bytesToBase64Url(sigBuffer);

  return `${signingInput}.${signatureEncoded}`;
}

/**
 * Memverifikasi signature, algoritma (anti alg:none), dan waktu exp JWT.
 */
async function verifikasiJwt(token, secret) {
  if (!secret) throw new Error("JWT_SECRET belum diatur di server");
  const parts = typeof token === "string" ? token.split(".") : [];
  if (parts.length !== 3 || !parts[0] || !parts[1] || !parts[2]) {
    const err = new Error("Struktur token JWT tidak valid");
    err.code = "INVALID_TOKEN";
    throw err;
  }

  const [headerEncoded, payloadEncoded, signatureEncoded] = parts;
  let header;
  try {
    header = JSON.parse(decoder.decode(base64UrlToBytes(headerEncoded)));
  } catch {
    const err = new Error("Header JWT rusak");
    err.code = "INVALID_TOKEN";
    throw err;
  }

  if (!header || header.alg !== "HS256" || header.typ !== "JWT") {
    const err = new Error("Algoritma JWT tidak didukung");
    err.code = "INVALID_ALG";
    throw err;
  }

  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const sigBytes = base64UrlToBytes(signatureEncoded);
  const signingInput = `${headerEncoded}.${payloadEncoded}`;
  const signatureValid = await crypto.subtle.verify(
    "HMAC",
    cryptoKey,
    sigBytes,
    encoder.encode(signingInput)
  );

  if (!signatureValid) {
    const err = new Error("Signature JWT tidak valid (token dipalsukan)");
    err.code = "INVALID_SIGNATURE";
    throw err;
  }

  let payload;
  try {
    payload = JSON.parse(decoder.decode(base64UrlToBytes(payloadEncoded)));
  } catch {
    const err = new Error("Payload JWT tidak valid");
    err.code = "INVALID_TOKEN";
    throw err;
  }

  const sekarang = Math.floor(Date.now() / 1000);
  if (typeof payload.exp !== "number" || sekarang >= payload.exp) {
    const err = new Error("Token sudah kedaluwarsa (expired)");
    err.code = "TOKEN_EXPIRED";
    throw err;
  }

  return payload;
}

// =====================================================================
// KONEKSI KE SUPABASE REST API (MENGGUNAKAN SECRET KEY DI SERVER)
// =====================================================================

async function panggilSupabase(env, pathDanQuery, { method = "GET", body, kembalikanData = false } = {}) {
  if (!env.SUPABASE_URL || !env.SUPABASE_SECRET_KEY) {
    throw new Error("SUPABASE_URL atau SUPABASE_SECRET_KEY belum diatur di Cloudflare Worker");
  }

  const headers = {
    apikey: env.SUPABASE_SECRET_KEY,
    Authorization: `Bearer ${env.SUPABASE_SECRET_KEY}`,
  };

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (kembalikanData) {
    headers["Prefer"] = "return=representation";
  }

  const res = await fetch(`${env.SUPABASE_URL}/rest/v1/${pathDanQuery}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (!res.ok) {
    let detail = `Supabase HTTP ${res.status}`;
    try {
      const errJson = await res.json();
      if (errJson && errJson.message) detail = errJson.message;
    } catch {}
    const err = new Error(detail);
    err.httpStatus = res.status;
    throw err;
  }

  if (res.status === 204) {
    return null;
  }

  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

async function terbitkanSesiToken(env, user) {
  // Catatan: foto_base64 TIDAK dimasukkan ke payload JWT supaya ukuran header tetap ringkas
  const accessToken = await buatJwt(
    {
      sub: String(user.id),
      username: user.username,
      email: user.email,
      nama: user.nama,
      role: user.role,
      type: "access",
    },
    env.JWT_SECRET,
    ACCESS_TOKEN_TTL
  );

  const refreshToken = await buatJwt(
    {
      sub: String(user.id),
      jti: crypto.randomUUID(),
      type: "refresh",
    },
    env.JWT_SECRET,
    REFRESH_TOKEN_TTL
  );

  const tokenHash = await sha256Hex(refreshToken);
  const expiresAt = new Date(Date.now() + REFRESH_TOKEN_TTL * 1000).toISOString();

  await panggilSupabase(env, "sesi_refresh", {
    method: "POST",
    body: {
      pengguna_id: user.id,
      token_hash: tokenHash,
      expires_at: expiresAt,
      revoked: false,
    },
  });

  return {
    access_token: accessToken,
    refresh_token: refreshToken,
    token_type: "Bearer",
    expires_in: ACCESS_TOKEN_TTL,
    refresh_expires_in: REFRESH_TOKEN_TTL,
    user: {
      id: user.id,
      username: user.username,
      email: user.email,
      nama: user.nama,
      role: user.role,
      foto_base64: user.foto_base64 ?? null,
    },
  };
}

async function cekAutentikasi(request, env) {
  const authHeader = request.headers.get("Authorization") || request.headers.get("authorization") || "";
  const match = /^Bearer\s+(.+)$/i.exec(authHeader.trim());
  if (!match) {
    return { ok: false, response: kirimError(401, "Token autentikasi tidak ditemukan (wajib Bearer Token)", "MISSING_TOKEN") };
  }

  try {
    const payload = await verifikasiJwt(match[1].trim(), env.JWT_SECRET);
    if (payload.type !== "access") {
      return { ok: false, response: kirimError(401, "Tipe token bukan Access Token", "WRONG_TOKEN_TYPE") };
    }
    return {
      ok: true,
      user: {
        id: Number(payload.sub),
        username: payload.username,
        email: payload.email,
        nama: payload.nama,
        role: payload.role,
        exp: payload.exp,
      },
    };
  } catch (err) {
    return {
      ok: false,
      response: kirimError(401, err.message || "Token tidak valid atau kedaluwarsa", err.code || "UNAUTHORIZED"),
    };
  }
}

// =====================================================================
// HANDLER UTAMA CLOUDFLARE WORKER
// =====================================================================
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const method = request.method;
    const path = url.pathname.length > 1 ? url.pathname.replace(/\/+$/, "") : url.pathname;

    // Logging aman (TANPA mencetak password / JWT token / foto)
    console.log(JSON.stringify({ message: "incoming_request", method, path }));

    if (method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    try {
      // ==================== 0. KATALOG WEB ENDPOINT (PUBLIK) ====================
      if ((path === "/" || path === "/api") && method === "GET") {
        return kirimJson({
          status: "AKTIF",
          aplikasi: "Backend Aplikasi Tugas Kuliah 028 (Cloudflare Workers + Supabase)",
          keamanan: {
            password_hashing: "PBKDF2-HMAC-SHA256 (100.000 iterasi + 16-byte Random Salt + timingSafeEqual)",
            jwt_algorithm: "HS256 (HMAC-SHA256, RFC 7519)",
            access_token_ttl_detik: ACCESS_TOKEN_TTL,
            refresh_token_ttl_detik: REFRESH_TOKEN_TTL,
            secret_storage: "Cloudflare Worker Encrypted Secrets / .dev.vars + Supabase RLS Enabled",
          },
          daftar_endpoint: [
            { method: "GET", path: "/api", akses: "Publik", fungsi: "Menampilkan status API & daftar seluruh web endpoint" },
            { method: "POST", path: "/api/auth/register", akses: "Publik", fungsi: "Registrasi akun baru (hash password + terbit JWT)" },
            { method: "POST", path: "/api/auth/login", akses: "Publik", fungsi: "Login dengan username/email & password -> Access + Refresh Token" },
            { method: "POST", path: "/api/auth/refresh", akses: "Refresh Token", fungsi: "Memperbarui Access Token yang kedaluwarsa (Token Rotation)" },
            { method: "POST", path: "/api/auth/logout", akses: "Publik/Bearer", fungsi: "Mencabut (revoke) Refresh Token di database" },
            { method: "GET, PATCH", path: "/api/auth/profile", akses: "Bearer Token", fungsi: "Melihat profil & menyimpan/menghapus foto profil (foto_base64) di Supabase" },
            { method: "GET", path: "/api/admin/statistik", akses: "Bearer + Role Admin", fungsi: "Contoh Autorisasi RBAC (403 Forbidden jika Role Mahasiswa)" },
            { method: "GET/POST/DELETE", path: "/api/mata-kuliah", akses: "Bearer + Pemilik", fungsi: "CRUD Mata Kuliah milik user yang sedang login" },
            { method: "GET/POST/PATCH/DELETE", path: "/api/tugas", akses: "Bearer + Pemilik", fungsi: "CRUD Tugas Kuliah (+ JOIN mata_kuliah & foto_base64 lampiran) milik user" },
            { method: "GET/POST/DELETE", path: "/api/catatan", akses: "Bearer + Pemilik", fungsi: "CRUD Catatan Tugas milik user yang sedang login" },
          ],
        });
      }

      // ==================== 1. AUTH: REGISTER ====================
      if (path === "/api/auth/register" && method === "POST") {
        const body = await bacaBodyJson(request);
        const nama = teksWajib(body.nama);
        const usernameRaw = teksWajib(body.username);
        const emailRaw = teksWajib(body.email);
        const password = typeof body.password === "string" ? body.password : "";
        const roleInput = body.role === "Admin" ? "Admin" : "Mahasiswa";

        if (!nama || !usernameRaw || !emailRaw || !password) {
          return kirimError(400, "Nama, username, email, dan password wajib diisi");
        }

        const username = usernameRaw.toLowerCase();
        const email = emailRaw.toLowerCase();

        if (!/^[a-z0-9_.]{3,30}$/.test(username)) {
          return kirimError(400, "Username harus 3-30 karakter (huruf kecil, angka, titik, atau underscore)");
        }
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
          return kirimError(400, "Format email tidak valid");
        }
        if (password.length < 6) {
          return kirimError(400, "Password minimal 6 karakter");
        }

        const cekUsername = await panggilSupabase(env, `pengguna?username=eq.${encodeURIComponent(username)}&select=id`);
        if (cekUsername.length > 0) {
          return kirimError(409, "Username sudah digunakan, silakan pilih username lain");
        }
        const cekEmail = await panggilSupabase(env, `pengguna?email=eq.${encodeURIComponent(email)}&select=id`);
        if (cekEmail.length > 0) {
          return kirimError(409, "Email sudah terdaftar, silakan langsung login");
        }

        const passwordHash = await hashPassword(password);

        const hasil = await panggilSupabase(env, "pengguna?select=id,username,email,nama,role,foto_base64,created_at", {
          method: "POST",
          body: {
            username,
            email,
            nama,
            password_hash: passwordHash,
            role: roleInput,
          },
          kembalikanData: true,
        });

        const sesi = await terbitkanSesiToken(env, hasil[0]);
        return kirimJson(sesi, 201);
      }

      // ==================== 2. AUTH: LOGIN ====================
      if (path === "/api/auth/login" && method === "POST") {
        const body = await bacaBodyJson(request);
        const identifierRaw = teksWajib(body.identifier || body.username || body.email);
        const password = typeof body.password === "string" ? body.password : "";

        if (!identifierRaw || !password) {
          return kirimError(400, "Username/email dan password wajib diisi");
        }

        const identifier = identifierRaw.toLowerCase();
        const kolom = identifier.includes("@") ? "email" : "username";
        const daftarUser = await panggilSupabase(
          env,
          `pengguna?${kolom}=eq.${encodeURIComponent(identifier)}&select=id,username,email,nama,password_hash,role,foto_base64`
        );

        if (!daftarUser || daftarUser.length === 0) {
          return kirimError(401, "Username/email atau password salah", "INVALID_CREDENTIALS");
        }

        const user = daftarUser[0];
        const cocok = await verifikasiPassword(password, user.password_hash);
        if (!cocok) {
          return kirimError(401, "Username/email atau password salah", "INVALID_CREDENTIALS");
        }

        const sesi = await terbitkanSesiToken(env, user);
        return kirimJson(sesi, 200);
      }

      // ==================== 3. AUTH: REFRESH TOKEN ====================
      if (path === "/api/auth/refresh" && method === "POST") {
        const body = await bacaBodyJson(request);
        const refreshToken = teksWajib(body.refresh_token);
        if (!refreshToken) {
          return kirimError(400, "refresh_token wajib dikirim");
        }

        let payload;
        try {
          payload = await verifikasiJwt(refreshToken, env.JWT_SECRET);
        } catch (err) {
          return kirimError(401, "Refresh token tidak valid atau sudah kedaluwarsa, silakan login ulang", "REFRESH_EXPIRED");
        }

        if (payload.type !== "refresh") {
          return kirimError(401, "Token yang dikirim bukan Refresh Token", "WRONG_TOKEN_TYPE");
        }

        const tokenHash = await sha256Hex(refreshToken);
        const sesiList = await panggilSupabase(
          env,
          `sesi_refresh?token_hash=eq.${tokenHash}&select=id,pengguna_id,expires_at,revoked`
        );

        if (!sesiList || sesiList.length === 0) {
          return kirimError(401, "Sesi refresh token tidak ditemukan", "REFRESH_NOT_FOUND");
        }

        const sesiLama = sesiList[0];
        if (sesiLama.revoked || new Date(sesiLama.expires_at).getTime() <= Date.now()) {
          return kirimError(401, "Refresh token sudah dicabut atau kedaluwarsa, silakan login ulang", "REFRESH_REVOKED");
        }

        await panggilSupabase(env, `sesi_refresh?id=eq.${sesiLama.id}`, {
          method: "PATCH",
          body: { revoked: true },
        });

        const userList = await panggilSupabase(
          env,
          `pengguna?id=eq.${sesiLama.pengguna_id}&select=id,username,email,nama,role,foto_base64`
        );
        if (!userList || userList.length === 0) {
          return kirimError(401, "Akun pengguna tidak ditemukan", "USER_NOT_FOUND");
        }

        const sesiBaru = await terbitkanSesiToken(env, userList[0]);
        return kirimJson(sesiBaru, 200);
      }

      // ==================== 4. AUTH: LOGOUT ====================
      if (path === "/api/auth/logout" && method === "POST") {
        const body = await bacaBodyJson(request);
        const refreshToken = teksWajib(body.refresh_token);
        if (refreshToken) {
          const tokenHash = await sha256Hex(refreshToken);
          await panggilSupabase(env, `sesi_refresh?token_hash=eq.${tokenHash}`, {
            method: "PATCH",
            body: { revoked: true },
          });
        }
        return kirimJson({ sukses: true, pesan: "Sesi berhasil dihapus" });
      }

      // ==================== MULAI ENDPOINT TERPROTEKSI BEARER TOKEN ====================
      const auth = await cekAutentikasi(request, env);
      if (!auth.ok) return auth.response;
      const currentUser = auth.user;

      // ==================== 5. AUTH: PROFILE (GET & PATCH FOTO PROFIL) ====================
      if (path === "/api/auth/profile") {
        if (method === "GET") {
          const rows = await panggilSupabase(
            env,
            `pengguna?id=eq.${currentUser.id}&select=id,username,email,nama,role,foto_base64`
          );
          const dbUser = rows?.[0];
          return kirimJson({
            id: dbUser?.id ?? currentUser.id,
            username: dbUser?.username ?? currentUser.username,
            email: dbUser?.email ?? currentUser.email,
            nama: dbUser?.nama ?? currentUser.nama,
            role: dbUser?.role ?? currentUser.role,
            foto_base64: dbUser?.foto_base64 ?? null,
            token_expires_at: new Date(currentUser.exp * 1000).toISOString(),
          });
        }

        if (method === "PATCH") {
          const body = await bacaBodyJson(request);
          const perubahan = {};

          if (body.nama !== undefined && body.nama !== null) {
            const nama = teksWajib(body.nama);
            if (!nama) return kirimError(400, "Nama tidak boleh kosong");
            perubahan.nama = nama;
          }

          if (body.foto_base64 !== undefined) {
            const cekFoto = validasiFotoBase64(body.foto_base64);
            if (!cekFoto.valid) return kirimError(400, cekFoto.error);
            perubahan.foto_base64 = cekFoto.value;
          }

          if (Object.keys(perubahan).length === 0) {
            return kirimError(400, "Tidak ada perubahan profil yang dikirim");
          }

          const updated = await panggilSupabase(
            env,
            `pengguna?id=eq.${currentUser.id}&select=id,username,email,nama,role,foto_base64`,
            {
              method: "PATCH",
              body: perubahan,
              kembalikanData: true,
            }
          );

          const u = updated[0];
          return kirimJson({
            id: u.id,
            username: u.username,
            email: u.email,
            nama: u.nama,
            role: u.role,
            foto_base64: u.foto_base64 ?? null,
            token_expires_at: new Date(currentUser.exp * 1000).toISOString(),
          });
        }

        return kirimError(405, "Method tidak didukung");
      }

      // ==================== 6. AUTORISASI RBAC: KHUSUS ADMIN ====================
      if (path === "/api/admin/statistik" && method === "GET") {
        if (currentUser.role !== "Admin") {
          return kirimError(
            403,
            "Akses ditolak (403 Forbidden): Endpoint ini hanya boleh diakses oleh Role Admin",
            "FORBIDDEN_ROLE"
          );
        }
        const [users, mk, tugas, catatan] = await Promise.all([
          panggilSupabase(env, "pengguna?select=id"),
          panggilSupabase(env, "mata_kuliah?select=id"),
          panggilSupabase(env, "tugas?select=id"),
          panggilSupabase(env, "catatan?select=id"),
        ]);
        return kirimJson({
          akses_oleh: currentUser.username,
          role: currentUser.role,
          total_pengguna: users.length,
          total_mata_kuliah: mk.length,
          total_tugas: tugas.length,
          total_catatan: catatan.length,
        });
      }

      // ==================== 7. TABEL `mata_kuliah` (BEARER + KEPEMILIKAN) ====================
      if (path === "/api/mata-kuliah") {
        if (method === "GET") {
          const data = await panggilSupabase(
            env,
            `mata_kuliah?pengguna_id=eq.${currentUser.id}&select=id,nama,dosen,created_at&order=nama.asc`
          );
          return kirimJson(data);
        }

        if (method === "POST") {
          const body = await bacaBodyJson(request);
          const nama = teksWajib(body.nama);
          const dosen = teksWajib(body.dosen);
          if (!nama || !dosen) {
            return kirimError(400, "Nama mata kuliah dan dosen wajib diisi");
          }
          const hasil = await panggilSupabase(env, "mata_kuliah?select=id,nama,dosen,created_at", {
            method: "POST",
            body: { nama, dosen, pengguna_id: currentUser.id },
            kembalikanData: true,
          });
          return kirimJson(hasil[0], 201);
        }

        if (method === "DELETE") {
          const id = ambilId(url);
          if (!id) return kirimError(400, "Parameter id wajib berupa angka");

          const target = await panggilSupabase(env, `mata_kuliah?id=eq.${id}&select=id,pengguna_id`);
          if (!target || target.length === 0) return kirimError(404, "Mata kuliah tidak ditemukan");
          if (target[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Anda bukan pemilik mata kuliah ini", "FORBIDDEN_OWNER");
          }

          await panggilSupabase(env, `mata_kuliah?id=eq.${id}`, { method: "DELETE" });
          return kirimJson({ sukses: true });
        }

        return kirimError(405, "Method tidak didukung");
      }

      // ==================== 8. TABEL `tugas` (BEARER + KEPEMILIKAN + FOTO LAMPIRAN) ====================
      if (path === "/api/tugas") {
        const selectJoin = "select=id,nama,mata_kuliah_id,selesai,foto_base64,created_at,mata_kuliah(nama,dosen)";

        if (method === "GET") {
          let query = `tugas?pengguna_id=eq.${currentUser.id}&${selectJoin}&order=id.desc`;
          if (url.searchParams.get("belum_selesai") === "true") {
            query += "&selesai=eq.false";
          }
          const data = await panggilSupabase(env, query);
          return kirimJson(data);
        }

        if (method === "POST") {
          const body = await bacaBodyJson(request);
          const nama = teksWajib(body.nama);
          const mataKuliahId = Number(body.mata_kuliah_id);
          if (!nama) return kirimError(400, "Nama tugas wajib diisi");
          if (!Number.isInteger(mataKuliahId) || mataKuliahId <= 0) {
            return kirimError(400, "mata_kuliah_id wajib diisi");
          }

          const cekMk = await panggilSupabase(env, `mata_kuliah?id=eq.${mataKuliahId}&select=id,pengguna_id`);
          if (!cekMk || cekMk.length === 0) return kirimError(404, "Mata kuliah tidak ditemukan");
          if (cekMk[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Mata kuliah tersebut milik pengguna lain", "FORBIDDEN_OWNER");
          }

          const payloadInsert = {
            nama,
            mata_kuliah_id: mataKuliahId,
            pengguna_id: currentUser.id,
          };

          if (body.foto_base64 !== undefined) {
            const cekFoto = validasiFotoBase64(body.foto_base64);
            if (!cekFoto.valid) return kirimError(400, cekFoto.error);
            payloadInsert.foto_base64 = cekFoto.value;
          }

          const hasil = await panggilSupabase(env, `tugas?${selectJoin}`, {
            method: "POST",
            body: payloadInsert,
            kembalikanData: true,
          });
          return kirimJson(hasil[0], 201);
        }

        if (method === "PATCH") {
          const id = ambilId(url);
          if (!id) return kirimError(400, "Parameter id wajib berupa angka");

          const target = await panggilSupabase(env, `tugas?id=eq.${id}&select=id,pengguna_id`);
          if (!target || target.length === 0) return kirimError(404, "Tugas tidak ditemukan");
          if (target[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Anda bukan pemilik tugas ini", "FORBIDDEN_OWNER");
          }

          const body = await bacaBodyJson(request);
          const perubahan = {};

          if (body.nama !== undefined && body.nama !== null) {
            const nama = teksWajib(body.nama);
            if (!nama) return kirimError(400, "Nama tugas tidak boleh kosong");
            perubahan.nama = nama;
          }
          if (body.mata_kuliah_id !== undefined && body.mata_kuliah_id !== null) {
            const mkId = Number(body.mata_kuliah_id);
            if (!Number.isInteger(mkId) || mkId <= 0) {
              return kirimError(400, "mata_kuliah_id tidak valid");
            }
            const cekMk = await panggilSupabase(env, `mata_kuliah?id=eq.${mkId}&select=id,pengguna_id`);
            if (!cekMk || cekMk.length === 0) return kirimError(404, "Mata kuliah tidak ditemukan");
            if (cekMk[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
              return kirimError(403, "Akses ditolak: Mata kuliah milik pengguna lain", "FORBIDDEN_OWNER");
            }
            perubahan.mata_kuliah_id = mkId;
          }
          if (body.selesai !== undefined && body.selesai !== null) {
            perubahan.selesai = Boolean(body.selesai);
          }
          if (body.foto_base64 !== undefined) {
            const cekFoto = validasiFotoBase64(body.foto_base64);
            if (!cekFoto.valid) return kirimError(400, cekFoto.error);
            perubahan.foto_base64 = cekFoto.value;
          }

          if (Object.keys(perubahan).length === 0) {
            return kirimError(400, "Tidak ada data yang diubah");
          }

          const hasil = await panggilSupabase(env, `tugas?id=eq.${id}&${selectJoin}`, {
            method: "PATCH",
            body: perubahan,
            kembalikanData: true,
          });
          return kirimJson(hasil[0]);
        }

        if (method === "DELETE") {
          const id = ambilId(url);
          if (!id) return kirimError(400, "Parameter id wajib berupa angka");

          const target = await panggilSupabase(env, `tugas?id=eq.${id}&select=id,pengguna_id`);
          if (!target || target.length === 0) return kirimError(404, "Tugas tidak ditemukan");
          if (target[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Anda bukan pemilik tugas ini", "FORBIDDEN_OWNER");
          }

          await panggilSupabase(env, `tugas?id=eq.${id}`, { method: "DELETE" });
          return kirimJson({ sukses: true });
        }

        return kirimError(405, "Method tidak didukung");
      }

      // ==================== 9. TABEL `catatan` (BEARER + KEPEMILIKAN) ====================
      if (path === "/api/catatan") {
        if (method === "GET") {
          const data = await panggilSupabase(
            env,
            `catatan?pengguna_id=eq.${currentUser.id}&select=id,tugas_id,isi,created_at&order=id.desc`
          );
          return kirimJson(data);
        }

        if (method === "POST") {
          const body = await bacaBodyJson(request);
          const isi = teksWajib(body.isi);
          const tugasId = Number(body.tugas_id);
          if (!isi) return kirimError(400, "Isi catatan wajib diisi");
          if (!Number.isInteger(tugasId) || tugasId <= 0) {
            return kirimError(400, "tugas_id wajib diisi");
          }

          const cekTugas = await panggilSupabase(env, `tugas?id=eq.${tugasId}&select=id,pengguna_id`);
          if (!cekTugas || cekTugas.length === 0) return kirimError(404, "Tugas tidak ditemukan");
          if (cekTugas[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Tugas tersebut milik pengguna lain", "FORBIDDEN_OWNER");
          }

          const hasil = await panggilSupabase(env, "catatan?select=id,tugas_id,isi,created_at", {
            method: "POST",
            body: { tugas_id: tugasId, isi, pengguna_id: currentUser.id },
            kembalikanData: true,
          });
          return kirimJson(hasil[0], 201);
        }

        if (method === "DELETE") {
          const id = ambilId(url);
          if (!id) return kirimError(400, "Parameter id wajib berupa angka");

          const target = await panggilSupabase(env, `catatan?id=eq.${id}&select=id,pengguna_id`);
          if (!target || target.length === 0) return kirimError(404, "Catatan tidak ditemukan");
          if (target[0].pengguna_id !== currentUser.id && currentUser.role !== "Admin") {
            return kirimError(403, "Akses ditolak: Anda bukan pemilik catatan ini", "FORBIDDEN_OWNER");
          }

          await panggilSupabase(env, `catatan?id=eq.${id}`, { method: "DELETE" });
          return kirimJson({ sukses: true });
        }

        return kirimError(405, "Method tidak didukung");
      }

      return kirimError(404, "Endpoint tidak ditemukan");
    } catch (e) {
      const pesan = e instanceof Error ? e.message : String(e);
      console.error(JSON.stringify({ message: "request_failed", method, path, error: pesan }));
      return kirimError(500, pesan || "Terjadi kesalahan di server");
    }
  },
};
