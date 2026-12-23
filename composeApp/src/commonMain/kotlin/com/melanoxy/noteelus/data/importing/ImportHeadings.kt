package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.ZipProblem
import com.melanoxy.noteelus.data.services.ZipProblemKind
import com.melanoxy.noteelus.core.notee.NoteeColor
import kotlin.math.abs

internal const val OFFICE_XML_PART_MAX_BYTES = 32L * 1024L * 1024L
private const val OFFICE_MAX_XML_NODES = 3_000_000L

private val MONOSPACE_FONT_KEYWORDS = listOf(
    "courier", "menlo", "monaco", "consolas", "monospace",
    "dejavu sans mono", "liberation mono", "fira code", "jetbrains mono",
    "sf mono", "andale mono", "lucida console", "ubuntu mono",
    "source code pro", "roboto mono", "inconsolata",
)

private val FONT_VARIANT_SUFFIX_REGEX =
    Regex("""-(?:bolditalic|boldoblique|bold|italic|oblique|regular|roman)$""", RegexOption.IGNORE_CASE)

private val LITERAL_BULLET_MARKERS = setOf('•', '◦', '▪', '▫', '‣', '·', '–', '-', '*')

private val QUOTE_STYLE_KEYS = setOf("quote", "intensequote", "quotation", "quotations", "blocktext")
private val CODE_STYLE_KEYS = setOf("code", "sourcecode", "htmlpreformatted", "preformattedtext", "preformatted")

internal fun isMonospaceFamily(name: String): Boolean {
    val lower = name.lowercase()
    return MONOSPACE_FONT_KEYWORDS.any { it in lower }
}

internal fun normalizeFontFamilyKey(name: String?): String? {
    val trimmed = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    var stripped = trimmed
    while (true) {
        val next = FONT_VARIANT_SUFFIX_REGEX.replace(stripped, "")
        if (next == stripped || next.isEmpty()) break
        stripped = next
    }
    return stripped.trim().lowercase().takeIf { it.isNotEmpty() }
}

internal fun normalizeStyleKey(name: String?): String =
    name.orEmpty().replace("_20_", "").filter { !it.isWhitespace() }.lowercase()

internal fun isQuoteStyleName(name: String?): Boolean =
    normalizeStyleKey(name) in QUOTE_STYLE_KEYS

internal fun isCodeStyleName(name: String?): Boolean =
    normalizeStyleKey(name) in CODE_STYLE_KEYS

internal fun headingLevelFromStyleName(name: String?): Int? {
    val key = normalizeStyleKey(name)
    if (key == "title") return 1
    if (key == "subtitle") return 2
    if (key.startsWith("heading")) {
        val suffix = key.removePrefix("heading")
        val n = suffix.toIntOrNull()
        if (n != null && n in 1..9) return n.coerceIn(1, 6)
    }
    return null
}

internal fun isAppleBlockquoteIndents(leftTwips: Int?, rightTwips: Int?): Boolean {
    if (leftTwips == null || rightTwips == null) return false
    return leftTwips >= 400 && rightTwips >= 400 && abs(leftTwips - rightTwips) <= 200
}

internal fun xmlNodeBudget(room: Long): Int {
    if (room <= 0L) return 1
    return minOf(OFFICE_MAX_XML_NODES, maxOf(1L, room / 256L)).toInt()
}

internal fun parseHexRgb24(raw: String?): Int? {
    val cleaned = raw?.trim()?.removePrefix("#") ?: return null
    if (cleaned.length != 6) return null
    return cleaned.toIntOrNull(16)
}

internal fun isWhiteRgb(rgb: Int): Boolean = (rgb and 0xFFFFFF) == 0xFFFFFF

internal fun decodeCssLengthToPt(raw: String?): Float? {
    val s = raw?.trim()?.lowercase() ?: return null
    return when {
        s.endsWith("pt") -> s.removeSuffix("pt").trim().toFloatOrNull()
        s.endsWith("in") -> s.removeSuffix("in").trim().toFloatOrNull()?.times(72f)
        s.endsWith("cm") -> s.removeSuffix("cm").trim().toFloatOrNull()?.times(72f / 2.54f)
        s.endsWith("mm") -> s.removeSuffix("mm").trim().toFloatOrNull()?.times(72f / 25.4f)
        else -> s.toFloatOrNull()
    }?.takeIf { it > 0f && it.isFinite() }
}

