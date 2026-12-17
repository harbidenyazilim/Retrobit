#!/usr/bin/env bash
# Signed test-channel (supporterTestUnlock) build for the Xiaomi TV box.
# Usage: tools/xiaomi-test-build.sh rNN   (requires JAVA_HOME; never prints secrets)
set -o pipefail
REV="${1:?usage: xiaomi-test-build.sh rNN}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JDK="${JAVA_HOME:-C:/Users/HaciMari/.retrobit-toolchain/jdk-17.0.21.1+2}"
BT="C:/Users/HaciMari/.retrobit-toolchain/sdk/build-tools/35.0.0"
KEYS="${RETROBIT_KEYS_DIR:-$ROOT/../../../Retrobit-keys}"
export JAVA_HOME="$JDK"
export PATH="$JDK/bin:$PATH"

export RETROBIT_STORE_FILE="$KEYS/retrobit-upload.jks"
export RETROBIT_KEY_ALIAS=retrobit-upload
export RETROBIT_STORE_PASSWORD="$(grep -m1 '^Parola' "$KEYS/retrobit-upload-BILGI.txt" | sed -E 's/^[^:]*:[[:space:]]*//')"
export RETROBIT_KEY_PASSWORD="$RETROBIT_STORE_PASSWORD"

STAMP="$(date +%Y%m%d)"
LOG="$ROOT/build-logs/ui-perf-$REV-release-$STAMP.log"
cd "$ROOT" || exit 2
./gradlew :app:assemblePlayRelease -PsupporterTestUnlock=true 2>&1 | tr -d '\000' | tee "$LOG" | grep -E "BUILD SUCCESSFUL|BUILD FAILED|^e: |error:|FAILURE"
GRADLE_EXIT=${PIPESTATUS[0]}
echo "GRADLE_EXIT=$GRADLE_EXIT"
[ "$GRADLE_EXIT" -eq 0 ] || exit "$GRADLE_EXIT"

VERSION="$(grep -o '"versionName": *"[^"]*"' app/build/outputs/apk/play/release/output-metadata.json | head -1 | sed -E 's/.*"([^"]*)"$/\1/')"
STAGED="app/build/outputs/staged/play-test-unlocked"
mkdir -p "$STAGED"
SRC="app/build/outputs/apk/play/release/app-play-armeabi-v7a-release.apk"
ALIGNED="$STAGED/retrobit-$REV-armv7-aligned.apk"
OUT="$STAGED/retrobit-$VERSION-play-test-unlocked-armeabi-v7a-xiaomi-$REV.apk"

"$BT/zipalign.exe" -P 16 -f 4 "$SRC" "$ALIGNED" || exit 3
"$BT/apksigner.bat" sign --ks "$KEYS/retrobit-upload.jks" --ks-key-alias retrobit-upload \
  --ks-pass env:RETROBIT_STORE_PASSWORD --key-pass env:RETROBIT_KEY_PASSWORD \
  --out "$OUT" "$ALIGNED" || exit 4
"$BT/apksigner.bat" verify "$OUT" || exit 5
echo "APK=$OUT"
sha256sum "$OUT"
