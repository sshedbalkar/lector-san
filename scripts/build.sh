#!/usr/bin/env bash
# Build Lector from the command line.
#
# Usage: scripts/build.sh [target...]
#   debug     debug APK                       (default)
#   release   release APK (signed only if keystore.properties exists; debug too, D-041)
#   test      all JVM unit tests
#   all       test + debug + release
#   install   install the debug APK on a connected device (adb)
#   clean     delete build outputs
#
# Finds a JDK 17–21 (JAVA_HOME, ~/.jdks, /usr/lib/jvm, /usr/lib/jvm-*) and the Android SDK
# (ANDROID_HOME, ANDROID_SDK_ROOT, local.properties, ~/Android/Sdk). Writes local.properties
# if it is missing. Missing toolchain → run scripts/setup-toolchain.sh.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

die() { echo "error: $*" >&2; exit 1; }

# ── JDK: Gradle 8.14 runs on Java ≤ 24; AGP 8.7 is tested with 17/21 ─────────
java_major() { "$1/bin/java" -version 2>&1 | sed -nE '1s/.*version "([0-9]+).*/\1/p'; }
jdk_ok() { [[ -x "$1/bin/java" ]] && { local v; v="$(java_major "$1")"; [[ "$v" -ge 17 && "$v" -le 21 ]]; }; }

if [[ -n "${JAVA_HOME:-}" ]] && jdk_ok "$JAVA_HOME"; then
  :
else
  JAVA_HOME=""
  for candidate in "$HOME"/.jdks/* /usr/lib/jvm/* /usr/lib/jvm-*; do
    [[ -d "$candidate" ]] && jdk_ok "$candidate" && { JAVA_HOME="$candidate"; break; }
  done
  [[ -n "$JAVA_HOME" ]] || die "no JDK 17–21 found. Run scripts/setup-toolchain.sh or set JAVA_HOME."
fi
export JAVA_HOME

# ── Android SDK ──────────────────────────────────────────────────────────────
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk" && -f local.properties ]]; then
  sdk="$(sed -nE 's/^sdk\.dir=(.*)$/\1/p' local.properties | tail -1)"
fi
[[ -z "$sdk" && -d "$HOME/Android/Sdk" ]] && sdk="$HOME/Android/Sdk"
[[ -n "$sdk" && -d "$sdk/platforms" ]] || die "Android SDK not found. Run scripts/setup-toolchain.sh or set ANDROID_HOME."
export ANDROID_HOME="$sdk"
if ! grep -qs '^sdk\.dir=' local.properties; then
  echo "sdk.dir=$sdk" >> local.properties   # gitignored
  echo "Wrote local.properties (sdk.dir=$sdk)"
fi

# ── Targets → Gradle tasks ───────────────────────────────────────────────────
[[ $# -eq 0 ]] && set -- debug
tasks=()
for target in "$@"; do
  case "$target" in
    debug)   tasks+=(:app:assembleDebug) ;;
    release) tasks+=(:app:assembleRelease) ;;
    test)    tasks+=(test) ;;
    all)     tasks+=(test :app:assembleDebug :app:assembleRelease) ;;
    install) tasks+=(:app:installDebug) ;;
    clean)   tasks+=(clean) ;;
    -h|--help) sed -n '2,14p' "$0"; exit 0 ;;
    *) die "unknown target '$target' (try --help)" ;;
  esac
done

echo "JAVA_HOME=$JAVA_HOME"
echo "ANDROID_HOME=$ANDROID_HOME"
echo "Running: ./gradlew ${tasks[*]}"
./gradlew "${tasks[@]}"

# ── Report outputs ───────────────────────────────────────────────────────────
shopt -s nullglob
apks=(app/build/outputs/apk/*/*.apk)
if (( ${#apks[@]} )); then
  echo; echo "APKs:"; for apk in "${apks[@]}"; do echo "  $apk ($(du -h "$apk" | cut -f1))"; done
fi
