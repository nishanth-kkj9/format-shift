# FormatShift Android — Physical Device Test Matrix

> **Environment status:** No physical Android device, emulator, or ADB connection is available in this cloud build environment. Every physical-device row below is **NOT VERIFIED**. Do **not** replace `NOT VERIFIED` with `PASS` without actually running the scenario on real hardware and recording all fields.

## Target Device Profiles

| Profile | Device / Model | Android / API | Build Fingerprint | RAM / Free Storage | Status |
|---|---|---|---|---|---|
| API 26 baseline | Record exact model | Android 8.0 (API 26) | Record fingerprint | Record RAM / free MB | NOT VERIFIED |
| HEIC transition | Record exact model | Android 9–10 (API 28–29) | Record fingerprint | Record RAM / free MB | NOT VERIFIED |
| Constrained-RAM arm64 | e.g., Vivo V2069 or equivalent 3–4 GB arm64 device | Android 11–12 (API 30–31) | Record fingerprint | Record RAM / free MB | NOT VERIFIED |
| Modern mid/flagship | arm64 device | Android 14–16 (API 34–36) | Record fingerprint | Record RAM / free MB | NOT VERIFIED |

## Scenario Matrix

| # | Category | Source → Target / Flow | Options / Stress Condition | Selected Route / Engine | Expected Outcome & Evidence | Result |
|---|---|---|---|---|---|---|
| 1 | Detection | PNG named `.jpg`, PDF named `.jpg`, WAV named `.mp4`, unknown binary `.txt`, empty file | Provider MIME conflicts with magic bytes | `FormatDetector` + `SourcePreflight` | Mismatch warning shown for PNG/WAV; unknown/PDF/empty expose zero targets | NOT VERIFIED |
| 2 | Detection | 3GP video-only, 3GP audio-only, 3GP video+audio, ambiguous MP4/WebM/MKV | Track-based classification | `MediaExtractor` + `SourcePreflight` | Category matches real tracks; silent video hides audio extract; audio-only hides MP4/GIF | NOT VERIFIED |
| 3 | Image | PNG / JPG / WEBP cross-convert + alpha PNG → JPG | Resize, rotate, flip, quality, target KB budget, background fill | `image:raster->*` (`ANDROID_IMAGE`) | `VERIFIED_DECODE_SAMPLE`, matching dims, opaque JPG bg, source unchanged | NOT VERIFIED |
| 4 | Image | HEIC / HEIF → PNG / JPG / WEBP | Run on API 26 (hidden) and API 28+ (enabled) | `image:heif->*` (`ANDROID_IMAGE`) | Hidden on API 26; verified decode/output on API 28+ | NOT VERIFIED |
| 5 | Image | SVG → PNG / BMP / ICO / GIF + raster → SVG wrapper | Standard, oversized (>4 MB), script/external-URL SVG | `image:svg->*` / `image:raster->svg` | Unsafe SVGs rejected; wrapper limitation disclosed in UI | NOT VERIFIED |
| 6 | Image | Large camera photo (12 MP+) | Low-RAM device | `ANDROID_IMAGE` | Bounds-first decode completes without OOM or warns clearly | NOT VERIFIED |
| 7 | Audio | MP3 / FLAC / OGG / WAV / M4A / AAC → WAV / M4A / AAC | Trim, volume gain, mono/stereo, sample rate | `audio:any->*` (`MEDIA3_MEDIACODEC`) | `VERIFIED_DECODE_SAMPLE` via `MediaExtractor`, audible playback, duration accurate | NOT VERIFIED |
| 8 | Video | MP4 / MOV / MKV / WEBM / 3GP → MP4 | Mute on/off, resolution cap, high-res 4K/60fps input | `video:any->mp4` (`MEDIA3_MEDIACODEC`) | Video track readable; audio absent when muted; unsupported profiles hidden pre-run | NOT VERIFIED |
| 9 | Video | Video → GIF (>8s and <8s) & Video → M4A / AAC / WAV | FPS/dimension cap, silent video vs audio+video | `video:any->gif` / `video:any->*` | GIF bounded ≤8s & frame-scanned; silent video hides extraction; audio extracts playable | NOT VERIFIED |
| 10 | Data / Doc | CSV / TSV / JSON → JSON / CSV / TSV / XML / YAML; TXT / MD / HTML → TXT / MD / HTML | Escaped quotes, multiline, formula guard, huge near-cap input | `PURE_KOTLIN` | `VERIFIED_STRUCTURE`, invalid UTF-8 / malformed rejected, `html->md` absent | NOT VERIFIED |
| 11 | Batch UI | Homogeneous intersection, empty intersection, mixed categories | Add/remove files while `PROBING` | `BatchTargetPlanner` / Compose UI | No targets while probing; strict intersection; grouped mixed categories; no union | NOT VERIFIED |
| 12 | SAF / Share | `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, `ACTION_VIEW` | Revoked URI permission, low storage, auto-save folder, >50 items | ViewModel / `SafStorageHelper` | Graceful `ACCESS_DENIED` / `RESOURCE_LIMITED`; no silent overwrite; source intact | NOT VERIFIED |
| 13 | Lifecycle | Background conversion during screen off / rotation / cancel | Kill process mid-video; tap notification Cancel; deny `POST_NOTIFICATIONS` | `ConversionForegroundService` / Room | Staging deleted, Room journal `CANCELLED`/recovered cleanly, codecs released | NOT VERIFIED |
| 14 | Accessibility | Home, Options, Queue, History, Settings, Tools | TalkBack, 1.3–2.0× font scale, light/dark/dynamic color, landscape | Compose UI | Readable contrast, 48 dp touch targets, no clipped labels | NOT VERIFIED |
| 15 | Release / 16 KB | Signed release APK/AAB install & upgrade | R8 enabled + `scripts/verify-native-alignment.sh` on Android 15+ | Release build | Clean install, all engine paths survive R8, 16 KB alignment passes | NOT VERIFIED |

## Recording Template (Copy Per Real-Device Run)

- Device model & manufacturer:
- Android version / API level / build fingerprint:
- Total RAM / free storage at run start:
- Source file name, container, size, dimensions / duration:
- Inspected track MIME(s), profile/level, sample rate, channel count:
- Selected target & `routeId` / engine:
- Result (`PASS` / `FAIL` / `BLOCKED`):
- `OutputValidationLevel` & validator detail:
- Conversion duration (ms) & peak memory / error notes:
- Source byte-preservation check (unchanged?):
- Cancellation / staging cleanup / UI responsiveness notes:
