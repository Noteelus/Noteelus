package com.melanoxy.noteelus

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.repository.noteRepository.FakeFolderDao
import com.melanoxy.noteelus.data.repository.noteRepository.FakeNoteDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.services.saveOpenNote
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class NoteSaveOnExitTest {

    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test
    fun stoppingTheAppSavesAtOnce() = runBlocking {
        EditorTestApp().use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val lifecycleOwner = TestLifecycleOwner()
            app.ui { lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }

            TestScene {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    App(AppConfiguration(800.dp, 600.dp))
                }
            }.use {
                app.settle()

                app.ui {
                    app.composedEditorField()("typed just before leaving")
                    lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                }

                // Sooner than the autosave, which waits half a second
                app.waitUntil("the text is saved", timeoutMillis = 400) {
                    app.databaseText(notes[0].id) == "typed just before leaving"
                }
            }
        }
    }

    @Test
    fun closingTheWindowSavesBeforeTheAppExits() = runBlocking {
        EditorTestApp().use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")

            // On the main thread like onCloseRequest, which blocks it for the whole save
            app.ui {
                app.composedEditorField()("typed just before closing")
                saveOpenNote(app.noteRepository.noteEditorSession)
            }

            assertEquals("typed just before closing", app.databaseText(notes[0].id))
        }
    }

    @Test
    fun aStuckDiskDoesNotKeepTheWindowOpen() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val noteDao = FakeNoteDao()
        val folderDao = FakeFolderDao(noteDao)
        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Note", content = "text"))
        val session = NoteEditorSession(noteDao, folderDao, scope, 500) { AnnotatedString(it) }
        session.openNote(noteId)
        session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("edited", TextRange(6)) }
        noteDao.writeMillis += Long.MAX_VALUE

        val closing = measureTime { saveOpenNote(session) }

        scope.cancel()
        assertTrue(closing < 5.seconds, "Closing took $closing")
    }
}
