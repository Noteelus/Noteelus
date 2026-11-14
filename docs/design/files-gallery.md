# The gallery of « Utiliser d'anciens fichiers »

The owner, 14 November, of the blue button that had done nothing since the app's first days: « le faire marcher, crée une UI pour la galerie ».

The code: `data/services/NoteFilesGallery.kt` (what it lists, what it lets be written), `ui/components/items/noteFilesGallery/NoteFilesGallery.kt` (the dialog), `EditorViewModel.filesGallery` and `joinOldFiles` (the step and the write), two fields of `NoteeDialogBoxStateItem` (`additionalStep`, `wholeContent`) that `App.kt`'s dialog host reads. **No schema change.** Pictures in `docs/design/files-gallery/`.

## Where it shows, and why

**The second step of « Joindre des fichiers », in its place.** « Utiliser d'anciens fichiers » swaps the dialog for the gallery in the same slot of the app's dialog host, at once (no frame without a dialog, no flicker of the dimmed window). The gallery is a larger dialog of the same card (the dialog's white or dark card, its corners and its shadow): 92 % of a desktop window up to 900 × 780 dp; on a phone the whole width but 8 dp each side, hanging from the top, and never taller than the room left above the keyboard (the same measure as the app's dialog box).

Why a second dialog rather than the first one growing: the first step is a short form centred on the window, whose scroll rules serve a field and three buttons above a phone's keyboard; a gallery needs a fixed height and a lazy grid that can hold 2,000 files. As one flow: the arrow at the top left, **Esc and Back** go back to the first step, with the description typed still there; **Annuler and a click beside the card** close both; files dragged from the Finder or the Explorer are taken by the gallery as by the first step (the card's outline and « Déposez les fichiers ici » over the grid), added with the description typed, and both close.

## What it lists

- **A plain note** (in a plain container, in no container, or a draft there) is offered **the plain files that live notes of the plain side name** and that are on this device. Not a file only the Corbeille names; not a file no note names (the launch's clean-up's); not a file a note names that is not here (Drive has not brought it down yet); never a file of an encrypted container, nor a row Drive keeps aside in one (in clear, but on the other side). One listing of the storage folder (`storedFileSizes`), one query of the live plain notes (`SealedDao.livePlainNotes`, new, a query and no column), the `documentFile` rows, the lines of the notes read with the pane's own reader (`readNoteeEmbeds`): only lines the pane shows as files.
- **A note of an encrypted container** is offered **that container's own sealed files that its live notes name, and only while it is open**: its notes are opened in memory with its key (`ContainerVault.liveTextsOf`), its folder is listed (`sealedFilesHere`), and what was read is dropped with the dialog. Two lines that name one sealed file under two extensions (`.jpg`, `.jpeg`) are one file, the first line's name is written. A file its files' job has not sealed yet shows once it is sealed (seconds after an unlock).
- **A locked container: nothing.** Not a count, not a placeholder, not a legend found by the search: `filesFor` answers null and the gallery closes. Its notes cannot be open anyway: the editor leaves them at the lock.
- **The open note** counts with its text as the editor holds it (its last lines may not be saved yet).
- **The name:** the one a file was added with, from its `documentFile` row, which exists only on the device that added it. With no row (a file that came from Drive, any sealed file) it is named by its kind as the editor's fold names it: « image.jpg », « vidéo.mp4 », « son.m4a », « fichier.pdf ». **The legends** of the lines that name it, and the row's description, are searched, not shown.
- **The order:** the most recently added first: the row's instant, else the file's time on the disk (when it came to this device, or was sealed). Derived, no column.

## What one sees

