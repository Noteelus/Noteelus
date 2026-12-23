package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.database.model.BorderCrossing
import com.melanoxy.noteelus.core.database.model.BorderExit
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.passesOut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okio.Buffer
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.ForwardingSink
import okio.IOException
import okio.Path
import okio.Sink
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

// What the review of lot K4 attacked (docs/design/encrypted-containers.md, « What the review of K4
// changed »): a plain file deleted while a note still needs it, a paste of several rows that fails
// half-way, the files' writes killed in the middle, a crossing beside a lock, keys and a files' job,
// and what changed between the question and its answer
class BorderHostileTest {

    private class Killed : Error()

    private val marker = "ZQX-hostile-7731"

    // The files' writes of a test: a file's bytes refused under one path (a full disk, a files' job
    // that stops there), or told one by one, so that a test can kill between two of them
    private class WatchedFiles : ForwardingFileSystem(FileSystem.SYSTEM) {
        @Volatile var refused: String? = null
        @Volatile var onOp: (String) -> Unit = {}

        override fun sink(file: Path, mustCreate: Boolean): Sink {
            if (file.name.endsWith(".part") && refused?.let { it in file.toString() } == true) throw IOException("no room left")
            onOp("sink ${file.name}")
            var told = false
            return object : ForwardingSink(super.sink(file, mustCreate)) {
                override fun write(source: Buffer, byteCount: Long) {
                    super.write(source, byteCount)
                    if (!told) {
                        told = true
                        onOp("written ${file.name}")
                    }
                }
            }
        }

        override fun atomicMove(source: Path, target: Path) {
            onOp("move ${target.name}")
            super.atomicMove(source, target)
        }

        override fun delete(path: Path, mustExist: Boolean) {
            onOp("delete ${path.name}")
            super.delete(path, mustExist)
        }
    }

    private suspend fun uuidOfContainer(app: VaultFixture, containerId: Long) = checkNotNull(app.database.sealedDao().container(containerId)).uuid

    private fun plainFile(app: VaultFixture, bytes: ByteArray, name: String = "photo.png"): String =
        storageFileName(name).also { File(app.folder, it).writeBytes(bytes) }

    private fun sealedFile(app: VaultFixture, containerUuid: String, storedName: String) =
        File(app.folder, "sealed/$containerUuid/${storedName.substringBefore('.')}.nfile")

    // A file as a note of this encrypted container shows it, once its files' job has run
    private suspend fun shown(app: VaultFixture, containerUuid: String, storedName: String): ByteArray? =
        app.vault.openPicture(app.files.shownPath(containerUuid, storedName))

    private val photo = "photo $marker ".repeat(4_000).encodeToByteArray()

    // ---- A PLAIN FILE SOMEONE STILL NEEDS ----

    // Two containers share a file (a note copied before either was encrypted). The first is encrypted
    // and its files sealed; the second is encrypted and its files' job stops before the file: the
    // plain copy is the only one the second has. The launch finds its sealed twin in the first and
    // no plain note naming it: it must stay, or the second container's note loses its picture
    @Test
    fun theLaunchLeavesAPlainFileAnotherEncryptedContainerStillWaitsFor() = runBlocking<Unit> {
        val watched = WatchedFiles()
        val copy = createTempDirectory("relaunched").toFile()
        val ids = VaultFixture(fileSystem = watched).use { app ->
            val one = app.container("Un")
            val two = app.container("Deux")
            val stored = plainFile(app, photo)
            app.note(NotePlace.Container(one), "Une", "![p]($stored)\n")
            app.note(NotePlace.Container(two), "Deux", "![p]($stored)\n")
            app.encrypt(one)
            app.vault.filesDone(uuidOfContainer(app, one))
            assertTrue(sealedFile(app, uuidOfContainer(app, one), stored).exists())
            assertTrue(File(app.folder, stored).exists(), "the plain note of the second still names it")
            watched.refused = "sealed/${uuidOfContainer(app, two)}"
            app.encrypt(two)
            app.vault.filesDone(uuidOfContainer(app, two))
            assertFalse(sealedFile(app, uuidOfContainer(app, two), stored).exists(), "the second container's job stopped before it")
            app.folder.copyRecursively(copy, overwrite = true)
            Triple(two, uuidOfContainer(app, two), stored)
        }
        VaultFixture(folder = copy).use { next ->
            next.vault.cleanUpFiles()
            assertTrue(File(next.folder, ids.third).exists(), "the only copy the second container has")
            next.unlock(ids.first)
            next.vault.filesDone(ids.second)
            assertContentEquals(photo, shown(next, ids.second, ids.third))
            assertFalse(File(next.folder, ids.third).exists(), "sealed in both now, named by no plain note: it goes")
        }
    }

