package com.melanoxy.noteelus.core.notee

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeTableSizingTest {

    private fun apply(table: String, edits: List<NoteeEdit>?): String? =
        edits?.let { table.withNoteeEdits(it) }

    // ---- PARSING ----

    @Test
    fun parsesWidthOnHeaderAndHeightOnHeaderAndBody() {
        val table = "| Quoi {w=180 h=48} | Prix {W=120} |\n|---|---|\n| Musée {bg=red h=72} | 12 |\n| Café {H=60} | 3 |"
        val parsed = assertNotNull(tableOf(table))
        assertEquals("Quoi", parsed.columns[0].header.text)
        assertEquals(180, parsed.columns[0].widthDp)
        assertEquals(48, parsed.columns[0].header.heightDp)
        assertEquals(48, parsed.headerHeightDp)
        assertEquals("Prix", parsed.columns[1].header.text)
        assertEquals(120, parsed.columns[1].widthDp)
        assertNull(parsed.columns[1].header.heightDp)
        assertEquals(false, parsed.columns[0].header.settings?.hasIgnoredKeys)
        assertEquals(false, parsed.columns[1].header.settings?.hasIgnoredKeys)

        assertEquals("Musée", parsed.rows[0].cells[0].text)
        assertEquals(NoteeColor.Red, parsed.rows[0].cells[0].background)
        assertEquals(72, parsed.rows[0].cells[0].heightDp)
        assertEquals(72, parsed.rows[0].heightDp)
        assertEquals(false, parsed.rows[0].cells[0].settings?.hasIgnoredKeys)

        assertEquals(60, parsed.rows[1].heightDp)
        assertEquals(false, parsed.rows[1].cells[0].settings?.hasIgnoredKeys)
    }

    @Test
    fun rejectsInvalidOutOfRangeDuplicateFlagAndBodyWidth() {
        val headerTable = "| a {w=2} | b {w=39} | c {w=1201} | d {w=120px} | e {w} | f {w=100 w=200} | g {h=10} | h {h=900} |\n|---|---|---|---|---|---|---|---|"
        val header = assertNotNull(tableOf(headerTable))
        assertNull(header.columns[0].widthDp)
        assertNull(header.columns[1].widthDp)
        assertNull(header.columns[2].widthDp)
        assertNull(header.columns[3].widthDp)
        assertNull(header.columns[4].widthDp)
        assertEquals(100, header.columns[5].widthDp)
        assertNull(header.columns[6].header.heightDp)
        assertNull(header.columns[7].header.heightDp)
        for (c in header.columns) {
            assertEquals(true, c.header.settings?.hasIgnoredKeys, "Expected ignored key flag on ${c.header}")
        }

        val bodyTable = "| a |\n|---|\n| 1 {w=180} |\n| 2 {bg=red w=2} |\n| 3 {h=40 h=80} |\n| 4 {h=abc} |\n| 5 {h} |"
        val body = assertNotNull(tableOf(bodyTable))
        assertNull(body.rows[0].cells[0].widthDp)
        assertEquals(true, body.rows[0].cells[0].settings?.hasIgnoredKeys)
        assertEquals(NoteeColor.Red, body.rows[1].cells[0].background)
        assertEquals(true, body.rows[1].cells[0].settings?.hasIgnoredKeys)
        assertEquals(40, body.rows[2].heightDp)
        assertEquals(true, body.rows[2].cells[0].settings?.hasIgnoredKeys)
        assertNull(body.rows[3].heightDp)
        assertEquals(true, body.rows[3].cells[0].settings?.hasIgnoredKeys)
        assertNull(body.rows[4].heightDp)
        assertEquals(true, body.rows[4].cells[0].settings?.hasIgnoredKeys)
    }

    @Test
    fun columnNamesFormulasAndFootersIgnoreSizingAttributes() {
        val table = "Table: t\n| Qté {w=80} | Prix {bg=blue w=120} |\n|---|---|\n| 2 {h=44} | 3 |\n| Total | =sum(t.prix) {h=52} |"
        val read = assertNotNull(tableOf(table))
        assertEquals(listOf("qté", "prix"), read.columns.map { it.name })
        assertTrue(read.rows[1].cells[1].isFormula)
        assertEquals("=sum(t.prix)", read.rows[1].cells[1].text)
        assertTrue(read.rows[1].isFooter)
        assertEquals("2", noteeCellText(table, 0, 0))
    }

    // ---- COLUMN RESIZE WRITER ----

    @Test
    fun columnResizeSetsUpdatesResetsAndPreservesOtherKeys() {
        val base = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |"
        val widened = assertNotNull(apply(base, noteeColumnResized(base, 0, 220)))
        assertEquals("| Quoi {w=220} | Prix |\n|---|---|\n| Musée | 12 |", widened)

        // No-op when unchanged
        assertEquals(emptyList(), noteeColumnResized(widened, 0, 220))

        // Update existing width
        val updated = assertNotNull(apply(widened, noteeColumnResized(widened, 0, 300)))
        assertEquals("| Quoi {w=300} | Prix |\n|---|---|\n| Musée | 12 |", updated)

        // Clamps to min/max bounds
        val clampedMin = assertNotNull(apply(base, noteeColumnResized(base, 1, 10)))
        assertEquals("| Quoi | Prix {w=$NOTEE_TABLE_MIN_COLUMN_WIDTH_DP} |\n|---|---|\n| Musée | 12 |", clampedMin)
        val clampedMax = assertNotNull(apply(base, noteeColumnResized(base, 1, 5000)))
        assertEquals("| Quoi | Prix {w=$NOTEE_TABLE_MAX_COLUMN_WIDTH_DP} |\n|---|---|\n| Musée | 12 |", clampedMax)

        // Reset removes empty group
        assertEquals(base, apply(updated, noteeColumnResized(updated, 0, null)))

        // Preserves bg and h keys
        val coloured = "| Quoi {bg=red h=48} | Prix |\n|---|---|\n| Musée | 12 |"
        val withW = assertNotNull(apply(coloured, noteeColumnResized(coloured, 0, 180)))
        assertEquals("| Quoi {bg=red h=48 w=180} | Prix |\n|---|---|\n| Musée | 12 |", withW)
        assertEquals(coloured, apply(withW, noteeColumnResized(withW, 0, null)))

        // Empty header cell
        val emptyHeader = "|  | b |\n|---|---|\n| 1 | 2 |"
        val emptyHeaderResized = assertNotNull(apply(emptyHeader, noteeColumnResized(emptyHeader, 0, 140)))
        assertEquals("| {w=140} | b |\n|---|---|\n| 1 | 2 |", emptyHeaderResized)
        assertEquals(emptyHeader, apply(emptyHeaderResized, noteeColumnResized(emptyHeaderResized, 0, null)))
    }

    // ---- ROW RESIZE WRITER ----

    @Test
    fun rowResizeWorksOnHeaderAndBodyAndDeduplicatesAfterColumnMove() {
        val base = "| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |"
        val headerTall = assertNotNull(apply(base, noteeRowResized(base, NOTEE_HEADER_ROW, 64)))
        assertEquals("| Quoi {h=64} | Prix |\n|---|---|\n| Musée | 12 |\n| Café | 3 |", headerTall)
        assertEquals(base, apply(headerTall, noteeRowResized(headerTall, NOTEE_HEADER_ROW, null)))

        val bodyTall = assertNotNull(apply(base, noteeRowResized(base, 0, 88)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée {h=88} | 12 |\n| Café | 3 |", bodyTall)
        assertEquals(emptyList(), noteeRowResized(bodyTall, 0, 88))

        // Clamps to min/max bounds
        val clampedMin = assertNotNull(apply(base, noteeRowResized(base, 1, 5)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café {h=$NOTEE_TABLE_MIN_ROW_HEIGHT_DP} | 3 |", clampedMin)
        val clampedMax = assertNotNull(apply(base, noteeRowResized(base, 1, 2000)))
        assertEquals("| Quoi | Prix |\n|---|---|\n| Musée | 12 |\n| Café {h=$NOTEE_TABLE_MAX_ROW_HEIGHT_DP} | 3 |", clampedMax)

        // Reset removes {h=...}
        assertEquals(base, apply(bodyTall, noteeRowResized(bodyTall, 0, null)))

        // Multiple cells carrying h (e.g., manual edit): update reuses first and strips duplicates
        val dup = "| a | b |\n|---|---|\n| 1 | 2 {h=50 bg=blue} |\n| 3 {h=40} | 4 {h=70} |"
        val updatedBody = assertNotNull(apply(dup, noteeRowResized(dup, 0, 96)))
        assertEquals("| a | b |\n|---|---|\n| 1 | 2 {h=96 bg=blue} |\n| 3 {h=40} | 4 {h=70} |", updatedBody)
        val deduped = assertNotNull(apply(updatedBody, noteeRowResized(updatedBody, 1, 60)))
        assertEquals("| a | b |\n|---|---|\n| 1 | 2 {h=96 bg=blue} |\n| 3 {h=60} | 4 |", deduped)
        val cleared = assertNotNull(apply(deduped, noteeRowResized(deduped, 0, null)))
        assertEquals("| a | b |\n|---|---|\n| 1 | 2 {bg=blue} |\n| 3 {h=60} | 4 |", cleared)
    }

    @Test
    fun allColumnsAndAllRowsResizePropagatesPreservesAttributesAndResets() {
        val base = "| Quoi {bg=red} | Prix | Note |\n|---|---|---|\n| Musée {h=80 bg=blue} | 12 | Ok |\n| Café | 3 {h=50} | 4 {h=70} |"
        val allCols = assertNotNull(apply(base, noteeAllColumnsResized(base, 180)))
        assertEquals(
            "| Quoi {bg=red w=180} | Prix {w=180} | Note {w=180} |\n|---|---|---|\n| Musée {h=80 bg=blue} | 12 | Ok |\n| Café | 3 {h=50} | 4 {h=70} |",
            allCols,
        )
        assertEquals(emptyList(), noteeAllColumnsResized(allCols, 180))

        val clampedCols = assertNotNull(apply(base, noteeAllColumnsResized(base, 10)))
        assertEquals(
            "| Quoi {bg=red w=$NOTEE_TABLE_MIN_COLUMN_WIDTH_DP} | Prix {w=$NOTEE_TABLE_MIN_COLUMN_WIDTH_DP} | Note {w=$NOTEE_TABLE_MIN_COLUMN_WIDTH_DP} |\n|---|---|---|\n| Musée {h=80 bg=blue} | 12 | Ok |\n| Café | 3 {h=50} | 4 {h=70} |",
            clampedCols,
        )

        val resetCols = assertNotNull(apply(allCols, noteeAllColumnsResized(allCols, null)))
        assertEquals(base, resetCols)
        assertEquals(emptyList(), noteeAllColumnsResized(base, null))

        val withHeaderH = "| Quoi {h=64} | Prix | Note |\n|---|---|---|\n| Musée {h=80 bg=blue} | 12 | Ok |\n| Café | 3 {h=50} | 4 {h=70} |"
        val allRows = assertNotNull(apply(withHeaderH, noteeAllRowsResized(withHeaderH, 96)))
        assertEquals(
            "| Quoi {h=64} | Prix | Note |\n|---|---|---|\n| Musée {h=96 bg=blue} | 12 | Ok |\n| Café | 3 {h=96} | 4 |",
            allRows,
        )
        assertEquals(emptyList(), noteeAllRowsResized(allRows, 96))

        val clampedRows = assertNotNull(apply(withHeaderH, noteeAllRowsResized(withHeaderH, 2000)))
        assertEquals(
            "| Quoi {h=64} | Prix | Note |\n|---|---|---|\n| Musée {h=$NOTEE_TABLE_MAX_ROW_HEIGHT_DP bg=blue} | 12 | Ok |\n| Café | 3 {h=$NOTEE_TABLE_MAX_ROW_HEIGHT_DP} | 4 |",
            clampedRows,
        )

        val resetRows = assertNotNull(apply(allRows, noteeAllRowsResized(allRows, null)))
        assertEquals(
            "| Quoi {h=64} | Prix | Note |\n|---|---|---|\n| Musée {bg=blue} | 12 | Ok |\n| Café | 3 | 4 |",
            resetRows,
        )
        assertEquals(emptyList(), noteeAllRowsResized(resetRows, null))
    }

    // ---- OTHER WRITES PRESERVE SIZING ----

    @Test
    fun typingClearingPastingAndMovingPreserveSizingAttributes() {
        val table = "| a {w=180 bg=red} | b |\n|---|---|\n| Musée {h=64} | 12 |"
        assertEquals(
            "| a {w=180 bg=red} | b |\n|---|---|\n| Musées {h=64} | 12 |",
            apply(table, noteeCellWrite(table, 0, 0, "Musées")!!.edits),
        )
        assertEquals(
            "| a {w=180 bg=red} | b |\n|---|---|\n| {h=64} | 12 |",
            apply(table, noteeCellsCleared(table, NoteeCellRect(0, 0, 0, 0))),
        )
        assertEquals(
            "| a {w=180 bg=red} | b |\n|---|---|\n| Expo {h=64} | 12 |",
            apply(table, noteeCellsPasted(table, 0, 0, listOf(listOf("Expo")))),
        )
        assertEquals(
            "| b | a {w=180 bg=red} |\n|---|---|\n| 12 | Musée {h=64} |",
            apply(table, noteeColumnMoved(table, 0, right = true)),
        )
        assertEquals(
            "| a {w=180 bg=red} | b |\n|---|---|\n| Musée {h=64} | 12 |\n| Musée {h=64} | 12 |",
            apply(table, noteeRowDuplicated(table, 0)),
        )
    }

    // ---- HTML EXPORTS ----

    @Test
    fun htmlExportsEmitWidthAndHeightStylesWhenSet() {
        val note = "| Quoi {w=180 h=48} | Prix |\n|---|---|\n| Musée {h=72} | 12 |"
        val docHtml = noteToGoogleDocHtml(title = "Test", content = note)
        assertTrue("width: 180px;" in docHtml, docHtml)
        assertTrue("height: 48px;" in docHtml, docHtml)
        assertTrue("height: 72px;" in docHtml, docHtml)
        assertFalse("{w=180" in docHtml, docHtml)
        assertFalse("{h=72" in docHtml, docHtml)

        val fragment = noteePaneSelectionHtml(note, 0, note.length)
        assertNotNull(fragment)
        assertTrue("width: 180px;" in fragment, fragment)
        assertTrue("height: 48px;" in fragment, fragment)
        assertTrue("height: 72px;" in fragment, fragment)
    }
}
