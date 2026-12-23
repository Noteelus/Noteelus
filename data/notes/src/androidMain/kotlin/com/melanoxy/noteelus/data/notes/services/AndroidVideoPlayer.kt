package com.melanoxy.noteelus.data.notes.services

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.AndroidExoFrameExtractor
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
import com.melanoxy.noteelus.core.drive.asThreadSafeSource
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

// Buffer targets for Media3 ExoPlayer:
// - Remote Drive streams pre-buffer 2s before starting, hold up to 50s ahead in ExoPlayer's
//   SampleQueue, and rebuffer 4s cleanly on mobile network dips instead of stuttering/dropping frames.
// - Local (plain or sealed) files start quickly (250ms) while still keeping 5..15s demuxed ahead of
//   AES-GCM decryption and I/O jitter.
private const val STREAM_MIN_BUFFER_MS = 15_000
private const val STREAM_MAX_BUFFER_MS = 50_000
private const val STREAM_BUFFER_FOR_PLAYBACK_MS = 2_000
private const val STREAM_BUFFER_AFTER_REBUFFER_MS = 4_000

private const val LOCAL_MIN_BUFFER_MS = 5_000
private const val LOCAL_MAX_BUFFER_MS = 15_000
private const val LOCAL_BUFFER_FOR_PLAYBACK_MS = 250
private const val LOCAL_BUFFER_AFTER_REBUFFER_MS = 500

