package com.melanoxy.noteelus.core.notee

import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.core.notee.format.TextAndSelection

private val DEFAULT_FOLD_WORDS = NoteeFoldWords("image", "video", "sound", "file")

// Maps a note source selection [minSource, maxSource) to the shown TextRange of a pane text block.
// Returns null when [minSource, maxSource) does not cover any part of this text block.
// For an empty-line paragraph (block is empty) strictly inside [minSource, maxSource), returns TextRange.Zero.
fun noteeShownRangeInBlock(
    blockStart: Int,
    block: String,
    kind: NoteePaneText?,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): TextRange? {
    if (minSource >= maxSource) return null
    if (kind == null && block.isEmpty()) {
        return if (blockStart in minSource until maxSource) TextRange.Zero else null
    }
    val lines = if (kind == null) {
        NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "")
    } else {
        kind.linesOf(block) ?: return null
    }
    if (lines.ranges.isEmpty()) return null
    val partFirst = blockStart + lines.ranges.first().start
    val partLast = blockStart + lines.ranges.last().end
    if (maxSource <= blockStart || minSource >= blockStart + block.length) return null
    if (maxSource <= partFirst && minSource < partFirst) return null
    if (minSource >= partLast) return null

    val text = lines.textOf(block)
    if (text.isEmpty()) return null

    if (kind?.isPlain == true) {
        if (minSource <= partFirst && maxSource >= partLast) return TextRange(0, text.length)
        var first = -1
        var last = -1
        for (i in text.indices) {
            val charStart = blockStart + lines.blockOffsetOf(block, i)
            val charEnd = charStart + 1
            if (charEnd > minSource && charStart < maxSource) {
                if (first < 0) first = i
                last = i + 1
            }
        }
        return if (first < 0) null else TextRange(first, last)
    }

    val (inline, map) = parseNoteeInlineWithMap(text, valueOf)
    val size = minOf(inline.text.length, map.size)
    if (size == 0) return null
    if (minSource <= partFirst && maxSource >= partLast) return TextRange(0, size)

    var first = -1
    var last = -1
    for (i in 0 until size) {
        val sStart = blockStart + lines.blockOffsetOf(block, map.sourceStart(i))
        val sEnd = blockStart + lines.blockOffsetOf(block, map.sourceEnd(i))
        if (sEnd > minSource && sStart < maxSource) {
            if (first < 0) first = i
            last = i + 1
        }
    }
    return if (first < 0) null else TextRange(first, last)
}

// Maps a note source offset inside (or at the edge of) a pane text block to its shown caret offset.
fun noteeShownCaretInBlock(
    blockStart: Int,
    block: String,
    kind: NoteePaneText?,
    sourceOffset: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): Int? {
    if (kind == null && block.isEmpty()) {
        return if (sourceOffset == blockStart) 0 else null
    }
    val lines = if (kind == null) {
        NoteeTextLines(listOf(NoteeTextRange(0, block.length)), newLinePrefix = "")
    } else {
        kind.linesOf(block) ?: return null
    }
    if (lines.ranges.isEmpty()) return null
    val text = lines.textOf(block)
    if (kind?.isPlain == true) {
        if (text.isEmpty()) return 0
        for (i in 0..text.length) {
            val at = blockStart + lines.blockOffsetOf(block, i)
            if (at >= sourceOffset) return i
        }
        return text.length
    }
    val (inline, map) = parseNoteeInlineWithMap(text, valueOf)
    val size = minOf(inline.text.length, map.size)
    if (size == 0) return 0
    for (i in 0 until size) {
        val sEnd = blockStart + lines.blockOffsetOf(block, map.sourceEnd(i))
        if (sourceOffset < sEnd) {
            val sStart = blockStart + lines.blockOffsetOf(block, map.sourceStart(i))
            return if (map.isAtomic(i) && sourceOffset > sStart) {
                var endIdx = i + 1
                while (endIdx < size && map.isAtomic(endIdx) && map.sourceStart(endIdx) == map.sourceStart(i)) endIdx++
                endIdx
            } else {
                i
            }
        }
    }
    return size
}

private fun lineStartAt(text: String, offset: Int): Int {
    var i = offset.coerceIn(0, text.length)
    while (i > 0 && text[i - 1] != '\n' && text[i - 1] != '\r') i--
    return i
}

/**
 * Maps a note source offset to the shown caret offset within this specific sub-block, returning
 * null when [sourceOffset] falls outside this text sub-block (so sibling list items or callout
 * title vs body never double-draw a remote cursor).
 */
fun noteeShownCaretIfInBlock(
    blockStart: Int,
    block: String,
    kind: NoteePaneText?,
    sourceOffset: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): Int? {
    if (kind == null && block.isEmpty()) {
        return if (sourceOffset == blockStart) 0 else null
    }
    if (kind == null) {
        val blockEnd = blockStart + block.length
        if (sourceOffset !in blockStart..blockEnd) return null
        return noteeShownCaretInBlock(blockStart, block, null, sourceOffset, valueOf)
    }
    val lines = kind.linesOf(block) ?: return null
    if (lines.ranges.isEmpty()) return null
    val partLast = blockStart + lines.ranges.last().end
    val blockEnd = blockStart + block.length
    val (minAllowed, maxAllowed) = when (kind) {
        NoteePaneText.Title, NoteePaneText.Quote, NoteePaneText.Code, NoteePaneText.DetailsLabel ->
            blockStart to blockEnd
        NoteePaneText.CalloutTitle ->
            blockStart to partLast
        NoteePaneText.CalloutBody -> {
            val lineStart = blockStart + lineStartAt(block, lines.ranges.first().start)
            val titleLines = NoteePaneText.CalloutTitle.linesOf(block)
            val afterTitle = titleLines?.ranges?.lastOrNull()?.end?.let { blockStart + it + 1 } ?: blockStart
            maxOf(lineStart, afterTitle) to blockEnd
        }
        is NoteePaneText.ListItem -> {
            val lineStart = blockStart + lineStartAt(block, lines.ranges.first().start)
            val nextLines = NoteePaneText.ListItem(kind.index + 1).linesOf(block)
            val nextStart = nextLines?.ranges?.firstOrNull()?.start?.let { blockStart + lineStartAt(block, it) }
            val upper = if (nextStart != null) minOf(partLast, nextStart - 1) else partLast
            lineStart to upper
        }
        is NoteePaneText.ParagraphSegment -> {
            val firstStart = blockStart + lines.ranges.first().start
            firstStart to partLast
        }
    }
    if (sourceOffset < minAllowed || sourceOffset > maxAllowed) return null
    return noteeShownCaretInBlock(blockStart, block, kind, sourceOffset, valueOf)
}

// Clean human-readable text copied to the system clipboard for [minSource, maxSource) of note.
fun noteePaneSelectionCopiedText(
    note: String,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): String {
    val from = minSource.coerceIn(0, note.length)
    val to = maxSource.coerceIn(from, note.length)
    if (from >= to) return ""
    val blocks = parseNoteeBlocks(note)
    return renderCopiedBlocks(note, blocks, from, to, valueOf)
}

