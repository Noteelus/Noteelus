package com.melanoxy.noteelus.core.notee

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

// The raw editor's tables lined up on the screen: what it shows for a note, and the way between the
// note's offsets and the shown text's, for every offset. The note itself is never written
class NoteeEditorTablesTest {

    private fun shownOf(note: String, columns: Int = 200): NoteeShownText? = NoteeTableAligner().shownOf(note, columns)

    private fun shown(note: String, columns: Int = 200): String = shownOf(note, columns)?.text ?: note

    // Every offset of the note has one place, in order, and comes back from it; every place of the
    // shown text goes back to an offset, in order; the shown text without its pads is the note, and
    // a pad is spaces or dashes
    private fun assertExact(shown: NoteeShownText) {
        val note = shown.note
        var previous = -1
        for (offset in 0..note.length) {
            val at = shown.toShown(offset)
            assertTrue(at > previous && at in 0..shown.shownLength, "offset $offset is at $at, after $previous")
            assertEquals(offset, shown.toNote(at), "offset $offset does not come back from $at")
            previous = at
        }
        var last = 0
        for (at in 0..shown.shownLength) {
            val offset = shown.toNote(at)
            assertTrue(offset in last..note.length, "place $at goes back to $offset, after $last")
            last = offset
        }
        val isReal = BooleanArray(shown.shownLength)
        for (offset in note.indices) {
            val at = shown.startToShown(offset)
            assertEquals(note[offset], shown.text[at], "the character $offset of the note is not at $at")
            isReal[at] = true
        }
        for (at in 0 until shown.shownLength) {
            if (!isReal[at]) assertTrue(shown.text[at] == ' ' || shown.text[at] == '-', "place $at holds '${shown.text[at]}', not a pad")
        }
        assertEquals(note, shown.text.filterIndexed { at, _ -> isReal[at] })
    }

    // The display column of each | that cuts each line of the table, line by line
    private fun pipeColumns(line: String): List<Int> {
        val cells = noteeTableLineCells(line)
        val pipes = listOf(0) + cells.map { it.second }.filter { it < line.length && line[it] == '|' }
        return pipes.map { noteeDisplayWidth(line, 0, it)!! }
    }

    // Each | of a column at the same display column on every one of these lines
    private fun assertLinedUp(lines: List<String>) {
        val columns = lines.map { pipeColumns(it) }
        val most = columns.maxOf { it.size }
        for (pipe in 0 until most) {
            val at = columns.mapNotNull { it.getOrNull(pipe) }.distinct()
            assertEquals(1, at.size, "pipe $pipe is at the columns $at in\n${lines.joinToString("\n")}")
        }
    }

    private val budget = """
        | Poste | Prévu | Dépensé |
        |---|---:|---:|
        | Loyer | 950 | 950 |
        | Alimentation | 400 | 372,40 |
    """.trimIndent()

    @Test
    fun theOwnersTableShowsAsThePictureHeChose() {
        assertEquals(
            """
            | Poste        | Prévu | Dépensé |
            |--------------|------:|--------:|
            | Loyer        |   950 |     950 |
            | Alimentation |   400 |  372,40 |
            """.trimIndent(),
            shown(budget),
        )
        assertExact(shownOf(budget)!!)
    }

    @Test
    fun theThreeAlignmentsPadTheirSide() {
        val note = "| a | b | c |\n|:---|:---:|---:|\n| long text | long text | long text |\n| x | y | z |"
        assertEquals(
            "| a         |     b     |         c |\n" +
                "|:----------|:---------:|----------:|\n" +
                "| long text | long text | long text |\n" +
                "| x         |     y     |         z |",
            shown(note),
        )
        assertExact(shownOf(note)!!)
        // No colon is the left
        assertEquals("| a    | b |\n|------|---|\n| long | x |", shown("| a | b |\n|---|---|\n| long | x |"))
    }

