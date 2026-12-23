package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaException
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

private const val SOUND_OPEN_TIMEOUT_MILLIS = 10_000L
private const val SOUND_STREAM_OPEN_TIMEOUT_MILLIS = 30_000L

private val JAVAFX_AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "aif", "aiff")

private val heldJavaFxSounds = ConcurrentHashMap.newKeySet<JavaFxSound>()

internal fun letGoOfJavaFxSounds(path: String? = null) {
    if (heldJavaFxSounds.isEmpty()) return
    val root = path?.let { File(it).absoluteFile.toPath().normalize() }
    heldJavaFxSounds.filter {
        root == null || (it.file != null && it.file.toPath().normalize().startsWith(root))
    }.forEach { it.release() }
}

/**
 * Desktop [SoundPlayer] backed by JavaFX `MediaPlayer` for Windows and Linux (and fallback when
 * AVFoundation is unavailable). Plays `.mp3`, `.m4a`, `.aac`, `.wav`, `.aif`, `.aiff` natively,
 * supports progressive HTTP Range streaming, and falls back to [JavaSoundPlayer] for uncompressed
 * formats when JavaFX cannot initialize.
 */
class JavaFxSoundPlayer(
    private val fallback: SoundPlayer = JavaSoundPlayer(),
) : SoundPlayer {

    override fun playsItself(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in JAVAFX_AUDIO_EXTENSIONS || fallback.playsItself(name)
    }

    override val supportsStreaming: Boolean = true

    override suspend fun load(path: String): Sound {
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext !in JAVAFX_AUDIO_EXTENSIONS) {
            return fallback.load(path)
        }
        return try {
            startJavaFx()
            val file = File(path).absoluteFile
            openedInTries { openedOnce(file) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (fallback.playsItself(path)) {
                fallback.load(path)
            } else {
                throw t
            }
        }
    }

    override suspend fun loadStream(
        name: String,
        source: RandomAccessByteSource,
        sourcePath: String?,
    ): Sound {
        if (!playsItself(name)) {
            runCatching { source.close() }
            throw IllegalArgumentException("Unsupported streaming audio format: $name")
        }
        var server: LocalVideoStreamServer? = null
        return try {
            startJavaFx()
            server = withContext(Dispatchers.IO) { LocalVideoStreamServer(name, source) }
            val activeServer = server
            val mediaUri = activeServer.url
            val targetFile = sourcePath?.let { File(it).absoluteFile }
            val loaded = openedInTries {
                val sound = withContext(JavaFx) { JavaFxSound(mediaUri, file = targetFile) }
                try {
                    withTimeoutOrNull(SOUND_STREAM_OPEN_TIMEOUT_MILLIS) { sound.ready.await() }
                        ?: error("The streaming audio did not open")
                } catch (e: Exception) {
                    withContext(NonCancellable) { sound.letGo() }
                    throw e
                }
                sound
            }
            loaded.attachOnRelease { activeServer.close() }
            loaded
        } catch (t: Throwable) {
            if (server != null) runCatching { server.close() } else runCatching { source.close() }
            throw t
        }
    }

    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? =
        extractDesktopAudioWaveform(path, buckets)

    private suspend fun openedOnce(file: File): JavaFxSound {
        val sound = withContext(JavaFx) { JavaFxSound(file.toURI().toString(), file = file) }
        try {
            withTimeoutOrNull(SOUND_OPEN_TIMEOUT_MILLIS) { sound.ready.await() }
                ?: error("The audio did not open")
        } catch (e: Exception) {
            withContext(NonCancellable) { sound.letGo() }
            throw e
        }
        return sound
    }
}

private class JavaFxSound(
    mediaUri: String,
    val file: File?,
) : Sound {

    private val releaseHook = AtomicReference<(() -> Unit)?>(null)
    val ready = CompletableDeferred<Unit>()
    private val gone = CompletableDeferred<Unit>()

    private val media = Media(mediaUri)
    private val player = MediaPlayer(media)

    @Volatile private var duration = 0L
    @Volatile private var position = 0L
    @Volatile private var playing = false
    @Volatile private var isReleased = false
    private var atTheEnd = false

    init {
        heldJavaFxSounds += this
        player.setOnReady {
            duration = media.duration.toMillis().takeIf { it.isFinite() }?.toLong() ?: 0L
            ready.complete(Unit)
        }
        player.setOnError {
            ready.completeExceptionally(player.error ?: IllegalStateException("The audio cannot be read"))
        }
        player.setOnEndOfMedia {
            playing = false
            atTheEnd = true
            player.pause()
            position = duration
        }
        player.currentTimeProperty().addListener { _, _, newTime ->
            if (!isReleased && newTime != null && playing) {
                val ms = newTime.toMillis()
                if (ms.isFinite()) position = ms.toLong().coerceAtLeast(0L)
            }
        }
    }

    override val durationMillis: Long get() = duration
    override val positionMillis: Long get() = position
    override val isPlaying: Boolean get() = playing

    override fun play() {
        playing = true
        Platform.runLater {
            if (isReleased) return@runLater
            if (atTheEnd) {
                player.seek(Duration.ZERO)
                atTheEnd = false
            }
            player.play()
        }
    }

    override fun pause() {
        playing = false
        Platform.runLater {
            if (!isReleased) player.pause()
        }
    }

    override fun seekTo(positionMillis: Long) {
        val target = positionMillis.coerceIn(0L, duration.coerceAtLeast(0L))
        position = target
        Platform.runLater {
            if (isReleased) return@runLater
            if (target < duration) atTheEnd = false
            player.seek(Duration.millis(target.toDouble()))
        }
    }

    override fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f).toDouble()
        Platform.runLater {
            if (!isReleased) player.volume = v
        }
    }

    override fun setMuted(muted: Boolean) {
        Platform.runLater {
            if (!isReleased) player.isMute = muted
        }
    }

    fun attachOnRelease(hook: () -> Unit) {
        if (isReleased) {
            dispatchReleaseHook(hook)
        } else {
            releaseHook.set(hook)
            if (isReleased) {
                releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
            }
        }
    }

    private fun dispatchReleaseHook(hook: () -> Unit) {
        Thread({ runCatching { hook() } }, "noteelus-jfx-audio-release").apply {
            isDaemon = true
        }.start()
    }

    override fun release() {
        playing = false
        if (isReleased) return
        isReleased = true
        releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
        Platform.runLater {
            try {
                runCatching { player.stop() }
                player.dispose()
            } finally {
                heldJavaFxSounds -= this
                gone.complete(Unit)
            }
        }
    }

    suspend fun letGo() {
        release()
        withTimeoutOrNull(5_000L) { gone.await() }
    }
}

