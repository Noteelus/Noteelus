#!/usr/bin/env python3
"""Compiles site/guide-src/ into static HTML pages and search-index.json under site/guide/."""
import html
import json
import pathlib
import re
import shutil
import sys

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
GUIDE_SRC = SITE_DIR / "guide-src"
PAGES_DIR = GUIDE_SRC / "pages"
NAV_JSON = GUIDE_SRC / "nav.json"
OUT_DIR = SITE_DIR / "guide"
SITEMAP_XML = SITE_DIR / "sitemap.xml"

BASE_URL = "https://noteelus.github.io"
ASSET_VERSION = "18"

CALLOUT_META = {
    "tip": (
        "Tip",
        '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8a4.2 4.2 0 0 0-2.5 7.6c.4.3.7.8.7 1.3v.6h3.6v-.6c0-.5.3-1 .7-1.3A4.2 4.2 0 0 0 8 1.8z"/><path d="M6.4 13.5h3.2"/></svg>',
    ),
    "note": (
        "Note",
        '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.2"/><path d="M8 7.2v3.6M8 4.9h.01"/></svg>',
    ),
    "important": (
        "Important",
        '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8L14.2 13H1.8L8 1.8z"/><path d="M8 6.2v3.4M8 11.4h.01"/></svg>',
    ),
    "warning": (
        "Heads up",
        '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8L14.2 13H1.8L8 1.8z"/><path d="M8 6.2v3.4M8 11.4h.01"/></svg>',
    ),
}

ATTR_RE = re.compile(r'([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"')
LINK_RE = re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)")
BOLD_RE = re.compile(r"\*\*([^*]+)\*\*")
STRIKE_RE = re.compile(r"~~([^~]+)~~")
ITALIC_RE = re.compile(r"(?<!\*)\*([^*]+)\*(?!\*)")
KBD_RE = re.compile(r"\[\[(.+?\]?)\]\]")
NOTEE_SPAN_RE = re.compile(r":(red|green|blue|hl|u)\[([^\]]+)\]")
VAR_RE = re.compile(r"^::var(?:-ro|-edit-int)?\[([^\]]+)\]\{([^}]+)\}\s*$")


def slugify(text: str, used: set[str]) -> str:
    clean = re.sub(r"<[^>]+>", "", text)
    clean = re.sub(r"[^a-zA-Z0-9]+", "-", clean.lower()).strip("-") or "section"
    candidate = clean
    idx = 2
    while candidate in used:
        candidate = f"{clean}-{idx}"
        idx += 1
    used.add(candidate)
    return candidate


def parse_attrs(raw: str) -> dict[str, str]:
    return {k: v for k, v in ATTR_RE.findall(raw)}


def check_asset(url_path: str, warnings: list[str], source_name: str) -> None:
    if not url_path or not url_path.startswith("/assets/"):
        return
    clean = url_path.split("?", 1)[0].lstrip("/")
    target = SITE_DIR / clean
    if not target.exists():
        warnings.append(f"{source_name}: missing asset {url_path} ({target})")


def render_inline(text: str, preview_mode: bool = False) -> str:
    placeholders: list[str] = []

    def stash(html_frag: str) -> str:
        token = f"\x00PH{len(placeholders)}\x00"
        placeholders.append(html_frag)
        return token

    def repl_code(m: re.Match) -> str:
        return stash(f"<code>{html.escape(m.group(1))}</code>")

    work = re.sub(r"`([^`]+)`", repl_code, text)

    def repl_kbd(m: re.Match) -> str:
        return stash(f"<kbd>{html.escape(m.group(1))}</kbd>")

    work = KBD_RE.sub(repl_kbd, work)

    def repl_link(m: re.Match) -> str:
        label = render_inline(m.group(1), preview_mode=preview_mode)
        href = m.group(2)
        safe_href = html.escape(href, quote=True)
        if href.startswith("http://") or href.startswith("https://"):
            return stash(f'<a href="{safe_href}" target="_blank" rel="noopener noreferrer">{label}</a>')
        return stash(f'<a href="{safe_href}">{label}</a>')

    work = LINK_RE.sub(repl_link, work)
    work = html.escape(work)

    if preview_mode:
        work = work.replace("-&gt;", "→")
        work = NOTEE_SPAN_RE.sub(
            lambda m: f'<span class="n-{m.group(1)}">{m.group(2)}</span>',
            work,
        )

    work = BOLD_RE.sub(r"<strong>\1</strong>", work)
    work = STRIKE_RE.sub(r"<del>\1</del>", work)
    work = ITALIC_RE.sub(r"<em>\1</em>", work)

    for idx, frag in enumerate(placeholders):
        work = work.replace(f"\x00PH{idx}\x00", frag)
    return work


