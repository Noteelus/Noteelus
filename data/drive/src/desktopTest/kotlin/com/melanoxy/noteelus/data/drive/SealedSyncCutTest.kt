package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.liveUuids
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.plainUnder
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedDuplicates
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A sync cut at every step finishes at the next (lot K5): the network goes down before each Drive
// call of the sealed pass, of the encryption on Drive and of its removal, or just after Drive did
// what was asked and before its answer came back. Then one sync without a cut, and Drive and both
// devices are as after a sync never cut: one file per kind and uuid, nothing in clear, every note
class SealedSyncCutTest {

    private val marker = "QXZ-coupé"

    private class World(val drive: FakeDrive = FakeDrive()) : AutoCloseable {
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        var box = 0L
        var uuid = ""
        var plainIds = emptySet<String>()
        override fun close() {
            a.close()
            b.close()
        }
    }

    // « Coffre » on A with a folder, notes, one in the Corbeille, beside a plain container; B has it
    private suspend fun World.made() {
        box = a.container("Coffre")
        val folder = a.folder("Dossier $marker", box)
        a.note(folder, "Une $marker", "texte un $marker")
        val trashed = a.note(folder, "Jetée $marker", "jetée $marker")
        a.noteIn(box, "Directe $marker", "directe $marker")
        a.repository.deleteNote(trashed)
        a.noteIn(a.container("Travail"), "Claire", "claire")
        a.synced()
        b.synced()
        uuid = checkNotNull(a.database.sealedDao().container(box)).uuid
        plainIds = (a.dao.noteSyncRows().filter { marker in it.title }.map { it.fileId } +
            a.dao.folderSyncRows().filter { marker in it.name }.map { it.fileId }).toSet()
    }

    // Runs the step once with the network cut after `cut` requests, then once whole. false once the
    // step went through before the cut: every cut was tried
    private suspend fun World.cutAt(cut: Int, loseAnswers: Boolean, step: suspend World.() -> Unit, then: suspend World.() -> Unit = { }): Boolean {
        drive.loseAnswers = loseAnswers
        drive.requestsBeforeCut = cut
        step()
        val wasCut = drive.offline || drive.requestsBeforeCut?.let { it < 0 } == true
        drive.offline = false
        drive.requestsBeforeCut = null
        drive.loseAnswers = false
        then()
        return wasCut
    }

    private fun everyCut(name: String, world: suspend World.() -> Unit, step: suspend World.() -> Unit, then: suspend World.() -> Unit) = runBlocking<Unit> {
        for (loseAnswers in listOf(false, true)) {
            var cut = 0
            while (true) {
                val wasCut = World().use { w ->
                    w.world()
                    try {
                        w.cutAt(cut, loseAnswers, step, then)
                    } catch (failure: Throwable) {
                        throw AssertionError("$name, cut after $cut requests, answers lost: $loseAnswers", failure)
                    }
                }
                if (!wasCut) break
                cut++
            }
            assertTrue(cut >= 4, "$name: only $cut cuts were tried")
        }
    }

