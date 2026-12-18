#!/usr/bin/env python3
"""Generates web/favicon PNG icons from branding/Noteelus.icon using Apple ictool (macOS Default)."""
import os
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ICTOOL = "/Applications/Xcode.app/Contents/Applications/Icon Composer.app/Contents/Executables/ictool"


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "build", "showcase-raw", "icons")
    os.makedirs(out_dir, exist_ok=True)
    bundle = os.path.join(ROOT, "branding", "Noteelus.icon")
    with tempfile.TemporaryDirectory() as tmp:
        mac = os.path.join(tmp, "mac-1024.png")
        subprocess.run(
            [
                ICTOOL,
                bundle,
                "--export-image",
                "--output-file",
                mac,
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
        for name, size in (("icon-512.png", 512), ("icon-256.png", 256), ("icon-112.png", 112), ("icon-64.png", 64), ("favicon-64.png", 64)):
            dest = os.path.join(out_dir, name)
            subprocess.run(["sips", "-z", str(size), str(size), mac, "--out", dest], check=True, stdout=subprocess.DEVNULL)
            print("wrote", dest)

    pillow_helper = os.path.join(ROOT, "tools", "site", "pillow_python.sh")
    if os.path.isfile(pillow_helper):
        py = subprocess.check_output([pillow_helper], text=True).strip()
        subprocess.run(
            [
                py,
                "-c",
                (
                    "import os, sys; from PIL import Image; d = sys.argv[1]\n"
                    "for n in ('icon-512.png','icon-256.png','icon-112.png','icon-64.png','favicon-64.png'):\n"
                    "    p = os.path.join(d, n); im = Image.open(p); im.save(p, 'PNG', optimize=True)\n"
                    "    if n in ('icon-256.png','icon-112.png','icon-64.png'):\n"
                    "        im.save(os.path.join(d, n[:-4] + '.webp'), 'WEBP', quality=90, method=6)\n"
                ),
                out_dir,
            ],
            check=True,
        )


if __name__ == "__main__":
    main()
