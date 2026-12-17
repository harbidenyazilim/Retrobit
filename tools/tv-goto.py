#!/usr/bin/env python3
"""Drive the TV remote to focus a named control, then optionally press CENTER.

Polls uiautomator, matches the focused node's text/content-desc against a target substring, and
walks with DPAD keys (breadth-limited) until it lands there. Prints the final focus + screen labels
so a human can verify. Usage:
  python tools/tv-goto.py <label> [--press 23] [--budget 26] [--screenshot name]
Keys: 19 up 20 down 21 left 22 right 23 center 4 back.
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")
STRATEGY = ["22", "21", "19", "20", "22", "22", "19", "19", "20", "20", "21", "21"]


def key(k, wait=0.45):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(wait)


def dump(tag):
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/g.xml"],
                   capture_output=True, errors="replace")
    p = os.path.join(RUN, "dumps", tag + ".xml")
    with open(p, "wb") as f:
        subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/g.xml"], stdout=f,
                       stderr=subprocess.DEVNULL)
    return p


def nodes(path):
    s = open(path, encoding="utf-8", errors="replace").read()
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        out.append(a)
    return out


def label(a):
    return (a.get("content-desc") or "") + "|" + (a.get("text") or "")


def main():
    target = sys.argv[1]
    presses = sys.argv[sys.argv.index("--press") + 1].split(",") if "--press" in sys.argv else []
    budget = int(sys.argv[sys.argv.index("--budget") + 1]) if "--budget" in sys.argv else 26
    shot = sys.argv[sys.argv.index("--screenshot") + 1] if "--screenshot" in sys.argv else None
    out = sys.stdout
    seen_focus = None
    for i in range(budget):
        p = dump("zz-probe")
        ns = nodes(p)
        foc = [a for a in ns if a.get("focused") == "true"]
        ft = label(foc[0]) if foc else ""
        if target.lower().strip("|") in ft.lower():
            print("REACHED after %d moves: %s %s" % (i, ft, foc[0].get("bounds")), file=out)
            for k in presses:
                key(k)
            if shot:
                with open(os.path.join(RUN, "shots", shot + ".png"), "wb") as f:
                    subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"],
                                   stdout=f, stderr=subprocess.DEVNULL)
            p = dump("zz-landed")
            for a in nodes(p):
                t = (a.get("text") or a.get("content-desc") or "").strip()
                if t:
                    print("  %s %r%s" % (a.get("bounds"), t, " [click]" if a.get("clickable") == "true" else ""), file=out)
            print("FOCUS: " + label([a for a in nodes(p) if a.get("focused") == "true"][0]), file=out)
            return 0
        if ft == seen_focus and i > 3:
            STRATEGY[:] = STRATEGY[-4:] + STRATEGY[:4]
        seen_focus = ft
        key(STRATEGY[i % len(STRATEGY)])
    print("NOT REACHED within budget; last focus: %s" % (seen_focus or "?"), file=out)
    return 1


sys.exit(main())
