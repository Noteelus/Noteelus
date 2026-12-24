package com.melanoxy.noteelus.data.search.semantic

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.atomic.AtomicInteger

private const val TEXT_IDLE_UNLOAD_MILLIS = 5L * 60 * 1000L
private const val MEDIA_ENCODER_IDLE_UNLOAD_MILLIS = 20L * 1000L
private const val CLOSE_TIMEOUT_MILLIS = 2_000L
private const val BACKBONE_HIDDEN_DIM = 512L

/**
 * Thread-safe lazy ONNX Runtime inference engine for EmbeddingGemma 2 (`q4` modular packs).
 *
 * Key concurrency & latency properties:
 * - Separate mutexes for `textSession`, `visionSession`, and `audioSession` (never nested) so
 *   heavy vision/audio encoding (0.6–2.2 s) NEVER blocks interactive text search queries (~20 ms).
 * - Interactive query priority counter (`pendingInteractiveQueries`) so background indexing yields
 *   before entering the text backbone whenever a user search query is queued.
 * - Uses higher intra-op thread parallelism + CPU arena for media encoders (~35% faster vision),
 *   and explicitly releases heavy media encoders right after indexing bursts ([unloadMediaEncoders]).
 * - Unloads the text backbone after [TEXT_IDLE_UNLOAD_MILLIS] (5 min) of inactivity so resting RAM
 *   returns to 0 MB, while `Gemma4BpeTokenizer` uses a binary cache (`tokenizer.json.nbt`) to keep
 *   cold-start wake-up fast.
 */
