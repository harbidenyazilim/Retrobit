"""Compare idle-separated D-pad steps in Android gfxinfo framestats captures.

Reset gfxinfo on the foreground launcher before each run. Send one direction
every 250 ms, then save 'adb shell dumpsys gfxinfo PACKAGE framestats'.
Pass one or more files from the same build. Requires a single active window.
"""
import argparse
import csv
import math
import re
import statistics
from pathlib import Path


def read_steps(path, expected):
    text = path.read_text(encoding="utf-8-sig")
    sections = text.split("---PROFILEDATA---")[1::2]
    frames = []
    for section in sections:
        rows = csv.DictReader(section.strip().splitlines())
        frames.extend({k: int(v) for k, v in row.items() if k and v}
                      for row in rows if row["Flags"] == "0")
    summary = re.search(r"Total frames rendered: (\d+)\s+Janky frames: (\d+)", text)
    if summary is None:
        raise ValueError(f"{path}: incomplete gfxinfo summary")
    total, janky = map(int, summary.groups())
    if total != len(frames) or not total:
        raise ValueError(f"{path}: expected {total} frames, have {len(frames)}. Check reset and ring buffer.")
    steps = []
    previous = None
    for row in frames:
        start = row["IntendedVsync"]
        if previous is None or start - previous > 120_000_000:
            steps.append([])
        steps[-1].append(row)
        previous = start
    if len(steps) != expected:
        raise ValueError(f"{path}: expected {expected} steps, have {len(steps)}. Inspect input and background motion.")
    print(f"{path.name}: {janky}/{total} late")
    return steps, janky


def describe(label, values):
    values = sorted(x / 1_000_000 for x in values)
    p95 = values[math.ceil(.95 * len(values)) - 1]
    print(f"{label:42s} {statistics.median(values):7.2f} {p95:7.2f} {max(values):7.2f}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("captures", type=Path, nargs="+")
    parser.add_argument("--steps", type=int, default=20)
    args = parser.parse_args()
    steps, late = [], 0
    for path in args.captures:
        group, missed = read_steps(path, args.steps)
        steps.extend(group)
        late += missed
    total = sum(map(len, steps))
    print(f"{late}/{total} late ({late/total:.2%}), {late/len(steps):.3f} late frames per key")
    print(f"{'First frame of each step (ms)':42s}     p50     p95     max")
    for start, end in [
        ("IntendedVsync", "AnimationStart"),
        ("AnimationStart", "PerformTraversalsStart"),
        ("PerformTraversalsStart", "SyncQueued"),
        ("SyncQueued", "FrameCompleted"),
        ("IntendedVsync", "FrameCompleted"),
    ]:
        describe(f"{start} to {end}", (s[0][end] - s[0][start] for s in steps))
    # Completion is not scan-out time or physical controller latency.
    describe("First vsync to last completion", (
        max(r["FrameCompleted"] for r in s) - s[0]["IntendedVsync"] for s in steps
    ))


if __name__ == "__main__":
    main()