    @Test
    fun aCellWithoutAirGetsItOnTheScreenAndExtraSpacesStayInIt() {
        assertEquals("| a    | b |\n|------|---|\n| long | x |", shown("|a|b|\n|---|---|\n|long|x|"))
        // Two spaces before a text: one is its air, the other its own and shown
        assertEquals("| a     |\n|-------|\n|  long |", shown("| a |\n|---|\n|  long |"))
        // The dashes are stretched inside the spaces the line has
        assertEquals("| a    |\n| ---- |\n| long |", shown("| a |\n| --- |\n| long |"))
    }

    @Test
    fun aTableAlreadyLinedUpShowsAsItIs() {
        val note = "| a | b |\n|---|---|\n| c | d |"
        assertNull(shownOf(note))
    }

    @Test
    fun theCaretStaysBesideTheCellsText() {
        val note = "| Poste | Prévu |\n|---|---:|\n| Loyer | 950 |\n| Alimentation | 400 |"
        val shown = shownOf(note)!!
        // After « Loyer », before its padding
        val loyerEnd = note.indexOf("Loyer") + 5
        assertEquals(shown.text.indexOf("Loyer") + 5, shown.toShown(loyerEnd))
        // Before « 950 », right-aligned: after its padding
        val price = note.indexOf("950")
        assertEquals(shown.text.indexOf("950"), shown.toShown(price))
        // A click anywhere in the padding after « Loyer » puts the caret at its end
        val padStart = shown.text.indexOf("Loyer") + 5
        for (at in padStart..padStart + 7) assertEquals(loyerEnd, shown.toNote(at))
        // The |---| line's stretched dashes: the caret stops after them
        val dashesEnd = note.indexOf("|---|") + 4
        assertEquals(shown.text.indexOf("-|"), shown.toShown(dashesEnd) - 1)
    }

    @Test
    fun anEmptyCellPutsTheCaretWhereTheTextTypedWillBe() {
        // Left: just after its space of air
        val left = "| a |\n|---|\n| long |\n|  |"
        val shownLeft = shownOf(left)!!
        assertEquals("|      |", shownLeft.text.lines().last())
        assertEquals(shownLeft.text.length - "     |".length, shownLeft.toShown(left.length - 2))
        // Right: just before its space of air at the end
        val right = "| a |\n|---:|\n| long |\n|  |"
        val shownRight = shownOf(right)!!
        assertEquals(shownRight.text.length - 2, shownRight.toShown(right.length - 2))
        // An empty cell without spaces gets them too
        assertEquals("| a |\n|---|\n|   |", shown("| a |\n|---|\n||"))
        assertExact(shownOf("| a |\n|---|\n||")!!)
    }

    @Test
    fun typingInACellLinesTheTableUpAgainAndTheCaretFollowsItsText() {
        val before = "| a | b |\n|---|---|\n| Loyer | 1 |"
        val at = before.indexOf("Loyer") + 5
        val after = before.substring(0, at) + "s" + before.substring(at)
        val shownBefore = shownOf(before)!!
        val shownAfter = shownOf(after)!!
        assertEquals("| a      | b |\n|--------|---|\n| Loyers | 1 |", shownAfter.text)
        // The caret after the letter typed is just after it, on the screen too
        assertEquals(shownAfter.text.indexOf("Loyers") + 6, shownAfter.toShown(at + 1))
        assertEquals(shownBefore.text.indexOf("Loyer") + 5, shownBefore.toShown(at))
    }

    @Test
    fun escapedPipesAndPipesInCodeStayInTheirCell() {
        val note = "| a | b |\n|---|---|\n| x \\| y | `p|q` |\n| z | w |"
        assertEquals("| a      | b     |\n|--------|-------|\n| x \\| y | `p|q` |\n| z      | w     |", shown(note))
        assertExact(shownOf(note)!!)
    }

