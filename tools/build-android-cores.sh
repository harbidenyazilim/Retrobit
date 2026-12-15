#!/usr/bin/env bash
set -euo pipefail

NDK_VERSION=28.0.13004108
CMAKE_VERSION=3.22.1
ABIS=(arm64-v8a armeabi-v7a x86 x86_64)
JOBS="${JOBS:-4}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CORE_SOURCE_ROOT="${CORE_SOURCE_ROOT:-$SCRIPT_DIR/../native-sources}"
SOURCE_ARCHIVE="${RETROBIT_SOURCE_ARCHIVE:-0}"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT:+$ANDROID_SDK_ROOT/ndk/$NDK_VERSION}}"

if [[ -z "$ANDROID_NDK_HOME" || ! -d "$ANDROID_NDK_HOME" ]]; then
    printf 'Android NDK %s not found. Set ANDROID_NDK_HOME.\n' "$NDK_VERSION" >&2
    exit 1
fi

NDK_BUILD="$ANDROID_NDK_HOME/ndk-build"
[[ -f "$NDK_BUILD.cmd" ]] && NDK_BUILD="$NDK_BUILD.cmd"
CMAKE="${CMAKE:-${ANDROID_SDK_ROOT:+$ANDROID_SDK_ROOT/cmake/$CMAKE_VERSION/bin/cmake}}"
NINJA="${NINJA:-${ANDROID_SDK_ROOT:+$ANDROID_SDK_ROOT/cmake/$CMAKE_VERSION/bin/ninja}}"
[[ -f "$CMAKE.exe" ]] && CMAKE="$CMAKE.exe"
[[ -f "$NINJA.exe" ]] && NINJA="$NINJA.exe"
STRINGS="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strings.exe"
[[ -f "$STRINGS" ]] || STRINGS="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strings"
MAKE="${MAKE:-make}"
PYTHON="${PYTHON:-python}"
BLASTEM_LLVM="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64"
[[ -d "$BLASTEM_LLVM" ]] || BLASTEM_LLVM="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"

for tool in "$NDK_BUILD" "$CMAKE" "$NINJA" "$STRINGS"; do
    if [[ ! -f "$tool" && ! -x "$tool" ]]; then
        printf 'Required tool not found: %s\n' "$tool" >&2
        exit 1
    fi
done
for tool in "$MAKE" "$PYTHON"; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        printf 'Required command not found: %s\n' "$tool" >&2
        exit 1
    fi
done

