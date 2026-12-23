package com.melanoxy.noteelus.core.notee.whiteboard

import com.melanoxy.noteelus.core.common.normalizeHexColor
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

const val WHITEBOARD_SCHEMA_VERSION = 1
const val WHITEBOARD_DEFAULT_HEIGHT_DP = 400
const val WHITEBOARD_MIN_HEIGHT_DP = 180
const val WHITEBOARD_MAX_HEIGHT_DP = 720
const val WHITEBOARD_DEFAULT_GRID_SIZE = 24f

@Serializable
enum class BoardBackdrop {
    DOTS,
    GRID,
    BLANK,
}

@Serializable
data class BoardCamera(
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
)

@Serializable(with = BoardColorSerializer::class)
sealed class BoardColor(val name: String) {
    data object DEFAULT : BoardColor("DEFAULT")
    data object ACCENT : BoardColor("ACCENT")
    data object CORAL : BoardColor("CORAL")
    data object BLUE : BoardColor("BLUE")
    data object GREEN : BoardColor("GREEN")
    data object VIOLET : BoardColor("VIOLET")
    data object GOLD : BoardColor("GOLD")
    data object RED : BoardColor("RED")
    data object TEAL : BoardColor("TEAL")
    data object GRAY : BoardColor("GRAY")
    data object NONE : BoardColor("NONE")
    data class Custom(val hex: String) : BoardColor(normalizeHexColor(hex) ?: "#FF876F") {
        override fun equals(other: Any?): Boolean =
            other is Custom && name.equals(other.name, ignoreCase = true)

        override fun hashCode(): Int = name.uppercase().hashCode()
    }

    companion object {
        val entries: List<BoardColor> by lazy {
            listOf(DEFAULT, ACCENT, CORAL, BLUE, GREEN, VIOLET, GOLD, RED, TEAL, GRAY, NONE)
        }

        fun fromWire(raw: String?): BoardColor {
            if (raw.isNullOrBlank()) return DEFAULT
            val trimmed = raw.trim()
            entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
            return normalizeHexColor(trimmed)?.let(::Custom) ?: DEFAULT
        }
    }
}

object BoardColorSerializer : KSerializer<BoardColor> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("BoardColor", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: BoardColor) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): BoardColor =
        BoardColor.fromWire(decoder.decodeString())
}

@Serializable
enum class BoardFillStyle {
    NONE,
    TINT,
    SOLID,
}

@Serializable
enum class BoardStrokeStyle {
    SOLID,
    DASHED,
    DOTTED,
}

@Serializable
enum class BoardStrokeWidth(
    val px: Float,
    val penPx: Float,
    val highlighterPx: Float,
) {
    THIN(px = 1.5f, penPx = 2f, highlighterPx = 14f),
    MEDIUM(px = 3.2f, penPx = 5f, highlighterPx = 26f),
    THICK(px = 7.0f, penPx = 12f, highlighterPx = 44f),
    EXTRA_THICK(px = 13.0f, penPx = 24f, highlighterPx = 72f),
    ;

    fun freehandPx(isHighlighter: Boolean): Float = if (isHighlighter) highlighterPx else penPx
}

@Serializable
enum class BoardTextSize(val sp: Float) {
    S(13f),
    M(16f),
    L(21f),
    XL(28f),
}

@Serializable
enum class BoardTextAlign {
    START,
    CENTER,
    END,
}

@Serializable
enum class BoardFontStyle {
    SANS,
    MONO,
}

@Serializable
enum class BoardShapeKind {
    RECTANGLE,
    ROUNDED_RECT,
    DIAMOND,
    ELLIPSE,
    PILL,
}

@Serializable
enum class BoardConnectorRouting {
    STRAIGHT,
    CURVED,
    ELBOW,
}

@Serializable
enum class BoardArrowHead {
    NONE,
    OPEN,
    FILLED,
    DIAMOND,
    DOT,
}

@Serializable
enum class BoardAnchorSide {
    TOP,
    RIGHT,
    BOTTOM,
    LEFT,
    CENTER,
}

