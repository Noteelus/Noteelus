package com.melanoxy.noteelus.core.notee

import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_DEFAULT_HEIGHT_DP
import com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_MAX_HEIGHT_DP
import com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_MIN_HEIGHT_DP
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardJsonCodec
import kotlin.math.roundToInt

const val NOTEE_BOARD_INLINE_KIND = "board"
const val NOTEE_BOARD_STANDALONE_KIND = "board-canvas"
val NOTEE_BOARD_FENCES = setOf(NOTEE_BOARD_INLINE_KIND, NOTEE_BOARD_STANDALONE_KIND)
val NOTEE_BOARD_HEIGHTS = WHITEBOARD_MIN_HEIGHT_DP..WHITEBOARD_MAX_HEIGHT_DP

private val BOARD_STORED_FILE_RE = Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\.noteeboard$""")
private val BOARD_IMAGE_LINE_RE = Regex("""^!\[([^\]]*)\]\(([^)\s]+)\)$""")
private val BOARD_NOTE_CARD_LINE_RE = Regex("""^@note\[([^\]]*)\]\(([0-9a-fA-F-]{36})\)$""")
private val BOARD_TEXT_INDEX_LINE_RE = Regex("""^\[([^\]]+)\]\s*(.+)$""")

fun noteeBoardKindOf(language: String): String? = when (language.lowercase()) {
    NOTEE_BOARD_INLINE_KIND -> NOTEE_BOARD_INLINE_KIND
    NOTEE_BOARD_STANDALONE_KIND -> NOTEE_BOARD_STANDALONE_KIND
    else -> null
}

fun noteeBoardTitleOf(fenceTitle: String): String = fenceTitle.withoutNoteeSettings()

fun isStandaloneWhiteboardNote(content: String): Boolean {
    if ("```$NOTEE_BOARD_STANDALONE_KIND" !in content.lowercase()) return false
    val nonBlank = parseNoteeBlocksUnprobed(content).filterNot { it is NoteeBlock.Blank }
    val only = nonBlank.singleOrNull() as? NoteeBlock.Code ?: return false
    return only.language.equals(NOTEE_BOARD_STANDALONE_KIND, ignoreCase = true)
}

data class NoteeBoardSpec(
    val isStandalone: Boolean,
    val title: String,
    val storedFileName: String?,
    val linkedNoteUuid: String?,
    val heightDp: Int,
    val widthFraction: Float?,
    val align: NoteePictureAlign?,
    val imageEmbeds: List<Pair<String, String>>,
    val noteCardRefs: List<Pair<String, String>>,
    val textIndex: List<Pair<String, String>>,
)

fun parseNoteeBoardFence(codeBlock: NoteeBlock.Code): NoteeBoardSpec {
    val isStandalone = codeBlock.language.equals(NOTEE_BOARD_STANDALONE_KIND, ignoreCase = true)
    val title = noteeBoardTitleOf(codeBlock.title)
    val attrs = readBoardAttributes(codeBlock.title)
    val storedFile = attrs?.valueOf("file")?.text?.trimNoteeSpaces()
        ?.takeIf { BOARD_STORED_FILE_RE.matches(it) }
        ?.lowercase()
    val linkedNote = attrs?.valueOf("note")?.text?.trimNoteeSpaces()
        ?.takeIf { isNoteeUuid(it) }
        ?.lowercase()
    val heightDp = attrs?.valueOf("h")?.text?.toDoubleOrNull()?.takeIf { it.isFinite() }
        ?.roundToInt()?.coerceIn(NOTEE_BOARD_HEIGHTS)
        ?: attrs?.valueOf("height")?.text?.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?.roundToInt()?.coerceIn(NOTEE_BOARD_HEIGHTS)
        ?: WHITEBOARD_DEFAULT_HEIGHT_DP
    val widthFraction = attrs?.valueOf("w")?.text?.let { raw ->
        val num = raw.removeSuffix("%").toFloatOrNull()
        if (num != null && num in 30f..100f) num / 100f else null
    }
    val align = attrs?.valueOf("align")?.text?.let { raw ->
        NoteePictureAlign.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }

    val imageEmbeds = mutableListOf<Pair<String, String>>()
    val noteCardRefs = mutableListOf<Pair<String, String>>()
    val textIndex = mutableListOf<Pair<String, String>>()

    for (rawLine in codeBlock.code.lineSequence()) {
        val trimmed = rawLine.trim()
        if (!trimmed.startsWith("- ") && !trimmed.startsWith("* ")) continue
        val body = trimmed.substring(2).trim()
        val imgMatch = BOARD_IMAGE_LINE_RE.matchEntire(body)
        if (imgMatch != null) {
            val alt = imgMatch.groupValues[1]
            val dest = imgMatch.groupValues[2]
            if (STORED_NAME.matches(dest)) {
                imageEmbeds += dest to alt
            }
            continue
        }
        val noteMatch = BOARD_NOTE_CARD_LINE_RE.matchEntire(body)
        if (noteMatch != null) {
            val cardTitle = noteMatch.groupValues[1]
            val cardUuid = noteMatch.groupValues[2].lowercase()
            noteCardRefs += cardUuid to cardTitle
            if (cardTitle.isNotBlank()) {
                textIndex += "note:$cardUuid" to cardTitle
            }
            continue
        }
        val idxMatch = BOARD_TEXT_INDEX_LINE_RE.matchEntire(body)
        if (idxMatch != null) {
            val elemId = idxMatch.groupValues[1]
            val text = idxMatch.groupValues[2].trim()
            if (text.isNotEmpty()) {
                textIndex += elemId to text
            }
        }
    }

    return NoteeBoardSpec(
        isStandalone = isStandalone,
        title = title,
        storedFileName = storedFile,
        linkedNoteUuid = linkedNote,
        heightDp = heightDp,
        widthFraction = widthFraction,
        align = align,
        imageEmbeds = imageEmbeds,
        noteCardRefs = noteCardRefs,
        textIndex = textIndex,
    )
}

fun formatNoteeBoardFence(
    isStandalone: Boolean,
    title: String,
    storedFileName: String?,
    linkedNoteUuid: String?,
    heightDp: Int? = null,
    widthFraction: Float? = null,
    align: NoteePictureAlign? = null,
    doc: WhiteboardDocument? = null,
    newline: String = "\n",
): String = buildString {
    val lang = if (isStandalone) NOTEE_BOARD_STANDALONE_KIND else NOTEE_BOARD_INLINE_KIND
    append("```").append(lang)
    val cleanTitle = title.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace('`', ' ').trim()
    if (!isStandalone && cleanTitle.isNotEmpty()) {
        append(' ').append(cleanTitle)
    }
    val attrs = mutableListOf<String>()
    if (linkedNoteUuid != null) {
        attrs += "note=${linkedNoteUuid.lowercase()}"
    } else if (storedFileName != null) {
        attrs += "file=${storedFileName.lowercase()}"
    }
    if (!isStandalone) {
        val h = (heightDp ?: WHITEBOARD_DEFAULT_HEIGHT_DP).coerceIn(NOTEE_BOARD_HEIGHTS)
        if (h != WHITEBOARD_DEFAULT_HEIGHT_DP || heightDp != null) {
            attrs += "h=$h"
        }
        widthFraction?.let { wf ->
            val pct = (wf * 100f).roundToInt().coerceIn(30, 100)
            if (pct < 100) attrs += "w=$pct%"
        }
        align?.let { attrs += "align=${it.name.lowercase()}" }
    }
    if (attrs.isNotEmpty()) {
        append(" {").append(attrs.joinToString(" ")).append('}')
    }
    append(newline)
    if (doc != null) {
        for ((imgName, caption) in WhiteboardJsonCodec.extractStoredImageNames(doc)) {
            val safeAlt = sanitizeMarkdownBrackets(caption)
            append("- ![").append(safeAlt).append("](").append(imgName).append(')').append(newline)
        }
        for ((noteUuid, cardTitle) in WhiteboardJsonCodec.extractNoteCardRefs(doc)) {
            val safeTitle = sanitizeMarkdownBrackets(cardTitle)
            append("- @note[").append(safeTitle).append("](").append(noteUuid).append(')').append(newline)
        }
        for ((elemId, text) in WhiteboardJsonCodec.extractSearchIndexEntries(doc)) {
            val safeId = elemId.replace(']', '_').replace('[', '_')
            append("- [").append(safeId).append("] ").append(text).append(newline)
        }
    }
    append("```")
}

private fun sanitizeMarkdownBrackets(raw: String): String =
    raw.replace('[', '(').replace(']', ')').replace('\r', ' ').replace('\n', ' ').trim()

fun noteeBoardAttachmentNamesOf(content: String): Set<String> {
    if ("```" !in content || "board" !in content.lowercase()) return emptySet()
    val names = mutableSetOf<String>()
    for (block in parseNoteeBlocksUnprobed(content)) {
        collectBoardAttachments(block, names)
    }
    return names
}

/**
 * Returns every attachment referenced by `board` / `board-canvas` fences in [content] along with
 * its human-readable label (the board title for the `.noteeboard` file, and each image's caption).
 */
fun noteeBoardAttachmentsWithLegendsOf(content: String, includeBoardFiles: Boolean = true): List<Pair<String, String>> {
    if ("```" !in content || "board" !in content.lowercase()) return emptyList()
    val out = mutableListOf<Pair<String, String>>()
    for (block in parseNoteeBlocksUnprobed(content)) {
        collectBoardAttachmentsWithLegends(block, includeBoardFiles, out)
    }
    return out
}

private fun collectBoardAttachments(block: NoteeBlock, out: MutableSet<String>) {
    when (block) {
        is NoteeBlock.Code -> if (noteeBoardKindOf(block.language) != null) {
            val spec = parseNoteeBoardFence(block)
            spec.storedFileName?.let { out += it }
            spec.imageEmbeds.forEach { (stored, _) -> out += stored }
        }
        is NoteeBlock.Container -> block.blocks.forEach { collectBoardAttachments(it, out) }
        else -> {}
    }
}

private fun collectBoardAttachmentsWithLegends(
    block: NoteeBlock,
    includeBoardFiles: Boolean,
    out: MutableList<Pair<String, String>>,
) {
    when (block) {
        is NoteeBlock.Code -> if (noteeBoardKindOf(block.language) != null) {
            val spec = parseNoteeBoardFence(block)
            if (includeBoardFiles) {
                spec.storedFileName?.let { out += it to spec.title }
            }
            spec.imageEmbeds.forEach { (stored, alt) -> out += stored to alt }
        }
        is NoteeBlock.Container -> block.blocks.forEach { collectBoardAttachmentsWithLegends(it, includeBoardFiles, out) }
        else -> {}
    }
}

fun noteeBoardNoteCardUuidsOf(content: String): Set<String> {
    if ("```board" !in content.lowercase()) return emptySet()
    val uuids = LinkedHashSet<String>()
    for (block in parseNoteeBlocksUnprobed(content)) {
        collectBoardNoteUuids(block, uuids)
    }
    return uuids
}

private fun collectBoardNoteUuids(block: NoteeBlock, out: MutableSet<String>) {
    when (block) {
        is NoteeBlock.Code -> if (noteeBoardKindOf(block.language) != null) {
            val spec = parseNoteeBoardFence(block)
            spec.linkedNoteUuid?.let { out += it }
            spec.noteCardRefs.forEach { (uuid, _) -> out += uuid }
        }
        is NoteeBlock.Container -> block.blocks.forEach { collectBoardNoteUuids(it, out) }
        else -> {}
    }
}

/**
 * Extracts the canvas element ID if [offset] in [content] falls on a whiteboard mirror line `- [elemId] text`.
 */
fun noteeBoardElementIdAtOffset(content: String, offset: Int): String? {
    if (offset < 0 || offset > content.length) return null
    val lineStart = content.lastIndexOf('\n', (offset - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
    val rawEnd = content.indexOf('\n', lineStart).let { if (it < 0) content.length else it }
    val line = content.substring(lineStart, rawEnd).removeSuffix("\r").trim()
    val body = when {
        line.startsWith("- ") || line.startsWith("* ") -> line.substring(2).trim()
        else -> return null
    }
    BOARD_TEXT_INDEX_LINE_RE.matchEntire(body)?.let { m ->
        val id = m.groupValues[1]
        return if (id.startsWith("note:")) null else id
    }
    BOARD_NOTE_CARD_LINE_RE.matchEntire(body)?.let { m ->
        return "note:${m.groupValues[2].lowercase()}"
    }
    return null
}

/**
 * Extracts readable text for DeepSearch / Semantic chunking from a whiteboard fence line.
 * Returns null when the line holds only raw metadata with no searchable user text.
 */
fun cleanNoteeBoardBodyLineForSearch(rawLine: String): Pair<String, Int>? {
    val trimmed = rawLine.trim()
    val leading = rawLine.indexOf(trimmed).coerceAtLeast(0)
    if (!trimmed.startsWith("- ") && !trimmed.startsWith("* ")) return null
    val afterBullet = trimmed.substring(2)
    val contentOffsetInLine = leading + 2 + afterBullet.indexOfFirst { !it.isNoteeSpace() }.coerceAtLeast(0)
    val body = afterBullet.trim()
    BOARD_TEXT_INDEX_LINE_RE.matchEntire(body)?.let { m ->
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) return null
        val textStartInBody = body.indexOf(']') + 1
        val spacesAfter = body.substring(textStartInBody).indexOfFirst { !it.isNoteeSpace() }.coerceAtLeast(0)
        return text to (contentOffsetInLine + textStartInBody + spacesAfter)
    }
    BOARD_NOTE_CARD_LINE_RE.matchEntire(body)?.let { m ->
        val title = m.groupValues[1].trim()
        if (title.isEmpty()) return null
        return title to (contentOffsetInLine + body.indexOf('[') + 1)
    }
    BOARD_IMAGE_LINE_RE.matchEntire(body)?.let { m ->
        val alt = m.groupValues[1].trim()
        if (alt.isEmpty()) return null
        return alt to (contentOffsetInLine + body.indexOf('[') + 1)
    }
    return null
}

/**
 * Rewrites `file=<storedName>` on a board fence header or `- ![alt](storedName)` inside its body during ZIP export.
 */
fun rewriteBoardFenceLineStoredNames(line: String, rewrites: Map<String, String>): String {
    if (rewrites.isEmpty()) return line
    var updated = line
    val trimmed = updated.trimStart { it.isNoteeSpace() }
    if (trimmed.startsWith("```")) {
        for ((oldName, newName) in rewrites) {
            val needle = "file=$oldName"
            val idx = updated.indexOf(needle, ignoreCase = true)
            if (idx >= 0) {
                updated = updated.replaceRange(idx, idx + needle.length, "file=$newName")
            }
        }
        return updated
    }
    val imgMatch = BOARD_IMAGE_LINE_RE.matchEntire(trimmed.removePrefix("- ").removePrefix("* ").trim())
    if (imgMatch != null) {
        val dest = imgMatch.groupValues[2]
        val replacement = rewrites[dest] ?: return updated
        val idx = updated.indexOf("]($dest)")
        if (idx >= 0) {
            return updated.replaceRange(idx + 2, idx + 2 + dest.length, replacement)
        }
    }
    return updated
}

// ---- FENCE WRITERS FOR PANE / EDITOR ----

fun noteeBoardTitleWrite(fenceBlock: String, typed: String): List<NoteeEdit>? {
    val line = firstLineOf(fenceBlock)
    val wordEnd = fenceWordEnd(line) ?: return null
    val open = line.lastIndexOf('{').takeIf { it > wordEnd && isNoteeAttributes(line, it, line.trimEnd().length) }
    val titleEnd = open?.let {
        var e = it
        while (e > wordEnd && line[e - 1].isNoteeSpace()) e--
        e
    } ?: line.trimEnd().length
    val title = typed.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').replace('`', ' ').trimNoteeSpaces()
    val current = line.substring(wordEnd, titleEnd).trimNoteeSpaces()
    if (title == current) return null
    return listOf(NoteeEdit(wordEnd, titleEnd, if (title.isEmpty()) "" else " $title"))
}

fun noteeBoardHeightWrite(fenceBlock: String, height: Int): List<NoteeEdit>? {
    if (height !in NOTEE_BOARD_HEIGHTS) return null
    return boardSettingWrite(fenceBlock, "h", height.toString())
}

fun noteeBoardWidthWrite(fenceBlock: String, widthPct: Int?): List<NoteeEdit>? {
    if (widthPct == null || widthPct >= 100) return boardSettingRemove(fenceBlock, "w")
    return boardSettingWrite(fenceBlock, "w", "${widthPct.coerceIn(30, 100)}%")
}

fun noteeBoardAlignWrite(fenceBlock: String, align: NoteePictureAlign?): List<NoteeEdit>? {
    if (align == null) return boardSettingRemove(fenceBlock, "align")
    return boardSettingWrite(fenceBlock, "align", align.name.lowercase())
}

fun noteeBoardRewriteBlock(
    fenceBlock: String,
    isStandalone: Boolean,
    title: String,
    storedFileName: String?,
    linkedNoteUuid: String?,
    heightDp: Int?,
    widthFraction: Float?,
    align: NoteePictureAlign?,
    doc: WhiteboardDocument?,
): List<NoteeEdit> {
    val nl = if ("\r\n" in fenceBlock) "\r\n" else "\n"
    val replacement = formatNoteeBoardFence(
        isStandalone = isStandalone,
        title = title,
        storedFileName = storedFileName,
        linkedNoteUuid = linkedNoteUuid,
        heightDp = heightDp,
        widthFraction = widthFraction,
        align = align,
        doc = doc,
        newline = nl,
    )
    if (replacement == fenceBlock) return emptyList()
    return listOf(NoteeEdit(0, fenceBlock.length, replacement))
}

private fun boardSettingWrite(fenceBlock: String, name: String, value: String): List<NoteeEdit>? {
    val line = firstLineOf(fenceBlock)
    val wordEnd = fenceWordEnd(line) ?: return null
    var contentEnd = line.length
    while (contentEnd > wordEnd && line[contentEnd - 1].isNoteeSpace()) contentEnd--
    val open = line.lastIndexOf('{', contentEnd - 1).takeIf { it > wordEnd && isNoteeAttributes(line, it, contentEnd) }
    val attrs = open?.let { readNoteeAttributes(line, it, contentEnd) }
    val existing = attrs?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value
    if (existing?.typed == value) return null
    val edit = when {
        existing != null -> NoteeEdit(existing.start, existing.end, value)
        open != null -> {
            val close = contentEnd - 1
            val needSpace = line[close - 1] != '{' && !line[close - 1].isNoteeSpace()
            NoteeEdit(close, close, (if (needSpace) " " else "") + "$name=$value")
        }
        else -> NoteeEdit(contentEnd, contentEnd, " {$name=$value}")
    }
    return listOf(edit)
}

private fun boardSettingRemove(fenceBlock: String, name: String): List<NoteeEdit>? {
    val line = firstLineOf(fenceBlock)
    val wordEnd = fenceWordEnd(line) ?: return null
    var contentEnd = line.length
    while (contentEnd > wordEnd && line[contentEnd - 1].isNoteeSpace()) contentEnd--
    val open = line.lastIndexOf('{', contentEnd - 1).takeIf { it > wordEnd && isNoteeAttributes(line, it, contentEnd) } ?: return null
    val attrs = readNoteeAttributes(line, open, contentEnd) ?: return null
    val target = attrs.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return null
    val attrEnd = target.value?.end ?: (target.start + target.name.length)
    val close = contentEnd - 1
    var titleEnd = open
    while (titleEnd > wordEnd && line[titleEnd - 1].isNoteeSpace()) titleEnd--
    val edit = if (attrs.size == 1) {
        NoteeEdit(titleEnd, contentEnd, "")
    } else {
        var afterSpaces = attrEnd
        while (afterSpaces < close && line[afterSpaces].isNoteeSpace()) afterSpaces++
        if (afterSpaces < close) {
            NoteeEdit(target.start, afterSpaces, "")
        } else {
            var beforeSpaces = target.start
            while (beforeSpaces > open + 1 && line[beforeSpaces - 1].isNoteeSpace()) beforeSpaces--
            NoteeEdit(beforeSpaces, attrEnd, "")
        }
    }
    return listOf(edit)
}

private fun firstLineOf(block: String): String {
    var end = 0
    while (!isNoteeLineEnd(block, end)) end++
    return block.substring(0, end)
}

private fun fenceWordEnd(line: String): Int? {
    var wordStart = 0
    while (wordStart < line.length && line[wordStart] == '`') wordStart++
    if (wordStart < 3 || '`' in line.substring(wordStart)) return null
    while (wordStart < line.length && line[wordStart].isNoteeSpace()) wordStart++
    var wordEnd = wordStart
    while (wordEnd < line.length && !line[wordEnd].isNoteeSpace()) wordEnd++
    if (noteeBoardKindOf(line.substring(wordStart, wordEnd)) == null) return null
    return wordEnd
}

private fun readBoardAttributes(fenceTitle: String): List<NoteeAttribute>? {
    val open = fenceTitle.lastIndexOf('{')
    if (open < 0 || !isNoteeAttributes(fenceTitle, open, fenceTitle.length)) return null
    return readNoteeAttributes(fenceTitle, open, fenceTitle.length)
}

private fun List<NoteeAttribute>.valueOf(name: String): NoteeValue? =
    firstOrNull { it.value != null && it.name.equals(name, ignoreCase = true) }?.value
