package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.core.platform.ComicFormat
import kotlin.math.abs

enum class ComicLayoutMode {
    SINGLE,
    DOUBLE_SMART,
    WEBTOON,
}

enum class ComicFitMode {
    FIT_PAGE,
    FIT_WIDTH,
    FIT_HEIGHT,
    ORIGINAL,
    MANUAL,
}

const val COMIC_MANUAL_MIN_ZOOM = 0.5f
const val COMIC_MANUAL_MAX_ZOOM = 5.0f

@Immutable
data class ComicManualViewTransform(
    val scale: Float = 1f,
    val offsetXNorm: Float = 0f,
    val offsetYNorm: Float = 0f,
) {
    val isIdentity: Boolean
        get() = abs(scale - 1f) < 0.005f && abs(offsetXNorm) < 0.001f && abs(offsetYNorm) < 0.001f
}

enum class ComicReadingDirection {
    LTR,
    RTL,
}

enum class ComicBackdropPreset(val colorValue: Long?) {
    PURE_BLACK(0xFF000000),
    CHARCOAL(0xFF0C0D10),
    NEUTRAL_GRAY(0xFF374151),
    WHITE(0xFFF3F4F6),
    NOTEE_THEME(null);

    fun resolveColor(themeBg: Color): Color = colorValue?.let { Color(it) } ?: themeBg
    val isLightSurface: Boolean get() = this == WHITE
}

@Immutable
data class ComicImageAdjustments(
    val brightness: Float = 1f, // 0.6f..1.5f
    val contrast: Float = 1f,   // 0.6f..1.6f
    val gamma: Float = 1f,      // 0.7f..1.4f
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
) {
    val isIdentity: Boolean
        get() = brightness == 1f && contrast == 1f && gamma == 1f && ((rotationDegrees % 360) == 0)
}

@Immutable
data class ComicLoupeConfig(
    val zoom: Float = 2.2f, // 1.5f..4.0f
    val widthDp: Int = 240, // 160..360
    val heightDp: Int = 165, // 120..260
)

@Immutable
data class ComicCardProgress(
    val currentPage: Int = 0, // 0-based
    val pageCount: Int = 0,
    val isRead: Boolean = false,
    val bookmarks: List<Int> = emptyList(),
    val isComicPdf: Boolean = false,
    val titleOverride: String? = null,
    val seriesOverride: String? = null,
    val issueNumberOverride: String? = null,
    val readingDirectionOverride: ComicReadingDirection? = null,
    val doublePageOffsetOverride: Int? = null,
    val isFavorite: Boolean = false,
    val summaryOverride: String? = null,
    val writerOverride: String? = null,
    val pencillerOverride: String? = null,
    val publisherOverride: String? = null,
    val yearOverride: Int? = null,
    val genreOverride: String? = null,
) {
    val progressFraction: Float
        get() = when {
            isRead -> 1f
            pageCount <= 0 -> 0f
            currentPage <= 0 -> 0f
            else -> ((currentPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
        }
}

/**
 * Describes a volume in an ordered series/note/folder playlist so the comic reader can seamlessly
 * jump to the next or previous issue when finishing a comic.
 */
@Immutable
data class ComicIssueDescriptor(
    val key: String, // storedName for library/note attachments, or absolute path for Tiny
    val path: String,
    val fileName: String,
    val displayTitle: String,
    val format: ComicFormat,
    val isOnlineOnly: Boolean = false,
    val sealedContainerUuid: String? = null,
    val initialPage: Int = 0,
)
