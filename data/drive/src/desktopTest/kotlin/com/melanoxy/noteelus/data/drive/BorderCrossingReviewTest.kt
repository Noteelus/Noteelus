package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_NOTE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FOLDER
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
import com.melanoxy.noteelus.testing.data.passesOut
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRule
import com.melanoxy.noteelus.testing.data.texts
import com.melanoxy.noteelus.testing.data.type
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the hostile review of the crossing on Drive found and fixed (docs/design/encrypted-
// containers.md, « What the review of the crossing on Drive changed »): each test is red without its
// fix. Two devices on the fake Drive, never a real service
class BorderCrossingReviewTest {

    private val drive = FakeDrive()
    private val a = SyncDevice(drive)
    private val b = SyncDevice(drive)
    private val devices = listOf(a, b)
    private val marker = "QXZ-revue"
    private var uuid = ""
    private var other = ""
    private var folderUuid = ""

    @AfterTest
    fun close() {
        try {
            for (device in devices) assertEquals(emptyList(), runBlocking { device.rowsBreakingTheRule() })
        } finally {
            a.close()
            b.close()
        }
    }

    // Travail plain, Coffre and Second encrypted on A, locked on B; « Note » and « Autre », directly
    // in Travail or in its folder « Dossier », or the first in Coffre; both devices synced
    private suspend fun made(inFolder: Boolean = false, inCoffre: Boolean = false) {
        val travail = a.container("Travail")
        val coffre = a.container("Coffre")
        val second = a.container("Second")
        a.synced()
        b.synced()
        a.encrypt(coffre)
        a.encrypt(second)
        val folder = if (inFolder) a.folder("Dossier $marker", travail) else null
        val ids = listOf("Note" to "texte de départ", "Autre" to "texte de l'autre").map { (title, text) ->
            if (folder != null) a.note(folder, "$title $marker", "$text $marker") else a.noteIn(travail, "$title $marker", "$text $marker")
        }
        uuid = checkNotNull(a.database.sealedDao().note(ids[0])).uuid
        other = checkNotNull(a.database.sealedDao().note(ids[1])).uuid
        folderUuid = folder?.let { checkNotNull(a.database.sealedDao().folder(it)).uuid }.orEmpty()
        a.synced()
        if (inCoffre) {
            a.move(uuid, "Coffre")
            a.synced()
        }
        b.synced()
    }

    private suspend fun SyncDevice.open(name: String) {
        val container = containerNamed(name)
        if (!vaultHere().isOpen(container.uuid)) unlock(container.id)
    }

    private suspend fun SyncDevice.move(noteUuid: String, to: String): PasteOutcome {
        if (to != "Travail") open(to)
        return repository.pasteNote(noteIdOf(noteUuid), NotePlace.Container(containerNamed(to).id), isCut = true, copySuffix = "(copie)", exits = vaultHere().passesOut(CONTAINER_PASSWORD))
    }

    private suspend fun SyncDevice.moveFolder(to: String): PasteOutcome {
        if (to != "Travail") open(to)
        val folder = checkNotNull(database.sealedDao().folderByUuid(folderUuid))
        return repository.pasteFolder(folder.id, isCut = true, copySuffix = "(copie)", containerId = containerNamed(to).id, exits = vaultHere().passesOut(CONTAINER_PASSWORD))
    }

    // The name of the container a note is in here, « (corbeille) » after it when it is there
    private suspend fun SyncDevice.placeOf(noteUuid: String): String? {
        val note = database.sealedDao().noteByUuid(noteUuid) ?: return null
        val containerId = note.containerId ?: database.sealedDao().folder(checkNotNull(note.folderId))?.containerId
        return containers().single { it.id == containerId }.name + (if (note.folderId != null) "/Dossier" else "") + if (note.deletedAt != null) " (corbeille)" else ""
    }

    // Its text here: in clear, or opened
    private suspend fun SyncDevice.textOf(noteUuid: String): String? {
        val note = database.sealedDao().noteByUuid(noteUuid) ?: return null
        if (note.sealedHead == null) return note.content
        for (name in listOf("Coffre", "Second")) {
            open(name)
            texts(containerNamed(name).id)[noteUuid]?.let { return it.second }
        }
        return null
    }

    private fun filesOf(noteUuid: String) = drive.files.values.filter { it.appProperties[DRIVE_UUID] == noteUuid }

    private suspend fun nothingLeftToDelete() = devices.forEach { assertEquals(emptyList(), it.database.sealedDao().deleteForGoodRows()) }

    // Every text the devices hold of the note, the sides of a conflict too
    private suspend fun everyText(): Set<String> {
        val seen = mutableSetOf<String>()
        for (device in devices) {
            device.conflicts().filter { it.noteUuid == uuid }.forEach { seen += it.thisDevice.text; seen += it.drive.text }
            device.textOf(uuid)?.let { seen += it }
        }
        return seen
    }

    // A sync cut at one request: before Drive looks at it, or once Drive did it and before its answer
    private suspend fun SyncDevice.syncCutAt(answerLost: Boolean, isIt: (method: String, path: String) -> Boolean) {
        var cut = false
        drive.beforeAnswer = { method, path ->
            if (!cut && isIt(method, path)) {
                cut = true
                if (!answerLost) throw IOException("cut")
                drive.loseAnswers = true
                drive.requestsBeforeCut = 0
            }
        }
        syncNow()
        drive.beforeAnswer = null
        drive.offline = false
        drive.requestsBeforeCut = null
        drive.loseAnswers = false
        assertTrue(cut, "the sync never made that request")
    }

    // ---- THE PROPERTY TEST'S SEED 48 ----

    // A moved the folder into Coffre, then one note of it back out; B had edited that note in clear.
    // Before, B never took the folder (it waited for the note, still on Drive on its own side) and
    // never sent its edit (the note waited for its folder, gone from Drive): both for ever, the
    // folder's other note in clear on B, B's edit on B alone, and B said « synced »
    @Test
    fun aNoteTakenOutOfAFolderThatWentInWhileEditedElsewhereLeavesItThereTooAndItsEditGoes() = runBlocking<Unit> {
        made(inFolder = true)
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Coffre"))
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Travail"))
        b.edit(b.noteIdOf(uuid), "édité sur B $marker")
        a.synced()
        b.synced()
        assertEquals("Coffre/Dossier", b.placeOf(other), "B did not take the folder")
        assertNotNull(b.database.sealedDao().noteByUuid(other)?.sealedHead, "the folder's other note is in clear on B")
        assertEquals("Travail", b.placeOf(uuid))
        assertEquals(emptyList(), b.conflicts(), "an edit met by a move is no conflict")
        b.synced()
        a.synced()
        for (device in devices) {
            assertEquals("Travail", device.placeOf(uuid))
            assertEquals("édité sur B $marker", device.textOf(uuid))
        }
        assertEquals(emptyList(), drive.holding("texte de l'autre"))
        nothingLeftToDelete()
    }

    // ---- THE PROPERTY TEST'S SEEDS 74 AND 83 ----

    // B moved the note into Coffre, synced, moved it out again (and edited it), and its next sync
    // was cut before it deleted the sealed file the note left. A was away the whole time
    private suspend fun bMovedItInAndOutAndWasCutBeforeItDeletedTheSealedFile(editedOnB: String?): String {
        made()
        assertEquals(PasteOutcome.Pasted, b.move(uuid, "Coffre"))
        b.synced()
        val left = filesOf(uuid).single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_NOTE }.id
        assertEquals(PasteOutcome.Pasted, b.move(uuid, "Travail"))
        editedOnB?.let { b.edit(b.noteIdOf(uuid), it) }
        b.syncCutAt(answerLost = false) { method, path -> method == "DELETE" && path.endsWith(left) }
        assertEquals(setOf(DRIVE_KIND_SEALED_NOTE, DRIVE_KIND_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] }.toSet())
        return left
    }

    // Before, A read the two files as a race (« the side made first wins »): it took the stale sealed
    // file, kept aside its own old text, and deleted unopened the plain file that held B's text,
    // which then sat only in B's Corbeille
    @Test
    fun aDeviceAwayWhileANoteWentInAndOutKeepsItPlainAndNeverDeletesTheFileThatHoldsTheOthersText() = runBlocking<Unit> {
        bMovedItInAndOutAndWasCutBeforeItDeletedTheSealedFile(editedOnB = "édité sur B après la sortie $marker")
        a.synced()
        assertEquals("Travail", a.placeOf(uuid))
        assertEquals("édité sur B après la sortie $marker", a.textOf(uuid))
        assertTrue(drive.holds("édité sur B après la sortie"), "A deleted the file that holds B's text")
        b.synced()
        a.synced()
        assertEquals(listOf(DRIVE_KIND_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        for (device in devices) {
            assertEquals("Travail", device.placeOf(uuid))
            assertEquals("édité sur B après la sortie $marker", device.textOf(uuid))
        }
        nothingLeftToDelete()
    }

    // A then moves the note into Coffre itself: it finds the sealed file B left there and makes it the
    // note's file again, and deletes the plain one. Before, B (which still had that sealed file to
    // delete) read its plain file as deleted on Drive, sent the note to its Corbeille, and kept the
    // deletion waiting for ever: the old sealed file of the seeds 74 and 83
    @Test
    fun aNoteMovedBackInElsewhereOverTheSealedFileThisDeviceHadStillToDeleteComesBackHere() = runBlocking<Unit> {
        val left = bMovedItInAndOutAndWasCutBeforeItDeletedTheSealedFile(editedOnB = null)
        a.synced()
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        // The file B left is the note's again (the same text: settled alone), then the plain one goes
        repeat(2) { a.synced() }
        assertEquals(listOf(left), filesOf(uuid).map { it.id })
        b.synced()
        assertEquals("Coffre", b.placeOf(uuid), "B did not follow the note back in")
        b.synced()
        a.synced()
        nothingLeftToDelete()
        assertEquals(listOf(DRIVE_KIND_SEALED_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        for (device in devices) {
            assertEquals("Coffre", device.placeOf(uuid))
            assertEquals("texte de départ $marker", device.textOf(uuid))
        }
        assertEquals(emptyList(), a.conflicts() + b.conflicts())
        assertEquals(emptyList(), drive.holding("texte de départ"))
    }

    // B took the folder into Second and out again, and the pass that sent it out lost the answer of
    // its last request; A, away the whole time, takes the folder into Second itself; B then takes it
    // in again. A first reads B's plain folder as the winner of a race and comes out, its notes
    // written in clear with nothing of Drive's to compare them with; B's files then go, and the
    // folder is in Second on Drive. Before, A's folder waited for ever for notes its sync knew no
    // file of, which the plain pass could not send (their folder was no longer on Drive): they go
    // with the folder now, their text here kept as a change (the property test's seed 138, once a
    // folder's file was kept known)
    @Test
    fun aFolderTakenBackInElsewhereIsFollowedByADeviceThatHadJustComeOutOfIt() = runBlocking<Unit> {
        made(inFolder = true)
        assertEquals(PasteOutcome.Pasted, b.moveFolder("Second"))
        b.synced()
        val last = filesOf(other).single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_NOTE }.id
        assertEquals(PasteOutcome.Pasted, b.moveFolder("Travail"))
        b.syncCutAt(answerLost = true) { method, path -> method == "DELETE" && path.endsWith(last) }
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Second"))
        a.synced()
        assertEquals(PasteOutcome.Pasted, b.moveFolder("Second"))
        // As the property test settles: each device synced, what it shows as a conflict answered at
        // once (the same text sealed on both sides shows as one until the next pass settles it alone)
        repeat(4) {
            for (device in devices) {
                device.synced()
                for (conflict in device.conflicts()) device.sync.resolve(conflict, ConflictChoice.ThisDevice)
            }
        }
        assertEquals(listOf("Second/Dossier", "Second/Dossier", "Second/Dossier", "Second/Dossier"), devices.flatMap { listOf(it.placeOf(uuid), it.placeOf(other)) })
        for (device in devices) assertEquals("texte de départ $marker", device.textOf(uuid))
        for (one in listOf(uuid, other, folderUuid)) assertEquals(1, filesOf(one).size, "${filesOf(one).map { it.name }}")
        assertEquals(emptyList(), drive.holding(marker))
        nothingLeftToDelete()
    }

    // ---- A RACE ----

    // The note is sealed in Coffre on both. B edits it and moves it out to Travail; A moves it to
    // Second; A's pass comes first. Two files then, each made by a device that had not seen the
    // other's: the one Drive made first wins, A's. B, the loser, had sent its text to its own file
    // and reads as unchanged since its last sync: its text is kept as a change all the same, never
    // dropped for the winner's
    @Test
    fun theLoserOfARaceKeepsItsTextAsAChange() = runBlocking<Unit> {
        made(inCoffre = true)
        b.open("Coffre")
        b.type(b.noteIdOf(uuid), "édité sur B avant sa sortie $marker")
        assertEquals(PasteOutcome.Pasted, b.move(uuid, "Travail"))
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Second"))
        a.synced()
        repeat(2) { b.synced() }
        assertEquals("Second", b.placeOf(uuid), "the side Drive made first did not win on B")
        // Second is locked on B: its text waits there in clear, kept aside, and its plain file stays on Drive
        assertTrue(checkNotNull(b.database.sealedDao().noteByUuid(uuid)).waitsForSeal)
        assertTrue(drive.holds("édité sur B avant sa sortie"), "the loser's file went before its text was safe")
        b.open("Second")
        repeat(2) { for (device in devices) device.synced() }
        val texts = everyText()
        assertTrue("édité sur B avant sa sortie $marker" in texts && "texte de départ $marker" in texts, "a text is lost: $texts")
        for (conflict in b.conflicts()) b.sync.resolve(conflict, ConflictChoice.ThisDevice)
        repeat(2) { for (device in devices) device.synced() }
        assertEquals(listOf(DRIVE_KIND_SEALED_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        assertEquals(emptyList(), drive.holding("édité sur B") + drive.holding("texte de départ"))
        for (device in devices) {
            assertEquals("Second", device.placeOf(uuid))
            assertEquals("édité sur B avant sa sortie $marker", device.textOf(uuid))
        }
        nothingLeftToDelete()
    }

    // ---- IN, OUT AND IN AGAIN BEFORE ANY SYNC ----

    // K4 dropped the note's plain sync row at the move in (it holds its text) and nothing at the
    // move out brought its file back: the second move in then knew of no plain file, which stayed
    // on Drive in clear for ever, and B, whose own file was still there, never followed
    @Test
    fun aNoteMovedInOutAndInAgainBeforeAnySyncLeavesNothingInClearAndTheOtherDeviceFollows() = runBlocking<Unit> {
        made()
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Travail"))
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        a.synced()
        assertEquals(listOf(DRIVE_KIND_SEALED_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        assertEquals(emptyList(), drive.holding("texte de départ"))
        b.synced()
        assertEquals("Coffre", b.placeOf(uuid))
        nothingLeftToDelete()
    }

    // A folder the same way: its old Drive folder kept its name in clear for ever, and B, whose own
    // folder was still on Drive, held the folder's notes out of both passes for ever
    @Test
    fun aFolderMovedInOutAndInAgainBeforeAnySyncLeavesNothingInClearAndTheOtherDeviceFollows() = runBlocking<Unit> {
        made(inFolder = true)
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Coffre"))
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Travail"))
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Coffre"))
        repeat(2) { a.synced() }
        assertEquals(listOf(DRIVE_KIND_SEALED_FOLDER), filesOf(folderUuid).map { it.appProperties[DRIVE_KIND] })
        assertEquals(emptyList(), drive.holding(marker))
        repeat(2) { b.synced() }
        assertEquals("Coffre/Dossier", b.placeOf(uuid))
        assertEquals("Coffre/Dossier", b.placeOf(other))
        nothingLeftToDelete()
        for (device in devices) assertEquals("texte de départ $marker", device.textOf(uuid))
    }

    // The same dance on B while A moved the note in: B's note is plain again with no sync row. Before,
    // B sent it to Drive as a new plain note: the text of a note Drive held sealed, readable there
    @Test
    fun aNoteMovedInAndOutBeforeAnySyncWhileAnotherDeviceMovedItInIsNeverSentInClear() = runBlocking<Unit> {
        made()
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        a.synced()
        assertEquals(PasteOutcome.Pasted, b.move(uuid, "Coffre"))
        assertEquals(PasteOutcome.Pasted, b.move(uuid, "Travail"))
        b.edit(b.noteIdOf(uuid), "édité sur B $marker")
        // At its very first pass: before, the plain file went up there and was taken back at the next
        b.synced()
        assertEquals(emptyList(), drive.holding("édité sur B"), "B's text went to Drive in clear")
        b.synced()
        assertEquals(emptyList(), drive.holding("édité sur B"))
        assertEquals(listOf(DRIVE_KIND_SEALED_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        repeat(2) { for (device in devices) device.synced() }
        assertTrue("édité sur B $marker" in everyText(), "${everyText()}")
        assertEquals("Coffre", a.placeOf(uuid))
        assertEquals("Coffre", b.placeOf(uuid))
    }

    // ---- A MOVE OUT WHOSE OLD FILE CHANGED ELSEWHERE, CUT ----

    // A edits the sealed note and moves it out; B had sealed an edit into the old file. A's pass
    // writes B's text over the new plain file and records the conflict. Before, the text went first
    // and the conflict after: cut between the two with Drive's answer lost, the next pass read B's
    // text as an edit of an unchanged note and A's own edit was gone, from A and from Drive
    private fun aMoveOutMetByASealedEditCutAtTheOverwrite(answerLost: Boolean) = runBlocking<Unit> {
        made(inCoffre = true)
        b.open("Coffre")
        b.type(b.noteIdOf(uuid), "scellé sur B $marker")
        b.synced()
        a.type(a.noteIdOf(uuid), "édité sur A avant de sortir $marker")
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Travail"))
        a.syncCutAt(answerLost) { method, path -> method == "PATCH" && filesOf(uuid).any { it.appProperties[DRIVE_KIND] == DRIVE_KIND_NOTE && path.endsWith(it.id) } }
        repeat(2) { a.synced() }
        val texts = everyText()
        assertTrue("édité sur A avant de sortir $marker" in texts && "scellé sur B $marker" in texts, "a text is lost: $texts")
        assertEquals(1, a.conflicts().size, "the owner is not asked")
        a.sync.resolve(a.conflicts().single(), ConflictChoice.ThisDevice)
        repeat(2) { for (device in devices) device.synced() }
        assertEquals(listOf(DRIVE_KIND_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        for (device in devices) assertEquals("édité sur A avant de sortir $marker", device.textOf(uuid))
        nothingLeftToDelete()
    }

    @Test fun aMoveOutMetByASealedEditCutBeforeTheOtherTextGoesOverThePlainFileLosesNoText() = aMoveOutMetByASealedEditCutAtTheOverwrite(answerLost = false)
    @Test fun aMoveOutMetByASealedEditCutOnceTheOtherTextIsOverThePlainFileLosesNoText() = aMoveOutMetByASealedEditCutAtTheOverwrite(answerLost = true)

    // B's sealed edit reaches Drive between the listing of A's pass and the moment A deletes the sealed
    // file its note left: A reads the file's revision again just before the delete (one request,
    // Drive v3 has no If-Match), leaves it, and takes B's text in at its next pass
    @Test
    fun aSealedEditSentBetweenTheListingAndTheDeleteOfTheOldFileIsNeverDeletedUnopened() = runBlocking<Unit> {
        made(inCoffre = true)
        b.open("Coffre")
        b.type(b.noteIdOf(uuid), "scellé sur B pendant la passe de A $marker")
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Travail"))
        var inside = false
        drive.beforeAnswer = { method, _ ->
            // A's first write is its new plain file: its listing is behind it
            if (!inside && method == "POST") {
                inside = true
                b.synced()
            }
        }
        a.synced()
        drive.beforeAnswer = null
        assertTrue(inside)
        assertEquals(1, filesOf(uuid).count { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_NOTE }, "A deleted the file that holds B's edit unopened")
        repeat(2) { for (device in devices) device.synced() }
        val texts = everyText()
        assertTrue("scellé sur B pendant la passe de A $marker" in texts && "texte de départ $marker" in texts, "a text is lost: $texts")
    }

    // A title is the plain file's name: changed in clear on B, it leaves the file's revision as it
    // was, and only Drive's `version` says so (the review of K5). A's move in carries the version: the
    // old plain file is taken in before it goes, never deleted with B's title unopened
    @Test
    fun aTitleChangedInClearElsewhereBeforeAMoveInIsTakenInNotDeletedUnopened() = runBlocking<Unit> {
        made()
        b.database.noteDao().rename(b.noteIdOf(uuid), "Renommée sur B $marker", kotlin.time.Clock.System.now().toEpochMilliseconds())
        b.synced()
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        repeat(2) { a.synced() }
        assertEquals(emptyList(), drive.holding("Renommée sur B"))
        assertEquals("Renommée sur B $marker", a.texts(a.containerNamed("Coffre").id)[uuid]?.first)
        repeat(2) { for (device in devices) device.synced() }
        b.open("Coffre")
        assertEquals("Renommée sur B $marker", b.texts(b.containerNamed("Coffre").id)[uuid]?.first)
    }

    // ---- AN OLD PLAIN FOLDER THAT WAITS ----

    // A folder moved in while its mover is locked and one of its notes was edited in clear elsewhere:
    // that note's file waits for the unlock, and its folder with it. Before, the folder's other notes
    // waited too, in clear on Drive, although their sealed files were up. They go one by one now
    @Test
    fun anOldPlainFolderThatWaitsForOneNoteNoLongerKeepsItsOtherNotesInClearOnDrive() = runBlocking<Unit> {
        made(inFolder = true)
        b.edit(b.noteIdOf(uuid), "édité en clair sur B $marker")
        b.synced()
        assertEquals(PasteOutcome.Pasted, a.moveFolder("Coffre"))
        a.lock(a.containerNamed("Coffre").id)
        a.synced()
        assertEquals(emptyList(), drive.holding("texte de l'autre"), "the other note is still in clear on Drive")
        assertTrue(drive.holds("édité en clair sur B"), "A deleted B's edit unopened")
        // B meanwhile: the other note has crossed, its folder not yet; nothing is dropped
        b.synced()
        assertEquals("Travail/Dossier", b.placeOf(other))
        assertEquals("texte de l'autre $marker", b.textOf(other))
        a.open("Coffre")
        a.synced()
        assertEquals(emptyList(), drive.holding(marker))
        repeat(2) { for (device in devices) device.synced() }
        for (device in devices) {
            assertEquals("Coffre/Dossier", device.placeOf(other))
            assertEquals("Coffre/Dossier", device.placeOf(uuid))
            assertEquals("édité en clair sur B $marker", device.textOf(uuid))
            assertEquals("texte de l'autre $marker", device.textOf(other))
        }
        nothingLeftToDelete()
    }

    // ---- A CHANGED NOTE GOING INTO A LOCKED CONTAINER ----

    // B edited the note in clear and had not sent it when A's move in reached Drive; Coffre is locked
    // on B. The note goes to its place in Coffre in clear, kept aside (K5's waitsForSeal, the hand-
    // off's rule, the same column and the same readers): it shows nowhere, does not open, is not
    // sent, and the first unlock seals it
    @Test
    fun aChangedNoteTakenIntoALockedContainerShowsNowhereUntilTheUnlockAndIsNeverSentInClear() = runBlocking<Unit> {
        made()
        assertEquals(PasteOutcome.Pasted, a.move(uuid, "Coffre"))
        a.synced()
        val onB = b.noteIdOf(uuid)
        b.edit(onB, "édité sur B $marker")
        repeat(2) { b.synced() }
        val coffre = b.containerNamed("Coffre")
        val kept = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertTrue(kept.waitsForSeal && kept.sealedHead == null && kept.containerId == coffre.id, "$kept")
        assertEquals(emptyList(), b.repository.getNotesDirectlyInContainerFlow(coffre.id).first().map { it.uuid })
        assertEquals(emptyList(), b.repository.getNotesByUuidsFlow(listOf(uuid)).first().map { it.uuid })
        assertEquals(emptyList(), b.repository.getNotesTreeFlow().first().toString().let { tree -> listOf("édité sur B", "Note $marker").filter { it in tree } })
        b.session.openNote(onB)
        assertTrue(b.session.editorStateFlow.value.noteId != onB, "a note kept aside opened")
        assertEquals(emptyList(), drive.holding("édité sur B"))
        assertEquals(listOf(DRIVE_KIND_SEALED_NOTE), filesOf(uuid).map { it.appProperties[DRIVE_KIND] })
        b.open("Coffre")
        val sealed = checkNotNull(b.database.sealedDao().noteByUuid(uuid))
        assertTrue(!sealed.waitsForSeal && sealed.sealedHead != null && sealed.content.isEmpty() && sealed.title.isEmpty(), "$sealed")
        assertNull(b.dao.noteSyncRow(uuid), "its plain base stayed after the unlock")
        repeat(2) { for (device in devices) device.synced() }
        assertEquals(emptyList(), drive.holding("édité sur B") + drive.holding("texte de départ") + drive.holding("Note $marker"))
        for (device in devices) assertEquals("édité sur B $marker", device.textOf(uuid))
    }

    // ---- K4'S REFUSAL ----

    // A sealed note with a sealed conflict open is not moved out of its container, nor to another:
    // nothing moves, the conflict and both its texts stay
    @Test
    fun aSealedNoteWithAConflictOpenIsRefusedAtTheBorderAndNothingMoves() = runBlocking<Unit> {
        made(inCoffre = true)
        b.open("Coffre")
        b.type(b.noteIdOf(uuid), "scellé sur B $marker")
        b.synced()
        a.type(a.noteIdOf(uuid), "scellé sur A $marker")
        a.synced()
        val conflict = assertNotNull(a.database.sealedDao().sealedConflict(uuid))
        suspend fun asItIs() = checkNotNull(a.database.sealedDao().noteByUuid(uuid)).let { "${a.placeOf(uuid)} ${it.sha()} ${it.position} ${it.waitsForSeal}" }
        val before = asItIs()
        val rows = a.database.sealedDao().sealedSyncRowsOfKind("note")
        for (to in listOf("Travail", "Second")) {
            assertEquals(PasteOutcome.ConflictsFirst, a.move(uuid, to))
            assertEquals(before, asItIs())
            assertEquals(conflict.driveRevision to conflict.theirHead.toList(), a.database.sealedDao().sealedConflict(uuid)?.let { it.driveRevision to it.theirHead.toList() })
            assertEquals(rows, a.database.sealedDao().sealedSyncRowsOfKind("note"))
            assertEquals(emptyList(), a.database.sealedDao().deleteForGoodRows())
            assertNull(a.dao.noteSyncRow(uuid))
        }
        assertEquals(setOf("scellé sur A $marker", "scellé sur B $marker"), a.conflicts().single().let { setOf(it.thisDevice.text, it.drive.text) })
    }
}
