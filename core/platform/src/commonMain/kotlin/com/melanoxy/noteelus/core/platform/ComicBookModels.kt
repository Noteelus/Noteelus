package com.melanoxy.noteelus.core.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource

enum class ComicFormat(val extension: String, val badgeLabel: String) {
    CBZ("cbz", "CBZ"),
    CBR("cbr", "CBR"),
    CB7("cb7", "CB7"),
    CBT("cbt", "CBT"),
    PDF("pdf", "PDF");

    val isNativeComicArchive: Boolean get() = this != PDF

    companion object {
        fun fromExtension(extension: String): ComicFormat? = when (extension.lowercase().trimStart('.')) {
            "cbz" -> CBZ
            "cbr" -> CBR
            "cb7" -> CB7
            "cbt" -> CBT
            "pdf" -> PDF
            else -> null
        }

        fun fromFileName(fileName: String): ComicFormat? {
            val dot = fileName.lastIndexOf('.')
            if (dot < 0 || dot == fileName.lastIndex) return null
            return fromExtension(fileName.substring(dot + 1))
        }
    }
}

enum class ComicPageType {
    STORY,
    FRONT_COVER,
    INNER_COVER,
    BACK_COVER,
    DOUBLE_PAGE,
    DELETED,
    ADVERTISEMENT,
    LETTERS,
    PREVIEW,
    OTHER,
}

enum class ComicMangaMode {
    UNKNOWN,
    NO,
    YES,
    YES_RIGHT_TO_LEFT;

    val isRightToLeft: Boolean get() = this == YES_RIGHT_TO_LEFT
}

data class ComicPageMetadata(
    val imageIndex: Int,
    val type: ComicPageType = ComicPageType.STORY,
    val isDoublePage: Boolean = false,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
)

data class ComicBookMetadata(
    val title: String? = null,
    val series: String? = null,
    val number: String? = null,
    val volume: String? = null,
    val count: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val inker: String? = null,
    val colorist: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val languageIso: String? = null,
    val manga: ComicMangaMode = ComicMangaMode.UNKNOWN,
    val pageCount: Int? = null,
    val pageMetadata: List<ComicPageMetadata> = emptyList(),
) {
    val authorsLine: String?
        get() = listOfNotNull(writer, penciller, colorist)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")

    val displaySubtitle: String?
        get() = listOfNotNull(
            authorsLine,
            listOfNotNull(publisher?.takeIf { it.isNotBlank() }, year?.toString()).joinToString(" · ").takeIf { it.isNotEmpty() },
        ).joinToString(" · ").takeIf { it.isNotEmpty() }
}

data class ComicPageEntry(
    val index: Int,
    val entryName: String,
    val pageType: ComicPageType = ComicPageType.STORY,
    val isDoublePage: Boolean = false,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
)

data class ComicBookInfo(
    val format: ComicFormat,
    val pageCount: Int,
    val firstPageAspectRatio: Float?,
    val metadata: ComicBookMetadata? = null,
)

data class ComicPageImage(
    val picture: ImageBitmap,
    val width: Int,
    val height: Int,
)

interface ComicBookSession : AutoCloseable {
    val format: ComicFormat
    val pageCount: Int
    val pages: List<ComicPageEntry>
    val metadata: ComicBookMetadata?

    suspend fun readPageBytes(pageIndex: Int): ByteArray?
    suspend fun renderPage(pageIndex: Int, maxWidthPx: Int = 0): ComicPageImage?
    suspend fun probePageDimensions(pageIndex: Int): Pair<Int, Int>?
}

interface ComicBookOpener {
    fun supportsFormat(format: ComicFormat): Boolean

    suspend fun infoOf(path: String, fileName: String? = null): ComicBookInfo?
    suspend fun renderCover(path: String, maxWidthPx: Int, fileName: String? = null): ComicPageImage?
    suspend fun open(path: String, fileName: String? = null): ComicBookSession?
    suspend fun openSource(
        source: RandomAccessByteSource,
        format: ComicFormat,
        fileName: String? = null,
    ): ComicBookSession?
}

object UnsupportedComicBookOpener : ComicBookOpener {
    override fun supportsFormat(format: ComicFormat): Boolean = false
    override suspend fun infoOf(path: String, fileName: String?): ComicBookInfo? = null
    override suspend fun renderCover(path: String, maxWidthPx: Int, fileName: String?): ComicPageImage? = null
    override suspend fun open(path: String, fileName: String?): ComicBookSession? = null
    override suspend fun openSource(
        source: RandomAccessByteSource,
        format: ComicFormat,
        fileName: String?,
    ): ComicBookSession? = null
}
