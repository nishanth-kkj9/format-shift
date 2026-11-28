#!/usr/bin/env bash
set -Eeuo pipefail

ARTIFACT="${1:-}"
[[ -n "$ARTIFACT" && -f "$ARTIFACT" ]] || {
  echo "Usage: bash scripts/verify-native-alignment.sh <app.apk|library.aar>" >&2
  exit 2
}

export ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-${ANDROID_NDK_HOME:-}}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
[[ -n "$ANDROID_NDK_ROOT" && -d "$ANDROID_NDK_ROOT" ]] || {
  echo "Set ANDROID_NDK_ROOT to the installed Android NDK." >&2
  exit 1
}
READELF="$(find "$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt" -type f -name llvm-readelf -print -quit)"
[[ -x "$READELF" ]] || {
  echo "NDK llvm-readelf not found." >&2
  exit 1
}

case "${ARTIFACT##*.}" in
  apk)
    [[ -n "$ANDROID_SDK_ROOT" ]] || {
      echo "Set ANDROID_SDK_ROOT to check APK ZIP alignment." >&2
      exit 1
    }
    ZIPALIGN="$(find "$ANDROID_SDK_ROOT/build-tools" -type f -name zipalign -print | sort -V | tail -n 1)"
    [[ -x "$ZIPALIGN" ]] || {
      echo "Android zipalign was not found under $ANDROID_SDK_ROOT/build-tools." >&2
      exit 1
    }
    "$ZIPALIGN" -c -P 16 -v 4 "$ARTIFACT"
    ;;
  aar) ;;
  *) echo "Expected an .apk or .aar file." >&2; exit 2 ;;
esac

TEMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TEMP_DIR"' EXIT
unzip -q "$ARTIFACT" -d "$TEMP_DIR"

python3 - "$READELF" "$TEMP_DIR" "${ARTIFACT##*.}" <<'PY'
import pathlib
import subprocess
import sys

readelf, root_arg, extension = sys.argv[1:]
root = pathlib.Path(root_arg)
libraries = sorted(root.rglob("*.so"))
if not libraries:
    if extension == "apk":
        print("No native .so files are packaged in this APK; ELF alignment check is not applicable.")
        raise SystemExit(0)
    raise SystemExit("ERROR: The AAR contains no native .so files.")

bad = []
for library in libraries:
    result = subprocess.run(
        [readelf, "-lW", str(library)],
        check=True,
        capture_output=True,
        text=True,
    )
    aligns = []
    for line in result.stdout.splitlines():
        fields = line.split()
        if fields and fields[0] == "LOAD":
            try:
                aligns.append(int(fields[-1], 0))
            except ValueError:
                raise SystemExit(f"ERROR: Invalid PT_LOAD alignment: {line}")
    if not aligns:
        raise SystemExit(f"ERROR: No PT_LOAD segments found in {library}")
    smallest = min(aligns)
    print(f"{library.relative_to(root)}: minimum PT_LOAD p_align=0x{smallest:x}")
    if smallest < 0x4000:
        bad.append(library)

if bad:
    print("ERROR: These libraries have a PT_LOAD segment below 16 KB:")
    for item in bad:
        print(f"  {item}")
    raise SystemExit(1)

print(f"PASS: all {len(libraries)} native libraries have PT_LOAD alignment >= 16 KB.")
PY
