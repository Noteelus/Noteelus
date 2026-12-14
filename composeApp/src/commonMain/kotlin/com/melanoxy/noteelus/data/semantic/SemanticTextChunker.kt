package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.drive.STORED_NAME
import com.melanoxy.noteelus.notee.noteeEmbedSpansOf

data class SemanticTextChunk(
    val chunkIndex: Int,
    val lineNumber: Int,
    val text: String,
    val snippet: String,
)

object SemanticTextChunker {

    const val DEFAULT_MAX_CHARS = 1800
    const val DEFAULT_OVERLAP_CHARS = 250
    const val MAX_CHUNKS_PER_NOTE = 24
    private const val MAX_SNIPPET_CHARS = 140

    /**
     * Official EmbeddingGemma 2 asymmetric query instruction prefix.
     */
    fun formatQuery(query: String): String = "task: search result | query: ${query.trim()}"

    /**
     * Official EmbeddingGemma 2 document instruction prefix (`title: none | text: ...` when untitled).
     */
    fun formatDocument(title: String?, content: String): String {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "none"
        return "title: $cleanTitle | text: ${content.trim()}"
    }

    /**
     * Strips Notee 1 internal attachment UUIDs and non-semantic fence boilerplate while preserving
     * titles, prose, checklists, code blocks, table values, webclip titles, and attachment legends.
     */
    fun cleanNoteeText(rawContent: String): List<Pair<Int, String>> {
        if (rawContent.isBlank()) return emptyList()
        val lines = rawContent.lines()
        val out = ArrayList<Pair<Int, String>>(lines.size)
        var inApiOrRawFence = false
        for (idx in lines.indices) {
            val lineNum = idx + 1
            var line = lines[idx]
            val trimmed = line.trim()
            if (!inApiOrRawFence && trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim().lowercase()
                if (lang.startsWith("api") && "{" in trimmed) {
                    // Keep api URL/query header line lightly, skip raw JSON body blocks inside api fences if huge
                }
                if (lang == "geojson" || lang == "kml" || lang == "gpx") {
                    inApiOrRawFence = true
                    continue
                }
            } else if (inApiOrRawFence) {
                if (trimmed.startsWith("```")) {
                    inApiOrRawFence = false
                }
                continue
            }

            if ("![" in line) {
                val spans = noteeEmbedSpansOf(line)
                if (!spans.isNullOrEmpty()) {
                    val sb = StringBuilder(line.length)
                    var cursor = 0
                    for (span in spans) {
                        if (span.start > cursor) sb.append(line, cursor, span.start)
                        val legend = span.embed.alt.trim()
                        if (legend.isNotEmpty() && !STORED_NAME.matches(legend)) {
                            sb.append(legend)
                        }
                        cursor = span.end
                    }
                    if (cursor < line.length) sb.append(line, cursor, line.length)
                    line = sb.toString()
                }
            }

            // Strip standalone :::webclip{...} attributes while keeping title inside [...]
            if (trimmed.startsWith(":::webclip[")) {
                val closeBracket = trimmed.indexOf(']')
                if (closeBracket > 11) {
                    line = trimmed.substring(11, closeBracket)
                }
            } else if (trimmed == ":::") {
                continue
            }

            val normalized = line.trimEnd()
            if (normalized.isNotBlank()) {
                out += lineNum to normalized
            }
        }
        return out
    }

    /**
     * Splits a note into overlapping chunks tracking starting [lineNumber] and a concise [snippet].
     */
    fun chunkNote(
        title: String,
        rawContent: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlapChars: Int = DEFAULT_OVERLAP_CHARS,
        maxChunks: Int = MAX_CHUNKS_PER_NOTE,
    ): List<SemanticTextChunk> {
        val cleanedLines = cleanNoteeText(rawContent)
        if (cleanedLines.isEmpty()) {
            val cleanTitle = title.trim()
            if (cleanTitle.isEmpty()) return emptyList()
            return listOf(
                SemanticTextChunk(
                    chunkIndex = 0,
                    lineNumber = 1,
                    text = cleanTitle,
                    snippet = buildSnippet(cleanTitle),
                )
            )
        }

        val chunks = mutableListOf<SemanticTextChunk>()
        var startIdx = 0
        while (startIdx < cleanedLines.size && chunks.size < maxChunks) {
            val sb = StringBuilder()
            val startLine = cleanedLines[startIdx].first
            var endIdx = startIdx
            while (endIdx < cleanedLines.size) {
                val lineText = cleanedLines[endIdx].second
                val extra = if (sb.isEmpty()) lineText.length else lineText.length + 1
                if (sb.isNotEmpty() && sb.length + extra > maxChars) break
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(lineText)
                endIdx++
            }
            if (endIdx == startIdx) {
                // Single very long line
                val single = cleanedLines[startIdx].second.take(maxChars)
                chunks += SemanticTextChunk(
                    chunkIndex = chunks.size,
                    lineNumber = startLine,
                    text = single,
                    snippet = buildSnippet(single),
                )
                startIdx++
                continue
            }
            val chunkText = sb.toString()
            chunks += SemanticTextChunk(
                chunkIndex = chunks.size,
                lineNumber = startLine,
                text = chunkText,
                snippet = buildSnippet(chunkText),
            )
            if (endIdx >= cleanedLines.size) break

            // Step backward for overlap
            var overlapLen = 0
            var nextStart = endIdx
            while (nextStart > startIdx + 1 && overlapLen < overlapChars) {
                nextStart--
                overlapLen += cleanedLines[nextStart].second.length + 1
            }
            startIdx = nextStart.coerceAtLeast(startIdx + 1)
        }
        return chunks
    }

    fun buildSnippet(text: String): String {
        val compact = text.lineSequence()
            .map { it.trim().trimStart('#', '-', '*', '>', ' ').trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        if (compact.length <= MAX_SNIPPET_CHARS) return compact
        return compact.take(MAX_SNIPPET_CHARS - 1).trimEnd() + "…"
    }
}
