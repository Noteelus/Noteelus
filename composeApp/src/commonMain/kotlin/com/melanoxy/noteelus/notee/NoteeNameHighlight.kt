package com.melanoxy.noteelus.notee

// A name token under or touching the caret in the raw editor, from start to end in the note's text.
// table is the table's slug when the token is a column (either after table. or in a captioned table),
// and tableBlockStart is the start of the table block when the caret is in a table's header or cell
data class NoteeNameToken(
    val name: String,
    val start: Int,
    val end: Int,
    val table: String? = null,
    internal val tableBlockStart: Int = -1,
)

// One place where a defined name of the note is written, from start to end in the note's text
data class NoteeNameOccurrence(
    val start: Int,
    val end: Int,
    val isDefinition: Boolean,
)

private val FORMULA_FUNCTIONS = NoteeFunction.entries.map { it.name.lowercase() }.toSet()

private fun Char.isFormulaNameStart() = isLetter() || this == '_'

private fun Char.isFormulaNameChar() = isLetterOrDigit() || this == '_'

// Reads only the caret's line (and the table's lines above it when the caret is in a cell) and
// returns the name token at the caret, or null in prose
fun noteeNameAt(text: String, caret: Int): NoteeNameToken? {
    if (caret < 0 || caret > text.length || text.isEmpty()) return null
    val (lineStart, lineEnd) = lineBoundsAt(text, caret)
    if (caret < lineStart || caret > lineEnd || lineStart >= lineEnd) return null

    // 1. ```api name on a fence opener line
    if (text.startsWith("```", lineStart)) {
        return apiFenceNameAt(text, lineStart, lineEnd, caret)
    }

    // 2. ::var or ::note directive line
    if (isNoteeDirectiveLine(text, lineStart, lineEnd)) {
        return directiveNameAt(text, lineStart, lineEnd, caret)
    }

    // 3. Table: caption line
    if (text.regionMatches(lineStart, "table", 0, 5, ignoreCase = true)) {
        tableCaptionNameAt(text, lineStart, lineEnd, caret)?.let { return it }
    }

    // 4. Table header or row line containing |
    if (indexOfCharOnLine(text, lineStart, lineEnd, '|') >= 0 && !startsNonTableBlockOnLine(text, lineStart, lineEnd)) {
        tableLineNameAt(text, lineStart, lineEnd, caret)?.let { return it }
    }

    // 5. Graph x: or y: formula line
    graphAxisNameAt(text, lineStart, lineEnd, caret)?.let { return it }

    // 6. Inline $name or ${formula} on the line (or ${formula} in an api GET / header line)
    if (indexOfCharOnLine(text, lineStart, lineEnd, '$') >= 0) {
        return inlineValueNameAt(text, lineStart, lineEnd, caret)
    }

    return null
}

