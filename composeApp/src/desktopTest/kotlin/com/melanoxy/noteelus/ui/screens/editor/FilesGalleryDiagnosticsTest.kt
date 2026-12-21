package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.data.drive.DRIVE_KIND
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.data.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.data.drive.DriveAttachments
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.DriveFile
import com.melanoxy.noteelus.data.drive.toRemoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SEALED_CONTAINER
import com.melanoxy.noteelus.data.local.domain.entities.sealed.SealedSyncEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.vault.uuidPartOf
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryTag
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.toggled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class FilesGalleryDiagnosticsTest {

    private val app = EditorTestApp(withVault = true, autosaveDebounceMillis = 60_000)

    @AfterTest
    fun close() = app.close()

    private suspend fun stored(name: String, content: String = name, place: NotePlace? = null): String =
        app.noteFiles.batch(null, place, null).store(name, name.substringAfterLast('.'), content.encodeToByteArray()).storedName

    @Test
    fun tracksMultipleReferencesTrashOnlyMissingAndOrphanRemnants() = runBlocking {
        val multi = stored("multi.png", "multi-bytes")
        val trashOnly = stored("trash.png", "trash-bytes")
        val orphan = stored("orphan.png", "orphan-bytes")
        val missingUuid = "${Uuid.random()}.jpg"

        val (_, notes) = app.folder(
            "Projets",
            "Active" to "![A]($multi)\n\n![B]($multi)\n\n![Introuvable]($missingUuid)",
            "Supprimee" to "![Corbeille]($trashOnly)",
        )
        // Move "Supprimee" to Trash
        app.noteRepository.deleteNote(notes.single { it.title == "Supprimee" }.id)

        val lib = app.noteFiles.gallery.library(null, null, "")
        val byName = lib.files.associateBy { it.storedName }

        val multiFile = assertNotNull(byName[multi])
        assertEquals(1, multiFile.noteCount)
        assertEquals(2, multiFile.referenceCount)
        assertEquals(0, multiFile.trashNoteCount)
        assertFalse(multiFile.isUnused)
        assertFalse(multiFile.isBroken)
        assertFalse(multiFile.canDeleteRemnant)

        val missingFile = assertNotNull(byName[missingUuid])
        assertEquals(1, missingFile.noteCount)
        assertFalse(missingFile.isLocal)
        assertTrue(missingFile.isMissing)
        assertTrue(missingFile.isBroken)
        assertFalse(missingFile.canInsertIntoNote)

        val trashFile = assertNotNull(byName[trashOnly])
        assertEquals(0, trashFile.noteCount)
        assertEquals(1, trashFile.trashNoteCount)
        assertTrue(trashFile.isUnused)
        assertFalse(trashFile.isOrphan)
        assertFalse(trashFile.canDeleteRemnant, "Trash-referenced file must not be deleted as an orphan")

        val orphanFile = assertNotNull(byName[orphan])
        assertEquals(0, orphanFile.noteCount)
        assertEquals(0, orphanFile.trashNoteCount)
        assertTrue(orphanFile.isUnused)
        assertTrue(orphanFile.isOrphan)
        assertTrue(orphanFile.canDeleteRemnant)

        // Verify diagnostic tags match accurately
        val state = NoteFilesGalleryState(load = { lib }, legend = MutableStateFlow(""))
        state.open()
        assertEquals(setOf(trashOnly, orphan), state.files.filter(GalleryTag.Unused::holdsFor).map { it.storedName }.toSet())
        assertEquals(setOf(missingUuid), state.files.filter(GalleryTag.Corrupted::holdsFor).map { it.storedName }.toSet())
        state.tags = state.tags.toggled(GalleryTag.Unused)
        assertEquals(setOf(trashOnly, orphan), state.shown().map { it.storedName }.toSet())

        // Picker must still list ONLY the healthy live local file
        val picker = assertNotNull(app.noteFiles.gallery.filesFor(null, null, ""))
        assertEquals(listOf(multi), picker.files.map { it.storedName })

        // Deleting the orphan locally removes it and keeps trash-only intact
        assertTrue(app.noteFiles.deleteLocalPlainRemnant(orphan))
        assertFalse(app.noteFiles.deleteLocalPlainRemnant(trashOnly))
        val after = app.noteFiles.gallery.library(null, null, "")
        assertFalse(after.files.any { it.storedName == orphan })
        assertTrue(after.files.any { it.storedName == trashOnly })
    }

    @Test
    fun detectsCorruptedSealedFilesSealedRemnantsAndHidesLockedContainers() = runBlocking {
        val vault = checkNotNull(app.vault)
        val openId = app.noteRepository.createContainer("Ouvert")
        vault.encrypt(openId, "secret-pass".toCharArray())
        val openUuid = checkNotNull(app.database.sealedDao().container(openId)).uuid

        val lockedId = app.noteRepository.createContainer("Ferme")
        vault.encrypt(lockedId, "other-pass".toCharArray())

        val healthy = stored("ok.png", "healthy-image", NotePlace.Container(openId))
        val corrupted = stored("bad.jpg", "will-be-corrupted", NotePlace.Container(openId))
        val sealedOrphan = stored("orphan.png", "sealed-orphan", NotePlace.Container(openId))
        val lockedFile = stored("locked.png", "locked-secret", NotePlace.Container(lockedId))

        app.noteRepository.createNote(NotePlace.Container(openId), "Divers", "![Ok]($healthy)\n\n![Casse]($corrupted)", Uuid.random().toString())
        app.noteRepository.createNote(NotePlace.Container(lockedId), "Secret", "![Locked]($lockedFile)", Uuid.random().toString())
        assertTrue(vault.lock(lockedId))

        // Corrupt the local .nfile of `corrupted`
        val sealedFiles = checkNotNull(vault.sealedFiles)
        val badUuid = checkNotNull(uuidPartOf(corrupted))
        val badPath = sealedFiles.sealedFileOf(openUuid, badUuid)
        sealedFiles.openedSink(badPath).apply {
            write(ByteArray(64) { 0x55 }, 0, 64)
            putInPlace()
        }

        val lib = app.noteFiles.gallery.library(null, null, "")
        val byUuid = lib.files.associateBy { uuidPartOf(it.storedName) }

        val okEntry = assertNotNull(byUuid[uuidPartOf(healthy)])
        assertFalse(okEntry.isCorrupted)
        assertEquals(1, okEntry.noteCount)

        val badEntry = assertNotNull(byUuid[badUuid])
        assertTrue(badEntry.isCorrupted)
        assertTrue(badEntry.isBroken)
        assertEquals(1, badEntry.noteCount)
        assertFalse(badEntry.canInsertIntoNote)

        val orphanEntry = assertNotNull(byUuid[uuidPartOf(sealedOrphan)])
        assertEquals(0, orphanEntry.noteCount)
        assertTrue(orphanEntry.isUnused)
        assertTrue(orphanEntry.canDeleteRemnant)

        // Nothing from the locked container may ever leak
        assertFalse(uuidPartOf(lockedFile) in byUuid)

        // Deleting the sealed remnant succeeds while keeping the corrupted referenced file untouched
        assertTrue(vault.deleteLocalSealedRemnant(openUuid, checkNotNull(uuidPartOf(sealedOrphan))))
        assertFalse(vault.deleteLocalSealedRemnant(openUuid, badUuid))
        val after = app.noteFiles.gallery.library(null, null, "")
        assertFalse(after.files.any { uuidPartOf(it.storedName) == uuidPartOf(sealedOrphan) })
        assertTrue(after.files.any { uuidPartOf(it.storedName) == badUuid })
    }

    @Test
    fun detectsOnlineOnlyDriveRemnantsAndDriveDuplicatesIncludingResidualPlainCopies() = runBlocking {
        val vault = checkNotNull(app.vault)
        val openId = app.noteRepository.createContainer("Coffre")
        vault.encrypt(openId, "vault-pass".toCharArray())
        val openUuid = checkNotNull(app.database.sealedDao().container(openId)).uuid
        val sealedFolderId = "drive-sealed-folder-1"
        app.database.sealedDao().upsertSealedSync(
            SealedSyncEntity(kind = SEALED_CONTAINER, uuid = openUuid, containerUuid = openUuid, fileId = sealedFolderId, accountKey = "")
        )

        val onlineOnlyPlain = "${Uuid.random()}.mp4"
        val dupPlain = stored("dup.png", "dup-bytes")
        val driveRemnantPlain = "${Uuid.random()}.pdf"
        val sealedImg = stored("divers.jpg", "sealed-divers-bytes", NotePlace.Container(openId))
        val sealedUuid = checkNotNull(uuidPartOf(sealedImg))

        app.folder("Notes", "NoteA" to "![Video]($onlineOnlyPlain)\n\n![Dup]($dupPlain)")
        app.noteRepository.createNote(NotePlace.Container(openId), "Divers", "![Img]($sealedImg)", Uuid.random().toString())

        val t1 = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        val t2 = Instant.fromEpochMilliseconds(1_700_000_010_000L)
        val driveFiles = listOf(
            DriveFile(
                id = "df-online",
                name = onlineOnlyPlain,
                parents = listOf("att-folder"),
                trashed = false,
                revision = "1",
                createdTime = t1,
                modifiedTime = t1,
                size = 50_000_000L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to onlineOnlyPlain),
            ),
            DriveFile(
                id = "df-dup-1",
                name = dupPlain,
                parents = listOf("att-folder"),
                trashed = false,
                revision = "1",
                createdTime = t1,
                modifiedTime = t1,
                size = 9L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to dupPlain),
            ),
            DriveFile(
                id = "df-dup-2",
                name = dupPlain,
                parents = listOf("att-folder"),
                trashed = false,
                revision = "2",
                createdTime = t2,
                modifiedTime = t2,
                size = 9L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to dupPlain),
            ),
            DriveFile(
                id = "df-remnant",
                name = driveRemnantPlain,
                parents = listOf("att-folder"),
                trashed = false,
                revision = "1",
                createdTime = t1,
                modifiedTime = t1,
                size = 1234L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to driveRemnantPlain),
            ),
            // Two sealed Drive copies + one residual unencrypted Drive copy for the sealed image
            DriveFile(
                id = "df-sealed-old",
                name = "$sealedUuid.nfile",
                parents = listOf(sealedFolderId),
                trashed = false,
                revision = "1",
                createdTime = t1,
                modifiedTime = t1,
                size = 100L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_FILE, DRIVE_STORED_NAME to sealedUuid),
            ),
            DriveFile(
                id = "df-sealed-new",
                name = "$sealedUuid.nfile",
                parents = listOf(sealedFolderId),
                trashed = false,
                revision = "2",
                createdTime = t2,
                modifiedTime = t2,
                size = 100L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_SEALED_FILE, DRIVE_STORED_NAME to sealedUuid),
            ),
            DriveFile(
                id = "df-residual-plain",
                name = sealedImg,
                parents = listOf("att-folder"),
                trashed = false,
                revision = "1",
                createdTime = t1,
                modifiedTime = t1,
                size = 19L,
                appProperties = mapOf(DRIVE_KIND to DRIVE_KIND_ATTACHMENT, DRIVE_STORED_NAME to sealedImg),
            ),
        )
        app.database.driveDao().upsertRemoteFiles(driveFiles.map { it.toRemoteEntity("") })

        val lib = app.noteFiles.gallery.library(null, null, "")
        val byName = lib.files.associateBy { it.storedName }

        val onlineEntry = assertNotNull(byName[onlineOnlyPlain])
        assertTrue(onlineEntry.isOnlineOnly)
        assertFalse(onlineEntry.isLocal)
        assertEquals(1, onlineEntry.driveCopyCount)
        assertEquals(1, onlineEntry.noteCount)

        val dupEntry = assertNotNull(byName[dupPlain])
        assertEquals(2, dupEntry.driveCopyCount)
        assertTrue(dupEntry.hasDriveDuplicates)
        assertTrue(dupEntry.canCleanDriveDuplicates)

        val remnantEntry = assertNotNull(byName[driveRemnantPlain])
        assertFalse(remnantEntry.isLocal)
        assertEquals(0, remnantEntry.noteCount)
        assertEquals(1, remnantEntry.driveCopyCount)
        assertTrue(remnantEntry.isUnused)
        assertTrue(remnantEntry.canDeleteRemnant)
        assertEquals(listOf("df-remnant"), remnantEntry.driveFileIds)

        val sealedEntry = assertNotNull(byName[sealedImg])
        assertTrue(sealedEntry.isSealed)
        assertEquals(2, sealedEntry.driveCopyCount)
        assertEquals(1, sealedEntry.residualPlainDriveCopyCount)
        assertEquals(3, sealedEntry.totalDriveCopies)
        assertTrue(sealedEntry.hasDriveDuplicates)
        assertEquals(listOf("df-residual-plain"), sealedEntry.residualPlainDriveFileIds)

        // Residual plain Drive copy belonging to the sealed file must NOT appear duplicated on the plain side
        assertEquals(1, lib.files.count { uuidPartOf(it.storedName) == sealedUuid })
    }

    @Test
    fun tracksWhiteboardNoteeboardAndBoardImagesAsUsedAndAllowsDeletingTrueOrphanBoards() = runBlocking {
        val usedBoard = stored("schema.noteeboard", """{"version":1,"id":"schema","elements":[]}""")
        val standaloneBoard = stored("canvas.noteeboard", """{"version":1,"id":"canvas","elements":[]}""")
        val boardImage = stored("croquis.png", "board-image-bytes")
        val orphanBoard = stored("abandoned.noteeboard", """{"version":1,"id":"orphan","elements":[]}""")

        val boardContent = """
            ```board Mon schéma {file=$usedBoard}
            - ![Croquis]($boardImage)
            ```
        """.trimIndent()
        val standaloneContent = """
            ```board-canvas {file=$standaloneBoard}
            ```
        """.trimIndent()
        app.folder("Projets", "Tableau" to boardContent, "Canvas Solo" to standaloneContent)

        val lib = app.noteFiles.gallery.library(null, null, "")
        val byName = lib.files.associateBy { it.storedName }

        val usedBoardEntry = assertNotNull(byName[usedBoard])
        assertEquals(1, usedBoardEntry.noteCount)
        assertEquals(listOf("Tableau"), usedBoardEntry.notes.map { it.title })
        assertTrue("Mon schéma" in usedBoardEntry.legends)
        assertFalse(usedBoardEntry.isUnused)
        assertFalse(usedBoardEntry.canDeleteRemnant)
        assertFalse(usedBoardEntry.canInsertIntoNote)

        val standaloneEntry = assertNotNull(byName[standaloneBoard])
        assertEquals(1, standaloneEntry.noteCount)
        assertEquals(listOf("Canvas Solo"), standaloneEntry.notes.map { it.title })
        assertTrue("Canvas Solo" in standaloneEntry.legends)
        assertFalse(standaloneEntry.isUnused)
        assertFalse(standaloneEntry.canDeleteRemnant)

        val boardImgEntry = assertNotNull(byName[boardImage])
        assertEquals(1, boardImgEntry.noteCount)
        assertEquals(listOf("Tableau"), boardImgEntry.notes.map { it.title })
        assertTrue("Croquis" in boardImgEntry.legends)
        assertFalse(boardImgEntry.isUnused)
        assertTrue(boardImgEntry.canInsertIntoNote)

        val orphanBoardEntry = assertNotNull(byName[orphanBoard])
        assertEquals(0, orphanBoardEntry.noteCount)
        assertTrue(orphanBoardEntry.isUnused)
        assertTrue(orphanBoardEntry.canDeleteRemnant)

        // Picker keeps raw .noteeboard files out while allowing images used inside whiteboards
        val picker = assertNotNull(app.noteFiles.gallery.filesFor(null, null, ""))
        assertEquals(listOf(boardImage), picker.files.map { it.storedName })

        // True orphan .noteeboard deletes cleanly; used .noteeboard stays protected
        assertTrue(app.noteFiles.deleteLocalPlainRemnant(orphanBoard))
        assertFalse(app.noteFiles.deleteLocalPlainRemnant(usedBoard))
        assertFalse(app.noteFiles.deleteLocalPlainRemnant(standaloneBoard))
        val after = app.noteFiles.gallery.library(null, null, "")
        assertFalse(after.files.any { it.storedName == orphanBoard })
        assertTrue(after.files.any { it.storedName == usedBoard })
        assertTrue(after.files.any { it.storedName == standaloneBoard })
    }
}
