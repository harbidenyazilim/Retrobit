[CmdletBinding()]
param(
    [string]$OutputPath
)

Import-Module "$PSHOME/Modules/Microsoft.PowerShell.Utility/Microsoft.PowerShell.Utility.psd1"
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = [IO.Path]::GetFullPath((Join-Path $scriptRoot '..'))
$versionMatch = [regex]::Match([IO.File]::ReadAllText((Join-Path $projectRoot 'app/build.gradle.kts')), '(?m)^val appVersionName = "([^"\r\n]+)"\r?$')
if (-not $versionMatch.Success) { throw 'Cannot determine the Retrobit version from app/build.gradle.kts.' }
$version = $versionMatch.Groups[1].Value
$archiveName = "retrobit-$version-corresponding-source"
if ([string]::IsNullOrWhiteSpace($OutputPath)) {
    $OutputPath = Join-Path $projectRoot "compliance/$archiveName.zip"
}
$OutputPath = [IO.Path]::GetFullPath($OutputPath)
if (Test-Path -LiteralPath $OutputPath) { throw "Refusing to overwrite an existing archive: $OutputPath" }
$sourceRoot = Join-Path $projectRoot 'native-sources'
$git = (Get-Command git.exe -CommandType Application).Source
$utf8 = New-Object Text.UTF8Encoding($false)
$nativeRevisions = [ordered]@{
    'bsnes-mercury' = '79d7f9de218b6ffa65a80bbdc5828532bc239232'
    blastem = '1935a96634f89ff43ee43bcdbeb1d7257c70afdb'
    fceumm = '8997c2bf9503f6d50585b11a1fd7207af53a2426'
    'mupen64plus-next' = '15bada85906593376e8fd697f1b0b3af3a20f512'
    gambatte = '77f2567d718b8973d02caa2daa8dce4953faf811'
    mgba = '6c062d1407aa4bfec3235cebb12d229abf781779'
    gearsystem = 'f61994f36f443d338f8660b6ff210ad1ea84054a'
    'pcsx-rearmed' = '7b0e8f8fadfbce3d170d195b9d9eecaabfa08c8e'
    ppsspp = '1cd06ff11dd7010123e0b5ada244f76597c42ea5'
    libretrodroid = '8835c3098514390a271e36983957f7bb5f40abf1'
}
$allowedTrackedChanges = @{
    blastem = @('Makefile', 'sh2_util.c')
    fceumm = @('src/boards/6_8_12_17_561_562.c')
    mgba = @('src/gb/gb.c', 'src/gb/video.c')
    libretrodroid = @(
        'README.md',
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
        'libretrodroid/src/main/cpp/utils/utils.cpp',
        'libretrodroid/src/main/cpp/utils/utils.h',
        'libretrodroid/src/main/cpp/vfs/fdwrapper.cpp',
        'libretrodroid/src/main/cpp/vfs/vfs.cpp',
        'libretrodroid/src/main/cpp/video.cpp',
        'libretrodroid/src/main/cpp/video.h',
        'libretrodroid/src/main/cpp/videolayout.cpp',
        'libretrodroid/src/main/cpp/videolayout.h',
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/GLRetroView.kt',
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/LibretroDroid.java'
    )
    ppsspp = @('CMakeLists.txt', 'libretro/CMakeLists.txt', 'libretro/libretro.cpp')
}
$additionalNativeFiles = @{
    libretrodroid = @(
        'libretrodroid/src/main/java/com/swordfish/libretrodroid/EmulationThreadQueue.kt',
        'libretrodroid/src/test/cpp/GameFileTest.cpp',
        'libretrodroid/src/test/kotlin/com/swordfish/libretrodroid/EmulationThreadQueueTest.kt'
    )
    ppsspp = @('Tools/build_retrobit_armv7.sh', 'libretro/pgo_harness.cpp')
}
$rootExcludedPrefixes = @(
    'native-sources/', 'app/libs/', 'app/src/main/jniLibs/', 'build-logs/', 'compliance/', 'art/',
    'app/build/', '.gradle/', '.idea/', 'build/'
)
$rootExcludedFiles = @(
    'local.properties', 'tools/signed_build.py', 'tools/xiaomi-test-build.sh'
)
$excludedDirectories = @('.git', '.gradle', '.idea', '.cxx', 'build', 'node_modules', '__pycache__')
$excludedNativeDirectories = @('obj', 'android-obj', 'android-libs')
$excludedSuffixes = @('.so', '.o', '.obj', '.a', '.lib', '.dll', '.exe', '.apk', '.aab', '.aar', '.class', '.pyc', '.log', '.pgf')

