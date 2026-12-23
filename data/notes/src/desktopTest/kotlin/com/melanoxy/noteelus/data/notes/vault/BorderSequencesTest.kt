package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.platform.storageFileName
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

// Random sequences of moves and copies of notes and folders across three containers, one plain and
// two encrypted, with locks and unlocks between them (lot K4): at the end every note is there once,
// its title, its text and its files byte for byte, wherever it went. A locked container is opened
// first, as the explorer asks for its password
class BorderSequencesTest {

    private class Expected(val title: String, val text: String)

    @Test
    fun randomMovesCopiesLocksAndUnlocksEndWithEveryNoteOnceItsTextAndItsFilesByteForByte() = runBlocking<Unit> {
        for (seed in 1..8) VaultFixture().use { app -> sequence(app, Random(seed), seed, steps = 45) }
    }

    // The same sequences, the app killed at a random step of a random crossing: the data folder as
    // it was then, opened as the next launch, holds every note once, its text and its files
    @Test
    fun aKillAtARandomStepOfARandomSequenceLeavesEveryNoteOnceItsTextAndItsFilesByteForByte() = runBlocking<Unit> {
        for (seed in 11..22) VaultFixture().use { app -> sequence(app, Random(seed), seed, steps = 40, killFrom = 5 + seed % 20) }
    }

    private class Killed : Error()

