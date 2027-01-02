package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicReadingOrderEntryDto

enum class ComicLibraryFilter {
    ALL,
    FAVORITES,
    READING,
    UNREAD,
    READ,
    HIDDEN,
}

enum class ComicLibraryViewMode {
    SERIES,
    GRID,
    STATS,
}

enum class ComicLibraryDisplayLayout {
    GRID,
    LIST,
}

enum class ComicLibrarySort {
    RECENT,
    UPDATED,
    TITLE_AZ,
    PROGRESS,
}

enum class ComicReadStatus {
    UNREAD,
    READING,
    READ,
}

enum class ComicDriveBackingState {
    NONE,
    REQUESTED,
    UPLOADING,
    AVAILABLE,
}

@Immutable
data class ComicLibraryItem(
    val storedName: String,
    val path: String,
    val fileName: String,
    val displayCaption: String?,
    val format: ComicFormat,
    val sizeBytes: Long?,
    val isOnlineOnly: Boolean,
    val isSealed: Boolean,
    val sealedContainerUuid: String?,
    val originLabel: String,
    val noteTitleForGrouping: String?,
    val noteId: Long? = null,
    val coverPosterPath: String?,
    val progress: ComicCardProgress,
    val lastReadAt: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val comicInfo: ComicBookMetadata? = null,
    val isExternal: Boolean = false,
    val externalSourceId: String? = null,
    val externalRelativePath: String? = null,
    val isOfflineUnavailable: Boolean = false,
    val driveBackingState: ComicDriveBackingState = ComicDriveBackingState.NONE,
    val driveUploadProgress: Float? = null,
    val isHidden: Boolean = false,
) {
    /**
     * Stable UI identity unique per physical file instance so duplicate files sharing the same
     * content fingerprint (`fp_...`) never collide in Compose lazy grids/lists.
     */
    val uniqueKey: String = if (isExternal) {
        "ext|${externalSourceId.orEmpty()}|${externalRelativePath ?: path}|$storedName"
    } else {
        "int|$storedName"
    }

    private val inferred: Pair<String?, String?> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        inferComicSeriesAndIssue(displayCaption ?: fileName)
    }

    val isFavorite: Boolean get() = progress.isFavorite

    val effectiveTitle: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.titleOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.title?.takeIf { it.isNotBlank() }
            ?: displayCaption?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.')
    }

    val effectiveSeries: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.seriesOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.series?.takeIf { it.isNotBlank() }
            ?: inferred.first
            ?: noteTitleForGrouping?.takeIf { it.isNotBlank() }
    }

    val effectiveIssueNumber: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        progress.issueNumberOverride?.takeIf { it.isNotBlank() }
            ?: comicInfo?.number?.takeIf { it.isNotBlank() }
            ?: inferred.second
    }

    val effectiveManga: Boolean
        get() = when (progress.readingDirectionOverride) {
            ComicReadingDirection.RTL -> true
            ComicReadingDirection.LTR -> false
            null -> comicInfo?.manga?.isRightToLeft == true
        }

    val effectiveMetadata: ComicBookMetadata? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val base = comicInfo
        val hasOverride = progress.titleOverride != null ||
            progress.seriesOverride != null ||
            progress.issueNumberOverride != null ||
            progress.summaryOverride != null ||
            progress.writerOverride != null ||
            progress.pencillerOverride != null ||
            progress.publisherOverride != null ||
            progress.yearOverride != null ||
            progress.genreOverride != null
        if (base == null && !hasOverride) {
            null
        } else {
            ComicBookMetadata(
                title = progress.titleOverride?.takeIf { it.isNotBlank() } ?: base?.title ?: effectiveTitle,
                series = progress.seriesOverride?.takeIf { it.isNotBlank() } ?: base?.series,
                number = progress.issueNumberOverride?.takeIf { it.isNotBlank() } ?: base?.number,
                volume = base?.volume,
                count = base?.count,
                summary = progress.summaryOverride?.takeIf { it.isNotBlank() } ?: base?.summary,
                writer = progress.writerOverride?.takeIf { it.isNotBlank() } ?: base?.writer,
                penciller = progress.pencillerOverride?.takeIf { it.isNotBlank() } ?: base?.penciller,
                inker = base?.inker,
                colorist = base?.colorist,
                publisher = progress.publisherOverride?.takeIf { it.isNotBlank() } ?: base?.publisher,
                year = progress.yearOverride ?: base?.year,
                genre = progress.genreOverride?.takeIf { it.isNotBlank() } ?: base?.genre,
                languageIso = base?.languageIso,
                manga = base?.manga ?: if (effectiveManga) com.melanoxy.noteelus.core.platform.ComicMangaMode.YES_RIGHT_TO_LEFT else com.melanoxy.noteelus.core.platform.ComicMangaMode.UNKNOWN,
                pageCount = base?.pageCount ?: progress.pageCount.takeIf { it > 0 },
                pageMetadata = base?.pageMetadata.orEmpty(),
            )
        }
    }

    val normalizedSeries: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        normalizeComicSearchText(effectiveSeries.orEmpty())
    }

    val normalizedTitle: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        normalizeComicSearchText(effectiveTitle)
    }

    val normalizedIssueNumber: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        effectiveIssueNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            if (isAllAsciiDigits(raw)) {
                raw.trimStart('0').ifEmpty { "0" }
            } else {
                normalizeComicSearchText(raw).takeIf { it.isNotEmpty() }
            }
        }
    }

    val searchNormalizedText: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val meta = effectiveMetadata
        buildString(160) {
            fun appendNormalized(raw: String?) {
                val n = raw?.let(::normalizeComicSearchText)?.takeIf { it.isNotEmpty() } ?: return
                if (isNotEmpty()) append(' ')
                append(n)
            }
            appendNormalized(effectiveTitle)
            appendNormalized(effectiveSeries)
            appendNormalized(meta?.authorsLine)
            appendNormalized(meta?.publisher)
            appendNormalized(meta?.year?.toString())
            appendNormalized(meta?.genre)
            appendNormalized(meta?.summary)
            appendNormalized(originLabel)
            appendNormalized(externalRelativePath)
            appendNormalized(fileName)
        }
    }

    val searchPrimaryTokens: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val meta = effectiveMetadata
        val parentRel = externalRelativePath?.substringBeforeLast('/', missingDelimiterValue = "")
        val seen = LinkedHashSet<String>()
        fun addTokens(normalized: String) {
            if (normalized.isEmpty()) return
            for (token in tokenizeComicSearchText(normalized)) {
                seen += token
            }
        }
        addTokens(normalizedSeries)
        addTokens(normalizedTitle)
        meta?.authorsLine?.let { addTokens(normalizeComicSearchText(it)) }
        addTokens(normalizeComicSearchText(originLabel))
        if (!parentRel.isNullOrEmpty()) {
            addTokens(normalizeComicSearchText(parentRel))
        }
        seen.toList()
    }

    val searchIndexText: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val meta = effectiveMetadata
        buildString(128) {
            append(effectiveTitle.lowercase())
            effectiveSeries?.let { append('\u0000'); append(it.lowercase()) }
            meta?.authorsLine?.let { append('\u0000'); append(it.lowercase()) }
            meta?.publisher?.let { append('\u0000'); append(it.lowercase()) }
            meta?.genre?.let { append('\u0000'); append(it.lowercase()) }
            meta?.summary?.let { append('\u0000'); append(it.lowercase()) }
            append('\u0000'); append(originLabel.lowercase())
            append('\u0000'); append(fileName.lowercase())
        }
    }

    val readStatus: ComicReadStatus
        get() = when {
            progress.isRead -> ComicReadStatus.READ
            progress.currentPage > 0 -> ComicReadStatus.READING
            else -> ComicReadStatus.UNREAD
        }
}

data class ComicLibraryCounts(
    val all: Int = 0,
    val favorites: Int = 0,
    val reading: Int = 0,
    val unread: Int = 0,
    val read: Int = 0,
    val hidden: Int = 0,
)

fun computeComicLibraryCounts(items: List<ComicLibraryItem>): ComicLibraryCounts {
    var fav = 0
    var unread = 0
    var read = 0
    var hidden = 0
    val seenReadingStoredNames = HashSet<String>()
    class BucketFlags(var total: Int = 0, var readCount: Int = 0, var hasReading: Boolean = false)
    val buckets = HashMap<String, BucketFlags>()
    for (item in items) {
        if (item.isFavorite) fav++
        if (item.isHidden) hidden++
        val isReading = item.readStatus == ComicReadStatus.READING
        val isRead = item.readStatus == ComicReadStatus.READ
        when (item.readStatus) {
            ComicReadStatus.READING -> seenReadingStoredNames.add(item.storedName)
            ComicReadStatus.UNREAD -> unread++
            ComicReadStatus.READ -> read++
        }
        val bKey = continueBucketKeyOf(item)
        if (bKey != null) {
            val flags = buckets.getOrPut(bKey) { BucketFlags() }
            flags.total++
            if (isRead) flags.readCount++
            if (isReading) flags.hasReading = true
        }
    }
    var partialSeriesCount = 0
    for (flags in buckets.values) {
        if (flags.total >= 2 && !flags.hasReading && flags.readCount in 1 until flags.total) {
            partialSeriesCount++
        }
    }
    return ComicLibraryCounts(
        all = items.size,
        favorites = fav,
        reading = seenReadingStoredNames.size + partialSeriesCount,
        unread = unread,
        read = read,
        hidden = hidden,
    )
}

@Immutable
data class ComicSeriesGroup(
    val seriesName: String,
    val isStandaloneBucket: Boolean,
    val items: List<ComicLibraryItem>,
) {
    val uniqueKey: String
        get() = "${if (isStandaloneBucket) "standalone" else "series"}|$seriesName"
    val readCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.count { it.readStatus == ComicReadStatus.READ }
    }
    val readingCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.count { it.readStatus == ComicReadStatus.READING }
    }
    val leadItem: ComicLibraryItem get() = items.first()
    val isFavorite: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.any { it.isFavorite }
    }
    val isHidden: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.isNotEmpty() && items.all { it.isHidden }
    }
    val isOfflineUnavailable: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.all { it.isOfflineUnavailable }
    }
    val isOnlineOnly: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.all { it.isOnlineOnly }
    }
    val isExternal: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.any { it.isExternal }
    }
    val effectiveManga: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.any { it.effectiveManga }
    }
    val lastReadAt: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.maxOfOrNull { it.lastReadAt } ?: 0L
    }
    val latestUpdatedAtMillis: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.maxOfOrNull { it.updatedAtMillis } ?: 0L
    }
    val totalPageCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.sumOf { it.progress.pageCount.coerceAtLeast(0) }
    }
    val yearSpanLabel: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val years = items.mapNotNull {
            it.effectiveMetadata?.year ?: extractYearFromComicTitle(it.effectiveTitle)
        }
        if (years.isEmpty()) return@lazy null
        val min = years.min()
        val max = years.max()
        if (min == max) "$min" else "$min–$max"
    }
    val progressFraction: Float by lazy(LazyThreadSafetyMode.PUBLICATION) {
        when {
            items.isEmpty() -> 0f
            items.size == 1 -> leadItem.progress.progressFraction
            else -> (items.sumOf { it.progress.progressFraction.toDouble() } / items.size).toFloat().coerceIn(0f, 1f)
        }
    }
    val nextToReadItem: ComicLibraryItem by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.filter { it.readStatus == ComicReadStatus.READING }.maxByOrNull { it.lastReadAt }
            ?: items.firstOrNull { it.readStatus == ComicReadStatus.UNREAD }
            ?: leadItem
    }
    val mergedMetadata: ComicBookMetadata? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val metas = items.mapNotNull { it.effectiveMetadata }
        if (metas.isEmpty()) return@lazy null
        val first = metas.first()
        ComicBookMetadata(
            title = seriesName,
            series = seriesName,
            writer = metas.firstNotNullOfOrNull { it.writer?.takeIf(String::isNotBlank) },
            penciller = metas.firstNotNullOfOrNull { it.penciller?.takeIf(String::isNotBlank) },
            publisher = metas.firstNotNullOfOrNull { it.publisher?.takeIf(String::isNotBlank) },
            year = metas.mapNotNull { it.year }.minOrNull(),
            genre = metas.firstNotNullOfOrNull { it.genre?.takeIf(String::isNotBlank) },
            summary = metas.firstNotNullOfOrNull { it.summary?.takeIf(String::isNotBlank) },
            languageIso = first.languageIso,
            manga = first.manga,
        )
    }
    internal val normalizedAuthors: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        extractNormalizedAuthors(this)
    }
}

