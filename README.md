<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/grabox-hero-dark.png" />
  <source media="(prefers-color-scheme: light)" srcset="assets/grabox-hero-light.png" />
  <img src="assets/grabox-hero-light.png" alt="GrabOx" width="320" />
</picture>

<h3>On-Device Video &amp; Audio Downloader &amp; Edit Studio for Android</h3>

<p>
  <a href="#install">Install</a> ·
  <a href="#features">Features</a> ·
  <a href="#supported-platforms">Platforms</a> ·
  <a href="#edit-studio">Edit Studio</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#how-to-use">How to Use</a> ·
  <a href="#local-build">Build</a> ·
  <a href="SECURITY.md">Security</a>
</p>

<p>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin 2.2.10" /></a>
  <a href="https://github.com/michaeljaya/GrabOx/releases"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--34)-1D78F2?style=flat&logo=android&logoColor=white" alt="Android 8.0+ (API 26-34)" /></a>
  <a href="https://developer.android.com/media/media3"><img src="https://img.shields.io/badge/Media3-1.11.1-0F6AE0?style=flat" alt="Media3 1.11.1" /></a>
  <a href="https://ffmpeg.org/"><img src="https://img.shields.io/badge/FFmpeg-local-16A34A?style=flat&logo=ffmpeg&logoColor=white" alt="FFmpeg local" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-CA8A04?style=flat" alt="License GPL-3.0" /></a>
</p>

</div>

**GrabOx** is an Android app (Kotlin & Jetpack Compose) for downloading **MP3** (`128–320 kbps`) and **MP4** from 8 public platforms, complete with a live Media3 preview player, audio/video trimmer, fade curves and volume boost, gallery cover replacement, and on-device ID3v2/MP4 metadata editing. Extraction and conversion run directly on your device through `yt-dlp`, `FFmpeg`, `Python`, `QuickJS`, and `AndroidX Media3` — without accounts, API keys, or remote backend servers.

---

## Install

