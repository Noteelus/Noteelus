#!/usr/bin/env python3
"""Makes the Mac's icon and the pictures drawn from it, on the Mac.

    python3 tools/installer/make_icns.py

From branding/icon-square.svg (the full-bleed drawing):
- composeApp/icons/noteelus.icns, the square shrunk into Apple's 1024 grid (824 wide, corners of
  185) on a transparent ground, as branding/icon-macos.svg draws it;
- composeApp/src/desktopMain/resources/noteelus-icon.png, the full square at 256 (the .ico's
  picture, no margin), for the window on Windows and Linux;
- iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png, the full square;
- tools/installer/mac-installer-background.png, the icon the Mac's installer shows in its window.
qlmanage draws an SVG on a white ground, never a transparent one: the rounded square is cut here.
Uses qlmanage, sips and iconutil, which macOS ships. tools/installer/make_ico.py makes the .ico.
"""
import math
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_ico import ROOT, read_png  # noqa: E402

GRID, SIDE, MARGIN, RADIUS = 1024, 824, 100, 185


def write_png(path, width, height, rows):
    """An 8-bit RGBA PNG from rows of (r, g, b, a) bytes."""
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def coverage(x, y):
    """How much of the pixel is inside the rounded square, from 0 to 1."""
    cx = RADIUS if x < RADIUS else SIDE - RADIUS if x >= SIDE - RADIUS else None
    cy = RADIUS if y < RADIUS else SIDE - RADIUS if y >= SIDE - RADIUS else None
    if cx is None or cy is None:
        return 1.0
    return min(1.0, max(0.0, RADIUS + 0.5 - math.hypot(x + 0.5 - cx, y + 0.5 - cy)))


def main():
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["qlmanage", "-t", "-s", str(GRID), "-o", tmp, os.path.join(ROOT, "branding", "icon-square.svg")],
                       check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        square = os.path.join(tmp, "icon-square.svg.png")
        small = os.path.join(tmp, "small.png")
        subprocess.run(["sips", "-z", str(SIDE), str(SIDE), square, "--out", small], check=True, stdout=subprocess.DEVNULL)
        width, height, rows = read_png(small)
        assert (width, height) == (SIDE, SIDE)
        empty = bytearray(4 * GRID)
        out = [empty] * MARGIN
        for y, row in enumerate(rows):
            line = bytearray(4 * GRID)
            for x in range(SIDE):
                a = coverage(x, y)
                if a > 0:
                    r, g, b = row[4 * x:4 * x + 3]
                    line[4 * (MARGIN + x):4 * (MARGIN + x) + 4] = bytes((r, g, b, round(255 * a)))
            out.append(line)
        out += [empty] * (GRID - MARGIN - SIDE)
        mac = os.path.join(tmp, "mac.png")
        write_png(mac, GRID, GRID, out)

        iconset = os.path.join(tmp, "noteelus.iconset")
        os.mkdir(iconset)
        for size in (16, 32, 128, 256, 512):
            for scale in (1, 2):
                name = f"icon_{size}x{size}{'@2x' if scale == 2 else ''}.png"
                subprocess.run(["sips", "-z", str(size * scale), str(size * scale), mac, "--out", os.path.join(iconset, name)],
                               check=True, stdout=subprocess.DEVNULL)
        icns = os.path.join(ROOT, "composeApp", "icons", "noteelus.icns")
        subprocess.run(["iconutil", "-c", "icns", iconset, "-o", icns], check=True)
        window = os.path.join(ROOT, "composeApp", "src", "desktopMain", "resources", "noteelus-icon.png")
        # The full square, as the .ico: with the Mac's clear margin the title bar of Windows showed
        # the icon small, with an odd padding (the owner, on his PC, 12 November)
        subprocess.run(["sips", "-z", "256", "256", square, "--out", window], check=True, stdout=subprocess.DEVNULL)
        ios = os.path.join(ROOT, "iosApp", "iosApp", "Assets.xcassets", "AppIcon.appiconset", "app-icon-1024.png")
        shutil.copyfile(square, ios)
        preview = os.path.join(ROOT, "branding", "icon-preview.png")
        subprocess.run(["sips", "-z", "256", "256", mac, "--out", preview], check=True, stdout=subprocess.DEVNULL)
        # What the Mac's installer shows at the lower left of its window, where jpackage puts Java's
        # mascot: the app's icon on a clear ground of the same size (143 by 222)
        small_icon = os.path.join(tmp, "installer-icon.png")
        subprocess.run(["sips", "-z", "112", "112", mac, "--out", small_icon], check=True, stdout=subprocess.DEVNULL)
        _, _, icon_rows = read_png(small_icon)
        canvas = [bytearray(4 * 143) for _ in range(222)]
        for y, row in enumerate(icon_rows):
            canvas[222 - 112 - 20 + y][4 * 15:4 * (15 + 112)] = bytes(row[:4 * 112])
        background = os.path.join(ROOT, "tools", "installer", "mac-installer-background.png")
        write_png(background, 143, 222, canvas)
        for path in (icns, window, ios, preview, background):
            print(path, os.path.getsize(path), "bytes")


if __name__ == "__main__":
    sys.exit(main())