$bundledPspFonts = Get-ChildItem -Path (Join-Path $projectRoot 'app/src/*/assets') -Recurse -File -Filter '*.pgf' -ErrorAction Ignore
if ($bundledPspFonts) {
    throw 'Cannot create a distribution archive: PPSSPP font rights are unverified.'
}
$fceummVrc7 = Join-Path $sourceRoot 'fceumm/src/boards/emu2413.c'
if ($nativeRevisions.Contains('fceumm') -and (Select-String -LiteralPath $fceummVrc7 -Pattern '\bdefault_inst\s*\[\s*15\s*\]\s*\[\s*8\s*\]' -Quiet)) {
    throw 'Cannot create a distribution archive: FCEUmm VRC7 preset redistribution rights are unverified.'
}

function Invoke-Git {
    param([string]$Repository, [string[]]$Arguments, [int[]]$AllowedExitCodes = @(0))
    $previousPreference = $ErrorActionPreference
    try {
        # Windows PowerShell treats Git's CRLF warnings on stderr as errors.
        $ErrorActionPreference = 'Continue'
        $output = & $git -C $Repository -c core.quotepath=false @Arguments 2>&1
        $exitCode = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previousPreference }
    if ($AllowedExitCodes -notcontains $exitCode) {
        throw ("git {0} failed in {1}: {2}" -f ($Arguments -join ' '), $Repository, ($output -join [Environment]::NewLine))
    }
    return @($output | Where-Object { $_ -isnot [Management.Automation.ErrorRecord] } | ForEach-Object { [string]$_ })
}

function Get-Revision([string]$Repository) {
    return (Invoke-Git $Repository @('rev-parse', 'HEAD') | Select-Object -First 1).Trim()
}