internal fun resolveOfficeRunColour(
    rgb: Int,
    losses: LossCounter,
): NoteeColor? = when (val choice = mapColour(rgb)) {
    ColourChoice.Neutral -> null
    is ColourChoice.Mapped -> choice.colour
    ColourChoice.Unmapped -> {
        losses.add(ImportLoss.Colours)
        null
    }
}

internal data class SizedRunMeta(
    val text: String,
    val bold: Boolean,
    val code: Boolean,
    val fontFamily: String?,
    val fontSizePt: Float?,
)

internal data class ParagraphTypographyInput(
    val explicitHeadingLevel: Int?,
    val isCodeBlock: Boolean,
    val isQuote: Boolean,
    val isListItem: Boolean,
    val inTable: Boolean,
    val hasLineBreak: Boolean,
    val hasPicture: Boolean,
    val runs: List<SizedRunMeta>,
)

internal fun headingLevelFromRatio(sizePt: Float, bodySizePt: Float): Int? {
    if (bodySizePt <= 0f || sizePt <= bodySizePt + 0.05f) return null
    val r = sizePt / bodySizePt
    return when {
        r >= 1.8f -> 1
        r >= 1.4f -> 2
        r >= 1.15f -> 3
        else -> 4
    }
}

// Determines body size, infers heading-by-size paragraphs, and detects whether non-heading non-code text changes font or size.
internal fun analyzeTypography(
    paragraphs: List<ParagraphTypographyInput>,
    defaultFontFamily: String?,
    defaultFontSizePt: Float = 11f,
): Pair<List<Int?>, Boolean> {
    val sizeCharCounts = HashMap<Int, Int>()
    for (p in paragraphs) {
        if (p.explicitHeadingLevel != null || p.isCodeBlock) continue
        for (r in p.runs) {
            if (r.code) continue
            val visibleChars = r.text.count { !it.isWhitespace() }
            if (visibleChars == 0) continue
            val pt = r.fontSizePt ?: defaultFontSizePt
            val key = (pt * 100f).toInt()
            sizeCharCounts[key] = (sizeCharCounts[key] ?: 0) + visibleChars
        }
    }
    val bodySizePt = if (sizeCharCounts.isEmpty()) {
        defaultFontSizePt
    } else {
        val defaultKey = (defaultFontSizePt * 100f).toInt()
        val bestKey = sizeCharCounts.entries.maxWith { a, b ->
            when {
                a.value != b.value -> a.value.compareTo(b.value)
                a.key == defaultKey -> 1
                b.key == defaultKey -> -1
                else -> b.key.compareTo(a.key)
            }
        }.key
        bestKey / 100f
    }

    val inferredHeadings = paragraphs.map { p ->
        if (p.explicitHeadingLevel != null) return@map p.explicitHeadingLevel
        if (p.isCodeBlock || p.isQuote || p.isListItem || p.inTable || p.hasLineBreak || p.hasPicture) return@map null
        val plainLen = p.runs.sumOf { it.text.length }.let { len ->
            if (len == 0) 0 else p.runs.joinToString("") { it.text }.trim().length
        }
        if (plainLen !in 1..200) return@map null
        val visibleRuns = p.runs.filter { r -> r.text.any { !it.isWhitespace() } }
        if (visibleRuns.isEmpty() || visibleRuns.any { !it.bold }) return@map null

        val runSizes = HashMap<Int, Int>()
        for (r in visibleRuns) {
            val pt = r.fontSizePt ?: defaultFontSizePt
            val key = (pt * 100f).toInt()
            runSizes[key] = (runSizes[key] ?: 0) + r.text.count { !it.isWhitespace() }
        }
        val dominantSizePt = runSizes.maxByOrNull { it.value }!!.key / 100f
        headingLevelFromRatio(dominantSizePt, bodySizePt)
    }

    // Recalculate body font and check FontsAndSizes excluding all final headings and code.
    val normalizedDefaultFont = normalizeFontFamilyKey(defaultFontFamily)
    val fontCharCounts = HashMap<String, Int>()
    val finalSizeCounts = HashMap<Int, Int>()
    var hasUnstyledFontChars = 0

    for (idx in paragraphs.indices) {
        val p = paragraphs[idx]
        if (inferredHeadings[idx] != null || p.isCodeBlock) continue
        for (r in p.runs) {
            if (r.code) continue
            val visibleChars = r.text.count { !it.isWhitespace() }
            if (visibleChars == 0) continue
            val ptKey = ((r.fontSizePt ?: defaultFontSizePt) * 100f).toInt()
            finalSizeCounts[ptKey] = (finalSizeCounts[ptKey] ?: 0) + visibleChars
            val famKey = normalizeFontFamilyKey(r.fontFamily) ?: normalizedDefaultFont
            if (famKey != null) {
                fontCharCounts[famKey] = (fontCharCounts[famKey] ?: 0) + visibleChars
            } else {
                hasUnstyledFontChars += visibleChars
            }
        }
    }

    val finalBodySizeKey = if (finalSizeCounts.isEmpty()) {
        (bodySizePt * 100f).toInt()
    } else {
        finalSizeCounts.maxBy { it.value }.key
    }
    val dominantFontKey: String? = if (hasUnstyledFontChars > (fontCharCounts.values.maxOrNull() ?: 0)) {
        null
    } else {
        fontCharCounts.maxByOrNull { it.value }?.key
    }

    var hasOtherFontOrSize = false
    for (idx in paragraphs.indices) {
        val p = paragraphs[idx]
        if (inferredHeadings[idx] != null || p.isCodeBlock) continue
        for (r in p.runs) {
            if (r.code) continue
            if (r.text.none { !it.isWhitespace() }) continue
            val ptKey = ((r.fontSizePt ?: defaultFontSizePt) * 100f).toInt()
            if (abs(ptKey - finalBodySizeKey) > 5) {
                hasOtherFontOrSize = true
                break
            }
            val famKey = normalizeFontFamilyKey(r.fontFamily) ?: normalizedDefaultFont
            if (famKey != dominantFontKey) {
                hasOtherFontOrSize = true
                break
            }
        }
        if (hasOtherFontOrSize) break
    }

    return inferredHeadings to hasOtherFontOrSize
}

