#!/usr/bin/env python3
"""Tap-driven Neo Geo/console title launcher with header verification at every hop.

The chip row and the letter row both re-layout when a filter changes, so every tap uses coordinates
read from a fresh dump; the header count ("N / 3457") is printed after each hop to prove the filter is
what we think it is. Usage:
  python tools/tv-shot.py <CHIP> <LETTER> "<title substring>" <tag> [--play] [--hold 40] [--shots 4]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")
PKG = os.environ.get("PKG", "com.retrobit.testapp")


def arg(name, default=None):
    return sys.argv[sys.argv.index(name) + 1] if name in sys.argv else default


def raw():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/x.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/x.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def nodes(s):
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if m:
            a["_b"] = tuple(int(g) for g in m.groups())
            out.append(a)
    return out


def count(h):
    m = re.match(r"(\d+)", h or "")
    return int(m.group(1)) if m else 99999


def header(s):
    h = re.findall(r'text="(\d+ / \d+)"', s)
    return h[0] if h else "?"


def tap(x, y, wait=2.4):
    subprocess.run([ADB, "-s", D, "shell", "input", "tap", str(x), str(y)],
                   capture_output=True, errors="replace")
    time.sleep(wait)


def key(k, w=0.6):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(w)


def shot(name):
    r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"], capture_output=True)
    with open(os.path.join(RUN, "shots", name + ".png"), "wb") as f:
        f.write(r.stdout)


def row(s, lo, hi, maxlen):
    out = {}
    for a in nodes(s):
        t = (a.get("text") or "").strip()
        if t and lo < a["_b"][1] < hi and len(t) <= maxlen:
            out[t.upper()] = ((a["_b"][0] + a["_b"][2]) // 2, (a["_b"][1] + a["_b"][3]) // 2)
    return out


def cards(s):
    return [(a.get("content-desc") or "", a["_b"]) for a in nodes(s)
            if a["_b"][1] >= 400 and a["_b"][1] < 970 and (a.get("content-desc") or "").strip()
            and a["_b"][2] - a["_b"][0] < 400]


def main():
    chip, letter, want, tag = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
    play = "--play" in sys.argv
    hold = float(arg("--hold", "40"))
    nshots = int(arg("--shots", "4"))

    subprocess.run([ADB, "-s", D, "shell", "am", "start", "--activity-clear-top",
                    "-n", PKG + "/com.retrobit.app.MainActivity"],
                   capture_output=True, errors="replace")
    time.sleep(6)
    s = raw()
    print("start header:", header(s))
    before = count(header(s))

    if chip and chip.upper() != "TÜMÜ":
        chips = row(s, 200, 270, 8)
        c = chips.get(chip.upper())
        if not c:
            print("chip label not found; have", list(chips)[:10])
            return 1
        tap(*c)
        s = raw()
        now = count(header(s))
        print("after chip %s: %s" % (chip, header(s)))
        if now > before:
            print("chip toggled OFF, tapping again")
            chips = row(s, 200, 270, 8)
            if chip.upper() in chips:
                tap(*chips[chip.upper()])
                s = raw()
                print("chip re-applied: %s" % header(s))

    if letter:
        letters = row(s, 300, 380, 2)
        lt = letters.get(letter.upper())
        if not lt:
            print("letter not in row; have", "".join(sorted(letters)))
            return 1
        tap(*lt)
        s = raw()
        print("after letter %s: %s" % (letter, header(s)))

    for _ in range(14):
        subprocess.run([ADB, "-s", D, "shell", "input", "swipe", "900", "600", "900", "860",
                        "500"], capture_output=True, errors="replace")
        time.sleep(1.1)
    s = raw()
    for _ in range(int(arg("--swipes", "10"))):
        found = [(cd, b) for cd, b in cards(s) if want.lower() in cd.lower()]
        if found:
            break
        subprocess.run([ADB, "-s", D, "shell", "input", "swipe", "900", "860", "900", "600",
                        "500"], capture_output=True, errors="replace")
        time.sleep(1.5)
        s = raw()
    found = [(cd, b) for cd, b in cards(s) if want.lower() in cd.lower()]
    if not found:
        print("NOT FOUND. visible:", [cd[:44] for cd, b in found or cards(s)])
        return 1
    cd, b = found[0]
    print("card:", repr(cd[:70]))
    open(os.path.join(RUN, "dumps", tag + "-grid.xml"), "w", encoding="utf-8").write(s)
    tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, 4.0)
    if not play:
        shot(tag + "-card")
        return 0
    step = hold / max(1, nshots)
    for i in range(nshots):
        time.sleep(step)
        shot("%s-p%d" % (tag, i))
    return 0


sys.exit(main())
