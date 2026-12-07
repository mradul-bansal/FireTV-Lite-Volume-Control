#!/usr/bin/env bash
# Reproducible CLI build script for Fire TV Volume Remapper (no Android Studio required).
# Requirements: JDK 8+ (javac, keytool), Android SDK platform-28 (android.jar), and build-tools (aapt2, d8, zipalign, apksigner).
#
# Usage:
#   ANDROID_HOME=~/Library/Android/sdk ./scripts/build.sh
#   # or specify custom paths:
#   ANDROID_JAR=/path/to/android.jar BUILD_TOOLS_DIR=/path/to/build-tools/34.0.0 ./scripts/build.sh

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
APP_DIR="$ROOT_DIR/app"
OUT_DIR="$ROOT_DIR/build"

# Locate Android SDK components
ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
ANDROID_JAR="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-28/android.jar}"

if [[ -z "${BUILD_TOOLS_DIR:-}" ]]; then
  if [[ -d "$ANDROID_HOME/build-tools" ]]; then
    BUILD_TOOLS_DIR="$(ls -d "$ANDROID_HOME/build-tools/"* | sort -V | tail -n 1)"
  fi
fi

if [[ ! -f "$ANDROID_JAR" ]]; then
  echo "Error: android-28 android.jar not found at: $ANDROID_JAR"
  echo "Install Android Platform 28 or pass ANDROID_JAR=/path/to/android.jar"
  exit 1
fi

if [[ -z "${BUILD_TOOLS_DIR:-}" || ! -x "$BUILD_TOOLS_DIR/aapt2" ]]; then
  echo "Error: Android build-tools not found. Set ANDROID_HOME or BUILD_TOOLS_DIR."
  exit 1
fi

AAPT2="$BUILD_TOOLS_DIR/aapt2"
D8="$BUILD_TOOLS_DIR/d8"
ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR/res_compiled" "$OUT_DIR/gen" "$OUT_DIR/classes" "$OUT_DIR/dex"

echo "[1/6] Compiling resources..."
"$AAPT2" compile --dir "$APP_DIR/res" -o "$OUT_DIR/res_compiled/res.zip"

echo "[2/6] Linking resources & manifest..."
"$AAPT2" link \
  -I "$ANDROID_JAR" \
  --manifest "$APP_DIR/AndroidManifest.xml" \
  -o "$OUT_DIR/unaligned.apk" \
  --java "$OUT_DIR/gen" \
  "$OUT_DIR/res_compiled/res.zip"

echo "[3/6] Compiling Java sources..."
javac -source 1.8 -target 1.8 -classpath "$ANDROID_JAR" -d "$OUT_DIR/classes" \
  $(find "$APP_DIR/src" "$OUT_DIR/gen" -name "*.java")

echo "[4/6] Converting bytecode to DEX..."
"$D8" --min-api 28 --lib "$ANDROID_JAR" --output "$OUT_DIR/dex" \
  $(find "$OUT_DIR/classes" -name "*.class")

echo "[5/6] Packaging & aligning APK..."
(cd "$OUT_DIR/dex" && zip -q -u "$OUT_DIR/unaligned.apk" classes.dex)
"$ZIPALIGN" -f 4 "$OUT_DIR/unaligned.apk" "$OUT_DIR/aligned.apk"

KEYSTORE="${KEYSTORE:-$OUT_DIR/debug.jks}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"
KEY_PASS="${KEY_PASS:-android}"

if [[ ! -f "$KEYSTORE" ]]; then
  echo "[6/6] Generating local signing keystore & signing APK..."
  keytool -genkeypair -v -keystore "$KEYSTORE" \
    -storepass "$KEY_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=FireTV Volume Remapper,O=OpenSource,C=IN" >/dev/null 2>&1
else
  echo "[6/6] Signing APK with existing keystore..."
fi

APK_OUT="${APK_OUT:-$OUT_DIR/FireTVVolumeRemapper.apk}"
"$APKSIGNER" sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KEY_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$APK_OUT" \
  "$OUT_DIR/aligned.apk"

"$APKSIGNER" verify "$APK_OUT"
echo "Build complete: $APK_OUT ($(du -h "$APK_OUT" | awk '{print $1}'))"