private val SERIES_PATTERNS = listOf(
    // e.g. "Elfes - T01 - Le Crystal", "Blacksad T.02 Arctic-Nation", "Pepper & Carrot · Tome 1 — Potion"
    Regex("""^(.+?)\s*[-–—·•_:.\s]+\s*(?:tome|t\.?|vol\.?|volume|v\.?|ch\.?|chapitre|#|n°|no\.?)\s*0*(\d+(?:\.\d+)?)\b.*$""", RegexOption.IGNORE_CASE),
    // e.g. "One Piece 012 (2024)"
    Regex("""^([A-Za-zÀ-ÿ'’\s]{3,}?)\s+0*(\d{1,4})(?:\s*[-–—(].*)?$"""),
)

private val TRAILING_FORMAT_PAREN_REGEX =
    Regex("""\s*\(\s*(?:cbz|cbr|cb7|cbt|pdf)(?:\s+[a-z0-9._-]+)?\s*\)\s*$""", RegexOption.IGNORE_CASE)

private val PAREN_YEAR_REGEX = Regex("""\((\d{4})\)""")
private val LEADING_ISSUE_MARKER_REGEX =
    Regex("""^(?:tome|t\.?|vol\.?|volume|v\.?|ch\.?|chapitre|#|n°|no\.?)\s*0*\d+(?:\.\d+)?(?=\s|[-–—·•_:./|]|$)""", RegexOption.IGNORE_CASE)
private val LEADING_ISSUE_ONLY_REGEX =
    Regex("""^(?:tome|t\.?|vol\.?|volume|v\.?|ch\.?|chapitre|#|n°|no\.?)\s*0*(\d+(?:\.\d+)?)(?:\s*[-–—·•_:.\s].*|$)""", RegexOption.IGNORE_CASE)
private val LEADING_BARE_ISSUE_REGEX =
    Regex("""^0*(\d{1,3})\s*[-–—·•_.\s]+\s*[A-Za-zÀ-ÿ].*$""")
private val TRAILING_PAREN_META_REGEX = Regex("""\s*\([^()]{1,40}\)\s*$""")
private val CAPTION_TRIM_CHARS = charArrayOf(' ', '-', '–', '—', '·', '•', '_', '.', ':', '/', '|')

/**
 * Strips redundant trailing format tags like `(CBZ)` / `(CBT TAR...)` and dangling separators when
 * rendering inferred or fallback comic titles. Explicit manual overrides are never passed here.
 */
fun cleanComicDisplayTitle(raw: String): String =
    raw.trim(*CAPTION_TRIM_CHARS)
        .replace(TRAILING_FORMAT_PAREN_REGEX, "")
        .trim(*CAPTION_TRIM_CHARS)
        .ifBlank { raw.trim() }

/**
 * Extracts a parenthesized 4-digit publication year (e.g. `(2021)`) from a comic title/filename.
 */
fun extractYearFromComicTitle(raw: String): Int? =
    PAREN_YEAR_REGEX.findAll(raw)
        .mapNotNull { it.groupValues[1].toIntOrNull() }
        .filter { it in 1900..2099 }
        .lastOrNull()

/**
 * Formats an integer >= 1000 with narrow non-breaking spaces (e.g. `2251` -> `"2\u202F251"`).
 */
fun formatGroupedInt(value: Int): String {
    val negative = value < 0
    val digits = if (negative) value.toLong().let { (-it).toString() } else value.toString()
    if (digits.length <= 3) return if (negative) "-$digits" else digits
    val sb = StringBuilder(digits.length + digits.length / 3 + if (negative) 1 else 0)
    if (negative) sb.append('-')
    val firstGroup = digits.length % 3
    var i = 0
    if (firstGroup > 0) {
        sb.append(digits, 0, firstGroup)
        i = firstGroup
    }
    while (i < digits.length) {
        if (i > 0) sb.append('\u202F')
        sb.append(digits, i, i + 3)
        i += 3
    }
    return sb.toString()
}

data class ComicVolumeCaption(
    val primaryTitle: String,
    val year: Int?,
)

/**
 * Builds a concise, de-duplicated caption for a volume tile inside a series detail view.
 * Strips the repeated series name, leading issue token, and trailing parenthetical metadata tags
 * while preserving meaningful subtitles (e.g. `"Arctic-Nation"`, `"Le Crystal des Elfes bleus"`).
 */
fun buildSeriesVolumeCaption(
    item: ComicLibraryItem,
    seriesName: String,
    volumeFallback: (String) -> String,
): ComicVolumeCaption {
    val year = item.effectiveMetadata?.year ?: extractYearFromComicTitle(item.effectiveTitle)
    val issueNumber = item.effectiveIssueNumber
    val overrideTitle = item.progress.titleOverride?.trim()?.takeIf(String::isNotEmpty)
    if (overrideTitle != null) {
        val primary = if (issueNumber != null && overrideTitle.equals(seriesName.trim(), ignoreCase = true)) {
            volumeFallback(issueNumber)
        } else {
            overrideTitle
        }
        return ComicVolumeCaption(primaryTitle = primary, year = year)
    }

    val cleanedFull = cleanComicDisplayTitle(item.effectiveTitle)
    var candidate = cleanedFull
    val cleanSeries = seriesName.trim(*CAPTION_TRIM_CHARS)
    if (cleanSeries.isNotEmpty() && candidate.startsWith(cleanSeries, ignoreCase = true)) {
        val after = candidate.substring(cleanSeries.length)
        if (after.isEmpty() || after.first() in CAPTION_TRIM_CHARS) {
            candidate = after.trim(*CAPTION_TRIM_CHARS)
        }
    }

    val markerMatch = LEADING_ISSUE_MARKER_REGEX.find(candidate)
    if (markerMatch != null) {
        candidate = candidate.substring(markerMatch.range.last + 1).trim(*CAPTION_TRIM_CHARS)
    } else if (!issueNumber.isNullOrBlank()) {
        val bareIssueRegex = Regex("""^0*${Regex.escape(issueNumber)}(?=\s|[-–—·•_:./|]|$)""")
        val bareMatch = bareIssueRegex.find(candidate)
        if (bareMatch != null) {
            candidate = candidate.substring(bareMatch.range.last + 1).trim(*CAPTION_TRIM_CHARS)
        }
    }

    while (true) {
        val stripped = candidate.replace(TRAILING_PAREN_META_REGEX, "").trim(*CAPTION_TRIM_CHARS)
        if (stripped == candidate) break
        candidate = stripped
    }

    val primary = when {
        candidate.length >= 2 -> candidate
        !issueNumber.isNullOrBlank() -> volumeFallback(issueNumber)
        else -> cleanedFull
    }
    return ComicVolumeCaption(primaryTitle = primary, year = year)
}

/**
 * Best-effort series name + issue number extraction from common French/English BD/Manga filenames
 * when neither manual overrides nor `ComicInfo.xml` are present.
 */
fun inferComicSeriesAndIssue(rawName: String): Pair<String?, String?> {
    val clean = rawName
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringBeforeLast('.')
        .replace('_', ' ')
        .trim()
    if (clean.isEmpty()) return null to null
    for (pattern in SERIES_PATTERNS) {
        val m = pattern.matchEntire(clean) ?: continue
        val series = m.groupValues[1].trim(' ', '-', '–', '—', '·', '•', '_', '.', ':', '/', '|')
        val issue = m.groupValues[2].trim()
        if (series.length >= 2 && issue.isNotEmpty()) {
            return series to issue
        }
    }
    LEADING_ISSUE_ONLY_REGEX.matchEntire(clean)?.let { m ->
        val issue = m.groupValues[1].trim()
        if (issue.isNotEmpty()) return null to issue
    }
    LEADING_BARE_ISSUE_REGEX.matchEntire(clean)?.let { m ->
        val issue = m.groupValues[1].trim()
        if (issue.isNotEmpty()) return null to issue
    }
    return null to null
}

private fun isAllAsciiDigits(s: String): Boolean {
    if (s.isEmpty()) return false
    for (c in s) {
        if (c !in '0'..'9') return false
    }
    return true
}

/**
 * Pure-Kotlin accent-folding and separator normalization for fast cross-platform comic search.
 */
fun normalizeComicSearchText(raw: String): String {
    if (raw.isEmpty()) return ""
    val out = StringBuilder(raw.length)
    var lastWasSpace = true
    for (ch in raw) {
        if (ch in '\u0300'..'\u036F') continue
        val lower = ch.lowercaseChar()
        when (lower) {
            'à', 'á', 'â', 'ã', 'ä', 'å' -> { out.append('a'); lastWasSpace = false }
            'æ' -> { out.append("ae"); lastWasSpace = false }
            'ç', 'č', 'ć' -> { out.append('c'); lastWasSpace = false }
            'đ' -> { out.append('d'); lastWasSpace = false }
            'è', 'é', 'ê', 'ë' -> { out.append('e'); lastWasSpace = false }
            'ì', 'í', 'î', 'ï' -> { out.append('i'); lastWasSpace = false }
            'ł' -> { out.append('l'); lastWasSpace = false }
            'ñ' -> { out.append('n'); lastWasSpace = false }
            'ò', 'ó', 'ô', 'õ', 'ö', 'ø' -> { out.append('o'); lastWasSpace = false }
            'œ' -> { out.append("oe"); lastWasSpace = false }
            'ř' -> { out.append('r'); lastWasSpace = false }
            'š' -> { out.append('s'); lastWasSpace = false }
            'ß' -> { out.append("ss"); lastWasSpace = false }
            'ù', 'ú', 'û', 'ü' -> { out.append('u'); lastWasSpace = false }
            'ý', 'ÿ' -> { out.append('y'); lastWasSpace = false }
            'ž' -> { out.append('z'); lastWasSpace = false }
            '-', '_', '.', '/', '\\', ':', '\'', '’', '(', ')', '[', ']', '·', '•',
            ',', '!', '?', '&', '—', '–', '|', ' ', '\t', '\n', '\r',
            -> {
                if (!lastWasSpace) {
                    out.append(' ')
                    lastWasSpace = true
                }
            }
            else -> {
                if (lower.isWhitespace()) {
                    if (!lastWasSpace) {
                        out.append(' ')
                        lastWasSpace = true
                    }
                } else {
                    out.append(lower)
                    lastWasSpace = false
                }
            }
        }
    }
    if (out.isNotEmpty() && out[out.length - 1] == ' ') {
        out.setLength(out.length - 1)
    }
    return out.toString()
}

