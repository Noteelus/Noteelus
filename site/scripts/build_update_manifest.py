#!/usr/bin/env python3
"""Generates site/update.json from site/CHANGELOG.md and local installers in dist/."""
import argparse
import gzip
import hashlib
import json
import pathlib
import re
import struct
import subprocess
import urllib.request

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
REPO_ROOT = SITE_DIR.parent
DEFAULT_CHANGELOG = SITE_DIR / "CHANGELOG.md"
DEFAULT_DIST = REPO_ROOT / "dist"
DEFAULT_OUT = SITE_DIR / "update.json"
DEFAULT_BETA_OUT = SITE_DIR / "update-beta.json"

GITHUB_REPO = "Noteelus/noteelus.github.io"
GITHUB_LATEST_RELEASE_URL = f"https://api.github.com/repos/{GITHUB_REPO}/releases/latest"
GITHUB_RELEASES_LIST_URL = f"https://api.github.com/repos/{GITHUB_REPO}/releases?per_page=20"
RELEASE_BASE_URL = f"https://github.com/{GITHUB_REPO}/releases/download"
RELEASE_NOTES_BASE_URL = "https://noteelus.github.io/release-notes/"
SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")
SEMVER_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
DELTA_ASSET_RE = re.compile(
    r"^Noteelus-delta-(?P<from>[^-]+)-to-(?P<to>[^-]+)-(?P<platform>mac-apple-silicon|mac-intel|windows|linux-x64|android)\.ndelta$"
)
MAX_DELTA_DEPTH = 3

DELTA_KIND = {
    "mac-apple-silicon": "tree",
    "mac-intel": "tree",
    "windows": "tree",
    "linux-x64": "file",
    "android": "file",
}

ASSET_SPECS = [
    ("mac-apple-silicon", "Noteelus-{version}-mac-apple-silicon.pkg"),
    ("mac-intel", "Noteelus-{version}-mac-intel.pkg"),
    ("windows", "Noteelus-{version}-windows.exe"),
    ("linux-x64", "Noteelus-{version}-linux-x86_64.AppImage"),
    ("android", "Noteelus-{version}-android.apk"),
]


def _semver_key(ver: str) -> tuple[int, int, int]:
    m = SEMVER_RE.match(ver.strip().lstrip("vV"))
    if not m:
        return (0, 0, 0)
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)))


def _read_nbd1_from_sha256(path: pathlib.Path) -> str | None:
    try:
        with path.open("rb") as f:
            prefix = f.read(4)
        if prefix == b"NBDZ":
            with path.open("rb") as f:
                header = f.read(85)
            if len(header) == 85 and header[:4] == b"NBDZ":
                return header[12:44].hex().lower()
            return None
        with gzip.open(path, "rb") as gz:
            header = gz.read(84)
        if len(header) == 84 and header[:4] == b"NBD1":
            return header[12:44].hex().lower()
    except Exception:
        pass
    return None


def _existing_delta_from_sha(existing_assets: dict, platform_key: str, delta_name: str) -> str | None:
    prev = existing_assets.get(platform_key)
    if not isinstance(prev, dict):
        return None
    deltas = prev.get("deltas")
    if not isinstance(deltas, list):
        return None
    for item in deltas:
        if isinstance(item, dict) and item.get("name") == delta_name:
            raw = item.get("fromSha256")
            if isinstance(raw, str) and SHA256_RE.match(raw):
                return raw.lower()
    return None


def parse_releases(md_text: str) -> list[dict]:
    releases: list[dict] = []
    current: dict | None = None
    collecting_summary = False
    for raw in md_text.splitlines():
        line = raw.strip()
        if line.startswith("## "):
            m = re.match(r"## \[([^\]]+)\] - (\d{4}-\d{2}-\d{2})", line)
            if m:
                current = {
                    "version": m.group(1),
                    "publishedAt": m.group(2),
                    "summary": [],
                }
                releases.append(current)
                collecting_summary = True
            else:
                current = None
                collecting_summary = False
        elif current is not None and collecting_summary:
            if line.startswith("### "):
                collecting_summary = False
            elif line and not line.startswith("#"):
                current["summary"].append(line)
    if not releases:
        raise ValueError("No release entry found in CHANGELOG.md")
    return releases


