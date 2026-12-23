package com.melanoxy.noteelus.data.notes.vault

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.passesOut
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// The app killed between any two steps of a crossing of the border (lot K4): at the next launch the
// note is whole on one side, never on both in clear, never on neither, and its files are there byte
// for byte. The kill is a copy of the data folder made at that step while the database is still open
// (its journal and its index as they are on the disk), then an error no catch of the border takes;
// the copy is opened as the next launch, which runs the launch's clean-up
class BorderKillTest {

    private class Killed : Error()

    private val marker = "ZQX-tue-6620"

    // What the scenario made: the note and its files, and where it can be
    private class Scene(val noteId: Long, val uuid: String, val title: String, val text: String, val files: Map<String, ByteArray>)

    private suspend fun scene(app: VaultFixture, place: NotePlace): Scene {
        val files = (1..2).associate { i ->
            val name = storageFileName("piece$i.png")
            val bytes = "fichier $i $marker ".repeat(3_000 * i).encodeToByteArray()
            File(app.folder, name).writeBytes(bytes)
            name to bytes
        }
        val text = "Le texte $marker\n" + files.keys.joinToString("") { "![p]($it)\n" }
        val noteId = app.note(place, "Titre $marker", text)
        return Scene(noteId, checkNotNull(app.row(noteId)).uuid, "Titre $marker", text, files)
    }

    // The crossing run once to count its steps, then once per step, killed there
    private fun killedAtEachStep(name: String, prepare: suspend (VaultFixture) -> Pair<Scene, suspend () -> PasteOutcome>, check: suspend (VaultFixture, Scene, Int, List<String>) -> Unit) = runBlocking<Unit> {
        val steps = mutableListOf<String>()
        VaultFixture().use { app ->
            val (_, cross) = prepare(app)
            checkNotNull(app.repository.border).step = { steps += it }
            assertEquals(PasteOutcome.Pasted, cross())
        }
        assertTrue(steps.size >= 6, "$name: ${steps}")
        for (k in 1..steps.size) {
            val copy = createTempDirectory("killed").toFile()
            val scene: Scene
            VaultFixture().use { app ->
                val (made, cross) = prepare(app)
                scene = made
                var at = 0
                checkNotNull(app.repository.border).step = {
                    if (++at == k) {
                        app.folder.copyRecursively(copy, overwrite = true)
                        throw Killed()
                    }
                }
                try {
                    cross()
                    fail("$name: not killed at ${steps[k - 1]}")
                } catch (killed: Killed) {
                    // The app is gone
                }
            }
            VaultFixture(folder = copy).use { next ->
                next.vault.cleanUpFiles()
                // Sealed, it leaves nothing in clear from the launch on, before any unlock: a locked
                // container may stay locked for good, and its unlock's files' job would hide a leftover
                val row = next.database.noteDao().getNotesByUuidsFlow(listOf(scene.uuid)).first().single()
                if (row.sealedHead != null) {
                    next.checkpoint()
                    assertEquals(emptyList(), next.filesHolding(marker), "$name, before any unlock, killed after ${steps[k - 1]} ($k)")
                }
                check(next, scene, k, steps)
                assertEquals(emptyList(), next.rowsBreakingTheRule(), "$name, killed after ${steps[k - 1]} ($k)")
            }
        }
    }

    // The note once, where it is, opened with the keys, its files byte for byte. Its container's uuid,
    // null for the plain one
    private suspend fun whole(next: VaultFixture, scene: Scene, at: String, vararg encrypted: Long): String? {
        encrypted.forEach { next.unlock(it) }
        val rows = next.database.noteDao().getNotesByUuidsFlow(listOf(scene.uuid)).first()
        assertEquals(1, rows.size, "the note once, $at")
        val opened = checkNotNull(next.repository.getNoteById(rows.single().id).first()) { "it opens, $at" }
        assertEquals(scene.text, opened.content, at)
        assertEquals(scene.title, opened.title, at)
        val container = next.vault.containerOfNote(rows.single().id)?.uuid
        for ((name, bytes) in scene.files) {
            val read = if (container == null) File(next.folder, name).takeIf { it.exists() }?.readBytes()
                else next.vault.openPicture(next.files.shownPath(container, name))
            assertContentEquals(bytes, read, "$name, $at")
        }
        encrypted.forEach { next.vault.lock(it) }
        return container
    }

    @Test
    fun aKillBetweenAnyTwoStepsOfAMoveInLeavesTheNoteWholeOnOneSide() = killedAtEachStep(
        "in",
        prepare = { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            app.vault.filesDone(checkNotNull(app.database.sealedDao().container(coffre)).uuid)
            val scene = scene(app, NotePlace.Container(plain))
            scene to { app.repository.pasteNote(scene.noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()) }
        },
        check = { next, scene, k, steps ->
            val at = "killed after ${steps[k - 1]} ($k)"
            val coffre = next.database.sealedDao().encryptedContainers().single()
            val side = whole(next, scene, at, coffre.id)
            if (side != null) {
                // Sealed: nothing of it in clear, the database and its journal included
                next.checkpoint()
                assertEquals(emptyList(), next.filesHolding(marker), at)
            }
        },
    )

    @Test
    fun aKillBetweenAnyTwoStepsOfAMoveOutLeavesTheNoteWholeOnOneSide() = killedAtEachStep(
        "out",
        prepare = { app ->
            val plain = app.container("Travail")
            val coffre = app.container("Coffre")
            app.encrypt(coffre)
            val scene = scene(app, NotePlace.Container(plain))
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(scene.noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            scene to { app.repository.pasteNote(scene.noteId, NotePlace.Container(plain), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()) }
        },
        check = { next, scene, k, steps ->
            val at = "killed after ${steps[k - 1]} ($k)"
            val coffre = next.database.sealedDao().encryptedContainers().single()
            val side = whole(next, scene, at, coffre.id)
            if (side != null) {
                // Still sealed: the files the move had opened are gone at the launch
                next.checkpoint()
                assertEquals(emptyList(), next.filesHolding(marker), at)
            }
        },
    )

    @Test
    fun aKillBetweenAnyTwoStepsOfAMoveBetweenTwoEncryptedContainersLeavesTheNoteWholeOnOneSide() = killedAtEachStep(
        "between",
        prepare = { app ->
            val plain = app.container("Travail")
            val first = app.container("Coffre")
            val second = app.container("Second")
            app.encrypt(first)
            app.encrypt(second)
            val scene = scene(app, NotePlace.Container(plain))
            assertEquals(PasteOutcome.Pasted, app.repository.pasteNote(scene.noteId, NotePlace.Container(first), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()))
            scene to { app.repository.pasteNote(scene.noteId, NotePlace.Container(second), isCut = true, copySuffix = "(copie)", exits = app.vault.passesOut()) }
        },
        check = { next, scene, k, steps ->
            val at = "killed after ${steps[k - 1]} ($k)"
            val ids = next.database.sealedDao().encryptedContainers().map { it.id }.toLongArray()
            assertTrue(whole(next, scene, at, *ids) != null, "sealed on one side or the other, $at")
            next.checkpoint()
            assertEquals(emptyList(), next.filesHolding(marker), at)
        },
    )
}
