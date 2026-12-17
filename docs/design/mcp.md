# Noteelus Local MCP Server (`Streamable HTTP` + `Noteelus --mcp` Stdio Bridge)

**Status:** Designed & implemented on 13 December 2026.  
**Goal:** Give local AI assistants (Claude Desktop, Cursor, Claude Code, Antigravity, VS Code, etc.) real-time, reversible, Notee 1–aware access to Noteelus on Desktop with zero extra dependencies and zero Room database migrations.

---

## 1. Hybrid Transport & Lifecycle

Noteelus Desktop runs a single embedded **MCP Server (JSON-RPC 2.0, protocol `2025-03-26` / `2024-11-05`)** inside the live desktop app, reachable through two complementary transports:

1. **Embedded Streamable HTTP Server (`DesktopMcpHttpServer`):**
   - Uses the already-bundled `jdk.httpserver` (`com.sun.net.httpserver.HttpServer`) and `kotlinx.serialization.json`.
   - Binds strictly to loopback `127.0.0.1` (default port `41731`, automatic fallback to an ephemeral loopback port if busy).
   - Endpoint: `POST /mcp` (JSON-RPC request/batch -> `200 application/json`, notifications -> `202 Accepted`), `DELETE /mcp` (session close `204`), `GET /health` (liveness probe).
   - Security headers: rejects any non-loopback `Host` header (DNS-rebinding defense), rejects any non-loopback `Origin` header (browser CSRF defense), and requires `Authorization: Bearer <256-bit-token>` checked in constant time.
   - Writes an owner-only (`0600`) discovery file `mcp-server.json` (`port`, `token`, `pid`, `url`) next to `noteelus.ipc` in the database directory while running, deleted on stop/exit.

2. **CLI Stdio Bridge (`Noteelus --mcp`, `DesktopMcpStdioBridge`):**
   - Handled early in `main.kt` before Compose/AWT or Room initialization (never opens SQLite directly, never displays a window).
   - Speaks newline-delimited JSON-RPC over `stdin`/`stdout` (diagnostics on `stderr` only).
   - **Clean offline handshake:** When Noteelus is closed, `initialize`, `notifications/initialized`, `ping`, `tools/list`, `resources/list`, and `prompts/list` are answered directly using the static catalog (filtered by `DeviceSettings`) so hosts like Claude Desktop never show a startup crash banner.
   - **Silent tray wake-up (`Noteelus --background`):** On the first actual `tools/call`, `resources/read`, or `prompts/get` while Noteelus is closed:
     - Checks `mcp.enabled` in `DeviceSettings`. If disabled, returns an explicit error without launching Noteelus.
     - If enabled, spawns Noteelus with `--background` (starts silently in the menu bar / system tray with `isMainWindowVisible = false`), waits for `mcp-server.json` + `/health`, and proxies the request.

Complementary to the existing Google Drive agent entrypoint (`AGENTS.md`, `INDEX.md`, `INBOX.md`): both share the same Notee 1 syntax specification (`NoteeAgentSpec.kt`), with MCP providing local real-time access on Desktop and Drive continuing to serve cloud/mobile workflows.

---

## 2. Security, Privacy & Reversibility Model

- **Disabled by default:** `mcp.enabled = false` until explicitly toggled on in `Réglages > MCP`.
- **AppLock enforcement:** Whenever `AppLock.state.value.isLocked == true`, all MCP calls fail immediately with `-32001` (`Noteelus is locked`).
- **Keychain isolation (hard invariant):** Containers with `isKeychain == true` (passwords, payment cards, TOTP, API keys) are permanently invisible and rejected across every tool, resource, search, and agenda query.
- **Encrypted containers (aligned with `DeepSearchEngine`):**
  - Locked encrypted containers are never read or modified; counts appear only as metadata (`locked_container_count`).
  - Encrypted containers already unlocked by the user in the active session are readable and writable via `NoteRepository` / `ContainerVault` (sealing new content and new attachments cleanly).
  - Crossing out of an encrypted container (`move_note` out of an encrypted container, or targeting Keychain) is strictly refused.
- **Permission modes & Space allowlist:**
  - `mcp.writeEnabled` (`true` by default once MCP is enabled; 1-click toggle to Read-Only hides write tools from `tools/list` and blocks write calls with `-32002`).
  - `mcp.allowedSpaceUuids`: empty = all Spaces allowed; otherwise restricts every listing, search, read, write, and agenda operation strictly to the selected Spaces.
- **Reversible edits:**
  - Every note content modification records a pre-edit snapshot in `NoteVersionHistoryStore` (`NoteSnapshotReason.MCP_EDIT`) before applying.
  - Edits go through `NoteRepository.transformNoteContent` / `NoteEditorSession`, updating the live editor/pane immediately and recording an Undo step when the note is open.
  - Optional (required on `overwrite_note`) `base_hash` MD5 optimistic concurrency check prevents silent clobbering of concurrent user edits.
  - Deletion (`trash_note`) only moves notes to the recoverable Corbeille; permanent deletion (`deleteNoteForever`, `emptyTrash`) is never exposed.