    @Test
    fun aRowThatCannotBeLinedUpShowsAsItIsAndTheOthersAreLinedUp() {
        // No | at its end yet, as while a row is typed
        val typed = "| a | b |\n|---|---|\n| long | x |\n| Eau | 30"
        assertEquals("| a    | b |\n|------|---|\n| long | x |\n| Eau | 30", shown(typed))
        // More cells than the header
        val more = "| a | b |\n|---|---|\n| long | x |\n| c | d | e |"
        assertEquals("| a    | b |\n|------|---|\n| long | x |\n| c | d | e |", shown(more))
        // A tab, or a right-to-left script
        val tab = "| a | b |\n|---|---|\n| long | x |\n| c\td | e |"
        assertEquals("| a    | b |\n|------|---|\n| long | x |\n| c\td | e |", shown(tab))
        val hebrew = "| a | b |\n|---|---|\n| long | x |\n| שלום | e |"
        assertEquals("| a    | b |\n|------|---|\n| long | x |\n| שלום | e |", shown(hebrew))
        listOf(typed, more, tab, hebrew).forEach { assertExact(shownOf(it)!!) }
    }

    @Test
    fun aShortRowIsLinedUpOverTheCellsItHas() {
        val note = "| a | b | c |\n|---|---|---|\n| long | x |\n| y | z | w |"
        assertEquals("| a    | b | c |\n|------|---|---|\n| long | x |\n| y    | z | w |", shown(note))
        assertExact(shownOf(note)!!)
    }

    @Test
    fun aTableThePaneCouldReadOtherwiseShowsAsItIs() {
        // A row without outer pipes just after it: the parser reads it as one more row
        assertNull(shownOf("| a | b |\n|---|---|\n| long | x |\nEau | 30"))
        // A header or a |---| line without its outer pipes
        assertNull(shownOf("a | b |\n|---|---|\n| long | x |"))
        assertNull(shownOf("| a | b |\n---|---\n| long | x |"))
        assertNull(shownOf("| a | b\n|---|---|\n| long | x |"))
        // A tab in the header, a \r alone
        assertNull(shownOf("| a\tz | b |\n|---|---|\n| long | x |"))
        assertNull(shownOf("| a | b |\r|---|---|\r| long | x |"))
    }

    @Test
    fun aTableBeingTypedWithoutItsDashesYetIsNoTable() {
        assertNull(shownOf("| Poste | Prévu |\n| Loyer | 950 |"))
        assertNull(shownOf("| Poste | Prévu |\n|---|"))
    }

    @Test
    fun aCaptionStaysAsItIsAboveItsTable() {
        val note = "Table: budget\n| a | b |\n|---|---|\n| long | x |"
        assertEquals("Table: budget\n| a    | b |\n|------|---|\n| long | x |", shown(note))
        assertExact(shownOf(note)!!)
    }

    @Test
    fun aTableInASectionIsLinedUpAndOneUnderAListItemOrInCodeIsNot() {
        val section = ":::details[Budget]\n| a | b |\n|---|---|\n| long | x |\n:::"
        assertEquals(":::details[Budget]\n| a    | b |\n|------|---|\n| long | x |\n:::", shown(section))
        assertExact(shownOf(section)!!)
        // Indented under an item, it is the item's text for the parser
        assertNull(shownOf("- item\n  | a | b |\n  |---|---|\n  | long | x |"))
        // In a fenced block it is code; a fence never closed opens nothing
        assertNull(shownOf("```\n| a | b |\n|---|---|\n| long | x |\n```"))
        assertEquals("```\n| a    | b |\n|------|---|\n| long | x |", shown("```\n| a | b |\n|---|---|\n| long | x |"))
        assertExact(shownOf("```\n| a | b |\n|---|---|\n| long | x |")!!)
    }

    @Test
    fun aNoteWithWindowsLineEndsKeepsThemWhole() {
        val note = "Avant\r\n| a | b |\r\n|---|---|\r\n| long | x |\r\nAprès"
        val shown = shownOf(note)!!
        assertEquals("Avant\r\n| a    | b |\r\n|------|---|\r\n| long | x |\r\nAprès", shown.text)
        assertExact(shown)
        // Nothing between a \r and its \n
        note.indices.filter { note[it] == '\n' }.forEach { assertTrue(!shown.hasPadAt(it)) }
    }

