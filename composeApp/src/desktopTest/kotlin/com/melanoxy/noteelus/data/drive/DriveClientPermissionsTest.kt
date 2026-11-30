package com.melanoxy.noteelus.data.drive

import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_READER
import com.melanoxy.noteelus.data.local.domain.entities.drive.SHARED_ROLE_WRITER
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DriveClientPermissionsTest {

    private fun twoClients(): Triple<FakeDrive, DriveClient, DriveClient> {
        val drive = FakeDrive()
        drive.validTokens.clear()
        drive.validTokens += "token-owner"
        drive.validTokens += "token-collab"
        drive.tokenOwners["token-owner"] = "owner@example.com"
        drive.tokenOwners["token-collab"] = "collab@example.com"

        val ownerAuth = FakeDriveAuth(token = "token-owner", startAccount = DriveAccount.SignedIn("owner@example.com"))
        val collabAuth = FakeDriveAuth(token = "token-collab", startAccount = DriveAccount.SignedIn("collab@example.com"))
        val ownerClient = DriveClient(driveHttpClient(drive.engine()), ownerAuth)
        val collabClient = DriveClient(driveHttpClient(drive.engine()), collabAuth)
        return Triple(drive, ownerClient, collabClient)
    }

    @Test
    fun setListAndRemovePublicPermissionIsIdempotentAndUpgradesRole() = runBlocking {
        val (_, ownerClient, _) = twoClients()
        val note = ownerClient.createFile("Note.md", "my-drive", mapOf(DRIVE_KIND to DRIVE_KIND_NOTE), "hello")

        val p1 = ownerClient.setPublicPermission(note.id, SHARED_ROLE_READER)
        val p2 = ownerClient.setPublicPermission(note.id, SHARED_ROLE_READER)
        assertEquals(p1.id, p2.id)
        assertEquals(1, ownerClient.listPermissions(note.id).size)

        val upgraded = ownerClient.setPublicPermission(note.id, SHARED_ROLE_WRITER)
        assertEquals(SHARED_ROLE_WRITER, upgraded.role)
        val perms = ownerClient.listPermissions(note.id)
        assertEquals(1, perms.size)
        assertEquals(SHARED_ROLE_WRITER, perms.single().role)

        ownerClient.removePublicPermission(note.id)
        assertTrue(ownerClient.listPermissions(note.id).isEmpty())
    }

    @Test
    fun getFileAndListChildrenRespectPublicAccessAndInheritanceAcrossAccounts() = runBlocking {
        val (_, ownerClient, collabClient) = twoClients()
        val folder = ownerClient.createFolder("SharedBox", "my-drive", mapOf(DRIVE_KIND to DRIVE_KIND_FOLDER))
        val child = ownerClient.createFile("Child.md", folder.id, mapOf(DRIVE_KIND to DRIVE_KIND_NOTE), "secret")

        // Denied before sharing -> getFile returns null on 404
        assertNull(collabClient.getFile(folder.id))

        // Read-only on folder -> inherited on child
        ownerClient.setPublicPermission(folder.id, SHARED_ROLE_READER)
        val collabFolderRead = assertNotNull(collabClient.getFile(folder.id))
        assertFalse(collabFolderRead.canEdit)
        val collabChildren = collabClient.listChildren(folder.id)
        assertEquals(listOf(child.id), collabChildren.map { it.id })
        assertFalse(collabChildren.single().canEdit)

        // Upgrade folder to writer -> child inherits canEdit = true
        ownerClient.setPublicPermission(folder.id, SHARED_ROLE_WRITER)
        val collabFolderEdit = assertNotNull(collabClient.getFile(folder.id))
        assertTrue(collabFolderEdit.canEdit)
        assertTrue(collabClient.listChildren(folder.id).single().canEdit)
    }

    @Test
    fun findRootAndListAttachmentsIsolateOwnersStrictlyPerAccount() = runBlocking {
        val (_, ownerClient, collabClient) = twoClients()
        val ownerRoot = ownerClient.createFolder(DRIVE_ROOT_NAME, "my-drive", mapOf(DRIVE_KIND to DRIVE_KIND_ROOT))
        val ownerAttFolder = ownerClient.createFolder(DRIVE_ATTACHMENTS_NAME, ownerRoot.id, mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENTS))
        ownerClient.createFile("pic.png", ownerAttFolder.id, mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to "pic.png"), "bytes")

        // Even if owner shares their root publicly, collaborator's findRoot and listAttachments stay empty
        ownerClient.setPublicPermission(ownerRoot.id, SHARED_ROLE_WRITER)

        assertEquals(ownerRoot.id, ownerClient.findRoot()?.id)
        assertEquals(1, ownerClient.listAttachments().size)

        assertNull(collabClient.findRoot())
        assertTrue(collabClient.listAttachments().isEmpty())
    }
}
