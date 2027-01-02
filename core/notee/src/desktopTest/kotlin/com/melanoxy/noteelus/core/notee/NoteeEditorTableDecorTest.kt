package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeEditorTableDecorTest {

    private fun shownOf(text: String, columns: Int = 200, extraResults: List<NoteeShownResult> = emptyList()): NoteeShownText? {
        val folds = noteeTableDecorFoldsOf(text).map { fold ->
            NoteeShownResult(fold.start, fold.end, fold.shown, isError = false, isBefore = true, way = NoteeResultWay.Fold)
        }
        val merged = (extraResults + folds).sortedBy { it.start }
        return NoteeTableAligner().viewOf(text, columns, merged).shown
    }

    private fun shownTextOf(text: String, columns: Int = 200, extraResults: List<NoteeShownResult> = emptyList()): String =
        shownOf(text, columns, extraResults)?.text ?: text

    @Test
    fun bgTagsFoldInHeaderAndBodyRowsAndSkipInvalidPlaces() {
        val table = """
            | Série {bg=blue} | Tome | Notes |
            |:---|:---:|:---|
            | Nains {bg=red} | T12 {BG=Green} | ok {bg=#aabbcc} |
            | Gardé | x | {bg=red w=2} |
            | Collé | y | a{bg=red} |
            ```
            | Code {bg=red} | x |
            |---|---|
            | a {bg=green} | b |
            ```
        """.trimIndent()
        val folds = noteeTableDecorFoldsOf(table)
        val foldedSlices = folds.map { table.substring(it.start, it.end) }
        assertEquals(
            listOf(" {bg=blue}", " {bg=red}", " {BG=Green}", " {bg=#aabbcc}"),
            foldedSlices,
        )
        assertTrue(folds.all { it.kind == NoteeFoldKind.TableBg && it.shown.isEmpty() })
        val shown = shownTextOf(table)
        val shownLines = shown.lines()
        assertFalse("{bg=blue}" in shownLines[0])
        assertFalse("{bg=red}" in shownLines[2])
        assertFalse("{BG=Green}" in shownLines[2])
        assertFalse("{bg=#aabbcc}" in shownLines[2])
        assertTrue("{bg=red w=2}" in shownLines[3])
        assertTrue("a{bg=red}" in shownLines[4])
        assertTrue("| Code {bg=red} | x |" in shown)
    }

    @Test
    fun centeredCellsAlignIdenticallyWithAndWithoutBgTag() {
        val table = """
            | Série | Tome |
            |:---|:---:|
            | Elfes {bg=blue} | T33 {bg=blue} |
            | Ogon | T01 |
        """.trimIndent()
        val shownLines = shownTextOf(table).lines()
        val t33Index = shownLines[2].indexOf("T33")
        val t01Index = shownLines[3].indexOf("T01")
        assertEquals(t33Index, t01Index, "Centered T33 and T01 should align at same column:\n${shownLines.joinToString("\n")}")
        assertEquals(1, shownLines.map { it.length }.distinct().size)
    }

    @Test
    fun emptyColoredCellAlignsAndPreservesBgWhileTypingAndDeleting() {
        val table = "| Série | Note |\n|---|---|\n| Orcs {bg=green} | {bg=green} |\n| Ogon | long texte |"
        val shown = notNull(shownOf(table))
        val lines = shown.text.lines()
        assertEquals(1, lines.map { it.length }.distinct().size, shown.text)
        assertFalse("{bg=green}" in shown.text)

        val emptyBgStart = table.lastIndexOf("{bg=green}")
        assertEquals(emptyBgStart, shown.toNote(shown.toShown(emptyBgStart)))

        // Typing in empty colored cell inserts separating space before `{bg=green}`
        val foldsOf = { t: String -> noteeTableDecorFoldsOf(t) }
        val typedRaw = table.replaceRange(emptyBgStart, emptyBgStart, "x")
        val (afterType, selStart, selEnd) = noteeGuardedEdit(table, emptyBgStart to emptyBgStart, typedRaw, emptyBgStart + 1 to emptyBgStart + 1, foldsOf)
        assertEquals(table.replace("| {bg=green} |", "| x {bg=green} |"), afterType)
        assertEquals(emptyBgStart + 1, selStart)
        assertEquals(emptyBgStart + 1, selEnd)

        // Deleting the only character in a colored cell removes orphan space so `{bg=green}` stays valid
        val backspacedRaw = afterType.removeRange(emptyBgStart, emptyBgStart + 1)
        val (afterDelete, delStart, delEnd) = noteeGuardedEdit(afterType, emptyBgStart + 1 to emptyBgStart + 1, backspacedRaw, emptyBgStart to emptyBgStart, foldsOf)
        assertEquals(table, afterDelete)
        assertEquals(emptyBgStart, delStart)
        assertEquals(emptyBgStart, delEnd)
    }

    @Test
    fun webUrlsAndImageEmbedsFoldOnlyInsideTableCellsAndRespectEmptyAltCodeAndUuids() {
        val uuid = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"
        val note = """
            Hors tableau : [Site](https://example.com) ![couv](023_nains_t07.jpeg)

            | Titre | Lien |
            |---|---|
            | [La Poisse](https://www.monde-aquilon.com/livre/orcs-et-gobelins-t05/) | [Wiki](https://fr.wikipedia.org/wiki/Elfes_(bande_dessinée)) |
            | ![Nains T07](023_nains_t07.jpeg) | ![couv](https://example.com/a.png) |
            | ![](023_nains_t07.jpeg) | `[code](https://example.com)` |
            | [doc]($uuid.pdf) | ![a](file.mp4 "titre") |
        """.trimIndent()
        val folds = noteeTableDecorFoldsOf(note)
        assertEquals(4, folds.size, "Only the 4 non-UUID table links/embeds should fold: $folds")
        assertTrue(folds.all { it.kind == NoteeFoldKind.TableUrl && it.shown == "(…)" })
        val shown = shownTextOf(note)
        assertTrue("[Site](https://example.com)" in shown)
        assertTrue("![couv](023_nains_t07.jpeg)" in shown)
        assertTrue("[La Poisse](…)" in shown)
        assertTrue("[Wiki](…)" in shown)
        assertTrue("![Nains T07](…)" in shown)
        assertTrue("![couv](…)" in shown)
        assertTrue("![](023_nains_t07.jpeg)" in shown)
        assertTrue("`[code](https://example.com)`" in shown)
        assertTrue("[doc]($uuid.pdf)" in shown)
        assertTrue("![a](file.mp4 \"titre\")" in shown)
    }

    @Test
    fun compactTableIdentifierFoldsShrinksUuidEmbedsAndKeepsTooltip() {
        val uuid = "4a64d4e1-40cf-4a04-b7ed-84bf9f36f831"
        val words = NoteeFoldWords("image", "vidéo", "son", "fichier")
        val note = """
            Hors tableau : ![Nains]($uuid.jpeg)

            | Couverture | Autre |
            |---|---|
            | ![Nains T07]($uuid.jpeg) | ![]($uuid.jpeg) |
        """.trimIndent()
        val raw = noteeFoldsOf(note, { "023_nains_t07.jpeg" }, words)
        val compacted = noteeCompactTableIdentifierFolds(note, raw)
        assertEquals(3, compacted.size)
        // Outside table: untouched
        assertEquals("(023_nains_t07.jpeg)", compacted[0].shown)
        assertNull(compacted[0].tooltip)
        // Inside table with non-empty alt: compacted with filename tooltip
        assertEquals("(…)", compacted[1].shown)
        assertEquals("023_nains_t07.jpeg", compacted[1].tooltip)
        assertEquals(NoteeFoldKind.Identifier, compacted[1].kind)
        // Inside table with empty alt: untouched
        assertEquals("(023_nains_t07.jpeg)", compacted[2].shown)
        assertNull(compacted[2].tooltip)
    }

    @Test
    fun combinedLinkAndBgCellWorksInFullViewAndHorizontalWindow() {
        val table = """
            | Série | Titre | Lu |
            |---|---|---|
            | Orcs {bg=green} | [La Poisse](https://www.monde-aquilon.com/livre/orcs-et-gobelins-t05/) {bg=green} | [ ] {bg=green} |
            | Ogon | Zul Kassaï | [x] |
        """.trimIndent()
        val fullShown = notNull(shownOf(table, columns = 200))
        assertEquals(1, fullShown.text.lines().map { it.length }.distinct().size)
        assertTrue("[La Poisse](…)" in fullShown.text)
        assertFalse("{bg=green}" in fullShown.text)

        val windowed = notNull(shownOf(table, columns = 22))
        assertTrue(windowed.text.lines().all { it.length <= 22 }, windowed.text)
    }

    @Test
    fun formulaResultAndBgFoldCoexistWithoutOverlap() {
        val table = "| Prix |\n|---|\n| =2 * 3 {bg=red} |"
        val fStart = table.indexOf("=2 * 3")
        val fEnd = fStart + "=2 * 3".length
        val formula = NoteeShownResult(fStart, fEnd, " → 6", isError = false, isBefore = false, way = NoteeResultWay.After)
        val shown = shownTextOf(table, columns = 100, extraResults = listOf(formula))
        assertTrue("=2 * 3 → 6" in shown, shown)
        assertFalse("{bg=red}" in shown, shown)
        assertEquals(1, shown.lines().map { it.length }.distinct().size, shown)
    }

    @Test
    fun tableVisualsExtractRowsColoursAndCheckboxStates() {
        val table = """
            | Série {bg=blue} | Titre | Lu |
            |:---|:---|:---:|
            | Nains {bg=red} | Kardum | [ ] {bg=red} |
            | Elfes {bg=blue} | Le Goût | [x] |
            | Ogon | Itome | [X] |
        """.trimIndent()
        val visual = noteeEditorTableVisualsOf(table).single()
        assertEquals(5, visual.rows.size)
        assertTrue(visual.rows[0].isHeader)
        assertEquals(NoteeColor.Blue, visual.rows[0].cells[0].background)
        assertNull(visual.rows[0].cells[1].background)
        assertTrue(visual.rows[1].isDelimiter)
        assertEquals(0, visual.rows[2].bodyRowIndex)
        assertEquals(NoteeColor.Red, visual.rows[2].cells[0].background)
        assertEquals(false, visual.rows[2].cells[2].checkbox)
        assertEquals(NoteeColor.Red, visual.rows[2].cells[2].background)
        assertEquals(true, visual.rows[3].cells[2].checkbox)
        assertEquals(true, visual.rows[4].cells[2].checkbox)
    }

    @Test
    fun colourCellRowAndColumnActionsWorkViaEditorTableHelp() {
        val table = "| A | B |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |"
        val cellA = table.indexOf("A")
        val cell1 = table.indexOf("1")
        val delim = table.indexOf("---")

        // Delimiter denies cell and row colours, allows column colour
        val delimTarget = notNull(noteeEditorTableTargetAt(table, delim))
        assertFalse(delimTarget.allows(NoteeEditorTableAction.ColourCell(NoteeColor.Red)))
        assertFalse(delimTarget.allows(NoteeEditorTableAction.ColourRow(NoteeColor.Red)))
        assertTrue(delimTarget.allows(NoteeEditorTableAction.ColourColumn(NoteeColor.Red)))

        // ColourCell on body
        val colouredCell = notNull(noteeEditorTableApply(table, cell1, NoteeEditorTableAction.ColourCell(NoteeColor.Red))).text
        assertEquals("| A | B |\n|---|---|\n| 1 {bg=red} | 2 |\n| 3 | 4 |", colouredCell)
        val clearedCell = notNull(noteeEditorTableApply(colouredCell, colouredCell.indexOf("1"), NoteeEditorTableAction.ColourCell(null))).text
        assertEquals(table, clearedCell)

        // ColourCell on header
        val colouredHeaderCell = notNull(noteeEditorTableApply(table, cellA, NoteeEditorTableAction.ColourCell(NoteeColor.Blue))).text
        assertEquals("| A {bg=blue} | B |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |", colouredHeaderCell)

        // ColourRow on header and body
        val colouredHeaderRow = notNull(noteeEditorTableApply(table, cellA, NoteeEditorTableAction.ColourRow(NoteeColor.Green))).text
        assertEquals("| A {bg=green} | B {bg=green} |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |", colouredHeaderRow)
        val colouredBodyRow = notNull(noteeEditorTableApply(table, cell1, NoteeEditorTableAction.ColourRow(NoteeColor.Red))).text
        assertEquals("| A | B |\n|---|---|\n| 1 {bg=red} | 2 {bg=red} |\n| 3 | 4 |", colouredBodyRow)

        // ColourColumn
        val colouredCol = notNull(noteeEditorTableApply(table, cell1, NoteeEditorTableAction.ColourColumn(NoteeColor.Blue))).text
        assertEquals("| A {bg=blue} | B |\n|---|---|\n| 1 {bg=blue} | 2 |\n| 3 {bg=blue} | 4 |", colouredCol)
    }

    @Test
    fun sizingTagsFoldAndSkipInvalidValues() {
        val table = """
            | Série {w=180} | Tome {bg=blue w=200} | Notes |
            |---|---|---|
            | Nains {h=72} | T12 | ok {bg=green h=60} |
            | Gardé | x | bad {w=2} |
        """.trimIndent()
        val folds = noteeTableDecorFoldsOf(table)
        val foldedSlices = folds.map { table.substring(it.start, it.end) }
        assertEquals(
            listOf(" {w=180}", " {bg=blue w=200}", " {h=72}", " {bg=green h=60}"),
            foldedSlices,
        )
        assertTrue(folds.all { it.kind == NoteeFoldKind.TableBg && it.shown.isEmpty() })
        val shown = shownTextOf(table)
        assertFalse("{w=180}" in shown)
        assertFalse("{bg=blue w=200}" in shown)
        assertFalse("{h=72}" in shown)
        assertFalse("{bg=green h=60}" in shown)
        assertTrue("{w=2}" in shown)
    }

    private fun <T : Any> notNull(value: T?): T {
        assertNotNull(value)
        return value
    }
}
