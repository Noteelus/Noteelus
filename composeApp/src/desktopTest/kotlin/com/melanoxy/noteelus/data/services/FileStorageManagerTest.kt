package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.utils.NOTEE_DATABASE_NAME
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
}
