-- =====================================================================
-- SKEMA DATABASE SUPABASE (PostgreSQL) + AUTENTIKASI, AUTORISASI & FOTO
-- Aplikasi Daftar Tugas Kuliah 028
-- Tabel: pengguna, sesi_refresh, mata_kuliah, tugas, catatan
-- =====================================================================

-- 1. Tabel Akun Pengguna (Password di-hash PBKDF2-HMAC-SHA256 + Random Salt + Foto Profil)
create table if not exists public.pengguna (
  id            bigint generated always as identity primary key,
  username      text        not null unique,
  email         text        not null unique,
  nama          text        not null,
  password_hash text        not null,
  role          text        not null default 'Mahasiswa' check (role in ('Mahasiswa', 'Admin')),
  foto_base64   text,
  created_at    timestamptz not null default now()
);

-- 2. Tabel Sesi Refresh Token (Disimpan sebagai SHA-256 Hash untuk Token Rotation & Logout)
create table if not exists public.sesi_refresh (
  id          bigint generated always as identity primary key,
  pengguna_id bigint      not null references public.pengguna(id) on delete cascade,
  token_hash  text        not null unique,
  expires_at  timestamptz not null,
  revoked     boolean     not null default false,
  created_at  timestamptz not null default now()
);

-- 3. Tabel Mata Kuliah (Dilengkapi pengguna_id untuk Autorisasi Kepemilikan / Anti-IDOR)
create table if not exists public.mata_kuliah (
  id          bigint generated always as identity primary key,
  pengguna_id bigint      references public.pengguna(id) on delete cascade,
  nama        text        not null,
  dosen       text        not null,
  created_at  timestamptz not null default now()
);

-- 4. Tabel Tugas (Dilengkapi foto_base64 untuk menyimpan foto lampiran kamera di database)
create table if not exists public.tugas (
  id              bigint generated always as identity primary key,
  pengguna_id     bigint      references public.pengguna(id) on delete cascade,
  nama            text        not null,
  mata_kuliah_id  bigint      not null references public.mata_kuliah(id) on delete cascade,
  selesai         boolean     not null default false,
  foto_base64     text,
  created_at      timestamptz not null default now()
);

-- 5. Tabel Catatan
create table if not exists public.catatan (
  id          bigint generated always as identity primary key,
  pengguna_id bigint      references public.pengguna(id) on delete cascade,
  tugas_id    bigint      not null references public.tugas(id) on delete cascade,
  isi         text        not null,
  created_at  timestamptz not null default now()
);

-- Index Foreign Key
create index if not exists idx_sesi_refresh_pengguna on public.sesi_refresh(pengguna_id);
create index if not exists idx_mata_kuliah_pengguna  on public.mata_kuliah(pengguna_id);
create index if not exists idx_tugas_pengguna        on public.tugas(pengguna_id);
create index if not exists idx_tugas_mata_kuliah     on public.tugas(mata_kuliah_id);
create index if not exists idx_catatan_pengguna      on public.catatan(pengguna_id);
create index if not exists idx_catatan_tugas         on public.catatan(tugas_id);

-- Aktifkan Row Level Security (RLS) di semua tabel
alter table public.pengguna     enable row level security;
alter table public.sesi_refresh enable row level security;
alter table public.mata_kuliah  enable row level security;
alter table public.tugas        enable row level security;
alter table public.catatan      enable row level security;