// Where the name of token is defined and used across the note, in the note's order, or empty when
// nothing in the note defines it
fun noteeNameOccurrences(
    text: String,
    token: NoteeNameToken,
    names: List<NoteeDefinedName>,
): List<NoteeNameOccurrence> {
    if (token.name.isEmpty()) return emptyList()
    val isColumnTarget = token.table != null || token.tableBlockStart >= 0
    if (isColumnTarget) {
        val tableSlug = token.table
        if (tableSlug != null) {
            val tableDef = names.firstOrNull {
                it.kind == NoteeDefinedKind.Table && it.name.equals(tableSlug, ignoreCase = true)
            } ?: return emptyList()
            if (tableDef.keys.none { it.equals(token.name, ignoreCase = true) }) return emptyList()
        }
    } else {
        if (names.none { it.name.equals(token.name, ignoreCase = true) }) return emptyList()
    }

    val blocks = noteeSharedBlocksOf(text)
    val occurrences = ArrayList<NoteeNameOccurrence>()
    val seenNames = HashSet<String>()
    var linkCount = 0

    fun scanTextRange(rangeStart: Int, rangeEnd: Int) {
        if (rangeStart >= rangeEnd || text.indexOf('$', rangeStart).let { it < 0 || it >= rangeEnd }) return
        val slice = text.substring(rangeStart, rangeEnd)
        for (site in findNoteeValues(slice)) {
            val formulaStart = rangeStart + site.start + if (site.isBraced) 2 else 1
            collectFormulaOccurrences(
                source = site.source,
                baseOffset = formulaStart,
                rowColumns = emptySet(),
                tableName = null,
                tableBlockStart = -1,
                token = token,
                isColumnTarget = isColumnTarget,
                out = occurrences,
            )
        }
    }

    val toSee = ArrayDeque<Iterator<NoteeBlock>>()
    toSee.addLast(blocks.iterator())
    while (toSee.isNotEmpty()) {
        val blocksLeft = toSee.last()
        if (!blocksLeft.hasNext()) {
            toSee.removeLast()
            continue
        }
        when (val block = blocksLeft.next()) {
            is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
            is NoteeBlock.Code -> {
                if (block.language.equals("api", ignoreCase = true)) {
                    val apiName = noteeApiNameOf(block.title)
                    if (apiName != null && seenNames.add(apiName.lowercase())) {
                        if (!isColumnTarget && apiName.equals(token.name, ignoreCase = true)) {
                            apiFenceNameRange(text, block.start)?.let { (start, end) ->
                                occurrences += NoteeNameOccurrence(start, end, isDefinition = true)
                            }
                        }
                    }
                    collectApiBodyOccurrences(text, block, token, isColumnTarget, occurrences)
                } else if (noteeGraphKindOf(block.language) != null) {
                    collectGraphBodyOccurrences(text, block, token, isColumnTarget, occurrences)
                }
            }
            is NoteeBlock.Directive -> {
                if (isNoteeNoteLink(block)) {
                    val reading = readNoteeNoteLink(block)
                    if (reading is NoteeNoteLink && linkCount < NOTEE_MAX_LINKS) {
                        linkCount++
                        if (seenNames.add(reading.name.lowercase())) {
                            if (!isColumnTarget && reading.name.equals(token.name, ignoreCase = true)) {
                                val attr = block.attributes.firstOrNull { it.value != null }
                                if (attr != null) {
                                    occurrences += NoteeNameOccurrence(attr.start, attr.start + attr.name.length, isDefinition = true)
                                }
                            }
                        }
                    }
                } else if (block.name.substringBefore('-').equals("var", ignoreCase = true)) {
                    val field = readNoteeField(block) as? NoteeField
                    if (field != null) {
                        if (seenNames.add(field.name.lowercase())) {
                            if (!isColumnTarget && field.name.equals(token.name, ignoreCase = true)) {
                                val attr = block.attributes.firstOrNull { it.value != null }
                                if (attr != null) {
                                    occurrences += NoteeNameOccurrence(attr.start, attr.start + attr.name.length, isDefinition = true)
                                }
                            }
                        }
                        if (field.value.kind == NoteeValueKind.Computed && field.value.end - field.value.start >= 3) {
                            val formulaStart = field.value.start + 2
                            val formulaSource = text.substring(formulaStart, field.value.end - 1)
                            collectFormulaOccurrences(
                                source = formulaSource,
                                baseOffset = formulaStart,
                                rowColumns = emptySet(),
                                tableName = null,
                                tableBlockStart = -1,
                                token = token,
                                isColumnTarget = isColumnTarget,
                                out = occurrences,
                            )
                        }
                    }
                }
            }
            is NoteeBlock.Table -> {
                val captionName = block.caption?.name
                val isFirstTableWithName = captionName != null && seenNames.add(captionName.lowercase())
                val effectiveTableName = if (isFirstTableWithName) captionName else null
                if (!isColumnTarget && isFirstTableWithName && captionName.equals(token.name, ignoreCase = true)) {
                    tableCaptionRange(text, block)?.let { (start, end) ->
                        occurrences += NoteeNameOccurrence(start, end, isDefinition = true)
                    }
                }
                val isTargetTable = isColumnTarget && (
                    (token.table != null && effectiveTableName != null && effectiveTableName.equals(token.table, ignoreCase = true)) ||
                        (token.table == null && token.tableBlockStart == block.start)
                    )
                if (isTargetTable) {
                    for (col in block.columns) {
                        if (col.name != null && col.name.equals(token.name, ignoreCase = true)) {
                            occurrences += NoteeNameOccurrence(col.header.start, col.header.end, isDefinition = true)
                        }
                    }
                }
                val rowColumns = HashSet<String>(block.columns.size)
                for (col in block.columns) {
                    if (col.name != null) rowColumns += col.name.lowercase()
                }
                for (row in block.rows) {
                    for (cell in row.cells) {
                        if (cell.isFormula) {
                            collectFormulaOccurrences(
                                source = cell.text.substring(1),
                                baseOffset = cell.start + 1,
                                rowColumns = rowColumns,
                                tableName = effectiveTableName,
                                tableBlockStart = block.start,
                                token = token,
                                isColumnTarget = isColumnTarget,
                                out = occurrences,
                            )
                        } else {
                            scanTextRange(cell.start, cell.end)
                        }
                    }
                }
            }
            is NoteeBlock.Paragraph, is NoteeBlock.Title, is NoteeBlock.Quote, is NoteeBlock.ItemList -> {
                scanTextRange(block.start, block.end)
            }
            else -> {}
        }
    }

    if (occurrences.none { it.start == token.start && it.end == token.end }) return emptyList()
    return occurrences
}

