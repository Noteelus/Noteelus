package com.melanoxy.noteelus

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.data.local.dao.FolderDao
import com.melanoxy.noteelus.data.local.dao.NoteDao
import com.melanoxy.noteelus.data.local.database.databaseFile
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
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
        // The test gives it a home of its own: nothing may reach the real app data folder
        check(databaseFile().startsWith(File(System.getProperty("user.home")))) {
            "The database would be ${databaseFile()}, outside of the test's home"
        }
        println("DATABASE ${databaseFile().absolutePath}")

        thread(name = "app") { com.melanoxy.noteelus.main(emptyArray()) }
        waitUntil("the window shows") { Window.getWindows().any { it.isShowing } }
        val koin = KoinPlatform.getKoin()
        val noteEditorSession = koin.get<NoteRepository>().noteEditorSession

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
