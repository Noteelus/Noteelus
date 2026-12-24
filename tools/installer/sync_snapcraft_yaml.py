#!/usr/bin/env python3
"""Synchronizes snap/snapcraft.yaml with site/update.json (Linux x86_64 AppImage)."""
import argparse
import json
import pathlib
import re
import sys

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
DEFAULT_MANIFEST = REPO_ROOT / "site" / "update.json"
DEFAULT_SNAPCRAFT = REPO_ROOT / "snap" / "snapcraft.yaml"

VERSION_RE = re.compile(r"^\d+\.\d+\.\d+$")
ASSET_NAME_RE = re.compile(r"^Noteelus-\d+\.\d+\.\d+-linux-x86_64\.AppImage$")
TRUSTED_URL_PREFIX = "https://github.com/Noteelus/noteelus.github.io/releases/download/"
SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")


def validate_manifest(manifest: dict) -> tuple[str, str, str, str]:
    version = manifest.get("version")
    if not isinstance(version, str) or not VERSION_RE.match(version):
        raise ValueError(f"Invalid manifest version: {version!r}")

    assets = manifest.get("assets")
    if not isinstance(assets, dict) or "linux-x64" not in assets:
        raise ValueError("Missing assets.linux-x64 in update manifest")

    linux = assets["linux-x64"]
    if not isinstance(linux, dict):
        raise ValueError("assets.linux-x64 must be an object")

    name = linux.get("name")
    url = linux.get("url")
    sha256 = linux.get("sha256")

    if not isinstance(name, str) or not ASSET_NAME_RE.match(name):
        raise ValueError(f"Invalid linux-x64 asset name: {name!r}")
    if name != f"Noteelus-{version}-linux-x86_64.AppImage":
        raise ValueError(f"Asset name {name!r} does not match version {version!r}")
    if not isinstance(url, str) or not url.startswith(TRUSTED_URL_PREFIX) or not url.endswith(f"/{name}"):
        raise ValueError(f"Untrusted or mismatched linux-x64 URL: {url!r}")
    if not isinstance(sha256, str) or not SHA256_RE.match(sha256):
        raise ValueError(f"Invalid linux-x64 sha256: {sha256!r}")

    return version, name, url, sha256.lower()


def sync_snapcraft_text(text: str, version: str, name: str, url: str, sha256: str) -> str:
    replacements = [
        (
            "version",
            re.compile(r'(?m)^version: "[^"]+"$'),
            f'version: "{version}"',
        ),
        (
            "source",
            re.compile(r"(?m)^    source: https://github\.com/Noteelus/noteelus\.github\.io/releases/download/[^\s]+$"),
            f"    source: {url}",
        ),
        (
            "source-checksum",
            re.compile(r"(?m)^    source-checksum: sha256/[0-9a-fA-F]{64}$"),
            f"    source-checksum: sha256/{sha256}",
        ),
        (
            "appimage-copy",
            re.compile(r'cp "\$CRAFT_PART_SRC/Noteelus-[^"]+-linux-x86_64\.AppImage" "\$CRAFT_PART_BUILD/Noteelus\.AppImage"'),
            f'cp "$CRAFT_PART_SRC/{name}" "$CRAFT_PART_BUILD/Noteelus.AppImage"',
        ),
        (
            "jpackage-version",
            re.compile(r"-Djpackage\.app-version=\d+\.\d+\.\d+ \\"),
            f"-Djpackage.app-version={version} \\",
        ),
    ]

    updated = text
    for label, pattern, replacement in replacements:
        updated, count = pattern.subn(lambda _: replacement, updated)
        if count != 1:
            raise ValueError(f"Expected exactly 1 match for {label} in snapcraft.yaml, found {count}")
    return updated


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=pathlib.Path, default=DEFAULT_MANIFEST)
    parser.add_argument("--snapcraft", type=pathlib.Path, default=DEFAULT_SNAPCRAFT)
    parser.add_argument("--check", action="store_true", help="Exit non-zero if out of sync without writing")
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    version, name, url, sha256 = validate_manifest(manifest)

    current = args.snapcraft.read_text(encoding="utf-8")
    updated = sync_snapcraft_text(current, version, name, url, sha256)

    if updated == current:
        print(f"snapcraft.yaml is already in sync with {version}")
        return 0

    if args.check:
        print(f"snapcraft.yaml is out of sync with {version} ({args.manifest})", file=sys.stderr)
        return 1

    args.snapcraft.write_text(updated, encoding="utf-8")
    print(f"Updated {args.snapcraft} to Noteelus {version}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
