# The files of the notes: kept once, and while a note names them

Two requests of the owner, 13 November:
- « il faudrait détecter quand la même image / même fichier est posé aussi, pour pas avoir de duplicat de même file »;
- the same evening: « si aucune note ne référence le file il doit être supprimé ».

The code is `data/services/NoteFiles.kt` (the plain side: the search, the launch's clean-up, the list Drive deletes), `ContainerVault.sealNewFileOrTwin` and `sweepSealedFiles` (an encrypted container's side), `data/vault/SameBytes.kt`, and the files' pass of `DriveAttachments`. **No schema change**: the owner's local notes stay.

## What it was before

- Every way a file comes into a note goes through `EditorViewModel.storeAttachment`: the picker of « Joindre des fichiers » (and the pane's « + », « Ajouter une image à côté », « Fichier joint »), a drop on the editor or the pane, a paste (Cmd+V, Ctrl+V, and Android's clipboard). Each one copied the bytes under a new uuid, whatever the app already held.
- **Android has no share target**: the manifest has only MAIN/LAUNCHER, and `ShareSheetSharer` sends a note outward. Android adds through its picker and its clipboard, the same two paths as the desktop.
- **No file was ever deleted.** Not when its line went, not when its note was deleted for good, not when the Corbeille was emptied (`deleteOwnFiles` deletes the api answers only). Drive never deleted one either (« Sync never deletes a file on Drive »), but the plain twins of sealed files (K5).
- **« Utiliser d'anciens fichiers » does nothing**: the dialog's button has `onAdditionalButtonClicked = { /*todo*/ }`. There is no library to choose an old file from.

## The rule now

A file is kept **once per side of the border**, and **as long as a text names it**. A file added with the very bytes of one the app holds, on the same side, is not copied: the note's new line names that one, as if it had been chosen in a library of old files.

## How sameness is known, and what it costs