internal data class LiteralListMatch(
    val level: Int,
    val kind: ItemKind,
    val number: Int?,
    val strippedPieces: List<InlinePiece>,
)

// Detects Apple-style literal bullet/numbered list items whose runs preserve literal tabs prior to tab normalization.
internal fun detectLiteralListMarker(
    pieces: List<InlinePiece>,
    leftIndentTwips: Int,
): LiteralListMatch? {
    if (leftIndentTwips < 360) return null
    val fullText = buildString {
        for (piece in pieces) {
            if (piece is InlinePiece.Text) append(piece.text) else return@buildString
        }
    }
    if (fullText.isEmpty()) return null
    var idx = if (fullText[0] == '\t') 1 else 0
    if (idx >= fullText.length) return null

    val kind: ItemKind
    val number: Int?
    val first = fullText[idx]
    if (first in LITERAL_BULLET_MARKERS) {
        idx++
        if (idx >= fullText.length || fullText[idx] != '\t') return null
        idx++
        kind = ItemKind.Bullet
        number = null
    } else if (first in '0'..'9') {
        val numStart = idx
        while (idx < fullText.length && fullText[idx] in '0'..'9' && idx - numStart < 3) idx++
        val digits = fullText.substring(numStart, idx).toIntOrNull() ?: return null
        if (idx < fullText.length && (fullText[idx] == '.' || fullText[idx] == ')')) idx++
        if (idx >= fullText.length || fullText[idx] != '\t') return null
        idx++
        kind = ItemKind.Numbered
        number = digits
    } else {
        return null
    }

    val level = ((leftIndentTwips / 720) - 1).coerceIn(0, 7)
    val stripped = dropLeadingCharsFromPieces(pieces, idx)
    return LiteralListMatch(level, kind, number, stripped)
}

internal fun dropLeadingCharsFromPieces(pieces: List<InlinePiece>, charsToDrop: Int): List<InlinePiece> {
    if (charsToDrop <= 0) return pieces
    var remaining = charsToDrop
    val out = ArrayList<InlinePiece>(pieces.size)
    for (piece in pieces) {
        if (remaining <= 0) {
            out += piece
            continue
        }
        if (piece is InlinePiece.Text) {
            if (piece.text.length <= remaining) {
                remaining -= piece.text.length
            } else {
                out += piece.copy(text = piece.text.substring(remaining))
                remaining = 0
            }
        } else {
            remaining = 0
            out += piece
        }
    }
    return out
}

