# Changelog

All notable changes to FormatShift Android are documented here. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [Unreleased] — Native Android (Kotlin / Jetpack Compose / Material 3)

### Added
- Native Material 3 workflow Home screen, Settings screen (Dynamic Color, auto-save folder, output naming template, cache management), Queue swipe-to-dismiss with Undo Snackbar, batch progress bar with Share All, History search/filtering/date grouping, Open With action, and image target KB size budget presets.
- Explicit Auto Backup and Android 12+ data-extraction allow-list XMLs (`backup_rules.xml`, `data_extraction_rules.xml`) preserving only DataStore preferences.
- `ConversionForegroundService.serviceErrors` reporting so background start or foreground notification restrictions surface a throttled notice instead of failing silently.
- `ZipPolicy.sanitizeEntryName` protecting ZIP exports against path traversal (`../`, `..\\`), absolute paths, drive prefixes, control characters, and blank entry names.
- `ConversionRouter.readTextBounded` enforcing the `10,000,000`-character limit on reads and textual output validation.
- Hardened XML well-formedness checking in `OutputValidator` disabling DOCTYPE declarations, external entities, XInclude, and external DTD/schema loading.
- Engineering and QA documentation: `docs/engineering/BASELINE_AUDIT.md`, `docs/engineering/IMPLEMENTATION_REPORT.md`, `docs/ARCHITECTURE.md`, `docs/SECURITY_PRIVACY.md`, `docs/DEVICE_TEST_MATRIX.md`, `docs/RELEASE_CHECKLIST.md`.
- Unit and Robolectric tests covering bounded reads, CSV formula guards with leading whitespace, control-character obfuscated `javascript:` URLs, XML/DTD validation, non-local URI scheme rejection, ZIP path traversal sanitization, foreground service error reporting, and malformed JSON/HTML validation.

### Changed
- Reconciled `README.md` and `docs/FORMAT_AUDIT_MATRIX.md` with the live `ConversionRegistry.kt` contract (**126 source/target pairs and 3 explicit exclusions**).
- Aligned `FormatShiftViewModel` cache sizing/clearing with `TempCleanupWorker` across `staging`, `zips`, `converted`, `shared`, and `exports`, while protecting interrupted journal `tempOutputPath` entries from deletion.
- Hardened `handleIncomingIntent` to allow-list `content://`/`file://` URI schemes and cap multi-file share imports at 50 items.
- Tightened `OutputValidator.validateVideo` to mark `verified = false` when mute was requested yet an audio track remains.
- Tightened `DataDocumentConverter` CSV formula guarding (leading whitespace/control chars) and Markdown URL sanitization.
- Replaced deprecated `Icons.Rounded.OpenInNew` references with `Icons.AutoMirrored.Rounded.OpenInNew` and removed unused imports.
- Added `.kotlin/` to `.gitignore` and removed stale generated compiler error log.

### Removed
- Outdated web-app documentation entries (Express/React/Docker/216-pair claims) superseded by the native offline Android codebase.

## [1.0.0] — Initial Native Android Baseline
- Offline-first Kotlin/Compose/Material 3 file converter with `ConversionRegistry`, `CapabilityPlanner`, `DeviceCodecProbe`, `AndroidImageEngine`, `SvgAdapter`, `Media3CodecEngine`, `DataDocumentConverter`, `OutputValidator`, Room task journal, DataStore preferences, SAF storage helper, and `ConversionForegroundService` (`android.permission.INTERNET` removed).
