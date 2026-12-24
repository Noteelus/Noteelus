<h1>
  <img src="site/assets/icon-64.png" width="32" height="32" align="absmiddle" alt="Noteelus icon">&nbsp;
  Noteelus
</h1>

[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](LICENSE)

**Plain-text notes that calculate, map &amp; seal.**  
An open-source, offline-first Markdown workspace built with Kotlin Multiplatform &amp; Compose Multiplatform for **macOS**, **Windows**, and **Android** (with iOS/iPadOS in progress).

[Website](https://noteelus.github.io/) · [User Guide](https://noteelus.github.io/guide/) · [Download](https://noteelus.github.io/download/) · [Release Notes](https://noteelus.github.io/release-notes/) · [Issues](https://github.com/Noteelus/noteelus.github.io/issues)

![Noteelus Split View workspace showing Spaces, Markdown editor with live inline evaluations, calculated table and bar chart](site/assets/readme-hero.jpg)

---

## Features

- **Plain text with live math & charts**: Write clean Markdown with inline variables (`::var`), live formula tables (`=sum(...)`), and automatic charts.
- **Offline 2D & 3D travel maps**: Embed `map-3d` dotted globes and `map-2d` blueprints powered by bundled Natural Earth coastlines and cities.
- **Arc-style Spaces & unified media gallery**: Isolate Personal, Work, and Travel folders with accent colors, optional per-Space Google Drive sync, and a deduplicated gallery across photos, videos, audio, and PDFs.
- **Weekly Agenda & Infinite Whiteboard**: Manage recurring Magnets, day/weekly tasks, side notes, optional Google Calendar/Tasks sync, and freehand vector whiteboards.
- **Encrypted local vaults**: Lock sensitive folders individually with client-side authenticated encryption, a one-time recovery key, and biometric unlock where supported.
- **Local-first by default**: No Noteelus account, no proprietary sync server, no telemetry, plus automatic local ZIP backups, a local MCP server for AI assistants, and optional on-device semantic search with a GPU-accelerated Notes Map.

![Live split view with Markdown, formulas, and charts](site/assets/gifs/split-live.gif)

![Offline 3D globe and 2D blueprint travel maps](site/assets/gifs/maps.gif)

![Switching between Spaces](site/assets/gifs/spaces.gif)

![Locked encrypted vault container](site/assets/comp-vault.jpg)

![Light, Graphite, Ink, and Moka themes](site/assets/comp-themes.jpg)

---

## Architecture &amp; Tech Stack

- **Kotlin Multiplatform &amp; Compose Multiplatform**: shared domain logic, parser, formula engine, rendering, and UI across macOS, Windows, Android, and iOS (`iosApp/`), in Gradle modules by layer (`core/`, `data/`, `feature/`, and the app itself in `composeApp/`). See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
- **Local Storage**: Room / SQLite (`sqlite-bundled`) with explicit forward migrations and local attachment storage.
- **Encryption**: Client-side authenticated encryption for locked containers and local keystores per platform.
- **Offline Cartography**: Bundled Natural Earth vector coastlines, and an index of more than 66,000 towns from Natural Earth, GeoNames and the official list of French communes.
- **Optional BYO Sync**: Connect your own Google Drive (`drive.file` scope only) and optional Google Calendar/Tasks with no intermediary server.
- **Local Tooling**: Built-in local MCP server (Streamable HTTP / stdio bridge) and optional local ONNX Runtime (`EmbeddingGemma 2`) semantic search.

---

## Build from Source

Prerequisites: **JDK 21** (plus Android SDK if building Android, or Xcode on macOS for iOS).

```bash
# Run the desktop tests of every module (or of one: ./gradlew :core:notee:desktopTest)
./gradlew desktopTest

# Launch desktop app in dev mode
./gradlew :composeApp:run

# Build Android debug APK
./gradlew :androidApp:assembleDebug
```

> **Note on `local.properties`:** Building from source works completely without secrets. `local.properties` is only needed if you want to configure your own Google Drive OAuth desktop client secret (`DRIVE_CLIENT_SECRET`); otherwise Google Drive sign-in is simply disabled in that build.

For release packaging scripts, see `tools/release.sh` and `tools/installer/`.

---

## License &amp; Trademarks

- **Source code:** Licensed under the **GNU Affero General Public License v3.0 (`AGPL-3.0`)** — see [LICENSE](LICENSE). Any redistributed modified version or network/hosted service running modified Noteelus code must disclose its full corresponding source code under AGPL-3.0.
  - `Copyright (C) 2024–2026 Noteelus`
- **Trademarks &amp; branding:** The **Noteelus** name, wordmark, and hashtag logo (`branding/`, `composeApp/icons/`) remain trademarks of the author. If you distribute a fork, please use a distinct name and icon.
- **Third-party notices:** Copied/adapted open-source source components and their respective licenses are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

---

## Security &amp; Support

- Security vulnerabilities: see [SECURITY.md](SECURITY.md) or email [noteelus-support@googlegroups.com](mailto:noteelus-support@googlegroups.com).
- Bug reports &amp; feature requests: [GitHub Issues](https://github.com/Noteelus/noteelus.github.io/issues).
