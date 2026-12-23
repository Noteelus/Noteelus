#!/usr/bin/env python3
# Draws the attachments of the demonstration notes (Réglages > Notes de démonstration, Noteelus --demo)
# into core/resources/src/commonMain/composeResources/files/demo/: three pictures, an animated gif, a
# sound, a video and a PDF, all small, since they ship in every installer. Python's standard library
# only, and ffmpeg for the video. Run it again only to change one of them: the files are in git.
import math
import os
import struct
import subprocess
import sys
import wave
import zlib

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                   "core", "resources", "src", "commonMain", "composeResources", "files", "demo")


def hex_rgb(code):
    return tuple(int(code[i:i + 2], 16) for i in (1, 3, 5))


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def write_png(path, width, height, pixel, samples=2):
    # Each pixel is the mean of samples x samples points, so that edges are smooth
    rows = []
    step = 1.0 / samples
    for y in range(height):
        row = bytearray()
        for x in range(width):
            r = g = b = 0.0
            for sy in range(samples):
                for sx in range(samples):
                    c = pixel(x + (sx + 0.5) * step, y + (sy + 0.5) * step)
                    r += c[0]
                    g += c[1]
                    b += c[2]
            n = samples * samples
            row += bytes((int(r / n + 0.5), int(g / n + 0.5), int(b / n + 0.5)))
        rows.append(bytes(row))
    raw = bytearray()
    previous = bytes(width * 3)
    for row in rows:
        # The filter that leaves the smallest numbers, as encoders do: Sub or Up
        sub = bytes((row[i] - (row[i - 3] if i >= 3 else 0)) & 0xFF for i in range(len(row)))
        up = bytes((row[i] - previous[i]) & 0xFF for i in range(len(row)))
        cost = lambda data: sum(v if v < 128 else 256 - v for v in data)
        if cost(sub) <= cost(up):
            raw += b"\x01" + sub
        else:
            raw += b"\x02" + up
        previous = row

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


# ---- Lisbon at sunset: the sky, the sun, the hills and their houses, the bridge, the river ----

W, H = 480, 300
SKY_TOP, SKY_LOW = hex_rgb("#3B3A78"), hex_rgb("#F59A54")
SUN, GLOW = hex_rgb("#FFE29A"), hex_rgb("#FFC071")
RIVER_TOP, RIVER_LOW = hex_rgb("#3E5C8A"), hex_rgb("#1F3354")
FAR_HILL, NEAR_HILL = hex_rgb("#7A5A86"), hex_rgb("#5A3F63")
WALLS = [hex_rgb(c) for c in ("#F2E2C4", "#E8C9A0", "#F6D7B0", "#D9B8A8", "#E9E0D0", "#C9D6DF", "#F0C8A0")]
ROOF, WINDOW, BRIDGE = hex_rgb("#C2553A"), hex_rgb("#FFD98A"), hex_rgb("#C8402F")
SUN_X, SUN_Y, SUN_R = 352.0, 168.0, 34.0
HORIZON = 214.0


def far_hill(x):
    return 182 + 10 * math.sin(x / 47.0) + 6 * math.sin(x / 17.0 + 1.3)


def near_hill(x):
    # A hill that rises from the left and falls to the river before the bridge
    return 166 + 20 * math.cos((x - 110) / 90.0) + 3 * math.sin(x / 9.0) + max(0.0, x - 236) * 1.1


# The houses of the near hill, each a wall and a roof, laid out once
HOUSES = []
_x, _i = 2.0, 0
while _x < 262:
    w = 18 + (_i * 7) % 13
    h = 14 + (_i * 5) % 11
    base = near_hill(_x + w / 2) + 14
    HOUSES.append((_x, base - h, w, h, WALLS[_i % len(WALLS)]))
    _x += w + 1 + (_i % 3)
    _i += 1