internal fun tokenizeComicSearchText(normalized: String): List<String> {
    if (normalized.isEmpty()) return emptyList()
    val tokens = ArrayList<String>()
    var start = 0
    val len = normalized.length
    while (start < len) {
        val space = normalized.indexOf(' ', start)
        val end = if (space == -1) len else space
        if (end > start) {
            tokens += normalized.substring(start, end)
        }
        start = end + 1
    }
    return tokens
}

/**
 * Optimal string alignment (bounded Damerau-Levenshtein) returning `maxDist + 1` early whenever
 * the edit distance is guaranteed to exceed [maxDist].
 */
internal fun boundedDamerauLevenshtein(a: String, b: String, maxDist: Int): Int {
    val la = a.length
    val lb = b.length
    if (a == b) return 0
    if (kotlin.math.abs(la - lb) > maxDist) return maxDist + 1
    if (la == 0) return if (lb <= maxDist) lb else maxDist + 1
    if (lb == 0) return if (la <= maxDist) la else maxDist + 1

    val inf = maxDist + 1
    var prevPrev = IntArray(lb + 1) { inf }
    var prev = IntArray(lb + 1) { it }
    var curr = IntArray(lb + 1)

    for (i in 1..la) {
        curr[0] = i
        var rowMin = curr[0]
        val ca = a[i - 1]
        for (j in 1..lb) {
            val cb = b[j - 1]
            val cost = if (ca == cb) 0 else 1
            var best = minOf(
                prev[j] + 1,
                curr[j - 1] + 1,
                prev[j - 1] + cost,
            )
            if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                best = minOf(best, prevPrev[j - 2] + 1)
            }
            curr[j] = if (best > maxDist) inf else best
            if (curr[j] < rowMin) rowMin = curr[j]
        }
        if (rowMin > maxDist) return inf
        val tmp = prevPrev
        prevPrev = prev
        prev = curr
        curr = tmp
    }
    return prev[lb]
}

private fun hasExactWord(haystack: String, word: String): Boolean {
    if (haystack.isEmpty() || word.isEmpty()) return false
    var from = 0
    val wLen = word.length
    val hLen = haystack.length
    while (from <= hLen - wLen) {
        val idx = haystack.indexOf(word, from)
        if (idx < 0) return false
        val startOk = idx == 0 || haystack[idx - 1] == ' '
        val endIdx = idx + wLen
        val endOk = endIdx == hLen || haystack[endIdx] == ' '
        if (startOk && endOk) return true
        from = idx + 1
    }
    return false
}

private fun hasWordPrefix(haystack: String, prefix: String): Boolean {
    if (haystack.isEmpty() || prefix.isEmpty()) return false
    var from = 0
    val pLen = prefix.length
    val hLen = haystack.length
    while (from <= hLen - pLen) {
        val idx = haystack.indexOf(prefix, from)
        if (idx < 0) return false
        if (idx == 0 || haystack[idx - 1] == ' ') return true
        from = idx + 1
    }
    return false
}

private fun hasNumericIssueWord(haystack: String, strippedNumber: String): Boolean {
    if (haystack.isEmpty()) return false
    var start = 0
    val len = haystack.length
    while (start < len) {
        val space = haystack.indexOf(' ', start)
        val end = if (space == -1) len else space
        if (end > start) {
            var pos = start
            val first = haystack[pos]
            if (first == 't' || first == 'v') {
                if (end - pos > 1 && haystack[pos + 1] in '0'..'9') {
                    pos++
                }
            }
            if (haystack[pos] in '0'..'9') {
                var allDigits = true
                for (k in pos until end) {
                    if (haystack[k] !in '0'..'9') {
                        allDigits = false
                        break
                    }
                }
                if (allDigits) {
                    var nz = pos
                    while (nz < end - 1 && haystack[nz] == '0') nz++
                    val wordLen = end - nz
                    if (wordLen == strippedNumber.length) {
                        var eq = true
                        for (k in 0 until wordLen) {
                            if (haystack[nz + k] != strippedNumber[k]) {
                                eq = false
                                break
                            }
                        }
                        if (eq) return true
                    }
                }
            }
        }
        start = end + 1
    }
    return false
}

data class ComicLibrarySearchResult(
    val items: List<ComicLibraryItem>,
    val scoresByUniqueKey: Map<String, Int>,
)

fun scoreComicSearchMatch(
    item: ComicLibraryItem,
    normalizedQuery: String,
    queryTokens: List<String>,
): Int {
    if (queryTokens.isEmpty()) return 0
    val series = item.normalizedSeries
    val title = item.normalizedTitle
    val haystack = item.searchNormalizedText

    var score = 0
    for (qt in queryTokens) {
        var tokenScore = 0

        if (hasExactWord(series, qt)) {
            tokenScore = maxOf(tokenScore, 120)
        } else if (hasWordPrefix(series, qt)) {
            tokenScore = maxOf(tokenScore, 90)
        }

        if (hasExactWord(title, qt)) {
            tokenScore = maxOf(tokenScore, 95)
        } else if (hasWordPrefix(title, qt)) {
            tokenScore = maxOf(tokenScore, 70)
        }

        if (isAllAsciiDigits(qt)) {
            val stripped = qt.trimStart('0').ifEmpty { "0" }
            if (item.normalizedIssueNumber == stripped || hasNumericIssueWord(haystack, stripped)) {
                tokenScore = maxOf(tokenScore, 100)
            }
        }

        if (haystack.contains(qt)) {
            tokenScore = maxOf(tokenScore, 40)
        }

        if (tokenScore == 0 && qt.length >= 4) {
            val maxDist = if (qt.length >= 7) 2 else 1
            var bestDist = maxDist + 1
            val q0 = qt[0]
            val q1 = qt[1]
            for (t in item.searchPrimaryTokens) {
                if (t.length < 3) continue
                val t0 = t[0]
                val t1 = t[1]
                if (t0 != q0 && t0 != q1 && t1 != q0) continue
                val dist = if (kotlin.math.abs(t.length - qt.length) <= maxDist) {
                    boundedDamerauLevenshtein(qt, t, maxDist)
                } else if (t.length > qt.length + maxDist) {
                    boundedDamerauLevenshtein(qt, t.substring(0, qt.length), maxDist)
                } else {
                    maxDist + 1
                }
                if (dist < bestDist) {
                    bestDist = dist
                    if (bestDist == 1) break
                }
            }
            if (bestDist <= maxDist) {
                tokenScore = if (bestDist == 1) 25 else 12
            }
        }

        if (tokenScore == 0) return 0
        score += tokenScore
    }

    if (series == normalizedQuery) {
        score += 1000
    } else if (series.startsWith(normalizedQuery)) {
        score += 600
    } else if (series.contains(normalizedQuery)) {
        score += 300
    }

    if (title == normalizedQuery) {
        score += 550
    } else if (title.startsWith(normalizedQuery)) {
        score += 450
    } else if (title.contains(normalizedQuery)) {
        score += 220
    }

    return score
}

fun searchComicLibrary(
    items: List<ComicLibraryItem>,
    filter: ComicLibraryFilter,
    query: String,
): ComicLibrarySearchResult {
    val filteredByStatus = when (filter) {
        ComicLibraryFilter.ALL -> items
        ComicLibraryFilter.FAVORITES -> items.filter { it.isFavorite }
        ComicLibraryFilter.READING -> inProgressComicItems(items)
        ComicLibraryFilter.UNREAD -> items.filter { it.readStatus == ComicReadStatus.UNREAD }
        ComicLibraryFilter.READ -> items.filter { it.readStatus == ComicReadStatus.READ }
        ComicLibraryFilter.HIDDEN -> items.filter { it.isHidden }
    }
    val normalizedQuery = normalizeComicSearchText(query)
    if (normalizedQuery.isEmpty()) {
        return ComicLibrarySearchResult(filteredByStatus, emptyMap())
    }
    val queryTokens = tokenizeComicSearchText(normalizedQuery)
    val scored = ArrayList<Triple<Int, Int, ComicLibraryItem>>()
    for (idx in filteredByStatus.indices) {
        val item = filteredByStatus[idx]
        val score = scoreComicSearchMatch(item, normalizedQuery, queryTokens)
        if (score > 0) {
            scored += Triple(score, idx, item)
        }
    }
    if (scored.isEmpty()) {
        return ComicLibrarySearchResult(emptyList(), emptyMap())
    }
    scored.sortWith(compareByDescending<Triple<Int, Int, ComicLibraryItem>> { it.first }.thenBy { it.second })
    val resultItems = ArrayList<ComicLibraryItem>(scored.size)
    val scores = HashMap<String, Int>(scored.size * 2)
    for ((score, _, item) in scored) {
        resultItems += item
        scores[item.uniqueKey] = score
    }
    return ComicLibrarySearchResult(resultItems, scores)
}

fun filterComicLibrary(
    items: List<ComicLibraryItem>,
    filter: ComicLibraryFilter,
    query: String,
): List<ComicLibraryItem> = searchComicLibrary(items, filter, query).items

fun continueReadingComics(items: List<ComicLibraryItem>, limit: Int = 6): List<ComicLibraryItem> =
    items.filter { it.readStatus == ComicReadStatus.READING }
        .sortedByDescending { it.lastReadAt }
        .take(limit)

enum class ComicContinueKind {
    READING,
    NEXT_IN_SERIES,
}

@Immutable
data class ComicContinueEntry(
    val id: String,
    val item: ComicLibraryItem,
    val kind: ComicContinueKind,
    val seriesTitle: String?,
    val tomeBadge: String?,
    val seriesReadCount: Int = 0,
    val seriesTotalCount: Int = 0,
    val lastReadAt: Long = 0L,
    val playlist: List<ComicLibraryItem> = listOf(item),
    val ignoreKey: String = id,
)

private val continueTrailingBracketRegex = Regex("""\s*(\([^)]*\)|\[[^\]]*\])\s*$""")
private val continueTrailingRangeRegex = Regex(
    """\s*[-–—:._]?\s*(?:T\.?\s*\d{1,3}\s*(?:[-–—àa+]\s*T?\.?\s*\d{1,3})+(?:\s*\+\s*\d+\s*HS)?|Tomes?\s*\d{1,3}\s*[-–—àa]\s*\d{1,3}|Vol(?:ume)?s?\.?\s*\d{1,3}\s*[-–—àa]\s*\d{1,3}|\d{2,3}\s*[-–—]\s*\d{2,3})\s*$""",
    RegexOption.IGNORE_CASE,
)
private val continueTrailingNoiseRegex = Regex(
    """\s*[-–—:._]?\s*(?:collection|int[eé]grale|[eé]dition\s+de\s+luxe|luxe|re[eé]dition\s+\d{4}|fr|vf|vo|en|eng|jap|french|english)\s*$""",
    RegexOption.IGNORE_CASE,
)
private val continueTomeBadgeRegex = Regex(
    """\b(T\.?\s*\d{1,3}|T?HS|INT(?:[EÉ]GRALE)?)\b""",
    RegexOption.IGNORE_CASE,
)