A header (the arrow, « Utiliser d'anciens fichiers », and quietly « 17 fichiers utilisés par vos notes », or with the container's padlock in its colour « Seulement les fichiers de « Coffre », conteneur chiffré »); a search field and chips of the kinds there (Tout, Images, Vidéos, Sons, Autres, each with its count on a desktop; none when one kind alone is there; at a phone's width without the counts and a little tighter, so that the five fit in 360 dp); the grid; under a hairline, the description field of the first step (the same value), Annuler, and the confirm button with its count.

- **The grid:** square thumbnails, 5 columns in an 800-pixel window, 3 at a phone's width. A picture is the pane's own drawing (`NoteePicture`, filled and centred), decoded at the tile's size; a gif shows its first frame and a « GIF » badge; a video its first picture (the pane's `VideoPlayer.posterOf`), a round play mark and its length; a sound a card in a wash of the accent with a note of music, « M4A · 2,4 Mo »; any other file a card with its icon (a PDF's own), « PDF · 1,2 Mo ». Under each, its name and quietly « dans 2 notes ».
- **Chosen:** the thumbnail draws back inside a frame of the accent, a round tick at its corner; once one is chosen every tile shows its empty ring; the button says « Ajouter 3 fichiers » (« Choisissez des fichiers », greyed, while none is). A click chooses or lets go; **a double click adds that file at once**, with those chosen before it.
- **Keys:** the grid takes them as the gallery opens on a computer (a ring of the focus colour on the file they are on): the arrows move, Space chooses, Enter adds (the chosen ones, else the one the keys are on), ↑ from the first row goes to the search, ↓ or Enter in the search goes to the files, Esc goes back. On a phone the keyboard stays down until the search is touched; with it up, the grid keeps the room (the chips and the description hide while searching).
- **Empty:** an invitation, not an apology: « Les fichiers de vos notes se retrouvent ici », what the gallery is for, and « Ajouter de nouveaux fichiers » (the first step's picker); Annuler alone at the bottom. In an encrypted container: « Les fichiers de « Coffre » se retrouvent ici … Il ne le quitte jamais. »
- **A search that finds nothing:** « Aucun fichier ne correspond à « … » » and « Effacer la recherche ».
- **Accessibility:** each tile is a checkbox that says « plage.png, image, utilisé dans 2 notes » and whether it is chosen; the arrow says « Revenir à Joindre des fichiers »; the search and the description say their names; all in the app's language (`a11y_*`).

## What is written

**Exactly the lines the picker writes** for these files (`StoredAttachment.embed`, `insertAttachments`; one function, `writeJoinedFiles`, writes both the picker's and the gallery's): the pictures that follow each other on one line (a gallery of the pane), any other file a line of its own, at the place the dialog was opened for (« Ajouter une image à côté » beside its picture, the pane's « + » at its place, else the cursor), in the order chosen, **one Annuler step** (but beside a picture, where the pictures go beside it and the other files at the cursor: two, as for the picker; the gallery opens on « Images » there). **No copy**: the line names the file that is there (`<uuid>.<ext>`), as the same-bytes rule does; no new file, no new `documentFile` row. Widths, framings and turns are the line's (`{w=…}`, `crop=`, `rot=`): none is copied, the new line has none.

**The legend (decided):** the description typed in the field, for each line written; with none, the file's own: the name it was added with without its extension (what the picker writes), else the legend a line of the notes gives it already, else none. **Different from the picker on purpose:** the picker writes the file's name as the legend and keeps the description in the file's row only, which no screen shows; a reused file gets no row, so the description would be lost. *For the owner: the picker's description never reaches the note; should it be the legend there too?*

**At « Ajouter », checked again:** the app not locked, the same note still open, still on the same side of the border (a note moved across meanwhile, or a container locked, gets nothing), each file still here (one gone meanwhile is left out and « Un fichier n'a pas pu être ajouté » says so). The plain files chosen are taken under the lock of `NoteFiles` as a twin is, so that the launch's clean-up of this run either deleted one before or leaves it. **Once written, the note names the file**: when its other lines go, it stays (the launch keeps every file a note names).

**Never opens** for a note of a newer Notee, which this app does not write (« d'anciens fichiers » leaves the first step up and says why, as the toolbar does); the pane's « + » and « Ajouter une image à côté » do not exist in a read-only note.

## The locks, and what stays in memory

The gallery is the dialog host's: **the app's lock and any container's lock close it**, and the screens behind the lock compose nothing (`LockHolesTest`'s way: no tile, no name, no title left). Its list, its choice, its search and its posters belong to the dialog and are forgotten when it goes (`NoteFilesGalleryState.forget`); nothing of it is in the ViewModel. **A sealed picture is opened in memory only**, by Coil's sealed fetcher, as the pane opens it, and Coil's memory cache is emptied at each lock (as before). **A sealed video shows no poster**: the pane's poster of a sealed video reads a copy opened in clear into `open/`, and the gallery writes nothing in clear: its tile is the dark tile with the play mark. Nothing is read before the button is clicked; nothing of the gallery is composed until then.

## The cost

Measured on this Mac (`FilesGalleryMeasureTest`, printed as `MEASURE`), 2,000 pictures of 640 × 480 on the disk named by 500 notes of about 4 KB, each with its row:

| What | Measure |
|---|---|
| The listing (off the main thread) | 40 ms |
| From the click to the first frame with its files | 308 ms (10 tiles composed: the visible ones) |
| The wheel from top to bottom, 240 steps, each frame drawn | median 3.1 ms, 95th percentile 11.7 ms, longest 37 ms |
| The thumbnails in Coil's memory cache after that scroll | 4.2 MB (the cache's ceiling: 76 MB here) |

The same test run again beside the pictures' test (four workers, the Mac loaded): listing 101 ms, first frame 612 ms, the wheel at a median 3.0 ms and a 95th percentile of 43 ms, the cache at 4.2 MB.

A lazy grid: only the visible tiles are composed; each picture is decoded off the main thread at the tile's size (`Precision.INEXACT`), and kept in Coil's memory cache under its size, which Coil bounds. Video posters are read two at a time at most, at 320 to 960 pixels, the last 48 kept.

**`AppWorkMeasureTest` alone**, here and on `main` (`c010226f`), the same morning: no file of the gallery is composed in any step; the explorer, the notes' switch and the lock are identical in every column; the pointer step too; « pane: close and open » 18,709 against 18,707 composables; the steps known to move from run to run moved as they do (editor 29,079 against 29,025, a cell 71,558 against 71,470, the menu's block controls measured 5 times against 4, the wheel 127,449 against 119,345); parses, blocks composed and drawn the same in every row.

## The pictures (`docs/design/files-gallery/`, light and dark)

- **Built:** `chosen-desktop-*` (17 files: twelve pictures of different proportions, a gif, two videos, a sound, a PDF; three chosen, a description typed, the keys on the first), `chosen-phone-*`, `chosen-search-desktop-*` and `chosen-search-phone-*` (« plage »), `chosen-search-none-desktop-*`, `chosen-empty-desktop-*` and `chosen-empty-phone-*`, `chosen-encrypted-desktop-*` and `chosen-encrypted-phone-*` (the container « Coffre »: its five files, named by their kind).
- **The alternative, drawn by the same composable (`GalleryLook.Mosaic`, not wired):** `alternative-desktop-*`, `alternative-phone-*`: a tighter mosaic (7 columns on a desktop, 4 on a phone, 3-pixel gaps), the name and the count over the bottom of a picture only under the pointer or once chosen, the cards with their names. More files at once, less said about each; on a phone, with no pointer, the names show only once chosen.

## The proofs

- `ui/screens/editor/FilesGalleryTest` (12, the real App): the button opens the gallery in the first step's place; it lists the plain files live notes name (with a row: its name; with none: « image.jpg »; « dans 2 notes »), not the Corbeille's alone, not a stray file, not one named and absent, the newest first; each side of the border sees its own (an encrypted container's note: its one file and « « Coffre » »; a plain note: its plain file, and the containers' legends are not found by the search; their sealed names nowhere in the tree), a locked container gets null; the container's lock and the app's lock close it leaving no tile, no name, no title composed; one file chosen writes the picker's line with no new file and no new row, one Annuler step and Rétablir, and after the other note's lines go and the app launches again the file stays and an unnamed one goes; three chosen write the picker's text for them in the order chosen with the description as their legend; the search by a line's legend, « Aucun fichier ne correspond à … », « Effacer la recherche », the chip « Sons »; the keys (Space, →, Space, ←, Enter writes two) and a double click (one at once); Esc and Back go back to the first step with its description, Annuler closes both and writes nothing; a drop on the gallery adds a new file as on the first step; the empty gallery's invitation; a note of a newer Notee never opens it.
- `FilesGalleryPicturesTest`: the pictures above.
- `FilesGalleryMeasureTest`: the table above.
- **The Android emulator** (`Small_Phone_API_35`, 360 × 640 dp, read-only, debug build): the demo made from Réglages, « Bienvenue » opened in the editor, Média, « Utiliser d'anciens fichiers »: the demo's seven files (three pictures, the video with its real first picture and « 0:03 », the sound, the PDF, the gif), the Lisbon picture chosen, « Ajouter 1 fichier »: the line `![Lisbonne au coucher du soleil](49920eb6-….png)` at the cursor (the legend the demo's own line gives it: the demo writes no row), the picture at the top of the note in the pane, and still seven files in the storage folder (`run-as … ls files`). `android/android-gallery-one-chosen.png`, `android/android-the-picture-in-the-note.png`. « Autres » was cut at 360 dp there: the chips are tighter at a phone's width since, and the phone pictures are drawn at 360 dp.
- **The runs** (14 November, `--max-workers=4`): the gallery's classes with the files, attachment, vault, dialog, lock and strings classes (`FilesGallery*`, `FilesDroppedOnTheDialogTest`, `FilesDroppedTest`, `SameFileAddedTest`, `FilesOnPicturesTest`, `Attachment*Test`, every class of `data/vault/`, `NoteFiles*`, `ContentDescriptionsTest`, `StringResourcesTest`, `LockHolesTest`, `DialogKeyboardTest`, `PixelPassDialogsTest`, `EncryptedContainerDialogsTest`, `NoteLink*Test`, `TrashOwnFilesTest`, `FileStorageManagerTest`): 319 tests in 40 classes, two red: `StringResourcesTest` (the GIF badge's string missing in French: fixed) and one wait of `EncryptedContainerDialogsTest` under the load, green with its class alone (10 of 10). The full suite was not run. The three targets build.

## Left

- **For the owner:** the cards with their names (built) or the tighter mosaic (drawn); should the picker's description also be the legend of its lines (it is only the file's row now); a file with no row shows « image.png » (on the emulator the demo's three pictures are three « image.png », the demo writing no row): its line's legend (« Lisbonne au coucher du soleil ») could name it instead, a small change.
- A file its container's files' job has not sealed yet is not listed until it is (seconds after an unlock).
- The search ignores case, not accents (« ete » does not find « Été »).
- Not seen on Windows nor iOS (built for iOS, not run), nor on the real Pixel; a sealed file's gallery on Android not tried on the emulator (its pictures open in memory as the pane's do).
