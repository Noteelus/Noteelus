package com.melanoxy.noteelus.notee

// Assisted editing for ```map / ```map-3d / ```map-2d blocks in the raw editor, mirroring
// NoteeEditorTableHelp: smart Enter & Tab indentation, step targeting, right-click actions
// (add/insert/move/delete step, insert date/mode/coords/pays, delete map) and hover '+' insertion.

sealed interface NoteeEditorMapAction {
    data object AddStep : NoteeEditorMapAction
    data class InsertStep(val below: Boolean) : NoteeEditorMapAction
    data class MoveStep(val down: Boolean) : NoteeEditorMapAction
    data class InsertField(val key: String) : NoteeEditorMapAction
    data object DeleteStep : NoteeEditorMapAction
    data object DeleteMap : NoteeEditorMapAction
}

data class NoteeEditorMapStepSpan(
    val headerBodyLine: Int,
    val start: Int,
    val end: Int,
)

data class NoteeEditorMapTarget(
    val blockStart: Int,
    val blockEnd: Int,
    val bodyStart: Int,
    val bodyEnd: Int,
    val blockText: String,
    val steps: List<NoteeEditorMapStepSpan>,
    val stepIndex: Int, // -1 if caret is on fence header/closer or empty body
) {
    val currentStep: NoteeEditorMapStepSpan? get() = steps.getOrNull(stepIndex)

    fun allows(action: NoteeEditorMapAction): Boolean = when (action) {
        NoteeEditorMapAction.AddStep,
        NoteeEditorMapAction.DeleteMap,
        -> true
        is NoteeEditorMapAction.InsertStep -> stepIndex >= 0
        is NoteeEditorMapAction.MoveStep -> stepIndex >= 0 &&
            if (action.down) stepIndex < steps.lastIndex else stepIndex > 0
        is NoteeEditorMapAction.InsertField -> stepIndex >= 0
        NoteeEditorMapAction.DeleteStep -> stepIndex >= 0
    }
}

data class NoteeEditorMapChange(
    val text: String,
    val caret: Int,
)

data class NoteeEditorMapBlock(
    val start: Int,
    val end: Int,
    val bodyStart: Int,
    val bodyEnd: Int,
    val text: String,
)

// Finds every closed ```map / ```map-3d / ```map-2d fence block in the note.
fun noteeEditorMapsOf(text: String): List<NoteeEditorMapBlock> {
    if ("```" !in text) return emptyList()
    val lines = EditorLines(text)
    val result = ArrayList<NoteeEditorMapBlock>()
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0 && lines.longestCloserBelow(line) >= fence) {
            var closing = line + 1
            while (lines.closerLength(closing) < fence) closing++
            val openStart = lines.start(line)
            val openEnd = lines.end(line)
            val header = text.substring(openStart + fence, openEnd).trimStart { it == ' ' || it == '\t' }
            val lang = header.takeWhile { it != ' ' && it != '\t' && it != '\r' }
            if (noteeMapKindOf(lang) != null) {
                val closeStart = lines.start(closing)
                val closeEnd = lines.end(closing)
                val bodyStart = if (openEnd < text.length && text.startsWith("\r\n", openEnd)) openEnd + 2
                else if (openEnd < text.length) openEnd + 1 else openEnd
                result += NoteeEditorMapBlock(
                    start = openStart,
                    end = closeEnd,
                    bodyStart = bodyStart.coerceAtMost(closeStart),
                    bodyEnd = closeStart,
                    text = text.substring(openStart, closeEnd),
                )
            }
            line = closing + 1
        } else {
            line++
        }
    }
    return result
}

fun noteeEditorMapTargetAt(text: String, offset: Int): NoteeEditorMapTarget? {
    val block = noteeEditorMapsOf(text).firstOrNull { offset in it.start..it.end } ?: return null
    val steps = mapStepSpansIn(block)
    val stepIndex = steps.indexOfFirst { offset in it.start..it.end }
    return NoteeEditorMapTarget(
        blockStart = block.start,
        blockEnd = block.end,
        bodyStart = block.bodyStart,
        bodyEnd = block.bodyEnd,
        blockText = block.text,
        steps = steps,
        stepIndex = stepIndex,
    )
}

