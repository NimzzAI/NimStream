# Server komunitas NimStream (Supabase)

Fitur akun, chat, komentar, like, teman, dan peringkat streak memakai satu project Supabase.
Tanpa project ini aplikasi tetap jalan normal; tombol Komunitas dan Komentar otomatis tersembunyi.

## Pasang (sekali saja, sekitar 10 menit)

1. Buat project di <https://supabase.com> (paket gratis cukup).
2. **SQL Editor** → tempel isi `supabase/schema.sql` → Run. Aman dijalankan ulang.
3. **Authentication → Providers → Email**: pastikan **Confirm email** tetap **ON**.
   Ini wajib: peran owner diberikan server hanya setelah email `kupretnaim828@gmail.com`
   terkonfirmasi, sehingga orang lain tidak bisa mendaftar lebih dulu dengan email itu.
4. **Project Settings → API**: salin **Project URL** dan **anon public key**
   (anon key memang publik; datanya dijaga RLS di `schema.sql`. Jangan pernah memakai `service_role` di aplikasi).
5. Di GitHub repo: **Settings → Secrets and variables → Actions → New repository secret**
   - `SUPABASE_URL` = Project URL (diawali `https://`)
   - `SUPABASE_ANON_KEY` = anon public key
6. Push ke `main`. Build berikutnya memuat kunci itu.
7. Buka aplikasi → ikon Komunitas → Daftar memakai email owner → konfirmasi email → masuk.
   Lencana OWNER emas muncul otomatis.

Build lokal: `./gradlew assembleDebug -PSUPABASE_URL=https://xxxx.supabase.co -PSUPABASE_ANON_KEY=...`

## Yang dilakukan server

| Hal | Cara |
| --- | --- |
| Peran owner/moderator | Kolom `role` tidak bisa diubah klien; owner lewat trigger, moderator lewat `set_role` (owner saja) |
| Blokir | `set_banned` (moderator/owner; owner tidak bisa diblokir moderator). Akun terblokir tidak bisa menulis |
| Anti-spam | Jeda 1 detik per pesan, 3 detik per komentar |
| Pesan langsung | Hanya pengirim dan penerima yang bisa membaca (lewat RLS) |
| Streak | Klien melaporkan tanggal hari aktif; peringkat dihitung server. Ini peringkat santai, bukan anti-curang |
| Online | Tercatat jika terlihat dalam 3 menit terakhir |
| Foto profil & banner | Bucket `avatars` (maks 300 KB) dan `banners` (maks 800 KB), publik, JPEG saja, dibuat otomatis oleh `schema.sql`. Pengguna hanya bisa menulis `<id-sendiri>/avatar.jpg` atau `banner.jpg`. Tabel `profiles` hanya menyimpan nomor versi gambar (`avatar_v`, `banner_v`); aplikasi sendiri yang menyusun URL-nya |

## Moderasi

Laporan komentar masuk ke tabel `reports` (hanya owner dan moderator yang bisa membaca) di Table Editor.
Jadikan seseorang moderator lewat SQL Editor (berjalan sebagai admin project):

```sql
update public.profiles set role = 'moderator' where username = 'nama';
```

Menghapus foto/banner pengguna lain (moderator/owner): `select public.moderate_media('<uuid pengguna>');`
atau lewat tombol di profil pengguna di aplikasi. Fungsi ini mereset versi gambar ke 0 (owner tidak bisa
disentuh moderator). Berkasnya tetap ada di Storage sampai ditimpa pemiliknya; hapus manual lewat
dashboard Storage jika perlu.

## Batas paket gratis

Chat memakai polling tiap 3 detik hanya saat layar chat terbuka, jadi trafiknya kecil. Jika komunitas
membesar, pantau penggunaan di dashboard Supabase. Storage paket gratis 1 GB; dengan foto dikompres
ke ~100–300 KB dan banner ~200–600 KB, kira-kira cukup untuk ribuan pengguna.
