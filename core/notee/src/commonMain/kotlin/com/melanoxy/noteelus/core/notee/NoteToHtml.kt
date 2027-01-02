package com.melanoxy.noteelus.core.notee

import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Small validated raster image embedded as a Base64 `data:` URI inside Google Doc HTML
 * so Google Drive's importer displays it directly inside the converted document.
 */
data class GoogleDocInlineImage(
    val mimeType: String,
    val base64: String,
)

private const val DOC_FONT_SANS = "'Inter', Arial, Helvetica, sans-serif"
private const val DOC_FONT_MONO = "'Roboto Mono', 'Courier New', monospace"
private const val DOC_TEXT_COLOR = "#1F2328"
private const val DOC_MUTED_COLOR = "#656D76"
private const val DOC_HEADING_MUTED = "#424A53"
private const val DOC_CODE_BG = "#F0F2F5"
private const val DOC_CODE_BLOCK_BG = "#F6F8FA"
private const val DOC_CODE_BORDER = "#E1E4E8"
private const val DOC_TABLE_HEADER_BG = "#F5F6F8"
private const val DOC_TABLE_FOOTER_BG = "#FAFBFD"
private const val DOC_TABLE_FOOTER_BORDER = "#9CA3AF"
private const val DOC_QUOTE_BORDER = "#CBD2D9"
private const val DOC_QUOTE_BG = "#F8F9FA"
private const val DOC_TITLE_BORDER = "#E5E7EB"
private const val DOC_H2_BORDER = "#EAEEF2"
private const val DOC_MAP_BG = "#F4F8FC"
private const val DOC_CHECK_GREEN = "#2E7D32"

private val INLINE_EMBED_REGEX = Regex("""!\[((?:\\.|[^\]\\])*)\]\(([^)\s]+)\)(\{[^{}]*\})?""")

/**
 * Converts a Noteelus note into clean, styled UTF-8 HTML tailored for Google Drive's
 * HTML-to-Google-Doc import (`application/vnd.google-apps.document`).
 *
 * Uses Noteelus's real block/inline parser and formula evaluator so formatting, directives,
 * tables, formulas, callouts, maps, graphs, whiteboards, web clips, and attachments render
 * as structured styled content with no raw Markdown or Notee syntax leaking out.
 */
fun noteToGoogleDocHtml(
    title: String,
    content: String,
    attachmentDisplayNames: Map<String, String> = emptyMap(),
    attachmentUrls: Map<String, String> = emptyMap(),
    inlineImages: Map<String, GoogleDocInlineImage> = emptyMap(),
    linkedOf: (NoteeNoteLink) -> NoteeLinked = { NoteeLinked.Absent },
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
): String {
    val normalized = content.replace("\r\n", "\n").replace('\r', '\n')
    val blocks = parseNoteeBlocksUnprobed(normalized)
    val values = noteeValuesOf(blocks, linkedOf = linkedOf)
    val valueOf: (String) -> NoteeShownValue = { source -> formatNoteeData(values.valueOfFormula(source)) }

    val renderer = GoogleDocRenderer(
        content = normalized,
        values = values,
        valueOf = valueOf,
        attachmentDisplayNames = attachmentDisplayNames,
        attachmentUrls = attachmentUrls,
        inlineImages = inlineImages,
        palette = palette,
    )

    val body = buildString {
        val firstSignificant = blocks.firstOrNull { block ->
            block !is NoteeBlock.Blank && !(block is NoteeBlock.Directive && block.name == "notee")
        }
        val startsWithMatchingHeading = firstSignificant is NoteeBlock.Title &&
            parseNoteeInline(firstSignificant.text, valueOf).text.trim().equals(title.trim(), ignoreCase = true)

        if (title.isNotBlank() && !startsWithMatchingHeading) {
            append(
                "<h1 style=\"font-family: $DOC_FONT_SANS; font-size: 22pt; font-weight: bold; " +
                    "color: $DOC_TEXT_COLOR; margin: 0 0 12pt 0; padding-bottom: 6pt; " +
                    "border-bottom: 1.5pt solid $DOC_TITLE_BORDER; line-height: 1.25;\">"
            )
            append(escapeHtml(title.trim()))
            append("</h1>\n")
        }

        append(renderer.renderBlocks(blocks, isTopLevel = true))
    }

    return buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
        append(escapeHtml(title))
        append("</title><style>")
        append("body{font-family:$DOC_FONT_SANS;font-size:11pt;line-height:1.5;color:$DOC_TEXT_COLOR;}")
        append("h1,h2,h3,h4,h5,h6{font-family:$DOC_FONT_SANS;font-weight:bold;color:$DOC_TEXT_COLOR;}")
        append("p{margin:0 0 8pt 0;}")
        append("ul,ol{margin:4pt 0 8pt 0;padding-left:20pt;}")
        append("li{margin:0 0 3pt 0;}")
        append("table{border-collapse:collapse;width:100%;}")
        append("a{color:${palette.link};text-decoration:underline;}")
        append("code{font-family:$DOC_FONT_MONO;font-size:9.5pt;background-color:$DOC_CODE_BG;}")
        append("pre{margin:0;font-family:$DOC_FONT_MONO;font-size:9.5pt;white-space:pre-wrap;}")
        append("hr{border:none;border-top:1pt solid ${palette.border};margin:12pt 0;}")
        append("</style></head><body>\n")
        append(body)
        append("</body></html>")
    }
}

