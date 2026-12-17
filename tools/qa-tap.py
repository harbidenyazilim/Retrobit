#!/usr/bin/env python3
"""Print the centre of the first uiautomator node whose text or content-desc matches a regex.

Usage: python tools/qa-tap.py <dump.xml> <regex>   ->  "x y" or NOMATCH
Lets a QA script tap Compose targets by label instead of hard-coded coordinates.
"""
import re
import sys
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

raw = open(sys.argv[1], "rb").read().decode("utf-8", "replace")
root = ET.fromstring(re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", raw))
pat = re.compile(sys.argv[2])
for n in root.iter("node"):
    t = (n.get("text") or "").strip()
    d = (n.get("content-desc") or "").strip()
    if pat.search(t) or pat.search(d):
        b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds") or "")]
        if len(b) == 4:
            print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            break
else:
    print("NOMATCH")
