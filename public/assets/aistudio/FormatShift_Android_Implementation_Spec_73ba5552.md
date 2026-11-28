# FormatShift Android — Verified Implementation Specification

**Prepared:** 28 November 2026  
**Purpose:** Final technical brief and master implementation prompt for Google AI Studio Build (Android).  
**Research basis:** `FormatShift_Android_Research_Report.md`  
**Source repository:** https://github.com/nishanth-kkj9/format-shift  
**Source commit used for analysis:** `70b12a683c6098720b2baf9b7ed03fe1826c9d1e`

> This is an implementation specification, not a completed APK. It deliberately separates product requirements from unverified codec claims. The application is not complete until the native build and physical-device conversion tests pass.

---

# Part A — Non-negotiable product contract

Build **FormatShift Android**, a real native Android application.

The finished app must:

- Be implemented in Kotlin with Jetpack Compose and Material 3.
- Be installed as a native APK/AAB.
- Process files locally on the Android device.
- Continue to work with the device offline after installation.
- Have no website, WebView, React, React Native, Flutter, Capacitor, Cordova, Node.js or Express runtime.
- Have no remote conversion backend, remote FFmpeg service, cloud processing, Firebase, Gemini API, account requirement, analytics, ads or model/font downloads.
- Have no `android.permission.INTERNET` in the merged release manifest.
- Not upload user files.
- Not rely on the existing web application for any runtime feature.

The imported `nishanth-kkj9/format-shift` repository is a **reference source only**. Do not overwrite it, do not change its `main` branch, and do not place Android files into that web application repository's default branch. Create a separate Android repository, preferably `nishanth-kkj9/format-shift-android`.

The app should preserve the existing FormatShift branding and core workflows, but use Android-native interaction patterns.

---

# Part B — Master prompt for Google AI Studio Build (Android)

Copy the prompt below after choosing **Android** in AI Studio's platform picker and importing the existing GitHub repository for context.

