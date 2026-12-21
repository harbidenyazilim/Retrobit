[CmdletBinding()]
param(
    [string]$SDKRoot = (Join-Path $HOME '.retrobit-toolchain/sdk'),
    [string]$SourceRoot,
    [string]$OriginalAar = (Join-Path $HOME '.gradle/caches/modules-2/files-2.1/com.github.Swordfish90/LibretroDroid/0.14.0/96b33fdd3c839fadf0453d892c9df0a4946bc636/LibretroDroid-0.14.0.aar'),
    [switch]$SourceArchive,
    [string]$JdkRoot = $env:JAVA_HOME,
    [string]$LogPath,
    [string]$OutputPath,
    [string]$TempParent,
    [string]$ToolchainManifest
)

Import-Module "$PSHOME/Modules/Microsoft.PowerShell.Utility/Microsoft.PowerShell.Utility.psd1"
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($SourceRoot)) {
    $SourceRoot = Join-Path $PSScriptRoot '../native-sources/libretrodroid'
}
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if ([string]::IsNullOrWhiteSpace($LogPath)) {
    $LogPath = Join-Path $projectRoot ('build-logs/libretrodroid-' + [DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0, 8) + '.log')
}
$patchPath = Join-Path $projectRoot 'native-patches/libretrodroid-serialization.patch'
if ([string]::IsNullOrWhiteSpace($OutputPath)) { $OutputPath = Join-Path $projectRoot 'app/libs/libretrodroid-0.14.0-retrobit.aar' }
if ([string]::IsNullOrWhiteSpace($JdkRoot)) { $JdkRoot = Join-Path $projectRoot '../.retrobit-toolchain/jdk-17.0.21.1+2' }
if ([string]::IsNullOrWhiteSpace($ToolchainManifest)) { throw 'Provide the pinned toolchain/cache preflight manifest.' }
$utf8 = New-Object Text.UTF8Encoding($false)
if (-not (Test-Path -LiteralPath (Split-Path $logPath) -PathType Container)) {
    throw 'The engineering build-logs directory must exist.'
}
$logFile = [IO.File]::Open($logPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
$logFile.Dispose()

function Write-Log([string]$Text) {
    $Text = $Text.Replace([string][char]0, '')
    [IO.File]::AppendAllText($logPath, $Text + [Environment]::NewLine, $utf8)
    Write-Host $Text
}

function Quote-NativeArgument([string]$Value) {
    # Windows CommandLineToArgvW quoting, including embedded quotes and trailing slashes.
    $escaped = [regex]::Replace($Value, '(\\*)"', '$1$1\"')
    $escaped = [regex]::Replace($escaped, '(\\+)$', '$1$1')
    return '"' + $escaped + '"'
}

function Invoke-Native {
    param([string]$Executable, [string[]]$Arguments, [int[]]$AllowedExitCodes = @(0))
    $info = New-Object Diagnostics.ProcessStartInfo
    $info.FileName = $Executable
    $info.Arguments = (($Arguments | ForEach-Object { Quote-NativeArgument $_ }) -join ' ')
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = $utf8
    $info.StandardErrorEncoding = $utf8
    Write-Log ("RUN {0} {1}" -f $Executable, $info.Arguments)
    $process = New-Object Diagnostics.Process
    $process.StartInfo = $info
    try {
        if (-not $process.Start()) { throw "Unable to start $Executable" }
        # Drain both pipes concurrently; compiler diagnostics must not deadlock the build.
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()
        $process.WaitForExit()
        $stdout = $stdoutTask.Result.Replace([string][char]0, '')
        $stderr = $stderrTask.Result.Replace([string][char]0, '')
        if ($stdout.Length -gt 0) { Write-Log $stdout.TrimEnd() }
        if ($stderr.Length -gt 0) { Write-Log $stderr.TrimEnd() }
        Write-Log ("EXIT {0}" -f $process.ExitCode)
        if ($AllowedExitCodes -notcontains $process.ExitCode) { throw "$Executable failed with exit code $($process.ExitCode)" }
        return $stdout
    } finally {
        $process.Dispose()
    }
}

function Get-EntryHash($Entry) {
    $stream = $Entry.Open()
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        return [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '').ToLowerInvariant()
    } finally {
        $sha.Dispose()
        $stream.Dispose()
    }
}