    // The same two containers the other way round: the first one's files' job stopped, the second
    // one's runs to its end and must not delete the plain copy the first still waits for
    @Test
    fun aFilesJobLeavesThePlainCopyAnotherEncryptedContainerStillWaitsFor() = runBlocking<Unit> {
        val watched = WatchedFiles()
        VaultFixture(fileSystem = watched).use { app ->
            val one = app.container("Un")
            val two = app.container("Deux")
            val stored = plainFile(app, photo)
            app.note(NotePlace.Container(one), "Une", "![p]($stored)\n")
            app.note(NotePlace.Container(two), "Deux", "![p]($stored)\n")
            val uuidOne = uuidOfContainer(app, one)
            watched.refused = "sealed/$uuidOne"
            app.encrypt(one)
            app.vault.filesDone(uuidOne)
            app.encrypt(two)
            app.vault.filesDone(uuidOfContainer(app, two))
            assertContentEquals(photo, shown(app, uuidOfContainer(app, two), stored))
            assertTrue(File(app.folder, stored).exists(), "the first container has no other copy")
            watched.refused = null
            app.vault.resumeFiles(one)
            app.vault.filesDone(uuidOne)
            assertContentEquals(photo, shown(app, uuidOne, stored))
            assertFalse(File(app.folder, stored).exists(), "both sealed: the plain copy goes with the last job")
        }
    }

