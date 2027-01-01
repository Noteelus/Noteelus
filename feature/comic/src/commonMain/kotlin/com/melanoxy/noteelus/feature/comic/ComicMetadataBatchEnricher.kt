package com.melanoxy.noteelus.feature.comic

import androidx.compose.runtime.Immutable
import com.melanoxy.noteelus.core.platform.ComicBookMetadata
import com.melanoxy.noteelus.core.platform.ComicEntryNaturalComparator
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Immutable
data class ComicMetadataBatchProgress(
    val processed: Int = 0,
    val total: Int = 0,
    val enriched: Int = 0,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
)

data class ComicMetadataEnrichTarget(
    val seriesName: String,
    val checkedKey: String,
    val query: String,
    val leadItem: ComicLibraryItem,
)

private val LOOKUP_LEADING_NOISE_REGEX = Regex(
    """^(?:\([^)]{1,16}\)\s*|\[[^\]]{1,24}]\s*|BD\s*[-–—]\s*|\d{1,2}\s*[-–—]\s+)""",
    RegexOption.IGNORE_CASE,
)
private val LOOKUP_EXT_REGEX = Regex("""\.(cbz|cbr|cb7|cbt|pdf)$""", RegexOption.IGNORE_CASE)
private val LOOKUP_SPACED_LETTERS_REGEX = Regex("""\b(?:[A-Za-z]\s+){3,}[A-Za-z]\b""")
private val LOOKUP_BRACKET_BLOCK_REGEX = Regex("""\([^)]*\)|\[[^\]]*]|\{[^}]*}|\[[^}]*}""")
private val LOOKUP_NOISE_TOKEN_IN_BRACKETS = Regex(
    """\b(?:t\d+|tomes?|int[ée]grale|int|hs|hors[- ]s[ée]rie|comics?|bd|bdx|fr|vf|vostfr|eng|en|cbz|cbr|cb7|cbt|pdf|hd|uhd|pack|complet|dvd|collectif|partiel|manque|panini|delcourt|urban|soleil|dargaud|dupuis|glenat|gl[ée]nat|kana|pika|ankama|humano[iï]des|r[ée]fl[ée]xions|marvel|dc|renaissance|ygg|ebdz|doom|slg)\b|\d{4}\s*(?:[-–—àa]\s*\d{4})?|#\d+|\d+\s*(?:tomes?|t|dvd|hs)\b|\b\d{1,3}\s*[-–—àa]\s*\d{1,3}\b""",
    RegexOption.IGNORE_CASE,
)
private val LOOKUP_TRAILING_RANGE_REGEX = Regex(
    """(?:\s*[-–—:,·]\s*|\s+)(?:(?:bd\s+)?(?:l['’]\s*)?(?:int[ée]grales?|int|version\s+int[ée]grale|pack(?:\s+complet)?|one[- ]shot|hors[- ]s[ée]rie|hs|tomes?|tom|volumes?|vol\.?|part\s+\d+|comics?|t|v\d+|black\s+label|edition\s+original|2[èe]me\s+edition|\d+(?:[èe]me|er|e)\s+[ée]dition|num[ée]ros?[- ]bdfr|origins)\b.*|(?:t\.?\s*)?\d{1,3}\s*(?:[-–—àa]|et)\s*(?:t\.?\s*)?\d{1,3}\b.*|\d{1,3}\s*(?:tomes?|t|hs|num[ée]ros?)\b.*|\d{3,4}x\d{3,4}\b.*|\+\s*.*|#\d+.*|(?:(?:\b(?:fr|vf|vo|eng|cbz|cbr|cb7|cbt|pdf|hd|bd|lu|complet|collectif|panini|delcourt|urban\s*comics|soleil|gl[ée]nat|dargaud|dupuis|les\s+humano[iï]des\s+associ[ée]s|r[ée]fl[ée]xions|lu\s+partiel)\b|&)\s*)+)$""",
    RegexOption.IGNORE_CASE,
)
private val LOOKUP_MULTI_SPACE_REGEX = Regex("""\s+""")
private val LOOKUP_DOT_SEP_REGEX = Regex("""\.+""")
private val LOOKUP_ARTICLE_SUFFIX_REGEX = Regex("""^(.*?)\s*\(\s*(le|la|les|l['’]|une|un|the)\s*\)$""", RegexOption.IGNORE_CASE)
private val LOOKUP_COMMA_ARTICLE_REGEX = Regex("""^(.*?)\s*,\s*(le|la|les|l['’]|une|un|the)\b\s*(.*)$""", RegexOption.IGNORE_CASE)
private val LOOKUP_PRESENTE_PREFIX_REGEX = Regex("""^[A-Za-zÀ-ÖØ-öø-ÿ.'’\-]+(?:\s+[A-Za-zÀ-ÖØ-öø-ÿ.'’\-]+){0,3}\s+pr[ée]sente\s+(.+)$""", RegexOption.IGNORE_CASE)