def is_table_sep(line: str) -> bool:
    stripped = line.strip()
    if not stripped.startswith("|"):
        return False
    cells = [c.strip() for c in stripped.strip("|").split("|")]
    return bool(cells) and all(re.match(r"^:?-{2,}:?$", c) for c in cells)


def split_table_row(line: str) -> list[str]:
    stripped = line.strip().strip("|")
    return [c.strip() for c in stripped.split("|")]


def render_table(lines: list[str], preview_mode: bool = False) -> str:
    headers = split_table_row(lines[0])
    aligns: list[str] = []
    for sep in split_table_row(lines[1]):
        if sep.startswith(":") and sep.endswith(":"):
            aligns.append("center")
        elif sep.endswith(":"):
            aligns.append("right")
        else:
            aligns.append("left")

    thead = "".join(
        f'<th style="text-align:{aligns[i] if i < len(aligns) else "left"}">{render_inline(h, preview_mode=preview_mode)}</th>'
        for i, h in enumerate(headers)
    )
    rows_html: list[str] = []
    for raw in lines[2:]:
        cells = split_table_row(raw)
        tds: list[str] = []
        for i, cell in enumerate(cells):
            align = aligns[i] if i < len(aligns) else "left"
            cls_attr = ""
            content = cell
            if preview_mode:
                bg_m = re.search(r"\{bg=(green|red|blue)\}\s*$", content)
                if bg_m:
                    cls_attr = f' class="n-bg-{bg_m.group(1)}"'
                    content = content[: bg_m.start()].rstrip()
            tds.append(f'<td{cls_attr} style="text-align:{align}">{render_inline(content, preview_mode=preview_mode)}</td>')
        rows_html.append(f"<tr>{''.join(tds)}</tr>")

    return (
        '<div class="table-scroll"><table>'
        f"<thead><tr>{thead}</tr></thead>"
        f"<tbody>{''.join(rows_html)}</tbody>"
        "</table></div>"
    )


