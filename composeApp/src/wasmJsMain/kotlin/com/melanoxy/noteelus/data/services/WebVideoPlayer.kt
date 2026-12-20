package com.melanoxy.noteelus.data.services

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path.Companion.toPath
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val WEB_VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "mov", "ogv")
private const val MAX_INLINE_VIDEO_FRAME_WIDTH = 960

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCreateVideoElement(
    blobUrl: String,
    onReady: (JsAny, Int, Int, Double) -> Unit,
    onError: (String) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var v = document.createElement('video');
            v.preload = 'auto';
            v.playsInline = true;
            v.muted = false;
            var settled = false;
            v.onloadeddata = function() {
                if (settled) return;
                settled = true;
                var dur = (isFinite(v.duration) && v.duration > 0) ? v.duration * 1000 : 0;
                onReady(v, v.videoWidth || 0, v.videoHeight || 0, dur);
            };
            v.onerror = function() {
                if (settled) return;
                settled = true;
                onError('video_load_failed');
            };
            v.src = blobUrl;
            v.load();
        } catch (e) {
            onError((e && e.message) ? String(e.message) : 'video_exception');
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsGrabVideoFrameRgba(
    video: JsAny,
    maxWidth: Int,
    onFrame: (JsAny?, Int, Int) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var vw = video.videoWidth || 0;
            var vh = video.videoHeight || 0;
            if (vw <= 0 || vh <= 0 || video.readyState < 2) {
                onFrame(null, 0, 0);
                return;
            }
            var scale = (maxWidth > 0 && vw > maxWidth) ? (maxWidth / vw) : 1;
            var tw = Math.max(1, Math.round(vw * scale));
            var th = Math.max(1, Math.round(vh * scale));
            var canvas = video.__noteelusCanvas;
            if (!canvas) {
                canvas = document.createElement('canvas');
                video.__noteelusCanvas = canvas;
            }
            if (canvas.width !== tw || canvas.height !== th) {
                canvas.width = tw;
                canvas.height = th;
            }
            var ctx = canvas.getContext('2d', { willReadFrequently: true });
            ctx.drawImage(video, 0, 0, tw, th);
            var imgData = ctx.getImageData(0, 0, tw, th);
            onFrame(new Uint8Array(imgData.data.buffer), tw, th);
        } catch (e) {
            onFrame(null, 0, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSeekAndGrabPoster(
    blobUrl: String,
    atSeconds: Double,
    maxWidth: Int,
    onDone: (JsAny?, Int, Int, Int, Int, Double) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var v = document.createElement('video');
            v.muted = true;
            v.playsInline = true;
            v.preload = 'auto';
            var settled = false;
            function finish(rgba, tw, th, vw, vh, durMs) {
                if (settled) return;
                settled = true;
                try { v.pause(); v.removeAttribute('src'); v.load(); } catch (_) {}
                onDone(rgba, tw, th, vw, vh, durMs);
            }
            v.onerror = function() { finish(null, 0, 0, 0, 0, 0); };
            v.onloadeddata = function() {
                var vw = v.videoWidth || 0;
                var vh = v.videoHeight || 0;
                var durMs = (isFinite(v.duration) && v.duration > 0) ? v.duration * 1000 : 0;
                function capture() {
                    try {
                        var scale = (maxWidth > 0 && vw > maxWidth) ? (maxWidth / vw) : 1;
                        var tw = Math.max(1, Math.round(vw * scale));
                        var th = Math.max(1, Math.round(vh * scale));
                        var c = document.createElement('canvas');
                        c.width = tw;
                        c.height = th;
                        var ctx = c.getContext('2d');
                        ctx.drawImage(v, 0, 0, tw, th);
                        var d = ctx.getImageData(0, 0, tw, th);
                        finish(new Uint8Array(d.data.buffer), tw, th, vw, vh, durMs);
                    } catch (_) {
                        finish(null, 0, 0, vw, vh, durMs);
                    }
                }
                if (atSeconds > 0.05 && isFinite(v.duration) && atSeconds < v.duration) {
                    v.onseeked = capture;
                    v.currentTime = atSeconds;
                } else {
                    capture();
                }
            };
            v.src = blobUrl;
            v.load();
        } catch (e) {
            onDone(null, 0, 0, 0, 0, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoPlay(v: JsAny): Unit = js("(function() { try { if (v.ended) v.currentTime = 0; v.play().catch(function(){}); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoPause(v: JsAny): Unit = js("(function() { try { v.pause(); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoSeek(v: JsAny, seconds: Double): Unit = js("(function() { try { v.currentTime = Math.max(0, seconds); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoSetVolume(v: JsAny, vol: Float): Unit = js("(function() { try { v.volume = Math.max(0, Math.min(1, vol)); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoSetMuted(v: JsAny, muted: Boolean): Unit = js("(function() { try { v.muted = muted; } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoSetLooping(v: JsAny, loop: Boolean): Unit = js("(function() { try { v.loop = loop; } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoCurrentTimeMs(v: JsAny): Double = js("((v && isFinite(v.currentTime)) ? v.currentTime * 1000 : 0)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoDurationMs(v: JsAny): Double = js("((v && isFinite(v.duration)) ? v.duration * 1000 : 0)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoIsPlaying(v: JsAny): Boolean = js("(!!v && !v.paused && !v.ended)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoRelease(v: JsAny): Unit = js(
    "(function() { try { v.pause(); v.removeAttribute('src'); v.load(); v.__noteelusCanvas = null; } catch (e) {} })()"
)

internal fun rgbaBytesToImageBitmap(rgba: ByteArray, width: Int, height: Int): ImageBitmap? {
    if (width <= 0 || height <= 0 || rgba.size < width * height * 4) return null
    return runCatching {
        val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        Bitmap().apply {
            allocPixels(info)
            installPixels(info, rgba, width * 4)
        }.asComposeImageBitmap()
    }.getOrNull()
}

class WebVideoPlayer : VideoPlayer {

    override fun playsItself(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in WEB_VIDEO_EXTENSIONS

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath()) ?: return null
        val blobUrl = jsCreateBlobUrl(bytes.toJsUint8Array(), mimeTypeForFileName(path))
        return try {
            suspendCancellableCoroutine { cont ->
                jsSeekAndGrabPoster(blobUrl, atMillis.toDouble() / 1000.0, maxWidth) { rgba, tw, th, vw, vh, durMs ->
                    val bitmap = if (rgba != null && tw > 0 && th > 0) {
                        rgbaBytesToImageBitmap(rgba.toKotlinByteArray(), tw, th)
                    } else null
                    if (cont.isActive) {
                        cont.resume(
                            if (vw > 0 && vh > 0) VideoPoster(bitmap, vw, vh, durMs.roundToLong())
                            else null
                        )
                    }
                }
            }
        } finally {
            jsRevokeBlobUrl(blobUrl)
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun load(path: String): Video {
        val bytes = webInMemoryFileSystem.readBytesOrNull(path.toPath())
            ?: throw IllegalStateException("Video file not in memory: $path")
        val blobUrl = jsCreateBlobUrl(bytes.toJsUint8Array(), mimeTypeForFileName(path))
        val result = try {
            suspendCancellableCoroutine<QuadVideoMeta> { cont ->
                jsCreateVideoElement(
                    blobUrl = blobUrl,
                    onReady = { element, w, h, durMs ->
                        if (cont.isActive) cont.resume(QuadVideoMeta(element, w, h, durMs.roundToLong()))
                    },
                    onError = { err ->
                        if (cont.isActive) cont.resumeWithException(IllegalStateException(err))
                    },
                )
            }
        } catch (t: Throwable) {
            jsRevokeBlobUrl(blobUrl)
            throw t
        }
        return WebHtmlVideo(result.element, blobUrl, result.width, result.height, result.durationMillis)
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    private data class QuadVideoMeta(
        val element: JsAny,
        val width: Int,
        val height: Int,
        val durationMillis: Long,
    )
}

@OptIn(ExperimentalWasmJsInterop::class)
private class WebHtmlVideo(
    private val video: JsAny,
    private val blobUrl: String,
    override val width: Int,
    override val height: Int,
    private val initialDurationMillis: Long,
) : Video {
    private var released = false
    private var currentFrame by mutableStateOf<ImageBitmap?>(null)
    private var seekTick by mutableStateOf(0)

    init {
        captureFrameSync()
    }

    private fun captureFrameSync() {
        if (released) return
        jsGrabVideoFrameRgba(video, MAX_INLINE_VIDEO_FRAME_WIDTH) { rgba, tw, th ->
            if (rgba != null && tw > 0 && th > 0) {
                rgbaBytesToImageBitmap(rgba.toKotlinByteArray(), tw, th)?.let { currentFrame = it }
            }
        }
    }

    override val durationMillis: Long
        get() = if (released) initialDurationMillis else jsVideoDurationMs(video).roundToLong().takeIf { it > 0L } ?: initialDurationMillis

    override val positionMillis: Long
        get() = if (released) 0L else jsVideoCurrentTimeMs(video).roundToLong().coerceAtLeast(0L)

    override val isPlaying: Boolean
        get() = !released && jsVideoIsPlaying(video)

    override fun play() {
        if (!released) jsVideoPlay(video)
    }

    override fun pause() {
        if (!released) jsVideoPause(video)
    }

    override fun seekTo(positionMillis: Long) {
        if (!released) {
            jsVideoSeek(video, positionMillis.toDouble() / 1000.0)
            seekTick++
        }
    }

    override fun setVolume(volume: Float) {
        if (!released) jsVideoSetVolume(video, volume)
    }

    override fun setMuted(muted: Boolean) {
        if (!released) jsVideoSetMuted(video, muted)
    }

    override fun setLooping(looping: Boolean) {
        if (!released) jsVideoSetLooping(video, looping)
    }

    override suspend fun captureCurrentFrame(): ImageBitmap? {
        captureFrameSync()
        return currentFrame
    }

    @Composable
    override fun Picture(modifier: Modifier) {
        LaunchedEffect(this, seekTick) {
            captureFrameSync()
            while (!released) {
                withFrameNanos {
                    if (jsVideoIsPlaying(video)) {
                        captureFrameSync()
                    }
                }
                if (!jsVideoIsPlaying(video)) {
                    delay(80)
                }
            }
        }
        Box(modifier = modifier.background(Color.Black)) {
            val frame = currentFrame
            if (frame != null) {
                Image(
                    bitmap = frame,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    override fun release() {
        if (released) return
        released = true
        currentFrame = null
        jsVideoRelease(video)
        jsRevokeBlobUrl(blobUrl)
    }
}
