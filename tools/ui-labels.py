#!/usr/bin/env python3
"""Print every labelled uiautomator node sorted by vertical position.

Usage: python tools/ui-labels.py <dump.xml> [--y0 N] [--y1 N] [--upper] [--full]
QA helper for walking a Compose screen section by section: `--upper` keeps only
ALL-CAPS section headers, which is how Retrobit labels its setting groups.
"""
import re
import sys
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

path = sys.argv[1]
args = sys.argv[2:]
upper = "--upper" in args
wide = 10**6 if "--full" in args else 52
y0 = int(args[args.index("--y0") + 1]) if "--y0" in args else -10**9
y1 = int(args[args.index("--y1") + 1]) if "--y1" in args else 10**9

raw = open(path, "rb").read().decode("utf-8", "replace")
root = ET.fromstring(re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", raw))

rows = []
for n in root.iter("node"):
    t = (n.get("text") or n.get("content-desc") or "").strip()
    b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds") or "")]
    if not t or len(b) != 4:
        continue
    if not (y0 <= b[1] <= y1):
        continue
    if upper and (t != t.upper() or len(t) < 4):
        continue
    mark = "F" if n.get("focused") == "true" else ("S" if n.get("selected") == "true" else " ")
    rows.append((b[1], b[0], b[2], mark, t[:wide]))

for y, x0, x1, mark, t in sorted(rows):
    print(f"{mark} y={y:4d} x={x0:4d}-{x1:4d} {t!r}")
print(f"[{len(rows)} labelled]")
