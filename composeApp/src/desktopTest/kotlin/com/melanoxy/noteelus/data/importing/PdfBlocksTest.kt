package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.testing.core.makeTestJpeg
import kotlin.test.Test
import kotlin.test.assertEquals

class PdfBlocksTest {

    private fun piece(
        text: String,
        x: Double = 50.0,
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

    private fun page(
        index: Int = 0,
        pieces: List<PdfTextPiece>,
        images: List<PdfImagePiece> = emptyList(),
        links: List<PdfLinkArea> = emptyList(),
        linksNotKept: Int = 0,
        width: Double = 595.0,
        height: Double = 842.0,
    ) = PdfPageContent(
        index = index,
        width = width,
        height = height,
        pieces = pieces,
        images = images,
        links = links,
        textNotRead = 0,
        rotatedNotRead = 0,
        imagesNotKept = 0,
        formFields = 0,
        annotations = 0,
        linksNotKept = linksNotKept,
        contentUnreadable = 0,
        cutShort = false,
    )

    private fun renderText(pages: List<PdfPageContent>): ImportedDocument = buildBlocksFromPages(pages)

    @Test
    fun paragraphBreaksByDistance134Vs136OfMedianPitchAndFallback15() {
        // Consecutive pitches: 10, 10, 10 (median = 10), then 13.4 (1.34x -> stays in para) and 13.6 (1.36x -> new para)
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Line one full width", x = 50.0, endX = 450.0, baseline = 700.0),
                        piece("line two full width", x = 50.0, endX = 450.0, baseline = 690.0),
                        piece("line three full width", x = 50.0, endX = 450.0, baseline = 680.0),
                        piece("line four full width", x = 50.0, endX = 450.0, baseline = 670.0),
                        piece("still same para", x = 50.0, endX = 450.0, baseline = 656.6), // gap 13.4 = 1.34 * 10
                        piece("new para here", x = 50.0, endX = 450.0, baseline = 643.0), // gap 13.6 = 1.36 * 10
                    )
                )
            )
        )
        assertEquals(
            "Line one full width line two full width line three full width line four full width still same para\n\nnew para here",
            doc.text { "pic$it.jpg" },
        )

        // Fewer than two pairs fallback (< 2 pairs -> 1.5 * size = 15.0): 14.5 joins, 15.5 splits
        val joinFallback = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("First line", x = 50.0, endX = 450.0, baseline = 700.0, size = 10.0),
                        piece("second line", x = 50.0, endX = 450.0, baseline = 685.5, size = 10.0),
                    )
                )
            )
        )
        assertEquals("First line second line", joinFallback.text { "pic$it.jpg" })

        val splitFallback = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("First line", x = 50.0, endX = 450.0, baseline = 700.0, size = 10.0),
                        piece("second line", x = 50.0, endX = 450.0, baseline = 684.5, size = 10.0),
                    )
                )
            )
        )
        assertEquals("First line\n\nsecond line", splitFallback.text { "pic$it.jpg" })
    }

    @Test
    fun paragraphBreaksAt74PctVs76PctWidthAndIndentAndSizeChange14Vs16() {
        // Column [100..500] => width 400; 74% = 396, 76% = 404.
        val widthDoc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Ref wide body line", x = 100.0, endX = 500.0, baseline = 740.0),
                        piece("Ends at 76 pct", x = 100.0, endX = 404.0, baseline = 728.0),
                        piece("continues 76 pct", x = 100.0, endX = 500.0, baseline = 716.0),
                        piece("Ends at 74 pct", x = 100.0, endX = 396.0, baseline = 704.0),
                        piece("starts new para", x = 100.0, endX = 500.0, baseline = 692.0),
                    )
                )
            )
        )
        assertEquals(
            "Ref wide body line Ends at 76 pct continues 76 pct Ends at 74 pct\n\nstarts new para",
            widthDoc.text { "pic$it.jpg" },
        )

        // Indent > 1.0 * size when prev wasn't indented
        val indentDoc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("First line full", x = 100.0, endX = 500.0, baseline = 740.0, size = 10.0),
                        piece("Small shift joins", x = 109.0, endX = 500.0, baseline = 728.0, size = 10.0),
                        piece("Big indent breaks", x = 111.0, endX = 500.0, baseline = 716.0, size = 10.0),
                    )
                )
            )
        )
        assertEquals(
            "First line full Small shift joins\n\nBig indent breaks",
            indentDoc.text { "pic$it.jpg" },
        )

        // Size change 14% stays in same paragraph (if < 1.15 * body) vs 16% splits
        val sizeDoc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Body line ten", x = 100.0, endX = 500.0, baseline = 740.0, size = 10.0),
                        piece("Plus 14 pct", x = 100.0, endX = 500.0, baseline = 726.0, size = 11.4),
                        piece("Next ten", x = 100.0, endX = 500.0, baseline = 712.0, size = 10.0),
                        piece("Body plus 16 pct", x = 100.0, endX = 500.0, baseline = 696.0, size = 11.6),
                    )
                )
            )
        )
        // Plus 11.6 >= 1.15 * 10 (body=10 because most chars at 10) becomes Heading
        assertEquals(
            "Body line ten Plus 14 pct Next ten\n\n# Body plus 16 pct",
            sizeDoc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun hyphenJoinsLowercaseOnlyAndSoftHyphenAndLoneHyphen() {
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Un exem-", x = 50.0, endX = 110.0, baseline = 740.0),
                        piece("ple simple", x = 50.0, endX = 450.0, baseline = 728.0),
                        piece("autre exem-", x = 50.0, endX = 450.0, baseline = 716.0),
                        piece("Ple majuscule", x = 50.0, endX = 450.0, baseline = 704.0),
                        piece("un tiret -", x = 50.0, endX = 120.0, baseline = 692.0),
                        piece("suite ici", x = 50.0, endX = 450.0, baseline = 680.0),
                        piece("doux\u00AD", x = 50.0, endX = 100.0, baseline = 668.0),
                        piece("mot", x = 50.0, endX = 450.0, baseline = 656.0),
                    )
                )
            )
        )
        assertEquals(
            "Un exemple simple autre exem- Ple majuscule un tiret -\n\nsuite ici douxmot",
            doc.text { "pic$it.jpg" },
        )
        val u2010Doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("cou\u2010", x = 50.0, endX = 450.0, baseline = 740.0),
                        piece("pure", x = 50.0, endX = 450.0, baseline = 728.0),
                        piece("autre -", x = 50.0, endX = 450.0, baseline = 716.0),
                        piece("suite", x = 50.0, endX = 450.0, baseline = 704.0),
                    )
                )
            )
        )
        assertEquals(
            "coupure autre - suite",
            u2010Doc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun pageBreakJoinsAt90PctWidthAndStopsWhenShortOrIndented() {
        val joined = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Line reaching end of page zero cleanly", x = 50.0, endX = 450.0, baseline = 100.0),
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("continues on page one", x = 50.0, endX = 250.0, baseline = 780.0),
                    ),
                ),
            )
        )
        assertEquals("Line reaching end of page zero cleanly continues on page one", joined.text { "pic$it.jpg" })

        val shortNotJoined = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Full ref line on page", x = 50.0, endX = 450.0, baseline = 112.0),
                        piece("Ends around eighty pct", x = 50.0, endX = 370.0, baseline = 100.0), // 80% < 90%
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("Separate paragraph on page two", x = 50.0, endX = 450.0, baseline = 780.0),
                    ),
                ),
            )
        )
        assertEquals(
            "Full ref line on page Ends around eighty pct\n\nSeparate paragraph on page two",
            shortNotJoined.text { "pic$it.jpg" },
        )

        val indentedNotJoined = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Line reaching full width at bottom", x = 50.0, endX = 450.0, baseline = 100.0),
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("Indented paragraph", x = 80.0, endX = 250.0, baseline = 780.0),
                        piece("Normal margin line below", x = 50.0, endX = 450.0, baseline = 750.0),
                    ),
                ),
            )
        )
        assertEquals(
            "Line reaching full width at bottom\n\nIndented paragraph\n\nNormal margin line below",
            indentedNotJoined.text { "pic$it.jpg" },
        )
    }

    @Test
    fun headingsBoundariesLinesAndFourSizes() {
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Level one heading", x = 50.0, endX = 250.0, baseline = 780.0, size = 30.0, bold = true),
                        piece("Level two wrapped", x = 50.0, endX = 180.0, baseline = 740.0, size = 20.0),
                        piece("second line", x = 50.0, endX = 140.0, baseline = 716.0, size = 20.0),
                        piece("Level three", x = 50.0, endX = 160.0, baseline = 680.0, size = 15.0),
                        piece("Fourth size also level three", x = 50.0, endX = 220.0, baseline = 650.0, size = 12.0),
                        piece("Not heading 114x", x = 50.0, endX = 200.0, baseline = 620.0, size = 11.4),
                        piece("First of three large lines full width", x = 50.0, endX = 450.0, baseline = 580.0, size = 15.0),
                        piece("Second of three large lines full width", x = 50.0, endX = 450.0, baseline = 562.0, size = 15.0),
                        piece("Third of three large lines", x = 50.0, endX = 250.0, baseline = 544.0, size = 15.0),
                        piece(
                            "Body text to set body size cleanly at ten points with plenty of characters repeated across the line so ten is dominant.",
                            x = 50.0,
                            endX = 450.0,
                            baseline = 500.0,
                            size = 10.0,
                        ),
                        piece(
                            "Second body line to reinforce dominant ten point body font size in the whole document right here.",
                            x = 50.0,
                            endX = 450.0,
                            baseline = 486.0,
                            size = 10.0,
                        ),
                    )
                )
            )
        )
        assertEquals(
            listOf(
                "# Level one heading",
                "## Level two wrapped second line",
                "### Level three",
                "### Fourth size also level three",
                "Not heading 114x",
                "First of three large lines full width Second of three large lines full width Third of three large lines",
                "Body text to set body size cleanly at ten points with plenty of characters repeated across the line so ten is dominant. Second body line to reinforce dominant ten point body font size in the whole document right here.",
            ).joinToString("\n\n"),
            doc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun quotesDecidedBeforeHeadingsAndMerged() {
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Big italic quote", x = 60.0, endX = 250.0, baseline = 760.0, size = 20.0, italic = true),
                        piece("Second quote paragraph", x = 60.0, endX = 250.0, baseline = 730.0, size = 10.0, italic = true),
                        piece("Normal body text sets margin and not-all-italic", x = 50.0, endX = 450.0, baseline = 690.0, size = 10.0),
                    )
                )
            )
        )
        assertEquals(
            "> Big italic quote\n>\n> Second quote paragraph\n\nNormal body text sets margin and not-all-italic",
            doc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun listsMarkersLevelsContinuationsAndCrossPage() {
        val bullets = listOf('•', '◦', '▪', '▫', '‣', '●', '○', '■', '□', '➢', '►', '¤', '·', '–', '—', '-', '*')
        val bulletPieces = bullets.mapIndexed { idx, glyph ->
            piece("$glyph item $idx", x = 50.0, endX = 160.0, baseline = 780.0 - idx * 14.0)
        } + piece("After bullets", x = 50.0, endX = 160.0, baseline = 780.0 - bullets.size * 14.0 - 10.0)
        val bulletDoc = renderText(listOf(page(pieces = bulletPieces)))
        assertEquals(
            bullets.indices.joinToString("\n") { "- item $it" } + "\n\nAfter bullets",
            bulletDoc.text { "pic$it.jpg" },
        )

        // Nested levels (distinct > 0.8 * size, max 3), continuations, numbered 1., 12), a), cross-page numbered list
        val nestedDoc = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("1.", x = 40.0, endX = 48.0, baseline = 780.0),
                        piece("First line of item", x = 58.0, endX = 450.0, baseline = 780.0),
                        piece("continues indented", x = 58.0, endX = 160.0, baseline = 766.0),
                        piece("12)", x = 60.0, endX = 72.0, baseline = 752.0), // level 1 (+20 > 8)
                        piece("Nested level one", x = 76.0, endX = 180.0, baseline = 752.0),
                        piece("a)", x = 80.0, endX = 88.0, baseline = 738.0), // level 2 (+20 > 8)
                        piece("Lettered level two", x = 94.0, endX = 200.0, baseline = 738.0),
                        piece("•", x = 100.0, endX = 106.0, baseline = 724.0), // level 3 (+20 > 8)
                        piece("Max level three", x = 112.0, endX = 210.0, baseline = 724.0),
                        piece("-", x = 120.0, endX = 126.0, baseline = 710.0), // clamped at level 3
                        piece("Clamped level three", x = 132.0, endX = 230.0, baseline = 710.0),
                        piece("2.", x = 40.0, endX = 48.0, baseline = 100.0),
                        piece("Item before break", x = 58.0, endX = 200.0, baseline = 100.0),
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("3.", x = 40.0, endX = 48.0, baseline = 780.0),
                        piece("Item after break", x = 58.0, endX = 200.0, baseline = 780.0),
                        piece("Plain line at margin ends list", x = 40.0, endX = 250.0, baseline = 766.0),
                    ),
                ),
            )
        )
        assertEquals(
            listOf(
                "1. First line of item continues indented",
                "  12. Nested level one",
                "    1. Lettered level two",
                "      - Max level three",
                "      - Clamped level three",
                "2. Item before break",
                "3. Item after break",
            ).joinToString("\n") + "\n\nPlain line at margin ends list",
            nestedDoc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun runningHeadsRulesAndJitter2PtVs5Pt() {
        // 1 page: nothing dropped
        val onePage = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Page 1", x = 50.0, endX = 90.0, baseline = 40.0),
                        piece("Body line", x = 50.0, endX = 120.0, baseline = 500.0),
                    ),
                )
            )
        )
        assertEquals("Body line\n\nPage 1", onePage.text { "pic$it.jpg" })
        assertEquals(emptyMap(), onePage.losses)

        // 3 pages: footer on pages 0 & 1 (jitter 2 pt <= 3) -> dropped once; header on p0 & p2 (5pt jitter) -> kept; footer at y=40 on p2 (1 of 3) -> kept
        val threePages = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Header A", x = 50.0, endX = 100.0, baseline = 800.0),
                        piece("Body zero", x = 50.0, endX = 110.0, baseline = 500.0),
                        piece("Footer 1", x = 50.0, endX = 100.0, baseline = 40.0),
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("Body one", x = 50.0, endX = 110.0, baseline = 500.0),
                        piece("Footer 2", x = 50.0, endX = 100.0, baseline = 42.0), // 2 pt diff -> matches pages 0..1
                    ),
                ),
                page(
                    index = 2,
                    pieces = listOf(
                        piece("Header A", x = 50.0, endX = 100.0, baseline = 805.0), // 5 pt diff -> kept!
                        piece("Body two", x = 50.0, endX = 110.0, baseline = 500.0),
                        piece("Rare 3", x = 50.0, endX = 100.0, baseline = 40.0), // 1 of 3 -> kept!
                    ),
                ),
            )
        )
        assertEquals(
            "Header A\n\nBody zero\n\nBody one\n\nHeader A\n\nBody two\n\nRare 3",
            threePages.text { "pic$it.jpg" },
        )
        assertEquals(mapOf(ImportLoss.HeadersAndFooters to 1), threePages.losses)

        // 2 pages: matching header on both pages is dropped; 3-page cluster keeps 5 pt outlier
        val twoPages = renderText(
            listOf(
                page(
                    index = 0,
                    pieces = listOf(
                        piece("Page 1", x = 50.0, endX = 100.0, baseline = 800.0),
                        piece("First body", x = 50.0, endX = 120.0, baseline = 500.0),
                    ),
                ),
                page(
                    index = 1,
                    pieces = listOf(
                        piece("Page 2", x = 50.0, endX = 100.0, baseline = 802.0),
                        piece("Second body", x = 50.0, endX = 120.0, baseline = 500.0),
                    ),
                ),
            )
        )
        assertEquals("First body\n\nSecond body", twoPages.text { "pic$it.jpg" })
        assertEquals(mapOf(ImportLoss.HeadersAndFooters to 1), twoPages.losses)

        val clusterPlusOutlier = renderText(
            listOf(
                page(index = 0, pieces = listOf(piece("Head", x = 50.0, endX = 90.0, baseline = 800.0), piece("A", x = 50.0, endX = 60.0, baseline = 500.0))),
                page(index = 1, pieces = listOf(piece("Head", x = 50.0, endX = 90.0, baseline = 801.0), piece("B", x = 50.0, endX = 60.0, baseline = 500.0))),
                page(index = 2, pieces = listOf(piece("Head", x = 50.0, endX = 90.0, baseline = 805.0), piece("C", x = 50.0, endX = 60.0, baseline = 500.0))),
            )
        )
        assertEquals("A\n\nB\n\nHead\n\nC", clusterPlusOutlier.text { "pic$it.jpg" })
        assertEquals(mapOf(ImportLoss.HeadersAndFooters to 1), clusterPlusOutlier.losses)
    }

    @Test
    fun tablesSharedWideGapsUnalignedAndListItemWithWideGap() {
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        // Shared 2 interior cell starts -> 1 Table run
                        piece("ColA", x = 40.0, endX = 70.0, baseline = 740.0),
                        piece("ColB", x = 120.0, endX = 150.0, baseline = 740.0),
                        piece("ColC", x = 220.0, endX = 250.0, baseline = 740.0),
                        piece("Val1", x = 40.0, endX = 70.0, baseline = 720.0),
                        piece("Val2", x = 120.0, endX = 150.0, baseline = 720.0),
                        piece("Val3", x = 220.0, endX = 250.0, baseline = 720.0),
                        // Non-aligned rows -> NOT table
                        piece("Left", x = 40.0, endX = 70.0, baseline = 680.0),
                        piece("Mid1", x = 100.0, endX = 130.0, baseline = 680.0),
                        piece("End1", x = 180.0, endX = 210.0, baseline = 680.0),
                        piece("Left", x = 40.0, endX = 70.0, baseline = 660.0),
                        piece("Mid2", x = 140.0, endX = 170.0, baseline = 660.0),
                        piece("End2", x = 260.0, endX = 290.0, baseline = 660.0),
                        // List items with wide gaps -> List, NOT table
                        piece("-", x = 40.0, endX = 46.0, baseline = 620.0),
                        piece("KeyA", x = 80.0, endX = 105.0, baseline = 620.0),
                        piece("InfoA", x = 160.0, endX = 190.0, baseline = 620.0),
                        piece("-", x = 40.0, endX = 46.0, baseline = 600.0),
                        piece("KeyB", x = 80.0, endX = 105.0, baseline = 600.0),
                        piece("InfoB", x = 160.0, endX = 190.0, baseline = 600.0),
                    )
                )
            )
        )
        assertEquals(
            listOf(
                "ColA ColB ColC\nVal1 Val2 Val3",
                "Left Mid1 End1",
                "Left Mid2 End2",
                "- KeyA InfoA\n- KeyB InfoB",
            ).joinToString("\n\n"),
            doc.text { "pic$it.jpg" },
        )
        assertEquals(mapOf(ImportLoss.TablesFlattened to 1), doc.losses)
    }

    @Test
    fun picturesPlacedAboveAfterParagraphAndInSecondColumn() {
        val jpeg1 = makeTestJpeg(40, 30)
        val jpeg2 = makeTestJpeg(40, 30)
        val jpeg3 = makeTestJpeg(40, 30)
        val imgTop = PdfImagePiece(x = 40.0, y = 760.0, width = 80.0, height = 40.0, jpeg = jpeg1, pixelsWide = 40, pixelsHigh = 30) // top=800
        val imgBetweenCols = PdfImagePiece(x = 300.0, y = 600.0, width = 80.0, height = 40.0, jpeg = jpeg2, pixelsWide = 40, pixelsHigh = 30) // top=640, right col
        val imgBottomLeft = PdfImagePiece(x = 40.0, y = 400.0, width = 80.0, height = 40.0, jpeg = jpeg3, pixelsWide = 40, pixelsHigh = 30) // top=440, left col

        val pieces = mutableListOf<PdfTextPiece>()
        // 4 paired prose rows above y=640 across cols [40..240] and [270..470]
        for (i in 0 until 4) {
            val y = 740.0 - i * 14.0 // 740, 726, 712, 698 (all >= 640!)
            pieces += piece("Left upper prose line $i filling column width", x = 40.0, endX = 240.0, baseline = y)
            pieces += piece("Right upper prose line $i filling column width", x = 270.0, endX = 470.0, baseline = y)
        }
        // Lower lines in both cols at y=580 (separated by gap > 1.35 * 14 = 18.9 from y=698)
        pieces += piece("Left lower para", x = 40.0, endX = 240.0, baseline = 580.0)
        pieces += piece("Right lower para", x = 270.0, endX = 470.0, baseline = 580.0)

        val doc = renderText(listOf(page(pieces = pieces, images = listOf(imgTop, imgBottomLeft, imgBetweenCols))))
        assertEquals(
            listOf(
                "![](pic0.jpg)",
                "Left upper prose line 0 filling column width Left upper prose line 1 filling column width Left upper prose line 2 filling column width Left upper prose line 3 filling column width",
                "Left lower para",
                "![](pic1.jpg)",
                "Right upper prose line 0 filling column width Right upper prose line 1 filling column width Right upper prose line 2 filling column width Right upper prose line 3 filling column width",
                "![](pic2.jpg)",
                "Right lower para",
            ).joinToString("\n\n"),
            doc.text { "pic$it.jpg" },
        )
    }

    @Test
    fun stylesInlineBoldCodeMonospaceAndAllBoldStripped() {
        val mixed = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Normal ", x = 50.0, endX = 90.0, baseline = 740.0),
                        piece("bold", x = 90.0, endX = 115.0, baseline = 740.0, bold = true),
                        piece(" and ", x = 115.0, endX = 140.0, baseline = 740.0),
                        piece("codeSpan", x = 140.0, endX = 180.0, baseline = 740.0, monospace = true),
                        piece(" text.", x = 180.0, endX = 450.0, baseline = 740.0),
                        piece("val x = 1", x = 50.0, endX = 110.0, baseline = 710.0, monospace = true),
                        piece("val y = 2", x = 50.0, endX = 110.0, baseline = 696.0, monospace = true),
                    )
                )
            )
        )
        assertEquals(
            "Normal **bold** and `codeSpan` text.\n\n```\nval x = 1\nval y = 2\n```",
            mixed.text { "pic$it.jpg" },
        )

        val allBold = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Every word is bold here", x = 50.0, endX = 200.0, baseline = 740.0, bold = true),
                    )
                )
            )
        )
        assertEquals("Every word is bold here", allBold.text { "pic$it.jpg" })

        val mostlyMono = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Almost every character is monospace text", x = 50.0, endX = 260.0, baseline = 740.0, monospace = true),
                    )
                )
            )
        )
        assertEquals("Almost every character is monospace text", mostlyMono.text { "pic$it.jpg" })
    }

    @Test
    fun linksByStartPointCenterSchemeAndUnmatchedLoss() {
        val doc = renderText(
            listOf(
                page(
                    pieces = listOf(
                        piece("Visit long linked sentence extending far right.", x = 60.0, endX = 368.0, baseline = 700.0),
                        piece("Centered", x = 60.0, endX = 140.0, baseline = 660.0), // center=100
                        piece("Email", x = 60.0, endX = 100.0, baseline = 620.0),
                    ),
                    links = listOf(
                        PdfLinkArea(left = 60.0, bottom = 698.0, right = 180.0, top = 712.0, uri = "HTTPS://example.org/a"),
                        PdfLinkArea(left = 95.0, bottom = 658.0, right = 110.0, top = 672.0, uri = "http://example.org/center"),
                        PdfLinkArea(left = 60.0, bottom = 618.0, right = 120.0, top = 632.0, uri = "mailto:a@b.c"),
                        PdfLinkArea(left = 400.0, bottom = 400.0, right = 450.0, top = 420.0, uri = "https://unmatched.org"),
                    ),
                    linksNotKept = 1,
                )
            )
        )
        assertEquals(
            "[Visit long linked sentence extending far right.](HTTPS://example.org/a)\n\n" +
                "[Centered](http://example.org/center)\n\n" +
                "Email",
            doc.text { "pic$it.jpg" },
        )
        assertEquals(mapOf(ImportLoss.LinksNotKept to 3), doc.losses)
    }
}
