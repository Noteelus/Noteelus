package com.melanoxy.noteelus.notee

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.melanoxy.noteelus.core.notee.NOTEE_SCROLL_MARGIN
import com.melanoxy.noteelus.core.notee.NoteeEditorShown
import com.melanoxy.noteelus.core.notee.NoteeShownPad
import com.melanoxy.noteelus.core.notee.NoteeShownText
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.NoteeWideTable
import com.melanoxy.noteelus.core.notee.noteeAlignedTableOf
import com.melanoxy.noteelus.core.notee.noteeClusterLength
import com.melanoxy.noteelus.core.notee.noteeDisplayWidth
import com.melanoxy.noteelus.core.notee.noteeEditorTablesOf
import com.melanoxy.noteelus.core.notee.noteeScrollToShow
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

    // A table wider than the editor, cut to the columns from scroll to scroll + columns: its lines and
    // its pads lined up, in the note's offsets
    private class Window(val start: Int, val end: Int, val pads: Map<Int, NoteeShownPad>, val scroll: Int, val columns: Int)

    // The text shown, which of its characters are the note's, and where the caret of each offset of
    // the note is drawn: between the two parts of a pad at it, else just before its character. A line
    // of a table cut to the editor's width shows the characters whose columns are all in the window,
    // a wide one cut by an edge as spaces; the caret at an offset cut off is drawn at the cut
    private class Reference(val note: String, pads: List<NoteeShownPad>, windows: List<Window> = emptyList()) {
        val shown: String
        val isReal: BooleanArray
        val caretAt = IntArray(note.length + 1)
        val isHidden = BooleanArray(note.length)
        // The offsets a pad shows at, a part of one or the spaces of a wide character cut
        val padPoints = HashSet<Int>()
        // The offsets a click at their place does not give back: one cut off, which the cut's edge
        // stands for, and the end of a line cut on the right
        val landsElsewhere = HashSet<Int>()
        // The offset of the note each place stands for: the note's characters before it
        private val noteBefore: IntArray

        // A character of a line, of the note or of a pad, or the caret's place at an offset
        private class Piece(val text: String, val isReal: Boolean, val at: Int, val isBefore: Boolean, val isCaret: Boolean, val column: Int, val width: Int)

        init {
            val padAt = pads.associateBy { it.at }
            val text = StringBuilder()
            val real = ArrayList<Boolean>()
            val before = arrayListOf(0)
            // Characters shown: each place after one stands for after, or for the next offset of the
            // note after a character of the note
            fun append(chars: String, isRealChars: Boolean, after: Int) {
                chars.forEachIndexed { index, char ->
                    text.append(char)
                    real += isRealChars
                    before += if (isRealChars) after - chars.length + index + 1 else after
                }
            }
            // One line of a table cut to the width, from start to end
            fun windowLine(window: Window, start: Int, end: Int) {
                val pieces = ArrayList<Piece>()
                var column = 0
                var at = start
                while (true) {
                    val pad = window.pads[at]
                    fun padPart(part: String, isBefore: Boolean) {
                        var index = 0
                        while (index < part.length) {
                            val length = noteeClusterLength(part, index)
                            val width = noteeDisplayWidth(part, index, index + length) ?: 1
                            pieces += Piece(part.substring(index, index + length), false, at, isBefore, false, column, width)
                            column += width
                            index += length
                        }
                    }
                    if (pad != null) padPart(pad.before, true)
                    pieces += Piece("", false, at, false, true, column, 0)
                    if (pad != null) padPart(pad.after, false)
                    if (at >= end) break
                    val length = noteeClusterLength(note, at, end)
                    val width = noteeDisplayWidth(note, at, at + length) ?: 1
                    pieces += Piece(note.substring(at, at + length), true, at, false, false, column, width)
                    column += width
                    at += length
                }
                val first = window.scroll
                val last = window.scroll + window.columns
                fun isShown(piece: Piece) = !piece.isCaret && if (piece.width == 0) piece.column > first && piece.column <= last else piece.column >= first && piece.column + piece.width <= last
                val chars = pieces.filter { !it.isCaret }
                val firstShown = chars.indexOfFirst(::isShown)
                val lastShown = chars.indexOfLast(::isShown)
                val lineStart = text.length
                if (firstShown < 0) {
                    for (at in start until end) {
                        isHidden[at] = true
                        caretAt[at] = lineStart
                        landsElsewhere += at
                    }
                    before[lineStart] = end
                    return
                }
                val leftEnd = chars.subList(0, firstShown).lastOrNull { it.isReal }?.let { it.at + it.text.length } ?: start
                val rightStart = chars.subList(lastShown + 1, chars.size).firstOrNull { it.isReal }?.at ?: end
                for (at in start until leftEnd) {
                    isHidden[at] = true
                    caretAt[at] = lineStart
                    landsElsewhere += at
                }
                for (at in rightStart until end) isHidden[at] = true
                for (at in rightStart + 1..end) if (rightStart < end) landsElsewhere += at
                if (leftEnd > start) before[lineStart] = leftEnd
                val firstPiece = chars[firstShown]
                val lastPiece = chars[lastShown]
                val leftCut = chars.getOrNull(firstShown - 1)?.takeIf { it.width > 0 && it.column < first && it.column + it.width > first }
                val rightCut = chars.getOrNull(lastShown + 1)?.takeIf { it.width > 0 && it.column < last && it.column + it.width > last }
                // The spaces of a cut character go into the pad of the character next to them: in
                // its part before the caret, or after it when that part is the one shown
                val leftSpacesBeforeCaret = firstPiece.isReal || firstPiece.isBefore
                val firstIndex = pieces.indexOf(firstPiece)
                val lastIndex = pieces.indexOf(lastPiece)
                for (index in 0 until firstIndex) {
                    val piece = pieces[index]
                    if (piece.isCaret && !(leftSpacesBeforeCaret && piece.at == firstPiece.at)) caretAt[piece.at] = lineStart
                }
                if (leftCut != null) {
                    append(" ".repeat(leftCut.column + leftCut.width - first), false, firstPiece.at)
                    padPoints += firstPiece.at
                }
                for (index in 0 until firstIndex) {
                    val piece = pieces[index]
                    if (piece.isCaret && leftSpacesBeforeCaret && piece.at == firstPiece.at) caretAt[piece.at] = text.length
                }
                for (index in firstIndex..lastIndex) {
                    val piece = pieces[index]
                    when {
                        piece.isCaret -> caretAt[piece.at] = text.length
                        !isShown(piece) -> {}
                        piece.isReal -> {
                            // The offsets inside a character drawn as one, as an emoji and its tone
                            for (inside in 1 until piece.text.length) caretAt[piece.at + inside] = text.length + inside
                            append(piece.text, true, piece.at + piece.text.length)
                        }
                        else -> {
                            append(piece.text, false, piece.at)
                            padPoints += piece.at
                        }
                    }
                }
                val beforeRightSpaces = text.length
                val rightAt = if (lastPiece.isReal) lastPiece.at + lastPiece.text.length else lastPiece.at
                if (rightCut != null) {
                    append(" ".repeat(last - rightCut.column), false, rightAt)
                    padPoints += rightAt
                }
                for (at in rightStart + 1 until end) caretAt[at] = text.length
                for (index in lastIndex + 1 until pieces.size) {
                    val piece = pieces[index]
                    if (piece.isCaret) caretAt[piece.at] = if (lastPiece.isReal && piece.at == rightAt) beforeRightSpaces else text.length
                }
            }

            var offset = 0
            while (offset <= note.length) {
                val window = windows.firstOrNull { offset >= it.start && offset < it.end }
                if (window != null) {
                    var end = offset
                    while (end < note.length && note[end] != '\n' && note[end] != '\r') end++
                    windowLine(window, offset, minOf(end, window.end))
                    offset = minOf(end, window.end)
                    // The line's end is drawn after it
                    if (offset == window.end) {
                        caretAt[offset] = text.length
                        if (offset < note.length) append(note[offset].toString(), true, offset + 1)
                        offset++
                        continue
                    }
                    caretAt[offset] = text.length
                    append(note[offset].toString(), true, offset + 1)
                    offset++
                    continue
                }
                val pad = padAt[offset]
                if (pad != null) {
                    append(pad.before, false, offset)
                    padPoints += offset
                }
                caretAt[offset] = text.length
                if (pad != null) append(pad.after, false, offset)
                if (offset < note.length) append(note[offset].toString(), true, offset + 1)
                offset++
            }
            shown = text.toString()
            isReal = real.toBooleanArray()
            noteBefore = before.toIntArray()
        }

        // The offset of the note a place shown stands for: the note's characters before it. In a pad
        // that is the point the pad is at, so a click there lands beside its cell's text; at a cut,
        // the edge of what is shown
        fun toNote(place: Int) = noteBefore[place]
    }

    // The pads of the tables of a note that fit in the columns, as the editor finds and lines them
    // up, and the tables that do not, cut at the columns the editor scrolled them to
    private fun padsOf(note: String, columns: Int, wide: List<NoteeWideTable> = emptyList()): Pair<List<NoteeShownPad>, List<Window>> {
        val pads = ArrayList<NoteeShownPad>()
        val windows = ArrayList<Window>()
        for (table in noteeEditorTablesOf(note)) {
            val aligned = noteeAlignedTableOf(note.substring(table.start, table.end)) ?: continue
            val shifted = aligned.pads.map { NoteeShownPad(table.start + it.at, it.before, it.after) }
            if (aligned.width > columns) {
                val cut = wide.single { it.start == table.start }
                windows += Window(table.start, table.end, shifted.associateBy { it.at }, cut.scroll, columns)
            } else pads += shifted
        }
        return pads to windows
    }

    private fun check(round: String, note: String, columns: Int, view: NoteeEditorShown) {
        val shown = view.shown
        val (pads, windows) = padsOf(note, columns, view.wideTables)
        val reference = Reference(note, pads, windows)
        if (shown == null) {
            assertEquals(note, reference.shown, "$round: nothing padded, but the pads say\n${reference.shown}")
            return
        }
        assertEquals(note, shown.note, round)
        assertEquals(reference.shown, shown.text, "$round: the text shown")
        // No character of the note moved, none hidden but those cut off: the text shown without its
        // pads is the note without them, and a pad is spaces or dashes
        assertEquals(note.filterIndexed { at, _ -> !reference.isHidden[at] }, shown.text.filterIndexed { at, _ -> reference.isReal[at] }, round)
        for (at in shown.text.indices) {
            if (!reference.isReal[at] && shown.text[at] != ' ' && shown.text[at] != '-') fail("$round: a pad holds « ${shown.text[at]} » at $at")
        }
        // Every offset of the note: drawn where the pads say, and back exactly when it is shown
        for (offset in 0..note.length) {
            val at = shown.toShown(offset)
            if (at != reference.caretAt[offset]) fail("$round: offset $offset is drawn at $at, not ${reference.caretAt[offset]}\n${shown.text}")
            if (offset !in reference.landsElsewhere && shown.toNote(at) != offset) fail("$round: offset $offset does not come back from $at\n${shown.text}")
            if (shown.hasPadAt(offset) != offset in reference.padPoints) fail("$round: a pad at $offset is ${shown.hasPadAt(offset)}\n${shown.text}")
            // A colour or a mark of one character shown covers that character and no pad
            if (offset < note.length && !reference.isHidden[offset]) {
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

    private fun check(round: String, note: String, columns: Int, shown: NoteeShownText?) =
        check(round, note, columns, NoteeTableAligner().viewOf(note, columns).let { NoteeEditorShown(shown, it.wideTables) })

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
        var cut = 0
        repeat(3_000) { round ->
            val note = random.note()
            val columns = if (random.nextInt(3) == 0) random.nextInt(4, 40) else 1_000
            // Each table wider than that scrolled to a column, past its last one at times
            val scrolls = HashMap<Int, Int>()
            val view = NoteeTableAligner().viewOf(note, columns) { rank -> scrolls.getOrPut(rank) { if (random.nextBoolean()) 0 else random.nextInt(0, 60) } }
            check("round $round", note, columns, view)
            if (view.shown != null) padded++
            cut += view.wideTables.count { it.scroll > 0 }
        }
        assertTrue(padded > 2_000, "only $padded notes padded")
        assertTrue(cut > 300, "only $cut tables scrolled")
    }

    // The columns a line of the text shown takes up to a place in it, from the line's start: null
    // inside a character drawn as one
    private fun columnShown(text: String, place: Int): Int? {
        var at = place
        while (at > 0 && text[at - 1] != '\n' && text[at - 1] != '\r') at--
        var column = 0
        while (at < place) {
            val length = noteeClusterLength(text, at)
            if (at + length > place) return null
            column += noteeDisplayWidth(text, at, at + length) ?: 1
            at += length
        }
        return column
    }

    // The caret put anywhere in a table cut to the editor's width: the table scrolls so that the caret
    // is drawn in the window, a few columns from an edge that has more beyond it, at the column of the
    // table it is at; and every | of a row lined up stays above the same | of the other rows
    @Test
    fun theCaretInATableCutToTheWidthIsAlwaysDrawnInTheWindow() {
        val random = Random(13_11)
        var checked = 0
        repeat(2_000) { round ->
            val note = random.note()
            val columns = random.nextInt(8, 40)
            val aligner = NoteeTableAligner()
            val scrolls = HashMap<Int, Int>()
            val view = aligner.viewOf(note, columns) { rank -> scrolls.getOrPut(rank) { random.nextInt(0, 60) } }
            for (table in view.wideTables) repeat(5) {
                val caret = random.nextInt(table.start, table.end + 1)
                // Never between a \r and its \n
                if (caret > 0 && note[caret - 1] == '\r') return@repeat
                val (rank, column) = aligner.columnOf(note, columns, emptyList(), caret) ?: fail("round $round: no column at $caret")
                assertEquals(table.rank, rank)
                val scroll = noteeScrollToShow(table.scroll, column, columns, table.width)
                val after = aligner.viewOf(note, columns) { if (it == rank) scroll else scrolls[it] ?: 0 }
                val shown = after.shown ?: fail("round $round: nothing shown")
                val drawn = columnShown(shown.text, shown.toShown(caret)) ?: return@repeat
                val name = "round $round, caret $caret at column $column of ${table.width}, window $scroll to ${scroll + columns}\n${shown.text}"
                assertEquals(column - scroll, drawn, "$name: drawn at the wrong column")
                assertTrue(drawn in 0..columns, "$name: drawn out of the window")
                val margin = minOf(NOTEE_SCROLL_MARGIN, columns / 4)
                if (scroll > 0) assertTrue(drawn >= margin, "$name: too near the left edge")
                if (scroll < table.maxScroll) assertTrue(drawn <= columns - margin, "$name: too near the right edge")
                checked++
            }
            // Each | of the lines lined up at the same column of the window as on the whole table
            for (table in view.wideTables) {
                val shown = view.shown!!
                val lines = note.substring(table.start, table.end)
                val aligned = noteeAlignedTableOf(lines) ?: continue
                val whole = NoteeShownText(lines, aligned.pads).text.split('\n').map { it.removeSuffix("\r") }
                val cutLines = shown.text.substring(shown.toShown(table.start).let { at -> var start = at; while (start > 0 && shown.text[start - 1] != '\n') start--; start }, shown.toShown(table.end))
                    .split('\n').map { it.removeSuffix("\r") }
                if (whole.size != cutLines.size) continue
                whole.forEachIndexed { index, line ->
                    val pipes = line.indices.filter { line[it] == '|' }.mapNotNull { at -> columnShown(line, at)?.minus(table.scroll) }.filter { it >= 0 && it < columns }
                    val cutLine = cutLines[index]
                    val cutPipes = cutLine.indices.filter { cutLine[it] == '|' }.mapNotNull { columnShown(cutLine, it) }
                    assertEquals(pipes, cutPipes, "round $round, line $index: the | of\n$line\ncut at ${table.scroll} show as\n$cutLine")
                }
            }
        }
        assertTrue(checked > 1_000, "only $checked carets")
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
                val reference = Reference(note, padsOf(note, 1_000).first)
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
