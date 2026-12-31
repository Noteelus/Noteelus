package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.drive.DRIVE_KIND
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENTS
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveFile
import com.melanoxy.noteelus.core.drive.UPLOAD_PIECE_UNIT
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// The files of the notes, between two devices through one fake Drive
class AttachmentSyncTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()

    private fun device(filesAfterNotes: Boolean = false) = SyncDevice(drive, filesAfterNotes = filesAfterNotes).also { devices += it }

    private val a = device()
    private val b = device()

    @AfterTest
    fun close() = devices.forEach { it.close() }

    private val picture = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
    private val pictureBytes = ByteArray(3000) { (it * 7).toByte() }

    // A note on A that shows a picture kept on A
    private suspend fun aNoteWithAPicture(title: String = "Voyage", name: String = picture): Long {
        a.file(name, pictureBytes)
        return a.note(a.folder("Photos"), title, "Lisbonne\n\n![Le tram]($name)")
    }

    private fun uploadsOf(name: String) = drive.attachmentFiles().count { it.appProperties[DRIVE_STORED_NAME] == name }

    @Test
    fun aPictureGoesToItsFolderOnDriveOnceAndComesToTheOtherDevice() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()

        val file = drive.attachmentFiles().single()
        assertEquals(picture, file.name)
        assertContentEquals(pictureBytes, file.bytes)
        val folder = drive.files.getValue(file.parents.single())
        assertEquals("Attachments", DRIVE_ATTACHMENTS_NAME)
        assertEquals(DRIVE_ATTACHMENTS_NAME, folder.name)
        assertEquals(DRIVE_KIND_ATTACHMENTS, folder.appProperties[DRIVE_KIND])
        assertEquals(drive.root()!!.id, folder.parents.single())

        b.syncedWithFiles()
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        assertEquals(emptyMap(), b.sync.attachments.value)
        // The folder of the files is not a folder of notes
        assertEquals(listOf("Photos"), b.folders().map { it.name })
        assertEquals(a.containers().map { it.name }, b.containers().map { it.name })
    }

    @Test
    fun aFileTwoNotesUseIsSentOnceAndASecondPassSendsNothing() = runBlocking {
        aNoteWithAPicture()
        a.note(a.folder("Autres"), "Encore", "![Même]($picture)")
        a.syncedWithFiles()
        assertEquals(1, uploadsOf(picture))

        b.syncedWithFiles()
        b.syncedWithFiles()
        a.syncedWithFiles()
        assertEquals(1, uploadsOf(picture))
        drive.requests.clear()
        a.sync.syncFilesNow()
        // One delta listing, nothing sent, nothing fetched
        assertEquals(listOf("GET /drive/v3/changes"), drive.requests)
    }

    @Test
    fun aFileNoNoteUsesAnyMoreIsLeftOnDrive() = runBlocking {
        val note = aNoteWithAPicture()
        a.syncedWithFiles()
        a.edit(note, "Lisbonne, sans photo")
        a.syncedWithFiles()
        a.repository.deleteNote(note)
        a.repository.deleteNoteForever(note)
        a.syncedWithFiles()

        assertEquals(1, uploadsOf(picture))
        assertTrue(drive.requests.none { it.startsWith("DELETE") && drive.attachmentFiles().any { file -> it.endsWith(file.id) } })
        // Neither the file nor its folder went to Drive's trash either
        val file = drive.attachmentFiles().single()
        assertTrue(!drive.isTrashed(file) && file.parents.none { drive.files[it] == null }, "the file and its folder are still on Drive")
    }

    // While the lock waits for the account that resets its password, no file goes anywhere: another
    // account signed in at the lock screen must not get them
    @Test
    fun whileTheLockHoldsSyncNoFileIsSent() = runBlocking {
        var held = false
        val locked = SyncDevice(drive, syncHeld = { held }).also { devices += it }
        locked.file(picture, pictureBytes)
        locked.note(locked.folder("Photos"), "Voyage", "![Le tram]($picture)")
        locked.synced()
        held = true
        drive.requests.clear()
        locked.sync.syncFilesNow()
        assertEquals(emptyList(), drive.requests)
        assertTrue(drive.attachmentFiles().isEmpty())
    }

    // Each upload holds a piece of its file in memory: they go one at a time, so a phone with
    // several large videos waiting holds one piece
    @Test
    fun filesGoUpOneAtATime() = runBlocking {
        val names = listOf(
            "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png",
            "93593688-7f1b-45eb-b03d-639ba4ec1cee.png",
            "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4",
        )
        for (name in names) a.file(name, ByteArray(100) { 3 })
        a.note(a.folder("Photos"), "Trois", names.joinToString("\n\n") { "![x]($it)" })
        a.synced()
        val sending = java.util.concurrent.atomic.AtomicInteger()
        val most = java.util.concurrent.atomic.AtomicInteger()
        drive.beforeAnswer = { method, _ ->
            if (method == "PUT") {
                val now = sending.incrementAndGet()
                most.updateAndGet { maxOf(it, now) }
                delay(50)
                sending.decrementAndGet()
            }
        }
        a.sync.syncFilesNow()
        assertEquals(3, drive.attachmentFiles().size)
        assertEquals(1, most.get())
    }

    // Two devices that sent one file at the same moment: both take the oldest copy, as for a note
    @Test
    fun twoCopiesOfOneFileOnDriveTheOldestIsTaken() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        val first = drive.attachmentFiles().single()
        drive.files["late"] = FakeDrive.File(
            id = "late", name = picture, isFolder = false, parents = first.parents.toMutableList(),
            bytes = byteArrayOf(9, 9), modifiedTime = first.modifiedTime + 1.seconds, createdTime = first.createdTime + 1.seconds,
            appProperties = first.appProperties.toMutableMap(),
        )
        drive.requests.clear()
        b.syncedWithFiles()
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        // A third device takes the same copy; and nothing on Drive is moved, renamed or deleted
        val c = device()
        c.syncedWithFiles()
        assertContentEquals(pictureBytes, c.fileOrNull(picture))
        a.syncedWithFiles()
        assertEquals(2, uploadsOf(picture), "no third copy")
        assertTrue(drive.requests.none { it.startsWith("PATCH") || it.startsWith("DELETE") }, "${drive.requests}")
        assertTrue(drive.attachmentFiles().none { drive.isTrashed(it) })
    }

    // Two copies made in the same millisecond: every device picks the same, whatever the order of
    // Drive's listing
    @Test
    fun twoCopiesOfTheSameMomentAreToldApartTheSameWayEverywhere() {
        val time = kotlin.time.Instant.fromEpochMilliseconds(1_000)
        fun copy(id: String) = DriveFile(id, picture, listOf("folder"), false, "r", time, time, mapOf(DRIVE_STORED_NAME to picture))
        val one = copy("file-7")
        val other = copy("file-12")
        assertEquals(oldestCopies(listOf(one, other)), oldestCopies(listOf(other, one)))
    }

    @Test
    fun withoutAnyFileInTheNotesAPassAsksDriveNothing() = runBlocking {
        a.note(a.folder("Work"), "Plan", "No picture here, only ![a web one](https://example.com/a.png)")
        a.synced()
        drive.requests.clear()
        a.sync.syncFilesNow()
        assertEquals(emptyList(), drive.requests)
    }

    // The data folder also holds the crash log, the key files and the api answers: a note that
    // names them sends nothing and brings nothing
    @Test
    fun aNoteThatNamesAnotherFileOfTheDataFolderSendsNothing() = runBlocking {
        for (name in listOf("crash.log", "com.melanoxy.noteelus.drive.keys", "com.melanoxy.noteelus.drive.dpapi")) a.file(name, byteArrayOf(1, 2))
        a.note(a.folder("Work"), "Curieux", "![a](crash.log) ![b](com.melanoxy.noteelus.drive.keys)\n![c](com.melanoxy.noteelus.drive.dpapi)")
        a.synced()
        drive.requests.clear()
        a.sync.syncFilesNow()
        assertEquals(emptyList(), drive.requests)
        assertTrue(drive.attachmentFiles().isEmpty())
        assertEquals(setOf(picture), attachmentNamesOf("![a](crash.log) ![b](../$picture) ![c]($picture)"))
    }

    @Test
    fun aDownloadThatFailsSaysSoAndComesWithTheNextTry() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        drive.failDownloads = true
        b.syncedWithFiles()
        assertNull(b.fileOrNull(picture))
        assertEquals(mapOf(picture to AttachmentTransfer.Failed), b.sync.attachments.value)

        drive.failDownloads = false
        b.sync.syncFilesNow()
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
        assertEquals(emptyMap(), b.sync.attachments.value)
    }

    // A file that comes at another size than Drive says is thrown away, tried once more, and never
    // put in place: the pane says it failed, and the next pass brings it
    @Test
    fun aFileOfAnotherSizeThanDrivesIsNeverPutInPlace() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        val file = drive.attachmentFiles().single()
        file.reportedSize = pictureBytes.size + 1L
        drive.requests.clear()
        b.syncedWithFiles()
        assertNull(b.fileOrNull(picture))
        assertEquals(2, drive.requests.count { it.endsWith(file.id) }, "tried twice: ${drive.requests}")
        assertEquals(mapOf(picture to AttachmentTransfer.Failed), b.sync.attachments.value)

        file.reportedSize = null
        b.sync.syncFilesNow()
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
    }

    @Test
    fun aFileOnItsWayIsComingWhileItDownloads() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        var seen: Map<String, AttachmentTransfer>? = null
        drive.beforeAnswer = { method, path -> if (method == "GET" && path.endsWith(drive.attachmentFiles().single().id)) seen = b.sync.attachments.value }
        b.syncedWithFiles()
        assertEquals(mapOf(picture to AttachmentTransfer.Coming), seen)
    }

    // Not on Drive yet, as a large video still going up from the other device: the pane says so
    @Test
    fun aFileNeitherHereNorOnDriveIsNotOnDriveYet() = runBlocking {
        val lost = "93593688-7f1b-45eb-b03d-639ba4ec1cee.png"
        a.note(a.folder("Work"), "Plan", "![Perdu]($lost)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        assertEquals(mapOf(lost to AttachmentTransfer.NotOnDrive), b.sync.attachments.value)
        assertTrue(drive.attachmentFiles().isEmpty())
    }

    // A file on the screen that Drive does not have yet: Drive is looked at again sooner than the
    // next sync, so the file comes soon after the other device sent it
    @Test
    fun aFileOnTheScreenNotOnDriveYetComesSoonAfterItIsSent() = runBlocking {
        val soon = SyncDevice(drive, lookAgainFirst = 200.milliseconds).also { devices += it }
        a.note(a.folder("Photos"), "Voyage", "Lisbonne\n\n![Le tram]($picture)")
        a.synced()
        soon.synced()
        soon.sync.fetchAttachments(setOf(picture))
        withTimeout(5_000) { while (soon.sync.attachments.value[picture] != AttachmentTransfer.NotOnDrive) delay(10) }
        // The video has finished going up from A; no sync of the notes on this device meanwhile
        a.file(picture, pictureBytes)
        a.syncedWithFiles()
        withTimeout(5_000) { while (soon.fileOrNull(picture) == null) delay(10) }
        assertContentEquals(pictureBytes, soon.fileOrNull(picture))
        assertEquals(emptyMap(), soon.sync.attachments.value)
    }

    // Looked at again each time later (each gap at least its doubled wait), and no more once the
    // wait reaches the regular sync's
    @Test
    fun aFileThatNeverComesIsLookedForEachTimeLaterThenNoMore() = runBlocking {
        val soon = SyncDevice(drive, lookAgainFirst = 100.milliseconds, every = 1600.milliseconds).also { devices += it }
        a.note(a.folder("Photos"), "Voyage", "![Le tram]($picture)")
        a.synced()
        // With its pass of the files, as the app makes one after each sync of the notes: that one
        // also looks in Drive's Corbeille (docs/design/note-files.md), those that look again do not
        soon.syncedWithFiles()
        val listings = java.util.concurrent.CopyOnWriteArrayList<Long>()
        drive.beforeAnswer = { method, path -> if (method == "GET" && (path == "/drive/v3/files" || path == "/drive/v3/changes")) listings += System.nanoTime() / 1_000_000 }
        soon.sync.fetchAttachments(setOf(picture))
        // The pass asked for, then after 100, 200, 400 and 800 ms: 1,600 is the regular sync's
        delay(3_500)
        assertEquals(5, listings.size, "listings: $listings")
        val gaps = listings.zipWithNext { before, after -> after - before }
        listOf(100L, 200L, 400L, 800L).zip(gaps).forEach { (wait, gap) -> assertTrue(gap >= wait, "gaps $gaps") }
    }

    @Test
    fun aFileOfANoteInTheCorbeilleGoesToDriveButDoesNotComeToTheOtherDevice() = runBlocking {
        val note = aNoteWithAPicture()
        a.repository.deleteNote(note)
        a.syncedWithFiles()
        assertEquals(1, uploadsOf(picture))
        b.syncedWithFiles()
        assertNull(b.fileOrNull(picture))
    }

    @Test
    fun theSameDemoFileOnBothDevicesStaysOneFile() = runBlocking {
        aNoteWithAPicture()
        b.file(picture, pictureBytes)
        b.note(b.folder("Démo"), "Bienvenue", "![Le tram]($picture)")
        a.syncedWithFiles()
        b.syncedWithFiles()
        a.syncedWithFiles()
        assertEquals(1, uploadsOf(picture))
    }

    @Test
    fun offlineInTheMiddleOfTheFilesIsFinishedByTheNextPass() = runBlocking {
        aNoteWithAPicture()
        a.synced()
        drive.requestsBeforeCut = 1 // the listing, then the network goes
        a.sync.syncFilesNow()
        assertEquals(0, uploadsOf(picture))
        drive.offline = false
        drive.requestsBeforeCut = null
        a.sync.syncFilesNow()
        assertEquals(1, uploadsOf(picture))
    }

    @Test
    fun aLargeFileNeverHoldsBackTheNotes() = runBlocking {
        val slow = device(filesAfterNotes = true)
        aNoteWithAPicture()
        a.syncedWithFiles()
        val release = CompletableDeferred<Unit>()
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && path.endsWith(drive.attachmentFiles().single().id)) release.await()
        }
        slow.synced()
        // The download waits on Drive: a note made meanwhile still goes across at once
        withTimeout(5_000) { while (slow.sync.attachments.value[picture] != AttachmentTransfer.Coming) delay(10) }
        slow.note(slow.folders().single().id, "Pendant", "typed meanwhile")
        withTimeout(5_000) { assertIs<DriveSyncState.Synced>(slow.syncNow()) }
        assertTrue(drive.noteFiles().any { it.name == noteFileName("Pendant") })
        release.complete(Unit)
        withTimeout(5_000) { while (slow.fileOrNull(picture) == null) delay(10) }
        assertContentEquals(pictureBytes, slow.fileOrNull(picture))
    }

    // The pane asks for a missing file each time its block is composed, as when it scrolls back
    // in: Drive is listed once for it until the next sync of the notes. Réessayer always tries again
    @Test
    fun aFileAskedAgainAndAgainListsDriveOnceUntilTheNextSync() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        drive.failDownloads = true
        b.synced()
        drive.requests.clear()
        fun listings() = drive.requests.count { it == "GET /drive/v3/files" || it == "GET /drive/v3/changes" }
        suspend fun failedAgain() {
            withTimeout(5_000) { while (b.sync.attachments.value[picture] != AttachmentTransfer.Failed) delay(10) }
            delay(300) // a pass asked for meanwhile would have run by now
        }

        repeat(5) { b.sync.fetchAttachments(setOf(picture)) }
        failedAgain()
        assertEquals(1, listings(), "the block composed again listed Drive again: ${drive.requests}")
        b.sync.fetchAttachments(setOf(picture))
        delay(300)
        assertEquals(1, listings())

        // Réessayer
        b.sync.retryAttachments(setOf(picture))
        withTimeout(5_000) { while (listings() < 2) delay(10) }
        failedAgain()
        assertEquals(2, listings())

        // After the next sync of the notes the pane may ask again, and the file comes
        drive.failDownloads = false
        b.synced()
        b.sync.fetchAttachments(setOf(picture))
        withTimeout(5_000) { while (b.fileOrNull(picture) == null) delay(10) }
        assertContentEquals(pictureBytes, b.fileOrNull(picture))
    }

    @Test
    fun theOpenNotesFilesComeFirst() = runBlocking {
        val other = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"
        a.file(other, ByteArray(10) { 1 })
        a.note(a.folder("Autres"), "Avant", "![Autre]($other)")
        aNoteWithAPicture()
        a.syncedWithFiles()
        b.synced()
        val order = mutableListOf<String>()
        val ids = drive.attachmentFiles().associate { it.id to it.name }
        drive.beforeAnswer = { method, path -> if (method == "GET") ids[path.substringAfterLast('/')]?.let { order += it } }
        b.sync.fetchAttachments(setOf(picture))
        withTimeout(5_000) { while (b.fileOrNull(picture) == null || b.fileOrNull(other) == null) delay(10) }
        assertEquals(picture, order.first())
    }

    // The pane asks for each missing file of the open note on its own: all of them come before
    // the files of other notes, not only the last one asked for
    @Test
    fun allTheOpenNotesFilesComeFirst() = runBlocking {
        val other = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"
        val open = listOf(
            "93593688-7f1b-45eb-b03d-639ba4ec1cee.png",
            "81e15542-1f2b-4744-bfc3-6e8f11fed631.png",
            "0f5c7a52-2a43-4f6b-9a40-3d1f0c6e2b11.png",
        )
        a.file(other, ByteArray(10) { 1 })
        a.note(a.folder("Autres"), "Avant", "![Autre]($other)")
        for (name in open) a.file(name, ByteArray(10) { 2 })
        a.note(a.folder("Voyage"), "Ouverte", open.joinToString("\n\n") { "![x]($it)" })
        a.syncedWithFiles()
        b.synced()
        val order = java.util.concurrent.CopyOnWriteArrayList<String>()
        val ids = drive.attachmentFiles().associate { it.id to it.name }
        val listed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        // Whether the open note's files were all here when the other one was asked for
        var openHereBeforeOther: Boolean? = null
        drive.beforeAnswer = { method, path ->
            if (method == "GET" && (path == "/drive/v3/files" || path == "/drive/v3/changes") && !listed.isCompleted) {
                listed.complete(Unit)
                release.await()
            }
            if (method == "GET") ids[path.substringAfterLast('/')]?.let { name ->
                order += name
                if (name == other) openHereBeforeOther = open.all { b.fileOrNull(it) != null }
                // Slow, so that a file of the open note left to the others' turn would still be on
                // its way when the other one is asked for
                if (name in open) delay(150)
            }
        }
        // As the pane does: one call for each block, while the first pass lists Drive
        b.sync.fetchAttachments(setOf(open[0]))
        withTimeout(5_000) { listed.await() }
        b.sync.fetchAttachments(setOf(open[1]))
        b.sync.fetchAttachments(setOf(open[2]))
        release.complete(Unit)
        withTimeout(5_000) { while ((open + other).any { b.fileOrNull(it) == null }) delay(10) }
        assertEquals(open.toSet(), order.take(3).toSet(), "$order")
        assertEquals(other, order.last())
        assertEquals(true, openHereBeforeOther, "the other file went before the open note's were here: $order")
    }

    // A pass the network cut: a file on its way failed, one not on Drive yet still says so
    @Test
    fun aCutPassLeavesAFileNotOnDriveYetAsItWas() = runBlocking {
        val lost = "93593688-7f1b-45eb-b03d-639ba4ec1cee.png"
        aNoteWithAPicture()
        a.note(a.folder("Work"), "Plan", "![Perdu]($lost)")
        a.syncedWithFiles()
        b.synced()
        val id = drive.attachmentFiles().single().id
        drive.beforeAnswer = { method, path -> if (method == "GET" && path.endsWith(id)) drive.requestsBeforeCut = 0 }
        b.sync.syncFilesNow()
        assertEquals(mapOf(picture to AttachmentTransfer.Failed, lost to AttachmentTransfer.NotOnDrive), b.sync.attachments.value)
    }

    private val video = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"
    private val piece = UPLOAD_PIECE_UNIT
    private val videoBytes = ByteArray(2 * UPLOAD_PIECE_UNIT + 1000) { (it % 253).toByte() }

    // A device whose uploads go in pieces of 256 KiB, with a note that shows a video of two and a bit
    private suspend fun aVideoInPieces(): SyncDevice {
        val phone = SyncDevice(drive, pieceBytes = piece).also { devices += it }
        phone.file(video, videoBytes)
        phone.note(phone.folder("Vidéos"), "Film", "![Le film]($video)")
        phone.synced()
        return phone
    }

    // A large video goes up a piece at a time, read from the disk as it goes: never whole
    @Test
    fun aLargeFileGoesUpInPiecesNeverReadWhole() = runBlocking {
        val phone = aVideoInPieces()
        phone.storage.wholeReads.set(0)
        phone.sync.syncFilesNow()
        assertEquals(listOf(piece, piece, 1000), drive.pieceSizes)
        assertEquals(0, phone.storage.wholeReads.get(), "the file was read whole")
        assertContentEquals(videoBytes, drive.attachmentFiles().single().bytes)
        b.syncedWithFiles()
        assertContentEquals(videoBytes, b.fileOrNull(video))
    }

    // A piece Drive failed on: Drive is asked where it stopped and the upload goes on from there
    @Test
    fun aPieceDriveFailedOnIsSentAgainFromWhereDriveStopped() = runBlocking {
        val phone = aVideoInPieces()
        var puts = 0
        drive.beforeAnswer = { method, _ ->
            if (method == "PUT" && ++puts == 2) drive.scripted.add(503 to """{"error":{"code":503,"errors":[{"reason":"backendError"}]}}""")
        }
        phone.sync.syncFilesNow()
        assertContentEquals(videoBytes, drive.attachmentFiles().single().bytes)
        // The first piece, the failed second, the question, the second again and the last
        assertEquals(5, puts)
        assertEquals(1, phone.pauses.size)
    }

    // The network cut in the middle of an upload, before or after Drive took the piece: nothing is
    // made on Drive, and the next pass sends the whole file once
    @Test
    fun anUploadCutInTheMiddleStartsAgainCleanly() = runBlocking {
        for (answerLost in listOf(false, true)) {
            drive.files.values.removeAll { it.appProperties[DRIVE_KIND] == DRIVE_KIND_ATTACHMENT }
            val phone = aVideoInPieces()
            var puts = 0
            drive.loseAnswers = answerLost
            drive.beforeAnswer = { method, _ -> if (method == "PUT" && ++puts == 2) drive.requestsBeforeCut = 0 }
            phone.sync.syncFilesNow()
            assertTrue(drive.attachmentFiles().isEmpty(), "no file made by a cut upload")
            drive.beforeAnswer = null
            drive.offline = false
            drive.requestsBeforeCut = null
            drive.loseAnswers = false
            phone.sync.syncFilesNow()
            assertContentEquals(videoBytes, drive.attachmentFiles().single().bytes)
            phone.sync.syncFilesNow()
            assertEquals(1, drive.attachmentFiles().size, "sent once")
        }
    }

    // Drive answering again and again that it holds nothing more: the upload ends, the next pass
    // tries again, and the same piece is never sent forever
    @Test
    fun anUploadDriveNeverTakesMoreOfEnds() = runBlocking {
        val phone = aVideoInPieces()
        var puts = 0
        drive.beforeAnswer = { method, _ -> if (method == "PUT") { puts++; drive.scripted.add(308 to "") } }
        withTimeout(10_000) { phone.sync.syncFilesNow() }
        assertTrue(puts in 1..10, "puts: $puts")
        assertTrue(drive.attachmentFiles().isEmpty())
        drive.beforeAnswer = null
        phone.sync.syncFilesNow()
        assertContentEquals(videoBytes, drive.attachmentFiles().single().bytes)
    }

    // A file that changed while it went up is not sent half old, half new: the upload stops at the
    // piece that no longer fits, and the next pass sends the file as it now is
    @Test
    fun aFileThatChangesWhileItGoesUpIsNotSentMixed() = runBlocking {
        val phone = aVideoInPieces()
        val shorter = ByteArray(piece + 10) { 5 }
        var puts = 0
        drive.beforeAnswer = { method, _ -> if (method == "PUT" && ++puts == 1) phone.file(video, shorter) }
        phone.sync.syncFilesNow()
        assertEquals(1, puts, "nothing sent after the file changed")
        assertTrue(drive.attachmentFiles().isEmpty())
        drive.beforeAnswer = null
        phone.sync.syncFilesNow()
        assertContentEquals(shorter, drive.attachmentFiles().single().bytes)
    }

    @Test
    fun anEmptyFileGoesUpToo() = runBlocking {
        val empty = "0f5c7a52-2a43-4f6b-9a40-3d1f0c6e2b11.txt"
        a.file(empty, ByteArray(0))
        a.note(a.folder("Vide"), "Rien", "![rien]($empty)")
        a.syncedWithFiles()
        assertContentEquals(ByteArray(0), drive.attachmentFiles().single().bytes)
    }

    @Test
    fun aCustomRenamedAttachmentsFolderOnDriveIsKeptAsIs() = runBlocking {
        aNoteWithAPicture()
        a.syncedWithFiles()
        val folder = drive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_ATTACHMENTS }
        drive.renameByHand(folder, "CustomMedia")

        val second = "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"
        a.file(second, ByteArray(10) { 4 })
        a.note(a.folder("More"), "Second", "![Two]($second)")
        a.syncedWithFiles()

        assertEquals("CustomMedia", folder.name)
        assertTrue(drive.attachmentFiles().all { it.parents == listOf(folder.id) })
    }

    @Test
    fun smallerPlainFilesUploadBeforeLargerOnes() = runBlocking {
        val bigName = "81e15542-1f2b-4744-bfc3-6e8f11fed631.mkv"
        val tinyName = "6c655391-9722-41c9-bb02-7db9bb029599.conf"
        a.file(bigName, ByteArray(piece * 2 + 10) { 7 })
        a.file(tinyName, ByteArray(235) { 3 })
        // Put the huge file first in the note to make sure upload order comes from size, not text order
        a.note(a.folder("Docs"), "Mixed", "![big]($bigName)\n\n![tiny]($tinyName)")
        a.synced()

        a.sync.syncFilesNow()

        assertEquals(2, drive.attachmentFiles().size)
        val createdOrder = drive.attachmentFiles()
            .sortedBy { it.id.substringAfterLast('-').toInt() }
            .map { it.name }
        assertEquals(listOf(tinyName, bigName), createdOrder)
    }

    @Test
    fun removingAFileFromNotesMidUploadAbortsItAndUploadsTheNextSmallFile() = runBlocking {
        val phone = SyncDevice(drive, pieceBytes = piece).also { devices += it }
        val bigName = "d0add25e-1aaf-409a-8489-fa42a15c48f4.mkv"
        val tinyName = "6c655391-9722-41c9-bb02-7db9bb029599.conf"
        val folderId = phone.folder("SideStore")
        phone.file(bigName, ByteArray(piece * 3 + 50) { 9 })
        val noteId = phone.note(folderId, "Guide", "![movie]($bigName)")
        phone.synced()

        var puts = 0
        drive.beforeAnswer = { method, _ ->
            if (method == "PUT" && ++puts == 1) {
                // User deletes the huge video and drops SideStore.conf instead
                phone.edit(noteId, "![SideStore]($tinyName)")
                phone.file(tinyName, ByteArray(235) { 2 })
                phone.sync.syncNow()
            }
        }

        phone.sync.syncFilesNow()

        assertEquals(1, puts, "chunked upload must stop after the note no longer references it")
        assertTrue(drive.attachmentFiles().none { it.appProperties[DRIVE_STORED_NAME] == bigName })
        assertTrue(phone.sync.state.value !is DriveSyncState.Error, "aborting an unreferenced upload must not fail sync")

        drive.beforeAnswer = null
        phone.sync.syncFilesNow()
        assertEquals(listOf(tinyName), drive.attachmentFiles().map { it.appProperties[DRIVE_STORED_NAME] })
    }
}
