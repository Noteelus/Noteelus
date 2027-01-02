#!/usr/bin/env python3
"""Compiles site/guide-src/ (English + 6 translations) into static HTML pages and search-index.json under site/guide/."""
import html
import json
import pathlib
import re
import shutil
import struct
import sys

SITE_DIR = pathlib.Path(__file__).resolve().parent.parent
GUIDE_SRC = SITE_DIR / "guide-src"
OUT_DIR = SITE_DIR / "guide"
SITEMAP_XML = SITE_DIR / "sitemap.xml"

BASE_URL = "https://noteelus.github.io"
ASSET_VERSION = "26"

LANGUAGES = [
    {"code": "en", "prefix": "", "full": "English", "short": "EN", "src": GUIDE_SRC},
    {"code": "zh-CN", "prefix": "zh-cn", "full": "简体中文", "short": "中文", "src": GUIDE_SRC / "i18n" / "zh-cn"},
    {"code": "ru", "prefix": "ru", "full": "Русский", "short": "RU", "src": GUIDE_SRC / "i18n" / "ru"},
    {"code": "es", "prefix": "es", "full": "Español", "short": "ES", "src": GUIDE_SRC / "i18n" / "es"},
    {"code": "pt-BR", "prefix": "pt-br", "full": "Português (Brasil)", "short": "PT", "src": GUIDE_SRC / "i18n" / "pt-br"},
    {"code": "fr", "prefix": "fr", "full": "Français", "short": "FR", "src": GUIDE_SRC / "i18n" / "fr"},
    {"code": "tr", "prefix": "tr", "full": "Türkçe", "short": "TR", "src": GUIDE_SRC / "i18n" / "tr"},
]

LANG_PREFIXES = {l["prefix"] for l in LANGUAGES if l["prefix"]}

CALLOUT_ICONS = {
    "tip": '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8a4.2 4.2 0 0 0-2.5 7.6c.4.3.7.8.7 1.3v.6h3.6v-.6c0-.5.3-1 .7-1.3A4.2 4.2 0 0 0 8 1.8z"/><path d="M6.4 13.5h3.2"/></svg>',
    "note": '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="8" r="6.2"/><path d="M8 7.2v3.6M8 4.9h.01"/></svg>',
    "important": '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8L14.2 13H1.8L8 1.8z"/><path d="M8 6.2v3.4M8 11.4h.01"/></svg>',
    "warning": '<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 1.8L14.2 13H1.8L8 1.8z"/><path d="M8 6.2v3.4M8 11.4h.01"/></svg>',
}

CARD_ICONS: dict[str, tuple[str, str]] = {
    "getting-started": (
        "coral",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><polygon points="16.2 7.8 14.1 14.1 7.8 16.2 9.9 9.9 16.2 7.8"/></svg>',
    ),
    "travel-journal": (
        "teal",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 6.5l6-2.5 6 2.5 6-2.5v13.5l-6 2.5-6-2.5-6 2.5V6.5z"/><path d="M9 4v13.5M15 6.5V20"/></svg>',
    ),
    "everyday-calculators": (
        "green",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="4.5" y="2.5" width="15" height="19" rx="2.5"/><rect x="8" y="6" width="8" height="3" rx="0.8"/><path d="M8 13h1.5M11.25 13h1.5M14.5 13h1.5M8 17h1.5M11.25 17h1.5M14.5 17h1.5"/></svg>',
    ),
    "spaces-and-organization": (
        "blue",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3L3 7.5 12 12l9-4.5L12 3z"/><path d="M3 12l9 4.5 9-4.5"/><path d="M3 16.5L12 21l9-4.5"/></svg>',
    ),
    "weekly-agenda": (
        "coral",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3.5" y="4.5" width="17" height="16" rx="2.5"/><path d="M8 2.5v4M16 2.5v4M3.5 9.5h17"/><path d="M8 13.5h2M14 13.5h2M8 17h2"/></svg>',
    ),
    "whiteboards": (
        "amber",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="13" rx="2"/><path d="M8 21l4-4 4 4M7.5 11.5c1.5-2.5 3-2.5 4.5 0s3 2.5 4.5 0"/></svg>',
    ),
    "photos-and-video-editor": (
        "purple",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4.5" width="18" height="15" rx="2.5"/><path d="M7.5 4.5v15M16.5 4.5v15M3 9.5h4.5M3 14.5h4.5M16.5 9.5H21M16.5 14.5H21"/><path d="M10.8 10l3.2 2-3.2 2v-4z"/></svg>',
    ),
    "comic-library": (
        "amber",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 19.5V5.5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v14"/><path d="M12 5.5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v14"/><path d="M4 19.5h16"/></svg>',
    ),
    "quick-capture-and-clipboard": (
        "green",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 8.5V6a2 2 0 0 1 2-2h2.5M15.5 4H18a2 2 0 0 1 2 2v2.5M20 15.5V18a2 2 0 0 1-2 2h-2.5M8.5 20H6a2 2 0 0 1-2-2v-2.5"/><circle cx="12" cy="12" r="3"/></svg>',
    ),
    "phone-and-sync": (
        "blue",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M20 11a8 8 0 0 0-14.3-4.9L4 8"/><path d="M4 4v4h4"/><path d="M4 13a8 8 0 0 0 14.3 4.9L20 16"/><path d="M20 20v-4h-4"/></svg>',
    ),
    "teamwork-and-sharing": (
        "teal",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="9" cy="8" r="3.2"/><path d="M3 19.5c0-3 2.7-5 6-5s6 2 6 5"/><circle cx="16.8" cy="9" r="2.4"/><path d="M16.8 14.2c2.3.3 4.2 1.8 4.2 4.3"/></svg>',
    ),
    "ai-assistants-mcp": (
        "purple",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3l1.7 5.3L19 10l-5.3 1.7L12 17l-1.7-5.3L5 10l5.3-1.7L12 3z"/><path d="M18.5 16l.7 2.3 2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.3z"/></svg>',
    ),
    "semantic-search": (
        "coral",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5"/><path d="M15.5 15.5L20.5 20.5"/><path d="M10.5 7.5l.7 2.3 2.3.7-2.3.7-.7 2.3-.7-2.3-2.3-.7 2.3-.7.7-2.3z"/></svg>',
    ),
    "local-ai": (
        "teal",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 6h8M8 3.5V6M5.5 6c.4 3.2 2.4 6 5.2 7.5M10.5 6c-.5 2.7-2.3 5.2-5 6.8"/><path d="M13 19l3.2-8.5L19.4 19M14.2 16.2h4"/><path d="M19 3.5l.6 1.8 1.8.6-1.8.6-.6 1.8-.6-1.8-1.8-.6 1.8-.6.6-1.8z"/></svg>',
    ),
    "privacy-and-vaults": (
        "amber",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V7.5a4 4 0 0 1 8 0v3"/><circle cx="12" cy="15.5" r="1.2"/></svg>',
    ),
    "keychain": (
        "green",
        '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="8" cy="15" r="4"/><path d="M11 12l8.5-8.5M16.5 6.5l2.5 2.5M14 9l2 2"/></svg>',
    ),
}

