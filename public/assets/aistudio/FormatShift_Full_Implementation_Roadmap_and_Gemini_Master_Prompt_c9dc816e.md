# FormatShift — Full Android Improvement Roadmap and Gemini Master Prompt

**Purpose:** One consolidated implementation brief for improving the existing FormatShift Android application in Google AI Studio / Gemini.

**Repository:** https://github.com/nishanth-kkj9/format-shift  
**Audited branch:** `main`  
**Audited commit:** `9d5a325eb2bb696ea276cf048ef66add49ac1588`  
**Audit date:** 24 December 2026  
**Application:** Native Android · Kotlin · Jetpack Compose · Material 3 · offline-first file conversion

> This document is an implementation specification, not evidence that the requested changes have already been made. Gemini must inspect the live project before editing, verify every change, and report anything it cannot test. Do not claim a successful build, test, device test, or release unless the corresponding command or test actually ran and passed.

---

# PART I — MASTER INSTRUCTIONS FOR GEMINI

## 1. Your role and objective

Act as a senior Android engineer, Kotlin engineer, application architect, security reviewer, performance engineer, and QA engineer working on the existing FormatShift project.

Your objective is to **stabilize, improve, test, and prepare the existing FormatShift Android application for production** while preserving all verified working functionality.

This is an existing native Android codebase. It is not a request to generate a new application from scratch.

The application must remain:

- A native Android application written in Kotlin.
- Built with Jetpack Compose and Material 3.
- Offline-first and capable of performing supported conversions locally on the device.
- Privacy-focused, without adding a cloud conversion backend, accounts, analytics, advertisements, or remote file processing.
- Compatible with the Android versions and devices declared by the project, subject to actual engine and codec support.
- Conservative about RAM, temporary storage, CPU use, battery, and heat, especially on lower-end phones.

Do not introduce a web runtime, WebView, React Native, Flutter, Capacitor, Cordova, Node.js runtime, Firebase, remote FFmpeg service, or network requirement for conversion.

## 2. Repository safety rules

1. Inspect the current Git status, branch, latest commit, repository tree, README, implementation documents, Gradle configuration, manifest, source code, tests, and CI workflow before editing.
2. Work on a new feature/fix branch. Do not commit directly to `main`.
3. Do not discard, overwrite, reset, rebase, or clean uncommitted user changes.
4. Do not delete source files, documentation, scripts, assets, dependencies, or project configuration merely because they appear unused. First prove they are unused and explain the impact.
5. Do not replace the existing app with a generated template.
6. Do not rewrite large files just to make the code look different. Make the smallest coherent changes that solve verified problems.
7. Do not upgrade Android Gradle Plugin, Kotlin, Gradle, Compose, Media3, Room, or other libraries without checking compatibility and explaining why the upgrade is needed.
8. Do not add dependencies when existing Android/Kotlin APIs can safely solve the requirement.
9. Do not change application ID, namespace, min SDK, target SDK, signing configuration, or release configuration without explaining the migration and compatibility impact.
10. Never place signing keys, passwords, tokens, API keys, private credentials, or personal data in source code, logs, or Git.
11. Never claim a format works solely because its extension appears in a registry or UI dropdown. A format is supported only when its actual engine path can produce and validate the intended output.
12. Keep documentation synchronized with the implementation. Do not preserve outdated claims simply because they appear in older AI Studio documents.

## 3. Required execution method

Execute the phases in this document in order. Do not skip a phase silently.

For every phase:

1. Inspect the exact files and relevant call sites.
2. State the concrete problem and evidence found.
3. Make a small, focused implementation change.
4. Add or update automated tests.
5. Run the narrowest relevant test first.
6. Run the broader build/test checks after the focused checks pass.
7. Review the diff for regressions, accidental deletions, secrets, and unrelated changes.
8. Update the completion report with `VERIFIED`, `NOT VERIFIED`, or `BLOCKED`.

If a tool or environment cannot run a command, do not invent its output. Continue with independent work and identify the remaining verification command for the developer to run locally.

If a physical Android device is not connected, prepare a device-test plan but mark device-only behavior as **NOT VERIFIED**.

## 4. Current repository facts to re-verify before acting

The previous audit inspected the following repository state. Re-check these facts against the live project because code can change:

- Latest inspected commit: `9d5a325eb2bb696ea276cf048ef66add49ac1588`.
- Android module: `app`.
- Language: Kotlin.
- UI: Jetpack Compose and Material 3.
- Build configuration: `app/build.gradle.kts`, `gradle/libs.versions.toml`.
- Manifest: `app/src/main/AndroidManifest.xml`.
- Main code package: `app/src/main/java/com/example/`.
- Tests: `app/src/test/java/com/example/`.
- CI workflow: `.github/workflows/android.yml`.
- Existing conversion registry: `app/src/main/java/com/example/core/ConversionRegistry.kt`.
- Existing capability planner: `app/src/main/java/com/example/core/CapabilityPlanner.kt`.
- Existing conversion router: `app/src/main/java/com/example/mediaengine/ConversionRouter.kt`.
- Existing output validator: `app/src/main/java/com/example/mediaengine/OutputValidator.kt`.
- Existing foreground service: `app/src/main/java/com/example/service/ConversionForegroundService.kt`.
- Existing ViewModel: `app/src/main/java/com/example/ui/FormatShiftViewModel.kt`.
- Existing storage helper: `app/src/main/java/com/example/storage/SafStorageHelper.kt`.
- Existing history/preferences repository: `app/src/main/java/com/example/storage/HistoryAndPrefsRepository.kt`.
- Existing runtime matrix document: `docs/FORMAT_AUDIT_MATRIX.md`.
- Existing AI Studio implementation/research documents: `public/assets/aistudio/`.

