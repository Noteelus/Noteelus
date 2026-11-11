package com.melanoxy.noteelus.data.services

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import javafx.animation.AnimationTimer
import javafx.application.Platform
import javafx.scene.Group
import javafx.scene.Scene
import javafx.scene.SnapshotParameters
import javafx.scene.image.PixelFormat
import javafx.scene.image.WritableImage
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.util.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt

// How long a video may take to open, and its first picture to show
private const val OPEN_TIMEOUT_MILLIS = 10_000L

// The widest a video's pictures are copied into the pane, in pixels
private const val MAX_PICTURE_WIDTH = 1_920

// The pictures being drawn while the pane draws the last one, and the one written next
private const val PICTURE_BUFFERS = 3

// JavaFX Media plays a video inside the note with the system's own decoders, AVFoundation on the
// Mac and Media Foundation on Windows, of H.264 and AAC. Its pictures are drawn out of sight by a
// MediaView no window shows and copied into the pane, which draws them as it draws a picture: they
// scroll and are clipped with it. JavaFX reads no webm, mkv or avi: those open in the system's player
class JavaFxVideoPlayer : VideoPlayer {

    override fun playsItself(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("mp4", "m4v", "mov")

    // The video plays without sound until its first picture is drawn, then is let go
    override suspend fun posterOf(path: String, maxWidth: Int): VideoPoster? {
        if (!playsItself(path)) return null
        val video = open(path)
        try {
            video.fitTo(maxWidth)
            val picture = video.firstPicture()
            return VideoPoster(picture, video.width, video.height, video.durationMillis)
        } finally {
            video.release()
        }
    }

    override suspend fun load(path: String): Video = open(path)

    private suspend fun open(path: String): JavaFxVideo {
        startJavaFx()
        val video = withContext(JavaFx) { JavaFxVideo(path) }
        try {
            withTimeout(OPEN_TIMEOUT_MILLIS) { video.ready.await() }
        } catch (e: Exception) {
            video.release()
            throw e
        }
        return video
    }
}

// The JavaFX thread, which alone touches a player or a view
private object JavaFx : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = Platform.runLater(block)
}