    @Test
    fun wideCharactersCountTwoColumnsAndMarksNone() {
        assertEquals(4, noteeDisplayWidth("漢字"))
        assertEquals(1, noteeDisplayWidth("é"))
        assertEquals(1, noteeDisplayWidth("e\u0301"))
        assertEquals(2, noteeDisplayWidth("👍"))
        assertEquals(2, noteeDisplayWidth("👍🏽"))
        assertEquals(2, noteeDisplayWidth("🇫🇷"))
        assertEquals(4, noteeDisplayWidth("🇫🇷🇩🇪"))
        assertEquals(2, noteeDisplayWidth("👨\u200D👩\u200D👧"))
        assertEquals(2, noteeDisplayWidth("❤\uFE0F"))
        assertEquals(2, noteeDisplayWidth("1\uFE0F\u20E3"))
        assertEquals(3, noteeDisplayWidth("a\u00A0b"))
        assertNull(noteeDisplayWidth("a\tb"))
        assertNull(noteeDisplayWidth("10\u202F€"))
        assertNull(noteeDisplayWidth("مرحبا"))
        val note = "| Mot | Sens |\n|---|---|\n| 漢字 | kanji |\n| café 👍🏽 | ok |\n| e\u0301té | 🇫🇷 |"
        val shown = shownOf(note)!!
        assertEquals("| Mot     | Sens  |\n|---------|-------|\n| 漢字    | kanji |\n| café 👍🏽 | ok    |\n| e\u0301té     | 🇫🇷    |", shown.text)
        assertExact(shown)
        assertLinedUp(shown.text.lines())
    }

    // The widths measured in the editor's font: a character drawn over a part of a column, an emoji's
    // sequence or a flag makes its row show as typed; a symbol drawn one column wide counts one
    @Test
    fun widthsMeasuredInTheEditorsFontDecideWhichRowsLineUp() {
        val measured = NoteeCharacterWidth { code -> if (code in 0x4E00..0x9FFF || code == 0x1F44D) null else 1 }
        assertNull(noteeDisplayWidth("漢字", widthOf = measured))
        assertNull(noteeDisplayWidth("👍", widthOf = measured))
        assertNull(noteeDisplayWidth("❤\uFE0F", widthOf = measured))
        assertNull(noteeDisplayWidth("🇫🇷", widthOf = measured))
        assertNull(noteeDisplayWidth("👍🏽", widthOf = measured))
        assertEquals(1, noteeDisplayWidth("⚡", widthOf = measured))
        assertEquals(3, noteeDisplayWidth("e\u0301té", widthOf = measured))
        val note = "| a | b |\n|---|---|\n| 漢字 | x |\n| ⚡ é | y |\n| long | z |"
        assertEquals(
            "| a    | b |\n|------|---|\n| 漢字 | x |\n| ⚡ é  | y |\n| long | z |",
            NoteeTableAligner(measured).shownOf(note, 200)!!.text,
        )
    }

    @Test
    fun aTableWiderThanTheEditorOnceLinedUpIsCutToItsWidthAndScrolls() {
        // 36 columns once lined up
        val note = "| a | b |\n|---|---|\n| Alimentation | 372,40 € par mois |"
        val width = shown(note).lines().first().length
        assertEquals(36, width)
        assertEquals(shown(note), shown(note, columns = 36))
        assertTrue(NoteeTableAligner().viewOf(note, 36).wideTables.isEmpty())
        // Narrower: each line shows the same 20 columns, from the column it is scrolled to
        val whole = shown(note).lines()
        val aligner = NoteeTableAligner()
        for (scroll in listOf(0, 5, 16, 40)) {
            val view = aligner.viewOf(note, 20) { scroll }
            val table = view.wideTables.single()
            assertEquals(36, table.width)
            assertEquals(minOf(scroll, 16), table.scroll)
            assertEquals(whole.map { it.substring(table.scroll, table.scroll + 20) }, view.shown!!.text.lines(), "scrolled to $scroll")
        }
        // Another table of the same note that fits is still lined up as a whole
        val two = "$note\n\n| c | d |\n|---|---|\n| long | x |"
        assertEquals(whole.joinToString("\n") { it.take(30) } + "\n\n| c    | d |\n|------|---|\n| long | x |", shown(two, columns = 30))
    }