/**
 * Folds macOS NFD decomposed French/Spanish accented letters to NFC precomposed characters
 * so regex character classes and online API lookups behave identically across OSes.
 */
internal fun normalizeFrenchNfd(raw: String): String {
    if (raw.none { it.code in 0x0300..0x036F }) return raw
    return raw
        .replace("e\u0301", "é").replace("E\u0301", "É")
        .replace("e\u0300", "è").replace("E\u0300", "È")
        .replace("e\u0302", "ê").replace("E\u0302", "Ê")
        .replace("e\u0308", "ë").replace("E\u0308", "Ë")
        .replace("a\u0300", "à").replace("A\u0300", "À")
        .replace("a\u0302", "â").replace("A\u0302", "Â")
        .replace("a\u0308", "ä").replace("A\u0308", "Ä")
        .replace("u\u0300", "ù").replace("U\u0300", "Ù")
        .replace("u\u0302", "û").replace("U\u0302", "Û")
        .replace("u\u0308", "ü").replace("U\u0308", "Ü")
        .replace("o\u0302", "ô").replace("O\u0302", "Ô")
        .replace("o\u0308", "ö").replace("O\u0308", "Ö")
        .replace("i\u0302", "î").replace("I\u0302", "Î")
        .replace("i\u0308", "ï").replace("I\u0308", "Ï")
        .replace("c\u0327", "ç").replace("C\u0327", "Ç")
        .replace("n\u0303", "ñ").replace("N\u0303", "Ñ")
}

/**
 * Aggressively strips torrent/pack/format/publisher/author-tag noise from a folder or series name
 * so online metadata lookups and title matching succeed cleanly (e.g., `"Quetzalcoatl (T01-T07)"`
 * -> `"Quetzalcoatl"`, `"(BDX) Blanche Neige Intégrale 3 Tomes (Triff-Celestini) FR"` -> `"Blanche Neige"`).
 */
