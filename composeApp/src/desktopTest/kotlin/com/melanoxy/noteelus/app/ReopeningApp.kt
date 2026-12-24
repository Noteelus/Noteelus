package com.melanoxy.noteelus.app

import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.database.model.WindowBounds
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.app.window.screenBounds
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.main
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.mp.KoinPlatform
import java.awt.EventQueue
import java.awt.Window
import java.awt.event.WindowEvent
import java.io.File
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.system.exitProcess

// The desktop app as it runs, from main(), for LayoutKeptAcrossLaunchesTest. It says the layout it
// opened in, then, when asked, goes to another one with a window the user gave it, and ends one way:
//   close : the window's red button, as the user clicks it
//   exit  : System.exit at once, off the Swing main thread, as Cmd+Q and the Dock's Quit do
//   wait  : it says READY and waits for the test to kill it
// Arguments: the mode to go to (or -), then the way to end, then « asis » to go to the mode as the
// orange button does, the window left alone. Else the window is given a place and size in the new
// mode, and Avancé with its explorer open and its split moved
object ReopeningApp {

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            run(LayoutMode.entries.firstOrNull { it.name == args[0] }, args[1], asIs = args.getOrNull(2) == "asis")
        } catch (throwable: Throwable) {
            throwable.printStackTrace()
            exitProcess(3)
        }
    }

    // The window a test gives the app when it is in a mode, which the next launch must find. The app
    // has one window for the three layouts: of the sizes given, the last is the one kept. Three
    // different ones, so that a launch that opens at a size of another layout is seen
    fun boundsFor(mode: LayoutMode) = when (mode) {
        LayoutMode.Minimal -> WindowBounds(140, 120, 520, 640)
        LayoutMode.Advanced -> WindowBounds(90, 100, 1000, 700)
        LayoutMode.Rendered -> WindowBounds(160, 130, 720, 660)
    }
    const val ADVANCED_SPLIT = 0.6f

    private fun run(goTo: LayoutMode?, quit: String, asIs: Boolean) {
        check(System.getProperty(DRIVE_SWITCH) == "off" && System.getProperty(KEY_STORE_SWITCH) == "memory" &&
            System.getProperty(LOCK_STORE_SWITCH) == "memory") {
            "Started without -D$DRIVE_SWITCH=off -D$KEY_STORE_SWITCH=memory -D$LOCK_STORE_SWITCH=memory"
        }
        check(databaseFile().startsWith(File(System.getProperty("user.home")))) {
            "The database would be ${databaseFile()}, outside of the test's home"
        }
        println("DATABASE ${databaseFile().absolutePath}")

        thread(name = "app") { com.melanoxy.noteelus.main(emptyArray()) }
        waitUntil("the window shows") { Window.getWindows().any { it.isShowing } }
        val window = Window.getWindows().first { it.isShowing }
        val koin = KoinPlatform.getKoin()
        val noteeManager = koin.get<NoteeManager>()
        check(noteeManager.isLayoutRestored) { "The window opened before the layout was read" }
        val session = koin.get<NoteRepository>().noteEditorSession
        // A first launch opens « Bienvenue » once the demo is made
        waitUntil("a note is open") { session.editorStateFlow.value.noteId != null }
        Thread.sleep(300)
        val bounds = window.bounds
        val noteId = session.editorStateFlow.value.noteId!!
        val title = runBlocking { koin.get<NoteDao>().getNoteById(noteId).first()?.title }
        println(
            "OPENED mode=${noteeManager.layoutModeStateFlow.value} explorer=${noteeManager.isExplorerOpenStateFlow.value} " +
                "split=${noteeManager.splitPositionStateFlow.value} window=${bounds.x},${bounds.y},${bounds.width},${bounds.height} " +
                "onScreen=${screenBounds().any { it.intersects(java.awt.Rectangle(bounds.x, bounds.y, bounds.width, 28)) }} " +
                "note=$title"
        )

        if (goTo != null) {
            SwingUtilities.invokeAndWait {
                noteeManager.setLayoutMode(goTo)
                if (goTo == LayoutMode.Advanced) {
                    noteeManager.setExplorerOpen(true)
                    noteeManager.setSplitPosition(ADVANCED_SPLIT)
                }
            }
            if (asIs) {
                // Only the switch, as the orange button makes it: the window is as it was
                Thread.sleep(600)
                val now = window.bounds
                println("SWITCHED window=${now.x},${now.y},${now.width},${now.height}")
            } else {
                // A window given in the new mode once the switch has settled, as the user would drag it
                Thread.sleep(300)
                val wanted = boundsFor(goTo)
                SwingUtilities.invokeAndWait { window.setBounds(wanted.x, wanted.y, wanted.width, wanted.height) }
                waitUntil("the window given in $goTo is followed") { noteeManager.windowBoundsStateFlow.value == wanted }
            }
            println("LEFT mode=$goTo")
        }

        when (quit) {
            "close" -> SwingUtilities.invokeLater { window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING)) }
            "exit" -> {
                check(!EventQueue.isDispatchThread())
                exitProcess(0)
            }
            "wait" -> {
                println("READY")
                Thread.sleep(30_000)
                error("Still not killed after 30 s")
            }
            else -> error("No way to quit called $quit")
        }
        Thread.sleep(30_000)
        error("Still open 30 s after the red button")
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            if (condition()) return
            Thread.sleep(100)
        }
        error("Timed out waiting until $what")
    }
}
