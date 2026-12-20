package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import com.melanoxy.noteelus.data.services.webInMemoryFileSystem
import kotlinx.coroutines.delay
import okio.Path.Companion.toPath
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

private const val MAX_PLAYED_PIXELS = 4_000_000L
private const val SHORTEST_FRAME_MILLIS = 10
private const val DEFAULT_FRAME_MILLIS = 100
private const val LOOPS_FOR_EVER = -1
private val SMALLER = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

internal actual fun openNoteeGif(path: String, maxWidth: Int?, maxHeight: Int?): NoteeGifPlayer? {
    val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath()) ?: return null
    val data = runCatching { Data.makeFromBytes(bytes) }.getOrNull() ?: return null
    val codec = try {
        runCatching { Codec.makeFromData(data) }.getOrNull()
    } finally {
        runCatching { data.close() }
    } ?: return null
    val isPlayed = runCatching {
        codec.frameCount > 1 && codec.width > 0 && codec.height > 0 &&
            codec.width.toLong() * codec.height <= MAX_PLAYED_PIXELS
    }.getOrDefault(false)
    if (!isPlayed) {
        runCatching { codec.close() }
        return null
    }
    return runCatching { WebSkiaGifPlayer(codec) }.getOrElse {
        runCatching { codec.close() }
        null
    }
}

private class WebSkiaGifPlayer(private val codec: Codec) : NoteeGifPlayer {
    private val info = ImageInfo.makeN32Premul(codec.width, codec.height)
    private val bitmap = Bitmap().apply { allocPixels(info) }
    private val frames = Array(codec.frameCount) { codec.getFrameInfo(it) }
    private var currentImage by mutableStateOf<Image?>(null)
    private var closed = false
    private var frameIndex = 0
    private var loopCount = 0
    private val maxLoops = codec.repetitionCount

    init {
        decodeFrame(0)
    }

    private fun decodeFrame(index: Int) {
        if (closed) return
        if (index == 0) {
            bitmap.erase(0)
        } else {
            val prev = frames[index - 1]
            if (prev.disposalMethod == AnimationDisposalMode.RESTORE_BG_COLOR) {
                bitmap.erase(0)
            }
        }
        codec.readPixels(bitmap, index)
        val next = Image.makeFromBitmap(bitmap)
        val old = currentImage
        currentImage = next
        runCatching { old?.close() }
    }

    override fun DrawScope.drawFrame(size: Size): Boolean {
        val img = currentImage ?: return false
        val dst = Rect.makeWH(size.width, size.height)
        val src = Rect.makeWH(img.width.toFloat(), img.height.toFloat())
        val sampling = if (size.width < img.width * 0.5f) SMALLER else SamplingMode.LINEAR
        drawContext.canvas.nativeCanvas.drawImageRect(img, src, dst, sampling, null, true)
        return true
    }

    override suspend fun play() {
        while (!closed) {
            val durationMs = frames[frameIndex].duration.let {
                if (it <= SHORTEST_FRAME_MILLIS) DEFAULT_FRAME_MILLIS else it
            }
            delay(durationMs.toLong())
            if (closed) break
            val next = frameIndex + 1
            if (next >= frames.size) {
                if (maxLoops != LOOPS_FOR_EVER && ++loopCount > maxLoops) break
                frameIndex = 0
            } else {
                frameIndex = next
            }
            withFrameNanos { decodeFrame(frameIndex) }
        }
    }

    override fun rewind() {
        if (closed) return
        frameIndex = 0
        loopCount = 0
        decodeFrame(0)
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { currentImage?.close() }
        currentImage = null
        runCatching { bitmap.close() }
        runCatching { codec.close() }
    }
}