```text
# FORMATSHIFT ANDROID — NATIVE, OFFLINE, LOW-RESOURCE APPLICATION

You are building a new standalone Android product called FormatShift.

SOURCE REFERENCE:
https://github.com/nishanth-kkj9/format-shift

The imported repository is the existing web product. It is NOT the target runtime and must not be copied into a web wrapper. Understand the source and create a new Android application project.

ABSOLUTE REQUIREMENTS:
1. Pure native Android: Kotlin + Jetpack Compose + Material 3.
2. No WebView, HTML/CSS/JavaScript, React, React Native, Flutter, Capacitor or Cordova.
3. No Node.js, Express, remote API, web host or cloud processing.
4. No Firebase, Gemini API, analytics, advertisements, account system or external model downloads.
5. No INTERNET permission in the final merged Android manifest.
6. All file conversion must happen locally using Android platform APIs, pure Kotlin and locally packaged native codec libraries.
7. Do not upload, sync or transmit user-selected file contents.
8. Runtime operation must be possible in airplane mode using files available locally on the device.
9. Do not declare a format supported until the engine produces a valid output that passes the test plan.
10. Never create fake results, change extensions without conversion, or report success when a file is missing or invalid.

## 1. First inspect the imported source

Read the following source and all relevant callers/tests:

- README.md
- package.json
- src/core/conversionRegistry.ts
- docs/format-matrix.md
- docs/ui-ux-review.md
- design-system/formatshift/MASTER.md
- src/App.tsx
- src/types.ts
- src/hooks/useConversionQueue.ts
- src/utils/detect.ts
- src/utils/converter.ts
- src/utils/convertImage.ts
- src/utils/convertAudio.ts
- src/utils/convertData.ts
- src/utils/metadata.ts
- src/utils/historyCleanup.ts
- src/utils/zipPolicy.ts
- relevant files under src/components/
- server/convert.ts
- server/ffmpeg/
- server/upload.ts

The web server implementation is reference material only. Do not include or call it from Android.

Produce a short audit summary and a source-to-Kotlin mapping before creating the full implementation. Do not ask the user to restate the features already in the source.

## 2. Android toolchain and dependencies

Use the stable Android Gradle Plugin, Gradle, Kotlin and Compose compiler versions compatible with the current AI Studio Android template. Do not select alpha/beta/preview dependencies merely because they are numerically newer. Pin all resolved versions in a version catalog/lockfile.

Research-verified stable AndroidX baselines as of 2026-11-28:
- Compose artifacts: 1.13.0 stable; use a consistent official Compose BOM/version alignment.
- Room: 2.8.5.
- DataStore: 1.3.0.
- Media3: 1.11.1.
- Navigation: 2.10.2 if multi-destination navigation is required.
- WorkManager: 2.12.0 only for deferrable cleanup/recovery work; do not use it as a substitute for an active user-visible media conversion.

Recheck official AndroidX release pages at build time and confirm all modules agree on API/AGP/JDK requirements.

Set minSdk to 26 unless a required pinned engine forces a higher level. The user's previously supplied handset code V2069 appears to map to Vivo Y12s 2021 / Android 11. Confirm the real device's Android API, RAM and supported ABI before fixing the final release ABI. Do not assume device variants are identical.

## 3. Architecture

Use a testable, lightweight architecture. Avoid unnecessary libraries and service layers.

Suggested packages/modules:

- app: Compose screens, navigation, ViewModels, theme, notifications and application lifecycle.
- core: pure Kotlin domain models, conversion registry, capability planner, format detection contracts, job state and validation.
- media-engine: Android Bitmap/MediaCodec/Media3 adapters, SVG renderer adapter and local FFmpeg adapter.
- document-engine: pure Kotlin JSON, CSV, TSV, XML, YAML, TXT, Markdown and HTML converters.
- storage: SAF adapters, temporary files, output saving, Room history, DataStore and streaming ZIP.

If a multi-module Gradle project makes AI Studio generation fragile, start single-module but preserve these package boundaries. Do not create modules that have no actual purpose.

Use MVVM, Kotlin coroutines and StateFlow. UI code must never build FFmpeg commands or make conversion capability decisions.

## 4. Port the FormatShift conversion registry

The source project currently advertises 216 source-to-target conversion pairs, with 77 browser-engine pairs, 139 server-engine pairs and 6 exclusions. Port the exact contract into a Kotlin registry. The original server engine labels must be replaced with actual Android engine availability.

Existing categories and formats:

IMAGES
Sources: PNG, JPG, JPEG, WEBP, GIF, BMP, ICO, SVG, AVIF.
Targets: JPG, JPEG, PNG, WEBP, SVG, GIF, BMP, ICO, AVIF.
Current source exclusions: SVG -> GIF, BMP, ICO, AVIF.

AUDIO
Sources: MP3, WAV, OGG, AAC, M4A, FLAC, WEBA.
Targets: WAV, MP3, OGG, AAC, M4A, FLAC.

VIDEO
Sources: MP4, WEBM, MOV, AVI, MKV, FLV.
Targets: MP4, WEBM, MOV, MKV, AVI, GIF, MP3, WAV, OGG, AAC, M4A, FLAC.

DATA
Sources: JSON, CSV, TSV.
Targets: JSON, CSV, TSV, XML, YAML.

DOCUMENTS
Sources: TXT, MD, HTML, HTM.
Targets: TXT, MD, HTML.

Preserve the exclusions:
- PDF is unsupported.
- XML and YAML are output-only data formats.
- HTML/HTM -> Markdown is unsupported.
- SVG sources must not be sent to FFmpeg because that path is not supported by the existing source architecture.

Do not mark every pair Stable just because it exists in the old registry. Create a Kotlin test that compares the new registry with the old conversion contract, then add an Android runtime capability layer. Each pair must have a status: Stable, Beta, Experimental, Unsupported, or DeviceUnavailable.

If an old pair cannot yet be implemented reliably on Android, preserve it in the audit matrix but show a truthful unsupported/experimental reason in the UI until the implementation passes real tests.

## 5. Local media engine strategy

Use a conversion router that can select one of the following local engines:

A. Android image engine
- Bitmap/BitmapFactory/ImageDecoder for supported formats and image manipulation.
- Bounds-first decoding and downsampling.
- JPEG, PNG and WebP operations through supported Android APIs.
- Check device/API support before HEIF/AVIF paths; do not assume all devices have the same codec implementation.

B. Android Media3 / MediaCodec engine
- Use Media3 Transformer for exact device-supported operations, especially common MP4/H.264/AAC transformations, trimming, scaling and related operations.
- Query available decoder/encoder capabilities at runtime.
- Media3 default output is MP4; alternate muxers require their dedicated support and must be validated.
- Do not claim it is a general replacement for FFmpeg or that all formats can be encoded on every device.
- Include Media3 playback components only for actual previews; avoid adding unnecessary player modules.

C. Local FFmpeg engine
- Preferred long-term engine reference: official arthenica/ffmpeg-kit-next, pinned to a reviewed source tag/commit.
- The official FFmpegKitNext release is source-only and does not provide a ready-to-use Maven Central AAR. Build the AAR and native libraries in a reproducible external NDK/Nix/CI environment, then integrate the verified local AAR into this Android project.
- Do not use retired original com.arthenica:ffmpeg-kit-* artifacts.
- Do not add an unverified dynamic Maven dependency or a dependency labelled latest.
- A community-maintained AAR may be evaluated for development, but verify its source, exact binary, codec list, licence, security status, ABI and 16 KB ELF alignment before any release.

Create a deliberately trimmed, local FFmpeg build. Disable network protocols where feasible. Enable only the demuxers, muxers, encoders, decoders, parsers, filters and external libraries actually required by the conversion test matrix. Do not bundle unnecessary TLS, font, subtitle, AI or network features.

Do not automatically enable GPL codecs. Review every dependency's licence. Do not enable x264/x265 or other GPL components without an explicit distribution/licence decision. Include third-party licence notices and the exact FFmpeg build configuration.

The FFmpeg build must be generated for arm64-v8a for the likely user's phone. Build x86_64 separately for emulator tests if needed. Verify every native .so file and ABI included in the final APK/AAB.

D. Pure Kotlin document/data engine
- Port the actual conversion logic from src/utils/convertData.ts.
- Implement CSV quoted fields, escaped quotes, multiline values, delimiters and TSV behavior.
- Preserve JSON/CSV/TSV/XML/YAML conversion semantics.
- Preserve TXT/Markdown/HTML behavior and HTML->Markdown rejection.
- Do not silently treat arbitrary text as CSV or JSON.
- Add parsing, round-trip and malformed-input tests.

E. SVG engine
- Evaluate AndroidSVG and KSVG using a real compatibility corpus before selecting one.
- Compare supported SVG features, correctness, APK size, peak memory and CPU on the target phone.
- Reject external resource/network references and unsafe XML features.
- Preserve the existing SVG output semantics honestly: the existing web code wraps a raster PNG inside SVG; it does not vectorize. If this behavior is retained, label it as an embedded-raster SVG wrapper, not vector conversion.
- If a true SVG path is unsupported, show a precise error.

## 6. Device-specific runtime capabilities

At runtime, inspect device-supported MediaCodec decoders/encoders and the available FFmpeg build codecs.

Build a capability planner with these inputs:
- source format and category,
- output format,
- selected conversion options,
- built FFmpeg codec/format availability,
- MediaCodec hardware/software capabilities,
- Android OS API level,
- estimated decoded memory requirement,
- free temporary storage,
- current job count.

The planner must return the engine, actual support status and an explanation. Do not display unsupported target options.

For the likely 3 GB RAM / Snapdragon 439 phone:
- Default to one media conversion at a time.
- Avoid parallel FFmpeg jobs by default.
- Use file-backed input/output and bounded buffers.
- Decode large images at output size where possible.
- Keep only small queue thumbnails in memory.
- Process animated image/video frames incrementally.
- Check free storage before staging or encoding.
- Provide a warning for long/high-resolution software encodes.
- Cancel and release resources promptly.
- Do not ship AI/ONNX models or advanced filters in the first version.

Do not invent a universal 50 MB/100 MB input cap from the old server. The Android app needs a local device-aware size policy based on storage, decoded memory and measured behavior.

## 7. Local file access and output

Use Android Storage Access Framework / Activity Result APIs:
- ACTION_OPEN_DOCUMENT for file selection.
- ACTION_CREATE_DOCUMENT for output creation.
- ACTION_OPEN_DOCUMENT_TREE only if folder workflows are genuinely required.
- Photo Picker may be used for images/videos where it fits the UX.

Use ContentResolver, ParcelFileDescriptor and streams. Never assume a content URI is a filesystem path. Persist URI access only when appropriate and handle revoked/unavailable permissions.

For an engine that requires a seekable local path, copy only one task at a time to app-private cache with a bounded stream. Write outputs to a temporary path, validate them, then stream to the selected output URI. Preserve the original by default.

Use no MANAGE_EXTERNAL_STORAGE permission. Avoid broad READ_MEDIA permissions unless a documented use case cannot be implemented with picker/SAF.

No app network permissions or network client. A cloud-backed DocumentsProvider is external to the app; users who require strict offline operation should pick files already available locally on-device.

## 8. Queue, progress, cancellation and background handling

Each ConversionTask must keep:
- stable task ID,
- source URI and persisted access details when available,
- source name/extension/format/category,
- file size and safe metadata,
- target format,
- conversion options,
- selected engine and capability status,
- state,
- measurable progress/stage,
- error reason,
- output URI/name/MIME/size only after validation.

States: Queued, Preparing, Running, Completed, Failed, Cancelled, Unsupported.

Support individual conversion, batch conversion, retry, cancel, remove and clear. A failure in one task must not corrupt other tasks. Never send duplicate jobs.

Default media concurrency: 1 heavy task at a time. Document conversions can use a small bounded worker pool if tested.

Use a visible notification/foreground service for a long user-started media operation. On API 35+ use the `mediaProcessing` foreground service type and implement the six-hour timeout/clean stop behavior; do not claim the process survives every force-stop or device kill. Persist a conversion journal and mark interrupted tasks as interrupted/failed so the user can retry. Do not pretend they completed.

Do not use WorkManager as a blanket replacement for active media foreground work. Use it only for eligible deferrable cleanup/recovery tasks.

## 9. Conversion features and settings

Preserve actual option gating from the source project.

IMAGE
- Quality only for targets that honor it.
- Max width/height and aspect ratio.
- Rotation and horizontal/vertical flip.
- Grayscale.
- Background colour.
- Brightness, contrast and saturation from -100 to +100 with 0 neutral, only where the selected engine actually implements them.
- Existing social presets only if their exact dimensions/format semantics are ported and tested.

AUDIO
- Bitrate only where the selected encoder supports it.
- Sample rate.
- Mono/stereo channels.
- Volume.
- Trim start/end where implemented.

VIDEO
- Resolution.
- FPS.
- Mute audio.
- Only expose controls the selected engine honors.

VIDEO-TO-AUDIO
- Extract actual audio stream.
- Do not show irrelevant video geometry/fps/mute controls.
- Report a clear error if there is no audio stream.

DATA/DOCUMENTS
- Delimiter.
- Pretty print.
- Indentation.

Do not add arbitrary controls solely to fill the design.

## 10. Previews

Provide real previews from local output files:
- Image: original/converted comparison, dimensions, file size and supported zoom.
- Audio: real local playback, duration and playback position.
- Video: real local playback, duration and relevant metadata.
- Data/document: actual converted content in a readable preview.

Do not keep huge decoded media objects alive after closing the preview. Use bounded/downsampled previews. If a format cannot be previewed by Android's media stack, say so without claiming the conversion failed if the output itself is valid.

## 11. Local history and ZIP

ROOM:
- Store history/task metadata, timestamps, source/target labels, output reference and verified output details.
- Persist only real output references.
- Handle missing files or expired URI grants honestly.

DATASTORE:
- Theme, settings and user preferences.

ZIP:
- Use Java ZipOutputStream and stream each output file into the archive.
- Preserve the existing 400 MiB total uncompressed selected-output policy initially.
- Check storage space.
- Never read all files into memory simultaneously.
- Support progress, cancel, completed and failed states.

## 12. Screen inventory

Create a native, responsive Android UI using these design states:

01 — Workspace — Empty State
02 — Workspace — Mixed Conversion Queue
03 — Conversion Queue — Processing, Completed & Failed States
04 — Conversion Options — Image Settings
05 — Conversion Options — Audio, Video, Data & Document Settings
06 — Preview — Image Comparison
07 — Preview — Audio, Video, Data & Document
08 — Conversion History — Populated State
09 — Format Selection Guide
10 — Developer Code Snippets
11 — Conversion Queue — Unsupported File Error State
12 — Conversion History — Empty State
13 — Workspace — No Results for Selected Category
14 — Conversion Queue — Local Processing State
15 — Batch Export — ZIP Download States

These are app destinations, dialogs, sheets and queue states where appropriate, not 15 separate Activities.

Use FormatShift's slate/indigo identity from design-system/formatshift/MASTER.md. Preserve the existing look while adapting layout to Android touch targets, system bars, predictive Back, compact screens and accessibility.

## 13. Security and reliability

- No `INTERNET` permission in the merged release manifest. Inspect the final merged manifest, not only the source manifest.
- No external URL fetches from SVG, HTML, Markdown previews or file metadata.
- Treat files as untrusted input.
- Avoid command injection: build FFmpeg arguments as argument arrays where the library API allows it; never concatenate untrusted filenames into shell commands.
- Bound archive extraction, frame counts, image dimensions, parser depth, temporary file size and job concurrency.
- Handle corrupt/truncated files and invalid conversion options.
- Clean temporary files on success, failure, cancellation and application restart recovery.
- Preserve originals; do not overwrite source files silently.
- Include complete OSS notices and FFmpeg build config.

## 14. Tests and acceptance gates

Create tests in layers:

A. Pure Kotlin unit tests:
- registry/source exclusions,
- file-type detection,
- conversion router/capabilities,
- CSV/TSV/JSON/XML/YAML/Markdown/HTML converters,
- options validation,
- task state transitions,
- ZIP policy and streaming behavior.

B. Native engine tests:
- actual image encoders/decoders,
- actual FFmpeg codecs/muxers/filters,
- actual MediaCodec capabilities,
- exact source-to-target route tests.

C. Physical device tests:
- primary low-end Vivo V2069 if confirmed,
- at least one newer Android phone,
- Android API 30 emulator and current stable emulator,
- 16 KB page-size test environment for native binaries.

For each advertised conversion pair, validate:
- output exists,
- extension and MIME are correct,
- output is genuinely decodable/readable,
- container and codec are correct,
- expected streams/dimensions/duration/frame count are present,
- options take effect,
- actual engine matches the planner,
- file is saved and can be reopened.

Do not use a mocked success result for any release acceptance. Test airplane mode with local files. If the app cannot build FFmpegKitNext in AI Studio, report the native build prerequisite and provide a reproducible external AAR build script rather than inventing a fake engine.

## 15. Build/release requirements

- Build debug APK and release APK/AAB.
- Arm64 release ABI if the target device reports a 64-bit ABI; include x86_64 for emulator/debug only as needed.
- R8/resource shrinking enabled for release after keep rules are tested.
- Verify every native library's 16 KB ELF alignment and APK/AAB native library packaging.
- Verify app manifest has no INTERNET permission.
- Include third-party notices, exact dependency versions and source/build hashes.
- Keep the original web repo unchanged; export Android source to a separate repository.

Final report must distinguish:
- built and tested features,
- implemented but not device-tested features,
- beta/experimental routes,
- unsupported pairs and exact reason,
- APK/AAB size and target-device PSS/performance observations,
- external FFmpeg AAR build steps if required.

Do not call the app complete just because the Compose UI builds. Complete means offline conversions have passed the real output test matrix on the target phone.
```

