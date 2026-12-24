# FormatShift Android — Release Checklist

Track every gate before publishing a production APK or AAB. Checkmarks reflect evidence from the current cloud build environment; unchecked items require local Git, release credentials, or physical hardware.

## Build, Tests & Static Checks

- [x] Debug Kotlin compilation succeeds (`gradle :app:compileDebugKotlin`).
- [x] Local JVM and Robolectric unit tests pass (`gradle :app:testDebugUnitTest`).
- [x] Debug APK assembles (`gradle :app:assembleDebug`).
- [x] Release build with R8 minification, resource shrinking, and `lintVitalRelease` succeeds (unsigned: `gradle :app:assembleRelease`).
- [x] Merged debug and release manifests verified free of `android.permission.INTERNET`.
- [x] Explicit Auto Backup / data-extraction allow-list configured (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- [x] `gradle :app:lintDebug` passes with 0 errors (59 non-fatal warnings remain, mainly dependency updates and unused resources).
- [ ] GitHub Actions CI passes on a dedicated feature/fix branch and PR.

## Release Identity, Signing & Packaging

- [ ] Confirm final production `applicationId` (currently `com.aistudio.formatshift.kxmpzq`).
- [ ] Supply production keystore via Gradle properties or environment variables outside Git (`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`).
- [ ] Verify release keystore backup procedure.
- [ ] Produce signed release APK/AAB and record SHA-256 artifact hash and `versionCode` / `versionName`.
- [ ] Verify 16 KB page-size alignment on final APK/AAB and packaged native libraries.
- [ ] Confirm `targetSdk = 36` and `minSdk = 26` against current Google Play requirements.

## Device & Quality Verification

- [ ] Complete `docs/DEVICE_TEST_MATRIX.md` on constrained-RAM and modern Android devices.
- [ ] Verify R8-shrunk release build runs real Image, SVG, Audio, Video, and Data/Document conversions without reflection or shrinking failures.
- [ ] Verify SAF picker, auto-save folder, FileProvider sharing, Open With, and revoked URI grant handling.
- [ ] Verify cancellation, backgrounding, denied `POST_NOTIFICATIONS`, low storage, and interrupted-task recovery on device.
- [ ] Verify TalkBack, font scaling, contrast, landscape, and small-screen layouts.
- [ ] Verify third-party notices (`docs/THIRD_PARTY_NOTICES.md`) and store listing claims match `docs/FORMAT_AUDIT_MATRIX.md`.
