# Noteelus: what is done, what is left

Last updated: 11 November 2026, early morning. This file is the one place that says where the app stands. Update it at the end of every batch of work, in the same commit as the merge.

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
- **Batch 1, merged on 10 November (e5835f7):**
  - The rendered pane fits a narrow window: a long title shrinks until it fits on two lines, and a field stacks its name over its input below 360 dp.
  - The labels of the "Keys of this device" dialog are readable in both themes.
  - The Média button writes the saved files into the note as attachments, pictures chosen together as a gallery, in one undo step.
  - Copier, Couper and Coller in the explorer copy and move notes and folders.
  - Two designs: `docs/design/pane-editable.md` and `docs/design/note-link.md`.
- **Batch 2, merged on 10 November (2f8dd03):**
  - A note exports as an image (JPG) and as a PDF of A4 pages, the whole note in the light theme. A page never ends inside a table row or through a line of body text.
  - A tap on a file chip opens the file in the system's application. The audio player plays, pauses and shows the position; one sound at a time, stopped when the note is left.
  - The last good answer of each api box is kept across restarts, in a file per note on this device.
  - The two tests that failed under load are fixed: both clicked one frame too early. The app had no race.
- **Every button of the action bar is built.** In the toolbar, only the paperclip (« Fichier joint ») still says "coming soon".
- **Tests:** 1,478 desktop tests.

## In progress

Started on 11 November, both building at the same time:

- **Batch 3:** editable pane lots 6a, 6b, 6c and the text map of 6e (no UI yet); the installers (see « Installers » below).
- **Batch 4:** a PDF with real text, and Google Drive sync part 1.

## To do next

The order puts first what needs the owner's hands, so that his part is never what the week waits for.

| Batch | Content | What the owner does |
|---|---|---|
| 3 | A first Windows installer and a first Mac installer, unsigned, with a release script. Editable pane: lots 6a, 6b, 6c and the text map of 6e. | runs the Windows installer on his PC and says what happens |
| 4 | A PDF with real text. Google Drive sync, part 1: sign-in on the Mac and on Android, the visible « Noteelus » folder, upload and download, a conflict set aside and asked about. | signs in to Google once on the Mac and once on the phone |
| 5 | Editable pane, the remaining lots (6d, 6e paragraphs, 6f). Links between notes (`::note`, then `$annuel.epargne`). | tries them and says what to change |
| 6 | Drive sync, part 2: the merge screen of a conflict, attachments, sync on both devices together, Drive in the Windows build. | tries a note on both devices |
| 7 | Installers again with everything in, on the Mac, Android and Windows. | installs them |
| 8 | A pass on the real Pixel 6a and the small findings below. | nothing |

## Decisions of the owner, 10 November

- **Devices that must work at the end of the week:** the Mac, the Android phone and a Windows PC. The iPhone is not in this week: iOS must keep compiling, and gets no device work and no Drive sign-in.
- **Installers are unsigned.** No Apple Developer account and no Windows certificate: the Mac asks to confirm at the first launch, Windows shows a warning once.
- **The Pixel 6a may be used:** installing the new app on it is allowed, and nothing on it needs to be kept.
- **The editable pane and the links between notes are built from their designs' recommended answers**, and reviewed by the owner once he can try them. Every choice goes in « Choices made without asking the owner ».
- **Windows is tested on the owner's own PC**, not in a VM: each Windows build is a file he runs, so Windows work comes early.
- **Build tools may be downloaded without asking**, from their vendors' official sites only, each one listed under « Downloads ».
- **Drive on the phone uses the existing debug key** and its Google client this week. A release key is for publishing to others, later.
- **`main` is pushed to GitHub after each batch** that is merged and tested. Never a force push.

## Decisions of the owner, 11 November

- **Batches follow each other without asking.** The next batch starts as soon as the one before is launched or merged; only what needs his hands waits for him.
- **The PDF must be the best possible, not a picture:** real text that can be selected and searched, sharp at any zoom.
- **A note changed on two devices:** the app warns and asks. Three choices: keep the most recent, keep this device's, or settle it as a merge conflict (both versions side by side). This replaces « keep both as two notes ».
- **Installers** (his choice of 3 November, applied on 11 November): a `.pkg` on the Mac and an NSIS installer on Windows. No `.dmg`, no `.msi`.