// Lossless Notee raw slices for a pane selection [minSource, maxSource).
// For a single text block, delegates to noteePaneTextRawSlices (providing inlineRaw & blockRaw).
// For multi-block selections, expands boundary offsets that sit at the start/end of a block's
// visible text so block prefixes ("# ", "> ", "- ", "- [ ] ") are never stripped when copying.
fun noteePaneSelectionRawSlices(
    note: String,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)? = null,
): NoteeRawSlices? {
    val from = minSource.coerceIn(0, note.length)
    val to = maxSource.coerceIn(from, note.length)
    if (from >= to) return null
    val blocks = parseNoteeBlocks(note)
    val startBlock = blocks.firstOrNull { it !is NoteeBlock.Blank && it.end > from && it.start < to }
    val endBlock = blocks.lastOrNull { it !is NoteeBlock.Blank && it.start < to && it.end > from }

    if (startBlock != null && startBlock === endBlock) {
        val raw = note.substring(startBlock.start, startBlock.end)
        val single: NoteeRawSlices? = when (startBlock) {
            is NoteeBlock.Title -> {
                val range = noteeShownRangeInBlock(startBlock.start, raw, NoteePaneText.Title, from, to, valueOf)
                range?.let { noteePaneTextRawSlices(raw, NoteePaneText.Title, it.min, it.max, valueOf) }
            }
            is NoteeBlock.Paragraph -> if (!hasAttachmentEmbedLine(raw)) {
                val range = noteeShownRangeInBlock(startBlock.start, raw, null, from, to, valueOf)
                range?.let { noteePaneTextRawSlices(raw, null, it.min, it.max, valueOf) }
            } else {
                singleSegmentKindOf(startBlock.start, raw, from, to)?.let { segKind ->
                    val range = noteeShownRangeInBlock(startBlock.start, raw, segKind, from, to, valueOf)
                    range?.let { noteePaneTextRawSlices(raw, segKind, it.min, it.max, valueOf) }
                }
            }
            is NoteeBlock.Quote -> if (readNoteeCallout(startBlock.text) == null) {
                val range = noteeShownRangeInBlock(startBlock.start, raw, NoteePaneText.Quote, from, to, valueOf)
                range?.let { noteePaneTextRawSlices(raw, NoteePaneText.Quote, it.min, it.max, valueOf) }
            } else {
                singleCalloutPartOf(startBlock.start, raw, from, to)?.let { calloutKind ->
                    val range = noteeShownRangeInBlock(startBlock.start, raw, calloutKind, from, to, valueOf)
                    range?.let { noteePaneTextRawSlices(raw, calloutKind, it.min, it.max, valueOf) }
                }
            }
            is NoteeBlock.ItemList -> {
                val touched = startBlock.items.indices.filter { idx ->
                    val range = noteeShownRangeInBlock(startBlock.start, raw, NoteePaneText.ListItem(idx), from, to, valueOf)
                    range != null && !range.collapsed
                }
                if (touched.size == 1) {
                    val idx = touched.single()
                    val kind = NoteePaneText.ListItem(idx)
                    val range = noteeShownRangeInBlock(startBlock.start, raw, kind, from, to, valueOf)
                    range?.let { noteePaneTextRawSlices(raw, kind, it.min, it.max, valueOf) }
                } else null
            }
            is NoteeBlock.Code -> if (!startBlock.language.startsWith("graph") && startBlock.language != "api") {
                val range = noteeShownRangeInBlock(startBlock.start, raw, NoteePaneText.Code, from, to, valueOf)
                range?.let { noteePaneTextRawSlices(raw, NoteePaneText.Code, it.min, it.max, valueOf) }
            } else null
            else -> null
        }
        if (single != null) return single
    }

    val effectiveMin = if (startBlock != null && from > startBlock.start &&
        startsAtOrBeforeVisibleStart(startBlock, note.substring(startBlock.start, startBlock.end), from, valueOf)
    ) {
        startBlock.start
    } else from

    val effectiveMax = if (endBlock != null && to < endBlock.end &&
        endsAtOrAfterVisibleEnd(endBlock, note.substring(endBlock.start, endBlock.end), to, valueOf)
    ) {
        endBlock.end
    } else to

    val hasPartialStart = startBlock != null && endBlock != null && startBlock !== endBlock && effectiveMin > startBlock.start
    val hasPartialEnd = startBlock != null && endBlock != null && startBlock !== endBlock && effectiveMax < endBlock.end

    if (hasPartialStart || hasPartialEnd) {
        val startTailSlice = if (hasPartialStart) {
            slicePartialBlockTail(startBlock!!, note.substring(startBlock.start, startBlock.end), effectiveMin, valueOf)
        } else null
        val endHeadSlice = if (hasPartialEnd) {
            slicePartialBlockHead(endBlock!!, note.substring(endBlock.start, endBlock.end), effectiveMax, valueOf)
        } else null
        val midStart = if (startTailSlice != null) startBlock!!.end else effectiveMin
        val midEnd = if (endHeadSlice != null) endBlock!!.start else effectiveMax
        if (midStart <= midEnd) {
            val assembled = buildString {
                if (startTailSlice != null) append(startTailSlice)
                append(note.substring(midStart, midEnd))
                if (endHeadSlice != null) append(endHeadSlice)
            }
            if (assembled.isNotEmpty()) {
                return NoteeRawSlices(inlineRaw = null, blockRaw = assembled)
            }
        }
    }

    val fallback = note.substring(effectiveMin, effectiveMax)
    return if (fallback.isEmpty()) null else NoteeRawSlices(inlineRaw = null, blockRaw = fallback)
}

private fun startsAtOrBeforeVisibleStart(
    block: NoteeBlock,
    raw: String,
    offset: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): Boolean = when (block) {
    is NoteeBlock.Title ->
        noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, offset, valueOf)?.let { it <= 0 } == true
    is NoteeBlock.Quote ->
        readNoteeCallout(block.text) == null &&
            noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, offset, valueOf)?.let { it <= 0 } == true
    is NoteeBlock.ItemList ->
        block.items.isNotEmpty() && offset <= block.items[0].end &&
            noteeShownCaretInBlock(block.start, raw, NoteePaneText.ListItem(0), offset, valueOf)?.let { it <= 0 } == true
    is NoteeBlock.Paragraph ->
        !hasAttachmentEmbedLine(raw) &&
            noteeShownCaretInBlock(block.start, raw, null, offset, valueOf)?.let { it <= 0 } == true
    else -> false
}

private fun endsAtOrAfterVisibleEnd(
    block: NoteeBlock,
    raw: String,
    offset: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): Boolean = when (block) {
    is NoteeBlock.Title -> {
        val shownLen = NoteePaneText.Title.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length }
            ?: return false
        noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, offset, valueOf)?.let { it >= shownLen } == true
    }
    is NoteeBlock.Quote -> {
        if (readNoteeCallout(block.text) != null) return false
        val shownLen = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length }
            ?: return false
        noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, offset, valueOf)?.let { it >= shownLen } == true
    }
    is NoteeBlock.ItemList -> {
        if (block.items.isEmpty()) return false
        val lastIdx = block.items.lastIndex
        val kind = NoteePaneText.ListItem(lastIdx)
        val shownLen = kind.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length }
            ?: return false
        offset >= block.items[lastIdx].start &&
            noteeShownCaretInBlock(block.start, raw, kind, offset, valueOf)?.let { it >= shownLen } == true
    }
    is NoteeBlock.Paragraph -> {
        if (hasAttachmentEmbedLine(raw)) return false
        val shownLen = parseNoteeInline(raw, valueOf).text.length
        noteeShownCaretInBlock(block.start, raw, null, offset, valueOf)?.let { it >= shownLen } == true
    }
    else -> false
}

