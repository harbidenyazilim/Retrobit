#!/usr/bin/env python3
"""Open a game from the search screen by chip + letter + title substring, then screenshot gameplay.

State setup (chip/letter taps, grid swipes) uses taps because the D-pad chain on this build traps focus
in the search EditText; gameplay keys are real keyevents. Usage:
  python tools/tv-open.py <CHIP> <LETTER> "<title substring>" [--play] [--hold 45] [--shots 5]
Run it while the app is on the search screen (tv-launch/tv-nav leave it there); it taps the chip and
letter labels by their bounds so it does not depend on focus.
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")
TAG = os.environ.get("TAG", "190")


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


def tap(x, y, wait=2.2):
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


def label_nodes(s, want, ymax):
    return [a for a in nodes(s)
            if (a.get("text") or "").strip().upper() == want.upper() and a["_b"][1] < ymax]


def card_nodes(s):
    return [(a.get("content-desc") or "", a["_b"]) for a in nodes(s)
            if a["_b"][1] >= 380 and a["_b"][1] < 980 and (a.get("content-desc") or "").strip()
            and a["_b"][2] - a["_b"][0] < 400]


def main():
    chip, letter, want = sys.argv[1], sys.argv[2], sys.argv[3]
    play = "--play" in sys.argv
    hold = float(arg("--hold", "45"))
    nshots = int(arg("--shots", "5"))

    s = raw()
    if not re.search(r"Kütüphanende|ARA", s):
        print("not on the search screen; aborting")
        return 1
    if chip and chip.upper() != "TÜMÜ":
        sel = [a for a in nodes(s) if (a.get("text") or "").strip().upper() == chip.upper()
               and a["_b"][1] < 300]
        if sel:
            b = sel[0]["_b"]
            tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            print("chip tapped:", chip)
    if letter:
        s = raw()
        sel = label_nodes(s, letter, 400)
        if sel:
            b = sel[0]["_b"]
            tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
            print("letter tapped:", letter)
    hdr = ""
    for _ in range(int(arg("--swipes","6"))):
        s = raw()
        h = [a.get("text") for a in nodes(s) if re.fullmatch(r"\d+ / \d+", a.get("text") or "")]
        hdr = h[0] if h else "?"
        found = [c for c, b in card_nodes(s) if want.lower() in c.lower()]
        if found:
            break
        subprocess.run([ADB, "-s", D, "shell", "input", "swipe", "900", "800", "900", "430",
                        "400"], capture_output=True, errors="replace")
        time.sleep(1.6)
    print("header:", hdr)
    s = raw()
    open(os.path.join(RUN, "dumps", TAG + "-grid.xml"), "w", encoding="utf-8").write(s)
    targets = [(c, b) for c, b in card_nodes(s) if want.lower() in c.lower()]
    if not targets:
        print("NOT FOUND. visible:", [c[:40] for c, b in card_nodes(s)])
        return 1
    c, b = targets[0]
    print("opening:", repr(c))
    tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, 3.0)
    s = raw()
    open(os.path.join(RUN, "dumps", TAG + "-detail.xml"), "w", encoding="utf-8").write(s)
    shot(TAG + "-detail")
    if play:
        # DPAD_DOWN to the play button row, then CENTER; A (29) also plays from the grid.
        key("29", 10.0)
        step = hold / max(1, nshots)
        for i in range(nshots):
            time.sleep(step)
            shot("%s-play%02d" % (TAG, i))
    return 0


sys.exit(main())