## Installers

- `tools/release.sh` builds them into `dist/` (not in git): `mac`, `android`, `windows` or all three.
- **Mac:** `Noteelus-<version>-mac.pkg`, unsigned. At the first opening the Mac refuses a double click: right-click the file, Ouvrir, or allow it in Réglages Système > Confidentialité et sécurité.
- **Windows:** `Noteelus-<version>-windows.exe`, made by NSIS from `tools/installer/noteelus.nsi`. It asks nothing, installs for the current user without an administrator password, adds the start menu and desktop shortcuts, then starts Noteelus. The uninstaller never removes the notes (`%APPDATA%\Noteelus`).
- **The Windows installer is built on GitHub** (`.github/workflows/windows-installer.yml`), because the app folder with `Noteelus.exe` can only be made on Windows. The run then installs it silently, starts the app for 25 seconds and uninstalls it; its log lines starting with `SMOKE:` say what it saw. The repo is private: each run uses about 30 of the 2,000 free minutes a month.
- The Mac's `makensis` only works with `LC_ALL=en_US.UTF-8`. Packaging needs a JDK 21 that is not Homebrew's (Corretto 21 is used).

## Google Drive, what is already set up

- The Google Cloud project, its consent screen (in production, `drive.file` only) and the three clients were made on 4 November: `docs/design/google-oauth-ids.md`. The research is `docs/design/drive-recherche.md`.
- **The Desktop client's secret is never in git.** It is read at build time from `local.properties` (`google.desktop.clientSecret=`) or from the environment. The Windows build on GitHub will need it as a repository secret, which only the owner can set.
- **Not known until the owner signs in on two devices:** whether the phone sees the files the Mac created (two clients of the same project, `drive.file`).

## Downloads

- 11 November: `makensis` 3.12 to 3.13, with Homebrew (`brew upgrade makensis`).

## Never checked on a device

- The language milestones M4 to M8 on a phone or an iPhone: they only compile there.
- The key stores of Android and iOS, and the Mac keychain, against a real keychain.
- An api box against a real server (the tests use a fake one).
- **Export as image and PDF on Android:** nothing of the off-screen capture has run there, it only compiles. On the Pixel: the hidden note is drawn, the pixels are read back, a long note does not run out of memory.
- **Sound and file chips on a real device:** MediaPlayer on Android, the ACTION_VIEW intent reading the file it is given, the Mac's default application opening a file, the tooltip of the play button.
- **The api answers file on Android** after a real force-stop and relaunch.
- **The real save dialogs** of the exports, on every platform.
- The automatic backup on Android (MediaStore) and on iOS (the Files folder), and the move of the iOS database.
- The dark system bars on Android and iOS.
- Esc in a real Mac window, for the find bar and the explorer search.

## Known problems

- **One timing test can fail when the machine is busy:** conformance case 173 measures that the parser's time grows in step with the note's length, and failed once (4.66 against a limit of 4.5) while Android and iOS were building beside the suite. It passes alone. Run the suite on its own, not together with the other builds.
- **The PDF has no selectable text.** Each page is an image. Batch 4 replaces it by a PDF with real text.
- **On the desktop the audio player plays wav, aif, aiff and au only.** Any other sound (m4a, mp3) opens in the system's player, and a tooltip says so.
- **Gemini's best model (Argon) is out of quota until about 15 November.** Until then Gemini work runs on 3.8 Flash, which needs more precise briefs.
- **A link to another note shows an error chip** (`$annuel` is unknown) until `::note` is built.

## Small findings, to fix in one sweep