internal fun convertTabsToSpacesInPieces(pieces: List<InlinePiece>): List<InlinePiece> =
    pieces.map { piece ->
        if (piece is InlinePiece.Text && '\t' in piece.text) {
            piece.copy(text = piece.text.replace('\t', ' '))
        } else {
            piece
        }
    }

internal fun resolveRelativeZipPath(baseDir: String, rawTarget: String): String? {
    val cleanTarget = rawTarget.trim().replace('\\', '/')
    if (cleanTarget.isEmpty()) return null
    val combined = if (cleanTarget.startsWith('/')) {
        cleanTarget.removePrefix("/")
    } else if (baseDir.isEmpty()) {
        cleanTarget
    } else {
        "$baseDir/$cleanTarget"
    }
    val segments = ArrayList<String>()
    for (part in combined.split('/')) {
        when (part) {
            "", "." -> Unit
            ".." -> if (segments.isEmpty()) return null else segments.removeAt(segments.lastIndex)
            else -> segments += part
        }
    }
    return segments.joinToString("/").takeIf { it.isNotEmpty() }
}

internal fun isParagraphTextEmptyAndBlank(pieces: List<InlinePiece>): Boolean {
    for (piece in pieces) when (piece) {
        is InlinePiece.Picture -> return false
        is InlinePiece.Text -> if (piece.text.any { !it.isWhitespace() }) return false
        InlinePiece.Break -> Unit
    }
    return true
}

internal sealed interface XmlPartResult {
    class Ok(val doc: XmlDocument) : XmlPartResult
    class Refuse(val why: ImportRefusal) : XmlPartResult
}

internal sealed interface OptionalXmlResult {
    class Ok(val doc: XmlDocument) : OptionalXmlResult
    data object Skipped : OptionalXmlResult
    data object TooBig : OptionalXmlResult
}

// Tracks declared uncompressed XML and picture byte totals against room / 2 before inflating entries.
internal class OfficeZipBudget(
    private val room: Long,
    private val zipByteSize: Long,
) {
    private var xmlBytes = 0L
    private var pictureBytes = 0L

    fun tryReserveXml(entry: ZipArchive.Entry): Boolean {
        val size = entry.size
        if (size < 0L || size > OFFICE_XML_PART_MAX_BYTES) return false
        xmlBytes += size
        return !isOverBudget()
    }

    fun tryReservePicture(entry: ZipArchive.Entry): Boolean {
        val size = entry.size
        if (size < 0L) return false
        pictureBytes += size
        return !isOverBudget()
    }

    private fun isOverBudget(): Boolean {
        val limit = room / 2L
        if (limit <= 0L) return true
        if (zipByteSize > limit) return true
        if (xmlBytes > limit / 8L + 1L) return true
        if (pictureBytes > limit / 3L + 1L) return true
        return zipByteSize + 8L * xmlBytes + 3L * pictureBytes > limit
    }
}

internal fun buildNormalizedEntryMap(archive: ZipArchive): Map<String, ZipArchive.Entry> {
    val map = LinkedHashMap<String, ZipArchive.Entry>(archive.entries.size)
    for (entry in archive.entries) {
        if (entry.isDirectory) continue
        val norm = entry.path.replace('\\', '/').trimStart('/')
        if (norm.isNotEmpty()) map[norm] = entry
    }
    return map
}

internal fun readRequiredXmlPart(
    entry: ZipArchive.Entry,
    budget: OfficeZipBudget,
    nodeBudget: Int,
): XmlPartResult {
    if (!budget.tryReserveXml(entry)) return XmlPartResult.Refuse(ImportRefusal.TooBig)
    val bytes = try {
        entry.bytes()
    } catch (e: ZipProblem) {
        return XmlPartResult.Refuse(
            when (e.kind) {
                ZipProblemKind.TooBig -> ImportRefusal.TooBig
                ZipProblemKind.Unreadable, ZipProblemKind.Unsafe -> ImportRefusal.Unreadable
            }
        )
    }
    return try {
        val text = decodeXmlBytes(bytes)
        XmlPartResult.Ok(parseXml(text, maxNodes = nodeBudget))
    } catch (_: ImportTooBigException) {
        XmlPartResult.Refuse(ImportRefusal.TooBig)
    } catch (_: XmlParseException) {
        XmlPartResult.Refuse(ImportRefusal.Unreadable)
    }
}