/**
 * Turns noisy comic folder names (e.g. `"Djinn - Collection (Dufaux-Miralles) FR"` or
 * `"Elfes T01-T35"`) into clean editorial series titles (`"Djinn"`, `"Elfes"`).
 */
fun cleanContinueSeriesTitle(raw: String): String {
    var cur = raw.trim()
    if (cur.isEmpty()) return raw.trim()
    repeat(6) {
        val next = cur
            .replace(continueTrailingBracketRegex, "")
            .replace(continueTrailingNoiseRegex, "")
            .replace(continueTrailingRangeRegex, "")
            .replace(continueTrailingNoiseRegex, "")
            .trim(' ', '-', '–', '—', ':', '.', '_')
        if (next == cur) return@repeat
        cur = next
    }
    return cur.ifEmpty { raw.trim() }
}

fun extractShortTomeBadge(item: ComicLibraryItem): String? {
    val numRaw = item.effectiveIssueNumber?.trim()?.takeIf { it.isNotEmpty() }
    if (numRaw != null) {
        val digits = numRaw.toIntOrNull()
        if (digits != null && digits >= 0) {
            return "T${digits.toString().padStart(2, '0')}"
        }
        if (numRaw.equals("HS", ignoreCase = true) || numRaw.equals("THS", ignoreCase = true)) {
            return "HS"
        }
        if (numRaw.length <= 5) return numRaw.uppercase()
    }
    val match = continueTomeBadgeRegex.find(item.fileName)?.groupValues?.getOrNull(1) ?: return null
    val upper = match.uppercase().replace(".", "").replace(" ", "")
    return when {
        upper.startsWith("INT") -> "INT"
        upper == "HS" || upper == "THS" -> "HS"
        upper.startsWith("T") -> {
            val n = upper.removePrefix("T").toIntOrNull()
            if (n != null) "T${n.toString().padStart(2, '0')}" else upper
        }
        else -> upper
    }
}

/**
 * Builds the Continue Reading accordion carousel combining:
 * 1. Actively started comics (`READING`), prioritized by most recent [ComicLibraryItem.lastReadAt].
 * 2. Next unread issue of partially read multi-issue series (`NEXT_IN_SERIES`), auto-advancing
 *    when the current issue is marked read.
 *
 * Entries present in [dismissedAtByKey] stay hidden until a strictly newer `lastReadAt` occurs.
 * Entries whose `id` or [ComicContinueEntry.ignoreKey] is in [ignoredKeys] stay hidden permanently.
 */
internal fun continueBucketKeyOf(item: ComicLibraryItem): String? = if (item.isExternal) {
    val rel = item.externalRelativePath?.replace('\\', '/').orEmpty()
    val slash = rel.lastIndexOf('/')
    if (slash > 0) {
        "${item.externalSourceId.orEmpty()}|${rel.substring(0, slash).lowercase()}"
    } else {
        null
    }
} else {
    val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
    if (series != null) "int|${series.lowercase()}" else null
}

internal fun externalSeriesRelativeSuffix(key: String): String? {
    if (!key.startsWith("series:")) return null
    val body = key.removePrefix("series:")
    if (body.startsWith("int|")) return null
    val pipe = body.indexOf('|')
    if (pipe < 0) return null
    return body.substring(pipe + 1).lowercase().takeIf { it.isNotEmpty() }
}

/**
 * Matches a « Continue Reading » key against [ignoredKeys], supporting cross-source matching for
 * external folders (`series:<sourceId>|<relDir>`) so hides sync across Mac USB, iPad cloud catalog,
 * and LAN streaming even when source IDs differ.
 */
internal fun isContinueKeyIgnored(key: String, ignoredKeys: Set<String>): Boolean {
    if (ignoredKeys.isEmpty()) return false
    if (key in ignoredKeys) return true
    val suffix = externalSeriesRelativeSuffix(key) ?: return false
    return ignoredKeys.any { other -> externalSeriesRelativeSuffix(other) == suffix }
}

internal fun continueSelectionForItem(item: ComicLibraryItem): ContinueCarouselSelection {
    val bKey = continueBucketKeyOf(item)
    return ContinueCarouselSelection(
        entryId = "item:${item.storedName}",
        storedName = item.storedName,
        ignoreKey = if (bKey != null) "series:$bKey" else "item:${item.storedName}",
    )
}

/**
 * Returns every actionable in-progress comic: all actively started comics (`READING`) plus the
 * next unread tome of each partially read multi-issue series without a `READING` tome.
 */
fun inProgressComicItems(items: List<ComicLibraryItem>): List<ComicLibraryItem> =
    buildContinueReadingCarousel(
        items = items,
        dismissedAtByKey = emptyMap(),
        ignoredKeys = emptySet(),
        limit = Int.MAX_VALUE,
    ).map { it.item }

/**
 * Returns full series context for every in-progress series (all tomes of multi-issue buckets that
 * have a `READING` tome or are partially read) plus standalone `READING` comics.
 */
fun inProgressSeriesItems(items: List<ComicLibraryItem>): List<ComicLibraryItem> {
    if (items.isEmpty()) return emptyList()
    class BucketFlags(var total: Int = 0, var readCount: Int = 0, var hasReading: Boolean = false)
    val buckets = HashMap<String, BucketFlags>()
    val itemBucketKey = ArrayList<String?>(items.size)
    for (item in items) {
        val bKey = continueBucketKeyOf(item)
        itemBucketKey += bKey
        if (bKey != null) {
            val flags = buckets.getOrPut(bKey) { BucketFlags() }
            flags.total++
            if (item.progress.isRead) flags.readCount++
            if (item.readStatus == ComicReadStatus.READING) flags.hasReading = true
        }
    }
    return buildList {
        for (i in items.indices) {
            val item = items[i]
            val bKey = itemBucketKey[i]
            val flags = bKey?.let { buckets[it] }
            val inActiveBucket = flags != null && flags.total >= 2 && (flags.hasReading || flags.readCount in 1 until flags.total)
            if (inActiveBucket || item.readStatus == ComicReadStatus.READING) {
                add(item)
            }
        }
    }
}

fun buildContinueReadingCarousel(
    items: List<ComicLibraryItem>,
    dismissedAtByKey: Map<String, Long> = emptyMap(),
    ignoredKeys: Set<String> = emptySet(),
    limit: Int = 24,
): List<ComicContinueEntry> {
    if (items.isEmpty() || limit <= 0) return emptyList()

    data class Bucket(
        val key: String,
        val rawName: String,
        val items: MutableList<ComicLibraryItem> = ArrayList(),
        var readCount: Int = 0,
        var hasReading: Boolean = false,
    )

    val bucketsByKey = LinkedHashMap<String, Bucket>()
    val bucketKeyByUniqueKey = HashMap<String, String>(items.size)

    for (item in items) {
        val bKey = continueBucketKeyOf(item)
        if (bKey != null) {
            val rawName = if (item.isExternal) {
                val rel = item.externalRelativePath?.replace('\\', '/').orEmpty()
                rel.substringBeforeLast('/').substringAfterLast('/')
            } else {
                item.effectiveSeries?.trim().orEmpty()
            }
            val bucket = bucketsByKey.getOrPut(bKey) { Bucket(bKey, rawName) }
            bucket.items += item
            if (item.progress.isRead) bucket.readCount++
            if (item.readStatus == ComicReadStatus.READING) bucket.hasReading = true
            bucketKeyByUniqueKey[item.uniqueKey] = bKey
        }
    }

    val sortedBuckets = HashMap<String, List<ComicLibraryItem>>()
    for ((bKey, bucket) in bucketsByKey) {
        val count = bucket.items.size
        if (count >= 2 && (bucket.hasReading || bucket.readCount in 1 until count)) {
            sortedBuckets[bKey] = bucket.items.sortedWith(ComicIssueComparator)
        }
    }

    val readingEntries = ArrayList<ComicContinueEntry>()
    val coveredBucketKeys = HashSet<String>()
    val seenReadingStoredNames = HashSet<String>()

    for (item in items) {
        if (item.readStatus != ComicReadStatus.READING) continue
        if (!seenReadingStoredNames.add(item.storedName)) continue
        val bKey = bucketKeyByUniqueKey[item.uniqueKey]
        val bucketItems = bKey?.let { sortedBuckets[it] }
        val isMulti = bucketItems != null && bucketItems.size >= 2
        if (bKey != null && isMulti) {
            coveredBucketKeys += bKey
        }
        val id = "item:${item.storedName}"
        val ignoreKey = if (bKey != null && isMulti) "series:$bKey" else id
        if (isContinueKeyIgnored(id, ignoredKeys) || isContinueKeyIgnored(ignoreKey, ignoredKeys)) continue
        val dismissedAt = dismissedAtByKey[id]
        if (dismissedAt != null && dismissedAt >= item.lastReadAt) continue

        val rawSeries = if (bKey != null && isMulti) {
            bucketsByKey[bKey]?.rawName
        } else {
            item.effectiveSeries
        }
        val readCount = if (isMulti) bucketItems.count { it.progress.isRead } else 0
        val totalCount = if (isMulti) bucketItems.size else 1
        readingEntries += ComicContinueEntry(
            id = id,
            item = item,
            kind = ComicContinueKind.READING,
            seriesTitle = rawSeries?.let(::cleanContinueSeriesTitle)?.takeIf { it.isNotBlank() },
            tomeBadge = extractShortTomeBadge(item),
            seriesReadCount = readCount,
            seriesTotalCount = totalCount,
            lastReadAt = item.lastReadAt,
            playlist = if (isMulti) bucketItems else listOf(item),
            ignoreKey = ignoreKey,
        )
    }

    readingEntries.sortWith(
        compareByDescending<ComicContinueEntry> { it.lastReadAt }
            .thenBy(ComicEntryNaturalComparator) { it.item.effectiveTitle },
    )

    val nextEntries = ArrayList<ComicContinueEntry>()
    for ((bKey, sorted) in sortedBuckets) {
        if (sorted.size < 2 || bKey in coveredBucketKeys) continue
        val readCount = sorted.count { it.progress.isRead }
        if (readCount !in 1 until sorted.size) continue

        val bucketLastReadAt = sorted.maxOf { it.lastReadAt }
        val id = "series:$bKey"
        if (isContinueKeyIgnored(id, ignoredKeys)) continue
        val dismissedAt = dismissedAtByKey[id]
        if (dismissedAt != null && dismissedAt >= bucketLastReadAt) continue

        val lastReadIdx = sorted.indexOfLast { it.progress.isRead }
        val nextUnread = (lastReadIdx + 1 until sorted.size)
            .firstOrNull { !sorted[it].progress.isRead }
            ?.let { sorted[it] }
            ?: sorted.firstOrNull { !it.progress.isRead }
            ?: continue

        val cleanedSeries = cleanContinueSeriesTitle(bucketsByKey[bKey]?.rawName.orEmpty())
            .takeIf { it.isNotBlank() }
        nextEntries += ComicContinueEntry(
            id = id,
            item = nextUnread,
            kind = ComicContinueKind.NEXT_IN_SERIES,
            seriesTitle = cleanedSeries,
            tomeBadge = extractShortTomeBadge(nextUnread),
            seriesReadCount = readCount,
            seriesTotalCount = sorted.size,
            lastReadAt = bucketLastReadAt,
            playlist = sorted,
            ignoreKey = id,
        )
    }

    nextEntries.sortWith(
        compareByDescending<ComicContinueEntry> { it.lastReadAt }
            .thenByDescending { it.seriesReadCount }
            .thenBy(ComicEntryNaturalComparator) { it.seriesTitle ?: it.item.effectiveTitle },
    )

    return (readingEntries + nextEntries).take(limit)
}

