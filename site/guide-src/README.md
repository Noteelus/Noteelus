# Noteelus User Guide Source

The public User Guide at `/guide/` is compiled directly from plain Markdown files in `site/guide-src/pages/` using a zero-dependency Python script.

## Quick Update Workflow

1. **Edit an existing page**: Open the matching `.md` file in `site/guide-src/pages/`.
2. **Add a new page**:
   - Create `site/guide-src/pages/<slug>.md`
   - Register it inside `site/guide-src/nav.json` under the appropriate section (`slug`, `title`, `description`, `file`)
3. **Rebuild HTML + Search Index + Sitemap**:
   ```bash
   python3 site/scripts/build_guide.py
   ```
   *(This also runs automatically when you run `./tools/site/sync_public_repo.sh` and inside the GitHub Pages workflow `.github/workflows/pages.yml`.)*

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