def lisbon(x, y):
    if y < HORIZON:
        c = mix(SKY_TOP, SKY_LOW, (y / HORIZON) ** 1.4)
        d = math.hypot(x - SUN_X, y - SUN_Y)
        if d < SUN_R:
            c = SUN
        elif d < SUN_R * 2.6:
            c = mix(GLOW, c, (d - SUN_R) / (SUN_R * 1.6))
    else:
        t = (y - HORIZON) / (H - HORIZON)
        c = mix(RIVER_TOP, RIVER_LOW, t)
        # The sun's road on the water: broken lines under it
        spread = 18 + 70 * t
        if abs(x - SUN_X) < spread and int(y) % 6 < 2 and math.sin(x * 0.7 + y * 1.3) > -0.2:
            c = mix(c, GLOW, 0.75 * (1 - abs(x - SUN_X) / spread))
    # The bridge on the right, in front of the sky
    if x > 300 and HORIZON - 3 < y < HORIZON:
        c = BRIDGE
    for tower in (330.0, 440.0):
        if abs(x - tower) < 2.2 and HORIZON - 46 < y < HORIZON:
            c = BRIDGE
    for tower, side in ((330.0, 1), (440.0, -1), (330.0, -1), (440.0, 1)):
        # The cables, a curve from the top of each tower
        if 0 < (x - tower) * side < 55:
            u = (x - tower) * side / 55.0
            cable = HORIZON - 46 + 43 * (1 - (1 - u) ** 2)
            if abs(y - cable) < 0.8:
                c = BRIDGE
    if x < 330 and y > far_hill(x) and y < HORIZON + 6:
        c = mix(FAR_HILL, SKY_LOW, 0.15)
    if y > near_hill(x) and y < HORIZON + 26:
        c = mix(NEAR_HILL, FAR_HILL, max(0.0, (HORIZON + 26 - y) / 90.0) * 0.5)
    for hx, hy, hw, hh, wall in HOUSES:
        if hx <= x < hx + hw and hy <= y < hy + hh:
            c = wall
            # Two lit windows per house
            for wx in (hx + hw * 0.25, hx + hw * 0.62):
                if wx <= x < wx + 3.2 and hy + hh * 0.35 <= y < hy + hh * 0.35 + 3.6:
                    c = WINDOW
        # A roof: a low triangle over the wall
        if hx - 1 <= x < hx + hw + 1 and hy - 6 <= y < hy:
            if abs(x - (hx + hw / 2)) <= (hw / 2 + 1) * (y - (hy - 6)) / 6:
                c = ROOF
    return c


# ---- An apple tart seen from above, on a wooden table ----

TW, TH = 480, 300
CX, CY = 240.0, 150.0
WOOD = [hex_rgb(c) for c in ("#B98557", "#AD7A4E", "#C29062", "#A87449")]
PLATE, PLATE_RIM, SHADOW = hex_rgb("#F6F2EA"), hex_rgb("#E3DCCF"), hex_rgb("#8B5E3C")
CRUST, CRUST_EDGE = hex_rgb("#D49A52"), hex_rgb("#B97A3A")
FILLING, SLICE, SLICE_EDGE = hex_rgb("#E7B95E"), hex_rgb("#F3D78E"), hex_rgb("#C98C3E")
GLAZE = hex_rgb("#FFF0C2")


def in_slice(x, y, angle, distance, length, width):
    # A slice of apple: a thin ellipse, its long side across the radius
    sx, sy = CX + distance * math.cos(angle), CY + distance * math.sin(angle)
    dx, dy = x - sx, y - sy
    along = dx * -math.sin(angle) + dy * math.cos(angle)
    across = dx * math.cos(angle) + dy * math.sin(angle)
    return (along / length) ** 2 + (across / width) ** 2


