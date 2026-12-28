# FormatShift: Accurate File Detection, Dynamic Supported-Format Filtering, and Conversion Integrity

**Prepared:** 28 December 2026  
**Repository audited:** `nishanth-kkj9/format-shift`  
**Audited branch / commit:** `main` / `fc077523cf771b5fa8532b1fa1512f27e0695f68`  
**Target implementation environment:** Existing Google AI Studio Build project, native Android / Kotlin / Jetpack Compose  
**Document purpose:** Research brief, current-code audit, architecture proposal, phased implementation plan, and reusable one-phase-at-a-time prompt for Google AI Studio.

---

## 0. Read this first: how to use this document with Google AI Studio

This roadmap is intentionally divided into independent phases. Do **not** ask Gemini to implement the entire roadmap in one response.

1. Open the existing FormatShift Android project in Google AI Studio Build mode. Use the existing GitHub-imported project or import `nishanth-kkj9/format-shift` from GitHub. Keep the project native Android with Kotlin and Jetpack Compose; do not create a replacement web app.
2. Create and use a dedicated Git branch, for example `feature/accurate-format-capability-filtering`. Do not do this work directly on `main`.
3. Copy the **Reusable phase prompt** in Section 2 into Google AI Studio. Initially leave `CURRENT_PHASE = PHASE 0`.
4. Gemini must complete only that phase, run the phase's verification steps, report exact results, and stop. Review the changes and commit/sync them before moving on.
5. For the next phase, send the same prompt again and change only `CURRENT_PHASE = PHASE 1`. Continue the same way through Phase 7.
6. If a phase is blocked, do not silently skip it. Ask Gemini to report the blocker and the evidence. Fix the blocker before advancing.

Google AI Studio's official Build-mode documentation describes importing an existing GitHub repository, building native Android projects with Kotlin and Jetpack Compose, syncing changes with GitHub, and exporting the project. Use those capabilities to continue the existing project rather than generating a new app: [Google AI Studio – Build apps](https://ai.google.dev/gemini-api/docs/aistudio-build-mode).

### Non-negotiable instructions for every phase

- Work on the existing FormatShift source tree. Do not replace the architecture, recreate screens, or regenerate the whole application.
- Do not add cloud conversion, analytics, telemetry, an online file-analysis API, or a runtime AI dependency. FormatShift's core promise is local/offline processing.
- Do not add FFmpegKitNext just to detect formats. The base app currently uses Android platform APIs, Media3, AndroidSVG, and pure Kotlin. Any future FFmpeg engine must be a separately justified, licensed, tested decision.
- Do not show a target format merely because it appears in a list or theoretical source-target matrix. It must have a real implemented execution route and pass the current device/source capability checks.
- Do not use filename extensions or provider MIME types as the only evidence of file type.
- Do not convert directly over the original file. Preserve source files and write outputs to a temporary/staging location.
- Never silently change the requested output format to another one when a conversion fails.
- Do not claim a build or test passed unless the command was actually executed and its exit status/result was checked.
- Do not delete existing features, tests, documentation, resources, or user data unless the current phase explicitly requires it and the reason is reported.
- Keep changes small and phase-scoped. Inspect callers before changing public APIs.
- Add or update tests with implementation changes. A source-code edit without verification is not a completed phase.
- At the end of each phase, STOP. Do not start the next phase until the user sends the next phase prompt.

---

## 1. Desired feature and definition of success

### 1.1 What the user wants

When a user selects or shares a file, FormatShift should:

1. Inspect the actual file, not just its name.
2. Identify its real format/category and relevant internal streams or content structure.
3. Check whether the file is readable and sufficiently valid to process.
4. Check which conversion engines, decoders, encoders, muxers, and required operations are available in the installed app and on the current Android device.
5. Show only output formats that have a complete, valid conversion route for that exact source file and device.
6. Hide unavailable formats instead of showing them and failing later.
7. Explain why no conversion is available when the file is unknown, damaged, encrypted/protected, or unsupported.
8. Convert to a temporary output, validate the result, and only then mark it completed and expose it to the user.

The central rule is:

> **A target format is selectable only when FormatShift can prove that the current source file can be read by an available input path and that an implemented output path can encode/mux and validate the requested target on this device.**

The app must prefer showing fewer, truthful choices over showing many theoretical choices.

### 1.2 What “supported” means

Keep these concepts separate. They are not interchangeable:

| Term | Meaning | Is it enough to show a target? |
|---|---|---|
| Recognized | A signature, parser, extension, or MIME hint suggests a format | No |
| Structurally readable | A format/container parser can read the relevant structure | No |
| Decodable | The current device/engine can decode the actual source stream or content | No, not by itself |
| Encodable | An available engine can encode the requested output stream | No, not by itself |
| Muxable | An available output container/muxer can package the requested streams | No, not by itself |
| Route-supported | An implemented path connects this source to this target with all requirements satisfied | Nearly; also check limits/options |
| Eligible now | The route is supported and this file/device has enough resources and valid options right now | **Yes** |
| Output verified | The produced file passes appropriate post-conversion structure/readability checks | Required before success is reported |

Examples:

- MP4 is a **container**, not a video codec. A file named `.mp4` can contain H.264, HEVC, AV1, AAC, or other streams. It is not enough to detect MP4 and assume the device can convert every MP4.
- 3GP is also a container. It can contain audio and/or video. Do not classify every `.3gp` file as audio or every `.3gp` file as video based solely on its extension.
- M4A and MP4 are related ISO Base Media File Format containers. The actual track types and intended output streams matter.
- An Android device exposing a MIME type in its codec list does not prove it supports every resolution, profile, level, sample rate, channel count, or bitrate for that MIME type.
- A recognized magic number is a useful hint, not proof that the complete file is intact. The `file-type` project explicitly describes signature detection as best-effort and warns that a matching magic number does not guarantee a valid, non-malformed file.

### 1.3 User experience rules

- While inspection is running, show **Checking file…** and disable conversion. Do not briefly expose unverified targets.
- On success, show the detected format and only eligible outputs.
- If extension and detected content disagree, show the actual detected type and a warning such as **File content looks like PNG, but the name ends in .jpg**. Do not trust the extension over a stronger signature/parser result.
- If the content is not recognized, show **Unknown file type** and no target formats.
- If the structure is damaged or cannot be decoded, show **File appears damaged or unreadable** and no target formats.
- If the format is recognized but no implemented route is available on this device, show **Recognized, but no compatible conversion is available on this device** and no targets.
- Explain why an individual target is unavailable in a details/reason area. Do not place unavailable targets in the selectable dropdown.
- Keep the original file unchanged. The UI should not promise lossless conversion if the route changes quality, metadata, transparency, animation, fonts, layout, or embedded content.

### 1.4 Multi-file selection rules

Use the same principle as Fileco's published Android workflow: detect each file and show only the output formats compatible with the selection.

Recommended policy:

- For multiple files in the **same conversion category**, show the **intersection** of the eligible output sets. A target is selectable only if every selected file can use it.
- If the intersection is empty, say that there is no common target for the selected files. Offer separate per-file or per-category batches rather than displaying the union.
- For files from different categories, group them by category and provide separate target selection/conversion groups, or require the user to separate them. Do not pretend that one global target list applies to every file.
- One unsupported/corrupt item must not silently make the entire batch look valid. Show its status and exclude it only with an explicit user-visible explanation.
- Recompute the intersection whenever files are added/removed or a per-file option changes.

---

## 2. Reusable phase prompt for Google AI Studio

Copy this prompt for every phase. Change only the `CURRENT_PHASE` value. The detailed scope and acceptance criteria for every phase are in Section 10.

