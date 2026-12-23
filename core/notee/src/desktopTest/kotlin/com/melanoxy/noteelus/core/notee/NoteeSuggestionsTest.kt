package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.notee.code.utils.highlightNotee
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the raw editor offers at its caret: each trigger with a note that defines the names, the
// filtering, what a choice writes and where it leaves the caret, and nothing in prose
class NoteeSuggestionsTest {

    // The caret of each text below is where ‸ is
    private val note = """
        Table: courses
        | Article | Qté | Prix | Total |
        |---------|-----|------|-------|
        | Pâtes   | 2   | 1,20 | ‸     |

        ::var[Budget]{budget=80}
        ::var-hide{notes=${'$'}{[8, 12, 16]}}
        ::note[Budget annuel]{annuel=0f8fad5b-d9cb-469f-a165-70867728950e}

        ```api meteo
        GET https://api.exemple.fr/meteo
        ```
    """.trimIndent()

    // The same note with nothing typed in its cell
    private val noteAlone = note.replace("‸", "")

    private val languages = listOf("kotlin", "python")

    // The names of the note, with an answer of its api and a linked note that defines two names
    private fun namesOf(text: String): List<NoteeDefinedName> {
        val answer = (readNoteeJson("""{"current": {"t": 12}, "ville": "Paris", "pluie en mm": 2}""") as NoteeJsonResult.Value).data
        val linked = noteeLinkedValuesOf(parseNoteeBlocks("::var{epargne=100}\n\nTable: depenses\n| Mois | Total |\n|---|---|\n| mai | 3 |"), "annuel")
        return noteeValuesOf(
            parseNoteeBlocks(text),
            linkedOf = { NoteeLinked.Found(2, "Budget annuel", isTrashed = false, values = linked) },
            answerOf = { name -> answer.takeIf { name == "meteo" } },
        ).definedNames()
    }

    // The list where ‸ is in the note, once what is typed replaces it
    private fun at(typed: String, inNote: String = note): NoteeSuggestions? {
        val text = inNote.replace("‸", typed)
        val caret = text.indexOf('‸')
        val clean = text.removeRange(caret, caret + 1)
        val trigger = noteeSuggestionTriggerAt(clean, caret) ?: return null
        return noteeSuggestionsOf(trigger, namesOf(clean), languages)
    }

    private fun labels(typed: String, inNote: String = note) = at(typed, inNote)?.choices?.map { it.label }

    // A line of its own, at the end of the note
    private fun line(typed: String) = labels(typed, "$noteAlone\n\n‸")

    @Test
    fun anEqualsInACellOffersTheColumnsOfItsRowTheNamesOfTheNoteAndTheFunctions() {
        val choices = labels("=‸")!!
        assertEquals(listOf("article", "qté", "prix", "total", "courses", "budget", "notes", "annuel", "meteo"), choices.take(9))
        assertEquals(NoteeFunction.entries.map { it.name.lowercase() }, choices.drop(9))
        assertEquals(listOf("sum"), labels("=s‸"))
        assertEquals(listOf("qté"), labels("=prix * q‸"))
        // In any case, and the names keep how they are written
        assertEquals(listOf("budget"), labels("=BU‸"))
    }

    @Test
    fun aFunctionShowsItsArgumentsAndLeavesTheCaretBetweenItsParentheses() {
        val list = at("=su‸")!!
        val sum = list.choices.single()
        assertEquals(NoteeFunction.Sum, sum.function)
        val text = note.replace("‸", "=su")
        val caret = text.indexOf("=su") + 3
        val (taken, newCaret) = list.taken(sum, text, caret, caret)!!
        assertEquals(note.replace("‸", "=sum()"), taken)
        assertEquals(text.indexOf("=su") + 5, newCaret)
        // Then the names of the note, inside the parentheses
        assertEquals("courses", at("=sum(‸")!!.choices[4].label)
    }

    @Test
    fun aChoiceNeverWritesOverATextThatChanged() {
        val list = at("=su‸")!!
        val text = note.replace("‸", "=sx")
        val caret = text.indexOf("=sx") + 3
        assertNull(list.taken(list.choices.single(), text, caret, caret))
        assertNull(list.taken(list.choices.single(), note.replace("‸", "=su"), caret - 1, caret - 1))
    }