    // killFrom: from that step on, the first move that crosses the border is killed at a random one
    // of its steps (a crossing with fewer steps goes through, and the next one is tried)
    private suspend fun sequence(app: VaultFixture, random: Random, seed: Int, steps: Int = 30, killFrom: Int? = null) {
        val plain = app.container("Travail")
        val first = app.container("Coffre")
        val second = app.container("Second")
        app.encrypt(first)
        app.encrypt(second)
        val containers = listOf(plain, first, second)
        val encrypted = listOf(first, second)
        val files = (1..4).associate { i ->
            val name = storageFileName("f$i.png")
            val bytes = Random(seed * 10 + i).nextBytes(20_000 + i * 70_000)
            File(app.folder, name).writeBytes(bytes)
            name to bytes
        }
        val names = files.keys.toList()
        val expected = mutableMapOf<String, Expected>()
        suspend fun note(place: NotePlace, i: Int) {
            // Two notes share a file, as copies do
            val text = "texte $i\n![a](${names[i % names.size]})\n" + if (i % 3 == 0) "![b](${names[(i + 1) % names.size]})\n" else ""
            val id = app.note(place, "Note $i", text)
            expected[checkNotNull(app.row(id)).uuid] = Expected("Note $i", text)
        }
        val folderA = app.folder("Dossier A", plain)
        repeat(4) { note(NotePlace.Container(plain), it) }
        repeat(2) { note(NotePlace.Folder(folderA), 10 + it) }

        suspend fun open(containerId: Long) {
            if (containerId in encrypted && !app.vault.isOpen(checkNotNull(app.database.sealedDao().container(containerId)).uuid)) app.unlock(containerId)
        }
        suspend fun containerOfNote(noteId: Long): Long {
            val row = checkNotNull(app.row(noteId))
            return row.containerId ?: checkNotNull(app.database.sealedDao().folder(checkNotNull(row.folderId))).containerId!!
        }
        val log = mutableListOf<String>()
        // The actions that crossed the border: the test proves nothing without enough of them
        var crossings = 0
        // Every note once, its title, its text and its files byte for byte, in this data folder
        suspend fun everyNoteOnce(app: VaultFixture, at: String) {
            for (containerId in encrypted) {
                if (!app.vault.isOpen(checkNotNull(app.database.sealedDao().container(containerId)).uuid)) app.unlock(containerId)
            }
            val rows = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.filter { it.deletedAt == null }
            assertEquals(expected.keys, rows.map { it.uuid }.toSet(), "seed $seed, $at: every note once\n${log.joinToString("\n")}")
            assertEquals(rows.size, rows.map { it.uuid }.toSet().size)
            for (row in rows) {
                val want = expected.getValue(row.uuid)
                val opened = checkNotNull(app.repository.getNoteById(row.id).first()) { "seed $seed, $at: ${row.uuid} opens" }
                assertEquals(want.title, opened.title, "seed $seed, $at")
                assertEquals(want.text, opened.content, "seed $seed, $at")
                val container = app.vault.containerOfNote(row.id)?.uuid
                for (name in com.melanoxy.noteelus.core.notee.attachmentNamesOf(want.text)) {
                    val read = if (container == null) File(app.folder, name).takeIf { it.exists() }?.readBytes()
                        else app.vault.openPicture(app.files.shownPath(container, name))
                    assertContentEquals(files.getValue(name), read, "seed $seed, $at: $name of ${want.title}\n${log.joinToString("\n")}")
                }
            }
            assertEquals(emptyList(), app.rowsBreakingTheRule(), "seed $seed, $at")
        }
        // The kill: the data folder copied at that step of the crossing, then an error no catch of
        // the border takes. true once the copy, opened as the next launch, has been checked
        var isKilled = false
        suspend fun killedDuring(cross: suspend () -> PasteOutcome): Boolean {
            val border = checkNotNull(app.repository.border)
            val killAt = 1 + random.nextInt(7)
            val copy = kotlin.io.path.createTempDirectory("killed").toFile()
            var at = 0
            var where = ""
            border.step = {
                if (++at == killAt) {
                    where = it
                    app.folder.copyRecursively(copy, overwrite = true)
                    throw Killed()
                }
            }
            try {
                cross()
                border.step = {}
                copy.deleteRecursively()
                return false
            } catch (killed: Killed) {
                VaultFixture(folder = copy).use { next ->
                    next.vault.cleanUpFiles()
                    everyNoteOnce(next, "killed at step $killAt ($where) of ${log.lastOrNull()}")
                }
                return true
            }
        }
        repeat(steps) { step ->
            if (isKilled) return@repeat
            val liveNotes = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.filter { it.deletedAt == null }
            val folders = containers.flatMap { c -> app.database.sealedDao().foldersOfContainer(c).map { it.id to c } }
            when (random.nextInt(6)) {
                0, 1 -> {
                    val note = liveNotes.random(random)
                    val isCut = random.nextBoolean()
                    val (place, targetContainer) = if (folders.isNotEmpty() && random.nextBoolean()) folders.random(random).let { NotePlace.Folder(it.first) to it.second }
                        else containers.random(random).let { NotePlace.Container(it) to it }
                    val sourceContainer = containerOfNote(note.id)
                    open(sourceContainer)
                    open(targetContainer)
                    val before = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.map { it.uuid }.toSet()
                    val source = checkNotNull(app.repository.getNoteById(note.id).first())
                    if (killFrom != null && step >= killFrom && isCut && sourceContainer != targetContainer && (sourceContainer in encrypted || targetContainer in encrypted)) {
                        log += "$step move note ${note.id} to $place, killed"
                        if (killedDuring { app.repository.pasteNote(note.id, place, true, "(copie)", exits = app.vault.passesOut()) }) {
                            isKilled = true
                            return@repeat
                        }
                        crossings++
                        return@repeat
                    }
                    val outcome = app.repository.pasteNote(note.id, place, isCut, "(copie)", exits = app.vault.passesOut())
                    log += "$step ${if (isCut) "move" else "copy"} note ${note.id} to $place: $outcome"
                    assertTrue(outcome == PasteOutcome.Pasted || outcome == PasteOutcome.AlreadyThere, "seed $seed: ${log.last()}")
                    if (outcome == PasteOutcome.Pasted && sourceContainer != targetContainer && (sourceContainer in encrypted || targetContainer in encrypted)) crossings++
                    if (!isCut) {
                        val made = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.single { it.uuid !in before }
                        expected[made.uuid] = Expected("${source.title} (copie)", source.content)
                    }
                }
                2 -> if (folders.isNotEmpty()) {
                    val (folderId, from) = folders.random(random)
                    val to = containers.random(random)
                    val isCut = random.nextBoolean()
                    open(from)
                    open(to)
                    val before = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.map { it.uuid }.toSet()
                    val sources = app.database.explorerOrderDao().notesOf(folderId).map { checkNotNull(app.repository.getNoteById(it.id).first()) }
                    val outcome = app.repository.pasteFolder(folderId, isCut, "(copie)", containerId = to, exits = app.vault.passesOut())
                    log += "$step ${if (isCut) "move" else "copy"} folder $folderId from $from to $to: $outcome"
                    assertTrue(outcome == PasteOutcome.Pasted || outcome == PasteOutcome.AlreadyThere, "seed $seed: ${log.last()}")
                    if (outcome == PasteOutcome.Pasted && from != to && (from in encrypted || to in encrypted)) crossings++
                    if (!isCut) {
                        val made = app.database.sealedDao().let { dao -> containers.flatMap { dao.notesOfContainer(it) } }.filter { it.uuid !in before }
                        assertEquals(sources.size, made.size, "seed $seed: ${log.last()}")
                        for (copy in made) {
                            val opened = checkNotNull(app.repository.getNoteById(copy.id).first())
                            val source = sources.first { it.title == opened.title && it.content == opened.content }
                            expected[copy.uuid] = Expected(source.title, source.content)
                        }
                    }
                }
                3 -> {
                    val containerId = encrypted.random(random)
                    app.vault.lock(containerId)
                    log += "$step lock $containerId"
                }
                4 -> {
                    open(encrypted.random(random))
                    log += "$step unlock"
                }
                5 -> {
                    // Several rows at once, into one place, all or nothing
                    val rows = liveNotes.shuffled(random).take(3)
                    val target = containers.random(random)
                    val sides = rows.map { containerOfNote(it.id) }
                    sides.forEach { open(it) }
                    open(target)
                    val paste = com.melanoxy.noteelus.core.database.model.RowsPaste(
                        rows.map { com.melanoxy.noteelus.core.database.model.PastedRow.Note(it.id) }, true, NotePlace.Container(target), null,
                    )
                    if (killFrom != null && step >= killFrom && sides.any { it != target && (it in encrypted || target in encrypted) }) {
                        log += "$step move ${rows.map { it.id }} to $target, killed"
                        if (killedDuring { app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut()) }) {
                            isKilled = true
                            return@repeat
                        }
                        crossings++
                        return@repeat
                    }
                    val outcome = app.repository.pasteAcross(paste, "(copie)", exits = app.vault.passesOut())
                    log += "$step move ${rows.map { it.id }} to $target: $outcome"
                    assertTrue(outcome == PasteOutcome.Pasted || outcome == PasteOutcome.AlreadyThere, "seed $seed: ${log.last()}")
                    if (outcome == PasteOutcome.Pasted && sides.any { it != target && (it in encrypted || target in encrypted) }) crossings++
                }
            }
            assertEquals(emptyList(), app.rowsBreakingTheRule(), "seed $seed: ${log.lastOrNull()}")
        }

        if (killFrom != null) {
            assertTrue(isKilled, "seed $seed: no crossing was killed\n${log.joinToString("\n")}")
            return
        }
        assertTrue(crossings >= 8, "seed $seed: only $crossings crossings\n${log.joinToString("\n")}")
        everyNoteOnce(app, "at the end")
    }
}
