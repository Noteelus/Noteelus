package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingStateEntity
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticSeriesInput
import kotlinx.coroutines.withContext

private const val INTERIOR_SAMPLE_WIDTH_PX = 384
private const val INTERIOR_SAMPLE_JPEG_QUALITY = 78
private val AUTHOR_SPLIT_REGEX = Regex("""[,;/|&·]+""")

private class CachedContentSignature(
    val extRef: List<ComicExternalIndexEntry>,
    val extSize: Int,
    val extBlock: String,
    val filesRef: List<GalleryFile>,
    val filesSize: Int,
    val filesBlock: String,
    val statesRef: Map<String, ComicReadingStateEntity>,
    val statesSize: Int,
    val metaBlock: String,
    val coverCount: Int,
    val includeInteriorPages: Boolean,
    val fullHash: String,
)

@kotlin.concurrent.Volatile
private var cachedContentSignature: CachedContentSignature? = null

/**
 * Computes a deterministic content fingerprint for everything that affects comic semantic vectors
 * or online metadata coverage. Deliberately excludes reading progress (`currentPage`, `pageCount`,
 * `isRead`, `lastReadAt`, `bookmarksJson`, `isFavorite`, `doublePageOffsetOverride`) so turning
 * pages or toggling favorites never triggers spurious re-indexing.
 */
fun computeComicLibraryContentSignature(
    externalEntries: List<ComicExternalIndexEntry>,
    libraryFiles: List<GalleryFile>,
    externalCoverCount: Int,
    comicStates: Map<String, ComicReadingStateEntity>,
    includeInteriorPages: Boolean,
): String {
    val prev = cachedContentSignature

    val extBlock = if (prev != null && prev.extRef === externalEntries && prev.extSize == externalEntries.size) {
        prev.extBlock
    } else if (externalEntries.isEmpty()) {
        ""
    } else {
        val sortedExt = externalEntries.sortedBy { it.uniqueKey }
        buildString(sortedExt.size * 64) {
            for (e in sortedExt) {
                append("E|").append(e.uniqueKey)
                    .append('|').append(e.relativePath)
                    .append('|').append(e.sizeBytes)
                    .append('|').append(e.lastModifiedMillis)
                    .append('\n')
            }
        }
    }

    val filesBlock = if (prev != null && prev.filesRef === libraryFiles && prev.filesSize == libraryFiles.size) {
        prev.filesBlock
    } else if (libraryFiles.isEmpty()) {
        ""
    } else {
        val sortedFiles = libraryFiles.sortedBy { it.storedName }
        buildString(sortedFiles.size * 48) {
            for (f in sortedFiles) {
                append("F|").append(f.storedName)
                    .append('|').append(f.name.orEmpty())
                    .append('|').append(f.size)
                    .append('|').append(f.addedAtMillis)
                    .append('\n')
            }
        }
    }

    val metaBlock = if (prev != null && prev.statesRef === comicStates && prev.statesSize == comicStates.size) {
        prev.metaBlock
    } else if (comicStates.isEmpty()) {
        ""
    } else {
        val metaEntries = comicStates.entries.filter { (_, st) ->
            !st.titleOverride.isNullOrBlank() ||
                !st.seriesOverride.isNullOrBlank() ||
                !st.issueNumberOverride.isNullOrBlank() ||
                !st.writerOverride.isNullOrBlank() ||
                !st.pencillerOverride.isNullOrBlank() ||
                !st.publisherOverride.isNullOrBlank() ||
                st.yearOverride != null ||
                !st.genreOverride.isNullOrBlank() ||
                !st.summaryOverride.isNullOrBlank() ||
                !st.readingDirectionOverride.isNullOrBlank()
        }.sortedBy { it.key }
        if (metaEntries.isEmpty()) {
            ""
        } else {
            buildString(metaEntries.size * 48) {
                for ((key, st) in metaEntries) {
                    append("M|").append(key)
                        .append('|').append(st.titleOverride.orEmpty())
                        .append('|').append(st.seriesOverride.orEmpty())
                        .append('|').append(st.issueNumberOverride.orEmpty())
                        .append('|').append(st.writerOverride.orEmpty())
                        .append('|').append(st.pencillerOverride.orEmpty())
                        .append('|').append(st.publisherOverride.orEmpty())
                        .append('|').append(st.yearOverride?.toString().orEmpty())
                        .append('|').append(st.genreOverride.orEmpty())
                        .append('|').append(st.summaryOverride.orEmpty())
                        .append('|').append(st.readingDirectionOverride.orEmpty())
                        .append('\n')
                }
            }
        }
    }

    if (prev != null &&
        prev.coverCount == externalCoverCount &&
        prev.includeInteriorPages == includeInteriorPages &&
        prev.extBlock == extBlock &&
        prev.filesBlock == filesBlock &&
        prev.metaBlock == metaBlock
    ) {
        return prev.fullHash
    }

    val payload = buildString(64 + extBlock.length + filesBlock.length + metaBlock.length) {
        append("v1|int=").append(includeInteriorPages).append("|cov=").append(externalCoverCount).append('\n')
        append(extBlock)
        append(filesBlock)
        append(metaBlock)
    }
    val hash = sha256Hex(payload)
    cachedContentSignature = CachedContentSignature(
        extRef = externalEntries,
        extSize = externalEntries.size,
        extBlock = extBlock,
        filesRef = libraryFiles,
        filesSize = libraryFiles.size,
        filesBlock = filesBlock,
        statesRef = comicStates,
        statesSize = comicStates.size,
        metaBlock = metaBlock,
        coverCount = externalCoverCount,
        includeInteriorPages = includeInteriorPages,
        fullHash = hash,
    )
    return hash
}

