#!/usr/bin/env bash
# Dump the current UI and tap the centre of the first node matching a regex, in one step.
# Usage: bash tools/qa-tap-live.sh <text/content-desc regex> [--dry] [--keep]
# A stale dump plus an old coordinate silently taps the wrong row after any scroll, so the
# dump and the tap must be one atomic action; --dry prints instead of tapping.
# Env: SERIAL, ADB, OUT (evidence dir for the dump)
set -uo pipefail
PAT="${1:?regex}"
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-127.0.0.1:16416}"
OUT="${OUT:-build-logs/p3q-2gb-1254}"
export MSYS_NO_PATHCONV=1 PYTHONIOENCODING=utf-8
cd "$(dirname "$0")/.." || exit 2

"$ADB" -s "$SERIAL" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
"$ADB" -s "$SERIAL" exec-out cat /sdcard/ui.xml 2>/dev/null | tr -d '\000' > "$OUT/dumps/live.xml"
COORDS="$(python tools/qa-tap.py "$OUT/dumps/live.xml" "$PAT")"
if [ -z "$COORDS" ] || [ "$COORDS" = "NOMATCH" ]; then
    echo "NOMATCH: $PAT"
    exit 1
fi
if [[ " $* " == *" --dry "* ]]; then
    echo "DRY $COORDS for /$PAT/"
    exit 0
fi
[[ " $* " == *" --keep "* ]] || rm -f "$OUT/dumps/live.xml"
echo "TAP $COORDS for /$PAT/"
"$ADB" -s "$SERIAL" shell input tap $COORDS
