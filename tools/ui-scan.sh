#!/usr/bin/env bash
# Capture a uiautomator dump from the QA device, list labelled nodes, and run the overlap scan.
# Usage: bash tools/ui-scan.sh <dump-name> [node-text-regex-filter]
# Env: SERIAL, ADB, OUT (evidence dir), SCREEN (default 1600x900)
set -uo pipefail
NAME="${1:?dump name}"
FILTER="${2:-}"
ADB="${ADB:-C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-127.0.0.1:16416}"
OUT="${OUT:-build-logs/p3q-2gb-1254}"
SCREEN="${SCREEN:-1600x900}"
export MSYS_NO_PATHCONV=1 PYTHONIOENCODING=utf-8
cd "$(dirname "$0")/.." || exit 2

"$ADB" -s "$SERIAL" shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
"$ADB" -s "$SERIAL" exec-out cat /sdcard/ui.xml 2>/dev/null | tr -d '\000' > "$OUT/dumps/$NAME.xml"

python - "$OUT/dumps/$NAME.xml" "$FILTER" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, filt = sys.argv[1], sys.argv[2]
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
raw = open(path, "rb").read().decode("utf-8", "replace")
root = ET.fromstring(re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", raw))
pat = re.compile(filt) if filt else None
labelled = 0
for node in root.iter("node"):
    t = (node.get("text") or "").strip()
    d = (node.get("content-desc") or "").strip()
    if not (t or d):
        continue
    labelled += 1
    line = (f"{(node.get('class') or '').split('.')[-1]:11s} {node.get('bounds'):26s} "
            f"clk={node.get('clickable')[:1]} {t[:46]!r}|{d[:40]!r}")
    if pat is None or pat.search(t + "|" + d):
        print(line)
print(f"[labelled={labelled}]")
PY

python tools/ui-overlap-check.py "$OUT/dumps/$NAME.xml" "$SCREEN" | tail -10
