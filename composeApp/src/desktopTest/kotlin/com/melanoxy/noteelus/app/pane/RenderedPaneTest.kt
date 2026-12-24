package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.feature.editor.composition.compositionItemOrError
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.CompositionUiState
import com.melanoxy.noteelus.feature.pane.NOTEE_UNKNOWN_DIRECTIVE_TAG
import com.melanoxy.noteelus.feature.pane.NoteeHighlightColor
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.feature.pane.items.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeCellWritten
import com.melanoxy.noteelus.core.platform.NoteeKeyInfo
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.designsystem.theme.SteamyGrayColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_banner_newer_version
import com.melanoxy.noteelus.core.resources.composition_error_cannot_show
import com.melanoxy.noteelus.core.resources.composition_details_title
import com.melanoxy.noteelus.core.resources.composition_error_container_never_closed
import com.melanoxy.noteelus.core.resources.composition_error_container_nothing_to_close
import com.melanoxy.noteelus.core.resources.composition_error_container_too_deep
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_a_name
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_in_a_name
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_in_a_value
import com.melanoxy.noteelus.core.resources.composition_error_directive_text_after
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_attributes
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_label
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_quote
import com.melanoxy.noteelus.core.resources.composition_error_field_quotes_inside_value
import com.melanoxy.noteelus.core.resources.composition_error_field_without_value
import com.melanoxy.noteelus.core.resources.composition_error_unclosed_fence
import com.melanoxy.noteelus.core.resources.composition_graph_chip_decimal_comma
import com.melanoxy.noteelus.core.resources.composition_graph_chip_different_lengths
import com.melanoxy.noteelus.core.resources.composition_graph_chip_list_expected
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_y_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_not_a_number
import com.melanoxy.noteelus.core.resources.composition_graph_chip_other_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_second_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_unclosed_list
import com.melanoxy.noteelus.core.resources.composition_hint_container_directive
import com.melanoxy.noteelus.core.resources.composition_hint_inline_directive
import com.melanoxy.noteelus.core.resources.composition_hint_line_directive
import com.melanoxy.noteelus.core.resources.composition_hint_unknown_component
import com.melanoxy.noteelus.core.resources.composition_warning_table_without_name
import com.melanoxy.noteelus.core.resources.composition_warning_word_ignored
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertSame
import kotlin.test.assertNotSame
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

// A part of a note that cannot be shown must not take the rest of the rendered pane with it.
// Each note mixes the part under test with parts that always render.
class RenderedPaneTest {

    // How the pane reads a note: a test can make it read a part it cannot show
    private var paneParser: (String) -> List<NoteeBlock> = ::parseNoteeBlocks

    private val app = EditorTestApp(notePaneParser = { paneParser(it) })

    @AfterTest
    fun closeApp() {
        app.close()
    }

