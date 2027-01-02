package com.melanoxy.noteelus.feature.shell.localai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.icons.LocalAiSparklesIcon
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.local_ai_ask_notes_button
import com.melanoxy.noteelus.core.resources.local_ai_ask_notes_no_sources
import com.melanoxy.noteelus.core.resources.local_ai_ask_notes_searching
import com.melanoxy.noteelus.core.resources.local_ai_ask_notes_sources
import com.melanoxy.noteelus.core.resources.local_ai_ask_notes_title
import com.melanoxy.noteelus.core.resources.local_ai_copy_action
import com.melanoxy.noteelus.core.resources.local_ai_stop_action
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.RagPassage
import com.melanoxy.noteelus.data.localai.extractRagCitedIndices
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchDocument
import com.melanoxy.noteelus.data.search.DeepSearchOccurrence
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Builds up to [maxPassages] rich, deduplicated note passages combining EmbeddingGemma semantic
 * hits and lexical deep-search occurrences so Qwen3-1.7B has real context to ground its answer.
 */
fun buildRagPassagesForQuestion(
    corpus: DeepSearchCorpus,
    scope: DeepSearchScope,
    noteUuidByNoteId: Map<Long, String>,
    semanticHits: List<SemanticSearchHit>,
    lexicalResults: DeepSearchResults,
    maxPassages: Int = 5,
    query: String = "",
): Pair<List<RagPassage>, Boolean> {
    val docsByNoteId = corpus.documents
        .filter { scope == DeepSearchScope.ALL_SPACES || it.isActiveSpace }
        .associateBy { it.noteId }
    val docsByUuid = HashMap<String, DeepSearchDocument>(docsByNoteId.size)
    for ((noteId, doc) in docsByNoteId) {
        val uuid = noteUuidByNoteId[noteId]
        if (!uuid.isNullOrBlank()) docsByUuid[uuid] = doc
    }

    val passages = ArrayList<RagPassage>(maxPassages)
    val seenKeys = HashSet<String>()
    var touchesSealed = false

    fun appendPassage(doc: DeepSearchDocument, lineNumber: Int?, fallbackSnippet: String?, score: Float) {
        if (passages.size >= maxPassages) return
        val key = "${doc.noteId}:${(lineNumber ?: 0) / 6}"
        if (!seenKeys.add(key)) return
        val window = extractLineWindow(doc.content, lineNumber, fallbackSnippet)
        if (window.isBlank()) return
        if (doc.isUnlockedEncrypted) touchesSealed = true
        val uuid = noteUuidByNoteId[doc.noteId].orEmpty()
        passages += RagPassage(
            index = passages.size + 1,
            noteId = doc.noteId,
            noteUuid = uuid,
            noteTitle = doc.title,
            noteIcon = doc.icon,
            spaceId = doc.spaceId,
            spaceName = doc.spaceName,
            lineNumber = lineNumber,
            snippet = window,
            score = score,
        )
    }

    // 1. Prioritize EmbeddingGemma semantic search hits (best for natural-language questions).
    for (hit in semanticHits.sortedByDescending { it.score }) {
        if (passages.size >= maxPassages) break
        val doc = docsByUuid[hit.ownerUuid] ?: continue
        appendPassage(doc, hit.lineNumber, hit.snippet, hit.score)
    }

    // 2. Supplement with lexical DeepSearch occurrences.
    for (group in lexicalResults.groups) {
        for (occ in group.occurrences) {
            if (passages.size >= maxPassages) break
            if (occ.kind != DeepSearchResultKind.NOTE) continue
            val doc = docsByNoteId[occ.noteId] ?: continue
            appendPassage(doc, occ.lineNumber, occ.snippet, 0.5f)
        }
    }

    // 3. Tokenized keyword-overlap fallback for natural-language questions when EmbeddingGemma
    //    is disabled/unindexed and exact-phrase lexical search found fewer than maxPassages.
    if (passages.size < maxPassages && query.isNotBlank() && docsByNoteId.isNotEmpty()) {
        val tokens = extractRagQueryTokens(query)
        if (tokens.isNotEmpty()) {
            data class ScoredDocLine(val doc: DeepSearchDocument, val lineNumber: Int, val score: Float)
            val candidates = ArrayList<ScoredDocLine>()
            for (doc in docsByNoteId.values) {
                val titleLower = doc.title.lowercase()
                val titleHits = tokens.count { titleLower.contains(it) }
                val lines = doc.content.lines()
                var bestLineIdx = 0
                var bestLineHits = 0
                val docMatchedTokens = HashSet<String>()
                for (tok in tokens) {
                    if (titleLower.contains(tok)) docMatchedTokens += tok
                }
                for (i in lines.indices) {
                    val lowerLine = lines[i].lowercase()
                    var hits = 0
                    for (tok in tokens) {
                        if (lowerLine.contains(tok)) {
                            hits++
                            docMatchedTokens += tok
                        }
                    }
                    if (hits > bestLineHits) {
                        bestLineHits = hits
                        bestLineIdx = i
                    }
                }
                val totalMatched = docMatchedTokens.size
                if (totalMatched > 0) {
                    val score = (totalMatched.toFloat() / tokens.size.toFloat()) * 0.6f +
                        (titleHits * 0.15f) + (bestLineHits * 0.08f)
                    candidates += ScoredDocLine(doc, bestLineIdx + 1, score)
                }
            }
            for (cand in candidates.sortedByDescending { it.score }) {
                if (passages.size >= maxPassages) break
                appendPassage(cand.doc, cand.lineNumber, null, cand.score)
            }
        }
    }

    return passages to touchesSealed
}