// In-process Media3 ExoPlayer plays local, encrypted, and progressive Drive videos inside the note
// and in the large view. Pictures render onto a TextureView so scrolling and clipping follow Compose,
// and ExoPlayer's DefaultLoadControl + Loader thread decouple network/cipher I/O from frame rendering.
@OptIn(UnstableApi::class)
class MediaVideoPlayer(
    private val context: Context,
    private val vault: () -> ContainerVault? = { null },
) : VideoPlayer {

    private val appContext = context.applicationContext

    override fun playsItself(name: String) = true

    override val supportsStreaming: Boolean = true

    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        val currentVault = vault()
        if (currentVault != null && currentVault.isSealedPath(path) && !currentVault.isSealedFilePresent(path)) {
            return null
        }
        var retrieverError: Throwable? = null
        val retrieverPoster = withContext(Dispatchers.IO) {
            val dataSource = openSealedMediaDataSource(vault(), path)
            val retriever = MediaMetadataRetriever()
            try {
                if (dataSource != null) {
                    retriever.setDataSource(dataSource)
                } else {
                    java.io.FileInputStream(path).use { retriever.setDataSource(it.fd) }
                }
                posterFromRetriever(retriever, maxWidth, atMillis)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                retrieverError = t
                null
            } finally {
                try {
                    retriever.release()
                } finally {
                    runCatching { dataSource?.close() }
                }
            }
        }
        if (retrieverPoster != null && retrieverPoster.picture != null && retrieverPoster.durationMillis > 0L) {
            return retrieverPoster
        }
        val fallbackPoster = extractPosterWithExo(path, maxWidth, atMillis)
        if (fallbackPoster != null) return fallbackPoster
        if (retrieverPoster != null) return retrieverPoster
        retrieverError?.let { throw it }
        return null
    }

    override suspend fun posterOfStream(
        name: String,
        source: RandomAccessByteSource,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster? {
        try {
            var retrieverError: Throwable? = null
            val retrieverPoster = withContext(Dispatchers.IO) {
                val dataSource = RandomAccessMediaDataSource(NonClosingByteSource(source), closeUnderlying = false)
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(dataSource)
                    posterFromRetriever(retriever, maxWidth, atMillis)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    retrieverError = t
                    null
                } finally {
                    try {
                        retriever.release()
                    } finally {
                        runCatching { dataSource.close() }
                    }
                }
            }
            if (retrieverPoster != null && retrieverPoster.picture != null && retrieverPoster.durationMillis > 0L) {
                return retrieverPoster
            }
            val fallbackPoster = AndroidExoFrameExtractor.extractPoster(
                appContext = appContext,
                uri = Uri.parse("noteelus-stream://${Uri.encode(name)}"),
                dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(source, isNetwork = true) },
                maxWidth = maxWidth,
                atMillis = atMillis,
                isRemoteStream = true,
            )
            if (fallbackPoster != null) return fallbackPoster
            if (retrieverPoster != null) return retrieverPoster
            retrieverError?.let { throw it }
            return null
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { source.close() }
            }
        }
    }

    override suspend fun thumbnailsOf(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (timestampsMillis.isEmpty()) return emptyList()
        val currentVault = vault()
        if (currentVault != null && currentVault.isSealedPath(path) && !currentVault.isSealedFilePresent(path)) {
            return emptyList()
        }
        var retrieverError: Throwable? = null
        val retrieverThumbs = withContext(Dispatchers.IO) {
            val dataSource = openSealedMediaDataSource(vault(), path)
            val retriever = MediaMetadataRetriever()
            try {
                if (dataSource != null) {
                    retriever.setDataSource(dataSource)
                } else {
                    java.io.FileInputStream(path).use { retriever.setDataSource(it.fd) }
                }
                thumbnailsFromRetriever(retriever, timestampsMillis, maxWidth)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                retrieverError = t
                emptyList()
            } finally {
                try {
                    retriever.release()
                } finally {
                    runCatching { dataSource?.close() }
                }
            }
        }
        if (retrieverThumbs.any { it != null }) return retrieverThumbs
        val fallbackThumbs = extractThumbnailsWithExo(path, timestampsMillis, maxWidth)
        if (fallbackThumbs.any { it != null }) return fallbackThumbs
        if (retrieverThumbs.isNotEmpty()) return retrieverThumbs
        retrieverError?.let { throw it }
        return emptyList()
    }

    override suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        if (timestampsMillis.isEmpty()) {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { source.close() } }
            return emptyList()
        }
        try {
            var retrieverError: Throwable? = null
            val retrieverThumbs = withContext(Dispatchers.IO) {
                val dataSource = RandomAccessMediaDataSource(NonClosingByteSource(source), closeUnderlying = false)
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(dataSource)
                    thumbnailsFromRetriever(retriever, timestampsMillis, maxWidth)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    retrieverError = t
                    emptyList()
                } finally {
                    try {
                        retriever.release()
                    } finally {
                        runCatching { dataSource.close() }
                    }
                }
            }
            if (retrieverThumbs.any { it != null }) return retrieverThumbs
            val fallbackThumbs = AndroidExoFrameExtractor.extractThumbnails(
                appContext = appContext,
                uri = Uri.parse("noteelus-stream://${Uri.encode(name)}"),
                dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(source, isNetwork = true) },
                timestampsMillis = timestampsMillis,
                maxWidth = maxWidth,
                isRemoteStream = true,
            )
            if (fallbackThumbs.any { it != null }) return fallbackThumbs
            if (retrieverThumbs.isNotEmpty()) return retrieverThumbs
            retrieverError?.let { throw it }
            return emptyList()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { source.close() }
            }
        }
    }

    private suspend fun openSealedSource(path: String): RandomAccessByteSource? = withContext(Dispatchers.IO) {
        val currentVault = vault()
        if (currentVault != null && currentVault.isSealedPath(path)) {
            val reader = currentVault.openSealedFileReader(path)
                ?: throw IOException("sealed media cannot be opened")
            reader.asThreadSafeSource()
        } else {
            null
        }
    }

    private suspend fun extractPosterWithExo(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        val sealedSource = runCatching { openSealedSource(path) }.getOrElse { e ->
            if (e is CancellationException) throw e
            return null
        }
        return try {
            if (sealedSource != null) {
                AndroidExoFrameExtractor.extractPoster(
                    appContext = appContext,
                    uri = Uri.parse("noteelus-sealed://${Uri.encode(path.substringAfterLast('/'))}"),
                    dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(sealedSource, isNetwork = false) },
                    maxWidth = maxWidth,
                    atMillis = atMillis,
                    isRemoteStream = false,
                )
            } else {
                AndroidExoFrameExtractor.extractPoster(
                    appContext = appContext,
                    uri = Uri.fromFile(File(path)),
                    dataSourceFactory = FileDataSource.Factory(),
                    maxWidth = maxWidth,
                    atMillis = atMillis,
                    isRemoteStream = false,
                )
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { sealedSource?.close() }
            }
        }
    }

    private suspend fun extractThumbnailsWithExo(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        val sealedSource = runCatching { openSealedSource(path) }.getOrElse { e ->
            if (e is CancellationException) throw e
            return emptyList()
        }
        return try {
            if (sealedSource != null) {
                AndroidExoFrameExtractor.extractThumbnails(
                    appContext = appContext,
                    uri = Uri.parse("noteelus-sealed://${Uri.encode(path.substringAfterLast('/'))}"),
                    dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(sealedSource, isNetwork = false) },
                    timestampsMillis = timestampsMillis,
                    maxWidth = maxWidth,
                    isRemoteStream = false,
                )
            } else {
                AndroidExoFrameExtractor.extractThumbnails(
                    appContext = appContext,
                    uri = Uri.fromFile(File(path)),
                    dataSourceFactory = FileDataSource.Factory(),
                    timestampsMillis = timestampsMillis,
                    maxWidth = maxWidth,
                    isRemoteStream = false,
                )
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { sealedSource?.close() }
            }
        }
    }

    private fun posterFromRetriever(
        retriever: MediaMetadataRetriever,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster {
        fun number(key: Int) = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L
        val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        // A phone stores a portrait video lying down, with a quarter turn to apply. The first
        // picture comes already turned
        val isTurned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
        val duration = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val targetMs = if (duration > 100L && atMillis >= duration) duration - 50L else atMillis.coerceAtLeast(0L)
        val timeUs = targetMs * 1_000L
        val option = if (targetMs > 0L) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        val frame = extractFrame(retriever, timeUs, option, maxWidth)
            ?: if (option != MediaMetadataRetriever.OPTION_CLOSEST_SYNC) {
                extractFrame(retriever, timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxWidth)
            } else null
        return VideoPoster(
            picture = frame?.asImageBitmap(),
            width = if (isTurned) height else width,
            height = if (isTurned) width else height,
            durationMillis = duration,
        )
    }

    private suspend fun thumbnailsFromRetriever(
        retriever: MediaMetadataRetriever,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        return timestampsMillis.map { ts ->
            currentCoroutineContext().ensureActive()
            val targetMs = if (duration > 100L && ts >= duration) duration - 50L else ts.coerceAtLeast(0L)
            extractFrame(
                retriever,
                targetMs * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxWidth,
            )?.asImageBitmap()
        }
    }

    private fun extractFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        option: Int,
        maxWidth: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val scaled = runCatching {
                retriever.getScaledFrameAtTime(timeUs, option, maxWidth, maxWidth)
            }.getOrNull()
            if (scaled != null) return scaled
        }
        val raw = runCatching { retriever.getFrameAtTime(timeUs, option) }.getOrNull() ?: return null
        if (maxWidth <= 0 || (raw.width <= maxWidth && raw.height <= maxWidth)) return raw
        val scale = maxWidth.toFloat() / maxOf(raw.width, raw.height).toFloat()
        val dstW = (raw.width * scale).roundToInt().coerceAtLeast(1)
        val dstH = (raw.height * scale).roundToInt().coerceAtLeast(1)
        return runCatching {
            Bitmap.createScaledBitmap(raw, dstW, dstH, true).also {
                if (it !== raw) raw.recycle()
            }
        }.getOrDefault(raw)
    }

    override suspend fun load(path: String): Video {
        val currentVault = vault()
        val sealedSource: RandomAccessByteSource? = withContext(Dispatchers.IO) {
            if (currentVault != null && currentVault.isSealedPath(path)) {
                val reader = currentVault.openSealedFileReader(path)
                    ?: throw IOException("sealed media cannot be opened")
                reader.asThreadSafeSource()
            } else {
                null
            }
        }
        return try {
            if (sealedSource != null) {
                prepareExoVideo(
                    uri = Uri.parse("noteelus-sealed://${Uri.encode(path.substringAfterLast('/'))}"),
                    dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(sealedSource, isNetwork = false) },
                    ownedSource = sealedSource,
                    isRemoteStream = false,
                )
            } else {
                prepareExoVideo(
                    uri = Uri.fromFile(File(path)),
                    dataSourceFactory = FileDataSource.Factory(),
                    ownedSource = null,
                    isRemoteStream = false,
                )
            }
        } catch (e: Throwable) {
            if (e !is CancellationException) {
                AppDiagnostics.recordError(
                    tag = "android-video",
                    event = "load_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(path)} sealedStream=${sealedSource != null}",
                    throwable = e,
                )
            }
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { sealedSource?.close() }
            }
            throw e
        }
    }

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video {
        return try {
            prepareExoVideo(
                uri = Uri.parse("noteelus-stream://${Uri.encode(name)}"),
                dataSourceFactory = DataSource.Factory { RandomAccessExoDataSource(source, isNetwork = true) },
                ownedSource = source,
                isRemoteStream = true,
            )
        } catch (e: Throwable) {
            if (e !is CancellationException) {
                AppDiagnostics.recordError(
                    tag = "android-video",
                    event = "stream_load_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${runCatching { source.size }.getOrNull()}",
                    throwable = e,
                )
            }
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { source.close() }
            }
            throw e
        }
    }

    private suspend fun prepareExoVideo(
        uri: Uri,
        dataSourceFactory: DataSource.Factory,
        ownedSource: RandomAccessByteSource?,
        isRemoteStream: Boolean,
    ): ExoVideo {
        val ready = CompletableDeferred<Unit>()
        val player = withContext(Dispatchers.Main) {
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    if (isRemoteStream) STREAM_MIN_BUFFER_MS else LOCAL_MIN_BUFFER_MS,
                    if (isRemoteStream) STREAM_MAX_BUFFER_MS else LOCAL_MAX_BUFFER_MS,
                    if (isRemoteStream) STREAM_BUFFER_FOR_PLAYBACK_MS else LOCAL_BUFFER_FOR_PLAYBACK_MS,
                    if (isRemoteStream) STREAM_BUFFER_AFTER_REBUFFER_MS else LOCAL_BUFFER_AFTER_REBUFFER_MS,
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            ExoPlayer.Builder(appContext)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
                .build()
        }

        val prepareListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                    ready.complete(Unit)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                ready.completeExceptionally(error)
            }
        }

        try {
            withContext(Dispatchers.Main) {
                player.addListener(prepareListener)
                val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory, DefaultExtractorsFactory())
                    .createMediaSource(MediaItem.fromUri(uri))
                player.playWhenReady = false
                player.setMediaSource(mediaSource)
                player.prepare()
            }
            ready.await()
            return withContext(Dispatchers.Main) {
                player.removeListener(prepareListener)
                ExoVideo(player, ownedSource)
            }
        } catch (t: Throwable) {
            // Abort the backing source BEFORE player.release() so ExoPlayer's Loader thread
            // unblocks immediately instead of stalling player.release() on a network read.
            ownedSource?.let { src ->
                withContext(NonCancellable + Dispatchers.IO) { runCatching { src.close() } }
            }
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching { player.removeListener(prepareListener) }
                runCatching { player.release() }
            }
            throw t
        }
    }
}

