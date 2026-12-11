# Noteelus User Guide Source

The public User Guide at `/guide/` is compiled directly from plain Markdown files in `site/guide-src/pages/` using a zero-dependency Python script.

## Quick Update Workflow

1. **Edit an existing page**: Open the matching `.md` file in `site/guide-src/pages/` (English) and update its translations under `site/guide-src/i18n/<lang>/pages/`.
2. **Add a new page**:
   - Create `site/guide-src/pages/<slug>.md` (and translations in `site/guide-src/i18n/<lang>/pages/`)
   - Register it inside `site/guide-src/nav.json` and each `site/guide-src/i18n/<lang>/nav.json` under the appropriate section (`slug`, `title`, `description`, `file`)
3. **Rebuild HTML + Search Index + Sitemap**:
   ```bash
   python3 site/scripts/build_guide.py
   ```
   *(Compiles all 7 languages: `en`, `zh-cn`, `ru`, `es`, `pt-br`, `fr`, `tr`. Also runs automatically when you run `./tools/site/sync_public_repo.sh` and inside the GitHub Pages workflow `.github/workflows/pages.yml`.)*

## Writing & Description Rules

- **Write for everyday users first**: Lead with real tasks and app buttons/menus. Keep raw Markdown or formula syntax in the *Power & Syntax Reference* section.
- **Keep `nav.json` descriptions concrete and concise**: One plain sentence saying what the page covers and what the user can do with the feature.
- **No em dashes (`—`)**: Use periods, commas, colons, or parentheses instead. `build_guide.py` checks `nav.json` and all pages and fails if any `—` appears.
- **No AI clichés or filler**: Skip rhetorical patterns like *"it's not X, it's Y"*, *"not just X, but Y"*, *"no X, no Y, no Z"*, *"effortlessly"*, *"seamlessly"*, *"bring X to life"*, or *"peace of mind"*. Say directly what Noteelus does.

## Supported Markdown Extensions

- **Standard Markdown**: `#`, `##`, `###`, bold, italic, strikethrough, links, inline code, pipe tables, checklists (`- [x]`), fenced code blocks (` ```lang `).
- **Keyboard shortcuts**: `[[⌘P]]` renders `<kbd>⌘P</kbd>`.
- **Callouts**: `> [!tip] Title`, `> [!note]`, `> [!important]`, `> [!warning]`.
- **Adaptive Light/Dark Images & Videos**:
  - `::media{light="/assets/..." dark="/assets/..." alt="..." caption="..."}`
  - `::video{light="/assets/clips/..." dark="/assets/clips/..." poster-light="..." poster-dark="..." alt="..." caption="..."}`
- **Split "What you type → What you see" Cards**:
  ```markdown
  :::example[Title]
  Raw Noteelus syntax
  ---result---
  Preview rendered side by side
  :::
  ```
- **Card Grids**:
  ```markdown
  :::cards
  - [Page Title](/guide/slug/) | Short description
  :::
  ```

## Refreshing Guide Screenshots

If app screens change, regenerate the Light & Dark Retina guide screenshots from live Compose UI:

```bash
NOTEELUS_CAPTURE_GUIDE=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.GuideCaptureTest"
./tools/site/build_guide_media.sh
```