private class GoogleDocRenderer(
    private val content: String,
    private val values: NoteeNoteValues,
    private val valueOf: (String) -> NoteeShownValue,
    private val attachmentDisplayNames: Map<String, String>,
    private val attachmentUrls: Map<String, String>,
    private val inlineImages: Map<String, GoogleDocInlineImage>,
    private val palette: NoteeHtmlPalette,
) {
    fun renderBlocks(blocks: List<NoteeBlock>, isTopLevel: Boolean): String {
        val sb = StringBuilder()
        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            when {
                block is NoteeBlock.Directive && block.name == "notee" -> {
                    i++
                }
                block is NoteeBlock.Directive && block.name.substringBefore('-').equals("var", ignoreCase = true) -> {
                    val varGroup = mutableListOf<Pair<NoteeBlock.Directive, NoteeField>>()
                    while (i < blocks.size) {
                        val candidate = blocks[i]
                        if (candidate is NoteeBlock.Directive && candidate.name.substringBefore('-').equals("var", ignoreCase = true)) {
                            val field = readNoteeField(candidate) as? NoteeField
                            if (field != null && field.mode != "hide") {
                                varGroup += candidate to field
                            }
                            i++
                        } else {
                            break
                        }
                    }
                    if (varGroup.isNotEmpty()) {
                        sb.append(renderVarTable(varGroup))
                    }
                }
                block is NoteeBlock.Blank -> {
                    if (isTopLevel) {
                        val lineStarts = noteeLineStartsIn(content, block)
                        val shown = noteeShownEmptyLines(
                            lineStarts = lineStarts,
                            isFirst = i == 0,
                            isLast = i == blocks.lastIndex,
                            isInTheNote = true,
                        )
                        repeat(shown.size) {
                            sb.append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 11pt; margin: 0 0 8pt 0;\">&nbsp;</p>\n")
                        }
                    }
                    i++
                }
                else -> {
                    sb.append(renderBlock(block))
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun renderBlock(block: NoteeBlock): String = when (block) {
        is NoteeBlock.Title -> renderHeading(block)
        is NoteeBlock.Paragraph -> renderParagraph(block)
        is NoteeBlock.Quote -> renderQuote(block)
        is NoteeBlock.ItemList -> renderItemList(block)
        is NoteeBlock.Table -> renderTable(block)
        is NoteeBlock.Code -> renderCodeBlock(block)
        is NoteeBlock.Directive -> renderDirective(block)
        is NoteeBlock.Container -> renderContainer(block)
        is NoteeBlock.Divider -> "<hr style=\"border: none; border-top: 1pt solid ${palette.border}; margin: 12pt 0;\">\n"
        is NoteeBlock.Blank -> ""
        is NoteeBlock.DirectiveError,
        is NoteeBlock.ContainerCard,
        is NoteeBlock.UnclosedFence -> {
            val raw = sliceBlock(block).trim()
            if (raw.isEmpty()) "" else renderParagraphText(raw)
        }
    }

    private fun sliceBlock(block: NoteeBlock): String {
        val from = block.start.coerceIn(0, content.length)
        val to = block.end.coerceIn(from, content.length)
        return content.substring(from, to)
    }

    private fun renderHeading(block: NoteeBlock.Title): String {
        val level = block.level.coerceIn(1, 6)
        val (fontSize, color, marginTop, marginBottom, extra) = when (level) {
            1 -> HeadingStyle("20pt", DOC_TEXT_COLOR, "18pt", "8pt", "")
            2 -> HeadingStyle("16pt", DOC_TEXT_COLOR, "15pt", "6pt", " padding-bottom: 3pt; border-bottom: 1pt solid $DOC_H2_BORDER;")
            3 -> HeadingStyle("13pt", DOC_TEXT_COLOR, "12pt", "5pt", "")
            4 -> HeadingStyle("11.5pt", DOC_TEXT_COLOR, "10pt", "4pt", "")
            5 -> HeadingStyle("10.5pt", DOC_HEADING_MUTED, "9pt", "3pt", "")
            else -> HeadingStyle("10pt", DOC_MUTED_COLOR, "8pt", "3pt", "")
        }
        val inner = renderInlineWithEmbeds(block.text, convertNewlines = false)
        return "<h$level style=\"font-family: $DOC_FONT_SANS; font-size: $fontSize; font-weight: bold; " +
            "color: $color; margin: $marginTop 0 $marginBottom 0; line-height: 1.3;$extra\">$inner</h$level>\n"
    }

    private fun renderParagraph(block: NoteeBlock.Paragraph): String {
        val raw = sliceBlock(block)
        val lines = raw.split('\n')
        val sb = StringBuilder()
        val textBuffer = mutableListOf<String>()

        fun flushBuffer() {
            if (textBuffer.isNotEmpty()) {
                val joined = textBuffer.joinToString("\n")
                if (joined.isNotBlank()) {
                    sb.append(renderParagraphText(joined))
                }
                textBuffer.clear()
            }
        }

        for (line in lines) {
            val trimmed = line.trim()
            val embeds = if ("![" in trimmed) readNoteeEmbeds(trimmed) else null
            if (embeds != null) {
                flushBuffer()
                sb.append(renderEmbedLine(embeds))
            } else {
                textBuffer += line
            }
        }
        flushBuffer()
        return sb.toString()
    }

    private fun renderParagraphText(text: String): String {
        val inner = renderInlineWithEmbeds(text, convertNewlines = true)
        return "<p style=\"font-family: $DOC_FONT_SANS; font-size: 11pt; line-height: 1.5; " +
            "color: $DOC_TEXT_COLOR; margin: 0 0 8pt 0;\">$inner</p>\n"
    }

    private fun renderEmbedLine(embeds: List<NoteeEmbed>): String {
        if (embeds.size == 1) {
            return renderSingleEmbed(embeds.first())
        }
        val hasAnyImage = embeds.any { it.dest in inlineImages }
        if (!hasAnyImage) {
            return embeds.joinToString("") { renderAttachmentCard(it) }
        }
        val cellWidthPct = (100.0 / embeds.size.coerceAtLeast(1)).roundToInt()
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 10pt 0; border: none;\"><tr>")
            for (embed in embeds) {
                append("<td style=\"width: $cellWidthPct%; vertical-align: top; border: none; padding: 3pt;\">")
                append(renderGalleryEmbedCell(embed))
                append("</td>")
            }
            append("</tr></table>\n")
        }
    }

    private fun renderGalleryEmbedCell(embed: NoteeEmbed): String {
        val img = inlineImages[embed.dest]
        val displayName = displayNameOf(embed)
        val url = safeLinkUrl(attachmentUrls[embed.dest])
        return if (img != null) {
            buildString {
                append("<p style=\"margin: 0 0 3pt 0; text-align: center;\">")
                append("<img src=\"data:${escapeHtml(img.mimeType)};base64,${img.base64}\" alt=\"${escapeHtml(displayName)}\" style=\"max-width: 100%;\">")
                append("</p>")
                append(renderEmbedCaption(displayName, embed.alt, url, align = "center"))
            }
        } else {
            renderAttachmentCard(embed)
        }
    }

    private fun renderSingleEmbed(embed: NoteeEmbed): String {
        val img = inlineImages[embed.dest]
        if (img == null) {
            return renderAttachmentCard(embed)
        }
        val displayName = displayNameOf(embed)
        val url = safeLinkUrl(attachmentUrls[embed.dest])
        val align = when (embed.look.align) {
            NoteePictureAlign.Left -> "left"
            NoteePictureAlign.Center -> "center"
            NoteePictureAlign.Right -> "right"
            null -> "left"
        }
        val widthCss = embed.look.width?.let { w ->
            val pct = (w * 100f).roundToInt().coerceIn(10, 100)
            " width: $pct%;"
        }.orEmpty()
        return buildString {
            append("<p style=\"margin: 8pt 0 3pt 0; text-align: $align;\">")
            append("<img src=\"data:${escapeHtml(img.mimeType)};base64,${img.base64}\" alt=\"${escapeHtml(displayName)}\" style=\"max-width: 100%;$widthCss\">")
            append("</p>\n")
            append(renderEmbedCaption(displayName, embed.alt, url, align = align))
        }
    }

    private fun renderEmbedCaption(
        displayName: String,
        alt: String,
        url: String?,
        align: String,
    ): String {
        val labelHtml = if (url != null) {
            "<a href=\"${escapeHtml(url)}\" style=\"color: ${palette.link}; text-decoration: underline;\">${escapeHtml(displayName)}</a>"
        } else {
            escapeHtml(displayName)
        }
        val extraAlt = alt.trim().takeIf { it.isNotEmpty() && !it.equals(displayName, ignoreCase = true) }
        val altSuffix = if (extraAlt != null) " &middot; ${escapeHtml(extraAlt)}" else ""
        return "<p style=\"font-family: $DOC_FONT_SANS; font-size: 9pt; color: $DOC_MUTED_COLOR; " +
            "text-align: $align; margin: 0 0 8pt 0;\">&#128206; $labelHtml$altSuffix</p>\n"
    }

    private fun renderAttachmentCard(embed: NoteeEmbed): String {
        val displayName = displayNameOf(embed)
        val url = safeLinkUrl(attachmentUrls[embed.dest])
        val contentHtml = if (url != null) {
            "<a href=\"${escapeHtml(url)}\" style=\"color: ${palette.link}; font-weight: bold; text-decoration: underline;\">${escapeHtml(displayName)}</a>"
        } else {
            "<strong style=\"color: $DOC_TEXT_COLOR;\">${escapeHtml(displayName)}</strong>"
        }
        val extraAlt = embed.alt.trim().takeIf { it.isNotEmpty() && !it.equals(displayName, ignoreCase = true) }
        val altHtml = if (extraAlt != null) {
            "<span style=\"color: $DOC_MUTED_COLOR; font-size: 9.5pt;\"> &middot; ${escapeHtml(extraAlt)}</span>"
        } else {
            ""
        }
        return "<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 8pt 0;\"><tr>" +
            "<td style=\"background-color: $DOC_TABLE_HEADER_BG; border: 1pt solid ${palette.border}; padding: 6pt 10pt; " +
            "font-family: $DOC_FONT_SANS; font-size: 10pt; color: $DOC_TEXT_COLOR;\">" +
            "&#128206; $contentHtml$altHtml</td></tr></table>\n"
    }

    private fun renderInlineAttachmentHtml(embed: NoteeEmbed): String {
        val displayName = displayNameOf(embed)
        val url = safeLinkUrl(attachmentUrls[embed.dest])
        return if (url != null) {
            "&#128206; <a href=\"${escapeHtml(url)}\" style=\"color: ${palette.link}; text-decoration: underline;\">${escapeHtml(displayName)}</a>"
        } else {
            "&#128206; <strong>${escapeHtml(displayName)}</strong>"
        }
    }

    private fun displayNameOf(embed: NoteeEmbed): String =
        attachmentDisplayNames[embed.dest]?.takeIf { it.isNotBlank() }
            ?: embed.alt.takeIf { it.isNotBlank() }
            ?: embed.dest

    private fun renderQuote(block: NoteeBlock.Quote): String {
        val callout = readNoteeCallout(block.text)
        if (callout != null) {
            val accent = palette.calloutColorHex(callout.type)
            val bg = blendOverWhite(accent, 0.08)
            val titleRaw = callout.title?.takeIf { it.isNotBlank() } ?: callout.type.name
            val titleHtml = renderInlineWithEmbeds(titleRaw, convertNewlines = false)
            val bodyParagraphs = splitParagraphs(callout.text)
            return buildString {
                append("<table style=\"border-collapse: collapse; width: 100%; margin: 8pt 0 10pt 0;\"><tr>")
                append("<td style=\"border: none; border-left: 3.5pt solid $accent; background-color: $bg; padding: 8pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10.5pt; line-height: 1.45; color: $DOC_TEXT_COLOR;\">")
                append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; font-weight: bold; color: $accent; margin: 0")
                if (bodyParagraphs.isNotEmpty()) append(" 0 4pt 0")
                append(";\">$titleHtml</p>")
                bodyParagraphs.forEachIndexed { idx, para ->
                    val mb = if (idx == bodyParagraphs.lastIndex) "0" else "6pt"
                    append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; line-height: 1.45; color: $DOC_TEXT_COLOR; margin: 0 0 $mb 0;\">")
                    append(renderInlineWithEmbeds(para, convertNewlines = true))
                    append("</p>")
                }
                append("</td></tr></table>\n")
            }
        }
        val paragraphs = splitParagraphs(block.text)
        if (paragraphs.isEmpty()) return ""
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 10pt 0;\"><tr>")
            append("<td style=\"border: none; border-left: 3pt solid $DOC_QUOTE_BORDER; background-color: $DOC_QUOTE_BG; padding: 6pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10.5pt; line-height: 1.5; color: ${palette.quoteText};\">")
            paragraphs.forEachIndexed { idx, para ->
                val mb = if (idx == paragraphs.lastIndex) "0" else "6pt"
                append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; line-height: 1.5; color: ${palette.quoteText}; margin: 0 0 $mb 0;\">")
                append(renderInlineWithEmbeds(para, convertNewlines = true))
                append("</p>")
            }
            append("</td></tr></table>\n")
        }
    }

    private fun renderItemList(block: NoteeBlock.ItemList): String {
        val sb = StringBuilder()
        val stack = ArrayList<Pair<Int, String>>() // (level, tagName)
        for (item in block.items) {
            val tag = if (item.number != null) "ol" else "ul"
            val level = item.level.coerceAtLeast(0)
            while (stack.isNotEmpty() && stack.last().first > level) {
                sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
            }
            if (stack.isNotEmpty() && stack.last().first == level) {
                if (stack.last().second != tag) {
                    sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
                    sb.append(openListTag(tag, item))
                    stack += level to tag
                } else {
                    sb.append("</li>")
                }
            } else {
                sb.append(openListTag(tag, item))
                stack += level to tag
            }

            val inlineHtml = renderInlineWithEmbeds(item.text, convertNewlines = true)
            val contentHtml = if (item.box != null) {
                if (item.isChecked) {
                    "<span style=\"color: $DOC_CHECK_GREEN;\">&#9745;</span> <span style=\"color: $DOC_MUTED_COLOR;\">$inlineHtml</span>"
                } else {
                    "<span style=\"color: $DOC_MUTED_COLOR;\">&#9744;</span> $inlineHtml"
                }
            } else {
                inlineHtml
            }
            val liListStyle = if (item.box != null) " list-style-type: none;" else ""
            sb.append(
                "<li style=\"font-family: $DOC_FONT_SANS; font-size: 11pt; line-height: 1.5; " +
                    "color: $DOC_TEXT_COLOR; margin: 0 0 3pt 0;$liListStyle\">$contentHtml"
            )
        }
        while (stack.isNotEmpty()) {
            sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
        }
        sb.append('\n')
        return sb.toString()
    }

    private fun openListTag(tag: String, item: NoteeListItem): String {
        val startAttr = if (tag == "ol") {
            val num = item.number?.trimEnd('.', ')')?.toIntOrNull()
            if (num != null && num != 1) " start=\"$num\"" else ""
        } else {
            ""
        }
        val listStyle = if (tag == "ul" && item.box != null) " list-style-type: none; padding-left: 14pt;" else " padding-left: 20pt;"
        return "<$tag$startAttr style=\"margin: 4pt 0 8pt 0;$listStyle\">"
    }

    private fun renderTable(block: NoteeBlock.Table): String {
        val sb = StringBuilder()
        val caption = block.caption?.text?.trim()?.takeIf { it.isNotEmpty() }
        if (caption != null) {
            sb.append(
                "<p style=\"font-family: $DOC_FONT_SANS; font-size: 9.5pt; font-weight: bold; " +
                    "color: $DOC_MUTED_COLOR; margin: 10pt 0 3pt 0;\">"
            )
            sb.append(renderInlineWithEmbeds(caption, convertNewlines = false))
            sb.append("</p>\n")
        }

        sb.append("<table style=\"border-collapse: collapse; width: 100%; margin: 4pt 0 10pt 0;\">")
        if (block.columns.isNotEmpty()) {
            val headerHeightCss = block.headerHeightDp?.let { " style=\"height: ${it}px;\"" }.orEmpty()
            sb.append("<thead><tr$headerHeightCss>")
            for (col in block.columns) {
                val bg = col.header.background?.let(palette::cellBackgroundHex) ?: DOC_TABLE_HEADER_BG
                val alignCss = col.alignment.toCssAlign()?.let { " text-align: $it;" }.orEmpty()
                val widthCss = col.widthDp?.let { " width: ${it}px;" }.orEmpty()
                sb.append(
                    "<th style=\"border: 1pt solid ${palette.border}; padding: 6pt 8pt; " +
                        "background-color: $bg; font-family: $DOC_FONT_SANS; font-size: 10pt; " +
                        "font-weight: bold; color: $DOC_TEXT_COLOR; vertical-align: top;$alignCss$widthCss\">"
                )
                sb.append(renderTableCellContent(col.header.text, isFormula = false, block = null, rowIdx = -1, colIdx = -1))
                sb.append("</th>")
            }
            sb.append("</tr></thead>")
        }

        if (block.rows.isNotEmpty()) {
            sb.append("<tbody>")
            block.rows.forEachIndexed { rIdx, row ->
                val isFooter = row.isFooter
                val rowHeightCss = row.heightDp?.let { " style=\"height: ${it}px;\"" }.orEmpty()
                sb.append("<tr$rowHeightCss>")
                for (cIdx in block.columns.indices) {
                    val cell = row.cells.getOrNull(cIdx)
                    val alignCss = block.columns[cIdx].alignment.toCssAlign()?.let { " text-align: $it;" }.orEmpty()
                    val bg = cell?.background?.let(palette::cellBackgroundHex)
                        ?: if (isFooter) DOC_TABLE_FOOTER_BG else null
                    val bgCss = bg?.let { " background-color: $it;" }.orEmpty()
                    val footerCss = if (isFooter) " font-weight: bold; border-top: 1.5pt solid $DOC_TABLE_FOOTER_BORDER;" else ""
                    sb.append(
                        "<td style=\"border: 1pt solid ${palette.border}; padding: 6pt 8pt; " +
                            "font-family: $DOC_FONT_SANS; font-size: 10pt; color: $DOC_TEXT_COLOR; " +
                            "vertical-align: top;$bgCss$footerCss$alignCss\">"
                    )
                    if (cell != null) {
                        sb.append(renderTableCellContent(cell.text, cell.isFormula, block, rIdx, cIdx))
                    }
                    sb.append("</td>")
                }
                sb.append("</tr>")
            }
            sb.append("</tbody>")
        }
        sb.append("</table>\n")
        return sb.toString()
    }

    private fun renderTableCellContent(
        rawText: String,
        isFormula: Boolean,
        block: NoteeBlock.Table?,
        rowIdx: Int,
        colIdx: Int,
    ): String {
        if (isFormula && block != null && rowIdx >= 0 && colIdx >= 0) {
            val evaluated = values.valueOfCell(block, rowIdx, colIdx)
            if (evaluated != null) {
                return renderEvaluatedCell(evaluated)
            }
        }
        return when (noteeTableCellCheckboxOf(rawText)) {
            true -> "<span style=\"color: $DOC_CHECK_GREEN;\">&#9745;</span>"
            false -> "<span style=\"color: $DOC_MUTED_COLOR;\">&#9744;</span>"
            null -> {
                val embeds = if ("![" in rawText) readNoteeEmbeds(rawText.trim()) else null
                if (embeds != null) {
                    embeds.joinToString("<br>") { embed ->
                        val img = inlineImages[embed.dest]
                        val displayName = displayNameOf(embed)
                        if (img != null) {
                            "<img src=\"data:${escapeHtml(img.mimeType)};base64,${img.base64}\" alt=\"${escapeHtml(displayName)}\" style=\"max-width: 120pt; max-height: 90pt;\">"
                        } else {
                            renderInlineAttachmentHtml(embed)
                        }
                    }
                } else {
                    renderInlineWithEmbeds(rawText, convertNewlines = false)
                }
            }
        }
    }

    private fun renderEvaluatedCell(data: NoteeData): String = when (data) {
        is NoteeData.Bool -> if (data.value) {
            "<span style=\"color: $DOC_CHECK_GREEN;\">&#9745;</span>"
        } else {
            "<span style=\"color: $DOC_MUTED_COLOR;\">&#9744;</span>"
        }
        is NoteeData.Error ->
            "<span style=\"color: ${palette.chipText}; background-color: ${palette.chipBg};\">${escapeHtml(data.problem.code)}</span>"
        else -> escapeHtml(formatNoteeData(data).text)
    }

    private fun renderCodeBlock(block: NoteeBlock.Code): String {
        if (block.language.equals("api", ignoreCase = true)) {
            return ""
        }
        if (noteeMapKindOf(block.language) != null) {
            return renderMapCard(block)
        }
        val graphKind = noteeGraphKindOf(block.language)
        if (graphKind != null) {
            return renderGraphTable(block, graphKind)
        }
        if (noteeBoardKindOf(block.language) != null) {
            return renderBoardCard(block)
        }

        val header = listOfNotNull(
            block.language.trim().takeIf { it.isNotEmpty() }?.uppercase(),
            block.title.withoutNoteeSettings().trim().takeIf { it.isNotEmpty() },
        ).joinToString(" \u00B7 ")
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 10pt 0;\"><tr>")
            append("<td style=\"border: 1pt solid $DOC_CODE_BORDER; background-color: $DOC_CODE_BLOCK_BG; padding: 8pt 10pt;\">")
            if (header.isNotEmpty()) {
                append(
                    "<p style=\"font-family: $DOC_FONT_SANS; font-size: 8.5pt; font-weight: bold; " +
                        "color: $DOC_MUTED_COLOR; margin: 0 0 4pt 0;\">${escapeHtml(header)}</p>"
                )
            }
            append(
                "<pre style=\"margin: 0; font-family: $DOC_FONT_MONO; font-size: 9.5pt; " +
                    "line-height: 1.4; white-space: pre-wrap; color: $DOC_TEXT_COLOR;\"><code>"
            )
            append(escapeHtml(block.code))
            append("</code></pre>")
            append("</td></tr></table>\n")
        }
    }

    private fun renderMapCard(block: NoteeBlock.Code): String {
        val mapTitle = noteeMapTitleOf(block.title).trim().ifBlank { "Map" }
        val parsed = readNoteeMap(block.code)
        val summaryParts = buildList {
            if (parsed.stats.totalKm > 0.0) {
                add("${formatMapDistance(parsed.stats.totalKm, NoteeMapUnit.Km)} km")
            }
            parsed.stats.durationDays?.takeIf { it > 0 }?.let { add("$it j") }
        }
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 8pt 0 10pt 0;\"><tr>")
            append("<td style=\"border: none; border-left: 3.5pt solid ${palette.calloutNote}; background-color: $DOC_MAP_BG; padding: 8pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10.5pt; color: $DOC_TEXT_COLOR;\">")
            append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 11pt; font-weight: bold; color: ${palette.calloutNote}; margin: 0 0 4pt 0;\">&#128205; ")
            append(escapeHtml(mapTitle))
            if (summaryParts.isNotEmpty()) {
                append(" <span style=\"font-weight: normal; font-size: 9.5pt; color: $DOC_MUTED_COLOR;\">(${escapeHtml(summaryParts.joinToString(" \u00B7 "))})</span>")
            }
            append("</p>")
            if (parsed.stops.isNotEmpty()) {
                append("<ol style=\"margin: 4pt 0 0 0; padding-left: 18pt;\">")
                for (stop in parsed.stops) {
                    append("<li style=\"font-family: $DOC_FONT_SANS; font-size: 10pt; line-height: 1.45; margin: 0 0 4pt 0;\">")
                    append("<strong>${escapeHtml(stop.name)}</strong>")
                    val meta = buildList {
                        if (stop.date.isNotBlank()) add(stop.date)
                        if (stop.transport != NoteeMapTransport.Auto) add(stop.transport.token)
                    }
                    if (meta.isNotEmpty()) {
                        append(" <span style=\"color: $DOC_MUTED_COLOR; font-size: 9pt;\">(${escapeHtml(meta.joinToString(" \u00B7 "))})</span>")
                    }
                    if (stop.note.isNotBlank()) {
                        append("<br>${renderInlineWithEmbeds(stop.note, convertNewlines = true)}")
                    }
                    for (photo in stop.photos) {
                        val embed = NoteeEmbed(photo.alt, photo.dest, null)
                        val img = inlineImages[photo.dest]
                        if (img != null) {
                            val name = displayNameOf(embed)
                            append("<br><img src=\"data:${escapeHtml(img.mimeType)};base64,${img.base64}\" alt=\"${escapeHtml(name)}\" style=\"max-width: 100%; margin-top: 3pt;\">")
                            append("<br><span style=\"font-size: 8.5pt; color: $DOC_MUTED_COLOR;\">&#128206; ${escapeHtml(name)}</span>")
                        } else {
                            append("<br>${renderInlineAttachmentHtml(embed)}")
                        }
                    }
                    append("</li>")
                }
                append("</ol>")
            }
            if (parsed.unresolved.isNotEmpty()) {
                append("<ul style=\"margin: 4pt 0 0 0; padding-left: 18pt;\">")
                for (u in parsed.unresolved) {
                    append("<li style=\"font-family: $DOC_FONT_SANS; font-size: 10pt; margin: 0 0 2pt 0;\"><strong>${escapeHtml(u.name)}</strong></li>")
                }
                append("</ul>")
            }
            append("</td></tr></table>\n")
        }
    }

    private fun renderGraphTable(block: NoteeBlock.Code, graphKind: String): String {
        val graphTitle = noteeGraphTitleOf(block.title).trim()
        val parsed = readNoteeGraph(block.code, graphKind, values::valueOfFormula)
        val validSeries = parsed.series.mapIndexedNotNull { idx, valuesList ->
            if (valuesList == null) null else (parsed.seriesNames.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "S${idx + 1}") to valuesList
        }
        if (validSeries.isEmpty()) {
            val fallback = graphTitle.ifBlank { "Graph" }
            return "<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 10pt 0;\"><tr>" +
                "<td style=\"border: 1pt solid ${palette.border}; background-color: $DOC_TABLE_HEADER_BG; padding: 6pt 10pt; " +
                "font-family: $DOC_FONT_SANS; font-size: 10pt; color: $DOC_MUTED_COLOR;\">" +
                "&#128202; <strong>${escapeHtml(fallback)}</strong></td></tr></table>\n"
        }

        val sb = StringBuilder()
        if (graphTitle.isNotEmpty()) {
            sb.append(
                "<p style=\"font-family: $DOC_FONT_SANS; font-size: 10pt; font-weight: bold; " +
                    "color: $DOC_TEXT_COLOR; margin: 10pt 0 3pt 0;\">&#128202; ${escapeHtml(graphTitle)}</p>\n"
            )
        }
        val rowCount = if (parsed.xLabels != null) {
            parsed.xLabels.size
        } else if (parsed.xValues.isNotEmpty()) {
            parsed.xValues.size
        } else {
            validSeries.maxOf { it.second.size }
        }
        val isPie = graphKind == "pie"
        val pieTotal = if (isPie) validSeries.first().second.filter { it > 0 }.sum() else 0.0
        val showPercent = isPie && pieTotal > 0.0

        sb.append("<table style=\"border-collapse: collapse; width: 100%; margin: 4pt 0 10pt 0;\"><thead><tr>")
        sb.append(
            "<th style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; background-color: $DOC_TABLE_HEADER_BG; " +
                "font-family: $DOC_FONT_SANS; font-size: 9.5pt; font-weight: bold; text-align: left;\">&nbsp;</th>"
        )
        for ((name, _) in validSeries) {
            sb.append(
                "<th style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; background-color: $DOC_TABLE_HEADER_BG; " +
                    "font-family: $DOC_FONT_SANS; font-size: 9.5pt; font-weight: bold; text-align: right;\">${escapeHtml(name)}</th>"
            )
        }
        if (showPercent) {
            sb.append(
                "<th style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; background-color: $DOC_TABLE_HEADER_BG; " +
                    "font-family: $DOC_FONT_SANS; font-size: 9.5pt; font-weight: bold; text-align: right;\">%</th>"
            )
        }
        sb.append("</tr></thead><tbody>")
        for (r in 0 until rowCount) {
            val label = parsed.xLabels?.getOrNull(r)
                ?: parsed.xValues.getOrNull(r)?.let { noteeShownNumber(NoteeData.Number(it)) }
                ?: "${r + 1}"
            sb.append("<tr>")
            sb.append("<td style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; font-family: $DOC_FONT_SANS; font-size: 9.5pt;\">${escapeHtml(label)}</td>")
            for ((_, seriesVals) in validSeries) {
                val cellVal = seriesVals.getOrNull(r)?.let { noteeShownNumber(NoteeData.Number(it)) }.orEmpty()
                sb.append("<td style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; font-family: $DOC_FONT_SANS; font-size: 9.5pt; text-align: right;\">${escapeHtml(cellVal)}</td>")
            }
            if (showPercent) {
                val v = validSeries.first().second.getOrNull(r)?.coerceAtLeast(0.0) ?: 0.0
                val pct = round((v / pieTotal) * 1000.0) / 10.0
                sb.append("<td style=\"border: 1pt solid ${palette.border}; padding: 5pt 8pt; font-family: $DOC_FONT_SANS; font-size: 9.5pt; text-align: right;\">${escapeHtml(noteeShownNumber(NoteeData.Number(pct)))}%</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table>\n")
        return sb.toString()
    }

    private fun renderBoardCard(block: NoteeBlock.Code): String {
        val spec = parseNoteeBoardFence(block)
        val boardTitle = spec.title.trim().ifBlank { "Whiteboard" }
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 8pt 0 10pt 0;\"><tr>")
            append("<td style=\"border: 1pt solid ${palette.border}; background-color: $DOC_TABLE_HEADER_BG; padding: 8pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10.5pt; color: $DOC_TEXT_COLOR;\">")
            append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 11pt; font-weight: bold; margin: 0 0 4pt 0;\">${escapeHtml(boardTitle)}</p>")
            val noteCardIds = spec.noteCardRefs.mapTo(mutableSetOf()) { "note:${it.first}" }
            val textItems = spec.textIndex.filterNot { it.first in noteCardIds }
            if (textItems.isNotEmpty()) {
                append("<ul style=\"margin: 4pt 0; padding-left: 18pt;\">")
                for ((_, text) in textItems) {
                    append("<li style=\"font-family: $DOC_FONT_SANS; font-size: 10pt; margin: 0 0 2pt 0;\">${renderInlineWithEmbeds(text, convertNewlines = false)}</li>")
                }
                append("</ul>")
            }
            for ((_, cardTitle) in spec.noteCardRefs) {
                if (cardTitle.isNotBlank()) {
                    append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10pt; margin: 3pt 0;\">&#128196; <strong>${escapeHtml(cardTitle)}</strong></p>")
                }
            }
            for ((dest, alt) in spec.imageEmbeds) {
                val embed = NoteeEmbed(alt, dest, null)
                val img = inlineImages[dest]
                if (img != null) {
                    val name = displayNameOf(embed)
                    append("<p style=\"margin: 4pt 0;\"><img src=\"data:${escapeHtml(img.mimeType)};base64,${img.base64}\" alt=\"${escapeHtml(name)}\" style=\"max-width: 100%;\"></p>")
                    append(renderEmbedCaption(name, alt, safeLinkUrl(attachmentUrls[dest]), align = "left"))
                } else {
                    append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 9.5pt; margin: 3pt 0;\">${renderInlineAttachmentHtml(embed)}</p>")
                }
            }
            append("</td></tr></table>\n")
        }
    }

    private fun renderVarTable(vars: List<Pair<NoteeBlock.Directive, NoteeField>>): String {
        val sb = StringBuilder()
        sb.append("<table style=\"border-collapse: collapse; width: 100%; margin: 6pt 0 10pt 0;\"><tbody>")
        for ((directive, field) in vars) {
            val evaluated = values.valueOfField(directive)
            val valHtml = when {
                field.type == "bool" && evaluated is NoteeData.Bool -> if (evaluated.value) {
                    "<span style=\"color: $DOC_CHECK_GREEN;\">&#9745;</span>"
                } else {
                    "<span style=\"color: $DOC_MUTED_COLOR;\">&#9744;</span>"
                }
                evaluated != null -> {
                    val shown = formatNoteeData(evaluated)
                    if (shown.isChip) {
                        "<span style=\"color: ${palette.chipText}; background-color: ${palette.chipBg};\">${escapeHtml(shown.text)}</span>"
                    } else {
                        escapeHtml(shown.text)
                    }
                }
                else -> escapeHtml(field.value.text)
            }
            sb.append("<tr>")
            sb.append(
                "<td style=\"width: 32%; border: 1pt solid $DOC_TITLE_BORDER; background-color: $DOC_QUOTE_BG; " +
                    "padding: 5pt 8pt; font-family: $DOC_FONT_SANS; font-size: 10pt; font-weight: bold; color: $DOC_HEADING_MUTED;\">"
            )
            sb.append(escapeHtml(field.label))
            sb.append("</td>")
            sb.append(
                "<td style=\"border: 1pt solid $DOC_TITLE_BORDER; padding: 5pt 8pt; " +
                    "font-family: $DOC_FONT_SANS; font-size: 10pt; color: $DOC_TEXT_COLOR;\">"
            )
            sb.append(valHtml)
            sb.append("</td></tr>")
        }
        sb.append("</tbody></table>\n")
        return sb.toString()
    }

    private fun renderDirective(block: NoteeBlock.Directive): String {
        if (block.name == "notee") return ""
        if (isNoteeNoteLink(block)) {
            val reading = values.linkOf(block) as? NoteeNoteLink ?: readNoteeNoteLink(block) as? NoteeNoteLink ?: return ""
            val linked = values.linkedOf(block)
            val (icon, titleText) = when (linked) {
                is NoteeLinked.Found -> "&#128196;" to linked.title.ifBlank { reading.label.ifBlank { reading.name } }
                NoteeLinked.Locked -> "&#128274;" to reading.label.ifBlank { reading.name }
                else -> "&#128196;" to reading.label.ifBlank { reading.name }
            }
            return "<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; margin: 4pt 0 8pt 0; color: $DOC_TEXT_COLOR;\">" +
                "$icon <strong>${escapeHtml(titleText)}</strong></p>\n"
        }
        val label = block.label?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
        return renderParagraphText(label)
    }

    private fun renderContainer(block: NoteeBlock.Container): String {
        if (block.isWebClip()) {
            val meta = parseWebClipMeta(block)
            val safeUrl = safeLinkUrl(meta.url)
            val innerHtml = renderBlocks(block.blocks, isTopLevel = false)
            return buildString {
                append("<table style=\"border-collapse: collapse; width: 100%; margin: 8pt 0 10pt 0;\"><tr>")
                append("<td style=\"border: 1pt solid ${palette.border}; border-left: 3.5pt solid ${palette.link}; background-color: $DOC_QUOTE_BG; padding: 8pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10pt; color: $DOC_TEXT_COLOR;\">")
                append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; font-weight: bold; margin: 0 0 2pt 0;\">")
                if (safeUrl != null) {
                    append("<a href=\"${escapeHtml(safeUrl)}\" style=\"color: ${palette.link}; text-decoration: underline;\">${escapeHtml(meta.title)}</a>")
                } else {
                    append(escapeHtml(meta.title))
                }
                append("</p>")
                meta.domain?.takeIf { it.isNotBlank() }?.let { domain ->
                    append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 8.5pt; color: $DOC_MUTED_COLOR; margin: 0 0 4pt 0;\">${escapeHtml(domain)}</p>")
                }
                meta.excerpt?.takeIf { it.isNotBlank() }?.let { excerpt ->
                    append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 9.5pt; color: ${palette.quoteText}; margin: 0 0 6pt 0;\">${escapeHtml(excerpt)}</p>")
                }
                append(innerHtml)
                append("</td></tr></table>\n")
            }
        }

        val innerHtml = renderBlocks(block.blocks, isTopLevel = false)
        val label = block.label?.trim()?.takeIf { it.isNotEmpty() }
        if (label == null && innerHtml.isEmpty()) return ""
        return buildString {
            append("<table style=\"border-collapse: collapse; width: 100%; margin: 8pt 0 10pt 0;\"><tr>")
            append("<td style=\"border: none; border-left: 3pt solid ${palette.border}; background-color: $DOC_QUOTE_BG; padding: 6pt 12pt; font-family: $DOC_FONT_SANS; font-size: 10.5pt; color: $DOC_TEXT_COLOR;\">")
            if (label != null) {
                append("<p style=\"font-family: $DOC_FONT_SANS; font-size: 10.5pt; font-weight: bold; color: $DOC_TEXT_COLOR; margin: 0")
                if (innerHtml.isNotEmpty()) append(" 0 6pt 0")
                append(";\">${renderInlineWithEmbeds(label, convertNewlines = false)}</p>")
            }
            append(innerHtml)
            append("</td></tr></table>\n")
        }
    }

    private fun renderInlineWithEmbeds(raw: String, convertNewlines: Boolean): String {
        if ("![" !in raw) {
            return renderGoogleDocInlineHtml(parseNoteeInline(raw, valueOf), palette, convertNewlines)
        }
        val placeholders = mutableListOf<Pair<String, String>>()
        val replaced = replaceInlineEmbedsOutsideCode(raw) { embed ->
            val token = "\uE000EMB${placeholders.size}\uE001"
            placeholders += token to renderInlineAttachmentHtml(embed)
            token
        }
        var html = renderGoogleDocInlineHtml(parseNoteeInline(replaced, valueOf), palette, convertNewlines)
        for ((token, replacementHtml) in placeholders) {
            html = html.replace(token, replacementHtml)
        }
        return html
    }
}