@Immutable
data class IgnoredContinueDisplayEntry(
    val ignoreKey: String,
    val title: String,
    val subtitle: String? = null,
    val coverPosterPath: String? = null,
    val isMissing: Boolean = false,
)

/**
 * Resolves persisted `KEY_LIBRARY_CONTINUE_IGNORED` keys (`"series:<bucketKey>"` or `"item:<storedName>"`)
 * into user-facing display rows with title, optional subtitle, and cover thumbnail.
 */
fun resolveIgnoredContinueEntries(
    ignoredKeys: Set<String>,
    items: List<ComicLibraryItem>,
): List<IgnoredContinueDisplayEntry> {
    if (ignoredKeys.isEmpty()) return emptyList()

    data class BucketInfo(
        val rawName: String,
        val items: MutableList<ComicLibraryItem> = ArrayList(),
    )

    val bucketsByKey = HashMap<String, BucketInfo>()
    val itemsByStoredName = HashMap<String, ComicLibraryItem>(items.size)
    for (item in items) {
        if (item.storedName !in itemsByStoredName) itemsByStoredName[item.storedName] = item
        val bKey = continueBucketKeyOf(item)
        if (bKey != null) {
            val rawName = if (item.isExternal) {
                val rel = item.externalRelativePath?.replace('\\', '/').orEmpty()
                rel.substringBeforeLast('/').substringAfterLast('/')
            } else {
                item.effectiveSeries?.trim().orEmpty()
            }
            bucketsByKey.getOrPut(bKey) { BucketInfo(rawName) }.items += item
        }
    }

    val resolved = ArrayList<IgnoredContinueDisplayEntry>(ignoredKeys.size)
    for (key in ignoredKeys) {
        when {
            key.startsWith("series:") -> {
                val bKey = key.removePrefix("series:")
                val suffix = externalSeriesRelativeSuffix(key)
                val bucket = bucketsByKey[bKey]
                    ?: if (suffix != null) {
                        bucketsByKey.entries.firstOrNull { (bk, _) ->
                            externalSeriesRelativeSuffix("series:$bk") == suffix
                        }?.value
                    } else null
                if (bucket != null && bucket.items.isNotEmpty()) {
                    val sorted = bucket.items.sortedWith(ComicIssueComparator)
                    val cover = sorted.firstOrNull { !it.coverPosterPath.isNullOrBlank() }?.coverPosterPath
                    val rawSeries = bucket.rawName.ifBlank { sorted.first().effectiveSeries.orEmpty() }
                    val displayTitle = cleanContinueSeriesTitle(rawSeries)
                        .ifBlank { cleanComicDisplayTitle(sorted.first().effectiveTitle) }
                    val subtitle = if (sorted.size >= 2) {
                        val readCount = sorted.count { it.progress.isRead }
                        "$readCount / ${sorted.size}"
                    } else {
                        sorted.first().originLabel.takeIf { it.isNotBlank() }
                    }
                    resolved += IgnoredContinueDisplayEntry(
                        ignoreKey = key,
                        title = displayTitle,
                        subtitle = subtitle,
                        coverPosterPath = cover,
                        isMissing = false,
                    )
                } else {
                    val folderFallback = bKey.substringAfter('|', bKey).substringAfterLast('/')
                    resolved += IgnoredContinueDisplayEntry(
                        ignoreKey = key,
                        title = cleanContinueSeriesTitle(folderFallback).ifBlank { folderFallback },
                        subtitle = null,
                        coverPosterPath = null,
                        isMissing = true,
                    )
                }
            }
            key.startsWith("item:") -> {
                val storedName = key.removePrefix("item:")
                val item = itemsByStoredName[storedName]
                if (item != null) {
                    val displayTitle = cleanComicDisplayTitle(item.effectiveTitle)
                    val subtitle = item.effectiveSeries?.let(::cleanContinueSeriesTitle)?.takeIf {
                        it.isNotBlank() && !it.equals(displayTitle, ignoreCase = true)
                    } ?: item.originLabel.takeIf { it.isNotBlank() }
                    resolved += IgnoredContinueDisplayEntry(
                        ignoreKey = key,
                        title = displayTitle,
                        subtitle = subtitle,
                        coverPosterPath = item.coverPosterPath,
                        isMissing = false,
                    )
                } else {
                    resolved += IgnoredContinueDisplayEntry(
                        ignoreKey = key,
                        title = storedName,
                        subtitle = null,
                        coverPosterPath = null,
                        isMissing = true,
                    )
                }
            }
            else -> {
                resolved += IgnoredContinueDisplayEntry(
                    ignoreKey = key,
                    title = key,
                    subtitle = null,
                    coverPosterPath = null,
                    isMissing = true,
                )
            }
        }
    }
    resolved.sortWith { a, b ->
        if (a.isMissing != b.isMissing) return@sortWith if (a.isMissing) 1 else -1
        ComicEntryNaturalComparator.compare(a.title, b.title)
    }
    return resolved
}

@Immutable
sealed interface ComicSeriesVolumeEntry {
    val uniqueKey: String

    @Immutable
    data class Owned(val item: ComicLibraryItem) : ComicSeriesVolumeEntry {
        override val uniqueKey: String get() = item.uniqueKey
    }

    @Immutable
    data class Missing(
        val issueNumber: Int,
        val titleHint: String? = null,
    ) : ComicSeriesVolumeEntry {
        override val uniqueKey: String get() = "missing|$issueNumber"
    }
}

private const val SERIES_GAP_MAX_ISSUE = 999
private const val SERIES_GAP_MAX_LEADING_MISSING = 10
private const val SERIES_GAP_MAX_INTERIOR_JUMP = 15
private const val SERIES_GAP_MAX_TOTAL = 25

private val ISSUE_RANGE_REGEX = Regex("""^0*(\d{1,3})\s*[-–—àa/]\s*0*(\d{1,3})$""")
private val ISSUE_LEADING_INT_SUFFIX_REGEX = Regex("""^0*(\d{1,3})[a-zA-Z]+$""")
private val OMNIBUS_TOME_RANGE_REGEX = Regex(
    """\b(?:tomes?|t\.?|vol(?:ume)?s?\.?|v\.?|#|n°|no\.?)\s*0*(\d{1,3})\s*(?:[-–—àa/]|to)\s*(?:tomes?|t\.?|vol(?:ume)?s?\.?|v\.?|#|n°|no\.?)?\s*0*(\d{1,3})\b""",
    RegexOption.IGNORE_CASE,
)

private fun parsePositiveTomeInt(raw: String): Int? =
    raw.trim()
        .removePrefix("#")
        .trimStart('0')
        .toIntOrNull()
        ?.takeIf { it in 1..SERIES_GAP_MAX_ISSUE }

/**
 * Builds the ordered list of owned volumes and automatically detected missing tome placeholders
 * for a series. Optionally merges missing entries (with title hints) from a matching reading order.
 */
fun buildSeriesVolumeEntries(
    group: ComicSeriesGroup,
    readingOrderMissingEntries: List<ComicReadingOrderEntryDto> = emptyList(),
    maxSynthesizedMissing: Int = SERIES_GAP_MAX_TOTAL,
): List<ComicSeriesVolumeEntry> {
    if (group.isStandaloneBucket || group.items.isEmpty()) {
        return group.items.map(ComicSeriesVolumeEntry::Owned)
    }

    val coveredIntegers = HashSet<Int>(group.items.size * 2)
    for (item in group.items) {
        val rawIssue = item.effectiveIssueNumber?.trim().orEmpty()
        if (rawIssue.isNotEmpty()) {
            val exact = rawIssue.toIntOrNull()
            if (exact != null && exact in 1..SERIES_GAP_MAX_ISSUE) {
                coveredIntegers.add(exact)
            } else {
                ISSUE_RANGE_REGEX.matchEntire(rawIssue)?.let { m ->
                    val s = m.groupValues[1].toIntOrNull()
                    val e = m.groupValues[2].toIntOrNull()
                    if (s != null && e != null && s in 1..SERIES_GAP_MAX_ISSUE && e in (s + 1)..SERIES_GAP_MAX_ISSUE && e - s <= 20) {
                        for (n in s..e) coveredIntegers.add(n)
                    }
                } ?: ISSUE_LEADING_INT_SUFFIX_REGEX.matchEntire(rawIssue)?.let { m ->
                    val n = m.groupValues[1].toIntOrNull()
                    if (n != null && n in 1..SERIES_GAP_MAX_ISSUE) {
                        coveredIntegers.add(n)
                    }
                }
            }
        }
        fun addOmnibusRanges(text: String) {
            for (m in OMNIBUS_TOME_RANGE_REGEX.findAll(text)) {
                val s = m.groupValues[1].toIntOrNull() ?: continue
                val e = m.groupValues[2].toIntOrNull() ?: continue
                if (s in 1..SERIES_GAP_MAX_ISSUE && e in (s + 1)..SERIES_GAP_MAX_ISSUE && e - s <= 20) {
                    for (n in s..e) coveredIntegers.add(n)
                }
            }
        }
        addOmnibusRanges(item.effectiveTitle)
        addOmnibusRanges(item.fileName)
    }

    val missingMap = LinkedHashMap<Int, String?>()
    if (coveredIntegers.isNotEmpty() && maxSynthesizedMissing > 0) {
        val sortedOwned = coveredIntegers.sorted()
        val firstOwned = sortedOwned.first()
        if (firstOwned in 2..(SERIES_GAP_MAX_LEADING_MISSING + 1)) {
            for (n in 1 until firstOwned) {
                if (missingMap.size >= maxSynthesizedMissing) break
                missingMap[n] = null
            }
        }
        for (i in 0 until sortedOwned.lastIndex) {
            if (missingMap.size >= maxSynthesizedMissing) break
            val a = sortedOwned[i]
            val b = sortedOwned[i + 1]
            val gap = b - a - 1
            if (gap in 1..SERIES_GAP_MAX_INTERIOR_JUMP) {
                for (n in (a + 1) until b) {
                    if (missingMap.size >= maxSynthesizedMissing) break
                    missingMap[n] = null
                }
            }
        }
    }

    if (readingOrderMissingEntries.isNotEmpty()) {
        val targetSeriesNorm = normalizeComicSearchText(cleanComicDisplayTitle(group.seriesName))
        for (entry in readingOrderMissingEntries) {
            if (entry.comicKey != null) continue
            if (normalizeComicSearchText(entry.seriesName) != targetSeriesNorm) continue
            val n = parsePositiveTomeInt(entry.tomeNumber) ?: continue
            if (n in coveredIntegers) continue
            val hint = entry.title.trim().takeIf { it.isNotBlank() }
            if (n in missingMap) {
                missingMap[n] = missingMap[n] ?: hint
            } else if (missingMap.size < maxSynthesizedMissing) {
                missingMap[n] = hint
            }
        }
    }

    if (missingMap.isEmpty()) {
        return group.items.map(ComicSeriesVolumeEntry::Owned)
    }

    val sortedMissing = missingMap.entries.sortedBy { it.key }
    val result = ArrayList<ComicSeriesVolumeEntry>(group.items.size + sortedMissing.size)
    var mIdx = 0
    for (item in group.items) {
        val num = item.effectiveIssueNumber?.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (num != null) {
            while (mIdx < sortedMissing.size && sortedMissing[mIdx].key.toDouble() < num) {
                val m = sortedMissing[mIdx++]
                result.add(ComicSeriesVolumeEntry.Missing(m.key, m.value))
            }
        } else {
            while (mIdx < sortedMissing.size) {
                val m = sortedMissing[mIdx++]
                result.add(ComicSeriesVolumeEntry.Missing(m.key, m.value))
            }
        }
        result.add(ComicSeriesVolumeEntry.Owned(item))
    }
    while (mIdx < sortedMissing.size) {
        val m = sortedMissing[mIdx++]
        result.add(ComicSeriesVolumeEntry.Missing(m.key, m.value))
    }
    return result
}

