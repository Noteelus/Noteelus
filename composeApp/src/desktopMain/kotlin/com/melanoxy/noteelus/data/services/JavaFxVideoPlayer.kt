package com.melanoxy.noteelus.data.services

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
import javafx.animation.AnimationTimer
import javafx.application.Platform
import javafx.scene.Group
import javafx.scene.Scene
import javafx.scene.SnapshotParameters
import javafx.scene.image.PixelFormat
import javafx.scene.image.WritableImage
import javafx.scene.media.Media
import javafx.scene.media.MediaException
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.util.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

// How long a video may take to open, and its first picture to show
private const val OPEN_TIMEOUT_MILLIS = 10_000L
private const val STREAM_OPEN_TIMEOUT_MILLIS = 30_000L

// How many times a video's opening is tried before it is said unreadable, and the wait between two
internal const val OPEN_TRIES = 3
internal const val OPEN_RETRY_MILLIS = 150L

// How long a player may take to let its file go
private const val LET_GO_TIMEOUT_MILLIS = 5_000L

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

    override val supportsStreaming: Boolean = true

    // The video plays without sound until its picture at atMillis is drawn, then is let go
    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        if (!playsItself(path)) return null
        val video = open(path)
        try {
            // A file of sound only has no picture to wait for
            if (video.width <= 0 || video.height <= 0) return null
            video.fitTo(maxWidth)
            val picture = video.pictureAt(atMillis)
            return VideoPoster(picture, video.width, video.height, video.durationMillis)
        } finally {
            // Whoever asked for the picture may delete the file next: the player has let it go by then
            withContext(NonCancellable) { video.letGo() }
        }
    }

    override suspend fun load(path: String): Video = open(path)

    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video {
        if (!playsItself(name)) {
            runCatching { source.close() }
            throw IllegalArgumentException("Unsupported streaming format: $name")
        }
        var server: LocalVideoStreamServer? = null
        return try {
            startJavaFx()
            val turn = withContext(Dispatchers.IO) { mp4QuarterTurnOf(source) }
            server = LocalVideoStreamServer(name, source)
            val activeServer = server
            val mediaUri = activeServer.url
            val targetFile = sourcePath?.let { File(it).absoluteFile }
            val loaded = openedInTries {
                val video = withContext(JavaFx) {
                    JavaFxVideo(mediaUri, file = targetFile, turn = turn)
                }
                try {
                    withTimeoutOrNull(STREAM_OPEN_TIMEOUT_MILLIS) { video.ready.await() }
                        ?: error("The streaming video did not open")
                } catch (e: Exception) {
                    AppDiagnostics.recordError(
                        tag = "javafx",
                        event = "stream_open_attempt_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${source.size} mediaType=${(e as? MediaException)?.type}",
                        throwable = e,
                    )
                    withContext(NonCancellable) { video.letGo() }
                    throw e
                }
                video
            }
            loaded.attachOnRelease { activeServer.close() }
            loaded
        } catch (t: Throwable) {
            if (t !is kotlinx.coroutines.CancellationException) {
                AppDiagnostics.recordError(
                    tag = "javafx",
                    event = "stream_open_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${source.size} mediaType=${(t as? MediaException)?.type}",
                    throwable = t,
                )
            }
            if (server != null) runCatching { server.close() } else runCatching { source.close() }
            throw t
        }
    }

    override suspend fun posterOfStream(name: String, source: RandomAccessByteSource, maxWidth: Int, atMillis: Long): VideoPoster? {
        if (!playsItself(name)) {
            runCatching { source.close() }
            return null
        }
        val video = loadStream(name, source) as JavaFxVideo
        return try {
            if (video.width <= 0 || video.height <= 0) return null
            video.fitTo(maxWidth)
            val picture = video.pictureAt(atMillis)
            VideoPoster(picture, video.width, video.height, video.durationMillis)
        } catch (e: Exception) {
            if (e !is kotlinx.coroutines.CancellationException) {
                AppDiagnostics.recordError(
                    tag = "javafx",
                    event = "stream_poster_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${source.size}",
                    throwable = e,
                )
            }
            throw e
        } finally {
            withContext(NonCancellable) { video.letGo() }
        }
    }

    override suspend fun thumbnailsOf(path: String, timestampsMillis: List<Long>, maxWidth: Int): List<ImageBitmap?> {
        if (!playsItself(path) || timestampsMillis.isEmpty()) return emptyList()
        val video = open(path)
        return try {
            if (video.width <= 0 || video.height <= 0) return emptyList()
            video.fitTo(maxWidth)
            timestampsMillis.map { ts ->
                currentCoroutineContext().ensureActive()
                runCatching { video.pictureAt(ts) }.getOrNull()
            }
        } finally {
            withContext(NonCancellable) { video.letGo() }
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
        val video = loadStream(name, source) as JavaFxVideo
        return try {
            if (video.width <= 0 || video.height <= 0) return emptyList()
            video.fitTo(maxWidth)
            timestampsMillis.map { ts ->
                currentCoroutineContext().ensureActive()
                runCatching { video.pictureAt(ts) }.getOrNull()
            }
        } finally {
            withContext(NonCancellable) { video.letGo() }
        }
    }

    private suspend fun open(path: String): JavaFxVideo {
        startJavaFx()
        val file = File(path).absoluteFile
        val turn = withContext(Dispatchers.IO) { mp4QuarterTurnOf(file) }
        return openedInTries { openedOnce(file, turn) }
    }

    private suspend fun openedOnce(file: File, turn: Int): JavaFxVideo {
        val video = withContext(JavaFx) { JavaFxVideo(file.toURI().toString(), file = file, turn = turn) }
        try {
            // A timeout is an error, not a cancellation, so that the pane opens the video in the
            // system's player instead
            withTimeoutOrNull(OPEN_TIMEOUT_MILLIS) { video.ready.await() } ?: error("The video did not open")
        } catch (e: Exception) {
            if (e !is kotlinx.coroutines.CancellationException) {
                AppDiagnostics.recordError(
                    tag = "javafx",
                    event = "file_open_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} size=${file.length()} mediaType=${(e as? MediaException)?.type}",
                    throwable = e,
                )
            }
            // Let go before the next try, or before the caller does anything with the file
            withContext(NonCancellable) { video.letGo() }
            throw e
        }
        return video
    }
}

