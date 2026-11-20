#!/usr/bin/env python3
"""Compiles site/CHANGELOG.md into site/release-notes/index.html using shared Noteelus site styling."""
import datetime
import html
import pathlib
import re

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
CHANGELOG = SITE_DIR / "CHANGELOG.md"
OUT_HTML = SITE_DIR / "release-notes" / "index.html"


def format_day(iso: str) -> str:
    d = datetime.date.fromisoformat(iso)
    return f"{d.strftime('%B')} {d.day}, {d.year}"


BOLD = re.compile(r"\*\*([^*]+)\*\*")
CODE = re.compile(r"`([^`]+)`")
LINK = re.compile(r"\[([^\]]+)\]\((https?://[^)\s]+)\)")


def render_inline(text: str) -> str:
    escaped = html.escape(text)
    escaped = LINK.sub(lambda m: f'<a href="{m.group(2)}" target="_blank" rel="noopener">{m.group(1)}</a>', escaped)
    escaped = BOLD.sub(r"<strong>\1</strong>", escaped)
    escaped = CODE.sub(r"<code>\1</code>", escaped)
    return escaped


def parse_changelog(md_text: str):
    versions = []
    current = None
    for raw in md_text.splitlines():
        line = raw.strip()
        if line.startswith("## "):
            m = re.match(r"## \[([^\]]+)\] - (\d{4}-\d{2}-\d{2})", line)
            current = {"version": m.group(1), "date": m.group(2), "summary": [], "sections": []} if m else None
            if current:
                versions.append(current)
        elif current and line.startswith("### "):
            current["sections"].append((line[4:], []))
        elif current and line.startswith("- ") and current["sections"]:
            current["sections"][-1][1].append(line[2:])
        elif current and line and not current["sections"] and not line.startswith("#"):
            current["summary"].append(line)
    return versions


def build_html(versions) -> str:
    entries = []
    for v in versions:
        summary_html = "".join(f'<p class="summary">{render_inline(s)}</p>' for s in v["summary"])
        sections_html = "".join(
            f"<h3>{html.escape(title)}</h3><ul>"
            + "".join(f"<li>{render_inline(item)}</li>" for item in items)
            + "</ul>"
            for title, items in v["sections"]
        )
        ver = html.escape(v["version"])
        iso = html.escape(v["date"])
        entries.append(
            f'<article class="rel" id="v{ver}">'
            f'<header><h2><a href="#v{ver}">{ver}</a></h2>'
            f'<time datetime="{iso}">{format_day(v["date"])}</time></header>'
            f'<div class="notes">{summary_html}{sections_html}</div>'
            f"</article>"
        )

    body_entries = "\n  ".join(entries)
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Noteelus Release Notes</title>
<meta name="description" content="What is new in each version of Noteelus for macOS, Windows and Android.">
<link rel="canonical" href="https://noteelus.github.io/release-notes/">
<link rel="icon" type="image/png" href="/assets/favicon-64.png">
<link rel="apple-touch-icon" href="/assets/icon-256.png">
<meta property="og:type" content="website">
<meta property="og:site_name" content="Noteelus">
<meta property="og:title" content="Noteelus Release Notes">
<meta property="og:description" content="Every milestone shipped in Noteelus for macOS, Windows and Android.">
<meta property="og:image" content="https://noteelus.github.io/assets/og.png">
<meta property="og:url" content="https://noteelus.github.io/release-notes/">
<link rel="stylesheet" href="/assets/site.css?v=1">
</head>
<body>
<header class="bar">
  <a class="bar-home" href="/" aria-label="Noteelus home">
    <img src="/assets/icon-64.png" width="28" height="28" alt="">
    <span class="wm" role="img" aria-label="Noteelus"></span>
  </a>
  <span class="bar-end">
    <span class="lang-switch" role="group" aria-label="Language">
      <button type="button" data-lang="en" aria-pressed="true">EN</button>
      <button type="button" data-lang="fr" aria-pressed="false">FR</button>
    </span>
    <a class="gh" href="https://github.com/noteelus/noteelus.github.io" aria-label="Noteelus on GitHub" title="Noteelus on GitHub">
      <svg viewBox="0 0 16 16" aria-hidden="true"><path fill="currentColor" d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.013 8.013 0 0016 8c0-4.42-3.58-8-8-8z"/></svg>
    </a>
    <a class="button small" href="/download/" data-i18n="nav.download">Download</a>
  </span>
</header>
<main class="log">
  <h1 data-i18n="rn.title">Release Notes</h1>
  <p class="lede" data-i18n="rn.lede">Every milestone shipped in Noteelus — new features, refinements and fixes.</p>
  {body_entries}
</main>
<footer class="end end-simple">
  <nav class="foot-links">
    <a href="/">Home</a>
    <a href="/download/" data-i18n="nav.download">Download</a>
    <a href="https://github.com/noteelus/noteelus.github.io">GitHub</a>
    <a href="/privacy.html" data-i18n="foot.privacy">Privacy Policy</a>
    <a href="/terms.html" data-i18n="foot.terms">Terms of Use</a>
    <a href="https://github.com/noteelus/noteelus.github.io/issues" data-i18n="foot.issue">Report a bug</a>
  </nav>
  <p class="fine">© 2026 Noteelus · MattAzerty</p>
</footer>
<script src="/assets/i18n.js?v=1"></script>
<script src="/assets/site.js?v=1"></script>
</body>
</html>
"""


def main():
    versions = parse_changelog(CHANGELOG.read_text(encoding="utf-8"))
    OUT_HTML.parent.mkdir(parents=True, exist_ok=True)
    OUT_HTML.write_text(build_html(versions), encoding="utf-8")
    print(f"Wrote {OUT_HTML} ({len(versions)} releases)")


if __name__ == "__main__":
    main()
