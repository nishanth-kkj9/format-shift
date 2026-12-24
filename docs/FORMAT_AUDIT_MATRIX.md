# FormatShift Android — Runtime Capability Matrix

The live Kotlin registry (`ConversionRegistry.kt`) defines **126 source/target contract pairs and 3 explicit exclusions** across the five supported categories:

- **Images:** 8 sources (`png`, `jpg`, `jpeg`, `webp`, `gif`, `bmp`, `ico`, `svg`) × 8 targets − 1 exclusion (`svg -> svg`) = **63 pairs**
- **Audio:** 6 sources (`mp3`, `wav`, `ogg`, `aac`, `m4a`, `flac`) × 3 targets (`wav`, `m4a`, `aac`) = **18 pairs**
- **Video:** 4 sources (`mp4`, `mov`, `webm`, `mkv`) × 5 targets (`mp4`, `gif`, `m4a`, `aac`, `wav`) = **20 pairs**
- **Data:** 3 sources (`json`, `csv`, `tsv`) × 5 targets (`json`, `csv`, `tsv`, `xml`, `yaml`) = **15 pairs**
- **Documents:** 4 sources (`txt`, `md`, `html`, `htm`) × 3 targets (`txt`, `md`, `html`) − 2 exclusions (`html -> md`, `htm -> md`) = **10 pairs**

Additional Android container aliases accepted during detection: `heic`/`heif` (images), `3gp`/`amr` (audio), and `3gp` (video).

> A contract pair is **not** a guarantee that every phone can run it. Runtime availability is determined by `CapabilityPlanner`, Android platform codec discovery (`DeviceCodecProbe`), device RAM/storage limits, and `OutputValidator`.

## Explicit exclusions (3 pairs)

| Source | Target | Reason |
| --- | --- | --- |
| `svg` | `svg` | Omitted to avoid wrapping vector markup inside a raster SVG wrapper. |
| `html` | `md` | Excluded because no arbitrary HTML-to-Markdown parser is enabled. |
| `htm` | `md` | Excluded because no arbitrary HTML-to-Markdown parser is enabled. |

## Runtime engine paths (base native Android APK)

FFmpegKitNext is **not** wired into the base APK conversion router. All conversions use on-device Android or pure Kotlin engines.

| Area | Runtime engine | Status / honest limitations |
| --- | --- | --- |
| JSON / CSV / TSV -> JSON / CSV / TSV / XML / YAML | Pure Kotlin (`DataDocumentConverter`) | Offline. Bounded 10M-character streaming read, nesting depth cap (64), CSV formula-injection guard (including leading whitespace/control chars), and XXE-safe XML validation. XML and YAML are **output-only**. |
| TXT / MD / HTML -> TXT / MD / HTML | Pure Kotlin (`DataDocumentConverter`) | Offline. Markdown and HTML implement a safe supported subset with URL scheme sanitization. `html/htm -> md` is excluded. |
| PNG / JPG / JPEG / WEBP / BMP / ICO | Android Image Engine | Bounds-checked decode, EXIF orientation normalization, rotate/flip/crop/resize, color adjustments, optional target max file-size (KB) compression for JPG/WEBP, white compositing for alpha-to-JPEG. |
| Raster image -> GIF | Android Image Engine (`GifEncoder`) | Produces a **single-frame GIF**; does not preserve animation from animated sources. |
| Raster image -> SVG | Android Image Engine | Embeds PNG content inside an SVG wrapper. This is **not vector tracing**. |
| SVG input -> PNG / JPG / JPEG / WEBP / BMP / ICO / GIF | AndroidSVG (`SvgAdapter`) | Strictly offline renderer; scripts and external references are rejected. |
| Audio -> WAV / M4A / AAC | Media3 / MediaCodec | Device-dependent (`DeviceCodecProbe`). Output MP3/OGG/FLAC encoding is **not** enabled in the base APK. |
| Video -> MP4 / GIF / M4A / AAC / WAV | Media3 / MediaCodec | Device-dependent. Output MOV/WebM/MKV/AVI encoding is **not** enabled in the base APK. |
| PDF | Not supported | Explicitly excluded from the conversion contract. |

## Validation and device testing

- `ValidationEvidence.verified = true` means container signature **and** structural/track checks passed (including mute-track mismatch detection for muted video outputs and well-formed XML parsing).
- JVM/Robolectric unit tests validate deterministic conversion logic, security guards, registry counts, and ViewModel/storage flows. They **do not** prove hardware `MediaCodec` compatibility across physical devices.
- Physical-device testing across representative Android 8–16 hardware remains required before claiming broad device compatibility.
