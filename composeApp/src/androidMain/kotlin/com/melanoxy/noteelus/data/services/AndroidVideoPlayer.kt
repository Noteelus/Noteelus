package com.melanoxy.noteelus.data.services

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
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
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.vault.ContainerVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// The system's own MediaPlayer plays a video inside the note. Its pictures go to a TextureView,
// which scrolls and is clipped with the pane, where a SurfaceView would draw over it. A video it
// cannot read throws in load, and the pane opens it in the system's player instead
class MediaVideoPlayer(private val vault: () -> ContainerVault? = { null }) : VideoPlayer {

    override fun playsItself(name: String) = true

    override val supportsStreaming: Boolean = true

    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val retriever = MediaMetadataRetriever()
        try {
            if (dataSource != null) {
                retriever.setDataSource(dataSource)
            } else {
                java.io.FileInputStream(path).use { retriever.setDataSource(it.fd) }
            }
            posterFromRetriever(retriever, maxWidth, atMillis)
        } finally {
            try {
                retriever.release()
            } finally {
                runCatching { dataSource?.close() }
            }
        }
    }

    override suspend fun posterOfStream(
        name: String,
        source: RandomAccessByteSource,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster? = withContext(Dispatchers.IO) {
        val dataSource = RandomAccessMediaDataSource(source)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(dataSource)
            posterFromRetriever(retriever, maxWidth, atMillis)
        } finally {
            try {
                retriever.release()
            } finally {
                runCatching { dataSource.close() }
            }
        }
    }

    override suspend fun thumbnailsOf(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> = withContext(Dispatchers.IO) {
        if (timestampsMillis.isEmpty()) return@withContext emptyList()
        val dataSource = openSealedMediaDataSource(vault(), path)
        val retriever = MediaMetadataRetriever()
        try {
            if (dataSource != null) {
                retriever.setDataSource(dataSource)
            } else {
                java.io.FileInputStream(path).use { retriever.setDataSource(it.fd) }
            }
            thumbnailsFromRetriever(retriever, timestampsMillis, maxWidth)
        } finally {
            try {
                retriever.release()
            } finally {
                runCatching { dataSource?.close() }
            }
        }
    }

    override suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> = withContext(Dispatchers.IO) {
        if (timestampsMillis.isEmpty()) {
            runCatching { source.close() }
            return@withContext emptyList()
        }
        val dataSource = RandomAccessMediaDataSource(source)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(dataSource)
            thumbnailsFromRetriever(retriever, timestampsMillis, maxWidth)
        } finally {
            try {
                retriever.release()
            } finally {
                runCatching { dataSource.close() }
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
    ): android.graphics.Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeUs, option, maxWidth, maxWidth)
        } else {
            retriever.getFrameAtTime(timeUs, option)
        }
    }.getOrNull()

    override suspend fun load(path: String): Video = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val player = MediaPlayer().apply { setAudioAttributes(mediaAudioAttributes()) }
        var isTurned = false
        try {
            if (dataSource != null) {
                player.setDataSource(dataSource)
            } else {
                java.io.FileInputStream(path).use { player.setDataSource(it.fd) }
            }
            player.prepare()
            isTurned = readRotationTurned(path)
        } catch (e: Throwable) {
            AppDiagnostics.recordError(
                tag = "android-video",
                event = "load_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(path)} sealedStream=${dataSource != null}",
                throwable = e,
            )
            runCatching { player.release() }
            runCatching { dataSource?.close() }
            throw e
        }
        MediaVideo(player, dataSource, isTurned)
    }

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video = withContext(Dispatchers.IO) {
        val isTurned = readStreamRotationTurned(source)
        val dataSource = RandomAccessMediaDataSource(source)
        val player = MediaPlayer().apply { setAudioAttributes(mediaAudioAttributes()) }
        try {
            player.setDataSource(dataSource)
            player.prepare()
        } catch (e: Throwable) {
            AppDiagnostics.recordError(
                tag = "android-video",
                event = "stream_load_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${runCatching { source.size }.getOrNull()}",
                throwable = e,
            )
            runCatching { player.release() }
            runCatching { dataSource.close() }
            throw e
        }
        MediaVideo(player, dataSource, isTurned)
    }

    private fun mediaAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()

    private fun readStreamRotationTurned(source: RandomAccessByteSource): Boolean {
        val probeSource = RandomAccessMediaDataSource(source, closeUnderlying = false)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(probeSource)
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toLongOrNull() ?: 0L
            rotation % 180L != 0L
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
            runCatching { probeSource.close() }
        }
    }

    private suspend fun readRotationTurned(path: String): Boolean {
        val rotationSource = openSealedMediaDataSource(vault(), path)
        val retriever = MediaMetadataRetriever()
        return try {
            runCatching {
                if (rotationSource != null) {
                    retriever.setDataSource(rotationSource)
                } else {
                    java.io.FileInputStream(path).use { retriever.setDataSource(it.fd) }
                }
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toLongOrNull() ?: 0L
                rotation % 180L != 0L
            }.getOrDefault(false)
        } finally {
            runCatching { retriever.release() }
            runCatching { rotationSource?.close() }
        }
    }
}