// A video's opening, tried again after a short wait when the player refuses the file: on Windows
// Media Foundation now and then says ERROR_MEDIA_INVALID of a file it reads a moment later. Only a
// refusal is tried again, never an opening that timed out, which already waited long. After the
// last try the video cannot be read, and the last refusal says why
internal suspend fun <T> openedInTries(
    tries: Int = OPEN_TRIES,
    waitMillis: Long = OPEN_RETRY_MILLIS,
    isRefusal: (Exception) -> Boolean = { it is MediaException },
    open: suspend () -> T,
): T {
    var attempt = 1
    while (true) {
        try {
            return open()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (attempt >= tries || !isRefusal(e)) throw e
        }
        attempt++
        delay(waitMillis)
    }
}

// The videos whose player still holds its file: from their opening until JavaFX has disposed of it
private val heldVideos = ConcurrentHashMap.newKeySet<JavaFxVideo>()

// How many players hold a file now
internal val heldVideoCount: Int get() = heldVideos.size

// Before a video's file is deleted, or the folder it is in: every player of that file, or every
// player when no file is named, is let go, and its disposal waited for. On Windows a file a player
// still holds cannot be deleted. With no video open it does nothing, and never starts JavaFX
suspend fun letGoOfVideos(path: String? = null) {
    letGoOfMacVideos(path)
    letGoOfSounds(path)
    if (heldVideos.isEmpty()) return
    val root = path?.let { File(it).absoluteFile.toPath().normalize() }
    heldVideos.filter {
        root == null || (it.file != null && it.file.toPath().normalize().startsWith(root))
    }.forEach { it.letGo() }
}

