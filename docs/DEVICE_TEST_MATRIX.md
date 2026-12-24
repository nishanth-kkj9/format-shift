# FormatShift Android — Physical Device Test Matrix

> **Environment status:** No physical Android device, emulator, or ADB connection is available in this cloud build environment. Every row below is currently **NOT VERIFIED** and must be executed on real hardware before public release.

## Test Devices to Cover

| Profile | Device / Model | Android / API | RAM / Free Storage | Status |
|---|---|---|---|---|
| Lower-end / constrained RAM | e.g., Vivo V2069 or equivalent 3–4 GB arm64 device | Android 11–12 (API 30–31) | Record exact values | NOT VERIFIED |
| Modern mid/flagship | arm64 device | Android 14–16 (API 34–36) | Record exact values | NOT VERIFIED |

## Scenario Matrix

| # | Category | Source → Target / Flow | Options / Stress Condition | Engine | Expected Outcome & Evidence | Result |
|---|---|---|---|---|---|---|
| 1 | Image | PNG / JPG / WEBP cross-convert | Resize, rotate, flip, quality, target KB budget | `ANDROID_IMAGE` | Correct output bounds, EXIF orientation, valid magic bytes | NOT VERIFIED |
| 2 | Image | Transparent PNG → JPG | Background compositing | `ANDROID_IMAGE` | Clean opaque background, no black alpha artifacts | NOT VERIFIED |
| 3 | Image | SVG → PNG / BMP / ICO / GIF | Standard + oversized SVG + malformed/script SVG | `SVG_RENDERER` | Safe offline rasterization; script/remote URLs rejected | NOT VERIFIED |
| 4 | Image | Large camera photo (12 MP+) | Low-RAM device | `ANDROID_IMAGE` | Bounds-first decode succeeds without OOM | NOT VERIFIED |
| 5 | Audio | MP3 / FLAC / OGG → WAV / M4A / AAC | Trim, volume gain, mono/stereo, sample rate | `MEDIA3_CODEC` | Readable audio track confirmed by `MediaExtractor` and playback | NOT VERIFIED |
| 6 | Video | MP4 / MOV / MKV / WEBM → MP4 | Mute on/off, resolution cap | `MEDIA3_CODEC` | Readable video track; audio absent when mute requested | NOT VERIFIED |
| 7 | Video | Video → GIF / M4A / AAC / WAV | Clip duration, FPS, dimension cap | `MEDIA3_CODEC` | Valid GIF / audio-only container, bounded temp disk | NOT VERIFIED |
| 8 | Data/Doc | CSV / TSV / JSON / XML / YAML / TXT / MD / HTML | Escaped quotes, multiline, formula guard, huge input | `PURE_KOTLIN` | Exact syntax validation, bounded memory, safe CSV/HTML | NOT VERIFIED |
| 9 | SAF / Share | `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, `ACTION_VIEW` | Revoked URI grant, >50 items, save to SAF folder | ViewModel / `SafStorageHelper` | Graceful errors, no silent overwrite, reopened output matches | NOT VERIFIED |
| 10 | Service / Recovery | Background conversion during screen off / rotation | Kill process mid-video; tap notification Cancel; deny `POST_NOTIFICATIONS` | `ConversionForegroundService` / Room | Cancellation releases codec & cleans temp files; recovery notice appears | NOT VERIFIED |
| 11 | Accessibility / UI | Home, Options, Queue, History, Settings, Tools | TalkBack, 1.3–2.0× font scale, light/dark/dynamic color, landscape | Compose UI | All controls reachable, 48 dp touch targets, readable contrast | NOT VERIFIED |
| 12 | Release / 16 KB | Signed release APK/AAB install & upgrade | `zipalign` / native alignment check on Android 15+ | Release build | Clean install, R8 doesn't break any engine path | NOT VERIFIED |

## Recording Template (Copy Per Run)

- Device model & API level:
- Available RAM / free storage:
- Source format, size, dimensions/duration:
- Target format & options:
- Engine selected:
- Result (PASS / FAIL) & validation detail:
- Duration & peak memory (if measured):
- Notes / UI responsiveness / cancellation behavior:
