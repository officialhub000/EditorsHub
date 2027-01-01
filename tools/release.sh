#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
. tools/env.sh
BUMP=""
for arg in "$@"; do
    case "$arg" in
        patch|minor|major) BUMP="$arg" ;;
        *) echo "usage: tools/release.sh [patch|minor|major]" >&2; exit 2 ;;
    esac
done
[ -f signing.properties ] || { echo "release.sh: signing.properties is missing, so the APKs would be left unsigned (docs/BUILD.md, section 6)" >&2; exit 1; }

SAVED=""
restore() {
    status=$?
    if [ -n "$SAVED" ]; then
        if [ "$status" -ne 0 ]; then cp "$SAVED" version.properties; echo "release failed: version.properties is back to its old value" >&2; fi
        rm -f "$SAVED"
    fi
}
trap restore EXIT
if [ -n "$BUMP" ]; then
    SAVED="$(mktemp)"
    cp version.properties "$SAVED"
    python3 - "$BUMP" <<'BUMP'
import re, sys
from pathlib import Path
path = Path("version.properties")
text = path.read_text()
major, minor, patch = map(int, re.search(r"^versionName=(\d+)\.(\d+)\.(\d+)$", text, re.M).groups())
major, minor, patch = {"major": (major + 1, 0, 0), "minor": (major, minor + 1, 0), "patch": (major, minor, patch + 1)}[sys.argv[1]]
code = int(re.search(r"^versionCode=(\d+)$", text, re.M).group(1)) + 1
text = re.sub(r"^versionName=.*$", f"versionName={major}.{minor}.{patch}", text, flags=re.M)
path.write_text(re.sub(r"^versionCode=.*$", f"versionCode={code}", text, flags=re.M))
BUMP
fi
version=$(sed -n 's/^versionName=//p' version.properties)
echo "AbsentMotion $version (versionCode $(sed -n 's/^versionCode=//p' version.properties))"

printf '\n== Quick check before the long builds\n'
tools/check.sh --quick

printf '\n== Playback speed against the last release\n'
last=$(git tag -l 'v[0-9]*' --sort=-v:refname | grep -vx "v$version" | head -1)
if [ "$(uname)" = Darwin ] && [ -d third_party/skia/out/mac-v2-2-arm64 ] && [ -n "$last" ]; then
    python3 tools/render_bench/run.py --base "$last" --playing --gpu --gate 1.15
else
    echo "skipped: the playback speed check needs a Mac with the host Skia build and an earlier release tag"
fi

printf '\n== Android: the universal release APK (all three ABIs in one file)\n'
[ -f third_party/skia/out/android-arm64-compat/libskia.a ] || sh tools/build_skia.sh compat
[ -f third_party/skia/out/android-arm-compat/libskia.a ] || sh tools/build_skia.sh compat32
[ -f third_party/skia/out/android-x64-compat/libskia.a ] || sh tools/build_skia.sh compat-x64
[ -x build/sksl_check/sksl_check ] || sh tools/sksl_check/build.sh
out=build/release/AbsentMotion-$version
mkdir -p build/release
./gradlew :app:assembleUniversalRelease -q
mv android/build/outputs/apk/universal/release/app-universal-release.apk "$out-universal.apk"

printf '\n== Full check against the release build\n'
tools/check.sh
python3 tools/api_floor.py "$out-universal.apk" --min 26
python3 tools/api_floor.py "$out-universal.apk" --abi armeabi-v7a --min 26
python3 tools/api_floor.py "$out-universal.apk" --abi x86_64 --min 26
python3 tools/apk_check.py --multi-abi "$out-universal.apk"
if [ -f tools/publish_forbidden.txt ]; then
    sh tools/publish_check.sh --apk "$out-universal.apk"
else
    echo "skipped: tools/publish_forbidden.txt is private and not in this checkout, so the APK was not searched for personal data"
fi

printf '\nReleased %s:\n' "$version"
printf '  %s\n' "$PWD/$out-universal.apk"