function Get-JniExports([string]$Library) {
    $symbols = Invoke-Native $script:nm @('--dynamic', '--defined-only', '--extern-only', '--format=posix', $Library)
    return @($symbols -split '\r?\n' | ForEach-Object {
        if ($_ -match '^((?:Java_|JNI_)\S+)\s') { $Matches[1] }
    } | Sort-Object -Unique)
}

function Assert-Source {
    if ($SourceArchive) {
        $archiveRoot = [IO.Path]::GetFullPath((Join-Path $SourceRoot '../..'))
        $revisionManifest = Join-Path $archiveRoot 'SOURCE_REVISIONS.txt'
        if (-not (Test-Path -LiteralPath $revisionManifest -PathType Leaf)) { throw 'Source revision manifest is missing.' }
        $revisionText = [IO.File]::ReadAllText($revisionManifest)
        if ($revisionText -notmatch '(?m)^libretrodroid=([0-9a-f]{40})\s*$') { throw 'LibretroDroid revision marker is missing.' }
        $revision = $Matches[1]
        if ($revision -cne '8835c3098514390a271e36983957f7bb5f40abf1') { throw "Unexpected LibretroDroid revision: $revision" }
        $stateManifest = Join-Path $SourceRoot 'SOURCE_STATE.sha256'
        if (-not (Test-Path -LiteralPath $stateManifest -PathType Leaf)) { throw 'LibretroDroid source-state manifest is missing.' }
        foreach ($line in [IO.File]::ReadAllLines($stateManifest)) {
            if ($line -notmatch '^([0-9a-f]{64}) \*(.+)$') { throw "Invalid source-state entry: $line" }
            $expectedHash = $Matches[1]
            $relative = $Matches[2]
            $path = Join-Path $SourceRoot $relative
            if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing source file: $relative" }
            $actualHash = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
            if ($actualHash -cne $expectedHash) { throw "Source file changed: $relative" }
        }
        $null = Invoke-Native $script:git @('-C', $SourceRoot, 'apply', '--reverse', '--check', $patchPath)
        Write-Log ("SOURCE ARCHIVE VALIDATED revision={0} files={1}" -f $revision, [IO.File]::ReadAllLines($stateManifest).Length)
        return
    }
    $revision = (Invoke-Native $script:git @('-C', $SourceRoot, 'rev-parse', 'HEAD')).Trim()
    if ($revision -cne '8835c3098514390a271e36983957f7bb5f40abf1') {
        throw "Unexpected LibretroDroid revision: $revision"
    }
    $patchFiles = @(
        'libretrodroid/src/main/cpp/CMakeLists.txt',
        'libretrodroid/src/main/cpp/audio.cpp',
        'libretrodroid/src/main/cpp/audio.h',
        'libretrodroid/src/main/cpp/core.cpp',
        'libretrodroid/src/main/cpp/environment.cpp',
        'libretrodroid/src/main/cpp/environment.h',
        'libretrodroid/src/main/cpp/fpssync.cpp',
        'libretrodroid/src/main/cpp/fpssync.h',
        'libretrodroid/src/main/cpp/input.cpp',
        'libretrodroid/src/main/cpp/input.h',
        'libretrodroid/src/main/cpp/libretrodroid.cpp',
        'libretrodroid/src/main/cpp/libretrodroid.h',
        'libretrodroid/src/main/cpp/libretrodroidjni.cpp',
        'libretrodroid/src/main/cpp/libretrodroidjni.h',
        'libretrodroid/src/main/cpp/renderers/es3/es3utils.cpp',
        'libretrodroid/src/main/cpp/renderers/es3/framebufferrenderer.cpp',
        'libretrodroid/src/main/cpp/renderers/es3/framebufferrenderer.h',
        'libretrodroid/src/main/cpp/resamplers/streamresampler.cpp',
        'libretrodroid/src/main/cpp/resamplers/streamresampler.h',
        'libretrodroid/src/main/cpp/resamplers/wsolastretcher.cpp',
        'libretrodroid/src/main/cpp/resamplers/wsolastretcher.h',
        'libretrodroid/src/main/cpp/rumble.h',
        'libretrodroid/src/main/cpp/utils/javautils.h',
        'libretrodroid/src/main/cpp/video.cpp',
        'libretrodroid/src/main/cpp/video.h',
        'libretrodroid/src/main/cpp/videolayout.cpp',
        'libretrodroid/src/main/cpp/videolayout.h',
        'libretrodroid/src/main/cpp/utils/utils.cpp',
        'libretrodroid/src/main/cpp/utils/utils.h',
        'libretrodroid/src/main/cpp/vfs/fdwrapper.cpp',
        'libretrodroid/src/main/cpp/vfs/vfs.cpp',
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/EmulationThreadQueue.kt',
        'libretrodroid/src/test/kotlin/com/swordfish/libretrodroid/EmulationThreadQueueTest.kt',
        'libretrodroid/src/test/cpp/GameFileTest.cpp',
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt',
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/LibretroDroid.java'
    )
    $allowed = $patchFiles + 'README.md'
    $untrackedText = Invoke-Native $script:git @('-C', $SourceRoot, 'ls-files', '--others', '--exclude-standard')
    $untrackedFiles = @($untrackedText -split '\r?\n' | Where-Object { $_.Length -gt 0 } | Sort-Object)
    foreach ($path in $untrackedFiles) {
        if ($patchFiles -cnotcontains $path) { throw "Unexpected untracked source: $path" }
    }
    $status = Invoke-Native $script:git @('-C', $SourceRoot, 'status', '--porcelain', '--untracked-files=no')
    foreach ($line in ($status -split '\r?\n')) {
        if ($line.Length -eq 0) { continue }
        if ($line.Length -lt 4 -or $allowed -cnotcontains $line.Substring(3)) {
            throw "Unexpected source change: $line"
        }
    }
    $submodules = @{
        'libretrodroid/src/main/cpp/libretro/libretro-common' = 'b0c348ea5543c4d7fb0bc479258aa6988b20c0c9'
        'libretrodroid/src/main/cpp/oboe' = 'b15f5e39c01a7ada306d959e5129620b145fb8b4'
    }
    $subStatus = Invoke-Native $script:git @('-C', $SourceRoot, 'submodule', 'status', '--recursive')
    $subLines = @($subStatus -split '\r?\n' | Where-Object { $_.Length -gt 0 })
    if ($subLines.Count -ne $submodules.Count) { throw 'Unexpected submodule count.' }
    foreach ($line in $subLines) {
        if ($line -notmatch '^ ([0-9a-f]{40}) (\S+)(?:\s.*)?$') {
            throw "Uninitialized or mismatched submodule: $line"
        }
        $commit = $Matches[1]
        $path = $Matches[2]
        if (-not $submodules.ContainsKey($path) -or $submodules[$path] -cne $commit) {
            throw "Unexpected submodule revision: $line"
        }
        $subRoot = Join-Path $SourceRoot $path
        $dirty = Invoke-Native $script:git @('-C', $subRoot, 'status', '--porcelain', '--untracked-files=normal')
        if ($dirty.Trim().Length -ne 0) { throw "Modified submodule: $path" }
    }
    # Local source changes must match the recorded patch byte-for-byte.
    $diffPath = Join-Path $script:tempRoot 'current.patch'
    $null = Invoke-Native $script:git (@('-C', $SourceRoot, 'diff', '--binary', '--no-ext-diff', "--output=$diffPath", 'HEAD', '--') + $patchFiles)
    foreach ($path in $untrackedFiles) {
        $addition = Invoke-Native $script:git @('-C', $SourceRoot, 'diff', '--binary', '--no-ext-diff', '--no-index', '--', '/dev/null', $path) @(1)
        [IO.File]::AppendAllText($diffPath, $addition, $utf8)
    }
    $null = Invoke-Native $script:git @('-C', $SourceRoot, 'apply', '--reverse', '--check', $patchPath)
    if ((Get-FileHash -LiteralPath $diffPath -Algorithm SHA256).Hash -cne (Get-FileHash -LiteralPath $patchPath -Algorithm SHA256).Hash) {
        throw 'The native sources do not match the recorded patch. Apply that patch before building.'
    }
    Write-Log ("SOURCE VALIDATED revision={0} patch-sha256={1}" -f $revision, (Get-FileHash -LiteralPath $patchPath -Algorithm SHA256).Hash)
}

