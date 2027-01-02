# Changelog

All notable releases of Noteelus are documented here.

## [1.0.387] - 2027-01-02
- **Reading orders Publication / Chronological switcher**: replaced the Reading Order `100% View` toggle with a **Publication / Chronological** switcher on the Covers timeline, displaying optional in-universe era labels (`eraLabel`) and preserving focus across mode switches. Added `timelineOrder` and `eraLabel` support in synced reading orders and MCP tools.
- **Hidden titles (`Masqués`) and smoother Comic Library**: hide collections, series, or individual comics behind biometrics (Touch ID, Face ID, Windows Hello) or an optional dedicated password. This acts as an app-level filter with no archive encryption, syncs rules via Google Drive, and hides items across Library, Search, Quick Open (`⌘P`), LAN sharing, and MCP while continuing background semantic indexing and metadata enrichment for hidden titles. Removed list/grid hover hide menus and card eye badges, simplified the `Masqués` tab and active hide button tint, moved filter/lock work off the UI thread with LRU snapshot caching, eliminated 1-frame transition flashes and dimming stalls, fixed Continue Reading carousel selection flicker when entries change, switched card hover animations to draw/layer-only updates, and re-extract covers when an external comic archive is modified in place.
- **Comic Library Stats & Taste Discovery**: added a **Stats** view next to **Folders** with 5 reading KPIs (removed the streak card), preview interior pages inside the featured random-pick card (clickable to open directly at that page), a compact reduced layout linked to the Grid/List toggle (and list layout inside drill-down views), preserved comic taxonomy anchors during note indexing, and local AI genre, art-style, universe, and mood recommendations.
- **Built-in Local AI tools (Desktop ONNX)**: added a standalone offline **Local Translator** (top bar, floating window, Tiny Noteelus, clipboard history, and OCR), Note Editor **Writing Assistant** (translate, spellcheck, rewrite, summarize, structure meeting minutes, extract tasks to Agenda, auto-organize) with dedicated icons for every menu action and dialog header, **Ask my notes** Mini-RAG in search, and **Magic Eraser** (LaMa) in the Image Editor.

## [1.0.376] - 2027-01-02
- **Built-in local comic & manga translation (Desktop ONNX)**: translate comic books, BD, manga, and webtoons offline directly in the Comic Reader (`V` to toggle VO/VF, `Shift+V` popover, hold `O` to peek VO). Install one of two simple ONNX packs under **Settings → Local inference** (**Comics & BD**, plus optional **Manga & Manhwa**) or directly from the reader popover. Uses **Qwen3-1.7B INT4** ONNX for contextual translation, **Apple Vision OCR** on macOS (PP-OCRv5 / Manga-OCR fallback), pixel-exact bubble interior cleaning that preserves hand-drawn outlines and drawn logos, bundled SIL OFL lettering fonts (`Comic Neue`, `Patrick Hand`, `Patrick Hand SC`), single-page or whole-volume translation, one-click **Delete translation**, inline retouch mode, standalone translated `.cbz` export, AES-256-GCM encryption in locked containers, and zero-ML viewing on mobile over LAN or Google Drive.
- **Settings → Local inference**: unified local semantic indexing and offline comic translation into a dedicated **Local inference** section with a clearer microchip icon, simplified pack selection, and hardware-adapted execution.
- **Graduating from Beta (since 1.0.363)**: per-comic manual reader framing with ephemeral pinch-zoom, Continue Reading **Details** CTA and preserved folder scroll, resilient external disk / LAN handling with incremental state-only Drive sync, iOS encrypted containers, resizable Markdown tables, and Comic Library MCP tools.

## [1.0.373] - 2027-01-02
- **Local Comic/BD/Manga/Webtoon translation (Desktop ONNX + Local LLM)**: new `:data:comictranslation` module with optional SHA-256 verified ONNX model packs (RT-DETR-v2 detector, PP-OCRv5 Latin/Korean/Chinese, Manga-OCR, LaMa inpainting, M2M100-418M) configurable in **Settings → Semantic Search → Comic translation (local)**, plus optional Ollama / LM Studio full-page contextual translation with series glossaries. Includes non-destructive persistent VO/VF sidecar layers (`V` toggle, `Shift+V` popover, hold `O` to peek VO), bundled SIL OFL comic fonts (`Patrick Hand`, `Patrick Hand SC`, `Comic Neue`), inline retouch mode (with 1-click drawn SFX → LaMa conversion), standalone translated `.cbz` export, AES-256-GCM encryption for sealed containers, and LAN/Drive zero-ML viewing bridges for mobile devices.
- **Markdown table layout & Comic Reader polish**: propagate resized table column widths and row heights across all columns/rows, adapt embedded cell images to available cell size, use grey highlight for table resize handles, and display a solid blue Reading Order button when a saved order exists.

## [1.0.371] - 2027-01-02
- **Per-comic manual reader framing & ephemeral pinch-zoom**: lock custom zoom and framing per comic across page turns while keeping temporary per-page pinch-to-zoom, one-finger pan, and double-tap zoom that reset on page turn, plus zero-freeze page-turn swipes.
- **Continue Reading details & Library scroll preservation**: added a direct **Details** CTA on the active Continue Reading card, moved Mark Read / Put away / Ignore into a top-right overflow menu, preserved per-folder scroll position when returning to the Library, and reset scroll cleanly on search, filter, sort, and layout changes.
- **External disk / LAN resilience & lower iPad thermal load**: dynamic external comic drive disconnect/reconnect handling with live LAN updates, incremental state-only Drive sync while reading, paused UDP discovery/watchdog during reading, individual metadata enrichment for one-shots, and accent-tinted Reading Order buttons when a saved order exists.
- **iOS encrypted containers, resizable Markdown tables, and Comic MCP tools**: enabled encrypted containers on iOS via CryptoKit/CommonCrypto, added column and row resizing in rendered Markdown tables, and exposed Comic Library MCP tools.

## [1.0.363] - 2026-12-31
- **Google Drive Comic Cover sync fix & live status**: cached local comic covers now sync to Drive (`Noteelus/ComicCovers`) even when the external drive is unplugged, prioritizing ongoing and recent readings in a fast initial 2 MiB pack, with HTTP error logging and a dedicated **Thumbnails** progress and manual sync section in **Sources → Google Drive backing**.
- **Transparent Drive comic backing queue & dismissed-item exclusion**: comics dismissed from *Continue reading* are excluded from automatic Drive backing (and removed from Drive if previously backed, while manual requests still take precedence). **Sources → Google Drive backing** now lists every backed, uploading, queued, waiting-for-disk, or failed volume with live status and one-click cancellation for manual requests.

## [1.0.362] - 2026-12-31
- **Google Drive cloud backing & on-demand requisition for Comic Library**: external comic volumes actively being read are automatically backed to `Noteelus/ComicCloud` on Google Drive so they remain readable on any device without the disk (HTTP Range streaming for `.cbz`/`.cbt`, streamed temp caching for `.cbr`/`.cb7`/`.pdf`). Volumes are permanently deleted from Drive once marked read to free quota immediately. Offline or local portable volumes can also be requested/staged on demand via Drive (`comics-state.json` sync), with status badges (`Drive`, `Requested`, `%`) and a dedicated management section in **Sources → Google Drive backing**.
- **Interactive 1:1 touch pager & tap-centered double-tap zoom**: Comic Reader touch swiping now tracks the finger 1:1 with velocity/spring physics, rubber-band edges, and adjacent spread preloading. Double-tap zoom centers directly on the tapped point with smooth spring animation and viewport-flush pan clamping.
- **iPad external folder picker & bookmark persistence**: fixed folder picker presentation on iPadOS and hardened security-scoped bookmark persistence and `NSFileCoordinator` scanning across launches.

## [1.0.357] - 2026-12-31
- **Full-stack Comic Library performance pass (`16k+` libraries)**: bounded LRU cover memory cache with single-flight dedup and pre-blurred backdrops, direct Skia JPEG downscaling and blur, 4-way parallel cover I/O and pipelined Drive cover pack sync, cached O(1) LAN catalog lookups with zero-allocation LAN header scanning, pre-dequantized in-memory semantic similarity corpus (zero SQLite queries per lookup), viewport-virtualized Reading Order timeline (`220 dp` overscan) with `Canvas` condensed matrix, and zero-recomposition hover animations.
- **Google Drive cover pack GC & `explorer-order.json` deduplication**: Drive cover sync now filters downloads strictly to live catalog keys (preventing deleted covers from resurrecting), safely garbage-collects 100%-dead packs and compacts ≥50%-dead mixed packs, merges and cleans duplicate cover manifests, and automatically deduplicates `explorer-order.json` while preserving the newest reorder.

## [1.0.356] - 2026-12-31
- **Automatic Google Drive Comic Cover Pack sync**: external comic library cover thumbnails now sync automatically across Desktop, iOS, and Android via compact, immutable 10 MB binary packs (`Noteelus/ComicCovers/pack-*.nccp`, ≤ 220 px Q72), prioritizing series-lead covers first, checkpointing after each pack for seamless resume, and skipping already-cached covers without overwriting local originals.

