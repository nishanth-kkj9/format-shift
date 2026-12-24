# FormatShift Android — Baseline Audit

**Date:** 2026-12-24  
**Environment:** Cloud Android build container (no `.git` directory, no connected device/ADB/emulator, no release signing keystore).

## 1. Repository & Branch State

- **Git status / branch / SHA:** `BLOCKED / N/A` — workspace is not a Git repository (`git status` returned `fatal: not a git repository`). No feature branch could be created in this container.
- **Note on upstream reference:** Older GitHub commit `9d5a325eb2bb696ea276cf048ef66add49ac1588` referenced legacy theme symbols (`LocalFormatShiftColors`, `Indigo400`, etc.) and `FormatGuideSheet.kt` / `HistorySheet.kt` compile errors. In this live workspace, those files and symbols are already absent/migrated and debug compilation succeeds.

## 2. Recorded Toolchain & Dependency Versions (from `app/build.gradle.kts` & `gradle/libs.versions.toml`)

| Component | Version |
|---|---|
| Android Gradle Plugin (AGP) | `9.1.1` |
| Kotlin | `2.2.21` |
| KSP | `2.3.6` |
| Gradle (CI workflow) | `9.3.1` |
| Java compatibility | `21` |
| `compileSdk` / `targetSdk` | `36` |
| `minSdk` | `26` |
| `applicationId` | `com.aistudio.formatshift.kxmpzq` |
| `namespace` | `com.example` |
| Compose BOM | `2025.05.00` |
| Lifecycle | `2.9.0` |
| Activity Compose | `1.10.1` |
| Core KTX | `1.16.0` |
| Room | `2.7.1` |
| DataStore Preferences | `1.1.4` |
| WorkManager | `2.10.1` |
| Media3 (`transformer`, `exoplayer`, `ui`, `common`) | `1.6.1` |
| Coil Compose | `2.7.0` |
| AndroidSVG | `1.4` |
| ExifInterface | `1.4.0` |
| kotlinx-serialization-json | `1.8.1` |
| JUnit / Robolectric / Test Core / Coroutines Test | `4.13.2` / `4.14.1` / `1.6.1` / `1.10.2` |

## 3. Repository Map

- **App config & CI:** `build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`, `.github/workflows/android.yml`.
- **Core (`com.example.core`):** `ConversionRegistry.kt`, `CapabilityPlanner.kt`, `Models.kt`, `ZipPolicy.kt`, `FormatUtils.kt` (and supporting helpers).
- **Document engine (`com.example.documentengine`):** `DataDocumentConverter.kt`.
- **Media engine (`com.example.mediaengine`):** `ConversionRouter.kt`, `AndroidImageEngine.kt`, `Media3CodecEngine.kt`, `SvgAdapter.kt`, `DeviceCodecProbe.kt`, `FormatDetector.kt`, `OutputValidator.kt`.
- **Service (`com.example.service`):** `ConversionForegroundService.kt`.
- **Storage (`com.example.storage`):** `SafStorageHelper.kt`, `HistoryAndPrefsRepository.kt`, `FormatShiftDatabase.kt`, `EntitiesAndDao.kt`, `TempCleanupWorker.kt`, `ZipExporter.kt`.
- **UI (`com.example.ui`):** `FormatShiftViewModel.kt`, `FormatShiftScreen.kt`, `ui/components/*` (workflow home, queue cards, batch bar, conversion options sheet, history tab, tools tab, settings screen, header bar), `ui/theme/*`.
- **Tests (`app/src/test/java/com/example`):** `SourceContractRegistryTest.kt`, `CapabilityPlannerTest.kt`, `DataDocumentConverterTest.kt`, `FormatDetectorTest.kt`, `ZipPolicyTest.kt`, `FormatShiftRobolectricTest.kt`.
- **Docs & scripts:** `README.md`, `CHANGELOG.md`, `docs/FORMAT_AUDIT_MATRIX.md`, `docs/SECURITY_PRIVACY.md`, `docs/ARCHITECTURE.md`, `docs/DEVICE_TEST_MATRIX.md`, `docs/RELEASE_CHECKLIST.md`, `docs/FFMPEGKITNEXT.md`, `docs/THIRD_PARTY_NOTICES.md`, `scripts/build-ffmpegkit-next.sh`.
- **Legacy/reference artifacts observed:** `public/assets/aistudio/` (roadmaps/specs), `scripts/build-ffmpegkit-next.sh` (optional native build helper — not wired into base APK). Generated `.kotlin/errors/errors-1795896687714.log` removed and `.kotlin/` added to `.gitignore`.

## 4. Source-of-Truth Conversion Contract

Directly computed from `ConversionRegistry.kt` and pinned by `SourceContractRegistryTest.kt`:

- **Total contract pairs:** **126**
  - Image: 63 pairs (8 sources × 8 targets − `svg -> svg`)
  - Audio: 18 pairs (6 sources × 3 targets)
  - Video: 20 pairs (4 sources × 5 targets)
  - Data: 15 pairs (3 sources × 5 targets)
  - Document: 10 pairs (4 sources × 3 targets − `html -> md`, `htm -> md`)
- **Explicit exclusions:** **3** (`svg -> svg`, `html -> md`, `htm -> md`)
- **Optional FFmpegKitNext:** Not wired in the base APK; only native Android/Media3/AndroidSVG/pure-Kotlin routes are active.