### Known CI failure from the previous audit

The GitHub Actions run associated with commit `9d5a325eb2bb696ea276cf048ef66add49ac1588` failed during `:app:compileDebugKotlin`. The failure occurred before tests, manifest verification, and APK upload could complete.

The recorded compiler errors included:

- Missing theme symbols such as `LocalFormatShiftColors`, `Indigo400`, `Indigo600`, `Amber400`, `Amber500`, `Emerald400`, `Emerald500`, `Rose400`, and `Blue400` in UI components.
- `ToolsTabScreen.kt` errors involving `MatrixFilter` visibility, incomplete `when` branches, type inference/type mismatch, and unresolved row properties such as `category`, `sourceFormat`, `targetFormat`, and `decision`.

Run details: https://github.com/nishanth-kkj9/format-shift/actions/runs/51622522048

**Do not assume these are still the only errors.** Re-run or inspect the current CI state and compile output first. Fix the actual current compiler errors, including any errors that appear after the first group is resolved.

---

# PART II — IMPLEMENTATION PHASES

# Phase 0 — Baseline audit, branch, and project map

**Priority:** Mandatory before code changes.

## Objectives

- Establish the current source-of-truth state.
- Protect user work.
- Identify outdated instructions and duplicated documentation.
- Create a reliable baseline for all later phases.

## Tasks

1. Inspect `git status`, current branch, latest commit, and remote tracking state.
2. Create a new working branch from the current `main` head, using a clear name such as `fix/formatshift-stabilization-20261224` (adjust the date/name if the branch already exists).
3. Do not switch away from or overwrite uncommitted changes. If the working tree is dirty, preserve the changes and report them before proceeding.
4. Read the README, changelog, Android implementation specification, Android research report, runtime matrix, contributing guide, Gradle files, manifest, CI workflow, and all current Kotlin source files relevant to the planned changes.
5. Generate a repository map grouped by app, core, media, storage, service, UI, tests, docs, scripts, and build tooling.
6. Identify the exact current compile/test failure and reproduce it if the environment permits.
7. Record Android SDK, JDK, Gradle, AGP, Kotlin, Compose, and Media3 versions from the repository. Do not guess versions from memory.
8. Identify files that are generated artifacts, stale documentation, or old web-project remnants. Do not delete them in this phase.
9. Establish the conversion contract directly from `ConversionRegistry.kt`, its tests, the actual planner, and the actual engine router.
10. Create a baseline report in `docs/engineering/BASELINE_AUDIT.md` only if this does not duplicate a current authoritative report.

## Acceptance criteria

- Work is on a dedicated branch.
- Existing user changes are preserved.
- The exact current build failure is recorded or the inability to run it is documented.
- The source-of-truth conversion matrix is calculated from code, not copied from an outdated document.
- No app behavior has been changed in this phase.

---

# Phase 1 — Build stabilization and Kotlin compilation repair

**Priority:** P0 — fix before feature development.

## Main objective

Make the existing project compile and restore a passing baseline CI build without changing the product behavior unnecessarily.

## A. Theme migration repair

Inspect:

- `app/src/main/java/com/example/ui/theme/Color.kt`
- `app/src/main/java/com/example/ui/theme/Theme.kt`
- `app/src/main/java/com/example/ui/components/FormatGuideSheet.kt`
- `app/src/main/java/com/example/ui/components/HistorySheet.kt`
- Any other file referencing the old theme symbols.

Previous CI output identified missing symbols including:

```kotlin
LocalFormatShiftColors
Indigo400
Indigo600
Amber400
Amber500
Emerald400
Emerald500
Rose400
Blue400
```

The newer theme file exposes `LocalSemanticColors`, but some UI components appear to retain references to a previous custom color system.

### Required implementation

1. Search the entire project for all unresolved or obsolete theme symbol references.
2. Inspect the current `FormatShiftSemanticColors` definition and the `CompositionLocalProvider` in `Theme.kt`.
3. Migrate UI components to the current theme system consistently.
4. Prefer `MaterialTheme.colorScheme` for primary, secondary, surface, error, and container colors.
5. Use semantic success/warning colors only through a well-defined theme model.
6. For old decorative properties such as glass backgrounds and borders, use current Material 3 surface/outline tokens or deliberately add a small, documented set of semantic tokens. Do not create a second inconsistent theme system.
7. Check both light and dark themes, including dynamic-color and non-dynamic-color devices.
8. Preserve the current visual identity where possible. Do not perform a full redesign during a compiler repair.

## B. Tools screen and matrix filter repair

Inspect:

- `app/src/main/java/com/example/ui/components/ToolsTabScreen.kt`
- `app/src/main/java/com/example/ui/components/FormatGuideSheet.kt`
- `app/src/main/java/com/example/core/Models.kt`
- `app/src/main/java/com/example/core/CapabilityPlanner.kt`

Previous errors mentioned:

- `MatrixFilter` private visibility/access problems.
- Missing `EXPERIMENTAL` handling in exhaustive `when` expressions.
- Type mismatch around a row key/index.
- Unresolved `category`, `sourceFormat`, `targetFormat`, and `decision` properties.

### Required implementation

