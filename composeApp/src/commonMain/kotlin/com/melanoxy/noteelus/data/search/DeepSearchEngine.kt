package com.melanoxy.noteelus.data.search

import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.data.drive.SharedWithMeTree
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.entities.note.holdsItsText
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.SpacesTree
import com.melanoxy.noteelus.notee.cleanNoteeBoardBodyLineForSearch
import com.melanoxy.noteelus.notee.isNoteeSpace
import com.melanoxy.noteelus.notee.noteeBoardKindOf
import com.melanoxy.noteelus.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.notee.noteeMapKindOf
import com.melanoxy.noteelus.notee.trimNoteeSpaces
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Instant

private val LATIN_ACCENT_MAP = mapOf(
    'à' to 'a', 'á' to 'a', 'â' to 'a', 'ã' to 'a', 'ä' to 'a', 'å' to 'a',
    'ç' to 'c',
    'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
    'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i',
    'ñ' to 'n',
    'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'õ' to 'o', 'ö' to 'o', 'ø' to 'o',
    'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u',
    'ý' to 'y', 'ÿ' to 'y',
)

internal class NormalizedText(
    val normalized: String,
    val toOriginalIndex: IntArray,
)

/**
 * Folds case and Latin accents to lowercase ASCII while tracking each normalized character's
 * original index so matches map back to exact offsets in the source string.
 */
internal fun normalizeForSearchWithMapping(text: String): NormalizedText {
    val sb = StringBuilder(text.length)
    val map = IntArray(text.length)
    var outCount = 0
    for (i in text.indices) {
        val ch = text[i]
        if (ch in '\u0300'..'\u036f') continue
        val lower = ch.lowercaseChar()
        sb.append(LATIN_ACCENT_MAP[lower] ?: lower)
        map[outCount++] = i
    }
    return NormalizedText(sb.toString(), map.copyOf(outCount))
}

fun foldForDeepSearch(text: String): String = buildString(text.length) {
    for (ch in text) {
        if (ch in '\u0300'..'\u036f') continue
        val lower = ch.lowercaseChar()
        append(LATIN_ACCENT_MAP[lower] ?: lower)
    }
}

/**
 * Finds all exact case- and accent-insensitive occurrences of [query] in [text], returning
 * `[start, endExclusive)` index ranges in the original [text].
 */
fun findAccentInsensitiveRanges(text: String, query: String): List<IntRange> {
    val normQuery = foldForDeepSearch(query.trim())
    if (normQuery.isEmpty() || text.isEmpty()) return emptyList()
    val mapped = normalizeForSearchWithMapping(text)
    if (mapped.normalized.length < normQuery.length) return emptyList()

    val ranges = mutableListOf<IntRange>()
    var cursor = 0
    while (cursor <= mapped.normalized.length - normQuery.length) {
        val hit = mapped.normalized.indexOf(normQuery, startIndex = cursor)
        if (hit < 0) break
        val origStart = mapped.toOriginalIndex[hit]
        var origEnd = mapped.toOriginalIndex[hit + normQuery.length - 1] + 1
        while (origEnd < text.length && text[origEnd] in '\u0300'..'\u036f') {
            origEnd++
        }
        ranges += origStart until origEnd
        cursor = hit + normQuery.length
    }
    return ranges
}

/**
 * Finds highlight ranges for either the full phrase [query] or, if multi-word without an exact
 * phrase hit, each individual query term merged in ascending order.
 */
