# FormatShift — Native Android Research & Engineering Recommendation

**Research date:** 28 November 2026  
**Source repository:** https://github.com/nishanth-kkj9/format-shift  
**Source branch inspected:** `main`  
**Source commit inspected:** `70b12a683c6098720b2baf9b7ed03fe1826c9d1e`  
**Target:** Standalone, offline-capable Android application; Kotlin and Jetpack Compose; no web runtime and no remote conversion service.

---

## 1. Executive recommendation

Build a new native Android application named **FormatShift**. Keep the existing repository as the product and conversion-behaviour reference, not as the Android runtime. The Android app should have its own Gradle/Kotlin source tree and should not include the React/Vite site or Express server.

The best architecture is a **local conversion engine router**:

1. Android platform APIs for common image operations, file access, metadata, previews, and supported hardware media transformations.
2. A locally packaged, deliberately trimmed FFmpeg build for media formats/codecs that the platform cannot reliably produce.
3. Pure-Kotlin parsers and serializers for data and text/document conversions.
4. Room and DataStore for local state.
5. SAF/ContentResolver and private temporary files for input/output handling.

This gives the best balance between broad format support and a reasonably small application. Do not bundle a very large generic media toolkit, Office renderer, OCR stack, AI models, font downloader, analytics SDK, ads SDK, or remote update service unless a later requirement justifies it.

**Important engineering truth:** A small APK, all 216 original conversion pairs, fast processing, low heat, low memory usage, and compatibility with older Android phones are competing goals. The research does not support promising that every original pair will be equally fast or stable on every phone. Preserve the 216-pair matrix as a migration target, but only advertise a pair as supported after the actual Android engine has produced and validated a correct output on the minimum device profile. Where capability depends on the phone's codecs, inspect the device at runtime and explain any limitation.

### Recommended first target profile

The user previously identified their phone as **Vivo V2069**. A third-party model database maps V2069 to Vivo Y12s 2021. Vivo India's Y12s (3+32) product page lists Snapdragon 439, 3 GB RAM and Android 11. Treat that as the likely lower-end test profile, but confirm the exact model, RAM, storage and 64-bit ABI on the handset before final build settings. Regional variants can differ.

For this target, default to one heavy conversion at a time, file-backed pipelines, bounded temporary storage, downsampled previews, and clear warnings before a long/high-resolution video job. Do not build the user experience around a recent flagship device.

---

## 2. What the existing FormatShift repository actually contains

The inspected `main` tree is a **web application plus a server**, not an Android project:

- Frontend: React 19, TypeScript, Vite 8 and Tailwind CSS 4.
- Backend: Node.js and Express 5.
- Media engine: FFmpeg invoked by the backend for selected conversions.
- Browser-side engines: Canvas/Web Audio/browser APIs for selected conversions.
- Queue, previews, history, settings, guide and code snippets are React components and hooks.

The repository has no native Android Gradle project, Kotlin application module, Android manifest, or Android FFmpeg AAR. A GitHub import therefore does not convert it automatically. AI Studio must create a **new Android Kotlin project** while using the imported tree as reference material.

### Existing source files to treat as the behaviour contract

| Existing source | What it owns | Android migration treatment |
|---|---|---|
| `src/core/conversionRegistry.ts` | Source formats, targets, engine and per-source exclusions | Port to a Kotlin registry and test it |
| `docs/format-matrix.md` | Generated 216-pair matrix | Use as migration target and comparison fixture |
| `src/utils/detect.ts` and `src/utils/converter.ts` | File recognition and conversion dispatch | Reimplement detection/routing in Kotlin |
| `src/utils/convertImage.ts` | Browser image transforms | Port behaviour to Android image APIs / local FFmpeg |
| `src/utils/convertAudio.ts` | Web Audio WAV conversion | Reimplement with a local audio engine |
| `src/utils/convertData.ts` | JSON/CSV/TSV/XML/YAML and text conversions | Port to pure Kotlin and use parser tests |
| `src/hooks/useConversionQueue.ts` | Queue, progress, cancellation, batch conversion and history integration | Rebuild using ViewModel, coroutines/Flow and a local job runner |
| `src/components/` | Existing user flows and UI states | Recreate with native Compose components |
| `src/utils/historyCleanup.ts` | History metadata / temporary URL cleanup rules | Port local metadata and lifecycle rules; do not persist dead URI assumptions |
| `src/utils/zipPolicy.ts` | 400 MiB uncompressed ZIP limit | Preserve initially, but use stream-based ZIP creation |
| `server/convert.ts`, `server/ffmpeg/` | FFmpeg argument construction and server media pipeline | Study as conversion reference; do not ship server code |
| `server/upload.ts` | Backend upload validation and category limits | Not an Android limit; derive local safety policy independently |
| `design-system/formatshift/MASTER.md` | Brand tokens and design system | Preserve FormatShift visual identity in native Material 3 |