internal fun cleanSeriesNameForLookup(raw: String): String {
    var s = normalizeFrenchNfd(raw.trim())
    if (s.isEmpty()) return ""
    // Keep only the first segment if a Unicode fraction slash duplicated path text was embedded.
    if ('⁄' in s) s = s.substringBefore('⁄').trim()
    s = s.replace(LOOKUP_EXT_REGEX, "")
        .replace('_', ' ')
        .trim()
    // Preserve trailing French/English article like "Amis de Spirou (Les)" -> "Les Amis de Spirou".
    LOOKUP_ARTICLE_SUFFIX_REGEX.matchEntire(s)?.let { m ->
        val base = m.groupValues[1].trim()
        val art = m.groupValues[2].trim()
        if (base.isNotEmpty()) {
            s = if (art.endsWith("'") || art.endsWith("’")) "$art$base" else "$art $base"
        }
    }
    // Preserve comma-inverted article like "Grand Mort ,Le - 01 à 06" -> "Le Grand Mort - 01 à 06".
    LOOKUP_COMMA_ARTICLE_REGEX.matchEntire(s)?.let { m ->
        val base = m.groupValues[1].trim()
        val art = m.groupValues[2].trim()
        val rest = m.groupValues[3].trim()
        if (base.isNotEmpty()) {
            val prefixed = if (art.endsWith("'") || art.endsWith("’")) "$art$base" else "$art $base"
            s = if (rest.isNotEmpty()) "$prefixed $rest" else prefixed
        }
    }
    // Strip "<Author> Présente <Series>" prefix like "Alan Moore Présente Swamp Thing" -> "Swamp Thing".
    LOOKUP_PRESENTE_PREFIX_REGEX.matchEntire(s)?.let { m ->
        val inner = m.groupValues[1].trim()
        if (inner.length >= 2) s = inner
    }
    // Collapse dot-separated names like "Aspen.[INTEGRALE].FR".
    if (s.count { it == '.' } >= 2 && ' ' !in s) {
        s = s.replace(LOOKUP_DOT_SEP_REGEX, " ")
    }
    // Remove leading noise tags like "(BDX) ", "BD- ", "1 - ".
    repeat(3) {
        val next = s.replace(LOOKUP_LEADING_NOISE_REGEX, "").trim()
        if (next == s) return@repeat
        s = next
    }
    // Collapse spaced-out uppercase titles like "B A T M A N & D R A C U L A".
    s = LOOKUP_SPACED_LETTERS_REGEX.replace(s) { m -> m.value.replace(" ", "") }
    // Drop bracketed segments that look like tags/ranges/years/publishers/authors.
    // Keep short subtitle-like parentheticals only if they don't match noise and aren't trailing author tags.
    s = LOOKUP_BRACKET_BLOCK_REGEX.replace(s) { m ->
        val inner = m.value.drop(1).dropLast(1).trim()
        val isAuthorLike = '-' in inner || ',' in inner || inner.split(' ').size in 1..3 && m.range.last >= s.length - 40
        if (inner.isEmpty() ||
            LOOKUP_NOISE_TOKEN_IN_BRACKETS.containsMatchIn(inner) ||
            (m.value.startsWith('(') && isAuthorLike && !inner.equals("US", ignoreCase = true)) ||
            m.value.startsWith('[') ||
            m.value.startsWith('{')
        ) {
            " "
        } else {
            m.value
        }
    }
    // Iteratively strip trailing noise segments separated by dash/space.
    repeat(4) {
        val trimmed = s.replace(LOOKUP_MULTI_SPACE_REGEX, " ").trim().trim('-', '–', '—', ':', ',', '·', '.', '/', '&')
        val next = trimmed.replace(LOOKUP_TRAILING_RANGE_REGEX, "").trim().trim('-', '–', '—', ':', ',', '·', '.', '/', '&')
        if (next == trimmed || next.length < 2) {
            s = trimmed
            return@repeat
        }
        s = next
    }
    val finalCleaned = s.replace(LOOKUP_MULTI_SPACE_REGEX, " ").trim().trim('-', '–', '—', ':', ',', '·', '.', '/', '&')
    return finalCleaned.ifBlank { cleanComicDisplayTitle(raw) }
}

private val ONE_SHOT_CONTAINER_KEYS = setOf("one shot", "oneshot", "one shots", "oneshots")

private val GENERIC_NON_SERIES_KEYS = setOf(
    "bonus", "hors serie", "hs", "artbook", "artbooks", "goodies", "compil",
    "compilation", "bd compilation adulte", "mags", "pub", "scantrad",
    "autres editions", "divers", "inclassables", "one shot", "oneshot", "one shots", "oneshots", "collection",
    "simple edition", "format a l italienne", "histoire courte",
    "cycle 1", "cycle 2", "cycle 3", "pack",
    "saison 1", "saison 2", "saison 3", "doc", "docs", "perfect edition",
    "best of", "sketchbook", "ech", "s", "inedits", "parodies", "pastiches",
    "serie rouge", "bd climax", "2099",
)

private fun ComicBookMetadata?.isMetadataCovered(): Boolean =
    !this?.summary.isNullOrBlank() ||
        (!this?.authorsLine.isNullOrBlank() && !this.publisher.isNullOrBlank())

fun comicMetadataCheckedKey(seriesName: String): String =
    normalizeComicSearchText(cleanSeriesNameForLookup(seriesName))

/**
 * Selects one representative item per series that lacks both a synopsis and complete
 * author+publisher metadata, and has not already been checked in [alreadyCheckedKeys],
 * prioritizing favorite and recently read series first.
 */