    // What the pane shows, in a few words per item. The blank text between two lines is left out
    private fun List<CompositionItem>.shown(): List<String> = mapNotNull { item ->
        when (item) {
            is CompositionItem.Title -> "title ${item.uiState.size} '${item.uiState.title.text}'"
            is CompositionItem.Quote -> "quote '${item.quote.text}'"
            is CompositionItem.Api -> "api ${item.uiState.name} ${item.uiState.host} " + when (val status = item.uiState.status) {
                NoteeApiStatus.Waiting -> "…"
                NoteeApiStatus.Answered -> "ok"
                is NoteeApiStatus.Failed -> status.text.key
            }
            is CompositionItem.Callout -> "callout ${item.type}" + (item.title?.takeIf { it.isNotBlank() }?.let { " '${it.text}'" } ?: "") + " '${item.text.text}'"
            is CompositionItem.Divider -> "divider"
            is CompositionItem.Text -> item.text.text.takeIf { it.isNotBlank() }?.let { "text '$it'" }
            is CompositionItem.Graph -> with(item.uiState) {
                "graph $graphType '$title' " + graphItems.map { "${it.label} ${it.xValues} ${it.yValues}" } +
                    (xLabels?.let { " x$it" } ?: "") + chips.joinToString("") { " ${it.text.key}${it.args}" }
            }
            is CompositionItem.Map -> with(item.uiState) {
                "map $kind '$title' " + steps.map { it.stop.name }
            }
            is CompositionItem.Whiteboard -> with(item.uiState) {
                "whiteboard '$title' ${document.elements.size}"
            }
            is CompositionItem.Variable -> with(item.uiState) {
                "variable $editType-$inputType '$label' $name=$value" + warnings.joinToString("") { " ⚠${it.text.key}${it.args}" }
            }
            is CompositionItem.Code -> "code ${item.language} '${item.code.text}'" + (item.hint?.let { " ${it.key}" } ?: "")
            is CompositionItem.ItemList -> "list " + item.uiState.items.joinToString(" | ") {
                val box = when (it.isChecked) { null -> ""; true -> " [x]"; false -> " [ ]" }
                "  ".repeat(it.level) + (it.number ?: "-") + box + " '${it.text.text}'"
            }
            // AttachmentPaneTest looks at these closer
            is CompositionItem.Attachment -> "attachment ${item.uiState.kind} " + item.uiState.files.map { it.name }
            is CompositionItem.Banner -> "banner ${item.text.key}"
            is CompositionItem.NoteLink -> "note link '${item.uiState.title}' ${item.uiState.state}"
            is CompositionItem.Unknown -> "unknown '${item.raw}'" + (item.hint?.let { " ${it.key}${item.hintArgs}" } ?: "")
            is CompositionItem.Error -> "error '${item.raw}' ${item.reason.key}" + (if (item.reasonArgs.isEmpty()) "" else "${item.reasonArgs}")
            is CompositionItem.Details -> "details ${if (item.isOpen) "open" else "closed"}" + (item.title?.takeIf { it.isNotBlank() }?.let { " '${it.text}'" } ?: "") +
                " ${item.items.shown()}"
            is CompositionItem.Frame -> "frame ${item.name}" + (item.hint?.let { " ${it.key}${item.hintArgs}" } ?: "") + " ${item.items.shown()}"
            is CompositionItem.WebClip -> "webclip ${item.uiState.meta.mode.wireValue} '${item.uiState.meta.title}' ${item.items.shown()}"
            // Its name and caption, then its header with the alignment of each column, then its rows
            is CompositionItem.Table -> with(item.uiState) {
                "table" + (caption?.let { " ${name ?: "?"} '${it.text}'" } ?: "") + warnings.joinToString("") { " ⚠${it.text.key}${it.args}" } + " " +
                    (listOf(columns.map { "${it.header.text} ${it.alignment}" }) + rows.map { row -> row.map { it.text } })
            }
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

    // Items whose offsets lie past the text: the list fails to become an item
    @Test
    fun aPartThatFailsIsAnErrorLineAndTheRestIsShown() = runBlocking {
        paneParser = { text ->
            parseNoteeBlocks(text).map { block ->
                if (block !is NoteeBlock.ItemList) block
                else block.copy(items = block.items.map { it.copy(start = text.length + 1, end = text.length + 5) })
            }
        }
        openNote("# Before\n- item\n> after")

        assertPaneShows(
            "title BIG_TITLE 'Before'",
            "error '- item' composition_error_cannot_show",
            "quote 'after'",
        )
    }

    @Test
    fun anEmptyOrBlankNoteShowsNoErrorLine() = runBlocking {
        openNote("# A")

        listOf("", "  \n \n").forEach { blank ->
            // Back to a title first, so that an empty pane is the answer to this text
            app.type("# A")
            assertPaneShows("title BIG_TITLE 'A'")

            app.type(blank)
            assertPaneShows()
        }
    }

    @Test
    fun eachOfTheSixLevelsHasItsOwnSizeAndTheyGoDown() = runBlocking {
        openNote("# Big\n#### Deep\n###### Deeper\n> quote")

        assertPaneShows(
            "title BIG_TITLE 'Big'",
            "title DEFAULT_TITLE 'Deep'",
            "title TINY_TITLE 'Deeper'",
            "quote 'quote'",
        )
    }

    // Its type comes from its value
    @Test
    fun aFieldWithoutLevelsIsAnEditableFieldThatWritesBack() = runBlocking {
        openNote("# Title\n::var[Age]{age=42}\n::var{nom=Paul}")

        assertPaneShows(
            "title BIG_TITLE 'Title'",
            "variable edit-num 'Age' age=42",
            "variable edit-str 'nom' nom=Paul",
        )

        app.ui { app.openVariable!!.uiState.onValueChange("43") }
        app.waitForEditorText("# Title\n::var[Age]{age=43}\n::var{nom=Paul}")
        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Variable>().last().uiState.onValueChange("Marie") }
        app.waitForEditorText("# Title\n::var[Age]{age=43}\n::var{nom=Marie}")
    }

    @Test
    fun theLevelsOfAFieldGoInAnyOrderAndAnyCase() = runBlocking {
        openNote("::var-edit[A]{a=\"1\"}\n::var-ro[B]{b=2}\n::Var-Int-RO[C]{c=3}\n# End")

        assertPaneShows(
            "variable edit-str 'A' a=1",
            "variable ro-num 'B' b=2",
            "variable ro-int 'C' c=3",
            "title BIG_TITLE 'End'",
        )
    }

    @Test
    fun aHiddenFieldShowsNothing() = runBlocking {
        openNote("::var-hide[A]{a=1}\n# End")

        assertPaneShows("title BIG_TITLE 'End'")
    }

    // As a field, each would show what is typed in it and write none of it into the note
    @Test
    fun aDirectiveThatHoldsNoFieldIsACardThatSaysWhy() = runBlocking {
        val cards = "::var[Prénom]\n::var[Nb]{nb-personnes=3}\n::var[Nom]{nom=\"Jean\"Paul}\n::var[Budget]{budget=80} // à revoir\n"
        openNote("$cards::var[Age]{age=42}\n# End")

        assertPaneShows(
            "error '::var[Prénom]' composition_error_field_without_value",
            "error '::var[Nb]{nb-personnes=3}' composition_error_directive_not_in_a_name[-]",
            "error '::var[Nom]{nom=\"Jean\"Paul}' composition_error_field_quotes_inside_value[nom]",
            "error '::var[Budget]{budget=80} // à revoir' composition_error_directive_text_after",
            "variable edit-num 'Age' age=42",
            "title BIG_TITLE 'End'",
        )

        app.ui { app.openVariable!!.uiState.onValueChange("43") }
        app.waitForEditorText("$cards::var[Age]{age=43}\n# End")
    }

    @Test
    fun theReasonsOfACardReadInEnglishAndInFrench() = runBlocking {
        val reasons = listOf(
            Res.string.composition_error_directive_unclosed_label to emptyList(),
            Res.string.composition_error_directive_unclosed_attributes to emptyList(),
            Res.string.composition_error_directive_unclosed_quote to emptyList(),
            Res.string.composition_error_directive_text_after to emptyList(),
            Res.string.composition_error_directive_not_in_a_name to listOf("-"),
            Res.string.composition_error_directive_not_a_name to listOf("200"),
            Res.string.composition_error_directive_not_in_a_value to listOf("`"),
            Res.string.composition_error_field_quotes_inside_value to listOf("nom"),
            Res.string.composition_error_field_without_value to emptyList(),
        )

        assertEquals(
            listOf(
                "[ never closed", "{ never closed", "quote never closed", "text after the directive",
                "unreadable settings: - is not allowed in a name", "unreadable settings: 200 is not a name",
                "unreadable settings: ` is not allowed in a value", "quotes in the middle of the value of nom",
                "this field needs {name=value}",
            ),
            reasons.map { (reason, args) -> reasonIn(Locale.ENGLISH, reason, args) }
        )
        assertEquals(
            listOf(
                "[ jamais fermé", "{ jamais fermé", "guillemet jamais fermé", "texte après la directive",
                "attributs illisibles : - n'est pas permis dans un nom", "attributs illisibles : 200 n'est pas un nom",
                "attributs illisibles : ` n'est pas permis dans une valeur", "guillemets au milieu de la valeur de nom",
                "ce champ attend {nom=valeur}",
            ),
            reasons.map { (reason, args) -> reasonIn(Locale.FRANCE, reason, args) }
        )
    }

    // What a field cannot write into the note is outlined in red while it is typed
    @Test
    fun aFieldSaysWhichTextsItsTypeCannotTake() = runBlocking {
        openNote("::var[B]{budget=12,50}\n::var-int[N]{n=4}\n::var[Nom]{nom=Paul}\n::var-ro[R]{r=1}")
        app.waitUntil("the fields are rendered") { app.renderedItems.size == 4 }
        val fields = app.renderedItems.filterIsInstance<CompositionItem.Variable>().map { it.uiState }

        assertEquals(
            listOf(
                listOf(true, true, false, false), listOf(true, false, false, false),
                listOf(true, true, true, true), listOf(false, false, false, false),
            ),
            fields.map { field -> listOf("5", "13.5", "", "abc").map { field.accepts(it) } }
        )
    }

    // A space ends a value written without quotes
    // The field is the first name=value: a setting written first is the field, with a warning
    @Test
    fun aFieldNamedAsASettingSaysToWriteTheFieldFirst() = runBlocking {
        openNote("::var{options=a,b m=a}\n::var{Options=x}\n::var{m=a options=a,b}")

        assertPaneShows(
            "variable edit-str 'options' options=a,b ⚠composition_warning_setting_first[options]",
            "variable edit-str 'Options' Options=x ⚠composition_warning_setting_first[Options] ⚠composition_warning_defined_twice[Options]",
            "variable edit-choice 'm' m=a",
        )
    }

    @Test
    fun aWordAfterAValueWithoutQuotesIsIgnoredWithAWarning() = runBlocking {
        openNote("::var[Nom]{nom=Jean Paul}\n::var[Nom]{nom2=Jean Paul Marie x=1}\n::var[Nom]{nom3=\"Jean\" open}")

        assertPaneShows(
            "variable edit-str 'Nom' nom=Jean ⚠composition_warning_word_ignored[Paul, Jean Paul]",
            "variable edit-str 'Nom' nom2=Jean ⚠composition_warning_word_ignored[Paul Marie, Jean Paul Marie]",
            "variable edit-str 'Nom' nom3=Jean",
        )
    }

    @Test
    fun theWarningOfAWordIgnoredKeepsItsQuotes() = runBlocking {
        val warning = Res.string.composition_warning_word_ignored

        assertEquals("Paul ignored: write \"Jean Paul\"", reasonIn(Locale.ENGLISH, warning, listOf("Paul", "Jean Paul")))
        assertEquals("Paul ignoré : écrire \"Jean Paul\"", reasonIn(Locale.FRANCE, warning, listOf("Paul", "Jean Paul")))
    }

    // A directive of a newer version of Notee: shown as typed, never as a paragraph
    @Test
    fun anUnknownDirectiveIsAGreyLineOfItsSource() = runBlocking {
        openNote("::foo[Truc]{a=1}\n::foo-x[*a*]\n# End")

        assertPaneShows("unknown '::foo[Truc]{a=1}'", "unknown '::foo-x[*a*]'", "title BIG_TITLE 'End'")
    }

    // So that a box ticked or a field typed in this app never loses what a newer one wrote
    @Test
    fun aNoteOfANewerVersionShowsABannerAndThePaneWritesNothingIntoIt() = runBlocking {
        val text = "::notee{v=2}\n- [ ] pain\n::var[A]{a=1}"
        openNote(text)
        assertPaneShows("banner composition_banner_newer_version", "list - [ ] 'pain'", "variable edit-num 'A' a=1")

        app.ui { tasks[0].onCheckedChange(true) }
        app.ui { app.openVariable!!.uiState.onValueChange("2") }
        app.settle()

        assertEquals(text, app.editorText)
        assertEquals("This note uses a newer version of Noteelus", reasonIn(Locale.ENGLISH, Res.string.composition_banner_newer_version))
        assertEquals("Cette note utilise une version plus récente de Noteelus", reasonIn(Locale.FRANCE, Res.string.composition_banner_newer_version))
    }

    // The marker of the version is on the first line only, and this version shows nothing
    @Test
    fun aNoteOfThisVersionShowsNoBannerAndAMarkerOnAnotherLineIsGrey() = runBlocking {
        openNote("::NOTEE{V=1}\n- [ ] pain\n::notee{v=2}\n::notee{v=deux}")
        assertPaneShows("list - [ ] 'pain'", "unknown '::notee{v=2}'", "unknown '::notee{v=deux}'")

        app.ui { tasks[0].onCheckedChange(true) }

        app.waitForEditorText("::NOTEE{V=1}\n- [x] pain\n::notee{v=2}\n::notee{v=deux}")
    }

    // A colour or a mark of a word is written inside a line, as :red[mot]
    @Test
    fun aDirectiveOfALineWrittenOnALineOfItsOwnIsGreyWithAHint() = runBlocking {
        openNote("::red[x]\n::HL[x]{a=1}\n::u\n::reds[x]\n# End")

        assertPaneShows(
            "unknown '::red[x]' composition_hint_inline_directive[red]",
            "unknown '::HL[x]{a=1}' composition_hint_inline_directive[hl]",
            "unknown '::u' composition_hint_inline_directive[u]",
            "unknown '::reds[x]'",
            "title BIG_TITLE 'End'",
        )
        assertEquals("red is written inside a line: :red[…]", reasonIn(Locale.ENGLISH, Res.string.composition_hint_inline_directive, listOf("red")))
        assertEquals("red s'écrit dans une ligne : :red[…]", reasonIn(Locale.FRANCE, Res.string.composition_hint_inline_directive, listOf("red")))
    }

    @Test
    fun aGraphFenceIsAGraphOfItsLists() = runBlocking {
        openNote("# Title\n```graph Temps\nx: [1, 2, 3]\ny: [10, 12, 11]\n```\n> end")

        assertPaneShows(
            "title BIG_TITLE 'Title'",
            "graph line 'Temps' [ [1.0, 2.0, 3.0] [10.0, 12.0, 11.0]]",
            "quote 'end'",
        )
    }

    // A graph-bar is a bar graph and a graph-pie a pie, in any case
    @Test
    fun theFenceWordOfAGraphInAnyCaseSaysItsKind() = runBlocking {
        openNote(
            "```Graph-Line A\nx: [1]\ny: [2]\n```\n```GRAPH-BAR B {height=200}\nx: [\"a\"]\ny: [2]\n```\n" +
                "```graph-pie C\ny: [1, 2]\n```\n# End"
        )

        assertPaneShows(
            "graph line 'A' [ [1.0] [2.0]]",
            "graph bar 'B' [ [0.0] [2.0]] x[a]",
            "graph pie 'C' [ [] [1.0, 2.0]]",
            "title BIG_TITLE 'End'",
        )
    }

    // A pie needs no x: line, the x: items label its slices, and a number below 0 is named, not drawn
    @Test
    fun aPieIsDrawnFromItsFirstYLineAndNamesWhatItCannotDraw() = runBlocking {
        openNote("```graph-pie Parts\nx: [\"a\", \"b\"]\ny: [1, -2]\ny: [5, 5]\n```\n```graph-pie Zero\ny: [0]\n```\n# End")

        assertPaneShows(
            "graph pie 'Parts' [ [0.0, 1.0] [1.0, -2.0]] x[a, b] composition_graph_chip_negative_slice[-2]",
            "graph pie 'Zero' [ [] [0.0]] composition_graph_chip_no_slice[]",
            "title BIG_TITLE 'End'",
        )
    }

    // A fence word under a root Notee keeps for itself names a component of a newer version, unless
    // it is a graph or an api of Notee 1. An api with no name says so
    @Test
    fun aFenceOfAnUnknownComponentIsCodeWithAHint() = runBlocking {
        openNote(
            "```data-csv\na,b\n```\n```Form\nx\n```\n```graph-xy T\nx\n```\n" +
                "```api\nGET x\n```\n```graphql\n{ a }\n```\n# End"
        )

        assertPaneShows(
            "code data-csv 'a,b' composition_hint_unknown_component",
            "code form 'x' composition_hint_unknown_component",
            "code graph-xy 'x' composition_hint_unknown_component",
            "error '```api\nGET x\n```' composition_api_card_name_expected",
            "code graphql '{ a }'",
            "title BIG_TITLE 'End'",
        )
    }

    @Test
    fun theHintOfAnUnknownComponentReadsInEnglishAndInFrench() = runBlocking {
        val hint = Res.string.composition_hint_unknown_component

        assertEquals("unknown Notee component (newer version?)", reasonIn(Locale.ENGLISH, hint))
        assertEquals("composant Notee inconnu (version plus récente ?)", reasonIn(Locale.FRANCE, hint))
    }

    // Never an error line in place of the graph, nor a graph of its title alone: the box of the graph
    // says why it draws nothing, and draws every series it can
    @Test
    fun aGraphWithLinesItCannotDrawShowsTheirChips() = runBlocking {
        openNote(
            "```graph Temps\n```\n```graph-line Temps\nx: [1, 2]\ny: [10, \"a\"]\ny: [3, 4, 5]\nz\n```\n" +
                "```graph-bar Temps\nx: [8,12]\ny: courses.total\ny: [1\nx: [1]\n```\n# End"
        )

        assertPaneShows(
            "graph line 'Temps' [] composition_graph_chip_no_x_line[] composition_graph_chip_no_y_line[]",
            "graph line 'Temps' [ [1.0, 2.0] [3.0, 4.0]] composition_graph_chip_not_a_number[a] " +
                "composition_graph_chip_other_line[z] composition_graph_chip_different_lengths[2, 3]",
            // courses names nothing in this note
            "graph bar 'Temps' [] composition_graph_chip_decimal_comma[8, 12] composition_graph_chip_formula[#NOM? courses ?] " +
                "composition_graph_chip_unclosed_list[] composition_graph_chip_second_x_line[]",
            "title BIG_TITLE 'End'",
        )
    }

    // Graphs are written in fences: a tag of before Notee 1 is text, as typed
    @Test
    fun aGraphTagIsShownAsTyped() = runBlocking {
        openNote("@graph-xy{\"Temps\"; \"Paris\" = \"h\"=[1, 2] & \"°C\"=[10, 12]}\n@graph{\"Temps\"}\n# End")

        assertPaneShows(
            "text '@graph-xy{\"Temps\"; \"Paris\" = \"h\"=[1, 2] & \"°C\"=[10, 12]}\n@graph{\"Temps\"}'",
            "title BIG_TITLE 'End'",
        )
    }

    // The text of a reason in this language
    private suspend fun reasonIn(locale: Locale, reason: StringResource, args: List<String> = emptyList()): String {
        val default = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            return getString(reason, *args.toTypedArray())
        } finally {
            Locale.setDefault(default)
        }
    }

