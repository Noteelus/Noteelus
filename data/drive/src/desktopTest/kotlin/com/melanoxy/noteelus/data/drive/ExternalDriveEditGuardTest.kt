package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.core.crypto.md5Hex
import com.melanoxy.noteelus.core.drive.DRIVE_UUID
import com.melanoxy.noteelus.core.drive.NOTE_CONTENT_MD5
import com.melanoxy.noteelus.core.drive.NOTE_SYNC_ID
import com.melanoxy.noteelus.core.platform.MAX_SNAPSHOTS_PER_NOTE
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class ExternalDriveEditGuardTest {

    private val drive = FakeDrive()
    private val devices = mutableListOf<SyncDevice>()

    private fun device(): SyncDevice = SyncDevice(drive).also { devices += it }

    @AfterTest
    fun close() {
        devices.forEach { it.close() }
    }

    @Test
    fun staleExternalOverwriteAfterCleanSyncTriggersExternalConflictAndSupportsAllResolutions() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val folder = a.folder("BD")
        val initialContent = "# BD - Tomes manquants\n- Tome 10\n- Tome 11"
        val noteId = a.note(folder, "BD - Tomes manquants", initialContent)
        a.synced()
        b.synced()

        // User edits in Noteelus and syncs cleanly (local state becomes clean / dirty = false)
        val userEditedContent = "$initialContent\n- [Tome 12](https://example.com/tome-12)\n- [Tome 13](https://example.com/tome-13)"
        a.edit(noteId, userEditedContent)
        a.synced()
        val noteUuid = a.note("BD - Tomes manquants").uuid
        val remoteFile = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == noteUuid }
        val syncIdAfterUserPush = remoteFile.appProperties[NOTE_SYNC_ID]?.toLongOrNull()
        assertNotNull(syncIdAfterUserPush)

        // 37s later, external AI agent overwrites Drive with a stale smaller copy (no appProperties change)
        remoteFile.content = initialContent
        remoteFile.revision++
        remoteFile.version++
        remoteFile.modifiedTime = Clock.System.now() + 37.seconds

        // Next sync MUST raise an external conflict instead of silently replacing user's links!
        a.synced()
        assertEquals(userEditedContent, a.note("BD - Tomes manquants").content)
        val conflict = a.conflicts().single()
        assertTrue(conflict.isExternalEdit)
        assertEquals(userEditedContent, conflict.thisDevice.text)
        assertEquals(initialContent, conflict.drive.text)

        // 1) Resolve with ThisDevice -> user's version wins and updates Drive with fresh syncId + contentMd5
        a.sync.resolve(conflict, ConflictChoice.ThisDevice)
        assertTrue(a.conflicts().isEmpty())
        assertEquals(userEditedContent, a.note("BD - Tomes manquants").content)
        assertEquals(userEditedContent, remoteFile.content)
        assertEquals(md5Hex(userEditedContent), remoteFile.appProperties[NOTE_CONTENT_MD5])
        assertTrue((remoteFile.appProperties[NOTE_SYNC_ID]?.toLongOrNull() ?: 0L) > syncIdAfterUserPush)

        // 2) Now test ConflictChoice.Drive on another external overwrite
        val externalRewrite = "# BD - Tomes manquants\n- Tome 10"
        remoteFile.content = externalRewrite
        remoteFile.revision++
        remoteFile.version++
        remoteFile.modifiedTime = Clock.System.now() + 60.seconds

        a.synced()
        val conflict2 = a.conflicts().single()
        assertTrue(conflict2.isExternalEdit)
        a.sync.resolve(conflict2, ConflictChoice.Drive)
        assertTrue(a.conflicts().isEmpty())
        assertEquals(externalRewrite, a.note("BD - Tomes manquants").content)
        // Drive's appProperties were stamped so Device B fast-forwards cleanly without duplicate conflict!
        assertEquals(md5Hex(externalRewrite), remoteFile.appProperties[NOTE_CONTENT_MD5])
        b.synced()
        assertTrue(b.conflicts().isEmpty())
        assertEquals(externalRewrite, b.note("BD - Tomes manquants").content)

        // Snapshot was saved before overwriting with Drive's side
        val historyStore = a.versionHistory
        val snapshots = historyStore.snapshotsFor(noteUuid)
        assertTrue(snapshots.any { it.content == userEditedContent && it.reason == NoteSnapshotReason.CONFLICT_DRIVE })

        // 3) Now test ConflictChoice.MergeByHand
        val aiMergeCandidate = "# BD - Tomes manquants\n- Tome 10\n- Tome 14 (IA)"
        remoteFile.content = aiMergeCandidate
        remoteFile.revision++
        remoteFile.version++
        remoteFile.modifiedTime = Clock.System.now() + 90.seconds

        a.synced()
        val conflict3 = a.conflicts().single()
        assertTrue(conflict3.isExternalEdit)
        a.sync.resolve(conflict3, ConflictChoice.MergeByHand)
        val mergedWithMarkers = a.note("BD - Tomes manquants").content
        assertTrue(hasConflictMarkers(mergedWithMarkers))
        assertTrue(historyStore.snapshotsFor(noteUuid).any { it.reason == NoteSnapshotReason.CONFLICT_MERGE })

        val resolvedText = "# BD - Tomes manquants\n- Tome 10\n- Tome 14 (IA)\n- Tome 15"
        a.edit(noteId, resolvedText)
        a.synced()
        assertTrue(a.conflicts().isEmpty())
        assertEquals(resolvedText, remoteFile.content)
        assertEquals(md5Hex(resolvedText), remoteFile.appProperties[NOTE_CONTENT_MD5])
    }

    @Test
    fun externalEditOnRecentlyEditedNoteThatGrowsStillTriggersConflict() = runBlocking<Unit> {
        val a = device()
        val folder = a.folder("Work")
        a.note(folder, "Notes", "Line 1")
        a.synced()

        val uuid = a.note("Notes").uuid
        val remote = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == uuid }
        // External edit grows the note within the 30-minute recent edit window
        drive.editExternally(remote, "Line 1\nLine 2 added by external tool with extra details")

        a.synced()
        assertEquals("Line 1", a.note("Notes").content)
        val conflict = a.conflicts().single()
        assertTrue(conflict.isExternalEdit)
    }

    @Test
    fun externalEditOnOldNoteDroppingContentTriggersConflictWhileAdditiveFastForwardsWithSnapshot() = runBlocking<Unit> {
        val a = device()
        val folder = a.folder("Links")
        val fullText = "Header line\nReference link https://noteelus.app/docs/guide\nExtra details kept locally"
        val noteId = a.note(folder, "Guide", fullText)
        a.synced()
        val uuid = a.note("Guide").uuid
        val remote = drive.noteFiles().single { it.appProperties[DRIVE_UUID] == uuid }

        // Backdate local updatedInstant > 30 min ago and remote modifiedTime to now so it's outside recent window
        val oldMs = (Clock.System.now() - 2.hours).toEpochMilliseconds()
        a.database.noteDao().updateContentNote(noteId, fullText, oldMs)
        a.synced()

        // 1) Old note where external edit drops a URL / lines -> triggers conflict!
        drive.editExternally(remote, "Header line\nExtra details kept locally")
        a.synced()
        assertEquals(fullText, a.note("Guide").content)
        assertTrue(a.conflicts().single().isExternalEdit)

        a.sync.resolve(a.conflicts().single(), ConflictChoice.ThisDevice)
        a.synced()

        // 2) Backdate again and make purely additive external edit -> fast-forwards cleanly + records snapshot!
        a.database.noteDao().updateContentNote(noteId, fullText, oldMs)
        val additiveText = "$fullText\nAppended appendix by external tool"
        drive.editExternally(remote, additiveText)

        a.synced()
        assertTrue(a.conflicts().isEmpty(), "additive external edit on old note should fast-forward cleanly")
        assertEquals(additiveText, a.note("Guide").content)

        val snapshots = a.versionHistory.snapshotsFor(uuid)
        assertEquals(1, snapshots.size)
        assertEquals(fullText, snapshots.single().content)
        assertEquals(NoteSnapshotReason.DRIVE_PULL, snapshots.single().reason)
    }

    @Test
    fun normalTwoDeviceNoteelusEditFastForwardsCleanlyWithoutFalseConflictAndSavesSnapshot() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val folder = a.folder("Shared")
        val idA = a.note(folder, "Journal", "Entry 1\nLong detailed paragraph")
        a.synced()
        b.synced()
        val uuid = a.note("Journal").uuid

        // Device A edits (even removing text!) via Noteelus and syncs: appProperties.contentMd5 + syncId are updated.
        val shorter = "Entry 1"
        a.edit(idA, shorter)
        a.synced()

        // Device B pulls seconds later -> no false-positive conflict, AND previous version saved!
        b.synced()
        assertTrue(b.conflicts().isEmpty())
        assertEquals(shorter, b.note("Journal").content)

        val snapshots = b.versionHistory.snapshotsFor(uuid)
        assertEquals(1, snapshots.size)
        assertEquals("Entry 1\nLong detailed paragraph", snapshots.single().content)
        assertEquals(NoteSnapshotReason.DRIVE_PULL, snapshots.single().reason)
    }

    @Test
    fun versionHistoryCapsAtTenDeduplicatesPersistsAcrossRestartAndWipesWhenEncrypted() = runBlocking<Unit> {
        val a = device()
        val b = device()
        val box = a.container("Personal")
        val folder = a.folder("Notes", box)
        val idA = a.note(folder, "Draft", "v0")
        a.synced()
        b.synced()
        val uuid = a.note("Draft").uuid

        // Push 12 distinct revisions from A and pull each on B -> B should cap at MAX_SNAPSHOTS_PER_NOTE (10)
        for (i in 1..12) {
            a.edit(idA, "v$i")
            a.synced()
            b.synced()
        }
        val bStore = b.versionHistory
        val snaps = bStore.snapshotsFor(uuid)
        assertEquals(MAX_SNAPSHOTS_PER_NOTE, snaps.size)
        assertEquals("v11", snaps.first().content)
        assertEquals("v2", snaps.last().content)

        // Deduplication when identical title & content is recorded twice consecutively
        bStore.recordSnapshot(uuid, "Draft", "v11", 100L, 200L, NoteSnapshotReason.BEFORE_RESTORE)
        assertEquals(MAX_SNAPSHOTS_PER_NOTE, bStore.snapshotsFor(uuid).size)
        assertEquals(NoteSnapshotReason.BEFORE_RESTORE, bStore.snapshotsFor(uuid).first().reason)

        // Survives app restart
        val b2 = b.restarted()
        devices += b2
        val b2Store = b2.versionHistory
        assertEquals(MAX_SNAPSHOTS_PER_NOTE, b2Store.snapshotsFor(uuid).size)
        assertEquals("v11", b2Store.snapshotsFor(uuid).first().content)

        // Restoring previous version saves BEFORE_RESTORE snapshot and pushes restored content to Drive
        val target = b2Store.latestSnapshotFor(uuid)!!
        val idB = b2.note("Draft").id
        val restored = b2.repository.restoreNoteSnapshot(idB, target.title, target.content) { current ->
            b2Store.recordSnapshot(
                noteUuid = current.uuid,
                title = current.title,
                content = current.content,
                noteUpdatedMillis = current.updatedInstant.toEpochMilliseconds(),
                savedAtMillis = Clock.System.now().toEpochMilliseconds(),
                reason = NoteSnapshotReason.BEFORE_RESTORE,
            )
        }
        assertTrue(restored)
        assertEquals("v11", b2.note("Draft").content)
        assertEquals("v12", b2Store.latestSnapshotFor(uuid)!!.content)
        b2.synced()
        a.synced()
        assertEquals("v11", a.note("Draft").content)

        // Moving/encrypting the container wipes plaintext snapshots for its notes
        b2.encrypt(box)
        b2.synced()
        assertFalse(b2Store.hasSnapshots(uuid))
        assertTrue(b2Store.snapshotsFor(uuid).isEmpty())
    }
}
