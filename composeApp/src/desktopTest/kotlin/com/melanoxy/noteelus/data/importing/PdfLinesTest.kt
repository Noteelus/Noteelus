package com.melanoxy.noteelus.data.importing

import kotlin.test.Test
import kotlin.test.assertEquals

class PdfLinesTest {

    private fun p(
        text: String,
        x: Double,
        endX: Double = x + text.length * 6.0,
        baseline: Double = 700.0,
        size: Double = 10.0,
        bold: Boolean = false,
        italic: Boolean = false,
        monospace: Boolean = false,
        invisible: Boolean = false,
    ) = PdfTextPiece(
        text = text,
        x = x,
        baseline = baseline,
        endX = endX,
        fontSize = size,
        bold = bold,
        italic = italic,
        monospace = monospace,
        fontId = 1,
        invisible = invisible,
    )

    private fun pageOf(
        pieces: List<PdfTextPiece>,
        width: Double = 595.0,
        height: Double = 842.0,
    ) = PdfPageContent(
        index = 0,
        width = width,
        height = height,
        pieces = pieces,
        images = emptyList(),
        links = emptyList(),
        textNotRead = 0,
        rotatedNotRead = 0,
        imagesNotKept = 0,
        formFields = 0,
        annotations = 0,
        linksNotKept = 0,
        contentUnreadable = 0,
        cutShort = false,
    )

    @Test
    fun spacesAtGapThresholdsAndOverlap() {
        val page = pageOf(
            listOf(
                p("gap01", x = 10.0, endX = 40.0, baseline = 700.0, size = 10.0),
                p("join", x = 41.0, endX = 65.0, baseline = 700.0, size = 10.0), // gap 1.0 = 0.1 * size
                p("gap019", x = 10.0, endX = 40.0, baseline = 680.0, size = 10.0),
                p("join", x = 41.9, endX = 65.0, baseline = 680.0, size = 10.0), // gap 1.9 = 0.19 * size
                p("gap021", x = 10.0, endX = 40.0, baseline = 660.0, size = 10.0),
                p("space", x = 42.1, endX = 70.0, baseline = 660.0, size = 10.0), // gap 2.1 = 0.21 * size
                p("gap30", x = 10.0, endX = 40.0, baseline = 640.0, size = 10.0),
                p("wide", x = 70.0, endX = 100.0, baseline = 640.0, size = 10.0), // gap 30.0 = 3.0 * size
                p("overlap", x = 10.0, endX = 50.0, baseline = 620.0, size = 10.0),
                p("end", x = 48.0, endX = 68.0, baseline = 620.0, size = 10.0), // gap -2.0
            )
        )
        val lines = extractPageLines(page)
        assertEquals(
            listOf("gap01join", "gap019join", "gap021 space", "gap30 wide", "overlapend"),
            lines.map { it.text },
        )
        assertEquals(0, lines[2].wideGapCount)
        assertEquals(1, lines[3].wideGapCount)
    }

    @Test
    fun existingSpaceGlyphIsNeverDoubled() {
        val page = pageOf(
            listOf(
                p("left ", x = 10.0, endX = 40.0, baseline = 700.0, size = 10.0),
                p("right", x = 48.0, endX = 78.0, baseline = 700.0, size = 10.0), // gap = 8.0 > 0.2*10, p ends with ' '
                p("one", x = 10.0, endX = 30.0, baseline = 680.0, size = 10.0),
                p(" two", x = 38.0, endX = 62.0, baseline = 680.0, size = 10.0), // q starts with ' '
            )
        )
        val lines = extractPageLines(page)
        assertEquals(listOf("left right", "one two"), lines.map { it.text })
    }

    @Test
    fun baselineTolerance034JoinsAnd036Splits() {
        val page = pageOf(
            listOf(
                p("main", x = 10.0, endX = 40.0, baseline = 700.0, size = 10.0),
                p("near", x = 45.0, endX = 70.0, baseline = 696.6, size = 10.0), // diff 3.4 = 0.34 * 10
                p("split", x = 10.0, endX = 40.0, baseline = 600.0, size = 10.0),
                p("far", x = 45.0, endX = 70.0, baseline = 596.4, size = 10.0), // diff 3.6 = 0.36 * 10
            )
        )
        val lines = extractPageLines(page)
        assertEquals(listOf("main near", "split", "far"), lines.map { it.text })
    }