private fun lineBoundsAt(text: String, offset: Int): Pair<Int, Int> {
    var start = offset
    while (start > 0 && text[start - 1] != '\n' && !(text[start - 1] == '\r' && text.getOrNull(start) != '\n')) {
        start--
    }
    if (start == 0) start = noteeFirstLineStart(text)
    var end = start
    while (!isNoteeLineEnd(text, end)) end++
    return start to end
}

private fun indexOfCharOnLine(text: String, start: Int, end: Int, char: Char): Int {
    for (i in start until end) if (text[i] == char) return i
    return -1
}

private fun skipSpaces(text: String, from: Int, to: Int): Int {
    var i = from
    while (i < to && text[i].isNoteeSpace()) i++
    return i
}

private fun trimEndSpaces(text: String, from: Int, to: Int): Int {
    var i = to
    while (i > from && text[i - 1].isNoteeSpace()) i--
    return i
}

// ```api name on a fence opener line
private fun apiFenceNameAt(text: String, lineStart: Int, lineEnd: Int, caret: Int): NoteeNameToken? {
    val (nameStart, nameEnd) = apiFenceNameRange(text, lineStart, lineEnd) ?: return null
    if (caret !in nameStart..nameEnd) return null
    return NoteeNameToken(text.substring(nameStart, nameEnd), nameStart, nameEnd)
}

private fun apiFenceNameRange(
    text: String,
    lineStart: Int,
    lineEnd: Int = lineBoundsAt(text, lineStart).second,
): Pair<Int, Int>? {
    var index = lineStart
    while (index < lineEnd && text[index] == '`') index++
    if (index - lineStart < 3) return null
    for (i in index until lineEnd) if (text[i] == '`') return null
    val langStart = skipSpaces(text, index, lineEnd)
    var langEnd = langStart
    while (langEnd < lineEnd && !text[langEnd].isNoteeSpace()) langEnd++
    if (!text.substring(langStart, langEnd).equals("api", ignoreCase = true)) return null
    val titleStart = skipSpaces(text, langEnd, lineEnd)
    val titleEnd = trimEndSpaces(text, titleStart, lineEnd)
    val title = text.substring(titleStart, titleEnd)
    val apiName = noteeApiNameOf(title) ?: return null
    return titleStart to (titleStart + apiName.length)
}

// ::var or ::note directive on its line
private fun directiveNameAt(text: String, lineStart: Int, lineEnd: Int, caret: Int): NoteeNameToken? {
    val directive = readNoteeDirective(text, lineStart, lineEnd) as? NoteeBlock.Directive ?: return null
    if (isNoteeNoteLink(directive)) {
        val link = readNoteeNoteLink(directive) as? NoteeNoteLink ?: return null
        val attr = directive.attributes.firstOrNull { it.value != null } ?: return null
        val nameEnd = attr.start + attr.name.length
        return if (caret in attr.start..nameEnd) NoteeNameToken(link.name, attr.start, nameEnd) else null
    }
    if (directive.name.substringBefore('-').equals("var", ignoreCase = true)) {
        val field = readNoteeField(directive) as? NoteeField ?: return null
        val attr = directive.attributes.firstOrNull { it.value != null } ?: return null
        val nameEnd = attr.start + attr.name.length
        if (caret in attr.start..nameEnd) return NoteeNameToken(field.name, attr.start, nameEnd)
        if (field.value.kind == NoteeValueKind.Computed && field.value.end - field.value.start >= 3) {
            val formulaStart = field.value.start + 2
            val formulaEnd = field.value.end - 1
            if (caret in formulaStart..formulaEnd) {
                return scanFormulaForCaret(
                    source = text.substring(formulaStart, formulaEnd),
                    baseOffset = formulaStart,
                    caret = caret,
                    rowColumns = emptySet(),
                    tableName = null,
                    tableBlockStart = -1,
                )
            }
        }
    }
    return null
}

