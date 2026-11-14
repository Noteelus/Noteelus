package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManagerImpl
import com.melanoxy.noteelus.data.services.storageFileName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The app's own launch, from initKoin, in a home of the test's: a line taken out, the app closed and
// opened again, its file is gone; a file named by no note before the launch goes too; a named one
// stays (docs/design/note-files.md)
class NoteFilesLaunchTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()

    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
        assertTrue(FileStorageManagerImpl().getStoragePath().startsWith(home.path))
    }

    @AfterTest
    fun restore() {
        quit()
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    private fun quit() {
        KoinPlatform.getKoinOrNull()?.run {
            getOrNull<CoroutineScope>()?.cancel()
            getOrNull<NoteeDatabase>()?.close()
        }
        stopKoin()
    }

    @Test
    fun aFileNoNoteNamesIsGoneOnceTheAppIsClosedAndOpenedAgain() = runBlocking {
        val folder = File(FileStorageManagerImpl().getStoragePath())
        val kept = storageFileName("garde.png")
        val taken = storageFileName("retire.png")

        initKoin()
        val repository = KoinPlatform.getKoin().get<NoteRepository>()
        val container = repository.createContainer("Travail")
        val noteId = repository.createNote(NotePlace.Container(container), "Note", "![a]($kept)\n![b]($taken)\n", "6b0d6f0e-5d55-4c3e-8a35-0c1f8a6e2b11")
        // Written once the note names them, as Drive brings a file
        File(folder, kept).writeBytes(byteArrayOf(1, 2, 3))
        File(folder, taken).writeBytes(byteArrayOf(4, 5, 6))
        val session = repository.noteEditorSession
        session.openNote(noteId)
        session.edit(session.editorStateFlow.value.bufferId) { it.copy(text = "![a]($kept)\n") }
        session.flush()
        quit()

        // Between the two runs, a file no note names
        val stray = storageFileName("perdu.jpg")
        File(folder, stray).writeBytes(byteArrayOf(7))
        val notAFileOfANote = File(folder, "api-answers-1.json").apply { writeText("{}") }

        initKoin()
        withTimeout(20_000) {
            while (File(folder, taken).exists() || File(folder, stray).exists()) delay(50)
        }
        assertTrue(File(folder, kept).exists(), "the file the note names stays")
        assertTrue(notAFileOfANote.exists(), "a file that is not a note's is never touched")
    }
}
