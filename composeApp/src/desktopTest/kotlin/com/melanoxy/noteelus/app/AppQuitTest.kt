package com.melanoxy.noteelus.app

import androidx.room3.Room
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.drive.UnavailableDriveAuth
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.core.platform.MemoryNoteeKeyStore
import com.melanoxy.noteelus.data.notes.repository.noteRepository.AUTOSAVE_DEBOUNCE_MILLIS
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

// Cmd+Q, the Dock's Quit and a kill end the app with its window still open: only the shutdown hook
// that main() installs saves then. NoteSaveOnExitTest runs that hook itself, so only this test sees
// main() leave it out. The app runs from main() in a JVM of its own, with a home of its own, and
// quits right after the text is typed, long before the autosave. A few seconds a test
class AppQuitTest {

    private val home = createTempDirectory().toFile()
    private lateinit var app: Process
    private lateinit var appOutputReader: Thread
    private val appOutput = CopyOnWriteArrayList<String>()

    @AfterTest
    fun cleanUp() {
        if (::app.isInitialized && app.isAlive) {
            app.destroyForcibly().waitFor(10, TimeUnit.SECONDS)
        }
        home.deleteRecursively()
    }

    @Test
    fun quittingSavesTheOpenNote() {
        startApp("exit")

        assertSavedOnTheWayOut()
    }

    // The app a test starts never reads the owner's keychain nor his Drive sign-in: on a Mac where
    // he signed in, macOS would ask him to let this JVM read his Google account's item. It is told
    // so on its command line, refuses to start without it, and its graph keeps every key in memory
    @Test
    fun theAppATestStartsKeepsOutOfTheKeychainAndOfDrive() {
        startApp("exit")
        assertTrue(app.waitFor(60, TimeUnit.SECONDS), "The app did not end:\n${output()}")
        appOutputReader.join(5_000)

        assertEquals(MemoryNoteeKeyStore::class.java.name, valueSaid("KEYS"))
        assertEquals(UnavailableDriveAuth::class.java.name, valueSaid("DRIVE"))
        assertEquals("memory", valueSaid("LOCK"))
    }

    // destroy sends SIGTERM on macOS and Linux
    @Test
    fun aKillSavesTheOpenNote() {
        startApp("wait")
        waitForLine("READY")

        app.destroy()

        assertSavedOnTheWayOut()
    }

    private fun startApp(quit: String) {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val processBuilder = ProcessBuilder(
            java,
            "-Duser.home=${home.path}",
            "-Dapple.awt.UIElement=true", // no Dock icon while it runs
            // As the tests' own JVM (composeApp/build.gradle.kts): no Drive, no keychain, a lock in memory
            "-D$DRIVE_SWITCH=off",
            "-D$KEY_STORE_SWITCH=memory",
            "-D$LOCK_STORE_SWITCH=memory",
            "-cp", System.getProperty("java.class.path"),
            QuittingApp::class.java.name,
            quit,
        ).redirectErrorStream(true)
        // Where the app keeps its data on Windows
        processBuilder.environment()["APPDATA"] = home.path
        app = processBuilder.start()
        // Read all along: a full pipe would stop the app
        appOutputReader = thread(isDaemon = true) {
            app.inputStream.bufferedReader().forEachLine { appOutput += it }
        }
    }

    // Looks often: the autosave runs half a second after the key
    private fun waitForLine(line: String) {
        repeat(6_000) {
            if (line in appOutput) return
            if (!app.isAlive) fail("The app ended before it said $line:\n${output()}")
            Thread.sleep(10)
        }
        fail("The app never said $line:\n${output()}")
    }

    private fun assertSavedOnTheWayOut() {
        assertTrue(app.waitFor(60, TimeUnit.SECONDS), "The app did not end:\n${output()}")
        appOutputReader.join(5_000)
        val databaseFile = File(valueSaid("DATABASE"))
        assertTrue(databaseFile.canonicalFile.startsWith(home.canonicalFile), "$databaseFile is outside of $home")
        val noteId = valueSaid("OPEN").toLong()
        val editedAt = valueSaid("EDITED").toLong()

        val note = readNote(databaseFile, noteId)

        assertNotNull(note, "Note $noteId is not in the database:\n${output()}")
        assertEquals(TEXT_TYPED_BEFORE_QUITTING, note.content, "The text typed before quitting was lost:\n${output()}")
        // The autosave saves that long after the key at the earliest: a save before was made on the way out
        val savedAfter = note.updatedInstant.toEpochMilliseconds() - editedAt
        assertTrue(savedAfter < AUTOSAVE_DEBOUNCE_MILLIS, "Saved $savedAfter ms after the key, by the autosave:\n${output()}")
    }

    private fun valueSaid(name: String): String {
        val line = appOutput.firstOrNull { it.startsWith("$name ") } ?: fail("The app never said $name:\n${output()}")
        return line.removePrefix("$name ")
    }

    // Once the app has ended, as the app opens it
    private fun readNote(databaseFile: File, noteId: Long): NoteEntity? {
        val database = Room.databaseBuilder<NoteeDatabase>(name = databaseFile.path).buildNoteeDatabase()
        try {
            return runBlocking { database.noteDao().getNoteById(noteId).first() }
        } finally {
            database.close()
        }
    }

    private fun output() = appOutput.joinToString("\n")
}