/**
 * Builds multimodal semantic indexing inputs for every comic series / standalone album group.
 * Optionally attaches a lazy interior-page JPEG sampler (pages ~15% and ~50%) so EmbeddingGemma 2
 * captures true art style rather than just cover typography/logos.
 */
fun buildComicSemanticSeriesInputs(
    items: List<ComicLibraryItem>,
    standaloneLabel: String,
    includeInteriorPages: Boolean,
    comicOpener: ComicBookOpener,
    externalAccess: ComicExternalFolderAccess,
    externalEntryByUniqueKey: Map<String, ComicExternalIndexEntry>,
    externalSourceById: Map<String, ComicExternalSource>,
): List<ComicSemanticSeriesInput> {
    if (items.isEmpty()) return emptyList()
    val groups = groupComicsIntoSeries(items, standaloneLabel)
    val expandedUnits = ArrayList<Pair<String, ComicSeriesGroup>>(groups.size)
    for (group in groups) {
        if (group.isStandaloneBucket) {
            for (item in group.items) {
                val itemTitle = cleanComicDisplayTitle(item.effectiveTitle)
                expandedUnits += "album|${item.uniqueKey}" to ComicSeriesGroup(
                    seriesName = itemTitle,
                    isStandaloneBucket = false,
                    items = listOf(item),
                )
            }
        } else {
            expandedUnits += group.uniqueKey to group
        }
    }
    val inputs = ArrayList<ComicSemanticSeriesInput>(expandedUnits.size)

    for ((semanticKey, group) in expandedUnits) {
        val lead = group.leadItem
        val meta = group.mergedMetadata
        val cleanTitle = cleanComicDisplayTitle(group.seriesName)
        val uniqueIssueTitles = group.items
            .asSequence()
            .map { cleanComicDisplayTitle(it.effectiveTitle) }
            .filter { it.isNotBlank() && !it.equals(cleanTitle, ignoreCase = true) }
            .distinct()
            .take(12)
            .toList()

        val textDoc = buildString(280) {
            append("Série: ").append(cleanTitle).append('\n')
            meta?.writer?.takeIf { it.isNotBlank() }?.let { append("Scénario: ").append(it).append('\n') }
            meta?.penciller?.takeIf { it.isNotBlank() }?.let { append("Dessin: ").append(it).append('\n') }
            meta?.publisher?.takeIf { it.isNotBlank() }?.let { append("Éditeur: ").append(it).append('\n') }
            meta?.genre?.takeIf { it.isNotBlank() }?.let { append("Genre: ").append(it).append('\n') }
            group.yearSpanLabel?.let { append("Années: ").append(it).append('\n') }
            if (group.effectiveManga) append("Format: Manga\n")
            val parentFolder = lead.externalRelativePath?.substringBeforeLast('/', missingDelimiterValue = "")
                ?.takeIf { it.isNotBlank() }
                ?: lead.originLabel.takeIf { it.isNotBlank() && it != standaloneLabel }
            parentFolder?.let { append("Collection: ").append(it).append('\n') }
            meta?.summary?.takeIf { it.isNotBlank() }?.let { append("Résumé: ").append(it.trim()).append('\n') }
            if (uniqueIssueTitles.isNotEmpty()) {
                append("Tomes: ").append(uniqueIssueTitles.joinToString(" · "))
            }
        }.trim()

        val coverItem = group.items.firstOrNull { !it.coverPosterPath.isNullOrBlank() } ?: lead
        val coverPath = coverItem.coverPosterPath?.takeIf { it.isNotBlank() }
        val coverMtime = externalEntryByUniqueKey[coverItem.uniqueKey]?.lastModifiedMillis ?: coverItem.updatedAtMillis
        val textHash = sha256Hex(textDoc)
        val visualHash = coverPath?.let { path ->
            sha256Hex("$path|${coverItem.sizeBytes ?: 0L}|$coverMtime")
        }

        val sampler: (suspend () -> List<ByteArray>)? = if (
            includeInteriorPages &&
            coverPath != null &&
            !lead.isOfflineUnavailable &&
            !lead.isOnlineOnly
        ) {
            val extEntry = externalEntryByUniqueKey[lead.uniqueKey]
            val extSource = lead.externalSourceId?.let { externalSourceById[it] }
            val capturedLead = lead
            suspend {
                withContext(IoDispatcher) {
                    val session = runCatching {
                        when {
                            capturedLead.isExternal && extEntry != null && extSource != null ->
                                externalAccess.openComicSession(extEntry.toFileEntry(), extSource, comicOpener)
                            capturedLead.path.isNotEmpty() ->
                                comicOpener.open(capturedLead.path, capturedLead.fileName)
                            else -> null
                        }
                    }.getOrNull() ?: return@withContext emptyList()
                    try {
                        val pageCount = session.pageCount
                        if (pageCount < 4) return@withContext emptyList()
                        val indices = buildList {
                            val early = (pageCount * 0.15f).toInt().coerceIn(2, pageCount - 1)
                            add(early)
                            val mid = (pageCount * 0.50f).toInt().coerceIn(2, pageCount - 1)
                            if (mid != early) add(mid)
                        }
                        val out = ArrayList<ByteArray>(indices.size)
                        for (idx in indices) {
                            val page = runCatching { session.renderPage(idx, INTERIOR_SAMPLE_WIDTH_PX) }.getOrNull()
                                ?: continue
                            val jpeg = runCatching {
                                encodeComicBitmapToJpeg(page.picture, normalizedCrop = null, quality = INTERIOR_SAMPLE_JPEG_QUALITY)
                            }.getOrNull()
                            if (jpeg != null && jpeg.size >= 64) {
                                out += jpeg
                            }
                        }
                        out
                    } finally {
                        runCatching { session.close() }
                    }
                }
            }
        } else {
            null
        }

        inputs += ComicSemanticSeriesInput(
            seriesKey = semanticKey,
            seriesName = cleanTitle,
            textDocument = textDoc,
            textHash = textHash,
            coverPath = coverPath,
            visualHash = visualHash,
            sampleInteriorPages = sampler,
        )
    }
    return inputs
}

