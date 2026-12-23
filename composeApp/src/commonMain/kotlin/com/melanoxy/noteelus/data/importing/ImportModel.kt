package com.melanoxy.noteelus.data.importing

import com.melanoxy.noteelus.core.notee.NoteeColor
import kotlin.math.abs

enum class ImportLoss {
    Footnotes,
    Comments,
    TextBoxes,
    TrackedChanges,
    HeadersAndFooters,
    Formulas,
    RemotePictures,
    PicturesNotKept,
    FontsAndSizes,
    PageLayout,
    MergedCells,
    StylesNotKept,
    Colours,
    ActiveContent,
    Drawings,
    LinksNotKept,
    NestedTables,
    PagesWithoutText,
    TextNotRead,
    Annotations,
    TablesFlattened,
    CutShort,
}

class ImportedPicture(val name: String, val bytes: ByteArray)

class ImportedText(
    val text: String,
    val losses: Map<ImportLoss, Int>,
)

class ImportedDocument internal constructor(
    val title: String?,
    val pictures: List<ImportedPicture>,
    readerLosses: Map<ImportLoss, Int>,
    internal val blocks: List<ImportBlock>,
) {
    constructor(
        title: String?,
        pictures: List<ImportedPicture>,
        losses: Map<ImportLoss, Int>,
    ) : this(title, pictures, losses, emptyList())

    /** Reader-detected losses only; use [render] to obtain reader plus writer losses together. */
    val losses: Map<ImportLoss, Int> = readerLosses.filterValues { it > 0 }

    fun render(embedOf: (index: Int) -> String?): ImportedText {
        val written = writeImportDocument(blocks, embedOf)
        if (written.losses.isEmpty()) return ImportedText(written.text, losses)
        val merged = LinkedHashMap<ImportLoss, Int>(losses.size + written.losses.size)
        for (kind in ImportLoss.entries) {
            val total = (losses[kind] ?: 0) + (written.losses[kind] ?: 0)
            if (total > 0) merged[kind] = total
        }
        return ImportedText(written.text, merged)
    }

    fun text(embedOf: (index: Int) -> String?): String = render(embedOf).text
}

sealed interface ImportOutcome
class ImportedNote(val document: ImportedDocument) : ImportOutcome
class ImportVerbatim(val text: String) : ImportOutcome
class ImportRefused(val why: ImportRefusal) : ImportOutcome

enum class ImportRefusal { Unreadable, TooBig, OldWord, Empty, Encrypted, NothingReadable }

internal class ImportTooBigException(message: String) : Exception(message)

internal enum class ItemKind { Bullet, Numbered, Check }

internal enum class TableAlignment { None, Left, Center, Right }

internal data class TextStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val highlight: Boolean = false,
    val colour: NoteeColor? = null,
    val code: Boolean = false,
    val link: String? = null,
) {
    val isPlain: Boolean
        get() = !bold && !italic && !underline && !strike && !highlight && colour == null && !code && link == null
}

internal sealed interface InlinePiece {
    data class Text(val text: String, val style: TextStyle = TextStyle()) : InlinePiece
    data object Break : InlinePiece
    data class Picture(val index: Int, val alt: String = "") : InlinePiece
}

internal data class ListItem(
    val level: Int,
    val kind: ItemKind,
    val number: Int? = null,
    val checked: Boolean = false,
    val content: List<InlinePiece>,
)

internal sealed interface ImportBlock {
    data class Heading(val level: Int, val content: List<InlinePiece>) : ImportBlock
    data class Paragraph(val content: List<InlinePiece>) : ImportBlock
    data class ItemList(val items: List<ListItem>) : ImportBlock
    data class Quote(val paragraphs: List<List<InlinePiece>>) : ImportBlock
    data class Code(val text: String, val language: String = "") : ImportBlock
    data class Table(
        val rows: List<List<List<InlinePiece>>>,
        val alignments: List<TableAlignment>,
    ) : ImportBlock

    data object Rule : ImportBlock
}

internal class LossCounter {
    private val counts = LinkedHashMap<ImportLoss, Int>()

    fun add(loss: ImportLoss, delta: Int = 1) {
        if (delta <= 0) return
        counts[loss] = (counts[loss] ?: 0) + delta
    }

    fun snapshot(): Map<ImportLoss, Int> {
        if (counts.isEmpty()) return emptyMap()
        val ordered = LinkedHashMap<ImportLoss, Int>(counts.size)
        for (kind in ImportLoss.entries) {
            val v = counts[kind] ?: 0
            if (v > 0) ordered[kind] = v
        }
        return ordered
    }
}

internal const val MAX_IMPORTED_PICTURES = 300

