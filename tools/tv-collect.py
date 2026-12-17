#!/usr/bin/env python3
"""Harvest every visible card title by walking the TV grid with DPAD_DOWN and dumping each screen.

Collects (title, system-tag) pairs from the results grid below a y threshold, scrolling until the
set stops growing (or --screens is reached). Use it to enumerate what the device actually indexed.
Usage: python tools/tv-collect.py <out.tsv> [--y0 430] [--screens 60] [--step 5]
Requires the search/library grid to already be focused on its first card.
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")


def dump_text():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/c.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/c.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def cards(s, y0):
    """Return title -> system tag using the pair of labels inside each card column."""
    items = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        t = (a.get("text") or "").strip()
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if t and m:
            items.append((int(m.group(1)), int(m.group(2)), t))
    titles = [i for i in items if i[1] >= y0 and not re.fullmatch(r"[A-Z0-9 ]{2,7}", i[2])]
    tags = [i for i in items if i[1] >= y0 and re.fullmatch(r"[A-Z0-9 ]{2,7}", i[2])]
    out = []
    for x, y, t in titles:
        near = [g for g in tags if abs(g[0] - x) < 400 and abs(g[1] - y) < 120]
        out.append((t, near[0][2] if near else ""))
    return out


def main():
    out = sys.argv[1]
    y0 = int(sys.argv[sys.argv.index("--y0") + 1]) if "--y0" in sys.argv else 430
    screens = int(sys.argv[sys.argv.index("--screens") + 1]) if "--screens" in sys.argv else 60
    step = int(sys.argv[sys.argv.index("--step") + 1]) if "--step" in sys.argv else 5
    seen = {}
    stall = 0
    for n in range(screens):
        s = dump_text()
        got = cards(s, y0)
        new = 0
        for t, g in got:
            if t not in seen:
                seen[t] = g
                new += 1
        stall = 0 if new else stall + 1
        if stall >= 3:
            print("no growth for %d screens, stopping" % stall)
            break
        for _ in range(step):
            subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", "20"],
                           capture_output=True, errors="replace")
            time.sleep(0.22)
        if n % 5 == 0:
            print("screen %d collected %d" % (n, len(seen)))
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        for t in sorted(seen):
            f.write("%s\t%s\n" % (t, seen[t]))
    print("TOTAL %d titles -> %s" % (len(seen), out))


main()