// JavaFX starts once, the first time a video is opened, and stays for the next ones: the app has
// no JavaFX window, and without setImplicitExit(false) it would stop once its first player went
private val javaFxStarted by lazy {
    val started = CountDownLatch(1)
    try {
        Platform.startup { started.countDown() }
    } catch (e: IllegalStateException) {
        // Already started
        started.countDown()
    }
    Platform.setImplicitExit(false)
    check(started.await(OPEN_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) { "JavaFX did not start" }
}

private suspend fun startJavaFx() = withContext(Dispatchers.IO) { javaFxStarted }

// One picture of the video, a new object each time, so that the pane draws again
private class Frame(val bitmap: ImageBitmap)

// A video opened by JavaFX, made on its thread. The getters of Sound are read on the pane's thread:
// they read what the JavaFX thread last wrote
private class JavaFxVideo(path: String) : Video {

    val ready = CompletableDeferred<Unit>()

    private val media = Media(File(path).toURI().toString())
    private val player = MediaPlayer(media)
    private val view = MediaView(player).apply { isPreserveRatio = true }

    private val framesFlow = MutableStateFlow<Frame?>(null)
    val frames: StateFlow<Frame?> = framesFlow

    @Volatile var width = 0
    @Volatile var height = 0
    @Volatile private var duration = 0L
    @Volatile private var position = 0L
    @Volatile private var playing = false
    @Volatile private var isReleased = false
    private var atTheEnd = false

    // Written on the JavaFX thread only
    private val transparent = SnapshotParameters().apply { fill = Color.TRANSPARENT }
    private var snapshot: WritableImage? = null
    private var copiedAt: Duration? = null
    private val buffers = arrayOfNulls<Bitmap>(PICTURE_BUFFERS)
    private var next = 0

    // Each pulse of JavaFX while the video plays: a new picture of it is copied for the pane
    private val pulses = object : AnimationTimer() {
        override fun handle(now: Long) {
            val time = player.currentTime
            position = time.toMillis().toLong()
            if (time != copiedAt && time.toMillis() > 0) copyPicture(time)
        }
    }

    init {
        // A MediaView only draws inside a scene, which no window shows
        Scene(Group(view))
        player.setOnReady {
            width = media.width
            height = media.height
            duration = media.duration.toMillis().takeIf { it.isFinite() }?.toLong() ?: 0L
            fitTo(width)
            ready.complete(Unit)
        }
        player.setOnError { ready.completeExceptionally(player.error ?: IllegalStateException("The video cannot be read")) }
        player.setOnEndOfMedia {
            playing = false
            atTheEnd = true
            player.pause()
            position = duration
            pulses.stop()
        }
    }

    override val durationMillis get() = duration
    override val positionMillis get() = position
    override val isPlaying get() = playing

    override fun play() {
        playing = true
        Platform.runLater {
            if (isReleased) return@runLater
            if (atTheEnd) {
                player.seek(Duration.ZERO)
                atTheEnd = false
            }
            player.play()
            pulses.start()
        }
    }

    override fun pause() {
        playing = false
        Platform.runLater {
            if (isReleased) return@runLater
            player.pause()
            pulses.stop()
        }
    }

    override fun release() {
        playing = false
        isReleased = true
        Platform.runLater {
            pulses.stop()
            player.dispose()
        }
    }

    // The pictures are copied at the width they show at, never wider than the video
    fun fitTo(shownWidth: Int) {
        Platform.runLater {
            val fit = shownWidth.coerceIn(1, minOf(width.takeIf { it > 0 } ?: MAX_PICTURE_WIDTH, MAX_PICTURE_WIDTH))
            if (view.fitWidth != fit.toDouble()) {
                view.fitWidth = fit.toDouble()
                copiedAt = null
            }
        }
    }

    // Plays without sound until a picture is copied: a paused player has drawn none yet. The
    // picture is a copy of its own, as the buffers are written again by the next ones
    suspend fun firstPicture(): ImageBitmap {
        withContext(JavaFx) {
            player.isMute = true
            player.play()
            pulses.start()
        }
        withTimeout(OPEN_TIMEOUT_MILLIS) { frames.filterNotNull().first() }
        return withContext(JavaFx) {
            player.pause()
            pulses.stop()
            val image = checkNotNull(snapshot)
            Bitmap().apply { allocPixels(infoOf(image)) }.also { it.installPixels(pixelsOf(image)) }.asComposeImageBitmap()
        }
    }

    private fun copyPicture(time: Duration) {
        val image = view.snapshot(transparent, snapshot)
        snapshot = image
        if (image.width < 1 || image.height < 1) return
        // The clock of the video moves a moment before the view has drawn its first picture: until
        // then the view is transparent, where a picture of a video never is
        val pixels = pixelsOf(image)
        val middle = (image.height.toInt() / 2 * image.width.toInt() + image.width.toInt() / 2) * 4
        if (pixels[middle + 3] == 0.toByte()) return
        val bitmap = buffers[next]?.takeIf { it.width == image.width.toInt() && it.height == image.height.toInt() }
            ?: Bitmap().apply { allocPixels(infoOf(image)) }.also { buffers[next] = it }
        next = (next + 1) % PICTURE_BUFFERS
        bitmap.installPixels(pixels)
        bitmap.notifyPixelsChanged()
        copiedAt = time
        framesFlow.value = Frame(bitmap.asComposeImageBitmap())
    }

    private fun infoOf(image: WritableImage) = ImageInfo.makeN32(image.width.toInt(), image.height.toInt(), ColorAlphaType.PREMUL)

    // In the order of the pane's pictures, blue first, as on the Mac and Windows
    private fun pixelsOf(image: WritableImage): ByteArray {
        val w = image.width.toInt()
        val h = image.height.toInt()
        return ByteArray(w * h * 4).also { image.pixelReader.getPixels(0, 0, w, h, PixelFormat.getByteBgraPreInstance(), it, 0, w * 4) }
    }

    @Composable
    override fun Picture(modifier: Modifier) {
        val frame by frames.collectAsState()
        Canvas(modifier.onSizeChanged { fitTo(it.width) }) {
            val shown = frame ?: return@Canvas
            drawImage(shown.bitmap, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        }
    }
}