### Existing FormatShift format contract

The repository's generated matrix reports **216 advertised pairs**: 77 browser-engine pairs, 139 server-engine pairs and 6 exclusions.

| Category | Accepted sources | Advertised targets | Important constraints |
|---|---|---|---|
| Images | PNG, JPG, JPEG, WEBP, GIF, BMP, ICO, SVG, AVIF | JPG, JPEG, PNG, WEBP, SVG, GIF, BMP, ICO, AVIF | SVG source cannot target GIF, BMP, ICO or AVIF in the current registry. Browser path handles JPG/JPEG/PNG/WEBP/SVG; server path handles GIF/BMP/ICO/AVIF. |
| Audio | MP3, WAV, OGG, AAC, M4A, FLAC, WEBA | WAV, MP3, OGG, AAC, M4A, FLAC | Current browser engine handles WAV; server path handles MP3/OGG/AAC/M4A/FLAC. |
| Video | MP4, WEBM, MOV, AVI, MKV, FLV | MP4, WEBM, MOV, MKV, AVI, GIF, plus MP3, WAV, OGG, AAC, M4A, FLAC extraction | All current video outputs route to server. Video-to-audio removes the video stream. |
| Data | JSON, CSV, TSV | JSON, CSV, TSV, XML, YAML | XML/YAML are output-only in the current registry. |
| Documents | TXT, MD, HTML, HTM | TXT, MD, HTML | HTML/HTM to Markdown is excluded. |

**PDF is unsupported** in the current product. Do not quietly add PDF or Office features as part of this migration.

### Existing SVG behaviour is narrower than the label suggests

The current browser image converter produces SVG output by embedding a PNG data URL inside an SVG `<image>` element. That is a raster image wrapped in an SVG container, not a newly traced/vectorized drawing. The Android app must not describe this as vectorization. Either preserve the existing wrapper behaviour and label it honestly, or define and test a genuinely different SVG workflow as a separate feature.

---

## 3. Existing Android applications reviewed

These projects were selected because they demonstrate relevant engineering patterns, rather than because they share FormatShift's exact feature list. The repository README, architecture/support documentation, build configuration or release information was inspected. They are reference material, not code to copy wholesale.

### 3.1 ZenConverter — strongest overall local-first reference

Repository: https://github.com/Jasonzhu1207/ZenConverter  
Architecture: https://github.com/Jasonzhu1207/ZenConverter/blob/main/docs/architecture.md  
Support matrix: https://github.com/Jasonzhu1207/ZenConverter/blob/main/formats/support-matrix.md  
Latest release inspected: v0.2.6, 21 November 2026.

**What is useful:**

- Native Kotlin + Jetpack Compose.
- The UI describes a task; it does not perform conversion itself.
- A conversion registry routes tasks to separate engines.
- Storage Access Framework is the normal file-access path.
- A task queue and foreground service support longer operations.
- Native Android and FFmpeg compatibility paths are kept separate.
- The support matrix labels routes Stable, Beta, Experimental, Planned or Unsupported and records limits instead of claiming universal support.
- The project says stable routes are verified on physical devices.

**Measured release reference:** the v0.2.6 arm64 APK asset returned by GitHub Releases was 43,642,524 bytes (about 41.6 MiB). This is a real release asset size, not a FormatShift size prediction.

**Caution:** ZenConverter's application source is AGPL-3.0. Do not copy its source code into FormatShift unless you have reviewed and accepted the licence obligations. Use its architectural ideas and public support-matrix discipline instead. Its APK also includes functionality beyond this project's lightweight scope, including Office/PDF and optional AI/model features; do not copy those features or their dependencies.

**FormatShift lesson:** adopt a registry-driven engine router, SAF-first file access, real-device route verification and explicit per-pair status labels.

### 3.2 Video Converter — focused offline media reference

Repository: https://github.com/jcv99/Video-Converter  
Latest release inspected: v0.2.0, 15 November 2026.

**What is useful:**