def render_blocks(
    md_text: str,
    *,
    source_name: str,
    warnings: list[str],
    preview_mode: bool = False,
    extract_h1: bool = False,
):
    lines = md_text.splitlines()
    n = len(lines)
    i = 0
    out: list[str] = []
    toc: list[dict] = []
    used_ids: set[str] = set()
    page_h1: str | None = None
    plain_chunks: list[str] = []

    while i < n:
        line = lines[i]
        stripped = line.strip()

        if not stripped:
            i += 1
            continue

        # 1. H1 / H2 / H3
        if extract_h1 and line.startswith("# ") and page_h1 is None:
            page_h1 = line[2:].strip()
            plain_chunks.append(page_h1)
            i += 1
            continue

        if line.startswith("## ") or line.startswith("### "):
            level = 2 if line.startswith("## ") else 3
            raw_title = line[level + 1 :].strip()
            anchor_id = slugify(raw_title, used_ids)
            plain_chunks.append(raw_title)
            if not preview_mode:
                toc_label = re.sub(r"`([^`]+)`", r"\1", raw_title)
                toc_label = re.sub(r"\*\*([^*]+)\*\*", r"\1", toc_label)
                toc_label = re.sub(r"\*([^*]+)\*", r"\1", toc_label)
                toc.append({"level": level, "id": anchor_id, "text": toc_label})
            title_html = render_inline(raw_title, preview_mode=preview_mode)
            if preview_mode:
                out.append(f"<h{level + 1}>{title_html}</h{level + 1}>")
            else:
                out.append(
                    f'<h{level} id="{anchor_id}">{title_html}'
                    f'<a class="guide-anchor" href="#{anchor_id}" aria-label="Link to {html.escape(raw_title, quote=True)}">#</a>'
                    f"</h{level}>"
                )
            i += 1
            continue

        # 2. Horizontal rule
        if stripped == "---":
            out.append("<hr>")
            i += 1
            continue

        # 3. Fenced code block (supports 3+ backticks so nested ``` blocks stay intact)
        fence_m = re.match(r"^(`{3,})(.*)$", stripped)
        if fence_m:
            fence_len = len(fence_m.group(1))
            lang = fence_m.group(2).strip()
            close_re = re.compile(rf"^`{{{fence_len},}}\s*$")
            i += 1
            code_lines: list[str] = []
            while i < n and not close_re.match(lines[i].strip()):
                code_lines.append(lines[i])
                i += 1
            if i < n:
                i += 1
            code_str = "\n".join(code_lines)
            plain_chunks.append(code_str)
            lang_badge = html.escape(lang or "text")
            out.append(
                '<div class="code-wrap">'
                '<div class="code-head">'
                f'<span class="code-lang">{lang_badge}</span>'
                '<button type="button" class="code-copy" data-copy-btn>Copy</button>'
                "</div>"
                f"<pre><code>{html.escape(code_str)}</code></pre>"
                "</div>"
            )
            continue

        # 4. :::example[Title] ... ---result--- ... :::
        if stripped.startswith(":::example"):
            title_m = re.match(r"^:::example(?:\[([^\]]+)\])?\s*$", stripped)
            ex_title = title_m.group(1) if title_m and title_m.group(1) else "Live example"
            i += 1
            inner: list[str] = []
            while i < n and lines[i].strip() != ":::":
                inner.append(lines[i])
                i += 1
            if i < n:
                i += 1
            if "---result---" in [l.strip() for l in inner]:
                split_at = [l.strip() for l in inner].index("---result---")
                src_text = "\n".join(inner[:split_at]).strip()
                res_text = "\n".join(inner[split_at + 1 :]).strip()
            else:
                src_text = "\n".join(inner).strip()
                res_text = src_text
            res_html, _, _, res_plain = render_blocks(
                res_text, source_name=source_name, warnings=warnings, preview_mode=True, extract_h1=False
            )
            plain_chunks.append(ex_title + " " + res_plain)
            out.append(
                '<div class="example-split">'
                f'<div class="example-split-head"><span>{html.escape(ex_title)}</span></div>'
                '<div class="example-split-grid">'
                '<div class="example-pane-source">'
                '<div class="example-pane-label"><span>What you type</span>'
                '<button type="button" class="code-copy" data-copy-btn>Copy</button></div>'
                f"<pre><code>{html.escape(src_text)}</code></pre>"
                "</div>"
                '<div class="example-pane-result">'
                '<div class="example-pane-label"><span>What you see</span></div>'
                f'<div class="example-result-body">{res_html}</div>'
                "</div>"
                "</div>"
                "</div>"
            )
            continue

        # 5. :::cards ... :::
        if stripped == ":::cards":
            i += 1
            cards_html: list[str] = []
            while i < n and lines[i].strip() != ":::":
                row = lines[i].strip()
                i += 1
                if not row:
                    continue
                if row.startswith("- "):
                    row = row[2:].strip()
                parts = [p.strip() for p in row.split("|", 1)]
                m = LINK_RE.match(parts[0])
                if m:
                    title = html.escape(m.group(1))
                    href = html.escape(m.group(2), quote=True)
                    desc = html.escape(parts[1]) if len(parts) > 1 else ""
                    plain_chunks.append(f"{m.group(1)} {desc}")
                    cards_html.append(
                        f'<a class="guide-card" href="{href}">'
                        f'<span class="guide-card-title">{title}</span>'
                        f'<span class="guide-card-desc">{desc}</span>'
                        "</a>"
                    )
            if i < n:
                i += 1
            out.append(f'<div class="guide-cards">{"".join(cards_html)}</div>')
            continue

        # 6. ::media{...}
        if stripped.startswith("::media{") and stripped.endswith("}"):
            attrs = parse_attrs(stripped[len("::media{") : -1])
            light = attrs.get("light", "")
            dark = attrs.get("dark", light)
            alt = html.escape(attrs.get("alt", ""), quote=True)
            caption = attrs.get("caption", "")
            check_asset(light, warnings, source_name)
            check_asset(dark, warnings, source_name)
            cap_html = f"<figcaption>{render_inline(caption)}</figcaption>" if caption else ""
            if caption:
                plain_chunks.append(caption)
            out.append(
                '<figure class="guide-figure">'
                '<div class="frame">'
                f'<img class="theme-light" src="{html.escape(light, quote=True)}" loading="lazy" alt="{alt}">'
                f'<img class="theme-dark" src="{html.escape(dark, quote=True)}" loading="lazy" alt="{alt}">'
                "</div>"
                f"{cap_html}"
                "</figure>"
            )
            i += 1
            continue

        # 7. ::video{...}
        if stripped.startswith("::video{") and stripped.endswith("}"):
            attrs = parse_attrs(stripped[len("::video{") : -1])
            light = attrs.get("light", "")
            dark = attrs.get("dark", light)
            p_light = attrs.get("poster-light", "")
            p_dark = attrs.get("poster-dark", p_light)
            alt = html.escape(attrs.get("alt", ""), quote=True)
            caption = attrs.get("caption", "")
            for p in (light, dark, p_light, p_dark):
                check_asset(p, warnings, source_name)
            cap_html = f"<figcaption>{render_inline(caption)}</figcaption>" if caption else ""
            if caption:
                plain_chunks.append(caption)
            out.append(
                '<figure class="guide-figure">'
                '<div class="frame">'
                f'<video src="{html.escape(light, quote=True)}" poster="{html.escape(p_light, quote=True)}" '
                f'data-src-light="{html.escape(light, quote=True)}" data-src-dark="{html.escape(dark, quote=True)}" '
                f'data-poster-light="{html.escape(p_light, quote=True)}" data-poster-dark="{html.escape(p_dark, quote=True)}" '
                f'muted loop playsinline preload="none" aria-label="{alt}"></video>'
                "</div>"
                f"{cap_html}"
                "</figure>"
            )
            i += 1
            continue

        # 8. Preview-only ::var pill
        if preview_mode and VAR_RE.match(stripped):
            vm = VAR_RE.match(stripped)
            assert vm is not None
            label = vm.group(1)
            body_kv = vm.group(2)
            val_m = re.search(r"=\s*(.+)$", body_kv)
            val = val_m.group(1).strip().strip('"') if val_m else ""
            if "options=" in val:
                val = val.split("options=", 1)[0].strip().strip('"')
            out.append(
                '<div class="n-var">'
                f'<span class="n-var-label">{html.escape(label)}</span>'
                f'<span class="n-var-val">{html.escape(val)}</span>'
                "</div>"
            )
            i += 1
            continue

        # 9. Blockquotes & Callouts
        if stripped.startswith(">"):
            q_lines: list[str] = []
            while i < n and lines[i].strip().startswith(">"):
                q_lines.append(re.sub(r"^>\s?", "", lines[i].strip()))
                i += 1
            first = q_lines[0] if q_lines else ""
            cm = re.match(r"^\[!(tip|note|important|warning)\]\s*(.*)$", first, re.IGNORECASE)
            if cm:
                kind = cm.group(1).lower()
                default_title, icon_svg = CALLOUT_META[kind]
                title = cm.group(2).strip() or default_title
                body_lines = q_lines[1:]
                body_html = "".join(f"<p>{render_inline(l, preview_mode=preview_mode)}</p>" for l in body_lines if l.strip())
                plain_chunks.append(title + " " + " ".join(body_lines))
                out.append(
                    f'<aside class="callout is-{kind}">'
                    f'<div class="callout-title">{icon_svg}<span>{html.escape(title)}</span></div>'
                    f"{body_html}"
                    "</aside>"
                )
            else:
                body = " ".join(q_lines)
                plain_chunks.append(body)
                out.append(f"<blockquote><p>{render_inline(body, preview_mode=preview_mode)}</p></blockquote>")
            continue

        # 10. Pipe tables
        if stripped.startswith("|") and i + 1 < n and is_table_sep(lines[i + 1]):
            t_lines: list[str] = [lines[i], lines[i + 1]]
            i += 2
            while i < n and lines[i].strip().startswith("|"):
                t_lines.append(lines[i])
                i += 1
            plain_chunks.append(" ".join(t_lines))
            out.append(render_table(t_lines, preview_mode=preview_mode))
            continue

        # 11. Lists (bullet, checklist, numbered)
        if re.match(r"^(?:- |\* |\d+\. )", stripped):
            is_ordered = bool(re.match(r"^\d+\. ", stripped))
            items: list[tuple[str, bool | None]] = []
            while i < n:
                cur = lines[i].strip()
                if is_ordered:
                    m = re.match(r"^\d+\.\s+(.*)$", cur)
                    if not m:
                        break
                    items.append((m.group(1), None))
                else:
                    m = re.match(r"^[-*]\s+(.*)$", cur)
                    if not m:
                        break
                    txt = m.group(1)
                    chk = re.match(r"^\[(x|X| )\]\s+(.*)$", txt)
                    if chk:
                        items.append((chk.group(2), chk.group(1).lower() == "x"))
                    else:
                        items.append((txt, None))
                i += 1
            plain_chunks.extend(item[0] for item in items)
            has_checks = any(item[1] is not None for item in items)
            if has_checks:
                lis = "".join(
                    f'<li><span class="guide-check-box{" is-checked" if checked else ""}" aria-hidden="true">{"✓" if checked else ""}</span>'
                    f'<span>{render_inline(txt, preview_mode=preview_mode)}</span></li>'
                    for txt, checked in items
                )
                out.append(f'<ul class="guide-checklist">{lis}</ul>')
            else:
                tag = "ol" if is_ordered else "ul"
                lis = "".join(f"<li>{render_inline(txt, preview_mode=preview_mode)}</li>" for txt, _ in items)
                out.append(f"<{tag}>{lis}</{tag}>")
            continue

        # 12. Paragraph
        p_lines: list[str] = []
        while i < n:
            cur = lines[i].strip()
            if (
                not cur
                or cur == "---"
                or cur.startswith("#")
                or cur.startswith("```")
                or cur.startswith(":::")
                or cur.startswith("::media{")
                or cur.startswith("::video{")
                or cur.startswith(">")
                or (cur.startswith("|") and i + 1 < n and is_table_sep(lines[i + 1]))
                or re.match(r"^(?:- |\* |\d+\. )", cur)
                or (preview_mode and VAR_RE.match(cur))
            ):
                break
            p_lines.append(cur)
            i += 1
        para = " ".join(p_lines)
        plain_chunks.append(para)
        out.append(f"<p>{render_inline(para, preview_mode=preview_mode)}</p>")

    plain_text = re.sub(r"\s+", " ", re.sub(r"[`*_~>|#]", " ", " ".join(plain_chunks))).strip()
    return "\n".join(out), toc, page_h1, plain_text


