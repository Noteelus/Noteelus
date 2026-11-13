package com.melanoxy.noteelus.notee

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.melanoxy.noteelus.ui.components.items.shownAnnotated
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// The way between a note and the text the raw editor shows, its tables lined up, over random notes:
// every case a table is found in, and a sequence of edits made through the places shown, as a click,
// a selection or the caret drawn there gives them. Each result is checked against a way built here
// from the pads alone, character by character
class NoteeEditorTablesPropertyTest {

    // ---- THE WAY, BUILT FROM THE PADS ----

    // The text shown, which of its characters are the note's, and where the caret of each offset of
    // the note is drawn: between the two parts of a pad at it, else just before its character
    private class Reference(val note: String, pads: List<NoteeShownPad>) {
        val shown: String
        val isReal: BooleanArray
        val caretAt = IntArray(note.length + 1)
        private val realBefore: IntArray

        init {
            val padAt = pads.associateBy { it.at }
            val text = StringBuilder()
            val real = ArrayList<Boolean>()
            for (offset in 0..note.length) {
                val pad = padAt[offset]
                if (pad != null) {
                    text.append(pad.before)
                    repeat(pad.before.length) { real += false }
                }
                caretAt[offset] = text.length
                if (pad != null) {
                    text.append(pad.after)
                    repeat(pad.after.length) { real += false }
                }
                if (offset < note.length) {
                    text.append(note[offset])
                    real += true
                }
            }
            shown = text.toString()
            isReal = real.toBooleanArray()
            realBefore = IntArray(shown.length + 1)
            for (at in shown.indices) realBefore[at + 1] = realBefore[at] + if (isReal[at]) 1 else 0
        }

        // The offset of the note a place shown stands for: the note's characters before it. In a pad
        // that is the point the pad is at, so a click there lands beside its cell's text
        fun toNote(place: Int) = realBefore[place]
    }

    // The pads of the tables of a note that fit in the columns, as the editor finds and lines them up
    private fun padsOf(note: String, columns: Int): List<NoteeShownPad> = buildList {
        for (table in noteeEditorTablesOf(note)) {
            val aligned = noteeAlignedTableOf(note.substring(table.start, table.end)) ?: continue
            if (aligned.width > columns) continue
            for (pad in aligned.pads) add(NoteeShownPad(table.start + pad.at, pad.before, pad.after))
        }
    }

    private fun check(round: String, note: String, columns: Int, shown: NoteeShownText?) {
        val pads = padsOf(note, columns)
        val reference = Reference(note, pads)
        val padPoints = pads.map { it.at }.toSet()
        if (shown == null) {
            assertEquals(note, reference.shown, "$round: nothing padded, but the pads say\n${reference.shown}")
            return
        }
        assertEquals(note, shown.note, round)
        assertEquals(reference.shown, shown.text, "$round: the text shown")
        // No character of the note hidden or moved: the text shown without its pads is the note,
        // and a pad is spaces or dashes
        assertEquals(note, shown.text.filterIndexed { at, _ -> reference.isReal[at] }, round)
        for (at in shown.text.indices) {
            if (!reference.isReal[at] && shown.text[at] != ' ' && shown.text[at] != '-') fail("$round: a pad holds « ${shown.text[at]} » at $at")
        }
        // Every offset of the note: drawn where the pads say, and back exactly
        for (offset in 0..note.length) {
            val at = shown.toShown(offset)
            if (at != reference.caretAt[offset]) fail("$round: offset $offset is drawn at $at, not ${reference.caretAt[offset]}\n${shown.text}")
            if (shown.toNote(at) != offset) fail("$round: offset $offset does not come back from $at")
            if (shown.hasPadAt(offset) != offset in padPoints) fail("$round: a pad at $offset is ${shown.hasPadAt(offset)}")
            // A colour or a mark of one character covers that character and no pad
            if (offset < note.length) {
                val start = shown.startToShown(offset)
                val end = shown.endToShown(offset + 1)
                assertTrue(start < end && end - start <= shown.shownLength, "$round: the character $offset is shown from $start to $end")
                assertEquals(note[offset], shown.text[start], "$round: the character $offset")
                for (inside in start + 1 until end) if (reference.isReal[inside]) fail("$round: the mark of $offset takes in the character at $inside")
            }
        }
        // Every place shown: an offset of the note, the one of the characters before it, so beside the
        // same cell's text, and never between a \r and its \n
        for (place in 0..shown.shownLength) {
            val offset = shown.toNote(place)
            if (offset != reference.toNote(place)) fail("$round: place $place goes back to $offset, not ${reference.toNote(place)}\n${shown.text}")
        }
        for (offset in note.indices) if (note[offset] == '\n' && offset > 0 && note[offset - 1] == '\r' && shown.hasPadAt(offset)) fail("$round: a pad between \\r and \\n at $offset")
    }

    // ---- RANDOM NOTES ----