def tart(x, y):
    plank = int(x // 60)
    c = WOOD[plank % len(WOOD)]
    if abs(x - plank * 60) < 1.0:
        c = mix(c, SHADOW, 0.6)
    grain = math.sin(y / 7.0 + plank * 2.1 + math.sin(x / 13.0) * 0.8)
    c = mix(c, SHADOW, 0.12 * (grain + 1) / 2)
    d = math.hypot(x - CX, y - CY)
    shadow = math.hypot(x - CX - 6, y - CY - 8)
    if shadow < 140:
        c = mix(c, SHADOW, 0.35 * min(1.0, (140 - shadow) / 10))
    if d < 136:
        c = PLATE_RIM if d > 128 else PLATE
    if d < 116:
        c = CRUST_EDGE if d > 113 else CRUST
        # The crust's fluted edge
        bump = 0.5 + 0.5 * math.cos(math.atan2(y - CY, x - CX) * 36)
        if d > 104 and bump > 0.6:
            c = mix(CRUST, CRUST_EDGE, 0.5)
    if d < 102:
        c = FILLING
        angle = math.atan2(y - CY, x - CX)
        for ring, distance, count, length, width in ((0, 76, 22, 22, 6.5), (1, 46, 15, 19, 6.0)):
            for k in range(count):
                a = 2 * math.pi * k / count + ring * 0.12
                # Only the slices near this point are worth testing
                if abs(math.remainder(angle - a, 2 * math.pi)) > 0.6:
                    continue
                e = in_slice(x, y, a, distance, length, width)
                if e < 1.0:
                    c = SLICE_EDGE if e > 0.72 else mix(SLICE, GLAZE, 0.3 * (1 - e))
        if d < 18:
            c = mix(SLICE, SLICE_EDGE, 0.35 + 0.35 * math.sin(d / 2.2 + angle * 2))
    return c


# ---- The yellow tram of Lisbon, in a street of tiled houses ----

TRW, TRH = 480, 300
SKY_A, SKY_B = hex_rgb("#BFE1F2"), hex_rgb("#EAF5FA")
FACADES = [hex_rgb(c) for c in ("#F3D9A4", "#E9B8A2", "#CFE0D3", "#F1E3C8")]
TILE_LIGHT, TILE_DARK = hex_rgb("#E8F0F8"), hex_rgb("#5B86B8")
STREET, COBBLE = hex_rgb("#A8A39A"), hex_rgb("#9F9A90")
YELLOW, YELLOW_DARK, CREAM = hex_rgb("#F6C431"), hex_rgb("#D9A21A"), hex_rgb("#F5EEDC")
GLASS, FRAME, DARK, RAIL = hex_rgb("#B9D3E3"), hex_rgb("#6B5A3A"), hex_rgb("#2E2F33"), hex_rgb("#7C7A76")


def rounded(x, y, left, top, right, bottom, radius):
    if not (left <= x < right and top <= y < bottom):
        return False
    cx = min(max(x, left + radius), right - radius)
    cy = min(max(y, top + radius), bottom - radius)
    return (x - cx) ** 2 + (y - cy) ** 2 <= radius ** 2


def tram_street(x, y, wire=22.0):
    # The sky, then three houses behind the tram, the middle one in tiles
    c = mix(SKY_A, SKY_B, y / 120)
    house = int(x // 160)
    if y > 40 + 18 * (house % 2):
        c = FACADES[house % len(FACADES)]
        if house == 1 and y > 70:
            tile_x, tile_y = int(x // 10), int(y // 10)
            c = TILE_DARK if (tile_x + tile_y) % 2 == 0 and (x % 10 > 2 and y % 10 > 2) else TILE_LIGHT
        # A window per house and floor, with its green shutters
        for wx in (house * 160 + 30, house * 160 + 100):
            for wy in (78, 140):
                if wx <= x < wx + 30 and wy <= y < wy + 40:
                    c = hex_rgb("#4F6F5B") if (x - wx < 6 or x - wx >= 24) else hex_rgb("#33414E")
    if y > 214:
        c = STREET
        if (int(x // 14) + int((y - 214) // 9)) % 2 == 0:
            c = COBBLE
    if 252 <= y < 256 or 262 <= y < 265:
        c = RAIL
    # The overhead wire
    if abs(y - wire) < 0.9:
        c = DARK
    return c


def tram_car(x, y, c):
    # Over the colour c of what is behind it: the trolley pole
    if 300 < x < 360 and abs(y - (88 - (x - 300) * 1.1)) < 1.6:
        c = DARK
    # The tram's shadow on the street, then its body
    if 92 <= x < 408 and 240 <= y < 250:
        c = mix(c, DARK, 0.35)
    if rounded(x, y, 90, 84, 410, 236, 22):
        c = YELLOW
        if y > 206:
            c = CREAM
        if 200 <= y < 206:
            c = YELLOW_DARK
        if y < 96:
            c = mix(YELLOW, CREAM, 0.35)
        # Six windows, and the door between the third and fourth
        for k in range(6):
            wx = 112 + k * 48 + (16 if k >= 3 else 0)
            if wx <= x < wx + 36 and 108 <= y < 160:
                c = FRAME if (x - wx < 3 or x - wx >= 33 or y - 108 < 3 or y >= 157) else mix(GLASS, SKY_B, (y - 108) / 70)
        if 252 <= x < 266 and 104 <= y < 230:
            c = FRAME if (x < 254 or x >= 264) else mix(GLASS, YELLOW_DARK, 0.4)
        # The sign with the line's number, a dark plate at the front
        if 372 <= x < 400 and 92 <= y < 104:
            c = DARK
    # The wheels
    for wx in (150, 350):
        d = math.hypot(x - wx, y - 238)
        if d < 14:
            c = DARK if d > 5 else RAIL
    return c


def tram(x, y):
    return tram_car(x, y, tram_street(x, y))


# ---- The tram 28 going by, an animated gif: the same street, the tram smaller and on its way ----

# About 40 KB: each frame holds the tram where it is and the street where it was. A smaller picture
# or fewer frames would be lighter, and blurred or jerky
GIF_W, GIF_H = 320, 200
GIF_FRAMES, GIF_FRAME_MS, GIF_REST_MS = 26, 70, 1400
# The tram at 55 % of its size, its wheels on the same rails, the wire where its pole ends
CAR_SCALE, CAR_FLOOR, GIF_WIRE = 0.55, 252.0, 125.5
CAR_FROM, CAR_TO = -232.0, 432.0
# Each pixel is the mean of 2 x 2 points, as the pictures' are
GIF_SAMPLES = 2


def lzw(indices, bits):
    # A gif's packing of its pixels: codes of growing width, the table started again when full
    clear, end = 1 << bits, (1 << bits) + 1
    out = bytearray()
    acc = nbits = 0

    def put(code, width):
        nonlocal acc, nbits
        acc |= code << nbits
        nbits += width
        while nbits >= 8:
            out.append(acc & 0xFF)
            acc >>= 8
            nbits -= 8

    table = {}
    width, following = bits + 1, end + 1
    put(clear, width)
    prefix = indices[0]
    for value in indices[1:]:
        key = (prefix << 8) | value
        code = table.get(key)
        if code is not None:
            prefix = code
            continue
        put(prefix, width)
        if following < 4096:
            table[key] = following
            if following == (1 << width) and width < 12:
                width += 1
            following += 1
        else:
            put(clear, width)
            table = {}
            width, following = bits + 1, end + 1
        prefix = value
    put(prefix, width)
    put(end, width)
    if nbits:
        out.append(acc & 0xFF)
    return bytes(out)


def write_tram_gif(path):
    samples = GIF_SAMPLES
    step = 1.0 / samples
    scale = GIF_W / TRW
    # The street once, every point of it, then the tram over it where it is at each frame
    street = [[tram_street((px + (sx + 0.5) * step) / scale, (py + (sy + 0.5) * step) / scale, GIF_WIRE)
               for px in range(GIF_W) for sx in range(samples)]
              for py in range(GIF_H) for sy in range(samples)]

    def mean(points):
        n = len(points)
        return tuple(int(sum(p[i] for p in points) / n + 0.5) for i in range(3))

    def street_pixel(px, py):
        return mean([street[py * samples + sy][px * samples + sx] for sy in range(samples) for sx in range(samples)])

    background = [[street_pixel(px, py) for px in range(GIF_W)] for py in range(GIF_H)]
    top = int((CAR_FLOOR + (22 - 4 - CAR_FLOOR) * CAR_SCALE) * scale)
    bottom = min(GIF_H, int((CAR_FLOOR + (252 - CAR_FLOOR) * CAR_SCALE) * scale) + 2)

    def frame(index):
        # The last frame is the street alone, where the gif rests before the tram comes again
        picture = [row[:] for row in background]
        if index == GIF_FRAMES - 1:
            return picture
        dx = CAR_FROM + (CAR_TO - CAR_FROM) * index / (GIF_FRAMES - 2)
        left = max(0, int((dx + 88 * CAR_SCALE) * scale) - 1)
        right = min(GIF_W, int((dx + 412 * CAR_SCALE) * scale) + 2)
        for py in range(top, bottom):
            for px in range(left, right):
                points = []
                for sy in range(samples):
                    for sx in range(samples):
                        x = (px + (sx + 0.5) * step) / scale
                        y = (py + (sy + 0.5) * step) / scale
                        behind = street[py * samples + sy][px * samples + sx]
                        points.append(tram_car((x - dx) / CAR_SCALE, CAR_FLOOR + (y - CAR_FLOOR) / CAR_SCALE, behind))
                picture[py][px] = mean(points)
        return picture

    frames = [frame(i) for i in range(GIF_FRAMES)]
    # The 255 colours seen most, the others to the nearest of them; the last index is « unchanged »
    counts = {}
    for picture in frames:
        for row in picture:
            for c in row:
                counts[c] = counts.get(c, 0) + 1
    palette = sorted(counts, key=lambda c: -counts[c])[:255]
    index_of = {c: i for i, c in enumerate(palette)}

    def nearest(c):
        found = index_of.get(c)
        if found is None:
            found = min(range(len(palette)), key=lambda i: sum((palette[i][k] - c[k]) ** 2 for k in range(3)))
            index_of[c] = found
        return found

    indexed = [[[nearest(c) for c in row] for row in picture] for picture in frames]
    unchanged = 255

    def blocks(data):
        out = bytearray()
        for i in range(0, len(data), 255):
            piece = data[i:i + 255]
            out += bytes((len(piece),)) + piece
        return bytes(out) + b"\x00"

    table = bytearray()
    for i in range(256):
        table += bytes(palette[i]) if i < len(palette) else b"\x00\x00\x00"
    gif = b"GIF89a" + struct.pack("<HHBBB", GIF_W, GIF_H, 0xF7, 0, 0) + bytes(table)
    gif += b"\x21\xFF\x0BNETSCAPE2.0\x03\x01\x00\x00\x00"
    previous = None
    for i, picture in enumerate(indexed):
        delay = (GIF_REST_MS if i == GIF_FRAMES - 1 else GIF_FRAME_MS) // 10
        if previous is None:
            x0, y0, x1, y1 = 0, 0, GIF_W, GIF_H
            pixels = [v for row in picture for v in row]
            flags = 0x04
        else:
            # Only the box of what changed since the frame before, and in it only what changed
            changed = [(x, y) for y in range(GIF_H) for x in range(GIF_W) if picture[y][x] != previous[y][x]] or [(0, 0)]
            x0, x1 = min(p[0] for p in changed), max(p[0] for p in changed) + 1
            y0, y1 = min(p[1] for p in changed), max(p[1] for p in changed) + 1
            pixels = [picture[y][x] if picture[y][x] != previous[y][x] else unchanged for y in range(y0, y1) for x in range(x0, x1)]
            flags = 0x05
        gif += b"\x21\xF9\x04" + struct.pack("<BHB", flags, delay, unchanged) + b"\x00"
        gif += b"\x2C" + struct.pack("<HHHHB", x0, y0, x1 - x0, y1 - y0, 0)
        gif += b"\x08" + blocks(lzw(pixels, 8))
        previous = picture
    gif += b"\x3B"
    with open(path, "wb") as f:
        f.write(gif)


# ---- The kitchen timer: three soft chimes ----

def write_chime(path, rate=11025):
    frames = bytearray()
    notes = [(0.0, 1046.5), (0.28, 1318.5), (0.56, 1568.0)]
    length = 1.4
    for i in range(int(length * rate)):
        t = i / rate
        v = 0.0
        for start, freq in notes:
            if t >= start:
                u = t - start
                v += math.sin(2 * math.pi * freq * u) * math.exp(-u * 5.5) * 0.3
                v += math.sin(2 * math.pi * freq * 2 * u) * math.exp(-u * 9.0) * 0.08
        frames += struct.pack("<h", int(max(-1.0, min(1.0, v)) * 32000))
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(frames))


# ---- A loading bar, as a mock-up of the project's app: 3 seconds of H.264 ----

def write_video(path):
    bar = "drawbox=x=60:y=104:w=200:h=10:color=0x3A3F4B:t=fill," \
          "drawbox=x=60:y=104:w='max(2,200*min(t/2.6,1))':h=10:color=0xFF7A59:t=fill"
    # Three dim dots, and a bright one that steps from one to the next
    dots = ",".join(f"drawbox=x={136 + 20 * k}:y=64:w=10:h=10:color=0x5A4A4A:t=fill" for k in range(3))
    dots += ",drawbox=x='136+20*floor(mod(t*3,3))':y=64:w=10:h=10:color=0xFF7A59:t=fill"
    subprocess.run([
        "ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "color=c=0x23262F:s=320x180:r=15:d=3",
        "-vf", bar + "," + dots, "-c:v", "libx264", "-profile:v", "baseline", "-pix_fmt", "yuv420p",
        "-crf", "30", "-movflags", "+faststart", "-an", path,
    ], check=True)


# ---- The hotel's booking, one page of text ----

def write_pdf(path):
    lines = [
        (18, "Hotel Alfama - confirmation de r\\351servation"),
        (11, "Exemple de d\\351monstration de Noteelus : aucune r\\351servation r\\351elle."),
        (11, ""),
        (11, "Arriv\\351e : vendredi 12 mars 2027, \\340 partir de 15 h"),
        (11, "D\\351part : lundi 15 mars 2027, avant 11 h"),
        (11, "Chambre double, 3 nuits, petit d\\351jeuner compris"),
        (11, "Total : 285,00 EUR, payable sur place"),
    ]
    text = "BT 56 760 Td\n"
    for size, line in lines:
        text += f"/F1 {size} Tf ({line}) Tj 0 -{size + 10} Td\n"
    text += "ET"
    objects = [
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
        f"<< /Length {len(text)} >>\nstream\n{text}\nendstream",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
    ]
    out = b"%PDF-1.4\n"
    offsets = []
    for number, body in enumerate(objects, start=1):
        offsets.append(len(out))
        out += f"{number} 0 obj\n{body}\nendobj\n".encode("latin-1")
    xref = len(out)
    out += f"xref\n0 {len(objects) + 1}\n0000000000 65535 f \n".encode()
    for offset in offsets:
        out += f"{offset:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    with open(path, "wb") as f:
        f.write(out)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    # Each drawn twice as large as its design, so that a crop shown wide stays sharp
    jobs = {
        "lisbonne.png": lambda p: write_png(p, 2 * W, 2 * H, lambda x, y: lisbon(x / 2, y / 2)),
        "tarte.png": lambda p: write_png(p, 2 * TW, 2 * TH, lambda x, y: tart(x / 2, y / 2)),
        "tram.png": lambda p: write_png(p, 2 * TRW, 2 * TRH, lambda x, y: tram(x / 2, y / 2)),
        "tram.gif": write_tram_gif,
        "minuteur.wav": write_chime,
        "chargement.mp4": write_video,
        "reservation-hotel.pdf": write_pdf,
    }
    for name, job in jobs.items():
        if only and name not in only:
            continue
        path = os.path.join(OUT, name)
        job(path)
        print(f"{name}: {os.path.getsize(path)} bytes")