- On-device FFmpeg/LAME processing with no remote conversion service.
- Android file picker, share/open-with entry, batch handling and output folder selection.
- Foreground notification for lengthy work.
- Retry of unfinished files and an output journal that preserves completed results.
- Test guidance that checks generated files with FFprobe, rather than trusting an FFmpeg exit code alone.
- The project documents codec, input and output limits.

**Measured release reference:** the v0.2.0 APK asset returned by GitHub Releases was 30,496,805 bytes (about 29.1 MiB). It is a narrower audio conversion/extraction application, so it is not directly comparable to a universal converter.

**Caution:** the application source is GPL-3.0. Do not copy its application code unless the licence implications are accepted.

**FormatShift lesson:** use an output journal, persist queue state carefully, recover interrupted batches, and validate real media streams and output containers.

### 3.3 ImageToolbox — image UX and processing reference

Repository: https://github.com/T8RIN/ImageToolbox  
Licence: Apache-2.0.  
Release inspected: 4.3.0-rc03, 23 November 2026 (a prerelease, not a stable release).

**What is useful:**

- A large Kotlin/Compose image workflow.
- Batch processing, format conversion, filters, crop, metadata and image export.
- An Apache-2.0 source licence is more permissive than the GPL/AGPL references above, subject to preserving notices and reviewing each dependency.

**Caution:** this is deliberately feature-rich and its release assets are very large: the FOSS arm64 prerelease APK was listed at roughly 123 MiB, and the universal variants were larger. Optional OCR/background-removal models and broad filters increase size and memory needs. Do not use its size or dependency footprint as FormatShift's target.

**FormatShift lesson:** copy the image workflow concepts, not the 600+ feature scope, AI model stack, or its large dependency set.

### 3.4 FFmpegGUI — useful separation of conversion core and Android adapters

Repository: https://github.com/marcomorosi06/FFmpegGUI

Its documented module direction is `:app -> :media -> :core`:

- `:core`: pure Kotlin request types, command generation, output naming and tested conversion workflow.
- `:media`: Android implementations for FFmpeg, media probing and file staging.
- `:app`: Compose UI, ViewModel and dependency wiring.

The project documents FFmpegKitNext source builds and Media3 playback. It is a useful modularity reference, but it is not a lightweight baseline: its README includes local AI/ONNX components and GPL codec dependencies; its release status should be checked before relying on it as a production reference.

**FormatShift lesson:** keep request/registry logic platform-independent and isolate the Android/NDK media adapters. Avoid importing AI or speech components.

### 3.5 LibreMediaConverter — useful modern routing and test patterns, not a direct base

Repository: https://github.com/JMR-dev/LibreMediaConverter

Its README describes a router between AndroidX Media3 Transformer and FFmpeg, device codec profiles, remux/stream-copy planning, a durable queue and instrumented tests that validate actual output files and selected engines. It also explains the difference between MediaCodec hardware encoding, GPU shader effects and CPU software encoding.

**Cautions:** the project README describes it as working but unreleased and requires Android 13+ (API 33), so it does not meet the user's previously identified Android 11 Vivo target. Its APK licensing is GPL-3.0 due to the bundled FFmpeg build even though its application source licence is MIT. Use the technical explanations and test approach, not the project as a drop-in starter.

**FormatShift lesson:** build a device-aware capability planner and test which engine actually ran; do not infer hardware support from a codec name.

### 3.6 FrameDroid — explicitly not selected

FrameDroid uses React Native/TypeScript for its UI and Kotlin native modules for some operations. It is not a pure Kotlin/Jetpack Compose implementation, so it is not suitable as the foundation for this requirement.

---

## 4. Android platform facts that constrain the format matrix

### 4.1 Built-in image codecs are not enough for FormatShift's full image list

Android's official media format documentation lists JPEG, PNG and WebP image encode/decode paths. BMP and GIF are documented as decode formats, not general platform encoders. HEIF depends on API/device support. AVIF decode is available from Android 12 (API 31) and baseline AVIF encoding from Android 14 (API 34) through MediaCodec; it is not a generic `Bitmap.compress()` path.

That matters for a likely Android 11/API 30 target: do not promise the platform will decode/encode AVIF. A local software codec or a capability-based unsupported result is required. Similarly, GIF/BMP/ICO output needs a genuine local encoder; changing the extension or MIME type is not conversion.

Official source: https://developer.android.com/media/platform/supported-formats

### 4.2 Media3 Transformer is a fast path, not a universal FFmpeg replacement

