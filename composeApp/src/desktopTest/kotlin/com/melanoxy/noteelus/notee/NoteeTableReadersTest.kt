package com.melanoxy.noteelus.notee

import kotlin.test.Test
import kotlin.test.assertEquals

// How many formulas of a note read a column or a table, which a rename leaves unread
class NoteeTableReadersTest {

    private val note = "Table: t\n| qté | prix | total |\n|---|---|---|\n| 2 | 3 | =qté * prix |\n| 1 | 4 | =qté * prix |\n" +
        "| Somme | | =sum(t.total) |\n\n::var-hide{reste=${'$'}{sum(t.total) + 1}}\n::var{a=1}\n\nTable: u\n| z |\n|---|\n| =sum(t.prix) |"

    @Test
    fun aColumnIsReadByItsTableAndByItsOwnRows() {
        assertEquals(2, noteeFormulasReadingColumn(note, "t", "total"))
        assertEquals(3, noteeFormulasReadingColumn(note, "t", "prix"))
        assertEquals(2, noteeFormulasReadingColumn(note, "t", "qté"))
        assertEquals(3, noteeFormulasReadingColumn(note, "T", "PRIX"))
        assertEquals(0, noteeFormulasReadingColumn(note, "t", "inconnu"))
    }

    @Test
    fun aTableIsReadByItsName() {
        assertEquals(3, noteeFormulasReadingTable(note, "t"))
        assertEquals(0, noteeFormulasReadingTable(note, "u"))
    }

    @Test
    fun aFormulaThatReadsTwiceCountsOnce() {
        assertEquals(1, noteeFormulasReadingColumn("Table: t\n| prix |\n|---|\n| 1 |\n\nTable: u\n| z |\n|---|\n| =sum(t.prix) + sum(t.prix) |", "t", "prix"))
    }

    @Test
    fun aTableInASectionIsLookedAtToo() {
        val inSection = ":::details[Voir]\nTable: u\n| z |\n|---|\n| =sum(t.prix) |\n:::\n\nTable: t\n| prix |\n|---|\n| 1 |"
        assertEquals(1, noteeFormulasReadingColumn(inSection, "t", "prix"))
    }
}
