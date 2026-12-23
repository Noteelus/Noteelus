package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.kind
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.deletedIds
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.holds
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The crossing on Drive (docs/design/encrypted-containers.md, « Decided while building the crossing
// on Drive »): a note, a folder of notes (one of them in the Corbeille) and a note with a file, moved
// into an encrypted container, out of one and between two on A; then A's pass and B's, B's containers
// locked or open. Both devices end with each note once, same uuid, same bytes; Drive holds no plain
// file of a sealed note and no sealed file of a plain one, nothing readable of a sealed one, every
// old file deleted for good. Against the fake Drive only
class BorderCrossingSyncTest {

    private val marker = "QXZ-traversée"
    private val stored = "5b7c3a52-7b1e-4c55-9d3e-2a6b7c8d9e02.jpg"
    private val picture = ByteArray(120_000) { (it * 17 % 251).toByte() }

    enum class What { Note, Folder, NoteWithFile }

    enum class Way { In, Out, Between }

    private class World : AutoCloseable {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        var travail = 0L
        var coffre = 0L
        var second = 0L
        var folderId = 0L // the folder moved, when one is
        var noteIds = emptyList<Long>() // the notes moved, A's ids
        override fun close() {
            a.close()
            b.close()
        }
    }

    private suspend fun World.uuidOfContainer(id: Long) = checkNotNull(a.database.sealedDao().container(id)).uuid

    private suspend fun World.made(what: What) {
        travail = a.container("Travail")
        coffre = a.container("Coffre")
        second = a.container("Second")
        a.noteIn(coffre, "Dedans", "dedans")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        when (what) {
            What.Note -> noteIds = listOf(a.noteIn(travail, "Claire $marker", "texte clair $marker"))
            What.NoteWithFile -> {
                noteIds = listOf(a.noteIn(travail, "Image $marker", "avant $marker\n![légende]($stored)\n"))
                a.file(stored, picture)
                File(checkNotNull(a.dataFolder), stored).writeBytes(picture)
            }
            What.Folder -> {
                folderId = a.folder("Dossier $marker", travail)
                val one = a.note(folderId, "Un $marker", "texte un $marker")
                val thrown = a.note(folderId, "Jetée $marker", "texte jeté $marker")
                a.repository.deleteNote(thrown)
                noteIds = listOf(one, thrown)
            }
        }
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertTrue(b.containerNamed("Coffre").isEncrypted && b.containerNamed("Second").isEncrypted)
    }

    private suspend fun World.move(what: What, to: Long) {
        val outcome = if (what == What.Folder) a.repository.pasteFolder(folderId, isCut = true, copySuffix = "(copie)", containerId = to, exits = a.vaultHere().passesOut(CONTAINER_PASSWORD))
            else a.repository.pasteNote(noteIds.single(), NotePlace.Container(to), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD))
        assertEquals(PasteOutcome.Pasted, outcome)
    }

    private suspend fun World.bothSynced() {
        a.syncedWithFiles()
        b.syncedWithFiles()
    }

    // The one file Drive holds of a uuid, and the folder it is in
    private fun World.onlyFileOf(uuid: String): FakeDrive.File {
        val all = drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }
        assertEquals(1, all.size, "Drive holds ${all.map { "${it.name} ${it.appProperties}" }}")
        return all.single()
    }

    private fun World.folderOf(file: FakeDrive.File): String = checkNotNull(drive.files[file.parents.single()]).let { parent ->
        // A plain note in a folder: the folder's container
        if (parent.appProperties[DRIVE_KIND] == DRIVE_KIND_FOLDER) "${drive.files[parent.parents.single()]?.name}/${parent.name}" else parent.name
    }

    // A and B once both are open: every note of the container, title and text
    private suspend fun World.textsOn(name: String): Pair<Map<String, Pair<String, String>>, Map<String, Pair<String, String>>> {
        val onA = a.containerNamed(name)
        val onB = b.containerNamed(name)
        if (onA.isEncrypted) {
            if (!a.vaultHere().isOpen(onA.uuid)) a.unlock(onA.id)
            if (!b.vaultHere().isOpen(onB.uuid)) b.unlock(onB.id)
            return a.texts(onA.id) to b.texts(onB.id)
        }
        val inA = a.notes().filter { note -> note.containerId == onA.id || a.folders().any { it.id == note.folderId && it.containerId == onA.id } }
        val inB = b.notes().filter { note -> note.containerId == onB.id || b.folders().any { it.id == note.folderId && it.containerId == onB.id } }
        return inA.associate { it.uuid to (it.title to it.content) } to inB.associate { it.uuid to (it.title to it.content) }
    }

    private fun crossing(what: What, way: Way, bOpen: Boolean) = runBlocking<Unit> {
        World().use { w ->
            w.made(what)
            val (from, to, toName) = when (way) {
                Way.In -> Triple(w.travail, w.coffre, "Coffre")
                Way.Out -> Triple(w.coffre, w.travail, "Travail")
                Way.Between -> Triple(w.coffre, w.second, "Second")
            }
            // Out and between start from inside « Coffre », where both devices have it already
            if (from != w.travail) {
                w.move(what, from)
                w.bothSynced()
            }
            if (bOpen) {
                w.b.unlock(w.b.containerNamed("Coffre").id)
                w.b.unlock(w.b.containerNamed("Second").id)
            }
            val uuids = w.noteIds.map { checkNotNull(w.a.database.sealedDao().note(it)).uuid }
            val folderUuid = if (what == What.Folder) checkNotNull(w.a.database.sealedDao().folder(w.folderId)).uuid else null
            val oldFiles = (uuids + listOfNotNull(folderUuid)).flatMap { uuid -> w.drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }.map { it.id } }
            // A note in a folder goes with it: Drive deletes what a folder holds
            val parentsOf = oldFiles.associateWith { id -> w.drive.files.getValue(id).parents.toList() }
            val expectedTexts = if (from == w.travail) null else w.a.texts(w.coffre).filterKeys { it in uuids }

            w.move(what, to)
            w.a.syncedWithFiles()
            // A's pass alone: the note once, on its side, the old files gone for good
            val sealedTarget = to != w.travail
            val targetFolder = if (sealedTarget) w.uuidOfContainer(to).let { uuid -> w.drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single { it.appProperties[DRIVE_UUID] == uuid } } else null
            for (uuid in uuids + listOfNotNull(folderUuid)) {
                val file = w.onlyFileOf(uuid)
                val kind = file.appProperties[DRIVE_KIND]
                if (sealedTarget) {
                    assertTrue(kind == DRIVE_KIND_SEALED_NOTE || kind == DRIVE_KIND_SEALED_FOLDER, "$kind")
                    assertEquals(targetFolder!!.id, file.parents.single())
                } else {
                    assertTrue(kind == DRIVE_KIND_NOTE || kind == DRIVE_KIND_FOLDER, "$kind")
                    assertTrue(w.folderOf(file).startsWith("Travail"), w.folderOf(file))
                }
            }
            assertEquals(emptyList(), oldFiles.filter { it in w.drive.files })
            val deleted = w.drive.deletedIds()
            assertTrue(oldFiles.all { id -> id in deleted || parentsOf.getValue(id).any { it in deleted } }, "an old file went by another way than a deletion for good")
            assertEquals(emptyList(), w.a.database.sealedDao().deleteForGoodRows())
            if (sealedTarget) assertEquals(emptyList(), w.drive.holding(marker), "the marker is readable on Drive")
            // The Corbeille follows
            if (what == What.Folder) {
                val thrown = w.onlyFileOf(uuids[1])
                assertTrue(w.drive.isTrashed(thrown), "the note of the Corbeille is no longer in Drive's trash")
            }

            w.b.syncedWithFiles()
            val targetOnB = w.b.containerNamed(toName)
            for ((i, uuid) in uuids.withIndex()) {
                val onB = assertNotNull(w.b.database.sealedDao().noteByUuid(uuid), "B lost the note")
                assertFalse(onB.waitsForSeal, "B kept aside a note it never changed")
                val inTarget = onB.containerId == targetOnB.id || w.b.database.sealedDao().folder(onB.folderId ?: -1)?.containerId == targetOnB.id
                assertTrue(inTarget, "B has it elsewhere")
                assertEquals(i == 1, onB.deletedAt != null, "the Corbeille did not follow on B")
                if (sealedTarget) assertEquals(w.drive.sealedNotes()[uuid], sealedNoteFile(checkNotNull(onB.sealedHead), checkNotNull(onB.sealedBody)))
                else assertNull(onB.sealedHead)
            }
            if (folderUuid != null) {
                val onB = assertNotNull(w.b.database.sealedDao().folderByUuid(folderUuid))
                assertEquals(targetOnB.id, onB.containerId)
                assertFalse(onB.waitsForSeal)
            }
            assertEquals(emptyList(), w.b.rowsBreakingTheRule())
            assertEquals(emptyList(), w.a.rowsBreakingTheRule())
            // A pass more on each changes nothing on Drive
            val before = w.drive.requests.size
            w.bothSynced()
            assertEquals(emptyList(), w.drive.requests.drop(before).filter { !it.startsWith("GET") })
            // Both open: the same texts, as before the move
            val (onA, onB) = w.textsOn(toName)
            val moved = onA.filterKeys { it in uuids }
            assertEquals(uuids.toSet(), moved.keys)
            assertEquals(moved, onB.filterKeys { it in uuids })
            expectedTexts?.let { assertEquals(it.mapValues { (_, v) -> v.second }, moved.mapValues { (_, v) -> v.second }) }
            // Its file, on B where the note is
            if (what == What.NoteWithFile) {
                if (sealedTarget) {
                    val shown = checkNotNull(w.b.vaultHere().shownPathOf(targetOnB.uuid, stored))
                    assertContentEquals(picture, w.b.vaultHere().openPicture(shown))
                    assertTrue(w.drive.ofKind(DRIVE_KIND_SEALED_FILE).any { targetFolder!!.id in it.parents })
                    assertTrue(w.drive.attachmentFiles().isEmpty(), "the plain copy of a file only sealed notes name is still on Drive")
                } else {
                    assertContentEquals(picture, w.b.fileOrNull(stored))
                    assertEquals(1, w.drive.attachmentFiles().size)
                }
            }
        }
    }

    // A note with a file moved out while the other device, locked, changed it sealed: its crossing
    // waits there for the unlock. The file's plain copy A sends must stay on Drive meanwhile, for a
    // third device
    @Test
    fun theFileOfANoteMovedOutStaysOnDriveWhileTheOtherDeviceWaits() = runBlocking<Unit> {
        World().use { w ->
            w.made(What.NoteWithFile)
            w.move(What.NoteWithFile, w.coffre)
            w.bothSynced()
            val uuid = checkNotNull(w.a.database.sealedDao().note(w.noteIds.single())).uuid
            val coffreOnB = w.b.containerNamed("Coffre")
            w.b.unlock(coffreOnB.id)
            w.b.type(w.b.noteIdOf(uuid), "édité sur B $marker\n![légende]($stored)\n")
            w.b.lock(coffreOnB.id)
            w.move(What.NoteWithFile, w.travail)
            w.a.syncedWithFiles()
            assertEquals(1, w.drive.attachmentFiles().size)
            w.b.syncedWithFiles()
            assertEquals(coffreOnB.id, w.b.database.sealedDao().noteByUuid(uuid)?.containerId, "B took a change of its own for unchanged")
            assertEquals(1, w.drive.attachmentFiles().size, "B deleted the plain copy a plain note of A names")
            SyncDevice(w.drive).use { c ->
                c.syncedWithFiles()
                assertContentEquals(picture, c.fileOrNull(stored))
            }
        }
    }

    @Test fun aNoteMovedIn() = crossing(What.Note, Way.In, bOpen = false)
    @Test fun aNoteMovedInBOpen() = crossing(What.Note, Way.In, bOpen = true)
    @Test fun aNoteMovedOut() = crossing(What.Note, Way.Out, bOpen = false)
    @Test fun aNoteMovedOutBOpen() = crossing(What.Note, Way.Out, bOpen = true)
    @Test fun aNoteMovedBetween() = crossing(What.Note, Way.Between, bOpen = false)
    @Test fun aNoteMovedBetweenBOpen() = crossing(What.Note, Way.Between, bOpen = true)
    @Test fun aFolderMovedIn() = crossing(What.Folder, Way.In, bOpen = false)
    @Test fun aFolderMovedInBOpen() = crossing(What.Folder, Way.In, bOpen = true)
    @Test fun aFolderMovedOut() = crossing(What.Folder, Way.Out, bOpen = false)
    @Test fun aFolderMovedOutBOpen() = crossing(What.Folder, Way.Out, bOpen = true)
    @Test fun aFolderMovedBetween() = crossing(What.Folder, Way.Between, bOpen = false)
    @Test fun aFolderMovedBetweenBOpen() = crossing(What.Folder, Way.Between, bOpen = true)
    @Test fun aNoteWithAFileMovedIn() = crossing(What.NoteWithFile, Way.In, bOpen = false)
    @Test fun aNoteWithAFileMovedInBOpen() = crossing(What.NoteWithFile, Way.In, bOpen = true)
    @Test fun aNoteWithAFileMovedOut() = crossing(What.NoteWithFile, Way.Out, bOpen = false)
    @Test fun aNoteWithAFileMovedOutBOpen() = crossing(What.NoteWithFile, Way.Out, bOpen = true)
    @Test fun aNoteWithAFileMovedBetween() = crossing(What.NoteWithFile, Way.Between, bOpen = false)
    @Test fun aNoteWithAFileMovedBetweenBOpen() = crossing(What.NoteWithFile, Way.Between, bOpen = true)
}