AndroidX Media3 Transformer supports media transcoding and editing using MediaCodec and OpenGL and supports Android API 23+. Its default output is standard MP4. The official format guide lists dedicated muxers for WebM, AAC, Ogg and WAV, but Transformer still relies on device MediaCodec encoder/decoder availability. Format/codec capability varies by handset.

Use Media3 where a runtime capability probe confirms the exact path, especially common MP4 H.264/AAC work. Do not route every FormatShift video or audio format to it and do not assume it can produce AVI, MKV, MOV, FLV, MP3, FLAC or all other targets without an additional engine.

Official sources:
- https://developer.android.com/media/media3/transformer
- https://developer.android.com/media/media3/transformer/supported-formats

### 4.3 FFmpeg engine choice: current options

**Official FFmpegKitNext**

- Repository: https://github.com/arthenica/ffmpeg-kit-next
- Latest official release inspected: v9.0.2, 24 October 2026.
- It is the official continuation from the original FFmpegKit project.
- Android support includes API 24+ and an Android archive generated from source.
- It does not publish ready-to-use Maven Central binaries; build the AAR locally using its documented Nix/Android toolchain workflow.
- Default build licensing is LGPL-3.0; enabling GPL-licensed libraries changes the build's licensing requirements.
- Its Android README describes SAF and memory/stream input protocols and an Android NDK build profile.

**Recommendation:** use the official source build as the preferred long-term route because the exact source, enabled codecs and build configuration can be pinned and reproduced. Build only the codecs, formats, protocols and filters required by the tested FormatShift matrix. Disable network protocols in the local build where feasible. Keep the build recipe, exact source commit, flags, hashes, native binaries and licence notices under version control.

**Community-maintained FFmpegKit AAR**

- Repository: https://github.com/ffmpegkit-maintained/ffmpeg
- Sonatype Central page inspected: https://central.sonatype.com/artifact/dev.ffmpegkit-maintained/ffmpeg-kit-full
- The listing currently shows `dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.9` and describes an LGPL-3.0 build with Android SDK 35 and 16 KB page-size support.
- This is an independent community project, not the original upstream. Its README's compatibility/security statements are project-maintainer claims that still need independent binary/configuration verification.

**Recommendation:** it can be a candidate for a quick proof-of-concept, but do not accept its claims without inspecting its actual `.so` contents, codec lists, provenance, CVE status, 16 KB ELF alignment, ABI list, licence texts and outputs on physical devices. Prefer the reproducibly built official source route for the final release if the build environment is available.

**Do not use the retired original dependency coordinates** such as `com.arthenica:ffmpeg-kit-full` from the 2025-era package line. They are stale/retired. Do not pin `latest`, a dynamic `+` version or an unverified fork.

### 4.4 Keep the FFmpeg build small and purposeful

Do not automatically use a full GPL-heavy package. Create a codec requirements table from the actual desired output formats and choose the minimal LGPL-compatible build that can cover them.

At minimum, evaluate:

- FFmpeg core demuxers/muxers/codecs for MP4/MOV/MKV/AVI/WEBM/FLV/GIF/WAV/MP3/AAC/FLAC/Ogg/M4A and required image formats.
- `libmp3lame` if MP3 encoding is required and available in the selected licence-compatible build.
- Opus/Vorbis libraries for OGG/Opus/Vorbis routes where selected.
- WebM VP8/VP9 encode support if WEBM output is required.
- AV1 image/video support for AVIF only if the APK, CPU time and memory budget make it viable.
- Image encoder support for BMP/ICO/AVIF; do not infer these from successful image decoding.

For H.264 output, prefer a tested MediaCodec hardware path where the target device supports the exact encoder profile, or a licence-reviewed software fallback. Do not silently rely on `libx264`/`libx265`: those are commonly GPL-linked in FFmpeg bundles and materially affect distribution obligations.

The FFmpeg `full` label does not mean every codec ever used by every desktop build is present. Verify the generated binary with its own `-buildconf`, `-formats`, `-codecs`, `-encoders`, `-decoders` and `-filters` outputs, then verify actual files.

### 4.5 SVG is a separate renderer decision

AndroidSVG 1.4 is documented as an Apache-2.0 Android SVG parser/renderer with substantial static SVG 1.1/1.2 Tiny support, but its latest published version is old and SVG filters are not supported. KSVG is a newer Kotlin renderer with broader stated coverage and GPU/CPU paths, but it is a much smaller, less battle-tested project and includes native SIMD paths.

