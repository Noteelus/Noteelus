package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals

// How many formulas of a note read a column or a table, which a rename leaves unread
class NoteeTableReadersTest {

    private val note = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |\n" +
        "| Somme | | =sum(t.total) |\n\n::var-hide{reste=${'$'}{sum(t.total) + 1}}\n::var{a=1}\n\nTable: u\n| z |\n|---|\n| =sum(t.prix) |"

    @Test
    fun aColumnIsReadByItsTableAndByItsOwnRows() {
        assertEquals(2, noteeFormulasReadingColumn(note, 0, "total"))
        assertEquals(3, noteeFormulasReadingColumn(note, 0, "prix"))
        assertEquals(2, noteeFormulasReadingColumn(note, 0, "qté"))
        assertEquals(3, noteeFormulasReadingColumn(note, 0, "PRIX"))
        assertEquals(0, noteeFormulasReadingColumn(note, 0, "inconnu"))
        // A bare name in another table's cell reads that table, not this one
        assertEquals(0, noteeFormulasReadingColumn(note, note.indexOf("Table: u"), "prix"))
    }

    @Test
    fun aTableIsReadByItsName() {
        assertEquals(3, noteeFormulasReadingTable(note, 0))
        assertEquals(0, noteeFormulasReadingTable(note, note.indexOf("Table: u")))
    }

    @Test
    fun aTableWithoutATableLineIsReadByItsOwnCells() {
        val unnamed = "| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |"
        assertEquals(2, noteeFormulasReadingColumn(unnamed, 0, "prix"))
        assertEquals(0, noteeFormulasReadingTable(unnamed, 0))
    }

    @Test
    fun valuesInTheTextAndGraphLinesReadToo() {
        val withText = "Table: t\n| prix |\n|---|\n| 1 |\n\nIl reste ${'$'}t.prix et ${'$'}{sum(t.prix) * 2}.\n\n- ${'$'}{count(t.prix)}\n\n" +
            "```graph-bar Prix\ny: t.prix\n```"
        assertEquals(4, noteeFormulasReadingColumn(withText, 0, "prix"))
        assertEquals(4, noteeFormulasReadingTable(withText, 0))
    }

    @Test
    fun aFormulaThatReadsTwiceCountsOnce() {
        assertEquals(1, noteeFormulasReadingColumn("Table: t\n| prix |\n|---|\n| 1 |\n\nTable: u\n| z |\n|---|\n| =sum(t.prix) + sum(t.prix) |", 0, "prix"))
    }

    @Test
    fun aTableInASectionIsLookedAtToo() {
        val inSection = ":::details[Voir]\nTable: u\n| z |\n|---|\n| =sum(t.prix) |\n:::\n\nTable: t\n| prix |\n|---|\n| 1 |"
        assertEquals(1, noteeFormulasReadingColumn(inSection, inSection.indexOf("Table: t"), "prix"))
    }
}
