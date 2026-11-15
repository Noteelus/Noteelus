package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.notee.ASCII_PUNCTUATION
import com.melanoxy.noteelus.notee.NoteeBlock
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.notee.NoteeSpan
import com.melanoxy.noteelus.notee.isNoteeSpace
import com.melanoxy.noteelus.notee.noteeEscapedAlt
import com.melanoxy.noteelus.notee.noteeShownStylesOf
import com.melanoxy.noteelus.notee.parseNoteeBlocks
import com.melanoxy.noteelus.notee.parseNoteeInline

internal data class WriteResult(val text: String, val losses: Map<ImportLoss, Int>)

internal const val MAX_NOTE_BYTES = 16 * 1024 * 1024

private const val NOT_IN_A_URI_PATH = "\"<>\\^`{|}[]"

private enum class LineContext {
    ParagraphStart,
    ParagraphContinuation,
    Heading,
    QuoteLine,
    ListItemHead,
    ListItemContinuation,
    TableCell,
}

private enum class WrapFeature {
    Link,
    Colour,
    Highlight,
    Underline,
    Strike,
    Bold,
    Italic,
}

private data class LineRenderResult(
    val text: String,
    val shownText: String,
    val usedPlainFallback: Boolean,
)

internal fun writeImportDocument(
    blocks: List<ImportBlock>,
    embedOf: (index: Int) -> String?,
): WriteResult {
    val losses = LossCounter()
    val renderedBlocks = mutableListOf<String>()
    var totalUtf8Bytes = 0
    var cutShort = false

    fun appendBlock(blockText: String): Boolean {
        if (blockText.isEmpty()) return true
        val separatorBytes = if (renderedBlocks.isEmpty()) 0 else 2 // "\n\n"
        val blockBytes = blockText.encodeToByteArray().size
        if (totalUtf8Bytes + separatorBytes + blockBytes > MAX_NOTE_BYTES) {
            losses.add(ImportLoss.CutShort)
            cutShort = true
            return false
        }
        renderedBlocks += blockText
        totalUtf8Bytes += separatorBytes + blockBytes
        return true
    }

    for (block in blocks) {
        if (cutShort) break
        val expanded = expandBlock(block, embedOf, losses)
        for (part in expanded) {
            if (!appendBlock(part)) break
        }
    }

    return WriteResult(renderedBlocks.joinToString("\n\n"), losses.snapshot())
}

