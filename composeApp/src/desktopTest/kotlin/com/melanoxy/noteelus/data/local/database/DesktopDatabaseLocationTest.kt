package com.melanoxy.noteelus.data.local.database

import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.provideDatabaseBuilder
import com.melanoxy.noteelus.core.platform.FileStorageManagerImpl
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.core.common.NOTEE_DATABASE_NAME
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DesktopDatabaseLocationTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()

    // Keeps the tests away from the real application data folder
    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        assertTrue(FileStorageManagerImpl().getStoragePath().startsWith(home.path))
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun theDatabaseIsWrittenInTheAppDataFolder() = runTest {
        val database = provideDatabaseBuilder().buildNoteeDatabase()
        database.folderDao().upsert(FolderEntity(name = "Kept"))
        assertEquals(1, database.folderDao().getAllFoldersFlow().first().size)
        database.close()

        assertTrue(databaseFile().isFile)
        assertTrue(databaseFile().startsWith(FileStorageManagerImpl().getStoragePath()))
    }

    @Test
    fun anAttachmentNamedLikeTheDatabaseLandsElsewhere() = runTest {
        val attachmentPath = FileStorageManagerImpl().saveFile(NOTEE_DATABASE_NAME, ByteArray(1))

        assertNotEquals(databaseFile(), File(attachmentPath))
    }
}