function Assert-Inputs {
    if ((Get-FileHash -LiteralPath $ToolchainManifest -Algorithm SHA256).Hash -cne $script:manifestHash) { throw 'Toolchain manifest changed.' }
    if ((Get-FileHash -LiteralPath $patchPath -Algorithm SHA256).Hash -cne $script:patchHash) { throw 'Candidate patch changed.' }
    $manifest = [IO.File]::ReadAllText($ToolchainManifest) | ConvertFrom-Json
    $toolchainRoot = Split-Path $SDKRoot
    foreach ($entry in $manifest.tools) {
        $path = if ($entry.path.StartsWith('jdk-')) { Join-Path $JdkRoot ($entry.path -replace '^[^/]+/', '') } else { Join-Path $toolchainRoot $entry.path }
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -cne $entry.sha256) { throw "Toolchain input changed: $($entry.path)" }
    }
    $script:cachedJars = @{}
    foreach ($entry in $manifest.cache_selection) {
        $path = Join-Path $HOME $entry.path
        if ($script:cachedJars.ContainsKey($entry.artifact)) { throw "Duplicate cache artifact: $($entry.artifact)" }
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -cne $entry.sha256) { throw "Cached input changed: $($entry.artifact)" }
        $script:cachedJars[$entry.artifact] = $path
    }
    Write-Log 'PINNED INPUTS VALIDATED tools=11 cache-jars=11'
}

