#!/usr/bin/env python3
"""Minifies CSS, JS, and HTML JSON-LD blocks in-place when building the GitHub Pages artifact.

Intended to run inside the ephemeral CI checkout right before actions/upload-pages-artifact so
source files in git remain readable and human-editable while production serves minified assets.
"""
import json
import pathlib
import re

import rcssmin
import rjsmin

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
JSONLD_RE = re.compile(
    r'(<script\s+type="application/ld\+json">\s*)([\s\S]*?)(\s*</script>)',
    re.IGNORECASE,
)


def _compact_jsonld(match: re.Match[str]) -> str:
    prefix, raw, suffix = match.groups()
    try:
        data = json.loads(raw)
        compact = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        return f'<script type="application/ld+json">{compact}</script>'
    except Exception:
        return match.group(0)


def main() -> None:
    saved = 0
    for css in sorted(SITE_DIR.rglob("*.css")):
        if "anywhere" in css.relative_to(SITE_DIR).parts:
            continue
        orig = css.read_text(encoding="utf-8")
        mini = rcssmin.cssmin(orig)
        css.write_text(mini, encoding="utf-8")
        saved += len(orig.encode("utf-8")) - len(mini.encode("utf-8"))

    for js in sorted(SITE_DIR.rglob("*.js")):
        if "anywhere" in js.relative_to(SITE_DIR).parts:
            continue
        orig = js.read_text(encoding="utf-8")
        mini = rjsmin.jsmin(orig)
        js.write_text(mini, encoding="utf-8")
        saved += len(orig.encode("utf-8")) - len(mini.encode("utf-8"))

    for html_path in sorted(SITE_DIR.rglob("*.html")):
        if "anywhere" in html_path.relative_to(SITE_DIR).parts:
            continue
        orig = html_path.read_text(encoding="utf-8")
        updated = JSONLD_RE.sub(_compact_jsonld, orig)
        if updated != orig:
            html_path.write_text(updated, encoding="utf-8")
            saved += len(orig.encode("utf-8")) - len(updated.encode("utf-8"))

    print(f"Minified Pages distribution assets (saved {saved // 1024} KB uncompressed).")


if __name__ == "__main__":
    main()