private fun slicePartialBlockTail(
    block: NoteeBlock,
    raw: String,
    minSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String? = when (block) {
    is NoteeBlock.Paragraph -> if (hasAttachmentEmbedLine(raw)) null else {
        val shown = parseNoteeInline(raw, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, null, minSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(raw, caret, shown.length, valueOf) else null
    }
    is NoteeBlock.Title -> {
        val text = NoteePaneText.Title.linesOf(raw)?.textOf(raw) ?: return null
        val shown = parseNoteeInline(text, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, minSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(text, caret, shown.length, valueOf) else null
    }
    is NoteeBlock.Quote -> if (readNoteeCallout(block.text) != null) null else {
        val text = NoteePaneText.Quote.linesOf(raw)?.textOf(raw) ?: return null
        val shown = parseNoteeInline(text, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, minSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(text, caret, shown.length, valueOf) else null
    }
    else -> null
}

private fun slicePartialBlockHead(
    block: NoteeBlock,
    raw: String,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String? = when (block) {
    is NoteeBlock.Paragraph -> if (hasAttachmentEmbedLine(raw)) null else {
        val shown = parseNoteeInline(raw, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, null, maxSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(raw, 0, caret, valueOf) else null
    }
    is NoteeBlock.Title -> {
        val text = NoteePaneText.Title.linesOf(raw)?.textOf(raw) ?: return null
        val shown = parseNoteeInline(text, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, maxSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(text, 0, caret, valueOf) else null
    }
    is NoteeBlock.Quote -> if (readNoteeCallout(block.text) != null) null else {
        val text = NoteePaneText.Quote.linesOf(raw)?.textOf(raw) ?: return null
        val shown = parseNoteeInline(text, valueOf).text
        val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, maxSource, valueOf) ?: return null
        if (caret in 1 until shown.length) noteeInlineRawSlice(text, 0, caret, valueOf) else null
    }
    else -> null
}

private fun renderCopiedBlocks(
    note: String,
    blocks: List<NoteeBlock>,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String {
    val parts = ArrayList<Pair<Boolean, String>>() // first = isBlank
    for (block in blocks) {
        if (block.end <= minSource && block !is NoteeBlock.Blank) continue
        if (block.start >= maxSource) break
        if (block is NoteeBlock.Blank) {
            val emptyLines = noteeLineStartsIn(note, block).count { it in minSource until maxSource }
            if (emptyLines >= 1) parts += true to "\n".repeat(emptyLines)
            continue
        }
        val rendered = renderCopiedBlock(note, block, minSource, maxSource, valueOf)
        if (rendered != null) parts += false to rendered
    }
    if (parts.isEmpty()) return ""
    return buildString {
        var idx = 0
        while (idx < parts.size) {
            val (isBlank, text) = parts[idx]
            if (isBlank) {
                idx++
                continue
            }
            if (isNotEmpty()) {
                val prevBlank = parts.getOrNull(idx - 1)?.takeIf { it.first }?.second
                append(if (prevBlank != null) "\n$prevBlank" else "\n")
            }
            append(text)
            idx++
        }
    }
}

private fun renderCopiedBlock(
    note: String,
    block: NoteeBlock,
    minSource: Int,
    maxSource: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String? {
    val raw = note.substring(block.start, block.end)
    return when (block) {
        is NoteeBlock.Paragraph -> {
            val range = noteeShownRangeInBlock(block.start, raw, null, minSource, maxSource, valueOf) ?: return null
            val shown = parseNoteeInline(raw, valueOf).text
            shown.substring(range.min.coerceIn(0, shown.length), range.max.coerceIn(0, shown.length))
        }
        is NoteeBlock.Title -> {
            val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Title, minSource, maxSource, valueOf) ?: return null
            val shown = NoteePaneText.Title.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return null
            shown.substring(range.min.coerceIn(0, shown.length), range.max.coerceIn(0, shown.length))
        }
        is NoteeBlock.Quote -> {
            val callout = readNoteeCallout(block.text)
            if (callout != null) {
                val titleText = NoteePaneText.CalloutTitle.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text }
                val titleRange = noteeShownRangeInBlock(block.start, raw, NoteePaneText.CalloutTitle, minSource, maxSource, valueOf)
                val bodyText = NoteePaneText.CalloutBody.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text }
                val bodyRange = noteeShownRangeInBlock(block.start, raw, NoteePaneText.CalloutBody, minSource, maxSource, valueOf)
                val out = ArrayList<String>(2)
                if (titleText != null && titleRange != null && !titleRange.collapsed) {
                    out += titleText.substring(titleRange.min.coerceIn(0, titleText.length), titleRange.max.coerceIn(0, titleText.length))
                }
                if (bodyText != null && bodyRange != null && !bodyRange.collapsed) {
                    out += bodyText.substring(bodyRange.min.coerceIn(0, bodyText.length), bodyRange.max.coerceIn(0, bodyText.length))
                }
                out.takeIf { it.isNotEmpty() }?.joinToString("\n")
            } else {
                val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Quote, minSource, maxSource, valueOf) ?: return null
                val shown = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return null
                shown.substring(range.min.coerceIn(0, shown.length), range.max.coerceIn(0, shown.length))
            }
        }
        is NoteeBlock.ItemList -> {
            val lines = ArrayList<String>()
            block.items.forEachIndexed { index, item ->
                val kind = NoteePaneText.ListItem(index)
                val range = noteeShownRangeInBlock(block.start, raw, kind, minSource, maxSource, valueOf) ?: return@forEachIndexed
                val shown = kind.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return@forEachIndexed
                val sub = shown.substring(range.min.coerceIn(0, shown.length), range.max.coerceIn(0, shown.length))
                val includePrefix = minSource <= item.start + (item.end - item.text.substringBefore('\n').length - item.start) && range.min == 0
                val prefix = if (!includePrefix) "" else buildString {
                    repeat(item.level) { append("  ") }
                    when {
                        item.box != null -> append(if (item.isChecked) "- [x] " else "- [ ] ")
                        item.number != null -> append("${item.number} ")
                        else -> append("- ")
                    }
                }
                lines += prefix + sub
            }
            lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }
        is NoteeBlock.Code -> {
            if (block.language.startsWith("graph") || block.language == "api") {
                block.title.ifBlank { null }
            } else {
                val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.Code, minSource, maxSource, valueOf)
                val codeText = NoteePaneText.Code.linesOf(raw)?.textOf(raw) ?: block.code
                if (range != null) codeText.substring(range.min.coerceIn(0, codeText.length), range.max.coerceIn(0, codeText.length))
                else codeText
            }
        }
        is NoteeBlock.Table -> {
            val headers = listOf(block.columns.map { parseNoteeInline(it.header.text, valueOf).text })
            val rows = block.rows.map { row ->
                row.cells.map { cell -> parseNoteeInline(cell.text, valueOf).text }
            }
            noteeCopiedCells(headers + rows)
        }
        is NoteeBlock.Container -> {
            val headerRange = noteeShownRangeInBlock(block.start, raw.lineSequence().firstOrNull().orEmpty(), NoteePaneText.DetailsLabel, minSource, maxSource, valueOf)
            val labelShown = block.label?.let { parseNoteeInline(it, valueOf).text }
            val headerSlice = if (headerRange != null && labelShown != null && !headerRange.collapsed) {
                labelShown.substring(headerRange.min.coerceIn(0, labelShown.length), headerRange.max.coerceIn(0, labelShown.length))
            } else null
            val inner = renderCopiedBlocks(note, block.blocks, minSource, maxSource, valueOf).takeIf { it.isNotEmpty() }
            listOfNotNull(headerSlice, inner).takeIf { it.isNotEmpty() }?.joinToString("\n")
        }
        is NoteeBlock.Divider -> "---"
        is NoteeBlock.Directive -> block.label?.let { parseNoteeInline(it, valueOf).text } ?: raw
        else -> raw.substring(
            (minSource - block.start).coerceIn(0, raw.length),
            (maxSource - block.start).coerceIn(0, raw.length),
        ).takeIf { it.isNotEmpty() }
    }
}

// Replaces [minSource, maxSource) in note with replacement (either plain typed/pasted text, or raw Notee
// source when isRawNotee is true). Returns the new note text and the new caret offset in the note, or
// null when the note is read-only (newer Notee version) or the range is empty.
fun noteePaneSelectionReplace(
    note: String,
    minSource: Int,
    maxSource: Int,
    replacement: String,
    isRawNotee: Boolean = false,
    valueOf: ((String) -> NoteeShownValue)? = null,
): Pair<String, Int>? {
    if (isNoteeOfANewerVersion(note)) return null
    val (_, gStart, gEnd) = noteeGuardedEdit(
        oldText = note,
        oldSelection = 0 to 0,
        newText = note,
        newSelection = minSource.coerceIn(0, note.length) to maxSource.coerceIn(0, note.length),
        foldsOf = { text -> noteeFoldsOf(text, { null }, DEFAULT_FOLD_WORDS) },
    )
    val from = minOf(gStart, gEnd)
    val to = maxOf(gStart, gEnd)
    if (from >= to && (note.isNotEmpty() || replacement.isEmpty())) return null

    val lineEnd = noteeLineEndOf(note)
    val normalizedReplacement = replacement.replace("\r\n", "\n").replace("\r", "\n").replace("\n", lineEnd)

    // Whole note selected
    if (from == 0 && to == note.length) {
        if (normalizedReplacement.isEmpty()) return "" to 0
        if (isRawNotee) return normalizedReplacement to normalizedReplacement.length
        val edit = noteeSourceEditOf("", 0, 0, normalizedReplacement, valueOf)
        val written = edit?.text ?: normalizedReplacement
        return written to written.length
    }

    return replaceInScope(note, parseNoteeBlocks(note), 0, note.length, from, to, normalizedReplacement, isRawNotee, lineEnd, valueOf)
}

private fun replaceInScope(
    note: String,
    blocks: List<NoteeBlock>,
    scopeStart: Int,
    scopeEnd: Int,
    from: Int,
    to: Int,
    replacement: String,
    isRawNotee: Boolean,
    lineEnd: String,
    valueOf: ((String) -> NoteeShownValue)?,
): Pair<String, Int>? {
    // If both endpoints lie strictly inside the body of one container, edit inside that container so
    // its opener and closer stay balanced.
    for (block in blocks) {
        if (block is NoteeBlock.Container) {
            val openerEnd = lineEndAfter(note, block.start)
            val closerStart = lineStartBefore(note, block.end)
            if (from >= openerEnd && to <= closerStart && openerEnd <= closerStart) {
                return replaceInScope(note, block.blocks, openerEnd, closerStart, from, to, replacement, isRawNotee, lineEnd, valueOf)
            }
        }
    }

    // Expand across any container fence that would otherwise be cut on one side only, keeping Notee valid.
    var cutStart = from
    var cutEnd = to
    for (block in blocks) {
        if (block is NoteeBlock.Container) {
            if (cutStart in (block.start + 1) until block.end && cutEnd >= block.end) {
                cutStart = block.start
            } else if (cutStart <= block.start && cutEnd in (block.start + 1) until block.end) {
                cutEnd = block.end
            }
        }
    }

    val startBlock = blocks.firstOrNull { it !is NoteeBlock.Blank && cutStart in it.start..it.end }
    val endBlock = blocks.lastOrNull { it !is NoteeBlock.Blank && cutEnd in it.start..it.end }

    // Try clean inline-aware join when startBlock and endBlock are compatible text blocks
    if (!isRawNotee && startBlock != null && endBlock != null) {
        tryCleanBlockJoin(note, startBlock, endBlock, cutStart, cutEnd, replacement, lineEnd, valueOf)?.let { return it }
    }
    if (isRawNotee && startBlock != null && startBlock === endBlock &&
        replacement.isNotEmpty() && replacement.none { it == '\n' || it == '\r' }
    ) {
        tryRawInlineReplaceInBlock(note, startBlock, cutStart, cutEnd, replacement, valueOf)?.let { return it }
    }

    val leftKeep = if (startBlock != null && cutStart > startBlock.start) {
        trimBlockTail(note, startBlock, cutStart, valueOf)
    } else null
    val actualReplaceStart = when {
        leftKeep != null -> startBlock!!.start
        startBlock != null && cutStart > startBlock.start &&
            startsAtOrBeforeVisibleStart(startBlock, note.substring(startBlock.start, startBlock.end), cutStart, valueOf) ->
            startBlock.start
        else -> cutStart
    }

    val rightKeep = if (endBlock != null && cutEnd < endBlock.end) {
        trimBlockHead(note, endBlock, cutEnd, valueOf)
    } else null
    val actualReplaceEnd = when {
        rightKeep != null -> endBlock!!.end
        endBlock != null && cutEnd < endBlock.end &&
            endsAtOrAfterVisibleEnd(endBlock, note.substring(endBlock.start, endBlock.end), cutEnd, valueOf) ->
            endBlock.end
        else -> cutEnd
    }

    val middle = if (replacement.isEmpty()) {
        ""
    } else if (isRawNotee) {
        replacement
    } else {
        noteeSourceEditOf("", 0, 0, replacement, valueOf)?.text ?: replacement
    }

    // Assemble leftKeep + middle + rightKeep cleanly within [scopeStart, scopeEnd)
    var prefixEnd = actualReplaceStart
    var suffixStart = actualReplaceEnd
    if (leftKeep == null && rightKeep == null && middle.isEmpty()) {
        // Whole blocks deleted: absorb one adjacent block separator so we don't leave double blank lines
        if (prefixEnd == scopeStart && suffixStart < scopeEnd) {
            while (suffixStart < scopeEnd && (note[suffixStart] == '\n' || note[suffixStart] == '\r')) suffixStart++
        } else if (suffixStart == scopeEnd && prefixEnd > scopeStart) {
            while (prefixEnd > scopeStart && (note[prefixEnd - 1] == '\n' || note[prefixEnd - 1] == '\r')) prefixEnd--
        } else if (prefixEnd > scopeStart && suffixStart < scopeEnd) {
            // Keep at most one blank separator between the surviving neighbour blocks
            val sepEnd = skipOneLineEnd(note, suffixStart, scopeEnd)
            suffixStart = sepEnd
        }
        val result = note.substring(0, prefixEnd) + note.substring(suffixStart)
        return result to prefixEnd.coerceIn(0, result.length)
    }

    val pieces = ArrayList<String>(3)
    if (!leftKeep.isNullOrEmpty()) pieces += leftKeep
    if (middle.isNotEmpty()) pieces += middle
    if (!rightKeep.isNullOrEmpty()) pieces += rightKeep

    val joined = pieces.joinToString(lineEnd + lineEnd)
    val caretInJoined = when {
        middle.isNotEmpty() -> if (!leftKeep.isNullOrEmpty()) leftKeep.length + (lineEnd.length * 2) + middle.length else middle.length
        !leftKeep.isNullOrEmpty() -> leftKeep.length
        else -> 0
    }
    val newNote = note.substring(0, prefixEnd) + joined + note.substring(suffixStart)
    return newNote to (prefixEnd + caretInJoined).coerceIn(0, newNote.length)
}

private fun tryCleanBlockJoin(
    note: String,
    startBlock: NoteeBlock,
    endBlock: NoteeBlock,
    cutStart: Int,
    cutEnd: Int,
    replacement: String,
    lineEnd: String,
    valueOf: ((String) -> NoteeShownValue)?,
): Pair<String, Int>? {
    // 1. Paragraph + Paragraph -> single Paragraph (or single ParagraphSegment inside a split paragraph)
    if (startBlock === endBlock && startBlock is NoteeBlock.Paragraph) {
        val raw = note.substring(startBlock.start, startBlock.end)
        if (hasAttachmentEmbedLine(raw)) {
            val segKind = singleSegmentKindOf(startBlock.start, raw, cutStart, cutEnd) ?: return null
            val text = segKind.linesOf(raw)?.textOf(raw) ?: return null
            val shown = parseNoteeInline(text, valueOf).text
            val from = noteeShownCaretInBlock(startBlock.start, raw, segKind, cutStart, valueOf) ?: return null
            val to = noteeShownCaretInBlock(startBlock.start, raw, segKind, cutEnd, valueOf) ?: return null
            if (from >= to) return null
            val edit = noteePaneTextEditOf(note, startBlock.start, raw, segKind, from, to, replacement, valueOf)
            if (edit != null) {
                val (newBlock, newText) = edit
                val newNote = note.substring(0, startBlock.start) + newBlock + note.substring(startBlock.end)
                val caretShown = (from + parseNoteeInline(replacement, valueOf).text.length).coerceIn(0, parseNoteeInline(newText, valueOf).text.length)
                val caretOffset = noteeSourceOffsetOf(startBlock.start, newBlock, segKind, caretShown, valueOf) ?: startBlock.start
                return newNote to caretOffset.coerceIn(0, newNote.length)
            }
            // Deleting the entire segment line(s) cleanly leaves a blank separator between surviving neighbors
            if (replacement.isEmpty() && from == 0 && to == shown.length) {
                val ranges = segKind.linesOf(raw)?.ranges ?: return null
                val segStart = startBlock.start + ranges.first().start
                val segEnd = startBlock.start + ranges.last().end
                val (paraEdit, at) = noteeParagraphInPlaceOf(note, segStart, segEnd)
                val newNote = note.replaceRange(paraEdit.start, paraEdit.end, paraEdit.text)
                return newNote to at.coerceIn(0, newNote.length)
            }
            return null
        }
    }
    if (startBlock === endBlock && startBlock is NoteeBlock.Quote && readNoteeCallout(startBlock.text) != null) {
        val raw = note.substring(startBlock.start, startBlock.end)
        val calloutKind = singleCalloutPartOf(startBlock.start, raw, cutStart, cutEnd) ?: return null
        val text = calloutKind.linesOf(raw)?.textOf(raw) ?: return null
        val from = noteeShownCaretInBlock(startBlock.start, raw, calloutKind, cutStart, valueOf) ?: return null
        val to = noteeShownCaretInBlock(startBlock.start, raw, calloutKind, cutEnd, valueOf) ?: return null
        if (from >= to) return null
        val edit = noteePaneTextEditOf(note, startBlock.start, raw, calloutKind, from, to, replacement, valueOf) ?: return null
        val (newBlock, newText) = edit
        val cleanedBlock = if (calloutKind == NoteePaneText.CalloutTitle && replacement.isEmpty() && newText.isEmpty()) {
            val titleLines = NoteePaneText.CalloutTitle.linesOf(raw)
            if (titleLines != null) {
                var mEnd = titleLines.ranges.first().start
                while (mEnd > 0 && (raw[mEnd - 1] == ' ' || raw[mEnd - 1] == '\t')) mEnd--
                val firstEnd = lineEndAfter(raw, 0)
                val nl = if (firstEnd > 0 && raw.getOrNull(firstEnd - 1) == '\n') {
                    if (firstEnd > 1 && raw[firstEnd - 2] == '\r') "\r\n" else "\n"
                } else ""
                val rest = if (firstEnd < raw.length) raw.substring(firstEnd) else ""
                raw.substring(0, mEnd) + nl + rest
            } else newBlock
        } else newBlock
        val newNote = note.substring(0, startBlock.start) + cleanedBlock + note.substring(startBlock.end)
        val caretShown = (from + parseNoteeInline(replacement, valueOf).text.length).coerceIn(0, parseNoteeInline(newText, valueOf).text.length)
        val caretOffset = noteeSourceOffsetOf(startBlock.start, cleanedBlock, calloutKind, caretShown, valueOf) ?: startBlock.start
        return newNote to caretOffset.coerceIn(0, newNote.length)
    }
    if (startBlock is NoteeBlock.Paragraph && endBlock is NoteeBlock.Paragraph) {
        val rawA = note.substring(startBlock.start, startBlock.end)
        val rawB = note.substring(endBlock.start, endBlock.end)
        if (hasAttachmentEmbedLine(rawA) || hasAttachmentEmbedLine(rawB)) return null
        val shownA = parseNoteeInline(rawA, valueOf).text
        val shownB = parseNoteeInline(rawB, valueOf).text
        val caretA = noteeShownCaretInBlock(startBlock.start, rawA, null, cutStart, valueOf) ?: return null
        val caretB = noteeShownCaretInBlock(endBlock.start, rawB, null, cutEnd, valueOf) ?: return null
        if (caretA == 0 && caretB == shownB.length && replacement.isEmpty()) return null // whole blocks deleted
        val leftSource = if (caretA == 0) "" else noteeSourceEditOf(rawA, caretA, shownA.length, "", valueOf)?.let {
            rawA.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val rightSource = if (caretB == shownB.length) "" else noteeSourceEditOf(rawB, 0, caretB, "", valueOf)?.let {
            rawB.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val combinedBase = leftSource + rightSource
        val leftShownLen = parseNoteeInline(leftSource, valueOf).text.length
        val edit = if (replacement.isEmpty()) {
            NoteeSourceEdit(leftSource.length, leftSource.length, "")
        } else {
            noteeSourceEditOf(combinedBase, leftShownLen, leftShownLen, replacement, valueOf) ?: return null
        }
        val finalParagraph = combinedBase.replaceRange(edit.start, edit.end, edit.text)
        if (!readsAsNoteeParagraphs(finalParagraph) && finalParagraph.isNotEmpty()) return null
        val newNote = note.substring(0, startBlock.start) + finalParagraph + note.substring(endBlock.end)
        val caretOffset = startBlock.start + edit.start + edit.text.length
        return newNote to caretOffset.coerceIn(0, newNote.length)
    }

    // 2. Title + Paragraph/Title (when single-line replacement & single-line remainder) -> keeps Title
    if (startBlock is NoteeBlock.Title && (endBlock is NoteeBlock.Paragraph || endBlock is NoteeBlock.Title) &&
        replacement.none { it == '\n' || it == '\r' }
    ) {
        val rawA = note.substring(startBlock.start, startBlock.end)
        val kindB = if (endBlock is NoteeBlock.Title) NoteePaneText.Title else null
        val rawB = note.substring(endBlock.start, endBlock.end)
        val textA = NoteePaneText.Title.linesOf(rawA)?.textOf(rawA) ?: return null
        val shownA = parseNoteeInline(textA, valueOf).text
        val caretA = noteeShownCaretInBlock(startBlock.start, rawA, NoteePaneText.Title, cutStart, valueOf) ?: return null
        val textB = if (kindB == null) rawB else kindB.linesOf(rawB)?.textOf(rawB) ?: return null
        val shownB = parseNoteeInline(textB, valueOf).text
        val caretB = noteeShownCaretInBlock(endBlock.start, rawB, kindB, cutEnd, valueOf) ?: return null
        if (caretA == 0 && caretB == shownB.length && replacement.isEmpty()) return null
        val leftInline = if (caretA == 0) "" else noteeSourceEditOf(textA, caretA, shownA.length, "", valueOf)?.let {
            textA.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val rightInline = if (caretB == shownB.length) "" else noteeSourceEditOf(textB, 0, caretB, "", valueOf)?.let {
            textB.replaceRange(it.start, it.end, it.text)
        } ?: return null
        if (rightInline.any { it == '\n' || it == '\r' }) return null
        val prefixLen = NoteePaneText.Title.linesOf(rawA)!!.ranges.first().start
        val titlePrefix = rawA.substring(0, prefixLen)
        val combinedInline = leftInline + rightInline
        val leftShownLen = parseNoteeInline(leftInline, valueOf).text.length
        val edit = if (replacement.isEmpty()) {
            NoteeSourceEdit(leftInline.length, leftInline.length, "")
        } else {
            noteeSourceEditOf(combinedInline, leftShownLen, leftShownLen, replacement, valueOf) ?: return null
        }
        val finalInline = combinedInline.replaceRange(edit.start, edit.end, edit.text)
        val finalTitle = titlePrefix + finalInline
        val parsed = parseNoteeBlocks(finalTitle)
        if (parsed.singleOrNull() !is NoteeBlock.Title) return null
        val newNote = note.substring(0, startBlock.start) + finalTitle + note.substring(endBlock.end)
        val caretOffset = startBlock.start + titlePrefix.length + edit.start + edit.text.length
        return newNote to caretOffset.coerceIn(0, newNote.length)
    }

    // 3. ListItem + ListItem (same list or across two lists)
    if (startBlock is NoteeBlock.ItemList && endBlock is NoteeBlock.ItemList) {
        val rawA = note.substring(startBlock.start, startBlock.end)
        val rawB = note.substring(endBlock.start, endBlock.end)
        val idxA = startBlock.items.indexOfLast { it.start <= cutStart }.takeIf { it >= 0 } ?: 0
        val idxB = endBlock.items.indexOfFirst { it.end >= cutEnd }.takeIf { it >= 0 } ?: endBlock.items.lastIndex
        val kindA = NoteePaneText.ListItem(idxA)
        val kindB = NoteePaneText.ListItem(idxB)
        val textA = kindA.linesOf(rawA)?.textOf(rawA) ?: return null
        val textB = kindB.linesOf(rawB)?.textOf(rawB) ?: return null
        val shownA = parseNoteeInline(textA, valueOf).text
        val shownB = parseNoteeInline(textB, valueOf).text
        val caretA = noteeShownCaretInBlock(startBlock.start, rawA, kindA, cutStart, valueOf) ?: return null
        val caretB = noteeShownCaretInBlock(endBlock.start, rawB, kindB, cutEnd, valueOf) ?: return null
        if (idxA == 0 && caretA == 0 && idxB == endBlock.items.lastIndex && caretB == shownB.length && replacement.isEmpty()) {
            return null // whole list(s) deleted
        }
        if (replacement.any { it == '\n' || it == '\r' }) return null

        val itemA = startBlock.items[idxA]
        val itemAPrefixEnd = itemA.end - itemA.text.substringBefore('\n').length
        val itemAPrefix = note.substring(itemA.start, itemAPrefixEnd)
        val beforeItems = if (idxA > 0) note.substring(startBlock.start, lineEndBeforeInNote(note, itemA.start)) else null

        val leftInline = if (caretA == 0) "" else noteeSourceEditOf(textA, caretA, shownA.length, "", valueOf)?.let {
            textA.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val rightInline = if (caretB == shownB.length) "" else noteeSourceEditOf(textB, 0, caretB, "", valueOf)?.let {
            textB.replaceRange(it.start, it.end, it.text)
        } ?: return null

        val combinedInline = (leftInline + rightInline).let { if (caretA == 0 && replacement.isEmpty()) it.trimStart { c -> c == ' ' || c == '\t' } else it }
        val leftShownLen = parseNoteeInline(leftInline, valueOf).text.length
        val edit = if (replacement.isEmpty()) {
            NoteeSourceEdit(leftInline.length.coerceAtMost(combinedInline.length), leftInline.length.coerceAtMost(combinedInline.length), "")
        } else {
            noteeSourceEditOf(combinedInline, leftShownLen.coerceAtMost(parseNoteeInline(combinedInline, valueOf).text.length), leftShownLen.coerceAtMost(parseNoteeInline(combinedInline, valueOf).text.length), replacement, valueOf) ?: return null
        }
        val mergedInline = combinedInline.replaceRange(edit.start, edit.end, edit.text)
        val keepMergedItem = mergedInline.isNotEmpty() || replacement.isNotEmpty() || caretA > 0 || caretB < shownB.length
        val mergedItemLine = if (keepMergedItem) itemAPrefix + mergedInline else null

        val afterItems = if (idxB < endBlock.items.lastIndex) {
            note.substring(endBlock.items[idxB + 1].start, endBlock.end)
        } else null

        val listLines = listOfNotNull(beforeItems, mergedItemLine, afterItems)
        if (listLines.isEmpty()) return null
        val finalList = listLines.joinToString(lineEnd)
        val newNote = note.substring(0, startBlock.start) + finalList + note.substring(endBlock.end)
        val caretOffset = startBlock.start +
            (beforeItems?.let { it.length + lineEnd.length } ?: 0) +
            (if (mergedItemLine != null) itemAPrefix.length + edit.start + edit.text.length else 0)
        return newNote to caretOffset.coerceIn(0, newNote.length)
    }

    // 4. Quote + Quote (non-callout)
    if (startBlock is NoteeBlock.Quote && endBlock is NoteeBlock.Quote &&
        readNoteeCallout(startBlock.text) == null && readNoteeCallout(endBlock.text) == null
    ) {
        val rawA = note.substring(startBlock.start, startBlock.end)
        val rawB = note.substring(endBlock.start, endBlock.end)
        val textA = NoteePaneText.Quote.linesOf(rawA)?.textOf(rawA) ?: return null
        val textB = NoteePaneText.Quote.linesOf(rawB)?.textOf(rawB) ?: return null
        val shownA = parseNoteeInline(textA, valueOf).text
        val shownB = parseNoteeInline(textB, valueOf).text
        val caretA = noteeShownCaretInBlock(startBlock.start, rawA, NoteePaneText.Quote, cutStart, valueOf) ?: return null
        val caretB = noteeShownCaretInBlock(endBlock.start, rawB, NoteePaneText.Quote, cutEnd, valueOf) ?: return null
        if (caretA == 0 && caretB == shownB.length && replacement.isEmpty()) return null
        val leftInline = if (caretA == 0) "" else noteeSourceEditOf(textA, caretA, shownA.length, "", valueOf)?.let {
            textA.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val rightInline = if (caretB == shownB.length) "" else noteeSourceEditOf(textB, 0, caretB, "", valueOf)?.let {
            textB.replaceRange(it.start, it.end, it.text)
        } ?: return null
        val combined = leftInline + rightInline
        val leftShownLen = parseNoteeInline(leftInline, valueOf).text.length
        val edit = if (replacement.isEmpty()) {
            NoteeSourceEdit(leftInline.length, leftInline.length, "")
        } else {
            noteeSourceEditOf(combined, leftShownLen, leftShownLen, replacement, valueOf) ?: return null
        }
        val finalText = combined.replaceRange(edit.start, edit.end, edit.text)
        val quoteLines = finalText.split(lineEnd).joinToString(lineEnd) { "> $it" }
        val newNote = note.substring(0, startBlock.start) + quoteLines + note.substring(endBlock.end)
        val caretInText = edit.start + edit.text.length
        val linesBefore = finalText.substring(0, caretInText).count { it == '\n' }
        val caretOffset = startBlock.start + caretInText + (linesBefore + 1) * 2
        return newNote to caretOffset.coerceIn(0, newNote.length)
    }

    return null
}

private fun trimBlockTail(
    note: String,
    block: NoteeBlock,
    cutStart: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String? {
    val raw = note.substring(block.start, block.end)
    return when (block) {
        is NoteeBlock.Paragraph -> {
            if (hasAttachmentEmbedLine(raw)) return raw.substring(0, (cutStart - block.start).coerceIn(0, raw.length)).trimEnd('\n', '\r').takeIf { it.isNotEmpty() }
            val shown = parseNoteeInline(raw, valueOf).text
            val caret = noteeShownCaretInBlock(block.start, raw, null, cutStart, valueOf) ?: return null
            if (caret <= 0) null
            else noteeSourceEditOf(raw, caret, shown.length, "", valueOf)?.let { raw.replaceRange(it.start, it.end, it.text) }?.takeIf { it.isNotEmpty() }
        }
        is NoteeBlock.Title -> {
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, cutStart, valueOf) ?: return null
            val shownLen = NoteePaneText.Title.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length } ?: return null
            if (caret <= 0) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Title, caret, shownLen, "", valueOf)?.first
        }
        is NoteeBlock.Quote -> {
            if (readNoteeCallout(block.text) != null) {
                val titleLines = NoteePaneText.CalloutTitle.linesOf(raw)
                val bodyLines = NoteePaneText.CalloutBody.linesOf(raw)
                val titleEnd = titleLines?.ranges?.lastOrNull()?.end?.let { block.start + it } ?: -1
                if (titleLines != null && cutStart <= titleEnd) {
                    val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.CalloutTitle, cutStart, valueOf) ?: 0
                    val shownLen = parseNoteeInline(titleLines.textOf(raw), valueOf).text.length
                    val markerEnd = block.start + titleLines.ranges.first().start
                    val trimmedTitle = if (caret <= 0) {
                        val markerStart = block.start
                        var mEnd = titleLines.ranges.first().start
                        while (mEnd > 0 && (raw[mEnd - 1] == ' ' || raw[mEnd - 1] == '\t')) mEnd--
                        note.substring(markerStart, block.start + mEnd)
                    } else if (caret < shownLen) {
                        val t = titleLines.textOf(raw)
                        val keep = noteeSourceEditOf(t, caret, shownLen, "", valueOf)?.let { t.replaceRange(it.start, it.end, it.text) } ?: t
                        note.substring(block.start, markerEnd) + keep
                    } else raw.lineSequence().firstOrNull().orEmpty()
                    trimmedTitle.takeIf { it.isNotEmpty() }
                } else if (bodyLines != null) {
                    val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.CalloutBody, cutStart, valueOf) ?: 0
                    val shownLen = parseNoteeInline(bodyLines.textOf(raw), valueOf).text.length
                    if (caret <= 0) raw.lineSequence().firstOrNull().orEmpty()
                    else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.CalloutBody, caret, shownLen, "", valueOf)?.first
                        ?: raw.lineSequence().firstOrNull().orEmpty()
                } else null
            } else {
                val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, cutStart, valueOf) ?: return null
                val shownLen = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length } ?: return null
                if (caret <= 0) null
                else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Quote, caret, shownLen, "", valueOf)?.first
            }
        }
        is NoteeBlock.ItemList -> {
            val lineEnd = noteeLineEndOf(note)
            val idx = block.items.indexOfLast { it.start <= cutStart }.takeIf { it >= 0 } ?: return null
            val kind = NoteePaneText.ListItem(idx)
            val caret = noteeShownCaretInBlock(block.start, raw, kind, cutStart, valueOf) ?: 0
            val before = if (idx > 0) note.substring(block.start, lineEndBeforeInNote(note, block.items[idx].start)) else null
            if (caret <= 0) return before
            val text = kind.linesOf(raw)?.textOf(raw) ?: return before
            val shownLen = parseNoteeInline(text, valueOf).text.length
            val itemPrefixEnd = block.items[idx].end - block.items[idx].text.substringBefore('\n').length
            val itemPrefix = note.substring(block.items[idx].start, itemPrefixEnd)
            val keptItem = noteeSourceEditOf(text, caret, shownLen, "", valueOf)?.let { itemPrefix + text.replaceRange(it.start, it.end, it.text) }
            listOfNotNull(before, keptItem).takeIf { it.isNotEmpty() }?.joinToString(lineEnd)
        }
        is NoteeBlock.Code -> {
            if (block.language.startsWith("graph") || block.language == "api") return null
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Code, cutStart, valueOf) ?: return null
            val lines = NoteePaneText.Code.linesOf(raw) ?: return null
            val text = lines.textOf(raw)
            if (caret <= 0) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Code, caret, text.length, "", valueOf)?.first
        }
        else -> null
    }
}