Do not select a renderer from feature claims alone. Add an SVG compatibility corpus covering gradients, masks, clip paths, text, embedded images, external references, filters, malformed XML, huge dimensions and animation. Compare render correctness, CPU, peak memory and library size on the target phone. For untrusted input, forbid network/external resource loads and use secure XML parsing. If a feature is unsupported, tell the user instead of silently rendering incorrectly.

References:
- https://bigbadaboom.github.io/androidsvg/
- https://github.com/oraveczandrew/ksvg

---

## 5. Recommended native Android architecture

Use a simple, testable, low-overhead structure. Avoid excessive abstraction, dependency injection frameworks or modules that do not help testing.

```text
FormatShiftAndroid/
├── app/                     # Compose UI, navigation, ViewModels, notifications
├── core/                    # pure Kotlin domain models, registry, planner, validation
├── media-engine/            # Bitmap/MediaCodec/Media3/FFmpeg/SVG adapters
├── document-engine/         # pure Kotlin JSON/CSV/TSV/XML/YAML/TXT/MD/HTML
├── storage/                 # SAF adapters, Room, DataStore, temp/output files, ZIP
├── gradle/                  # pinned wrapper and version catalog
└── docs/                    # format matrix, support status, test evidence, licences
```

A smaller single-module project is acceptable if the AI Studio generator struggles with multi-module Gradle. Keep the interfaces between UI, conversion planning, engine adapters and storage clear even if the first build is single-module.

### Core domain types

Define typed Kotlin structures for:

- `FileCategory`, `SourceFormat`, `TargetFormat`.
- `ConversionPair` and source-specific exclusions.
- `EngineType` (platform image, Media3, FFmpeg, pure Kotlin, SVG renderer).
- `CapabilityStatus` (Stable, Beta, Experimental, Unsupported, DeviceUnavailable).
- `ConversionTask` with immutable input metadata and options.
- `ConversionState` (Queued, Preparing, Running, Completed, Failed, Cancelled).
- `ConversionProgress` with stage, percentage only when measurable, and elapsed time.
- `OutputArtifact` with URI, MIME type, bytes, extension and validation evidence.

The UI must never construct FFmpeg commands or infer supported pairs itself.

### Conversion routing

Routing should consider all of:

1. Source category and source format.
2. Target format.
3. Source-specific exclusions.
4. User options.
5. Build-time enabled codecs and format support.
6. Device runtime codec capabilities (MediaCodec encoders/decoders).
7. Memory/storage availability and a low-end-device policy.

Then choose a tested engine or return an explicit unsupported reason. Do not pick an engine only from the category name.

### Storage handling

Use `ACTION_OPEN_DOCUMENT` / Android Photo Picker where suitable and `ACTION_CREATE_DOCUMENT` for output destination. Use `ContentResolver` streams or file descriptors. Do not convert a `content://` URI into a guessed filesystem path.

For engines that require seekable paths, stage one input into app-private cache with a bounded streaming copy; do not stage an entire multi-file batch at once. For output, write to a temporary file and then stream/copy to the user-selected URI. Clean all temporary files on success, error, cancellation and startup recovery.

No broad `MANAGE_EXTERNAL_STORAGE` permission. User-selected SAF access should be the primary route. A user may choose a cloud-backed DocumentsProvider in Android's system picker; if the user requires strictly offline files, they should pick files already stored locally. The application itself must have no network permission and no upload client.

### Persistence

- Room: conversion history metadata, queue journal and output state. Keep output URIs only if the app has a valid persisted grant or can confirm the output still exists.
- DataStore: theme, preferred output folder reference where permitted, UI preferences and user defaults.
- Never persist raw media contents in Room.
- Never claim a history output is downloadable if the file was deleted or the URI grant has expired.

### Jobs and background processing

Run one heavy media conversion by default on the likely 3 GB RAM target. Allow a small bounded queue, but do not run multiple FFmpeg encodes concurrently by default.

For user-initiated long media conversion, use an appropriate foreground service and persistent notification. Android's `mediaProcessing` foreground-service type is available from API 35 and carries a six-hour-per-24-hour limit for targets on Android 15+; implement its timeout callback and stop it on all terminal paths. On earlier Android versions, retain a compatible user-visible execution path and stop explicitly. Do not use WorkManager as a blanket substitute for an active long transcoding operation; it is for deferrable/retry/maintenance work. Persist a job journal so interrupted work is clearly marked and can be restarted rather than pretending it completed.

