# Noteelus: what is done, what is left

Last updated: 10 November 2026. This file is the one place that says where the app stands. Update it at the end of every batch of work, in the same commit as the merge.

- **One branch:** everything lives on `main`. A task may use a temporary branch or worktree; it is merged into `main` and deleted when the task ends.
- **Language spec:** `docs/notee1/notee-syntax-v1.md`. The reports of each language milestone are next to it.
- **Audit of the app as it was:** `docs/AUDIT-2026-11.md`.

## Done

- **Toolchain:** Kotlin 2.4.21, Compose Multiplatform 1.12.2, Gradle 9.7.0; desktop, Android and iOS build.
- **Notes and explorer:** folders, manual order, Nom | Date sort, favourites and their filter, search, Corbeille with restore and automatic emptying, undo and redo per note, find and replace.
- **Note actions:** download a note or a folder, export everything as a zip, import `.md` and `.txt`, share the text.
- **Toolbar:** bold, italic, underline, strike, colours, highlight, clear formatting, headings, quote, checkbox, code, link, graph, section, table, field.
- **Réglages:** language, theme (light, dark, system), accent colour, font and line spacing, typewriter mode, remembered explorer, automatic daily backup, About.
- **Notee 1 language, M1 to M8:** blocks and inline marks, fields (a switch for yes/no, a drop-down list for a choice), tables with formulas and totals, values in the text (`$name`, `${formula}`), line, bar and pie graphs, attachments and galleries, callouts and sections, api boxes with keys kept in the device's keychain.
- **Tests:** 1,411 desktop tests.

## In progress

Two batches were launched on 10 November. Tick each line when it is merged into `main`.

**Batch 1**
- [ ] The rendered pane adapts to the width it has (titles, fields, tables, graphs).
- [ ] Readable labels in the "Keys of this device" dialog.
- [ ] The Média button writes the attachment into the note.
- [ ] Copier, Couper and Coller in the explorer.
- [ ] Design to approve: the editable rendered pane, in `docs/design/pane-editable.md`.
- [ ] Design to approve: links between notes (`::note`), in `docs/design/note-link.md`.

**Batch 2**
- [ ] Export a note as an image and as a PDF.
- [ ] Audio playback, and a tap on a file chip opens the file.
- [ ] The answers of the api boxes are kept across restarts.
- [ ] Root cause of the two tests that fail under load (see Known problems).

## To do next

| Batch | Content | Waiting on the owner |
|---|---|---|
| 3–4 | Editable rendered pane: type text, add table rows and columns, fill and copy cells. Links between notes (`::note`, then `$annuel.epargne`). | approval of the two designs |
| 5–6 | Google Drive sync, optional, on the user's own Drive, in a visible « Noteelus » folder of `.md` files. The Drive section of Réglages. | sign-in tests on his account, a release signing key, the iOS team id |
| 7 | Installers: a `.pkg` for the Mac, an installer for Windows, a release script. | Apple Developer account, Windows certificate |
| 8 | A pass on real devices, and the small findings below. | his yes before any install on his Pixel 6a |

## Never checked on a device

- The language milestones M4 to M8 on a phone or an iPhone: they only compile there.
- The key stores of Android and iOS, and the Mac keychain, against a real keychain.
- An api box against a real server (the tests use a fake one).
- The automatic backup on Android (MediaStore) and on iOS (the Files folder), and the move of the iOS database.
- The dark system bars on Android and iOS.
- Esc in a real Mac window, for the find bar and the explorer search.

## Known problems

- **Two tests fail now and then when the whole suite runs, and pass alone:** `DrawerFocusTest.theSearchBarOfTheDrawerLetsTheFocusGoWhenTheDrawerCloses` and `ExplorerSortTest.aClickOnAnotherFolderOpensItsFirstNoteInTheSortShown`. Batch 2 looks for the cause.
- **Api answers are lost at each restart** until batch 2 is merged.
- **A link to another note shows an error chip** (`$annuel` is unknown) until `::note` is built.

## Small findings, to fix in one sweep

- The link an attachment falls back to is drawn in the light theme's colour in the dark theme (`CompositionAttachments.kt` calls `noteeStyledText` without the pane's colours).
- The Code button, with the cursor just before `` `a` `` at the start of a line, writes three backticks.
- A click on the Mac title bar's pin can nudge the window, and a double click on it zooms the window.
- A key is bound to a host, not to a host and a port.
- Refreshing an api on a schedule (`{every=1h}`) is in the spec for later and not built.

## How the work is organised

- **Batches.** The work goes in batches of one workflow each, under 10 agents: features built in their own worktrees, an independent check of each, then one agent that merges into `main`, runs the whole suite and deletes the branches. Two batches may build at the same time, but only one merges at a time.
- **Who builds what.**
  - Gemini (through the Antigravity CLI) writes the pure-Kotlin parts, the UI and the tests, from a precise brief. The runner is `tools/gemini/run.sh`, with its rules in `tools/gemini/common.md` and the briefs in `tools/gemini/briefs/`.
  - Claude Sonnet briefs Gemini, reads its diff, runs the tests and commits.
  - Claude Opus writes what can lose a note, what depends on focus, keyboard or timing, platform code, the parser and the spec, and does every check.
- **Checks scale with the risk.** Low-risk UI gets one test run and 5 mutations. Anything that writes into a note or the database gets three runs, 10 mutations and a build of the three targets.
- **Tests.** `./gradlew :composeApp:desktopTest` runs the whole suite in about 5 minutes; one class takes about 30 seconds with `--tests "<Class>"`.
- **The Mac app's data** is in `~/Library/Application Support/Noteelus/`. Its `database.notee1-v2` folder is a leftover copy and can be deleted.

## Usage budget

The owner's rule (10 November): the project is finished within one week of Claude usage, the week that resets on 17 November at 13:00 (Paris). Read the weekly percentage at the start and the end of every batch and write it here.

- **Target:** about 10 % of the week per batch for the 8 batches, and 12 % kept in reserve for fixes.
- **If a batch costs more than its share:** the next one gives more to Gemini (its quota is separate), uses Sonnet for dispatch and for low-risk checks, and has fewer agents.
- **Never launch a batch** when the 5-hour window is above 85 %: a limit that cuts agents in mid-work wastes what they did.

| When | Weekly, all models | Note |
|---|---|---|
| 10 Nov, 22:15, batches 1 and 2 just launched | 8 % | includes the merge of the two branches |

## Choices made without asking the owner

Change any of them by saying so.

- A copied note is titled « <titre> (copie) ».
- Copier and Couper in the explorer are remembered by the app only, not by the system clipboard, and a cut item is drawn faded.
- A choice field is a drop-down list. The chips of the Notee 1 branch were removed in the merge of 10 November.
