# Accessibility Statement for GrabOx

**GrabOx** aims to be usable comfortably across Android screen sizes, themes, and assistive technologies such as TalkBack.

## Implemented Accessibility Commitments

- **Touch Targets**: Interactive controls—including TopBar actions, `ID | ENG` language switch, section tabs, player fullscreen/transport controls, trim steppers (`-` / `+`), sliders, and queue row buttons—are sized with a minimum `48.dp` hit target.
- **Screen Reader Semantics**:
  - Semantic section headings (`semantics { heading() }`) on main cards (`Video Link`, `Downloads`, app title).
  - Tab semantics (`Role.Tab`) on segmented controls (`Audio MP3`, `Video MP4`, `Edit`, and `ID | ENG`).
  - Localized `contentDescription` labels on icons and action buttons in both Indonesian (`ID`) and English (`ENG`) via `GrabOxStrings.kt`.
- **Contrast & Visual Comfort**:
  - Dedicated **Light Theme** and **Dark Theme** color tokens designed for readable text/surface contrast and clear error/success states.
  - Tabular numeric alignment (`fontFeatureSettings = "tnum"`) across timers, clip durations, fade readouts, bitrates, file sizes, and version tags so numbers do not jitter during live playback or scrubbing.
  - Fullscreen MP4 preview dialog for unobstructed inspection during video trimming.
- **Input & Viewport Ergonomics**:
  - Automatic `BringIntoViewRequester` and `imePadding()` adjustment on filename and artist/creator fields so active text inputs stay visible above the soft keyboard.
  - Modal bottom sheet (`About GrabOx`) automatically expands (`skipPartiallyExpanded = true`) and respects `navigationBarsPadding()` so buttons do not collide with system navigation bars.

## Supported Environments

- **Android Version**: Android 8.0 (`minSdk = 26`) through Android 14+ (`targetSdk = 34`, tested up to Android 14 emulator).
- **Orientation & Width**: Supports standard phone layouts as well as wide/tablet two-column layouts (`>= 720.dp`).

## Known Limitations

- The waveform audio trimmer and video timeline canvases rely primarily on drag gestures for direct scrubbing; `-` / `+` fine-step buttons are provided below both trimmers to adjust Start (`Mulai`) and End (`Akhir`) timestamps cleanly without needing precision drag gestures.
- Some embedded stream errors returned from third-party platforms depend on source availability; when preview playback fails, manual trim/fade/volume controls remain operable.

## Reporting Accessibility Barriers

If you encounter a TalkBack label issue, contrast problem, clipped control, or keyboard/IME navigation bug, please open a [Bug Report](https://github.com/michaeljaya/GrabOx/issues/new?template=bug_report.yml) mentioning your Android version, device screen size, active theme (`Light`/`Dark`), and active app language (`ID`/`ENG`).
