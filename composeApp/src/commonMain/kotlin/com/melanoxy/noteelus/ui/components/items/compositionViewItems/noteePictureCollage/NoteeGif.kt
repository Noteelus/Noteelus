package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteePictureCollage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeRoundControl
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Pause
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBlocks
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_audio_pause
import noteelus.composeapp.generated.resources.composition_audio_play
import org.jetbrains.compose.resources.stringResource
import kotlin.concurrent.Volatile

// How long the button of a gif stays after a tap of a finger on its picture
private const val TAP_SHOWN_MILLIS = 3_000L

// Réglages' « Animer les GIF », as the app gives it. Without it, as in a test of the pane alone, a
// gif plays
internal val LocalNoteeAnimatesGifs = staticCompositionLocalOf<StateFlow<Boolean>?> { null }

// A gif is known by its extension, as FileType reads every other kind
internal fun isNoteeGifName(path: String) = path.endsWith(".gif", ignoreCase = true)

// A gif playing in the pane. Its frames are read from the file as they are shown, never all of them
// at once, and drawn by the platform. Its calls are made on the main thread
internal interface NoteeGifPlayer {
    // Draws the frame of now filling a box of that size, and says whether there was one to draw.
    // It reads the state each new frame changes, so that a frame draws again and composes nothing
    fun DrawScope.drawFrame(size: Size): Boolean

    // Plays on from the frame it shows. Cancelled, it leaves that frame shown; it returns once it
    // has played as many times as its file says
    suspend fun play()

    // To the start again, for a gif played to its end
    fun rewind()

    fun close()
}

// Opens a gif to play it, off the main thread: null when it has a single frame, cannot be read, or
// the platform plays none. maxWidth and maxHeight are the size it shows at, in pixels, which a
// platform may decode it down to; either is null when the other one is enough
internal expect fun openNoteeGif(path: String, maxWidth: Int?, maxHeight: Int?): NoteeGifPlayer?

// Told of what the gifs do, for the tests. Always null in the app
internal interface NoteeGifProbe {
    fun opened(path: String) {}
    fun decoded(path: String, frame: Int) {}
    fun shown(path: String, frame: Int) {}
    fun closed(path: String) {}
}

@Volatile
internal var noteeGifProbe: NoteeGifProbe? = null

// One gif of the pane: its player once it is open, whether the owner paused it or it played to its
// end, whether it is on the screen, and what shows its button
@Stable
internal class NoteeGifState(val path: String) {
    var player by mutableStateOf<NoteeGifPlayer?>(null)
    var isPaused by mutableStateOf(false)
    var hasEnded by mutableStateOf(false)
    var isSeen by mutableStateOf(false)
    var isHovered by mutableStateOf(false)
    var taps by mutableIntStateOf(0)

    val isPlaying get() = !isPaused && !hasEnded

    // The button: a gif played to its end plays again from its start
    fun playOrPause() {
        if (hasEnded) {
            player?.rewind()
            hasEnded = false
            isPaused = false
        } else isPaused = !isPaused
    }
}

// The gif of a picture, or null when Réglages says not to animate gifs: it is then a picture as any
// other, its first frame. It is opened only once it is on the screen with the window in front, plays
// while it stays so, and is closed when it leaves the composition, as when its note is left or the
// app locks. decodeSize is the size it shows at, as NoteePicture decodes a picture
@Composable
internal fun rememberNoteeGif(path: String, decodeSize: Pair<Int?, Int?>): NoteeGifState? {
    val setting = LocalNoteeAnimatesGifs.current
    val animates = setting?.collectAsState()?.value ?: true
    if (!animates) return null
    val gif = remember(path) { NoteeGifState(path) }
    val window = LocalWindowInfo.current
    val size by rememberUpdatedState(decodeSize)
    LaunchedEffect(gif, window) {
        val canPlay = { gif.isSeen && window.isWindowFocused }
        snapshotFlow { canPlay() && gif.isPlaying }.first { it }
        var player: NoteeGifPlayer? = null
        try {
            // Never left open by a cancel that comes while it opens
            player = withContext(NonCancellable + Dispatchers.Default) { openNoteeGif(path, size.first, size.second) }
            currentCoroutineContext().ensureActive()
            // A gif of one frame is a picture
            val opened = player ?: return@LaunchedEffect
            noteeGifProbe?.opened(path)
            gif.player = opened
            snapshotFlow { canPlay() && gif.isPlaying }.collectLatest { plays ->
                if (!plays) return@collectLatest
                opened.play()
                gif.hasEnded = true
            }
        } finally {
            gif.player = null
            player?.close()
            if (player != null) noteeGifProbe?.closed(path)
        }
    }
    return gif
}

// The picture of a gif: the pointer over it shows its button, and a tap of a finger shows it for a
// moment; where it is says whether it is on the screen. Read without consuming, so that a click, a
// scroll or a long press goes on as without it
internal fun Modifier.noteeGif(gif: NoteeGifState): Modifier = onGloballyPositioned { coordinates ->
    val bounds = coordinates.boundsInWindow()
    val isSeen = bounds.width > 0f && bounds.height > 0f
    if (gif.isSeen != isSeen) gif.isSeen = isSeen
}.pointerInput(gif) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            if (change.type != PointerType.Touch) {
                when (event.type) {
                    PointerEventType.Enter, PointerEventType.Move -> gif.isHovered = true
                    PointerEventType.Exit -> gif.isHovered = false
                }
                continue
            }
            if (event.type != PointerEventType.Press) continue
            // A finger that moves past the slop scrolls, or stays down for a long press, and is no tap
            var isTap = true
            while (true) {
                val next = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == change.id } ?: break
                if ((next.position - change.position).getDistance() > viewConfiguration.touchSlop ||
                    next.uptimeMillis - change.uptimeMillis > viewConfiguration.longPressTimeoutMillis
                ) isTap = false
                if (!next.pressed) break
            }
            if (isTap) gif.taps++
        }
    }
}

// The play and pause of a gif, at the top left of its picture as the « ··· » is at its top right, a
// round control of the pane's family. It shows while the pointer is over the picture, or for a
// moment after a tap of a finger, once the gif is open
@Composable
internal fun BoxScope.NoteeGifButton(gif: NoteeGifState) {
    if (gif.player == null) return
    var isTapShown by remember { mutableStateOf(false) }
    LaunchedEffect(gif.taps) {
        if (gif.taps == 0) return@LaunchedEffect
        isTapShown = true
        delay(TAP_SHOWN_MILLIS)
        isTapShown = false
    }
    val shows = gif.isHovered || isTapShown
    val alpha by animateFloatAsState(if (shows) 1f else 0f)
    if (!shows && alpha == 0f) return
    val isTouch = LocalPaneBlocks.current?.isTouch ?: !platformIsDesktop()
    val isPlaying = gif.isPlaying
    Box(Modifier.align(Alignment.TopStart).padding(MediumPadding).alpha(alpha)) {
        NoteeRoundControl(
            size = if (isTouch) 32.dp else 24.dp,
            isLit = false,
            label = stringResource(if (isPlaying) Res.string.composition_audio_pause else Res.string.composition_audio_play),
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                gif.playOrPause()
            },
        ) { tint ->
            Icon(
                imageVector = if (isPlaying) NoteeIconPack.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (isTouch) 20.dp else 16.dp),
            )
        }
    }
}
