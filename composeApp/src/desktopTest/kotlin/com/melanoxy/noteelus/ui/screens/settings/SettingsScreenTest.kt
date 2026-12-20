package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.TEXT_SCALE_RANGE
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.dialog_box_confirm_delete
import noteelus.composeapp.generated.resources.settings_always_on_top
import noteelus.composeapp.generated.resources.settings_close
import noteelus.composeapp.generated.resources.settings_contact_support
import noteelus.composeapp.generated.resources.settings_contact_support_copied
import noteelus.composeapp.generated.resources.settings_export_all
import noteelus.composeapp.generated.resources.settings_line_numbers
import noteelus.composeapp.generated.resources.settings_reopen_last_note
import noteelus.composeapp.generated.resources.settings_shortcut_back
import noteelus.composeapp.generated.resources.settings_shortcut_forward
import noteelus.composeapp.generated.resources.settings_shortcut_replace
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import noteelus.composeapp.generated.resources.settings_title
import noteelus.composeapp.generated.resources.settings_trash_delete_forever
import noteelus.composeapp.generated.resources.settings_trash_empty
import noteelus.composeapp.generated.resources.settings_trash_empty_message
import noteelus.composeapp.generated.resources.settings_trash_restore
import noteelus.composeapp.generated.resources.settings_trash_title
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipInputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SettingsScreenTest {

    private val app = EditorTestApp()
    private val preferences = app.userPreferencesRepository
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        Locale.setDefault(realLocale)
    }

    private suspend fun showTheAnimationsToTheEnd(scene: TestScene) {
        app.settle()
        scene.clockMillis += 5_000
        app.settle()
    }

    // 1. The gear's action opens the screen, and close closes it.
    @Test
    fun gearActionOpensTheScreenAndCloseOrEscapeClosesIt() = runBlocking {
        TestScene {
            App(AppConfiguration(800.dp, 600.dp))
        }.use { scene ->
            val settingsTitle = getString(Res.string.settings_title)
            val closeText = getString(Res.string.settings_close)

            assertFalse(scene.texts.any { it.first == settingsTitle }, "Settings should not be open initially")

            // Open via gear action
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteeSettings) }
            showTheAnimationsToTheEnd(scene) // the Mac's left panel opens on Réglages
            assertTrue(scene.texts.any { it.first == settingsTitle }, "Settings should be open after gear action")

            // Close via close button
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(closeText) == true ||
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == closeText } == true
            }
            app.settle()
            assertFalse(scene.texts.any { it.first == settingsTitle }, "Settings should be closed after clicking close")

            // Open again and test Esc key closes it
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteeSettings) }
            showTheAnimationsToTheEnd(scene)
            assertTrue(scene.texts.any { it.first == settingsTitle }, "Settings should be open again")

            scene.pressKey(Key.Escape)
            app.settle()
            assertFalse(scene.texts.any { it.first == settingsTitle }, "Settings should be closed after pressing Escape")
        }
    }

    // How the desktop opens is no longer chosen in Réglages: it opens in the layout it was left in.
    // Général keeps its first row and has no Minimal / Avancé choice
    @Test
    fun generalHasNoChoiceOfLayout() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.GENERAL),
                )
            }
        }.use { scene ->
            val reopenLabel = getString(Res.string.settings_reopen_last_note)
            app.waitUntil("Général is shown") { scene.texts.any { it.first == reopenLabel } }
            val shown = scene.texts.map { it.first }
            for (gone in listOf("Opening a note", "Minimal", "Advanced", "Typewriter mode", "Mode machine à écrire")) {
                assertFalse(gone in shown, "Réglages still show « $gone »")
            }
        }
    }

    // Raccourcis names the keys of the note before and of the note after, beside the others
    @Test
    fun theShortcutsNameTheKeysOfThePreviousAndTheNextNote() = runBlocking {
        TestScene(height = 2_400) {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.SHORTCUTS),
                )
            }
        }.use { scene ->
            val back = getString(Res.string.settings_shortcut_back)
            val forward = getString(Res.string.settings_shortcut_forward)
            val replace = getString(Res.string.settings_shortcut_replace)
            app.waitUntil("the shortcuts are shown, the screen shows ${scene.texts.map { it.first }.takeLast(12)}") { scene.texts.any { it.first == forward } }
            val texts = scene.texts
            // The keys are the other text of the label's row
            fun keysOf(label: String): String {
                val row = texts.first { it.first == label }.second
                return texts.first { it.first != label && kotlin.math.abs(it.second.center.y - row.center.y) < 6f }.first
            }
            val isMac = getPlatform().platformOs == PlatformOs.MAC
            assertEquals(if (isMac) "Cmd+[" else "Alt+←", keysOf(back))
            assertEquals(if (isMac) "Cmd+]" else "Alt+→", keysOf(forward))
            // After the others, in their card
            val rows = listOf(replace, back, forward).map { label -> texts.first { it.first == label }.second.top }
            assertEquals(rows.sorted(), rows)
        }
    }

    // 2. Each switch writes its setting.
    @Test
    fun eachSwitchWritesItsSetting() = runBlocking {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.GENERAL, SettingsSection.EDITOR, SettingsSection.WINDOW),
                )
            }
        }.use { scene ->
            val reopenLabel = getString(Res.string.settings_reopen_last_note)
            val lineNumbersLabel = getString(Res.string.settings_line_numbers)
            val alwaysOnTopLabel = getString(Res.string.settings_always_on_top)

            // Reopen last note
            val initialReopen = preferences.userPreferencesFlow.first().reopenLastNoteAtLaunch
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == reopenLabel } == true
            }
            app.waitUntil("reopen setting toggled") {
                preferences.userPreferencesFlow.first().reopenLastNoteAtLaunch != initialReopen
            }
            assertEquals(!initialReopen, preferences.userPreferencesFlow.first().reopenLastNoteAtLaunch)

            // Line numbers
            val initialLineNumbers = preferences.userPreferencesFlow.first().isEditorShowLineNumber
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == lineNumbersLabel } == true
            }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == lineNumbersLabel } == true
            }
            app.waitUntil("line numbers setting toggled") {
                preferences.userPreferencesFlow.first().isEditorShowLineNumber != initialLineNumbers
            }
            assertEquals(!initialLineNumbers, preferences.userPreferencesFlow.first().isEditorShowLineNumber)

            // Always on top, further down
            val initialAlwaysOnTop = preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == alwaysOnTopLabel } == true
            }
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == alwaysOnTopLabel } == true
            }
            app.waitUntil("always on top setting toggled") {
                preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop != initialAlwaysOnTop
            }
            assertEquals(!initialAlwaysOnTop, preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop)
        }
    }

    // 3. The line numbers disappear when switched off.
    @Test
    fun lineNumbersDisappearWhenSwitchedOff() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "Line 1\nLine 2\nLine 3")
        app.ui { app.clickNote(folder, notes.single()) }
        preferences.setEditorShowLineNumber(true)

        TestScene {
            App(AppConfiguration(800.dp, 600.dp))
        }.use { scene ->
            app.waitForEditorText("Line 1\nLine 2\nLine 3")
            app.settle()

            // Line numbers " 1", " 2", " 3" are shown
            assertTrue(scene.texts.any { it.first.trim() == "1" }, "Line number 1 should be visible")

            // Switch off line numbers
            preferences.setEditorShowLineNumber(false)
            app.settle()

            assertFalse(scene.texts.any { it.first.trim() == "1" }, "Line number 1 should not be visible when switched off")
        }
    }

    // 4. The slider changes the stored scale, and the editor's text is drawn larger.
    @Test
    fun sliderChangesStoredScaleAndEditorTextIsDrawnLarger() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "Scale test line")
        app.ui { app.clickNote(folder, notes.single()) }
        preferences.setTextScale(1.0f)

        TestScene {
            App(AppConfiguration(800.dp, 600.dp))
        }.use { scene ->
            app.waitForEditorText("Scale test line")
            app.settle()

            val initialRect = scene.texts.firstOrNull { it.first == "Scale test line" }?.second
            assertNotNull(initialRect, "Text should be found on screen")

            // Open settings
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.OpenNoteeSettings) }
            app.settle()

            // Change scale via repository (what slider calls)
            preferences.setTextScale(1.5f)
            app.settle()
            assertEquals(1.5f, preferences.userPreferencesFlow.first().textScale)

            // Close settings
            scene.pressKey(Key.Escape)
            app.settle()

            val scaledRect = scene.texts.firstOrNull { it.first == "Scale test line" }?.second
            assertNotNull(scaledRect, "Text should still be found on screen")
            assertTrue(scaledRect.height > initialRect.height, "Scaled text height (${scaledRect.height}) should be greater than initial (${initialRect.height})")
        }
    }

    // 5. The trash: lists a deleted note, restores it, deletes one for good after confirming, and empties after confirming.
    @Test
    fun trashListsRestoresDeletesForGoodAndEmpties() = runBlocking {
        val (folder, notes) = app.folder("Folder", "NoteA" to "content A", "NoteB" to "content B", "NoteC" to "content C")
        app.noteRepository.deleteNote(notes[0].id)
        app.noteRepository.deleteNote(notes[1].id)
        app.noteRepository.deleteNote(notes[2].id)

        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { scene ->
            app.settle()

            // Trash starts collapsed by default; expand it before checking entries
            assertFalse(scene.texts.any { it.first == "NoteA" }, "Trash should be collapsed by default")
            val trashTitle = getString(Res.string.settings_trash_title)
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == trashTitle } == true
            }
            showTheAnimationsToTheEnd(scene)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == trashTitle } == true
            }
            app.settle()

            // Listed in trash with title and folder
            assertTrue(scene.texts.any { it.first == "NoteA" }, "NoteA should be listed in trash")
            assertTrue(scene.texts.any { it.first == "NoteB" }, "NoteB should be listed in trash")
            assertTrue(scene.texts.any { it.first == "NoteC" }, "NoteC should be listed in trash")
            assertTrue(scene.texts.any { it.first.contains("Folder") }, "Folder name should be displayed in trash")

            val restoreText = getString(Res.string.settings_trash_restore)
            val deleteForeverText = getString(Res.string.settings_trash_delete_forever)
            val emptyTrashText = getString(Res.string.settings_trash_empty)
            val confirmDeleteDialogButton = getString(Res.string.dialog_box_confirm_delete)

            // Scroll down to trash section
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == restoreText } == true
            }
            showTheAnimationsToTheEnd(scene)

            // Restore top note in trash
            val noteToRestore = app.noteRepository.getTrashFlow().first().first()
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == restoreText } == true
            }
            app.waitUntil("${noteToRestore.title} is restored") {
                app.noteRepository.getTrashFlow().first().none { it.title == noteToRestore.title }
            }
            app.settle()
            assertFalse(scene.texts.any { it.first == noteToRestore.title }, "${noteToRestore.title} should no longer be in trash")

            // Delete next top note for good: click delete forever, then confirm
            val noteToDeleteForever = app.noteRepository.getTrashFlow().first().first()
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == deleteForeverText } == true
            }
            app.settle()
            // Click confirm in the confirmation dialog
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == confirmDeleteDialogButton } == true
            }
            app.waitUntil("${noteToDeleteForever.title} is deleted forever") {
                app.noteRepository.getTrashFlow().first().none { it.title == noteToDeleteForever.title }
            }
            app.settle()
            assertFalse(scene.texts.any { it.first == noteToDeleteForever.title }, "${noteToDeleteForever.title} should be permanently deleted")

            // Empty trash: click empty trash button, then confirm
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == emptyTrashText } == true
            }
            showTheAnimationsToTheEnd(scene)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == emptyTrashText } == true
            }
            app.settle()
            // Click confirm in dialog
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == confirmDeleteDialogButton } == true
            }
            app.waitUntil("Trash is empty") {
                app.noteRepository.getTrashFlow().first().isEmpty()
            }
            app.settle()

            val emptyMessage = getString(Res.string.settings_trash_empty_message)
            assertTrue(scene.texts.any { it.first == emptyMessage }, "Empty trash message should be displayed")
        }
    }

    // 6. Tout exporter calls the save with a name like Noteelus-YYYY-MM-DD and the extension zip.
    @Test
    fun exportAllCallsSaveFileWithNoteelusDateNameAndZip() = runBlocking {
        app.folder("MyFolder", "TestNote" to "Hello export")

        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.NOTES_AND_DATA),
                )
            }
        }.use { scene ->
            val exportText = getString(Res.string.settings_export_all)
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == exportText } == true
            }
            showTheAnimationsToTheEnd(scene)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == exportText } == true
            }

            app.waitUntil("export file is saved") { app.fileSaver.files.isNotEmpty() }
            val saved = app.fileSaver.files.single()

            assertTrue(saved.baseName.matches(Regex("""Noteelus-\d{4}-\d{2}-\d{2}""")), "BaseName was: ${saved.baseName}")
            assertEquals("zip", saved.extension)

            // Check zip contains folder and note
            val zipStream = ZipInputStream(saved.bytes.inputStream())
            val entries = mutableListOf<String>()
            var entry = zipStream.nextEntry
            while (entry != null) {
                entries += entry.name
                entry = zipStream.nextEntry
            }
            assertTrue(entries.any { "TestNote.md" in it }, "Zip entries should contain TestNote.md: $entries")
        }
    }

    // 7. The shortcuts list shows Cmd on the desktop.
    @Test
    fun shortcutsListShowsCmdOnTheDesktop() {
        TestScene {
            NoteeTheme {
                SettingsScreen(
                    onClose = {},
                    userPreferencesRepository = preferences,
                    noteRepository = app.noteRepository,
                    sharedComponentViewModel = app.sharedComponentViewModel,
                    fileStorageManager = app.fileStorageManager,
                    initialExpandedSections = setOf(SettingsSection.SHORTCUTS),
                )
            }
        }.use { scene ->
            assertTrue(
                scene.texts.any { "Cmd" in it.first },
                "Shortcuts list should display 'Cmd' on desktop, found texts: ${scene.texts.map { it.first }}"
            )
        }
    }

    // 8. Contacter le support opens the mailto link (use a fake UriHandler in the test).
    @Test
    fun contactSupportOpensMailtoLink() = runBlocking {
        val openedUri = AtomicReference<String?>()
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUri.set(uri)
            }
        }

        TestScene {
            androidx.compose.runtime.CompositionLocalProvider(LocalUriHandler provides fakeUriHandler) {
                NoteeTheme {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = preferences,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        initialExpandedSections = setOf(SettingsSection.ABOUT),
                    )
                }
            }
        }.use { scene ->
            val contactText = getString(Res.string.settings_contact_support)
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == contactText } == true
            }
            showTheAnimationsToTheEnd(scene)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == contactText } == true
            }

            app.waitUntil("support mailto opened") { openedUri.get() != null }
            assertEquals("mailto:noteelus-support@googlegroups.com", openedUri.get())
        }
    }

    @Test
    fun contactSupportCopiesEmailWhenNoMailAppCanOpenUri() = runBlocking {
        val copiedText = AtomicReference<String?>()
        val failingUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                throw IllegalArgumentException("Can't open $uri.")
            }
        }
        val fakeClipboard = object : ClipboardManager {
            override fun getText(): AnnotatedString? = copiedText.get()?.let { AnnotatedString(it) }
            override fun setText(annotatedString: AnnotatedString) {
                copiedText.set(annotatedString.text)
            }
        }

        TestScene {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalUriHandler provides failingUriHandler,
                LocalClipboardManager provides fakeClipboard,
            ) {
                NoteeTheme {
                    SettingsScreen(
                        onClose = {},
                        userPreferencesRepository = preferences,
                        noteRepository = app.noteRepository,
                        sharedComponentViewModel = app.sharedComponentViewModel,
                        fileStorageManager = app.fileStorageManager,
                        initialExpandedSections = setOf(SettingsSection.ABOUT),
                    )
                }
            }
        }.use { scene ->
            val contactText = getString(Res.string.settings_contact_support)
            val copiedMessage = getString(Res.string.settings_contact_support_copied, "noteelus-support@googlegroups.com")
            scene.scrollIntoView { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == contactText } == true
            }
            showTheAnimationsToTheEnd(scene)
            scene.clickOn { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == contactText } == true
            }

            app.waitUntil("support email copied") { copiedText.get() != null }
            assertEquals("noteelus-support@googlegroups.com", copiedText.get())
            app.waitUntil("copied description shown") { scene.texts.any { it.first == copiedMessage } }
        }
    }
}
