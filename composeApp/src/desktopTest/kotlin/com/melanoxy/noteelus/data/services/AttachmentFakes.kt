package com.melanoxy.noteelus.data.services

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import java.util.concurrent.CopyOnWriteArrayList

// Never the system's app, which would open on the screen: it keeps the paths it was asked to open
class RecordingFileOpener : FileOpener {

    val opened = CopyOnWriteArrayList<String>()

    @Volatile
    var fails = false // as when no app opens the kind

    override suspend fun open(path: String) {
        opened += path
        check(!fails) { "No app for this file" }
    }
}

// Sounds that play silently, with the time a test gives them
class FakeSoundPlayer : SoundPlayer {

    class FakeSound(val path: String) : Sound {
        @Volatile var isReleased = false
        @Volatile override var isPlaying = false
        @Volatile override var positionMillis = 0L
        @Volatile var volume = 1f
            private set
        @Volatile var isMuted = false
            private set
        override val durationMillis = 90_000L
        override fun play() { isPlaying = true }
        override fun pause() { isPlaying = false }
        override fun seekTo(positionMillis: Long) { this.positionMillis = positionMillis.coerceIn(0L, durationMillis) }
        override fun setVolume(volume: Float) { this.volume = volume.coerceIn(0f, 1f) }
        override fun setMuted(muted: Boolean) { this.isMuted = muted }
        override fun release() { isPlaying = false; isReleased = true }
    }

    val loaded = CopyOnWriteArrayList<FakeSound>()

    // The extensions this device cannot decode, as .m4a on the desktop
    val opensOutside = mutableSetOf<String>()

    override fun playsItself(name: String) = name.substringAfterLast('.').lowercase() !in opensOutside

    // Runs on the thread that loads, before the sound is read: a test holds it there as a long sound would
    @Volatile var beforeLoad: () -> Unit = {}

    override suspend fun load(path: String): Sound {
        beforeLoad()
        return FakeSound(path).also { loaded += it }
    }

    // The sounds that play now
    val playing get() = loaded.filter { it.isPlaying }.map { it.path }
}

// Videos that play silently, with the time a test gives them. Each shows as one plain colour: its
// first picture is green, and a playing one draws magenta
class FakeVideoPlayer : VideoPlayer {

    class FakeVideo(
        val path: String,
        override val width: Int = 1280,
        override val height: Int = 720,
    ) : Video {
        @Volatile var isReleased = false
        @Volatile override var isPlaying = false
        @Volatile override var positionMillis = 0L
        @Volatile var volume = 1f
            private set
        @Volatile var isMuted = false
            private set
        override val durationMillis = 75_000L
        override fun play() { isPlaying = true }
        override fun pause() { isPlaying = false }
        override fun seekTo(positionMillis: Long) { this.positionMillis = positionMillis.coerceIn(0L, durationMillis) }
        override fun setVolume(volume: Float) { this.volume = volume.coerceIn(0f, 1f) }
        override fun setMuted(muted: Boolean) { this.isMuted = muted }
        override fun release() { isPlaying = false; isReleased = true }

        @Composable
        override fun Picture(modifier: Modifier) = Box(modifier.background(PLAYING))
    }

    val loaded = CopyOnWriteArrayList<FakeVideo>()

    // The posters asked for, as the paths and the widths they were asked at
    val posters = CopyOnWriteArrayList<Pair<String, Int>>()

    // The extensions this device cannot decode, as .webm on the desktop
    val opensOutside = mutableSetOf<String>()

    // The size of every video, a phone's portrait one when a test says so
    @Volatile var size = 1280 to 720

    // How long a first picture takes to read, as a long video's on a slow disk
    @Volatile var posterMillis = 0L

    // Whether reading a first picture throws, as for a file the device cannot decode
    @Volatile var posterFails = false

    // A first picture drawn by a test, for the pictures it writes for the owner, instead of the plain green
    @Volatile var posterImage: ImageBitmap? = null

    override fun playsItself(name: String) = name.substringAfterLast('.').lowercase() !in opensOutside

    override suspend fun posterOf(path: String, maxWidth: Int): VideoPoster {
        posters += path to maxWidth
        kotlinx.coroutines.delay(posterMillis)
        fails?.let { throw it }
        check(!posterFails) { "The device cannot read this video" }
        val (width, height) = size
        return VideoPoster(posterImage ?: firstPicture(width, height), width, height, 75_000L)
    }

    // How long a video takes to open, as a large one's
    @Volatile var loadMillis = 0L

    // What reading a first picture and opening a video throw, as a player whose natives do not load
    @Volatile var fails: Throwable? = null

    override suspend fun load(path: String): Video {
        kotlinx.coroutines.delay(loadMillis)
        fails?.let { throw it }
        val (width, height) = size
        return FakeVideo(path, width, height).also { loaded += it }
    }

    // The videos that play now
    val playing get() = loaded.filter { it.isPlaying }.map { it.path }

    companion object {
        val FIRST_PICTURE = Color(0xFF00C853)
        val PLAYING = Color(0xFFD500F9)

        private fun firstPicture(width: Int, height: Int): ImageBitmap {
            val small = 64
            val bitmap = ImageBitmap(small, small * height / width)
            androidx.compose.ui.graphics.Canvas(bitmap).drawRect(
                0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), androidx.compose.ui.graphics.Paint().apply { color = FIRST_PICTURE })
            return bitmap
        }
    }
}