    @Test
    fun aPointOffersWhatIsOneLevelDown() {
        assertEquals(listOf("article", "qté", "prix", "total"), labels("=sum(courses.‸"))
        assertEquals(listOf("total"), labels("=sum(courses.t‸"))
        // An api's last answer, its keys a formula can write after a point
        assertEquals(listOf("current", "ville"), labels("=meteo.‸"))
        // A linked note's fields and tables, never its apis
        assertEquals(listOf("epargne", "depenses"), labels("=annuel.‸"))
        // Two levels down is not offered
        assertNull(labels("=meteo.current.‸"))
        assertNull(labels("=inconnu.‸"))
    }

    @Test
    fun aComputationInATextOffersTheSameNames() {
        assertEquals(listOf("budget"), line("Reste ${'$'}{bu‸"))
        assertEquals(listOf("sum"), line("Reste ${'$'}{budget - s‸"))
        assertEquals(listOf("total"), line("Reste ${'$'}{budget - sum(courses.to‸"))
        // A text in quotes holds no names
        assertNull(line("${'$'}{upper(\"bu‸"))
        // With nothing typed, only right after the trigger, a ( or a comma: never after a space
        assertNull(line("Reste ${'$'}{budget ‸"))
        assertNull(labels("=prix ‸"))
        assertEquals("courses", line("Reste ${'$'}{sum(budget, ‸")?.first())
        // In the code of another language ${'$'}{…} is code, in an api's request it computes
        assertNull(labels("val s = \"${'$'}{bu‸", "$noteAlone\n\n```js\n‸\n```"))
        assertEquals(listOf("budget"), labels("?max=${'$'}{bu‸", "$noteAlone\n\n```api prix\nGET https://exemple.fr\n‸\n```"))
    }

    @Test
    fun aDollarOffersTheFieldsAndValuesOfTheNote() {
        assertEquals(listOf("budget"), line("Il reste ${'$'}bu‸"))
        assertEquals(listOf("current", "ville"), line("Il fait ${'$'}meteo.‸"))
        assertEquals(listOf("epargne"), line("Épargne ${'$'}annuel.e‸"))
        // A $ alone, a price and an escaped $ stay prose
        assertNull(line("payé 5 ${'$'}‸"))
        assertNull(line("payé ${'$'}5‸"))
        assertNull(line("payé 5${'$'}b‸"))
        assertNull(line("\\${'$'}bu‸"))
    }

    @Test
    fun twoColonsAtTheStartOfALineOfferTheDirectives() {
        val all = line("::‸")!!
        assertEquals("var", all.first())
        assertTrue("var-ro-num" in all && "var-hide" in all && "var-edit-choice" in all && "var-num" in all)
        assertEquals("note", all.last())
        assertEquals(listOf("var-ro", "var-ro-str", "var-ro-num", "var-ro-int", "var-ro-bool", "var-ro-choice"), line("::var-r‸"))
        val note = at("::no‸", "‸")!!
        assertEquals("::note[]{}" to 7, note.taken(note.choices.single(), "::no", 4, 4))
        assertEquals(listOf("details", "webclip"), line(":::‸"))
    }

    @Test
    fun threeBackticksOfferTheBlocksOfNoteeThenTheLanguages() {
        assertEquals(listOf("graph-bar", "graph-line", "graph-pie", "map-3d", "map-2d", "board", "api", "kotlin", "python"), line("```‸"))
        assertEquals(listOf("graph-bar", "graph-line", "graph-pie"), line("```gr‸"))
        assertEquals(listOf("map-3d", "map-2d"), line("```ma‸"))
        val graph = at("```graph-b‸", "‸")!!
        assertEquals("```graph-bar " to 13, graph.taken(graph.choices.single(), "```graph-b", 10, 10))
        // The ``` that closes a block has nothing to choose
        assertNull(labels("```kotlin\nval a = 1\n```‸", "‸"))
        assertNull(labels("```‸", "```kotlin\nval a = 1\n‸\n```"))
    }

    @Test
    fun aColonInATextOffersTheColoursAndHighlights() {
        assertEquals(listOf("red"), line("un mot :r‸"))
        assertEquals(listOf("hl"), line("(:h‸"))
        val red = at("un :re‸", "‸")!!
        assertEquals("un :red[]" to 8, red.taken(red.choices.single(), "un :re", 6, 6))
    }

    @Test
    fun aCalloutOffersItsTypes() {
        assertEquals(listOf("tip"), line("> [!t‸"))
        assertEquals(NoteeCalloutType.entries.map { it.name.lowercase() }, line("> [!‸"))
        val tip = at("> [!ti‸", "‸")!!
        assertEquals("> [!tip]" to 8, tip.taken(tip.choices.single(), "> [!ti", 6, 6))
    }