```text
PROJECT: FormatShift Android
REPOSITORY: nishanth-kkj9/format-shift
CURRENT_PHASE = PHASE 0

You are modifying the EXISTING FormatShift Android project. Read this complete roadmap file before changing code:
FormatShift_Auto_Detection_and_Compatibility_Roadmap.md

PRIMARY OBJECTIVE
Implement accurate file-content detection and strict device-specific output-format filtering. After a file is selected, FormatShift must detect the actual content, inspect the real source structure, determine whether the installed engines and this Android device can process it, and show only output formats with a complete implemented conversion route. Damaged, unknown, protected, unsupported, or unreadable files must not receive misleading target options. Every conversion must write to staging and validate its output before it is marked completed.

GLOBAL RULES
1. Work only on the existing Kotlin + Jetpack Compose Android project. Do not create a web app or a replacement project.
2. Work only on the current feature branch. Do not push directly to main.
3. Preserve the app's offline-first behavior. Do not introduce online file upload, cloud conversion, analytics, or runtime AI calls.
4. Do not add FFmpegKitNext merely for file detection. Reuse the existing platform/native and pure-Kotlin engines unless a separately justified decision is approved.
5. Read relevant source files and callers before changing APIs. Prefer small, focused changes.
6. A format is selectable only if a complete route exists: actual source content is readable, the input path can decode/parse the required source, the output encoder and container/muxer exist, the requested options are supported, device/file resource limits are satisfied, and output validation is available.
7. Treat filename extension and ContentResolver MIME type as hints, not proof. A signature alone is also not proof that a file is intact.
8. Do not expose selectable targets before source probing is complete. Use an explicit probing state.
9. Do not silently fall back to another target or mark an invalid output successful.
10. Never overwrite or modify the source file. Convert into a task-specific staging file and publish the output only after validation.
11. Add regression tests for every new rule and bug fix.
12. Do not delete user data, existing functionality, tests, docs, or assets without a precise reason and explicit phase scope.

PHASE EXECUTION RULE
Read Section 10 and find the exact entry matching CURRENT_PHASE. Execute ONLY that phase. Do not implement, partially implement, or pre-empt later phases. If a later phase is needed, report the dependency and stop.

BEFORE EDITING
- Inspect current branch and repository state if available.
- Read the relevant current source files and tests.
- List the exact files you intend to modify and why.
- Identify any conflict with the current repository state or this roadmap.
- Do not assume stale documentation or old code paths are still active; verify callers and usages.

DURING IMPLEMENTATION
- Reuse the current project architecture and style.
- Keep new models and planner rules testable without Android UI dependencies wherever practical.
- Do not create theoretical source × target combinations. Use explicit conversion route definitions tied to actual engine support.
- Keep status/reason information available for the UI and debugging.
- Handle failures conservatively: no evidence means not selectable.

VERIFICATION
Run the commands relevant to the current phase. At minimum, use the repository's available Gradle wrapper/tasks for compile and tests. If the environment cannot run a command, say exactly why; do not report it as passed. Run git diff/checks if available. Check that unrelated functionality is unchanged.

FINAL REPORT REQUIRED
Return a concise report containing:
A. Phase completed and scope.
B. Files changed and what changed in each.
C. The exact detection/planning behavior implemented.
D. Tests added/changed.
E. Exact commands run and their real pass/fail results.
F. Known limitations or blocked checks.
G. Any risks that must be resolved before the next phase.
H. A statement that you STOPPED and did not start the next phase.

STOP CONDITION
After completing CURRENT_PHASE and reporting evidence, STOP. Do not start the next phase. Wait for the user to send the same prompt with CURRENT_PHASE changed to the next phase.
```

### How to advance phases

| Completed work | Next prompt value |
|---|---|
| Initial repair of current build | `CURRENT_PHASE = PHASE 1` |
| Phase 1 done | `CURRENT_PHASE = PHASE 2` |
| Phase 2 done | `CURRENT_PHASE = PHASE 3` |
| Phase 3 done | `CURRENT_PHASE = PHASE 4` |
| Phase 4 done | `CURRENT_PHASE = PHASE 5` |
| Phase 5 done | `CURRENT_PHASE = PHASE 6` |
| Phase 6 done | `CURRENT_PHASE = PHASE 7` |

Do not advance based only on Gemini saying “done”. Check the evidence: successful command results, tests, diffs, and where relevant a real-device test record.

---

## 3. Competitor and ecosystem research

This is a representative benchmark of relevant products and underlying conversion frameworks, not a claim that every converter application has been exhaustively inspected. Public product pages describe externally visible behavior; they do not reveal every private implementation detail. The implementation lessons below distinguish public facts from engineering recommendations.

### 3.1 Fileco – closest Android product benchmark

