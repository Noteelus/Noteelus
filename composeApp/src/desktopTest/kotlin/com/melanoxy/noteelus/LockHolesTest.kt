package com.melanoxy.noteelus

import com.melanoxy.noteelus.core.resources.settings_section_notes_and_data
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConflictChoice
import com.melanoxy.noteelus.data.drive.DriveConflict
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import androidx.compose.ui.input.key.Key
import com.melanoxy.noteelus.data.update.install.PhoneInstallOffer
import com.melanoxy.noteelus.data.update.install.PhoneInstallSession
import com.melanoxy.noteelus.data.update.install.PhoneInstaller
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.notes.lock.PasswordCheck
import com.melanoxy.noteelus.data.notes.lock.keepWindowSecure
import com.melanoxy.noteelus.core.platform.NoteeManagerImpl
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.feature.shell.window.MacTitleBar
import com.melanoxy.noteelus.feature.shell.window.requestSettingsUnlessLocked
import com.melanoxy.noteelus.ui.window.takeHistoryKeyUnlessLocked
import com.melanoxy.noteelus.ui.window.takeHistoryMouseButtonUnlessLocked
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_title_create_new_folder
import com.melanoxy.noteelus.core.resources.lock_padlock
import com.melanoxy.noteelus.core.resources.composition_attachment_coming
import com.melanoxy.noteelus.core.resources.lock_title
import com.melanoxy.noteelus.core.resources.settings_phone_install_action
import com.melanoxy.noteelus.core.resources.window_always_on_top
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WAIT = 10_000L

// The holes the lock's review found: the Mac's title band and the Cmd+, menu outside App's gate,
// the secure window of a phone, the first frame, a dialog open when the lock falls, and the note
// back as it was (caret and scroll) once unlocked
class LockHolesTest {

    // Drive as the screens see it: off, with files that a test can make come
    private class BringingDrive : DriveSync {
        override val state: StateFlow<DriveSyncState> = MutableStateFlow(DriveSyncState.Off)
        override val conflicts: Flow<List<DriveConflict>> = flowOf(emptyList())
        override fun start() {}
        override suspend fun syncNow() {}
        override suspend fun resolve(conflict: DriveConflict, choice: ConflictChoice) {}
        override val attachments = MutableStateFlow<Map<String, AttachmentTransfer>>(emptyMap())
    }

    private val drive = BringingDrive()

    // Autosave waits long: only the lock's own save can write the note in the time of a test
    private val app = EditorTestApp(autosaveDebounceMillis = 60_000, driveSync = drive)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val secret = "lait-secret-4242"

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private fun lockOn(store: InMemoryLockStore = InMemoryLockStore()) = AppLock(store, FakeDriveAuth(), scope, iterations = 1_000)

    private fun TestScene.nodesHolding(text: String): Int =
        allBoundsOf { node -> node.config.any { (_, value) -> value.toString().contains(text) } }.size