    @Test
    fun theBracesOfAConstructOfferTheKeysItKnows() {
        assertEquals(listOf("w", "align", "crop", "rot", "ratio"), line("![Reçu](a7e2.jpg){‸"))
        // Those already written are not offered again, nor anything while a value is typed
        assertEquals(listOf("align", "crop", "rot", "ratio"), line("![Reçu](a7e2.jpg){w=60% ‸"))
        assertNull(line("![Reçu](a7e2.jpg){w=6‸"))
        // A video reads only w and align, a sound or a file no key at all
        assertEquals(listOf("w", "align"), line("![Film](v.MOV){‸"))
        assertNull(line("![Son](s.mp3){‸"))
        assertNull(line("![Doc](d.pdf){‸"))
        assertEquals(listOf("open"), line(":::details[Titre]{‸"))
        // A field's first key is its own name: a setting comes after it
        assertNull(line("::var[Magasin]{‸"))
        assertEquals(listOf("options"), line("::var[Magasin]{magasin=marché ‸"))
        val w = at("![a](b.jpg){‸", "‸")!!
        assertEquals("![a](b.jpg){w=" to 14, w.taken(w.choices.first(), "![a](b.jpg){", 12, 12))
    }

    @Test
    fun anAxisOfAGraphOffersTheColumnsAndTheLists() {
        val graph = "$noteAlone\n\n```graph-bar Dépenses\n‸\n```"
        assertEquals(
            listOf("courses.article", "courses.qté", "courses.prix", "courses.total", "notes", "meteo", "meteo.current", "meteo.ville"),
            labels("x: ‸", graph),
        )
        assertEquals(listOf("courses.total"), labels("y: courses.t‸", graph))
        // While the graph is written, before its closing ```
        assertEquals(listOf("courses.total"), labels("y: courses.t‸", "$noteAlone\n\n```graph-bar Dépenses\n‸"))
        // The same line outside a graph is prose
        assertNull(line("x: cou‸"))
    }

    @Test
    fun nothingOpensInProseNorInTheCodeOfALanguage() {
        val prose = "Le rendez-vous est à 10:30, prix 5 $ ou 5$. Voici : une liste, https://exemple.fr/a?b=1 et C# :)\n" +
            "- une tâche : appeler\n> Une citation: rien\n1. Un point\n**gras** *italique* `code \$x :red`\n" +
            "```js\nval s = \"\$name \${budget}\"\nx: courses\n```\n| a | b |\n|---|---|\n| texte | 2 |\n"
        val text = "$noteAlone\n\n$prose"
        val from = text.length - prose.length
        val names = namesOf(text)
        for (caret in from..text.length) {
            val trigger = noteeSuggestionTriggerAt(text, caret)
            val list = trigger?.let { noteeSuggestionsOf(it, names, languages) }
            assertNull(list, "nothing opens at ${text.substring(from, caret).takeLast(20)}‸")
        }
    }

    @Test
    fun aWordAlreadyTypedInFullOpensNothing() {
        assertNull(labels("=budget‸"))
        assertNull(line("```kotlin‸"))
        assertNull(line("> [!tip‸"))
        // In the middle of a word, a choice would leave half of it behind
        val text = "Il reste \$bu dget"
        assertNull(noteeSuggestionTriggerAt(text.replace(" dget", "dget"), text.indexOf("bu") + 2))
    }

    // The trigger is read on each key of the editor. With the list closed it reads the caret's line
    // only: on a note of 2,000 lines, reading it at a key is far below colouring the note once
    @Test
    fun readingTheTriggerCostsNothingNextToTheColouring() {
        val prose = (1..2000).joinToString("\n") { "Ligne $it : du texte, avec 10:30, 5 $ et un mot de plus." }
        val colors = lightNoteeColors()
        val theme = codeThemeOf(colors)
        fun medianNanos(runs: Int, block: () -> Unit): Long {
            repeat(20) { block() }
            return (1..runs).map { val start = System.nanoTime(); block(); System.nanoTime() - start }.sorted()[runs / 2]
        }
        val carets = (0 until 100).map { prose.length * it / 100 }
        var i = 0
        val trigger = medianNanos(100) { noteeSuggestionTriggerAt(prose, carets[i++ % carets.size]) }
        val colouring = medianNanos(30) { highlightNotee(prose, colors, theme) }
        assertTrue(trigger * 50 < colouring, "a key reads its trigger in ${trigger / 1000} µs, the colouring takes ${colouring / 1000} µs")
    }
}