## [1.0.355] - 2026-12-31
- **LAN Comic Library cover distribution fix**: LAN remote comic entries (without a local file path) now fetch, cache, and decode cover thumbnails immediately over LAN with 6-way parallelism, zero-flicker handoff to Coil3, and 400 ms snapshot coalescing for large libraries.
- **Direct "Continue (#N)" action on folder Reading Order banners**: added an accented primary **Continue (#N)** button next to **Open timeline** on the Hero Fondu folder banner, launching the active frontier issue directly with the full reading order playlist.
- **Redesigned Reading Order Overview scrubber**: replaced the multi-row mini-dash box and orange grip bars with a sleek single-band 8 dp capsule rail, floating monochrome optical viewport lens, and a single focal coral frontier pin.

## [1.0.354] - 2026-12-31
- **Seamless "Hero Fondu" Reading Order banner (P2)**: replaced the dark boxed banner inside collection folders with a frameless cover-derived ambient wash that fades cleanly into the native Light and Dark background, paired with an animated 3-cover fan on the left and clean native-ink editorial controls on the right.

## [1.0.353] - 2026-12-31
- **Adaptive Reading Order banner & 1-click folder creation**: collection folders now display a full-width Reading Order banner with an adaptive blurred backdrop composed from up to 3 covers of the order, an inline horizontal mini-timeline centered on the active frontier, a direct Edit button, and a 1-click **+ Reading order** pill when a collection folder has no reading order yet.
- **Pure filigree Read indicator & Overview hover polish**: replaced opaque green read badges with a refined zero-fill white filigree ring & checkmark that dissolves on hover, and fixed transparent/oversized hover zoom and z-index pop on missing Reading Order covers.
- **Reliable iPad/LAN Comic Library sync**: live LAN catalogs and strictly newer Drive Cloud catalogs now supersede stale unplugged local USB indexes (eliminating phantom offline tomes and surfacing newly added comics & folder moves), with automatic LAN ETag refresh on app resume (`ON_RESUME`) and `relativePath` included in the LAN ETag.
- **Notes Map & LAN shutdown fixes**: replaced clipped Material 3 checkboxes in the Notes Map filter popover with crisp custom 18 dp checkboxes and wrapped long labels; silenced spurious `[comic-lan] accept_failed` diagnostic noise on clean app shutdown.

## [1.0.352] - 2026-12-31
- **Collection folder Reading Order cards**: reading orders matching series inside a collection folder (such as *Terre d'Arran*) now appear directly as an item card at the top of the folder in both Grid and List views with cover fan and reading progress.
- **Single-album semantic similarity fix**: non-standalone single-album comics and intégrales (such as *Cellule Poison Integrale*) now resolve to their indexed `series|...` semantic key instead of `album|...`, restoring **Similar series** (Story & Artwork) recommendations.

## [1.0.351] - 2026-12-31
- **Folder-opened semantic similarity**: series opened from the **Folders** view now map back to their canonical indexed series key so **Similar series** (Story & Artwork) works everywhere, without recommending split subsets of the same folder.
- **Reading Order polish**: removed the global **Orders** button from the root Comic Library toolbar (keeping it contextual inside series pages), enlarged centered read check medallions that fade cleanly on hover to reveal full artwork (in both Reading Order and Series Detail), fixed duplicate `T.T02` issue labels, added crisp `2.25×` hover zoom on Overview miniature covers, and redesigned the viewport scrubber as a 24 dp minimap lens with outside dimming and grip handles.
- **Pinned search scroll**: typing, clearing, or re-ranking Comic Library search results keeps the grid cleanly pinned to the top without interfering with manual scrolling afterward.

## [1.0.350] - 2026-12-31
- **60–120 FPS Comic Browse Mode**: single spring `Animatable` per row, mouse-only hover guard, direct GPU canvas drawing without multi-layer shadows or live blur, and 420 px thumbnails for fluid scrolling and expansion on desktop and iPad.
- **Drive attachment upload resilience**: plain uploads now run strictly smallest-first so tiny files never stall behind large media, in-flight uploads abort on the next chunk when removed from all notes, and upload errors are recorded in diagnostics.
- **Effortless mobile file opening & sharing**: tapping non-Quick-Look files on iOS/iPadOS (such as `.conf`) falls back cleanly to the native Share / Open-in sheet, and every attachment Share button now leads with native **Share / Open in…** (iOS & Android) using the file's readable name.
- **MCP destination resolution**: `create_note` and `move_note` resolve existing Containers before creating a duplicate root folder when passed a Container name in `folder`.

## [1.0.349] - 2026-12-31
- **Series detail parent collection breadcrumb**: when a series or standalone album sits inside a parent collection folder, clickable folder pills appear beside the Back button so you can jump straight up to the parent collection even when opened from Continue Reading, Search, or Similar series.
- **Browse Mode polish & tablet UX**: removed orange hover border in favor of quiet monochrome framing, replaced per-tile animation with a synchronized zero-recomposition spring `Layout` (`ContentScale.Crop` continuous transition, 680 px thumbnails), and enabled the full 4×6 touch accordion on tablets (1st tap expands complete page, 2nd tap opens Lightbox).
- **Reading Order icon & Collection folder borders**: redesigned the Reading Order icon as a clean S-curve route, and fixed bottom-corner clipping on Collection folder pocket borders with a continuous inset contour.
- **Stricter Manga/RTL detection**: prevented Western BD/comics that casually mention "manga" from being tagged RTL during metadata lookup or batch enrichment.

## [1.0.348] - 2026-12-31
- **Comic Reading Orders**: adaptive single-series and multi-series reading orders (Overview with Covers / 100% View toggle, cover-bleed series banners, vertical active reading frontier, scrubber bar, synchronized visual reading strip), 3-tab Creation Studio (From library, Organize & missing issues, Import Markdown tables from Noteelus notes), and Google Drive sync (`comics-state.json`).
- **Comic Browse Mode (Mosaic)**: 24-page asymmetric 4×6 editorial mosaic integrated directly under the Series/Album hero banner with calm single-row complete-page accordion hover, Spoiler-safe (35%) toggle, and full-screen Lightbox with direct jump to reader at any page.

## [1.0.347] - 2026-12-30
- **Refined Collection folder tiles**: replaced the hollow outer collector frame and side stripe with a clean matte pocket holding organically fanned covers that spread and lift smoothly on hover.
- **LAN Comic Library UX & persistence**: fixed Light/Dark contrast on access-code inputs and disabled connect buttons, enabled the numeric keypad for 6-digit codes, remembered paired servers when disconnecting (with one-tap reconnect), and added passive background rediscovery while Library is open.
- **LAN comic semantic search sync**: syncs indexed comic story and artwork vectors directly over LAN (`/v1/semantic`, ETag-cached) and supports live remote semantic query embedding (`/v1/semantic/embed`) on iPad and Android.

## [1.0.346] - 2026-12-30
- **Automatic LAN Comic Library discovery**: Noteelus now discovers shared Comic Libraries automatically on your local Wi-Fi (matching LAN Spaces) with one-tap selection and a 6-digit access code; manual IP entry remains available as a collapsed fallback.
- **Synced hidden Continue Reading items**: excluding or restoring entries in the Continue Reading carousel now syncs across all signed-in devices via Google Drive (`comics-state.json`) with cross-source matching.
- **Refined collector folder tiles and series detection**: peek covers inside 3D subfolder collector tiles rise cleanly above the top rim with a wider horizontal fan, and folders whose only subfolders hold a single issue now display as a Series instead of a Collection.

## [1.0.344] - 2026-12-30
- **LAN Comic Library streaming**: host an external Comic Library over local Wi-Fi/LAN with a 6-digit access code so iPad, Android, and secondary desktop devices can browse covers and stream pages even when the hard drive is attached to another machine.
- **Multi-language comic metadata lookup and batch enrichment**: automatically adapts metadata sources to the app language (BnF SRU, Apple Books, Google Books, MangaDex, localized Wikipedia, Open Library, Jikan), adds an auto-enrich toggle, cleans torrent/pack naming noise, normalizes macOS NFD titles, and protects user titles/series from bad overrides.
- **Multimodal comic semantic search and full Drive sync**: indexes comic series and standalone albums by story/theme and artwork style (with optional interior pages), adds change-aware auto re-indexing, debounces comic Drive syncs, syncs semantic vectors incrementally and on cancel, and pulls reading progress, metadata, external catalog, and semantic vectors immediately on opening Library.
- **Redesigned Continue Reading and Library polish**: infinite GPU-accelerated Material 3 Continue Reading carousel with persistent selection and collapsible hidden-items list, standalone album hero detail view, keyboard navigation in the desktop reader, comic search in Quick Open (`⌘P`), refined 3D collector folder tiles showing more cover artwork, duplicate detector, and preserving read status when returning to page 1.
- **Synced manual Explorer order**: custom folder and note ordering in the Explorer now synchronizes across devices via Google Drive.

## [1.0.325] - 2026-12-30
- Automatic Google Drive comic catalog sync: synced catalogs now run automatically on startup, app resume, periodic sync, and when opening the Comic Library, with isolated post-sync callbacks and error diagnostics so external libraries appear reliably across iPad, Android, Desktop, and Web.
- Fixed offline comic cover hover rendering: replaced translucent cover alpha (which let drop shadows bleed through) with opaque desaturated covers, subtle offline elevation, and neutral muted hover borders across the Library and Series Detail views.

## [1.0.324] - 2026-12-30
- Google Drive comic catalog anchoring: external Comic Library folders are now synced as a compact DEFLATE-compressed catalog (`comics-catalog.json`, with no cover images or local file paths) alongside `comics-state.json`. Devices without the external drive connected (iPad, phone, second desktop, Web) can browse the full folder hierarchy, series, metadata, search, and synced reading progress offline, and hand over without duplicates via content fingerprints when the drive is attached locally.
- Steady-state hash-gated catalog sync: `catalogHash` skips downloads and uploads when the remote catalog is unchanged (zero bytes transferred). Removing a folder propagates tombstones across devices, and cloud-synced sources show a dedicated cloud row in the External Folders dialog.

## [1.0.323] - 2026-12-30
- Tablet Mode header dot: in note-alone mode, removed the vertical left-edge tab (keeping a symmetric `8 dp` margin) and moved the restore-both-panes action to the green dot in the note's top-right header.
- Comic Library cleanup and naming: filtered out orphaned and trashed-only Drive UUID remnants, preserved original filenames (`titleOverride`) on standalone comic imports so synced titles remain readable across devices, and hid the filter bar when the library is empty.

## [1.0.322] - 2026-12-30
- Visual-first Comic Series Detail view: full-bleed blurred hero banner with a proportional Continue button and inline progress pill, adaptive 3D cover grid by default with a `Grid | List` switcher, de-duplicated volume captions, and hover quick actions (favorite and edit metadata).
- SideStore wireless iOS/iPadOS source: published `https://noteelus.github.io/ios/source.json` alongside an unsigned `.ipa` release asset for cable-free updates and renewals via SideStore or AltStore.

## [1.0.321] - 2026-12-30
- Redesigned Comic Library UI: replaced flattened series tiles with a hierarchical folder browser (`Folders | All` toggle and clickable breadcrumbs) preserving full nested subfolder depth. Subfolders now appear as 3D collector boxsets with a sculpted folder-tab cutout and cover preview, multi-volume series render as 3D physical stacks of real covers, missing thumbnails use a clean flat matte placeholder with a larger open-book icon, and hover feedback uses a subtle 3D lift instead of rectangular Material ripples.
- Configurable external folder auto-refresh: replaced the fixed 5-minute cooldown with a per-device refresh mode (`Manual`, `On open`, `On close`, or `Open & close`) in the External Folders dialog.
- Recently added sort: added a `Recently added` sort order across the Comic Library toolbar and mobile floating island.
- Reader and progress fixes: fixed the bottom scrubber preview bubble jump while dragging, added progress reset from `In progress` back to `Unread` in both the Library edit dialog and the reader HUD, and ensured comics auto-mark as `Read` upon reaching the end across Single, Double-page, and Webtoon modes.

## [1.0.320] - 2026-12-30
- Full-pane Comic Library: the Library now fills the main workspace pane (matching the Semantic Map and Agenda) with adaptive multi-column List layout, unified navigation/back handling, and cleaner transitions when opening notes or whiteboards.
- Portable `.noteelus-comics/` sidecar cache: external comic folders now export and reuse a device-independent index (`index.json`) and streaming cover pack (`covers.ncov`) across Desktop, iPadOS/iOS, and Android, paired with mutex-locked startup loading and a 5-minute auto-refresh cooldown so reconnecting a drive never triggers redundant rescans.
- Background-first indexing and smoother UI: moved scanning, archive reading, JSON persistence, and cover decoding onto `IoDispatcher` with bounded 2-worker concurrency, throttled progress and checkpoint writes, detached background portable cache export, and off-main library item assembly for large collections.
- Upgraded Comic Library search: added pure-Kotlin accent-insensitive matching, out-of-order multi-word and numeric issue matching, typo-tolerant fuzzy matching (bounded Damerau-Levenshtein), relevance ranking, live match count, wider full-pane search field, and `⌘F`/`Ctrl+F` focus with `Esc` to clear.

## [1.0.319] - 2026-12-30
- Library external folders: PDFs are now indexed automatically alongside `.cbz`, `.cbr`, `.cb7`, and `.cbt` files without needing a per-folder toggle, and rescans are now truly incremental (no progress bar or re-work on unchanged files, moved/renamed files reuse cached info and covers via `fp_` fingerprints, unreadable files are not retried until modified, and external cover pruning preserves internal comic covers).
- Library performance and reliability (10,000+ comics): single-open archive indexing with bounded parallelism (4 concurrent workers), persistent app-scoped external library store so closing Library does not cancel ongoing scans, race-safe folder removal, unique UI keys for duplicate files and standalone series collisions, virtualized Series Detail view (`LazyColumn`), cached item metadata/search strings with debounced background filtering, single-pass filter counts, diff-only Drive merge upserts, and cancellable reader page prefetching.
- Library UX and localization: persisted Series/Grid, Grid/List, and sort preferences per device, case-insensitive series grouping, issue-number ranking in French metadata lookup, distinct cancelled vs. invalid backup import feedback, and localized Manga/RTL, Cloud, and page-count badges across all 7 languages.

## [1.0.316] - 2026-12-28
- Mobile Explorer Space swipe fix: moved pull-to-refresh inside each vertical list and only onto the active `HorizontalPager` page (plus deferred drift-snapping with `collectLatest`), restoring smooth left/right touch Space switching without interfering with Drive pull-to-sync.

## [1.0.315] - 2026-12-26
- List crash fix (#8): fixed an `IllegalStateException` that could occur when scrolling or removing list items containing clickable links by reading `FirstBaseline` strictly during layout instead of after layout or during disposal (also fixed the same latent read on block frames).

## [1.0.314] - 2026-12-26
- Mobile Explorer pull-to-refresh: pulling down in the Explorer list (including in the empty space below the last container) now triggers a Google Drive sync with a themed refresh indicator.

## [1.0.313] - 2026-12-26
- Opt-in Beta update channel: added a **Receive beta updates** toggle in Settings → About (defaults to the Stable channel) with a Beta badge on beta update notifications so early builds can be tested without interrupting stable users.
- Media Library trash filtering: attachments referenced only by notes currently in the Trash no longer appear as unused files in the Media Library (and reappear automatically if the note is restored).

## [1.0.312] - 2026-12-26
- Agenda "+ Task" button prominence: switched the "+ Task" action in both full and compact/mobile agenda board headers to a solid accent fill with high-contrast text.
- Mobile touch long-press context menus: fixed long-press gestures in the rendered view (file chips, PDF/comic cards, note links, whiteboard previews, audio, web clips) so releasing the finger no longer triggers the underlying tap/open action, removed redundant row long-press drag in favor of block handles, and aligned touch long-press in the Media/Files library with the context menu (with double-tap to open).

## [1.0.311] - 2026-12-26
- Floating Comic Library modal: the Comic Library now opens as a floating modal dialog matching the Media gallery (with outside-tap dismissal, close button, Series Detail back handling, centered `🔍 • +` mobile floating island, and no left-panel or drawer access).
- Dark theme contrast and landscape covers: fixed dark-mode pill and circular button readability across Graphite, Ink, and Moka palettes, improved card separation on dialog surfaces, and restored full-width framing for landscape comic covers.

## [1.0.310] - 2026-12-26
- Modernized mobile Comic Library UI: removed the top hamburger header and permanent search bar in favor of a frosted bottom floating island (`☰ • 🔍 • +`) matching the rendered view, with liquid-spring expansion into inline search and quick actions (Import, Sources, Sort, Grid/List, Series) and auto-hide on scroll.
- Airier library layout and covers: switched phone view to a spacious 2-column grid, replaced tiny metadata pencil icons with a discreet `•••` button and long-press on covers, hid empty zero-count filter pills, upgraded Continue Reading into wider hero cards with a play button, and refined landscape cover framing.

## [1.0.309] - 2026-12-25
- Rendered view editing and clipboard fixes: inline pasting inside a single text block no longer splits into separate blocks, Android Gboard Enter and Backspace during IME composition work reliably, typing space at the end of highlight, color, underline, or code spans escapes outside the style, and pasting at style boundaries lands outside the preceding style.
- Touch selection, formatting, and links: formatting toolbar actions now apply directly to active touch selections (including multi-block selections), handle dragging across open details sections stays smooth, tapping outside dismisses selection cleanly without activating underlying cards or headers, and tapping whitespace beside a link places the cursor while long-pressing a link restores Edit/Remove link actions.
- Ergonomics and dead tap zones: completed editing, selection, copy, and deletion for text segments adjacent to attachments and inside callouts, made empty code fences and callout bodies directly editable, removed dead tap zones across dividers, empty-line gaps, code, quote, callout, and list margins, table captions, and PDF titles, and improved touch double-tap on details headers and keyboard/caret tracking.

## [1.0.308] - 2026-12-25
- Editable text next to attachments: text lines directly above or below PDFs and other attachments (separated by a single newline) are now editable directly in the rendered view. Tapping on or after the line places the cursor, typing, formatting, copy/paste, and cross-block touch selection all work, and pressing Enter opens a clean line between the text and the attachment.
- Pasting onto empty lines above blocks: pasting formatted or multi-block content onto an empty line directly above an attachment or block now keeps a blank separator line automatically.

## [1.0.307] - 2026-12-25
- Touch selection on headings: dragging the right selection handle down from tall H1 headings onto blocks below now tracks continuously without dead zones or moving-hitbox drops, and tapping outside a selection dismisses it reliably.
- Android native copy, cut, and paste: native toolbar Copy, Cut, and Paste now preserve Noteelus formatting and external HTML via `AndroidClipboard.getClipEntry()` and pre-collapse priming.

## [1.0.306] - 2026-12-25
- Free cross-block touch selection: long-pressing directly on text (at rest or inside an active non-empty field) now selects the word immediately without triggering Noteelus's block menu or row drag, and sliding extends the selection continuously across headings, paragraphs, lists, dividers, and attachment cards.
- Draggable selection handles and auto-scroll: added asymmetric, strictly non-overlapping start and end handles clamped inside screen margins and excluded from Android's Back gesture, with smooth edge auto-scroll, natural handle crossover, haptic feedback, and a fix preventing viewport jumps during selection drags.
- Touch selection bar and block menu access: updated the floating selection bar with Cut, Copy, Paste, Select all, Delete, a block actions menu button, and Close; block menus remain accessible via the left gutter or by tapping a block handle.
- Lossless cross-block copy and delete: copying across multiple blocks from the start of a heading, quote, or list item preserves its prefix and inline formatting, and cutting or deleting from the start of a heading leaves no stray `# ` marker behind.

## [1.0.305] - 2026-12-25
- Unified rich copy, cut, and paste: rebuilt the clipboard pipeline with embedded lossless Notee metadata inside clipboard HTML, a native `AndroidClipboard` wrapper, pre-collapse priming so Cut preserves formatting everywhere, and separate inline vs block payloads so a copied heading keeps `# ` on empty lines or in the raw editor while pasting cleanly inline inside existing text.
- External HTML paste: pasting formatted content from browsers, email apps, Google Docs, or Slack now converts headings, bold, italic, underline, strikethrough, inline code, code blocks, links, quotes, and lists into Notee formatting.
- Touch multi-block selection: added **Select blocks** and **Select entire note** to the touch text context menu along with a floating selection bar to extend up or down across adjacent blocks, tap to extend, cut, copy, paste, or delete multiple blocks at once.

## [1.0.304] - 2026-12-25
- Android and touch selection handles: excluded active selection handles from Android's Back edge gesture, paused drawer swipe-to-open while editing or selecting text, and added comfortable horizontal padding on touch so the left selection handle is never clipped or intercepted at the screen edge.
- Android and touch lossless paste: fixed copy snapshot expiry, Gboard composition diff detection, and pasting copied headings or formatted blocks into a new paragraph at the top of a note or onto an existing empty line so styling is preserved at the exact cursor location.

## [1.0.303] - 2026-12-25
- Rendered note editing: copying a full heading or quote and pasting it now keeps its heading level or quote formatting across all platforms, including Android's floating Cut/Copy/Paste toolbar and Gboard clipboard paste.
- Android and touch: long-pressing inside an active text or table cell field now belongs solely to the system text selection handles and toolbar without conflicting with Noteelus's block menu or drag gesture.

## [1.0.302] - 2026-12-25
- Android: fixed a crash when tapping or selecting text inline inside a rendered note caused by Compose requiring its native AndroidClipboard instance.

## [1.0.301] - 2026-12-25
- Library external folders and content fingerprinting: link external folders (local folders on Desktop, persistent SAF folders on Android, security-scoped folders on iOS) with incremental indexing, persistent cover caching, offline volume retention, and fast content fingerprints (`fp_`) that preserve reading progress, favorites, bookmarks, and metadata across drive moves, folder renames, and Drive/LAN sync.
- Library favorites, rich metadata, and backup: add a Favorites filter and toggle, editable writer, artist, publisher, year, genre, and summary fields, French metadata auto-fill via BnF SRU, MangaDex FR, Wikipedia FR, and Open Library, plus portable JSON backup export and import inside Library Sources.
- Library Editorial Catalog redesign: redesigned Library with a two-row header, always-visible search, Recent / A-Z / Progress sorting, compact Grid and rich Editorial List views, smart anti-crop framing for landscape covers, typographic editorial fallback covers, and a dedicated Series Detail view with synopsis and ordered volumes.

## [1.0.300] - 2026-12-25
- Library: **Library** now has its own dedicated bookshelf icon in the left rail, mobile/tablet drawer, and quick actions (`Shift+Cmd+D` on Mac and iPad, `Ctrl+Shift+D` elsewhere) with standalone search, direct comic/PDF import, scrollable reading-status filters, Series and Grid views, a Continue Reading shelf, and metadata editing with a direct link to the source note. **Media** returns to its original layout while continuing to open comic attachments directly.
- Comic reader: horizontal swipes turn pages across all fit modes (respecting Manga right-to-left order), single tap cleanly shows or hides the HUD, top and bottom controls now use floating islands adapted to phones and desktops (with a dedicated Fit mode menu), and the end-of-issue banner is now a compact, dismissible floating pill.

## [1.0.299] - 2026-12-25
- Comic book reader: open `.cbz`, `.cbr` (RAR4 and RAR5), `.cb7`, and `.cbt` archives directly in Noteelus on Mac, Windows, Linux, Android, iOS, and Noteelus Anywhere, plus an alternative **Read as comic** mode on any PDF attachment (classic PDF viewing stays the default).
- Comic reader controls: single page, smart double-page spreads (cover alone, automatic wide spread detection, manual page pairing shift), Western LTR and Manga RTL (auto-detected from `ComicInfo.xml`), continuous vertical Webtoon strip, Fit Page / Width / Height / 100%, magnifying loupe (`Z`), hover scrubber and filmstrip drawer, all-pages grid (`G`), GPU brightness/contrast/gamma and 90° rotation, multiple bookmarks (`B`), `ComicInfo.xml` details (`I`), and direct note bridges (crop a panel or insert a page into a note).
- Media > Comic Library: switch Media into **Comic Library** mode with a Continue Reading shelf, Series stacks and flat Grid views, All/Reading/Unread/Read filters, editable title/series/issue/Manga metadata, manual PDF opt-in, automatic Next/Previous issue navigation, and cross-device reading progress sync (Room, Google Drive, LAN, and encrypted AES-GCM sidecar inside locked containers).
- Drive Online-Only & Tiny Noteelus: comic covers sync as lightweight posters, `.cbz`/`.cbt` stream page-by-page over HTTP Range, `.cbr`/`.cb7`/`.pdf` download with a live progress bar, and OS-opened comic files launch directly in Tiny Noteelus with folder sibling navigation and one-click import into Noteelus.

## [1.0.298] - 2026-12-25
- Drive sharing: public Drive shares (including folders without Noteelus and Noteelus links) now sync across all your devices. The shared globe icon, Settings > Sharing, and the Share menu stay in sync on Android, iPhone, iPad, Mac, Windows, Linux, and Noteelus Anywhere when a share is created, switched, or stopped on another device.

## [1.0.297] - 2026-12-24
- Screenshot editor: the Highlighter tool now reads text lines on the screenshot. It shows a live vertical capsule preview sized to the line under the pointer, locks smoothly along the line when dragging horizontally, highlights a word on double-click, and uses Option (Alt on Windows/Linux) for a free rectangle.
- Mac: clicking a file or link in the tray popover or hover preview opens Finder or your browser without bringing Noteelus's hidden main window in front of other apps.

## [1.0.296] - 2026-12-24
- Tablet mode: the bottom bar and its orange switch are gone. The rail of the panel stays at the left edge of the window, and its first button opens the list of notes and closes it. Beside a single pane the list is a card. Over the editor and the note it opens attached to the rail, as on a phone.
- Tablet mode: going from the note to the editor or to both is quicker on a long note, and dragging the bar between them is smoother.
- Tablet mode: the app could close when the list of notes moved beside the note. Fixed.
- iPad, iPhone: a crash report you agree to send now says where in the app the crash happened. It still carries no text from your notes.

## [1.0.295] - 2026-12-24
- Mac, Windows, Linux: closing Noteelus while the smart search is still reading notes or pictures no longer crashes the app.

## [1.0.292] - 2026-12-24
- Sharing: a file shared by link or QR code can be protected with a 4-digit code. The page asks for it before it shows the files, and five wrong tries block it until you give a new one.

## [1.0.291] - 2026-12-24
- Sharing: **Share by link / QR code** gives a file or a note to someone on the same Wi-Fi who does not have Noteelus. They scan the code or open the link in a browser and download it from your device. A note arrives as a PDF with its attached files. No size limit. From Mac, Windows, Linux, Android, iPhone and iPad.
- Sharing between two Noteelus devices: files saved to the disk no longer have a size limit (150 MB before). They go from disk to disk, and the free space is checked first. Both devices need this version.
- Sharing between two Noteelus devices: a transfer longer than 30 seconds is no longer cut, a card shows its progress, and a cross cancels it.

## [1.0.290] - 2026-12-24
- Maps: the button that moves a 3D globe instead of turning it is now a hand, and each button of the zoom bar shows its name under the pointer.

## [1.0.288] - 2026-12-24
- Scrolling a long note or the editor takes about half the processor time it took, on iPad and iPhone above all: less heat and battery.
- Maps: every French commune of 2,000 inhabitants and more is now found offline, Bourgoin-Jallieu and Évry-Courcouronnes included. Two towns of the same name are told apart by their department.

## [1.0.287] - 2026-12-24
- Pictures: **Extract text**, in a picture's menu, reads the text of a photo, a receipt or a screenshot on the device itself. The text shows first and can be corrected, then goes under the picture or to the clipboard. On Mac, iPhone, iPad, Android, Windows, and on Linux with Tesseract installed. On Android it reads the Latin alphabet, and Chinese when the app is in Chinese.
- Mac: **Extract Text (OCR)** in the tray menu now finds the language of the text by itself, Chinese included (macOS 13 or later).

## [1.0.286] - 2026-12-24
- Maps: when a town is not in the offline list, the button under the search now says **Search again with online results**. Each result is marked offline or online.
- Maps: Dunkerque shows under its French name instead of Dunkirk.

## [1.0.285] - 2026-12-24
- Maps: the search for a stop now knows more than 62,000 cities and towns offline, instead of 7,467. In France, 1,900 towns instead of 61.
- Maps: a search online shows its results first, with the places before the streets, shops and bus stops of the same name, and says when the service did not answer.
- Maps: choosing a town in the editor's list writes its coordinates when its name alone is not enough to find it again.

## [1.0.283] - 2026-12-24
- Media: a **Filter** button on the selected file shows the files similar to it, excludes them, or excludes every file a note uses. The same choices are in each file's menu.
- Media: active filters now stand first in the row of file types, each with a cross to remove it. They add up with one another, with the file types and with the search.
- Tablet mode: the handle between the editor and the note is the desktop's coral bar with its three grips. A pane that has the window to itself keeps a small tab on the edge, which brings the other one back.
- Tablet mode: the note has its header as on the desktop, with its title, the note switcher and three dots: note alone, editor alone, full screen.
- Tablet mode: the editor's tabs and buttons stand in a band that matches the note's header.
- Tablet mode: a double tap on the note's title in its header renames it, and the on-screen keyboard's Done key confirms.
- Tablet mode: the notes panel that comes over the editor and the note now sits against the left edge of the screen, from top to bottom, as the drawer does on a phone.

## [1.0.282] - 2026-12-24
- Tablet mode: the editor is now on the left and the note on the right, as on the desktop.
- Tablet mode: the notes panel no longer covers the screen. It stands beside the note or the editor when one of them has the window, and comes over them, no wider than itself, when both show.
- Whiteboard on touch screens: a second finger moves and zooms the board without leaving a mark, a stylus draws while a finger moves the board, and the eraser end of a stylus erases.
- iPhone and iPad: the Agenda has a close button.

## [1.0.281] - 2026-12-24
- Added **Tablet mode** on wide Android tablets and iPad with a side-by-side split editor and note preview, two-column **Settings**, a side-by-side **Agenda** day note, and a **Tablet mode** option in Settings.
- Published Noteelus on the **Ubuntu Snap Store** (`sudo snap install noteelus`) and disabled the built-in self-updater inside Snap packages so `snapd` handles updates cleanly.
- Improved horizontal scrolling performance on wide tables in the editor.
- Refined the Ko-fi support button styling and tooltip in Settings **About**.
- Added Google Drive sign-in (PKCE + Keychain) and external keyboard `Cmd` shortcuts on iOS and iPadOS.

## [1.0.280] - 2026-12-24
- Fixed an issue where adding a new block with `+` in a single-pane rendered view did not consistently focus the text caret.
- Completed modularization of the codebase into 34 dedicated Gradle modules (`core`, `data`, `feature`, `composeApp`) with verified desktop, Android, iOS, Linux, and web builds.

## [1.0.278] - 2026-12-23
- Major performance optimization across rendered views, the editor, media storage, database flows, and search, eliminating lag on heavy notes including large multi-column Notee tables with images and checkboxes.
- Virtualized large rendered Notee tables to the visible viewport with pre-measured column metrics, per-row state isolation, lazy cell menus and resize grips, and memoized thumbnails.
- Accelerated Notee parsing and editing with lazy table and column nodes, primitive line buffers, inline markup fast-paths, cached table alignment and windowing, and asynchronous syntax highlighting on very large notes.
- Reduced memory and disk overhead with single-pass media directory scans, bounded Coil image memory caches, metadata-only Explorer database streams eliminating idle autosave churn, gated Deep Search indexing when search is closed, and tuned SQLite pragmas.
- Added a Ko-fi support coffee icon in the Settings **About** card.

## [1.0.277] - 2026-12-23
- Added image embeds and interactive checkboxes inside **Notee 1 tables**.
- Upgraded the video **Media Editor** with **Zoom**, **Spotlight**, **Blur**, and **Speed** effects, a hover-expanding effects pill with timeline drag-and-drop, a restart-from-beginning control, and a refined scissors icon.
- Upgraded the screenshot **Annotation Editor** with a **Background Tool** (abstract wallpapers and live effect sliders), movable and editable annotations with live curved arrows, compact grouped tool capsules and dropdown pills, and click-elsewhere deselection.
- Added a **3-2-1 recording countdown** overlay with macOS video pre-warm, recording audio dropdown and crosshair settings, direct Capture settings access from the tray gear, and fixed macOS region-selector crosshair tracking and OCR dimming overlay dismissal.
- Redesigned the mobile navigation drawer with a split rail and pill search header, renamed the **Files** library to **Media**, and fixed tile menu hover jitter and narrow-panel settings dropdowns.
- Formatted copied encrypted-container recovery keys as two 4-group lines matching the display, improved clipboard copy/paste reliability across LAN Space, Pretty View, and the tray popover, and added automatic detection of Gemini CLI and Gemini.app in MCP settings.

## [1.0.271] - 2026-12-22
- Fixed a staging race between background update pre-download and manual **Download & install** that caused delta updates to fall back to the full installer, and added cooperative patch cancellation plus delta fallback diagnostics.
- Added smooth edge fade on overflowing note tabs before trailing icons.

## [1.0.270] - 2026-12-22
- Added an **Install on my computer** guide in **Settings > Notes & data** on mobile and web with Share, Copy, and Open actions for the macOS, Windows, and Linux desktop installers plus Google Drive sync steps.
- Added 3 monospace editor fonts (JetBrains Mono, IBM Plex Mono, PT Mono) and 3 rendered view fonts (Inter, Literata, Nunito), with typography settings grouped by view.
- Added standalone file import and direct LAN send support in **Files**.

## [1.0.269] - 2026-12-22
- Fixed stray backslash escapes before apostrophes in French crash-reporting labels.

## [1.0.268] - 2026-12-22
- Added anonymous crash diagnostics (opt-out in Settings > About, scoped to the latest app release) to help detect and fix crashes faster.
- Hardened security across Google Drive sync and shared links, WebClip fetches, delta and full app updates, LAN rooms, local MCP server, encrypted vault snapshots, Android Autofill and intents, crash log redaction, and Noteelus Anywhere web sandboxing.
- Improved sealed video streaming fallback and suppressed benign shutdown interrupts.

## [1.0.267] - 2026-12-22
- Added in-app binary and tree delta updates (`.ndelta`, depth 3) across macOS Apple Silicon, macOS Intel, Windows, Linux AppImage, and Android with Zstandard (`NBDZ`) compression, deterministic JAR packaging, decoupled phone APK resources, and automatic full-installer fallback.
- Added Linux AppImage update metadata (`X-AppImage-*` desktop entry fields, embedded `.upd_info` `gh-releases-zsync` string) and `.AppImage.zsync` release artifacts for AppManager and AppImageUpdate compatibility.
- Improved Webclip cards to auto-fetch their initial snapshot, preserve block content on refresh, and support per-note auto-resync.

## [1.0.266] - 2026-12-21
- Enforced automatic zero-knowledge key fingerprint (`keyFp`) verification and self-healing for encrypted Google Drive attachments and video posters: unlocked devices verify sealed files before uploading, automatically replace stale or mismatched Drive copies from healthy local copies, stamp legacy Drive files in place once without re-uploading, and refuse local eviction unless Drive holds a verified current-key copy, replacing the manual file recovery flow.
- Refined desktop Explorer row hover interactions with an instant gradient hover pill, subtle 2dp icon nudge, and trailing icon tint transition.
- Vertically centered the right-side desktop tab bar buttons.

## [1.0.262] - 2026-12-21
- Added a freehand **Pen (`Dessiner`)** drawing tool to the desktop screenshot **Annotation Editor**, with smooth quadratic curve rendering, single-click dot placement, full stroke size and color support, Undo/Redo, and matching Skia PNG export.
- Decluttered **Files (`Fichiers`)** gallery tiles: removed the redundant hover expand icon, rotated the tile menu icon into vertical three dots (`⋮`) stacked cleanly underneath the top-right selection circle, and arranged top-left status badges (`🔒`, `☁️`, `0 note`, duplicates) horizontally so they never overlap card icons.

## [1.0.261] - 2026-12-21
- Made the desktop screenshot **Annotation Editor** window freely movable by dragging its top toolbar grip, margins, or footer bar without interfering with tool buttons or canvas drawing.
- Added a direct **Enregistrer…** (`⌘S` / `Ctrl+S`) action in the Annotation Editor footer to export the annotated screenshot straight to any folder on your computer while keeping the editor open.
- Added an **Éditer** button to the desktop clipboard expanded image preview so images opened from the tray/clipboard hover preview can be annotated directly in the Annotation Editor.

## [1.0.260] - 2026-12-21
- Fixed the three-dots (`•••`) menu button on **Files (`Fichiers`)** gallery tiles sitting shifted inward on touch/mobile when unselected; it now aligns flush top-right and slides smoothly beside the selection badge when selected or hovered.
- Improved **Noteelus Anywhere** (`/anywhere/`) sign-in persistence: page reloads stay signed in via tab-scoped `sessionStorage`, and an optional **Remember this device** toggle (off by default) keeps your temporary token across tabs and enables 1-click **Continue as…** reconnects without re-picking your Google account.

## [1.0.259] - 2026-12-21
- Fixed the **Files (`Fichiers`)** gallery flagging active whiteboard `.noteeboard` files and board-embedded images as unused `0 note` remnants; whiteboards now link cleanly to their note, display the board or note title instead of `fichier.noteeboard`, and hide the external Open action on raw `.noteeboard` files.
- Hardened remnant cleanup in **Files (`Fichiers`)** so local reference and safety checks always complete before trashing any remote Google Drive copy, preventing partial Drive deletions on protected files.

## [1.0.258] - 2026-12-21
- Launched **Noteelus Anywhere** (`/anywhere/`), the Compose Multiplatform WebAssembly app with Google Drive sync, encrypted vault support, Pretty View startup, direct Skia image decoding, RAM-only Range streaming for encrypted audio/video (with Safari support), and 1-click autoplay unlock.
- Added file diagnostics and cleanup in the **Files (`Fichiers`)** gallery: note usage counts, detection of corrupted files, local remnants, and Google Drive duplicates, plus cleanup actions.
- Added zero-config **Send by email** sharing across Explorer menus (notes, folders, containers) and attachments, consolidated attachment share menus, and added a **Shares (`Partages`)** section in Settings to inspect and manage shared items and LAN peers.
- Completed a UI simplification and DRYness pass across Agenda, Desktop Capture/Clipboard, Vault/Lock dialogs, Media Viewer/Editor, and Settings (~1,500 fewer lines of code) with pixel-verified visual parity, fixed mid-word text wrapping across all 7 locales, and refined Explorer shared badges and Trash group cards.

## [1.0.255] - 2026-12-20
- Added direct peer-to-peer **LAN file and note sending** with receive settings (save to disk, add to the open note, or create a new note), sequential incoming offer queueing, and hardened transfer handling.
- Grouped **Trash** notes in Settings by origin with colored cards, a filter field, and icon actions.
- Decluttered the mobile **Weekly Agenda** view with compact pluralized day summaries while keeping all event details and actions accessible.
- Redesigned **Webclip** cards as a compact mini-browser address bar.
- Cleaned up the **Audio Player** by removing the duplicate duration label and moving the Google Drive keep-local action into the metadata pill.
- Updated the website with cookie-free daily visit/download counters, public community metrics (`/community/`), and an updated `/stats/` dashboard.

## [1.0.254] - 2026-12-20
- Added native **Linux (`x86_64` AppImage, FUSE 3)** support with full desktop feature parity:
  - XDG data/config directory compliance (`$XDG_DATA_HOME`, `$XDG_CONFIG_HOME`), `$APPIMAGE`-aware autostart & MCP stdio bridge, and hardened XDG Desktop Portal file dialogs (`x11:<hex>` window handle).
  - Secret Service (`secret-tool`) keystore backed by an automatic encrypted machine-bound file keystore fallback (`LinuxFileNoteeKeyStore`, AES-256-GCM) when no keyring daemon is active.
  - X11 global hotkeys via JNA `libX11.so.6`, X11/Wayland screenshots (`grim` + multi-resolution `Robot`), PNG clipboard (`wl-copy`/`xclip`), concealed sensitive clipboard tracking, window listing (`wmctrl`), screen video recording with PulseAudio/PipeWire system audio (`wf-recorder` / `ffmpeg`), headless Chromium Webclip refresh, `xdotool`/`wtype` auto-type, `xdg-open` browser/file fallbacks, per-Space browser discovery, and close-to-tray safety when no tray icon is available.
  - Seamless in-place silent AppImage auto-updates (atomic replacement + automatic relaunch) with `xdg-open` folder fallback when non-writable.
- Clarified the macOS Apple Silicon download label across all 7 website languages (`Apple Silicon (M-series)` / `Puce M`).
- Fixed LAN Space rename propagation and self-healing across peers, and improved MCP search guidance so agents prefer `search_notes` or lightweight tree listings.

## [1.0.253] - 2026-12-18
- Overhauled local semantic search and multimodal embeddings (**EmbeddingGemma 2**):
  - Added anisotropy removal and note centroids (including linked attachments) in **Similar Notes**, plus adaptive z-score/margin thresholding and confidence-weighted RRF across **DeepSearch (`⌘P`)**, **Explorer**, **Files Gallery**, **Agenda**, **Settings**, and **Clipboard History**, dramatically cutting false positives.
  - Split ONNX Runtime mutexes (`text`, `vision`, `audio`) with interactive query priority so background image/audio indexing never stalls search, added a binary tokenizer cache (`tokenizer.json.nbt`), increased Vision/Audio CPU parallelism (~35% faster image indexing), added an in-memory vector cache (zeroed immediately on container/`AppLock`) with a query LRU cache, and switched unchanged attachments to fast head+tail fingerprinting with single-pass batch decryption for sealed notes.
  - Expanded content indexing: fixed whiteboard (`board` / `board-canvas`) and inline embed extraction, added `NotesMapNodeKind.DOCUMENT` for PDF/Office files on **Notes Map**, extracted `:::webclip` excerpts/domains, added Space/Folder path context and section-heading continuations, added page-by-page PDF indexing via PDFBox with a **Vision fallback for scanned PDFs** (first 3 pages), added `.xlsx`, `.pptx`, `.ods`, `.odp`, and source-code attachment support, and passed filtered multimodal titles to Vision, Video, and Audio encoders.
  - Added **PDF page badges (`p.N`) and jump-to-page** from `⌘P`/Explorer, a **Similar** reverse-similarity filter in the **Files Gallery** (Desktop and mobile), enriched **MCP** (`modality` & `page` in `search_notes`, plus new `find_similar_notes` and `search_attachments` tools), transparent **DEFLATE** compression for Drive semantic index sync, and an optional authenticated **LAN query-embedding relay** for mobile semantic search.
- Fixed quick-capture selector z-ordering above native popups and stabilized the capture pipeline.

## [1.0.252] - 2026-12-18
- Added YouTube-style left/right double-tap seeking (±5s) in mobile fullscreen and large-view video playback, with rapid follow-up tap chaining (`+10s`, `+15s`, `-5s`…), reliable thumb-hold double-tap timing, and a translucent seek indicator badge while keeping single-tap control toggling intact.

## [1.0.250] - 2026-12-18
- Enriched the built-in onboarding demo notes (without adding extra notes) with an embedded **Infinite Whiteboard** (`schema-atlas.noteeboard`) in *Atlas — Notes techniques* and *Syntaxe*, plus a **Webclip** bookmark card in *Syntaxe*.

## [1.0.249] - 2026-12-18
- Cached `appDataDirectory()` on Desktop and replaced repeated Windows `attrib.exe` subprocess calls with Java NIO `dos:hidden`.
- Virtualized editor `LineNumbers` to only compose visible viewport lines and cached gutter metrics and map fence checks, eliminating lag on long notes.
- Skipped full-document syntax highlighting on selection-only cursor movements in `NoteEditorSession`.
- Switched Windows Launch at Startup to direct JNA registry access, removed synchronous browser-launch waits on macOS/Linux, and batched `FileDeviceSettings` disk flushes.

## [1.0.248] - 2026-12-18
- Fixed severe UI and typing lag on Windows by caching `getPlatform()` once and replacing the per-recomposition `wmic` subprocess with a single JNA Windows registry lookup (`SystemManufacturer`).
- Fixed an Android crash in **Notes Map** (`IllegalArgumentException: Software rendering doesn't support RuntimeShader`) by rendering `RuntimeShader` directly on the hardware-accelerated Compose canvas instead of an offscreen `ImageBitmap`, with automatic Compose oval fallback on software canvases.
- Fixed crash report URL truncation for oversized `crash.log` entries so the newest crash's exception header and top stack frames are preserved instead of truncated from the top.

## [1.0.247] - 2026-12-18
- Replaced the legacy macOS `osascript` notification fallback with native **UserNotifications** (`UNUserNotificationCenter`) integration in `libnoteelus_capture.dylib`: Agenda reminders now appear as genuine macOS Notification Center banners with the Noteelus app icon, structured title/subtitle/body hierarchy, Notification Center thread grouping, foreground presentation, click-to-open navigation to the exact task or event (including cold launches), and scheduled delivery when reminders are queued.

## [1.0.246] - 2026-12-18
- Fixed the **Notes Map** mobile portrait layout: split the top bar into a 2-row compact header so Search, Spaces, Filters, and Close stay unclipped, prevented the bottom legend from colliding with zoom controls, and balanced labels across unindexed rings.
- Fixed the **Whiteboard** mobile editor chrome so floating toolbars stay clear of the phone status bar and navigation bar (`safeDrawingPadding`), and fixed camera jumps when releasing one finger after a two-finger Hand pinch-zoom.

## [1.0.245] - 2026-12-18
- Removed the 50 MiB file limits across **MCP** (`attach_file` and `read_attachment`), **Semantic Search** media/document indexing (including loopback HTTP Range streaming for encrypted audio and video without writing plaintext temp files to disk), and **`.zip` import** (refactored `ZipArchive` and DEFLATE to stream from disk via `RandomAccessByteSource` on Desktop, Android, and iOS).

## [1.0.244] - 2026-12-17
- Eliminated contour aliasing in **Notes Map** by increasing the world-space contour texture cache cap to Retina resolution (`1024px`) with bicubic `FilterQuality.High` blitting and smoother analytical SkSL anti-aliasing, and tuned the subtle `24dp` background dot matrix for both Light and Dark themes.

## [1.0.243] - 2026-12-17
- Made **Notes Map** panning, zooming, hovering, and inspector transitions smooth by caching topographic cluster contours in world space, reusing edge geometry and text layouts across frames, and replacing the heavy graph-paper background grid with a single-call quiet micro-dot matrix.

## [1.0.242] - 2026-12-17
- Refined the **Notes Map** Swiss Topographic Field: restored connectivity-scaled dot shapes with specular glints, original on-line borderless `%` similarity pills, and cluster-size-proportional contour relief (2 quiet rings for 2-node pairs up to 5–6 rings for larger clusters).

## [1.0.241] - 2026-12-17
- Redesigned the **Notes Map** canvas as a minimalist **Swiss Topographic Field** powered by a real-time multiplatform SkSL/AGSL elevation-contour shader (Desktop, iOS, and Android 13+ with Canvas fallback): crisp analytic-gradient Swisstopo contour hairlines with subtle plateau tint and outer glow around each semantic cluster, an adaptive `+` architectural survey grid, understated single-ring focus selection with curved directional similarity arrows and tucked `%` badges, and per-island texture caching for zero-cost panning and inspector transitions.

## [1.0.240] - 2026-12-17
- Redesigned the **Notes Map** embedding view with real-time multiplatform SkSL/AGSL GPU shaders (Desktop, iOS, and Android 13+ with Canvas fallback): ray-marched 3D glossy iridescent 4-point stars with spring-damped cursor tilt and selection spin on focused/local-hub notes, 3D liquid-glass jewel orbs for indexed notes, faceted 3D prism crystals for indexed media, a quarter-resolution IGN-dithered volumetric cluster light-field with an interactive pointer light-well, luminous optical filaments with traveling photon pulses, and a prismatic 256D vector fingerprint ribbon in the inspector.
- Refined **Whiteboard** stroke thicknesses (including a new **XL** stroke width option) and fixed freehand tool selection.
- Migrated **macOS** launch-at-login to `SMAppService.mainApp` to remove duplicate Login Items entries.

## [1.0.236] - 2026-12-17
- Replaced parallel **Agenda** sync loops with a single sequential `AgendaSyncCoordinator` (Drive pull -> Google Calendar events and reminders -> Google Tasks -> single Drive push) gated on Drive pull success, with optimistic Drive revision checks, duplicate `agenda.json` convergence, and structured sync diagnostics.
- Rewrote **Google Tasks** bidirectional sync around deterministic `[noteelus:<localKey>]` ID markers and removed all title-matching and tombstone-based local deletion heuristics (`AgendaTaskDeduplication`), eliminating accidental task deletions across devices.
- Unified **Agenda** day, weekly, and board tasks via Room migration v29 (`MIGRATION_28_29`) so every task has a board status (**To do** / **Waiting** / **Done**) plus an optional due date, and added per-subtask merge on Google Drive so concurrent subtask edits across devices are preserved.

## [1.0.230] - 2026-12-16
- Fixed **Agenda** startup sync so Google Calendar and Google Tasks sync automatically trigger once Spaces finish loading from local storage, and added immediate local deduplication of bare duplicate tasks and phantom subtask copies whenever **Agenda** opens (including offline and cross-Space).

## [1.0.229] - 2026-12-16
- Fixed **Agenda** Google Tasks sync creating duplicate tasks, phantom top-level copies of subtasks, and resurrecting deleted tasks across devices by always pulling Google Drive `agenda.json` before reconciling with Google Tasks and automatically cleaning up bare local/remote duplicates.
- Added `Spacebar` shortcut in Desktop screenshot capture to toggle between **Area** and **Window** selection modes.

## [1.0.228] - 2026-12-16
- Simplified in-app update notifications to a single dismissible floating banner (plus subtle indicator dots and the **Settings > About** update row) by removing the duplicate update cards from **Settings** and the mobile drawer, and hiding the floating banner while mobile overlays or the update dialog are open.

## [1.0.227] - 2026-12-16
- Displayed the next undone subtask directly beneath the progress bar on collapsed **Agenda** task cards (Desktop and Mobile) with a one-click completion checkbox and clickable due date.
- Scaled up **Agenda** mobile typography, spacing, and touch targets across both **Week** and **Day** views (header controls, Kanban tabs, 2-line task cards, pinned notes, 7-day overview with today highlight, hourly timeline, and magnet quick-tray) without changing Desktop density.

## [1.0.226] - 2026-12-16
- Fixed **Notes Map** canvas clipping so panning the graph never draws nodes or edges over the left sidebar, action bar, or top bar.
- Fixed **Notes Map** right-rail layout so the **Filters** panel stacks cleanly above the open note inspector without overlapping, and fixed the duplicate `%%` in the similarity threshold label.

## [1.0.225] - 2026-12-16
- Fixed **Google Tasks** sync so deleting a duplicate remote task rebinds to the surviving copy (with canonical smallest-ID convergence across devices) and never soft-deletes local **Agenda** tasks that hold subtasks or Noteelus links.
- Removed legacy and backward-compatibility sync workarounds from **Google Tasks**, **Google Calendar** task reminders, and **Agenda Drive** sync for a simpler, direct pipeline.
- Added optional `subtasks` support to the **Noteelus MCP** `add_agenda_task` and `update_agenda_task` tools.

## [1.0.224] - 2026-12-16
- Fixed **Google Tasks** and **Google Calendar** sync duplicating tasks and task-reminder alerts across devices by syncing Google Tasks mappings via Google Drive (`agenda.json`), automatically deduplicating and cleaning up duplicate remote Google Tasks and phantom top-level subtask imports, and using deterministic base32hex event IDs (with HTTP `409` fallback) for Google Calendar task reminders.
- Stopped registering notifications retroactively on pre-existing **Agenda** tasks, subtasks, and synced Google Calendar events via Room schema v28 (`MIGRATION_27_28`): reminders are now enabled by default only when adding a new event, task, or subtask, with a toggle switch inside each dialog to turn them off before saving (and retroactive shadow reminders are cleaned up automatically on next sync).

## [1.0.223] - 2026-12-15
- Added multi-day date range creation and editing (`From` → `To`) in **Agenda** events with an inline cross-month calendar picker, automatic all-day switching when spanning multiple days, full **Google Calendar** and offline sync preservation, per-day span indicators (`1/N`), and full-range hover cards.
- Updated the **Agenda** day task zone header to show `Subtask` / `Subtasks` (`Sous-tâche` / `Sous-tâches`) when a day only contains scheduled subtasks, and made hover info cards dismiss immediately on click.

## [1.0.222] - 2026-12-15
- Updated **Agenda** navigation so clicking linked events, linked tasks, or scheduled dates jumps directly to and highlights the target item in the calendar, while explicit pencil controls open the task/subtask/event editors.
- Added non-interactive hover info cards across compact and truncated **Agenda** items (events, day tasks, scheduled subtasks, day notes, magnets, and board tasks) so full details stay readable on hover without overlapping inner badge tooltips.
- Configured default **Google Calendar** day-before and same-day notification + email alerts for newly created events and scheduled tasks/subtasks (synced as transparent task reminders without duplicating events in Noteelus).
- Added native **Noteelus** day-before and same-day Agenda reminders across Desktop (floating clickable card + system notifications), Android (WorkManager + notification channel), and iOS (`UNUserNotificationCenter`), with Settings toggles and AppLock privacy support.
- Updated the **Desktop** clipboard tray popover and palette so clicking a row copies to the clipboard while the orange `+` button inserts directly at the cursor in any active application (including Noteelus itself).

## [1.0.221] - 2026-12-15
- Polished **Agenda** day task and scheduled subtask cards with balanced inset spacing around the rounded accent rail, symmetrical equal-length rounded dashes on subtasks, centered line-1 checkbox alignment, and cleaner trailing layout.
- Removed the redundant `All day ·` / `Journée ·` prefix from **Agenda** timeline all-day event pills so full event titles remain readable across day columns.
- Replaced all vanilla Material 3 text inputs and priority checkboxes across **Agenda** dialogs (tasks, details, weekly goal, link picker search, new note, and magnet manager) with Noteelus's Swiss Sheet `NoteeDialogTextField` (readable top labels, focus accent halo, search icons, clear button, and multi-line wrapping for long task titles).

## [1.0.220] - 2026-12-15
- Fixed a Desktop release crash (`VerifyError` in `AgendaTaskRow` caused by ProGuard stackmap preverification on local inline `Color` slots) and added full JVM bytecode verification of all packaged classes to the release self-test.

## [1.0.219] - 2026-12-15
- Fixed a **macOS** screenshot freeze (~30–60 s) caused by synchronous `CGWindowListCreateImage` calls on the AppKit main thread hanging inside `replayd` proxying: frozen-screen selector capture now runs asynchronously off the main thread with a bounded timeout and uses **ScreenCaptureKit** (`SCScreenshotManager`) directly on macOS 14+ across screenshots, window captures, and scroll captures.
- Made **Agenda** day tasks and scheduled subtasks much easier to spot across **Columns**, **List/Focus**, and **Mobile** views by framing them in a subtly accent-tinted **Tasks** zone with crisp cards, an accent left rail (solid for tasks, dashed for subtasks), and accent-outlined checkboxes.

## [1.0.218] - 2026-12-15
- Improved **Google Tasks** OAuth reconnect on Desktop by requesting offline consent (`access_type=offline`, `prompt=consent`) and keeping the fallback refresh token when reconnecting an existing account.
- Distinguished missing OAuth scopes from API-disabled HTTP `403` errors in **Google Tasks** sync and surfaced task sync errors directly in **Settings > Agenda**.

## [1.0.217] - 2026-12-15
- Added native **Whiteboard** (`Tableau blanc`) support for standalone canvas-first whiteboards (`board-canvas`), inline note whiteboards (`board {file=...}`), and live-embedded boards (`board {note=<uuid>}`), stored as `.noteeboard` files via `NoteFiles` with encrypted container sealing, Google Drive sync, ZIP backup, and PDF/JPG export support.
- Built an infinite pan/zoom canvas with shapes (rectangle, ellipse, diamond), smart connectors, freehand drawing, text, sticky notes, frames, images, interactive Note Cards with Side Peek, floating desktop chrome with a bottom-right minimap, and a mobile dock.
- Integrated visible board element text and Note Card links into Deep Search, Semantic chunking, and Notes Map, added safe Google Drive conflict preservation (`(conflit)` duplicate without merge markers), and exposed local MCP whiteboard tools (`read_whiteboard`, `create_whiteboard`, `update_whiteboard`).

## [1.0.216] - 2026-12-15
- Fixed **Google Calendar** sync missing events outside the initial date window by widening the fetch range (-90 days to +180 days), tracking each calendar's synced date bounds for automatic range backfills when navigating across months, isolating per-calendar failures, resetting invalid `syncToken` responses (HTTP 400/410), and matching localized month names in the event link picker.
- Added bidirectional **Google Tasks** (`tasks/v1`) synchronization for **Agenda** board/day tasks and scheduled subtasks, with Room schema v27 (`MIGRATION_26_27`), incremental OAuth scope requests, and a reconnect action for existing connected accounts.

## [1.0.215] - 2026-12-15
- Unified **Agenda** creation so calendar days create events directly (including the day column `+` button) while tasks live in **Tasks & Notes** and appear on days when scheduled.
- Allowed linking **Google Calendar** events and **Agenda** tasks (in addition to notes and attachments) directly to tasks and subtasks, aggregating linked events and tasks onto parent board cards with one-click navigation.
- Switched the **Agenda** link buttons and `+ Link` action from a note icon to a dedicated link chain icon.
- Added **EmbeddingGemma** semantic suggestions and hybrid search in the **Agenda** association picker.
- Kept attachment card surfaces neutral with the accent highlight on the badge and icon.
- Fixed duplicate **Google Calendar** event entries caused by legacy `"primary"` fallback keys, unremoved local events after Google Calendar connection, recurring master+instance overlap, and deselected calendar caches.

## [1.0.213] - 2026-12-15
- Streamlined the **Agenda** link picker to **Notes** and **Attachments** tabs, allowing inline note creation directly from **Notes** and inline disk attachment import (into an existing or new host note) directly from **Attachments**.
- Added **Agenda** side-note navigation tabs aggregating pinned, day, and task-linked notes in the split view.
- Personalized file and PDF attachment cards with extension-specific styling.

## [1.0.212] - 2026-12-15
- Allowed linking either notes or attachments (PJ) to **Agenda** tasks and subtasks via a tabbed picker, displaying clickable attachment chips and automatically reporting the host notes where linked attachments live onto the parent task.
- Eliminated vertical hover layout shifts across **Agenda** subtasks, day tasks, and scheduled subtask rows.
- Made the **Agenda** subtask drag preview smaller, translucent, and offset from the cursor with a zero-shift insertion line so drop targets remain clearly visible.

## [1.0.211] - 2026-12-15
- Added **Agenda** subtask reordering via drag-and-drop inside board task cards (with up/down controls in task dialogs), individual drag-and-drop of subtasks directly onto calendar days (and between days in **Columns** view), and per-subtask note attachment and creation.
- Aggregated subtask-linked notes and scheduled subtask date ranges onto parent **Agenda** task cards (with quick note count and next-due badges when collapsed, and clickable note chips and schedule jumps when expanded).
- Collapsed expanded **Agenda** task cards automatically when clicking outside or opening another task card.

## [1.0.210] - 2026-12-15
- Made **Agenda** event linked notes visible and accessible in one click across **Columns** view, **List** view, **Focus** view, and all-day/short events (with interactive note chips, compact icon badges with tooltips, and an **Open** button inside the Edit Event dialog), and fixed `calendarId`/offline-sync persistence for linked notes on local and offline-created events.
- Added a first-class **PDF** attachment card with built-in viewer and gallery thumbnails, and displayed file extensions on attachment chips and rows.
- Improved **Google Drive** sharing with a dedicated submenu, live progress loader, shared indicators, and universal Drive folder / `.ntls` sharing modes.
- Fixed the **Windows** system tray popover to open on left/right click and stay hidden from the taskbar.

## [1.0.208] - 2026-12-15
- Persisted **Notes Map** display filters (view mode, selected space, similarity threshold, and visibility toggles) locally across sessions and app restarts via `DeviceSettings`, with an accent indicator dot on the **Filters** button when custom filters are active.
- Reduced desktop **Semantic Search** RAM footprint by unloading Vision and Audio ONNX encoders immediately after indexing batches (with a 20 s media idle timeout and 2 min text idle timeout) and disabling persistent CPU memory arenas on media encoders while keeping interactive text search fast.
- Auto-played swiped media in the large media viewer once playback has been started by the user.

## [1.0.207] - 2026-12-15
- Added a cinema **Full Screen** mode for images, GIFs, and videos inside the large media viewer (`NoteeLargeView`, toggleable via the top-right button, the video bar, or the `F` key on desktop) with a pure black edge-to-edge stage, auto-hiding controls, and a dedicated floating video control bar.
- Added dedicated **Full Screen** shortcut icons directly on note media tiles (pictures and GIFs on hover/tap, editable and read-only) and video cards (local and online Drive streams), while switching the external system-player icon to `ExternalLink`.
- Added YouTube-style **content-aware mobile auto-rotation** (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` / `PORTRAIT` on Android, `UIWindowScene` geometry updates on iOS 16+) that automatically picks the ideal orientation for wide or vertical media even when system rotation lock is enabled, hides system bars, keeps the screen awake during playback, and restores orientation cleanly on exit.

## [1.0.206] - 2026-12-15
- Hardened Android ICU regex compatibility across shared syntax highlighting and semantic preprocessing (`LangCosmeticNotee`, `NotesMapEngine`, `SemanticTextChunker`) with a codebase-wide regression guard, and updated crash report formatting to attribute crashes to the version recorded in the crash log when reported after an upgrade.
- Simplified **NoteeGraph** and **PaneGraph** into a cleaner minimalist layout without card or pill frames, and moved the **Align** submenu below **Insert** in the media controls menu.

## [1.0.205] - 2026-12-15
- Added anisotropy-corrected semantic similarity (`u_mu` mean-direction removal) to **Notes Map** (default threshold `0.62`, cluster threshold `0.64`) and lightened raw code/syntax-example fences (` ```notee `, ` ```markdown `, ` ```md `, and capped code blocks) in **Semantic Search** so graph links reflect true topic similarity rather than shared document cone or syntax boilerplate.
- Made **Semantic Search** media indexing Drive-friendly: automatically triggers incremental indexing when **Google Drive** or **LAN** downloads attachments (`localMediaVersion`), falls back to locally cached video posters (`video-posters/` and sealed posters) for `ONLINE_ONLY` videos, and removes the 50 MB RAM limit for plain local videos and audio files via streaming disk fingerprinting and `ffmpeg`.

## [1.0.204] - 2026-12-15
- Stripped Notee 1 and Markdown syntax boilerplate (`::var`, `::note` UUIDs, `:::details`, ` ```graph`/`map`/`api` internals, table pipes and `=formula` cells, inline `:color[...]` / `$var` / `${...}` / URLs) from **Semantic Search** embeddings and **Notes Map** concept extraction via the AST parser, raised default **Notes Map** similarity thresholds (`0.65`, cluster threshold `0.66`), and triggered automatic note re-indexing so similarity reflects note meaning rather than shared syntax.
- Fixed an Android ICU `PatternSyntaxException` in **Notes Map** directive cleanup and avoided noisy `open_reader_missing` logs on online-only sealed attachments.

## [1.0.203] - 2026-12-15
- Improved multimodal **Semantic Search** accuracy and media indexing: calibrated EmbeddingGemma 2 cosine thresholds (`0.62`) across **DeepSearch**, **Files** gallery, and **Clipboard** history to filter out unrelated noise; fixed video re-indexing when toggling **Vision** / **Audio** packs independently (with stale-vector cleanup on disable); indexed media embedded inside ` ```map ` blocks; added document prompting for image embeddings; and split long audio files into 30-second windows (up to 4 minutes) with direct file decoding via `ffmpeg`.
- Allowed inline note renaming by double-clicking any open note tab.
- Added bounded automatic cleanup for desktop capture and temporary files.

## [1.0.202] - 2026-12-15
- Added a pinned **Settings search bar** (`Cmd/Ctrl+F`) with Quick-Jump matches, automatic section filtering/expansion, smooth scroll, and subtle header highlight, backed by a pre-computed lexical/synonym/typo-tolerant index plus a persistent on-disk **EmbeddingGemma 2** vector cache (`settings-index.bin`) on Desktop.
- Fixed **Notes Map** hover teleportation/oscillation by opening the floating inspector only on node selection with a smooth 240 ms viewport glide, made single-click selection immediate with reliable double-click note opening, prevented mid-gesture pointer input restarts during pan/zoom, removed blurry radial gradient halos/dark backdrop banding, and prevented overlapping search-hit labels.

## [1.0.201] - 2026-12-14
- Added the interactive **Notes Map** (`⇧⌘G` / `Ctrl+Shift+G` and dedicated side-rail icon) to explore indexed notes as a semantic 2D constellation with cluster nebulas, curved semantic and explicit `::note` links, optional media nodes, a **Local** concentric radar view around a selected note, and a floating glass inspector showing key concepts, closest neighbors, a 256D vector waveform, and vectorized blocks.
- Removed the **Similar notes** strip from the open note view and Settings so semantic discovery stays focused in **DeepSearch** and **Notes Map**, while continuing to sync compact quantized vectors via Google Drive so Android and iOS can browse **Notes Map** without downloading models locally.

## [1.0.200] - 2026-12-14
- Kept the **About → Crash log** action buttons (`Open log`, `Clear`, `Copy`) on a single row inside the desktop Settings side panel instead of wrapping awkwardly.

## [1.0.199] - 2026-12-14
- Removed the exterior card shadows and inner chart shadows/halos from **NoteeGraph** (`graph-pie`, `graph-bar`, `graph-line`, and hover tooltips) for a cleaner, sharper flat aesthetic across Light and Dark themes.

## [1.0.198] - 2026-12-14
- Fixed the collapsed **AI Connector (MCP)** settings row displaying raw `%1$s` placeholders instead of the active loopback address (`127.0.0.1:<port>`) or error message.
- Fixed a one-character SHA-256 typo for `config_sentence_transformers.json` in the embedded and hosted **Semantic Search** model manifests (`models.json`) that caused Text pack downloads to fail verification immediately on activation.

## [1.0.197] - 2026-12-14
- Replaced the multi-window Compose/AWT screenshot region selector on macOS with a 100% native Cocoa `NSPanel` + CoreAnimation overlay (`Zone`, `Fenêtre`, `Plein écran`, Spacebar drag-reposition, subtle crosshair guides, and frosted-glass floating toolbar) that renders frozen Retina displays in zero-copy GPU memory without hiding Noteelus's main window or jumping below the menu bar.
- Sped up macOS screenshots and clipboard copy using in-memory `CGImageDestination` PNG encoding, lazy TIFF pasteboard provisioning, IO-thread post-capture HUD preview decoding, and animation-free overlay windows.
- Accelerated macOS **Vision OCR** by cropping directly from the in-memory `CGImageRef` without temporary PNG disk I/O, pre-warming `VNRecognizeTextRequest` on a QoS-inherited serial queue after launch, and displaying a compact native progress pill if recognition takes longer than 180 ms.

## [1.0.196] - 2026-12-14
- Added local multimodal **Semantic Search** on Desktop powered by **EmbeddingGemma 2 (Q4, Apache 2.0)** via **ONNX Runtime 1.23.2**, with opt-in modular downloads in **Settings → Semantic search** (**Text & documents**, optional **Vision** for images and video frames, optional **Audio** for voice notes and audio files), SHA-256 verification, model update notifications, and automatic idle unloading to return to 0 MB RAM at rest.
- Integrated hybrid RRF lexical + semantic ranking across **DeepSearch** (`Cmd/Ctrl+P` and the explorer drawer), **MCP `search_notes`** (`mode`: `hybrid`, `lexical`, or `semantic`), the **Files** gallery library, a new collapsible **Similar notes** strip below the open note, and strictly local **Clipboard** history semantic search (stored only in `clipboard-history/vectors.bin` and never synced to Drive).
- Added quantized 256-dimension Room `v24` storage with `SealedRowsGuard` enforcement, AES-GCM `ContainerVault` vector sealing for non-Keychain encrypted containers, and **Google Drive** index sync (`semantic-index.nidx` & `sealed-semantic-index.nidx`) so **Android and iOS** display **Similar notes** with zero model download or local ML compute.

## [1.0.195] - 2026-12-14
- Added inline **Agenda** substep editing and deletion across board task cards, calendar day columns, mobile task views, and task edit dialogs: hovering a substep (or viewing on touch) reveals quick Edit (`Pencil`) and Remove (`×`) buttons without layout shift, clicking Edit opens an immediately focused inline text field (Enter/checkmark/blur saves while keeping the card open, Escape cancels, and drag selection stays inside the field without triggering card drag), and substeps inside the task edit dialog are directly editable inline.
- Removed the stray hover highlight box behind the board task card substep progress bar.

## [1.0.194] - 2026-12-14
- Fixed expanded **Agenda** board task cards collapsing unexpectedly while adding or editing substeps: hoisted expanded card state by UUID with keyed list items so re-sorting after subtask edits preserves expansion, scoped collapse clicks to the card header and progress bar (keeping clicks inside the expanded area and inline input safe), and added auto-scroll (`BringIntoViewRequester`) plus an inline confirm button for new substeps.
- Enabled dragging expanded **Agenda** board task cards to any column or calendar day (even while the inline substep input is open, by grabbing the card header or any area outside the text box) using `PointerEventPass.Initial` drag capture without conflicting with scrolling or child taps.
- Replaced the star icon for **Urgent / Priority** Agenda tasks with a crisp Linear-style **`[!]`** rounded-square badge icon (`AgendaIconUrgent`).

## [1.0.193] - 2026-12-14
- Fixed narrow **Agenda** day-column task layout so task titles no longer wrap awkwardly mid-word when substeps or board indicators are present: moved the substep completion progress bar and percentage pill below the title (matching board cards), removed permanently reserved trailing whitespace by overlaying the hover `…` menu button cleanly without reflow, and top-aligned checkboxes and indicators with line 1.

## [1.0.192] - 2026-12-14
- Fixed desktop **Screenshot**, **OCR**, and **Webclip Easel** captures breaking hover tooltips and popovers: Noteelus now freezes every display at full native Retina/HiDPI resolution (prioritizing the monitor under the cursor first) before opening the selection overlay, renders the frozen frame behind the dimmed selection cutout, and crops the final PNG directly from the pre-captured frame with zero post-selection delay.

## [1.0.191] - 2026-12-13
- Dramatically improved **NoteeGraph** rendering, scrolling, and hover performance: pre-computed axes, `TextLayoutResult`s (with an expanded text measurer cache), `Path`s, and `Brush`es inside `drawWithCache`; added an offscreen resting `ImageBitmap` cache (throttled during live resize, height-slider drag, and rapid typing, while keeping crisp vector output for PDF/image exports); removed expensive Skia `clipPath` / `ClipOp.Difference` passes; and moved hover tracking and pane hover-ring animations completely to the draw phase with O(log N) binary search and zero recompositions.
- Extended the **Files** library (and gallery picker) so every media type and document can be opened directly in large view or played without needing to insert it into a note: videos and sounds now open inside the full-window **Large View** (with a new centered audio player stage, Spacebar play/pause, volume/mute controls, and automatic pause on close or container lock), PDFs and other documents open via the system viewer, and every tile gains a one-click hover open button, a bottom-bar **Open large / Play / Open** action button when selected (even with no note open), and extended long-press and `Enter` shortcuts across all file types.

## [1.0.190] - 2026-12-13
- Added **Tiny Noteelus** mode for opening external files (`.md`, `.markdown`, `.txt`, `.json`, `.docx`, `.odt`, `.rtf`, `.html`, `.pdf`) without importing them immediately: files accumulate in ephemeral tabs in an independent lightweight desktop window (or dedicated full-screen view on mobile), work even while the library is locked, support live **Preview / Split / Source** switching with direct disk save (`Cmd/Ctrl+S`) for text formats, and let you selectively **Add to Noteelus** or **Add all** into any chosen space, container, or folder.
- Redesigned **NoteeGraph** charts (`graph-line`, `graph-bar`, `graph-pie`) with framed top-lit cards, dashed horizontal guides, tabular Inter labels, sculpted gradient bars with rounded outer tips, smooth monotone curves with translucent area washes and ringed nodes, dimensional donut charts with center totals and share badges, and interactive hover tooltips and slice lift.

## [1.0.189] - 2026-12-13
- Added a touch-friendly **week, month, and year calendar navigator** to the mobile **Agenda**: tapping the week/month trigger (`Sem. 50 · Déc. ▾`) opens a calendar dialog to jump directly to any day, ISO week number, month, year, or back to Today, with horizontal swipe navigation on both the calendar and the 7-day strip.
- Aligned the mobile **Agenda** header with a fixed-position week stepper (`< | >`) and added the week date range to the mobile Week overview card.

## [1.0.188] - 2026-12-13
- Refined the **Settings** panel to use monochrome `26 dp` icon tiles, subtle uppercase group headers, sharper card corners, and a monospace version tag.
- Restored **click-to-deploy** on all **Agenda** board task cards (with zero hover expansion), revealing the deadline, linked note, substep checkboxes, and inline `+ Add a substep…` trigger directly inside any clicked card.

## [1.0.187] - 2026-12-13
- Added **substeps** with rounded-square checkboxes, completion progress bars, and clickable percentage pills to **Agenda** board and day tasks (Room `v22 → v23` migration + Google Drive `agenda.json` sync), while removing the redundant parent checkbox and hover expansion animation on board cards.
- Refined the **Settings** panel into 4 grouped cards with tinted `28 dp` category icon badges, live subtitles per section, and recessed expanded trays without double borders.

## [1.0.186] - 2026-12-13
- Redesigned collapsible **Settings** sections as clean borderless disclosure rows with dedicated thin-stroke monochrome outline icons and trailing chevrons (eliminating stacked header boxes and double borders when expanded).
- Added a clickable **Edit** (`Éditer`) action button, thumbnail preview, and hover auto-dismiss pause to the bottom-right silent capture notification so screenshots and recordings can jump straight into the annotation/media editor.
- Added dedicated content-type icons (`Image`, `Texte`, `Lien`, `Fichiers`) inside the clipboard hover and expanded preview header badges.
- Enlarged the bottom **Agenda** board resize handle (`44×4 dp` with vertical resize cursor), increased symmetric outer frame padding (`16 dp`) around the tinted columns, and fixed root-coordinate dragging so the chosen board height persists reliably across restarts.

## [1.0.185] - 2026-12-13
- Made all **Settings** sections collapsible and collapsed by default for faster scanning.
- Simplified the desktop clipboard hover preview to a single footer **Expand** (`Agrandir`) action and replaced dot-separated metadata in both hover and expanded clipboard previews with a type badge pill, right-aligned relative age, and subtle hairline dividers.
- Balanced top and bottom white margins on the bottom **Agenda** board by overlaying its top-edge resize handle in the top padding strip.
- Added the **AI Assistants (MCP)** User Guide page across all 7 languages.

## [1.0.184] - 2026-12-13
- Added local **MCP Server** mode on Desktop (loopback Streamable HTTP + `Noteelus --mcp` stdio bridge with background wake-up) so AI tools such as Claude Desktop, Claude Code, Cursor, and Antigravity can search, read, and edit notes, Notee 1 fields and tables, Weekly Agenda items, attachments, and optional Maccy clipboard history.
- Added **Settings -> MCP Server** with one-click client configuration, Bearer token rotation, per-Space access filtering, read-only toggle, recent activity log, automatic `MCP_EDIT` version snapshots before every write, floating write notifications, and strict Keychain / AppLock / encrypted-border safeguards.
- Compacted the default height and vertical padding of the bottom **Agenda** board so more of the calendar grid remains visible by default.

## [1.0.183] - 2026-12-13
- Redesigned the bottom **Agenda** panel into a continuous GTD task board (**To do**, **Waiting**, **Done**, plus **Pinned notes** on the right) with Room v22 migration, Google Drive `agenda.json` sync, drag-and-drop between columns and onto calendar days to sync deadlines, hover-expanding compact task chips, a top-edge vertical resize handle, and a compact tabbed layout on Mobile and Desktop List view.
- Added automatic expiration for overdue open board tasks (moving them into a discrete **Expired / Archives** drawer with one-click rescue) and 7-day auto-archiving (plus manual *Clear*) for completed board tasks.

## [1.0.182] - 2026-12-13
- Removed the full-column grey hover overlay on desktop **Agenda** day cards and list rows so only the hovered hour slot, item, or drop target highlights.
- Removed the duplicate in-app *"Copied to clipboard"* snackbar during desktop captures when the external floating toast or post-capture preview is already shown.

## [1.0.181] - 2026-12-13
- Fixed macOS screen video recording crashes in AVFoundation/ScreenCaptureKit by filtering incomplete `SCStream` frames, using `AVAssetWriterInputPixelBufferAdaptor`, synchronizing microphone audio timestamps to the host clock, guarding `stop()` on failed writers, and cleaning up empty temporary capture files.
- Aligned the **Show preview after capture** (`Aperçu après capture`) label vertically with its toggle switch in the desktop menu bar popover.

## [1.0.180] - 2026-12-13
- Clarified the post-capture preview preference into a **Show preview after capture** toggle in **Settings -> Quick Capture** (across all 7 languages) and added a quick **Aperçu après capture** switch directly in the menu bar popover.
- Updated **Extract text (OCR)** captures to respect the preview preference too, copying or saving directly with a toast notification when post-capture preview is turned off.

## [1.0.179] - 2026-12-13
- Fixed global shortcut recording in **Settings -> Quick Capture** (corrected Compose modifier order so recorded keys are captured reliably, paused active OS hotkeys and in-app shortcut handlers during recording, added `F1–F12`/Numpad/`Space`/AZERTY support with dynamic macOS Carbon keyboard layout resolution, and auto-resolved duplicate shortcut assignments).
- Added a customizable **Extract text (OCR)** global shortcut (`Ctrl+Shift+O` on macOS, `Ctrl+Alt+Shift+O` on Windows/Linux by default), shown in the menu bar tray popover and configurable in Settings.
- Aligned **Agenda** task checkboxes, titles, and trailing priority stars along a crisp `18.dp` row centerline and replaced the floating priority dot with a subtle tinted checkbox and trailing star indicator.
- Renamed the `+ Magnet` pill to **Create magnet** across all 7 languages and redesigned the **Agenda** note picker into two tabs (**Existing note | New note**) with explicit **Space** and folder/container selection (plus one-click `"Agenda"` folder creation) and remembered save location.

## [1.0.178] - 2026-12-13
- Wired the Agenda side-note expand (`⤢`) button to Noteelus's minimalist view toggle (hiding/showing the side action rail and top bar cleanly).
- Centered the live current-time clock label (`HH:mm`) vertically alongside its coral dot and hairline on Today's timeline.
- Added the **Weekly Agenda & Magnets** User Guide page across all 7 languages with Light and Dark Retina screenshots, and updated the website homepage, shortcuts, sync guide, and READMEs.

## [1.0.177] - 2026-12-13
- Replaced the Desktop **Agenda** header **Note** button with Noteelus's native right-edge unfold handle (`◀`) and native 3-dot splitter pill when expanded.
- Removed the duplicate note title header band and trailing expand button inside the **Agenda** side note in both **Editor** and **Preview** modes.

## [1.0.176] - 2026-12-13
- Added an optional, resizable right-hand **Note** workspace beside the Desktop **Agenda** via a header **Note** toggle and draggable split divider, with **Editor | Preview** mode switching, note tabs, and direct note opening from **Agenda** and the explorer.
- Kept **Agenda** usable in split view with automatic compact full-width list layout when the left column narrows.

## [1.0.175] - 2026-12-13
- Merged **Google Drive** and **Google Calendar** into a single **Google Drive & Calendar** Settings section, placing each account's collapsible *Visible calendars* list and controls inside one account card while keeping support for Calendar-only accounts.
- Enabled single Google OAuth sign-in on Desktop and Android so signing into a Google account grants and connects both Drive and Google Calendar in one consent flow, with automatic initial calendar sync and unified sign-out handling.

## [1.0.174] - 2026-12-13
- Unified **Agenda** into a single global view (removing the *Active | All* space switcher and deduplicating default magnets across spaces), while keeping access to notes from all spaces with Space badges in the note picker.
- Added standalone Google Calendar account sign-in directly from Settings (independent of Google Drive), multi-account calendar sync, and a target calendar selector when creating events.
- Added event recurrence frequencies (*None*, *Daily*, *Mon–Fri*, *Weekly*, *Monthly*, *Yearly*) with Google Calendar `RRULE` support and local recurring expansion (Room v21 migration), alongside a redesigned **Agenda** event dialog.
- Replaced the Desktop **Agenda** *Today* pill with a clickable full date title (`Weekday Day Month Year ▾`) anchored to the calendar navigator popover.
- Made the *Visible calendars* list (with compact checkboxes) and non-empty *Trash* section collapsed by default in Settings.

## [1.0.173] - 2026-12-12
- Added a clickable localized **Month Year** title (e.g., *December 2026*) beside **Today** in the Desktop **Agenda** top bar (and used full month names in the calendar navigator popover).
- Restored the **This week** title paired with a subtle week-number pill (e.g., *Wk 50*, without the date range) in the bottom week strip.

## [1.0.172] - 2026-12-12
- Added a built-in **Note** magnet to the **Agenda** dock (drag-and-drop or click-to-arm onto any day on Desktop, and one-tap in Mobile) to attach or create standalone day notes, replacing the per-day header button.
- Turned **Today** in Desktop **Agenda** into a split `[ Today | ▾ ]` calendar navigator popover with direct week-number, month, and year jumps.
- Moved the week number and date range from the Desktop **Agenda** top bar into the bottom week section.

## [1.0.171] - 2026-12-12
- Added standalone day-attached notes in **Agenda** (Room v20 migration + Drive `agenda.json` sync), allowing you to attach an existing non-Keychain note or create a new standalone note directly from any day.
- Stabilized the Desktop **Agenda** top bar (`[ ‹ | › ]` and **Today** anchored on the left, replaced `5+2`/`7d` with **Columns | List**, and hid the sync status pill) and eliminated hover/armed layout shifts (including replacing the armed-magnet banner with a zero-shift **Add** hover badge).
- Added a subtle live current-time readout (`HH:mm` + hairline without overlapping hour labels) to **Agenda** hourly timelines and Today headers, expanding Today's range automatically when needed.
- Fixed the Desktop Clipboard hover preview so it aligns beside the hovered item and stays open while moving the cursor across the gap to reach *Open* and controls.
- Slightly enlarged explorer tree note and folder icons (`15.5dp` and `16.5dp`) with crisper contrast on custom note icons without increasing row height.

## [1.0.170] - 2026-12-12
- Fixed a startup `NullPointerException` in `SharedComponentViewModel` when initializing with encrypted vaults on `Dispatchers.Main.immediate`.
- Kept the Desktop unified title bar, search bar, and left action rail layout completely stable when opening or closing **Agenda**.
- Updated the **Agenda** week header separator to `:` across all locales (e.g., `Semaine 50 : 7 - 13 déc.`).

## [1.0.169] - 2026-12-12
- Fixed a macOS AppKit/AWT deadlock when opening capture/tray overlay windows.
- Made placed **Agenda** magnets persist across weeks by default (with one-shot toggle and clean removal across future weeks).
- Refined **Agenda** hourly timeline event card padding, right-aligned hour gutter, and rounded inset hour-slot hover states.

## [1.0.168] - 2026-12-12
- Anchored the **Agenda** and **Files** capsule at the bottom of the desktop action bar rail (above the collapsed Spaces switcher).

## [1.0.167] - 2026-12-12
- Added a proportional hourly day timeline (`08:00`–`21:00`, auto-expanding for earlier or later events, with side-by-side overlaps, a live current-time marker on Today, and click-an-hour event creation) across Desktop (`5+2`, `7d`, `List` Focus panel) and Mobile (`Day`).
- Added a `+ Magnet` creator button directly in the Desktop dock and Mobile magnet tray powered by the shared searchable Note icon library, expanded with 8 new everyday icons (`Run`, `Utensils`, `Laundry`, `Broom`, `Stethoscope`, `Bed`, `Baby`, `Wine` — 135 icons total for both Notes and Magnets) and a live pill preview.
- Fixed desktop magnet drag-and-drop gesture handling and coordinate alignment when the sidebar or top bar is visible.

## [1.0.166] - 2026-12-12
- Added a Weekly **Agenda** planner (`⌘⇧A` / `Ctrl+Shift+A` on Desktop and from the bottom navigation on Mobile) with `5+2`, `7d`, and `List` desktop views alongside `Day` and `Week` mobile views.
- Added reusable tactile **Magnets** with drag-and-drop or click placement, custom labels/icons/colors, optional day details, weekly recurrence, and one-click promotion to Google Calendar events.
- Added daily and undated weekly tasks, priority highlighting, weekly focus, open-task rollover from the previous week, note linking, and pinned notes (while hiding locked/keychain containers until unlocked).
- Synced Agenda data per Space (`agenda.json`) privately through Google Drive, and added optional two-way Google Calendar sync with incremental OAuth in **Settings → Agenda & Google Calendar** and offline queue support.

## [1.0.165] - 2026-12-12
- Fixed a crash in the top bar deep search popup (`SubcomposeLayout` intrinsic measurement inside Material3 `DropdownMenu`) when typing queries that return results.
- Right-aligned and clamped the expanded deep search popup inside the window bounds so it never clips past the right edge, and eliminated the 1-frame empty-state flash while typing.

## [1.0.164] - 2026-12-12
- Upgraded the top search bar (`⌘P`) into a unified cross-Space deep search panel with a `All Spaces` / `Active Space` scope switch, Space-grouped full-text occurrences, live context preview, attached filename matches, and direct jump to the matched occurrence with pre-filled in-note find.
- Extended deep search to cover unlocked non-Keychain encrypted containers in memory (purged immediately on lock) and « Shared with me » notes, while excluding Keychain containers and Trash and showing a subtle notice when locked containers are skipped.
- Connected the same deep full-text search engine to the sidebar Explorer search on Desktop and Mobile.

## [1.0.163] - 2026-12-12
- Enriched the clipboard hover preview with clickable links (both standalone URL items and URLs embedded inside copied text), click-to-reveal files in Finder/file manager, and quick **Expand** actions.
- Added an expanded clipboard lightbox and reader window with zoom/pan/save-to-file for images and full-text search, monospace toggle, selectable text, and clickable links for long text, URLs, and file lists.
- Fixed right-click context menu submenus lingering when moving the pointer over dividers, disabled items, or other menu entries.

## [1.0.162] - 2026-12-11
- Fixed menu bar tray capture actions refocusing Noteelus's main window or switching Spaces on macOS when triggered from another app, and kept the main window hidden cleanly until capture overlays close.

## [1.0.161] - 2026-12-11
- Fixed the macOS menu bar tray popover and clipboard palette not dismissing when clicking outside or pressing Esc while Noteelus is unfocused.

## [1.0.160] - 2026-12-11
- Expanded the clipboard hover preview for long text, URLs, and file lists, keeping it open on pointer hover so you can scroll through the full content with a scrollbar.

## [1.0.159] - 2026-12-11
- Added a repeat/loop toggle to the audio player, kept audio playing when Noteelus loses focus or moves to the background (while continuing to pause/stop videos), and fixed replaying audio after playback finishes.

## [1.0.158] - 2026-12-11
- Made the capture region selector overlay and video recording bar multi-screen aware, spanning all connected displays with exact per-screen alignment and automatic toolbar following.

## [1.0.157] - 2026-12-11
- Replaced the post-capture preview HUD's **Fichier…** text button with a compact file-download icon button and hover tooltip.
- Fixed macOS screen capture stealing focus and raising Noteelus's main window over the active app or switching Spaces, while keeping Esc cancellation working globally.

## [1.0.156] - 2026-12-11
- Redesigned the post-capture preview HUD with Noteelus's clean sans-serif typography, a dropdown destination selector, borderless actions, a native **Save to file…** (`Fichier…`) export for images and videos, instant non-blocking note saves (background Drive flush), and `Enter`-to-submit across capture text fields.
- Fixed copying captured screenshots and clipboard history images on macOS by writing native PNG (`NSPasteboardTypePNG`) and TIFF data directly to the system pasteboard so Chromium, Electron, and web apps paste images cleanly.
- Recorded captures copied via the capture tool (screenshots, recordings, OCR text, Quick Note, Webclip) directly into Noteelus's local **Clipboard History** (and optional Linked Note).
- Added a full hover preview card next to the menu bar **Clipboard** list and floating Clipboard History palette, and removed the duplicate star indicator on pinned items.
- Fixed menu bar popover and capture preview HUD positioning on multi-monitor setups so they open on the clicked/active display instead of clamping to the primary screen.
- Fixed macOS Carbon global hotkey routing so the Keychain Quick-Fill shortcut (`⌘⇧L`) only fires for its own hotkey ID and never triggers alongside capture shortcuts.
- Changed default global Capture & Clipboard shortcuts to conflict-free combinations (`⌃⇧2`/`⌃⇧3`/`⌃⇧4`/`⌃⇧N`/`⌃⇧W`/`⌃⇧V` on macOS, `Ctrl+Alt+Shift+...` on Windows) so they no longer collide with macOS native screenshots (`⌘⇧3`/`⌘⇧4`) or browser/app shortcuts, with automatic migration of previous default bindings.
- Redesigned **Global shortcuts** in **Settings → Capture & Clipboard** as a compact collapsible section using Noteelus's compact toggles.
- Updated the Capture shortcut recorder in Settings to support `Control` (`⌃`) independently on macOS.

## [1.0.155] - 2026-12-11
- Copied screenshots, recordings, OCR text, and annotated captures directly to the system clipboard immediately when **Clipboard** is selected in **Save to** (no need to click Accept first), and cleaned up the preview HUD controls with a live **Copié** status badge.
- Fixed `Esc` cancellation across the screen region selector overlay and floating capture windows even when triggered from the menu bar while Noteelus is backgrounded.
- Reworked the floating capture preview HUD, annotation editor, tray popover, and confirmation toast with unclipped layered soft drop shadows.
- Removed all third-party app references from capture menus, settings labels, and User Guide copy.

## [1.0.154] - 2026-12-11
- Set **Clipboard** as the default desktop capture destination in **Save to** (switching to **Captures (Inbox)**, **Active note**, **New note**, or a specific note remains one click away in the tray dropdown or Settings).
- Upgraded the tray popover's **Captures / Presse-papiers** switch into an animated sliding segmented control with horizontal drag support.
- Added Light and Dark Retina illustrations for the tray menu, Webclip cards, and Clipboard History palette in the **Menu Bar Capture & Clipboard** guide page.

## [1.0.153] - 2026-12-11
- Replaced the tray popover destination toggle with a proper dropdown menu in **Save to** (**Captures (Inbox)**, **Active note**, **New note**, **Clipboard**, or a chosen note) without closing the menu bar popover, and added **Clipboard** as a first-class capture destination across Settings and capture dialogs.
- Polished the macOS `#` menu bar icon spacing with variable width (`NSVariableStatusItemLength`) and tighter margins, and refreshed the website & User Guide with clean sans-serif typography and a dedicated **Menu Bar Capture & Clipboard** guide page.

## [1.0.152] - 2026-12-11
- Refined the audio player playhead with a smooth-gliding Voice Memos style handle bounded above the time markers, showing the cursor timestamp tooltip only while scrubbing.
- Unified online-only (`Drive`) idle audio cards with the local player appearance and added lazy one-time waveform extraction and local caching before and after eviction so cloud audio shows its real waveform.

## [1.0.151] - 2026-12-11
- Added a desktop menu bar / system tray icon (`#`) with a native vertical menu (**Captures** / **Presse-papiers** tabs), close-to-tray lifecycle, global shortcuts, configurable **Save to** destination, floating post-capture preview card with quick annotations (arrows, rectangles, highlights, blur, text) and optional direct silent save.
- Added full desktop capture tools: area/window/fullscreen screenshots, strictly manual scrolling capture with a **Stop** button, screen video & GIF recording with **Microphone** / **System audio** / **Both**, floating **Quick Note** (`⌘⇧N`), local **OCR** text extraction, and extension-free **Webclip** (`:::webclip` visual cards with one-click **Refresh**, offline articles, and bookmarks).
- Added a local **Clipboard History** palette (`⌘⇧V` / `Ctrl+Shift+V`) with instant search, pinning, excluded password apps, privacy protections (never synced to Google Drive), direct auto-paste (`Enter` / `Shift+Enter`), send to Noteelus (`⌘Enter`), and an optional chronological **Linked Note** journal.

## [1.0.150] - 2026-12-11
- Added native desktop audio playback and Google Drive streaming for MP3, M4A, AAC, WAV, AIFF, and FLAC attachments (using AVFoundation on macOS and JavaFX Media on Windows/Linux).
- Redesigned the inline audio player with a static peak/RMS waveform display, direct click-and-drag scrubbing on the curve, inline volume/mute controls, and consistent online-only cards with local download/copy actions.
- Fixed large evicted audio attachments (`ONLINE_ONLY_LARGE`) showing as missing on restart by hydrating cached Google Drive attachment sizes at startup and observing remote attachment updates in open notes.

## [1.0.148] - 2026-12-11
- Simplified macOS Full Screen Pretty View by removing the redundant pane header bar and moving the exit-fullscreen button into the window title bar just left of the padlock.

## [1.0.147] - 2026-12-10
- Changed external file opening (**Open With**) to import immediately into the active folder by default without showing a prompt.
- Added a **Ask where to save opened files** toggle in **Settings → General** (off by default) to show the folder/container picker dialog when opening files from the OS.

## [1.0.146] - 2026-12-10
- Added non-intrusive OS **"Open With"** file associations across macOS, Windows, Android (`ACTION_VIEW` and Share sheet), and iOS for `.md`, `.markdown`, `.txt`, `.json`, `.docx`, `.odt`, `.rtf`, `.html`, `.htm`, and `.pdf` without overriding existing default apps.
- Added a confirmation dialog when opening external files that lists the incoming file(s) and lets you pick any folder or unlocked non-keychain container across Spaces (defaulting to the active folder, and safely waiting behind the App Lock until unlocked).
- Added `.json` import support (pretty-printed inside syntax-highlighted ```` ```json ```` code blocks, with raw fallback for invalid or commented JSON) and desktop single-instance file handoff so opening files while Noteelus is running routes them straight to the active window.

## [1.0.145] - 2026-12-10
- Replaced the Settings language selector with a compact dropdown menu (`SettingsDropdownRow`) showing the active language and all 8 choices (`System` + 7 languages) with checkmarks.

## [1.0.144] - 2026-12-09
- Added 5 new UI languages across Desktop, Android, and iOS: **Español**, **Português (Brasil)**, **Русский**, **Türkçe**, and **简体中文** (bringing Noteelus to 7 full interface languages alongside English and Français).
- Replaced the Settings language segmented bar with a wrapping chip selector (`SettingsFlowChips`) so all 8 language options (System + 7 languages) remain readable and tappable on every screen width.
- Expanded `StringResourcesTest` and `AppLanguageTest` to verify key parity, plural parity, format-specifier parity, escape safety, and live language switching across all 7 locales.

## [1.0.143] - 2026-12-09
- Hardened deletion, Trash purge, space removal, and move/reorder operations across local Spaces (Room schema v18 with `SpaceEntity.remoteUuid`, strict `spaceId` scoping, live-folder checks, editor restoration guard, and full version-history / conflict cleanup).
- Hardened encrypted containers, biometrics, and archive import/export: refused unsealing while attachments are online-only (`FilesNotLocal`), added streaming re-encryption and `.nposter` unsealing, preserved per-note media storage policies for open encrypted notes, pre-downloaded missing sealed media on account switches/moves, and cleaned up orphaned biometric keys and temporary plaintext files.
- Hardened Google Drive multi-account sync, conflicts, and Agent Inbox: added case-insensitive account isolation, safe `DEFAULT_SPACE_UUID` collision handling via `remoteUuid`, safe primary/secondary account sign-out and Space account switching, serialized remote delta cache writes (`cacheMutex`), safer encrypted container remote-delete protection, deterministic content-hash deduplication in Agent Inbox, and protection against overwriting existing Drive conflicts.
- Hardened Shared-with-me links, LAN Spaces, Android KeyStore & backup rules, and file storage: distinguished transient HTTP/HTML/captive-portal failures from deleted shares, rolled back failed initial shared-link connections atomically, prevented LAN room hijacking of non-LAN Spaces and unreferenced file disclosure, excluded KeyStore/Drive preferences and `open/` + `temp-media/` caches from Android backups, fixed Android KeyStore transient-error key deletion, flushed open notes before background sync on pause/exit, and enforced atomic temp writes + strict storage path boundaries across Desktop, Android, and iOS.

## [1.0.142] - 2026-12-08
- Expanded custom note icons to 127 curated monochrome Tabler outline icons (plus the default page icon = 128 choices) organized into 8 categories (*General*, *Work & Projects*, *Tech & Code*, *People & Communication*, *Everyday & Finance*, *Travel & Nature*, *Learning & Creative*, *Objects & Markers*).
- Added an accent-insensitive search filter bar and scrollable categorized grid to the note icon picker, and removed custom colour tint assignment so note icons remain monochrome and match every UI surface cleanly.

## [1.0.141] - 2026-12-08
- Added custom note icons and optional accent colour tints: pick from 24 curated Tabler outline icons (plus the default page icon) and 5 accent colours via **Icon…** in the Explorer note menu, multi-note selection menu, or note tab menu.
- Synced note icons and tints across devices via Google Drive without creating text conflicts, sealed them inside encrypted containers, and displayed them across the Explorer tree, note tabs, Quick Search, cross-space search, the pane header switcher, the Note Link Picker, and `::note[` suggestions.

## [1.0.140] - 2026-12-08
- Made Google Drive sign-out strictly device-local on macOS, Windows, Linux, and Android (both primary and secondary accounts) by removing global OAuth revocation calls (`/revoke` and `AuthorizationClient.revokeAccess`) so disconnecting one device never signs out other devices.
- Added an optional **Also delete local workspace** toggle (off by default) to the primary Google Drive sign-out confirmation dialog to cleanly remove local Spaces, containers, folders, notes, encrypted container keys/sealed files, unreferenced attachments, version snapshots, and primary Drive sync state on this device without affecting Google Drive, other devices, secondary accounts, LAN Spaces, or Shared-with-me items.

## [1.0.139] - 2026-12-08
- Fixed disconnecting the primary Google Drive account from Settings: `NoteeDialogBox` now computes safe-area height directly from `WindowInsets.safeDrawing` rather than an empty `fillMaxSize()` box, preventing dialogs composed inside scrolling containers from collapsing to zero height.
- Guarded Google Drive primary sign-out and secondary account disconnect coroutines in Settings with `NonCancellable` so closing Settings immediately after confirming cannot abort sign-out mid-revocation.

## [1.0.138] - 2026-12-08
- Removed dead pre-Spaces UI explorer tree subscriptions (`explorerTreeStateFlow`), eliminating duplicate tree recomputation in the UI.
- Removed dead legacy `ContainerVault.systemOnly` encrypted-container biometric code, legacy single-line pipe ` ```map ` parser/highlighter paths, and the unused edge-to-edge PDF export overload.

## [1.0.137] - 2026-12-08
- Stream-encrypted and migrated remote/online-only Google Drive attachments into encrypted containers when moving clear notes in (or encrypting a container), permanently deleting clear twins from `Noteelus/Attachments/` once no plain note references them.
- Enforced sealed-first resolution for encrypted note attachments (`fetchTemp`, `downloadLocally`, `readBytesForExport`, and `remoteAttachmentsFlow`), triggered urgent migration on unlock, and removed local clear leftovers (`video-posters/`, `temp-media/`, `note-snapshots/`) on clear-to-encrypted moves.
- Cleaned up orphaned evicted/online-only attachments (plain and sealed) and deduplicated duplicate `.nposter` previews on Google Drive.
- Allowed right-click widget insertion on and below empty lines, labeled the Picture insert menu entry as **Media** to match the toolbar, and shortened the media context-menu download label with a Download icon.

## [1.0.136] - 2026-12-08
- Fixed Windows startup crash (`java.awt.AWTError: Assistive Technology not found: com.sun.java.accessibility.AccessBridge`) when Java Access Bridge is enabled by bundling `jdk.accessibility` (including the Windows Access Bridge DLLs) in the desktop runtime and defensively filtering unavailable assistive technologies at startup.
- Added a native OS startup crash dialog (Win32 `MessageBoxW` on Windows, `osascript` on macOS, `zenity`/`kdialog` on Linux — independent of AWT/Swing/Skiko/Compose) that logs early crashes and displays the error summary and `crash.log` path whenever Noteelus fails before opening a window.
- Updated the Windows app icon (`Noteelus.exe`, shortcuts, installer, and window/taskbar icon) to use rounded squircle corners matching macOS.
- Restored the Settings gear button in the open panel header and the close (`×`) button in Settings.

## [1.0.135] - 2026-12-08
- Fixed Google Drive video streaming and preview frame selection (`openVideoStream`) inside encrypted containers when an online-only video still lives in another open encrypted container or as an unsealed Drive attachment (e.g. after moving notes or encrypting a container).
- Added an offscreen Media3 `ExoPlayer` preview frame and thumbnail extractor fallback on Android whenever `MediaMetadataRetriever` cannot decode an encrypted, streamed, or container-specific video.
- Prevented initial layout width updates in the preview frame picker from cancelling the initial encrypted stream open/decode, and required a valid decoded frame before enabling **Apply**.
- Hardened encrypted preview picker stream handling across Android and desktop by cleanly closing cancelled stream opens, invalidating and retrying broken cached streams once, and recording underlying read-failure diagnostics (with accurate `sealed=true` logging for online-only encrypted videos).

## [1.0.134] - 2026-12-07
- Fixed encrypted video preview frame selection (**Choose preview**) by eliminating stream close/open races, reusing a single sealed stream during local scrubbing and filmstrip generation, and always replacing existing remote `.nposter` previews on Google Drive.
- Added **Save a copy…** directly inside the `···` and context menus for images, videos, audio, and file attachments.
- Bundled referenced media into a relative `media/` folder (with rewritten Markdown and ` ```map ` links and automatic decryption for unlocked encrypted containers) when downloading a note (`.zip` when media are attached), folder, container, or space.
- Removed the redundant top-right desktop update chip while keeping the bottom update notification banner and Settings indicator.
- Fixed Explorer tree scrollbar height calculation and hardened sealed video streaming & Drive delta caching.

## [1.0.132] - 2026-12-07
- Fixed a Google Drive delta-sync bug where newly uploaded or moved notes (including plain notes moved into an encrypted container) could be moved to the Trash if Drive's `changes.list` lagged behind the write: all Drive creates, updates, and deletes now write through immediately to the local delta cache, stale versions in `changes.list` are ignored, and sync verifies live Drive metadata before trashing or deleting local items.
- Restored crisp `9.dp` hairline card framing (without drop shadows) on the desktop left rail action groups.

## [1.0.130] - 2026-12-07
- Added Spacebar (and Play button) preview of the future cut result across all video formats — keeping Space, arrow keys, `I`/`O`, and `S` active anywhere in the video editor dialog (except when typing in the caption field), applying mute selection during native preview, and generating fast on-demand MP4 preview clips for MKV/WebM/AVI containers with synchronized playhead tracking across cuts.

## [1.0.129] - 2026-12-07
- Fixed video cutting frame accuracy on long-GOP MKV and MP4 trims by using hybrid ffmpeg seeking and AVFoundation `HighestQuality` for partial cuts, while keeping lossless passthrough/remuxing when exporting the whole video (e.g. MKV audio-track selection).
- Added live throttled MKV preview updates while dragging on the video timeline so the preview frame tracks the cursor continuously.
- Improved timeline positioning precision with tenths-of-a-second timecodes, **Start here (`I`)** and **End here (`O`)** buttons, deep zoom up to `512×`, an adaptive timecode ruler, automatic playhead follow while paused/stepping, `Shift` fine-drag (`0.15×`) and `Shift+Arrow` (`±1s`), plus a live floating drag timecode badge.

## [1.0.128] - 2026-12-07
- Fixed video timeline playhead alignment and visual overlap with trim handles by placing the playhead pointer in a dedicated top lane above handles, rendering the needle behind trim grips, and giving top-lane drags scrub priority.
- Fixed second-split selection in the video editor so framing an interior passage between two splits automatically selects that passage instead of the tail to the end of the crop, with stronger selection highlighting, an exact time-range tooltip on Cut/Keep passage, and synchronized selection during scrub and step-seek.

## [1.0.127] - 2026-12-07
- Added **Edit** directly in the `•••` / context menu of embedded videos inside notes so you can trim, crop, filter, or adjust tracks after import without losing association.
- Added lossless passthrough cutting (`AVAssetExportPresetPassthrough` on macOS/iOS and keyframe-aligned remuxing/trimming for MKV/MP4 on desktop) to avoid generation-loss re-encoding on repeated edits.
- Added audio track selection (including "No audio") for multi-track MKV and MP4 videos before exporting.
- Added video timeline zoom (`1×` to `64×` via `+`/`−` or `⌘`/`Ctrl`+scroll) with horizontal scrolling and an interactive minimap scrollbar for frame-accurate trimming.
- Redesigned the **Join File(s)** dialog footer with side-by-side **Use existing files** (left) and **Add new files** (right) buttons, a top-right close button, and an **Edit before import** toggle.

## [1.0.126] - 2026-12-07

Improved pre-import **Edit a file** (« Éditer un fichier ») Media Editor support for `.mkv`, `.webm`, and `.avi` videos, including long HEVC / multi-audio / subtitle files.

### New & Improved
- **MKV, WebM & AVI probing and preview**: Uses `ffprobe`/`ffmpeg` fallback metadata probing and filmstrip thumbnail generation when native AVFoundation playback is unavailable, plus debounced live frame decoding when scrubbing the timeline.
- **Fast input-seeking MP4 segment export**: Reworked `ffmpeg` video segment export to use per-segment input seeking (`-ss` before `-i`), strip incompatible subtitle/data streams, preserve primary audio across multi-track containers, and use hardware H.264 acceleration (`h264_videotoolbox`) on macOS with `libx264` fallback.
- **macOS GUI binary discovery & long-video navigation**: Explicitly resolves `ffmpeg`/`ffprobe` in Homebrew and system locations when launched from Finder/Spotlight, adds `-10s` / `+10s` jump controls for videos over 2 minutes, and displays a live export progress bar.

## [1.0.125] - 2026-12-06

Pre-import **Edit a file** (« Éditer un fichier ») Media Editor inside **Join File(s)** for tailoring images and videos before importing them into a note.

### New & Improved
- **Edit a file (« Éditer un fichier ») in Join File(s)**: Added a dedicated pre-import Media Editor accessible directly from the Join File(s) dialog while keeping your typed legend, undo history, and encrypted-container sealing boundary intact.
- **Image editor**: Interactive crop frame with free and aspect-ratio presets (`Free`, `Original`, `1:1`, `16:9`, `4:3`, `3:2`), ±90° rotation, horizontal/vertical mirror flip, EXIF orientation normalization, live output dimension readout, reset, and lossless identity passthrough when unmodified.
- **Video editor**: Filmstrip multi-segment timeline with live playback preview that skips cut-out passages, start/end trim handles, split at playhead, cut/keep toggles per passage, segment merge, and native multi-segment export (macOS & iOS `AVFoundation`, Android `MediaExtractor`/`MediaMuxer`, desktop `ffmpeg` fallback).

## [1.0.124] - 2026-12-06

Rounded and padded desktop Explorer inset container for cleaner visual breathing room.

### New & Improved
- **Rounded Explorer inset container**: Added `12.dp` rounded corners and symmetric `8.dp` inner padding around the desktop Explorer panel content so the search bar, toolbar, Space card, and Shared section breathe cleanly inside the sidebar.

## [1.0.123] - 2026-12-06

Studio Aéré desktop UI modernization, external Google Drive overwrite guard with local note version history, and Room v16 Google Drive API delta cache.

### New & Improved
- **Studio Aéré desktop UI**: Unified macOS titlebar with an integrated right-aligned live search bar and quick command palette (`⌘P`), structured left rail and explorer panel matching the preview header surface (`#F4F5F8` / `headerBg`) with floating category capsules, permanent bottom 8-tooth Settings icon, conditional Keychain rail shortcut, cleaner side-panel Settings without a duplicate close button, crisp `10.dp` card corners, and tighter folded-editor spacing.
- **External Google Drive overwrite guard & local note version history**: Protects against silent external Google Drive overwrites and preserves local note version history.
- **Google Drive API optimization (Room v16 delta cache)**: Added Room v16 delta caching and request deduplication to cut redundant Google Drive API calls.

### Fixed
- **Locked Keychain container icon**: Prioritized the Keychain shield icon over the generic padlock for locked Keychain containers in the Explorer tree.

## [1.0.110] - 2026-12-06

Hardened desktop exit sync protection (`Cmd+Q` / window close) for Google Drive pulls, shared links, and LAN spaces, plus more compact Drive storage setting text.

### New & Improved
- **Comprehensive desktop exit sync guard (`Cmd+Q` / window close)**: Closing Noteelus now also waits for in-flight Google Drive note pulls (even without local edits), in-flight shared-link syncs, unpublished read-write shared contributions, pending LAN remote persists and throttled edits/structure deltas, and active incoming/outgoing LAN attachment transfers—showing dedicated shared-link and local-network progress labels while keeping instant exit when idle and **Cancel** / **Quit without waiting**.
- **Compact default Drive storage setting**: Refined the default large-file Drive storage preference in Settings with concise per-mode hints.

## [1.0.109] - 2026-12-06

Per-note, folder, container, and space link browser selection, clearer default Drive storage settings, and a concurrent sealed-file write race fix.

### New & Improved
- **Per-note and inheritable link browser selection**: Right-click or open the menu on any Space, Container, Folder, or Note and pick **Link browser** (**Navigateur des liens**) to choose which installed browser opens `http`/`https` links (with **Note -> Folder -> Container -> Space -> System default** inheritance, local per-device storage, and automatic fallback to the OS default if a browser is unavailable). Also applies to website links in Keychain entries.
- **Clearer large-file Drive storage setting**: Clarified the title and description of the default large-file Drive storage preference in Settings.

### Fixed
- **Concurrent sealed-file sync race**: Fixed a `FileNotFoundException` race in `SealedFiles.writeWhole` when concurrent poster syncs wrote the same sealed file simultaneously.

## [1.0.108] - 2026-12-04

Instant placeholder cards when importing multiple or large files, linear-feeling media volume control, and full keyboard controls for large-view videos.

### New & Improved
- **Instant placeholders on file drop, paste, and pick**: Dropping, pasting, or picking multiple or large files now inserts temporary placeholder lines immediately (folded as `importing…` / `importation…` in the editor and rendered as an `Adding to note…` / `Ajout à la note…` progress card in the note view), swapping each file in-place as it finishes without breaking single-step Undo or persisting temporary tokens.
- **Linear-feeling media volume control**: Applied a perceptual quadratic taper (`x²`) to video and audio volume sliders so perceived loudness scales smoothly across 0%–100% instead of bunching up near 0%.
- **Large-view video keyboard controls**: Added `Space` (play/pause), `←` / `→` (±5s seek), `↑` / `↓` (±5% volume), `M` (mute/unmute), and `Shift+←` / `Shift+→` or `PageUp` / `PageDown` (previous/next media item) when viewing videos in Large View.

## [1.0.107] - 2026-12-04

Buffered mobile video playback with Media3 ExoPlayer, synced custom video preview frames across devices, mobile double-tap Large View & long-press menus, direct mobile Back exit, and upload-only exit Google Drive sync.

### New & Improved
- **Buffered Android video playback (Media3 ExoPlayer)**: Replaced Android's `MediaPlayer` with Media3 ExoPlayer adaptive buffering (`DefaultLoadControl`) combined with multi-cursor interleaved MP4 read-ahead and lock-free AES-GCM pre-decryption so local, encrypted, and Drive online-only videos stream smoothly without stuttering.
- **Mobile media gestures (double-tap to open Large View, long-press for menu)**: On touch devices, double-tapping any picture, mosaic tile, GIF, or local/online-only video opens Large View immediately, while long-pressing is dedicated to the context submenu (including **Cadrer** on mosaic tiles; long-press + drag still reorders pictures). Desktop mouse gestures remain unchanged.
- **Cross-device custom video preview sync**: Video preview frames chosen via **Choisir l'aperçu** embed an encrypted JPEG timestamp marker and sync cleanly across Desktop and Mobile (including encrypted containers and Drive online-only videos) without redundant re-streaming or stale cache thumbnails.
- **Direct mobile Back exit**: Pressing or swiping Back from the root note view on mobile now exits Noteelus directly instead of stepping back through note history.
- **Cleaner desktop note footer**: Zero counts are hidden in the desktop note footer bar.

### Fixed
- **Upload-only exit Google Drive sync**: Closing Noteelus now preempts background downloads, waits only for pending uploads, reports an accurate upload-only counter, and defers large locked encrypted files so playing a video never triggers a multi-minute download stall on exit.
- **Zero Large View video resets**: Preserved Large View video identity across sibling attachment/sync updates, paused desktop video playback without resetting position when switching window focus, and eliminated seek/loop resets on macOS AVFoundation.
- **Online-only video touch controls**: Added the missing **Agrandir** touch button on Drive online-only video cards and fixed multi-file online-only menu detection.

## [1.0.104] - 2026-12-03

Proactive background Google Drive sync, cancellable exit Drive sync dialog, and inline attachment renaming on double-click.

### New & Improved
- **Proactive background Google Drive sync**: Syncs Drive automatically in the background shortly after edits, when switching notes, when locking an encrypted container, and when hiding, minimizing, or backgrounding Noteelus on Desktop.
- **Cancel exit Drive sync to stay in Noteelus**: Added a Cancel button to the closing Google Drive sync dialog so you can cancel quitting and return to Noteelus instead of waiting or forcing quit.
- **Inline attachment renaming on double-click**: Double-clicking an attachment's filename now lets you rename it directly inline on the card.

## [1.0.101] - 2026-12-03

Video long-press Play-button ring, looping & Drive online video Large View playback, stop media on app exit/background, and inline video preview frame picker.

### New & Improved
- **Video long-press ring around Play button**: On video cards, holding to open Large View now fills a circular progress ring directly around the centered Play button (`AroundCenterPlay`) instead of showing a separate floating badge.
- **Auto-looping videos in Large View**: Videos started inside Large View now loop seamlessly when reaching the end instead of closing or stalling.
- **Inline video preview frame picker**: Added an inline poster picker allowing users to choose a custom preview frame for video attachments.
- **Larger custom PDF dimension separator**: Enlarged the `×` separator between custom width and height fields in the PDF/JPG export modal for better readability.

### Fixed
- **Encrypted & Drive online-only video Large View**: Wired Google Drive `OnlineOnly` videos into long-press and Large View streaming, preserved Large View across Drive/sync refreshes by matching the shown filename, and prevented modal dismissal from blocking subsequent reopens.
- **Stop audio & video playback when leaving or quitting the app**: Immediately stop all active audio and video playback when backgrounding, minimizing, hiding, locking, or quitting Noteelus across Desktop, Android, and iOS.
- **Read-only encrypted container unlock**: Avoided redundant Google Drive sync and exit waits when unlocking read-only encrypted containers.

## [1.0.98] - 2026-12-03

Floating media long-press expand badge, custom export dimensions, desktop note media count, and Drive/vault polish.

### New & Improved
- **Floating expand badge for media long-press**: Replaced the edge-shrink frame cue with a floating expand badge (`⤢`) and circular accent progress ring near the pointer or above the finger, flipping solid on completion.
- **Custom export dimensions & vector swap icon**: Added custom width/height format inputs and a crisp vector orientation swap icon in the PDF & JPG export preview modal.
- **Desktop footer media count**: Displayed the current note's media count in the desktop footer bar.
- **Clarified exit Drive sync time wording**: Improved the estimated remaining-time label on the desktop exit Drive sync overlay.

### Fixed
- **Damaged sealed media fallback**: Short-circuited damaged sealed media reads before falling back outside the vault.

## [1.0.97] - 2026-12-03

Buffered video playback across Desktop and Android, customizable PDF/JPG export preview modal, animated vault recovery progress, and update & UI polish.

### New & Improved
- **Buffered encrypted & plain video playback**: Added multi-layer chunk caching, adaptive sequential read-ahead, HTTP/1.1 Keep-Alive streaming, native AVFoundation forward buffering & zero-allocation frame pacing on macOS, and buffered `MediaDataSource` read-ahead with buffering state tracking on Android to eliminate playback micro-stutters.
- **Customizable PDF & JPG export preview modal**: Added a print-style preview modal before exporting notes to PDF or JPG so you can inspect and customize the output layout.
- **Animated vault file recovery progress**: Added live animated progress and per-stage counts while scanning and running encrypted vault file recovery.
- **Clearer update prompts & exit sync wording**: Improved app update advertising across mobile and desktop, and polished the remaining-time wording in the Desktop Google Drive exit sync dialog.

### Fixed
- **Crash log actions on phone width**: Kept crash log action buttons cleanly on a single row on narrow mobile screens.

## [1.0.96] - 2026-12-03

LAN collaborative peer-text selection fix, startup crash report dialog with iOS capture and GitHub issue reporting.

### New & Improved
- **Startup crash report dialog & GitHub issue reporting**: Detect previous-session crashes on launch, show a dedicated crash report dialog, capture native/Kotlin crashes on iOS as well as Desktop and Android, and let users open a pre-filled GitHub issue directly from the dialog or Settings → About.

### Fixed
- **LAN collaborative note text preservation when selecting peer edits**: Fixed Pretty View block sync (`NoteeShownTextEditor` / `textVersion`) and stale `BasicTextField` / `NoteeTableCellField` selection callbacks so clicking or dragging to select text added by another peer (inside an existing paragraph or in a newly inserted block above) never hides or deletes that peer's text, and hardened `LanSpaceService` throttle broadcasting and 3-way merge base retention.

## [1.0.95] - 2026-12-03

Android damaged-video crash fix, lean exit Drive sync progress, and clearer editor tab bar tooltips.

### New & Improved
- **Lean Desktop exit Drive sync dialog**: Added a slim progress bar, file counts, and maximum countdown when finishing Google Drive sync on exit.
- **Clearer editor tab bar tooltips**: Clarified expand/shrink tooltips on the editor tab bar.

### Fixed
- **Android crash when opening damaged or failing encrypted videos**: Removed the nested `verticalScroll` inside `RecoverFilesDialog` so the recovery dialog opens cleanly on phones and desktops, and hardened Android `MediaPlayer` and `MediaDataSource` error handling during playback and streaming.

## [1.0.94] - 2026-12-02

Native macOS AVFoundation video player (HEVC/H.265, H.264, ProRes, and streaming without re-encoding), hardened encrypted merge & recovery guarantees, and legacy Drive sync cleanup.

### New & Improved
- **Native macOS AVFoundation video player**: Added a universal (`arm64` + `x86_64`) native AVFoundation player (`MacAvVideoPlayer`) with hardware decoding, rotated portrait video support, poster generation, and HTTP Range streaming for both plain and encrypted `.nfile` videos in original codecs (including HEVC/H.265 and MOV).
- **Hardened encrypted container recovery**: Probed remote `ONLINE_ONLY_LARGE` `.nfile` attachments on demand via chunk-0 Range reads before downloading during recovery, and automatically repaired corrupted local `.nfile` copies from valid Google Drive copies when available.

### Fixed & Cleaned Up
- **Complete merge & recovery re-sealing**: Ensured re-sealed `.nposter` thumbnails are re-uploaded with older Drive copies trashed, preferred the newest Drive sealed copy (`maxWith`) across sync and streaming, and prevented already-rekeyed files from aborting container merges.
- **Removed obsolete Drive legacy migrations**: Removed the legacy French `Pièces jointes` rename path and legacy v10 flat-root Drive migration path.

## [1.0.93] - 2026-12-02

One-click file copy download in Pretty View, plus encrypted container merge re-sealing and damaged-file recovery.

### New & Improved
- **One-click download on Pretty View file cards**: Added a trailing *Save a copy…* download button on local and online-only file attachment cards so you can export any file (`.zip`, `.exe`, `.pdf`, etc.) directly to disk while clicking the card still opens it.
- **Damaged encrypted file recovery dialog**: Added a guided recovery dialog to inspect and recover encrypted container files sealed under an older key during merges.

### Fixed
- **Encrypted container merge file re-sealing**: Fixed file re-sealing when merging concurrently encrypted containers across devices so attachments remain readable after merge.

## [1.0.92] - 2026-12-02

Zero-copy streaming for large encrypted videos, expanded diagnostic error logging, reliable LAN attachment & folder tree sync, unobstructed remote cursors, and blue LAN status indicator.

### New & Improved
- **Unobstructed LAN remote cursors**: Removed the large peer-name pill above remote cursors while keeping each collaborator's crisp colored caret, top dot, and selection highlight so colleagues' text stays readable while editing together.
- **Blue LAN status indicator**: Switched the Space LAN connected/peer-detected diode from green to blue across the Space header, Space bar pill, and peer badge.
- **Expanded diagnostic error logging**: Settings → About → Crash log now captures privacy-safe operational errors across video decoding/streaming, encrypted vault file opening, Google Drive transfers, and attachment imports in addition to fatal crashes.

### Fixed
- **Large encrypted videos & streaming attachments**: Streamed encrypted videos chunk-by-chunk on Desktop without decrypting whole 900+ MB copies into `open/`, reused saved `.nposter` thumbnails for local videos, prevented retry attempts from closing the local HTTP Range server prematurely, added loading feedback, and streamed large file imports/drops/pastes (`>= 16 MiB`) instead of buffering them in RAM.
- **LAN attachment & media transfers**: Raised transfer limits (up to 150 MiB attachments, 256 KiB chunks), moved file sending off the event loop with bounded concurrency, added resilient multi-peer fallback, explicit unavailable responses, 20 s timeouts, reconnect auto-retry, and automatic UI refresh in Pretty View and Note Details once incoming LAN files arrive.
- **LAN folder, container & deletion sync**: Added monotonic per-room logical clocks, folder move and note/container ordering sync, local mutation and resurrection guards, departure tombstones, and clean local data removal when leaving a LAN space.

## [1.0.91] - 2026-12-02

Durable background Google Drive sync on Android, hardened Desktop exit sync, and encrypted container sync fixes.

### New & Improved
- **Durable background Drive sync on Android (WorkManager)**: Added an Android WorkManager `CoroutineWorker` (`DriveSyncWorker`) that survives backgrounding, Recents swipes, process termination, and offline gaps to finish syncing notes and attachments across primary and secondary accounts.
- **Hardened Desktop exit sync**: Increased interactive window close / `Cmd+Q` Drive sync timeout from 5 s to 60 s (with immediate cancellation via *Quit without waiting* / `Esc`), retried failed file passes when online, protected exit against unexpected flush errors, and refreshed shared-out manifests on flush.

### Fixed
- **Encrypted container & Drive sync**: Triggered Drive sync automatically when moving or copying sealed notes and folders inside or between encrypted containers, and prevented the conflict dialog from disappearing during encrypted container merges.
- **Safe URI & mailto handling**: Handled missing email clients or browsers gracefully when opening external links or feedback emails on Android and Desktop.

## [1.0.90] - 2026-12-02

Progressive HTTP Range video streaming for plain and encrypted Drive attachments, plus Android mobile video playback fixes.

### New & Improved
- **Progressive video streaming from Google Drive**: Start playing online-only `.mp4`, `.m4v`, and `.mov` videos immediately via HTTP `Range` requests without waiting for full download, including zero-knowledge chunked decryption inside encrypted containers (`LocalVideoStreamServer` loopback Range proxy on Desktop, `RandomAccessMediaDataSource` on Android), complete with inline scrub/volume controls and automatic first-frame thumbnail capture.

### Fixed
- **Android mobile video playback**: Opened private local files via `FileDescriptor` instead of raw path strings for `MediaPlayer` and `MediaMetadataRetriever`, deferred `MediaPlayer.start()` until `TextureView`'s `Surface` is attached, configured `USAGE_MEDIA` `AudioAttributes`, and stacked volume controls cleanly on narrow portrait cards.

## [1.0.89] - 2026-12-01

Zero-knowledge encrypted video thumbnails (`.nposter`) and Drive size badges for encrypted containers.

### Improved & Fixed
- **Encrypted video preview thumbnails (`.nposter`)**: Online-only videos inside encrypted containers now capture, cache, and sync encrypted thumbnail posters (unlocked in memory via Coil alongside container keys) before eviction or on first playback, and show their Google Drive byte size in preview cards and Note Details.
- **Plain online-only video previews**: Capture thumbnails before manual local eviction, preserve Google Drive `thumbnailLink` across metadata refreshes, fall back cleanly on signed thumbnail URLs, and auto-play sealed videos immediately after clicking Play.

## [1.0.88] - 2026-12-01

Refined Drive storage mode labels and fixed a shutdown crash on startup cleanup.

### Improved
- **Online-only video preview cards**: Render online-only videos as rich video preview cards in Pretty View with locally cached thumbnails or Google Drive video thumbnails, aspect-ratio frame, Drive badge, one-click temporary playback, and local pin button.
- **Drive storage labels**: Renamed the large-media storage option to *Large media on Drive* / *Large media* (French: *Médias volumineux sur Drive* / *Volumineux*) for clearer, more polished menus and settings.

### Fixed
- **Shutdown crash on lazy `AppLock` lookup**: Prevented `ContainerVault` and deferred Koin lookups from resolving uninitialized singletons (like `AppLock`) after Koin stops or its coroutine scope is cancelled.

## [1.0.87] - 2026-12-01

Note details dialog, synced Drive online-only attachment storage, and individual media downloads.

### New & Improved
- **Note Details dialog (right-click / long press)**: View note location, created and updated timestamps, word/character/line counts, Google Drive sync status, local vs. Drive media sizes, storage controls, and the full list of attachments.
- **Synced per-note Drive storage (`Keep locally` / `Large media on Drive` / `Online only`)**: Set a note's media storage policy via the right-click menu or Note Details, plus configure the default for new notes in Settings → Google Drive (defaults to `Large media on Drive`: all videos and files ≥ 3 MB stored on Drive only while keeping images local when Drive is connected); once Google Drive confirms upload, evicted copies are removed across devices while preserving temporary image previews and on-demand temporary playback for videos, audio, and files (auto-cleaned on leave or exit).
- **Per-attachment controls**: Download a specific file locally, free its local copy while keeping it safely on Google Drive, or export a copy directly from Note Details or online-only media cards.

## [1.0.86] - 2026-12-01

Cleaner Map settings delete card, smoother mobile map gestures, and refreshed Keychain icon.

### Fixed & Improved
- **Sober Map settings delete card**: Updated the Delete map button in Map settings to use a clean, understated `SettingsCard` frame matching the rest of the sheet.
- **Mobile map pinch zoom & pan**: Added two-finger pinch zoom and pan gestures for interactive maps on mobile.
- **Keychain (Trousseau) icon**: Updated the Trousseau icon to a cleaner rounded keyhole badge.

## [1.0.85] - 2026-12-01

Safer biometric unlock for encrypted vaults and refined Map settings cards.

### Fixed & Improved
- **Password required alongside biometrics for encrypted containers & Keychains**: Always require a master password when protecting encrypted containers and Keychains with biometrics so vaults remain recoverable and never depend on biometrics alone.
- **Map settings panel polish**: Refined card layout and styling for editing map data and deleting maps in the Map settings panel.

## [1.0.84] - 2026-12-01

Cleaner mobile Pretty View editing with a docked keyboard toolbar and automatic breathing room around active text and selection handles.

### Fixed
- **Mobile Pretty View keyboard toolbar & text visibility**: Dock Pretty View controls into a clean single-row bar below the note whenever the soft keyboard opens or Search/Tools are active, surface 1-tap inline formatting chips directly in the keyboard bar, and automatically scroll/pad edited paragraphs and table cells so selection handles and text remain clear of the keyboard and toolbars.

## [1.0.83] - 2026-12-01

Encrypted Keychain vault across Desktop, Android, and iOS, refreshed mobile Pretty View floating controls, and drawer/map refinements.

### New & Improved
- **Encrypted Keychain Vault**: Store logins, bank cards, and secret notes/keys inside hardware-isolated encrypted Keychain containers with a built-in password & passphrase generator, TOTP 2FA codes, security audit, CSV import (Bitwarden, Chrome, Firefox, KeePassXC), Android Autofill service, and Desktop global Quick-Fill palette + auto-type.
- **Mobile Pretty View floating controls**: Minimize the floating switch bubble to the right edge by default, enlarge the white floating island for easier tapping, and expand `+` into a two-row tools panel with icon-labeled inline formatting (bold, italic, underline, strikethrough, highlight, text colors, links, clear) and all block insertions.
- **Drawer Export menu & Map settings polish**: Group mobile drawer export actions into a single Export menu, use a pencil icon for Map settings with a dedicated Delete map card, and show compact mobile snackbars with cleaner long-text handling.

## [1.0.82] - 2026-12-01

Real-time LAN collaboration with live peer cursors and fluid keystroke-preserving sync, flexible combined biometrics + password lock, and mobile/photo refinements.

### New & Improved
- **Live LAN remote peer cursors & smooth real-time sync**: Display connected peers' colored vertical carets, name pills, and translucent selection highlights across both the Source Editor and Pretty View; merge concurrent edits at character level (`TCP_NODELAY`, throttled updates, and non-blocking saves) while preserving local caret, selection, IME composition, and focus.
- **Combined biometrics and password lock**: Allow configuring biometrics and a password together without conflicting rules, and switch unlock method directly when decrypting.

### Fixed
- **Android photo GPS EXIF permission**: Request `ACCESS_MEDIA_LOCATION` and resolve the original MediaStore URI so imported photos retain GPS coordinates.
- **Mobile navigation & video controls**: Prevent the software keyboard from opening when switching spaces in the drawer, allow toggling mobile video overlay controls off on quick tap, remove accidental horizontal swipe between editor and Pretty View, and fix escaped quotes in Compose string resources.

## [1.0.81] - 2026-12-01

Passwordless biometric and system unlock across macOS, Windows, and Android, double-click inline note renaming in the tree, and multi-format photo GPS EXIF/XMP import.

### New
- **Passwordless biometric & system unlock**: Protect the app lock or encrypted containers directly with Touch ID / Mac password on macOS, Windows Hello (fingerprint, face, or PIN) on Windows, or fingerprint / face / device PIN on Android without requiring a separate Noteelus password.
- **Inline tree note renaming**: Double-click any note directly in the explorer tree to rename it inline (Enter or click-outside saves, Escape cancels) without slowing down single clicks.

### Fixed
- **Photo GPS EXIF/XMP recognition**: Map photo import now extracts GPS coordinates and dates from HEIC/HEIF, PNG, WebP, TIFF, and XMP metadata alongside JPEG, preserves EXIF GPS on Android via the document image picker, and normalizes HEIC photos for crisp display on macOS.
- **Media size pill bounds**: Keep the video and image size selector pill constrained inside the Pretty View pane viewport.

## [1.0.80] - 2026-11-30

Faster renaming in explorer, tab, and space dialogs.

### Improved
- **Pre-selected rename field**: Opening a rename dialog for a note, folder, container, or space now pre-selects the existing name so typing replaces it immediately.

## [1.0.79] - 2026-11-30

Reliable keyboard and panel deletion for Graphs and Maps on macOS Desktop.

### Fixed
- **Graph & Map keyboard deletion on Desktop**: Focus the Graph settings popup immediately upon mount so `Backspace`/`Delete` deletes the graph cleanly, keep clicked Map blocks selected even when a slight pointer wobble persists `view=` to the fence, and prevent toggling boolean variable switches from selecting the variable for deletion.

## [1.0.78] - 2026-11-30

Easier widget deletion in Pretty View via context menus, keyboard shortcuts, and widget settings panels.

### Improved
- **Widget deletion in Pretty View**: Right-click any widget (Map, Graph, Variable, Note link, API, Details, Table, or Error) to delete it with single-step undo, click non-text widgets to delete them with Backspace/Delete without interrupting text fields, and delete Graphs or Maps directly from their settings panels.

## [1.0.77] - 2026-11-30

Interactive video seek, volume, and mute controls, strict aspect-ratio preservation, and unlocked encrypted video previews.

### Improved
- **Video playback controls**: Added a seek bar to scrub within videos, a volume slider, and a click-to-mute sound icon (with remembered volume across videos) in both inline note cards and the full-screen viewer.
- **Strict aspect-ratio preservation**: Videos now preserve their exact proportions across desktop and Android without stretching or deformation, including portrait videos and encrypted videos before a poster loads.
- **Unlocked encrypted video previews**: Decrypted containers now show video preview thumbnails immediately in notes, the large viewer, and the Files Gallery while keeping locked containers sealed.
- **Note switcher header hover**: Inset the note switcher hover background cleanly inside the Pretty View pane header.

## [1.0.76] - 2026-11-30

Silent background updates with one-click restart on macOS and Windows, plus a direct website download option on Android.

### Improved
- **Silent in-place updates on macOS & Windows**: Verified updates pre-download quietly in the background, reuse cached installers via SHA-256, and install silently with automatic restart (atomic bundle swap with signature check on macOS, silent NSIS `/S /RELAUNCH` on Windows).
- **Android update dialog**: Keeps automatic update detection and one-tap in-app APK updates while adding a direct link to the download page (`noteelus.github.io/download`).

## [1.0.75] - 2026-11-30

Refined Desktop and Mobile header icons, collaborative Google Drive read/write sharing, and synchronous LAN Spaces.

### New
- **Synchronous LAN working Space**: Dedicated local-network Space slot with automatic peer discovery and real-time socket synchronization.
- **Collaborative Google Drive read/write sharing**: Shared Drive folders and containers now support collaborative read/write async mirroring with transparent auto-merge (database schema v13).

### Improved
- **Refined Desktop & Mobile header icons**: Replaced the chunky orange Settings icon and oversized mobile drawer utility icons (`Files`, `Lock`, `Settings`, `Close`) with crisp monochrome Tabler icons inside balanced buttons, reserving the accent color for active states.

## [1.0.74] - 2026-11-30

Cleaner Pretty View header and quick note deletion from the note switcher dropdown.

### Improved
- **Hover-only note switcher chevron**: The note-switcher chevron (`⌄`) next to the note title now appears only when hovering the header (and stays visible while the dropdown is open), keeping the reading bar uncluttered at rest.
- **Delete hovered note from switcher dropdown**: Hovering any deletable note in the header switcher menu reveals a trailing trash icon to delete that note directly through the confirmation dialog without switching to it.

## [1.0.73] - 2026-11-30

Cleaner Google Drive first-launch sync for new installations and more reliable batch conflict resolution on mobile.

### Fixed
- **First-launch demo notes on Google Drive**: Fresh installs connecting to an existing Google Drive account no longer raise conflicts on untouched demo notes or resurrect previously deleted demo notes, while preserving locally edited demo notes and uploading cleanly to brand-new empty Drive accounts.
- **Batch conflict resolution (« Keep the most recent » + « Apply to all »)**: Conflict resolution runs on the app-long sync scope so mobile screen lock, rotation, or backgrounding cannot cancel it mid-way, applies Drive changes locally immediately even offline, and keeps the apply-to-all state synchronized when reopening conflicts from Settings.

## [1.0.72] - 2026-11-30

Public Google Drive sharing, Pretty View right-click insertion fixes, and note switcher polish.

### New
- **Public Google Drive sharing & Shared with me**: Share folders and containers via public Google Drive links and sync shared links read-only in a dedicated *Shared with me* section using the `drive.file` scope.

### Fixed
- **Pretty View right-click block insertion**: Fixed right-clicking on empty/temporary paragraphs and focused multi-block or leading-blank paragraphs to insert widgets (including Map, Graph, Table, etc.) cleanly.
- **Pretty View note switcher**: Replaced the active note's checkmark with the space-style accent dot in the header dropdown.

## [1.0.71] - 2026-11-30

In-app GitHub update detection and installer across macOS, Windows, and Android, plus encrypted media streaming on Android and Pretty View polish.

### New
- **In-app update detection & installer**: Automatic daily update checks via `noteelus.github.io/update.json`, manual check and toggle in Settings, SHA-256 integrity verification, and direct native installer launch on macOS, Windows, and Android.
- **Android encrypted media streaming**: Stream encrypted videos and audio on Android directly via `MediaDataSource` without decrypting full temporary files to disk.

### Fixed
- **Editor ↔ Pretty View sync & note switcher**: Restored the edited line reliably when switching views, eliminated note switcher dropdown flakiness, made `:::details` title bar toggling immediate, and improved `::var` layout on narrow mobile screens.

## [1.0.70] - 2026-11-28

Pretty View header note switcher and smoother collapsible `:::details` title bar interactions.

### New
- **Pretty View header note switcher**: Replaced the left hover `<` `>` arrows with a right-side dropdown note switcher next to the note title.

### Fixed
- **Pretty View `:::details` title bar**: Single-clicking the title bar now opens or closes the section, while double-clicking opens inline title editing without toggling the section.

## [1.0.69] - 2026-11-26

Pretty View editing stability improvements and native macOS Intel installer support.

### Fixed
- **Pretty View editing on empty notes & leading blank lines**: Fixed duplicate lines, squashed empty-line fields, and focus loss when pressing Enter or typing spaces at the start of an empty note, at the start of any paragraph (including inside `:::details` sections), or when switching directly between empty notes.
- **Empty-note Enter & Undo/Redo**: Fixed 1-second input stalls and focus drops when pressing Enter, Backspace, or Cmd+Z / Cmd+Shift+Z on emptied lines or paragraphs in Pretty View.

### New
- **macOS Intel installer**: Added native `x86_64` macOS `.pkg` build alongside Apple Silicon, Windows, and Android downloads.

## [1.0.68] - 2026-11-24

Refreshed mobile reading experience with floating islands and unified Swiss Sheet dialogs across the app.

### New
- **Refreshed mobile Pretty View & floating islands**: Seamless edge-to-edge paper canvas behind the status bar and gesture bar (Android & iOS), frosted left island (`☰ • 🔍 • +`) that auto-hides while reading and expands with liquid-volume spring physics for inline search and quick block insertion, and a draggable YouTube-PiP-style accent switch pill that hides while searching or inserting.
- **Unified Swiss Sheet dialogs**: Modernized, cohesive dialog design across encryption, app lock, Drive conflicts, and settings, including password reveal toggles and clearer destructive confirmations.

## [1.0.66] - 2026-11-24

First public beta release featuring the redesigned Liquid Glass app icon, Studio Explorer, improved travel map timelines, and smoother editor scrolling.

### New
- **New Liquid Glass app icon**: Refined edge-to-edge ruled notebook icon across macOS, Windows, Android, and iOS.
- **Studio Explorer & animated Spaces**: Sharper container hierarchy with direct container icons, color dots in Space menus, full-name hover tooltips, and animated active Space chip.
- **Travel map itinerary timelines**: Alternating centered timeline and Minimal timeline mode alongside Full and Off, with smoother map hover interaction.
- **Refined scrolling & Google Drive layout**: Auto-hiding accent-colored scrollbars in Editor and Pretty view, English Drive attachment folder naming (`Attachments`), and AI agent Drive entry files (`AGENTS.md`, `INBOX.md`, `INDEX.md`).

## [1.0.43] - 2026-11-20

Offline journey maps gain persistent camera positions and cut-paper shadows, plus crisp editor spacing and demo itineraries.

### New
- **Map camera persistence**: Your zoom level and framing inside `map-3d` and `map-2d` blocks are now remembered directly in the note header (`view=...`), keeping exports and reopening faithful.
- **Cut-paper 2D map relief**: Visited countries in the 2D Blueprint view now cast a crisp optional cut-paper shadow (`shadow=on|off`).
- **Independent line spacing**: Set separate line spacing for the raw Markdown editor and the Pretty reading pane in Settings.
- **3D & 2D travel map widget**: Draw interactive globes (`map-3d`) and architectural blueprints (`map-2d`) 100% offline using embedded Natural Earth coastlines and 7,467 built-in cities, with EXIF GPS photo parsing.

## [1.0.35] - 2026-11-18

Arc-style Spaces, multi-account Google Drive sync, and unified Google Drive settings.

### New
- **Spaces**: Group containers and folders into dedicated Spaces (Personal, Work, Travel), each with its own accent color, Space header banner, and swipe/rail switcher.
- **Multi-account Google Drive sync**: Bind distinct Google accounts to individual Spaces and export whole Spaces or folders as `.zip` archives.
- **Unified Drive card**: Cleaner Google Drive status, frameless quota bar, and quick account switcher in Settings.
- **Whole-note selection**: `Cmd/Ctrl+A` and `Shift+Click` selection across blocks in Pretty view and Editor.

## [1.0.22] - 2026-11-15

Encrypted containers, unified Files gallery, and four calibrated themes.

### New
- **Encrypted Vault Containers**: Seal any container client-side with its own password and one-time recovery key. Titles, contents, and attachments stay encrypted locally and on Google Drive.
- **Unified Files Gallery**: Browse every picture, GIF, video, audio clip, and PDF across your notes in one filterable grid and reuse attachments without duplicating files.
- **Light & Three Dark Themes**: Choose Light or three dark palettes (Graphite, Ink, and Moka) plus five Space accent colors.
- **Programmable Markdown & Charts**: Live `::var` fields, table formulas (`=sum(...)`, `=planned - spent`), cross-note values, and embedded `graph`, `graph-bar`, and `graph-pie` charts.
