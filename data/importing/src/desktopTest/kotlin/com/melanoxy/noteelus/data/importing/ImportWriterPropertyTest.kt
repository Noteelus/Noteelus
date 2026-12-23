package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeSpan
import com.melanoxy.noteelus.core.notee.noteeShownStylesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportWriterPropertyTest {

    private val hostileChars = listOf(
        "a", "b", "Z", "0", "9", " ", "  ", "\u00A0", "é", "à",
        "*", "**", "***", "~", "~~", "`", "``", "```", "\\", "|", "$", "\${",
        "#", "## ", ">", "::", "::var[x]", ":red[a]", "1. ", "2) ", "- ", "* ",
        "---", "___", "Table: ", "[", "]", "(", ")", "{", "}", "=", "->", " -> ",
        "http://ex.com/a", "https://a.b/c", "[ ] ", "[x] ", "\"", "'", "!", "&", "<", ">",
    )

    private fun randomHostileLine(random: Random, allowEmpty: Boolean = false): String {
        val len = if (allowEmpty && random.nextInt(10) == 0) 0 else random.nextInt(1, 14)
        val raw = buildString {
            repeat(len) { append(hostileChars[random.nextInt(hostileChars.size)]) }
        }
        // Leading/trailing notee whitespace is normalized inside blocks/cells where noted; test exact non-blank content.
        return raw.replace("\r", "").replace("\n", "")
    }

    @Test
    fun property300PlainTextHostileStringsShowVerbatimWithoutAccidentalSyntax() {
        val random = Random(20261114)
        repeat(350) { iteration ->
            val lines = List(random.nextInt(1, 4)) {
                // Ensure line isn't purely whitespace so it is not omitted as empty.
                "w" + randomHostileLine(random) + "z"
            }
            val pieces = mutableListOf<InlinePiece>()
            lines.forEachIndexed { idx, line ->
                if (idx > 0) pieces += InlinePiece.Break
                pieces += InlinePiece.Text(line, TextStyle())
            }
            val doc = ImportedDocument(
                title = null,
                pictures = emptyList(),
                readerLosses = emptyMap(),
                blocks = listOf(ImportBlock.Paragraph(pieces)),
            )
            val rendered = doc.render { "p$it.png" }
            val written = rendered.text
            val blocks = parseNoteeBlocks(written)
            assertEquals(1, blocks.size, "Iteration $iteration should stay one paragraph:\n$written")
            val para = assertIs<NoteeBlock.Paragraph>(blocks.single())
            val parsed = parseNoteeInline(written.substring(para.start, para.end))
            val expectedCollapsed = lines.joinToString("\n") { it.replace(Regex("[ \t]+"), " ") }
            assertEquals(expectedCollapsed, parsed.text, "Iteration $iteration shown mismatch:\n$written")
            assertTrue(parsed.spans.isEmpty(), "Iteration $iteration unexpected spans ${parsed.spans} in:\n$written")
            assertTrue(rendered.losses.isEmpty(), "Iteration $iteration unexpected losses ${rendered.losses}")
        }
    }

    @Test
    fun property300HtmlParagraphsPreservePlainTextAndNeverEmitMarkup() {
        val random = Random(20261115)
        repeat(350) { iteration ->
            val raw = "a " + randomHostileLine(random).trim() + " b"
            val collapsedExpected = raw.trim().replace(Regex("\\s+"), " ")
            val html = "<!DOCTYPE html><html><body><p>${escapeHtml(raw)}</p></body></html>"
            val outcome = readImportedFile(html.encodeToByteArray(), "prop-$iteration.html")
            val note = assertIs<ImportedNote>(outcome)
            val written = note.document.text { "p$it.png" }
            val blocks = parseNoteeBlocks(written)
            assertEquals(1, blocks.size, "Iteration $iteration blocks mismatch:\n$written")
            val para = assertIs<NoteeBlock.Paragraph>(blocks.single())
            val inline = parseNoteeInline(written.substring(para.start, para.end))
            assertEquals(collapsedExpected, inline.text, "Iteration $iteration html text mismatch:\n$written")
            assertTrue(inline.spans.isEmpty(), "Iteration $iteration unexpected html spans: ${inline.spans}")
        }
    }

    @Test
    fun property300StyledRunsMatchModelOrFallBackSafely() {
        val random = Random(20261116)
        val tokens = listOf("mot", "prix", "12", "*", "~", "`", "\\", "|", "$", "[", "]", "->", "a:b", " ")
        val colours = listOf(null, NoteeColor.Red, NoteeColor.Green, NoteeColor.Blue)
        repeat(350) { iteration ->
            val runCount = random.nextInt(1, 7)
            val runs = List(runCount) {
                val style = if (random.nextBoolean()) {
                    TextStyle()
                } else {
                    val isCode = random.nextInt(8) == 0
                    if (isCode) {
                        TextStyle(code = true, link = if (random.nextInt(6) == 0) "https://ex.com" else null)
                    } else {
                        TextStyle(
                            bold = random.nextInt(4) == 0,
                            italic = random.nextInt(4) == 0,
                            strike = random.nextInt(5) == 0,
                            underline = random.nextInt(5) == 0,
                            highlight = random.nextInt(5) == 0,
                            colour = colours[random.nextInt(colours.size)],
                            link = when (random.nextInt(8)) {
                                0 -> "https://ex.com/a b"
                                1 -> "http://ex.org/p(1)"
                                else -> null
                            },
                        )
                    }
                }
                val text = buildString {
                    repeat(random.nextInt(1, 5)) { append(tokens[random.nextInt(tokens.size)]) }
                }.let { if (it.isBlank()) "x" else it }
                InlinePiece.Text(text, style)
            }
            val trimmedRuns = listOf(InlinePiece.Text("A", TextStyle())) + runs + listOf(InlinePiece.Text("Z", TextStyle()))
            val expectedFull = expectedShownWithCollapsedSpaces(trimmedRuns)

            val doc = ImportedDocument(
                title = null,
                pictures = emptyList(),
                readerLosses = emptyMap(),
                blocks = listOf(ImportBlock.Paragraph(trimmedRuns)),
            )
            val rendered = doc.render { "p$it.png" }
            val written = rendered.text
            val inline = parseNoteeInline(written)
            assertEquals(expectedFull, inline.text, "Iteration $iteration text corrupted! written=$written")

            val actualStyles = noteeShownStylesOf(inline)
            val fallbackCount = rendered.losses[ImportLoss.StylesNotKept] ?: 0
            if (fallbackCount == 0) {
                assertEquals(expectedFull.length, actualStyles.size)
                // Edge characters "A" and "Z" must carry no style.
                assertTrue(actualStyles.first().isEmpty())
                assertTrue(actualStyles.last().isEmpty())
            } else {
                // Even under fallback, shown text remained intact and styles fell back cleanly.
                assertEquals(expectedFull, inline.text)
            }
        }
    }

    @Test
    fun property300HostileMultiBlockDocumentsParseCleanlyAndPreserveWords() {
        val random = Random(20261117)
        val pictures = listOf(
            ImportedPicture("a.png", byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4))
        )
        repeat(320) { iteration ->
            val blockCount = random.nextInt(1, 7)
            val blocks = mutableListOf<ImportBlock>()
            val expectedWords = mutableListOf<String>()

            repeat(blockCount) { bIndex ->
                val word = "w${iteration}_$bIndex"
                when (random.nextInt(7)) {
                    0 -> {
                        val h = "$word " + randomHostileLine(random).trim()
                        blocks += ImportBlock.Heading(random.nextInt(1, 7), listOf(InlinePiece.Text(h)))
                        expectedWords += word
                    }
                    1 -> {
                        val p = "$word " + randomHostileLine(random).trim()
                        blocks += ImportBlock.Paragraph(listOf(InlinePiece.Text(p)))
                        expectedWords += word
                    }
                    2 -> {
                        val items = List(random.nextInt(1, 4)) { idx ->
                            val itemWord = "${word}_i$idx"
                            expectedWords += itemWord
                            val kind = ItemKind.entries[random.nextInt(ItemKind.entries.size)]
                            ListItem(
                                level = random.nextInt(0, 4),
                                kind = kind,
                                number = if (kind == ItemKind.Numbered) 3 else null,
                                checked = random.nextBoolean(),
                                content = listOf(InlinePiece.Text("$itemWord " + randomHostileLine(random).trim())),
                            )
                        }
                        blocks += ImportBlock.ItemList(items)
                    }
                    3 -> {
                        val q = "$word " + randomHostileLine(random).trim()
                        blocks += ImportBlock.Quote(listOf(listOf(InlinePiece.Text(q))))
                        expectedWords += word
                    }
                    4 -> {
                        val c = if (random.nextBoolean()) "$word\n```\ncode" else "$word ``` ```"
                        blocks += ImportBlock.Code(c)
                        expectedWords += word
                    }
                    5 -> {
                        val align = TableAlignment.entries[random.nextInt(TableAlignment.entries.size)]
                        val cell0 = "$word h0"
                        val cell1 = "=sum|1 {a=1}"
                        expectedWords += word
                        blocks += ImportBlock.Table(
                            rows = listOf(
                                listOf(listOf(InlinePiece.Text(cell0)), listOf(InlinePiece.Text("h1"))),
                                listOf(listOf(InlinePiece.Text(cell1)), listOf(InlinePiece.Text("b1"))),
                            ),
                            alignments = listOf(align, TableAlignment.None),
                        )
                    }
                    else -> {
                        if (random.nextBoolean()) {
                            blocks += ImportBlock.Rule
                        } else {
                            blocks += ImportBlock.Paragraph(listOf(InlinePiece.Picture(0, word)))
                            expectedWords += word
                        }
                    }
                }
            }

            val doc = ImportedDocument(
                title = firstHeadingText(blocks),
                pictures = pictures,
                readerLosses = emptyMap(),
                blocks = blocks,
            )
            val written = doc.text { "img$it.png" }
            val parsed = parseNoteeBlocks(written)
            assertTrue(parsed.isNotEmpty(), "Iteration $iteration produced no blocks")

            val allExtractedText = buildString {
                for (block in parsed) when (block) {
                    is NoteeBlock.Title -> append(parseNoteeInline(block.text).text).append(' ')
                    is NoteeBlock.Paragraph -> {
                        val rawPara = written.substring(block.start, block.end)
                        val embeds = readNoteeEmbeds(rawPara)
                        if (embeds != null) embeds.forEach { append(it.alt).append(' ') }
                        else append(parseNoteeInline(rawPara).text).append(' ')
                    }
                    is NoteeBlock.ItemList -> block.items.forEach { append(parseNoteeInline(it.text).text).append(' ') }
                    is NoteeBlock.Quote -> append(parseNoteeInline(block.text).text).append(' ')
                    is NoteeBlock.Code -> append(block.code).append(' ')
                    is NoteeBlock.Table -> {
                        block.columns.forEach { append(parseNoteeInline(it.header.text).text).append(' ') }
                        block.rows.forEach { r -> r.cells.forEach { c -> append(parseNoteeInline(c.text).text).append(' ') } }
                    }
                    else -> {}
                }
            }
            for (expected in expectedWords) {
                assertTrue(allExtractedText.contains(expected), "Iteration $iteration missing '$expected' in:\n$written")
            }
        }
    }

    private fun expectedShownWithCollapsedSpaces(runs: List<InlinePiece.Text>): String {
        val sb = StringBuilder()
        var lastWasPlainSpace = false
        fun appendPlain(chunk: String) {
            for (ch in chunk) {
                if (ch == ' ' || ch == '\t') {
                    if (!lastWasPlainSpace) {
                        sb.append(' ')
                        lastWasPlainSpace = true
                    }
                } else {
                    sb.append(ch)
                    lastWasPlainSpace = false
                }
            }
        }
        for (run in runs) {
            if (run.style.code) {
                val t = run.text
                val lead = t.takeWhile { it == ' ' || it == '\t' }
                val core = t.drop(lead.length).dropLastWhile { it == ' ' || it == '\t' }
                val trail = t.takeLastWhile { it == ' ' || it == '\t' }
                if (core.isEmpty()) {
                    appendPlain(t)
                } else {
                    appendPlain(lead)
                    sb.append(core)
                    lastWasPlainSpace = false
                    appendPlain(trail)
                }
            } else {
                appendPlain(run.text)
            }
        }
        return sb.toString()
    }

    private fun escapeHtml(text: String): String = buildString {
        for (ch in text) when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(ch)
        }
    }
}
