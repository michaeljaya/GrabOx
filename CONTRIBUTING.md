# Contributing to GrabOx

Thank you for considering contributing to **GrabOx**, an Android application built with Kotlin and Jetpack Compose for on-device MP3/MP4 downloading, clip trimming, audio fade/volume boosting, cover replacement, and ID3v2/MP4 metadata editing.

## Ways to Contribute

- **Report bugs**: Open a [Bug Report](https://github.com/michaeljaya/GrabOx/issues/new?template=bug_report.yml) with exact GrabOx version, Android version, ABI, target platform, and reproduction steps.
- **Suggest features**: Open a [Feature Request](https://github.com/michaeljaya/GrabOx/issues/new?template=feature_request.yml) explaining the use case and expected UX.
- **Submit Pull Requests**: Fix bugs, improve UI/UX across Light and Dark themes, enhance platform extractors/validation, or expand unit tests.

For security issues, do **not** open a public issue; see [SECURITY.md](SECURITY.md).

---

## Project Architecture & Tech Stack

GrabOx is structured around clear separation between pure Kotlin domain rules, on-device media engines, Android foreground execution, and Compose UI:

- **Tech Stack**:
  - Kotlin `2.0.0`, Jetpack Compose (BOM `2024.06.00`), Material 3
  - Android Gradle Plugin `8.5.2`, Gradle `8.7`, Java `17`
  - `minSdk = 26`, `targetSdk = 34`, `compileSdk = 36`
  - `androidx.media3` `1.8.1` (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`)
  - `io.github.junkfood02.youtubedl-android` `0.18.1` (`library`, `ffmpeg`)
  - Coil `2.7.0` (`coil-compose`)
- **Key Packages (`app/src/main/java/com/grabox/downloader/`)**:
  - `domain/` — URL allowlisting & normalization (`UrlValidator.kt`), user-facing error mapping (`ErrorMapper.kt`), edit config & media models (`MediaModels.kt`), filename sanitization, package/APK update parsing (`AppReleaseChecker.kt`), and bilingual `ID | ENG` string tables (`GrabOxStrings.kt`).
  - `data/` — Local extraction, FFmpeg transcoding/filtering, and OTA `yt-dlp` updates (`YoutubeDlMediaEngine.kt`), waveform extraction (`AudioWaveformExtractor`, `PagedHttpMediaDataSource`), and persisted download history/preferences (`DownloadHistoryStore.kt`).
  - `service/` — Background download lifecycle (`DownloadForegroundService.kt`).
  - `ui/` — State management (`GrabOxViewModel.kt`), main screens & About/Package Components sheet (`GrabOxScreen.kt`), Media3 player & fullscreen dialog (`GrabOxPreviewPlayer.kt`), trim/fade/volume controls (`MediaEditPanel.kt`), splash (`SplashScreen.kt`), and theme tokens (`ui/theme/`).

---

## Local Development Setup

### Prerequisites
- Android Studio (Koala / Ladybug or newer) or Android SDK command-line tools with **Android API 36** platform installed
- **JDK 17**
- Local `local.properties` pointing to your Android SDK, for example:
  ```properties
  sdk.dir=D\:\\Android\\Sdk
  ```

### Running Tests, Lint, and Debug Build

From the project root:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --console=plain
```

### Release Builds (Optional / Local)

Release builds generate ABI-split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`) with R8 minification and resource shrinking enabled. Do **not** commit `keystore.properties`, `keystore/`, or `.jks`/`.keystore` files.

---

## Coding & Review Guidelines

1. **Bilingual Parity (`ID | ENG`)**: Any new or changed user-facing copy must be added to both `IndonesianStrings` and `EnglishStrings` in `GrabOxStrings.kt` (and both language branches in `UrlValidator.kt` / `ErrorMapper.kt` / `YoutubeDlMediaEngine.kt` where applicable).
2. **Security & Network Safety**:
   - Never enable cleartext HTTP (`android:usesCleartextTraffic="false"`).
   - Keep external URL validation strict (`UrlValidator` allowlisted hosts, `AppReleaseChecker` strict GitHub/Maven host checks, HTTPS-only preview streams).
   - Never ask for or store third-party user account credentials or cookies.
3. **UI & Accessibility**:
   - Verify layout changes in both **Light Theme** and **Dark Theme** and in both **ID** and **ENG**.
   - Keep interactive controls at `48.dp` minimum touch targets and provide localized `contentDescription` labels.
4. **Tests Required**: Add or update JUnit tests under `app/src/test/java/com/grabox/downloader/` whenever changing domain parsing, validation, edit math, filename rules, error mapping, or localization formatting.

---

## Pull Request Process

1. Fork the repository and create a topic branch from `main`.
2. Make focused, well-scoped changes adhering to the guidelines above.
3. Ensure `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` passes locally with zero errors.
4. Fill out the [Pull Request Template](.github/PULL_REQUEST_TEMPLATE.md) clearly, attaching Light/Dark screenshots or emulator output for UI changes.
