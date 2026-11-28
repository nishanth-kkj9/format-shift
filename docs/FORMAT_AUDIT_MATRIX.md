# FormatShift Android — Runtime Capability Matrix

The registry contains **216 source/target contract pairs and 6 explicit exclusions**. A contract pair is not a promise that every phone can execute it. Runtime availability is determined independently by `CapabilityPlanner`, Android codec discovery, and (when installed) the actual FFmpegKitNext encoder/decoder lists.

## Base APK (no FFmpegKitNext artifact)

| Area | Runtime path | Status / limitations |
| --- | --- | --- |
| JSON / CSV / TSV / XML / YAML | Pure Kotlin | Available offline. Input parsing has documented size/depth limits; validate complex CSV/YAML/XML data before production use. |
| TXT / Markdown / HTML | Pure Kotlin | Available offline. The Markdown and HTML processors implement a supported subset, not every web-standard feature. |
| PNG / JPG / JPEG / WEBP / BMP / ICO | Android bitmap engine | Available through Android platform decoding/encoding, subject to memory and source decode support. |
| Raster image -> GIF | Android bitmap/GIF writer | Produces a **single-frame GIF** from a bitmap conversion; it does not preserve animation from an animated source GIF. |
| Raster image -> SVG | Android image engine | Embeds a PNG in an SVG wrapper. This is **not vector tracing**. |
| SVG input -> PNG / JPG / JPEG / WEBP / SVG | AndroidSVG | Offline renderer. External URLs and scripts are not loaded; SVG filters and other unsupported features may render differently. |
| AVIF input/output | Android platform / optional FFmpegKitNext | API 31+ and device decoder support affect platform decoding. AVIF encoding requires the optional local FFmpegKitNext AV1 encoder. |
| Audio -> WAV / AAC / M4A | MediaCodec / Media3 | Beta, dependent on the device's audio decoder/encoder and media-container support. Requires physical-device testing. |
| Video -> MP4 / audio extraction / GIF | Media3 / MediaCodec | Beta and device dependent. MP4 via Media3 is advertised only when the required platform encoders are present. |
| MOV / WebM / MKV / AVI and MP3 / OGG / FLAC | Not generally available | The base app must mark these unavailable unless a compatible local FFmpeg capability is detected. |

## Optional local FFmpegKitNext profile

Build with `scripts/build-ffmpegkit-next.sh`, then enable the generated local Maven repository with `-PwithFfmpegKitNext=true`. The default native build target is **arm64-v8a**; x86_64 can be added for emulator testing.

The pinned FFmpegKitNext v9.0.2 profile enables the LGPL-default FFmpeg build plus these optional libraries:

- LAME for `libmp3lame` MP3 output.
- libvorbis for OGG/Vorbis output.
- Opus for `libopus` audio.
- libvpx for VP8/VP9 video in WebM.
- libaom for AV1/AVIF encoding.
- dav1d for AV1 decoding.

The planner checks the relevant codec names. Merely including the AAR does not unlock every format. The FFmpeg adapter supplies explicit container/muxer choices and never substitutes MP4 data under a MOV or WebM extension.

| Output family | Required runtime encoders / muxer |
| --- | --- |
| MP3 | `libmp3lame` |
| OGG | `libvorbis` |
| FLAC | `flac` |
| AAC / M4A / WAV | FFmpeg built-in `aac` / `pcm_s16le`, or the platform engine where applicable |
| MP4 / MOV / MKV | FFmpeg built-in `mpeg4` + `aac` and the matching muxer |
| AVI | FFmpeg built-in `mpeg4`, `libmp3lame`, and AVI muxer |
| WebM | `libvpx-vp9` (or `libvpx`) + `libopus` and WebM muxer |
| AVIF | `libaom-av1` + AVIF muxer |
| Video -> GIF | FFmpeg's built-in GIF encoder when the source container requires FFmpeg demuxing |

The selected profile intentionally does not enable GPL libraries such as x264, x265, xvidcore, rubberband, or vid.stab. FFmpegKitNext's upstream and third-party license resources must be retained with any distributed optional build; see [Third-party notices](THIRD_PARTY_NOTICES.md) and [FFmpegKitNext build instructions](FFMPEGKITNEXT.md).

## Validation and device testing

- `ValidationEvidence.verified=true` means the platform parser inspected the expected media track(s). When only a container signature can be checked, the app records `verified=false` and explicitly describes that weaker evidence.
- JVM/Robolectric tests cover deterministic conversion logic and capability decisions. They do not prove hardware MediaCodec behavior.
- **Required before release:** test the APK on a physical Vivo V2069 (Android 11) for SAF file access, image memory use, audio/video playback/encoding, foreground service/cancellation, and long-running conversion behavior.
- Verify the final APK's native ELF LOAD segment alignment and APK zip alignment after the optional FFmpeg AAR has been integrated. Do not infer 16 KB compatibility from NDK version or build flags alone.
