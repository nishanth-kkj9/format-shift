# Optional FFmpegKitNext build and integration

FormatShift uses FFmpegKitNext only as an **optional local engine**. The normal Android app builds without its classes or native libraries and does not download conversion engines at runtime.

## Pinned upstream source

- Repository: https://github.com/arthenica/ffmpeg-kit-next
- Release tag: `v9.0.2`
- Expected source commit: `9f04bf1e3c97def70b98e198cb80a57b43ef5b45`
- Android API floor for this app: 26
- Default native ABI: `arm64-v8a`; optionally add `x86_64` for emulator verification.

The upstream Android guide states that FFmpegKitNext is source-only and generates a local Maven repository containing both an AAR and POM. This project consumes that local repository, not a copied AAR with missing dependency metadata.

## Recommended build host

Use Linux or Ubuntu under WSL2, not MSYS2 Bash. FFmpegKitNext documents a Nix-based Android profile named `android-r27d` as its recommended/reproducible route. Its non-Nix workflow is also supported when the Android SDK, NDK r27d, CMake, Ninja, pkg-config and required host tools are installed.

The build script requires an Android NDK r27 installation and validates the source checkout against the pinned release commit. It explicitly limits the profile to LGPL-default libraries and arm64-v8a unless you override `ABIS`.

## Build the optional local Maven repository

From the repository root inside Linux/WSL2:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export ANDROID_NDK_ROOT="$ANDROID_SDK_ROOT/ndk/<installed-r27-directory>"
ABIS=arm64-v8a bash scripts/build-ffmpegkit-next.sh
```

Use the actual installed NDK directory shown under `$ANDROID_SDK_ROOT/ndk`; do not copy the placeholder literally. To build an emulator variant too:

```bash
ABIS=arm64-v8a,x86_64 bash scripts/build-ffmpegkit-next.sh
```

The script generates:

```text
app/local-maven/
└── com/arthenica/ffmpeg-kit-next/9.0.2/
    ├── ffmpeg-kit-next-9.0.2.aar
    └── ffmpeg-kit-next-9.0.2.pom
```

The POM is required for the artifact's transitive dependencies. The generated local Maven folder and native build workspace are ignored by Git.

## Build and test with FFmpeg enabled

```bash
gradle -PwithFfmpegKitNext=true :app:testDebugUnitTest :app:assembleDebug --console=plain
```

For the normal lightweight base application, omit the Gradle property:

```bash
gradle :app:testDebugUnitTest :app:assembleDebug --console=plain
```

No Android INTERNET permission is added for this optional integration. Gradle resolves the local AAR and its declared build dependencies during development; the app does not fetch FFmpeg binaries or call a remote conversion service at runtime.

## 16 KB native alignment

The pinned v9.0.2 Android build script sets 16 KB maximum/common page-size linker flags for arm64-v8a and x86_64. The project build script independently extracts every `.so` from the generated AAR and checks each ELF `PT_LOAD` segment using NDK `llvm-readelf`. This is a binary verification, not a claim based only on flags.

After building the APK with the optional AAR, run:

```bash
bash scripts/verify-native-alignment.sh app/build/outputs/apk/debug/app-debug.apk
```

The verifier checks APK ZIP alignment with Android `zipalign -P 16` and checks native ELF LOAD alignment. Run it on the actual APK you intend to distribute. If the optional artifact is absent, there may be no native libraries to inspect.

## Release signing

The project no longer signs a release build with the Android debug keystore. Release signing is configured only when all four of these Gradle properties or environment variables are supplied:

- `releaseStoreFile` / `RELEASE_STORE_FILE`
- `releaseStorePassword` / `RELEASE_STORE_PASSWORD`
- `releaseKeyAlias` / `RELEASE_KEY_ALIAS`
- `releaseKeyPassword` / `RELEASE_KEY_PASSWORD`

Without them, a release APK is unsigned. Keep the keystore and passwords outside Git and out of the source tree.

## Licensing

The selected build does not pass `--enable-gpl` and does not enable FFmpegKitNext's GPL-only libraries (x264, x265, xvidcore, rubberband, vid.stab). FFmpegKitNext's own license is LGPL-3.0. LAME, Vorbis, Opus, libvpx, libaom and dav1d each carry their own notices; preserve the generated AAR's license resources and review the exact library versions in the generated binary before redistributing it. See [Third-party notices](THIRD_PARTY_NOTICES.md).

## Current limitations

- The optional native build has not been executed by the repository's source-only CI.
- A native AAR build, final APK alignment check and physical Vivo V2069 codec/SAF/foreground-service tests are still required before publishing a release.
- The package ID remains unchanged. Choose a permanent application ID before a public Play Store release.
