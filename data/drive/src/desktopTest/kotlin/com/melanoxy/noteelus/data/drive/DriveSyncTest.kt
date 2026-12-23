package com.melanoxy.noteelus.data.drive

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.room3.Room
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.DriveAccount
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.data.notes.demo.DEMO_NOTES
import com.melanoxy.noteelus.data.notes.demo.DEMO_WELCOME
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.MEDIA_STORAGE_ONLINE_ONLY
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

// Two devices, each with its own database, syncing through one fake Drive
class DriveSyncTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()
    private val directory = createTempDirectory().toFile()

    private fun device(database: NoteeDatabase? = null): SyncDevice {
        val device = if (database == null) SyncDevice(drive) else SyncDevice(drive, database)
        devices += device
        return device
    }

    private val a = device()
    private val b = device()

    @AfterTest
    fun close() {
        devices.forEach { it.close() }
        directory.deleteRecursively()
    }

    private fun FakeDrive.noteFile(title: String) = noteFiles().single { it.name == noteFileName(title) }

    // A note on A, synced to B: the start of most tests
    private suspend fun aSyncedNote(title: String = "Plan", content: String = "one\ntwo\nthree"): Pair<Long, Long> {
        val folder = a.folder("Work")
        val onA = a.note(folder, title, content)
        a.synced()
        b.synced()
        return onA to b.note(title).id
    }

    // ---- BOTH WAYS ----

    @Test
    fun aNoteMadeOnOneDeviceIsOnDriveAsAFileInItsFolderAndOnTheOther() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "Plan", "# Plan\n- [ ] start")
        a.synced()

        val root = assertNotNull(drive.root())
        assertEquals(DRIVE_ROOT_NAME, root.name)
        val work = drive.folderNamed("Work")
        assertEquals(listOf(root.id), work.parents)
        val plan = drive.noteFile("Plan")
        assertEquals(listOf(work.id), plan.parents)
        assertEquals("# Plan\n- [ ] start", plan.content)
        assertEquals(a.note("Plan").uuid, plan.appProperties[DRIVE_UUID])

        b.synced()
        assertEquals(listOf("Work"), b.folders().map { it.name })
        val onB = b.note("Plan")
        assertEquals("# Plan\n- [ ] start", onB.content)
        assertEquals(a.note("Plan").uuid, onB.uuid)
        assertEquals(b.folders().single().id, onB.folderId)
    }

    @Test
    fun anEditARenameAndAMoveGoAcrossBothWays() = runBlocking {
        val (onA, onB) = aSyncedNote()
        val home = a.folder("Home")

        a.edit(onA, "one\ntwo, edited on A\nthree")
        a.repository.renameNote(onA, "Plan B")
        a.repository.pasteNote(onA, home, isCut = true, copySuffix = "copy")
        a.synced()
        b.synced()
        val moved = b.note("Plan B")
        assertEquals("one\ntwo, edited on A\nthree", moved.content)
        assertEquals("Home", b.folders().single { it.id == moved.folderId }.name)
        assertEquals(listOf(drive.folderNamed("Home").id), drive.noteFile("Plan B").parents)

        b.edit(onB, "edited on B")
        b.repository.renameFolder(b.folders().single { it.name == "Home" }.id, "Maison")
        b.synced()
        a.synced()
        assertEquals("edited on B", a.note("Plan B").content)
        assertEquals(listOf("Work", "Maison"), a.folders().map { it.name })
        assertTrue(a.conflicts().isEmpty() && b.conflicts().isEmpty())
    }

    @Test
    fun theCorbeilleARestoreAndADeletionForGoodGoAcross() = runBlocking {
        val (onA, onB) = aSyncedNote()

        a.repository.deleteNote(onA)
        a.synced()
        assertTrue(drive.isTrashed(drive.noteFile("Plan")))
        b.synced()
        assertNotNull(b.note("Plan").deletedAt)

        b.repository.restoreNote(onB)
        b.synced()
        a.synced()
        assertNull(a.note("Plan").deletedAt)
        assertFalse(drive.isTrashed(drive.noteFile("Plan")))

        // Deleted for good on A while it was in the Corbeille on B: gone everywhere
        a.repository.deleteNote(onA)
        a.synced()
        b.synced()
        a.repository.deleteNoteForever(onA)
        a.synced()
        assertTrue(drive.noteFiles().isEmpty())
        b.synced()
        assertTrue(b.notes().isEmpty())
    }

    @Test
    fun aLiveNoteDeletedForGoodElsewhereOnlyGoesToTheCorbeilleHere() = runBlocking {
        val (onA, onB) = aSyncedNote()
        a.repository.deleteNote(onA)
        a.repository.deleteNoteForever(onA)
        a.synced()
        assertTrue(drive.noteFiles().isEmpty())

        b.synced()
        assertNotNull(b.note("Plan").deletedAt)
        b.synced()
        assertTrue(drive.noteFiles().isEmpty()) // not sent again from the Corbeille

        // Taken back from the Corbeille, it goes to Drive again
        b.repository.restoreNote(onB)
        b.synced()
        a.synced()
        assertEquals("one\ntwo\nthree", a.note("Plan").content)
        assertNull(a.note("Plan").deletedAt)
    }

    @Test
    fun aFolderDeletedThenEmptiedFromTheCorbeilleGoesEverywhere() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "One", "1")
        a.note(folder, "Two", "2")
        a.synced()
        b.synced()

        a.repository.deleteFolder(folder)
        a.synced()
        // Not in Drive's trash, which would take its notes with it: marked, and its notes trashed
        assertFalse(drive.isTrashed(drive.folderNamed("Work")))
        assertTrue(drive.noteFiles().all { it.explicitlyTrashed })
        b.synced()
        assertNotNull(b.folders().single().deletedAt)
        assertTrue(b.notes().all { it.deletedAt != null })

        a.repository.emptyTrash()
        a.synced()
        b.synced()
        assertTrue(b.notes().isEmpty())
        assertTrue(b.folders().isEmpty())
        assertTrue(drive.noteFiles().isEmpty())
    }

    @Test
    fun twoNotesWithTheSameTitleStayTwoNotes() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "Idea", "first")
        a.note(folder, "Idea", "second")
        a.synced()
        b.synced()
        assertEquals(2, drive.noteFiles().count { it.name == "Idea.md" })
        assertEquals(listOf("first", "second"), b.notes().map { it.content }.sorted())

        b.edit(b.notes().single { it.content == "second" }.id, "second, edited")
        b.synced()
        a.synced()
        assertEquals(listOf("first", "second, edited"), a.notes().map { it.content }.sorted())
    }

    @Test
    fun aTitleWithASlashAndAccentsIsTheFileNameAndComesBack() = runBlocking {
        val title = "Été / hiver : « ça » ?"
        val folder = a.folder("Dossier é/è")
        a.note(folder, title, "Noël")
        a.synced()
        assertEquals("$title.md", drive.noteFiles().single().name)
        b.synced()
        assertEquals(title, b.notes().single().title)
        assertEquals("Dossier é/è", b.folders().single().name)

        // The owner renames the file on Drive's site
        drive.renameByHand(drive.noteFiles().single(), "Hiver.md")
        a.synced()
        assertEquals("Hiver", a.notes().single().title)
    }

    @Test
    fun anEmptyNoteGoesAcrossEmpty() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "", "")
        a.synced()
        assertEquals(".md", drive.noteFiles().single().name)
        b.synced()
        val onB = b.notes().single()
        assertEquals("", onB.title)
        assertEquals("", onB.content)
    }

    @Test
    fun threeHundredNotesGoInOneSyncAndASecondSyncSendsNothing() = runBlocking {
        drive.maxPageSize = 100 // so the listing takes pages
        val folder = a.folder("Many")
        repeat(300) { a.note(folder, "Note $it", "text $it\n".repeat(it % 7)) }
        a.synced()
        assertEquals(300, drive.noteFiles().size)
        b.synced()
        assertEquals((0 until 300).map { "text $it\n".repeat(it % 7) }.sorted(), b.notes().map { it.content }.sorted())

        drive.requests.clear()
        a.synced()
        assertTrue(drive.requests.all { it.startsWith("GET") }, drive.requests.toString())
    }

    // ---- THE OPEN NOTE ----

    @Test
    fun aChangeDownloadedIntoTheOpenNoteIsOneStepOfAnnuler() = runBlocking {
        val (onA, onB) = aSyncedNote(content = "before")
        b.session.openNote(onB)

        a.edit(onA, "after, from A")
        a.synced()
        b.synced()
        assertEquals("after, from A", b.session.editorStateFlow.value.textFieldValue.text)
        assertEquals("after, from A", b.note("Plan").content)

        b.session.undo(b.session.editorStateFlow.value.bufferId)
        assertEquals("before", b.session.editorStateFlow.value.textFieldValue.text)
    }

    @Test
    fun keysTypedInTheOpenNoteAreNeverOverwrittenByADownload() = runBlocking {
        val (onA, onB) = aSyncedNote(content = "before")
        b.session.openNote(onB)
        val bufferId = b.session.editorStateFlow.value.bufferId
        // Typed, not saved yet: autosave waits a minute here
        b.session.edit(bufferId) { TextFieldValue("typed on B", TextRange(10)) }

        a.edit(onA, "from A")
        a.synced()
        b.synced()
        assertEquals("typed on B", b.session.editorStateFlow.value.textFieldValue.text)
        assertEquals("typed on B", b.note("Plan").content)
        assertEquals("from A", drive.noteFile("Plan").content)
        assertEquals(1, b.conflicts().size)
    }

    @Test
    fun aNoteTrashedOnDriveLeavesTheEditorWhenItIsOpen() = runBlocking {
        val folder = a.folder("Work")
        val first = a.note(folder, "First", "1")
        a.note(folder, "Second", "2")
        a.synced()
        b.synced()
        b.session.openNote(b.note("First").id)

        a.repository.deleteNote(first)
        a.synced()
        b.synced()
        assertNotNull(b.note("First").deletedAt)
        assertEquals(b.note("Second").id, b.session.editorStateFlow.value.noteId)
    }

    // ---- CONFLICTS ----

    // Both devices edit before a sync; A syncs first
    private suspend fun aConflictOnB(textOnA: String = "one\nA\nthree", textOnB: String = "one\nB\nthree"): Pair<Long, Long> {
        val (onA, onB) = aSyncedNote()
        a.edit(onA, textOnA)
        Thread.sleep(5)
        b.edit(onB, textOnB)
        a.synced()
        b.synced()
        return onA to onB
    }

    @Test
    fun bothSidesEditedIsAConflictThatWritesNothingOnEitherSide() = runBlocking {
        aConflictOnB()
        assertEquals("one\nB\nthree", b.note("Plan").content)
        assertEquals("one\nA\nthree", drive.noteFile("Plan").content)

        val conflict = b.conflicts().single()
        assertEquals("one\nB\nthree", conflict.thisDevice.text)
        assertEquals("one\nA\nthree", conflict.drive.text)
        assertEquals(b.note("Plan").id, conflict.noteId)
        assertNotNull(conflict.drive.changedAt)

        // The note stays out of the sync, both sides as they are
        b.edit(b.note("Plan").id, "one\nB again\nthree")
        b.synced()
        a.synced()
        assertEquals("one\nA\nthree", drive.noteFile("Plan").content)
        assertEquals("one\nA\nthree", a.note("Plan").content)
    }

    // The owner's rule, whatever changed: a rename on one side and an edit on the other too
    @Test
    fun aRenameHereAndAnEditThereIsAConflictToo() = runBlocking {
        val (onA, onB) = aSyncedNote()
        a.repository.renameNote(onA, "Renamed on A")
        b.edit(onB, "edited on B")
        a.synced()
        b.synced()
        assertEquals("Plan", b.notes().single().title)
        assertEquals("edited on B", b.notes().single().content)
        assertEquals("Renamed on A.md", drive.noteFiles().single().name)
        assertEquals("one\ntwo\nthree", drive.noteFiles().single().content)
        val conflict = b.conflicts().single()
        assertEquals("Renamed on A", conflict.drive.title)
        assertEquals("Plan", conflict.thisDevice.title)
    }

    @Test
    fun aConflictIsKeptAcrossARestart() = runBlocking {
        val path = File(directory, "b.db").path
        val c = device(Room.databaseBuilder<NoteeDatabase>(name = path).buildNoteeDatabase())
        val (onA, _) = aSyncedNote()
        c.synced()
        a.edit(onA, "from A")
        c.edit(c.note("Plan").id, "from C")
        a.synced()
        c.synced()
        assertEquals(1, c.conflicts().size)
        c.close()
        devices.remove(c)

        val restarted = device(Room.databaseBuilder<NoteeDatabase>(name = path).buildNoteeDatabase())
        val conflict = restarted.conflicts().single()
        assertEquals("from C", conflict.thisDevice.text)
        assertEquals("from A", conflict.drive.text)
        restarted.synced()
        assertEquals("from C", restarted.note("Plan").content)
        assertEquals("from A", drive.noteFile("Plan").content)
    }

    @Test
    fun keepingThisDevicesSendsItWhole() = runBlocking {
        aConflictOnB()
        b.sync.resolve(b.conflicts().single(), ConflictChoice.ThisDevice)
        assertTrue(b.conflicts().isEmpty())
        assertEquals("one\nB\nthree", drive.noteFile("Plan").content)
        a.synced()
        assertEquals("one\nB\nthree", a.note("Plan").content)
    }

    @Test
    fun keepingTheMostRecentKeepsTheSideEditedLast() = runBlocking {
        // B edited after A, so B's is the most recent
        aConflictOnB()
        b.sync.resolve(b.conflicts().single(), ConflictChoice.MostRecent)
        assertEquals("one\nB\nthree", drive.noteFile("Plan").content)
        assertEquals("one\nB\nthree", b.note("Plan").content)
    }

    @Test
    fun keepingTheMostRecentTakesDrivesWhenItIsLater() = runBlocking {
        val (onA, onB) = aSyncedNote()
        b.edit(onB, "older, on B")
        Thread.sleep(5)
        a.edit(onA, "newer, on A")
        a.synced()
        b.synced()
        b.session.openNote(onB)

        b.sync.resolve(b.conflicts().single(), ConflictChoice.MostRecent)
        assertTrue(b.conflicts().isEmpty())
        assertEquals("newer, on A", b.note("Plan").content)
        assertEquals("newer, on A", b.session.editorStateFlow.value.textFieldValue.text)
        assertEquals("newer, on A", drive.noteFile("Plan").content)
    }

    @Test
    fun mergingByHandWritesBothPartsBetweenMarkersAndSyncsOnceTheyAreGone() = runBlocking {
        val (_, onB) = aConflictOnB()
        b.session.openNote(onB)
        b.sync.resolve(b.conflicts().single(), ConflictChoice.MergeByHand)

        val merged = "one\n$MARKER_THIS_DEVICE\nB\n$MARKER_BETWEEN\nA\n$MARKER_DRIVE\nthree"
        assertEquals(merged, b.session.editorStateFlow.value.textFieldValue.text)
        assertEquals(merged, b.note("Plan").content)
        assertTrue(b.conflicts().single().mergingByHand)
        // Nothing goes while a marker is left
        b.synced()
        assertEquals("one\nA\nthree", drive.noteFile("Plan").content)

        // One step of Annuler takes it back, and Rétablir brings it again
        val bufferId = b.session.editorStateFlow.value.bufferId
        b.session.undo(bufferId)
        assertEquals("one\nB\nthree", b.session.editorStateFlow.value.textFieldValue.text)
        b.session.redo(bufferId)

        b.session.edit(bufferId) { TextFieldValue("one\nA and B\nthree") }
        b.synced()
        assertTrue(b.conflicts().isEmpty())
        assertEquals("one\nA and B\nthree", drive.noteFile("Plan").content)
        a.synced()
        assertEquals("one\nA and B\nthree", a.note("Plan").content)
    }

    @Test
    fun aDriveEditMadeDuringAMergeByHandIsANewConflict() = runBlocking {
        val (onA, onB) = aConflictOnB()
        b.sync.resolve(b.conflicts().single(), ConflictChoice.MergeByHand)
        a.edit(onA, "A once more")
        a.synced()
        b.edit(onB, "settled on B")
        b.synced()
        val conflict = b.conflicts().single()
        assertFalse(conflict.mergingByHand)
        assertEquals("A once more", conflict.drive.text)
        assertEquals("A once more", drive.noteFile("Plan").content)
    }

    @Test
    fun aNoteTrashedOnOneSideAndEditedOnTheOtherIsAConflictNotADeletion() = runBlocking {
        val (onA, onB) = aSyncedNote()
        a.repository.deleteNote(onA)
        b.edit(onB, "edited on B")
        a.synced()
        b.synced()
        assertNull(b.note("Plan").deletedAt)
        assertEquals("edited on B", b.note("Plan").content)
        val conflict = b.conflicts().single()
        assertTrue(conflict.drive.inCorbeille)
        assertFalse(conflict.thisDevice.inCorbeille)

        b.sync.resolve(conflict, ConflictChoice.ThisDevice)
        a.synced()
        assertNull(a.note("Plan").deletedAt)
        assertEquals("edited on B", a.note("Plan").content)
    }

    @Test
    fun anEditHereAgainstADeletionForGoodThereKeepsTheNote() = runBlocking {
        val (onA, onB) = aSyncedNote()
        a.repository.deleteNote(onA)
        a.repository.deleteNoteForever(onA)
        b.edit(onB, "edited on B")
        a.synced()
        assertTrue(drive.noteFiles().isEmpty())
        b.synced()
        assertEquals("edited on B", b.note("Plan").content)
        val conflict = b.conflicts().single()
        assertTrue(conflict.driveDeletedForGood)

        b.sync.resolve(conflict, ConflictChoice.ThisDevice)
        assertEquals("edited on B", drive.noteFiles().single().content)
        a.synced()
        assertEquals("edited on B", a.note("Plan").content)
    }

    @Test
    fun anEditOnDriveAgainstADeletionForGoodHereBringsTheNoteBack() = runBlocking {
        val (onA, onB) = aSyncedNote()
        b.repository.deleteNote(onB)
        b.repository.deleteNoteForever(onB)
        a.edit(onA, "edited on A")
        a.synced()
        b.synced()
        assertEquals("edited on A", b.note("Plan").content)
        assertEquals(1, drive.noteFiles().size)
    }

    // ---- THE NETWORK AND THE SIGN-IN ----

    @Test
    fun offlineIsNotAnErrorAndTheNextSyncSendsWhatWaited() = runBlocking {
        val (onA, _) = aSyncedNote()
        a.edit(onA, "written offline")
        drive.offline = true
        assertEquals(DriveSyncState.Offline, a.syncNow())
        assertEquals("written offline", a.note("Plan").content)

        drive.offline = false
        a.synced()
        b.synced()
        assertEquals("written offline", b.note("Plan").content)
    }

    // Every place a first sync and a sync of edits can be cut, the answer lost or not: the next
    // sync finishes the work, with no note twice and none lost
    @Test
    fun aSyncCutAnywhereIsFinishedByTheNext() = runBlocking {
        for (loseAnswers in listOf(false, true)) {
            for (cut in 0 until 40) {
                val drive = FakeDrive()
                SyncDevice(drive).use { a ->
                    SyncDevice(drive).use { b ->
                        val work = a.folder("Work")
                        val notes = (1..4).map { a.note(work, "Note $it", "text $it") }
                        a.repository.deleteNote(notes[3])
                        drive.requestsBeforeCut = cut
                        drive.loseAnswers = loseAnswers
                        a.syncNow()
                        drive.offline = false
                        drive.requestsBeforeCut = null
                        a.synced()
                        b.synced()

                        a.edit(notes[0], "edited")
                        a.repository.renameNote(notes[1], "Renamed")
                        a.repository.deleteNote(notes[2])
                        a.repository.restoreNote(notes[3])
                        drive.requestsBeforeCut = cut
                        a.syncNow()
                        drive.offline = false
                        drive.requestsBeforeCut = null
                        a.synced()
                        b.synced()

                        val context = "cut $cut, answers lost $loseAnswers"
                        assertEquals(4, drive.noteFiles().size, context)
                        assertEquals(1, drive.files.values.count { it.name == "Work" }, context)
                        assertEquals(
                            listOf("Note 1" to "edited", "Note 4" to "text 4", "Renamed" to "text 2"),
                            b.liveNotes().map { it.title to it.content }.sortedBy { it.first },
                            context,
                        )
                        assertEquals(listOf("Note 3"), b.notes().filter { it.deletedAt != null }.map { it.title }, context)
                        assertTrue(a.conflicts().isEmpty() && b.conflicts().isEmpty(), context)
                    }
                }
            }
        }
    }

    @Test
    fun a401GetsOneFreshTokenAndTheSyncGoesOn() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "Plan", "text")
        drive.validTokens.clear()
        drive.validTokens += "token-2"
        a.auth.freshToken = "token-2"
        a.synced()
        assertEquals(1, a.auth.refreshes)
        assertEquals(1, drive.noteFiles().size)
    }

    @Test
    fun aFreshTokenRefusedTooMeansReconnect() = runBlocking {
        drive.validTokens.clear()
        assertEquals(DriveSyncState.Error(DriveSyncError.MustReconnect), a.syncNow())
        assertEquals(1, a.auth.refreshes)
    }

    @Test
    fun anAccountThatMustReconnectSyncsNothingUntilItIsBack() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "Plan", "text")
        a.auth.accountState.value = DriveAccount.MustReconnect("owner@example.com")
        assertEquals(DriveSyncState.Error(DriveSyncError.MustReconnect), a.syncNow())
        assertTrue(drive.requests.isEmpty())

        a.auth.accountState.value = DriveAccount.SignedOut
        assertEquals(DriveSyncState.Off, a.syncNow())

        a.auth.signIn()
        a.synced()
        assertEquals(1, drive.noteFiles().size)
    }

    @Test
    fun aNoteelusFolderDeletedOnDriveStartsOverWithoutDeletingANote() = runBlocking {
        aSyncedNote()
        drive.deleteForGoodByHand(drive.root()!!)
        a.synced()
        assertEquals(listOf("Plan"), a.liveNotes().map { it.title })
        assertEquals(1, drive.noteFiles().size)
        b.synced()
        assertEquals(listOf("Plan"), b.liveNotes().map { it.title })
        assertEquals(1, drive.noteFiles().size)
        assertTrue(b.conflicts().isEmpty())
    }

    // ---- WHEN IT RUNS ----

    private suspend fun waitFor(what: String, condition: suspend () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < until) { "never: $what" }
            delay(20)
        }
    }

    @Test
    fun startSyncsAtOnceThenAShortWhileAfterAnEditAndAtEachSignIn() = runBlocking {
        val c = SyncDevice(drive, afterAnEdit = 200.milliseconds).also { devices += it }
        val folder = c.folder("Work")
        val note = c.note(folder, "Plan", "first")
        c.sync.start()
        waitFor("the first sync") { drive.noteFiles().singleOrNull()?.content == "first" }

        c.edit(note, "edited")
        waitFor("the sync after the edit") { drive.noteFiles().single().content == "edited" }

        c.auth.signOut()
        waitFor("off") { c.sync.state.value == DriveSyncState.Off }
        c.edit(note, "while signed out")
        delay(500)
        assertEquals("edited", drive.noteFiles().single().content)
        c.auth.signIn()
        waitFor("the sync at sign-in") { drive.noteFiles().single().content == "while signed out" }
    }

    @Test
    fun flushSendsAnEditAtOnceWithoutWaitingForTheDebounceAndSkipsWhenNothingChanged() = runBlocking {
        val c = SyncDevice(drive, afterAnEdit = 60_000.milliseconds, filesAfterNotes = true).also { devices += it }
        val folder = c.folder("Work")
        val note = c.note(folder, "Plan", "first")
        c.sync.start()
        waitFor("the first sync") { c.sync.state.value is DriveSyncState.Synced }
        c.sync.flush()

        // Nothing changed since the last sync: flush does not call Drive
        val requestsBefore = drive.requests.size
        c.sync.flush()
        assertEquals(requestsBefore, drive.requests.size)

        // Typed in the open note, before the autosave and the 60 s debounce: flush saves and sends it
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        c.session.openNote(note)
        val bufferId = c.session.editorStateFlow.value.bufferId
        c.file(picture, byteArrayOf(1, 2, 3))
        c.session.edit(bufferId) { TextFieldValue("edited\n![p]($picture)", TextRange(21)) }
        c.sync.flush()
        assertEquals("edited\n![p]($picture)", drive.noteFiles().single().content)
        assertEquals(1, drive.attachmentFiles().size)

        // Already flushed: a second flush makes no Drive call
        val requestsAfter = drive.requests.size
        c.sync.flush()
        assertEquals(requestsAfter, drive.requests.size)
    }

    @Test
    fun aDriveThatIsNotSetUpIsOffAndCallsNothing() = runBlocking {
        val auth = UnavailableDriveAuth()
        val requests = mutableListOf<String>()
        val engine = io.ktor.client.engine.mock.MockEngine { requests += it.url.toString(); error("no call") }
        val sync = DriveSyncService(auth, DriveClient(driveHttpClient(engine), auth), a.dao, a.session, kotlinx.coroutines.GlobalScope)
        sync.syncNow()
        assertIs<DriveSyncState.Off>(sync.state.value)
        assertTrue(requests.isEmpty())
    }

    // ---- FOUND BY THE REVIEW ----

    // Drive's site trashes a folder with what it holds: the old notes are still listed, and they
    // must not keep the notes out of the new « Noteelus » folder
    @Test
    fun aNoteelusFolderTrashedOnDriveStartsOverAndEveryNoteGoesToTheNewOne() = runBlocking {
        val (onA, _) = aSyncedNote()
        val old = drive.root()!!
        old.explicitlyTrashed = true
        a.synced()
        val root = assertNotNull(drive.root())
        assertTrue(root.id != old.id)
        val live = drive.noteFiles().filter { !drive.isTrashed(it) }
        assertEquals(1, live.size)
        assertEquals(root.id, drive.files.getValue(live.single().parents.single()).parents.single())

        b.synced()
        assertEquals(listOf("Plan"), b.liveNotes().map { it.title })
        a.edit(onA, "after the new folder")
        a.synced()
        b.synced()
        assertEquals("after the new folder", b.note("Plan").content)
        assertTrue(a.conflicts().isEmpty() && b.conflicts().isEmpty())
    }

    // Signing in to another Google account: its Drive has none of the files sync knew, and that must
    // not read as notes deleted on Drive. Every note stays and goes to the new account's folder
    @Test
    fun anotherGoogleAccountKeepsEveryNoteAndGetsThemAll() = runBlocking {
        aSyncedNote()
        val other = FakeDrive(idPrefix = "other")
        SyncDevice(other).use { c -> c.note(c.folder("Home"), "Elsewhere", "from the other account"); c.synced() }
        val switched = SyncDevice(other, a.database)
        switched.synced()

        assertEquals(listOf("Elsewhere", "Plan"), switched.liveNotes().map { it.title }.sorted())
        assertEquals("one\ntwo\nthree", other.noteFile("Plan").content)
        assertEquals(1, drive.noteFiles().size)
        assertTrue(switched.conflicts().isEmpty())
    }

    @Test
    fun aNoteMovedOutOfTheNoteelusFoldersByHandIsLeftAloneOnBothSides() = runBlocking {
        val (onA, _) = aSyncedNote()
        val file = drive.noteFile("Plan")
        file.parents.clear()
        file.parents += "my-drive"
        a.edit(onA, "edited on A")
        a.synced()
        b.synced()
        assertEquals(1, drive.noteFiles().size)
        assertEquals("one\ntwo\nthree", file.content)
        assertEquals("edited on A", a.note("Plan").content)
        assertNull(b.note("Plan").deletedAt)
        assertEquals("one\ntwo\nthree", b.note("Plan").content)
    }

    // A conflict outlives the « Noteelus » folder: Drive's text is in the conflict, not in a file
    @Test
    fun keepingDrivesSideAfterTheNoteelusFolderWentKeepsItsText() = runBlocking {
        val (onA, onB) = aSyncedNote()
        b.edit(onB, "older, on B")
        Thread.sleep(5)
        a.edit(onA, "newer, on A")
        a.synced()
        b.synced()
        drive.deleteForGoodByHand(drive.root()!!)
        b.synced()
        val conflict = b.conflicts().single()
        assertFalse(conflict.driveDeletedForGood)

        b.sync.resolve(conflict, ConflictChoice.MostRecent)
        assertTrue(b.conflicts().isEmpty())
        assertEquals("newer, on A", b.note("Plan").content)
        assertNull(b.note("Plan").deletedAt)
        assertEquals(listOf("newer, on A"), drive.noteFiles().map { it.content })
    }

    // Keys typed while a sync waits on Drive, after it read the notes: a download never takes them
    @Test
    fun keysTypedWhileASyncWaitsOnDriveWinOverADownload() = runBlocking {
        val (onA, onB) = aSyncedNote(content = "before")
        a.edit(onA, "from A")
        a.synced()
        b.session.openNote(onB)
        val bufferId = b.session.editorStateFlow.value.bufferId
        typeOnceDuringTheDownload(b, drive.noteFile("Plan").id, bufferId, "typed during the sync")

        b.syncNow()
        assertEquals("typed during the sync", b.session.editorStateFlow.value.textFieldValue.text)
        assertEquals("typed during the sync", b.note("Plan").content)
        b.synced()
        assertEquals("typed during the sync", b.note("Plan").content)
        assertEquals("from A", drive.noteFile("Plan").content)
        assertEquals(1, b.conflicts().size)
    }

    @Test
    fun keysTypedWhileASyncWaitsOnDriveKeepTheOpenNoteOutOfTheCorbeille() = runBlocking {
        val (onA, onB) = aSyncedNote(content = "before")
        a.repository.deleteNote(onA)
        a.synced()
        b.session.openNote(onB)
        val bufferId = b.session.editorStateFlow.value.bufferId
        var typed = false
        drive.beforeAnswer = { method, path ->
            // The listing: the notes are read right after it
            if (!typed && method == "GET" && (path.endsWith("/files") || path.endsWith("/changes"))) {
                typed = true
                b.session.edit(bufferId) { TextFieldValue("typed during the sync", TextRange(21)) }
            }
        }

        b.syncNow()
        assertEquals(onB, b.session.editorStateFlow.value.noteId)
        assertEquals("typed during the sync", b.session.editorStateFlow.value.textFieldValue.text)
        assertNull(b.note("Plan").deletedAt)
    }

    private fun typeOnceDuringTheDownload(device: SyncDevice, fileId: String, bufferId: Long, text: String) {
        var typed = false
        drive.beforeAnswer = { method, path ->
            if (!typed && method == "GET" && path.endsWith("/files/$fileId")) {
                typed = true
                device.session.edit(bufferId) { TextFieldValue(text, TextRange(text.length)) }
            }
        }
    }

    // A folder emptied from the Corbeille on A, a note of it edited on B: the note stays on B
    @Test
    fun aNoteEditedInAFolderDeletedForGoodElsewhereStays() = runBlocking {
        val folder = a.folder("Work")
        a.note(folder, "Kept", "1")
        a.note(folder, "Other", "2")
        a.synced()
        b.synced()
        a.repository.deleteFolder(folder)
        a.repository.emptyTrash()
        a.synced()

        b.edit(b.note("Kept").id, "edited on B")
        b.synced()
        assertEquals("edited on B", b.note("Kept").content)
        assertTrue(b.conflicts().single().driveDeletedForGood)
        assertEquals(1, b.folders().size)
    }

    @Test
    fun syncWritesNothingIntoANoteThatChangedSinceItWasRead() = runBlocking {
        val folder = a.folder("Work")
        val id = a.note(folder, "Plan", "read")
        val read = a.note("Plan")
        a.edit(id, "edited since")
        assertEquals(
            0,
            a.dao.updateNoteIfUnchanged(id, "Plan", "from Drive", read.folderId, null, null, 1, read.title, read.content, read.folderId, null, null),
        )
        assertEquals("edited since", a.note("Plan").content)
    }

    // Another device writes the file between this sync's listing and its write
    private fun anotherDeviceWritesRightAfterTheListing(file: FakeDrive.File, text: String) {
        var listed = false
        var written = false
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path.endsWith("/files") || path.endsWith("/changes"))) {
                listed = true
            } else if (listed && !written) {
                written = true
                file.content = text
                file.revision++
            }
        }
    }

    @Test
    fun aTextSentByAnotherDeviceDuringTheSyncIsNotOverwritten() = runBlocking {
        val (_, onB) = aSyncedNote()
        b.edit(onB, "from B")
        val file = drive.noteFile("Plan")
        anotherDeviceWritesRightAfterTheListing(file, "from elsewhere")
        b.synced()
        assertEquals("from elsewhere", file.content)
        drive.beforeAnswer = null
        b.synced()
        assertEquals("from elsewhere", file.content)
        assertEquals("from B", b.note("Plan").content)
        assertEquals("from elsewhere", b.conflicts().single().drive.text)
    }

    @Test
    fun aNoteEditedByAnotherDeviceDuringTheSyncIsNotDeletedOnDrive() = runBlocking {
        val (_, onB) = aSyncedNote()
        b.repository.deleteNote(onB)
        b.repository.deleteNoteForever(onB)
        val file = drive.noteFile("Plan")
        anotherDeviceWritesRightAfterTheListing(file, "from elsewhere")
        b.synced()
        assertEquals("from elsewhere", drive.noteFile("Plan").content)
        drive.beforeAnswer = null
        b.synced()
        assertEquals("from elsewhere", b.note("Plan").content)
    }

    @Test
    fun resolveAllSettlesMultipleConflictsAndSyncsOnce() = runBlocking {
        val folder = a.folder("Work")
        val a1 = a.note(folder, "One", "start")
        val a2 = a.note(folder, "Two", "start")
        a.synced()
        b.synced()

        val b1 = b.note("One").id
        val b2 = b.note("Two").id
        a.edit(a1, "one from A")
        a.edit(a2, "two from A")
        b.edit(b1, "one from B")
        b.edit(b2, "two from B")
        a.synced()
        var listingsForOneSync = 0
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path.endsWith("/files") || path.endsWith("/changes"))) listingsForOneSync++
        }
        b.synced()
        assertEquals(2, b.conflicts().size)

        var listingsForResolveAll = 0
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path.endsWith("/files") || path.endsWith("/changes"))) listingsForResolveAll++
        }
        b.sync.resolveAll(b.conflicts(), ConflictChoice.ThisDevice)
        drive.beforeAnswer = null

        assertTrue(b.conflicts().isEmpty())
        assertEquals(listingsForOneSync, listingsForResolveAll, "resolveAll should trigger a single sync")
        assertEquals("one from B", drive.noteFile("One").content)
        assertEquals("two from B", drive.noteFile("Two").content)
        a.synced()
        assertEquals("one from B", a.note("One").content)
        assertEquals("two from B", a.note("Two").content)
    }

    @Test
    fun quotaIsReadAtSyncAndClearedAtSignOut() = runBlocking {
        val c = SyncDevice(drive, filesAfterNotes = true).also { devices += it }
        assertNull(c.sync.quota.value)

        drive.quotaUsageBytes = 5_000_000_000L
        drive.quotaLimitBytes = 15_000_000_000L
        val folder = c.folder("Work")
        val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        c.file(picture, ByteArray(1_000))
        val content = "hello\n![p]($picture)"
        c.note(folder, "Plan", content)
        c.synced()
        c.sync.flush()

        val expectedDriveBytes = drive.files.values
            .filter { !it.isFolder }
            .sumOf { it.reportedSize ?: it.bytes?.size?.toLong() ?: it.content.encodeToByteArray().size.toLong() }
        val quota = assertNotNull(c.sync.quota.value)
        assertEquals(5_000_000_000L, quota.usageBytes)
        assertEquals(15_000_000_000L, quota.limitBytes)
        assertEquals(expectedDriveBytes, quota.noteelusBytes)
        assertTrue(quota.noteelusBytes >= content.encodeToByteArray().size.toLong() + 1_000L)

        c.auth.signOut()
        c.syncNow()
        assertNull(c.sync.quota.value)
    }

    @Test
    fun quotaNoteelusBytesIsIdenticalAcrossDevicesRegardlessOfLocalStorageAndLockState() = runBlocking<Unit> {
        val devA = SyncDevice(drive, filesAfterNotes = true).also { devices += it }
        val devB = SyncDevice(drive, filesAfterNotes = true).also { devices += it }

        fun totalDriveFileBytes(): Long = drive.files.values
            .filter { !it.isFolder }
            .sumOf { it.reportedSize ?: it.bytes?.size?.toLong() ?: it.content.encodeToByteArray().size.toLong() }

        drive.quotaUsageBytes = 31L * 1024L * 1024L * 1024L
        drive.quotaLimitBytes = 20L * 1024L * 1024L * 1024L * 1024L

        val work = devA.folder("Work")
        val onlinePic = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        devA.file(onlinePic, ByteArray(50_000) { 1 })
        devA.database.noteDao().insertLast(
            NoteEntity(
                folderId = work,
                title = "Online media",
                content = "cloud\n![p]($onlinePic)",
                mediaStorage = MEDIA_STORAGE_ONLINE_ONLY,
            )
        )

        val box = devA.container("Coffre")
        val sealedPic = "0f8c3a52-7b1e-4c55-9d3e-2a6b7c8d9e01.jpg"
        devA.file(sealedPic, ByteArray(40_000) { 2 })
        File(checkNotNull(devA.dataFolder), sealedPic).writeBytes(ByteArray(40_000) { 2 })
        devA.noteIn(box, "Secret", "![s]($sealedPic)")
        devA.encrypt(box)
        val boxUuid = checkNotNull(devA.database.sealedDao().container(box)).uuid
        devA.vaultHere().filesDone(boxUuid)

        devA.syncedWithFiles()
        // Device B pulls with online-only media not stored locally and with the encrypted container locked.
        devB.syncedWithFiles()
        assertNull(devB.fileOrNull(onlinePic))
        assertTrue(devB.database.sealedDao().encryptedContainers().single().isEncrypted)
        assertTrue(boxUuid !in devB.vaultHere().state.value.open)

        val expectedInitial = totalDriveFileBytes()
        val quotaA1 = assertNotNull(devA.sync.quota.value)
        val quotaB1 = assertNotNull(devB.sync.quota.value)
        assertEquals(expectedInitial, quotaA1.noteelusBytes)
        assertEquals(quotaA1.noteelusBytes, quotaB1.noteelusBytes)

        // Device A uploads another large attachment; Device B syncs within the 30-minute throttle
        // and must immediately update its Drive-backed noteelusBytes to match Device A.
        val secondPic = "71111111-1111-4111-8111-111111111111.png"
        devA.file(secondPic, ByteArray(25_000) { 3 })
        devA.note(work, "Second", "![p2]($secondPic)")
        devA.syncedWithFiles()
        devB.syncedWithFiles()

        val expectedAfterAdd = totalDriveFileBytes()
        assertEquals(expectedAfterAdd, assertNotNull(devA.sync.quota.value).noteelusBytes)
        assertEquals(expectedAfterAdd, assertNotNull(devB.sync.quota.value).noteelusBytes)

        // Deleting the plain note and emptying local trash moves its attachment into Drive's Trash,
        // which still consumes Drive quota. A freshly signed-in Device C must agree with Device A.
        val secondNoteId = devA.note("Second").id
        devA.repository.deleteNote(secondNoteId)
        devA.repository.emptyTrash()
        devA.syncedWithFiles()

        val devC = SyncDevice(drive, filesAfterNotes = true).also { devices += it }
        devC.syncedWithFiles()

        val expectedAfterTrash = totalDriveFileBytes()
        assertEquals(expectedAfterTrash, assertNotNull(devA.sync.quota.value).noteelusBytes)
        assertEquals(expectedAfterTrash, assertNotNull(devC.sync.quota.value).noteelusBytes)
    }

    @Test
    fun freshInstallDemoNotesPullDrivesVersionsWithoutConflicts() = runBlocking {
        // Device A seeded demo notes earlier, customized Bienvenue, and deleted one demo note
        assertTrue(DemoContent.createOnFirstLaunch(true, a.repository, a.storage))
        val welcomeOnA = a.note(DEMO_WELCOME.title).id
        a.edit(welcomeOnA, "# Bienvenue\n\nPersonnalisée sur A")
        val deletedDemo = DEMO_NOTES.first { it.uuid != DEMO_WELCOME.uuid }
        val deletedOnA = a.note(deletedDemo.title).id
        a.repository.deleteNote(deletedOnA)
        a.repository.emptyTrash()
        a.synced()

        // Device B is a brand-new install with first-launch demo notes + open Bienvenue connecting later
        assertTrue(DemoContent.createOnFirstLaunch(true, b.repository, b.storage))
        b.synced()

        assertTrue(b.conflicts().isEmpty(), "untouched first-launch demo notes must never conflict with Drive")
        assertEquals("# Bienvenue\n\nPersonnalisée sur A", b.note(DEMO_WELCOME.title).content)
        assertEquals("# Bienvenue\n\nPersonnalisée sur A", b.session.editorStateFlow.value.textFieldValue.text)
        assertNull(b.noteOrNull(deletedDemo.uuid), "demo note deleted on Drive must be pruned on fresh install")
        assertNull(drive.noteFiles().firstOrNull { it.appProperties[DRIVE_UUID] == deletedDemo.uuid })
    }

    @Test
    fun freshInstallDemoNotesPruneWhenDriveHasPersonalNotesAndNoDemoNotes() = runBlocking {
        val folder = a.folder("Personnel")
        a.note(folder, "Ma note", "contenu privé")
        a.synced()

        assertTrue(DemoContent.createOnFirstLaunch(true, b.repository, b.storage))
        b.synced()

        assertTrue(b.conflicts().isEmpty())
        assertEquals(listOf("Ma note"), b.notes().map { it.title })
        assertEquals(listOf("Personnel"), b.folders().map { it.name })
        assertTrue(b.containers().isEmpty(), "empty Exemples demo container must be pruned when Drive has other notes")
        assertEquals(listOf("Ma note"), drive.noteFiles().map { noteTitleOf(it.name) })
    }

    @Test
    fun locallyEditedDemoNoteBeforeFirstSyncIsPreservedOverDrive() = runBlocking {
        assertTrue(DemoContent.createOnFirstLaunch(true, a.repository, a.storage))
        a.edit(a.note(DEMO_WELCOME.title).id, "# Bienvenue\n\nModifiée sur A")
        a.synced()

        assertTrue(DemoContent.createOnFirstLaunch(true, b.repository, b.storage))
        b.edit(b.note(DEMO_WELCOME.title).id, "# Bienvenue\n\nModifiée sur B avant Drive")
        b.synced()

        val conflicts = b.conflicts()
        assertEquals(listOf(DEMO_WELCOME.uuid), conflicts.map { it.noteUuid })
        assertEquals("# Bienvenue\n\nModifiée sur B avant Drive", b.note(DEMO_WELCOME.title).content)
    }

    @Test
    fun freshInstallDemoNotesUploadToEmptyDrive() = runBlocking {
        assertTrue(DemoContent.createOnFirstLaunch(true, a.repository, a.storage))
        a.synced()

        assertEquals(DEMO_NOTES.size, a.notes().size)
        assertEquals(DEMO_NOTES.size, drive.noteFiles().size)
    }

    @Test
    fun resolveAllMostRecentUpdatesLocalNotesImmediatelyEvenOfflineAndSurvivesCallerCancellation() = runBlocking {
        val folder = a.folder("Work")
        val a1 = a.note(folder, "One", "start")
        val a2 = a.note(folder, "Two", "start")
        a.synced()
        b.synced()

        val b1 = b.note("One").id
        val b2 = b.note("Two").id
        b.edit(b1, "older B 1")
        b.edit(b2, "older B 2")
        delay(20.milliseconds)
        a.edit(a1, "newer A 1")
        a.edit(a2, "newer A 2")
        a.synced()
        b.synced()
        val pending = b.conflicts()
        assertEquals(2, pending.size)

        // Even offline, resolveAll(MostRecent) must apply Drive's text locally right away without waiting for syncNow().
        drive.offline = true
        val callerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val startedSync = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        drive.offline = false
        drive.beforeAnswer = { method, _ ->
            if (method == "GET" && !startedSync.isCompleted) {
                startedSync.complete(Unit)
                runBlocking { gate.await() }
            }
        }
        val holdingSync = launch { b.sync.syncNow() }
        startedSync.await()

        // Launch resolveAll on a short-lived UI-like scope and cancel it while oneAtATime is busy.
        val uiJob = callerScope.launch { b.sync.resolveAll(pending, ConflictChoice.MostRecent) }
        delay(30.milliseconds)
        drive.offline = true
        drive.beforeAnswer = null
        gate.complete(Unit)
        holdingSync.join()
        uiJob.cancel()
        callerScope.cancel()

        // Wait briefly for the service's own scope to finish resolving + attempting syncNow().
        val deadline = System.currentTimeMillis() + 5_000
        while (b.conflicts().isNotEmpty() && System.currentTimeMillis() < deadline) {
            delay(15.milliseconds)
        }
        assertTrue(b.conflicts().isEmpty(), "conflicts must still be resolved after UI caller cancellation")
        assertEquals("newer A 1", b.note("One").content)
        assertEquals("newer A 2", b.note("Two").content)
    }

    @Test
    fun metadataOnlyPushPreservesRevisionAndMergesConcurrentRemoteText() = runBlocking {
        val folder = a.folder("Meta")
        val aNote = a.note(folder, "Feuille", "texte initial")
        a.synced()
        b.synced()

        val bNote = b.note("Feuille")
        b.edit(bNote.id, "texte depuis B")
        b.synced()

        // A changes only metadata (icon) without editing text: must pull/keep B's content cleanly without conflict.
        a.repository.setNoteIcon(aNote, com.melanoxy.noteelus.core.database.model.NoteIcon.Rocket.wireValue, null)
        a.synced()
        b.synced()

        assertEquals(emptyList(), a.conflicts())
        assertEquals("texte depuis B", a.note("Feuille").content)
        assertEquals(com.melanoxy.noteelus.core.database.model.NoteIcon.Rocket.wireValue, a.note("Feuille").icon)
        assertEquals("texte depuis B", b.note("Feuille").content)
        assertEquals(com.melanoxy.noteelus.core.database.model.NoteIcon.Rocket.wireValue, b.note("Feuille").icon)
    }
}
