package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.Sound
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.data.services.Video
import com.melanoxy.noteelus.data.services.VideoPlayer
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAudioState
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteePlayback
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_attachment_missing
import noteelus.composeapp.generated.resources.snackbar_attachment_open_failed
import org.jetbrains.compose.resources.StringResource

// How often a playing sound's position is shown again
private const val PLAYBACK_TICK_MILLIS = 250L

// How many first pictures of videos are kept, and the widths they are read at, in pixels
private const val POSTERS_KEPT = 8
private const val POSTER_WIDTH_STEP = 320
private const val MAX_POSTER_WIDTH = 1_920

private fun isVideo(name: String) = FileType.fromExtension(name.substringAfterLast('.', "")) == FileType.VIDEO

// Opens the files of the pane and plays its sounds and videos, one at a time. scope runs on the main thread,
// so that two taps never race and a platform player is only ever called from there. A file that is
// gone since the note was read says so instead of failing
internal class AttachmentActions(
    private val scope: CoroutineScope,
    private val storage: () -> FileStorageManager,
    private val opener: () -> FileOpener,
    private val player: () -> SoundPlayer,
    private val videos: () -> VideoPlayer,
    private val say: (StringResource) -> Unit,
    private val vault: () -> ContainerVault? = { null },
    private val onSealedPosterSaved: ((containerUuid: String, storedName: String) -> Unit)? = null,
) {

    private val playbackFlow = MutableStateFlow<NoteePlayback?>(null)
    val playback: StateFlow<NoteePlayback?> = playbackFlow

    private val audioFlow = MutableStateFlow(NoteeAudioState())
    val audio: StateFlow<NoteeAudioState> = audioFlow
    private var lastNonZeroVolume = 1f

    private var sound: Sound? = null
    private var ticker: Job? = null

    // Counts the taps on a play button and the stops: a load that waited for the disk while another
    // came gives up, so that two sounds never play
    private var request = 0

    // The first pictures of the last videos shown, so that the note read again at each key does not
    // read them again, the last one used at the end. Only touched on the main thread
    private val posters = mutableMapOf<String, VideoPoster?>()

    fun playsItself(name: String) = if (isVideo(name)) videos().playsItself(name) else player().playsItself(name)

    // Read at a width rounded up, so that a window being resized does not read it at each step
    suspend fun posterOf(file: NoteeAttachedFile, maxWidth: Int): VideoPoster? {
        val width = ((maxWidth + POSTER_WIDTH_STEP - 1) / POSTER_WIDTH_STEP * POSTER_WIDTH_STEP).coerceIn(POSTER_WIDTH_STEP, MAX_POSTER_WIDTH)
        val key = "${file.path}@$width"
        if (key in posters) return posters.remove(key).also { posters[key] = it }
        val poster = try {
            videos().posterOf(file.path, width)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // A video the device cannot read still shows, at the proportions of most videos, and
            // so it does when the player's native code does not load, an Error on the JVM
            null
        }
        if (poster != null || vault()?.isSealedPath(file.path) != true) {
            posters[key] = poster
            if (posters.size > POSTERS_KEPT) posters.remove(posters.keys.first())
        }
        val picture = poster?.picture
        if (picture != null) {
            val currentVault = vault()
            if (currentVault != null && currentVault.isSealedPath(file.path)) {
                scope.launch(Dispatchers.Default) {
                    runCatching {
                        if (!currentVault.hasSealedPosterForShownPath(file.path)) {
                            picture.encodePosterJpeg()?.let { jpeg ->
                                if (currentVault.saveSealedPosterForShownPath(file.path, jpeg) != null) {
                                    currentVault.containerUuidOfShownPath(file.path)?.let { cUuid ->
                                        onSealedPosterSaved?.invoke(cUuid, file.name)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                scope.launch(Dispatchers.Default) {
                    runCatching {
                        val store = storage()
                        if (!store.posterFileExists(file.name)) {
                            picture.encodePosterJpeg()?.let { jpeg -> store.savePosterFile(file.name, jpeg) }
                        }
                    }
                }
            }
        }
        return poster
    }

    // The system's player shows the video full window: the one of the pane stops first
    fun openFullWindow(file: NoteeAttachedFile) {
        stop()
        open(file)
    }

    fun open(file: NoteeAttachedFile) {
        scope.launch { if (isOnTheDevice(file.path)) openOutside(file.path) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (clamped > 0f) {
            lastNonZeroVolume = clamped
            audioFlow.value = NoteeAudioState(volume = clamped, isMuted = false)
        } else {
            audioFlow.value = NoteeAudioState(volume = lastNonZeroVolume, isMuted = true)
        }
        sound?.let(::applyAudio)
    }

    fun toggleMute() {
        val currentAudio = audioFlow.value
        if (currentAudio.isMuted || currentAudio.volume <= 0f) {
            audioFlow.value = NoteeAudioState(volume = lastNonZeroVolume.coerceIn(0.05f, 1f), isMuted = false)
        } else {
            audioFlow.value = currentAudio.copy(isMuted = true)
        }
        sound?.let(::applyAudio)
    }

    fun seek(file: NoteeAttachedFile, positionMillis: Long) {
        val current = sound
        val played = playbackFlow.value?.takeIf { it.path == file.path }
        if (current != null && played != null) {
            val target = positionMillis.coerceIn(0L, current.durationMillis.coerceAtLeast(0L))
            current.seekTo(target)
            playbackFlow.value = played.copy(positionMillis = target)
            return
        }
        loadAndPlay(file, seekToMillis = positionMillis)
    }

    fun playOrPause(file: NoteeAttachedFile) {
        val current = sound
        val played = playbackFlow.value?.takeIf { it.path == file.path }
        // One that played to its end is loaded and played again, from the start
        if (current != null && played != null && !played.hasEnded) {
            if (current.isPlaying) current.pause() else current.play()
            follow(file.path, current)
            return
        }
        loadAndPlay(file)
    }

    private fun loadAndPlay(file: NoteeAttachedFile, seekToMillis: Long? = null) {
        stop()
        val mine = request
        scope.launch {
            if (!isOnTheDevice(file.path) || mine != request) return@launch
            if (!playsItself(file.name)) return@launch openOutside(file.path)
            val isSound = !isVideo(file.name)
            // A sound is read whole before it plays: a long one would hold the window, so it is
            // read off the main thread, its chip waiting quietly meanwhile
            if (isSound) playbackFlow.value = NoteePlayback(file.path, isPlaying = false, positionMillis = 0, durationMillis = 0, isLoading = true)
            val loaded = try {
                if (isSound) withContext(Dispatchers.IO) { player().load(file.path) } else videos().load(file.path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A sound or a video the app cannot read may still play in the system's player,
                // unless the note was left or another file tapped while it tried. A player whose
                // native code does not load, as JavaFX's might on a computer it was never tried
                // on, throws an Error: the pane must not go down with it
                if (mine == request) {
                    playbackFlow.value = null
                    openOutside(file.path)
                }
                return@launch
            }
            if (mine != request) return@launch loaded.release()
            sound = loaded
            applyAudio(loaded)
            if (seekToMillis != null) {
                loaded.seekTo(seekToMillis.coerceIn(0L, loaded.durationMillis.coerceAtLeast(0L)))
            }
            loaded.play()
            follow(file.path, loaded)
        }
    }

    private fun applyAudio(target: Sound) {
        val state = audioFlow.value
        target.setVolume(state.volume)
        target.setMuted(state.isMuted)
    }

    // When its note is left, or the pane goes away
    fun stop() {
        request++
        ticker?.cancel()
        ticker = null
        sound?.release()
        sound = null
        playbackFlow.value = null
    }

    // The pane was built again: the sound whose line is gone stops
    fun stopUnlessIn(paths: Set<String>) {
        val playing = playbackFlow.value ?: return
        if (playing.path !in paths) stop()
    }

    fun clearPosters() {
        posters.clear()
    }

    // Shows where the sound is, again and again while it plays
    private fun follow(path: String, playing: Sound) {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                // Read once: a sound that ends between two reads would stop the ticker with its
                // chip still shown playing
                val isPlaying = playing.isPlaying
                playbackFlow.value = NoteePlayback(path, isPlaying, playing.positionMillis, playing.durationMillis, playing as? Video)
                if (!isPlaying) break
                delay(PLAYBACK_TICK_MILLIS)
            }
        }
    }

    private suspend fun isOnTheDevice(path: String): Boolean {
        val exists = try {
            val currentVault = vault()
            if (currentVault != null && currentVault.isSealedPath(path)) {
                currentVault.isSealedFilePresent(path)
            } else {
                storage().fileExists(path)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!exists) say(Res.string.snackbar_attachment_missing)
        return exists
    }

    private suspend fun openOutside(path: String) {
        try {
            opener().open(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            say(Res.string.snackbar_attachment_open_failed)
        }
    }
}

internal fun ImageBitmap.encodePosterJpeg(quality: Int = 82): ByteArray? {
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    readArgb(pixels, 0)
    return jpegOf(pixels, width, height, quality)
}
