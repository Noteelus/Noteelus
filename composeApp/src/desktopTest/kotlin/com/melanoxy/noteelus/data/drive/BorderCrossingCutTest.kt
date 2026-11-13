package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.PasteOutcome
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// A crossing on Drive cut at every step finishes at the next pass (SealedSyncCutTest's way): the
// network goes down before each Drive call of the mover's pass, or of the other device's, or just
// after Drive did what was asked and before its answer came back. Then one pass without a cut, and
// Drive and both devices are as after a pass never cut: each note once, on its side, the old files
// gone for good, nothing readable of a sealed note
class BorderCrossingCutTest {

    private val marker = "QXZ-coupée"

    enum class Way { In, Out, Between }

    private class World : AutoCloseable {
        val drive = FakeDrive()
        val a = SyncDevice(drive)
        val b = SyncDevice(drive)
        var travail = 0L
        var coffre = 0L
        var second = 0L
        var folderId = 0L
        var noteIds = emptyList<Long>()
        var uuids = emptyList<String>()
        var folderUuid: String? = null
        override fun close() {
            a.close()
            b.close()
        }
    }

    private suspend fun World.made(folder: Boolean, way: Way) {
        travail = a.container("Travail")
        coffre = a.container("Coffre")
        second = a.container("Second")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        if (folder) {
            folderId = a.folder("Dossier $marker", travail)
            noteIds = listOf(a.note(folderId, "Un $marker", "texte un $marker"), a.note(folderId, "Deux $marker", "texte deux $marker"))
        } else {
            noteIds = listOf(a.noteIn(travail, "Claire $marker", "texte clair $marker"))
        }
        a.synced()
        if (way != Way.In) {
            move(folder, coffre)
            a.synced()
        }
        b.synced()
        uuids = noteIds.map { checkNotNull(a.database.sealedDao().note(it)).uuid }
        folderUuid = if (folder) checkNotNull(a.database.sealedDao().folder(folderId)).uuid else null
    }

    private suspend fun World.move(folder: Boolean, to: Long) {
        val outcome = if (folder) a.repository.pasteFolder(folderId, isCut = true, copySuffix = "(copie)", containerId = to)
            else a.repository.pasteNote(noteIds.single(), NotePlace.Container(to), isCut = true, copySuffix = "(copie)")
        assertEquals(PasteOutcome.Pasted, outcome)
    }

    private fun World.target(way: Way) = when (way) {
        Way.In -> coffre
        Way.Out -> travail
        Way.Between -> second
    }

    private suspend fun World.cutAt(cut: Int, loseAnswers: Boolean, step: suspend World.() -> Unit): Boolean {
        drive.loseAnswers = loseAnswers
        drive.requestsBeforeCut = cut
        runCatching { step() }
        val wasCut = drive.offline || drive.requestsBeforeCut?.let { it < 0 } == true
        drive.offline = false
        drive.requestsBeforeCut = null
        drive.loseAnswers = false
        return wasCut
    }

