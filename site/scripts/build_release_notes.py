#!/usr/bin/env python3
"""Compiles site/CHANGELOG.md into an editorial timeline at site/release-notes/index.html."""
import datetime
import html
import pathlib
import re

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
CHANGELOG = SITE_DIR / "CHANGELOG.md"
OUT_HTML = SITE_DIR / "release-notes" / "index.html"

BOLD = re.compile(r"\*\*([^*]+)\*\*")
CODE = re.compile(r"`([^`]+)`")
LINK = re.compile(r"\[([^\]]+)\]\((https?://[^)\s]+)\)")


def format_day(iso: str) -> str:
    d = datetime.date.fromisoformat(iso)
    return f"{d.strftime('%b')} {d.day}, {d.year}"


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
    jump_pills = " ".join(
        f'<a href="#v{html.escape(v["version"])}">v{html.escape(v["version"])}</a>' for v in versions
    )

    items = []
    for v in versions:
        ver = html.escape(v["version"])
        iso = html.escape(v["date"])
        summary_html = "".join(f'<p class="summary">{render_inline(s)}</p>' for s in v["summary"])
        sections_html = "".join(
            f"<h3>{html.escape(title)}</h3><ul>"
            + "".join(f"<li>{render_inline(item)}</li>" for item in rows)
            + "</ul>"
            for title, rows in v["sections"]
        )
        items.append(
            f'<article class="rel-item" id="v{ver}">'
            f'<div class="rel-item-head">'
            f'<h2><a href="#v{ver}">v{ver}</a></h2>'
            f'<time datetime="{iso}">{format_day(v["date"])}</time>'
            f'</div>'
            f'{summary_html}{sections_html}'
            f'</article>'
        )

    timeline_html = "\n    ".join(items)
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Noteelus Release Notes</title>
<meta name="description" content="Milestone changelog for Noteelus across macOS, Windows and Android.">
<link rel="canonical" href="https://noteelus.github.io/release-notes/">
<link rel="icon" type="image/png" href="/assets/favicon-64.png">
<link rel="apple-touch-icon" href="/assets/icon-256.png">
<meta property="og:type" content="website">
<meta property="og:site_name" content="Noteelus">
<meta property="og:title" content="Noteelus Release Notes">
<meta property="og:description" content="Milestone changelog for Noteelus across macOS, Windows and Android.">
<meta property="og:image" content="https://noteelus.github.io/assets/og.png">
<link rel="stylesheet" href="/assets/site.css?v=2">
</head>
<body>

<header class="topbar">
  <div class="topbar-inner">
    <a class="brand-lockup" href="/">
      <img src="/assets/icon-64.png" width="28" height="28" alt="">
      <span>Noteelus</span>
    </a>
    <nav class="nav-links" aria-label="Sections">
      <a href="/#ch-syntax" data-i18n="nav.syntax">Syntax</a>
      <a href="/#ch-maps" data-i18n="nav.maps">Maps</a>
      <a href="/#ch-spaces" data-i18n="nav.spaces">Spaces</a>
      <a href="/release-notes/" aria-current="page" data-i18n="nav.releases">Releases</a>
    </nav>
    <div class="nav-tools">
      <button type="button" class="icon-btn" data-theme-toggle aria-pressed="false" title="Toggle Dark Ink / Light Paper">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><circle cx="8" cy="8" r="3.2"/><path d="M8 1.5v1.3M8 13.2v1.3M1.5 8h1.3M13.2 8h1.3M3.4 3.4l.9.9M11.7 11.7l.9.9M12.6 3.4l-.9.9M4.3 11.7l-.9.9"/></svg>
        <span data-theme-label>Dark</span>
      </button>
      <div class="lang-toggle" role="group" aria-label="Language">
        <button type="button" data-lang="en" aria-pressed="true">EN</button>
        <button type="button" data-lang="fr" aria-pressed="false">FR</button>
      </div>
      <a class="btn small" href="/download/" data-i18n="nav.download">Download</a>
    </div>
  </div>
</header>

<main class="wrap">
  <section class="page-head">
    <span class="mono" style="font-size:12px;color:var(--coral);font-weight:600">CHANGELOG</span>
    <h1 data-i18n="rn.h1">Release Notes</h1>
    <p data-i18n="rn.sub">Milestone history of Noteelus across desktop and mobile.</p>
    <nav class="jump-pills" aria-label="Versions">{jump_pills}</nav>
  </section>

  <section class="timeline">
    {timeline_html}
  </section>
</main>

<footer class="wrap colophon">
  <div>
    <a class="brand-lockup" href="/">
      <img src="/assets/icon-64.png" width="26" height="26" alt="">
      <span>Noteelus</span>
    </a>
    <p class="colophon-note">Plain-text Markdown notes with live formulas, offline cartography &amp; encrypted vaults.</p>
  </div>
  <div>
    <h4>Product</h4>
    <a href="/">Home</a>
    <a href="/download/" data-i18n="nav.download">Download</a>
  </div>
  <div>
    <h4>Legal &amp; Source</h4>
    <a href="https://github.com/Noteelus/noteelus.github.io">GitHub</a>
    <a href="/privacy.html">Privacy Policy</a>
    <a href="/terms.html">Terms of Use</a>
  </div>
  <div>
    <h4>Support</h4>
    <a href="https://github.com/Noteelus/noteelus.github.io/issues">Report a bug</a>
    <a href="mailto:noteelus-support@googlegroups.com">noteelus-support@googlegroups.com</a>
  </div>
  <p class="colophon-copy">© 2026 Noteelus · Independent software by MattAzerty.</p>
</footer>

<script src="/assets/i18n.js?v=2"></script>
<script src="/assets/site.js?v=2"></script>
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
