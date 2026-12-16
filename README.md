<div align="center">

<img src="docs/logo.svg" width="96" alt="Logo KuotaKu">

# KuotaKu

**Widget monitor kuota internet super ringan untuk Android, semua operator, dual SIM**

Sisa kuota tiap SIM dan hitung mundur masa aktif langsung di layar beranda. Tanpa buka aplikasi operator yang berat.

[![Release](https://img.shields.io/github/v/release/Ryhandd/KuotaKu?style=for-the-badge&color=c4b5fd&labelColor=0b0f14)](https://github.com/Ryhandd/KuotaKu/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Ryhandd/KuotaKu/total?style=for-the-badge&color=c6ff4a&labelColor=0b0f14)](https://github.com/Ryhandd/KuotaKu/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/Ryhandd/KuotaKu/build.yml?style=for-the-badge&labelColor=0b0f14&label=build)](https://github.com/Ryhandd/KuotaKu/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white&labelColor=0b0f14)
![License](https://img.shields.io/badge/license-MIT-a9b5c1?style=for-the-badge&labelColor=0b0f14)

[**Download versi terbaru**](https://github.com/Ryhandd/KuotaKu/releases/latest) · [Changelog](CHANGELOG.md) · [Laporkan masalah](https://github.com/Ryhandd/KuotaKu/issues)

<br>

<img src="docs/widget-preview.svg" width="100%" alt="Pratinjau widget KuotaKu 4×2 dua SIM, mode terang dan gelap">

<sub>Ilustrasi desain. Warna asli mengikuti wallpaper HP kamu (Material You).</sub>

</div>

---

## Daftar isi

- [Fitur](#fitur)
- [Operator yang didukung](#operator-yang-didukung)
- [Instalasi](#instalasi)
- [Cara kerja](#cara-kerja)
- [Penggunaan](#penggunaan)
- [Agar tidak dimatikan sistem (ColorOS & lainnya)](#agar-tidak-dimatikan-sistem-coloros--lainnya)
- [Izin yang dipakai](#izin-yang-dipakai)
- [Hal yang perlu diketahui](#hal-yang-perlu-diketahui)
- [FAQ](#faq)
- [Struktur proyek](#struktur-proyek)
- [Build sendiri & membuat rilis](#build-sendiri--membuat-rilis)

## Fitur

| | Fitur | Keterangan |
|---|---|---|
| 📶 | **Kuota per jenis** | Kuota utama, harian, aplikasi/unlimited, telepon, masing-masing dengan progress bar tebal. Merah saat sisa < 10%. |
| ⏳ | **Hitung mundur realtime** | `11h 21:45:12` sampai masa aktif habis, plus tanggal & jam pastinya. Detiknya dijalankan sistem, bukan aplikasi. |
| 🧩 | **3 ukuran widget** | 4×2 (lengkap), 4×1 (ringkas), 2×2 (kecil). Semua bisa di-resize, satu SIM atau dua SIM sekaligus. |
| 🎛️ | **Susunan bisa diatur** | Per widget: pilih SIM, jenis kuota dan urutannya, jumlah baris, tampilkan/sembunyikan hitung mundur, tanggal, waktu update. |
| 🎨 | **Ikut tema HP** | Material You di Android 12+, terang/gelap otomatis, ikon ikut *themed icons* Android 13+. |
| 📟 | **USSD per SIM** | Preset operator besar + kode sendiri. Mode menu membaca USSD bertingkat (Smartfren `*995#` → `1`). |
| ✉️ | **Baca SMS operator** | Operator yang membalas lewat SMS (Tri) ikut terbaca otomatis. |
| 📉 | **Estimasi di sela cek** | Sisa kuota dikurangi pemakaian data seluler SIM aktif. Bisa isi sisa manual dari aplikasi operator. |
| 🔁 | **Cek otomatis** | Tiap 1 / 3 / 6 jam atau manual. Tombol segarkan langsung di widget. |
| 🪶 | **Super ringan** | Kotlin + View klasik, tanpa AndroidX, Compose, atau library pihak ketiga. Tidak ada service yang jalan terus, tidak ada internet. |
| #️⃣ | **Root opsional** | Satu tombol untuk memberi izin, membebaskan dari optimasi baterai, dan menyalakan Mode menu lewat `su`. |

## Operator yang didukung

| Operator | Kode | Langkah menu | Sumber info | Status |
|---|---|---|---|---|
| **Smartfren** | `*995#` | `1` | USSD 2 halaman: paket, masa aktif, sisa kuota 4G/5G | ✅ Diuji |
| **Tri** | `*123#` | – | SMS: paket + masa aktif (sisa kuota tidak dikirim Tri) | ✅ Diuji |
| Telkomsel | `*888#` | – | USSD / SMS | ⚠️ Belum diuji |
| by.U | `*123#` | – | USSD / SMS | ⚠️ Belum diuji |
| Indosat IM3 | `*123#` | – | USSD / SMS | ⚠️ Belum diuji |
| XL | `*808#` | – | USSD / SMS | ⚠️ Belum diuji |
| AXIS | `*123#` | – | USSD / SMS | ⚠️ Belum diuji |
| **Operator lain** | bebas | bebas | Parser otomatis | Mode kode sendiri |

Kode dan langkah menu bisa diubah di **Pengaturan → Kode USSD per SIM**. Kalau operatormu belum cocok, kirim teks balasan aslinya lewat [Issues](https://github.com/Ryhandd/KuotaKu/issues) (salin dari layar **Detail SIM**, sensor nomormu).

## Instalasi

1. Download `KuotaKu-vX.Y.Z.apk` dari [Releases](https://github.com/Ryhandd/KuotaKu/releases/latest).
2. Buka file APK, izinkan "Instal aplikasi tidak dikenal" kalau diminta.
3. Buka KuotaKu → **Beri izin** (Telepon & SMS).
4. Kalau pakai Smartfren atau operator dengan menu bertingkat: aktifkan **Mode menu** di Aksesibilitas.
5. Tahan layar beranda → **Widget** → **KuotaKu** → pilih ukuran → atur susunannya → **Simpan widget**.

> APK ditandatangani dengan kunci rilis yang sama di setiap versi, jadi update bisa langsung di-install menimpa versi lama. Cek integritas file dengan `KuotaKu-vX.Y.Z.apk.sha256` di halaman rilis.

## Cara kerja

```mermaid
flowchart LR
    A[Tombol segarkan /<br/>jadwal tiap N jam] --> B{Kode punya<br/>langkah menu?}
    B -- tidak --> C[sendUssdRequest<br/>tanpa dialog]
    B -- ya, dipicu pengguna<br/>+ Mode menu aktif --> D[Dial USSD<br/>Aksesibilitas balas menu]
    C --> E[Parser]
    D --> E
    F[SMS operator<br/>3 menit setelah cek] --> E
    E --> G[(SharedPreferences)]
    G --> H[Widget + layar aplikasi]
    I[Penghitung data seluler] --> G
```

**Parser** tidak terikat satu operator. Ia membuang baris menu (`1.Next`, `0.Buy Package`, daftar promo), menggabungkan semua halaman, lalu mengenali:

- ukuran data (`15GB`, `750 MB`, `0.00` setelah label kuota),
- kata tanpa batas (`Sepuasnya`, `Unlimited`),
- menit dan SMS,
- tanggal kedaluwarsa (`19/12/2026 23:59:59`, `02/09/2027`, `28 Des 2026 pk 23:59`).

**Hitung mundur** memakai `Chronometer` di `RemoteViews` dengan `setChronometerCountDown(true)`. Sistem yang menggerakkan detiknya; aplikasi cukup bangun sekali per hari (alarm non-wakeup) untuk menurunkan angka hari.

**Estimasi pemakaian** membaca penghitung `TrafficStats` tiap kali widget, aplikasi, atau jadwal berjalan, lalu membebankan selisihnya ke SIM data yang aktif. Kalau HP restart dan izin Usage Access diberikan, celahnya diisi dari `NetworkStatsManager`.

## Penggunaan

| Layar | Isi |
|---|---|
| **Beranda** | Kartu per SIM (gaya sama dengan widget). Tarik ke bawah untuk cek semua SIM. |
| **Detail SIM** | Semua jenis kuota, sisa masa aktif per detik, teks balasan asli (bisa disalin), riwayat cek, isi sisa manual. |
| **Pengaturan** | Operator & kode USSD per SIM, interval cek, status izin, panduan ColorOS, atur widget, setup root. |
| **Atur widget** | Muncul saat menambah widget, atau lewat Pengaturan → Widget / tahan widget → Atur ulang (Android 12+). Ada pratinjau langsung. |

### Interval cek otomatis

| Pilihan | Keterangan |
|---|---|
| Tiap 1 jam (default) | Paling segar. Tetap ringan karena USSD tanpa dialog dan JobScheduler sistem. |
| Tiap 3 / 6 jam | Lebih hemat. |
| Manual saja | Hanya saat kamu menekan segarkan. |

Cek otomatis berjalan tanpa dialog, jadi untuk Smartfren hanya halaman pertama (paket & masa aktif) yang diperbarui. Sisa kuota halaman kedua diperbarui saat kamu menekan segarkan.

## Agar tidak dimatikan sistem (ColorOS & lainnya)

ColorOS, MIUI/HyperOS, dan sejenisnya agresif mematikan aplikasi di latar. Langkah untuk **ColorOS**:

1. **Pengaturan → Aplikasi → Manajemen aplikasi → KuotaKu → Penggunaan baterai**: nyalakan *Izinkan aktivitas latar belakang*, *Izinkan mulai otomatis*, *Izinkan dimulai oleh aplikasi lain*.
2. **Pengaturan → Baterai → Pengaturan lainnya → Optimalkan penggunaan baterai → KuotaKu → Jangan optimalkan.**
3. Buka layar aplikasi terbaru, tahan kartu KuotaKu → **Kunci**.
4. **Pengaturan → Pengaturan tambahan → Aksesibilitas → Aplikasi yang diunduh → KuotaKu** → aktifkan Mode menu.

**HP root (Magisk / KernelSU / APatch):** cukup buka **Pengaturan → Atur semua otomatis (root)**. KuotaKu akan menjalankan:

```sh
pm grant com.ryhandd.kuotaku android.permission.{CALL_PHONE,READ_PHONE_STATE,READ_PHONE_NUMBERS,RECEIVE_SMS,READ_SMS}
appops set com.ryhandd.kuotaku GET_USAGE_STATS allow
cmd appops set com.ryhandd.kuotaku RUN_ANY_IN_BACKGROUND allow
dumpsys deviceidle whitelist +com.ryhandd.kuotaku
settings put secure enabled_accessibility_services <daftar lama>:com.ryhandd.kuotaku/...UssdA11yService
```

## Izin yang dipakai

| Izin | Untuk apa |
|---|---|
| `CALL_PHONE` | Mengirim kode USSD ke SIM tertentu |
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Membaca daftar SIM, nama operator, dan nomor (untuk tampilan tersamar `0896••••1234`) |
| `RECEIVE_SMS`, `READ_SMS` | Membaca SMS info kuota dari operator |
| Aksesibilitas *(opsional)* | Mode menu: membaca dialog USSD yang dibuka KuotaKu dan membalas angka menu. Aktif maksimal 45 detik setelah cek dimulai. |
| Usage Access *(opsional)* | Mengisi celah estimasi pemakaian setelah HP restart |
| `SCHEDULE_EXACT_ALARM` *(opsional)* | Angka hari pada hitung mundur berganti tepat waktu |
| `RECEIVE_BOOT_COMPLETED` | Menjadwalkan ulang cek setelah HP menyala |

KuotaKu **tidak meminta izin Internet**. Semua data tersimpan di HP.

## Hal yang perlu diketahui

- **Tri tidak mengirim sisa kuota** lewat USSD maupun SMS, hanya nama paket dan masa aktif. Untuk Tri, isi sisa kuota dari aplikasi bima+ lewat **Detail SIM → Atur sisa manual**. KuotaKu lalu menguranginya sesuai pemakaian data.
- **Estimasi pemakaian** dibebankan ke SIM yang sedang jadi SIM data. Pemakaian kuota khusus (mis. kuota lokal, WhatsApp) ikut terhitung, jadi angka bertanda `≈` adalah perkiraan.
- **Mode menu** memakai dialog USSD bawaan sistem. Dialog akan muncul sebentar saat cek dipicu manual.
- **Beberapa ROM** memblokir `sendUssdRequest` untuk jaringan VoLTE-only. Kalau USSD tidak merespons, aktifkan Mode menu supaya KuotaKu memakai dial biasa.

## FAQ

**Widget menampilkan "Ketuk tombol segarkan untuk cek kuota".**
Belum ada data. Tekan ikon segarkan di header widget atau tarik layar beranda KuotaKu.

**Hitung mundur sempat menampilkan angka negatif.**
Alarm pergantian hari terlambat (biasanya karena optimasi baterai). Beri izin *Alarm tepat waktu* dan bebaskan KuotaKu dari optimasi baterai.

**Banner "Aktifkan Mode menu" muncul lagi.**
ColorOS mematikan layanan Aksesibilitas setelah aplikasi dibersihkan. Kunci KuotaKu di layar aplikasi terbaru, atau pakai tombol setup root.

**Operator saya tidak terbaca dengan benar.**
Buka **Detail SIM**, salin teks balasan asli, lalu buat [issue](https://github.com/Ryhandd/KuotaKu/issues/new) berisi teks itu (sensor nomormu). Parser akan ditambah unit test berdasarkan teks asli.

## Struktur proyek

```
app/src/main/java/com/ryhandd/kuotaku/
├── core/
│   ├── QuotaParser.kt   # parser USSD/SMS generik (tanpa kelas Android, diuji di JVM)
│   ├── Model.kt         # QuotaItem, Kind, format ukuran
│   ├── Provider.kt      # preset kode per operator
│   ├── Store.kt         # SharedPreferences + JSON, gabung hasil cek
│   ├── Sims.kt          # daftar SIM, nomor tersamar
│   ├── Usage.kt         # estimasi pemakaian data
│   ├── Root.kt          # setup sekali klik via su
│   └── Fmt.kt           # format hitung mundur & tanggal
├── ussd/
│   ├── UssdRunner.kt     # sendUssdRequest / dial + Mode menu
│   └── UssdA11yService.kt
├── sms/SmsReceiver.kt   # tangkap SMS operator + pindai kotak masuk
├── widget/              # renderer responsif, 3 provider, alarm harian
├── job/RefreshJob.kt    # cek berkala (JobScheduler)
└── ui/                  # Beranda, Detail, Pengaturan, Atur widget
app/src/test/.../QuotaParserTest.kt   # tes dengan teks balasan asli
```

## Build sendiri & membuat rilis

Butuh JDK 17 dan Android SDK 36.

```sh
./gradlew :app:testReleaseUnitTest   # tes parser
./gradlew :app:assembleRelease       # APK di app/build/outputs/apk/release/
```

Tanpa `keystore.properties`, build release ditandatangani dengan kunci debug.

Rilis dibuat otomatis oleh [GitHub Actions](.github/workflows/build.yml):

1. Tambah catatan versi di [`CHANGELOG.md`](CHANGELOG.md) dengan judul `## [X.Y.Z] - YYYY-MM-DD`.
2. `git tag vX.Y.Z && git push origin vX.Y.Z`
3. Workflow menjalankan tes, build APK bertanda tangan, lalu menerbitkan rilis berisi APK + checksum SHA-256 dengan catatan dari CHANGELOG.

Secret yang dipakai workflow: `KUOTAKU_KEYSTORE_B64`, `KUOTAKU_KEYSTORE_PASSWORD`, `KUOTAKU_KEY_ALIAS`, `KUOTAKU_KEY_PASSWORD`.

## Lisensi

[MIT](LICENSE) © 2026 Ryhandd
