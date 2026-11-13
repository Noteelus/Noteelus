package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import kotlin.math.roundToInt

// A gif larger than this many pixels, once decoded down to the size it shows at, shows its first
// frame only
private const val MAX_PLAYED_PIXELS = 4_000_000L

// Android 9 and later decode a gif with the platform's animated decoder, which reads its frames from
// the file as they are due, at the size it shows at. Android 8 shows its first frame, as Coil
// decodes it
internal actual fun openNoteeGif(path: String, maxWidth: Int?, maxHeight: Int?): NoteeGifPlayer? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    return openAnimatedGif(path, maxWidth, maxHeight)
}

@RequiresApi(Build.VERSION_CODES.P)
private fun openAnimatedGif(path: String, maxWidth: Int?, maxHeight: Int?): NoteeGifPlayer? {
    val drawable = runCatching {
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            // Never larger than its file, nor than the place it shows in
            val scale = listOfNotNull(
                maxWidth?.let { it / width.toFloat() },
                maxHeight?.let { it / height.toFloat() },
            ).minOrNull()?.coerceAtMost(1f) ?: 1f
            if (scale < 1f) decoder.setTargetSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
        }
    }.getOrNull() as? AnimatedImageDrawable ?: return null
    val pixels = drawable.intrinsicWidth.toLong() * drawable.intrinsicHeight
    if (pixels <= 0 || pixels > MAX_PLAYED_PIXELS) return null
    return AnimatedGifPlayer(drawable)
}

// The platform's drawable plays the gif by itself: drawn on the pane's hardware canvas, its frames
// change on the render thread at their delays, the loops its file says, with nothing composed or
// drawn again. Stopped, it keeps its frame; started again, it begins at its first frame
@RequiresApi(Build.VERSION_CODES.P)
private class AnimatedGifPlayer(private val drawable: AnimatedImageDrawable) : NoteeGifPlayer {
    private val handler = Handler(Looper.getMainLooper())

    // A canvas of software asks the drawable to draw again at each frame: it does so through this
    private var invalidations by mutableIntStateOf(0)

    init {
        drawable.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                invalidations++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                handler.postAtTime(what, `when`)
            }

            override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                handler.removeCallbacks(what)
            }
        }
    }

    override fun DrawScope.drawFrame(size: Size): Boolean {
        invalidations
        val right = size.width.roundToInt()
        val bottom = size.height.roundToInt()
        val bounds = drawable.bounds
        if (bounds.right != right || bounds.bottom != bottom || bounds.left != 0 || bounds.top != 0) drawable.setBounds(0, 0, right, bottom)
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
        return true
    }

    // Told by the drawable each time it ends: by itself once it has played as many times as its file
    // says, and after each stop() too. Registered once and never taken away: the drawable posts
    // its end to its listeners later, and one taken away meanwhile leaves it a list that is null,
    // which stops the app (seen on Android 15). Registered at the first play, on the main thread:
    // the thread that opens the file has no looper, and the drawable refuses a listener from it
    private var ended: CompletableDeferred<Unit>? = null
    private var endsOfAStop = 0
    private var isListening = false

    private fun listen() {
        if (isListening) return
        isListening = true
        drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
            override fun onAnimationEnd(drawable: Drawable) {
                if (endsOfAStop > 0) endsOfAStop-- else ended?.complete(Unit)
            }
        })
    }

    override suspend fun play() {
        listen()
        val end = CompletableDeferred<Unit>()
        ended = end
        try {
            drawable.start()
            end.await()
        } finally {
            ended = null
            stop()
        }
    }

    // A drawable stopped while it runs tells its end, which is not the end of its file
    private fun stop() {
        if (!drawable.isRunning) return
        endsOfAStop++
        drawable.stop()
    }

    // start() begins at the first frame
    override fun rewind() {}

    override fun close() {
        stop()
        drawable.callback = null
        handler.removeCallbacksAndMessages(null)
    }
}
