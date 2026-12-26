#!/usr/bin/env python3
"""Compiles site/CHANGELOG.md into an editorial timeline at site/release-notes/index.html."""
import datetime
import html
import pathlib
import re

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
CHANGELOG = SITE_DIR / "CHANGELOG.md"
OUT_HTML = SITE_DIR / "release-notes" / "index.html"
OUT_FEED = SITE_DIR / "feed.xml"
BASE_URL = "https://noteelus.github.io"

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
    version_options = "\n            ".join(
        f'<a class="version-option" role="option" href="#v{html.escape(v["version"])}" '
        f'data-version-opt="v{html.escape(v["version"])}" '
        f'aria-selected="{"true" if idx == 0 else "false"}">'
        f'<span>v{html.escape(v["version"])}</span>'
        f'<span class="version-date">{format_day(v["date"])}</span>'
        f'</a>'
        for idx, v in enumerate(versions)
    )
    latest_ver = f'v{html.escape(versions[0]["version"])}' if versions else ""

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
<meta name="description" content="Recent updates and improvements in Noteelus across desktop and mobile.">
<link rel="canonical" href="https://noteelus.github.io/release-notes/">
<link rel="alternate" type="application/atom+xml" title="Noteelus Releases" href="/feed.xml">
<link rel="icon" type="image/png" href="/assets/favicon-64.png?v=4">
<link rel="apple-touch-icon" href="/assets/icon-256.png?v=4">
<meta property="og:type" content="website">
<meta property="og:site_name" content="Noteelus">
<meta property="og:title" content="Noteelus Release Notes">
<meta property="og:description" content="Recent updates and improvements in Noteelus across desktop and mobile.">
<meta property="og:image" content="https://noteelus.github.io/assets/og.png?v=9">
<script>
(function(){{var r=document.documentElement;try{{var s=localStorage.getItem("noteelus_theme");var d=s==="dark"||(s!=="light"&&window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches);if(d)r.setAttribute("data-theme","dark");}}catch(_){{if(window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches)r.setAttribute("data-theme","dark");}}try{{var nm=function(t){{if(!t)return"";var n=String(t).trim().replace(/_/g,"-").toLowerCase();return n==="zh"||n==="zh-cn"||n.indexOf("zh-hans")===0?"zh-CN":n==="pt"||n==="pt-br"||n.indexOf("pt-br-")===0?"pt-BR":n==="ru"||n.indexOf("ru-")===0?"ru":n==="es"||n.indexOf("es-")===0?"es":n==="fr"||n.indexOf("fr-")===0?"fr":n==="tr"||n.indexOf("tr-")===0?"tr":n==="en"||n.indexOf("en-")===0?"en":"";}};var lg=nm(new URLSearchParams(location.search).get("lang"))||nm(localStorage.getItem("noteelus_lang"));if(!lg){{var ls=navigator.languages&&navigator.languages.length?navigator.languages:[navigator.language||"en"];for(var i=0;i<ls.length&&!lg;i++)lg=nm(ls[i]);}}if(lg&&lg!=="en"){{r.setAttribute("data-initial-lang","en");r.lang=lg;var sc=document.createElement("script");sc.src="/assets/i18n/"+lg+".js?v=20";sc.async=true;sc.setAttribute("data-i18n-bundle",lg);document.head.appendChild(sc);}}}}catch(_){{}}}})();
</script>
<link rel="stylesheet" href="/assets/site.css?v=26">
</head>
<body>

