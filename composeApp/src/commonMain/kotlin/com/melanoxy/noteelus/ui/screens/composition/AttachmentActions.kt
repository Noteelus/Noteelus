package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.services.FileOpener
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.Sound
import com.melanoxy.noteelus.data.services.SoundPlayer
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteePlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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

// Opens the files of the pane and plays its sounds, one at a time. scope runs on the main thread,
// so that two taps never race and a platform player is only ever called from there. A file that is
// gone since the note was read says so instead of failing
internal class AttachmentActions(
    private val scope: CoroutineScope,
    private val storage: () -> FileStorageManager,
    private val opener: () -> FileOpener,
    private val player: () -> SoundPlayer,
    private val say: (StringResource) -> Unit,
) {

    private val playbackFlow = MutableStateFlow<NoteePlayback?>(null)
    val playback: StateFlow<NoteePlayback?> = playbackFlow

    private var sound: Sound? = null
    private var ticker: Job? = null

    // Counts the taps on a play button and the stops: a load that waited for the disk while another
    // came gives up, so that two sounds never play
    private var request = 0

    fun playsItself(name: String) = player().playsItself(name)

    fun open(file: NoteeAttachedFile) {
        scope.launch { if (isOnTheDevice(file.path)) openOutside(file.path) }
    }

    fun playOrPause(file: NoteeAttachedFile) {
        val current = sound
        if (current != null && playbackFlow.value?.path == file.path) {
            if (current.isPlaying) current.pause() else current.play()
            follow(file.path, current)
            return
        }
        stop()
        val mine = request
        scope.launch {
            if (!isOnTheDevice(file.path) || mine != request) return@launch
            if (!player().playsItself(file.name)) return@launch openOutside(file.path)
            val loaded = try {
                player().load(file.path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A sound the app cannot read may still play in the system's player
                return@launch openOutside(file.path)
            }
            if (mine != request) return@launch loaded.release()
            sound = loaded
            loaded.play()
            follow(file.path, loaded)
        }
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

    // Shows where the sound is, again and again while it plays
    private fun follow(path: String, playing: Sound) {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                playbackFlow.value = NoteePlayback(path, playing.isPlaying, playing.positionMillis, playing.durationMillis)
                if (!playing.isPlaying) break
                delay(PLAYBACK_TICK_MILLIS)
            }
        }
    }

    private suspend fun isOnTheDevice(path: String): Boolean {
        val exists = try {
            storage().fileExists(path)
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
