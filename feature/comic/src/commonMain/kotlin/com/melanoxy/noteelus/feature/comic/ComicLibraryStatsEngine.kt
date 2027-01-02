package com.melanoxy.noteelus.feature.comic

import com.melanoxy.noteelus.core.database.entities.comic.ComicReadingActivityEntity
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.data.search.semantic.ComicSemanticCorpusSnapshot
import com.melanoxy.noteelus.data.search.semantic.ComicSimilarityCorpus
import com.melanoxy.noteelus.data.search.semantic.ComicTaxonomy
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt

data class ComicLibraryOverviewStats(
    val totalVolumes: Int = 0,
    val totalSeries: Int = 0,
    val readVolumes: Int = 0,
    val readingVolumes: Int = 0,
    val unreadVolumes: Int = 0,
    val favoriteVolumes: Int = 0,
    val favoriteSeries: Int = 0,
    val completionFraction: Float = 0f,
    val totalKnownPages: Int = 0,
    val estimatedPagesRead: Int = 0,
    val totalSizeBytes: Long = 0L,
    val mangaSeriesCount: Int = 0,
    val bdSeriesCount: Int = 0,
    val formatCounts: Map<ComicFormat, Int> = emptyMap(),
)

data class ComicActivityDayCell(
    val dateIso: String,
    val epochDay: Long,
    val dayOfWeekIso: Int, // 1 = Mon .. 7 = Sun
    val pagesRead: Int,
    val volumesFinished: Int,
    val intensityLevel: Int, // 0..4
)

data class ComicReadingActivitySummary(
    val days: List<ComicActivityDayCell> = emptyList(),
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val pagesLast7Days: Int = 0,
    val pagesLast30Days: Int = 0,
    val volumesLast30Days: Int = 0,
    val activeDaysLast30: Int = 0,
    val hasAnyRecordedActivity: Boolean = false,
)

data class ComicGenreStat(
    val genreId: String,
    val accentColorHex: Long,
    val primarySeriesCount: Int,
    val primaryShareFraction: Float,
    val allSeriesKeys: List<String>,
    val readSeriesCount: Int,
    val readingSeriesCount: Int,
    val unreadSeriesCount: Int,
    val previewSeries: List<ComicSeriesGroup>,
    val aiClassifiedCount: Int,
) {
    val totalMatchingSeriesCount: Int get() = allSeriesKeys.size
}

data class ComicVisualStyleStat(
    val styleId: String,
    val accentColorHex: Long,
    val seriesKeys: List<String>,
    val readCount: Int,
    val unreadCount: Int,
    val previewSeries: List<ComicSeriesGroup>,
)

data class ComicUniverseCluster(
    val id: String,
    val title: String,
    val dominantGenreId: String?,
    val seriesKeys: List<String>,
    val unreadCount: Int,
    val previewSeries: List<ComicSeriesGroup>,
)

data class ComicTasteSuggestion(
    val series: ComicSeriesGroup,
    val semanticKey: String,
    val score: Float,
    val nearestSeedTitle: String?,
)

data class ComicTasteRecommendations(
    val inYourStyle: List<ComicTasteSuggestion> = emptyList(),
    val changeOfPace: List<ComicTasteSuggestion> = emptyList(),
    val hasStoryVectors: Boolean = false,
    val hasTasteSeeds: Boolean = false,
)

data class ComicFacetStat(
    val id: String,
    val label: String,
    val seriesKeys: List<String>,
    val readSeriesCount: Int,
    val unreadSeriesCount: Int,
    val volumeCount: Int,
    val previewSeries: List<ComicSeriesGroup>,
)

data class ComicLibraryStatsReport(
    val overview: ComicLibraryOverviewStats = ComicLibraryOverviewStats(),
    val activity: ComicReadingActivitySummary = ComicReadingActivitySummary(),
    val genres: List<ComicGenreStat> = emptyList(),
    val visualStyles: List<ComicVisualStyleStat> = emptyList(),
    val universes: List<ComicUniverseCluster> = emptyList(),
    val taste: ComicTasteRecommendations = ComicTasteRecommendations(),
    val topAuthors: List<ComicFacetStat> = emptyList(),
    val topPublishers: List<ComicFacetStat> = emptyList(),
    val decades: List<ComicFacetStat> = emptyList(),
    val formats: List<ComicFacetStat> = emptyList(),
    val seriesBySemanticKey: Map<String, ComicSeriesGroup> = emptyMap(),
    val primaryGenreBySeriesKey: Map<String, String> = emptyMap(),
    val indexedTextCount: Int = 0,
    val indexedVisualCount: Int = 0,
    val totalSeriesUnits: Int = 0,
    val hasGenreAnchors: Boolean = false,
    val hasVisualAnchors: Boolean = false,
    val aiClassifiedGenreSeriesCount: Int = 0,
) {
    val hasStoryVectors: Boolean get() = indexedTextCount > 0
    val hasVisualVectors: Boolean get() = indexedVisualCount > 0
}

/**
 * Pure commonMain engine computing Comic Library statistics, 16-week reading activity heatmaps,
 * hybrid metadata+embedding multi-label genres, visual art styles, auto-discovered universes,
 * and taste-based recommendations ("Dans ton style" / "Changer d'air").
 */
object ComicLibraryStatsEngine {

    private const val HEATMAP_WEEKS = 16
    private const val MIN_GENRE_RAW_COSINE = 0.44f
    private const val MIN_GENRE_SECONDARY_RAW_COSINE = 0.46f
    private const val GENRE_SECONDARY_GAP = 0.045f
    private const val GENRE_SECONDARY_MIN_DEBIASED = 0.025f
    private const val METADATA_GENRE_BOOST = 0.50f

    private const val MIN_VISUAL_RAW_COSINE = 0.40f
    private const val VISUAL_SECONDARY_GAP = 0.03f
    private const val VISUAL_SECONDARY_MIN_DEBIASED = 0.02f