function Test-Excluded {
    param([string]$Path, [switch]$Native)
    $normalized = $Path.Replace('\', '/')
    if ($Native) {
        if ($normalized -match '^native-sources/bsnes-mercury/profile(/|$)') { return $true }
        if ($normalized -in @('native-sources/pcsx-rearmed/frontend/libpicofe', 'native-sources/mupen64plus-next/mupen64plus-rsp-paraLLEl/lightning/gnulib')) { return $true }
        if ($normalized.StartsWith('native-sources/mgba/cinema/', [StringComparison]::OrdinalIgnoreCase)) { return $true }
        if ($normalized -in @('native-sources/mgba/src/platform/3ds/bios.wav', 'native-sources/mgba/res/sgb-border.png')) { return $true }
    }
    $parts = $normalized -split '/'
    foreach ($part in $parts) {
        if ($excludedDirectories -contains $part) { return $true }
        if ($Native -and ($excludedNativeDirectories -contains $part -or $part -like 'build-android-*')) { return $true }
    }
    foreach ($suffix in $excludedSuffixes) {
        if ($normalized.EndsWith($suffix, [StringComparison]::OrdinalIgnoreCase)) { return $true }
    }
    if ($normalized -match '\.(keystore|jks|p12|pfx|key)$') { return $true }
    if (-not $Native) {
        foreach ($prefix in $rootExcludedPrefixes) {
            if ($normalized.StartsWith($prefix, [StringComparison]::Ordinal)) { return $true }
        }
        if ($rootExcludedFiles -contains $normalized) { return $true }
        if ($normalized -match '(^|/)\.env($|\.)') { return $true }
    }
    return $false
}

function Copy-File([string]$Source, [string]$Destination, [string]$RelativePath) {
    if (-not (Test-Path -LiteralPath $Source -PathType Leaf)) { return }
    $parent = Split-Path $Destination -Parent
    if (-not (Test-Path -LiteralPath $parent -PathType Container)) {
        $null = New-Item -ItemType Directory -Path $parent -Force
    }
    [IO.File]::Copy($Source, $Destination, $true)
    return $RelativePath.Replace('\', '/')
}

function Copy-GitTree {
    param(
        [string]$Repository,
        [string]$DestinationDirectory,
        [string]$ArchivePrefix,
        [switch]$IncludeUntracked,
        [switch]$NativeTree
    )
    $arguments = @('ls-files')
    if ($IncludeUntracked) { $arguments += @('-co', '--exclude-standard') }
    $files = Invoke-Git $Repository $arguments
    $stage = Invoke-Git $Repository @('ls-files', '--stage')
    $gitlinks = @{}
    foreach ($line in $stage) {
        if ($line -match '^160000 ([0-9a-f]{40}) 0\t(.+)$') {
            $gitlinks[$Matches[2]] = $Matches[1]
        }
    }
    $copied = New-Object 'System.Collections.Generic.List[string]'
    foreach ($relative in ($files | Sort-Object -Unique)) {
        if ([string]::IsNullOrWhiteSpace($relative)) { continue }
        $normalized = $relative.Replace('\', '/')
        $archiveRelative = if ([string]::IsNullOrEmpty($ArchivePrefix)) { $normalized } else { "$ArchivePrefix/$normalized" }
        if ($NativeTree) {
            if (Test-Excluded $archiveRelative -Native) { continue }
        } elseif (Test-Excluded $archiveRelative) { continue }
        $source = Join-Path $Repository $relative
        if ($gitlinks.ContainsKey($relative)) {
            if (-not (Test-Path -LiteralPath (Join-Path $source '.git'))) { throw "Missing submodule: $archiveRelative" }
            if ((Get-Revision $source) -cne $gitlinks[$relative]) { throw "Submodule revision mismatch: $archiveRelative" }
            if (Invoke-Git $source @('status', '--porcelain', '-uno')) { throw "Modified tracked submodule files: $archiveRelative" }
            $destination = Join-Path $DestinationDirectory $relative
            $nested = Copy-GitTree $source $destination $archiveRelative -NativeTree
            foreach ($item in $nested) { $copied.Add($item) }
            continue
        }
        $item = Copy-File $source (Join-Path $DestinationDirectory $relative) $archiveRelative
        if ($item) { $copied.Add($item) }
    }
    return ,$copied.ToArray()
}

function Write-TextLines([string]$Path, [string[]]$Lines) {
    [IO.File]::WriteAllText($Path, ($Lines -join "`n") + "`n", $utf8)
}

function Write-StateManifest([string]$Directory, [string[]]$Files, [string]$Prefix = '') {
    $lines = New-Object 'System.Collections.Generic.List[string]'
    foreach ($relative in ($Files | Sort-Object -Unique)) {
        if ($Prefix) {
            $marker = "$Prefix/"
            if (-not $relative.StartsWith($marker, [StringComparison]::Ordinal)) { throw "Unexpected archive path: $relative" }
            $relative = $relative.Substring($marker.Length)
        }
        $path = Join-Path $Directory $relative
        $hash = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
        $lines.Add("$hash *$($relative.Replace('\', '/'))")
    }
    Write-TextLines (Join-Path $Directory 'SOURCE_STATE.sha256') $lines
}

function Assert-LibretroDroidSource([string]$Repository, [string]$ScratchDirectory) {
    $untracked = @(Invoke-Git $Repository @('ls-files', '--others', '--exclude-standard') | Sort-Object)
    foreach ($relative in $untracked) {
        if ($additionalNativeFiles.libretrodroid -cnotcontains $relative) { throw "Unexpected untracked libretrodroid source: $relative" }
    }
    $patchFiles = @($allowedTrackedChanges.libretrodroid | Where-Object { $_ -cne 'README.md' }) + $additionalNativeFiles.libretrodroid
    $patchPath = Join-Path $projectRoot 'native-patches/libretrodroid-serialization.patch'
    $diffPath = Join-Path $ScratchDirectory 'libretrodroid-current.patch'
    try {
        $null = Invoke-Git $Repository (@('diff', '--binary', '--no-ext-diff', "--output=$diffPath", 'HEAD', '--') + $patchFiles)
        foreach ($relative in $untracked) {
            $addition = Invoke-Git $Repository @('diff', '--binary', '--no-ext-diff', '--no-index', '--', '/dev/null', $relative) @(1)
            [IO.File]::AppendAllText($diffPath, ($addition -join "`n") + "`n", $utf8)
        }
        $null = Invoke-Git $Repository @('apply', '--reverse', '--check', $patchPath)
        if ((Get-FileHash -LiteralPath $diffPath -Algorithm SHA256).Hash -cne (Get-FileHash -LiteralPath $patchPath -Algorithm SHA256).Hash) {
            throw 'LibretroDroid sources do not match the recorded patch.'
        }
    } finally {
        if (Test-Path -LiteralPath $diffPath) { Remove-Item -LiteralPath $diffPath }
    }
}

$rootRevision = Get-Revision $projectRoot
$tempParent = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$staging = Join-Path $tempParent ('c' + [Guid]::NewGuid().ToString('N').Substring(0, 7))
$archiveRoot = $staging
$null = New-Item -ItemType Directory -Path $archiveRoot -Force
$revisionLines = New-Object 'System.Collections.Generic.List[string]'
$revisionLines.Add("Retrobit $version")
$revisionLines.Add("root_base_revision=$rootRevision")
$revisionLines.Add('root_working_tree=included')
$archiveFiles = New-Object 'System.Collections.Generic.List[string]'
$archiveFiles.AddRange([string[]]@('BUILDING.txt', 'SOURCE_REVISIONS.txt', 'SOURCE_STATE.sha256'))

try {
    $rootFiles = Copy-GitTree $projectRoot $archiveRoot '' -IncludeUntracked
    Write-StateManifest $archiveRoot $rootFiles
    $archiveFiles.AddRange([string[]]$rootFiles)

    foreach ($entry in $nativeRevisions.GetEnumerator()) {
        $name = $entry.Key
        $expected = $entry.Value
        $repository = Join-Path $sourceRoot $name
        $actual = Get-Revision $repository
        if ($actual -cne $expected) { throw "Unexpected $name revision: $actual" }
        $status = Invoke-Git $repository @('status', '--porcelain', '--untracked-files=normal')
        $allowed = if ($allowedTrackedChanges.ContainsKey($name)) { $allowedTrackedChanges[$name] } else { @() }
        if ($name -eq 'libretrodroid') { $allowed += $additionalNativeFiles[$name] }
        foreach ($line in $status) {
            if ($line.Length -lt 4 -or $line.Substring(0, 2) -eq '??') { continue }
            $changed = $line.Substring(3)
            if ($allowed -cnotcontains $changed) { throw "Unexpected tracked source change in ${name}: $line" }
        }
        if ($name -eq 'libretrodroid') { Assert-LibretroDroidSource $repository $archiveRoot }
        $destination = Join-Path $archiveRoot "native-sources/$name"
        $null = New-Item -ItemType Directory -Path $destination -Force
        $files = Copy-GitTree $repository $destination "native-sources/$name" -NativeTree
        if ($additionalNativeFiles.ContainsKey($name)) {
            foreach ($relative in $additionalNativeFiles[$name]) {
                $eligible = Invoke-Git $repository @('ls-files', '--cached', '--others', '--exclude-standard', '--', $relative)
                if ($eligible -cnotcontains $relative -or (Test-Excluded "native-sources/$name/$relative" -Native)) {
                    throw "Excluded additional $name source file: $relative"
                }
                $member = Copy-File (Join-Path $repository $relative) (Join-Path $destination $relative) "native-sources/$name/$relative"
                if (-not $member) { throw "Missing additional $name source file: $relative" }
                if ($files -cnotcontains $member) { $files += $member }
            }
        }
        if ($name -eq 'libretrodroid') {
            $null = Invoke-Git $destination @('apply', '--reverse', '--check', (Join-Path $projectRoot 'native-patches/libretrodroid-serialization.patch'))
        }
        if ($name -eq 'ppsspp') {
            $pgoSource = Join-Path $projectRoot 'native-sources/ppsspp-retrobit-armv7/pgo'
            foreach ($relative in @(
                'ppsspp-armv7-android-ndk28.profdata',
                'ppsspp-armv7-android-ndk28.profdata.target',
                'profile-summary.txt',
                'SHA256SUMS'
            )) {
                $archiveRelative = "native-sources/ppsspp/pgo-retrobit/pgo/$relative"
                $member = Copy-File (Join-Path $pgoSource $relative) (Join-Path $archiveRoot $archiveRelative) $archiveRelative
                if (-not $member) { throw "Missing PPSSPP PGO input: $relative" }
                $files += $member
            }
        }
        if ($name -eq 'bsnes-mercury') {
            $python = if ($env:PYTHON) { $env:PYTHON } else { 'python' }
            & $python (Join-Path $scriptRoot 'prepare-bsnes-mercury.py') $destination
            if ($LASTEXITCODE -ne 0) { throw 'Cannot prepare the pinned bsnes-mercury source for the archive.' }
        }
        if ($name -in @('fceumm', 'mgba')) {
            $python = if ($env:PYTHON) { $env:PYTHON } else { 'python' }
            & $python (Join-Path $scriptRoot 'prepare-core-source.py') $name $destination
            if ($LASTEXITCODE -ne 0) { throw "Cannot prepare the pinned $name source for the archive." }
        }
        if ($name -eq 'blastem') {
            $generatedInputs = [ordered]@{
                'm68k.c' = '9419362c0a5f8a5ee22364e071aaf8edaf113b280ec306679d413dff3f6a1b10'
                'm68k.h' = '577a00f4b9d5cb3f6eaf9ad80aeae659fab8988a9436c80d5bd4c59631904033'
                'z80.c' = 'fa08b24633714cc4627049c767f1cf50d561ea95698789cb2912117d8e85834a'
                'z80.h' = 'aba89488d99f69e8f7a9db711d0b7509028281db2f28855eef33f22d0d8b7e2a'
                'upd78k2.c' = '37b489234ed74356d2ea1abf097877640a5e443f76e5c8d195f83cbac7e305bc'
                'upd78k2.h' = '003273ac2177dc4c2c0fb6fff8b0d1d2f826a17db4d60a82354d9f62b65d2077'
            }
            foreach ($generated in $generatedInputs.Keys) {
                $target = Join-Path $destination $generated
                $member = Copy-File (Join-Path $repository $generated) $target "native-sources/$name/$generated"
                if (-not $member -or (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant() -cne $generatedInputs[$generated]) {
                    throw "Missing or modified BlastEm release input: $generated"
                }
                $files += $member
            }
        }
        Write-StateManifest $destination $files "native-sources/$name"
        $archiveFiles.AddRange([string[]]$files)
        $archiveFiles.Add("native-sources/$name/SOURCE_STATE.sha256")
        $revisionLines.Add("$name=$actual")
        $stage = Invoke-Git $repository @('ls-files', '--stage')
        foreach ($line in $stage) {
            if ($line -notmatch '^160000 ([0-9a-f]{40}) 0\t(.+)$') { continue }
            $nestedRevision = $Matches[1]
            $nestedPath = $Matches[2]
            if (Test-Excluded "native-sources/$name/$nestedPath" -Native) { continue }
            $revisionLines.Add("$name/$nestedPath=$nestedRevision")
        }
    }

    Write-TextLines (Join-Path $archiveRoot 'SOURCE_REVISIONS.txt') $revisionLines

    $building = @'
Retrobit @VERSION@ corresponding source
=====================================

This archive contains an app source snapshot, pinned native source inputs,
retained patches, license texts, Gradle wrapper, tests, build scripts, and
the merged PPSSPP ARMv7 PGO profile. Generated binaries, build outputs,
caches, raw profiles, logs, local.properties, signing material, and app/libs
AARs are intentionally excluded.
The Android builds do not use PCSX-ReARMed's standalone libpicofe frontend,
Mupen64Plus-Next's nested Lightning gnulib, or mGBA's cinema fixtures,
Nintendo 3DS banner audio, and default SGB logo artwork. The mGBA copy has the
HRAM and default SGB logo payloads removed; the FCEUmm copy omits the Venus BIOS
extract and reader. The build checks those source inputs and does not restore
the removed data. PPSSPP is built with FFmpeg disabled and without .pgf fonts;
only the five required runtime assets are packaged in the app.

Verify the extracted files from this directory:
  sha256sum -c SOURCE_FILE_SHA256.txt

Requirements:
- Move the extracted top-level folder itself to a short path such as C:\src,
  so native-sources is at C:\src\native-sources. CORE_SOURCE_ROOT must be at
  most 45 characters on Windows; a long path also breaks some native tools.
- Windows 10/11 with Git Bash, Windows PowerShell, and Python 3
- JDK 17 and GNU Make (the Android NDK includes make.exe on Windows)
- Android SDK Build Tools 35.0.0, platform android-36
- Android NDK 28.0.13004108
- Android SDK CMake 3.22.1 and Ninja

Native cores (run in the directory containing SOURCE_FILE_SHA256.txt):
  export ANDROID_SDK_ROOT="$(cygpath -m '/path/to/Android/Sdk')"
  export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/28.0.13004108"
  export CORE_SOURCE_ROOT="$(cygpath -m "$PWD/native-sources")"
  export MAKE="$ANDROID_NDK_HOME/prebuilt/windows-x86_64/bin/make.exe"
  export PYTHON="C:/path/to/Python/python.exe"
  export RETROBIT_SOURCE_ARCHIVE=1
  bash tools/build-android-cores.sh

The script checks the manifest before patching the extracted sources. Re-extract
into a fresh directory to repeat the verification and build. BlastEm's original
m68k, z80, and upd78k2 generated C/header pairs are pinned build inputs. The
archive also contains their editable CPU definitions and generator; regenerating
those pairs with a different Python hash seed can change the resulting ELF.
The script prints each output path and SHA-256. Copy each output into app/src/main/jniLibs/<abi>/
using the following destination names:
  bsnes-mercury       libbsnes_mercury_performance_openipl_libretro_android.so
  blastem             libblastem_libretro_android.so
  fceumm              libfceumm_libretro_android.so
  gambatte            libgambatte_libretro_android.so
  gearsystem          libgearsystem_libretro_android.so
  mgba                libmgba_libretro_android.so
  mupen64plus-next    libmupen64plus_next_gles3_libretro_android.so
  pcsx-rearmed        libpcsx_rearmed_libretro_android.so

PPSSPP ARMv7 (run in the directory containing SOURCE_FILE_SHA256.txt):
  export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/28.0.13004108"
  export RETROBIT_SOURCE_ARCHIVE=1
  bash native-sources/ppsspp/Tools/build_retrobit_armv7.sh use
- The included .profdata and .profdata.target were trained only with public
  pspautotests PRX files. The target manifest pins ABI, NDK, source revision,
  platform, STL, compiler, and source fingerprint before profile use.
- To regenerate the profile, run release, generate, train RUN_NAME, merge, use.
  Training stages files under /data/local/tmp and never installs the app.
- The ARMv7 build uses -O3, Cortex-A7/NEON tuning, ThinLTO, and Clang PGO.
  It keeps -fno-strict-aliasing and -fno-math-errno for correctness.
- Run .../build_retrobit_armv7.sh other for arm64-v8a, x86, and x86_64.
  Those builds use ThinLTO without the ARMv7-only tuning or ARMv7 PGO profile.
- Copy artifacts/armeabi-v7a-pgo-use/libppsspp_libretro_android.stripped.so
  or the matching artifacts/<abi>/libppsspp_libretro_android.stripped.so to
  app/src/main/jniLibs/<abi>/libppsspp_libretro_android.so.
- Copy the matching NDK r28 libc++_shared.so from
  toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/<triple>/ to
  app/src/main/jniLibs/<abi>/libc++_shared.so, then run
  llvm-strip --strip-unneeded on each copy. The ABI triples are
  aarch64-linux-android, arm-linux-androideabi, x86_64-linux-android, and
  i686-linux-android. app/build.gradle.kts pins the resulting SHA-256 values.
- FFmpeg is disabled. Inspect DT_NEEDED before distribution; libavcodec,
  libavformat, libavutil, libswscale, and libswresample must not appear.

LibretroDroid bridge (Windows PowerShell, extracted archive root):
- Obtain the pinned upstream LibretroDroid 0.14.0 AAR separately. Its required
  SHA-256 is CD987ED8D0E2AF1410B1AD81F53DF2163339E3AE4105B8906A7FDC314998B414.
- The patched bridge, nested libretro-common/oboe sources, EmulationThreadQueue.kt,
  EmulationThreadQueueTest.kt and GameFileTest.cpp are included in SOURCE_STATE.sha256.
- Use JDK 17.0.21.1+2 and the SDK versions above. The reviewed dependency hashes
  are in tools/libretrodroid-toolchain-inputs.json, not a machine's preflight log.
- Populate the local user's Gradle cache with those exact Kotlin, coroutines,
  annotations, Trove and Lifecycle JARs (including Gradle 8.9's Lifecycle API
  transforms). Use existing local dependencies; this step neither runs Gradle
  nor downloads anything. Missing or different inputs abort; do not replace pins
  with hashes from arbitrary/newer files. No repository credentials, signing
  material, local.properties or private dependency configuration is needed.
- Start powershell.exe -NoProfile and create a fresh local manifest as follows.
  Only the reviewed tool files and JAR patterns are read; the resulting paths
  are relative to the SDK parent, supplied JDK, or local user home, never absolute.

  Import-Module "$PSHOME/Modules/Microsoft.PowerShell.Utility/Microsoft.PowerShell.Utility.psd1"
  $ErrorActionPreference = 'Stop'
  $sdk = (Resolve-Path -LiteralPath (Read-Host 'Local Android SDK directory')).ProviderPath
  $jdk = (Resolve-Path -LiteralPath (Read-Host 'Local JDK directory')).ProviderPath
  $original = (Resolve-Path -LiteralPath (Read-Host 'Pinned upstream AAR file')).ProviderPath
  $pins = Get-Content -LiteralPath tools/libretrodroid-toolchain-inputs.json -Raw | ConvertFrom-Json
  $sdkName = Split-Path $sdk -Leaf
  if ($sdkName -like 'jdk-*') { throw 'SDK directory name cannot start with jdk-.' }
  $tools = @(foreach ($entry in $pins.tools) {
      $isJdk = $entry.path.StartsWith('jdk-')
      $path = if ($isJdk) { Join-Path $jdk ($entry.path -replace '^[^/]+/', '') } else { Join-Path $sdk ($entry.path -replace '^sdk/', '') }
      if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -cne $entry.sha256) { throw "Pinned tool mismatch: $($entry.path)" }
      $relative = if ($isJdk) { $entry.path } else { $sdkName + '/' + ($entry.path -replace '^sdk/', '') }
      [ordered]@{ path = $relative; sha256 = $entry.sha256 }
  })
  $homePrefix = [IO.Path]::GetFullPath($HOME).TrimEnd([IO.Path]::DirectorySeparatorChar) + [IO.Path]::DirectorySeparatorChar
  $cache = @(foreach ($entry in $pins.cache_selection) {
      $candidates = @(Get-ChildItem -Path (Join-Path $HOME $entry.pattern) -File -ErrorAction SilentlyContinue | Where-Object {
          $_.FullName.StartsWith($homePrefix, [StringComparison]::OrdinalIgnoreCase) -and
          (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash -ceq $entry.sha256
      } | Sort-Object FullName)
      if ($candidates.Count -eq 0) { throw "Pinned local JAR missing: $($entry.artifact)" }
      $relative = $candidates[0].FullName.Substring($homePrefix.Length).Replace('\', '/')
      [ordered]@{ path = $relative; artifact = $entry.artifact; sha256 = $entry.sha256 }
  })
  if (-not (Test-Path -LiteralPath build-logs -PathType Container)) { $null = New-Item -ItemType Directory -Path build-logs }
  $run = [Guid]::NewGuid().ToString('N')
  $manifestPath = Join-Path (Get-Location) "build-logs/libretrodroid-toolchain-$run.json"
  if (Test-Path -LiteralPath $manifestPath) { throw 'Refusing to overwrite a toolchain manifest.' }
  $json = [ordered]@{ tools = $tools; cache_selection = $cache } | ConvertTo-Json -Depth 5
  [IO.File]::WriteAllText($manifestPath, $json, (New-Object Text.UTF8Encoding($false)))
  & ./tools/build-libretrodroid.ps1 -SourceArchive -SDKRoot $sdk -JdkRoot $jdk -OriginalAar $original -ToolchainManifest $manifestPath

- The builder verifies every pinned input and the source-state manifest, compiles
  GameFileTest.cpp for all four ABIs, and requires all 15 queue host tests to pass.
  Native test compilation is not execution; execute it only on an authorized runtime.
- The rebuilt AAR is written to app/libs/libretrodroid-0.14.0-retrobit.aar. Build logs
  and the generated local manifest stay in build-logs and must not be redistributed.

Android app:
- Create local.properties with sdk.dir pointing to the Android SDK. Do not put
  passwords, keystores, or billing keys in this archive.
- Play Billing signature verification requires RETROBIT_BILLING_KEY or
  -PbillingPublicKey=<production public key>.
- Signing requires RETROBIT_STORE_FILE, RETROBIT_STORE_PASSWORD,
  RETROBIT_KEY_ALIAS, and RETROBIT_KEY_PASSWORD in the local environment.
- To build an unsigned, unlocked AAB for local native comparison, run in Git Bash:
    (unset RETROBIT_STORE_FILE RETROBIT_STORE_PASSWORD RETROBIT_KEY_ALIAS RETROBIT_KEY_PASSWORD RETROBIT_BILLING_KEY; ./gradlew stagePlayBundle -PsupporterTestUnlock=true)
  This is a local verification build, not a distribution artifact. Compare each
  rebuilt ELF with its matching AAB entry; for mGBA, apply the pinned NDK's
  llvm-strip --strip-unneeded to a copy before comparing. Report exact matches
  separately from matches that differ only in the GNU Build ID descriptor.
- Production/store builds must use -PsupporterTestUnlock=false.
- Test and lint:
    ./gradlew testPlayReleaseUnitTest lintPlayRelease -PsupporterTestUnlock=false

The source-state manifests cover the files copied into this archive. Build
commands may create additional generated files; those are not source inputs.
'@
    [IO.File]::WriteAllText((Join-Path $archiveRoot 'BUILDING.txt'), $building.Replace('@VERSION@', $version).Replace("`r`n", "`n"), $utf8)

    $members = @($archiveFiles | Sort-Object -Unique)
    if ($members.Count -ne $archiveFiles.Count -or $members -contains 'SOURCE_FILE_SHA256.txt') {
        throw 'Duplicate or reserved archive member path.'
    }
    $manifestLines = New-Object 'System.Collections.Generic.List[string]'
    foreach ($relative in $members) {
        $file = Join-Path $archiveRoot $relative
        $hash = (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant()
        $manifestLines.Add("$hash *$relative")
    }
    Write-TextLines (Join-Path $archiveRoot 'SOURCE_FILE_SHA256.txt') $manifestLines

    $outputPath = [IO.Path]::GetFullPath($OutputPath)
    $outputDirectory = Split-Path $outputPath -Parent
    if (-not (Test-Path -LiteralPath $outputDirectory -PathType Container)) {
        throw "Compliance directory does not exist: $outputDirectory"
    }
    $temporaryZip = Join-Path $staging 'corresponding-source.zip'
    $zip = [IO.Compression.ZipFile]::Open($temporaryZip, [IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($relative in ($members + 'SOURCE_FILE_SHA256.txt')) {
            $file = Join-Path $archiveRoot $relative
            $entry = $zip.CreateEntry("$archiveName/$relative", [IO.Compression.CompressionLevel]::Optimal)
            $entry.LastWriteTime = [IO.File]::GetLastWriteTime($file)
            $input = [IO.File]::OpenRead($file)
            $output = $entry.Open()
            try { $input.CopyTo($output) } finally { $output.Dispose(); $input.Dispose() }
        }
    } finally { $zip.Dispose() }
    [IO.File]::Move($temporaryZip, $outputPath)
    $hash = (Get-FileHash -LiteralPath $outputPath -Algorithm SHA256).Hash.ToLowerInvariant()
    Write-Host "SUCCESSFUL output=$outputPath bytes=$((Get-Item -LiteralPath $outputPath).Length) sha256=$hash files=$($manifestLines.Count)"
} finally {
    if (Test-Path -LiteralPath $staging) { Remove-Item -LiteralPath $staging -Recurse -Force }
}
