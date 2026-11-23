# Spaces above containers & multi-account Google Drive sync

**Status: implemented and verified on 18 Nov 2026 (`SP1`–`SP6`, Room schema `v11`, subtle DA previews in `docs/design/spaces/`).**  
Owner's initial words: *"En hiérarchie, au dessus des conteneur on pourrait avoir des space qui peuvent elle même être synchronisée sur un autre compte drive, on naviguerait entre les space à la manière de Arc Browser."*

---

## 1. Hierarchy & Data Model

- **Four levels at most:** `Space > Conteneur > Dossier > Note`.
  - A **Space** holds **containers** and **root folders** (folders directly in the Space without a container), preserving today's `NotesTree` shape per Space.
  - A **Conteneur** holds **folders** and **notes directly** (`ContainerEntity.spaceId`, non-null).
  - A **Dossier** holds **notes** only (`FolderEntity.spaceId`, non-null when at the Space root; `containerId != null` when inside a container, mirroring how `NoteEntity` already keeps either `folderId` or `containerId`).
  - A **Note** stays unchanged inside a folder or directly inside a container (`NoteEntity` gains no `spaceId` column; its Space is inherited from its folder or container so moving a folder or container across Spaces moves zero note rows).
- **Zero-wipe forward migration (`v10 -> v11`):**
  - Per the v10+ data-preservation rule (`AGENTS.md`), `buildNoteeDatabase` defines an explicit `MIGRATION_10_11` (never `fallbackToDestructiveMigrationFrom` for v10+).
  - On upgrade from v10, `MIGRATION_10_11` creates the `space` and multi-account sync tables, inserts **Space 1** (`Personnel` in French / `Personal` in English, fixed demo UUID or stable generated UUID, `accentColor = null` i.e. *Par défaut*, `driveAccountEmail = null` i.e. inherits main Drive account), and assigns all existing `container` rows and root `folder` rows (`containerId IS NULL`) to Space 1.
  - Fresh installs with `DemoContent` organize the 3 existing demo containers (`Maison`, `Voyages`, `Travail`) and root folder (`Démarrer ici`) inside Space 1 (or demo Spaces if added later, keeping deterministic UUIDs).

---

## 2. Visual Identity (`Couleur + Numéro`) & Dynamic Theme Accent

- **Iconography (subtle Noteelus DA):** Each Space is identified visually by **a crisp `5.5.dp` dot in its colour followed by its 1-based Inter rank numeral (`1`, `2`, `3`, … matching its order and keyboard shortcut)** — active pills use a soft `RoundedCornerShape(6.dp)` `Notee.colors.menuLit` fill with `0.5.dp` hairline dividers and no chunky square badges or resting button boxes — plus its **Name** in the Explorer header. No separate vector icon picker or emoji clutter.
- **Colour & Dynamic App Accent:**
  - A Space chooses either **Par défaut** (`null`, inheriting `Réglages > Apparence > Couleur d'accent`) or one of the 5 `AccentColor` values (`Coral`, `Blue`, `Green`, `Violet`, `Gold`).
  - **Dynamic Theme Override:** While a Space is active, if it has an explicit `AccentColor`, that colour overrides `NoteeTheme`'s `accent` across the entire UI (lit action icons, active buttons, links/highlights where accent applies, active pill, tab underline, etc.) so switching between Spaces feels unmistakable like Arc profiles/themes. If set to *Par défaut*, `NoteeTheme` uses the global accent from `UserPreferences`.
  - **Exports unchanged:** Image (JPG) and PDF exports continue rendering in the fixed Light theme with Coral accent regardless of active Space.

---

## 3. Arc Browser Navigation (Desktop & Mobile)