    private suspend fun World.sealedAsAfterAWholeSync(expected: Map<String, Pair<String, String>>) {
        val drive = drive
        assertEquals(emptyList(), drive.sealedDuplicates())
        val folder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single()
        assertEquals(emptyList(), drive.plainUnder(folder.id).map { it.name })
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_CONTAINER).filter { it.appProperties[DRIVE_UUID] == uuid }.map { it.id })
        assertTrue(plainIds.none { it in drive.files }, "an old plain file is left")
        assertEquals(a.sealedNotes(box), drive.sealedNotes())
        assertEquals(1, drive.ofKind(DRIVE_KIND_CONTAINER_KEY).size)
        assertEquals(expected, a.texts(box))
        assertEquals(emptyList(), a.conflicts())
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        assertEquals(emptyList(), a.rowsBreakingTheRule())
        assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
        // The plain container is as it was
        assertEquals("claire", a.note("Claire").content)
        assertEquals(1, drive.noteFiles().count { it.name == "Claire.md" })
    }

    @Test
    fun theEncryptionOnDriveCutAtEveryStepFinishesAtTheNextSync() {
        var expected = emptyMap<String, Pair<String, String>>()
        everyCut(
            "the encryption",
            world = {
                made()
                a.encrypt(box)
                expected = a.texts(box)
            },
            step = { a.syncNow() },
            then = {
                a.synced()
                sealedAsAfterAWholeSync(expected)
                b.synced()
                val onB = b.containerNamed("Coffre")
                b.unlock(onB.id)
                assertEquals(expected, b.texts(onB.id))
                assertEquals(emptyList(), b.rowsBreakingTheRule())
            },
        )
    }

    @Test
    fun theSecondDevicesSyncCutAtEveryStepFinishesAtTheNext() {
        var expected = emptyMap<String, Pair<String, String>>()
        everyCut(
            "the hand-off",
            world = {
                made()
                a.encrypt(box)
                a.synced()
                expected = a.texts(box)
            },
            step = { b.syncNow() },
            then = {
                b.synced()
                val onB = b.containerNamed("Coffre")
                assertTrue(onB.isEncrypted)
                assertEquals(a.sealedNotes(box), b.sealedNotes(onB.id))
                assertEquals(emptyList(), b.dao.noteSyncRows().filter { marker in it.title })
                b.unlock(onB.id)
                assertEquals(expected, b.texts(onB.id))
                assertEquals(emptyList(), b.conflicts())
                sealedAsAfterAWholeSync(expected)
            },
        )
    }

    @Test
    fun aPassOfEditsBothWaysCutAtEveryStepFinishesAtTheNext() {
        everyCut(
            "edits both ways",
            world = {
                made()
                a.encrypt(box)
                a.synced()
                b.synced()
                val onB = b.containerNamed("Coffre").id
                b.unlock(onB)
                // B: an edit, a new note, a note to the Corbeille, then locked; synced
                val notes = b.liveUuids(onB)
                b.type(b.noteIdOf(notes[0]), "de B $marker")
                b.newSealedNote(onB, "Neuve de B $marker", "neuve $marker")
                b.repository.deleteNote(b.noteIdOf(notes[1]))
                b.lock(onB)
                b.synced()
                // A, locked: everything comes as bytes; then A edits and adds, and its pass is cut
                a.synced()
                a.type(a.noteIdOf(notes[0]), "de A sur celle de B $marker")
                a.newSealedNote(box, "Neuve de A $marker", "neuve aussi $marker")
                a.lock(box)
            },
            step = { a.syncNow() },
            then = {
                a.synced()
                b.synced()
                a.synced()
                val onB = b.containerNamed("Coffre").id
                assertEquals(emptyList(), drive.sealedDuplicates())
                assertEquals(a.sealedNotes(box), drive.sealedNotes())
                assertEquals(b.sealedNotes(onB), drive.sealedNotes())
                a.unlock(box)
                b.unlock(onB)
                assertEquals(a.texts(box), b.texts(onB))
                assertEquals(5, a.texts(box).size)
                assertEquals(emptyList(), a.conflicts())
                assertEquals(emptyList(), b.conflicts())
                assertEquals(emptyList(), drive.holding(marker))
            },
        )
    }

    // B seals an edit into the folder after A removed the encryption here and before A's sync: A
    // never deletes it, whatever the cut, and B finds its own edit there and keeps it
    @Test
    fun theRemovalCutAtEveryStepKeepsAnEditTheOtherDeviceSealedMeanwhile() {
        val edit = "édité sur B pendant le retrait $marker"
        everyCut(
            "the removal, B sealing an edit meanwhile",
            world = {
                made()
                a.encrypt(box)
                a.synced()
                b.synced()
                assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box, CONTAINER_PASSWORD.toCharArray()))
                val onB = b.containerNamed("Coffre").id
                b.unlock(onB)
                b.type(b.noteIdOf(b.liveUuids(onB)[0]), edit)
                b.synced()
                b.lock(onB)
            },
            step = { a.syncNow() },
            then = {
                a.synced()
                b.synced()
                val onB = b.containerNamed("Coffre")
                if (onB.isEncrypted) {
                    b.unlock(onB.id)
                    b.synced()
                }
                b.synced()
                assertFalse(b.containerNamed("Coffre").isEncrypted)
                val kept = b.notes().any { it.content == edit } || b.conflicts().any { it.thisDevice.text == edit || it.drive.text == edit }
                assertTrue(kept, "B's edit is lost")
                assertEquals(emptyList(), b.rowsBreakingTheRule())
            },
        )
    }

    // B, open, syncs while A's removal is cut half-way: it never takes A's plain notes going up for
    // edits made in clear, and A ends with every note live and on Drive once
    @Test
    fun theRemovalCutAtEveryStepWithTheOtherDeviceOpenAndSyncingMeanwhile() {
        var expected = emptySet<Pair<String, String>>()
        everyCut(
            "the removal, B open and syncing",
            world = {
                made()
                a.encrypt(box)
                a.synced()
                b.synced()
                b.unlock(b.containerNamed("Coffre").id)
                expected = a.texts(box).values.toSet()
                assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box, CONTAINER_PASSWORD.toCharArray()))
            },
            step = { a.syncNow() },
            then = {
                b.synced()
                a.synced()
                b.synced()
                a.synced()
                assertEquals(listOf("Jetée $marker"), a.notes().filter { it.deletedAt != null && marker in it.title }.map { it.title })
                val folder = drive.files.values.single { it.appProperties[DRIVE_UUID] == uuid }
                assertEquals(DRIVE_KIND_CONTAINER, folder.appProperties[DRIVE_KIND])
                val plainNotes = drive.plainUnder(folder.id).filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
                assertEquals(plainNotes.size, plainNotes.map { it.appProperties[DRIVE_UUID] }.toSet().size, "a note is twice on Drive")
                assertEquals(expected, plainNotes.map { it.name.removeSuffix(".md") to it.content }.toSet())
                assertEquals(emptyList(), a.conflicts())
                assertEquals(emptyList(), b.conflicts())
                assertFalse(b.containerNamed("Coffre").isEncrypted)
                assertEquals(expected, b.notes().filter { marker in it.title }.map { it.title to it.content }.toSet())
            },
        )
    }

    @Test
    fun theRemovalOnDriveCutAtEveryStepFinishesAtTheNext() {
        var expected = emptySet<Pair<String, String>>()
        everyCut(
            "the removal",
            world = {
                made()
                a.encrypt(box)
                a.synced()
                b.synced()
                expected = a.texts(box).values.toSet()
                assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(box, CONTAINER_PASSWORD.toCharArray()))
            },
            step = { a.syncNow() },
            then = {
                a.synced()
                // The same folder, plain, with every note of it once; nothing sealed left
                val folder = drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }
                assertEquals(listOf(DRIVE_KIND_CONTAINER), folder.map { it.appProperties[DRIVE_KIND] })
                assertNull(folder.single().appProperties[UNSEALING])
                assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_SEALED_NOTE) + drive.ofKind(DRIVE_KIND_SEALED_FOLDER) + drive.ofKind(DRIVE_KIND_CONTAINER_KEY))
                val plainNotes = drive.plainUnder(folder.single().id).filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
                assertEquals(plainNotes.size, plainNotes.map { it.appProperties[DRIVE_UUID] }.toSet().size, "a note is twice on Drive")
                assertEquals(expected, plainNotes.map { it.name.removeSuffix(".md") to it.content }.toSet())
                assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
                assertEquals(emptyList(), a.conflicts())
                b.synced()
                assertFalse(b.containerNamed("Coffre").isEncrypted)
                assertEquals(expected, b.notes().filter { marker in it.title }.map { it.title to it.content }.toSet())
                assertIs<DriveSyncState.Synced>(b.syncNow())
            },
        )
    }
}