internal fun readOptionalXmlPart(
    entry: ZipArchive.Entry,
    budget: OfficeZipBudget,
    nodeBudget: Int,
): OptionalXmlResult {
    if (!budget.tryReserveXml(entry)) return OptionalXmlResult.TooBig
    val bytes = try {
        entry.bytes()
    } catch (e: ZipProblem) {
        return when (e.kind) {
            ZipProblemKind.TooBig -> OptionalXmlResult.TooBig
            ZipProblemKind.Unreadable, ZipProblemKind.Unsafe -> OptionalXmlResult.Skipped
        }
    }
    return try {
        val text = decodeXmlBytes(bytes)
        OptionalXmlResult.Ok(parseXml(text, maxNodes = nodeBudget))
    } catch (_: ImportTooBigException) {
        OptionalXmlResult.TooBig
    } catch (_: XmlParseException) {
        OptionalXmlResult.Skipped
    }
}

internal fun attrByLocal(el: XmlElement, localAttr: String): String? {
    for ((k, v) in el.attributes) {
        if (k == localAttr || k.substringAfter(':') == localAttr) return v
    }
    return null
}

internal data class OfficeListSpec(
    val listKey: String,
    val level: Int,
    val kind: ItemKind,
    val startNumber: Int,
    val literalNumber: Int? = null,
    val checked: Boolean? = null,
)

internal data class OfficeRawPara(
    val explicitHeadingLevel: Int?,
    val isCodeStyle: Boolean,
    val isQuoteStyle: Boolean,
    val isAppleQuote: Boolean,
    val explicitList: OfficeListSpec?,
    val leftIndentTwips: Int?,
    val inTable: Boolean,
    val hasBorderOrHr: Boolean,
    val checkboxCheckedHint: Boolean?,
    val runsMeta: List<SizedRunMeta>,
    val pieces: List<InlinePiece>,
    val alignment: TableAlignment,
)

internal data class OfficeRawCell(
    val paragraphs: List<OfficeRawPara>,
    val alignment: TableAlignment,
    val hasNonEmptyContent: Boolean,
)

internal sealed interface OfficeRawBlock {
    class Para(val para: OfficeRawPara) : OfficeRawBlock
    class Table(val rows: List<List<OfficeRawCell>>) : OfficeRawBlock
    data object Rule : OfficeRawBlock
}

private data class ClassifiedOfficePara(
    val explicitHeadingLevel: Int?,
    val isCodeBlock: Boolean,
    val isQuote: Boolean,
    val listInfo: OfficeListSpec?,
    val inTable: Boolean,
    val hasLineBreak: Boolean,
    val hasPicture: Boolean,
    val hasBorderOrHr: Boolean,
    val pieces: List<InlinePiece>,
    val runsMeta: List<SizedRunMeta>,
)

private class OfficeNumberingRunTracker {
    private val activeLevels = HashSet<Int>()

    fun reset() {
        activeLevels.clear()
    }

    fun clearAtAndDeeper(level: Int) {
        activeLevels.removeAll { it >= level }
    }

    fun nextStartNumber(level: Int, startValue: Int): Int? {
        activeLevels.removeAll { it > level }
        return if (activeLevels.add(level)) startValue.coerceAtLeast(1) else null
    }
}

private data class OfficeCheckboxStripResult(
    val checked: Boolean,
    val pieces: List<InlinePiece>,
)

