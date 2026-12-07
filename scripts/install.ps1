# One-step ADB installer & setup script for Fire TV Stick Lite / HD (Windows PowerShell)
# Usage: .\scripts\install.ps1 -FireTvIp 192.168.1.45

param(
    [Parameter(Mandatory=$true)]
    [string]$FireTvIp,
    [string]$ApkPath = ""
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
if ([string]::IsNullOrWhiteSpace($ApkPath)) {
    $ApkPath = Join-Path $RootDir "releases\FireTVVolumeRemapper-v1.0.apk"
}

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Error "adb not found in PATH. Install Android Platform Tools (winget install Google.PlatformTools) and reopen PowerShell."
    exit 1
}

if (-not (Test-Path $ApkPath)) {
    Write-Error "APK not found at $ApkPath"
    exit 1
}

$Target = "${FireTvIp}:5555"

Write-Host "[1/4] Connecting to Fire TV at $Target..."
adb connect $Target

$DevicesOut = adb devices
if ($DevicesOut -match "${Target}\s+unauthorized") {
    Write-Host ""
    Write-Host ">>> Look at your TV screen and select 'OK' on the 'Allow USB debugging?' prompt." -ForegroundColor Yellow
    Read-Host "Press Enter once you have accepted the prompt on your TV"
    adb connect $Target
}

Write-Host "[2/4] Installing FireTVVolumeRemapper..."
adb -s $Target install -r $ApkPath

Write-Host "[3/4] Enabling Volume Remapper Accessibility Service..."
$Existing = (adb -s $Target shell settings get secure enabled_accessibility_services).Trim()
$Service = "com.firetv.volumeremapper/com.firetv.volumeremapper.VolumeAccessibilityService"
if ([string]::IsNullOrWhiteSpace($Existing) -or $Existing -eq "null") {
    $NewServices = $Service
} elseif ($Existing -like "*$Service*") {
    $NewServices = $Existing
} else {
    $NewServices = "${Existing}:${Service}"
}

adb -s $Target shell settings put secure enabled_accessibility_services $NewServices
adb -s $Target shell settings put secure accessibility_enabled 1

Write-Host "[4/4] Setting Surround Sound output to PCM (ensures Apple TV, Netflix & Prime Video work)..."
adb -s $Target shell settings put global encoded_surround_output 1
adb -s $Target shell settings put secure amazon_settings_audio_format_compressed_pref 0

Write-Host ""
Write-Host "Setup complete!" -ForegroundColor Green
Write-Host "  - Press/hold Fast Forward (>>) to increase volume (1% steps)"
Write-Host "  - Press/hold Rewind (<<)       to decrease volume (1% steps)"
Write-Host "Tip: If a video was already playing in Apple TV/Netflix, exit and replay it once to pick up PCM audio."
