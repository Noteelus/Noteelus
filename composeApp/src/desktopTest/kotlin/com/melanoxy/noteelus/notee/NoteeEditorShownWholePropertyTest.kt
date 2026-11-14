package com.melanoxy.noteelus.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The note as the editor shows it, with everything at once: tables wider than the editor and
// scrolled, rows shown as typed (a tab, an emoji, a CJK character), results after their formulas or
// in their place, identifiers folded. Whatever the note, the width and the scroll, the pads and the
// hidden texts fit together: the editor never falls back to the note as typed, and never fails
class NoteeEditorShownWholePropertyTest {

    private val words = NoteeFoldWords("image", "vidéo", "son", "fichier")

    private fun Random.uuid(): String = buildString {
        for (group in listOf(8, 4, 4, 4, 12)) {
            if (isNotEmpty()) append('-')
            repeat(group) { append("0123456789abcdef"[nextInt(16)]) }
        }
    }

    private fun Random.cell(): String = when (nextInt(9)) {
        0 -> "=a + b"
        1 -> "![photo](${uuid()}.jpg)"
        2 -> "![doc](${uuid()})"
        3 -> "une remarque assez longue pour que la table dépasse"
        4 -> "\t"
        5 -> "😀 fait"
        6 -> "漢字"
        7 -> "\${a + 1} en tout"
        else -> nextInt(1000).toString()
    }

    private fun Random.table(): String {
        val columns = 2 + nextInt(5)
        fun row() = "| " + (0 until columns).joinToString(" | ") { cell() } + " |"
        return (listOf("| " + (0 until columns).joinToString(" | ") { "Col$it" } + " |", "|" + "---|".repeat(columns)) + List(1 + nextInt(4)) { row() }).joinToString("\n")
    }

    private fun Random.note(): String = buildString {
        append("Avant\n\n")
        if (nextBoolean()) append("::note[Projet]{suivi=${uuid()}}\n\n")
        repeat(1 + nextInt(2)) { append(table()).append("\n\nEntre \${a + b} deux ![x](${uuid()}.png)\n\n") }
        append("Après")
    }

    // The results the editor would show for a text: each formula and value, after it or in its
    // place, and each identifier folded
    private fun Random.resultsOf(text: String, way: NoteeResultWay): List<NoteeShownResult> {
        val results = ArrayList<NoteeShownResult>()
        for (fold in noteeFoldsOf(text, { null }, words)) results += NoteeShownResult(fold.start, fold.end, fold.shown, isError = false, isBefore = true, way = NoteeResultWay.Fold)
        for (match in Regex("=a \\+ b|\\$\\{a \\+ [b1]\\}").findAll(text)) {
            val isCell = match.value.startsWith("=")
            val isError = nextInt(5) == 0
            val value = if (isError) "#NOM?" else nextInt(100_000).toString()
            results += if (way == NoteeResultWay.After) NoteeShownResult(match.range.first, match.range.last + 1, " → $value", isError, isBefore = !isCell, way = way)
            else NoteeShownResult(match.range.first, match.range.last + 1, value, isError, isBefore = false, way = if (nextInt(6) == 0) NoteeResultWay.Room else way)
        }
        return results.sortedBy { it.start }
    }

    private fun check(round: String, text: String, columns: Int, results: List<NoteeShownResult>, scroll: Int) {
        val aligner = NoteeTableAligner()
        val view = aligner.viewOf(text, columns, results) { scroll }
        assertEquals(0, aligner.shownAsTyped, "$round: the note is shown as typed, its pads do not fit together, at $columns columns scrolled to $scroll:\n$text")
        val shown = view.shown ?: return
        var last = 0
        for (offset in 0..text.length) {
            val place = shown.toShown(offset)
            assertTrue(place in last..shown.shownLength, "$round: offset $offset is drawn at $place after $last")
            last = place
            assertTrue(shown.toNote(place) in 0..text.length, "$round: place $place")
        }
        // Outside the tables, the results and the folds, a place is its own offset
        for (word in listOf("Avant", "Après")) for (offset in text.indexOf(word)..text.indexOf(word) + word.length) {
            assertEquals(offset, shown.toNote(shown.toShown(offset)), "$round: « $word » at $offset")
        }
        for (table in view.wideTables) assertTrue(table.scroll in 0..table.maxScroll, "$round: scrolled to ${table.scroll} of ${table.maxScroll}")
    }

    @Test
    fun aTabAtTheStartOfAFormulaOfATableCutToTheWidth() {
        val uuid = "9b1c0e52-7d3a-4f61-a2c8-5e0f3b7d9a14"
        val text = "Avant\n\n| Lot | Reste | Photo | Remarque |\n|---|---|---|---|\n| Façade | \t=a + b | ![façade]($uuid.jpg) | une remarque très longue, qui dépasse de loin la largeur de cet éditeur |\n| Toit | =a + b | | zinc |\n\nAprès"
        val random = Random(1)
        for (way in listOf(NoteeResultWay.After, NoteeResultWay.InPlace)) for (columns in 12..120 step 3) for (scroll in listOf(0, 7, 40, 500)) {
            check("$way", text, columns, random.resultsOf(text, way), scroll)
        }
    }

    @Test
    fun everythingAtOnceOnRandomNotes() {
        val random = Random(20261114)
        repeat(400) { round ->
            val text = random.note()
            val way = if (random.nextBoolean()) NoteeResultWay.After else NoteeResultWay.InPlace
            val results = random.resultsOf(text, way)
            repeat(6) { check("round $round", text, 8 + random.nextInt(110), results, random.nextInt(160)) }
        }
    }
}
