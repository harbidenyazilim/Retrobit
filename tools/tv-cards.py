#!/usr/bin/env python3
"""Enumerate every card in the current filtered grid using short swipes, print x-offset + title.

Usage: python tools/tv-cards.py [outfile]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
PAGES = int(os.environ.get("PAGES", "10"))


def raw():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/x.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/x.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def geo(s):
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if not m:
            continue
        out.append((a, [int(g) for g in m.groups()]))
    return out


def cards(s):
    res = []
    for a, b in geo(s):
        cd = (a.get("content-desc") or "").strip()
        if cd and b[1] >= 400 and b[1] < 970 and b[2] - b[0] < 400:
            res.append((b[0], b[1], cd))
    return sorted(set(res))


def main():
    seen = {}
    for i in range(PAGES):
        s = raw()
        page = cards(s)
        print("page%d:" % i, [t[:42] for _, _, t in page])
        for x, y, t in page:
            seen.setdefault(t, x)
        if i == 0:
            for a, b in geo(s):
                if (a.get("text") or "").strip() in list("ABCDEFGHIJKLMNOPQRSTUVWXYZ#") \
                        and 300 < b[1] < 380:
                    pass
        subprocess.run([ADB, "-s", D, "shell", "input", "swipe", "900", "760", "900", "600",
                        "600"], capture_output=True, errors="replace")
        time.sleep(1.4)
    print("TOTAL", len(seen))
    if len(sys.argv) > 1:
        with open(sys.argv[1], "w", encoding="utf-8") as f:
            for t, x in sorted(seen.items(), key=lambda kv: kv[1]):
                f.write("%d\t%s\n" % (x, t))
    return 0


sys.exit(main())
