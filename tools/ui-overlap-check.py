#!/usr/bin/env python3
"""Detect overlapping / clipped / off-screen nodes in a uiautomator dump.

Usage: python tools/ui-overlap-check.py <dump.xml> [--screen WxH]
Reports sibling collisions (real overlap risk), text touching its own bounds
(likely ellipsis/clipping), and nodes crossing the screen edge.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

TEXT_RE = re.compile(r"[\u00c7\u011e\u0130\u015e\u00dc\u00f6\u00fc\u011f\u0131\u015f]")


def load(path):
    raw = open(path, "rb").read().decode("utf-8", "replace")
    raw = TEXT_RE.sub(lambda m: m.group(0), raw)
    return ET.fromstring(re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f]", "", raw))


def box(node):
    b = node.get("bounds") or ""
    n = re.findall(r"-?\d+", b)
    return tuple(map(int, n[:4])) if len(n) >= 4 else None


def area(r):
    return max(0, r[2] - r[0]) * max(0, r[3] - r[1])


def inter(a, b):
    return (max(a[0], b[0]), max(a[1], b[1]), min(a[2], b[2]), min(a[3], b[3]))


def label(n):
    t = (n.get("text") or n.get("content-desc") or "").strip()
    cls = (n.get("class") or "").split(".")[-1]
    return f"{cls}:{t[:44]}" if t else cls


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    root = load(sys.argv[1])
    # A portrait pass needs a portrait screen; the 1600x900 default silently flags every row
    # below y=900 off-screen, so honour the SCREEN env that ui-scan.sh already exports.
    sw, sh = 1600, 900
    env = (os.environ.get("SCREEN") or "").lower().replace("*", "x")
    if re.fullmatch(r"\d+x\d+", env):
        sw, sh = map(int, env.split("x"))
    for a in sys.argv[2:]:
        if a.startswith("--screen"):
            continue
        if "x" in a:
            sw, sh = map(int, a.split("x"))
    if "--screen" in sys.argv:
        i = sys.argv.index("--screen")
        if i + 1 < len(sys.argv):
            sw, sh = map(int, sys.argv[i + 1].split("x"))

    nodes = [n for n in root.iter("node") if box(n)]
    interesting = [n for n in nodes if (n.get("text") or n.get("content-desc") or "").strip()]
    parent = {c: p for p in root.iter() for c in p}

    def is_anc(x, y):
        while y is not None:
            if y is x:
                return True
            y = parent.get(y)
        return False

    problems = []

    for i, a in enumerate(interesting):
        ba = box(a)
        for b in interesting[i + 1:]:
            bb = box(b)
            it = inter(ba, bb)
            ov = area(it)
            if ov <= 0:
                continue
            smaller = min(area(ba), area(bb))
            if smaller <= 0:
                continue
            frac = ov / smaller
            if frac > 0.15 and not is_anc(a, b) and not is_anc(b, a):
                if frac > 0.98:
                    # uiautomator flattens Compose semantics, so a glyph TextView inside its
                    # own pill often reports as a sibling; containment is not a visual defect.
                    problems.append(
                        f"NESTED :: {label(a)} {ba} contains {label(b)} {bb}"
                    )
                    continue
                problems.append(
                    f"OVERLAP {frac*100:4.0f}% :: {label(a)} {ba} <-> {label(b)} {bb}"
                )

    for n in interesting:
        b = box(n)
        if b[0] < 0 or b[1] < 0 or b[2] > sw or b[3] > sh:
            problems.append(f"OFF-SCREEN :: {label(n)} {b} screen={sw}x{sh}")
        w, h = b[2] - b[0], b[3] - b[1]
        txt = (n.get("text") or "").strip()
        if txt and n.get("ellipsize") == "start":
            problems.append(f"ELLIPSIZED :: {label(n)} {b}")
        if txt and h < 18 and b[3] < sh - 2 and b[1] > 2:
            problems.append(f"SHORT-BOX :: {label(n)} {b} h={h}")

    print(f"nodes={len(nodes)} labelled={len(interesting)} screen={sw}x{sh}")
    if not problems:
        print("CLEAN: no overlap / off-screen / clipping detected")
    for p in sorted(set(problems)):
        print(p)
    return 0


if __name__ == "__main__":
    sys.exit(main())
