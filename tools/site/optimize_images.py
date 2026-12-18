#!/usr/bin/env python3
"""Builds the modern-format image variants served by the website next to the JPG/PNG originals.

  still  <src> <out_stem> [--width W]   -> <out_stem>.avif (W px wide) + <out_stem>-<small>.avif
  poster <src> <out_stem>               -> <out_stem>.webp (<=1440 px) + <out_stem>-720.webp
  scan   <dir> [<dir> ...]              -> runs `still` for every .jpg/.png in <dir> whose .avif is missing or stale

Stills are AVIF (with the JPG kept as <picture> fallback). Video posters are WebP because a
<video poster> cannot fall back to another format. Requires Pillow (see tools/site/pillow_python.sh).
"""
import argparse
import os
import sys

try:
    from PIL import Image
except ImportError:  # pragma: no cover
    sys.exit("Pillow is required: run through tools/site/pillow_python.sh")

AVIF_QUALITY = 60      # visually clean on UI screenshots, ~4x smaller than the q2 JPGs
AVIF_SPEED = 4
WEBP_QUALITY = 80
SMALL_WIDTH = 800      # phones / half-width desktop columns
POSTER_SMALL = 720
SKIP_SUFFIXES = ("@2x",)


def _load(src):
    im = Image.open(src)
    if im.mode in ("RGBA", "LA", "P"):
        im = im.convert("RGBA")
        bg = Image.new("RGBA", im.size, (255, 255, 255, 255))
        im = Image.alpha_composite(bg, im)
    return im.convert("RGB")


def _resized(im, width):
    if width >= im.width:
        return im
    even_h = max(2, int(round(im.height * width / im.width / 2.0)) * 2)
    return im.resize((width, even_h), Image.LANCZOS)


def small_width_for(width):
    """Second, smaller variant width (or None if the original is already small)."""
    if width > 1000:
        return SMALL_WIDTH
    if width >= 640:
        return width // 2 + (width // 2) % 2
    return None


def still(src, out_stem, width=None):
    im = _load(src)
    full = _resized(im, width or im.width)
    outs = [(full, out_stem + ".avif")]
    sw = small_width_for(full.width)
    if sw:
        outs.append((_resized(full, sw), f"{out_stem}-{sw}.avif"))
    for img, path in outs:
        img.save(path, "AVIF", quality=AVIF_QUALITY, speed=AVIF_SPEED, subsampling="4:4:4")
        print(f"wrote {path} ({img.width}px, {os.path.getsize(path) // 1024} KB)")


def poster(src, out_stem):
    im = _load(src)
    for width, path in ((1440, out_stem + ".webp"), (POSTER_SMALL, f"{out_stem}-{POSTER_SMALL}.webp")):
        img = _resized(im, width)
        img.save(path, "WEBP", quality=WEBP_QUALITY, method=6)
        print(f"wrote {path} ({img.width}px, {os.path.getsize(path) // 1024} KB)")


def scan(dirs):
    for d in dirs:
        for name in sorted(os.listdir(d)):
            stem, ext = os.path.splitext(name)
            if ext.lower() not in (".jpg", ".jpeg", ".png") or stem.endswith(SKIP_SUFFIXES):
                continue
            if stem.startswith(("icon-", "favicon", "og")):
                continue
            src = os.path.join(d, name)
            out = os.path.join(d, stem + ".avif")
            if os.path.exists(out) and os.path.getmtime(out) >= os.path.getmtime(src):
                continue
            still(src, os.path.join(d, stem))


def main():
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("still")
    s.add_argument("src")
    s.add_argument("out_stem")
    s.add_argument("--width", type=int)
    q = sub.add_parser("poster")
    q.add_argument("src")
    q.add_argument("out_stem")
    c = sub.add_parser("scan")
    c.add_argument("dirs", nargs="+")
    a = p.parse_args()
    if a.cmd == "still":
        still(a.src, a.out_stem, a.width)
    elif a.cmd == "poster":
        poster(a.src, a.out_stem)
    else:
        scan(a.dirs)


if __name__ == "__main__":
    main()