private fun trimBlockHead(
    note: String,
    block: NoteeBlock,
    cutEnd: Int,
    valueOf: ((String) -> NoteeShownValue)?,
): String? {
    val raw = note.substring(block.start, block.end)
    return when (block) {
        is NoteeBlock.Paragraph -> {
            if (hasAttachmentEmbedLine(raw)) return raw.substring((cutEnd - block.start).coerceIn(0, raw.length)).trimStart('\n', '\r').takeIf { it.isNotEmpty() }
            val shown = parseNoteeInline(raw, valueOf).text
            val caret = noteeShownCaretInBlock(block.start, raw, null, cutEnd, valueOf) ?: return null
            if (caret >= shown.length) null
            else noteeSourceEditOf(raw, 0, caret, "", valueOf)?.let { raw.replaceRange(it.start, it.end, it.text) }?.takeIf { it.isNotEmpty() }
        }
        is NoteeBlock.Title -> {
            val shown = NoteePaneText.Title.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return null
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, cutEnd, valueOf) ?: return null
            if (caret >= shown.length) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Title, 0, caret, "", valueOf)?.first
        }
        is NoteeBlock.Quote -> {
            if (readNoteeCallout(block.text) != null) {
                val titleLines = NoteePaneText.CalloutTitle.linesOf(raw)
                val bodyLines = NoteePaneText.CalloutBody.linesOf(raw)
                val titleEnd = titleLines?.ranges?.lastOrNull()?.end?.let { block.start + it } ?: -1
                if (titleLines != null && cutEnd <= titleEnd) {
                    val text = titleLines.textOf(raw)
                    val shown = parseNoteeInline(text, valueOf).text
                    val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.CalloutTitle, cutEnd, valueOf) ?: shown.length
                    val firstLineEnd = lineEndAfter(raw, 0)
                    val rest = if (firstLineEnd < raw.length) raw.substring(firstLineEnd) else ""
                    if (caret >= shown.length) {
                        var mEnd = titleLines.ranges.first().start
                        while (mEnd > 0 && (raw[mEnd - 1] == ' ' || raw[mEnd - 1] == '\t')) mEnd--
                        raw.substring(0, mEnd) + rest
                    } else {
                        noteePaneTextEditOf(note, block.start, raw, NoteePaneText.CalloutTitle, 0, caret, "", valueOf)?.first
                            ?: raw
                    }
                } else if (bodyLines != null) {
                    val text = bodyLines.textOf(raw)
                    val shown = parseNoteeInline(text, valueOf).text
                    val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.CalloutBody, cutEnd, valueOf) ?: shown.length
                    if (caret >= shown.length) null
                    else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.CalloutBody, 0, caret, "", valueOf)?.first
                } else null
            } else {
                val shown = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return null
                val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, cutEnd, valueOf) ?: return null
                if (caret >= shown.length) null
                else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Quote, 0, caret, "", valueOf)?.first
            }
        }
        is NoteeBlock.ItemList -> {
            val lineEnd = noteeLineEndOf(note)
            val idx = block.items.indexOfFirst { it.end >= cutEnd }.takeIf { it >= 0 } ?: return null
            val kind = NoteePaneText.ListItem(idx)
            val text = kind.linesOf(raw)?.textOf(raw) ?: return null
            val shown = parseNoteeInline(text, valueOf).text
            val caret = noteeShownCaretInBlock(block.start, raw, kind, cutEnd, valueOf) ?: shown.length
            val after = if (idx < block.items.lastIndex) note.substring(block.items[idx + 1].start, block.end) else null
            if (caret >= shown.length) return after
            val itemPrefixEnd = block.items[idx].end - block.items[idx].text.substringBefore('\n').length
            val itemPrefix = note.substring(block.items[idx].start, itemPrefixEnd)
            val trimmedInline = noteeSourceEditOf(text, 0, caret, "", valueOf)?.let {
                text.replaceRange(it.start, it.end, it.text).trimStart { c -> c == ' ' || c == '\t' }
            }
            val keptItem = trimmedInline?.let { itemPrefix + it }
            listOfNotNull(keptItem, after).takeIf { it.isNotEmpty() }?.joinToString(lineEnd)
        }
        is NoteeBlock.Code -> {
            if (block.language.startsWith("graph") || block.language == "api") return null
            val lines = NoteePaneText.Code.linesOf(raw) ?: return null
            val text = lines.textOf(raw)
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Code, cutEnd, valueOf) ?: return null
            if (caret >= text.length) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Code, 0, caret, "", valueOf)?.first
        }
        else -> null
    }
}

