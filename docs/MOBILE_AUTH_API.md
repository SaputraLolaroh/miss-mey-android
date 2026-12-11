# Kontrak API Autentikasi Android

Base URL produksi: `https://miss-mey-bms-saputra-lolaroh.vercel.app/api/mobile/v1`

Semua endpoint hanya melalui HTTPS. Respons privat memakai `Cache-Control: no-store`.

## Login

`POST /auth/login`

Request JSON:
```json
{
  "username": "nama-pengguna-staf",
  "password": "kata-sandi-staf",
  "deviceName": "Nama perangkat Android"
}
```

Berhasil: `200`, berisi `accessToken`, `expiresAt`, dan profil staf. Token dikirim pada request berikutnya sebagai `Authorization: Bearer <accessToken>`. Masa berlaku sesi awal 30 hari.

Gagal: `400` untuk input tidak valid atau `401` untuk kredensial/akun tidak valid atau terkunci. Aturan lockout lima percobaan selama 15 menit menggunakan kolom akun staf yang sama dengan login website.

## Profil dan validasi sesi

`GET /auth/me`

Header: `Authorization: Bearer <accessToken>`

Berhasil mengembalikan profil staf dan peran terbaru. `401` berarti sesi tidak berlaku, kedaluwarsa, dicabut, akun nonaktif, atau versi sesi staf berubah.

## Logout

`POST /auth/logout`

Header: `Authorization: Bearer <accessToken>`

Mencabut sesi perangkat saat ini. Sesi website berbasis cookie tidak terpengaruh.

## Ringkasan dashboard

`GET /dashboard`

Header: `Authorization: Bearer <accessToken>`

Mengembalikan ringkasan tanggal usaha WITA, pesanan hari ini, status produksi, stok menu, dan data dua kloter. Data omzet dan jumlah transaksi hanya dikirim untuk peran `OWNER` dan `OPERATIONS`; peran `BAKER` tidak menerima data keuangan. Endpoint tetap memvalidasi sesi dan peran di server.

## Daftar pesanan aktif

`GET /orders`

Header: `Authorization: Bearer <accessToken>`

Mengembalikan maksimal 150 pesanan aktif untuk tanggal usaha WITA saat ini, beserta nomor antrean, nama dan kontak pelanggan, waktu masuk/pengambilan, rincian produk, jumlah terkonfirmasi, dan total permintaan. Akses dibatasi untuk `OWNER` dan `OPERATIONS`; akun `BAKER` menggunakan tampilan produksi dan tidak memperoleh daftar kontak pelanggan dari endpoint ini.

## Aksi pesanan

Semua aksi berikut membutuhkan bearer token dan hanya tersedia untuk `OWNER` serta `OPERATIONS`:

- `POST /orders/{id}/confirm`: konfirmasi jumlah tiap baris. Untuk pesanan transfer, staf wajib memastikan dana benar-benar diterima dan mengirim `paymentVerified: true`; referensi transfer opsional.
- `POST /orders/{id}/reject`: menolak pesanan dengan alasan wajib.
- `POST /orders/{id}/payment`: mencatat pembayaran tunai, transfer bank, QRIS, atau metode lain.
- `POST /orders/{id}/status`: `{"action":"READY"}` untuk menandai siap diambil, atau `{"action":"COMPLETED"}` untuk menyelesaikan. Server menolak penyelesaian jika pembayaran belum lunas.

Semua perubahan memakai fungsi transaksi/database yang sama dengan website dan mencatat aktivitas. Aplikasi tidak boleh menganggap aksi berhasil sebelum server mengembalikan respons sukses.

## POS dan sesi kas

- `GET /pos`: menu hari ini yang tersedia, harga, stok, dan status sesi kas.
- `POST /pos`: membuat penjualan langsung memakai fungsi penjualan website.
- `GET /cash/session`: membaca sesi kas yang sedang terbuka.
- `POST /cash/session`: `{"action":"OPEN","openingBalance":0}` untuk membuka sesi atau `{"action":"CLOSE","actualCash":0}` untuk menutup dan merekonsiliasi.
- `POST /cash/movement`: mencatat kas masuk atau keluar beserta alasan.

Semua endpoint kasir dan kas hanya tersedia untuk OWNER dan OPERATIONS. Server tetap memvalidasi stok, HPP, pembayaran, dan status sesi kas.

