#!/usr/bin/env python3
"""Verified D-pad recipe to search a title on the TV and open/launch the first matching card.

Chain proven on the Mi Box: from any Retrobit screen DPAD_UP reaches the top nav, DPAD_RIGHT walks
Geri/Favoriler/Ara/Ayarlar/Phonepad; inside Ara the field is one DPAD_RIGHT from 'Geri'; typing needs
`input text` with %s for spaces; KEYCODE_ENTER both commits the query and releases the focus trap that
otherwise keeps DPAD_DOWN inside the EditText. Usage:
  python tools/tv-nav.py "<query>" [--play] [--card N]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")
TAG = os.environ.get("TAG", "nav")
NAV_LABELS = {"Geri", "Favoriler", "Ara", "Ayarlar", "Phonepad"}


def key(k, w=0.6):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(w)


def snap(name=None):
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/x.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/x.xml"],
                       capture_output=True, errors="replace")
    s = r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")
    if name:
        with open(os.path.join(RUN, "dumps", name + ".xml"), "w", encoding="utf-8") as f:
            f.write(s)
    return s


def shot(name):
    r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"], capture_output=True)
    with open(os.path.join(RUN, "shots", name + ".png"), "wb") as f:
        f.write(r.stdout)


def parsed(s):
    focus, hdr, cards = "", "", []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if not m:
            continue
        x0, y0, x1, y1 = (int(g) for g in m.groups())
        t = (a.get("text") or "").strip()
        cd = (a.get("content-desc") or "").strip()
        if a.get("focused") == "true":
            focus = "%s %r" % (a.get("bounds"), t or cd)
        if t and 100 < y0 < 170 and "/" in t:
            hdr = t
        if (t or cd) and y0 >= 380 and a.get("class", "").endswith("View") and x1 - x0 < 400:
            cards.append((y0, x0, cd or t))
    return focus, hdr, sorted(cards)


def main():
    q = sys.argv[1]
    play = "--play" in sys.argv
    card = int(sys.argv[sys.argv.index("--card") + 1]) if "--card" in sys.argv else 0
    for _ in range(3):
        f, _, _ = parsed(snap())
        if re.search(r"'(Geri|Favoriler|Ara|Ayarlar|Phonepad)'", f):
            break
        key("19", 0.45)
    for _ in range(6):
        f, _, _ = parsed(snap())
        if "'Ara'" in f:
            break
        key("22", 0.4)
    key("23", 1.8)
    key("22", 0.6)
    for _ in range(60):
        key("67", 0.02)
    subprocess.run([ADB, "-s", D, "shell", "input", "text", q.replace(" ", "%s")],
                   capture_output=True, errors="replace")
    time.sleep(2.2)
    key("66", 1.6)
    s = snap(TAG + "-1-query")
    f, hdr, cards = parsed(s)
    print("after ENTER focus=%s header=%r" % (f, hdr))
    key("20", 0.7)
    s = snap(TAG + "-2-grid")
    f, hdr, cards = parsed(s)
    print("grid focus=%s header=%r cards=%d" % (f, hdr, len(cards)))
    for y, x, t in cards[:8]:
        print("   y=%d x=%d %r" % (y, x, t[:70]))
    for _ in range(card):
        key("22", 0.5)
    s = snap(TAG + "-3-target")
    f, hdr, cards = parsed(s)
    print("target focus=%s" % f)
    shot(TAG + "-4-before")
    key("23", 2.6)
    s = snap(TAG + "-5-detail")
    f, hdr, cards = parsed(s)
    print("detail focus=%s" % f)
    shot(TAG + "-6-detail")
    if play:
        key("29", 8.0)
        shot(TAG + "-7-boot")
    return 0


sys.exit(main())