1. Read the complete current files around every compiler-reported line.
2. Determine whether filters are duplicated, shadowed, or incorrectly scoped. Do not simply make every enum public.
3. Prefer one clearly owned filter model or separate uniquely named file-private models if each screen genuinely has different behavior.
4. Ensure every `when` over `CapabilityStatus` handles all current enum values, including `EXPERIMENTAL`, `UNSUPPORTED`, and `DEVICE_UNAVAILABLE` where applicable.
5. Correct collection filtering and row iteration so the index/key and the `MatrixAuditRow` are not confused.
6. Use the actual declared `MatrixAuditRow` members; do not invent properties.
7. Keep excluded source-target pairs separate from runtime-unavailable pairs.
8. Add tests for each filter and empty result state if the filtering logic is extracted into a pure function.

## C. Compile and CI repair

Run commands appropriate to the environment. On Windows PowerShell:

```powershell
.\gradlew.bat --version
.\gradlew.bat :app:compileDebugKotlin
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

On Linux/macOS:

```bash
./gradlew --version
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Use the repository's wrapper when available. Do not silently switch to a different Gradle version.

Then run the full CI-equivalent command used by `.github/workflows/android.yml`.

### Acceptance criteria

- Kotlin debug compilation passes.
- All existing unit/Robolectric tests pass.
- Debug APK assembly passes.
- The merged debug manifest check passes.
- The CI workflow completes successfully on the working branch.
- No conversion behavior was removed to get the build green.

---

# Phase 2 — Conversion contract, registry, and documentation consistency

**Priority:** P0/P1 — product correctness.

## Main objective

Ensure the app, conversion engine, UI, tests, README, and format matrix all describe the same real capabilities.

## Known discrepancy from the previous audit

The current Kotlin `ConversionRegistry.kt` and `CapabilityPlannerTest.kt` indicate **126 source-target contract pairs and 3 explicit exclusions**. The document `docs/FORMAT_AUDIT_MATRIX.md` previously stated **216 pairs and 6 exclusions**. These values must be re-computed from the live source before any edit.

A contract pair is not the same as a conversion that works on every device. Runtime capability depends on the actual engine, codec availability, Android version, input characteristics, and output validator.

## Tasks

1. Calculate the contract count from `ConversionRegistry.ALL_CONTRACT_PAIRS` and exclusions from `ALL_EXCLUSIONS`.
2. Verify the count against `SourceContractRegistryTest.kt` and other registry tests.
3. Generate or update `docs/FORMAT_AUDIT_MATRIX.md` from the live registry/planner so that the numbers cannot silently drift.
4. Keep two concepts separate:
   - **Contract support:** the source-target pair is part of the product's intended format matrix.
   - **Runtime availability:** the current device's actual engine/codec can perform that conversion.
5. Make the UI show only valid selectable targets for the selected source and device.
6. Explain unavailable formats with useful reasons, such as missing encoder, unsupported source container, API restriction, or insufficient temporary storage.
7. Reconcile README feature claims with the actual current Kotlin implementation.
8. Reconcile the Format Guide and any in-app conversion matrix with the registry and planner.
9. Review `CHANGELOG.md` and the Android AI Studio documents; mark old or contradictory documents as archived/superseded instead of leaving them as current instructions.
10. Preserve the original product goals. Do not silently remove a format from the intended roadmap just because the current implementation does not yet support it. Mark it planned/unavailable honestly.

## Specific behavior that must be described honestly

The previous audit identified these limitations; verify them in the current code before documenting them:

- Raster image to SVG currently embeds raster PNG content in an SVG wrapper; this is not vector tracing.
- Raster image to GIF currently produces a single-frame GIF; it does not necessarily preserve source animation.
- The base audio registry currently lists WAV, M4A, and AAC as output formats; MP3, OGG, and FLAC output require an actual compatible encoder path.
- The base video registry currently lists MP4, GIF, and audio extraction outputs; WebM, MOV, MKV, and AVI output require an actual supported engine path.
- PDF conversion is not part of the currently documented supported feature set. Do not add a PDF feature casually or claim it exists unless it is implemented and tested.

## Acceptance criteria

- One generated/current format matrix matches the registry and planner.
- No UI option claims an unsupported conversion is available.
- README, Format Guide, tests, and matrix use consistent terminology and counts.
- Device-specific limitations are visible to users.

---

# Phase 3 — Conversion engine correctness and format expansion

**Priority:** P1 — core product quality.

## Main objective

Make every advertised conversion produce the correct output container, stream, metadata behavior, and file extension. Expand formats only after the current paths are reliable.

## A. Engine architecture

Preserve and improve the current separation:

- `core/ConversionRegistry.kt`: intended conversion contract and target metadata.
- `core/CapabilityPlanner.kt`: device-aware capability decisions.
- `mediaengine/DeviceCodecProbe.kt`: runtime codec inspection.
- `mediaengine/ConversionRouter.kt`: selects and invokes the actual engine.
- `mediaengine/OutputValidator.kt`: validates the result before completion.
- Image, audio, video, SVG, and document engines: perform the actual conversion.

Do not duplicate format routing decisions in UI components. The UI must ask the planner/registry for capability information.

## B. Image engine

Inspect `AndroidImageEngine.kt`, `SvgAdapter.kt`, `FormatDetector.kt`, and `OutputValidator.kt`.

Implement and test:

1. Bounds-first image decoding and safe sample sizing.
2. EXIF orientation handling before transformations.
3. Rotation, flip, crop, resize, brightness, contrast, saturation, and grayscale correctness.
4. JPEG/WEBP quality settings and file-size budget behavior.
5. Transparent-to-JPEG background handling.
6. Correct MIME type and file extension.
7. Large image protection and clean release of intermediate bitmaps.
8. GIF semantics: clearly distinguish single-frame image conversion from animated GIF preservation.
9. ICO parsing/encoding validation and dimension limits.
10. SVG parsing with strict offline behavior, bounded input size, and safe rendering.
11. AVIF support only where an actual supported decoder/encoder exists; test API/device variation.
12. No misleading claim of vectorization when the result is only an SVG wrapper containing raster content.

## C. Audio engine

Inspect `Media3CodecEngine.kt`, `DeviceCodecProbe.kt`, `ConversionRouter.kt`, and `OutputValidator.kt`.

Implement and test:

1. Supported source decoder detection.
2. Supported target encoder detection.
3. WAV PCM format correctness, including RIFF/WAVE headers, sample rate, bit depth, and channel count.
4. AAC/M4A container correctness; do not write raw AAC with an M4A extension or vice versa.
5. Trim start/end handling and invalid-range handling.
6. Volume gain and clipping behavior.
7. Mono/stereo conversion.
8. Sample-rate conversion quality and duration preservation.
9. Cancellation and codec resource release.
10. Malformed, truncated, empty, and unusually long media inputs.
11. Output-track validation with meaningful evidence.

Only add MP3, OGG, FLAC, AMR, or other outputs when a compatible local encoder is actually built, packaged, detected, and tested. Do not rely on a library name or Gradle dependency alone as proof of encoder availability.

## D. Video engine

Inspect `Media3CodecEngine.kt`, `DeviceCodecProbe.kt`, and `OutputValidator.kt`.

Implement and test:

1. Device encoder and decoder capability detection.
2. MP4 output container and expected video/audio tracks.
3. Video rotation/orientation metadata.
4. Resolution and frame-rate settings.
5. Audio preservation and mute behavior.
6. Audio extraction from video.
7. GIF clip duration, FPS, dimension, and frame limits.
8. Cancellation and codec cleanup.
9. Low-RAM behavior, large inputs, and storage exhaustion.
10. Container/codec mismatch detection.

Do not put MP4 data under a `.mov`, `.webm`, `.mkv`, or `.avi` extension. Add each target only when the proper muxer and encoder path is available.

## E. Document and data engine

Inspect `DataDocumentConverter.kt` and its tests.

Implement and test:

1. CSV escaped quotes, commas, custom delimiters, multiline fields, CRLF, and empty fields.
2. TSV parsing and serialization.
3. CSV formula-injection protection, including leading whitespace/control characters followed by spreadsheet formula prefixes.
4. JSON arrays, objects, nested structures, nulls, numbers, and invalid syntax.
5. XML well-formedness and safe parser settings (disable external entity resolution and external DTD access).
6. YAML parsing/serialization with explicit supported-subset behavior and safe alias/depth/size limits.
7. TXT, Markdown, and HTML conversion behavior and documented subset limitations.
8. Invalid UTF-8 and large input handling.
9. Clear errors that tell the user what is unsupported.
10. Avoid reading arbitrarily large files fully into memory. The existing router's `readText()` path should be reviewed against the 10-million-character converter limit; prefer bounded streaming or a deliberate, measured size ceiling.

## F. Output validation

Review `OutputValidator.kt` closely.

- A successful process exit or non-empty file is not enough.
- Verify expected magic bytes/container signature.
- Where Android parsers permit it, verify actual media tracks and stream metadata.
- Verify that video outputs contain a video track.
- Define whether audio is expected, optional, or prohibited for each operation. Test those semantics explicitly.
- Ensure `expectAudioTrack` is not merely reflected in a message while its actual condition is ignored.
- Report the difference between signature-only validation and parser/track-level validation.
- Reject zero-byte, truncated, malformed, and wrongly labelled outputs.
- Never mark a limited signature check as fully verified.

## G. FFmpegKitNext decision

The repository contains an optional FFmpegKitNext build script and documentation. The previous audit did not establish that an FFmpeg adapter is wired into the current conversion router.

Before integrating it:

1. Inspect the actual Gradle dependency path and generated local Maven artifact.
2. Inspect the build script, supported ABIs, configured libraries, encoder list, muxer list, and LGPL/GPL choices.
3. Verify the adapter is callable from `ConversionRouter` and the capability planner.
4. Confirm the app works without it, if the project intends a base/native-only profile.
5. Review third-party license notices and distribution obligations.
6. Check app size and 16 KB native page alignment on the final artifact.
7. Add real device tests for each newly supported route.

Do not introduce a large media dependency or GPL codec merely to inflate the number of supported formats. Prefer a deliberate lightweight engine profile.

## Acceptance criteria

- Every enabled target has a real engine route and output validation.
- Unsupported device routes are disabled with an explanation.
- No incorrect extension/container substitutions occur.
- New formats have unit tests plus actual device or engine integration evidence.
- Conversion output can be reopened/shared/saved by Android applications.

---

# Phase 4 — Queue, foreground service, cancellation, and recovery

**Priority:** P1 — reliability.

## Main objective

Make long-running conversion behavior reliable when the user changes screens, rotates the device, backgrounds the app, cancels a task, or the process is killed.

## Existing architecture to inspect

- `ui/FormatShiftViewModel.kt`
- `service/ConversionForegroundService.kt`
- `storage/HistoryAndPrefsRepository.kt`
- `storage/EntitiesAndDao.kt`
- `storage/FormatShiftDatabase.kt`
- `storage/TempCleanupWorker.kt`
- `storage/ZipExporter.kt`

