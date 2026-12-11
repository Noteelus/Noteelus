package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.noteCountsOf
import com.melanoxy.noteelus.ui.screens.composition.PaneNoteHeader
import com.melanoxy.noteelus.ui.screens.composition.PaneNoteHeaderController
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_new_note
import noteelus.composeapp.generated.resources.footer_characters
import noteelus.composeapp.generated.resources.footer_lines
import noteelus.composeapp.generated.resources.footer_media
import noteelus.composeapp.generated.resources.footer_words
import noteelus.composeapp.generated.resources.pane_header_switch_note
import noteelus.composeapp.generated.resources.tab_bar_next_note
import noteelus.composeapp.generated.resources.tab_bar_previous_note
import org.jetbrains.compose.resources.getPluralString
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
    fun countsAreWordsCharactersLinesAndMedia() {
        assertEquals(NoteCounts(0, 0, 0, 0), noteCountsOf(""))
        assertEquals(NoteCounts(3, 5, 2, 0), noteCountsOf("a b\nc"))
        assertEquals(NoteCounts(0, 4, 2, 0), noteCountsOf("  \n "))
        assertEquals(NoteCounts(2, 9, 1, 0), noteCountsOf("été\tvoilà"))

        val img1 = "11111111-1111-1111-1111-111111111111.png"
        val vid1 = "22222222-2222-2222-2222-222222222222.mp4"
        val aud1 = "33333333-3333-3333-3333-333333333333.wav"
        val pdf1 = "44444444-4444-4444-4444-444444444444.pdf"
        val mapImg = "55555555-5555-5555-5555-555555555555.jpg"

        assertEquals(1, noteCountsOf("![photo]($img1)").media)
        val noteWithMedia = """
            Intro
            ![photo]($img1) ![again]($img1){crop=0,0,50,50}
            ![video]($vid1){w=50%}
            ![audio]($aud1)
            ![doc]($pdf1)
            ![web](https://example.com/a.png)
            ![bad](../$img1)
            ```map-2d Trip
            - Stop
              ![map]($mapImg)
              ![dup]($img1)
            ```
        """.trimIndent()
        assertEquals(5, noteCountsOf(noteWithMedia).media)
    }

    @Test
    fun theFooterCountsTheOpenNote() = runBlocking {
        val img = "11111111-1111-1111-1111-111111111111.png"
        val (_, notes) = app.folder(
            "Folder",
            "Note" to "un deux trois\nquatre",
            "WithMedia" to "un deux\n![photo]($img)",
        )
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        val counts = app.sharedComponentViewModel.twoPaneLayoutUiState.noteCountsStateFlow
        app.waitUntil("the footer counts the note") { counts.value == NoteCounts(4, 20, 2, 0) }

        app.noteRepository.noteEditorSession.openNote(notes[1].id)
        app.waitUntil("the footer counts the note's media") { counts.value.media == 1 }
    }

    @Test
    fun theFooterHidesZeroCounts() = runBlocking {
        val countsFlow = MutableStateFlow(NoteCounts(0, 0, 0, 0))
        val uiState = TwoPaneLayoutUiState(
            twoPaneLayoutEventSharedFlow = MutableSharedFlow(),
            isOnMinimalistVersionStateFlow = MutableStateFlow(false),
            isSecondScreenToFoldStateFlow = MutableStateFlow(false),
            onUnFoldSecondScreen = {},
            paneIndexStateFlow = MutableStateFlow(0),
            noteCountsStateFlow = countsFlow,
        )
        val actionBarUiState = ActionBarUiState(
            actionStateItems = emptyList(),
            explorerToolItem = emptyList(),
            onActionClick = {},
            explorerEventSharedFlow = MutableSharedFlow(),
        )

        suspend fun words(n: Int) = getPluralString(Res.plurals.footer_words, n, n)
        suspend fun chars(n: Int) = getPluralString(Res.plurals.footer_characters, n, n)
        suspend fun lines(n: Int) = getPluralString(Res.plurals.footer_lines, n, n)
        suspend fun media(n: Int) = getPluralString(Res.plurals.footer_media, n, n)

        TestScene {
            NoteeTheme {
                TwoPaneLayout(
                    modifier = Modifier.fillMaxSize(),
                    twoPaneLayoutUiState = uiState,
                    actionBarUiState = actionBarUiState,
                    firstContent = { Box(Modifier.fillMaxSize()) },
                    secondContent = { Box(Modifier.fillMaxSize()) },
                    actionBar = {},
                )
            }
        }.use { scene ->
            scene.renderFrame()
            assertEquals(emptyList(), scene.texts.map { it.first })

            countsFlow.value = NoteCounts(0, 4, 2, 0)
            scene.renderFrame()
            assertEquals(listOf(listOf(chars(4), lines(2)).joinToString(" • ")), scene.texts.map { it.first })

            countsFlow.value = NoteCounts(4, 20, 2, 0)
            scene.renderFrame()
            assertEquals(listOf(listOf(words(4), chars(20), lines(2)).joinToString(" • ")), scene.texts.map { it.first })

            countsFlow.value = NoteCounts(4, 20, 2, 1)
            scene.renderFrame()
            assertEquals(listOf(listOf(words(4), chars(20), lines(2), media(1)).joinToString(" • ")), scene.texts.map { it.first })
        }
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
        val (_, notes) = app.folder("Dossier", "Alpha" to "un", "Bravo" to "deux", "Charlie" to "trois")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        app.settle()

        var locked by mutableStateOf(false)
        val previousDesc = getString(Res.string.tab_bar_previous_note)
        val nextDesc = getString(Res.string.tab_bar_next_note)
        val switcherDesc = getString(Res.string.pane_header_switch_note)
        val titleMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
        }
        val titleFieldMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title_field"
        }
        val switcherMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher"
        }
        val deleteMatcher: (Long) -> (SemanticsNode) -> Boolean = { noteId ->
            { node -> node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher_delete_$noteId" }
        }
        val descMatcher: (String) -> (SemanticsNode) -> Boolean = { desc ->
            { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(desc) == true }
        }

        TestScene(900, 300) {
            NoteeTheme {
                val scope = rememberCoroutineScope()
                val controller = remember {
                    PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
                }
                MacTitleBar(
                    isAlwaysOnTop = false,
                    onTogglePin = {},
                    isLocked = locked,
                    leftContent = {
                        Spacer(Modifier.width(76.dp))
                        PaneNoteHeader(controller)
                    },
                )
            }
        }.use { screen ->
            app.waitUntil("title shows in MacTitleBar") {
                screen.boundsOf(titleMatcher) != null
            }
            app.settle()
            screen.clockMillis += 500
            app.settle()
            val titleBounds = checkNotNull(screen.boundsOf(titleMatcher))
            // Placed to the right of the 76.dp traffic-light spacer; chevron is hidden at rest
            assertTrue(titleBounds.left >= 76f, "expected title past traffic lights spacer, left=${titleBounds.left}")
            assertNull(screen.boundsOf(switcherMatcher), "chevron switcher should be hidden at rest")
            assertNull(screen.boundsOf(descMatcher(switcherDesc)))
            assertNull(screen.boundsOf(descMatcher(previousDesc)))
            assertNull(screen.boundsOf(descMatcher(nextDesc)))

            // Hovering the title reveals the chevron on its right, and does not show < or > arrows
            screen.hoverAt(titleBounds.center.x, titleBounds.center.y)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("hovering title reveals switcher in MacTitleBar") {
                screen.boundsOf(switcherMatcher) != null
            }
            val switcherBounds = checkNotNull(screen.boundsOf(switcherMatcher))
            assertTrue(
                switcherBounds.left >= titleBounds.right - 1f,
                "expected MacTitleBar note switcher to the right of title (switcherLeft=${switcherBounds.left}, titleRight=${titleBounds.right})",
            )
            assertTrue(screen.boundsOf(descMatcher(switcherDesc)) != null)
            assertNull(screen.boundsOf(descMatcher(previousDesc)))
            assertNull(screen.boundsOf(descMatcher(nextDesc)))

            // Moving pointer away hides the chevron again
            screen.hoverAt(titleBounds.center.x, 200f)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("leaving header hides switcher in MacTitleBar") {
                screen.boundsOf(switcherMatcher) == null
            }

            // Re-hover to open dropdown and verify hover-only delete trash icon on entries
            screen.hoverAt(titleBounds.center.x, titleBounds.center.y)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("switcher reappears on hover") { screen.boundsOf(switcherMatcher) != null }

            // Clicking the switcher opens a list of all sibling notes; hovering an item reveals its trash icon
            screen.clickOn(switcherMatcher)
            app.waitUntil("MacTitleBar switcher lists all sibling notes") {
                screen.popupTexts.map { it.first }.containsAll(listOf("Alpha", "Bravo", "Charlie"))
            }
            assertNull(screen.boundsOf(deleteMatcher(notes[0].id)))
            assertNull(screen.boundsOf(deleteMatcher(notes[1].id)))
            assertNull(screen.boundsOf(deleteMatcher(notes[2].id)))

            val bravoEntry = screen.popupTexts.first { it.first == "Bravo" }.second.center
            screen.hoverAt(bravoEntry.x, bravoEntry.y)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("hovering Bravo reveals its delete trash icon") {
                screen.boundsOf(deleteMatcher(notes[1].id)) != null
            }
            assertNull(screen.boundsOf(deleteMatcher(notes[0].id)))
            assertNull(screen.boundsOf(deleteMatcher(notes[2].id)))
            assertTrue(screen.boundsOf(switcherMatcher) != null, "chevron stays visible while dropdown is open")

            // Clicking switcher again while open dismisses cleanly without bouncing back open
            val openSwitcherCenter = checkNotNull(screen.boundsOf(switcherMatcher)).center
            screen.hoverAt(openSwitcherCenter.x, openSwitcherCenter.y)
            app.settle()
            screen.clickOn(switcherMatcher)
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            app.waitUntil("clicking switcher while open dismisses popup") { screen.popupCount == 0 }

            // Reopening after the dismiss guard works and jumps directly to Charlie
            Thread.sleep(220)
            screen.hoverAt(titleBounds.center.x, titleBounds.center.y)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("switcher visible on hover before reopen") { screen.boundsOf(switcherMatcher) != null }
            screen.clickOn(switcherMatcher)
            app.waitUntil("MacTitleBar switcher reopens cleanly") {
                screen.popupTexts.map { it.first }.containsAll(listOf("Alpha", "Bravo", "Charlie"))
            }
            val charlieEntry = screen.popupTexts.first { it.first == "Charlie" }.second.center
            screen.clickAt(charlieEntry.x, charlieEntry.y)
            app.waitUntil("switched to third note via MacTitleBar") {
                app.noteRepository.noteEditorSession.editorStateFlow.value.noteId == notes[2].id &&
                    screen.boundsOf {
                        titleMatcher(it) && it.config.getOrNull(SemanticsProperties.Text) == listOf(AnnotatedString("Charlie"))
                    } != null
            }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            app.waitUntil("MacTitleBar switcher popup closes") { screen.popupCount == 0 }

            // Double-click inline rename in MacTitleBar
            val charlieBounds = checkNotNull(screen.boundsOf(titleMatcher))
            screen.clickAt(charlieBounds.center.x, charlieBounds.center.y)
            Thread.sleep(80)
            screen.clickAt(charlieBounds.center.x, charlieBounds.center.y)
            app.waitUntil("inline rename field opens in MacTitleBar") { screen.boundsOf(titleFieldMatcher) != null }
            screen.typeText("Modifiée")
            screen.pressKey(Key.Enter)
            app.waitUntil("renamed note persists from MacTitleBar") {
                app.noteRepository.getNoteById(notes[2].id).first()?.title == "Modifiée" &&
                    screen.boundsOf {
                        titleMatcher(it) && it.config.getOrNull(SemanticsProperties.Text) == listOf(AnnotatedString("Modifiée"))
                    } != null
            }

            // Locked state hides leftContent completely
            app.ui { locked = true }
            app.waitUntil("MacTitleBar hides note header when locked") {
                screen.boundsOf(titleMatcher) == null && screen.boundsOf(switcherMatcher) == null
            }
        }
    }

    @Test
    fun thePaneNoteHeaderAllowsCreatingNoteFromSingleNoteFolder() = runBlocking {
        val (folder, notes) = app.folder("Seule", "Unique" to "texte")
        app.noteRepository.noteEditorSession.openNote(notes[0].id)
        app.settle()

        val newNoteLabel = getString(Res.string.action_item_new_note)
        val titleMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
        }
        val switcherMatcher = { node: SemanticsNode ->
            node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher"
        }

        TestScene(600, 300) {
            NoteeTheme {
                val scope = rememberCoroutineScope()
                val controller = remember {
                    PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
                }
                MacTitleBar(
                    isAlwaysOnTop = false,
                    onTogglePin = {},
                    leftContent = { PaneNoteHeader(controller) },
                )
            }
        }.use { screen ->
            app.waitUntil("single note title shows") { screen.boundsOf(titleMatcher) != null }
            assertNull(screen.boundsOf(switcherMatcher), "switcher should stay hidden at rest")

            val singleTitleBounds = checkNotNull(screen.boundsOf(titleMatcher))
            screen.hoverAt(singleTitleBounds.center.x, singleTitleBounds.center.y)
            app.settle()
            screen.clockMillis += 500
            app.settle()
            app.waitUntil("switcher appears on hover for single writable note") {
                screen.boundsOf(switcherMatcher) != null
            }

            screen.clickOn(switcherMatcher)
            app.waitUntil("dropdown lists current note and New note action") {
                screen.popupTexts.map { it.first }.containsAll(listOf("Unique", newNoteLabel))
            }

            val newNoteEntry = screen.popupTexts.last { it.first == newNoteLabel }.second.center
            screen.clickAt(newNoteEntry.x, newNoteEntry.y)
            app.waitUntil("new note created in folder and opened") {
                val folderNotes = app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first()
                folderNotes.size == 2 && app.noteRepository.noteEditorSession.editorStateFlow.value.noteId != notes[0].id
            }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()
            app.waitUntil("switcher popup closes after creating note") { screen.popupCount == 0 }
        }
    }

    @Test
    fun thePaneNoteHeaderHidesSwitcherWhenOnlyOneReadOnlyNoteExists() = runBlocking {
        val (_, notes) = app.folder("Lecture", "Unique" to "texte")
        val session = app.noteRepository.noteEditorSession
        val previousReadOnlyNoteIds = session.readOnlyNoteIds
        session.readOnlyNoteIds = { setOf(notes[0].id) }
        try {
            session.openNote(notes[0].id)
            app.settle()

            val titleMatcher = { node: SemanticsNode ->
                node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_title"
            }
            val switcherMatcher = { node: SemanticsNode ->
                node.config.getOrNull(SemanticsProperties.TestTag) == "pretty_top_bar_note_switcher"
            }

            TestScene(600, 120) {
                NoteeTheme {
                    val scope = rememberCoroutineScope()
                    val controller = remember {
                        PaneNoteHeaderController(app.noteRepository, app.userPreferencesRepository, app.noteeManager, scope)
                    }
                    MacTitleBar(
                        isAlwaysOnTop = false,
                        onTogglePin = {},
                        leftContent = { PaneNoteHeader(controller) },
                    )
                }
            }.use { screen ->
                app.waitUntil("single read-only note title shows") { screen.boundsOf(titleMatcher) != null }
                val singleTitleBounds = checkNotNull(screen.boundsOf(titleMatcher))
                screen.hoverAt(singleTitleBounds.center.x, singleTitleBounds.center.y)
                app.settle()
                screen.clockMillis += 500
                app.settle()
                assertNull(screen.boundsOf(switcherMatcher), "switcher should stay hidden for a single read-only note even on hover")
            }
        } finally {
            session.readOnlyNoteIds = previousReadOnlyNoteIds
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
