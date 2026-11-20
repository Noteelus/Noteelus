#!/usr/bin/env python3
"""Makes the Mac icon catalog & fallback .icns and all platform icon PNGs on macOS.

    python3 tools/installer/make_icns.py

From branding/Noteelus.icon (Icon Composer Liquid Glass source):
- composeApp/icons/Assets.car: native macOS Liquid Glass asset catalog via `xcrun actool`.
- composeApp/icons/noteelus.icns: fallback `.icns` built via `ictool` + `iconutil` (16..1024 px).
- composeApp/src/desktopMain/resources/noteelus-icon.png: full-bleed 256 px PNG for Windows/Linux windows.
- iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png: full-bleed 1024 px PNG for iOS.
- branding/icon-preview.png: 256 px macOS Dock preview.
- tools/installer/mac-installer-background.png: 143x222 clear PNG for the .pkg installer sidebar.
"""
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_ico import ROOT, read_png  # noqa: E402

ICTOOL = "/Applications/Xcode.app/Contents/Applications/Icon Composer.app/Contents/Executables/ictool"


def write_png(path, width, height, rows):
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


def export_ictool(bundle, out_file, platform, size):
    subprocess.run(
        [
            ICTOOL,
            bundle,
            "--export-image",
            "--output-file",
            out_file,
            "--platform",
            platform,
            "--rendition",
            "Default",
            "--width",
            str(size),
            "--height",
            str(size),
            "--scale",
            "1",
            "--design-generation",
            "27",
        ],
        check=True,
        stdout=subprocess.DEVNULL,
    )


def main():
    bundle = os.path.join(ROOT, "branding", "Noteelus.icon")
    with tempfile.TemporaryDirectory() as tmp:
        # 1. Compile native macOS Assets.car via actool
        actool_out = os.path.join(tmp, "actool")
        os.makedirs(actool_out)
        partial = os.path.join(tmp, "partial.plist")
        subprocess.run(
            [
                "xcrun",
                "actool",
                bundle,
                "--compile",
                actool_out,
                "--platform",
                "macosx",
                "--target-device",
                "mac",
                "--minimum-deployment-target",
                "14.0",
                "--app-icon",
                "Noteelus",
                "--output-partial-info-plist",
                partial,
            ],
            check=True,
            stdout=subprocess.DEVNULL,
        )
        assets_car = os.path.join(ROOT, "composeApp", "icons", "Assets.car")
        shutil.copyfile(os.path.join(actool_out, "Assets.car"), assets_car)

        # 2. Render 1024x1024 macOS icon via ictool -> .icns, preview, installer background
        mac = os.path.join(tmp, "mac-1024.png")
        export_ictool(bundle, mac, "macOS", 1024)

        iconset = os.path.join(tmp, "noteelus.iconset")
        os.mkdir(iconset)
        for size in (16, 32, 128, 256, 512):
            for scale in (1, 2):
                name = f"icon_{size}x{size}{'@2x' if scale == 2 else ''}.png"
                subprocess.run(
                    ["sips", "-z", str(size * scale), str(size * scale), mac, "--out", os.path.join(iconset, name)],
                    check=True,
                    stdout=subprocess.DEVNULL,
                )
        icns = os.path.join(ROOT, "composeApp", "icons", "noteelus.icns")
        subprocess.run(["iconutil", "-c", "icns", iconset, "-o", icns], check=True)

        preview = os.path.join(ROOT, "branding", "icon-preview.png")
        subprocess.run(["sips", "-z", "256", "256", mac, "--out", preview], check=True, stdout=subprocess.DEVNULL)

        # Installer window sidebar badge (143x222 transparent with 112x112 icon at lower left)
        small_icon = os.path.join(tmp, "installer-icon.png")
        subprocess.run(["sips", "-z", "112", "112", mac, "--out", small_icon], check=True, stdout=subprocess.DEVNULL)
        _, _, icon_rows = read_png(small_icon)
        canvas = [bytearray(4 * 143) for _ in range(222)]
        for y, row in enumerate(icon_rows):
            canvas[222 - 112 - 20 + y][4 * 15 : 4 * (15 + 112)] = bytes(row[: 4 * 112])
        background = os.path.join(ROOT, "tools", "installer", "mac-installer-background.png")
        write_png(background, 143, 222, canvas)

        # 3. Full-bleed square export for iOS AppIcon + Desktop window icon
        subprocess.run(
            ["qlmanage", "-t", "-s", "1024", "-o", tmp, os.path.join(ROOT, "branding", "icon-square.svg")],
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        square_ios = os.path.join(tmp, "icon-square.svg.png")
        ios = os.path.join(ROOT, "iosApp", "iosApp", "Assets.xcassets", "AppIcon.appiconset", "app-icon-1024.png")
        shutil.copyfile(square_ios, ios)

        window = os.path.join(ROOT, "composeApp", "src", "desktopMain", "resources", "noteelus-icon.png")
        subprocess.run(["sips", "-z", "256", "256", square_ios, "--out", window], check=True, stdout=subprocess.DEVNULL)

        for path in (assets_car, icns, window, ios, preview, background):
            print(path, os.path.getsize(path), "bytes")


if __name__ == "__main__":
    sys.exit(main())
