#!/usr/bin/env python3
"""Walk the search letter row with DPAD and record the result-count header for each letter.

Assumes the search screen is open, the console chip is already applied, and focus sits on the first
row of result cards. Sends UP twice to reach the letter row, then LEFT to the leftmost letter and
RIGHT across the row, pressing CENTER on each so the header "N / TOTAL" reflects that letter only.
Usage: python tools/tv-letter-counts.py <out.tsv> [--max 30]
"""
import os
import re
import subprocess
import sys
import time

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")
D = os.environ.get("SERIAL", "192.168.1.128:41505")


def dump():
    subprocess.run([ADB, "-s", D, "shell", "uiautomator", "dump", "/sdcard/l.xml"],
                   capture_output=True, errors="replace")
    r = subprocess.run([ADB, "-s", D, "exec-out", "cat", "/sdcard/l.xml"],
                       capture_output=True, errors="replace")
    return r.stdout if isinstance(r.stdout, str) else r.stdout.decode("utf-8", "replace")


def attrs(tag):
    return dict(re.findall(r'(\w[\w-]*)="([^"]*)"', tag))


def xy(a):
    m = re.match(r"\[(\d+),(\d+)\]", a.get("bounds", ""))
    return (int(m.group(1)), int(m.group(2))) if m else (-1, -1)


def state(s):
    header = ""
    letters, cards = [], []
    for tag in re.findall(r"<node[^>]*?>", s):
        a = attrs(tag)
        t = (a.get("text") or "").strip()
        if not t:
            continue
        x, y = xy(a)
        if 100 < y < 170 and "/" in t:
            header = t
        elif 300 < y < 380 and len(t) <= 2:
            letters.append((x, t))
        elif 400 < y < 500:
            cards.append((x, t))
    return header, [t for _, t in sorted(letters)], [t for _, t in sorted(cards)][:2]


def key(k, wait=0.5):
    subprocess.run([ADB, "-s", D, "shell", "input", "keyevent", k],
                   capture_output=True, errors="replace")
    time.sleep(wait)


def main():
    out = sys.argv[1]
    mx = int(sys.argv[sys.argv.index("--max") + 1]) if "--max" in sys.argv else 30
    key("19")
    key("19")
    for _ in range(26):
        key("21", 0.22)
    s0 = dump()
    letter_xs = sorted(x for tag in re.findall(r"<node[^>]*?>", s0)
                       for a in [attrs(tag)]
                       for t in [(a.get("text") or "").strip()]
                       for x, y in [xy(a)]
                       if len(t) <= 2 and 300 < y < 380)
    target = min(letter_xs) if letter_xs else 0
    for _ in range(30):
        s = dump()
        xs = sorted(x for tag in re.findall(r"<node[^>]*?>", s)
                    for a in [attrs(tag)]
                    for t in [(a.get("text") or "").strip()]
                    for x, y in [xy(a)]
                    if len(t) <= 2 and 300 < y < 380 and a.get("focused") == "true")
        if xs and xs[0] <= target + 10:
            break
        key("21", 0.22)
    rows = []
    for i in range(mx):
        s = dump()
        header, letters, cards = state(s)
        key("23", 0.55)
        s2 = dump()
        h2, l2, c2 = state(s2)
        cur = ""
        for tag in re.findall(r"<node[^>]*?>", s2):
            a = attrs(tag)
            x, y = xy(a)
            if a.get("focused") == "true" and 290 < y < 400:
                cur = (a.get("text") or "").strip()
        rows.append((cur or "?", h2, " | ".join(c2)))
        print("letter %-3s count %-12s first=%s" % (cur or "?", h2, " | ".join(c2)))
        key("22", 0.4)
        if dump_count_letters(s2) == 0:
            break
        if i > 0 and rows[-1][0] == rows[-2][0]:
            print("letter did not advance, stopping")
            break
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        for a, b, c in rows:
            f.write("%s\t%s\t%s\n" % (a, b, c))
    print("wrote %s (%d letters)" % (out, len(rows)))


def dump_count_letters(s):
    return len([1 for tag in re.findall(r"<node[^>]*?>", s)
                if len((attrs(tag).get("text") or "").strip()) == 1
                and 300 < xy(attrs(tag))[1] < 380])


main()
