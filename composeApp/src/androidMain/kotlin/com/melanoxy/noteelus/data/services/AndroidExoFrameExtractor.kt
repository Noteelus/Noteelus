package com.melanoxy.noteelus.data.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

private const val EXTRACTOR_MIN_BUFFER_MS = 2_000
private const val EXTRACTOR_MAX_BUFFER_MS = 5_000
private const val EXTRACTOR_PLAYBACK_BUFFER_MS = 250
private const val EXTRACTOR_REBUFFER_BUFFER_MS = 500

private const val VERTEX_SHADER = """
attribute vec4 aPosition;
attribute vec2 aTexCoord;
uniform mat4 uTexMatrix;
varying vec2 vTexCoord;
void main() {
    gl_Position = aPosition;
    vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
}
"""

private const val FRAGMENT_SHADER = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vTexCoord;
uniform samplerExternalOES sTexture;
void main() {
    gl_FragColor = texture2D(sTexture, vTexCoord);
}
"""

// Extracts video posters and filmstrip thumbnails through Media3 ExoPlayer onto an offscreen
// EGL/SurfaceTexture pbuffer when Android's platform MediaMetadataRetriever cannot demux or decode
// a container/codec (e.g. MKV/AVI or certain encrypted streams).
@OptIn(UnstableApi::class)
internal object AndroidExoFrameExtractor {

    suspend fun extractPoster(
        appContext: Context,
        uri: Uri,
        dataSourceFactory: DataSource.Factory,
        maxWidth: Int,
        atMillis: Long,
        isRemoteStream: Boolean,
    ): VideoPoster? = withSession(appContext, uri, dataSourceFactory, isRemoteStream) { session ->
        val duration = session.durationMillis
        val targetMs = if (duration > 100L && atMillis >= duration) duration - 50L else atMillis.coerceAtLeast(0L)
        val initialTimeout = if (isRemoteStream) 5_000L else 2_500L
        val seekTimeout = if (isRemoteStream) 10_000L else 4_000L

        val captured = if (targetMs <= 0L) {
            val gotFrame = session.awaitInitialFrame(initialTimeout)
            if (gotFrame || session.hasRenderedFrame) {
                session.captureFrame(maxWidth)
            } else {
                null
            }
        } else {
            val exactOk = session.seekAndRender(targetMs, SeekParameters.EXACT, seekTimeout)
            if (exactOk) {
                session.captureFrame(maxWidth)
            } else {
                val syncOk = session.seekAndRender(targetMs, SeekParameters.CLOSEST_SYNC, seekTimeout)
                if (syncOk || session.hasRenderedFrame) session.captureFrame(maxWidth) else null
            }
        }

        val w = session.displayWidth
        val h = session.displayHeight
        if (captured == null && duration <= 0L && (w <= 0 || h <= 0)) {
            null
        } else {
            VideoPoster(
                picture = captured?.asImageBitmap(),
                width = w,
                height = h,
                durationMillis = duration,
            )
        }
    }

    suspend fun extractThumbnails(
        appContext: Context,
        uri: Uri,
        dataSourceFactory: DataSource.Factory,
        timestampsMillis: List<Long>,
        maxWidth: Int,
        isRemoteStream: Boolean,
    ): List<ImageBitmap?> {
        if (timestampsMillis.isEmpty()) return emptyList()
        return withSession(appContext, uri, dataSourceFactory, isRemoteStream) { session ->
            val duration = session.durationMillis
            val seekTimeout = if (isRemoteStream) 8_000L else 3_000L
            val initialTimeout = if (isRemoteStream) 4_000L else 2_000L
            timestampsMillis.map { ts ->
                currentCoroutineContext().ensureActive()
                val targetMs = if (duration > 100L && ts >= duration) duration - 50L else ts.coerceAtLeast(0L)
                val rendered = if (targetMs <= 0L && !session.hasRenderedFrame) {
                    session.awaitInitialFrame(initialTimeout) || session.hasRenderedFrame
                } else {
                    session.seekAndRender(targetMs, SeekParameters.CLOSEST_SYNC, seekTimeout)
                }
                if (rendered || session.hasRenderedFrame) {
                    session.captureFrame(maxWidth)?.asImageBitmap()
                } else {
                    null
                }
            }
        } ?: emptyList()
    }

    private suspend fun <T> withSession(
        appContext: Context,
        uri: Uri,
        dataSourceFactory: DataSource.Factory,
        isRemoteStream: Boolean,
        block: suspend (ExtractorSession) -> T,
    ): T? {
        val glSurface = withContext(Dispatchers.IO) { OffscreenGlSurface.create() } ?: return null
        val ready = CompletableDeferred<Unit>()
        val firstFrameSignal = CompletableDeferred<Unit>()
        val seekReadySignal = AtomicReference<CompletableDeferred<Unit>?>(null)
        val renderedFirstFrame = AtomicBoolean(false)
        val currentVideoSize = AtomicReference(VideoSize.UNKNOWN)

        val player = withContext(Dispatchers.Main) {
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    EXTRACTOR_MIN_BUFFER_MS,
                    EXTRACTOR_MAX_BUFFER_MS,
                    EXTRACTOR_PLAYBACK_BUFFER_MS,
                    EXTRACTOR_REBUFFER_BUFFER_MS,
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            ExoPlayer.Builder(appContext)
                .setLoadControl(loadControl)
                .build().apply {
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()
                    volume = 0f
                }
        }

        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                currentVideoSize.set(videoSize)
            }

            override fun onRenderedFirstFrame() {
                renderedFirstFrame.set(true)
                firstFrameSignal.complete(Unit)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                    ready.complete(Unit)
                    seekReadySignal.get()?.complete(Unit)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                ready.completeExceptionally(error)
                seekReadySignal.get()?.completeExceptionally(error)
                firstFrameSignal.completeExceptionally(error)
            }
        }

        try {
            withContext(Dispatchers.Main) {
                player.addListener(listener)
                player.setVideoSurface(glSurface.surface)
                val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory, DefaultExtractorsFactory())
                    .createMediaSource(MediaItem.fromUri(uri))
                player.playWhenReady = false
                player.setMediaSource(mediaSource)
                player.prepare()
            }

            val prepareTimeout = if (isRemoteStream) 15_000L else 6_000L
            val prepared = withTimeoutOrNull(prepareTimeout) {
                ready.await()
                true
            } ?: false
            if (!prepared) return null

            val session = ExtractorSession(
                player = player,
                glSurface = glSurface,
                getVideoSize = { currentVideoSize.get() },
                hasRenderedFirstFrame = { renderedFirstFrame.get() },
                getFirstFrameSignal = { firstFrameSignal },
                setSeekReadySignal = { seekReadySignal.set(it) },
            )
            return block(session)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AppDiagnostics.recordError(
                tag = "android-exo-frame",
                event = "extract_failed",
                details = "remote=$isRemoteStream",
                throwable = t,
            )
            return null
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching { player.removeListener(listener) }
                runCatching { player.clearVideoSurface() }
                runCatching { player.release() }
            }
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { glSurface.close() }
            }
        }
    }

    private class ExtractorSession(
        private val player: ExoPlayer,
        private val glSurface: OffscreenGlSurface,
        private val getVideoSize: () -> VideoSize,
        private val hasRenderedFirstFrame: () -> Boolean,
        private val getFirstFrameSignal: () -> CompletableDeferred<Unit>,
        private val setSeekReadySignal: (CompletableDeferred<Unit>?) -> Unit,
    ) {
        val hasRenderedFrame: Boolean get() = hasRenderedFirstFrame() || glSurface.hasFrame

        var durationMillis: Long = 0L
            private set

        val displayWidth: Int
            get() {
                val size = getVideoSize()
                if (size.width <= 0 || size.height <= 0) return 0
                val turned = size.unappliedRotationDegrees % 180 != 0
                val rawW = if (turned) size.height else size.width
                return (rawW * size.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1)
            }

        val displayHeight: Int
            get() {
                val size = getVideoSize()
                if (size.width <= 0 || size.height <= 0) return 0
                val turned = size.unappliedRotationDegrees % 180 != 0
                return if (turned) size.width else size.height
            }

        suspend fun refreshMetadata() {
            withContext(Dispatchers.Main) {
                val dur = player.duration
                durationMillis = if (dur == C.TIME_UNSET || dur < 0L) 0L else dur
            }
        }

        suspend fun awaitInitialFrame(timeoutMillis: Long): Boolean {
            refreshMetadata()
            if (hasRenderedFrame) return true
            return withTimeoutOrNull(timeoutMillis) {
                runCatching { getFirstFrameSignal().await() }.isSuccess
            } ?: hasRenderedFrame
        }

        suspend fun seekAndRender(targetMs: Long, seekParameters: SeekParameters, timeoutMillis: Long): Boolean {
            refreshMetadata()
            val frameSignal = glSurface.armFrameSignal()
            val seekReady = CompletableDeferred<Unit>()
            setSeekReadySignal(seekReady)
            try {
                withContext(Dispatchers.Main) {
                    player.setSeekParameters(seekParameters)
                    player.seekTo(targetMs)
                }
                val readyOk = withTimeoutOrNull(timeoutMillis) {
                    runCatching { seekReady.await() }.isSuccess
                } ?: false
                if (!readyOk) return false
                val frameGrace = if (hasRenderedFrame) 600L else timeoutMillis
                val frameOk = withTimeoutOrNull(frameGrace) {
                    runCatching { frameSignal.await() }.isSuccess
                } ?: false
                return frameOk || hasRenderedFrame
            } finally {
                setSeekReadySignal(null)
            }
        }

        suspend fun captureFrame(maxWidth: Int): Bitmap? {
            refreshMetadata()
            val size = getVideoSize()
            val w = displayWidth
            val h = displayHeight
            if (w <= 0 || h <= 0) return null
            return glSurface.captureFrame(
                displayWidth = w,
                displayHeight = h,
                maxWidth = maxWidth,
                unappliedRotationDegrees = size.unappliedRotationDegrees,
            )
        }
    }
}

private class OffscreenGlSurface private constructor(
    private val thread: HandlerThread,
    private val handler: Handler,
) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var oesTexId: Int = 0
    private var program: Int = 0
    private var aPositionLoc: Int = -1
    private var aTexCoordLoc: Int = -1
    private var uTexMatrixLoc: Int = -1
    private var uTextureLoc: Int = -1
    private var fboId: Int = 0
    private var fboTexId: Int = 0
    private var fboW: Int = 0
    private var fboH: Int = 0
    private var pixelBuffer: ByteBuffer? = null

    private lateinit var surfaceTexture: SurfaceTexture
    lateinit var surface: Surface
        private set

    private val stMatrix = FloatArray(16)
    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    @Volatile
    private var frameSignal: CompletableDeferred<Unit>? = null

    @Volatile
    var hasFrame: Boolean = false
        private set

    @Volatile
    private var closed: Boolean = false

    fun armFrameSignal(): CompletableDeferred<Unit> {
        val next = CompletableDeferred<Unit>()
        frameSignal = next
        return next
    }

    private fun initGl(): Boolean {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false
        eglDisplay = display

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
            return false
        }
        val config = configs[0] ?: return false

        val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val pbuffer = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
        if (pbuffer == EGL14.EGL_NO_SURFACE) return false
        eglSurface = pbuffer

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) return false
        eglContext = context

        if (!EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) return false

        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        oesTexId = tex[0]
        if (oesTexId == 0) return false
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        program = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        if (program == 0) return false
        aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord")
        uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix")
        uTextureLoc = GLES20.glGetUniformLocation(program, "sTexture")

        surfaceTexture = SurfaceTexture(oesTexId).apply {
            setOnFrameAvailableListener({
                hasFrame = true
                frameSignal?.complete(Unit)
            }, handler)
        }
        surface = Surface(surfaceTexture)
        return true
    }

    suspend fun captureFrame(
        displayWidth: Int,
        displayHeight: Int,
        maxWidth: Int,
        unappliedRotationDegrees: Int,
    ): Bitmap? = runOnGl {
        if (closed) return@runOnGl null
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return@runOnGl null
        runCatching { surfaceTexture.updateTexImage() }.getOrElse { return@runOnGl null }
        surfaceTexture.getTransformMatrix(stMatrix)

        val scale = if (maxWidth > 0 && (displayWidth > maxWidth || displayHeight > maxWidth)) {
            maxWidth.toFloat() / maxOf(displayWidth, displayHeight).toFloat()
        } else {
            1f
        }
        val dstW = (displayWidth * scale).roundToInt().coerceAtLeast(1)
        val dstH = (displayHeight * scale).roundToInt().coerceAtLeast(1)
        val normalizedRot = ((unappliedRotationDegrees % 360) + 360) % 360
        val turned = normalizedRot % 180 != 0
        val renderW = if (turned) dstH else dstW
        val renderH = if (turned) dstW else dstH

        ensureFbo(renderW, renderH)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glViewport(0, 0, renderW, renderH)
        GLES20.glUseProgram(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glUniform1i(uTextureLoc, 0)
        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, stMatrix, 0)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)

        val byteCount = renderW * renderH * 4
        val buf = pixelBuffer?.takeIf { it.capacity() >= byteCount }
            ?: ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder()).also { pixelBuffer = it }
        buf.clear()
        GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
        GLES20.glReadPixels(0, 0, renderW, renderH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        buf.rewind()
        val raw = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
        raw.copyPixelsFromBuffer(buf)
        if (normalizedRot == 0) {
            raw
        } else {
            val matrix = Matrix().apply { postRotate(normalizedRot.toFloat()) }
            runCatching {
                Bitmap.createBitmap(raw, 0, 0, renderW, renderH, matrix, true).also { rotated ->
                    if (rotated !== raw) raw.recycle()
                }
            }.getOrDefault(raw)
        }
    }

    private fun ensureFbo(width: Int, height: Int) {
        if (fboId != 0 && fboW == width && fboH == height) return
        deleteFbo()
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, texs, 0)
        fboId = fbos[0]
        fboTexId = texs[0]
        fboW = width
        fboH = height
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null,
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            fboTexId,
            0,
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun deleteFbo() {
        if (fboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            fboId = 0
        }
        if (fboTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fboTexId), 0)
            fboTexId = 0
        }
        fboW = 0
        fboH = 0
    }

    private suspend fun <T> runOnGl(block: () -> T): T {
        val result = CompletableDeferred<T>()
        val posted = handler.post {
            try {
                result.complete(block())
            } catch (t: Throwable) {
                result.completeExceptionally(t)
            }
        }
        if (!posted) throw IllegalStateException("GL handler thread stopped")
        return result.await()
    }

    fun close() {
        if (closed) return
        closed = true
        val latch = CountDownLatch(1)
        val posted = handler.post {
            try {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglContext != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    deleteFbo()
                    if (oesTexId != 0) {
                        GLES20.glDeleteTextures(1, intArrayOf(oesTexId), 0)
                        oesTexId = 0
                    }
                    if (program != 0) {
                        GLES20.glDeleteProgram(program)
                        program = 0
                    }
                }
                if (::surface.isInitialized) runCatching { surface.release() }
                if (::surfaceTexture.isInitialized) runCatching { surfaceTexture.release() }
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, eglSurface)
                        eglSurface = EGL14.EGL_NO_SURFACE
                    }
                    if (eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                        eglContext = EGL14.EGL_NO_CONTEXT
                    }
                    EGL14.eglTerminate(eglDisplay)
                    eglDisplay = EGL14.EGL_NO_DISPLAY
                }
            } finally {
                latch.countDown()
            }
        }
        if (posted) runCatching { latch.await(2, TimeUnit.SECONDS) }
        thread.quitSafely()
    }

    companion object {
        // ndc (-1,-1) -> uv (0,1), (+1,-1) -> (1,1), (-1,+1) -> (0,0), (+1,+1) -> (1,0)
        // so glReadPixels row 0 corresponds to the top of the video frame.
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f, 0f, 1f,
            1f, -1f, 1f, 1f,
            -1f, 1f, 0f, 0f,
            1f, 1f, 1f, 0f,
        )

        suspend fun create(): OffscreenGlSurface? {
            val thread = HandlerThread("noteelus-exo-frame").apply { start() }
            val handler = Handler(thread.looper)
            val gl = OffscreenGlSurface(thread, handler)
            val ok = runCatching { gl.runOnGl { gl.initGl() } }.getOrDefault(false)
            if (!ok) {
                gl.close()
                return null
            }
            return gl
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            if (shader == 0) return 0
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                GLES20.glDeleteShader(shader)
                return 0
            }
            return shader
        }

        private fun linkProgram(vertexSrc: String, fragmentSrc: String): Int {
            val v = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
            val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
            if (v == 0 || f == 0) {
                if (v != 0) GLES20.glDeleteShader(v)
                if (f != 0) GLES20.glDeleteShader(f)
                return 0
            }
            val prog = GLES20.glCreateProgram()
            if (prog == 0) {
                GLES20.glDeleteShader(v)
                GLES20.glDeleteShader(f)
                return 0
            }
            GLES20.glAttachShader(prog, v)
            GLES20.glAttachShader(prog, f)
            GLES20.glLinkProgram(prog)
            GLES20.glDeleteShader(v)
            GLES20.glDeleteShader(f)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
            if (linked[0] == 0) {
                GLES20.glDeleteProgram(prog)
                return 0
            }
            return prog
        }
    }
}
