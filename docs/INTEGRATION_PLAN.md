# Rencana Integrasi Penuh Miss Mey Android

## Aturan utama
- Repository Android dan website dipisahkan.
- Website `miss-mey-bms` tetap menjadi backend utama dan sumber data.
- Neon hanya diakses backend website, tidak langsung dari APK.
- Website mempertahankan cookie session yang sudah berjalan.
- API mobile ditambahkan di namespace terpisah `/api/mobile/v1/**` dan memakai autentikasi native yang dapat dicabut.
- Semua operasi sensitif melewati pemeriksaan peran, validasi, transaksi database, idempotensi, dan audit di server.
- Jangan mengubah perilaku website yang sudah berjalan hanya demi menyederhanakan aplikasi Android.

## Pemetaan fitur website ke Android
| Modul website | Modul Android yang direncanakan |
|---|---|
| Ringkasan | Dashboard penjualan, antrean, stok, produksi, dan indikator usaha |
| Operasional | Pengaturan hari buka, jam layanan, dan operasional |
| Kasir POS | Keranjang, pembayaran, sesi kas, rekonsiliasi, dan struk |
| Integrasi POS | Impor CSV, riwayat impor, dan deduplikasi transaksi |
| Pesanan | Daftar pesanan, detail, verifikasi transfer, status, dan antrean |
| Riwayat penjualan | Penjualan, pembayaran, detail item, refund, dan cetak ulang |
| Produksi | Kloter 1 dan 2, rencana, hasil, transfer, waste, dan stok siap jual |
| Resep & HPP | Bahan, satuan, resep berversi, batch, tenaga kerja, overhead, dan HPP |
| Persediaan | Pemasok, pembelian, stok opname, dan buku pergerakan |
| Menu harian | Produk, variasi, ketersediaan, kuantitas, dan publikasi menu |
| Pemasaran | Kanal penjualan, kampanye, dan atribusi |
| Keuangan | Pengeluaran, modal, laporan laba, rekonsiliasi, dan pembalikan |
| Notifikasi | Notifikasi sesuai peran, status pesanan, dan aktivitas penting |
| Audit | Jejak aktivitas dan alasan tindakan sensitif |

## Temuan audit backend
Lihat `docs/BACKEND_AUDIT.md`. Temuan penting: autentikasi website saat ini berbasis cookie 8 jam; belum ditemukan bearer token native; sejumlah halaman admin membaca SQL langsung di server sehingga endpoint baca mobile masih perlu dibuat. README website menyebut 42 migrasi, sedangkan repository saat audit sudah memuat file migrasi sampai nomor 0064.

## Tahapan implementasi
1. Selesaikan audit seluruh route handler, halaman baca, aturan peran, dan fungsi SQL.
2. Rancang dan implementasikan sesi mobile terpisah, dapat dicabut, dan tidak mengubah sesi cookie website.
3. Buat endpoint baca dashboard dan pesanan terlebih dahulu.
4. Implementasikan pesanan, antrean, verifikasi pembayaran, dan status dengan transaksi/idempotensi.
5. Implementasikan POS, sesi kas, dan riwayat penjualan.
6. Implementasikan produksi, kloter 1/2, persediaan, pembelian, resep, dan HPP.
7. Implementasikan menu harian, operasional, pemasaran, keuangan, dan laporan.
8. Implementasikan notifikasi, audit, sinkronisasi, serta pemulihan sesi.
9. Lengkapi printer ESC/POS, uji AT-5805 pada beberapa Android, uji regresi website, lalu rilis APK.

## Prinsip autentikasi mobile
- Jangan memakai password sebagai token atau menyimpan password setelah login.
- Token sesi native harus acak kuat; server hanya menyimpan hash token.
- Sediakan masa berlaku, logout/pencabutan per perangkat, dan pemeriksaan status akun/peran terbaru.
- Simpan token di Android Keystore/penyimpanan terenkripsi.
- Semua endpoint mobile memerlukan HTTPS dan respons `Cache-Control: no-store` untuk data privat.
- Jangan pernah memasukkan DATABASE_URL, SESSION_SECRET, OWNER_SETUP_TOKEN, atau VAPID_PRIVATE_KEY ke APK.

## Kriteria penerimaan
- Data website dan Android konsisten karena memakai backend/database yang sama.
- Aturan harga, stok, antrean, kloter 1/2, pembayaran, dan HPP identik.
- Setiap role hanya melihat dan menjalankan modul yang diizinkan.
- Operasi transaksi aman terhadap klik ganda dan retry jaringan.
- Website tetap lulus lint, TypeScript, build, dan uji regresi.
- Struk thermal diuji pada AT-5805 serta printer ESC/POS SPP lain.
- Tidak mengklaim APK siap sebelum build dan pengujian perangkat berhasil.
