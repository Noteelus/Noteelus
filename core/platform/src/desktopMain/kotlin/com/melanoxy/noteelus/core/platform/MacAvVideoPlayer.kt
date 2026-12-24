package com.melanoxy.noteelus.core.platform

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

private const val MAC_AV_RESOURCE_PATH = "macos/libnoteelus_avplayer.dylib"
private const val MAC_AV_MAX_WIDTH = 1_920
private const val MAC_AV_FRAME_INTERVAL_NS = 16_666_667L
private const val MAC_AV_BUFFERS = 3

internal interface NoteelusAvPlayerLib : Library {
    fun nav_available(): Int

    fun nav_poster_create(
        urlUtf8: String,
        maxWidth: Int,
        outW: IntByReference,
        outH: IntByReference,
        outPictureW: IntByReference,
        outPictureH: IntByReference,
        outDurationMs: LongByReference,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Long

    fun nav_poster_create_at(
        urlUtf8: String,
        maxWidth: Int,
        timeMs: Long,
        outW: IntByReference,
        outH: IntByReference,
        outPictureW: IntByReference,
        outPictureH: IntByReference,
        outDurationMs: LongByReference,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Long

    fun nav_poster_copy_and_free(
        posterHandle: Long,
        dstBgra: ByteArray?,
        dstCap: Int,
    ): Int

    fun nav_open(
        urlUtf8: String,
        maxWidth: Int,
        outDisplayW: IntByReference,
        outDisplayH: IntByReference,
        outDurationMs: LongByReference,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Long

    fun nav_play(handle: Long)

    fun nav_set_rate(handle: Long, rate: Float)

    fun nav_pause(handle: Long)

    fun nav_seek(handle: Long, positionMs: Long)

    fun nav_set_volume(handle: Long, volume: Float)

    fun nav_set_muted(handle: Long, muted: Int)

    fun nav_set_target_size(handle: Long, maxWidth: Int, maxHeight: Int)

    fun nav_get_state(
        handle: Long,
        outPositionMs: LongByReference,
        outDurationMs: LongByReference,
        outIsPlaying: IntByReference,
        outEnded: IntByReference,
    ): Int

    fun nav_copy_frame(
        handle: Long,
        forceCopy: Int,
        outBgra: ByteArray?,
        outCap: Int,
        outW: IntByReference,
        outH: IntByReference,
    ): Int

    fun nav_release(handle: Long)

    fun nav_export_segments(
        inputPathUtf8: String,
        outputPathUtf8: String,
        startsMs: LongArray,
        endsMs: LongArray,
        segmentCount: Int,
        audioTrackIndex: Int,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Int

    fun nav_export_with_effects(
        inputPathUtf8: String,
        outputPathUtf8: String,
        clipStartsMs: LongArray,
        clipEndsMs: LongArray,
        clipSpeeds: FloatArray,
        clipCount: Int,
        effTypes: IntArray,
        effStartsMs: LongArray,
        effEndsMs: LongArray,
        effIntensities: FloatArray,
        effFocusX: FloatArray,
        effFocusY: FloatArray,
        effRegionW: FloatArray,
        effRegionH: FloatArray,
        effTransitionMs: LongArray,
        effectCount: Int,
        effTextsUtf8: ByteArray,
        effTextsUtf8Len: Int,
        effTextOffsets: IntArray,
        effTextLengths: IntArray,
        effTextColors: IntArray,
        effTextBgs: IntArray,
        audioTrackIndex: Int,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Int

    fun nav_audio_open(
        urlUtf8: String,
        outDurationMs: LongByReference,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Long

    fun nav_audio_waveform(
        urlUtf8: String,
        bucketCount: Int,
        outPeaks: FloatArray,
        outRms: FloatArray,
        outDurationMs: LongByReference,
        errBuf: ByteArray,
        errBufLen: Int,
    ): Int
}

internal object MacAvNativeLoader {
    val lib: NoteelusAvPlayerLib? by lazy {
        if (PlatformUtil.current != Platform.MacOS) return@lazy null
        runCatching {
            val stream = MacAvVideoPlayer::class.java.classLoader.getResourceAsStream(MAC_AV_RESOURCE_PATH)
                ?: return@runCatching null
            val bytes = stream.use { it.readBytes() }
            if (bytes.isEmpty()) return@runCatching null
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            val hash = digest.take(8).joinToString("") { "%02x".format(it) }
            val tempDir = File(System.getProperty("java.io.tmpdir"))
            val outFile = File(tempDir, "noteelus-avplayer-$hash.dylib")
            if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
                val staging = File(tempDir, "noteelus-avplayer-$hash-${ProcessHandle.current().pid()}.tmp")
                staging.writeBytes(bytes)
                if (!staging.renameTo(outFile)) {
                    if (!outFile.exists()) outFile.writeBytes(bytes)
                    staging.delete()
                }
            }
            runCatching { CaptureTempCleanup.pruneStaleTempArtifacts(tempDir, "noteelus-avplayer-", outFile.name) }
            val loaded = Native.load(outFile.absolutePath, NoteelusAvPlayerLib::class.java)
            if (loaded.nav_available() == 1) loaded else null
        }.getOrNull()
    }
}

private val heldMacVideos = ConcurrentHashMap.newKeySet<MacAvVideo>()

fun letGoOfMacVideos(path: String? = null) {
    if (heldMacVideos.isEmpty()) return
    val root = path?.let { File(it).absoluteFile.toPath().normalize() }
    heldMacVideos.filter {
        root == null || (it.file != null && it.file.toPath().normalize().startsWith(root))
    }.forEach { it.release() }
}

/**
 * Native macOS [VideoPlayer] backed by Apple's `AVFoundation` (`AVURLAsset` / `AVPlayer` /
 * `AVAssetImageGenerator` / `AVPlayerItemVideoOutput`) through [NoteelusAvPlayerLib].
 */
class MacAvVideoPlayer : VideoPlayer {

    companion object {
        val isAvailable: Boolean get() = MacAvNativeLoader.lib != null

        internal suspend fun exportVideoSegments(
            sourcePath: String,
            keptRanges: List<LongRange>,
            outputPath: String,
            selectedAudioTrackIndex: Int? = null,
        ): Result<Unit> = withContext(Dispatchers.IO) {
            val lib = MacAvNativeLoader.lib ?: return@withContext Result.failure(
                IllegalStateException("AVFoundation native library unavailable")
            )
            if (keptRanges.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("No video segments to keep"))
            }
            val starts = LongArray(keptRanges.size) { keptRanges[it].first }
            val ends = LongArray(keptRanges.size) { keptRanges[it].last }
            val errBuf = ByteArray(512)
            val rc = lib.nav_export_segments(
                inputPathUtf8 = File(sourcePath).absolutePath,
                outputPathUtf8 = File(outputPath).absolutePath,
                startsMs = starts,
                endsMs = ends,
                segmentCount = keptRanges.size,
                audioTrackIndex = selectedAudioTrackIndex ?: 0,
                errBuf = errBuf,
                errBufLen = errBuf.size,
            )
            if (rc == 0) {
                Result.success(Unit)
            } else {
                val nul = errBuf.indexOf(0.toByte()).let { if (it < 0) errBuf.size else it }
                val msg = errBuf.copyOf(nul).decodeToString().ifBlank { "AVAssetExportSession failed ($rc)" }
                Result.failure(IllegalStateException(msg))
            }
        }

        internal suspend fun exportVideoWithEffects(
            sourcePath: String,
            plan: VideoExportPlan,
            outputPath: String,
            selectedAudioTrackIndex: Int? = null,
        ): Result<Unit> = withContext(Dispatchers.IO) {
            val lib = MacAvNativeLoader.lib ?: return@withContext Result.failure(
                IllegalStateException("AVFoundation native library unavailable")
            )
            if (plan.clips.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("No video clips to keep"))
            }
            val cCount = plan.clips.size
            val cStarts = LongArray(cCount) { plan.clips[it].startMs }
            val cEnds = LongArray(cCount) { plan.clips[it].endMs }
            val cSpeeds = FloatArray(cCount) { plan.clips[it].speed }

            val effs = plan.visualEffects
            val eCount = effs.size
            val eTypes = IntArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].type.code else 0 }
            val eStarts = LongArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].startMs else 0L }
            val eEnds = LongArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].endMs else 0L }
            val eInt = FloatArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].intensity else 1f }
            val eFx = FloatArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].focusX else 0.5f }
            val eFy = FloatArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].focusY else 0.5f }
            val eRw = FloatArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].regionWidth else 0.3f }
            val eRh = FloatArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].regionHeight else 0.2f }
            val eTr = LongArray(eCount.coerceAtLeast(1)) { if (it < eCount) effs[it].transitionMs else 0L }
            val textOut = java.io.ByteArrayOutputStream()
            val eTextOffsets = IntArray(eCount.coerceAtLeast(1))
            val eTextLengths = IntArray(eCount.coerceAtLeast(1))
            val eTextColors = IntArray(eCount.coerceAtLeast(1)) { 0xFFFFFFFF.toInt() }
            val eTextBgs = IntArray(eCount.coerceAtLeast(1)) { 1 }
            for (i in 0 until eCount) {
                val eff = effs[i]
                eTextColors[i] = eff.textColorArgb
                eTextBgs[i] = if (eff.textBackground) 1 else 0
                if (eff.type == VideoEffectType.TEXT && eff.text.isNotEmpty()) {
                    val utf8 = eff.text.encodeToByteArray()
                    eTextOffsets[i] = textOut.size()
                    eTextLengths[i] = utf8.size
                    textOut.write(utf8)
                }
            }
            val rawTexts = textOut.toByteArray()
            val eTextsUtf8 = if (rawTexts.isEmpty()) ByteArray(1) else rawTexts

            val errBuf = ByteArray(512)
            val rc = lib.nav_export_with_effects(
                inputPathUtf8 = File(sourcePath).absolutePath,
                outputPathUtf8 = File(outputPath).absolutePath,
                clipStartsMs = cStarts,
                clipEndsMs = cEnds,
                clipSpeeds = cSpeeds,
                clipCount = cCount,
                effTypes = eTypes,
                effStartsMs = eStarts,
                effEndsMs = eEnds,
                effIntensities = eInt,
                effFocusX = eFx,
                effFocusY = eFy,
                effRegionW = eRw,
                effRegionH = eRh,
                effTransitionMs = eTr,
                effectCount = eCount,
                effTextsUtf8 = eTextsUtf8,
                effTextsUtf8Len = rawTexts.size,
                effTextOffsets = eTextOffsets,
                effTextLengths = eTextLengths,
                effTextColors = eTextColors,
                effTextBgs = eTextBgs,
                audioTrackIndex = selectedAudioTrackIndex ?: 0,
                errBuf = errBuf,
                errBufLen = errBuf.size,
            )
            if (rc == 0) {
                Result.success(Unit)
            } else {
                val nul = errBuf.indexOf(0.toByte()).let { if (it < 0) errBuf.size else it }
                val msg = errBuf.copyOf(nul).decodeToString().ifBlank { "AVAssetExportSession effects failed ($rc)" }
                Result.failure(IllegalStateException(msg))
            }
        }
    }

    override fun playsItself(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in setOf("mp4", "m4v", "mov")

    override val supportsStreaming: Boolean = true

    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        if (!playsItself(path)) return null
        val lib = MacAvNativeLoader.lib ?: return null
        val file = File(path).absoluteFile
        if (!file.exists()) return null
        return withContext(Dispatchers.IO) {
            createPosterFromUrl(lib, file.absolutePath, file.name, maxWidth, atMillis)
        }
    }

    override suspend fun posterOfStream(
        name: String,
        source: RandomAccessByteSource,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster? {
        if (!playsItself(name)) {
            runCatching { source.close() }
            return null
        }
        val lib = MacAvNativeLoader.lib ?: run {
            runCatching { source.close() }
            return null
        }
        var server: LocalVideoStreamServer? = null
        return try {
            server = withContext(Dispatchers.IO) { LocalVideoStreamServer(name, source) }
            val activeServer = server
            withContext(Dispatchers.IO) {
                createPosterFromUrl(
                    lib = lib,
                    url = activeServer.url,
                    nameForDiag = name,
                    maxWidth = maxWidth,
                    atMillis = atMillis,
                    suppressErrorLog = { activeServer.isClosed },
                )
            }
        } catch (t: Throwable) {
            if (t !is CancellationException) {
                AppDiagnostics.recordError(
                    tag = "avfoundation",
                    event = "stream_poster_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${runCatching { source.size }.getOrNull()}",
                    throwable = t,
                )
            }
            throw t
        } finally {
            withContext(NonCancellable) {
                if (server != null) runCatching { server.close() } else runCatching { source.close() }
            }
        }
    }

    override suspend fun thumbnailsOf(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (!playsItself(path) || timestampsMillis.isEmpty()) return emptyList()
        val lib = MacAvNativeLoader.lib ?: return emptyList()
        val file = File(path).absoluteFile
        if (!file.exists()) return emptyList()
        return withContext(Dispatchers.IO) {
            timestampsMillis.map { ts ->
                currentCoroutineContext().ensureActive()
                runCatching { createPosterFromUrl(lib, file.absolutePath, file.name, maxWidth, ts)?.picture }.getOrNull()
            }
        }
    }

    override suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (!playsItself(name) || timestampsMillis.isEmpty()) {
            runCatching { source.close() }
            return emptyList()
        }
        val lib = MacAvNativeLoader.lib ?: run {
            runCatching { source.close() }
            return emptyList()
        }
        var server: LocalVideoStreamServer? = null
        return try {
            server = withContext(Dispatchers.IO) { LocalVideoStreamServer(name, source) }
            val activeServer = server
            withContext(Dispatchers.IO) {
                timestampsMillis.map { ts ->
                    currentCoroutineContext().ensureActive()
                    runCatching {
                        createPosterFromUrl(
                            lib = lib,
                            url = activeServer.url,
                            nameForDiag = name,
                            maxWidth = maxWidth,
                            atMillis = ts,
                            suppressErrorLog = { activeServer.isClosed },
                        )?.picture
                    }.getOrNull()
                }
            }
        } finally {
            withContext(NonCancellable) {
                if (server != null) runCatching { server.close() } else runCatching { source.close() }
            }
        }
    }

    override suspend fun load(path: String): Video {
        val lib = MacAvNativeLoader.lib ?: error("AVFoundation native library unavailable")
        val file = File(path).absoluteFile
        return withContext(Dispatchers.IO) {
            openFromUrl(lib, file.absolutePath, file = file, nameForDiag = file.name)
        }
    }

    override suspend fun loadStream(
        name: String,
        source: RandomAccessByteSource,
        sourcePath: String?,
    ): Video {
        if (!playsItself(name)) {
            runCatching { source.close() }
            throw IllegalArgumentException("Unsupported streaming format: $name")
        }
        val lib = MacAvNativeLoader.lib ?: run {
            runCatching { source.close() }
            error("AVFoundation native library unavailable")
        }
        var server: LocalVideoStreamServer? = null
        return try {
            val sourceSize = runCatching { source.size }.getOrNull()
            server = withContext(Dispatchers.IO) { LocalVideoStreamServer(name, source) }
            val activeServer = server
            val targetFile = sourcePath?.let { File(it).absoluteFile }
            val video = withContext(Dispatchers.IO) {
                openFromUrl(lib, activeServer.url, file = targetFile, nameForDiag = name, sizeForDiag = sourceSize)
            }
            video.attachOnRelease { activeServer.close() }
            video
        } catch (t: Throwable) {
            if (t !is CancellationException) {
                AppDiagnostics.recordError(
                    tag = "avfoundation",
                    event = "stream_open_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${runCatching { source.size }.getOrNull()}",
                    throwable = t,
                )
            }
            if (server != null) runCatching { server.close() } else runCatching { source.close() }
            throw t
        }
    }

    private fun createPosterFromUrl(
        lib: NoteelusAvPlayerLib,
        url: String,
        nameForDiag: String,
        maxWidth: Int,
        atMillis: Long = 0L,
        suppressErrorLog: () -> Boolean = { false },
    ): VideoPoster? {
        val outW = IntByReference()
        val outH = IntByReference()
        val outPicW = IntByReference()
        val outPicH = IntByReference()
        val outDur = LongByReference()
        val errBuf = ByteArray(512)
        val posterHandle = lib.nav_poster_create_at(url, maxWidth, atMillis, outW, outH, outPicW, outPicH, outDur, errBuf, errBuf.size)
        if (posterHandle == 0L) {
            if (!suppressErrorLog()) {
                val err = errBuf.takeWhile { it != 0.toByte() }.toByteArray().decodeToString()
                AppDiagnostics.recordError(
                    tag = "avfoundation",
                    event = "poster_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(nameForDiag)} stream=${url.startsWith("http")} atMs=$atMillis reason=$err",
                )
            }
            return null
        }
        val picW = outPicW.value
        val picH = outPicH.value
        val needed = picW * picH * 4
        if (picW <= 0 || picH <= 0 || needed <= 0) {
            lib.nav_poster_copy_and_free(posterHandle, null, 0)
            return null
        }
        val pixels = ByteArray(needed)
        val copied = lib.nav_poster_copy_and_free(posterHandle, pixels, pixels.size)
        if (copied < needed) return null
        val info = ImageInfo.makeN32(picW, picH, ColorAlphaType.PREMUL)
        val bmp = Bitmap().apply {
            allocPixels(info)
            installPixels(pixels)
        }.asComposeImageBitmap()
        return VideoPoster(
            picture = bmp,
            width = outW.value.coerceAtLeast(picW),
            height = outH.value.coerceAtLeast(picH),
            durationMillis = outDur.value.coerceAtLeast(0L),
        )
    }

    private fun openFromUrl(
        lib: NoteelusAvPlayerLib,
        url: String,
        file: File?,
        nameForDiag: String,
        sizeForDiag: Long? = null,
    ): MacAvVideo {
        val outW = IntByReference()
        val outH = IntByReference()
        val outDur = LongByReference()
        val errBuf = ByteArray(512)
        val handle = lib.nav_open(url, MAC_AV_MAX_WIDTH, outW, outH, outDur, errBuf, errBuf.size)
        if (handle == 0L) {
            val err = errBuf.takeWhile { it != 0.toByte() }.toByteArray().decodeToString()
            AppDiagnostics.recordError(
                tag = "avfoundation",
                event = "open_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(nameForDiag)} size=${sizeForDiag ?: file?.length()} reason=$err",
            )
            error(err.ifBlank { "AVFoundation could not open $nameForDiag" })
        }
        return MacAvVideo(
            lib = lib,
            handle = handle,
            file = file,
            width = outW.value,
            height = outH.value,
            initialDurationMs = outDur.value,
        )
    }
}

