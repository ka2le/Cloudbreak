param([switch]$SkipChecks)
$ErrorActionPreference = 'Stop'
$jdk = Join-Path $PSScriptRoot '../BedtimePlayer/.tools/jdk/jdk-21.0.12.1+1'
if (Test-Path -LiteralPath (Join-Path $jdk 'bin/java.exe')) { $env:JAVA_HOME = (Resolve-Path -LiteralPath $jdk).Path }
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 21 installation.' }
Push-Location -LiteralPath $PSScriptRoot
try {
    # Android Studio uses debug (uncompressed DEX); downloads use share (compressed DEX).
    $tasks = @(if ($SkipChecks) { 'assembleShare' } else { 'testDebugUnitTest'; 'lintDebug'; 'assembleShare' })
    & ./gradlew.bat @tasks --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Build failed ($LASTEXITCODE)." }
    New-Item -ItemType Directory -Force dist | Out-Null
    Copy-Item -LiteralPath app/build/outputs/apk/share/app-share.apk -Destination dist/Cloudbreak.apk
    $apkMetadata = Get-Content -LiteralPath app/build/outputs/apk/share/output-metadata.json -Raw | ConvertFrom-Json
    $apkVersion = $apkMetadata.elements[0].versionName
    Copy-Item -LiteralPath dist/Cloudbreak.apk -Destination "dist/Cloudbreak-$apkVersion.apk"
    # Keep earlier shared local download links current.
    Copy-Item -LiteralPath dist/Cloudbreak.apk -Destination dist/CloudBreaker.apk
    Copy-Item -LiteralPath dist/Cloudbreak.apk -Destination "dist/CloudBreaker-$apkVersion.apk"
    Copy-Item -LiteralPath dist/Cloudbreak.apk -Destination dist/DiscgolfDrizzle.apk
    Write-Output "APK: $PSScriptRoot\dist\Cloudbreak.apk"
} finally { Pop-Location }
