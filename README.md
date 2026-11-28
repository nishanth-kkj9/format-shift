# FormatShift (Android)

FormatShift is a universal, privacy-first file format converter built for Android with **Kotlin**, **Jetpack Compose**, and **Material Design 3**.

## Features

- **Images**: Convert between `PNG`, `JPG`, `JPEG`, `WEBP`, `GIF`, `BMP`, `ICO`, and `SVG` with quality compression, social media resizer presets, percent crop, max dimensions, rotation/flips, brightness/contrast/saturation, grayscale, background fill, and automatic EXIF metadata stripping.
- **Audio**: Convert `MP3`, `WAV`, `OGG`, `AAC`, `M4A`, `FLAC`, `WEBA`, `3GP`, and `AMR` into `WAV` (PCM 16-bit), `M4A`, or `AAC` using Android `MediaExtractor` / `MediaCodec` / `MediaMuxer` with bitrate, sample rate, mono/stereo, and volume gain controls.
- **Video**: Transcode `MP4`, `WEBM`, `MOV`, `MKV`, and `3GP` into `MP4`, `WEBM`, `MOV`, animated `GIF` clips, or extract `M4A`, `AAC`, and `WAV` audio tracks via `Media3 Transformer` and `MediaMetadataRetriever`.
- **Data & Documents**: Convert `JSON`, `CSV`, and `TSV` across `JSON`, `CSV`, `TSV`, `XML`, and `YAML` (with CSV formula-injection protection), and convert `TXT`, `MD`, and `HTML` with URL-sanitized Markdown rendering and HTML-to-plain-text extraction.
- **Queue & Batch Export**: Concurrent batch conversion (up to 3 items in parallel), per-item cancellation, global format assignment, and batch ZIP export.
- **Live Preview & Comparison**: Interactive before/after image split slider, dual audio comparison players, Media3 video player, and monospace text output viewer.
- **Developer Suite & History**: Built-in Format Guide, Python / Node.js / HTML5 code snippet generator, DataStore-persisted conversion history (max 50 entries), and dark/light theme toggle.

## Build

```bash
gradle assembleDebug
gradle :app:testDebugUnitTest
```
