# FormatShift Android — Format Audit & Runtime Route Matrix

This document separates three distinct layers that must **not** be confused:

1. **Contract inventory (`ConversionRegistry.kt`):** **126 theoretical source/target pairs and 3 explicit exclusions**.
2. **Executable route definitions (`RouteRegistry.kt`):** Explicit routes tying input requirements, output encoder/muxer requirements, a concrete `ExecutorId`, and a concrete `ValidatorId` (plus `SourcePreflight` gating at runtime).
3. **Physical-device verification (`docs/DEVICE_TEST_MATRIX.md`):** Real hardware/codec proof across API 26–36 devices. Currently **NOT VERIFIED** because no physical device or ADB exists in the cloud build environment.

## Contract Inventory (126 pairs + 3 exclusions)

- **Images:** 8 sources (`png`, `jpg`, `jpeg`, `webp`, `gif`, `bmp`, `ico`, `svg`) × 8 targets − 1 exclusion (`svg -> svg`) = **63 pairs**
- **Audio:** 6 sources (`mp3`, `wav`, `ogg`, `aac`, `m4a`, `flac`) × 3 targets (`wav`, `m4a`, `aac`) = **18 pairs**
- **Video:** 4 sources (`mp4`, `mov`, `webm`, `mkv`) × 5 targets (`mp4`, `gif`, `m4a`, `aac`, `wav`) = **20 pairs**
- **Data:** 3 sources (`json`, `csv`, `tsv`) × 5 targets (`json`, `csv`, `tsv`, `xml`, `yaml`) = **15 pairs**
- **Documents:** 4 sources (`txt`, `md`, `html`, `htm`) × 3 targets (`txt`, `md`, `html`) − 2 exclusions (`html -> md`, `htm -> md`) = **10 pairs**

Additional container/source aliases inspected at runtime: `heic`/`heif` (images, API 28+ decode), `3gp`/`amr` (audio), and `3gp` (video). Ambiguous containers (`3gp`, `mp4`, `ebml`, `webm`, `mkv`) keep `category = null` until `MediaExtractor` inspects actual tracks.

## Explicit Exclusions (Contract + Unsupported Inputs)

| Source | Target | Reason |
| --- | --- | --- |
| `svg` | `svg` | Omitted to avoid wrapping vector markup inside a raster SVG wrapper. |
| `html` / `htm` | `md` | Excluded because no arbitrary HTML-to-Markdown parser is enabled. |
| `pdf`, `avif`, `xml`, `yaml`, `yml`, `avi`, `flv`, `wmv`, `wma`, `weba` | `*` | Explicitly rejected by `FormatDetector` / `RouteRegistry.EXCLUDED_ROUTES`. |

## Executable Routes vs Verification Status

FFmpegKitNext is **not** wired into the base APK conversion router. All conversions use on-device Android or pure Kotlin engines.

| Area | Route ID(s) / Engine | Known Limitations | Automated JVM / Robolectric | Physical Hardware (API 26–36) |
| --- | --- | --- | --- | --- |
| JSON / CSV / TSV → JSON / CSV / TSV / XML / YAML | `data:structured->*` (`PURE_KOTLIN`) | Bounded 10M-char read, nesting depth cap, CSV formula guard, XXE-safe XML validation. `XML`/`YAML` are output-only. | VERIFIED (unit + Robolectric) | NOT VERIFIED |
| TXT / MD / HTML → TXT / MD / HTML | `document:text->*` (`PURE_KOTLIN`) | Safe lightweight subset with URL scheme sanitization. `html/htm -> md` excluded. | VERIFIED (unit + Robolectric) | NOT VERIFIED |
| Raster → JPG / JPEG / PNG / WEBP / BMP / ICO | `image:raster->*`, `image:heif->*` (`ANDROID_IMAGE`) | Lossy compression on JPG/WEBP; alpha flattened on JPG; EXIF stripped. `HEIC`/`HEIF` requires API 28+. | VERIFIED (Robolectric native graphics; WEBP host fallback noted) | NOT VERIFIED |
| Raster → GIF | `image:raster->gif`, `image:heif->gif` (`ANDROID_IMAGE` + `GifEncoder`) | **Single-frame GIF** (256-color palette); animated sources flatten. | VERIFIED (Robolectric) | NOT VERIFIED |
| Raster → SVG | `image:raster->svg`, `image:heif->svg` (`ANDROID_IMAGE_SVG_WRAPPER`, Beta) | **Raster-in-SVG wrapper** (embeds PNG in `<svg>`, not vector tracing). | VERIFIED (Robolectric) | NOT VERIFIED |
| SVG → Raster / ICO / GIF | `image:svg->*` (`SVG_RENDERER` / AndroidSVG) | Offline rendering only; scripts and external references rejected; max 4 MB SVG input. | VERIFIED (Robolectric) | NOT VERIFIED |
| Audio → WAV / M4A / AAC | `audio:any->*` (`MEDIA3_MEDIACODEC`) | Device codec dependent; AAC encoder required for `m4a`/`aac`. No MP3/OGG/FLAC output. | Preflight & validation rules verified; hardware codec `MediaExtractor` falls back on host `LinkageError` | NOT VERIFIED |
| Video → MP4 | `video:any->mp4` (`MEDIA3_MEDIACODEC`) | Lossy H.264/AAC transcode; requires video decoder + H.264 encoder (+ AAC encoder if audio kept). Subtitles/data tracks dropped. No WebM/MKV/MOV/AVI output. | Preflight & validation rules verified | NOT VERIFIED |
| Video → GIF | `video:any->gif` (`MEDIA3_VIDEO_TO_GIF`, Beta) | Bounded clip (**max 8s / 80 frames**), audio removed, 256-color palette. | Preflight & GIF frame validator verified | NOT VERIFIED |
| Video → WAV / M4A / AAC | `video:any->*` (`MEDIA3_VIDEO_AUDIO_EXTRACT`) | Shown **only** when a source audio track is confirmed by `MediaExtractor`. | Preflight & silent-video rejection verified | NOT VERIFIED |

## Probe & Output-Integrity Gates

- Queue items enter `TaskState.PROBING` with no targets exposed until `FormatDetector.inspectFromUri` + `SourcePreflight.evaluate` complete.
- Conversions revalidate live source/route eligibility immediately before execution, refuse to overwrite `file://` source files, write to unique task-specific staging files, and require `ValidationEvidence.isAcceptableForCompletion` (`VERIFIED_STRUCTURE` or `VERIFIED_DECODE_SAMPLE`) before publication and `TaskState.COMPLETED`.
- `CREATED_UNVERIFIED`, `FAILED_VALIDATION`, and `NONE` never qualify for `COMPLETED`.
