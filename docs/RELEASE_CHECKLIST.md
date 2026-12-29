# FormatShift Android — Release Checklist

Track every gate before publishing a production APK or AAB. Checked items reflect **actual executed commands** in the current cloud build environment; unchecked items require Git/GitHub CI, real release signing credentials, or physical Android hardware.

> **Current status:** **NOT production-ready yet.** Automated local debug checks pass, but GitHub Actions CI, signed release packaging, and physical-device QA remain unverified.

## Build, Tests & Static Checks (Local Cloud Environment)

- [x] Debug Kotlin compilation succeeds (`./gradlew :app:compileDebugKotlin`).
- [x] Local JVM and Robolectric unit tests pass: **128 tests, 0 failures, 0 errors, 0 skipped** (`./gradlew :app:testDebugUnitTest`).
- [x] Debug APK assembles (`./gradlew :app:assembleDebug`).
- [x] `./gradlew :app:lintDebug` passes with **0 errors, 60 warnings**.
- [x] Merged debug manifest verified free of `android.permission.INTERNET` (`app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`).
- [x] Debug APK 16 KB ZIP alignment (`zipalign -c -P 16 -v 4`) and ELF64 `PT_LOAD` segment alignment (`0x4000` / 16384 bytes) verified for all 4 packaged AndroidX `.so` libraries (`libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` for `arm64-v8a` and `x86_64`).
- [x] Explicit Auto Backup / data-extraction allow-list configured (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- [ ] GitHub Actions CI (`.github/workflows/android.yml`) passes on the pushed feature branch and PR (**blocked locally:** no `.git` repo or GitHub runner in this container).
- [ ] `scripts/verify-native-alignment.sh` run with NDK `llvm-readelf` on the **signed release** APK/AAB (**blocked locally:** `ANDROID_NDK_ROOT` not installed and no signed release artifact).

## Release Identity, Signing & Store Requirements

- [ ] Confirm final production `applicationId` (currently `com.aistudio.formatshift.kxmpzq`) and `namespace` (currently `com.example`).
- [ ] Supply production keystore via Gradle properties or environment variables outside Git (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`).
- [ ] Verify release keystore backup procedure.
- [ ] Produce **signed** release APK/AAB (`:app:assembleRelease` / `:app:bundleRelease`) and record SHA-256 hash, `versionCode = 1`, `versionName = "1.0.0"`.
- [ ] Verify `targetSdk = 36`, `compileSdk = 36`, `minSdk = 26`, and Play policy compliance against current Google Play submission deadlines.
- [ ] Confirm `docs/THIRD_PARTY_NOTICES.md` matches the final distributed artifact (note: optional FFmpegKitNext LGPL-3.0 is **not** bundled in the base APK).

## Device & Quality Verification

- [ ] Complete `docs/DEVICE_TEST_MATRIX.md` across API 26–36 physical devices (constrained-RAM + modern hardware).
- [ ] Verify R8-shrunk **signed release** build runs Image, SVG, Audio, Video, and Data/Document routes without reflection/shrinking failures.
- [ ] Verify SAF picker, auto-save folder, FileProvider sharing, Open With, revoked URI grants, and low-storage handling on device.
- [ ] Verify cancellation, backgrounding, denied `POST_NOTIFICATIONS`, process death, and Room task-journal recovery on device.
- [ ] Verify TalkBack, font scaling, contrast, landscape, and small-screen layouts on device.
- [ ] Confirm store listing copy matches `README.md` and `docs/FORMAT_AUDIT_MATRIX.md` (no "universal compatibility" or unverified format claims).
