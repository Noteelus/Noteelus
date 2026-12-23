package com.melanoxy.noteelus.data.repository.userPreferencesRepository

import com.melanoxy.noteelus.core.common.FileDeviceSettings
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// « Animer les GIF », kept out of the database: on at first, then as last written, after the app
// starts again, in a properties file of the computer that a damaged copy never breaks
class DeviceSettingsTest {

    private val database = inMemoryNoteeDatabase()
    private val folder = Files.createTempDirectory("device-settings").toFile()
    private val file = File(folder, "settings.properties")

    @AfterTest
    fun close() {
        database.close()
        folder.deleteRecursively()
    }

    @Test
    fun gifsAnimateUntilTheSwitchIsTurnedOffWhichLastsAcrossLaunches() = runTest {
        val first = UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(file))
        assertEquals(true, first.animateGifsFlow.value)
        first.setAnimateGifs(false)
        assertEquals(false, first.animateGifsFlow.value)
        // The app started again reads it from the file
        assertEquals(false, UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(file)).animateGifsFlow.value)
        first.setAnimateGifs(true)
        assertEquals(true, UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(file)).animateGifsFlow.value)
    }

    @Test
    fun aDamagedFileIsAsIfEmpty() {
        file.writeText("animateGifs=peut-être\n\u0000\u0001")
        assertNull(FileDeviceSettings(file).boolean("animateGifs"))
        FileDeviceSettings(file).setBoolean("animateGifs", false)
        assertEquals(false, FileDeviceSettings(file).boolean("animateGifs"))
    }

    // A folder that cannot be written: the switch still turns for this run, and nothing is thrown
    @Test
    fun aFileThatCannotBeWrittenStopsNothing() = runTest {
        // A file where the folder should be
        val blocked = File(folder, "pas-un-dossier").apply { writeText("x") }
        val repository = UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(File(blocked, "settings.properties")))
        assertEquals(true, repository.animateGifsFlow.value)
        repository.setAnimateGifs(false)
        assertEquals(false, repository.animateGifsFlow.value)
        // And a folder in the file's place
        val asFolder = File(folder, "settings-dossier").apply { mkdirs() }
        val second = FileDeviceSettings(asFolder)
        assertNull(second.boolean("animateGifs"))
        second.setBoolean("animateGifs", false)
        assertEquals(false, second.boolean("animateGifs"))
    }

    // Each write replaces the file whole, through a copy beside it that does not stay; what else
    // the file held is kept
    @Test
    fun aWriteReplacesTheFileWholeAndKeepsWhatElseItHeld() {
        file.writeText("autre=true\nanimateGifs=true\n")
        FileDeviceSettings(file).setBoolean("animateGifs", false)
        assertEquals(listOf("settings.properties"), folder.list().orEmpty().toList())
        val read = FileDeviceSettings(file)
        assertEquals(false, read.boolean("animateGifs"))
        assertEquals(true, read.boolean("autre"))
        assertNull(read.boolean("absent"))
    }

    // The file is never written in place, where a crash half way would leave half of it: a file
    // that cannot be opened to write is replaced all the same, by the copy written beside it
    @Test
    fun theFileIsReplacedNotWrittenInPlace() {
        // Windows lets nothing take the place of a file marked read-only
        if (System.getProperty("os.name").lowercase().contains("win")) return
        file.writeText("animateGifs=true\n")
        assertEquals(true, file.setReadOnly())
        FileDeviceSettings(file).setBoolean("animateGifs", false)
        assertEquals(false, FileDeviceSettings(file).boolean("animateGifs"))
        assertEquals(listOf("settings.properties"), folder.list().orEmpty().toList())
    }

    @Test
    fun aTestsRepositoryKeepsItInMemory() = runTest {
        val repository = UserPreferencesRepositoryImp(database.userPreferencesDao())
        repository.setAnimateGifs(false)
        assertEquals(false, repository.animateGifsFlow.value)
        assertEquals(true, UserPreferencesRepositoryImp(database.userPreferencesDao()).animateGifsFlow.value)
    }

    @Test
    fun paneLineSpacingPersistsAcrossLaunchesAndClampsToRange() = runTest {
        val first = UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(file))
        assertEquals(1.0f, first.paneLineSpacingFlow.value)
        first.setPaneLineSpacing(1.6f)
        assertEquals(1.6f, first.paneLineSpacingFlow.value)
        assertEquals(1.6f, UserPreferencesRepositoryImp(database.userPreferencesDao(), FileDeviceSettings(file)).paneLineSpacingFlow.value)

        first.setPaneLineSpacing(Float.NaN)
        assertEquals(1.6f, first.paneLineSpacingFlow.value)

        first.setPaneLineSpacing(3.5f)
        assertEquals(2.0f, first.paneLineSpacingFlow.value)
        first.setPaneLineSpacing(0.4f)
        assertEquals(1.0f, first.paneLineSpacingFlow.value)
    }

    @Test
    fun longAndStringSettingsPersistAcrossLaunches() {
        val settings = FileDeviceSettings(file)
        assertNull(settings.long("update.lastCheckMillis"))
        assertNull(settings.string("update.dismissedVersion"))

        settings.setLong("update.lastCheckMillis", 1_796_000_000_000L)
        settings.setString("update.dismissedVersion", "1.0.71")

        val reloaded = FileDeviceSettings(file)
        assertEquals(1_796_000_000_000L, reloaded.long("update.lastCheckMillis"))
        assertEquals("1.0.71", reloaded.string("update.dismissedVersion"))
    }

    @Test
    fun batchFlushesOnceAndSkipsUnchangedValues() {
        var flushes = 0
        val settings = FileDeviceSettings(file) { flushes++ }

        settings.batch {
            setString("a", "one")
            setInt("b", 42)
            setBoolean("c", true)
            setFloat("d", 1.5f)
        }
        assertEquals(1, flushes)

        // Repeating the same values inside or outside batch should not flush to disk
        settings.batch {
            setString("a", "one")
            setInt("b", 42)
            setBoolean("c", true)
            setFloat("d", 1.5f)
        }
        settings.setString("a", "one")
        assertEquals(1, flushes)

        val reloaded = FileDeviceSettings(file)
        assertEquals("one", reloaded.string("a"))
        assertEquals(42, reloaded.int("b"))
        assertEquals(true, reloaded.boolean("c"))
        assertEquals(1.5f, reloaded.float("d"))
    }
}
