package com.melanoxy.noteelus.data.localai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val localAiJson = Json { ignoreUnknownKeys = true }

private val STOPWORDS_BY_LANG: Map<String, Set<String>> = mapOf(
    "fr" to setOf("le", "la", "les", "des", "une", "est", "sont", "dans", "pour", "avec", "pas", "que", "qui", "sur", "nous", "vous", "mais", "cette", "être", "avoir", "tout", "plus", "comme", "aussi", "très"),
    "en" to setOf("the", "and", "that", "have", "for", "not", "with", "you", "this", "but", "his", "from", "they", "would", "there", "their", "what", "about", "which", "when", "were", "your", "been", "into"),
    "es" to setOf("que", "los", "las", "por", "con", "para", "una", "como", "pero", "más", "este", "esta", "todo", "también", "cuando", "entre", "sobre", "desde", "porque", "están", "tiene"),
    "de" to setOf("der", "die", "das", "und", "ist", "nicht", "mit", "eine", "ein", "sich", "auf", "für", "werden", "auch", "sind", "aber", "nach", "noch", "oder", "wenn", "über", "durch"),
    "it" to setOf("che", "non", "per", "una", "sono", "con", "come", "anche", "questo", "questa", "della", "delle", "degli", "dalla", "essere", "tutto", "quando", "molto", "perché", "hanno"),
    "pt" to setOf("que", "não", "com", "uma", "para", "por", "como", "mais", "mas", "dos", "das", "foi", "também", "quando", "muito", "está", "isso", "pela", "pelo", "você", "sobre"),
    "nl" to setOf("het", "een", "van", "dat", "niet", "voor", "met", "zijn", "ook", "maar", "naar", "worden", "deze", "meer", "heeft", "door", "over", "uit", "haar", "toch"),
    "pl" to setOf("nie", "się", "jest", "jak", "ale", "tylko", "przez", "jako", "jego", "jej", "oraz", "bardzo", "może", "będzie", "tego", "który", "która", "które", "wszystko"),
    "tr" to setOf("bir", "ve", "bu", "için", "ile", "olan", "olarak", "daha", "çok", "gibi", "kadar", "sonra", "ancak", "olan", "değil", "var", "yok", "ama", "hem"),
)

private val ACCENT_MARKERS_BY_LANG: Map<String, String> = mapOf(
    "fr" to "éèêëàâùûçôîïœ",
    "es" to "ñ¿¡áéíóúü",
    "de" to "äöüß",
    "pt" to "ãõçáéíóúâêô",
    "tr" to "ğışçöüİ",
    "pl" to "ąćęłńóśźż",
    "it" to "àèéìòù",
)

/**
 * Fast, zero-latency local language detector combining Unicode script counts and Latin stopword /
 * diacritic scoring. Returns an ISO 639-1 code from [LOCAL_AI_TARGET_LANGUAGES] (defaults to `"en"`).
 */
