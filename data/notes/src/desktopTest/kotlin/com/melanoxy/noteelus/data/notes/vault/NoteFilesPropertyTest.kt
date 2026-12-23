package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.passesOut
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Random adds, lines taken out, notes to the Corbeille and back, the Corbeille emptied, moves across
// the border, locks and unlocks, and launches, over a small set of contents (two of one size, the
// same name for all): after each step every line of every note names a file that is there with its
// bytes, a file added again on a side that holds it named is never copied, and the rule of §3
// holds. At the end, once each container was opened and the app launched again, no file is left
// that no note names, and no content is in clear on the disk but in a plain note's file
// (docs/design/note-files.md)
class NoteFilesPropertyTest {

    @Test
    fun randomStepsKeepEveryNamedFileAndEndWithNoFileNoNoteNames() = runBlocking<Unit> {
        val counts = (1..6).map { seed -> VaultFixture().use { app -> sequence(app, seed) } }
        // The test proves nothing without enough of each
        val (adds, crossings, reused) = Triple(counts.sumOf { it.first }, counts.sumOf { it.second }, counts.sumOf { it.third })
        println("PROPERTY $adds adds, $reused found again, $crossings crossings over ${counts.size} seeds")
        assertTrue(adds >= 60 && crossings >= 12 && reused >= 15, "$adds adds, $crossings crossings, $reused found again")
    }

    private class Side(val containerId: Long, val uuid: String?) // uuid null: the plain container

