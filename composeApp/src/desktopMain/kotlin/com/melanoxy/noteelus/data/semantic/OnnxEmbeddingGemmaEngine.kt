package com.melanoxy.noteelus.data.semantic

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

private const val TEXT_IDLE_UNLOAD_MILLIS = 2L * 60 * 1000L
private const val MEDIA_ENCODER_IDLE_UNLOAD_MILLIS = 20L * 1000L
private const val BACKBONE_HIDDEN_DIM = 512L

/**
 * Thread-safe lazy ONNX Runtime inference engine for EmbeddingGemma 2 (`q4` modular packs).
 * Releases heavy Vision/Audio encoders quickly after media bursts ([MEDIA_ENCODER_IDLE_UNLOAD_MILLIS]
 * or explicitly when indexing finishes) and unloads the text backbone after [TEXT_IDLE_UNLOAD_MILLIS]
 * of inactivity so resting RAM returns to 0 MB.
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

    private val mutex = Mutex()
    private var textIdleJob: Job? = null
    private var visionIdleJob: Job? = null
    private var audioIdleJob: Job? = null

    private var loadedDirPath: String? = null
    private var env: OrtEnvironment? = null
    private var textSession: OrtSession? = null
    private var visionSession: OrtSession? = null
    private var audioSession: OrtSession? = null
    private var tokenizer: Gemma4BpeTokenizer? = null

    val isWarm: Boolean get() = textSession != null

    suspend fun embedQuery(query: String): FloatArray =
        embedTextFormatted(SemanticTextChunker.formatQuery(query))

    suspend fun embedDocument(title: String?, content: String): FloatArray =
        embedTextFormatted(SemanticTextChunker.formatDocument(title, content))

    suspend fun embedTextFormatted(formattedText: String): FloatArray = withContext(Dispatchers.Default) {
        mutex.withLock {
            val dir = ensureTextLoaded()
            val tok = requireNotNull(tokenizer)
            val ids = tok.encode(formattedText, addBos = true, addEos = true, maxLength = Gemma4BpeTokenizer.DEFAULT_MAX_TOKENS)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = requireNotNull(env),
                inputIds = ids,
                imageFeatures = null,
                videoFeatures = null,
                audioFeatures = null,
            ).also {
                loadedDirPath = dir.absolutePath
                touchTextIdleTimer()
            }
        }
    }

    suspend fun embedImage(encodedImageBytes: ByteArray): FloatArray = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureTextLoaded()
            val vSession = ensureVisionLoaded()
            val ortEnv = requireNotNull(env)
            val tok = requireNotNull(tokenizer)
            val prep = Gemma4ImagePreprocessor.preprocessEncodedImage(
                encodedBytes = encodedImageBytes,
                maxSoftTokens = Gemma4ImagePreprocessor.DEFAULT_IMAGE_MAX_SOFT_TOKENS,
            )
            val imageFeatures = runVisionSession(vSession, ortEnv, prep)
            val softCount = prep.softTokensPerImage.sum()
            val ids = tok.encodeImageDocument(softCount)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = ortEnv,
                inputIds = ids,
                imageFeatures = imageFeatures,
                videoFeatures = null,
                audioFeatures = null,
            ).also {
                touchTextIdleTimer()
                touchVisionIdleTimer()
            }
        }
    }

    suspend fun embedVideoFrames(frames: List<DecodedRgbImage>): FloatArray = withContext(Dispatchers.Default) {
        require(frames.isNotEmpty()) { "Video frames list must not be empty" }
        mutex.withLock {
            ensureTextLoaded()
            val vSession = ensureVisionLoaded()
            val ortEnv = requireNotNull(env)
            val tok = requireNotNull(tokenizer)
            val sampled = Gemma4ImagePreprocessor.sampleUniformFrames(frames)
            val prep = Gemma4ImagePreprocessor.preprocessRgbImages(
                images = sampled,
                maxSoftTokens = Gemma4ImagePreprocessor.DEFAULT_VIDEO_MAX_SOFT_TOKENS,
            )
            val videoFeatures = runVisionSession(vSession, ortEnv, prep)
            val perFrameSoft = prep.softTokensPerImage.firstOrNull()
                ?: error("No soft tokens produced for video")
            val ids = tok.encodeVideoPlaceholders(sampled.size, perFrameSoft)
            runTextSession(
                session = requireNotNull(textSession),
                ortEnv = ortEnv,
                inputIds = ids,
                imageFeatures = null,
                videoFeatures = videoFeatures,
                audioFeatures = null,
            ).also {
                touchTextIdleTimer()
                touchVisionIdleTimer()
            }
        }
    }

    suspend fun embedAudio(audioBytes: ByteArray, extension: String, allowTempFile: Boolean = true): FloatArray? =
        embedAudioWindows(
            audioBytes = audioBytes,
            extension = extension,
            allowTempFile = allowTempFile,
            sourceFile = null,
            maxWindows = 1,
        ).firstOrNull()

    suspend fun embedAudioWindows(
        audioBytes: ByteArray,
        extension: String,
        allowTempFile: Boolean = true,
        sourceFile: File? = null,
        randomAccessSource: RandomAccessByteSource? = null,
        maxWindows: Int = Gemma4AudioPreprocessor.MAX_AUDIO_WINDOWS,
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
        mutex.withLock {
            ensureTextLoaded()
            val aSession = ensureAudioLoaded()
            val ortEnv = requireNotNull(env)
            val tok = requireNotNull(tokenizer)
            val out = ArrayList<FloatArray>(windows.size)
            for (prep in windows) {
                val audioFeatures = runAudioSession(aSession, ortEnv, prep)
                val ids = tok.encodeAudioPlaceholder(prep.numSoftTokens)
                out += runTextSession(
                    session = requireNotNull(textSession),
                    ortEnv = ortEnv,
                    inputIds = ids,
                    imageFeatures = null,
                    videoFeatures = null,
                    audioFeatures = audioFeatures,
                )
            }
            touchTextIdleTimer()
            touchAudioIdleTimer()
            out
        }
    }

    suspend fun unload() {
        mutex.withLock {
            unloadLocked()
        }
    }

    suspend fun unloadVision() {
        mutex.withLock {
            visionIdleJob?.cancel()
            visionIdleJob = null
            runCatching { visionSession?.close() }
            visionSession = null
        }
    }

    suspend fun unloadAudio() {
        mutex.withLock {
            audioIdleJob?.cancel()
            audioIdleJob = null
            runCatching { audioSession?.close() }
            audioSession = null
        }
    }

    /**
     * Releases heavy multimodal encoder sessions (Vision/Audio) while keeping the text backbone warm.
     */
    suspend fun unloadMediaEncoders() {
        mutex.withLock {
            visionIdleJob?.cancel()
            visionIdleJob = null
            audioIdleJob?.cancel()
            audioIdleJob = null
            runCatching { visionSession?.close() }
            runCatching { audioSession?.close() }
            visionSession = null
            audioSession = null
        }
    }

    override fun close() {
        unloadLocked()
    }

    private fun unloadLocked() {
        textIdleJob?.cancel()
        textIdleJob = null
        visionIdleJob?.cancel()
        visionIdleJob = null
        audioIdleJob?.cancel()
        audioIdleJob = null
        runCatching { textSession?.close() }
        runCatching { visionSession?.close() }
        runCatching { audioSession?.close() }
        textSession = null
        visionSession = null
        audioSession = null
        tokenizer = null
        loadedDirPath = null
        onWarmStateChanged(false)
    }

    private fun ensureTextLoaded(): File {
        val dir = modelDirProvider() ?: error("Semantic model is not installed")
        if (loadedDirPath != null && loadedDirPath != dir.absolutePath) {
            unloadLocked()
        }
        val ortEnv = env ?: OrtEnvironment.getEnvironment().also { env = it }
        if (tokenizer == null) {
            val tokFile = File(dir, "tokenizer.json")
            require(tokFile.isFile) { "Missing tokenizer.json in ${dir.absolutePath}" }
            tokenizer = Gemma4BpeTokenizer.fromFile(tokFile)
        }
        if (textSession == null) {
            val modelFile = File(dir, "onnx/model_q4.onnx")
            require(modelFile.isFile) { "Missing onnx/model_q4.onnx in ${dir.absolutePath}" }
            textSession = createCpuSession(ortEnv, modelFile, enableCpuArena = true)
            loadedDirPath = dir.absolutePath
            onWarmStateChanged(true)
        }
        return dir
    }

    private fun ensureVisionLoaded(): OrtSession {
        check(visionAllowedProvider()) { "Vision semantic pack is disabled or not installed" }
        visionSession?.let { return it }
        val dir = ensureTextLoaded()
        val modelFile = File(dir, "onnx/vision_encoder_q4.onnx")
        require(modelFile.isFile) { "Missing onnx/vision_encoder_q4.onnx" }
        return createCpuSession(requireNotNull(env), modelFile, enableCpuArena = false).also { visionSession = it }
    }

    private fun ensureAudioLoaded(): OrtSession {
        check(audioAllowedProvider()) { "Audio semantic pack is disabled or not installed" }
        audioSession?.let { return it }
        val dir = ensureTextLoaded()
        val modelFile = File(dir, "onnx/audio_encoder_q4.onnx")
        require(modelFile.isFile) { "Missing onnx/audio_encoder_q4.onnx" }
        return createCpuSession(requireNotNull(env), modelFile, enableCpuArena = false).also { audioSession = it }
    }

    private fun createCpuSession(ortEnv: OrtEnvironment, modelFile: File, enableCpuArena: Boolean): OrtSession {
        return OrtSession.SessionOptions().use { opts ->
            val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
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
                session.run(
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
                session.run(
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
                    session.run(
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
