#!/usr/bin/env python3
"""Generates site/update.json from site/CHANGELOG.md and local installers in dist/."""
import argparse
import hashlib
import json
import pathlib
import re

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
REPO_ROOT = SITE_DIR.parent
DEFAULT_CHANGELOG = SITE_DIR / "CHANGELOG.md"
DEFAULT_DIST = REPO_ROOT / "dist"
DEFAULT_OUT = SITE_DIR / "update.json"

RELEASE_BASE_URL = "https://github.com/Noteelus/noteelus.github.io/releases/download"
RELEASE_NOTES_BASE_URL = "https://noteelus.github.io/release-notes/"

ASSET_SPECS = [
    ("mac-apple-silicon", "Noteelus-{version}-mac-apple-silicon.pkg"),
    ("mac-intel", "Noteelus-{version}-mac-intel.pkg"),
    ("windows", "Noteelus-{version}-windows.exe"),
    ("android", "Noteelus-{version}-android.apk"),
]


def parse_latest_release(md_text: str) -> dict:
    current = None
    for raw in md_text.splitlines():
        line = raw.strip()
        if line.startswith("## "):
            if current is not None:
                break
            m = re.match(r"## \[([^\]]+)\] - (\d{4}-\d{2}-\d{2})", line)
            if m:
                current = {
                    "version": m.group(1),
                    "publishedAt": m.group(2),
                    "summary": [],
                }
        elif current is not None:
            if line.startswith("### "):
                break
            if line and not line.startswith("#"):
                current["summary"].append(line)
    if current is None:
        raise ValueError("No release entry found in CHANGELOG.md")
    return current


def sha256_and_size(path: pathlib.Path) -> tuple[str, int]:
    digest = hashlib.sha256()
    total = 0
    with path.open("rb") as f:
        while True:
            chunk = f.read(65536)
            if not chunk:
                break
            digest.update(chunk)
            total += len(chunk)
    return digest.hexdigest().lower(), total


def load_existing_manifest(out_path: pathlib.Path) -> dict | None:
    if not out_path.is_file():
        return None
    try:
        data = json.loads(out_path.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else None
    except Exception:
        return None


def build_manifest(changelog_path: pathlib.Path, dist_dir: pathlib.Path, out_path: pathlib.Path) -> dict:
    latest = parse_latest_release(changelog_path.read_text(encoding="utf-8"))
    version = latest["version"]
    existing = load_existing_manifest(out_path)
    existing_assets = (
        existing.get("assets", {})
        if existing and existing.get("version") == version and isinstance(existing.get("assets"), dict)
        else {}
    )

    assets: dict[str, dict] = {}
    for key, template in ASSET_SPECS:
        name = template.format(version=version)
        url = f"{RELEASE_BASE_URL}/v{version}/{name}"
        candidate = dist_dir / name
        if candidate.is_file():
            checksum, size = sha256_and_size(candidate)
        else:
            prev = existing_assets.get(key) if isinstance(existing_assets.get(key), dict) else {}
            prev_size = prev.get("size")
            prev_sha = prev.get("sha256")
            size = prev_size if isinstance(prev_size, int) and prev_size > 0 else None
            checksum = prev_sha if isinstance(prev_sha, str) and len(prev_sha) == 64 else None
        assets[key] = {
            "name": name,
            "url": url,
            "size": size,
            "sha256": checksum,
        }

    return {
        "schemaVersion": 1,
        "version": version,
        "publishedAt": latest["publishedAt"],
        "releaseNotesUrl": f"{RELEASE_NOTES_BASE_URL}#v{version}",
        "summary": " ".join(latest["summary"]),
        "assets": assets,
    }


def main():
    parser = argparse.ArgumentParser(description="Build site/update.json from CHANGELOG.md and dist/")
    parser.add_argument("--dist", type=pathlib.Path, default=DEFAULT_DIST, help="Directory with built installers")
    parser.add_argument("--out", type=pathlib.Path, default=DEFAULT_OUT, help="Output manifest JSON path")
    parser.add_argument("--changelog", type=pathlib.Path, default=DEFAULT_CHANGELOG, help="Path to CHANGELOG.md")
    args = parser.parse_args()

    manifest = build_manifest(args.changelog, args.dist, args.out)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    present = sum(1 for a in manifest["assets"].values() if a["sha256"] is not None)
    print(f"Wrote {args.out} (v{manifest['version']}, {present}/{len(manifest['assets'])} checksums)")


if __name__ == "__main__":
    main()
