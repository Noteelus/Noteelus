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
- **Notee 1 language, M1 to M8:** blocks and inline marks, fields (Oui | Non as two segments for yes/no, a drop-down list for a choice), tables with formulas and totals, values in the text (`$name`, `${formula}`), line, bar and pie graphs, attachments and galleries, callouts and sections, api boxes with keys kept in the device's keychain.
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
- **Batch 3, merged on 11 November (1c5ee42), the editable pane's first lots:**
  - Text in the pane's read-only items (a code block, an unknown line, a red card, the version banner) can be selected and copied. Every item has a menu (right click, long press) with « Modifier dans l'éditeur », which puts the editor's cursor on that block and shows the editor.
  - **A table cell is edited in the pane.** With the focus it shows its own text, formula included; Tab, Shift+Tab and Enter move between cells, Esc restores, Cmd+Z goes to the note's undo. A typed `|` is written `\|`. Every write of the pane now goes through one writer (`NoteePaneWriter.kt`) that writes nothing when the block changed underneath.
  - The map from the shown text back to the note's text, and the function that turns a change of a paragraph's shown text into a change of the note (`notee/NoteeShownEdit.kt`). No screen uses it yet: paragraphs are batch 5.
  - The installers: see « Installers ».
- **Batch 4, merged on 11 November (6daa40a):**
  - **The PDF of a note holds real text on the Mac and Windows**: it can be selected, copied and searched, and stays sharp at any zoom; tables, rules and graphs are drawn as shapes, photos are embedded, fonts too. Pages are A4 with margins and never end inside a line or a table row. Android and iOS still make the PDF of pictures.
  - **Google Drive sync, part 1.** The engine (`data/drive/`): notes and folders go both ways by their uuid, into a visible « Noteelus » folder, at launch, 5 seconds after an edit, every 5 minutes and when the app comes back. The sign-in on the Mac (in the browser, the token kept in the keychain) and on Android (Google's own screen). A « Google Drive » section in Réglages, a quiet sign in the explorer, and the conflict dialog with its three choices: « Garder la plus récente », « Garder celle de cet appareil », « Fusionner à la main » (both versions in the note between `<<<<<<<`, `=======`, `>>>>>>>`).
  - **Nothing of Drive has run against Google yet**: it is all tested against a fake Drive. See « The owner's sign-in » below.
- **Batch 5a, merged on 11 November (83a931ed), more of the editable pane:**
  - **One menu in the app's style, everywhere.** A right click (a long press on a phone) opens a single menu with icons in the accent, shortcut hints, a red Supprimer and sub-menus, in the pane, the editor, the fields and the cells; on the desktop it replaces the toolkit's own white menu. A cell with the focus has a ring in the accent.
  - **Table rows and columns:** a row's menu (Insérer au-dessus, au-dessous, Dupliquer, Monter, Descendre, Supprimer), a header's menu (Insérer à gauche, à droite, Déplacer, Aligner, Supprimer), and « + ligne » under the table. **Headers and the caption are edited as cells**; renaming one that formulas read shows « 2 formules lisent encore prix » and never rewrites them.
  - **A + between blocks** inserts what the toolbar inserts at that place, and **any block is dragged up or down** by a handle that shows on hover (a long press on a phone), with a line where it will land; the item's menu has Monter and Descendre.
  - **A paragraph is edited in the pane**, in its laid-out look: a click puts a caret, typing writes the note, a value is stepped over as one character, a burst of keys is one undo step, and a click below the last block starts a new paragraph. One keystroke on a note of 2,000 lines takes about 12 ms on the Mac.
- **Batch 6a, merged on 11 November (317edabb):**
  - **A picture takes the size, the side, the crop and the turn its note gives it**: `![Reçu](a7e2….jpg){w=60% align=center crop=10,5,80,90 rot=90}`, drawn in the pane and in the exports; the stored file is never changed. No handles yet: the keys are typed in the editor (the handles are batch 6b).
  - **A video shows as a video player**: mp4, m4v, mov, webm, mkv, avi. On the Mac and Windows an H.264 mp4, m4v or mov plays inside the note (JavaFX Media, about 7 MB more per installer); the others, and the full-window button, open the system's player. Android plays all of them in the note.
  - **A note reads another note's values**: `::note[Budget annuel]{annuel=<uuid>}` then `$annuel.epargne`, one note deep, with « Lier une note » in the toolbar and its picker.
  - **Windows keeps keys**: the api keys and the Drive sign-in, with Windows's own data protection. Never run on Windows.
- **Batch 5b, merged on 11 November (bbdf7bae), the editable pane goes on:**
  - **Table cells are selected as in a spreadsheet** (6d): a drag, Shift+click, Shift+arrows or a long press on a phone selects a rectangle; Cmd+C copies its shown values, Cmd+X cuts, Cmd+V pastes a spreadsheet's cells (adding the rows it needs), Cmd+D fills down and Delete clears, each one step of Annuler. The selection's menu sits above « Ligne » and « Colonne ».
  - **Titles, list items, quotes, callouts, section titles and code are typed in the pane** (6f): Enter makes the next item or ends the list or quote, Tab indents an item, a title's menu gives its level and a callout's its type; an attachment's caption is changed and an attachment or a divider deleted from its menu.
  - **Formatting acts on the pane's selection** (6k): bold, italic, underline, strike, colours, highlight and clear, from the toolbar or Cmd+B, Cmd+I and Cmd+U, in any text of the pane and in a cell. With the focus in the pane, the toolbar's block buttons write after the focused block.
  - **A click on a graph opens its settings panel** (6h): its type, title, height and colours, each change one step of Annuler, and « Modifier les données dans l'éditeur ». The language gets `height` and `colors` (4.12) and conformance cases 225 to 228.
- **Batch C + 6c, merged on 11 November (3722ba42):**
  - **Containers** (`docs/design/containers.md`): « Nouveau conteneur » makes a coloured level above folders, holding folders and notes, with the box in its colour and a bar of it down all it holds; its row's menu (right click, long press on a phone) renames, recolours, makes a folder or a note, copies, cuts, pastes and deletes to the Corbeille, a restore making it again. Search, favourites and sorts work inside it; Drive, the zip, the backup and Télécharger keep it. **This build empties the local notes of any device that had an older database.**
  - **The editor and the rendered pane scroll together** side by side: the view under the hand leads and the other follows to the same block; on a phone the view switched to opens at the block the other showed. Réglages > Éditeur > « Défilement synchronisé », on at first.
  - **The raw editor reads better**: a fenced block has a band behind it, its kind in the accent and its title bold; graph keys, the api's method, address and `{{key}}`, `::var`, `::note`, `Table:`, callouts and sections each have their colour, and numbers are coloured only where the language reads one.
  - **The raw editor offers choices while typing**, in a formula, after `$`, `::`, ` ``` `, a colour's `:`, `> [!`, inside `{…}` and after a graph's `x:`: functions with their arguments, the note's names and columns, an api's keys, directives, fences, languages, colours, callout types and keys; arrows, Enter or Tab, Esc; chips above a phone's keyboard.
  - A folder opened at launch is no longer closed when the explorer puts back the rows open last time.
- **Every button of the action bar is built.** In the toolbar, only the paperclip (« Fichier joint ») still says "coming soon".
- **Tests:** 2,104 desktop tests; the language has 228 conformance cases.

## In progress

Building on 11 November:

- **Batch S + L:** the small lots of row « S », a link made from the selection, and the app lock.
- **Batch T + 6b:** coloured table cells, then the visible grips of rows and columns; the field's settings dialog; the pictures' controls on hover.

## To do next

The order puts first what needs the owner's hands, so that his part is never what the week waits for.

| Batch | Content | What the owner does |
|---|---|---|
| 6b | Pictures' handles, crop mode and move (6g-2 to 6g-4), the field dialog (6i). A real-text PDF on Android. | tries them and says what to change |
| 6c (more) | **Rows and columns get a visible grip** (see « Small findings »), built with T. | tries it and says what to change |
| T | **Coloured table cells and visible grips** (the owner, 11 November): a cell takes a background colour, kept in the note at the end of the cell as `{bg=yellow}` (the spec's own `{…}` group, with the colour names the text colours have; an unknown name is kept and ignored with the warning dot). In the pane the selection's menu and the « Ligne » and « Colonne » sub-menus get « Couleur », a row of colour dots plus « Aucune »; one undo step for a selection, a row or a column. Soft tints readable in both themes; the header and formula cells too; drawn in the JPG and PDF exports; kept by copy and paste inside the app. No colour by value (red when negative): its own lot. With it, the grips: a small handle on the left border of the hovered or focused row and on the top border of the hovered or focused column, which opens that menu by a plain click. | tries it and says what to change |
| S | **Small lots asked on 11 November, evening.** (1) Réglages > Général, « Ouverture d'une note »: « Minimal » (the compact layout the app already has: the note's tab, the editor, the toolbar, and at the top right only new note, back and forward and the two-arrows button; no explorer, no rendered pane) or « Avancé » (the explorer, the editor and the rendered pane); it decides how a note opens and what shows at launch; **« Minimal » by default**. (2) Réglages > Google Drive, « Ouvrir le dossier Drive », once signed in and the folder exists: the « Noteelus » folder in the browser, the Drive app on a phone. (3) **No « Drive : à jour » chip in the explorer**: only when Drive has a problem (a failed sync, a sign-in to make again, a conflict waiting), a small warning icon at the top right of the window next to the padlock and the pin (the drawer's bar on a phone); a click opens what settles it, a tooltip says which; nothing while syncing, up to date or simply offline. | tries them |
| L | **Locking the app** (the owner, 11 November; his screenshot of another app's lock screen gives the idea, the screen itself is drawn in Noteelus's style: a padlock, one password field, « Déverrouiller », « Mot de passe oublié ? »). A padlock icon in the title bar next to the pin of « always on top » (in the drawer's bar on a phone) locks the app at once: the whole window shows the lock screen and nothing of the notes, not even behind a blur. The password is the app's own: the first time the padlock is used, a dialog in the app's dialog style asks for it twice (« Mot de passe », « Confirmer le mot de passe », « Définir le mot de passe »; the button waits until both match and says why when they do not); it is changed in Réglages > Verrouillage, which asks for the current one first, kept only as a salted hash in the device's key store. Réglages also has: lock at launch, lock after N minutes away, and unlocking with the system where there is one (Touch ID or the session password on the Mac, the fingerprint or the phone's code on Android, Windows Hello). **A forgotten password is reset by signing out and in again** (the owner's rule): « Mot de passe oublié ? » on the lock screen offers « Se déconnecter »; it signs the app out of Google, and once the same Google account has signed in again, the lock's password is cleared and a new one can be set. The notes stay on the device all along and are never shown before that sign-in succeeds; signing in with another account does not lift the lock. With no Google account connected there is nothing to sign in to: the dialog that creates the password says so (« sans compte Google connecté, un mot de passe oublié ne peut pas être réinitialisé »), and the system unlock, where there is one, is then the only other way in. It is a privacy lock, not encryption: the notes' files on the disk and on Drive stay readable outside the app, and Réglages says so in one line. While locked, sync goes on, the keyboard shortcuts and the menus do nothing, and exports are off. The self-test never locks. | tries it and says what to change |
| 7b | **The desktop app helps install the phone app**: Réglages > « Installer sur mon téléphone » opens a guide. Android: the desktop app carries the Android `.apk` (about 9 MB more per desktop installer); while the guide is open it serves it on the local network only, at an address with a random part, and shows a QR code; the phone scans it, downloads and installs (the guide shows Android's own screens), then the guide ends with the Google Drive sign-in on the phone. The server stops when the guide closes. A « par câble USB » way when adb is there. iPhone: not possible from a desktop app without an Apple developer account; the guide says so. `tools/release.sh` builds the `.apk` before the desktop apps. | installs the phone app from the Mac |
| 7 | Drive sync, part 2: attachments, sync on both devices together, Drive in the Windows build. | tries a note on both devices |
| 8 | Installers again with everything in, on the Mac, Android and Windows. | installs them; the Windows agent reports |
| 9 | A pass on the real Pixel 6a and the small findings below. | nothing |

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
- **Pictures in the pane must be flexible:** moving, cropping, sizing and so on. Designed in `docs/design/pane-pictures.md` (lot 6g, about 20 h), built from its recommended answers in batch 5.
- **The raw editor must make graphs, api blocks and the like stand out**, and **the editor and the rendered pane must scroll together** (batch 6c).
- **A cell's menu shows « Ligne » and « Colonne » side by side**, each with its own entries.
- **The editor must help with formulas and recognised syntax**: show the choices and let one be picked while typing (batch 6c).
- **A yes/no field shows « Oui | Non » as two small segments**, the one in use raised, as the choices of Réglages. Not a switch (out of place, too big, mute on paper) and not a box with a word (it looked like a list's box).
- **Containers in the explorer:** a coloured level above folders that holds folders and notes; the colour on the icon and as a thin bar beside what it holds; the box icon. Design: `docs/design/containers.md`, about 22 h.
- **Nothing existing has to be kept** (said again): the notes of today, the local database and what is on Drive are all test data. No migration, no conversion, and work is never ordered to protect them. A build that empties the local notes says so.
- **The desktop app helps install the phone app** (batch 7b).
- **The app can be locked** with a padlock next to the pin (lot L).
- **Small lots S**: a note opens « Minimal » by default; a button opens the Drive folder; no Drive chip, a warning icon only when something is wrong.
- **Table cells can be coloured** (lot T).
- **A screenshot of another app shows an idea, never a look to copy** (the owner: « ne respecte pas les UI de mes exemples, respecte celle de Noteelus »). Everything is drawn in Noteelus's own style.
- **Pictures, the idea he showed:** on hover a menu button on the picture, one grip at a corner to size it, and a choice of three sizes under it (« Petit  Moyen  Grand »); nothing at rest; all in the app's own components. This replaces the frame with four handles and the bar of buttons of `docs/design/pane-pictures.md`.
- **Premium UI, as always:** what is added must look and feel as finished as the rest of the app (see « How the work is organised »).
- **More of the pane is editable than first designed** (his four answers, in `docs/design/pane-editable.md`): a settings panel on a graph, a settings dialog on a field, a + between blocks with any block dragged to move, and formatting on the pane's selection built with the pane, not later.
- **A video shows as a video player**, not as a bare file chip (`docs/design/video.md`). On the phone it plays inside the note. On the Mac and Windows, playing inside the note is tried first; if it does not work well, the note shows the first picture and the system's player plays it.
- **Checks must not need him:** before asking for his eyes or his screen, a check that runs alone is built (the app's `--self-test`, the Android emulator).
- **Installers** (his choice of 3 November, applied on 11 November): a `.pkg` on the Mac and an NSIS installer on Windows. No `.dmg`, no `.msi`.
- **The Windows installer is built on the Mac, not on GitHub.**
- **The Windows uninstaller asks whether to keep the data.**
- **Windows is checked by a Claude agent on his PC**, in a clone of the project: what it must know goes in a file of the project.

## Installers

- `tools/release.sh` builds them into `dist/` (not in git): `mac`, `android`, `windows` or all three.
- **Sizes on 11 November, after shrinking** (the owner asked for a smaller installer and for minification): Windows 54 MB (was 122), Mac 83 MB (was 115), Android 8.7 MB (was 26).
- **What makes them smaller:**
  - the released code is shrunk: ProGuard on the desktop (`composeApp/proguard-desktop.pro`), R8 on Android (`androidApp/proguard-rules.pro`). Names are not scrambled, so an error report still reads like the source;
  - the Java runtime only holds the modules listed in `tools/installer/runtime-modules.txt`, which says why each one is there. **A feature that needs a module missing from that file fails only when it is used: add the module there**;
  - on Windows the runtime is left uncompressed for the installer to compress, and the Mac and Linux native libraries are taken out of the jars.
- **The desktop app checks itself: `Noteelus --self-test [report-file]`.** No window opens and the notes are never touched: it works in a temporary folder. It runs 24 checks through the app's real code (the Java modules, the database, a note with every construct with undo and redo, the pane drawn in English, French and the dark theme, the whole app drawn off screen with Réglages and the keys dialog, the JPG, PDF, zip and import, an api box against a local server, HTTPS, the key store, the file dialog's library, sound, French dates, charsets, preferences), writes one line each (`OK` or `FAIL` with the error) and ends with `SELF-TEST PASSED` or `FAILED`.
  - `tools/self-test.sh` builds the shrunk Mac app and runs it (6 seconds after the build). `tools/release.sh mac` runs it first and stops when it fails.
  - On Windows the agent runs it on the installed app (`docs/WINDOWS-AGENT.md`, round 1).
  - **It found a real bug on its first run:** ProGuard's optimizer wrote code Java refuses, and no note with a graph could be shown or exported in the shrunk build. The optimizer is now off (`-dontoptimize`), shrinking stays; the installers grew by 2 MB.
  - Proven on purpose: with the database's keep rules removed 13 checks fail, with the network module removed 7 fail, with the French locale module removed the date check fails.
  - **What it cannot see:** a real window and its title bar, real mouse and keyboard input, the system's file dialogs actually opening, the clipboard, a sound heard, a real network; and Windows-only code when it runs on the Mac. On the Mac the key store check cannot fail (that store swallows its errors).
  - It ships a test certificate and its key (`selftest/localhost.p12`, for 127.0.0.1) in the app; they are trusted only while the self-test's api check runs.
- **The Android app with Drive in it** (9 MB) launches on the emulator, and Réglages shows the Google Drive section in the app's style.
- **The Android app**, on an emulator, shows a typed note (title, box, bold, field, table) exactly as the unshrunk build does, pixel for pixel. Nothing else of it was exercised.
- **Compose 1.12.2 cannot start ProGuard under Gradle 9.7** (its own bug): `composeApp/build.gradle.kts` starts it instead, from the configuration the plugin writes. Remove that block when the plugin is fixed.
- **Mac:** `Noteelus-<version>-mac.pkg`, unsigned. At the first opening the Mac refuses a double click: right-click the file, Ouvrir, or allow it in Réglages Système > Confidentialité et sécurité.
- **Windows:** `Noteelus-<version>-windows.exe`, built on the Mac by `tools/installer/build-windows.sh`, with nothing from a Windows machine and nothing from GitHub (the owner's decision of 11 November):
  - the app's jars with the Windows drawing library (`:composeApp:windowsAppJars`);
  - a Windows Java runtime linked on the Mac by `jlink`, from the Windows build of the same Corretto release as the Mac's (21.0.6.7.1; `jlink` refuses any other);
  - `Noteelus.exe`, the launcher jpackage itself uses, taken out of the Windows JDK and given the app's icon and name, with `app\Noteelus.cfg` written by the script;
  - NSIS (`tools/installer/noteelus.nsi`) for the installer.
- **What the installer does:** it asks nothing, installs for the current user without an administrator password, adds the start menu and desktop shortcuts, then starts Noteelus. An update waits until the app is closed. **The uninstaller asks whether to keep the notes and settings** (`%APPDATA%\Noteelus`): they are kept unless the answer is Non, then Oui to a second question.
- **Checked on a real Windows machine (GitHub's, 11 November, before that build was removed):** the app built there installs with this NSIS script, starts, creates its database, and uninstalls cleanly.
- **Never run anywhere: the app folder built on the Mac.**
- **`Noteelus.exe` carries the Noteelus icon and name** (`tools/installer/brand_exe.py` writes them into the launcher on the Mac; before, the file had no icon and called itself « OpenJDK Platform binary »). Checked on the Mac with an independent tool (`wrestool`), which reads the resources and gives the icon back; not yet seen on Windows. The icon file is made by `tools/installer/make_ico.py`.
- **A Claude agent on the owner's Windows PC** does the Windows checks: its instructions are `docs/WINDOWS-AGENT.md`, its findings come back in `docs/windows-report.md`.
- The Mac's `makensis` only works with `LC_ALL=en_US.UTF-8`. Packaging the `.pkg` needs a JDK 21 that is not Homebrew's (Corretto 21 is used).

### How Conveyor does it (read on 11 November, not used)

Hydraulic Conveyor builds Windows apps from a Mac the same way this script does: a JDK of the target system is fetched, `jlink` is run on the Mac against that JDK's modules, a native launcher starts the Java runtime, and the icon is written into the `.exe` by Conveyor's own code, with no Windows tool. Its documentation does not describe the code itself. Where it differs:

- It only bundles the Java modules the app needs. Done here too on 11 November (see above).
- It removes from the jars the native libraries of the other systems. Done here too for Windows.
- It packages as MSIX with its own updater; the owner chose NSIS, which has no automatic update.
- Its own launcher shows an error box when the app fails at start; jpackage's only says that the Java runtime could not be started.

## Google Drive, what is already set up

- The Google Cloud project, its consent screen (in production, `drive.file` only) and the three clients were made on 4 November: `docs/design/google-oauth-ids.md`. The research is `docs/design/drive-recherche.md`.
- **The Desktop client's secret is never in git.** It is read at build time from `local.properties` (`google.desktop.clientSecret=`) or from the environment.
- **Download works too (18:30):** the build with containers started from an empty database, as decided, and the 4 notes and 2 folders came back from Drive by themselves, with no conflict.
- **First real run, 11 November 18:00:** the owner signed in on the Mac. The app made the « Noteelus » folder and sent 4 notes and 2 folders, with no conflict and no error: sign-in, token exchange, folder creation and upload work against Google itself. Still to see: a download, and the phone.
- **Not known until the owner signs in on two devices:** whether the phone sees the files the Mac created (two clients of the same project, `drive.file`). If it does not, the phone makes its own « Noteelus » folder and every note is on Drive twice; nothing is deleted.

- **The tests and the self-test can never reach the owner's Drive.** They build the app's real graph on notes of their own, and with the sign-in his keychain holds they would have synced those notes to his Drive. They run with `noteelus.drive=off` (set by Gradle for the tests, by the self-test for itself), and Drive then does not exist for them; the self-test has a check for it. **To start the packaged app by hand for a check, pass `--self-test`, or `JAVA_TOOL_OPTIONS=-Dnoteelus.drive=off`.**

### The owner's sign-in (the one thing only he can do)

**On the Mac**, in the app started from this project (its `local.properties` holds the secret):
1. Réglages > Google Drive > « Se connecter à Google Drive ». The browser opens Google's page. If Réglages says Drive is not set up in this build, the secret did not reach the build.
2. Pick the account. The screen names `mattazerty.github.io`, not « Noteelus » (the brand is not verified). Leave the Drive box ticked.
3. The page says the window can be closed: come back to the app yourself. Réglages shows the e-mail, and a « Noteelus » folder appears on drive.google.com.
4. If the app stays signed out: wait 5 minutes and try again; after a reinstall the Mac may ask for the keychain password, « Toujours autoriser ».

**On the phone**: install `dist/Noteelus-<version>-android.apk` (built on this Mac: its key is the one Google knows), then the same button. Google's account screen shows once; later launches need nothing.

**On Windows** the sign-in is kept with Windows's own data protection (`WindowsNoteeKeyStore`, built on 11 November) and is not asked again at each launch. That store has never run on Windows yet: `docs/WINDOWS-AGENT.md` asks for it.

**What to report:** the e-mail shown or not on each device; whether a note written on the Mac appears on the phone and back; whether Drive shows one « Noteelus » folder or two.

## Downloads

- 11 November: `makensis` 3.12 to 3.13, with Homebrew (`brew upgrade makensis`).
- 11 November: `sevenzip` 26.05, with Homebrew, to unpack an installer and compare its content.
- 11 November: `icoutils` 0.32.3, with Homebrew, only to check the icon written into `Noteelus.exe`.
- 11 November: Amazon Corretto 21.0.6.7.1 for Windows x64 (192 MB), from `corretto.aws`, into `tools/installer/cache/` (not in git). The build script checks its SHA-256.

## Never checked on a device

- **Drive against Google itself:** everything (see « The owner's sign-in »). Also: that a rename or a move keeps Drive's revision, that deleting is allowed under `drive.file`, that two devices choose the same « Noteelus » folder, that names with « / » and accents come back as sent.
- **The real-text PDF on Windows** (its system fonts and its emoji font), in Acrobat and in Chrome (only the Mac's reader was tried), and with a real photo attachment.
- **The editable pane on a phone:** the drag of a block by its handle and the + with a finger, the row and header menus by long press, the paragraph's field with Gboard, the long press and the selection toolbar, the tap that focuses a cell, the keyboard's Suivant key, the switch to the editor from « Modifier dans l'éditeur » and its focus, accents and composing text (Gboard, the Mac's dead keys).
- **The editable pane in a real window:** the menus by right click and by Ctrl+click on the Mac, on Windows, Coller with the real clipboard, the focus after a menu closes, dead keys in a paragraph, Tab and Enter in a cell, a mouse drag selection, the real clipboard, the menu near the window's edge.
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

- **One timing test fails when the machine is busy:** conformance case 173 measures that the parser's time grows in step with the note's length (4.65 against a limit of 4.5 on 11 November, with six agents building beside the suite). It passes alone, every time. After a full run that fails only there, run `ConformanceTest` alone before believing it.
- **On Android and iOS the PDF is still pictures of pages**, with no selectable text: the route tried on Android cannot work as written (Compose refuses to draw the note again on the PDF's page after its frame). It needs the note recorded while it is drawn, tried on the Pixel.
- **On the desktop the audio player plays wav, aif, aiff and au only.** Any other sound (m4a, mp3) opens in the system's player, and a tooltip says so.
- **Windows's key store has never run on Windows:** the keys of the api boxes and the Drive sign-in are kept there with Windows's own data protection (`WindowsNoteeKeyStore`, built on 11 November, and the self-test's « Windows data protection » check), tried on the Mac against a fake only. `docs/WINDOWS-AGENT.md` asks for it.
- **Gemini's best model (Argon) is out of quota until about 15 November.** Until then Gemini work runs on 3.8 Flash, which needs more precise briefs.

## Small findings, to fix in one sweep

- **Rows and columns of a table still need a visible control** (the owner, 11 November: deleting a row or a column « semble difficile »). Since then a cell's menu has a « Colonne » sub-menu and the entries read « Supprimer la ligne » and « Supprimer la colonne », but everything is still behind a right click. To build once lot 6d is merged (it edits the same file): a small grip on the left border of the hovered or focused row and on the top border of the hovered or focused column, which opens that menu by a plain click; on a phone, for the focused cell's row and column.
- A bar graph drew its first bars over the y axis and its labels and cut the last one, most visibly in a narrow pane (the owner, 11 November). Fixed: the x axis of bars has half a step of room on each side. Other things to check at narrow widths: the legend, long x labels, a pie's labels.
- **A link from a selection** (the owner asked on 11 November whether text can be struck and made a link): strike works on a selection in the editor and in the pane. The link button only writes an empty `[](https://)`, and in the pane it writes it after the block. To build: with text selected, in the editor or the pane, the link button (and Cmd+K) makes that text the link's text and opens a small field in the app's style for the address, written in one undo step; with the caret in a link it edits its address; « Modifier le lien » and « Retirer le lien » in a link's menu in the pane.
- **From batch 5a's checks:**
  - In the dark theme a menu is nearly the colour of what is behind it and stands out by its shadow only; a thin border would have to go on the toolbar's menu too.
  - In a table, a right click on another cell than the focused one can offer Coller, which then pastes into the focused cell. A cell's menu is its row's menu, so « Modifier dans l'éditeur » is only on the caption and the item's edge.
  - A focused cell at a corner of the table, and the caption's ring, are slightly cut or square against the table's rounded corners.
  - Typing in a paragraph: once one mark of a burst needs a `\`, every punctuation mark typed in that burst gets one (`\- à voir\, puis \(demain\)\.`), which reads the same in the pane and is noisier in the editor. A key typed right after Annuler can be lost. After Enter twice, the two paragraphs share one field until the focus leaves, then the text below moves up by about 8 px.
  - If the note changes during a drag (a Drive sync), another block may move; nothing is lost and Annuler works. The + and the handle are small for a finger.
  - « Texte » in the + menu writes an empty line and opens the editor there, since it was built before paragraphs were editable in the pane: it should now put the caret in the pane.
- **From batch 4's checks:**
  - On a phone, the Drive row of Réglages squeezes its description into three lines beside the button: below a narrow width the button should go under the text.
  - PDF: a page can break inside a graph; the pane's near-white background shows as a faint box on the white page; links cannot be clicked; icons are small pictures; a colon between digits is not raised as on screen (so that the text copies right).
  - Drive: « conflit(s) » should follow the number; « Synchronisé à <date> » reads oddly in French; a sign-in, a sync or a choice that fails in the background has no message; the time of « most recent » trusts each device's clock; when Drive empties its trash after 30 days, the notes in every device's Corbeille go for good; a change to a favourite starts a sync for nothing; on Android an error of Google's services shows as « reconnecter » while the account still reads signed in.
- **From batch 3's checks:**
  - A ::var field keeps its own text after the toolbar's Annuler, so the next key writes the undone value back (a table cell no longer does).
  - In a cell, a trailing `\` or a lone backtick is refused with an error outline instead of being escaped; Esc in a cell that was missing from its row leaves an empty `|  |`.
  - Two identical tables can confuse which one keeps the focus; a table inside a section loses the focus when the section's key changes.
  - Text being composed by an input method in a cell is written as it goes.
  - A mouse press held still on an item opens its menu, as a long press does.
  - Pasting a sentence into a paragraph can write more `\` than needed.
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
- **The UI is premium, like the rest of the app** (the owner, 11 November, "as always"). Every new element (a menu, a panel, a dialog, handles, a player) reuses the app's own shapes, spacings, text styles, icons and animations, in the light and the dark theme, on a wide window and on a phone, with its hover, pressed and focused states. Whoever checks a task that draws something renders it off screen in both themes and at a phone's width, **looks at the pictures**, and compares them with the neighbouring elements. A UI that works but looks default is a finding to fix, not a low one.
- **Checks scale with the risk.** Low-risk UI gets one test run and 5 mutations. Anything that writes into a note or the database gets three runs, 10 mutations and a build of the three targets.
- **Tests.** `./gradlew :composeApp:desktopTest` runs the whole suite in about 5 minutes; one class takes about 30 seconds with `--tests "<Class>"`.
- **The app the owner uses on the Mac runs from a frozen copy**, `dist/app/Noteelus.app`: `tools/self-test.sh`, then copy `composeApp/build/compose/binaries/main-release/app/Noteelus.app` there and open it. Never `./gradlew :composeApp:run` for him: it runs from the compiled classes, and every later compile takes classes away from the running app (11 November: `NoClassDefFoundError` on a mouse move, while he was trying it). When he reports something odd, read `crash.log` in the data folder first.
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
| 11 Nov, 12:40, batches 5a and 6a merged, 5b building | 42 % | Fable alone: 29 %. **Too fast**: 17 % in five hours, with two batches of eight Opus agents and a long main session. From here: one batch at a time, Sonnet and Gemini for what is not risky, lighter checks (one run, 5 mutations) except on what writes notes or syncs |
| 11 Nov, 07:45, batches 3 and 4 merged, 5a and 6a building | 25 % | Fable alone: 17 %. Batches 3 and 4, the self-test and the installers cost about 11 % of the week together |
| 11 Nov, 04:30, batches 3 and 4 building, installers done | 14 % | Fable alone: 9 %. The owner reports that the weekly allowance was reset: 86 % of the week is left for 6 days, so batches may spend more on checks and run two at a time |

## Choices made without asking the owner

Change any of them by saying so.

- A copied note is titled « <titre> (copie) ».
- Copier and Couper in the explorer are remembered by the app only, not by the system clipboard, and a cut item is drawn faded.
- **Folders hold notes only, not other folders** (the database has no parent folder). So a copied folder becomes a new top-level folder with a copy of its notes, and cutting a folder moves nothing. Nested folders would change the database and the Drive layout: say so if you want them.
- A cut note can be pasted once, a copied one several times. Coller does not open the pasted note.
- In a narrow pane the title shrinks only as far as needed to fit on two lines (steps of 1, 0.75 and 0.6), never below 16 sp.
- An attachment is written at the cursor, on a line of its own; its label is the file's original name without its extension.
- **Editable pane, the design's recommended answers** (`docs/design/pane-editable.md`): typing happens in the laid-out look, except a focused table cell, which shows its own text and formula as a spreadsheet does; captions and headers can be renamed in the pane with a warning when formulas still read the old name, field names and labels cannot; copying cells copies the shown values; Cmd+B and Cmd+I in the pane come later; with the focus in the pane, a toolbar button inserts after the focused block.
- **Table cells:** if the same cell was changed in the editor underneath, the pane's key writes nothing and the cell takes the note's text. Esc restores the text if it changed, otherwise leaves the cell. Tab on the last cell and Enter on the last row stay where they are. A `|` typed inside backticks is written as typed.
- **Typing in a paragraph (the rules behind it):** typing over a whole styled word gives plain text; text typed at the very start goes inside the first character's style; a delete that would change what is shown elsewhere is refused; deleting an escaped character deletes its backslash too.
- **The sign in the explorer always shows while Drive is on** (« Drive : à jour », « hors connexion »), so that the list does not jump at each sync. It could be a badge on the Réglages gear instead.
- **PDF:** drawn 700 dp wide (body text at about 10.8 pt), margins of 40 pt above and below; code is written without ligatures so that it copies exactly.
- **The pane's menus:** Tout sélectionner is left out of a pane item's menu to keep it short; an entry that cannot act is hidden rather than greyed.
- **The + and the handle:** the + takes the handle's place in the margin while the pointer is in the gap below a block; under a section's last block there are two +, one inside the section and one after it.
- **A new row** in a table written without outer `|` gets them.
- **Pictures, the design's recommended answers** (`docs/design/pane-pictures.md`): moving means another place in the note, the order in a gallery, or left, centre, right, not a free place on the page; no text beside a picture yet; a crop never changes the stored file; a width is a percentage of the pane.
- **Links between notes, the design's recommended answers** (`docs/design/note-link.md`): a link is followed one note deep; a note in the Corbeille is still read and its chip says so; the other note's apis are never read; the label in the raw text does not follow a rename.
- An export is drawn 800 px wide at density 2, in the light theme with the Coral accent, whatever the theme and text size chosen in Réglages; the image is a JPG at quality 90.
- A PDF page may end up to a fifth of a page early to avoid cutting a line.
- The api answers are keyed by the note's local number, so they stay on this device and do not follow the note to another one.
- A choice field is a drop-down list. The chips of the Notee 1 branch were removed in the merge of 10 November.
- The released apps are shrunk but their names are not scrambled (no obfuscation): smaller, and a crash report stays readable.
- The Android release is signed with the debug key, the one Google knows for the Drive sign-in.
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
- **Containers:** « Conteneur » is the word (the design's question 1); the colours are the five accent colours plus grey, grey at first; a new container comes last, and containers come before the root's folders. A note is never at the root, so Coller of a note needs a highlighted folder or container.
- **Deleting a container** sends its notes to the Corbeille; restoring one makes its container (with its colour) and folder again holding that note alone, the others staying in the Corbeille. On the Mac a long press only selects a row: the menu is a right click's.
- **The database** is version 7 and every older file starts empty; a file of a newer app is refused, never wiped. On Drive a container is a marked folder of « Noteelus »; an unknown colour read back is grey.
- **The scroll sync:** the view under the hand leads, and the other never leads back; a caret moved far in the editor brings its block into the pane, a click in the pane leaves the editor where it is. The full-screen pane has nothing to follow.
- **The editor's choices:** nothing is lit until a letter or an arrow, so Enter after `=` or ` ``` ` is still a new line, and prose opens nothing; a choice is one step of Annuler. A scrolled-away line hides the list and gives Enter back to the note; a video's braces offer `w` and `align` only, a sound's or a file's none.
- **The explorer at launch** only opens the rows open last time and closes none, so a row opened before the preferences are read stays open.
- **Batch 5b, as its checks reported them:** Enter or Backspace on an empty list item leaves blank lines rather than removing the line, and Enter in the middle of an item opens a new item instead of splitting it; Cmd+B with the caret beside no word does nothing in the pane (the editor writes an empty pair of marks); « clear formatting » keeps a title's `#` and a quote's `>`; the picture, note-link and file buttons still insert at the editor's cursor while the pane has the focus; in the graph's panel, naming one series' colour also writes the colours of the series before it, and below 600 dp the panel is a bottom sheet; in a table, the focus goes back to the first cell of a selection after a paste, a fill or a clear, and a paste of plain text with no tab goes into the cell's text.