/**
 * In-process Media3 [DataSource] reading directly from a [RandomAccessByteSource] (Drive HTTP Range
 * cache or decrypted [com.melanoxy.noteelus.core.crypto.SealedFileReader]).
 * Intentionally does NOT close [source] in [close], because ExoPlayer opens and closes DataSource
 * instances across `moov` probes and seeks; [ExoVideo.release] closes [source] once on teardown.
 */
@OptIn(UnstableApi::class)
internal class RandomAccessExoDataSource(
    private val source: RandomAccessByteSource,
    isNetwork: Boolean,
) : BaseDataSource(isNetwork) {

    private var uri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val totalSize = try {
            source.size
        } catch (e: Exception) {
            throw IOException("Failed to read stream size", e)
        }
        if (dataSpec.position > totalSize) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        position = dataSpec.position
        val available = totalSize - position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, available)
        } else {
            available
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val want = minOf(length.toLong(), bytesRemaining).toInt()
        val read = try {
            source.readAt(position, buffer, offset, want)
        } catch (e: Exception) {
            throw IOException("Failed reading video stream at $position", e)
        }
        if (read <= 0) return C.RESULT_END_OF_INPUT
        position += read
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

// Called on the main thread (Compose UI / AttachmentActions). ExoPlayer's own Loader thread fetches,
// decrypts, and buffers ahead without ever blocking the main thread or starving MediaCodec.
@OptIn(UnstableApi::class)
private class ExoVideo(
    private val player: ExoPlayer,
    private val ownedSource: RandomAccessByteSource?,
) : Video {

    @Volatile
    private var isReleased = false
    @Volatile
    private var hasError = false
    @Volatile
    private var wantsPlay = false
    private var volume = 1f
    private var isMuted = false
    private var videoWidth by mutableIntStateOf(displayWidthOf(player.videoSize))
    private var videoHeight by mutableIntStateOf(displayHeightOf(player.videoSize))
    private var currentTextureView: TextureView? = null

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val w = displayWidthOf(videoSize)
            val h = displayHeightOf(videoSize)
            if (w > 0 && h > 0) {
                videoWidth = w
                videoHeight = h
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                wantsPlay = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            hasError = true
            wantsPlay = false
            AppDiagnostics.recordError(
                tag = "android-video",
                event = "playback_error",
                details = "code=${error.errorCodeName}",
                throwable = error,
            )
        }
    }

    init {
        player.addListener(listener)
    }

    override suspend fun captureCurrentFrame(): ImageBitmap? {
        if (isReleased || hasError) return null
        return withContext(Dispatchers.Main) {
            if (isReleased || hasError) return@withContext null
            val tv = currentTextureView ?: return@withContext null
            if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return@withContext null
            val scale = minOf(1f, 640f / maxOf(tv.width, tv.height))
            val dstW = (tv.width * scale).roundToInt().coerceAtLeast(1)
            val dstH = (tv.height * scale).roundToInt().coerceAtLeast(1)
            runCatching { tv.getBitmap(dstW, dstH)?.asImageBitmap() }.getOrNull()
        }
    }

    override val width get() = videoWidth
    override val height get() = videoHeight
    override val durationMillis: Long
        get() = if (isReleased || hasError) 0L else runCatching {
            val dur = player.duration
            if (dur == C.TIME_UNSET || dur < 0L) 0L else dur
        }.getOrDefault(0L)
    override val positionMillis: Long
        get() = if (isReleased || hasError) 0L else runCatching {
            val state = player.playbackState
            val dur = durationMillis
            if (state == Player.STATE_ENDED && dur > 0L) dur else player.currentPosition.coerceAtLeast(0L)
        }.getOrDefault(0L)
    override val isPlaying: Boolean
        get() = !isReleased && !hasError && runCatching {
            player.isPlaying || (wantsPlay && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE)
        }.getOrDefault(false)

    override fun play() {
        if (isReleased || hasError) return
        wantsPlay = true
        runCatching {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
    }

    override fun pause() {
        wantsPlay = false
        if (!isReleased && !hasError) {
            runCatching { player.pause() }
        }
    }

    override fun seekTo(positionMillis: Long) {
        if (isReleased || hasError) return
        val dur = durationMillis
        val target = if (dur > 0L) positionMillis.coerceIn(0L, dur) else positionMillis.coerceAtLeast(0L)
        runCatching { player.seekTo(target) }
    }

    override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        applyAudio()
    }

    override fun setMuted(muted: Boolean) {
        this.isMuted = muted
        applyAudio()
    }

    private fun applyAudio() {
        if (isReleased || hasError) return
        val effective = if (isMuted) 0f else volume
        runCatching { player.volume = effective }
    }

    override fun release() {
        if (isReleased) return
        wantsPlay = false
        isReleased = true
        val tv = currentTextureView
        currentTextureView = null
        // Abort the backing DriveRangeSource / SealedFileReader BEFORE player.release() so
        // ExoPlayer's Loader thread unwinds immediately instead of stalling the main thread.
        ownedSource?.let { src ->
            Thread({ runCatching { src.close() } }, "noteelus-exo-close").apply { isDaemon = true }.start()
        }
        runCatching {
            player.removeListener(listener)
            if (tv != null) player.clearVideoTextureView(tv)
            player.release()
        }
    }

    @Composable
    override fun Picture(modifier: Modifier) {
        val density = LocalDensity.current
        BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
            val w = videoWidth
            val h = videoHeight
            val viewModifier = if (w > 0 && h > 0 && constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
                val maxW = constraints.maxWidth.toFloat()
                val maxH = constraints.maxHeight.toFloat()
                val scale = minOf(maxW / w, maxH / h)
                val dstW = (w * scale).roundToInt().coerceAtLeast(1)
                val dstH = (h * scale).roundToInt().coerceAtLeast(1)
                with(density) { Modifier.size(dstW.toDp(), dstH.toDp()) }
            } else {
                Modifier.fillMaxSize()
            }
            AndroidView(
                modifier = viewModifier,
                factory = { ctx ->
                    TextureView(ctx).also { view ->
                        currentTextureView = view
                        if (!isReleased && !hasError) {
                            runCatching { player.setVideoTextureView(view) }
                        }
                    }
                },
                update = { view ->
                    if (!isReleased && !hasError && currentTextureView !== view) {
                        currentTextureView = view
                        runCatching { player.setVideoTextureView(view) }
                    }
                },
                onRelease = { view ->
                    if (currentTextureView === view) {
                        currentTextureView = null
                        if (!isReleased && !hasError) {
                            runCatching { player.clearVideoTextureView(view) }
                        }
                    }
                },
            )
        }
    }

    companion object {
        private fun displayWidthOf(size: VideoSize): Int {
            if (size.width <= 0 || size.height <= 0) return 0
            val turned = size.unappliedRotationDegrees % 180 != 0
            val rawW = if (turned) size.height else size.width
            return (rawW * size.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1)
        }

        private fun displayHeightOf(size: VideoSize): Int {
            if (size.width <= 0 || size.height <= 0) return 0
            val turned = size.unappliedRotationDegrees % 180 != 0
            return if (turned) size.width else size.height
        }
    }
}

private class NonClosingByteSource(private val delegate: RandomAccessByteSource) : RandomAccessByteSource {
    override val size: Long get() = delegate.size
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
        delegate.readAt(position, buffer, offset, length)
    override fun close() = Unit
}