def page_url(slug: str) -> str:
    return "/guide/" if not slug else f"/guide/{slug}/"


def render_page(page: dict, sections: list[dict], prev_page: dict | None, next_page: dict | None) -> str:
    url = page_url(page["slug"])
    canonical = BASE_URL + url
    title = f"{page['title']} · Noteelus Guide" if page["slug"] else "Noteelus User Guide"
    desc = html.escape(page["description"], quote=True)

    sidebar_groups: list[str] = []
    for sec in sections:
        links_html: list[str] = []
        for item in sec["pages"]:
            active = ' class="guide-nav-link is-active" aria-current="page"' if item["slug"] == page["slug"] else ' class="guide-nav-link"'
            badge = f'<span class="guide-nav-badge">{html.escape(item["badge"])}</span>' if item.get("badge") else ""
            links_html.append(f'<li><a{active} href="{page_url(item["slug"])}"><span>{html.escape(item["title"])}</span>{badge}</a></li>')
        sidebar_groups.append(
            '<div class="guide-nav-group">'
            f'<div class="guide-nav-heading">{html.escape(sec["section"])}</div>'
            f'<ul class="guide-nav-list">{"".join(links_html)}</ul>'
            "</div>"
        )

    toc_html = ""
    if page["toc"]:
        toc_items = "".join(
            f'<li><a class="guide-toc-link{" is-sub" if t["level"] == 3 else ""}" href="#{t["id"]}">{html.escape(t["text"])}</a></li>'
            for t in page["toc"]
        )
        toc_html = (
            '<aside class="guide-toc" aria-label="On this page">'
            '<div class="guide-toc-title">On this page</div>'
            f'<ul class="guide-toc-list">{toc_items}</ul>'
            "</aside>"
        )
    else:
        toc_html = '<aside class="guide-toc" aria-hidden="true"></aside>'

    prev_html = (
        f'<a class="pager-card" href="{page_url(prev_page["slug"])}">'
        '<span class="pager-dir">← Previous</span>'
        f'<span class="pager-title">{html.escape(prev_page["title"])}</span>'
        "</a>"
        if prev_page
        else "<div></div>"
    )
    next_html = (
        f'<a class="pager-card is-next" href="{page_url(next_page["slug"])}">'
        '<span class="pager-dir">Next →</span>'
        f'<span class="pager-title">{html.escape(next_page["title"])}</span>'
        "</a>"
        if next_page
        else "<div></div>"
    )

    return f"""<!doctype html>
<html lang="en" class="guide-page">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<meta name="description" content="{desc}">
<link rel="canonical" href="{canonical}">
<link rel="icon" type="image/png" href="/assets/favicon-64.png?v=3">
<link rel="apple-touch-icon" href="/assets/icon-256.png?v=3">
<meta name="theme-color" content="#FAF9F5">
<meta property="og:type" content="article">
<meta property="og:site_name" content="Noteelus">
<meta property="og:title" content="{html.escape(title)}">
<meta property="og:description" content="{desc}">
<meta property="og:image" content="https://noteelus.github.io/assets/og.png?v=6">
<meta property="og:url" content="{canonical}">
<script>
(function(){{try{{var s=localStorage.getItem("noteelus_theme");var d=s==="dark"||(s!=="light"&&window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches);if(d)document.documentElement.setAttribute("data-theme","dark");}}catch(_){{if(window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches)document.documentElement.setAttribute("data-theme","dark");}}}})();
</script>
<link rel="stylesheet" href="/assets/site.css?v={ASSET_VERSION}">
<link rel="stylesheet" href="/assets/guide.css?v=2">
</head>
<body>

<header class="topbar">
  <div class="topbar-inner">
    <div class="guide-brand-wrap">
      <button type="button" class="guide-menu-btn" data-guide-menu-btn aria-expanded="false" aria-controls="guide-sidebar" aria-label="Open guide menu">
        <svg viewBox="0 0 18 18" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" aria-hidden="true"><path d="M2.5 4.5h13M2.5 9h13M2.5 13.5h13"/></svg>
      </button>
      <a class="brand" href="/">
        <img src="/assets/icon-64.png?v=3" width="28" height="28" alt="">
        <span>Noteelus</span>
      </a>
      <a class="guide-pill" href="/guide/">Guide</a>
    </div>
    <div class="tools">
      <button type="button" class="guide-search-trigger" data-guide-search-open aria-label="Search guide">
        <span class="guide-search-trigger-left">
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><circle cx="7" cy="7" r="4.8"/><path d="M10.7 10.7L14 14"/></svg>
          <span class="guide-search-trigger-text">Search guide…</span>
        </span>
        <span class="guide-search-kbd">⌘K</span>
      </button>
      <button type="button" class="icon-btn icon-only" data-theme-toggle aria-pressed="false" aria-label="Dark" title="Toggle Light / Dark">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><circle cx="8" cy="8" r="3.2"/><path d="M8 1.5v1.3M8 13.2v1.3M1.5 8h1.3M13.2 8h1.3M3.4 3.4l.9.9M11.7 11.7l.9.9M12.6 3.4l-.9.9M4.3 11.7l-.9.9"/></svg>
      </button>
      <span class="tools-sep" aria-hidden="true"></span>
      <a class="btn small" href="/download/" data-i18n="nav.download">Download</a>
    </div>
  </div>
</header>

<div class="guide-drawer-backdrop" data-guide-backdrop data-open="false"></div>

<div class="guide-shell">
  <aside class="guide-sidebar" id="guide-sidebar" data-guide-sidebar data-open="false" aria-label="Guide navigation">
    <div class="guide-sidebar-mobile-head">
      <span>Noteelus Guide</span>
      <button type="button" class="guide-sidebar-close" data-guide-sidebar-close aria-label="Close guide menu">×</button>
    </div>
    <nav>
      {"".join(sidebar_groups)}
    </nav>
  </aside>

  <main class="guide-article">
    <div class="guide-breadcrumb">{html.escape(page["section"])}</div>
    <h1>{html.escape(page["h1"])}</h1>
    <p class="guide-lead">{html.escape(page["description"])}</p>
    {page["body_html"]}
    <nav class="guide-pager" aria-label="Guide pages">
      {prev_html}
      {next_html}
    </nav>
  </main>

  {toc_html}
</div>

<dialog class="guide-search-dialog" data-guide-search-dialog aria-label="Search the Noteelus User Guide">
  <div class="guide-search-box">
    <div class="guide-search-input-row">
      <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><circle cx="7" cy="7" r="4.8"/><path d="M10.7 10.7L14 14"/></svg>
      <input type="search" class="guide-search-input" data-guide-search-input placeholder="Search features, formulas, maps, shortcuts…" autocomplete="off" spellcheck="false">
      <button type="button" class="guide-search-close" data-guide-search-close>ESC</button>
    </div>
    <div class="guide-search-results" data-guide-search-results role="listbox"></div>
  </div>
</dialog>

<footer class="site-footer">
  <nav class="foot-links">
    <a href="/" data-i18n="foot.home">Home</a>
    <a href="/guide/" data-i18n="nav.guide">Guide</a>
    <a href="/download/" data-i18n="nav.download">Download</a>
    <a href="/release-notes/" data-i18n="nav.updates">Updates</a>
    <a href="/privacy.html" data-i18n="foot.priv">Privacy Policy</a>
    <a href="/terms.html" data-i18n="foot.terms">Terms of Use</a>
    <a href="https://github.com/Noteelus/noteelus.github.io">GitHub</a>
    <a href="mailto:noteelus-support@googlegroups.com">noteelus-support@googlegroups.com</a>
  </nav>
  <div>© 2026 Noteelus</div>
</footer>

<script src="/assets/i18n.js?v=14"></script>
<script src="/assets/site.js?v=12"></script>
<script src="/assets/guide.js?v=1"></script>
</body>
</html>
"""


