<p align="center">
  <a href="https://noteelus.github.io/"><img src="assets/readme-hero.jpg" width="960" alt="Noteelus — Write in plain text. See it come alive. Split view workspace with Arc-style Spaces, Markdown editor, live formula table, bar chart and locked encrypted container."></a>
</p>

<p align="center">
  <a href="https://noteelus.github.io/download/"><b>Download for Mac, Windows &amp; Android</b></a> ·
  <a href="https://github.com/noteelus/noteelus.github.io/releases/latest"><b>GitHub Releases</b></a><br>
  <sub>Free, local-first, zero account, zero telemetry. <a href="https://noteelus.github.io/">noteelus.github.io</a> · <a href="README.fr.md">Français</a></sub>
</p>

<p align="center">
  Plain-text Markdown notes with live formulas, interactive charts, offline 3D &amp; 2D journey maps, and client-side encrypted vaults — built in Kotlin Multiplatform for macOS, Windows, Android (and iOS soon).
</p>

---

## Why I built Noteelus

I wanted one fast, quiet workspace for everything I write — travel itineraries with real maps, household budgets with working formulas, project plans, and sensitive notes — without paying a monthly rent for my own thoughts or trusting a cloud server with everything.

Most note apps force a trade-off between brittle plugin ecosystems, cloud lock-in, or mobile apps treated as an afterthought. So I built Noteelus around one shared Kotlin Multiplatform core: plain Markdown syntax on disk, instant live preview, native performance across desktop and phone, and optional sync directly through your own Google Drive.

## See it

<p align="center">
  <img src="assets/gifs/spaces.gif" width="960" alt="Switching between Personal, Work and Travel Spaces in Noteelus — updating the sidebar tree, accent color and active note.">
</p>

<table>
  <tr>
    <td width="50%">
      <img src="assets/gifs/split-live.gif" alt="Live Split View: editing Markdown while calculated table totals, inline formulas and bar charts update in real time"><br>
      <b>Live Split View, Formulas &amp; Charts.</b> Edit Markdown on the left; watch calculated tables, <code>::var</code> fields and charts update on the right.
    </td>
    <td width="50%">
      <img src="assets/gifs/maps.gif" alt="Rotating 3D dotted globe and 2D architectural blueprint map rendered offline inside a note"><br>
      <b>Offline 3D &amp; 2D Journey Maps.</b> Plot itineraries on a dotted 3D globe or 2D Blueprint using built-in Natural Earth coastlines and 7,467 places.
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="assets/comp-vault.jpg" alt="Dark Graphite workspace with a locked encrypted vault container and password unlock dialog"><br>
      <b>Encrypted Vault Containers.</b> Seal any container with its own password and one-time recovery key — titles, notes and files stay encrypted locally and on Drive.
    </td>
    <td width="50%">
      <img src="assets/comp-files-gallery.jpg" alt="Unified Files library showing images, GIFs, videos, audio clips and PDFs filterable by type"><br>
      <b>Unified Files Gallery.</b> Every picture, GIF, video, sound and PDF across your notes in one gallery — filter by type and reuse without duplicating.
    </td>
  </tr>
</table>

<p align="center"><sub>Craving 60 fps crisp clips and interactive previews? Visit <a href="https://noteelus.github.io/">noteelus.github.io</a>.</sub></p>

## What it does

| Feature | How it works |
|---|---|
| **Spaces** | Separate **Personal**, **Work**, and **Travel** cleanly — each Space keeps its own folder tree, accent color, and optional Google Drive account. |
| **Programmable Markdown** | Standard Markdown paired with live `::var` fields, table formulas (`=sum(...)`, `=plan - spent`), color badges (`{bg=red}`), and cross-note values. |
| **Built-in Charts** | Write ` ```graph `, ` ```graph-bar `, or ` ```graph-pie ` directly over your tables and watch charts redraw as numbers change. |
| **Offline 3D & 2D Maps** | ` ```map-3d ` dotted/wireframe globes and ` ```map-2d ` architectural blueprints with Natural Earth coastlines, EXIF GPS extraction, and printable plates. |
| **Encrypted Containers** | Lock any container with strong client-side authenticated encryption, a per-container password, and a one-time recovery key. |
| **Unified Files Gallery** | Attach photos, animated GIFs, videos, audio clips, and PDFs; browse, search, and reuse them across notes without copying files. |
| **Direct Block Editing** | Reorder blocks via drag handles, toggle checkboxes, fold collapsible sections, and inspect/edit table cells straight from the rendered view. |
| **Export & Backups** | Export any note to **Markdown (`.md`)**, **PNG**, or print-ready **PDF**, export Spaces/folders as **`.zip`**, and enable automatic daily local ZIP backups. |
| **Four Themes** | Clean **Light** plus three calibrated dark palettes (**Graphite**, **Ink**, **Moka**) and five Space accents. |
| **Languages** | Switch instantly between **English** and **Français** in Settings. |

## Privacy & Network Transparency {#privacy}

Noteelus has **no Noteelus account, no Noteelus server, no analytics, and no telemetry**. Everything works 100% offline by default.

| Connection | When it happens | Purpose |
|---|---|---|
| **None** | Default offline usage | All notes, formulas, charts, maps, exports and encrypted containers run locally on your device. |
| **Google Drive (`drive.file`)** | Only if you sign in under *Settings → Google Drive* | Syncs strictly the `Noteelus` folder it created between your devices. Encrypted containers stay sealed end-to-end before leaving your device. |
| **Photon (OpenStreetMap)** | Only if you type an online place search inside a map block when not found in the local 7,467-place index | Resolves geographic coordinates on demand; never runs automatically. |
| **User-defined `::api` blocks** | Only if you author an explicit API request inside a note | Fetches the URL you configured directly from your device. |

Full details: [Privacy Policy](https://noteelus.github.io/privacy.html) · [Terms of Use](https://noteelus.github.io/terms.html)

## Platforms & Beta Installation

- **macOS (Apple Silicon .pkg)**: Double-click the `.pkg`. If Gatekeeper warns about an unidentified developer during beta, open **System Settings → Privacy & Security → Open Anyway**.
- **Windows 10/11 (64-bit .exe)**: Run the installer. If SmartScreen appears, choose **More info → Run anyway**.
- **Android (.apk)**: Install directly from [Releases](https://github.com/noteelus/noteelus.github.io/releases/latest) or send it straight from Noteelus Desktop via *Settings → Install on my phone*.
- **iPhone & iPad**: Built on the same shared core, coming next.

<p align="center">
  <img src="assets/comp-themes.jpg" width="900" alt="Noteelus in Light, Graphite, Ink and Moka themes">
</p>

## Feedback & Bug Reports

Noteelus is in active beta. Found a bug, visual glitch, or missing workflow?

- [Open an issue](https://github.com/noteelus/noteelus.github.io/issues)
- Email: [noteelus-support@googlegroups.com](mailto:noteelus-support@googlegroups.com)
- Open-source licenses: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