private data class EditableFormatSpan(
    val blockStart: Int,
    val blockEnd: Int,
    val kind: NoteePaneText?,
)

private fun collectEditableFormatSpans(
    note: String,
    blocks: List<NoteeBlock>,
    minSource: Int,
    maxSource: Int,
    out: MutableList<EditableFormatSpan>,
) {
    for (block in blocks) {
        if (block.end <= minSource || block.start >= maxSource) continue
        val raw = note.substring(block.start, block.end)
        when (block) {
            is NoteeBlock.Title -> out += EditableFormatSpan(block.start, block.end, NoteePaneText.Title)
            is NoteeBlock.Paragraph -> {
                if (!hasAttachmentEmbedLine(raw)) {
                    out += EditableFormatSpan(block.start, block.end, null)
                } else {
                    val segs = noteeParagraphTextSegments(raw)
                    for (idx in segs.indices) {
                        val ranges = segs[idx]
                        val segStart = block.start + ranges.first().start
                        val segEnd = block.start + ranges.last().end
                        if (segEnd > minSource && segStart < maxSource) {
                            out += EditableFormatSpan(block.start, block.end, NoteePaneText.ParagraphSegment(idx))
                        }
                    }
                }
            }
            is NoteeBlock.Quote -> {
                if (readNoteeCallout(block.text) == null) {
                    out += EditableFormatSpan(block.start, block.end, NoteePaneText.Quote)
                } else {
                    val titleLines = NoteePaneText.CalloutTitle.linesOf(raw)
                    if (titleLines != null &&
                        block.start + titleLines.ranges.last().end > minSource &&
                        block.start + titleLines.ranges.first().start < maxSource
                    ) {
                        out += EditableFormatSpan(block.start, block.end, NoteePaneText.CalloutTitle)
                    }
                    val bodyLines = NoteePaneText.CalloutBody.linesOf(raw)
                    if (bodyLines != null &&
                        block.start + bodyLines.ranges.last().end > minSource &&
                        block.start + bodyLines.ranges.first().start < maxSource
                    ) {
                        out += EditableFormatSpan(block.start, block.end, NoteePaneText.CalloutBody)
                    }
                }
            }
            is NoteeBlock.ItemList -> {
                block.items.indices.forEach { idx ->
                    val kind = NoteePaneText.ListItem(idx)
                    val lines = kind.linesOf(raw) ?: return@forEach
                    val itemStart = block.start + lines.ranges.first().start
                    val itemEnd = block.start + lines.ranges.last().end
                    if (itemEnd > minSource && itemStart < maxSource) {
                        out += EditableFormatSpan(block.start, block.end, kind)
                    }
                }
            }
            is NoteeBlock.Container -> {
                val firstLine = raw.lineSequence().firstOrNull()
                if (firstLine != null && block.start + firstLine.length > minSource && block.start < maxSource &&
                    NoteePaneText.DetailsLabel.linesOf(firstLine) != null
                ) {
                    out += EditableFormatSpan(block.start, block.start + firstLine.length, NoteePaneText.DetailsLabel)
                }
                collectEditableFormatSpans(note, block.blocks, minSource, maxSource, out)
            }
            else -> Unit
        }
    }
}