private val RAG_STOPWORDS = setOf(
    "the", "and", "for", "that", "this", "with", "from", "what", "when", "where", "which", "who",
    "how", "are", "was", "were", "have", "has", "had", "does", "did", "about", "into", "your",
    "les", "des", "une", "dans", "pour", "avec", "sur", "que", "qui", "est", "sont", "quel",
    "quelle", "quels", "quelles", "comment", "quand", "pourquoi", "mes", "mon", "nos", "notre",
    "pas", "plus", "tout", "tous", "cette", "cet", "ces", "par", "aux", "mais",
)

private fun extractRagQueryTokens(query: String): List<String> {
    val out = LinkedHashSet<String>()
    val lower = query.lowercase()
    var start = -1
    fun flush(end: Int) {
        if (start >= 0) {
            val tok = lower.substring(start, end)
            if (tok.length >= 3 && tok !in RAG_STOPWORDS) out += tok
            start = -1
        }
    }
    for (i in lower.indices) {
        val ch = lower[i]
        if (ch.isLetterOrDigit()) {
            if (start < 0) start = i
        } else {
            flush(i)
        }
    }
    flush(lower.length)
    return out.toList()
}

private fun extractLineWindow(
    content: String,
    lineNumber: Int?,
    fallbackSnippet: String?,
): String {
    if (content.isBlank()) return fallbackSnippet.orEmpty().trim()
    val lines = content.lines()
    if (lines.isEmpty()) return fallbackSnippet.orEmpty().trim()
    val center = ((lineNumber ?: 1) - 1).coerceIn(0, lines.lastIndex)
    val start = (center - 3).coerceAtLeast(0)
    val end = (center + 5).coerceAtMost(lines.lastIndex)
    val joined = lines.subList(start, end + 1).joinToString("\n").trim()
    return if (joined.length >= 24) joined.take(620) else content.trim().take(620)
}