For a file added to a **plain note** (`NoteFiles.plainTwinOf`):
1. **The size**: one listing of the storage folder, the sizes from the file system (`FileStorageManager.storedFileSizes`, nothing read). Only names as `storageFileName` writes them (`isAStoredName`): never the crash log, a `.part`, the api answers or the database.
2. **The extension**, the same ignoring case: the stored name keeps the first file's extension, which says how the line shows and which app opens it. The same bytes as `.pdf` and as `.bin` are two files.
3. **Which files may be taken**: one named by a note of a plain container (the Corbeille's too: `SealedDao.aNoteOfAPlainContainerNames`), by the note being written (its text in the editor, whose last lines may not be saved yet), by a file of the same drop or choice, or stored for a plain note in this run and waited for by no encrypted container. **Never another plain file**: an unnamed plain copy may be one an encrypted container's files' job still needs (the review of K4), or one the next launch is about to delete.
4. **The bytes, compared**, a 1 MiB piece at a time (`readPiece`), stopping at the first that differs. Two files of one size mostly differ in their first piece; the whole of a file is read only when it is the same file, or differs at its very end. A file is never read whole into memory.

**Why no hash.** The bytes being added are whole in memory on every path (the picker, a drop and a paste read them before anything is written). A hash of them would read nothing less than the comparison, and a hash of each candidate reads it whole, where the comparison stops at the first difference. A comparison also leaves no doubt of a collision. Keeping hashes would need a column (a schema change, which empties the owner's local notes) or a file beside the notes, kept true by every writer of a file (Drive's downloads, the border, the demo). Not worth it: the size alone leaves a handful of candidates.

**Measured** on this Mac, a disk folder of 2,000 pictures of 20 to 60 KB each named by a note (`NoteFilesMeasureTest`, numbers printed as `MEASURE`):

| Case | Time |
|---|---|
| A small picture (33 KB), new | 30 ms (its save alone: under 1 ms) |
| A small picture already there | 29 ms, nothing written |
| A 200 MB video, no file of its size | 225 ms (its save alone: 410 ms; the disk varies more than the search costs) |
| A 200 MB video, one of its size that differs in its last byte | 360 ms (that file read once to its end, then the save) |
| A 200 MB video already there | 200 ms (the file read once), nothing written |
| The launch's clean-up, 2,000 named files and 100 orphans | 71 ms, off the first screen |
| The same, nothing to delete | 25 ms |

The 30 ms of a small picture are the listing of 2,000 files and their sizes; the database is asked only about the files of its size.

A 200 MB video with no file of its size reads no other file: one listing and the save. With one of its size, that file is read once to its end (the price of being sure).

For a file added to a note of an **encrypted container** (`ContainerVault.sealNewFileOrTwin`): only that container's own folder is looked at, with the key already open (adding needs it). A sealed file's size follows from the plain size (`sealedSizeOf`: a 28-byte header, then 16 bytes per 64 KiB chunk, an empty file one empty chunk, checked against the cipher for 0, 1, 65,535, 65,536, 65,537 and 200,000 bytes); each one of that size is opened chunk by chunk into a sink that compares and drops (`SameBytesSink`), stopping at the first byte that differs. **Nothing is stored in clear about the content**, nothing is written to find it. The line names `<uuid>.<the new file's extension>`: a sealed file keeps no extension, its line gives it.

## Each point of the request

- **The legend and the name.** Each line keeps its own: the line is written as for a new file, `![<the new file's name>](<the stored name of the one already there>)`. The `documentFile` row (the original name, extension and the legend of « Joindre des fichiers ») is the first copy's; a reused file gets no second row.
- **The border.** Never across it. A plain note and a note of an encrypted container never share a file, on disk or on Drive: the plain search never looks under `sealed/`, and takes no plain file that only an encrypted container waits for; the sealed search looks only in its own container's folder. Two encrypted containers never share one. Adding to a plain note a file that also exists sealed goes exactly as for a file never seen: a new copy, a new row, nothing said.
- **What the user sees: nothing.** The note's line is written as usual. No line says « already there »: nothing is asked of the user, the note looks the same either way, and a logo pasted into every note would bring the same line every time. Reuse is the app's business, as the uuid of a stored name is. The tests are where it shows.
- **Several files at once**, some already there: each is looked for on its own; the same bytes twice in one drop or one choice are one file (a batch, `NoteFiles.Batch`).
- **A width, a framing** (`{w=33%}`, `crop=`, `rot=`): attributes of the line, never of the file. Two lines naming one file keep their own.

## A file no note names any more

**What names a file.** Any text in clear that holds its uuid, anywhere (`uuidsIn`, more than the embeds, so that nothing a text points at is taken): every note not sealed (the Corbeille's, and those Drive keeps aside, included), both sides of a Drive conflict (`driveConflict.localText`, `driveText`), the open note's text and **every step of its Annuler and Rétablir**, and a file stored or taken in this run. A copy on the clipboard is **not** counted. For an encrypted container: every note of it (the Corbeille's included), opened, and the other side of its conflicts (`sealedConflict.theirBody`), opened.

**When nothing is judged** (the review): a database that holds **no note at all** (one just emptied: an older version's file is wiped, not migrated, and Drive then brings the notes back, whose files are here and may not all be on Drive yet); a plain file that has **a sealed copy** in an encrypted container here (the border's); a plain file while **an encrypted container waits for its files** and has no sealed copy of it: its files' job is not done, or **sealed notes came into it from Drive since its last unlock** (an edit or a note made elsewhere, a crossing, an encryption made on another device: `ContainerVault.sealedNotesCome`, said on the disk before the rows are written). Such a note may name a plain file this device holds and that the other device never had; the next unlock's files' job seals what its notes name, and the launch after it judges. On a device whose encrypted containers receive notes from Drive and are never unlocked, the plain files with no sealed copy therefore stay.

**When it goes: never at the moment its line goes**, so that Annuler always finds its picture. At safe points, where nothing in memory can bring a line back:
- **Plain files: at each launch** (`NoteFiles.cleanUpAtLaunch`, started by `initKoin` in the app's scope, on `Dispatchers.Default`, never in the way of the first screen). In the vault's turn, then the session's order, as the border takes them: nothing crosses and nothing is saved meanwhile. A file an encrypted container still waits for stays (`ContainerVault.aContainerWaitsFor`, the second half of `plainCopyMayGo`). Its `documentFile` rows go with it. A writer that puts a file before the note that names it (the demo) says so first (`NoteFiles.keep`).
- **An encrypted container's files: at its unlock**, before anything of it shows open (`sweepSealedFiles`, in `opened()`, inside the unlock's turn): its lock left nothing of it in memory. **While it is locked nothing of it is judged**, by the launch either: its lines are inside sealed texts. A note or a conflict of it that does not open stops the clean-up: nothing goes.

**Files already orphaned** in a database go at the next launch by the same rule (that is what the rule means). **Files already duplicated stay as they are**: merging them would compare every file of each size and rewrite the lines of the notes, sealed ones included. Not nearly free; not done.

## Google Drive

(As the review of 14 November left it; what the lot first did is in « What the review changed ».)

- **One file, one upload**: a reused file is one stored name, which the files' pass sends once.
- **A file deleted here goes to Drive's own Corbeille**, every copy of its name, **never for good**: Drive empties its Corbeille after 30 days, and until then the app, or the owner by hand, takes a file back. Only the names **this device deleted itself**: the launch writes them to `files-gone.txt` in the storage folder before it deletes anything, and the files' pass **that follows a sync of the notes** takes them out of « Pièces jointes », then forgets them. Never « what no note here names »: a device that misses some note would delete what others need. A name a note names again since (another device's note, come with this sync), that a conflict names, or that is here again stays. A pass the pane asks for (it has the notes as they were) takes nothing out. **Not while a crossing of the border made elsewhere waits on this device** (the crossing on Drive: a note this device still holds sealed may be plain on another, which names the plain copy): the names wait with it.
- **A file a note names, that is neither here nor in « Pièces jointes », is looked for in Drive's Corbeille** by the pass that follows a sync of the notes, and taken out of it (`takenBackFromDrivesCorbeille`). This closes the one loss the lot had left: a device whose note names a file it never downloaded, while the last device that held it deletes it.
- **Another device that still names the file and holds it** sends it up again at its next pass, as any file a note uses and Drive lacks.
- **An encrypted container's**: `sealed/<uuid>/files.gone`, uuids only (« `<uuid>` », then « `<uuid> told` » once Drive was told). A sealed file leaves Drive **only while the container is open on this device, and once its texts have been read again** (`fileUuidsNamedNowIn`: a note come from Drive since the unlock may name it; locked, only the key can tell): to Drive's Corbeille, once. It stays listed while no note names it, so that the pass never brings it down again: a device whose copy of the container is locked cannot judge and sends its own copy up again, which this device then neither takes down nor takes out of Drive a second time (no file goes back and forth at each unlock); that device's own unlock deletes it, here and there. One a note names again is forgotten from the list and comes down as any file there and not here.
- **The plain copy of a file sealed in an encrypted container is never the clean-up's**: it is the border's to delete here (`deletePlainTwinsOfSealedFiles`, by `plainCopyMayGo`) and the sealed pass's to delete on Drive, for good, under K5's rules (only once its folder turned sealed there, not while a crossing waits). The launch's clean-up leaves it and never lists it.
- **Two devices adding the same bytes before either syncs** end with two files, two uuids, on Drive and on both: left so, as the owner was told.
- **Nothing of a sealed note is in any Drive metadata**: a file in Drive's Corbeille keeps the name it had (`<uuid>.<ext>` plain, `<uuid>.nfile` sealed).

## « Utiliser d'anciens fichiers »

It never did anything. Under the new rule it could only offer files that notes still name; with the search above, adding the file again does what choosing it would (the same file, a new line), so it has little use left. It stays as it is, the owner's to decide. To make it list the files notes name: a dialog over the `documentFile` rows whose stored file a plain note still names (`SealedDao.aNoteOfAPlainContainerNames`), with each one's name, legend and thumbnail, whose choice writes the line `![légende](<stored name>)` as `Batch.store` does for a twin, with no copy; plain notes only (a sealed file has no row in clear).

## The proofs

- `ui/screens/editor/SameFileAddedTest` (12): the same bytes twice by the picker, a drop (twice, and twice in one drop), a paste, and the three ways together: one file, two lines, each with its name; another note takes the first one's file; different bytes of the same size and name are two files; a 3 MB file that differs in its last byte is seen, and no file is read whole; another extension is another file; two lines of one file keep their own width and framing; a file stays while a note, then the Corbeille, names it and goes at the launch after the last, its name in the list for Drive; a line taken out then Annuler finds its picture.
- `data/vault/NoteFilesBorderTest`: plain to sealed, sealed to plain (open and locked: a new copy and its row, nothing said), two encrypted containers, inside one container (one sealed file, another name keeps its extension, the same size but other bytes is another file), the sealed size, a plain copy a container waits for neither taken nor deleted, the unlock's clean-up (the Corbeille's kept, locked untouched, by the launch too), a file only a conflict names; the markers and the rule of §3 after each.
- `data/vault/NoteFilesPropertyTest`: 6 seeds of 45 random steps (adds of four contents, two of one size, all named `photo.png`; lines taken out; notes to the Corbeille and back; the Corbeille emptied; moves across the border; locks and unlocks; launches): after each step every line of every note names a file there with its bytes, the rule of §3 holds, and an add on a side that holds the bytes named makes no copy; at the end, each container opened once more and the app launched, no file that no note names, none named missing, and each content in clear on the disk only in a plain note's file.
- `data/drive/NoteFilesDriveTest` (4, the fake Drive): gone here at the launch, then from Drive, then from the other device at its launch; a device that names it and holds it sends it again and nothing is lost; the one way to lose it; a sealed file gone at the unlock goes from Drive and stays gone.
- `di/NoteFilesLaunchTest`: the app's own launch from `initKoin`, closed and opened in a home of the test's: the file of a line taken out is gone, one orphaned between the two runs too, a named one and a file that is not a note's stay.
- `data/services/NoteFilesMeasureTest`: the table above.
- **The detection taken out** (no plain search, no sealed search): 14 tests red (10 of `SameFileAddedTest`, the container's one of `NoteFilesBorderTest`, the property test, two measures). **The clean-up's guards taken out**: Annuler's steps not counted turns `aLineTakenOutThenAnnulerFindsItsPicture` red; a container's wait ignored turns `aPlainCopyAContainerWaitsForIsNeitherTakenNorDeleted` red.
- The property test's 6 seeds made 105 adds (45 of them found the file again) and 21 crossings.
- **No existing test changed**: none added the same bytes twice expecting two copies.
- **The runs** (13 November, `--max-workers=4`): the file, attachment, vault and border classes with the new ones (`FilesDroppedTest`, `FilesOnPicturesTest`, `Attachment*Test`, every class of `data/vault/`, `AttachmentSyncTest`, `SealedFilesSyncTest`, `TrashOwnFilesTest`, `FileStorageManagerTest`, the demo's, `InitKoinTest`, `NoteFiles*`, `SameFileAddedTest`): 237 of 237 in 35 classes. The full suite was not run. The three targets build. `AppWorkMeasureTest` alone, here and on `main` (`76e08b07`): the same counts on every step and in every column, the wheel's composables included (119,184 both).
