package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeColors
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

// The cell that has the focus has a ring in the accent, as a spreadsheet's cell, and a text it
// refuses turns that ring red, in both themes
class TableCellRingTest {

    // A {bg=red} alone in a cell would read as cell settings instead of text, so it is refused
    private val note = "| a | b |\n|---|---|\n| {bg=red | 2 |"

    private fun near(a: Color, b: Color) =
        abs(a.red - b.red) < 0.03f && abs(a.green - b.green) < 0.03f && abs(a.blue - b.blue) < 0.03f

    private fun checkTheRing(themeMode: ThemeMode, colors: NoteeColors) = runBlocking {
        val app = EditorTestApp()
        // The pane's texts take their colours from the app's own setting, so it is set too
        app.userPreferencesRepository.setThemeMode(themeMode)
        app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
        val handler = object : UriHandler { override fun openUri(uri: String) {} }
        val scene = TestScene {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                NoteeTheme(themeMode = themeMode, darkBackground = DarkBackground.Graphite) {
                    CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                }
            }
        }
        try {
            val (folder, notes) = app.folder("Folder", "Note" to note)
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText(note)
            app.waitUntil("the table is drawn") { scene.texts.any { it.first == "{bg=red" } }
            val cell = scene.texts.first { it.first == "{bg=red" }.second
            // The cell's left edge is its padding away from its text, 8 dp
            val ringX = cell.left.toInt() - 8 + 1
            val ringY = cell.center.y.toInt()
            assertTrue(!near(scene.colorAt(ringX, ringY), colors.accent), "no ring without the focus")

            scene.clickAt(cell.center.x, cell.center.y)
            app.waitUntil("the cell has the focus") { scene.textFields.any { it.first == "{bg=red" } }
            app.waitUntil("the ring is in the accent, it is ${scene.colorAt(ringX, ringY)}") {
                near(scene.colorAt(ringX, ringY), colors.accent)
            }

            scene.typeText("}")
            app.waitUntil("the ring of a refused text is red, it is ${scene.colorAt(ringX, ringY)}") {
                near(scene.colorAt(ringX, ringY), colors.error)
            }
            assertTrue(
                scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "{bg=red}" }.isNotEmpty(),
                "the refused text stays in the cell"
            )
        } finally {
            scene.close()
            app.close()
        }
    }

    @Test
    fun theRingIsTheAccentAndARefusedTextTurnsItRedInTheLightTheme() =
        checkTheRing(ThemeMode.Light, lightNoteeColors())

    @Test
    fun theRingIsTheAccentAndARefusedTextTurnsItRedInTheDarkTheme() =
        checkTheRing(ThemeMode.Dark, darkNoteeColors(DarkBackground.Graphite))
}
