package com.melanoxy.noteelus.data.notes.services

import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.database.entities.drive.DriveRemoteFileEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.platform.addStandaloneLibraryFiles
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepositoryImp
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.testing.data.VaultFixture
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteFilesGalleryLibraryTrashTest {

    private val app = VaultFixture()
    private val storage = FolderFileStorageManager(app.folder)
    private val documentFiles = DocumentFileRepositoryImp(app.database.documentFileDao())
    private val noteFiles = NoteFiles(storage, app.database, documentFiles, app.vault, session = { app.session })

    @AfterTest
    fun close() = app.close()

    private fun writePlainFile(name: String, bytes: ByteArray = byteArrayOf(1, 2, 3, 4)): String {
        File(app.folder, name).writeBytes(bytes)
        return name
    }

    private suspend fun uuidOf(containerId: Long): String = checkNotNull(app.database.sealedDao().container(containerId)).uuid

    private suspend fun storeSealed(noteId: Long, label: String, marker: String): String {
        app.session.openNote(noteId)
        val open = app.session.editorStateFlow.value
        val bytes = "$marker-payload".encodeToByteArray()
        return noteFiles.batch(noteId, null, open.textFieldValue.text).store(label, "png", bytes).storedName
    }

    private suspend fun saveNoteText(noteId: Long, text: String) {
        app.session.openNote(noteId)
        val open = app.session.editorStateFlow.value
        app.session.edit(open.bufferId) { it.copy(text = text) }
        app.session.flush()
    }

    @Test
    fun plainLibraryHidesTrashOnlyAttachmentsAndKeepsLiveStandaloneAndOrphans() = runBlocking {
        val plain = app.container("Travail")
        val trashOnlyLocal = writePlainFile(storageFileName("trash-local.png"), byteArrayOf(1, 2, 3))
        val trashOnlyRemote = storageFileName("trash-remote.png")
        val shared = writePlainFile(storageFileName("shared.png"), byteArrayOf(4, 5, 6))
        val standalone = writePlainFile(storageFileName("standalone.png"), byteArrayOf(7, 8, 9))
        val orphan = writePlainFile(storageFileName("orphan.png"), byteArrayOf(10, 11, 12))

        app.database.driveDao().upsertRemoteFiles(
            listOf(
                DriveRemoteFileEntity(
                    accountKey = "",
                    fileId = "remote-trash-1",
                    kind = DRIVE_KIND_ATTACHMENT,
                    name = trashOnlyRemote,
                    parentsJson = "[]",
                    trashed = false,
                    revision = "1",
                    version = "1",
                    md5Checksum = "abc",
                    modifiedMillis = 1_000L,
                    createdMillis = 1_000L,
                    appPropertiesJson = "{}",
                    size = 123L,
                ),
            ),
        )
        storage.addStandaloneLibraryFiles(listOf(standalone))

        app.note(NotePlace.Container(plain), "Vivante", "![partagee]($shared)")
        val trashedNoteId = app.note(
            NotePlace.Container(plain),
            "Corbeille",
            listOf(
                "![locale]($trashOnlyLocal)",
                "![distante]($trashOnlyRemote)",
                "![partagee]($shared)",
                "![autonome]($standalone)",
            ).joinToString("\n"),
        )
        app.repository.deleteNote(trashedNoteId)

        val before = noteFiles.gallery.library(noteId = null, place = null, openText = "").files
            .associateBy { it.storedName }

        assertNull(before[trashOnlyLocal], "Local trash-only attachment must be hidden from library")
        assertNull(before[trashOnlyRemote], "Online-only trash-only attachment must be hidden from library")

        val sharedEntry = assertNotNull(before[shared])
        assertEquals(1, sharedEntry.noteCount)
        assertEquals(1, sharedEntry.trashNoteCount)

        val standaloneEntry = assertNotNull(before[standalone])
        assertTrue(standaloneEntry.isStandalone)
        assertEquals(0, standaloneEntry.noteCount)
        assertEquals(1, standaloneEntry.trashNoteCount)

        val orphanEntry = assertNotNull(before[orphan])
        assertTrue(orphanEntry.isOrphan)
        assertTrue(orphanEntry.canDeleteRemnant)

        // Restoring the trashed note brings its attachments back into the library
        app.repository.restoreNote(trashedNoteId)
        val after = noteFiles.gallery.library(noteId = null, place = null, openText = "").files
            .associateBy { it.storedName }

        val restoredLocal = assertNotNull(after[trashOnlyLocal])
        assertEquals(1, restoredLocal.noteCount)
        assertEquals(0, restoredLocal.trashNoteCount)

        val restoredRemote = assertNotNull(after[trashOnlyRemote])
        assertEquals(1, restoredRemote.noteCount)
        assertEquals(0, restoredRemote.trashNoteCount)
    }

    @Test
    fun sealedLibraryHidesTrashOnlyAttachmentsAndKeepsLiveAndOrphans() = runBlocking {
        val container = app.container("Coffre")
        app.encrypt(container)
        val liveNoteId = app.note(NotePlace.Container(container), "Secrete", "texte")
        val trashedNoteId = app.note(NotePlace.Container(container), "Jettee", "texte")
        app.vault.filesDone(uuidOf(container))

        val trashOnlyStored = storeSealed(trashedNoteId, "trash-only.png", "TRASH-ONLY")
        val sharedStored = storeSealed(liveNoteId, "shared.png", "SHARED")
        val orphanStored = storeSealed(liveNoteId, "orphan.png", "ORPHAN")

        saveNoteText(liveNoteId, "![partagee]($sharedStored)")
        saveNoteText(trashedNoteId, "![seule]($trashOnlyStored)\n![partagee]($sharedStored)")
        app.repository.deleteNote(trashedNoteId)

        val trashOnlyUuid = assertNotNull(uuidPartOf(trashOnlyStored))
        val sharedUuid = assertNotNull(uuidPartOf(sharedStored))
        val orphanUuid = assertNotNull(uuidPartOf(orphanStored))

        val before = noteFiles.gallery.library(noteId = null, place = null, openText = "").files
            .associateBy { uuidPartOf(it.storedName) }

        assertFalse(trashOnlyUuid in before, "Sealed trash-only attachment must be hidden from library")

        val sharedEntry = assertNotNull(before[sharedUuid])
        assertEquals(1, sharedEntry.noteCount)
        assertEquals(1, sharedEntry.trashNoteCount)

        val orphanEntry = assertNotNull(before[orphanUuid])
        assertTrue(orphanEntry.isOrphan)
        assertTrue(orphanEntry.canDeleteRemnant)

        // Restoring the trashed sealed note brings its sealed attachment back
        app.repository.restoreNote(trashedNoteId)
        val after = noteFiles.gallery.library(noteId = null, place = null, openText = "").files
            .associateBy { uuidPartOf(it.storedName) }

        val restoredEntry = assertNotNull(after[trashOnlyUuid])
        assertEquals(1, restoredEntry.noteCount)
        assertEquals(0, restoredEntry.trashNoteCount)
    }
}
