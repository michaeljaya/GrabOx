# GrabOx

Aplikasi Android (Kotlin & Jetpack Compose) untuk mengunduh **MP3** (`128–320 kbps`) dan **MP4** dari 8 platform publik lengkap dengan pemangkas (*trim*), pengatur *fade* & volume, ganti cover galeri, dan penyuntingan metadata ID3/MP4 langsung di perangkat.

## Fitur Utama

- **8 Platform Didukung**: YouTube (video, Shorts, Music), Instagram (Reels, Post `/p/`, `/tv/`, dan Carousel), TikTok (`@user/video`, `vm.tiktok.com`, `vt.tiktok.com`), X (`x.com` dan `twitter.com`), Facebook (`facebook.com`, `fb.watch`), Pinterest (`pinterest.*`, `pin.it`), Dailymotion (`dailymotion.com`, `dai.ly`), dan Twitch (`clips.twitch.tv`, `/videos`).
- **Section Edit (`Edit MP3` & `Edit MP4`)**:
  - Preview pemutar audio dan video langsung menggunakan **AndroidX Media3 (ExoPlayer + HLS)** pada area pratinjau.
  - Pemangkas (*trim*) klip audio berbasis *waveform* dan video dengan tombol stepper presisi (`-` / `+`), tombol ikon **Ke Awal**, dan **Putar Klip** (otomatis menggulir ke pemutar preview saat diputar).
  - Pengaturan **Fade In (Awal)** & **Fade Out (Akhir)** bertahap bilangan bulat `0–10 dtk` serta **Volume Audio** `0%–200%` (dengan limiter 32-bit float agar tetap lantang tanpa memotong kualitas suara).
  - Fitur **Ganti Cover** dari galeri perangkat (`Photo Picker`) untuk berkas MP3 maupun MP4.
  - Tombol **Selesai · Lanjut MP3/MP4** yang langsung beralih dan menggulir kembali ke opsi unduhan.
- **Konversi & Metadata Lokal**: Ekstraksi audio MP3 (`128`, `192`, `256`, `320 kbps`) dan video MP4 berbagai resolusi melalui `yt-dlp` (`0.18.1`) dan `FFmpeg` langsung di perangkat, disertai penyuntingan **Nama Berkas** dan **Artis atau Kreator** ke tag ID3v2/MP4 serta `MediaStore` (`Music/GrabOx` dan `Movies/GrabOx`).
- **Riwayat & Stabilitas Antarmuka**: Antrean latar depan (`DownloadForegroundService`), animasi hapus satuan maupun aksi teks **Hapus Semua** riwayat unduhan, pembaruan otomatis engine `yt-dlp`, logo kotak 3D, serta mode terang dan mode gelap.

## Cara Menggunakan

1. Salin tautan dari platform yang didukung (atau bagikan langsung lewat menu Share ke **GrabOx**).
2. Buka GrabOx, tekan **Tempel** lalu **Periksa** untuk memuat metadata serta pratinjau media.
3. Pilih mode **Audio MP3** (pilih bitrate), **Video MP4** (pilih resolusi), atau masuk ke section **Edit** untuk memangkas klip, mengatur *fade* / volume, dan mengganti cover.
4. Jika mengedit di section **Edit**, tekan **Selesai · Lanjut MP3/MP4** saat selesai.
5. Sesuaikan **Nama Berkas** dan **Artis atau Kreator** bila diperlukan, lalu tekan tombol **Unduh**. Hasil otomatis tersimpan di folder `Music/GrabOx` (MP3) atau `Movies/GrabOx` (MP4).

## Ringkasan Perubahan (`v2.0.0` – `v2.1.1`)

- **`v2.1.1`**:
  - Menghapus auto-scroll saat memilih opsi **Edit MP3** / **Edit MP4**, namun tetap mempertahankan auto-scroll ke atas saat menekan **Putar Klip** dan auto-scroll kembali ke tampilan awal unduhan saat menekan **Selesai**.
  - Mengembalikan slider **Fade In/Out** (`14.dp`) dan **Volume** (`18.dp`) ke lebar penuh yang ramping, mengubah angka Fade ke bilangan bulat `0–10 dtk` tanpa desimal/koma, dan menyamakan animasi gulir angkanya dengan slider Volume.
  - Menghapus label `HTTPS` dari kolom input dan panduan tautan, menyederhanakan tampilan estimasi menjadi `Sisa ±... detik (...d)` tanpa awalan teks `Estimasi`, menghapus dukungan Bilibili, serta membersihkan impor tidak terpakai.
- **`v2.1.0`**:
  - Menambahkan dukungan tautan **X**, **Facebook**, **Pinterest**, **Dailymotion**, dan **Twitch** beserta pembaruan teks info dan validasinya.
  - Mengubah kontrol **Ke Awal** dan **Putar Klip** menjadi tombol ikon berwarna tema biru tanpa outline/fill teks, serta menyederhanakan **Hapus Semua** riwayat menjadi tombol teks bersih.
  - Menambahkan proteksi gestur agar scroll halaman vertikal tidak memicu slider secara tidak sengaja dan menambahkan estimasi progres saat **Periksa**.
- **`v2.0.1` – `v2.0.2`**:
  - Mengganti logo aplikasi dengan ikon kotak 3D (`ic_box_logo`), merapikan tampilan kartu panduan tautan tidak dikenali, menambah tombol **Ganti Cover** galeri di pratinjau dan panel edit, serta menyelaraskan kontras tema terang/gelap.
  - Memperbaiki animasi transisi target **Edit MP3/MP4**, bentuk klik tombol ikon bulat, stabilitas teks kursor pada edit nama berkas, kedipan angka pada batas stepper `-` / `+`, dan menambahkan animasi hapus satuan serta **Hapus Semua** riwayat unduhan.
- **`v2.0.0`**:
  - Merilis section **Edit** terpadu (`Edit MP3` & `Edit MP4`) lengkap dengan pemutar preview Media3 ExoPlayer, trimmer audio *waveform* & klip video, pengaturan **Fade In/Out**, penguatan volume hingga **200%**, dan alur **Selesai · Lanjut** otomatis.

## Build Lokal

Proyek ini menggunakan Android Gradle Plugin `8.5.2`, Kotlin `2.0.0`, Media3 `1.4.1`, `youtubedl-android` `0.18.1`, `minSdk 26`, dan `targetSdk 34` (Java `17`/`21`). Pastikan Android SDK (`ANDROID_HOME` / `local.properties`) sudah tersedia, lalu jalankan:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Untuk build `release` yang ditandatangani (APK per ABI: `arm64-v8a`, `armeabi-v7a`, `x86`), siapkan berkas `keystore.properties` (tidak ikut di-commit) yang menunjuk ke berkas `.jks` lokal, lalu jalankan:

```powershell
.\gradlew.bat assembleRelease
```
