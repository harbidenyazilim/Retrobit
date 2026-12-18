"""Merge profman dumps from a launcher exercise, excluding unstable synthetic names.

Capture each QA device after exercising startup and D-pad navigation:
adb shell cmd package dump-profiles --dump-classes-and-methods com.retrobit.test.phonepadtouchqa
adb exec-out cat /data/misc/profman/com.retrobit.test.phonepadtouchqa-primary.prof.txt > build-logs/device-art.txt
python tools/launcher-profile.py build-logs/device-art.txt [more dumps ...]
"""
import argparse
from collections import defaultdict
from pathlib import Path
import re


def profile(paths):
    flags = defaultdict(set)
    for path in paths:
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            match = re.fullmatch(r"([HSP]*)(Lcom/retrobit/app/.+)", line)
            if not match:
                continue
            attrs, rule = match.groups()
            if re.search(r"\$\$|\$\d|\$lambda|\$r8\$|BuildConfig|/R[;$]|/test/|\+|\s", rule):
                continue
            if "->" in rule and "H" not in attrs and "S" not in attrs:
                continue
            flags[rule].update(attrs)
    return ["".join(c for c in "HSP" if c in attrs) + rule for rule, attrs in sorted(flags.items())]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dumps", nargs="+", type=Path)
    parser.add_argument("--out", type=Path, default=Path("app/src/main/baseline-prof.txt"))
    args = parser.parse_args()
    rules = profile(args.dumps)
    if not rules:
        parser.error("No Retrobit rules found, leaving profile unchanged")
    args.out.write_bytes(("\n".join(rules) + "\n").encode("utf-8"))
    print(f"{len(rules)} rules")