// Table: caption line directly above a table header + delimiter
private fun tableCaptionNameAt(text: String, lineStart: Int, lineEnd: Int, caret: Int): NoteeNameToken? {
    val next1Start = nextLineStart(text, lineEnd) ?: return null
    val (_, next1End) = lineBoundsAt(text, next1Start)
    val next2Start = nextLineStart(text, next1End) ?: return null
    val (_, next2End) = lineBoundsAt(text, next2Start)
    val table = parseNoteeTableSlice(text.substring(lineStart, next2End)) ?: return null
    val captionName = table.caption?.name ?: return null
    val (capStart, capEnd) = tableCaptionRangeInLine(text, lineStart, lineEnd, table.caption.text) ?: return null
    if (caret !in capStart..capEnd) return null
    return NoteeNameToken(captionName, capStart, capEnd)
}

private fun tableCaptionRange(text: String, table: NoteeBlock.Table): Pair<Int, Int>? {
    val caption = table.caption ?: return null
    val (lineStart, lineEnd) = lineBoundsAt(text, table.start)
    return tableCaptionRangeInLine(text, lineStart, lineEnd, caption.text)
}

private fun tableCaptionRangeInLine(
    text: String,
    lineStart: Int,
    lineEnd: Int,
    captionText: String,
): Pair<Int, Int>? {
    val colon = skipSpaces(text, lineStart + 5, lineEnd)
    if (colon >= lineEnd || text[colon] != ':') return null
    val captionStart = skipSpaces(text, colon + 1, lineEnd)
    val captionEnd = captionStart + captionText.length
    if (captionEnd > lineEnd) return null
    return captionStart to captionEnd
}

// A line containing |: walks up contiguous | lines (plus optional Table: line above) and 1 line
// below when on the first | line, then parses the table slice
private fun tableLineNameAt(text: String, lineStart: Int, lineEnd: Int, caret: Int): NoteeNameToken? {
    var firstPipeLineStart = lineStart
    while (firstPipeLineStart > noteeFirstLineStart(text)) {
        val prevEnd = prevLineEnd(text, firstPipeLineStart)
        val (prevStart, _) = lineBoundsAt(text, prevEnd)
        if (indexOfCharOnLine(text, prevStart, prevEnd, '|') < 0 || startsNonTableBlockOnLine(text, prevStart, prevEnd)) break
        firstPipeLineStart = prevStart
    }
    // A plain cell of a body row holds no name: nothing of the table is read for a caret there
    if (firstPipeLineStart != lineStart) {
        val line = text.substring(lineStart, lineEnd)
        val here = noteeTableLineCells(line).firstOrNull { caret - lineStart in it.first..it.second } ?: return null
        val cell = line.substring(here.first, here.second).trim()
        if (!cell.startsWith('=') && '$' !in cell) return null
    }
    var sliceStart = firstPipeLineStart
    if (firstPipeLineStart > noteeFirstLineStart(text)) {
        val prevEnd = prevLineEnd(text, firstPipeLineStart)
        val (prevStart, _) = lineBoundsAt(text, prevEnd)
        if (text.regionMatches(prevStart, "table", 0, 5, ignoreCase = true)) {
            sliceStart = prevStart
        }
    }
    var sliceEnd = lineEnd
    if (firstPipeLineStart == lineStart) {
        val nextStart = nextLineStart(text, lineEnd)
        if (nextStart != null) {
            sliceEnd = lineBoundsAt(text, nextStart).second
        }
    }
    val table = parseNoteeTableSlice(text.substring(sliceStart, sliceEnd)) ?: return null
    val tableBlockStart = sliceStart + table.start
    if (caret < tableBlockStart) return null
    val tableName = table.caption?.name

    for (col in table.columns) {
        val hStart = sliceStart + col.header.start
        val hEnd = sliceStart + col.header.end
        if (caret in hStart..hEnd) {
            val colName = col.name ?: return null
            return NoteeNameToken(colName, hStart, hEnd, table = tableName, tableBlockStart = tableBlockStart)
        }
    }

    val rowColumns = HashSet<String>(table.columns.size)
    for (col in table.columns) {
        if (col.name != null) rowColumns += col.name.lowercase()
    }
    for (row in table.rows) {
        val rStart = sliceStart + row.start
        val rEnd = sliceStart + row.end
        if (caret !in rStart..rEnd) continue
        for (cell in row.cells) {
            val cStart = sliceStart + cell.start
            val cEnd = sliceStart + cell.end
            if (caret !in cStart..cEnd) continue
            if (cell.isFormula) {
                val formulaStart = cStart + 1
                if (caret < formulaStart) return null
                return scanFormulaForCaret(
                    source = cell.text.substring(1),
                    baseOffset = formulaStart,
                    caret = caret,
                    rowColumns = rowColumns,
                    tableName = tableName,
                    tableBlockStart = tableBlockStart,
                )
            } else if ('$' in cell.text) {
                return inlineValueNameAt(text, cStart, cEnd, caret)
            }
            return null
        }
    }
    return null
}

