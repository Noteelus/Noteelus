package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.sealed.SealedConflictEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.services.FILES_GONE_NAME
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.data.notes.services.goneFileNames
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.passesOut
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

// The hostile review of the files of the notes (docs/design/note-files.md, « What the review
// changed »): what the launch's and the unlock's clean-ups must never take. When in doubt, a file
// stays
class NoteFilesReviewTest {

    private val app = VaultFixture()
    private val storage = FolderFileStorageManager(app.folder)

    @AfterTest
    fun close() = app.close()

    private fun aNewRun() = NoteFiles(storage, app.database, null, app.vault, session = { app.session })

    private fun file(name: String = storageFileName("photo.png"), bytes: ByteArray = byteArrayOf(1, 2, 3)): String {
        File(app.folder, name).writeBytes(bytes)
        return name
    }

    private fun plainFiles(): Set<String> = app.folder.listFiles().orEmpty().filter { it.isFile && isAStoredName(it.name) }.map { it.name }.toSet()

    private suspend fun uuidOf(containerId: Long) = checkNotNull(app.database.sealedDao().container(containerId)).uuid

    private suspend fun sealedFiles(containerId: Long): Set<String> = app.files.sealedFileUuids(uuidOf(containerId))

    private suspend fun type(noteId: Long, text: String) {
        app.session.openNote(noteId)
        app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = text) }
        app.session.flush()
    }

    // Any way a text holds a file's uuid names it: a table cell, several on one line, attributes, a
    // legend with brackets, a directive, a link, another case, the uuid alone, a note of the Corbeille
    @Test
    fun everyWayATextNamesAFileKeepsIt() = runBlocking {
        val plain = app.container("Travail")
        val cell = file()
        val first = file()
        val second = file()
        val sized = file()
        val legend = file()
        val directive = file(storageFileName("film.mp4"))
        val link = file(storageFileName("contrat.pdf"))
        val upper = file()
        val bare = file()
        val binned = file()
        val text = """
            | Colonne | Image |
            |---|---|
            | un | ![dans une cellule]($cell) |

            ![un]($first) ![deux]($second)
            ![large]($sized){w=33% ratio=original}
            ![une [légende] à crochets ]($legend)
            ::video{src="$directive"}
            [le contrat]($link)
            ![majuscules](${upper.uppercase()})
            voir ${bare.substringBefore('.')} plus tard
        """.trimIndent()
        app.note(NotePlace.Container(plain), "Tout", text)
        val trashed = app.note(NotePlace.Container(plain), "Corbeille", "![jeté]($binned)")
        app.repository.deleteNote(trashed)
        // Named by nothing: one alone, and one whose uuid is another's but for its last character
        val alone = file()
        val last = cell.substringBefore('.').last()
        val near = file(cell.substringBefore('.').dropLast(1) + (if (last == '0') '1' else '0') + ".png")

        assertEquals(setOf(alone, near), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(cell, first, second, sized, legend, directive, link, upper, bare, binned), plainFiles())
    }

    // The storage folder holds more than the notes' files: nothing else is ever a file to delete
    @Test
    fun nothingThatIsNotANotesFileIsEverTouched() = runBlocking {
        val plain = app.container("Travail")
        app.note(NotePlace.Container(plain), "Note", "rien")
        val uuid = storageFileName("x")
        val others = listOf(
            "sauvegarde.bak", "crash.log", "api-answers-3.json", "$uuid.png.part", "$uuid.tar.gz", "${uuid.uppercase()}.PNG",
            "$uuid.", "$uuid.extensiontroplongue1", "notes-$uuid.png", "$uuid-copie.png", "noteelus.keys", ".DS_Store",
        )
        others.forEach { File(app.folder, it).writeText("x") }
        File(app.folder, storageFileName("dossier")).mkdirs()
        val before = app.folder.walkTopDown().map { it.path }.toSet()

        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(before, app.folder.walkTopDown().map { it.path }.filter { !it.endsWith(FILES_GONE_NAME) }.toSet())
        assertTrue(File(app.folder, "database/notee.db").exists())
    }

    // A database that holds no note at all cannot tell which files are of use: one just emptied (an
    // older version's, wiped) would take every file of the notes Drive is about to bring back
    @Test
    fun aDatabaseWithNoNoteJudgesNothing() = runBlocking {
        val plain = app.container("Travail")
        val x = file()
        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(x), plainFiles())
        assertEquals(emptySet(), storage.goneFileNames())

        app.note(NotePlace.Container(plain), "Note", "rien")
        assertEquals(setOf(x), aNewRun().cleanUpAtLaunch())
    }

    // The text the editor holds names its files as a saved one does, a draft's too (it has no row
    // yet). The clean-up runs in the session's order, which saves the open note or the draft first:
    // the editor's text is then counted twice, as a note and as itself
    @Test
    fun theTextOfADraftKeepsItsFile() = runBlocking {
        val plain = app.container("Travail")
        app.note(NotePlace.Container(plain), "Note", "rien")
        val x = file()
        val draft = app.session.editorStateFlow.value
        assertEquals(null, draft.noteId)
        app.session.edit(draft.bufferId) { it.copy(text = "![collé]($x)") }

        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(x), plainFiles())
    }

    // The plain copy of a file sealed in an encrypted container is the border's to delete
    // (plainCopyMayGo) and Drive's sealed pass's to delete there, under their own rules (not while
    // its folder on Drive is still plain, not while a crossing waits): the launch's clean-up of the
    // files no note names leaves it to them, and never lists it for Drive
    @Test
    fun aPlainTwinOfASealedFileIsTheBordersAndIsNotListedForDrive() = runBlocking {
        val plain = app.container("Travail")
        val x = file()
        val note = app.note(NotePlace.Container(plain), "Photo", "![photo]($x)")
        val container = app.container("Coffre")
        app.encrypt(container)
        app.vault.filesDone(uuidOf(container))
        assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(note, NotePlace.Container(container), isCut = false, copySuffix = "(copie)", exits = app.vault.passesOut()))
        assertEquals(setOf(uuidPartOf(x)), sealedFiles(container))
        type(note, "sans photo")
        app.session.openNote(app.note(NotePlace.Container(plain), "Autre", "rien"))
        app.vault.lock(container)

        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(emptySet(), storage.goneFileNames())
        // The border's own clean-up at launch takes it: its sealed copy is whole
        app.vault.cleanUpFiles()
        assertEquals(emptySet(), plainFiles())
        assertEquals(setOf(uuidPartOf(x)), sealedFiles(container))
    }

    // A sealed note that does not open stops the unlock's clean-up: its text may name any file
    @Test
    fun aSealedNoteThatDoesNotOpenStopsTheUnlocksCleanUp() = runBlocking {
        val container = app.container("Coffre")
        app.encrypt(container)
        val s = app.note(NotePlace.Container(container), "Secret", "texte")
        val t = app.note(NotePlace.Container(container), "Abîmée", "texte")
        app.vault.filesDone(uuidOf(container))
        val u = checkNotNull(app.vault.sealNewFile(s, "photo.png", byteArrayOf(1, 2, 3)))
        val row = checkNotNull(app.row(t))
        val damaged = checkNotNull(row.sealedBody).copyOf().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() }
        assertEquals(1, app.database.sealedDao().writeSealedText(t, checkNotNull(row.sealedHead), damaged))
        app.vault.lock(container)

        app.unlock(container)
        assertEquals(setOf(uuidPartOf(u)), sealedFiles(container))
        assertEquals(emptySet(), app.files.goneUuidsOf(uuidOf(container)))
    }

    // The other side of a sealed Drive conflict keeps its files until the owner has chosen
    @Test
    fun aSealedFileOnlyTheOtherSideOfAConflictNamesStays() = runBlocking {
        val container = app.container("Coffre")
        app.encrypt(container)
        val s = app.note(NotePlace.Container(container), "Secret", "texte")
        app.vault.filesDone(uuidOf(container))
        val u = checkNotNull(app.vault.sealNewFile(s, "photo.png", byteArrayOf(1, 2, 3)))
        type(s, "texte\n![photo]($u)")
        val theirs = checkNotNull(app.row(s))
        type(s, "texte")
        app.database.sealedDao().upsertSealedConflict(
            SealedConflictEntity(
                theirs.uuid, uuidOf(container), "f", "r", "sha", null, false,
                checkNotNull(theirs.sealedHead), checkNotNull(theirs.sealedBody), null, false,
            )
        )
        app.session.openNote(app.note(NotePlace.Container(app.container("Travail")), "Autre", "rien"))
        app.vault.lock(container)
        app.unlock(container)
        assertEquals(setOf(uuidPartOf(u)), sealedFiles(container))

        app.database.sealedDao().deleteSealedConflict(theirs.uuid)
        app.vault.lock(container)
        app.unlock(container)
        assertEquals(emptySet(), sealedFiles(container))
    }

    // Sealed notes come from Google Drive into a container (a note or an edit made elsewhere, a
    // crossing, an encryption made on another device) may name a plain file this device holds and
    // has no sealed copy of: the container waits for its files from before they are written, the
    // launch keeps the plain files, and the next unlock seals what its notes name
    @Test
    fun sealedNotesComeFromDriveKeepThePlainFilesUntilTheUnlockSealsThem() = runBlocking {
        val container = app.container("Coffre")
        app.encrypt(container)
        val uuid = uuidOf(container)
        app.vault.filesDone(uuid)
        app.note(NotePlace.Container(app.container("Travail")), "Autre", "rien")
        val x = file()
        // A sealed note that names it, written as Drive's pass writes one: no save of this device
        // said that the container waits for it (the save's own mark is taken away)
        app.note(NotePlace.Container(container), "Secret", "![photo]($x)")
        app.vault.stopFiles(uuid)
        app.files.noFilesLeft(uuid)
        app.vault.sealedNotesCome(uuid)
        assertTrue(app.files.filesAreLeft(uuid))
        app.vault.lock(container)

        assertEquals(emptySet(), aNewRun().cleanUpAtLaunch())
        assertEquals(setOf(x), plainFiles())

        app.unlock(container)
        app.vault.filesDone(uuid)
        assertEquals(setOf(uuidPartOf(x)), sealedFiles(container))
        assertFalse(app.files.filesAreLeft(uuid))
        app.vault.cleanUpFiles()
        assertEquals(emptySet(), plainFiles())
        assertEquals(emptySet(), storage.goneFileNames())
        assertEquals(emptyList(), app.rowsBreakingTheRule())
    }

    // The names the launch deletes are in the list for Drive BEFORE each file goes: a kill between
    // the two never leaves a file deleted here that Drive is not told of
    @Test
    fun theListForDriveIsWrittenBeforeAnyPlainFileGoes() = runBlocking {
        val listedWhenDeleted = mutableMapOf<String, Boolean>()
        val watching = object : FileStorageManager by storage {
            override suspend fun deleteFile(filePath: String): Boolean {
                val name = filePath.substringAfterLast('/')
                if (isAStoredName(name)) listedWhenDeleted[name] = name in storage.goneFileNames()
                return storage.deleteFile(filePath)
            }
        }
        app.note(NotePlace.Container(app.container("Travail")), "Note", "rien")
        val gone = setOf(file(), file(), file())

        assertEquals(gone, NoteFiles(watching, app.database, null, app.vault, session = { app.session }).cleanUpAtLaunch())
        assertEquals(gone.associateWith { true }, listedWhenDeleted)
    }

    // The same at the unlock of an encrypted container, for its sealed files
    @Test
    fun theListForDriveIsWrittenBeforeAnySealedFileGoes() = runBlocking {
        val listedWhenDeleted = mutableMapOf<String, Boolean>()
        val watched = object : ForwardingFileSystem(FileSystem.SYSTEM) {
            override fun delete(path: Path, mustExist: Boolean) {
                if (path.name.endsWith(".nfile")) {
                    val list = checkNotNull(path.parent) / "files.gone"
                    listedWhenDeleted[path.name] = exists(list) && path.name.removeSuffix(".nfile") in read(list) { readUtf8() }
                }
                super.delete(path, mustExist)
            }
        }
        VaultFixture(fileSystem = watched).use { other ->
            val container = other.container("Coffre")
            other.encrypt(container)
            val s = other.note(NotePlace.Container(container), "Secret", "texte")
            val uuid = checkNotNull(other.database.sealedDao().container(container)).uuid
            other.vault.filesDone(uuid)
            val u = checkNotNull(other.vault.sealNewFile(s, "photo.png", byteArrayOf(1, 2, 3)))
            other.vault.lock(container)
            other.unlock(container)
            assertEquals(emptySet(), other.files.sealedFileUuids(uuid))
            assertEquals(mapOf("${uuidPartOf(u)}.nfile" to true), listedWhenDeleted)
        }
    }

    // ---- THE SAME BYTES ----

    private val noteFiles by lazy { NoteFiles(storage, app.database, null, app.vault, session = { app.session }) }

    // Through the session, as the editor writes a line: the file, then its line, then the save
    private suspend fun add(files: NoteFiles, noteId: Long, name: String, bytes: ByteArray): String {
        app.session.openNote(noteId)
        val open = app.session.editorStateFlow.value
        val stored = files.batch(noteId, null, open.textFieldValue.text).store(name, name.substringAfterLast('.', ""), bytes).storedName
        app.session.edit(open.bufferId) { it.copy(text = it.text + "\n![${name.substringBeforeLast('.')}]($stored)\n") }
        app.session.flush()
        return stored
    }

    // Compared a piece of 1 MiB at a time: a difference in the last byte of a piece, in the first of
    // the next, or in the very last byte of the file is seen, and the same bytes are one file
    @Test
    fun aDifferenceAtAPieceBoundaryOrInTheLastByteIsAnotherFile() = runBlocking {
        val note = app.note(NotePlace.Container(app.container("Travail")), "Note", "texte")
        val piece = 1024 * 1024
        val bytes = ByteArray(2 * piece + 5) { (it % 251).toByte() }
        val first = add(noteFiles, note, "film.mp4", bytes)
        val others = listOf(piece - 1, piece, 2 * piece - 1, 2 * piece, bytes.lastIndex).map { at ->
            add(noteFiles, note, "film.mp4", bytes.copyOf().also { it[at] = (it[at] + 1).toByte() })
        }
        assertEquals(6, (others + first).toSet().size)
        assertEquals(first, add(noteFiles, note, "film.mp4", bytes.copyOf()))
        assertEquals((others + first).toSet(), plainFiles())
        assertContentEquals(bytes, File(app.folder, first).readBytes())
    }

    // A file of no byte at all is the same as another of none, and of no other
    @Test
    fun twoEmptyFilesAreOneFile() = runBlocking {
        val note = app.note(NotePlace.Container(app.container("Travail")), "Note", "texte")
        val empty = add(noteFiles, note, "vide.txt", ByteArray(0))
        assertEquals(empty, add(noteFiles, note, "vide.txt", ByteArray(0)))
        assertNotEquals(empty, add(noteFiles, note, "un.txt", ByteArray(1)))
        assertEquals(0, File(app.folder, empty).length())
    }

    // A file that grew since its size was listed (a download still being written under its name)
    // begins with the bytes being added and is not the same file
    @Test
    fun aFileLongerThanItsListedSizeIsNotTheSame() = runBlocking {
        val note = app.note(NotePlace.Container(app.container("Travail")), "Note", "texte")
        val bytes = ByteArray(5_000) { (it * 7).toByte() }
        val longer = file(bytes = bytes + byteArrayOf(1, 2, 3))
        type(note, "texte\n![photo]($longer)\n")
        val stale = object : FileStorageManager by storage {
            override suspend fun storedFileSizes(): Map<String, Long> = storage.storedFileSizes().mapValues { (name, size) -> if (name == longer) bytes.size.toLong() else size }
        }
        val added = add(NoteFiles(stale, app.database, null, app.vault, session = { app.session }), note, "photo.png", bytes)
        assertNotEquals(longer, added)
        assertContentEquals(bytes, File(app.folder, added).readBytes())
    }

    // A file stored in this run whose line is in no text yet (the picker has copied it, the editor
    // has not written its line) is not the running clean-up's to take: the next launch judges it
    @Test
    fun aFileStoredInThisRunWaitsForTheNextLaunch() = runBlocking {
        val note = app.note(NotePlace.Container(app.container("Travail")), "Note", "texte")
        app.session.openNote(note)
        val stored = noteFiles.batch(note, null, "texte").store("photo.png", "png", byteArrayOf(9, 8, 7)).storedName
        assertEquals(emptySet(), noteFiles.cleanUpAtLaunch())
        assertEquals(setOf(stored), plainFiles())
        assertEquals(setOf(stored), aNewRun().cleanUpAtLaunch())
    }

    // What the launch costs with the review's guards: 2,000 files, 500 notes of some length that
    // name four each, 100 files no note names, an encrypted container locked beside. Printed
    // (MEASURE) for the design; it runs in the app's scope, never on the thread of the screen
    @Test
    fun theLaunchsCleanUpOfTwoThousandFilesAndFiveHundredNotesIsQuick() = runBlocking {
        val plain = app.container("Travail")
        val container = app.container("Coffre")
        app.encrypt(container)
        app.vault.filesDone(uuidOf(container))
        app.vault.lock(container)
        val names = List(2_000) { file(bytes = ByteArray(2_000) { 1 }) }
        names.chunked(4).forEachIndexed { i, four ->
            val text = "Texte $i\n" + "du texte encore, et encore. ".repeat(150) + four.joinToString("\n") { "![photo]($it)" }
            app.database.noteDao().insertLast(NoteEntity(folderId = null, containerId = plain, title = "Note $i", content = text))
        }
        val orphans = List(100) { file() }.toSet()

        val (gone, first) = measureTimedValue { aNewRun().cleanUpAtLaunch() }
        val (none, again) = measureTimedValue { aNewRun().cleanUpAtLaunch() }
        println("MEASURE launch's clean-up, 2000 files, 500 notes, a locked container: 100 orphans ${first.inWholeMilliseconds} ms, nothing to delete ${again.inWholeMilliseconds} ms")
        assertEquals(orphans, gone)
        assertEquals(emptySet(), none)
        assertEquals(2_000, plainFiles().size)
        assertTrue(again.inWholeMilliseconds < 2_000, "the launch's clean-up took ${again.inWholeMilliseconds} ms")
    }
}