    // A container whose files' job stopped: two of its notes name one file, still plain. One of them
    // is moved into another encrypted container; the note that stays must keep its file
    @Test
    fun aNoteMovedOutOfAContainerWhoseFilesWaitLeavesTheFileToTheNoteThatStays() = runBlocking<Unit> {
        val watched = WatchedFiles()
        VaultFixture(fileSystem = watched).use { app ->
            val first = app.container("Coffre")
            val second = app.container("Second")
            app.encrypt(second)
            val stored = plainFile(app, photo)
            val moved = app.note(NotePlace.Container(first), "Part", "![p]($stored)\n")
            app.note(NotePlace.Container(first), "Reste", "![p]($stored)\n")
            val uuidFirst = uuidOfContainer(app, first)
            watched.refused = "sealed/$uuidFirst"
            app.encrypt(first)
            app.vault.filesDone(uuidFirst)
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(moved, NotePlace.Container(second), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            assertContentEquals(photo, shown(app, uuidOfContainer(app, second), stored))
            assertTrue(File(app.folder, stored).exists(), "the note that stays has no other copy")
            watched.refused = null
            app.vault.resumeFiles(first)
            app.vault.filesDone(uuidFirst)
            assertContentEquals(photo, shown(app, uuidFirst, stored))
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // A line that names a plain note's file is pasted into a note of an encrypted container: until
    // its files' job runs again, the plain copy is the only one that note has. The plain note then
    // goes into another encrypted container: the file must stay for the first
    @Test
    fun aLinePastedIntoASealedNoteKeepsItsFileWhenThePlainNoteCrossesElsewhere() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val first = app.container("Coffre")
            val second = app.container("Second")
            app.encrypt(first)
            app.encrypt(second)
            val uuidFirst = uuidOfContainer(app, first)
            app.vault.filesDone(uuidFirst)
            val stored = plainFile(app, photo)
            val source = app.note(NotePlace.Container(plain), "Source", "![p]($stored)\n")
            val sealedNote = app.note(NotePlace.Container(first), "Dedans", "avant\n")
            app.session.openNote(sealedNote)
            app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + "![p]($stored)\n") }
            app.session.flush()
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(source, NotePlace.Container(second), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            app.vault.lock(first)
            app.unlock(first)
            app.vault.filesDone(uuidFirst)
            assertContentEquals(photo, shown(app, uuidFirst, stored))
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // What the launch's clean-up deletes and what it leaves, name by name: a twin no plain note names
    // goes; one a note of the Corbeille names stays, one named in the other case stays (a disk that
    // ignores case serves it), a file whose name is not one the app writes is never touched, and the
    // twin of a file sealed in a container that is no longer encrypted is nobody's twin
    @Test
    fun theLaunchDeletesOnlyThePlainTwinsNoPlainNoteNeeds() = runBlocking<Unit> {
        val copy = createTempDirectory("relaunched").toFile()
        val names = mutableMapOf<String, String>()
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val uuid = uuidOfContainer(app, coffre)
            app.vault.filesDone(uuid)
            // Each of them copied into the encrypted container: a sealed twin, the plain note keeps its own
            suspend fun shared(key: String, text: (String) -> String): Long {
                val stored = plainFile(app, "$key $marker".encodeToByteArray(), "$key.png")
                names[key] = stored
                val id = app.note(NotePlace.Container(plain), key, text(stored))
                assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(id, NotePlace.Container(coffre), isCut = false, copySuffix = "(copie)", exits = app.vault.passesOut()))
                assertTrue(sealedFile(app, uuid, stored).exists())
                return id
            }
            shared("named") { "![p]($it)\n" }
            app.repository.deleteNote(shared("corbeille") { "![p]($it)\n" })
            val unnamed = shared("unnamed") { "![p]($it)\n" }
            app.database.noteDao().updateContentNote(unnamed, "plus de fichier", System.currentTimeMillis())
            // Named in the other case than the disk's: the same file where the disk ignores case
            val upper = shared("upper") { "![p]($it)\n" }
            app.database.noteDao().updateContentNote(upper, "![p](${names.getValue("upper").uppercase()})\n", System.currentTimeMillis())
            // Not a name the app writes, though its start is the uuid of a sealed file
            names["foreign"] = names.getValue("unnamed").substringBefore('.').uppercase() + ".PNG.bak"
            File(app.folder, names.getValue("foreign")).writeText("à moi")
            app.folder.copyRecursively(copy, overwrite = true)
        }
        VaultFixture(folder = copy).use { next ->
            next.vault.cleanUpFiles()
            assertTrue(File(next.folder, names.getValue("named")).exists(), "a plain note names it")
            assertTrue(File(next.folder, names.getValue("corbeille")).exists(), "a note of the Corbeille names it: Restaurer brings it back")
            assertTrue(File(next.folder, names.getValue("upper")).exists(), "named in the other case")
            assertFalse(File(next.folder, names.getValue("unnamed")).exists(), "no plain note names it, its sealed twin is whole")
            assertTrue(next.folder.list().orEmpty().any { it.equals(names.getValue("foreign"), ignoreCase = true) }, "not a name the app writes")
        }
    }

    // ---- ALL OR NOTHING ----

