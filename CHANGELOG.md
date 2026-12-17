# Changelog

Semua perubahan penting di KuotaKu dicatat di sini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id-ID/1.1.0/), versi mengikuti [SemVer](https://semver.org/lang/id/).

## [1.0.1] - 2026-12-17

Perbaikan widget. Bisa langsung di-install menimpa versi 1.0.0 (data dan widget tetap).

### Diperbaiki
- **Kartu SIM di widget muncul berlipat** (1 SIM tampil 4 kali, 2 SIM tampil 8 kali) di Android 12+. Launcher memasang ulang tampilan widget beberapa kali, dan kartu ikut ditambahkan lagi tanpa yang lama dibersihkan. Sekarang isi widget dikosongkan dulu sebelum diisi, termasuk baris kuota di widget 4×2.

## [1.0.0] - 2026-12-17

Rilis pertama.

### Fitur
- **Widget 4×2, 4×1, dan 2×2**, semuanya bisa di-resize. Tampil satu SIM atau dua SIM sekaligus.
- **Susunan widget bisa diatur per widget**: pilih SIM, pilih jenis kuota dan urutannya, jumlah baris, serta tampil/sembunyikan hitung mundur, tanggal habis, dan waktu update.
- **Hitung mundur masa aktif per detik** (`11h 21:45:12`) memakai `Chronometer` sistem, jadi aplikasi tidak bangun tiap detik. Angka hari diganti oleh satu alarm per hari.
- **Warna mengikuti wallpaper (Material You)** di Android 12+, terang/gelap otomatis. Ikon mendukung *themed icons* Android 13+.
- **Cek kuota lewat USSD per SIM** (`sendUssdRequest`), preset untuk Smartfren, Tri, Telkomsel, by.U, Indosat IM3, XL, AXIS, plus kode sendiri.
- **Mode menu (Aksesibilitas)** untuk USSD bertingkat. Smartfren `*995#` → `1` membaca sisa kuota 4G/5G di halaman kedua.
- **Tangkap SMS info kuota** dari operator (Tri) selama 3 menit setelah cek, plus memindai kotak masuk saat pertama dibuka.
- **Parser otomatis**: angka GB/MB, label kuota, "Sepuasnya/Unlimited", menit telepon, dan tanggal kedaluwarsa. Diuji dengan teks balasan asli Smartfren dan Tri.
- **Estimasi pemakaian** di sela cek: sisa kuota dikurangi data seluler yang terpakai di SIM data aktif. Bisa isi sisa kuota manual (berguna untuk Tri).
- **Layar Detail SIM** dengan semua jenis kuota, teks balasan asli yang bisa disalin, dan riwayat 20 cek terakhir.
- **Cek otomatis** tiap 1 / 3 / 6 jam atau manual saja (JobScheduler, tanpa service yang jalan terus).
- **Panduan whitelist ColorOS** dan tombol **setup otomatis untuk HP root** (izin, bebas optimasi baterai, Mode menu).

### Catatan
- Tri hanya mengirim nama paket dan masa aktif lewat SMS. Sisa kuota Tri tidak tersedia lewat USSD/SMS, jadi ditampilkan sebagai estimasi atau dari isian manual.
- Preset Telkomsel, by.U, Indosat, XL, dan AXIS belum diuji di kartu asli.
