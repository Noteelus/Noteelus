package com.melanoxy.noteelus.data.drive

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.melanoxy.noteelus.core.crypto.CipherSuite
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.PortableAesGcm
import com.melanoxy.noteelus.core.crypto.pbkdf2HmacSha256
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_ATTACHMENT
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_FILE
import com.melanoxy.noteelus.core.drive.DRIVE_KIND_SEALED_POSTER
import com.melanoxy.noteelus.core.drive.DRIVE_SEALED_KEY_FP
import com.melanoxy.noteelus.core.drive.DRIVE_STORED_NAME
import com.melanoxy.noteelus.core.drive.DriveClient
import com.melanoxy.noteelus.core.drive.driveHttpClient
import com.melanoxy.noteelus.testing.core.FakeDrive
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.InMemoryFileSystem
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.addRamPictures
import com.melanoxy.noteelus.core.platform.storageFileName
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.addSealedPictures
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.testing.data.CONTAINER_PASSWORD
import com.melanoxy.noteelus.testing.data.SyncDevice
import com.melanoxy.noteelus.testing.data.encrypt
import com.melanoxy.noteelus.testing.data.lock
import com.melanoxy.noteelus.testing.data.ofKind
import com.melanoxy.noteelus.testing.data.unlock
import com.melanoxy.noteelus.testing.data.vaultHere
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.io.ByteArrayOutputStream
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebEncryptedMediaFlowTest {

    private val drive = FakeDrive()
    private val desktop = SyncDevice(drive)
    private val webScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val webDb = inMemoryNoteeDatabase()
    private val webFs = InMemoryFileSystem()

    private inner class WebRamStorage : FileStorageManager {
        private val root = "/noteelus"
        init { webFs.createDirectories(root.toPath()) }
        override fun getStoragePath(): String = root
        override suspend fun saveFile(fileName: String, data: ByteArray): String = saveFileNamed(storageFileName(fileName), data)
        override suspend fun saveFileNamed(fileName: String, data: ByteArray): String {
            val target = root.toPath() / fileName
            webFs.createDirectories(root.toPath())
            webFs.write(target) { write(data) }
            return target.toString()
        }
        override suspend fun readFile(filePath: String): ByteArray? = webFs.readBytesOrNull(filePath.toPath())
        override suspend fun fileSize(filePath: String): Long? = webFs.metadataOrNull(filePath.toPath())?.size
        override suspend fun deleteFile(filePath: String): Boolean {
            val p = filePath.toPath()
            if (!webFs.exists(p)) return false
            webFs.delete(p, mustExist = false)
            return true
        }
        override suspend fun fileExists(filePath: String): Boolean = webFs.exists(filePath.toPath())
        override fun appendToCrashLog(entry: String) {}
    }

    private fun samplePngBytes(width: Int = 32, height: Int = 24): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, (0xFF shl 24) or ((x * 7) shl 16) or ((y * 9) shl 8) or 0xAA)
            }
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }

    private fun sampleJpegBytes(width: Int = 32, height: Int = 24): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, ((x * 7) shl 16) or ((y * 9) shl 8) or 0x55)
            }
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "jpg", out)
        return out.toByteArray()
    }

    @AfterTest
    fun tearDown() {
        desktop.close()
        webScope.cancel()
        webDb.close()
    }

    @Test
    fun webEncryptedImagePosterAndVideoDecryptViaInMemoryFileSystemAndCoil() = runBlocking {
        val pngBytes = samplePngBytes()
        val posterJpg = sampleJpegBytes()
        val videoBytes = ByteArray(260_000) { ((it * 31 + 17) and 0xFF).toByte() }
        val imgStored = "11111111-2222-4333-8444-555555555501.png"
        val vidStored = "11111111-2222-4333-8444-555555555502.mp4"

        // Desktop creates an encrypted container with a PNG image, an MP4 video, and a sealed poster
        val boxId = desktop.container("Coffre")
        val noteId = desktop.noteIn(boxId, "Media", "![Photo]($imgStored)\n![Clip]($vidStored)\n")
        desktop.file(imgStored, pngBytes)
        desktop.file(vidStored, videoBytes)
        java.io.File(checkNotNull(desktop.dataFolder), imgStored).writeBytes(pngBytes)
        java.io.File(checkNotNull(desktop.dataFolder), vidStored).writeBytes(videoBytes)
        desktop.encrypt(boxId)
        val boxUuid = checkNotNull(desktop.database.sealedDao().container(boxId)).uuid
        desktop.vaultHere().filesDone(boxUuid)
        val sealedImg = imgStored
        val sealedVid = vidStored
        assertNotNull(desktop.vaultHere().saveSealedPoster(boxUuid, sealedVid, posterJpg, markDirty = true))
        desktop.syncedWithFiles()
        assertEquals(2, drive.ofKind(DRIVE_KIND_SEALED_FILE).size)
        assertEquals(1, drive.ofKind(DRIVE_KIND_SEALED_POSTER).size)

        // Web client with PortableAesGcm + InMemoryFileSystem + forceOnlineOnlyMedia = true
        val jvmSuite = checkNotNull(platformCipherSuite())
        val webSuite = CipherSuite(
            random = jvmSuite.random,
            aesGcm = PortableAesGcm,
            sha256 = jvmSuite.sha256,
            normalizer = jvmSuite.normalizer,
            suspendPbkdf2 = { pwd, salt, iters, len -> pbkdf2HmacSha256(jvmSuite.sha256, pwd, salt, iters, len) },
        )
        val webStorage = WebRamStorage()
        val webSealedFiles = SealedFiles(webStorage.getStoragePath(), fileSystem = webFs)
        val webVault = ContainerVault(
            cipher = ContainerCipher(webSuite, iterations = 1_000, leastIterations = 1_000),
            database = webDb,
            scope = webScope,
            files = webSealedFiles,
        )
        val webRepo = NoteRepositoryImp(
            webDb.folderDao(), webDb.noteDao(), webDb.explorerOrderDao(), webDb.trashDao(), webDb.containerDao(), webScope,
            autosaveDebounceMillis = 60_000, vault = webVault, spaceDao = webDb.spaceDao(),
        )
        val webAuth = FakeDriveAuth()
        val webSync = DriveSyncService(
            auth = webAuth,
            drive = DriveClient(driveHttpClient(drive.engine()), webAuth),
            dao = webDb.driveDao(),
            session = webRepo.noteEditorSession,
            scope = webScope,
            storage = webStorage,
            filesAfterNotes = false,
            vault = webVault,
            database = webDb,
            settlesAtUnlock = false,
            versionHistory = NoteVersionHistoryStore(webStorage),
            forceOnlineOnlyMedia = true,
        )

        // 1. Initial sync while container is LOCKED:
        // On Web (forceOnlineOnlyMedia=true), locked sync must NOT download sealed files into RAM.
        webSync.syncNow()
        webSync.syncFilesNow()
        val webBox = webDb.driveDao().allContainers().single { it.name == "Coffre" }
        assertTrue(webSealedFiles.sealedFileUuids(webBox.uuid).isEmpty(), "Locked Web sync must not download sealed files into RAM")

        // 2. Unlock on Web
        val answer = webVault.unlock(webBox.id, CONTAINER_PASSWORD.toCharArray())
        assertEquals(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Done, answer)
        webSync.syncFilesNow()
        assertTrue(webSealedFiles.sealedFileUuids(webBox.uuid).isEmpty())

        // 3. Open encrypted note on Web
        val webNote = webDb.driveDao().allNotes().single { it.deletedAt == null }
        webRepo.noteEditorSession.openNote(webNote.id)
        var tries = 0
        while (webRepo.noteEditorSession.editorStateFlow.value.noteId != webNote.id && tries++ < 50) {
            delay(20)
        }
        assertEquals(webNote.id, webRepo.noteEditorSession.editorStateFlow.value.noteId)

        // 4. Simulate note-open race: clearTempAttachments(clearAll = false) fired concurrently with fetchTempAttachments
        webSync.fetchTempAttachments(setOf(sealedImg))
        webSync.clearTempAttachments(clearAll = false)
        webSync.fetchTempAttachments(setOf(sealedVid))
        tries = 0
        while ((webVault.shownPathOf(webBox.uuid, sealedImg) == null || webVault.shownPathOf(webBox.uuid, sealedVid) == null) && tries++ < 100) {
            delay(30)
        }
        // Wait an extra beat to ensure clearTemp(keepNames) did not delete the newly fetched open-note files
        delay(100)
        // Background syncFilesNow must also keep tempSealedFiles intact while the note is open
        webSync.syncFilesNow()
        val imgShown = assertNotNull(webVault.shownPathOf(webBox.uuid, sealedImg), "Encrypted image not kept in RAM")
        val vidShown = assertNotNull(webVault.shownPathOf(webBox.uuid, sealedVid), "Encrypted video not kept in RAM")

        // 5. Verify ContainerVault.openPicture decrypts exact PNG bytes
        val openedPng = assertNotNull(webVault.openPicture(imgShown), "openPicture returned null for sealed PNG")
        assertContentEquals(pngBytes, openedPng)

        // 6. Verify Coil 3 ImageLoader with addSealedPictures + addRamPictures(webVault::isSealedPath) decodes BOTH
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE).components {
            addSealedPictures(webVault)
            addRamPictures(webVault::isSealedPath)
        }.build()
        val coilImgResult = loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(imgShown).build())
        val imgSuccess = assertIs<SuccessResult>(coilImgResult, "Coil failed to decode sealed PNG: $coilImgResult")
        assertEquals(32, imgSuccess.image.width)
        assertEquals(24, imgSuccess.image.height)

        val posterShown = assertNotNull(webVault.shownPosterPathOf(webBox.uuid, sealedVid))
        val coilPosterResult = loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(posterShown).build())
        val posterSuccess = assertIs<SuccessResult>(coilPosterResult, "Coil failed to decode sealed poster: $coilPosterResult")
        assertEquals(32, posterSuccess.image.width)

        // 7. Verify ContainerVault.openSealedFileReader streams exact video bytes in 512 KiB chunks
        val reader = assertNotNull(webVault.openSealedFileReader(vidShown), "openSealedFileReader returned null")
        try {
            assertEquals(videoBytes.size.toLong(), reader.size)
            val out = ByteArray(videoBytes.size)
            var off = 0
            while (off < out.size) {
                val n = reader.readAt(off.toLong(), out, off, minOf(524_286, out.size - off))
                assertTrue(n > 0)
                off += n
            }
            assertContentEquals(videoBytes, out)
        } finally {
            reader.close()
        }

        // 8. Verify clearTempAttachments(clearAll = true) (on lock) wipes all temp sealed files from RAM
        webSync.clearTempAttachments(clearAll = true)
        tries = 0
        while (webSealedFiles.sealedFileUuids(webBox.uuid).isNotEmpty() && tries++ < 50) {
            delay(20)
        }
        assertTrue(webSealedFiles.sealedFileUuids(webBox.uuid).isEmpty(), "clearAll=true must wipe sealed temp files on lock")
    }

    @Test
    fun syncAutoHealsWrongKeyFpAndLegacyBrokenDriveCopiesAndStampsValidLegacyInPlace() = runBlocking {
        val pngBytes = samplePngBytes()
        val imgStored = "25edbf74-4d6d-4234-a626-b12a130dcdac.jpg"
        val imgUuid = checkNotNull(uuidPartOf(imgStored))

        // Desktop creates an encrypted container with a healthy local sealed image and syncs it to Drive
        val boxId = desktop.container("Coffre")
        desktop.noteIn(boxId, "Divers", "![Photo]($imgStored)\n")
        desktop.file(imgStored, pngBytes)
        java.io.File(checkNotNull(desktop.dataFolder), imgStored).writeBytes(pngBytes)
        desktop.encrypt(boxId)
        val boxUuid = checkNotNull(desktop.database.sealedDao().container(boxId)).uuid
        desktop.vaultHere().filesDone(boxUuid)
        desktop.syncedWithFiles()

        val desktopFp = assertNotNull(desktop.vaultHere().keyFingerprintOf(boxUuid))
        val initialCopy = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !it.explicitlyTrashed && it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        assertEquals(desktopFp, initialCopy.appProperties[DRIVE_SEALED_KEY_FP], "Fresh uploads must stamp keyFp in Drive appProperties")

        // Set up Web client
        val jvmSuite = checkNotNull(platformCipherSuite())
        val webSuite = CipherSuite(
            random = jvmSuite.random,
            aesGcm = PortableAesGcm,
            sha256 = jvmSuite.sha256,
            normalizer = jvmSuite.normalizer,
            suspendPbkdf2 = { pwd, salt, iters, len -> pbkdf2HmacSha256(jvmSuite.sha256, pwd, salt, iters, len) },
        )
        val webStorage = WebRamStorage()
        val webSealedFiles = SealedFiles(webStorage.getStoragePath(), fileSystem = webFs)
        val webVault = ContainerVault(
            cipher = ContainerCipher(webSuite, iterations = 1_000, leastIterations = 1_000),
            database = webDb,
            scope = webScope,
            files = webSealedFiles,
        )
        val webRepo = NoteRepositoryImp(
            webDb.folderDao(), webDb.noteDao(), webDb.explorerOrderDao(), webDb.trashDao(), webDb.containerDao(), webScope,
            autosaveDebounceMillis = 60_000, vault = webVault, spaceDao = webDb.spaceDao(),
        )
        val webAuth = FakeDriveAuth()
        val webSync = DriveSyncService(
            auth = webAuth,
            drive = DriveClient(driveHttpClient(drive.engine()), webAuth),
            dao = webDb.driveDao(),
            session = webRepo.noteEditorSession,
            scope = webScope,
            storage = webStorage,
            filesAfterNotes = false,
            vault = webVault,
            database = webDb,
            settlesAtUnlock = false,
            versionHistory = NoteVersionHistoryStore(webStorage),
            forceOnlineOnlyMedia = true,
        )

        webSync.syncNow()
        val webBox = webDb.driveDao().allContainers().single { it.name == "Coffre" }
        assertEquals(com.melanoxy.noteelus.data.notes.vault.VaultAnswer.Done, webVault.unlock(webBox.id, CONTAINER_PASSWORD.toCharArray()))
        val webNote = webDb.driveDao().allNotes().single { it.deletedAt == null }
        webRepo.noteEditorSession.openNote(webNote.id)
        var openTries = 0
        while (webRepo.noteEditorSession.editorStateFlow.value.noteId != webNote.id && openTries++ < 50) {
            delay(20)
        }
        assertEquals(webNote.id, webRepo.noteEditorSession.editorStateFlow.value.noteId)
        drive.ofKind(DRIVE_KIND_ATTACHMENT).forEach { it.explicitlyTrashed = true }

        // Scenario A: Drive copy carries an old/wrong keyFp (e.g. from pre-merge old key).
        val goodBytes = checkNotNull(initialCopy.bytes).copyOf()
        val wrongKeyBytes = goodBytes.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 0xFF).toByte() }
        initialCopy.bytes = wrongKeyBytes
        initialCopy.appProperties[DRIVE_SEALED_KEY_FP] = "00000000deadbeef"
        drive.expireChangeTokens()

        // Web refuses the mismatched-keyFp copy cleanly
        webSync.syncFilesNow()
        webSync.fetchTempAttachments(setOf(imgStored))
        var tries = 0
        while (webSync.tempTransfers.value[imgStored] != AttachmentTransfer.Failed && tries++ < 80) {
            delay(25)
        }
        assertEquals(AttachmentTransfer.Failed, webSync.tempTransfers.value[imgStored])

        // Desktop runs normal sync (zero manual recovery action!) -> auto-replaces wrong-keyFp Drive copy
        desktop.syncedWithFiles()
        assertTrue(initialCopy.explicitlyTrashed, "Stale wrong-keyFp Drive copy must be trashed automatically")
        val repairedA = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !it.explicitlyTrashed && it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        assertTrue(repairedA.id != initialCopy.id)
        assertEquals(desktopFp, repairedA.appProperties[DRIVE_SEALED_KEY_FP])

        // Web fetches and opens the repaired image immediately
        webSync.fetchTempAttachments(setOf(imgStored))
        tries = 0
        while (webVault.shownPathOf(webBox.uuid, imgStored) == null && tries++ < 80) {
            delay(25)
        }
        assertContentEquals(pngBytes, assertNotNull(webVault.openPicture(assertNotNull(webVault.shownPathOf(webBox.uuid, imgStored)))))

        // Scenario B: Legacy untagged (no keyFp) Drive copy with broken/old-key ciphertext (exact real-world bug).
        webSync.clearTempAttachments(clearAll = true)
        tries = 0
        while (webSealedFiles.sealedFileUuids(webBox.uuid).isNotEmpty() && tries++ < 50) {
            delay(20)
        }
        repairedA.appProperties.remove(DRIVE_SEALED_KEY_FP)
        repairedA.bytes = wrongKeyBytes
        drive.expireChangeTokens()

        // Desktop normal sync Range-probes the untagged Drive file once, detects unreadable, auto-replaces & stamps keyFp
        desktop.syncedWithFiles()
        assertTrue(repairedA.explicitlyTrashed, "Broken legacy untagged Drive copy must be trashed automatically")
        val repairedB = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !it.explicitlyTrashed && it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        assertTrue(repairedB.id != repairedA.id)
        assertEquals(desktopFp, repairedB.appProperties[DRIVE_SEALED_KEY_FP])

        webSync.syncFilesNow()
        webSync.fetchTempAttachments(setOf(imgStored))
        tries = 0
        while (webVault.shownPathOf(webBox.uuid, imgStored) == null && tries++ < 80) {
            delay(25)
        }
        assertContentEquals(pngBytes, assertNotNull(webVault.openPicture(assertNotNull(webVault.shownPathOf(webBox.uuid, imgStored)))))

        // Scenario C: Legacy untagged VALID Drive copy -> Range-probed once and stamped in-place via PATCH (zero re-upload!).
        repairedB.appProperties.remove(DRIVE_SEALED_KEY_FP)
        drive.expireChangeTokens()
        val idBeforeStamp = repairedB.id
        desktop.syncedWithFiles()
        assertFalse(repairedB.explicitlyTrashed, "Valid legacy Drive copy must NOT be trashed or re-uploaded")
        val afterStamp = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !it.explicitlyTrashed && it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        assertEquals(idBeforeStamp, afterStamp.id, "Valid legacy copy must keep the same Drive file ID (in-place PATCH)")
        assertEquals(desktopFp, afterStamp.appProperties[DRIVE_SEALED_KEY_FP])
    }
}
