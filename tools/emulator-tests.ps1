#!/usr/bin/env pwsh
# Reproducible instrumented tests on a local Android emulator.
# Fixes "No connected devices!": starts emulator DETACHED and keeps it alive across steps.
param(
    [string]$Avd = "Medium_Phone_API_36.0",
    [int]$BootTimeoutSec = 180
)

$ErrorActionPreference = "Stop"
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME }
       elseif (Test-Path "C:\Users\admin\AppData\Local\Android\Sdk") { "C:\Users\admin\AppData\Local\Android\Sdk" }
       else { (Get-Content local.properties | Select-String 'sdk.dir=(.*)').Matches[0].Groups[1].Value -replace '\\\\','\' }
$adb = Join-Path $sdk "platform-tools\adb.exe"
$emulator = Join-Path $sdk "emulator\emulator.exe"

if (-not (Test-Path $adb)) { throw "adb not found: $adb" }
if (-not (Test-Path $emulator)) { throw "emulator not found: $emulator" }

# JDK 17 for Gradle
if (-not $env:JAVA_HOME) {
    $jbr = "C:\Program Files\Android\Android Studio\jbr"
    if (Test-Path "$jbr\bin\java.exe") { $env:JAVA_HOME = $jbr }
}
# avoid PyCharm polluting PATH + stale Gradle daemon env
$env:Path = ($env:Path -split ';' | Where-Object { $_ -notmatch 'PyCharm' }) -join ';'

# emulator acceleration sanity
& $emulator -accel-check

& $adb kill-server | Out-Null
& $adb start-server | Out-Null

# start emulator DETACHED (do NOT kill it when this shell exits; no -no-audio)
Start-Process -FilePath $emulator -ArgumentList @(
    # -gpu host uses the real GPU (RTX 3060 Ti); swiftshader_indirect needs opengl32sw.dll (not shipped)
    "-avd", $Avd, "-no-snapshot", "-no-boot-anim", "-gpu", "host"
) | Out-Null

& $adb wait-for-device | Out-Null
$deadline = (Get-Date).AddSeconds($BootTimeoutSec)
do {
    Start-Sleep -Seconds 2
    $boot = (& $adb shell getprop sys.boot_completed 2>$null | Out-String).Trim()
} while ($boot -ne "1" -and (Get-Date) -lt $deadline)
if ($boot -ne "1") { throw "emulator did not boot in $BootTimeoutSec s" }

& $adb shell settings put global window_animation_scale 0 | Out-Null
& $adb shell settings put global transition_animation_scale 0 | Out-Null
& $adb shell settings put global animator_duration_scale 0 | Out-Null

& $adb devices

# JVM + instrumented + lint
& .\gradlew.bat testDebugUnitTest lintDebug assembleDebug connectedDebugAndroidTest --no-daemon
