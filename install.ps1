param([string]$Device)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android/Sdk/platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw 'Android SDK platform-tools not found.' }
$output = & $adb devices
if ($LASTEXITCODE -ne 0) { throw 'Cannot query ADB.' }
$devices = @($output | Where-Object { $_ -match '^\S+\s+device$' } | ForEach-Object { ($_ -split '\s+')[0] })
if (-not $Device) {
    if ($devices.Count -ne 1) { throw "Expected one authorized device; found $($devices.Count). Use -Device SERIAL." }
    $Device = $devices[0]
}
if ($Device -notin $devices) { throw 'Chosen device is not authorized/connected.' }
& $adb -s $Device install -r (Join-Path $PSScriptRoot 'dist/Cloudbreak.apk')
if ($LASTEXITCODE -ne 0) { throw 'APK installation failed.' }
& $adb -s $Device shell am start -n dev.kalle.discgolfdrizzle/.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'Launch failed.' }