    private const val CLUSTER_MIN_SERIES = 4
    private const val CLUSTER_K = 4
    private const val CLUSTER_MIN_CENTERED_COS = 0.30f
    private const val CLUSTER_MIN_RAW_COS = 0.42f
    private const val MAX_UNIVERSES = 8

    private const val TASTE_STORY_WEIGHT = 0.65f
    private const val TASTE_VISUAL_WEIGHT = 0.35f
    private const val TASTE_MAX_SUGGESTIONS = 12

    private val AUTHOR_SEP_REGEX = Regex("""[,;/|&·]+""")
    private val STOPWORDS = setOf(
        "dans", "pour", "avec", "sans", "plus", "moins", "comme", "mais", "entre", "vers",
        "leur", "leurs", "elle", "elles", "nous", "vous", "tout", "tous", "toute", "toutes",
        "cette", "sont", "etre", "avoir", "faire", "fait", "aussi", "apres", "avant", "sous",
        "chez", "dont", "tome", "volume", "chapitre", "serie", "edition", "editions", "album",
        "livre", "bande", "dessinee", "integrale", "histoire", "monde", "autre", "autres",
        "when", "with", "from", "that", "this", "into", "over", "after", "their", "about",
        "story", "book", "series", "volume", "issue", "comic", "comics", "world", "life",
    )

    private data class CanonicalUnit(
        val semanticKey: String,
        val group: ComicSeriesGroup,
        val isRead: Boolean,
        val isReading: Boolean,
        val isUnread: Boolean,
        val isFavorite: Boolean,
    )

    fun compute(
        items: List<ComicLibraryItem>,
        allSeriesGroups: List<ComicSeriesGroup>,
        readingActivity: List<ComicReadingActivityEntity>,
        snapshot: ComicSemanticCorpusSnapshot,
        todayIso: String,
    ): ComicLibraryStatsReport {
        val units = expandCanonicalUnits(allSeriesGroups)
        val seriesByKey = LinkedHashMap<String, ComicSeriesGroup>(units.size)
        for (u in units) {
            seriesByKey[u.semanticKey] = u.group
        }

        val overview = computeOverview(items, units)
        val activity = computeActivitySummary(readingActivity, todayIso)

        val storyCorpus = snapshot.storyCorpus
        val visualCorpus = snapshot.visualCorpus

        val (genres, primaryGenreByKey, aiClassifiedCount) = computeHybridGenres(
            units = units,
            storyCorpus = storyCorpus,
            genreAnchors = snapshot.genreAnchors,
        )
        val visualStyles = computeVisualStyles(
            units = units,
            visualCorpus = visualCorpus,
            visualAnchors = snapshot.visualAnchors,
        )
        val universes = computeUniverses(
            units = units,
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
            primaryGenreByKey = primaryGenreByKey,
        )
        val taste = computeTasteRecommendations(
            units = units,
            storyCorpus = storyCorpus,
            visualCorpus = visualCorpus,
        )

        val topAuthors = computeAuthorFacets(units)
        val topPublishers = computePublisherFacets(units)
        val decades = computeDecadeFacets(units)
        val formats = computeFormatFacets(units)

        return ComicLibraryStatsReport(
            overview = overview,
            activity = activity,
            genres = genres,
            visualStyles = visualStyles,
            universes = universes,
            taste = taste,
            topAuthors = topAuthors,
            topPublishers = topPublishers,
            decades = decades,
            formats = formats,
            seriesBySemanticKey = seriesByKey,
            primaryGenreBySeriesKey = primaryGenreByKey,
            indexedTextCount = storyCorpus?.keys?.size ?: 0,
            indexedVisualCount = visualCorpus?.keys?.size ?: 0,
            totalSeriesUnits = units.size,
            hasGenreAnchors = snapshot.hasGenreAnchors,
            hasVisualAnchors = snapshot.hasVisualAnchors,
            aiClassifiedGenreSeriesCount = aiClassifiedCount,
        )
    }

    private fun expandCanonicalUnits(allSeriesGroups: List<ComicSeriesGroup>): List<CanonicalUnit> {
        val out = ArrayList<CanonicalUnit>(allSeriesGroups.size)
        for (group in allSeriesGroups) {
            if (group.isStandaloneBucket) {
                for (item in group.items) {
                    val cleanTitle = cleanComicDisplayTitle(item.effectiveTitle)
                    val unitGroup = ComicSeriesGroup(
                        seriesName = cleanTitle,
                        isStandaloneBucket = false,
                        items = listOf(item),
                    )
                    out += makeUnit("album|${item.uniqueKey}", unitGroup)
                }
            } else {
                out += makeUnit(group.uniqueKey, group)
            }
        }
        return out
    }

    private fun makeUnit(semanticKey: String, group: ComicSeriesGroup): CanonicalUnit {
        val total = group.items.size
        val readCount = group.readCount
        val readingCount = group.readingCount
        val isRead = total > 0 && readCount == total
        val isReading = !isRead && (readingCount > 0 || (readCount in 1 until total))
        val isUnread = !isRead && !isReading
        return CanonicalUnit(
            semanticKey = semanticKey,
            group = group,
            isRead = isRead,
            isReading = isReading,
            isUnread = isUnread,
            isFavorite = group.isFavorite,
        )
    }