Download the signed APK matching your device architecture from the [GitHub Releases](https://github.com/michaeljaya/GrabOx/releases) page (requires **Android 8.0 / API 26** or higher):

| APK Variant | Target Devices |
| :--- | :--- |
| `GrabOx-v2.1.7-arm64.apk` | Most modern 64-bit Android phones and tablets (`arm64-v8a`) |
| `GrabOx-v2.1.7-armeabi-v7a.apk` | Older 32-bit ARM Android devices (`armeabi-v7a`) |
| `GrabOx-v2.1.7-x86.apk` | x86 Android emulators and x86 devices (`x86`) |

GrabOx also checks GitHub Releases for newer verified APKs, syncs `yt-dlp` over the `STABLE` OTA channel, and displays version updates per module inside **About GrabOx → Supporting Components**.

---

## Features

- **8 Public Platforms**: Validates, canonicalizes, and extracts public links from YouTube, Instagram (including multi-clip Carousels), TikTok, X, Facebook, Pinterest, Dailymotion, and Twitch.
- **Live Edit Studio (`Edit MP3` & `Edit MP4`)**: Preview audio or video streams directly via **AndroidX Media3 (ExoPlayer + HLS)**, trim clips, apply fades and volume boost, or expand MP4 preview to fullscreen.
- **Local Transcoding & Tagging**: Encodes **MP3** (`128`, `192`, `256`, `320 kbps`) or muxes **MP4** across available source resolutions using on-device `yt-dlp` and `FFmpeg`. Edits to **File Name** and **Artist or Creator** are written to ID3v2/MP4 metadata tags and indexed into `MediaStore` (`Music/GrabOx` and `Movies/GrabOx`).
- **Queue, History & Smooth Scroll**: Downloads run in a foreground service (`DownloadForegroundService`) with single-item removal, animated **Clear All**, retry actions, detail inspection, and coordinated auto-scroll across cards and keyboard focus.
- **Unified Supporting Components & Bilingual UI**: Inspect `yt-dlp`, `FFmpeg`, `Media3 Player`, `Python`, and `QuickJS` under one expandable **Supporting Components** block, and switch between **Indonesian (`ID`)** and **English (`ENG`)** live inside **About GrabOx**.
- **Light & Dark Themes**: Monochrome palette with Cobalt Blue accents across both themes, persistent theme/language preferences, and edge-to-edge system bars.

---

## Supported Platforms

| Platform | Supported Public Link Formats |
| :--- | :--- |
| **YouTube** | Standard videos (`youtube.com/watch`), `youtu.be/`, `/shorts/`, `/live/`, `/embed/`, YouTube Music |
| **Instagram** | Reels (`/reel/`, `/reels/`), Video Posts (`/p/`), `/tv/`, Multi-clip Carousels |
| **TikTok** | `@user/video/...`, `@user/photo/...`, `/t/`, `/v/`, `vm.tiktok.com`, `vt.tiktok.com` |
| **X (Twitter)** | Public video tweets (`x.com` / `twitter.com` `/status/`, `/statuses/`, `/i/videos/`, `/i/spaces/`, `/i/broadcasts/`) |
| **Facebook** | Reels (`/reel/`), Watch (`/watch/`), `/share/`, `/video.php`, `fb.com`, `fb.watch` |
| **Pinterest** | Public video pins (`pinterest.*` `/pin/...`) and `pin.it` shortlinks |
| **Dailymotion** | Videos (`dailymotion.com/video/...`) and `dai.ly` shortlinks |
| **Twitch** | Clips (`clips.twitch.tv`, `twitch.tv/.../clip/...`) and recorded VODs (`/videos/...`) |

---

## Edit Studio

| Tool | Capabilities |
| :--- | :--- |
| **Live Preview Player** | Plays HTTPS media streams directly inside the preview card (`Media3 ExoPlayer + HLS`), with an expandable fullscreen controller for `Edit MP4` supporting `-5s`/`+5s` seek and seamless in-fullscreen screen rotation. |
| **Waveform & Timeline Trim** | Real audio peak waveform extracted in parallel (`PagedHttpMediaDataSource`) for `Edit MP3` and visual clip timeline for `Edit MP4`, complete with draggable start/end handles, bottom playhead pin, `-` / `+` steppers, top-right duration badge, and centered `-5s` / **Play** / `+5s` transport controls. |
| **Fade In & Fade Out** | Smooth entrance (`Fade In`) and exit (`Fade Out`) ramps adjustable from `0s` to `10s`. |
| **Audio Volume Boost** | Adjustable `0%–200%` (default `100%`, up to `+9.0 dB`) processed through a 32-bit float limiter pipeline to raise loudness without harsh clipping. |
| **Gallery Cover** | Pick any local image via Android's `Photo Picker` to embed as custom album/cover artwork in MP3 or MP4 outputs, or revert to the original thumbnail anytime. |
| **Apply & Continue** | Tapping **Done · Continue MP3/MP4** applies your configuration to the matching output tab and scrolls straight to filename and download controls. |

---

## Screenshots

GrabOx interface workflow across **Light Theme** and **Dark Theme** (ordered from launch to editing).

### 1. Splash Screen

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154846_GrabOx.jpg" width="250" alt="Splash Screen Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155550_GrabOx.jpg" width="250" alt="Splash Screen Dark Theme" /> |

### 2. Home Screen (Link Input & Download History)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154859_GrabOx.jpg" width="250" alt="Home Screen Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155543_GrabOx.jpg" width="250" alt="Home Screen Dark Theme" /> |

### 3. Preview & Audio MP3 Download Options

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154934_GrabOx.jpg" width="250" alt="Audio MP3 Options Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155058_GrabOx.jpg" width="250" alt="Audio MP3 Options Dark Theme" /> |

### 4. Preview & Video MP4 Download Options

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_154938_GrabOx.jpg" width="250" alt="Video MP4 Options Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155101_GrabOx.jpg" width="250" alt="Video MP4 Options Dark Theme" /> |

### 5. Media3 Player Preview (`Edit MP3` & `Edit MP4`)

| MP3 Audio Preview (Dark Theme) | MP4 Video Preview (Dark Theme) |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155709_GrabOx.jpg" width="250" alt="MP3 Audio Player Preview Dark Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155727_GrabOx.jpg" width="250" alt="MP4 Video Player Preview Dark Theme" /> |

### 6. MP3 Edit Studio (Waveform Trim, Fade, Volume & Cover)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155003_GrabOx.jpg" width="250" alt="Edit MP3 Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155117_GrabOx.jpg" width="250" alt="Edit MP3 Dark Theme" /> |

### 7. MP4 Edit Studio (Video Timeline Trim, Fade, Volume, Cover & Done)

| Light Theme | Dark Theme |
| :---: | :---: |
| <img src="ScreenshotApp/Screenshot_20261209_155006_GrabOx.jpg" width="250" alt="Edit MP4 Light Theme" /> | <img src="ScreenshotApp/Screenshot_20261209_155119_GrabOx.jpg" width="250" alt="Edit MP4 Dark Theme" /> |

---

## How to Use

1. Copy a public link from any supported platform (or share directly to **GrabOx** via Android's Share sheet).
2. Open GrabOx, tap **Paste** (`Tempel`) then **Check** (`Periksa`) to inspect metadata and load stream previews.
3. Pick **Audio MP3** (`128–320 kbps`), **Video MP4** (resolution selector), or open **Edit** to select **Edit MP3** / **Edit MP4**, trim your clip, adjust fades and volume, preview playback, or swap the cover image.
4. Tap **Done · Continue MP3/MP4** when finished editing to jump straight back to the download controls.
5. Customize **File Name** and **Artist or Creator** if desired, then tap **Download**. Output files are saved to `Music/GrabOx` (MP3) or `Movies/GrabOx` (MP4).

---

## Local Build

Built with Android Gradle Plugin `8.13.2`, Kotlin `2.2.10`, Jetpack Compose BOM `2026.06.00`, Media3 `1.11.1`, `youtubedl-android` `0.18.1`, `compileSdk 36`, `minSdk 26`, and `targetSdk 34` (JDK `17` / `21`). Configure Android SDK (`ANDROID_HOME` or `local.properties`), then run unit tests, lint, and debug build:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

To produce signed split release APKs (`arm64-v8a`, `armeabi-v7a`, `x86`), add a local `keystore.properties` pointing to your `.jks` signing key and run:

```powershell
.\gradlew.bat assembleRelease
```

---

## Security & Project Standards

GrabOx processes public links strictly on-device (`usesCleartextTraffic="false"`, `allowBackup="false"`), restricts external update checks and URLs to allowlisted HTTPS origins, executes binaries with parameterized argument arrays instead of shell strings, and exposes downloads only via scoped `MediaStore` + non-exported `FileProvider`.

- [Security Policy](SECURITY.md) — threat model, integrity boundaries, and private vulnerability reporting
- [Accessibility Statement](ACCESSIBILITY.md) — touch target, contrast, and semantic labeling standards
- [Contributing Guide](CONTRIBUTING.md) — development setup and pull request guidelines
- [Code of Conduct](CODE_OF_CONDUCT.md) & [GPL-3.0 License](LICENSE)