// Expands an internal block into one or more Notee block strings (splitting inline pictures out as embed blocks).
private fun expandBlock(
    block: ImportBlock,
    embedOf: (index: Int) -> String?,
    losses: LossCounter,
): List<String> = when (block) {
    is ImportBlock.Heading -> buildList {
        val level = block.level.coerceIn(1, 6)
        val pictures = mutableListOf<InlinePiece.Picture>()
        val linePieces = mutableListOf<InlinePiece.Text>()
        for (piece in block.content) when (piece) {
            is InlinePiece.Text -> linePieces += if (piece.style.bold) piece.copy(style = piece.style.copy(bold = false)) else piece
            InlinePiece.Break -> linePieces += InlinePiece.Text(" ", pieceBeforeStyle(linePieces))
            is InlinePiece.Picture -> pictures += piece
        }
        val rendered = renderSingleLine(linePieces, LineContext.Heading, trimOuter = true, losses)
        if (rendered.shownText.isNotEmpty()) {
            add("${"#".repeat(level)} ${rendered.text}")
        }
        addEmbedGalleries(pictures, embedOf, this, losses)
    }

    is ImportBlock.Paragraph -> renderParagraphWithEmbeds(block.content, embedOf, losses)

    is ImportBlock.ItemList -> renderItemList(block, embedOf, losses)

    is ImportBlock.Quote -> renderQuote(block, embedOf, losses)

    is ImportBlock.Code -> listOf(renderCodeBlock(block.text))

    is ImportBlock.Table -> renderTable(block, embedOf, losses)

    ImportBlock.Rule -> listOf("---")
}

private fun pieceBeforeStyle(pieces: List<InlinePiece.Text>): TextStyle =
    pieces.lastOrNull()?.style ?: TextStyle()

private fun renderParagraphWithEmbeds(
    content: List<InlinePiece>,
    embedOf: (index: Int) -> String?,
    losses: LossCounter,
): List<String> {
    if (content.none { it is InlinePiece.Picture }) {
        val single = renderParagraphLines(content, losses)
        return if (single.isEmpty()) emptyList() else listOf(single)
    }

    // ReadNoteeEmbeds only accepts lines holding embeds alone, so prose and stored pictures split into separate blocks.
    val out = mutableListOf<String>()
    val textRun = mutableListOf<InlinePiece>()
    val pictureRun = mutableListOf<Pair<InlinePiece.Picture, String>>()

    fun flushText() {
        val trimmed = trimBoundarySpacesAndBreaks(textRun)
        textRun.clear()
        if (trimmed.isNotEmpty()) {
            val p = renderParagraphLines(trimmed, losses)
            if (p.isNotEmpty()) out += p
        }
    }

    fun flushPictures() {
        if (pictureRun.isEmpty()) return
        out += pictureRun.joinToString(" ") { (pic, dest) ->
            val safeAlt = noteeEscapedAlt(pic.alt.replace('\n', ' ').replace('\r', ' ').trim())
            val safeDest = encodeEmbedDestination(dest)
            "![$safeAlt]($safeDest)"
        }
        pictureRun.clear()
    }

    for (piece in content) when (piece) {
        is InlinePiece.Picture -> {
            val dest = embedOf(piece.index)
            if (dest == null) {
                losses.add(ImportLoss.PicturesNotKept)
                continue
            }
            val onlyWhitespaceSoFar = textRun.all {
                it is InlinePiece.Break || (it is InlinePiece.Text && it.text.all { ch -> ch.isNoteeSpace() })
            }
            if (onlyWhitespaceSoFar) {
                textRun.clear()
            } else {
                flushText()
            }
            pictureRun += piece to dest
        }

        else -> {
            if (pictureRun.isNotEmpty()) {
                val ignorable = piece is InlinePiece.Break ||
                    (piece is InlinePiece.Text && piece.text.all { it.isNoteeSpace() })
                if (ignorable) continue
                flushPictures()
            }
            textRun += piece
        }
    }
    flushPictures()
    flushText()
    return out
}

private fun trimBoundarySpacesAndBreaks(pieces: List<InlinePiece>): List<InlinePiece> {
    if (pieces.isEmpty()) return emptyList()
    var start = 0
    while (start < pieces.size && (pieces[start] is InlinePiece.Break ||
            (pieces[start] is InlinePiece.Text && (pieces[start] as InlinePiece.Text).text.all { it.isNoteeSpace() }))
    ) start++
    var end = pieces.size
    while (end > start && (pieces[end - 1] is InlinePiece.Break ||
            (pieces[end - 1] is InlinePiece.Text && (pieces[end - 1] as InlinePiece.Text).text.all { it.isNoteeSpace() }))
    ) end--
    if (start >= end) return emptyList()
    val sliced = pieces.subList(start, end).toMutableList()
    val first = sliced[0]
    if (first is InlinePiece.Text) {
        sliced[0] = first.copy(text = first.text.trimStart { it.isNoteeSpace() })
    }
    val last = sliced[sliced.lastIndex]
    if (last is InlinePiece.Text) {
        sliced[sliced.lastIndex] = last.copy(text = last.text.trimEnd { it.isNoteeSpace() })
    }
    return sliced
}

private fun addEmbedGalleries(
    pictures: List<InlinePiece.Picture>,
    embedOf: (index: Int) -> String?,
    target: MutableList<String>,
    losses: LossCounter,
) {
    if (pictures.isEmpty()) return
    val kept = buildList {
        for (pic in pictures) {
            val dest = embedOf(pic.index)
            if (dest == null) {
                losses.add(ImportLoss.PicturesNotKept)
            } else {
                val safeAlt = noteeEscapedAlt(pic.alt.replace('\n', ' ').replace('\r', ' ').trim())
                val safeDest = encodeEmbedDestination(dest)
                add("![$safeAlt]($safeDest)")
            }
        }
    }
    if (kept.isNotEmpty()) target += kept.joinToString(" ")
}

private fun encodeEmbedDestination(raw: String): String {
    val trimmed = raw.trim()
    val noSpaces = buildString {
        for (ch in trimmed) {
            if (ch.isWhitespace()) {
                ch.toString().encodeToByteArray().forEach { byte ->
                    append('%')
                    append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
                }
            } else {
                append(ch)
            }
        }
    }
    return if (parenthesesPair(noSpaces)) noSpaces else escapeParentheses(noSpaces)
}

private fun renderParagraphLines(
    content: List<InlinePiece>,
    losses: LossCounter,
): String {
    val linesPieces = splitByBreak(content)
    val nonEmptyLines = linesPieces.filter { line -> line.any { it.text.isNotEmpty() } }
    if (nonEmptyLines.isEmpty() || nonEmptyLines.all { line -> line.all { it.text.all { ch -> ch.isNoteeSpace() } } }) {
        return ""
    }
    val outLines = nonEmptyLines.mapIndexed { index, linePieces ->
        val ctx = if (index == 0) LineContext.ParagraphStart else LineContext.ParagraphContinuation
        renderSingleLine(linePieces, ctx, trimOuter = false, losses).text
    }
    // Guard against multi-line table pattern: line 1 having '|' and line 2 looking like a delimiter '|---|'.
    // Plain escaping already escapes all '|' as '\|', so cellsOf never triggers on paragraphs.
    return outLines.joinToString("\n")
}

private fun renderItemList(
    list: ImportBlock.ItemList,
    embedOf: (index: Int) -> String?,
    losses: LossCounter,
): List<String> {
    if (list.items.isEmpty()) return emptyList()
    val extraPictures = mutableListOf<InlinePiece.Picture>()
    val lines = mutableListOf<String>()
    val nextNumberByLevel = HashMap<Int, Int>()
    var previousKind: ItemKind? = null
    var previousLevel = -1

    for (item in list.items) {
        val level = item.level.coerceIn(0, 7)
        if (level < previousLevel) {
            nextNumberByLevel.keys.removeAll { it > level }
        }
        if (item.kind != ItemKind.Numbered) {
            nextNumberByLevel.remove(level)
        } else if (previousKind != ItemKind.Numbered && item.number != null) {
            nextNumberByLevel[level] = item.number
        }
        previousKind = item.kind
        previousLevel = level

        val prefix = when (item.kind) {
            ItemKind.Bullet -> "- "
            ItemKind.Check -> if (item.checked) "- [x] " else "- [ ] "
            ItemKind.Numbered -> {
                val n = (item.number ?: nextNumberByLevel[level] ?: 1).coerceIn(1, 999)
                nextNumberByLevel[level] = if (n >= 999) 1 else n + 1
                "$n. "
            }
        }
        val indent = "  ".repeat(level)

        val itemLinesPieces = mutableListOf<MutableList<InlinePiece.Text>>(mutableListOf())
        for (piece in item.content) when (piece) {
            is InlinePiece.Text -> itemLinesPieces.last() += piece
            InlinePiece.Break -> itemLinesPieces.add(mutableListOf())
            is InlinePiece.Picture -> extraPictures += piece
        }

        val firstRendered = renderSingleLine(
            itemLinesPieces[0],
            LineContext.ListItemHead,
            trimOuter = false,
            losses,
            nonCheckItem = item.kind != ItemKind.Check,
        )
        lines += "$indent$prefix${firstRendered.text}"

        val continuationIndent = "  ".repeat(level + 1)
        for (i in 1 until itemLinesPieces.size) {
            val cont = renderSingleLine(itemLinesPieces[i], LineContext.ListItemContinuation, trimOuter = false, losses)
            if (cont.text.isNotBlank()) {
                lines += "$continuationIndent${cont.text}"
            }
        }
    }

    val out = mutableListOf<String>()
    if (lines.isNotEmpty()) out += lines.joinToString("\n")
    addEmbedGalleries(extraPictures, embedOf, out, losses)
    return out
}

private fun renderQuote(
    quote: ImportBlock.Quote,
    embedOf: (index: Int) -> String?,
    losses: LossCounter,
): List<String> {
    val extraPictures = mutableListOf<InlinePiece.Picture>()
    val renderedParagraphs = mutableListOf<List<String>>()

    for (para in quote.paragraphs) {
        val textOnly = mutableListOf<InlinePiece>()
        for (piece in para) when (piece) {
            is InlinePiece.Picture -> extraPictures += piece
            else -> textOnly += piece
        }
        val strippedItalic = stripStyleIfWhole(
            pieces = textOnly,
            hasStyle = { it.italic },
            clearStyle = { it.copy(italic = false) },
        )
        val linePiecesList = splitByBreak(strippedItalic)
        if (linePiecesList.all { lp -> lp.all { it.text.all { ch -> ch.isNoteeSpace() } } }) continue
        val qLines = linePiecesList.map { lp ->
            val r = renderSingleLine(lp, LineContext.QuoteLine, trimOuter = false, losses)
            "> ${r.text}"
        }
        renderedParagraphs += qLines
    }

    val out = mutableListOf<String>()
    if (renderedParagraphs.isNotEmpty()) {
        val joined = renderedParagraphs.joinToString("\n>\n") { it.joinToString("\n") }
        out += joined
    }
    addEmbedGalleries(extraPictures, embedOf, out, losses)
    return out
}

private fun renderCodeBlock(rawText: String): String {
    val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n').trimEnd('\n')
    val maxRun = maxBacktickRun(normalized)
    val fence = "`".repeat(maxOf(3, maxRun + 1))
    return if (normalized.isEmpty()) "$fence\n$fence" else "$fence\n$normalized\n$fence"
}

private fun maxBacktickRun(text: String): Int {
    var max = 0
    var current = 0
    for (ch in text) {
        if (ch == '`') {
            current++
            if (current > max) max = current
        } else {
            current = 0
        }
    }
    return max
}

private fun renderTable(
    table: ImportBlock.Table,
    embedOf: (index: Int) -> String?,
    losses: LossCounter,
): List<String> {
    if (table.rows.isEmpty()) return emptyList()
    val colCount = maxOf(table.alignments.size, table.rows.maxOfOrNull { it.size } ?: 0)
    if (colCount == 0) return emptyList()

    val extraPictures = mutableListOf<InlinePiece.Picture>()

    fun renderCell(cellPieces: List<InlinePiece>, isHeader: Boolean): String {
        val linePieces = mutableListOf<InlinePiece.Text>()
        for (piece in cellPieces) when (piece) {
            is InlinePiece.Text -> linePieces += piece
            InlinePiece.Break -> linePieces += InlinePiece.Text(" ", pieceBeforeStyle(linePieces))
            is InlinePiece.Picture -> extraPictures += piece
        }
        val normalized = if (isHeader) {
            stripTextStyleIfWhole(
                pieces = linePieces,
                hasStyle = { it.bold },
                clearStyle = { it.copy(bold = false) },
            )
        } else {
            linePieces
        }
        return renderSingleLine(normalized, LineContext.TableCell, trimOuter = true, losses).text
    }

    val headerRow = (0 until colCount).map { col ->
        renderCell(table.rows[0].getOrElse(col) { emptyList() }, isHeader = true)
    }
    val delimiterRow = (0 until colCount).map { col ->
        when (table.alignments.getOrElse(col) { TableAlignment.None }) {
            TableAlignment.None -> "---"
            TableAlignment.Left -> ":---"
            TableAlignment.Center -> ":---:"
            TableAlignment.Right -> "---:"
        }
    }
    val bodyRows = table.rows.drop(1).map { row ->
        (0 until colCount).map { col ->
            renderCell(row.getOrElse(col) { emptyList() }, isHeader = false)
        }
    }

    val tableLines = buildList {
        add(formatTableRow(headerRow))
        add(formatTableRow(delimiterRow))
        bodyRows.forEach { add(formatTableRow(it)) }
    }
    val out = mutableListOf<String>()
    out += tableLines.joinToString("\n")
    addEmbedGalleries(extraPictures, embedOf, out, losses)
    return out
}

private inline fun stripStyleIfWhole(
    pieces: List<InlinePiece>,
    hasStyle: (TextStyle) -> Boolean,
    clearStyle: (TextStyle) -> TextStyle,
): List<InlinePiece> {
    val nonSpaceTexts = pieces.filterIsInstance<InlinePiece.Text>().filter { p -> p.text.any { !it.isNoteeSpace() } }
    if (nonSpaceTexts.isEmpty() || !nonSpaceTexts.all { hasStyle(it.style) }) return pieces
    return pieces.map { piece ->
        if (piece is InlinePiece.Text && hasStyle(piece.style)) piece.copy(style = clearStyle(piece.style)) else piece
    }
}

private inline fun stripTextStyleIfWhole(
    pieces: List<InlinePiece.Text>,
    hasStyle: (TextStyle) -> Boolean,
    clearStyle: (TextStyle) -> TextStyle,
): List<InlinePiece.Text> {
    val nonSpaceTexts = pieces.filter { p -> p.text.any { !it.isNoteeSpace() } }
    if (nonSpaceTexts.isEmpty() || !nonSpaceTexts.all { hasStyle(it.style) }) return pieces
    return pieces.map { piece ->
        if (hasStyle(piece.style)) piece.copy(style = clearStyle(piece.style)) else piece
    }
}

private fun formatTableRow(cells: List<String>): String =
    cells.joinToString(" | ", prefix = "| ", postfix = " |")

private fun splitByBreak(pieces: List<InlinePiece>): List<List<InlinePiece.Text>> {
    val lines = mutableListOf<MutableList<InlinePiece.Text>>(mutableListOf())
    for (piece in pieces) when (piece) {
        is InlinePiece.Text -> lines.last() += piece
        InlinePiece.Break -> lines.add(mutableListOf())
        is InlinePiece.Picture -> Unit
    }
    return lines
}

// Normalizes one single-line inline sequence, tries styled output verified by parseNoteeInline, and falls back to plain if needed.
private fun renderSingleLine(
    rawRuns: List<InlinePiece.Text>,
    context: LineContext,
    trimOuter: Boolean,
    losses: LossCounter,
    nonCheckItem: Boolean = false,
): LineRenderResult {
    val prepared = normalizeLineRuns(rawRuns, trimOuter, losses)
    if (prepared.isEmpty()) return LineRenderResult("", "", usedPlainFallback = false)

    val expectedText = prepared.joinToString("") { it.text }
    val expectedStyles = buildExpectedStyles(prepared)

    val candidate = renderStyledCandidate(prepared, context, nonCheckItem)
    if (passesLineGuard(candidate, expectedText, expectedStyles, context, nonCheckItem)) {
        return LineRenderResult(candidate, expectedText, usedPlainFallback = false)
    }

    // Guard fallback: rewrite the line plain-escaped so shown words always match the source document.
    if (expectedStyles.any { it.isNotEmpty() }) {
        losses.add(ImportLoss.StylesNotKept)
    }
    val plainFallback = renderPlainEscapedLine(expectedText, context, nonCheckItem)
    return LineRenderResult(plainFallback, expectedText, usedPlainFallback = true)
}

private fun normalizeLineRuns(
    rawRuns: List<InlinePiece.Text>,
    trimOuter: Boolean,
    losses: LossCounter,
): List<InlinePiece.Text> {
    if (rawRuns.isEmpty()) return emptyList()
    val preMerged = mutableListOf<InlinePiece.Text>()
    var lastUnsupportedLink: String? = null
    for (run in rawRuns) {
        val rawText = run.text.replace('\r', ' ').replace('\n', ' ')
        var style = run.style
        val rawLink = style.link
        if (rawLink != null) {
            // Strip a link's own underline and colour before deciding whether the destination stays.
            style = style.copy(underline = false, colour = null)
            val trimmedLink = rawLink.trim()
            if (isSupportedWebUrl(trimmedLink)) {
                style = style.copy(link = trimmedLink)
                lastUnsupportedLink = null
            } else {
                if (trimmedLink.isNotEmpty() && !trimmedLink.startsWith("#") && trimmedLink != lastUnsupportedLink) {
                    losses.add(ImportLoss.LinksNotKept)
                    lastUnsupportedLink = trimmedLink
                }
                style = style.copy(link = null)
            }
        } else {
            lastUnsupportedLink = null
        }
        val text = if (rawText.isEmpty() && style.link != null) style.link else rawText
        if (text.isEmpty()) continue
        preMerged += InlinePiece.Text(text, style)
    }

    // Merge equal-styled adjacent pieces before splitting outer whitespace around style marks.
    val consolidated = mergeAdjacentEqualRuns(preMerged)
    val expanded = mutableListOf<InlinePiece.Text>()
    for (run in consolidated) {
        val text = run.text
        val style = run.style
        if (style.isPlain) {
            expanded += run
        } else {
            // Move edge spaces outside marks so emphasis rules work naturally around neighbours.
            var start = 0
            while (start < text.length && text[start].isNoteeSpace()) start++
            var end = text.length
            while (end > start && text[end - 1].isNoteeSpace()) end--
            if (start == end) {
                expanded += InlinePiece.Text(text, TextStyle())
            } else {
                if (start > 0) expanded += InlinePiece.Text(text.substring(0, start), TextStyle())
                expanded += InlinePiece.Text(text.substring(start, end), style)
                if (end < text.length) expanded += InlinePiece.Text(text.substring(end), TextStyle())
            }
        }
    }

    val collapsed = collapseLineWhitespace(mergeAdjacentEqualRuns(expanded))
    val merged = mergeAdjacentEqualRuns(collapsed)
    return if (trimOuter) trimOuterRuns(merged) else merged
}

private fun collapseLineWhitespace(runs: List<InlinePiece.Text>): List<InlinePiece.Text> {
    val out = mutableListOf<InlinePiece.Text>()
    var prevEndedWithSpace = false
    for (run in runs) {
        if (run.style.code) {
            out += run
            prevEndedWithSpace = false
            continue
        }
        val sb = StringBuilder(run.text.length)
        for (ch in run.text) {
            if (ch == ' ' || ch == '\t') {
                if (!prevEndedWithSpace) {
                    sb.append(' ')
                    prevEndedWithSpace = true
                }
            } else {
                sb.append(ch)
                prevEndedWithSpace = false
            }
        }
        if (sb.isNotEmpty()) {
            out += run.copy(text = sb.toString())
        }
    }
    return out
}

private fun mergeAdjacentEqualRuns(runs: List<InlinePiece.Text>): List<InlinePiece.Text> {
    if (runs.isEmpty()) return emptyList()
    val merged = mutableListOf<InlinePiece.Text>()
    for (run in runs) {
        val prev = merged.lastOrNull()
        if (prev != null && prev.style == run.style) {
            merged[merged.lastIndex] = prev.copy(text = prev.text + run.text)
        } else {
            merged += run
        }
    }
    return merged
}

private fun trimOuterRuns(runs: List<InlinePiece.Text>): List<InlinePiece.Text> {
    if (runs.isEmpty()) return emptyList()
    val copy = runs.toMutableList()
    while (copy.isNotEmpty()) {
        val first = copy[0]
        val trimmed = first.text.trimStart { it.isNoteeSpace() }
        if (trimmed.isEmpty()) {
            copy.removeAt(0)
        } else {
            if (trimmed.length != first.text.length) copy[0] = first.copy(text = trimmed)
            break
        }
    }
    while (copy.isNotEmpty()) {
        val last = copy.last()
        val trimmed = last.text.trimEnd { it.isNoteeSpace() }
        if (trimmed.isEmpty()) {
            copy.removeAt(copy.lastIndex)
        } else {
            if (trimmed.length != last.text.length) copy[copy.lastIndex] = last.copy(text = trimmed)
            break
        }
    }
    return copy
}

private fun isSupportedWebUrl(url: String): Boolean {
    val trimmed = url.trim()
    val scheme = listOf("https://", "http://").firstOrNull { trimmed.startsWith(it, ignoreCase = true) } ?: return false
    return trimmed.length > scheme.length && trimmed.none { it == '\n' || it == '\r' }
}

private fun encodeLinkDestination(rawUrl: String): String {
    val url = rawUrl.trim()
    val encoded = buildString {
        for (ch in url) when {
            ch in NOT_IN_A_URI_PATH -> {
                append('%')
                append(ch.code.toString(16).uppercase().padStart(2, '0'))
            }

            ch.isWhitespace() -> ch.toString().encodeToByteArray().forEach { byte ->
                append('%')
                append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }

            else -> append(ch)
        }
    }
    return if (parenthesesPair(encoded)) encoded else escapeParentheses(encoded)
}

private fun expectedNormalizedUrl(rawUrl: String): String {
    val url = rawUrl.trim()
    val hostStart = url.indexOf("://") + 3
    val pathStart = url.indexOfAny(charArrayOf('/', '?', '#'), hostStart).takeIf { it >= 0 } ?: url.length
    return buildString {
        append(url.substring(0, hostStart).lowercase())
        append(url, hostStart, pathStart)
        for (ch in url.substring(pathStart)) when {
            ch in NOT_IN_A_URI_PATH -> {
                append('%')
                append(ch.code.toString(16).uppercase().padStart(2, '0'))
            }

            ch.isWhitespace() -> ch.toString().encodeToByteArray().forEach { byte ->
                append('%')
                append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }

            else -> append(ch)
        }
    }
}

private fun parenthesesPair(s: String): Boolean {
    var depth = 0
    for (ch in s) {
        if (ch == '(') depth++
        if (ch == ')' && --depth < 0) return false
    }
    return depth == 0
}

private fun escapeParentheses(s: String): String = buildString {
    for (ch in s) {
        if (ch == '(' || ch == ')') append('\\')
        append(ch)
    }
}

private fun buildExpectedStyles(runs: List<InlinePiece.Text>): List<Set<Any>> {
    val styles = mutableListOf<Set<Any>>()
    for (run in runs) {
        val set = HashSet<Any>()
        val st = run.style
        if (st.bold) set += NoteeSpan.Bold::class
        if (st.italic) set += NoteeSpan.Italic::class
        if (st.strike) set += NoteeSpan.Strike::class
        if (st.underline) set += NoteeSpan.Underline::class
        if (st.highlight) set += NoteeSpan.Highlight::class
        if (st.code) set += NoteeSpan.Code::class
        if (st.colour != null) set += st.colour
        if (st.link != null) set += "link " + expectedNormalizedUrl(st.link)
        val frozen = if (set.isEmpty()) emptySet() else set.toSet()
        repeat(run.text.length) { styles += frozen }
    }
    return styles
}

private fun renderStyledCandidate(
    runs: List<InlinePiece.Text>,
    context: LineContext,
    nonCheckItem: Boolean,
): String {
    val inTableCell = context == LineContext.TableCell
    val sb = StringBuilder()
    renderWrappedSlice(runs, 0, runs.size, WrapFeature.Link, inTableCell, sb)
    val raw = sb.toString()
    return applyLineStartEscapes(raw, runs.firstOrNull()?.style?.isPlain == true, context, nonCheckItem)
}

private fun hasFeature(style: TextStyle, feature: WrapFeature): Boolean = when (feature) {
    WrapFeature.Link -> style.link != null
    WrapFeature.Colour -> style.colour != null
    WrapFeature.Highlight -> style.highlight
    WrapFeature.Underline -> style.underline
    WrapFeature.Strike -> style.strike
    WrapFeature.Bold -> style.bold
    WrapFeature.Italic -> style.italic
}

private fun featureKey(style: TextStyle, feature: WrapFeature): Any? = when (feature) {
    WrapFeature.Link -> style.link
    WrapFeature.Colour -> style.colour
    WrapFeature.Highlight -> if (style.highlight) true else null
    WrapFeature.Underline -> if (style.underline) true else null
    WrapFeature.Strike -> if (style.strike) true else null
    WrapFeature.Bold -> if (style.bold) true else null
    WrapFeature.Italic -> if (style.italic) true else null
}

private fun renderWrappedSlice(
    runs: List<InlinePiece.Text>,
    from: Int,
    to: Int,
    feature: WrapFeature?,
    inTableCell: Boolean,
    out: StringBuilder,
) {
    if (from >= to) return
    if (feature == null) {
        for (i in from until to) {
            val run = runs[i]
            if (run.style.code) {
                out.append(renderCodeSpan(run.text))
            } else {
                out.append(escapePlainInlineText(run.text, inTableCell))
            }
        }
        return
    }

    val nextFeature = WrapFeature.entries.getOrNull(feature.ordinal + 1)
    var i = from
    while (i < to) {
        val key = featureKey(runs[i].style, feature)
        if (key == null) {
            // Unset feature for this contiguous slice: delegate inner features.
            var j = i + 1
            while (j < to && featureKey(runs[j].style, feature) == null) j++
            renderWrappedSlice(runs, i, j, nextFeature, inTableCell, out)
            i = j
            continue
        }

        // Group contiguous runs sharing the same outer wrapper attribute.
        var j = i + 1
        while (j < to && featureKey(runs[j].style, feature) == key) j++

        val prefix: String
        val suffix: String
        when (feature) {
            WrapFeature.Link -> {
                prefix = "["
                suffix = "](${encodeLinkDestination(key as String)})"
            }
            WrapFeature.Colour -> {
                prefix = ":${(key as NoteeColor).code}["
                suffix = "]"
            }
            WrapFeature.Highlight -> {
                prefix = ":hl["
                suffix = "]"
            }
            WrapFeature.Underline -> {
                prefix = ":u["
                suffix = "]"
            }
            WrapFeature.Strike -> {
                prefix = "~~"
                suffix = "~~"
            }
            WrapFeature.Bold -> {
                prefix = "**"
                suffix = "**"
            }
            WrapFeature.Italic -> {
                prefix = "*"
                suffix = "*"
            }
        }
        out.append(prefix)
        renderWrappedSlice(runs, i, j, nextFeature, inTableCell, out)
        out.append(suffix)
        i = j
    }
}

private fun renderCodeSpan(text: String): String {
    val maxRun = maxBacktickRun(text)
    val fence = "`".repeat(maxRun + 1)
    val needsPadding = text.startsWith('`') ||
        text.endsWith('`') ||
        (text.length >= 2 && text.startsWith(' ') && text.endsWith(' ') && text.any { it != ' ' })
    return if (needsPadding) "$fence $text $fence" else "$fence$text$fence"
}

private fun escapePlainInlineText(text: String, inTableCell: Boolean): String = buildString(text.length + 8) {
    for (i in text.indices) {
        val ch = text[i]
        when {
            ch == '\\' -> append("\\\\")
            ch == '*' -> append("\\*")
            ch == '~' -> append("\\~")
            ch == '`' -> append("\\`")
            ch == '|' -> append("\\|")
            ch == '$' -> append("\\$")
            ch == '[' -> append("\\[")
            ch == ']' -> append("\\]")
            ch == '{' && inTableCell -> append("\\{")
            ch == '>' && i > 0 && text[i - 1] == '-' -> append("\\>")
            ch == ':' && isBareWebSchemeColon(text, i) -> append("\\:")
            else -> append(ch)
        }
    }
}

private fun isBareWebSchemeColon(text: String, colonIndex: Int): Boolean {
    if (colonIndex + 2 >= text.length || text[colonIndex + 1] != '/' || text[colonIndex + 2] != '/') return false
    val isHttp = colonIndex >= 4 && text.regionMatches(colonIndex - 4, "http", 0, 4, ignoreCase = true) &&
        (colonIndex == 4 || !text[colonIndex - 5].isLetterOrDigit())
    val isHttps = colonIndex >= 5 && text.regionMatches(colonIndex - 5, "https", 0, 5, ignoreCase = true) &&
        (colonIndex == 5 || !text[colonIndex - 6].isLetterOrDigit())
    return isHttp || isHttps
}

private fun renderPlainEscapedLine(
    expectedText: String,
    context: LineContext,
    nonCheckItem: Boolean,
): String {
    val escaped = escapePlainInlineText(expectedText, context == LineContext.TableCell)
    return applyLineStartEscapes(escaped, startsPlain = true, context = context, nonCheckItem = nonCheckItem)
}

private fun applyLineStartEscapes(
    line: String,
    startsPlain: Boolean,
    context: LineContext,
    nonCheckItem: Boolean,
): String {
    if (line.isEmpty()) return line

    if (context == LineContext.TableCell) {
        return if (startsPlain && line[0] == '=') "\\$line" else line
    }
    if (context == LineContext.ListItemHead) {
        // '[' at position 0 is already escaped by escapePlainInlineText when plain, so [ ] will not become a box.
        if (nonCheckItem && line[0] == '[' && !line.startsWith("\\[")) return "\\$line"
        return line
    }
    if (context == LineContext.Heading || context == LineContext.QuoteLine) {
        return line
    }

    // Paragraph or list item continuation line starts must never trigger a block syntax construct.
    if (startsPlain) {
        if (context == LineContext.ParagraphStart || context == LineContext.ParagraphContinuation) {
            if (isHeadingStart(line)) return "\\$line"
            if (line[0] == '>') return "\\$line"
            if (line.startsWith("::")) return "\\$line"
            val tableColon = tableCaptionColonIndex(line)
            if (tableColon >= 0) return line.substring(0, tableColon) + "\\:" + line.substring(tableColon + 1)
        }
        val listBreakPos = listMarkerEscapeIndex(line)
        if (listBreakPos >= 0) {
            return line.substring(0, listBreakPos) + "\\" + line.substring(listBreakPos)
        }
        if (isAsciiDividerCandidate(line)) {
            val idx = line.indexOfFirst { it == '-' || it == '_' || it == '*' }
            if (idx >= 0) return line.substring(0, idx) + "\\" + line.substring(idx)
        }
    }
    return line
}

private fun isHeadingStart(line: String): Boolean {
    var count = 0
    while (count < line.length && count < 6 && line[count] == '#') count++
    if (count == 0) return false
    return count == line.length || line[count].isNoteeSpace()
}

private fun tableCaptionColonIndex(line: String): Int {
    if (line.length < 6 || !line.regionMatches(0, "table", 0, 5, ignoreCase = true)) return -1
    var idx = 5
    while (idx < line.length && line[idx].isNoteeSpace()) idx++
    return if (idx < line.length && line[idx] == ':') idx else -1
}

private fun listMarkerEscapeIndex(line: String): Int {
    var i = 0
    while (i < line.length && line[i].isNoteeSpace()) i++
    if (i >= line.length) return -1
    if ((line[i] == '-' || line[i] == '*') && i + 1 < line.length && line[i + 1].isNoteeSpace()) {
        return i
    }
    var digits = 0
    while (i + digits < line.length && digits < 3 && line[i + digits] in '0'..'9') digits++
    if (digits in 1..3 && i + digits + 1 < line.length &&
        (line[i + digits] == '.' || line[i + digits] == ')') &&
        line[i + digits + 1].isNoteeSpace()
    ) {
        return i + digits
    }
    return -1
}

private fun isAsciiDividerCandidate(line: String): Boolean {
    var firstMark: Char? = null
    var weight = 0
    for (ch in line) {
        if (ch.isNoteeSpace()) continue
        val mark = when (ch) {
            '-', '—', '–' -> '-'
            '*', '_' -> ch
            else -> return false
        }
        if (firstMark == null) firstMark = mark else if (firstMark != mark) return false
        weight += if (ch == '—' || ch == '–') 2 else 1
    }
    return firstMark != null && weight >= 3 && line.any { it == '-' || it == '_' || it == '*' }
}

private fun passesLineGuard(
    candidate: String,
    expectedText: String,
    expectedStyles: List<Set<Any>>,
    context: LineContext,
    nonCheckItem: Boolean,
): Boolean {
    // Verify block parser will not misclassify a styled paragraph line as a heading, quote, divider, fence, directive or table.
    val blockCheckOk = when (context) {
        LineContext.ParagraphStart, LineContext.ParagraphContinuation ->
            parseNoteeBlocks(candidate).singleOrNull() is NoteeBlock.Paragraph
        LineContext.ListItemContinuation -> {
            val fakeList = parseNoteeBlocks("- head\n  $candidate").singleOrNull() as? NoteeBlock.ItemList
            fakeList != null && fakeList.items.size == 1 && fakeList.items[0].text == "head\n$candidate"
        }
        else -> true
    }
    if (!blockCheckOk) return false

    if (context == LineContext.ListItemHead && nonCheckItem) {
        val fake = parseNoteeBlocks("- $candidate").singleOrNull() as? NoteeBlock.ItemList
        if (fake == null || fake.items.singleOrNull()?.box != null) return false
    }

    val inline = parseNoteeInline(candidate)
    if (inline.text != expectedText) return false
    if (noteeShownStylesOf(inline) != expectedStyles) return false
    return true
}
