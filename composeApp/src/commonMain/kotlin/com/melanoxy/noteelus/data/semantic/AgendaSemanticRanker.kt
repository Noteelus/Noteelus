package com.melanoxy.noteelus.data.semantic

private const val MAX_CONTEXT_QUERY_CHARS = 240

data class AgendaRankedItem<T>(
    val item: T,
    val isSuggested: Boolean = false,
    val isSemanticMatch: Boolean = false,
    val semanticModality: SemanticModality? = null,
    val score: Float = 0f,
)

data class AgendaPickerOrderedList<T>(
    val suggested: List<AgendaRankedItem<T>>,
    val regular: List<AgendaRankedItem<T>>,
)

/**
 * Builds a clean, deduplicated context query string for semantic Agenda picker ranking.
 * Returns an empty string when the combined context is shorter than 2 characters.
 */
fun buildAgendaPickerContextQuery(
    primaryText: String?,
    secondaryText: String? = null,
    extraParts: List<String> = emptyList(),
): String {
    val seen = HashSet<String>()
    val parts = ArrayList<String>(2 + extraParts.size)
    fun addPart(raw: String?) {
        val cleaned = raw?.trim()?.replace(Regex("""\s+"""), " ")?.takeIf { it.isNotEmpty() } ?: return
        if (seen.add(cleaned.lowercase())) {
            parts += cleaned
        }
    }
    addPart(primaryText)
    addPart(secondaryText)
    for (extra in extraParts) {
        addPart(extra)
    }
    if (parts.isEmpty()) return ""
    val joined = parts.joinToString(" — ").take(MAX_CONTEXT_QUERY_CHARS).trim()
    return if (joined.length >= 2) joined else ""
}

/**
 * Orders picker candidates for either:
 * - Empty [query] (context mode): surfaces up to [maxSuggestions] semantically relevant items in
 *   [AgendaPickerOrderedList.suggested] and keeps all remaining items in [AgendaPickerOrderedList.regular].
 * - Non-empty [query] (hybrid search mode): keeps [lexicalMatches] first, followed by semantic-only
 *   matches sorted by score descending.
 *
 * Guarantees strict disjointness between [AgendaPickerOrderedList.suggested] and
 * [AgendaPickerOrderedList.regular] and zero duplicate keys within either list.
 */
fun <T> orderAgendaPickerItems(
    allItems: List<T>,
    lexicalMatches: List<T>,
    query: String,
    keyOf: (T) -> String,
    semanticScores: Map<String, Float>,
    semanticModalities: Map<String, SemanticModality> = emptyMap(),
    maxSuggestions: Int = 4,
): AgendaPickerOrderedList<T> {
    if (query.trim().isEmpty()) {
        val suggestedItems = if (semanticScores.isEmpty() || maxSuggestions <= 0) {
            emptyList()
        } else {
            val seenAll = HashSet<String>(allItems.size)
            allItems.asSequence()
                .mapIndexedNotNull { index, item ->
                    val key = keyOf(item)
                    if (!seenAll.add(key)) return@mapIndexedNotNull null
                    val score = semanticScores[key] ?: return@mapIndexedNotNull null
                    Triple(index, item, score)
                }
                .sortedWith(compareByDescending<Triple<Int, T, Float>> { it.third }.thenBy { it.first })
                .take(maxSuggestions)
                .map { (_, item, score) ->
                    val key = keyOf(item)
                    AgendaRankedItem(
                        item = item,
                        isSuggested = true,
                        isSemanticMatch = false,
                        semanticModality = semanticModalities[key],
                        score = score,
                    )
                }
                .toList()
        }

        val suggestedKeys = suggestedItems.mapTo(HashSet(suggestedItems.size)) { keyOf(it.item) }
        val seenRegular = HashSet<String>(allItems.size)
        val regularItems = ArrayList<AgendaRankedItem<T>>(allItems.size)
        for (item in allItems) {
            val key = keyOf(item)
            if (key in suggestedKeys || !seenRegular.add(key)) continue
            regularItems += AgendaRankedItem(item = item)
        }
        return AgendaPickerOrderedList(suggested = suggestedItems, regular = regularItems)
    }

    val seenKeys = HashSet<String>(lexicalMatches.size + semanticScores.size)
    val regularItems = ArrayList<AgendaRankedItem<T>>(lexicalMatches.size + semanticScores.size)
    for (item in lexicalMatches) {
        val key = keyOf(item)
        if (seenKeys.add(key)) {
            regularItems += AgendaRankedItem(item = item, isSemanticMatch = false)
        }
    }

    if (semanticScores.isNotEmpty()) {
        val semanticOnly = allItems.asSequence()
            .mapIndexedNotNull { index, item ->
                val key = keyOf(item)
                if (key in seenKeys) return@mapIndexedNotNull null
                val score = semanticScores[key] ?: return@mapIndexedNotNull null
                Triple(index, item, score)
            }
            .sortedWith(compareByDescending<Triple<Int, T, Float>> { it.third }.thenBy { it.first })
            .toList()

        for ((_, item, score) in semanticOnly) {
            val key = keyOf(item)
            if (seenKeys.add(key)) {
                regularItems += AgendaRankedItem(
                    item = item,
                    isSuggested = false,
                    isSemanticMatch = true,
                    semanticModality = semanticModalities[key],
                    score = score,
                )
            }
        }
    }

    return AgendaPickerOrderedList(suggested = emptyList(), regular = regularItems)
}
