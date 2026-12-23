param(
    [string]$Device = "",
    [switch]$SkipBuild,
    [switch]$NoLaunch
)

$ErrorActionPreference = "Stop"

$proj = (Resolve-Path $PSScriptRoot).Path
$apkPath = Join-Path $proj "dist\Phi.apk"
$packageName = "app.psi.reader"
$activityName = "app.psi.reader/.MainActivity"

if (-not $SkipBuild) {
    Write-Host "=== Rebuilding Phi APK ===" -ForegroundColor Cyan
    & (Join-Path $proj "build-apk.ps1")
    if ($LASTEXITCODE -ne 0) { throw "APK build failed." }
}

if (-not (Test-Path $apkPath)) {
    throw "APK not found at $apkPath. Run without -SkipBuild first."
}

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) {
    $candidates = @(
        $(if ($env:ANDROID_SDK_ROOT) { Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe" } else { $null }),
        $(if ($env:ANDROID_HOME) { Join-Path $env:ANDROID_HOME "platform-tools\adb.exe" } else { $null }),
        (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    ) | Where-Object { $_ -and (Test-Path $_) }
    if ($candidates) { $adb = $candidates | Select-Object -First 1 }
}
if (-not $adb) {
    throw "adb.exe not found. Add Android SDK platform-tools to PATH or set ANDROID_HOME."
}

$adbPrefix = @()
if ($Device) {
    $adbPrefix = @("-s", $Device)
}

Write-Host "=== Checking connected Android device ===" -ForegroundColor Cyan
$deviceLines = & $adb devices | Where-Object { $_ -match "\tdevice$" }
if (-not $deviceLines) {
    throw "No authorized Android device detected. Check USB debugging and run 'adb devices'."
}

Write-Host "=== Installing dist\Phi.apk ===" -ForegroundColor Cyan
& $adb @adbPrefix install -r $apkPath
if ($LASTEXITCODE -ne 0) { throw "adb install failed." }

if (-not $NoLaunch) {
    Write-Host "=== Restarting Phi ===" -ForegroundColor Cyan
    & $adb @adbPrefix shell am force-stop $packageName
    & $adb @adbPrefix shell am start -n $activityName
    if ($LASTEXITCODE -ne 0) { throw "Failed to launch $activityName." }
}

Write-Host "Done! Phi is updated and running." -ForegroundColor Green
