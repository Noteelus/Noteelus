package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.common.IoDispatcher
import com.melanoxy.noteelus.core.crypto.sha256Hex
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.ComicExternalFolderAccess
import com.melanoxy.noteelus.core.platform.ComicExternalSource
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticSeriesInput
import kotlinx.coroutines.withContext

private const val INTERIOR_SAMPLE_WIDTH_PX = 384
private const val INTERIOR_SAMPLE_JPEG_QUALITY = 78
private val AUTHOR_SPLIT_REGEX = Regex("""[,;/|&·]+""")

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
    val inputs = ArrayList<ComicSemanticSeriesInput>(groups.size)

    for (group in groups) {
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
        val textHash = sha256Hex(textDoc)
        val visualHash = coverPath?.let { path ->
            sha256Hex("$path|${coverItem.sizeBytes ?: 0L}|${coverItem.updatedAtMillis}")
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
            seriesKey = group.uniqueKey,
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
    val targetAuthors = extractNormalizedAuthors(target)
    if (targetAuthors.isEmpty()) return emptyList()

    data class Ranked(val sharedCount: Int, val group: ComicSeriesGroup)
    val matches = ArrayList<Ranked>()
    for (candidate in allSeries) {
        if (candidate.uniqueKey == target.uniqueKey) continue
        val candAuthors = extractNormalizedAuthors(candidate)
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

private fun extractNormalizedAuthors(group: ComicSeriesGroup): Set<String> {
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