/**
 * Extracts a downsampled peak/RMS waveform using `javax.sound` for uncompressed PCM formats
 * (`.wav`, `.aif`, `.aiff`, `.au`) and `ffmpeg` when available for compressed formats.
 */
internal suspend fun extractDesktopAudioWaveform(
    path: String,
    buckets: Int = DEFAULT_AUDIO_WAVEFORM_BUCKETS,
): AudioWaveform? = withContext(Dispatchers.IO) {
    val file = File(path)
    if (!file.exists()) return@withContext null
    val safeBuckets = buckets.coerceIn(8, 2048)
    val ext = file.extension.lowercase(Locale.US)
    if (ext in setOf("wav", "aif", "aiff", "au")) {
        runCatching { extractWavWaveform(file, safeBuckets) }.getOrNull()?.let { return@withContext it }
    }
    val ffmpeg = resolveDesktopBinary("ffmpeg") ?: return@withContext null
    runCatching { extractFfmpegWaveform(ffmpeg, file, safeBuckets) }.getOrNull()
}

private fun extractWavWaveform(file: File, buckets: Int): AudioWaveform? {
    AudioSystem.getAudioInputStream(file).use { rawStream ->
        val base = rawStream.format
        val pcmFormat = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            base.sampleRate.takeIf { it > 0f } ?: 44100f,
            16,
            1,
            2,
            base.sampleRate.takeIf { it > 0f } ?: 44100f,
            false,
        )
        val pcmStream = if (
            base.encoding == AudioFormat.Encoding.PCM_SIGNED &&
            base.sampleSizeInBits == 16 &&
            base.channels == 1 &&
            !base.isBigEndian
        ) {
            rawStream
        } else {
            AudioSystem.getAudioInputStream(pcmFormat, rawStream)
        }
        val bytes = pcmStream.use { it.readAllBytes() }
        val sampleRate = pcmFormat.sampleRate.toDouble().coerceAtLeast(1.0)
        return waveformFromMono16Le(bytes, sampleRate, buckets)
    }
}

private fun extractFfmpegWaveform(ffmpeg: String, file: File, buckets: Int): AudioWaveform? {
    val sampleRate = 8000
    val proc = ProcessBuilder(
        ffmpeg,
        "-v", "error",
        "-i", file.absolutePath,
        "-vn",
        "-ac", "1",
        "-ar", sampleRate.toString(),
        "-f", "s16le",
        "pipe:1",
    ).redirectErrorStream(false).start()
    val stdout = ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    proc.inputStream.use { input ->
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n > 0) stdout.write(buf, 0, n)
        }
    }
    val finished = proc.waitFor(20, TimeUnit.SECONDS)
    if (!finished) {
        proc.destroyForcibly()
        return null
    }
    if (proc.exitValue() != 0) return null
    return waveformFromMono16Le(stdout.toByteArray(), sampleRate.toDouble(), buckets)
}

internal fun waveformFromMono16Le(
    pcmBytes: ByteArray,
    sampleRate: Double,
    buckets: Int,
): AudioWaveform? {
    val totalSamples = pcmBytes.size / 2
    if (totalSamples <= 0 || buckets <= 0 || sampleRate <= 0.0) return null
    val peaks = FloatArray(buckets)
    val sumSq = DoubleArray(buckets)
    val counts = IntArray(buckets)
    for (i in 0 until totalSamples) {
        val lo = pcmBytes[i * 2].toInt() and 0xFF
        val hi = pcmBytes[i * 2 + 1].toInt()
        val sample = (hi shl 8) or lo
        val amp = min(1f, abs(sample) / 32768f)
        val b = ((i.toLong() * buckets) / totalSamples).toInt().coerceIn(0, buckets - 1)
        if (amp > peaks[b]) peaks[b] = amp
        sumSq[b] += amp.toDouble() * amp.toDouble()
        counts[b] += 1
    }
    val maxPeak = peaks.maxOrNull() ?: 0f
    val scale = if (maxPeak > 0.02f && maxPeak < 0.85f) min(1f / maxPeak, 3f) else 1f
    val rms = FloatArray(buckets)
    for (b in 0 until buckets) {
        val p = (peaks[b] * scale).coerceIn(0f, 1f)
        peaks[b] = p
        val r = if (counts[b] > 0) (sqrt(sumSq[b] / counts[b]) * scale).toFloat() else 0f
        rms[b] = r.coerceIn(0f, p)
    }
    val durationMillis = ((totalSamples.toDouble() / sampleRate) * 1000.0).roundToLong().coerceAtLeast(0L)
    return AudioWaveform(peaks = peaks, rms = rms, durationMillis = durationMillis)
}
