"""Vsync-gap view of `dumpsys gfxinfo framestats` for com.retrobit.app.test.

Usage: python tools/frame-pacing.py <adb-serial> <label>
Reset first with `adb -s <serial> shell dumpsys gfxinfo com.retrobit.app.test reset`.
"Janky %" is misleading on a pipelined GPU; read the vsync-gap histogram instead
(16 = one 60 Hz frame, 33 = dropped to 30 fps) and the per-phase timings.
"""
import os, re, subprocess, sys

ADB = os.environ.get("ADB", "C:/Users/HaciMari/.retrobit-toolchain/sdk/platform-tools/adb.exe")

serial, label = sys.argv[1], sys.argv[2]

raw = subprocess.run([ADB, "-s", serial, "shell", "dumpsys", "gfxinfo", "com.retrobit.app.test", "framestats"],
                    capture_output=True, text=True).stdout
m = re.search(r"---PROFILEDATA---\r?\n(.*?)---PROFILEDATA---", raw, re.S)
if not m:
    print("no profile data"); sys.exit(0)
rows = []
for line in m.group(1).splitlines()[1:]:
    p = [x for x in line.strip().split(",") if x]
    if len(p) < 21:
        continue
    try:
        v = [int(x) for x in p]
    except ValueError:
        continue
    if v[0] != 0:
        continue
    rows.append(v)
if not rows:
    print(f"{label}: no rendered frames (idle = 0)"); sys.exit(0)

def ms(a, b):
    return [round((r[b] - r[a]) / 1e6, 1) for r in rows]

total = ms(2, 16)   # IntendedVsync -> FrameCompleted
anim = ms(6, 7)     # AnimationStart -> PerformTraversalsStart (compose+layout)
record = ms(7, 8)   # PerformTraversalsStart -> DrawStart
gpu = ms(14, 16)    # IssueDrawCommandsStart -> FrameCompleted

def pct(xs, q):
    s = sorted(xs)
    return s[min(len(s) - 1, int(q * len(s)))]

iv = [(rows[k + 1][2] - rows[k][2]) / 1e6 for k in range(len(rows) - 1)]
pace = {16: 0, 33: 0, 50: 0, 66: 0, 100: 0, 200: 0}
for d in iv:
    if d < 25: pace[16] += 1
    elif d < 45: pace[33] += 1
    elif d < 58: pace[50] += 1
    elif d < 83: pace[66] += 1
    elif d < 150: pace[100] += 1
    else: pace[200] += 1
first = sorted((d, i) for i, d in enumerate(iv))
print(f"{label}: {len(rows)} frames, total p50 {pct(total,.5)} p90 {pct(total,.9)} ms | "
      f"compose p50 {pct(anim,.5)} p90 {pct(anim,.9)} | record p50 {pct(record,.5)} | gpu p50 {pct(gpu,.5)}")
print(f"   vsync gaps: {pace}  largest: {[round(d,1) for d,_ in first[-5:][::-1]]}")
for d, k in first[::-1]:
    if d < 40: continue
    tail = [(round(total[i],1), round(anim[i],1), round(record[i],1), round(gpu[i],1))
            for i in range(k + 1, min(k + 4, len(rows)))]
    print(f"   after {d:.0f}ms gap, frames (total,compose,record,gpu): {tail}")