class OnnxEmbeddingGemmaEngine(
    private val modelDirProvider: () -> File?,
    private val visionAllowedProvider: () -> Boolean,
    private val audioAllowedProvider: () -> Boolean,
    private val scope: CoroutineScope,
    private val onWarmStateChanged: (Boolean) -> Unit = {},
    private val textIdleUnloadMillis: Long = TEXT_IDLE_UNLOAD_MILLIS,
    private val mediaIdleUnloadMillis: Long = MEDIA_ENCODER_IDLE_UNLOAD_MILLIS,
) : AutoCloseable {

    private val textMutex = Mutex()
    private val visionMutex = Mutex()
    private val audioMutex = Mutex()
    private val pendingInteractiveQueries = AtomicInteger(0)

    private var textIdleJob: Job? = null
    private var visionIdleJob: Job? = null
    private var audioIdleJob: Job? = null

    @Volatile
    private var loadedTextDirPath: String? = null
    private var loadedVisionDirPath: String? = null
    private var loadedAudioDirPath: String? = null

    @Volatile
    private var textSession: OrtSession? = null
    private var visionSession: OrtSession? = null
    private var audioSession: OrtSession? = null
    private var tokenizer: Gemma4BpeTokenizer? = null

    // The runs under way, each until it has ended; also the lock of [isClosed]
    private val runs = mutableSetOf<OrtSession.RunOptions>()

    @Volatile
    private var isClosed = false

    val isWarm: Boolean get() = textSession != null

    suspend fun embedQuery(
        query: String,
        task: SemanticQueryTask = SemanticTextChunker.detectQueryTask(query),
    ): FloatArray {
        pendingInteractiveQueries.incrementAndGet()
        return try {
            embedTextFormatted(SemanticTextChunker.formatQuery(query, task), interactive = true)
        } finally {
            pendingInteractiveQueries.decrementAndGet()
        }
    }

    suspend fun embedDocument(
        title: String?,
        content: String,
        pathContext: String? = null,
    ): FloatArray =
        embedTextFormatted(SemanticTextChunker.formatDocument(title, content, pathContext), interactive = false)

    suspend fun embedTextFormatted(
        formattedText: String,
        interactive: Boolean = false,
    ): FloatArray = withContext(Dispatchers.Default) {
        if (!interactive) yieldIfInteractiveQueryWaiting()
        textMutex.withLock {
            val ortEnv = OrtEnvironment.getEnvironment()
            val dir = ensureTextLoadedLocked(ortEnv)
            val tok = requireNotNull(tokenizer)
            val ids = tok.encode(formattedText, addBos = true, addEos = true, maxLength = Gemma4BpeTokenizer.DEFAULT_MAX_TOKENS)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = ortEnv,
                inputIds = ids,
                imageFeatures = null,
                videoFeatures = null,
                audioFeatures = null,
            ).also {
                loadedTextDirPath = dir.absolutePath
                touchTextIdleTimer()
            }
        }
    }

    suspend fun embedImage(
        encodedImageBytes: ByteArray,
        title: String? = null,
        maxSoftTokens: Int = Gemma4ImagePreprocessor.DEFAULT_IMAGE_MAX_SOFT_TOKENS,
    ): FloatArray = withContext(Dispatchers.Default) {
        val ortEnv = OrtEnvironment.getEnvironment()
        val prep = Gemma4ImagePreprocessor.preprocessEncodedImage(
            encodedBytes = encodedImageBytes,
            maxSoftTokens = maxSoftTokens,
        )
        val imageFeatures = visionMutex.withLock {
            val vSession = ensureVisionLoadedLocked(ortEnv)
            runVisionSession(vSession, ortEnv, prep).also {
                touchVisionIdleTimer()
            }
        }
        val softCount = prep.softTokensPerImage.sum()
        yieldIfInteractiveQueryWaiting()
        textMutex.withLock {
            ensureTextLoadedLocked(ortEnv)
            val tok = requireNotNull(tokenizer)
            val ids = tok.encodeImageDocument(softCount, title = title)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = ortEnv,
                inputIds = ids,
                imageFeatures = imageFeatures,
                videoFeatures = null,
                audioFeatures = null,
            ).also {
                touchTextIdleTimer()
            }
        }
    }

    suspend fun embedVideoFrames(
        frames: List<DecodedRgbImage>,
        title: String? = null,
    ): FloatArray = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "Video frames list must not be empty" }
        val ortEnv = OrtEnvironment.getEnvironment()
        val sampled = Gemma4ImagePreprocessor.sampleUniformFrames(frames)
        val prep = Gemma4ImagePreprocessor.preprocessRgbImages(
            images = sampled,
            maxSoftTokens = Gemma4ImagePreprocessor.DEFAULT_VIDEO_MAX_SOFT_TOKENS,
        )
        val videoFeatures = visionMutex.withLock {
            val vSession = ensureVisionLoadedLocked(ortEnv)
            runVisionSession(vSession, ortEnv, prep).also {
                touchVisionIdleTimer()
            }
        }
        val perFrameSoft = prep.softTokensPerImage.firstOrNull()
            ?: error("No soft tokens produced for video")
        yieldIfInteractiveQueryWaiting()
        textMutex.withLock {
            ensureTextLoadedLocked(ortEnv)
            val tok = requireNotNull(tokenizer)
            val ids = tok.encodeVideoDocument(sampled.size, perFrameSoft, title = title)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = ortEnv,
                inputIds = ids,
                imageFeatures = null,
                videoFeatures = videoFeatures,
                audioFeatures = null,
            ).also {
                touchTextIdleTimer()
            }
        }
    }

    suspend fun embedAudio(
        audioBytes: ByteArray,
        extension: String,
        allowTempFile: Boolean = true,
        title: String? = null,
    ): FloatArray? =
        embedAudioWindows(
            audioBytes = audioBytes,
            extension = extension,
            allowTempFile = allowTempFile,
            sourceFile = null,
            maxWindows = 1,
            title = title,
        ).firstOrNull()

    suspend fun embedAudioWindows(
        audioBytes: ByteArray,
        extension: String,
        allowTempFile: Boolean = true,
        sourceFile: File? = null,
        randomAccessSource: RandomAccessByteSource? = null,
        maxWindows: Int = Gemma4AudioPreprocessor.MAX_AUDIO_WINDOWS,
        title: String? = null,
    ): List<FloatArray> = withContext(Dispatchers.Default) {
        val maxDurationSeconds = (maxWindows * (Gemma4AudioPreprocessor.MAX_SAMPLES / Gemma4AudioPreprocessor.SAMPLING_RATE)) + 1
        val waveform = Gemma4AudioPreprocessor.decodeTo16kMono(
            audioBytes = audioBytes,
            extension = extension,
            allowTempFile = allowTempFile,
            sourceFile = sourceFile,
            randomAccessSource = randomAccessSource,
            maxDurationSeconds = maxDurationSeconds,
        ) ?: return@withContext emptyList()
        val windows = Gemma4AudioPreprocessor.extractFeatureWindows(waveform, maxWindows = maxWindows)
        if (windows.isEmpty()) return@withContext emptyList()

        val ortEnv = OrtEnvironment.getEnvironment()
        val out = ArrayList<FloatArray>(windows.size)
        for (prep in windows) {
            val audioFeatures = audioMutex.withLock {
                val aSession = ensureAudioLoadedLocked(ortEnv)
                runAudioSession(aSession, ortEnv, prep).also {
                    touchAudioIdleTimer()
                }
            }
            yieldIfInteractiveQueryWaiting()
            out += textMutex.withLock {
                ensureTextLoadedLocked(ortEnv)
                val tok = requireNotNull(tokenizer)
                val ids = tok.encodeAudioDocument(prep.numSoftTokens, title = title)
                runTextSession(
                    session = requireNotNull(textSession),
                    ortEnv = ortEnv,
                    inputIds = ids,
                    imageFeatures = null,
                    videoFeatures = null,
                    audioFeatures = audioFeatures,
                ).also {
                    touchTextIdleTimer()
                }
            }
        }
        out
    }

    private suspend fun yieldIfInteractiveQueryWaiting() {
        var waited = 0
        while (pendingInteractiveQueries.get() > 0 && waited < 40) {
            delay(10L)
            waited++
        }
    }

    suspend fun unload() {
        unloadVision()
        unloadAudio()
        textMutex.withLock {
            unloadTextLocked()
        }
    }

    suspend fun unloadVision() {
        visionMutex.withLock {
            unloadVisionLocked()
        }
    }

    suspend fun unloadAudio() {
        audioMutex.withLock {
            unloadAudioLocked()
        }
    }

    /**
     * Releases heavy multimodal encoder sessions (Vision/Audio) while keeping the text backbone warm.
     */
    suspend fun unloadMediaEncoders() {
        unloadVision()
        unloadAudio()
    }

    /**
     * For good, when the app quits. A session freed under its run is a native crash, which takes the
     * app down with what it is still saving: the runs are told to end, which takes them a few
     * milliseconds, then the sessions are freed. A model being loaded cannot be told: past
     * [CLOSE_TIMEOUT_MILLIS] its session is left to the end of the process.
     */
    override fun close() {
        synchronized(runs) {
            isClosed = true
            runs.forEach { runCatching { it.setTerminate(true) } }
        }
        runBlocking { withTimeoutOrNull(CLOSE_TIMEOUT_MILLIS) { unload() } }
    }

    // Every run goes through here, for [close] to be able to end it. Ended so, it is cancelled and
    // not failed: nothing is said or kept of it as an error of that file
    private fun OrtSession.runUnlessClosed(inputs: Map<String, OnnxTensor>): OrtSession.Result =
        OrtSession.RunOptions().use { options ->
            synchronized(runs) {
                checkNotClosed()
                runs += options
            }
            try {
                run(inputs, options)
            } catch (error: OrtException) {
                checkNotClosed()
                throw error
            } finally {
                synchronized(runs) { runs -= options }
            }
        }

    private fun checkNotClosed() {
        if (isClosed) throw CancellationException("The semantic engine is closed")
    }

    private fun unloadTextLocked() {
        textIdleJob?.cancel()
        textIdleJob = null
        runCatching { textSession?.close() }
        textSession = null
        tokenizer = null
        loadedTextDirPath = null
        onWarmStateChanged(false)
    }

    private fun unloadVisionLocked() {
        visionIdleJob?.cancel()
        visionIdleJob = null
        runCatching { visionSession?.close() }
        visionSession = null
        loadedVisionDirPath = null
    }

    private fun unloadAudioLocked() {
        audioIdleJob?.cancel()
        audioIdleJob = null
        runCatching { audioSession?.close() }
        audioSession = null
        loadedAudioDirPath = null
    }

    private fun ensureTextLoadedLocked(ortEnv: OrtEnvironment): File {
        val dir = modelDirProvider() ?: error("Semantic model is not installed")
        if (loadedTextDirPath != null && loadedTextDirPath != dir.absolutePath) {
            unloadTextLocked()
        }
        if (tokenizer == null) {
            val tokFile = File(dir, "tokenizer.json")
            require(tokFile.isFile) { "Missing tokenizer.json in ${dir.absolutePath}" }
            tokenizer = Gemma4BpeTokenizer.fromFile(tokFile)
        }
        if (textSession == null) {
            val modelFile = File(dir, "onnx/model_q4.onnx")
            require(modelFile.isFile) { "Missing onnx/model_q4.onnx in ${dir.absolutePath}" }
            val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 6)
            textSession = createCpuSession(ortEnv, modelFile, threads = threads, enableCpuArena = true)
            loadedTextDirPath = dir.absolutePath
            onWarmStateChanged(true)
        }
        return dir
    }

    private fun ensureVisionLoadedLocked(ortEnv: OrtEnvironment): OrtSession {
        check(visionAllowedProvider()) { "Vision semantic pack is disabled or not installed" }
        val dir = modelDirProvider() ?: error("Semantic model is not installed")
        if (loadedVisionDirPath != null && loadedVisionDirPath != dir.absolutePath) {
            unloadVisionLocked()
        }
        visionSession?.let { return it }
        val modelFile = File(dir, "onnx/vision_encoder_q4.onnx")
        require(modelFile.isFile) { "Missing onnx/vision_encoder_q4.onnx" }
        val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 8)
        return createCpuSession(ortEnv, modelFile, threads = threads, enableCpuArena = true).also {
            visionSession = it
            loadedVisionDirPath = dir.absolutePath
        }
    }

    private fun ensureAudioLoadedLocked(ortEnv: OrtEnvironment): OrtSession {
        check(audioAllowedProvider()) { "Audio semantic pack is disabled or not installed" }
        val dir = modelDirProvider() ?: error("Semantic model is not installed")
        if (loadedAudioDirPath != null && loadedAudioDirPath != dir.absolutePath) {
            unloadAudioLocked()
        }
        audioSession?.let { return it }
        val modelFile = File(dir, "onnx/audio_encoder_q4.onnx")
        require(modelFile.isFile) { "Missing onnx/audio_encoder_q4.onnx" }
        val threads = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 8)
        return createCpuSession(ortEnv, modelFile, threads = threads, enableCpuArena = true).also {
            audioSession = it
            loadedAudioDirPath = dir.absolutePath
        }
    }

    private fun createCpuSession(
        ortEnv: OrtEnvironment,
        modelFile: File,
        threads: Int,
        enableCpuArena: Boolean,
    ): OrtSession {
        checkNotClosed()
        return OrtSession.SessionOptions().use { opts ->
            opts.setIntraOpNumThreads(threads)
            opts.setInterOpNumThreads(1)
            opts.setMemoryPatternOptimization(false)
            opts.setCPUArenaAllocator(enableCpuArena)
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            ortEnv.createSession(modelFile.absolutePath, opts)
        }
    }

    private fun runVisionSession(
        session: OrtSession,
        ortEnv: OrtEnvironment,
        prep: Gemma4ImageInputs,
    ): Array<FloatArray> {
        val pvShape = longArrayOf(prep.batchSize.toLong(), prep.maxPatches.toLong(), prep.patchDim.toLong())
        val posShape = longArrayOf(prep.batchSize.toLong(), prep.maxPatches.toLong(), 2L)
        OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(prep.pixelValues), pvShape).use { pvTensor ->
            OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(prep.pixelPositionIds), posShape).use { posTensor ->
                session.runUnlessClosed(
                    mapOf(
                        "pixel_values" to pvTensor,
                        "pixel_position_ids" to posTensor,
                    )
                ).use { result ->
                    return extractFeatureMatrix(result[0].value)
                }
            }
        }
    }

    private fun runAudioSession(
        session: OrtSession,
        ortEnv: OrtEnvironment,
        prep: Gemma4AudioInputs,
    ): Array<FloatArray> {
        val featShape = longArrayOf(1L, prep.numFrames.toLong(), prep.numFeatures.toLong())
        OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(prep.inputFeatures), featShape).use { featTensor ->
            OnnxTensor.createTensor(ortEnv, arrayOf(prep.inputFeaturesMask)).use { maskTensor ->
                session.runUnlessClosed(
                    mapOf(
                        "input_features" to featTensor,
                        "input_features_mask" to maskTensor,
                    )
                ).use { result ->
                    return extractFeatureMatrix(result[0].value)
                }
            }
        }
    }

    private fun extractFeatureMatrix(value: Any?): Array<FloatArray> {
        val arr = value as? Array<*> ?: error("Unexpected feature tensor output type: ${value?.javaClass}")
        if (arr.isEmpty()) return emptyArray()
        return when (val first = arr[0]) {
            is FloatArray -> {
                @Suppress("UNCHECKED_CAST")
                arr as Array<FloatArray>
            }
            is Array<*> -> {
                val rows = ArrayList<FloatArray>()
                for (slice in arr) {
                    val nested = slice as? Array<*> ?: continue
                    for (row in nested) {
                        if (row is FloatArray) rows += row
                    }
                }
                rows.toTypedArray()
            }
            else -> error("Unexpected feature row type: ${first?.javaClass}")
        }
    }

    private fun runTextSession(
        session: OrtSession,
        ortEnv: OrtEnvironment,
        inputIds: LongArray,
        imageFeatures: Array<FloatArray>?,
        videoFeatures: Array<FloatArray>?,
        audioFeatures: Array<FloatArray>?,
    ): FloatArray {
        val seqLen = inputIds.size.toLong()
        val mask = LongArray(inputIds.size) { 1L }
        val shape = longArrayOf(1L, seqLen)

        val imgTensor = featureTensorOrEmpty(ortEnv, imageFeatures)
        val vidTensor = featureTensorOrEmpty(ortEnv, videoFeatures)
        val audTensor = featureTensorOrEmpty(ortEnv, audioFeatures)

        return try {
            OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(inputIds), shape).use { idsTensor ->
                OnnxTensor.createTensor(ortEnv, LongBuffer.wrap(mask), shape).use { maskTensor ->
                    session.runUnlessClosed(
                        mapOf(
                            "input_ids" to idsTensor,
                            "attention_mask" to maskTensor,
                            "image_features" to imgTensor,
                            "video_features" to vidTensor,
                            "audio_features" to audTensor,
                        )
                    ).use { result ->
                        val sentenceEmbedding = extractSentenceEmbedding(result)
                        SemanticVectorCodec.truncateAndNormalize(sentenceEmbedding, SEMANTIC_DEFAULT_DIMS)
                    }
                }
            }
        } finally {
            imgTensor.close()
            vidTensor.close()
            audTensor.close()
        }
    }

    private fun featureTensorOrEmpty(ortEnv: OrtEnvironment, features: Array<FloatArray>?): OnnxTensor {
        if (features == null || features.isEmpty()) {
            return OnnxTensor.createTensor(
                ortEnv,
                FloatBuffer.allocate(0),
                longArrayOf(0L, BACKBONE_HIDDEN_DIM),
            )
        }
        val rows = features.size
        val cols = features[0].size
        val flat = FloatArray(rows * cols)
        for (r in 0 until rows) {
            features[r].copyInto(flat, r * cols)
        }
        return OnnxTensor.createTensor(
            ortEnv,
            FloatBuffer.wrap(flat),
            longArrayOf(rows.toLong(), cols.toLong()),
        )
    }

    private fun extractSentenceEmbedding(result: OrtSession.Result): FloatArray {
        val byName = result.get("sentence_embedding").orElse(null)
        val value = (byName ?: result[if (result.size() > 1) 1 else 0]).value
        @Suppress("UNCHECKED_CAST")
        return when (value) {
            is Array<*> -> (value[0] as FloatArray)
            is FloatArray -> value
            else -> error("Unexpected sentence_embedding output type: ${value?.javaClass}")
        }
    }

    private fun touchTextIdleTimer() {
        textIdleJob?.cancel()
        textIdleJob = scope.launch {
            delay(textIdleUnloadMillis)
            unload()
        }
    }

    private fun touchVisionIdleTimer() {
        visionIdleJob?.cancel()
        visionIdleJob = scope.launch {
            delay(mediaIdleUnloadMillis)
            unloadVision()
        }
    }

    private fun touchAudioIdleTimer() {
        audioIdleJob?.cancel()
        audioIdleJob = scope.launch {
            delay(mediaIdleUnloadMillis)
            unloadAudio()
        }
    }
}
