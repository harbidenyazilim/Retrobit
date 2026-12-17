#!/usr/bin/env bash
# Sample one package's RSS/CPU/threads plus /data headroom into a CSV.
# Usage: bash tools/perf-sample.sh <out.csv> [samples] [interval-sec] [package]
# cpu_cores is a fraction of one core from /proc/<pid>/stat tick deltas over the measured gap, so it
# is comparable across the 2 GB phone VM and the Mi Box without depending on `top` output formats.
# `NA` means the tick read failed or there was no previous sample — never confuse it with real 0.
set -uo pipefail
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:?set SERIAL=<host:port>}"
OUT="${1:?out.csv}"
N="${2:-360}"
IV="${3:-5}"
PKG="${4:-com.retrobit.testapp}"
export MSYS_NO_PATHCONV=1

echo "ts,pid,rss_kb,cpu_cores,threads,data_free_kb" > "$OUT"
prev_ticks=0
prev_ts=0
for _ in $(seq "$N"); do
    raw="$("$ADB" -s "$SERIAL" shell "P=\$(pidof $PKG); echo PID=\$P; cat /proc/\$P/stat 2>/dev/null; grep VmRSS /proc/\$P/status 2>/dev/null; ls /proc/\$P/task 2>/dev/null | wc -l; df /data 2>/dev/null | tail -1" 2>/dev/null | tr -d '\r')"
    pid="$(printf '%s\n' "$raw" | sed -n 's/^PID=\([0-9]*\).*/\1/p')"
    [ -z "$pid" ] && { sleep "$IV"; continue; }
    ticks="$(printf '%s\n' "$raw" | awk '/^ *[0-9]+ \(/{print $14+$15; exit}')"
    rss="$(printf '%s\n' "$raw" | sed -n 's/^VmRSS:[[:space:]]*\([0-9]*\).*/\1/p')"
    thr="$(printf '%s\n' "$raw" | grep -E '^[0-9]+$' | tail -1)"
    free="$(printf '%s\n' "$raw" | awk 'END{print $(NF-2)}')"
    now="$(date +%s)"
    # The adb round trip is slower than IV, so divide by the measured gap, not the nominal one.
    dt=$((now - prev_ts))
    if [ -n "$ticks" ] && [ "$prev_ticks" -gt 0 ] && [ "$dt" -gt 0 ]; then
        cpu="$(awk -v a="$ticks" -v b="$prev_ticks" -v w="$dt" 'BEGIN{printf "%.2f", (a-b)/(w*100)}')"
    else
        cpu="NA"
    fi
    if [ -n "$ticks" ]; then prev_ticks="$ticks"; fi
    prev_ts="$now"
    echo "$now,$pid,${rss:-0},${cpu},${thr:-0},${free:-0}" >> "$OUT"
    sleep "$IV"
done
echo "SAMPLES $(wc -l < "$OUT") -> $OUT"