The previous audit found that conversion work is launched through `viewModelScope`, while the foreground service primarily manages the notification and cancellation signal. Verify this in the current code.

## Required improvements

1. Define one clear owner for each active conversion job.
2. Keep the ViewModel responsible for UI state and user actions; do not make the screen lifecycle the sole owner of long-running work.
3. Evaluate a service-owned coroutine scope for user-visible, user-initiated conversion jobs, with a clearly defined cancellation and teardown path.
4. Respect Android foreground-service launch restrictions, service types, notification behavior, and API-level requirements.
5. Start foreground execution promptly when required; report service-start failures rather than swallowing them silently.
6. Keep Room task journal updates consistent with queued, preparing, running, completed, failed, and cancelled states.
7. Make task state transitions atomic or otherwise protected against conflicting updates.
8. Persist enough input/output metadata to offer a safe retry after process recreation.
9. Do not promise true resume from the middle of a codec operation unless the engine supports it. Restart from the beginning when that is the only safe option.
10. Ensure user cancellation propagates to the engine and releases codec, file, and service resources.
11. Ensure notification cancellation reaches the correct task(s).
12. Handle app process death and OS service termination; clean partial output and present a recoverable interrupted-task notice.
13. Prevent duplicate conversion jobs when the user rapidly taps Convert or Convert All.
14. Enforce conservative heavy-job concurrency using measured device capability, not a UI preference alone.
15. Avoid UI-thread file operations and database work.
16. Keep ZIP creation cancellable and bounded.

## Foreground service design checks

- Confirm `foregroundServiceType` and declared permissions match the actual work.
- Use the correct API-specific startForeground behavior.
- Do not assume the notification permission is always granted.
- Use immutable PendingIntents where appropriate.
- Avoid exported service exposure.
- Handle `onTimeout` and system stop callbacks according to the Android version.
- Keep the service notification truthful and actionable.
- Test the service when the app is backgrounded and when notification permission is denied.

## Acceptance criteria

- Conversion can continue appropriately when the UI is backgrounded.
- UI recreation does not create duplicate work.
- Cancellation actually stops the engine and cleans partial outputs.
- Process-death recovery is deterministic and explained to the user.
- Service startup failure is visible and does not leave the task falsely marked as running.

---

# Phase 5 — Security, privacy, SAF, and temporary-file lifecycle

**Priority:** P1 — security and user trust.

## A. Android manifest and backup policy

Inspect `app/src/main/AndroidManifest.xml`.

The previous audit found an explicit removal of `android.permission.INTERNET`, `allowBackup="true"`, an exported share-receiver alias, a non-exported conversion service, and a non-exported FileProvider.

Tasks:

1. Verify the merged manifests for debug and release variants.
2. Ensure the INTERNET permission is absent if offline-only remains a product requirement.
3. Review every exported activity, alias, receiver, provider, and service.
4. Explicitly document what incoming actions and MIME types the share receiver accepts.
5. Configure Android backup/data-extraction rules intentionally. Decide whether conversion history, settings, task journals, temporary paths, and output files should be backed up or excluded. Do not blindly disable all backup without a product decision.
6. Ensure FileProvider only exposes the smallest required paths.
7. Check release manifest placeholders and merged permissions.

## B. Incoming file and intent validation

Inspect `MainActivity.kt`, the share-receiver alias, `FormatShiftViewModel.handleIncomingIntent`, and `FormatDetector.kt`.

Implement:

- Explicit allow-list handling for supported Intent actions.
- Safe handling of `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, and `ACTION_VIEW`.
- Null/empty URI checks.
- Bounded item count for multiple-file imports.
- File size limits checked from actual streams when metadata is unavailable or untrusted.
- MIME type and extension treated as hints, not proof.
- Magic-byte/content detection where appropriate.
- Graceful handling of expired URI grants and `SecurityException`.
- Persistable URI permission only when supported by the URI provider.
- No assumption that arbitrary `file://` URIs are safe or readable.
- User-friendly errors for revoked or inaccessible files.

## C. Content URI and SAF storage

Inspect `SafStorageHelper.kt` and `HistoryAndPrefsRepository.kt`.

- Verify source URI read access and destination tree write access.
- Verify persisted grants are stored and released appropriately.
- Handle providers that return unknown file size or display name.
- Do not rely on filesystem paths for all content URIs.
- Use streaming copies and bounded buffers.
- Handle low storage, failed output streams, and partial writes.
- Use safe unique output names.
- Never overwrite a user's original input file silently.
- Verify saved outputs can be reopened by their content URI.

## D. SVG and document parsing

- Preserve the SVG offline-only policy.
- Reject active scripts and unsafe external references.
- Configure XML parsers against XXE/external entity access.
- Bound parser depth, input size, and rendered dimensions.
- Test malformed XML/SVG, entity expansion attempts, oversized data, and external hrefs.
- Treat all imported files as untrusted data.

## E. ZIP and temporary files

Inspect `ZipPolicy.kt`, `ZipExporter.kt`, `TempCleanupWorker.kt`, and FileProvider paths.

- Sanitize archive entry names; prevent absolute paths and `../` traversal.
- Guarantee unique names for duplicate inputs.
- Stream archive contents with bounded buffers.
- Enforce uncompressed and free-space limits before starting.
- Make export cancellable and delete partial ZIP files on failure/cancellation.
- Ensure cleanup cannot delete a file still referenced by an active task or accessible history item.
- Confirm the 12-hour cache cleanup policy does not surprise users who expect outputs to remain available.
- Distinguish cache-only outputs from user-saved outputs.
- Avoid deleting files outside the application's owned directories.

