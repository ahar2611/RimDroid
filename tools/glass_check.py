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
    """The last place logged for each glass (the log has one line per move), on this screen."""
    seen = {}
    for line in log_text.splitlines():
        m = re.search(r"rect (\w+) (-?\d+) (-?\d+) (-?\d+) (-?\d+) r(\d+) (\S+)", line)
        if not m:
            continue
        kind, l, t, r, b, rad, cls = m.groups()
        l, t, r, b, rad = int(l), int(t), int(r), int(b), int(rad)
        seen[(l, t, r, b)] = (kind, rad, cls)
    out = []
    for (l, t, r, b), (kind, rad, cls) in seen.items():
        inset = min(rad, (r - l) // 2, (b - t) // 2) // 2 + 3
        box = (max(0, l + inset), max(0, t + inset), min(w, r - inset), min(h, b - inset))
        if box[2] - box[0] >= 8 and box[3] - box[1] >= 8:
            out.append((kind, cls, box))
    return out


def score(img, box):
    region = img.crop(box)
    px = list(region.getdata())
    lit = sum(1 for p in px if LOW <= max(p) < HIGH)
    return lit / max(1, len(px))


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    img = Image.open(sys.argv[1]).convert("RGB")
    with open(sys.argv[2], encoding="utf-8", errors="replace") as f:
        found = rects(f.read(), img.width, img.height)
    bad = checked = 0
    for kind, cls, box in sorted(found, key=lambda x: (x[2][1], x[2][0])):
        if kind != "same":
            print(f"skip  {kind:6} {cls} {box}")
            continue
        # Only glass actually on this screenshot: a page scrolled away logs places now hidden.
        if box[1] >= img.height or box[3] <= 0:
            continue
        checked += 1
        s = score(img, box)
        ok = s <= LIMIT
        bad += not ok
        print(f"{'ok  ' if ok else 'FAIL'}  {s:5.3f}  {cls} {box}")
    print(f"{checked} glass checked, {bad} off")
    return 1 if bad or not checked else 0


if __name__ == "__main__":
    sys.exit(main())
