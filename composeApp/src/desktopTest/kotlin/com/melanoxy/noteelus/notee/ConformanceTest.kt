package com.melanoxy.noteelus.notee

import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.composition.NOTEE_UNKNOWN_DIRECTIVE_TAG
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.theme.ElectricBlueColor
import com.melanoxy.noteelus.ui.theme.ForestGreenColor
import com.melanoxy.noteelus.ui.theme.PhoenixRedColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import java.io.File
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

// The tests of the milestones built, M1 to M3, that do not hold yet. Whoever makes one hold takes
// it out of this list: the test fails when a test outside the list fails, and when a test in the
// list holds
private val STILL_TO_BUILD = setOf<Int>()

// The tests that M2 and M3 build; every other test built is one of M1
private val M2_CASES = 21..29
private val M3_CASES = 49..52

// The texts the spec gives the pane, in French
private const val UNCLOSED_FENCE = "bloc ``` jamais fermé"
private const val UNKNOWN_COMPONENT = "composant Notee inconnu (version plus récente ?)"
private const val NEWER_VERSION = "Cette note utilise une version plus récente de Noteelus"
private const val NOTHING_TO_CLOSE = "::: sans ouverture"

// How many times a timing test measures a ratio at most while it runs over
private const val MAX_MEASURES = 5

