package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.editor_hint_table_caption_after_blank_line
import noteelus.composeapp.generated.resources.editor_hint_table_cell_counts
import noteelus.composeapp.generated.resources.editor_hint_table_row_after_blank_line
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// Under the text, the editor says why the lines of its cursor are not part of a table they nearly
// make. It only says so: the text stays as typed, and the editor draws no table
class EditorHintTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    private suspend fun openNote(text: String) {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
    }

    // The hint shown, as its text and what it names, or nothing
    private val shown get() = app.editorHint?.let { "${it.text.key}${it.args}" }

    private suspend fun assertHint(expected: String?) {
        withTimeoutOrNull(3_000) { while (shown != expected) delay(10) }
        assertEquals(expected, shown, "The hint of '${app.editorText}' at ${app.selection}")
    }

    @Test
    fun aHeaderOverADelimiterRowOfAnotherNumberOfCellsIsHintedWhileTheCursorIsOnThem() = runBlocking {
        val text = "| A | B |\n|---|---|---|\n\nfin"
        openNote(text)
        app.type(text)
        assertHint(null)

        app.select(TextRange(text.indexOf("|---")))
        assertHint("editor_hint_table_cell_counts[2, 3]")
        app.select(TextRange(1))
        assertHint("editor_hint_table_cell_counts[2, 3]")
        app.select(TextRange(text.length))
        assertHint(null)

        assertEquals(text, app.editorText)
    }

    // A key typed on the lines of a hint keeps it: it does not go while the hints of the new text
    // are found and come back after, which would make the editor jump by a line at each key
    @Test
    fun aKeyTypedOnTheLinesOfAHintKeepsIt() = runBlocking {
        openNote("| A | B |\n|---|---|---|\n\nfin")
        app.select(TextRange(3))
        assertHint("editor_hint_table_cell_counts[2, 3]")

        // Every value the hint takes, collected as it is set, so that none is missed
        val shownWhileTyping = mutableListOf<String?>()
        val watching = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            app.editorViewModel.editorUiState.editorHintStateFlow.collect { hint -> shownWhileTyping += hint?.let { "${it.text.key}${it.args}" } }
        }
        repeat(3) { key ->
            val typed = "| A" + "x".repeat(key + 1) + " | B |\n|---|---|---|\n\nfin"
            val bufferId = app.noteRepository.noteEditorSession.editorStateFlow.value.bufferId
            app.ui { app.editorViewModel.onEditorTextFieldValueChange(bufferId, TextFieldValue(typed, TextRange(4 + key))) }
            app.waitForEditorText(typed)
            app.settle()
        }
        watching.cancel()

        assertEquals(listOf<String?>("editor_hint_table_cell_counts[2, 3]"), shownWhileTyping)
    }

    @Test
    fun theHintGoesOnceTheTableIsRight() = runBlocking {
        openNote("start")
        app.type("| A | B |\n|---|---|---|")
        assertHint("editor_hint_table_cell_counts[2, 3]")

        app.type("| A | B |\n|---|---|")

        assertHint(null)
    }

    // It is drawn under the text
    @Test
    fun aRowKeptApartFromItsTableIsHinted() = runBlocking {
        TestScene {
            CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(800.dp, 600.dp)) {
                EditorScreen(
                    editorUiState = app.editorViewModel.editorUiState,
                    onEditorTextFieldValueChange = { bufferId, textFieldValue -> app.editorViewModel.onEditorTextFieldValueChange(bufferId, textFieldValue) },
                    onKeyShortcutPressed = app.editorViewModel::onKeyShortcutPressed
                )
            }
        }.use { screen ->
            openNote("start")
            app.type("| Article | Prix |\n|---|---|\n| Pain | 1.20 |\n\n| Café | 6.50 |")

            assertHint("editor_hint_table_row_after_blank_line[]")
            val hint = getString(Res.string.editor_hint_table_row_after_blank_line)
            app.waitUntil("the hint is drawn") {
                screen.boundsOf { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == hint } == true } != null
            }
        }
    }

    @Test
    fun aTableLineKeptApartFromItsTableIsHinted() = runBlocking {
        val text = "Table: courses\n\n| A |\n|---|"
        openNote("start")
        app.type(text)
        app.select(TextRange(0))

        assertHint("editor_hint_table_caption_after_blank_line[]")
    }

    @Test
    fun theHintsReadInEnglishAndInFrench() = runBlocking {
        val hints = listOf(
            Res.string.editor_hint_table_cell_counts to listOf("2", "3"),
            Res.string.editor_hint_table_row_after_blank_line to emptyList(),
            Res.string.editor_hint_table_caption_after_blank_line to emptyList(),
        )

        assertEquals(
            listOf(
                "2 cells in the header, 3 under it: not a table",
                "table row kept apart from the table by a blank line",
                "Table: line kept apart from the table by a blank line",
            ),
            hints.map { (hint, args) -> textIn(Locale.ENGLISH, hint, args) }
        )
        assertEquals(
            listOf(
                "2 cellules dans l'en-tête, 3 dessous : ce n'est pas un tableau",
                "ligne de tableau séparée du tableau par une ligne vide",
                "ligne Table: séparée du tableau par une ligne vide",
            ),
            hints.map { (hint, args) -> textIn(Locale.FRANCE, hint, args) }
        )
    }

    private suspend fun textIn(locale: Locale, text: StringResource, args: List<String>): String {
        val default = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            return getString(text, *args.toTypedArray())
        } finally {
            Locale.setDefault(default)
        }
    }
}
