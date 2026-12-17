#!/usr/bin/env python3
"""Measure the rendered game area in player screenshots: non-black bbox + all-black column/row bands.

Usage: python tools/shot-geom.py shots/a.png shots/b.png ...
"""
import sys

from PIL import Image

for p in sys.argv[1:]:
    im = Image.open(p).convert("L")
    w, h = im.size
    px = im.load()
    cols = []
    for x in range(0, w, 4):
        black = all(px[x, y] <= 12 for y in range(0, h, 6))
        cols.append(black)
    rows = []
    for y in range(0, h, 4):
        black = all(px[x, y] <= 12 for x in range(0, w, 6))
        rows.append(black)
    nb = [i * 4 for i, b in enumerate(cols) if not b]
    nbr = [i * 4 for i, b in enumerate(rows) if not b]
    if not nb or not nbr:
        print("%-34s %dx%d ALL BLACK" % (p.split("/")[-1], w, h))
        continue
    x0, x1 = nb[0], nb[-1] + 4
    y0, y1 = nbr[0], nbr[-1] + 4
    bw, bh = x1 - x0, y1 - y0
    print("%-34s %dx%d content=%dx%d at(%d,%d) aspect=%.3f  black_cols=%.0f%% black_rows=%.0f%%"
          % (p.split("/")[-1], w, h, bw, bh, x0, y0, bw / bh,
             100.0 * cols.count(True) / len(cols), 100.0 * rows.count(True) / len(rows)))