<header class="topbar">
  <div class="topbar-inner">
    <div class="topbar-left">
      <a class="brand" href="/">
        <picture><source type="image/webp" srcset="/assets/icon-64.webp?v=4"><img src="/assets/icon-64.png?v=4" width="28" height="28" decoding="async" alt=""></picture>
        <span>Noteelus</span>
      </a>
      <nav class="topbar-nav" aria-label="Primary">
        <a class="nav-link" href="/guide/" data-i18n-aria="nav.guide" aria-label="Guide" title="Guide">
          <svg class="guide-ico" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2 3.5h4.2A1.8 1.8 0 0 1 8 5.3v7.7a1.5 1.5 0 0 0-1.5-1.3H2V3.5z"/><path d="M14 3.5H9.8A1.8 1.8 0 0 0 8 5.3v7.7a1.5 1.5 0 0 1 1.5-1.3H14V3.5z"/></svg>
          <span data-i18n="nav.guide">Guide</span>
        </a>
        <a class="nav-link" href="/community/" data-i18n-aria="nav.community" aria-label="Community" title="Community">
          <svg class="com-nav-ico" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2.5 3.8A1.8 1.8 0 0 1 4.3 2h7.4a1.8 1.8 0 0 1 1.8 1.8v5.4a1.8 1.8 0 0 1-1.8 1.8H6.6L3.4 13.7V11A1.8 1.8 0 0 1 2.5 9.2V3.8z"/></svg>
          <span data-i18n="nav.community">Community</span>
        </a>
        <a class="nav-link top-coffee" href="https://ko-fi.com/noteelus" target="_blank" rel="noopener noreferrer" data-i18n-aria="foot.coffee" aria-label="Buy me a coffee" title="Buy me a coffee">
          <svg class="coffee-ico" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2.5 5.5h8.5v4.2a3.3 3.3 0 0 1-3.3 3.3H5.8a3.3 3.3 0 0 1-3.3-3.3V5.5z"/><path d="M11 6.5h1.5a1.8 1.8 0 0 1 0 3.6H11"/><path d="M5.2 2.4c0 .9.6 1 .6 1.8M7.8 2.4c0 .9.6 1 .6 1.8"/></svg>
          <span data-coffee-label data-i18n="foot.coffee">Buy me a coffee</span>
        </a>
      </nav>
    </div>
    <div class="tools">
      <button type="button" class="icon-btn icon-only" data-theme-toggle aria-pressed="false" aria-label="Dark" title="Toggle Light / Dark">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><circle cx="8" cy="8" r="3.2"/><path d="M8 1.5v1.3M8 13.2v1.3M1.5 8h1.3M13.2 8h1.3M3.4 3.4l.9.9M11.7 11.7l.9.9M12.6 3.4l-.9.9M4.3 11.7l-.9.9"/></svg>
      </button>
      <div class="lang-menu" data-lang-menu>
        <button type="button" class="lang-trigger" data-lang-trigger aria-haspopup="listbox" aria-expanded="false" aria-label="Language" title="Language">
          <svg class="lang-globe" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true"><circle cx="8" cy="8" r="6.2"/><ellipse cx="8" cy="8" rx="3.1" ry="6.2"/><path d="M2 8h12M2.8 5h10.4M2.8 11h10.4"/></svg>
          <span class="lang-name-full" data-lang-full>English</span>
          <span class="lang-name-short" data-lang-short>EN</span>
          <svg class="lang-caret" viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4.5L6 7.5L9 4.5"/></svg>
        </button>
        <div class="lang-popover" data-lang-popover role="listbox" aria-label="Language" hidden>
          <button type="button" class="lang-option" role="option" data-lang-opt="en" aria-selected="true"><span>English</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="zh-CN" aria-selected="false"><span>简体中文</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="ru" aria-selected="false"><span>Русский</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="es" aria-selected="false"><span>Español</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="pt-BR" aria-selected="false"><span>Português (Brasil)</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="fr" aria-selected="false"><span>Français</span><span class="lang-check" aria-hidden="true">✓</span></button>
          <button type="button" class="lang-option" role="option" data-lang-opt="tr" aria-selected="false"><span>Türkçe</span><span class="lang-check" aria-hidden="true">✓</span></button>
        </div>
      </div>
      <span class="tools-sep" aria-hidden="true"></span>
      <a class="btn small" href="/download/" data-i18n="nav.download">Download</a>
    </div>
  </div>
</header>

<main class="wrap">
  <section class="page-head">
    <h1 data-i18n="rn.h1">Release Notes</h1>
    <p data-i18n="rn.sub">Recent improvements across desktop and mobile.</p>
    <div class="version-jump" data-version-menu>
      <span class="version-jump-label" data-i18n="rn.jump">Jump to version</span>
      <div class="version-menu">
        <button type="button" class="version-trigger" data-version-trigger aria-haspopup="listbox" aria-expanded="false" data-i18n-aria="rn.jump" aria-label="Jump to version">
          <span class="version-trigger-val" data-version-current>{latest_ver}</span>
          <svg class="lang-caret" viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4.5L6 7.5L9 4.5"/></svg>
        </button>
        <div class="version-popover" data-version-popover role="listbox" aria-label="Versions" hidden>
          {version_options}
        </div>
      </div>
    </div>
  </section>

  <section class="releases-list">
    {timeline_html}
  </section>