// The conformance tests of Notee 1: docs/notee1/conformance-v1.txt, one test per line, as section
// 13 of docs/notee1/notee-syntax-v1.md lists them. A copy of the file is in the resources of the
// tests, and line N of it is test N.
//
// Each test of M1 to M3 is written below as what the rendered pane shows for a note, in the few
// words of shown(), or as what a field or a box writes into the note. The real ViewModels read each
// note with the real block and inline parsers, as the app does. A test of a later milestone is
// listed with that milestone, and is not run.
//
// What the pane shows, one string per item:
//   H1[…] H2[…] H3[…]                a title, by its size: H3 is the smallest, the one of levels 3 to 6
//   HR                               a divider
//   P[…]                             a paragraph
//   Table[A ¦ :B: ⏎ 1 ¦ 2]           a table: its header, each cell as its |---| line lines it up (:A
//                                    left, A: right, :A: centre), then each row, ⏎ apart, its cells
//                                    apart by ¦. Table(courses 'Courses (€)')[…] with the name and the
//                                    caption of its Table: line, then ⚠text for its warning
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
// hl[…], u[…], dotted[…] (an unknown inline directive) and L(url)[a link]. ⏎ is a line break.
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

    private fun times(case: Int, what: String, check: () -> Unit) {
        checks += Check(case, what) { check() }
    }

    private fun later(cases: IntRange, why: String) = cases.forEach { laterCases[it] = why }

    private fun later(case: Int, why: String) = later(case..case, why)

    // ---- THE TESTS, BY THE SECTIONS OF THE LIST ----

    init {
        // ---- BLOCKS ----
        shows(1, "# Titre", "H1[Titre]")
        shows(2, "###### Six", "H3[Six]")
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
        later(18, "M5: bars; until then, test 189")
        shows(19, "```graph-bar Dépenses {2026}\nx: [1]\ny: [2]\n```", "Graph(bar 'Dépenses {2026}')[c1(1,2)]")
        shows(19, "```graph-bar Dépenses {height=200}\nx: [1]\ny: [2]\n```", "Graph(bar 'Dépenses')[c1(1,2)]")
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
        // The type of the field, a number, comes with M4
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
        val tableShown = "Article ¦ Prix⏎Pain ¦ 1.20"
        shows(44, "$table\nCafé | 6.50 |", "Table[$tableShown⏎Café ¦ 6.50]")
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
        later(67..70, "M6: attachments by extension")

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
        later(81, "M4: \${…} formulas")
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
        later(92..95, "M4: \$ values")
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
        // Their types, text or number, come with M4: a field shows none here
        shows(100, "::var[Lieu]{lieu=l'école}", "Field[edit 'Lieu' lieu=l'école]")
        shows(101, "::var[Lien]{url=https://ex.com/?id=3}", "Field[edit 'Lien' url=https://ex.com/?id=3]")
        listOf("”Jean Paul”", "“Jean Paul“", "\"Jean Paul”", "«Jean Paul»").forEach {
            shows(102, "::var[Nom]{nom=$it}", "Field[edit 'Nom' nom=Jean Paul]")
        }
        shows(103, "::var[Nom]{nom=Jean Paul}", "Field[edit 'Nom' nom=Jean ⚠Paul ignoré : écrire \"Jean Paul\"]")
        shows(104, "::var[Nom]{nom=}", "Field[edit 'Nom' nom=]")
        shows(104, "::var[Nom]{nom= prenom=Jean}", "Field[edit 'Nom' nom=]")
        later(105..109, "M4: the type of a field")
        shows(110, "::var[Dossier]{d=D:\\}", "Field[edit 'Dossier' d=D:\\]")
        shows(110, "::var[Dossier]{d=C:\\Users\\Moi}", "Field[edit 'Dossier' d=C:\\Users\\Moi]")
        shows(111, "::var[Dossier]{d=\"D:\\\"}", "Card[::var[Dossier]{d=\"D:\\\"}|guillemet jamais fermé]")
        later(112..113, "M4: choice fields")
        shows(114, "::var[Nom]{nom=\"Jean\"Paul}", "Card[::var[Nom]{nom=\"Jean\"Paul}|guillemets au milieu de la valeur de nom]")
        shows(115, "::var[Prix]{p=1 200}", "Card[::var[Prix]{p=1 200}|⋯]")
        shows(115, "::var[Prix]{tel=06 12 34 56 78}", "Card[::var[Prix]{tel=06 12 34 56 78}|⋯]")
        later(116, "M4: \${…} formulas")
        // Section 6 puts the warning in the pane
        shows(117, "::var{options=a,b m=a}", "Field[edit 'options' options=a,b ⚠options est un réglage : écrire le champ en premier]")
        shows(118, "::var[Budget]{\u00A0budget=80}", "Field[edit 'Budget' budget=80]")
        later(119, "M4: choice fields")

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
        later(128, "M4: \${…} formulas")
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
        later(134..142, "M4: formulas")
        // Only its graph line holds from M1, its formulas from M4
        shows(
            143, "```graph-line T\nx: [8,12,16]\ny: [10, 14, 12]\n```",
            "Graph(line 'T')[chip«#SYNTAX 8,12 : virgule décimale ? écrire 8.12, ou 8, 12 pour deux nombres»]"
        )
        later(144..158, "M4: formulas")

        // ---- API ----
        later(159..171, "M7, M8: api and keys")

        // ---- TIME ----
        times(172, "a note of 5000 lines is read in under 50 ms") {
            val reference = File("../docs/notee1/final-reference-note.md").readLines()
            val note = List(5_000) { reference[it % reference.size] }.joinToString("\n")
            val time = bestTimeOf { readAsThePaneDoes(note) }
            println("Test 172: 5000 lines read in $time")
            assertTrue(time < 50.milliseconds, "read in $time")
        }
        // The patterns of final.out and draft_timing.out, which are no longer kept, as 4.5 names
        // them: never-closed fences and :::, pairs, mismatches, stray closers, nesting. The one of ${
        // comes with M4
        times(173, "4 times as many lines take less than 4.5 times as long") {
            val patterns = listOf("```kotlin\nx\n", "```\nx\n```\n", "````\nx\n```\n", "````\n```kotlin\nx\n```\n````\n") +
                listOf(":::a\nx\n", ":::a\nx\n:::\n", "::::a\nx\n:::\n", ":::\n", ":::a\n", "::::a\n:::b\nx\n:::\n::::\n")
            assertScales(173, patterns, count = 2_000, times = 4, under = 4.5) { parseNoteeBlocks(it) }
        }
        times(174, "a line twice as long takes less than 2.5 times as long") {
            val patterns = listOf("[a](", ":a[", "**", "{“", "[", "*a ", "`a")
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
        shows(186, "```graph-line T\nx: [1, 2]\ny: courses.total\n```", "Graph(line 'T')[chip«liste attendue, comme [8, 12, 16]»]")
        shows(187, "```graph-line T\nx: [1, 2]\ny: [10, 14\n```", "Graph(line 'T')[chip«#SYNTAX [ jamais fermé»]")
        shows(187, "```graph-line T\nx: [1, 2]\ny: [10, \"a\"]\n```", "Graph(line 'T')[chip«#TYPE a n'est pas un nombre»]")
        shows(188, "```graph-line Vide\n```", "Graph(line 'Vide')[chip«aucune ligne x:» chip«aucune ligne y:»]")
        shows(
            189, "```graph-bar Dépenses\nx: [\"Pâtes\", \"Café\"]\ny: [2.4, 6.5]\n```",
            "Graph(bar 'Dépenses')[c1(0,2.4)(1,6.5) x«Pâtes|Café»]"
        )
        // A plain code block until M5 draws pies
        shows(190, "```graph-pie Parts\ny: [1, 2]\n```", "Code(graph-pie)[y: [1, 2]]")
    }

    // ---- THE LIST IS THE ONE OF THE SPEC ----

    @Test
    fun theTestsAreTheOnesOfTheSpec() {
        assertEquals(File("../docs/notee1/conformance-v1.txt").readText(), listText, "the copy of the list in the resources")
        assertEquals(190, listLines.size)

        // Each test is either one of M1 to M3, written here, or one of a later milestone
        assertEquals(emptySet(), builtCases intersect laterCases.keys)
        assertEquals((1..190).toList(), (builtCases + laterCases.keys).sorted())
        assertEquals(emptySet(), STILL_TO_BUILD - builtCases, "tests of STILL_TO_BUILD that are not built")
        assertTrue(builtCases.containsAll((M2_CASES + M3_CASES).toList()), "M2 and M3 are built")
    }

    // ---- THE TESTS OF M1 TO M3 ----

    @Test
    fun theTestsOfM1ToM3HoldButTheOnesStillToBuild() = runBlocking {
        // The reasons and the hints are the spec's, in French
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val (folder, notes) = app.folder("Folder", "Note" to "# Conformance")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("# Conformance")

            // A test fails at its first part that fails, the next parts are not run
            val failures = mutableMapOf<Int, String>()
            checks.forEach { check ->
                if (check.case in failures) return@forEach
                runCatching { withTimeout(30_000) { check.run() } }.onFailure { failure ->
                    failures[check.case] = "${check.what}: ${failure.message}"
                }
            }

            val failing = failures.keys
            val m1Cases = builtCases - M2_CASES.toSet() - M3_CASES.toSet()
            listOf("M1" to m1Cases, "M2" to M2_CASES.toSet(), "M3" to M3_CASES.toSet()).forEach { (milestone, cases) ->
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

    // The note of section 10, as M1 to M3 show it. What a later milestone reads shows as typed: $,
    // ${…} and the formulas of the cells (M4), the attachments (M6) and ::note (M9). The api fences
    // are code with the hint until M7, and the graphs of a column show a chip until M4
    @Test
    fun theReferenceNoteShowsWhatM1ToM3Read() = runBlocking {
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val (folder, notes) = app.folder("Folder", "Note" to "# Conformance")
            app.ui { app.clickNote(folder, notes[0]) }
            app.waitForEditorText("# Conformance")
            val note = File("../docs/notee1/final-reference-note.md").readText()
            val aListExpected = "chip«liste attendue, comme [8, 12, 16]»"

            assertEquals(
                listOf(
                    "H1[Courses de la semaine]",
                    "H2[Marché du samedi]",
                    "P[Liste pour B[samedi matin], à finir red[avant midi] ; horaires sur L(https://example.com/horaires)[le site du marché].]",
                    "Field[edit 'Budget (€)' budget=80]",
                    "Field[edit 'Courses faites ?' fait=false]",
                    "Field[edit 'Magasin' magasin=marché]",
                    // Its formulas show as typed until M4 computes them
                    "Table(courses 'courses')[Article ¦ Qté: ¦ Prix (€): ¦ Total (€):⏎Pâtes ¦ 2 ¦ 1.20 ¦ =qté * prix⏎" +
                        "Café ¦ 1 ¦ 6.50 ¦ =qté * prix⏎Fruits ¦ 3 ¦ 2.10 ¦ =qté * prix]",
                    // The ::var-hide field shows nothing
                    "P[Sur \$budget €, il reste B[\$reste €], soit \${reste / 3} € par personne.]",
                    "List[0:- [x] Acheter le café | 0:- [ ] Passer au \$magasin]",
                    "Q[Ne jamais faire les courses le ventre vide.]",
                    "HR",
                    "Graph(bar 'Dépenses (€)')[$aListExpected $aListExpected]",
                    "Graph(line 'Températures (°C)')[c1(8,10)(12,14)(16,12)]",
                    "P[![La plage](3f2a9c1e-5b7d-4c1a-9e0f-2a6b8c4d1e93.jpg) ![Le phare](9b1c07d4-2e6f-4a8b-b1c3-5d7e9f0a2b4c.jpg)]",
                    "Code(api|$UNKNOWN_COMPONENT)[GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08" +
                        "&current=temperature_2m&hourly=temperature_2m]",
                    "P[Il fait \$meteo.current.temperature_2m °C à Clermont, au plus \${max(meteo.hourly.temperature_2m)} °C.]",
                    "Graph(line 'Prévisions (°C)')[$aListExpected $aListExpected]",
                    "Code(api|$UNKNOWN_COMPONENT)[GET https://api.github.com/user⏎Authorization: Bearer {{github}}]",
                    "P[J'ai \$gh.public_repos dépôts publics sur GitHub.]",
                    "Code(kotlin)[fun total(qte: Int, prix: Double) = qte * prix]",
                    "Grey[::note[Budget annuel]{annuel=7c9e6679-7425-40de-944b-e07fc1f90ae7}]",
                    "P[Épargne prévue cette année : \$annuel.epargne €.]",
                    "H2[En plus]",
                    "Callout(tip)[Prendre les sacs : il en faut \${ceil(count(courses.article) / 2)}.]",
                    "Field[edit 'Mot pour le marchand' mot=Pas de sac, merci]",
                    // The Total row is its footer, and shows as any other row
                    "Table(sorties 'sorties')[Sortie ¦ Prix:⏎Cinéma ¦ 9,50⏎Musée ¦ 12⏎Concert ¦ ⏎B[Total] ¦ =sum(sorties.prix)]",
                    // Closed: a tap opens it
                    "Details(closed 'Liste dictée et ticket')[P[![Liste dictée](5c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f.m4a)] · " +
                        "P[![Ticket de caisse](a7e2b9c4-1d3f-4e5a-9b6c-7d8e9f0a1b2c.pdf)]]",
                ).joinToString("\n"),
                paneOf(note).shownAll().joinToString("\n")
            )
        } finally {
            Locale.setDefault(locale)
        }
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

    // How many times as long the work takes on longText as on shortText: the best time of a few
    // runs of each, taken in turns, once the JIT has made the code fast for both
    private fun ratioOf(shortText: String, longText: String, work: (String) -> Unit): Double {
        repeat(3) {
            work(shortText)
            work(longText)
        }
        var short = Duration.INFINITE
        var long = Duration.INFINITE
        repeat(11) {
            short = minOf(short, timeOf { work(shortText) })
            long = minOf(long, timeOf { work(longText) })
        }
        return long / short
    }

    // The memory is cleaned up first, so that no run pays for the one before it
    private fun timeOf(work: () -> Unit): Duration {
        System.gc()
        return measureTime(work)
    }

    // A note read as the pane reads it: its parts, then the marks of each
    private fun readAsThePaneDoes(note: String) {
        parseNoteeBlocks(note).forEach { block -> parseNoteeInline(note.substring(block.start, block.end)) }
    }

    // Each pattern repeated count times, then times as many times: the second takes less than under
    // times as long as the first. Both stay small enough for the memory caches of the processor:
    // past them, a longer text is slower to reach and the ratio no longer says how the parser does
    private fun assertScales(case: Int, patterns: List<String>, count: Int, times: Int, under: Double, work: (String) -> Unit) {
        val ratios = patterns.associateWith { pattern ->
            val shortText = pattern.repeat(count)
            val longText = pattern.repeat(count * times)
            // Measured again while it runs over, MAX_MEASURES times in all at most, after a pause
            // each time. Another program on the computer can slow the runs of the long text down
            // for a second or two, and a pattern whose short text takes 0.1 ms has no room for that:
            // the parser, linear, measures 3.6 to 4.6 times as long on its own. A parser that is not
            // linear runs over by far every time: without the cap of 8 containers, 19 to 26 times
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
                else -> emptyList()
            }
            inside.asReversed().forEach { toSee.addFirst(it) }
        }
        return all
    }

    private suspend fun CompositionItem.shown(): String = when (this) {
        is CompositionItem.Title -> "H${uiState.size.ordinal + 1}[${uiState.title.shown()}]"
        is CompositionItem.Divider -> "HR"
        // The key says which part of the note the text is
        is CompositionItem.Text -> when (val kind = key.split(':').getOrNull(1)) {
            "paragraph" -> "P[${text.shown()}]"
            else -> "Text($kind)[${text.shown()}]"
        }
        is CompositionItem.Table -> with(uiState) {
            val named = listOfNotNull(name ?: "?".takeIf { caption != null }, caption?.let { "'${it.shown()}'" }) +
                listOfNotNull(warning?.let { "⚠" + getString(it.text, *it.args.toTypedArray()) })
            val header = columns.map { column ->
                val text = column.header.shown()
                when (column.alignment) {
                    NoteeTableAlignment.None -> text
                    NoteeTableAlignment.Left -> ":$text"
                    NoteeTableAlignment.Center -> ":$text:"
                    NoteeTableAlignment.Right -> "$text:"
                }
            }
            val lines = listOf(header) + rows.map { row -> row.map { it.shown() } }
            "Table${if (named.isEmpty()) "" else named.joinToString(" ", "(", ")")}[${lines.joinToString("⏎") { it.joinToString(" ¦ ") }}]"
        }
        is CompositionItem.Quote -> "Q[${quote.shown()}]"
        is CompositionItem.Callout -> "Callout(${type.name.lowercase()}${title?.let { " '${it.shown()}'" } ?: ""})[${text.shown()}]"
        is CompositionItem.ItemList -> "List[" + uiState.items.joinToString(" | ") { item ->
            val box = when (item.isChecked) { null -> ""; true -> " [x]"; false -> " [ ]" }
            "${item.level}:${item.number ?: "-"}$box ${item.text.shown()}"
        } + "]"
        is CompositionItem.Code -> "Code($language${hint?.let { "|" + getString(it) } ?: ""})[${code.text.shown()}]"
        is CompositionItem.Banner -> "Banner[${getString(text)}]"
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
        is CompositionItem.Graph -> with(uiState) {
            val colors = graphItems.map { it.color }.distinct()
            val series = graphItems.map { series ->
                val label = if (series.label.isEmpty()) "" else "'${series.label}'"
                "c${colors.indexOf(series.color) + 1}$label" +
                    series.xValues.zip(series.yValues).joinToString("") { (x, y) -> "(${x.shown()},${y.shown()})" }
            }
            val labels = listOfNotNull(xLabels?.joinToString("|", "x«", "»"))
            val chipTexts = chips.map { chip -> "chip«${getString(chip.text, *chip.args.toTypedArray())}»" }
            "Graph($graphType '$title')[${(series + labels + chipTexts).joinToString(" ")}]"
        }
    }

    // The text with its styles, each around what it covers: the one that covers more outside
    private fun AnnotatedString.shown(): String {
        class Mark(val start: Int, val end: Int, val name: String)
        val marks = spanStyles.map { Mark(it.start, it.end, it.item.shown()) } +
            getLinkAnnotations(0, length).map { range ->
                val link = range.item
                Mark(range.start, range.end, if (link is LinkAnnotation.Url) "L(${link.url})" else "L?")
            } +
            getStringAnnotations(NOTEE_UNKNOWN_DIRECTIVE_TAG, 0, length).map { Mark(it.start, it.end, "dotted") }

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