## F. Logging and privacy

- Do not log full user file contents, private filenames, URI grants, or sensitive metadata unnecessarily.
- Redact exceptions if they contain paths or user data.
- Keep diagnostics useful without exposing secrets.
- Confirm that no analytics, remote conversion, or networking code has been introduced transitively.

## Acceptance criteria

- Security tests cover malformed intents, hostile input files, URI access failures, ZIP traversal names, and temporary-file cleanup.
- Backup behavior is explicitly configured and documented.
- Merged release manifest matches the offline/privacy contract.
- User-owned files are not deleted or overwritten unexpectedly.

---

# Phase 6 — Architecture, maintainability, and UI/UX

**Priority:** P2 — do after stabilization and core correctness.

## A. Reduce oversized responsibilities safely

Previous audit file sizes included approximately:

- `FormatShiftViewModel.kt`: 55 KB.
- `FormatShiftScreen.kt`: 43 KB.
- `ConversionOptionsSheet.kt`: 50 KB.

Confirm current sizes and responsibilities before refactoring.

Refactor by responsibility rather than by file size alone. Extract only cohesive, testable units such as:

- Conversion queue coordinator.
- Conversion execution/use cases.
- Capability/matrix query use cases.
- Output naming and storage operations.
- UI state models.
- Feature-level Compose screens and components.

Do not add a multi-module architecture, Hilt, or generic abstractions unless there is a demonstrated benefit. Prefer constructor-injected repositories/use cases and simple factories where sufficient.

## B. Suggested package organization

Use this as a direction, not a mandatory mass migration:

```text
com.example/
├── core/
│   ├── models/
│   ├── registry/
│   └── validation/
├── data/
│   ├── database/
│   ├── preferences/
│   └── repository/
├── domain/
│   ├── conversion/
│   ├── queue/
│   └── usecase/
├── media/
│   ├── image/
│   ├── audio/
│   ├── video/
│   └── document/
├── service/
├── feature/
│   ├── home/
│   ├── conversion/
│   ├── history/
│   ├── settings/
│   └── tools/
└── ui/
    ├── components/
    └── theme/
```

Preserve existing package names and imports until a phased migration is justified. Do not move every file at once.

## C. UI/UX improvements

Inspect the current app in a running emulator/device if available. Source inspection alone is not a visual audit.

Improve the following areas without removing existing capabilities:

### Home and file selection

- Make file selection and category shortcuts easy to discover.
- Show recent conversions only when useful.
- Support empty, loading, permission-denied, and unsupported-file states.
- Make share/open-with imports predictable.

### Conversion options

- Group basic and advanced settings.
- Show only options supported by the selected conversion route.
- Explain format/codec limitations before the user starts.
- Avoid exposing settings that the current engine silently ignores.
- Keep defaults safe for lower-memory devices.

### Queue and progress

- Clearly distinguish queued, preparing, running, completed, failed, and cancelled.
- Show per-item progress and batch-level progress.
- Provide useful failure details and retry actions.
- Avoid progress jumps that imply work is complete when it is not.
- Keep controls accessible while processing.

### Preview and history

- Handle large previews without loading full media into memory unnecessarily.
- Display whether output validation was full or limited.
- Make save/share/open behavior clear.
- Handle unavailable cache files in history gracefully.
- Provide search/filtering without slowing large lists.

### Settings and tools

- Explain offline/privacy behavior.
- Explain storage/cache behavior and cleanup.
- Show runtime capability information accurately.
- Keep format-guide claims synchronized with the capability matrix.

### Accessibility and adaptive UI

- Provide meaningful content descriptions for non-decorative icons.
- Support TalkBack and keyboard/switch navigation where applicable.
- Respect system font scaling.
- Verify color contrast in light and dark modes.
- Use adequate touch targets.
- Verify portrait, landscape, and small-screen layouts.
- Use adaptive layouts only where useful; do not overcomplicate a phone-first interface.

## Acceptance criteria

- No working conversion behavior is lost during refactoring.
- UI states accurately represent job state and runtime capability.
- Light/dark/dynamic themes work.
- Core screens pass Compose UI tests and basic accessibility review.

---

# Phase 7 — Automated tests, physical-device QA, and performance

**Priority:** P1 before public release; test work should start earlier and continue through all phases.

## A. Unit tests

Retain and expand the current tests under `app/src/test/java/com/example/`.

Add or improve coverage for:

- Registry counts, exclusions, and target MIME types.
- Capability planner decisions for device profiles.
- Codec probe behavior and unavailable encoders.
- Magic-byte detection with extension mismatch.
- CSV/TSV escaping, multiline values, and formula injection.
- JSON/XML/YAML validation and size/depth limits.
- Output validator failure cases.
- Output filename sanitization.
- ZIP path traversal and duplicate names.
- Queue state transitions, cancellation, retry, and recovery.
- Temporary-file retention/cleanup rules.

## B. Compose UI tests

Test:

- First launch and empty state.
- Add/select files.
- Unsupported format messages.
- Format target selection.
- Conversion option visibility.
- Queue state rendering.
- Cancel/retry actions.
- History display and missing output handling.
- Theme settings.
- Accessibility labels and key interaction paths.

Use stable test tags and semantics. Avoid brittle tests tied to exact layout coordinates.

## C. Instrumentation and integration tests

Add `app/src/androidTest/` tests where needed for:

