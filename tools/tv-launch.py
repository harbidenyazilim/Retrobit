#!/usr/bin/env python3
"""Search for a title by exact card name and launch it, or report what the launch did.

`adb shell input text` drops and reorders characters on this box when the whole phrase is sent at once
("metal slug 4" arrived as "metal sg 4l"), so the query is typed one key at a time. `--activity-clear-top`
does not leave the search screen either, so navigation uses KEYCODE_BACK.
Usage: python tools/tv-launch.py "<query>" "<exact content-desc>" <tag> [--hold 20] [--shots 2]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")


def arg(name, default=None):
    return sys.argv[sys.argv.index(name) + 1] if name in sys.argv else default


def sh(*a):
    r = subprocess.run([ADB, "-s", D] + list(a), capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def raw():
    for _ in range(3):
        sh("shell", "uiautomator", "dump", "/sdcard/x.xml")
        s = sh("exec-out", "cat", "/sdcard/x.xml")
        if len(s) > 500:
            return s
        time.sleep(1.0)
    return s


def nodes(s):
    out = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", "") or "")
        if m:
            out.append(((a.get("text") or "").strip(), (a.get("content-desc") or "").strip(),
                        [int(g) for g in m.groups()], (a.get("class") or "")))
    return out


def tapxy(b, wait=2.5):
    sh("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(wait)


def shot(name):
    r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"], capture_output=True)
    with open(os.path.join(RUN, "shots", name + ".png"), "wb") as f:
        f.write(r.stdout)


def home(s):
    return any(t == "RETROBIT" for t, _, _, _ in nodes(s))


def search(s):
    # Leaving RetroPlayerActivity returns to the search screen, which is already a usable start state.
    lab = [(t or cd) for t, cd, _, _ in nodes(s)]
    return "Geri" in lab and any(l.upper() == "ARA" for l in lab)


def to_home():
    # Backing out of the home screen backgrounds the app, so only press BACK while something is on top.
    s = raw()
    for _ in range(6):
        if home(s) or search(s):
            return s
        sh("shell", "input", "keyevent", "4")
        time.sleep(2.0)
        s = raw()
    if not (home(s) or search(s)):
        sh("shell", "am", "start", "--activity-clear-top", "-n",
           "com.retrobit.testapp/com.retrobit.app.MainActivity")
        time.sleep(6)
        s = raw()
    return s


def main():
    q, want, tag = sys.argv[1], sys.argv[2], sys.argv[3]
    hold = float(arg("--hold", "20"))
    nshots = int(arg("--shots", "2"))

    s = to_home()
    # The top-nav icons expose only content-desc, so text alone never matches "Ara".
    ara = [n for n in nodes(s) if (n[0] or n[1]) == "Ara"]
    on_search = search(s)
    if ara:
        tapxy(ara[0][2], 3.5)
    elif not on_search:
        print("Ara not found; labels:", [(t or cd) for t, cd, _, _ in nodes(s)][:8])
        return 1

    s = raw()
    field = [n for n in nodes(s) if n[3] == "android.widget.EditText"]
    field = field[0] if field else None
    if field:
        tapxy(field[2], 1.5)
    sh("shell", "input", "keyevent", "123")
    for _ in range(60):
        sh("shell", "input", "keyevent", "67")
        time.sleep(0.03)
    time.sleep(0.8)
    for ch in q:
        sh("shell", "input", "text", "%s" if ch == " " else ch)
        time.sleep(0.2)
    time.sleep(3.0)

    s = raw()
    with open(os.path.join(RUN, "dumps", tag + "-q.xml"), "w", encoding="utf-8") as f:
        f.write(s)
    cur = [t for t, _, _, _ in nodes(s) if t and t[0].islower() and q.split()[0][:5] in t.lower()]
    hits = [n for n in nodes(s) if n[1] == want and n[2][1] > 380]
    print("field:", cur[:1], "| header:", re.findall(r'text="(\d+ / \d+)"', s)[:1])
    print("hits:", [n[1] for n in hits][:6])
    if not hits:
        print("NOT FOUND")
        return 1
    tapxy(hits[0][2], 8.0)

    top = sh("shell", "dumpsys", "activity", "activities").split("topResumedActivity=")[-1]
    print("activity:", top.split("\n")[0].strip()[:95])
    step = hold / max(1, nshots)
    for i in range(nshots):
        time.sleep(step)
        shot("%s-p%d" % (tag, i))
    s = raw()
    with open(os.path.join(RUN, "dumps", tag + "-after.xml"), "w", encoding="utf-8") as f:
        f.write(s)
    print("labels:", [t for t, _, _, _ in nodes(s) if t][:10])
    return 0


sys.exit(main())