/**
 * Deterministic author-matching helper ("Mêmes auteurs") requiring zero ML runtime.
 * Splits writer & penciller strings cleanly and ranks other series by shared author count.
 */
fun findSameAuthorsSeries(
    target: ComicSeriesGroup,
    allSeries: List<ComicSeriesGroup>,
    limit: Int = 12,
): List<ComicSeriesGroup> {
    if (allSeries.size < 2 || limit <= 0) return emptyList()
    val targetAuthors = target.normalizedAuthors
    if (targetAuthors.isEmpty()) return emptyList()

    data class Ranked(val sharedCount: Int, val group: ComicSeriesGroup)
    val matches = ArrayList<Ranked>()
    for (candidate in allSeries) {
        if (candidate.uniqueKey == target.uniqueKey) continue
        val candAuthors = candidate.normalizedAuthors
        if (candAuthors.isEmpty()) continue
        var shared = 0
        for (a in targetAuthors) {
            if (a in candAuthors) shared++
        }
        if (shared > 0) {
            matches += Ranked(shared, candidate)
        }
    }
    matches.sortWith(
        compareByDescending<Ranked> { it.sharedCount }
            .thenByDescending { it.group.isFavorite }
            .thenByDescending { it.group.lastReadAt }
            .thenBy { it.group.seriesName.lowercase() },
    )
    return matches.take(limit).map { it.group }
}

/**
 * Splits a raw metadata author field (`"Dufaux, Miralles"`) into clean display pills.
 */
fun splitComicMetaTags(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(AUTHOR_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.length >= 2 }
        .distinctBy { normalizeComicSearchText(it) }
}

internal fun extractNormalizedAuthors(group: ComicSeriesGroup): Set<String> {
    val meta = group.mergedMetadata ?: return emptySet()
    val out = LinkedHashSet<String>()
    for (raw in listOfNotNull(meta.writer, meta.penciller)) {
        for (part in raw.split(AUTHOR_SPLIT_REGEX)) {
            val norm = normalizeComicSearchText(part)
            if (norm.length >= 3) out += norm
        }
    }
    return out
}
