package com.melanoxy.noteelus.notee

import androidx.compose.ui.graphics.isSpecified
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeCellRect
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.argOf
import com.melanoxy.noteelus.core.notee.noteeBlockMoveEdits
import com.melanoxy.noteelus.core.notee.noteePictureCropValue
import com.melanoxy.noteelus.core.notee.noteePictureKeyEdit
import com.melanoxy.noteelus.core.notee.noteePictureReset
import com.melanoxy.noteelus.core.notee.noteePictureWidthValue
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import com.melanoxy.noteelus.core.notee.without
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.NoteeGraphSettingsUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableAction
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphColorOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.NoteePaneBlock
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownKey
import com.melanoxy.noteelus.ui.screens.composition.NoteeShownEditing
import com.melanoxy.noteelus.ui.screens.composition.NOTEE_CHIP_TAG
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.screens.composition.NOTEE_UNKNOWN_DIRECTIVE_TAG
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeNoteLink.NoteeNoteLinkState
import com.melanoxy.noteelus.ui.components.items.noteLinkPicker.NoteLinkChoice
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

// The tests of the milestones built, M1 to M7, that do not hold yet. Whoever makes one hold takes
// it out of this list: the test fails when a test outside the list fails, and when a test in the
// list holds
private val STILL_TO_BUILD = setOf<Int>()

// The tests that M2 to M7 build; every other test built is one of M1. 143 and 186 are M1 tests that
// M4 completes or replaces, and 189 and 190 M1 tests that M5 replaces
private val M2_CASES = (21..29).toSet()
private val M3_CASES = (49..52).toSet()
private val M4_CASES = setOf(81, 92, 93, 94, 95, 105, 106, 107, 108, 109, 112, 113, 116, 119, 128, 186) + (134..152) + (155..158)
private val M5_CASES = setOf(18, 189, 190)
private val M6_CASES = (67..70).toSet()
// The keys of 166 and 167 are in a vault of the test: M8's store of this device is not built
private val M7_CASES = setOf(153, 154) + (159..171)
// The linked notes of M9 (4.18): the notes they link to are on the device of the test
private val M9_CASES = (191..208).toSet()
// The size, alignment, crop and rotation of a picture, lot 6g-1
private val PICTURE_CASES = (209..219).toSet()
// The videos, docs/design/video.md
private val VIDEO_CASES = (220..224).toSet()
// The settings of a graph (4.12) and what its settings panel writes, lot 6h
private val GRAPH_SETTINGS_CASES = (225..228).toSet()
// The colours of a table's cells (4.11), lot T
private val CELL_COLOUR_CASES = (229..237).toSet()
// The empty lines, what is typed is what is seen (4.2), lot B
private val EMPTY_LINE_CASES = (238..247).toSet()

// The notes the tests of M9 link to, by uuid. ABSENT_UUID is on no device
private const val BUDGET_UUID = "7c9e6679-7425-40de-944b-e07fc1f90ae7"
private const val B_UUID = "b0b0b0b0-0000-4000-8000-000000000001"
private const val TRASHED_UUID = "b0b0b0b0-0000-4000-8000-000000000002"
private const val CHANGED_UUID = "b0b0b0b0-0000-4000-8000-000000000003"
private const val BUDGET_ANNUEL_UUID = "b0b0b0b0-0000-4000-8000-000000000004"
private const val ABSENT_UUID = "b0b0b0b0-0000-4000-8000-0000000000ff"
private const val ABSENT = "absente de cet appareil"
private const val TRASHED = "dans la corbeille"

// The texts the spec gives the pane, in French
private const val UNCLOSED_FENCE = "bloc ``` jamais fermé"
private const val UNKNOWN_COMPONENT = "composant Notee inconnu (version plus récente ?)"
private const val NEWER_VERSION = "Cette note utilise une version plus récente de Noteelus"
private const val NOTHING_TO_CLOSE = "::: sans ouverture"

// How many times a timing test measures a ratio at most while it runs over
private const val MAX_MEASURES = 5

// How many pairs of runs, one of each size, a ratio is the median of
private const val PAIRS_MEASURED = 31

