# FormatShift Android — Architecture

FormatShift is a native Android application written in Kotlin with Jetpack Compose and Material 3. All conversions run locally on the device with `android.permission.INTERNET` removed from the merged manifest.

## Layer Overview

```text
com.example/
├── core/            Route contracts/registry, contract inventory, capability & batch target planners, shared models, ZIP policy
├── documentengine/  Pure-Kotlin data/document parsers and serializers (CSV/TSV/JSON/XML/YAML/TXT/MD/HTML)
├── mediaengine/     Format detector, text content probe, source preflight & Android inspectors, codec probe, router, image/SVG/Media3 engines, output validator
├── service/         Non-exported foreground service (`mediaProcessing` on API 35+)
├── storage/         SAF helper, Room task journal/history DB, DataStore prefs, ZIP exporter, cleanup worker
└── ui/              ViewModel, Compose screens, M3 components, Material 3 theme
```

## Conversion Execution Pipeline

1. **Import & content-first detection:** User selects files via SAF / Photo Picker or shares via `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, or `ACTION_VIEW`. `FormatShiftViewModel.handleIncomingIntent` enforces `content://`/`file://` allow-listing and caps multi-file intents at 50 items. Items enter `TaskState.PROBING` with no selectable targets exposed. `FormatDetector.inspectFromUri` inspects bounded magic signatures, container brands, and strict UTF-8 text probes, keeping ambiguous containers (`3gp`, `mp4`, `ebml`, `webm`, `mkv`) untyped until track inspection and never defaulting unknown binary bytes to `TXT`.
2. **Source & device preflight:** `SourcePreflight.evaluate` combines `DeviceCodecProbe` (including `MediaCodecList` / `CodecCapabilities.isFormatSupported` checks and muxer checks), `MediaExtractor` track inspection, bounds-first raster sample decode / safe offline SVG parsing, and bounded text validation.
3. **Explicit route & batch planning:** `RouteRegistry` binds each implemented route to input requirements, output encoder/muxer requirements, an `ExecutorId`, and a `ValidatorId`. `CapabilityPlanner` and `BatchTargetPlanner` expose only verified eligible targets per item, strict intersections for homogeneous batches, and grouped per-category targets for mixed batches. `ConversionOptionsSheet` gates controls by the selected route's `supportedOptionKeys` and discloses honest limitations.
4. **Live revalidation & staged dispatch:** Immediately before conversion, `ConversionRouter.execute` refuses to overwrite `file://` source files, re-probes live source/route eligibility (failing closed if the route changed or became unavailable), writes exclusively to a unique task-specific staging file under `cacheDir/staging`, and invokes the assigned engine:
   - `EngineType.PURE_KOTLIN` → `DataDocumentConverter` (strict UTF-8, bounded via `readTextBounded` at `10,000,000` chars).
   - `EngineType.ANDROID_IMAGE` / `SVG_RENDERER` → `AndroidImageEngine` / `SvgAdapter`.
   - `EngineType.MEDIA3_MEDIACODEC` → `Media3CodecEngine`.
5. **Output verification & atomic publication:** `OutputValidator.validate` reports explicit `OutputValidationLevel` (`VERIFIED_DECODE_SAMPLE`, `VERIFIED_STRUCTURE`, `CREATED_UNVERIFIED`, `FAILED_VALIDATION`, `NONE`). Only `VERIFIED_STRUCTURE` / `VERIFIED_DECODE_SAMPLE` pass `isAcceptableForCompletion`, publish via `publishStagingFile`, persist to Room task journal/history (before emitting `TaskState.COMPLETED`), and expose output actions. Failed/cancelled staging files are removed in `finally` / `withContext(NonCancellable)`.
6. **Storage & history:** Published outputs live in app-owned cache directories (`converted`, `zips`, `shared`, `exports`) and can be previewed, opened, shared, zipped, or saved to a SAF tree folder (with optional auto-save).

## Task Lifecycle & Reliability

- **Ownership:** `FormatShiftViewModel` tracks queue state (`StateFlow<List<ConversionItem>>`), active coroutine jobs, heavy-job concurrency gating, and cancellation. `ConversionForegroundService` maintains the `mediaProcessing` notification, emits notification cancellation requests (`cancelRequests`), handles `onTimeout`, and emits start/foreground failures via `serviceErrors`.
- **Task journal & recovery:** `HistoryRepository` persists active states (`PREPARING`, `RUNNING`, etc.), terminal states (`COMPLETED`, `CANCELLED`, `FAILED` — using `withContext(NonCancellable)` on cancellation/failure), and `tempOutputPath` in Room (`FormatShiftDatabase`). On restart, `recoverInterruptedTasks()` cleans orphaned partial outputs and surfaces a notice so users can retry cleanly.
- **Cleanup:** `TempCleanupWorker` sweeps expired temporary files across owned cache subdirs while skipping any `tempOutputPath` referenced by interrupted journal entries.
- **Follow-up note:** Migrating long-running conversion coroutine ownership directly into `ConversionForegroundService` remains a future hardening step to validate on physical devices.
