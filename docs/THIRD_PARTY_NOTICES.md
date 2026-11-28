# Third-Party Notices — FormatShift Android

- **FormatShift Android** — MIT License.
- **AndroidX (Core, Lifecycle, Activity, Compose, Material 3, Room, DataStore, WorkManager, Media3, ExifInterface)** — Apache License 2.0.
- **Kotlin, kotlinx.coroutines, kotlinx.serialization** — Apache License 2.0.
- **Coil (`io.coil-kt:coil-compose`)** — Apache License 2.0.
- **AndroidSVG (`com.caverock:androidsvg-aar:1.4`)** — Apache License 2.0. FormatShift uses an offline-only external-resource resolver.

## Optional FFmpegKitNext

- Upstream: [arthenica/ffmpeg-kit-next](https://github.com/arthenica/ffmpeg-kit-next), pinned to tag **v9.0.2** / commit `9f04bf1e3c97def70b98e198cb80a57b43ef5b45`.
- It is not bundled in the base APK. Build it locally and enable it with `-PwithFfmpegKitNext=true`.
- The provided profile leaves the upstream GPL option disabled and does not enable the GPL-only libraries listed by FFmpegKitNext. FFmpegKitNext itself is distributed under LGPL-3.0.
- The optional build enables LAME, libvorbis, Opus, libvpx, libaom, and dav1d. These components have their own license and attribution requirements. Keep the generated AAR's license resources and the upstream repository's license/notice files with the build. The build script copies the FFmpegKitNext upstream license alongside the generated local Maven artifact.
- The exact license set for a distributed binary must be checked against the actual generated AAR and enabled library revisions. This notice is a project summary, not legal advice or a substitute for distribution-compliance review.

The generated AAR and Maven POM are stored under `app/local-maven/` locally and are intentionally ignored by Git. Do not commit proprietary signing keys or generated binaries to the source repository.
