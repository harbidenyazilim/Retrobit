#!/usr/bin/env python3
"""Pair checkable uiautomator nodes with their nearest text label.

Usage: python tools/ui-switches.py <dump.xml> [--all]
Reports each checkable row with its resolved label and checked state, which is
how a Compose settings row exposes a switch: the label TextView and the
Switch node are siblings, so bounds have to be matched geometrically.
"""
import re
import sys
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

raw = open(sys.argv[1], "rb").read().decode("utf-8", "replace")
root = ET.fromstring(re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", raw))
show_all = "--all" in sys.argv

labels, switches, chips = [], [], []
for n in root.iter("node"):
    t = ((n.get("text") or "") + "|" + (n.get("content-desc") or "")).strip("| ")
    b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds") or "")]
    if len(b) != 4:
        continue
    if t:
        labels.append((b[1], b[0], b[2], t[:48]))
    if n.get("checkable") == "true":
        item = (b[1], b[0], b[2], n.get("checked") == "true", tuple(b))
        (switches if (n.get("class") or "").endswith("Switch") or (b[2] - b[0]) > 900 else chips).append(item)

def nearest(y, x0, x1, labels, window, slack):
    # A row is ~78px tall and its label sits just below the row top, so several labels
    # can fall inside the window; the closest one wins, not the first in document order.
    cand = [(abs(ly - y), t) for ly, lx0, lx1, t in labels
            if abs(ly - y) < window and lx0 >= x0 - slack and lx0 <= x1]
    return [min(cand)[1]] if cand else []


for y, x0, x1, checked, box in sorted(switches):
    print(f"ROW   y={y:4d} x={x0}-{x1} checked={str(checked):5s} {nearest(y, x0, x1, labels, 70, 10)}")
for y, x0, x1, checked, box in sorted(chips):
    near = nearest(y, x0, x1, labels, 80, 6)
    mark = "*" if checked else " "
    print(f"CHIP {mark} y={y:4d} x={x0}-{x1} {near[:1] or ['<unlabeled>']}")
if show_all:
    print("--- labels ---")
    for y, x0, x1, t in sorted(labels):
        print(f"  y={y:4d} x={x0}-{x1} {t!r}")