fun detectLanguageHeuristic(text: String): String {
    val clean = text.trim()
    if (clean.isEmpty()) return "en"

    var hiraganaKatakana = 0
    var hangul = 0
    var cjk = 0
    var cyrillic = 0
    var arabic = 0
    var latin = 0

    for (ch in clean) {
        when (ch) {
            in '\u3040'..'\u30FF', in '\u31F0'..'\u31FF' -> hiraganaKatakana++
            in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF', in '\u3130'..'\u318F' -> hangul++
            in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF' -> cjk++
            in '\u0400'..'\u04FF' -> cyrillic++
            in '\u0600'..'\u06FF', in '\u0750'..'\u077F' -> arabic++
            in 'A'..'Z', in 'a'..'z', in '\u00C0'..'\u024F' -> latin++
        }
    }

    if (hiraganaKatakana >= 2 || (hiraganaKatakana >= 1 && (cjk >= 1 || latin == 0))) return "ja"
    if (hangul >= 2 && hangul >= latin || (hangul >= 1 && latin == 0)) return "ko"
    if (cjk >= 2 && cjk >= latin || (cjk >= 1 && latin == 0)) return "zh"
    if (cyrillic >= 3 && cyrillic >= latin || (cyrillic >= 1 && latin == 0)) return "ru"
    if (arabic >= 3 && arabic >= latin || (arabic >= 1 && latin == 0)) return "ar"

    val lower = clean.lowercase()
    val words = extractLetterWords(lower)
    if (words.isEmpty()) return "en"

    val scores = LinkedHashMap<String, Double>()
    for ((lang, stopSet) in STOPWORDS_BY_LANG) {
        var score = 0.0
        for (w in words) {
            if (w in stopSet) score += 2.0
            if (lang == "fr" && (w.startsWith("l'") || w.startsWith("d'") || w.startsWith("j'") || w.startsWith("qu'") || w.startsWith("c'") || w.startsWith("n'"))) {
                score += 2.5
            }
        }
        val diacritics = ACCENT_MARKERS_BY_LANG[lang].orEmpty()
        if (diacritics.isNotEmpty()) {
            var accentHits = 0
            for (ch in lower) {
                if (ch in diacritics) accentHits++
            }
            // Specific unique characters carry strong signal.
            score += when (lang) {
                "es" -> accentHits * 0.6 + (if ('ñ' in lower || '¿' in lower || '¡' in lower) 4.0 else 0.0)
                "de" -> accentHits * 0.8 + (if ('ß' in lower) 4.0 else 0.0)
                "pt" -> accentHits * 0.5 + (if ('ã' in lower || 'õ' in lower) 4.0 else 0.0)
                "tr" -> accentHits * 0.7 + (if ('ğ' in lower || 'ı' in lower || 'ş' in lower) 4.0 else 0.0)
                "pl" -> accentHits * 0.8 + (if ('ł' in lower || 'ą' in lower || 'ę' in lower) 4.0 else 0.0)
                "fr" -> accentHits * 0.45 + (if ('œ' in lower || 'ç' in lower || 'ê' in lower) 2.0 else 0.0)
                else -> accentHits * 0.35
            }
        }
        scores[lang] = score
    }

    val best = scores.maxByOrNull { it.value }
    return if (best != null && best.value >= 1.5) best.key else "en"
}

private fun extractLetterWords(text: String): List<String> {
    val words = ArrayList<String>()
    var start = -1
    for (i in text.indices) {
        val ch = text[i]
        val isWordChar = ch.isLetter() || ch == '\'' || ch == '\u2019'
        if (isWordChar) {
            if (start < 0) start = i
        } else if (start >= 0) {
            words += text.substring(start, i).replace('\u2019', '\'')
            start = -1
        }
    }
    if (start >= 0) {
        words += text.substring(start).replace('\u2019', '\'')
    }
    return words
}

private val THINK_BLOCK_REGEX = Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL)

/**
 * Strips `<think>...</think>` blocks cleanly from a complete LLM response.
 */
fun stripThinkingTags(raw: String): String {
    var out = raw.replace(THINK_BLOCK_REGEX, "")
    val openIdx = out.indexOf("<think>")
    if (openIdx >= 0) {
        out = out.substring(0, openIdx)
    }
    return out.trim()
}

/**
 * Streaming filter that suppresses `<think>...</think>` reasoning blocks emitted by Qwen3 even when
 * tag characters arrive split across token chunks.
 */
class ThinkingTagFilter {
    private val pending = StringBuilder()
    private var insideThink = false
    private var leadingTrimmed = false

    fun push(chunk: String): String {
        if (chunk.isEmpty()) return ""
        pending.append(chunk)
        val emit = StringBuilder()
        while (pending.isNotEmpty()) {
            if (insideThink) {
                val closeIdx = pending.indexOf("</think>")
                if (closeIdx >= 0) {
                    pending.deleteRange(0, closeIdx + "</think>".length)
                    insideThink = false
                    continue
                }
                // Keep only the last 7 chars in case `</think>` spans the next chunk.
                if (pending.length > 7) {
                    pending.deleteRange(0, pending.length - 7)
                }
                break
            } else {
                val openIdx = pending.indexOf("<think>")
                if (openIdx >= 0) {
                    if (openIdx > 0) {
                        appendFiltered(emit, pending.substring(0, openIdx))
                    }
                    pending.deleteRange(0, openIdx + "<think>".length)
                    insideThink = true
                    continue
                }
                // Hold back a potential partial `<think>` prefix at the tail of `pending`.
                val partialLen = partialSuffixMatchLen(pending, "<think>")
                val safeLen = pending.length - partialLen
                if (safeLen > 0) {
                    appendFiltered(emit, pending.substring(0, safeLen))
                    pending.deleteRange(0, safeLen)
                }
                break
            }
        }
        return emit.toString()
    }