def parse_latest_release(md_text: str) -> dict:
    return parse_releases(md_text)[0]


def _validate_release_payload(data: object) -> dict | None:
    if not isinstance(data, dict):
        return None
    tag = data.get("tag_name")
    assets = data.get("assets")
    if not isinstance(tag, str) or not tag.strip() or not isinstance(assets, list):
        return None
    return data


def fetch_latest_published_release(repo: str = GITHUB_REPO, *, include_prereleases: bool = False) -> dict | None:
    if include_prereleases:
        list_url = GITHUB_RELEASES_LIST_URL if repo == GITHUB_REPO else f"https://api.github.com/repos/{repo}/releases?per_page=20"
        req = urllib.request.Request(
            list_url,
            headers={
                "Accept": "application/vnd.github+json",
                "User-Agent": "Noteelus-Manifest-Builder",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                payload = json.loads(resp.read().decode("utf-8"))
            if isinstance(payload, list):
                for item in payload:
                    if isinstance(item, dict) and not item.get("draft"):
                        validated = _validate_release_payload(item)
                        if validated is not None:
                            return validated
        except Exception:
            pass
        try:
            proc = subprocess.run(
                ["gh", "api", f"repos/{repo}/releases?per_page=20"],
                capture_output=True,
                text=True,
                timeout=10,
            )
            if proc.returncode == 0:
                payload = json.loads(proc.stdout)
                if isinstance(payload, list):
                    for item in payload:
                        if isinstance(item, dict) and not item.get("draft"):
                            validated = _validate_release_payload(item)
                            if validated is not None:
                                return validated
        except Exception:
            pass
        return None

    url = GITHUB_LATEST_RELEASE_URL if repo == GITHUB_REPO else f"https://api.github.com/repos/{repo}/releases/latest"
    req = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": "Noteelus-Manifest-Builder",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
        validated = _validate_release_payload(payload)
        if validated is not None:
            return validated
    except Exception:
        pass

    try:
        proc = subprocess.run(
            ["gh", "api", f"repos/{repo}/releases/latest"],
            capture_output=True,
            text=True,
            timeout=10,
        )
        if proc.returncode == 0:
            payload = json.loads(proc.stdout)
            return _validate_release_payload(payload)
    except Exception:
        pass
    return None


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


def _existing_asset_fallback(existing_assets: dict, key: str) -> tuple[str | None, int | None]:
    prev = existing_assets.get(key) if isinstance(existing_assets.get(key), dict) else {}
    prev_size = prev.get("size")
    prev_sha = prev.get("sha256")
    size = prev_size if isinstance(prev_size, int) and not isinstance(prev_size, bool) and prev_size > 0 else None
    checksum = prev_sha.lower() if isinstance(prev_sha, str) and SHA256_RE.match(prev_sha) else None
    return checksum, size


def _parse_github_digest(digest: object) -> str | None:
    if not isinstance(digest, str):
        return None
    trimmed = digest.strip()
    if not trimmed.lower().startswith("sha256:"):
        return None
    hex_part = trimmed.split(":", 1)[1].strip()
    return hex_part.lower() if SHA256_RE.match(hex_part) else None


def _build_local_deltas(
    version: str,
    platform_key: str,
    dist_dir: pathlib.Path,
    existing_assets: dict,
) -> list[dict]:
    if not dist_dir.is_dir():
        return []
    items: list[dict] = []
    for candidate in sorted(dist_dir.iterdir()):
        if not candidate.is_file():
            continue
        m = DELTA_ASSET_RE.match(candidate.name)
        if not m or m.group("to") != version or m.group("platform") != platform_key:
            continue
        from_ver = m.group("from")
        kind = DELTA_KIND[platform_key]
        checksum, size = sha256_and_size(candidate)
        entry: dict = {
            "fromVersion": from_ver,
            "kind": kind,
            "name": candidate.name,
            "url": f"{RELEASE_BASE_URL}/v{version}/{candidate.name}",
            "size": size,
            "sha256": checksum,
        }
        if kind == "file":
            from_sha = _read_nbd1_from_sha256(candidate) or _existing_delta_from_sha(existing_assets, platform_key, candidate.name)
            if from_sha is not None:
                entry["fromSha256"] = from_sha
        items.append(entry)
    items.sort(key=lambda d: _semver_key(d["fromVersion"]), reverse=True)
    return items[:MAX_DELTA_DEPTH]


def _build_local_assets(version: str, dist_dir: pathlib.Path, existing_assets: dict) -> dict[str, dict]:
    assets: dict[str, dict] = {}
    for key, template in ASSET_SPECS:
        name = template.format(version=version)
        url = f"{RELEASE_BASE_URL}/v{version}/{name}"
        candidate = dist_dir / name
        if candidate.is_file():
            checksum, size = sha256_and_size(candidate)
        else:
            checksum, size = _existing_asset_fallback(existing_assets, key)
        asset_entry: dict = {
            "name": name,
            "url": url,
            "size": size,
            "sha256": checksum,
        }
        deltas = _build_local_deltas(version, key, dist_dir, existing_assets)
        if deltas:
            asset_entry["deltas"] = deltas
        assets[key] = asset_entry
    return assets


def _make_manifest(
    version: str,
    published_at: str,
    summary: str,
    assets: dict[str, dict],
    *,
    channel: str = "stable",
) -> dict:
    return {
        "schemaVersion": 1,
        "version": version,
        "channel": channel,
        "publishedAt": published_at,
        "releaseNotesUrl": f"{RELEASE_NOTES_BASE_URL}#v{version}",
        "summary": summary,
        "assets": assets,
    }


def build_manifest(
    changelog_path: pathlib.Path,
    dist_dir: pathlib.Path,
    out_path: pathlib.Path,
    *,
    skip_github_check: bool = False,
    published_release: dict | None = None,
    channel: str = "stable",
) -> dict:
    releases = parse_releases(changelog_path.read_text(encoding="utf-8"))
    by_version = {r["version"]: r for r in releases}
    latest_changelog = releases[0]
    existing = load_existing_manifest(out_path)

    if skip_github_check:
        version = latest_changelog["version"]
        existing_assets = (
            existing.get("assets", {})
            if existing and existing.get("version") == version and isinstance(existing.get("assets"), dict)
            else {}
        )
        return _make_manifest(
            version=version,
            published_at=latest_changelog["publishedAt"],
            summary=" ".join(latest_changelog["summary"]),
            assets=_build_local_assets(version, dist_dir, existing_assets),
            channel="beta" if channel == "beta" else "stable",
        )

    rel = (
        published_release
        if published_release is not None
        else fetch_latest_published_release(include_prereleases=(channel == "beta"))
    )
    if rel is not None:
        version = rel["tag_name"].strip().lstrip("vV")
        is_beta = bool(rel.get("prerelease"))
        manifest_channel = "beta" if is_beta else "stable"
        if latest_changelog["version"] != version:
            print(
                f"Note ({channel}): CHANGELOG.md is at v{latest_changelog['version']}, "
                f"but latest published GitHub release is v{version} — advertising v{version}."
            )
        entry = by_version.get(version)
        published_at = entry["publishedAt"] if entry else (rel.get("published_at") or "")[:10]
        summary = " ".join(entry["summary"]) if entry else ""
        existing_assets = (
            existing.get("assets", {})
            if existing and existing.get("version") == version and isinstance(existing.get("assets"), dict)
            else {}
        )
        gh_assets = {
            a["name"]: a
            for a in rel.get("assets", [])
            if isinstance(a, dict) and isinstance(a.get("name"), str)
        }

        assets: dict[str, dict] = {}
        for key, template in ASSET_SPECS:
            name = template.format(version=version)
            gh_asset = gh_assets.get(name)
            if gh_asset is None:
                continue
            url = gh_asset.get("browser_download_url") or f"{RELEASE_BASE_URL}/v{version}/{name}"
            raw_size = gh_asset.get("size")
            gh_size = raw_size if isinstance(raw_size, int) and not isinstance(raw_size, bool) and raw_size > 0 else None
            gh_sha = _parse_github_digest(gh_asset.get("digest"))

            candidate = dist_dir / name
            if gh_sha is not None and gh_size is not None:
                checksum, size = gh_sha, gh_size
            elif candidate.is_file():
                disk_sha, disk_size = sha256_and_size(candidate)
                checksum = gh_sha or disk_sha
                size = gh_size if (gh_size is not None and gh_size == disk_size) else disk_size
            else:
                prev_sha, prev_size = _existing_asset_fallback(existing_assets, key)
                checksum = gh_sha or prev_sha
                size = gh_size or prev_size

            asset_entry: dict = {
                "name": name,
                "url": url,
                "size": size,
                "sha256": checksum,
            }

            deltas: list[dict] = []
            for d_name, d_asset in gh_assets.items():
                m = DELTA_ASSET_RE.match(d_name)
                if not m or m.group("to") != version or m.group("platform") != key:
                    continue
                from_ver = m.group("from")
                kind = DELTA_KIND[key]
                d_url = d_asset.get("browser_download_url") or f"{RELEASE_BASE_URL}/v{version}/{d_name}"
                d_raw_size = d_asset.get("size")
                d_size = d_raw_size if isinstance(d_raw_size, int) and not isinstance(d_raw_size, bool) and d_raw_size > 0 else None
                d_sha = _parse_github_digest(d_asset.get("digest"))
                d_candidate = dist_dir / d_name
                if d_candidate.is_file():
                    if d_sha is None or d_size is None:
                        disk_sha, disk_size = sha256_and_size(d_candidate)
                        d_sha = d_sha or disk_sha
                        d_size = d_size if (d_size is not None and d_size == disk_size) else disk_size
                d_entry: dict = {
                    "fromVersion": from_ver,
                    "kind": kind,
                    "name": d_name,
                    "url": d_url,
                    "size": d_size,
                    "sha256": d_sha,
                }
                if kind == "file":
                    from_sha = (_read_nbd1_from_sha256(d_candidate) if d_candidate.is_file() else None) or _existing_delta_from_sha(
                        existing_assets, key, d_name
                    )
                    if from_sha is not None:
                        d_entry["fromSha256"] = from_sha
                deltas.append(d_entry)
            deltas.sort(key=lambda d: _semver_key(d["fromVersion"]), reverse=True)
            if deltas:
                asset_entry["deltas"] = deltas[:MAX_DELTA_DEPTH]

            assets[key] = asset_entry

        return _make_manifest(
            version=version,
            published_at=published_at,
            summary=summary,
            assets=assets,
            channel=manifest_channel,
        )

    if (
        existing
        and isinstance(existing.get("version"), str)
        and existing["version"].strip()
        and isinstance(existing.get("assets"), dict)
        and existing["assets"]
    ):
        print(f"Warning: GitHub release check failed; preserving existing update.json (v{existing['version']}).")
        return existing

    for entry in releases:
        ver = entry["version"]
        if all((dist_dir / template.format(version=ver)).is_file() for _, template in ASSET_SPECS):
            return _make_manifest(
                version=ver,
                published_at=entry["publishedAt"],
                summary=" ".join(entry["summary"]),
                assets=_build_local_assets(ver, dist_dir, {}),
                channel="beta" if channel == "beta" else "stable",
            )

    raise RuntimeError("Could not fetch published GitHub release and no local complete release exists in dist/.")


def _format_mb(size: int | None) -> str:
    if not size:
        return ""
    mb = round(size / (1024 * 1024))
    return f"{mb} MB" if mb > 0 else f"{max(1, round(size / 1024))} KB"


def sync_download_html(manifest: dict, download_html_path: pathlib.Path) -> None:
    if not download_html_path.is_file():
        return
    ver = manifest.get("version")
    assets = manifest.get("assets")
    if not isinstance(ver, str) or not isinstance(assets, dict):
        return
    seed_assets = {}
    for k in ("mac-apple-silicon", "mac-intel", "windows", "linux-x64", "android"):
        item = assets.get(k)
        if isinstance(item, dict):
            seed_assets[k] = {"name": item.get("name"), "url": item.get("url"), "size": item.get("size")}
    seed_json = json.dumps({"version": ver, "assets": seed_assets}, separators=(",", ":"))
    text = download_html_path.read_text(encoding="utf-8")
    text = re.sub(
        r'<script id="nl-release-seed">[\s\S]*?</script>',
        f'<script id="nl-release-seed">window.__nlRelease={seed_json};</script>',
        text,
        count=1,
    )
    text = re.sub(
        r'(<span class="os-badge" id="release-version">)[^<]*(</span>)',
        rf"\g<1>v{ver}\g<2>",
        text,
        count=1,
    )
    mac = seed_assets.get("mac-apple-silicon") or {}
    if mac.get("url"):
        text = re.sub(
            r'(id="os-primary-cta"[^>]*\bhref=")[^"]*(")',
            rf"\g<1>{mac['url']}\g<2>",
            text,
            count=1,
        )
    if mac.get("name"):
        sz = _format_mb(mac.get("size"))
        meta_txt = f"{mac['name']} · {sz}" if sz else mac["name"]
        text = re.sub(
            r'(<p class="dl-file-meta" id="detected-file-meta">)[^<]*(</p>)',
            rf"\g<1>{meta_txt}\g<2>",
            text,
            count=1,
        )
    row_map = [
        ("mac", seed_assets.get("mac-apple-silicon")),
        ("mac-intel", seed_assets.get("mac-intel")),
        ("win", seed_assets.get("windows")),
        ("linux", seed_assets.get("linux-x64")),
        ("android", seed_assets.get("android")),
    ]
    for dom_key, item in row_map:
        if not item:
            continue
        sz = _format_mb(item.get("size"))
        if sz:
            text = re.sub(
                rf'<span class="dl-row-size(?:\s+is-empty)?" id="size-{re.escape(dom_key)}">[^<]*</span>',
                f'<span class="dl-row-size" id="size-{dom_key}">{sz}</span>',
                text,
                count=1,
            )
        if item.get("url"):
            text = re.sub(
                rf'(id="dl-{re.escape(dom_key)}"[^>]*\bhref=")[^"]*(")',
                rf"\g<1>{item['url']}\g<2>",
                text,
                count=1,
            )
    download_html_path.write_text(text, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description="Build site/update.json and site/update-beta.json from CHANGELOG.md and dist/")
    parser.add_argument("--dist", type=pathlib.Path, default=DEFAULT_DIST, help="Directory with built installers")
    parser.add_argument("--out", type=pathlib.Path, default=None, help="Output manifest JSON path (overrides --channel=both)")
    parser.add_argument("--changelog", type=pathlib.Path, default=DEFAULT_CHANGELOG, help="Path to CHANGELOG.md")
    parser.add_argument(
        "--channel",
        choices=("stable", "beta", "both"),
        default="both",
        help="Which update channel manifest(s) to generate (default: both).",
    )
    parser.add_argument(
        "--skip-github-check",
        action="store_true",
        help="Do not query GitHub Releases; generate manifest directly from the latest CHANGELOG entry and dist/.",
    )
    args = parser.parse_args()

    def write_one(out_path: pathlib.Path, ch: str, sync_dl: bool) -> None:
        manifest = build_manifest(
            args.changelog,
            args.dist,
            out_path,
            skip_github_check=args.skip_github_check,
            channel=ch,
        )
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        if sync_dl:
            sync_download_html(manifest, SITE_DIR / "download" / "index.html")
        present = sum(1 for a in manifest["assets"].values() if a["sha256"] is not None)
        print(f"Wrote {out_path} (v{manifest['version']}, channel={manifest.get('channel', ch)}, {present}/{len(manifest['assets'])} checksums)")

    if args.out is not None:
        ch = "beta" if args.channel == "beta" else "stable"
        write_one(args.out, ch, sync_dl=(args.out.resolve() == DEFAULT_OUT.resolve()))
    else:
        if args.channel in ("stable", "both"):
            write_one(DEFAULT_OUT, "stable", sync_dl=True)
        if args.channel in ("beta", "both"):
            write_one(DEFAULT_BETA_OUT, "beta", sync_dl=False)


if __name__ == "__main__":
    main()