    @Test
    fun theChipsOfAGraphReadInEnglishAndInFrench() = runBlocking {
        val chips = listOf(
            NoteeGraphChipUiState(Res.string.composition_graph_chip_decimal_comma, listOf("8", "12")),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_unclosed_list),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_not_a_number, listOf("a")),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_list_expected),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_different_lengths, listOf("3", "2")),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_second_x_line),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_other_line, listOf("z: \"3\" & <4>")),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_no_x_line),
            NoteeGraphChipUiState(Res.string.composition_graph_chip_no_y_line),
        )

        assertEquals(
            listOf(
                "#SYNTAX 8,12: decimal comma? write 8.12, or 8, 12 for two numbers", "#SYNTAX [ never closed",
                "#TYPE a is not a number", "a list expected, like [8, 12, 16]", "x: 3 items, y: 2", "only one x: line",
                "x: or y: expected: z: \"3\" & <4>", "no x: line", "no y: line",
            ),
            chips.map { chipIn(Locale.ENGLISH, it) }
        )
        assertEquals(
            listOf(
                "#SYNTAX 8,12 : virgule décimale ? écrire 8.12, ou 8, 12 pour deux nombres", "#SYNTAX [ jamais fermé",
                "#TYPE a n'est pas un nombre", "liste attendue, comme [8, 12, 16]", "x: 3 éléments, y: 2", "une seule ligne x:",
                "x: ou y: attendu : z: \"3\" & <4>", "aucune ligne x:", "aucune ligne y:",
            ),
            chips.map { chipIn(Locale.FRANCE, it) }
        )
    }

    // The text of a chip in this language
    private suspend fun chipIn(locale: Locale, chip: NoteeGraphChipUiState): String {
        val default = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            return getString(chip.text, *chip.args.toTypedArray())
        } finally {
            Locale.setDefault(default)
        }
    }

    @Test
    fun anyFailureOfAPartBecomesAnErrorLine() {
        assertEquals(
            CompositionItem.Error(key = "3", raw = "@raw{}", reason = Res.string.composition_error_cannot_show),
            compositionItemOrError(key = "3", raw = "@raw{}") { error("any failure") }
        )
    }

    // ---- A PART STARTS AT THE START OF A LINE ----

    @Test
    fun cSharpIsOneParagraph() = runBlocking {
        openNote("C# is fun")

        assertPaneShows("text 'C# is fun'")
    }

    @Test
    fun slashesAndADateStayInTheirSentence() = runBlocking {
        openNote("a/b et/ou le 03/11/2026")

        assertPaneShows("text 'a/b et/ou le 03/11/2026'")
    }

    @Test
    fun aPipeInsideASentenceIsText() = runBlocking {
        openNote("x | y")

        assertPaneShows("text 'x | y'")
    }

    @Test
    fun aDirectiveInATitleIsPartOfTheTitle() = runBlocking {
        openNote("# Hi ::var[Age]{age=42}")

        assertPaneShows("title BIG_TITLE 'Hi ::var[Age]{age=42}'")
    }

    @Test
    fun twoDirectivesOnOneLineAreACard() = runBlocking {
        openNote("@a-x{1}@b-y{2}\n::var[A]{a=1}::var[B]{b=2}\n\n# End")

        assertPaneShows(
            "text '@a-x{1}@b-y{2}'",
            "error '::var[A]{a=1}::var[B]{b=2}' composition_error_directive_text_after",
            "title BIG_TITLE 'End'",
        )
    }

    @Test
    fun aDividerIsDashesAloneOnTheirLine() = runBlocking {
        openNote("--- end\n\n---\nafter")

        assertPaneShows("text '--- end'", "divider", "text 'after'")
    }

    @Test
    fun sevenHashesAreText() = runBlocking {
        openNote("####### deep")

        assertPaneShows("text '####### deep'")
    }

    @Test
    fun aParagraphOverSeveralLinesIsOneItem() = runBlocking {
        openNote("one\ntwo /a/path\nthree https://x.org\n\nfour")

        assertPaneShows("text 'one\ntwo /a/path\nthree https://x.org'", "text 'four'")
    }

    @Test
    fun blankLinesShowLineForLine() = runBlocking {
        openNote("\none\n\n \n\ntwo\n\n")
        assertPaneShows("text 'one'", "text 'two'")

        // One empty line at the start; between the paragraphs the first of three is the usual gap
        // and two show, a line of spaces among them; one at the end
        val texts = app.renderedItems.map { it as CompositionItem.Text }
        assertEquals(listOf("", "one", "", "", "two", ""), texts.map { it.text.text })
        assertEquals(listOf(true, false, true, true, false, true), texts.map { it.isEmptyLine })
    }

    @Test
    fun quoteLinesThatFollowEachOtherAreOneQuote() = runBlocking {
        openNote("> a\n> b\n>c\nafter")

        assertPaneShows("quote 'a\nb\nc'", "text 'after'")
    }

    @Test
    fun aQuoteThenDashesIsAQuoteThenADivider() = runBlocking {
        openNote("> Ne jamais faire les courses le ventre vide.\n---\nafter")

        assertPaneShows("quote 'Ne jamais faire les courses le ventre vide.'", "divider", "text 'after'")
    }

    @Test
    fun aTableIsShownAsATableOfItsCells() = runBlocking {
        openNote("# T\n| a | b | c |\n|:--|:-:|--:|\n| 1 | 2 |\n| 1 | 2 | 3 | 4 |\nfin")

        assertPaneShows(
            "title BIG_TITLE 'T'",
            "table [[a Left, b Center, c Right], [1, 2, ], [1, 2, 3]]",
            "text 'fin'",
        )
    }

    // A Table: line just above it names it. A cell that starts with = shows what its formula gives,
    // and the row of the totals, where it is, the total of the rows above and below it. A number
    // typed shows as typed, with a decimal comma
    @Test
    fun aTableShowsItsCaptionAndWhatItsFormulasGive() = runBlocking {
        openNote(
            "Table : sorties {sort=prix}\n| Sortie | Prix | Note |\n|---|---:|---|\n| Cinéma | 9.50 | =if(prix > 10, \"cher\", \"-\") |\n" +
                "| **Total** | =sum(sorties.prix) | |\n| Musée | 12 | =if(prix > 10, \"cher\", \"-\") |"
        )

        assertPaneShows(
            "table sorties 'sorties' [[Sortie None, Prix Right, Note None], [Cinéma, 9,50, -], [Total, 21,50, ], [Musée, 12, cher]]"
        )
        val table = app.renderedItems.filterIsInstance<CompositionItem.Table>().single().uiState
        assertEquals(listOf("'Total' weight 700"), table.rows[1][0].styles())
        assertEquals(emptyList(), table.rows[1][1].styles())
    }

    @Test
    fun aTableLineThatGivesNoNameSaysSo() = runBlocking {
        openNote("Table: €\n| a |\n|---|")

        assertPaneShows("table ? '€' ⚠composition_warning_table_without_name[€] [[a None]]")
        assertEquals("€ gives the table no name", reasonIn(Locale.ENGLISH, Res.string.composition_warning_table_without_name, listOf("€")))
        assertEquals("€ ne donne pas de nom au tableau", reasonIn(Locale.FRANCE, Res.string.composition_warning_table_without_name, listOf("€")))
    }

    // ---- APIS ----

    private fun ask(name: String) = app.ui {
        app.renderedItems.filterIsInstance<CompositionItem.Api>().single { it.uiState.name == name }.uiState.onRefresh()
    }

    // A name already defined names nothing: an api of that name is a card, with no ↻, and asks nothing
    @Test
    fun anApiOfANameAlreadyDefinedIsACard() = runBlocking {
        val text = "::var{meteo=1}\n```api meteo\nGET https://a.com/\n```\n```api x\nGET https://b.com/\n```\n```api X\nGET https://c.com/\n```"
        openNote(text)

        assertPaneShows(
            "variable edit-num 'meteo' meteo=1",
            "error '```api meteo\nGET https://a.com/\n```' composition_warning_defined_twice[meteo]",
            "api x b.com …",
            "error '```api X\nGET https://c.com/\n```' composition_warning_defined_twice[X]",
        )
    }

    // An answer that gives no value keeps the values of the last one; another note has answers of its own
    @Test
    fun anApiKeepsItsLastValuesForItsOwnNote() = runBlocking {
        val text = "```api m\nGET https://a.com/\n```\n\nv = \$m.v"
        val (folder, notes) = app.folder("Folder", "A" to text, "B" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        assertPaneShows("api m a.com …", "text 'v = …'")

        app.apiFetcher.answers["a.com"] = "{\"v\": 1}"
        ask("m")
        assertPaneShows("api m a.com ok", "text 'v = 1'")
        app.apiFetcher.answers["a.com"] = "pas du JSON"
        ask("m")
        assertPaneShows("api m a.com composition_api_answer_unreadable", "text 'v = 1'")

        app.ui { app.clickNote(folder, notes[1]) }
        assertPaneShows("api m a.com …", "text 'v = …'")
    }

    // A card for a key this device lacks opens the keys of the device, filled in for the host of the
    // request. Once kept, the api asks with it, to that host only; the secret is in no state of the
    // pane or of the dialog. Deleted, the card is back
    @Test
    fun aKeyEnteredFromItsCardIsSentToItsHostOnly() = runBlocking {
        val text = "```api gh\nGET https://api.github.com/user\nAuthorization: Bearer {{github}}\n```"
        val card = "error '$text' composition_api_card_key_missing[github, api.github.com]"
        openNote(text)
        assertPaneShows(card)

        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Error>().single().action!!.onClick() }
        app.waitUntil("the keys are open") { app.compositionViewModel.compositionUiState.keysStateFlow.value != null }
        val dialog = app.compositionViewModel.compositionUiState.keysStateFlow.value!!
        assertEquals(listOf("github", "api.github.com", "true"), listOf(dialog.name, dialog.host, "${dialog.canKeepKeys}"))
        app.ui { dialog.onSave("GitHub", "API.github.com", "ghp_s3cret") }

        assertPaneShows("api gh api.github.com …")
        app.waitUntil("the key is listed") { app.compositionViewModel.compositionUiState.keysStateFlow.value!!.keys.isNotEmpty() }
        val kept = app.compositionViewModel.compositionUiState.keysStateFlow.value!!
        assertEquals(listOf(NoteeKeyInfo("github", "api.github.com")), kept.keys)
        assertFalse("ghp_s3cret" in "$kept ${app.renderedItems}")
        ask("gh")
        app.waitUntil("the api is asked") { app.apiFetcher.requests.isNotEmpty() }
        assertEquals(listOf("Authorization" to "Bearer ghp_s3cret"), app.apiFetcher.requests.single().headers)

        // The box of the api opens the keys again, to delete one
        app.ui { kept.onDismiss() }
        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Api>().single().uiState.onKeys!!() }
        app.waitUntil("the keys are open again") { app.compositionViewModel.compositionUiState.keysStateFlow.value != null }
        app.ui { app.compositionViewModel.compositionUiState.keysStateFlow.value!!.onDelete("github") }
        assertPaneShows(card)
        app.waitUntil("the key is gone from the list") { app.compositionViewModel.compositionUiState.keysStateFlow.value!!.keys.isEmpty() }
    }

    // An api that answers with an error says which
    @Test
    fun anApiThatAnswersAnErrorSaysWhich() = runBlocking {
        app.apiFetcher.errors["a.com"] = 503
        openNote("```api m\nGET https://a.com/\n```")

        ask("m")

        assertPaneShows("api m a.com composition_api_http_error")
    }

    // Reading a note, and typing in it, reads no secret: only asking its api does, once
    @Test
    fun aNoteIsReadWithoutTheSecretsOfItsKeys() = runBlocking {
        app.keys["github"] = NoteeKey("api.github.com", "ghp_s3cret")
        app.compositionViewModel.refreshKeys()
        openNote("```api gh\nGET https://api.github.com/user\nAuthorization: Bearer {{github}}\n```")
        assertPaneShows("api gh api.github.com …")
        // Its new name is only the edited block's: the pane shows it once it has read the new path
        typeAndWaitFor("```api hub\nGET https://api.github.com/users\nAuthorization: Bearer {{github}}\n```", "api hub api.github.com …")
        assertEquals(0, app.keyStore.secretsRead.get())

        ask("hub")
        app.waitUntil("the api is asked") { app.apiFetcher.requests.isNotEmpty() }

        assertEquals(1, app.keyStore.secretsRead.get())
        assertEquals("https://api.github.com/users", app.apiFetcher.requests.single().url)
    }

    // A key the store could not keep says so, and the form stays filled in
    @Test
    fun aKeyThatCannotBeKeptSaysSo() = runBlocking {
        app.keyStore.savesFail = true
        openNote("```api gh\nGET https://api.github.com/user\nAuthorization: Bearer {{github}}\n```")
        app.ui { app.compositionViewModel.openKeys(name = "github", host = "api.github.com") }
        app.waitUntil("the keys are open") { app.compositionViewModel.compositionUiState.keysStateFlow.value != null }

        app.ui { app.compositionViewModel.compositionUiState.keysStateFlow.value!!.onSave("github", "api.github.com", "x") }

        app.waitUntil("the dialog says so") { app.compositionViewModel.compositionUiState.keysStateFlow.value!!.saveFailed }
        assertEquals("github", app.compositionViewModel.compositionUiState.keysStateFlow.value!!.name)
        assertEquals(emptyList(), app.compositionViewModel.compositionUiState.keysStateFlow.value!!.keys)
    }

    // The engine of this version has no network: an api asked says so
    @Test
    fun anApiAskedWithoutNetworkSaysSo() = runBlocking {
        app.apiFetcher.offline += "a.com"
        openNote("```api m\nGET https://a.com/\n```")

        ask("m")

        assertPaneShows("api m a.com composition_api_no_network")
    }

    // A Table: line that names what a field already names says so, and names nothing
    @Test
    fun aTableNamedAsAFieldSaysSo() = runBlocking {
        openNote("::var{t=1}\nTable: t\n| a |\n|---|\n| 1 |")

        assertPaneShows("variable edit-num 't' t=1", "table t 't' ⚠composition_warning_defined_twice[t] [[a None], [1]]")
    }

    // The lines of text around an attachment show their values, as any text does
    @Test
    fun theTextAroundAnAttachmentShowsItsValues() = runBlocking {
        openNote("::var{x=5}\n\n![a](absent.jpg)\nreste \$x")

        assertPaneShows("variable edit-num 'x' x=5", "attachment Missing [absent.jpg]", "text 'reste 5'")
    }

    // \| is a | inside its cell, and \= at the start of a cell an = of its text
    @Test
    fun theCellsOfATableShowTheirMarksAndTheirEscapes() = runBlocking {
        openNote("| **A** {w=1} | B |\n|---|---|\n| a \\| `b|c` | \\=x |\n| [lien](https://ex.com/a) | :red[r] |")

        // The header's {w=1} is its settings, not its text: w is no key of a cell, so it is ignored with the warning dot
        assertPaneShows("table ⚠composition_warning_attributes_ignored[] [[A None, B None], [a | b|c, =x], [lien, r]]")
        val table = app.renderedItems.filterIsInstance<CompositionItem.Table>().single().uiState
        assertEquals(listOf("'A' weight 700"), table.columns[0].header.styles())
        assertEquals(listOf("'lien' link https://ex.com/a styled true"), table.rows[1][0].styles())
        assertEquals(listOf("'r' color $PhoenixRedColor"), table.rows[1][1].styles())
    }

    // A box or a field never lives in a cell: a table is one item, whose key stays as it is typed in
    @Test
    fun typingInATableKeepsItsKey() = runBlocking {
        openNote("| a |\n|---|\n| 1 |")
        assertPaneShows("table [[a None], [1]]")
        val before = keys

        typeAndWaitFor("| a |\n|---|\n| 12 |\n| 3 |", "table [[a None], [12], [3]]")

        assertEquals(before, keys)
    }

    @Test
    fun aCodeBlockIsOneItem() = runBlocking {
        openNote("```kotlin\nval x = 1 // a } and a # here\n```\n# After")

        assertPaneShows("code kotlin 'val x = 1 // a } and a # here'", "title BIG_TITLE 'After'")
    }

    @Test
    fun anUnclosedCodeBlockIsAnErrorLineAndTheRestIsShown() = runBlocking {
        openNote("# Before\n```\na\n# b")

        assertPaneShows(
            "title BIG_TITLE 'Before'",
            "error '```' composition_error_unclosed_fence",
            "text 'a'",
            "title BIG_TITLE 'b'",
        )
    }

    @Test
    fun theReasonOfAnUnclosedCodeBlockKeepsItsBackticks() = runBlocking {
        assertEquals("``` block never closed", reasonIn(Locale.ENGLISH, Res.string.composition_error_unclosed_fence))
        assertEquals("bloc ``` jamais fermé", reasonIn(Locale.FRANCE, Res.string.composition_error_unclosed_fence))
    }

    @Test
    fun anUnclosedDirectiveIsACardAndTheRestIsShown() = runBlocking {
        openNote("::var[Age]{age=42\n# After\nend")

        assertPaneShows(
            "error '::var[Age]{age=42' composition_error_directive_unclosed_attributes",
            "title BIG_TITLE 'After'",
            "text 'end'",
        )
    }

    @Test
    fun aBraceInsideAStringDoesNotEndTheDirective() = runBlocking {
        openNote("::var[a}b]{age=\"1}\"}\n# After")

        assertPaneShows("variable edit-str 'a}b' age=1}", "title BIG_TITLE 'After'")
    }

    @Test
    fun aGraphFenceWithABlankLineIsOneGraph() = runBlocking {
        openNote("```graph-line Temps\r\nx: [1, 2]\r\n\r\ny: [10, 12]\r\n```\r\n# After")

        assertPaneShows("graph line 'Temps' [ [1.0, 2.0] [10.0, 12.0]]", "title BIG_TITLE 'After'")
    }

    // ---- KEYS ----

    private val keys get() = app.renderedItems.map { it.key }

    private suspend fun typeAndWaitFor(text: String, vararg shown: String) {
        app.type(text)
        app.waitForEditorText(text)
        assertPaneShows(*shown)
    }

    // Types text in the editor while the pane cannot read it yet: what meanwhile does is done on the
    // pane of the note as it was. The pane then reads it
    private suspend fun typeWhileThePaneIsBehind(text: String, meanwhile: suspend () -> Unit) {
        val mayRead = CountDownLatch(1)
        val reads = paneParser
        paneParser = { note ->
            if (note == text) mayRead.await(5, TimeUnit.SECONDS)
            reads(note)
        }
        try {
            app.type(text)
            app.waitForEditorText(text)
            meanwhile()
        } finally {
            mayRead.countDown()
            paneParser = reads
        }
    }

    @Test
    fun eachItemHasAKeyOfItsOwnEvenForPartsThatAreAlike() = runBlocking {
        openNote("---\n---\nsame\n\nsame\n::var[A]{a=1}\n::var[A]{a=1}\n# T\n# T")
        assertPaneShows(
            "divider", "divider", "text 'same'", "text 'same'",
            // The second a defines a name already defined, and says so
            "variable edit-num 'A' a=1", "variable edit-num 'A' a=1 ⚠composition_warning_defined_twice[a]", "title BIG_TITLE 'T'", "title BIG_TITLE 'T'",
        )

        // Two items with one key would stop the LazyColumn of the pane
        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(app.renderedItems),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {}
        )
        val scene = ImageComposeScene(width = 800, height = 1_200, density = Density(1f)) {
            CompositionScreen(compositionUiState = uiState)
        }
        try {
            scene.render()
        } finally {
            scene.close()
        }

        assertEquals(keys.distinct(), keys)
    }

    @Test
    fun typingInsideAPartKeepsTheKeyOfEveryItem() = runBlocking {
        openNote("# T\none\n\n::var[A]{a=1}\n\ntwo\n---")
        assertPaneShows("title BIG_TITLE 'T'", "text 'one'", "variable edit-num 'A' a=1", "text 'two'", "divider")
        val before = keys

        typeAndWaitFor(
            "# Tx\noxne\n\n::var[A]{a=1}\n\ntwo\n---",
            "title BIG_TITLE 'Tx'", "text 'oxne'", "variable edit-num 'A' a=1", "text 'two'", "divider"
        )

        assertEquals(before, keys)
    }

    // Its line is an error line until the closing ``` is typed, then the block it opens
    @Test
    fun aCodeBlockBeingTypedKeepsItsKeyOnceClosed() = runBlocking {
        openNote("# T\n```kotlin\nval x = 1")
        assertPaneShows("title BIG_TITLE 'T'", "error '```kotlin' composition_error_unclosed_fence", "text 'val x = 1'")
        val keyWhileTyped = keys[1]

        typeAndWaitFor("# T\n```kotlin\nval x = 1\n```", "title BIG_TITLE 'T'", "code kotlin 'val x = 1'")

        assertEquals(keyWhileTyped, keys[1])
    }

    // Its line is a card until the closing } is typed, then the field it gives
    @Test
    fun aFieldBeingTypedKeepsItsKeyOnceItReads() = runBlocking {
        openNote("# T\n::var[A]{a=1")
        assertPaneShows("title BIG_TITLE 'T'", "error '::var[A]{a=1' composition_error_directive_unclosed_attributes")
        val keyWhileTyped = keys[1]

        typeAndWaitFor("# T\n::var[A]{a=1}", "title BIG_TITLE 'T'", "variable edit-num 'A' a=1")

        assertEquals(keyWhileTyped, keys[1])
    }

    // As 4.10 says, the label is inline content: its marks are styles, and a \ shows the mark after it
    @Test
    fun theLabelOfAFieldIsReadForItsMarks() = runBlocking {
        openNote("::var[**Budget** (€)]{budget=80}\n::var[a\\]b]{x=1}")

        assertPaneShows("variable edit-num 'Budget (€)' budget=80", "variable edit-num 'a]b' x=1")
        val label = app.renderedItems.filterIsInstance<CompositionItem.Variable>().first().uiState.label
        assertEquals(listOf(0 to 6), label.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }.map { it.start to it.end })
    }

    @Test
    fun aNewPartAboveAFieldKeepsTheKeyOfTheField() = runBlocking {
        openNote("one\n\n::var[A]{a=1}")
        assertPaneShows("text 'one'", "variable edit-num 'A' a=1")
        val keyOfTheField = app.openVariable!!.key

        typeAndWaitFor("# New\nnew\n\none\n\n::var[A]{a=1}", "title BIG_TITLE 'New'", "text 'new'", "text 'one'", "variable edit-num 'A' a=1")

        assertEquals(keyOfTheField, app.openVariable!!.key)
    }

    @Test
    fun writingAFieldKeepsTheKeyOfEveryItem() = runBlocking {
        openNote("# T\n::var[A]{a=1}\nafter")
        assertPaneShows("title BIG_TITLE 'T'", "variable edit-num 'A' a=1", "text 'after'")
        val before = keys

        app.ui { app.openVariable!!.uiState.onValueChange("123") }
        assertPaneShows("title BIG_TITLE 'T'", "variable edit-num 'A' a=123", "text 'after'")

        assertEquals(before, keys)
    }

    @Test
    fun theSameTextInAnotherNoteGivesOtherKeys() = runBlocking {
        val text = "# T\n::var[A]{a=1}"
        val (folder, notes) = app.folder("Folder", "One" to text, "Two" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitUntil("note One is open") { app.openNoteId == notes[0].id }
        assertPaneShows("title BIG_TITLE 'T'", "variable edit-num 'A' a=1")
        val keysOfOne = keys

        app.ui { app.clickNote(folder, notes[1]) }
        app.waitUntil("note Two is shown") { app.openNoteId == notes[1].id && keys != keysOfOne }

        assertPaneShows("title BIG_TITLE 'T'", "variable edit-num 'A' a=1")
        keys.zip(keysOfOne).forEach { (two, one) -> assertNotEquals(one, two) }
    }

    // ---- A FIELD WRITES ITS VALUE BACK ----

    @Test
    fun aFieldKeepsTheEditorCursorWhereItWasAfterItsLine() = runBlocking {
        val text = "before\n::var[Age]{age=4}\nafter"
        openNote(text)
        assertPaneShows("text 'before'", "variable edit-num 'Age' age=4", "text 'after'")
        app.select(TextRange(text.length - 2))

        app.ui { app.openVariable!!.uiState.onValueChange("4321") }
        app.waitForEditorText("before\n::var[Age]{age=4321}\nafter")

        assertEquals(TextRange(text.length - 2 + 3), app.selection)
    }

    @Test
    fun aFieldKeepsTheEditorSelectionWhereItWasBeforeItsLine() = runBlocking {
        openNote("before\n::var[Age]{age=\"4\"}\nafter")
        assertPaneShows("text 'before'", "variable edit-str 'Age' age=4", "text 'after'")
        app.select(TextRange(1, 4))

        app.ui { app.openVariable!!.uiState.onValueChange("") }
        app.waitForEditorText("before\n::var[Age]{age=\"\"}\nafter")

        assertEquals(TextRange(1, 4), app.selection)
    }

    @Test
    fun aFieldKeepsTheEditorCursorInsideItsLineInTheLine() = runBlocking {
        val line = "::var[Age]{age=4567}"
        openNote("$line\nafter")
        assertPaneShows("variable edit-num 'Age' age=4567", "text 'after'")
        app.select(TextRange(line.length - 1))

        app.ui { app.openVariable!!.uiState.onValueChange("4") }
        app.waitForEditorText("::var[Age]{age=4}\nafter")

        // It was just before the }, after the value, and it still is
        assertEquals(TextRange(line.length - 4), app.selection)
    }

    // The pane keeps a field that did not change, and the field it shows then writes where its line
    // is now: the one of the old pane is that one
    @Test
    fun aFieldWhoseLineHasMovedWritesNothingUntilThePaneCatchesUp() = runBlocking {
        openNote("::var[Age]{age=4}")
        assertPaneShows("variable edit-num 'Age' age=4")
        val fieldOfTheOldPane = app.openVariable!!

        typeWhileThePaneIsBehind("x\n\n::var[Age]{age=4}") {
            app.ui { fieldOfTheOldPane.uiState.onValueChange("43") }
            app.settle()
            assertEquals("x\n\n::var[Age]{age=4}", app.editorText)
        }
        assertPaneShows("text 'x'", "variable edit-num 'Age' age=4")

        assertSame(fieldOfTheOldPane, app.openVariable)
        app.ui { fieldOfTheOldPane.uiState.onValueChange("43") }
        app.waitForEditorText("x\n\n::var[Age]{age=43}")
    }

    // The pane keeps only what it would build the same: a part whose own lines did not change but
    // that shows a value of another part is built again when that value changes, a paragraph, a
    // computed field, a cell's formula and a graph alike, and each then writes into the note as it is
    @Test
    fun aPartThatShowsAValueOfAnotherPartIsNewWhenThatValueChanges() = runBlocking {
        val note = "::var[A]{a=1}\n\nLe double est \${a * 2}.\n\n::var-ro[B]{b=\${a * 3}}\n\n" +
            "| x | p |\n|---|---|\n| u | =a * 4 |\n\n```graph G\nx: [1, 2]\ny: [a, 5]\n```"
        openNote(note)
        assertPaneShows(
            "variable edit-num 'A' a=1", "text 'Le double est 2.'", "variable ro-str 'B' b=3",
            "table [[x None, p None], [u, 4]]", "graph line 'G' [ [1.0, 2.0] [1.0, 5.0]]",
        )
        val before = app.renderedItems

        val changed = note.replace("a=1", "a=2")
        typeAndWaitFor(
            changed,
            "variable edit-num 'A' a=2", "text 'Le double est 4.'", "variable ro-str 'B' b=6",
            "table [[x None, p None], [u, 8]]", "graph line 'G' [ [1.0, 2.0] [2.0, 5.0]]",
        )
        app.renderedItems.zip(before).filter { (now, _) -> now !is CompositionItem.Text || now.text.text.isNotBlank() }.forEach { (now, old) ->
            assertNotSame(old, now, "the pane built ${now.key} again")
        }

        // The cell of the new table writes where it is, on the text the note holds
        val table = app.renderedItems.filterIsInstance<CompositionItem.Table>().single().uiState
        app.ui { table.onCellChange!!(0, 0, "u", "uv") }
        app.waitForEditorText(changed.replace("| u |", "| uv |"))
    }

    // A section is built again when a part inside it changes, its own line the same: it shows the new
    // text, and the parts inside it that did not change stay the ones the pane had
    @Test
    fun aSectionWhosePartChangedInTheEditorShowsItAndKeepsTheOthers() = runBlocking {
        val note = "Avant\n\n:::details[Plus]\nDedans\n\n- [ ] pain\n:::\n\nAprès"
        openNote(note)
        assertPaneShows("text 'Avant'", "details closed 'Plus' [text 'Dedans', list - [ ] 'pain']", "text 'Après'")
        val before = section
        val list = before.items.filterIsInstance<CompositionItem.ItemList>().single()

        typeAndWaitFor(note.replace("Dedans", "Dedans bis"), "text 'Avant'", "details closed 'Plus' [text 'Dedans bis', list - [ ] 'pain']", "text 'Après'")
        assertNotSame(before, section)
        assertSame(list, section.items.filterIsInstance<CompositionItem.ItemList>().single())

        // The box of the list it kept ticks the item where its line is now
        app.ui { list.uiState.items.single().onCheckedChange(true) }
        app.waitForEditorText(note.replace("Dedans", "Dedans bis").replace("- [ ] pain", "- [x] pain"))
    }

    // A table inside a section of a note of \r\n, kept while the editor moves the section: a letter
    // typed in a cell, which is not read back, goes into that cell where it is now, and a | typed
    // after it, which is, goes in escaped
    @Test
    fun aCellOfATableInASectionTheEditorMovedWritesWhereItIsNow() = runBlocking {
        val note = "Avant\r\n\r\n:::details[Plus]\r\n| a | b |\r\n|---|---|\r\n| 1 | 2 |\r\n:::\r\n\r\nAprès"
        openNote(note)
        assertPaneShows("text 'Avant'", "details closed 'Plus' [table [[a None, b None], [1, 2]]]", "text 'Après'")
        val table = section.items.filterIsInstance<CompositionItem.Table>().single()

        val moved = note.replace("Avant", "Bien avant")
        typeAndWaitFor(moved, "text 'Bien avant'", "details closed 'Plus' [table [[a None, b None], [1, 2]]]", "text 'Après'")
        assertSame(table, section.items.filterIsInstance<CompositionItem.Table>().single())
        app.ui { assertEquals("2x", (table.uiState.onCellChange!!(0, 1, "2", "2x") as NoteeCellWritten.Written).text) }
        app.waitForEditorText(moved.replace("| 1 | 2 |", "| 1 | 2x |"))
        app.ui { assertEquals("2x\\|", (table.uiState.onCellChange!!(0, 1, "2x", "2x|") as NoteeCellWritten.Written).text) }
        app.waitForEditorText(moved.replace("| 1 | 2 |", "| 1 | 2x\\| |"))
    }

    // Two dividers are alike, whatever marks they are written with: the pane keeps both, and each
    // takes out its own line, where it is now
    @Test
    fun aDividerTheEditorMovedTakesOutItsOwnLine() = runBlocking {
        val note = "Avant\n\n---\n\nEntre\n\n***\n\nAprès"
        openNote(note)
        assertPaneShows("text 'Avant'", "divider", "text 'Entre'", "divider", "text 'Après'")
        val second = app.renderedItems.filterIsInstance<CompositionItem.Divider>()[1]

        val moved = note.replace("Avant", "Bien avant").replace("Entre", "Tout entre")
        typeAndWaitFor(moved, "text 'Bien avant'", "divider", "text 'Tout entre'", "divider", "text 'Après'")
        assertSame(second, app.renderedItems.filterIsInstance<CompositionItem.Divider>()[1])
        app.ui { second.onDelete!!() }
        app.waitForEditorText(moved.replace("***\n\n", ""))
    }

    // An app that writes no other byte causes no conflict copy on another device. Typed: the
    // database leaves out a BOM at the start of the text it saves
    @Test
    fun aFieldChangesOnlyItsValueInTheNote() = runBlocking {
        val before = "\uFEFF# T\r\n::foo[x]{y=1}\r\n:::bar\r\n@var{\"A\";a=1}\r\n::var[ A ] { a = “x” b=1 }  \r\n"
        val after = "\r\n- [ ] c\r"
        openNote("start")
        app.type("$before$after")
        app.waitUntil("the field is rendered") { app.openVariable?.uiState?.value == "x" }

        app.ui { app.openVariable!!.uiState.onValueChange("Jean Paul") }

        app.waitForEditorText(before.replace("“x”", "“Jean Paul”") + after)
    }

    // ---- STYLES INSIDE A PART ----

    // The styles of a text, in a few words each: what they cover, and what they do
    private fun AnnotatedString.styles(): List<String> =
        spanStyles.map { range ->
            val style = range.item
            val what = listOfNotNull(
                style.fontWeight?.let { "weight ${it.weight}" },
                style.fontStyle?.let { "style $it" },
                style.textDecoration?.let { "decoration $it" },
                style.fontFamily?.let { "font $it" },
                style.color.takeIf { it.isSpecified }?.let { "color $it" },
                style.background.takeIf { it.isSpecified }?.let { "background $it" },
            )
            "'${text.substring(range.start, range.end)}' ${what.joinToString()}"
        } + getLinkAnnotations(0, length).map { range ->
            val link = range.item as LinkAnnotation.Url
            "'${text.substring(range.start, range.end)}' link ${link.url} styled ${link.styles?.style != null}"
        }

    @Test
    fun aParagraphShowsItsMarksAsStyles() = runBlocking {
        openNote("**Bold**, *italic*, ~~gone~~, `code`, :red[hot] and [the doc](https://example.com/doc)")

        assertPaneShows("text 'Bold, italic, gone, code, hot and the doc'")
        val text = app.renderedItems.filterIsInstance<CompositionItem.Text>().single().text
        assertEquals(
            listOf(
                "'Bold' weight 700",
                "'italic' style Italic",
                "'gone' decoration TextDecoration.LineThrough",
                "'code' font FontFamily.Monospace, background $SteamyGrayColor",
                "'hot' color $PhoenixRedColor",
                "'the doc' link https://example.com/doc styled true",
            ),
            text.styles()
        )
    }

    @Test
    fun aTitleAndAQuoteShowTheirMarksAsStyles() = runBlocking {
        openNote("# Hi *there*\n> a :blue[cold] quote")

        assertPaneShows("title BIG_TITLE 'Hi there'", "quote 'a cold quote'")
        assertEquals(listOf("'there' style Italic"), app.renderedItems.filterIsInstance<CompositionItem.Title>().single().uiState.title.styles())
        assertEquals(listOf("'cold' color $ElectricBlueColor"), app.renderedItems.filterIsInstance<CompositionItem.Quote>().single().quote.styles())
    }

    // :hl[…] in the colour of a highlighter, :u[…] underlined, and the label of a directive Notee 1
    // does not know as typed, tagged with its name
    @Test
    fun aHighlightAnUnderlineAndADirectiveOfANewerVersionShowAsStyles() = runBlocking {
        openNote(":hl[à lire] :u[important] :foo[texte]")

        assertPaneShows("text 'à lire important texte'")
        val text = app.renderedItems.filterIsInstance<CompositionItem.Text>().single().text
        assertEquals(
            listOf("'à lire' background $NoteeHighlightColor", "'important' decoration TextDecoration.Underline"),
            text.styles()
        )
        val unknown = text.getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, text.length)
        assertEquals(listOf("'texte' foo"), unknown.map { "'${text.substring(it.start, it.end)}' ${it.item}" })
    }

    @Test
    fun aBareAddressInAParagraphIsALink() = runBlocking {
        openNote("Voir https://example.com/horaires ; et/ou le 03/11/2026.")

        assertPaneShows("text 'Voir https://example.com/horaires ; et/ou le 03/11/2026.'")
        val text = app.renderedItems.filterIsInstance<CompositionItem.Text>().single().text
        assertEquals(listOf("'https://example.com/horaires' link https://example.com/horaires styled true"), text.styles())
    }

    // A quote whose first line is [!type] is a callout, as GitHub draws one. Its title and its text
    // show their marks
    @Test
    fun aQuoteWhoseFirstLineIsATypeIsACallout() = runBlocking {
        openNote("> [!tip] *Sacs*\n> Prendre **les** sacs.\n\n> [!Warning]\n\n> [tip]")

        assertPaneShows("callout Tip 'Sacs' 'Prendre les sacs.'", "callout Warning ''", "quote '[tip]'")
    }

    @Test
    fun aMarkInAQuoteDoesNotRunOverAnEmptyLineOfTheQuote() = runBlocking {
        openNote("> *a\n>\n> b*")

        assertPaneShows("quote '*a\n\nb*'")
    }

    @Test
    fun anUnclosedMarkInAParagraphStaysAsTyped() = runBlocking {
        openNote("**a and `b\n\nnext **one**")

        assertPaneShows("text '**a and `b'", "text 'next one'")
    }

    @Test
    fun anArrowBetweenSpacesIsShownAsOne() = runBlocking {
        openNote("-> this is a symbol - > but this is not\na -> b, a->b")

        assertPaneShows("text '→ this is a symbol - > but this is not\na → b, a->b'")
    }

    @Test
    fun anUnknownDirectiveStaysAsTyped() = runBlocking {
        openNote("::foo-x[*a*]\n\n| **a** |\n|---|")

        assertPaneShows("unknown '::foo-x[*a*]'", "table [[a None]]")
    }

    // ---- SECTIONS ----

    private val section get() = app.renderedItems.filterIsInstance<CompositionItem.Details>().single()

    // A tap opens or closes it for this device only: the note stays as it is
    @Test
    fun aSectionOpensAndClosesWithoutWritingIntoTheNote() = runBlocking {
        val text = "# T\n\n:::details[Plus *tard*]\n- [ ] pain\n:::\n"
        openNote(text)
        assertPaneShows("title BIG_TITLE 'T'", "details closed 'Plus tard' [list - [ ] 'pain']")

        app.ui { section.onOpenChange(true) }
        assertPaneShows("title BIG_TITLE 'T'", "details open 'Plus tard' [list - [ ] 'pain']")
        app.ui { section.onOpenChange(false) }
        assertPaneShows("title BIG_TITLE 'T'", "details closed 'Plus tard' [list - [ ] 'pain']")
        app.ui { section.onOpenChange(true) }
        assertPaneShows("title BIG_TITLE 'T'", "details open 'Plus tard' [list - [ ] 'pain']")
        app.settle()

        assertEquals(text, app.editorText)
        // What is typed elsewhere in the note leaves it open
        typeAndWaitFor("# Tx\n\n:::details[Plus *tard*]\n- [ ] pain\n:::\n", "title BIG_TITLE 'Tx'", "details open 'Plus tard' [list - [ ] 'pain']")
    }

    // Each note keeps its own sections open or closed, by their rank in it
    @Test
    fun aSectionStaysOpenWhenItsNoteIsOpenedAgain() = runBlocking {
        val (folder, notes) = app.folder("Folder", "A" to ":::details[A]\na\n:::", "B" to ":::details[B]\nb\n:::")
        app.ui { app.clickNote(folder, notes[0]) }
        assertPaneShows("details closed 'A' [text 'a']")
        app.ui { section.onOpenChange(true) }
        assertPaneShows("details open 'A' [text 'a']")

        app.ui { app.clickNote(folder, notes[1]) }
        assertPaneShows("details closed 'B' [text 'b']")
        app.ui { app.clickNote(folder, notes[0]) }

        assertPaneShows("details open 'A' [text 'a']")
    }

    // {open} opens it, in any case, but open=true does not. A blank title is no title. Each section
    // is opened or closed on its own
    @Test
    fun aSectionWrittenOpenIsOpenUntilItIsClosed() = runBlocking {
        openNote(":::details[A]{OPEN}\na\n:::\n\n:::details\nb\n:::\n\n:::details[ ]{open=true}\nc\n:::")
        assertPaneShows("details open 'A' [text 'a']", "details closed [text 'b']", "details closed [text 'c']")

        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Details>()[0].onOpenChange(false) }
        assertPaneShows("details closed 'A' [text 'a']", "details closed [text 'b']", "details closed [text 'c']")
        app.ui { app.renderedItems.filterIsInstance<CompositionItem.Details>()[1].onOpenChange(true) }

        assertPaneShows("details closed 'A' [text 'a']", "details open [text 'b']", "details closed [text 'c']")
    }

    // Their lines are found in the note as anywhere else
    @Test
    fun aBoxAndAFieldInsideASectionWriteIntoTheirLines() = runBlocking {
        openNote("::::details[A]\n:::details[B]\n- [ ] pain\n::var[N]{n=1}\n:::\n::::")
        assertPaneShows("details closed 'A' [details closed 'B' [list - [ ] 'pain', variable edit-num 'N' n=1]]")
        val inner = (section.items.single() as CompositionItem.Details).items

        app.ui { inner.filterIsInstance<CompositionItem.ItemList>().single().uiState.items.single().onCheckedChange(true) }
        app.waitForEditorText("::::details[A]\n:::details[B]\n- [x] pain\n::var[N]{n=1}\n:::\n::::")
        app.ui { inner.filterIsInstance<CompositionItem.Variable>().single().uiState.onValueChange("2") }

        app.waitForEditorText("::::details[A]\n:::details[B]\n- [x] pain\n::var[N]{n=2}\n:::\n::::")
    }

    // A ::: block of a newer version shows what it holds, framed with its name
    @Test
    fun aContainerOfANewerVersionIsAFrameOfWhatItHolds() = runBlocking {
        openNote(":::foo[x]{a=1}\n# T\n- a\n:::\n:::var[B]{b=1}\nx\n:::\n:::RED[x]\ny\n:::\n::details[z]")

        assertPaneShows(
            "frame foo [title BIG_TITLE 'T', list - 'a']",
            "frame var composition_hint_line_directive[var] [text 'x']",
            "frame red composition_hint_inline_directive[red] [text 'y']",
            "unknown '::details[z]' composition_hint_container_directive[details]",
        )
    }

    @Test
    fun theCardsAndHintsOfContainersReadInEnglishAndInFrench() = runBlocking {
        val texts = listOf(
            Res.string.composition_error_container_never_closed to listOf(":::details"),
            Res.string.composition_error_container_too_deep to emptyList(),
            Res.string.composition_error_container_nothing_to_close to listOf(":::"),
            Res.string.composition_hint_line_directive to listOf("var"),
            Res.string.composition_hint_container_directive to listOf("details"),
            Res.string.composition_details_title to emptyList(),
        )

        assertEquals(
            listOf(
                ":::details never closed", "nested too deep", "::: with nothing to close",
                "var is written alone on its line: ::var[…]", "details goes around lines: :::details[…] then :::", "Details",
            ),
            texts.map { (text, args) -> reasonIn(Locale.ENGLISH, text, args) }
        )
        assertEquals(
            listOf(
                ":::details jamais fermé", "trop imbriqué", "::: sans ouverture",
                "var s'écrit seul sur sa ligne : ::var[…]", "details entoure des lignes : :::details[…] puis :::", "Détails",
            ),
            texts.map { (text, args) -> reasonIn(Locale.FRANCE, text, args) }
        )
    }

    // Its line is a card until the closing ::: is typed, then the section it opens
    @Test
    fun aSectionBeingTypedKeepsItsKeyOnceClosed() = runBlocking {
        openNote("# T\n:::details[A]\nx")
        assertPaneShows("title BIG_TITLE 'T'", "error ':::details[A]' composition_error_container_never_closed[:::details]", "text 'x'")
        val keyWhileTyped = keys[1]

        typeAndWaitFor("# T\n:::details[A]\nx\n:::", "title BIG_TITLE 'T'", "details closed 'A' [text 'x']")

        assertEquals(keyWhileTyped, keys[1])
    }

    // Two items with one key would stop the LazyColumn of the pane, or a section that shows them
    @Test
    fun eachItemInsideASectionHasAKeyOfItsOwn(): Unit = runBlocking {
        openNote("same\n:::details[A]{open}\nsame\n::::details[B]{open}\nsame\n::::\n:::\nsame")
        assertPaneShows("text 'same'", "details open 'A' [text 'same', details open 'B' [text 'same']]", "text 'same'")

        val everyKey = mutableListOf<String>()
        val toSee = ArrayDeque(app.renderedItems)
        while (toSee.isNotEmpty()) {
            val item = toSee.removeFirst()
            everyKey += item.key
            if (item is CompositionItem.Details) toSee.addAll(item.items)
        }

        val uiState = CompositionUiState(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
            compositionItemListStateFlow = MutableStateFlow(app.renderedItems),
            isFullScreenStateFlow = MutableStateFlow(false),
            onLeaveFullScreen = {}
        )
        val scene = ImageComposeScene(width = 800, height = 1_200, density = Density(1f)) {
            CompositionScreen(compositionUiState = uiState)
        }
        try {
            scene.render()
        } finally {
            scene.close()
        }

        assertEquals(everyKey.distinct(), everyKey)
    }

    // ---- LISTS ----

    @Test
    fun aListIsOneItemWithItsBulletsNumbersAndBoxes() = runBlocking {
        openNote("# Courses\n- **café**\n  - [ ] noir\n1. pain\n- [x] lait\nafter")

        assertPaneShows(
            "title BIG_TITLE 'Courses'",
            "list - 'café' |   - [ ] 'noir' | 1. 'pain' | - [x] 'lait'",
            "text 'after'",
        )
        val list = app.renderedItems.filterIsInstance<CompositionItem.ItemList>().single()
        assertEquals(listOf("'café' weight 700"), list.uiState.items[0].text.styles())
    }

    @Test
    fun twoListsHaveAKeyEach() = runBlocking {
        openNote("- a\n\n- b")

        assertPaneShows("list - 'a'", "list - 'b'")
        assertEquals(keys.distinct(), keys)
    }

    // ---- A BOX WRITES ITSELF BACK ----

    private val tasks get() = app.renderedItems.filterIsInstance<CompositionItem.ItemList>().flatMap { it.uiState.items }

    @Test
    fun tickingABoxWritesAnXInItsLine() = runBlocking {
        val (folder, notes) = app.folder("Folder", "Note" to "- [ ] a\n- [ ] b")
        app.ui { app.clickNote(folder, notes[0]) }
        assertPaneShows("list - [ ] 'a' | - [ ] 'b'")

        app.ui { tasks[1].onCheckedChange(true) }

        app.waitForEditorText("- [ ] a\n- [x] b")
        assertPaneShows("list - [ ] 'a' | - [x] 'b'")
        app.waitForDatabaseText(notes[0].id, "- [ ] a\n- [x] b")
    }

    @Test
    fun untickingABoxWritesASpaceInItsLine() = runBlocking {
        openNote("- [x] a\n- [X] b")
        assertPaneShows("list - [x] 'a' | - [x] 'b'")

        app.ui { tasks[1].onCheckedChange(false) }
        app.waitForEditorText("- [x] a\n- [ ] b")
        assertPaneShows("list - [x] 'a' | - [ ] 'b'")

        app.ui { tasks[0].onCheckedChange(false) }
        app.waitForEditorText("- [ ] a\n- [ ] b")
    }

    @Test
    fun theBoxOfAnItemThatGoesOnOverTwoLinesWritesItsX() = runBlocking {
        openNote("- [ ] pain\n  de campagne\n- [ ] lait")
        assertPaneShows("list - [ ] 'pain\nde campagne' | - [ ] 'lait'")

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("- [x] pain\n  de campagne\n- [ ] lait")
    }

    @Test
    fun aBoxWritesItsXInANoteWrittenOnWindowsOrOnAnOldMac() = runBlocking {
        openNote("- [ ] a\r\n- [ ] b\r- [ ] c\r\n")
        assertPaneShows("list - [ ] 'a' | - [ ] 'b' | - [ ] 'c'")

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("- [x] a\r\n- [ ] b\r- [ ] c\r\n")
        assertPaneShows("list - [x] 'a' | - [ ] 'b' | - [ ] 'c'")

        app.ui { tasks[1].onCheckedChange(true) }
        app.waitForEditorText("- [x] a\r\n- [x] b\r- [ ] c\r\n")
        assertPaneShows("list - [x] 'a' | - [x] 'b' | - [ ] 'c'")

        app.ui { tasks[2].onCheckedChange(true) }
        app.waitForEditorText("- [x] a\r\n- [x] b\r- [x] c\r\n")
    }

    // Typed: the database leaves out a BOM at the start of the text it saves
    @Test
    fun aBoxOnTheFirstLineOfANoteThatStartsWithABomWritesItsX() = runBlocking {
        openNote("start")
        typeAndWaitFor("\uFEFF- [ ] pain", "list - [ ] 'pain'")

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("\uFEFF- [x] pain")
    }

    @Test
    fun aBoxWithANoBreakSpaceInItWritesItsX() = runBlocking {
        openNote("- [\u00A0] pain")
        assertPaneShows("list - [ ] 'pain'")

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("- [x] pain")
    }

    @Test
    fun aBoxAfterTwoSpacesWritesItsX() = runBlocking {
        openNote("-  [ ] pain")
        assertPaneShows("list - [ ] 'pain'")

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("-  [x] pain")
    }

    @Test
    fun aBoxKeepsTheEditorSelectionWhereItWas() = runBlocking {
        openNote("before\n- [ ] a\nafter")
        assertPaneShows("text 'before'", "list - [ ] 'a'", "text 'after'")
        // From inside "before" to inside the box
        app.select(TextRange(2, 11))

        app.ui { tasks[0].onCheckedChange(true) }
        app.waitForEditorText("before\n- [x] a\nafter")

        assertEquals(TextRange(2, 11), app.selection)
    }

    // The pane keeps a list that did not change, and its box then writes where its line is now: the
    // box of the old pane is that one
    @Test
    fun aBoxWhoseLineHasMovedWritesNothingUntilThePaneCatchesUp() = runBlocking {
        openNote("- [ ] a")
        assertPaneShows("list - [ ] 'a'")
        val boxOfTheOldPane = tasks[0]

        typeWhileThePaneIsBehind("x\n\n- [ ] a") {
            app.ui { boxOfTheOldPane.onCheckedChange(true) }
            app.settle()
            assertEquals("x\n\n- [ ] a", app.editorText)
        }
        assertPaneShows("text 'x'", "list - [ ] 'a'")

        assertSame(boxOfTheOldPane, tasks[0])
        app.ui { boxOfTheOldPane.onCheckedChange(true) }
        app.waitForEditorText("x\n\n- [x] a")
    }

    @Test
    fun aBoxWhoseLineHasChangedWritesNothing() = runBlocking {
        openNote("- [ ] a\nb")
        assertPaneShows("list - [ ] 'a'", "text 'b'")
        val boxOfTheOldPane = tasks[0]

        typeAndWaitFor("- [ ] ab\nb", "list - [ ] 'ab'", "text 'b'")
        app.ui { boxOfTheOldPane.onCheckedChange(true) }
        app.settle()

        assertEquals("- [ ] ab\nb", app.editorText)
    }

    @Test
    fun aBoxWhoseLineHasBecomeAnotherOfTheSameLengthWritesNothing() = runBlocking {
        openNote("- [ ] a")
        assertPaneShows("list - [ ] 'a'")
        val boxOfTheOldPane = tasks[0]

        // The box and both ends of the line are where they were, only its text has changed
        typeAndWaitFor("- [ ] b", "list - [ ] 'b'")
        app.ui { boxOfTheOldPane.onCheckedChange(true) }
        app.settle()

        assertEquals("- [ ] b", app.editorText)
    }

    @Test
    fun aBoxWhoseBracketsHoldSomethingElseWritesNothing() = runBlocking {
        openNote("- [ ] a")
        assertPaneShows("list - [ ] 'a'")
        val boxOfTheOldPane = tasks[0]

        typeAndWaitFor("- [y] a", "list - '[y] a'")
        app.ui { boxOfTheOldPane.onCheckedChange(true) }
        app.settle()

        assertEquals("- [y] a", app.editorText)
    }

    @Test
    fun aBoxWhoseLineNoLongerStartsALineWritesNothing() = runBlocking {
        openNote("b\n- [ ] a")
        assertPaneShows("text 'b'", "list - [ ] 'a'")
        val boxOfTheOldPane = tasks[0]

        // The same characters at the same place, but no longer at the start of a line
        typeAndWaitFor("bb- [ ] a", "text 'bb- [ ] a'")
        app.ui { boxOfTheOldPane.onCheckedChange(true) }
        app.settle()

        assertEquals("bb- [ ] a", app.editorText)
    }

    // ---- CODE BLOCKS ----

    private val code get() = app.renderedItems.filterIsInstance<CompositionItem.Code>().single().code

    @Test
    fun aCodeBlockIsColouredByTheLanguageItsFenceNames() = runBlocking {
        listOf("kotlin", "Kotlin", "kt", "java", "js", "python").forEach { language ->
            val text = "```$language\nval x = \"s\" // c\n```"
            openNote(text)
            assertPaneShows("code ${language.lowercase()} 'val x = \"s\" // c'")

            val colours = code.spanStyles.map { it.item.color }.distinct()
            assertTrue(colours.size > 1, "The $language block is coloured with $colours")
        }
    }

    @Test
    fun aCodeBlockOfALanguageNobodyKnowsOrOfNoneIsPlain() = runBlocking {
        listOf("", "notalanguage").forEach { language ->
            openNote("```$language\nval x = \"s\" // c\n```")
            assertPaneShows("code $language 'val x = \"s\" // c'")

            assertEquals(emptyList(), code.spanStyles, "In the $language block")
        }
    }

    // A StackOverflowError while colouring is no Exception: nothing on the way catches it, and the
    // pane would never change again. The sizes the review found, and one no warm JIT can take
    @Test
    fun aKotlinBlockWithAStringThatNeverClosesIsShownAndThePaneGoesOn() = runBlocking {
        openNote("start")

        listOf(4_513, 60_000).forEach { length ->
            val code = kotlinCodeWithAnUnclosedString(length)
            typeAndWaitForTheBlockThenTheTitleAfterIt("```kotlin\n$code\n```", code)
        }
    }

    @Test
    fun aJsonBlockWithALongStringOnOneLineIsShownAndThePaneGoesOn() = runBlocking {
        openNote("start")

        listOf(6_008, 60_000).forEach { length ->
            val code = jsonCodeWithALongString(length)
            typeAndWaitForTheBlockThenTheTitleAfterIt("```json\n$code\n```", code)
        }
    }

    private suspend fun typeAndWaitForTheBlockThenTheTitleAfterIt(text: String, code: String) {
        app.type(text)
        app.waitUntil("the pane shows the block of ${code.length} characters", timeoutMillis = 10_000) {
            app.renderedItems.filterIsInstance<CompositionItem.Code>().singleOrNull()?.code?.text == code
        }

        app.type("$text\n# After")
        app.waitUntil("the pane shows the title after the block of ${code.length} characters", timeoutMillis = 10_000) {
            app.renderedItems.shown().last() == "title BIG_TITLE 'After'"
        }
    }
}

// Kotlin with a " that never closes, as one typed above lines that hold no other ": about length
// characters from the " to the end
internal fun kotlinCodeWithAnUnclosedString(length: Int) =
    "val a = \"" + "val x = y + 1\n".repeat(length / 14) + "val end = 0"

// JSON with a string of length characters on one line, as a picture pasted in it
internal fun jsonCodeWithALongString(length: Int) =
    "{\"image\": \"data:image/png;base64," + "A".repeat(length) + "\"}"