private fun startsNonTableBlockOnLine(text: String, lineStart: Int, lineEnd: Int): Boolean {
    if (lineStart >= lineEnd) return true
    val first = text[lineStart]
    if (first == '>' || first == '#') return true
    if (text.startsWith("```", lineStart) || text.startsWith("::", lineStart)) return true
    return false
}

private fun prevLineEnd(text: String, lineStart: Int): Int {
    if (lineStart <= 0) return 0
    return if (lineStart >= 2 && text[lineStart - 1] == '\n' && text[lineStart - 2] == '\r') lineStart - 2 else lineStart - 1
}

private fun nextLineStart(text: String, lineEnd: Int): Int? {
    if (lineEnd >= text.length) return null
    return if (text.startsWith("\r\n", lineEnd)) lineEnd + 2 else lineEnd + 1
}

// x: or y: line inside a graph fence
private fun graphAxisNameAt(text: String, lineStart: Int, lineEnd: Int, caret: Int): NoteeNameToken? {
    val firstNonSpace = skipSpaces(text, lineStart, lineEnd)
    if (firstNonSpace >= lineEnd) return null
    val axis = text[firstNonSpace].lowercaseChar()
    if (axis != 'x' && axis != 'y') return null
    val colon = skipSpaces(text, firstNonSpace + 1, lineEnd)
    if (colon >= lineEnd || text[colon] != ':') return null
    val formulaStart = colon + 1
    if (caret < formulaStart) return null
    return scanFormulaForCaret(
        source = text.substring(formulaStart, lineEnd),
        baseOffset = formulaStart,
        caret = caret,
        rowColumns = emptySet(),
        tableName = null,
        tableBlockStart = -1,
    )
}

// $name or ${formula} on a line (or ${formula} in an api GET / header line)
private fun inlineValueNameAt(text: String, start: Int, end: Int, caret: Int): NoteeNameToken? {
    val slice = text.substring(start, end)
    for (site in findNoteeValues(slice)) {
        val siteStart = start + site.start
        val siteEnd = start + site.end
        if (caret !in siteStart..siteEnd) continue
        val formulaStart = siteStart + if (site.isBraced) 2 else 1
        val formulaEnd = if (site.isBraced) siteEnd - 1 else siteEnd
        if (caret !in formulaStart..formulaEnd) return null
        return scanFormulaForCaret(
            source = site.source,
            baseOffset = formulaStart,
            caret = caret,
            rowColumns = emptySet(),
            tableName = null,
            tableBlockStart = -1,
        )
    }
    // In an api fence, GET https://…?b=${budget} has ${…} inside a URL that findNoteeValues treats as a link
    val trimmedStart = skipSpaces(text, start, end)
    val isApiLine = text.startsWith("GET", trimmedStart) && text.getOrNull(trimmedStart + 3)?.isNoteeSpace() == true ||
        isApiHeaderLine(text, trimmedStart, end)
    if (isApiLine) {
        var idx = text.indexOf("\${", trimmedStart)
        while (idx in trimmedStart until end) {
            val close = noteeFormulaEnd(slice, idx - start + 1)?.let { start + it } ?: break
            val formulaStart = idx + 2
            val formulaEnd = close - 1
            if (caret in formulaStart..formulaEnd) {
                return scanFormulaForCaret(
                    source = text.substring(formulaStart, formulaEnd),
                    baseOffset = formulaStart,
                    caret = caret,
                    rowColumns = emptySet(),
                    tableName = null,
                    tableBlockStart = -1,
                )
            }
            idx = text.indexOf("\${", close)
        }
    }
    return null
}

