package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.App
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.NoteCounts
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.noteCountsOf
import com.melanoxy.noteelus.ui.screens.composition.HoverablePaneNoteHeader
import com.melanoxy.noteelus.ui.screens.composition.PaneNoteHeaderController
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.tab_bar_next_note
import noteelus.composeapp.generated.resources.tab_bar_previous_note
import org.jetbrains.compose.resources.getString
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.window.WindowState
import com.melanoxy.noteelus.data.local.domain.model.NotesTree
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.actionBar.DesktopActionBar
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.window.MacTitleBar
import com.melanoxy.noteelus.ui.window.TitleBarPin
import com.melanoxy.noteelus.ui.window.onWindowDeiconified
import com.melanoxy.noteelus.ui.window.onWindowIconified
import com.melanoxy.noteelus.ui.window.reopenWindowFromDock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.window_always_on_top
import java.awt.Frame
import java.awt.GraphicsEnvironment

// The Mac's window: the title bar's pin that keeps it on top, the « + » past the last tab, Réglages asked for by the app menu, and the counts
// of the open note in the footer
class DesktopWindowTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    @Test
    fun countsAreWordsCharactersAndLines() {
        assertEquals(NoteCounts(0, 0, 0), noteCountsOf(""))
        assertEquals(NoteCounts(3, 5, 2), noteCountsOf("a b\nc"))
        assertEquals(NoteCounts(0, 4, 2), noteCountsOf("  \n "))
        assertEquals(NoteCounts(2, 9, 1), noteCountsOf("été\tvoilà"))
    }

    @Test
    fun theFooterCountsTheOpenNote() = runBlocking {
        val (_, notes) = app.folder("Folder", "Note" to "un deux trois\nquatre")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        val counts = app.sharedComponentViewModel.twoPaneLayoutUiState.noteCountsStateFlow
        app.waitUntil("the footer counts the note") { counts.value == NoteCounts(4, 20, 2) }
    }

    @Test
    fun theAppMenusReglagesOpensTheSettings() = runBlocking {
        val settings = app.sharedComponentViewModel.isSettingsOpenStateFlow
        assertEquals(false, settings.value)
        app.noteeManager.requestSettings()
        app.waitUntil("Réglages are open") { settings.value }
    }

    @Test
    fun theTitleBarPinKeepsTheWindowOnTopAndBack() = runBlocking {
        val preferences = app.userPreferencesRepository
        TestScene {
            NoteeTheme {
                val isOnTop by remember { preferences.userPreferencesFlow.map { it.noteeIsAlwaysOnTop } }
                    .collectAsState(initial = false)
                val scope = rememberCoroutineScope()
                TitleBarPin(isAlwaysOnTop = isOnTop, onToggle = { scope.launch { preferences.toggleAlwaysOnTop() } })
            }
        }.use { screen ->
            fun clickPin() = screen.clickOn {
                val label = it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                "windows" in label || "fenêtres" in label
            }
            suspend fun alwaysOnTop() = preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop

            assertEquals(false, alwaysOnTop())
            clickPin()
            app.waitUntil("the window is kept on top") { alwaysOnTop() }

            clickPin()
            app.waitUntil("the window is no longer kept on top") { !alwaysOnTop() }
        }
    }

    @Test
    fun theExplorerBarPinOnWindowsKeepsTheWindowOnTopAndBack() = runBlocking {
        val preferences = app.userPreferencesRepository
        val pinLabel = getString(Res.string.window_always_on_top)
        fun isPin(node: SemanticsNode) =
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(pinLabel) == true

        fun barState() = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = {},
            explorerEventSharedFlow = MutableSharedFlow(),
            explorerTreeStateFlow = MutableStateFlow(NotesTree()),
            isExplorerOpenStateFlow = MutableStateFlow(true),
        )

        // On Mac, the pin lives in MacTitleBar, not in the explorer bar
        TestScene(width = 480, height = 600) {
            NoteeTheme {
                DesktopActionBar(
                    modifier = Modifier.fillMaxHeight(),
                    actionBarUiState = barState(),
                    isMac = true,
                )
            }
        }.use { screen ->
            screen.renderFrame()
            assertNull(screen.boundsOf(::isPin), "Mac explorer bar should not duplicate the title bar pin")
        }

        // On Windows/Linux, the pin sits in the explorer bar beside the padlock and gear
        TestScene(width = 480, height = 600) {
            NoteeTheme {
                DesktopActionBar(
                    modifier = Modifier.fillMaxHeight(),
                    actionBarUiState = barState(),
                    isMac = false,
                )
            }
        }.use { screen ->
            suspend fun alwaysOnTop() = preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop

            app.waitUntil("the pin is shown in the explorer bar") { screen.boundsOf(::isPin) != null }
            assertEquals(false, alwaysOnTop())

            screen.clickOn(::isPin)
            app.waitUntil("the window is kept on top") { alwaysOnTop() }
            app.waitUntil("the pin reflects selected state") {
                var selected = false
                screen.boundsOf { node -> isPin(node).also { if (it) selected = node.config.getOrNull(SemanticsProperties.Selected) == true } }
                selected
            }

            screen.clickOn(::isPin)
            app.waitUntil("the window is no longer kept on top") { !alwaysOnTop() }
        }
    }

    @Test
    fun aPlusShowsPastTheLastTabAndAddsANote() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "text")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        app.settle()

        TestScene { NoteeTheme { NoteeTabContent(noteeTabUiState = app.tabs) } }.use { screen ->
            fun plus() = screen.boundsOf {
                val label = it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                "New note" in label || "Nouvelle note" in label
            }
            fun tabBounds() = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Note" } == true
            }
            app.waitUntil("the tab is shown") { tabBounds() != null }
            val tab = checkNotNull(tabBounds())
            assertNull(plus(), "the plus waits for the mouse")

            screen.hoverAt(tab.right + 30f, tab.center.y)
            app.waitUntil("the plus shows past the last tab") { plus() != null }

            screen.clickOn {
                val label = it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                "New note" in label || "Nouvelle note" in label
            }
            app.waitUntil("a second note is in the folder") {
                app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().size == 2
            }
        }
    }

    // The gear at the top of the explorer opens Réglages, as Cmd+, does
    @Test
    fun theExplorersGearOpensReglages() = runBlocking {
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            fun icon(name: String): (SemanticsNode) -> Boolean = { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(name) == true
            }
            app.waitUntil("the menu is shown") { screen.boundsOf(icon("Ouvrir ou fermer l'explorateur")) != null }
            screen.clickOn(icon("Ouvrir ou fermer l'explorateur"))
            app.waitUntil("the explorer opens, its gear with it") { screen.boundsOf(icon("Réglages")) != null }
            screen.clockMillis += 5_000 // the explorer's opening, played to its end
            app.settle()
            screen.clickOn(icon("Réglages"))
            app.waitUntil("Réglages are open") { app.sharedComponentViewModel.isSettingsOpenStateFlow.value }
            fun shows(text: String) = screen.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.equals(text, ignoreCase = true) } == true
            } != null
            app.settle(); screen.clockMillis += 5_000; app.settle()
            // « Nom » is the explorer's sort selector, which Réglages replace
            app.waitUntil("Réglages show in the left panel, in the explorer's place") { shows("Réglages") && !shows("Nom") }

            // The gear again: back to the explorer, the panel still open
            screen.clickOn(icon("Réglages"))
            app.waitUntil("back to the explorer") { !app.sharedComponentViewModel.isSettingsOpenStateFlow.value && shows("Nom") }

            // Réglages again, then the menu: the panel closes, Réglages with it
            screen.clickOn(icon("Réglages"))
            app.waitUntil("Réglages again") { app.sharedComponentViewModel.isSettingsOpenStateFlow.value }
            screen.clickOn(icon("Ouvrir ou fermer l'explorateur"))
            app.waitUntil("the menu closes Réglages") { !app.sharedComponentViewModel.isSettingsOpenStateFlow.value }
        }
    }

    @Test
    fun theMacTitleBarHostsMaximizedNoteTitleNavAndRename() = runBlocking {
        val (_, notes) = app.folder("Dossier", "Alpha" to "un", "Bravo" to "deux")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        app.settle()

        var locked by mutableStateOf(false)
        val previousDesc = getString(Res.string.tab_bar_previous_note)
        val nextDesc = getString(Res.string.tab_bar_next_note)
        val titleMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
        }
        val titleFieldMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title_field"
        }
        val descMatcher: (String) -> (SemanticsNode) -> Boolean = { desc ->
            { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true }
        }

        TestScene(900, 120) {
            NoteeTheme {
                val scope = rememberCoroutineScope()
                val controller = remember {
                    PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
                }
                val noteTitle by controller.noteTitleStateFlow.collectAsState()
                val canNavigate by controller.canNavigateNotesStateFlow.collectAsState()
                MacTitleBar(
                    isAlwaysOnTop = false,
                    onTogglePin = {},
                    isLocked = locked,
                    leftContent = {
                        Spacer(Modifier.width(76.dp))
                        HoverablePaneNoteHeader(
                            noteTitle = noteTitle,
                            canNavigateNotes = canNavigate,
                            onPreviousNoteClick = { controller.moveCurrentNoteBy(-1) },
                            onNextNoteClick = { controller.moveCurrentNoteBy(1) },
                            onRenameNote = controller::renameCurrentNote,
                        )
                    },
                )
            }
        }.use { screen ->
            app.waitUntil("title shows in MacTitleBar") { screen.boundsOf(titleMatcher) != null }
            val titleBounds = checkNotNull(screen.boundsOf(titleMatcher))
            // Placed to the right of the 76.dp traffic-light spacer
            assertTrue(titleBounds.left >= 76f, "expected title past traffic lights spacer, left=${titleBounds.left}")
            assertNull(screen.boundsOf(descMatcher(previousDesc)))
            assertNull(screen.boundsOf(descMatcher(nextDesc)))

            // Hover reveals sibling nav arrows to the left of the title and switches notes without shifting chevrons
            screen.hoverAt(titleBounds.center.x, titleBounds.center.y)
            app.waitUntil("nav arrows appear on hover") {
                screen.boundsOf(descMatcher(previousDesc)) != null && screen.boundsOf(descMatcher(nextDesc)) != null
            }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            val prevBoundsAlpha = checkNotNull(screen.boundsOf(descMatcher(previousDesc)))
            val nextBoundsAlpha = checkNotNull(screen.boundsOf(descMatcher(nextDesc)))
            val hoveredTitleBounds = checkNotNull(screen.boundsOf(titleMatcher))
            assertTrue(prevBoundsAlpha.left >= 76f, "expected chevrons past traffic lights spacer, left=${prevBoundsAlpha.left}")
            assertTrue(
                nextBoundsAlpha.right <= hoveredTitleBounds.left + 1f,
                "expected MacTitleBar nav chevrons to the left of title (nextRight=${nextBoundsAlpha.right}, titleLeft=${hoveredTitleBounds.left})",
            )

            screen.clickOn(descMatcher(nextDesc))
            app.waitUntil("switched to second note via MacTitleBar") {
                app.noteRepository.noteEditorSession.editorStateFlow.value.noteId == notes[1].id &&
                    screen.boundsOf {
                        titleMatcher(it) && it.config.getOrNull(SemanticsProperties.Text) == listOf(AnnotatedString("Bravo"))
                    } != null
            }

            // Double-click inline rename in MacTitleBar
            val bravoBounds = checkNotNull(screen.boundsOf(titleMatcher))
            screen.clickAt(bravoBounds.center.x, bravoBounds.center.y)
            Thread.sleep(80)
            screen.clickAt(bravoBounds.center.x, bravoBounds.center.y)
            app.waitUntil("inline rename field opens in MacTitleBar") { screen.boundsOf(titleFieldMatcher) != null }
            screen.typeText("Modifiée")
            screen.pressKey(Key.Enter)
            app.waitUntil("renamed note persists from MacTitleBar") {
                app.noteRepository.getNoteById(notes[1].id).first()?.title == "Modifiée" &&
                    screen.boundsOf {
                        titleMatcher(it) && it.config.getOrNull(SemanticsProperties.Text) == listOf(AnnotatedString("Modifiée"))
                    } != null
            }

            // Locked state hides leftContent completely
            app.ui { locked = true }
            app.waitUntil("MacTitleBar hides note header when locked") { screen.boundsOf(titleMatcher) == null }
        }
    }

    @Test
    fun minimizedAlwaysOnTopWindowDropsPinInDockAndReopensToTheFront() {
        if (GraphicsEnvironment.isHeadless()) return
        var toFrontCalls = 0
        val frame = object : Frame() {
            override fun toFront() {
                toFrontCalls++
                super.toFront()
            }
        }
        try {
            val state = WindowState(isMinimized = false)
            frame.isAlwaysOnTop = true

            // Minimizing drops always-on-top while in the Dock
            onWindowIconified(frame)
            assertFalse(frame.isAlwaysOnTop)

            // Clicking the Dock icon while minimized unminimizes, restores always-on-top, and brings to front
            frame.extendedState = Frame.ICONIFIED
            state.isMinimized = true
            reopenWindowFromDock(frame, state, isAlwaysOnTop = true)
            assertFalse(state.isMinimized)
            assertEquals(0, frame.extendedState and Frame.ICONIFIED)
            assertTrue(frame.isAlwaysOnTop)
            assertEquals(1, toFrontCalls)

            // Unminimizing directly from the Dock also restores always-on-top and brings to front
            frame.isAlwaysOnTop = false
            state.isMinimized = true
            onWindowDeiconified(frame, state, isAlwaysOnTop = true)
            assertFalse(state.isMinimized)
            assertTrue(frame.isAlwaysOnTop)
            assertEquals(2, toFrontCalls)
        } finally {
            frame.dispose()
        }
    }
}