    @Test
    fun aCutTableKeepsEveryOffsetOfTheNoteAndAClickAtACutLandsAtTheEdge() {
        val note = "Avant\n| a | b |\n|---|---|\n| Alimentation | 372,40 € par mois |\nAprès"
        val shown = NoteeTableAligner().viewOf(note, 20) { 10 }.shown!!
        val row = note.indexOf("| Alimentation")
        val rowShown = shown.text.lines()[3]
        assertEquals("tion | 372,40 € par ", rowShown)
        // The row's start, cut off, is drawn at the cut; the cut goes back to the first character shown
        val cut = shown.toShown(row)
        assertEquals(cut, shown.toShown(row + 5))
        assertEquals(note.indexOf("tion |"), shown.toNote(cut))
        // Its end, cut off too, is drawn at the end of what shows, which goes back to the first one cut
        val end = shown.toShown(note.indexOf("\nAprès"))
        assertEquals(cut + rowShown.length, end)
        assertEquals(note.indexOf("mois |"), shown.toNote(end))
        // The text around it as typed
        assertTrue(shown.text.startsWith("Avant\n") && shown.text.endsWith("\nAprès"))
    }

    @Test
    fun aWideCharacterCutByAnEdgeShowsAsSpacesAndTheColumnsStay() {
        val note = "| 漢字 | b |\n|---|---|\n| x | y |"
        // | 漢字 | b |   the 漢 at columns 2 and 3, the window from 3 to 11: its half in it a space,
        // and each | at column 4 of the window, 字 taking two
        val view = NoteeTableAligner().viewOf(note, 8) { 3 }
        assertEquals(listOf(" 字 | b ", "----|---", "    | y "), view.shown!!.text.lines())
    }

    @Test
    fun theScrollKeepsTheCaretAFewColumnsFromTheEdges() {
        // In the window: no move
        assertEquals(10, noteeScrollToShow(scroll = 10, column = 20, columns = 30, width = 100))
        // Near or past the right edge: 4 columns from it
        assertEquals(24, noteeScrollToShow(scroll = 10, column = 50, columns = 30, width = 100))
        assertEquals(12, noteeScrollToShow(scroll = 10, column = 38, columns = 30, width = 100))
        // Near the left edge, more beyond it: 4 columns from it, never before the first
        assertEquals(8, noteeScrollToShow(scroll = 10, column = 12, columns = 30, width = 100))
        assertEquals(0, noteeScrollToShow(scroll = 10, column = 2, columns = 30, width = 100))
        // At the end of the table: its last column at the edge
        assertEquals(70, noteeScrollToShow(scroll = 10, column = 100, columns = 30, width = 100))
    }

    @Test
    fun theNoteIsNeverWritten() {
        val note = "# Budget\n\n$budget\n\nFin."
        val copy = String(note.toCharArray())
        val shown = shownOf(note)!!
        assertEquals(copy, note)
        assertEquals(copy, shown.note)
    }

    @Test
    fun eachTableIsLinedUpOnceForItsOwnLines() {
        val aligner = NoteeTableAligner()
        val other = "| c | d |\n|---|---|\n| long | x |"
        var note = "# Budget\n\n$budget\n\nTexte\n\n$other"
        val first = aligner.shownOf(note, 200)
        assertEquals(2, aligner.linedUp)
        // The same text: the same shown text, nothing done again
        assertSame(first, aligner.shownOf(note, 200))
        // A key outside the tables lines up none of them again
        note = note.replace("Texte", "Texte et plus")
        aligner.shownOf(note, 200)
        assertEquals(2, aligner.linedUp)
        // A key in one table lines up that one alone
        note = note.replace("Loyer", "Loyers")
        aligner.shownOf(note, 200)
        assertEquals(3, aligner.linedUp)
        // A narrower editor reads them again from what it knows
        aligner.shownOf(note, 30)
        assertEquals(3, aligner.linedUp)
    }

