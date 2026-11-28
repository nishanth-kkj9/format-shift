# FormatShift Android — Format Capability & Audit Matrix

This document summarizes how the 216-pair + 6-exclusion source contract maps onto Android runtime engines (`CapabilityPlanner` + `DeviceCodecProbe`).

## Contract Overview
- **Total source contract pairs:** 216 (77 legacy browser + 139 legacy server)
- **Contract exclusions:** 6 (`SVG -> GIF, BMP, ICO, AVIF`, `HTML -> MD`, `HTM -> MD`)
- **Explicit rejections:** PDF (source & target), XML/YAML as sources (output-only).

## Runtime Routing Summary (Base APK without external FFmpegKitNext AAR)

| Category | Pair Scope | Android Engine | Runtime Status | Notes |
| --- | --- | --- | --- | --- |
| **Data** | `JSON/CSV/TSV -> JSON/CSV/TSV/XML/YAML` (15 pairs) | `PURE_KOTLIN` | `Stable` | RFC-4180 CSV/TSV, strict schema & depth (64) / char (10M) limits |
| **Document** | `TXT/MD/HTML/HTM -> TXT/MD/HTML` (10 runnable, 2 excluded) | `PURE_KOTLIN` | `Stable` | XSS link sanitization; `HTML/HTM -> MD` excluded |
| **Image (Bitmap)** | `PNG/JPG/JPEG/WEBP/GIF/BMP/ICO -> JPG/JPEG/PNG/WEBP/BMP/ICO/GIF` (49 pairs) | `ANDROID_IMAGE` | `Stable` | Bounds-first `inSampleSize`, EXIF normalized & stripped |
| **Image (SVG Wrapper)** | `PNG/JPG/JPEG/WEBP/GIF/BMP/ICO -> SVG` (7 pairs) | `ANDROID_IMAGE` | `Beta` | Embeds lossless PNG in `<svg>` wrapper (not vector tracing) |
| **Image (SVG Input)** | `SVG -> PNG/JPG/JPEG/WEBP/SVG` (5 pairs) | `SVG_RENDERER` | `Beta` | AndroidSVG offline renderer (`<script>`/`<!ENTITY`/URLs blocked) |
| **Image (AVIF)** | `AVIF -> ...` / `... -> AVIF` (16 pairs) | Platform / FFmpeg | `DeviceUnavailable` (API < 31 or no AVIF muxer) | Decoding enabled on API 31+ / AV1 devices; encoding requires FFmpeg AAR |
| **Audio** | `* -> WAV / M4A / AAC` (21 pairs) | `MEDIA3_MEDIACODEC` | `Beta` | File-backed PCM streaming; requires physical device test for codec matrix |
| **Audio** | `* -> MP3 / OGG / FLAC` (21 pairs) | `LOCAL_FFMPEG` | `DeviceUnavailable` without AAR | Android MediaCodec lacks universal MP3/OGG/FLAC muxers; `Beta` with AAR |
| **Video** | `MP4/WEBM/MOV/MKV -> MP4/WEBM/MOV/GIF/WAV/M4A/AAC` | `MEDIA3_MEDIACODEC` | `Beta` / `Experimental` (`MOV`) | Subject to `MediaCodecList` H.264/VP9/AAC/Opus encoders; `WEBM` often unavailable on API 26–30 |
| **Video** | `AVI/FLV -> *` or `* -> MKV/AVI/MP3/OGG/FLAC` | `LOCAL_FFMPEG` | `DeviceUnavailable` without AAR | Activated as `Beta` when LGPL `ffmpeg-kit-next` AAR is placed in `app/libs/` |

## Testing Boundary
- Pure Kotlin, Image, SVG, Room Journal, ZIP, and Manifest security tests run in JVM / Robolectric (`gradle :app:testDebugUnitTest`).
- Hardware `MediaCodec` audio/video encoding and physical low-RAM behavior on **Vivo V2069 (Android 11)** require on-device testing outside the cloud build container.