// Applies a formatting toolbar transform across every editable text block overlapping
// [minSource, maxSource) in a single pass (highest offset first so earlier offsets stay valid).
// Returns the updated note and the new exclusive source range (newMin to newMax), or null if
// nothing changed.
fun noteePaneSelectionFormatEdit(
    note: String,
    minSource: Int,
    maxSource: Int,
    format: (TextAndSelection) -> TextAndSelection,
    valueOf: ((String) -> NoteeShownValue)? = null,
    blocksOf: (String) -> List<NoteeBlock> = ::parseNoteeBlocks,
): Pair<String, Pair<Int, Int>>? {
    val from = minSource.coerceIn(0, note.length)
    val to = maxSource.coerceIn(from, note.length)
    if (from >= to) return null
    val spans = ArrayList<EditableFormatSpan>()
    collectEditableFormatSpans(note, blocksOf(note), from, to, spans)
    if (spans.isEmpty()) return null
    // Sort reverse by blockStart, then reverse by kind order within the same block (e.g. CalloutBody before CalloutTitle, higher ParagraphSegment/ListItem before lower)
    val ordered = spans.sortedWith(
        compareByDescending<EditableFormatSpan> { it.blockStart }
            .thenByDescending { span ->
                when (val k = span.kind) {
                    is NoteePaneText.ParagraphSegment -> k.index
                    is NoteePaneText.ListItem -> k.index
                    NoteePaneText.CalloutBody -> 1
                    NoteePaneText.CalloutTitle -> 0
                    else -> 0
                }
            }
    )
    var workingNote = note
    var totalDelta = 0
    var changed = false
    val blockEndDeltas = HashMap<Int, Int>()
    for (span in ordered) {
        val blockStart = span.blockStart
        val blockEnd = span.blockEnd + (blockEndDeltas[blockStart] ?: 0)
        if (blockStart < 0 || blockEnd > workingNote.length || blockEnd < blockStart) continue
        val blockText = workingNote.substring(blockStart, blockEnd)
        val shownRange = noteeShownRangeInBlock(blockStart, blockText, span.kind, from, to, valueOf) ?: continue
        if (shownRange.collapsed) continue
        val formatted = noteePaneFormatEditOf(
            note = workingNote,
            start = blockStart,
            block = blockText,
            kind = span.kind,
            shown = shownRange,
            format = format,
            valueOf = valueOf,
            blocksOf = blocksOf,
        ) ?: continue
        if (formatted.block == blockText) continue
        val delta = formatted.block.length - blockText.length
        workingNote = workingNote.substring(0, blockStart) + formatted.block + workingNote.substring(blockEnd)
        blockEndDeltas[blockStart] = (blockEndDeltas[blockStart] ?: 0) + delta
        totalDelta += delta
        changed = true
    }
    if (!changed) return null
    val newMin = from.coerceIn(0, workingNote.length)
    val newMax = (to + totalDelta).coerceIn(newMin, workingNote.length)
    return workingNote to (newMin to newMax)
}

