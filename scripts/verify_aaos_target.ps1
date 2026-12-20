param(
    [string]$OutputDirectory = ".\\evidence\\aaos"
)

$ErrorActionPreference = "Continue"
New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$output = Join-Path $OutputDirectory "aaos-verification-$timestamp.txt"

function Add-Evidence {
    param([string]$Label, [scriptblock]$Command)
    Add-Content -Path $output -Value "===== $Label ====="
    try {
        $result = & $Command 2>&1 | Out-String
        Add-Content -Path $output -Value $result.Trim()
    } catch {
        Add-Content -Path $output -Value "ERROR: $($_.Exception.Message)"
    }
    Add-Content -Path $output -Value ""
}

Add-Evidence "ADB Devices" { adb devices -l }
Add-Evidence "Build Fingerprint" { adb shell getprop ro.build.fingerprint }
Add-Evidence "Boot Completed" { adb shell getprop sys.boot_completed }
Add-Evidence "Launcher Packages" { adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME }
Add-Evidence "Launcher Package" { adb shell dumpsys package com.togg.trux.launcher }
Add-Evidence "Boot Agent Package" { adb shell dumpsys package com.togg.trux.boot }
Add-Evidence "Boot Agent Service" { adb shell dumpsys activity services com.togg.trux.boot/.BootAgentService }
Add-Evidence "Vehicle Monitor Package" { adb shell dumpsys package com.togg.trux.vehicle }
Add-Evidence "Vehicle Speed Property" { adb shell cmd car_service get-property-value VEHICLE_SPEED 0 0 }
Add-Evidence "Vehicle Battery Property" { adb shell cmd car_service get-property-value EV_BATTERY_LEVEL 0 0 }
Add-Evidence "Vehicle Range Property" { adb shell cmd car_service get-property-value RANGE_REMAINING 0 0 }
Add-Evidence "Relevant Logcat" { adb logcat -d -v brief -s TruXBootAgent:* AndroidRuntime:E CarPropertyManager:* SystemUI:* }

Write-Host "Evidence written to $output"
