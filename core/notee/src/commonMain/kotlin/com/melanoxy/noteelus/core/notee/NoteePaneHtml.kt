package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.common.normalizeHexColor
import kotlin.math.roundToInt

// Colors and styles for HTML clipboard output, aligned with Noteelus's Light theme so pasted
// content reads crisply on white email, document, and notes backgrounds.
data class NoteeHtmlPalette(
    val red: String = "#EA312C",
    val green: String = "#74C579",
    val blue: String = "#1985F6",
    val link: String = "#5A90CC",
    val highlight: String = "#FFF499", // CanaryYellow #FFE300 at 40% over #FFFFFF
    val codeBg: String = "#EEEEEE",
    val blockBg: String = "#F5F5F5",
    val border: String = "#D8DCDF",
    val quoteText: String = "#505050",
    val chipText: String = "#EA312C",
    val chipBg: String = "#FCE6E6", // #EA312C at 12% over #FFFFFF
    val calloutNote: String = "#5A90CC",
    val calloutTip: String = "#74C579",
    val calloutImportant: String = "#BF64FF",
    val calloutWarning: String = "#FFB949",
    val calloutCaution: String = "#EA312C",
) {
    fun colorHex(color: NoteeColor): String = when (color) {
        NoteeColor.Red -> red
        NoteeColor.Green -> green
        NoteeColor.Blue -> blue
        is NoteeColor.Custom -> normalizeHexColor(color.hex) ?: red
    }

    // Soft 16% wash over white (#FFFFFF), matching NoteTable's Light theme cell background.
    fun cellBackgroundHex(color: NoteeColor): String = blendOverWhite(colorHex(color), 0.16)

    fun calloutColorHex(type: NoteeCalloutType): String = when (type) {
        NoteeCalloutType.Note -> calloutNote
        NoteeCalloutType.Tip -> calloutTip
        NoteeCalloutType.Important -> calloutImportant
        NoteeCalloutType.Warning -> calloutWarning
        NoteeCalloutType.Caution -> calloutCaution
    }

    companion object {
        val Light = NoteeHtmlPalette()
    }
}

private const val MONO_FONT_STACK = "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace"

// Wraps an HTML fragment in a complete UTF-8 HTML document with StartFragment/EndFragment markers
// compatible with macOS NSPasteboard, Windows CF_HTML, Android ClipData, iOS UIPasteboard, and browsers.
fun wrapNoteeHtmlFragment(fragment: String): String =
    "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body><!--StartFragment-->$fragment<!--EndFragment--></body></html>"

// Generates a styled HTML document for the rendered pane selection [minSource, maxSource) of note.
// Returns null if the selection produces no content.
fun noteePaneSelectionHtml(
    note: String,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
): String? {
    val from = minSource.coerceIn(0, note.length)
    val to = maxSource.coerceIn(from, note.length)
    if (from >= to) return null
    val blocks = parseNoteeBlocks(note)
    val fragment = renderHtmlBlocks(note, blocks, from, to, valueOf, palette)
    if (fragment.isEmpty()) return null
    return wrapNoteeHtmlFragment(fragment)
}

// Generates a styled HTML document for a selection inside a single pane text block (paragraph, title,
// quote, callout, details label, list item, or code block).
// Partial substrings omit block wrappers so pasting into an email/document sentence stays inline.
fun noteePaneTextSliceHtml(
    blockRaw: String,
    kind: NoteePaneText?,
    shownFrom: Int,
    shownTo: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
): String? {
    if (kind == NoteePaneText.Code) {
        val lines = NoteePaneText.Code.linesOf(blockRaw) ?: return null
        val text = lines.textOf(blockRaw)
        val from = shownFrom.coerceIn(0, text.length)
        val to = shownTo.coerceIn(from, text.length)
        if (from >= to) return null
        val slice = text.substring(from, to)
        val isFullOrMultiline = (from == 0 && to == text.length) || slice.contains('\n') || slice.contains('\r')
        val fragment = if (isFullOrMultiline) {
            noteeCodeBlockHtmlFragment(slice, palette)
        } else {
            "<code style=\"font-family: $MONO_FONT_STACK; font-size: 0.92em; background-color: ${palette.codeBg}; padding: 1px 4px; border-radius: 3px;\">${escapeHtml(slice)}</code>"
        }
        return wrapNoteeHtmlFragment(fragment)
    }

    val text = if (kind == null) blockRaw else kind.linesOf(blockRaw)?.textOf(blockRaw) ?: return null
    val inline = parseNoteeInline(text, valueOf)
    val from = shownFrom.coerceIn(0, inline.text.length)
    val to = shownTo.coerceIn(from, inline.text.length)
    if (from >= to) return null
    val isFull = from == 0 && to == inline.text.length
    val inlineHtml = noteeInlineHtml(inline, from, to, palette, convertNewlines = true)
    if (inlineHtml.isEmpty()) return null

    val fragment = when {
        !isFull -> inlineHtml
        kind == NoteePaneText.Title -> {
            val level = parseNoteeBlocks(blockRaw).filterIsInstance<NoteeBlock.Title>().firstOrNull()?.level ?: 1
            headingHtml(level, inlineHtml)
        }
        kind == NoteePaneText.Quote -> blockquoteHtml(inlineHtml, palette)
        kind is NoteePaneText.ListItem -> {
            val item = parseNoteeBlocks(blockRaw).filterIsInstance<NoteeBlock.ItemList>().firstOrNull()?.items?.getOrNull(kind.index)
            if (item != null) renderListItemsHtml(listOf(item to inlineHtml)) else inlineHtml
        }
        kind == NoteePaneText.CalloutTitle -> "<strong>$inlineHtml</strong>"
        kind == NoteePaneText.CalloutBody -> inlineHtml
        kind == NoteePaneText.DetailsLabel -> "<strong>$inlineHtml</strong>"
        else -> inlineHtml
    }
    return wrapNoteeHtmlFragment(fragment)
}