private val ComicIssueComparator: Comparator<ComicLibraryItem> = Comparator { a, b ->
    val na = a.effectiveIssueNumber?.toDoubleOrNull()?.takeIf { it.isFinite() }
    val nb = b.effectiveIssueNumber?.toDoubleOrNull()?.takeIf { it.isFinite() }
    when {
        na != null && nb != null && na != nb -> na.compareTo(nb)
        na != null && nb == null -> -1
        na == null && nb != null -> 1
        else -> ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
    }
}

fun groupComicsIntoSeries(
    items: List<ComicLibraryItem>,
    standaloneLabel: String,
): List<ComicSeriesGroup> {
    if (items.isEmpty()) return emptyList()
    val bySeries = linkedMapOf<String, Pair<String, MutableList<ComicLibraryItem>>>()
    val standalone = mutableListOf<ComicLibraryItem>()

    for (item in items) {
        val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
        if (series != null) {
            val normalizedKey = series.lowercase()
            bySeries.getOrPut(normalizedKey) { series to mutableListOf() }.second.add(item)
        } else {
            standalone += item
        }
    }

    val groups = mutableListOf<ComicSeriesGroup>()
    for ((_, pair) in bySeries) {
        val (displaySeriesName, list) = pair
        groups += ComicSeriesGroup(
            seriesName = displaySeriesName,
            isStandaloneBucket = false,
            items = list.sortedWith(ComicIssueComparator),
        )
    }
    groups.sortWith { a, b -> ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName) }
    if (standalone.isNotEmpty()) {
        groups += ComicSeriesGroup(
            seriesName = standaloneLabel,
            isStandaloneBucket = true,
            items = standalone.sortedWith(ComicIssueComparator),
        )
    }
    return groups
}

fun sortComicSeriesGroupsByRelevance(
    groups: List<ComicSeriesGroup>,
    sort: ComicLibrarySort,
    scoresByUniqueKey: Map<String, Int>,
): List<ComicSeriesGroup> {
    if (scoresByUniqueKey.isEmpty() || groups.size <= 1) {
        return sortComicSeriesGroups(groups, sort)
    }
    return groups.sortedWith { a, b ->
        val sa = a.items.maxOfOrNull { scoresByUniqueKey[it.uniqueKey] ?: 0 } ?: 0
        val sb = b.items.maxOfOrNull { scoresByUniqueKey[it.uniqueKey] ?: 0 } ?: 0
        val cmpScore = sb.compareTo(sa)
        if (cmpScore != 0) return@sortedWith cmpScore
        compareComicSeriesGroups(a, b, sort)
    }
}

private fun compareComicSeriesGroups(
    a: ComicSeriesGroup,
    b: ComicSeriesGroup,
    sort: ComicLibrarySort,
): Int = when (sort) {
    ComicLibrarySort.RECENT -> {
        val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
        if (cmpRecent != 0) cmpRecent
        else {
            val cmpFav = b.isFavorite.compareTo(a.isFavorite)
            if (cmpFav != 0) cmpFav
            else if (a.isStandaloneBucket != b.isStandaloneBucket) if (a.isStandaloneBucket) 1 else -1
            else ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
        }
    }
    ComicLibrarySort.UPDATED -> {
        val cmpUpdated = b.latestUpdatedAtMillis.compareTo(a.latestUpdatedAtMillis)
        if (cmpUpdated != 0) cmpUpdated
        else if (a.isStandaloneBucket != b.isStandaloneBucket) if (a.isStandaloneBucket) 1 else -1
        else ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
    }
    ComicLibrarySort.TITLE_AZ -> {
        if (a.isStandaloneBucket != b.isStandaloneBucket) if (a.isStandaloneBucket) 1 else -1
        else ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
    }
    ComicLibrarySort.PROGRESS -> {
        val cmpProg = b.progressFraction.compareTo(a.progressFraction)
        if (cmpProg != 0) cmpProg
        else ComicEntryNaturalComparator.compare(a.seriesName, b.seriesName)
    }
}

fun sortComicSeriesGroups(
    groups: List<ComicSeriesGroup>,
    sort: ComicLibrarySort,
): List<ComicSeriesGroup> {
    if (groups.size <= 1) return groups
    return groups.sortedWith { a, b -> compareComicSeriesGroups(a, b, sort) }
}

fun sortComicItemsByRelevance(
    items: List<ComicLibraryItem>,
    sort: ComicLibrarySort,
    scoresByUniqueKey: Map<String, Int>,
): List<ComicLibraryItem> {
    if (scoresByUniqueKey.isEmpty() || items.size <= 1) {
        return sortComicItems(items, sort)
    }
    return items.sortedWith { a, b ->
        val sa = scoresByUniqueKey[a.uniqueKey] ?: 0
        val sb = scoresByUniqueKey[b.uniqueKey] ?: 0
        val cmpScore = sb.compareTo(sa)
        if (cmpScore != 0) return@sortedWith cmpScore
        compareComicItems(a, b, sort)
    }
}

private fun compareComicItems(
    a: ComicLibraryItem,
    b: ComicLibraryItem,
    sort: ComicLibrarySort,
): Int = when (sort) {
    ComicLibrarySort.RECENT -> {
        val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
        if (cmpRecent != 0) cmpRecent
        else {
            val cmpFav = b.isFavorite.compareTo(a.isFavorite)
            if (cmpFav != 0) cmpFav
            else ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
        }
    }
    ComicLibrarySort.UPDATED -> {
        val cmpUpdated = b.updatedAtMillis.compareTo(a.updatedAtMillis)
        if (cmpUpdated != 0) cmpUpdated
        else ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
    }
    ComicLibrarySort.TITLE_AZ -> ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
    ComicLibrarySort.PROGRESS -> {
        val cmpProg = b.progress.progressFraction.compareTo(a.progress.progressFraction)
        if (cmpProg != 0) cmpProg
        else ComicEntryNaturalComparator.compare(a.effectiveTitle, b.effectiveTitle)
    }
}

fun sortComicItems(
    items: List<ComicLibraryItem>,
    sort: ComicLibrarySort,
): List<ComicLibraryItem> {
    if (items.size <= 1) return items
    return items.sortedWith { a, b -> compareComicItems(a, b, sort) }
}

/**
 * Returns the ordered playlist of sibling issues for [current] (its series in issue order, or
 * all items sorted naturally if standalone) so the reader can seamlessly advance to Next/Prev issue.
 */
fun orderedPlaylistForComic(
    current: ComicLibraryItem,
    allItems: List<ComicLibraryItem>,
): List<ComicLibraryItem> {
    val series = current.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
    if (series != null) {
        val siblings = allItems.filter { it.effectiveSeries?.equals(series, ignoreCase = true) == true }
        if (siblings.size > 1) return siblings.sortedWith(ComicIssueComparator)
    }
    return listOf(current)
}

internal class FolderNodePrecomputed(
    val leadItems: List<ComicLibraryItem>,
    val readCount: Int,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val isOfflineUnavailable: Boolean,
    val lastReadAt: Long,
    val latestUpdatedAtMillis: Long,
    val progressFraction: Float,
)

@Immutable
data class ComicFolderNode(
    val path: List<String>,
    val name: String,
    val directSubfolderCount: Int,
    val items: List<ComicLibraryItem>,
) {
    private var precomputed: FolderNodePrecomputed? = null

    internal fun withPrecomputed(stats: FolderNodePrecomputed): ComicFolderNode = apply {
        precomputed = stats
    }

    val uniqueKey: String get() = "folder|${path.joinToString("/")}"
    val isContainerFolder: Boolean get() = directSubfolderCount > 0
    private val lazyLeadItems: List<ComicLibraryItem> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (items.isEmpty()) return@lazy emptyList()
        val picked = ArrayList<ComicLibraryItem>(minOf(3, items.size))
        for (item in items) {
            if (item.coverPosterPath != null) {
                picked += item
                if (picked.size == 3) return@lazy picked
            }
        }
        for (item in items) {
            if (item.coverPosterPath == null) {
                picked += item
                if (picked.size == 3) break
            }
        }
        picked
    }
    val leadItems: List<ComicLibraryItem> get() = precomputed?.leadItems ?: lazyLeadItems

    private val lazyReadCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.count { it.readStatus == ComicReadStatus.READ }
    }
    val readCount: Int get() = precomputed?.readCount ?: lazyReadCount

    private val lazyIsFavorite: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.any { it.isFavorite }
    }
    val isFavorite: Boolean get() = precomputed?.isFavorite ?: lazyIsFavorite

    private val lazyIsHidden: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.isNotEmpty() && items.all { it.isHidden }
    }
    val isHidden: Boolean get() = precomputed?.isHidden ?: lazyIsHidden

    private val lazyIsOfflineUnavailable: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.all { it.isOfflineUnavailable }
    }
    val isOfflineUnavailable: Boolean get() = precomputed?.isOfflineUnavailable ?: lazyIsOfflineUnavailable

    private val lazyLastReadAt: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.maxOfOrNull { it.lastReadAt } ?: 0L
    }
    val lastReadAt: Long get() = precomputed?.lastReadAt ?: lazyLastReadAt

    private val lazyLatestUpdatedAtMillis: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.maxOfOrNull { it.updatedAtMillis } ?: 0L
    }
    val latestUpdatedAtMillis: Long get() = precomputed?.latestUpdatedAtMillis ?: lazyLatestUpdatedAtMillis

    val totalPageCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        items.sumOf { it.progress.pageCount.coerceAtLeast(0) }
    }
    val yearSpanLabel: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val years = items.mapNotNull {
            it.effectiveMetadata?.year ?: extractYearFromComicTitle(it.effectiveTitle)
        }
        if (years.isEmpty()) return@lazy null
        val min = years.min()
        val max = years.max()
        if (min == max) "$min" else "$min–$max"
    }
    private val lazyProgressFraction: Float by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (items.isEmpty()) 0f
        else (items.sumOf { it.progress.progressFraction.toDouble() } / items.size).toFloat().coerceIn(0f, 1f)
    }
    val progressFraction: Float get() = precomputed?.progressFraction ?: lazyProgressFraction
}