private class MacFrame(val bitmap: ImageBitmap)

private class MacAvVideo(
    private val lib: NoteelusAvPlayerLib,
    private val handle: Long,
    val file: File?,
    override val width: Int,
    override val height: Int,
    initialDurationMs: Long,
) : Video {

    private val releaseHook = AtomicReference<(() -> Unit)?>(null)
    private val released = AtomicBoolean(false)
    private val playingFlag = AtomicBoolean(false)
    private val durationRef = AtomicLong(initialDurationMs.coerceAtLeast(0L))
    private val positionRef = AtomicLong(0L)
    private val refreshUntilNanos = AtomicLong(0L)
    private val targetW = AtomicInteger(MAC_AV_MAX_WIDTH)
    private val targetH = AtomicInteger(0)

    private val framesFlow = MutableStateFlow<MacFrame?>(null)
    val frames: StateFlow<MacFrame?> = framesFlow

    private val frameLock = Any()
    private val stateLock = Any()
    private val buffers = arrayOfNulls<Bitmap>(MAC_AV_BUFFERS)
    private var nextBuffer = 0
    private var scratchBgra = ByteArray(0)
    private var installBgra = ByteArray(0)

    private val outPos = LongByReference()
    private val outDur = LongByReference()
    private val outPlaying = IntByReference()
    private val outEnded = IntByReference()
    private val outW = IntByReference()
    private val outH = IntByReference()

    private val pumpThread = Thread(::pumpLoop, "noteelus-av-pump").apply {
        isDaemon = true
    }

    init {
        heldMacVideos += this
        pumpThread.start()
    }

    override val durationMillis: Long get() = durationRef.get()
    override val positionMillis: Long get() = positionRef.get()
    override val isPlaying: Boolean get() = playingFlag.get()

    private fun pumpLoop() {
        refreshUntilNanos.set(System.nanoTime() + 400_000_000L)
        while (!released.get()) {
            val active = playingFlag.get()
            val refreshing = System.nanoTime() < refreshUntilNanos.get()
            if (active || refreshing) {
                val frameStartNs = System.nanoTime()
                pollState()
                copyFrame(force = refreshing && !active)
                val remainingMs = (MAC_AV_FRAME_INTERVAL_NS - (System.nanoTime() - frameStartNs)) / 1_000_000L
                if (remainingMs > 0L) {
                    try {
                        Thread.sleep(remainingMs)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            } else {
                try {
                    Thread.sleep(60L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun pollState() {
        if (released.get()) return
        synchronized(stateLock) {
            if (released.get()) return
            if (lib.nav_get_state(handle, outPos, outDur, outPlaying, outEnded) == 0) {
                positionRef.set(outPos.value)
                if (outDur.value > 0) durationRef.set(outDur.value)
                val isEnded = outEnded.value != 0
                val nativePlaying = outPlaying.value != 0
                if (isEnded || !nativePlaying) {
                    playingFlag.set(false)
                }
            }
        }
    }

    private fun copyFrame(force: Boolean): ImageBitmap? {
        if (released.get()) return null
        synchronized(frameLock) {
            if (released.get()) return null
            val neededGuess = (width.coerceAtMost(MAC_AV_MAX_WIDTH).coerceAtLeast(1) *
                height.coerceAtMost(MAC_AV_MAX_WIDTH).coerceAtLeast(1)) * 4
            if (scratchBgra.size < neededGuess) {
                scratchBgra = ByteArray(neededGuess)
            }
            var res = lib.nav_copy_frame(handle, if (force) 1 else 0, scratchBgra, scratchBgra.size, outW, outH)
            if (res == -2) {
                val w = outW.value
                val h = outH.value
                if (w > 0 && h > 0) {
                    val exact = w * h * 4
                    if (exact > scratchBgra.size) scratchBgra = ByteArray(exact)
                    res = lib.nav_copy_frame(handle, 1, scratchBgra, scratchBgra.size, outW, outH)
                }
            }
            if (res != 1) return null
            val w = outW.value
            val h = outH.value
            if (w <= 0 || h <= 0) return null
            val needed = w * h * 4
            val info = ImageInfo.makeN32(w, h, ColorAlphaType.PREMUL)
            val bitmap = buffers[nextBuffer]?.takeIf { it.width == w && it.height == h }
                ?: Bitmap().apply { allocPixels(info) }.also { buffers[nextBuffer] = it }
            nextBuffer = (nextBuffer + 1) % MAC_AV_BUFFERS
            val pixels = if (scratchBgra.size == needed) {
                scratchBgra
            } else {
                if (installBgra.size != needed) installBgra = ByteArray(needed)
                scratchBgra.copyInto(installBgra, 0, 0, needed)
                installBgra
            }
            bitmap.installPixels(pixels)
            bitmap.notifyPixelsChanged()
            val composeBmp = bitmap.asComposeImageBitmap()
            framesFlow.value = MacFrame(composeBmp)
            return composeBmp
        }
    }

    override fun play() {
        if (released.get()) return
        synchronized(stateLock) {
            if (released.get()) return
            lib.nav_play(handle)
            playingFlag.set(true)
        }
        refreshUntilNanos.set(System.nanoTime() + 400_000_000L)
    }

    override fun setPlaybackRate(rate: Float) {
        if (released.get()) return
        synchronized(stateLock) {
            if (released.get()) return
            lib.nav_set_rate(handle, rate.coerceIn(0.25f, 4.0f))
        }
    }

    override fun pause() {
        synchronized(stateLock) {
            playingFlag.set(false)
            if (!released.get()) {
                lib.nav_pause(handle)
            }
        }
        pollState()
    }

    override fun seekTo(positionMillis: Long) {
        if (released.get()) return
        val dur = durationRef.get()
        val clamped = positionMillis.coerceIn(0L, dur.coerceAtLeast(0L))
        positionRef.set(clamped)
        lib.nav_seek(handle, clamped)
        refreshUntilNanos.set(System.nanoTime() + 400_000_000L)
    }

    override fun setVolume(volume: Float) {
        if (!released.get()) lib.nav_set_volume(handle, volume.coerceIn(0f, 1f))
    }

    override fun setMuted(muted: Boolean) {
        if (!released.get()) lib.nav_set_muted(handle, if (muted) 1 else 0)
    }

    override suspend fun captureCurrentFrame(): ImageBitmap? {
        if (released.get()) return null
        return withContext(Dispatchers.IO) {
            if (released.get()) return@withContext null
            val w = outW.value
            val h = outH.value
            synchronized(frameLock) {
                if (released.get()) return@withContext null
                val initW = width.coerceIn(1, MAC_AV_MAX_WIDTH)
                val initH = height.coerceIn(1, MAC_AV_MAX_WIDTH)
                var buf = ByteArray((initW * initH) * 4)
                var res = lib.nav_copy_frame(handle, 1, buf, buf.size, outW, outH)
                if (res == -2) {
                    val fw = outW.value
                    val fh = outH.value
                    if (fw > 0 && fh > 0) {
                        buf = ByteArray(fw * fh * 4)
                        res = lib.nav_copy_frame(handle, 1, buf, buf.size, outW, outH)
                    }
                }
                if (res != 1) return@withContext framesFlow.value?.bitmap
                val fw = outW.value.takeIf { it > 0 } ?: w
                val fh = outH.value.takeIf { it > 0 } ?: h
                if (fw <= 0 || fh <= 0) return@withContext framesFlow.value?.bitmap
                val info = ImageInfo.makeN32(fw, fh, ColorAlphaType.PREMUL)
                Bitmap().apply {
                    allocPixels(info)
                    installPixels(buf.copyOf(fw * fh * 4))
                }.asComposeImageBitmap()
            }
        }
    }

    fun attachOnRelease(hook: () -> Unit) {
        if (released.get()) {
            dispatchReleaseHook(hook)
        } else {
            releaseHook.set(hook)
            if (released.get()) {
                releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
            }
        }
    }

    private fun dispatchReleaseHook(hook: () -> Unit) {
        Thread({ runCatching { hook() } }, "noteelus-av-release").apply {
            isDaemon = true
        }.start()
    }

    override fun release() {
        playingFlag.set(false)
        if (!released.compareAndSet(false, true)) return
        heldMacVideos -= this
        releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
        pumpThread.interrupt()
        lib.nav_release(handle)
    }

    private fun fitTo(shownWidth: Int, shownHeight: Int) {
        if (released.get() || shownWidth <= 0) return
        val clampedW = shownWidth.coerceIn(1, MAC_AV_MAX_WIDTH)
        val clampedH = if (shownHeight > 0) shownHeight.coerceIn(1, MAC_AV_MAX_WIDTH) else 0
        if (targetW.getAndSet(clampedW) != clampedW || targetH.getAndSet(clampedH) != clampedH) {
            lib.nav_set_target_size(handle, clampedW, clampedH)
            if (!playingFlag.get()) {
                refreshUntilNanos.set(System.nanoTime() + 250_000_000L)
            }
        }
    }

    @Composable
    override fun Picture(modifier: Modifier) {
        val frame by frames.collectAsState()
        Canvas(modifier.onSizeChanged { fitTo(it.width, it.height) }) {
            val shown = frame ?: return@Canvas
            val bmp = shown.bitmap
            if (bmp.width <= 0 || bmp.height <= 0 || size.width <= 0f || size.height <= 0f) return@Canvas
            val scale = minOf(size.width / bmp.width, size.height / bmp.height)
            val dstW = (bmp.width * scale).roundToInt().coerceAtLeast(1)
            val dstH = (bmp.height * scale).roundToInt().coerceAtLeast(1)
            val dstX = ((size.width - dstW) / 2f).roundToInt()
            val dstY = ((size.height - dstH) / 2f).roundToInt()
            drawImage(bmp, dstOffset = IntOffset(dstX, dstY), dstSize = IntSize(dstW, dstH))
        }
    }
}
