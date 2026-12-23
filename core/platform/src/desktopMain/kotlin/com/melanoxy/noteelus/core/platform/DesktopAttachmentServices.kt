package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.BooleanControl
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineEvent
import kotlin.math.log10

// The default app of the file's kind, as a double click in the Finder or the Explorer would open.
// Off the main thread: the system can take a moment to answer
class DesktopFileOpener : FileOpener {

    override suspend fun open(path: String) = withContext(Dispatchers.IO) {
        val file = File(path)
        check(file.exists()) { "File does not exist" }
        val osName = System.getProperty("os.name").orEmpty()
        val isMac = osName.contains("mac", ignoreCase = true)
        val isLinux = osName.contains("linux", ignoreCase = true)
        try {
            check(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) { "Nothing opens files here" }
            Desktop.getDesktop().open(file)
        } catch (primary: Exception) {
            AppDiagnostics.recordError(
                tag = "opener",
                event = "desktop_open_failed",
                details = "ext=${AppDiagnostics.safeExtensionOf(path)} size=${file.length()} macFallback=$isMac linuxFallback=$isLinux",
                throwable = primary,
            )
            if (isMac) {
                val exit = ProcessBuilder("/usr/bin/open", file.absolutePath).start().waitFor()
                if (exit == 0) return@withContext
                AppDiagnostics.recordError(
                    tag = "opener",
                    event = "mac_open_fallback_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(path)} exitCode=$exit",
                )
            } else if (isLinux) {
                val exit = runCatching {
                    ProcessBuilder("xdg-open", file.absolutePath)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                        .waitFor()
                }.getOrDefault(-1)
                if (exit == 0) return@withContext
                AppDiagnostics.recordError(
                    tag = "opener",
                    event = "linux_open_fallback_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(path)} exitCode=$exit",
                )
            }
            throw primary
        }
    }
}

// javax.sound plays only uncompressed sounds: .m4a, .mp3 and .aac open in the system's player
class JavaSoundPlayer : SoundPlayer {

    override fun playsItself(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("wav", "aif", "aiff", "au")

    override suspend fun load(path: String): Sound {
        val file = File(path).absoluteFile
        val clip = AudioSystem.getClip()
        try {
            AudioSystem.getAudioInputStream(file).use { clip.open(it) }
        } catch (e: Exception) {
            clip.close()
            throw e
        }
        return ClipSound(clip, file)
    }

    override suspend fun waveformOf(path: String, buckets: Int): AudioWaveform? =
        extractDesktopAudioWaveform(path, buckets)
}

private val heldSounds = ConcurrentHashMap.newKeySet<ClipSound>()

internal fun letGoOfSounds(path: String? = null) {
    letGoOfMacSounds(path)
    letGoOfJavaFxSounds(path)
    if (heldSounds.isEmpty()) return
    val root = path?.let { File(it).absoluteFile.toPath().normalize() }
    heldSounds.filter {
        root == null || it.file.toPath().normalize().startsWith(root)
    }.forEach { runCatching { it.release() } }
}

private class ClipSound(private val clip: Clip, val file: File) : Sound {

    // A clip stops by itself at its end, and starts running a moment after start(): this says what
    // the user asked for, until the end
    @Volatile
    private var playing = false
    private var currentVolume = 1f
    private var isMuted = false

    init {
        heldSounds += this
        clip.addLineListener { event ->
            if (event.type == LineEvent.Type.STOP && clip.framePosition >= clip.frameLength) playing = false
        }
    }

    override val durationMillis get() = clip.microsecondLength / 1000
    override val positionMillis get() = clip.microsecondPosition / 1000
    override val isPlaying get() = playing

    override fun play() {
        if (clip.framePosition >= clip.frameLength) clip.framePosition = 0
        playing = true
        clip.start()
    }

    override fun pause() {
        playing = false
        clip.stop()
    }

    override fun seekTo(positionMillis: Long) {
        val targetMicros = positionMillis.coerceIn(0L, durationMillis.coerceAtLeast(0L)) * 1000L
        runCatching { clip.microsecondPosition = targetMicros }
    }

    override fun setVolume(volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
        applyGain()
    }

    override fun setMuted(muted: Boolean) {
        isMuted = muted
        runCatching {
            if (clip.isControlSupported(BooleanControl.Type.MUTE)) {
                (clip.getControl(BooleanControl.Type.MUTE) as? BooleanControl)?.value = muted
            }
        }
        applyGain()
    }

    private fun applyGain() {
        runCatching {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val gain = clip.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl ?: return@runCatching
                val effective = if (isMuted) 0f else currentVolume
                val db = if (effective <= 0.0001f) gain.minimum else (20.0 * log10(effective.toDouble())).toFloat()
                gain.value = db.coerceIn(gain.minimum, gain.maximum)
            }
        }
    }

    override fun release() {
        playing = false
        heldSounds -= this
        clip.close()
    }
}