internal fun sniffPictureExtension(bytes: ByteArray): String? {
    if (bytes.size >= 4 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
    ) return "png"

    if (bytes.size >= 3 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte() &&
        bytes[2] == 0xFF.toByte()
    ) return "jpg"

    if (bytes.size >= 4 &&
        bytes[0] == 'G'.code.toByte() &&
        bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() &&
        bytes[3] == '8'.code.toByte()
    ) return "gif"

    if (bytes.size >= 12 &&
        bytes.matchesAsciiAt(0, "RIFF") &&
        bytes.matchesAsciiAt(8, "WEBP")
    ) return "webp"

    if (bytes.size >= 12 && bytes.matchesAsciiAt(4, "ftyp") &&
        (bytes.matchesAsciiAt(8, "heic") || bytes.matchesAsciiAt(8, "heix") || bytes.matchesAsciiAt(8, "mif1"))
    ) return "heic"

    return null
}

private fun ByteArray.matchesAsciiAt(offset: Int, ascii: String): Boolean {
    if (offset + ascii.length > size) return false
    for (i in ascii.indices) {
        if (this[offset + i] != ascii[i].code.toByte()) return false
    }
    return true
}

internal class PictureCollector {
    private val items = mutableListOf<ImportedPicture>()
    val pictures: List<ImportedPicture> get() = items

    fun add(bytes: ByteArray, suggestedName: String? = null, losses: LossCounter): Int? {
        val ext = sniffPictureExtension(bytes)
        if (ext == null) {
            losses.add(ImportLoss.PicturesNotKept)
            return null
        }
        if (items.size >= MAX_IMPORTED_PICTURES) {
            losses.add(ImportLoss.CutShort)
            return null
        }
        val index = items.size
        val base = sanitizedBaseName(suggestedName, index + 1)
        items += ImportedPicture("$base.$ext", bytes)
        return index
    }

    private fun sanitizedBaseName(raw: String?, fallbackNumber: Int): String {
        val leaf = raw?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
        val stem = if ('.' in leaf) leaf.substringBeforeLast('.') else leaf
        val cleaned = buildString {
            for (ch in stem) {
                if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == ' ') append(ch)
            }
        }.trim()
        return cleaned.ifEmpty { "image-$fallbackNumber" }
    }
}

internal sealed interface ColourChoice {
    data object Neutral : ColourChoice
    data class Mapped(val colour: NoteeColor) : ColourChoice
    data object Unmapped : ColourChoice
}

// Converts an 0xRRGGBB colour to a Notee palette colour or flags chromatic hues outside Red/Green/Blue.
internal fun mapColour(rgb: Int): ColourChoice {
    val r = ((rgb ushr 16) and 0xFF) / 255.0
    val g = ((rgb ushr 8) and 0xFF) / 255.0
    val b = (rgb and 0xFF) / 255.0
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val lightness = (max + min) / 2.0
    val saturation = if (delta == 0.0) 0.0 else delta / (1.0 - abs(2.0 * lightness - 1.0))

    if (saturation < 0.25 || lightness < 0.15 || lightness > 0.9) return ColourChoice.Neutral

    val rawHue = when {
        delta == 0.0 -> 0.0
        max == r -> 60.0 * (((g - b) / delta) % 6.0)
        max == g -> 60.0 * (((b - r) / delta) + 2.0)
        else -> 60.0 * (((r - g) / delta) + 4.0)
    }
    val hue = if (rawHue < 0.0) rawHue + 360.0 else rawHue

    return when {
        hueDistance(hue, 0.0) <= 40.0 -> ColourChoice.Mapped(NoteeColor.Red)
        hueDistance(hue, 120.0) <= 40.0 -> ColourChoice.Mapped(NoteeColor.Green)
        hueDistance(hue, 240.0) <= 40.0 -> ColourChoice.Mapped(NoteeColor.Blue)
        else -> ColourChoice.Unmapped
    }
}

private fun hueDistance(a: Double, b: Double): Double {
    val diff = abs(a - b)
    return minOf(diff, 360.0 - diff)
}

internal fun plainTextOf(pieces: List<InlinePiece>): String = buildString {
    for (piece in pieces) when (piece) {
        is InlinePiece.Text -> append(piece.text)
        InlinePiece.Break -> append(' ')
        is InlinePiece.Picture -> Unit
    }
}.trim()

private val MULTI_SPACE_REGEX = Regex("\\s+")

internal fun firstHeadingText(blocks: List<ImportBlock>): String? {
    for (block in blocks) {
        if (block is ImportBlock.Heading) {
            val text = plainTextOf(block.content).replace(MULTI_SPACE_REGEX, " ").trim()
            if (text.isNotEmpty()) return text
        }
    }
    return null
}
