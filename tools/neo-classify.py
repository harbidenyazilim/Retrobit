#!/usr/bin/env python3
"""Replicate NeoGeoZipConverter.classifyEntry/isPlayable over real Neo Geo ZIPs.

For each set it reports which chips the converter sees, which files it silently drops, and
whether the set passes isPlayable (p && m && c>=2 && c%2==0). Sets that pass but drop files are
the "boots with missing/garbled sprites" class; sets that fail never enter the library.
Usage: python tools/neo-classify.py <dir-with-neogeo-zips> [--report out.tsv]
"""
import re
import sys
import zipfile
import collections
import os

STEM = re.compile(r"(?:^|[-_.\s])([psmvc])(\d{1,2})(?:[a-z]?)(?:\.[^.]+)?$")
EXT = re.compile(r"\.([psmvc])(\d{1,2})$")
BAD_EXT = {"ngp", "ngc", "npc", "neo", "nes", "sfc", "smc", "gba", "gb", "gbc", "n64", "z64",
           "v64", "md", "sms", "gg", "txt", "nfo", "xml", "png", "jpg"}
OK_EXT = {"rom", "bin", "sp1", "ep1", "ep2", "ep3", "ep4", "sfix", "lo", ""}
FOUR_M = 4 * 1024 * 1024


def classify(name):
    base = name.replace("\\", "/").split("/")[-1].lower()
    if not base or base.endswith("/"):
        return None
    ext = base.rsplit(".", 1)[1] if "." in base else ""
    if ext in BAD_EXT:
        return None
    m = EXT.search(base)
    if m:
        return (m.group(1), int(m.group(2)), m.string)
    if ext not in OK_EXT:
        return None
    m = STEM.search(base)
    if m:
        return (m.group(1), int(m.group(2)), m.string)
    return None


def analyse(path):
    with zipfile.ZipFile(path) as z:
        infos = [i for i in z.infolist() if not i.is_dir()]
        kinds = collections.defaultdict(list)
        dropped = []
        for i in infos:
            c = classify(i.filename)
            if c is None:
                dropped.append((i.filename, i.file_size))
            else:
                kinds[c[0]].append((c[1], i.filename, i.file_size))
    for k in kinds:
        kinds[k].sort(key=lambda t: (t[0], t[1].lower()))
    c = kinds.get("c", [])
    playable = bool(kinds.get("p")) and bool(kinds.get("m")) and len(c) >= 2 and len(c) % 2 == 0
    return playable, kinds, dropped, infos


def main():
    root = sys.argv[1]
    zips = sorted(f for f in os.listdir(root) if f.lower().endswith(".zip"))
    rep = None
    if "--report" in sys.argv:
        rep = open(sys.argv[sys.argv.index("--report") + 1], "w", encoding="utf-8", newline="\n")
        rep.write("file\tp0\ts1\tm1\tv1\tc\tdropped\tc_indices\tc_sizes\tfirst_dropped\n")
    stats = collections.Counter()
    partial = []
    for f in zips:
        try:
            playable, kinds, dropped, infos = analyse(os.path.join(root, f))
        except Exception as e:
            stats["unreadable"] += 1
            continue
        c = kinds.get("c", [])
        p = kinds.get("p", [])
        m = kinds.get("m", [])
        v = kinds.get("v", [])
        if not playable:
            stats["skipped"] += 1
            reason = []
            if not p:
                reason.append("no-P")
            if not m:
                reason.append("no-M")
            if len(c) < 2:
                reason.append("C<2")
            elif len(c) % 2:
                reason.append("odd-C")
            stats["reason:" + "+".join(reason)] += 1
        else:
            stats["playable"] += 1
            real_dropped = [d for d in dropped if d[1] > 512 and d[0].lower().rsplit(".", 1)[-1]
                            not in BAD_EXT]
            if real_dropped and (len(p) <= 1 or len(c) <= 2):
                partial.append((f, len(p), len(c), real_dropped[:3]))
        if rep:
            rep.write("%s\t%d\t%d\t%d\t%d\t%d\t%d\t%s\t%s\t%s\n" % (
                f, len(p), len(kinds.get("s", [])), len(m), len(v), len(c), len(dropped),
                ",".join(str(x[0]) for x in c), ",".join(str(x[2]) for x in c),
                "|".join(d[0] for d in dropped[:3])))
    print("zips=%d playable=%d skipped=%d unreadable=%d" % (
        len(zips), stats["playable"], stats["skipped"], stats["unreadable"]))
    for k, n in sorted(stats.items()):
        if k.startswith("reason:"):
            print("  skip reason %-18s %d" % (k[7:], n))
    if partial:
        print("\nsets that pass isPlayable but drop >512B files (sprite-corruption candidates): %d"
              % len(partial))
        for f, np_, nc, d in partial[:15]:
            print("  %-46s P=%d C=%d dropped=%s" % (f, np_, nc, ", ".join(x[0] for x in d)))
    if rep:
        rep.close()
        print("\nreport written")


main()