@Immutable
sealed interface ComicBrowseEntry {
    val uniqueKey: String
    val sortTitle: String
    val lastReadAt: Long
    val latestUpdatedAtMillis: Long
    val progressFraction: Float
    val isFavorite: Boolean

    @Immutable
    data class Subfolder(val node: ComicFolderNode) : ComicBrowseEntry {
        override val uniqueKey: String get() = node.uniqueKey
        override val sortTitle: String get() = node.name
        override val lastReadAt: Long get() = node.lastReadAt
        override val latestUpdatedAtMillis: Long get() = node.latestUpdatedAtMillis
        override val progressFraction: Float get() = node.progressFraction
        override val isFavorite: Boolean get() = node.isFavorite
    }

    @Immutable
    data class Series(val group: ComicSeriesGroup, val folderPath: List<String>? = null) : ComicBrowseEntry {
        override val uniqueKey: String get() = folderPath?.let { "series_folder|${it.joinToString("/")}" } ?: group.uniqueKey
        override val sortTitle: String get() = group.seriesName
        override val lastReadAt: Long get() = group.lastReadAt
        override val latestUpdatedAtMillis: Long get() = group.latestUpdatedAtMillis
        override val progressFraction: Float get() = group.progressFraction
        override val isFavorite: Boolean get() = group.isFavorite
    }

    @Immutable
    data class Album(val item: ComicLibraryItem) : ComicBrowseEntry {
        override val uniqueKey: String get() = item.uniqueKey
        override val sortTitle: String get() = item.effectiveTitle
        override val lastReadAt: Long get() = item.lastReadAt
        override val latestUpdatedAtMillis: Long get() = item.updatedAtMillis
        override val progressFraction: Float get() = item.progress.progressFraction
        override val isFavorite: Boolean get() = item.isFavorite
    }
}

/**
 * Picks up to 3 covers for a 3D series stack, always keeping the lead (front) album at index 0
 * and preferring items that already have cached cover thumbnails for indices 1 and 2.
 */
fun leadCoversForStack(items: List<ComicLibraryItem>): List<ComicLibraryItem> {
    if (items.size <= 1) return items
    val picked = ArrayList<ComicLibraryItem>(minOf(3, items.size))
    picked += items[0]
    for (i in 1 until items.size) {
        val candidate = items[i]
        if (candidate.coverPosterPath != null) {
            picked += candidate
            if (picked.size == 3) return picked
        }
    }
    for (i in 1 until items.size) {
        val candidate = items[i]
        if (candidate.coverPosterPath == null) {
            picked += candidate
            if (picked.size == 3) break
        }
    }
    return picked
}

private fun hasMultipleExternalSources(items: List<ComicLibraryItem>): Boolean {
    var firstId: String? = null
    for (i in items.indices) {
        val item = items[i]
        if (!item.isExternal) continue
        val id = item.externalSourceId ?: continue
        if (firstId == null) {
            firstId = id
        } else if (id != firstId) {
            return true
        }
    }
    return false
}

private fun isRangeNonBlank(s: String, start: Int, end: Int): Boolean {
    for (i in start until end) {
        if (!s[i].isWhitespace()) return true
    }
    return false
}

/**
 * Returns the exclusive end index in [rawRel] before the final non-blank filename segment,
 * or 0 if [rawRel] has <= 1 non-blank slash-delimited segments.
 */
private fun findFolderSegmentsEnd(rawRel: String): Int {
    var i = rawRel.length
    while (i > 0) {
        while (i > 0 && (rawRel[i - 1] == '/' || rawRel[i - 1] == '\\')) i--
        val segEnd = i
        while (i > 0 && rawRel[i - 1] != '/' && rawRel[i - 1] != '\\') i--
        val segStart = i
        if (segStart < segEnd && isRangeNonBlank(rawRel, segStart, segEnd)) {
            return segStart
        }
    }
    return 0
}

/**
 * Finds the next non-blank slash-delimited segment `[start, end)` in `rawRel[from..limit)` and
 * returns packed `Long` (`(start.toLong() shl 32) or (end.toLong() and 0xFFFFFFFFL)`), or `-1L`.
 */
private fun nextNonBlankSegment(rawRel: String, from: Int, limit: Int): Long {
    var i = from
    while (i < limit) {
        while (i < limit && (rawRel[i] == '/' || rawRel[i] == '\\')) i++
        if (i >= limit) return -1L
        val segStart = i
        while (i < limit && rawRel[i] != '/' && rawRel[i] != '\\') i++
        val segEnd = i
        if (isRangeNonBlank(rawRel, segStart, segEnd)) {
            return (segStart.toLong() shl 32) or (segEnd.toLong() and 0xFFFF_FFFFL)
        }
    }
    return -1L
}

private fun segStart(packed: Long): Int = (packed ushr 32).toInt()
private fun segEnd(packed: Long): Int = packed.toInt()

/**
 * Matches [prefix] case-insensitively against [item]'s external folder segments without allocating
 * any intermediate lists or substrings. Returns the scan offset inside `rawRel[0 until folderEnd]`
 * right after matching [prefix], or `-1` if [item]'s folder segments do not start with [prefix].
 */
private fun matchExternalFolderPrefix(
    item: ComicLibraryItem,
    includeOriginPrefix: Boolean,
    prefix: List<String>,
    rawRel: String,
    folderEnd: Int,
): Int {
    val hasOrigin = includeOriginPrefix && item.originLabel.isNotBlank()
    var segIdx = 0
    var pos = 0
    if (hasOrigin && prefix.isNotEmpty()) {
        if (!item.originLabel.equals(prefix[0], ignoreCase = true)) return -1
        segIdx = 1
    }
    while (segIdx < prefix.size) {
        val packed = nextNonBlankSegment(rawRel, pos, folderEnd)
        if (packed < 0L) return -1
        val s = segStart(packed)
        val e = segEnd(packed)
        val target = prefix[segIdx]
        if (e - s != target.length || !rawRel.regionMatches(s, target, 0, target.length, ignoreCase = true)) {
            return -1
        }
        pos = e + 1
        segIdx++
    }
    return pos
}

private fun externalItemFolderSegments(
    item: ComicLibraryItem,
    includeOriginPrefix: Boolean,
): List<String> {
    val rawRel = item.externalRelativePath.orEmpty()
    val folderEnd = findFolderSegmentsEnd(rawRel)
    val hasOrigin = includeOriginPrefix && item.originLabel.isNotBlank()
    if (folderEnd <= 0 && !hasOrigin) return emptyList()
    val result = ArrayList<String>(4)
    if (hasOrigin) {
        result += item.originLabel
    }
    var pos = 0
    while (pos < folderEnd) {
        val packed = nextNonBlankSegment(rawRel, pos, folderEnd)
        if (packed < 0L) break
        val s = segStart(packed)
        val e = segEnd(packed)
        result += rawRel.substring(s, e)
        pos = e + 1
    }
    return result
}

/**
 * Returns every external comic item located inside [folderPath] (including nested subfolders).
 */
fun itemsInsideComicFolder(
    items: List<ComicLibraryItem>,
    folderPath: List<String>,
): List<ComicLibraryItem> {
    if (folderPath.isEmpty()) return emptyList()
    val multiSource = hasMultipleExternalSources(items)
    val out = ArrayList<ComicLibraryItem>()
    for (i in items.indices) {
        val item = items[i]
        if (!item.isExternal) continue
        val rawRel = item.externalRelativePath.orEmpty()
        val folderEnd = findFolderSegmentsEnd(rawRel)
        if (matchExternalFolderPrefix(item, multiSource, folderPath, rawRel, folderEnd) >= 0) {
            out += item
        }
    }
    return out
}

/**
 * Early-exiting existence check for whether any external comic resides inside [folderPath].
 */
fun hasItemInsideComicFolder(
    items: List<ComicLibraryItem>,
    folderPath: List<String>,
): Boolean {
    if (folderPath.isEmpty()) return false
    val multiSource = hasMultipleExternalSources(items)
    for (i in items.indices) {
        val item = items[i]
        if (!item.isExternal) continue
        val rawRel = item.externalRelativePath.orEmpty()
        val folderEnd = findFolderSegmentsEnd(rawRel)
        if (matchExternalFolderPrefix(item, multiSource, folderPath, rawRel, folderEnd) >= 0) {
            return true
        }
    }
    return false
}

/**
 * Resolves the ancestor collection folder path to display as a breadcrumb in Series Detail.
 * Returns the parent collection segments (e.g. `["Terre d'Arran"]` for `Terre d'Arran/Elfes T01-T35/Elfes T01.cbz`
 * or for a standalone album sitting directly inside `Terre d'Arran/` alongside other entries),
 * or `emptyList()` for top-level series or isolated single-album folders.
 */
fun resolveSeriesParentFolderPath(
    group: ComicSeriesGroup,
    allItems: List<ComicLibraryItem>,
): List<String> {
    val multiSource = hasMultipleExternalSources(allItems)
    val segmentLists = group.items
        .filter { it.isExternal }
        .map { externalItemFolderSegments(it, multiSource) }
        .filter { it.isNotEmpty() }
    if (segmentLists.isEmpty()) return emptyList()

    val first = segmentLists.first()
    var prefixLen = first.size
    for (i in 1 until segmentLists.size) {
        val other = segmentLists[i]
        var match = 0
        val limit = minOf(prefixLen, other.size)
        while (match < limit && first[match].equals(other[match], ignoreCase = true)) {
            match++
        }
        prefixLen = match
        if (prefixLen == 0) return emptyList()
    }
    val commonPath = first.take(prefixLen)

    val groupKeys = group.items.mapTo(HashSet()) { it.uniqueKey }

    return if (group.items.size == 1) {
        val hasSiblingInCommonPath = allItems.any { item ->
            if (!item.isExternal || item.uniqueKey in groupKeys) return@any false
            val rawRel = item.externalRelativePath.orEmpty()
            val folderEnd = findFolderSegmentsEnd(rawRel)
            matchExternalFolderPrefix(item, multiSource, commonPath, rawRel, folderEnd) >= 0
        }
        if (hasSiblingInCommonPath) commonPath else commonPath.dropLast(1)
    } else {
        val hasSiblingSubfolderInCommonPath = allItems.any { item ->
            if (!item.isExternal || item.uniqueKey in groupKeys) return@any false
            val rawRel = item.externalRelativePath.orEmpty()
            val folderEnd = findFolderSegmentsEnd(rawRel)
            val afterPos = matchExternalFolderPrefix(item, multiSource, commonPath, rawRel, folderEnd)
            if (afterPos < 0) return@any false
            val usingOriginAtZero = multiSource && item.originLabel.isNotBlank() && commonPath.isEmpty()
            usingOriginAtZero || nextNonBlankSegment(rawRel, afterPos, folderEnd) >= 0L
        }
        if (hasSiblingSubfolderInCommonPath) commonPath else commonPath.dropLast(1)
    }
}

/**
 * Builds the hierarchical folder view at [currentPath] without flattening nested subfolders:
 * - Folders with at least one nested subfolder become [ComicBrowseEntry.Subfolder] (Collector boxset).
 * - Leaf folders with >= 2 comics (or internal series with >= 2 comics) become [ComicBrowseEntry.Series] (3D stack).
 * - Single isolated comics (or 1-comic leaf folders) become [ComicBrowseEntry.Album].
 */