private fun singleSegmentKindOf(
    blockStart: Int,
    raw: String,
    from: Int,
    to: Int,
): NoteePaneText.ParagraphSegment? {
    val segments = noteeParagraphTextSegments(raw)
    val idx = segments.indexOfFirst { ranges ->
        val segStart = blockStart + ranges.first().start
        val segEnd = blockStart + ranges.last().end
        from >= segStart && to <= segEnd
    }
    return if (idx >= 0) NoteePaneText.ParagraphSegment(idx) else null
}

private fun singleCalloutPartOf(
    blockStart: Int,
    raw: String,
    from: Int,
    to: Int,
): NoteePaneText? {
    val titleLines = NoteePaneText.CalloutTitle.linesOf(raw)
    if (titleLines != null) {
        val titleStart = blockStart + titleLines.ranges.first().start
        val titleEnd = blockStart + titleLines.ranges.last().end
        if (from >= titleStart && to <= titleEnd) return NoteePaneText.CalloutTitle
    }
    val bodyLines = NoteePaneText.CalloutBody.linesOf(raw)
    if (bodyLines != null) {
        val bodyStart = blockStart + bodyLines.ranges.first().start
        val bodyEnd = blockStart + bodyLines.ranges.last().end
        if (from >= bodyStart && to <= bodyEnd) return NoteePaneText.CalloutBody
    }
    return null
}

