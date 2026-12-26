$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { $adb = $cmd.Source } else { throw "adb.exe not found." }
}

$ts = Get-Date -Format "yyyyMMdd_HHmmss"
$out = Join-Path $Root "device_logs\$ts"
New-Item -ItemType Directory -Force -Path $out | Out-Null

Write-Host "Pulling Pocket Bros logs to $out ..." -ForegroundColor Yellow

cmd /c "`"$adb`" exec-out run-as com.pocketbros cat files/logs/wine.log > `"$out\wine.log`"" 2>$null
cmd /c "`"$adb`" exec-out run-as com.pocketbros cat files/logs/pocketbros.log > `"$out\pocketbros.log`"" 2>$null
cmd /c "`"$adb`" exec-out run-as com.pocketbros cat files/saves/log.html > `"$out\bb_log.html`"" 2>$null
& $adb logcat -d -s PocketBros:* AndroidRuntime:E DEBUG:F > "$out\logcat.txt"

Write-Host "Done! Files:" -ForegroundColor Green
Get-ChildItem $out | Format-Table Name, Length -AutoSize
