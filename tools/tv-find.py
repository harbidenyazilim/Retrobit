#!/usr/bin/env python3
"""Search by text in the ARA field, then tap the first matching card and screenshot gameplay.

The console chip + letter grid needs many swipes to reach a title; the search field is one tap and one
`input text`. Returns to MainActivity first so the search screen is in a known state. Usage:
  python tools/tv-find.py "<query>" <tag> [--play] [--hold 30] [--shots 3] [--match 1]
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


def geo(s):
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
        if m:
            a["_b"] = [int(g) for g in m.groups()]
            out.append(a)
    return out


def header(s):
    h = re.findall(r'text="(\d+ / \d+)"', s)
    return h[0] if h else "?"


def tap(a, wait=2.4):
    b = a["_b"]
    subprocess.run([ADB, "-s", D, "shell", "input", "tap", str((b[0] + b[2]) // 2),
                    str((b[1] + b[3]) // 2)], capture_output=True, errors="replace")
    time.sleep(wait)


def shot(name):
    r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"], capture_output=True)
    with open(os.path.join(RUN, "shots", name + ".png"), "wb") as f:
        f.write(r.stdout)


def cards(s):
    return [(a.get("content-desc") or "", a) for a in geo(s)
            if a["_b"][1] >= 380 and a["_b"][1] < 970 and (a.get("content-desc") or "").strip()
            and a["_b"][2] - a["_b"][0] < 400]


def main():
    q, tag = sys.argv[1], sys.argv[2]
    play = "--play" in sys.argv
    hold = float(arg("--hold", "30"))
    nshots = int(arg("--shots", "3"))
    idx = int(arg("--match", "1"))

    subprocess.run([ADB, "-s", D, "shell", "am", "start", "--activity-clear-top",
                    "-n", PKG + "/com.retrobit.app.MainActivity"],
                   capture_output=True, errors="replace")
    time.sleep(6)
    s = raw()
    field = [a for a in geo(s) if a.get("class") == "android.widget.EditText"]
    if not field:
        print("no EditText on screen; header=%s nodes=%d" % (header(s), len(geo(s))))
        return 1
    tap(field[0], 2.0)
    for attempt in range(4):
        subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", "123"],
                       capture_output=True, errors="replace")
        time.sleep(0.3)
        for _ in range(40):
            subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", "67"],
                           capture_output=True, errors="replace")
            time.sleep(0.03)
        time.sleep(0.8)
        cur = [a.get("text") for a in geo(raw())
               if a.get("class") == "android.widget.EditText"]
        print("clear attempt %d -> %r" % (attempt, cur[:1]))
        if cur and not cur[0].strip():
            break
        tap(field[0], 1.2)
    subprocess.run([ADB, "-s", D, "shell", "input", "text", q.replace(" ", "%s")],
                   capture_output=True, errors="replace")
    time.sleep(3.0)
    s = raw()
    open(os.path.join(RUN, "dumps", tag + "-q.xml"), "w", encoding="utf-8").write(s)
    print("header:", header(s), "| field:",
          [a.get("text") for a in geo(s) if a.get("class") == "android.widget.EditText"][:1])
    hits = [(cd, a) for cd, a in cards(s) if q.lower().split()[0] in cd.lower()]
    print("hits:", [cd[:46] for cd, _ in hits][:8])
    if len(hits) < idx:
        print("NOT FOUND")
        return 1
    cd, a = hits[idx - 1]
    print("card:", repr(cd[:70]))
    tap(a, 5.0)
    if not play:
        shot(tag + "-card")
        return 0
    step = hold / max(1, nshots)
    for i in range(nshots):
        time.sleep(step)
        shot("%s-p%d" % (tag, i))
    return 0


sys.exit(main())
