#!/usr/bin/env python3
"""Print the result count the ARA field gives for each query line on stdin (one query per line).

Usage: python tools/tv-q.py < queries.txt
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")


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
            a["_b"] = [int(g) for g in m.groups()]
            out.append(a)
    return out


def field(s):
    for a in nodes(s):
        if a.get("class") == "android.widget.EditText":
            return a
    return None


def head(s):
    h = re.findall(r'text="(\d+ / \d+)"', s)
    return h[0] if h else "?"


def titles(s):
    out = []
    for a in nodes(s):
        cd = (a.get("content-desc") or "").strip()
        if cd and a["_b"][1] >= 380 and a["_b"][1] < 970 and a["_b"][2] - a["_b"][0] < 400:
            if cd not in out:
                out.append(cd)
    return out


def clear(a):
    b = a["_b"]
    subprocess.run([ADB, "-s", D, "shell", "input", "tap", str((b[0] + b[2]) // 2),
                    str((b[1] + b[3]) // 2)], capture_output=True, errors="replace")
    time.sleep(1.2)
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", "123"],
                   capture_output=True, errors="replace")
    time.sleep(0.2)
    for _ in range(40):
        subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", "67"],
                       capture_output=True, errors="replace")
        time.sleep(0.03)
    time.sleep(0.7)


RESET = os.environ.get("RESET", "1") == "1"

for line in sys.stdin:
    q = line.strip()
    if not q:
        continue
    s = raw()
    a = field(s)
    if not a:
        print("NO FIELD for %r" % q)
        break
    if RESET:
        for _ in range(3):
            s = raw()
            if head(s).startswith("3457"):
                break
            for x in nodes(s):
                if (x.get("text") or "").strip().upper().startswith("T") and x["_b"][1] < 300 \
                        and x["_b"][0] < 200:
                    b = x["_b"]
                    subprocess.run([ADB, "-s", D, "shell", "input", "tap",
                                    str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)],
                                   capture_output=True, errors="replace")
                    time.sleep(2.0)
                    break
        s = raw()
        print("  reset header=%s" % head(s))
    clear(a)
    subprocess.run([ADB, "-s", D, "shell", "input", "text", q.replace(" ", "%s")],
                   capture_output=True, errors="replace")
    time.sleep(2.6)
    s = raw()
    got = [x.get("text") for x in nodes(s) if x.get("class") == "android.widget.EditText"]
    print("%-28r field=%-28r header=%-12s %s" % (q, got[:1], head(s),
                                                 [t[:34] for t in titles(s)[:3]]))