    private suspend fun sequence(app: VaultFixture, seed: Int, steps: Int = 45): Triple<Int, Int, Int> {
        val random = Random(seed)
        val storage = FolderFileStorageManager(app.folder)
        val documentFiles = DocumentFileRepositoryImp(app.database.documentFileDao())
        fun aNewRun() = NoteFiles(storage, app.database, documentFiles, app.vault, session = { app.session })
        var noteFiles = aNewRun()
        val dao = app.database.sealedDao()

        // Long enough that no sealed file holds one by chance: three bytes are found in the 70 KB of
        // a sealed file about once in 240 files (the review met it on seed 3)
        val markers = listOf("MQA-aaaaaaaa", "MQB-bbbbbbbb", "MQC-cccccccc", "MQD-d")
        val contents = listOf(
            ("MQA-" + "a".repeat(2_996)).encodeToByteArray(),
            ("MQB-" + "b".repeat(2_996)).encodeToByteArray(), // the size of the first
            ("MQC-" + "c".repeat(69_996)).encodeToByteArray(), // two chunks once sealed
            "MQD-d".encodeToByteArray(),
        )
        val contentOfUuid = mutableMapOf<String, Int>()

        val plain = Side(app.container("Travail"), null)
        val sealed = listOf("Coffre", "Second").map { name ->
            val id = app.container(name)
            app.encrypt(id)
            Side(id, checkNotNull(dao.container(id)).uuid)
        }
        val sides = listOf(plain) + sealed
        sealed.forEach { app.vault.filesDone(checkNotNull(it.uuid)) }
        for (side in sides) repeat(2) { app.note(NotePlace.Container(side.containerId), "Note ${side.containerId}-$it", "texte $it") }
        val log = mutableListOf<String>()

        suspend fun open(side: Side) {
            if (side.uuid != null && !app.vault.isOpen(side.uuid)) app.unlock(side.containerId)
        }
        suspend fun sideOf(noteId: Long): Side {
            val row = checkNotNull(app.row(noteId))
            val containerId = row.containerId ?: checkNotNull(dao.folder(checkNotNull(row.folderId))).containerId
            return sides.single { it.containerId == containerId }
        }
        // A note of a locked container has no text to read: none of its lines is looked at
        suspend fun textOf(noteId: Long): String {
            val row = app.row(noteId) ?: return ""
            if (row.sealedHead == null) return row.content
            val side = sideOf(noteId)
            val key = app.vault.keyOf(checkNotNull(side.uuid)) ?: return ""
            // The Corbeille's too, which the repository does not open
            return checkNotNull(app.vault.fullCopy(key, row)) { "note $noteId does not open" }.content
        }
        fun plainFiles(): Map<String, ByteArray> =
            app.folder.listFiles().orEmpty().filter { it.isFile && isAStoredName(it.name) }.associate { it.name to it.readBytes() }
        fun sealedUuids(side: Side): Set<String> = app.files.sealedFileUuids(checkNotNull(side.uuid))
        suspend fun bytesOn(side: Side, name: String): ByteArray? =
            if (side.uuid == null) File(app.folder, name).takeIf { it.isFile }?.readBytes()
            else app.vault.openPicture(app.files.shownPath(side.uuid, name))
        suspend fun allNotes(): List<NoteEntity> = sides.flatMap { dao.notesOfContainer(it.containerId) }
        // The files a side holds with these bytes and that a note of that side names
        suspend fun namedFilesWith(side: Side, bytes: ByteArray): Set<String> {
            val named = allNotes().filter { sideOf(it.id) == side }.flatMap { attachmentNamesOf(textOf(it.id)) }
            return named.filter { bytesOn(side, it)?.contentEquals(bytes) == true }.map { checkNotNull(uuidPartOf(it)) }.toSet()
        }
        suspend fun countWith(side: Side, bytes: ByteArray): Int =
            if (side.uuid == null) plainFiles().values.count { it.contentEquals(bytes) }
            else sealedUuids(side).count { bytesOn(side, "$it.png")?.contentEquals(bytes) == true }

        // Every line of every note of an open side names a file of that side, with its bytes
        suspend fun everyLineHasItsFile(at: String) {
            for (note in allNotes()) {
                val side = sideOf(note.id)
                if (side.uuid != null && !app.vault.isOpen(side.uuid)) continue
                for (name in attachmentNamesOf(textOf(note.id))) {
                    val want = contents[contentOfUuid.getValue(checkNotNull(uuidPartOf(name)))]
                    assertContentEquals(want, bytesOn(side, name), "seed $seed, $at: $name of note ${note.id}\n${log.joinToString("\n")}")
                }
            }
            assertEquals(emptyList(), app.rowsBreakingTheRule(), "seed $seed, $at")
        }

        var adds = 0
        var reused = 0
        var crossings = 0
        repeat(steps) { step ->
            val notes = allNotes()
            val live = notes.filter { it.deletedAt == null }
            when (random.nextInt(12)) {
                0, 1, 2, 10, 11 -> {
                    val note = live.random(random)
                    val side = sideOf(note.id)
                    open(side)
                    val k = random.nextInt(contents.size)
                    app.session.openNote(note.id)
                    app.session.flush()
                    val eligible = namedFilesWith(side, contents[k])
                    val before = countWith(side, contents[k])
                    val openText = app.session.editorStateFlow.value.textFieldValue.text
                    val stored = noteFiles.batch(note.id, null, openText).store("photo.png", "png", contents[k]).storedName
                    val uuid = checkNotNull(uuidPartOf(stored))
                    contentOfUuid.putIfAbsent(uuid, k)
                    assertEquals(k, contentOfUuid[uuid], "seed $seed: a file of other bytes taken")
                    app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = it.text + "\n![photo]($stored)\n") }
                    app.session.flush()
                    adds++
                    val after = countWith(side, contents[k])
                    log += "$step add $k to note ${note.id} (${side.containerId}): $stored, eligible $eligible, $before -> $after"
                    if (eligible.isNotEmpty()) {
                        assertEquals(before, after, "seed $seed: a file the side holds named was copied again\n${log.joinToString("\n")}")
                    } else {
                        assertTrue(after == before || after == before + 1, "seed $seed: ${log.last()}")
                    }
                    if (after == before) reused++
                }
                3 -> {
                    val note = notes.filter { "![" in textOf(it.id) }.randomOrNull(random) ?: return@repeat
                    open(sideOf(note.id))
                    if (note.deletedAt != null) return@repeat
                    app.session.openNote(note.id)
                    val lines = app.session.editorStateFlow.value.textFieldValue.text.lines()
                    val taken = lines.indices.filter { "![" in lines[it] }.random(random)
                    app.session.edit(app.session.editorStateFlow.value.bufferId) { it.copy(text = lines.filterIndexed { i, _ -> i != taken }.joinToString("\n")) }
                    app.session.flush()
                    log += "$step line taken out of note ${note.id}"
                }
                4 -> {
                    val note = live.random(random)
                    open(sideOf(note.id))
                    app.repository.deleteNote(note.id)
                    log += "$step note ${note.id} to the Corbeille"
                }
                5 -> {
                    val note = notes.filter { it.deletedAt != null }.randomOrNull(random) ?: return@repeat
                    open(sideOf(note.id))
                    app.repository.restoreNote(note.id)
                    log += "$step note ${note.id} restored"
                }
                6 -> {
                    app.repository.emptyTrash()
                    log += "$step Corbeille emptied"
                }
                7 -> {
                    val note = live.random(random)
                    val from = sideOf(note.id)
                    val to = sides.filter { it != from }.random(random)
                    open(from)
                    open(to)
                    val outcome = app.repository.pasteNote(note.id, NotePlace.Container(to.containerId), true, "(copie)", exits = app.vault.passesOut())
                    sealed.forEach { if (app.vault.isOpen(checkNotNull(it.uuid))) app.vault.filesDone(it.uuid) }
                    log += "$step note ${note.id} moved from ${from.containerId} to ${to.containerId}: $outcome"
                    assertEquals(PasteOutcome.Pasted, outcome, "seed $seed: ${log.last()}")
                    crossings++
                }
                8 -> {
                    val side = sealed.random(random)
                    if (app.vault.isOpen(checkNotNull(side.uuid))) app.vault.lock(side.containerId) else app.unlock(side.containerId)
                    app.vault.filesDone(side.uuid)
                    log += "$step lock or unlock ${side.containerId}"
                }
                9 -> {
                    // The next launch: nothing of this run in memory, every container locked
                    sealed.forEach { if (app.vault.isOpen(checkNotNull(it.uuid))) app.vault.lock(it.containerId) }
                    app.session.openNote(app.note(NotePlace.Container(plain.containerId), "Lancement $step", "rien"))
                    noteFiles = aNewRun()
                    app.vault.cleanUpFiles()
                    val gone = noteFiles.cleanUpAtLaunch()
                    log += "$step launch: $gone gone"
                }
            }
            everyLineHasItsFile("step $step")
        }

        // The end: every container opened once more (its clean-up), then a launch
        sides.forEach { open(it) }
        sealed.forEach { app.vault.filesDone(checkNotNull(it.uuid)) }
        sealed.forEach { app.vault.lock(it.containerId) }
        app.session.openNote(app.note(NotePlace.Container(plain.containerId), "Fin", "rien"))
        sealed.forEach { app.unlock(it.containerId); app.vault.filesDone(checkNotNull(it.uuid)) }
        app.vault.cleanUpFiles()
        aNewRun().cleanUpAtLaunch()
        everyLineHasItsFile("the end")

        // No file that no note names, the Corbeille's included; none named missing
        for (side in sides) {
            val named = allNotes().filter { sideOf(it.id) == side }.flatMap { attachmentNamesOf(textOf(it.id)) }
            if (side.uuid == null) {
                assertEquals(named.toSet(), plainFiles().keys, "seed $seed: the plain files\n${log.joinToString("\n")}")
            } else {
                assertEquals(named.map { checkNotNull(uuidPartOf(it)) }.toSet(), sealedUuids(side), "seed $seed: the files of ${side.containerId}\n${log.joinToString("\n")}")
            }
        }
        // A content is in clear on the disk only in a plain note's file
        for ((k, marker) in markers.withIndex()) {
            val plainWithIt = plainFiles().filterValues { it.contentEquals(contents[k]) }.keys
            assertEquals(plainWithIt, app.filesHolding(marker).toSet(), "seed $seed: where $marker is in clear")
        }
        assertEquals(emptyList(), app.rowsBreakingTheRule())
        return Triple(adds, crossings, reused)
    }
}
