package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.crypto.RandomAccessByteSource
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private val MAC_AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "aif", "aiff", "flac", "caf", "au")

private val heldMacSounds = ConcurrentHashMap.newKeySet<MacAvSound>()

internal fun letGoOfMacSounds(path: String? = null) {
    if (heldMacSounds.isEmpty()) return
    val root = path?.let { File(it).absoluteFile.toPath().normalize() }
    heldMacSounds.filter {
        root == null || (it.file != null && it.file.toPath().normalize().startsWith(root))
    }.forEach { it.release() }
}

/**
 * Native macOS [SoundPlayer] backed by Apple's `AVFoundation` (`AVPlayer` & `AVAssetReader`)
 * through [MacAvNativeLoader]. Supports local playback, progressive HTTP Range streaming, and
 * fast peak/RMS waveform extraction for compressed and uncompressed audio.
 */
class MacAvSoundPlayer : SoundPlayer {

    override fun playsItself(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in MAC_AUDIO_EXTENSIONS

    override val supportsStreaming: Boolean = true

    override suspend fun load(path: String): Sound {
        val lib = MacAvNativeLoader.lib ?: error("AVFoundation native library unavailable")
        val file = File(path).absoluteFile
        return withContext(Dispatchers.IO) {
            openFromUrl(lib, file.absolutePath, file = file, nameForDiag = file.name)
        }
    }

    override suspend fun loadStream(
        name: String,
        source: RandomAccessByteSource,
        sourcePath: String?,
    ): Sound {
        if (!playsItself(name)) {
            runCatching { source.close() }
            throw IllegalArgumentException("Unsupported streaming audio format: $name")
        }
        val lib = MacAvNativeLoader.lib ?: run {
            runCatching { source.close() }
            error("AVFoundation native library unavailable")
        }
        var server: LocalVideoStreamServer? = null
        return try {
            val sourceSize = runCatching { source.size }.getOrNull()
            server = withContext(Dispatchers.IO) { LocalVideoStreamServer(name, source) }
            val activeServer = server
            val targetFile = sourcePath?.let { File(it).absoluteFile }
            val sound = withContext(Dispatchers.IO) {
                openFromUrl(lib, activeServer.url, file = targetFile, nameForDiag = name, sizeForDiag = sourceSize)
            }
            sound.attachOnRelease { activeServer.close() }
            sound
        } catch (t: Throwable) {
            if (t !is CancellationException) {
                AppDiagnostics.recordError(
                    tag = "avfoundation-audio",
                    event = "stream_open_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(name)} size=${runCatching { source.size }.getOrNull()}",
                    throwable = t,
                )
            }
            if (server != null) runCatching { server.close() } else runCatching { source.close() }
            throw t
        }
    }

    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? {
        if (!playsItself(path)) return null
        val lib = MacAvNativeLoader.lib ?: return null
        val file = File(path).absoluteFile
        if (!file.exists()) return null
        val safeBuckets = buckets.coerceIn(8, 2048)
        return withContext(Dispatchers.IO) {
            val peaks = FloatArray(safeBuckets)
            val rms = FloatArray(safeBuckets)
            val outDur = LongByReference()
            val errBuf = ByteArray(512)
            val rc = lib.nav_audio_waveform(file.absolutePath, safeBuckets, peaks, rms, outDur, errBuf, errBuf.size)
            if (rc != 0) {
                val err = errBuf.takeWhile { it != 0.toByte() }.toByteArray().decodeToString()
                AppDiagnostics.recordError(
                    tag = "avfoundation-audio",
                    event = "waveform_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} size=${file.length()} reason=$err",
                )
                return@withContext null
            }
            AudioWaveform(
                peaks = peaks,
                rms = rms,
                durationMillis = outDur.value.coerceAtLeast(0L),
            )
        }
    }

    private fun openFromUrl(
        lib: NoteelusAvPlayerLib,
        url: String,
        file: File?,
        nameForDiag: String,
        sizeForDiag: Long? = null,
    ): MacAvSound {
        val outDur = LongByReference()
        val errBuf = ByteArray(512)
        val handle = lib.nav_audio_open(url, outDur, errBuf, errBuf.size)
        if (handle == 0L) {
            val err = errBuf.takeWhile { it != 0.toByte() }.toByteArray().decodeToString()
            AppDiagnostics.recordError(
                tag = "avfoundation-audio",
                event = "open_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(nameForDiag)} size=${sizeForDiag ?: file?.length()} reason=$err",
            )
            error(err.ifBlank { "AVFoundation could not open $nameForDiag" })
        }
        return MacAvSound(
            lib = lib,
            handle = handle,
            file = file,
            initialDurationMs = outDur.value,
        )
    }
}

private class MacAvSound(
    private val lib: NoteelusAvPlayerLib,
    private val handle: Long,
    val file: File?,
    initialDurationMs: Long,
) : Sound {

    private val releaseHook = AtomicReference<(() -> Unit)?>(null)
    private val released = AtomicBoolean(false)
    private val playingFlag = AtomicBoolean(false)
    private val durationRef = AtomicLong(initialDurationMs.coerceAtLeast(0L))
    private val positionRef = AtomicLong(0L)
    private val lastPollNanos = AtomicLong(0L)
    private val stateLock = Any()

    private val outPos = LongByReference()
    private val outDur = LongByReference()
    private val outPlaying = IntByReference()
    private val outEnded = IntByReference()

    init {
        heldMacSounds += this
    }

    override val durationMillis: Long
        get() {
            pollStateIfDue()
            return durationRef.get()
        }

    override val positionMillis: Long
        get() {
            pollStateIfDue()
            return positionRef.get()
        }

    override val isPlaying: Boolean
        get() {
            pollStateIfDue()
            return playingFlag.get()
        }

    private fun pollStateIfDue(force: Boolean = false) {
        if (released.get()) return
        val now = System.nanoTime()
        val prev = lastPollNanos.get()
        if (!force && prev != 0L && now - prev < 20_000_000L) return
        synchronized(stateLock) {
            if (released.get()) return
            val innerNow = System.nanoTime()
            if (!force && lastPollNanos.get() != 0L && innerNow - lastPollNanos.get() < 20_000_000L) return
            if (lib.nav_get_state(handle, outPos, outDur, outPlaying, outEnded) == 0) {
                positionRef.set(outPos.value)
                if (outDur.value > 0L) durationRef.set(outDur.value)
                val isEnded = outEnded.value != 0
                val nativePlaying = outPlaying.value != 0
                if (isEnded || !nativePlaying) {
                    playingFlag.set(false)
                }
            }
            lastPollNanos.set(innerNow)
        }
    }

    override fun play() {
        if (released.get()) return
        synchronized(stateLock) {
            if (released.get()) return
            val dur = durationRef.get()
            if (dur > 0L && positionRef.get() >= dur) {
                positionRef.set(0L)
            }
            lib.nav_play(handle)
            playingFlag.set(true)
            lastPollNanos.set(System.nanoTime())
        }
    }

    override fun pause() {
        synchronized(stateLock) {
            playingFlag.set(false)
            if (!released.get()) {
                lib.nav_pause(handle)
                lastPollNanos.set(0L)
            }
        }
        pollStateIfDue(force = true)
    }

    override fun seekTo(positionMillis: Long) {
        if (released.get()) return
        synchronized(stateLock) {
            if (released.get()) return
            val dur = durationRef.get()
            val clamped = positionMillis.coerceIn(0L, dur.coerceAtLeast(0L))
            positionRef.set(clamped)
            lib.nav_seek(handle, clamped)
            lastPollNanos.set(System.nanoTime())
        }
    }

    override fun setVolume(volume: Float) {
        if (!released.get()) lib.nav_set_volume(handle, volume.coerceIn(0f, 1f))
    }

    override fun setMuted(muted: Boolean) {
        if (!released.get()) lib.nav_set_muted(handle, if (muted) 1 else 0)
    }

    fun attachOnRelease(hook: () -> Unit) {
        if (released.get()) {
            dispatchReleaseHook(hook)
        } else {
            releaseHook.set(hook)
            if (released.get()) {
                releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
            }
        }
    }

    private fun dispatchReleaseHook(hook: () -> Unit) {
        Thread({ runCatching { hook() } }, "noteelus-av-audio-release").apply {
            isDaemon = true
        }.start()
    }

    override fun release() {
        playingFlag.set(false)
        if (!released.compareAndSet(false, true)) return
        heldMacSounds -= this
        releaseHook.getAndSet(null)?.let(::dispatchReleaseHook)
        lib.nav_release(handle)
    }
}