- SAF picker and content URI access.
- FileProvider sharing.
- Foreground service lifecycle.
- Real MediaExtractor/MediaCodec behavior.
- Process recreation/recovery.
- Export to user-selected storage.

Robolectric tests are not proof of hardware codec compatibility.

## D. Real-device test matrix

Test representative devices and Android API levels available to the project. At minimum, include the previously identified lower-end profile if it is still relevant, and at least one newer Android device.

Record for each test:

- Device model and Android/API version.
- Available RAM and free storage.
- Source format, size, dimensions/duration.
- Target format and options.
- Engine selected.
- Success/failure result.
- Output validation evidence.
- Conversion duration and peak memory if measurable.
- Whether the app remained usable and cancellable.

Do not claim all Android 8–16 devices are supported based on one device.

## E. Performance and stability

- Test high-resolution image inputs and repeated transformations.
- Test long audio/video files.
- Track bitmap memory and avoid duplicate full-size allocations.
- Use bounded heavy-job concurrency.
- Handle low storage and thermal stress gracefully.
- Avoid unnecessary UI recomposition during progress updates.
- Ensure cancellation promptly releases resources.
- Use Android Studio Profiler / Memory Profiler where available.
- Use Macrobenchmark or Baseline Profile only if justified by measurable startup/scroll performance needs.

## Acceptance criteria

- All unit tests pass.
- Compose UI tests pass.
- Instrumentation tests pass where implemented.
- Physical-device test results are recorded, not assumed.
- No severe memory leak, crash, or unrecoverable queue issue remains in tested scenarios.

---

# Phase 8 — Repository hygiene, documentation, and dependency review

**Priority:** P2 — complete before release.

## A. Repository cleanup

The previous tree contained:

- `.kotlin/errors/errors-1795896687714.log`.
- A root `package-lock.json` while the root listing did not show a root `package.json`.
- `.env.example` containing old Express/server settings.
- AI Studio research/implementation documents under `public/assets/aistudio/`.

Before removing anything:

1. Search all references in Gradle scripts, CI, scripts, and documentation.
2. Confirm whether a root npm project or old web tooling remains intentionally.
3. Remove generated compiler logs from Git only after confirming they are not required for debugging/history; add suitable ignore rules for generated local files.
4. Archive or rewrite stale server environment documentation if the server is no longer part of the Android product.
5. Clearly mark old AI Studio documents as superseded or move them under an archive folder only after checking references.
6. Do not remove `scripts/build-ffmpegkit-next.sh`, licensing documents, or native build instructions until their use has been decided.

## B. Documentation set

Maintain one authoritative set:

- `README.md`: what the app currently does, requirements, build/test instructions, and honest supported formats.
- `docs/ARCHITECTURE.md`: app boundaries and job lifecycle.
- `docs/FORMAT_AUDIT_MATRIX.md`: generated/verified contract and runtime capability matrix.
- `docs/SECURITY_PRIVACY.md`: offline behavior, manifest permissions, backup, imports, storage, and file lifecycle.
- `docs/DEVICE_TEST_MATRIX.md`: actual physical-device evidence.
- `docs/RELEASE_CHECKLIST.md`: release steps and verification.
- `CHANGELOG.md`: user-facing changes.

Avoid creating duplicate documents with conflicting claims.

## C. Dependency and license review

- Review `gradle/libs.versions.toml` and resolved dependency tree.
- Identify unnecessary libraries and transitive INTERNET permissions.
- Check current stable versions only when an update solves a concrete issue.
- Review Media3, AndroidSVG, Room, WorkManager, Compose, Kotlin, AGP, and any optional FFmpeg/native dependencies.
- Preserve third-party notices and required licenses.
- Do not enable GPL codecs accidentally.
- Verify native libraries, ABI coverage, APK size, and alignment for the final distribution profile.

## Acceptance criteria

- No generated error logs or irrelevant build artifacts are newly committed.
- README and docs match the current app.
- No unused dependency removal breaks builds.
- Third-party licensing and native artifact notices are complete.

---

# Phase 9 — Release readiness and production build

**Priority:** Final release gate.

## A. Identity and build configuration

Inspect `app/build.gradle.kts`, `gradle/libs.versions.toml`, signing configuration, and the manifest.

The previous audit observed:

- `namespace = "com.example"`.
- An application ID resembling an AI Studio-generated identifier.
- `minSdk = 26`.
- `targetSdk = 36`.
- Release minification and resource shrinking enabled.
- Release signing configured through Gradle properties or environment variables.
- An arm64-focused release ABI filter.

Re-check these values before changing them.

Before public release:

1. Select and confirm a permanent production namespace/application ID.
2. Do not change an already published application ID.
3. Confirm min SDK and target SDK against current Play policy and intended device support.
4. Keep signing credentials outside Git and source code.
5. Verify release signing and key backup procedures.
6. Test R8 rules and resource shrinking against all conversion engines and reflection/native paths.
7. Verify release manifest permissions.
8. Produce a signed release APK/AAB as appropriate.
9. Test installation, upgrade, data migration, and uninstall/reinstall behavior.
10. Verify 16 KB page-size compatibility for every packaged native library and the final APK/AAB if native code is included.
11. Record final artifact hashes and build version.

## B. Final release test