private fun isApiHeaderLine(text: String, start: Int, end: Int): Boolean {
    val colon = indexOfCharOnLine(text, start, end, ':')
    if (colon <= start) return false
    if (!text[start].isAsciiLetter()) return false
    for (i in start until colon) {
        val c = text[i]
        if (!c.isAsciiLetter() && c !in '0'..'9' && c != '-') return false
    }
    return true
}

private fun collectApiBodyOccurrences(
    text: String,
    block: NoteeBlock.Code,
    token: NoteeNameToken,
    isColumnTarget: Boolean,
    out: MutableList<NoteeNameOccurrence>,
) {
    val openerEnd = lineBoundsAt(text, block.start).second
    val bodyStart = nextLineStart(text, openerEnd) ?: return
    val closerStart = lineBoundsAt(text, block.end).first
    if (bodyStart >= closerStart) return
    val bodySlice = text.substring(bodyStart, closerStart)
    var idx = bodySlice.indexOf("\${")
    while (idx >= 0) {
        val close = noteeFormulaEnd(bodySlice, idx + 1) ?: break
        val formulaStart = bodyStart + idx + 2
        val formulaSource = bodySlice.substring(idx + 2, close - 1)
        collectFormulaOccurrences(
            source = formulaSource,
            baseOffset = formulaStart,
            rowColumns = emptySet(),
            tableName = null,
            tableBlockStart = -1,
            token = token,
            isColumnTarget = isColumnTarget,
            out = out,
        )
        idx = bodySlice.indexOf("\${", close)
    }
}

private fun collectGraphBodyOccurrences(
    text: String,
    block: NoteeBlock.Code,
    token: NoteeNameToken,
    isColumnTarget: Boolean,
    out: MutableList<NoteeNameOccurrence>,
) {
    val openerEnd = lineBoundsAt(text, block.start).second
    var lineStart = nextLineStart(text, openerEnd) ?: return
    val closerStart = lineBoundsAt(text, block.end).first
    while (lineStart < closerStart) {
        val (_, lineEnd) = lineBoundsAt(text, lineStart)
        val firstNonSpace = skipSpaces(text, lineStart, lineEnd)
        if (firstNonSpace < lineEnd) {
            val axis = text[firstNonSpace].lowercaseChar()
            val colon = skipSpaces(text, firstNonSpace + 1, lineEnd)
            if ((axis == 'x' || axis == 'y') && colon < lineEnd && text[colon] == ':') {
                val formulaStart = colon + 1
                collectFormulaOccurrences(
                    source = text.substring(formulaStart, lineEnd),
                    baseOffset = formulaStart,
                    rowColumns = emptySet(),
                    tableName = null,
                    tableBlockStart = -1,
                    token = token,
                    isColumnTarget = isColumnTarget,
                    out = out,
                )
            }
        }
        lineStart = nextLineStart(text, lineEnd) ?: break
    }
}

// Scans a formula using NoteeFormula's lexical rules and returns the token covering caret, or null
private fun scanFormulaForCaret(
    source: String,
    baseOffset: Int,
    caret: Int,
    rowColumns: Set<String>,
    tableName: String?,
    tableBlockStart: Int,
): NoteeNameToken? {
    var found: NoteeNameToken? = null
    scanFormulaNames(source, baseOffset, rowColumns, tableName, tableBlockStart) { tok ->
        if (caret in tok.start..tok.end && found == null) {
            found = tok
        }
    }
    return found
}