if [[ "$(uname -s)" == MINGW* ]]; then
    CORE_SOURCE_ROOT="$(cygpath -am "$CORE_SOURCE_ROOT")"
    if (( ${#CORE_SOURCE_ROOT} > 45 )); then
        printf 'CORE_SOURCE_ROOT must use a short Windows path, for example CORE_SOURCE_ROOT=R:/.\n' >&2
        exit 1
    fi
fi

verify_source_archive() {
    [[ "$SOURCE_ARCHIVE" == "1" ]] || return 0
    local manifest="$CORE_SOURCE_ROOT/../SOURCE_FILE_SHA256.txt"
    [[ -f "$manifest" ]] || { printf 'Corresponding-source manifest missing: %s\n' "$manifest" >&2; exit 1; }
    (cd "$CORE_SOURCE_ROOT/.." && sha256sum --check --quiet "$manifest")
}

verify_source_archive

verify_revision() {
    local repo="$1" expected="$2" actual
    if [[ "$SOURCE_ARCHIVE" == "1" ]]; then
        actual="$(awk -F= -v key="$repo" '$1 == key { print $2; exit }' "$CORE_SOURCE_ROOT/../SOURCE_REVISIONS.txt")"
    else
        actual="$(git -C "$CORE_SOURCE_ROOT/$repo" rev-parse HEAD)"
    fi
    if [[ "$actual" != "$expected" ]]; then
        printf '%s revision mismatch: expected %s, found %s\n' "$repo" "$expected" "$actual" >&2
        exit 1
    fi
    [[ "$SOURCE_ARCHIVE" == "1" ]] && return 0
    # This upstream revision contains an unused nested gitlink without root metadata.
    [[ "$repo" == "mupen64plus-next" ]] && return
    local submodules submodule
    submodules="$(git -C "$CORE_SOURCE_ROOT/$repo" submodule status --recursive)"
    while IFS= read -r submodule; do
        # The Android target does not link the standalone frontend.
        [[ "$repo" == "pcsx-rearmed" && "$submodule" == '-a2697389e76744cfa0c56c13a172845c45ede719 frontend/libpicofe' ]] && continue
        if [[ "$submodule" == [-+U]* ]]; then
            printf '%s has an uninitialized or mismatched submodule: %s\n' "$repo" "$submodule" >&2
            exit 1
        fi
    done <<< "$submodules"
}

apply_patch() {
    local repo="$1" patch="$2"
    if git -C "$CORE_SOURCE_ROOT/$repo" apply --ignore-space-change --check "$patch"; then
        git -C "$CORE_SOURCE_ROOT/$repo" apply --ignore-space-change "$patch"
    elif ! git -C "$CORE_SOURCE_ROOT/$repo" apply --ignore-space-change --reverse --check "$patch"; then
        printf 'Patch does not apply cleanly to %s: %s\n' "$repo" "$patch" >&2
        exit 1
    fi
}

verify_revision bsnes-mercury 79d7f9de218b6ffa65a80bbdc5828532bc239232
verify_revision blastem 1935a96634f89ff43ee43bcdbeb1d7257c70afdb
verify_revision fceumm 8997c2bf9503f6d50585b11a1fd7207af53a2426
verify_revision mupen64plus-next 15bada85906593376e8fd697f1b0b3af3a20f512
verify_revision gambatte 77f2567d718b8973d02caa2daa8dce4953faf811
verify_revision mgba 6c062d1407aa4bfec3235cebb12d229abf781779
verify_revision gearsystem f61994f36f443d338f8660b6ff210ad1ea84054a
verify_revision pcsx-rearmed 7b0e8f8fadfbce3d170d195b9d9eecaabfa08c8e

"$PYTHON" "$SCRIPT_DIR/prepare-bsnes-mercury.py" "$CORE_SOURCE_ROOT/bsnes-mercury"
"$PYTHON" "$SCRIPT_DIR/prepare-core-source.py" fceumm "$CORE_SOURCE_ROOT/fceumm"
"$PYTHON" "$SCRIPT_DIR/prepare-core-source.py" mgba "$CORE_SOURCE_ROOT/mgba"
apply_patch blastem "$SCRIPT_DIR/../native-patches/blastem-android.patch"

export CORE_SOURCE_ROOT ANDROID_SDK_ROOT ANDROID_NDK_HOME CMAKE NINJA PYTHON JOBS

if [[ "$SOURCE_ARCHIVE" == "1" ]]; then
    git -C "$CORE_SOURCE_ROOT" apply --ignore-space-change <<'PATCH'
--- a/pcsx-rearmed/jni/Android.mk
+++ b/pcsx-rearmed/jni/Android.mk
@@ -1,8 +1,4 @@
 LOCAL_PATH := $(call my-dir)
 include $(CLEAR_VARS)
-
-$(shell cd "$(LOCAL_PATH)" && ((git describe --always || echo) | sed -e 's/.*/#define REV "\0"/' > ../include/revision.h_))
-$(shell cd "$(LOCAL_PATH)" && (diff -q ../include/revision.h_ ../include/revision.h > /dev/null 2>&1 || cp ../include/revision.h_ ../include/revision.h))
-$(shell cd "$(LOCAL_PATH)" && (rm ../include/revision.h_))
-
+
 USE_LIBRETRO_VFS ?= 1
--- a/mgba/CMakeLists.txt
+++ b/mgba/CMakeLists.txt
@@ -168,5 +168,9 @@
 add_custom_target(${BINARY_NAME}-version-info ALL
  COMMAND ${CMAKE_COMMAND}
  -DBINARY_NAME=${BINARY_NAME}
+	-DSKIP_GIT=${SKIP_GIT}
+	-DGIT_COMMIT=${GIT_COMMIT}
+	-DGIT_COMMIT_SHORT=${GIT_COMMIT_SHORT}
+	-DGIT_REV=${GIT_REV}
  -DCONFIG_FILE=${CMAKE_CURRENT_SOURCE_DIR}/src/core/version.c.in
  -DOUT_FILE=${CMAKE_CURRENT_BINARY_DIR}/version.c
PATCH
    printf '#define REV "%s"\n' 'r26l-137-g7b0e8f8f' > "$CORE_SOURCE_ROOT/pcsx-rearmed/include/revision.h"
    # Keep the __FILE__ paths embedded in the shipped cores' diagnostics.
    printf '\nAPP_CFLAGS += -fmacro-prefix-map=%s=R:/gearsystem\n' \
        "$CORE_SOURCE_ROOT/gearsystem" >> "$CORE_SOURCE_ROOT/gearsystem/platforms/libretro/jni/Application.mk"
    printf '\nAPP_CFLAGS += -fmacro-prefix-map=%s=C:/Users/Admin/Desktop/RetroPro/native-sources/pcsx-rearmed\n' \
        "$CORE_SOURCE_ROOT/pcsx-rearmed" >> "$CORE_SOURCE_ROOT/pcsx-rearmed/jni/Application.mk"
fi

archive_ndk_args() {
    [[ "$SOURCE_ARCHIVE" == "1" ]] || return 0
    local version
    case "$1" in
        bsnes-mercury) version=79d7f9d ;;
        fceumm) version=8997c2b ;;
        gambatte) version=77f2567 ;;
        gearsystem) version=3.9.25-11-gf61994f ;;
        mupen64plus-next) version=15bada8 ;;
        pcsx-rearmed) version=7b0e8f8f ;;
        *) return 0 ;;
    esac
    printf 'GIT_VERSION=" %s"\n' "$version"
}

