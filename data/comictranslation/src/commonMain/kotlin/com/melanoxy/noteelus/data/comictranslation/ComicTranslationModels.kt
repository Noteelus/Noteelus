package com.melanoxy.noteelus.data.comictranslation

import kotlinx.serialization.Serializable

const val COMIC_TRANSLATION_SCHEMA_VERSION = 1

@Serializable
enum class ComicTranslationEngineKind {
    ONNX_BUILTIN,
    LOCAL_LLM,
}

@Serializable
enum class RegionKind {
    SPEECH_BUBBLE,
    CAPTION_BOX,
    FLOATING_TEXT,
    SFX_DRAWN,
}

@Serializable
enum class SfxDisplayMode {
    DISCREET_NOTE,
    ON_HOVER,
    HIDDEN,
}

@Serializable
enum class ComicFontPreset {
    AUTO,
    FRANCO_BELGE,
    US_COMICS,
    MANGA,
    CLEAN_SANS,
}

@Serializable
enum class TextAlignMode {
    START,
    CENTER,
    END,
}

@Serializable
enum class ComicTranslationReadingOrder {
    LTR,
    RTL,
    WEBTOON,
}

@Serializable
data class NormPoint(
    val x: Float,
    val y: Float,
)

@Serializable
data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun clamped(): NormRect = NormRect(
        left = left.coerceIn(0f, 1f),
        top = top.coerceIn(0f, 1f),
        right = right.coerceIn(0f, 1f),
        bottom = bottom.coerceIn(0f, 1f),
    )

    fun expandedBy(padNormX: Float, padNormY: Float): NormRect = NormRect(
        left = (left - padNormX).coerceIn(0f, 1f),
        top = (top - padNormY).coerceIn(0f, 1f),
        right = (right + padNormX).coerceIn(0f, 1f),
        bottom = (bottom + padNormY).coerceIn(0f, 1f),
    )

    fun iou(other: NormRect): Float {
        val ix1 = maxOf(left, other.left)
        val iy1 = maxOf(top, other.top)
        val ix2 = minOf(right, other.right)
        val iy2 = minOf(bottom, other.bottom)
        val inter = (ix2 - ix1).coerceAtLeast(0f) * (iy2 - iy1).coerceAtLeast(0f)
        if (inter <= 0f) return 0f
        val union = area + other.area - inter
        return if (union <= 0f) 0f else inter / union
    }

    fun containsCenterOf(other: NormRect): Boolean =
        other.centerX in left..right && other.centerY in top..bottom

    fun toPolygon(): List<NormPoint> = listOf(
        NormPoint(left, top),
        NormPoint(right, top),
        NormPoint(right, bottom),
        NormPoint(left, bottom),
    )
}

@Serializable
data class RegionStyle(
    val fgArgb: Long = 0xFF111111L,
    val bgArgb: Long = 0xFFFFFFFFL,
    val bgVariance: Float = 0f,
    val hasStroke: Boolean = false,
    val strokeArgb: Long = 0xFFFFFFFFL,
    val strokeWidthNorm: Float = 0f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isAllCaps: Boolean = false,
    val rotationDeg: Float = 0f,
    val alignment: TextAlignMode = TextAlignMode.CENTER,
)

@Serializable
data class TranslatedRegion(
    val id: String,
    val kind: RegionKind,
    val bubblePolygon: List<NormPoint>,
    val textBox: NormRect,
    val patchBounds: NormRect? = null,
    val style: RegionStyle = RegionStyle(),
    val sourceText: String = "",
    val translatedText: String = "",
    val sfxGloss: String? = null,
    val patchRef: String? = null,
    val forceInpaint: Boolean = false,
    val hidden: Boolean = false,
    val userEdited: Boolean = false,
) {
    val shouldCleanAndTypeset: Boolean
        get() = !hidden && (kind != RegionKind.SFX_DRAWN || forceInpaint)

    val effectivePolygon: List<NormPoint>
        get() = if (bubblePolygon.size >= 3) bubblePolygon else textBox.toPolygon()
}

@Serializable
data class ComicPageTranslation(
    val schemaVersion: Int = COMIC_TRANSLATION_SCHEMA_VERSION,
    val pageIndex: Int,
    val pageHash: String = "",
    val sourceWidth: Int,
    val sourceHeight: Int,
    val regions: List<TranslatedRegion> = emptyList(),
    val updatedAtMillis: Long = 0L,
)

@Serializable
data class ComicSeriesGlossary(
    val seriesKey: String,
    val characterNames: Map<String, String> = emptyMap(),
    val terms: Map<String, String> = emptyMap(),
    val formalityNotes: String = "",
)

@Serializable
data class ComicTranslationManifest(
    val schemaVersion: Int = COMIC_TRANSLATION_SCHEMA_VERSION,
    val comicKey: String,
    val sourceLang: String,
    val targetLang: String,
    val engine: ComicTranslationEngineKind,
    val modelId: String,
    val pageCount: Int,
    val completedPages: List<Int> = emptyList(),
    val glossary: ComicSeriesGlossary? = null,
    val updatedAtMillis: Long = 0L,
)

@Serializable
data class ComicTranslationJobState(
    val comicKey: String,
    val targetLang: String,
    val completedPages: Int = 0,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val errorMessage: String? = null,
)

@Serializable
data class ComicTranslationPageUpdate(
    val comicKey: String,
    val targetLang: String,
    val pageIndex: Int,
    val page: ComicPageTranslation,
)

@Serializable
data class ComicTranslationLanguageOption(
    val code: String,
    val nativeLabel: String,
)

val SUPPORTED_COMIC_TRANSLATION_SOURCE_LANGUAGES: List<ComicTranslationLanguageOption> = listOf(
    ComicTranslationLanguageOption("auto", "Auto"),
    ComicTranslationLanguageOption("en", "English"),
    ComicTranslationLanguageOption("ja", "日本語"),
    ComicTranslationLanguageOption("ko", "한국어"),
    ComicTranslationLanguageOption("zh", "中文"),
    ComicTranslationLanguageOption("fr", "Français"),
    ComicTranslationLanguageOption("es", "Español"),
    ComicTranslationLanguageOption("de", "Deutsch"),
    ComicTranslationLanguageOption("it", "Italiano"),
    ComicTranslationLanguageOption("pt", "Português"),
    ComicTranslationLanguageOption("ru", "Русский"),
)

val SUPPORTED_COMIC_TRANSLATION_TARGET_LANGUAGES: List<ComicTranslationLanguageOption> =
    SUPPORTED_COMIC_TRANSLATION_SOURCE_LANGUAGES.filter { it.code != "auto" }

fun normalizeTranslationLangCode(raw: String): String {
    val clean = raw.trim().lowercase()
    return when {
        clean.isBlank() || clean == "auto" -> "auto"
        clean.startsWith("zh") -> "zh"
        clean.length >= 2 && clean[0] in 'a'..'z' && clean[1] in 'a'..'z' -> clean.substring(0, 2)
        else -> "en"
    }
}

fun isValidTranslationLangCode(raw: String): Boolean =
    raw.length in 2..3 && raw.all { it in 'a'..'z' }
