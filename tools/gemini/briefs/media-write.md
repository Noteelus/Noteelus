## Task: media-write

Goal: after the Média button's dialog saves the chosen files, write one attachment per file into the note, as spec section 4.14 of docs/notee1/notee-syntax-v1.md says: `![label](stored-name.ext)`.

### What the code does today (checked)
- `EditorViewModel.addNewFilesToJoinInCurrentNote(platformFiles)` loops over the files in `viewModelScope.launch`. For each, in one try block, it calls `fileStorageManager.saveFile(fileName = it.name, data = ...)` then `documentFileRepository.createDocumentFileEntry(...)`. On failure it sets `isAFileMissing = true`. It collects `ids: MutableList<Pair<Long, FileType>>` (never used) and ends with a comment "4. update note with media tags", then the snackbar for `isAFileMissing` and `filesLegendMutableStateFlow.value = ""`.
- `saveFile` returns a FULL PATH (for example `/memory/<uuid>.png` in the in-memory test manager, a device path on real ones), not the stored name. The stored name is the part after the last `/` (also handle `\`).
- `it.name` of a PlatformFile is the original file name with extension. `FileType.fromExtension(ext)` (ui/screens/composition/FileType.kt) gives PICTURE, AUDIO or RAW and ignores case.
- Toolbar writes go through `private fun format(bufferId, function: (TextAndSelection) -> TextAndSelection)` in EditorViewModel, which calls `noteEditorSession.edit(bufferId)` (one undo step) and refuses a note of a newer version with a snackbar. Pure helpers are `fun TextAndSelection.xxx(): TextAndSelection` in `notee/format/Inserts.kt`, tested in `desktopTest/.../notee/format/InsertsTest.kt`. `Inserts.kt` has private helpers `detectNewline(text)` (the note's own line end), `lineStart`, `lineEnd`.
- The Média toolbar button (`OnMediaButtonClicked`) calls `triggerJoinFileDialogBox()`. The paperclip button "File" (`ToolbarItemAction.OnJoinFileButtonClicked`) only shows the `snackbar_coming_soon` snackbar, and EditorToolbarTest.onlyTheJoinedFileSaysItIsComingSoon asserts it (1 dialog from Média, 1 Coming soon snackbar from File). It is out of scope.
- The pane already reads `![a](a.jpg) ![b](b.jpg)` on one line as one gallery, and pictures on consecutive lines as one gallery too; audio and file embeds take a row each.

### Files you may change
- `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/notee/format/Attachments.kt` (new)
- `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/notee/format/Inserts.kt` (only to make `detectNewline` `internal`, if you want to reuse it)
- `composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/ui/screens/editor/EditorViewModel.kt`
- `composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/notee/format/AttachmentsTest.kt` (new)
- `composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/ui/screens/editor/NoteDataLossTest.kt` (add the one ViewModel test here, next to the existing join tests loss12 and aFileThatCannotBeReadIsReportedAndTheOthersAreJoined; helpers `app.joinFiles`, `fileNamed`, `app.waitUntil`, `app.editorText`, `app.type`, `app.select`, `app.joinedFiles()` exist)

### Behaviour
1. New pure function `fun TextAndSelection.insertAttachments(files: List<StoredAttachment>): TextAndSelection` in Attachments.kt, with `data class StoredAttachment(val storedName: String, val originalName: String)`. It is common Kotlin, no reflection.
2. The label of an attachment is `originalName` without its last extension (`photo.final.png` gives `photo.final`; a name with no dot stays whole), with `\`, `[` and `]` each preceded by a backslash (`a]b` gives `a\]b`). A `)` needs no escape. The destination is `storedName` as given.
3. Pictures are those whose stored name's extension gives `FileType.PICTURE`. A run of consecutive pictures (in the given order) is written on ONE line, the embeds separated by one space. Any other file (audio, raw) is written on a line of its own. Lines are joined with the note's own line end (`detectNewline` of the current text).
4. Insert point is `selection.max` (a selection is not deleted). The attachments sit on lines of their own: if the text before the insert point on its line is not empty, a line end goes before them; if the text after the insert point on its line is not empty, a line end goes after them. On an empty line the attachments take that line's place with no extra line end. With an empty list, return `this` unchanged.
5. After the insert the cursor is collapsed right after the last inserted embed.
6. In `addNewFilesToJoinInCurrentNote`: read `val bufferId = editorStateFlow.value.bufferId` before the launch. Replace the unused `ids` list by a list of `StoredAttachment` filled for each file that was both saved and registered (stored name from the path returned by `saveFile`, original name `it.name`). A file that fails adds nothing to the list. After the loop: if `isAFileMissing`, show the existing join-failed snackbar (unchanged); if the list is not empty, call `format(bufferId) { it.insertAttachments(list) }`. Keep resetting `filesLegendMutableStateFlow` and remove the stale "4." comment. Do not use the legend text in the note.
7. Leave `ToolbarItemAction.OnJoinFileButtonClicked` exactly as it is (coming-soon snackbar): `EditorToolbarTest.onlyTheJoinedFileSaysItIsComingSoon` says the paperclip button is a separate feature not built yet, and that test must keep passing unchanged.

### Tests to write first (they must fail before the code exists)
AttachmentsTest (pure, use the same ‸ cursor marking style as InsertsTest if convenient):
- cursor in the middle of a line `abc‸def` with one picture: text before, the embed on its own line, text after.
- cursor at the start of a non-empty line, and at the end of a line.
- cursor on an empty line (between two other lines) and in an empty note.
- original name `we]ird (1).png`, and `a[b.png`: label escaped, stored name untouched.
- two pictures: one line `![a](x.png) ![b](y.jpg)`.
- one PDF: `![doc](z.pdf)` on its own line; a picture then a PDF then a picture gives three lines.
- CRLF note: inserted line ends are `\r\n`.
- empty list returns the same text.
NoteDataLossTest (one test): a note is open, `app.joinFiles(fileNamed("My photo.png", "x"))`, after `waitUntil` the editor text is `![My photo](<stored name>)` where the stored name is `app.joinedFiles().single().filePath.substringAfterLast('/')`; with a second failing file (a deleted file, like in the existing test) the snackbar is shown and only the good one is written.

### Do not touch
Audio playback, opening a file chip, the composition/pane code, string resources, other toolbar items, `FileStorageManager`, theme files. Do not run the whole test suite: run `AttachmentsTest`, `NoteDataLossTest`, `InsertsTest` and `EditorToolbarTest`.