fun noteeEditorMapApply(
    text: String,
    offset: Int,
    action: NoteeEditorMapAction,
): NoteeEditorMapChange? {
    val target = noteeEditorMapTargetAt(text, offset) ?: return null
    if (!target.allows(action)) return null
    val nl = if ("\r\n" in target.blockText) "\r\n" else "\n"

    return when (action) {
        NoteeEditorMapAction.DeleteMap -> {
            val edit = noteeTableDeleted(text, target.blockStart, target.blockEnd)
            val updated = text.replaceRange(edit.start, edit.end, edit.text)
            NoteeEditorMapChange(updated, target.blockStart.coerceAtMost(updated.length))
        }
        NoteeEditorMapAction.AddStep -> {
            val existingBody = text.substring(target.bodyStart, target.bodyEnd)
            val hasSteps = existingBody.any { !it.isWhitespace() }
            val insert = when {
                !hasSteps -> "- $nl"
                existingBody.endsWith("$nl$nl") -> "- $nl"
                existingBody.endsWith('\n') || existingBody.endsWith('\r') -> "$nl- $nl"
                else -> "$nl$nl- $nl"
            }
            val updated = text.replaceRange(target.bodyEnd, target.bodyEnd, insert)
            val caret = target.bodyEnd + insert.length - nl.length
            NoteeEditorMapChange(updated, caret)
        }
        is NoteeEditorMapAction.InsertStep -> {
            val step = target.currentStep ?: return null
            if (action.below) {
                val afterLineEnd = advancePastNewline(text, step.end, target.bodyEnd)
                val prefix = if (afterLineEnd == step.end) nl else ""
                val insert = "$prefix$nl- $nl"
                val updated = text.replaceRange(afterLineEnd, afterLineEnd, insert)
                val caret = afterLineEnd + prefix.length + nl.length + 2
                NoteeEditorMapChange(updated, caret)
            } else {
                val insert = "- $nl$nl"
                val updated = text.replaceRange(step.start, step.start, insert)
                val caret = step.start + 2
                NoteeEditorMapChange(updated, caret)
            }
        }
        is NoteeEditorMapAction.MoveStep -> {
            val from = target.steps[target.stepIndex]
            val toIdx = if (action.down) target.stepIndex + 1 else target.stepIndex - 1
            val to = target.steps[toIdx]
            val edits = noteeMapReorderStopWrite(target.blockText, from.headerBodyLine, to.headerBodyLine) ?: return null
            val newBlock = target.blockText.withNoteeEdits(edits)
            val updated = text.replaceRange(target.blockStart, target.blockEnd, newBlock)
            val updatedTarget = noteeEditorMapTargetAt(updated, target.blockStart)
            val landed = updatedTarget?.steps?.getOrNull(toIdx)?.start?.plus(2) ?: target.blockStart
            NoteeEditorMapChange(updated, landed.coerceIn(0, updated.length))
        }
        is NoteeEditorMapAction.InsertField -> {
            val step = target.currentStep ?: return null
            val fieldKey = action.key.lowercase()
            // If this step already has that key, just move the caret to its value
            val stepSlice = text.substring(step.start, step.end)
            val existingOffset = findExistingFieldValueOffset(stepSlice, fieldKey)
            if (existingOffset != null) {
                return NoteeEditorMapChange(text, step.start + existingOffset)
            }
            val insertLine = "${nl}  $fieldKey: "
            // Insert right after the header line for metadata keys (date/mode/coords/pays)
            val headerEnd = text.indexOf('\n', step.start).let { if (it < 0 || it > step.end) step.end else if (it > step.start && text[it - 1] == '\r') it - 1 else it }
            val updated = text.replaceRange(headerEnd, headerEnd, insertLine)
            NoteeEditorMapChange(updated, headerEnd + insertLine.length)
        }
        NoteeEditorMapAction.DeleteStep -> {
            val step = target.currentStep ?: return null
            val edits = noteeMapDeleteStopWrite(target.blockText, step.headerBodyLine) ?: return null
            val newBlock = target.blockText.withNoteeEdits(edits)
            val updated = text.replaceRange(target.blockStart, target.blockEnd, newBlock)
            val landed = step.start.coerceIn(target.bodyStart, target.blockStart + newBlock.length)
            NoteeEditorMapChange(updated, landed)
        }
    }
}