- The api box does not show the time of its answer, though the time is saved. Showing it is one line of UI.
- Deleting a note for good leaves its small api answers file behind.
- The api answers file sits in the attachments folder under a plain name (`api-answers-<id>.json`).
- On a phone, a sound keeps playing when you go back from the note to the explorer, with no control on screen. A sound whose line is deleted also plays on until the note is left.
- Sounds are loaded on the main thread; a long wav makes the desktop wait.
- A PDF page can still be cut through a line written only in a pale colour (muted text, a link), or through a flat area of a picture.
- A picture that takes more than 4 frames to load may be missing from an export.
- A very tall note (over 65,500 pixels) cannot be exported and says the file could not be saved.
- The image and the PDF are encoded on the main thread, as the zip of Télécharger is.
- The paperclip button of the toolbar (« Fichier joint ») still says "coming soon"; only Média is built. Decide what it becomes, or remove it.
- The legend typed in the Média dialog is saved but not used: the attachment's label is the file's name.
- If another note is opened while files are being saved, nothing is written and no message says so.
- A paste whose target folder was deleted says « Veuillez sélectionner un dossier », which reads a little wrong.
- A copy of a note with an empty title is named « (copie) » with a space in front.
- The keys dialog's placeholder text is a little pale (contrast 4.0 to 1).
- A title that holds marks (bold, a colour) may be sized slightly off in a narrow pane, since the fit is measured on its plain text.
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
| 10 Nov, 23:50, batches 1 and 2 merged | 11 % | the two batches cost about 3 % of the week together, well under their share |

## Choices made without asking the owner

Change any of them by saying so.

- A copied note is titled « <titre> (copie) ».
- Copier and Couper in the explorer are remembered by the app only, not by the system clipboard, and a cut item is drawn faded.
- **Folders hold notes only, not other folders** (the database has no parent folder). So a copied folder becomes a new top-level folder with a copy of its notes, and cutting a folder moves nothing. Nested folders would change the database and the Drive layout: say so if you want them.
- A cut note can be pasted once, a copied one several times. Coller does not open the pasted note.
- In a narrow pane the title shrinks only as far as needed to fit on two lines (steps of 1, 0.75 and 0.6), never below 16 sp.
- An attachment is written at the cursor, on a line of its own; its label is the file's original name without its extension.
- **Editable pane, the design's recommended answers** (`docs/design/pane-editable.md`): typing happens in the laid-out look, except a focused table cell, which shows its own text and formula as a spreadsheet does; captions and headers can be renamed in the pane with a warning when formulas still read the old name, field names and labels cannot; copying cells copies the shown values; Cmd+B and Cmd+I in the pane come later; with the focus in the pane, a toolbar button inserts after the focused block.
- **Links between notes, the design's recommended answers** (`docs/design/note-link.md`): a link is followed one note deep; a note in the Corbeille is still read and its chip says so; the other note's apis are never read; the label in the raw text does not follow a rename.
- An export is drawn 800 px wide at density 2, in the light theme with the Coral accent, whatever the theme and text size chosen in Réglages; the image is a JPG at quality 90.
- A PDF page may end up to a fifth of a page early to avoid cutting a line.
- The api answers are keyed by the note's local number, so they stay on this device and do not follow the note to another one.
- A choice field is a drop-down list. The chips of the Notee 1 branch were removed in the merge of 10 November.
- The Windows installer is built on GitHub's Windows machine and not cross-built on the Mac as the design of 3 November planned: there it can be installed and started before the owner tries it.
- The installers bundle the whole Java runtime (about 115 MB), so that no feature fails later for a missing module.
- The Windows installer shows no page and asks no question; it starts the app when it is done.
- **Google Drive sync** (`composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/data/drive/`):
  - On Drive a note is « <titre>.md », a text file, in the folder of its folder; the title is read back from the file name, so a rename on Drive's site renames the note.
  - A note in the Corbeille is in Drive's trash. A folder in the Corbeille stays a folder on Drive, marked: Drive's trash would take its notes with it. A note deleted for good is deleted on Drive; an emptied folder goes to Drive's trash.
  - A note changed on both sides is always a conflict, whatever changed (text, title, folder, Corbeille), unless both sides ended up the same. Sync could instead put a rename on one side and an edit on the other together by itself: say so if you want it. Merge by hand merges the texts and keeps this device's title and folder. A folder renamed on both keeps this device's name.
  - « The most recent » compares when each side was edited, not when it was sent.
  - A live note that another device deleted for good, unchanged here, goes to this device's Corbeille rather than disappearing; it goes back to Drive only if it is restored.
  - If the « Noteelus » folder is deleted on Drive, the next sync makes a new one and sends every note again; nothing is deleted on the devices.
  - Sync runs at launch, 5 seconds after an edit, every 5 minutes, at each sign-in and on return to the app.
  - Attachments are not synced yet: on the other device the note shows the attachment line as a file that is not on this device.
