param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^emulator-[0-9]+$')]
    [string]$Serial,
    [ValidateRange(0, 300)]
    [double]$SpeedKmh = 0,
    [ValidateSet('P', 'R', 'N', 'D')]
    [string]$Gear = 'P',
    [switch]$Root
)

$ErrorActionPreference = 'Stop'
$vehicleService = 'android.hardware.automotive.vehicle.IVehicle/default'

function Invoke-TargetAdb {
    param([string[]]$Arguments)
    $result = & adb -s $Serial @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "ADB failed: $($result -join [Environment]::NewLine)"
    }
    return ($result -join [Environment]::NewLine)
}

$emulator = Invoke-TargetAdb -Arguments @('shell', 'getprop', 'ro.kernel.qemu')
if ($emulator.Trim() -ne '1') {
    $emulator = Invoke-TargetAdb -Arguments @('shell', 'getprop', 'ro.boot.qemu')
}
if ($emulator.Trim() -ne '1') {
    throw 'Signal injection is restricted to Android emulators.'
}

if ($Root) {
    Invoke-TargetAdb -Arguments @('root') | Write-Output
    Invoke-TargetAdb -Arguments @('wait-for-device') | Out-Null
    $identity = Invoke-TargetAdb -Arguments @('shell', 'id', '-u')
    if ($identity.Trim() -ne '0') {
        throw 'ADB root requires a userdebug/eng emulator image.'
    }
}

$speedMps = ([single]($SpeedKmh / 3.6)).ToString('R', [Globalization.CultureInfo]::InvariantCulture)
$gearValues = @{ P = 4; R = 2; N = 1; D = 8 }
$gearValue = $gearValues[$Gear].ToString([Globalization.CultureInfo]::InvariantCulture)
$signals = @(
    @{ Property = '0x11600207'; Type = '-f'; Value = $speedMps },
    @{ Property = '0x11400400'; Type = '-i'; Value = $gearValue }
)

foreach ($signal in $signals) {
    $result = Invoke-TargetAdb -Arguments @(
        'shell', 'dumpsys', $vehicleService, '--set', $signal.Property,
        '-a', '0', $signal.Type, $signal.Value
    )
    if ($result -notmatch '(?m)^Set property:') {
        throw "VHAL rejected $($signal.Property): $result"
    }
    Write-Output $result
}

Invoke-TargetAdb -Arguments @('shell', 'dumpsys', $vehicleService, '--get', '0x11600207', '0x11400400')