def update_sitemap(pages: list[dict]) -> None:
    core_urls = [
        (f"{BASE_URL}/", "1.0"),
        (f"{BASE_URL}/guide/", "0.9"),
        (f"{BASE_URL}/download/", "0.9"),
        (f"{BASE_URL}/release-notes/", "0.8"),
        (f"{BASE_URL}/privacy.html", "0.5"),
        (f"{BASE_URL}/terms.html", "0.5"),
    ]
    guide_urls = [(f"{BASE_URL}{page_url(p['slug'])}", "0.75") for p in pages if p["slug"]]
    entries = []
    for loc, prio in core_urls + guide_urls:
        entries.append(f"  <url>\n    <loc>{loc}</loc>\n    <priority>{prio}</priority>\n  </url>")
    SITEMAP_XML.write_text(
        '<?xml version="1.0" encoding="UTF-8"?>\n'
        '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
        + "\n".join(entries)
        + "\n</urlset>\n",
        encoding="utf-8",
    )


def main() -> int:
    nav = json.loads(NAV_JSON.read_text(encoding="utf-8"))
    sections = nav["sections"]
    warnings: list[str] = []
    flat_pages: list[dict] = []

    for sec in sections:
        sec_name = sec["section"]
        for entry in sec["pages"]:
            src_file = PAGES_DIR / entry["file"]
            raw_md = src_file.read_text(encoding="utf-8")
            if "\u2014" in entry.get("title", "") or "\u2014" in entry.get("description", ""):
                warnings.append(f"nav.json ({entry['file']}): em dash (—) is not allowed in guide titles or descriptions")
            for lineno, raw_line in enumerate(raw_md.splitlines(), start=1):
                if "\u2014" in raw_line:
                    warnings.append(f"{entry['file']}:{lineno}: em dash (—) is not allowed in guide content")
            body_html, toc, h1, plain_text = render_blocks(
                raw_md, source_name=entry["file"], warnings=warnings, preview_mode=False, extract_h1=True
            )
            flat_pages.append(
                {
                    "slug": entry["slug"],
                    "title": entry["title"],
                    "h1": h1 or entry["title"],
                    "description": entry["description"],
                    "section": sec_name,
                    "badge": entry.get("badge"),
                    "toc": toc,
                    "body_html": body_html,
                    "plain_text": plain_text,
                }
            )

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    active_slugs = {p["slug"] for p in flat_pages if p["slug"]}
    for child in OUT_DIR.iterdir():
        if child.is_dir() and child.name not in active_slugs:
            shutil.rmtree(child)

    search_index = []
    for idx, page in enumerate(flat_pages):
        prev_page = flat_pages[idx - 1] if idx > 0 else None
        next_page = flat_pages[idx + 1] if idx + 1 < len(flat_pages) else None
        dest_dir = OUT_DIR if not page["slug"] else OUT_DIR / page["slug"]
        dest_dir.mkdir(parents=True, exist_ok=True)
        (dest_dir / "index.html").write_text(
            render_page(page, sections, prev_page, next_page), encoding="utf-8"
        )
        search_index.append(
            {
                "url": page_url(page["slug"]),
                "title": page["title"],
                "section": page["section"],
                "description": page["description"],
                "headings": [t["text"] for t in page["toc"]],
                "text": page["plain_text"],
            }
        )

    (OUT_DIR / "search-index.json").write_text(
        json.dumps(search_index, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    update_sitemap(flat_pages)

    print(f"Built {len(flat_pages)} guide pages -> {OUT_DIR}")
    if warnings:
        for w in warnings:
            print(f"WARNING: {w}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