    // Drive as after the mover's pass never cut, right after its next whole pass
    private suspend fun World.driveAsAfterAWholePass(way: Way) {
        val to = target(way)
        val sealed = to != travail
        val toUuid = checkNotNull(a.database.sealedDao().container(to)).uuid
        for (uuid in uuids + listOfNotNull(folderUuid)) {
            val files = drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }
            assertEquals(1, files.size, "after A's next pass Drive holds ${files.map { "${it.name} ${it.appProperties}" }}")
            if (sealed) assertEquals(toUuid, drive.files[files.single().parents.single()]?.appProperties?.get(DRIVE_UUID))
        }
        if (sealed) assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows(), "A's next pass did not finish")
    }

    // The other device as after a pass never cut, right after its next whole pass
    private suspend fun World.otherAsAfterAWholePass(way: Way) {
        val toUuid = checkNotNull(a.database.sealedDao().container(target(way))).uuid
        val targetOnB = b.containers().single { it.uuid == toUuid }
        for (uuid in uuids) {
            val onB = assertNotNull(b.database.sealedDao().noteByUuid(uuid), "B lost the note")
            assertFalse(onB.waitsForSeal)
            assertEquals(targetOnB.id, onB.containerId ?: b.database.sealedDao().folder(checkNotNull(onB.folderId))?.containerId, "B's next pass did not take it")
        }
    }

    // Drive and both devices as after a pass never cut
    private suspend fun World.asAfterAWholePass(way: Way) {
        val to = target(way)
        val sealed = to != travail
        val toUuid = checkNotNull(a.database.sealedDao().container(to)).uuid
        for (uuid in uuids + listOfNotNull(folderUuid)) {
            val files = drive.files.values.filter { it.appProperties[DRIVE_UUID] == uuid }
            assertEquals(1, files.size, "Drive holds ${files.map { "${it.name} ${it.appProperties}" }}")
            val kind = files.single().appProperties[DRIVE_KIND]
            if (sealed) {
                assertTrue(kind == DRIVE_KIND_SEALED_NOTE || kind == DRIVE_KIND_SEALED_FOLDER, "$kind")
                assertEquals(toUuid, drive.files[files.single().parents.single()]?.appProperties?.get(DRIVE_UUID))
            } else {
                assertTrue(kind == DRIVE_KIND_NOTE || kind == DRIVE_KIND_FOLDER, "$kind")
            }
        }
        assertEquals(emptyList(), drive.sealedDuplicates())
        if (sealed) assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        val targetOnB = b.containers().single { it.uuid == toUuid }
        for (uuid in uuids) {
            val onB = assertNotNull(b.database.sealedDao().noteByUuid(uuid), "B lost the note")
            assertFalse(onB.waitsForSeal)
            val container = onB.containerId ?: b.database.sealedDao().folder(checkNotNull(onB.folderId))?.containerId
            assertEquals(targetOnB.id, container)
        }
        assertEquals(emptyList(), a.conflicts() + b.conflicts())
        assertEquals(emptyList(), a.rowsBreakingTheRule())
        assertEquals(emptyList(), b.rowsBreakingTheRule())
        // Both open: the same texts
        if (sealed) {
            if (!b.vaultHere().isOpen(targetOnB.uuid)) b.unlock(targetOnB.id)
            assertEquals(a.texts(to).filterKeys { it in uuids }, b.texts(targetOnB.id).filterKeys { it in uuids })
            assertEquals(uuids.size, a.texts(to).count { it.key in uuids })
        } else {
            assertEquals(a.notes().filter { it.uuid in uuids }.map { it.title to it.content }.sortedBy { it.first }, b.notes().filter { it.uuid in uuids }.map { it.title to it.content }.sortedBy { it.first })
        }
    }

    // Each cut, answers lost or not: the step cut, then a whole pass of A and of B
    private fun everyCut(folder: Boolean, way: Way, cutTheOther: Boolean) = runBlocking<Unit> {
        for (loseAnswers in listOf(false, true)) {
            var cut = 0
            while (true) {
                val wasCut = World().use { w ->
                    w.made(folder, way)
                    w.move(folder, w.target(way))
                    try {
                        val wasCut = if (cutTheOther) {
                            w.a.synced()
                            w.cutAt(cut, loseAnswers) { b.syncNow() }
                        } else {
                            w.cutAt(cut, loseAnswers) { a.syncNow() }
                        }
                        // It ends right at the next pass: A's for A's cut, B's for B's
                        w.a.synced()
                        if (!cutTheOther) w.driveAsAfterAWholePass(way)
                        w.b.synced()
                        w.otherAsAfterAWholePass(way)
                        w.a.synced()
                        w.asAfterAWholePass(way)
                        wasCut
                    } catch (failure: Throwable) {
                        throw AssertionError("$way ${if (folder) "folder" else "note"}, ${if (cutTheOther) "B" else "A"} cut after $cut requests, answers lost: $loseAnswers", failure)
                    }
                }
                if (!wasCut) break
                cut++
            }
            assertTrue(cut >= 3, "only $cut cuts were tried")
        }
    }

    @Test fun aNoteMovedInCutOnTheMover() = everyCut(folder = false, Way.In, cutTheOther = false)
    @Test fun aNoteMovedOutCutOnTheMover() = everyCut(folder = false, Way.Out, cutTheOther = false)
    @Test fun aNoteMovedBetweenCutOnTheMover() = everyCut(folder = false, Way.Between, cutTheOther = false)
    @Test fun aFolderMovedInCutOnTheMover() = everyCut(folder = true, Way.In, cutTheOther = false)
    @Test fun aFolderMovedOutCutOnTheMover() = everyCut(folder = true, Way.Out, cutTheOther = false)
    @Test fun aFolderMovedBetweenCutOnTheMover() = everyCut(folder = true, Way.Between, cutTheOther = false)
    @Test fun aNoteMovedInCutOnTheOther() = everyCut(folder = false, Way.In, cutTheOther = true)
    @Test fun aNoteMovedOutCutOnTheOther() = everyCut(folder = false, Way.Out, cutTheOther = true)
    @Test fun aNoteMovedBetweenCutOnTheOther() = everyCut(folder = false, Way.Between, cutTheOther = true)
    @Test fun aFolderMovedInCutOnTheOther() = everyCut(folder = true, Way.In, cutTheOther = true)
    @Test fun aFolderMovedOutCutOnTheOther() = everyCut(folder = true, Way.Out, cutTheOther = true)
    @Test fun aFolderMovedBetweenCutOnTheOther() = everyCut(folder = true, Way.Between, cutTheOther = true)
}
