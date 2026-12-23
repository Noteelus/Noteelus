package com.melanoxy.noteelus.data.notes.services

import android.app.Activity
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.AudioWaveform
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.FileKitNotInitializedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

// The app Android picks for the file's kind. The file stays in the app's own folder: another app
// reads it through the FileProvider of the manifest, for as long as it shows it. It opens from the
// activity FileKit holds, so it stays in the app's task
class IntentFileOpener : FileOpener {

    override suspend fun open(path: String) {
        val context = FileKit.currentContext ?: throw FileKitNotInitializedException()
        // The authority the manifest gives, from the package, so that it matches on every build
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(path.substringAfterLast('.', "").lowercase()) ?: "*/*"
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, type)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Only an activity can start one in its own task
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // No app for the kind throws ActivityNotFoundException, which the pane says
        withContext(Dispatchers.Main) { context.startActivity(view) }
    }
}

// MediaPlayer plays every sound the pane shows, .m4a included
class MediaSoundPlayer(private val vault: () -> ContainerVault? = { null }) : SoundPlayer {

    override fun playsItself(name: String) = true

    override val supportsStreaming: Boolean = true

    override suspend fun load(path: String): Sound = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val player = MediaPlayer()
        try {
            if (dataSource != null) {
                player.setDataSource(dataSource)
            } else {
                java.io.FileInputStream(path).use { player.setDataSource(it.fd) }
            }
            player.prepare()
        } catch (e: Throwable) {
            runCatching { player.release() }
            runCatching { dataSource?.close() }
            throw e
        }
        MediaSound(player, dataSource)
    }

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Sound =
        withContext(Dispatchers.IO) {
            val dataSource = RandomAccessMediaDataSource(source)
            val player = MediaPlayer()
            try {
                player.setDataSource(dataSource)
                player.prepare()
            } catch (e: Throwable) {
                runCatching { player.release() }
                runCatching { dataSource.close() }
                throw e
            }
            MediaSound(player, dataSource)
        }

    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? = withContext(Dispatchers.IO) {
        val safeBuckets = buckets.coerceIn(8, 2048)
        val dataSource = openSealedMediaDataSource(vault(), path)
        try {
            val durationMs = readDurationMs(path, dataSource)
            extractAndroidWaveform(path, dataSource, safeBuckets, durationMs)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { dataSource?.close() }
        }
    }

    private fun readDurationMs(path: String, dataSource: MediaDataSource?): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            if (dataSource != null) {
                retriever.setDataSource(dataSource)
            } else {
                retriever.setDataSource(path)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractAndroidWaveform(
        path: String,
        dataSource: MediaDataSource?,
        buckets: Int,
        fallbackDurationMs: Long,
    ): AudioWaveform? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (dataSource != null) {
                extractor.setDataSource(dataSource)
            } else {
                extractor.setDataSource(path)
            }
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return null
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val formatDurUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else {
                fallbackDurationMs * 1000L
            }
            val durationMs = (formatDurUs / 1000L).coerceAtLeast(fallbackDurationMs)
            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val peaks = FloatArray(buckets)
            val sumSq = DoubleArray(buckets)
            val counts = IntArray(buckets)
            val info = MediaCodec.BufferInfo()
            var channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1
            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else 44100
            var inputDone = false
            var outputDone = false
            var decodedSamples = 0L
            var iterations = 0
            val maxIterations = 50_000

            while (!outputDone && iterations++ < maxIterations) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val size = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                    }
                    outIdx >= 0 -> {
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size >= 2) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val frameCount = shortBuf.remaining() / channels
                            val expectedFrames = if (durationMs > 0L) {
                                ((durationMs / 1000.0) * sampleRate).roundToLong().coerceAtLeast(1L)
                            } else 0L
                            val baseBucket = if (expectedFrames <= 0L && durationMs <= 0L) 0 else -1
                            for (f in 0 until frameCount) {
                                var framePeak = 0f
                                for (c in 0 until channels) {
                                    val s = shortBuf.get().toInt()
                                    val v = min(1f, abs(s) / 32768f)
                                    if (v > framePeak) framePeak = v
                                }
                                val bucket = if (expectedFrames > 0L) {
                                    ((decodedSamples * buckets) / expectedFrames).toInt().coerceIn(0, buckets - 1)
                                } else {
                                    baseBucket
                                }
                                if (framePeak > peaks[bucket]) peaks[bucket] = framePeak
                                sumSq[bucket] += framePeak.toDouble() * framePeak.toDouble()
                                counts[bucket] += 1
                                decodedSamples++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                    }
                }
            }

            if (decodedSamples <= 0L) return null
            val maxPeak = peaks.maxOrNull() ?: 0f
            val scale = if (maxPeak > 0.02f && maxPeak < 0.85f) min(1f / maxPeak, 3f) else 1f
            val rms = FloatArray(buckets)
            for (b in 0 until buckets) {
                val p = (peaks[b] * scale).coerceIn(0f, 1f)
                peaks[b] = p
                val r = if (counts[b] > 0) (sqrt(sumSq[b] / counts[b]) * scale).toFloat() else 0f
                rms[b] = r.coerceIn(0f, p)
            }
            val finalDurMs = durationMs.takeIf { it > 0L } ?: ((decodedSamples * 1000L) / sampleRate.toLong())
            return AudioWaveform(peaks = peaks, rms = rms, durationMillis = finalDurMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

// A MediaPlayer that has played to its end starts again from the beginning
private class MediaSound(
    private val player: MediaPlayer,
    private val dataSource: MediaDataSource?,
) : Sound {
    private var isReleased = false
    private var volume = 1f
    private var isMuted = false

    override val durationMillis get() = if (isReleased) 0L else player.duration.toLong()
    override val positionMillis get() = if (isReleased) 0L else player.currentPosition.toLong()
    override val isPlaying get() = !isReleased && player.isPlaying
    override fun play() = player.start()
    override fun pause() = player.pause()

    override fun seekTo(positionMillis: Long) {
        if (isReleased) return
        val target = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            player.seekTo(target, MediaPlayer.SEEK_CLOSEST)
        } else {
            player.seekTo(target.toInt())
        }
    }

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        applyAudio()
    }

    override fun setMuted(muted: Boolean) {
        this.isMuted = muted
        applyAudio()
    }

    override fun setLooping(looping: Boolean) {
        if (!isReleased) player.isLooping = looping
    }

    private fun applyAudio() {
        if (isReleased) return
        val effective = if (isMuted) 0f else volume
        player.setVolume(effective, effective)
    }

    override fun release() {
        isReleased = true
        try {
            player.release()
        } finally {
            runCatching { dataSource?.close() }
        }
    }
}
