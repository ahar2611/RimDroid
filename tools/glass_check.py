#!/usr/bin/env python3
"""Checks that every launcher glass shows exactly the part of the background under it.

Run the app (a debuggable build) with the check on:
    adb shell run-as com.rimdroid.mobile sh -c 'echo 0 > files/glass-check'
    (a number in the file shifts every glass by that many pixels: use 6 once to see the check fail)
Restart the app, open a page, then:
    adb exec-out screencap -p > shot.png
    adb logcat -d -s GlassCheck > rects.txt
    python3 tools/glass_check.py shot.png rects.txt
In check mode a glass draws its blur as a difference against the same blur laid flat behind the
page, so a glass in the right place is black apart from its own text and icons. A glass in the
wrong place shows the background's shapes. Turn the check off with: run-as ... rm files/glass-check

Exit status 0 when every glass on the screenshot passes.
"""
import re
import sys

from PIL import Image

# Share of a glass's pixels that may be lit without counting as the background showing through:
# its own text, icons and their soft edges. A glass 6 px off scores several times this.
LIMIT = 0.06
# A pixel counts as background showing through at this brightness or above, below text-bright.
LOW, HIGH = 14, 200


def rects(log_text, w, h):
    """Where each glass is now: the last place logged for it (one line per move), unless it went."""
    seen = {}
    for line in log_text.splitlines():
        g = re.search(r"gone (#[0-9a-f]+)", line)
        if g:
            seen.pop(g.group(1), None)
            continue
        m = re.search(r"rect (\w+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) r(\d+) (#[0-9a-f]+) (\S+)", line)
        if not m:
            continue
        kind, l, t, r, b, rad, gid, cls = m.groups()
        seen[gid] = (kind, int(l), int(t), int(r), int(b), int(rad), cls)
    out = []
    for kind, l, t, r, b, rad, cls in seen.values():
        box = (max(0, l), max(0, t), min(w, r), min(h, b))
        if box[2] - box[0] >= 8 and box[3] - box[1] >= 8:
            out.append((kind, cls, box, rad))
    return out


def score(img, box, rad, cover):
    """Share of lit pixels inside the glass, away from its rounded corners and edges, counting only
    pixels no other glass overlaps (glass on glass shows the lower glass, not the background)."""
    l, t, r, b = box
    inset = min(rad, (r - l) // 2, (b - t) // 2) // 2 + 3
    px = img.load()
    lit = total = 0
    for y in range(t + inset, b - inset, 2):
        for x in range(l + inset, r - inset, 2):
            if cover[y][x] != 1:
                continue
            total += 1
            if LOW <= max(px[x, y]) < HIGH:
                lit += 1
    return (lit / total if total else 0.0), total


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    img = Image.open(sys.argv[1]).convert("RGB")
    with open(sys.argv[2], encoding="utf-8", errors="replace") as f:
        found = rects(f.read(), img.width, img.height)
    cover = [[0] * img.width for _ in range(img.height)]
    for _, _, (l, t, r, b), _ in found:
        for y in range(t, b):
            row = cover[y]
            for x in range(l, r):
                row[x] += 1
    bad = checked = 0
    for kind, cls, box, rad in sorted(found, key=lambda x: (x[2][1], x[2][0])):
        if kind != "same":
            print(f"skip  {kind:6} {cls} {box}")
            continue
        s, n = score(img, box, rad, cover)
        if n < 40:
            continue
        checked += 1
        ok = s <= LIMIT
        bad += not ok
        print(f"{'ok  ' if ok else 'FAIL'}  {s:5.3f}  {cls} {box}")
    print(f"{checked} glass checked, {bad} off")
    return 1 if bad or not checked else 0


if __name__ == "__main__":
    sys.exit(main())