fun selectSeriesNeedingMetadata(
    items: List<ComicLibraryItem>,
    standaloneLabel: String,
    alreadyCheckedKeys: Set<String> = emptySet(),
): List<ComicMetadataEnrichTarget> {
    if (items.isEmpty()) return emptyList()
    val groups = groupComicsIntoSeries(items, standaloneLabel)
    data class RankedTarget(
        val isFavorite: Boolean,
        val lastReadAt: Long,
        val target: ComicMetadataEnrichTarget,
    )

    val coveredCleanedKeys = HashSet<String>()
    for (group in groups) {
        val groupKey = comicMetadataCheckedKey(group.seriesName)
        if (group.isStandaloneBucket || groupKey in ONE_SHOT_CONTAINER_KEYS) {
            for (item in group.items) {
                if (item.effectiveMetadata.isMetadataCovered()) {
                    val itemKey = comicMetadataCheckedKey(item.effectiveTitle)
                    if (itemKey.isNotEmpty()) coveredCleanedKeys += itemKey
                }
            }
        } else if (group.mergedMetadata.isMetadataCovered()) {
            if (groupKey.isNotEmpty()) coveredCleanedKeys += groupKey
        }
    }

    val targets = ArrayList<RankedTarget>()
    val seenTargetKeys = HashSet<String>()
    for (group in groups) {
        val checkedKey = comicMetadataCheckedKey(group.seriesName)
        if (group.isStandaloneBucket || checkedKey in ONE_SHOT_CONTAINER_KEYS) {
            for (item in group.items) {
                if (item.effectiveMetadata.isMetadataCovered()) continue
                val titleQuery = cleanSeriesNameForLookup(item.effectiveTitle)
                val itemKey = comicMetadataCheckedKey(titleQuery)
                if (itemKey.length < 2 || itemKey in GENERIC_NON_SERIES_KEYS) continue
                if (itemKey in coveredCleanedKeys) continue
                if (itemKey in alreadyCheckedKeys) continue
                if (!seenTargetKeys.add(itemKey)) continue
                targets += RankedTarget(
                    isFavorite = item.isFavorite,
                    lastReadAt = item.lastReadAt,
                    target = ComicMetadataEnrichTarget(
                        seriesName = titleQuery,
                        checkedKey = itemKey,
                        query = titleQuery,
                        leadItem = item,
                    ),
                )
            }
            continue
        }
        if (group.mergedMetadata.isMetadataCovered()) continue
        if (checkedKey.length < 2 || checkedKey in GENERIC_NON_SERIES_KEYS) continue
        if (checkedKey in coveredCleanedKeys) continue
        if (checkedKey in alreadyCheckedKeys) continue
        if (!seenTargetKeys.add(checkedKey)) continue
        val lead = group.items.firstOrNull() ?: continue
        val query = cleanSeriesNameForLookup(group.seriesName).ifBlank { buildComicLookupQuery(lead) }
        if (query.isBlank()) continue
        targets += RankedTarget(
            isFavorite = group.isFavorite,
            lastReadAt = group.lastReadAt,
            target = ComicMetadataEnrichTarget(
                seriesName = group.seriesName,
                checkedKey = checkedKey,
                query = query,
                leadItem = lead,
            ),
        )
    }

    targets.sortWith { a, b ->
        if (a.isFavorite != b.isFavorite) return@sortWith if (a.isFavorite) -1 else 1
        val byRead = b.lastReadAt.compareTo(a.lastReadAt)
        if (byRead != 0) return@sortWith byRead
        ComicEntryNaturalComparator.compare(a.target.seriesName, b.target.seriesName)
    }
    return targets.map { it.target }
}

private val WESTERN_MANGA_BLOCK_TOKENS = listOf(
    "marvel", "dc comics", "urban comics", "panini", "dupuis", "dargaud", "soleil",
    "delcourt", "lombard", "spirou", "batman", "spider-man", "avengers", "x-men",
    "justice league", "deadpool", "star wars", "conan",
)

/**
 * Picks the highest-scoring online candidate that genuinely matches [seriesName],
 * rejecting unrelated entries so batch enrichment never attaches bogus metadata.
 */
fun pickBestAutoMetadataCandidate(
    seriesName: String,
    candidates: List<ComicMetadataCandidate>,
    preferManga: Boolean = false,
): ComicMetadataCandidate? {
    if (candidates.isEmpty()) return null
    val normSeries = normalizeComicSearchText(cleanSeriesNameForLookup(seriesName))
    if (normSeries.isEmpty()) return null
    val queryTokens = normSeries.split(' ').filter { it.length >= 2 }
    if (queryTokens.isEmpty()) return null

    var bestScore = Int.MIN_VALUE
    var bestCandidate: ComicMetadataCandidate? = null

    for (candidate in candidates) {
        val hasUsefulData = !candidate.summary.isNullOrBlank() ||
            !candidate.authorsLine.isNullOrBlank() ||
            !candidate.publisher.isNullOrBlank()
        if (!hasUsefulData) continue

        val normCandSeries = candidate.series?.let { normalizeComicSearchText(it) }.orEmpty()
        val normCandTitle = normalizeComicSearchText(candidate.title)
        val matchScore = maxOf(
            titleMatchScore(normSeries, queryTokens, normCandSeries),
            titleMatchScore(normSeries, queryTokens, normCandTitle),
        )
        if (matchScore <= 0) continue

        val isMangaProvider = candidate.provider == ComicLookupProvider.MANGADEX ||
            candidate.provider == ComicLookupProvider.JIKAN
        if (!preferManga && isMangaProvider) {
            if (matchScore < 100) continue
            if (WESTERN_MANGA_BLOCK_TOKENS.any { it in normSeries }) continue
        }

        var score = matchScore
        if (!candidate.summary.isNullOrBlank()) score += 20
        if (!candidate.authorsLine.isNullOrBlank()) score += 12
        if (!candidate.publisher.isNullOrBlank()) score += 6
        if (candidate.year != null) score += 4
        if (!candidate.genre.isNullOrBlank()) score += 4
        if (!preferManga && isMangaProvider) score -= 15

        if (score > bestScore) {
            bestScore = score
            bestCandidate = candidate
        }
    }

    return bestCandidate
}

