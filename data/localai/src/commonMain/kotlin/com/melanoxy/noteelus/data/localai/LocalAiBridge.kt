package com.melanoxy.noteelus.data.localai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlin.concurrent.Volatile

/**
 * Shared local AI service decoupled from `:data:comictranslation`, exposing token-by-token
 * streaming (`Flow<String>`) for translation, writing assistance, note structuring, task
 * extraction, auto-organization, local Mini-RAG Q&A, universal OCR, and LaMa Magic Eraser.
 */
interface LocalAiService {
    val statusFlow: StateFlow<LocalAiStatus>

    fun streamGenerate(
        systemPrompt: String,
        userPrompt: String,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Flow<String> = flow {
        throw UnsupportedOperationException("Local AI desktop engine is not available")
    }

    fun detectLanguage(text: String): String = detectLanguageHeuristic(text)

    fun translateStream(
        text: String,
        sourceLang: String = "auto",
        targetLang: String = "fr",
        preserveMarkdown: Boolean = true,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Flow<String> {
        val prompts = buildTranslatePrompts(text, sourceLang, targetLang, preserveMarkdown)
        return streamGenerate(prompts.systemPrompt, prompts.userPrompt, options)
    }

    fun writingAssistStream(
        text: String,
        action: WritingAssistAction,
        outputLangHint: String? = null,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Flow<String> {
        val prompts = buildWritingAssistPrompts(text, action, outputLangHint)
        return streamGenerate(prompts.systemPrompt, prompts.userPrompt, options)
    }

    fun askNotesStream(
        question: String,
        passages: List<RagPassage>,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Flow<String> {
        val prompts = buildAskNotesRagPrompts(question, passages)
        return streamGenerate(prompts.systemPrompt, prompts.userPrompt, options)
    }

    suspend fun extractTasks(
        noteTitle: String,
        noteText: String,
        todayIso: String? = null,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Result<List<ExtractedAgendaTask>> = runCatching {
        val prompts = buildTaskExtractionPrompts(noteTitle, noteText, todayIso)
        val raw = collectStream(prompts.systemPrompt, prompts.userPrompt, options)
        parseExtractedAgendaTasks(raw)
    }

    suspend fun suggestOrganization(
        text: String,
        currentTitle: String = "",
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
    ): Result<AutoOrgSuggestion> = runCatching {
        val prompts = buildAutoOrgPrompts(text, currentTitle)
        val raw = collectStream(prompts.systemPrompt, prompts.userPrompt, options.copy(maxNewTokens = 220))
        parseAutoOrgSuggestion(raw)
    }

    suspend fun translateNoteeDocument(
        source: String,
        sourceLang: String = "auto",
        targetLang: String = "fr",
        bilingual: Boolean = false,
        options: LocalAiRequestOptions = LocalAiRequestOptions(),
        onProgress: (NoteeBlockTranslationProgress) -> Unit = {},
    ): Result<String> = runCatching {
        val segments = extractTranslatableNoteeSegments(source)
        if (segments.isEmpty()) return@runCatching source
        val translated = LinkedHashMap<Int, String>(segments.size)
        for ((idx, seg) in segments.withIndex()) {
            onProgress(
                NoteeBlockTranslationProgress(
                    completedBlocks = idx,
                    totalBlocks = segments.size,
                    currentPreview = seg.text.take(80),
                ),
            )
            val prompts = buildTranslatePrompts(
                text = seg.text,
                sourceLang = sourceLang,
                targetLang = targetLang,
                preserveMarkdown = true,
            )
            val maxToks = (seg.text.length / 2 + 96).coerceIn(128, options.maxNewTokens.coerceAtLeast(256))
            val resultText = collectStream(
                prompts.systemPrompt,
                prompts.userPrompt,
                options.copy(maxNewTokens = maxToks),
            ).trim()
            if (resultText.isNotEmpty()) {
                translated[seg.id] = resultText
            }
        }
        onProgress(NoteeBlockTranslationProgress(segments.size, segments.size))
        reassembleTranslatedNotee(source, segments, translated, bilingual)
    }

    suspend fun extractTextFromImage(
        imageBytes: ByteArray,
        languageHint: String = "auto",
    ): Result<String> = Result.failure(UnsupportedOperationException("Local OCR engine is not available"))

    suspend fun inpaintImage(
        imageBytes: ByteArray,
        strokes: List<InpaintBrushStroke>,
    ): Result<ByteArray> = Result.failure(UnsupportedOperationException("Local LaMa inpainting engine is not available"))

    private suspend fun collectStream(
        systemPrompt: String,
        userPrompt: String,
        options: LocalAiRequestOptions,
    ): String {
        val sb = StringBuilder()
        streamGenerate(systemPrompt, userPrompt, options).collect { chunk -> sb.append(chunk) }
        return stripThinkingTags(sb.toString())
    }
}

object NoOpLocalAiService : LocalAiService {
    private val emptyStatus = MutableStateFlow(LocalAiStatus())
    override val statusFlow: StateFlow<LocalAiStatus> = emptyStatus.asStateFlow()
}

/**
 * KMP singleton bridge allowing `:feature:shell`, `:feature:editor`, `:feature:capture`,
 * `:feature:tiny`, and `:feature:settings` to invoke shared local AI capabilities cleanly without
 * depending on Desktop ONNX Runtime or Ktor client implementations.
 */
object LocalAiBridge {
    private val _status = MutableStateFlow(LocalAiStatus())
    val statusFlow: StateFlow<LocalAiStatus> = _status.asStateFlow()

    @Volatile
    var service: LocalAiService = NoOpLocalAiService
        private set

    @Volatile
    var onRequestInstallModels: (() -> Unit)? = null
        private set

    @Volatile
    var onCancelInstallModels: (() -> Unit)? = null
        private set

    fun attach(
        service: LocalAiService,
        initialStatus: LocalAiStatus = service.statusFlow.value,
        onRequestInstallModels: (() -> Unit)? = null,
        onCancelInstallModels: (() -> Unit)? = null,
    ) {
        this.service = service
        this.onRequestInstallModels = onRequestInstallModels
        this.onCancelInstallModels = onCancelInstallModels
        _status.value = initialStatus
    }

    fun updateStatus(status: LocalAiStatus) {
        _status.value = status
    }

    fun requestInstallModels() {
        onRequestInstallModels?.invoke()
    }

    fun cancelInstallModels() {
        onCancelInstallModels?.invoke()
    }

    fun detach() {
        service = NoOpLocalAiService
        onRequestInstallModels = null
        onCancelInstallModels = null
        _status.value = LocalAiStatus()
    }
}
