# FormatShift (Android)

FormatShift is an offline-first, privacy-focused file format converter built for Android with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. All conversions run locally on the device with the `INTERNET` permission explicitly stripped from the manifest.

## Features

- **Native Android Workflows & Navigation**: Quick-workflow cards pre-select target formats and compression presets (*Compress WebP*, *Photos to JPG*, *Video to GIF*, *Extract Audio*), paired with a grouped Settings screen, adaptive `NavigationBar` / `NavigationRail`, floating *Add files* button, and swipe-to-remove queue items with Undo.
- **Images**: Convert between `PNG`, `JPG`, `JPEG`, `WEBP`, `BMP`, `ICO`, `GIF` (single-frame), and `SVG` (PNG wrapper for raster sources; offline rendering for SVG inputs) with quality presets, optional target max file size (KB) compression for JPG/WEBP, resize/social presets, crop, rotate/flip, color adjustments, and background fill.
- **Audio**: Convert `MP3`, `WAV`, `OGG`, `AAC`, `M4A`, `FLAC` (plus Android `3GP`/`AMR` aliases) into `WAV`, `M4A`, or `AAC` using Android `MediaExtractor` / `MediaCodec` / `MediaMuxer` (subject to device codec support).
- **Video**: Convert `MP4`, `MOV`, `WEBM`, `MKV` (plus `3GP`) into `MP4`, animated `GIF`, or extracted `M4A`, `AAC`, and `WAV` audio tracks via `Media3 Transformer` and `MediaCodec` (subject to device codec support).
- **Data & Documents**: Convert `JSON`, `CSV`, and `TSV` into `JSON`, `CSV`, `TSV`, `XML`, or `YAML` (XML/YAML are output-only) and convert `TXT`, `MD`, and `HTML`/`HTM` (excluding `html/htm -> md`). Includes bounded 10M-char streaming input, CSV formula-injection guarding, URL scheme sanitization, and XXE-safe XML validation.
- **Queue, History & Storage**: Configurable heavy-media concurrency (1 or 2 jobs), foreground service progress/cancellation for media jobs, searchable and date-grouped local Room history (max 50 entries), persistent SAF default output folder with optional auto-save, customizable filename templates, Open With (`ACTION_VIEW`), Share All (`ACTION_SEND_MULTIPLE`), cancellable ZIP export, and temp cache clearing.
- **Themes**: System / Light / Dark mode plus Material You Dynamic Color toggle (Android 12+).

## Format Contract & Limitations

The live conversion registry defines **126 source-target contract pairs and 3 explicit exclusions**. Runtime availability depends on device encoders/decoders. See [`docs/FORMAT_AUDIT_MATRIX.md`](docs/FORMAT_AUDIT_MATRIX.md) for the authoritative breakdown and [`docs/SECURITY_PRIVACY.md`](docs/SECURITY_PRIVACY.md) for privacy and storage rules.

## Build & Test

```bash
gradle :app:compileDebugKotlin
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
gradle :app:assembleRelease
```

*Note: Release signing credentials must be supplied via Gradle properties (`releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias`, `releaseKeyPassword`) or matching environment variables; otherwise release APKs are built unsigned.*
