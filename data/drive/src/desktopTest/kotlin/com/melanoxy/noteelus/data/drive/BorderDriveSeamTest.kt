package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.deletedIds
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.testing.data.patchedIds
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The seam between the border (lot K4) and Drive's sealed pass (lot K5), the three crossings K4's
// review measured (docs/design/encrypted-containers.md, « What the review of K4 changed »), now as
// they must end: after A's next pass Drive holds the note once, on the side where it is now, the
// old side's file deleted for good (never trashed); B, its containers locked, takes the crossing
// with the note's uuid and nothing opened; once B opens them, the same text
class BorderDriveSeamTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val marker = "QXZ-couture-K4"

    @AfterTest
    fun close() {
        try {
            for (device in listOf(a, b)) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            a.close()
            b.close()
        }
    }

    private suspend fun type(noteId: Long, text: String) {
        a.session.openNote(noteId)
        a.session.edit(a.session.editorStateFlow.value.bufferId) { it.copy(text = text) }
        a.session.flush()
    }

    // The files Drive holds of one uuid: its plain notes and its sealed ones, each with its folder's name
    private fun filesOf(uuid: String): List<String> = drive.files.values
        .filter { it.appProperties[DRIVE_UUID] == uuid }
        .map { "${it.appProperties[DRIVE_KIND]} in ${it.parents.map { parent -> drive.files[parent]?.name }}" }
        .sorted()

    @Test
    fun aNoteMovedInBetweenAndOutIsOnceOnDriveOnItsSideAndTheOtherDeviceFollowsLocked() = runBlocking<Unit> {
        val travail = a.container("Travail")
        val coffre = a.container("Coffre")
        val second = a.container("Second")
        val noteId = a.noteIn(travail, "Claire", "avant")
        a.noteIn(coffre, "Dedans", "dedans")
        a.noteIn(second, "Autre", "autre")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        a.synced()
        b.synced()
        val coffreOnB = b.containerNamed("Coffre")
        val secondOnB = b.containerNamed("Second")
        val travailOnB = b.containerNamed("Travail")
        assertTrue(coffreOnB.isEncrypted && secondOnB.isEncrypted)
        val uuid = checkNotNull(a.database.sealedDao().note(noteId)).uuid
        val plainFile = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == uuid }.id
        val coffreFolder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single { it.name == "Coffre" }.id
        val secondFolder = drive.ofKind(DRIVE_KIND_SEALED_CONTAINER).single { it.name == "Second" }.id

        // In: the plain file goes for good once the sealed one is up; B takes the twin, locked
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(coffre), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        type(noteId, "avant $marker")
        a.synced()
        assertEquals(listOf("$DRIVE_KIND_SEALED_NOTE in [Coffre]"), filesOf(uuid))
        assertNull(drive.files[plainFile])
        assertTrue(plainFile in drive.deletedIds() && plainFile !in drive.patchedIds(), "the plain file was trashed, not deleted for good")
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals(emptyList(), drive.holding("avant"))
        b.synced()
        val onB = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertEquals(coffreOnB.id, onB.containerId)
        assertFalse(onB.waitsForSeal)
        assertEquals(drive.sealedNotes()[uuid], sealedNoteFile(checkNotNull(onB.sealedHead), checkNotNull(onB.sealedBody)))
        assertEquals(emptyList(), b.dao.noteSyncRows().filter { it.uuid == uuid })
        assertEquals(drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == uuid }.id, b.database.sealedDao().sealedSyncRow("note", uuid)?.fileId)

        // Between: the first container's sealed file goes once the second's is up; B follows, locked
        val inCoffre = drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == uuid }.id
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(second), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        type(noteId, "avant $marker entre")
        a.synced()
        assertEquals(listOf("$DRIVE_KIND_SEALED_NOTE in [Second]"), filesOf(uuid))
        assertTrue(inCoffre in drive.deletedIds())
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        assertEquals(emptyList(), drive.holding(marker))
        b.synced()
        val betweenOnB = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertEquals(secondOnB.id, betweenOnB.containerId)
        assertEquals(drive.sealedNotes()[uuid], sealedNoteFile(checkNotNull(betweenOnB.sealedHead), checkNotNull(betweenOnB.sealedBody)))
        assertEquals(secondOnB.uuid, b.database.sealedDao().sealedSyncRow("note", uuid)?.containerUuid)

        // Out: the plain file goes up, the sealed one goes for good; B gets it in clear, no key asked
        val inSecond = drive.ofKind(DRIVE_KIND_SEALED_NOTE).single { it.appProperties[DRIVE_UUID] == uuid }.id
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(travail), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        a.synced()
        assertEquals(listOf("$DRIVE_KIND_NOTE in [Travail]"), filesOf(uuid))
        assertTrue(inSecond in drive.deletedIds())
        assertEquals("avant $marker entre", drive.noteFiles().single { it.appProperties[DRIVE_UUID] == uuid }.content)
        assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
        b.synced()
        val outOnB = checkNotNull(b.noteOrNull(uuid))
        assertEquals(travailOnB.id, outOnB.containerId)
        assertEquals("Claire" to "avant $marker entre", outOnB.title to outOnB.content)
        assertNull(outOnB.deletedAt)
        assertNull(b.database.sealedDao().sealedSyncRow("note", uuid))
        assertEquals(uuid, b.dao.noteSyncRows().single { it.uuid == uuid }.uuid)
        assertTrue(drive.ofKind(DRIVE_KIND_SEALED_NOTE).none { it.appProperties[DRIVE_UUID] == uuid })

        // Every note once on both, the containers' own notes untouched; a pass more moves nothing
        val before = drive.requests.size
        a.synced()
        b.synced()
        assertTrue(drive.requests.drop(before).none { !it.startsWith("GET") }, "${drive.requests.drop(before)}")
        b.unlock(coffreOnB.id)
        b.unlock(secondOnB.id)
        assertEquals(listOf("Dedans" to "dedans"), b.texts(coffreOnB.id).values.toList())
        assertEquals(listOf("Autre" to "autre"), b.texts(secondOnB.id).values.toList())
        assertEquals(3, a.liveNotes().size)
        assertEquals(3, b.liveNotes().size)
        assertEquals(listOf(uuid), b.database.noteDao().getNotesByUuidsFlow(listOf(uuid)).first().map { it.uuid })
        assertTrue(coffreFolder != secondFolder)
    }
}