    @Test
    fun duplicateFakeBoldPieceIsDropped() {
        val page = pageOf(
            listOf(
                p("Hello", x = 50.0, endX = 80.0, baseline = 700.0, size = 10.0),
                p("Hello", x = 50.5, endX = 80.5, baseline = 700.0, size = 10.0), // |dx| = 0.5 < 0.1 * 10
                p("World", x = 85.0, endX = 115.0, baseline = 700.0, size = 10.0),
                p("Go", x = 10.0, endX = 22.0, baseline = 680.0, size = 10.0),
                p("Go", x = 12.0, endX = 24.0, baseline = 680.0, size = 10.0), // |dx| = 2.0 >= 0.1 * 10, wait overlaps/adjacent
            )
        )
        val lines = extractPageLines(page)
        assertEquals("Hello World", lines[0].text)
        assertEquals("GoGo", lines[1].text)
    }

    @Test
    fun trimmedEdgeGeometryAndLeadingTrailingFlagsForMonospaceAndProportional() {
        // Monospace piece of 10 chars from x=20 to x=120 => char width 10.0. "  word    " trims 2 left, 4 right.
        val page = pageOf(
            listOf(
                p("  word    ", x = 20.0, endX = 120.0, baseline = 700.0, size = 12.0, monospace = true),
                p(" alpha ", x = 10.0, endX = 50.0, baseline = 680.0, size = 10.0, monospace = false),
            )
        )
        val lines = extractPageLines(page)
        assertEquals(2, lines.size)
        assertEquals("word", lines[0].text)
        assertEquals(40.0, lines[0].x, 0.01)
        assertEquals(80.0, lines[0].endX, 0.01)
        assertEquals(true, lines[0].hadLeadingSpace)
        assertEquals(true, lines[0].hadTrailingSpace)

        assertEquals("alpha", lines[1].text)
        assertEquals(12.8, lines[1].x, 0.01)
        assertEquals(47.2, lines[1].endX, 0.01)
    }

    @Test
    fun wideGapVsInteriorCellStartThresholds() {
        val page = pageOf(
            listOf(
                p("A", x = 10.0, endX = 20.0, baseline = 700.0, size = 10.0),
                p("B", x = 30.0, endX = 40.0, baseline = 700.0, size = 10.0), // gap 10 = 1.0 * size (>=0.5, <2.5)
                p("C", x = 70.0, endX = 80.0, baseline = 700.0, size = 10.0), // gap 30 = 3.0 * size (>=2.5)
            )
        )
        val lines = extractPageLines(page)
        assertEquals(1, lines[0].wideGapCount)
        assertEquals(listOf(30.0, 70.0), lines[0].interiorCellStarts)
    }

    @Test
    fun columnsTwoColumnsOfProseAndTableNotColumns() {
        val bodySize = 10.0
        // 5 paired rows of wrapped prose (>= 25 chars per side) plus 2 extra left-only lines; gutter = [240..270] = 30 >= 15
        val prosePieces = mutableListOf<PdfTextPiece>()
        for (i in 0 until 7) {
            val y = 760.0 - i * 14.0
            prosePieces += p("Left column line $i has plenty of prose text", x = 40.0, endX = 240.0, baseline = y, size = bodySize)
            if (i < 5) {
                prosePieces += p("Right column line $i has plenty of text here", x = 270.0, endX = 470.0, baseline = y, size = bodySize)
            }
        }
        val proseLines = extractPageLines(pageOf(prosePieces))
        val proseOrdered = orderPageColumns(proseLines, bodySize).flatMap { it.lines }.map { it.text }
        assertEquals(
            (0 until 7).map { "Left column line $it has plenty of prose text" } +
                (0 until 5).map { "Right column line $it has plenty of text here" },
            proseOrdered,
        )

        // Table rows (app-menu style): >= 4 rows, clear gutters, median < 25 chars per side -> NOT columns!
        val tablePieces = mutableListOf<PdfTextPiece>()
        val rows = listOf(
            Triple("Jour", "Midi", "Soir"),
            Triple("Lundi", "Salade de lentilles", "Soupe de potiron"),
            Triple("Mardi", "Restes de soupe", "Gratin de poireaux"),
            Triple("Mercredi", "Cantine", "Poulet rôti"),
        )
        rows.forEachIndexed { idx, (c1, c2, c3) ->
            val y = 700.0 - idx * 18.0
            tablePieces += p(c1, x = 46.0, endX = 85.0, baseline = y, size = 10.0)
            tablePieces += p(c2, x = 110.0, endX = 200.0, baseline = y, size = 10.0)
            tablePieces += p(c3, x = 230.0, endX = 330.0, baseline = y, size = 10.0)
        }
        val tableLines = extractPageLines(pageOf(tablePieces))
        val tableOrdered = orderPageColumns(tableLines, bodySize).flatMap { it.lines }.map { it.text }
        assertEquals(
            listOf(
                "Jour Midi Soir",
                "Lundi Salade de lentilles Soupe de potiron",
                "Mardi Restes de soupe Gratin de poireaux",
                "Mercredi Cantine Poulet rôti",
            ),
            tableOrdered,
        )
    }