GUIDE_UI = {
    "en": {
        "title_suffix": "Noteelus Guide",
        "home_title": "Noteelus User Guide",
        "guide_pill": "Guide",
        "search_trigger": "Search guide…",
        "search_placeholder": "Search features, formulas, maps, shortcuts…",
        "search_aria": "Search guide",
        "search_dialog_aria": "Search the Noteelus User Guide",
        "search_empty": 'No matching pages for "{q}".',
        "menu_open_aria": "Open guide menu",
        "menu_close_aria": "Close guide menu",
        "nav_aria": "Guide navigation",
        "sidebar_title": "Noteelus Guide",
        "on_this_page": "On this page",
        "prev_dir": "← Previous",
        "next_dir": "Next →",
        "pager_aria": "Guide pages",
        "copy": "Copy",
        "copied": "Copied",
        "example_type": "What you type",
        "example_see": "What you see",
        "live_example": "Live example",
        "link_to_prefix": "Link to ",
        "lang_aria": "Language",
        "theme_dark": "Dark",
        "theme_toggle_title": "Toggle Light / Dark",
        "callouts": {"tip": "Tip", "note": "Note", "important": "Important", "warning": "Heads up"},
    },
    "fr": {
        "title_suffix": "Guide Noteelus",
        "home_title": "Guide d'utilisation Noteelus",
        "guide_pill": "Guide",
        "search_trigger": "Rechercher…",
        "search_placeholder": "Rechercher fonctions, formules, cartes, raccourcis…",
        "search_aria": "Rechercher dans le guide",
        "search_dialog_aria": "Rechercher dans le guide Noteelus",
        "search_empty": 'Aucune page trouvée pour « {q} ».',
        "menu_open_aria": "Ouvrir le menu du guide",
        "menu_close_aria": "Fermer le menu du guide",
        "nav_aria": "Navigation du guide",
        "sidebar_title": "Guide Noteelus",
        "on_this_page": "Sur cette page",
        "prev_dir": "← Précédent",
        "next_dir": "Suivant →",
        "pager_aria": "Pages du guide",
        "copy": "Copier",
        "copied": "Copié",
        "example_type": "Ce que vous tapez",
        "example_see": "Ce que vous voyez",
        "live_example": "Exemple en direct",
        "link_to_prefix": "Lien vers ",
        "lang_aria": "Langue",
        "theme_dark": "Sombre",
        "theme_toggle_title": "Basculer Clair / Sombre",
        "callouts": {"tip": "Astuce", "note": "Note", "important": "Important", "warning": "Attention"},
    },
    "es": {
        "title_suffix": "Guía de Noteelus",
        "home_title": "Guía de usuario de Noteelus",
        "guide_pill": "Guía",
        "search_trigger": "Buscar en la guía…",
        "search_placeholder": "Buscar funciones, fórmulas, mapas, atajos…",
        "search_aria": "Buscar en la guía",
        "search_dialog_aria": "Buscar en la guía de usuario de Noteelus",
        "search_empty": 'No hay páginas para "{q}".',
        "menu_open_aria": "Abrir menú de la guía",
        "menu_close_aria": "Cerrar menú de la guía",
        "nav_aria": "Navegación de la guía",
        "sidebar_title": "Guía de Noteelus",
        "on_this_page": "En esta página",
        "prev_dir": "← Anterior",
        "next_dir": "Siguiente →",
        "pager_aria": "Páginas de la guía",
        "copy": "Copiar",
        "copied": "Copiado",
        "example_type": "Lo que escribes",
        "example_see": "Lo que ves",
        "live_example": "Ejemplo en vivo",
        "link_to_prefix": "Enlace a ",
        "lang_aria": "Idioma",
        "theme_dark": "Oscuro",
        "theme_toggle_title": "Cambiar Claro / Oscuro",
        "callouts": {"tip": "Consejo", "note": "Nota", "important": "Importante", "warning": "Aviso"},
    },
    "pt-BR": {
        "title_suffix": "Guia do Noteelus",
        "home_title": "Guia do usuário do Noteelus",
        "guide_pill": "Guia",
        "search_trigger": "Buscar no guia…",
        "search_placeholder": "Buscar recursos, fórmulas, mapas, atalhos…",
        "search_aria": "Buscar no guia",
        "search_dialog_aria": "Buscar no Guia do Usuário do Noteelus",
        "search_empty": 'Nenhuma página encontrada para "{q}".',
        "menu_open_aria": "Abrir menu do guia",
        "menu_close_aria": "Fechar menu do guia",
        "nav_aria": "Navegação do guia",
        "sidebar_title": "Guia do Noteelus",
        "on_this_page": "Nesta página",
        "prev_dir": "← Anterior",
        "next_dir": "Próximo →",
        "pager_aria": "Páginas do guia",
        "copy": "Copiar",
        "copied": "Copiado",
        "example_type": "O que você digita",
        "example_see": "O que você vê",
        "live_example": "Exemplo ao vivo",
        "link_to_prefix": "Link para ",
        "lang_aria": "Idioma",
        "theme_dark": "Escuro",
        "theme_toggle_title": "Alternar Claro / Escuro",
        "callouts": {"tip": "Dica", "note": "Nota", "important": "Importante", "warning": "Atenção"},
    },
    "ru": {
        "title_suffix": "Руководство Noteelus",
        "home_title": "Руководство пользователя Noteelus",
        "guide_pill": "Справка",
        "search_trigger": "Поиск по справке…",
        "search_placeholder": "Поиск функций, формул, карт, сочетаний…",
        "search_aria": "Поиск по справке",
        "search_dialog_aria": "Поиск по руководству Noteelus",
        "search_empty": 'По запросу «{q}» ничего не найдено.',
        "menu_open_aria": "Открыть меню руководства",
        "menu_close_aria": "Закрыть меню руководства",
        "nav_aria": "Навигация по руководству",
        "sidebar_title": "Руководство Noteelus",
        "on_this_page": "На этой странице",
        "prev_dir": "← Назад",
        "next_dir": "Далее →",
        "pager_aria": "Страницы руководства",
        "copy": "Копировать",
        "copied": "Скопировано",
        "example_type": "Что вы пишете",
        "example_see": "Что вы видите",
        "live_example": "Живой пример",
        "link_to_prefix": "Ссылка на ",
        "lang_aria": "Язык",
        "theme_dark": "Тёмная",
        "theme_toggle_title": "Переключить светлую / тёмную тему",
        "callouts": {"tip": "Совет", "note": "Примечание", "important": "Важно", "warning": "Внимание"},
    },
    "tr": {
        "title_suffix": "Noteelus Kılavuzu",
        "home_title": "Noteelus Kullanım Kılavuzu",
        "guide_pill": "Kılavuz",
        "search_trigger": "Kılavuzda ara…",
        "search_placeholder": "Özellik, formül, harita, kısayol ara…",
        "search_aria": "Kılavuzda ara",
        "search_dialog_aria": "Noteelus Kullanım Kılavuzunda Ara",
        "search_empty": '"{q}" için eşleşen sayfa yok.',
        "menu_open_aria": "Kılavuz menüsünü aç",
        "menu_close_aria": "Kılavuz menüsünü kapat",
        "nav_aria": "Kılavuz gezintisi",
        "sidebar_title": "Noteelus Kılavuzu",
        "on_this_page": "Bu sayfada",
        "prev_dir": "← Önceki",
        "next_dir": "Sonraki →",
        "pager_aria": "Kılavuz sayfaları",
        "copy": "Kopyala",
        "copied": "Kopyalandı",
        "example_type": "Yazdığınız",
        "example_see": "Gördüğünüz",
        "live_example": "Canlı örnek",
        "link_to_prefix": "Bağlantı: ",
        "lang_aria": "Dil",
        "theme_dark": "Koyu",
        "theme_toggle_title": "Açık / Koyu temayı değiştir",
        "callouts": {"tip": "İpucu", "note": "Not", "important": "Önemli", "warning": "Dikkat"},
    },
    "zh-CN": {
        "title_suffix": "Noteelus 指南",
        "home_title": "Noteelus 用户指南",
        "guide_pill": "指南",
        "search_trigger": "搜索指南…",
        "search_placeholder": "搜索功能、公式、地图、快捷键…",
        "search_aria": "搜索指南",
        "search_dialog_aria": "搜索 Noteelus 用户指南",
        "search_empty": '未找到与“{q}”相关的页面。',
        "menu_open_aria": "打开指南菜单",
        "menu_close_aria": "关闭指南菜单",
        "nav_aria": "指南导航",
        "sidebar_title": "Noteelus 指南",
        "on_this_page": "本页目录",
        "prev_dir": "← 上一页",
        "next_dir": "下一页 →",
        "pager_aria": "指南页面",
        "copy": "复制",
        "copied": "已复制",
        "example_type": "输入内容",
        "example_see": "显示效果",
        "live_example": "实时示例",
        "link_to_prefix": "链接到 ",
        "lang_aria": "语言",
        "theme_dark": "深色",
        "theme_toggle_title": "切换浅色 / 深色主题",
        "callouts": {"tip": "提示", "note": "说明", "important": "重要", "warning": "注意"},
    },
}