private fun stripLeadingOfficeCheckbox(pieces: List<InlinePiece>, checkedHint: Boolean?): OfficeCheckboxStripResult? {
    val combinedText = buildString {
        for (piece in pieces) {
            if (piece is InlinePiece.Text) append(piece.text) else break
        }
    }
    val trimmed = combinedText.trimStart(' ', '\t', '\u00A0')
    val leadingWhitespace = combinedText.length - trimmed.length
    val glyphChecked = when (trimmed.firstOrNull()) {
        '☑', '☒' -> true
        '☐' -> false
        else -> null
    }
    if (checkedHint == null && glyphChecked == null) return null

    var stripped = pieces
    if (glyphChecked != null) {
        var drop = leadingWhitespace + 1
        if (trimmed.length > 1 && (trimmed[1] == ' ' || trimmed[1] == '\t' || trimmed[1] == '\u00A0')) {
            drop++
        }
        stripped = dropLeadingCharsFromPieces(pieces, drop)
    } else if (leadingWhitespace > 0) {
        stripped = dropLeadingCharsFromPieces(pieces, leadingWhitespace)
    }
    return OfficeCheckboxStripResult(checked = checkedHint ?: glyphChecked!!, pieces = stripped)
}

private fun trimLeadingRunMeta(pieces: List<InlinePiece>, orig: List<SizedRunMeta>): List<SizedRunMeta> {
    val droppedTotal = (orig.sumOf { it.text.length } - pieces.sumOf { if (it is InlinePiece.Text) it.text.length else 0 })
        .coerceAtLeast(0)
    if (droppedTotal == 0) return orig
    var skip = droppedTotal
    val out = ArrayList<SizedRunMeta>(orig.size)
    for (m in orig) {
        if (skip <= 0) {
            out += m
        } else if (m.text.length <= skip) {
            skip -= m.text.length
        } else {
            out += m.copy(text = m.text.substring(skip))
            skip = 0
        }
    }
    return out
}

private fun extractPlainCodeFromPieces(pieces: List<InlinePiece>): String =
    buildString {
        for (p in pieces) when (p) {
            is InlinePiece.Text -> append(p.text)
            InlinePiece.Break -> append('\n')
            is InlinePiece.Picture -> Unit
        }
    }.trimEnd('\n', '\r')

private fun computeOfficeTableColumnAlignments(colCount: Int, rows: List<List<OfficeRawCell>>): List<TableAlignment> {
    if (colCount <= 0) return emptyList()
    val useHeaderOnly = rows.size <= 1
    val rowRange = if (useHeaderOnly) rows.indices else 1 until rows.size
    return List(colCount) { col ->
        var center = 0
        var right = 0
        var none = 0
        for (r in rowRange) {
            val cell = rows[r].getOrNull(col) ?: continue
            if (!cell.hasNonEmptyContent) continue
            when (cell.alignment) {
                TableAlignment.Center -> center++
                TableAlignment.Right -> right++
                TableAlignment.None, TableAlignment.Left -> none++
            }
        }
        when {
            center > right && center > none -> TableAlignment.Center
            right > center && right > none -> TableAlignment.Right
            else -> TableAlignment.None
        }
    }
}

