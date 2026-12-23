package com.melanoxy.noteelus.data.search.semantic

import com.melanoxy.noteelus.core.common.STORED_NAME
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeValueKind
import com.melanoxy.noteelus.core.notee.cleanNoteeBoardBodyLineForSearch
import com.melanoxy.noteelus.core.notee.isWebClip
import com.melanoxy.noteelus.core.notee.noteeApiNameOf
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.noteeBoardTitleOf
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteeGraphKindOf
import com.melanoxy.noteelus.core.notee.noteeGraphTitleOf
import com.melanoxy.noteelus.core.notee.noteeMapKindOf
import com.melanoxy.noteelus.core.notee.noteeMapTitleOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.parseNoteeInline
import com.melanoxy.noteelus.core.notee.parseWebClipMeta
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import com.melanoxy.noteelus.core.notee.withoutNoteeSettings

enum class SemanticQueryTask(val prefix: String) {
    SEARCH("task: search result | query: "),
    QA("task: question answering | query: "),
    CODE("task: code retrieval | query: "),
    CLUSTERING("task: clustering | query: "),
    SIMILARITY("task: sentence similarity | query: "),
}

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
    const val MAX_CHUNKS_PER_ATTACHMENT = 24
    private const val MAX_SNIPPET_CHARS = 140
    private const val CODE_FENCE_MAX_LINES = 18
    private const val CODE_FENCE_MAX_CHARS = 900

    private val AUTO_FILENAME_NOISE_RE = Regex(
        """^(?:cleanshot|screenshot|capture\s*d['’]?[eé]cran|screen\s*shot|screen\s*recording|img|pxl|dsc|dji|vid|mov|dcim|photo|image|scan|document|untitled|sans[\s_-]*titre|whatsapp\s*(?:image|video|audio)|signal|telegram|clipboard|paste)[\s._-]*\d.*$""",
        RegexOption.IGNORE_CASE,
    )
    private val PURE_NUMERIC_OR_DATE_NAME_RE = Regex("""^[\d\s._:@xX-]+$""")
    private val QA_QUERY_LEAD_RE = Regex(
        """^(?:comment|pourquoi|quand|combien|o[uù]|quel(?:le)?s?|qui|est-ce\s+que|what|when|where|why|how|who|which|can\s+i|is\s+there)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CODE_QUERY_HINT_RE = Regex(
        """(?:`[^`]+`|\b(?:fun|class|interface|SELECT|INSERT|UPDATE|async|await|import|def|const|struct|fn|impl|mutex|regex|sql|json|yaml|gradle|kotlin|python|typescript)\b|[a-z][A-Z][a-z]+\w*\()""",
    )

    private val INLINE_EMBED_RE = Regex("""!\[([^\]]*)\]\(([^)\s]+)\)(?:\{[^\}]*\})?""")
    private val BARE_URL_RE = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_RE = Regex(""" {2,}""")
    private val QUOTED_STR_RE = Regex(""""([^"]+)"""")
    private val TABLE_SEP_RE = Regex("""^[\s|:\-]+$""")
    private val SYNTAX_EXAMPLE_LANGS = setOf("notee", "markdown", "md")
    private val MAP_COORDS_RE = Regex("""^\s*-?\d+(?:\.\d+)?\s*,\s*-?\d+(?:\.\d+)?\s*$""")
    private val MAP_ISO_COUNTRY_RE = Regex("""^[A-Z]{2}$""")
    private val MAP_ISO_DATE_RE = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val MAP_TRANSPORT_TOKENS = setOf(
        "auto", "flight", "plane", "avion", "air", "land", "car", "train", "bus",
        "voiture", "route", "road", "rail", "boat", "ferry", "ship", "bateau", "sea",
        "walk", "hike", "foot", "marche", "pied", "bike", "velo", "vélo",
    )
    private val MAP_META_KEYS = setOf(
        "date", "mode", "transport", "coords", "coord", "gps", "latlon", "pays", "country", "iso",
    )
    private val MAP_PROSE_KEYS = setOf("note", "desc", "description")
    private val VAR_SETTING_KEYS = setOf(
        "min", "max", "step", "options", "format", "unit", "readonly", "ro",
        "default", "placeholder", "align", "color", "width", "height", "kind", "type", "v",
    )

    /**
     * Official EmbeddingGemma 2 asymmetric query instruction prefix.
     */
    fun formatQuery(query: String, task: SemanticQueryTask = SemanticQueryTask.SEARCH): String =
        "${task.prefix}${query.trim()}"

    /**
     * Chooses the best EmbeddingGemma 2 query prompt for natural language questions vs code queries
     * vs standard search queries while keeping short keyword lookups on [SemanticQueryTask.SEARCH].
     */
    fun detectQueryTask(query: String): SemanticQueryTask {
        val trimmed = query.trim()
        if (trimmed.length < 4) return SemanticQueryTask.SEARCH
        if (CODE_QUERY_HINT_RE.containsMatchIn(trimmed)) return SemanticQueryTask.CODE
        if (trimmed.endsWith("?") && trimmed.length >= 10) return SemanticQueryTask.QA
        if (trimmed.length >= 16 && QA_QUERY_LEAD_RE.containsMatchIn(trimmed)) return SemanticQueryTask.QA
        return SemanticQueryTask.SEARCH
    }

    /**
     * Official EmbeddingGemma 2 document instruction prefix (`title: none | text: ...` when untitled).
     * When [pathContext] (e.g. `Space / Container / Folder`) is provided, appends it cleanly to the title
     * so generic note titles ("La valise", "Réunion du 10 novembre") keep their organizational context.
     */
    fun formatDocument(title: String?, content: String, pathContext: String? = null): String {
        val baseTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPath = pathContext?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTitle = when {
            baseTitle != null && cleanPath != null -> "$baseTitle · $cleanPath"
            baseTitle != null -> baseTitle
            cleanPath != null -> cleanPath
            else -> "none"
        }
        return "title: $cleanTitle | text: ${content.trim()}"
    }

    /**
     * Filters out auto-generated camera/screenshot/UUID file names (`CleanShot ...`, `IMG_...`, `PXL_...`)
     * that would dilute multimodal vision/audio embeddings while combining meaningful legends, descriptions,
     * file names, and host note titles into a concise document title.
     */
    fun cleanSemanticAttachmentTitle(
        displayName: String?,
        legends: Collection<String> = emptyList(),
        description: String? = null,
        hostNoteTitles: Collection<String> = emptyList(),
    ): String? {
        val seen = LinkedHashSet<String>()
        val parts = ArrayList<String>(4)

        fun tryAdd(raw: String?, stripExtension: Boolean = false) {
            if (raw.isNullOrBlank()) return
            var candidate = cleanInlineText(raw)
            if (stripExtension) {
                val dot = candidate.lastIndexOf('.')
                if (dot > 0 && candidate.length - dot in 2..6) {
                    candidate = candidate.substring(0, dot).trim()
                }
            }
            if (candidate.length < 2) return
            if (STORED_NAME.matches(raw.trim()) || STORED_NAME.matches(candidate)) return
            if (isNoisyAutoFileName(candidate)) return
            val key = candidate.lowercase()
            if (seen.add(key)) {
                parts += candidate
            }
        }

        for (legend in legends) tryAdd(legend, stripExtension = true)
        tryAdd(description, stripExtension = false)
        tryAdd(displayName, stripExtension = true)
        if (parts.isEmpty()) {
            for (host in hostNoteTitles) tryAdd(host, stripExtension = false)
        } else {
            hostNoteTitles.firstOrNull()?.let { tryAdd(it, stripExtension = false) }
        }
        if (parts.isEmpty()) return null
        return parts.joinToString(" · ").take(180).trim().takeIf { it.isNotEmpty() }
    }

    internal fun isNoisyAutoFileName(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isEmpty()) return true
        if (PURE_NUMERIC_OR_DATE_NAME_RE.matches(trimmed)) return true
        if (AUTO_FILENAME_NOISE_RE.matches(trimmed)) return true
        return false
    }

    /**
     * Extracts plain human text from Notee 1 and Markdown syntax via the real [parseNoteeBlocks] and
     * [parseNoteeInline] AST parsers so structural delimiters, directives, formulas, coordinates, and
     * attachment UUIDs do not dilute semantic embeddings or concept extraction.
     */
    fun cleanNoteeText(rawContent: String): List<Pair<Int, String>> {
        if (rawContent.isBlank()) return emptyList()
        val lineStarts = computeLineStarts(rawContent)
        val out = ArrayList<Pair<Int, String>>(rawContent.count { it == '\n' } + 1)
        walkBlocks(parseNoteeBlocks(rawContent), rawContent, lineStarts, out)
        return out
    }

    private fun walkBlocks(
        blocks: List<NoteeBlock>,
        rawContent: String,
        lineStarts: IntArray,
        out: MutableList<Pair<Int, String>>,
    ) {
        for (block in blocks) {
            when (block) {
                is NoteeBlock.Title -> {
                    val cleaned = cleanInlineText(block.text)
                    if (cleaned.isNotEmpty()) {
                        out += lineNumberAt(lineStarts, block.start) to cleaned
                    }
                }
                is NoteeBlock.Quote -> {
                    val baseLine = lineNumberAt(lineStarts, block.start)
                    block.text.lineSequence().forEachIndexed { idx, line ->
                        val cleaned = cleanInlineText(line)
                        if (cleaned.isNotEmpty()) {
                            out += (baseLine + idx) to cleaned
                        }
                    }
                }
                is NoteeBlock.ItemList -> {
                    for (item in block.items) {
                        val baseLine = lineNumberAt(lineStarts, item.start)
                        item.text.lineSequence().forEachIndexed { idx, line ->
                            val cleaned = cleanInlineText(line)
                            if (cleaned.isNotEmpty()) {
                                out += (baseLine + idx) to cleaned
                            }
                        }
                    }
                }
                is NoteeBlock.Paragraph -> {
                    val slice = safeSlice(rawContent, block.start, block.end)
                    val baseLine = lineNumberAt(lineStarts, block.start)
                    slice.lineSequence().forEachIndexed { idx, line ->
                        val spans = if ("![" in line) noteeEmbedSpansOf(line) else null
                        val cleaned = if (!spans.isNullOrEmpty()) {
                            spans.mapNotNull { span ->
                                val legend = span.embed.alt.trim()
                                legend.takeIf { it.isNotEmpty() && !STORED_NAME.matches(it) }?.let(::cleanInlineText)
                            }.filter { it.isNotEmpty() }.joinToString(" ")
                        } else {
                            cleanInlineText(line)
                        }
                        if (cleaned.isNotEmpty()) {
                            out += (baseLine + idx) to cleaned
                        }
                    }
                }
                is NoteeBlock.Table -> {
                    val tableLine = lineNumberAt(lineStarts, block.start)
                    val caption = block.caption?.text?.let { cleanInlineText(it.withoutNoteeSettings()) }.orEmpty()
                    if (caption.isNotEmpty()) {
                        out += tableLine to caption
                    }
                    val headers = block.columns
                        .mapNotNull { col ->
                            cleanInlineText(col.header.text.withoutNoteeSettings()).takeIf { it.isNotEmpty() }
                        }
                    if (headers.isNotEmpty()) {
                        out += tableLine to headers.joinToString(", ")
                    }
                    for (row in block.rows) {
                        val rowLine = lineNumberAt(lineStarts, row.start)
                        val vals = row.cells
                            .filter { !it.isFormula }
                            .mapNotNull { cell -> cleanInlineText(cell.text).takeIf { it.isNotEmpty() } }
                        if (vals.isNotEmpty()) {
                            out += rowLine to vals.joinToString(" · ")
                        }
                    }
                }
                is NoteeBlock.Directive -> {
                    val lineNum = lineNumberAt(lineStarts, block.start)
                    val text = extractDirectiveText(block)
                    if (text.isNotEmpty()) {
                        out += lineNum to text
                    }
                }
                is NoteeBlock.Container -> {
                    val containerLine = lineNumberAt(lineStarts, block.start)
                    val label = block.label?.let(::cleanInlineText).orEmpty()
                    if (label.isNotEmpty()) {
                        out += containerLine to label
                    }
                    if (block.isWebClip()) {
                        val meta = parseWebClipMeta(block)
                        val domain = meta.domain?.let(::cleanInlineText)?.takeIf {
                            it.isNotEmpty() && !it.equals(label, ignoreCase = true)
                        }
                        val excerpt = meta.excerpt?.let(::cleanInlineText)?.takeIf { it.isNotEmpty() }
                        val clipSummary = listOfNotNull(domain, excerpt).joinToString(" · ")
                        if (clipSummary.isNotEmpty()) {
                            out += containerLine to clipSummary
                        }
                    }
                    walkBlocks(block.blocks, rawContent, lineStarts, out)
                }
                is NoteeBlock.ContainerCard -> {
                    val rawLine = safeSlice(rawContent, block.start, block.end).trim()
                    if (rawLine.startsWith(":::webclip[", ignoreCase = true) || rawLine.startsWith(":::details[", ignoreCase = true)) {
                        val open = rawLine.indexOf('[')
                        val close = rawLine.indexOf(']', startIndex = (open + 1).coerceAtLeast(0))
                        if (open >= 0 && close > open + 1) {
                            val label = cleanInlineText(rawLine.substring(open + 1, close))
                            if (label.isNotEmpty()) {
                                out += lineNumberAt(lineStarts, block.start) to label
                            }
                        }
                    }
                }
                is NoteeBlock.Code -> {
                    val baseLine = lineNumberAt(lineStarts, block.start)
                    extractCodeBlockLines(block, baseLine, out)
                }
                is NoteeBlock.Divider,
                is NoteeBlock.Blank,
                is NoteeBlock.DirectiveError,
                is NoteeBlock.UnclosedFence -> Unit
            }
        }
    }

    private fun extractDirectiveText(block: NoteeBlock.Directive): String {
        val name = block.name.lowercase()
        if (name == "notee") return ""
        if (name == "note") {
            val linkLabel = (readNoteeNoteLink(block) as? NoteeNoteLink)?.label
            return (linkLabel ?: block.label)?.let(::cleanInlineText).orEmpty()
        }
        if (name == "var" || name.startsWith("var-")) {
            val label = block.label?.let(::cleanInlineText)?.takeIf { it.isNotEmpty() }
            val attrVal = block.attributes.firstNotNullOfOrNull { attr ->
                if (attr.name.lowercase() in VAR_SETTING_KEYS) return@firstNotNullOfOrNull null
                val v = attr.value ?: return@firstNotNullOfOrNull null
                if (v.kind == NoteeValueKind.Computed || v.kind == NoteeValueKind.Empty) return@firstNotNullOfOrNull null
                val t = v.text.trim()
                when {
                    t.isEmpty() -> null
                    t.equals("true", ignoreCase = true) || t.equals("false", ignoreCase = true) -> null
                    STORED_NAME.matches(t) -> null
                    else -> cleanInlineText(t).takeIf { it.isNotEmpty() }
                }
            }
            return when {
                label != null && attrVal != null -> "$label: $attrVal"
                label != null -> label
                attrVal != null -> attrVal
                else -> ""
            }
        }
        return block.label?.let(::cleanInlineText).orEmpty()
    }

    private fun extractCodeBlockLines(
        block: NoteeBlock.Code,
        baseLine: Int,
        out: MutableList<Pair<Int, String>>,
    ) {
        val lang = block.language.trim().lowercase()
        if (lang == "geojson" || lang == "kml" || lang == "gpx") return

        if (lang == "api") {
            val apiName = noteeApiNameOf(block.title)?.trim().orEmpty()
            if (apiName.isNotEmpty()) {
                out += baseLine to apiName
            }
            return
        }

        if (noteeGraphKindOf(lang) != null) {
            val title = cleanInlineText(noteeGraphTitleOf(block.title))
            if (title.isNotEmpty()) {
                out += baseLine to title
            }
            block.code.lineSequence().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("x:", ignoreCase = true)) {
                    val labels = QUOTED_STR_RE.findAll(trimmed.substring(2))
                        .mapNotNull { m -> cleanInlineText(m.groupValues[1]).takeIf { it.isNotEmpty() } }
                        .toList()
                    if (labels.isNotEmpty()) {
                        out += (baseLine + 1 + idx) to labels.joinToString(", ")
                    }
                }
            }
            return
        }

        if (noteeMapKindOf(lang) != null) {
            val title = cleanInlineText(noteeMapTitleOf(block.title))
            if (title.isNotEmpty()) {
                out += baseLine to title
            }
            block.code.lineSequence().forEachIndexed { idx, line ->
                val cleaned = cleanMapLine(line)
                if (cleaned.isNotEmpty()) {
                    out += (baseLine + 1 + idx) to cleaned
                }
            }
            return
        }

        if (noteeBoardKindOf(lang) != null) {
            val title = cleanInlineText(noteeBoardTitleOf(block.title))
            if (title.isNotEmpty()) {
                out += baseLine to title
            }
            block.code.lineSequence().forEachIndexed { idx, line ->
                val cleaned = cleanNoteeBoardBodyLineForSearch(line)?.first ?: return@forEachIndexed
                if (cleaned.isNotEmpty()) {
                    out += (baseLine + 1 + idx) to cleaned
                }
            }
            return
        }

        val fenceTitle = cleanInlineText(block.title.withoutNoteeSettings())
        if (fenceTitle.isNotEmpty()) {
            out += baseLine to fenceTitle
        }
        if (lang in SYNTAX_EXAMPLE_LANGS) return

        var emittedLines = 0
        var emittedChars = 0
        val lines = block.code.lines()
        for (idx in lines.indices) {
            val trimmed = lines[idx].trimEnd()
            val stripped = trimmed.trim()
            if (stripped.isEmpty()) continue
            if (stripped.startsWith("::") || TABLE_SEP_RE.matches(stripped)) continue
            if (!stripped.any { it.isLetterOrDigit() }) continue
            val remaining = CODE_FENCE_MAX_CHARS - emittedChars
            if (remaining <= 0) break
            val capped = if (trimmed.length > remaining) trimmed.take(remaining).trimEnd() else trimmed
            if (capped.isNotBlank()) {
                out += (baseLine + 1 + idx) to capped
                emittedLines++
                emittedChars += capped.length
            }
            if (emittedLines >= CODE_FENCE_MAX_LINES || emittedChars >= CODE_FENCE_MAX_CHARS) break
        }
    }

    private fun cleanMapLine(rawLine: String): String {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return ""
        val isIndented = rawLine.firstOrNull()?.let { it == ' ' || it == '\t' } == true
        if (!isIndented && '|' in trimmed) {
            val parts = trimmed.split('|')
                .mapIndexedNotNull { idx, segment ->
                    var seg = segment.trim()
                    if (idx == 0) seg = seg.removePrefix("-").removePrefix("*").trim()
                    if (isMapMetadataToken(seg)) null
                    else cleanInlineText(seg).takeIf { it.isNotEmpty() }
                }
            return parts.joinToString(" · ")
        }
        val colon = trimmed.indexOf(':')
        if (colon > 0) {
            val key = trimmed.substring(0, colon).trim().lowercase()
            if (key in MAP_META_KEYS) return ""
            if (key in MAP_PROSE_KEYS) {
                return cleanInlineText(trimmed.substring(colon + 1))
            }
        }
        val strippedBullet = trimmed.removePrefix("-").removePrefix("*").trim()
        if (isMapMetadataToken(strippedBullet)) return ""
        return cleanInlineText(strippedBullet)
    }

    private fun isMapMetadataToken(seg: String): Boolean {
        if (seg.isEmpty()) return true
        val lower = seg.lowercase()
        return MAP_COORDS_RE.matches(seg) ||
            MAP_ISO_COUNTRY_RE.matches(seg) ||
            MAP_ISO_DATE_RE.matches(seg) ||
            lower in MAP_TRANSPORT_TOKENS
    }

    internal fun cleanInlineText(raw: String): String {
        if (raw.isBlank()) return ""
        val noEmbeds = if ("![" in raw) {
            INLINE_EMBED_RE.replace(raw) { match ->
                val alt = match.groupValues[1].trim()
                if (alt.isNotEmpty() && !STORED_NAME.matches(alt)) alt else ""
            }
        } else {
            raw
        }
        val shown = parseNoteeInline(noEmbeds) { NoteeShownValue("", isChip = false) }.text
        val noUrls = if ("http" in shown.lowercase()) {
            BARE_URL_RE.replace(shown) { match -> extractUrlHost(match.value) }
        } else {
            shown
        }
        return noUrls
            .replace(MULTI_SPACE_RE, " ")
            .trim()
    }

    private fun extractUrlHost(rawUrl: String): String {
        val afterProto = rawUrl.substringAfter("://", rawUrl)
        val authority = afterProto.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfterLast('@')
        val host = hostPort.substringBefore(':').lowercase()
        return host.removePrefix("www.")
    }

    private fun computeLineStarts(text: String): IntArray {
        val starts = ArrayList<Int>(text.count { it == '\n' } + 1)
        starts += 0
        for (i in text.indices) {
            if (text[i] == '\n' && i + 1 <= text.length) {
                starts += i + 1
            }
        }
        return starts.toIntArray()
    }

    private fun lineNumberAt(lineStarts: IntArray, offset: Int): Int {
        var lo = 0
        var hi = lineStarts.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lineStarts[mid] <= offset) lo = mid + 1 else hi = mid - 1
        }
        return hi.coerceAtLeast(0) + 1
    }

    private fun safeSlice(text: String, start: Int, end: Int): String {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        return text.substring(s, e)
    }

    private data class CleanedSectionLine(
        val lineNumber: Int,
        val text: String,
        val headingContext: String?,
        val isHeading: Boolean,
    )

    private fun cleanNoteeTextWithHeadings(rawContent: String): List<CleanedSectionLine> {
        if (rawContent.isBlank()) return emptyList()
        val lineStarts = computeLineStarts(rawContent)
        val out = ArrayList<CleanedSectionLine>(rawContent.count { it == '\n' } + 1)
        val headingStack = ArrayList<Pair<Int, String>>(4)

        fun currentHeadingPath(): String? =
            headingStack.takeIf { it.isNotEmpty() }?.joinToString(" › ") { it.second }

        fun walkWithHeadings(blocks: List<NoteeBlock>) {
            for (block in blocks) {
                if (block is NoteeBlock.Title) {
                    val cleaned = cleanInlineText(block.text)
                    if (cleaned.isNotEmpty()) {
                        val level = block.level.coerceIn(1, 6)
                        while (headingStack.isNotEmpty() && headingStack.last().first >= level) {
                            headingStack.removeAt(headingStack.lastIndex)
                        }
                        headingStack += level to cleaned
                        out += CleanedSectionLine(
                            lineNumber = lineNumberAt(lineStarts, block.start),
                            text = cleaned,
                            headingContext = currentHeadingPath(),
                            isHeading = true,
                        )
                    }
                } else if (block is NoteeBlock.Container) {
                    val containerLine = lineNumberAt(lineStarts, block.start)
                    val ctx = currentHeadingPath()
                    val label = block.label?.let(::cleanInlineText).orEmpty()
                    if (label.isNotEmpty()) {
                        out += CleanedSectionLine(containerLine, label, ctx, false)
                    }
                    if (block.isWebClip()) {
                        val meta = parseWebClipMeta(block)
                        val domain = meta.domain?.let(::cleanInlineText)?.takeIf {
                            it.isNotEmpty() && !it.equals(label, ignoreCase = true)
                        }
                        val excerpt = meta.excerpt?.let(::cleanInlineText)?.takeIf { it.isNotEmpty() }
                        val clipSummary = listOfNotNull(domain, excerpt).joinToString(" · ")
                        if (clipSummary.isNotEmpty()) {
                            out += CleanedSectionLine(containerLine, clipSummary, ctx, false)
                        }
                    }
                    walkWithHeadings(block.blocks)
                } else {
                    val tmp = ArrayList<Pair<Int, String>>(4)
                    walkBlocks(listOf(block), rawContent, lineStarts, tmp)
                    val ctx = currentHeadingPath()
                    for ((ln, txt) in tmp) {
                        out += CleanedSectionLine(ln, txt, ctx, false)
                    }
                }
            }
        }

        walkWithHeadings(parseNoteeBlocks(rawContent))
        return out
    }

    /**
     * Splits a note into overlapping chunks tracking starting [lineNumber], active section heading
     * context on continuation chunks, and a concise [snippet].
     */
    fun chunkNote(
        title: String,
        rawContent: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlapChars: Int = DEFAULT_OVERLAP_CHARS,
        maxChunks: Int = MAX_CHUNKS_PER_NOTE,
    ): List<SemanticTextChunk> {
        val cleanedLines = cleanNoteeTextWithHeadings(rawContent)
        if (cleanedLines.isEmpty()) {
            val cleanTitle = cleanInlineText(title)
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
            val firstLine = cleanedLines[startIdx]
            val startLine = firstLine.lineNumber
            val headingPrefix = if (chunks.isNotEmpty() && !firstLine.isHeading) {
                firstLine.headingContext?.takeIf { it.isNotBlank() && it.length < maxChars / 4 }
            } else {
                null
            }
            val effectiveMaxChars = if (headingPrefix != null) {
                (maxChars - headingPrefix.length - 3).coerceAtLeast(120)
            } else {
                maxChars
            }

            var endIdx = startIdx
            while (endIdx < cleanedLines.size) {
                val lineText = cleanedLines[endIdx].text
                val extra = if (sb.isEmpty()) lineText.length else lineText.length + 1
                if (sb.isNotEmpty() && sb.length + extra > effectiveMaxChars) break
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(lineText)
                endIdx++
            }
            if (endIdx == startIdx) {
                // Single very long line
                val singleBody = cleanedLines[startIdx].text.take(effectiveMaxChars)
                val fullText = if (headingPrefix != null) "[$headingPrefix]\n$singleBody" else singleBody
                chunks += SemanticTextChunk(
                    chunkIndex = chunks.size,
                    lineNumber = startLine,
                    text = fullText,
                    snippet = buildSnippet(singleBody),
                )
                startIdx++
                continue
            }
            val chunkBody = sb.toString()
            val fullText = if (headingPrefix != null) "[$headingPrefix]\n$chunkBody" else chunkBody
            chunks += SemanticTextChunk(
                chunkIndex = chunks.size,
                lineNumber = startLine,
                text = fullText,
                snippet = buildSnippet(chunkBody),
            )
            if (endIdx >= cleanedLines.size) break

            // Step backward for overlap
            var overlapLen = 0
            var nextStart = endIdx
            while (nextStart > startIdx + 1 && overlapLen < overlapChars) {
                nextStart--
                overlapLen += cleanedLines[nextStart].text.length + 1
            }
            startIdx = nextStart.coerceAtLeast(startIdx + 1)
        }
        return chunks
    }

    /**
     * Splits a non-Notee attachment (plain text, code, CSV, JSON, DOCX, XLSX, PPTX) into overlapping
     * chunks without running the Notee Markdown AST parser, preserving verbatim lines and line numbers.
     */
    fun chunkPlainDocument(
        title: String,
        rawText: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlapChars: Int = DEFAULT_OVERLAP_CHARS,
        maxChunks: Int = MAX_CHUNKS_PER_ATTACHMENT,
    ): List<SemanticTextChunk> {
        val lines = ArrayList<Pair<Int, String>>()
        rawText.lineSequence().forEachIndexed { idx, raw ->
            val cleaned = raw.replace('\t', ' ').replace(MULTI_SPACE_RE, " ").trim()
            if (cleaned.isNotEmpty()) {
                lines += (idx + 1) to cleaned
            }
        }
        if (lines.isEmpty()) {
            val cleanTitle = cleanInlineText(title)
            if (cleanTitle.isEmpty()) return emptyList()
            return listOf(SemanticTextChunk(0, 1, cleanTitle, buildSnippet(cleanTitle)))
        }
        return chunkLinePairs(lines, maxChars, overlapChars, maxChunks)
    }

    /**
     * Splits a paged document (such as a PDF extracted per page via PDFBox) into overlapping chunks
     * where each chunk's [SemanticTextChunk.lineNumber] stores the 1-based page number of its start.
     */
    fun chunkPagedDocument(
        title: String,
        pages: List<Pair<Int, String>>,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlapChars: Int = DEFAULT_OVERLAP_CHARS,
        maxChunks: Int = MAX_CHUNKS_PER_ATTACHMENT,
    ): List<SemanticTextChunk> {
        val lines = ArrayList<Pair<Int, String>>()
        for ((pageNumber, pageText) in pages) {
            val safePage = pageNumber.coerceAtLeast(1)
            pageText.lineSequence().forEach { raw ->
                val cleaned = raw.replace('\t', ' ').replace(MULTI_SPACE_RE, " ").trim()
                if (cleaned.isNotEmpty()) {
                    lines += safePage to cleaned
                }
            }
        }
        if (lines.isEmpty()) {
            val cleanTitle = cleanInlineText(title)
            if (cleanTitle.isEmpty()) return emptyList()
            return listOf(SemanticTextChunk(0, 1, cleanTitle, buildSnippet(cleanTitle)))
        }
        return chunkLinePairs(lines, maxChars, overlapChars, maxChunks)
    }

    private fun chunkLinePairs(
        lines: List<Pair<Int, String>>,
        maxChars: Int,
        overlapChars: Int,
        maxChunks: Int,
    ): List<SemanticTextChunk> {
        val chunks = mutableListOf<SemanticTextChunk>()
        var startIdx = 0
        while (startIdx < lines.size && chunks.size < maxChunks) {
            val sb = StringBuilder()
            val startLoc = lines[startIdx].first
            var endIdx = startIdx
            while (endIdx < lines.size) {
                val lineText = lines[endIdx].second
                val extra = if (sb.isEmpty()) lineText.length else lineText.length + 1
                if (sb.isNotEmpty() && sb.length + extra > maxChars) break
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(lineText)
                endIdx++
            }
            if (endIdx == startIdx) {
                val single = lines[startIdx].second.take(maxChars)
                chunks += SemanticTextChunk(
                    chunkIndex = chunks.size,
                    lineNumber = startLoc,
                    text = single,
                    snippet = buildSnippet(single),
                )
                startIdx++
                continue
            }
            val chunkText = sb.toString()
            chunks += SemanticTextChunk(
                chunkIndex = chunks.size,
                lineNumber = startLoc,
                text = chunkText,
                snippet = buildSnippet(chunkText),
            )
            if (endIdx >= lines.size) break

            var overlapLen = 0
            var nextStart = endIdx
            while (nextStart > startIdx + 1 && overlapLen < overlapChars) {
                nextStart--
                overlapLen += lines[nextStart].second.length + 1
            }
            startIdx = nextStart.coerceAtLeast(startIdx + 1)
        }
        return chunks
    }

    fun buildSnippet(text: String, maxChars: Int = MAX_SNIPPET_CHARS): String {
        val compact = text.lineSequence()
            .map { it.trim().trimStart('#', '-', '*', '>', ' ').trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        if (compact.length <= maxChars) return compact
        return compact.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
    }
}
