package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.NoteeTableAlignment
import com.melanoxy.noteelus.core.notee.noteeShownStylesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImportWriterTest {

    private fun docOf(vararg blocks: ImportBlock, pictures: List<ImportedPicture> = emptyList()): ImportedDocument =
        ImportedDocument(
            title = firstHeadingText(blocks.toList()),
            pictures = pictures,
            readerLosses = emptyMap(),
            blocks = blocks.toList(),
        )

    private fun plain(text: String) = InlinePiece.Text(text, TextStyle())

    @Test
    fun emptyParagraphsAndBlockSpacingAndLineEnds() {
        val doc = docOf(
            ImportBlock.Paragraph(emptyList()),
            ImportBlock.Paragraph(listOf(plain("Premier bloc."))),
            ImportBlock.Paragraph(listOf(plain("   "))),
            ImportBlock.Paragraph(listOf(plain("Deuxième "), plain("bloc."), InlinePiece.Break, plain("Ligne deux."))),
        )
        val out = doc.text { "p$it.png" }
        assertEquals("Premier bloc.\n\nDeuxième bloc.\nLigne deux.", out)
        assertTrue(!out.startsWith("\uFEFF"))
        assertTrue(!out.endsWith("\n"))
        val blocks = parseNoteeBlocks(out).filterNot { it is NoteeBlock.Blank }
        assertEquals(2, blocks.size)
        assertIs<NoteeBlock.Paragraph>(blocks[0])
        assertIs<NoteeBlock.Paragraph>(blocks[1])
    }

    @Test
    fun headingsAllLevelsAndSingleLineAndTitleFallback() {
        val doc = docOf(
            ImportBlock.Heading(1, listOf(plain("Un"), InlinePiece.Break, plain("titre"))),
            ImportBlock.Heading(2, listOf(InlinePiece.Text("Sous", TextStyle(bold = true)))),
            ImportBlock.Heading(6, listOf(plain("Six"))),
            ImportBlock.Heading(9, listOf(plain("Clamped"))),
        )
        assertEquals("Un titre", doc.title)
        val out = doc.text { "p$it.png" }
        assertEquals("# Un titre\n\n## Sous\n\n###### Six\n\n###### Clamped", out)
        val blocks = parseNoteeBlocks(out).filterNot { it is NoteeBlock.Blank }.filterIsInstance<NoteeBlock.Title>()
        assertEquals(listOf(1, 2, 6, 6), blocks.map { it.level })
        assertEquals("Un titre", parseNoteeInline(blocks[0].text).text)
        assertEquals("Sous", parseNoteeInline(blocks[1].text).text)
        assertTrue(noteeShownStylesOf(parseNoteeInline(blocks[1].text)).flatten().none { it == NoteeSpan.Bold::class })
    }

    @Test
    fun plainEscapesEverySyntaxRule() {
        val doc = docOf(
            ImportBlock.Paragraph(listOf(plain("*italic* **bold** 2*3*4"))),
            ImportBlock.Paragraph(listOf(plain("~~strike~~ `code` C:\\dir\\file"))),
            ImportBlock.Paragraph(listOf(plain("a | b | c"))),
            ImportBlock.Paragraph(listOf(plain("\$budget \${a + b} 5\$"))),
            ImportBlock.Paragraph(listOf(plain("# Not a heading"))),
            ImportBlock.Paragraph(listOf(plain("::var[x]{k=1} and :red[foo]"))),
            ImportBlock.Paragraph(listOf(plain("> Not a quote"))),
            ImportBlock.Paragraph(listOf(plain("1. Not a list"))),
            ImportBlock.Paragraph(listOf(plain("2) Also not a list"))),
            ImportBlock.Paragraph(listOf(plain("- Not a bullet"))),
            ImportBlock.Paragraph(listOf(plain("---"))),
            ImportBlock.Paragraph(listOf(plain("```kotlin"))),
            ImportBlock.Paragraph(listOf(plain("Table: prix"))),
            ImportBlock.Paragraph(listOf(plain("a -> b and [lbl](https://ex.com)"))),
            ImportBlock.Paragraph(listOf(plain("Voir https://example.org/test"))),
        )
        val out = doc.text { "p$it.png" }
        val expected = listOf(
            "\\*italic\\* \\*\\*bold\\*\\* 2\\*3\\*4",
            "\\~\\~strike\\~\\~ \\`code\\` C:\\\\dir\\\\file",
            "a \\| b \\| c",
            "\\\$budget \\\${a + b} 5\\\$",
            "\\# Not a heading",
            "\\::var\\[x\\]{k=1} and :red\\[foo\\]",
            "\\> Not a quote",
            "1\\. Not a list",
            "2\\) Also not a list",
            "\\- Not a bullet",
            "\\---",
            "\\`\\`\\`kotlin",
            "Table\\: prix",
            "a -\\> b and \\[lbl\\](https\\://ex.com)",
            "Voir https\\://example.org/test",
        ).joinToString("\n\n")
        assertEquals(expected, out)

        val parsedBlocks = parseNoteeBlocks(out).filterIsInstance<NoteeBlock.Paragraph>()
        assertEquals(15, parsedBlocks.size)
        val expectedShown = listOf(
            "*italic* **bold** 2*3*4",
            "~~strike~~ `code` C:\\dir\\file",
            "a | b | c",
            "\$budget \${a + b} 5\$",
            "# Not a heading",
            "::var[x]{k=1} and :red[foo]",
            "> Not a quote",
            "1. Not a list",
            "2) Also not a list",
            "- Not a bullet",
            "---",
            "```kotlin",
            "Table: prix",
            "a -> b and [lbl](https://ex.com)",
            "Voir https://example.org/test",
        )
        parsedBlocks.forEachIndexed { index, block ->
            val inline = parseNoteeInline(out.substring(block.start, block.end))
            assertEquals(expectedShown[index], inline.text)
            assertTrue(inline.spans.isEmpty(), "Expected no spans for line $index: ${inline.spans}")
        }
    }

    @Test
    fun inlineMarksColoursHighlightCodeAndLinks() {
        val doc = docOf(
            ImportBlock.Paragraph(
                listOf(
                    InlinePiece.Text(" gras ", TextStyle(bold = true)),
                    InlinePiece.Text("italique", TextStyle(italic = true)),
                    plain(" "),
                    InlinePiece.Text("barré", TextStyle(strike = true)),
                    plain(" "),
                    InlinePiece.Text("souligné", TextStyle(underline = true)),
                    plain(" "),
                    InlinePiece.Text("surligné", TextStyle(highlight = true)),
                )
            ),
            ImportBlock.Paragraph(
                listOf(
                    InlinePiece.Text("rouge", TextStyle(colour = NoteeColor.Red)),
                    plain(" "),
                    InlinePiece.Text("vert", TextStyle(colour = NoteeColor.Green)),
                    plain(" "),
                    InlinePiece.Text("bleu", TextStyle(colour = NoteeColor.Blue)),
                    plain(" "),
                    InlinePiece.Text("a*b", TextStyle(bold = true, italic = true)),
                )
            ),
            ImportBlock.Paragraph(
                listOf(
                    InlinePiece.Text("`tick`", TextStyle(code = true)),
                    plain(" "),
                    InlinePiece.Text("a`b", TextStyle(code = true)),
                )
            ),
            ImportBlock.Paragraph(
                listOf(
                    InlinePiece.Text("web s", TextStyle(link = "https://example.org")),
                    plain(" "),
                    InlinePiece.Text("espace", TextStyle(link = "http://example.org/a b")),
                    plain(" "),
                    InlinePiece.Text("", TextStyle(link = "https://nolabel.org")),
                    plain(" "),
                    InlinePiece.Text("mail", TextStyle(link = "mailto:info@example.org")),
                )
            ),
        )
        val rendered = doc.render { "p$it.png" }
        val out = rendered.text
        val expected = listOf(
            " **gras** *italique* ~~barré~~ :u[souligné] :hl[surligné]",
            ":red[rouge] :green[vert] :blue[bleu] ***a\\*b***",
            "`` `tick` `` ``a`b``",
            "[web s](https://example.org) [espace](http://example.org/a%20b) [https\\://nolabel.org](https://nolabel.org) mail",
        ).joinToString("\n\n")
        assertEquals(expected, out)

        // mailto: is rejected by NoteeInline (parser wins) and counted in LinksNotKept via render().losses.
        assertEquals(1, rendered.losses[ImportLoss.LinksNotKept])
        assertTrue(doc.losses.isEmpty())

        val paragraphs = parseNoteeBlocks(out).filterIsInstance<NoteeBlock.Paragraph>()
        assertEquals(4, paragraphs.size)
        val line3 = parseNoteeInline(out.substring(paragraphs[2].start, paragraphs[2].end))
        assertEquals("`tick` a`b", line3.text)
        assertEquals(2, line3.spans.filterIsInstance<NoteeSpan.Code>().size)

        val line4 = parseNoteeInline(out.substring(paragraphs[3].start, paragraphs[3].end))
        assertEquals("web s espace https://nolabel.org mail", line4.text)
        val links = line4.spans.filterIsInstance<NoteeSpan.Link>()
        assertEquals(listOf("https://example.org", "http://example.org/a%20b", "https://nolabel.org"), links.map { it.url })
    }

    @Test
    fun listsNestedNumberedCheckedAndEscapedCheckboxLookalike() {
        val doc = docOf(
            ImportBlock.ItemList(
                listOf(
                    ListItem(0, ItemKind.Bullet, content = listOf(plain("[ ] not a check"))),
                    ListItem(1, ItemKind.Numbered, number = 5, content = listOf(plain("cinq"), InlinePiece.Break, plain("- suite"))),
                    ListItem(1, ItemKind.Numbered, number = null, content = listOf(plain("six"))),
                    ListItem(0, ItemKind.Check, checked = false, content = listOf(plain("à faire"))),
                    ListItem(7, ItemKind.Check, checked = true, content = listOf(plain("fait"))),
                )
            )
        )
        val out = doc.text { "p$it.png" }
        val expected = listOf(
            "- \\[ \\] not a check",
            "  5. cinq",
            "    \\- suite",
            "  6. six",
            "- [ ] à faire",
            "              - [x] fait",
        ).joinToString("\n")
        assertEquals(expected, out)

        val blocks = parseNoteeBlocks(out).filterNot { it is NoteeBlock.Blank }
        assertEquals(1, blocks.size)
        val list = assertIs<NoteeBlock.ItemList>(blocks.single())
        assertEquals(5, list.items.size)
        assertNull(list.items[0].box)
        assertEquals("[ ] not a check", parseNoteeInline(list.items[0].text).text)
        assertEquals("5.", list.items[1].number)
        assertEquals("cinq\n- suite", parseNoteeInline(list.items[1].text).text)
        assertEquals("6.", list.items[2].number)
        assertEquals(false, list.items[3].isChecked)
        assertEquals(true, list.items[4].isChecked)
        assertEquals(1, list.items[4].level) // Parser assigns relative depth when jumping directly from level 0 to 7.
    }

    @Test
    fun quotesCodeBlocksRulesTablesAndPictures() {
        val doc = docOf(
            ImportBlock.Quote(
                listOf(
                    listOf(plain("Première citation"), InlinePiece.Break, plain("suite")),
                    listOf(plain("Deuxième paragraphe")),
                )
            ),
            ImportBlock.Code("fun f() = \"```\""),
            ImportBlock.Rule,
            ImportBlock.Table(
                rows = listOf(
                    listOf(listOf(plain("Nom")), listOf(plain("A|B")), listOf(plain("Val"))),
                    listOf(listOf(plain("=1+1")), listOf(plain("{bg=red}")), listOf(InlinePiece.Text("ok", TextStyle(bold = true)))),
                ),
                alignments = listOf(TableAlignment.Left, TableAlignment.Center, TableAlignment.Right),
            ),
            ImportBlock.Paragraph(listOf(InlinePiece.Picture(0, "carte [1]"))),
            ImportBlock.Paragraph(listOf(plain("Avant "), InlinePiece.Picture(1, "soleil"), plain(" après"))),
        )
        val out = doc.text { "img$it.png" }
        val expected = listOf(
            "> Première citation\n> suite\n>\n> Deuxième paragraphe",
            "````\nfun f() = \"```\"\n````",
            "---",
            "| Nom | A\\|B | Val |\n| :--- | :---: | ---: |\n| \\=1+1 | \\{bg=red} | **ok** |",
            "![carte \\[1\\]](img0.png)",
            "Avant",
            "![soleil](img1.png)",
            "après",
        ).joinToString("\n\n")
        assertEquals(expected, out)

        val blocks = parseNoteeBlocks(out).filterNot { it is NoteeBlock.Blank }
        val quote = assertIs<NoteeBlock.Quote>(blocks[0])
        assertEquals("Première citation\nsuite\n\nDeuxième paragraphe", quote.text)

        val code = assertIs<NoteeBlock.Code>(blocks[1])
        assertEquals("fun f() = \"```\"", code.code)

        assertIs<NoteeBlock.Divider>(blocks[2])

        val table = assertIs<NoteeBlock.Table>(blocks[3])
        assertEquals(
            listOf(NoteeTableAlignment.Left, NoteeTableAlignment.Center, NoteeTableAlignment.Right),
            table.columns.map { it.alignment },
        )
        assertEquals("=1+1", parseNoteeInline(table.rows[0].cells[0].text).text)
        assertEquals("{bg=red}", parseNoteeInline(table.rows[0].cells[1].text).text)
        assertNull(table.rows[0].cells[1].settings)

        val embed1 = assertIs<NoteeBlock.Paragraph>(blocks[4])
        val embed1Text = out.substring(embed1.start, embed1.end)
        assertNotNull(readNoteeEmbeds(embed1Text))
        assertEquals("carte [1]", readNoteeEmbeds(embed1Text)!!.single().alt)

        val embed2 = assertIs<NoteeBlock.Paragraph>(blocks[6])
        val embed2Text = out.substring(embed2.start, embed2.end)
        assertNotNull(readNoteeEmbeds(embed2Text))
        assertEquals("soleil", readNoteeEmbeds(embed2Text)!!.single().alt)
    }

    @Test
    fun pictureCollectorCapsAt300AndSniffsFormats() {
        val losses = LossCounter()
        val store = PictureCollector()
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val gifHeader = "GIF89a".encodeToByteArray()
        val webpHeader = "RIFF\u0000\u0000\u0000\u0000WEBP".encodeToByteArray()
        val heicHeader = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'h'.code.toByte(), 'e'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte())

        assertEquals(0, store.add(pngHeader, "photo.bmp", losses))
        assertEquals("photo.png", store.pictures[0].name)
        assertEquals(1, store.add(jpgHeader, null, losses))
        assertTrue(store.pictures[1].name.endsWith(".jpg"))
        assertEquals(2, store.add(gifHeader, "anim", losses))
        assertEquals("anim.gif", store.pictures[2].name)
        assertEquals(3, store.add(webpHeader, "pic.webp", losses))
        assertEquals("pic.webp", store.pictures[3].name)
        assertEquals(4, store.add(heicHeader, "iphone", losses))
        assertEquals("iphone.heic", store.pictures[4].name)

        // Unsupported image format is counted as PicturesNotKept.
        assertNull(store.add("<svg></svg>".encodeToByteArray(), "vec.svg", losses))
        assertEquals(1, losses.snapshot()[ImportLoss.PicturesNotKept])

        repeat(295) {
            assertNotNull(store.add(pngHeader, null, losses))
        }
        assertEquals(300, store.pictures.size)
        assertNull(store.add(pngHeader, "extra.png", losses))
        assertEquals(1, losses.snapshot()[ImportLoss.CutShort])
    }

    @Test
    fun guardFallsBackToPlainTextWhenMarksCannotParse() {
        // Bold immediately after a letter cannot open in NoteeInline; writer guard must fall back safely.
        val doc = docOf(
            ImportBlock.Paragraph(
                listOf(
                    plain("foo"),
                    InlinePiece.Text("bar", TextStyle(bold = true)),
                )
            )
        )
        val rendered = doc.render { "p$it.png" }
        val out = rendered.text
        val parsed = parseNoteeInline(out)
        assertEquals("foobar", parsed.text)
        assertTrue(noteeShownStylesOf(parsed).all { it.isEmpty() })
        assertTrue((rendered.losses[ImportLoss.StylesNotKept] ?: 0) > 0)
        assertTrue(doc.losses.isEmpty())
    }

    @Test
    fun headingBoldTableHeaderWholeBoldAndQuoteWholeItalicAreDropped() {
        val doc = docOf(
            ImportBlock.Heading(1, listOf(InlinePiece.Text("Gras", TextStyle(bold = true)), InlinePiece.Text(" et italique", TextStyle(bold = true, italic = true)))),
            ImportBlock.Table(
                rows = listOf(
                    listOf(
                        listOf(InlinePiece.Text("Poste", TextStyle(bold = true))),
                        listOf(plain("Partiel "), InlinePiece.Text("fort", TextStyle(bold = true))),
                    ),
                    listOf(
                        listOf(InlinePiece.Text("Corps", TextStyle(bold = true))),
                        listOf(plain("ok")),
                    ),
                ),
                alignments = listOf(TableAlignment.None, TableAlignment.None),
            ),
            ImportBlock.Quote(
                listOf(
                    listOf(InlinePiece.Text("Toute italique", TextStyle(italic = true))),
                    listOf(plain("Mot "), InlinePiece.Text("italique", TextStyle(italic = true))),
                )
            ),
        )
        val rendered = doc.render { "p$it.png" }
        val expected = listOf(
            "# Gras *et italique*",
            "| Poste | Partiel **fort** |\n| --- | --- |\n| **Corps** | ok |",
            "> Toute italique\n>\n> Mot *italique*",
        ).joinToString("\n\n")
        assertEquals(expected, rendered.text)
        assertTrue(rendered.losses.isEmpty())
    }

    @Test
    fun linkDropsOwnUnderlineAndColourWhetherKeptOrNotAndCountsLinksNotKeptExceptAnchors() {
        val doc = docOf(
            ImportBlock.Paragraph(
                listOf(
                    InlinePiece.Text("web", TextStyle(underline = true, colour = NoteeColor.Blue, link = "https://example.org/a")),
                    plain(" "),
                    InlinePiece.Text("mail", TextStyle(underline = true, colour = NoteeColor.Blue, link = "mailto:info@example.org")),
                    plain(" "),
                    InlinePiece.Text("ftp", TextStyle(underline = true, colour = NoteeColor.Red, link = "ftp://example.org/f")),
                    plain(" "),
                    InlinePiece.Text("anc", TextStyle(underline = true, colour = NoteeColor.Blue, link = "#sec")),
                )
            )
        )
        val rendered = doc.render { "p$it.png" }
        assertEquals("[web](https://example.org/a) mail ftp anc", rendered.text)
        assertEquals(mapOf(ImportLoss.LinksNotKept to 2), rendered.losses)
    }

    @Test
    fun nullableEmbedOfOmitsUnstoredPicturesAndCountsPicturesNotKept() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val doc = ImportedDocument(
            title = null,
            pictures = listOf(ImportedPicture("a.png", pngHeader), ImportedPicture("b.png", pngHeader)),
            readerLosses = mapOf(ImportLoss.Footnotes to 1),
            blocks = listOf(
                ImportBlock.Paragraph(
                    listOf(
                        plain("Avant"),
                        InlinePiece.Picture(0, "imgA"),
                        InlinePiece.Picture(1, "imgB"),
                        plain("Après"),
                    )
                )
            ),
        )
        val rendered = doc.render { index -> if (index == 0) "kept0.png" else null }
        assertEquals("Avant\n\n![imgA](kept0.png)\n\nAprès", rendered.text)
        assertEquals(mapOf(ImportLoss.Footnotes to 1, ImportLoss.PicturesNotKept to 1), rendered.losses)
        // Reader's own losses remain untouched after render.
        assertEquals(mapOf(ImportLoss.Footnotes to 1), doc.losses)
    }

    @Test
    fun emptyMarkdownAndTextFilesReturnVerbatimEmptyNotes() {
        assertEquals("", assertIs<ImportVerbatim>(readImportedFile(ByteArray(0), "Vide.md")).text)
        assertEquals("", assertIs<ImportVerbatim>(readImportedFile(ByteArray(0), "Vide.txt")).text)
        assertEquals("   \n\t", assertIs<ImportVerbatim>(readImportedFile("   \n\t".encodeToByteArray(), "Blank.txt")).text)
    }

    @Test
    fun collapsesSpacesAndTabsAcrossRunsAndMarksWhilePreservingNbspAndCode() {
        val doc = docOf(
            ImportBlock.Paragraph(
                listOf(
                    plain("a "),
                    InlinePiece.Text(" b\t\tc", TextStyle(bold = true)),
                    plain("\t "),
                    InlinePiece.Text(" d", TextStyle(italic = true)),
                    plain("  e\u00A0\u00A0f \u00A0\t g  "),
                    InlinePiece.Text("x  \t y", TextStyle(code = true)),
                )
            ),
            ImportBlock.Code("fun  f()\t=\t42"),
        )
        val out = doc.text { "p$it.png" }
        val expected = listOf(
            "a **b c** *d* e\u00A0\u00A0f \u00A0 g `x  \t y`",
            "```\nfun  f()\t=\t42\n```",
        ).joinToString("\n\n")
        assertEquals(expected, out)
    }
}