// Classifies paragraphs, runs typography analysis (body size, headings-by-size, FontsAndSizes), and groups blocks.
internal fun assembleOfficeBlocks(
    rawBlocks: List<OfficeRawBlock>,
    defaultFontFamily: String?,
    defaultFontSizePt: Float,
    allowLiteralLists: Boolean,
    allowCheckboxGlyphs: Boolean,
    losses: LossCounter,
): List<ImportBlock> {
    val roles = ArrayList<ClassifiedOfficePara>()
    val bodyParaIndices = HashMap<OfficeRawBlock.Para, Int>()

    fun registerPara(para: OfficeRawPara): Int {
        val idx = roles.size
        val hasLineBreak = para.pieces.any { it is InlinePiece.Break }
        val hasPicture = para.pieces.any { it is InlinePiece.Picture }
        val isBlank = isParagraphTextEmptyAndBlank(para.pieces)
        val isQuote = !isBlank && para.explicitHeadingLevel == null &&
            (para.isQuoteStyle || para.isAppleQuote) && para.explicitList == null && !para.inTable
        val isAllMono = !isBlank && para.runsMeta.any { it.text.any { ch -> !ch.isWhitespace() } } &&
            para.runsMeta.all { it.code || it.text.all { ch -> ch.isWhitespace() } }
        val isCode = !isBlank && !para.inTable && para.explicitHeadingLevel == null && para.explicitList == null && !isQuote &&
            (para.isCodeStyle || isAllMono)

        var listInfo = para.explicitList
        var effectivePieces = para.pieces
        var markerStripped = false
        if (allowLiteralLists && listInfo == null && !para.inTable && !isBlank &&
            para.explicitHeadingLevel == null && !isCode && !isQuote && !hasLineBreak && !hasPicture
        ) {
            val match = detectLiteralListMarker(para.pieces, para.leftIndentTwips ?: 0)
            if (match != null) {
                markerStripped = true
                effectivePieces = match.strippedPieces
                listInfo = OfficeListSpec(
                    listKey = "literal",
                    level = match.level,
                    kind = match.kind,
                    startNumber = match.number ?: 1,
                    literalNumber = match.number,
                )
            }
        }

        if (listInfo != null && (allowCheckboxGlyphs || para.checkboxCheckedHint != null)) {
            val checkStripped = stripLeadingOfficeCheckbox(effectivePieces, para.checkboxCheckedHint)
            if (checkStripped != null) {
                markerStripped = true
                effectivePieces = checkStripped.pieces
                listInfo = listInfo.copy(kind = ItemKind.Check, checked = checkStripped.checked, literalNumber = null)
            }
        }

        val runsForTypo = if (markerStripped) trimLeadingRunMeta(effectivePieces, para.runsMeta) else para.runsMeta
        roles += ClassifiedOfficePara(
            explicitHeadingLevel = para.explicitHeadingLevel,
            isCodeBlock = isCode,
            isQuote = isQuote,
            listInfo = listInfo,
            inTable = para.inTable,
            hasLineBreak = hasLineBreak,
            hasPicture = hasPicture,
            hasBorderOrHr = para.hasBorderOrHr,
            pieces = effectivePieces,
            runsMeta = runsForTypo,
        )
        return idx
    }

    for (rb in rawBlocks) {
        when (rb) {
            is OfficeRawBlock.Rule -> Unit
            is OfficeRawBlock.Para -> bodyParaIndices[rb] = registerPara(rb.para)
            is OfficeRawBlock.Table -> {
                for (row in rb.rows) {
                    for (cell in row) {
                        for (cp in cell.paragraphs) {
                            registerPara(cp)
                        }
                    }
                }
            }
        }
    }

    val typoInputs = roles.map { role ->
        ParagraphTypographyInput(
            explicitHeadingLevel = role.explicitHeadingLevel,
            isCodeBlock = role.isCodeBlock,
            isQuote = role.isQuote,
            isListItem = role.listInfo != null,
            inTable = role.inTable,
            hasLineBreak = role.hasLineBreak,
            hasPicture = role.hasPicture,
            runs = role.runsMeta,
        )
    }
    val (headingLevels, hasFontOrSizeChange) = analyzeTypography(
        paragraphs = typoInputs,
        defaultFontFamily = defaultFontFamily,
        defaultFontSizePt = defaultFontSizePt,
    )
    if (hasFontOrSizeChange) {
        losses.add(ImportLoss.FontsAndSizes)
    }

    val blocks = ArrayList<ImportBlock>()
    val pendingListItems = ArrayList<ListItem>()
    var activeListKey: String? = null
    val listTracker = OfficeNumberingRunTracker()
    val pendingQuote = ArrayList<List<InlinePiece>>()
    val pendingCode = ArrayList<String>()

    fun flushList() {
        if (pendingListItems.isNotEmpty()) {
            blocks += ImportBlock.ItemList(pendingListItems.toList())
            pendingListItems.clear()
            activeListKey = null
            listTracker.reset()
        }
    }

    fun flushQuote() {
        if (pendingQuote.isNotEmpty()) {
            blocks += ImportBlock.Quote(pendingQuote.toList())
            pendingQuote.clear()
        }
    }

    fun flushCode() {
        if (pendingCode.isNotEmpty()) {
            blocks += ImportBlock.Code(pendingCode.joinToString("\n"))
            pendingCode.clear()
        }
    }

    for (rb in rawBlocks) {
        when (rb) {
            is OfficeRawBlock.Rule -> {
                flushList()
                flushQuote()
                flushCode()
                blocks += ImportBlock.Rule
            }

            is OfficeRawBlock.Para -> {
                val idx = bodyParaIndices[rb]!!
                val role = roles[idx]
                val headingLevel = headingLevels[idx]
                val cleanPieces = if (role.isCodeBlock) {
                    role.pieces
                } else {
                    convertTabsToSpacesInPieces(role.pieces)
                }

                if (isParagraphTextEmptyAndBlank(cleanPieces)) {
                    if (role.hasBorderOrHr) {
                        flushList()
                        flushQuote()
                        flushCode()
                        blocks += ImportBlock.Rule
                    }
                    continue
                }

                when {
                    headingLevel != null -> {
                        flushList()
                        flushQuote()
                        flushCode()
                        blocks += ImportBlock.Heading(headingLevel, cleanPieces)
                    }
                    role.isCodeBlock -> {
                        flushList()
                        flushQuote()
                        pendingCode += extractPlainCodeFromPieces(cleanPieces)
                    }
                    role.isQuote -> {
                        flushList()
                        flushCode()
                        pendingQuote += cleanPieces
                    }
                    role.listInfo != null -> {
                        flushQuote()
                        flushCode()
                        val info = role.listInfo
                        if (activeListKey != null && activeListKey != info.listKey) {
                            flushList()
                        }
                        // Literal markers have no list of their own: a first-level item that changes from
                        // a bullet to a number (or back) starts another list, as Word's two lists would
                        if (info.listKey == "literal" && info.level == 0) {
                            val before = pendingListItems.lastOrNull { it.level == 0 }
                            if (before != null && (before.kind == ItemKind.Numbered) != (info.kind == ItemKind.Numbered)) {
                                flushList()
                            }
                        }
                        activeListKey = info.listKey
                        val number = when (info.kind) {
                            ItemKind.Numbered -> info.literalNumber ?: listTracker.nextStartNumber(info.level, info.startNumber)
                            ItemKind.Bullet, ItemKind.Check -> {
                                listTracker.clearAtAndDeeper(info.level)
                                null
                            }
                        }
                        pendingListItems += ListItem(
                            level = info.level,
                            kind = info.kind,
                            number = number,
                            checked = info.checked == true,
                            content = cleanPieces,
                        )
                    }
                    else -> {
                        flushList()
                        flushQuote()
                        flushCode()
                        blocks += ImportBlock.Paragraph(cleanPieces)
                    }
                }
            }

            is OfficeRawBlock.Table -> {
                flushList()
                flushQuote()
                flushCode()
                val rowLists = rb.rows.map { row ->
                    row.map { cell ->
                        val joined = ArrayList<InlinePiece>()
                        for (cp in cell.paragraphs) {
                            val normalized = convertTabsToSpacesInPieces(cp.pieces)
                            if (isParagraphTextEmptyAndBlank(normalized)) continue
                            if (joined.isNotEmpty()) joined += InlinePiece.Text(" ")
                            joined += normalized
                        }
                        joined
                    }
                }
                val colCount = rb.rows.maxOfOrNull { it.size } ?: 0
                val alignments = computeOfficeTableColumnAlignments(colCount, rb.rows)
                blocks += ImportBlock.Table(rowLists, alignments)
            }
        }
    }

    flushList()
    flushQuote()
    flushCode()
    return blocks
}

private val HYPERLINK_INSTR_QUOTED_REGEX =
    Regex("""^\s*HYPERLINK\b.*?"([^"]+)"""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val HYPERLINK_INSTR_ANCHOR_SWITCH_REGEX =
    Regex("""^\s*HYPERLINK\s+\\l\b""", RegexOption.IGNORE_CASE)
private val HYPERLINK_INSTR_BARE_REGEX =
    Regex("""^\s*HYPERLINK\s+(?:\\[a-z]\s+)*([^\s"]+)""", RegexOption.IGNORE_CASE)

internal fun extractHyperlinkFromInstr(instr: String): String? {
    val trimmed = instr.trim()
    if (!trimmed.startsWith("HYPERLINK", ignoreCase = true)) return null
    if (HYPERLINK_INSTR_ANCHOR_SWITCH_REGEX.containsMatchIn(trimmed) &&
        !trimmed.contains("http", ignoreCase = true)
    ) {
        return null
    }
    HYPERLINK_INSTR_QUOTED_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    HYPERLINK_INSTR_BARE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        ?.takeUnless { it.startsWith('\\') }
        ?.let { return it }
    return null
}
