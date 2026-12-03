#!/usr/bin/env bash
# One-time toolchain install for building Lector on Linux x86_64, without sudo:
#   - Temurin JDK 21     -> ~/.jdks/
#   - Android SDK        -> ~/Android/Sdk (cmdline-tools, platform 35, build-tools, platform-tools)
# Every download is checked against a pinned checksum before it is unpacked.
#
# Usage: scripts/setup-toolchain.sh [--accept-licenses]
#   --accept-licenses   accept the Android SDK licenses non-interactively (you are agreeing to them).
# Env overrides: JDK_DIR (default ~/.jdks), ANDROID_HOME (default ~/Android/Sdk).
set -euo pipefail

# ── Pinned versions (bump together with their checksums) ─────────────────────
JDK_VERSION="21.0.13.1+2"
JDK_URL="https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz"
JDK_SHA256="bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e"
CLT_URL="https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip"
CLT_SHA1="004febf4fc1c08a429c3a8bb9811ce5b48c69652"
SDK_PACKAGES=("platforms;android-35" "build-tools;34.0.0" "platform-tools")

JDK_DIR="${JDK_DIR:-$HOME/.jdks}"
ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
ACCEPT=false
for arg in "$@"; do
  case "$arg" in
    --accept-licenses) ACCEPT=true ;;
    -h|--help) sed -n '2,9p' "$0"; exit 0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

[[ "$(uname -s)" == Linux && "$(uname -m)" == x86_64 ]] || {
  echo "This script supports Linux x86_64 only. See docs/command-line-build.md for other platforms." >&2; exit 1; }
for tool in curl tar unzip sha256sum sha1sum; do
  command -v "$tool" >/dev/null || { echo "Missing required tool: $tool" >&2; exit 1; }
done

tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT

# ── JDK ──────────────────────────────────────────────────────────────────────
jdk_home="$JDK_DIR/jdk-$JDK_VERSION"
if [[ -x "$jdk_home/bin/java" ]]; then
  echo "JDK already present: $jdk_home"
else
  echo "Downloading JDK $JDK_VERSION…"
  curl -fsSL "$JDK_URL" -o "$tmp/jdk.tar.gz"
  echo "$JDK_SHA256  $tmp/jdk.tar.gz" | sha256sum -c --quiet -
  mkdir -p "$JDK_DIR"
  tar -xzf "$tmp/jdk.tar.gz" -C "$JDK_DIR"
  echo "Installed JDK: $jdk_home"
fi

# ── Android SDK command-line tools ───────────────────────────────────────────
sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
if [[ -x "$sdkmanager" ]]; then
  echo "Android cmdline-tools already present: $ANDROID_HOME/cmdline-tools/latest"
else
  echo "Downloading Android command-line tools…"
  curl -fsSL "$CLT_URL" -o "$tmp/clt.zip"
  echo "$CLT_SHA1  $tmp/clt.zip" | sha1sum -c --quiet -
  mkdir -p "$ANDROID_HOME/cmdline-tools" "$tmp/clt"
  unzip -q "$tmp/clt.zip" -d "$tmp/clt"
  mv "$tmp/clt/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  echo "Installed cmdline-tools: $ANDROID_HOME/cmdline-tools/latest"
fi

# ── Licenses + packages ──────────────────────────────────────────────────────
export JAVA_HOME="$jdk_home" ANDROID_HOME
if $ACCEPT; then
  yes | "$sdkmanager" --licenses >/dev/null 2>&1 || true
else
  echo "Review and accept the Android SDK licenses:"
  "$sdkmanager" --licenses
fi
echo "Installing SDK packages: ${SDK_PACKAGES[*]}"
"$sdkmanager" --install "${SDK_PACKAGES[@]}" >/dev/null

cat <<EOF

Toolchain ready.
  JAVA_HOME=$jdk_home
  ANDROID_HOME=$ANDROID_HOME
Next: scripts/build.sh            (it finds both automatically)
EOF
