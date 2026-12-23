package com.melanoxy.noteelus.data.services

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource

// Opens a file of a note in the app the system gives its kind: the default app on a computer, the
// one Android picks, Quick Look on iOS, a fake in the tests. Each platform binds its own in
// platformModule
interface FileOpener {
    // Throws when nothing can open the file, so that the pane can say so
    suspend fun open(path: String)
}

// Loads the sounds of a note. The pane plays one at a time and releases it before it loads another
const val DEFAULT_AUDIO_WAVEFORM_BUCKETS = 160

/**
 * Downsampled dual-envelope waveform (normalized peak & RMS amplitudes in `0f..1f` per bucket)
 * used to render the static Audacity-style audio curve and resting duration.
 */
data class AudioWaveform(
    val peaks: FloatArray,
    val rms: FloatArray,
    val durationMillis: Long,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is AudioWaveform &&
            durationMillis == other.durationMillis &&
            peaks.contentEquals(other.peaks) &&
            rms.contentEquals(other.rms))

    override fun hashCode(): Int {
        var result = peaks.contentHashCode()
        result = 31 * result + rms.contentHashCode()
        result = 31 * result + durationMillis.hashCode()
        return result
    }
}

interface SoundPlayer {
    // Whether the app plays a file of this name itself. When it cannot, the play button opens the
    // file in the system's player instead
    fun playsItself(name: String): Boolean

    // True when loadStream() supports progressive random-access playback without full local download
    val supportsStreaming: Boolean get() = false

    // Throws when the file cannot be read as a sound
    suspend fun load(path: String): Sound

    // Plays a progressive audio stream from a RandomAccessByteSource; owns and closes `source`
    suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String? = null): Sound {
        runCatching { source.close() }
        throw UnsupportedOperationException("Streaming is not supported by this SoundPlayer")
    }

    // Extracts a downsampled peak/RMS waveform + duration from a local audio file, or null if unsupported
    suspend fun waveformOf(path: String, buckets: Int = DEFAULT_AUDIO_WAVEFORM_BUCKETS): AudioWaveform? = null
}

// A sound loaded by a SoundPlayer, until it is released. Called on the main thread only
interface Sound {
    val durationMillis: Long
    val positionMillis: Long

    // False once it is paused or has played to its end
    val isPlaying: Boolean

    // Plays from where it is, or from the start once it has played to its end
    fun play()
    fun pause()
    fun release()
    fun seekTo(positionMillis: Long) {}
    fun setVolume(volume: Float) {}
    fun setMuted(muted: Boolean) {}
    fun setLooping(looping: Boolean) {}
}

// Plays the videos of a note inside it. A loaded video is a Sound, so that the pane plays one video
// or sound at a time and stops it when its note is left, as it does a sound
interface VideoPlayer {
    // Whether the app plays a file of this name inside the note. When it cannot, the play button
    // opens the file in the system's player instead
    fun playsItself(name: String): Boolean

    // True when loadStream() supports progressive random-access playback without full local download
    val supportsStreaming: Boolean get() = false

    // A frame of the video at atMillis (0 by default for the first picture), at most maxWidth pixels wide,
    // with its proportions and length. null when this device cannot read them
    suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long = 0L): VideoPoster?

    // Throws when the file cannot be played
    suspend fun load(path: String): Video

    // Plays a progressive stream from a RandomAccessByteSource; owns and closes `source`
    suspend fun loadStream(name: String, source: RandomAccessByteSource, sourcePath: String? = null): Video {
        runCatching { source.close() }
        throw UnsupportedOperationException("Streaming is not supported by this VideoPlayer")
    }

    // Reads a video frame at atMillis, dimensions, and duration from a progressive stream; owns and closes `source`
    suspend fun posterOfStream(name: String, source: RandomAccessByteSource, maxWidth: Int, atMillis: Long = 0L): VideoPoster? {
        runCatching { source.close() }
        return null
    }

    // Extracts preview thumbnails at each timestamp in timestampsMillis from one opened asset
    suspend fun thumbnailsOf(path: String, timestampsMillis: List<Long>, maxWidth: Int): List<ImageBitmap?> =
        timestampsMillis.map { posterOf(path, maxWidth, atMillis = it)?.picture }

    // Extracts preview thumbnails from a progressive stream; owns and closes `source`
    suspend fun thumbnailsOfStream(
        name: String,
        source: RandomAccessByteSource,
        timestampsMillis: List<Long>,
        maxWidth: Int,
    ): List<ImageBitmap?> {
        runCatching { source.close() }
        return emptyList()
    }
}

// What a video shows before it plays: its first picture, null where the device gives none, and the
// size of its pictures as they show, a phone's quarter turn applied
class VideoPoster(val picture: ImageBitmap?, val width: Int, val height: Int, val durationMillis: Long)

// A video loaded by a VideoPlayer, until it is released
interface Video : Sound {
    // Natural display size in pixels (rotation already applied), 0 until known
    val width: Int get() = 0
    val height: Int get() = 0

    // Captures a snapshot of the currently decoded frame for poster caching, or null if unavailable
    suspend fun captureCurrentFrame(): ImageBitmap? = null

    // Adjusts playback rate (1.0f = normal speed) where supported
    fun setPlaybackRate(rate: Float) {}

    // Its picture of now, filling the place it is given, which has the video's proportions
    @Composable
    fun Picture(modifier: Modifier)
}

// For a device that plays no video inside a note: its play button opens the file in the system's
// player
object OutsideVideoPlayer : VideoPlayer {
    override fun playsItself(name: String) = false
    override suspend fun posterOf(path: String, maxWidth: Int, atMillis: Long): VideoPoster? = null
    override suspend fun load(path: String): Video = error("Videos play in the system's player here")
}
