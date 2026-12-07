# Fire TV Stick Lite / HD — Volume Control

Add smooth, ad-free **1% software volume control** with an **Apple Liquid Glass–inspired HUD** to any **Amazon Fire TV Stick Lite or Fire TV Stick HD** (Fire OS 7 / Android 9+) by remapping the rarely used **Rewind (`<<`)** and **Fast Forward (`>>`)** remote buttons.

![Fire TV Stick Lite / HD Before and After Volume Control](assets/before-after.png)

---

## Why This Exists

The **Fire TV Stick Lite** and **Fire TV Stick HD** ship with an Alexa Voice Remote that has **no dedicated volume buttons and no IR blaster**. On top of that, Fire OS locks HDMI `STREAM_MUSIC` at a fixed `15/15` volume, so standard Android volume key events have no effect.

This lightweight (~25 KB), 100% open-source Android app solves that cleanly with **zero ads, zero trackers, and zero subscriptions**:

- **Button Remapping:** `Fast Forward (>>)` increases volume by **+1%**, and `Rewind (<<)` decreases volume by **-1%** down to **0% (Mute)**.
- **Press-and-Hold Auto-Repeat:** Hold `>>` or `<<` for ~320 ms to ramp volume smoothly and continuously (every 65 ms) without tapping repeatedly.
- **Apple Liquid Glass HUD:** Custom Canvas-rendered translucent smoked-ice glass capsule with upper specular sheen, angled refractive rim highlight, dynamic SF Symbols–style speaker icon (1/2/3 sound waves + mute slash), luminous pearlescent slider, and spring-in / fade-out animations.
- **System-Wide Audio Attenuation:** Uses Android 9's native `DynamicsProcessing` audio engine on **Audio Session 0** with a smooth logarithmic dB curve (`40 * log10(v / 100)`).
- **Works Everywhere (Including Apple TV, Netflix & Prime Video):** Switching Fire TV's Surround Sound output to **PCM** routes Dolby/AC3 apps through the PCM mixer so volume control works across every streaming app.
- **Survives Reboots:** Runs as a lightweight Android `AccessibilityService` that automatically starts when your Fire TV Stick boots.

---

## Compatibility

| Requirement | Details |
| :--- | :--- |
| **Devices** | Fire TV Stick Lite, Fire TV Stick HD (3rd Gen / AFTSS), and other Fire OS 7+ devices |
| **OS Version** | **Fire OS 7** (Android 9 / API 28) or higher (`DynamicsProcessing` requires API 28+) |
| **Audio Output** | **PCM** (configured automatically by the setup script or via Fire TV Settings) |
| **Permissions** | `MODIFY_AUDIO_SETTINGS`, `BIND_ACCESSIBILITY_SERVICE` (no internet permission, no ads) |

---

## Quick Setup Guide (1 Minute via ADB)

### Step 1: Enable ADB Debugging on Your Fire TV Stick

1. On your Fire TV home screen, open **Settings → My Fire TV → About**.
2. Select your device name (e.g., **Fire TV Stick HD**) and press the center **Select** button **7 times** until you see *"No need, you are already a developer."*
3. Press **Back**, open **Developer Options**, and turn **ADB Debugging → ON** (and **Apps from Unknown Sources → ON** if shown).
4. Find your Fire TV's IP address in **Settings → My Fire TV → About → Network** (e.g., `192.168.1.45`).
5. Make sure your computer and Fire TV Stick are on the **same Wi-Fi network**.

### Step 2: Install Android Platform Tools (`adb`) on Your Computer

- **macOS (Homebrew):**
  ```bash
  brew install android-platform-tools
  ```
- **Windows (Winget):**
  ```powershell
  winget install Google.PlatformTools
  ```
- **Ubuntu / Debian Linux:**
  ```bash
  sudo apt update && sudo apt install adb
  ```
- Or download the official standalone ZIP from [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools).

### Step 3: Clone & Run the One-Step Setup Script

```bash
git clone https://github.com/mradul-bansal/FireTV-Lite-Volume-Control.git
cd FireTV-Lite-Volume-Control
```

- **macOS / Linux:**
  ```bash
  ./scripts/install.sh <FIRE_TV_IP>
  # Example: ./scripts/install.sh 192.168.1.45
  ```
- **Windows (PowerShell):**
  ```powershell
  .\scripts\install.ps1 -FireTvIp <FIRE_TV_IP>
  # Example: .\scripts\install.ps1 -FireTvIp 192.168.1.45
  ```

When prompted on your TV screen (**"Allow USB debugging?"**), check **Always allow from this computer** and select **OK**.

---

## Manual ADB Setup (Step-by-Step)

If you prefer running each ADB command yourself instead of using the script:

```bash
# 1. Connect to your Fire TV Stick (accept the prompt on your TV screen)
adb connect <FIRE_TV_IP>:5555

# 2. Install the prebuilt APK
adb -s <FIRE_TV_IP>:5555 install -r releases/FireTVVolumeRemapper-v1.0.apk

# 3. Enable the Volume Remapper Accessibility Service
adb -s <FIRE_TV_IP>:5555 shell settings put secure enabled_accessibility_services com.firetv.volumeremapper/com.firetv.volumeremapper.VolumeAccessibilityService
adb -s <FIRE_TV_IP>:5555 shell settings put secure accessibility_enabled 1

# 4. Switch Surround Sound output to PCM (required for Apple TV, Netflix, Prime Video)
adb -s <FIRE_TV_IP>:5555 shell settings put global encoded_surround_output 1
adb -s <FIRE_TV_IP>:5555 shell settings put secure amazon_settings_audio_format_compressed_pref 0
```

