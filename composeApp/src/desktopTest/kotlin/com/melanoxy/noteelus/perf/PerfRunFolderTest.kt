package com.melanoxy.noteelus.perf

import com.melanoxy.noteelus.data.demo.DemoContent
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.appDataDirectory
import com.melanoxy.noteelus.data.services.appDataDirectoryOverride
import com.melanoxy.noteelus.di.DRIVE_SWITCH
import com.melanoxy.noteelus.di.KEY_STORE_SWITCH
import com.melanoxy.noteelus.di.initKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Noteelus --perf-run makes its notes as a first launch does, in a folder of its own: run here with
// a home of its own, where the app's real data folder would be made if the run ever reached it
class PerfRunFolderTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()
    private val switches = listOf(DRIVE_SWITCH, LOCK_STORE_SWITCH, KEY_STORE_SWITCH)
    private val switchesBefore = switches.associateWith { System.getProperty(it) }
    private val overrideBefore = appDataDirectoryOverride

    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        // The tests' own JVM is started with Drive off and the keys in memory (build.gradle.kts):
        // taken away here, so that the run is seen to set them itself, as in the app
        switches.forEach(System::clearProperty)
    }

    @AfterTest
    fun restore() {
        System.setProperty("user.home", realHome)
        switchesBefore.forEach { (name, value) -> if (value == null) System.clearProperty(name) else System.setProperty(name, value) }
        appDataDirectoryOverride = overrideBefore
        home.deleteRecursively()
    }

    @Test
    fun theDemoNotesOfARunGoToItsOwnFolder() {
        val folder = preparePerfRunFolder()
        try {
            assertEquals("off", System.getProperty(DRIVE_SWITCH))
            assertEquals("memory", System.getProperty(LOCK_STORE_SWITCH))
            assertEquals("memory", System.getProperty(KEY_STORE_SWITCH))
            assertTrue(appDataDirectory().startsWith(folder), "the data folder is ${appDataDirectory()}")
            assertTrue(databaseFile().startsWith(folder), "the database is ${databaseFile()}")

            // What main() does next on the run's first launch: Koin, and the demo notes
            initKoin()
            val koin = KoinPlatform.getKoin()
            try {
                assertTrue(runBlocking { DemoContent.createOnFirstLaunch(true, koin.get(), koin.get()) })
                assertTrue(runBlocking { koin.get<NoteRepository>().getNotesTreeFlow().first().containers.isNotEmpty() })
                assertTrue(databaseFile().exists())
            } finally {
                runCatching { koin.getOrNull<CoroutineScope>()?.cancel() }
                runCatching { koin.getOrNull<NoteeDatabase>()?.close() }
                stopKoin()
            }
            listOf("Library/Application Support/Noteelus", ".local/share/Noteelus").forEach { realFolder ->
                assertFalse(File(home, realFolder).exists(), "the perf run made the real data folder ~/$realFolder")
            }
        } finally {
            folder.deleteRecursively()
        }
    }
}