// Smart Enter inside a ```map block (even while typing before the closing ``` exists):
//   "- Tokyo"         + Enter -> "\n  " (indented for date:/mode:/note)
//   "  date: 2026..." + Enter -> "\n  " (keeps indent for next property/note/photo)
//   "  " (empty ind.) + Enter -> replaces empty indent with "\n- " (next step!)
//   "- " (empty step) + Enter -> clears empty "- " cleanly
fun noteeEditorMapEnter(text: String, caret: Int): NoteeEditorMapChange? {
    if (caret < 0 || caret > text.length) return null
    if (!isInsideOpenMapBody(text, caret)) return null
    val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let { if (caret == 0 || it < 0) 0 else it + 1 }
    val rawEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
    val lineEnd = if (rawEnd > lineStart && text[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd
    val beforeCaret = text.substring(lineStart, caret)
    val afterCaret = text.substring(caret, lineEnd)
    val fullLine = text.substring(lineStart, lineEnd)
    val nl = if ("\r\n" in text) "\r\n" else "\n"

    // Do not intercept on the opening or closing fence lines
    val trimmedFull = fullLine.trimStart()
    if (trimmedFull.startsWith("```")) return null

    // Legacy pipe line: pressing Enter starts a new "- " step directly
    if (!isMapIndentedLine(fullLine) && '|' in fullLine) {
        val insert = "$nl- "
        val updated = text.replaceRange(caret, caret, insert)
        return NoteeEditorMapChange(updated, caret + insert.length)
    }

    // Empty bullet "- " or "-" at indent 0 -> remove bullet so user gets a clean blank line
    if (!isMapIndentedLine(fullLine) && afterCaret.isBlank() && (beforeCaret == "- " || beforeCaret == "-")) {
        val updated = text.replaceRange(lineStart, lineEnd, "")
        return NoteeEditorMapChange(updated, lineStart)
    }

    // Empty indented line ("  ") -> start the next step cleanly ("\n- ")
    if (isMapIndentedLine(fullLine) && fullLine.isBlank()) {
        val insert = "$nl- "
        val updated = text.replaceRange(lineStart, lineEnd, insert)
        return NoteeEditorMapChange(updated, lineStart + insert.length)
    }

    // Non-empty step header ("- Tokyo") -> indent 2 spaces for properties/note
    if (!isMapIndentedLine(fullLine) && (trimmedFull.startsWith("- ") || trimmedFull.startsWith("* "))) {
        val insert = "${nl}  "
        val updated = text.replaceRange(caret, caret, insert)
        return NoteeEditorMapChange(updated, caret + insert.length)
    }

    // Non-empty indented line ("  date: ...", "  note...") -> preserve 2-space indent
    if (isMapIndentedLine(fullLine)) {
        val indent = fullLine.takeWhile { it == ' ' || it == '\t' }
        val insert = "$nl$indent"
        val updated = text.replaceRange(caret, caret, insert)
        return NoteeEditorMapChange(updated, caret + insert.length)
    }

    return null
}

// Smart Tab / Shift+Tab inside a ```map block:
// - Tab on an indented "key: value" line before the colon jumps right after ": "
// - Tab otherwise indents the current line by 2 spaces (without losing selection)
// - Shift+Tab unindents up to 2 leading spaces
fun noteeEditorMapTab(text: String, caret: Int, backward: Boolean = false): NoteeEditorMapChange? {
    if (caret < 0 || caret > text.length) return null
    if (!isInsideOpenMapBody(text, caret)) return null
    val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let { if (caret == 0 || it < 0) 0 else it + 1 }
    val rawEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
    val lineEnd = if (rawEnd > lineStart && text[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd
    val line = text.substring(lineStart, lineEnd)
    if (line.trimStart().startsWith("```")) return null

    if (backward) {
        val remove = when {
            line.startsWith("  ") -> 2
            line.startsWith(" ") || line.startsWith("\t") -> 1
            else -> return null
        }
        val updated = text.replaceRange(lineStart, lineStart + remove, "")
        return NoteeEditorMapChange(updated, (caret - remove).coerceAtLeast(lineStart))
    }

    // Forward Tab: if on a key: value line and caret is before the value, jump to value start
    val colon = line.indexOf(':')
    if (colon > 0) {
        val key = line.substring(0, colon).trim().lowercase()
        if (key in NOTEE_MAP_YAML_KEYS) {
            val valueOffset = lineStart + colon + if (colon + 1 < line.length && line[colon + 1] == ' ') 2 else 1
            if (caret < valueOffset) return NoteeEditorMapChange(text, valueOffset)
        }
    }

    val updated = text.replaceRange(lineStart, lineStart, "  ")
    return NoteeEditorMapChange(updated, caret + 2)
}

private fun isInsideOpenMapBody(text: String, offset: Int): Boolean {
    val lines = EditorLines(text)
    var line = 0
    while (line < lines.count) {
        val fence = lines.fenceLength(line)
        if (fence > 0) {
            val openStart = lines.start(line)
            val openEnd = lines.end(line)
            val header = text.substring(openStart + fence, openEnd).trimStart { it == ' ' || it == '\t' }
            val lang = header.takeWhile { it != ' ' && it != '\t' && it != '\r' }
            val hasCloser = lines.longestCloserBelow(line) >= fence
            var closing = line + 1
            if (hasCloser) {
                while (lines.closerLength(closing) < fence) closing++
            } else {
                closing = lines.count
            }
            if (noteeMapKindOf(lang) != null) {
                val bodyStart = if (openEnd < text.length && text.startsWith("\r\n", openEnd)) openEnd + 2
                else if (openEnd < text.length) openEnd + 1 else openEnd
                val bodyEnd = if (closing < lines.count) lines.start(closing) else text.length
                if (offset in bodyStart..bodyEnd && (closing >= lines.count || offset < lines.start(closing))) {
                    return true
                }
            }
            line = closing + 1
        } else {
            line++
        }
    }
    return false
}

private fun mapStepSpansIn(block: NoteeEditorMapBlock): List<NoteeEditorMapStepSpan> {
    val body = block.text
    val bodyRange = mapBodyRangeOf(body) ?: return emptyList()
    val lineRanges = ArrayList<IntRange>()
    var pos = bodyRange.first
    while (pos < bodyRange.last) {
        var lineEnd = pos
        while (lineEnd < bodyRange.last && !isNoteeLineEnd(body, lineEnd)) lineEnd++
        lineRanges += pos..lineEnd
        pos = advancePastNewline(body, lineEnd, bodyRange.last)
    }

    val spans = ArrayList<NoteeEditorMapStepSpan>()
    var idx = 0
    while (idx < lineRanges.size) {
        val lr = lineRanges[idx]
        val lineText = body.substring(lr.first, lr.last)
        if (lineText.isBlank() || isMapIndentedLine(lineText)) {
            idx++
            continue
        }
        val stepStart = lr.first
        var stepEnd = lr.last
        val headerIdx = idx
        idx++
        if ('|' !in lineText) {
            while (idx < lineRanges.size) {
                val child = lineRanges[idx]
                val childText = body.substring(child.first, child.last)
                if (!isMapIndentedLine(childText)) break
                if (childText.isNotBlank()) stepEnd = child.last
                idx++
            }
        }
        spans += NoteeEditorMapStepSpan(
            headerBodyLine = headerIdx,
            start = block.start + stepStart,
            end = block.start + stepEnd,
        )
    }
    return spans
}

private fun findExistingFieldValueOffset(stepText: String, key: String): Int? {
    var pos = 0
    while (pos < stepText.length) {
        val lineEnd = stepText.indexOf('\n', pos).let { if (it < 0) stepText.length else it }
        val cleanEnd = if (lineEnd > pos && stepText[lineEnd - 1] == '\r') lineEnd - 1 else lineEnd
        val line = stepText.substring(pos, cleanEnd)
        if (isMapIndentedLine(line)) {
            val trimmed = line.trimStart()
            val colon = trimmed.indexOf(':')
            if (colon > 0 && trimmed.substring(0, colon).trim().equals(key, ignoreCase = true)) {
                return cleanEnd
            }
        }
        pos = lineEnd + 1
    }
    return null
}

private fun advancePastNewline(text: String, pos: Int, limit: Int): Int = when {
    pos + 1 < limit && text[pos] == '\r' && text[pos + 1] == '\n' -> pos + 2
    pos < limit && (text[pos] == '\n' || text[pos] == '\r') -> pos + 1
    else -> pos
}