    fun finish(): String {
        if (insideThink || pending.isEmpty()) {
            pending.clear()
            return ""
        }
        val tail = pending.toString()
        pending.clear()
        val emit = StringBuilder()
        appendFiltered(emit, tail)
        return emit.toString()
    }

    private fun appendFiltered(out: StringBuilder, piece: String) {
        if (!leadingTrimmed) {
            val trimmed = piece.trimStart('\n', '\r')
            if (trimmed.isEmpty()) return
            leadingTrimmed = true
            out.append(trimmed)
        } else {
            out.append(piece)
        }
    }

    private fun partialSuffixMatchLen(buf: CharSequence, tag: String): Int {
        val maxCheck = minOf(buf.length, tag.length - 1)
        for (len in maxCheck downTo 1) {
            var matches = true
            for (i in 0 until len) {
                if (buf[buf.length - len + i] != tag[i]) {
                    matches = false
                    break
                }
            }
            if (matches) return len
        }
        return 0
    }
}

data class LocalAiPromptPair(
    val systemPrompt: String,
    val userPrompt: String,
)

fun buildTranslatePrompts(
    text: String,
    sourceLang: String,
    targetLang: String,
    preserveMarkdown: Boolean = true,
): LocalAiPromptPair {
    val normSrc = normalizeLocalAiLangCode(sourceLang)
    val normTgt = normalizeLocalAiLangCode(targetLang).takeIf { it != "auto" } ?: "en"
    val tgtName = localAiLanguageEnglishName(normTgt)
    val srcClause = if (normSrc == "auto") "the original language" else localAiLanguageEnglishName(normSrc)
    val formatRule = if (preserveMarkdown) {
        " Preserve line breaks, inline formatting markers (**bold**, *italic*, `code`, links), and technical identifiers."
    } else {
        ""
    }
    val system = "You are a precise, natural translator. Translate the user's text from $srcClause into idiomatic $tgtName.$formatRule Output ONLY the translated text with no explanation, quotes, or preamble."
    val user = "Translate into $tgtName:\n\n$text"
    return LocalAiPromptPair(system, user)
}

fun buildWritingAssistPrompts(
    text: String,
    action: WritingAssistAction,
    outputLangHint: String? = null,
): LocalAiPromptPair {
    val langRule = if (!outputLangHint.isNullOrBlank() && outputLangHint != "auto") {
        " Keep the response in ${localAiLanguageEnglishName(outputLangHint)}."
    } else {
        " Keep the exact same language as the input text."
    }
    val instruction = when (action) {
        WritingAssistAction.FIX_SPELLING_GRAMMAR ->
            "Fix spelling, grammar, punctuation, and agreement errors while preserving the author's tone, meaning, and formatting."
        WritingAssistAction.REWRITE_CONCISE ->
            "Rewrite the text to be noticeably more concise and direct while keeping every key fact and formatting."
        WritingAssistAction.REWRITE_CLEAR ->
            "Rewrite the text so it is clearer, easier to read, and better structured while preserving its meaning."
        WritingAssistAction.REWRITE_FORMAL ->
            "Rewrite the text in a polished, professional, formal tone while preserving all facts."
        WritingAssistAction.CLEAN_OCR ->
            "Clean up this pasted or OCR-extracted text: fix broken line wraps, OCR character typos, stray symbols, and irregular spacing without inventing content."
        WritingAssistAction.SUMMARIZE_KEY_POINTS ->
            "Summarize the note into a clear, concise list of key bullet points (using '- ' bullets). Highlight essential facts and takeaways."
        WritingAssistAction.STRUCTURE_MEETING_NOTES ->
            "Transform these rough meeting notes into structured meeting minutes using markdown headings: '## Summary', '## Key Points', '## Decisions', and '## Action Items' (using '- [ ] ' checkboxes for action items). Use the same language as the notes for headings too."
    }
    val system = "You are a helpful, accurate local writing assistant.$langRule $instruction Output ONLY the resulting text with no preamble or commentary."
    return LocalAiPromptPair(systemPrompt = system, userPrompt = text)
}

