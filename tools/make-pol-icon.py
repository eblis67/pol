#!/usr/bin/env python3
"""Renders the Pol iOS app icon (1024x1024 PNG, opaque) — the same arch-bridge
motif as the Android vectors (ic_launcher_fg.xml / ic_pol.xml): an arch ring
with three hangers over a deck, brand green on the dark launcher gradient.

Usage: python3 tools/make-pol-icon.py [output.png]
Default output: ios/Pol/Resources/Assets.xcassets/AppIcon.appiconset/icon-1024.png
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

S = 1024
# 100-unit glyph geometry -> pixels: x' = x*7.6 + 132, y' = y*7.6 + 52
# (glyph bounding box 0..100 x 32..89 units, centred on the canvas).
def X(u): return u * 7.6 + 132
def Y(u): return u * 7.6 + 52

def vgrad(size, top, bottom):
    img = Image.new("RGB", (1, size))
    for y in range(size):
        t = y / (size - 1)
        img.putpixel((0, y), tuple(round(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    return img.resize((size, size))

def main():
    root = Path(__file__).resolve().parent.parent
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else \
        root / "ios/Pol/Resources/Assets.xcassets/AppIcon.appiconset/icon-1024.png"

    # Glyph mask (white on black).
    mask = Image.new("L", (S, S), 0)
    d = ImageDraw.Draw(mask)
    # Arch ring: outer dome minus inner dome (ellipses centred on the spring line y=80).
    d.pieslice([X(8), Y(32), X(92), Y(128)], 180, 360, fill=255)
    d.pieslice([X(21), Y(45), X(79), Y(115)], 180, 360, fill=0)
    # Hangers: arch underside at x=35/65 is y=50, at x=50 it is y=45.
    for x0, x1, ytop in ((33, 37, 50), (48, 52, 45), (63, 67, 50)):
        d.rectangle([X(x0), Y(ytop), X(x1), Y(80)], fill=255)
    # Deck.
    d.rectangle([X(0), Y(80), X(100), Y(89)], fill=255)

    bg = vgrad(S, (0x33, 0x33, 0x36), (0x12, 0x12, 0x14))
    green = vgrad(S, (0x5C, 0xF5, 0x66), (0x21, 0xC2, 0x3D))
    bg.paste(green, (0, 0), mask)
    bg.save(out)
    print(f"wrote {out} ({out.stat().st_size} bytes)")

if __name__ == "__main__":
    main()
