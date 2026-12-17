#!/usr/bin/env bash
# Continuous device-side watch for Retrobit QA runs: logcat + periodic resource/frame sampler.
# Usage: bash tools/p3q-watch.sh <adb-serial> <out-dir> [package] [interval-sec]
set -uo pipefail

SERIAL="${1:?serial}"
OUT="${2:?out dir}"
PKG="${3:-com.retrobit.testapp}"
EVERY="${4:-5}"
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
export MSYS_NO_PATHCONV=1

if [[ ! "$PKG" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]]; then
  printf 'Invalid Android package: %s\n' "$PKG" >&2
  exit 2
fi
mkdir -p "$OUT"

"$ADB" -s "$SERIAL" logcat -c >/dev/null 2>&1
"$ADB" -s "$SERIAL" logcat -v time > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

stop() {
  kill "$LOGCAT_PID" 2>/dev/null
  exit 0
}
trap stop INT TERM

while :; do
  TS="$(date +%Y%m%d-%H%M%S)"
  {
    printf '=== %s ===\n' "$TS"
    "$ADB" -s "$SERIAL" shell "dumpsys meminfo $PKG" 2>/dev/null \
      | grep -E "TOTAL PSS|TOTAL RSS|AppHeap|Views:|ViewRootImpl" | head -8
    "$ADB" -s "$SERIAL" shell "top -b -n 1 -m 6 -o %CPU,RES_NAME" 2>/dev/null | sed -n '1,8p'
    "$ADB" -s "$SERIAL" shell "dumpsys gfxinfo $PKG framestats" 2>/dev/null \
      | grep -E "Total frames rendered|Janky frames|Missed Vsync|High input|Slow UI|9[05]th|99th" | head -10
    "$ADB" -s "$SERIAL" shell "cat /proc/meminfo" 2>/dev/null | grep -E "MemAvailable|MemFree"
    "$ADB" -s "$SERIAL" shell "cat /sys/class/thermal/thermal_zone*/temp 2>/dev/null" 2>/dev/null | head -3
    "$ADB" -s "$SERIAL" shell "dumpsys activity processes" 2>/dev/null \
      | grep -E "ProcessRecord \{$PKG|lowmem|trim" | head -4
  } >> "$OUT/sampler.txt" 2>&1
  sleep "$EVERY"
done
