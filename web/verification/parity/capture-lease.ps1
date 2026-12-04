param([string]$Root='E:/Codex/DiscgolfDrizzle/.tools/cloudbreak-web-parity',[switch]$ProbeOnly)
$ErrorActionPreference='Stop'
if($ProbeOnly) {
    $probe=$null
    try { $probe=[IO.File]::Open('E:/Codex/App UI Reference/.emulator-capture.lock','Open','Read','None'); Write-Output 'CAPTURE_FREE' }
    catch [IO.IOException] { Write-Output 'CAPTURE_BUSY'; exit 3 }
    finally {if($probe){$probe.Dispose()}}
    exit 0
}
$lease=$null
try {
    try { $lease=[IO.File]::Open('E:/Codex/App UI Reference/.emulator-capture.lock','OpenOrCreate','ReadWrite','None') }
    catch [IO.IOException] { Write-Output 'CAPTURE_BUSY'; exit 3 }
    Remove-Item -LiteralPath "$Root/stop" -ErrorAction SilentlyContinue
    Set-Content -LiteralPath "$Root/lease-ready" -Value $PID
    Write-Output 'CAPTURE_LEASE_ACQUIRED'
    $env:ANDROID_AVD_HOME="$Root/avd"
    $env:ANDROID_EMULATOR_HOME="$Root/emulator"
    New-Item -ItemType Directory -Force $env:ANDROID_EMULATOR_HOME | Out-Null
    $emu=Start-Process -FilePath 'C:/Users/kallek/AppData/Local/Android/Sdk/emulator/emulator.exe' -ArgumentList @('-avd','CloudbreakWebParity','-port','5610','-no-window','-no-audio','-no-snapshot','-gpu','swiftshader','-no-boot-anim') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$Root/emulator.log" -RedirectStandardError "$Root/emulator-error.log"
    Set-Content -LiteralPath "$Root/emulator-pid" -Value $emu.Id
    while(!$emu.HasExited -and !(Test-Path -LiteralPath "$Root/stop")) { Start-Sleep -Seconds 2 }
} finally {
    if($emu -and !$emu.HasExited) {
        & 'C:/Users/kallek/AppData/Local/Android/Sdk/platform-tools/adb.exe' -s emulator-5610 emu kill
        if(!$emu.WaitForExit(15000)) { Stop-Process -Id $emu.Id }
    }
    if($lease) {
        Remove-Item -LiteralPath "$Root/lease-ready" -ErrorAction SilentlyContinue
        $lease.Dispose()
    }
    Write-Output 'CAPTURE_LEASE_RELEASED'
}
