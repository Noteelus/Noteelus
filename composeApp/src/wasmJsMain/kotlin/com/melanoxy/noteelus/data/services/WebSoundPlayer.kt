package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.melanoxy.noteelus.data.drive.DirectUrlByteSource
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path.Companion.toPath
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js
import kotlin.math.roundToLong

private val WEB_AUDIO_EXTENSIONS = setOf("mp3", "wav", "m4a", "aac", "ogg", "opus", "flac", "webm")

// Primes a reusable HTMLAudioElement on the user's first pointer/key interaction so that even
// when an OnlineOnly audio file takes several seconds to download from Google Drive, calling
// audio.play() immediately after download succeeds on the first click across Chrome/Safari/Firefox.
// Uses a verified 46-byte valid PCM silent WAV (fmt chunk = 16 bytes, data tag at offset 36).
@OptIn(ExperimentalWasmJsInterop::class)
internal fun installWebAudioUnlockHook(): Unit = js(
    """
    (function() {
        try {
            if (typeof window === 'undefined' || window.__noteelusAudioUnlockInstalled) return;
            window.__noteelusAudioUnlockInstalled = true;
            var SILENT_WAV = 'data:audio/wav;base64,UklGRiYAAABXQVZFZm10IBAAAAABAAEARKwAAIhYAQACABAAZGF0YQIAAAAAAA==';
            var unlock = function() {
                try {
                    if (!window.__noteelusAudioEl) {
                        var el = new Audio();
                        el.preload = 'auto';
                        el.__unlocked = false;
                        el.__realSrc = false;
                        window.__noteelusAudioEl = el;
                    }
                    var a = window.__noteelusAudioEl;
                    if (!a.__unlocked && !a.__realSrc) {
                        a.src = SILENT_WAV;
                        var p = a.play();
                        if (p && typeof p.then === 'function') {
                            p.then(function() {
                                a.__unlocked = true;
                                if (!a.__realSrc) {
                                    a.pause();
                                    try { a.currentTime = 0; } catch (_) {}
                                }
                            }).catch(function() {});
                        } else {
                            a.__unlocked = true;
                            if (!a.__realSrc) {
                                a.pause();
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
private fun jsCreateAudioElement(
    blobUrl: String,
    onReady: (JsAny, Double) -> Unit,
    onError: (String) -> Unit,
    onEnded: () -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var audio = (typeof window !== 'undefined' && window.__noteelusAudioEl)
                ? window.__noteelusAudioEl
                : new Audio();
            if (typeof window !== 'undefined' && !window.__noteelusAudioEl) {
                window.__noteelusAudioEl = audio;
            }
            var token = (audio.__loadToken || 0) + 1;
            audio.__loadToken = token;
            audio.__realSrc = true;
            audio.onended = null;
            audio.onloadedmetadata = null;
            audio.oncanplay = null;
            audio.onerror = null;
            try { audio.pause(); } catch (_) {}
            audio.preload = 'auto';
            audio.loop = false;
            audio.onended = function() {
                if (audio.__loadToken !== token) return;
                try { onEnded(); } catch (_) {}
            };
            var settled = false;
            var finish = function() {
                if (settled || audio.__loadToken !== token) return;
                settled = true;
                audio.onloadedmetadata = null;
                audio.oncanplay = null;
                audio.onerror = null;
                var dur = (isFinite(audio.duration) && audio.duration > 0) ? audio.duration * 1000 : 0;
                onReady(audio, dur);
            };
            audio.onloadedmetadata = finish;
            audio.oncanplay = finish;
            audio.onerror = function() {
                if (settled || audio.__loadToken !== token) return;
                settled = true;
                audio.onloadedmetadata = null;
                audio.oncanplay = null;
                audio.onerror = null;
                onError('audio_load_failed');
            };
            audio.src = blobUrl;
            audio.load();
        } catch (e) {
            onError((e && e.message) ? String(e.message) : 'audio_exception');
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioPlay(
    audio: JsAny,
    onRejected: () -> Unit,
): Unit = js(
    """
    (function() {
        try {
            if (audio.ended) audio.currentTime = 0;
            var p = audio.play();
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
private fun jsAudioPause(audio: JsAny): Unit = js("(function() { try { audio.pause(); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioSeek(audio: JsAny, seconds: Double): Unit = js("(function() { try { audio.currentTime = Math.max(0, seconds); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioSetVolume(audio: JsAny, volume: Float): Unit = js("(function() { try { audio.volume = Math.max(0, Math.min(1, volume)); } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioSetMuted(audio: JsAny, muted: Boolean): Unit = js("(function() { try { audio.muted = muted; } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioSetLooping(audio: JsAny, looping: Boolean): Unit = js("(function() { try { audio.loop = looping; } catch (e) {} })()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioCurrentTimeMs(audio: JsAny): Double = js("((audio && isFinite(audio.currentTime)) ? audio.currentTime * 1000 : 0)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioDurationMs(audio: JsAny): Double = js("((audio && isFinite(audio.duration)) ? audio.duration * 1000 : 0)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioIsPlaying(audio: JsAny): Boolean = js("(!!audio && !audio.paused && !audio.ended)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsAudioRelease(audio: JsAny): Unit = js(
    """
    (function() {
        try {
            audio.__loadToken = (audio.__loadToken || 0) + 1;
            audio.__realSrc = false;
            audio.onended = null;
            audio.onloadedmetadata = null;
            audio.oncanplay = null;
            audio.onerror = null;
            audio.pause();
            audio.removeAttribute('src');
        } catch (e) {}
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsDecodeWaveform(
    bytes: JsAny,
    buckets: Int,
    onDone: (JsAny?, Double) -> Unit,
): Unit = js(
    """
    (function() {
        try {
            var Ctx = window.AudioContext || window.webkitAudioContext;
            if (!Ctx) { onDone(null, 0); return; }
            var ctx = new Ctx();
            var copy = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength);
            ctx.decodeAudioData(copy).then(function(buf) {
                try {
                    var ch = buf.getChannelData(0);
                    var n = Math.max(1, buckets);
                    var out = new Float32Array(n * 2);
                    var step = Math.max(1, Math.floor(ch.length / n));
                    var maxPeak = 1e-6;
                    for (var b = 0; b < n; b++) {
                        var start = b * step;
                        var end = (b === n - 1) ? ch.length : Math.min(ch.length, start + step);
                        var peak = 0;
                        var sumSq = 0;
                        var count = Math.max(1, end - start);
                        for (var i = start; i < end; i++) {
                            var v = Math.abs(ch[i]);
                            if (v > peak) peak = v;
                            sumSq += v * v;
                        }
                        if (peak > maxPeak) maxPeak = peak;
                        out[b] = peak;
                        out[n + b] = Math.sqrt(sumSq / count);
                    }
                    for (var j = 0; j < n * 2; j++) {
                        out[j] = Math.min(1, out[j] / maxPeak);
                    }
                    var durMs = buf.duration * 1000;
                    ctx.close().catch(function(){});
                    onDone(out, durMs);
                } catch (e) {
                    ctx.close().catch(function(){});
                    onDone(null, 0);
                }
            }).catch(function() {
                ctx.close().catch(function(){});
                onDone(null, 0);
            });
        } catch (e) {
            onDone(null, 0);
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsGetFloat32(arr: JsAny, index: Int): Float = js("arr[index]")

class WebSoundPlayer : SoundPlayer {

    init {
        installWebAudioUnlockHook()
    }

    override fun playsItself(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in WEB_AUDIO_EXTENSIONS

    override val supportsStreaming: Boolean = true

    @OptIn(ExperimentalWasmJsInterop::class)
    private suspend fun loadFromUrl(
        mediaUrl: String,
        onRelease: () -> Unit,
    ): Sound {
        var endedCallback: (() -> Unit)? = null
        val (element, initialDurationMs) = try {
            suspendCancellableCoroutine<Pair<JsAny, Long>> { cont ->
                jsCreateAudioElement(
                    blobUrl = mediaUrl,
                    onReady = { audio, durMs ->
                        if (cont.isActive) cont.resume(audio to durMs.roundToLong())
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
        return WebHtmlSound(element, onRelease, initialDurationMs).also { sound ->
            endedCallback = { sound.markEnded() }
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun load(path: String): Sound {
        val bytes = webInMemoryFileSystem.readBytesRefOrNull(path.toPath())
            ?: throw IllegalStateException("Audio file not in memory: $path")
        val blobUrl = bytes.toBlobUrlChunked(mimeTypeForFileName(path))
        return loadFromUrl(blobUrl) { jsRevokeBlobUrl(blobUrl) }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String?): Sound {
        if (source is DirectUrlByteSource) {
            return loadFromUrl(source.streamUrl) { runCatching { source.close() } }
        }
        val blobUrl = randomAccessSourceToBlobUrl(source, mimeTypeForFileName(name))
        return loadFromUrl(blobUrl) { jsRevokeBlobUrl(blobUrl) }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? {
        val bytes = webInMemoryFileSystem.readBytesRefOrNull(path.toPath()) ?: return null
        val (raw, durMs) = suspendCancellableCoroutine<Pair<JsAny?, Double>> { cont ->
            jsDecodeWaveform(bytes.toJsUint8Array(), buckets) { arr, duration ->
                if (cont.isActive) cont.resume(arr to duration)
            }
        }
        val arr = raw ?: return null
        val peaks = FloatArray(buckets) { i -> jsGetFloat32(arr, i) }
        val rms = FloatArray(buckets) { i -> jsGetFloat32(arr, buckets + i) }
        return AudioWaveform(peaks = peaks, rms = rms, durationMillis = durMs.roundToLong().coerceAtLeast(0L))
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private class WebHtmlSound(
    private val audio: JsAny,
    private val onRelease: () -> Unit,
    private val initialDurationMillis: Long,
) : Sound {
    private var released = false
    private var playRequested = false
    private var hasEnded = false

    fun markEnded() {
        playRequested = false
        hasEnded = true
    }

    override val durationMillis: Long
        get() = if (released) initialDurationMillis else jsAudioDurationMs(audio).roundToLong().takeIf { it > 0L } ?: initialDurationMillis

    override val positionMillis: Long
        get() = if (released) 0L else jsAudioCurrentTimeMs(audio).roundToLong().coerceAtLeast(0L)

    // HTMLAudioElement.play() resolves asynchronously: reporting playRequested immediately
    // prevents AttachmentActions.follow() from mistaking tick 0 for a natural playback end.
    override val isPlaying: Boolean
        get() = !released && !hasEnded && (playRequested || jsAudioIsPlaying(audio))

    override fun play() {
        if (released) return
        hasEnded = false
        playRequested = true
        jsAudioPlay(audio) {
            playRequested = false
        }
    }

    override fun pause() {
        if (released) return
        playRequested = false
        jsAudioPause(audio)
    }

    override fun seekTo(positionMillis: Long) {
        if (!released) {
            hasEnded = false
            jsAudioSeek(audio, positionMillis.toDouble() / 1000.0)
        }
    }

    override fun setVolume(volume: Float) {
        if (!released) jsAudioSetVolume(audio, volume)
    }

    override fun setMuted(muted: Boolean) {
        if (!released) jsAudioSetMuted(audio, muted)
    }

    override fun setLooping(looping: Boolean) {
        if (!released) jsAudioSetLooping(audio, looping)
    }

    override fun release() {
        if (released) return
        released = true
        playRequested = false
        jsAudioRelease(audio)
        runCatching { onRelease() }
    }
}