    private fun computeOverview(
        items: List<ComicLibraryItem>,
        units: List<CanonicalUnit>,
    ): ComicLibraryOverviewStats {
        var readVolumes = 0
        var readingVolumes = 0
        var unreadVolumes = 0
        var favoriteVolumes = 0
        var totalKnownPages = 0
        var estimatedPagesRead = 0L
        var totalSizeBytes = 0L
        val formatCounts = LinkedHashMap<ComicFormat, Int>()

        for (item in items) {
            when (item.readStatus) {
                ComicReadStatus.READ -> readVolumes++
                ComicReadStatus.READING -> readingVolumes++
                ComicReadStatus.UNREAD -> unreadVolumes++
            }
            if (item.isFavorite) favoriteVolumes++
            val pages = item.progress.pageCount.coerceAtLeast(0)
            totalKnownPages += pages
            estimatedPagesRead += when (item.readStatus) {
                ComicReadStatus.READ -> pages.toLong()
                ComicReadStatus.READING -> {
                    if (pages > 0) (item.progress.currentPage + 1).coerceIn(1, pages).toLong()
                    else item.progress.currentPage.coerceAtLeast(0).toLong()
                }
                ComicReadStatus.UNREAD -> 0L
            }
            totalSizeBytes += item.sizeBytes?.coerceAtLeast(0L) ?: 0L
            formatCounts[item.format] = (formatCounts[item.format] ?: 0) + 1
        }

        val mangaSeries = units.count { it.group.effectiveManga }
        val completion = if (items.isEmpty()) 0f else (readVolumes.toFloat() / items.size.toFloat()).coerceIn(0f, 1f)
        return ComicLibraryOverviewStats(
            totalVolumes = items.size,
            totalSeries = units.size,
            readVolumes = readVolumes,
            readingVolumes = readingVolumes,
            unreadVolumes = unreadVolumes,
            favoriteVolumes = favoriteVolumes,
            favoriteSeries = units.count { it.isFavorite },
            completionFraction = completion,
            totalKnownPages = totalKnownPages,
            estimatedPagesRead = estimatedPagesRead.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            totalSizeBytes = totalSizeBytes,
            mangaSeriesCount = mangaSeries,
            bdSeriesCount = (units.size - mangaSeries).coerceAtLeast(0),
            formatCounts = formatCounts,
        )
    }

    internal fun computeActivitySummary(
        activityRows: List<ComicReadingActivityEntity>,
        todayIso: String,
    ): ComicReadingActivitySummary {
        val todayDay = parseIsoDateToEpochDay(todayIso) ?: 0L
        val pagesByDay = HashMap<Long, Int>()
        val volsByDay = HashMap<Long, Int>()
        var hasAny = false

        for (row in activityRows) {
            val d = parseIsoDateToEpochDay(row.dateIso) ?: continue
            val p = row.pagesRead.coerceAtLeast(0)
            val v = row.volumesFinished.coerceAtLeast(0)
            if (p == 0 && v == 0) continue
            hasAny = true
            pagesByDay[d] = (pagesByDay[d] ?: 0) + p
            volsByDay[d] = (volsByDay[d] ?: 0) + v
        }

        // Align end of grid to the Sunday of today's week, spanning HEATMAP_WEEKS (16) full weeks.
        val todayDow = dayOfWeekIso(todayDay) // 1=Mon..7=Sun
        val gridEndDay = todayDay + (7 - todayDow)
        val totalCells = HEATMAP_WEEKS * 7
        val gridStartDay = gridEndDay - totalCells + 1

        var maxScore = 0
        for (day in gridStartDay..todayDay) {
            val score = (pagesByDay[day] ?: 0) + (volsByDay[day] ?: 0) * 20
            if (score > maxScore) maxScore = score
        }

        val cells = ArrayList<ComicActivityDayCell>(totalCells)
        for (day in gridStartDay..gridEndDay) {
            val p = pagesByDay[day] ?: 0
            val v = volsByDay[day] ?: 0
            val score = p + v * 20
            val level = when {
                score <= 0 || maxScore <= 0 -> 0
                score <= maxOf(1, (maxScore * 0.25f).toInt()) -> 1
                score <= maxOf(2, (maxScore * 0.50f).toInt()) -> 2
                score <= maxOf(3, (maxScore * 0.75f).toInt()) -> 3
                else -> 4
            }
            cells += ComicActivityDayCell(
                dateIso = epochDayToIsoDate(day),
                epochDay = day,
                dayOfWeekIso = dayOfWeekIso(day),
                pagesRead = p,
                volumesFinished = v,
                intensityLevel = level,
            )
        }

        // Streaks over all recorded active days
        val activeDays = (pagesByDay.keys + volsByDay.keys).sorted()
        var longestStreak = 0
        var run = 0
        var prevDay: Long? = null
        for (d in activeDays) {
            if (prevDay != null && d == prevDay + 1L) {
                run++
            } else {
                run = 1
            }
            if (run > longestStreak) longestStreak = run
            prevDay = d
        }

        var currentStreak = 0
        var cursor = when {
            todayDay in pagesByDay || todayDay in volsByDay -> todayDay
            (todayDay - 1L) in pagesByDay || (todayDay - 1L) in volsByDay -> todayDay - 1L
            else -> Long.MIN_VALUE
        }
        if (cursor != Long.MIN_VALUE) {
            while (cursor in pagesByDay || cursor in volsByDay) {
                currentStreak++
                cursor--
            }
        }

        var pages7 = 0
        var pages30 = 0
        var vols30 = 0
        var active30 = 0
        for (offset in 0 until 30) {
            val d = todayDay - offset
            val p = pagesByDay[d] ?: 0
            val v = volsByDay[d] ?: 0
            if (offset < 7) pages7 += p
            pages30 += p
            vols30 += v
            if (p > 0 || v > 0) active30++
        }

        return ComicReadingActivitySummary(
            days = cells,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            pagesLast7Days = pages7,
            pagesLast30Days = pages30,
            volumesLast30Days = vols30,
            activeDaysLast30 = active30,
            hasAnyRecordedActivity = hasAny,
        )
    }