private val BLOCK_PREFIX_REGEX = Regex("^(#{1,6}\\s|>\\s|[-*+]\\s|\\d+[.)]\\s)")

private fun tryRawInlineReplaceInBlock(
    note: String,
    block: NoteeBlock,
    cutStart: Int,
    cutEnd: Int,
    replacement: String,
    valueOf: ((String) -> NoteeShownValue)?,
): Pair<String, Int>? {
    val raw = note.substring(block.start, block.end)
    val kind: NoteePaneText? = when (block) {
        is NoteeBlock.Paragraph -> if (!hasAttachmentEmbedLine(raw)) null else singleSegmentKindOf(block.start, raw, cutStart, cutEnd) ?: return null
        is NoteeBlock.Title -> NoteePaneText.Title
        is NoteeBlock.Quote -> if (readNoteeCallout(block.text) == null) NoteePaneText.Quote else singleCalloutPartOf(block.start, raw, cutStart, cutEnd) ?: return null
        is NoteeBlock.ItemList -> {
            val touched = block.items.indices.filter { idx ->
                val range = noteeShownRangeInBlock(block.start, raw, NoteePaneText.ListItem(idx), cutStart, cutEnd, valueOf)
                range != null && !range.collapsed
            }
            if (touched.size == 1) NoteePaneText.ListItem(touched.single()) else return null
        }
        else -> return null
    }
    val text = if (kind == null) raw else kind.linesOf(raw)?.textOf(raw) ?: return null
    val shownLen = parseNoteeInline(text, valueOf).text.length
    val from = noteeShownCaretInBlock(block.start, raw, kind, cutStart, valueOf) ?: return null
    val to = noteeShownCaretInBlock(block.start, raw, kind, cutEnd, valueOf) ?: return null
    if (from >= to) return null
    if (from == 0 && to >= shownLen && BLOCK_PREFIX_REGEX.containsMatchIn(replacement)) return null
    val (newBlock, _, caretShown) = noteePaneRawPasteEditOf(note, block.start, raw, kind, from, to, replacement, valueOf) ?: return null
    val newNote = note.substring(0, block.start) + newBlock + note.substring(block.end)
    val caretOffset = noteeSourceOffsetOf(block.start, newBlock, kind, caretShown, valueOf) ?: block.start
    return newNote to caretOffset.coerceIn(0, newNote.length)
}

private fun hasAttachmentEmbedLine(raw: String): Boolean {
    var start = 0
    while (start <= raw.length) {
        var end = start
        while (end < raw.length && raw[end] != '\n' && raw[end] != '\r') end++
        if (readNoteeEmbeds(raw.substring(start, end)) != null) return true
        if (end >= raw.length) break
        start = end + if (raw.startsWith("\r\n", end)) 2 else 1
    }
    return false
}

private fun lineEndAfter(text: String, offset: Int): Int {
    var at = offset.coerceIn(0, text.length)
    while (at < text.length && text[at] != '\n' && text[at] != '\r') at++
    if (at < text.length) at += if (text.startsWith("\r\n", at)) 2 else 1
    return at
}

private fun lineStartBefore(text: String, endOffset: Int): Int {
    var at = (endOffset - 1).coerceAtLeast(0)
    while (at > 0 && text[at - 1] != '\n' && text[at - 1] != '\r') at--
    return at
}

private fun lineEndBeforeInNote(text: String, lineStart: Int): Int = when {
    lineStart >= 2 && text.startsWith("\r\n", lineStart - 2) -> lineStart - 2
    lineStart >= 1 && (text[lineStart - 1] == '\n' || text[lineStart - 1] == '\r') -> lineStart - 1
    else -> lineStart
}

private fun skipOneLineEnd(text: String, at: Int, limit: Int): Int = when {
    at + 1 < limit && text[at] == '\r' && text[at + 1] == '\n' -> at + 2
    at < limit && (text[at] == '\n' || text[at] == '\r') -> at + 1
    else -> at
}
