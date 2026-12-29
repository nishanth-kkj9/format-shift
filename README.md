# FormatShift (Android)

FormatShift is an offline-first, privacy-focused file format converter built for Android with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. All conversions run locally on the device with the `INTERNET` permission explicitly stripped from the manifest.

## How Detection & Compatibility Work

FormatShift separates theoretical format lists from what your specific file and phone can actually convert:

1. **Content-first detection (`FormatDetector`):** Inspects bounded magic signatures, container brands, and strict UTF-8 text probes rather than trusting filename extensions or provider MIME types alone. Unknown binary data never defaults to `TXT`, and ambiguous containers (`3gp`, `mp4`, `ebml`, `webm`, `mkv`) wait for track inspection before assigning a category.
2. **Source & device preflight (`SourcePreflight` + `DeviceCodecProbe`):** Verifies image sample decoding, safe offline SVG parsing, media tracks via `MediaExtractor`, exact `MediaCodecList` / `CodecCapabilities` format support where available, muxer availability, API level, RAM, and free cache space before showing any target.
3. **Explicit executable routes (`RouteRegistry` + `CapabilityPlanner`):** A target appears only when an implemented route exists with a matching executor and output validator. Files show **Checking file…** while probing; unknown, damaged, protected, inaccessible, or unsupported files expose no target options.
4. **Batch filtering (`BatchTargetPlanner`):** Homogeneous multi-file selections expose only the **intersection** of eligible targets. Mixed categories are grouped per category rather than showing a misleading union.
5. **Safe staging & verification (`ConversionRouter` + `OutputValidator`):** Revalidates the selected route before execution, refuses to overwrite `file://` source files, writes to a unique staging path, validates signatures/structure/tracks/sample reads (`OutputValidationLevel`), removes failed/cancelled staging files (`NonCancellable` cleanup), and publishes only verified outputs.

## Supported Categories & Honest Limitations

- **Images:** `PNG`, `JPG`, `JPEG`, `WEBP`, `BMP`, `ICO`, `GIF` (**single-frame** for image→GIF; animated sources flatten), `SVG` (**raster-in-SVG PNG wrapper**, not vector tracing; offline-only rendering for SVG input), plus `HEIC`/`HEIF` input on Android 9+ (API 28+). Lossy formats re-encode and strip EXIF metadata.
- **Audio:** `MP3`, `WAV`, `OGG`, `AAC`, `M4A`, `FLAC` (plus `3GP`/`AMR` detection aliases) → `WAV`, `M4A`, or `AAC` via Android `MediaExtractor` / `MediaCodec` / `MediaMuxer` (subject to device decoders/encoders).
- **Video:** `MP4`, `MOV`, `WEBM`, `MKV` (plus `3GP`) → `MP4` (H.264/AAC), bounded animated `GIF` (max 8s / 80 frames, audio removed), or extracted `M4A` / `AAC` / `WAV` audio **only when an audio track is confirmed**. Subtitle/data tracks are not preserved.
- **Data & Documents:** `JSON`, `CSV`, `TSV` → `JSON`, `CSV`, `TSV`, `XML`, `YAML` (`XML`/`YAML` are **output-only**); `TXT`, `MD`, `HTML`/`HTM` → `TXT`, `MD`, `HTML` (`html`/`htm -> md` is excluded). Uses bounded 10M-char streaming input, CSV formula-injection guarding, URL scheme sanitization, and XXE-safe XML validation.
- **Explicitly unsupported inputs:** `PDF`, `AVIF`, `AVI`, `FLV`, `WMV`, `WMA`, `WEBA` (`audio/webm`), `XML`, `YAML`.

## Format Contract vs Device-Verified Status

- The contract inventory (`ConversionRegistry.kt`) defines **126 theoretical source-target pairs and 3 explicit exclusions** (`svg -> svg`, `html -> md`, `htm -> md`).
- Runtime selectable targets are derived strictly from `RouteRegistry.IMPLEMENTED_ROUTES` + live `SourcePreflight` results—never from the raw 126-pair list. Not every Android device supports every route.
- **Verification status:** Automated JVM/Robolectric verification passes (**128 tests, 0 failures**), lint passes (**0 errors**), and debug APK packaging is verified without `INTERNET`. **Physical-device verification across API 26–36 hardware is currently NOT VERIFIED** (no physical device or ADB is available in this cloud build environment). See [`docs/FORMAT_AUDIT_MATRIX.md`](docs/FORMAT_AUDIT_MATRIX.md), [`docs/DEVICE_TEST_MATRIX.md`](docs/DEVICE_TEST_MATRIX.md), and [`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md).

## Build & Test

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

*Note: Release signing credentials must be supplied via Gradle properties (`releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias`, `releaseKeyPassword`) or matching environment variables. Unsigned release packaging must not be treated as a production-signed release artifact. Production readiness additionally requires green GitHub Actions CI on the target branch, signed release verification, and completed physical-device testing.*