fun buildComicFolderView(
    items: List<ComicLibraryItem>,
    currentPath: List<String>,
    sort: ComicLibrarySort,
): List<ComicBrowseEntry> {
    if (items.isEmpty()) return emptyList()

    val hasMultipleExternalSources = hasMultipleExternalSources(items)

    val internalSeriesCounts = HashMap<String, Pair<String, Int>>()
    for (item in items) {
        if (item.isExternal) continue
        val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val key = series.lowercase()
        val prev = internalSeriesCounts[key]
        internalSeriesCounts[key] = if (prev == null) series to 1 else prev.first to (prev.second + 1)
    }

    class FolderBucket(
        val displayName: String,
    ) {
        val subCounts: HashMap<String, Int> = HashMap()
        val subHasDeeperSubfolder: HashSet<String> = HashSet()
        val items: MutableList<ComicLibraryItem> = ArrayList()
        val leadWithCover: ArrayList<ComicLibraryItem> = ArrayList(3)
        val leadFallback: ArrayList<ComicLibraryItem> = ArrayList(3)
        var readCount: Int = 0
        var anyFavorite: Boolean = false
        var allHidden: Boolean = true
        var allOffline: Boolean = true
        var maxLastReadAt: Long = 0L
        var maxUpdatedAtMillis: Long = 0L
        var progressSum: Double = 0.0

        fun addItem(item: ComicLibraryItem) {
            this.items.add(item)
            if (item.coverPosterPath != null) {
                if (leadWithCover.size < 3) leadWithCover.add(item)
            } else if (leadWithCover.size + leadFallback.size < 3) {
                leadFallback.add(item)
            }
            if (item.readStatus == ComicReadStatus.READ) readCount++
            if (item.isFavorite) anyFavorite = true
            if (!item.isHidden) allHidden = false
            if (!item.isOfflineUnavailable) allOffline = false
            if (item.lastReadAt > maxLastReadAt) maxLastReadAt = item.lastReadAt
            if (item.updatedAtMillis > maxUpdatedAtMillis) maxUpdatedAtMillis = item.updatedAtMillis
            progressSum += item.progress.progressFraction.toDouble()
        }

        fun buildPrecomputed(): FolderNodePrecomputed {
            val size = this.items.size
            val leads = when {
                leadWithCover.size == 3 -> leadWithCover
                leadFallback.isEmpty() -> leadWithCover
                else -> ArrayList<ComicLibraryItem>(minOf(3, size)).apply {
                    addAll(leadWithCover)
                    val remaining = 3 - this.size
                    for (i in 0 until minOf(remaining, leadFallback.size)) {
                        add(leadFallback[i])
                    }
                }
            }
            return FolderNodePrecomputed(
                leadItems = leads,
                readCount = readCount,
                isFavorite = anyFavorite,
                isHidden = size > 0 && allHidden,
                isOfflineUnavailable = size == 0 || allOffline,
                lastReadAt = maxLastReadAt,
                latestUpdatedAtMillis = maxUpdatedAtMillis,
                progressFraction = if (size == 0) 0f else (progressSum / size).toFloat().coerceIn(0f, 1f),
            )
        }
    }

    val directAlbums = ArrayList<ComicBrowseEntry.Album>()
    val childBuckets = LinkedHashMap<String, FolderBucket>()
    val depth = currentPath.size

    for (item in items) {
        if (item.isExternal) {
            val rawRel = item.externalRelativePath.orEmpty()
            val folderEnd = findFolderSegmentsEnd(rawRel)
            val afterPos = matchExternalFolderPrefix(item, hasMultipleExternalSources, currentPath, rawRel, folderEnd)
            if (afterPos < 0) continue

            val hasOrigin = hasMultipleExternalSources && item.originLabel.isNotBlank()
            val childFromOrigin = hasOrigin && depth == 0
            val childName: String
            var scanPos = afterPos
            if (childFromOrigin) {
                childName = item.originLabel
            } else {
                val childPacked = nextNonBlankSegment(rawRel, scanPos, folderEnd)
                if (childPacked < 0L) {
                    directAlbums += ComicBrowseEntry.Album(item)
                    continue
                }
                childName = rawRel.substring(segStart(childPacked), segEnd(childPacked))
                scanPos = segEnd(childPacked) + 1
            }

            val childKey = childName.lowercase()
            val bucket = childBuckets.getOrPut(childKey) { FolderBucket(displayName = childName) }
            bucket.addItem(item)

            val subPacked = nextNonBlankSegment(rawRel, scanPos, folderEnd)
            if (subPacked >= 0L) {
                val subKey = rawRel.substring(segStart(subPacked), segEnd(subPacked)).lowercase()
                bucket.subCounts[subKey] = (bucket.subCounts[subKey] ?: 0) + 1
                if (nextNonBlankSegment(rawRel, segEnd(subPacked) + 1, folderEnd) >= 0L) {
                    bucket.subHasDeeperSubfolder += subKey
                }
            }
        } else {
            val series = item.effectiveSeries?.trim()?.takeIf { it.isNotEmpty() }
            val info = series?.let { internalSeriesCounts[it.lowercase()] }
            val internalSeg = if (info != null && info.second >= 2) info.first else null
            if (depth == 0) {
                if (internalSeg == null) {
                    directAlbums += ComicBrowseEntry.Album(item)
                } else {
                    val childKey = internalSeg.lowercase()
                    val bucket = childBuckets.getOrPut(childKey) { FolderBucket(displayName = internalSeg) }
                    bucket.addItem(item)
                }
            } else if (depth == 1 && internalSeg != null && internalSeg.equals(currentPath[0], ignoreCase = true)) {
                directAlbums += ComicBrowseEntry.Album(item)
            }
        }
    }

    val entries = ArrayList<ComicBrowseEntry>(childBuckets.size + directAlbums.size)
    for ((_, bucket) in childBuckets) {
        val realSubfolderCount = bucket.subCounts.count { (subKey, count) ->
            subKey in bucket.subHasDeeperSubfolder || count >= 2
        }
        when {
            realSubfolderCount > 0 -> {
                entries += ComicBrowseEntry.Subfolder(
                    ComicFolderNode(
                        path = currentPath + bucket.displayName,
                        name = bucket.displayName,
                        directSubfolderCount = bucket.subCounts.size,
                        items = bucket.items,
                    ).withPrecomputed(bucket.buildPrecomputed()),
                )
            }
            bucket.items.size >= 2 -> {
                val sortedItems = bucket.items.sortedWith(ComicIssueComparator)
                entries += ComicBrowseEntry.Series(
                    group = ComicSeriesGroup(
                        seriesName = bucket.displayName,
                        isStandaloneBucket = false,
                        items = sortedItems,
                    ),
                    folderPath = currentPath + bucket.displayName,
                )
            }
            bucket.items.size == 1 -> {
                entries += ComicBrowseEntry.Album(bucket.items.first())
            }
        }
    }
    entries.addAll(directAlbums)

    if (entries.size <= 1) return entries
    val isSubfolderView = currentPath.isNotEmpty()
    fun entryTier(entry: ComicBrowseEntry): Int = when (entry) {
        is ComicBrowseEntry.Subfolder -> 0
        is ComicBrowseEntry.Series -> 1
        is ComicBrowseEntry.Album -> if (isSubfolderView) 2 else 1
    }
    fun compareFallback(a: ComicBrowseEntry, b: ComicBrowseEntry): Int {
        val cmpTier = entryTier(a).compareTo(entryTier(b))
        if (cmpTier != 0) return cmpTier
        if (isSubfolderView && a is ComicBrowseEntry.Album && b is ComicBrowseEntry.Album) {
            return ComicIssueComparator.compare(a.item, b.item)
        }
        return ComicEntryNaturalComparator.compare(a.sortTitle, b.sortTitle)
    }
    return entries.sortedWith { a, b ->
        when (sort) {
            ComicLibrarySort.RECENT -> {
                val cmpRecent = b.lastReadAt.compareTo(a.lastReadAt)
                if (cmpRecent != 0) cmpRecent
                else {
                    val cmpFav = b.isFavorite.compareTo(a.isFavorite)
                    if (cmpFav != 0) cmpFav
                    else compareFallback(a, b)
                }
            }
            ComicLibrarySort.UPDATED -> {
                val cmpUpdated = b.latestUpdatedAtMillis.compareTo(a.latestUpdatedAtMillis)
                if (cmpUpdated != 0) cmpUpdated
                else compareFallback(a, b)
            }
            ComicLibrarySort.TITLE_AZ -> compareFallback(a, b)
            ComicLibrarySort.PROGRESS -> {
                val cmpProg = b.progressFraction.compareTo(a.progressFraction)
                if (cmpProg != 0) cmpProg
                else compareFallback(a, b)
            }
        }
    }
}

/**
 * Resolves the canonical key under which a comic series or album is indexed in `semantic_vector`.
 * Mirrors [buildComicSemanticSeriesInputs]: every non-standalone [ComicSeriesGroup] is indexed
 * under its `series|...` `uniqueKey` even when it contains a single album (such as an intégrale
 * or one-shot grouped under its own series name). Only items sitting inside an
 * `isStandaloneBucket` group are indexed under `album|<item.uniqueKey>`.
 *
 * Series opened from **Dossiers** mode carry a folder-derived `uniqueKey` (e.g.
 * `series|Le Trône de fer (Albums T01-T06)`) that does not exist in `semantic_vector`; this maps
 * it back to the best-matching canonical entry from [allSeriesGroups].
 */
fun resolveCanonicalSemanticSeriesKey(
    group: ComicSeriesGroup,
    allSeriesGroups: List<ComicSeriesGroup>,
    expandedAlbumItem: ComicLibraryItem? = null,
): String {
    if (expandedAlbumItem == null &&
        allSeriesGroups.any { !it.isStandaloneBucket && it.uniqueKey == group.uniqueKey }
    ) {
        return group.uniqueKey
    }
    val targetItemKeys = expandedAlbumItem?.let { setOf(it.uniqueKey) }
        ?: group.items.mapTo(HashSet(group.items.size)) { it.uniqueKey }
    val leadKey = (expandedAlbumItem ?: group.leadItem).uniqueKey
    var bestGroup: ComicSeriesGroup? = null
    var bestOverlap = 0
    var bestContainsLead = false
    for (candidate in allSeriesGroups) {
        if (candidate.isStandaloneBucket) continue
        val overlap = candidate.items.count { it.uniqueKey in targetItemKeys }
        if (overlap == 0) continue
        val containsLead = candidate.items.any { it.uniqueKey == leadKey }
        val isBetter = when {
            overlap != bestOverlap -> overlap > bestOverlap
            containsLead != bestContainsLead -> containsLead
            bestGroup == null -> true
            candidate.items.size != bestGroup.items.size -> candidate.items.size > bestGroup.items.size
            else -> candidate.uniqueKey < bestGroup.uniqueKey
        }
        if (isBetter) {
            bestGroup = candidate
            bestOverlap = overlap
            bestContainsLead = containsLead
        }
    }
    if (bestGroup != null) {
        return bestGroup.uniqueKey
    }
    val inStandalone = allSeriesGroups.any { sg ->
        sg.isStandaloneBucket && sg.items.any { it.uniqueKey == leadKey }
    }
    return if (inStandalone || expandedAlbumItem != null) "album|$leadKey" else group.uniqueKey
}
