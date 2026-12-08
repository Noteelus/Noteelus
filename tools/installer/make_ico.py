#!/usr/bin/env python3
"""Makes composeApp/icons/noteelus.ico and composeApp/src/desktopMain/resources/noteelus-icon.png
from branding/Noteelus.icon via Xcode's ictool (with an anti-aliased rounded-corner fallback
from branding/icon-square.svg if ictool is absent), on the Mac.

    python3 tools/installer/make_ico.py

The 256 px picture is kept as a PNG. The smaller ones are stored as plain bitmaps: Windows only
promises to read a PNG inside an icon at 256 px. Uses ictool (or qlmanage) and sips.
"""
import math
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SIZES = [16, 24, 32, 48, 64, 256]
ICTOOL = "/Applications/Xcode.app/Contents/Applications/Icon Composer.app/Contents/Executables/ictool"


def read_png(path):
    """The pixels of an 8-bit RGB or RGBA PNG, as rows of (r, g, b, a) bytes from the top."""
    data = open(path, "rb").read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", path
    pos, idat = 8, b""
    while pos < len(data):
        length, kind = struct.unpack_from(">I4s", data, pos)
        body = data[pos + 8:pos + 8 + length]
        if kind == b"IHDR":
            width, height, depth, colour, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert depth == 8 and colour in (2, 6) and interlace == 0, (depth, colour, interlace)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + length
    channels = 4 if colour == 6 else 3
    stride = width * channels
    raw = zlib.decompress(idat)
    rows, previous = [], bytearray(stride)
    for y in range(height):
        start = y * (stride + 1)
        kind, line = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        for i in range(stride):
            left = line[i - channels] if i >= channels else 0
            up = previous[i]
            corner = previous[i - channels] if i >= channels else 0
            if kind == 1:
                line[i] = (line[i] + left) & 255
            elif kind == 2:
                line[i] = (line[i] + up) & 255
            elif kind == 3:
                line[i] = (line[i] + (left + up) // 2) & 255
            elif kind == 4:
                guess = left + up - corner
                near = min((abs(guess - left), 0, left), (abs(guess - up), 1, up), (abs(guess - corner), 2, corner))
                line[i] = (line[i] + near[2]) & 255
        previous = line
        if channels == 3:
            line = bytearray(b"".join(bytes(line[i:i + 3]) + b"\xff" for i in range(0, stride, 3)))
        rows.append(bytes(line))
    return width, height, rows


def bitmap(width, height, rows):
    """An icon's bitmap: the header, the colours from the bottom row up, then the 1-bit mask."""
    header = struct.pack("<IiiHHIIiiII", 40, width, height * 2, 1, 32, 0, 0, 0, 0, 0, 0)
    colours, mask = b"", b""
    mask_stride = ((width + 31) // 32) * 4
    for row in reversed(rows):
        bits = bytearray(mask_stride)
        for x in range(width):
            r, g, b, a = row[4 * x:4 * x + 4]
            if a == 0:
                colours += b"\x00\x00\x00\x00"
                bits[x // 8] |= 0x80 >> (x % 8)
            else:
                colours += bytes((b, g, r, a))
        mask += bytes(bits)
    return header + colours + mask


def write_rgba_png(path, width, height, rows):
    """An 8-bit RGBA PNG from rows of (r, g, b, a) bytes."""
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    with open(path, "wb") as f:
        f.write(
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9))
            + chunk(b"IEND", b"")
        )


def apply_rounded_mask(width, height, rows, radius=230):
    """Masks an opaque square image with anti-aliased rounded corners."""
    half_w = width / 2.0
    half_h = height / 2.0
    inner_w = half_w - radius
    inner_h = half_h - radius
    masked = []
    for y, row in enumerate(rows):
        out = bytearray(row)
        dy = max(abs(y + 0.5 - half_h) - inner_h, 0.0)
        for x in range(width):
            dx = max(abs(x + 0.5 - half_w) - inner_w, 0.0)
            dist = math.hypot(dx, dy) - radius
            if dist >= 0.5:
                out[4 * x:4 * x + 4] = b"\x00\x00\x00\x00"
            elif dist > -0.5:
                cov = 0.5 - dist
                a = round(out[4 * x + 3] * cov)
                out[4 * x + 3] = a
                if a == 0:
                    out[4 * x:4 * x + 3] = b"\x00\x00\x00"
        masked.append(bytes(out))
    return masked


def render_rounded_1024(tmp):
    """Renders the full-bleed 1024x1024 rounded squircle RGBA PNG."""
    bundle = os.path.join(ROOT, "branding", "Noteelus.icon")
    out_png = os.path.join(tmp, "rounded-1024.png")
    if os.path.isfile(ICTOOL) and os.path.isdir(bundle):
        subprocess.run(
            [
                ICTOOL,
                bundle,
                "--export-image",
                "--output-file",
                out_png,
                "--platform",
                "macOS",
                "--rendition",
                "Default",
                "--width",
                "1024",
                "--height",
                "1024",
                "--scale",
                "1",
                "--design-generation",
                "27",
            ],
            check=True,
            stdout=subprocess.DEVNULL,
        )
        return out_png

    subprocess.run(
        ["qlmanage", "-t", "-s", "1024", "-o", tmp, os.path.join(ROOT, "branding", "icon-square.svg")],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    square = os.path.join(tmp, "icon-square.svg.png")
    w, h, rows = read_png(square)
    write_rgba_png(out_png, w, h, apply_rounded_mask(w, h, rows, radius=round(230 * w / 1024)))
    return out_png


def main():
    out = os.path.join(ROOT, "composeApp", "icons", "noteelus.ico")
    window_icon = os.path.join(ROOT, "composeApp", "src", "desktopMain", "resources", "noteelus-icon.png")
    with tempfile.TemporaryDirectory() as tmp:
        big = render_rounded_1024(tmp)
        images = []
        for size in SIZES:
            png = os.path.join(tmp, f"{size}.png")
            subprocess.run(["sips", "-z", str(size), str(size), big, "--out", png], check=True, stdout=subprocess.DEVNULL)
            if size == 256:
                shutil.copyfile(png, window_icon)
                images.append(open(png, "rb").read())
            else:
                images.append(bitmap(*read_png(png)))
    offset = 6 + 16 * len(SIZES)
    entries = b""
    for size, image in zip(SIZES, images):
        entries += struct.pack("<BBBBHHII", size % 256, size % 256, 0, 0, 1, 32, len(image), offset)
        offset += len(image)
    with open(out, "wb") as f:
        f.write(struct.pack("<HHH", 0, 1, len(SIZES)) + entries + b"".join(images))
    print(out, os.path.getsize(out), "bytes")
    print(window_icon, os.path.getsize(window_icon), "bytes")


if __name__ == "__main__":
    sys.exit(main())
