#!/usr/bin/env bash
# Send D-pad keyevents, then print the focused node plus every visible label with bounds.
# Usage: bash tools/tv-focus.sh <dump-name> [keyevent ...]     (keys are sent one per ~220ms)
# Reads SERIAL/ADB from the environment; pairs each dump with a screenshot in shots/.
set -uo pipefail
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:?set SERIAL=<host:port>}"
RUN="${RUN:?set RUN=<build-logs run dir, e.g. build-logs/mibox-1256>}"
NAME="${1:?dump name}"
shift
export MSYS_NO_PATHCONV=1
for k in "$@"; do
    "$ADB" -s "$SERIAL" shell input keyevent "$k" >/dev/null 2>&1
    sleep 0.25
done
[ -n "${SHOT:-1}" ] && "$ADB" -s "$SERIAL" exec-out screencap -p > "$RUN/shots/$NAME.png" 2>/dev/null
"$ADB" -s "$SERIAL" shell uiautomator dump "/sdcard/$NAME.xml" >/dev/null 2>&1
"$ADB" -s "$SERIAL" pull -q "/sdcard/$NAME.xml" "$RUN/dumps/$NAME.xml" >/dev/null 2>&1
python - "$RUN/dumps/$NAME.xml" <<'PY'
import re,sys,io
p=sys.argv[1]
try: s=open(p,encoding="utf-8",errors="replace").read()
except OSError: print("DUMP MISSING"); raise SystemExit
w=io.TextIOWrapper(sys.stdout.buffer,encoding="utf-8")
def attrs(tag):
    return dict(re.findall(r'(\w[\w-]*)="([^"]*)"',tag))
for tag in re.findall(r'<node[^>]*?>',s):
    a=attrs(tag)
    if a.get("focused")=="true":
        w.write("FOCUS %s desc=%r text=%r cls=%s %s\n" % (a.get("clickable"),a.get("content-desc"),a.get("text"),a.get("class"),a.get("bounds")))
for tag in re.findall(r'<node[^>]*?>',s):
    a=attrs(tag)
    t=(a.get("text") or a.get("content-desc") or "").strip()
    if t:
        m=re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",a.get("bounds",""))
        y,x=(int(m.group(2)),int(m.group(1))) if m else (-1,-1)
        w.write("  y=%4d x=%4d %r%s\n" % (y,x,t," [click]" if a.get("clickable")=="true" else ""))
w.write("nodes=%d\n" % len(re.findall(r"<node",s)))
w.flush()
PY
