# Run manually before publishing. No connected device, upload or release credentials required.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Bundle,
    [string]$Toolchain = (Join-Path $HOME '.retrobit-toolchain'),
    [string]$Bundletool,
    [string]$Aapt2,
    [string]$Java
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (!$Bundletool) { $Bundletool = Join-Path $Toolchain 'bundletool/bundletool-all-1.17.1.jar' }
if (!$Aapt2) { $Aapt2 = Join-Path $Toolchain 'sdk/build-tools/35.0.0/aapt2.exe' }
if (!$Java) {
    $Java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' }
            else { Join-Path $Toolchain 'jdk-17.0.21.1+2/bin/java.exe' }
}
$inputFile = Get-Item -LiteralPath $Bundle
if ($inputFile.Extension -ne '.aab' -or $inputFile.Name -like '*test-unlocked*') {
    throw 'Select a store AAB.'
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$work = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ("retrobit-label-" + [Guid]::NewGuid().ToString('N')))
$apks = Join-Path $work.FullName 'universal.apks'
$apk = Join-Path $work.FullName 'universal.apk'
try {
    # The temporary universal APK is only for compiled resource inspection. Never distribute it.
    & $Java -jar $Bundletool build-apks "--bundle=$($inputFile.FullName)" "--output=$apks" --mode=universal
    if ($LASTEXITCODE -ne 0) { throw "bundletool failed ($LASTEXITCODE)" }
    $zip = [IO.Compression.ZipFile]::OpenRead($apks)
    try {
        $entry = $zip.GetEntry('universal.apk')
        if (!$entry) { throw 'Missing universal.apk' }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $apk)
    } finally { $zip.Dispose() }
    $rows = & $Aapt2 dump badging $apk
    if ($LASTEXITCODE -ne 0) { throw "aapt2 failed ($LASTEXITCODE)" }
    $labels = @($rows | Where-Object { $_ -match '^application-label[^:]*:' })
    $launcher = @($rows | Where-Object { $_ -match '^(launchable|leanback-launchable)-activity:' })
    if (!($rows -cmatch "^package: name='com\.retrobit\.app' ") -or $labels.Count -eq 0 -or
        ($labels -cnotmatch "^application-label[^:]*:'Retrobit'$") -or $launcher.Count -eq 0 -or
        ($launcher -cmatch "label='(?!Retrobit'|')[^']+'") -or ($rows -match 'Retrobit Test')) {
        throw 'Unexpected package or launcher label. Do not publish.'
    }
    $rows | Where-Object { $_ -match "^(package:|application-label:|(?:leanback-)?launchable-activity:)" }
    Write-Output 'Check localized titles in Play Console separately.'
} finally {
    foreach ($generated in @($apk, $apks)) {
        if (Test-Path -LiteralPath $generated -PathType Leaf) { Remove-Item -LiteralPath $generated }
    }
    Remove-Item -LiteralPath $work.FullName
}