private fun titleMatchScore(
    normQuery: String,
    queryTokens: List<String>,
    normCandidate: String,
): Int {
    if (normCandidate.isEmpty()) return 0
    if (normCandidate == normQuery) return 100
    val candTokens = normCandidate.split(' ').filter { it.isNotEmpty() }
    if (candTokens.isEmpty()) return 0
    if (normCandidate.startsWith("$normQuery ")) return 70
    if (normQuery.startsWith("$normCandidate ") && candTokens.size >= queryTokens.size * 0.6f) return 70

    val candTokenSet = candTokens.toSet()
    var matched = 0
    var hasMeaningfulMatch = false
    for (token in queryTokens) {
        if (token in candTokenSet) {
            matched++
            if (token.length >= 3 || queryTokens.size == 1) {
                hasMeaningfulMatch = true
            }
        }
    }
    if (!hasMeaningfulMatch) return 0
    val ratio = matched.toFloat() / queryTokens.size.toFloat()
    return if (ratio >= 0.6f) 45 else 0
}

/**
 * Merges an online metadata candidate into [leadItem] without overwriting any existing
 * non-blank user override or embedded metadata field.
 */
fun mergeEnrichedMetadata(
    leadItem: ComicLibraryItem,
    candidate: ComicMetadataCandidate,
): ComicMetadataEditPayload {
    val existing = leadItem.effectiveMetadata
    val p = leadItem.progress
    return ComicMetadataEditPayload(
        title = p.titleOverride,
        series = p.seriesOverride,
        issueNumber = p.issueNumberOverride,
        isManga = p.readingDirectionOverride == ComicReadingDirection.RTL || leadItem.effectiveManga || candidate.isManga,
        isFavorite = leadItem.isFavorite,
        writer = p.writerOverride?.takeIf { it.isNotBlank() }
            ?: existing?.writer?.takeIf { it.isNotBlank() }
            ?: candidate.writer?.takeIf { it.isNotBlank() },
        penciller = p.pencillerOverride?.takeIf { it.isNotBlank() }
            ?: existing?.penciller?.takeIf { it.isNotBlank() }
            ?: candidate.penciller?.takeIf { it.isNotBlank() },
        publisher = p.publisherOverride?.takeIf { it.isNotBlank() }
            ?: existing?.publisher?.takeIf { it.isNotBlank() }
            ?: candidate.publisher?.takeIf { it.isNotBlank() },
        year = p.yearOverride ?: existing?.year ?: candidate.year,
        genre = p.genreOverride?.takeIf { it.isNotBlank() }
            ?: existing?.genre?.takeIf { it.isNotBlank() }
            ?: candidate.genre?.takeIf { it.isNotBlank() },
        summary = p.summaryOverride?.takeIf { it.isNotBlank() }
            ?: existing?.summary?.takeIf { it.isNotBlank() }
            ?: candidate.summary?.takeIf { it.isNotBlank() },
    )
}

/**
 * Runs a 3-worker online metadata enrichment pass over series missing synopsis/author+publisher
 * metadata, persisting checked keys incrementally and stopping early after consecutive offline errors.
 */
