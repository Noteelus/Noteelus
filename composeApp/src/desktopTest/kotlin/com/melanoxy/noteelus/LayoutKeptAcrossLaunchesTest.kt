package com.melanoxy.noteelus

import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.di.DRIVE_SWITCH
import com.melanoxy.noteelus.di.KEY_STORE_SWITCH
import com.melanoxy.noteelus.ui.window.MIN_WINDOW_HEIGHT
import com.melanoxy.noteelus.ui.window.MIN_WINDOW_WIDTH
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// The layout the app is left in is the one it opens in, through a real close and a real launch of
// the app from main(), in a JVM of its own with a home of its own: each mode, each by one of the
// three ways out a test can take (the red button, Cmd+Q, a kill). The first launch of a new home
// opens on the rendered pane alone, on « Bienvenue ». A real window shows a few seconds each launch
class LayoutKeptAcrossLaunchesTest {

    private val home = createTempDirectory().toFile()
    private var app: Process? = null

    @AfterTest
    fun cleanUp() {
        app?.takeIf { it.isAlive }?.destroyForcibly()?.waitFor(10, TimeUnit.SECONDS)
        home.deleteRecursively()
    }

    @Test
    fun aNewInstallationOpensOnThePaneAloneThenMinimalIsKeptThroughTheRedButton() {
        val first = launch(LayoutMode.Minimal, "close")
        assertEquals("Rendered", first.value("mode"))
        assertEquals("Bienvenue", first.value("note"))

        val second = launch(null, "exit")
        assertEquals("Minimal", second.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), second.value("window"))
    }

    @Test
    fun avanceWithItsExplorerAndItsSplitIsKeptThroughCmdQ() {
        launch(LayoutMode.Advanced, "exit")

        val second = launch(null, "exit")
        assertEquals("Advanced", second.value("mode"))
        assertEquals("true", second.value("explorer"))
        assertEquals(ReopeningApp.ADVANCED_SPLIT, second.value("split").toFloat(), 0.001f)
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), second.value("window"))
    }

    // Minimal first, so that the pane alone is not the default found again
    @Test
    fun thePaneAloneIsKeptThroughAKill() {
        launch(LayoutMode.Minimal, "exit")
        launch(LayoutMode.Rendered, "wait")

        val second = launch(null, "exit")
        assertEquals("Rendered", second.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Rendered).text(), second.value("window"))
    }

    // The layout's line damaged, a mode that does not exist, its window kept far from every screen
    // and smaller than the smallest: the app opens all the same, on the pane alone as a new
    // installation, its window on a screen and large enough to be used
    @Test
    fun aDamagedLayoutStillOpensAWindowOnAScreen() {
        val first = launch(LayoutMode.Minimal, "exit")
        BundledSQLiteDriver().open(first.database).use { connection ->
            connection.execSQL(
                "UPDATE userPreferences SET isEditorStartInMinimalistMode = 42, " +
                    "uniqueId = 'split=NaN;;=;window2=-99999,-99999,5,5;window9=1;window0=12'"
            )
        }

        val second = launch(null, "exit")
        assertEquals("Rendered", second.value("mode"))
        assertEquals("true", second.value("onScreen"), second.line)
        val (width, height) = second.value("window").split(",").map { it.toInt() }.drop(2)
        assertEquals(MIN_WINDOW_WIDTH to MIN_WINDOW_HEIGHT, width to height)
    }

    private fun com.melanoxy.noteelus.data.local.domain.model.WindowBounds.text() = "$x,$y,$width,$height"

    // What the app said it opened in, once it has ended the way it was told
    private class Opened(val line: String, val database: String) {
        fun value(name: String): String =
            line.split(" ").firstOrNull { it.startsWith("$name=") }?.removePrefix("$name=") ?: fail("No $name in $line")
    }

    private fun launch(goTo: LayoutMode?, quit: String): Opened {
        val output = CopyOnWriteArrayList<String>()
        val java = File(System.getProperty("java.home"), "bin/java").path
        val processBuilder = ProcessBuilder(
            java,
            "-Duser.home=${home.path}",
            "-Dapple.awt.UIElement=true", // no Dock icon while it runs
            "-D$DRIVE_SWITCH=off",
            "-D$KEY_STORE_SWITCH=memory",
            "-D$LOCK_STORE_SWITCH=memory",
            "-cp", System.getProperty("java.class.path"),
            ReopeningApp::class.java.name,
            goTo?.name ?: "-",
            quit,
        ).redirectErrorStream(true)
        processBuilder.environment()["APPDATA"] = home.path
        val process = processBuilder.start().also { app = it }
        val reader = thread(isDaemon = true) { process.inputStream.bufferedReader().forEachLine { output += it } }
        if (quit == "wait") {
            var waited = 0
            while ("READY" !in output && waited++ < 600) {
                if (!process.isAlive) fail("The app ended before it said READY:\n${output.joinToString("\n")}")
                Thread.sleep(100)
            }
            assertTrue("READY" in output, "The app never said READY:\n${output.joinToString("\n")}")
            process.destroy() // SIGTERM on macOS and Linux
        }
        assertTrue(process.waitFor(90, TimeUnit.SECONDS), "The app did not end:\n${output.joinToString("\n")}")
        reader.join(5_000)
        val all = output.joinToString("\n")
        if (goTo != null) assertTrue(output.any { it == "LEFT mode=${goTo.name}" }, "The app did not go to $goTo:\n$all")
        return Opened(
            line = output.firstOrNull { it.startsWith("OPENED ") } ?: fail("The app never said what it opened in:\n$all"),
            database = output.first { it.startsWith("DATABASE ") }.removePrefix("DATABASE "),
        )
    }
}