### ZIP

Use `ZipOutputStream` and streaming input/output. Preserve the current 400 MiB uncompressed batch ceiling initially. Check free space and selected output set before starting. Do not materialize all converted Blobs or read every file fully into RAM.

---

## 6. Light-weight and low-end-device design rules

These are mandatory because of the likely Vivo Y12s 2021 target profile.

### CPU, heat and battery

- Default to one heavy media job at a time.
- Prefer MediaCodec fast paths only after checking exact encoder/decoder capabilities.
- Fall back to software FFmpeg only for routes tested on the device; show a time/heat warning for long jobs.
- Avoid high thread counts and unnecessary multipass encoding.
- Do not run AI models, OCR, super-resolution, frame interpolation, background removal, speech models or online font/model downloads in the first version.
- Never make conversion depend on a Gemini/AI API.
- Provide Cancel and clean up the subprocess promptly.

### RAM

- Stream media; don't load entire large video/audio inputs into Kotlin byte arrays.
- Decode images at target dimensions where possible; inspect bounds before allocation.
- Create small thumbnails for the queue; don't keep multiple full-resolution bitmaps alive.
- Avoid holding original + transformed + preview + export copies simultaneously.
- For GIF/image sequences, process frames incrementally and cap dimensions/frame counts with clear messages.
- Use app-private cache and cleanup policy for intermediate media.

### Storage

- Check usable cache/output disk space before staging and encoding.
- Warn that transcoding may need extra space for a temporary output alongside the input.
- Preserve originals; never overwrite them by default.
- Save to a user-selected location through SAF/MediaStore.

### APK size

Keep release native ABIs to `arm64-v8a` for the likely target if device inspection confirms 64-bit support. Keep `x86_64` for emulator/debug builds separately. If distributing through Google Play, use an App Bundle/ABI splits rather than packaging every architecture in a single universal APK.

Use R8 and resource shrinking, avoid unused transitive dependencies, and build only needed FFmpeg codecs. Set a measured size budget after the first real AAR is built; do not make up a size guarantee before then.

Measured comparison points from release assets inspected on 28 November 2026:

| App | Release asset | Size | Scope |
|---|---|---:|---|
| ZenConverter | v0.2.6 arm64 APK | 43.64 MB | Broad local converter plus additional PDF/Office and optional features |
| Video Converter | v0.2.0 APK | 30.50 MB | Narrower audio conversion/extraction product |
| ImageToolbox | 4.3.0-rc03 FOSS arm64 APK | about 123 MB | Very broad image tool with optional advanced/model features |

These are reference APK asset sizes, not apples-to-apples performance results or predictions for FormatShift. A credible first goal is to keep the arm64 build close to the compact media-converter range while preserving essential functionality, then make size/performance trade-offs based on actual codec coverage.

---

## 7. Suggested dependency baseline — verify again at build time

The following stable versions were confirmed against Android's official release pages on 28 November 2026. They are a baseline, not permission to ignore compatibility constraints. Recheck the official release notes when the real build starts; don't use preview/beta or dynamic versions without a reason.

| Component | Stable version confirmed | Use |
|---|---:|---|
| Jetpack Compose UI artifacts | 1.13.0 | Compose UI; use a consistent official BOM/version alignment |
| Room | 2.8.5 | Local history / queue journal |
| DataStore | 1.3.0 | Preferences |
| AndroidX Media3 | 1.11.1 | Playback and supported hardware media transforms |
| Navigation | 2.10.2 | Native Compose navigation if more than one destination is needed |
| WorkManager | 2.12.0 | Deferred cleanup/recovery tasks only, if needed |

Use the stable Android Gradle Plugin, Kotlin/Compose compiler integration and JDK version compatible with the AI Studio-generated project. Don't manually upgrade one toolchain component without checking the official compatibility matrix. Pin every resolved version in a version catalog/lockfile.

Official release pages:
- https://developer.android.com/jetpack/androidx/releases/compose
- https://developer.android.com/jetpack/androidx/releases/room
- https://developer.android.com/jetpack/androidx/releases/datastore
- https://developer.android.com/jetpack/androidx/releases/media3
- https://developer.android.com/jetpack/androidx/releases/navigation
- https://developer.android.com/jetpack/androidx/releases/work

---

## 8. Licensing and supply-chain requirements

The original FormatShift repository is MIT licensed. Keep the application source licence decision separate from the licences of embedded engines and libraries.