// Called on the main thread only, as a Sound is: the flag keeps a view that goes after the release
// from touching the released player
private class MediaVideo(
    private val player: MediaPlayer,
    private val dataSource: MediaDataSource?,
    private val isTurned: Boolean,
) : Video {

    override suspend fun captureCurrentFrame(): ImageBitmap? {
        if (isReleased || hasError) return null
        return withContext(Dispatchers.Main) {
            if (isReleased || hasError) return@withContext null
            val tv = textureView ?: return@withContext null
            if (!tv.isAvailable || tv.width <= 0 || tv.height <= 0) return@withContext null
            val scale = minOf(1f, 640f / maxOf(tv.width, tv.height))
            val dstW = (tv.width * scale).roundToInt().coerceAtLeast(1)
            val dstH = (tv.height * scale).roundToInt().coerceAtLeast(1)
            runCatching { tv.getBitmap(dstW, dstH)?.asImageBitmap() }.getOrNull()
        }
    }

    @Volatile
    private var isReleased = false
    @Volatile
    private var hasError = false
    @Volatile
    private var wantsPlay = false
    @Volatile
    private var buffering = false
    private var volume = 1f
    private var isMuted = false
    private var videoWidth by mutableIntStateOf(
        runCatching { if (isTurned) player.videoHeight else player.videoWidth }.getOrDefault(0),
    )
    private var videoHeight by mutableIntStateOf(
        runCatching { if (isTurned) player.videoWidth else player.videoHeight }.getOrDefault(0),
    )
    // The surface the player draws on now: a view that goes after another took the player keeps
    // its hands off it (the pane's card and the large view hand the video to each other)
    private var current: Surface? = null
    private var textureView: TextureView? = null

    init {
        player.setOnVideoSizeChangedListener { _, w, h ->
            videoWidth = if (isTurned) h else w
            videoHeight = if (isTurned) w else h
        }
        player.setOnCompletionListener {
            wantsPlay = false
            buffering = false
        }
        player.setOnInfoListener { _, what, _ ->
            when (what) {
                MediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                    buffering = true
                    true
                }
                MediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                    buffering = false
                    true
                }
                else -> false
            }
        }
        player.setOnErrorListener { _, what, extra ->
            hasError = true
            wantsPlay = false
            buffering = false
            AppDiagnostics.recordError(
                tag = "android-video",
                event = "playback_error",
                details = "what=$what extra=$extra",
            )
            true
        }
    }

    override val width get() = videoWidth
    override val height get() = videoHeight
    override val durationMillis
        get() = if (isReleased || hasError) 0L else runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    override val positionMillis
        get() = if (isReleased || hasError) 0L else runCatching { player.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    override val isPlaying
        get() = !isReleased && !hasError && (runCatching { player.isPlaying }.getOrDefault(false) || (wantsPlay && (current == null || buffering)))

    override fun play() {
        if (isReleased || hasError) return
        wantsPlay = true
        // Wait for TextureView's Surface before starting MediaCodec so playback never glitches or black-screens
        if (current != null) {
            runCatching { if (!player.isPlaying) player.start() }
        }
    }

    override fun pause() {
        wantsPlay = false
        buffering = false
        if (!isReleased && !hasError) {
            runCatching { if (player.isPlaying) player.pause() }
        }
    }

    override fun seekTo(positionMillis: Long) {
        if (isReleased || hasError) return
        val target = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L))
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(target, MediaPlayer.SEEK_CLOSEST)
            } else {
                player.seekTo(target.toInt())
            }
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

    private fun applyAudio() {
        if (isReleased || hasError) return
        val effective = if (isMuted) 0f else volume
        runCatching { player.setVolume(effective, effective) }
    }

    override fun release() {
        wantsPlay = false
        buffering = false
        isReleased = true
        textureView = null
        current = null
        try {
            runCatching { player.release() }
        } finally {
            runCatching { dataSource?.close() }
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
                factory = { context ->
                    TextureView(context).also { view ->
                        textureView = view
                        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            private var surface: Surface? = null

                            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                                if (isReleased || hasError) return
                                val created = Surface(texture)
                                val attached = runCatching {
                                    player.setSurface(created)
                                    true
                                }.getOrDefault(false)
                                if (!attached) {
                                    created.release()
                                    return
                                }
                                surface = created
                                current = created
                                if (wantsPlay && !isReleased && !hasError) {
                                    runCatching { if (!player.isPlaying) player.start() }
                                }
                            }

                            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                                // The video goes on, its sound heard, until a view shows it again
                                if (!isReleased && !hasError && current === surface) {
                                    runCatching { player.setSurface(null) }
                                }
                                if (current === surface) current = null
                                if (textureView === view) textureView = null
                                runCatching { surface?.release() }
                                surface = null
                                return true
                            }

                            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
                            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                        }
                    }
                }
            )
        }
    }
}
