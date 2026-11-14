package com.melanoxy.noteelus.data.services

import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The system's own MediaPlayer plays a video inside the note. Its pictures go to a TextureView,
// which scrolls and is clipped with the pane, where a SurfaceView would draw over it. A video it
// cannot read throws in load, and the pane opens it in the system's player instead
class MediaVideoPlayer : VideoPlayer {

    override fun playsItself(name: String) = true

    override suspend fun posterOf(path: String, maxWidth: Int): VideoPoster? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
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
            retriever.release()
        }
    }

    override suspend fun load(path: String): Video = withContext(Dispatchers.IO) {
        val player = MediaPlayer()
        try {
            player.setDataSource(path)
            player.prepare()
        } catch (e: Exception) {
            player.release()
            throw e
        }
        MediaVideo(player)
    }
}

// Called on the main thread only, as a Sound is: the flag keeps a view that goes after the release
// from touching the released player
private class MediaVideo(private val player: MediaPlayer) : Video {

    private var isReleased = false
    // The surface the player draws on now: a view that goes after another took the player keeps
    // its hands off it (the pane's card and the large view hand the video to each other)
    private var current: Surface? = null

    override val durationMillis get() = if (isReleased) 0L else player.duration.toLong()
    override val positionMillis get() = if (isReleased) 0L else player.currentPosition.toLong()
    override val isPlaying get() = !isReleased && player.isPlaying
    override fun play() = player.start()
    override fun pause() = player.pause()

    override fun release() {
        isReleased = true
        player.release()
    }

    @Composable
    override fun Picture(modifier: Modifier) {
        AndroidView(
            modifier = modifier,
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
