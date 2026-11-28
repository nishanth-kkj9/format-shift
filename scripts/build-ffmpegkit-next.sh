#!/usr/bin/env bash
set -Eeuo pipefail

# Builds the optional LGPL-only FFmpegKitNext Android artifact from a pinned upstream commit.
# Default output: app/local-maven/ (AAR + POM). The base app does not require this repository.

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TAG="v9.0.2"
PINNED_COMMIT="9f04bf1e3c97def70b98e198cb80a57b43ef5b45"
MIN_SDK=26
ABIS="${ABIS:-arm64-v8a}"
WORK_DIR="${WORK_DIR:-$ROOT_DIR/.ffmpegkit-build}"
SOURCE_DIR="$WORK_DIR/ffmpeg-kit-next"
OUTPUT_REPO="$ROOT_DIR/app/local-maven"
EXPECTED_REPO_DIR="bundle-android-aar-$MIN_SDK-maven"
EXPECTED_ARTIFACT_DIR="com/arthenica/ffmpeg-kit-next/9.0.2"
ARTIFACT_NAME="ffmpeg-kit-next-9.0.2"

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

for tool in git python3 unzip sha256sum sed find; do
  command -v "$tool" >/dev/null 2>&1 || fail "Required command not found: $tool"
done
command -v cmake >/dev/null 2>&1 || fail "CMake is required (use the pinned Nix android-r27d profile or install the Android build prerequisites)."
command -v ninja >/dev/null 2>&1 || fail "Ninja is required."
command -v pkg-config >/dev/null 2>&1 || fail "pkg-config is required."
if ! command -v nasm >/dev/null 2>&1 && ! command -v yasm >/dev/null 2>&1; then
  fail "Either nasm or yasm is required."
fi

export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
export ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_NDK_HOME:-}}"
[[ -n "$ANDROID_SDK_ROOT" && -d "$ANDROID_SDK_ROOT" ]] || fail "Set ANDROID_SDK_ROOT (or ANDROID_HOME) to an installed Android SDK."
[[ -n "$ANDROID_NDK_ROOT" && -d "$ANDROID_NDK_ROOT" ]] || fail "Set ANDROID_NDK_ROOT (or ANDROID_NDK_HOME) to an installed Android NDK."

NDK_REVISION="$(sed -n 's/^Pkg.Revision[[:space:]]*=[[:space:]]*//p' "$ANDROID_NDK_ROOT/source.properties" | head -n 1)"
[[ -n "$NDK_REVISION" ]] || fail "Could not read NDK revision from $ANDROID_NDK_ROOT/source.properties."
NDK_MAJOR="${NDK_REVISION%%.*}"
[[ "$NDK_REVISION" == "27.3.13750724" ]] || fail "The pinned FFmpegKitNext v9.0.2 Android profile is built against NDK r27d (27.3.13750724); detected $NDK_REVISION."

ABIS="$(echo "$ABIS" | tr ' ' ',')"
[[ -n "$ABIS" ]] || fail "ABIS must not be empty."
IFS=',' read -r -a ABI_LIST <<< "$ABIS"
for abi in "${ABI_LIST[@]}"; do
  case "$abi" in
    arm64-v8a|x86_64) ;;
    *) fail "Unsupported ABI '$abi'. Supported choices for this app are arm64-v8a and x86_64." ;;
  esac
done

mkdir -p "$WORK_DIR"
if [[ ! -d "$SOURCE_DIR/.git" ]]; then
  git clone --depth 1 --branch "$TAG" https://github.com/arthenica/ffmpeg-kit-next.git "$SOURCE_DIR"
fi

git -C "$SOURCE_DIR" fetch --depth 1 origin "refs/tags/$TAG:refs/tags/$TAG"
git -C "$SOURCE_DIR" checkout --detach "$PINNED_COMMIT"
ACTUAL_COMMIT="$(git -C "$SOURCE_DIR" rev-parse HEAD)"
[[ "$ACTUAL_COMMIT" == "$PINNED_COMMIT" ]] || fail "Upstream source mismatch: expected $PINNED_COMMIT, got $ACTUAL_COMMIT."

echo "Building FFmpegKitNext $TAG ($ACTUAL_COMMIT)"
echo "Android NDK: $NDK_REVISION"
echo "Android API: $MIN_SDK"
echo "ABIs: $ABIS"
echo "License profile: LGPL default; no GPL libraries or --enable-gpl flag."

# These are the exact v9.0.2 option names accepted by scripts/function.sh.
# Built-in FFmpeg encoders (aac, flac, mpeg4, pcm_s16le, gif) need no external library.
# LAME, Vorbis, Opus, libvpx, libaom and dav1d supply the additional app capabilities.
rm -rf "$SOURCE_DIR/prebuilt/$EXPECTED_REPO_DIR"
(
  cd "$SOURCE_DIR"
  ./android.sh \
    "--api-level=$MIN_SDK" \
    "--arch=$ABIS" \
    --no-ffmpeg-kit-protocols \
    --enable-lib-lame \
    --enable-lib-libvorbis \
    --enable-lib-opus \
    --enable-lib-libvpx \
    --enable-lib-libaom \
    --enable-lib-dav1d
)

MAVEN_SOURCE="$SOURCE_DIR/prebuilt/$EXPECTED_REPO_DIR"
ARTIFACT_SOURCE="$MAVEN_SOURCE/$EXPECTED_ARTIFACT_DIR"
AAR_SOURCE="$ARTIFACT_SOURCE/$ARTIFACT_NAME.aar"
POM_SOURCE="$ARTIFACT_SOURCE/$ARTIFACT_NAME.pom"
[[ -s "$AAR_SOURCE" ]] || fail "Expected AAR was not generated: $AAR_SOURCE"
[[ -s "$POM_SOURCE" ]] || fail "Expected Maven POM was not generated: $POM_SOURCE"

mkdir -p "$OUTPUT_REPO/com/arthenica"
rm -rf "$OUTPUT_REPO/com/arthenica/ffmpeg-kit-next"
cp -a "$MAVEN_SOURCE/com/arthenica/ffmpeg-kit-next" "$OUTPUT_REPO/com/arthenica/"
cp "$SOURCE_DIR/LICENSE" "$OUTPUT_REPO/FFMPEGKITNEXT-LICENSE.txt"

READELF="$(find "$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt" -type f -name llvm-readelf -print -quit)"
[[ -x "$READELF" ]] || fail "llvm-readelf was not found in the selected Android NDK."

VERIFY_DIR="$WORK_DIR/verify-aar"
rm -rf "$VERIFY_DIR"
mkdir -p "$VERIFY_DIR"
unzip -q "$AAR_SOURCE" -d "$VERIFY_DIR"
ABIS="$ABIS" python3 - "$READELF" "$VERIFY_DIR" <<'PY'
import os
import pathlib
import subprocess
import sys

readelf = sys.argv[1]
root = pathlib.Path(sys.argv[2])
expected_abis = os.environ.get("ABIS", "").split(",")
for abi in expected_abis:
    if not (root / "jni" / abi).is_dir():
        raise SystemExit(f"ERROR: Requested ABI {abi} is missing from the generated AAR.")
libraries = sorted(root.rglob("*.so"))
if not libraries:
    raise SystemExit("ERROR: AAR contains no native shared libraries.")

failed = False
for library in libraries:
    result = subprocess.run(
        [readelf, "-lW", str(library)],
        check=True,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    load_alignments = []
    for line in result.stdout.splitlines():
        fields = line.split()
        if fields and fields[0] == "LOAD":
            try:
                load_alignments.append(int(fields[-1], 0))
            except ValueError:
                raise SystemExit(f"ERROR: Could not parse LOAD alignment in {library}: {line}")
    if not load_alignments:
        raise SystemExit(f"ERROR: No ELF LOAD segments found in {library}.")
    minimum = min(load_alignments)
    print(f"{library.relative_to(root)}: minimum PT_LOAD p_align=0x{minimum:x}")
    if minimum < 0x4000:
        failed = True

if failed:
    raise SystemExit("ERROR: At least one native library has PT_LOAD alignment below 16 KB.")
print(f"Verified {len(libraries)} native libraries: every PT_LOAD segment is 16 KB aligned.")
PY

(
  cd "$OUTPUT_REPO"
  sha256sum "$EXPECTED_ARTIFACT_DIR/$ARTIFACT_NAME.aar" > "$ARTIFACT_NAME.aar.sha256"
)

echo
echo "FFmpegKitNext local Maven repository created:"
echo "  $OUTPUT_REPO/$EXPECTED_ARTIFACT_DIR/"
echo "  AAR + POM copied; generated artifacts remain ignored by Git."
echo
echo "Next, build and test the app with the optional engine:"
printf '  cd "%s"\n' "$ROOT_DIR"
echo "  gradle -PwithFfmpegKitNext=true :app:testDebugUnitTest :app:assembleDebug --console=plain"
