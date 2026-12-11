# Audit Backend Website untuk Aplikasi Android

Tanggal audit: 11 Desember 2026
Repository sumber: `SaputraLolaroh/miss-mey-bms`, branch `main`

## Temuan terverifikasi

### Arsitektur dan database
- Website menggunakan Next.js App Router, TypeScript, dan PostgreSQL melalui Neon.
- Koneksi Neon berada di `lib/db.ts` dan memakai `DATABASE_URL`; aplikasi Android tidak boleh menerima kredensial ini.
- Kode database dan autentikasi berjalan di server Node.js.
- README website menyebut 42 migrasi, tetapi pohon repository saat audit memuat migrasi sampai `0064_two_kloters_and_pickup_time.sql`. Dokumentasi jumlah migrasi perlu diselaraskan; jangan mengasumsikan README mencerminkan skema terkini.

### Autentikasi
- `lib/auth.ts` memakai cookie `miss_mey_session`, bertanda tangan HMAC-SHA256, `httpOnly`, `sameSite=lax`, dan masa berlaku 8 jam.
- Token sesi mengikat ID staf, waktu kedaluwarsa, dan `session_version` dari database.
- Setiap pemeriksaan staf membaca ulang akun aktif, peran, status wajib ganti kata sandi, dan versi sesi dari database.
- `lib/password.ts` memakai scrypt dengan parameter tetap dan perbandingan waktu-konstan.
- Login `/api/auth/masuk` memiliki validasi Zod, lockout setelah lima kegagalan selama 15 menit, dan pencatatan audit login.
- Peran yang digunakan: `OWNER`, `OPERATIONS`, `BAKER`, dan `DEVELOPER`.
- Tidak ditemukan mekanisme bearer token atau sesi native Android pada kode yang diperiksa. Login cookie website tidak boleh dianggap sebagai autentikasi aplikasi Android.

### API dan pola data
- Sebagian operasi tulis sudah memiliki route handler di `app/api/admin/**`, dengan pemeriksaan sesi, role, validasi Zod, dan pemanggilan fungsi SQL.
- Contoh yang diperiksa: POS langsung, menu harian, bahan baku, resep, konfirmasi pesanan, pencatatan pembayaran, perubahan status pesanan, dan pengelolaan kloter.
- Beberapa halaman admin mengambil data baca langsung dari SQL di Server Component, bukan melalui endpoint JSON baca yang dapat dipakai aplikasi native.
- Karena itu, keberadaan halaman admin tidak berarti seluruh modul telah memiliki API mobile. Perlu endpoint baca dan tulis versi mobile yang kontraknya stabil.
- Beberapa operasi mengandalkan fungsi PostgreSQL untuk transaksi atomik, misalnya konfirmasi pesanan dan penjualan POS. Mobile harus memakai jalur bisnis yang sama, bukan menulis langsung ke tabel.

## Keputusan integrasi

1. Website tetap menjadi backend tunggal dan sumber data utama.
2. Pertahankan cookie session website tanpa perubahan perilaku.
3. Tambahkan autentikasi mobile terpisah dan dapat dicabut. Rekomendasi: token sesi acak berentropi tinggi, hanya hash token disimpan di database, masa berlaku terbatas, pencabutan per perangkat, dan pemeriksaan akun/peran terbaru pada setiap request.
4. Buat helper autentikasi khusus route `/api/mobile/v1/**`; jangan mengubah helper cookie website agar menerima token native secara global.
5. Endpoint mobile harus memanggil fungsi bisnis SQL yang sama dengan website dan mencatat actor/audit yang sama.
6. Tambahkan endpoint baca dengan pagination/filter dan bentuk respons konsisten. Jangan memindahkan koneksi Neon ke Android.
7. Gunakan idempotency key untuk aksi yang berisiko terulang karena retry jaringan, khususnya pembayaran, POS, impor, refund, dan perubahan stok.
8. Lakukan perubahan backend melalui commit terpisah dan pemeriksaan CI; hindari perubahan langsung pada alur website yang sudah berfungsi.

## Batas audit ini

Audit ini membaca struktur repository, helper autentikasi, beberapa route handler, dan halaman admin utama. Belum semua route handler, seluruh SQL migration/function, deployment environment, atau database produksi diuji. Belum ada uji login dengan akun nyata, panggilan API dari Android, atau uji printer fisik.

## Tahap teknis berikutnya

- Audit lengkap seluruh route handler dan role matrix.
- Rancang migrasi sesi mobile dan endpoint login/logout/me.
- Tambahkan kontrak API baca dashboard, pesanan, dan riwayat penjualan.
- Uji regresi website sebelum memperluas modul.

## Pemetaan menu berdasarkan layout admin saat ini

Pemetaan berikut berasal dari navigasi `app/admin/layout.tsx`; izin final tetap harus diverifikasi pada setiap endpoint, bukan hanya dengan menyembunyikan menu.

| Peran | Menu yang ditampilkan website |
|---|---|
| OWNER | Ringkasan, Operasional, Kasir POS, Integrasi POS, Produksi, Resep & HPP, Menu Harian, Pemasaran, Pesanan, Riwayat Penjualan, Persediaan, Keuangan, Laporan, Akun Staf |
| OPERATIONS | Operasional, Kasir POS, Integrasi POS, Menu Harian, Pemasaran, Pesanan, Persediaan |
| BAKER | Produksi, Resep & HPP |
| DEVELOPER | Pemeliharaan Teknis |

Catatan: route API memiliki pemeriksaan peran masing-masing. Sebelum mengaktifkan modul di Android, audit seluruh handler dan samakan matriks menu dengan izin server. Jangan menganggap menu yang tidak ditampilkan sebagai pengganti otorisasi endpoint.