build_root_jni() {
    local repo="$1" abi="$2"
    local dir="$CORE_SOURCE_ROOT/$repo"
    local version_args=()
    mapfile -t version_args < <(archive_ndk_args "$repo")
    if [[ "$SOURCE_ARCHIVE" == "1" && "$repo" == "pcsx-rearmed" ]]; then
        local SOURCE_DATE_EPOCH
        case "$abi" in
            arm64-v8a) SOURCE_DATE_EPOCH=1794799729 ;;
            armeabi-v7a) SOURCE_DATE_EPOCH=1794799783 ;;
            x86) SOURCE_DATE_EPOCH=1794799800 ;;
            x86_64) SOURCE_DATE_EPOCH=1794799760 ;;
        esac
        export SOURCE_DATE_EPOCH
    fi
    "$NDK_BUILD" -C "$dir" \
        NDK_PROJECT_PATH="$dir" \
        APP_BUILD_SCRIPT="$dir/jni/Android.mk" \
        NDK_APPLICATION_MK="$dir/jni/Application.mk" \
        APP_ABI="$abi" APP_SHORT_COMMANDS=true "${version_args[@]}" -j"$JOBS"
}

build_nested_jni() {
    local repo="$1" jni="$2" abi="$3" out_tag="$4"
    shift 4
    local dir="$CORE_SOURCE_ROOT/$repo"
    local version_args=()
    mapfile -t version_args < <(archive_ndk_args "$repo")
    "$NDK_BUILD" -C "$dir/$jni" \
        APP_ABI="$abi" APP_SHORT_COMMANDS=true \
        NDK_LIBS_OUT="$dir/android-libs" \
        NDK_OUT="$dir/android-obj/$out_tag" \
        "${version_args[@]}" "$@" -j"$JOBS"
}

for abi in "${ABIS[@]}"; do
    build_nested_jni bsnes-mercury target-libretro/jni "$abi" "$abi" APP_PLATFORM=android-26 PROFILE=performance
    build_root_jni fceumm "$abi"
    build_root_jni pcsx-rearmed "$abi"
    build_nested_jni gambatte libgambatte/libretro/jni "$abi" "$abi"
    build_nested_jni gearsystem platforms/libretro/jni "$abi" "$abi"
done

build_blastem() {
    local abi="$1" platform="$2" dir="$CORE_SOURCE_ROOT/blastem"
    local out="$dir/android-libs/$abi"
    local core_args="NEW_CORE=1 NOLTO=1" generated
    if [[ "$SOURCE_ARCHIVE" == "1" ]]; then
        for generated in m68k.c m68k.h z80.c z80.h upd78k2.c upd78k2.h; do
            if [[ ! -f "$dir/$generated" ]]; then
                printf 'BlastEm release input missing: %s\n' "$generated" >&2
                return 1
            fi
            core_args+=" -o $generated"
        done
    fi
    mkdir -p "$out"
    "$MAKE" -C "$dir" -f Makefile.libretro core \
        platform="$platform" ANDROID_API=26 NDK_LLVM="$BLASTEM_LLVM" PYTHON="$PYTHON" \
        CORE_ARGS="$core_args" \
        OBJDIR="obj/release-$platform-nolto" LIBOBJDIR="obj/release-$platform-nolto/lib" -j"$JOBS"
    "$BLASTEM_LLVM/bin/llvm-strip" --strip-unneeded "$dir/blastem_libretro_android.so"
    cp -v "$dir/blastem_libretro_android.so" "$out/blastem_libretro_android.so"
}

