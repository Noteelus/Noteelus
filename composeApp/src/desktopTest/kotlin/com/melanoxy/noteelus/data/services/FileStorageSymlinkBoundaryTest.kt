package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileStorageSymlinkBoundaryTest {

    private var rootA: File = createTempDirectory("noteelus-fsm-a").toFile()
    private var rootB: File = createTempDirectory("noteelus-fsm-b").toFile()
    private var outsideDir: File = createTempDirectory("noteelus-fsm-outside").toFile()
    private val fileStorageManager = FileStorageManagerImpl()

    @BeforeTest
    fun setUp() {
        appDataDirectoryOverride = rootA
    }

    @AfterTest
    fun tearDown() {
        appDataDirectoryOverride = null
        rootA.deleteRecursively()
        rootB.deleteRecursively()
        outsideDir.deleteRecursively()
    }

    @Test
    fun symlinksPointingOutsideBaseDirAreRejectedInFileExistsAndBatchScan() = runTest {
        val outsideSecret = File(outsideDir, "secret.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val realStored = File(fileStorageManager.saveFileNamed("real.jpg", byteArrayOf(4, 5, 6)))
        val realTemp = File(fileStorageManager.saveTempFile("temp_real.jpg", byteArrayOf(7, 8, 9)))

        val storageEscapeLink = File(rootA, "escape_storage.jpg").toPath()
        Files.createSymbolicLink(storageEscapeLink, outsideSecret.toPath())

        val tempEscapeLink = File(fileStorageManager.getTempStoragePath(), "escape_temp.jpg").toPath()
        Files.createSymbolicLink(tempEscapeLink, outsideSecret.toPath())

        val validInternalLink = File(rootA, "alias_real.jpg").toPath()
        Files.createSymbolicLink(validInternalLink, realStored.toPath())

        val brokenLink = File(rootA, "broken.jpg").toPath()
        Files.createSymbolicLink(brokenLink, File(rootA, "does_not_exist.jpg").toPath())

        // Direct checks reject escaping & broken symlinks, accept valid internal file/symlink
        assertFalse(fileStorageManager.fileExists(storageEscapeLink.toString()))
        assertEquals(null, fileStorageManager.readFile(storageEscapeLink.toString()))
        assertEquals(null, fileStorageManager.fileSize(storageEscapeLink.toString()))
        assertFalse(fileStorageManager.deleteFile(storageEscapeLink.toString()))
        assertTrue(outsideSecret.exists(), "Target outside baseDir must remain untouched")

        assertFalse(fileStorageManager.tempFileExists("escape_temp.jpg"))
        assertFalse(fileStorageManager.fileExists(tempEscapeLink.toString()))
        assertFalse(fileStorageManager.fileExists(brokenLink.toString()))

        assertTrue(fileStorageManager.fileExists(realStored.path))
        assertTrue(fileStorageManager.fileExists(validInternalLink.toString()))
        assertTrue(fileStorageManager.tempFileExists(realTemp.name))

        // Batch directory scan must match fileExists/tempFileExists security guarantees
        val (storageNames, tempNames) = fileStorageManager.existingStorageAndTempFileNames()
        assertFalse("escape_storage.jpg" in storageNames, "Escaping symlink leaked into storageNames")
        assertFalse("broken.jpg" in storageNames, "Broken symlink leaked into storageNames")
        assertTrue("real.jpg" in storageNames)
        assertTrue("alias_real.jpg" in storageNames)

        assertFalse("escape_temp.jpg" in tempNames, "Escaping temp symlink leaked into tempNames")
        assertTrue("temp_real.jpg" in tempNames)

        // And so must the look at some names alone, which leaves neither folder
        val folderName = File(rootA, "a folder").apply { mkdirs() }.name
        val (storedAmong, tempAmong) = fileStorageManager.existingStorageAndTempFileNames(
            setOf(
                "real.jpg", "alias_real.jpg", "escape_storage.jpg", "broken.jpg", "temp_real.jpg", "escape_temp.jpg", "absent.jpg",
                folderName, "", ".", "..", "../${outsideDir.name}/secret.jpg", outsideSecret.path, "nul\u0000.jpg",
            )
        )
        assertEquals(setOf("real.jpg", "alias_real.jpg"), storedAmong)
        assertEquals(setOf("temp_real.jpg"), tempAmong)
    }

    @Test
    fun canonicalBaseCacheTracksDynamicBaseDirectoryChanges() = runTest {
        val fileInA = fileStorageManager.saveFileNamed("only_in_a.jpg", byteArrayOf(1))
        assertTrue(fileStorageManager.fileExists(fileInA))
        assertTrue("only_in_a.jpg" in fileStorageManager.existingStorageAndTempFileNames().first)

        // Switch base directory on the same FileStorageManagerImpl instance
        appDataDirectoryOverride = rootB
        val fileInB = fileStorageManager.saveFileNamed("only_in_b.jpg", byteArrayOf(2))

        // File in rootA is now outside rootB and must be rejected!
        assertFalse(fileStorageManager.fileExists(fileInA))
        assertEquals(null, fileStorageManager.readFile(fileInA))
        assertTrue(fileStorageManager.fileExists(fileInB))
        val (namesInB, _) = fileStorageManager.existingStorageAndTempFileNames()
        assertTrue("only_in_b.jpg" in namesInB)
        assertFalse("only_in_a.jpg" in namesInB)
    }
}
