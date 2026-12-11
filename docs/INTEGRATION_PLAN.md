# Rencana Integrasi Penuh Miss Mey Android

## Aturan utama

- Repository Android dan website dipisahkan.
- Website `miss-mey-bms` tetap menjadi backend utama.
- Neon hanya diakses oleh backend website, tidak langsung dari APK.
- Semua operasi sensitif harus melewati autentikasi, pemeriksaan peran, validasi, transaksi database, dan audit di server.
- Jangan mengubah perilaku website yang sudah berjalan hanya demi menyederhanakan aplikasi Android.
- Endpoint mobile ditambahkan secara kompatibel dan diuji terhadap website sebelum dipakai aplikasi.

## Pemetaan fitur website ke Android

| Modul website | Modul Android yang direncanakan |
|---|---|
| Ringkasan | Dashboard penjualan, antrean, stok, produksi, dan indikator usaha |
| Operasional | Pengaturan hari buka, jam layanan, dan operasional |
| Kasir POS | Keranjang, pembayaran, diskon yang diizinkan, sesi kas, dan struk |
| Integrasi POS | Impor CSV, riwayat impor, dan deduplikasi transaksi |
| Pesanan | Daftar pesanan, detail, verifikasi transfer, status, dan antrean |
| Riwayat penjualan | Penjualan, pembayaran, detail item, refund, dan cetak ulang |
| Produksi | Kloter, rencana, hasil, transfer, waste, dan stok siap jual |
| Resep & HPP | Bahan, satuan, resep berversi, batch, tenaga kerja, overhead, dan HPP |
| Persediaan | Pemasok, pembelian, stok opname, dan buku pergerakan |
| Menu harian | Produk, variasi, ketersediaan, kuantitas, dan publikasi menu |
| Pemasaran | Kanal penjualan, kampanye, dan atribusi |
| Keuangan | Pengeluaran, modal, laporan laba, rekonsiliasi, dan pembalikan |
| Notifikasi | Notifikasi sesuai peran, status pesanan, dan aktivitas penting |
| Audit | Jejak aktivitas dan alasan tindakan sensitif |

## Tahapan implementasi

1. Audit seluruh halaman, server actions, validasi, dan skema database pada repository website.
2. Definisikan kontrak API mobile berdasarkan operasi server yang sudah ada. Hindari membuat endpoint duplikat yang melewati aturan bisnis.
3. Implementasikan autentikasi mobile dan manajemen sesi yang dapat dicabut.
4. Implementasikan dashboard dan data baca terlebih dahulu.
5. Implementasikan pesanan, antrean, dan pembayaran dengan transaksi/idempotensi.
6. Implementasikan POS dan riwayat penjualan.
7. Implementasikan produksi, persediaan, resep, dan HPP.
8. Implementasikan menu harian, operasional, pemasaran, dan keuangan.
9. Implementasikan notifikasi, audit, dan sinkronisasi.
10. Lengkapi printer ESC/POS, uji perangkat, uji regresi, dan rilis APK.

## Kontrak API yang harus dipastikan

- Base URL produksi website dan versi API.
- Login, logout, refresh/revalidasi sesi, serta peran pengguna.
- Format error dan validasi.
- Pagination, filter, dan rentang tanggal.
- Idempotency key untuk pembayaran, penjualan, impor, refund, dan operasi stok.
- Batasan akses tiap peran.
- Format notifikasi dan strategi sinkronisasi.
- Strategi kompatibilitas agar perubahan API tidak memutus website.

## Kriteria penerimaan

- Data yang dibuat di website terlihat konsisten di Android, dan sebaliknya.
- Aturan harga, stok, antrean, kloter, pembayaran, dan HPP identik dengan backend website.
- Tidak ada akses langsung APK ke Neon atau rahasia server.
- Tindakan sensitif tercatat di audit trail.
- Operasi transaksi aman dari klik ganda dan retry jaringan.
- Website tetap lulus pemeriksaan dan tidak mengalami regresi.
- Struk thermal diuji pada AT-5805 dan printer ESC/POS SPP lain.