// Collects all occurrences matching token in a formula
private fun collectFormulaOccurrences(
    source: String,
    baseOffset: Int,
    rowColumns: Set<String>,
    tableName: String?,
    tableBlockStart: Int,
    token: NoteeNameToken,
    isColumnTarget: Boolean,
    out: MutableList<NoteeNameOccurrence>,
) {
    scanFormulaNames(source, baseOffset, rowColumns, tableName, tableBlockStart) { candidate ->
        if (!candidate.name.equals(token.name, ignoreCase = true)) return@scanFormulaNames
        val candidateIsColumn = candidate.table != null || candidate.tableBlockStart >= 0
        if (isColumnTarget != candidateIsColumn) return@scanFormulaNames
        if (isColumnTarget) {
            val matchesTable = when {
                token.table != null && candidate.table != null -> token.table.equals(candidate.table, ignoreCase = true)
                token.tableBlockStart >= 0 && candidate.tableBlockStart >= 0 -> token.tableBlockStart == candidate.tableBlockStart
                else -> false
            }
            if (matchesTable) {
                out += NoteeNameOccurrence(candidate.start, candidate.end, isDefinition = false)
            }
        } else {
            out += NoteeNameOccurrence(candidate.start, candidate.end, isDefinition = false)
        }
    }
}

// Lexes a formula source with the same rules as tokensOf in NoteeFormula.kt, emitting each variable,
// table, link, api, or column name token with RowNames scoping
internal inline fun scanFormulaNames(
    source: String,
    baseOffset: Int,
    rowColumns: Set<String>,
    tableName: String?,
    tableBlockStart: Int,
    onToken: (NoteeNameToken) -> Unit,
) {
    var index = 0
    var afterDot = false
    var dotPrefixTopName: String? = null
    while (index < source.length) {
        val char = source[index]
        when {
            char.isNoteeSpace() -> index++
            char in '0'..'9' -> {
                while (index < source.length && source[index] in '0'..'9') index++
                if (index + 1 < source.length && source[index] == '.' && source[index + 1] in '0'..'9') {
                    index++
                    while (index < source.length && source[index] in '0'..'9') index++
                }
                while (index < source.length && source[index].isFormulaNameChar()) index++
                afterDot = false
                dotPrefixTopName = null
            }
            char in NOTEE_OPENING_QUOTES -> {
                index = readNoteeString(source, index)?.second ?: return
                afterDot = false
                dotPrefixTopName = null
            }
            char.isFormulaNameStart() -> {
                val start = index
                while (index < source.length && source[index].isFormulaNameChar()) index++
                val word = source.substring(start, index)
                val lower = word.lowercase()
                val nextNonSpace = skipSpaces(source, index, source.length)
                val isCall = nextNonSpace < source.length && source[nextNonSpace] == '('
                val absStart = baseOffset + start
                val absEnd = baseOffset + index
                if (afterDot) {
                    val prefix = dotPrefixTopName
                    if (prefix != null && prefix.lowercase() !in rowColumns) {
                        onToken(NoteeNameToken(word, absStart, absEnd, table = prefix, tableBlockStart = -1))
                    }
                    afterDot = false
                    dotPrefixTopName = null
                } else if (!isCall && lower !in FORMULA_FUNCTIONS && lower !in NOTEE_RESERVED_WORDS) {
                    if (lower in rowColumns) {
                        onToken(NoteeNameToken(word, absStart, absEnd, table = tableName, tableBlockStart = tableBlockStart))
                    } else {
                        onToken(NoteeNameToken(word, absStart, absEnd, table = null, tableBlockStart = -1))
                    }
                    dotPrefixTopName = word
                } else {
                    dotPrefixTopName = null
                }
            }
            char == '$' && index + 1 < source.length && source[index + 1].isFormulaNameStart() -> {
                index++
            }
            char == '.' -> {
                afterDot = dotPrefixTopName != null
                if (!afterDot) dotPrefixTopName = null
                index++
            }
            else -> {
                afterDot = false
                dotPrefixTopName = null
                index++
            }
        }
    }
}
