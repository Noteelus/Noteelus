package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent

// The default app of the file's kind, as a double click in the Finder or the Explorer would open.
// Off the main thread: the system can take a moment to answer
class DesktopFileOpener : FileOpener {

    override suspend fun open(path: String) = withContext(Dispatchers.IO) {
        check(Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) { "Nothing opens files here" }
        Desktop.getDesktop().open(File(path))
    }
}

// javax.sound plays only uncompressed sounds: .m4a, .mp3 and .aac open in the system's player
class JavaSoundPlayer : SoundPlayer {

    override fun playsItself(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("wav", "aif", "aiff", "au")

    override suspend fun load(path: String): Sound {
        val clip = AudioSystem.getClip()
        try {
            AudioSystem.getAudioInputStream(File(path)).use { clip.open(it) }
        } catch (e: Exception) {
            clip.close()
            throw e
        }
        return ClipSound(clip)
    }
}

private class ClipSound(private val clip: Clip) : Sound {

    // A clip stops by itself at its end, and starts running a moment after start(): this says what
    // the user asked for, until the end
    @Volatile
    private var playing = false

    init {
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

    override fun release() {
        playing = false
        clip.close()
    }
}
