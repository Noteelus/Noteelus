# Comic Library & Reader

Store, organize, and read comic books, manga, and illustrated albums inside Noteelus. Open **Library** from the toolbar or sidebar to browse your collection in a full-pane workspace, completely offline, synced via Google Drive, or streamed over your local Wi-Fi.

::media{light="/assets/guide/guide-library.jpg?v=6" dark="/assets/guide/guide-library-dark.jpg?v=6" alt="Noteelus Comic Library showing the infinite Continue Reading carousel, 3D collector folder boxsets, 3D series stacks, and status filters" caption="The full-pane Comic Library in Noteelus with the Continue Reading carousel, 3D collector folder boxsets, 3D series stacks, and status filters."}

## Supported Formats, Importing & External Folders

Noteelus reads `.cbz`, `.cbr`, `.cb7`, `.cbt`, and `.pdf` files.

- **Import comics**: Click **Import comics** to add files straight into your active Space.
- **Note attachments**: Any comic or PDF marked as a comic attached to a note appears in the Library automatically.
- **External folders**: Open **Sources** to link folders on your computer, phone, or tablet without copying files into your notes. Linked folders create a portable `.noteelus-comics/` cache so reconnecting a drive skips redundant rescans. Choose your preferred auto-refresh timing (**Manual**, **On open**, **On close**, or **Open & close**).
- **Duplicate Detector**: When two files share the same content or match closely across folders, Noteelus flags them in **Sources** so you can review and clean up duplicates.

## Organizing & Browsing Your Collection

- **Continue Reading carousel**: Resume recent series and albums from the infinite carousel at the top, with the active cover centered. Hide individual items directly from the carousel, and restore hidden entries anytime from the collapsible list in **Sources**.
- **Folders & All views**: Switch between **Folders** (nested subfolders shown as 3D collector boxsets with breadcrumbs) and **All** (flat collection view). Multi-volume runs appear as 3D physical stacks of real covers.
- **Filters, sorting & Quick Search**: Filter by **All**, **Favorites**, **Reading**, **Unread**, or **Read**. Sort by Recent, Recently added, Title (A to Z), or Reading Progress. You can also search comics directly from Quick Search (`⌘P` / `Ctrl+P`).
- **Series & Album Detail view**: Open any series or standalone album to view a blurred hero banner, synopsis, credits, volume grid or list, and **In the same spirit** recommendations (Story & theme, Artwork style, Same creators).

## Multi-language Metadata & Semantic Search

- **Online metadata lookup**: Edit any comic's details or run batch auto-fill from **Sources**. Lookups adapt automatically to your app language using BnF SRU (French), Apple Books, Google Books, MangaDex, localized Wikipedia, Open Library, and Jikan. Turn on **Auto-enrich on open** if you want new series completed automatically.
- **Comic Semantic Search (desktop)**: When semantic search is enabled, Noteelus indexes series and standalone albums by story, theme, and artwork style (with an optional toggle to include interior pages). Re-indexing runs automatically when files or metadata change, and vectors sync to mobile devices via Google Drive.

## Built-in Reader

- **Page layouts & direction**: Switch between single page, smart double-page spread, and vertical Webtoon scrolling. Choose Left-to-Right (LTR) or Right-to-Left (RTL) manga direction.
- **Desktop keyboard navigation**: Turn pages with Left/Right Arrow keys or Space, jump to the first or last page with Home/End, and close the reader with Escape.
- **Zoom, bookmarks & image controls**: Use Fit Page, Fit Width, Fit Height, Original size, or the adjustable magnifying loupe. Save page bookmarks, pick a backdrop preset, and adjust brightness, contrast, gamma, or rotation. Returning a finished comic to page 1 keeps its Read status.

## Local Offline Translation (Desktop)

Translate comic books, BD, manga, and webtoons directly on your computer without sending pages to any remote service.

- **Install a pack**: Open **Settings > Local inference** or click the **VO/VF** button inside the reader to install **Comics & BD** (required for Latin scripts and translation), plus the optional **Manga & Manhwa** pack for vertical Japanese, Korean, and Chinese text.
- **Translate a page or a volume**: Open the **VO/VF** popover (`Shift+V`) to pick source and target languages, then translate the current page or the whole volume. Bubble interiors are cleaned while keeping hand-drawn outlines and drawn logos intact.
- **Switch, peek, retouch, or delete**: Press `V` to toggle between the original page and the translated layer, hold `O` to peek at the original, switch lettering styles, edit or retouch individual bubbles, or delete a saved translation with one click.
- **Export & mobile viewing**: Export a standalone translated `.cbz` copy from the reader popover. Phones and tablets display saved translation layers synced through Google Drive or local Wi-Fi (LAN) without running any translation models on mobile.

Installing the **Comics & BD** pack also unlocks the offline translator, editor writing assistant, **Ask my notes**, and **Magic Eraser** described in [Local AI, Translation & Magic Eraser](/guide/local-ai/).

## Google Drive Sync, LAN Streaming & Backups

- **Google Drive sync**: Reading progress, bookmarks, favorites, and metadata edits (`comics-state.json`), anchored external folder catalogs (`comics-catalog.json`), and semantic vectors (`comic-semantic-index.nidx`) sync automatically across your signed-in devices.
- **Local Wi-Fi (LAN) streaming**: In **Sources**, enable the built-in LAN library server with its 6-digit access code. Nearby devices on the same Wi-Fi detect the library automatically so your iPad, Android device, or second computer can browse covers and stream pages with no IP typing (manual address entry stays available as a fallback).
- **Portable backups**: Export your reading progress and metadata edits to a JSON file from **Sources**, or import a backup on another device.
