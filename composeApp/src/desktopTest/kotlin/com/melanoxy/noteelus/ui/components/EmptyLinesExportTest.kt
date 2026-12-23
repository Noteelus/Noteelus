package com.melanoxy.noteelus.ui.components

import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.ui.screens.composition.NoteRaster
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The picture and the PDF show the empty lines of a note as the pane does (4.2): none and one are
// the gap between any two blocks, and each further one adds a line of the body text
class EmptyLinesExportTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scene = TestScene { NoteSnapshotHost(app.noteSnapshotter, app.compositionViewModel::lightItemsOf) }

    @AfterTest
    fun close() {
        scene.close()
        app.close()
    }

    private var notes = 0

    // The rows from the bottom of the title's ink to the top of the paragraph's, with these empty
    // lines between them
    private suspend fun spaceOf(empty: Int, forPdf: Boolean): Int {
        val text = "# Haut\n" + "\n".repeat(empty) + "Bas"
        val (folder, opened) = app.folder("Dossier ${notes++}", "Note" to text)
        app.ui { app.clickNote(folder, opened.single()) }
        app.waitForEditorText(text)
        val capture = app.noteSnapshotter.capture(app.noteRepository.noteEditorSession.editorStateFlow.value, forPdf)
        // The PDF is the one with real text, drawn from this raster's layer, not pictures of its pages
        if (forPdf) checkNotNull(capture.pdf) { "the PDF fell back to pictures of its pages" }
        val raster = capture.raster
        val runs = inkRuns(raster)
        assertEquals(2, runs.size, "two lines of ink, the title and the paragraph: $runs")
        return runs[1].first - runs[0].last
    }

    // The runs of rows with the dark core of a glyph on them
    private fun inkRuns(raster: NoteRaster): List<IntRange> {
        val inked = (0 until raster.height).filter { y ->
            (0 until raster.width).any { x ->
                val pixel = raster.pixels[y * raster.width + x]
                maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) < 120
            }
        }
        return buildList {
            var start = inked.firstOrNull() ?: return@buildList
            var last = start
            inked.drop(1).forEach { y ->
                if (y > last + 1) { add(start..last); start = y }
                last = y
            }
            add(start..last)
        }
    }

    // One line of an empty line in the picture's pixels, at density 2: its own height and the gap
    private val pictureLine = with(Density(2f)) { ((DefaultTextSize * 1.2).toPx() - MediumPadding.toPx()).roundToInt() + MediumPadding.roundToPx() }

    @Test
    fun thePictureShowsEachFurtherEmptyLineAsALine() = runBlocking {
        val spaces = listOf(0, 1, 2, 12).associateWith { spaceOf(it, forPdf = false) }
        assertEquals(spaces[1], spaces[0])
        assertEquals(pictureLine, spaces[2]!! - spaces[1]!!)
        assertEquals(11 * pictureLine, spaces[12]!! - spaces[1]!!)
    }

    // The PDF's note is read at one row per dp: a line is half the picture's, to a row
    @Test
    fun thePdfShowsEachFurtherEmptyLineAsALine() = runBlocking {
        val spaces = listOf(0, 1, 2, 12).associateWith { spaceOf(it, forPdf = true) }
        assertTrue(abs(spaces[1]!! - spaces[0]!!) <= 1, "$spaces")
        assertTrue(abs(spaces[2]!! - spaces[1]!! - pictureLine / 2f) <= 1, "$spaces")
        assertTrue(abs(spaces[12]!! - spaces[1]!! - 11 * pictureLine / 2f) <= 1, "$spaces")
    }
}
