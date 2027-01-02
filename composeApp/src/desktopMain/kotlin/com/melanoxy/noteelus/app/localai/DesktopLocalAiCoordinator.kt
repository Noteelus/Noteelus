package com.melanoxy.noteelus.app.localai

import com.melanoxy.noteelus.app.comictranslation.DesktopComicTranslationCoordinator
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationEngineKind
import com.melanoxy.noteelus.data.comictranslation.ComicTranslationPackState
import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import com.melanoxy.noteelus.data.localai.LocalAiBackendKind
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.data.localai.LocalAiRequestOptions
import com.melanoxy.noteelus.data.localai.LocalAiService
import com.melanoxy.noteelus.data.localai.LocalAiStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Desktop Local AI coordinator bridging `:data:localai` to the shared Qwen3-1.7B ONNX, LaMa,
 * PP-OCRv5 / Manga-OCR / Apple Vision, and optional local LLM server engines already hosted by
 * [DesktopComicTranslationCoordinator] — zero duplicate ONNX sessions or model downloads.
 */
class DesktopLocalAiCoordinator(
    private val comicCoordinator: DesktopComicTranslationCoordinator,
    private val scope: CoroutineScope,
) : LocalAiService {

    private val _status = MutableStateFlow(LocalAiStatus(isDesktopSupported = true))
    override val statusFlow: StateFlow<LocalAiStatus> = _status.asStateFlow()

    private var statusJob: Job? = null

    fun start() {
        if (!comicCoordinator.isEnabledEnvironment()) return
        val initial = computeStatus()
        _status.value = initial
        LocalAiBridge.attach(
            service = this,
            initialStatus = initial,
            onRequestInstallModels = { comicCoordinator.installBaseBundle() },
            onCancelInstallModels = { comicCoordinator.cancelBaseBundle() },
        )
        statusJob?.cancel()
        statusJob = scope.launch {
            comicCoordinator.settingsFlow.collect {
                val next = computeStatus()
                _status.value = next
                LocalAiBridge.updateStatus(next)
            }
        }
    }

    fun stop() {
        statusJob?.cancel()
        statusJob = null
        LocalAiBridge.detach()
    }

    private fun computeStatus(): LocalAiStatus {
        val snap = comicCoordinator.settingsFlow.value
        val cfg = snap.config
        val pipeline = comicCoordinator.pipeline
        val qwenReady = pipeline.qwenTranslator.isReady()
        val lamaReady = pipeline.lama.isReady()
        val ocrReady = pipeline.ocr.isUniversalOcrReady()
        val localServerReady = cfg.engineKind == ComicTranslationEngineKind.LOCAL_LLM &&
            cfg.localLlmModel.isNotBlank() &&
            cfg.localLlmEndpoint.isNotBlank()

        val (backend, label) = when {
            localServerReady -> LocalAiBackendKind.LOCAL_LLM_SERVER to cfg.localLlmModel
            qwenReady -> LocalAiBackendKind.ONNX_QWEN3 to "Qwen3-1.7B (ONNX)"
            else -> LocalAiBackendKind.NONE to ""
        }

        val bundle = snap.baseBundleState
        val downloading = bundle is ComicTranslationPackState.Downloading
        val progress = if (bundle is ComicTranslationPackState.Downloading && bundle.totalBytes > 0L) {
            (bundle.downloadedBytes.toFloat() / bundle.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val err = (bundle as? ComicTranslationPackState.Error)?.message

        return LocalAiStatus(
            isDesktopSupported = true,
            isLlmReady = qwenReady || localServerReady,
            isLamaReady = lamaReady,
            isOcrReady = ocrReady,
            isBaseBundleDownloading = downloading,
            downloadProgress = progress,
            backend = backend,
            backendLabel = label,
            error = err,
        )
    }

    override fun streamGenerate(
        systemPrompt: String,
        userPrompt: String,
        options: LocalAiRequestOptions,
    ): Flow<String> {
        val cfg = comicCoordinator.settingsFlow.value.config
        val pipeline = comicCoordinator.pipeline

        val canUseLocalServer = cfg.engineKind == ComicTranslationEngineKind.LOCAL_LLM &&
            cfg.localLlmModel.isNotBlank() &&
            cfg.localLlmEndpoint.isNotBlank() &&
            (!options.isSealedContext || cfg.allowLlmForSealedComics)

        if (canUseLocalServer) {
            // Sealed containers strictly enforce loopback-only endpoints.
            val allowNonLoopback = cfg.allowNonLoopbackLlm && !options.isSealedContext
            return pipeline.llmClient.chatCompletionStream(
                endpoint = cfg.localLlmEndpoint,
                model = cfg.localLlmModel,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                allowNonLoopback = allowNonLoopback,
                maxTokens = options.maxNewTokens,
            )
        }

        if (pipeline.qwenTranslator.isReady()) {
            return pipeline.qwenTranslator.generateStream(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxNewTokens = options.maxNewTokens,
            )
        }

        return kotlinx.coroutines.flow.flow {
            throw IllegalStateException("Local AI model (Qwen3-1.7B) is not installed yet.")
        }
    }

    override suspend fun extractTextFromImage(
        imageBytes: ByteArray,
        languageHint: String,
    ): Result<String> = runCatching {
        comicCoordinator.pipeline.ocr.recognizeImageBytes(imageBytes, languageHint)
    }

    override suspend fun inpaintImage(
        imageBytes: ByteArray,
        strokes: List<InpaintBrushStroke>,
    ): Result<ByteArray> = runCatching {
        comicCoordinator.pipeline.lama.inpaintImageWithStrokes(imageBytes, strokes)
    }
}
