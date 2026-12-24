package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.AnimationDisposalMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

// A gif larger than this many pixels shows its first frame only: each of the few frames kept would
// take 4 bytes a pixel
private const val MAX_PLAYED_PIXELS = 4_000_000L

// A frame said to last no more than this lasts DEFAULT_FRAME_MILLIS, as browsers play it
private const val SHORTEST_FRAME_MILLIS = 10
private const val DEFAULT_FRAME_MILLIS = 100

// Skia's repetition count of a gif that loops for ever
private const val LOOPS_FOR_EVER = -1

// A frame drawn at less than half its size is drawn from a smaller copy of it, so that it does not
// shimmer as it plays
private val SMALLER = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

// The frames every open gif holds now, apart from the bitmap each decodes in: two a gif at most,
// none once it is closed. The tests read it
internal val noteeGifFramesHeld = AtomicInteger()

// The file is read into memory whole, as the pictures are, but its frames are not: Skia's own
// codec decodes them one after the other into one bitmap, each on top of the one before. The first
// frame is decoded here: a file whose first frame does not decode is a picture
internal actual fun openNoteeGif(path: String, maxWidth: Int?, maxHeight: Int?): NoteeGifPlayer? {
    val codec = runCatching {
        val bytes = File(path).readBytes()
        Data.makeFromBytes(bytes).use { Codec.makeFromData(it) }
    }.getOrNull() ?: return null
    val player = runCatching {
        val isPlayed = codec.frameCount > 1 && codec.width > 0 && codec.height > 0 &&
            codec.width.toLong() * codec.height <= MAX_PLAYED_PIXELS
        if (isPlayed) SkiaGifPlayer(path, codec) else null
    }.getOrNull()
    if (player == null) {
        runCatching { codec.close() }
        return null
    }
    if (!player.decodeAhead(0)) {
        player.close()
        return null
    }
    return player
}

// Plays a gif with the frames' clock of the window: a frame is due once the one before has shown
// for its delay, read on the frames' time, which the tests move by hand. Between two frames it
// sleeps and asks the window for no frame. One frame is decoded ahead, off the main thread, while
// the one before shows; at most three are kept: the shown one, the next, and the bitmap they are
// decoded in
private class SkiaGifPlayer(private val path: String, private val codec: Codec) : NoteeGifPlayer {
    private val frames = codec.framesInfo
    private val loops = codec.repetitionCount

    // The frames that play: fewer than the file says once one of them did not decode, as in a file
    // cut short, which then plays the frames before it
    private var count = frames.size

    // What the frames are decoded into, each on the composition of those before. Only the decoding
    // touches it, one frame at a time
    private val canvas = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(codec.width, codec.height)) }
    private var decodedIndex = -1

    // The frame drawn now: a copy of the bitmap, which the drawing may keep as long as it needs
    private var shown by mutableStateOf<Image?>(null)
    private var shownIndex = -1

    // The next frame, decoded while the one before shows. Written by the decoding, which play waits for
    private var ahead: Image? = null
    private var aheadIndex = -1
    private var played = 0
    private var isClosed = false

    override fun DrawScope.drawFrame(size: Size): Boolean {
        val image = shown ?: return false
        drawContext.canvas.nativeCanvas.drawImageRect(
            image,
            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            Rect.makeWH(size.width, size.height),
            if (image.width > 2 * size.width) SMALLER else SamplingMode.LINEAR,
            null,
            true,
        )
        return true
    }

    override suspend fun play() {
        // When the frame shown now ends; after a pause it shows for its whole delay again
        var due = -1L
        while (true) {
            val next = if (shownIndex < 0) 0 else (shownIndex + 1) % count
            val isLoop = next == 0 && shownIndex >= 0
            if (isLoop && loops != LOOPS_FOR_EVER && played >= loops) return
            if (aheadIndex != next) {
                // The frame is kept by the thread that decodes it: a pause that comes meanwhile
                // throws what withContext returns away. It stays for the next play, or for close
                val isDecoded = withContext(NonCancellable + Dispatchers.Default) { decodeAhead(next) }
                if (!isDecoded) {
                    if (next < 2) return
                    count = next
                    continue
                }
            }
            val image = ahead ?: return
            var now = withFrameNanos { it }
            if (shownIndex < 0) due = now else if (due < 0) due = now + delayNanosOf(shownIndex)
            while (now < due) {
                delay((due - now + 999_999) / 1_000_000)
                now = withFrameNanos { it }
            }
            val before = shown
            shown = image
            ahead = null
            aheadIndex = -1
            free(before)
            if (isLoop) played++
            shownIndex = next
            noteeGifProbe?.shown(path, next)
            // Frames keep their rhythm; one far behind, as after the machine slept, starts again now
            val step = delayNanosOf(next)
            due = if (now - due > step) now + step else due + step
        }
    }

    override fun rewind() {
        played = 0
        shownIndex = -1
    }

    // Decodes the frame at index, on the composition of those before it, and keeps it as the next
    // one to show. False when it cannot be decoded
    fun decodeAhead(index: Int): Boolean {
        val decoded = runCatching {
            val frame = frames[index]
            val required = frame.requiredFrame
            when {
                required < 0 -> {
                    canvas.erase(0)
                    codec.readPixels(canvas, index)
                }
                // The usual case: on the frame before, which the bitmap holds
                decodedIndex == index - 1 && required <= index - 1 && frames[index - 1].disposalMethod != AnimationDisposalMode.RESTORE_PREVIOUS ->
                    codec.readPixels(canvas, index, index - 1)
                // Skia decodes the frames it needs first
                else -> {
                    canvas.erase(0)
                    codec.readPixels(canvas, index)
                }
            }
            decodedIndex = index
            Image.makeFromBitmap(canvas)
        }.getOrNull()
        if (decoded == null) {
            // What the bitmap holds now is no frame to build the next one on
            decodedIndex = -1
            return false
        }
        noteeGifFramesHeld.incrementAndGet()
        free(ahead)
        ahead = decoded
        aheadIndex = index
        noteeGifProbe?.decoded(path, index)
        return true
    }

    private fun free(image: Image?) {
        if (image == null) return
        image.close()
        noteeGifFramesHeld.decrementAndGet()
    }

    private fun delayNanosOf(index: Int): Long {
        val millis = frames[index].duration
        return (if (millis <= SHORTEST_FRAME_MILLIS) DEFAULT_FRAME_MILLIS else millis) * 1_000_000L
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        free(shown)
        shown = null
        free(ahead)
        ahead = null
        aheadIndex = -1
        canvas.close()
        codec.close()
    }
}
