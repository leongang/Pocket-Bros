param(
    [switch]$SkipBuild,
    [switch]$PushGame,
    [switch]$PushSaves,
    [switch]$PushRuntime,
    [string]$GamePath = $(if (Test-Path "C:\GOG Games\Battle Brothers\win32\BattleBrothers.exe") { "C:\GOG Games\Battle Brothers" } else { "C:\Program Files (x86)\Steam\steamapps\common\Battle Brothers" }),
    [string]$SavesPath = "$env:USERPROFILE\Documents\Battle Brothers\savegames"
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

# Locate JBR & ADB
if (-not $env:JAVA_HOME -and (Test-Path "$env:USERPROFILE\.jdks\jbr-21.0.13.1\bin\java.exe")) {
    $env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.13.1"
} elseif (-not $env:JAVA_HOME -and (Test-Path "$env:ProgramFiles\Android\Android Studio\jbr\bin\java.exe")) {
    $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
}
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { $adb = $cmd.Source } else { throw "adb.exe not found in Android SDK platform-tools." }
}

if (-not $SkipBuild) {
    Write-Host "[1/4] Building Pocket Bros debug APK..." -ForegroundColor Yellow
    & "$Root\gradlew.bat" assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed." }
}

$apk = Get-ChildItem "$Root\app\build\outputs\apk\debug\pocketbros-debug-*.apk" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { throw "No debug APK found. Run without -SkipBuild." }

Write-Host "[2/4] Checking ADB devices..." -ForegroundColor Yellow
$devs = & $adb devices | Select-String -Pattern "\tdevice$"
if (-not $devs) {
    Write-Host ""
    Write-Host "No Android device connected!" -ForegroundColor Red
    Write-Host "On your Samsung S26 Ultra:"
    Write-Host "  1. Settings -> About phone -> Software information -> tap Build number 7 times"
    Write-Host "  2. Settings -> Developer options -> enable USB debugging (or Wireless debugging)"
    Write-Host "  3. Connect via USB (or 'adb pair' / 'adb connect <ip:port>') and re-run this script."
    exit 1
}

Write-Host "[3/4] Installing $($apk.Name)..." -ForegroundColor Yellow
& $adb install -r $apk.FullName
if ($LASTEXITCODE -ne 0) { throw "adb install failed." }

# Launch once silently to ensure app files dir exists
& $adb shell monkey -p com.pocketbros -c android.intent.category.LAUNCHER 1 | Out-Null
Start-Sleep -Seconds 2

if ($PushGame) {
    if (-not (Test-Path "$GamePath\win32\BattleBrothers.exe")) {
        throw "BattleBrothers.exe not found at $GamePath\win32\"
    }
    Write-Host "[4/4] Pushing Battle Brothers game files (win32, data, cursors) into internal app storage..." -ForegroundColor Yellow
    & $adb shell "rm -rf /data/local/tmp/pb_stage && mkdir -p /data/local/tmp/pb_stage"
    foreach ($sub in @("win32", "data", "cursors")) {
        $src = Join-Path $GamePath $sub
        if (Test-Path $src) {
            Write-Host "  Pushing $sub ..."
            & $adb push $src "/data/local/tmp/pb_stage/"
            if ($LASTEXITCODE -ne 0) { throw "Failed to push $sub" }
        }
    }
    & $adb shell "chmod -R 755 /data/local/tmp/pb_stage"
    & $adb shell "run-as com.pocketbros mkdir -p files/game"
    & $adb shell "run-as com.pocketbros cp -rf /data/local/tmp/pb_stage/* files/game/"
    & $adb shell "rm -rf /data/local/tmp/pb_stage"
    Write-Host "  Game files installed to /data/user/0/com.pocketbros/files/game/!" -ForegroundColor Green
}

if ($PushSaves) {
    if (-not (Test-Path $SavesPath)) {
        Write-Warning "Saves folder not found at $SavesPath"
    } else {
        Write-Host "Pushing PC saves..." -ForegroundColor Yellow
        & $adb shell "rm -rf /data/local/tmp/pb_saves && mkdir -p /data/local/tmp/pb_saves"
        & $adb push "$SavesPath\." "/data/local/tmp/pb_saves/"
        & $adb shell "chmod -R 644 /data/local/tmp/pb_saves/* 2>/dev/null || true"
        & $adb shell "run-as com.pocketbros mkdir -p files/saves/savegames"
        & $adb shell "run-as com.pocketbros cp -rf /data/local/tmp/pb_saves/* files/saves/savegames/"
        & $adb shell "rm -rf /data/local/tmp/pb_saves"
        Write-Host "  Saves pushed!" -ForegroundColor Green
    }
}

if ($PushRuntime) {
    Write-Host "Downloading runtime packs on PC and pushing to files/runtime_cache/..." -ForegroundColor Yellow
    $cache = "$Root\tools\runtime_cache"
    New-Item -ItemType Directory -Force -Path $cache | Out-Null
    $files = @(
        @{ name = "opengl_zink.tzst"; url = "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/opengl_zink.tzst" },
        @{ name = "wrapper.tzst"; url = "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/wrapper.tzst" },
        @{ name = "extra_libs.tzst"; url = "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/graphics_driver/extra_libs.tzst" },
        @{ name = "alsa.tzst"; url = "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/alsa.tzst" },
        @{ name = "FEXCore-2611-gn-14.wcp"; url = "https://github.com/GameNative/FEX/releases/download/gn-14/FEXCore-2611-gn-14.wcp" },
        @{ name = "proton-11.0-3-arm64ec.wcp"; url = "https://github.com/GameNative/proton-wine/releases/download/proton-11.0-3-20261226/proton-11.0-3-arm64ec.wcp" },
        @{ name = "container_pattern_common.tzst"; url = "https://raw.githubusercontent.com/StevenMXZ/Winlator-Ludashi/master/app/src/main/assets/container_pattern_common.tzst" },
        @{ name = "Turnip_v27.0.0-GN2.zip"; url = "https://github.com/GameNative/mesa-turnip/releases/download/v27.0.0-gn2/Turnip_v27.0.0-GN2.zip" }
    )
    & $adb shell "rm -rf /data/local/tmp/pb_rt && mkdir -p /data/local/tmp/pb_rt"
    foreach ($f in $files) {
        $dst = Join-Path $cache $f.name
        if (-not (Test-Path $dst)) {
            Write-Host "  Fetching $($f.name)..."
            curl.exe -L --fail -o $dst $f.url
        }
        & $adb push $dst "/data/local/tmp/pb_rt/"
    }
    & $adb shell "chmod -R 644 /data/local/tmp/pb_rt/*"
    & $adb shell "run-as com.pocketbros mkdir -p files/runtime_cache"
    & $adb shell "run-as com.pocketbros cp -rf /data/local/tmp/pb_rt/* files/runtime_cache/"
    & $adb shell "rm -rf /data/local/tmp/pb_rt"
    Write-Host "  Runtime packs staged! Tap 'Download Runtime' in Pocket Bros to finish setup." -ForegroundColor Green
}

Write-Host "Done! Launch Pocket Bros on your S26 Ultra." -ForegroundColor Cyan
