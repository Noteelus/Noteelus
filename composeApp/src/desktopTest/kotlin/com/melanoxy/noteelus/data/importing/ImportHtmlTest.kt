package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.notee.NoteeSpan
import com.melanoxy.noteelus.notee.NoteeTableAlignment
import com.melanoxy.noteelus.notee.noteeShownStylesOf
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.notee.parseNoteeInline
import com.melanoxy.noteelus.notee.readNoteeEmbeds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ImportHtmlTest {

    private fun readFixture(path: String): ByteArray =
        javaClass.getResourceAsStream(path)!!.use { it.readBytes() }

    private fun extractOracleWords(oracleText: String): List<String> =
        oracleText.replace('\u2028', '\n').replace("\uFFFC", "").lines().flatMap { rawLine ->
            val stripped = rawLine
                .replace(Regex("^\\t+(•|◦|\\d+\\.?)(?=\\t)"), "")
                .trim()
            if (stripped.isEmpty()) emptyList() else stripped.split(Regex("\\s+"))
        }

    private fun extractNoteShownWords(noteText: String): List<String> =
        parseNoteeBlocks(noteText).flatMap { block ->
            val segments = when (block) {
                is NoteeBlock.Title -> listOf(parseNoteeInline(block.text).text)
                is NoteeBlock.Paragraph -> {
                    val rawPara = noteText.substring(block.start, block.end)
                    val embeds = readNoteeEmbeds(rawPara)
                    if (embeds != null) emptyList() else listOf(parseNoteeInline(rawPara).text)
                }
                is NoteeBlock.ItemList -> block.items.map { parseNoteeInline(it.text).text }
                is NoteeBlock.Quote -> listOf(parseNoteeInline(block.text).text)
                is NoteeBlock.Code -> listOf(block.code)
                is NoteeBlock.Table -> buildList {
                    block.columns.forEach { add(parseNoteeInline(it.header.text).text) }
                    block.rows.forEach { row -> row.cells.forEach { add(parseNoteeInline(it.text).text) } }
                }
                else -> emptyList()
            }
            segments.flatMap { text ->
                val trimmed = text.trim()
                if (trimmed.isEmpty()) emptyList() else trimmed.split(Regex("\\s+"))
            }
        }

    @Test
    fun titlePrecedenceCssStylesColoursHighlightAndInlineCode() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <title>Mon Titre Document</title>
              <style>
                p.lead { font-weight: bold; }
                .accent { color: #e01010; }
                .soft { color: #808080; }
                .warn { color: #ffbf00; }
                .bg { background-color: #ffff00; }
                .mono { font-family: Menlo, monospace; }
              </style>
            </head>
            <body>
              <h1>Premier Titre</h1>
              <p class="lead">Gras <span class="accent">rouge</span> <span class="soft">gris</span> <span class="warn">orange</span></p>
              <p><span class="bg">Surligné</span> <mark>Aussi</mark> <span class="mono">codeInline</span> <u>u</u> <s>s</s> <em>i</em></p>
            </body>
            </html>
        """.trimIndent()

        val outcome = readImportedFile(html.encodeToByteArray(), "sample.txt") // Sniffed as HTML despite .txt!
        val doc = assertIs<ImportedNote>(outcome).document
        assertEquals("Mon Titre Document", doc.title)
        assertEquals(1, doc.losses[ImportLoss.Colours])

        val noteText = doc.text { "img$it.png" }
        val blocks = parseNoteeBlocks(noteText).filterNot { it is NoteeBlock.Blank }
        assertIs<NoteeBlock.Title>(blocks[0])
        val b1 = assertIs<NoteeBlock.Paragraph>(blocks[1])
        val p1 = parseNoteeInline(noteText.substring(b1.start, b1.end))
        assertEquals("Gras rouge gris orange", p1.text)
        val styles1 = noteeShownStylesOf(p1)
        assertTrue(NoteeSpan.Bold::class in styles1[0])
        assertTrue(NoteeColor.Red in styles1[5])
        assertTrue(styles1[11].isEmpty() || styles1[11] == setOf<Any>(NoteeSpan.Bold::class)) // Neutral grey = no colour mark!
        assertTrue(NoteeColor.Red !in styles1[16] && NoteeColor.Green !in styles1[16] && NoteeColor.Blue !in styles1[16])

        val b2 = assertIs<NoteeBlock.Paragraph>(blocks[2])
        val p2 = parseNoteeInline(noteText.substring(b2.start, b2.end))
        assertEquals("Surligné Aussi codeInline u s i", p2.text)
        val styles2 = noteeShownStylesOf(p2)
        assertTrue(NoteeSpan.Highlight::class in styles2[0])
        assertTrue(NoteeSpan.Highlight::class in styles2[9])
        assertTrue(NoteeSpan.Code::class in styles2[15])
        assertTrue(NoteeSpan.Underline::class in styles2[26])
        assertTrue(NoteeSpan.Strike::class in styles2[28])
        assertTrue(NoteeSpan.Italic::class in styles2[30])
    }

    @Test
    fun listsStartCheckboxesQuotesTablesColspanNestedAndPicturesAndLosses() {
        // Minimal 1x1 transparent PNG (67 bytes base64)
        val png1x1B64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        val svgB64 = "PHN2Zz48L3N2Zz4="
        val html = """
            <html><body>
              <h1>Titre Automatique</h1>
              <ol start="4">
                <li>Quatre</li>
                <ul>
                  <li><input type="checkbox" checked> Fait</li>
                  <li><input type="checkbox"> À faire</li>
                </ul>
                <li>Cinq</li>
              </ol>
              <blockquote><p>Un</p><p>Deux</p></blockquote>
              <table>
                <tr><th style="text-align:left">A</th><th style="text-align:right">B</th></tr>
                <tr><td colspan="2">Fusion</td></tr>
                <tr><td><table><tr><td>Imbriquée</td></tr></table></td><td style="text-align:center">ok</td></tr>
              </table>
              <p><img src="data:image/png;base64,$png1x1B64" alt="pixel"></p>
              <p><img src="data:image/svg+xml;base64,$svgB64" alt="vec"></p>
              <p><img src="https://example.org/remote.png" alt="rem"></p>
              <p><a href="https://example.org">web</a> <a href="ftp://files.org/a">ftp</a> <a href="#sec">anc</a> <a href="javascript:void(0)" onclick="f()">js</a></p>
              <script>alert(1)</script>
              <svg width="10" height="10"></svg>
            </body></html>
        """.trimIndent()

        val doc = assertIs<ImportedNote>(readImportedFile(html.encodeToByteArray(), "page.html")).document
        assertEquals("Titre Automatique", doc.title)
        assertEquals(1, doc.pictures.size)
        assertEquals("pixel.png", doc.pictures[0].name)

        val text = doc.text { "att_$it.png" }
        assertTrue((doc.losses[ImportLoss.MergedCells] ?: 0) >= 1)
        assertTrue((doc.losses[ImportLoss.NestedTables] ?: 0) >= 1)
        assertTrue((doc.losses[ImportLoss.PicturesNotKept] ?: 0) >= 1)
        assertTrue((doc.losses[ImportLoss.RemotePictures] ?: 0) >= 1)
        assertTrue((doc.losses[ImportLoss.LinksNotKept] ?: 0) >= 1)
        assertTrue((doc.losses[ImportLoss.ActiveContent] ?: 0) >= 2)
        assertTrue((doc.losses[ImportLoss.Drawings] ?: 0) >= 1)

        val blocks = parseNoteeBlocks(text).filterNot { it is NoteeBlock.Blank }
        val list = assertIs<NoteeBlock.ItemList>(blocks[1])
        assertEquals("4.", list.items[0].number)
        assertEquals(true, list.items[1].isChecked)
        assertEquals(false, list.items[2].isChecked)

        val quote = assertIs<NoteeBlock.Quote>(blocks[2])
        assertEquals("Un\n\nDeux", quote.text)

        val table = assertIs<NoteeBlock.Table>(blocks[3])
        assertEquals(2, table.columns.size)

        val embed = assertIs<NoteeBlock.Paragraph>(blocks[4])
        assertEquals("att_0.png", readNoteeEmbeds(text.substring(embed.start, embed.end))!!.single().dest)

        val linksBlock = assertIs<NoteeBlock.Paragraph>(blocks[5])
        val linksPara = parseNoteeInline(text.substring(linksBlock.start, linksBlock.end))
        assertEquals("web ftp anc js", linksPara.text)
        assertEquals(listOf("https://example.org"), linksPara.spans.filterIsInstance<NoteeSpan.Link>().map { it.url })
    }

    @Test
    fun decodesMetaWindows1252Html() {
        val html = "<html><head><meta charset=\"windows-1252\"></head><body><p>Prix : 10 €</p></body></html>"
        val bytes = html.map { ch -> if (ch == '€') 0x80.toByte() else ch.code.toByte() }.toByteArray()
        val doc = assertIs<ImportedNote>(readImportedFile(bytes, "cp.html")).document
        assertEquals("Prix : 10 €", doc.text { "p$it.png" })
    }

    @Test
    fun textutilFixtureRapportMatchesOracleAndStructureAndStyles() {
        val html = readFixture("/import/rapport.textutil.html")
        val oracle = readFixture("/import/oracle/rapport.textutil.html.txt").decodeToString()
        val doc = assertIs<ImportedNote>(readImportedFile(html, "rapport.textutil.html")).document

        assertEquals("Rapport de voyage", doc.title)
        val text = doc.text { "p$it.png" }
        assertEquals(extractOracleWords(oracle), extractNoteShownWords(text))

        val blocks = parseNoteeBlocks(text).filterNot { it is NoteeBlock.Blank }
        val tables = blocks.filterIsInstance<NoteeBlock.Table>()
        assertEquals(1, tables.size)
        assertEquals(
            listOf(NoteeTableAlignment.None, NoteeTableAlignment.Right, NoteeTableAlignment.None),
            tables[0].columns.map { it.alignment },
        )
        assertTrue(blocks.any { it is NoteeBlock.Quote })
        assertTrue(text.contains(":hl[") && text.contains(":red[") && text.contains(":blue["))
        val listItems = blocks.filterIsInstance<NoteeBlock.ItemList>().flatMap { it.items }
        assertTrue(listItems.any { it.level > 0 })
        assertTrue(listItems.any { item ->
            parseNoteeInline(item.text).spans.any { it is NoteeSpan.Link && it.url == "https://example.com/lisbonne" }
        })
    }

    @Test
    fun textutilFixtureCoursesMatchesOracleAndStructure() {
        val html = readFixture("/import/courses.textutil.html")
        val oracle = readFixture("/import/oracle/courses.textutil.html.txt").decodeToString()
        val doc = assertIs<ImportedNote>(readImportedFile(html, "courses.textutil.html")).document

        assertEquals("Courses de la semaine", doc.title)
        val text = doc.text { "p$it.png" }
        assertEquals(extractOracleWords(oracle), extractNoteShownWords(text))

        val blocks = parseNoteeBlocks(text).filterNot { it is NoteeBlock.Blank }
        val tables = blocks.filterIsInstance<NoteeBlock.Table>()
        assertEquals(1, tables.size)
        assertEquals(
            listOf(NoteeTableAlignment.None, NoteeTableAlignment.Center, NoteeTableAlignment.Right),
            tables[0].columns.map { it.alignment },
        )
        assertEquals(1, doc.losses[ImportLoss.StylesNotKept]) // mailto: cannot be parsed as a link by NoteeInline.
    }

    @Test
    fun textutilFixtureMemoMatchesOracleQuoteAndCode() {
        val html = readFixture("/import/memo.textutil.html")
        val oracle = readFixture("/import/oracle/memo.textutil.html.txt").decodeToString()
        val doc = assertIs<ImportedNote>(readImportedFile(html, "memo.textutil.html")).document

        assertEquals("Release notes", doc.title)
        val text = doc.text { "p$it.png" }
        assertEquals(extractOracleWords(oracle), extractNoteShownWords(text))

        val blocks = parseNoteeBlocks(text).filterNot { it is NoteeBlock.Blank }
        val codes = blocks.filterIsInstance<NoteeBlock.Code>()
        assertTrue(codes.any { it.code.contains("./install.sh --fast") })
        val quotes = blocks.filterIsInstance<NoteeBlock.Quote>()
        assertEquals(1, quotes.size)
        assertTrue(quotes[0].text.contains("Quote of the day.") && quotes[0].text.contains("Second line of the quote."))
    }

    @Test
    fun textutilFixtureLettreMatchesOracleAndCountsMissingLocalPicture() {
        val html = readFixture("/import/lettre.textutil.html")
        val oracle = readFixture("/import/oracle/lettre.textutil.html.txt").decodeToString()
        val doc = assertIs<ImportedNote>(readImportedFile(html, "lettre.textutil.html")).document

        val text = doc.text { "p$it.png" }
        assertEquals(extractOracleWords(oracle), extractNoteShownWords(text))
        assertTrue(doc.pictures.isEmpty())
        assertEquals(1, doc.losses[ImportLoss.PicturesNotKept])
    }
}