### 3.1 Open Explorer (`DesktopActionBar` 300 dp panel & Mobile `ModalDrawer`)
- **Top Space Header (above the search/sort row or immediately below the `Noteelus` bar header):**
  - Shows the Space's **coloured number badge** (`[2]`), its **name** (`Travail`, bold `NoteeStyle`), an optional subtle **Drive account subtitle/chip** (`pro@atelier.fr`) when bound to a secondary Google account (omitted when inheriting the main account), and a **`···` menu** (`NoteeMenu`):
    - `Renommer`
    - `Couleur` (swatches: *Par défaut* + the 5 `AccentColor` dots)
    - `Compte Google Drive…` (inherits main account, pick another connected account, or connect a new Google account)
    - `Télécharger (.zip)` (exports this Space)
    - `Supprimer l'espace` (destructive; disabled or prevented when it is the last Space on the main account unless deleting a secondary account's Space, always asks confirmation with note count)
- **Horizontal Pager (`HorizontalPager`) between Spaces:**
  - The Explorer tree area (`BonsaiContent`) pages smoothly horizontally between Spaces:
    - **Desktop:** Two-finger horizontal trackpad gesture / horizontal scroll over the tree (when not consumed by a child) + keyboard shortcuts (`Ctrl+1..9` on macOS, `Alt+1..9` on Windows/Linux, and `Ctrl+Alt+←` / `Ctrl+Alt+→`).
    - **Mobile:** Horizontal swipe inside the `ModalDrawer` tree area switches adjacent Spaces cleanly without fighting `ModalDrawer` close when a neighbouring Space exists in the swipe direction; at the leftmost Space (Space 1), swiping right closes the drawer normally.
- **Bottom Arc Pill Strip (`1 2 3 +`):**
  - Pinned cleanly at the foot of the Explorer panel (below the `BonsaiContent` card border):
    - Displays compact rounded pills for every Space (`1`, `2`, `3`, …) in order, plus a `+` button (`« Nouvel espace »`) at the end.
    - Active Space pill uses a solid `Notee.colors.accent` fill with `Notee.colors.onAccent` bold numeral; inactive Space pills use a subtle tint/border in their own Space colour (`Notee.colors.controlRestBg` + coloured number/border) and highlight on hover.
    - **Reorder by drag-and-drop:** Dragging a pill horizontally reorders Spaces (re-numbering `1..N` dynamically and syncing `position`).
    - **Drop target:** Dragging any note, folder, or container row from the Explorer over a Space pill highlights that pill and drops/moves the item into that Space (auto-switching or showing a snackbar confirmation).
    - **Right-click / long-press** on any pill opens that Space's `NoteeMenu` directly.
  - **Single-Space state (`spaces.size == 1`):** The bottom strip shows `[1] [+]` inside the open Explorer so the user immediately discovers how to add a Space without hiding the feature behind menus.

### 3.2 Collapsed `DesktopActionBar` Rail
- **Multiple Spaces (`spaces.size >= 2`):** A compact `30.dp` rounded pill showing the active Space's **number & colour** (`ActionBarButtonSize`) sits directly above the `Fichiers` card at the bottom of the collapsed rail.
  - Clicking it opens a sleek `NoteeMenu` Space switcher listing every Space (`[1] Personnel`, `[2] Travail · pro@atelier.fr`, `[3] Veille`, divider, `+ Nouvel espace`) with a checkmark on the active one.
- **Single Space (`spaces.size == 1`):** The Space pill is **hidden** from the collapsed `DesktopActionBar` rail so single-Space users keep the exact uncluttered rail they have today.

### 3.3 Mobile Touch Targets & Drawer Placement
- Bottom Arc pills and `+` button have at least `44.dp` touch target height/width on mobile (`!platformIsDesktop()`), respecting `clearOfTheBottomEdge` above the system navigation strip and folding cleanly alongside `adaptToSoftKeyboard` when the search keyboard rises.

### 3.4 Per-Space Active Note & Navigation History
- **Arc-faithful memory:** Each Space remembers its own last active note (`lastOpenNoteId` in local DB / state) and its own `◀ ▶` navigation history stack (`NoteHistory`).
- Switching from Space 1 to Space 2 immediately opens Space 2's last consulted note in the right pane (or the empty/welcome view if Space 2 has no open note yet) and updates the tab row (`NoteeTabRow`) to the siblings of that note's folder/container inside Space 2.

---

## 4. Unified In-App Experience (Search, Favourites, Moves, Trash, Files & Links)

Even when Spaces are synced to different Google Drive accounts, **the app knows every connected account and Space on this device**, so the user works naturally across all Spaces without artificial barriers:

### 4.1 Search & Favourites Across All Spaces
- Both the **Explorer search bar** (`searchQuery.isNotEmpty()`) and the **Favourites filter** (`favouritesOnly == true`) search/filter across **all Spaces on the device** simultaneously, clearly distinguishing *what* matched and *where* it lives:
  - **Active Space first:** Matches in the current Space appear at the top of the tree as usual (auto-expanded).
  - **Other Spaces grouped underneath:** Each other Space that has matches appears under a crisp **Space section header** showing its **coloured number badge + Space name** (plus the secondary Drive email in muted text if bound to another Drive account), followed by its matching containers/folders/notes.
  - **Bottom pill match indicators:** Every Space pill in the bottom strip that contains search/favourite matches displays a small lit indicator dot (`5.dp`) in its top-right corner.
  - Clicking a note belonging to another Space switches seamlessly to that Space and opens the note (clearing or keeping the search per existing Explorer behaviour).

### 4.2 Moving & Copying Across Spaces (Same or Different Drive)
- **Context menu & Drag-and-drop:**
  - Notes, folders, and containers gain `Déplacer vers l'espace…` and `Copier vers l'espace…` sub-menus in `ExplorerMenus` (listing all other Spaces with their `[N]` coloured badge + name + optional Drive email), in addition to dropping rows onto a Space pill in the bottom strip.
  - When moving a **folder** or **note** into another Space, it lands at the Space root (or inside a target container if moved via picker). Moving a **container** updates `ContainerEntity.spaceId` (and keeps its colour, encryption, folders, and notes intact).
- **Cross-Drive transfer handling:**
  - If the source and target Spaces belong to **different Google Drive accounts**:
    - **Attachments:** Every attachment referenced by the moved/copied note(s) is automatically queued for upload to the target Space's `Noteelus/Attachments/` Drive folder (via its `DocumentFileEntity` / local file). On a **move**, the source Drive's clean-up pass removes unreferenced files on the source Drive just as it already does when notes are deleted.
    - **`::note[...]` links warning:** Before executing a cross-Drive move/copy of notes containing `::note[...]` links to notes that stay on the source account (or vice versa), a lightweight non-blocking confirmation warns: *« Des liens ::note pointent vers un autre compte Google Drive et ne fonctionneront pas sur un appareil où ce compte n'est pas connecté. »* (Move anyway / Cancel).
    - **Encrypted containers:** An encrypted container moved/copied across Drives keeps its local ciphered blobs and `ContainerKeyEntity`; its sealed pieces upload to the destination Drive while `SealedDrivePass` cleans up the source Drive on a move.

### 4.3 Unified Trash (`Corbeille`), Files Gallery (`Fichiers`), and `::note` Links
- **Corbeille (`TrashDao`):** Shows deleted items from all Spaces, displaying a compact Space badge (`[2] Travail`) on each row. `Restaurer` restores the item (recreating its Space/Container/Folder if needed) and syncs the restoration back to that Space's Drive; `Vider la corbeille` / permanent delete removes items on their respective Drive.
- **Fichiers (`NoteFilesLibrary`):** Lists attachments across all live Spaces (excluding locked encrypted containers, as today), tagging each note reference with a subtle Space badge when not in the active Space.
- **`::note[...]` Links:** `Lier une note` and `$alias.field` formulas resolve across all live Spaces on the device (and show the target Space badge in the link picker). If a linked note lives on another Drive account that is not signed in on a second device, the link safely shows its missing/broken state without crashing.

---

## 5. Multi-Account Google Drive Sync

### 5.1 Account Mapping Rules
- **Inherited main account (default):** Every Space created without a custom account inherits the **main Google Drive account** configured in `Réglages > Google Drive` (`SpaceEntity.driveAccountEmail = null`). There is no "local-only" Space mode when a main Drive account is connected.
- **Optional secondary accounts:** A Space can be linked to another Google account (`SpaceEntity.driveAccountEmail = "pro@atelier.fr"`). Multiple Spaces may share the same secondary account (e.g., Space 2 `Travail` and Space 3 `Archives Pro` both on `pro@atelier.fr`).
- **Signed-out main account:** If the user is signed out of the main Drive account, inherited Spaces stay local until a main account signs in; secondary Spaces bound to a connected secondary account still sync independently.

### 5.2 Drive Folder Layout (`Noteelus/<Space>/...`)
- Inside **each** Google Drive account's `Noteelus/` root folder (`DRIVE_ROOT_NAME`):
  - **`Noteelus/Attachments/`** stays shared at the root of that Drive account's `Noteelus/` folder (unchanged attachment deduplication within an account).
  - Each Space synced to that account is a **real Drive folder directly under `Noteelus/`**:
    `Noteelus/<Nom du Space>/` with `appProperties`:
    - `uuid`: `SpaceEntity.uuid`
    - `kind`: `"space"`
    - `color`: `AccentColor.name` or `"Default"`
    - `position`: `"0"`, `"1"`, …
    - `deleted` / `gone`: same tombstone semantics as folders/containers (`FOLDER_DELETED` / `FOLDER_GONE`)
  - Inside `Noteelus/<Nom du Space>/`:
    - Containers (`kind` / `color` as today) sit inside the Space folder: `Noteelus/<Space>/<Conteneur>/<Dossier>/<Note>.md` (or direct notes `Noteelus/<Space>/<Conteneur>/<Note>.md`).
    - Root folders (not in a container) sit inside the Space folder: `Noteelus/<Space>/<Dossier>/<Note>.md`.
- **Automatic v10 Drive root migration:**
  - When a synced v11 client runs its first Drive sync against a Drive `Noteelus/` folder that contains legacy v10 top-level containers or folders directly under `Noteelus/` (without a Space parent), it creates/matches the default Space folder (`Personnel` / `Personal`) under `Noteelus/` and **reparents** (`files.update(addParents = spaceFolderId, removeParents = noteelusRootId)`) those existing Drive container/folder IDs into it in-place without re-uploading or duplicating files!
  - Existing `Attachments/` (migrated in-place from legacy `Pièces jointes/`) stays directly under `Noteelus/`.

### 5.3 Cross-Device Discovery (Zero Trace Between Accounts)
- **Strict privacy between accounts:** Account A's Drive never stores emails, UUIDs, or names of Account B's Spaces.
- When the user opens Noteelus on a **second device** (e.g., Pixel phone) and connects a secondary Google account (either via `+` -> `Nouvel espace sur un autre compte Drive` or via `Réglages > Google Drive > Ajouter un compte secondaire`):
  - `DriveSyncEngine` lists `Noteelus/` on that Drive account, discovers every Space folder (`appProperties["kind"] == "space"`), and mounts them locally in `SpaceEntity` (preserving name, colour, UUID, and ordering after existing Spaces) with all their containers, folders, notes, and attachments.
  - If that Drive account has an empty/legacy `Noteelus/` without Space folders yet, a default Space named after the account or chosen by the user in the creation dialog is created there.

### 5.4 Disconnecting a Secondary Account
- Triggered from `Réglages > Google Drive` (next to that secondary account) or from the Space settings when it is the last Space on that account:
- Opens a confirmation dialog with two explicit options:
  1. **Retirer de cet appareil (Recommandé / par défaut):** Signs out/revokes that secondary account on this device and removes its Spaces, containers, folders, notes, and local sync rows from the local database (**and cleans orphaned attachment files**), leaving **all files intact on that Google Drive** so another device keeps them safely.
  2. **Supprimer aussi sur ce Google Drive (action destructive):** Unchecked checkbox / explicit secondary destructive step (requiring confirmation) that deletes/trashes the `Noteelus/` Space folders and `Attachments/` on that Google Drive account *before* removing them locally and signing out.

### 5.5 Auth, Keychain & Multi-Account Sync Orchestration
- **Keychain / Token storage (`DriveAuth` -> `MultiDriveAuth`):**
  - **Desktop (`DesktopDriveAuth`):** Stores one key per account in `DRIVE_KEYCHAIN_SERVICE` (keeping backward compatibility for the existing `"google"` key as the primary account, plus `"google:<email>"` or an index manifest for secondary accounts) and accepts `login_hint=<email>` / Google account chooser in the OAuth browser flow so adding a second Google account lets the user pick a different account smoothly.
  - **Android (`AndroidDriveAuth`):** Stores `primaryEmail` + `Set<String>` of secondary emails in `drive_account` SharedPreferences, refreshing tokens per `Account(email, "com.google")` via `Identity.getAuthorizationClient`.
- **Sync Engine Scoping (`accountKey`):**
  - `DriveStateEntity`, `NoteSyncEntity`, `FolderSyncEntity`, `ContainerSyncEntity`, `DriveConflictEntity`, `SealedSyncEntity`, `SealedConflictEntity`, `DriveDeleteForGoodEntity`, and new `SpaceSyncEntity` carry `accountKey` (`""` or primary email vs `"pro@atelier.fr"`), so each connected account has an independent `DriveSyncService` instance (syncing on launch, 5 s after edits touching its Spaces, every 5 min, and when quitting).
  - **Exit Sync Veil (`DriveExitSyncDialog`):** Waits for **all** active `DriveSyncService` instances (`flush()`) before quitting.
  - **Drive Warning Icon (`DriveWarning`):** Aggregates `MustReconnect`, `Error`, and `conflicts` across all connected accounts, displaying which account/Space needs attention when clicked.
  - **`Réglages > Google Drive`:** Shows the **Compte principal** card (with quota bar and `Se déconnecter`) followed by a **Comptes secondaires** list (each with its email, list of linked Space badges, sync status, quota bar, `Ouvrir le dossier Drive`, and `Déconnecter…`), plus `+ Ajouter un compte Google Drive`.

---

## 6. Backups & ZIP Export / Import

- **Global Device Coverage:**
  - Both **automatic daily backups** (`AutoBackup`, `Noteelus-auto-YYYY-MM-DD.zip`) and **manual `Tout exporter (.zip)`** export **all Spaces present on this device** (main Drive + all secondary Drive accounts).
  - When 1 Space (or 0 legacy Spaces) is present, exports keep flat `<Conteneur ou Dossier>/<Note>.md` paths for full backward compatibility.
  - When 2+ Spaces are present, the archive writes `<Nom du Space>/<Conteneur>/<Dossier>/<Note>.md` (alongside locked `<Nom du Space>/<Conteneur> (chiffré)/` exports) plus a root `.noteelus-spaces.json` manifest (`kind = "noteelus-spaces"`) recording each Space's UUID, name, accent colour, position, and plain container colours/names.
- **Per-Space Export (`Télécharger (.zip)`):** Available from the active Space's `···` menu to export just that single Space.
- **ZIP Import:** Importing a ZIP with Space markers creates/restores the Spaces (or imports into the active Space when importing a legacy container/folder-only ZIP or `.md`/`.txt` files).

---

## 7. Visual Previews (Light & Dark)

Rendered with Noteelus's real `NoteeTheme`, typography (`Inter`), card borders, shadows, and icon packs in both Light and Dark (`Graphite`) themes at Retina density (`2f`):

- **Desktop open Explorer + Dynamic Space Accent (`AccentColor.Blue` for Space 2 — Travail):**
  - `docs/design/spaces/1-desktop-explorer-light.png`
  - `docs/design/spaces/1-desktop-explorer-dark.png`
- **Collapsed Desktop Rail (`[2]` badge + Space Switcher menu) & Initial Single-Space state (`[1] [+]` without collapsed rail clutter):**
  - `docs/design/spaces/2-collapsed-and-single-light.png`
  - `docs/design/spaces/2-collapsed-and-single-dark.png`
- **Unified Multi-Space Search (`"budget"` matching across Space 2, Space 1, and Space 3 with visual distinction & bottom pill dots):**
  - `docs/design/spaces/3-multi-space-search-light.png`
  - `docs/design/spaces/3-multi-space-search-dark.png`
- **Mobile Drawer (`360×780 dp` with touch-sized `44.dp` bottom Arc pill strip):**
  - `docs/design/spaces/4-mobile-drawer-light.png`
  - `docs/design/spaces/4-mobile-drawer-dark.png`

---

## 8. Implementation Lots

| Lot | Scope | Target Area | Risk / Checks |
|---|---|---|---|
| **SP1** | **Data & Room Migration (`v10 → v11`):** `SpaceEntity`, `SpaceDao`, `MIGRATION_10_11` in `buildNoteeDatabase` preserving all notes/containers/folders, per-Space `NotesTree`, cross-Space search/favourites models, per-Space remembered open note + `◀ ▶` history. | `data/local/`, `data/repository/` | High (DB migration, 3 runs + `NoteeDatabaseUpgradeTest`, 10+ mutations, 3-target compile) |
| **SP2** | **Arc Explorer UI, Dynamic Accent & Navigation (Desktop + Mobile):** Space header + `···` menu, `HorizontalPager` (trackpad/swipe), bottom `1 2 3 +` pill strip (drag reorder, drop target), collapsed Desktop rail badge (hidden when 1 Space) + switcher menu, `Ctrl+1..9` / `Alt+1..9` & `Ctrl+Alt+←/→`, dynamic `NoteeTheme` accent override, dialogs (`Nouvel espace`, `Renommer`). | `ui/screens/noteeMainScreen/`, `ui/components/items/actionBar/`, `ui/theme/` | Medium (UI + navigation tests in light/dark + phone width) |
| **SP3** | **Unified Cross-Space Operations:** Visual Space group headers + bottom pill match dots for search & favourites, `Déplacer / Copier vers l'espace…` + drag onto Space pills, Space badges in `Corbeille`, `Fichiers` (`NoteFilesLibrary`), and `::note` link picker. | `ui/components/fileTree/`, `ui/screens/trash/`, `ui/components/items/noteFilesGallery/` | Medium-High (note moves/copies, link resolution) |
| **SP4** | **Multi-Account Drive Auth:** Multi-account `DriveAuth` registry on Desktop (`DesktopDriveAuth`, keyed keychain items, browser account chooser), Android (`AndroidDriveAuth`, multi-account `SharedPreferences` + Play Services), and Windows/iOS key stores; secondary account disconnect dialog (keep on Drive vs delete on Drive). | `data/drive/`, `desktopMain/`, `androidMain/`, `iosMain/` | High (OAuth & key stores, fake-auth & turn tests) |
| **SP5** | **Multi-Account Drive Sync Engine & Cross-Drive Transfers:** `SpaceSyncEntity`, `accountKey` scoping across sync tables (`MIGRATION_10_11` / sync migration), `Noteelus/<Space>/...` layout, automatic v10 Drive root migration (`addParents`/`removeParents`), zero-trace Space discovery on second device, per-account `DriveSyncService`, cross-Drive attachment transfer & `::note` warning, aggregated `DriveWarning` & exit-sync veil, `Réglages > Google Drive` multi-account UI & quota bars. | `data/drive/`, `ui/screens/settings/` | High (multi-device & multi-account sync tests against fake Drive) |
| **SP6** | **Global Backups & ZIP Export / Import:** `<Space>/` root folders + metadata markers across all device Spaces in `AutoBackup` and `Tout exporter (.zip)`, per-Space export, and Space-aware ZIP import. | `data/services/`, `data/importing/` | Medium (round-trip zip export/import & backup tests) |
