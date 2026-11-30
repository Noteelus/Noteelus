package com.melanoxy.noteelus.data.services

import android.graphics.SurfaceTexture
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.melanoxy.noteelus.data.vault.ContainerVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// The system's own MediaPlayer plays a video inside the note. Its pictures go to a TextureView,
// which scrolls and is clipped with the pane, where a SurfaceView would draw over it. A video it
// cannot read throws in load, and the pane opens it in the system's player instead
class MediaVideoPlayer(private val vault: () -> ContainerVault? = { null }) : VideoPlayer {

    override fun playsItself(name: String) = true

    override suspend fun posterOf(path: String, maxWidth: Int): VideoPoster? = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val retriever = MediaMetadataRetriever()
        try {
            if (dataSource != null) retriever.setDataSource(dataSource) else retriever.setDataSource(path)
            fun number(key: Int) = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L
            val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
            val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
            // A phone stores a portrait video lying down, with a quarter turn to apply. The first
            // picture comes already turned
            val isTurned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0L
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxWidth, maxWidth)
            } else {
                retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            VideoPoster(
                picture = frame?.asImageBitmap(),
                width = if (isTurned) height else width,
                height = if (isTurned) width else height,
                durationMillis = number(MediaMetadataRetriever.METADATA_KEY_DURATION),
            )
        } finally {
            try {
                retriever.release()
            } finally {
                runCatching { dataSource?.close() }
            }
        }
    }

    override suspend fun load(path: String): Video = withContext(Dispatchers.IO) {
        val dataSource = openSealedMediaDataSource(vault(), path)
        val player = MediaPlayer()
        var isTurned = false
        try {
            if (dataSource != null) player.setDataSource(dataSource) else player.setDataSource(path)
            player.prepare()
            isTurned = readRotationTurned(path)
        } catch (e: Throwable) {
            runCatching { player.release() }
            runCatching { dataSource?.close() }
            throw e
        }
        MediaVideo(player, dataSource, isTurned)
    }

    private suspend fun readRotationTurned(path: String): Boolean {
        val rotationSource = openSealedMediaDataSource(vault(), path)
        val retriever = MediaMetadataRetriever()
        return try {
            runCatching {
                if (rotationSource != null) retriever.setDataSource(rotationSource) else retriever.setDataSource(path)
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
    private val dataSource: SealedMediaDataSource?,
    private val isTurned: Boolean,
) : Video {

    private var isReleased = false
    private var volume = 1f
    private var isMuted = false
    private var videoWidth by mutableIntStateOf(if (isTurned) player.videoHeight else player.videoWidth)
    private var videoHeight by mutableIntStateOf(if (isTurned) player.videoWidth else player.videoHeight)
    // The surface the player draws on now: a view that goes after another took the player keeps
    // its hands off it (the pane's card and the large view hand the video to each other)
    private var current: Surface? = null

    init {
        player.setOnVideoSizeChangedListener { _, w, h ->
            videoWidth = if (isTurned) h else w
            videoHeight = if (isTurned) w else h
        }
    }

    override val width get() = videoWidth
    override val height get() = videoHeight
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
                    TextureView(context).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            private var surface: Surface? = null

                            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                                if (isReleased) return
                                surface = Surface(texture).also {
                                    player.setSurface(it)
                                    current = it
                                }
                            }

                            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                                // The video goes on, its sound heard, until a view shows it again
                                if (!isReleased && current === surface) {
                                    player.setSurface(null)
                                    current = null
                                }
                                surface?.release()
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
