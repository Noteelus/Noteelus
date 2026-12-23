package com.melanoxy.noteelus.testing.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.PdfDocumentInfo
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.PdfPageImage
import com.melanoxy.noteelus.core.platform.Sound
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.Video
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPoster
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

    // The posters asked for with their requested timestamps: (path, maxWidth, atMillis)
    val posterTimes = CopyOnWriteArrayList<Triple<String, Int, Long>>()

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

    // Optional per-timestamp frame generator for tests
    @Volatile var posterAtMillis: ((Long, Int, Int) -> ImageBitmap)? = null

    override fun playsItself(name: String) = name.substringAfterLast('.').lowercase() !in opensOutside

    override val supportsStreaming: Boolean = true

    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster {
        posters += path to maxWidth
        posterTimes += Triple(path, maxWidth, atMillis)
        kotlinx.coroutines.delay(posterMillis)
        fails?.let { throw it }
        check(!posterFails) { "The device cannot read this video" }
        val (width, height) = size
        val bitmap = posterAtMillis?.invoke(atMillis, width, height)
            ?: if (atMillis > 0L && posterImage == null) solidPicture(width, height, CUSTOM_POSTER)
            else posterImage ?: firstPicture(width, height)
        return VideoPoster(bitmap, width, height, 75_000L)
    }

    // A sealed video plays from its bytes in memory, under no file of its own
    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video {
        runCatching { source.close() }
        return load("stream:$name")
    }

    override suspend fun posterOfStream(
        name: String,
        source: RandomAccessByteSource,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster? {
        return try {
            posterOf("stream:$name", maxWidth, atMillis)
        } finally {
            runCatching { source.close() }
        }
    }

    override suspend fun thumbnailsOf(
        path: String,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        fails?.let { throw it }
        if (posterFails) return emptyList()
        val (width, height) = size
        return timestampsMillis.map { ts ->
            posterAtMillis?.invoke(ts, width, height)
                ?: if (ts > 0L) solidPicture(width, height, CUSTOM_POSTER) else firstPicture(width, height)
        }
    }

    override suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        return try {
            thumbnailsOf("stream:$name", timestampsMillis, maxWidth)
        } finally {
            runCatching { source.close() }
        }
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
        val CUSTOM_POSTER = Color(0xFF2979FF)
        val PLAYING = Color(0xFFD500F9)

        private fun firstPicture(width: Int, height: Int): ImageBitmap =
            solidPicture(width, height, FIRST_PICTURE)

        private fun solidPicture(width: Int, height: Int, color: Color): ImageBitmap {
            val small = 64
            val bitmap = ImageBitmap(small, small * height / width)
            androidx.compose.ui.graphics.Canvas(bitmap).drawRect(
                0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), androidx.compose.ui.graphics.Paint().apply { this.color = color })
            return bitmap
        }
    }
}

class FakePdfDocumentRenderer : PdfDocumentRenderer {
    @Volatile var supported: Boolean = true
    override val isSupported: Boolean get() = supported
    override val supportsBytes: Boolean = true

    val pageCountByPath = mutableMapOf<String, Int>()
    val failPaths = mutableSetOf<String>()
    val infoCalls = CopyOnWriteArrayList<String>()
    val renderCalls = CopyOnWriteArrayList<Triple<String, Int, Int>>()

    override suspend fun infoOf(path: String): PdfDocumentInfo? {
        infoCalls += path
        if (!supported || path in failPaths) return null
        val pages = pageCountByPath[path] ?: 3
        return PdfDocumentInfo(pageCount = pages, firstPageAspectRatio = 0.73f)
    }

    override suspend fun renderPage(path: String, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        renderCalls += Triple(path, pageIndex, maxWidthPx)
        if (!supported || path in failPaths) return null
        val pages = pageCountByPath[path] ?: 3
        if (pageIndex !in 0 until pages) return null
        val color = PAGE_COLORS[pageIndex % PAGE_COLORS.size]
        val w = maxWidthPx.coerceIn(64, 480)
        val h = (w / 0.73f).toInt().coerceAtLeast(64)
        val bitmap = ImageBitmap(w, h)
        androidx.compose.ui.graphics.Canvas(bitmap).drawRect(
            0f, 0f, w.toFloat(), h.toFloat(), androidx.compose.ui.graphics.Paint().apply { this.color = color }
        )
        return PdfPageImage(bitmap, w, h)
    }

    override suspend fun infoOfBytes(bytes: ByteArray): PdfDocumentInfo? {
        if (!supported || bytes.isEmpty()) return null
        return PdfDocumentInfo(pageCount = 2, firstPageAspectRatio = 0.73f)
    }

    override suspend fun renderPageBytes(bytes: ByteArray, pageIndex: Int, maxWidthPx: Int): PdfPageImage? {
        if (!supported || bytes.isEmpty() || pageIndex !in 0 until 2) return null
        val color = PAGE_COLORS[pageIndex % PAGE_COLORS.size]
        val w = maxWidthPx.coerceIn(64, 480)
        val h = (w / 0.73f).toInt().coerceAtLeast(64)
        val bitmap = ImageBitmap(w, h)
        androidx.compose.ui.graphics.Canvas(bitmap).drawRect(
            0f, 0f, w.toFloat(), h.toFloat(), androidx.compose.ui.graphics.Paint().apply { this.color = color }
        )
        return PdfPageImage(bitmap, w, h)
    }

    companion object {
        val PAGE_COLORS = listOf(Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFF4511E))
    }
}
