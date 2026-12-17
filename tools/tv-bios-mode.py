#!/usr/bin/env python3
"""Set the Neo Geo BIOS mode chip in Settings > Oynatıcı and print the rows around it.

Coordinates are resolved from a fresh dump: the tab row moved between builds, and the chip row sits
mid-list in a 62-row pane, so the script scrolls to the top first and then walks down. `selected` is not
populated for these chips, so visual confirmation comes from the screenshot written next to the dump.
Usage: python tools/tv-bios-mode.py <Otomatik|AES (Ev Konsolu)|MVS (Arcade)|UniBIOS>
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")
PKG = os.environ.get("PKG", "com.retrobit.testapp")
RUN = os.environ.get("RUN", "build-logs/mibox-1256")
CHIPS = ("Otomatik", "AES (Ev Konsolu)", "MVS (Arcade)", "UniBIOS")


def out(*a):
    r = subprocess.run([ADB, "-s", D] + list(a), capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def rows():
    for _ in range(3):
        out("shell", "uiautomator", "dump", "/sdcard/x.xml")
        s = out("exec-out", "cat", "/sdcard/x.xml")
        if len(s) > 500:
            break
        time.sleep(1.0)
    res = []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", "") or "")
        label = (a.get("text") or a.get("content-desc") or "").strip()
        if m and label:
            res.append((label, [int(g) for g in m.groups()], a.get("selected")))
    return res


def tap(b, wait=2.5):
    out("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(wait)


def main():
    want = sys.argv[1] if len(sys.argv) > 1 else "Otomatik"
    out("shell", "am", "start", "--activity-clear-top", "-n", PKG + "/com.retrobit.app.MainActivity")
    time.sleep(6)

    # --activity-clear-top does not leave the search screen, and BACK from home backgrounds the app.
    for _ in range(6):
        r = rows()
        if any(t == "RETROBIT" for t, _, _ in r):
            break
        out("shell", "input", "keyevent", "4")
        time.sleep(2.0)

    r = rows()
    ayarlar = [x for x in r if (x[0] == "Ayarlar" or x[0] == "Settings")]
    if not ayarlar:
        print("Ayarlar entry missing; labels:", [t for t, _, _ in r][:8])
        return 1
    tap(ayarlar[0][1], 4)

    r = rows()
    tab = [x for x in r if x[0].startswith("Oynat")]
    if not tab:
        print("Oynatici tab missing; labels:", [t for t, _, _ in r][:12])
        return 1
    print("tab:", tab[0][0], tab[0][1])
    tap(tab[0][1], 4)

    for _ in range(12):
        out("shell", "input", "swipe", "960", "300", "960", "950", "300")
        time.sleep(0.6)
    for _ in range(20):
        r = rows()
        band = [x for x in r if x[0] in CHIPS]
        # Two "Otomatik" chips exist on this pane (default view filter above, BIOS mode below), so the
        # BIOS band is anchored to its own heading instead of matching a chip label alone.
        head = [x for x in r if x[0].startswith("Neo Geo BIOS")]
        if len(band) >= 2 and head:
            hy = head[0][1][3]
            band = [x for x in band if x[1][1] > hy]
        if len(band) >= 2:
            print("row:", [(t, b, sel) for t, b, sel in band])
            hit = [x for x in band if x[0] == want]
            if not hit:
                print("chip not present:", [x[0] for x in band])
                return 1
            tap(hit[0][1], 2.5)
            time.sleep(2.0)
            r = subprocess.run([ADB, "-s", D, "exec-out", "screencap", "-p"], capture_output=True)
            name = os.path.join(RUN, "shots", "bios-chip-" + want.split(" ")[0] + ".png")
            with open(name, "wb") as f:
                f.write(r.stdout)
            after = [x for x in rows() if x[0] in CHIPS]
            print("after tap:", [(t, sel) for t, b, sel in after])
            print("confirm visually:", name)
            return 0
        out("shell", "input", "swipe", "960", "900", "960", "430", "300")
        time.sleep(0.9)
    print("BIOS-mode chip row never found")
    return 1


sys.exit(main())