Run at least:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleRelease
```

Use the equivalent `./gradlew` commands on Linux/macOS. If a task does not exist, report that fact and use the project's configured equivalent. A release build is not considered ready until signing, installation, and real-device smoke tests are also complete.

## C. Release checklist

- [ ] Debug compilation succeeds.
- [ ] All unit tests pass.
- [ ] UI tests pass.
- [ ] Instrumentation/device tests are recorded.
- [ ] Debug APK installs and launches.
- [ ] Release build succeeds.
- [ ] Release signing is valid.
- [ ] R8/resource shrinking does not break functionality.
- [ ] Manifest privacy/permissions are verified.
- [ ] Conversion matrix and README are current.
- [ ] Every advertised format route has actual validation evidence.
- [ ] Low storage, cancellation, and interrupted job behavior are tested.
- [ ] File import/export/share behavior is tested.
- [ ] Native ABI and 16 KB alignment are verified when applicable.
- [ ] Licensing and third-party notices are complete.
- [ ] Store listing claims match the actual tested product.

---

# PART III — ANDROID SKILLS TO APPLY

Use the supplied Android Skills repository/ZIP if it is available in the AI Studio project context. Read each complete skill folder, including referenced files. Do not invent skill contents if the ZIP is unavailable.

Relevant skill paths from the supplied skills collection:

```text
devtools/android-cli/SKILL.md
testing/testing-setup/SKILL.md
jetpack-compose/jetpack-compose-performance/SKILL.md
security/android-intent-security/SKILL.md
security/android-permissions-security/SKILL.md
navigation/navigation-3/SKILL.md
jetpack-compose/adaptive/SKILL.md
system/edge-to-edge/SKILL.md
profilers/android-profiler/SKILL.md
performance/anr-audit-and-fix/SKILL.md
performance/r8-analyzer/SKILL.md
play/play-policy-insights/SKILL.md
```

Use them as engineering guidance, not as a reason to add dependencies or rewrite the app. Apply the relevant skill only when the associated phase requires it.

Official Android references to consult and verify against the current SDK:

- Android app architecture: https://developer.android.com/topic/architecture
- Guide to app architecture: https://developer.android.com/topic/architecture/intro
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Foreground service launch restrictions: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Media3 Transformer: https://developer.android.com/media/media3/transformer
- Storage Access Framework: https://developer.android.com/training/data-storage/shared/documents-files
- Auto Backup: https://developer.android.com/identity/data/autobackup
- Bitmap loading: https://developer.android.com/topic/performance/graphics/load-bitmap
- Memory management: https://developer.android.com/topic/performance/memory
- Compose performance: https://developer.android.com/develop/ui/compose/performance
- Accessibility in Compose: https://developer.android.com/develop/ui/compose/accessibility
- Android app quality: https://developer.android.com/docs/quality-guidelines/core-app-quality
- Google Play target API requirements: https://support.google.com/googleplay/android-developer/answer/11926878

Check current documentation at implementation time. Do not rely on old blog posts or outdated snippets when platform behavior may have changed.

---

# PART IV — REQUIRED DELIVERABLES

At the end of the work, provide these outputs in the repository:

1. Fixed and compiling Kotlin/Compose code.
2. Updated automated tests for every behavior changed.
3. One source-generated or source-verified conversion capability matrix.
4. Updated README and architecture/security/device-test documentation.
5. CI workflow passing on the working branch.
6. Debug APK artifact if the environment can build it.
7. Release build only when signing and release configuration are safely available.
8. A final implementation report at `docs/engineering/IMPLEMENTATION_REPORT.md` or another existing authoritative report location.

The implementation report must contain:

- Branch name and final commit SHA.
- Files changed and purpose of each group of changes.
- Build commands actually run and their exact results.
- Tests actually run and their exact results.
- Conversion routes added/fixed and evidence for each.
- Security and privacy checks completed.
- Physical devices and Android versions tested.
- Known limitations and unsupported routes.
- Items not verified because a physical device, signing key, native toolchain, or external environment was unavailable.
- Remaining release blockers.

Do not report a phase as complete merely because code was generated. A phase is complete only when its acceptance criteria are supported by evidence.

---

# PART V — FINAL COMPLETION MATRIX

Fill this table with actual evidence. Do not mark all rows complete by default.

| Phase | Requirement | Status | Evidence / command / test | Remaining work |
|---|---|---|---|---|
| 0 | Baseline audit and safe branch | NOT VERIFIED | | |
| 1 | Kotlin compilation and CI repair | NOT VERIFIED | | |
| 2 | Registry/matrix/docs consistency | NOT VERIFIED | | |
| 3 | Conversion engine correctness | NOT VERIFIED | | |
| 4 | Queue/service/recovery reliability | NOT VERIFIED | | |
| 5 | Security/privacy/storage hardening | NOT VERIFIED | | |
| 6 | Architecture and UI/UX improvements | NOT VERIFIED | | |
| 7 | Automated and device QA | NOT VERIFIED | | |
| 8 | Repository/docs/dependency hygiene | NOT VERIFIED | | |
| 9 | Production release readiness | NOT VERIFIED | | |

## Final instruction to Gemini

Work on the existing FormatShift repository, on a separate branch, and execute the phases in order. Prioritize correctness and evidence over speed or feature count. Fix the current build failures first, then reconcile the actual conversion matrix, then improve conversion engines and lifecycle reliability, then complete security, testing, documentation, and release hardening.

Preserve the app's native Kotlin/Compose identity and offline-first privacy goal. Never substitute fake conversion output, never advertise unsupported formats, never delete user work, and never claim verification that did not occur.

**Continue until every feasible phase has been implemented and verified. For tasks that require a physical device, release credential, or unavailable external system, leave the status as NOT VERIFIED/BLOCKED and provide the exact next verification steps.**