---

# Part C — Separate native FFmpeg build task

Google AI Studio may be able to generate Kotlin and Gradle integration code but may not be able to run the complete FFmpegKitNext Nix/NDK cross-build. Treat native codec compilation as a separate, reproducible engineering task.

Ask the coding agent or build environment to:

1. Pin the official `arthenica/ffmpeg-kit-next` tag and commit selected after this specification.
2. Pin Nix, Android NDK, CMake and build tools.
3. Produce only `arm64-v8a` for the target release and `x86_64` for emulator tests if required.
4. Start with LGPL-only features and a minimal set of codecs/muxers/demuxers needed by the FormatShift route matrix.
5. Disable network protocols for the local-only app where supported by the build configuration.
6. Record build flags, source hashes, output AAR hash and all native `.so` hashes.
7. Generate `-buildconf`, `-formats`, `-codecs`, `-encoders`, `-decoders`, and `-filters` evidence for the AAR.
8. Check native ELF alignment and 16 KB page-size compatibility.
9. Run a small binary smoke test for each required encode/decode path.
10. Add the AAR and license notices to the Android project; no runtime download.

If the selected build cannot implement a particular conversion pair, do not claim the pair is supported. Update the capability matrix and user-facing Format Guide.

---

# Part D — Recommended staged implementation order

