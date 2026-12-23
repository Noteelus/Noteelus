package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// What the rows and columns menus of a table write, as the table's own text before and after
class NoteeTableStructureTest {

    private fun edit(table: String, edits: List<NoteeEdit>?) = edits?.let { table.withNoteeEdits(it) }

    private val t1 = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
    private val pipeless = "a | b\n--- | ---\nc | d"
    private val short = "| a | b | c |\n|---|---|---|\n| x | y |"
    private val shortOne = "| a | b | c |\n|---|---|---|\n| x |"

    @Test
    fun aRowIsInsertedAboveOrBelowInTheTablesOwnStyle() {
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |", edit(t1, noteeRowInserted(t1, 0, below = false)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |\n|  |  |", edit(t1, noteeRowInserted(t1, 1, below = true)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n|  |  |\n| Café | 3 |", edit(t1, noteeRowInserted(t1, 0, below = true)))
        val crlf = t1.replace("\n", "\r\n")
        assertEquals("| Quoi | Prix |\n|---|---|\n|  |  |\n| Musée | 12 |\n| Café | 3 |".replace("\n", "\r\n"), edit(crlf, noteeRowInserted(crlf, 0, below = false)))
        assertEquals("a | b\n--- | ---\n|  |  |\nc | d", edit(pipeless, noteeRowInserted(pipeless, 0, below = false)))
        val captioned = "Table: t\n| a |\n|---|\n| 1 |"
        assertEquals("Table: t\n| a |\n|---|\n|  |\n| 1 |", edit(captioned, noteeRowInserted(captioned, 0, below = false)))
        assertNull(noteeRowInserted(t1, 2, below = true))
    }

    @Test
    fun aRowIsDuplicatedAsItIs() {
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Musée | 12 |\n| Café | 3 |", edit(t1, noteeRowDuplicated(t1, 0)))
        assertEquals("$shortOne\n| x |", edit(shortOne, noteeRowDuplicated(shortOne, 0)))
        val escaped = "| a | b |\n|---|---|\n| x \\| y | z |"
        assertEquals("$escaped\n| x \\| y | z |", edit(escaped, noteeRowDuplicated(escaped, 0)))
    }

    @Test
    fun aRowIsDeletedWithOneLineEnd() {
        assertEquals("| Quoi | Prix |\n|---|---|\n| Café | 3 |", edit(t1, noteeRowDeleted(t1, 0)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |", edit(t1, noteeRowDeleted(t1, 1)))
        assertEquals("| a |\n|---|", edit("| a |\n|---|\n| x |", noteeRowDeleted("| a |\n|---|\n| x |", 0)))
        assertEquals("| a |\r\n|---|", edit("| a |\r\n|---|\r\n| x |", noteeRowDeleted("| a |\r\n|---|\r\n| x |", 0)))
        assertNull(noteeRowDeleted(t1, 2))
    }

    @Test
    fun aRowMovesUpAndDownButNotPastTheEnds() {
        val moved = "| Quoi | Prix |\n|---|---|\n| Café | 3 |\n| Musée | 12 |"
        assertEquals(moved, edit(t1, noteeRowMoved(t1, 0, down = true)))
        assertEquals(moved, edit(t1, noteeRowMoved(t1, 1, down = false)))
        assertNull(noteeRowMoved(t1, 0, down = false))
        assertNull(noteeRowMoved(t1, 1, down = true))
        val formula = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | 4 |"
        assertEquals("Table: t\n| qté | prix | total |\n|---|---|---|\n| 1 | 4 | 4 |\n| 2 | 3 | =qté * prix |", edit(formula, noteeRowMoved(formula, 0, down = true)))
    }

    @Test
    fun aRowIsAddedBeforeTheFooter() {
        val footer = "Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n| Total | =sum(t.prix) |"
        assertEquals("Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n|  |  |\n| Total | =sum(t.prix) |", edit(footer, noteeRowAdded(footer)))
        assertEquals(1, noteeRowAddedIndex(footer))
        assertEquals("$t1\n|  |  |", edit(t1, noteeRowAdded(t1)))
        assertEquals(2, noteeRowAddedIndex(t1))
        assertEquals("| a |\n|---|\n|  |", edit("| a |\n|---|", noteeRowAdded("| a |\n|---|")))
        assertEquals(0, noteeRowAddedIndex("| a |\n|---|"))
    }

    @Test
    fun aColumnIsInsertedOnEveryLineLongEnoughToReachIt() {
        assertEquals("|  | Quoi | Prix |\n|---|---|---|\n|  | Musée | 12 |\n|  | Café | 3 |", edit(t1, noteeColumnInserted(t1, 0, right = false)))
        assertEquals("| Quoi |  | Prix |\n|---|---|---|\n| Musée |  | 12 |\n| Café |  | 3 |", edit(t1, noteeColumnInserted(t1, 0, right = true)))
        // At the right end too every full row gets its cell: the table stays a rectangle in the text
        assertEquals("| Quoi | Prix |  |\n|---|---|---|\n| Musée | 12 |  |\n| Café | 3 |  |", edit(t1, noteeColumnInserted(t1, 1, right = true)))
        // A row too short to reach the new column stays as it is
        val shorter = "| a | b | c |\n|---|---|---|\n| x |"
        assertEquals("| a | b |  | c |\n|---|---|---|---|\n| x |", edit(shorter, noteeColumnInserted(shorter, 1, right = true)))
        assertEquals("| a |  | b | c |\n|---|---|---|---|\n| x |  | y |", edit(short, noteeColumnInserted(short, 1, right = false)))
        assertEquals("| a | b |  | c |\n|---|---|---|---|\n| x | y |  |", edit(short, noteeColumnInserted(short, 1, right = true)))
        val escaped = "| a \\| b | c |\n|---|---|\n| x | y |"
        assertEquals("| a \\| b |  | c |\n|---|---|---|\n| x |  | y |", edit(escaped, noteeColumnInserted(escaped, 0, right = true)))
        val captioned = "Table: t\n| a |\n|---|\n| 1 |"
        assertEquals("Table: t\n| a |  |\n|---|---|\n| 1 |  |", edit(captioned, noteeColumnInserted(captioned, 0, right = true)))
        assertNull(noteeColumnInserted(t1, 2, right = true))
    }

    @Test
    fun aColumnInsertedInATableWithoutOuterPipesGainsThePipesItNeeds() {
        assertEquals("|  | a | b\n|---| --- | ---\n|  | c | d", edit(pipeless, noteeColumnInserted(pipeless, 0, right = false)))
        assertEquals("a |  | b\n--- |---| ---\nc |  | d", edit(pipeless, noteeColumnInserted(pipeless, 1, right = false)))
        assertEquals("a | b |  |\n--- | --- |---|\nc | d |  |", edit(pipeless, noteeColumnInserted(pipeless, 1, right = true)))
    }

    @Test
    fun aColumnIsDeletedWithItsPipe() {
        assertEquals("| Prix |\n|---|\n| 12 |\n| 3 |", edit(t1, noteeColumnDeleted(t1, 0)))
        assertEquals("| Quoi |\n|---|\n| Musée |\n| Café |", edit(t1, noteeColumnDeleted(t1, 1)))
        assertNull(noteeColumnDeleted("| a |\n|---|\n| 1 |", 0))
        val three = "a | b | c\n--- | --- | ---\nd | e | f"
        assertEquals("b | c\n--- | ---\ne | f", edit(three, noteeColumnDeleted(three, 0)))
        assertEquals("a | b\n--- | ---\nd | e", edit(three, noteeColumnDeleted(three, 2)))
        assertEquals("| b\n| ---\n| d", edit(pipeless, noteeColumnDeleted(pipeless, 0)))
        assertEquals("a |\n--- |\nc |", edit(pipeless, noteeColumnDeleted(pipeless, 1)))
        assertEquals("| a | c |\n|---|---|\n| x |", edit(short, noteeColumnDeleted(short, 1)))
        assertEquals("| a | b |\n|---|---|\n| x | y |", edit(short, noteeColumnDeleted(short, 2)))
        val escaped = "| a | b \\| c | d |\n|---|---|---|\n| 1 | 2 | 3 |"
        assertEquals("| a | d |\n|---|---|\n| 1 | 3 |", edit(escaped, noteeColumnDeleted(escaped, 1)))
    }

    @Test
    fun aColumnMovesWithItsAlignment() {
        val moved = "| Prix | Quoi |\n|---|---|\n| 12 | Musée |\n| 3 | Café |"
        assertEquals(moved, edit(t1, noteeColumnMoved(t1, 0, right = true)))
        assertEquals(moved, edit(t1, noteeColumnMoved(t1, 1, right = false)))
        assertNull(noteeColumnMoved(t1, 0, right = false))
        assertNull(noteeColumnMoved(t1, 1, right = true))
        val aligned = "| a | b |\n|:--|--:|\n| 1 | 2 |"
        assertEquals("| b | a |\n|--:|:--|\n| 2 | 1 |", edit(aligned, noteeColumnMoved(aligned, 0, right = true)))
    }

    @Test
    fun aColumnMovesOnAShortRow() {
        assertEquals("| b | a | c |\n|---|---|---|\n|  | x |", edit(shortOne, noteeColumnMoved(shortOne, 0, right = true)))
        assertEquals("| a | c | b |\n|---|---|---|\n| x |", edit(shortOne, noteeColumnMoved(shortOne, 1, right = true)))
        assertEquals("| a | c | b |\n|---|---|---|\n| x |  | y |", edit(short, noteeColumnMoved(short, 1, right = true)))
    }

    @Test
    fun columnActionsKeepWindowsLineEndsEscapedPipesCodeAFooterAndTheCaption() {
        val crlf = t1.replace("\n", "\r\n")
        assertEquals("| Quoi |  | Prix |\r\n|---|---|---|\r\n| Musée |  | 12 |\r\n| Café |  | 3 |", edit(crlf, noteeColumnInserted(crlf, 0, right = true)))
        assertEquals("| Quoi |\r\n|---|\r\n| Musée |\r\n| Café |", edit(crlf, noteeColumnDeleted(crlf, 1)))
        assertEquals("| Prix | Quoi |\r\n|---|---|\r\n| 12 | Musée |\r\n| 3 | Café |", edit(crlf, noteeColumnMoved(crlf, 0, right = true)))
        val escaped = "| a \\| b | c |\n|---|---|\n| x | y \\| z |"
        assertEquals("| c | a \\| b |\n|---|---|\n| y \\| z | x |", edit(escaped, noteeColumnMoved(escaped, 0, right = true)))
        assertEquals("| a \\| b |\n|---|\n| x |", edit(escaped, noteeColumnDeleted(escaped, 1)))
        val code = "| `a|b` | c |\n|---|---|\n| 1 | 2 |"
        assertEquals("| `a|b` |  | c |\n|---|---|---|\n| 1 |  | 2 |", edit(code, noteeColumnInserted(code, 0, right = true)))
        val footer = "Table: t\n| qté | prix |\n|---|---|\n| 2 | 3 |\n| Total | =sum(t.prix) |"
        assertEquals("Table: t\n| prix |\n|---|\n| 3 |\n| =sum(t.prix) |", edit(footer, noteeColumnDeleted(footer, 0)))
        val lone = "a | b\r--- | ---\rc | d\re | f"
        assertEquals("a | b\r--- | ---\rc | d", edit(lone, noteeRowDeleted(lone, 1)))
    }

    @Test
    fun aColumnIsAlignedByItsDelimiterCellOnly() {
        assertEquals("| Quoi | Prix |\n|---|---:|\n| Musée | 12 |\n| Café | 3 |", edit(t1, noteeColumnAligned(t1, 1, NoteeTableAlignment.Right)))
        assertEquals("| Quoi | Prix |\n|:---:|---|\n| Musée | 12 |\n| Café | 3 |", edit(t1, noteeColumnAligned(t1, 0, NoteeTableAlignment.Center)))
        assertEquals("| Quoi | Prix |\n|:---|---|\n| Musée | 12 |\n| Café | 3 |", edit(t1, noteeColumnAligned(t1, 0, NoteeTableAlignment.Left)))
        val left = "| a |\n|:---|\n| 1 |"
        assertEquals(emptyList(), noteeColumnAligned(left, 0, NoteeTableAlignment.Left))
        assertEquals("| a |\n|---:|\n| 1 |", edit("| a |\n|:-:|\n| 1 |", noteeColumnAligned("| a |\n|:-:|\n| 1 |", 0, NoteeTableAlignment.Right)))
        assertEquals("a | b\n--- | :---:\nc | d", edit(pipeless, noteeColumnAligned(pipeless, 1, NoteeTableAlignment.Center)))
        assertNull(noteeColumnAligned(t1, 5, NoteeTableAlignment.Left))
        assertNull(noteeColumnAligned(t1, 0, NoteeTableAlignment.None))
    }
}
