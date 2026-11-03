package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_error_cannot_show
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// A part of a note that cannot be shown must not take the rest of the rendered pane with it.
// Each note mixes the part under test with parts that always render.
class RenderedPaneTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    // What the pane shows, in a few words per item. The blank text between two lines is left out
    private fun List<CompositionItem>.shown(): List<String> = mapNotNull { item ->
        when (item) {
            is CompositionItem.Title -> "title ${item.uiState.size} '${item.uiState.title}'"
            is CompositionItem.Quote -> "quote '${item.quote}'"
            is CompositionItem.Divider -> "divider"
            is CompositionItem.Text -> item.text.takeIf { it.isNotBlank() }?.let { "text '$it'" }
            is CompositionItem.Graph -> with(item.uiState) {
                "graph $graphType '$title' " + graphItems.map { "${it.label} ${it.xValues} ${it.yValues}" }
            }
            is CompositionItem.Variable -> with(item.uiState) {
                "variable $editType-$inputType '$label' $name=$value"
            }
            is CompositionItem.Error -> "error '${item.raw}' ${item.reason.key}"
        }
    }

    // Waits for the pane to show these, and says what it shows instead if it never does
    private suspend fun assertPaneShows(vararg expected: String) {
        withTimeoutOrNull(3_000) {
            while (app.renderedItems.shown() != expected.toList()) delay(10)
        }
        assertEquals(expected.toList(), app.renderedItems.shown(), "In the rendered pane of '${app.editorText}'")
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    @Test
    fun aPartThatFailsIsAnErrorLineAndTheRestIsShown() = runBlocking {
        openNote("# Before\n@media-xyz{\"a\"}\n| after")

        assertPaneShows(
            "title BIG_TITLE ' Before'",
            "error '@media-xyz{\"a\"}' composition_error_unknown_file_type",
            "quote ' after'",
        )
    }

    @Test
    fun aMediaTagWithoutAFileTypeIsAnErrorLine() = runBlocking {
        openNote("@media{\"x\"}\n# After")

        assertPaneShows(
            "error '@media{\"x\"}' composition_error_unknown_file_type",
            "title BIG_TITLE ' After'",
        )
    }

    @Test
    fun aPictureTagNoLongerEmptiesThePane() = runBlocking {
        openNote("@media-img{\"beach.jpg\"}\n# After")

        assertPaneShows(
            "text '@media-img{\"beach.jpg\"}'",
            "title BIG_TITLE ' After'",
        )
    }

    @Test
    fun anEmptyOrBlankNoteShowsNoErrorLine() = runBlocking {
        openNote("# A")

        listOf("", "  \n \n").forEach { blank ->
            // Back to a title first, so that an empty pane is the answer to this text
            app.type("# A")
            assertPaneShows("title BIG_TITLE ' A'")

            app.type(blank)
            assertPaneShows()
        }
    }

    @Test
    fun fourHashesOrMoreTakeTheSmallestTitleSize() = runBlocking {
        openNote("# Big\n#### Deep\n###### Deeper\n| quote")

        assertPaneShows(
            "title BIG_TITLE ' Big'",
            "title DEFAULT_TITLE ' Deep'",
            "title DEFAULT_TITLE ' Deeper'",
            "quote ' quote'",
        )
    }

    @Test
    fun aVarTagWithoutModeOrTypeIsAnEditableTextField() = runBlocking {
        openNote("# Title\n@var{\"Age\";age=\"42\"}")

        assertPaneShows(
            "title BIG_TITLE ' Title'",
            "variable edit-str 'Age' age=42",
        )

        app.ui { app.openVariable!!.uiState.onValueChange("43") }
        app.waitForEditorText("# Title\n@var{\"Age\";age=\"43\"}")
    }

    @Test
    fun aVarTagWithoutTypeIsAText() = runBlocking {
        openNote("@var-edit{\"A\";a=\"1\"}\n@var-ro{\"B\";b=\"2\"}\n# End")

        assertPaneShows(
            "variable edit-str 'A' a=1",
            "variable ro-str 'B' b=2",
            "title BIG_TITLE ' End'",
        )
    }

    @Test
    fun aGraphTagWithoutTypeIsAnXyGraph() = runBlocking {
        openNote("# Title\n@graph{\"Temps\"; \"Paris\" = \"h\"=[1, 2, 3] & \"°C\"=[10, 12, 11]}\n| end")

        assertPaneShows(
            "title BIG_TITLE ' Title'",
            "graph xy 'Temps' [Paris [1.0, 2.0, 3.0] [10.0, 12.0, 11.0]]",
            "quote ' end'",
        )
    }

    @Test
    fun anyFailureOfAPartBecomesAnErrorLine() {
        assertEquals(
            CompositionItem.Error(index = 3, raw = "@raw{}", reason = Res.string.composition_error_cannot_show),
            compositionItemOrError(index = 3, raw = "@raw{}") { error("any failure") }
        )
    }
}