ATTR_RE = re.compile(r'([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"')
LINK_RE = re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)")
BOLD_RE = re.compile(r"\*\*([^*]+)\*\*")
STRIKE_RE = re.compile(r"~~([^~]+)~~")
ITALIC_RE = re.compile(r"(?<!\*)\*([^*]+)\*(?!\*)")
KBD_RE = re.compile(r"\[\[(.+?\]?)\]\]")
NOTEE_SPAN_RE = re.compile(r":(red|green|blue|hl|u)\[([^\]]+)\]")
VAR_RE = re.compile(r"^::var(?:-ro|-edit-int)?\[([^\]]+)\]\{([^}]+)\}\s*$")
HEADING_ANCHOR_RE = re.compile(r"^(.*?)\s*\{#([a-zA-Z0-9_-]+)\}\s*$")


def slugify(text: str, used: set[str]) -> str:
    clean = re.sub(r"<[^>]+>", "", text)
    clean = re.sub(r"[^\w]+", "-", clean.lower(), flags=re.UNICODE).replace("_", "-").strip("-") or "section"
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


_IMAGE_SIZE_CACHE: dict[pathlib.Path, tuple[int, int] | None] = {}
_CHROME_DICT_CACHE: dict[str, dict[str, str]] = {}


def _load_chrome_dict(lang_code: str) -> dict[str, str]:
    if lang_code in _CHROME_DICT_CACHE:
        return _CHROME_DICT_CACHE[lang_code]
    en_src = (SITE_DIR / "assets" / "i18n.js").read_text(encoding="utf-8")
    m_en = re.search(r"var dict = \{\s*en:\s*(\{[\s\S]*?\n    \})\n  \};", en_src)
    en_dict = json.loads(m_en.group(1)) if m_en else {}
    _CHROME_DICT_CACHE["en"] = en_dict
    if lang_code == "en":
        return en_dict
    bundle = SITE_DIR / "assets" / "i18n" / f"{lang_code}.js"
    if bundle.is_file():
        b_src = bundle.read_text(encoding="utf-8")
        m_b = re.search(r"=\s*(\{[\s\S]*?\n  \});", b_src)
        if m_b:
            merged = dict(en_dict)
            merged.update(json.loads(m_b.group(1)))
            _CHROME_DICT_CACHE[lang_code] = merged
            return merged
    return en_dict


