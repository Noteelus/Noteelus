# Noteelus: what is done, what is left

Last updated: 12 November 2026, night. This file is the one place that says where the app stands. Update it at the end of every batch of work, in the same commit as the merge.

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
- **Batches T + 6b and S + L, merged on 11 November (7aaf60af to 698366b4):**
  - **A table cell takes a background colour** (lot T): « Couleur » in the pane's selection menu, in « Ligne » and « Colonne », and first in a lone cell's menu, gives the colour dots and « Aucune », one step of Annuler. The note keeps it at the end of the cell (`| Musée {bg=red} |`); a soft tint in both themes and in the JPG and PDF exports, kept by typing and by a copy and paste inside the app. Conformance cases 229 to 237.
  - **A row and a column have a grip** on their border, shown on the hovered or focused one (the focused cell's on a phone): a plain click opens their menu, so a row is deleted without a right click.
  - **A menu closed while it fades in stays closed**, instead of coming back by itself and taking the keys: every menu of the app, the search bar's options, a choice field, the toolbar's overflow and its sub-menu included.
  - **A field's menu in the pane has « Réglages du champ »** (6i): its name, label, type and a choice's options in one dialog, written as one step of Annuler; the value is never touched, and a rename that formulas read warns with their count first.
  - **A picture shows its controls under the pointer** (6b): a « ··· » menu (Aligner, Pivoter, Réinitialiser, Modifier la légende, Supprimer), a round grip at its corner that sizes it by a drag, and « Petit | Moyen | Grand » under it; a video gets the grip, the sizes and Aligner. Nothing at rest, nothing in the exports.
  - **Réglages > Général, « Ouverture d'une note »** (S): Minimal (the compact layout, by default) or Avancé, at the next launch. **« Ouvrir le dossier Drive »** in Réglages > Google Drive once signed in. The « Drive : à jour » chip is gone: a red warning icon beside the pin (the tab bar on Windows, the drawer's bar on a phone) shows only for a failed sync, a sign-in to make again or a conflict, and a click opens what settles it.
  - **A link is made from the selection**: the link button or Cmd+K (Ctrl+K) opens a small field for the address, in the editor and in the pane; Enter writes `[text](address)` as one step of Annuler, Esc writes nothing, the caret in a link edits it. In the pane a link's menu has « Modifier le lien » and « Retirer le lien ».
  - **The app can be locked** (lot L): the padlock beside the pin (beside the gear on Windows, in the drawer's bar on a phone) asks for a password twice the first time, then locks at once; the window shows only the lock screen and nothing of the notes is composed. Réglages > Verrouillage locks now, at launch or after 1, 5 or 15 minutes away, and changes or removes the password. « Mot de passe oublié ? » signs out of Google; the same account signed in again clears the password, another one is signed out. No Touch ID or fingerprint unlock yet.
  - **No test reads the owner's keychain any more**: the tests, the self-test and the app a test starts in a JVM of its own keep the api keys, the Drive sign-in and the lock in memory (`noteelus.keystore=memory`, with `noteelus.drive=off`).
- **Every button of the action bar is built.** The toolbar's paperclip (« Fichier joint ») opens the file picker for any file since 12 November.
- **Tests:** 2,625 desktop tests; the language has 247 conformance cases.

- **Demo content, merged on 11 November (98cc3564).** Réglages > « Notes de démonstration » > Créer, or `Noteelus --demo` with the app closed, makes 14 notes in French in three coloured containers (Maison, Voyages, Travail) and a root folder « Démarrer ici » (« Bienvenue », « Syntaxe en un coup d'œil » with every element once). A second run adds nothing. The app's window now holds a lock on `database/noteelus.lock`, which `--demo` respects. Created in the owner's data the same evening. Also: « + ligne » under a table is gone (eb42f4ee).

- **Elegant menus and bars, merged on 12 November.** One redesigned menu card for every menu (rules in `docs/design/menus.md`, before and after pictures in `docs/design/menus/`): compact rows on desktop, an inset rounded highlight, muted icons that take the accent when lit, shortcuts at the right, destructive last. Tooltips and icon buttons share one look (`NoteeIconButton`); the « + » after the last tab is a real button; the ◀ ▶ control (previous and next note) is two thin chevrons; the collapsible section is one outlined container; a right click on a note's tab opens Renommer, favourites, Afficher dans l'explorateur, Supprimer.

- **Batch P + 6g, merged on 12 November (70e1ba25 to 4c75ccf4):**
  - **The pane follows the pointer and the wheel without composing the note again** (lot P), with the same pixels. On a note of 93 blocks: the pointer going down it composed 296 blocks again, now none (24 block frames at most); the wheel down to its end composed 3,572 blocks, now 89, each once. What is left is row « P » of « To do next »; `AppWorkMeasureTest` measures each step and `AppWorkLookTest` draws it.
  - **Nothing outside the lock screen answers while the app is locked:** the Mac's title band is an empty band, Cmd+, opens nothing, a dialog or a message of the note is closed, files a picker hands back are dropped, and the note comes back where it was scrolled. On Android, as long as a lock password exists, the window is secure: no picture of the note in Recents, no screenshot.
  - **A picture is cropped and moved in the pane** (6g-3, 6g-4): « Rogner » in its menu shows the whole picture with a frame and eight handles, moved by a drag or the arrows and sized by Shift and the arrows, then Valider (one step of Annuler), Annuler (Esc) or Réinitialiser; a picture dragged by itself goes to another place in the note along the pane's landing line, and a gallery's pictures are reordered by a sideways drag.
  - **The release build walked on the Android emulator** (`docs/android-emulator-report.md`): no crash; the lock screen's colour now reaches under the status bar, whose clock stays readable. What it found is in « Small findings ».

- **Batch B + D + E + G, merged on 12 November (d37fe632 to 1c593ee0):**
  - **What is typed is what is seen** (row « B »): one empty line in the editor is one empty line in the pane, the PDF and the picture (the first between two blocks is the usual gap); the caret goes on an empty line by a click or ↑ ↓, Enter and Backspace there add and take out one, and a moved block leaves the larger gap behind it (spec 4.2, conformance 238 to 247).
  - **Files go into a note** (row « D »): dragged from the Finder or the Explorer onto the editor or the pane, they land on the line shown, consecutive pictures as one mosaic, in one step of Annuler; a picture or files copied are pasted with Cmd+V; the paperclip opens the file picker for any file.
  - **The explorer's rows move by drag and drop** (row « E »): onto a folder or a container, or between two rows to reorder them, with Esc to cancel and a long press on a phone.
  - **A gallery is a mosaic that hides no picture** (row « G »): « Ajouter une image à côté », a picture dragged inside it to reorder, out of it to stand alone or onto it to join, framed in its tile by a double click; a caret before and after a picture; a tall block's handle at its top.
  - **Files dropped on a picture or a gallery join it** (rows D and G together), on the side of the half under the pointer, the accent line showing where; what is no picture goes under it.
  - **The small sweep:** six title sizes, complete French strings, a list's bullet on the first line, no legend without names; on Android the language change keeps Réglages, landscape with the keyboard, the explorer's search, no desktop rows on a phone.

- **Typing speed, merged on 12 November.** A key composes again only the block that changed (40 editor keys: 327 blocks to 48; 10 cell keys: 61 to 10), the note is parsed once per key, a cell reads no table on the main thread, the editor's line numbers are skipped; the same pictures to the byte. Pane items are kept across builds and their functions re-pointed (`PaneItemsKept`, `PaneCalls.kt`); reviewed with 19 mutations, 2,466 tests. Left: the editor's own text paint and relayout on a long note (inside BasicTextField), about 700 composables for the changed block's menu per key. Installers rebuilt the same morning (`dist/`), the Mac one signed locally; the new APK is on the Pixel.

- **The demo on a new installation, 12 November.** The launch that finds no database makes the demo tree and opens « Bienvenue » (desktop `main.kt`, Android `MainApplication`), once: notes thrown away do not come back, and an installation that already has a database gets nothing (Réglages > « Notes de démonstration » stays). The demo's containers and folders now have fixed uuids, as its notes, so two devices that each made theirs hold one tree once on Drive. Not seen on a really new installation yet; the demo already on the owner's Drive has the old random folder ids and would double on a new device.

- **The Pixel findings, merged on 12 November (7bfba44f, 661e0c58).** What the pass on the real Pixel 6a found (`docs/pixel-report.md`), in two lots:
  - **The phone's bars and wording:** the whole long part of the bottom bar opens the drawer, and choosing a note or « Nouvelle » closes it over the note; the pane opens another note at its top; a yes/no field keeps « Oui | Non » whole and fields are spaced evenly; a table wider than the pane fades where it is cut; a graph's categories (bars or a line) keep their labels at a phone's width; the raw editor forces no capital; a picture's size chips sit inside it on touch; « d'anciens fichiers », the formats accepted, dates in the language's format, a success message with a check; a sound played to its end is at rest.
  - **The phone's pane and crop:** Rogner's handles stay clear of Android's Back gesture and Back is Annuler; a tap or a click in any gap between two blocks opens a line there, on the desktop too; « + » > Texte, Titre, Liste and the picture entries stay in the pane on a phone; the view is kept after Back, which acts as Home at the root; the editor's line numbers count the note's lines; a block is dragged with a finger. Drive's sign-in is untouched: the owner's rule holds.

- **Batch M + L + 7, merged on 12 November (1a326e14, 1788cf93, 7a20af66, 875b9b6f, then the fixes of the merge).** Four lots, each reviewed, merged on top of the Pixel lot; pictures to choose from in `docs/design/choices-12-nov/`:
  - **Several rows of the explorer at once** (row « M »): Cmd+click (Ctrl+click), Shift+click and Cmd+A select rows; their menu, Suppr and a drag act on all of them (« Supprimer 5 notes »), Copier, Couper and Coller take them all; on a phone « Sélectionner » in a row's menu starts a mode with a bar (the count, Déplacer, Supprimer, Annuler). Only his hands: a real Cmd+click and drag on the Mac, the phone's mode with a finger.
  - **The lock opens with the system** (row « L (more) »): Réglages > Verrouillage has the switch where the system can verify, and the lock screen asks once its window has the focus, then from « Utiliser Touch ID » or « Utiliser l'empreinte »; the password stays the fallback. Only his hands: Touch ID and the Mac's password prompt, the fingerprint or the code on the phone.
  - **A note's files follow it through Drive** (row « 7 »): pictures, sounds, videos and files go to « Noteelus/Pièces jointes » and come to the other device, the pane saying « Arrive de Google Drive… » meanwhile and « Réessayer » after a failure; two devices at once proven against the fake Drive; Android connects again by itself an account that already authorised the app; the Windows build carries Drive. Only his hands: attachments against the real Google, two real devices, Drive on Windows (round 3 of `docs/WINDOWS-AGENT.md`).
  - **The phone install guide** (row « 7b »): Réglages > « Installer sur mon téléphone » shows a QR code the app draws and serves the `.apk` the desktop app carries, GET only, on the local network, for ten minutes, until the guide closes or the lock falls; on a phone a note first opens on its rendered pane. Only his hands: a real phone scanning the code and installing, and the Mac's question about incoming connections the first time.
  - **Found and fixed at the merge:** ProGuard opened the carried `.apk` as an archive and wrote it again without its signature, so a phone would have refused it: it is now carried as `install/Noteelus.apk.bin`, a test compares it with the built one and the self-test checks its signature; the guide reads the `.apk` and starts its server off the main thread, with a quiet wait; a missing file's block asks Drive once per sync, not each time it is composed; « Se connecter » tapped during Android's quiet attempt connects once the attempt ends; `tools/release.sh mac` or `windows` goes on without the `.apk` when the Android build fails, and its guide says so. The database is unchanged (version 7).

- **Handles per line, merged on 12 November.** Each line of a paragraph and each item of a list moves by its own handle (an item with the items under it; the pointer's left and right choose its indent); what a handle will move is lit before and during the drag; the whole block is taken by a thin grip along its left or by Monter and Descendre; a drop after the note changed under the drag moves nothing (this also closed a stale block drag that main had). Reviewed with a property test (3,958 notes, 98,950 moves) and 16 mutations. Pictures in `docs/design/handles/`. Open for the owner: the grip or a tab above the block (drawn, not built); a one-line paragraph may now be dropped into another paragraph.

- **The small findings, the layout kept, two Windows fixes: merged on 12 November at about 21:40** (d12766ed, c92bf365, c5facf15, 18c54f76, 3d4ce91a, e4539d8d, a3e8b4f9). Ten small findings of the pane and the desktop, what a finger and a small screen needed (touch targets of 44 dp), Android's PDF of real text, Drive's attachments and the phone guide made sturdier; the app reopens in the layout it was closed in and a new installation opens on the rendered pane alone; on Windows a video refused at its opening is tried again and its player lets its file go, and the self-test says « not checked here » behind an antivirus that answers HTTPS itself. Pictures to choose from in `docs/design/choices-12-nov/sweep/` (the size pill, level 6 titles). The usage limit cut the merge agent before its last notes; they were committed on 13 November.

- **Merged on 13 November, night (branch `integration`, then `main`):**
  - **The explorer's panel opens at the screen's rate and the app no longer freezes every 30 s** (the owner: « c'est pas encore ça », most of all the three-lines button). Measured in the REAL window by `Noteelus --perf-run` (`tools/perf-run.sh`, `docs/perf/`): with a long note open the opening went from 296 missed refreshes of 332 frames to 19 of 597. Three causes: the bar composed again at each frame, line numbers measured again at each width, and the full collection Skiko asks for every 30 s (now concurrent: `-XX:+ExplicitGCInvokesConcurrent`, also in both Windows build scripts). Every frame of the animations is byte-identical to before. What is left: the editor wraps the whole note again at each frame while the panel pushes it, 5 to 6 ms a frame; two ways out for the owner to choose, neither built (`docs/perf/after.md`).
  - **The raw editor shows tables with their columns lined up** (the owner chose « colonnes alignées »): on the screen only, the note's text untouched, Réglages can turn it off. The schema stays at 7 (the setting sits in a column the app never used). The review fixed a caret sent to the wrong place by ↑/↓ and what a screen reader was given. Rows with CJK characters or emoji show as typed. Left, with or without tables: a letter then ← in the same frame loses the letter (Compose's own field).
  - **The cipher of encrypted containers, lot K1**: AES-256-GCM with a key per piece, a key file opened by the password or the recovery key and sealed by a mac, a stream for files; 86 tests, 53 mutations caught, a second implementation in Python writing the same bytes, run on Android 7 and 15. Nothing in the app uses it yet. What K2 must know is at the end of `docs/design/encrypted-containers.md`.
  - **On a phone a finger just beside a picture's size pill reaches the picture again** (the pill beside the picture had grown an invisible ring of 4 dp that ate the second tap of a double tap; red since 6d16e778, seen by the full suite only).
  - **Animated GIFs** (the owner: « Noteelus doit aussi être compatible gif »): a `.gif` is a picture like the others (size, align, Rogner on its first frame, a mosaic tile) and plays in the rendered pane; on the desktop by Skia's codec, one frame ahead off the main thread, three kept at most (a 26 MB gif: first frame on screen in 14 ms, +39 MB resident, nothing on the Java heap); on Android 9 and later by the platform's decoder. It plays only on screen with the window focused, is closed off screen and under the lock; a round play/pause with the picture's « ··· »; Réglages > Apparence > « Animer les GIF » (kept in a new settings file outside the database, schema still 7). Exports draw the first frame. The demo note « Lisbonne : le programme » has one (a tram). The review fixed an Android crash at the first pause and a desktop leak, and ran it on the emulator (`docs/design/gif/android/`). The owner chose the button as built, round at the top left (13 November, « c'est bien »); the centred disc is dropped. Still for him: on Android play after pause starts from the first frame; a window without focus pauses the gifs; on a phone the size pill hides much of a small gif while its block is selected. Not run: Android 8, iOS (first frame only there), Windows.
  - **Back and forward between notes, « Insérer », « Dupliquer »**: see rows N and R below for what is built and left.

- **Row R, second part, built and verified on 13 November (branch `worktree-agent-a62a224f8a8c6c563`, to merge):** the right click where the pane shows no block, in a table's cell, at a caret and on a selection (see row R). The review wrote 690 inline writes (a field's value, a formula, code) at every caret and about 6 500 marks on selections in ten kinds of text (a title, a paragraph, a quote of two lines, items with a box or a number, a section's title and its texts, a last paragraph with no line end), with accents, emoji and values, in notes of `\n` and of `\r\n` lines: each stays in its block, shows what was meant, is one step of Annuler, and Rétablir gives the same bytes. Found and fixed: a colour asked from the space before a word already of that colour wrote `:red[:red[rouge]]`, which shows nothing new: a mark that changes no style of what the pane shows is no longer written (toolbar and menu alike); nothing is inserted into a note of a newer Notee whatever asks (it was held by the menus alone); `LinkFieldTest` clicked in the editor before it had drawn the note on a busy machine (1 run of 10 on the branch, 0 of 10 on `main`, the same race in both): it waits for the note. The menus are whole in the smallest window (440 by 480 dp) by its right and bottom edges. `AppWorkMeasureTest` alone counts what `main` counts.

## In progress

State on 13 November at 03:00 (weekly usage 33 % all models before the night's work, which the owner can no longer reset before 17 November; Fable's own bar at 25 %, which he can). Builders stay on Opus, Sonnet and Gemini; the VERIFY of each build and the integrations with real conflicts run on Fable.

**The owner's Antigravity run (12 November 22:25 to 13 November 08:50) is over and the main checkout is clean again.** While the usage limit had stopped my agents he started an Antigravity « teamwork » run in the main checkout; it built, uncommitted, « Dupliquer », a copy of an untitled note named « (copie) », the attachment's fallback link in the theme's colours, the history (row N) and « Insérer » (row R). I copied its work at 01:50 to the branch `antigravity-backlog` for review (merged, see below). It went on until the owner stopped it at 08:50; what it added after my copy (its own fix of the picture pill, which drops « a finger on the pill keeps the block selected »; stress-test scaffolding; its own backlog lines) was read and NOT taken: the pill is already fixed on `main` another way. Its final state is kept whole on the local branch `antigravity-final` (f8eae084, never pushed), its `.agents/` folder is in the Mac's Trash. While it ran it called `gradlew --stop` every few minutes, which killed every other Gradle build: if such a run is alive, builds go with `-Dorg.gradle.daemon.registry.base=<scratch folder>`.

Merged on 13 November at 07:10 after a Fable review that rebuilt much of it (its « gate passed » was false: Esc changed the note, the keys did nothing in mode Rendu, one explorer test was red): the Antigravity run's « Dupliquer », history (row N) and « Insérer » (row R, first part). « Dupliquer » puts the copy last in the folder, as Coller does: the owner may want it right after the original.

Building at 09:15 on 13 November: K2 (branch `worktree-agent-ab5bd4f7f3f299a64`, Opus). The full suite on what is merged: 3,074 of 3,076, the two others pass alone (see « Small findings »); the self-test passes, 32 lines. The worktree `integration` is gone: everything is on `main` again.

Next to launch: K2 (the vault: storage and the lock; the schema changes, so local notes start empty: tell the owner first), then K3 to K6; row 8 (installers with everything in) as soon as the two reviews above are merged.

Waiting on the owner, none blocking: the back arrow's place, a second Mac binding for back and forward, a phone's Back on every note or only links, the copy's place after « Dupliquer »; the two ways to remove what is left of the explorer's lag; the size pill and the level 6 titles (`docs/design/choices-12-nov/sweep/`); the explorer toolbar's spacing, A or B; the explorer selection's look; the whole-block grip or a tab above the block; whether the Mac-built Windows installer may be attached to a release of the private repository; Windows Hello; a date field in the language. On his PC: the Windows agent must pull, build again, count ten self-test runs and do « my first five » of `docs/WINDOWS-AGENT.md`.

How to resume after a break: FIRST `git status` in the main checkout and look for `.agents/teamwork/` (another Antigravity run); `git fetch` and read `docs/windows-report.md` for what is new; `git worktree list` for the branches above, each merged into `integration` only after its review says so; the full suite and `tools/self-test.sh` there; push with `git push origin integration:main`; then `tools/release.sh all`, the Intel installer with `NOTEELUS_JDK`, the app copied to /Applications and the APK to the Pixel if it is plugged in (lock it after).

## To do next

The order puts first what needs the owner's hands, so that his part is never what the week waits for.

| Batch | Content | What the owner does |
|---|---|---|
| 6b | A real-text PDF on Android. | tries it |
| P | **What is left of a faster app** (measured on 12 November by `AppWorkMeasureTest`; the same rule: nothing seen may change): every visible block of the pane is composed again at each key typed in it, about 2 ms; the note is parsed twice per key, off the main thread; three small table parses run on the main thread for each key typed in a cell. | says where he feels it most |
| L (Windows) | **Windows Hello** to open the lock: reached only through WinRT, not cleanly from JNA, so Windows keeps the password alone. | says if he wants it |
| 7 (more) | Done 12 November: an upload goes in pieces of 8 MiB read from the disk as they go (Drive's resumable upload), a piece Drive failed on is sent again from where Drive stopped, and a cut upload starts again at the next pass with nothing left on Drive. Adding a file in the app still reads it whole, as before. | nothing |
| 7b (more) | The guide ends with « Connectez-vous à Google Drive sur le téléphone pour retrouver vos notes » when this computer is connected to Drive (built 12 November, pictures `docs/design/drive-files/guide-drive-step-*.png`). The « par câble USB » way when adb is there is not built. | says if he wants the USB way |
| R | *(FIRST PART MERGED 13 November: « Insérer » in a block's menu (right click, long press) and in the « + », one list of 13 entries written by the toolbar's own functions, under the block, one Annuler step, the caret in the pane when it is alone; a test stops compiling if the toolbar gains a button the list lacks; the editor's bottom bar is already absent when only the pane shows. SECOND PART BUILT AND VERIFIED 13 November, on its branch until merged: a right click (a long press on a phone) in a gap, under the last block or on a note with no block opens the same list and writes there; a table's cells offer the table's « Insérer »; with the caret in a text being typed in: Lien, Formule (`${…}`, asked in a card), Valeur d'un champ (`$name`, or `${name}` before a letter), Code (the word at the caret), Lier une note, then Coller; with text selected: the toolbar's marks as a row of icon buttons, CHOSEN BY THE OWNER on 13 November (« la rangée d'icônes -> c bien », the alternative with eight entries is dropped), Couleur Texte, Couper, Copier, Coller; then the block's own entries. One Annuler step each, nothing in a note of a newer Notee. LEFT, what the editor's bar still does that the pane cannot: the call-outs, the graphs and the fields by kind and an api box in « Insérer » (today one entry each, set once written); the marks with a finger (a phone keeps the system's own bar over a selection) and in a table's cells; turning the caret's line into a title, a list or a quote in place (the pane inserts a new block, a title has its « Niveau »); the buttons Annuler and Rétablir (the keys only in the pane). And: Annuler after Couper gives the words back with the caret before them, not selected again (the pane keeps no selection for Annuler, from the keys either); « Effacer » clears the whole lines the selection touches, as the toolbar's button does; in a call-out typed in its title, a right click on its text offers the title's entries. The owner still has to say what becomes of the editor's bottom bar. Pictures `docs/design/history-and-insert/insert-*`.)* **In the rendered pane, everything is added by a right click** (the owner, 12 November evening: « en mode pretty, il faudra pouvoir ajouter les éléments via clic droit, ce qui remplacerait la barre basse de l'éditeur »). A right click (a long press on a phone) anywhere in the pane opens the app's menu with « Insérer » and, under it, EVERYTHING the editor's bottom toolbar can write: text, the titles by level, the three lists, quote, the call-outs by kind, code, table, the graphs by kind, the fields by type, a formula, a picture or media, an attached file, a link to a note, a link, a collapsible section, a divider, an api box. Where: on a gap, there; on a block, under it; with the caret in a text, inline things (a link, a formula, a field's value) at the caret. With text selected the menu starts with the formatting the toolbar has (bold, italic, underline, strikethrough, highlight, code, colour, link) and Couper, Copier, Coller; then the block's own entries as today (Monter, Descendre, Supprimer). The « + » between blocks stays and opens the same « Insérer » list. A test proves the menu offers every element the toolbar does, so that neither falls behind. Then the pane needs no toolbar: say what becomes of the editor's bottom bar when only the pane shows. After the small-findings batch, which is in the pane's files. Opus. | tries it |
| K | **A container can be encrypted and locked**, with its own icon when it is (the owner, 12 November evening: « on peut lock l'app au global mais il faut pouvoir chiffrer/lock aussi un conteneur »). His four answers the same evening: (1) real encryption with a RECOVERY KEY shown at creation: without the password or that key the notes are lost, nobody can read them; (2) locked, a container shows only its name and its padlock: nothing of what it holds, no title, no folder, nothing in the search; (3) on Google Drive its notes are encrypted too, their names and their attachments included; (4) one password per container. The design is written (`docs/design/encrypted-containers.md`, six lots K1 to K6, about 43 h) and his further answers of 22:00 are at its end: locks after 5 minutes away, Touch ID and the fingerprint may open a container as a per-device opt-in (weaker on the Mac, said in the dialog), a note may be exported in clear with a warning; the icon is a padlock on the box, to redraw more legibly (he is choosing among three). K1 (the cipher) is merged (13 November); K2 is next, then the build with a heavy review: it touches the database (a new schema: local notes start empty), the repository, the explorer, the search, links, exports and Drive sync. Opus. | chooses the icon, then tries it |
| N | *(MERGED 13 November: a history of every way a note opens, 50 deep, in the session; Cmd+[ and Cmd+] on the Mac, Alt+← and → on Windows, the mouse's back and forward buttons, taken at the window, nothing under the lock, listed in Réglages; a phone's Back walks the notes before leaving the app; Esc never changes the note; the way back shows only on the note a link led to. LEFT for the owner: the arrow's place (« ← Bienvenue » on a line, wired, or the arrow alone in the band: `docs/design/history-and-insert/back-*`); a second Mac binding, since [ is Option+Shift+5 on his AZERTY keyboard and Cmd+[ may be out of reach (Cmd+Option+← / →?); whether a phone's Back walks every note or only links. Also left: the pane comes back at the note's top, not at the link.)* **Going back after following a link between notes** (the owner, 12 November: « Bienvenue » opens the example notes, but nothing brings one back). The demo notes now end with a link to « Bienvenue »; the app itself still has no way back: a history of the notes opened in the session, with « Précédent » and « Suivant » (Cmd+[ and Cmd+], Alt+← and → on Windows, the mouse's back button, the phone's Back gesture before it leaves the note), and a quiet back arrow shown in the rendered pane after a link was followed. Looks: pictures first. Opus or Sonnet. | chooses the arrow's place from pictures |
| V | **Dictating a note by voice** (the owner, 13 November: « une possibilité de dicter à la voix une note »). Nothing built, nothing designed. To settle first: what turns the voice into text on each system (Android's own recogniser, on the device where the phone has it; the Mac's and Windows' dictation, which may already type into the editor and is to try; or a recording sent to a service with one of the keys of Réglages, which leaves the device), whether the words go in at the caret as they are heard or once the dictation ends, the language (French and English at least), punctuation and line breaks said aloud, where the button is (the editor's bar, the pane, the phone first), and what an encrypted container allows (nothing of it may leave the device unless he says so). The microphone permission exists already for recordings. | says where he would dictate (phone, Mac, both) and whether the sound may leave the device |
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

## Decisions of the owner, 13 November: making the app public

- **The app will be open source** (his words: « l'app sera opensource »). Not chosen yet: the licence, and when the repository `MattAzerty/Noteelus` stops being private.
- **Pay what you want** (« pay what u want »): free to download, no account, no subscription. Not chosen yet: where the payment goes through.

- **An iPhone app too** (« je veux aussi faire une app iphone »). This replaces the decision of 10 November (Mac, Android and Windows, no iPhone). Today iOS only compiles: nothing of it was ever run. What it needs, none of it started: the iOS actuals that are stubs today (to list first: files, Drive sign-in, keychain, lock with Face ID, pictures, sounds, videos, GIFs, share and import); a pass on a simulator, then on a real iPhone; the Apple developer account (the same one as for signing the Mac's installer, 99 $ a year); TestFlight, then the App Store and its review. Not chosen yet: before or after the public launch, and whether the iPad is in.

- **A first release that costs nothing**: no certificate, no developer account. So the installers stay unsigned (the page needs an illustrated guide for the Mac's and Windows' warnings and for installing the APK), no Google Play, no App Store yet. Downloads on GitHub Releases, the page on GitHub Pages, « belle page, facile à comprendre ».
- **Payments through Ko-fi** (« kofi oui »): a link on the page and in the app. The account is his to create.
- **The licence that protects the app most** (his words): so AGPL-3.0, advised and not yet confirmed by name. Whoever distributes a modified version, or runs one as an online service, must publish its source under the same licence. The name and the logo are not covered by a licence: the README says they are not to be reused for a fork. An outside contributor signs an agreement, so that the owner can still publish on the App Store himself.
- **To check first, it can block the release**: which Drive access the app asks for. With the files it creates only, Google's verification is free; with the whole Drive, Google asks for a paid audit. Without verification, 100 users at most and a warning screen.

- **Bridges to an AI that cost the owner nothing** (asked on 13 November: people use the subscription they already pay, no API key of his; « ajoute ça au backlog »). Advised order, none of it started:
  1. **« Envoyer à l'IA »**, for the first release: a button that opens Claude or ChatGPT with the note in the question (a pre-filled link on desktop, the share sheet on Android). The way back is copy and paste.
  2. **An MCP server in the desktop app**, for the release after: search, read a note, create, modify, read a field or a table. The user plugs it into the assistant he pays for (Claude Desktop, Claude Code, Codex, Gemini CLI for a local server; ChatGPT with a local server is to check when building). Desktop only.
  3. Later, if asked for: a mirror folder of the notes as `.md` files that any agent can read and write (to build, with its conflicts); a local model through Ollama; the user's own API key is already in Réglages.
  - **A zone of the app where the AI works on the notes** (the owner, 13 November: « il faudrait que l'ia ait une zone pour interagir avec les notes, apporter des précisions, enrichir, corriger certains mots »). Advised, not designed, no picture yet: a panel beside the note where one asks (clarify, enrich, correct, shorten, translate) about the selection or the whole note; the answer comes as a proposal shown against the text, accepted or refused piece by piece, one Annuler step, never written without a yes. The engine behind it is the open point: a subscription cannot be used inside the app (see « Never » below), so the panel runs on a local model (Ollama) or on the user's own API key, and the subscription goes through the MCP server from the assistant's own app, with the same actions. Whether the panel can run on a subscription was read on 13 November, below.
  - **What each provider allows a third-party app, read on 13 November 2026 (official pages unless said; to read again before building, these rules moved three times this year):**
    - **ChatGPT (Plus, Pro): yes, the cleanest way.** « Sign in with ChatGPT » lets an open-source, locally hosted app use the user's plan for its AI requests (`developers.openai.com/siwc`, « token sharing, open source »). No fee, no approval and no client secret for such an app: it registers itself at the first sign-in, the sign-in goes through OpenAI's own page with a redirect to `127.0.0.1`, and the requests go to the Responses API, text, pictures and files, streamed, `store: false`. What is used counts in the user's plan, and he can cap each app in his ChatGPT settings. A paid or hosted app is a limited trial with partners (a form). It is a preview: no audio, no hosted tools, the app renews its own token. It gives no access to his ChatGPT conversations. Fits Noteelus as planned (open source, local, free). Not read: whether a phone app can use it (the page speaks of desktop and terminal tools).
    - **Claude (Pro, Max): yes, but only by running Anthropic's own program.** `code.claude.com/docs/en/legal-and-compliance`: a third-party app may NOT offer Claude.ai login, nor keep or pass on a subscription's tokens, and a product built on the Agent SDK uses an API key. But a product may install or run Claude Code, unmodified, and the end user signs in to it with his own subscription through Anthropic's own flow; the product must not pay for, resell or pass on the usage, must not hide any of its sign-in methods, accepts the Commercial Terms, and may say in plain text that it « runs Claude Code » without using the name or logo in a feature's name. So: Noteelus starts the `claude` program the user installed (or through the Agent Client Protocol, the open standard by which Zed runs Claude Code, Codex and Gemini CLI as separate programs), gives it the note and the request, and shows what comes back. Desktop only. Before shipping it, one question to Anthropic's contact named on that page is cheap and settles it.
    - **Gemini (AI Pro, Ultra): no.** Gemini CLI's terms call the use of its Google sign-in by third-party software a violation, and users report suspended accounts. For Gemini: the user's own API key (it has a free tier), nothing else.
    - **MCP from the assistant's own app:** Claude Desktop, Claude Code, Codex and Gemini CLI start a local MCP server. ChatGPT does not start a local one: it connects to servers reachable over HTTPS only, in a developer mode (secondary sources, which disagree on the plans that have it). So for ChatGPT users the way is « Sign in with ChatGPT » in the panel, not MCP.
  - **So the panel's engines, in the order advised:** ChatGPT sign-in first (one button, no install, most subscribers), then Claude through the installed Claude Code, a local model (Ollama) and the user's own API key for everyone else. The panel is built once and the engine is a setting. Phones: only the API key and « Envoyer à l'IA » are sure today.
  - **Never**: a sign-in to the user's Claude or ChatGPT account inside Noteelus to use the subscription as an API. The providers keep it for their own apps and may block the accounts.
  - **To decide with the owner** (advised, not confirmed): encrypted containers are invisible to an AI by default, allowed container by container, and nothing is reachable while the app is locked. What an AI reads leaves the device.

To do before the app is shown to the public, none of it started, in the order of what takes longest:

1. **Google's verification of the Drive access** (the OAuth client): until then Google limits the number of users and shows a warning screen. Weeks. Needs a privacy page first.
2. **Signed installers**: an Apple developer account (99 $ a year) for the Mac's `.pkg`, a certificate or the Microsoft Store for Windows. Today they are unsigned and both systems warn a stranger away.
3. **Google Play** for Android (25 $ once); an APK to download is not for the public.
4. **Before the repository opens**: choose the licence and add `LICENSE`; go through the git history for anything that must not be public (the Desktop client secret was never committed, to check again all the same; the owner's email, his test notes, `docs/windows-report.md`); `THIRD_PARTY_NOTICES.md` up to date; a README for a stranger.
5. **A web page**: one sentence, a 30-second video, three pictures, the downloads, the privacy page. Say plainly where the iPhone app stands (coming, or there).
6. **The angle advised** (the owner has not confirmed it): notes encrypted per container, kept on the user's own Drive with no server and no account, in a text format readable without the app; the formulas and fields as what keeps people.
7. **Where to launch, in this order**: a French-speaking post first for ten real users (Korben, Next, LinuxFr, Reddit), then r/PKMS, r/NoteTaking, r/privacy, r/selfhosted, r/opensource; « Show HN » once the installers are signed; Product Hunt last, once the page and the video are ready.

## Installers

**Two Mac installers since 12 November** (the owner asked for Intel and Apple silicon): `dist/Noteelus-<version>-mac-apple-silicon.pkg` from `tools/release.sh mac`, and `-mac-intel.pkg` from the same command with `NOTEELUS_JDK=tools/installer/cache/corretto-21.0.6-macos-x64/amazon-corretto-21.jdk/Contents/Home`. There is no single app for both: the Java runtime inside is built for one processor. The Intel build runs the whole Gradle build on an Intel Java through Rosetta (the owner installed Rosetta himself), so the drawing and video libraries are picked for Intel by themselves, and its self-test runs under Rosetta (every check passed: 27 of 27 then; the self-test has 30 checks since, all to pass on both). Two traps met: Gradle keeps the Java runtime of the other processor (`tools/self-test.sh` now throws it away when the processor changed), and androidx.sqlite's bundled driver has no Intel Mac library since 2.7.0, so the Intel build adds the one of 2.6.2 (`macIntelSqlite` in `composeApp/build.gradle.kts`; the same native method table; the self-test opens a database with it). After an Intel build the build folder holds the Intel app: run `tools/self-test.sh` again before updating the owner's Apple silicon app. Never run on a real Intel Mac.

**Local signature on the Mac (12 November, the owner's yes).** Every Mac build is signed by `tools/signing/sign-mac.sh` with a self-signed certificate « Noteelus Local Signing » kept in `~/.noteelus/signing/` (its own keychain file and password, made on first use, never in git; the login keychain and its search list are untouched). Why: the Keychain gives the Google sign-in back only to the program that stored it, and an unsigned app was another program at each build, so each update asked for the session's password. Signed with one certificate, every build has the same designated requirement. `tools/self-test.sh` signs the app it tests; `tools/release.sh mac` puts Gradle's installer together again around the signed app (pkgbuild and productbuild with Gradle's own scripts, pictures and Distribution), since jpackage signs ad hoc again. It is not Apple's signature: Gatekeeper still says the developer is not identified. Not yet seen: an update of the installed app that asks nothing (the first signed build asks once, or the owner signs out of Drive and in again); the rebuilt `.pkg` run through the Installer. Lose `~/.noteelus/signing` and the next build asks once more.

- `tools/release.sh` builds them into `dist/` (not in git): `mac`, `android`, `windows` or all three.
- **Sizes on 11 November, after shrinking** (the owner asked for a smaller installer and for minification): Windows 54 MB (was 122), Mac 83 MB (was 115), Android 8.7 MB (was 26).
- **What makes them smaller:**
  - the released code is shrunk: ProGuard on the desktop (`composeApp/proguard-desktop.pro`), R8 on Android (`androidApp/proguard-rules.pro`). Names are not scrambled, so an error report still reads like the source;
  - the Java runtime only holds the modules listed in `tools/installer/runtime-modules.txt`, which says why each one is there. **A feature that needs a module missing from that file fails only when it is used: add the module there**;
  - on Windows the runtime is left uncompressed for the installer to compress, and the Mac and Linux native libraries are taken out of the jars.
- **The desktop app checks itself: `Noteelus --self-test [report-file]`.** No window opens and the notes are never touched: it works in a temporary folder. It runs 30 checks through the app's real code (the Java modules, the database, a note with every construct with undo and redo, the pane drawn in English, French and the dark theme, the whole app drawn off screen with Réglages and the keys dialog, the JPG, PDF, zip and import, an api box against a local server, HTTPS, the key store, the file dialog's library, sound, a video, French dates, charsets, preferences, Drive and the lock kept out, Drive's sign-in parts, the Mac's system unlock bridge, whether the app carries the phone's signed `.apk` and its size, the demo notes, and the temporary folder removed), writes one line each (`OK` or `FAIL` with the error) and ends with `SELF-TEST PASSED` or `FAILED`.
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

- 12 November: Amazon Corretto 21.0.6.7.1 for macOS x64, `https://corretto.aws/downloads/resources/21.0.6.7.1/amazon-corretto-21.0.6.7.1-macosx-x64.tar.gz`, 193 MB, SHA-256 `d444621a84ce91a314ac54525a2efa410b660e03c26b9895e83da2f76e0c5db5`, signed by Amazon (Developer ID 94KV3E626L), into `tools/installer/cache/` (git-ignored), to build the Intel Mac app. androidx.sqlite:sqlite-bundled-jvm 2.6.2 from Google's Maven, through Gradle, for its Intel Mac library.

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

- **On Android and iOS the PDF is still pictures of pages**, with no selectable text: the route tried on Android cannot work as written (Compose refuses to draw the note again on the PDF's page after its frame). It needs the note recorded while it is drawn, tried on the Pixel.
- **On the desktop the audio player plays wav, aif, aiff and au only.** Any other sound (m4a, mp3) opens in the system's player, and a tooltip says so.
- **Windows's key store has never run on Windows:** the keys of the api boxes and the Drive sign-in are kept there with Windows's own data protection (`WindowsNoteeKeyStore`, built on 11 November, and the self-test's « Windows data protection » check), tried on the Mac against a fake only. `docs/WINDOWS-AGENT.md` asks for it.
- **Gemini's best model (Argon) is out of quota until about 15 November.** Until then Gemini work runs on 3.8 Flash, which needs more precise briefs.

## Small findings, to fix in one sweep

**From the review of row R (13 November):**
- The toolbar's marks in the EDITOR still nest a mark in itself in two cases (`notee/format/InlineMarks.kt`): a colour, the highlight or the underline when the selection starts on the space before a word that already has it (`:red[:red[rouge]]`), and bold on a word inside a bold (`**a ***b*** c**`). Harmless on screen, junk in the note, and the word is not un-bolded as the owner would expect. The pane no longer writes them: it writes nothing there.
- A quote of several lines in a note of `\r\n` lines shows its `\r` in the text the pane types in (the caret can stand between `\r` and `\n`). Not new.
- At 440 dp a sub-menu opened by the window's right edge (« Valeur d'un champ », « Insérer ») is drawn over the entry that opened it. Not cut, but the parent's word is hidden.
- Off screen, the pointer over the menu of a text typed in still lights the handle of the block behind it (that menu takes no focus). A click on an entry stays the menu's. To look at in the real window.
- `PaneKeptAcrossABuildTest.aMenuLeftOpenWhileTheEditorMovesItsBlockWritesWhereTheBlockIsNow` failed in the full suite of 13 November and once among four classes (`List is empty` at its line 122), and passes alone three times of three: it waits for the text the pane was built from, which is told before the items reach the pane, then reads the items at once. Wait for the title's item.
- `PaneInsertTest.aLongPressOffersItToAFinger` failed once among four classes run together (the list of the titles' family did not open in 3 s) and passed the next time.

**From the Windows PC, round 1 on a build made there from the Mac's recipe (12 November, `docs/windows-report.md`):** it installs, starts, shows the Noteelus icon everywhere Windows reads it, updates over itself, uninstalls. To fix or to learn: the self-test's « api box against a local server » fails every time there (Avast answering in the place of the local HTTPS server is the suspect: waiting for the certificate the client saw); `video` and `demo content` fail now and then with `ERROR_MEDIA_INVALID` and leave the `.mp4` in the temporary folder (open the video again after a short wait, let the player go before deleting its file); Java refuses HTTPS behind an antivirus that re-signs it (being fixed: Windows's store trusted too); the title bar's icon is not the shape of the `.ico` (the owner: « p'tit souci sur l'icône », to choose from pictures); the installer's text named a button Windows calls otherwise (fixed in `noteelus.nsi`); 513 MB a minute after the start; two `Noteelus.exe` processes (the launcher and its Java).

**Second pass on the real Pixel 6a (12 November evening, `docs/pixel-report-2.md`): 12 of 13 points work, no crash.** Rendered pane first, the bottom bar and the drawer, the crop clear of the Back gesture (a real edge swipe cancels it and stays in the app), a tap in a gap, the line and item handles and the grip with injected touches, the explorer's selection mode, the system-unlock switch and its prompt (cancelled, never verified), the blank Recents card, sound and video stopping with their note. Frames: scroll p99 18 ms, typing in the pane p99 10 ms, a line dragged p99 12 ms, cold start 348 ms. Still to fix: the message shown over Réglages sits at the TOP, tall, over the title and the close button (only the main screen's was moved down); autocorrect and capitals still act (SwiftKey); the size chips cover a video's controls, so a tap meant for Lire changes its size; Back in the raw editor with the keyboard down leaves the app; a line dropped after the last line of its paragraph becomes its own paragraph with the same landing line as between two lines; in selection mode the first row is blue and the added ones grey; « + » > Titre writes the literal word « Titre ».

- **Seen on the real Pixel after a fresh install (12 November 13:35):** the first launch made the demo and opened « Bienvenue » (cold start 314 ms, no crash), but in the RAW editor: a new user's first sight is the note's markup. On a phone the first launch should show the rendered pane of « Bienvenue » (and probably any note opened from the explorer should open rendered by default there). Done in batch M + L + 7: a phone opens a note on its rendered pane.

- **Moving by the handle, what the owner meant (12 November):** « les lignes ne se déplaçaient pas tant que ça, rien ne bougeait vraiment, certaines parties semblaient packées de manière invisible ». The drag works on whole blocks, and nothing shows what a block is: a paragraph of several lines is one block, a whole list is one block, so a line he drags does not move by itself. To build after his answer: show the extent of what will move when the handle is hovered and during the drag; a handle per list item and, if he says so, per line of a paragraph, each moving one line of the note.
- **The desktop's left action bar and the app's icon, 12 November.** The owner chose both from pictures shown in the conversation, after a first restyle of the bar built without asking was undone at his word: for looks, show examples BEFORE touching the code. The bar: each GROUP of actions in one card (« groupes en cartes »), after tiles (« pastilles ») tried on the real app and not liked. The icon: his hashtag on a tilted sheet of paper with a folded corner (« G1 »), `branding/icon-square.svg` and `icon-macos.svg`; `tools/installer/make_icns.py` makes the Mac, window and iOS pictures, `make_ico.py` the Windows one, the Android layers are drawn by hand from the same box.

**Found on the real Pixel 6a (12 November, `docs/pixel-report.md`), still open after the Pixel lot:** the fields' names stay large capitals (finding 18, the gaps are even now); an export prints a video's round play mark, as built (17); the lock dialog shows the Drive address in clear (19); landscape, a pinch and a real finger on a block's handle were not tried. Drive keeps the owner's rule (« si déjà autorisé, parfait »): an account that already authorised Noteelus connects again by itself, only a never authorised one needs « Se connecter ».

Left by the reviews of batch M + L + 7 and its merge (12 November):
- Fixed 12 November: the guide's server listens on the local network address its QR code names and on nothing else; its path is random and it lives ten minutes.
- The first guide opened may make macOS ask whether Noteelus accepts incoming connections: never seen, the app being signed locally.
- BiometricPrompt and the FragmentActivity that MainActivity became have never run, on the emulator or the phone; R8 kept the release building with no rule added.
- `AndroidDriveAuth.reconnectQuietly` and its turn with « Se connecter » are tested through `SignInTurns` only, never on a phone.
- Each start and end of a file coming from Drive reads the note again once (no block is composed again for it).
- A file two devices sent at once stays twice on Drive: every device takes the oldest copy (by its id when both have the same time), a third one too, and nothing is moved or deleted. Done on purpose: sync never deletes on Drive, and a device that took the other copy before the first one showed in Drive's listing may still be reading it (`oldestCopies` in `DriveAttachments.kt`).
- The explorer's selection on a phone was tried with a simulated finger only.

Left by the reviews of the Pixel lot (12 November):
- A tap on a note row sending CloseDrawer to the phone's drawer has no test.
- The phone's toast, moved to the bottom, was never seen on a phone.
- `hasEnded` takes a sound as ended within 50 ms of its length: one that a player stops further short is not seen as ended.
- Dates follow the device's language, not the app's.
- « + » > Titre on a phone leaves the caret after the word instead of selecting it.
- Back at the root acts as Home, so Android's predictive back animation no longer plays there.
- The crop's gesture exclusion was never tried against a real edge swipe.
- On a phone the block's grip sits next to the crop's top-left handle.
- SwiftKey may still autocorrect in the raw editor, which asks it off: to try on the phone.

Fixed in the sweep of 12 November: the .md import under the lock, the picture controls test's wait, the French strings (and a names test), a list's bullet on the first line, a graph's empty legend and its y ticks at a small height, the six title sizes, and on Android the language change, landscape with the keyboard, the explorer's search, the desktop rows of Réglages, the Drive row, three French typos. What is left of the emulator's findings is in `docs/android-emulator-report.md` (pictures, touch targets, menus under the status bar, the unlock button, Gboard's autocorrect to try on a phone).

- `ExplorerSortTest.dateShowsTheNewestCreatedFirst` failed once in a loaded run of 924 tests and passes alone (12 November). Not an order: the Date sort already puts the higher id first between twins, and the test's three notes have different dates, so it was a wait running out under load. `PictureControlsTest.nothingShowsAtRestAndAllShowsUnderThePointer` did the same once in the run of 2,316 (12 November): its last wait draws frames without moving the clock.

Left by the reviews of batch B + D + E + G (12 November):
- The pane takes file drops only between top-level blocks, not inside a section (a picture or a gallery in a section does take them).
- A picture pasted with the focus in the pane goes after the focused block, not at its caret.
- On Android a picture is not pasted: left out of lot D.
- During a drag in the explorer the editor loses the focus until it is clicked.
- The size pill under a hovered picture takes the click meant for the gap under it.
- On a phone a portrait as the large picture of a mosaic shows as a thin band.
- Gboard still autocorrects in the raw editor, although the field asks for no suggestions.
- Touch targets under 44 dp are left.
- Level 6 titles look like body text: they are the body's size.
- Cmd+Z after typing on an empty line of the pane drops the caret.
- A picture pasted or added with Média on the empty line right above a paragraph is written on that line with no empty line under it, and joins that paragraph, as in the editor (a table stays a block of its own).

Found on the Android emulator (12 November), by weight (`docs/android-emulator-report.md`):
- A Petit picture is mostly covered by its « ··· » and its grip, and Petit | Moyen | Grand float over the next block.
- Touch targets under 48 dp wide: a table row's grip (6 dp), a column's grip (4 dp high), the colour dots (25 dp).
- Menus start a few pixels under the status bar.
- With the wrong-password line shown, the unlock button sits at the keyboard's edge.

Found while writing the demo notes (11 November):
- No date field exists in the language (`-date`): the demo could not show one.

- A bar graph drew its first bars over the y axis and its labels and cut the last one, most visibly in a narrow pane (the owner, 11 November). Fixed: the x axis of bars has half a step of room on each side. Other things to check at narrow widths: the legend, long x labels, a pie's labels.
- **From batch 5a's checks:**
  - In the dark theme a menu is nearly the colour of what is behind it and stands out by its shadow only; a thin border would have to go on the toolbar's menu too.
  - In a table, a right click on another cell than the focused one can offer Coller, which then pastes into the focused cell. A cell's menu is its row's menu, so « Modifier dans l'éditeur » is only on the caption and the item's edge.
  - A focused cell at a corner of the table, and the caption's ring, are slightly cut or square against the table's rounded corners.
  - Typing in a paragraph: once one mark of a burst needs a `\`, every punctuation mark typed in that burst gets one (`\- à voir\, puis \(demain\)\.`), which reads the same in the pane and is noisier in the editor. A key typed right after Annuler can be lost. After Enter twice, the two paragraphs share one field until the focus leaves, then the text below moves up by about 8 px.
  - If the note changes during a drag (a Drive sync), another block may move; nothing is lost and Annuler works. The + and the handle are small for a finger.
  - « Texte » in the + menu writes an empty line and opens the editor there, since it was built before paragraphs were editable in the pane: it should now put the caret in the pane.
- **From batch 4's checks:**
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
- The legend typed in the Média dialog is saved but not used: the attachment's label is the file's name.
- If another note is opened while files are being saved, nothing is written and no message says so.
- A paste whose target folder was deleted says « Veuillez sélectionner un dossier », which reads a little wrong.
- The keys dialog's placeholder text is a little pale (contrast 4.0 to 1).
- A title that holds marks (bold, a colour) may be sized slightly off in a narrow pane, since the fit is measured on its plain text.
- The Code button, with the cursor just before `` `a` `` at the start of a line, writes three backticks.
- A click on the Mac title bar's pin can nudge the window, and a double click on it zooms the window.
- A key is bound to a host, not to a host and a port.
- Refreshing an api on a schedule (`{every=1h}`) is in the spec for later and not built.

- On the desktop, when a picture's size pill has no room beside the pictures and goes inside them, its 4 dp mouse margin still covers the pictures.
- On a phone the size pill covers the lower middle of a two-tile mosaic and the first tap of a double tap is what shows it: the second tap probably lands on Petit, Moyen or Grand and resizes instead of framing. Worked out from the layout, not run.
- A letter then plain ← in the same frame loses the letter, and repeated plain arrows in one frame collapse to one: Compose's own text field, seen while reviewing the editor's tables.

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
| 13 Nov, 01:25, after the 5-hour limit cut four agents at 21:57 | 33 % | Fable alone: 25 %. The limit cut the merge agent, three reviews and wasted their warm context: the rule « never launch above 85 % of the 5-hour window » was not applied. |
| 10 Nov, 22:15, batches 1 and 2 just launched | 8 % | includes the merge of the two branches |
| 10 Nov, 23:50, batches 1 and 2 merged | 11 % | the two batches cost about 3 % of the week together, well under their share |
| 11 Nov, 12:40, batches 5a and 6a merged, 5b building | 42 % | Fable alone: 29 %. **Too fast**: 17 % in five hours, with two batches of eight Opus agents and a long main session. From here: one batch at a time, Sonnet and Gemini for what is not risky, lighter checks (one run, 5 mutations) except on what writes notes or syncs |
| 11 Nov, 07:45, batches 3 and 4 merged, 5a and 6a building | 25 % | Fable alone: 17 %. Batches 3 and 4, the self-test and the installers cost about 11 % of the week together |
| 11 Nov, 04:30, batches 3 and 4 building, installers done | 14 % | Fable alone: 9 %. The owner reports that the weekly allowance was reset: 86 % of the week is left for 6 days, so batches may spend more on checks and run two at a time |

## Choices made without asking the owner

- **Menus (12 November).** Icons are grey at rest and take the accent under the pointer (they were all accent); one line in `NoteeMenuItem` to go back. The « + » after the last tab still shows only when the pointer comes there. The tab's menu has no Fermer entries and no middle click: a tab is a note of the open folder and the app has no notion of closing one; no Dupliquer either, the app cannot duplicate a note yet.
- **Pictures (12 November).** A long press of the mouse on a picture no longer opens its menu: the press starts a move, and a right click opens the menu. On a phone, a long press that does not move opens the menu when the finger lifts.
- A picture that shares a paragraph with text moves with that paragraph. Réinitialiser in the crop mode takes out the crop only; the size and the turn stay.
- **The lock (12 November).** While locked, the Mac's title band hides the padlock and the pin too, not only Drive's warning. With a lock password, Android blocks screenshots as well as the Recents picture: one flag does both.
- **Batch B + D + E + G (12 November):**
  - No empty line and one empty line between two blocks look the same, the usual gap; only each further one adds a line's height.
  - Empty lines at the very end of a note push nothing.
  - An empty line between two items of a list makes two lists.
  - ↑ and ↓ at a text's start or end now go to the nearest text above or under, a code block included.
  - Under the Nom or Date sort, a drop between two rows of the explorer switches it to the manual order.
  - A note cannot be dropped on the explorer's root: a note is never at the root.
  - The first picture of a mosaic is the large one; their proportions choose the arrangement.
  - A mosaic narrower than 480 points uses the phone's layouts on the desktop too.
  - A drop of files is all or nothing: one file that cannot be read keeps them all out, with a message.
  - Title sizes are 40, 28, 24, 20, 16 and 14 sp for levels 1 to 6.
  - Next to a picture the caret goes on the empty lines the note has there; a line is opened only where it has none.
  - Files dropped above a block land under the empty lines over it, one empty line above the block; under the last block, right under it.
  - Files dropped on a picture join its gallery on the side of the half under the pointer; what is no picture goes under its block. A picture alone takes files, not a picture dragged onto it, which moves its block.
  - A picture that joins a mosaic leaves the larger gap around it behind, as a moved block does.
- **The Pixel lot (12 November):**
  - A tap or a click in any gap between two blocks opens a line there, on the desktop too, not only next to a picture; where the note has empty lines there, the caret goes on them.
  - The pane opens at its top for every note opened, one opened again included: no note keeps its own scroll. A tap on the note already open, or the lock, leaves the pane where it is.
  - The phone's toast moved to the bottom of the screen, where it covers no title or close button.
  - At a phone's width a graph's category labels (bars or a line, up to eight) go on two lines, or slant when a word does not fit, instead of dropping some.
  - In crop mode on a phone the picture stands in from both sides of the screen (about 77 % of its width), out of Android's Back gesture.
- **Batch M + L + 7 (12 November):**
  - Cmd+A takes what the last clicked folder holds, or the rows beside the last clicked one.
  - A folder and a row inside it, selected together, count as one: the folder.
  - The selection is cleared by the search and the favourites filter, and is not kept across a restart.
  - On a Mac without Touch ID the switch speaks of the Mac's password.
  - The system's prompt shows only once the window has the focus: a lock after a time away never pops it over another app.
  - Attachments live in « Noteelus/Pièces jointes » and are never deleted by sync; only the names the app gives its files are synced.
  - When two devices send the same file, the oldest copy on Drive is the one used.
  - A missing file is asked of Drive once between two syncs of the notes; Réessayer asks at once.
  - The guide's server listens ten minutes at a random address, GET only; it stops with the guide or the lock.
  - The guide shows the code's place and « Préparation du lien… » while the `.apk` is read and the server starts.
  - On a phone the rendered pane is the first view; the switch still goes to the editor, and the view chosen is kept after Back.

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
  - **Two devices at once** (`TwoDevicesSyncTest`, 12 November, nothing to fix): edits of different notes meet; the same note edited on both, or moved on one and edited on the other, is a conflict that keeps both texts until the owner chooses; a note added to a folder that the other device put in its Corbeille brings the folder back on both, the other notes staying in the Corbeille; against a folder deleted for good, the device that added the note sends the folder again at its next sync (5 seconds later, by the sync after an edit); a picture added to a note the other device trashed goes to Drive at once and comes with the note once the conflict is settled; both offline then back is as if they had synced in turn.
  - **Android connects again by itself** (the owner's rule of 12 November): at launch, with no account connected (a reinstall, or « reconnecter »), the app asks Play services for a token without its screen; an account that already authorised Noteelus gets one and is connected, one that never did would need Google's screen, which only « Se connecter » shows. Never after « Se déconnecter » on that phone (a flag in its preferences), so that a revocation that failed offline cannot bring the account back. The decision is `quietlyConnectedAccount` (commonMain, `QuietSignInTest` with the fake Drive); `AndroidDriveAuth.reconnectQuietly` is its thin adapter, not run on a phone yet.
  - **Windows** (12 November): the Windows jars are the Mac's shrunk jars, so Drive's code, its HTTP client and its JSON are the ones proven on the Mac; the runtime has `java.net.http`, `jdk.crypto.ec`, `jdk.httpserver` and `jdk.crypto.mscapi`; the sign-in is kept by `WindowsNoteeKeyStore` under the Drive service. Added: when Java cannot open the browser, Windows's own URL handler opens Google's page; `tools/installer/build-windows.sh` stops when no client secret reached the build (`NOTEELUS_NO_DRIVE=1` builds without Drive), saying only whether it is there; the self-test's « Drive sign-in parts » says whether the build is set up, that the sign-in's server answers on 127.0.0.1, and whether a browser can be opened. Never run on Windows: the browser opening, a firewall question, TLS to Google and the `.dpapi` file after a real sign-in are unproven (`docs/WINDOWS-AGENT.md`, round 3).
  - Sync runs at launch, 5 seconds after an edit, every 5 minutes, at each sign-in and on return to the app.
  - **Attachments** (12 November): the pictures, sounds, videos and files a note uses go to « Noteelus/Pièces jointes » on Drive, each once, by its stored name (two notes that use one file send it once); a live note's files come to the other device after the notes, three at a time, those of the note open on the screen first. While one comes the pane shows a quiet panel « Arrive de Google Drive… »; a download that failed says so with « Réessayer », and the next sync tries again too. A file not on Drive yet (a large video still going up from the other device) shows the same panel at rest, « Pas encore sur Google Drive : il arrivera dès qu'il y sera », and while the note is on the screen Drive is looked at again after 15 s, then 30 s, 1, 2 and 4 min, and no more once the wait reaches the five-minute sync (pictures `docs/design/drive-files/not-on-drive-*.png`: the panel chosen, with the plain italic line under the name drawn below it as the alternative). A file no note uses any more stays on Drive: sync never deletes one (a note of a Corbeille or of another device may still want it). Nothing of it is kept in the database: each pass compares the notes, this device's folder and Drive's listing. A file that comes is written to the disk as it arrives (a large video never sits whole in memory) and put in place only once whole and at the size Drive gives; one that goes up is read and sent in pieces of 8 MiB, so it never sits whole in memory either. Pictures: `docs/design/drive-files/` (the chosen look, and a tile of a picture's proportions as the alternative).
- **Containers:** « Conteneur » is the word (the design's question 1); the colours are the five accent colours plus grey, grey at first; a new container comes last, and containers come before the root's folders. A note is never at the root, so Coller of a note needs a highlighted folder or container.
- **Deleting a container** sends its notes to the Corbeille; restoring one makes its container (with its colour) and folder again holding that note alone, the others staying in the Corbeille. On the Mac a long press only selects a row: the menu is a right click's.
- **The database** is version 7 and every older file starts empty; a file of a newer app is refused, never wiped. On Drive a container is a marked folder of « Noteelus »; an unknown colour read back is grey.
- **The scroll sync:** the view under the hand leads, and the other never leads back; a caret moved far in the editor brings its block into the pane, a click in the pane leaves the editor where it is. The full-screen pane has nothing to follow.
- **The editor's choices:** nothing is lit until a letter or an arrow, so Enter after `=` or ` ``` ` is still a new line, and prose opens nothing; a choice is one step of Annuler. A scrolled-away line hides the list and gives Enter back to the note; a video's braces offer `w` and `align` only, a sound's or a file's none.
- **The explorer at launch** only opens the rows open last time and closes none, so a row opened before the preferences are read stays open.
- **Batch 5b, as its checks reported them:** Enter or Backspace on an empty list item leaves blank lines rather than removing the line, and Enter in the middle of an item opens a new item instead of splitting it; Cmd+B with the caret beside no word does nothing in the pane (the editor writes an empty pair of marks); « clear formatting » keeps a title's `#` and a quote's `>`; the picture, note-link and file buttons still insert at the editor's cursor while the pane has the focus; in the graph's panel, naming one series' colour also writes the colours of the series before it, and below 600 dp the panel is a bottom sheet; in a table, the focus goes back to the first cell of a selection after a paste, a fill or a clear, and a paste of plain text with no tab goes into the cell's text.
- **« Ouverture d'une note »** applies at the next launch only, and the two arrows still switch the open window. A database that already existed keeps its stored value, so a device that had the app opens in Avancé until the setting is changed.
- **A link's address** must be a web one: mailto:, ftp:// and any other scheme are refused by the link field, and one with no scheme gets https://.
- **A cell on its own** has « Couleur » first in its menu, before « Ligne » and « Colonne »; a cell inside a selection keeps the selection's « Couleur » alone.
- **A read-only field** (and any field of a note of a newer version) has no « Réglages du champ » entry.
- **A picture's sizes** Petit, Moyen and Grand are a third, two thirds and the full width of the pane (`w=33%`, `w=66%`, no `w`).
