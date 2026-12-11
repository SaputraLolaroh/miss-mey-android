# Instalasi Miss Mey Android melalui Terminal MacBook

Panduan ini disiapkan untuk MacBook Intel lama (termasuk macOS Catalina). Build APK dilakukan di GitHub Actions agar MacBook tidak perlu menjalankan Android Studio/Gradle versi baru. MacBook dipakai untuk mengunduh APK dan memasangnya ke Android melalui ADB.

> Catatan: APK debug terbaru sudah memuat modul admin utama dan dapat dibangun melalui GitHub Actions. Namun API mobile masih berada pada draft PR #25 di repository website; belum digabung, belum diterapkan ke database produksi, dan belum dirilis. Jangan gunakan APK untuk transaksi operasional sampai PR backend ditinjau, diuji pada staging, dan dirilis.

## A. Build APK di GitHub

1. Buka repository: https://github.com/SaputraLolaroh/miss-mey-android
2. Buka tab **Actions**.
3. Pilih workflow **Android Debug APK**.
4. Tunggu sampai status build hijau (success).
5. Buka hasil run terbaru, bagian **Artifacts**, lalu unduh `miss-mey-android-debug`.
6. Ekstrak ZIP di MacBook. Pastikan ada file `app-debug.apk`.

Workflow juga berjalan otomatis setiap ada push ke branch `main`.

## B. Siapkan ADB di MacBook

1. Unduh **Android SDK Platform-Tools for Mac** dari situs resmi Android Developers:
   https://developer.android.com/tools/releases/platform-tools
2. Ekstrak ZIP, misalnya ke folder `~/platform-tools`.
3. Buka Terminal dan jalankan:

```bash
cd ~/platform-tools
./adb version
```

Jika perintah menampilkan versi Android Debug Bridge, ADB siap dipakai.

## C. Aktifkan USB debugging di Android

1. Buka **Pengaturan > Tentang ponsel**.
2. Ketuk **Nomor bentukan / Build number** tujuh kali sampai opsi pengembang aktif. Nama menu bisa berbeda antar merek.
3. Buka **Opsi pengembang**, aktifkan **USB debugging**.
4. Sambungkan Android ke MacBook dengan kabel USB yang mendukung transfer data.
5. Saat muncul permintaan izin debugging, pilih **Izinkan** pada ponsel.

## D. Periksa koneksi dan pasang APK

Ganti path APK di perintah pertama sesuai lokasi file hasil ekstrak.

```bash
cd ~/platform-tools
./adb devices
./adb install -r ~/Downloads/app-debug.apk
```

Jika perangkat muncul sebagai `device`, pemasangan dapat dilanjutkan. Jika tertulis `unauthorized`, lihat layar ponsel dan setujui dialog USB debugging, lalu ulangi `./adb devices`.

Untuk memperbarui aplikasi tanpa menghapus data lokal, gunakan opsi `-r` seperti contoh di atas.

## E. Hubungkan melalui Wi-Fi (opsional)

Setelah koneksi USB berhasil dan perangkat sudah diotorisasi:

```bash
./adb tcpip 5555
./adb shell ip route
```

Cari alamat IP Android pada hasil perintah atau lihat detail jaringan Wi-Fi di Android. Kemudian:

```bash
./adb connect ALAMAT_IP_ANDROID:5555
./adb devices
```

Koneksi Wi-Fi ADB hanya untuk jaringan tepercaya. Setelah selesai, matikan mode TCP/IP dengan menyambungkan USB kembali dan menjalankan:

```bash
./adb usb
```

## F. Tes printer AT-5805

1. Nyalakan printer.
2. Pasangkan AT-5805 melalui pengaturan Bluetooth Android.
3. Buka Miss Mey Android, bagian **Lainnya**, pilih **Printer Bluetooth**.
4. Pilih printer yang sudah dipasangkan dan jalankan tes cetak.
5. Setelah transaksi POS berhasil, aplikasi menampilkan opsi **Cetak struk 58 mm**. Uji hasil cetak langsung; keberhasilan pengiriman Bluetooth belum menjamin hasil kertas sudah tepat.

Hasil tes perlu diperiksa langsung. Dukungan SPP/ESC-POS bergantung pada firmware printer.
## Troubleshooting singkat

- **Tidak ada perangkat:** coba kabel USB data lain dan port USB lain.
- **unauthorized:** setujui dialog debugging di Android.
- **APK tidak kompatibel:** periksa versi Android; aplikasi menetapkan minimum Android 8.0 (API 26).
- **INSTALL_FAILED_UPDATE_INCOMPATIBLE:** hapus versi lama hanya jika tidak ada data lokal penting; penghapusan aplikasi akan menghapus data lokal.
- **Printer tidak muncul:** pastikan Bluetooth aktif, printer sudah dipasangkan, dan izin Bluetooth diberikan.

## Keamanan

- Jangan mengaktifkan USB debugging di komputer umum.
- Jangan membagikan file APK debug untuk penggunaan publik.
- Jangan menaruh kata sandi, token, atau kredensial Neon di terminal history atau repository.
- APK debug bukan rilis Play Store. APK release bertanda tangan akan disiapkan terpisah setelah aplikasi dan integrasi backend lulus pengujian.