@Serializable
data class BoardPoint(
    val x: Float,
    val y: Float,
)

@Serializable
data class BoardConnectorBinding(
    val elementId: String,
    val side: BoardAnchorSide,
    val ratio: Float = 0.5f,
)

@Serializable
sealed class BoardElement {
    abstract val id: String
    abstract val zIndex: Int
    abstract val groupId: String?
    abstract val frameId: String?
    abstract val locked: Boolean
    abstract val opacity: Float

    @Serializable
    @SerialName("shape")
    data class Shape(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val kind: BoardShapeKind = BoardShapeKind.ROUNDED_RECT,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val rotationDeg: Float = 0f,
        val strokeColor: BoardColor = BoardColor.DEFAULT,
        val fillColor: BoardColor = BoardColor.NONE,
        val fillStyle: BoardFillStyle = BoardFillStyle.TINT,
        val strokeStyle: BoardStrokeStyle = BoardStrokeStyle.SOLID,
        val strokeWidth: BoardStrokeWidth = BoardStrokeWidth.MEDIUM,
        val cornerRadius: Float = 12f,
        val text: String = "",
        val textColor: BoardColor = BoardColor.DEFAULT,
        val textSize: BoardTextSize = BoardTextSize.M,
        val textAlign: BoardTextAlign = BoardTextAlign.CENTER,
        val fontStyle: BoardFontStyle = BoardFontStyle.SANS,
    ) : BoardElement()

    @Serializable
    @SerialName("connector")
    data class Connector(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val routing: BoardConnectorRouting = BoardConnectorRouting.STRAIGHT,
        val start: BoardPoint,
        val end: BoardPoint,
        val waypoints: List<BoardPoint> = emptyList(),
        val startBinding: BoardConnectorBinding? = null,
        val endBinding: BoardConnectorBinding? = null,
        val startHead: BoardArrowHead = BoardArrowHead.NONE,
        val endHead: BoardArrowHead = BoardArrowHead.OPEN,
        val strokeColor: BoardColor = BoardColor.DEFAULT,
        val strokeStyle: BoardStrokeStyle = BoardStrokeStyle.SOLID,
        val strokeWidth: BoardStrokeWidth = BoardStrokeWidth.MEDIUM,
        val label: String = "",
        val textSize: BoardTextSize = BoardTextSize.S,
    ) : BoardElement()

    @Serializable
    @SerialName("freehand")
    data class Freehand(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val isHighlighter: Boolean = false,
        val points: List<BoardPoint>,
        val strokeColor: BoardColor = BoardColor.DEFAULT,
        val strokeWidth: BoardStrokeWidth = BoardStrokeWidth.MEDIUM,
    ) : BoardElement()

    @Serializable
    @SerialName("text")
    data class TextBlock(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val rotationDeg: Float = 0f,
        val text: String = "",
        val color: BoardColor = BoardColor.DEFAULT,
        val textSize: BoardTextSize = BoardTextSize.L,
        val textAlign: BoardTextAlign = BoardTextAlign.START,
        val fontStyle: BoardFontStyle = BoardFontStyle.SANS,
        val bold: Boolean = false,
    ) : BoardElement()

    @Serializable
    @SerialName("sticky")
    data class StickyNote(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val x: Float,
        val y: Float,
        val width: Float = 210f,
        val height: Float = 190f,
        val rotationDeg: Float = 0f,
        val text: String = "",
        val color: BoardColor = BoardColor.GOLD,
        val textSize: BoardTextSize = BoardTextSize.M,
    ) : BoardElement()

    @Serializable
    @SerialName("frame")
    data class Frame(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val x: Float,
        val y: Float,
        val width: Float = 520f,
        val height: Float = 360f,
        val title: String = "",
        val tintColor: BoardColor = BoardColor.DEFAULT,
    ) : BoardElement()

    @Serializable
    @SerialName("image")
    data class ImageElement(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val rotationDeg: Float = 0f,
        val storedName: String,
        val caption: String = "",
        val cornerRadius: Float = 10f,
    ) : BoardElement()