private data class HeadingStyle(
    val fontSize: String,
    val color: String,
    val marginTop: String,
    val marginBottom: String,
    val extraCss: String,
)

private fun formatNoteeData(data: NoteeData): NoteeShownValue = when (data) {
    is NoteeData.Number -> NoteeShownValue(noteeShownNumber(data), isChip = false)
    is NoteeData.Text -> NoteeShownValue(data.text, isChip = false)
    is NoteeData.Bool -> NoteeShownValue(if (data.value) "\u2713" else "\u2717", isChip = false)
    NoteeData.Empty -> NoteeShownValue("", isChip = false)
    NoteeData.Waiting -> NoteeShownValue("\u2026", isChip = false)
    is NoteeData.Items -> NoteeShownValue(data.items.joinToString(", ") { formatNoteeData(it).text }, isChip = false)
    is NoteeData.Record -> NoteeShownValue(data.fields.entries.joinToString(", ") { (k, v) -> "$k: ${formatNoteeData(v).text}" }, isChip = false)
    is NoteeData.Error -> NoteeShownValue(data.problem.code, isChip = true)
}

private fun replaceInlineEmbedsOutsideCode(raw: String, replace: (NoteeEmbed) -> String): String {
    val sb = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        if (raw[i] == '`') {
            var tickCount = 0
            while (i + tickCount < raw.length && raw[i + tickCount] == '`') tickCount++
            val ticks = raw.substring(i, i + tickCount)
            val close = raw.indexOf(ticks, i + tickCount)
            if (close >= 0) {
                sb.append(raw, i, close + tickCount)
                i = close + tickCount
                continue
            }
        }
        val match = INLINE_EMBED_REGEX.matchAt(raw, i)
        if (match != null) {
            val alt = match.groupValues[1].replace(Regex("""\\(.)"""), "$1")
            val dest = match.groupValues[2]
            val attrs = match.groupValues[3].takeIf { it.isNotEmpty() }
            sb.append(replace(NoteeEmbed(alt, dest, attrs, match.range.first, match.range.last + 1)))
            i = match.range.last + 1
            continue
        }
        sb.append(raw[i])
        i++
    }
    return sb.toString()
}

