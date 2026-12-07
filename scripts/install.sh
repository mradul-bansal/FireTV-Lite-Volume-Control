#!/usr/bin/env bash
# One-step ADB installer & setup script for Fire TV Stick Lite / HD (Fire OS 7 / Android 9+)
# Usage: ./scripts/install.sh <FIRE_TV_IP>
# Example: ./scripts/install.sh 192.168.1.45

set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <FIRE_TV_IP> [APK_PATH]"
  echo "Example: $0 192.168.1.45"
  exit 1
fi

FIRE_TV_IP="$1"
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
APK_PATH="${2:-$ROOT_DIR/releases/FireTVVolumeRemapper-v1.0.apk}"

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: 'adb' not found in PATH."
  echo "Install Android Platform Tools first:"
  echo "  macOS:  brew install android-platform-tools"
  echo "  Ubuntu: sudo apt install adb"
  exit 1
fi

if [[ ! -f "$APK_PATH" ]]; then
  echo "Error: APK not found at $APK_PATH"
  exit 1
fi

TARGET="${FIRE_TV_IP}:5555"

echo "[1/4] Connecting to Fire TV at $TARGET..."
adb connect "$TARGET"

STATE="$(adb devices | awk -v t="$TARGET" '$1 == t {print $2}')"
if [[ "$STATE" == "unauthorized" ]]; then
  echo ""
  echo ">>> Look at your TV screen and select 'OK' on the 'Allow USB debugging?' prompt."
  read -r -p "Press Enter once you have accepted the prompt on your TV..."
  adb connect "$TARGET"
fi

echo "[2/4] Installing FireTVVolumeRemapper..."
adb -s "$TARGET" install -r "$APK_PATH"

echo "[3/4] Enabling Volume Remapper Accessibility Service..."
EXISTING="$(adb -s "$TARGET" shell settings get secure enabled_accessibility_services | tr -d '\r')"
SERVICE="com.firetv.volumeremapper/com.firetv.volumeremapper.VolumeAccessibilityService"
if [[ -z "$EXISTING" || "$EXISTING" == "null" ]]; then
  NEW_SERVICES="$SERVICE"
elif [[ "$EXISTING" == *"$SERVICE"* ]]; then
  NEW_SERVICES="$EXISTING"
else
  NEW_SERVICES="${EXISTING}:${SERVICE}"
fi

adb -s "$TARGET" shell settings put secure enabled_accessibility_services "$NEW_SERVICES"
adb -s "$TARGET" shell settings put secure accessibility_enabled 1

echo "[4/4] Setting Surround Sound output to PCM (ensures Apple TV, Netflix & Prime Video work)..."
adb -s "$TARGET" shell settings put global encoded_surround_output 1
adb -s "$TARGET" shell settings put secure amazon_settings_audio_format_compressed_pref 0

echo ""
echo "Setup complete!"
echo "  - Press/hold Fast Forward (>>) to increase volume (1% steps)"
echo "  - Press/hold Rewind (<<)       to decrease volume (1% steps)"
echo "Tip: If a video was already playing in Apple TV/Netflix, exit and replay it once to pick up PCM audio."