Before bundling a native codec build:

- Record exact FFmpegKitNext tag and commit.
- Save exact configuration flags and build environment/NDK version.
- Save SHA-256 hashes of all AAR and `.so` files.
- Produce the FFmpeg configuration output and codec lists.
- Include FFmpeg and third-party notices/licences in the app.
- Check whether enabling each external codec changes the FFmpeg build from LGPL to GPL.
- Do not include GPL encoders such as x264/x265 without making an explicit licence/distribution decision.
- Scan native dependencies and verify 16 KB ELF segment alignment.
- Keep a third-party software bill of materials and a reproducible build script.

Do not copy ZenConverter AGPL-3.0 or Video Converter GPL-3.0 application source into FormatShift casually. Use ImageToolbox Apache-2.0 code only where there is a clear need and all notices/attributions can be retained. The easiest path is to reuse no competitor code and implement from the documented architecture patterns.

---

## 9. Test plan — no simulated success

### 9.1 Conversion pair test corpus

Build a test fixture set with real representative source files. For every one of the 216 existing advertised pairs, record:

- input fixture and SHA-256,
- source format detected from content, not just extension,
- target format,
- planned engine,
- actual engine used,
- output existence and size,
- output container and codec detected by a local probe,
- audio/video/image stream presence as expected,
- image dimensions/frame count or media duration/streams,
- decode/open check after conversion,
- option behaviour (quality, resize, bitrate, sample rate, resolution, trim, etc.),
- runtime, peak memory, thermal/battery observations on target phone,
- status: Stable, Beta, Experimental, Unsupported.

An FFmpeg process exit code of success is not enough. Validate that the output is genuinely readable and matches the selected format/codec. For an output where Android cannot probe locally, use a separately built test harness during development; do not add a remote service to the shipped app.

### 9.2 Test devices

Minimum manual matrix:

1. Vivo V2069 / likely Y12s 2021 / Android 11 / low-RAM physical phone — primary release gate.
2. Current arm64 Android phone, Android 14+ — modern MediaCodec/AVIF capability comparison.
3. Android emulator API 30 and current stable API — regression checks (but emulator codec support is not a replacement for the physical phone).
4. Android 15+ 16 KB page-size emulator — verify all bundled `.so` files and process launch.

Record the actual handset data before deciding ABI and SDK settings:

```bash
adb shell getprop ro.product.model
adb shell getprop ro.build.version.sdk
adb shell getprop ro.product.cpu.abi
adb shell getprop ro.product.cpu.abilist64
adb shell cat /proc/meminfo
```

### 9.3 Functional and lifecycle tests

- Select one and multiple files using SAF.
- Test a `content://` URI that is not backed by a simple filesystem path.
- Test inaccessible/revoked URI grants.
- Cancel while reading, decoding, encoding, writing and ZIP packaging.
- Rotate the screen and background/reopen the app during a foreground conversion.
- Force process death and verify journal recovery marks the job incomplete, not completed.
- Fill cache/disk and verify a safe error.
- Import malformed and oversized files.
- Confirm output filename, MIME type and actual content agree.
- Confirm app uses no internet permission and produces no app-originated network requests.
- Test airplane mode with local input files.

### 9.4 Performance acceptance gates

Set numeric budgets only after benchmarking the target phone with representative fixtures. Capture:

- APK and installed size,
- cold start and idle RAM,
- peak PSS/native heap during 12–13 MP image conversion,
- peak memory and temp disk during a 720p/1080p video conversion,
- CPU temperature/thermal throttling,
- battery use per media minute,
- conversion time and output quality.

At minimum the app must remain responsive, not crash or OOM on the agreed test corpus, process one heavy job safely, and clean temporary files. If a pair is too slow or unsupported on the target device, mark it Beta/Unsupported rather than claiming it is reliable.

---

## 10. Important Android 15/Play release compatibility

Because the media engine uses native `.so` files, verify 16 KB ELF alignment for every packaged ABI. Android's current compatibility guidance says apps targeting Android 15/API 35+ on Google Play must support 16 KB page sizes on 64-bit devices; the stated update-release deadline is 1 February 2027. NDK r28+ produces 16 KB-aligned libraries by default; older toolchains need correct linker flags and prebuilt native libraries must be checked too.

Source: https://developer.android.com/guide/practices/page-sizes

Do not treat “the AAR claims 16 KB support” as a substitute for inspecting the exact native binaries inside the actual APK/AAB.

---