    private val words = listOf(
        "Loyer", "a", "Prix (€)", "372,40", "café", "élève", "Œuf", "ü", "x \\| y", "`p|q`", "漢字", "日本語の", "👍", "🇫🇷", "👍🏽",
        "❤️", "é", "=sum(t.prix)", "**gras**", "{bg=green}", "", "a b", "1 000", "—", "«a»", " x", "-", "--", ":",
    )

    private fun Random.cell(): String {
        val text = (0 until nextInt(0, 3)).joinToString(" ") { words.random(this) }
        return " ".repeat(nextInt(0, 3)) + text + " ".repeat(nextInt(0, 3))
    }

    private fun Random.delimiter(): String {
        val dashes = "-".repeat(nextInt(1, 6))
        val mark = when (nextInt(5)) {
            0 -> dashes
            1 -> ":$dashes"
            2 -> "$dashes:"
            3 -> ":$dashes:"
            else -> "—".repeat(nextInt(1, 3))
        }
        return " ".repeat(nextInt(0, 2)) + mark + " ".repeat(nextInt(0, 2))
    }

    private fun Random.table(eol: String): String {
        val columns = nextInt(1, 6)
        fun row(count: Int) = "|" + (0 until count).joinToString("|") { cell() } + "|"
        val lines = mutableListOf(row(columns), "|" + (0 until columns).joinToString("|") { delimiter() } + "|")
        repeat(nextInt(0, 6)) {
            lines += when (nextInt(8)) {
                0 -> row(nextInt(1, columns + 1)) // a short row
                1 -> row(columns + nextInt(1, 3)) // a long row
                else -> row(columns)
            }
        }
        // A table being typed: its last line cut anywhere
        if (nextInt(4) == 0) {
            val last = lines.removeAt(lines.lastIndex)
            lines += last.substring(0, nextInt(1, last.length + 1))
        }
        return lines.joinToString(eol)
    }

    private val prose = listOf(
        "# Budget", "Texte avant", "- un item | avec un pipe", "> une citation", "Table: le budget", "", "```", "a | b", "::var[n]{n=1}",
        "Courses de la semaine, au marché.", "| une ligne seule", ":::",
    )

    private fun Random.note(): String {
        val eol = if (nextInt(4) == 0) "\r\n" else "\n"
        val parts = mutableListOf<String>()
        val blocks = nextInt(1, 5)
        repeat(blocks) { index ->
            // A table at the very start or the very end: no text around it there
            if (index > 0 || nextInt(3) != 0) repeat(nextInt(0, 3)) { parts += prose.random(this) }
            when (nextInt(6)) {
                0 -> parts += ":::details[Section]$eol${table(eol)}$eol:::" // in a section
                1 -> parts += "${table(eol)}$eol$eol${table(eol)}" // two tables, a blank line between
                2 -> parts += "${table(eol)}${eol}Table: suite$eol${table(eol)}" // two tables, a caption between
                3 -> parts += "```$eol${table(eol)}$eol```" // in code
                else -> parts += table(eol)
            }
        }
        if (nextInt(3) != 0) repeat(nextInt(1, 3)) { parts += prose.random(this) }
        return parts.joinToString(eol)
    }

    @Test
    fun theWayBetweenANoteAndItsTablesShownIsExactOnRandomNotes() {
        val random = Random(2026_11_12)
        var padded = 0
        repeat(3_000) { round ->
            val note = random.note()
            val columns = if (random.nextInt(4) == 0) random.nextInt(4, 40) else 1_000
            val shown = NoteeTableAligner().shownOf(note, columns)
            check("round $round", note, columns, shown)
            if (shown != null) padded++
        }
        assertTrue(padded > 2_000, "only $padded notes padded")
    }

    // ---- EDITS MADE THROUGH THE PLACES SHOWN ----