function Assert-Library([string]$Abi, [string]$Library, [string]$OriginalLibrary) {
    $header = Invoke-Native $script:readelf @('--file-header', $Library)
    $machines = @{
        'arm64-v8a' = 'AArch64'; 'armeabi-v7a' = 'ARM'; 'x86' = 'Intel 80386'; 'x86_64' = 'Advanced Micro Devices X86-64'
    }
    if ($header -notmatch ('Machine:\s*' + [regex]::Escape($machines[$Abi]) + '\s*(?:\r?\n|$)')) {
        throw "Wrong ELF machine for $Abi"
    }
    $segments = Invoke-Native $script:readelf @('--program-headers', '--wide', $Library)
    $loads = @($segments -split '\r?\n' | Where-Object { $_ -match '^\s*LOAD\s' })
    if ($loads.Count -eq 0) { throw "No ELF LOAD segments for $Abi" }
    foreach ($load in $loads) {
        $fields = $load.Trim() -split '\s+'
        $alignment = [Convert]::ToInt64($fields[-1].Substring(2), 16)
        $offset = [Convert]::ToInt64($fields[1].Substring(2), 16)
        $virtualAddress = [Convert]::ToInt64($fields[2].Substring(2), 16)
        if ($alignment -lt 16384 -or ($offset % 16384) -ne ($virtualAddress % 16384)) {
            throw "Invalid 16KB LOAD alignment for ${Abi}: $load"
        }
    }
    $dynamic = Invoke-Native $script:readelf @('--dynamic', '--wide', $Library)
    if ($dynamic -notmatch '\(SONAME\).*\[liblibretrodroid\.so\]') { throw "Incorrect SONAME for $Abi" }
    $needed = @([regex]::Matches($dynamic, '\(NEEDED\).*\[([^\]]+)\]') | ForEach-Object { $_.Groups[1].Value } | Sort-Object)
    $systemLibraries = @('libandroid.so', 'liblog.so', 'libEGL.so', 'libGLESv3.so', 'libOpenSLES.so', 'libm.so', 'libdl.so', 'libc.so')
    if ($needed.Count -eq 0) { throw "No dynamic dependencies for $Abi" }
    foreach ($dependency in $needed) {
        if ($systemLibraries -cnotcontains $dependency) { throw "Unexpected dynamic dependency for ${Abi}: $dependency" }
    }
    $extraJniExports = @(
        'Java_com_swordfish_libretrodroid_LibretroDroid_serializeRTC',
        'Java_com_swordfish_libretrodroid_LibretroDroid_unserializeRTC',
        'Java_com_swordfish_libretrodroid_LibretroDroid_setAudioFilter',
        'Java_com_swordfish_libretrodroid_LibretroDroid_setFastForwardAudioMode',
        'Java_com_swordfish_libretrodroid_LibretroDroid_setAspectRatioOverride'
    )
    $expectedExports = @((@(Get-JniExports $OriginalLibrary) + $extraJniExports) | Sort-Object -Unique)
    $exports = @(Get-JniExports $Library)
    if ($exports.Count -eq 0 -or ($exports -join "`n") -cne ($expectedExports -join "`n")) {
        throw "JNI export mismatch for $Abi"
    }
    $sections = Invoke-Native $script:readelf @('--section-headers', '--wide', $Library)
    if ($sections -match '\s\.(?:debug_\S*|symtab)\s') { throw "Unstripped packaging binary for $Abi" }
    $originalBytes = (Get-Item -LiteralPath $OriginalLibrary).Length
    $bytes = (Get-Item -LiteralPath $Library).Length
    Write-Log ("BINARY VALIDATED abi={0} JNI={1} LOAD-align>=16384 static-STL=yes NEEDED={2} original-bytes={3} final-bytes={4} sha256={5}" -f $Abi, $exports.Count, ($needed -join ','), $originalBytes, $bytes, (Get-FileHash -LiteralPath $Library -Algorithm SHA256).Hash)
}

