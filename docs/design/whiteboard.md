# Noteelus Whiteboard (« Tableau blanc »)

Noteelus Whiteboard brings an infinite, offline-first vector & spatial canvas into Noteelus (`commonMain` across Desktop, Android, and iOS), styled in Noteelus's calm editorial aesthetic without external WebViews.

---

## 1. Product Model

Noteelus supports three cohesive whiteboard workflows:

1. **Standalone canvas-first whiteboards (`board-canvas`):**
   - Created from Explorer `+` → **New whiteboard**, or right-clicking any Folder or non-Keychain Container → **New whiteboard**.
   - Uses `NoteIcon.Whiteboard` in the Explorer, tab strip, search results, and Notes Map.
   - Opens directly into `StandaloneWhiteboardWorkspace`: tab strip on top + full-bleed infinite canvas + collapsible right-hand `WhiteboardSidePeekPanel` when clicking any Note Card.
2. **Inline self-contained whiteboards (`board {file=...}`):**
   - Inserted inside any Markdown note via the editor toolbar (`Insert whiteboard → New whiteboard`), Floating Insert Island, Pretty View `+` menu, or slash/autocomplete suggestions.
   - Renders an auto-fitted live vector preview inside `NoteePictureFrame` (width `30..100%`, alignment `left|center|right`, resizable height `180..720 dp`) with a subtle hover pill (**Edit**, **Settings**, and **Promote to standalone**).
   - Clicking or double-clicking opens the full-screen `NoteeFullWindow` editor in place.
3. **Live-embedded standalone whiteboards (`board {note=<note-uuid>}`):**
   - Embeds any existing standalone whiteboard by `NoteEntity.uuid`.
   - Displays live preview updates, allows editing the source board directly in place, and offers **Open source board** to jump straight to the source whiteboard tab.

---

## 2. Zero-Migration File Format & Notee 1 Fence Architecture

The Room database schema stays untouched at v26.

- **Board payload (`.noteeboard`, schema `version = 1`):** Stored via `NoteFiles` as an immutable UUID-named JSON file (`<uuid>.noteeboard`) using `WhiteboardJsonCodec`.
- **Inline fence:**
  ````markdown
  ```board Architecture {file=<uuid>.noteeboard h=400 w=75% align=center}
  - ![Diagram](<img-uuid>.png)
  - @note[Sprint Plan](<note-uuid>)
  - [el_1] Core sync engine
  ```
  ````
- **Standalone note fence:**
  ````markdown
  ```board-canvas {file=<uuid>.noteeboard}
  - @note[Design Doc](<note-uuid>)
  - [el_2] Offline storage
  ```
  ````
- **Why this satisfies all Noteelus invariants automatically:**
  - `NoteFiles` garbage collection & `DriveAttachments.attachmentNamesOf` inspect note text and track both `.noteeboard` files and embedded canvas images across Google Drive, `ContainerVault` (AES-256-GCM sealing + `vault.openPicture`), `ContainerBorder`, `LanSpaceService`, and `NotesZip`.
  - Saving a whiteboard writes a new immutable `.noteeboard` snapshot via `NoteFiles` and updates the fence cleanly in one atomic edit, preserving Note Undo/Redo and throttled `NoteVersionHistoryStore` snapshots (`NoteSnapshotReason.WHITEBOARD_EDIT`).
  - Mirror lines (`- ![alt](img)`, `- @note[Title](uuid)`, `- [elemId] text`) are auto-maintained on save and filtered cleanly in `DeepSearchEngine` & `NoteeEditorFolds` so structural metadata never leaks in snippet previews, while clicking a search match computes `noteeBoardElementIdAtOffset` to center and highlight the matching canvas element.
  - Drive conflicts on standalone whiteboards avoid `<<<<<<<` merge markers: the conflict dialog offers **Keep both boards**, preserving the local board and saving the Drive version as a clean sibling duplicate note (`(conflit)`).

---

## 3. Canvas Capabilities & Visual Design

- **8 Element Types (`BoardElement`):**
  1. **Shapes with inline text** (`RECT`, `ROUNDED_RECT`, `DIAMOND`, `ELLIPSE`, `PILL`): None/Tint/Solid fill, Solid/Dashed/Dotted stroke, Thin/Medium/Thick width, opacity, S/M/L/XL text, Sans/Mono font, alignment.
  2. **Smart Connectors & Arrows** (`STRAIGHT`, `CURVED`, `ELBOW`): automatic anchor snapping to shape/note/sticky/image ports with live re-routing, arrowheads (`NONE`, `OPEN`, `FILLED`, `DIAMOND`, `DOT`), and centered pill labels.
  3. **Freehand Pen & Highlighter + Stroke Eraser** (RDP point simplification).
  4. **Standalone Text & Editorial Sticky Notes**.
  5. **Frames / Sections**: named zones moving enclosed elements together (`syncFrameContainment`).
  6. **Images**: clipboard paste, OS Finder drag-drop, or cross-platform `FileKit` picker, stored and encrypted like note attachments.
  7. **Noteelus Note Cards**: live title, icon, container accent bar, clean excerpt, locked-container guard, click-to-open Side Peek panel (with inline Markdown editing and "Open full note"), and Explorer drag-drop support (`LocalExplorerDrag`).
  8. **Laser Pointer**: ephemeral accent trail that fades smoothly and is never persisted.
- **Precision Aids & Zen Chrome:**
  - Floating Zen pills auto-fade during active drawing/dragging (`isActivelyInteracting`) and reappear smoothly on release.
  - Marquee & Shift multi-select, 8 resize handles + rotation handle, smart alignment guides, optional snap-to-grid, Align/Distribute, Group/Ungroup, Lock/Unlock, Z-order, Copy/Cut/Paste/Duplicate, 100-step undo/redo (`WhiteboardHistory`), collapsible minimap, right-click `NoteeMenu`, single-key shortcuts (`V`, `H`, `R`, `D`, `O`, `A`, `L`, `P`, `M`, `E`, `T`, `S`, `F`, `K`), and compact mobile bottom tool dock (`>= 44.dp`) on screens narrower than `640.dp`.
- **Adaptive Palette & PDF/JPG Export:**
  - `WhiteboardPalette` resolves semantic `BoardColor` tokens cleanly across Light (`IslandWhite`/`SnowWhite`), Dark (`Graphite`/`Ink`/`Moka`), Space `AccentColor`, and Light PDF/JPG exports (`LocalDrawsPdf`), omitting interactive overlays in exports.

---

## 4. Local MCP Integration

`McpToolCatalog` and `McpServerEngine` expose:
- `read_whiteboard` (read-only): returns structured `WhiteboardDocument` JSON for standalone or indexed inline boards (resolving linked standalone boards automatically).
- `create_whiteboard` (write): creates a standalone whiteboard (`NoteIcon.Whiteboard`) with optional initial `document` or `elements`.
- `update_whiteboard` (write): supports full `document` replacement or incremental `add_elements` / `update_elements` / `remove_element_ids` / `backdrop`, guarded by `AppLock`, Space allowlist, Keychain prohibition, `ContainerLockedException`, `base_hash`, and `NoteSnapshotReason.MCP_EDIT`.
