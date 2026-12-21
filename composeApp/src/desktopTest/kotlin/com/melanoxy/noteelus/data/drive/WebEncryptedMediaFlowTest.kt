package com.melanoxy.noteelus.data.drive

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.melanoxy.noteelus.data.cipher.CipherSuite
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.PortableAesGcm
import com.melanoxy.noteelus.data.cipher.pbkdf2HmacSha256
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.InMemoryFileSystem
import com.melanoxy.noteelus.data.services.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.services.addRamPictures
import com.melanoxy.noteelus.data.services.storageFileName
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.SealedFiles
import com.melanoxy.noteelus.data.vault.addSealedPictures
import com.melanoxy.noteelus.data.vault.uuidPartOf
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
        assertEquals(com.melanoxy.noteelus.data.vault.VaultAnswer.Done, answer)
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
    fun probeRemoteAutoRepairsBrokenDriveSealedCopyFromHealthyLocalAndFetchTempRecoversTrashedValidCopy() = runBlocking {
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

        // Corrupt the Drive copy's ciphertext (keep valid NEF1 header & exact same byte length,
        // simulating a Drive copy sealed under an old/wrong key while Desktop's local copy stays healthy).
        val remoteCopy = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        val goodBytes = checkNotNull(remoteCopy.bytes).copyOf()
        val wrongKeyBytes = goodBytes.copyOf()
        wrongKeyBytes[wrongKeyBytes.lastIndex] = (wrongKeyBytes.last().toInt() xor 0xFF).toByte()
        remoteCopy.bytes = wrongKeyBytes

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
        assertEquals(com.melanoxy.noteelus.data.vault.VaultAnswer.Done, webVault.unlock(webBox.id, CONTAINER_PASSWORD.toCharArray()))
        val webNote = webDb.driveDao().allNotes().single { it.deletedAt == null }
        webRepo.noteEditorSession.openNote(webNote.id)
        var openTries = 0
        while (webRepo.noteEditorSession.editorStateFlow.value.noteId != webNote.id && openTries++ < 50) {
            delay(20)
        }
        assertEquals(webNote.id, webRepo.noteEditorSession.editorStateFlow.value.noteId)
        // Ensure no unencrypted fallback copy exists in Attachments/ on Drive
        drive.ofKind(DRIVE_KIND_ATTACHMENT).forEach { it.explicitlyTrashed = true }

        // 1. Web fetchTemp must reject the wrong-key Drive copy cleanly and mark it Failed
        webSync.fetchTempAttachments(setOf(imgStored))
        var tries = 0
        while (webSync.tempTransfers.value[imgStored] != AttachmentTransfer.Failed && tries++ < 80) {
            delay(25)
        }
        assertEquals(AttachmentTransfer.Failed, webSync.tempTransfers.value[imgStored])
        assertNull(webVault.shownPathOf(webBox.uuid, imgStored))

        // 2. Desktop runs probeRemoteDamagedSealedFiles: detects Drive copy is unreadable under
        //    current key while Desktop's local .nfile is healthy, auto-uploads healthy copy & trashes stale copy.
        var repairedRemote = 0
        val remainingDamaged = desktop.sync.probeRemoteDamagedSealedFiles(
            containerUuid = boxUuid,
            onRemoteRepaired = { repairedRemote += it },
        )
        assertTrue(remainingDamaged.isEmpty(), "Expected Drive copy to be auto-repaired from healthy local copy")
        assertEquals(1, repairedRemote)
        assertTrue(remoteCopy.explicitlyTrashed, "Broken stale Drive copy should be moved to Drive Trash")
        val repairedLive = drive.ofKind(DRIVE_KIND_SEALED_FILE).single { !it.explicitlyTrashed && it.appProperties[DRIVE_STORED_NAME] == imgUuid }
        assertTrue(repairedLive.id != remoteCopy.id)

        // 3. Web retries fetchTemp: downloads the repaired copy and decrypts exact PNG bytes
        webSync.fetchTempAttachments(setOf(imgStored))
        tries = 0
        while (webVault.shownPathOf(webBox.uuid, imgStored) == null && tries++ < 80) {
            delay(25)
        }
        val shown = assertNotNull(webVault.shownPathOf(webBox.uuid, imgStored))
        assertContentEquals(pngBytes, assertNotNull(webVault.openPicture(shown)))

        // 4. Also verify Drive Trash fallback in fetchTemp: if the valid copy is trashed and only a
        //    wrong-key copy is live, fetchTemp finds & restores the valid trashed copy automatically.
        webSync.clearTempAttachments(clearAll = true)
        tries = 0
        while (webSealedFiles.sealedFileUuids(webBox.uuid).isNotEmpty() && tries++ < 50) {
            delay(20)
        }
        repairedLive.explicitlyTrashed = true
        remoteCopy.explicitlyTrashed = false
        drive.expireChangeTokens()
        webSync.syncFilesNow()
        webSync.fetchTempAttachments(setOf(imgStored))
        tries = 0
        while (webVault.shownPathOf(webBox.uuid, imgStored) == null && tries++ < 80) {
            delay(25)
        }
        val restoredShown = assertNotNull(webVault.shownPathOf(webBox.uuid, imgStored))
        assertContentEquals(pngBytes, assertNotNull(webVault.openPicture(restoredShown)))
        assertFalse(repairedLive.explicitlyTrashed, "Valid copy found in Drive Trash should be restored")
    }
}