fun buildTaskExtractionPrompts(
    noteTitle: String,
    noteText: String,
    todayIso: String? = null,
): LocalAiPromptPair {
    val todayLine = if (!todayIso.isNullOrBlank()) "Today's date is $todayIso. " else ""
    val system = "You extract concrete, actionable tasks from a user's note. $todayLine" +
        "Return ONLY a JSON array of objects with keys: " +
        "\"title\" (short imperative task string in the note's language), " +
        "\"dueDate\" (optional ISO date YYYY-MM-DD or null), " +
        "\"priority\" (boolean, true only if urgent/important). " +
        "If there are no tasks, return []. No markdown fences or commentary."
    val user = buildString {
        if (noteTitle.isNotBlank()) appendLine("Note title: $noteTitle")
        appendLine("Note content:")
        append(noteText.take(4_500))
    }
    return LocalAiPromptPair(systemPrompt = system, userPrompt = user)
}

fun buildAutoOrgPrompts(
    text: String,
    currentTitle: String = "",
): LocalAiPromptPair {
    val system = "You help organize a captured note. In the exact same language as the note, suggest a concise title (max 7 words), a 1-2 sentence summary, and 2 to 5 short lowercase tags (no spaces, single word or hyphenated). " +
        "Return ONLY a JSON object: {\"title\":\"...\",\"summary\":\"...\",\"tags\":[\"tag1\",\"tag2\"]}. No commentary."
    val user = buildString {
        if (currentTitle.isNotBlank()) appendLine("Current title: $currentTitle")
        appendLine("Content:")
        append(text.take(3_500))
    }
    return LocalAiPromptPair(systemPrompt = system, userPrompt = user)
}

fun buildAskNotesRagPrompts(
    question: String,
    passages: List<RagPassage>,
): LocalAiPromptPair {
    val system = "You answer questions strictly based on the user's personal notes provided below. " +
        "Reply in the exact same language as the question. " +
        "Cite your sources inline using [1], [2], etc. matching the passage numbers. " +
        "Be concise, direct, and factual. If the provided notes do not contain the answer, clearly say so without inventing facts."
    val user = buildString {
        appendLine("Relevant passages from notes:")
        passages.forEach { p ->
            append("[${p.index}] ")
            append(p.noteTitle.ifBlank { "Untitled" })
            if (p.spaceName.isNotBlank()) append(" (${p.spaceName})")
            if (p.lineNumber != null) append(" — L${p.lineNumber}")
            appendLine(":")
            appendLine(p.snippet.take(650).trim())
            appendLine()
        }
        appendLine("Question: $question")
    }
    return LocalAiPromptPair(systemPrompt = system, userPrompt = user)
}

private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
private val BULLET_TASK_LINE = Regex("""^\s*(?:[-*•]\s*(?:\[[ xX]?\]\s*)?|\d+[.)]\s*)(.+)$""")

/**
 * Parses extracted agenda tasks from LLM output (JSON array preferred, with clean bullet fallback).
 */