> **Tip:** Set your TV's physical volume to a comfortable upper limit once using your TV remote. Your Fire TV Stick remote will then scale smoothly from **0% (mute)** up to **100%** of that level.

---

## Controls & Companion App

| Remote Action | Behavior |
| :--- | :--- |
| **Tap `>>` (Fast Forward)** | Volume **+1%** |
| **Hold `>>` (Fast Forward)** | Continuous smooth ramp up (starts after 320 ms, repeats every 65 ms) |
| **Tap `<<` (Rewind)** | Volume **-1%** |
| **Hold `<<` (Rewind)** | Continuous smooth ramp down to **0% (Mute)** |

You can also open **Volume Remapper** from **My Apps & Channels** on your Fire TV Stick to check service status, toggle remapping **ON/OFF** temporarily (if you ever need native rewind/fast-forward), or test Mute / Vol+ / Vol-.

---

## How It Works Under the Hood

1. **Global Key Interception (`VolumeAccessibilityService.java`):**
   Registers an Android `AccessibilityService` with `FLAG_REQUEST_FILTER_KEY_EVENTS` to intercept `KEYCODE_MEDIA_FAST_FORWARD` (`90`) and `KEYCODE_MEDIA_REWIND` (`89`) before foreground apps receive them. Because Fire TV remotes do not emit native OS key-repeat events for media keys, the service manages its own `Handler` timer (`320 ms` initial delay, `65 ms` repeat interval) cleanly from `ACTION_DOWN` to `ACTION_UP`.
2. **Global Software Volume (`DynamicsProcessing`):**
   Attaches Android 9's `android.media.audiofx.DynamicsProcessing` to **Audio Session `0`** (global output mix) and adjusts stereo input gain using a perceptual logarithmic dB curve (`0 dB` at 100%, `-100 dB` at 0%).
3. **Why PCM Mode Is Needed for Apple TV / Dolby Apps:**
   When Fire TV Surround Sound is set to *Best Available*, apps like **Apple TV**, **Netflix**, and **Prime Video** open a **Direct** HDMI passthrough thread (`AUDIO_FORMAT_AC3` / `E_AC3`) that bypasses Android's PCM mixer. Switching Surround Sound to **PCM** (`Settings → Display & Sounds → Audio → Surround Sound → PCM`) decodes audio to stereo PCM on the Fire TV Stick so `DynamicsProcessing` controls volume universally.
4. **Apple Liquid Glass Overlay (`LiquidGlassVolumeView.java`):**
   Renders a `TYPE_ACCESSIBILITY_OVERLAY` window (no `SYSTEM_ALERT_WINDOW` prompt needed) using a custom Android `Canvas` view with multi-stop translucent gradients, clipped top specular reflection, diagonal glass rim highlight, dynamic speaker waves, and `ValueAnimator` progress interpolation.

---

## Project Structure

```text
FireTV-Lite-Volume-Control/
├── app/
│   ├── AndroidManifest.xml
│   ├── res/xml/accessibility_service_config.xml
│   └── src/com/firetv/volumeremapper/
│       ├── LiquidGlassVolumeView.java      # Custom Apple Liquid Glass Canvas HUD
│       ├── VolumeAccessibilityService.java # Key remapper, hold-repeat & DynamicsProcessing engine
│       └── MainActivity.java               # Companion status & toggle UI
├── assets/
│   ├── before-after.png                    # High-res Before & After overview graphic
│   └── before-after.svg                    # Editable vector source
├── releases/
│   └── FireTVVolumeRemapper-v1.0.apk       # Ready-to-install signed APK (~25 KB)
├── scripts/
│   ├── build.sh                            # Reproducible CLI build script (no Android Studio)
│   ├── install.sh                          # One-step macOS / Linux ADB installer
│   └── install.ps1                         # One-step Windows PowerShell ADB installer
├── LICENSE                                 # MIT License
└── README.md
```

---

## Building From Source (No Android Studio Required)

You only need **JDK 8+** and the **Android SDK** (`platforms/android-28` + `build-tools`):

```bash
ANDROID_HOME=~/Library/Android/sdk ./scripts/build.sh
```

Or pass explicit paths:

```bash
ANDROID_JAR=/path/to/android-28/android.jar \
BUILD_TOOLS_DIR=/path/to/build-tools/34.0.0 \
./scripts/build.sh
```

The signed APK is output to `build/FireTVVolumeRemapper.apk`.

---

## Troubleshooting

- **Volume bar moves, but audio level doesn't change in Apple TV / Netflix / Prime Video:**
  Go to **Settings → Display & Sounds → Audio → Surround Sound** and select **PCM**, then exit and replay the video (or relaunch the app) so it opens a fresh PCM audio stream.
- **Volume buttons stopped responding after a Fire OS update:**
  Re-run the two Accessibility ADB commands from Step 3 (or re-run `./scripts/install.sh <FIRE_TV_IP>`).
- **Want to uninstall completely?**
  ```bash
  adb -s <FIRE_TV_IP>:5555 shell settings put secure enabled_accessibility_services ""
  adb -s <FIRE_TV_IP>:5555 shell settings put secure accessibility_enabled 0
  adb -s <FIRE_TV_IP>:5555 uninstall com.firetv.volumeremapper
  ```

---

## License

Released under the [MIT License](LICENSE).