// Generates a styled HTML document for a copied code block.
fun noteeCodeHtml(code: String, palette: NoteeHtmlPalette = NoteeHtmlPalette.Light): String? {
    if (code.isEmpty()) return null
    return wrapNoteeHtmlFragment(noteeCodeBlockHtmlFragment(code, palette))
}

internal fun noteeCodeBlockHtmlFragment(code: String, palette: NoteeHtmlPalette = NoteeHtmlPalette.Light): String {
    val normalized = code.replace("\r\n", "\n").replace('\r', '\n')
    return "<pre style=\"margin: 0.5em 0; padding: 0.7em 0.9em; background-color: ${palette.blockBg}; border-radius: 6px; font-family: $MONO_FONT_STACK; font-size: 0.92em; white-space: pre-wrap;\"><code>${escapeHtml(normalized)}</code></pre>"
}

// Generates a styled HTML fragment for a table (or a selected rectangle of cells).
fun noteeTableHtmlFragment(
    rows: List<List<NoteeInline>>,
    backgrounds: List<List<NoteeColor?>> = emptyList(),
    alignments: List<NoteeTableAlignment> = emptyList(),
    headerRow: List<NoteeInline>? = null,
    headerBackgrounds: List<NoteeColor?> = emptyList(),
    footerRowIndices: Set<Int> = emptySet(),
    caption: NoteeInline? = null,
    checkboxes: List<List<Boolean?>> = emptyList(),
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
    columnWidthsDp: List<Int?> = emptyList(),
    headerHeightDp: Int? = null,
    rowHeightsDp: List<Int?> = emptyList(),
): String {
    val sb = StringBuilder()
    sb.append("<table style=\"border-collapse: collapse; margin: 0.5em 0;\">")
    if (caption != null && caption.text.isNotEmpty()) {
        sb.append("<caption style=\"caption-side: top; text-align: left; font-style: italic; margin-bottom: 0.35em;\">")
        sb.append(noteeInlineHtml(caption, palette = palette))
        sb.append("</caption>")
    }
    if (headerRow != null && headerRow.isNotEmpty()) {
        val headerHeightCss = headerHeightDp?.let { " style=\"height: ${it}px;\"" }.orEmpty()
        sb.append("<thead><tr$headerHeightCss>")
        headerRow.forEachIndexed { col, inline ->
            val align = alignments.getOrNull(col).toCssAlign()
            val width = columnWidthsDp.getOrNull(col)
            val bg = headerBackgrounds.getOrNull(col)?.let { palette.cellBackgroundHex(it) } ?: palette.blockBg
            sb.append("<th style=\"border: 1px solid ${palette.border}; padding: 6px 10px; font-weight: bold; background-color: $bg;")
            if (align != null) sb.append(" text-align: $align;")
            if (width != null) sb.append(" width: ${width}px;")
            sb.append("\">")
            sb.append(noteeInlineHtml(inline, palette = palette))
            sb.append("</th>")
        }
        sb.append("</tr></thead>")
    }
    if (rows.isNotEmpty()) {
        sb.append("<tbody>")
        rows.forEachIndexed { rIdx, row ->
            val isFooter = rIdx in footerRowIndices
            val rowHeightCss = rowHeightsDp.getOrNull(rIdx)?.let { " style=\"height: ${it}px;\"" }.orEmpty()
            sb.append("<tr$rowHeightCss>")
            row.forEachIndexed { col, inline ->
                val align = alignments.getOrNull(col).toCssAlign()
                val bg = backgrounds.getOrNull(rIdx)?.getOrNull(col)?.let { palette.cellBackgroundHex(it) }
                val checkbox = checkboxes.getOrNull(rIdx)?.getOrNull(col)
                sb.append("<td style=\"border: 1px solid ${palette.border}; padding: 6px 10px;")
                if (bg != null) sb.append(" background-color: $bg;")
                if (isFooter) sb.append(" font-weight: bold;")
                if (align != null) sb.append(" text-align: $align;")
                sb.append("\">")
                when (checkbox) {
                    false -> sb.append("&#9744;")
                    true -> sb.append("&#9745;")
                    null -> sb.append(noteeInlineHtml(inline, palette = palette))
                }
                sb.append("</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody>")
    }
    sb.append("</table>")
    return sb.toString()
}

// Dual raw slices of a rendered pane block selection: inlineRaw is safe to paste inside an existing
// line (no block prefix like "# " or "> "), while blockRaw carries the block prefix when the entire
// block is selected (or multi-line paragraph source) for pasting at block level or in the raw editor.
data class NoteeRawSlices(
    val inlineRaw: String?,
    val blockRaw: String?,
)

// Extracts both inlineRaw and blockRaw for shown offsets [shownFrom, shownTo) of blockRaw.
// Plain code blocks return null so pasting never interprets markdown.
fun noteePaneTextRawSlices(
    blockRaw: String,
    kind: NoteePaneText?,
    shownFrom: Int,
    shownTo: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): NoteeRawSlices? {
    if (kind?.isPlain == true) return null
    val lines = if (kind == null) null else kind.linesOf(blockRaw) ?: return null
    val text = if (kind == null) blockRaw else lines!!.textOf(blockRaw)
    val inlineSlice = noteeInlineRawSlice(text, shownFrom, shownTo, valueOf) ?: return null
    val fullLen = parseNoteeInline(text, valueOf).text.length
    val isFullBlock = fullLen > 0 && shownFrom <= 0 && shownTo >= fullLen
    val fullBlockRaw: String? = when (kind) {
        NoteePaneText.Title, NoteePaneText.Quote -> if (isFullBlock) blockRaw else null
        is NoteePaneText.ListItem -> if (isFullBlock) {
            val item = noteeListOf(blockRaw)?.items?.getOrNull(kind.index)
            val end = lines!!.ranges.lastOrNull()?.end
            if (item != null && end != null && item.start <= end && end <= blockRaw.length) {
                blockRaw.substring(item.start, end)
            } else null
        } else null
        null, is NoteePaneText.ParagraphSegment -> if ('\n' in inlineSlice) inlineSlice else null
        else -> null
    }
    return NoteeRawSlices(inlineRaw = inlineSlice, blockRaw = fullBlockRaw)
}

// Extracts a lossless raw Notee inline source slice for shown offsets [shownFrom, shownTo) of blockRaw.
// Marks wrapping the slice boundary are kept balanced. Returns null when the range cannot be sliced cleanly.
fun noteePaneTextRawSlice(
    blockRaw: String,
    kind: NoteePaneText?,
    shownFrom: Int,
    shownTo: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): String? = noteePaneTextRawSlices(blockRaw, kind, shownFrom, shownTo, valueOf)?.let { it.blockRaw ?: it.inlineRaw }

// Extracts a lossless raw Notee inline source slice for shown offsets [shownFrom, shownTo) of inlineSource.
fun noteeInlineRawSlice(
    inlineSource: String,
    shownFrom: Int,
    shownTo: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): String? {
    val original = parseNoteeInline(inlineSource, valueOf)
    val len = original.text.length
    val from = shownFrom.coerceIn(0, len)
    val to = shownTo.coerceIn(from, len)
    if (from >= to) return null
    if (from == 0 && to == len) return inlineSource

    val trimmedTail = if (to < len) {
        noteeSourceEditOf(inlineSource, to, len, "", valueOf, keepsKind = { true })
            ?.let { inlineSource.replaceRange(it.start, it.end, it.text) }
            ?: return null
    } else {
        inlineSource
    }
    val sliced = if (from > 0) {
        noteeSourceEditOf(trimmedTail, 0, from, "", valueOf, keepsKind = { true })
            ?.let { trimmedTail.replaceRange(it.start, it.end, it.text) }
            ?: return null
    } else {
        trimmedTail
    }

    val expectedText = original.text.substring(from, to)
    val expectedStyles = noteeShownStylesOf(original).subList(from, to)
    val actual = parseNoteeInline(sliced, valueOf)
    if (actual.text == expectedText && noteeShownStylesOf(actual) == expectedStyles) return sliced
    return null
}

// Inserts raw inline Notee source at [from, to) of shown text in inlineSource, preserving the block kind
// and keeping pasted inline marks intact. Returns the NoteeSourceEdit and caret offset in the resulting
// shown text, or null if the insertion cannot cleanly preserve styles and block kind.
fun noteeRawInlinePasteEdit(
    inlineSource: String,
    from: Int,
    to: Int,
    rawInserted: String,
    valueOf: ((String) -> NoteeShownValue)? = null,
    keepsKind: (String) -> Boolean = ::readsAsNoteeParagraphs,
): Pair<NoteeSourceEdit, Int>? {
    if (rawInserted.isEmpty()) return null
    val baseInline = parseNoteeInline(inlineSource, valueOf)
    val baseLen = baseInline.text.length
    val clampedFrom = from.coerceIn(0, baseLen)
    val clampedTo = to.coerceIn(clampedFrom, baseLen)

    val clearedSource = if (clampedFrom < clampedTo) {
        val del = noteeSourceEditOf(inlineSource, clampedFrom, clampedTo, "", valueOf, keepsKind = { true }) ?: return null
        inlineSource.replaceRange(del.start, del.end, del.text)
    } else {
        inlineSource
    }

    val (afterDelete, map) = parseNoteeInlineWithMap(clearedSource, valueOf)
    val insertShownAt = clampedFrom.coerceIn(0, afterDelete.text.length)
    val insertedInline = parseNoteeInline(rawInserted, valueOf)
    val expectedShown = afterDelete.text.substring(0, insertShownAt) + insertedInline.text + afterDelete.text.substring(insertShownAt)
    val expectedCaret = insertShownAt + insertedInline.text.length

    val candidates = LinkedHashSet<Int>()
    val primary = when {
        afterDelete.text.isEmpty() -> clearedSource.length
        insertShownAt <= 0 -> map.sourceStart(0)
        insertShownAt >= afterDelete.text.length -> map.sourceEnd(afterDelete.text.lastIndex)
        else -> map.sourceEnd(insertShownAt - 1)
    }
    val atStyleBoundary = insertShownAt <= 0 ||
        insertShownAt >= afterDelete.text.length ||
        map.styles.any { it[2] == primary && map.sourceStart(insertShownAt) >= it[3] }
    val deletedFlags = BooleanArray(clearedSource.length)
    val outerPlaces = b1StylePlaces(clearedSource, map.styles, deletedFlags, primary)
    if (atStyleBoundary) {
        candidates.addAll(outerPlaces)
        candidates += primary
        if (insertShownAt in 1 until afterDelete.text.length) {
            candidates += map.sourceStart(insertShownAt)
        }
    } else {
        candidates += primary
        if (insertShownAt in 1 until afterDelete.text.length) {
            candidates += map.sourceStart(insertShownAt)
        }
        candidates.addAll(outerPlaces)
    }

    val expectedInsertedStyles = noteeShownStylesOf(insertedInline)
    val beforeStyles = noteeShownStylesOf(afterDelete)
    val expectedPrefixStyles = beforeStyles.subList(0, insertShownAt)
    val expectedSuffixStyles = beforeStyles.subList(insertShownAt, beforeStyles.size)

    var subsetMatchFallback: Pair<String, Int>? = null
    var textMatchFallback: Pair<String, Int>? = null
    for (place in candidates) {
        val pos = place.coerceIn(0, clearedSource.length)
        val candidateSource = clearedSource.substring(0, pos) + rawInserted + clearedSource.substring(pos)
        if (!keepsKind(candidateSource)) continue
        val parsed = parseNoteeInline(candidateSource, valueOf)
        if (parsed.text != expectedShown) continue
        val styles = noteeShownStylesOf(parsed)
        val insertedSlice = styles.subList(insertShownAt, expectedCaret)
        val exactInsertedStyles = insertedSlice == expectedInsertedStyles
        val keepsInsertedStyles = exactInsertedStyles ||
            insertedSlice.indices.all { i -> expectedInsertedStyles[i].all { it in insertedSlice[i] } }
        val keepsAroundStyles = styles.subList(0, insertShownAt) == expectedPrefixStyles &&
            styles.subList(expectedCaret, styles.size) == expectedSuffixStyles
        if (exactInsertedStyles && keepsAroundStyles) {
            return NoteeSourceEdit(0, inlineSource.length, candidateSource) to expectedCaret
        }
        if (subsetMatchFallback == null && keepsInsertedStyles && keepsAroundStyles) {
            subsetMatchFallback = candidateSource to expectedCaret
        }
        if (textMatchFallback == null && keepsInsertedStyles) {
            textMatchFallback = candidateSource to expectedCaret
        }
    }
    return (subsetMatchFallback ?: textMatchFallback)?.let { (src, caret) -> NoteeSourceEdit(0, inlineSource.length, src) to caret }
}

// Writes raw inline Notee source into a pane block at [shownFrom, shownTo), validating that the
// surrounding note and block kind stay intact (reusing NoteePaneFormat's checks).
// Returns the updated block text, its new inline text, and the caret offset in shown text, or null.
fun noteePaneRawPasteEditOf(
    note: String,
    start: Int,
    block: String,
    kind: NoteePaneText?,
    shownFrom: Int,
    shownTo: Int,
    rawInserted: String,
    valueOf: ((String) -> NoteeShownValue)? = null,
    blocksOf: (String) -> List<NoteeBlock> = ::parseNoteeBlocks,
): NoteePaneFormatted? {
    if (kind?.isPlain == true || rawInserted.isEmpty()) return null
    val lineEnd = noteeLineEndOf(note)
    val normalizedRaw = rawInserted.replace("\r\n", "\n").replace("\r", "\n").replace("\n", lineEnd)
    val lines = if (kind == null) NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "") else kind.linesOf(block) ?: return null
    val text = lines.textOf(block)
    val beforeBlocks = blocksOf(note)
    val oldEnd = start + block.length
    val (edit, caret) = noteeRawInlinePasteEdit(
        inlineSource = text,
        from = shownFrom,
        to = shownTo,
        rawInserted = normalizedRaw,
        valueOf = valueOf,
        keepsKind = { candidate ->
            val blockEdit = lines.blockEditOf(block, NoteeSourceEdit(0, text.length, candidate))
            if (blockEdit == null) false
            else {
                val updatedBlock = block.replaceRange(blockEdit.start, blockEdit.end, blockEdit.text)
                val updatedNote = note.substring(0, start) + updatedBlock + note.substring(oldEnd)
                val afterBlocks = blocksOf(updatedNote)
                val newEnd = start + updatedBlock.length
                if (kind == null) {
                    noteeKeepsItsBlocks(beforeBlocks, afterBlocks, start, oldEnd, newEnd)
                } else {
                    kind.linesOf(updatedBlock)?.textOf(updatedBlock) == candidate &&
                        noteeKeepsTheBlocksAround(beforeBlocks, afterBlocks, start, oldEnd, newEnd) &&
                        kind.keepsKind(noteeBlockAt(beforeBlocks, start), noteeBlockAt(afterBlocks, start))
                }
            }
        },
    ) ?: return null
    val formatted = text.replaceRange(edit.start, edit.end, edit.text)
    val blockEdit = lines.blockEditOf(block, noteeChangeOf(text, formatted)) ?: return null
    val newBlock = block.replaceRange(blockEdit.start, blockEdit.end, blockEdit.text)
    return NoteePaneFormatted(newBlock, formatted, caret)
}

// Renders inline spans [from, to) to clean, properly nested HTML with inline CSS.
// Handles overlapping spans via a canonical tag stack so output is always valid HTML.
fun noteeInlineHtml(
    inline: NoteeInline,
    from: Int = 0,
    to: Int = inline.text.length,
    palette: NoteeHtmlPalette = NoteeHtmlPalette.Light,
    convertNewlines: Boolean = true,
): String {
    val start = from.coerceIn(0, inline.text.length)
    val end = to.coerceIn(start, inline.text.length)
    if (start >= end) return ""

    val activeSpans = inline.spans.filter { span ->
        span.end > start && span.start < end && span !is NoteeSpan.UnknownDirective && (span !is NoteeSpan.Value || span.isChip)
    }
    if (activeSpans.isEmpty()) {
        return escapeHtmlWithBreaks(inline.text.substring(start, end), convertNewlines)
    }

    val points = ArrayList<Int>(activeSpans.size * 2 + 2)
    points += start
    points += end
    for (span in activeSpans) {
        if (span.start in (start + 1) until end) points += span.start
        if (span.end in (start + 1) until end) points += span.end
    }
    points.sort()
    val unique = ArrayList<Int>(points.size)
    for (p in points) {
        if (unique.isEmpty() || unique.last() != p) unique += p
    }

    val sb = StringBuilder(inline.text.length + activeSpans.size * 24)
    val openTags = ArrayList<HtmlSpanTag>()

    for (i in 0 until unique.lastIndex) {
        val segStart = unique[i]
        val segEnd = unique[i + 1]
        if (segStart >= segEnd) continue

        val desired = activeTagsAt(activeSpans, segStart, palette)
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
        sb.append(escapeHtmlWithBreaks(inline.text.substring(segStart, segEnd), convertNewlines))
    }
    for (j in openTags.lastIndex downTo 0) {
        sb.append(openTags[j].close)
    }
    return sb.toString()
}

private data class HtmlSpanTag(val order: Int, val open: String, val close: String)

private fun activeTagsAt(spans: List<NoteeSpan>, pos: Int, palette: NoteeHtmlPalette): List<HtmlSpanTag> {
    val tags = ArrayList<HtmlSpanTag>(4)
    val seen = HashSet<Int>(4)
    for (span in spans) {
        if (pos < span.start || pos >= span.end) continue
        val tag = when (span) {
            is NoteeSpan.Link -> {
                val safeUrl = span.url.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
                    ?: continue
                HtmlSpanTag(0, "<a href=\"${escapeHtml(safeUrl)}\" style=\"color: ${palette.link}; text-decoration: underline;\">", "</a>")
            }
            is NoteeSpan.Highlight ->
                HtmlSpanTag(1, "<mark style=\"background-color: ${palette.highlight}; color: inherit;\">", "</mark>")
            is NoteeSpan.Code ->
                HtmlSpanTag(2, "<code style=\"font-family: $MONO_FONT_STACK; font-size: 0.92em; background-color: ${palette.codeBg}; padding: 1px 4px; border-radius: 3px;\">", "</code>")
            is NoteeSpan.Colored ->
                HtmlSpanTag(3, "<span style=\"color: ${palette.colorHex(span.color)};\">", "</span>")
            is NoteeSpan.Bold ->
                HtmlSpanTag(4, "<strong>", "</strong>")
            is NoteeSpan.Italic ->
                HtmlSpanTag(5, "<em>", "</em>")
            is NoteeSpan.Underline ->
                HtmlSpanTag(6, "<u>", "</u>")
            is NoteeSpan.Strike ->
                HtmlSpanTag(7, "<s>", "</s>")
            is NoteeSpan.Value -> if (span.isChip) {
                HtmlSpanTag(8, "<span style=\"color: ${palette.chipText}; background-color: ${palette.chipBg}; padding: 0 3px; border-radius: 3px;\">", "</span>")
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

private fun renderHtmlBlocks(
    note: String,
    blocks: List<NoteeBlock>,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
    palette: NoteeHtmlPalette,
): String {
    val sb = StringBuilder()
    for (block in blocks) {
        if (block.end <= minSource && block !is NoteeBlock.Blank) continue
        if (block.start >= maxSource) break
        if (block is NoteeBlock.Blank) continue
        val rendered = renderHtmlBlock(note, block, minSource, maxSource, valueOf, palette)
        if (!rendered.isNullOrEmpty()) sb.append(rendered)
    }
    return sb.toString()
}

private fun renderHtmlBlock(
    note: String,
    block: NoteeBlock,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
    palette: NoteeHtmlPalette,
): String? {
    val raw = note.substring(block.start, block.end)
    return when (block) {
        is NoteeBlock.Paragraph -> {
            val range = noteeShownRangeInBlock(block.start, raw, null, minSource, maxSource, valueOf) ?: return null
            val inline = parseNoteeInline(raw, valueOf)
            val html = noteeInlineHtml(inline, range.min, range.max, palette)
            if (html.isEmpty()) null else "<p style=\"margin: 0 0 0.6em 0;\">$html</p>"
        }
        is NoteeBlock.Title -> {
            val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Title, minSource, maxSource, valueOf) ?: return null
            val text = NoteePaneText.Title.linesOf(raw)?.textOf(raw) ?: return null
            val inline = parseNoteeInline(text, valueOf)
            val html = noteeInlineHtml(inline, range.min, range.max, palette)
            if (html.isEmpty()) null else headingHtml(block.level, html)
        }
        is NoteeBlock.Quote -> {
            val callout = readNoteeCallout(block.text)
            if (callout != null) {
                val accent = palette.calloutColorHex(callout.type)
                val titleRaw = NoteePaneText.CalloutTitle.linesOf(raw)?.textOf(raw)
                val titleRange = noteeShownRangeInBlock(block.start, raw, NoteePaneText.CalloutTitle, minSource, maxSource, valueOf)
                val bodyRaw = NoteePaneText.CalloutBody.linesOf(raw)?.textOf(raw)
                val bodyRange = noteeShownRangeInBlock(block.start, raw, NoteePaneText.CalloutBody, minSource, maxSource, valueOf)
                val parts = ArrayList<String>(2)
                if (titleRaw != null && titleRange != null && !titleRange.collapsed) {
                    val html = noteeInlineHtml(parseNoteeInline(titleRaw, valueOf), titleRange.min, titleRange.max, palette)
                    if (html.isNotEmpty()) parts += "<p style=\"margin: 0 0 0.25em 0; font-weight: bold; color: $accent;\">$html</p>"
                }
                if (bodyRaw != null && bodyRange != null && !bodyRange.collapsed) {
                    val html = noteeInlineHtml(parseNoteeInline(bodyRaw, valueOf), bodyRange.min, bodyRange.max, palette)
                    if (html.isNotEmpty()) parts += "<p style=\"margin: 0;\">$html</p>"
                }
                parts.takeIf { it.isNotEmpty() }?.let {
                    "<blockquote style=\"margin: 0.5em 0; padding: 0.5em 0.9em; border-left: 4px solid $accent; background-color: ${palette.blockBg}; border-radius: 4px;\">${it.joinToString("")}</blockquote>"
                }
            } else {
                val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Quote, minSource, maxSource, valueOf) ?: return null
                val text = NoteePaneText.Quote.linesOf(raw)?.textOf(raw) ?: return null
                val html = noteeInlineHtml(parseNoteeInline(text, valueOf), range.min, range.max, palette)
                if (html.isEmpty()) null else blockquoteHtml(html, palette)
            }
        }
        is NoteeBlock.ItemList -> {
            val selectedItems = ArrayList<Pair<NoteeListItem, String>>()
            block.items.forEachIndexed { index, item ->
                val kind = NoteePaneText.ListItem(index)
                val range = noteeShownRangeInBlock(block.start, raw, kind, minSource, maxSource, valueOf) ?: return@forEachIndexed
                val text = kind.linesOf(raw)?.textOf(raw) ?: return@forEachIndexed
                val html = noteeInlineHtml(parseNoteeInline(text, valueOf), range.min, range.max, palette)
                if (html.isNotEmpty() || item.box != null) {
                    val includeCheck = item.box != null && range.min == 0
                    val content = if (includeCheck) {
                        val glyph = if (item.isChecked) "&#9745; " else "&#9744; "
                        glyph + html
                    } else {
                        html
                    }
                    selectedItems += item to content
                }
            }
            if (selectedItems.isEmpty()) null else renderListItemsHtml(selectedItems)
        }
        is NoteeBlock.Code -> {
            if (block.language.startsWith("graph") || block.language == "api") {
                block.title.takeIf { it.isNotBlank() }?.let { "<p style=\"margin: 0.4em 0;\"><strong>${escapeHtml(it)}</strong></p>" }
            } else {
                val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Code, minSource, maxSource, valueOf)
                val codeText = NoteePaneText.Code.linesOf(raw)?.textOf(raw) ?: block.code
                val slice = if (range != null) codeText.substring(range.min.coerceIn(0, codeText.length), range.max.coerceIn(0, codeText.length)) else codeText
                if (slice.isEmpty()) null else noteeCodeBlockHtmlFragment(slice, palette)
            }
        }
        is NoteeBlock.Table -> {
            val caption = block.caption?.text?.let { parseNoteeInline(it, valueOf) }
            val headers = block.columns.map { parseNoteeInline(it.header.text, valueOf) }
            val headerBgs = block.columns.map { it.header.background }
            val alignments = block.columns.map { it.alignment }
            val footerIndices = HashSet<Int>()
            val rows = ArrayList<List<NoteeInline>>(block.rows.size)
            val bgs = ArrayList<List<NoteeColor?>>(block.rows.size)
            val checks = ArrayList<List<Boolean?>>(block.rows.size)
            block.rows.forEachIndexed { rIdx, row ->
                if (row.isFooter) footerIndices += rIdx
                rows += row.cells.map { cell -> parseNoteeInline(cell.text, valueOf) }
                bgs += row.cells.map { cell -> cell.background }
                checks += row.cells.map { cell -> noteeTableCellCheckboxOf(cell.text) }
            }
            val columnWidthsDp = block.columns.map { it.widthDp }
            val rowHeightsDp = block.rows.map { it.heightDp }
            noteeTableHtmlFragment(
                rows = rows,
                backgrounds = bgs,
                alignments = alignments,
                headerRow = headers,
                headerBackgrounds = headerBgs,
                footerRowIndices = footerIndices,
                caption = caption,
                checkboxes = checks,
                palette = palette,
                columnWidthsDp = columnWidthsDp,
                headerHeightDp = block.headerHeightDp,
                rowHeightsDp = rowHeightsDp,
            )
        }
        is NoteeBlock.Container -> {
            val headerRange = noteeShownRangeInBlock(
                block.start,
                raw.lineSequence().firstOrNull().orEmpty(),
                NoteePaneText.DetailsLabel,
                minSource,
                maxSource,
                valueOf,
            )
            val headerHtml = if (headerRange != null && !headerRange.collapsed && block.label != null) {
                val html = noteeInlineHtml(parseNoteeInline(block.label, valueOf), headerRange.min, headerRange.max, palette)
                if (html.isNotEmpty()) "<p style=\"margin: 0.4em 0 0.25em 0;\"><strong>$html</strong></p>" else null
            } else {
                null
            }
            val innerHtml = renderHtmlBlocks(note, block.blocks, minSource, maxSource, valueOf, palette)
            val combined = (headerHtml.orEmpty() + innerHtml)
            combined.takeIf { it.isNotEmpty() }
        }
        is NoteeBlock.Divider -> "<hr style=\"border: none; border-top: 1px solid ${palette.border}; margin: 0.8em 0;\">"
        is NoteeBlock.Directive -> {
            val label = block.label?.let { parseNoteeInline(it, valueOf) }
            if (label != null && label.text.isNotEmpty()) {
                "<p style=\"margin: 0 0 0.4em 0;\">${noteeInlineHtml(label, palette = palette)}</p>"
            } else {
                null
            }
        }
        else -> {
            val sub = raw.substring(
                (minSource - block.start).coerceIn(0, raw.length),
                (maxSource - block.start).coerceIn(0, raw.length),
            )
            sub.takeIf { it.isNotEmpty() }?.let { "<p style=\"margin: 0 0 0.6em 0;\">${escapeHtmlWithBreaks(it, true)}</p>" }
        }
    }
}

private fun headingHtml(level: Int, inlineHtml: String): String {
    val clamped = level.coerceIn(1, 6)
    return "<h$clamped style=\"margin: 0.6em 0 0.3em 0; font-weight: bold;\">$inlineHtml</h$clamped>"
}

private fun blockquoteHtml(inlineHtml: String, palette: NoteeHtmlPalette): String =
    "<blockquote style=\"margin: 0.4em 0; padding: 0.3em 0.8em; border-left: 3px solid ${palette.border}; color: ${palette.quoteText};\">$inlineHtml</blockquote>"

private fun renderListItemsHtml(items: List<Pair<NoteeListItem, String>>): String {
    val sb = StringBuilder()
    val stack = ArrayList<Pair<Int, String>>() // (level, tagName)
    for ((item, content) in items) {
        val tag = if (item.number != null) "ol" else "ul"
        val level = item.level.coerceAtLeast(0)
        while (stack.isNotEmpty() && stack.last().first > level) {
            sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
        }
        if (stack.isNotEmpty() && stack.last().first == level) {
            if (stack.last().second != tag) {
                sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
                val openTag = listOpenTag(tag, item)
                sb.append(openTag)
                stack += level to tag
            } else {
                sb.append("</li>")
            }
        } else {
            val openTag = listOpenTag(tag, item)
            sb.append(openTag)
            stack += level to tag
        }
        sb.append("<li style=\"margin: 0.15em 0;\">").append(content)
    }
    while (stack.isNotEmpty()) {
        sb.append("</li></").append(stack.removeAt(stack.lastIndex).second).append('>')
    }
    return sb.toString()
}

private fun listOpenTag(tag: String, item: NoteeListItem): String {
    val startAttr = if (tag == "ol") {
        val startNum = item.number?.trimEnd('.', ')')?.toIntOrNull()
        if (startNum != null && startNum != 1) " start=\"$startNum\"" else ""
    } else {
        ""
    }
    val listStyle = if (tag == "ul" && item.box != null) " list-style-type: none; padding-left: 1.2em;" else ""
    return "<$tag$startAttr style=\"margin: 0.35em 0;$listStyle\">"
}

private fun NoteeTableAlignment?.toCssAlign(): String? = when (this) {
    NoteeTableAlignment.Left -> "left"
    NoteeTableAlignment.Center -> "center"
    NoteeTableAlignment.Right -> "right"
    NoteeTableAlignment.None, null -> null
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
