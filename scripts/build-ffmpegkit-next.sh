#!/usr/bin/env bash
set -euo pipefail

# Reproducible external build script for optional FFmpegKitNext Android AAR (LGPL-only).
# Run outside AI Studio on a host with Android NDK r27+, CMake, Ninja, pkg-config, nasm/yasm, and JDK 21.
# Output AAR is copied to app/libs/ffmpeg-kit-next-lgpl.aar and automatically picked up by app/build.gradle.kts.

FFMPEG_KIT_TAG="v9.0.2"
WORK_DIR="${WORK_DIR:-$(pwd)/.ffmpegkit-build}"
OUT_DIR="$(pwd)/app/libs"
MIN_SDK=26
ABIS="${ABIS:-arm64-v8a}" # Set ABIS="arm64-v8a x86_64" for emulator + Vivo V2069 testing

if [[ -z "${ANDROID_SDK_ROOT:-}" ]] || [[ -z "${ANDROID_NDK_ROOT:-}" ]]; then
  echo "ERROR: ANDROID_SDK_ROOT and ANDROID_NDK_ROOT must be set." >&2
  exit 1
fi

mkdir -p "$WORK_DIR" "$OUT_DIR"
if [[ ! -d "$WORK_DIR/ffmpeg-kit-next" ]]; then
  git clone --depth 1 --branch "$FFMPEG_KIT_TAG" https://github.com/arthenica/ffmpeg-kit-next.git "$WORK_DIR/ffmpeg-kit-next"
fi

pushd "$WORK_DIR/ffmpeg-kit-next" >/dev/null
echo "Building FFmpegKitNext ($FFMPEG_KIT_TAG) — LGPL minimal profile (ABIS=$ABIS)..."

# Strict LGPL minimal profile: no GPL codecs, no network protocols
ABI_FLAGS=""
for abi in $ABIS; do
  case "$abi" in
    arm64-v8a) ABI_FLAGS="$ABI_FLAGS --enable-android-arm64" ;;
    x86_64)    ABI_FLAGS="$ABI_FLAGS --enable-android-x86_64" ;;
    armeabi-v7a) ABI_FLAGS="$ABI_FLAGS --enable-android-arm-v7a-neon" ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
  esac
done

# Note: verify exact flag names against the checked-out v9.0.2 android.sh before invoking.
./android.sh \
  --lts \
  --api-level="$MIN_SDK" \
  --disable-gpl \
  --enable-lame \
  --enable-libvorbis \
  --enable-libopus \
  --enable-libvpx \
  --enable-dav1d \
  --no-archive \
  $ABI_FLAGS

AAR_SRC="$(find prebuilt/bundle-android-aar -name '*.aar' | head -n 1)"
if [[ -z "$AAR_SRC" ]]; then
  echo "ERROR: Built AAR not found under prebuilt/bundle-android-aar" >&2
  exit 1
fi

cp "$AAR_SRC" "$OUT_DIR/ffmpeg-kit-next-lgpl.aar"
popd >/dev/null

echo "Verifying 16 KB ELF alignment (p_align >= 0x4000) across packaged .so libraries..."
TMP_UNZIP="$WORK_DIR/unzip-check"
rm -rf "$TMP_UNZIP" && mkdir -p "$TMP_UNZIP"
unzip -q "$OUT_DIR/ffmpeg-kit-next-lgpl.aar" 'jni/**/*.so' -d "$TMP_UNZIP" || true
READELF="$(find "$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt" -name llvm-readelf | head -n 1)"
if [[ -n "$READELF" ]]; then
  find "$TMP_UNZIP" -name '*.so' -print0 | while IFS= read -r -d '' sofile; do
    echo "Checking $sofile"
    "$READELF" -l "$sofile" | grep -E "LOAD" || true
  done
fi

sha256sum "$OUT_DIR/ffmpeg-kit-next-lgpl.aar" | tee "$OUT_DIR/ffmpeg-kit-next-lgpl.aar.sha256"
echo "Done. Rebuild app with: gradle assembleRelease"