    private fun computeHybridGenres(
        units: List<CanonicalUnit>,
        storyCorpus: ComicSimilarityCorpus?,
        genreAnchors: Map<String, FloatArray>,
    ): Triple<List<ComicGenreStat>, Map<String, String>, Int> {
        val activeAnchors = ComicTaxonomy.GENRES.mapNotNull { bucket ->
            genreAnchors[bucket.id]?.let { vec -> bucket.id to vec }
        }
        val canUseSemantics = storyCorpus != null && storyCorpus.keys.isNotEmpty() && activeAnchors.isNotEmpty()

        // Compute per-anchor mean across indexed series to eliminate prompt bias
        val anchorMeans = HashMap<String, Float>(activeAnchors.size)
        val rawScoresByKey = HashMap<String, Map<String, Float>>()
        if (canUseSemantics && storyCorpus != null) {
            val sums = DoubleArray(activeAnchors.size)
            val useDebias = storyCorpus.keys.size >= 4
            for (u in units) {
                val idx = storyCorpus.keyToIndex[u.semanticKey] ?: continue
                val vec = storyCorpus.rawVectors[idx]
                val row = HashMap<String, Float>(activeAnchors.size * 2)
                for (a in activeAnchors.indices) {
                    val (gId, anchorVec) = activeAnchors[a]
                    if (anchorVec.size != vec.size) continue
                    val cos = dot(vec, anchorVec)
                    row[gId] = cos
                    sums[a] += cos.toDouble()
                }
                rawScoresByKey[u.semanticKey] = row
            }
            val denom = rawScoresByKey.size.coerceAtLeast(1).toDouble()
            for (a in activeAnchors.indices) {
                anchorMeans[activeAnchors[a].first] = if (useDebias) (sums[a] / denom).toFloat() else 0f
            }
        }

        val unitByKey = units.associateBy { it.semanticKey }
        val primaryCount = HashMap<String, Int>()
        val aiCountByGenre = HashMap<String, Int>()
        val memberScoresByGenre = HashMap<String, MutableList<Pair<String, Float>>>()
        val primaryGenreByKey = HashMap<String, String>()
        var totalClassified = 0
        var totalAiClassified = 0

        for (u in units) {
            val metaMatches = matchMetadataGenreIds(u.group)
            val rawRow = rawScoresByKey[u.semanticKey]
            val semanticCandidates = ArrayList<Triple<String, Float, Float>>() // (genreId, debiased, raw)
            if (rawRow != null) {
                for ((gId, rawCos) in rawRow) {
                    if (rawCos < MIN_GENRE_RAW_COSINE) continue
                    val debiased = rawCos - (anchorMeans[gId] ?: 0f)
                    semanticCandidates += Triple(gId, debiased, rawCos)
                }
            }

            // Build combined score for each candidate genre
            val combined = HashMap<String, Float>()
            val allCandidateIds = metaMatches + semanticCandidates.map { it.first }
            for (gId in allCandidateIds) {
                val rawCos = rawRow?.get(gId) ?: 0f
                val debiased = rawCos - (anchorMeans[gId] ?: 0f)
                val metaBonus = if (gId in metaMatches) METADATA_GENRE_BOOST else 0f
                val score = metaBonus + (if (rawRow != null) debiased else 0f)
                combined[gId] = score
            }

            if (combined.isEmpty()) continue
            val ranked = combined.entries.sortedWith(
                compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key },
            )
            val primaryEntry = ranked.first()
            val primaryId = primaryEntry.key
            val isAiOnly = metaMatches.isEmpty()

            primaryGenreByKey[u.semanticKey] = primaryId
            primaryCount[primaryId] = (primaryCount[primaryId] ?: 0) + 1
            totalClassified++
            if (isAiOnly) {
                totalAiClassified++
                aiCountByGenre[primaryId] = (aiCountByGenre[primaryId] ?: 0) + 1
            }

            val chosen = LinkedHashMap<String, Float>(3)
            chosen[primaryId] = primaryEntry.value
            val primaryDebiased = (rawRow?.get(primaryId) ?: 0f) - (anchorMeans[primaryId] ?: 0f)

            for (entry in ranked.drop(1)) {
                if (chosen.size >= 3) break
                val gId = entry.key
                if (gId in metaMatches) {
                    chosen[gId] = entry.value
                } else {
                    val rawCos = rawRow?.get(gId) ?: 0f
                    val debiased = rawCos - (anchorMeans[gId] ?: 0f)
                    if (rawCos >= MIN_GENRE_SECONDARY_RAW_COSINE &&
                        debiased >= GENRE_SECONDARY_MIN_DEBIASED &&
                        primaryDebiased - debiased <= GENRE_SECONDARY_GAP
                    ) {
                        chosen[gId] = entry.value
                    }
                }
            }

            for ((gId, sc) in chosen) {
                memberScoresByGenre.getOrPut(gId) { ArrayList() } += u.semanticKey to sc
            }
        }

        val stats = ComicTaxonomy.GENRES.mapNotNull { bucket ->
            val members = memberScoresByGenre[bucket.id] ?: return@mapNotNull null
            if (members.isEmpty()) return@mapNotNull null
            val sortedKeys = members.sortedByDescending { it.second }.map { it.first }
            val memberUnits = sortedKeys.mapNotNull { unitByKey[it] }
            val pCount = primaryCount[bucket.id] ?: 0
            ComicGenreStat(
                genreId = bucket.id,
                accentColorHex = bucket.accentColorHex,
                primarySeriesCount = pCount,
                primaryShareFraction = if (totalClassified > 0) pCount.toFloat() / totalClassified.toFloat() else 0f,
                allSeriesKeys = sortedKeys,
                readSeriesCount = memberUnits.count { it.isRead },
                readingSeriesCount = memberUnits.count { it.isReading },
                unreadSeriesCount = memberUnits.count { it.isUnread },
                previewSeries = memberUnits.take(3).map { it.group },
                aiClassifiedCount = aiCountByGenre[bucket.id] ?: 0,
            )
        }.sortedWith(
            compareByDescending<ComicGenreStat> { it.primarySeriesCount }
                .thenByDescending { it.totalMatchingSeriesCount }
                .thenBy { it.genreId },
        )

