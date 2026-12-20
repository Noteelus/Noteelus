package com.melanoxy.noteelus.data.services

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.DirectUrlByteSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path.Companion.toPath
import org.jetbrains.skia.Image
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.roundToLong

private val WEB_VIDEO_EXTENSIONS = setOf("mp4", "m4v", "webm", "mov", "ogv")
private const val MAX_POSTER_WIDTH = 480

// Primes a reusable HTMLVideoElement on the user's first pointer/key interaction so that even
// when an OnlineOnly or encrypted video takes several seconds to download and decrypt, calling
// video.play() immediately afterward succeeds with sound on the first click across browsers.
@OptIn(ExperimentalWasmJsInterop::class)
internal fun installWebVideoUnlockHook(): Unit = js(
    """
    (function() {
        try {
            if (typeof window === 'undefined' || window.__noteelusVideoUnlockInstalled) return;
            window.__noteelusVideoUnlockInstalled = true;
            var SILENT_WAV = 'data:audio/wav;base64,UklGRiYAAABXQVZFZm10IBAAAAABAAEARKwAAIhYAQACABAAZGF0YQIAAAAAAA==';
            var unlock = function() {
                try {
                    if (!window.__noteelusVideoEl) {
                        var el = document.createElement('video');
                        el.preload = 'auto';
                        el.playsInline = true;
                        el.muted = false;
                        el.controls = false;
                        el.disablePictureInPicture = true;
                        el.style.position = 'fixed';
                        el.style.display = 'none';
                        el.style.pointerEvents = 'none';
                        el.style.objectFit = 'contain';
                        el.style.background = '#000';
                        el.style.zIndex = '5';
                        el.style.margin = '0';
                        el.style.padding = '0';
                        el.style.border = '0';
                        el.__unlocked = false;
                        el.__realSrc = false;
                        if (document.body && !el.parentNode) {
                            document.body.appendChild(el);
                        }
                        window.__noteelusVideoEl = el;
                    }
                    var v = window.__noteelusVideoEl;
                    if (document.body && !v.parentNode) {
                        document.body.appendChild(v);
                    }
                    if (!v.__unlocked && !v.__realSrc) {
                        v.src = SILENT_WAV;
                        var p = v.play();
                        if (p && typeof p.then === 'function') {
                            p.then(function() {
                                v.__unlocked = true;
                                if (!v.__realSrc) {
                                    v.pause();
                                    try { v.currentTime = 0; } catch (_) {}
                                }
                            }).catch(function() {});
                        } else {
                            v.__unlocked = true;
                            if (!v.__realSrc) {
                                v.pause();
                            }
                        }
                    }
                } catch (_) {}
            };
            window.addEventListener('pointerdown', unlock, { passive: true, capture: true });
            window.addEventListener('click', unlock, { passive: true, capture: true });
            window.addEventListener('touchend', unlock, { passive: true, capture: true });
            window.addEventListener('keydown', unlock, { passive: true, capture: true });
        } catch (_) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCreateVideoElement(
    blobUrl: String,
    onReady: (JsAny, Int, Int, Double) -> Unit,
    onError: (String) -> Unit,
    onEnded: () -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var v = (typeof window !== 'undefined' && window.__noteelusVideoEl)
                ? window.__noteelusVideoEl
                : document.createElement('video');
            if (typeof window !== 'undefined' && !window.__noteelusVideoEl) {
                window.__noteelusVideoEl = v;
            }
            if (document.body && !v.parentNode) {
                document.body.appendChild(v);
            }
            var token = (v.__loadToken || 0) + 1;
            v.__loadToken = token;
            v.__realSrc = true;
            v.onended = null;
            v.onloadeddata = null;
            v.onloadedmetadata = null;
            v.onerror = null;
            try { v.pause(); } catch (_) {}
            v.preload = 'auto';
            v.playsInline = true;
            v.muted = false;
            v.controls = false;
            v.disablePictureInPicture = true;
            v.style.position = 'fixed';
            v.style.display = 'none';
            v.style.pointerEvents = 'none';
            v.style.objectFit = 'contain';
            v.style.background = '#000';
            v.style.zIndex = '5';
            v.style.margin = '0';
            v.style.padding = '0';
            v.style.border = '0';
            v.onended = function() {
                if (v.__loadToken !== token) return;
                try { onEnded(); } catch (_) {}
            };
            var settled = false;
            var finish = function() {
                if (settled || v.__loadToken !== token) return;
                settled = true;
                v.onloadeddata = null;
                v.onloadedmetadata = null;
                v.onerror = null;
                var dur = (isFinite(v.duration) && v.duration > 0) ? v.duration * 1000 : 0;
                onReady(v, v.videoWidth || 0, v.videoHeight || 0, dur);
            };
            v.onloadeddata = finish;
            v.onloadedmetadata = finish;
            v.onerror = function() {
                if (settled || v.__loadToken !== token) return;
                settled = true;
                v.onloadeddata = null;
                v.onloadedmetadata = null;
                v.onerror = null;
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
private fun jsAttachAndPositionVideo(
    v: JsAny,
    left: Double,
    top: Double,
    width: Double,
    height: Double,
    clipTop: Double,
    clipRight: Double,
    clipBottom: Double,
    clipLeft: Double,
    visible: Boolean,
): Unit = js(
    """
    (function() {
        try {
            if (!v.parentNode && document.body) {
                document.body.appendChild(v);
            }
            if (!visible || width <= 1 || height <= 1) {
                v.style.display = 'none';
                return;
            }
            var target = document.getElementById('ComposeTarget');
            var originX = 0;
            var originY = 0;
            if (target) {
                var r = target.getBoundingClientRect();
                originX = r.left || 0;
                originY = r.top || 0;
            }
            v.style.display = 'block';
            v.style.left = (originX + left) + 'px';
            v.style.top = (originY + top) + 'px';
            v.style.width = width + 'px';
            v.style.height = height + 'px';
            v.style.clipPath = 'inset(' + clipTop + 'px ' + clipRight + 'px ' + clipBottom + 'px ' + clipLeft + 'px)';
        } catch (_) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsHideVideo(v: JsAny): Unit = js(
    "(function() { try { v.style.display = 'none'; } catch (_) {} })()"
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsCaptureVideoFrameJpeg(
    v: JsAny,
    maxWidth: Int,
    onDone: (JsAny?) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var vw = v.videoWidth || 0;
            var vh = v.videoHeight || 0;
            if (vw <= 0 || vh <= 0 || v.readyState < 2) {
                onDone(null);
                return;
            }
            var scale = (maxWidth > 0 && vw > maxWidth) ? (maxWidth / vw) : 1;
            var tw = Math.max(1, Math.round(vw * scale));
            var th = Math.max(1, Math.round(vh * scale));
            var canvas = document.createElement('canvas');
            canvas.width = tw;
            canvas.height = th;
            var ctx = canvas.getContext('2d');
            ctx.drawImage(v, 0, 0, tw, th);
            canvas.toBlob(function(blob) {
                if (!blob) { onDone(null); return; }
                blob.arrayBuffer().then(function(buf) {
                    onDone(new Uint8Array(buf));
                }).catch(function() { onDone(null); });
            }, 'image/jpeg', 0.85);
        } catch (_) {
            onDone(null);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSeekAndGrabPosterJpeg(
    blobUrl: String,
    atSeconds: Double,
    maxWidth: Int,
    onDone: (JsAny?, Int, Int, Double) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var v = document.createElement('video');
            v.muted = true;
            v.playsInline = true;
            v.preload = 'auto';
            var done = false;
            var cleanup = function() {
                try {
                    v.onloadeddata = null;
                    v.onseeked = null;
                    v.onerror = null;
                    v.pause();
                    v.removeAttribute('src');
                    v.load();
                } catch (_) {}
            };
            var finish = function(bytes, vw, vh, dur) {
                if (done) return;
                done = true;
                cleanup();
                onDone(bytes, vw, vh, dur);
            };
            var capture = function() {
                try {
                    var vw = v.videoWidth || 0;
                    var vh = v.videoHeight || 0;
                    var dur = (isFinite(v.duration) && v.duration > 0) ? v.duration * 1000 : 0;
                    if (vw <= 0 || vh <= 0) { finish(null, 0, 0, dur); return; }
                    var scale = (maxWidth > 0 && vw > maxWidth) ? (maxWidth / vw) : 1;
                    var tw = Math.max(1, Math.round(vw * scale));
                    var th = Math.max(1, Math.round(vh * scale));
                    var canvas = document.createElement('canvas');
                    canvas.width = tw;
                    canvas.height = th;
                    var ctx = canvas.getContext('2d');
                    ctx.drawImage(v, 0, 0, tw, th);
                    canvas.toBlob(function(blob) {
                        if (!blob) { finish(null, vw, vh, dur); return; }
                        blob.arrayBuffer().then(function(buf) {
                            finish(new Uint8Array(buf), vw, vh, dur);
                        }).catch(function() { finish(null, vw, vh, dur); });
                    }, 'image/jpeg', 0.85);
                } catch (_) {
                    finish(null, 0, 0, 0);
                }
            };
            v.onerror = function() { finish(null, 0, 0, 0); };
            v.onloadeddata = function() {
                if (atSeconds > 0.05 && isFinite(v.duration) && atSeconds < v.duration) {
                    v.onseeked = capture;
                    v.currentTime = atSeconds;
                } else {
                    capture();
                }
            };
            v.src = blobUrl;
            v.load();
        } catch (_) {
            onDone(null, 0, 0, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoPlay(
    v: JsAny,
    onRejected: () -> Unit,
): Unit = js(
    """
    (function() {
        try {
            if (v.ended) v.currentTime = 0;
            var p = v.play();
            if (p && typeof p.catch === 'function') {
                p.catch(function() {
                    try { onRejected(); } catch (_) {}
                });
            }
        } catch (e) {
            try { onRejected(); } catch (_) {}
        }
    })()
    """
)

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
private fun jsVideoHasFrame(v: JsAny): Boolean = js("(!!v && v.readyState >= 2 && (v.videoWidth || 0) > 0)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsVideoRelease(v: JsAny): Unit = js(
    """
    (function() {
        try {
            v.__loadToken = (v.__loadToken || 0) + 1;
            v.__realSrc = false;
            v.onended = null;
            v.onloadeddata = null;
            v.onloadedmetadata = null;
            v.onerror = null;
            v.pause();
            v.style.display = 'none';
            v.removeAttribute('src');
        } catch (e) {}
    })()
    """
)

private fun encodedImageToImageBitmap(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return runCatching {
        val img = Image.makeFromEncoded(bytes)
        try {
            img.toComposeImageBitmap()
        } finally {
            img.close()
        }
    }.getOrNull()
}

@OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)
internal suspend fun randomAccessSourceToBlobUrl(
    source: RandomAccessByteSource,
    mimeType: String,
): String {
    val parts = jsNewBlobParts()
    val total = source.size
    val chunkSize = 524_286 // ~512 KiB, multiple of 3 for padding-free Base64
    val scratch = ByteArray(chunkSize)
    var offset = 0L
    try {
        while (offset < total) {
            val want = minOf(chunkSize.toLong(), total - offset).toInt()
            var filled = 0
            while (filled < want) {
                val n = source.readAt(offset + filled, scratch, filled, want - filled)
                if (n <= 0) break
                filled += n
            }
            if (filled <= 0) break
            val b64 = Base64.encode(scratch, 0, filled)
            jsPushBase64BlobPart(parts, b64)
            offset += filled
            // Yield to the browser event loop (macrotask via delay) after each 512 KiB chunk so
            // decrypting large encrypted videos never stalls rendering or triggers "Page Unresponsive".
            if (offset < total) delay(1)
        }
    } finally {
        scratch.fill(0)
        runCatching { source.close() }
    }
    return jsCreateBlobUrlFromParts(parts, mimeType)
}

class WebVideoPlayer : VideoPlayer {

    init {
        installWebVideoUnlockHook()
    }

    override fun playsItself(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in WEB_VIDEO_EXTENSIONS

    override val supportsStreaming: Boolean = true

    @OptIn(ExperimentalWasmJsInterop::class)
    private suspend fun posterFromBlobUrl(blobUrl: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        val cappedWidth = if (maxWidth > 0) minOf(maxWidth, MAX_POSTER_WIDTH) else MAX_POSTER_WIDTH
        return suspendCancellableCoroutine { cont ->
            jsSeekAndGrabPosterJpeg(
                blobUrl = blobUrl,
                atSeconds = atMillis.coerceAtLeast(0L).toDouble() / 1000.0,
                maxWidth = cappedWidth,
            ) { jpegJs, vw, vh, durMs ->
                if (!cont.isActive) return@jsSeekAndGrabPosterJpeg
                val bitmap = jpegJs?.let { encodedImageToImageBitmap(it.toKotlinByteArray()) }
                if (bitmap != null) {
                    cont.resume(
                        VideoPoster(
                            picture = bitmap,
                            width = vw.takeIf { it > 0 } ?: bitmap.width,
                            height = vh.takeIf { it > 0 } ?: bitmap.height,
                            durationMillis = durMs.roundToLong().coerceAtLeast(0L),
                        )
                    )
                } else {
                    cont.resume(null)
                }
            }
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    private suspend fun loadFromUrl(
        mediaUrl: String,
        onRelease: () -> Unit,
    ): Video {
        var endedCallback: (() -> Unit)? = null
        val result = try {
            suspendCancellableCoroutine<QuadVideoMeta> { cont ->
                jsCreateVideoElement(
                    blobUrl = mediaUrl,
                    onReady = { element, w, h, durMs ->
                        if (cont.isActive) {
                            cont.resume(QuadVideoMeta(element, w, h, durMs.roundToLong().coerceAtLeast(0L)))
                        }
                    },
                    onError = { err ->
                        if (cont.isActive) cont.resumeWithException(IllegalStateException(err))
                    },
                    onEnded = { endedCallback?.invoke() },
                )
            }
        } catch (t: Throwable) {
            runCatching { onRelease() }
            throw t
        }
        return WebHtmlVideo(result.element, onRelease, result.width, result.height, result.durationMillis).also { vid ->
            endedCallback = { vid.markEnded() }
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? {
        val bytes = webInMemoryFileSystem.readBytesRefOrNull(path.toPath()) ?: return null
        val blobUrl = bytes.toBlobUrlChunked(mimeTypeForFileName(path))
        return try {
            posterFromBlobUrl(blobUrl, maxWidth, atMillis)
        } finally {
            jsRevokeBlobUrl(blobUrl)
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun posterOfStream(
        name: String,
        source: RandomAccessByteSource,
        maxWidth: Int,
        atMillis: Long,
    ): VideoPoster? {
        if (source is DirectUrlByteSource) {
            return try {
                posterFromBlobUrl(source.streamUrl, maxWidth, atMillis)
            } finally {
                runCatching { source.close() }
            }
        }
        val blobUrl = randomAccessSourceToBlobUrl(source, mimeTypeForFileName(name))
        return try {
            posterFromBlobUrl(blobUrl, maxWidth, atMillis)
        } finally {
            jsRevokeBlobUrl(blobUrl)
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun load(path: String): Video {
        val bytes = webInMemoryFileSystem.readBytesRefOrNull(path.toPath())
            ?: throw IllegalStateException("Video file not in memory: $path")
        val blobUrl = bytes.toBlobUrlChunked(mimeTypeForFileName(path))
        return loadFromUrl(blobUrl) { jsRevokeBlobUrl(blobUrl) }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Video {
        if (source is DirectUrlByteSource) {
            return loadFromUrl(source.streamUrl) { runCatching { source.close() } }
        }
        val blobUrl = randomAccessSourceToBlobUrl(source, mimeTypeForFileName(name))
        return loadFromUrl(blobUrl) { jsRevokeBlobUrl(blobUrl) }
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
    private val onRelease: () -> Unit,
    override val width: Int,
    override val height: Int,
    private val initialDurationMillis: Long,
) : Video {
    private var released = false
    private var playRequested = false
    private var hasEnded = false
    private var surfaceCounter = 0
    private var activeSurfaceToken = 0

    fun markEnded() {
        playRequested = false
        hasEnded = true
    }

    override val durationMillis: Long
        get() = if (released) initialDurationMillis else jsVideoDurationMs(video).roundToLong().takeIf { it > 0L } ?: initialDurationMillis

    override val positionMillis: Long
        get() = if (released) 0L else jsVideoCurrentTimeMs(video).roundToLong().coerceAtLeast(0L)

    // HTMLVideoElement.play() resolves asynchronously: reporting playRequested immediately
    // prevents AttachmentActions.follow() from mistaking tick 0 for a natural playback end.
    override val isPlaying: Boolean
        get() = !released && !hasEnded && (playRequested || jsVideoIsPlaying(video))

    override fun play() {
        if (released) return
        hasEnded = false
        playRequested = true
        jsVideoPlay(video) {
            playRequested = false
        }
    }

    override fun pause() {
        if (released) return
        playRequested = false
        jsVideoPause(video)
    }

    override fun seekTo(positionMillis: Long) {
        if (!released) {
            hasEnded = false
            jsVideoSeek(video, positionMillis.toDouble() / 1000.0)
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
        if (released) return null
        return suspendCancellableCoroutine { cont ->
            jsCaptureVideoFrameJpeg(video, MAX_POSTER_WIDTH) { jpegJs ->
                if (!cont.isActive) return@jsCaptureVideoFrameJpeg
                val bmp = jpegJs?.let { encodedImageToImageBitmap(it.toKotlinByteArray()) }
                cont.resume(bmp)
            }
        }
    }

    // Hardware-accelerated GPU video rendering via a positioned HTML5 <video> element clipped
    // to the Compose Box's visible bounds (zero CPU frame copies, zero Wasm heap churn, native audio).
    @Composable
    override fun Picture(modifier: Modifier) {
        val density = LocalDensity.current.density.coerceAtLeast(1f)
        val myToken = androidx.compose.runtime.remember(this) { ++surfaceCounter }
        DisposableEffect(this, myToken) {
            activeSurfaceToken = myToken
            onDispose {
                if (!released && activeSurfaceToken == myToken) {
                    jsHideVideo(video)
                }
            }
        }
        Box(
            modifier = modifier
                .background(Color.Black)
                .onGloballyPositioned { coords ->
                    if (released || !coords.isAttached || activeSurfaceToken != myToken) {
                        if (!released && activeSurfaceToken == myToken) jsHideVideo(video)
                        return@onGloballyPositioned
                    }
                    val pos = coords.positionInWindow()
                    val vis = coords.boundsInWindow()
                    val fullW = coords.size.width.toFloat()
                    val fullH = coords.size.height.toFloat()
                    val hasVisual = playRequested || jsVideoIsPlaying(video) || jsVideoHasFrame(video)
                    val isVisible = hasVisual && vis.width > 1f && vis.height > 1f && fullW > 1f && fullH > 1f
                    val clipTop = ((vis.top - pos.y) / density).coerceAtLeast(0f).toDouble()
                    val clipLeft = ((vis.left - pos.x) / density).coerceAtLeast(0f).toDouble()
                    val clipBottom = ((pos.y + fullH - vis.bottom) / density).coerceAtLeast(0f).toDouble()
                    val clipRight = ((pos.x + fullW - vis.right) / density).coerceAtLeast(0f).toDouble()
                    jsAttachAndPositionVideo(
                        v = video,
                        left = (pos.x / density).toDouble(),
                        top = (pos.y / density).toDouble(),
                        width = (fullW / density).toDouble(),
                        height = (fullH / density).toDouble(),
                        clipTop = clipTop,
                        clipRight = clipRight,
                        clipBottom = clipBottom,
                        clipLeft = clipLeft,
                        visible = isVisible,
                    )
                }
        )
    }

    override fun release() {
        if (released) return
        released = true
        playRequested = false
        jsVideoRelease(video)
        runCatching { onRelease() }
    }
}
