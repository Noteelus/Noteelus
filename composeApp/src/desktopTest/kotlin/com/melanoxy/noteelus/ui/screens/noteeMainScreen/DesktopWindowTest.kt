package com.melanoxy.noteelus.ui.screens.noteeMainScreen

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.NoteCounts
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.noteCountsOf
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// The Mac's window: the pin that keeps it on top, Réglages asked for by the app menu, and the counts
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
    fun thePinKeepsTheWindowOnTopAndBack() = runBlocking {
        val uiState = app.compositionViewModel.compositionUiState
        TestScene { NoteeTheme { CompositionScreen(compositionUiState = uiState) } }.use { screen ->
            fun clickPin() = screen.clickOn {
                val label = it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                "windows" in label || "fenêtres" in label
            }
            suspend fun alwaysOnTop() = app.userPreferencesRepository.userPreferencesFlow.first().noteeIsAlwaysOnTop

            assertEquals(false, alwaysOnTop())
            clickPin()
            app.waitUntil("the window is kept on top") { uiState.isAlwaysOnTopStateFlow.value }
            assertEquals(true, alwaysOnTop())

            clickPin()
            app.waitUntil("the window is no longer kept on top") { !uiState.isAlwaysOnTopStateFlow.value }
            assertEquals(false, alwaysOnTop())
        }
    }
}