    // Clicks what holds this text by its click action, whether or not it is in sight: the smallest
    // of the nodes that can be clicked and have the text in them
    private fun TestScene.pressByAction(text: String): Boolean {
        fun holds(node: SemanticsNode): Boolean =
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true || node.children.any(::holds)
        var click: (() -> Boolean)? = null
        var nodes = Int.MAX_VALUE
        fun size(node: SemanticsNode): Int = 1 + node.children.sumOf(::size)
        allBoundsOf { node ->
            val action = node.config.getOrNull(SemanticsActions.OnClick)?.action
            if (action != null && holds(node) && size(node) < nodes) {
                click = action
                nodes = size(node)
            }
            false
        }
        val found = click ?: return false
        app.ui { found() }
        return true
    }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }

    private suspend fun openNote(content: String): Long {
        val (_, notes) = app.folder("Projets", "Courses" to content)
        app.noteRepository.noteEditorSession.openNote(notes.single().id)
        app.settle()
        return notes.single().id
    }

    // ---- 1. THE MAC'S TITLE BAND AND THE APP MENU ----

    @Test
    fun theMacTitleBandOffersNothingWhileLockedNeitherTheWarningNorThePadlockNorThePin() = runBlocking {
        val padlock = getString(Res.string.lock_padlock)
        val pin = getString(Res.string.window_always_on_top)
        var locked by mutableStateOf(false)
        var locks = 0
        var pins = 0
        TestScene {
            NoteeTheme {
                MacTitleBar(
                    isAlwaysOnTop = false,
                    onTogglePin = { pins++ },
                    beforePin = { Text("Drive warning") },
                    onLock = { locks++ },
                    isLocked = locked,
                )
            }
        }.use { screen ->
            fun described(label: String) = { node: SemanticsNode ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
            }
            app.waitUntil("the band shows its three", WAIT) {
                screen.shows("Drive warning") && screen.boundsOf(described(padlock)) != null && screen.boundsOf(described(pin)) != null
            }

            locked = true
            app.waitUntil("the band is empty", WAIT) {
                !screen.shows("Drive warning") && screen.boundsOf(described(padlock)) == null && screen.boundsOf(described(pin)) == null
            }
            assertEquals(0, locks + pins)

            locked = false
            app.waitUntil("the band is back", WAIT) { screen.boundsOf(described(padlock)) != null }
        }
    }

    @Test
    fun cmdCommaOpensNoReglagesWhileLocked() = runBlocking {
        val manager = NoteeManagerImpl()
        var asked = 0
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) { manager.settingsRequestedSharedFlow.collect { asked++ } }
        val lock = lockOn()
        requestSettingsUnlessLocked(lock, manager)
        app.waitUntil("Réglages are asked while unlocked", WAIT) { asked == 1 }

        assertTrue(lock.setPassword("bon", lockNow = true))
        requestSettingsUnlessLocked(lock, manager)
        delay(300)
        assertEquals(1, asked, "Réglages were asked under the lock")

        assertEquals(PasswordCheck.Right, lock.unlock("bon"))
        requestSettingsUnlessLocked(lock, manager)
        app.waitUntil("Réglages are asked again once unlocked", WAIT) { asked == 2 }
        job.cancel()
    }

    // Précédent and Suivant are the window's keys and its mouse's buttons, outside App's gate: under
    // the lock they are left alone and the note behind it stays the same
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun theKeysAndTheMouseButtonsOfPrecedentChangeNoNoteWhileLocked() = runBlocking {
        val (_, notes) = app.folder("Projets", "Un" to "un", "Deux" to "deux")
        val session = app.noteRepository.noteEditorSession
        notes.forEach { session.openNote(it.id) }
        app.settle()
        val lock = lockOn()
        assertTrue(lock.setPassword("bon", lockNow = true))
        val back = androidx.compose.ui.input.key.KeyEvent(Key.LeftBracket, androidx.compose.ui.input.key.KeyEventType.KeyDown, isMetaPressed = true)
        val forward = androidx.compose.ui.input.key.KeyEvent(Key.RightBracket, androidx.compose.ui.input.key.KeyEventType.KeyDown, isMetaPressed = true)

        assertFalse(takeHistoryKeyUnlessLocked(back, lock, session, scope, PlatformOs.MAC), "the key was taken under the lock")
        assertFalse(takeHistoryMouseButtonUnlessLocked(4, lock, session, scope), "the mouse's button was taken under the lock")
        delay(300)
        assertEquals(notes[1].id, session.openNoteId, "the note changed behind the lock")
        assertEquals(notes[1].id, session.historyStateFlow.value.current?.noteId)

        assertEquals(PasswordCheck.Right, lock.unlock("bon"))
        assertTrue(takeHistoryKeyUnlessLocked(back, lock, session, scope, PlatformOs.MAC))
        app.waitUntil("Précédent works again once unlocked", WAIT) { session.openNoteId == notes[0].id }
        // What was forward under the lock still is
        assertTrue(takeHistoryKeyUnlessLocked(forward, lock, session, scope, PlatformOs.MAC))
        app.waitUntil("Suivant works again once unlocked", WAIT) { session.openNoteId == notes[1].id }
    }

    // ---- 2. THE SECURE WINDOW (Android's FLAG_SECURE) ----

    @Test
    fun theWindowIsSecureFromTheFirstPasswordToItsRemovalWithNoRestart() = runBlocking {
        val store = InMemoryLockStore()
        val lock = lockOn(store)
        val seen = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) { lock.keepWindowSecure { seen += it } }
        assertEquals(listOf(false), seen.toList(), "no password, no secure window")

        assertTrue(lock.setPassword("bon", lockNow = false))
        app.waitUntil("secure once a password exists", WAIT) { seen.toList() == listOf(false, true) }
        // A change of password, a lock and an unlock leave it as it is
        lock.lock()
        assertEquals(PasswordCheck.Right, lock.unlock("bon"))
        assertEquals(PasswordCheck.Right, lock.removeLock("bon"))
        app.waitUntil("not secure any more", WAIT) { seen.toList() == listOf(false, true, false) }
        job.cancel()

        // The next start with a password asks for it from the first value
        assertTrue(lock.setPassword("neuf", lockNow = false))
        val again = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        val second = scope.launch(start = CoroutineStart.UNDISPATCHED) { lockOn(store).keepWindowSecure { again += it } }
        assertEquals(listOf(true), again.toList())
        second.cancel()
    }

    // ---- 3. THE LOCK AT START-UP AND ON THE WAY BACK ----

    @Test
    fun aNoteIsNeverComposedForAFrameBeforeTheLockScreenAtStartUp() = runBlocking {
        val store = InMemoryLockStore()
        assertTrue(lockOn(store).setPassword("bon", lockNow = false))
        openNote("$secret et du pain")
        // A new start: the lock reads its item and is locked before the first frame
        val lock = lockOn(store)
        assertTrue(lock.state.value.isLocked)
        loadKoinModules(module { single { lock } })
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            val title = getString(Res.string.lock_title)
            // Sampled as fast as the scene draws, from its first frame to well after the lock screen
            val end = System.nanoTime() + 1_500_000_000L
            var sawTitle = false
            while (System.nanoTime() < end) {
                assertEquals(0, screen.nodesHolding(secret), "a note was composed before the lock screen")
                assertEquals(0, screen.nodesHolding("Courses"), "the explorer was composed before the lock screen")
                if (screen.shows(title)) sawTitle = true
                delay(2)
            }
            assertTrue(sawTitle, "the lock screen never came")
        }
    }

    @Test
    fun awayTimeLocksOnTheWayBackNotBefore() = runBlocking {
        var clock = 0L
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000, now = { clock })
        assertTrue(lock.setPassword("bon", lockNow = false))
        lock.setAwayMinutes(1)
        lock.wentAway()
        clock += 59_000
        lock.cameBack()
        assertFalse(lock.state.value.isLocked, "locked before the minute was over")
        lock.wentAway()
        clock += 61_000
        lock.cameBack()
        assertTrue(lock.state.value.isLocked, "not locked after the minute away")
        assertEquals(PasswordCheck.Right, lock.unlock("bon"))
        // Never (0) leaves the app open however long it was away
        lock.setAwayMinutes(0)
        lock.wentAway()
        clock += 3_600_000
        lock.cameBack()
        assertFalse(lock.state.value.isLocked)
    }

    // ---- 4. UNDER THE LOCK ----

    @Test
    fun aDialogOpenWhenTheLockFallsIsGoneAndDoesNotComeBack() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        openNote("$secret et du pain")
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            app.waitUntil("the app listens to events", WAIT) { app.noteeManager.isListenedTo }
            val inDialog = "dialogue-secret-777"
            app.noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    dialogTitleResourceId = Res.string.dialog_box_title_create_new_folder,
                    additionalContent = { Text(inDialog) },
                )
            )
            app.waitUntil("the dialog shows", WAIT) { screen.nodesHolding(inDialog) > 0 }

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            app.settle()
            assertEquals(0, screen.nodesHolding(inDialog), "the dialog is still in a layer under the lock")
            assertEquals(0, screen.nodesHolding(secret))

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
            app.settle()
            assertEquals(0, screen.nodesHolding(inDialog), "the dialog came back after the unlock")
        }
    }

    @Test
    fun aMessageShownWhenTheLockFallsDoesNotComeBackAfterTheUnlock() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        openNote("$secret et du pain")
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            app.waitUntil("the app listens to events", WAIT) { app.noteeManager.isListenedTo }
            val message = "message-secret-555"
            app.noteeManager.triggerNoteeSnackBar(NativeText.StringText(message))
            app.waitUntil("the message shows", WAIT) { screen.nodesHolding(message) > 0 }

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            assertEquals(0, screen.nodesHolding(message))

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
            app.settle()
            assertEquals(0, screen.nodesHolding(message), "the message came back after the unlock")
        }
    }

    private fun TestScene.lineNumberTop(n: Int): Float? =
        boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.trim() == n.toString() } == true }?.top

    private fun TestScene.scrollOffsets(): List<Int> {
        val offsets = mutableListOf<Int>()
        allBoundsOf { node ->
            val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            if (range != null && node.config.getOrNull(SemanticsActions.ScrollBy) != null) offsets += range.value().toInt()
            false
        }
        return offsets
    }

    @Test
    fun theSameNoteComesBackWithItsCaretAndItsScrollAndWhatWasTypedIsSaved() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        val text = (1..120).joinToString("\n\n") { "paragraphe $it" }
        val noteId = openNote(text)
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding("paragraphe 1") > 0 }
            // The caret in the middle, a letter typed there, then both scrolled down
            val caret = text.indexOf("paragraphe 60") + 5
            app.select(TextRange(caret))
            app.waitUntil("the caret is set", WAIT) { app.cursor == caret }
            val typed = text.substring(0, caret) + "X" + text.substring(caret)
            app.type(typed.also { })
            app.waitForEditorText(typed)
            screen.scrollBy({ node ->
                node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
                    node.config.getOrNull(SemanticsActions.ScrollBy) != null
            }, 900f)
            screen.clockMillis += 2_000
            app.waitUntil("the screens are scrolled, they are at ${screen.scrollOffsets()}", WAIT) { screen.clockMillis += 100; screen.scrollOffsets().any { it > 0 } }
            app.settle()
            val before = screen.scrollOffsets()
            val caretBefore = app.selection

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            // Saved with the lock, before anything else: nothing typed is lost
            app.waitForDatabaseText(noteId, typed)
            assertEquals(0, screen.nodesHolding("paragraphe"))

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the note is back", WAIT) { screen.scrollOffsets().size == before.size }
            app.settle()
            assertEquals(typed, app.editorText)
            assertEquals(caretBefore, app.selection, "the caret moved")
            assertEquals(before, screen.scrollOffsets(), "the screens are not scrolled where they were")
        }
    }

    // The guide « Installer sur mon téléphone » serves the Android app on the local network while it
    // is open: the lock takes Réglages off the screen, and the server with them. The guide does not
    // come back by itself after the unlock
    @Test
    fun thePhoneGuidesServerStopsWhenTheLockFalls() = runBlocking {
        val lock = lockOn()
        val sessions = java.util.concurrent.CopyOnWriteArrayList<MutableStateFlow<Boolean>>()
        val installer = object : PhoneInstaller {
            override fun open(): PhoneInstallSession = object : PhoneInstallSession {
                val open = MutableStateFlow(true).also { sessions += it }
                override val offer = PhoneInstallOffer.Serving("http://192.168.1.23:54321/0123456789abcdef")
                override val isOpen: StateFlow<Boolean> = open
                override fun close() { open.value = false }
            }
        }
        loadKoinModules(module {
            single { lock }
            single<PhoneInstaller> { installer }
        })
        openNote("$secret et du pain")
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            app.ui { app.sharedComponentViewModel.openSettings() }
            // Réglages' sections are folded: the guide's row is in « Notes et données »
            val heading = getString(Res.string.settings_section_notes_and_data)
            app.waitUntil("Réglages show", WAIT) { screen.pressByAction(heading) }
            // Its row's button, by its click action: the row is out of sight in Réglages' list
            val action = getString(Res.string.settings_phone_install_action)
            app.waitUntil("Réglages show the guide's row", WAIT) { screen.pressByAction(action) }
            app.waitUntil("the guide serves the app", WAIT) { sessions.singleOrNull()?.value == true }

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            app.waitUntil("the server is stopped", WAIT) { !sessions.single().value }

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the app is back", WAIT) { !screen.shows(getString(Res.string.lock_title)) }
            app.settle()
            assertEquals(1, sessions.size, "the guide served the app again by itself after the unlock")
        }
    }

    // The explorer's selection is kept by the app while it is locked, but nothing of it shows, and
    // neither Suppr nor Cmd+A reaches it: no question, no note deleted, before or after the unlock
    @Test
    fun theExplorersSelectionShowsNothingAndDeletesNothingUnderTheLock() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        val (_, notes) = app.folder("Projets", "Courses" to "$secret et du pain", "pain-secret-31" to "un", "lait-secret-32" to "deux")
        app.noteRepository.noteEditorSession.openNote(notes.first().id)
        app.settle()
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.waitUntil("the note shows", WAIT) { screen.nodesHolding(secret) > 0 }
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.SetExplorerSelection(notes.map { "n${it.id}" }.toSet())) }
            app.waitUntil("three rows selected", WAIT) { app.sharedComponentViewModel.explorerSelectionStateFlow.value.size == 3 }

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            screen.pressKey(Key.Delete)
            screen.pressKey(Key.Backspace)
            screen.pressKey(Key.A, withCommandKey = true)
            screen.pressKey(Key.Delete)
            app.settle()
            assertEquals(0, screen.nodesHolding("pain-secret-31") + screen.nodesHolding("lait-secret-32") + screen.nodesHolding(secret))
            assertTrue(app.noteeManager.dialogs.isEmpty(), "a question was asked under the lock")

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
            app.settle()
            assertTrue(app.noteeManager.dialogs.isEmpty(), "a question came after the unlock")
            assertEquals(3, app.liveNotes().size, "a note was deleted under the lock")
        }
    }

    // A file of the note that Drive brings while the app is locked lands on the disk, but nothing
    // of the note is shown or written before the unlock; then the pane shows the picture
    @Test
    fun aFileFromDriveThatComesUnderTheLockShowsNothingUntilTheUnlock() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        val name = "49920eb6-6357-4d78-baa9-cfd32945879a.png"
        val text = "$secret et du pain\n\n![Le tram-secret]($name)"
        drive.attachments.value = mapOf(name to AttachmentTransfer.Coming)
        val noteId = openNote(text)
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            val coming = getString(Res.string.composition_attachment_coming)
            app.waitUntil("the pane says the file comes", WAIT) { screen.shows(coming) }

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            // It comes
            app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/$name"] = ByteArray(10) { 1 }
            drive.attachments.value = emptyMap()
            delay(1_000)
            assertEquals(0, screen.nodesHolding(secret) + screen.nodesHolding("Le tram-secret"), "the note showed under the lock")
            assertEquals(text, app.databaseText(noteId), "the note was written under the lock")

            assertEquals(PasswordCheck.Right, lock.unlock("bon"))
            app.waitUntil("the note is back", WAIT) { screen.nodesHolding(secret) > 0 }
            app.waitUntil("the pane shows the file, not its absence", WAIT) {
                app.renderedItems.filterIsInstance<CompositionItem.Attachment>().singleOrNull()?.uiState?.kind == NoteeAttachmentKind.Gallery
            }
            assertFalse(screen.shows(coming))
            assertEquals(text, app.databaseText(noteId))
        }
    }

    // ---- 5. A FILE PICKER THAT ANSWERS UNDER THE LOCK ----

    // The system's file picker answers when its window closes, which can be after the lock fell:
    // the files are dropped, neither saved nor written into the note behind the lock
    @Test
    fun filesPickedWhileTheAppIsLockedAreDropped() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        openNote("Courses")
        val picked = File.createTempFile("photo", ".png").apply {
            writeText("x")
            deleteOnExit()
        }
        assertTrue(lock.setPassword("bon", lockNow = true))
        app.ui { app.joinFiles(picked) }
        delay(1_000)
        assertEquals(emptyList(), app.joinedFiles().map { it.fileName }, "a file was saved under the lock")
        assertEquals("Courses", app.editorText, "the note was written under the lock")

        // Unlocked, the same answer goes into the note
        assertEquals(PasswordCheck.Right, lock.unlock("bon"))
        app.ui { app.joinFiles(picked) }
        app.waitUntil("the file is saved", WAIT) { app.joinedFiles().size == 1 }
        app.waitUntil("the note holds the file", WAIT) { "Courses" in app.editorText && "![${picked.nameWithoutExtension}](" in app.editorText }
    }

    @Test
    fun notesImportedWhileTheAppIsLockedAreDropped() = runBlocking {
        val lock = lockOn()
        loadKoinModules(module { single { lock } })
        openNote("Courses")
        val picked = File.createTempFile("plan", ".md").apply {
            writeText("plan")
            deleteOnExit()
        }
        val dialogClosed = CompletableDeferred<Unit>()
        app.filePicker.answer = { dialogClosed.await(); listOf(PlatformFile(picked)) }
        app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ImportNote) }
        app.waitUntil("the dialog is opened", WAIT) { app.filePicker.requests.isNotEmpty() }
        val before = app.liveNotes().size
        assertTrue(lock.setPassword("bon", lockNow = true))
        dialogClosed.complete(Unit)
        delay(1_000)
        assertEquals(before, app.liveNotes().size, "a note was imported under the lock")
    }
}
