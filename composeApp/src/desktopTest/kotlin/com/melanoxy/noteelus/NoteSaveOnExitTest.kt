package com.melanoxy.noteelus

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.repository.noteRepository.FakeFolderDao
import com.melanoxy.noteelus.data.repository.noteRepository.FakeNoteDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.services.SaveOnExit
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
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

    // The autosave waits a minute here: only the flush can save while the test waits. Started,
    // not resumed: from there ON_STOP comes alone, with no ON_PAUSE before it
    @Test
    fun stoppingTheAppSavesAtOnce() = runBlocking {
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val lifecycleOwner = TestLifecycleOwner()
            app.ui { lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }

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

                app.waitForDatabaseText(notes[0].id, "typed just before leaving")
            }
        }
    }

    // Android can kill the app after ON_PAUSE, before ON_STOP. From resumed, ON_PAUSE comes alone
    @Test
    fun pausingTheAppSavesAtOnce() = runBlocking {
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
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
                    app.composedEditorField()("typed just before the pause")
                    lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                }

                app.waitForDatabaseText(notes[0].id, "typed just before the pause")
            }
        }
    }

    // Through what the window calls. The autosave waits a minute and the database is read at the
    // moment the app exits: only a save before the exit gets the text there
    @Test
    fun closingTheWindowSavesBeforeTheAppExits() = runBlocking {
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            var textWhenExiting: String? = null
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    textWhenExiting = runBlocking { app.databaseText(notes[0].id) }
                }
            }

            // On the main thread like onCloseRequest, which blocks it for the whole save
            app.ui {
                app.composedEditorField()("typed just before closing")
                application.closeWindow(SaveOnExit())
            }

            assertEquals("typed just before closing", textWhenExiting)
        }
    }

    // Cmd+Q, the Dock's Quit and a kill skip the window. The JVM runs the hook on a thread of its own
    @Test
    fun quittingSavesBeforeTheJvmEnds() = runBlocking {
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            app.type("typed just before quitting")

            val shutdownHook = SaveOnExit().shutdownHook
            shutdownHook.start()
            shutdownHook.join(5_000)

            assertEquals("typed just before quitting", app.databaseText(notes[0].id))
        }
    }

    // The red button, then the hook as the JVM ends: each alone waits 2 s for the stuck save, both
    // together must not wait twice
    @Test
    fun aStuckDiskHoldsTheExitBackOnce() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val noteDao = FakeNoteDao()
        val folderDao = FakeFolderDao(noteDao)
        val folderId = folderDao.upsert(FolderEntity(name = "Folder"))
        val noteId = noteDao.upsert(NoteEntity(folderId = folderId, title = "Note", content = "text"))
        val session = NoteEditorSession(noteDao, folderDao, scope, 500) { AnnotatedString(it) }
        session.openNote(noteId)
        session.edit(session.editorStateFlow.value.bufferId) { TextFieldValue("edited", TextRange(6)) }
        noteDao.writeMillis += Long.MAX_VALUE
        val saveOnExit = SaveOnExit { session }
        val application = object : ApplicationScope {
            override fun exitApplication() {}
        }

        val exiting = measureTime {
            application.closeWindow(saveOnExit)
            saveOnExit.shutdownHook.run()
        }

        scope.cancel()
        assertTrue(exiting < 3.seconds, "Exiting took $exiting")
    }

    @Test
    fun pausingTheAppFlushesDriveAfterSavingTheOpenNote() = runBlocking {
        var textInDatabaseWhenDriveFlushed: String? = null
        lateinit var readDatabaseText: suspend () -> String?
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                textInDatabaseWhenDriveFlushed = readDatabaseText()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            readDatabaseText = { app.databaseText(notes[0].id) }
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
                    app.composedEditorField()("typed just before the pause")
                    lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                }

                app.waitUntil("Drive flushed with the saved note") {
                    textInDatabaseWhenDriveFlushed == "typed just before the pause"
                }
            }
        }
    }

    @Test
    fun closingTheWindowFlushesDriveBeforeTheAppExits() = runBlocking {
        var textInDatabaseWhenDriveFlushed: String? = null
        lateinit var readDatabaseText: suspend () -> String?
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                textInDatabaseWhenDriveFlushed = readDatabaseText()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            readDatabaseText = { app.databaseText(notes[0].id) }
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            var textOnDriveWhenExiting: String? = null
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    textOnDriveWhenExiting = textInDatabaseWhenDriveFlushed
                }
            }

            app.ui {
                app.composedEditorField()("typed just before closing")
                application.closeWindow(SaveOnExit())
            }

            assertEquals("typed just before closing", textOnDriveWhenExiting)
        }
    }
}
