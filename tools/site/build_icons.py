#!/usr/bin/env python3
"""Generates clean transparent macOS rounded-square PNG icons from branding/icon-square.svg
using macOS qlmanage + sips + exact rounded-corner alpha coverage (matching tools/installer/make_icns.py).
"""
import math
import os
import subprocess
import sys
import tempfile
import zlib

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "installer"))
from make_ico import read_png  # noqa: E402

GRID, SIDE, MARGIN, RADIUS = 1024, 824, 100, 185


def write_png(path, width, height, rows):
    def chunk(kind, data):
        return struct_pack_chunk(kind, data)

    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    with open(path, "wb") as f:
        f.write(
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", __import__("struct").pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9))
            + chunk(b"IEND", b"")
        )


def struct_pack_chunk(kind, data):
    import struct
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)


def coverage(x, y):
    cx = RADIUS if x < RADIUS else SIDE - RADIUS if x >= SIDE - RADIUS else None
    cy = RADIUS if y < RADIUS else SIDE - RADIUS if y >= SIDE - RADIUS else None
    if cx is None or cy is None:
        return 1.0
    return min(1.0, max(0.0, RADIUS + 0.5 - math.hypot(x + 0.5 - cx, y + 0.5 - cy)))


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "build", "showcase-raw", "icons")
    os.makedirs(out_dir, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(
            ["qlmanage", "-t", "-s", str(GRID), "-o", tmp, os.path.join(ROOT, "branding", "icon-square.svg")],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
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
                    r, g, b = row[4 * x : 4 * x + 3]
                    line[4 * (MARGIN + x) : 4 * (MARGIN + x) + 4] = bytes((r, g, b, round(255 * a)))
            out.append(line)
        out += [empty] * (GRID - MARGIN - SIDE)

        mac = os.path.join(tmp, "mac-1024.png")
        write_png(mac, GRID, GRID, out)

        for name, size in (("icon-512.png", 512), ("icon-256.png", 256), ("icon-64.png", 64), ("favicon-64.png", 64)):
            dest = os.path.join(out_dir, name)
            subprocess.run(["sips", "-z", str(size), str(size), mac, "--out", dest], check=True, stdout=subprocess.DEVNULL)
            print("wrote", dest)


if __name__ == "__main__":
    main()