    @Test
    fun columnsSplitIntoBandsByWideTitleAndThreeColumns() {
        val bodySize = 10.0
        val pieces = mutableListOf<PdfTextPiece>()
        // Wide title across gutters at y = 780
        pieces += p("Full width banner heading across all columns of page", x = 40.0, endX = 500.0, baseline = 780.0, size = 16.0)
        // Band 1: 4 paired rows of 3 columns [40..170], [190..320], [340..470] (gutters = 20 >= 15)
        for (i in 0 until 4) {
            val y = 750.0 - i * 14.0
            pieces += p("First col prose row $i long enough here", x = 40.0, endX = 170.0, baseline = y, size = bodySize)
            pieces += p("Second col prose row $i long enough here", x = 190.0, endX = 320.0, baseline = y, size = bodySize)
            pieces += p("Third col prose row $i long enough here", x = 340.0, endX = 470.0, baseline = y, size = bodySize)
        }
        // Wide separator at y = 680
        pieces += p("Second full width section heading spanning the columns", x = 40.0, endX = 500.0, baseline = 680.0, size = 16.0)
        // Band 2: 4 paired rows of 2 columns [40..240], [270..470]
        for (i in 0 until 4) {
            val y = 650.0 - i * 14.0
            pieces += p("Lower left column row $i with enough chars", x = 40.0, endX = 240.0, baseline = y, size = bodySize)
            pieces += p("Lower right column row $i with enough chars", x = 270.0, endX = 470.0, baseline = y, size = bodySize)
        }
        val lines = extractPageLines(pageOf(pieces))
        val ordered = orderPageColumns(lines, bodySize).flatMap { it.lines }.map { it.text }
        val expected = listOf(
            "Full width banner heading across all columns of page",
        ) + (0 until 4).map { "First col prose row $it long enough here" } +
            (0 until 4).map { "Second col prose row $it long enough here" } +
            (0 until 4).map { "Third col prose row $it long enough here" } +
            listOf("Second full width section heading spanning the columns") +
            (0 until 4).map { "Lower left column row $it with enough chars" } +
            (0 until 4).map { "Lower right column row $it with enough chars" }
        assertEquals(expected, ordered)
    }

    @Test
    fun narrowGutterBelow15BodySizeDoesNotSplitColumns() {
        val bodySize = 10.0
        val pieces = mutableListOf<PdfTextPiece>()
        for (i in 0 until 5) {
            val y = 760.0 - i * 14.0
            // gutter = 254 - 240 = 14.0 = 1.4 * bodySize (< 1.5 * bodySize)
            pieces += p("Left segment long enough for test row $i", x = 40.0, endX = 240.0, baseline = y, size = bodySize)
            pieces += p("Right segment long enough for test row $i", x = 254.0, endX = 454.0, baseline = y, size = bodySize)
        }
        val lines = extractPageLines(pageOf(pieces))
        val ordered = orderPageColumns(lines, bodySize).flatMap { it.lines }.map { it.text }
        assertEquals(
            (0 until 5).map { "Left segment long enough for test row $it Right segment long enough for test row $it" },
            ordered,
        )
    }
}
