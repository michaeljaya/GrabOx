# GrabOx

Android app (Kotlin & Jetpack Compose) for downloading **MP3** (`128–320 kbps`) and **MP4** from 8 public platforms, complete with a live preview player, audio/video trimmer, fade & volume boost controls, gallery cover replacement, and on-device ID3/MP4 metadata editing.

## Key Features

- **8 Supported Platforms**: YouTube (videos, Shorts, Music), Instagram (Reels, `/p/` posts, `/tv/`, and Carousels), TikTok (`@user/video`, `vm.tiktok.com`, `vt.tiktok.com`), X (`x.com`, `twitter.com`), Facebook (`facebook.com`, `fb.com`, `fb.watch`), Pinterest (`pinterest.*`, `pin.it`), Dailymotion (`dailymotion.com`, `dai.ly`), and Twitch (`clips.twitch.tv`, `/videos`).
- **Edit Studio (`Edit MP3` & `Edit MP4`)**:
  - Live audio and video preview player powered by **AndroidX Media3 (ExoPlayer + HLS)** directly inside the preview area.
  - Real waveform-based audio trimmer and video timeline with fast parallel extraction (`PagedHttpMediaDataSource`), bottom playhead pin, `-` / `+` steppers, as well as **To Start** and **Play Clip** icon buttons.
  - **Fade In (Start)** & **Fade Out (End)** settings (`0–10s`) and **Audio Volume** boost `0%–200%` (up to `+12.0 dB` using a 32-bit float limiter to keep sound clean without distortion).
  - **Change Cover** option from the device gallery (`Photo Picker`) for both MP3 and MP4 outputs.
  - **Done · Continue MP3/MP4** button to apply edits and automatically scroll to download options.
- **Local Conversion & Metadata**: Extraction of MP3 audio (`128`, `192`, `256`, `320 kbps`) and multi-resolution MP4 video using on-device `yt-dlp` and `FFmpeg`, with **File Name** and **Artist or Creator** editing embedded into ID3v2/MP4 tags and `MediaStore` (`Music/GrabOx` and `Movies/GrabOx`).
- **History, Themes & Navigation**: Foreground download queue (`DownloadForegroundService`), single-item removal and animated **Clear All** history, smart *auto-scroll* to preview/downloads, automatic `yt-dlp` engine updates, plus **Light Theme** and **Dark Theme** support.

## App Screenshots

Below is the **GrabOx** interface in **Light Theme** and **Dark Theme**.

### 1. Splash Screen

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154846_GrabOx.jpg" width="260" alt="Splash Screen Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155550_GrabOx.jpg" width="260" alt="Splash Screen Dark Theme"/> |

### 2. Home Screen (Link Input & Download History)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154859_GrabOx.jpg" width="260" alt="Home Screen Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155543_GrabOx.jpg" width="260" alt="Home Screen Dark Theme"/> |

### 3. Preview & Audio MP3 Download Options

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154934_GrabOx.jpg" width="260" alt="Audio MP3 Options Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155058_GrabOx.jpg" width="260" alt="Audio MP3 Options Dark Theme"/> |

### 4. Preview & Video MP4 Download Options

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154938_GrabOx.jpg" width="260" alt="Video MP4 Options Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155101_GrabOx.jpg" width="260" alt="Video MP4 Options Dark Theme"/> |

### 5. Media3 Player Preview (`Edit MP3` & `Edit MP4`)

| MP3 Audio Preview (Dark Theme) | MP4 Video Preview (Dark Theme) |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155709_GrabOx.jpg" width="260" alt="MP3 Audio Player Preview Dark Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155727_GrabOx.jpg" width="260" alt="MP4 Video Player Preview Dark Theme"/> |

### 6. MP3 Edit Studio (Waveform Trim, Fade, Volume & Cover)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155003_GrabOx.jpg" width="260" alt="Edit MP3 Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155117_GrabOx.jpg" width="260" alt="Edit MP3 Dark Theme"/> |

### 7. MP4 Edit Studio (Video Timeline Trim, Fade, Volume, Cover & Done)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155006_GrabOx.jpg" width="260" alt="Edit MP4 Light Theme"/> | <img src="ScreenshotApp/Screenshot_20261209_155119_GrabOx.jpg" width="260" alt="Edit MP4 Dark Theme"/> |

## How to Use

1. Copy a link from a supported platform (or share it directly to **GrabOx** via Android's Share menu).
2. Open GrabOx, tap **Paste** then **Check** to load metadata and media preview.
3. Choose the **Audio MP3** tab (select bitrate `128–320 kbps`), **Video MP4** (select resolution), or open the **Edit** tab to pick **Edit MP3** / **Edit MP4**, trim the clip, adjust fade / volume, play live preview, and replace the cover from your gallery.
4. After finishing your edits, tap **Done · Continue MP3/MP4** to return automatically to download options.
5. Adjust **File Name** and **Artist or Creator** if needed, then tap **Download**. Outputs are saved automatically to `Music/GrabOx` (MP3) or `Movies/GrabOx` (MP4).

## Local Build

This project uses Android Gradle Plugin `8.5.2`, Kotlin `2.0.0`, Media3 `1.4.1`, `youtubedl-android` `0.18.1`, `minSdk 26`, and `targetSdk 34` (Java `17`/`21`). Make sure the Android SDK (`ANDROID_HOME` or `local.properties`) is configured, then run:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

For a signed `release` build (per-ABI APKs: `arm64-v8a`, `armeabi-v7a`, `x86`), prepare a local `keystore.properties` file pointing to your `.jks` keystore, then run:

```powershell
.\gradlew.bat assembleRelease
```