    @Test
    fun theTablesFoundAreThoseOfTheParser() {
        val note = listOf(
            "# Titre", "", "Texte", budget, "", "Table: t", "| x | y |", "|:-:|---|", "| 1 | 2 |", "",
            "```", "| a | b |", "|---|---|", "```", "", ":::details[S]", "| e | f |", "|---|---|", "| 3 | 4 |", ":::",
            "- item", "| g | h |", "|---|---|", "> quote", "| i | j |", "| k | l |", "|---|---|",
        ).joinToString("\n")
        val parsed = parseNoteeBlocks(note).flatMap { block ->
            if (block is NoteeBlock.Container) block.blocks else listOf(block)
        }.filterIsInstance<NoteeBlock.Table>().map { table ->
            // From its header: the caption line is not lined up
            val header = table.columns.first().header.start
            note.lastIndexOf('\n', header - 1) + 1 to table.end
        }
        val found = noteeEditorTablesOf(note).map { it.start to it.end }
        assertEquals(parsed, found)
    }

    // ---- RANDOM TABLES ----

    private val words = listOf(
        "Loyer", "a", "Prix (€)", "372,40", "café", "élève", "Œuf", "ü", "x \\| y", "`p|q`", "漢字", "👍", "🇫🇷", "👍🏽", "❤\uFE0F",
        "e\u0301", "=sum(t.prix)", "**gras**", "{bg=green}", "", "a b", "1 000", "—", "«a»",
    )

    private fun randomCell(random: Random): String {
        val text = (0 until random.nextInt(0, 3)).joinToString(" ") { words.random(random) }
        val before = " ".repeat(random.nextInt(0, 3))
        val after = " ".repeat(random.nextInt(0, 3))
        return before + text + after
    }

    private fun randomDelimiter(random: Random): String {
        val dashes = "-".repeat(random.nextInt(1, 6))
        val mark = when (random.nextInt(4)) {
            0 -> dashes
            1 -> ":$dashes"
            2 -> "$dashes:"
            else -> ":$dashes:"
        }
        return " ".repeat(random.nextInt(0, 2)) + mark + " ".repeat(random.nextInt(0, 2))
    }

    @Test
    fun randomTablesShowTheirTextWithPadsAndLineUpEveryPipe() {
        val random = Random(11)
        var padded = 0
        var pads = 0
        repeat(400) { round ->
            val columns = random.nextInt(1, 6)
            val header = "|" + (0 until columns).joinToString("|") { randomCell(random) } + "|"
            val delimiter = "|" + (0 until columns).joinToString("|") { randomDelimiter(random) } + "|"
            val rows = (0 until random.nextInt(0, 7)).map {
                val count = if (random.nextInt(5) == 0) random.nextInt(1, columns + 1) else columns
                "|" + (0 until count).joinToString("|") { randomCell(random) } + "|"
            }
            val eol = if (random.nextInt(4) == 0) "\r\n" else "\n"
            val table = (listOf(header, delimiter) + rows).joinToString(eol)
            val note = listOf("Avant", table, "Après").joinToString(eol)
            assertEquals(1, noteeEditorTablesOf(note).size, "round $round: no table in\n$note")
            val shown = shownOf(note)
            if (shown == null) {
                assertLinedUp(table.lines().map { it.removeSuffix("\r") })
                return@repeat
            }
            assertExact(shown)
            padded++
            pads += shown.padCount
            val shownTable = shown.text.lines().map { it.removeSuffix("\r") }.drop(1).dropLast(1)
            assertLinedUp(shownTable)
            // Every shown line of the table as wide as the header but the short rows
            val width = noteeDisplayWidth(shownTable.first())
            shownTable.forEach { line -> assertTrue(noteeDisplayWidth(line)!! <= width!!, "round $round:\n${shown.text}") }
        }
        // Nearly every table needed pads, many of them
        assertTrue(padded > 380, "only $padded tables padded")
        assertTrue(pads > 400 * 8, "only $pads pads")
    }
}
