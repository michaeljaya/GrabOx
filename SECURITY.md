# Security Policy

## Supported Versions

Only the latest stable minor release line receives security fixes and `yt-dlp` extractor compatibility updates:

| Version | Supported | Notes |
| --- | --- | --- |
| `2.1.x` (`v2.1.11`) | ✅ Yes | Active release line (APK + OTA `yt-dlp` `STABLE` channel) |
| `< 2.1.0` | ❌ No | Please upgrade to the latest release |

---

## Security Architecture in GrabOx

GrabOx is designed to minimize attack surface on Android devices:

- **100% On-Device Processing**: Metadata extraction (`yt-dlp`), media transcoding/mixing (`FFmpeg`), waveform analysis, and preview playback (`AndroidX Media3`) run locally on-device with no intermediary backend server.
- **No Accounts or Stored Credentials**: GrabOx only processes public links and does not ask for, transmit, or store user login credentials or session cookies (`allowBackup="false"` in `AndroidManifest.xml`).
- **Strict Transport & Host Validation**:
  - `android:usesCleartextTraffic="false"` blocks insecure cleartext HTTP traffic at the OS level.
  - Input URLs are validated and canonicalized against strict allowlists for supported public platforms (`UrlValidator`).
  - Media3 preview streaming enforces HTTPS checks (`AudioWaveformExtractor.isSafeHttpsStreamUrl`).
  - Update metadata checks and external release links are strictly restricted to verified hosts (`api.github.com`, `github.com/michaeljaya/GrabOx/releases`, `github.com/yt-dlp/yt-dlp/releases`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `repo1.maven.org`, `dl.google.com`), with SHA-256 verification on direct `yt-dlp` fallback updates.
- **Scoped File & Process Handling**:
  - Output files are written via Android `MediaStore` (`Music/GrabOx` and `Movies/GrabOx`) and shared exclusively through a non-exported `FileProvider`.
  - Arguments passed to local `FFmpeg` / `yt-dlp` subprocesses use parameterized argument lists rather than shell interpolation, with sanitized filenames (`FilenameSanitizer`).
- **Binary Integrity Boundaries (`targetSdk 34`)**: Compiled Android dependencies (`Media3`, native `FFmpeg` binaries) are bundled inside the signed APK and updated via verified APK releases rather than unsigned dynamic code downloads.

---

## Reporting a Vulnerability

If you discover a security vulnerability (such as URL allowlist bypass, intent/FileProvider exposure, command injection, unsafe dependency behavior, or update-channel tampering):

1. **Do not open a public GitHub Issue.**
2. Report it privately using GitHub Private Vulnerability Reporting:
   - [https://github.com/michaeljaya/GrabOx/security/advisories/new](https://github.com/michaeljaya/GrabOx/security/advisories/new)
3. Include as much detail as possible:
   - GrabOx version (`versionName` / commit hash) and Android OS version
   - Affected component (`UrlValidator`, `AppReleaseChecker`, `YoutubeDlMediaEngine`, `GrabOxPreviewPlayer`, `DownloadForegroundService`, `FileProvider`, etc.)
   - Proof-of-concept steps or minimal reproduction payload
   - Potential impact assessment

You can expect an acknowledgment and triage review within **7 days**, followed by coordination on a patch and release advisory once verified.
