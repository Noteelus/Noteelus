#!/usr/bin/env python3
"""Prunes obsolete Noteelus release installers, .zsync files, and .ndelta patches in dist/.

Keeps:
  - installers for the newest N semver releases (default: 4 = latest + 3 delta baselines),
  - .AppImage.zsync and .ndelta files only for the newest release (with delta baselines in kept set).
Never touches subdirectories (e.g. dist/social/) or unversioned files.
Also removes obsolete or duplicated files from tools/installer/cache/prev-releases/.
"""
from __future__ import annotations

import argparse
import pathlib
import re
import sys

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
DEFAULT_DIST = REPO_ROOT / "dist"
DEFAULT_CACHE = REPO_ROOT / "tools" / "installer" / "cache" / "prev-releases"
DEFAULT_KEEP_RELEASES = 4

DELTA_RE = re.compile(
    r"^Noteelus-delta-(?P<from>\d+\.\d+\.\d+)-to-(?P<to>\d+\.\d+\.\d+)-(?:mac-apple-silicon|mac-intel|windows|linux-x64|android)\.ndelta$"
)
RELEASE_ASSET_RE = re.compile(
    r"^Noteelus-(?P<version>\d+\.\d+\.\d+)-(?P<rest>.+)$"
)


def _semver_key(ver: str) -> tuple[int, int, int]:
    a, b, c = ver.split(".")
    return (int(a), int(b), int(c))


def _format_bytes(n: int) -> str:
    if n >= 1_000_000_000:
        return f"{n / 1_000_000_000:.2f} GB"
    return f"{n / 1_000_000:.1f} MB"


def prune_dist(
    dist_dir: pathlib.Path = DEFAULT_DIST,
    cache_dir: pathlib.Path = DEFAULT_CACHE,
    keep_releases: int = DEFAULT_KEEP_RELEASES,
    dry_run: bool = False,
) -> tuple[int, int]:
    """Deletes obsolete release artifacts. Returns (deleted_count, deleted_bytes)."""
    keep_releases = max(1, keep_releases)
    deleted_count = 0
    deleted_bytes = 0
    versions_found: set[str] = set()
    top_files: list[pathlib.Path] = []

    if dist_dir.is_dir():
        for p in sorted(dist_dir.iterdir()):
            if not p.is_file():
                continue
            top_files.append(p)
            m_rel = RELEASE_ASSET_RE.match(p.name)
            if m_rel:
                versions_found.add(m_rel.group("version"))
                continue
            m_delta = DELTA_RE.match(p.name)
            if m_delta:
                versions_found.add(m_delta.group("to"))

    ordered_versions = sorted(versions_found, key=_semver_key, reverse=True)
    newest_version = ordered_versions[0] if ordered_versions else None
    delta_from_versions: set[str] = set()
    if newest_version is not None:
        for p in top_files:
            m_delta = DELTA_RE.match(p.name)
            if m_delta and m_delta.group("to") == newest_version:
                delta_from_versions.add(m_delta.group("from"))

    kept_ordered: list[str] = []
    for candidate in (
        ([newest_version] if newest_version is not None else [])
        + sorted(delta_from_versions, key=_semver_key, reverse=True)
        + ordered_versions
    ):
        if candidate not in kept_ordered:
            kept_ordered.append(candidate)
        if len(kept_ordered) >= keep_releases:
            break
    kept_versions = set(kept_ordered)
    kept_names_in_dist: set[str] = set()

    to_delete: list[pathlib.Path] = []
    for p in top_files:
        m_delta = DELTA_RE.match(p.name)
        if m_delta:
            keep = (
                newest_version is not None
                and m_delta.group("to") == newest_version
                and m_delta.group("from") in kept_versions
            )
            if keep:
                kept_names_in_dist.add(p.name)
            else:
                to_delete.append(p)
            continue

        m_rel = RELEASE_ASSET_RE.match(p.name)
        if m_rel:
            ver = m_rel.group("version")
            rest = m_rel.group("rest")
            if rest.endswith(".zsync"):
                keep = newest_version is not None and ver == newest_version
            else:
                keep = ver in kept_versions
            if keep:
                kept_names_in_dist.add(p.name)
            else:
                to_delete.append(p)

    # Also prune tools/installer/cache/prev-releases/ for versions outside kept set or already in dist/.
    if cache_dir.is_dir():
        for p in sorted(cache_dir.iterdir()):
            if not p.is_file():
                continue
            m_rel = RELEASE_ASSET_RE.match(p.name)
            if not m_rel:
                continue
            ver = m_rel.group("version")
            if ver not in kept_versions or p.name in kept_names_in_dist:
                to_delete.append(p)

    for p in to_delete:
        try:
            sz = p.stat().st_size
        except OSError:
            continue
        if dry_run:
            print(f"[dry-run] delete {p} ({_format_bytes(sz)})")
        else:
            try:
                p.unlink()
            except OSError as exc:
                print(f"Warning: could not delete {p}: {exc}", file=sys.stderr)
                continue
        deleted_count += 1
        deleted_bytes += sz

    action = "Would delete" if dry_run else "Deleted"
    kept_label = ", ".join(f"v{v}" for v in kept_ordered) or "(none)"
    print(f"prune_dist: {action} {deleted_count} file(s) ({_format_bytes(deleted_bytes)}); kept installers for: {kept_label}")
    return deleted_count, deleted_bytes


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Prune obsolete Noteelus release files from dist/ and prev-releases cache.")
    parser.add_argument("--dist", type=pathlib.Path, default=DEFAULT_DIST, help="Path to dist directory")
    parser.add_argument("--cache-dir", type=pathlib.Path, default=DEFAULT_CACHE, help="Path to prev-releases cache directory")
    parser.add_argument("--keep-releases", type=int, default=DEFAULT_KEEP_RELEASES, help=f"Number of recent releases to keep (default: {DEFAULT_KEEP_RELEASES})")
    parser.add_argument("--dry-run", action="store_true", help="Print files that would be removed without deleting them")
    args = parser.parse_args(argv)
    prune_dist(dist_dir=args.dist, cache_dir=args.cache_dir, keep_releases=args.keep_releases, dry_run=args.dry_run)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