</main>

<footer class="site-footer">
  <nav class="foot-links">
    <a href="/guide/" data-i18n="nav.guide">Guide</a>
    <a href="/community/" data-i18n="nav.community">Community</a>
    <a href="/download/" data-i18n="nav.download">Download</a>
    <a href="/release-notes/" data-i18n="nav.updates">Updates</a>
    <a href="/feed.xml">RSS</a>
    <a href="/privacy.html" data-i18n="foot.priv">Privacy Policy</a>
    <a href="/terms.html" data-i18n="foot.terms">Terms of Use</a>
    <a href="/THIRD_PARTY_NOTICES.md" data-i18n="foot.notices">Third-Party Notices</a>
    <a href="https://github.com/Noteelus/noteelus.github.io">GitHub</a>
    <a class="coffee-link" href="https://ko-fi.com/noteelus" target="_blank" rel="noopener noreferrer"><svg class="coffee-ico" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M2.5 5.5h8.5v4.2a3.3 3.3 0 0 1-3.3 3.3H5.8a3.3 3.3 0 0 1-3.3-3.3V5.5z"/><path d="M11 6.5h1.5a1.8 1.8 0 0 1 0 3.6H11"/><path d="M5.2 2.4c0 .9.6 1 .6 1.8M7.8 2.4c0 .9.6 1 .6 1.8"/></svg><span data-i18n="foot.coffee">Buy me a coffee</span></a>
    <a href="mailto:noteelus-support@googlegroups.com">noteelus-support@googlegroups.com</a>
  </nav>
  <div>© 2026 Noteelus</div>
</footer>

<script src="/assets/i18n.js?v=20" defer></script>
<script src="/assets/site.js?v=22" defer></script>
</body>
</html>
"""


def build_atom_feed(versions) -> str:
    latest = versions[:25]
    updated_iso = f"{latest[0]['date']}T00:00:00Z" if latest else datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    entries = []
    for v in latest:
        ver = html.escape(v["version"])
        url = f"{BASE_URL}/release-notes/#v{ver}"
        dt_iso = f"{v['date']}T00:00:00Z"
        summary_parts = list(v.get("summary") or [])
        for sec_name, bullets in v.get("sections") or []:
            if bullets:
                summary_parts.append(f"{sec_name}: " + "; ".join(bullets[:5]))
        summary_txt = re.sub(r"\*\*([^*]+)\*\*", r"\1", " ".join(summary_parts))
        summary_txt = re.sub(r"`([^`]+)`", r"\1", summary_txt)
        summary_txt = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", summary_txt).strip()[:600]
        if not summary_txt:
            summary_txt = f"Noteelus v{v['version']} release."
        entries.append(
            f"""  <entry>
    <id>{url}</id>
    <title>Noteelus v{ver}</title>
    <updated>{dt_iso}</updated>
    <link rel="alternate" href="{url}"/>
    <summary type="text">{html.escape(summary_txt)}</summary>
  </entry>"""
        )
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<feed xmlns="http://www.w3.org/2005/Atom">\n'
        '  <title>Noteelus Releases</title>\n'
        f'  <subtitle>Desktop and mobile updates for Noteelus.</subtitle>\n'
        f'  <id>{BASE_URL}/release-notes/</id>\n'
        f'  <link rel="alternate" href="{BASE_URL}/release-notes/"/>\n'
        f'  <link rel="self" type="application/atom+xml" href="{BASE_URL}/feed.xml"/>\n'
        f'  <updated>{updated_iso}</updated>\n'
        '  <author><name>Noteelus</name></author>\n'
        + "\n".join(entries)
        + "\n</feed>\n"
    )


def main():
    versions = parse_changelog(CHANGELOG.read_text(encoding="utf-8"))
    OUT_HTML.parent.mkdir(parents=True, exist_ok=True)
    OUT_HTML.write_text(build_html(versions), encoding="utf-8")
    OUT_FEED.write_text(build_atom_feed(versions), encoding="utf-8")
    print(f"Wrote {OUT_HTML} ({len(versions)} releases) and {OUT_FEED}")


if __name__ == "__main__":
    main()