**Product:** [Fileco: File Converter on Google Play](https://play.google.com/store/apps/details?id=com.dolomitebyte.fileco)  
**Why it matters:** Its published workflow directly matches the requested experience.

Publicly described behavior:

- Lets users select multiple files in Android's system picker.
- Detects each file type.
- Shows only output formats compatible with the selected files.
- Supports local/on-device conversion, progress notifications, history, and user-selected output folders.
- Explicitly says target availability depends on source format, content, codec, Android version, and device.
- It says encrypted, DRM-protected, damaged, and unsupported content may be rejected.
- It also warns that conversion can change quality, metadata, transparency, or embedded content.

**What FormatShift should learn:**

1. A file's extension is not enough; its content and internal streams affect eligibility.
2. Batch choices should be common to all selected files, not a union that lets one file fail later.
3. Unsupported/damaged/protected files should have an explicit rejection state.
4. A converter should disclose that a technically successful conversion can still change file properties.
5. Local processing and user-visible history can coexist with strict capability checks.

**What is not publicly established:** Fileco's public Play listing does not provide its source code or disclose its exact detector algorithms, class structure, or internal codec-selection implementation. Do not tell Google AI Studio to copy an assumed private implementation. Reproduce the documented behavior using Android's APIs and FormatShift's engines.

### 3.2 XnConvert – separate input and output format support

**Product:** [XnConvert – batch image converter](https://www.xnview.com/en/batch-image-converter/)

Its public page distinguishes 500+ readable/input formats from around 70 writable/output formats. It also provides ordered processing actions such as resize, crop, watermark, rename, and metadata changes, and produces a report for batch processing.

**What FormatShift should learn:**

- Maintain separate reader/decoder and writer/encoder capabilities. Do not assume that being able to open a format means being able to export it.
- Make the target list depend on actual writer support, not the size of the input-format list.
- Treat conversion options as route-specific. For example, quality, transparency, animation, and resize settings should only appear when the selected output engine actually supports them.
- For batch conversion, report per-file failures rather than hiding them inside a global success message.

### 3.3 CloudConvert – explicit conversion-operation matrix

**Product/API:** [CloudConvert API – Operations](https://cloudconvert.com/docs/api-reference/operations) and [Convert Files](https://cloudconvert.com/docs/operations/convert-files)

CloudConvert exposes a list of supported operations, formats, engines, versions, and options. Its operations endpoint can filter conversion operations by `input_format`, `output_format`, and engine/version. The convert task accepts separate input and output formats, and the available parameters depend on that pair.

**What FormatShift should learn:**

- Model supported conversions as explicit **routes/operations**, not as a broad list of all possible output extensions.
- An operation should identify its engine, supported options, and source/target relationship.
- If one engine cannot execute a pair, that pair should not be advertised merely because another part of the app recognizes the format.

**Difference:** CloudConvert is an online conversion service. FormatShift should adopt the explicit operation-matrix principle, not its remote upload/backend design.

### 3.4 Convertio – validate both format support and file integrity

**Product/help:** [How to upload files](https://support.convertio.co/hc/en-us/articles/29821161467676-How-to-upload-files) and [How to perform conversions](https://support.convertio.co/hc/en-us/articles/360004386514-How-to-perform-file-conversions)

Convertio's help asks users to check that both the source format and the requested conversion are supported, and that the file is non-empty, intact, downloaded, and accessible. Its public workflow asks the user to choose an output format and then convert.

**What FormatShift should learn:**

- A supported extension does not mean the specific file is healthy.
- A zero-byte, incomplete, inaccessible, or malformed file should be rejected before the user starts a conversion.
- Conversion eligibility needs both a supported pair and file-integrity checks.

**Difference:** Convertio performs server-side conversion and requires upload/network connectivity. FormatShift should keep its on-device model.

### 3.5 FFmpeg / ffprobe – inspect actual streams and distinct input/output capabilities

**Documentation:** [FFmpeg documentation](https://ffmpeg.org/ffmpeg.html)

FFmpeg distinguishes demuxers/muxers, decoders/encoders, filters, and protocols. Its documentation provides commands/options for listing formats, decoders, encoders, and filters. The input is probed and stream selection is separate from output encoding/muxing.

**What FormatShift should learn:**

- Containers and elementary streams are different layers.
- Inspect the streams inside a video/audio container instead of inferring all details from `.mp4`, `.mkv`, or `.3gp`.
- A conversion pipeline needs both a usable input demux/decode path and a usable output encode/mux path.
- Each stream (video, audio, subtitles, data) may need an explicit policy. Do not silently drop streams or imply that they will be preserved.

**Difference:** FFmpeg's format list describes the capabilities of a particular FFmpeg build. It does not prove the Android device's MediaCodec encoders, Media3 muxers, memory, or resource limits. FormatShift's base app currently does not wire FFmpegKitNext into its runtime router.

### 3.6 Android platform APIs – the correct basis for device-specific decisions

These are the most relevant official APIs for this Android project:

- [MediaExtractor](https://developer.android.com/reference/android/media/MediaExtractor): opens media and exposes track count and each track's `MediaFormat` (including MIME and media properties).
- [MediaCodecList](https://developer.android.com/reference/android/media/MediaCodecList): enumerates device codecs and offers `findDecoderForFormat` and `findEncoderForFormat`.
- [MediaCodecInfo.CodecCapabilities](https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities): exposes format-specific support checks such as `isFormatSupported`, not just a list of MIME strings.
- [Media3 Transformer supported formats](https://developer.android.com/media/media3/transformer/supported-formats): Transformer relies on Android `MediaCodec` for encoding; output availability is limited by available encoders and the muxer being used. Standard MP4 is the default output; WebM, AAC, Ogg and WAV have separate muxer paths.
- [ContentResolver.getType](https://developer.android.com/reference/android/content/ContentResolver#getType(android.net.Uri)): provides a MIME type for a content URI, but it is provider-supplied metadata. Android's own [file information guide](https://developer.android.com/training/secure-file-sharing/retrieve-info) notes that a default FileProvider derives MIME type from the filename extension. Therefore it cannot be the sole source of truth.

**What FormatShift should learn:**

- Probe actual input track formats with `MediaExtractor`.
- Check decoder/encoder support for the actual `MediaFormat` where feasible; `supportedTypes.contains(mime)` is only a first filter.
- Check the actual Media3 output muxer path as well as the codec.
- Keep provider MIME and filename extension as hints to compare with content evidence.

### 3.7 Magic-number detection libraries – useful but not final validation

**Reference:** [sindresorhus/file-type](https://github.com/sindresorhus/file-type)

This library detects binary file types from magic numbers. Its documentation explicitly warns that magic-number detection is best-effort and does not guarantee that the file is valid or not malformed. It also notes that text formats such as TXT, CSV, SVG are not covered by binary magic-number detection.

**What FormatShift should learn:**

- Use signatures for early identification and extension/MIME conflict detection.
- Text formats require separate bounded text validation/parsing.
- A signature match should transition a file to **recognized/probing**, not automatically **ready to convert**.

---

## 4. Current FormatShift audit: what already exists and what is incomplete

Audit basis: current `main` tree at commit `fc077523...`, current README, architecture/security/matrix documents, selected implementation files, unit tests, and GitHub Actions run #10. This is a source review, not a physical-device QA run.

### 4.1 Existing foundation to preserve

FormatShift already has part of the intended feature:

- `FormatDetector.detectFromUri()` reads a header sample and performs format detection.
- `FormatDetector` checks a set of magic signatures and compares them with filename/MIME clues.
- `ConversionRegistry` contains the documented 126 source-target contract pairs and three exclusions.
- `DeviceCodecProbe` enumerates Android codec MIME types and gathers API, RAM, ABI, and cache information.
- `CapabilityPlanner` selects routes and filters targets for the current device.
- `FormatShiftViewModel.addUris()` detects selected files and fills each queue item with `availableTargets`.
- The ViewModel later extracts image/video dimensions and audio-track metadata and recalculates target options.
- `OutputValidator` performs output signature/structure checks and track checks for several media paths.
- The current UI already has per-item target selection, queue state, conversion status, and capability information.

**Do not rebuild this feature from zero.** Strengthen the detector, route model, probing, and post-validation already present.

### 4.2 Important current-code gaps

#### Gap A – unknown extension can become TXT by default

In `FormatDetector.detect()`, after image/audio/video/data detection, the document fallback treats `ext.isEmpty()` as TXT. This can classify an unknown file with no extension and no strong signature as a text document even when its contents are binary.

**Required correction:** unknown binary/ambiguous content must remain `UNKNOWN`/unsupported until a bounded text probe provides evidence that it is actually readable text. Do not default an empty extension to TXT.

#### Gap B – 3GP can be classified as audio before video

`ConversionRegistry.EXTRA_ANDROID_SOURCE_EXTENSIONS` lists `3gp` as both an audio and video alias. In `FormatDetector.detect()`, the audio branch is evaluated before the video branch. Because the signature path can also return `3gp`, a 3GP video can be identified as audio based on branch order instead of its actual tracks.

**Required correction:** treat 3GP as an ambiguous container. Parse its tracks; classify it as audio, video, or audio+video from actual track metadata. Preserve the container format separately from the track types.

#### Gap C – 512 bytes of signatures do not prove file validity

`detectFromUri()` reads a small header sample. That is appropriate as a cheap first-stage probe, but it cannot establish that the entire image/media/document is complete or decodable.

**Required correction:** create a multi-stage probe. A magic match gives recognition evidence; a real parser/decoder/track inspection gives stronger readiness evidence. If a deeper probe fails, do not show targets.

#### Gap D – device codec probing is too broad

`DeviceCodecProbe` currently stores each codec's `supportedTypes` MIME strings in `decoderMimes` and `encoderMimes`. This records that a MIME is listed, but not whether a codec supports the actual profile, level, size, frame rate, sample rate, channel count, or requested feature combination.

**Required correction:** retain MIME inventory as an initial index, then query codec capabilities and `isFormatSupported(MediaFormat)` for the inspected source/output details where the platform API allows it. Distinguish an unknown capability from a confirmed supported capability.

#### Gap E – video target planning does not inspect the full source decode route

`CapabilityPlanner.planVideo()` currently uses target-based checks. The MP4 path checks H.264 and AAC encoders, but the shown planner does not validate the actual input video/audio track decoder requirements. The GIF target is offered as a beta route without an equivalent per-source decoder capability check in that function.

**Required correction:** use the actual `MediaExtractor` track MIME formats and require a decoder for every stream the chosen route intends to process, plus a working target encoder and muxer. For GIF, require a readable/decodeable video track and validate the actual frame extraction path.

#### Gap F – image routes are not fully source/target probed

The image planner has a HEIC API-level check, but otherwise makes broad assumptions for Android image decode/encode paths. `BitmapFactory` can provide bounds evidence, but bounds-only inspection is not the same as proving that the full image decodes. Format-specific encoding behavior can also differ by Android version.

**Required correction:** preflight image content using bounded decode/sample validation; test target encoder implementation and API-level behavior; accurately label intentional limitations such as single-frame GIF and raster PNG wrapped in SVG.

#### Gap G – registry counts can be mistaken for real device support

`ConversionRegistry` exposes 126 source/target pairs. That is a contract inventory, not proof that every pair is available on every device. `CapabilityPlannerTest.auditMatrix_containsAll126NativeContractPairsAndAllRunnableOnCapableDevice()` currently asserts that every contract is runnable on a synthetic “capable” device.

**Required correction:** keep contract pairs for documentation if useful, but make the actual target list derive from explicit executable routes and per-file/device requirements. Replace the “all 126 runnable” test with positive and negative route tests that prove unavailable decoders, encoders, muxers, source streams, options, or limits remove a target.

#### Gap H – target list can appear before deeper metadata refresh completes

`addUris()` obtains initial targets from `FormatDetector`, adds the item to the queue, and then launches metadata extraction to refresh source dimensions/audio-track information and planner results. This creates a possible early state where targets are visible before the deeper probe has finished.

**Required correction:** add an explicit `PROBING` state and keep target controls disabled/hidden until all required source probes and eligibility decisions finish. A file is not `READY` while metadata or codec probing is pending.

#### Gap I – output verification can be stronger

`OutputValidator` already checks image signatures and bounds, media tracks using `MediaExtractor`, and structured JSON/XML. It should be extended to prove more than header existence:

- For images, perform a bounded actual decode/sample check after the bounds check.
- For media, validate expected tracks and, where practical, decode a sample from the output; check dimensions/duration/stream consistency.
- For GIF, inspect frame count and decode at least a frame; clearly report the app's single-frame image-conversion limitation where applicable.
- For HTML/text, validate the actual supported output structure rather than only checking that a substring exists.
- Ensure any validation failure prevents `COMPLETED` state and sharing/saving as a verified result.

#### Gap J – 10-million-character limit is bounded but not truly streaming conversion

`ConversionRouter.readTextBounded()` stops reading beyond 10 million characters, but then builds a complete String, and `DataDocumentConverter` parses/converts it in memory. This is safer than unbounded reading, but large JSON/CSV files may still consume substantial memory, especially on low-RAM phones.

**Required correction:** use conservative byte/character limits based on file category and device memory. Where the existing parser permits, stream CSV/TSV processing. For formats that require a full parse tree, reject above a safe device-aware limit before allocation and explain why.

#### Gap K – background conversion ownership is still a reliability concern

The architecture documentation itself records that long-running conversion coroutine ownership remains in `FormatShiftViewModel.viewModelScope`; the foreground service mainly manages notification/progress and cancellation signaling. Process death/background service restrictions can therefore interrupt a conversion.

**Required correction:** treat this as a separate reliability phase after format filtering is stable. Ensure conversion ownership, task journaling, cancellation, and interrupted-task recovery are coherent. Also protect cancellation-state persistence from an already-cancelled coroutine (for example, execute the small journal/cleanup section in a controlled non-cancellable context).

#### Gap L – release and CI are not currently green

The latest GitHub Actions Android CI run, run #10 for commit `fc077523`, failed at `:app:compileDebugKotlin`. The log includes stale theme references in `FormatGuideSheet.kt` and `HistorySheet.kt`, an outdated `ffmpegAvailable` reference, a duplicate `MatrixFilter`, and unresolved references in `ToolsTabScreen.kt`. Run #9 also failed. The current code must compile before a new feature can be trusted.

**Required correction:** Phase 0 repairs the current build without doing the feature implementation. Re-run compile, tests, lint, and CI and record exact outputs.

#### Gap M – UI/documentation has stale conversion-matrix references

The current registry/documentation describe 126 contract pairs and three exclusions, but the older `FormatGuideSheet.kt` still contains “Device Matrix (216)” and “Excluded (6)” labels. Verify whether this component is still used; if it is, migrate it to the current registry. If it is obsolete, remove it only after checking every reference and test.

#### Gap N – release identity and physical-device evidence remain unfinished

The Gradle file still uses `namespace = "com.example"`, and the current `applicationId` is `com.aistudio.formatshift.kxmpzq`. The release checklist says production identity, signing, 16 KB native alignment, and physical-device tests remain to be completed. The device test matrix explicitly labels its rows `NOT VERIFIED`.

**Required correction:** retain these as release gates; do not report production readiness based only on JVM/Robolectric success or an unsigned release build.

### 4.3 Important design conclusion

FormatShift already has **detection + a basic capability planner + per-file available targets**. The main weakness is that the current evidence and route planning are not yet strict enough to guarantee that every visible option has a fully readable input path and a complete device-supported output path.

The feature should therefore be implemented as a hardening and completion of the existing pipeline, not as a cosmetic dropdown change.

---

## 5. Proposed technical design

### 5.1 Pipeline overview

```text
User chooses/shares file
        |
        v
Resolve URI + read permission + size + provider MIME + extension
        |
        v
Stage 1: content identification
  - signature/magic probe
  - compare extension and provider MIME as hints
  - text-format detection when applicable
        |
        v
Stage 2: source integrity / structure probe
  - image bounds + bounded decode/sample
  - SVG safe parse/render probe
  - media demux + track inspection
  - JSON/CSV/TSV/TXT/MD/HTML bounded parse
        |
        v
Stage 3: device + engine capability probe
  - input decoder/parser available?
  - target encoder available?
  - muxer/container path available?
  - option/profile/size/rate supported?
  - RAM/cache/API restrictions satisfied?
        |
        v
Stage 4: explicit conversion route planner
  - filter to complete executable routes
  - record reason for every included/excluded route
        |
        v
Show only eligible targets (no targets while probing)
        |
        v
Re-check selected route before starting conversion
        |
        v
Convert to task-specific staging file
        |
        v
Validate signature + structure + track/sample readability
        |
        +---- fail ----> delete staging output, show actionable error
        |
        v
Atomic publish/save + mark COMPLETED + history/share/open
```

### 5.2 Recommended core models

Use names consistent with existing Kotlin style. Gemini should check current models and avoid duplicating existing types.

```kotlin
enum class FileProbeState {
    PENDING,
    PROBING,
    READY,
    PARTIALLY_SUPPORTED,
    UNKNOWN_FORMAT,
    UNSUPPORTED_FORMAT,
    DAMAGED_OR_UNREADABLE,
    PROTECTED_OR_ENCRYPTED,
    ACCESS_DENIED,
    RESOURCE_LIMITED,
    FAILED,
}

enum class EvidenceLevel {
    EXTENSION_HINT,
    PROVIDER_MIME_HINT,
    MAGIC_SIGNATURE,
    STRUCTURE_PARSED,
    TRACKS_INSPECTED,
    SOURCE_DECODE_SAMPLE_PASSED,
}

data class DetectedSource(
    val category: FileCategory?,
    val containerFormat: String?,
    val canonicalMime: String?,
    val extensionHint: String?,
    val providerMimeHint: String?,
    val extensionMismatch: Boolean,
    val detectedFrom: Set<EvidenceLevel>,
    val confidence: DetectionConfidence,
    val tracks: List<DetectedTrack>,
    val imageInfo: DetectedImageInfo?,
    val textInfo: DetectedTextInfo?,
    val fileSizeBytes: Long,
)

data class DetectedTrack(
    val trackIndex: Int,
    val mime: String,
    val kind: TrackKind, // VIDEO, AUDIO, SUBTITLE, DATA, UNKNOWN
    val durationUs: Long?,
    val width: Int?,
    val height: Int?,
    val frameRate: Float?,
    val sampleRate: Int?,
    val channelCount: Int?,
    val profile: Int?,
    val level: Int?,
)

data class ProbeResult(
    val state: FileProbeState,
    val source: DetectedSource?,
    val eligibleRoutes: List<EligibleConversionRoute>,
    val rejectedRoutes: List<RejectedConversionRoute>,
    val userMessage: String,
    val diagnostics: List<String>,
)
```

This is a design sketch, not code to paste blindly. Keep platform-specific types out of pure model classes where possible. Avoid storing raw file contents in these models.

### 5.3 Explicit route registry

Replace the assumption that a category-wide target map proves every pair. Keep the current `ConversionRegistry` if useful for display/docs, but introduce explicit route definitions that point to an actual engine path.

A route should describe at least:

- source category and accepted container/source format(s);
- source track requirements (e.g. video track required, audio optional/required);
- source MIME/decoder requirements;
- target extension and MIME;
- output encoder requirements;
- output muxer/container implementation;
- allowed Android API range or device restrictions;
- supported conversion options;
- resource checks (file size, pixel count, duration, resolution, free cache, low-RAM constraints);
- executor/engine identifier;
- post-output validator identifier;
- known transformations/losses/limitations;
- explicit rejection reason when requirements are missing.

A route is selectable only when all mandatory checks return a positive result. `UNKNOWN` must not be treated as `SUPPORTED`.

### 5.4 File detection policy

Use this evidence order and retain conflicts:

1. **Access and metadata:** URI permission, file size, display name, extension, provider MIME. These are useful clues, not proof.
2. **Signature probe:** read a bounded header sufficient for relevant signatures. Check PDF, PNG, JPEG, GIF, BMP, ICO, WebP/RIFF, WAV, FLAC, OGG, MP3/AAC, ISO-BMFF brands, EBML/WebM/Matroska, and other formats that the project explicitly supports or rejects.
3. **Container-aware probe:** for ISO-BMFF/3GP/MP4/M4A and EBML-based media, inspect parser/track data. Do not map a container to audio/video just because its extension is listed in two categories.
4. **Image probe:** for raster files, use bounds first to avoid large allocations, then do a safe decode/sample validation for readiness. For SVG, use the existing safe SVG parser and rendering adapter, with size limits and external-reference/script rejection.
5. **Text probe:** accept a document/data type only when the bytes are valid under the chosen text policy and a bounded parser/heuristic identifies a supported text format. Do not treat a missing extension as automatic TXT.
6. **Unknown or conflicting files:** preserve the conflict and fail closed. A clear mismatch should not be silently normalized.

Do not create an overly permissive “guess everything” detector. If the detector cannot prove a supported type, present a safe unknown state.

### 5.5 Device capability policy

#### Image

- Confirm the source can be decoded by the actual engine on the current API/device.
- For large files, use bounds/downsampling and device-aware pixel/memory limits.
- Confirm the target encoder implementation exists and is tested on the current API.
- Treat GIF animation preservation as a separate capability from producing a single-frame GIF.
- Treat SVG rendering as separate from raster-to-SVG wrapping/vector tracing.

#### Audio

- Inspect the actual source audio track MIME and properties.
- Require a matching decoder or the actual conversion input path.
- Require target encoder and output muxer support.
- Check sample rate/channel/bitrate/codec profile limits as applicable.
- For no source audio track, never show audio extraction targets.

#### Video

- Inspect actual video/audio tracks. A video container can be video-only or video+audio.
- Require each decoder needed by the chosen route.
- Require the target video encoder and muxer for MP4/WebM/etc.
- For GIF, require a readable video source and a verified frame-extraction/encoding implementation; no video track means no GIF target.
- For audio extraction, require an audio source track and a valid audio output path.
- Check requested output dimensions, frame rate, codec profile/level, file duration, RAM, thermal/resource constraints, and cache.

#### Data and documents

- Use bounded UTF-8/text handling and real parsers for JSON, CSV, TSV, XML output validation, Markdown subset, and HTML subset.
- Keep XML/YAML output-only if the current implementation does not support safe parsing from them.
- Keep HTML-to-Markdown excluded until a proper supported parser is implemented.
- Do not claim that a regex-based Markdown/HTML subset is a full standards-compliant converter.

### 5.6 What exactly should be displayed

Each queue item should carry:

- current probe status;
- real detected type/container/category;
- extension mismatch warning if applicable;
- actual `availableTargets` after all probes;
- selected route/engine;
- a short reason for an unavailable/empty target set;
- any output-loss warnings (single-frame GIF, raster-in-SVG wrapper, lossy compression, metadata stripping, etc.).

Do not show a target based on `ConversionRegistry.getContractTargetsForSource()` alone. The UI must read the final per-file planner result.

### 5.7 Batch planning

For a homogeneous selection:

```text
eligibleTargetsForBatch = intersection(
    eligibleTargets(file1),
    eligibleTargets(file2),
    ...
)
```

A target is shown only if it exists in every file's eligible set. The selected route may still differ per file if the target uses different source decoders, but the operation must be executable for all selected files.

For mixed categories, prefer grouped conversion batches. Do not compute a broad union and let files fail later.

### 5.8 Output-integrity policy

A conversion should not be marked completed because an engine returned without throwing.

Recommended states:

- `CREATED_UNVERIFIED` – file exists but complete validation has not passed.
- `VERIFIED_STRUCTURE` – expected signature/container/structure is readable.
- `VERIFIED_DECODE_SAMPLE` – a decoder can read at least a representative sample/frame/track.
- `FAILED_VALIDATION` – output must not be shared/saved as a successful conversion.

For each output:

1. Write to a unique task-specific staging file.
2. Verify file exists, is non-empty, and within expected resource bounds.
3. Check the expected file signature/container.
4. Parse the output structure and check required streams.
5. Decode a representative image/frame/audio sample where practical.
6. Compare expected properties: dimensions, duration, track presence, mute behavior, and target type.
7. Delete failed staging files and report why.
8. Only after validation, atomically move/copy to the final output location and add completed history.

This reduces invalid/corrupt outputs. It cannot guarantee that a lossy conversion preserves all original quality or metadata. The UI must describe lossy or unsupported transformations honestly and always preserve the original.

---

## 6. Suggested file-level ownership in the existing repository

Gemini must verify the current content and references before editing; these are starting points, not an instruction to create all files exactly as listed.

| Existing file | Likely responsibility in the completed feature |
|---|---|
| `core/Models.kt` | Probe state, evidence/confidence, detected track/source, route eligibility/rejection models if not duplicated |
| `core/ConversionRegistry.kt` | Canonical format metadata and explicit supported source/target contract documentation |
| `core/CapabilityPlanner.kt` | Final route eligibility decisions; fail closed on missing source/device/engine evidence |
| `mediaengine/FormatDetector.kt` | Extension/MIME/signature/text detection; ambiguous container handling; mismatch reporting |
| `mediaengine/DeviceCodecProbe.kt` | Device codec inventory plus precise format capability probing |
| `mediaengine/ConversionRouter.kt` | Revalidate selected route before execution and dispatch only to its declared engine |
| `mediaengine/AndroidImageEngine.kt` | Image decoder/encoder behavior and truthful format limitations |
| `mediaengine/Media3CodecEngine.kt` | Media track decoding, conversion, encoding, and muxer implementation |
| `mediaengine/SvgAdapter.kt` | Safe SVG parsing/rendering and bounded input handling |
| `mediaengine/OutputValidator.kt` | Post-output validation by target format/category/route |
| `storage/SafStorageHelper.kt` | URI access, file metadata, bounded source inspection helpers, output saving |
| `ui/FormatShiftViewModel.kt` | Probe lifecycle, per-item/batch targets, no-target-until-ready behavior, revalidation before conversion |
| `ui/components/FileQueueCard.kt` | Per-file detected type, probing/error states, only final eligible target selector |
| `ui/components/BatchBar.kt` | Batch common-target behavior and mixed-category messaging |
| `ui/components/ToolsTabScreen.kt` | Explain supported/unsupported capabilities using live registry/planner output |
| `app/src/test/...` | Signature, malformed file, mismatched extension, route matrix, UI and lifecycle regression coverage |
| `docs/FORMAT_AUDIT_MATRIX.md` | Generated/documented contract vs actual device route behavior; make distinction explicit |
| `docs/DEVICE_TEST_MATRIX.md` | Physical device/API/codec validation records |

### Important existing integration point

`FormatShiftViewModel.addUris()` already calls `FormatDetector.detectFromUri()`, stores each item's `availableTargets`, and later refreshes target options after metadata extraction. The new implementation should complete and gate this flow rather than create an unrelated second detection pipeline.

---

## 7. Test strategy and acceptance gates

### 7.1 Detection test corpus

Create small, deterministic fixtures (do not commit copyrighted/large personal files). Include:

- valid PNG/JPEG/WebP/GIF/SVG, WAV/MP3/FLAC/OGG, MP4/3GP/WebM/Matroska, JSON/CSV/TSV/TXT/Markdown/HTML;
- files with a valid signature but truncated/corrupt body;
- empty and zero-byte files;
- unknown binary data with no extension;
- unknown binary data named `.txt`;
- PNG content named `.jpg`;
- PDF content named `.jpg`;
- WAV content named `.mp4`;
- valid 3GP with video, audio-only 3GP, and 3GP with both tracks (where fixtures are available);
- provider MIME that disagrees with the actual signature;
- valid text without extension;
- invalid UTF-8 or text with excessive control/binary bytes;
- encrypted/DRM-protected or inaccessible media cases where the test environment can safely represent them.

Test that the detector preserves hints/conflicts and never converts an unknown binary into TXT merely because the extension is missing.

### 7.2 Route-planner tests

For every route, test both the positive and negative path:

- source decoder present/missing;
- target encoder present/missing;
- target muxer present/missing;
- wrong source track type;
- audio extraction from silent video;
- GIF from audio-only media;
- dimensions/frame rate/profile/sample rate within and outside device capability;
- insufficient cache/storage;
- unsupported API level;
- route/option combination not implemented;
- damaged source probe;
- probing incomplete.

Core invariant:

```text
Every displayed target has a complete executable route for that exact item.
No target is displayed when any mandatory route requirement is unknown or false.
```

Add a test that every selectable route has a real executor and a matching output validator. A registry entry without an engine path must not pass as supported.

### 7.3 Output tests

- Corrupt the output after writing its header; validation must reject it.
- Create a zero-byte output; reject it.
- Produce a wrong container/target signature; reject it.
- Produce an audio/video output missing required tracks; reject it.
- Request mute but leave an audio track; reject or downgrade verification to failure.
- Produce an image with valid signature but undecodable image data; reject it.
- Validate GIF frame policy and frame count.
- Simulate cancellation during conversion; staging output is removed and journal state is safely persisted.
- Verify original source bytes are unchanged after success and failure.

### 7.4 Device test matrix

At minimum, test:

- Android 8/API 26 baseline where supported;
- API 28/29 for HEIC-related behavior;
- API 30;
- API 31+;
- API 34–36;
- at least one constrained-RAM phone and one modern mid/flagship phone;
- different codec vendors/device families where possible.

For each device record: model, Android/API, build fingerprint, RAM, free storage, source file, container, codec track MIME/profile/resolution/sample rate, selected target, selected route, result, output validator evidence, conversion duration, memory/error details.

Do not report universal Android compatibility based on a single phone or Robolectric.

### 7.5 Release gates

A phase or release is not complete until its stated checks are evidenced. Before release:

- CI is green on the feature branch and PR;
- compile, tests, lint and release packaging pass;
- merged manifest permissions match the offline claim;
- signed release artifact is built with real release credentials outside Git;
- application ID is confirmed;
- 16 KB native alignment is verified if native libraries are shipped;
- physical device matrix is executed;
- store listing and README claims match verified capability behavior.

---

## 8. Other project issues to track separately

These are real engineering concerns discovered during the repository review. They should not all be mixed into one feature phase. Each should be assigned to the relevant phase or a separate issue.

| Priority | Issue | Why it matters | Recommended handling |
|---|---|---|---|
| P0 | Main branch Android CI #10 fails at `:app:compileDebugKotlin` | Current source cannot be treated as a verified baseline | Phase 0; fix stale UI/theme/API references and rerun CI |
| P1 | 3GP ambiguous category handling | Wrong category can expose invalid options | Detection/track-probe phase |
| P1 | Unknown extension fallback to TXT | Unknown binary may be offered as a text conversion | Detection phase; fail closed |
| P1 | Planner does not fully test source media decoder/track compatibility | Target dropdown can be too optimistic | Device/source capability phase |
| P1 | Codec probe uses MIME inventory without exact format capability | MIME presence does not guarantee actual profile/size/rate support | Device capability phase |
| P1 | Targets can be visible before asynchronous metadata probe finishes | User can select an option before final preflight is complete | Probe lifecycle/UI phase |
| P1 | Output validation needs deeper decode/structure verification | A file with a plausible header may still be unreadable | Output integrity phase |
| P1 | Foreground service does not own all long-running conversion work | Process death/background behavior needs more robust ownership | Separate reliability work after route feature stabilizes |
| P2 | Text conversion can still allocate large strings/parse trees up to the current cap | Low-RAM devices may still be stressed | Device-aware limits/streaming optimization |
| P2 | Old UI files have stale `216`/`6` matrix references | Confusing or stale compatibility information | Phase 0 cleanup only after checking usages |
| P2 | Namespace/application ID still need production confirmation | Package identity is a release decision | Release-preparation phase |
| P2 | Physical-device test matrix is unverified | JVM/Robolectric is not hardware codec proof | Phase 7 and release gate |

### Current CI evidence to give Gemini

- Latest inspected run: [Android CI #10](https://github.com/nishanth-kkj9/format-shift/actions/runs/52326207434)
- Commit: `fc077523cf771b5fa8532b1fa1512f27e0695f68`
- Failure stage: `:app:compileDebugKotlin`
- Key current errors in the run log: unresolved legacy theme symbols in `FormatGuideSheet.kt` and `HistorySheet.kt`, unresolved `deviceCapabilities.ffmpegAvailable`, duplicate `MatrixFilter`, and further unresolved references in `ToolsTabScreen.kt`.
- The test and artifact-upload steps were skipped after compilation failed.

Gemini should re-fetch the current GitHub state before fixing this because the repository may have changed since this audit.

---

## 9. Recommended delivery sequence

The phase plan below separates build repair, architecture, probing, UI, integrity, tests, and hardware validation. Do not skip the build gate.

| Phase | Name | Main output | Must stop when |
|---|---|---|---|
| 0 | Restore a verified build baseline | Current project compiles and existing tests/build pass | Build repair is verified; feature code not yet changed |
| 1 | Define strict detection and route contracts | Models and explicit executable route metadata | New contracts compile and have focused unit tests |
| 2 | Implement robust source detection | Accurate file/container/text detection and mismatch handling | Detection fixtures pass; no target UI changes yet |
| 3 | Implement source + device preflight | Track/image/text probes and actual decoder/encoder/muxer checks | Probe returns reliable per-file evidence; no new target UI yet |
| 4 | Implement strict planner and dynamic UI filtering | Only eligible targets shown; correct batch intersection/grouping | UI and planner tests prove visible targets are truthful |
| 5 | Harden execution and output integrity | Recheck before run; staging output; post-validation | Failed/corrupt output never reaches completed state |
| 6 | Complete regression and CI coverage | Automated detection/route/output/UI test suite | Relevant CI jobs pass; coverage gaps documented |
| 7 | Physical device QA and release documentation | Real-device matrix, accurate docs, release gates | Results recorded; unsupported combinations remain hidden |

---

## 10. Exact phase definitions for the one-at-a-time workflow

### PHASE 0 – Restore a verified build baseline

**Goal:** Make current `main`/feature-branch source compile before adding the requested feature.

**Scope:**

1. Re-fetch current GitHub branch and check actual file usages. Do not assume the audit's commit is still HEAD.
2. Inspect the current compile errors in the CI run and relevant source files.
3. Resolve stale UI/theme references, duplicate declarations, `ffmpegAvailable` mismatch, and `ToolsTabScreen` type-resolution errors using the smallest appropriate fix.
4. Check whether `FormatGuideSheet.kt` and `HistorySheet.kt` are actually called. If obsolete, remove only after verifying references. If used, migrate them to the current theme, models, and 126/3 matrix.
5. Do not implement the new detector or route system in this phase.

**Acceptance criteria:**

- `:app:compileDebugKotlin` passes.
- `:app:testDebugUnitTest` passes.
- `:app:assembleDebug` passes.
- `:app:lintDebug` runs and results are reported; fix new errors introduced by the repair.
- Existing offline manifest/security tests still pass.
- Current branch CI passes or any external runner-only blocker is accurately recorded.
- `git diff` contains only build-repair-related changes.

**Do not:** update all dependencies, redesign screens, add formats, alter conversion engines, or start Phase 1.

### PHASE 1 – Define strict detection, evidence, and executable route contracts

**Goal:** Introduce a clear model separating recognition from actual conversion eligibility.

**Scope:**

1. Inspect current `Models.kt`, `ConversionRegistry.kt`, `CapabilityPlanner.kt`, and engine public APIs.
2. Define/reuse source-probe status, evidence/confidence, detected source, detected tracks, eligible route, rejected route/reason, and validation-level models.
3. Define explicit executable conversion routes. Each route must point to a current engine and validator or be marked not implemented.
4. Separate input reader/decoder capabilities from output encoder/muxer capabilities.
5. Keep the old 126-pair contract only as documentation/reference if needed. Do not label all those pairs as currently available.
6. Define route capability requirements and reasons without yet changing the full detector/UI behavior.

**Acceptance criteria:**

- Models compile and are testable.
- Tests prove that a route cannot be marked selectable without an executor and output validator.
- Tests distinguish `UNKNOWN`, `RECOGNIZED`, `PROBING`, `READY`, `UNSUPPORTED`, and damaged states.
- No visible target list is changed in this phase unless required for compile compatibility.
- No source-to-target Cartesian product is treated as proof of support.

**Do not:** start implementing all probes, change the UI, add new conversion formats, or start Phase 2.

### PHASE 2 – Implement robust file-content and container detection

**Goal:** Determine the actual source type reliably before target selection.

**Scope:**

1. Refactor `FormatDetector` around bounded evidence stages.
2. Keep extension and provider MIME as hints and record conflicts.
3. Expand/repair magic-signature detection for currently supported/rejected formats, without pretending signatures prove full validity.
4. Fix unknown/no-extension fallback so unknown binary content is never silently assumed to be TXT.
5. Treat 3GP/ISO-BMFF/ambiguous containers as ambiguous until actual track inspection decides category.
6. Separate container format from stream/track types.
7. Add conservative, bounded text probes for UTF-8 and the currently supported JSON/CSV/TSV/TXT/MD/HTML subset. Do not broaden the document contract accidentally.
8. Keep PDF/AVIF/AVI/FLV and other unsupported-format rejection explicit and tested.

**Acceptance criteria:**

- Mislabeled extension fixtures resolve to content evidence or a safe mismatch/unsupported state.
- Unknown binary files do not become TXT.
- 3GP is not categorized from branch order or extension alone.
- Truncated/corrupt samples do not reach `READY` solely from a magic-number match.
- Provider MIME is never the sole proof.
- Detection tests run without a physical device where possible.

**Do not:** change engine internals or add UI target options in this phase. Do not start Phase 3.

### PHASE 3 – Implement source-integrity and device/engine capability preflight

**Goal:** Check the actual file contents and actual device capabilities required by each route.

**Scope:**

1. Media: use `MediaExtractor` to inspect tracks and relevant `MediaFormat` values. Record audio/video/subtitle/data track kinds, MIME, duration, dimensions, frame rate, sample rate, and channels where present.
2. Codec probing: retain MIME inventory but add exact `MediaCodecList`/`MediaCodecInfo.CodecCapabilities` checks for the formats/profiles/levels/dimensions/rates used by a route. Prefer `findDecoderForFormat`, `findEncoderForFormat`, and `isFormatSupported` when valid inputs are available.
3. Image: run bounds-first inspection followed by bounded decode/sample validation for raster inputs; safely parse/render SVG through the existing adapter.
4. Documents/data: check encoding/readability and parse the supported structures with memory-aware bounds.
5. Determine actual source audio presence before showing extraction targets. Unknown `hasAudioTrack` must not be treated as confirmed yes.
6. Probe required muxer availability and engine route conditions. For Media3, distinguish default MP4 output from custom muxer paths such as WebM/AAC/Ogg/WAV.
7. Add API-level, RAM, file-size, pixel-count, duration, and free-cache constraints.
8. Return an explicit probe status and reasons. Do not display targets yet.

**Acceptance criteria:**

- Tests cover missing decoder/encoder/muxer and wrong/missing tracks.
- Silent video produces no audio extraction route.
- Audio-only media produces no video/GIF route.
- A codec MIME string alone is not treated as proof of exact-format support.
- Image readiness requires more than a file extension or header.
- Probe completion/failure is represented distinctly.

**Do not:** change the queue UI or expose new targets yet. Do not start Phase 4.

### PHASE 4 – Strict per-file target planning and UI filtering

**Goal:** Show only output formats supported for each selected file on the current device.

**Scope:**

1. Connect the probe result to `CapabilityPlanner`/the explicit route registry.
2. A target is selectable only if the source probe is ready and every mandatory route requirement passes.
3. While the item is `PENDING`/`PROBING`, disable or hide the output selector and Convert button.
4. Store final per-item eligible target lists and actionable unavailable reasons.
5. Recalculate the target list when file, selected options, device capabilities, or route requirements change.
6. If selected target becomes unavailable, clear it or select a valid default from the eligible set; never retain a stale target.
7. For homogeneous multi-file batches, show the intersection of the eligible target sets.
8. For mixed categories or an empty intersection, show separate groups or a clear “no common target” message. Never show the union as if every file supports it.
9. Keep options (quality, bitrate, dimensions, trim, resize, GIF options) route-specific.
10. Show honest warnings for single-frame GIF, SVG wrapper, lossy output, metadata/alpha/animation limitations.

**Acceptance criteria:**

- Every displayed target maps to a route with a working executor and validator.
- A target missing any required decoder/encoder/muxer/track is hidden.
- No targets appear while probing.
- Batch list is an intersection for homogeneous selections.
- Mixed categories are not given a misleading global target selector.
- UI tests cover ready, probing, unknown, damaged, unsupported, no-common-target, and extension-mismatch states.

**Do not:** rewrite conversion engines in this phase. Do not start Phase 5.

### PHASE 5 – Revalidate execution and guarantee safe output publication

**Goal:** Prevent stale planner results and invalid output files from being reported as successful conversions.

**Scope:**

1. Re-probe/revalidate the chosen route immediately before starting conversion (or verify that the cached evidence is still valid for the same file/device/options).
2. Write output to a unique task-specific staging path.
3. Validate expected signature, file structure, required tracks, duration/dimensions, and a decoder/sample read where practical.
4. Handle GIF as an image output even when the source category is video; verify the GIF output itself.
5. Check mute/audio-track mismatch and required audio/video output tracks.
6. Make validation status explicit and do not set `COMPLETED` if required checks fail.
7. Delete failed/partial staging files. Do not replace the source file.
8. Publish/move/save the final file only after successful validation.
9. Make cancellation cleanup and task-journal persistence reliable even when the conversion coroutine has been cancelled.
10. Return actionable errors and never silently fall back to a different target.

**Acceptance criteria:**

- Corrupt/truncated output fails validation and is not shown as a completed file.
- Original source file remains byte-identical after success/failure.
- Failed staging output is removed.
- Correct target extension/MIME and actual output structure match.
- Validation evidence is stored in queue/history.
- Cancellation persists the correct task state and removes incomplete output.

**Do not:** add unrelated background-work architecture changes beyond what is necessary for safe cancellation/cleanup. Keep broader foreground-service ownership changes separate if they exceed this phase. Do not start Phase 6.

### PHASE 6 – Regression tests, batch tests, UI tests, and CI

**Goal:** Prove the feature is not only implemented but resistant to false positives and regressions.

**Scope:**

1. Complete the fixture corpus in Section 7.
2. Add unit tests for all detection precedence/conflicts and route requirements.
3. Add route registry consistency tests: every selectable route has an executor and validator.
4. Add tests proving unsupported combinations are absent from selectable targets.
5. Add ViewModel tests for asynchronous probing and no-target-until-ready behavior.
6. Add batch intersection/mixed-category tests.
7. Add output-integrity, cancellation, and source-preservation tests.
8. Add Compose/UI tests for the states from Phase 4.
9. Update Android CI to run compile, unit/Robolectric tests, lint, manifest checks, and debug build. Add release assembly checks only where signing configuration allows; unsigned release packaging must not be confused with a production-signed build.
10. Report exact test counts and failures.

**Acceptance criteria:**

- All automated checks for the branch pass.
- CI proves the latest commit, not an older commit.
- False-positive fixtures are covered.
- All displayed targets have test evidence.
- Device-dependent tests are clearly marked as requiring real hardware; no fake passing status.

**Do not:** claim physical-device validation complete without device records. Do not start Phase 7.

### PHASE 7 – Physical-device verification and release documentation

**Goal:** Verify real hardware codec behavior and make user-facing support claims accurate.

**Scope:**

1. Execute `docs/DEVICE_TEST_MATRIX.md` on the available physical devices/API levels.
2. Test low-RAM, low-storage, high-resolution, long-duration, multi-track and corrupt/mislabeled files.
3. Test SAF URI permissions, shared intents, revoked permissions, foreground/background behavior, cancellation, process death, and recovery.
4. Record device model/API/build fingerprint, codecs, source tracks, route, output validation evidence, time and memory observations.
5. Remove stale “216 formats / 6 exclusions” and similar stale documentation only after checking live code and UI.
6. Update README and format matrix to separate theoretical contract pairs from device-verified available routes.
7. Update release checklist with verified and not-verified statuses.
8. Confirm application ID, release signing, 16 KB native alignment (if native libraries are shipped), target SDK/store requirements, and third-party notices before release.

**Acceptance criteria:**

- Physical tests have recorded results, not placeholders.
- Any failing route is hidden or explicitly marked unsupported for the affected device.
- README/store claims match proven behavior and list important limitations.
- CI is green and signed release build checks are complete before calling the app production-ready.

**Do not:** claim every Android device supports every route. Do not start another phase; this is the final phase in this roadmap.

---

## 11. Final product acceptance checklist

The feature is complete only when all mandatory items below are verified:

- [ ] Actual content detection is independent from trusting the filename extension.
- [ ] Provider MIME is treated as a hint, not proof.
- [ ] Unknown binary files do not silently become TXT.
- [ ] Ambiguous containers such as 3GP are classified from actual tracks.
- [ ] Corrupt/truncated files are prevented from reaching READY based only on magic bytes.
- [ ] Device capability checks go beyond a generic MIME list when exact format properties are available.
- [ ] Every displayed target has a complete implemented input + processing + output route.
- [ ] Required decoders, encoders, muxers, tracks, options, API levels, and resource limits are checked.
- [ ] No targets appear before preflight finishes.
- [ ] Multi-file common targets are computed by intersection; mixed categories are grouped or separated.
- [ ] Conversion revalidates the selected route before execution.
- [ ] Conversion uses a task-specific staging file and never overwrites the original.
- [ ] Output is structurally validated and sample-decoded where practical.
- [ ] Failed output is deleted/not published and is not marked completed.
- [ ] Lossy/metadata/animation/transparency limitations are disclosed.
- [ ] Automated tests cover positive and negative capability decisions.
- [ ] GitHub Actions is green on the implementation branch.
- [ ] Physical-device results are recorded; untested devices/routes are not claimed as verified.

---

## 12. Research references

The following public sources informed the benchmark and technical recommendations. Accessed/reviewed on 28 December 2026 unless the product listing states a specific update date.

1. **Fileco – File Converter (Google Play).** Publicly describes local detection, compatible target formats shared across the selected files, and device/content/codec-dependent compatibility. Listing indicates an update on 13 September 2026.  
   https://play.google.com/store/apps/details?id=com.dolomitebyte.fileco
2. **XnConvert – Batch Image Converter.** Separates 500+ input formats from around 70 output formats and describes batch processing/actions and failure reports.  
   https://www.xnview.com/en/batch-image-converter/
3. **CloudConvert – Operations API.** Lists possible operations, formats, engines, versions, and options; supports filtering by input and output format.  
   https://cloudconvert.com/docs/api-reference/operations
4. **CloudConvert – Convert Files.** Shows that the supported options depend on input/output format and that input and output formats are distinct task parameters.  
   https://cloudconvert.com/docs/operations/convert-files
5. **Convertio – How to upload files.** Documents checking source/target support, file integrity, non-zero size, and accessibility.  
   https://support.convertio.co/hc/en-us/articles/29821161467676-How-to-upload-files
6. **Convertio – How to perform conversions.** Public workflow for choosing target format and submitting a conversion.  
   https://support.convertio.co/hc/en-us/articles/360004386514-How-to-perform-file-conversions
7. **FFmpeg documentation.** Describes demuxing, streams, input/output operations, format selection, and listing codec/format capabilities.  
   https://ffmpeg.org/ffmpeg.html
8. **Android – MediaExtractor API.** Documents reading demuxed media and inspecting each track's `MediaFormat`.  
   https://developer.android.com/reference/android/media/MediaExtractor
9. **Android – MediaCodecList API.** Documents codec enumeration and finding decoder/encoder for a `MediaFormat`.  
   https://developer.android.com/reference/android/media/MediaCodecList
10. **Android – MediaCodecInfo.CodecCapabilities API.** Documents format-specific codec support checks.  
    https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities
11. **Android – Media3 Transformer supported formats.** Explains that input decoding and output support are constrained by supported media formats, MediaCodec encoders, and muxer paths.  
    https://developer.android.com/media/media3/transformer/supported-formats
12. **Android – ContentResolver API.** Documents provider-supplied MIME type lookup.  
    https://developer.android.com/reference/android/content/ContentResolver#getType(android.net.Uri)
13. **Android – Retrieving file information.** Explains MIME type/size retrieval for content URIs and notes that a default FileProvider derives MIME type from the filename extension.  
    https://developer.android.com/training/secure-file-sharing/retrieve-info
14. **sindresorhus/file-type.** Documents binary magic-number detection and explicitly warns that signature detection is best-effort, not proof that a file is valid or uncorrupted; text formats are a separate problem.  
    https://github.com/sindresorhus/file-type
15. **Google AI Studio – Build apps.** Documents Build mode, GitHub import/sync, native Android Kotlin/Jetpack Compose projects, preview, and code export.  
    https://ai.google.dev/gemini-api/docs/aistudio-build-mode