- **Sensitive subsystems:**
  - **Maccy Clipboard History:** Separate opt-in toggle `mcp.clipboardEnabled` (default `false`); still excludes concealed/password-manager entries and respects `AppLock`.
  - **`attach_file` local path guard:** Canonicalizes symlinks and blocks sensitive paths (`~/.ssh`, `~/.gnupg`, `~/.aws`, `~/.kube`, `~/.netrc`, `~/.npmrc`, `~/.config/gh`, OS Keychains, system credential paths, and Noteelus's own `appDataDirectory()`). Streams files directly from disk into Noteelus storage without a fixed size cap.

---

## 3. Atomic Tool Catalog, Resources & Prompts

All tools use flat JSON input schemas with MCP tool annotations (`readOnlyHint`, `destructiveHint`, `idempotentHint`, `openWorldHint`):

### Discovery, Context & Notee 1 Inspection (Read-Only)
1. `get_workspace_tree` — Spaces, Containers (colour, `is_encrypted`, `is_locked`), Folders, Notes (metadata, `has_vars`, `has_tables`).
2. `get_active_context` — Active Space, currently open note (`id`, `uuid`, `title`, `path`, `content_hash`, optional content), current ISO week.
3. `search_notes` — Accent/case-insensitive `DeepSearchEngine` search across allowed Spaces (notes & attachment names, snippets, line numbers, preview lines).
4. `read_note` — Full note content, `content_hash`, parsed/evaluated `::var` fields, `Table:` values, Notee 1 diagnostics, and attachments list.
5. `evaluate_note` — Evaluates Notee 1 `::var` fields, 1-hop `::note` links, and `Table:` formulas + syntax diagnostics (for an existing note or raw `markdown` dry-run).

### Atomic Note & Structure Editing (Write — Reversible)
6. `create_note` — Creates a note in target `space`/`container`/`folder` (auto-creating plain container/folder if missing, defaulting to `Inbox` or active Space).
7. `patch_note` — Targeted text search-and-replace (`old_text` -> `new_text`, optional `replace_all`, optional `base_hash`).
8. `append_note` — Appends (or prepends) Notee Markdown to a note (optional `base_hash`).
9. `overwrite_note` — Full replacement (requires `base_hash` from `read_note`).
10. `set_field` — Updates a `::var` field using Noteelus's `noteeFieldValueOf` (preserves quote style & decimal separator, validates type/editability).
11. `append_table_row` — Appends a row to a `Table:` (by name or index) before any footer row using `noteeRowAdded` + `noteeCellWrite`.
12. `update_table_cell` — Updates a single cell `(row_index, column)` in a `Table:` using `noteeCellWrite`.
13. `rename_note` — Renames a note and/or updates `favorite` and `icon`.
14. `move_note` — Moves a note between folders/containers/Spaces (refuses crossing encrypted container boundary outward or into Keychain).
15. `trash_note` — Moves a note to the recoverable Corbeille.
16. `create_folder` — Creates a folder in a Space root or plain/unlocked container.
17. `create_container` — Creates a plain coloured container in a Space.

### UI Navigation
18. `open_note` — Opens a note in Noteelus Desktop (and optionally focuses the window).

### Weekly Agenda (`AgendaRepository`)
19. `get_agenda_week` — Weekly goal, day/weekly/Kanban board tasks, magnets & templates, pinned/day notes, cached Google Calendar events.
20. `add_agenda_task` — Adds a day, weekly, or Kanban board task (with optional due date, priority, linked note).
21. `update_agenda_task` — Updates task completion, board status, title, priority, due date, or linked note.
22. `delete_agenda_task` — Deletes an agenda task.
23. `set_weekly_goal` — Updates a week's focus goal.
24. `place_agenda_magnet` — Places a magnet template on a date (with optional detail & weekly recurrence).
25. `toggle_agenda_magnet` — Marks a magnet instance done/undone, updates detail, or removes it.

### Attachments
26. `list_attachments` — Lists attachments embedded in a note (stored name, original display name, legend, MIME type, size).
27. `read_attachment` — Extracts text from PDF/DOCX/ODT/RTF/HTML/plain text (reusing Noteelus's importers), returns native MCP `image` (resized if large) for images, or metadata for other binaries. Works inside unlocked encrypted containers in memory.
28. `attach_file` — Copies/seals a validated local file via `NoteFiles` and optionally appends its Markdown embed to the note.

### Maccy Clipboard History (Opt-in via `mcp.clipboardEnabled`)
29. `search_clipboard` — Lists/searches local Maccy clipboard history (text, URLs, images, files).
30. `read_clipboard_image` — Returns an `IMAGE` clipboard entry as native MCP `image` content.

### MCP Resources & Prompts
- **Resources:** `noteelus://guide/notee1`, `noteelus://workspace/index`, `noteelus://active-note`, `noteelus://agenda/this-week`.
- **Prompts:** `summarize_active_note`, `weekly_review`, `create_structured_note`.

---

## 4. Settings UI, 1-Click Installer & Activity Feedback

- **`Réglages > Serveur MCP` (`McpSettingsSection.kt`, Desktop only):**
  - **Server card:** Enable toggle + live status pill (`Listening · 127.0.0.1:41731` / `Locked` / `Stopped`), Read-Only vs Read & Write segmented control, Space allowlist chips, Maccy clipboard opt-in toggle, Write toast toggle.
  - **AI Clients card:** Auto-detection & 1-click Install / Update / Remove for **Claude Desktop**, **Cursor**, **Claude Code**, and **Antigravity** (atomic JSON merge preserving all other MCP servers, using `Noteelus --mcp` stdio so silent tray wake-up and port/token discovery work automatically), plus **Copy HTTP Config**, **Copy Stdio Config**, and **Regenerate Token**.
  - **Recent Activity card:** Ring buffer of the last 30 MCP calls (tool, target note, Read/Write/Error badge, timestamp, 1-click Open Note) + Clear log.
- **Unobtrusive Write Toast (`DesktopMcpToastWindow`):** Non-focus-stealing bottom-right pill when an AI client writes to a note (with 1-click Open Note button, auto-dismiss after 4s, toggleable in Settings).