    // Two notes out at once, the second one's file damaged: neither moves, and the plain file the
    // first had already got is taken back
    @Test
    fun aDamagedFileOfTheSecondRowLeavesBothRowsSealedAndNoFileInClear() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val uuid = uuidOfContainer(app, coffre)
            val a = plainFile(app, "un $marker ".repeat(2_000).encodeToByteArray(), "a.png")
            val b = plainFile(app, "deux $marker ".repeat(2_000).encodeToByteArray(), "b.png")
            val one = app.note(NotePlace.Container(plain), "Une $marker", "un $marker\n![a]($a)\n")
            val two = app.note(NotePlace.Container(plain), "Deux $marker", "deux $marker\n![b]($b)\n")
            val goIn = RowsPaste(listOf(PastedRow.Note(one), PastedRow.Note(two)), true, NotePlace.Container(coffre), null)
            assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(goIn, "(copie)", exits = app.vault.passesOut()))
            sealedFile(app, uuid, b).let { file -> file.writeBytes(file.readBytes().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }) }
            val sealedA = sealedFile(app, uuid, a).readBytes()

            val out = RowsPaste(listOf(PastedRow.Note(one), PastedRow.Note(two)), true, NotePlace.Container(plain), null)
            assertEquals(PasteOutcome.Damaged, app.repository.pasteAcross(out, "(copie)", exits = app.vault.passesOut()))
            assertNotNull(checkNotNull(app.row(one)).sealedHead)
            assertNotNull(checkNotNull(app.row(two)).sealedHead)
            assertEquals(coffre, checkNotNull(app.row(one)).containerId)
            assertContentEquals(sealedA, sealedFile(app, uuid, a).readBytes())
            assertFalse(File(app.folder, a).exists(), "the plain file made for the first row is taken back")
            assertFalse(File(app.folder, b).exists())
            assertEquals(emptyList(), app.folder.list().orEmpty().filter { it.endsWith(".part") })
            app.checkpoint()
            assertEquals(emptyList(), app.filesHolding(marker))
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // The disk full while the second file is sealed: said as a refusal, nothing moved, the first
    // file's sealed copy taken back, no part left
    @Test
    fun aDiskFullWhileSealingTheSecondFileMovesNothingAndSaysSo() = runBlocking<Unit> {
        val watched = WatchedFiles()
        VaultFixture(fileSystem = watched).use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val uuid = uuidOfContainer(app, coffre)
            app.vault.filesDone(uuid)
            val a = plainFile(app, "un".repeat(9_000).encodeToByteArray(), "a.png")
            val b = plainFile(app, "deux".repeat(9_000).encodeToByteArray(), "b.png")
            val one = app.note(NotePlace.Container(plain), "Une", "un\n![a]($a)\n")
            val two = app.note(NotePlace.Container(plain), "Deux", "deux\n![b]($b)\n")
            watched.refused = "sealed/$uuid/${b.substringBefore('.')}"
            val goIn = RowsPaste(listOf(PastedRow.Note(one), PastedRow.Note(two)), true, NotePlace.Container(coffre), null)
            assertEquals(PasteOutcome.NoRoom, app.repository.pasteAcross(goIn, "(copie)", exits = app.vault.passesOut()))
            assertEquals(plain, checkNotNull(app.row(one)).containerId)
            assertNull(checkNotNull(app.row(one)).sealedHead)
            assertNull(checkNotNull(app.row(two)).sealedHead)
            assertTrue(File(app.folder, a).exists() && File(app.folder, b).exists())
            // The key's fingerprint stays beside the sealed files, whatever they are
            assertEquals(emptyList(), File(app.folder, "sealed/$uuid").list().orEmpty().toList() - "key.fp", "no sealed copy, no part")
            watched.refused = null
            assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(goIn, "(copie)", exits = app.vault.passesOut()))
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // Rows that do not cross, copied by their own transactions inside the border's (a plain folder,
    // a folder inside the encrypted container), then a row that is gone: the copies made are undone
    @Test
    fun aRowGoneAfterCopiesOfPlainAndSealedFoldersUndoesTheCopies() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val other = app.container("Autre")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val plainFolder = app.folder("Dossier", plain)
            app.note(NotePlace.Folder(plainFolder), "Dans le dossier", "texte")
            val sealedFolder = app.folder("Scellé", coffre)
            app.note(NotePlace.Folder(sealedFolder), "Dedans", "texte scellé")
            val crossing = app.note(NotePlace.Container(coffre), "Sort", "sort")
            val gone = app.note(NotePlace.Container(plain), "Partie", "partie")
            app.repository.deleteNote(gone)
            suspend fun counts() = listOf(plain, other, coffre).map { c ->
                app.database.sealedDao().foldersOfContainer(c).size to app.database.sealedDao().notesOfContainer(c).size
            }
            val before = counts()

            // A plain folder copied to a plain container, a sealed note copied out, then the row gone
            val toPlain = RowsPaste(listOf(PastedRow.Folder(plainFolder), PastedRow.Note(crossing), PastedRow.Note(gone)), false, NotePlace.Container(other), other)
            assertEquals(PasteOutcome.SourceGone, app.repository.pasteAcross(toPlain, "(copie)", exits = app.vault.passesOut()))
            assertEquals(before, counts(), "the plain folder's copy is undone")

            // A folder of the encrypted container copied inside it, a plain note copied in, then the row gone
            val plainNote = app.note(NotePlace.Container(plain), "Entre", "entre")
            val beforeIn = counts()
            val toSealed = RowsPaste(listOf(PastedRow.Folder(sealedFolder), PastedRow.Note(plainNote), PastedRow.Note(gone)), false, NotePlace.Container(coffre), coffre)
            assertEquals(PasteOutcome.SourceGone, app.repository.pasteAcross(toSealed, "(copie)", exits = app.vault.passesOut()))
            assertEquals(beforeIn, counts(), "the sealed folder's copy is undone")
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // ---- A KILL IN THE MIDDLE OF A FILE ----

    // BorderKillTest kills between the border's own steps. Here the kill falls at every write of a
    // file: before it is made, once its first bytes are on the disk, before it is put in place, before
    // each deletion. At the next launch the note is whole on one side, and sealed, nothing of it is
    // readable anywhere before any unlock (the start of a file opened for a move out included)
    private fun killedAtEachWrite(name: String, moveOut: Boolean) = runBlocking<Unit> {
        class Scene(val uuid: String, val text: String, val files: Map<String, ByteArray>)
        suspend fun prepare(app: VaultFixture): Pair<Scene, suspend () -> PasteOutcome> {
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            app.vault.filesDone(uuidOfContainer(app, coffre))
            val files = (1..2).associate { i ->
                val bytes = "fichier $i $marker ".repeat(3_000 * i).encodeToByteArray()
                plainFile(app, bytes, "piece$i.png") to bytes
            }
            val text = "Le texte $marker\n" + files.keys.joinToString("") { "![p]($it)\n" }
            val noteId = app.note(NotePlace.Container(plain), "Titre $marker", text)
            val scene = Scene(checkNotNull(app.row(noteId)).uuid, text, files)
            if (!moveOut) return scene to { app.repository.pasteNote(noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()) }
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            return scene to { app.repository.pasteNote(noteId, NotePlace.Container(plain), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()) }
        }
        val ops = mutableListOf<String>()
        WatchedFiles().let { watched ->
            VaultFixture(fileSystem = watched).use { app ->
                val (_, cross) = prepare(app)
                watched.onOp = { synchronized(ops) { ops += it } }
                assertEquals(PasteOutcome.Pasted, cross())
                watched.onOp = {}
            }
        }
        assertTrue(ops.size >= 8, "$name: $ops")
        for (k in 1..ops.size) {
            val copy = createTempDirectory("killed").toFile()
            val watched = WatchedFiles()
            val scene: Scene
            VaultFixture(fileSystem = watched).use { app ->
                val (made, cross) = prepare(app)
                scene = made
                var at = 0
                var killed = false
                watched.onOp = {
                    val now = synchronized(ops) { ++at }
                    if (now == k) {
                        app.folder.copyRecursively(copy, overwrite = true)
                        killed = true
                    }
                    // The app is gone: nothing more is written
                    if (killed) throw Killed()
                }
                try {
                    cross()
                } catch (gone: Killed) {
                    // The app is gone
                }
                watched.onOp = {}
                assertTrue(killed, "$name: not killed at ${ops[k - 1]}")
            }
            val at = "$name, killed at ${ops[k - 1]} ($k)"
            VaultFixture(folder = copy).use { next ->
                next.vault.cleanUpFiles()
                val row = next.database.noteDao().getNotesByUuidsFlow(listOf(scene.uuid)).first().single()
                if (row.sealedHead != null) {
                    next.checkpoint()
                    assertEquals(emptyList(), next.filesHolding(marker), "before any unlock, $at")
                }
                val coffre = next.database.sealedDao().encryptedContainers().single()
                next.unlock(coffre.id)
                next.vault.filesDone(coffre.uuid)
                val opened = checkNotNull(next.repository.getNoteById(row.id).first()) { "it opens, $at" }
                assertEquals(scene.text, opened.content, at)
                val side = next.vault.containerOfNote(row.id)?.uuid
                for ((file, bytes) in scene.files) {
                    val read = if (side == null) File(next.folder, file).takeIf { it.exists() }?.readBytes() else shown(next, side, file)
                    assertContentEquals(bytes, read, "$file, $at")
                }
                assertEquals(emptyList(), next.rowsBreakingTheRule(), at)
                assertEquals(emptyList(), next.folder.list().orEmpty().filter { it.endsWith(".part") }, "no start of a file in clear, $at")
            }
            copy.deleteRecursively()
        }
    }

    @Test
    fun aKillAtAnyWriteOfAFileOfAMoveInLeavesTheNoteWholeOnOneSide() = killedAtEachWrite("in", moveOut = false)

    @Test
    fun aKillAtAnyWriteOfAFileOfAMoveOutLeavesTheNoteWholeOnOneSide() = killedAtEachWrite("out", moveOut = true)

    // ---- THE ORDER OF THE LOCKS ----

    // A crossing in, a crossing out, a lock, « Reprendre » and keys typed into the note that crosses,
    // all at once, round after round: none waits on another for ever, each note is there once with its
    // text, and what was typed into the open note is in it, sealed or not
    @Test
    fun crossingsALockAFilesJobAndKeysAtOnceNeverWaitOnEachOther() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val uuid = uuidOfContainer(app, coffre)
            val stored = plainFile(app, photo)
            val typed = app.note(NotePlace.Container(plain), "Tapée", "début\n![p]($stored)\n")
            val other = app.note(NotePlace.Container(coffre), "Autre", "autre texte")
            val random = Random(7)
            repeat(25) { round ->
                if (!app.vault.isOpen(uuid)) app.unlock(coffre)
                app.session.openNote(typed)
                val typedTo = if (app.vault.containerOfNote(typed) == null) coffre else plain
                val otherTo = if (app.vault.containerOfNote(other) == null) coffre else plain
                val done = app.scope.async {
                    coroutineScope {
                        val actions = listOf<suspend () -> Unit>(
                            { app.repository.pasteNote(typed, NotePlace.Container(typedTo), true, "(copie)", exits = app.vault.passesOut()) },
                            { app.repository.pasteNote(other, NotePlace.Container(otherTo), true, "(copie)", exits = app.vault.passesOut()) },
                            { app.vault.lock(coffre) },
                            { app.vault.resumeFiles(coffre) },
                            {
                                repeat(4) {
                                    val state = app.session.editorStateFlow.value
                                    if (state.noteId == typed) app.session.edit(state.bufferId) { it.copy(text = it.text + "x") }
                                    app.session.flush()
                                }
                            },
                        ).shuffled(random)
                        actions.forEach { action -> launch(Dispatchers.Default) { action() } }
                    }
                }
                withTimeoutOrNull(60_000) { done.await() } ?: fail("round $round: a crossing, a lock, a files' job or a save waits for ever")
                app.session.flush()
                if (!app.vault.isOpen(uuid)) app.unlock(coffre)
                app.vault.filesDone(uuid)
                assertEquals(emptyList(), app.rowsBreakingTheRule(), "round $round")
                val text = checkNotNull(app.repository.getNoteById(typed).first()).content
                assertTrue(Regex("début\n!\\[p]\\([^)]+\\)\nx*").matches(text), "round $round: $text")
                assertEquals("autre texte", checkNotNull(app.repository.getNoteById(other).first()).content, "round $round")
                val side = app.vault.containerOfNote(typed)?.uuid
                val read = if (side == null) File(app.folder, stored).takeIf { it.exists() }?.readBytes() else shown(app, side, stored)
                assertContentEquals(photo, read, "round $round")
            }
        }
    }

    // The launch's clean-up deletes a plain file whose sealed twin is whole and that no plain note
    // names: exactly what a move out has made, between its file opened and its rows written. It
    // waits for the crossing (the vault's turn), or the note would come out without its file
    @Test
    fun theLaunchsCleanUpWaitsForACrossingThatHasOpenedItsFile() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            app.vault.filesDone(uuidOfContainer(app, coffre))
            val stored = plainFile(app, photo)
            val noteId = app.note(NotePlace.Container(plain), "Photo", "![p]($stored)\n")
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            assertFalse(File(app.folder, stored).exists())

            var cleanUp: kotlinx.coroutines.Job? = null
            checkNotNull(app.repository.border).step = { step ->
                if (step == "file" && cleanUp == null) {
                    assertTrue(File(app.folder, stored).exists(), "the move out has opened its file")
                    cleanUp = app.scope.launch { app.vault.cleanUpFiles() }
                    // Time enough for it to delete the file, were nothing holding it back
                    kotlinx.coroutines.delay(1_500)
                }
            }
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(noteId, NotePlace.Container(plain), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            checkNotNull(app.repository.border).step = {}
            checkNotNull(cleanUp).join()
            assertContentEquals(photo, File(app.folder, stored).takeIf { it.exists() }?.readBytes(), "the note came out with its file")
            assertEquals("![p]($stored)\n", checkNotNull(app.row(noteId)).content)
        }
    }

    // ---- BETWEEN THE QUESTION AND ITS ANSWER ----

    // The explorer asks, the owner answers later: what the note became meanwhile is what moves, or
    // nothing does
    @Test
    fun whatChangedBetweenTheQuestionAndTheAnswerMovesAsItIsNowOrNotAtAll() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val target = app.folder("Cible", plain)

            // Typed meanwhile: its last keys leave with it
            val edited = app.note(NotePlace.Container(coffre), "Tapée", "avant")
            val out = RowsPaste(listOf(PastedRow.Note(edited)), true, NotePlace.Folder(target), null)
            assertEquals(1, (app.repository.crossingOf(out) as BorderCrossing.Crosses).leaving)
            app.session.openNote(edited)
            app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = "avant et après") }
            assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(out, "(copie)", exits = app.vault.passesOut()))
            assertEquals("avant et après", checkNotNull(app.row(edited)).content)
            assertEquals(edited, app.session.editorStateFlow.value.noteId)
            assertEquals(target, app.session.editorStateFlow.value.folderId)

            // Deleted meanwhile: nothing moves
            val deleted = app.note(NotePlace.Container(coffre), "Supprimée", "texte")
            val outDeleted = RowsPaste(listOf(PastedRow.Note(deleted)), true, NotePlace.Folder(target), null)
            app.repository.crossingOf(outDeleted)
            app.repository.deleteNote(deleted)
            assertEquals(PasteOutcome.SourceGone, app.repository.pasteAcross(outDeleted, "(copie)", exits = app.vault.passesOut()))
            assertNotNull(checkNotNull(app.row(deleted)).sealedHead)
            assertNotNull(checkNotNull(app.row(deleted)).deletedAt)

            // Locked meanwhile (the time away): nothing moves, nothing is opened
            val locked = app.note(NotePlace.Container(coffre), "Verrouillée", "texte $marker")
            val outLocked = RowsPaste(listOf(PastedRow.Note(locked)), true, NotePlace.Folder(target), null)
            app.repository.crossingOf(outLocked)
            app.vault.lock(coffre)
            assertEquals(PasteOutcome.Locked, app.repository.pasteAcross(outLocked, "(copie)", exits = app.vault.passesOut()))
            assertNotNull(checkNotNull(app.row(locked)).sealedHead)
            assertEquals(coffre, checkNotNull(app.row(locked)).containerId)
            app.unlock(coffre)

            // The target deleted meanwhile
            val staying = app.note(NotePlace.Container(coffre), "Reste", "texte")
            val outNowhere = RowsPaste(listOf(PastedRow.Note(staying)), true, NotePlace.Folder(target), null)
            app.repository.crossingOf(outNowhere)
            app.repository.deleteFolder(target)
            assertEquals(PasteOutcome.TargetGone, app.repository.pasteAcross(outNowhere, "(copie)", exits = app.vault.passesOut()))
            assertNotNull(checkNotNull(app.row(staying)).sealedHead)

            // A note added to a folder meanwhile leaves with it: the whole folder is on one side
            val folder = app.folder("Dossier", coffre)
            app.note(NotePlace.Folder(folder), "Une", "une")
            val outFolder = RowsPaste(listOf(PastedRow.Folder(folder)), true, null, plain)
            assertEquals(1, (app.repository.crossingOf(outFolder) as BorderCrossing.Crosses).leaving)
            val added = app.note(NotePlace.Folder(folder), "Ajoutée", "ajoutée")
            assertEquals(PasteOutcome.Pasted, app.repository.pasteAcross(outFolder, "(copie)", exits = app.vault.passesOut()))
            assertEquals("ajoutée", checkNotNull(app.row(added)).content)
            assertEquals(emptyList(), app.rowsBreakingTheRule())
        }
    }

    // ---- THE QUESTION'S COUNT ----

    @Test
    fun theQuestionCountsEveryNoteThatLeavesAndNamesTheFirstContainer() = runBlocking<Unit> {
        VaultFixture().use { app ->
            val plain = app.container("Travail")
            val first = app.container("Coffre")
            val second = app.container("Second")
            app.encrypt(first)
            app.encrypt(second)
            val folder = app.folder("Dossier", first)
            app.note(NotePlace.Folder(folder), "Une", "une")
            app.repository.deleteNote(app.note(NotePlace.Folder(folder), "Corbeille", "jetée"))
            val fromSecond = app.note(NotePlace.Container(second), "Du second", "texte")
            val plainNote = app.note(NotePlace.Container(plain), "Claire", "claire")
            val coffre = checkNotNull(app.database.sealedDao().container(first))

            // Moved: the folder's note of the Corbeille leaves in clear too, and is counted; the plain
            // note is one of the notes moved, not one that leaves
            val moved = RowsPaste(listOf(PastedRow.Folder(folder), PastedRow.Note(fromSecond), PastedRow.Note(plainNote)), true, NotePlace.Container(plain), plain)
            val secondEntity = checkNotNull(app.database.sealedDao().container(second))
            // Each container left is an exit, its password asked with the notes that leave it (the
            // owner's decision of 14 November)
            assertEquals(
                BorderCrossing.Crosses(leaving = 3, notes = 4, from = coffre, exits = listOf(BorderExit(coffre, 2, null), BorderExit(secondEntity, 1, null))),
                app.repository.crossingOf(moved),
            )
            // Copied: the Corbeille's note is not copied, not counted
            assertEquals(
                BorderCrossing.Crosses(leaving = 2, notes = 3, from = coffre, exits = listOf(BorderExit(coffre, 1, null), BorderExit(secondEntity, 1, null))),
                app.repository.crossingOf(moved.copy(isCut = false)),
            )
            // One of them locked: its password first, nothing of it named but the container
            app.vault.lock(second)
            assertEquals(second, (app.repository.crossingOf(moved) as BorderCrossing.Locked).container.id)
        }
    }
}