        return Triple(stats, primaryGenreByKey, totalAiClassified)
    }

    private fun matchMetadataGenreIds(group: ComicSeriesGroup): Set<String> {
        val rawGenre = group.mergedMetadata?.genre?.takeIf { it.isNotBlank() } ?: return emptySet()
        val tokens = splitComicMetaTags(rawGenre).map { normalizeComicSearchText(it) }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptySet()
        val matched = LinkedHashSet<String>()
        for (bucket in ComicTaxonomy.GENRES) {
            val aliases = bucket.metadataAliases
            if (tokens.any { tok -> tok in aliases || aliases.any { al -> al.length >= 5 && tok.contains(al) } }) {
                matched += bucket.id
            }
        }
        return matched
    }

    private fun computeVisualStyles(
        units: List<CanonicalUnit>,
        visualCorpus: ComicSimilarityCorpus?,
        visualAnchors: Map<String, FloatArray>,
    ): List<ComicVisualStyleStat> {
        if (visualCorpus == null || visualCorpus.keys.isEmpty() || visualAnchors.isEmpty()) return emptyList()
        val activeAnchors = ComicTaxonomy.VISUAL_STYLES.mapNotNull { bucket ->
            visualAnchors[bucket.id]?.let { vec -> bucket.id to vec }
        }
        if (activeAnchors.isEmpty()) return emptyList()

        val unitByKey = units.associateBy { it.semanticKey }
        val rawScoresByKey = HashMap<String, Map<String, Float>>()
        val sums = DoubleArray(activeAnchors.size)
        val useDebias = visualCorpus.keys.size >= 4

        for (u in units) {
            val idx = visualCorpus.keyToIndex[u.semanticKey] ?: continue
            val vec = visualCorpus.rawVectors[idx]
            val row = HashMap<String, Float>(activeAnchors.size * 2)
            for (a in activeAnchors.indices) {
                val (sId, anchorVec) = activeAnchors[a]
                if (anchorVec.size != vec.size) continue
                val cos = dot(vec, anchorVec)
                row[sId] = cos
                sums[a] += cos.toDouble()
            }
            rawScoresByKey[u.semanticKey] = row
        }
        if (rawScoresByKey.isEmpty()) return emptyList()

        val denom = rawScoresByKey.size.toDouble()
        val means = HashMap<String, Float>(activeAnchors.size)
        for (a in activeAnchors.indices) {
            means[activeAnchors[a].first] = if (useDebias) (sums[a] / denom).toFloat() else 0f
        }

        val membersByStyle = HashMap<String, MutableList<Pair<String, Float>>>()
        for ((key, row) in rawScoresByKey) {
            val scored = row.entries.mapNotNull { (sId, rawCos) ->
                if (rawCos < MIN_VISUAL_RAW_COSINE) return@mapNotNull null
                sId to (rawCos - (means[sId] ?: 0f))
            }.sortedByDescending { it.second }
            if (scored.isEmpty()) continue
            val primary = scored.first()
            membersByStyle.getOrPut(primary.first) { ArrayList() } += key to primary.second
            val second = scored.getOrNull(1)
            if (second != null &&
                second.second >= VISUAL_SECONDARY_MIN_DEBIASED &&
                primary.second - second.second <= VISUAL_SECONDARY_GAP
            ) {
                membersByStyle.getOrPut(second.first) { ArrayList() } += key to second.second
            }
        }

        return ComicTaxonomy.VISUAL_STYLES.mapNotNull { bucket ->
            val members = membersByStyle[bucket.id] ?: return@mapNotNull null
            if (members.isEmpty()) return@mapNotNull null
            val sortedKeys = members.sortedByDescending { it.second }.map { it.first }
            val memberUnits = sortedKeys.mapNotNull { unitByKey[it] }
            ComicVisualStyleStat(
                styleId = bucket.id,
                accentColorHex = bucket.accentColorHex,
                seriesKeys = sortedKeys,
                readCount = memberUnits.count { it.isRead },
                unreadCount = memberUnits.count { it.isUnread },
                previewSeries = memberUnits.take(3).map { it.group },
            )
        }.sortedWith(compareByDescending<ComicVisualStyleStat> { it.seriesKeys.size }.thenBy { it.styleId })
    }

    private fun computeUniverses(
        units: List<CanonicalUnit>,
        storyCorpus: ComicSimilarityCorpus?,
        visualCorpus: ComicSimilarityCorpus?,
        primaryGenreByKey: Map<String, String>,
    ): List<ComicUniverseCluster> {
        if (storyCorpus == null || storyCorpus.keys.size < CLUSTER_MIN_SERIES) return emptyList()
        val unitByKey = units.associateBy { it.semanticKey }
        val activeKeys = storyCorpus.keys.filter { it in unitByKey }
        if (activeKeys.size < CLUSTER_MIN_SERIES) return emptyList()

        val blended = Array<FloatArray>(activeKeys.size) { i ->
            blendedNormalizedVector(activeKeys[i], storyCorpus, visualCorpus, useCentered = true)
        }
        val rawStory = Array<FloatArray>(activeKeys.size) { i ->
            storyCorpus.rawVectors[storyCorpus.keyToIndex.getValue(activeKeys[i])]
        }

        // Symmetric k-NN graph
        val adj = Array(activeKeys.size) { LinkedHashSet<Int>() }
        for (i in activeKeys.indices) {
            val neighbors = ArrayList<Pair<Int, Float>>()
            for (j in activeKeys.indices) {
                if (i == j) continue
                val rawCos = dot(rawStory[i], rawStory[j])
                if (rawCos < CLUSTER_MIN_RAW_COS) continue
                val cCos = dot(blended[i], blended[j])
                if (cCos < CLUSTER_MIN_CENTERED_COS) continue
                neighbors += j to cCos
            }
            neighbors.sortByDescending { it.second }
            for ((j, _) in neighbors.take(CLUSTER_K)) {
                adj[i] += j
                adj[j] += i
            }
        }

        val visited = BooleanArray(activeKeys.size)
        val rawComponents = ArrayList<List<Int>>()
        for (start in activeKeys.indices) {
            if (visited[start]) continue
            val comp = ArrayList<Int>()
            val queue = ArrayDeque<Int>()
            visited[start] = true
            queue.addLast(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                comp += cur
                for (nxt in adj[cur]) {
                    if (!visited[nxt]) {
                        visited[nxt] = true
                        queue.addLast(nxt)
                    }
                }
            }
            if (comp.size >= 2) rawComponents += comp
        }

        val maxCompSize = maxOf(8, (activeKeys.size * 0.35f).toInt())
        val boundedComponents = ArrayList<List<Int>>()
        val pending = ArrayDeque(rawComponents)
        while (pending.isNotEmpty()) {
            val comp = pending.removeFirst()
            if (comp.size <= maxCompSize) {
                boundedComponents += comp
            } else {
                val (a, b) = splitComponentTwoMeans(comp, blended)
                if (a.size >= 2 && b.size >= 2) {
                    pending.addLast(a)
                    pending.addLast(b)
                } else {
                    boundedComponents += comp
                }
            }
        }

        if (boundedComponents.isEmpty()) return emptyList()

        // Global DF for distinctive TF-IDF word labeling
        val docTokens = HashMap<String, List<String>>(activeKeys.size)
        val docFreq = HashMap<String, Int>()
        for (key in activeKeys) {
            val g = unitByKey[key]!!.group
            val text = buildString {
                append(cleanComicDisplayTitle(g.seriesName)).append(' ')
                g.mergedMetadata?.writer?.let { append(it).append(' ') }
                g.mergedMetadata?.penciller?.let { append(it).append(' ') }
                g.mergedMetadata?.publisher?.let { append(it).append(' ') }
                g.mergedMetadata?.summary?.take(240)?.let { append(it).append(' ') }
            }
            val toks = extractWordTokens(text)
                .map { normalizeComicSearchText(it).trim() }
                .filter { it.length >= 4 && it !in STOPWORDS && !it.all(Char::isDigit) }
            docTokens[key] = toks
            for (t in toks.toSet()) {
                docFreq[t] = (docFreq[t] ?: 0) + 1
            }
        }

        val sortedClusters = boundedComponents.sortedByDescending { it.size }.take(MAX_UNIVERSES)
        val totalDocs = activeKeys.size.toFloat()

        return sortedClusters.mapIndexed { idx, comp ->
            val keys = comp.map { activeKeys[it] }
            val memberUnits = keys.mapNotNull { unitByKey[it] }
            val genreCounts = memberUnits.mapNotNull { primaryGenreByKey[it.semanticKey] }
                .groupingBy { it }.eachCount()
            val topGenre = genreCounts.maxByOrNull { it.value }
            val dominantGenreId = if (topGenre != null && topGenre.value * 2 >= memberUnits.size) {
                topGenre.key
            } else {
                null
            }

            // Pick shared author/word label
            val authorCounts = HashMap<String, Int>()
            for (u in memberUnits) {
                val seen = HashSet<String>()
                for (raw in listOfNotNull(u.group.mergedMetadata?.writer, u.group.mergedMetadata?.penciller)) {
                    for (part in raw.split(AUTHOR_SEP_REGEX)) {
                        val trimmed = part.trim()
                        if (trimmed.length >= 3 && seen.add(normalizeComicSearchText(trimmed))) {
                            authorCounts[trimmed] = (authorCounts[trimmed] ?: 0) + 1
                        }
                    }
                }
            }
            val sharedAuthor = authorCounts.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key

            val tf = HashMap<String, Float>()
            for (k in keys) {
                for (t in docTokens[k].orEmpty()) {
                    val idf = ln((totalDocs + 1f) / ((docFreq[t] ?: 1) + 1f)) + 1f
                    tf[t] = (tf[t] ?: 0f) + idf
                }
            }
            val topWords = tf.entries
                .sortedWith(compareByDescending<Map.Entry<String, Float>> { it.value }.thenBy { it.key })
                .take(2)
                .map { it.key.replaceFirstChar { ch -> ch.uppercaseChar() } }

            val title = when {
                sharedAuthor != null && topWords.isNotEmpty() -> "$sharedAuthor · ${topWords.first()}"
                sharedAuthor != null -> sharedAuthor
                topWords.isNotEmpty() -> topWords.joinToString(" · ")
                else -> memberUnits.firstOrNull()?.group?.seriesName?.let(::cleanComicDisplayTitle).orEmpty()
            }

            ComicUniverseCluster(
                id = "universe-$idx",
                title = title,
                dominantGenreId = dominantGenreId,
                seriesKeys = keys,
                unreadCount = memberUnits.count { it.isUnread },
                previewSeries = memberUnits.take(3).map { it.group },
            )
        }
    }

    private fun splitComponentTwoMeans(
        comp: List<Int>,
        vectors: Array<FloatArray>,
    ): Pair<List<Int>, List<Int>> {
        // Pick two farthest points deterministically as initial centroids
        var seedA = comp.first()
        var seedB = comp.last()
        var minSim = Float.POSITIVE_INFINITY
        for (i in comp.indices) {
            val vi = vectors[comp[i]]
            for (j in i + 1 until comp.size) {
                val sim = dot(vi, vectors[comp[j]])
                if (sim < minSim) {
                    minSim = sim
                    seedA = comp[i]
                    seedB = comp[j]
                }
            }
        }
        var cA = vectors[seedA].copyOf()
        var cB = vectors[seedB].copyOf()
        var gA = ArrayList<Int>()
        var gB = ArrayList<Int>()
        repeat(8) {
            gA = ArrayList()
            gB = ArrayList()
            for (idx in comp) {
                val v = vectors[idx]
                if (dot(v, cA) >= dot(v, cB)) gA += idx else gB += idx
            }
            if (gA.isEmpty() || gB.isEmpty()) return@repeat
            cA = meanNormalized(gA.map { vectors[it] })
            cB = meanNormalized(gB.map { vectors[it] })
        }
        return gA to gB
    }

    private fun computeTasteRecommendations(
        units: List<CanonicalUnit>,
        storyCorpus: ComicSimilarityCorpus?,
        visualCorpus: ComicSimilarityCorpus?,
    ): ComicTasteRecommendations {
        if (storyCorpus == null || storyCorpus.keys.isEmpty()) {
            return ComicTasteRecommendations(hasStoryVectors = false, hasTasteSeeds = false)
        }

        // Gather weighted seeds from favorites & recently read series
        val recentReadKeys = units.asSequence()
            .filter { (it.isRead || it.isReading) && it.group.lastReadAt > 0L }
            .sortedByDescending { it.group.lastReadAt }
            .take(10)
            .map { it.semanticKey }
            .toSet()

        val seeds = ArrayList<Triple<CanonicalUnit, Float, FloatArray>>() // (unit, weight, blendedVec)
        for (u in units) {
            if (u.semanticKey !in storyCorpus.keyToIndex) continue
            val weight = when {
                u.isFavorite -> 2.0f
                u.semanticKey in recentReadKeys -> 1.5f
                u.isRead -> 1.0f
                else -> 0f
            }
            if (weight <= 0f) continue
            val vec = blendedNormalizedVector(u.semanticKey, storyCorpus, visualCorpus, useCentered = true)
            seeds += Triple(u, weight, vec)
        }

        if (seeds.isEmpty()) {
            return ComicTasteRecommendations(hasStoryVectors = true, hasTasteSeeds = false)
        }

        val dims = seeds.first().third.size
        val centroid = FloatArray(dims)
        for ((_, weight, vec) in seeds) {
            if (vec.size != dims) continue
            for (d in 0 until dims) centroid[d] += vec[d] * weight
        }
        normalizeInPlace(centroid)

        val candidates = ArrayList<ComicTasteSuggestion>()
        for (u in units) {
            if (!u.isUnread) continue
            if (u.semanticKey !in storyCorpus.keyToIndex) continue
            val vec = blendedNormalizedVector(u.semanticKey, storyCorpus, visualCorpus, useCentered = true)
            if (vec.size != dims) continue
            val score = dot(centroid, vec)
            var bestSeedTitle: String? = null
            var bestSeedSim = Float.NEGATIVE_INFINITY
            for ((seedUnit, _, seedVec) in seeds) {
                val sim = dot(vec, seedVec)
                if (sim > bestSeedSim) {
                    bestSeedSim = sim
                    bestSeedTitle = cleanComicDisplayTitle(seedUnit.group.seriesName)
                }
            }
            candidates += ComicTasteSuggestion(
                series = u.group,
                semanticKey = u.semanticKey,
                score = score,
                nearestSeedTitle = bestSeedTitle,
            )
        }

        if (candidates.isEmpty()) {
            return ComicTasteRecommendations(hasStoryVectors = true, hasTasteSeeds = true)
        }

        val inStyle = candidates.sortedByDescending { it.score }.take(TASTE_MAX_SUGGESTIONS)
        val inStyleKeys = inStyle.mapTo(HashSet()) { it.semanticKey }
        val changeOfPace = candidates
            .asSequence()
            .filter { it.semanticKey !in inStyleKeys }
            .sortedBy { it.score }
            .take(TASTE_MAX_SUGGESTIONS)
            .map { it.copy(nearestSeedTitle = null) }
            .toList()

        return ComicTasteRecommendations(
            inYourStyle = inStyle,
            changeOfPace = changeOfPace,
            hasStoryVectors = true,
            hasTasteSeeds = true,
        )
    }

    private fun computeAuthorFacets(units: List<CanonicalUnit>): List<ComicFacetStat> {
        val displayByNorm = HashMap<String, String>()
        val unitsByNorm = HashMap<String, MutableList<CanonicalUnit>>()
        for (u in units) {
            val meta = u.group.mergedMetadata ?: continue
            val seen = HashSet<String>()
            for (raw in listOfNotNull(meta.writer, meta.penciller)) {
                for (part in raw.split(AUTHOR_SEP_REGEX)) {
                    val trimmed = part.trim()
                    val norm = normalizeComicSearchText(trimmed)
                    if (norm.length < 3 || !seen.add(norm)) continue
                    if (norm !in displayByNorm) displayByNorm[norm] = trimmed
                    unitsByNorm.getOrPut(norm) { ArrayList() } += u
                }
            }
        }
        return unitsByNorm.entries
            .map { (norm, list) ->
                ComicFacetStat(
                    id = "author:$norm",
                    label = displayByNorm[norm] ?: norm,
                    seriesKeys = list.map { it.semanticKey },
                    readSeriesCount = list.count { it.isRead },
                    unreadSeriesCount = list.count { it.isUnread },
                    volumeCount = list.sumOf { it.group.items.size },
                    previewSeries = list.take(3).map { it.group },
                )
            }
            .sortedWith(compareByDescending<ComicFacetStat> { it.seriesKeys.size }.thenByDescending { it.volumeCount }.thenBy { it.label.lowercase() })
            .take(15)
    }

    private fun computePublisherFacets(units: List<CanonicalUnit>): List<ComicFacetStat> {
        val displayByNorm = HashMap<String, String>()
        val unitsByNorm = HashMap<String, MutableList<CanonicalUnit>>()
        for (u in units) {
            val pub = u.group.mergedMetadata?.publisher?.trim()?.takeIf { it.length >= 2 } ?: continue
            val norm = normalizeComicSearchText(pub)
            if (norm.isEmpty()) continue
            if (norm !in displayByNorm) displayByNorm[norm] = pub
            unitsByNorm.getOrPut(norm) { ArrayList() } += u
        }
        return unitsByNorm.entries
            .map { (norm, list) ->
                ComicFacetStat(
                    id = "publisher:$norm",
                    label = displayByNorm[norm] ?: norm,
                    seriesKeys = list.map { it.semanticKey },
                    readSeriesCount = list.count { it.isRead },
                    unreadSeriesCount = list.count { it.isUnread },
                    volumeCount = list.sumOf { it.group.items.size },
                    previewSeries = list.take(3).map { it.group },
                )
            }
            .sortedWith(compareByDescending<ComicFacetStat> { it.seriesKeys.size }.thenByDescending { it.volumeCount }.thenBy { it.label.lowercase() })
            .take(12)
    }

    private fun computeDecadeFacets(units: List<CanonicalUnit>): List<ComicFacetStat> {
        val unitsByDecade = HashMap<Int, MutableList<CanonicalUnit>>()
        for (u in units) {
            val year = u.group.mergedMetadata?.year
                ?: u.group.items.firstNotNullOfOrNull { it.effectiveMetadata?.year ?: extractYearFromComicTitle(it.effectiveTitle) }
                ?: continue
            if (year !in 1900..2099) continue
            val decade = (year / 10) * 10
            unitsByDecade.getOrPut(decade) { ArrayList() } += u
        }
        return unitsByDecade.entries
            .sortedBy { it.key }
            .map { (decade, list) ->
                ComicFacetStat(
                    id = "decade:$decade",
                    label = "${decade}s",
                    seriesKeys = list.map { it.semanticKey },
                    readSeriesCount = list.count { it.isRead },
                    unreadSeriesCount = list.count { it.isUnread },
                    volumeCount = list.sumOf { it.group.items.size },
                    previewSeries = list.take(3).map { it.group },
                )
            }
    }

    private fun computeFormatFacets(units: List<CanonicalUnit>): List<ComicFacetStat> {
        val out = ArrayList<ComicFacetStat>()
        val manga = units.filter { it.group.effectiveManga }
        val bd = units.filterNot { it.group.effectiveManga }
        if (bd.isNotEmpty()) {
            out += ComicFacetStat(
                id = "kind:bd",
                label = "BD / Comics",
                seriesKeys = bd.map { it.semanticKey },
                readSeriesCount = bd.count { it.isRead },
                unreadSeriesCount = bd.count { it.isUnread },
                volumeCount = bd.sumOf { it.group.items.size },
                previewSeries = bd.take(3).map { it.group },
            )
        }
        if (manga.isNotEmpty()) {
            out += ComicFacetStat(
                id = "kind:manga",
                label = "Manga",
                seriesKeys = manga.map { it.semanticKey },
                readSeriesCount = manga.count { it.isRead },
                unreadSeriesCount = manga.count { it.isUnread },
                volumeCount = manga.sumOf { it.group.items.size },
                previewSeries = manga.take(3).map { it.group },
            )
        }
        val byFormat = units.groupBy { it.group.leadItem.format }
        for ((fmt, list) in byFormat.entries.sortedByDescending { it.value.size }) {
            out += ComicFacetStat(
                id = "fmt:${fmt.name}",
                label = fmt.name,
                seriesKeys = list.map { it.semanticKey },
                readSeriesCount = list.count { it.isRead },
                unreadSeriesCount = list.count { it.isUnread },
                volumeCount = list.sumOf { it.group.items.size },
                previewSeries = list.take(3).map { it.group },
            )
        }
        return out
    }

    private fun blendedNormalizedVector(
        key: String,
        storyCorpus: ComicSimilarityCorpus,
        visualCorpus: ComicSimilarityCorpus?,
        useCentered: Boolean,
    ): FloatArray {
        val sIdx = storyCorpus.keyToIndex.getValue(key)
        val sVec = if (useCentered && storyCorpus.centeredVectors != null) {
            storyCorpus.centeredVectors!![sIdx]
        } else {
            storyCorpus.rawVectors[sIdx]
        }
        val vIdx = visualCorpus?.keyToIndex?.get(key)
        if (visualCorpus == null || vIdx == null) {
            return normalizeCopy(sVec)
        }
        val vVec = if (useCentered && visualCorpus.centeredVectors != null) {
            visualCorpus.centeredVectors!![vIdx]
        } else {
            visualCorpus.rawVectors[vIdx]
        }
        if (vVec.size != sVec.size) return normalizeCopy(sVec)
        val out = FloatArray(sVec.size) { d ->
            TASTE_STORY_WEIGHT * sVec[d] + TASTE_VISUAL_WEIGHT * vVec[d]
        }
        normalizeInPlace(out)
        return out
    }

    private fun meanNormalized(vecs: List<FloatArray>): FloatArray {
        if (vecs.isEmpty()) return FloatArray(0)
        val dims = vecs.first().size
        val out = FloatArray(dims)
        for (v in vecs) {
            if (v.size != dims) continue
            for (d in 0 until dims) out[d] += v[d]
        }
        normalizeInPlace(out)
        return out
    }

    private fun normalizeCopy(vec: FloatArray): FloatArray = vec.copyOf().also(::normalizeInPlace)

    private fun normalizeInPlace(vec: FloatArray) {
        var sumSq = 0.0
        for (v in vec) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        val n = minOf(a.size, b.size)
        var s = 0f
        for (i in 0 until n) s += a[i] * b[i]
        return s
    }

    private fun extractWordTokens(text: String): List<String> {
        val out = ArrayList<String>()
        var start = -1
        for (i in text.indices) {
            if (text[i].isLetterOrDigit()) {
                if (start < 0) start = i
            } else if (start >= 0) {
                if (i - start >= 4) out += text.substring(start, i)
                start = -1
            }
        }
        if (start >= 0 && text.length - start >= 4) {
            out += text.substring(start)
        }
        return out
    }

    // Pure-Kotlin Gregorian calendar civil date <-> epochDay (Howard Hinnant algorithm)
    internal fun parseIsoDateToEpochDay(iso: String): Long? {
        if (iso.length != 10 || iso[4] != '-' || iso[7] != '-') return null
        val y = iso.substring(0, 4).toIntOrNull() ?: return null
        val m = iso.substring(5, 7).toIntOrNull() ?: return null
        val d = iso.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        val adjY = y - (if (m <= 2) 1 else 0)
        val era = (if (adjY >= 0) adjY else adjY - 399) / 400
        val yoe = adjY - era * 400
        val adjM = m + (if (m > 2) -3 else 9)
        val doy = (153 * adjM + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097L + doe.toLong() - 719468L
    }

    internal fun epochDayToIsoDate(epochDay: Long): String {
        val z = epochDay + 719468L
        val era = (if (z >= 0L) z else z - 146096L) / 146097L
        val doe = (z - era * 146097L).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400L
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + (if (mp < 10) 3 else -9)
        val year = y + (if (m <= 2) 1L else 0L)
        return "${year.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    }

    // 1970-01-01 was Thursday (4). Returns ISO weekday 1 (Mon) .. 7 (Sun).
    internal fun dayOfWeekIso(epochDay: Long): Int {
        val mod = ((epochDay + 3L) % 7L + 7L) % 7L
        return mod.toInt() + 1
    }
}
