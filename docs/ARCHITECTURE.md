# FormatShift Android — Architecture

FormatShift is a native Android application written in Kotlin with Jetpack Compose and Material 3. All conversions run locally on the device with `android.permission.INTERNET` removed from the merged manifest.

## Layer Overview

```text
com.example/
├── core/            Contract registry, capability planner, shared models, ZIP policy
├── documentengine/  Pure-Kotlin data/document parsers and serializers (CSV/TSV/JSON/XML/YAML/TXT/MD/HTML)
├── mediaengine/     Codec probe, format detector, router, image/SVG/Media3 engines, output validator
├── service/         Non-exported foreground service (`mediaProcessing` on API 35+)
├── storage/         SAF helper, Room task journal/history DB, DataStore prefs, ZIP exporter, cleanup worker
└── ui/              ViewModel, Compose screens, M3 components, Material 3 theme
```

## Conversion Execution Pipeline

1. **Import & detection:** User selects files via SAF / Photo Picker or shares via `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, or `ACTION_VIEW`. `FormatShiftViewModel.handleIncomingIntent` enforces `content://`/`file://` allow-listing and caps multi-file intents at 50 items. `FormatDetector` combines extension, MIME hint, and header magic bytes.
2. **Capability planning:** `DeviceCodecProbe` inspects available codecs and RAM constraints. `CapabilityPlanner` maps `(category, source, target, device, options)` to a `CapabilityDecision` using `ConversionRegistry` (126 contract pairs, 3 explicit exclusions). UI asks the planner rather than duplicating routing rules.
3. **Dispatch:** `ConversionRouter` invokes the assigned engine:
   - `EngineType.PURE_KOTLIN` → `DataDocumentConverter` (bounded via `readTextBounded` at `10,000,000` chars).
   - `EngineType.ANDROID_IMAGE` / `SVG_RENDERER` → `AndroidImageEngine` / `SvgAdapter`.
   - `EngineType.MEDIA3_CODEC` → `Media3CodecEngine`.
4. **Validation:** `OutputValidator` checks file existence/size, container magic bytes, Bitmap bounds, XML well-formedness (DTD/external entities disabled), JSON syntax, bounded text size, and media tracks via `MediaExtractor` (including mute mismatch checks). Signature-only host checks are explicitly marked `verified = false`.
5. **Storage & history:** Converted files are written to app-owned cache directories (`converted`, `staging`, `zips`, `shared`, `exports`). Users can preview, open with another app, share, export batch ZIP, or save to a SAF tree folder (with optional auto-save).

## Task Lifecycle & Reliability

- **Ownership:** `FormatShiftViewModel` tracks queue state (`StateFlow<List<ConversionItem>>`), active coroutine jobs, heavy-job concurrency gating, and cancellation. `ConversionForegroundService` maintains the `mediaProcessing` notification, emits notification cancellation requests (`cancelRequests`), handles `onTimeout`, and emits start/foreground failures via `serviceErrors` (throttled toast in the UI).
- **Task journal & recovery:** `HistoryRepository` persists active states (`PREPARING`, `RUNNING`, etc.) and `tempOutputPath` in Room (`FormatShiftDatabase`). On restart, `recoverInterruptedTasks()` cleans orphaned partial outputs and surfaces a notice so users can retry cleanly.
- **Cleanup:** `TempCleanupWorker` sweeps expired temporary files across owned cache subdirs while skipping any `tempOutputPath` referenced by interrupted journal entries.
- **Future improvement note:** Migrating long-running conversion coroutine ownership directly into `ConversionForegroundService` remains documented in `IMPLEMENTATION_REPORT.md` as a follow-up architectural hardening step to validate on physical devices.