private fun splitParagraphs(text: String): List<String> {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val paragraphs = mutableListOf<String>()
    val current = mutableListOf<String>()
    for (line in lines) {
        if (line.isBlank()) {
            if (current.isNotEmpty()) {
                paragraphs += current.joinToString("\n")
                current.clear()
            }
        } else {
            current += line
        }
    }
    if (current.isNotEmpty()) {
        paragraphs += current.joinToString("\n")
    }
    return paragraphs
}

private data class DocSpanTag(val order: Int, val open: String, val close: String)

private fun renderGoogleDocInlineHtml(
    inline: NoteeInline,
    palette: NoteeHtmlPalette,
    convertNewlines: Boolean,
): String {
    val text = inline.text
    if (text.isEmpty()) return ""
    val activeSpans = inline.spans.filter { span ->
        span.end > 0 && span.start < text.length &&
            span !is NoteeSpan.UnknownDirective &&
            (span !is NoteeSpan.Value || span.isChip)
    }
    if (activeSpans.isEmpty()) {
        return escapeHtmlWithBreaks(text, convertNewlines)
    }

    val points = ArrayList<Int>(activeSpans.size * 2 + 2)
    points += 0
    points += text.length
    for (span in activeSpans) {
        if (span.start in 1 until text.length) points += span.start
        if (span.end in 1 until text.length) points += span.end
    }
    points.sort()
    val unique = ArrayList<Int>(points.size)
    for (p in points) {
        if (unique.isEmpty() || unique.last() != p) unique += p
    }

    val sb = StringBuilder(text.length + activeSpans.size * 24)
    val openTags = ArrayList<DocSpanTag>()
    for (idx in 0 until unique.lastIndex) {
        val segStart = unique[idx]
        val segEnd = unique[idx + 1]
        if (segStart >= segEnd) continue
        val desired = activeDocTagsAt(activeSpans, segStart, palette)
        var common = 0
        while (common < openTags.size && common < desired.size && openTags[common] == desired[common]) {
            common++
        }
        for (j in openTags.lastIndex downTo common) {
            sb.append(openTags.removeAt(j).close)
        }
        for (j in common until desired.size) {
            val tag = desired[j]
            sb.append(tag.open)
            openTags += tag
        }
        sb.append(escapeHtmlWithBreaks(text.substring(segStart, segEnd), convertNewlines))
    }
    for (j in openTags.lastIndex downTo 0) {
        sb.append(openTags[j].close)
    }
    return sb.toString()
}