def _read_image_size(url_path: str) -> tuple[int, int] | None:
    if not url_path or not url_path.startswith("/assets/"):
        return None
    target = SITE_DIR / url_path.split("?", 1)[0].lstrip("/")
    if target in _IMAGE_SIZE_CACHE:
        return _IMAGE_SIZE_CACHE[target]
    if not target.is_file():
        _IMAGE_SIZE_CACHE[target] = None
        return None
    size: tuple[int, int] | None = None
    with target.open("rb") as f:
        head = f.read(32)
        if head[:8] == b"\x89PNG\r\n\x1a\n" and head[12:16] == b"IHDR":
            size = struct.unpack(">II", head[16:24])
        elif head[:4] == b"RIFF" and head[8:12] == b"WEBP":
            kind = head[12:16]
            if kind == b"VP8 ":
                w, h = struct.unpack("<HH", head[26:30])
                size = (w & 0x3FFF, h & 0x3FFF)
            elif kind == b"VP8L":
                bits = struct.unpack("<I", head[21:25])[0]
                size = ((bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1)
            elif kind == b"VP8X":
                size = (int.from_bytes(head[24:27], "little") + 1, int.from_bytes(head[27:30], "little") + 1)
        elif head[:2] == b"\xff\xd8":
            f.seek(2)
            while True:
                b = f.read(1)
                while b and b != b"\xff":
                    b = f.read(1)
                while b == b"\xff":
                    b = f.read(1)
                if not b:
                    break
                marker = b[0]
                if marker in (0xD8, 0xD9) or 0xD0 <= marker <= 0xD7:
                    continue
                length = struct.unpack(">H", f.read(2))[0]
                if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                    data = f.read(5)
                    h, w = struct.unpack(">HH", data[1:5])
                    size = (w, h)
                    break
                f.seek(length - 2, 1)
    _IMAGE_SIZE_CACHE[target] = size
    return size


def _render_guide_picture(theme_cls: str, url_path: str, alt_escaped: str) -> str:
    clean, _, query = url_path.partition("?")
    q = f"?{query}" if query else ""
    dims = _read_image_size(url_path)
    dim_attr = f' width="{dims[0]}" height="{dims[1]}"' if dims else ""
    stem, _ = clean.rsplit(".", 1) if "." in clean else (clean, "")
    avif_rel = f"{stem}.avif"
    if (SITE_DIR / avif_rel.lstrip("/")).is_file() and dims:
        full_w = dims[0]
        small_w = 800 if full_w > 1000 else (full_w // 2 + (full_w // 2) % 2 if full_w >= 640 else None)
        srcset_parts = []
        if small_w and (SITE_DIR / f"{stem}-{small_w}.avif".lstrip("/")).is_file():
            srcset_parts.append(f"{html.escape(f'{stem}-{small_w}.avif{q}', quote=True)} {small_w}w")
        srcset_parts.append(f"{html.escape(f'{avif_rel}{q}', quote=True)} {full_w}w")
        sizes = "260px" if full_w <= 900 else "(max-width: 760px) calc(100vw - 64px), 680px"
        return (
            f'<picture class="{theme_cls}">'
            f'<source type="image/avif" srcset="{", ".join(srcset_parts)}" sizes="{sizes}">'
            f'<img src="{html.escape(url_path, quote=True)}"{dim_attr} loading="lazy" decoding="async" alt="{alt_escaped}">'
            "</picture>"
        )
    return f'<img class="{theme_cls}" src="{html.escape(url_path, quote=True)}"{dim_attr} loading="lazy" decoding="async" alt="{alt_escaped}">'


def _render_guide_video(light: str, dark: str, p_light: str, p_dark: str, alt_escaped: str) -> str:
    def swap_ext(url_path: str, new_ext: str) -> str | None:
        clean, _, query = url_path.partition("?")
        if "." not in clean:
            return None
        cand = f"{clean.rsplit('.', 1)[0]}.{new_ext}"
        if (SITE_DIR / cand.lstrip("/")).is_file():
            return f"{cand}?{query}" if query else cand
        return None

    dims = _read_image_size(p_light)
    dim_attr = f'width="{dims[0]}" height="{dims[1]}" style="aspect-ratio:{dims[0]}/{dims[1]}" ' if dims else ""
    webm_l = swap_ext(light, "webm")
    webm_d = swap_ext(dark, "webm")
    webm_attr = (
        f'data-webm-light="{html.escape(webm_l, quote=True)}" data-webm-dark="{html.escape(webm_d, quote=True)}" '
        if webm_l and webm_d
        else ""
    )
    pl_final = swap_ext(p_light, "webp") or p_light
    pd_final = swap_ext(p_dark, "webp") or p_dark
    clean_l = light.split("?", 1)[0]
    stem_l = clean_l.rsplit(".", 1)[0] if "." in clean_l else clean_l
    has_small = (SITE_DIR / f"{stem_l}-720.mp4".lstrip("/")).is_file()
    small_attr = "data-small " if has_small else ""
    return (
        f"<video {small_attr}{dim_attr}{webm_attr}"
        f'data-src-light="{html.escape(light, quote=True)}" data-src-dark="{html.escape(dark, quote=True)}" '
        f'data-poster-light="{html.escape(pl_final, quote=True)}" data-poster-dark="{html.escape(pd_final, quote=True)}" '
        f'muted loop playsinline preload="none" aria-label="{alt_escaped}"></video>'
    )


def localize_guide_href(href: str, url_prefix: str) -> str:
    if not url_prefix or not href.startswith("/guide/"):
        return href
    rest = href[len("/guide/") :]
    first_seg = rest.split("/", 1)[0].split("#", 1)[0]
    if first_seg in LANG_PREFIXES:
        return href
    return f"/guide/{url_prefix}/{rest}"


def render_inline(
    text: str,
    preview_mode: bool = False,
    url_prefix: str = "",
    found_links: list[str] | None = None,
) -> str:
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
        label = render_inline(m.group(1), preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)
        href = localize_guide_href(m.group(2), url_prefix)
        if found_links is not None and href.startswith("/guide/"):
            found_links.append(href)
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


def render_table(
    lines: list[str],
    preview_mode: bool = False,
    url_prefix: str = "",
    found_links: list[str] | None = None,
) -> str:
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
        f'<th style="text-align:{aligns[i] if i < len(aligns) else "left"}">'
        f'{render_inline(h, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</th>'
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
            tds.append(
                f'<td{cls_attr} style="text-align:{align}">'
                f'{render_inline(content, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</td>'
            )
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
    ui: dict,
    url_prefix: str = "",
    preview_mode: bool = False,
    extract_h1: bool = False,
    found_links: list[str] | None = None,
):
    lines = md_text.splitlines()
    n = len(lines)
    i = 0
    out: list[str] = []
    toc: list[dict] = []
    used_ids: set[str] = set()
    page_h1: str | None = None
    plain_chunks: list[str] = []
    if found_links is None:
        found_links = []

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
            anchor_m = HEADING_ANCHOR_RE.match(raw_title)
            if anchor_m:
                raw_title = anchor_m.group(1).strip()
                anchor_id = anchor_m.group(2)
                used_ids.add(anchor_id)
            else:
                anchor_id = slugify(raw_title, used_ids)
            plain_chunks.append(raw_title)
            if not preview_mode:
                toc_label = re.sub(r"`([^`]+)`", r"\1", raw_title)
                toc_label = re.sub(r"\*\*([^*]+)\*\*", r"\1", toc_label)
                toc_label = re.sub(r"\*([^*]+)\*", r"\1", toc_label)
                toc.append({"level": level, "id": anchor_id, "text": toc_label})
            title_html = render_inline(raw_title, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)
            if preview_mode:
                out.append(f"<h{level + 1}>{title_html}</h{level + 1}>")
            else:
                aria_link = html.escape(ui["link_to_prefix"] + raw_title, quote=True)
                out.append(
                    f'<h{level} id="{anchor_id}">{title_html}'
                    f'<a class="guide-anchor" href="#{anchor_id}" aria-label="{aria_link}">#</a>'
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
                f'<button type="button" class="code-copy" data-copy-btn>{html.escape(ui["copy"])}</button>'
                "</div>"
                f"<pre><code>{html.escape(code_str)}</code></pre>"
                "</div>"
            )
            continue

        # 4. :::example[Title] ... ---result--- ... :::
        if stripped.startswith(":::example"):
            title_m = re.match(r"^:::example(?:\[([^\]]+)\])?\s*$", stripped)
            ex_title = title_m.group(1) if title_m and title_m.group(1) else ui["live_example"]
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
            res_html, _, _, res_plain, _, _ = render_blocks(
                res_text,
                source_name=source_name,
                warnings=warnings,
                ui=ui,
                url_prefix=url_prefix,
                preview_mode=True,
                extract_h1=False,
                found_links=found_links,
            )
            plain_chunks.append(ex_title + " " + res_plain)
            out.append(
                '<div class="example-split">'
                f'<div class="example-split-head"><span>{html.escape(ex_title)}</span></div>'
                '<div class="example-split-grid">'
                '<div class="example-pane-source">'
                f'<div class="example-pane-label"><span>{html.escape(ui["example_type"])}</span>'
                f'<button type="button" class="code-copy" data-copy-btn>{html.escape(ui["copy"])}</button></div>'
                f"<pre><code>{html.escape(src_text)}</code></pre>"
                "</div>"
                '<div class="example-pane-result">'
                f'<div class="example-pane-label"><span>{html.escape(ui["example_see"])}</span></div>'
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
                    href_raw = localize_guide_href(m.group(2), url_prefix)
                    if href_raw.startswith("/guide/"):
                        found_links.append(href_raw)
                    href = html.escape(href_raw, quote=True)
                    desc = html.escape(parts[1]) if len(parts) > 1 else ""
                    plain_chunks.append(f"{m.group(1)} {desc}")
                    slug = m.group(2).split("#", 1)[0].strip("/").split("/")[-1]
                    icon_entry = CARD_ICONS.get(slug)
                    if icon_entry:
                        tone, icon_svg = icon_entry
                        head_html = (
                            '<span class="guide-card-head">'
                            f'<span class="guide-card-icon is-{tone}" aria-hidden="true">{icon_svg}</span>'
                            f'<span class="guide-card-title">{title}</span>'
                            "</span>"
                        )
                    else:
                        head_html = f'<span class="guide-card-title">{title}</span>'
                    cards_html.append(
                        f'<a class="guide-card" href="{href}">'
                        f"{head_html}"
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
            cap_html = f"<figcaption>{render_inline(caption, url_prefix=url_prefix, found_links=found_links)}</figcaption>" if caption else ""
            if caption:
                plain_chunks.append(caption)
            out.append(
                '<figure class="guide-figure">'
                '<div class="frame">'
                f'{_render_guide_picture("theme-light", light, alt)}'
                f'{_render_guide_picture("theme-dark", dark, alt)}'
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
            cap_html = f"<figcaption>{render_inline(caption, url_prefix=url_prefix, found_links=found_links)}</figcaption>" if caption else ""
            if caption:
                plain_chunks.append(caption)
            out.append(
                '<figure class="guide-figure">'
                '<div class="frame">'
                f"{_render_guide_video(light, dark, p_light, p_dark, alt)}"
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
                icon_svg = CALLOUT_ICONS[kind]
                default_title = ui["callouts"][kind]
                title = cm.group(2).strip() or default_title
                body_lines = q_lines[1:]
                body_html = "".join(
                    f"<p>{render_inline(l, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</p>"
                    for l in body_lines
                    if l.strip()
                )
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
                out.append(
                    f"<blockquote><p>{render_inline(body, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</p></blockquote>"
                )
            continue

        # 10. Pipe tables
        if stripped.startswith("|") and i + 1 < n and is_table_sep(lines[i + 1]):
            t_lines: list[str] = [lines[i], lines[i + 1]]
            i += 2
            while i < n and lines[i].strip().startswith("|"):
                t_lines.append(lines[i])
                i += 1
            plain_chunks.append(" ".join(t_lines))
            out.append(render_table(t_lines, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links))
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
                    f'<span>{render_inline(txt, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</span></li>'
                    for txt, checked in items
                )
                out.append(f'<ul class="guide-checklist">{lis}</ul>')
            else:
                tag = "ol" if is_ordered else "ul"
                lis = "".join(
                    f"<li>{render_inline(txt, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</li>"
                    for txt, _ in items
                )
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
        out.append(f"<p>{render_inline(para, preview_mode=preview_mode, url_prefix=url_prefix, found_links=found_links)}</p>")

    plain_text = re.sub(r"\s+", " ", re.sub(r"[`*_~>|#]", " ", " ".join(plain_chunks))).strip()
    return "\n".join(out), toc, page_h1, plain_text, used_ids, found_links


def page_url(slug: str, prefix: str = "") -> str:
    base = "/guide/" if not prefix else f"/guide/{prefix}/"
    return base if not slug else f"{base}{slug}/"


def render_lang_menu(lang_cfg: dict, ui: dict) -> str:
    opts = []
    for item in LANGUAGES:
        selected = "true" if item["code"] == lang_cfg["code"] else "false"
        opts.append(
            f'<button type="button" class="lang-option" role="option" data-lang-opt="{html.escape(item["code"], quote=True)}" aria-selected="{selected}">'
            f'<span>{html.escape(item["full"])}</span><span class="lang-check" aria-hidden="true">✓</span></button>'
        )
    lang_aria = html.escape(ui["lang_aria"], quote=True)
    return (
        '<div class="lang-menu" data-lang-menu>'
        f'<button type="button" class="lang-trigger" data-lang-trigger aria-haspopup="listbox" aria-expanded="false" aria-label="{lang_aria}" title="{lang_aria}">'
        '<svg class="lang-globe" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" aria-hidden="true">'
        '<circle cx="8" cy="8" r="6.2"/><ellipse cx="8" cy="8" rx="3.1" ry="6.2"/><path d="M2 8h12M2.8 5h10.4M2.8 11h10.4"/></svg>'
        f'<span class="lang-name-full" data-lang-full>{html.escape(lang_cfg["full"])}</span>'
        f'<span class="lang-name-short" data-lang-short>{html.escape(lang_cfg["short"])}</span>'
        '<svg class="lang-caret" viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'
        '<path d="M3 4.5L6 7.5L9 4.5"/></svg>'
        '</button>'
        f'<div class="lang-popover" data-lang-popover role="listbox" aria-label="{lang_aria}" hidden>'
        f'{"".join(opts)}'
        '</div>'
        '</div>'
    )


def render_page(
    page: dict,
    sections: list[dict],
    prev_page: dict | None,
    next_page: dict | None,
    lang_cfg: dict,
    ui: dict,
) -> str:
    prefix = lang_cfg["prefix"]
    lang_code = lang_cfg["code"]
    slug = page["slug"]
    url = page_url(slug, prefix)
    guide_home = page_url("", prefix)
    search_url = f"{guide_home}search-index.json"
    canonical = BASE_URL + url
    title = f"{page['title']} · {ui['title_suffix']}" if slug else ui["home_title"]
    desc = html.escape(page["description"], quote=True)

    hreflang_links = "\n".join(
        f'<link rel="alternate" hreflang="{html.escape(item["code"], quote=True)}" href="{BASE_URL + page_url(slug, item["prefix"])}">'
        for item in LANGUAGES
    )
    x_default = f'<link rel="alternate" hreflang="x-default" href="{BASE_URL + page_url(slug, "")}">'

    auto_lang_redirect = ""
    if not prefix:
        auto_lang_redirect = (
            "<script>\n"
            "(function(){try{"
            "var p=new URLSearchParams(location.search).get('lang');"
            "var s=p||localStorage.getItem('noteelus_lang');"
            "var m=function(t){if(!t)return'';var n=String(t).trim().replace(/_/g,'-').toLowerCase();"
            "if(n==='zh'||n==='zh-cn'||n.indexOf('zh-hans')===0)return'zh-cn';"
            "if(n==='pt'||n==='pt-br'||n.indexOf('pt-br-')===0)return'pt-br';"
            "if(n==='ru'||n.indexOf('ru-')===0)return'ru';"
            "if(n==='es'||n.indexOf('es-')===0)return'es';"
            "if(n==='fr'||n.indexOf('fr-')===0)return'fr';"
            "if(n==='tr'||n.indexOf('tr-')===0)return'tr';"
            "if(n==='en'||n.indexOf('en-')===0)return'en';return'';};"
            "var c=m(s);"
            "if(!c){var ls=navigator.languages&&navigator.languages.length?navigator.languages:[navigator.language||navigator.userLanguage||'en'];"
            "for(var i=0;i<ls.length;i++){c=m(ls[i]);if(c)break;}}"
            "if(c&&c!=='en'){var sl=document.documentElement.getAttribute('data-guide-slug')||'';"
            "location.replace('/guide/'+c+'/'+(sl?sl+'/':'')+location.hash);}"
            "}catch(_){}})();\n"
            "</script>\n"
        )

    sidebar_groups: list[str] = []
    for sec in sections:
        links_html: list[str] = []
        for item in sec["pages"]:
            active = ' class="guide-nav-link is-active" aria-current="page"' if item["slug"] == slug else ' class="guide-nav-link"'
            badge = f'<span class="guide-nav-badge">{html.escape(item["badge"])}</span>' if item.get("badge") else ""
            links_html.append(f'<li><a{active} href="{page_url(item["slug"], prefix)}"><span>{html.escape(item["title"])}</span>{badge}</a></li>')
        sidebar_groups.append(
            '<div class="guide-nav-group">'
            f'<div class="guide-nav-heading">{html.escape(sec["section"])}</div>'
            f'<ul class="guide-nav-list">{"".join(links_html)}</ul>'
            "</div>"
        )

    if page["toc"]:
        toc_items = "".join(
            f'<li><a class="guide-toc-link{" is-sub" if t["level"] == 3 else ""}" href="#{t["id"]}">{html.escape(t["text"])}</a></li>'
            for t in page["toc"]
        )
        toc_html = (
            f'<aside class="guide-toc" aria-label="{html.escape(ui["on_this_page"], quote=True)}">'
            f'<div class="guide-toc-title">{html.escape(ui["on_this_page"])}</div>'
            f'<ul class="guide-toc-list">{toc_items}</ul>'
            "</aside>"
        )
    else:
        toc_html = '<aside class="guide-toc" aria-hidden="true"></aside>'

    prev_html = (
        f'<a class="pager-card" href="{page_url(prev_page["slug"], prefix)}">'
        f'<span class="pager-dir">{html.escape(ui["prev_dir"])}</span>'
        f'<span class="pager-title">{html.escape(prev_page["title"])}</span>'
        "</a>"
        if prev_page
        else "<div></div>"
    )
    next_html = (
        f'<a class="pager-card is-next" href="{page_url(next_page["slug"], prefix)}">'
        f'<span class="pager-dir">{html.escape(ui["next_dir"])}</span>'
        f'<span class="pager-title">{html.escape(next_page["title"])}</span>'
        "</a>"
        if next_page
        else "<div></div>"
    )

    lang_menu_html = render_lang_menu(lang_cfg, ui)
    chrome = _load_chrome_dict(lang_code)
    t_light = html.escape(chrome.get("theme.light", "Light"), quote=True)
    t_dark = html.escape(chrome.get("theme.dark", ui["theme_dark"]), quote=True)
    lbl_download = html.escape(chrome.get("nav.download", "Download"))
    lbl_home = html.escape(chrome.get("foot.home", "Home"))
    lbl_guide = html.escape(chrome.get("nav.guide", "Guide"))
    lbl_community = html.escape(chrome.get("nav.community", "Community"))
    lbl_updates = html.escape(chrome.get("nav.updates", "Updates"))
    lbl_priv = html.escape(chrome.get("foot.priv", "Privacy Policy"))
    lbl_terms = html.escape(chrome.get("foot.terms", "Terms of Use"))

    return f"""<!doctype html>
<html lang="{html.escape(lang_code, quote=True)}" data-guide-lang="{html.escape(lang_code, quote=True)}" data-guide-slug="{html.escape(slug, quote=True)}" data-guide-search="{html.escape(search_url, quote=True)}" data-copied-label="{html.escape(ui['copied'], quote=True)}" data-search-empty="{html.escape(ui['search_empty'], quote=True)}" class="guide-page">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<meta name="description" content="{desc}">
<link rel="canonical" href="{canonical}">
{hreflang_links}
{x_default}
<link rel="icon" type="image/png" href="/assets/favicon-64.png?v=4">
<link rel="apple-touch-icon" href="/assets/icon-256.png?v=4">
<meta name="theme-color" content="#FAF9F5">
<meta property="og:type" content="article">
<meta property="og:site_name" content="Noteelus">
<meta property="og:title" content="{html.escape(title)}">
<meta property="og:description" content="{desc}">
<meta property="og:image" content="https://noteelus.github.io/assets/og.png?v=9">
<meta property="og:url" content="{canonical}">
<script>
(function(){{try{{var s=localStorage.getItem("noteelus_theme");var d=s==="dark"||(s!=="light"&&window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches);if(d)document.documentElement.setAttribute("data-theme","dark");}}catch(_){{if(window.matchMedia&&window.matchMedia("(prefers-color-scheme: dark)").matches)document.documentElement.setAttribute("data-theme","dark");}}}})();
</script>
{auto_lang_redirect}<link rel="stylesheet" href="/assets/site.css?v={ASSET_VERSION}">
<link rel="stylesheet" href="/assets/guide.css?v=6">
</head>
<body>

<header class="topbar">
  <div class="topbar-inner">
    <div class="guide-brand-wrap">
      <button type="button" class="guide-menu-btn" data-guide-menu-btn aria-expanded="false" aria-controls="guide-sidebar" aria-label="{html.escape(ui['menu_open_aria'], quote=True)}">
        <svg viewBox="0 0 18 18" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" aria-hidden="true"><path d="M2.5 4.5h13M2.5 9h13M2.5 13.5h13"/></svg>
      </button>
      <a class="brand" href="/">
        <picture><source type="image/webp" srcset="/assets/icon-64.webp?v=4"><img src="/assets/icon-64.png?v=4" width="28" height="28" decoding="async" alt=""></picture>
        <span>Noteelus</span>
      </a>
      <a class="guide-pill" href="{guide_home}">{html.escape(ui['guide_pill'])}</a>
    </div>
    <div class="tools">
      <button type="button" class="guide-search-trigger" data-guide-search-open aria-label="{html.escape(ui['search_aria'], quote=True)}">
        <span class="guide-search-trigger-left">
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><circle cx="7" cy="7" r="4.8"/><path d="M10.7 10.7L14 14"/></svg>
          <span class="guide-search-trigger-text">{html.escape(ui['search_trigger'])}</span>
        </span>
        <span class="guide-search-kbd">⌘K</span>
      </button>
      <button type="button" class="icon-btn icon-only" data-theme-toggle data-label-light="{t_light}" data-label-dark="{t_dark}" aria-pressed="false" aria-label="{t_dark}" title="{html.escape(ui['theme_toggle_title'], quote=True)}">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><circle cx="8" cy="8" r="3.2"/><path d="M8 1.5v1.3M8 13.2v1.3M1.5 8h1.3M13.2 8h1.3M3.4 3.4l.9.9M11.7 11.7l.9.9M12.6 3.4l-.9.9M4.3 11.7l-.9.9"/></svg>
      </button>
      {lang_menu_html}
      <span class="tools-sep" aria-hidden="true"></span>
      <a class="btn small" href="/download/" data-i18n="nav.download">{lbl_download}</a>
    </div>
  </div>
</header>

<div class="guide-drawer-backdrop" data-guide-backdrop data-open="false"></div>

<div class="guide-shell">
  <aside class="guide-sidebar" id="guide-sidebar" data-guide-sidebar data-open="false" aria-label="{html.escape(ui['nav_aria'], quote=True)}">
    <div class="guide-sidebar-mobile-head">
      <span>{html.escape(ui['sidebar_title'])}</span>
      <button type="button" class="guide-sidebar-close" data-guide-sidebar-close aria-label="{html.escape(ui['menu_close_aria'], quote=True)}">×</button>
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
    <nav class="guide-pager" aria-label="{html.escape(ui['pager_aria'], quote=True)}">
      {prev_html}
      {next_html}
    </nav>
  </main>

  {toc_html}
</div>

<dialog class="guide-search-dialog" data-guide-search-dialog aria-label="{html.escape(ui['search_dialog_aria'], quote=True)}">
  <div class="guide-search-box">
    <div class="guide-search-input-row">
      <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><circle cx="7" cy="7" r="4.8"/><path d="M10.7 10.7L14 14"/></svg>
      <input type="search" class="guide-search-input" data-guide-search-input placeholder="{html.escape(ui['search_placeholder'], quote=True)}" autocomplete="off" spellcheck="false">
      <button type="button" class="guide-search-close" data-guide-search-close>ESC</button>
    </div>
    <div class="guide-search-results" data-guide-search-results role="listbox"></div>
  </div>
</dialog>

<footer class="site-footer">
  <nav class="foot-links">
    <a href="/" data-i18n="foot.home">{lbl_home}</a>
    <a href="{guide_home}" data-i18n="nav.guide">{lbl_guide}</a>
    <a href="/community/" data-i18n="nav.community">{lbl_community}</a>
    <a href="/download/" data-i18n="nav.download">{lbl_download}</a>
    <a href="/release-notes/" data-i18n="nav.updates">{lbl_updates}</a>
    <a href="/privacy.html" data-i18n="foot.priv">{lbl_priv}</a>
    <a href="/terms.html" data-i18n="foot.terms">{lbl_terms}</a>
    <a href="https://github.com/Noteelus/noteelus.github.io">GitHub</a>
    <a href="mailto:noteelus-support@googlegroups.com">noteelus-support@googlegroups.com</a>
  </nav>
  <div>© 2026 Noteelus</div>
</footer>

<script src="/assets/i18n.js?v=20" defer></script>
<script src="/assets/site.js?v=22" defer></script>
<script src="/assets/guide.js?v=2" defer></script>
</body>
</html>
"""


def update_sitemap(all_pages: list[tuple[str, list[dict]]]) -> None:
    core_urls = [
        (f"{BASE_URL}/", "1.0"),
        (f"{BASE_URL}/guide/", "0.9"),
        (f"{BASE_URL}/community/", "0.85"),
        (f"{BASE_URL}/download/", "0.9"),
        (f"{BASE_URL}/anywhere/", "0.85"),
        (f"{BASE_URL}/compare/notion-alternative/", "0.85"),
        (f"{BASE_URL}/compare/obsidian-alternative/", "0.85"),
        (f"{BASE_URL}/compare/math-charts-notes-app/", "0.85"),
        (f"{BASE_URL}/compare/offline-travel-planner-app/", "0.85"),
        (f"{BASE_URL}/compare/password-protected-notes-app/", "0.85"),
        (f"{BASE_URL}/compare/linux-notes-app/", "0.85"),
        (f"{BASE_URL}/compare/evernote-onenote-alternative/", "0.85"),
        (f"{BASE_URL}/fr/alternative-notion/", "0.85"),
        (f"{BASE_URL}/fr/application-notes-hors-ligne/", "0.85"),
        (f"{BASE_URL}/fr/carnet-de-voyage-hors-ligne/", "0.85"),
        (f"{BASE_URL}/compare/screenshot-scroll-ocr-recorder-app/", "0.85"),
        (f"{BASE_URL}/compare/comic-book-manga-reader-app/", "0.85"),
        (f"{BASE_URL}/fr/capture-ecran-defilante-ocr-video/", "0.85"),
        (f"{BASE_URL}/fr/lecteur-bibliotheque-bd-manga/", "0.85"),
        (f"{BASE_URL}/es/captura-pantalla-desplazamiento-ocr-video/", "0.85"),
        (f"{BASE_URL}/pt-br/captura-tela-rolagem-ocr-video/", "0.85"),
        (f"{BASE_URL}/ru/skrinshoty-prokrutka-ocr-zapis-ekrana/", "0.85"),
        (f"{BASE_URL}/tr/ekran-goruntusu-kaydirma-ocr-video/", "0.85"),
        (f"{BASE_URL}/zh-cn/jietu-gundong-ocr-luping/", "0.85"),
        (f"{BASE_URL}/es/lector-biblioteca-comics-manga-cbz/", "0.85"),
        (f"{BASE_URL}/pt-br/leitor-biblioteca-quadrinhos-manga-cbz/", "0.85"),
        (f"{BASE_URL}/ru/chitalka-biblioteka-komiksov-mangi-cbz/", "0.85"),
        (f"{BASE_URL}/tr/cizgi-roman-manga-okuyucu-cbz/", "0.85"),
        (f"{BASE_URL}/zh-cn/manhua-yueduqi-tushuguan-cbz/", "0.85"),
        (f"{BASE_URL}/release-notes/", "0.8"),
        (f"{BASE_URL}/privacy.html", "0.5"),
        (f"{BASE_URL}/terms.html", "0.5"),
    ]
    guide_urls: list[tuple[str, str]] = []
    for prefix, pages in all_pages:
        for p in pages:
            if not prefix and not p["slug"]:
                continue
            prio = "0.85" if not p["slug"] else ("0.75" if not prefix else "0.7")
            guide_urls.append((f"{BASE_URL}{page_url(p['slug'], prefix)}", prio))
    import datetime as _dt
    today_iso = _dt.datetime.now(_dt.timezone.utc).strftime("%Y-%m-%d")

    def _lastmod_for(loc_url: str) -> str:
        rel = loc_url[len(BASE_URL):] if loc_url.startswith(BASE_URL) else loc_url
        rel = rel.lstrip("/")
        if not rel or rel.endswith("/"):
            cand = SITE_DIR / rel / "index.html"
        else:
            cand = SITE_DIR / rel
        if cand.exists():
            return _dt.datetime.fromtimestamp(cand.stat().st_mtime, tz=_dt.timezone.utc).strftime("%Y-%m-%d")
        return today_iso

    entries = []
    for loc, prio in core_urls + guide_urls:
        lastmod = _lastmod_for(loc)
        entries.append(
            f"  <url>\n    <loc>{loc}</loc>\n    <lastmod>{lastmod}</lastmod>\n    <priority>{prio}</priority>\n  </url>"
        )
    SITEMAP_XML.write_text(
        '<?xml version="1.0" encoding="UTF-8"?>\n'
        '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
        + "\n".join(entries)
        + "\n</urlset>\n",
        encoding="utf-8",
    )


def build_language(lang_cfg: dict, warnings: list[str]) -> list[dict]:
    src_root: pathlib.Path = lang_cfg["src"]
    prefix: str = lang_cfg["prefix"]
    code: str = lang_cfg["code"]
    ui = GUIDE_UI[code]

    nav_file = src_root / "nav.json"
    pages_dir = src_root / "pages"
    if not nav_file.exists():
        warnings.append(f"Missing nav.json for {code}: {nav_file}")
        return []

    nav = json.loads(nav_file.read_text(encoding="utf-8"))
    sections = nav["sections"]
    flat_pages: list[dict] = []

    for sec in sections:
        sec_name = sec["section"]
        if "\u2014" in sec_name:
            warnings.append(f"{code} nav.json section '{sec_name}': em dash (—) is not allowed")
        for entry in sec["pages"]:
            src_file = pages_dir / entry["file"]
            if not src_file.exists():
                warnings.append(f"{code}: missing page file {src_file}")
                continue
            raw_md = src_file.read_text(encoding="utf-8")
            if "\u2014" in entry.get("title", "") or "\u2014" in entry.get("description", ""):
                warnings.append(f"{code} nav.json ({entry['file']}): em dash (—) is not allowed in guide titles or descriptions")
            for lineno, raw_line in enumerate(raw_md.splitlines(), start=1):
                if "\u2014" in raw_line:
                    warnings.append(f"{code}/{entry['file']}:{lineno}: em dash (—) is not allowed in guide content")
            body_html, toc, h1, plain_text, used_ids, found_links = render_blocks(
                raw_md,
                source_name=f"{code}/{entry['file']}",
                warnings=warnings,
                ui=ui,
                url_prefix=prefix,
                preview_mode=False,
                extract_h1=True,
            )
            flat_pages.append(
                {
                    "slug": entry["slug"],
                    "file": entry["file"],
                    "title": entry["title"],
                    "h1": h1 or entry["title"],
                    "description": entry["description"],
                    "section": sec_name,
                    "badge": entry.get("badge"),
                    "toc": toc,
                    "used_ids": used_ids,
                    "found_links": found_links,
                    "body_html": body_html,
                    "plain_text": plain_text,
                }
            )

    # Verify internal /guide/... links and anchors within this language
    pages_by_url = {page_url(p["slug"], prefix): p for p in flat_pages}
    for p in flat_pages:
        for href in p["found_links"]:
            target_path, _, frag = href.partition("#")
            if not target_path.endswith("/"):
                target_path += "/"
            target_page = pages_by_url.get(target_path)
            if target_page is None:
                warnings.append(f"{code}/{p['file']}: broken guide link {href}")
            elif frag and frag not in target_page["used_ids"]:
                warnings.append(f"{code}/{p['file']}: broken heading anchor {href}")

    lang_out = OUT_DIR if not prefix else OUT_DIR / prefix
    lang_out.mkdir(parents=True, exist_ok=True)
    active_slugs = {p["slug"] for p in flat_pages if p["slug"]}
    reserved_dirs = active_slugs | (LANG_PREFIXES if not prefix else set())
    for child in lang_out.iterdir():
        if child.is_dir() and child.name not in reserved_dirs:
            shutil.rmtree(child)

    search_index = []
    for idx, page in enumerate(flat_pages):
        prev_page = flat_pages[idx - 1] if idx > 0 else None
        next_page = flat_pages[idx + 1] if idx + 1 < len(flat_pages) else None
        dest_dir = lang_out if not page["slug"] else lang_out / page["slug"]
        dest_dir.mkdir(parents=True, exist_ok=True)
        (dest_dir / "index.html").write_text(
            render_page(page, sections, prev_page, next_page, lang_cfg, ui), encoding="utf-8"
        )
        search_index.append(
            {
                "url": page_url(page["slug"], prefix),
                "title": page["title"],
                "section": page["section"],
                "description": page["description"],
                "headings": [t["text"] for t in page["toc"]],
                "text": page["plain_text"],
            }
        )

    (lang_out / "search-index.json").write_text(
        json.dumps(search_index, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    return flat_pages


def main() -> int:
    warnings: list[str] = []
    all_pages: list[tuple[str, list[dict]]] = []
    total_count = 0

    for lang_cfg in LANGUAGES:
        pages = build_language(lang_cfg, warnings)
        all_pages.append((lang_cfg["prefix"], pages))
        total_count += len(pages)

    update_sitemap(all_pages)

    print(f"Built {total_count} guide pages across {len(LANGUAGES)} languages -> {OUT_DIR}")
    if warnings:
        for w in warnings:
            print(f"WARNING: {w}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