fun parseExtractedAgendaTasks(raw: String): List<ExtractedAgendaTask> {
    val cleaned = stripThinkingTags(raw)
        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*```$"), "")
        .trim()

    val start = cleaned.indexOf('[')
    val end = cleaned.lastIndexOf(']')
    val looksLikeJsonArray = start >= 0 && end > start &&
        (cleaned.startsWith("[") || cleaned.substring(start, end + 1).contains('{'))
    if (looksLikeJsonArray) {
        val slice = cleaned.substring(start, end + 1)
        val parsed = runCatching {
            val arr: JsonArray = localAiJson.parseToJsonElement(slice).jsonArray
            arr.mapNotNull { el ->
                when (el) {
                    is JsonObject -> {
                        val title = el["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (title.isEmpty()) return@mapNotNull null
                        val due = (el["dueDate"] ?: el["due_date"] ?: el["dueDateIso"])
                            ?.jsonPrimitive?.contentOrNull?.trim()
                            ?.takeIf { ISO_DATE_REGEX.matches(it) }
                        val prio = el["priority"]?.jsonPrimitive?.booleanOrNull ?: false
                        ExtractedAgendaTask(title = title, dueDateIso = due, priority = prio, selected = true)
                    }
                    else -> {
                        val s = el.jsonPrimitive.contentOrNull?.trim().orEmpty()
                        if (s.isEmpty()) null else ExtractedAgendaTask(title = s)
                    }
                }
            }
        }.getOrNull()
        if (parsed != null) return deduplicateTasks(parsed)
    }

    // Fallback: parse bullet/checkbox lines if the model answered as plain list.
    val fallback = cleaned.lines().mapNotNull { line ->
        val m = BULLET_TASK_LINE.matchEntire(line) ?: return@mapNotNull null
        val title = m.groupValues[1].trim()
        if (title.length < 3) null else ExtractedAgendaTask(title = title)
    }
    return deduplicateTasks(fallback)
}

private fun deduplicateTasks(tasks: List<ExtractedAgendaTask>): List<ExtractedAgendaTask> {
    val seen = HashSet<String>()
    return tasks.filter { t -> seen.add(t.title.lowercase()) }
}

/**
 * Parses auto-organization JSON (or key:value fallback) into an [AutoOrgSuggestion].
 */
fun parseAutoOrgSuggestion(raw: String): AutoOrgSuggestion {
    val cleaned = stripThinkingTags(raw)
        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*```$"), "")
        .trim()

    val start = cleaned.indexOf('{')
    val end = cleaned.lastIndexOf('}')
    if (start >= 0 && end > start) {
        val slice = cleaned.substring(start, end + 1)
        val parsed = runCatching {
            val obj = localAiJson.parseToJsonElement(slice).jsonObject
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val tags = obj["tags"]?.jsonArray.orEmpty().mapNotNull { el ->
                sanitizeTag(el.jsonPrimitive.contentOrNull.orEmpty())
            }.distinct().take(6)
            AutoOrgSuggestion(title = title, summary = summary, tags = tags)
        }.getOrNull()
        if (parsed != null && !parsed.isEmpty) return parsed
    }

    // Fallback: extract "Title:", "Summary:", "Tags:" lines.
    var title = ""
    var summary = ""
    val tags = ArrayList<String>()
    for (line in cleaned.lines()) {
        val trimmed = line.trim()
        val lower = trimmed.lowercase()
        when {
            lower.startsWith("title:") || lower.startsWith("titre:") ->
                title = trimmed.substringAfter(':').trim().trim('"')
            lower.startsWith("summary:") || lower.startsWith("résumé:") || lower.startsWith("resume:") ->
                summary = trimmed.substringAfter(':').trim().trim('"')
            lower.startsWith("tags:") -> {
                trimmed.substringAfter(':').split(',', ';', ' ').forEach { tok ->
                    sanitizeTag(tok)?.let { tags += it }
                }
            }
        }
    }
    return AutoOrgSuggestion(title = title, summary = summary, tags = tags.distinct().take(6))
}

private fun sanitizeTag(raw: String): String? {
    val clean = raw.trim().trimStart('#').trim(',', ';', '"', '\'').lowercase()
        .replace(Regex("\\s+"), "-")
        .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
    return clean.takeIf { it.length in 2..32 }
}

private val CITATION_REGEX = Regex("""\[(\d{1,2})\]""")

/**
 * Extracts 1-based passage indices cited in a RAG answer (preserving order of first appearance).
 */
fun extractRagCitedIndices(answer: String, maxIndex: Int): List<Int> {
    if (maxIndex <= 0) return emptyList()
    val out = LinkedHashSet<Int>()
    for (m in CITATION_REGEX.findAll(answer)) {
        val idx = m.groupValues[1].toIntOrNull() ?: continue
        if (idx in 1..maxIndex) out += idx
    }
    return out.toList()
}