// The JavaFX thread, which alone touches a player or a view
internal object JavaFx : CoroutineDispatcher() {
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

internal suspend fun startJavaFx() = withContext(Dispatchers.IO) { javaFxStarted }

// One picture of the video, a new object each time, so that the pane draws again
private class Frame(val bitmap: ImageBitmap)

// A video opened by JavaFX, made on its thread. The getters of Sound are read on the pane's thread:
// they read what the JavaFX thread last wrote. JavaFX ignores the turn a phone records with a
// portrait video: the view is turned by it, and its pictures are copied turned
private class JavaFxVideo(
    mediaUri: String,
    val file: File?,
    private val turn: Int,
) : Video {

    private val releaseHook = AtomicReference<(() -> Unit)?>(null)

    val ready = CompletableDeferred<Unit>()

    // Completed once JavaFX has disposed of the player, which then no longer holds the file
    private val gone = CompletableDeferred<Unit>()

    private val media = Media(mediaUri)
    private val player = MediaPlayer(media)
    private val view = MediaView(player).apply {
        isPreserveRatio = true
        rotate = turn.toDouble()
    }
    private val isTurned = turn % 180 != 0

    private val framesFlow = MutableStateFlow<Frame?>(null)
    val frames: StateFlow<Frame?> = framesFlow

    @Volatile override var width = 0
    @Volatile override var height = 0
    @Volatile private var duration = 0L
    @Volatile private var position = 0L
    @Volatile private var playing = false
    @Volatile private var capturingPoster = false
    @Volatile private var isReleased = false
    @Volatile private var pendingSeekMillis: Long? = null
    private var pendingSeekUntilNanos = 0L
    private var refreshUntilNanos = 0L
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
            if (isReleased) {
                stop()
                return
            }
            val time = player.currentTime
            val timeMs = time.toMillis().takeIf { it.isFinite() }?.toLong() ?: 0L
            if (playing || capturingPoster) {
                val pending = pendingSeekMillis
                if (pending != null) {
                    if (abs(timeMs - pending) <= 500L || now >= pendingSeekUntilNanos) {
                        pendingSeekMillis = null
                        position = timeMs
                    }
                } else if (playing) {
                    position = timeMs
                }
                if (time != copiedAt && time.toMillis() >= 0) copyPicture(time)
            } else {
                if (time != copiedAt && time.toMillis() >= 0) copyPicture(time)
                if (now >= refreshUntilNanos) stop()
            }
        }
    }

    init {
        heldVideos += this
        // A MediaView only draws inside a scene, which no window shows
        Scene(Group(view))
        player.setOnReady {
            width = if (isTurned) media.height else media.width
            height = if (isTurned) media.width else media.height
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

    override fun seekTo(positionMillis: Long) {
        val target = positionMillis.coerceIn(0L, duration.coerceAtLeast(0L))
        position = target
        pendingSeekMillis = target
        pendingSeekUntilNanos = System.nanoTime() + 400_000_000L
        Platform.runLater {
            if (isReleased) return@runLater
            if (target < duration) atTheEnd = false
            player.seek(Duration.millis(target.toDouble()))
            copiedAt = null
            if (!playing) {
                refreshUntilNanos = System.nanoTime() + 400_000_000L
                pulses.start()
            }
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
        Thread({ runCatching { hook() } }, "noteelus-video-release").apply {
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
                pulses.stop()
                runCatching { player.stop() }
                view.mediaPlayer = null
                player.dispose()
            } finally {
                heldVideos -= this
                gone.complete(Unit)
            }
        }
    }

    override suspend fun captureCurrentFrame(): ImageBitmap? {
        if (isReleased) return null
        return withContext(JavaFx) {
            if (isReleased) return@withContext null
            val image = snapshot ?: view.snapshot(transparent, null)
            if (image.width < 1 || image.height < 1) return@withContext null
            val pixels = pixelsOf(image)
            val middle = (image.height.toInt() / 2 * image.width.toInt() + image.width.toInt() / 2) * 4
            if (middle + 3 >= pixels.size || pixels[middle + 3] == 0.toByte()) return@withContext null
            Bitmap().apply { allocPixels(infoOf(image)) }.also { it.installPixels(pixels) }.asComposeImageBitmap()
        }
    }

    // Released, and its disposal waited for: after it the player no longer holds the file
    suspend fun letGo() {
        release()
        withTimeoutOrNull(LET_GO_TIMEOUT_MILLIS) { gone.await() }
    }

    // The pictures are copied at the width they show at, never wider than the video. A turned
    // view shows its height across
    fun fitTo(shownWidth: Int, shownHeight: Int = 0) {
        Platform.runLater {
            val targetWidth = if (shownHeight > 0 && width > 0 && height > 0) {
                minOf(shownWidth, (shownHeight.toDouble() * width / height).roundToInt())
            } else {
                shownWidth
            }
            val fit = targetWidth.coerceIn(1, minOf(width.takeIf { it > 0 } ?: MAX_PICTURE_WIDTH, MAX_PICTURE_WIDTH)).toDouble()
            if ((if (isTurned) view.fitHeight else view.fitWidth) != fit) {
                if (isTurned) view.fitHeight = fit else view.fitWidth = fit
                snapshot = null
                copiedAt = null
            }
        }
    }

    // Plays without sound until a picture is copied: a paused player has drawn none yet. The
    // picture is a copy of its own, as the buffers are written again by the next ones
    suspend fun firstPicture(): ImageBitmap {
        capturingPoster = true
        try {
            withContext(JavaFx) {
                player.isMute = true
                player.play()
                pulses.start()
            }
            withTimeoutOrNull(OPEN_TIMEOUT_MILLIS) { frames.filterNotNull().first() } ?: error("The video drew no picture")
            return withContext(JavaFx) {
                player.pause()
                pulses.stop()
                val image = checkNotNull(snapshot)
                Bitmap().apply { allocPixels(infoOf(image)) }.also { it.installPixels(pixelsOf(image)) }.asComposeImageBitmap()
            }
        } finally {
            capturingPoster = false
        }
    }

    suspend fun pictureAt(atMillis: Long): ImageBitmap {
        if (atMillis <= 0L) return firstPicture()
        val maxTarget = if (duration > 100L) duration - 50L else duration.coerceAtLeast(0L)
        val target = atMillis.coerceIn(0L, maxTarget)
        capturingPoster = true
        try {
            framesFlow.value = null
            pendingSeekMillis = target
            pendingSeekUntilNanos = System.nanoTime() + 1_500_000_000L
            withContext(JavaFx) {
                player.isMute = true
                player.seek(Duration.millis(target.toDouble()))
                copiedAt = null
                player.play()
                pulses.start()
            }
            val sought = withTimeoutOrNull(2_500L) {
                frames.first { it != null && pendingSeekMillis == null }
            }
            if (sought == null) {
                withTimeoutOrNull(OPEN_TIMEOUT_MILLIS) { frames.filterNotNull().first() }
                    ?: error("The video drew no picture")
            }
            return withContext(JavaFx) {
                player.pause()
                pulses.stop()
                val image = checkNotNull(snapshot)
                Bitmap().apply { allocPixels(infoOf(image)) }.also { it.installPixels(pixelsOf(image)) }.asComposeImageBitmap()
            }
        } finally {
            pendingSeekMillis = null
            capturingPoster = false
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

// The quarter turns, clockwise, that the matrix of an mp4's or a mov's picture track asks for, as
// a phone writes for a video filmed upright: 0, 90, 180 or 270. 0 when the file says none or is
// not read. Only the boxes on the way are read, never the pictures
internal fun mp4QuarterTurnOf(file: File): Int = try {
    RandomAccessFile(file, "r").use { input ->
        mp4QuarterTurnOf(object : Mp4Cursor {
            override val length: Long = input.length()
            override fun readFully(position: Long, buffer: ByteArray) {
                input.seek(position)
                input.readFully(buffer)
            }
        })
    }
} catch (_: Exception) {
    0
}

internal fun mp4QuarterTurnOf(source: RandomAccessByteSource): Int = try {
    mp4QuarterTurnOf(object : Mp4Cursor {
        override val length: Long = source.size
        override fun readFully(position: Long, buffer: ByteArray) {
            var read = 0
            while (read < buffer.size) {
                val n = source.readAt(position + read, buffer, read, buffer.size - read)
                if (n <= 0) throw IOException("unexpected EOF")
                read += n
            }
        }
    })
} catch (_: Exception) {
    0
}

private interface Mp4Cursor {
    val length: Long
    fun readFully(position: Long, buffer: ByteArray)
    fun readInt(position: Long): Int {
        val b = ByteArray(4)
        readFully(position, b)
        return ((b[0].toInt() and 0xFF) shl 24) or
            ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or
            (b[3].toInt() and 0xFF)
    }
    fun readLong(position: Long): Long {
        val b = ByteArray(8)
        readFully(position, b)
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (b[i].toLong() and 0xFFL)
        return v
    }
    fun readUnsignedByte(position: Long): Int {
        val b = ByteArray(1)
        readFully(position, b)
        return b[0].toInt() and 0xFF
    }
}

private fun mp4QuarterTurnOf(input: Mp4Cursor): Int {
    val moov = boxesOf(input, 0L, input.length).firstOrNull { it.type == "moov" } ?: return 0
    return boxesOf(input, moov.start, moov.end).filter { it.type == "trak" }.firstNotNullOfOrNull { trak ->
        boxesOf(input, trak.start, trak.end).firstOrNull { it.type == "tkhd" }?.let { quarterTurnOf(input, it) }
    } ?: 0
}

private class Mp4Box(val type: String, val start: Long, val end: Long)

// The boxes from start to end: each is its size, its four letters, and what it holds
private fun boxesOf(input: Mp4Cursor, from: Long, to: Long): List<Mp4Box> {
    val boxes = mutableListOf<Mp4Box>()
    var at = from
    while (at + 8 <= to) {
        var size = input.readInt(at).toLong() and 0xFFFFFFFFL
        val type = ByteArray(4).also { input.readFully(at + 4, it) }.decodeToString()
        var header = 8L
        if (size == 1L) {
            if (at + 16 > to) break
            size = input.readLong(at + 8)
            header = 16L
        } else if (size == 0L) {
            size = to - at
        }
        if (size < header || at + size > to) break
        boxes += Mp4Box(type, at + header, at + size)
        at += size
    }
    return boxes
}

// A track's header: its matrix, after the times, then its width. A track of sound has no width,
// and asks for no turn
private fun quarterTurnOf(input: Mp4Cursor, tkhd: Mp4Box): Int? {
    val version = input.readUnsignedByte(tkhd.start)
    val matrixAt = tkhd.start + 4 + (if (version == 1) 32 else 20) + 16
    if (matrixAt + 44 > tkhd.end) return null
    val a = input.readInt(matrixAt)
    val b = input.readInt(matrixAt + 4)
    if (input.readInt(matrixAt + 36) == 0) return null
    val degrees = Math.toDegrees(atan2(b.toDouble(), a.toDouble())).roundToInt()
    return ((degrees + 360 + 45) / 90 * 90) % 360
}
