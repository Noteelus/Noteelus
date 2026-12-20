#!/usr/bin/env python3
"""Notifies IndexNow (Bing, ChatGPT Search, Yandex, Seznam, Naver) of all sitemap URLs."""

from __future__ import annotations

import argparse
import json
import pathlib
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
SITEMAP_PATH = SITE_DIR / "sitemap.xml"
HOST = "noteelus.github.io"
INDEXNOW_KEY = "9f4c2a8e1b7d4063a5e8c91f2d6b4701"
KEY_LOCATION = f"https://{HOST}/{INDEXNOW_KEY}.txt"
ENDPOINT = "https://api.indexnow.org/indexnow"
NS = {"sm": "http://www.sitemaps.org/schemas/sitemap/0.9"}


def extract_urls(sitemap_path: pathlib.Path) -> list[str]:
    if not sitemap_path.exists():
        return []
    tree = ET.parse(sitemap_path)
    root = tree.getroot()
    urls: list[str] = []
    for loc in root.findall(".//sm:loc", NS):
        txt = (loc.text or "").strip()
        if txt.startswith(f"https://{HOST}/"):
            urls.append(txt)
    if not urls:
        for loc in root.findall(".//loc"):
            txt = (loc.text or "").strip()
            if txt.startswith(f"https://{HOST}/"):
                urls.append(txt)
    return urls[:10000]


def main() -> int:
    parser = argparse.ArgumentParser(description="Ping IndexNow with sitemap URLs.")
    parser.add_argument("--dry-run", action="store_true", help="Print payload count without sending HTTP request.")
    args = parser.parse_args()

    urls = extract_urls(SITEMAP_PATH)
    if not urls:
        print("IndexNow: no sitemap URLs found, skipping.")
        return 0

    payload = {
        "host": HOST,
        "key": INDEXNOW_KEY,
        "keyLocation": KEY_LOCATION,
        "urlList": urls,
    }
    if args.dry_run:
        print(f"IndexNow dry-run: would submit {len(urls)} URLs to {ENDPOINT} (keyLocation={KEY_LOCATION})")
        return 0

    data = json.dumps(payload, separators=(",", ":")).encode("utf-8")
    req = urllib.request.Request(
        ENDPOINT,
        data=data,
        headers={
            "Content-Type": "application/json; charset=utf-8",
            "User-Agent": "Noteelus-IndexNow/1.0 (+https://noteelus.github.io/)",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            print(f"IndexNow: submitted {len(urls)} URLs -> HTTP {resp.status}")
    except urllib.error.HTTPError as e:
        print(f"IndexNow: HTTP {e.code} ({e.reason}) for {len(urls)} URLs", file=sys.stderr)
    except Exception as e:
        print(f"IndexNow: skipped due to error: {e}", file=sys.stderr)
    # Never fail deploys on transient IndexNow responses.
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
