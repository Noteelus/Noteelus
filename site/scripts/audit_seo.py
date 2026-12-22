#!/usr/bin/env python3
"""Lightweight stdlib SEO auditor for the Noteelus static site.

Checks sitemap coverage, orphan pages, broken internal links, missing meta tags,
duplicate/long titles, and reach files (llms.txt, feed.xml, robots.txt, IndexNow key).
"""

from __future__ import annotations

import argparse
import json
import pathlib
import re
import xml.etree.ElementTree as ET
from html.parser import HTMLParser
from typing import Any

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
BASE_URL = "https://noteelus.github.io"
INDEXNOW_KEY_FILE = "9f4c2a8e1b7d4063a5e8c91f2d6b4701.txt"
SKIP_PATHS = {"/404.html"}
NS = {"sm": "http://www.sitemaps.org/schemas/sitemap/0.9"}


class PageInspector(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.in_title = False
        self.title_parts: list[str] = []
        self.has_desc = False
        self.has_canonical = False
        self.has_og_image = False
        self.has_h1 = False
        self.is_noindex = False
        self.links: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        t = tag.lower()
        ad = {k.lower(): (v or "") for k, v in attrs}
        if t == "title":
            self.in_title = True
        elif t == "h1":
            self.has_h1 = True
        elif t == "meta":
            name = ad.get("name", "").lower()
            prop = ad.get("property", "").lower()
            content = ad.get("content", "").strip()
            if name == "description" and content:
                self.has_desc = True
            elif prop == "og:image" and content:
                self.has_og_image = True
            elif name == "robots" and "noindex" in content.lower():
                self.is_noindex = True
        elif t == "link":
            rel = ad.get("rel", "").lower()
            if "canonical" in rel and ad.get("href", "").strip():
                self.has_canonical = True
        elif t == "a":
            href = ad.get("href", "").strip()
            if href:
                self.links.append(href)

    def handle_endtag(self, tag: str) -> None:
        if tag.lower() == "title":
            self.in_title = False

    def handle_data(self, data: str) -> None:
        if self.in_title:
            self.title_parts.append(data)

    @property
    def title(self) -> str:
        return re.sub(r"\s+", " ", "".join(self.title_parts)).strip()


def html_to_route(site_dir: pathlib.Path, html_path: pathlib.Path) -> str:
    rel = html_path.relative_to(site_dir).as_posix()
    if rel == "index.html":
        return "/"
    if rel.endswith("/index.html"):
        return "/" + rel[: -len("index.html")]
    return "/" + rel


def normalize_internal_href(href: str, current_route: str) -> str | None:
    if not href or href.startswith(("#", "mailto:", "tel:", "javascript:", "data:")):
        return None
    if href.startswith(BASE_URL):
        href = href[len(BASE_URL):] or "/"
    elif re.match(r"^[a-z][a-z0-9+.-]*:", href, re.I) or href.startswith("//"):
        return None

    clean = href.split("#", 1)[0].split("?", 1)[0]
    if not clean:
        return None
    if not clean.startswith("/"):
        base_dir = current_route if current_route.endswith("/") else current_route.rsplit("/", 1)[0] + "/"
        clean = base_dir + clean
    # Normalize dot segments
    parts: list[str] = []
    for seg in clean.split("/"):
        if not seg or seg == ".":
            continue
        if seg == "..":
            if parts:
                parts.pop()
        else:
            parts.append(seg)
    norm = "/" + "/".join(parts)
    if clean.endswith("/") and norm != "/":
        norm += "/"
    return norm


def route_exists(site_dir: pathlib.Path, route: str) -> bool:
    rel = route.lstrip("/")
    if not rel:
        return (site_dir / "index.html").exists()
    target = site_dir / rel
    if target.is_file():
        return True
    if target.is_dir() and (target / "index.html").exists():
        return True
    # Check extensionless route pointing to directory index
    if not rel.endswith("/") and (site_dir / rel / "index.html").exists():
        return True
    return False


def load_sitemap_routes(site_dir: pathlib.Path) -> list[str]:
    sm_path = site_dir / "sitemap.xml"
    if not sm_path.exists():
        return []
    tree = ET.parse(sm_path)
    root = tree.getroot()
    nodes = root.findall(".//sm:loc", NS) or root.findall(".//loc")
    routes: list[str] = []
    for node in nodes:
        txt = (node.text or "").strip()
        if txt.startswith(BASE_URL):
            r = txt[len(BASE_URL):] or "/"
            routes.append(r)
    return routes


def run_audit(site_dir: pathlib.Path | None = None) -> dict[str, Any]:
    root = (site_dir or SITE_DIR).resolve()
    sitemap_routes = load_sitemap_routes(root)
    sitemap_set = set(sitemap_routes)

    html_files = sorted(root.rglob("*.html"))
    indexable_routes: set[str] = set()
    inbound: dict[str, set[str]] = {}
    broken_links: list[str] = []
    broken_seen: set[str] = set()
    missing_meta: list[dict[str, Any]] = []
    titles: dict[str, list[str]] = {}
    long_titles = 0

    for path in html_files:
        rel = path.relative_to(root).as_posix()
        if rel.startswith("stats/") or rel.startswith("dashboard/") or rel.startswith(".github/"):
            continue
        route = html_to_route(root, path)
        if route in SKIP_PATHS:
            continue

        insp = PageInspector()
        try:
            insp.feed(path.read_text(encoding="utf-8", errors="replace"))
        except Exception:
            continue

        if insp.is_noindex:
            continue

        indexable_routes.add(route)
        inbound.setdefault(route, set())

        # Check meta completeness
        missing: list[str] = []
        if not insp.title:
            missing.append("title")
        if not insp.has_desc:
            missing.append("description")
        if not insp.has_canonical:
            missing.append("canonical")
        if not insp.has_og_image:
            missing.append("og:image")
        if not insp.has_h1:
            missing.append("h1")
        if missing:
            missing_meta.append({"page": route, "missing": missing})

        if insp.title:
            titles.setdefault(insp.title, []).append(route)
            if len(insp.title) > 65:
                long_titles += 1

        # Links graph & broken internal link check
        for raw_href in insp.links:
            target = normalize_internal_href(raw_href, route)
            if not target:
                continue
            if target.startswith("/stats") or target.startswith("/dashboard"):
                continue
            if not route_exists(root, target):
                key = f"{route} -> {target}"
                if key not in broken_seen:
                    broken_seen.add(key)
                    broken_links.append(key)
                continue
            # Normalize directory links without trailing slash for inbound matching
            canon = target
            if not canon.endswith("/") and (root / canon.lstrip("/") / "index.html").exists():
                canon = canon + "/"
            if canon != route:
                inbound.setdefault(canon, set()).add(route)

    missing_from_sitemap = sorted(r for r in indexable_routes if r not in sitemap_set)
    orphans = sorted(r for r in sitemap_set if r != "/" and len(inbound.get(r, set())) == 0)
    dup_titles = [
        {"title": t[:80], "pages": ps[:5]}
        for t, ps in titles.items()
        if len(ps) > 1
    ]

    return {
        "pages": len(indexable_routes),
        "sitemapUrls": len(sitemap_routes),
        "missingFromSitemapCount": len(missing_from_sitemap),
        "missingFromSitemap": missing_from_sitemap[:10],
        "orphanCount": len(orphans),
        "orphans": orphans[:10],
        "brokenLinkCount": len(broken_links),
        "brokenLinks": broken_links[:10],
        "missingMetaCount": len(missing_meta),
        "missingMeta": missing_meta[:10],
        "dupTitleCount": len(dup_titles),
        "dupTitles": dup_titles[:5],
        "longTitles": long_titles,
        "hasLlms": (root / "llms.txt").exists(),
        "hasFeed": (root / "feed.xml").exists(),
        "hasIndexNow": (root / INDEXNOW_KEY_FILE).exists(),
        "hasRobots": (root / "robots.txt").exists(),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Audit Noteelus static site SEO.")
    parser.add_argument("--json", action="store_true", help="Output full JSON report.")
    args = parser.parse_args()

    res = run_audit()
    if args.json:
        print(json.dumps(res, indent=2, ensure_ascii=False))
        return 0

    print(f"SEO Audit: {res['pages']} indexable pages | {res['sitemapUrls']} sitemap URLs")
    print(
        f"  Assets: llms.txt={'OK' if res['hasLlms'] else 'MISSING'}, "
        f"feed.xml={'OK' if res['hasFeed'] else 'MISSING'}, "
        f"IndexNow={'OK' if res['hasIndexNow'] else 'MISSING'}, "
        f"robots.txt={'OK' if res['hasRobots'] else 'MISSING'}"
    )
    print(f"  Orphans: {res['orphanCount']} {res['orphans'] or ''}")
    print(f"  Broken internal links: {res['brokenLinkCount']} {res['brokenLinks'] or ''}")
    print(f"  Missing from sitemap: {res['missingFromSitemapCount']} {res['missingFromSitemap'] or ''}")
    print(f"  Missing meta tags: {res['missingMetaCount']}")
    for m in res["missingMeta"]:
        print(f"    - {m['page']}: {', '.join(m['missing'])}")
    print(f"  Duplicate titles: {res['dupTitleCount']} | Titles > 65 chars: {res['longTitles']}")
    for d in res["dupTitles"]:
        print(f"    - \"{d['title']}\" ({', '.join(d['pages'])})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