/**
 * Local Mini-RAG "Ask my notes" strip embedded inside the Quick Search (`⌘P`) palette.
 * Chains EmbeddingGemma retrieval + Qwen3-1.7B streaming synthesis with clickable note source chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskNotesRagCard(
    query: String,
    scope: DeepSearchScope,
    corpus: DeepSearchCorpus,
    noteUuidByNoteId: Map<Long, String>,
    lexicalResults: DeepSearchResults,
    onOpenPassage: (RagPassage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trimmed = query.trim()
    if (trimmed.length < 3) return

    val status by LocalAiBridge.statusFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var expanded by remember(trimmed) { mutableStateOf(false) }
    var hasExecuted by remember(trimmed) { mutableStateOf(false) }
    var isSearching by remember(trimmed) { mutableStateOf(false) }
    var isGenerating by remember(trimmed) { mutableStateOf(false) }
    var answer by remember(trimmed) { mutableStateOf("") }
    var passages by remember(trimmed) { mutableStateOf<List<RagPassage>>(emptyList()) }
    var errorMsg by remember(trimmed) { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun startAsk() {
        expanded = true
        if (!status.isLlmReady) return
        hasExecuted = true
        activeJob?.cancel()
        answer = ""
        errorMsg = null
        passages = emptyList()
        isSearching = true
        isGenerating = false
        activeJob = coroutineScope.launch {
            try {
                val semHits = runCatching {
                    SemanticSearchBridge.searchNotesAndFiles(
                        query = trimmed,
                        scope = scope,
                        corpus = corpus,
                        noteUuidByNoteId = noteUuidByNoteId,
                        limit = 10,
                    )
                }.getOrDefault(emptyList())

                val (builtPassages, touchesSealed) = buildRagPassagesForQuestion(
                    corpus = corpus,
                    scope = scope,
                    noteUuidByNoteId = noteUuidByNoteId,
                    semanticHits = semHits,
                    lexicalResults = lexicalResults,
                    maxPassages = 5,
                    query = trimmed,
                )
                passages = builtPassages
                isSearching = false
                if (builtPassages.isEmpty()) return@launch

                isGenerating = true
                LocalAiBridge.service.askNotesStream(
                    question = trimmed,
                    passages = builtPassages,
                    options = LocalAiRequestOptions(
                        isSealedContext = touchesSealed,
                        maxNewTokens = 440,
                    ),
                ).collect { chunk ->
                    answer += chunk
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                errorMsg = t.message ?: "Local RAG failed"
            } finally {
                isSearching = false
                isGenerating = false
            }
        }
    }

    LaunchedEffect(trimmed) {
        activeJob?.cancel()
        activeJob = null
    }
    // Auto-run once models finish downloading if the user already expanded the card.
    LaunchedEffect(expanded, status.isLlmReady, hasExecuted) {
        if (expanded && status.isLlmReady && !hasExecuted && !isSearching && !isGenerating) {
            startAsk()
        }
    }
    DisposableEffect(Unit) {
        onDispose { activeJob?.cancel() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!expanded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { startAsk() },
                shape = RoundedCornerShape(8.dp),
                color = Notee.colors.accent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Notee.colors.accent.copy(alpha = 0.28f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = LocalAiSparklesIcon,
                        contentDescription = null,
                        tint = Notee.colors.accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(Res.string.local_ai_ask_notes_button),
                        style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                    )
                    Text(
                        text = "« $trimmed »",
                        style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Notee.colors.insetBg,
                border = BorderStroke(1.dp, Notee.colors.accent.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = LocalAiSparklesIcon,
                                contentDescription = null,
                                tint = Notee.colors.accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(Res.string.local_ai_ask_notes_title),
                                style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.textDefault),
                            )
                            if (isSearching || isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.8.dp,
                                    color = Notee.colors.accent,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isGenerating || isSearching) {
                                TextButton(
                                    onClick = {
                                        activeJob?.cancel()
                                        isSearching = false
                                        isGenerating = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.local_ai_stop_action),
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textMuted),
                                    )
                                }
                            } else if (answer.isNotBlank()) {
                                TextButton(
                                    onClick = { clipboard.setText(AnnotatedString(answer)) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.local_ai_copy_action),
                                        style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.accent),
                                    )
                                }
                            }
                        }
                    }

                    if (!status.isLlmReady) {
                        LocalAiSetupBanner(status = status)
                    } else if (isSearching) {
                        Text(
                            text = stringResource(Res.string.local_ai_ask_notes_searching),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                    } else if (errorMsg != null) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.error),
                        )
                    } else if (passages.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.local_ai_ask_notes_no_sources),
                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.textMuted),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = answer.ifBlank { "…" },
                                    style = NoteeStyle().copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = Notee.colors.textDefault),
                                )
                            }
                        }

                        // Clickable cited source chips
                        val citedIndices = remember(answer, passages.size) {
                            extractRagCitedIndices(answer, passages.size).toSet()
                        }
                        val orderedSources = remember(passages, citedIndices) {
                            if (citedIndices.isEmpty()) passages
                            else passages.sortedByDescending { it.index in citedIndices }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(Res.string.local_ai_ask_notes_sources),
                                style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Notee.colors.textMuted),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                orderedSources.forEach { src ->
                                    val isCited = src.index in citedIndices
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable(role = Role.Button) { onOpenPassage(src) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isCited) Notee.colors.accent.copy(alpha = 0.14f) else Notee.colors.cardBg,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCited) Notee.colors.accent.copy(alpha = 0.5f) else Notee.colors.dividerSoft,
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = "[${src.index}]",
                                                style = NoteeStyle().copy(
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Notee.colors.accent,
                                                ),
                                            )
                                            Icon(
                                                imageVector = noteIconVector(src.noteIcon),
                                                contentDescription = null,
                                                tint = Notee.colors.icon,
                                                modifier = Modifier.size(12.dp),
                                            )
                                            Text(
                                                text = src.noteTitle.ifBlank { "Note" },
                                                style = NoteeStyle().copy(fontSize = 11.5.sp, color = Notee.colors.textDefault),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
