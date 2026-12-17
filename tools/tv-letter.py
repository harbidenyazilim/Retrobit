#!/usr/bin/env python3
"""Focus a specific search letter on the TV grid and select it, then drop focus into the results.

Walks LEFT to the first letter, then RIGHT while matching the focused container's centre against the
letter labels (the focused node itself carries no text). Usage: python tools/tv-letter.py <A-Z|#>
[--into-grid]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")


def key(k, wait=0.35):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(wait)


def dump():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/t.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/t.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def parse(s):
    letters, foc, header = {}, None, ""
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if not m:
            continue
        x0, y0, x1, y1 = (int(g) for g in m.groups())
        t = (a.get("text") or "").strip()
        if 300 < y0 < 380 and t and len(t) <= 2:
            letters[t] = (x0 + x1) // 2
        if a.get("focused") == "true" and 290 < y0 < 400:
            foc = (x0 + x1) // 2
        if 100 < y0 < 170 and "/" in t:
            header = t
    return letters, foc, header


def main():
    target = sys.argv[1]
    into = "--into-grid" in sys.argv
    for _ in range(28):
        key("21", 0.15)
    for i in range(30):
        s = dump()
        letters, foc, header = parse(s)
        if foc is None:
            print("focus not in letter row (hdr=%r)" % header)
            return 1
        cand = [L for L, cx in letters.items() if abs(cx - foc) < 45]
        if target in cand:
            key("23")
            s = dump()
            letters, foc, header = parse(s)
            print("SELECTED %s header=%r" % (target, header))
            if into:
                key("20")
                key("20")
            with open(os.environ.get("OUT", "/dev/null"), "w", encoding="utf-8") as f:
                f.write(s)
            return 0
        key("22", 0.3)
    print("target %s not found while walking letters" % target)
    return 1


sys.exit(main())
