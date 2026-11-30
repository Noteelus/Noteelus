package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_READER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_WRITER
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.vault.Encryption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedDriveSyncTest {

    private class Harness : AutoCloseable {
        val drive = FakeDrive()
        val scopeOwner = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val scopeCollab = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val ownerAuth = FakeDriveAuth(
            token = "token-owner",
            startAccount = DriveAccount.SignedIn("owner@example.com"),
        )
        val collabAuth = FakeDriveAuth(
            token = "token-collab",
            startAccount = DriveAccount.SignedIn("collab@example.com"),
        )

        val owner: SyncDevice
        val collab: SyncDevice
        val ownerShared: SharedDriveService
        val collabShared: SharedDriveService

        init {
            drive.validTokens.clear()
            drive.validTokens += "token-owner"
            drive.validTokens += "token-collab"
            drive.tokenOwners["token-owner"] = "owner@example.com"
            drive.tokenOwners["token-collab"] = "collab@example.com"

            owner = SyncDevice(drive, auth = ownerAuth)
            collab = SyncDevice(drive, auth = collabAuth)

            ownerShared = SharedDriveService(
                auth = ownerAuth,
                drive = DriveClient(driveHttpClient(drive.engine()), ownerAuth),
                database = owner.database,
                noteRepository = owner.repository,
                scope = scopeOwner,
                storage = owner.storage,
                driveSync = { owner.sync },
            )
            collabShared = SharedDriveService(
                auth = collabAuth,
                drive = DriveClient(driveHttpClient(drive.engine()), collabAuth),
                database = collab.database,
                noteRepository = collab.repository,
                scope = scopeCollab,
                storage = collab.storage,
                driveSync = { collab.sync },
            )
        }

        override fun close() {
            scopeOwner.cancel()
            scopeCollab.cancel()
            owner.close()
            collab.close()
        }
    }

    private var harness: Harness? = null

    private fun createHarness(): Harness = Harness().also { harness = it }

    @AfterTest
    fun tearDown() {
        harness?.close()
    }

    private val imgOwner = "11111111-1111-4111-8111-111111111111.png"
    private val imgCollab = "22222222-2222-4222-8222-222222222222.png"

    @Test
    fun singleNotePublicShareWithAttachmentSyncsBidirectionallyAndRevokesCleanly() = runBlocking {
        val h = createHarness()
        val folderId = h.owner.folder("Work")
        val noteContent = "Intro\n![photo]($imgOwner)\nFin"
        val noteId = h.owner.note(folderId, "SharedNote", noteContent)
        val imgBytes = byteArrayOf(1, 2, 3, 4, 5, 6)
        h.owner.file(imgOwner, imgBytes)

        val outcome = assertIs<SharePublicOutcome.Shared>(
            h.ownerShared.shareItemPublicly(SHARED_KIND_NOTE, noteId, SHARED_ROLE_WRITER)
        )
        assertEquals(SHARED_ROLE_WRITER, outcome.role)
        assertEquals(1, outcome.attachmentsCount)

        val sharedNoteFile = h.drive.noteFiles().single { it.name == noteFileName("SharedNote") }
        assertTrue(sharedNoteFile.permissions.any { it.type == "anyone" && it.role == SHARED_ROLE_WRITER })
        val saProps = parseSharedAttachmentProps(sharedNoteFile.appProperties)
        val attFileId = assertNotNull(saProps[imgOwner])
        val attFile = assertNotNull(h.drive.files[attFileId])
        assertTrue(attFile.permissions.any { it.type == "anyone" && it.role == SHARED_ROLE_READER })

        // Collaborator connects the public link
        val connected = assertIs<ConnectSharedOutcome.Connected>(
            h.collabShared.connectSharedLink(outcome.url)
        )
        assertTrue(connected.link.canEdit)
        val collabLocalNoteId = assertNotNull(connected.openNoteId)

        // Materialized in « Partagés avec moi » and isolated from collaborator's personal spaces & Drive sync
        val sharedItems = h.collabShared.sharedWithMeFlow.first { it.isNotEmpty() }
        val singleItem = assertIs<SharedWithMeTreeItem.SingleNote>(sharedItems.single())
        assertEquals(noteContent, singleItem.note?.content)
        assertTrue(h.collab.database.spaceDao().getAllSpacesFlow().first().isEmpty())
        assertTrue(h.collab.dao.allNotesForAccount("").isEmpty())
        assertContentEquals(imgBytes, assertNotNull(h.collab.fileOrNull(imgOwner)))

        // Collaborator edits the note -> owner receives update via normal Drive sync
        h.collab.edit(collabLocalNoteId, "Edited by collaborator\n![photo]($imgOwner)")
        h.collabShared.syncAllSharedLinks()
        h.owner.synced()
        assertEquals("Edited by collaborator\n![photo]($imgOwner)", h.owner.note("SharedNote").content)

        // Owner stops public sharing -> anyone permission & sa:* props are removed
        assertTrue(h.ownerShared.stopPublicSharing(SHARED_KIND_NOTE, noteId))
        assertTrue(sharedNoteFile.permissions.none { it.type == "anyone" })
        assertTrue(parseSharedAttachmentProps(sharedNoteFile.appProperties).isEmpty())
        assertTrue(attFile.permissions.none { it.type == "anyone" })
    }

    @Test
    fun sharedFolderSyncsBidirectionallyIncludingCollaboratorCreatedNotesAndAttachments() = runBlocking {
        val h = createHarness()
        val folderId = h.owner.folder("TeamProject")
        h.owner.note(folderId, "Brief", "Initial brief\n![img]($imgOwner)")
        h.owner.file(imgOwner, byteArrayOf(10, 20, 30))

        val outcome = assertIs<SharePublicOutcome.Shared>(
            h.ownerShared.shareItemPublicly(SHARED_KIND_FOLDER, folderId, SHARED_ROLE_WRITER)
        )
        assertEquals(1, outcome.attachmentsCount)

        val connected = assertIs<ConnectSharedOutcome.Connected>(
            h.collabShared.connectSharedLink(outcome.url)
        )
        val collabFolderId = assertNotNull(connected.link.localFolderId)
        assertEquals(listOf("Brief"), h.collab.database.sharedDriveDao().liveNotesInFolder(collabFolderId).map { it.title })
        assertContentEquals(byteArrayOf(10, 20, 30), assertNotNull(h.collab.fileOrNull(imgOwner)))

        // Collaborator adds a new note referencing a new attachment inside the shared folder
        val newAttBytes = byteArrayOf(40, 50, 60, 70)
        h.collab.file(imgCollab, newAttBytes)
        h.collab.note(collabFolderId, "Ideas", "Collaborator ideas\n![pic]($imgCollab)")
        h.collabShared.syncAllSharedLinks()

        // Owner syncs Drive notes + shared-out attachments
        h.owner.synced()
        h.ownerShared.syncSharedOutAttachments()

        val ownerNotes = h.owner.liveNotes().associateBy { it.title }
        assertTrue("Ideas" in ownerNotes)
        assertEquals("Collaborator ideas\n![pic]($imgCollab)", ownerNotes.getValue("Ideas").content)
        assertContentEquals(newAttBytes, assertNotNull(h.owner.fileOrNull(imgCollab)))
    }

    @Test
    fun sharedContainerPreservesSubfoldersDirectNotesAndSyncsBidirectionally() = runBlocking {
        val h = createHarness()
        val containerId = h.owner.container("Workspace", ContainerColor.Blue)
        val subFolderId = h.owner.folder("Docs", containerId = containerId)
        h.owner.note(subFolderId, "Spec", "Spec v1")
        h.owner.noteIn(containerId, "Readme", "Root note v1")

        val outcome = assertIs<SharePublicOutcome.Shared>(
            h.ownerShared.shareItemPublicly(SHARED_KIND_CONTAINER, containerId, SHARED_ROLE_WRITER)
        )

        val connected = assertIs<ConnectSharedOutcome.Connected>(
            h.collabShared.connectSharedLink(outcome.url)
        )
        val items = h.collabShared.sharedWithMeFlow.first { items ->
            val box = items.singleOrNull() as? SharedWithMeTreeItem.SharedContainer
            box != null && box.folders.isNotEmpty() && box.directNotes.isNotEmpty()
        }
        val boxItem = assertIs<SharedWithMeTreeItem.SharedContainer>(items.single())
        assertEquals("Workspace", boxItem.container?.name)
        assertEquals(listOf("Readme"), boxItem.directNotes.map { it.title })
        assertEquals(listOf("Docs"), boxItem.folders.map { it.first.name })
        assertEquals(listOf("Spec"), boxItem.folders.single().second.map { it.title })

        // Collaborator edits the nested note and pushes
        val collabSpecId = boxItem.folders.single().second.single().id
        h.collab.edit(collabSpecId, "Spec v2 by collab")
        h.collabShared.syncSharedLink(connected.link.id)

        h.owner.synced()
        assertEquals("Spec v2 by collab", h.owner.note("Spec").content)
    }

    @Test
    fun concurrentEditOnWritableSharedNoteMergesBothSidesWithConflictMarkers() = runBlocking {
        val h = createHarness()
        val folderId = h.owner.folder("Shared")
        val ownerNoteId = h.owner.note(folderId, "Collab", "line 1\nline 2")

        val outcome = assertIs<SharePublicOutcome.Shared>(
            h.ownerShared.shareItemPublicly(SHARED_KIND_NOTE, ownerNoteId, SHARED_ROLE_WRITER)
        )
        val connected = assertIs<ConnectSharedOutcome.Connected>(
            h.collabShared.connectSharedLink(outcome.url)
        )
        val collabNoteId = assertNotNull(connected.openNoteId)

        // Both edit independently before syncing
        h.owner.edit(ownerNoteId, "line 1 owner edit\nline 2")
        h.owner.synced()
        h.collab.edit(collabNoteId, "line 1 collab edit\nline 2")

        h.collabShared.syncAllSharedLinks()
        val merged = assertNotNull(h.collab.database.sharedDriveDao().noteById(collabNoteId)).content
        assertTrue(hasConflictMarkers(merged), "Expected conflict markers in:\n$merged")
        assertTrue("line 1 owner edit" in merged)
        assertTrue("line 1 collab edit" in merged)
    }

    @Test
    fun readOnlySharedNoteEnforcesReadOnlyFlagDuplicatesLocallyAndDisconnectsWithoutTouchingRemote() = runBlocking {
        val h = createHarness()
        val folderId = h.owner.folder("Lectures")
        val ownerNoteId = h.owner.note(folderId, "Article", "Immutable text")

        val outcome = assertIs<SharePublicOutcome.Shared>(
            h.ownerShared.shareItemPublicly(SHARED_KIND_NOTE, ownerNoteId, SHARED_ROLE_READER)
        )
        val connected = assertIs<ConnectSharedOutcome.Connected>(
            h.collabShared.connectSharedLink(outcome.url)
        )
        assertFalse(connected.link.canEdit)
        val collabNoteId = assertNotNull(connected.openNoteId)

        val roIds = h.collabShared.readOnlyNoteIdsFlow.first { collabNoteId in it }
        assertTrue(collabNoteId in roIds)

        // Local tampering on collaborator is NOT pushed and is restored from remote
        h.collab.edit(collabNoteId, "Unauthorized local edit")
        h.collabShared.syncAllSharedLinks()
        assertEquals("Immutable text", h.collab.database.sharedDriveDao().noteById(collabNoteId)?.content)
        assertEquals("Immutable text", h.drive.noteFiles().single { it.name == noteFileName("Article") }.content)

        // Duplicate into personal Space
        val personalSpaceId = h.collab.database.spaceDao().ensureDefaultSpace("Personal", 0L).id
        val copiedNoteId = assertNotNull(
            h.collabShared.duplicateSharedItemLocally(connected.link.id, personalSpaceId, "copie")
        )
        assertEquals("Immutable text", h.collab.database.sharedDriveDao().noteById(copiedNoteId)?.content)
        assertFalse(copiedNoteId in h.collabShared.readOnlyNoteIdsFlow.value)

        // Disconnect removes local shared cache without deleting Owner's Drive file
        h.collabShared.disconnectSharedLink(connected.link.id)
        assertNull(h.collab.database.sharedDriveDao().sharedLinkById(connected.link.id))
        assertNull(h.collab.database.sharedDriveDao().noteById(collabNoteId))
        assertTrue(h.drive.noteFiles().any { it.id == outcome.url.substringAfter("/d/").substringBefore("/") })
    }

    @Test
    fun encryptedContainerCannotBeSharedPublicly() = runBlocking {
        val h = createHarness()
        val containerId = h.owner.container("Vault", ContainerColor.Grey)
        val vault = assertNotNull(h.owner.vault)
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "secret-pass".toCharArray()))

        val outcome = h.ownerShared.shareItemPublicly(SHARED_KIND_CONTAINER, containerId, SHARED_ROLE_READER)
        assertIs<SharePublicOutcome.EncryptedNotAllowed>(outcome)
        assertTrue(h.owner.database.sharedDriveDao().allSharedOut().isEmpty())
    }
}