fun findAccentInsensitiveHighlightRanges(text: String, query: String): List<IntRange> {
    val trimmed = query.trim()
    if (trimmed.isEmpty() || text.isEmpty()) return emptyList()
    val phraseHits = findAccentInsensitiveRanges(text, trimmed)
    if (phraseHits.isNotEmpty()) return phraseHits

    val terms = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }.distinctBy { foldForDeepSearch(it) }
    if (terms.size <= 1) return emptyList()

    val raw = terms.flatMap { findAccentInsensitiveRanges(text, it) }
        .sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
    if (raw.isEmpty()) return emptyList()

    val merged = mutableListOf<IntRange>()
    for (range in raw) {
        val prev = merged.lastOrNull()
        if (prev != null && range.first <= prev.last + 1) {
            merged[merged.lastIndex] = prev.first..maxOf(prev.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}

enum class DeepSearchScope {
    ALL_SPACES,
    ACTIVE_SPACE,
}

enum class DeepSearchResultKind {
    NOTE,
    FILE,
}

data class DeepSearchPreviewLine(
    val lineNumber: Int,
    val text: String,
    val isMatchLine: Boolean,
)

data class DeepSearchAttachment(
    val storedName: String,
    val displayName: String,
    val legend: String?,
    val lineNumber: Int,
    val offsetInNote: Int,
    val lengthInNote: Int,
)

data class DeepSearchDocument(
    val spaceId: Long?,
    val spaceName: String,
    val isSharedWithMe: Boolean,
    val isActiveSpace: Boolean,
    val spaceAccentColor: AccentColor?,
    val noteId: Long,
    val title: String,
    val icon: String?,
    val pathLabel: String,
    val content: String,
    val isUnlockedEncrypted: Boolean,
    val attachments: List<DeepSearchAttachment>,
)

data class DeepSearchCorpus(
    val documents: List<DeepSearchDocument> = emptyList(),
    val lockedContainerCountAll: Int = 0,
    val lockedContainerCountActive: Int = 0,
)

/**
 * Demand-gated [StateFlow] wrapper allowing UI search surfaces to declare active search usage
 * without modifying [ActionBarUiState].
 */
class GatedDeepSearchCorpusFlow(
    private val demandCountFlow: MutableStateFlow<Int>,
    private val delegate: StateFlow<DeepSearchCorpus>,
) : StateFlow<DeepSearchCorpus> by delegate {
    fun acquire() {
        demandCountFlow.update { it + 1 }
    }

    fun release() {
        demandCountFlow.update { (it - 1).coerceAtLeast(0) }
    }
}

data class DeepSearchNoteCacheKey(
    val noteId: Long,
    val updatedInstant: Instant,
    val title: String,
)

internal data class DeepSearchNoteEntry(
    val key: DeepSearchNoteCacheKey,
    val content: String,
    val attachments: List<DeepSearchAttachment>,
    val fileNames: Map<String, String>,
)

/**
 * Incremental per-note corpus builder keyed by `(noteId, updatedInstant, title)`, updating only
 * notes whose metadata/content changed instead of re-splitting the entire library on every edit.
 */
class DeepSearchCorpusCache {
    private val entries = HashMap<Long, DeepSearchNoteEntry>()

    internal fun getEntry(noteId: Long): DeepSearchNoteEntry? = entries[noteId]

    internal fun putEntry(noteId: Long, entry: DeepSearchNoteEntry) {
        entries[noteId] = entry
    }

    internal fun retainOnly(liveIds: Set<Long>) {
        entries.keys.retainAll(liveIds)
    }

    fun clear() {
        entries.clear()
    }

    fun build(
        spacesTree: SpacesTree,
        sharedWithMeTree: SharedWithMeTree = SharedWithMeTree(),
        sharedWithMeLabel: String = "Shared with me",
        untitledLabel: String = "Untitled",
        fileNamesByStoredName: Map<String, String> = emptyMap(),
        unlockedEncryptedBodies: Map<Long, String> = emptyMap(),
        activeEditorNoteId: Long? = null,
        activeEditorText: String? = null,
    ): DeepSearchCorpus = buildDeepSearchCorpusInternal(
        spacesTree = spacesTree,
        sharedWithMeTree = sharedWithMeTree,
        sharedWithMeLabel = sharedWithMeLabel,
        untitledLabel = untitledLabel,
        fileNamesByStoredName = fileNamesByStoredName,
        unlockedEncryptedBodies = unlockedEncryptedBodies,
        activeEditorNoteId = activeEditorNoteId,
        activeEditorText = activeEditorText,
        cache = this,
    )
}

data class DeepSearchOccurrence(
    val id: String,
    val spaceId: Long?,
    val spaceName: String,
    val isSharedWithMe: Boolean,
    val isActiveSpace: Boolean,
    val spaceAccentColor: AccentColor?,
    val kind: DeepSearchResultKind,
    val noteId: Long,
    val noteTitle: String,
    val noteIcon: String?,
    val pathLabel: String,
    val isUnlockedEncrypted: Boolean,
    val lineNumber: Int?,
    val snippet: String,
    val matchOffsetInNote: Int?,
    val matchLengthInNote: Int?,
    val previewLines: List<DeepSearchPreviewLine>,
    val fileDisplayName: String? = null,
    val fileStoredName: String? = null,
    val filePageNumber: Int? = null,
    val semanticScore: Float? = null,
    val semanticModality: com.melanoxy.noteelus.data.semantic.SemanticModality? = null,
    val isSemanticOnly: Boolean = false,
)

data class DeepSearchSpaceGroup(
    val spaceId: Long?,
    val spaceName: String,
    val isSharedWithMe: Boolean,
    val isActiveSpace: Boolean,
    val spaceAccentColor: AccentColor?,
    val occurrences: List<DeepSearchOccurrence>,
)

data class DeepSearchResults(
    val query: String,
    val groups: List<DeepSearchSpaceGroup> = emptyList(),
    val totalOccurrences: Int = 0,
    val totalNotes: Int = 0,
    val totalFiles: Int = 0,
    val lockedContainerCount: Int = 0,
    val matchingNoteIds: Set<Long> = emptySet(),
)

private data class LineSlice(
    val lineNumber: Int,
    val text: String,
    val startOffset: Int,
    val hiddenRangesInLine: List<IntRange>,
    val attachmentsOnLine: List<DeepSearchAttachment>,
)

private fun extractAttachmentsOnly(
    content: String,
    fileNamesByStoredName: Map<String, String>,
): List<DeepSearchAttachment> {
    var nextEmbed = content.indexOf("![", 0)
    if (nextEmbed < 0) return emptyList()
    var nextBacktick = content.indexOf("```", 0)
    var allAttachments: MutableList<DeepSearchAttachment>? = null
    var seenStoredNames: HashSet<String>? = null

    var inMapFence = false
    var inBoardFence = false
    var fenceTicks = 0
    var pos = 0
    var lineNum = 1

    while (pos <= content.length) {
        if (nextEmbed in 0 until pos) nextEmbed = content.indexOf("![", pos)
        if (nextEmbed < 0) break
        if (nextBacktick in 0 until pos) nextBacktick = content.indexOf("```", pos)

        val nextLf = content.indexOf('\n', pos)
        val rawEnd = if (nextLf < 0) content.length else nextLf
        val cleanEnd = if (rawEnd > pos && content[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd

        val hasBackticks = nextBacktick in pos until cleanEnd
        val hasEmbed = nextEmbed in pos until cleanEnd

        if (hasBackticks || hasEmbed) {
            val line = content.substring(pos, cleanEnd)
            val trimmedStart = line.trimStart { it.isNoteeSpace() }
            val leadingSpaces = line.length - trimmedStart.length

            if (!inMapFence && !inBoardFence) {
                if (trimmedStart.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                    val rest = trimmedStart.substring(ticks).trimStart { it.isNoteeSpace() }
                    val lang = rest.takeWhile { !it.isNoteeSpace() }
                    if (noteeMapKindOf(lang) != null) {
                        inMapFence = true
                        fenceTicks = ticks
                    } else if (noteeBoardKindOf(lang) != null) {
                        inBoardFence = true
                        fenceTicks = ticks
                    }
                }
                if (hasEmbed) {
                    val spans = noteeEmbedSpansOf(line)
                    if (spans != null) {
                        for (span in spans) {
                            val dest = span.embed.dest
                            if (!STORED_NAME.matches(dest)) continue
                            val seen = seenStoredNames ?: HashSet<String>().also { seenStoredNames = it }
                            if (seen.add(dest)) {
                                val legend = span.embed.alt.takeIf { it.isNotBlank() }
                                val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                                val list = allAttachments ?: mutableListOf<DeepSearchAttachment>().also { allAttachments = it }
                                list += DeepSearchAttachment(
                                    storedName = dest,
                                    displayName = displayName,
                                    legend = legend,
                                    lineNumber = lineNum,
                                    offsetInNote = pos + span.start,
                                    lengthInNote = span.end - span.start,
                                )
                            }
                        }
                    }
                }
            } else if (inBoardFence) {
                if (trimmedStart.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                    if (ticks >= fenceTicks && trimmedStart.substring(ticks).trimNoteeSpaces().isEmpty()) {
                        inBoardFence = false
                    }
                } else if (hasEmbed) {
                    val bulletIdx = line.indexOf("- ", startIndex = leadingSpaces).takeIf { it == leadingSpaces }
                        ?: line.indexOf("* ", startIndex = leadingSpaces).takeIf { it == leadingSpaces }
                    if (bulletIdx != null) {
                        val bodyStart = bulletIdx + 2
                        val body = line.substring(bodyStart).trimStart()
                        val bodyAbs = line.indexOf(body, startIndex = bodyStart).coerceAtLeast(bodyStart)
                        if (body.startsWith("![")) {
                            val spans = noteeEmbedSpansOf(body)
                            if (spans != null) {
                                for (span in spans) {
                                    val dest = span.embed.dest
                                    if (!STORED_NAME.matches(dest)) continue
                                    val absStart = bodyAbs + span.start
                                    val seen = seenStoredNames ?: HashSet<String>().also { seenStoredNames = it }
                                    if (seen.add(dest)) {
                                        val legend = span.embed.alt.takeIf { it.isNotBlank() }
                                        val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                                        val list = allAttachments ?: mutableListOf<DeepSearchAttachment>().also { allAttachments = it }
                                        list += DeepSearchAttachment(
                                            storedName = dest,
                                            displayName = displayName,
                                            legend = legend,
                                            lineNumber = lineNum,
                                            offsetInNote = pos + absStart,
                                            lengthInNote = span.end - span.start,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (trimmedStart.startsWith("```")) {
                    var ticks = 0
                    while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                    if (ticks >= fenceTicks && trimmedStart.substring(ticks).trimNoteeSpaces().isEmpty()) {
                        inMapFence = false
                    }
                } else if (hasEmbed) {
                    val spans = noteeEmbedSpansOf(trimmedStart)
                    if (spans != null) {
                        for (span in spans) {
                            val dest = span.embed.dest
                            if (!STORED_NAME.matches(dest)) continue
                            val absStart = leadingSpaces + span.start
                            val seen = seenStoredNames ?: HashSet<String>().also { seenStoredNames = it }
                            if (seen.add(dest)) {
                                val legend = span.embed.alt.takeIf { it.isNotBlank() }
                                val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                                val list = allAttachments ?: mutableListOf<DeepSearchAttachment>().also { allAttachments = it }
                                list += DeepSearchAttachment(
                                    storedName = dest,
                                    displayName = displayName,
                                    legend = legend,
                                    lineNumber = lineNum,
                                    offsetInNote = pos + absStart,
                                    lengthInNote = span.end - span.start,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (nextLf < 0) break
        pos = nextLf + 1
        lineNum++
    }

    return allAttachments ?: emptyList()
}

private fun splitLinesWithOffsets(content: String, fileNamesByStoredName: Map<String, String>): Pair<List<LineSlice>, List<DeepSearchAttachment>> {
    val lines = mutableListOf<LineSlice>()
    val allAttachments = mutableListOf<DeepSearchAttachment>()
    val seenStoredNames = HashSet<String>()

    var inMapFence = false
    var inBoardFence = false
    var fenceTicks = 0
    var pos = 0
    var lineNum = 1

    while (pos <= content.length) {
        val nextLf = content.indexOf('\n', pos)
        val rawEnd = if (nextLf < 0) content.length else nextLf
        val cleanEnd = if (rawEnd > pos && content[rawEnd - 1] == '\r') rawEnd - 1 else rawEnd
        val line = content.substring(pos, cleanEnd)

        val trimmedStart = line.trimStart { it.isNoteeSpace() }
        val leadingSpaces = line.length - trimmedStart.length
        var lineAttachments = emptyList<DeepSearchAttachment>()
        val hiddenRanges = mutableListOf<IntRange>()

        if (!inMapFence && !inBoardFence) {
            if (trimmedStart.startsWith("```")) {
                var ticks = 0
                while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                val rest = trimmedStart.substring(ticks).trimStart { it.isNoteeSpace() }
                val lang = rest.takeWhile { !it.isNoteeSpace() }
                if (noteeMapKindOf(lang) != null) {
                    inMapFence = true
                    fenceTicks = ticks
                } else if (noteeBoardKindOf(lang) != null) {
                    inBoardFence = true
                    fenceTicks = ticks
                    val braceIdx = line.indexOf('{')
                    if (braceIdx >= 0) {
                        hiddenRanges += braceIdx until line.length
                    }
                    hiddenRanges += 0 until (leadingSpaces + ticks + lang.length).coerceAtMost(line.length)
                }
            }
            if ("![" in line) {
                val spans = noteeEmbedSpansOf(line)
                if (spans != null) {
                    val found = mutableListOf<DeepSearchAttachment>()
                    for (span in spans) {
                        val dest = span.embed.dest
                        if (!STORED_NAME.matches(dest)) continue
                        val destStart = line.indexOf(dest, startIndex = span.altEnd)
                        if (destStart >= 0) {
                            hiddenRanges += destStart until (destStart + dest.length)
                        }
                        if (seenStoredNames.add(dest)) {
                            val legend = span.embed.alt.takeIf { it.isNotBlank() }
                            val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                            val att = DeepSearchAttachment(
                                storedName = dest,
                                displayName = displayName,
                                legend = legend,
                                lineNumber = lineNum,
                                offsetInNote = pos + span.start,
                                lengthInNote = span.end - span.start,
                            )
                            found += att
                            allAttachments += att
                        }
                    }
                    lineAttachments = found
                }
            }
        } else if (inBoardFence) {
            if (trimmedStart.startsWith("```")) {
                var ticks = 0
                while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                if (ticks >= fenceTicks && trimmedStart.substring(ticks).trimNoteeSpaces().isEmpty()) {
                    inBoardFence = false
                    hiddenRanges += 0 until line.length
                }
            } else {
                // Hide `- [elemId] ` prefix or `- @note[...](uuid)` / `- ![...](uuid)` structural syntax while keeping visible text searchable
                val bulletIdx = line.indexOf("- ", startIndex = leadingSpaces).takeIf { it == leadingSpaces }
                    ?: line.indexOf("* ", startIndex = leadingSpaces).takeIf { it == leadingSpaces }
                if (bulletIdx != null) {
                    val bodyStart = bulletIdx + 2
                    val body = line.substring(bodyStart).trimStart()
                    val bodyAbs = line.indexOf(body, startIndex = bodyStart).coerceAtLeast(bodyStart)
                    when {
                        body.startsWith("[") -> {
                            val closeBracket = body.indexOf(']')
                            if (closeBracket > 0) {
                                var textStart = bodyAbs + closeBracket + 1
                                while (textStart < line.length && line[textStart].isNoteeSpace()) textStart++
                                hiddenRanges += 0 until textStart
                            } else {
                                hiddenRanges += 0 until bodyAbs
                            }
                        }
                        body.startsWith("@note[") -> {
                            val closeBracket = body.indexOf("](")
                            if (closeBracket > 6) {
                                hiddenRanges += 0 until (bodyAbs + 6)
                                hiddenRanges += (bodyAbs + closeBracket) until line.length
                            } else {
                                hiddenRanges += 0 until line.length
                            }
                        }
                        body.startsWith("![") -> {
                            val spans = noteeEmbedSpansOf(body)
                            if (spans != null) {
                                val found = mutableListOf<DeepSearchAttachment>()
                                for (span in spans) {
                                    val dest = span.embed.dest
                                    if (!STORED_NAME.matches(dest)) continue
                                    val absStart = bodyAbs + span.start
                                    val destStart = line.indexOf(dest, startIndex = bodyAbs + span.altEnd)
                                    if (destStart >= 0) {
                                        hiddenRanges += destStart until (destStart + dest.length)
                                    }
                                    if (seenStoredNames.add(dest)) {
                                        val legend = span.embed.alt.takeIf { it.isNotBlank() }
                                        val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                                        val att = DeepSearchAttachment(
                                            storedName = dest,
                                            displayName = displayName,
                                            legend = legend,
                                            lineNumber = lineNum,
                                            offsetInNote = pos + absStart,
                                            lengthInNote = span.end - span.start,
                                        )
                                        found += att
                                        allAttachments += att
                                    }
                                }
                                lineAttachments = found
                            }
                        }
                    }
                }
            }
        } else {
            if (trimmedStart.startsWith("```")) {
                var ticks = 0
                while (ticks < trimmedStart.length && trimmedStart[ticks] == '`') ticks++
                if (ticks >= fenceTicks && trimmedStart.substring(ticks).trimNoteeSpaces().isEmpty()) {
                    inMapFence = false
                }
            } else if ("![" in line) {
                val spans = noteeEmbedSpansOf(trimmedStart)
                if (spans != null) {
                    val found = mutableListOf<DeepSearchAttachment>()
                    for (span in spans) {
                        val dest = span.embed.dest
                        if (!STORED_NAME.matches(dest)) continue
                        val absStart = leadingSpaces + span.start
                        val destStart = line.indexOf(dest, startIndex = leadingSpaces + span.altEnd)
                        if (destStart >= 0) {
                            hiddenRanges += destStart until (destStart + dest.length)
                        }
                        if (seenStoredNames.add(dest)) {
                            val legend = span.embed.alt.takeIf { it.isNotBlank() }
                            val displayName = fileNamesByStoredName[dest] ?: legend ?: dest
                            val att = DeepSearchAttachment(
                                storedName = dest,
                                displayName = displayName,
                                legend = legend,
                                lineNumber = lineNum,
                                offsetInNote = pos + absStart,
                                lengthInNote = span.end - span.start,
                            )
                            found += att
                            allAttachments += att
                        }
                    }
                    lineAttachments = found
                }
            }
        }

        lines += LineSlice(
            lineNumber = lineNum,
            text = line,
            startOffset = pos,
            hiddenRangesInLine = hiddenRanges,
            attachmentsOnLine = lineAttachments,
        )

        if (nextLf < 0) break
        pos = nextLf + 1
        lineNum++
    }

    return lines to allAttachments
}

/**
 * Builds an in-memory search corpus covering all live Spaces (active Space first), unlocked
 * non-Keychain encrypted containers, « Partagés avec moi », and attached file names.
 * Keychain containers and Trash notes are strictly excluded.
 */
fun buildDeepSearchCorpus(
    spacesTree: SpacesTree,
    sharedWithMeTree: SharedWithMeTree = SharedWithMeTree(),
    sharedWithMeLabel: String = "Shared with me",
    untitledLabel: String = "Untitled",
    fileNamesByStoredName: Map<String, String> = emptyMap(),
    unlockedEncryptedBodies: Map<Long, String> = emptyMap(),
    activeEditorNoteId: Long? = null,
    activeEditorText: String? = null,
): DeepSearchCorpus = buildDeepSearchCorpusInternal(
    spacesTree = spacesTree,
    sharedWithMeTree = sharedWithMeTree,
    sharedWithMeLabel = sharedWithMeLabel,
    untitledLabel = untitledLabel,
    fileNamesByStoredName = fileNamesByStoredName,
    unlockedEncryptedBodies = unlockedEncryptedBodies,
    activeEditorNoteId = activeEditorNoteId,
    activeEditorText = activeEditorText,
    cache = null,
)

private fun buildDeepSearchCorpusInternal(
    spacesTree: SpacesTree,
    sharedWithMeTree: SharedWithMeTree,
    sharedWithMeLabel: String,
    untitledLabel: String,
    fileNamesByStoredName: Map<String, String>,
    unlockedEncryptedBodies: Map<Long, String>,
    activeEditorNoteId: Long?,
    activeEditorText: String?,
    cache: DeepSearchCorpusCache?,
): DeepSearchCorpus {
    val documents = mutableListOf<DeepSearchDocument>()
    val seenNoteIds = HashSet<Long>()
    var lockedAll = 0
    var lockedActive = 0

    val activeBranch = spacesTree.activeBranch()
    val orderedBranches = buildList {
        if (activeBranch != null) add(activeBranch)
        spacesTree.spaces.filterTo(this) { it.space.id != activeBranch?.space?.id }
    }

    fun addNote(
        spaceId: Long?,
        spaceName: String,
        isSharedWithMe: Boolean,
        isActiveSpace: Boolean,
        spaceAccentColor: AccentColor?,
        note: NoteEntity,
        pathLabel: String,
        isUnlockedEncrypted: Boolean,
    ) {
        if (note.deletedAt != null || !seenNoteIds.add(note.id)) return
        val isFromEditor = note.id == activeEditorNoteId && activeEditorText != null
        val content = when {
            isFromEditor -> activeEditorText!!
            note.holdsItsText -> note.content
            else -> unlockedEncryptedBodies[note.id] ?: ""
        }
        val attachments = if (cache == null) {
            extractAttachmentsOnly(content, fileNamesByStoredName)
        } else {
            val cacheKey = DeepSearchNoteCacheKey(note.id, note.updatedInstant, note.title)
            val cached = cache.getEntry(note.id)
            val canReuse = cached != null &&
                cached.key == cacheKey &&
                cached.fileNames == fileNamesByStoredName &&
                (cached.content === content || (cached.content.length == content.length && cached.content == content))
            if (canReuse) {
                cached!!.attachments
            } else {
                val parsedAttachments = extractAttachmentsOnly(content, fileNamesByStoredName)
                cache.putEntry(
                    note.id,
                    DeepSearchNoteEntry(
                        key = cacheKey,
                        content = content,
                        attachments = parsedAttachments,
                        fileNames = fileNamesByStoredName,
                    ),
                )
                parsedAttachments
            }
        }
        documents += DeepSearchDocument(
            spaceId = spaceId,
            spaceName = spaceName,
            isSharedWithMe = isSharedWithMe,
            isActiveSpace = isActiveSpace,
            spaceAccentColor = spaceAccentColor,
            noteId = note.id,
            title = note.title.ifBlank { untitledLabel },
            icon = note.icon,
            pathLabel = pathLabel,
            content = content,
            isUnlockedEncrypted = isUnlockedEncrypted,
            attachments = attachments,
        )
    }

    for (branch in orderedBranches) {
        val isActive = branch.space.id == activeBranch?.space?.id
        for (containerBranch in branch.tree.containers) {
            val container = containerBranch.container
            if (container.isKeychain) continue
            if (containerBranch.isLocked) {
                lockedAll++
                if (isActive) lockedActive++
                continue
            }
            val isUnlockedEnc = container.isEncrypted
            for (folderBranch in containerBranch.folders) {
                val path = "${container.name} / ${folderBranch.folder.name}"
                for (note in folderBranch.notes) {
                    addNote(
                        spaceId = branch.space.id,
                        spaceName = branch.space.name,
                        isSharedWithMe = false,
                        isActiveSpace = isActive,
                        spaceAccentColor = branch.space.accentColor,
                        note = note,
                        pathLabel = path,
                        isUnlockedEncrypted = isUnlockedEnc,
                    )
                }
            }
            for (note in containerBranch.notes) {
                addNote(
                    spaceId = branch.space.id,
                    spaceName = branch.space.name,
                    isSharedWithMe = false,
                    isActiveSpace = isActive,
                    spaceAccentColor = branch.space.accentColor,
                    note = note,
                    pathLabel = container.name,
                    isUnlockedEncrypted = isUnlockedEnc,
                )
            }
        }
        for (folderBranch in branch.tree.folders) {
            for (note in folderBranch.notes) {
                addNote(
                    spaceId = branch.space.id,
                    spaceName = branch.space.name,
                    isSharedWithMe = false,
                    isActiveSpace = isActive,
                    spaceAccentColor = branch.space.accentColor,
                    note = note,
                    pathLabel = folderBranch.folder.name,
                    isUnlockedEncrypted = false,
                )
            }
        }
    }

    for (entry in sharedWithMeTree.entries) {
        val rootTitle = entry.link.title.takeIf { it.isNotBlank() }
        for (folderNode in entry.folders) {
            val path = listOfNotNull(rootTitle, folderNode.folder.name.takeIf { it.isNotBlank() }).joinToString(" / ")
            for (note in folderNode.notes) {
                addNote(
                    spaceId = null,
                    spaceName = sharedWithMeLabel,
                    isSharedWithMe = true,
                    isActiveSpace = false,
                    spaceAccentColor = AccentColor.Green,
                    note = note,
                    pathLabel = path,
                    isUnlockedEncrypted = false,
                )
            }
        }
        for (note in entry.directNotes) {
            addNote(
                spaceId = null,
                spaceName = sharedWithMeLabel,
                isSharedWithMe = true,
                isActiveSpace = false,
                spaceAccentColor = AccentColor.Green,
                note = note,
                pathLabel = rootTitle.orEmpty(),
                isUnlockedEncrypted = false,
            )
        }
    }

    cache?.retainOnly(seenNoteIds)

    return DeepSearchCorpus(
        documents = documents,
        lockedContainerCountAll = lockedAll,
        lockedContainerCountActive = lockedActive,
    )
}

object DeepSearchEngine {

    private data class SpaceKey(val spaceId: Long?, val isSharedWithMe: Boolean)

    private const val MAX_SNIPPET_LENGTH = 110
    private const val PREVIEW_CONTEXT_RADIUS = 3

    fun search(
        corpus: DeepSearchCorpus,
        rawQuery: String,
        scope: DeepSearchScope = DeepSearchScope.ALL_SPACES,
        maxPerNote: Int = 5,
        maxTotal: Int = 120,
        attachedInNoteFormatter: (String) -> String = { "Joint dans « $it »" },
    ): DeepSearchResults {
        val lockedCount = if (scope == DeepSearchScope.ACTIVE_SPACE) {
            corpus.lockedContainerCountActive
        } else {
            corpus.lockedContainerCountAll
        }
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return DeepSearchResults(query = rawQuery, lockedContainerCount = lockedCount)
        }

        val normQuery = foldForDeepSearch(trimmed)
        if (normQuery.isEmpty()) {
            return DeepSearchResults(query = rawQuery, lockedContainerCount = lockedCount)
        }
        val terms = normQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()

        val docs = if (scope == DeepSearchScope.ACTIVE_SPACE) {
            corpus.documents.filter { it.isActiveSpace }
        } else {
            corpus.documents
        }

        val matchingNoteIds = HashSet<Long>()
        // Store (rank, occurrencesForDoc) per Space so title matches appear first inside each Space
        // while keeping each note's occurrences contiguous and respecting active-Space-first order.
        val groupedDocBlocks = LinkedHashMap<SpaceKey, MutableList<Pair<Int, List<DeepSearchOccurrence>>>>()
        val groupMetadata = HashMap<SpaceKey, DeepSearchDocument>()
        var totalNotes = 0
        var totalFiles = 0
        var totalOccurrences = 0

        for (doc in docs) {
            val foldedTitle = foldForDeepSearch(doc.title)
            val foldedPath = foldForDeepSearch(doc.pathLabel)
            val foldedContent = foldForDeepSearch(doc.content)

            val docHasAllTermsInMetaOrBody = terms.all { term ->
                term in foldedTitle || term in foldedPath || term in foldedContent
            }

            // Check attached filenames & legends first.
            val fileMatches = doc.attachments.filter { att ->
                val target = foldForDeepSearch("${att.displayName} ${att.legend.orEmpty()}")
                normQuery in target || terms.all { it in target }
            }

            val titleMatches = normQuery in foldedTitle || (terms.size > 1 && terms.all { it in foldedTitle })
            val pathMatches = normQuery in foldedPath || (terms.size > 1 && terms.all { it in foldedPath })

            if (!docHasAllTermsInMetaOrBody && fileMatches.isEmpty()) continue

            val (lines, _) = splitLinesWithOffsets(doc.content, emptyMap())

            // Find matching lines.
            val phraseLineMatches = mutableListOf<Pair<LineSlice, IntRange>>()
            val allTermsLineMatches = mutableListOf<Pair<LineSlice, IntRange>>()
            val anyTermLineMatches = mutableListOf<Pair<LineSlice, IntRange>>()

            for (slice in lines) {
                val visibleRanges = findVisibleLineRanges(slice, trimmed, terms)
                if (visibleRanges.isEmpty()) continue
                val foldedVisibleLine = buildVisibleLineFold(slice)
                when {
                    normQuery in foldedVisibleLine -> {
                        val phraseHit = findAccentInsensitiveRanges(slice.text, trimmed)
                            .firstOrNull { !isInsideHiddenRange(it, slice.hiddenRangesInLine) }
                            ?: visibleRanges.first()
                        phraseLineMatches += slice to phraseHit
                    }
                    terms.size > 1 && terms.all { it in foldedVisibleLine } -> {
                        allTermsLineMatches += slice to visibleRanges.first()
                    }
                    terms.size > 1 && docHasAllTermsInMetaOrBody -> {
                        anyTermLineMatches += slice to visibleRanges.first()
                    }
                }
            }

            val selectedLineMatches = when {
                phraseLineMatches.isNotEmpty() -> phraseLineMatches
                allTermsLineMatches.isNotEmpty() -> allTermsLineMatches
                else -> anyTermLineMatches
            }

            val docOccurrences = mutableListOf<DeepSearchOccurrence>()

            if (titleMatches || (pathMatches && selectedLineMatches.isEmpty())) {
                val preview = lines.take(PREVIEW_CONTEXT_RADIUS * 2).map {
                    DeepSearchPreviewLine(it.lineNumber, it.text, isMatchLine = false)
                }
                val firstReadableLine = lines.firstOrNull { it.text.isNotBlank() }?.text?.trim()
                val titleSnippet = when {
                    pathMatches && !titleMatches -> doc.pathLabel
                    firstReadableLine != null -> buildSnippet(firstReadableLine, 0..0)
                    else -> doc.pathLabel
                }
                docOccurrences += DeepSearchOccurrence(
                    id = "note-${doc.noteId}-title",
                    spaceId = doc.spaceId,
                    spaceName = doc.spaceName,
                    isSharedWithMe = doc.isSharedWithMe,
                    isActiveSpace = doc.isActiveSpace,
                    spaceAccentColor = doc.spaceAccentColor,
                    kind = DeepSearchResultKind.NOTE,
                    noteId = doc.noteId,
                    noteTitle = doc.title,
                    noteIcon = doc.icon,
                    pathLabel = doc.pathLabel,
                    isUnlockedEncrypted = doc.isUnlockedEncrypted,
                    lineNumber = null,
                    snippet = titleSnippet,
                    matchOffsetInNote = null,
                    matchLengthInNote = null,
                    previewLines = preview,
                )
            }

            val remainingLineQuota = (maxPerNote - docOccurrences.size).coerceAtLeast(1)
            for ((slice, rangeInLine) in selectedLineMatches.take(remainingLineQuota)) {
                // Skip if title already matched and line 1 is identical to the title/heading
                if (titleMatches && slice.lineNumber == 1 && docOccurrences.any { it.lineNumber == null } &&
                    foldForDeepSearch(slice.text.trimStart('#', ' ')) == foldedTitle
                ) {
                    continue
                }
                val preview = buildPreviewWindow(lines, slice.lineNumber - 1)
                docOccurrences += DeepSearchOccurrence(
                    id = "note-${doc.noteId}-l${slice.lineNumber}-${rangeInLine.first}",
                    spaceId = doc.spaceId,
                    spaceName = doc.spaceName,
                    isSharedWithMe = doc.isSharedWithMe,
                    isActiveSpace = doc.isActiveSpace,
                    spaceAccentColor = doc.spaceAccentColor,
                    kind = DeepSearchResultKind.NOTE,
                    noteId = doc.noteId,
                    noteTitle = doc.title,
                    noteIcon = doc.icon,
                    pathLabel = doc.pathLabel,
                    isUnlockedEncrypted = doc.isUnlockedEncrypted,
                    lineNumber = slice.lineNumber,
                    snippet = buildVisibleSnippet(slice, rangeInLine),
                    matchOffsetInNote = slice.startOffset + rangeInLine.first,
                    matchLengthInNote = (rangeInLine.last - rangeInLine.first + 1).coerceAtLeast(1),
                    previewLines = preview,
                )
            }

            if (docOccurrences.isNotEmpty() || titleMatches || pathMatches) {
                matchingNoteIds += doc.noteId
                totalNotes++
            }

            for (att in fileMatches) {
                matchingNoteIds += doc.noteId
                totalFiles++
                val preview = buildPreviewWindow(lines, (att.lineNumber - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0)))
                docOccurrences += DeepSearchOccurrence(
                    id = "file-${doc.noteId}-${att.storedName}",
                    spaceId = doc.spaceId,
                    spaceName = doc.spaceName,
                    isSharedWithMe = doc.isSharedWithMe,
                    isActiveSpace = doc.isActiveSpace,
                    spaceAccentColor = doc.spaceAccentColor,
                    kind = DeepSearchResultKind.FILE,
                    noteId = doc.noteId,
                    noteTitle = doc.title,
                    noteIcon = doc.icon,
                    pathLabel = doc.pathLabel,
                    isUnlockedEncrypted = doc.isUnlockedEncrypted,
                    lineNumber = att.lineNumber,
                    snippet = attachedInNoteFormatter(doc.title),
                    matchOffsetInNote = att.offsetInNote,
                    matchLengthInNote = att.lengthInNote,
                    previewLines = preview,
                    fileDisplayName = att.displayName,
                    fileStoredName = att.storedName,
                )
            }

            if (docOccurrences.isEmpty()) continue
            totalOccurrences += docOccurrences.size

            val rank = when {
                titleMatches -> 0
                selectedLineMatches.isNotEmpty() || pathMatches -> 1
                else -> 2
            }
            val key = SpaceKey(doc.spaceId, doc.isSharedWithMe)
            if (key !in groupMetadata) groupMetadata[key] = doc
            groupedDocBlocks.getOrPut(key) { mutableListOf() }.add(rank to docOccurrences)
        }

        var emittedOccurrences = 0
        val groups = groupedDocBlocks.entries.mapNotNull { (key, blocks) ->
            if (emittedOccurrences >= maxTotal) return@mapNotNull null
            val sortedOccs = blocks.sortedBy { it.first }.flatMap { it.second }
            val remaining = maxTotal - emittedOccurrences
            val capped = if (sortedOccs.size > remaining) sortedOccs.take(remaining) else sortedOccs
            if (capped.isEmpty()) return@mapNotNull null
            emittedOccurrences += capped.size
            val meta = groupMetadata.getValue(key)
            DeepSearchSpaceGroup(
                spaceId = meta.spaceId,
                spaceName = meta.spaceName,
                isSharedWithMe = meta.isSharedWithMe,
                isActiveSpace = meta.isActiveSpace,
                spaceAccentColor = meta.spaceAccentColor,
                occurrences = capped,
            )
        }

        return DeepSearchResults(
            query = rawQuery,
            groups = groups,
            totalOccurrences = totalOccurrences,
            totalNotes = totalNotes,
            totalFiles = totalFiles,
            lockedContainerCount = lockedCount,
            matchingNoteIds = matchingNoteIds,
        )
    }

    private fun isInsideHiddenRange(range: IntRange, hidden: List<IntRange>): Boolean {
        if (hidden.isEmpty()) return false
        return hidden.any { range.first < it.last + 1 && range.last + 1 > it.first }
    }

    private fun buildVisibleLineFold(slice: LineSlice): String {
        if (slice.hiddenRangesInLine.isEmpty()) return foldForDeepSearch(slice.text)
        val sb = StringBuilder(slice.text.length)
        for (i in slice.text.indices) {
            if (slice.hiddenRangesInLine.any { i in it }) continue
            sb.append(slice.text[i])
        }
        return foldForDeepSearch(sb.toString())
    }

    private fun findVisibleLineRanges(
        slice: LineSlice,
        rawQuery: String,
        terms: List<String>,
    ): List<IntRange> {
        val candidateRanges = if (terms.size <= 1) {
            findAccentInsensitiveRanges(slice.text, rawQuery)
        } else {
            findAccentInsensitiveHighlightRanges(slice.text, rawQuery)
        }
        return candidateRanges.filter { !isInsideHiddenRange(it, slice.hiddenRangesInLine) }
    }

    private fun buildVisibleSnippet(slice: LineSlice, matchRangeInLine: IntRange): String {
        val clean = cleanNoteeBoardBodyLineForSearch(slice.text)
        if (clean != null) {
            val (visibleText, visibleOffset) = clean
            val adjStart = (matchRangeInLine.first - visibleOffset).coerceIn(0, visibleText.length)
            val adjEnd = (matchRangeInLine.last - visibleOffset).coerceIn(adjStart, visibleText.length)
            return buildSnippet(visibleText, adjStart..adjEnd)
        }
        return buildSnippet(slice.text, matchRangeInLine)
    }

    private fun buildSnippet(lineText: String, matchRangeInLine: IntRange): String {
        val leadingTrim = lineText.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
        val trimmed = lineText.trim()
        if (trimmed.length <= MAX_SNIPPET_LENGTH) return trimmed

        val relMatchStart = (matchRangeInLine.first - leadingTrim).coerceIn(0, (trimmed.length - 1).coerceAtLeast(0))
        val windowStart = (relMatchStart - 36).coerceAtLeast(0)
        val windowEnd = (windowStart + MAX_SNIPPET_LENGTH).coerceAtMost(trimmed.length)
        val adjustedStart = if (windowEnd == trimmed.length) (windowEnd - MAX_SNIPPET_LENGTH).coerceAtLeast(0) else windowStart

        return buildString {
            if (adjustedStart > 0) append('…')
            append(trimmed.substring(adjustedStart, windowEnd).trim())
            if (windowEnd < trimmed.length) append('…')
        }
    }

    private fun buildPreviewWindow(lines: List<LineSlice>, targetIndex: Int): List<DeepSearchPreviewLine> {
        if (lines.isEmpty()) return emptyList()
        val from = (targetIndex - PREVIEW_CONTEXT_RADIUS).coerceAtLeast(0)
        val to = (targetIndex + PREVIEW_CONTEXT_RADIUS).coerceAtMost(lines.lastIndex)
        return (from..to).map { idx ->
            DeepSearchPreviewLine(
                lineNumber = lines[idx].lineNumber,
                text = lines[idx].text,
                isMatchLine = idx == targetIndex,
            )
        }
    }
}