suspend fun runComicMetadataBatchEnrichment(
    items: List<ComicLibraryItem>,
    standaloneLabel: String,
    initialChecked: Set<String>,
    metadataLookup: ComicMetadataLookupService,
    comicStateRepository: ComicStateRepository,
    languageIso: String,
    onCheckedSnapshot: (Set<String>) -> Unit = {},
    onProgress: (ComicMetadataBatchProgress) -> Unit = {},
): ComicMetadataBatchProgress {
    val targets = selectSeriesNeedingMetadata(items, standaloneLabel, initialChecked)
    if (targets.isEmpty()) {
        return ComicMetadataBatchProgress(
            processed = 0,
            total = 0,
            enriched = 0,
            isRunning = false,
            isFinished = true,
        ).also(onProgress)
    }
    val total = targets.size
    onProgress(ComicMetadataBatchProgress(processed = 0, total = total, enriched = 0, isRunning = true, isFinished = false))

    val stateMutex = Mutex()
    val workingChecked = LinkedHashSet(initialChecked)
    var nextIndex = 0
    var processed = 0
    var enriched = 0
    var consecutiveOffline = 0
    var dirtyChecked = false

    return try {
        coroutineScope {
            val workerCount = minOf(3, total)
            repeat(workerCount) {
                launch {
                    while (true) {
                        val target = stateMutex.withLock {
                            if (nextIndex >= total || consecutiveOffline >= 3) null else targets[nextIndex++]
                        } ?: break
                        val lookupResult = try {
                            metadataLookup.searchWithStatus(
                                rawQuery = target.query,
                                seriesHint = target.seriesName,
                                issueHint = null,
                                languageIso = languageIso,
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            ComicMetadataLookupResult(emptyList(), hadAnyOnlineResponse = false)
                        }
                        val lookupSucceeded = lookupResult.hadAnyOnlineResponse
                        val candidates = lookupResult.candidates
                        val best = if (lookupSucceeded) {
                            pickBestAutoMetadataCandidate(
                                seriesName = target.seriesName,
                                candidates = candidates,
                                preferManga = target.leadItem.effectiveManga,
                            )
                        } else null
                        var updated = false
                        if (best != null) {
                            val payload = mergeEnrichedMetadata(target.leadItem, best)
                            comicStateRepository.updateMetadataOverrides(
                                storedName = target.leadItem.storedName,
                                titleOverride = payload.title,
                                seriesOverride = payload.series,
                                issueNumberOverride = payload.issueNumber,
                                readingDirectionOverride = if (payload.isManga) "RTL" else "LTR",
                                sealedContainerUuid = target.leadItem.sealedContainerUuid,
                                isFavorite = payload.isFavorite,
                                summaryOverride = payload.summary,
                                writerOverride = payload.writer,
                                pencillerOverride = payload.penciller,
                                publisherOverride = payload.publisher,
                                yearOverride = payload.year,
                                genreOverride = payload.genre,
                                updateExtendedMetadata = true,
                            )
                            updated = true
                        }
                        val (progressSnapshot, persistSnapshot) = stateMutex.withLock {
                            processed++
                            if (updated) enriched++
                            if (lookupSucceeded) {
                                consecutiveOffline = 0
                                if (target.checkedKey.isNotEmpty()) {
                                    workingChecked += target.checkedKey
                                    dirtyChecked = true
                                }
                            } else {
                                consecutiveOffline++
                            }
                            val prog = ComicMetadataBatchProgress(
                                processed = processed,
                                total = total,
                                enriched = enriched,
                                isRunning = true,
                                isFinished = false,
                            )
                            val checkedSnap = if (dirtyChecked && processed % 5 == 0) {
                                dirtyChecked = false
                                workingChecked.toSet()
                            } else null
                            prog to checkedSnap
                        }
                        onProgress(progressSnapshot)
                        if (persistSnapshot != null) {
                            onCheckedSnapshot(persistSnapshot)
                        }
                        delay(150L)
                    }
                }
            }
        }
        ComicMetadataBatchProgress(
            processed = processed,
            total = total,
            enriched = enriched,
            isRunning = false,
            isFinished = true,
        ).also(onProgress)
    } catch (cancelled: CancellationException) {
        val stopped = stateMutex.withLock {
            ComicMetadataBatchProgress(
                processed = processed,
                total = total,
                enriched = enriched,
                isRunning = false,
                isFinished = false,
            )
        }
        onProgress(stopped)
        throw cancelled
    } finally {
        withContext(NonCancellable) {
            val finalSnapshot = stateMutex.withLock {
                if (dirtyChecked) {
                    dirtyChecked = false
                    workingChecked.toSet()
                } else null
            }
            if (finalSnapshot != null) {
                onCheckedSnapshot(finalSnapshot)
            }
        }
    }
}