    @Serializable
    @SerialName("note_card")
    data class NoteCard(
        override val id: String,
        override val zIndex: Int = 0,
        override val groupId: String? = null,
        override val frameId: String? = null,
        override val locked: Boolean = false,
        override val opacity: Float = 1f,
        val x: Float,
        val y: Float,
        val width: Float = 260f,
        val height: Float = 152f,
        val noteUuid: String,
        val cachedTitle: String = "",
        val cachedExcerpt: String = "",
    ) : BoardElement()
}

@Serializable
data class WhiteboardDocument(
    val version: Int = WHITEBOARD_SCHEMA_VERSION,
    val backdrop: BoardBackdrop = BoardBackdrop.DOTS,
    val snapToGrid: Boolean = false,
    val gridSize: Float = WHITEBOARD_DEFAULT_GRID_SIZE,
    val camera: BoardCamera = BoardCamera(),
    val elements: List<BoardElement> = emptyList(),
)

/**
 * Codec and metadata extractors for `.noteeboard` documents.
 */
object WhiteboardJsonCodec {

    private const val MAX_INDEX_ENTRIES = 200
    private const val MAX_INDEX_CHARS = 8_000

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        classDiscriminator = "type"
    }

    fun encode(doc: WhiteboardDocument): String = json.encodeToString(doc)

    fun decode(raw: String): WhiteboardDocument? =
        runCatching { json.decodeFromString<WhiteboardDocument>(raw) }.getOrNull()

    fun encodeToJsonElement(doc: WhiteboardDocument): JsonElement =
        json.encodeToJsonElement(doc)

    fun decodeFromJsonElement(el: JsonElement): WhiteboardDocument? =
        runCatching { json.decodeFromJsonElement<WhiteboardDocument>(el) }.getOrNull()

    fun decodeElementFromJsonElement(el: JsonElement): BoardElement? =
        runCatching { json.decodeFromJsonElement<BoardElement>(el) }.getOrNull()

    fun extractSearchIndexEntries(doc: WhiteboardDocument): List<Pair<String, String>> {
        val entries = mutableListOf<Pair<String, String>>()
        var totalChars = 0
        for (element in doc.elements.sortedBy { it.zIndex }) {
            if (entries.size >= MAX_INDEX_ENTRIES || totalChars >= MAX_INDEX_CHARS) break
            val rawText = when (element) {
                is BoardElement.Shape -> element.text
                is BoardElement.Connector -> element.label
                is BoardElement.TextBlock -> element.text
                is BoardElement.StickyNote -> element.text
                is BoardElement.Frame -> element.title
                is BoardElement.ImageElement -> element.caption
                is BoardElement.NoteCard -> element.cachedTitle
                is BoardElement.Freehand -> ""
            }
            val cleaned = sanitizeIndexLine(rawText)
            if (cleaned.isEmpty()) continue
            val remaining = MAX_INDEX_CHARS - totalChars
            val capped = if (cleaned.length > remaining) cleaned.take(remaining).trimEnd() else cleaned
            if (capped.isNotEmpty()) {
                entries += element.id to capped
                totalChars += capped.length
            }
        }
        return entries
    }

    fun extractStoredImageNames(doc: WhiteboardDocument): List<Pair<String, String>> =
        doc.elements
            .filterIsInstance<BoardElement.ImageElement>()
            .filter { it.storedName.isNotBlank() }
            .distinctBy { it.storedName }
            .map { it.storedName to sanitizeIndexLine(it.caption) }

    fun extractNoteCardRefs(doc: WhiteboardDocument): List<Pair<String, String>> =
        doc.elements
            .filterIsInstance<BoardElement.NoteCard>()
            .filter { it.noteUuid.isNotBlank() }
            .distinctBy { it.noteUuid.lowercase() }
            .map { it.noteUuid.lowercase() to sanitizeIndexLine(it.cachedTitle) }

    private fun sanitizeIndexLine(raw: String): String =
        raw.replace('\r', ' ')
            .replace('\n', ' ')
            .replace('\t', ' ')
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
}