private fun activeDocTagsAt(spans: List<NoteeSpan>, pos: Int, palette: NoteeHtmlPalette): List<DocSpanTag> {
    val tags = ArrayList<DocSpanTag>(4)
    val seen = HashSet<Int>(4)
    for (span in spans) {
        if (pos < span.start || pos >= span.end) continue
        val tag = when (span) {
            is NoteeSpan.Link -> {
                val safeUrl = safeLinkUrl(span.url) ?: continue
                DocSpanTag(0, "<a href=\"${escapeHtml(safeUrl)}\" style=\"color: ${palette.link}; text-decoration: underline;\">", "</a>")
            }
            is NoteeSpan.Highlight ->
                DocSpanTag(1, "<span style=\"background-color: ${palette.highlight};\">", "</span>")
            is NoteeSpan.Code ->
                DocSpanTag(2, "<code style=\"font-family: $DOC_FONT_MONO; font-size: 9.5pt; background-color: $DOC_CODE_BG; color: $DOC_TEXT_COLOR;\">", "</code>")
            is NoteeSpan.Colored ->
                DocSpanTag(3, "<span style=\"color: ${palette.colorHex(span.color)};\">", "</span>")
            is NoteeSpan.Bold ->
                DocSpanTag(4, "<strong>", "</strong>")
            is NoteeSpan.Italic ->
                DocSpanTag(5, "<em>", "</em>")
            is NoteeSpan.Underline ->
                DocSpanTag(6, "<u>", "</u>")
            is NoteeSpan.Strike ->
                DocSpanTag(7, "<s>", "</s>")
            is NoteeSpan.Value -> if (span.isChip) {
                DocSpanTag(8, "<span style=\"color: ${palette.chipText}; background-color: ${palette.chipBg};\">", "</span>")
            } else {
                continue
            }
            is NoteeSpan.UnknownDirective -> continue
        }
        if (seen.add(tag.order)) tags += tag
    }
    tags.sortBy { it.order }
    return tags
}

