package com.melanoxy.noteelus.app

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.drive.DriveAuth
import com.melanoxy.noteelus.core.database.dao.FolderDao
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.main
import kotlinx.coroutines.runBlocking
import org.koin.mp.KoinPlatform
import java.awt.EventQueue
import java.awt.Window
import java.io.File
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlin.time.Clock

const val TEXT_TYPED_BEFORE_QUITTING = "typed just before quitting"

// The desktop app as it runs, from main(), with a note open and text in it that the autosave has
// not saved yet. AppQuitTest starts it in a JVM of its own, then it ends one way:
//   exit : System.exit at once, off the Swing main thread, as Cmd+Q and the Dock's Quit do
//   wait : it says READY and waits for the test to kill it
object QuittingApp {

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            run(args.single())
        } catch (throwable: Throwable) {
            // The window would keep the JVM alive
            throwable.printStackTrace()
            exitProcess(3)
        }
    }

    private fun run(quit: String) {
        // Nor the owner's keychain and Drive sign-in: without the switches the app would read his
        // items as it starts, and macOS would ask him for them
        check(System.getProperty(DRIVE_SWITCH) == "off" && System.getProperty(KEY_STORE_SWITCH) == "memory" &&
            System.getProperty(LOCK_STORE_SWITCH) == "memory") {
            "Started without -D$DRIVE_SWITCH=off -D$KEY_STORE_SWITCH=memory -D$LOCK_STORE_SWITCH=memory"
        }
        // The test gives it a home of its own: nothing may reach the real app data folder
        check(databaseFile().startsWith(File(System.getProperty("user.home")))) {
            "The database would be ${databaseFile()}, outside of the test's home"
        }
        println("DATABASE ${databaseFile().absolutePath}")

        thread(name = "app") { com.melanoxy.noteelus.main(emptyArray()) }
        waitUntil("the window shows") { Window.getWindows().any { it.isShowing } }
        val koin = KoinPlatform.getKoin()
        // Where the graph keeps its keys, by the classes' names: never what a key holds
        println("KEYS ${koin.get<NoteeKeyStore>()::class.java.name}")
        println("DRIVE ${koin.get<DriveAuth>()::class.java.name}")
        println("LOCK ${if (koin.get<AppLock>().keepsItsPasswordInMemoryOnly) "memory" else "device"}")
        val noteEditorSession = koin.get<NoteRepository>().noteEditorSession
        // A new home opens on the rendered pane alone, with no editor on the screen: what is typed
        // is saved on the way out all the same
        check(koin.get<NoteeManager>().layoutModeStateFlow.value == LayoutMode.Rendered) { "Not on the pane alone" }

        val noteId = runBlocking {
            val folderId = koin.get<FolderDao>().upsert(FolderEntity(name = "Folder"))
            val noteId = koin.get<NoteDao>().upsert(NoteEntity(folderId = folderId, title = "Note", content = "text"))
            noteEditorSession.openNote(noteId)
            noteId
        }
        val open = noteEditorSession.editorStateFlow.value
        check(open.noteId == noteId && open.savedText == "text") { "Note $noteId did not open: $open" }
        println("OPEN $noteId")

        // Read before the key: the autosave cannot save before this time and its delay
        val editedAt = Clock.System.now().toEpochMilliseconds()
        noteEditorSession.edit(open.bufferId) {
            TextFieldValue(TEXT_TYPED_BEFORE_QUITTING, TextRange(TEXT_TYPED_BEFORE_QUITTING.length))
        }
        check(noteEditorSession.editorStateFlow.value.savedText != TEXT_TYPED_BEFORE_QUITTING)
        println("EDITED $editedAt")

        when (quit) {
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
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(600) {
            if (condition()) return
            Thread.sleep(100)
        }
        error("Timed out waiting until $what")
    }
}
