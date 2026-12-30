package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

data class NoteTableCandidate(
    val noteId: Long,
    val noteUuid: String,
    val noteTitle: String,
    val tableTitle: String?,
    val rowCount: Int,
    val headers: List<String>,
    val rows: List<List<String>>,
)

data class ParsedReadingOrderImport(
    val suggestedTitle: String,
    val entries: List<ComicReadingOrderEntryDto>,
    val matchedOwnedCount: Int,
    val missingCount: Int,
    val readCount: Int,
)

private val TABLE_CAPTION_REGEX = Regex("""^\s*Table\s*:\s*(.+?)\s*$""", RegexOption.IGNORE_CASE)
private val SEPARATOR_ROW_REGEX = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")
private val IMAGE_MD_REGEX = Regex("""!\[[^\]]*]\([^)]*\)""")
private val LINK_MD_REGEX = Regex("""\[([^\]]+)]\([^)]*\)""")
private val NOTEELUS_ATTR_REGEX = Regex("""\{[^{}]*}""")
private val MD_STYLE_REGEX = Regex("""(\*\*|__|~~|\*|_)""")
private val PURE_IMAGE_CELL_REGEX = Regex("""^\s*(?:!\[[^\]]*]\([^)]*\)\s*)+$""")

/**
 * Extracts Markdown tables from a Noteelus note body, supporting `Table: name` captions.
 */
fun extractMarkdownTablesFromNote(
    noteId: Long,
    noteUuid: String,
    noteTitle: String,
    markdown: String,
): List<NoteTableCandidate> {
    if (!markdown.contains('|')) return emptyList()
    val lines = markdown.lines()
    val results = mutableListOf<NoteTableCandidate>()
    var i = 0
    while (i < lines.size - 1) {
        val line = lines[i]
        if (line.contains('|') && SEPARATOR_ROW_REGEX.matches(lines[i + 1])) {
            val headers = splitMarkdownTableRow(line)
            if (headers.size >= 2) {
                val caption = findPrecedingTableCaption(lines, i)
                val rows = mutableListOf<List<String>>()
                var r = i + 2
                while (r < lines.size && lines[r].contains('|') && lines[r].trim().isNotEmpty()) {
                    val cells = splitMarkdownTableRow(lines[r])
                    if (cells.any { it.isNotBlank() }) {
                        val padded = if (cells.size < headers.size) {
                            cells + List(headers.size - cells.size) { "" }
                        } else {
                            cells.take(headers.size)
                        }
                        rows += padded
                    }
                    r++
                }
                if (rows.isNotEmpty()) {
                    results += NoteTableCandidate(
                        noteId = noteId,
                        noteUuid = noteUuid,
                        noteTitle = noteTitle,
                        tableTitle = caption,
                        rowCount = rows.size,
                        headers = headers.map(::cleanTableCellText),
                        rows = rows,
                    )
                }
                i = r
                continue
            }
        }
        i++
    }
    return results
}

private fun findPrecedingTableCaption(lines: List<String>, headerIdx: Int): String? {
    var j = headerIdx - 1
    while (j >= 0 && j >= headerIdx - 3) {
        val raw = lines[j].trim()
        if (raw.isEmpty()) {
            j--
            continue
        }
        val m = TABLE_CAPTION_REGEX.matchEntire(raw)
        if (m != null) return m.groupValues[1].trim()
        return null
    }
    return null
}

private fun splitMarkdownTableRow(rawLine: String): List<String> {
    var trimmed = rawLine.trim()
    if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
    if (trimmed.endsWith('|') && !trimmed.endsWith("\\|")) {
        trimmed = trimmed.substring(0, trimmed.length - 1)
    }
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var escaped = false
    for (ch in trimmed) {
        when {
            escaped -> {
                current.append(ch)
                escaped = false
            }
            ch == '\\' -> escaped = true
            ch == '|' -> {
                cells += current.toString().trim()
                current.setLength(0)
            }
            else -> current.append(ch)
        }
    }
    cells += current.toString().trim()
    return cells
}

internal fun cleanTableCellText(raw: String): String =
    raw
        .replace(IMAGE_MD_REGEX, " ")
        .replace(LINK_MD_REGEX) { it.groupValues[1] }
        .replace(NOTEELUS_ATTR_REGEX, " ")
        .replace(MD_STYLE_REGEX, "")
        .replace(Regex("""\s+"""), " ")
        .trim()

private fun isReadCellValue(raw: String): Boolean {
    val norm = cleanTableCellText(raw).lowercase()
    return norm.contains("[x]") ||
        norm == "x" ||
        norm == "✓" ||
        norm == "✔" ||
        norm == "oui" ||
        norm == "yes" ||
        norm == "lu" ||
        norm == "read" ||
        norm == "done" ||
        norm == "fait" ||
        norm == "1" ||
        norm == "true"
}

private data class ColumnMapping(
    val seriesCol: Int = -1,
    val tomeCol: Int = -1,
    val titleCol: Int = -1,
    val subSeriesCol: Int = -1,
    val dateCol: Int = -1,
    val readCol: Int = -1,
)

