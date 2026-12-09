# GrabOx

Aplikasi Android (Kotlin & Jetpack Compose) untuk mengunduh **MP3** (`128–320 kbps`) dan **MP4** dari 8 platform publik lengkap dengan pemutar pratinjau langsung, pemangkas (*trim*) audio/video, pengatur *fade* & boost volume, ganti cover galeri, dan penyuntingan metadata ID3/MP4 langsung di perangkat.

## Fitur Utama

- **8 Platform Didukung**: YouTube (video, Shorts, Music), Instagram (Reels, Post `/p/`, `/tv/`, dan Carousel), TikTok (`@user/video`, `vm.tiktok.com`, `vt.tiktok.com`), X (`x.com`, `twitter.com`), Facebook (`facebook.com`, `fb.com`, `fb.watch`), Pinterest (`pinterest.*`, `pin.it`), Dailymotion (`dailymotion.com`, `dai.ly`), dan Twitch (`clips.twitch.tv`, `/videos`).
- **Studio Edit (`Edit MP3` & `Edit MP4`)**:
  - Pemutar pratinjau audio dan video langsung menggunakan **AndroidX Media3 (ExoPlayer + HLS)** tepat di area pratinjau.
  - Pemangkas (*trim*) audio berbasis *waveform* nyata dan *timeline* video dengan ekstraksi paralel cepat (`PagedHttpMediaDataSource`), pin *playhead* di bagian bawah, stepper `-` / `+`, serta tombol ikon **Ke Awal** dan **Putar Klip**.
  - Pengaturan **Fade In (Awal)** & **Fade Out (Akhir)** (`0–10 dtk`) serta penguatan **Volume Audio** `0%–200%` (hingga `+12.0 dB` menggunakan limiter 32-bit float agar suara tetap bersih tanpa distorsi).
  - Fitur **Ganti Cover** dari galeri perangkat (`Photo Picker`) untuk hasil MP3 maupun MP4.
  - Tombol **Selesai · Lanjut MP3/MP4** untuk menerapkan suntingan dan menggulir otomatis ke tombol unduhan.
- **Konversi & Metadata Lokal**: Ekstraksi audio MP3 (`128`, `192`, `256`, `320 kbps`) dan video MP4 berbagai resolusi melalui `yt-dlp` dan `FFmpeg` di perangkat, dilengkapi pengeditan **Nama Berkas** dan **Artis atau Kreator** ke tag ID3v2/MP4 serta `MediaStore` (`Music/GrabOx` dan `Movies/GrabOx`).
- **Riwayat, Tema & Navigasi**: Antrean unduhan latar depan (`DownloadForegroundService`), hapus satuan maupun **Hapus Semua** riwayat dengan animasi, *auto-scroll* cerdas ke pratinjau/unduhan, pembaruan otomatis engine `yt-dlp`, serta dukungan **Tema Terang** dan **Tema Gelap**.

## Alur Kerja & Tampilan Aplikasi

Berikut tampilan antarmuka **GrabOx** disusun sesuai alur penggunaan dari awal hingga akhir pada **Tema Terang** dan **Tema Gelap**.

### 1. Splash Screen

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154846_GrabOx.jpg" width="260" alt="Splash Screen Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155550_GrabOx.jpg" width="260" alt="Splash Screen Tema Gelap"/> |

### 2. Beranda Awal (Input Tautan & Riwayat Unduhan)

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154859_GrabOx.jpg" width="260" alt="Beranda Awal Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155543_GrabOx.jpg" width="260" alt="Beranda Awal Tema Gelap"/> |

### 3. Pratinjau & Pilihan Unduhan Audio MP3

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154934_GrabOx.jpg" width="260" alt="Opsi Audio MP3 Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155058_GrabOx.jpg" width="260" alt="Opsi Audio MP3 Tema Gelap"/> |

### 4. Pratinjau & Pilihan Unduhan Video MP4

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154938_GrabOx.jpg" width="260" alt="Opsi Video MP4 Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155101_GrabOx.jpg" width="260" alt="Opsi Video MP4 Tema Gelap"/> |

### 5. Pratinjau Pemutar Media3 (`Edit MP3` & `Edit MP4`)

| Preview Audio MP3 (Tema Gelap) | Preview Video MP4 (Tema Gelap) |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155709_GrabOx.jpg" width="260" alt="Preview Pemutar Audio MP3 Tema Gelap"/> | <img src="ScreenshotApp/Screenshot_20261209_155727_GrabOx.jpg" width="260" alt="Preview Pemutar Video MP4 Tema Gelap"/> |

### 6. Studio Edit MP3 (Pangkas Waveform, Fade, Volume & Cover)

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155003_GrabOx.jpg" width="260" alt="Edit MP3 Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155117_GrabOx.jpg" width="260" alt="Edit MP3 Tema Gelap"/> |

### 7. Studio Edit MP4 (Pangkas Timeline Video, Fade, Volume, Cover & Selesai)

| Tema Terang | Tema Gelap |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155006_GrabOx.jpg" width="260" alt="Edit MP4 Tema Terang"/> | <img src="ScreenshotApp/Screenshot_20261209_155119_GrabOx.jpg" width="260" alt="Edit MP4 Tema Gelap"/> |

## Cara Menggunakan

1. Salin tautan dari platform yang didukung (atau bagikan langsung lewat menu Share Android ke **GrabOx**).
2. Buka GrabOx, tekan **Tempel** lalu **Periksa** untuk memuat metadata dan pratinjau media.
3. Pilih tab **Audio MP3** (pilih bitrate `128–320 kbps`), **Video MP4** (pilih resolusi), atau masuk ke tab **Edit** untuk memilih **Edit MP3** / **Edit MP4**, memangkas klip, mengatur *fade* / volume, memutar pratinjau langsung, serta mengganti cover dari galeri.
4. Setelah selesai menyunting, tekan **Selesai · Lanjut MP3/MP4** untuk kembali otomatis ke opsi unduhan.
5. Sesuaikan **Nama Berkas** dan **Artis atau Kreator** bila perlu, lalu tekan **Unduh**. Hasil otomatis tersimpan di folder `Music/GrabOx` (MP3) atau `Movies/GrabOx` (MP4).

## Build Lokal

Proyek ini menggunakan Android Gradle Plugin `8.5.2`, Kotlin `2.0.0`, Media3 `1.4.1`, `youtubedl-android` `0.18.1`, `minSdk 26`, dan `targetSdk 34` (Java `17`/`21`). Pastikan Android SDK (`ANDROID_HOME` atau `local.properties`) sudah tersedia, lalu jalankan:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Untuk build `release` yang ditandatangani (APK per ABI: `arm64-v8a`, `armeabi-v7a`, `x86`), siapkan berkas `keystore.properties` lokal yang menunjuk ke berkas `.jks`, lalu jalankan:

```powershell
.\gradlew.bat assembleRelease
```