try {
    Write-Log ("START {0:o}" -f [DateTime]::UtcNow)
    $SDKRoot = (Resolve-Path -LiteralPath $SDKRoot).ProviderPath
    $SourceRoot = (Resolve-Path -LiteralPath $SourceRoot).ProviderPath
    $OriginalAar = (Resolve-Path -LiteralPath $OriginalAar).ProviderPath
    $JdkRoot = (Resolve-Path -LiteralPath $JdkRoot).ProviderPath
    $ToolchainManifest = (Resolve-Path -LiteralPath $ToolchainManifest).ProviderPath
    $script:manifestHash = (Get-FileHash -LiteralPath $ToolchainManifest -Algorithm SHA256).Hash
    $script:patchHash = (Get-FileHash -LiteralPath $patchPath -Algorithm SHA256).Hash
    Assert-Inputs
    if (-not (Test-Path -LiteralPath $patchPath -PathType Leaf)) { throw 'The recorded serialization patch is missing.' }
    $originalHash = (Get-FileHash -LiteralPath $OriginalAar -Algorithm SHA256).Hash
    if ($originalHash -cne 'CD987ED8D0E2AF1410B1AD81F53DF2163339E3AE4105B8906A7FDC314998B414') {
        throw 'OriginalAar is not the pinned upstream 0.14.0 AAR.'
    }
    if ([IO.Path]::GetFullPath($outputPath) -ieq $OriginalAar) { throw 'Output cannot overwrite the original AAR.' }
    $ndkRoot = Join-Path $SDKRoot 'ndk/28.0.13004108'
    $cmake = Join-Path $SDKRoot 'cmake/3.22.1/bin/cmake.exe'
    $ninja = Join-Path $SDKRoot 'cmake/3.22.1/bin/ninja.exe'
    $llvmRoot = Join-Path $ndkRoot 'toolchains/llvm/prebuilt/windows-x86_64/bin'
    $strip = Join-Path $llvmRoot 'llvm-strip.exe'
    $script:nm = Join-Path $llvmRoot 'llvm-nm.exe'
    $script:readelf = Join-Path $llvmRoot 'llvm-readelf.exe'
    $script:git = (Get-Command git.exe -CommandType Application | Select-Object -First 1).Source
    $toolchain = Join-Path $ndkRoot 'build/cmake/android.toolchain.cmake'
    foreach ($file in @($cmake, $ninja, $strip, $script:nm, $script:readelf, $toolchain)) {
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Required toolchain file missing: $file" }
    }
    $properties = [IO.File]::ReadAllText((Join-Path $ndkRoot 'source.properties'))
    if ($properties -notmatch '(?m)^Pkg\.Revision\s*=\s*28\.0\.13004108\s*$') { throw 'NDK revision mismatch.' }
    $cmakeProperties = [IO.File]::ReadAllText((Join-Path $SDKRoot 'cmake/3.22.1/source.properties'))
    if ($cmakeProperties -notmatch '(?m)^Pkg\.Revision\s*=\s*3\.22\.1\s*$') { throw 'CMake SDK revision mismatch.' }
    $version = Invoke-Native $cmake @('--version')
    # The Android SDK distribution includes its upstream Git build suffix.
    if ($version -notmatch '^cmake version 3\.22\.1(?:-[0-9A-Za-z.-]+)?(?:\r?\n|$)') { throw 'CMake revision mismatch.' }
    if ([string]::IsNullOrWhiteSpace($TempParent)) { $TempParent = [IO.Path]::GetTempPath() }
    $tempParent = [IO.Path]::GetFullPath($TempParent)
    if (-not (Test-Path -LiteralPath $tempParent -PathType Container)) { throw 'Temporary parent directory does not exist.' }
    $script:tempRoot = Join-Path $tempParent ('ld-' + [Guid]::NewGuid().ToString('N').Substring(0, 8))
    if ($script:tempRoot.Length -gt 80) { throw 'TEMP must point to a short path (build directory must be <=80 characters).' }
    $null = New-Item -ItemType Directory -Path $script:tempRoot
    Write-Log "Temporary outputs (retained, including unstripped binaries): $script:tempRoot"
    Assert-Source
    $abis = @('arm64-v8a', 'armeabi-v7a', 'x86', 'x86_64')
    $nativeSource = Join-Path $SourceRoot 'libretrodroid/src/main/cpp'
    $packaged = @{}
    $originalZip = [IO.Compression.ZipFile]::OpenRead($OriginalAar)
    try {
        if (@($originalZip.Entries.FullName | Sort-Object -Unique).Count -ne $originalZip.Entries.Count) {
            throw 'Duplicate AAR entries are not permitted.'
        }
        foreach ($required in @('classes.jar', 'proguard.txt')) {
            if ($null -eq $originalZip.GetEntry($required)) { throw "Missing upstream metadata: $required" }
        }
        foreach ($abi in $abis) {
            $buildDir = Join-Path $script:tempRoot $abi
            $null = Invoke-Native $cmake @(
                '-S', $nativeSource, '-B', $buildDir, '-G', 'Ninja',
                "-DCMAKE_MAKE_PROGRAM=$ninja", "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
                "-DANDROID_NDK=$ndkRoot", "-DANDROID_ABI=$abi", '-DANDROID_PLATFORM=android-21',
                '-DANDROID_STL=c++_static', '-DCMAKE_BUILD_TYPE=RelWithDebInfo',
                '-DCMAKE_OBJECT_PATH_MAX=160', '-DCMAKE_EXPORT_COMPILE_COMMANDS=ON',
                "-DCMAKE_C_FLAGS=-ffile-prefix-map=$SourceRoot=libretrodroid -ffile-prefix-map=$script:tempRoot=build",
                "-DCMAKE_CXX_FLAGS=-ffile-prefix-map=$SourceRoot=libretrodroid -ffile-prefix-map=$script:tempRoot=build"
            )
            $jobs = [Math]::Max(1, [Math]::Min(8, [Environment]::ProcessorCount))
            $null = Invoke-Native $cmake @('--build', $buildDir, '--target', 'libretrodroid', 'game-file-test', '--parallel', [string]$jobs)
            Write-Log "NATIVE TEST COMPILED abi=$abi (execution requires a separately authorized runtime)"
            $builtLibrary = Join-Path $buildDir 'liblibretrodroid.so'
            if (-not (Test-Path -LiteralPath $builtLibrary -PathType Leaf)) { throw "Missing built binary: $abi" }
            $packageDir = Join-Path $buildDir 'package'
            $null = New-Item -ItemType Directory -Path $packageDir
            $packaged[$abi] = Join-Path $packageDir 'liblibretrodroid.so'
            [IO.File]::Copy($builtLibrary, $packaged[$abi], $false)
            $null = Invoke-Native $strip @('--strip-unneeded', $packaged[$abi])
        }
        # Compile updated Java/Kotlin classes into a fresh classes.jar for the AAR.
        $jdkBin = Join-Path $JdkRoot 'bin'
        $javaExe = Join-Path $jdkBin 'java.exe'
        $javacExe = Join-Path $jdkBin 'javac.exe'
        $jarExe = Join-Path $jdkBin 'jar.exe'
        function Find-CachedJar([string]$Name) {
            if (-not $script:cachedJars.ContainsKey($Name)) { throw "Required pinned JAR missing: $Name" }
            return $script:cachedJars[$Name]
        }
        $kotlinStdlib = Find-CachedJar 'kotlin-stdlib-2.0.21.jar'
        $coroutines = Find-CachedJar 'kotlinx-coroutines-core-jvm-1.9.0.jar'
        $kotlincCp = @(
            $kotlinStdlib, (Find-CachedJar 'kotlinx-coroutines-core-jvm-1.6.4.jar'),
            (Find-CachedJar 'kotlin-compiler-embeddable-2.0.21.jar'),
            (Find-CachedJar 'kotlin-reflect-1.6.10.jar'),
            (Find-CachedJar 'kotlin-script-runtime-2.0.21.jar'),
            (Find-CachedJar 'trove4j-1.0.20200330.jar'),
            (Find-CachedJar 'annotations-13.0.jar')
        ) -join ';'
        $lifecycleCommon = Find-CachedJar 'lifecycle-common-jvm-2.8.7.jar'
        $lifecycleRuntime = Find-CachedJar 'lifecycle-runtime-release-api.jar'
        $lifecycleRuntimeKtx = Find-CachedJar 'lifecycle-runtime-ktx-release-api.jar'
        $androidJar = Join-Path $SDKRoot 'platforms/android-36/android.jar'
        $compileCp = @($kotlinStdlib, $coroutines, $lifecycleCommon, $lifecycleRuntime, $lifecycleRuntimeKtx, $androidJar) -join ';'
        $jvmSrcDir = Join-Path $SourceRoot 'libretrodroid/src/main/java'
        $jvmOutDir = Join-Path $script:tempRoot 'classes'
        $null = New-Item -ItemType Directory -Path $jvmOutDir
        $allJvmSources = @(Get-ChildItem -Path $jvmSrcDir -Recurse -File | Where-Object { $_.Extension -in @('.kt', '.java') } | Select-Object -ExpandProperty FullName | Sort-Object)
        $null = Invoke-Native $javaExe (@('-cp', $kotlincCp, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-jvm-target', '17', '-classpath', $compileCp, '-d', $jvmOutDir) + $allJvmSources)
        $javaSources = @($allJvmSources | Where-Object { $_.EndsWith('.java') })
        $null = Invoke-Native $javacExe (@('-source', '17', '-target', '17', '-cp', "$jvmOutDir;$compileCp", '-d', $jvmOutDir) + $javaSources)
        $testOut = Join-Path $script:tempRoot 'host-tests'
        $null = New-Item -ItemType Directory -Path $testOut
        $queueSource = Join-Path $jvmSrcDir 'com/swordfish/libretrodroid/EmulationThreadQueue.kt'
        $queueTest = Join-Path $SourceRoot 'libretrodroid/src/test/kotlin/com/swordfish/libretrodroid/EmulationThreadQueueTest.kt'
        $null = Invoke-Native $javaExe @('-cp', $kotlincCp, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-jvm-target', '17', '-classpath', $kotlinStdlib, '-d', $testOut, $queueSource, $queueTest)
        $testResult = Invoke-Native $javaExe @('-cp', "$testOut;$kotlinStdlib", 'com.swordfish.libretrodroid.EmulationThreadQueueTestKt')
        if ($testResult -notmatch 'SUCCESSFUL queue-host-tests=15') { throw 'Host queue test completion marker is missing.' }
        $builtClassesJar = Join-Path $script:tempRoot 'classes.jar'
        $null = Invoke-Native $jarExe @('--create', '--file', $builtClassesJar, '--date=2022-01-01T00:00:00Z', '-C', $jvmOutDir, '.')
        Write-Log ("CLASSES.JAR BUILT bytes={0} sha256={1}" -f (Get-Item -LiteralPath $builtClassesJar).Length, (Get-FileHash -LiteralPath $builtClassesJar -Algorithm SHA256).Hash)
        $upstreamClasses = Join-Path $script:tempRoot 'upstream-classes.jar'
        [IO.Compression.ZipFileExtensions]::ExtractToFile($originalZip.GetEntry('classes.jar'), $upstreamClasses, $false)
        $javap = Join-Path $jdkBin 'javap.exe'
        foreach ($class in @('com.swordfish.libretrodroid.LibretroDroid', 'com.swordfish.libretrodroid.GLRetroView')) {
            $oldApi = Invoke-Native $javap @('-public', '-s', '-classpath', $upstreamClasses, $class)
            $newApi = Invoke-Native $javap @('-public', '-s', '-classpath', $builtClassesJar, $class)
            $signaturePattern = '(?m)^\s*(public [^\r\n]+);\r?\n\s*descriptor: (\S+)'
            $newSignatures = @([regex]::Matches($newApi, $signaturePattern) | ForEach-Object { $_.Groups[1].Value + '|' + $_.Groups[2].Value })
            $oldSignatures = @([regex]::Matches($oldApi, $signaturePattern))
            if ($oldSignatures.Count -eq 0) { throw "No Java signatures found: $class" }
            foreach ($signature in $oldSignatures) {
                $key = $signature.Groups[1].Value + '|' + $signature.Groups[2].Value
                if ($newSignatures -cnotcontains $key) { throw "Java signature changed: $key" }
            }
            Write-Log "JAVA SIGNATURES VALIDATED class=$class preserved=$($oldSignatures.Count)"
        }

        # Recheck after compilation: source changes during a long build must not be packaged.
        Assert-Inputs
        Assert-Source
        $stagedAar = Join-Path $script:tempRoot 'libretrodroid-0.14.0-retrobit.aar'
        $updateZip = [IO.Compression.ZipFile]::Open($stagedAar, [IO.Compression.ZipArchiveMode]::Create)
        try {
            foreach ($old in $originalZip.Entries) {
                $abi = $abis | Where-Object { $old.FullName -ceq "jni/$_/liblibretrodroid.so" }
                $isClasses = $old.FullName -ceq 'classes.jar'
                $entry = $updateZip.CreateEntry($old.FullName, [IO.Compression.CompressionLevel]::Optimal)
                $entry.LastWriteTime = $old.LastWriteTime
                $entry.ExternalAttributes = $old.ExternalAttributes
                if ($abi -or $isClasses -or $old.Length -gt 0) {
                    $input = if ($abi) { [IO.File]::OpenRead($packaged[$abi]) } elseif ($isClasses) { [IO.File]::OpenRead($builtClassesJar) } else { $old.Open() }
                    $output = $entry.Open()
                    try { $input.CopyTo($output) } finally { $output.Dispose(); $input.Dispose() }
                }
            }
        } finally {
            $updateZip.Dispose()
        }
        $finalZip = [IO.Compression.ZipFile]::OpenRead($stagedAar)
        try {
            $oldNames = @($originalZip.Entries.FullName | Sort-Object)
            $newNames = @($finalZip.Entries.FullName | Sort-Object)
            if (($oldNames -join "`n") -cne ($newNames -join "`n")) { throw 'AAR entry set changed.' }
            $replacedNames = @('classes.jar') + @($abis | ForEach-Object { "jni/$_/liblibretrodroid.so" })
            $preserved = 0
            foreach ($old in $originalZip.Entries) {
                $entry = $finalZip.GetEntry($old.FullName)
                if ($entry.LastWriteTime -ne $old.LastWriteTime -or $entry.ExternalAttributes -ne $old.ExternalAttributes) {
                    throw "ZIP entry metadata changed: $($old.FullName)"
                }
                if ($replacedNames -ccontains $old.FullName) { continue }
                if ((Get-EntryHash $old) -cne (Get-EntryHash $entry)) { throw "Preserved AAR entry changed: $($old.FullName)" }
                $preserved++
            }
            Write-Log ("AAR PRESERVED {0} non-target entries, including consumer proguard metadata; classes.jar SHA256={1}" -f $preserved, (Get-EntryHash ($finalZip.GetEntry('classes.jar'))))
            foreach ($abi in $abis) {
                $name = "jni/$abi/liblibretrodroid.so"
                $originalLibrary = Join-Path (Join-Path $script:tempRoot $abi) 'upstream.so'
                $finalLibrary = Join-Path (Join-Path $script:tempRoot $abi) 'final.so'
                [IO.Compression.ZipFileExtensions]::ExtractToFile($originalZip.GetEntry($name), $originalLibrary, $false)
                [IO.Compression.ZipFileExtensions]::ExtractToFile($finalZip.GetEntry($name), $finalLibrary, $false)
                if ((Get-FileHash -LiteralPath $finalLibrary -Algorithm SHA256).Hash -cne (Get-FileHash -LiteralPath $packaged[$abi] -Algorithm SHA256).Hash) {
                    throw "Packaged binary differs from stripped output: $abi"
                }
                Assert-Library $abi $finalLibrary $originalLibrary
            }
        } finally {
            $finalZip.Dispose()
        }
    } finally {
        $originalZip.Dispose()
    }
    if ((Get-FileHash -LiteralPath $OriginalAar -Algorithm SHA256).Hash -cne $originalHash) { throw 'Original Maven AAR changed.' }
    $appDir = Join-Path $projectRoot 'app'
    if (-not (Test-Path -LiteralPath $appDir -PathType Container)) { throw 'The app directory must exist.' }
    $libsDir = Split-Path $outputPath
    if (-not (Test-Path -LiteralPath $libsDir -PathType Container)) { $null = New-Item -ItemType Directory -Path $libsDir }
    [IO.File]::Copy($stagedAar, $outputPath, $true)
    if ((Get-FileHash -LiteralPath $outputPath -Algorithm SHA256).Hash -cne (Get-FileHash -LiteralPath $stagedAar -Algorithm SHA256).Hash) {
        throw 'Final AAR copy failed hash validation.'
    }
    Write-Log ("SUCCESSFUL output={0} bytes={1} SHA256={2} original-AAR-unchanged=yes" -f $outputPath, (Get-Item -LiteralPath $outputPath).Length, (Get-FileHash -LiteralPath $outputPath -Algorithm SHA256).Hash)
    exit 0
} catch {
    Write-Log ("FAILED {0}" -f $_.Exception.Message)
    exit 1
}
