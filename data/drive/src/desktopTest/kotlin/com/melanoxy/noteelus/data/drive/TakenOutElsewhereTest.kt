package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_CONTAINER
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.containerNamed
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.holding
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.newSealedNote
import com.melanoxy.noteelus.testing.data.noteIdOf
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

// A note taken out of an encrypted container on another device is never decrypted here on Drive's
// word (the owner's decision of 14 November, « quand on sort une note chiffrée vers clair un mot de
// passe doit être demandé de toute façon »): it stays sealed where it is until the container's
// password is typed here for it. Two devices on the fake Drive, never a real service; and the
// review's measured attack, someone who writes the Drive account forging a plain file for a sealed
// note
class TakenOutElsewhereTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private var b = SyncDevice(drive).also { it.exits = SyncDevice.Exits.AskedLater }
    private val marker = "QXZ-sortie"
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

    // Travail plain, Coffre encrypted with « Codes » in it on both devices, open on both; a note of
    // Travail that links to it
    private suspend fun made() {
        val travail = a.container("Travail")
        val coffre = a.container("Coffre")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        val id = a.newSealedNote(coffre, "Codes $marker", "le texte $marker")
        uuid = checkNotNull(a.database.sealedDao().note(id)).uuid
        a.noteIn(travail, "Lien", "::note $uuid")
        a.synced()
        b.synced()
        b.unlock(b.containerNamed("Coffre").id)
        assertEquals("le texte $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.second)
    }

    private suspend fun SyncDevice.takeOut(): PasteOutcome = repository.pasteNote(
        noteIdOf(uuid), NotePlace.Container(containerNamed("Travail").id), isCut = true, copySuffix = "(copie)", exits = vaultHere().passesOut(CONTAINER_PASSWORD),
    )

    private suspend fun SyncDevice.isSealedHere(): Boolean = database.sealedDao().noteByUuid(uuid)?.sealedHead != null

    private suspend fun SyncDevice.sealedBytes(): String? = database.sealedDao().noteByUuid(uuid)?.let { row -> row.sealedHead?.let { sealedNoteFile(it, checkNotNull(row.sealedBody)) } }

    // A on its own, B asked: B keeps the note sealed and says so, Drive gets nothing of it from B;
    // B says yes with the password: both end with the note in clear once, its uuid and its link
    @Test
    fun aNoteTakenOutOnADeviceWaitsSealedOnTheOtherUntilItsPasswordIsTypedThere() = runBlocking<Unit> {
        made()
        assertEquals(PasteOutcome.Pasted, a.takeOut())
        a.synced()
        val before = b.sealedBytes()
        b.synced()
        b.synced()
        assertEquals(before, b.sealedBytes(), "B keeps it sealed, as it was")
        assertEquals(b.containerNamed("Coffre").id, b.database.sealedDao().noteByUuid(uuid)?.containerId)
        val waiting = b.sync.takenOutElsewhere.value.single()
        assertEquals("Coffre", waiting.container.name)
        assertEquals(1, waiting.notes)
        assertEquals(false, waiting.isWhole)
        // Locked, nothing of it is said, as its conflicts
        b.lock(b.containerNamed("Coffre").id)
        b.synced()
        assertEquals(emptyList(), b.sync.takenOutElsewhere.value)
        b.unlock(b.containerNamed("Coffre").id)
        b.synced()
        assertEquals(1, b.sync.takenOutElsewhere.value.size)

        // A wrong password gives no pass, and waits as the unlock does
        val wrong = b.vaultHere().passToLeave(b.containerNamed("Coffre").id, "pas le bon".toCharArray())
        assertIs<VaultAnswer.Wrong>(wrong.answer)
        assertNull(wrong.pass)
        assertNotNull(b.vaultHere().waitsUntil(b.containerNamed("Coffre").uuid), "the unlock's own wait: one count of wrong tries")
        Thread.sleep(1_100)
        assertEquals(listOf("Coffre"), b.sayYesToWhatWaits())
        b.synced()
        a.synced()
        for (device in listOf(a, b)) {
            val note = assertNotNull(device.noteOrNull(uuid), "the note is on ${if (device === a) "A" else "B"}")
            assertEquals("le texte $marker", note.content)
            assertEquals(device.containerNamed("Travail").id, note.containerId)
            assertNull(device.database.sealedDao().noteByUuid(uuid)?.sealedHead)
        }
        assertEquals(1, b.notes().count { it.uuid == uuid })
        assertTrue(b.notes().any { it.content == "::note $uuid" } && a.notes().any { it.content == "::note $uuid" }, "the link names the same uuid")
        assertEquals(emptyList(), b.sync.takenOutElsewhere.value)
        assertEquals(1, drive.files.values.count { it.appProperties[DRIVE_UUID] == uuid })
    }

    // B refuses: stable for ten more passes on both sides (no request that writes, from either),
    // nothing lost, B's edit kept sealed here and never on Drive; a yes later makes it a conflict
    @Test
    fun refusedTheNoteStaysSealedHereStableForTenPassesAndAnEditHereWaitsWithIt() = runBlocking<Unit> {
        made()
        a.takeOut()
        a.synced()
        b.exits = SyncDevice.Exits.Refuses
        b.synced()
        b.type(b.noteIdOf(uuid), "écrit sur B $marker")
        b.synced()
        val snapshot = drive.files.values.associate { it.id to (it.revision to it.version) }
        val writesBefore = drive.requests.count { !it.startsWith("GET ") }
        repeat(10) {
            a.synced()
            b.synced()
        }
        assertEquals(snapshot, drive.files.values.associate { it.id to (it.revision to it.version) }, "Drive changed")
        assertEquals(writesBefore, drive.requests.count { !it.startsWith("GET ") }, "a device wrote to Drive")
        assertTrue(drive.holding("écrit sur B").isEmpty(), "B's edit is on Drive: ${drive.holding("écrit sur B")}")
        assertEquals("le texte $marker", a.noteOrNull(uuid)?.content, "A keeps it in clear")
        assertEquals("écrit sur B $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.second, "B keeps its edit, sealed")
        assertEquals(1, b.sync.takenOutElsewhere.value.single().notes)

        // Said yes at last: B's edit and A's text are a conflict, nothing lost
        assertEquals(listOf("Coffre"), b.sayYesToWhatWaits())
        b.synced()
        val conflict = b.conflicts().single { it.noteUuid == uuid }
        assertEquals("écrit sur B $marker", conflict.thisDevice.text)
        assertEquals("le texte $marker", conflict.drive.text)
    }

    // The review's measured attack: someone who writes the Drive account deletes the sealed file and
    // makes a plain file for the note's uuid; B has an edit not sent yet. Nothing of the note goes to
    // Drive in clear from B, before and after the owner refuses, and B's own copy stays
    @Test
    fun aForgedMoveOutSendsNothingInClearFromThisDeviceBeforeOrAfterARefusal() = runBlocking<Unit> {
        made()
        // B edits; its sync of that edit never happens before the forgery
        b.type(b.noteIdOf(uuid), "secret de B pas encore envoyé $marker")
        val sealed = drive.files.values.single { it.appProperties[DRIVE_UUID] == uuid && it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_NOTE }
        drive.deleteForGoodByHand(sealed)
        forgePlainFile(createdBefore = null)
        b.synced()
        b.synced()
        assertTrue(drive.holding("secret de B").isEmpty(), "B sent its text in clear: ${drive.holding("secret de B")}")
        assertTrue(b.isSealedHere(), "B's own sealed copy is kept")
        assertEquals("secret de B pas encore envoyé $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.second)
        assertEquals(1, b.sync.takenOutElsewhere.value.single().notes, "the owner is told")
        b.exits = SyncDevice.Exits.Refuses
        repeat(3) { b.synced() }
        assertTrue(drive.holding("secret de B").isEmpty())
        assertTrue(b.isSealedHere())
        assertTrue(b.conflicts().none { it.noteUuid == uuid }, "no conflict offers to send it")
    }

    // The same with a forged createdTime: the sealed file stays, a plain file older than it is made
    // (the race rule took the oldest side). Nothing in clear from B, its note stays sealed
    @Test
    fun aForgedCreatedTimeSendsNothingInClearFromThisDevice() = runBlocking<Unit> {
        made()
        b.type(b.noteIdOf(uuid), "secret de B $marker")
        b.synced()
        b.type(b.noteIdOf(uuid), "secret de B encore $marker")
        val sealed = drive.files.values.single { it.appProperties[DRIVE_UUID] == uuid && it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_NOTE }
        forgePlainFile(createdBefore = sealed.createdTime - 1.hours)
        repeat(3) { b.synced() }
        assertTrue(drive.holding("secret de B").isEmpty(), "B sent its text in clear: ${drive.holding("secret de B")}")
        assertTrue(b.isSealedHere())
        assertTrue(b.conflicts().none { it.noteUuid == uuid })
    }

    // The encryption of the whole container removed on Drive by hand (the folder's kind changed to a
    // plain container's) while B is open with an edit not sent: B opens nothing, sends nothing in
    // clear, and waits for its password
    @Test
    fun aRemovalOfTheEncryptionForgedOnDriveOpensNothingHere() = runBlocking<Unit> {
        made()
        b.type(b.noteIdOf(uuid), "secret de B $marker")
        val folder = drive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_CONTAINER }
        folder.appProperties[DRIVE_KIND] = DRIVE_KIND_CONTAINER
        repeat(3) { b.synced() }
        assertTrue(drive.holding("secret de B").isEmpty(), "B sent its text in clear: ${drive.holding("secret de B")}")
        assertTrue(b.containerNamed("Coffre").isEncrypted, "B removed its encryption on Drive's word")
        assertTrue(b.isSealedHere())
        val waiting = b.sync.takenOutElsewhere.value.single()
        assertTrue(waiting.isWhole)
    }

    // An honest removal on A is followed by B once its password is typed there
    @Test
    fun aRemovalOfTheEncryptionOnADeviceIsFollowedOnTheOtherWithItsPassword() = runBlocking<Unit> {
        made()
        assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(a.containerNamed("Coffre").id, CONTAINER_PASSWORD.toCharArray()))
        a.synced()
        a.synced()
        b.synced()
        assertTrue(b.containerNamed("Coffre").isEncrypted)
        assertTrue(b.sync.takenOutElsewhere.value.single().isWhole)
        b.sayYesToWhatWaits()
        b.synced()
        assertTrue(!b.containerNamed("Coffre").isEncrypted)
        assertEquals("le texte $marker", b.noteOrNull(uuid)?.content)
    }

    // While a move out or a removal made elsewhere waits here, the files' pass of this device deletes
    // no plain copy the other device sent, and sends nothing into the plain folder
    @Test
    fun whileItWaitsTheFilesPassKeepsThePlainCopiesAndSendsNothingInClear() = runBlocking<Unit> {
        made()
        val stored = "5b7c3a52-7b1e-4c55-9d3e-2a6b7c8d9e07.jpg"
        val picture = ByteArray(60_000) { (it * 13 % 251).toByte() }
        val photo = a.noteIn(a.containerNamed("Travail").id, "Photo $marker", "avant $marker\n![légende]($stored)\n")
        a.file(stored, picture)
        java.io.File(checkNotNull(a.dataFolder), stored).writeBytes(picture)
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(photo, NotePlace.Container(a.containerNamed("Coffre").id), isCut = true, copySuffix = "(copie)"))
        a.syncedWithFiles()
        b.syncedWithFiles()
        a.syncedWithFiles()
        // Out again on A; B refuses for a while
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(photo, NotePlace.Container(a.containerNamed("Travail").id), isCut = true, copySuffix = "(copie)", exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        b.exits = SyncDevice.Exits.Refuses
        repeat(3) {
            a.syncedWithFiles()
            b.syncedWithFiles()
        }
        assertTrue(drive.attachmentFiles().any { it.appProperties[DRIVE_STORED_NAME] == stored }, "the plain copy A sent is gone from Drive")
        assertEquals(1, b.sync.takenOutElsewhere.value.single().notes)

        // The whole encryption removed on A: B waits, sends nothing into the plain folder
        assertEquals(VaultAnswer.Done, a.vaultHere().removeEncryption(a.containerNamed("Coffre").id, CONTAINER_PASSWORD.toCharArray()))
        repeat(3) { a.syncedWithFiles() }
        val folder = drive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER && it.name == "Coffre" }
        val inIt = drive.files.values.filter { folder.id in it.parents }.map { it.id }.toSet()
        repeat(3) {
            b.syncedWithFiles()
            a.syncedWithFiles()
        }
        assertTrue(b.containerNamed("Coffre").isEncrypted)
        assertEquals(inIt, drive.files.values.filter { folder.id in it.parents }.map { it.id }.toSet(), "B sent something into the plain folder")
        assertTrue(drive.attachmentFiles().any { it.appProperties[DRIVE_STORED_NAME] == stored })
        assertEquals(emptyList(), drive.holding("le texte forgé"))
    }

    // A move into an encrypted container made elsewhere only seals: followed as before, nothing asked
    @Test
    fun aMoveIntoAnEncryptedContainerMadeElsewhereAsksNothing() = runBlocking<Unit> {
        made()
        val claire = a.noteIn(a.containerNamed("Travail").id, "Claire $marker", "en clair $marker")
        a.synced()
        b.synced()
        val claireUuid = checkNotNull(a.database.sealedDao().note(claire)).uuid
        assertEquals(PasteOutcome.Pasted, a.repository.pasteNote(claire, NotePlace.Container(a.containerNamed("Coffre").id), isCut = true, copySuffix = "(copie)"))
        a.synced()
        b.synced()
        assertEquals(emptyList(), b.sync.takenOutElsewhere.value)
        assertNotNull(b.database.sealedDao().noteByUuid(claireUuid)?.sealedHead)
        assertEquals("en clair $marker", b.texts(b.containerNamed("Coffre").id)[claireUuid]?.second)
    }

    // A plain file for the note's uuid in Travail's Drive folder, as someone who writes the account
    // would make it; createdBefore: its createdTime, older than the sealed file's
    // The yes is bound to the Drive file as the question showed it (the review of the password at
    // the exit): someone who writes the account rewrites that very file between the question and
    // the sync that follows the yes. B keeps its sealed text, takes nothing it was not asked about,
    // and asks again; a yes to what is shown then takes it
    @Test
    fun aPlainFileRewrittenAfterTheQuestionIsAskedAgainNeverTaken() = runBlocking<Unit> {
        made()
        assertEquals(PasteOutcome.Pasted, a.takeOut())
        a.synced()
        b.synced()
        val shown = b.sync.takenOutElsewhere.value.single()
        val plain = drive.files.values.single { it.appProperties[DRIVE_UUID] == uuid && it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
        plain.content = "le texte réécrit après la question"
        plain.revision++
        plain.version++
        val pass = assertNotNull(b.vaultHere().passToLeave(b.containerNamed("Coffre").id, CONTAINER_PASSWORD.toCharArray()).pass)
        assertTrue(b.sync.followOut(shown, pass))
        b.synced()
        b.synced()
        assertTrue(b.isSealedHere(), "B followed a file it was never asked about")
        assertEquals("le texte $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.second)
        assertTrue(b.notes().none { it.content.contains("réécrit") }, "B took the rewritten text")
        val again = b.sync.takenOutElsewhere.value.single()
        assertTrue(again.shown != shown.shown, "the question shows the file as it is now")
        // Its title alone changed (Drive's name, not its content): asked again too
        drive.renameByHand(plain, "Autre titre.md")
        val renamedPass = assertNotNull(b.vaultHere().passToLeave(b.containerNamed("Coffre").id, CONTAINER_PASSWORD.toCharArray()).pass)
        assertTrue(b.sync.followOut(again, renamedPass))
        b.synced()
        assertTrue(b.isSealedHere(), "B followed a file renamed after its question")
        assertEquals(listOf("Coffre"), b.sayYesToWhatWaits())
        b.synced()
        assertEquals("le texte réécrit après la question", b.noteOrNull(uuid)?.content)
        assertNull(b.database.sealedDao().noteByUuid(uuid)?.sealedHead)
    }

    // A folder taken out on A: the yes binds the plain file of each of its notes too. A note's file
    // rewritten after the question is not taken with the folder; asked again, then taken
    @Test
    fun aNoteOfAFolderTakenOutRewrittenAfterTheQuestionIsAskedAgain() = runBlocking<Unit> {
        made()
        val dossier = a.folder("Dossier $marker", a.containerNamed("Coffre").id)
        val inside = kotlin.uuid.Uuid.random().toString()
        a.repository.createNote(NotePlace.Folder(dossier), "Dedans $marker", "dans le dossier $marker", inside)
        a.synced()
        b.synced()
        assertEquals(PasteOutcome.Pasted, a.repository.pasteFolder(dossier, isCut = true, copySuffix = "(copie)", containerId = a.containerNamed("Travail").id, exits = a.vaultHere().passesOut(CONTAINER_PASSWORD)))
        a.synced()
        b.synced()
        val shown = b.sync.takenOutElsewhere.value.single()
        val plain = drive.files.values.single { it.appProperties[DRIVE_UUID] == inside && it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE }
        plain.content = "réécrit dans le dossier"
        plain.revision++
        plain.version++
        val pass = assertNotNull(b.vaultHere().passToLeave(b.containerNamed("Coffre").id, CONTAINER_PASSWORD.toCharArray()).pass)
        assertTrue(b.sync.followOut(shown, pass))
        b.synced()
        assertNotNull(b.database.sealedDao().noteByUuid(inside)?.sealedHead, "B took the folder with a note rewritten after its question")
        assertTrue(b.notes().none { it.content.contains("réécrit") })
        assertEquals(listOf("Coffre"), b.sayYesToWhatWaits())
        b.synced()
        assertEquals("réécrit dans le dossier", b.noteOrNull(inside)?.content)
    }

    // A plain file added beside the sealed one (the sealed file kept, the plain one newer), B with
    // an edit not sent: nothing decrypted, nothing in clear, before the question, after a refusal,
    // ten passes, and across a restart of the app (the approvals and the waiting are in memory only)
    @Test
    fun aPlainFileForgedBesideTheSealedOneSendsNothingInClearAcrossTenPassesAndARestart() = runBlocking<Unit> {
        made()
        b.type(b.noteIdOf(uuid), "secret de B à côté $marker")
        forgePlainFile(createdBefore = null)
        b.synced()
        assertTrue(drive.holding("secret de B").isEmpty(), "before the question: ${drive.holding("secret de B")}")
        assertTrue(b.isSealedHere())
        b.exits = SyncDevice.Exits.Refuses
        repeat(10) { b.synced() }
        assertTrue(drive.holding("secret de B").isEmpty(), "after a refusal: ${drive.holding("secret de B")}")
        assertTrue(b.isSealedHere())
        assertTrue(b.conflicts().none { it.noteUuid == uuid }, "no conflict offers to send it")
        b = b.restarted()
        repeat(2) { b.synced() }
        b.unlock(b.containerNamed("Coffre").id)
        repeat(3) { b.synced() }
        assertTrue(drive.holding("secret de B").isEmpty(), "after a restart: ${drive.holding("secret de B")}")
        assertTrue(b.isSealedHere())
        assertEquals("secret de B à côté $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.second)
        assertTrue(b.conflicts().none { it.noteUuid == uuid })
    }

    private fun forgePlainFile(createdBefore: kotlin.time.Instant?) {
        val travail = drive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_CONTAINER && it.name == "Travail" }
        val time = createdBefore ?: kotlin.time.Clock.System.now()
        drive.files["forged-$uuid"] = FakeDrive.File(
            "forged-$uuid", "Codes.md", false, mutableListOf(travail.id), content = "le texte forgé",
            modifiedTime = time, createdTime = time, appProperties = mutableMapOf(DRIVE_KIND to DRIVE_KIND_NOTE, DRIVE_UUID to uuid),
        )
    }
}
