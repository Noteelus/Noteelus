package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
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
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// A crossing met by an edit made elsewhere (docs/design/encrypted-containers.md, « Decided while
// building the crossing on Drive »): B edits a note, in clear or sealed, while A moves it across. No
// text is lost: B's edit is carried over when the note was not changed on A, a conflict otherwise,
// and never deleted unopened. Two devices on the fake Drive, never a real service
class BorderCrossingEditsTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val marker = "QXZ-croisée"
    private var travail = 0L
    private var coffre = 0L
    private var second = 0L
    private var noteId = 0L
    private var uuid = ""

    @AfterTest
    fun close() {
        try {
            for (device in listOf(a, b)) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            a.close()
            b.close()
        }
    }

    // Travail plain, Coffre and Second encrypted, both devices synced; the note in `start`
    private suspend fun made(inCoffre: Boolean) {
        travail = a.container("Travail")
        coffre = a.container("Coffre")
        second = a.container("Second")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        noteId = a.noteIn(travail, "Note $marker", "texte de départ $marker")
        a.synced()
        if (inCoffre) {
            move(coffre)
            a.synced()
        }
        b.synced()
        uuid = checkNotNull(a.database.sealedDao().note(noteId)).uuid
    }

    private suspend fun move(to: Long) = assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(noteId, NotePlace.Container(to), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))

    private suspend fun SyncDevice.open(name: String) {
        val container = containerNamed(name)
        if (!vaultHere().isOpen(container.uuid)) unlock(container.id)
    }

    // Every text the devices hold of the note once both are open and synced, the sides of a conflict too
    private suspend fun everyText(): Set<String> {
        for (device in listOf(a, b)) {
            device.open("Coffre")
            device.open("Second")
        }
        repeat(3) { for (device in listOf(a, b)) device.synced() }
        val seen = mutableSetOf<String>()
        for (device in listOf(a, b)) {
            device.conflicts().filter { it.noteUuid == uuid }.forEach { seen += it.thisDevice.text; seen += it.drive.text }
            device.noteOrNull(uuid)?.takeIf { it.content.isNotEmpty() }?.let { seen += it.content }
            for (name in listOf("Coffre", "Second")) device.texts(device.containerNamed(name).id)[uuid]?.let { seen += it.second }
        }
        return seen
    }

    private suspend fun bEditsInClear(text: String) {
        b.edit(b.noteOrNull(uuid)!!.id, text)
    }

    private suspend fun bTypesSealed(text: String) {
        b.open("Coffre")
        b.type(b.noteIdOf(uuid), text)
    }

    @Test
    fun aClearEditSentBeforeAMoveInIsCarriedOverWhenANeverChangedIt() = runBlocking<Unit> {
        made(inCoffre = false)
        bEditsInClear("édité sur B en clair $marker")
        b.synced()
        move(coffre)
        a.synced()
        // Taken in as an edit, sent sealed, the plain file gone for good
        assertEquals(emptyList(), drive.noteFiles().filter { it.appProperties[DRIVE_UUID] == uuid }.map { it.name })
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals("édité sur B en clair $marker", a.texts(coffre)[uuid]?.second)
        b.synced()
        assertEquals("édité sur B en clair $marker", everyText().single())
        assertEquals(emptyList(), a.conflicts() + b.conflicts())
    }

    @Test
    fun aClearEditWaitsWhileTheMoverIsLockedThenIsTakenIn() = runBlocking<Unit> {
        made(inCoffre = false)
        move(coffre)
        bEditsInClear("édité sur B pendant que A est verrouillé $marker")
        b.synced()
        a.lock(coffre)
        a.synced()
        // Locked, A never deletes a file it did not read: the plain file stays, B keeps it plain
        assertTrue(drive.holds("édité sur B pendant que A est verrouillé"), "A deleted B's edit unopened")
        b.synced()
        assertEquals(travailOnB(), b.noteOrNull(uuid)?.containerId)
        bEditsInClear("encore édité sur B $marker")
        b.synced()
        a.unlock(coffre)
        a.synced()
        assertEquals(emptyList(), drive.holding(marker))
        b.synced()
        assertEquals(setOf("encore édité sur B $marker"), everyText())
    }

    private suspend fun travailOnB() = b.containerNamed("Travail").id

    @Test
    fun aClearEditMetByAnEditSealedOnTheMoverIsAConflict() = runBlocking<Unit> {
        made(inCoffre = false)
        bEditsInClear("clair sur B $marker")
        b.synced()
        move(coffre)
        a.type(noteId, "scellé sur A $marker")
        a.synced()
        assertEquals(emptyList(), drive.holding(marker))
        b.synced()
        val texts = everyText()
        assertTrue("clair sur B $marker" in texts && "scellé sur A $marker" in texts, "$texts")
        assertEquals(1, a.conflicts().size)
    }

    @Test
    fun aClearEditNotSentYetIsKeptAsideOnTheOtherDeviceAndCarriedOver() = runBlocking<Unit> {
        made(inCoffre = false)
        move(coffre)
        a.synced()
        // B edited in clear and did not sync before A's move reached Drive
        bEditsInClear("clair pas envoyé $marker")
        b.synced()
        val onB = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertTrue(onB.waitsForSeal, "B's edit was not kept aside")
        assertEquals(emptyList(), drive.holding(marker))
        assertEquals(setOf("clair pas envoyé $marker"), everyText())
        assertEquals(emptyList(), a.conflicts() + b.conflicts())
    }

    @Test
    fun aSealedEditSentBeforeAMoveOutIsAConflictOnTheMover() = runBlocking<Unit> {
        made(inCoffre = true)
        bTypesSealed("scellé sur B $marker")
        b.synced()
        move(travail)
        a.synced()
        assertEquals(emptyList(), drive.ofKind(DRIVE_KIND_SEALED_NOTE).filter { it.appProperties[DRIVE_UUID] == uuid })
        b.synced()
        val texts = everyText()
        assertTrue("scellé sur B $marker" in texts && "texte de départ $marker" in texts, "$texts")
    }

    @Test
    fun aSealedEditNotSentYetOnALockedDeviceWaitsForItsUnlock() = runBlocking<Unit> {
        made(inCoffre = true)
        bTypesSealed("scellé sur B pas envoyé $marker")
        b.lock(b.containerNamed("Coffre").id)
        move(travail)
        a.synced()
        b.synced()
        // Locked, B's change needs the key: it stays where it is, sealed
        assertEquals(b.containerNamed("Coffre").id, b.database.sealedDao().noteByUuid(uuid)?.containerId)
        assertTrue(drive.holds("texte de départ"), "A's note is not on Drive in clear")
        val texts = everyText()
        assertTrue("scellé sur B pas envoyé $marker" in texts && "texte de départ $marker" in texts, "$texts")
        assertEquals(travailOnB(), b.noteOrNull(uuid)?.containerId)
    }

    @Test
    fun aSealedEditSentBeforeAMoveBetweenIsAConflictOnTheMover() = runBlocking<Unit> {
        made(inCoffre = true)
        bTypesSealed("scellé sur B $marker")
        b.synced()
        move(second)
        a.synced()
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_NOTE).count { it.appProperties[DRIVE_UUID] == uuid })
        assertEquals(emptyList(), drive.holding(marker))
        b.synced()
        val texts = everyText()
        assertTrue("scellé sur B $marker" in texts && "texte de départ $marker" in texts, "$texts")
        assertEquals(b.containerNamed("Second").id, b.database.sealedDao().noteByUuid(uuid)?.containerId)
    }

    @Test
    fun aSealedEditNotSentYetMeetsAMoveBetweenAsAConflictOnceBothAreOpen() = runBlocking<Unit> {
        made(inCoffre = true)
        bTypesSealed("scellé sur B pas envoyé $marker")
        move(second)
        a.synced()
        b.synced()
        assertEquals(emptyList(), drive.holding(marker))
        val texts = everyText()
        assertTrue("scellé sur B pas envoyé $marker" in texts && "texte de départ $marker" in texts, "$texts")
        assertEquals(b.containerNamed("Second").id, b.database.sealedDao().noteByUuid(uuid)?.containerId)
    }

    // A move or the Corbeille changed in a sealed note leaves its revision as it was: the mover then
    // deletes it unopened. Its text was the mover's: nothing is lost, the move wins
    @Test
    fun aSealedNoteTrashedElsewhereWhileMovedOutLosesNoText() = runBlocking<Unit> {
        made(inCoffre = true)
        b.open("Coffre")
        b.repository.deleteNote(b.noteIdOf(uuid))
        b.synced()
        move(travail)
        a.synced()
        b.synced()
        assertEquals(setOf("texte de départ $marker"), everyText())
        assertEquals(travailOnB(), b.noteOrNull(uuid)?.containerId)
    }
}
