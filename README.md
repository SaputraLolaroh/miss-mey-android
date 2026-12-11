# Miss Mey Android

Aplikasi Android pendamping penuh untuk **Miss Mey BMS**. Repository ini terpisah dari website `SaputraLolaroh/miss-mey-bms`; pengembangan aplikasi tidak mengubah atau merusak website produksi.

## Tujuan

Menyediakan seluruh kemampuan ruang kerja admin Miss Mey dalam aplikasi Android, dengan backend dan PostgreSQL Neon milik website sebagai sumber data utama. Aplikasi tidak membuat database pesanan terpisah dan tidak boleh mengakses Neon secara langsung dari perangkat.

## Teknologi

- Kotlin
- Android Jetpack Compose
- Android minSdk 26 (Android 8.0); target SDK 35
- HTTPS API website untuk autentikasi dan seluruh operasi data
- Bluetooth Classic RFCOMM / SPP dan ESC/POS untuk printer thermal

## Modul aplikasi

1. Autentikasi, sesi, dan hak akses owner/staf
2. Ringkasan dashboard
3. Operasional dan pengaturan usaha
4. Kasir POS, pembayaran, sesi kas, dan rekonsiliasi
5. Integrasi POS dan impor CSV
6. Pesanan, antrean, status, dan riwayat penjualan
7. Produksi, kloter, stok, dan transfer produksi
8. Resep, bahan baku, pembelian, dan HPP
9. Menu harian dan katalog produk
10. Pemasaran, kanal penjualan, dan kampanye
11. Pengeluaran, modal, laporan laba, audit, dan pembalikan transaksi
12. Notifikasi operasional
13. Pengaturan perangkat dan printer thermal

## Integrasi backend

Website tetap menjadi backend dan sumber kebenaran data. Semua endpoint mobile harus:
- menggunakan HTTPS;
- memverifikasi sesi dan peran di server;
- menerapkan validasi dan aturan transaksi yang sama dengan website;
- tidak mengirim rahasia server atau kredensial database ke aplikasi;
- mempertahankan audit trail, deduplikasi, dan idempotensi untuk operasi transaksi.

**Penting:** endpoint API mobile belum dianggap tersedia hanya karena website memiliki halaman admin. Sebelum modul data diaktifkan, kontrak API harus diperiksa dan ditambahkan di repository website secara kompatibel. Jangan mengubah atau mengganti alur website yang sudah berjalan.

## Autentikasi aplikasi

Aplikasi memakai akun staf website melalui API `/api/mobile/v1/auth/**`. Token sesi disimpan terenkripsi menggunakan Android Keystore; kata sandi tidak disimpan. Integrasi belum dapat dipakai sampai branch backend `feature/mobile-auth-v1` digabung, migrasi `0065_mobile_staff_sessions.sql` diterapkan, dan website dideploy. Lihat kontrak API pada repository website di `docs/MOBILE_API_V1.md`.

## Printer

Versi awal menargetkan printer thermal ESC/POS 58 mm melalui Bluetooth Classic SPP. Kompatibilitas bergantung pada dukungan SPP printer dan izin Bluetooth Android. AT-5805 menjadi perangkat uji awal. USB OTG dan printer lain dapat ditambahkan setelah diuji.

## Pengembangan

Buka folder repository ini melalui Android Studio versi yang mendukung Android Gradle Plugin pada proyek. Sinkronkan Gradle, lalu jalankan konfigurasi `app` pada perangkat Android atau emulator.

Jangan memasukkan `.env`, token pemilik, kata sandi, kredensial Neon, atau kunci rahasia ke repository.

## Status

- [x] Repository Android terpisah dibuat
- [x] Fondasi Kotlin dan Jetpack Compose
- [x] Kerangka izin Bluetooth dan koneksi printer SPP
- [x] Fondasi layar login staf dan klien API autentikasi mobile
- [x] Penyimpanan token terenkripsi memakai Android Keystore
- [ ] Penggabungan dan deployment API autentikasi pada website
- [ ] Migrasi sesi mobile diterapkan pada database Neon
- [ ] Validasi login pada perangkat Android nyata
- [ ] Implementasi modul admin secara bertahap
- [ ] Uji cetak AT-5805 pada beberapa perangkat Android
- [ ] Pengujian menyeluruh dan rilis APK