Do not attempt to generate all features and all codecs in a single giant code-generation step. Use the following gates:

## Stage 0 — Imported source audit

- Verify the source commit.
- Produce the 216-pair source contract in a machine-readable Kotlin/JSON test fixture.
- Map existing options and test cases.
- Do not change the web project.

**Gate:** source map reviewed; unsupported cases and SVG behaviour documented.

## Stage 1 — Native shell and file handling

- Create Compose app, theme, navigation, SAF picker, task model and queue UI.
- Implement file type detection from magic bytes/MIME/extension with validation.
- Implement local cache and output saving.
- Create Room/DataStore schema.

**Gate:** select multiple local files, display correct details, save a test file and operate with no internet permission.

## Stage 2 — Pure Kotlin document/data engine

- Port JSON, CSV, TSV, XML, YAML, TXT, Markdown and HTML.
- Build parser/serializer edge tests.

**Gate:** round-trip and malformed-file tests pass.

## Stage 3 — Native image engine

- JPEG, PNG, WebP decode/encode.
- Resize, aspect ratio, rotate, flip, grayscale, background, quality and supported colour settings.
- Compare SVG engines and define tested SVG subset.
- Add actual BMP/GIF/ICO/AVIF codec paths only after AAR/renderer evidence exists.

**Gate:** image fixtures pass on the primary handset without OOM.

