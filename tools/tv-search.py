#!/usr/bin/env python3
"""Type a query into the TV search field, print the result count and the first card titles.

The search EditText is reachable with DPAD_UP from the results grid; once focused, `input text` works.
Usage: python tools/tv-search.py <query> [--keep-letter]
Clears the field first with KEYCODE_DEL so repeated calls are independent.
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")


def key(k, wait=0.18):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(wait)


def dump():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/s.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/s.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def rows(s):
    hdr, cards, focus = "", [], ""
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        t = (a.get("text") or "").strip()
        m = re.match(r"\[(\d+),(\d+)\]", a.get("bounds", ""))
        if not t or not m:
            continue
        x, y = int(m.group(1)), int(m.group(2))
        if 100 < y < 170 and "/" in t:
            hdr = t
        elif y >= 400 and t.upper() not in ("NEOGEO", "NES", "SNES", "N64", "GBA", "SEGA") \
                and "Oyna" not in t and "Geri" not in t and "START" not in t \
                and "Rastgele" not in t and "bas" not in t:
            cards.append((y, x, t))
        if a.get("focused") == "true" and y < 200:
            focus = t
    return hdr, [t for _, _, t in sorted(cards)], focus


def main():
    q = sys.argv[1]
    for _ in range(60):
        key("67", 0.03)
    time.sleep(0.4)
    subprocess.run([ADB, "-s", D, "shell", "input", "text", q.replace(" ", "%s")],
                   capture_output=True, errors="replace")
    time.sleep(2.2)
    s = dump()
    hdr, cards, focus = rows(s)
    name = os.environ.get("OUT", "build-logs/mibox-1256/dumps/zz-search.xml")
    with open(name, "w", encoding="utf-8") as f:
        f.write(s)
    print("query=%r focus=%r header=%r" % (q, focus, hdr))
    for c in cards[:10]:
        print("   ", c)
    if "--enter" in sys.argv:
        key("20")
        key("20")
        key("23", 3.0)


main()