for abi in "${ABIS[@]}"; do
    case "$abi" in
        arm64-v8a) build_blastem "$abi" android-arm64 ;;
        armeabi-v7a) build_blastem "$abi" android-arm ;;
        x86) build_blastem "$abi" android-x86 ;;
        x86_64) build_blastem "$abi" android-x86_64 ;;
    esac
done

mgba_version_args=()
if [[ "$SOURCE_ARCHIVE" == "1" ]]; then
    mgba_version_args=(-DSKIP_GIT=ON -DGIT_COMMIT=6c062d1407aa4bfec3235cebb12d229abf781779
        -DGIT_COMMIT_SHORT=6c062d140 -DGIT_REV=9180)
fi
for abi in "${ABIS[@]}"; do
    build_dir="$CORE_SOURCE_ROOT/mgba/build-android-$abi"
    "$CMAKE" -S "$CORE_SOURCE_ROOT/mgba" -B "$build_dir" -G Ninja \
        -DCMAKE_MAKE_PROGRAM="$NINJA" \
        -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-21 \
        -DBUILD_LIBRETRO=ON -DBUILD_QT=OFF -DBUILD_SDL=OFF \
        -DBUILD_TEST=OFF -DBUILD_STATIC=OFF "${mgba_version_args[@]}"
    "$CMAKE" --build "$build_dir" --parallel "$JOBS"
done

build_mupen() {
    local abi="$1" dir="$CORE_SOURCE_ROOT/mupen64plus-next"
    # NDK object paths contain a second copy of the source prefix on Windows.
    local out="$CORE_SOURCE_ROOT/.mupen"
    local version_args=()
    mapfile -t version_args < <(archive_ndk_args mupen64plus-next)
    local args=(-C "$dir/libretro/jni" APP_ABI="$abi" APP_PLATFORM=android-26 GLES3=1
        APP_SHORT_COMMANDS=true STRINGS="$STRINGS" NDK_LIBS_OUT="$dir/android-libs"
        NDK_OUT="$out" "${version_args[@]}" -j"$JOBS")
    local first_status=0
    "$NDK_BUILD" "${args[@]}" || first_status=$?
    if (( first_status != 0 )); then
        local object destination
        object="$(find "$out/local/$abi" -type f -path '*/asm_defines/asm_defines.o' -print -quit)"
        if [[ -z "$object" ]]; then
            printf 'Mupen64Plus offset object was not produced for %s.\n' "$abi" >&2
            exit "$first_status"
        fi
        destination="$out/local/$abi/asm_defines"
        mkdir -p "$destination"
        "$STRINGS" "$object" | tr -d '\r' | awk \
            -v dest_dir="$destination/" \
            -f "$dir/mupen64plus-core/tools/gen_asm_defines.awk"
        "$NDK_BUILD" "${args[@]}"
    fi
}

for abi in "${ABIS[@]}"; do
    build_mupen "$abi"
done

for abi in "${ABIS[@]}"; do
    sha256sum \
        "$CORE_SOURCE_ROOT/blastem/android-libs/$abi/blastem_libretro_android.so" \
        "$CORE_SOURCE_ROOT/bsnes-mercury/android-libs/$abi/libretro.so" \
        "$CORE_SOURCE_ROOT/fceumm/libs/$abi/libretro.so" \
        "$CORE_SOURCE_ROOT/mupen64plus-next/android-libs/$abi/libretro.so" \
        "$CORE_SOURCE_ROOT/gambatte/android-libs/$abi/libretro.so" \
        "$CORE_SOURCE_ROOT/mgba/build-android-$abi/mgba_libretro.so" \
        "$CORE_SOURCE_ROOT/gearsystem/android-libs/$abi/libretro.so" \
        "$CORE_SOURCE_ROOT/pcsx-rearmed/libs/$abi/libretro.so"
done
