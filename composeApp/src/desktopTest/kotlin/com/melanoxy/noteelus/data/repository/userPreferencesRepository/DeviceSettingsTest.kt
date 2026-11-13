package com.melanoxy.noteelus.data.repository.userPreferencesRepository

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

    @Test
    fun aTestsRepositoryKeepsItInMemory() = runTest {
        val repository = UserPreferencesRepositoryImp(database.userPreferencesDao())
        repository.setAnimateGifs(false)
        assertEquals(false, repository.animateGifsFlow.value)
        assertEquals(true, UserPreferencesRepositoryImp(database.userPreferencesDao()).animateGifsFlow.value)
    }
}
