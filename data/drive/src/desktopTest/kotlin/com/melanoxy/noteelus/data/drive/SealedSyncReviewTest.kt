package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER_KEY
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_NOTE_FOLDER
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
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.sealedNotes
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// What the review of K5 found in step 3 of the encryption on Drive (docs/design/encrypted-containers.md,
// « What the review of K5 changed »): a plain file deleted unopened must hold nothing that is not in
// the sealed note of the device that deletes it. Two devices on one fake Drive, never a real service
class SealedSyncReviewTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val devices = mutableListOf(a, b)
    private val marker = "QXZ-revue"
    // A device whose rows kept aside stay in clear, since nothing opens them
    private val keptAside = mutableSetOf<SyncDevice>()
    // After a removal of the encryption the notes are in clear on Drive again, as asked
    private var markerMayShow = false

    @AfterTest
    fun close() {
        try {
            if (!markerMayShow) assertEquals(emptyList(), drive.holding(marker), "the marker is readable on Drive")
            for (device in devices - keptAside) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            devices.forEach { it.close() }
        }
    }

    private class Box(val id: Long, val uuid: String)

    // « Coffre » on A, one note directly in it and one in a folder, both devices synced
    private suspend fun boxOnBoth(): Box {
        val id = a.container("Coffre")
        a.noteIn(id, "Directe $marker", "texte direct $marker")
        a.note(a.folder("Dossier $marker", id), "Rangée $marker", "texte rangé $marker")
        a.synced()
        b.synced()
        return Box(id, checkNotNull(a.database.sealedDao().container(id)).uuid)
    }

    private suspend fun SyncDevice.uuidOf(title: String) = note(title).uuid

    // Every text the two devices hold of the container once both are open and synced, conflicts' sides too
    private suspend fun everyTextOnBoth(box: Box): Set<Pair<String, String>> {
        val onB = b.containerNamed("Coffre").id
        val seen = mutableSetOf<Pair<String, String>>()
        repeat(3) {
            for ((device, id) in listOf(a to box.id, b to onB)) {
                device.synced()
                device.conflicts().forEach { seen += it.thisDevice.title to it.thisDevice.text; seen += it.drive.title to it.drive.text }
                seen += device.texts(id).values
            }
        }
        return seen
    }

    // B sends a clear edit before A's turn; A is locked when the turn comes, so its step 3 leaves the
    // file (its revision is not the one A remembers). B's next sync hands the container off: its note,
    // unchanged since B's last sync, would take A's sealed twin, which does not hold B's edit, and
    // B's own step 3 would then delete that plain file at the revision B remembers: the one copy
    private suspend fun bSendsAClearEditBeforeAsTurnThenHandsOff(box: Box): String {
        val uuid = a.uuidOf("Directe $marker")
        a.encrypt(box.id)
        b.edit(b.note("Directe $marker").id, "édité sur B avant le tour $marker")
        b.synced()
        a.lock(box.id)
        a.synced()
        assertTrue(drive.holds("édité sur B avant le tour"), "A deleted a clear edit it never read")
        b.synced()
        assertTrue(drive.holds("édité sur B avant le tour"), "B deleted its own clear edit after taking A's older twin")
        assertTrue(checkNotNull(b.database.sealedDao().noteByUuid(uuid)).waitsForSeal, "B's text is not kept aside")
        return uuid
    }

    @Test
    fun aClearEditSentBeforeTheTurnSurvivesTheHandOffAndAOpenFirstTakesItInWithNoConflict() = runBlocking<Unit> {
        val box = boxOnBoth()
        val uuid = bSendsAClearEditBeforeAsTurnThenHandsOff(box)
        a.unlock(box.id)
        a.synced()
        val onB = b.containerNamed("Coffre").id
        b.unlock(onB)
        repeat(2) {
            b.synced()
            a.synced()
        }
        val edited = "Directe $marker" to "édité sur B avant le tour $marker"
        assertEquals(edited, a.texts(box.id).getValue(uuid))
        assertEquals(edited, b.texts(onB).getValue(uuid))
        assertEquals(emptyList(), a.conflicts())
        assertEquals(emptyList(), b.conflicts())
        assertEquals(a.sealedNotes(box.id), b.sealedNotes(onB))
    }

    @Test
    fun aClearEditSentBeforeTheTurnSurvivesTheHandOffWhenBOpensFirst() = runBlocking<Unit> {
        val box = boxOnBoth()
        bSendsAClearEditBeforeAsTurnThenHandsOff(box)
        b.unlock(b.containerNamed("Coffre").id)
        b.synced()
        a.unlock(box.id)
        val texts = everyTextOnBoth(box)
        assertTrue(("Directe $marker" to "édité sur B avant le tour $marker") in texts, "B's edit is lost: $texts")
    }

    // Someone who can write the Drive account, never the password: he makes a sealed folder for a
    // plain container's uuid (readable in its folder's properties), with a key file of his own and a
    // « twin » of one of its notes. The device that holds the container in clear may be blocked from
    // it (it shows locked and does not open), never lose its text, on the disk or on Drive
    @Test
    fun aSealedFolderForgedForAPlainContainerBlocksItButNeverDeletesItsText() = runBlocking<Unit> {
        val plain = b.container("Travail")
        b.noteIn(plain, "Claire", "texte clair à garder")
        b.synced()
        val hisDrive = FakeDrive()
        val his = SyncDevice(hisDrive).also { devices += it }
        val hisBox = his.container("Sien")
        his.noteIn(hisBox, "Sienne", "à lui")
        his.encrypt(hisBox, "son mot de passe")
        his.synced()
        val travail = b.containerNamed("Travail")
        val noteUuid = b.note("Claire").uuid
        val root = checkNotNull(drive.root())
        val time = kotlin.time.Clock.System.now()
        fun forge(name: String, isFolder: Boolean, parent: String, properties: Map<String, String>, content: String = "") =
            FakeDrive.File("forged-$name", name, isFolder, mutableListOf(parent), content = content, modifiedTime = time, createdTime = time, appProperties = properties.toMutableMap())
                .also { drive.files[it.id] = it }
        val folder = forge("Travail", true, root.id, mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_CONTAINER, DRIVE_UUID to travail.uuid))
        forge("key", false, folder.id, mapOf(DRIVE_KIND to DRIVE_KIND_CONTAINER_KEY, DRIVE_UUID to travail.uuid), hisDrive.ofKind(DRIVE_KIND_CONTAINER_KEY).single().content)
        forge("twin", false, folder.id, mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_NOTE, DRIVE_UUID to noteUuid, DRIVE_SEALED_NOTE_FOLDER to ""), hisDrive.sealedNotes().values.single())
        repeat(2) { b.synced() }
        assertTrue(drive.holds("texte clair à garder"), "the plain file is gone from Drive")
        val row = checkNotNull(b.database.sealedDao().noteByUuid(noteUuid))
        assertEquals("texte clair à garder", row.content, "B's own copy is gone")
        // Kept aside, in clear on B only, never sealed while nothing opened it: it is sealed under a
        // key only once the owner types a password that opens that key file
        assertTrue(row.waitsForSeal)
        keptAside += b
        assertTrue(b.containerNamed("Travail").isEncrypted && !b.vaultHere().isOpen(travail.uuid))
    }

    // The clean edit of a clear text taken in rests on the SHA-256 of the bytes sealed at the
    // encryption: a sealed edit made since on A must give a conflict with B's clear edit, never be
    // written over by it
    @Test
    fun aClearEditMeetingASealedEditMadeSinceTheEncryptionIsAConflictNeverAnOverwrite() = runBlocking<Unit> {
        val box = boxOnBoth()
        val uuid = a.uuidOf("Directe $marker")
        a.encrypt(box.id)
        a.type(a.noteIdOf(uuid), "scellé sur A $marker")
        b.edit(b.note("Directe $marker").id, "en clair sur B $marker")
        b.synced()
        a.synced()
        val conflict = a.conflicts().single { it.noteUuid == uuid }
        assertEquals("scellé sur A $marker", conflict.thisDevice.text)
        assertEquals("en clair sur B $marker", conflict.drive.text)
        assertEquals("scellé sur A $marker", a.texts(box.id).getValue(uuid).second)
    }

    // The scan every K5 test makes of what Drive holds sees a text however it is put there: in a
    // name, a content, a property, Base64 inside a content, or any metadata the fake does not keep
    @Test
    fun theScanOfDriveSeesATextInBase64AndInAnyMetadata() {
        val time = kotlin.time.Clock.System.now()
        fun file(id: String, content: String = "", other: String = "") =
            FakeDrive.File(id, "n", false, mutableListOf("p"), content = content, modifiedTime = time, createdTime = time, appProperties = mutableMapOf(), otherMetadata = other)
        val inBase64 = FakeDrive().apply {
            val encoded = java.util.Base64.getEncoder().encodeToString("{\"title\":\"$marker\"}".encodeToByteArray())
            files["a"] = file("a", content = "{\"v\":1,\"head\":\"$encoded\"}")
        }
        assertEquals(1, inBase64.holding(marker).size)
        val inMetadata = FakeDrive().apply { files["b"] = file("b", other = "{description=$marker}") }
        assertEquals(1, inMetadata.holding(marker).size)
    }

    // `hasChangesHere` guards the locked path of a removal made elsewhere, which deletes the
    // container's rows here: an edit sealed here and never sent (B offline, then locked) must make
    // that path wait for the unlock, where it becomes an edit or a conflict in clear
    @Test
    fun anEditSealedHereAndNeverSentSurvivesARemovalOfTheEncryptionMadeElsewhere() = runBlocking<Unit> {
        val box = boxOnBoth()
        val uuid = a.uuidOf("Directe $marker")
        a.encrypt(box.id)
        a.synced()
        b.synced()
        val onB = b.containerNamed("Coffre").id
        b.unlock(onB)
        b.type(b.noteIdOf(uuid), "jamais envoyé $marker")
        b.lock(onB)
        markerMayShow = true
        assertEquals(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Done, a.vaultHere().removeEncryption(box.id, CONTAINER_PASSWORD.toCharArray()))
        repeat(2) { a.synced() }
        b.synced()
        if (b.containerNamed("Coffre").isEncrypted) {
            b.unlock(onB)
            b.synced()
        }
        val texts = buildSet {
            add(b.note("Directe $marker").content)
            b.conflicts().forEach { add(it.thisDevice.text); add(it.drive.text) }
        }
        assertTrue("jamais envoyé $marker" in texts, "B's sealed edit is lost: $texts")
    }

    // A title changed in clear changes the plain file's name only: its content revision stays the
    // one A remembers. Step 3 must not take that for « as last synced »
    @Test
    fun aTitleChangedInClearBeforeStep3IsTakenInWhenOpen() = runBlocking<Unit> {
        val box = boxOnBoth()
        val uuid = a.uuidOf("Directe $marker")
        a.encrypt(box.id)
        b.database.noteDao().rename(b.note("Directe $marker").id, "Renommée sur B $marker", kotlin.time.Clock.System.now().toEpochMilliseconds())
        b.synced()
        a.synced()
        assertEquals("Renommée sur B $marker" to "texte direct $marker", a.texts(box.id).getValue(uuid))
        assertEquals(emptyList(), a.conflicts())
        b.synced()
        val onB = b.containerNamed("Coffre").id
        b.unlock(onB)
        b.synced()
        assertEquals("Renommée sur B $marker" to "texte direct $marker", b.texts(onB).getValue(uuid))
    }

    @Test
    fun aTitleChangedInClearWaitsWhileLockedThenIsTakenIn() = runBlocking<Unit> {
        val box = boxOnBoth()
        val uuid = a.uuidOf("Rangée $marker")
        a.encrypt(box.id)
        b.database.noteDao().rename(b.note("Rangée $marker").id, "Renommée en clair $marker", kotlin.time.Clock.System.now().toEpochMilliseconds())
        b.synced()
        a.lock(box.id)
        a.synced()
        assertTrue(drive.holds("Renommée en clair"), "A deleted a renamed plain file it could not read")
        a.unlock(box.id)
        a.synced()
        assertEquals("Renommée en clair $marker" to "texte rangé $marker", a.texts(box.id).getValue(uuid))
        b.synced()
        b.unlock(b.containerNamed("Coffre").id)
        assertTrue(("Renommée en clair $marker" to "texte rangé $marker") in everyTextOnBoth(box))
    }
}
