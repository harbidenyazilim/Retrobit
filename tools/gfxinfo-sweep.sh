#!/usr/bin/env bash
# Frame-jank sweep for Retrobit UI navigation.
# Resets gfxinfo, lets you navigate with the remote for N seconds, then reports frame stats.
# Usage: bash tools/gfxinfo-sweep.sh [adb-serial] [seconds] [package]
set -euo pipefail

SERIAL="${1:-127.0.0.1:16384}"
DURATION="${2:-20}"
PKG="${3:-com.retrobit.testapp}"
ADB="${ADB:-adb}"

if [[ ! "$PKG" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]]; then
  printf 'Invalid Android package: %s\n' "$PKG" >&2
  exit 2
fi

"$ADB" -s "$SERIAL" shell dumpsys gfxinfo "$PKG" reset > /dev/null
printf '%s: record navigation or idle for %s seconds.\n' "$PKG" "$DURATION"
sleep "$DURATION"

REPORT="$("$ADB" -s "$SERIAL" shell dumpsys gfxinfo "$PKG")"
printf '%s\n' "$REPORT" | awk '
  /Total frames rendered:/ {
    if (seen++) exit
    total = $NF + 0
    print
  }
  /Janky frames:/ { print }
  /Number (Missed Vsync|High input latency|Slow UI|Slow bitmaps|Slow issue)/ { print }
  /(50th|90th|95th|99th) percentile:/ && total > 0 { print }
  END {
    if (!seen) { print "No frame report; confirm the package is running."; exit 1 }
    if (total == 0) print "Zero frames; percentiles omitted."
  }'