## 11. Google AI Studio workflow and its limits

Official Google AI Studio Build documentation describes GitHub import and a platform picker for web or native Android. Android output is Kotlin + Jetpack Compose and can be previewed in the browser-based emulator and installed on a physical device.

Official guide: https://ai.google.dev/gemini-api/docs/aistudio-build-mode

Use AI Studio for:

- importing the existing FormatShift repository as a source reference,
- auditing the TypeScript registry and conversion behaviour,
- creating the native Compose project and feature screens,
- porting pure-Kotlin document converters,
- writing tests, queue logic and storage abstractions,
- generating build files and documentation.

Do not assume AI Studio can successfully cross-compile a custom FFmpegKitNext NDK build. Official FFmpegKitNext is source-only and requires its native Android toolchain. Build the AAR in a reproducible external environment (for example, a pinned Linux/WSL or CI job), then add the verified AAR/native binaries to the Android project. Run the final Gradle build and device tests in Android Studio/CI if AI Studio's environment cannot execute the required NDK build tasks.

**Repository safety:** do not let AI Studio replace the existing `main` branch of `nishanth-kkj9/format-shift`. Create a separate repository such as `nishanth-kkj9/format-shift-android` and migrate the native source there.

---

## 12. Double-verification log

The research was performed in two distinct verification rounds before preparing the implementation specification.

### Round 1 — architecture and product research

- Read the FormatShift README, conversion registry, format matrix, frontend app, conversion queue, image/audio/data conversion code, server conversion route, upload validation and Dockerfile.
- Examined ZenConverter, Video Converter, ImageToolbox, FFmpegGUI, LibreMediaConverter and FrameDroid as comparison projects.
- Read official Android media format, Media3 Transformer, SAF, foreground-service and 16 KB page-size documentation.
- Compared the native-vs-FFmpeg engine split and identified the format/device limitations.

### Round 2 — independent verification of current facts

- Queried the GitHub repository metadata and latest release assets for the comparison apps; confirmed ZenConverter v0.2.6 (21 Nov 2026; 43,642,524-byte arm64 APK) and Video Converter v0.2.0 (15 Nov 2026; 30,496,805-byte APK).
- Rechecked the actual ZenConverter Android Gradle configuration and licence; confirmed compileSdk 36, minSdk 26, targetSdk 36 and arm64-only release filter in the inspected build file; confirmed AGPL-3.0 source licensing.
- Rechecked current official FFmpegKitNext README and v9.0.2 release date (24 Oct 2026), including that it is source-only/no published prebuilt Maven AAR.
- Independently checked the community-maintained AAR coordinate/version 8.1.9 against both its project README and Sonatype Central; treated 16 KB/security/license statements as maintainer claims requiring binary verification.
- Rechecked official current stable AndroidX releases: Compose 1.13.0, Room 2.8.5, DataStore 1.3.0, Media3 1.11.1, Navigation 2.10.2 and WorkManager 2.12.0.
- Rechecked current Android image format support, Media3 muxer/device limits, foreground media-processing service rules and the 16 KB deadline.
- Cross-checked the previously supplied Vivo V2069 detail against current Vivo India Y12s product specifications and a device model database; left the exact RAM/ABI as a handset check rather than assuming all regional variants match.

**What this verification does not claim:** The research has not built FormatShift's Android APK, compiled FFmpegKitNext for the project, tested 216 conversions on the Vivo phone, performed a legal review, or benchmarked battery/thermal performance. Those are engineering acceptance tasks, not facts that can be established from documentation alone.

---

## 13. Final engineering decision

Proceed with a **native Kotlin/Jetpack Compose, offline-first FormatShift Android project**, with:

- no WebView, React, web runtime, Node.js or Express dependency;
- no `INTERNET` permission, Firebase, analytics, ads or cloud conversion;
- a Kotlin conversion registry ported from the existing source;
- native image and document handling where appropriate;
- Media3 only for verified hardware-capability routes;
- a pinned, minimal, locally built FFmpegKitNext engine for routes that require it;
- Room, DataStore, SAF, local output storage and stream-based ZIP;
- one heavy media job at a time by default on the likely 3 GB target;
- per-pair support status backed by physical-device output tests;
- arm64-focused release build, with 16 KB alignment and complete licence notices.

The app can aspire to all 216 current conversion pairs, but the release must show only routes that have passed the Android conversion test matrix. **Correct conversion and stability take priority over a misleading “all formats supported” badge.**
