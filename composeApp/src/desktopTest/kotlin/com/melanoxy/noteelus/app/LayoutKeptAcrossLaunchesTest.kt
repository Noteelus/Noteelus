package com.melanoxy.noteelus.app

import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.app.window.MIN_WINDOW_HEIGHT
import com.melanoxy.noteelus.app.window.MIN_WINDOW_WIDTH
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
        assertEquals("false", second.value("explorer"))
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

    // Avancé and the pane alone are one window: Avancé at its size, to the pane alone by the orange
    // button (the window is not moved nor resized), and left there, through the red button: the app
    // opens on the pane alone in the very window Avancé had (the owner, 14 November)
    @Test
    fun avanceAndThePaneAloneAreOneWindowThroughTheRedButton() {
        launch(LayoutMode.Advanced, "exit")

        val second = launch(LayoutMode.Rendered, "close", asIs = true)
        assertEquals("Advanced", second.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), second.value("window"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), second.switchedWindow)

        val third = launch(null, "exit")
        assertEquals("Rendered", third.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), third.value("window"))
    }

    // The same the other way, and through a kill: Avancé had its size, then the pane alone is left at
    // another one; Avancé, back by the orange button, is in the pane alone's window, not its old one
    @Test
    fun thePaneAloneThenAvanceIsOneWindowThroughAKill() {
        launch(LayoutMode.Advanced, "exit")
        launch(LayoutMode.Rendered, "exit") // the pane alone's window is now the shared one
        val second = launch(LayoutMode.Advanced, "wait", asIs = true)
        assertEquals("Rendered", second.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Rendered).text(), second.value("window"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Rendered).text(), second.switchedWindow)

        val third = launch(null, "exit")
        assertEquals("Advanced", third.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Rendered).text(), third.value("window"))
    }

    // Minimal is the same window: Minimal was left at a size some day, then Avancé at another; to
    // Minimal by a switch that leaves the window alone, and left there, through the red button: the app
    // opens in Minimal in the very window Avancé had, not the one Minimal had (the owner, 14 November:
    // « l'utilisateur règle qu'une taille d'app »)
    @Test
    fun quitInMinimalTheAppOpensInTheWindowAvanceHad() {
        launch(LayoutMode.Minimal, "exit")
        launch(LayoutMode.Advanced, "exit")

        val third = launch(LayoutMode.Minimal, "close", asIs = true)
        assertEquals("Advanced", third.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), third.value("window"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), third.switchedWindow)

        val fourth = launch(null, "exit")
        assertEquals("Minimal", fourth.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Advanced).text(), fourth.value("window"))
    }

    // And the window the user gave in Minimal is what Avancé and the pane alone have, through a kill
    @Test
    fun aWindowGivenInMinimalIsTheOneAvanceAndThePaneAloneOpenWith() {
        launch(LayoutMode.Minimal, "exit")
        val second = launch(LayoutMode.Advanced, "wait", asIs = true)
        assertEquals("Minimal", second.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), second.value("window"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), second.switchedWindow)

        val third = launch(LayoutMode.Rendered, "close", asIs = true)
        assertEquals("Advanced", third.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), third.value("window"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), third.switchedWindow)

        val fourth = launch(null, "exit")
        assertEquals("Rendered", fourth.value("mode"))
        assertEquals(ReopeningApp.boundsFor(LayoutMode.Minimal).text(), fourth.value("window"))
    }

    // A line written when each layout had its window can hold one for each: the layout the app opens
    // in decides which the window is, and what the app writes on its way out holds that one only, so
    // the others never come back
    @Test
    fun anOldLineWithThreeWindowsOpensInTheWindowOfTheLayoutItOpensInAndDropsTheOthers() {
        val first = launch(LayoutMode.Minimal, "exit")
        val avance = ReopeningApp.boundsFor(LayoutMode.Advanced)
        val pane = ReopeningApp.boundsFor(LayoutMode.Rendered)
        val minimal = ReopeningApp.boundsFor(LayoutMode.Minimal)
        for ((mode, expected) in listOf(LayoutMode.Rendered to pane, LayoutMode.Advanced to avance, LayoutMode.Minimal to minimal)) {
            BundledSQLiteDriver().open(first.database).use { connection ->
                connection.execSQL(
                    "UPDATE userPreferences SET isEditorStartInMinimalistMode = ${mode.stored}, " +
                        "uniqueId = 'split=600;explorer=0;folded=0;window0=${avance.text()};window1=${minimal.text()};window2=${pane.text()}'"
                )
            }
            val opened = launch(null, "exit")
            assertEquals(mode.name, opened.value("mode"))
            assertEquals(expected.text(), opened.value("window"), "opening in $mode")
        }
        // The last launch opened in Minimal and wrote its window only: the pane alone, opened next,
        // has it, not the pane's old numbers
        BundledSQLiteDriver().open(first.database).use { connection ->
            connection.execSQL("UPDATE userPreferences SET isEditorStartInMinimalistMode = ${LayoutMode.Rendered.stored}")
        }
        val dropped = launch(null, "exit")
        assertEquals("Rendered", dropped.value("mode"))
        assertEquals(minimal.text(), dropped.value("window"))
    }

    private fun com.melanoxy.noteelus.core.database.model.WindowBounds.text() = "$x,$y,$width,$height"

    // What the app said it opened in, once it has ended the way it was told
    private class Opened(val line: String, val database: String, val switchedLine: String?) {
        fun value(name: String): String =
            line.split(" ").firstOrNull { it.startsWith("$name=") }?.removePrefix("$name=") ?: fail("No $name in $line")

        // The window after a switch of mode that left it alone
        val switchedWindow: String get() = switchedLine?.removePrefix("SWITCHED window=") ?: fail("The app never switched in $line")
    }

    private fun launch(goTo: LayoutMode?, quit: String, asIs: Boolean = false): Opened {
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
            if (asIs) "asis" else "-",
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
            switchedLine = output.firstOrNull { it.startsWith("SWITCHED ") },
        )
    }
}