// The conformance tests of Notee 1: docs/notee1/conformance-v1.txt, one test per line, as section
// 13 of docs/notee1/notee-syntax-v1.md lists them. A copy of the file is in the resources of the
// tests, and line N of it is test N.
//
// Each test of M1 to M7 is written below as what the rendered pane shows for a note, in the few
// words of shown(), or as what a field or a box writes into the note. The real ViewModels read each
// note with the real block and inline parsers, as the app does. A test of a later milestone is
// listed with that milestone, and is not run.
//
// What the pane shows, one string per item:
//   H1[…] … H6[…]                    a title, by its size: one size a level, H6 the smallest
//   HR                               a divider
//   P[…]                             a paragraph
//   Table[A ¦ :B: ⏎ 1 ¦ 2]           a table: its header, each cell as its |---| line lines it up (:A
//                                    left, A: right, :A: centre), then each row, ⏎ apart, its cells
//                                    apart by ¦. Table(courses 'Courses (€)')[…] with the name and the
//                                    caption of its Table: line, then ⚠text for each warning
//   Details(closed 'Titre')[… · …]   a :::details section, open or closed, its title, then the items
//                                    inside it, apart by ·
//   Frame(foo)[…]                    a ::: container of a newer version, Frame(foo|hint)[…] with its hint
//   Text(kind)[…]                    another part shown as typed, by the kind of its key
//   Q[…]                             a quote
//   Callout(tip)[…]                  a callout of that type, Callout(note 'Plié')[…] with its title
//   List[0:- a | 1:1) b | 0:- [x] c] a list: each item's level from 0, its mark, its box and its text
//   Code(kotlin)[…]                  a code block, Code(data-csv|hint)[…] with its hint
//   Card[text|reason]                a red card: the text as typed, and why
//   Grey[text]                       a grey card: an unknown directive, Grey[text|hint] with its hint
//   Field[edit 'Label' name=value]   a field: its mode, its label, its name and its value, then
//                                    ⚠text for each warning it shows
//   Graph(line 'Titre')[…]           a graph: its kind, its title, then each series by its colour (c1,
//                                    c2: one per colour, in order) and its points, as c1(8,10)(12,14),
//                                    then its x labels, as x«lun|mar», then each chip, as chip«…»
//   Banner[…]                        the banner of a note made for a newer version
// What the editor says under the text about the lines of its cursor is shown as Hint[…]
// A text shows its styles as B[bold], I[italic], S[strike], C[code], red[…], green[…], blue[…],
// hl[…], u[…], dotted[…] (an unknown inline directive), L(url)[a link] and chip[…] (a value that
// gives none). ⏎ is a line break. A pie shows each series as its numbers, c1[1,2].
// In what a test expects, ⋯ stands for any text, where the spec gives no words.
class ConformanceTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() {
        app.close()
    }

    private val listText = javaClass.getResource("/notee1/conformance-v1.txt")!!.readText()

    // Line N is test N
    private val listLines = listText.lines().dropLastWhile { it.isEmpty() }

    // ---- THE LIST ----

    // A part of a test of a milestone built, run on its own
    private class Check(val case: Int, val what: String, val run: suspend () -> Unit)

    private val checks = mutableListOf<Check>()

    // The tests of later milestones, with the milestone and the reason
    private val laterCases = mutableMapOf<Int, String>()

    private val builtCases get() = checks.map { it.case }.toSortedSet()

    // The pane shows these items for this note
    private fun shows(case: Int, note: String, vararg expected: String) {
        checks += Check(case, "'${note.shown()}'") { assertPaneShows(note, expected.toList()) }
    }

    // Typing value into the only field of the note writes this into the note, or nothing when
    // written is null. The cursor of the editor, put at cursor before, stays there
    private fun writesField(case: Int, note: String, value: String, written: String?, cursor: Int? = null) {
        checks += Check(case, "'${note.shown()}' + '${value.shown()}'") {
            val field = fieldOf(paneOf(note))
            cursor?.let { app.select(TextRange(it)) }
            app.ui { field.uiState.onValueChange(value) }
            assertWritten(note, written)
            cursor?.let { assertEquals(TextRange(it), app.selection, "the cursor of the editor") }
        }
    }

    // The only field of the note outlines value in red, since its type cannot write it
    private fun outlines(case: Int, note: String, value: String) {
        checks += Check(case, "'${note.shown()}' + '${value.shown()}' outlined") {
            if (fieldOf(paneOf(note)).uiState.accepts(value)) fail("not outlined in red")
        }
    }

    // A value typed into the only field of the note reads back from the note as typed
    private fun readsBack(case: Int, note: String, value: String) {
        checks += Check(case, "'${note.shown()}' + '${value.shown()}'") {
            val field = fieldOf(paneOf(note))
            app.ui { field.uiState.onValueChange(value) }
            withTimeoutOrNull(1_500) { while (app.editorText == note) delay(10) } ?: fail("nothing is written")
            val written = app.editorText
            assertEquals(value.shown(), fieldOf(paneOf(written)).uiState.value.shown(), "read back from '${written.shown()}'")
        }
    }

    // The only graph of the note is drawn this high, or its series or slices in the colours of these
    // names, in order
    private fun graphDrawn(case: Int, note: String, height: Int? = null, colors: List<String>? = null) {
        checks += Check(case, "'${note.shown()}' drawn") {
            val graph = paneOf(note).filterIsInstance<CompositionItem.Graph>().singleOrNull()?.uiState ?: fail("no graph in ${paneOf(note).shownAll()}")
            height?.let { assertEquals(it, graph.height, "the height") }
            colors?.let { names ->
                val drawn = if (graph.graphType == "pie") graph.sliceColors else graph.graphItems.map { it.color }
                assertEquals(names.map { noteeGraphColorOf(it) }, drawn, "the colours of $names")
            }
        }
    }

    // A change of the settings panel of the only graph of the note writes this into the note
    private fun writesGraph(case: Int, note: String, change: NoteeGraphSettingsUiState.() -> Unit, written: String) {
        checks += Check(case, "'${note.shown()}' + a setting") {
            val settings = paneOf(note).filterIsInstance<CompositionItem.Graph>().single().uiState.settings ?: fail("no settings panel")
            app.ui { settings.change() }
            assertWritten(note, written)
        }
    }

    // A write of the pane into the only table of the note writes this into the note; with undoes, one
    // Annuler then gives the note back
    private fun writesTable(case: Int, note: String, written: String, undoes: Boolean = false, change: NoteeTableUiState.() -> Unit) {
        checks += Check(case, "'${note.shown()}' + a write of its table") {
            val table = paneOf(note).filterIsInstance<CompositionItem.Table>().single().uiState
            app.ui { table.change() }
            assertWritten(note, written)
            if (undoes) {
                app.ui { table.onUndo() }
                assertWritten(written, note)
            }
        }
    }

    // Ticking or unticking the only box of the note writes this into the note, or nothing when
    // written is null
    private fun ticksBox(case: Int, note: String, written: String?) {
        checks += Check(case, "'${note.shown()}', its box ticked") {
            val items = paneOf(note).withTheItemsInside().filterIsInstance<CompositionItem.ItemList>().flatMap { it.uiState.items }
            val box = items.singleOrNull { it.isChecked != null } ?: fail("no box in ${paneOf(note).shownAll()}")
            app.ui { box.onCheckedChange(box.isChecked != true) }
            assertWritten(note, written)
        }
    }

    // The editor says this about the note, in French, while its cursor is at cursor: at the end of the
    // note when it is null. The note stays as typed
    private fun hints(case: Int, note: String, hint: String, cursor: Int? = null) {
        checks += Check(case, "'${note.shown()}' hinted") {
            paneOf(note)
            cursor?.let { app.select(TextRange(it)) }
            withTimeoutOrNull(1_500) { while (!editorHint().isShownAs(hint)) delay(10) }
            val shown = editorHint()
            if (!shown.isShownAs(hint)) fail("the editor says $shown, not $hint")
            assertEquals(note.shown(), app.editorText.shown(), "the note stays as typed")
        }
    }

    private suspend fun editorHint() = "Hint[${app.editorHint?.let { getString(it.text, *it.args.toTypedArray()) } ?: ""}]"

    // The only field of the note is of this type: str, num, int, bool or choice
    private fun typed(case: Int, note: String, type: String) {
        checks += Check(case, "'${note.shown()}' is $type") {
            val field = fieldOf(paneOf(note))
            assertEquals(type, field.uiState.inputType, "the type of the field")
        }
    }

    // The only field of the note is a choice of these items
    private fun choice(case: Int, note: String, options: List<String>) {
        checks += Check(case, "'${note.shown()}' offers $options") {
            val field = fieldOf(paneOf(note))
            assertEquals("choice", field.uiState.inputType, "the type of the field")
            assertEquals(options, field.uiState.options, "the items of the choice")
        }
    }

    // A tap on ↻ of the only api of the note sends this address
    private fun asks(case: Int, note: String, url: String) {
        checks += Check(case, "'${note.shown()}' asks") {
            val api = paneOf(note).withTheItemsInside().filterIsInstance<CompositionItem.Api>().singleOrNull() ?: fail("no api in ${paneOf(note).shownAll()}")
            val before = app.apiFetcher.requests.size
            app.ui { api.uiState.onRefresh() }
            app.waitUntil("the api is asked") { app.apiFetcher.requests.size > before }
            assertEquals(url, app.apiFetcher.requests.last().url)
        }
    }

    // No api of the note can be asked: it has no ↻, and nothing was sent
    private fun asksNothing(case: Int, note: String) {
        checks += Check(case, "'${note.shown()}' asks nothing") {
            val before = app.apiFetcher.requests.size
            val apis = paneOf(note).withTheItemsInside().filterIsInstance<CompositionItem.Api>()
            if (apis.isNotEmpty()) fail("an api can be asked: ${apis.map { it.uiState.name }}")
            assertEquals(before, app.apiFetcher.requests.size, "the requests sent")
        }
    }

    // A tap on ↻ of each api of the note, which answer by host, then the pane shows these items
    private fun answered(case: Int, note: String, answers: Map<String, String>, vararg expected: String) {
        checks += Check(case, "'${note.shown()}' answered") {
            val before = app.apiFetcher.requests.size
            app.apiFetcher.answers.putAll(answers)
            paneOf(note).withTheItemsInside().filterIsInstance<CompositionItem.Api>().forEach { api -> app.ui { api.uiState.onRefresh() } }
            withTimeoutOrNull(3_000) {
                while (app.renderedItems.shownAll().let { shown -> shown.size != expected.size || !shown.zip(expected).all { (item, wanted) -> item.isShownAs(wanted) } }) delay(10)
            }
            val shown = app.renderedItems.shownAll()
            if (shown.size != expected.size || !shown.zip(expected).all { (item, wanted) -> item.isShownAs(wanted) }) fail("shows $shown, not ${expected.toList()}")
            val sent = app.apiFetcher.requests.drop(before)
            assertTrue(sent.none { request -> request.host !in answers }, "a request went to a host that was not asked: ${sent.map { it.host }}")
        }
    }

    // The checks that add holds this key on the device while they run
    private fun withAKey(case: Int, name: String, key: NoteeKey, add: () -> Unit) {
        checks += Check(case, "the key $name") {
            app.keys[name] = key
            app.compositionViewModel.refreshKeys()
        }
        add()
        checks += Check(case, "no key $name") {
            app.keys.remove(name)
            app.compositionViewModel.refreshKeys()
        }
    }

    private fun times(case: Int, what: String, check: () -> Unit) {
        checks += Check(case, what) { check() }
    }

    // The note B the tests of M9 read, which links back to A, the open note, whose uuid is known
    // once it is made
    private fun noteB(aUuid: String) = listOf(
        "::var[Épargne]{epargne=1200}",
        "::var-hide{part=\${epargne / 12}}",
        "",
        "Table : sorties",
        "| Sortie    | Prix               |",
        "|-----------|-------------------:|",
        "| Cinéma    | 9,50               |",
        "| Musée     | 12                 |",
        "| Concert   |                    |",
        "| **Total** | =sum(sorties.prix) |",
        "",
        "```api meteo",
        "GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m",
        "```",
        "",
        "::note[A]{a=$aUuid}",
        "::var{x=\${a.y}}",
    ).joinToString("\n")

    // The notes the tests of M9 link to, in a folder of their own
    private suspend fun addTheLinkedNotes() {
        val open = app.liveNotes().single { it.id == app.openNoteId }
        val folderId = app.folderDao.upsert(FolderEntity(name = "Liées"))
        app.noteDao.upsert(NoteEntity(folderId = folderId, title = "Budget 2027", content = "", uuid = BUDGET_UUID))
        app.noteDao.upsert(NoteEntity(folderId = folderId, title = "B", content = noteB(open.uuid), uuid = B_UUID))
        app.noteDao.upsert(NoteEntity(folderId = folderId, title = "B", content = "::var[Épargne]{epargne=1200}", uuid = TRASHED_UUID, deletedAt = Clock.System.now()))
        app.noteDao.upsert(NoteEntity(folderId = folderId, title = "B", content = "::var[Épargne]{epargne=1200}", uuid = CHANGED_UUID))
        app.noteDao.upsert(NoteEntity(folderId = folderId, title = "Budget annuel", content = "", uuid = BUDGET_ANNUEL_UUID))
    }

    private fun later(cases: IntRange, why: String) = cases.forEach { laterCases[it] = why }

    private fun later(case: Int, why: String) = later(case..case, why)

    // ---- THE TESTS, BY THE SECTIONS OF THE LIST ----

    init {
        // ---- BLOCKS ----
        shows(1, "# Titre", "H1[Titre]")
        shows(2, "###### Six", "H6[Six]")
        shows(3, "####### sept", "P[####### sept]")
        shows(4, "#", "H1[]")
        shows(5, "#tag en début de ligne", "P[#tag en début de ligne]")
        shows(5, "C# rocks", "P[C# rocks]")
        shows(6, "Texte\n---", "P[Texte]", "HR")
        listOf("- - -", "* * *", "___", "—-").forEach { shows(7, it, "HR") }
        shows(8, "--", "P[--]")
        shows(9, " ---", "P[ ---]")
        shows(10, "```kotlin\nfun x() = 1\n```", "Code(kotlin)[fun x() = 1]")
        shows(11, "```npm install``` puis relancer\n# Dimanche", "P[C[npm install] puis relancer]", "H1[Dimanche]")
        shows(12, "```kotlin\nx\n# Dimanche", "Card[```kotlin|$UNCLOSED_FENCE]", "P[x]", "H1[Dimanche]")
        shows(
            13, "``graph-bar Dépenses\nx: a\ny: b\n```\n# Dimanche",
            "P[``graph-bar Dépenses⏎x: a⏎y: b]", "Card[```|$UNCLOSED_FENCE]", "H1[Dimanche]"
        )
        shows(14, "````markdown\n```kotlin\nx\n```\n````", "Code(markdown)[```kotlin⏎x⏎```]")
        shows(15, "```kotlin\nx\n````", "Code(kotlin)[x]")
        shows(16, "````kotlin\nx\n```", "Card[````kotlin|$UNCLOSED_FENCE]", "P[x]", "Card[```|$UNCLOSED_FENCE]")
        shows(17, "~~~\nx\n~~~", "P[~~~⏎x⏎~~~]")
        shows(17, "~~~ Fin de la liste ~~~", "P[~~~ Fin de la liste ~~~]")
        // A bar graph labels each x item, at equal steps
        shows(18, "```Graph-bar Dépenses\nx: [1]\ny: [2]\n```", "Graph(bar 'Dépenses')[c1(0,2) x«1»]")
        shows(19, "```graph-bar Dépenses {2026}\nx: [1]\ny: [2]\n```", "Graph(bar 'Dépenses {2026}')[c1(0,2) x«1»]")
        shows(19, "```graph-bar Dépenses {height=200}\nx: [1]\ny: [2]\n```", "Graph(bar 'Dépenses')[c1(0,2) x«1»]")
        shows(20, "```data-csv\na,b\n```", "Code(data-csv|$UNKNOWN_COMPONENT)[a,b]")
        shows(21, ":::details[Titre]\n\n- a\n\n:::\naprès", "Details(closed 'Titre')[List[0:- a]]", "P[après]")
        shows(22, ":::details[Notes]\n- farine\n# Étapes", "Card[:::details[Notes]|:::details jamais fermé]", "List[0:- farine]", "H1[Étapes]")
        shows(23, "::::details[Notes]\ntexte\n:::", "Card[::::details[Notes]|⋯jamais fermé]", "P[texte]", "Card[:::|$NOTHING_TO_CLOSE]")
        shows(24, ":::var[Budget]{budget=80}\n# Dimanche", "Card[:::var[Budget]{budget=80}|⋯]", "H1[Dimanche]")
        shows(25, "::::details[A]\n:::details[B]\nx\n:::\ny\n::::", "Details(closed 'A')[Details(closed 'B')[P[x]] · P[y]]")
        shows(
            26, ":::details[Code]\n```kotlin\nfun main() {}\n:::\n# Dimanche",
            "Details(closed 'Code')[Card[```kotlin|$UNCLOSED_FENCE] · P[fun main() {}]]", "H1[Dimanche]"
        )
        shows(27, ":::details[Doc]\n```markdown\n:::\n```\n:::", "Details(closed 'Doc')[Code(markdown)[:::]]")
        shows(28, "texte\n:::\nsuite", "P[texte]", "Card[:::|$NOTHING_TO_CLOSE]", "P[suite]")
        // The 8 first open the ones after them, which are too deep, and none is closed
        val openers = List(3_000) { ":::a" }.joinToString("\n")
        shows(29, openers, *(List(8) { "Card[:::a|:::a jamais fermé]" } + List(2_992) { "Card[:::a|trop imbriqué]" }).toTypedArray())
        times(29, "3000 lines ':::a' are read in under a second") {
            val time = bestTimeOf { readAsThePaneDoes(openers) }
            println("Test 29: 3000 lines ':::a' read in $time")
            assertTrue(time < 1.seconds, "read in $time")
        }
        listOf("::var[Budget]{budget=80}", "::var[Budget] {budget=80}", "::var[Budget]{budget = 80}").forEach {
            shows(30, it, "Field[edit 'Budget' budget=80]")
        }
        shows(31, "::var[Budget]{budget=80} // à revoir", "Card[::var[Budget]{budget=80} // à revoir|texte après la directive]")
        shows(
            32, "::var[Nb]{nb-personnes=3}",
            "Card[::var[Nb]{nb-personnes=3}|attributs illisibles : - n'est pas permis dans un nom]"
        )
        shows(33, "::var[Pas fermé{budget=80}", "Card[::var[Pas fermé{budget=80}|[ jamais fermé]")
        shows(34, "::Var[Budget]{budget=80}", "Field[edit 'Budget' budget=80]")
        shows(35, "::red[x]", "Grey[::red[x]|red s'écrit dans une ligne : :red[…]]")
        shows(36, "::foo[Truc]{a=1}", "Grey[::foo[Truc]{a=1}]")
        shows(37, "  ::var[B]{b=1}", "P[  ::var[B]{b=1}]")
        shows(38, "::notee{v=2}\n- [ ] pain", "Banner[$NEWER_VERSION]", "List[0:- [ ] pain]")
        ticksBox(38, "::notee{v=2}\n- [ ] pain", written = null)
        shows(39, "\uFEFF# Courses", "H1[Courses]")
        shows(39, "\uFEFF::notee{v=2}", "Banner[$NEWER_VERSION]")
        shows(40, "a\rb\r\nc\nd", "P[a⏎b⏎c⏎d]")

        // ---- TABLES ----
        shows(41, "| A | B |\n|---|---|\n| 1 | 2 |", "Table[A ¦ B⏎1 ¦ 2]")
        shows(42, "A | B\n--- | ---\n1 | 2", "Table[A ¦ B⏎1 ¦ 2]")
        // The spec gives no words for this hint: the editor names the two numbers of cells
        shows(43, "| A | B |\n|---|---|---|", "P[| A | B |⏎|---|---|---|]")
        hints(43, "| A | B |\n|---|---|---|", "Hint[2 cellules dans l'en-tête, 3 dessous : ce n'est pas un tableau]")
        val table = "| Article | Prix |\n|---|---|\n| Pain | 1.20 |"
        val tableShown = "Article ¦ Prix⏎Pain ¦ 1,20"
        shows(44, "$table\nCafé | 6.50 |", "Table[$tableShown⏎Café ¦ 6,50]")
        shows(45, "$table\n\n| Café | 6.50 |", "Table[$tableShown]", "P[| Café | 6.50 |]")
        hints(45, "$table\n\n| Café | 6.50 |", "Hint[ligne de tableau séparée du tableau par une ligne vide]")
        shows(46, "$table\n| Ne pas oublier les sacs", "Table[$tableShown⏎Ne pas oublier les sacs ¦ ]")
        shows(47, "$table\n> Ne pas oublier", "Table[$tableShown]", "Q[Ne pas oublier]")
        shows(48, "| A |\n|—-|\n| 1 |", "Table[A⏎1]")
        listOf("Table: courses", "Table : courses").forEach { shows(49, "$it\n| A |\n|---|\n| 1 |", "Table(courses 'courses')[A⏎1]") }
        shows(49, "TABLE: Courses (€)\n| A |\n|---|\n| 1 |", "Table(courses 'Courses (€)')[A⏎1]")
        shows(50, "Table: courses\n\n| A |\n|---|", "P[Table: courses]", "Table[A]")
        // On the Table: line, where the spec gives no words either
        hints(50, "Table: courses\n\n| A |\n|---|", "Hint[ligne Table: séparée du tableau par une ligne vide]", cursor = 0)
        shows(51, "| A | B |\n|---|---|\n| 1 |\n| 1 | 2 | 3 |", "Table[A ¦ B⏎1 ¦ ⏎1 ¦ 2]")
        shows(52, "| A |\n|---|\n| a \\| b |\n| \\=x |", "Table[A⏎a | b⏎=x]")

        // ---- QUOTES AND CALLOUTS ----
        shows(53, "> a\n> b", "Q[a⏎b]")
        shows(53, "> a\n| b", "Q[a]", "P[| b]")
        shows(54, "| citation", "P[| citation]")
        shows(54, "| a | b |", "P[| a | b |]")
        shows(55, "> [!tip]\n> Prendre les sacs.", "Callout(tip)[Prendre les sacs.]")
        shows(55, "> [!TIP]\n> Prendre les sacs.", "Callout(tip)[Prendre les sacs.]")
        shows(56, "> [!foo]\n> x", "Callout(note)[x]")
        shows(57, "> [!note]- Plié", "Callout(note 'Plié')[]")

        // ---- LISTS ----
        shows(58, "- a\n  - b", "List[0:- a | 1:- b]")
        shows(59, "+ de 50 personnes : salle B", "P[+ de 50 personnes : salle B]")
        shows(60, "2026. Une année", "P[2026. Une année]")
        shows(60, "-5 € de réduc", "P[-5 € de réduc]")
        shows(61, "1) Acheter", "List[0:1) Acheter]")
        shows(61, "* Pain", "List[0:- Pain]")
        shows(62, "- [ ] pain", "List[0:- [ ] pain]")
        shows(62, "- [x] fait", "List[0:- [x] fait]")
        shows(62, "- [X] fait", "List[0:- [x] fait]")
        shows(63, "- [\u00A0] pain", "List[0:- [ ] pain]")
        shows(63, "-\u00A0pain", "List[0:- pain]")
        shows(
            64, (0..8).joinToString("\n") { "  ".repeat(it) + "- ${it + 1}" },
            "List[" + (0..8).joinToString(" | ") { "${minOf(it, 7)}:- ${it + 1}" } + "]"
        )
        shows(65, "Texte\n- a", "P[Texte]", "List[0:- a]")
        shows(
            66, "- Installer :\n  ```bash\n  npm install\n  ```\n- Lancer",
            "List[0:- Installer :⏎```bash⏎npm install⏎``` | 0:- Lancer]"
        )

        // ---- ATTACHMENTS ----
        // a.jpg, b.jpg, x.M4A and x.pdf are on the device, absent.jpg is not
        shows(67, "![a](a.jpg)\n![b](b.jpg)", "Attachment(Gallery)[a.jpg · b.jpg]")
        shows(67, "![a](a.jpg) ![b](b.jpg)", "Attachment(Gallery)[a.jpg · b.jpg]")
        shows(68, "![son](x.M4A)", "Attachment(Audio)['son' x.M4A]")
        shows(68, "![t](x.pdf)", "Attachment(Pdf)['t' x.pdf]")
        shows(69, "![a](a.jpg){width=50%}", "Attachment(Gallery)[a.jpg⚠]")
        shows(70, "![a](absent.jpg)", "Attachment(Missing)['a' absent.jpg]")

        // ---- INLINE ----
        shows(71, "**gras** *ital* ***les deux*** ~~barré~~", "P[B[gras] I[ital] B[I[les deux]] S[barré]]")
        listOf("2*3*4", "a**2 + b**2", "*args", "**kwargs").forEach { shows(72, it, "P[$it]") }
        listOf("nom_de_variable", "__init__", "_x_").forEach { shows(73, it, "P[$it]") }
        shows(74, "*a **b*** c", "P[I[a B[b]] c]")
        shows(74, "****x****", "P[****x****]")
        shows(75, "**gras *ital** fin*", "P[B[gras *ital] fin*]")
        shows(76, "Fraises (*) et cerises (*) : bio", "P[Fraises (*) et cerises (*) : bio]")
        shows(77, ":red[avant midi]", "P[red[avant midi]]")
        shows(77, ":red[**gras** :blue[bleu]]", "P[red[B[gras] blue[bleu]]]")
        listOf("Note:red[x]", "10:30", ":smile:", "a::b[1]", ":-)").forEach { shows(78, it, "P[$it]") }
        listOf("<red::urgent>", "Map<K::V>", "a < b").forEach { shows(79, it, "P[$it]") }
        // The dots and the hint a tap shows are drawn by NoteeInlineText: CompositionItemsDrawTest
        shows(80, ":foo[texte]", "P[dotted[texte]]")
        shows(81, ":red[a \${b]} c]", "P[red[a chip[#SYNTAX ⋯] c]]")
        shows(82, "[le site](https://example.com/h)", "P[L(https://example.com/h)[le site]]")
        shows(82, "[voir](a b)", "P[[voir](a b)]")
        shows(83, "[x](https://ex.com/a_(b))", "P[L(https://ex.com/a_(b))[x]]")
        shows(
            84, "(voir https://example.com/horaires)",
            "P[(voir L(https://example.com/horaires)[https://example.com/horaires])]"
        )
        listOf("«" to "»", "“" to "”", "'" to "'").forEach { (open, close) ->
            shows(85, "${open}https://example.com$close", "P[${open}L(https://example.com)[https://example.com]$close]")
        }
        shows(86, "https://ex.com/a?b=1.", "P[L(https://ex.com/a?b=1)[https://ex.com/a?b=1].]")
        shows(
            87, "Voir https://ex.com/a_b*c*d_e et https://ex.com/x_(y)",
            "P[Voir L(https://ex.com/a_b*c*d_e)[https://ex.com/a_b*c*d_e] et L(https://ex.com/x_(y))[https://ex.com/x_(y)]]"
        )
        shows(88, "jean_paul@example.com ou prenom.nom@ex.fr", "P[jean_paul@example.com ou prenom.nom@ex.fr]")
        shows(89, "a -> b", "P[a → b]")
        listOf("a->b", "-->", "<-", "=>").forEach { shows(89, it, "P[$it]") }
        shows(90, "`code`", "P[C[code]]")
        shows(90, "`a``", "P[`a``]")
        shows(91, "\\\$budget", "P[\$budget]")
        shows(91, "\\:red[x]", "P[:red[x]]")
        shows(91, "\\*x\\*", "P[*x*]")
        shows(92, "5\$, \$5, 5 \$, US\$ 10 et 12,50 €", "P[5\$, \$5, 5 \$, US\$ 10 et 12,50 €]")
        shows(93, "::var{reste=12}\nil reste \$reste.", "Field[edit 'reste' reste=12]", "P[il reste 12.]")
        shows(94, "::var{budget=80}\n\$Budget", "Field[edit 'budget' budget=80]", "P[80]")
        shows(95, "\$inconnu", "P[chip[#NOM? inconnu ?]]")
        listOf("{a, b}", "Un { seul, puis } seul").forEach { shows(96, it, "P[$it]") }
        shows(97, "Super :-) et ;) et :) et :D et <3 et :smile:", "P[Super :-) et ;) et :) et :D et <3 et :smile:]")
        listOf(
            "#courses #samedi et C# et F#",
            "Le 03/11/2026 à 10:30, soit 2026-11-03T10:30",
            "50% de 3*4 et a/b et x | y",
        ).forEach { shows(98, it, "P[$it]") }
        shows(
            99, "#tag en début de ligne\n10:30 rendez-vous\n1.5 kg de farine\n2026. Une année\n-5 € de réduc",
            "P[#tag en début de ligne⏎10:30 rendez-vous⏎1.5 kg de farine⏎2026. Une année⏎-5 € de réduc]"
        )

        // ---- FIELDS ----
        shows(100, "::var[Lieu]{lieu=l'école}", "Field[edit 'Lieu' lieu=l'école]")
        shows(101, "::var[Lien]{url=https://ex.com/?id=3}", "Field[edit 'Lien' url=https://ex.com/?id=3]")
        listOf("”Jean Paul”", "“Jean Paul“", "\"Jean Paul”", "«Jean Paul»").forEach {
            shows(102, "::var[Nom]{nom=$it}", "Field[edit 'Nom' nom=Jean Paul]")
        }
        shows(103, "::var[Nom]{nom=Jean Paul}", "Field[edit 'Nom' nom=Jean ⚠Paul ignoré : écrire \"Jean Paul\"]")
        shows(104, "::var[Nom]{nom=}", "Field[edit 'Nom' nom=]")
        shows(104, "::var[Nom]{nom= prenom=Jean}", "Field[edit 'Nom' nom=]")
        typed(105, "::var[Code postal]{cp=06000}", "str")
        typed(105, "::var[Tél]{tel=0612345678}", "str")
        typed(105, "::var[R]{r=0}", "num")
        typed(105, "::var[P]{p=0,5}", "num")
        typed(106, "::var[Budget (€)]{budget=12,50}", "num")
        shows(106, "::var[Budget (€)]{budget=12,50}", "Field[edit 'Budget (€)' budget=12,50]")
        typed(107, "::var[Fait]{fait=True}", "bool")
        typed(108, "::var[Code]{c=\"80\"}", "str")
        listOf("rdv=2026-11-03", "h=10:30", "tva=20%").forEach { typed(109, "::var[RDV]{$it}", "str") }
        shows(110, "::var[Dossier]{d=D:\\}", "Field[edit 'Dossier' d=D:\\]")
        shows(110, "::var[Dossier]{d=C:\\Users\\Moi}", "Field[edit 'Dossier' d=C:\\Users\\Moi]")
        shows(111, "::var[Dossier]{d=\"D:\\\"}", "Card[::var[Dossier]{d=\"D:\\\"}|guillemet jamais fermé]")
        choice(112, "::var[Taille]{t=\"1 L\" options=\"0,5 L\",\"1 L\",\"1,5 L\"}", listOf("0,5 L", "1 L", "1,5 L"))
        choice(113, "::var[Magasin]{m=marché options=marché,l'épicerie}", listOf("marché", "l'épicerie"))
        shows(114, "::var[Nom]{nom=\"Jean\"Paul}", "Card[::var[Nom]{nom=\"Jean\"Paul}|guillemets au milieu de la valeur de nom]")
        shows(115, "::var[Prix]{p=1 200}", "Card[::var[Prix]{p=1 200}|⋯]")
        shows(115, "::var[Prix]{tel=06 12 34 56 78}", "Card[::var[Prix]{tel=06 12 34 56 78}|⋯]")
        shows(
            116, "::var{budget=80}\n::var-edit[Reste]{reste=\${budget - 5}}",
            "Field[edit 'budget' budget=80]", "Field[ro 'Reste' reste=75 ⚠-edit ignoré : une valeur calculée ne s'écrit pas]"
        )
        // Section 6 puts the warning in the pane
        shows(117, "::var{options=a,b m=a}", "Field[edit 'options' options=a,b ⚠options est un réglage : écrire le champ en premier]")
        shows(118, "::var[Budget]{\u00A0budget=80}", "Field[edit 'Budget' budget=80]")
        shows(119, "::var[M]{m=x options=a,b}", "Field[edit 'M' m=x ⚠x : pas dans la liste]")
        choice(119, "::var[M]{m=x options=a,b}", listOf("a", "b"))

        // ---- WRITING INTO THE NOTE ----
        writesField(120, "::var[Budget]{budget=80}", "95", "::var[Budget]{budget=95}", cursor = 3)
        writesField(121, "::var[Budget]{budget=12,50}", "13.5", "::var[Budget]{budget=13,5}")
        writesField(121, "::var[Budget]{budget=12.50}", "13,5", "::var[Budget]{budget=13.5}")
        writesField(122, "::var[Budget]{budget=80}", "", written = null)
        outlines(122, "::var[Budget]{budget=80}", "")
        writesField(123, "::var-edit-int[N]{n=4}", "4,5", written = null)
        writesField(124, "::var[Nom]{nom=Paul}", "80", "::var[Nom]{nom=\"80\"}")
        writesField(124, "::var[Code postal]{cp=06000}", "63000", "::var[Code postal]{cp=\"63000\"}")
        writesField(125, "::var[Nom]{nom=“Jean Paul”}", "Marie", "::var[Nom]{nom=“Marie”}")
        writesField(125, "::var[Nom]{nom=Paul}", "Jean Paul", "::var[Nom]{nom=\"Jean Paul\"}")
        writesField(126, "::var[Nom]{nom=«Jean»}", "a»}b", "::var[Nom]{nom=«a\\»}b»}")
        writesField(126, "::var[Dossier]{d=x}", "D:\\", "::var[Dossier]{d=\"D:\\\\\"}")
        writesField(127, "::var[Adresse]{a=\"x\"}", "12 rue X\n63000 Clermont", "::var[Adresse]{a=\"12 rue X 63000 Clermont\"}")
        writesField(128, "::var[R]{r=\${a}}", "5", written = null)
        // The 15 values of NoteDataLossTest.kt:26 when the spec was written, then the 10 of the test
        val values = listOf("\"", "\"\"", ";", "}", "{", "}{", "%", "%%", "%22", "%25", "%2522", "%7D", "%257D", "\\", "\\\"") +
            listOf("\$abc", "\${x}", "a } b", "a”}b", "a»}b", "D:\\", "l'école", "a=b", "n= m=1", "`")
        val starts = listOf("::var[T]{t=x}", "::var[T]{t=\"x\"}", "::var[T]{t=“x”}", "::var[T]{t=«x»}", "::var-str[T]{t=x}")
        starts.forEach { start -> values.forEach { readsBack(129, start, it) } }
        ticksBox(130, "- [ ] pain", "- [x] pain")
        ticksBox(130, "- [X] fait", "- [ ] fait")
        writesField(
            131, "# Courses\r\n::var[Budget]{budget=80}\r\n- [ ] pain\r\n", "95",
            "# Courses\r\n::var[Budget]{budget=95}\r\n- [ ] pain\r\n"
        )
        ticksBox(132, "::foo[Truc]{a=1}\n\n:::bar\n- [ ] pain\n:::", "::foo[Truc]{a=1}\n\n:::bar\n- [x] pain\n:::")
        writesField(133, "\uFEFF::var[Budget]{budget=80}", "95", "\uFEFF::var[Budget]{budget=95}")

        // ---- TABLES, FORMULAS AND DISPLAY ----
        // The reference table of section 10, as the pane shows it
        val courses = "::var[Budget (€)]{budget=80}\nTable: courses\n| Article | Qté | Prix (€) | Total (€) |\n|---|---:|---:|---:|\n" +
            "| Pâtes | 2 | 1.20 | =qté * prix |\n| Café | 1 | 6.50 | =qté * prix |\n| Fruits | 3 | 2.10 | =qté * prix |\n\n" +
            "::var-hide{reste=\${budget - sum(courses.total)}}"
        val coursesShown = arrayOf(
            "Field[edit 'Budget (€)' budget=80]",
            "Table(courses 'courses')[Article ¦ Qté: ¦ Prix (€): ¦ Total (€):⏎Pâtes ¦ 2 ¦ 1,20 ¦ 2,40⏎Café ¦ 1 ¦ 6,50 ¦ 6,50⏎Fruits ¦ 3 ¦ 2,10 ¦ 6,30]"
        )
        shows(134, "$courses\n\n\${sum(courses.total)} \$reste \${reste / 3}", *coursesShown, "P[15,20 64,80 21,60]")
        val qtyAndPrice = "Table: t\n| Qté | Prix | Total |\n|---|---|---|"
        shows(135, "$qtyAndPrice\n| 2 | 1,20 | =qté * prix |", "Table(t 't')[Qté ¦ Prix ¦ Total⏎2 ¦ 1,20 ¦ 2,40]")
        shows(
            136, "$qtyAndPrice\n| 2 | 1.20 € | =qté * prix |",
            "Table(t 't')[Qté ¦ Prix ¦ Total⏎2 ¦ 1.20 € ¦ chip[#TYPE 1.20 € n'est pas un nombre : mettre € dans l'en-tête]]"
        )
        shows(137, "$qtyAndPrice\n| 2 | | =qté * prix |\n| 1 | 3 | =qté * prix |\n\n\${sum(t.total)}", "Table(t 't')[Qté ¦ Prix ¦ Total⏎2 ¦  ¦ ⏎1 ¦ 3 ¦ 3]", "P[3]")
        val years = "Table: b\n| Poste | 2025 | 2026 | Écart |\n|---|---|---|---|\n| Loyer | 10 | 12 | =_2026 - _2025 |\n| Eau | 1 | 2 | =2026 - 2025 |"
        shows(138, "$years\n\n\${b.poste} \${b._2025} \${b.écart}", "Table(b 'b')[Poste ¦ 2025 ¦ 2026 ¦ Écart⏎Loyer ¦ 10 ¦ 12 ¦ 2⏎Eau ¦ 1 ¦ 2 ¦ 1]", "P[[Loyer; Eau] [10; 1] [2; 1]]")
        hints(138, years, "Hint[2026 est un nombre ; la colonne s'écrit _2026]")
        shows(139, "Table: p\n| Prix (HT) | Prix (TTC) |\n|---|---|\n| 10 | =prix_ht * 1.2 |", "Table(p 'p')[Prix (HT) ¦ Prix (TTC)⏎10 ¦ 12]")
        shows(139, "Table: q\n| Prix | Prix |\n|---|---|\n| 1 | 2 |", "Table(q 'q' ⚠Prix ne donne pas de nom à la colonne)[Prix ¦ Prix⏎1 ¦ 2]")
        shows(
            140, "| Or | Not | % | € |\n|---|---|---|---|\n| 1 | 2 | 3 | 4 |",
            "Table(" + listOf("Or", "Not", "%", "€").joinToString(" ") { "⚠$it ne donne pas de nom à la colonne" } + ")[Or ¦ Not ¦ % ¦ €⏎1 ¦ 2 ¦ 3 ¦ 4]"
        )
        val shares = "Table: t\n| Article | Prix |\n|---|---|\n| a | 2 |\n| b | 6 |\n| **Total** | =sum(t.prix) |"
        shows(141, "$shares\n\n\${t.prix}", "Table(t 't')[Article ¦ Prix⏎a ¦ 2⏎b ¦ 6⏎B[Total] ¦ 8]", "P[[2; 6]]")
        shows(
            142, "Table: t\n| Article | Prix | Part |\n|---|---|---|\n| a | 2 | =prix / sum(t.prix) |\n| b | 6 | =prix / sum(t.prix) |\n| **Total** | =sum(t.prix) | |",
            "Table(t 't')[Article ¦ Prix ¦ Part⏎a ¦ 2 ¦ 0,25⏎b ¦ 6 ¦ 0,75⏎B[Total] ¦ 8 ¦ ]"
        )
        // Its graph line holds from M1, its formulas from M4
        shows(
            143, "```graph-line T\nx: [8,12,16]\ny: [10, 14, 12]\n```",
            "Graph(line 'T')[chip«#SYNTAX 8,12 : virgule décimale ? écrire 8.12, ou 8, 12 pour deux nombres»]"
        )
        shows(
            143, "::var-hide{total=10}\n\${round(total * 1,2)} \${max([1,5, 2])}",
            "P[chip[#SYNTAX 1,2 : virgule décimale ? écrire 1.2, ou 1, 2 pour deux nombres] chip[#SYNTAX 1,5 : virgule décimale ? écrire 1.5, ou 1, 5 pour deux nombres]]"
        )
        shows(144, "::var-hide{nb=0}\n::var-hide{total=10}\n\${if(nb == 0, 0, total / nb)} \${nb != 0 and total / nb > 1}", "P[0 non]")
        shows(145, "::var{budget=80}\n\${\$budget * 2}", "Field[edit 'budget' budget=80]", "P[160]")
        shows(
            145, "$courses\n\n```graph-bar T\nx: courses.article\ny: \$courses.total\n```",
            *coursesShown, "Graph(bar 'T')[c1'total'(0,2.4)(1,6.5)(2,6.3⋯) x«Pâtes|Café|Fruits»]"
        )
        shows(146, "\${-2^2} \${2^3^2} \${1/0}", "P[-4 512 chip[#DIV/0]]")
        shows(147, "::var{a=\${b + 1}}\n::var{b=\${a + 1}}", "Field[ro 'a' a=#CYCLE]", "Field[ro 'b' b=#CYCLE]")
        listOf("(".repeat(3000) + "1" + ")".repeat(3000), "not ".repeat(3000) + "true", "[".repeat(3000), "2^".repeat(3000) + "2").forEach {
            shows(148, "\${$it}", "P[chip[#SYNTAX trop imbriqué]]")
        }
        val chain = (listOf("::var-hide{f0=1}") + (1 until 10_000).map { "::var-hide{f$it=\${f${it - 1} + 1}}" }).joinToString("\n")
        shows(149, "$chain\n\n\${f9999}", "P[10000]")
        shows(150, "::var-hide{fait=true}\n\${if(fait, \"}\", \"\")} et \${if(fait, «}», “x”)}", "P[} et }]")
        shows(151, "::var-hide{fait=false}\n\${if(fait, ”oui”, ”non”)}", "P[non]")
        shows(152, "$courses\n\n\${SUM(courses.total)} \${TRUE}", *coursesShown, "P[15,20 oui]")
        shows(155, "\${0.055} \${11.4} \${45.7797} \${1/3} \${0.1+0.2} \${1200} \${2.1*3}", "P[0,055 11,40 45,7797 0,33 0,30 1200 6,30]")
        shows(156, "\${round(2/3, 3)}", "P[0,667]")
        shows(
            157, "::var{budget=80}\n::var{budget=90}",
            "Field[edit 'budget' budget=80]", "Field[edit 'budget' budget=90 ⚠budget est déjà défini plus haut : celui-ci ne nomme rien]"
        )
        shows(158, "\${unknownfn(1)}", "P[chip[#NOM? unknownfn ?]]")

        // ---- API ----
        // No request leaves for a card: the fake api of the test sees none
        val badHost = "```api gh\nGET https://api.github.com\${chemin}\n```"
        shows(159, badHost, "Card[```api gh⏎GET https://api.github.com\${chemin}⏎```|GET https://<site>/… attendu]")
        asksNothing(159, badHost)
        shows(160, "```api gh\nGET https://api.github.com@evil.example/user\n```", "Card[⋯|GET https://<site>/… attendu]")
        shows(161, "```api ex\nGET https://api.example.com:8443/v1\n```", "Api[ex api.example.com …]")
        shows(162, "```api ex\nGET http://example.com/\n```", "Card[⋯|https seulement]")
        asks(163, "```api ex\nGET https://api.example.com/v1/items?\$top=10&\$filter=x\n```", "https://api.example.com/v1/items?\$top=10&\$filter=x")
        asks(164, "::var{champ=\"{{github}}\"}\n```api gh\nGET https://api.github.com/search?q=\${champ}\n```", "https://api.github.com/search?q=%7B%7Bgithub%7D%7D")
        // The line break comes from the answer of another api
        val twoApis = "```api a\nGET https://a.example.com/\n```\n```api b\nGET https://b.example.com/\nX-Ville: \${a.v}\n```"
        answered(
            165, twoApis, mapOf("a.example.com" to "{\"v\":\"Paris\\nX-Autre: 1\"}"),
            "Api[a a.example.com ok]", "Card[⋯|X-Ville : une valeur remplie y met un retour à la ligne]"
        )
        withAKey(166, "github", NoteeKey("api.github.com", "ghp_test")) {
            shows(166, "```api ex\nGET https://api.example.com/\nAuthorization: Bearer {{github}}\n```", "Card[⋯|clé github liée à api.github.com]")
        }
        shows(167, "```api gh\nGET https://api.github.com/user\nAuthorization: Bearer {{github}}\n```", "Card[⋯|clé github à saisir sur cet appareil]")
        shows(168, "```api Météo Clermont\nGET https://a.com/\n```", "Card[⋯|nom attendu]")
        val dollar = "::var{ville=Clermont}\n```api m\nGET https://a.com/?ville=\$ville\n```"
        asks(169, dollar, "https://a.com/?ville=\$ville")
        hints(169, dollar, "Hint[écrire \${ville}]", cursor = dollar.indexOf("GET"))
        answered(170, "```api m\nGET https://deep.example.com/\n```", mapOf("deep.example.com" to "[".repeat(100) + "]".repeat(100)), "Api[m deep.example.com réponse trop imbriquée]")
        shows(171, "```api meteo\nGET https://api.open-meteo.com/v1/forecast\n```\n\n\$meteo.current.temperature_2m", "Api[meteo api.open-meteo.com …]", "P[…]")
        // After 171, which wants meteo not asked yet
        answered(
            153, "```api meteo\nGET https://api.open-meteo.com/v1/forecast\n```\n```api x\nGET https://x.example.com/\n```\n\n\${meteo.rain[\"1h\"]} \${x[\"current-weather\"]}",
            mapOf("api.open-meteo.com" to "{\"rain\":{\"1h\":0.4}}", "x.example.com" to "{\"current-weather\":\"soleil\"}"),
            "Api[meteo api.open-meteo.com ok]", "Api[x x.example.com ok]", "P[0,40 soleil]"
        )
        answered(
            154, "```api repos\nGET https://api.github.com/user/repos\n```\n\n\${repos.stargazers_count}",
            mapOf("api.github.com" to "[{\"stargazers_count\":3},{\"stargazers_count\":5}]"), "Api[repos api.github.com ok]", "P[[3; 5]]"
        )

        // ---- TIME ----
        times(172, "a note of 5000 lines is read in under 50 ms") {
            val reference = RepoPaths.file("docs/notee1/final-reference-note.md").readLines()
            val note = List(5_000) { reference[it % reference.size] }.joinToString("\n")
            val time = bestTimeOf { readAsThePaneDoes(note) }
            println("Test 172: 5000 lines read in $time")
            assertTrue(time < 50.milliseconds, "read in $time")
        }
        // The patterns of final.out and draft_timing.out, which are no longer kept, as 4.5 names
        // them: never-closed fences and :::, pairs, mismatches, stray closers, nesting. The one of ${,
        // which is inline, is in test 174
        times(173, "4 times as many lines take less than 4.5 times as long") {
            val patterns = listOf("```kotlin\nx\n", "```\nx\n```\n", "````\nx\n```\n", "````\n```kotlin\nx\n```\n````\n") +
                listOf(":::a\nx\n", ":::a\nx\n:::\n", "::::a\nx\n:::\n", ":::\n", ":::a\n", "::::a\n:::b\nx\n:::\n::::\n")
            assertScales(173, patterns, count = 1_000, times = 4, under = 4.5) { parseNoteeBlocks(it) }
        }
        times(174, "a line twice as long takes less than 2.5 times as long") {
            val patterns = listOf("[a](", ":a[", "**", "{“", "[", "*a ", "`a", "\${a", "\$a.")
            assertScales(174, patterns, count = 20_000, times = 2, under = 2.5) { parseNoteeInline(it) }
        }

        // ---- PRE-V1 FORMS, NOT READ ----
        val preV1 = listOf(
            175 to "@var-edit-str{\"Budget\";budget=\"80\"}",
            175 to "@var{\"Budget\"; budget = 80}",
            175 to "@var-ro{\"Reste\"; reste = budget - 5}",
            177 to "@media-img{\"plage.jpg\"}",
            177 to "@media{\"x\"}",
            177 to "@media-xyz{\"a\"}",
            178 to "@graph-xy{\"Temps\"; \"Paris\" = \"h\"=[1, 2] & \"°C\"=[10, 12]}",
            178 to "@graph-xy{\"Temps\";\n\"Paris\" = \"h\"=[1, 2] & \"°C\"=[10, 12]}",
            178 to "@graph{\"Temps\"}",
            179 to "à finir <red::avant midi> vite",
            180 to "| Ne jamais faire les courses le ventre vide.",
            180 to "texte\n| suite",
        )
        preV1.forEach { (case, note) -> shows(case, note, "P[${note.shown()}]") }
        shows(176, "@var-edit-str{\"Age\";age=\"42\"\n# Après", "P[@var-edit-str{\"Age\";age=\"42\"]", "H1[Après]")
        shows(181, "::var[Nom]{nom=\"a%22b%7D\"}", "Field[edit 'Nom' nom=a%22b%7D]")
        val preV1Note = (preV1.map { it.second } + listOf(
            "@var-edit-str{\"Age\";age=\"42\"\n# Après", "::var[Nom]{nom=\"a%22b%7D\"}", "- [ ] pain"
        )).joinToString("\n\n")
        ticksBox(182, preV1Note, preV1Note.replace("- [ ] pain", "- [x] pain"))

        // ---- GRAPHS IN M1 ----
        shows(
            183, "```graph-line Températures\nx: [8, 12, 16]\ny: [10, 14, 12]\n```",
            "Graph(line 'Températures')[c1(8,10)(12,14)(16,12)]"
        )
        shows(
            184, "```graph Temps\nx: [1, 2, 3]\ny: [10, 12, 11]\ny: [8, 9, -1.5]\n```",
            "Graph(line 'Temps')[c1(1,10)(2,12)(3,11) c2(1,8)(2,9)(3,-1.5)]"
        )
        shows(
            185, "```graph-line Semaine\nx: [\"lun\", “mar”, «mer»]\ny: [3, 5, 4]\n```",
            "Graph(line 'Semaine')[c1(0,3)(1,5)(2,4) x«lun|mar|mer»]"
        )
        // From M4, the column of the reference table; alone, the chip of its name
        shows(186, "$courses\n\n```graph-line T\nx: [1, 2, 3]\ny: courses.total\n```", *coursesShown, "Graph(line 'T')[c1'total'(1,2.4)(2,6.5)(3,6.3⋯)]")
        shows(186, "```graph-line T\nx: [1, 2]\ny: courses.total\n```", "Graph(line 'T')[chip«#NOM? courses ?»]")
        shows(187, "```graph-line T\nx: [1, 2]\ny: [10, 14\n```", "Graph(line 'T')[chip«#SYNTAX [ jamais fermé»]")
        shows(187, "```graph-line T\nx: [1, 2]\ny: [10, \"a\"]\n```", "Graph(line 'T')[chip«#TYPE a n'est pas un nombre»]")
        shows(188, "```graph-line Vide\n```", "Graph(line 'Vide')[chip«aucune ligne x:» chip«aucune ligne y:»]")
        shows(
            189, "```graph-bar Dépenses\nx: [\"Pâtes\", \"Café\"]\ny: [2.4, 6.5]\n```",
            "Graph(bar 'Dépenses')[c1(0,2.4)(1,6.5) x«Pâtes|Café»]"
        )
        // From M5, bars and a pie
        shows(190, "```graph-pie Parts\ny: [1, 2]\n```", "Graph(pie 'Parts')[c1[1,2]]")

        // ---- LINKED NOTES (M9) ----
        val linkB = "::note[B]{b=$B_UUID}\n\n"
        shows(191, "::note[Budget annuel]{annuel=$BUDGET_UUID}", "Link[↗ Budget 2027]")
        checks += Check(191, "a tap on the chip opens the note") {
            val chip = paneOf("::note[Budget annuel]{annuel=$BUDGET_UUID}").filterIsInstance<CompositionItem.NoteLink>().single()
            val a = app.openNoteId
            app.ui { chip.uiState.onOpen!!() }
            app.waitUntil("Budget 2027 is open") { app.liveNotes().singleOrNull { it.id == app.openNoteId }?.title == "Budget 2027" }
            val back = app.liveNotes().single { it.id == a }
            val folder = app.liveFolders().single { it.id == back.folderId }
            app.ui { app.clickNote(folder, back) }
            app.waitUntil("A is open again") { app.openNoteId == a }
        }
        checks += Check(192, "the note's own uuid") {
            val own = app.liveNotes().single { it.id == app.openNoteId }.uuid
            assertPaneShows("::note[A]{a=$own}", listOf("Card[::note[A]{a=$own}|une note ne se lie pas à elle-même]"))
        }
        shows(193, "::note[B]{b=12}", "Card[::note[B]{b=12}|identifiant de note illisible : 12]")
        shows(193, "::note[B]", "Card[::note[B]|lien vers une note attendu : {nom=…}]")
        shows(194, "::note[B]{b=${BUDGET_UUID.uppercase()}}", "Link[↗ Budget 2027]")
        shows(195, linkB + "\$b.epargne €", "Link[↗ B]", "P[1200 €]")
        shows(196, linkB + "\$b.part", "Link[↗ B]", "P[100]")
        shows(197, linkB + "\${sum(b.sorties.prix)}\n\n\$b.sorties.prix[1]", "Link[↗ B]", "P[21,50]", "P[12]")
        shows(198, linkB + "\$b\n\n\$b.epargn", "Link[↗ B]", "P[chip[#TYPE b est une note : écrire \$b.nom]]", "P[chip[#NOM? b.epargn ?]]")
        shows(199, linkB + "\$b.meteo.current", "Link[↗ B]", "P[chip[#NOM? les api d'une autre note ne se lisent pas]]")
        asksNothing(199, linkB + "\$b.meteo.current")
        shows(200, linkB + "\$b.x", "Link[↗ B]", "P[chip[#NOM? b lit une autre note : non suivi]]")
        shows(201, "::note[B]{b=$ABSENT_UUID}\n\n\$b.epargne", "Link[↗ B · $ABSENT]", "P[chip[#NOM? b absente]]")
        shows(202, "::note[B]{b=$TRASHED_UUID}\n\n\$b.epargne", "Link[↗ B · $TRASHED]", "P[1200]")
        shows(203, "::var[B]{b=1}\n::note[B]{b=$B_UUID}", "Field[edit 'B' b=1]", "Link[↗ B ⚠b est déjà défini plus haut : celui-ci ne nomme rien]")
        val seventeen = (1..17).joinToString("\n") { "::note[B]{n$it=$B_UUID}" }
        shows(204, seventeen, *(List(16) { "Link[↗ B]" } + "Card[::note[B]{n17=$B_UUID}|16 notes liées au plus]").toTypedArray())
        checks += Check(205, "B changes while A is open") {
            val note = "::note[B]{b=$CHANGED_UUID}\n\n\$b.epargne €"
            assertPaneShows(note, listOf("Link[↗ B]", "P[1200 €]"))
            val b = app.noteDao.getNotesByUuidsFlow(listOf(CHANGED_UUID)).first().single()
            app.noteDao.updateContentNote(b.id, "::var[Épargne]{epargne=1300}", Clock.System.now().toEpochMilliseconds())
            app.waitUntil("A shows 1300 €") { app.renderedItems.shownAll() == listOf("Link[↗ B]", "P[1300 €]") }
            assertEquals(note, app.editorText, "A is not edited")
        }
        checks += Check(206, "the picker links Budget annuel") {
            val note = "::var[X]{budget_annuel=1}\n\nfin"
            paneOf(note)
            app.select(TextRange(note.length))
            val choice = NoteLinkChoice(noteId = 0, uuid = BUDGET_ANNUEL_UUID, title = "Budget annuel", folder = "Liées")
            app.ui { app.editorViewModel.linkNote(app.bufferId, choice) }
            assertWritten(note, "$note\n\n::note[Budget annuel]{budget_annuel_2=$BUDGET_ANNUEL_UUID}\n\n")
            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
            assertWritten(note, note)
            // or is a reserved word: a link named so would be read by no formula
            app.ui { app.editorViewModel.linkNote(app.bufferId, choice.copy(title = "Or")) }
            assertWritten(note, "$note\n\n::note[Or]{or_2=$BUDGET_ANNUEL_UUID}\n\n")
            app.ui { app.noteRepository.noteEditorSession.undo(app.bufferId) }
            assertWritten(note, note)
        }
        ticksBox(207, "::note[B]{b=$B_UUID}\n\n- [ ] pain", "::note[B]{b=$B_UUID}\n\n- [x] pain")
        shows(208, linkB + "```graph-line T\nx: [1, 2]\ny: [b.epargne, b.part]\n```", "Link[↗ B]", "Graph(line 'T')[c1(1,1200)(2,100)]")
        // ---- PICTURES: SIZE, ALIGNMENT, CROP AND ROTATION ----
        // What the pane reads; PicturePaneTest checks how it draws it, on a phone's width too
        shows(209, "![p](p.jpg){w=50%}", "Attachment(Gallery w=50%)[p.jpg]")
        shows(210, "![p](p.jpg){w=50% align=center}", "Attachment(Gallery w=50% align=center)[p.jpg]")
        shows(210, "![p](p.jpg){w=50% align=right}", "Attachment(Gallery w=50% align=right)[p.jpg]")
        shows(210, "![p](p.jpg){W=50% Align=Center}", "Attachment(Gallery w=50% align=center)[p.jpg]")
        shows(211, "![p](p.jpg){w=50% crop=50,0,50,100}", "Attachment(Gallery w=50%)[p.jpg crop=50,0,50,100]")
        shows(212, "![p](p.jpg){w=25% rot=90}", "Attachment(Gallery w=25%)[p.jpg rot=90]")
        shows(212, "![p](p.jpg){w=50% rot=180}", "Attachment(Gallery w=50%)[p.jpg rot=180]")
        shows(212, "![p](p.jpg){w=25% rot=270}", "Attachment(Gallery w=25%)[p.jpg rot=270]")
        shows(213, "![p](p.jpg){w=50% align=center crop=0,0,100,50 rot=90}", "Attachment(Gallery w=50% align=center)[p.jpg crop=0,0,100,50 rot=90]")
        listOf("w=3%", "w=120%", "w=abc", "w", "align=middle", "crop=10,5,80", "crop=50,0,60,100", "rot=45", "rot=360").forEach {
            shows(214, "![p](p.jpg){$it}", "Attachment(Gallery)[p.jpg⚠]")
        }
        listOf("w=50% zoom=2", "w=50% w=80%", "w=50% #grand").forEach { shows(215, "![p](p.jpg){$it}", "Attachment(Gallery w=50%)[p.jpg⚠]") }
        shows(
            216, "![a](p.jpg){w=50% align=right rot=180}\n![b](p.jpg){crop=0,0,50,50 w=10%}",
            "Attachment(Gallery w=50% align=right)[p.jpg rot=180 · p.jpg crop=0,0,50,50]"
        )
        shows(217, "![son](s.mp3){w=50%}", "Attachment(Audio)['son' s.mp3⚠]")
        shows(217, "![t](t.pdf){rot=90}", "Attachment(Pdf)['t' t.pdf⚠]")
        shows(218, "![a](absent.jpg){w=50%}", "Attachment(Missing)['a' absent.jpg]")
        shows(218, "![b](absent.jpg){w=2%}", "Attachment(Missing)['b' absent.jpg⚠]")
        times(219, "the writers of one key") {
            fun set(text: String, key: String, value: String) = text.withNoteeEdits(listOf(noteePictureKeyEdit(text, 0, key, value)!!))
            val sized = set("![p](p.jpg){ rot=90  #x zoom=2 }", "w", "60%")
            assertEquals("![p](p.jpg){ rot=90  #x zoom=2 w=60% }", sized)
            assertEquals("![p](p.jpg){ rot=180  #x zoom=2 w=60% }", set(sized, "rot", "180"))
            assertEquals("![p](p.jpg){w=60%}", set("![p](p.jpg)", "w", "60%"))
            assertEquals("![p](p.jpg)", "![p](p.jpg){w=60%}".withNoteeEdits(listOf(noteePictureReset("![p](p.jpg){w=60%}", 0)!!)))
        }

        // ---- VIDEOS ----
        // What the pane reads; VideoPaneTest checks how it draws and plays it
        listOf("v.mp4", "v.MOV", "v.m4v", "w.webm", "k.MKV", "x.avi").forEach { name ->
            shows(220, "![v]($name)", "Attachment(Video)['v' $name]")
        }
        shows(221, "![v](v.mp4){w=50% align=center}", "Attachment(Video w=50% align=center)['v' v.mp4]")
        shows(222, "![v](v.mp4){w=50% rot=90}", "Attachment(Video w=50%)['v' v.mp4⚠]")
        shows(222, "![v](v.mp4){crop=0,0,50,50}", "Attachment(Video)['v' v.mp4⚠]")
        listOf("![a](a.jpg)\n![v](v.mp4)\n![b](b.jpg)", "![a](a.jpg) ![v](v.mp4) ![b](b.jpg)").forEach { note ->
            shows(223, note, "Attachment(Gallery)[a.jpg]", "Attachment(Video)['v' v.mp4]", "Attachment(Gallery)[b.jpg]")
        }
        shows(224, "![v](absent.mp4){w=50%}", "Attachment(Missing)['v' absent.mp4]")

        // ---- GRAPH SETTINGS (lot 6h) ----
        graphDrawn(225, "```graph-bar Dépenses {height=200}\nx: [1, 2]\ny: [2, 3]\n```", height = 200)
        graphDrawn(225, "```graph-bar Dépenses {height=50}\nx: [1, 2]\ny: [2, 3]\n```", height = 120)
        graphDrawn(225, "```graph-bar Dépenses {height=grand}\nx: [1, 2]\ny: [2, 3]\n```", height = 300)
        graphDrawn(226, "```graph Temps {colors=violet,Blue}\nx: [1, 2]\ny: [1, 2]\ny: [3, 4]\ny: [5, 6]\n```", colors = listOf("violet", "blue", "gold"))
        graphDrawn(226, "```graph Temps {colors=mauve}\nx: [1, 2]\ny: [1, 2]\n```", colors = listOf("orange"))
        graphDrawn(227, "```graph-pie Parts {colors=green,orange}\ny: [1, 2, 3]\n```", colors = listOf("green", "orange", "gold"))
        val withSettings = "```graph-line T {sort=up height=200 #id}\nx: [1]\ny: [2]\n```"
        writesGraph(228, withSettings, { onHeight(260, Any()) }, withSettings.replace("height=200", "height=260"))
        writesGraph(228, withSettings, { onKind("bar") }, withSettings.replace("graph-line", "graph-bar"))
        writesGraph(228, "```graph T\nx: [1]\ny: [2]\ny: [3]\n```", { onColor(1, "violet") }, "```graph T {colors=orange,violet}\nx: [1]\ny: [2]\ny: [3]\n```")

        // ---- CELL COLOURS (lot T) ----
        val ignored = "⚠{…} ignoré dans cette version"
        shows(229, "| Quoi | Prix |\n|---|---|\n| Musée {bg=red} | 12 {BG=Green} |\n| {bg=blue} | 3 |", "Table[Quoi ¦ Prix⏎Musée@red ¦ 12@green⏎@blue ¦ 3]")
        shows(230, "| Prix {bg=blue} |\n|---|\n| =2 * 3 {bg=red} |", "Table[Prix@blue⏎6@red]")
        checks += Check(230, "the column of a coloured header is named prix") {
            val table = paneOf("| Prix {bg=blue} |\n|---|\n| =2 * 3 {bg=red} |").filterIsInstance<CompositionItem.Table>().single()
            assertEquals(listOf("prix"), table.uiState.columnNames)
        }
        shows(231, "| a |\n|---|\n| \${1 + 1} |\n| a{bg=red} |\n| total {2026} |", "Table[a⏎2⏎a{bg=red}⏎total {2026}]")
        shows(232, "| a |\n|---|\n| 1 {bg=yellow} |", "Table($ignored)[a⏎1]")
        shows(232, "| a |\n|---|\n| 1 {bg=red w=2} |", "Table($ignored)[a⏎1@red]")
        shows(232, "| a |\n|---|\n| 1 {bg} |", "Table($ignored)[a⏎1]")
        shows(232, "| a |\n|---|\n| 1 {bg=red bg=blue} |", "Table($ignored)[a⏎1@red]")
        shows(232, "| a |\n|---|\n| 1 {#x} |", "Table($ignored)[a⏎1]")
        shows(233, "Table: t\n| Qté | Prix |\n|---|---|\n| 2 | 3 {bg=green} |\n| Total | =sum(t.prix) {bg=green} |", "Table(t 't')[Qté ¦ Prix⏎2 ¦ 3@green⏎Total ¦ 3@green]")
        val pair = "| a | b |\n|---|---|\n| x |  y |"
        val red = "| a | b |\n|---|---|\n| x {bg=red} |  y {bg=red} |"
        writesTable(234, pair, red, undoes = true) { onAction!!(NoteeTableAction.ColourCells(NoteeCellRect(0, 0, 0, 1), NoteeColor.Red)) }
        writesTable(234, red, pair) { onAction!!(NoteeTableAction.ColourCells(NoteeCellRect(0, 0, 0, 1), null)) }
        val short = "| a | b | c |\n|---|---|---|\n| 1 |"
        writesTable(235, short, "| a | b | c |\n|---|---|---|\n| 1 {bg=blue} | {bg=blue} | {bg=blue} |") { onAction!!(NoteeTableAction.ColourRow(0, NoteeColor.Blue)) }
        writesTable(235, short, "| a {bg=green} | b | c |\n|---|---|---|\n| 1 {bg=green} |") { onAction!!(NoteeTableAction.ColourColumn(0, NoteeColor.Green)) }
        writesTable(236, "| a |\n|---|\n| {bg=red} |", "| a |\n|---|\n| x {bg=red} |") { onCellChange!!(0, 0, "", "x") }
        checks += Check(236, "the cell with the focus shows x, without the group") {
            val table = paneOf("| a |\n|---|\n| x {bg=red} |").filterIsInstance<CompositionItem.Table>().single()
            assertEquals(listOf(listOf("x")), table.uiState.sources)
        }
        writesTable(236, "| a |\n|---|\n| x {bg=red} |", "| a |\n|---|\n| {bg=red} |") { onCellChange!!(0, 0, "x", "") }
        writesTable(236, "| a |\n|---|\n| x {bg=red} |", "| a |\n|---|\n| {bg=red} |") { onAction!!(NoteeTableAction.Clear(NoteeCellRect(0, 0, 0, 0))) }
        val target = "| a | b |\n|---|---|\n| 1 | 2 {bg=green} |"
        val copied = listOf(listOf("x", "y"))
        writesTable(237, target, "| a | b |\n|---|---|\n| x {bg=red} | y |") { onAction!!(NoteeTableAction.Paste(0, 0, copied, listOf(listOf(NoteeColor.Red, null)))) }
        writesTable(237, target, "| a | b |\n|---|---|\n| x | y {bg=green} |") { onAction!!(NoteeTableAction.Paste(0, 0, copied)) }

        // ---- EMPTY LINES (lot B) ----
        val eleven = Array(11) { "E" }
        shows(238, "- un\n- deux" + "\n".repeat(13) + "| a | b |\n|---|---|\n| 1 | 2 |", "List[0:- un | 0:- deux]", *eleven, "Table[a ¦ b⏎1 ¦ 2]")
        shows(239, ":::details[S]{open}\n- a\n- b\n:::\nfin", "Details(open 'S')[List[0:- a | 0:- b]]", "P[fin]")
        shows(239, ":::details[S]{open}\n\nx\n\n:::", "Details(open 'S')[P[x]]")
        shows(240, "# A\nB", "H1[A]", "P[B]")
        shows(240, "# A\n\nB", "H1[A]", "P[B]")
        shows(240, "# A\n\n\nB", "H1[A]", "E", "P[B]")
        shows(240, "# A\n" + "\n".repeat(12) + "B", "H1[A]", *eleven, "P[B]")
        shows(241, "\n\nA\n\n\n", "E", "E", "P[A]", "E", "E")
        shows(242, ":::details[S]{open}\n\n\nA\n\n\n:::", "Details(open 'S')[E · P[A] · E]")
        shows(243, "- a\n\n- b", "List[0:- a]", "List[0:- b]")
        shows(243, "- a\n\n\n- b", "List[0:- a]", "E", "List[0:- b]")
        shows(244, "> a\n>\n> b", "Q[a⏎⏎b]")
        shows(244, "> a\n\n> b", "Q[a]", "Q[b]")
        shows(244, "Table: t\n\n| a |\n|---|", "P[Table: t]", "Table[a]")
        shows(245, "```\na\n\n\nb\n```", "Code()[a⏎⏎⏎b]")
        shows(245, "::notee{v=2}\n\n\nA", "Banner[$NEWER_VERSION]", "E", "P[A]")
        writesOnAnEmptyLine(246, "A\n\n\nB", "A\n\nx\n\nB", undoes = true) { block -> write(block, "", "", 0, 0, "x", Any()) }
        writesOnAnEmptyLine(246, "A\n\n\nB", "A\n\n\n\nB") { block -> onKey!!(NoteeShownKey.Enter, block, 0, "") {} }
        writesOnAnEmptyLine(246, "A\n\n\nB", "A\n\nB") { block -> onKey!!(NoteeShownKey.BackspaceAtStart, block, 0, "") {} }
        checks += Check(247, "a block moved keeps the larger gap where it leaves") {
            val note = "A\n\nB\n\n\n\nC"
            val (a, b, c) = parseNoteeBlocks(note).filter { it !is NoteeBlock.Blank }.map { it.start until it.end }
            assertEquals("A\n\n\n\nC\n\nB", note.withNoteeEdits(noteeBlockMoveEdits(note, b, c, after = true)!!))
            assertEquals("B\n\nA\n\n\n\nC", note.withNoteeEdits(noteeBlockMoveEdits(note, a, b, after = true)!!))
        }
    }

    // What a key or a typed letter on the first empty line the pane shows for the note writes into
    // it, and Annuler takes it back as one step
    private fun writesOnAnEmptyLine(case: Int, note: String, written: String, undoes: Boolean = false, act: NoteeShownEditing.(NoteePaneBlock) -> Unit) {
        checks += Check(case, "'${note.shown()}' + a key on its empty line") {
            val line = paneOf(note).withTheItemsInside().first { it is CompositionItem.Text && it.isEmptyLine } as CompositionItem.Text
            val editing = line.editing ?: fail("the empty line takes no caret")
            app.ui { editing.act(editing.block!!) }
            assertWritten(note, written)
            if (undoes) {
                app.ui { editing.onUndo() }
                assertWritten(written, note)
            }
        }
    }

    // ---- THE LIST IS THE ONE OF THE SPEC ----

    @Test
    fun theTestsAreTheOnesOfTheSpec() {
        assertEquals(RepoPaths.file("docs/notee1/conformance-v1.txt").readText(), listText, "the copy of the list in the resources")
        assertEquals(247, listLines.size)

        // Each test is either one of M1 to M7, written here, or one of a later milestone
        assertEquals(emptySet(), builtCases intersect laterCases.keys)
        assertEquals((1..247).toList(), (builtCases + laterCases.keys).sorted())
        assertEquals(emptySet(), STILL_TO_BUILD - builtCases, "tests of STILL_TO_BUILD that are not built")
        assertTrue(
            builtCases.containsAll(M2_CASES + M3_CASES + M4_CASES + M5_CASES + M6_CASES + M7_CASES + M9_CASES + PICTURE_CASES + VIDEO_CASES + GRAPH_SETTINGS_CASES + CELL_COLOUR_CASES + EMPTY_LINE_CASES),
            "M2 to M9, the pictures, the videos, the graph settings, the cell colours and the empty lines are built"
        )
    }

    // ---- THE TESTS OF M1 TO M7 ----

    @Test
    fun theTestsOfM1ToM7HoldButTheOnesStillToBuild() = runBlocking {
        // The reasons and the hints are the spec's, in French
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val (folder, notes) = app.folder("Folder", "Note" to "# Conformance")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("# Conformance")
            addTheLinkedNotes()
            listOf("a.jpg", "b.jpg", "x.M4A", "x.pdf", "p.jpg", "s.mp3", "t.pdf", "v.mp4", "v.MOV", "v.m4v", "w.webm", "k.MKV", "x.avi").forEach { app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/$it"] = byteArrayOf(1) }

            // A test fails at its first part that fails, the next parts are not run
            val failures = mutableMapOf<Int, String>()
            checks.forEach { check ->
                if (check.case in failures) return@forEach
                runCatching { withTimeout(30_000) { check.run() } }.onFailure { failure ->
                    failures[check.case] = "${check.what}: ${failure.message}"
                }
            }

            val failing = failures.keys
            val m1Cases = builtCases - M2_CASES - M3_CASES - M4_CASES - M5_CASES - M6_CASES - M7_CASES - M9_CASES - PICTURE_CASES - VIDEO_CASES - GRAPH_SETTINGS_CASES - CELL_COLOUR_CASES - EMPTY_LINE_CASES
            listOf(
                "M1" to m1Cases, "M2" to M2_CASES, "M3" to M3_CASES, "M4" to M4_CASES, "M5" to M5_CASES, "M6" to M6_CASES, "M7" to M7_CASES,
                "M9" to M9_CASES, "6g-1" to PICTURE_CASES, "videos" to VIDEO_CASES, "6h" to GRAPH_SETTINGS_CASES, "T" to CELL_COLOUR_CASES, "B" to EMPTY_LINE_CASES,
            ).forEach { (milestone, cases) ->
                val held = cases.count { it !in failing }
                println("Notee 1 conformance, $milestone: ${cases.size} tests, $held hold, ${cases.size - held} still to build")
            }
            failures.toSortedMap().forEach { (case, failure) -> println("Test $case: ${listLines[case - 1]}\n  $failure") }

            val newFailures = failing - STILL_TO_BUILD
            val nowHolding = STILL_TO_BUILD - failing
            if (newFailures.isNotEmpty() || nowHolding.isNotEmpty()) fail(buildString {
                newFailures.sorted().forEach { appendLine("Test $it no longer holds: ${listLines[it - 1]}\n  ${failures[it]}") }
                nowHolding.sorted().forEach { appendLine("Test $it holds now: take it out of STILL_TO_BUILD") }
                append("STILL_TO_BUILD is now ${failing.sorted()}")
            })
        } finally {
            Locale.setDefault(locale)
        }
    }

    // ---- THE REFERENCE NOTE ----

    // The note of section 10, as M1 to M7 show it on a device that asked no api yet and holds no key:
    // what an api gives shows « … », and the api that wants the github key says so. $annuel of
    // ::note (M9) names a note that is not on this device, nor are the pictures
    @Test
    fun theReferenceNoteShowsWhatM1ToM7Read() = runBlocking {
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val (folder, notes) = app.folder("Folder", "Note" to "# Conformance")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("# Conformance")
            val note = RepoPaths.file("docs/notee1/final-reference-note.md").readText()

            assertEquals(
                listOf(
                    "H1[Courses de la semaine]",
                    "H2[Marché du samedi]",
                    "P[Liste pour B[samedi matin], à finir red[avant midi] ; horaires sur L(https://example.com/horaires)[le site du marché].]",
                    "Field[edit 'Budget (€)' budget=80]",
                    "Field[edit 'Courses faites ?' fait=false]",
                    "Field[edit 'Magasin' magasin=marché]",
                    "Table(courses 'courses')[Article ¦ Qté: ¦ Prix (€): ¦ Total (€):⏎Pâtes ¦ 2 ¦ 1,20 ¦ 2,40⏎" +
                        "Café ¦ 1 ¦ 6,50 ¦ 6,50⏎Fruits ¦ 3 ¦ 2,10 ¦ 6,30]",
                    // The ::var-hide field shows nothing, but its value is read
                    "P[Sur 80 €, il reste B[64,80 €], soit 21,60 € par personne.]",
                    "List[0:- [x] Acheter le café | 0:- [ ] Passer au marché]",
                    "Q[Ne jamais faire les courses le ventre vide.]",
                    "HR",
                    "Graph(bar 'Dépenses (€)')[c1'total'(0,2.4)(1,6.5)(2,6.300000000000001) x«Pâtes|Café|Fruits»]",
                    "Graph(line 'Températures (°C)')[c1(8,10)(12,14)(16,12)]",
                    "Attachment(Missing)['La plage' 3f2a9c1e-5b7d-4c1a-9e0f-2a6b8c4d1e93.jpg]",
                    "Attachment(Missing)['Le phare' 9b1c07d4-2e6f-4a8b-b1c3-5d7e9f0a2b4c.jpg]",
                    "Api[meteo api.open-meteo.com …]",
                    "P[Il fait … °C à Clermont, au plus … °C.]",
                    "Graph(line 'Prévisions (°C)')[chip«…» chip«…»]",
                    "Card[```api gh⏎GET https://api.github.com/user⏎Authorization: Bearer {{github}}⏎```|clé github à saisir sur cet appareil]",
                    "P[J'ai … dépôts publics sur GitHub.]",
                    "Code(kotlin)[fun total(qte: Int, prix: Double) = qte * prix]",
                    "Link[↗ Budget annuel · $ABSENT]",
                    "P[Épargne prévue cette année : chip[#NOM? annuel absente] €.]",
                    "H2[En plus]",
                    "Callout(tip)[Prendre les sacs : il en faut 2.]",
                    "Field[edit 'Mot pour le marchand' mot=Pas de sac, merci]",
                    // The Total row is its footer: it shows where it is, the total of the column
                    "Table(sorties 'sorties')[Sortie ¦ Prix:⏎Cinéma ¦ 9,50⏎Musée ¦ 12⏎Concert ¦ ⏎B[Total] ¦ 21,50]",
                    // Closed: a tap opens it
                    "Details(closed 'Liste dictée et ticket')[Attachment(Missing)['Liste dictée' 5c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f.m4a] · " +
                        "Attachment(Missing)['Ticket de caisse' a7e2b9c4-1d3f-4e5a-9b6c-7d8e9f0a1b2c.pdf]]",
                ).joinToString("\n"),
                paneOf(note).shownAll().joinToString("\n")
            )
        } finally {
            Locale.setDefault(locale)
        }
    }

    // The measure of tests 173 and 174 is only worth its steadiness if it still sees a parser that
    // is not linear: for four times the lines a quadratic work takes about 16 times as long, which
    // the bound of 4.5 turns down by far
    @Test
    fun theTimingTestsStillSeeAQuadraticParser() {
        var sink = 0
        val quadratic = { text: String ->
            val lines = text.count { it == '\n' }
            var sum = 0
            for (i in 0 until lines) for (j in 0 until lines) sum += i xor j
            sink += sum
        }
        val ratio = ratioOf("a\n".repeat(500), "a\n".repeat(2_000), quadratic)
        println("The quadratic work takes $ratio times as long for 4 times the lines (sink $sink)")
        assertTrue(ratio > 10, "a quadratic work measured $ratio times as long for 4 times the lines")
    }

    // ---- RUNNING A TEST ----

    // The items the pane shows for this note. An empty note first: the first items the pane shows
    // after it can only be the ones of this note
    private suspend fun paneOf(note: String): List<CompositionItem> {
        app.type("")
        app.waitUntil("the pane shows the empty note") { app.renderedItems.isEmpty() }
        app.type(note)
        app.waitUntil("the pane shows the note") { app.renderedItems.isNotEmpty() }
        return app.renderedItems
    }

    private suspend fun assertPaneShows(note: String, expected: List<String>) {
        val shown = paneOf(note).shownAll()
        val isAsExpected = shown.size == expected.size && shown.zip(expected).all { (item, wanted) -> item.isShownAs(wanted) }
        if (!isAsExpected) fail("shows $shown, not $expected")
    }

    private suspend fun fieldOf(items: List<CompositionItem>): CompositionItem.Variable =
        items.filterIsInstance<CompositionItem.Variable>().singleOrNull() ?: fail("no field in ${items.shownAll()}")

    private suspend fun assertWritten(note: String, written: String?) {
        if (written == null) {
            app.settle()
            assertEquals(note.shown(), app.editorText.shown(), "nothing is written")
        } else {
            withTimeoutOrNull(1_500) { while (app.editorText != written) delay(10) }
                ?: fail("writes '${app.editorText.shown()}', not '${written.shown()}'")
        }
    }

    // ---- TIME ----

    // The best time of a few runs, once the JIT has made the code fast
    private fun bestTimeOf(work: () -> Unit): Duration {
        repeat(3) { work() }
        return (1..7).minOf { timeOf(work) }
    }

    // How many times as long the work takes on longText as on shortText, once the JIT has made the
    // code fast for both. The two are timed back to back, in turns first, and the answer is the
    // median of the ratios of the pairs: both texts of a pair meet the same speed of the same core.
    // The best time of each text on its own does not hold under load: the short text (0.2 ms) now
    // and then gets a run at the core's top speed that the long one (1 ms) never gets, and a linear
    // parser then measured 4.4 to 5.4 times as long, with the same few percent between the median
    // and the best run of each text. Time is the thread's own CPU time, so that another program's
    // turn on the processor does not count; a quadratic parser still measures about 16
    private fun ratioOf(shortText: String, longText: String, work: (String) -> Unit): Double {
        repeat(5) {
            work(shortText)
            work(longText)
        }
        val ratios = List(PAIRS_MEASURED) { turn ->
            System.gc()
            if (turn % 2 == 0) {
                val short = cpuNanosOf { work(shortText) }
                cpuNanosOf { work(longText) }.toDouble() / short
            } else {
                val long = cpuNanosOf { work(longText) }
                long.toDouble() / cpuNanosOf { work(shortText) }
            }
        }
        return ratios.sorted()[ratios.size / 2]
    }

    // The thread's own CPU time, or the clock's when the system does not tell it. Never zero
    private fun cpuNanosOf(work: () -> Unit): Long {
        val thread = ManagementFactory.getThreadMXBean()
        val isCpuTime = thread.isCurrentThreadCpuTimeSupported
        val before = if (isCpuTime) thread.currentThreadCpuTime else System.nanoTime()
        work()
        val after = if (isCpuTime) thread.currentThreadCpuTime else System.nanoTime()
        return maxOf(1L, after - before)
    }

    // The memory is cleaned up first, so that no run pays for the one before it
    private fun timeOf(work: () -> Unit): Duration {
        System.gc()
        return measureTime(work)
    }

    // A note read as the pane reads it: its parts, then the marks of each
    // The blocks, the values of the note, then the text of each block with its values
    private fun readAsThePaneDoes(note: String) {
        val blocks = parseNoteeBlocks(note)
        val values = noteeValuesOf(blocks)
        blocks.forEach { block ->
            parseNoteeInline(note.substring(block.start, block.end)) { source -> NoteeShownValue(argOf(values.valueOfFormula(source)), isChip = false) }
        }
    }

    // Each pattern repeated count times, then times as many times: the second takes less than under
    // times as long as the first. Both stay small enough for the memory caches of the processor:
    // past them, a longer text is slower to reach and the ratio no longer says how the parser does.
    // Under load that is already so at 2,000 never-closed ':::a' lines (4.4 to 4.6, against 4.0 at
    // 1,000, the same parser): test 173 reads 1,000 lines, then 4,000
    private fun assertScales(case: Int, patterns: List<String>, count: Int, times: Int, under: Double, work: (String) -> Unit) {
        val ratios = patterns.associateWith { pattern ->
            val shortText = pattern.repeat(count)
            val longText = pattern.repeat(count * times)
            // Measured again while it runs over, MAX_MEASURES times in all at most, after a pause
            // each time. Another program on the computer can slow the core down for a second or
            // two (the best time of each text then gave a linear parser 4.4 to 5.4 times as long,
            // the pairs of ratioOf 3.9 to 4.3). A parser that is not linear runs over by far every
            // time: without the cap of 8 containers, 11 to 14 times at 1,000 lines (19 to 26 at 2,000)
            var ratio = ratioOf(shortText, longText, work)
            var measures = 1
            while (ratio >= under && measures < MAX_MEASURES) {
                Thread.sleep(300)
                ratio = minOf(ratio, ratioOf(shortText, longText, work))
                measures++
            }
            ratio
        }
        val shown = ratios.entries.joinToString { (pattern, ratio) -> "'${pattern.shown()}' ${"%.2f".format(Locale.ROOT, ratio)}" }
        println("Test $case: $times times as long takes $shown times as long")
        assertTrue(ratios.values.all { it < under }, "$times times as long takes $shown times as long")
    }

    // ---- WHAT THE PANE SHOWS ----

    private suspend fun List<CompositionItem>.shownAll(): List<String> = map { it.shown() }

    // The items, and the ones inside each section or frame, in the order of the note
    private fun List<CompositionItem>.withTheItemsInside(): List<CompositionItem> {
        val all = mutableListOf<CompositionItem>()
        val toSee = ArrayDeque(this)
        while (toSee.isNotEmpty()) {
            val item = toSee.removeFirst()
            all += item
            val inside = when (item) {
                is CompositionItem.Details -> item.items
                is CompositionItem.Frame -> item.items
                is CompositionItem.WebClip -> item.items
                else -> emptyList()
            }
            inside.asReversed().forEach { toSee.addFirst(it) }
        }
        return all
    }

    private suspend fun CompositionItem.shown(): String = when (this) {
        is CompositionItem.Title -> "H${uiState.size.ordinal + 1}[${uiState.title.shown()}]"
        is CompositionItem.Divider -> "HR"
        is CompositionItem.Api -> with(uiState) {
            "Api[$name $host " + when (val it = status) {
                NoteeApiStatus.Waiting -> "…"
                NoteeApiStatus.Answered -> "ok"
                is NoteeApiStatus.Failed -> getString(it.text)
            } + "]"
        }
        // The key says which part of the note the text is
        is CompositionItem.Text -> when (val kind = key.split(':').getOrNull(1)) {
            "paragraph" -> "P[${text.shown()}]"
            "empty" -> "E"
            else -> "Text($kind)[${text.shown()}]"
        }
        is CompositionItem.Table -> with(uiState) {
            val named = listOfNotNull(name ?: "?".takeIf { caption != null }, caption?.let { "'${it.shown()}'" }) +
                warnings.map { "⚠" + getString(it.text, *it.args.toTypedArray()) }
            // A coloured cell shows its colour after an @, as 12@green
            fun coloured(text: String, colour: NoteeColor?) = if (colour == null) text else "$text@${colour.code}"
            val header = columns.mapIndexed { index, column ->
                val text = coloured(column.header.shown(), headerBackgrounds.getOrNull(index))
                when (column.alignment) {
                    NoteeTableAlignment.None -> text
                    NoteeTableAlignment.Left -> ":$text"
                    NoteeTableAlignment.Center -> ":$text:"
                    NoteeTableAlignment.Right -> "$text:"
                }
            }
            val lines = listOf(header) + rows.mapIndexed { row, cells ->
                cells.mapIndexed { column, cell -> coloured(cell.shown(), backgrounds.getOrNull(row)?.getOrNull(column)) }
            }
            "Table${if (named.isEmpty()) "" else named.joinToString(" ", "(", ")")}[${lines.joinToString("⏎") { it.joinToString(" ¦ ") }}]"
        }
        is CompositionItem.Quote -> "Q[${quote.shown()}]"
        is CompositionItem.Callout -> "Callout(${type.name.lowercase()}${title?.let { " '${it.shown()}'" } ?: ""})[${text.shown()}]"
        is CompositionItem.ItemList -> "List[" + uiState.items.joinToString(" | ") { item ->
            val box = when (item.isChecked) { null -> ""; true -> " [x]"; false -> " [ ]" }
            "${item.level}:${item.number ?: "-"}$box ${item.text.shown()}"
        } + "]"
        is CompositionItem.Code -> "Code($language${hint?.let { "|" + getString(it) } ?: ""})[${code.text.shown()}]"
        // A gallery lists its files, a sound or a file its alt text and name. ⚠ after a file stands for a {…} it keeps and ignores
        // A gallery shows the w and align of its first picture, then each picture's crop and rot
        is CompositionItem.Attachment -> with(uiState) {
            val isGallery = kind == NoteeAttachmentKind.Gallery
            val frame = files.first().look.takeIf { isGallery || kind == NoteeAttachmentKind.Video }?.let { look ->
                listOfNotNull(look.width?.let { " w=" + noteePictureWidthValue(it) }, look.align?.let { " align=" + it.name.lowercase() }).joinToString("")
            } ?: ""
            "Attachment($kind$frame)[" + files.joinToString(" · ") { file ->
                val look = file.look.takeIf { isGallery }
                val turned = listOfNotNull(look?.crop?.let { " crop=" + noteePictureCropValue(it) }, look?.rotation?.takeIf { it != 0 }?.let { " rot=$it" })
                (if (isGallery) file.name else "'${file.alt}' ${file.name}") + turned.joinToString("") + (if (file.hasIgnoredAttributes) "⚠" else "")
            } + "]"
        }
        is CompositionItem.Banner -> "Banner[${getString(text)}]"
        // The chip of a linked note, ↗ and its title, then where the note is when it is away
        is CompositionItem.NoteLink -> with(uiState) {
            val where = when (state) {
                NoteeNoteLinkState.Found -> ""
                NoteeNoteLinkState.Trashed -> " · $TRASHED"
                NoteeNoteLinkState.Absent -> " · $ABSENT"
                NoteeNoteLinkState.Locked -> " · locked"
            }
            "Link[↗ $title$where" + warnings.map { " ⚠" + getString(it.text, *it.args.toTypedArray()) }.joinToString("") + "]"
        }
        is CompositionItem.Unknown -> "Grey[${raw.shown()}${hint?.let { "|" + getString(it, *hintArgs.toTypedArray()) } ?: ""}]"
        is CompositionItem.Error -> "Card[${raw.shown()}|${getString(reason, *reasonArgs.toTypedArray())}]"
        is CompositionItem.Variable -> with(uiState) {
            "Field[$editType '${label.shown()}' $name=${value.shown()}" +
                warnings.map { " ⚠" + getString(it.text, *it.args.toTypedArray()) }.joinToString("") + "]"
        }
        is CompositionItem.Details -> "Details(${if (isOpen) "open" else "closed"}${title?.let { " '${it.shown()}'" } ?: ""})" +
            "[${items.shownAll().joinToString(" · ")}]"
        is CompositionItem.Frame -> "Frame($name${hint?.let { "|" + getString(it, *hintArgs.toTypedArray()) } ?: ""})" +
            "[${items.shownAll().joinToString(" · ")}]"
        is CompositionItem.WebClip -> "WebClip(${uiState.meta.mode.wireValue} '${uiState.meta.title}' ${uiState.meta.url})" +
            "[${items.shownAll().joinToString(" · ")}]"
        is CompositionItem.Whiteboard -> "Whiteboard('${uiState.title}' els=${uiState.document.elements.size})"
        is CompositionItem.Graph -> with(uiState) {
            val colors = graphItems.map { it.color }.distinct()
            val series = graphItems.map { series ->
                val label = if (series.label.isEmpty()) "" else "'${series.label}'"
                "c${colors.indexOf(series.color) + 1}$label" + if (graphType == "pie") series.yValues.joinToString(",", "[", "]") { it.shown() }
                else series.xValues.zip(series.yValues).joinToString("") { (x, y) -> "(${x.shown()},${y.shown()})" }
            }
            val labels = listOfNotNull(xLabels?.joinToString("|", "x«", "»"))
            val chipTexts = chips.map { chip -> "chip«${getString(chip.text, *chip.args.toTypedArray())}»" }
            "Graph($graphType '$title')[${(series + labels + chipTexts).joinToString(" ")}]"
        }
        is CompositionItem.Map -> with(uiState) {
            "Map($kind '$title')[${steps.joinToString(" ") { it.stop.name }}]"
        }
    }

    // The text with its styles, each around what it covers: the one that covers more outside
    private fun AnnotatedString.shown(): String {
        class Mark(val start: Int, val end: Int, val name: String)
        // A chip is red on a pale red: it is shown as chip[…], not as its colours
        val chips = getStringAnnotations(NOTEE_CHIP_TAG, 0, length)
        val marks = spanStyles.filterNot { style -> chips.any { it.start == style.start && it.end == style.end } }.map { Mark(it.start, it.end, it.item.shown()) } +
            getLinkAnnotations(0, length).map { range ->
                val link = range.item
                Mark(range.start, range.end, if (link is LinkAnnotation.Url) "L(${link.url})" else "L?")
            } +
            getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, length).map { Mark(it.start, it.end, "dotted") } +
            chips.map { Mark(it.start, it.end, "chip") }

        val shown = StringBuilder()
        val open = ArrayDeque<Mark>()
        var index = 0
        fun showUntil(end: Int) {
            shown.append(text.substring(index, end).shown())
            index = end
        }
        fun close() {
            showUntil(open.removeLast().end)
            shown.append(']')
        }
        marks.sortedWith(compareBy({ it.start }, { -it.end })).forEach { mark ->
            while (open.isNotEmpty() && open.last().end <= mark.start) close()
            showUntil(mark.start)
            shown.append(mark.name).append('[')
            // A mark that runs past the one around it is cut at its end
            open.addLast(Mark(mark.start, minOf(mark.end, open.lastOrNull()?.end ?: mark.end), mark.name))
        }
        while (open.isNotEmpty()) close()
        showUntil(length)
        return shown.toString()
    }

    private fun SpanStyle.shown(): String = when {
        fontFamily == FontFamily.Monospace -> "C"
        background.isSpecified -> "hl"
        fontWeight == FontWeight.Bold -> "B"
        fontStyle == FontStyle.Italic -> "I"
        textDecoration == TextDecoration.LineThrough -> "S"
        textDecoration == TextDecoration.Underline -> "u"
        color == PhoenixRedColor -> "red"
        color == ForestGreenColor -> "green"
        color == ElectricBlueColor -> "blue"
        else -> "?$this"
    }
}

// The line breaks of all kinds as ⏎, and the characters that cannot be seen by their names
private fun String.shown() = replace("\r\n", "⏎").replace('\r', '⏎').replace('\n', '⏎')
    .replace("\uFEFF", "⟨BOM⟩").replace("\u00A0", "⟨NBSP⟩").replace("\u202F", "⟨NNBSP⟩")

private fun Double.shown() = if (this == floor(this) && abs(this) < 1e15) toLong().toString() else toString()

// Whether a shown item is the one expected, where each ⋯ of expected stands for any text
private fun String.isShownAs(expected: String): Boolean {
    val parts = expected.split('⋯')
    if (parts.size == 1) return this == expected
    if (!startsWith(parts.first()) || !endsWith(parts.last())) return false
    var at = parts.first().length
    parts.subList(1, parts.size - 1).forEach { part ->
        at = indexOf(part, at).takeIf { it >= 0 }?.plus(part.length) ?: return false
    }
    return at <= length - parts.last().length
}