## Stage 4 — Local FFmpeg integration

- Build the pinned local AAR outside AI Studio if required.
- Integrate argument-array API, task cancellation, progress, temporary file cleanup and local probing.
- Run single-file audio and video conversions.

**Gate:** offline audio/video test files decode and report correct codecs/streams.

## Stage 5 — Format matrix completion

- Add all feasible source-to-target pairs.
- Separate hardware and software paths.
- Use per-pair device capability statuses.
- Add automated fixture-driven verification.

**Gate:** no unsupported pair appears as Stable.

## Stage 6 — Queue, background work, history and ZIP

- Add persistent job journal, foreground execution, notifications, cancellation/recovery.
- Implement streaming ZIP and 400 MiB policy.

**Gate:** process death/cancellation/disk-full tests behave honestly; no stale success state.

## Stage 7 — Performance/security/release audit

- Benchmark target handset.
- Inspect merged manifest and ensure no INTERNET permission.
- Check native library licenses and 16 KB alignment.
- Test airplane mode.
- Produce APK/AAB and source archive.

**Gate:** physical-device evidence included in final report.

---

# Part E — Release acceptance checklist

The app can be described as **standalone and offline** only after all are true:

- [ ] Native Kotlin/Compose app; no WebView or web runtime.
- [ ] No Node/Express runtime or remote conversion endpoint.
- [ ] No `INTERNET` permission in merged release manifest.
- [ ] All conversion engines packaged locally; no runtime engine download.
- [ ] Input selection works with Android SAF and content URIs.
- [ ] Original files are not overwritten by default.
- [ ] Data/document conversion tests pass.
- [ ] Every Stable media pair has a real device-verified output.
- [ ] MediaCodec paths are capability-probed and have safe fallbacks.
- [ ] FFmpeg command arguments are safely constructed and cancellable.
- [ ] One-heavy-job default works on the target low-RAM handset.
- [ ] History records actual outputs; missing files are detected.
- [ ] ZIP export is streamed and respects the cap.
- [ ] Cancellation and process-death recovery do not fake completion.
- [ ] App works in airplane mode with locally stored source files.
- [ ] Exact APK/AAB size is recorded.
- [ ] Peak PSS, storage usage, CPU/thermal behaviour and conversion time are recorded on the target phone.
- [ ] All native libraries are 16 KB page-size compatible.
- [ ] All third-party licences and FFmpeg build details are included.
- [ ] Existing `format-shift` web repository remains unchanged.

**Final release rule:** If a route is too slow, too memory-intensive or codec-incompatible on the target phone, label it Beta/Experimental/Unsupported for that device. Never sacrifice correctness to preserve a 216-pair marketing number.