private fun safeLinkUrl(raw: String?): String? {
    val trimmed = raw?.trim() ?: return null
    return trimmed.takeIf {
        it.startsWith("https://", ignoreCase = true) ||
            it.startsWith("http://", ignoreCase = true) ||
            it.startsWith("mailto:", ignoreCase = true)
    }
}

private fun NoteeTableAlignment.toCssAlign(): String? = when (this) {
    NoteeTableAlignment.Left -> "left"
    NoteeTableAlignment.Center -> "center"
    NoteeTableAlignment.Right -> "right"
    NoteeTableAlignment.None -> null
}

private fun escapeHtml(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }
}

private fun escapeHtmlWithBreaks(text: String, convertNewlines: Boolean): String = buildString(text.length) {
    var i = 0
    while (i < text.length) {
        when (val c = text[i]) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            '\r' -> {
                if (convertNewlines) append("<br>") else append(c)
                if (i + 1 < text.length && text[i + 1] == '\n') i++
            }
            '\n' -> if (convertNewlines) append("<br>") else append(c)
            else -> append(c)
        }
        i++
    }
}

private fun blendOverWhite(hex: String, alpha: Double): String {
    val clean = hex.removePrefix("#")
    if (clean.length != 6) return hex
    val r = clean.substring(0, 2).toIntOrNull(16) ?: return hex
    val g = clean.substring(2, 4).toIntOrNull(16) ?: return hex
    val b = clean.substring(4, 6).toIntOrNull(16) ?: return hex
    val nr = (r * alpha + 255.0 * (1.0 - alpha)).roundToInt().coerceIn(0, 255)
    val ng = (g * alpha + 255.0 * (1.0 - alpha)).roundToInt().coerceIn(0, 255)
    val nb = (b * alpha + 255.0 * (1.0 - alpha)).roundToInt().coerceIn(0, 255)
    return "#" + nr.toHexByte() + ng.toHexByte() + nb.toHexByte()
}

private fun Int.toHexByte(): String = toString(16).uppercase().padStart(2, '0')
