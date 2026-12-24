package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test

// A tap of a finger, or a click, in the gap between two blocks of the pane (the Pixel pass,
// finding 9): the caret leaves the paragraph it was in, for the empty line there or for a line
// opened there, so that what is typed never lands in that paragraph
class PaneGapTapTest {

    private val app = EditorTestApp()
    private val session = app.noteRepository.noteEditorSession

    private val platformUriHandler = object : UriHandler {
        override fun openUri(uri: String) {}
    }

    // The pane of a phone, its blocks those of a touch screen
    private val scene = TestScene {
        CompositionLocalProvider(LocalUriHandler provides platformUriHandler, LocalPaneIsTouch provides true) {
            NoteeTheme {
                CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
            }
        }
    }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private var notes = 0

    private suspend fun openNote(text: String) {
        val (folder, opened) = app.folder("Folder ${notes++}", "Note" to text)
        app.ui { app.clickNote(folder, opened[0]) }
        app.waitForEditorText(text)
        settled()
    }

    // The clock moves on too: a pane still scrolling to its caret stops at the next touch and takes it
    private suspend fun settled() = repeat(3) { app.settle(); scene.clockMillis += 1_000; scene.renderFrame(); Thread.sleep(50) }

    private fun boundsOf(text: String): Rect {
        scene.renderFrame()
        return scene.texts.first { it.first == text }.second
    }

    private fun tap(at: Offset) = scene.touch(listOf(at, at))

    // The caret in « Avant » first, as on the phone, then a tap in the gap under it
    private suspend fun tapTheGapUnderAvant(note: String, isFinger: Boolean = true) {
        openNote(note)
        val avant = boundsOf("Avant")
        if (isFinger) tap(Offset(avant.right - 2f, avant.center.y)) else scene.clickAt(avant.right - 2f, avant.center.y)
        app.waitUntil("« Avant » has the caret") { scene.renderFrame(); scene.focusedFieldText == "Avant" }
        settled()
        val gap = Offset(400f, avant.bottom + 3f)
        if (isFinger) tap(gap) else scene.clickAt(gap.x, gap.y)
        app.waitUntil("the caret left « Avant »") { scene.renderFrame(); scene.focusedFieldText == "" }
        settled()
    }

    private suspend fun undo(note: String) {
        app.ui { session.undo(app.bufferId) }
        app.waitForEditorText(note)
    }

    @Test
    fun aTapBetweenTwoParagraphsOpensALineThere() = runBlocking {
        val note = "Avant\n\nAprès"
        tapTheGapUnderAvant(note)
        scene.typeText("Milieu")
        app.waitForEditorText("Avant\n\nMilieu\n\nAprès")
        undo(note)
    }

    // The same with the mouse: the desktop and the phone follow one rule
    @Test
    fun aClickBetweenTwoParagraphsOpensALineThere() = runBlocking {
        val note = "Avant\n\nAprès"
        tapTheGapUnderAvant(note, isFinger = false)
        scene.typeText("Milieu")
        app.waitForEditorText("Avant\n\nMilieu\n\nAprès")
        undo(note)
    }

    // Where the note has an empty line there, the caret goes on it and nothing is opened
    @Test
    fun aTapOverAnEmptyLinePutsTheCaretOnIt() = runBlocking {
        val note = "Avant\n\n\nAprès"
        tapTheGapUnderAvant(note)
        kotlin.test.assertNull(app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value, "no line is opened")
        scene.typeText("X")
        app.waitForEditorText("Avant\n\nX\n\nAprès")
        undo(note)
    }

    // Under the last block the tap is one below the note: one line opens there, not two
    @Test
    fun aTapUnderTheLastBlockOpensOneLine() = runBlocking {
        val note = "Avant\n\nAprès"
        openNote(note)
        val apres = boundsOf("Après")
        tap(Offset(400f, apres.bottom + 3f))
        // Not even for a moment: a second line opened next to « Après » is closed only once the
        // pane's own line takes the focus
        kotlin.test.assertNull(app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value, "no line next to « Après »")
        app.waitUntil("a new line has the caret") { scene.renderFrame(); scene.focusedFieldText == "" }
        settled()
        // The line under the last block is the pane's own, never a second one next to « Après »
        kotlin.test.assertNull(app.compositionViewModel.compositionUiState.placedParagraphStateFlow.value, "one new line")
        scene.typeText("X")
        app.waitForEditorText("Avant\n\nAprès\n\nX")
    }

    // A line opened and left empty writes nothing
    @Test
    fun aLineOpenedAndLeftEmptyWritesNothing() = runBlocking {
        val note = "Avant\n\nAprès"
        tapTheGapUnderAvant(note)
        val apres = boundsOf("Après")
        tap(Offset(apres.right - 2f, apres.center.y))
        app.waitUntil("« Après » has the caret") { scene.renderFrame(); scene.focusedFieldText == "Après" }
        settled()
        kotlin.test.assertEquals(note, app.editorText)
    }
}
