package com.melanoxy.noteelus.notee

import androidx.compose.ui.text.TextRange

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

private fun countNoteeLineEnds(text: String): Int {
    var count = 0
    var i = 0
    while (i < text.length) {
        if (text[i] == '\r') {
            count++
            i += if (i + 1 < text.length && text[i + 1] == '\n') 2 else 1
        } else if (text[i] == '\n') {
            count++
            i++
        } else {
            i++
        }
    }
    return count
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

    val leftKeep = if (startBlock != null && cutStart > startBlock.start) {
        trimBlockTail(note, startBlock, cutStart, valueOf)
    } else null
    val actualReplaceStart = if (leftKeep != null) startBlock!!.start else cutStart

    val rightKeep = if (endBlock != null && cutEnd < endBlock.end) {
        trimBlockHead(note, endBlock, cutEnd, valueOf)
    } else null
    val actualReplaceEnd = if (rightKeep != null) endBlock!!.end else cutEnd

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
    // 1. Paragraph + Paragraph -> single Paragraph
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
            if (readNoteeCallout(block.text) != null) return null
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, cutStart, valueOf) ?: return null
            val shownLen = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text.length } ?: return null
            if (caret <= 0) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Quote, caret, shownLen, "", valueOf)?.first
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
            if (readNoteeCallout(block.text) != null) return null
            val shown = NoteePaneText.Quote.linesOf(raw)?.textOf(raw)?.let { parseNoteeInline(it, valueOf).text } ?: return null
            val caret = noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, cutEnd, valueOf) ?: return null
            if (caret >= shown.length) null
            else noteePaneTextEditOf(note, block.start, raw, NoteePaneText.Quote, 0, caret, "", valueOf)?.first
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
