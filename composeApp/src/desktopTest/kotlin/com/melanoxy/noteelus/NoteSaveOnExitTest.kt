package com.melanoxy.noteelus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import com.melanoxy.noteelus.data.drive.DriveSyncProgress
import com.melanoxy.noteelus.data.drive.DriveSyncStage
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.noteRepository.FakeFolderDao
import com.melanoxy.noteelus.data.repository.noteRepository.FakeNoteDao
import com.melanoxy.noteelus.data.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.services.SaveOnExit
import com.melanoxy.noteelus.ui.components.items.drive.DriveExitSyncDialog
import androidx.compose.material3.MaterialTheme
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.core.common.getString
import androidx.compose.ui.Modifier
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drive_exit_cancel
import noteelus.composeapp.generated.resources.drive_exit_quit_now
import noteelus.composeapp.generated.resources.drive_exit_sync_remaining
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_files
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_lan
import noteelus.composeapp.generated.resources.drive_exit_sync_stage_shared
import noteelus.composeapp.generated.resources.drive_exit_sync_title
import noteelus.composeapp.generated.resources.lan_exit_sync_title
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    @Test
    fun aSlowDriveSyncOnExitShowsTheDialogThenExitsOnceItFinishes() = runBlocking {
        val finishSync = CompletableDeferred<Unit>()
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                finishSync.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply { dialogDelayMillis = 20 }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val title = getString(Res.string.drive_exit_sync_title)

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    app.composedEditorField()("typed just before slow sync")
                    application.closeWindow(saveOnExit)
                }

                // The note is saved on this device already, and the dialog explains the wait
                assertEquals("typed just before slow sync", app.databaseText(notes[0].id))
                assertFalse(exited.get())
                app.waitUntil("the exit sync dialog shows") { scene.texts.any { it.first == title } }

                finishSync.complete(Unit)
                app.waitUntil("the app exits once Drive finishes") { exited.get() }
            }
        }
    }

    @Test
    fun clickingQuitWithoutWaitingExitsAtOnceWithTheOpenNoteSaved() = runBlocking<Unit> {
        val finishSync = CompletableDeferred<Unit>()
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                finishSync.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply { dialogDelayMillis = 20 }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val quitNow = getString(Res.string.drive_exit_quit_now)

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    app.composedEditorField()("typed before quit now")
                    application.closeWindow(saveOnExit)
                }

                app.waitUntil("the Quit without waiting button shows") { scene.texts.any { it.first == quitNow } }
                scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == quitNow } == true }
                app.waitUntil("the app exits immediately") { exited.get() }
                assertEquals("typed before quit now", app.databaseText(notes[0].id))

                // The JVM shutdown hook that runs right after does not wait on Drive again
                val hookTime = measureTime { saveOnExit.shutdownHook.run() }
                assertTrue(hookTime < 1.seconds, "Shutdown hook waited $hookTime")
                finishSync.complete(Unit)
            }
        }
    }

    @Test
    fun driveExitSyncDialogRendersInLightAndDarkThemes() = runBlocking {
        val outDir = File("build/reports/drive-exit-preview").apply { mkdirs() }
        val scale = 2f
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder(
                "Projets",
                "Feuille de route" to "# Feuille de route\n\n- Synchronisation Google Drive à la fermeture\n- Sauvegarde locale immédiate des notes\n- Détection de l'état hors connexion\n",
                "Notes de réunion" to "Points abordés aujourd'hui",
            )
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("# Feuille de route\n\n- Synchronisation Google Drive à la fermeture\n- Sauvegarde locale immédiate des notes\n- Détection de l'état hors connexion\n")

            for ((name, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
                app.userPreferencesRepository.setThemeMode(mode)
                TestScene(width = (840 * scale).toInt(), height = (540 * scale).toInt(), density = scale) {
                    App(
                        appConfiguration = AppConfiguration(840.dp, 540.dp),
                        onQuitWithoutWaitingForDrive = {},
                        onCancelExit = {},
                    )
                }.use { scene ->
                    app.settle()
                    repeat(6) {
                        scene.renderFrame()
                        Thread.sleep(50)
                        scene.clockMillis += 280
                    }
                    scene.renderFrame()
                    val image = ImageIO.read(ByteArrayInputStream(scene.pngAtTheClock()))
                    val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
                    rgb.createGraphics().apply {
                        drawImage(image, 0, 0, null)
                        dispose()
                    }
                    ImageIO.write(rgb, "png", File(outDir, "drive-exit-sync-$name.png"))
                }
            }
        }
        assertTrue(File(outDir, "drive-exit-sync-light.png").length() > 0)
        assertTrue(File(outDir, "drive-exit-sync-dark.png").length() > 0)
    }

    @Test
    fun closeWindowWaitsBeyondFiveSecondsByDefaultAndCancelsFlushOnQuitWithoutWaiting() = runBlocking {
        val cancelled = AtomicBoolean(false)
        val flushStarted = CompletableDeferred<Unit>()
        val finishSync = CompletableDeferred<Unit>()
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                flushStarted.complete(Unit)
                try {
                    finishSync.await()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    cancelled.set(true)
                    throw e
                }
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply { dialogDelayMillis = 20 }
            assertTrue(saveOnExit.windowCloseSyncTimeoutMillis >= 60_000L)
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }

            app.ui {
                app.composedEditorField()("typed before cancelling flush")
                application.closeWindow(saveOnExit)
            }

            flushStarted.await()
            assertFalse(exited.get())
            saveOnExit.quitWithoutWaiting(application::exitApplication)
            assertTrue(exited.get())
            app.waitUntil("active flush job is cancelled") { cancelled.get() }
        }
    }

    @Test
    fun unexpectedDriveFlushFailureDoesNotHangExit() = runBlocking {
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                error("boom")
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply { dialogDelayMillis = 20 }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }

            app.ui {
                app.composedEditorField()("typed before failing flush")
                application.closeWindow(saveOnExit)
            }

            app.waitUntil("app still exits when flush throws") { exited.get() }
            assertEquals("typed before failing flush", app.databaseText(notes[0].id))
        }
    }

    @Test
    fun exitSyncDialogShowsLiveFileProgressAndRemainingSeconds() = runBlocking<Unit> {
        val finishSync = CompletableDeferred<Unit>()
        val progressFlow = MutableStateFlow<DriveSyncProgress?>(DriveSyncProgress(DriveSyncStage.Files, 2, 5))
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val syncProgress: StateFlow<DriveSyncProgress?> = progressFlow
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                finishSync.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply {
                dialogDelayMillis = 20
                windowCloseSyncTimeoutMillis = 12_000
            }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val expectedFilesLabel = getString(Res.string.drive_exit_sync_stage_files, 2, 5)
            val expectedRemainingTexts = (1..12).map { sec ->
                getString(Res.string.drive_exit_sync_remaining, expectedFilesLabel, sec)
            }.toSet()

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                val exitStatus by saveOnExit.exitSyncStatus.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                    exitSyncProgress = exitStatus?.progress,
                    exitSyncRemainingSeconds = exitStatus?.remainingSeconds,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    app.composedEditorField()("typed before slow file sync")
                    application.closeWindow(saveOnExit)
                }

                app.waitUntil("exit sync status text shows file progress and remaining time") {
                    scene.texts.any { (txt, _) -> txt in expectedRemainingTexts }
                }
                val liveStatus = saveOnExit.exitSyncStatus.value
                assertEquals(DriveSyncProgress(DriveSyncStage.Files, 2, 5), liveStatus?.progress)
                assertTrue((liveStatus?.remainingSeconds ?: 0) in 1..12)

                finishSync.complete(Unit)
                app.waitUntil("app exits cleanly") { exited.get() }
            }
        }
    }

    @Test
    fun closingTheWindowOrShutdownStopsPlaybackImmediatelyBeforeDriveSyncFinishes() = runBlocking {
        val finishSync = CompletableDeferred<Unit>()
        var stoppedBeforeFlushFinished = false
        val playbackStopped = AtomicBoolean(false)
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                stoppedBeforeFlushFinished = playbackStopped.get()
                finishSync.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit(stopPlayback = { playbackStopped.set(true) }).apply {
                dialogDelayMillis = 20
                windowCloseSyncTimeoutMillis = 12_000
            }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            app.ui {
                app.composedEditorField()("typed before slow sync")
                application.closeWindow(saveOnExit)
            }
            app.waitUntil("playback stopped immediately before Drive sync completed") { playbackStopped.get() }
            assertTrue(stoppedBeforeFlushFinished, "stopPlayback must run before flush() waits")
            assertFalse(exited.get(), "still waiting for Drive sync")
            finishSync.complete(Unit)
            app.waitUntil("app exits after sync") { exited.get() }
        }

        val hookStopped = AtomicBoolean(false)
        val saveOnHook = SaveOnExit(
            noteEditorSession = { null },
            saveLayout = {},
            driveSync = { null },
            emptyOpenedCopies = {},
            stopPlayback = { hookStopped.set(true) },
        )
        saveOnHook.save()
        assertTrue(hookStopped.get(), "shutdown hook save() must also stop playback")
    }

    @Test
    fun clickingCancelDismissesDialogKeepsAppOpenAndAllowsSubsequentQuit() = runBlocking<Unit> {
        val flushes = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
        val flushCount = AtomicInteger(0)
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                val idx = flushCount.getAndIncrement()
                flushes.getOrNull(idx)?.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply { dialogDelayMillis = 20 }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val cancelLabel = getString(Res.string.drive_exit_cancel)
            val title = getString(Res.string.drive_exit_sync_title)

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                    onCancelExit = if (waiting) saveOnExit::cancelClose else null,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    app.composedEditorField()("first edit")
                    application.closeWindow(saveOnExit)
                }

                app.waitUntil("the Cancel button shows") { scene.texts.any { it.first == cancelLabel } }
                scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == cancelLabel } == true }
                app.waitUntil("the exit sync dialog closes") {
                    !saveOnExit.isWaitingForDrive.value && scene.texts.none { it.first == title }
                }

                // Finishing the background Drive flush after cancelling must not quit the app
                flushes[0].complete(Unit)
                delay(80)
                assertFalse(exited.get(), "cancelling must keep the app open even after background sync finishes")

                // Editing again and quitting saves the new text cleanly
                app.ui {
                    app.composedEditorField()("second edit after cancel")
                    application.closeWindow(saveOnExit)
                }
                app.waitUntil("the exit sync dialog shows on second quit") { scene.texts.any { it.first == title } }
                flushes[1].complete(Unit)
                app.waitUntil("the app exits after second quit finishes") { exited.get() }
                assertEquals("second edit after cancel", app.databaseText(notes[0].id))
            }
        }
    }

    @Test
    fun cancelCloseDoesNotBreakShutdownHookAfterEditing() = runBlocking {
        val finishSync = CompletableDeferred<Unit>()
        val drive = object : DriveSync {
            override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
            override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
            override fun start() {}
            override suspend fun syncNow() {}
            override suspend fun flush() {
                finishSync.await()
            }
            override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        }
        EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit().apply {
                dialogDelayMillis = 20
                windowCloseSyncTimeoutMillis = 12_000
            }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }

            app.ui {
                app.composedEditorField()("before cancel")
                application.closeWindow(saveOnExit)
            }
            app.waitUntil("waiting for Drive") { saveOnExit.isWaitingForDrive.value }
            saveOnExit.cancelClose()
            assertFalse(saveOnExit.isWaitingForDrive.value)

            app.ui { app.composedEditorField()("edited after cancel before hook") }
            finishSync.complete(Unit)
            saveOnExit.shutdownHook.run()
            assertEquals("edited after cancel before hook", app.databaseText(notes[0].id))
            assertFalse(exited.get())
        }
    }

    @Test
    fun closeWindowWaitsForSlowSharedDriveFlushAndShowsSharedStage() = runBlocking<Unit> {
        val finishShared = CompletableDeferred<Unit>()
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit(
                driveSync = { null },
                sharedDriveFlush = { { finishShared.await() } },
                lanSpaceFlush = { null },
            ).apply {
                dialogDelayMillis = 20
                windowCloseSyncTimeoutMillis = 12_000
            }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val expectedTitle = getString(Res.string.drive_exit_sync_title)
            val expectedStage = getString(Res.string.drive_exit_sync_stage_shared)
            val expectedRemainingTexts = (1..12).map { sec ->
                getString(Res.string.drive_exit_sync_remaining, expectedStage, sec)
            }.toSet()

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                val exitStatus by saveOnExit.exitSyncStatus.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                    onCancelExit = if (waiting) saveOnExit::cancelClose else null,
                    exitSyncProgress = exitStatus?.progress,
                    exitSyncRemainingSeconds = exitStatus?.remainingSeconds,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    application.closeWindow(saveOnExit)
                }

                app.waitUntil("shared links exit dialog shows") {
                    scene.texts.any { it.first == expectedTitle } &&
                        scene.texts.any { it.first in expectedRemainingTexts }
                }
                assertFalse(exited.get())

                finishShared.complete(Unit)
                app.waitUntil("app exits after shared flush finishes") { exited.get() }
            }
        }
    }

    @Test
    fun closeWindowWaitsForSlowLanFlushShowsLanTitleAndCancelsOnQuitWithoutWaiting() = runBlocking<Unit> {
        val lanStarted = CompletableDeferred<Unit>()
        val lanCancelled = AtomicBoolean(false)
        val finishLan = CompletableDeferred<Unit>()
        EditorTestApp(autosaveDebounceMillis = 60_000).use { app ->
            val (folder, notes) = app.folder("Folder", "Note" to "text")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("text")
            val saveOnExit = SaveOnExit(
                driveSync = { null },
                sharedDriveFlush = { null },
                lanSpaceFlush = {
                    {
                        lanStarted.complete(Unit)
                        try {
                            finishLan.await()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            lanCancelled.set(true)
                            throw e
                        }
                    }
                },
            ).apply {
                dialogDelayMillis = 20
                windowCloseSyncTimeoutMillis = 12_000
            }
            val exited = AtomicBoolean(false)
            val application = object : ApplicationScope {
                override fun exitApplication() {
                    exited.set(true)
                }
            }
            val expectedTitle = getString(Res.string.lan_exit_sync_title)
            val expectedStage = getString(Res.string.drive_exit_sync_stage_lan)
            val expectedRemainingTexts = (1..12).map { sec ->
                getString(Res.string.drive_exit_sync_remaining, expectedStage, sec)
            }.toSet()
            val quitNow = getString(Res.string.drive_exit_quit_now)

            TestScene {
                val waiting by saveOnExit.isWaitingForDrive.collectAsState()
                val exitStatus by saveOnExit.exitSyncStatus.collectAsState()
                App(
                    appConfiguration = AppConfiguration(800.dp, 600.dp),
                    onQuitWithoutWaitingForDrive = if (waiting) {
                        { saveOnExit.quitWithoutWaiting(application::exitApplication) }
                    } else null,
                    onCancelExit = if (waiting) saveOnExit::cancelClose else null,
                    exitSyncProgress = exitStatus?.progress,
                    exitSyncRemainingSeconds = exitStatus?.remainingSeconds,
                )
            }.use { scene ->
                app.settle()
                app.ui {
                    application.closeWindow(saveOnExit)
                }

                lanStarted.await()
                app.waitUntil("LAN exit dialog shows") {
                    scene.texts.any { it.first == expectedTitle } &&
                        scene.texts.any { it.first in expectedRemainingTexts }
                }
                assertFalse(exited.get())

                scene.clickOn { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == quitNow } == true }
                app.waitUntil("app exits immediately on Quit without waiting") { exited.get() }
                app.waitUntil("LAN flush job is cancelled") { lanCancelled.get() }
            }
        }
    }

    @Test
    fun shutdownHookFlushesSharedDriveAndLanWithinBudget() = runBlocking {
        val sharedFlushed = AtomicBoolean(false)
        val lanFlushed = AtomicBoolean(false)
        val saveOnExit = SaveOnExit(
            noteEditorSession = { null },
            saveLayout = {},
            driveSync = { null },
            emptyOpenedCopies = {},
            stopPlayback = {},
            sharedDriveFlush = { { sharedFlushed.set(true) } },
            lanSpaceFlush = { { lanFlushed.set(true) } },
        )

        saveOnExit.shutdownHook.run()

        assertTrue(sharedFlushed.get(), "shutdown hook must flush SharedDriveService")
        assertTrue(lanFlushed.get(), "shutdown hook must flush LanSpaceService")
    }
}