    // A click, a selection or the caret drawn at a place shown; the note changed there as the field
    // changes it, at the offset of the note the place stands for. After each edit the note is the one
    // the same edit gives at that offset, the way is exact again, and the caret is drawn just after
    // what was typed or where the text was taken out, beside it with no pad between
    @Test
    fun editsMadeThroughThePlacesShownChangeTheNoteAtTheirOffsets() {
        val random = Random(1_111)
        val typed = listOf("x", " ", "|", "\\|", "é", "漢", "👍", "-", ":", "\n", "\r\n", "a|b\n| c", "| d |\n", "  ")
        var edits = 0
        repeat(1_500) { round ->
            var note = random.note()
            val aligner = NoteeTableAligner()
            repeat(20) { step ->
                val shown = aligner.shownOf(note, 1_000) ?: NoteeShownText(note, emptyList())
                val reference = Reference(note, padsOf(note, 1_000))
                val name = "round $round, step $step"
                // A place shown, in a table more often than not
                val tables = noteeEditorTablesOf(note)
                val place = if (tables.isNotEmpty() && random.nextInt(4) != 0) {
                    val table = tables.random(random)
                    random.nextInt(shown.toShown(table.start), shown.toShown(table.end) + 1)
                } else {
                    random.nextInt(0, shown.shownLength + 1)
                }
                val at = shown.toNote(place)
                assertEquals(reference.toNote(place), at, "$name: the place $place")
                val before = note
                val caret: Int
                val inserted: String
                when (random.nextInt(5)) {
                    0, 1 -> { // a letter or a paste at the caret
                        inserted = typed.random(random)
                        note = note.substring(0, at) + inserted + note.substring(at)
                        caret = at + inserted.length
                    }
                    2 -> { // ⌫
                        inserted = ""
                        val from = (at - 1).coerceAtLeast(0)
                        note = note.removeRange(from, at)
                        caret = from
                    }
                    3 -> { // ⌦
                        inserted = ""
                        note = note.removeRange(at, (at + 1).coerceAtMost(note.length))
                        caret = at
                    }
                    else -> { // a selection dragged between two places shown, replaced by what is typed
                        val other = random.nextInt(0, shown.shownLength + 1)
                        val start = minOf(at, shown.toNote(other))
                        val end = maxOf(at, shown.toNote(other))
                        assertEquals(before.substring(start, end), before.substring(reference.toNote(minOf(place, other)), reference.toNote(maxOf(place, other))), name)
                        inserted = typed.random(random)
                        note = note.substring(0, start) + inserted + note.substring(end)
                        caret = start + inserted.length
                    }
                }
                edits++
                val after = aligner.shownOf(note, 1_000)
                check(name, note, 1_000, after)
                val shownAfter = after ?: NoteeShownText(note, emptyList())
                // The caret drawn just after the last character typed, or after what is left before
                // the text taken out: only what lines its cell up stands between them, the spaces of a
                // cell lined up on the right or of one still empty, or the dashes of a |---| line
                if (caret > 0) {
                    val drawn = shownAfter.toShown(caret)
                    val beside = shownAfter.endToShown(caret)
                    assertEquals(note[caret - 1], shownAfter.text[beside - 1], "$name: the character before the caret")
                    for (inPad in beside until drawn) if (shownAfter.text[inPad] != ' ' && shownAfter.text[inPad] != '-') fail("$name: « ${shownAfter.text[inPad]} » between the caret and its character")
                    if (inserted.isNotEmpty() && !inserted.last().isWhitespace() && inserted.last() !in "|-—" && drawn != beside) {
                        fail("$name: after « $inserted » the caret is drawn ${drawn - beside} columns away from it\n${shownAfter.text}")
                    }
                }
            }
        }
        assertTrue(edits >= 30_000)
    }

    // ---- THE COST OF A KEY ----

    // A note of 300 lines and three tables: a key in its text lines up no table again, a key in a
    // table lines up that one alone. What a key costs, the note's colours carried onto the text shown
    // with it, is printed
    @Test
    fun aKeyInALongNoteLinesUpOnlyTheTableItIsIn() {
        val table = "| Poste | Prévu | Dépensé |\n|---|---:|---:|\n| Loyer | 950 | 950 |\n| Alimentation | 400 | 372,40 |"
        val lines = (1..300).map { "Ligne $it de la note, avec des mots et un peu de texte autour." }.toMutableList()
        for (at in listOf(50, 150, 250)) lines[at] = table.replace("Loyer", "Loyer $at")
        var note = lines.joinToString("\n")
        val aligner = NoteeTableAligner()
        fun coloured(text: String) = AnnotatedString.Builder(text).apply {
            var at = 0
            while (at + 5 < text.length) {
                addStyle(SpanStyle(color = Color.Red), at, at + 5)
                at += 11
            }
        }.toAnnotatedString()
        aligner.shownOf(note, 200)
        assertEquals(3, aligner.linedUp)
        val times = mutableListOf<Long>()
        fun type(at: Int, letters: String) {
            var place = at
            for (letter in letters) {
                note = note.substring(0, place) + letter + note.substring(place)
                place++
                val text = coloured(note)
                val start = System.nanoTime()
                val shown = aligner.shownOf(note, 200)!!
                shownAnnotated(text, shown)
                times += System.nanoTime() - start
            }
        }
        // In the text: no table lined up again
        type(note.indexOf("Ligne 100 ") + 6, "et encore des mots")
        assertEquals(3, aligner.linedUp)
        // In the second table: that one, once a key
        val cell = note.indexOf("Alimentation", note.indexOf("Ligne 150")) + "Alimentation".length
        type(cell, "abcdef")
        assertEquals(3 + 6, aligner.linedUp)
        times.sort()
        println("A key in a note of ${note.length} characters, three tables: ${times[times.size / 2] / 1_000} µs at the median, ${times[times.size * 9 / 10] / 1_000} µs at the 90th percentile")
    }
}