private fun detectColumns(headers: List<String>, rows: List<List<String>>): ColumnMapping {
    val pureImageCols = headers.indices.filter { col ->
        val nonEmpty = rows.mapNotNull { r -> r.getOrNull(col)?.takeIf { it.isNotBlank() } }
        nonEmpty.isNotEmpty() && nonEmpty.all { PURE_IMAGE_CELL_REGEX.matches(it) }
    }.toSet()

    var seriesCol = -1
    var tomeCol = -1
    var titleCol = -1
    var subSeriesCol = -1
    var dateCol = -1
    var readCol = -1

    for (idx in headers.indices) {
        if (idx in pureImageCols) continue
        val h = normalizeComicSearchText(headers[idx])
        when {
            subSeriesCol < 0 && (h.contains("sous serie") || h.contains("sub series") || h.contains("arc") || h.contains("periode")) ->
                subSeriesCol = idx
            seriesCol < 0 && (h.contains("serie") || h.contains("series") || h.contains("univers") || h.contains("cycle")) ->
                seriesCol = idx
            tomeCol < 0 && (h == "n" || h == "no" || h == "num" || h.contains("tome") || h.contains("issue") || h.contains("vol") || headers[idx].contains('#') || headers[idx].contains("°")) ->
                tomeCol = idx
            titleCol < 0 && (h.contains("titre") || h.contains("title") || h.contains("album") || h.contains("nom") || h.contains("name")) ->
                titleCol = idx
            dateCol < 0 && (h.contains("sortie") || h.contains("date") || h.contains("parution") || h.contains("annee") || h.contains("year") || h.contains("release")) ->
                dateCol = idx
            readCol < 0 && (h == "lu" || h == "read" || h.contains("statut") || h.contains("status") || h.contains("fait") || h.contains("done")) ->
                readCol = idx
        }
    }

    // Fallback: if no title column found, pick first non-image unused column.
    if (titleCol < 0) {
        val used = setOf(seriesCol, tomeCol, subSeriesCol, dateCol, readCol)
        titleCol = headers.indices.firstOrNull { it !in pureImageCols && it !in used } ?: -1
    }

    return ColumnMapping(
        seriesCol = seriesCol,
        tomeCol = tomeCol,
        titleCol = titleCol,
        subSeriesCol = subSeriesCol,
        dateCol = dateCol,
        readCol = readCol,
    )
}

@OptIn(ExperimentalUuidApi::class)
fun parseReadingOrderTable(
    candidate: NoteTableCandidate,
    libraryItems: List<ComicLibraryItem>,
    includeReadStatus: Boolean,
): ParsedReadingOrderImport {
    val cols = detectColumns(candidate.headers, candidate.rows)
    val fallbackSeries = candidate.tableTitle?.takeIf { it.isNotBlank() } ?: candidate.noteTitle
    val entries = ArrayList<ComicReadingOrderEntryDto>(candidate.rows.size)
    var matchedOwnedCount = 0
    var readCount = 0

    for ((idx, row) in candidate.rows.withIndex()) {
        val rawSeries = if (cols.seriesCol >= 0) cleanTableCellText(row.getOrElse(cols.seriesCol) { "" }) else ""
        val rawTome = if (cols.tomeCol >= 0) cleanTableCellText(row.getOrElse(cols.tomeCol) { "" }) else ""
        val rawTitle = if (cols.titleCol >= 0) cleanTableCellText(row.getOrElse(cols.titleCol) { "" }) else ""
        val rawSub = if (cols.subSeriesCol >= 0) cleanTableCellText(row.getOrElse(cols.subSeriesCol) { "" }) else ""
        val rawDate = if (cols.dateCol >= 0) cleanTableCellText(row.getOrElse(cols.dateCol) { "" }) else ""
        val rawRead = if (cols.readCol >= 0) row.getOrElse(cols.readCol) { "" } else ""

        if (rawSeries.isBlank() && rawTitle.isBlank() && rawTome.isBlank()) continue

        val seriesName = rawSeries.ifBlank { fallbackSeries }
        val title = rawTitle.ifBlank {
            if (rawTome.isNotBlank()) "$seriesName T.$rawTome" else seriesName
        }
        val cleanTome = rawTome
            .removePrefix("T.")
            .removePrefix("T")
            .removePrefix("#")
            .trim()
        val isoDate = normalizeOrderDateKey(rawDate).ifBlank { rawDate }
        val matchedItem = findLibraryItemForReadingOrderEntry(
            seriesName = seriesName,
            tomeNumber = cleanTome,
            title = title,
            libraryItems = libraryItems,
        )
        if (matchedItem != null) matchedOwnedCount++
        val markedRead = includeReadStatus && isReadCellValue(rawRead)
        if (markedRead || matchedItem?.progress?.isRead == true) readCount++

        entries += ComicReadingOrderEntryDto(
            uid = "imp_${idx}_${Uuid.random().toString().take(8)}",
            comicKey = matchedItem?.storedName,
            seriesName = seriesName,
            tomeNumber = cleanTome,
            title = title,
            subSeries = rawSub,
            releaseDateIso = isoDate,
            markedRead = markedRead,
            manualOrder = idx,
        )
    }

    val suggestedTitle = candidate.noteTitle
        .ifBlank { candidate.tableTitle.orEmpty() }
        .ifBlank { fallbackSeries }
    return ParsedReadingOrderImport(
        suggestedTitle = suggestedTitle,
        entries = entries,
        matchedOwnedCount = matchedOwnedCount,
        missingCount = (entries.size - matchedOwnedCount).coerceAtLeast(0),
        readCount = readCount,
    )
}
