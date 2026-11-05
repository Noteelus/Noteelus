package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.NoteCounts
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.noteCountsOf
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.window.TitleBarPin
import com.melanoxy.noteelus.ui.window.toggleAlwaysOnTop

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
}
