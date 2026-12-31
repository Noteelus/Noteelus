package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FileStorageManagerTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()
    private val fileStorageManager = FileStorageManagerImpl()

    // Keeps the tests away from the real application data folder
    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        assertTrue(fileStorageManager.getStoragePath().startsWith(home.path))
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    private fun filesUnderHome() = home.walkTopDown().filter { it.isFile }.toList()

    @Test
    fun loss12_twoFilesWithOneNameKeepTheirOwnContent() = runTest {
        val first = fileStorageManager.saveFile("photo.png", byteArrayOf(1))
        val second = fileStorageManager.saveFile("photo.png", byteArrayOf(2))

        assertNotEquals(first, second)
        assertContentEquals(byteArrayOf(1), fileStorageManager.readFile(first))
        assertContentEquals(byteArrayOf(2), fileStorageManager.readFile(second))
    }

    @Test
    fun loss13_noFileNameLeadsOutOfTheStorageFolder() = runTest {
        val storageFolder = File(fileStorageManager.getStoragePath()).canonicalFile
        val fileNames = listOf(
            "../outside.txt",
            "../../outside.txt",
            "../../../../../../../../outside.txt",
            "/outside.txt",
            "${home.path}/outside.txt",
            "..",
            ".",
            "",
            "sub/folder/file.txt",
            "..\\..\\outside.txt",
            "C:\\outside.txt",
            "name\u0000.txt",
            "a".repeat(5_000) + ".txt",
            "name.with/../slash",
            "file.",
            ".hidden",
            "database/$NOTEE_DATABASE_NAME",
            "../Noteelus/database/$NOTEE_DATABASE_NAME",
            NOTEE_DATABASE_NAME,
        )

        fileNames.forEach { fileName ->
            val data = fileName.encodeToByteArray()

            val file = File(fileStorageManager.saveFile(fileName, data)).canonicalFile

            assertEquals(storageFolder, file.parentFile, "For '$fileName'")
            assertContentEquals(data, file.readBytes(), "For '$fileName'")
        }
        assertEquals(fileNames.size, filesUnderHome().size)
        assertTrue(filesUnderHome().all { it.canonicalFile.parentFile == storageFolder })
    }

    // A file from Drive goes to the disk as it comes, never held whole, and is in place once whole
    @Test
    fun aStreamedFileLandsWhole() = runTest {
        val data = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }
        val name = "49920eb6-6357-4d78-baa9-cfd32945879a.mp4"
        val path = fileStorageManager.saveFileNamed(name, io.ktor.utils.io.ByteReadChannel(data))
        assertContentEquals(data, File(path).readBytes())
        assertEquals(listOf(name), filesUnderHome().map { it.name })
    }

    // A file going up to Drive is read a piece at a time, never whole
    @Test
    fun aFileIsReadAPieceAtATime() = runTest {
        val name = "49920eb6-6357-4d78-baa9-cfd32945879a.mp4"
        val data = ByteArray(1000) { (it % 251).toByte() }
        val path = fileStorageManager.saveFileNamed(name, data)
        assertEquals(1000L, fileStorageManager.fileSize(path))
        assertContentEquals(data.copyOfRange(0, 400), fileStorageManager.readPiece(path, 0, 400))
        assertContentEquals(data.copyOfRange(800, 1000), fileStorageManager.readPiece(path, 800, 400))
        assertEquals(null, fileStorageManager.fileSize("${fileStorageManager.getStoragePath()}/absent.mp4"))
        assertEquals(null, fileStorageManager.readPiece("${home.path}/../outside.mp4", 0, 10))
    }

    // A stream shorter or longer than the size Drive gave is thrown away, and the file there stays
    @Test
    fun aStreamOfAnotherSizeIsThrownAway() = runTest {
        val name = "49920eb6-6357-4d78-baa9-cfd32945879a.mp4"
        fileStorageManager.saveFileNamed(name, byteArrayOf(7))
        for (size in listOf(999L, 1001L)) {
            val failure = runCatching { fileStorageManager.saveFileNamed(name, io.ktor.utils.io.ByteReadChannel(ByteArray(1000)), size) }.exceptionOrNull()
            assertTrue(failure is WrongSizeException, "$failure")
        }
        assertEquals(listOf(name), filesUnderHome().map { it.name })
        assertContentEquals(byteArrayOf(7), fileStorageManager.readFile("${fileStorageManager.getStoragePath()}/$name"))
        fileStorageManager.saveFileNamed(name, io.ktor.utils.io.ByteReadChannel(ByteArray(1000)), 1000L)
        assertEquals(1000L, File(fileStorageManager.getStoragePath(), name).length())
    }

    // A stream cut in the middle leaves the file as it was, and nothing written aside
    @Test
    fun aStreamCutInTheMiddleLeavesNothingHalfWritten() = runTest {
        val name = "49920eb6-6357-4d78-baa9-cfd32945879a.mp4"
        val cut = io.ktor.utils.io.ByteChannel()
        cut.writeFully(ByteArray(1000) { 1 })
        cut.flush()
        cut.cancel(java.io.IOException("the network went"))
        assertTrue(runCatching { fileStorageManager.saveFileNamed(name, cut) }.isFailure)
        assertEquals(emptyList(), filesUnderHome())
    }

    @Test
    fun cancellingStreamedWriteLeavesNoPartOrFinalFile() = runTest {
        val name = "49920eb6-6357-4d78-baa9-cfd32945879b.mkv"
        val channel = io.ktor.utils.io.ByteChannel(autoFlush = true)
        channel.writeFully(ByteArray(128 * 1024) { 2 })
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        coroutineScope {
            val job = launch(Dispatchers.Default) {
                started.complete(Unit)
                fileStorageManager.saveFileNamed(name, channel)
            }
            started.await()
            kotlinx.coroutines.delay(50)
            job.cancel()
            job.join()
        }
        assertEquals(emptyList(), filesUnderHome())
    }

    @Test
    fun aPlainExtensionIsKept() {
        assertTrue(storageFileName("photo.PNG").endsWith(".PNG"))
        assertTrue(storageFileName("archive.tar.gz").endsWith(".gz"))
    }

    @Test
    fun anythingElseInTheNameIsDropped() {
        listOf("no extension", "a.b/c", "a.b c", "a.", "a.\u00e9t\u00e9", "a." + "x".repeat(17)).forEach { fileName ->
            assertFalse('.' in storageFileName(fileName), "For '$fileName'")
        }
    }

    // A disk that cannot move atomically, as some network or FAT ones: the file is still put in
    // place, with a plain replace
    @Test
    fun withoutAnAtomicMoveTheFileIsStillPutInPlace() {
        val folder = createTempDirectory().toFile()
        val part = File(folder, "a.png.part").apply { writeBytes(byteArrayOf(4, 5)) }
        val target = File(folder, "a.png").apply { writeBytes(byteArrayOf(1)) }
        val tried = mutableListOf<List<java.nio.file.CopyOption>>()
        moveIntoPlace(part.toPath(), target.toPath()) { from, to, options ->
            tried += options.toList()
            if (java.nio.file.StandardCopyOption.ATOMIC_MOVE in options) throw java.nio.file.AtomicMoveNotSupportedException(from.toString(), to.toString(), "no")
            java.nio.file.Files.move(from, to, *options)
        }
        assertEquals(2, tried.size)
        assertEquals(listOf<java.nio.file.CopyOption>(java.nio.file.StandardCopyOption.REPLACE_EXISTING), tried[1])
        assertContentEquals(byteArrayOf(4, 5), target.readBytes())
        assertFalse(part.exists())
        folder.deleteRecursively()
    }

    @Test
    fun siblingPrefixDirectoryOutsideAppStorageIsRejectedAndConcurrentSavesDoNotCollide() = runTest {
        val storageDir = File(fileStorageManager.getStoragePath()).canonicalFile
        val evilSiblingDir = File("${storageDir.path}-evil").apply { mkdirs() }
        val evilFile = File(evilSiblingDir, "secret.txt").apply { writeText("do-not-read") }
        try {
            assertFalse(fileStorageManager.fileExists(evilFile.path))
            assertEquals(null, fileStorageManager.readFile(evilFile.path))
            assertEquals(null, fileStorageManager.fileSize(evilFile.path))
            assertEquals(null, fileStorageManager.readPiece(evilFile.path, 0, 10))
            assertFalse(fileStorageManager.deleteFile(evilFile.path))
            assertTrue(evilFile.exists(), "Sibling prefix file outside storage must never be deleted")
        } finally {
            evilSiblingDir.deleteRecursively()
        }

        val name = "49920eb6-6357-4d78-baa9-cfd32945879b.bin"
        val payloadA = ByteArray(4096) { 0x11 }
        val payloadB = ByteArray(4096) { 0x22 }
        coroutineScope {
            (1..8).map { i ->
                async(Dispatchers.IO) {
                    val bytes = if (i % 2 == 0) payloadA else payloadB
                    fileStorageManager.saveFileNamed(name, bytes)
                }
            }.awaitAll()
        }
        val written = File(storageDir, name).readBytes()
        assertTrue(written.contentEquals(payloadA) || written.contentEquals(payloadB))
        assertTrue(filesUnderHome().none { it.name.endsWith(".part") })
    }
}