## Produksi dan persediaan

- `GET /production?date=YYYY-MM-DD`: menu terbit, batch, bahan, resep terbit, kloter 1–2, dan status operasional. Tanpa tanggal, server menggunakan tanggal usaha Asia/Makassar.
- `POST /production`: tindakan `CREATE_BATCH`, `CREATE_KLOTER`, `UPDATE_KLOTER`, `OPERATIONS`, `START_BATCH`, dan `COMPLETE_BATCH`.
- `GET /inventory`: stok bahan, batas minimum, riwayat pergerakan stok. Rincian biaya hanya untuk OWNER.
- `POST /inventory`: `CREATE_INGREDIENT`, `PURCHASE`, dan `ADJUST`. Perubahan stok hanya OWNER/OPERATIONS.

Penyelesaian batch wajib mengirim hasil aktual, produk gagal, dan pemakaian aktual setiap bahan. Server menghitung stok dan HPP; Android tidak menghitung atau mengubah saldo stok sendiri.

## Menu harian

- `GET /menu?date=YYYY-MM-DD`: status menu, item, harga, stok, dan katalog aktif.
- `POST /menu`: simpan draf atau terbitkan menu cepat dengan `stockQuantities.salt` dan `stockQuantities.tarobun`.
- Menu cepat memakai semua varian katalog yang telah disetel pada website; jumlah stok ditentukan per kelompok Salt Bread dan Taro Bun. Hanya OWNER dapat menerbitkan; OPERATIONS hanya dapat menyimpan draf.

## Resep dan HPP

- `GET /recipes`: daftar produk, bahan aktif, riwayat versi resep, dan estimasi HPP. Biaya hanya dikembalikan untuk OWNER.
- `POST /recipes`: menyimpan versi resep sebagai draf atau menerbitkan versi untuk OWNER. BAKER hanya dapat membuat draf.
- Estimasi biaya resep tidak menggantikan HPP aktual batch; HPP aktual dihitung backend dari pemakaian bahan saat batch diselesaikan.

## Integrasi POS eksternal

- `GET /pos-integrations`: integrasi POS, katalog produk, pemetaan, dan riwayat sinkronisasi.
- `POST /pos-integrations`: `CREATE` untuk mendaftarkan provider, `MAP` untuk memetakan kode produk, dan `IMPORT` untuk mengimpor transaksi CSV yang telah diparsing aplikasi.
- ID transaksi eksternal menjadi kunci deduplikasi. Impor CSV tetap mengikuti validasi tanggal bisnis, pemetaan, stok, sesi kas, dan pembayaran pada backend website.
- Token API/webhook hanya ditampilkan saat integrasi dibuat; simpan secara aman.

## Keuangan, pemasaran, dan notifikasi

- `GET /finance`: laporan bulanan, penjualan, HPP, laba, pengeluaran, pembayaran, modal, dan rekonsiliasi kas. Hanya OWNER.
- `POST /finance`: `EXPENSE` untuk pengeluaran dan `CAPITAL` untuk modal masuk/penarikan. Hanya OWNER.
- `GET /marketing`: daftar tautan promosi aktif.
- `POST /marketing`: membuat tautan promosi dengan sumber Facebook, Instagram, TikTok, WhatsApp, langsung, atau lainnya.
- `GET /notifications`: kotak masuk notifikasi staf dan jumlah belum dibaca.
- `POST /notifications`: menandai maksimal 50 notifikasi sebagai sudah dibaca.

Aplikasi saat ini menampilkan kotak masuk notifikasi; integrasi push native Android masih memerlukan konfigurasi dan pengujian perangkat.

## Peran

- `OWNER`
- `OPERATIONS`
- `BAKER`
- `DEVELOPER`

Peran yang dikembalikan hanya informasi UI. Setiap endpoint data tetap wajib melakukan pemeriksaan role di server. Jangan mengandalkan penyembunyian tombol pada aplikasi.

## Catatan status implementasi

Endpoint dibuat di branch `mobile-api-foundation` pada repository website. Migration `0065_mobile_sessions.sql` harus diterapkan ke Neon dan branch tersebut harus melewati pemeriksaan, review, serta deployment sebelum endpoint tersedia pada domain produksi. Jangan menganggap login Android sudah aktif di produksi sampai langkah tersebut selesai.
