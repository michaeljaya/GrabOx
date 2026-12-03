# GrabOx

Android app (Kotlin & Compose) to download MP3 (128-320 kbps) and MP4 from YouTube, Instagram, and TikTok with custom filename and artist metadata.

## Fitur Utama

- Mendukung tautan publik YouTube (termasuk Shorts dan Music), Instagram (Reels, Post `/p/`, `/tv/`), dan TikTok (`@user/video`, `vm.tiktok.com`, `vt.tiktok.com`).
- Ekstraksi audio MP3 CBR (`128`, `192`, `256`, `320 kbps`) melalui `yt-dlp` dan `FFmpeg` langsung di perangkat.
- Unduhan video MP4 dengan pemilihan resolusi yang tersedia pada sumber.
- Pengeditan nama berkas dan nama artis/kreator sebelum mengunduh, disematkan ke tag ID3v2/MP4 dan MediaStore Android.
- Pembaruan otomatis engine `yt-dlp` kanal `STABLE` di latar belakang.
- Antarmuka Jetpack Compose dengan tema bawaan terang dan opsi mode gelap.

## Cara Menggunakan

1. Salin tautan video dari YouTube, Instagram, atau TikTok (atau bagikan langsung lewat menu Share ke **GrabOx**).
2. Buka GrabOx, tekan **Tempel** lalu tekan **Periksa** untuk memuat pratinjau media.
3. Pilih mode **Audio MP3** (bitrate `128`, `192`, `256`, atau `320 kbps`) atau **Video MP4** (resolusi video yang tersedia).
4. Sesuaikan **Nama Berkas** dan **Artis atau Kreator** bila diperlukan.
5. Tekan tombol **Unduh**. Status progres tampil di kartu **Unduhan**, dan hasil otomatis tersimpan di folder `Music/GrabOx` (MP3) atau `Movies/GrabOx` (MP4).

## Build Lokal

Proyek ini menggunakan Android Gradle Plugin `8.5.2`, Kotlin `2.0.0`, dan Java `17`/`21`. Pastikan `ANDROID_HOME` (Android SDK) terpasang di perangkat, lalu jalankan:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Untuk build `release` yang ditandatangani, siapkan berkas `keystore.properties` (tidak ikut di-commit) yang menunjuk ke berkas `.jks` lokal, lalu jalankan:

```powershell
.\gradlew.bat assembleRelease
```
