#!/usr/bin/env python3
"""Launch a library game by title from the home screen and screenshot the first seconds of play.

Home -> RIGHT to Ara -> CENTER -> clear field -> type query -> BACK to hide the IME -> DOWN into the
grid -> CENTER to open the card -> A (keyevent 29) to play. Screenshots land in $RUN/shots, dumps in
$RUN/dumps. Usage:
  python tools/tv-play.py "<title query>" <tag> [--open-only] [--wait 12] [--shots 6]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")


def key(k, w=0.5):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(w)


def dump(name):
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/p.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/p.xml"],
                       capture_output=True, errors="replace")
    s = r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")
    with open(os.path.join(RUN, "dumps", name + ".xml"), "w", encoding="utf-8") as f:
        f.write(s)
    return s


def shot(name):
    r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"],
                       capture_output=True)
    with open(os.path.join(RUN, "shots", name + ".png"), "wb") as f:
        f.write(r.stdout)


def labels(s, y0=0):
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        t = (a.get("text") or a.get("content-desc") or "").strip()
        m = re.match(r"\[(\d+),(\d+)\]", a.get("bounds", ""))
        if t and m and int(m.group(2)) >= y0:
            out.append((int(m.group(2)), int(m.group(1)), t, a.get("focused") == "true"))
    return out


def focus_desc(s):
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        if a.get("focused") == "true":
            return "%s %r/%r" % (a.get("bounds"), a.get("text"), a.get("content-desc"))
    return "none"


def main():
    q = sys.argv[1]
    tag = sys.argv[2]
    open_only = "--open-only" in sys.argv
    wait = float(sys.argv[sys.argv.index("--wait") + 1]) if "--wait" in sys.argv else 12.0
    nshots = int(sys.argv[sys.argv.index("--shots") + 1]) if "--shots" in sys.argv else 6

    s = dump(tag + "-a-home")
    key("19", 0.8)
    key("19", 0.8)
    s = dump(tag + "-a2-navfocus")
    print("nav focus:", focus_desc(s))
    for _ in range(3):
        key("21", 0.3)
    for _ in range(6):
        s = dump(tag + "-b-nav")
        if any(f and "Ara" in t and len(t) < 12 for _, _, t, f in labels(s, 0)):
            break
        key("22", 0.35)
    key("23", 1.6)
    for attempt in range(3):
        key("19", 0.5)
        key("19", 0.5)
        key("23", 0.9)
        for _ in range(60):
            key("67", 0.02)
        subprocess.run([ADB, "-s", D, "shell", "input", "text", "zx"],
                       capture_output=True, errors="replace")
        time.sleep(1.2)
        s = dump(tag + "-c-probe%d" % attempt)
        if any(t.strip().endswith("zx") for _, _, t, _ in labels(s, 0) if len(t) < 8):
            print("field focused on attempt %d, focus=%s" % (attempt, focus_desc(s)))
            break
        print("attempt %d did not focus field: %s" % (attempt, focus_desc(s)))
        key("4", 0.6)
    for _ in range(60):
        key("67", 0.02)
    subprocess.run([ADB, "-s", D, "shell", "input", "text", q.replace(" ", "%s")],
                   capture_output=True, errors="replace")
    time.sleep(2.2)
    s = dump(tag + "-c-query")
    hdr = [t for y, x, t, f in labels(s) if 100 < y < 170 and "/" in t]
    print("header:", hdr, "| focus:", focus_desc(s))
    key("4", 1.0)
    s = dump(tag + "-d-ime-off")
    print("after IME close focus:", focus_desc(s))
    key("20", 0.7)
    key("20", 0.7)
    key("20", 0.7)
    s = dump(tag + "-e-grid")
    print("grid focus:", focus_desc(s))
    for y, x, t, f in labels(s, 400)[:8]:
        print("   card y=%d x=%d %r%s" % (y, x, t, " <FOC>" if f else ""))
    if open_only:
        return 0
    key("23", 2.5)
    s = dump(tag + "-f-detail")
    print("detail focus:", focus_desc(s))
    shot(tag + "-g-detail")
    key("29", wait / 3.0)
    for i in range(nshots):
        shot("%s-play%02d" % (tag, i))
        time.sleep(wait / max(1, nshots))
    s = dump(tag + "-h-play")
    print("in-game focus:", focus_desc(s))
    for y, x, t, f in labels(s, 0)[:10]:
        print("   label y=%d x=%d %r" % (y, x, t))
    return 0


sys.exit(main())
