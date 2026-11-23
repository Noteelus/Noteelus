# Google Drive AI Agent Entry Point (`AGENTS.md`, `INBOX.md`, `INDEX.md`)

**Status: designed and implemented on 23 Nov 2026.**  
Goal: make every synced Google Drive `Noteelus/` root folder a self-documented, conflict-safe entry point for any AI agent connected via a Google Drive MCP server (or Drive connector), without changing Noteelus's non-sensitive `drive.file` OAuth scope and without requiring a Room database migration.

---

## 1. Why an Inbox File Under `drive.file`

Noteelus uses Google Drive's non-sensitive scope `https://www.googleapis.com/auth/drive.file` (published in production without restricted-scope CASA verification) and tracks synced items through private `appProperties`.

Under `drive.file`:
- **New files created on Drive by another OAuth client** (such as a Google Drive MCP server) are **invisible** to Noteelus's `files.list` calls, even inside the `Noteelus/` folder.
- **Edits made by another OAuth client to files that Noteelus created** remain **fully visible** to Noteelus (new `headRevisionId`, `md5Checksum`, and `modifiedTime`).

Therefore, Noteelus pre-creates and maintains three root files inside every connected Google Drive account's `Noteelus/` folder:
1. **`AGENTS.md`** (`noteelus = "agent-guide"`) — Stable English instruction manual for AI agents (Drive workflow rules, `INBOX.md` protocol, forbidden zones, and complete Notee 1 syntax reference).
2. **`INBOX.md`** (`noteelus = "agent-inbox"`) — Noteelus-owned entry point where an AI writes one or more notes to create (or optional `uuid:` update requests). On sync, Noteelus ingests the entries, uploads the real synced `.md` files (with `appProperties` and UUIDs), and resets `INBOX.md` with a short template and rolling import log.
3. **`INDEX.md`** (`noteelus = "agent-index"`) — Deterministic live map of the account's Spaces, Containers (colour + explicit `[encrypted — do not modify]` marker without leaking contents), Folders, and active plain Notes (title, Drive path, Noteelus `uuid`, Drive `fileId`, and declared `::var` / `Table:` schema names without values).

---

## 2. Zero Idle Overhead & Multi-Device / Multi-Account Invariants

- **Automatic on all Drive accounts:** Every connected Google Drive account (primary and secondary Spaces accounts) receives its own strictly account-scoped `AGENTS.md`, `INBOX.md`, and `INDEX.md`. No cross-account leakage occurs.
- **Zero Room schema migration:** State is tracked exclusively via Drive `appProperties` and `md5Checksum` (already returned in `DriveClient`'s single `listItems()` call):
  - `AGENTS.md` stores `docVersion`. When it matches `DRIVE_AGENT_DOC_VERSION_CURRENT`, sync performs **0 downloads and 0 writes**. On a doc version bump, Noteelus downloads `AGENTS.md`, preserves everything inside `<!-- noteelus:user-instructions --> ... <!-- /noteelus:user-instructions -->`, and updates the managed documentation above it.
  - `INBOX.md` stores `contentMd5` of the template written at the last reset. When `remote.md5Checksum == appProperties["contentMd5"]`, sync performs **0 downloads and 0 writes**.
  - `INDEX.md` is generated deterministically (alphabetical by `(name.lowercase(), uuid)`, no volatile timestamps) and stores `contentMd5`. When unchanged, sync performs **0 writes**. Devices with pending encrypted-border crossings (`crossingsWait` or `keptOutOfDrive`) skip rewriting `INDEX.md` so multi-device views never ping-pong.
- **Encrypted container isolation:** Encrypted containers appear in `INDEX.md` only by their already-visible Drive folder name and colour with `[encrypted — do not modify]`. Zero encrypted folder names, note titles, UUIDs, variable names, or table names ever appear in `INDEX.md` or `INBOX.md`. Targeting an encrypted container in `INBOX.md` is refused and safely rerouted to `Inbox` with a warning in the import receipt.

---

## 3. `INBOX.md` Format, Routing & Conflict Semantics

### Canonical Multi-Note Format
```markdown
=== NEW NOTE ===
title: Weekly Plan
space: Work
container: Projects
container_color: Blue
folder: Alpha
=== CONTENT ===
# Weekly Plan

Any Notee 1 Markdown, including --- dividers, code fences, tables, ::var, and :::details.
=== END NOTE ===
```

- **Tolerant parser:** Works whether the AI replaces the entire `INBOX.md` file or appends below `<!-- noteelus:write-below -->`. Also accepts a single note with standard YAML frontmatter (`--- ... ---`) or raw Markdown (inferring the title from the first `# Heading`, falling back to `Untitled note`).
- **Routing rules (create without `uuid:`):**
  - `space` (optional): matched case-insensitively among live Spaces of this Drive account; falls back to the account's default live Space if omitted or unknown (never auto-creates a new Space).
  - `container` (optional): matched case-insensitively inside the target Space; auto-created as a plain container (`container_color`, default `Grey`) if absent. If it matches an encrypted container, creation inside it is refused and rerouted to `Inbox` with a warning.
  - `folder` (optional): matched case-insensitively inside the target container (or at Space root when no container is specified); auto-created if absent.
  - When neither `container` nor `folder` is given: routed to the root folder `Inbox` in the target Space (created on demand).
  - When `container` is given without `folder`: created directly inside the container.
  - Duplicate title in the same target place: never overwrites; appends ` (2)`, ` (3)`, etc.
  - Idempotency: new note UUIDs are derived deterministically from `(inboxFileId, inboxRevision, entryIndex)` so mid-sync network cuts or concurrent multi-device syncs never duplicate a note.
- **Updates (`uuid:` in `INBOX.md` or direct `.md` edit on Drive):**
  - An entry in `INBOX.md` with `uuid: <existing-uuid>` targets an existing plain note belonging to that Drive account. If the note diverged locally since its last sync (or already has a conflict, or the user typed in the open editor concurrently), the update is routed into Noteelus's existing `DriveConflict` system (`MostRecent` / `ThisDevice` / `MergeByHand`).
  - Direct edits by an AI to an existing synced `.md` file on Drive continue syncing through `DriveSyncEngine`. Notes now record `contentMd5` in `appProperties` alongside `editedAt`; when Drive's `md5Checksum` differs from `appProperties["contentMd5"]`, `DriveFile.editedAt` uses `max(appEditedAt, modifiedTime)` so external AI edits receive accurate timestamps without breaking offline multi-device conflict ordering.
- **Race safety before reset:** `INBOX.md` is reset only after checking `!drive.changedSinceTheListing(inboxFile)`, keeping the latest 10 import receipts (timestamp, status, title, destination, `uuid`, `drive_id`, warnings).
- **Silent in-app UX:** Imported notes appear silently in the Explorer just like notes synced from another device; only conflicts surface through the existing Drive warning indicator.
