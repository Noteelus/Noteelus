package com.melanoxy.noteelus.feature.pane.items.noteeAttachment

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.melanoxy.noteelus.feature.pane.items.noteePictureCollage.isNoteeGifName
import com.melanoxy.noteelus.core.common.FileType
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The large view of the pane's pictures, gifs and videos (docs/design/pictures-large.md): a long
// press on one (NoteeHoldCue.kt) (or « Agrandir » on a finger's pane) shows it over the whole window, whole, at its
// own proportions, and ← and → go through the others of the note in their order. Its state lives in
// the pane, under the lock: the app lock takes it out with the screens, and the pane closes it at
// the lock of a container and when another note opens. It writes nothing into the note

enum class NoteeLargeKind { Picture, Gif, Video, Audio, Pdf, Comic }

enum class MediaFullScreenOrientation {
    Unspecified,
    Landscape,
    Portrait,
}

internal fun preferredFullScreenOrientationFor(aspectRatio: Float?): MediaFullScreenOrientation {
    if (aspectRatio == null || !aspectRatio.isFinite() || aspectRatio <= 0f) {
        return MediaFullScreenOrientation.Unspecified
    }
    return when {
        aspectRatio > 1.05f -> MediaFullScreenOrientation.Landscape
        aspectRatio < 0.95f -> MediaFullScreenOrientation.Portrait
        else -> MediaFullScreenOrientation.Unspecified
    }
}

// For tests: hears (isFullScreen, preferredOrientation) requested from NoteeFullWindow
@Volatile
internal var noteeFullScreenOrientationProbe: ((isFullScreen: Boolean, orientation: MediaFullScreenOrientation) -> Unit)? = null

// One picture, gif or video of the note, where the pane shows it: its block's key and its rank in it
class NoteeLargeEntry(
    val itemKey: String,
    val index: Int,
    val file: NoteeAttachedFile,
    val kind: NoteeLargeKind,
    // A video's player: its playback, its play and pause, its first picture
    val uiState: NoteeAttachmentUiState,
)

@Stable
class NoteeLargeViewer {
    // The note's pictures, gifs and videos in its order, read again each time the pane is built
    var entries by mutableStateOf<List<NoteeLargeEntry>>(emptyList())
        private set

    // The one shown, by its block and rank: the same file can be twice in a note
    private var shownAt by mutableStateOf<Pair<String, Int>?>(null)
    // Stable identity of the shown media: filename + occurrence rank among entries sharing that name.
    // Prevents an earlier attachment appearing/merging from stealing shownAt's (itemKey, index) slot.
    private var shownStableTarget by mutableStateOf<Pair<String, Int>?>(null)

    val isOpen: Boolean get() = shownAt != null

    var isFullScreen by mutableStateOf(false)
        private set

    var openedDirectlyInFullScreen by mutableStateOf(false)
        private set

    var initialPdfPageIndex by mutableStateOf(0)
        private set

    var openPdfAsComic by mutableStateOf(false)
        private set

    // Its rank in entries, null while closed
    val shown: Int?
        get() {
            val at = shownAt ?: return null
            return entries.indexOfFirst { it.itemKey == at.first && it.index == at.second }.takeIf { it >= 0 }
        }

    val shownEntry: NoteeLargeEntry? get() = shown?.let { entries[it] }

    // Stable identity for the shown media across sibling itemKey shifts (e.g. an image above it
    // downloading and merging into a gallery) and OnlineOnly <-> Video transitions: filename + its
    // occurrence rank among entries sharing that filename.
    val shownStableKey: Pair<String, Int>?
        get() = shown?.let { stableKeyAt(entries, it) }

    fun open(itemKey: String, index: Int, fullScreen: Boolean = false, initialPdfPage: Int = 0) {
        initialPdfPageIndex = initialPdfPage.coerceAtLeast(0)
        openPdfAsComic = false
        shownAt = itemKey to index
        val idx = entries.indexOfFirst { it.itemKey == itemKey && it.index == index }
        shownStableTarget = if (idx >= 0) stableKeyAt(entries, idx) else null
        isFullScreen = fullScreen
        openedDirectlyInFullScreen = fullScreen
    }

    /** Opens a PDF (or comic) entry explicitly inside the YACReader-style Comic Reader. */
    fun openAsComic(itemKey: String, index: Int, fullScreen: Boolean = false) {
        initialPdfPageIndex = 0
        openPdfAsComic = true
        shownAt = itemKey to index
        val idx = entries.indexOfFirst { it.itemKey == itemKey && it.index == index }
        shownStableTarget = if (idx >= 0) stableKeyAt(entries, idx) else null
        isFullScreen = fullScreen
        openedDirectlyInFullScreen = fullScreen
    }

    /**
     * Opens the first entry whose storage name matches [storedName] (used e.g. when jumping directly
     * to a specific PDF page from DeepSearch). Returns true if a matching entry was found and opened.
     */
    fun openByStoredName(storedName: String, initialPdfPage: Int = 0): Boolean {
        val target = entries.firstOrNull { it.file.name.equals(storedName, ignoreCase = true) } ?: return false
        open(target.itemKey, target.index, fullScreen = false, initialPdfPage = initialPdfPage)
        return true
    }

    fun enterFullScreen() {
        if (isOpen) isFullScreen = true
    }

    fun exitFullScreen() {
        isFullScreen = false
        openedDirectlyInFullScreen = false
    }

    fun toggleFullScreen() {
        if (isFullScreen) exitFullScreen() else enterFullScreen()
    }

    fun close() {
        shownAt = null
        shownStableTarget = null
        isFullScreen = false
        openedDirectlyInFullScreen = false
        initialPdfPageIndex = 0
        openPdfAsComic = false
    }

    fun clearInitialPdfPage() {
        initialPdfPageIndex = 0
    }

    // The next one (1) or the one before (-1); nothing past the first or the last
    fun go(by: Int) {
        val at = shown ?: return
        val nextIndex = at + by
        val next = entries.getOrNull(nextIndex) ?: return
        openPdfAsComic = false
        shownAt = next.itemKey to next.index
        shownStableTarget = stableKeyAt(entries, nextIndex)
    }

    fun jumpTo(entry: NoteeLargeEntry) {
        val idx = entries.indexOfFirst { it.itemKey == entry.itemKey && it.index == entry.index }
        if (idx < 0) return
        openPdfAsComic = entry.kind == NoteeLargeKind.Pdf && openPdfAsComic
        shownAt = entry.itemKey to entry.index
        shownStableTarget = stableKeyAt(entries, idx)
    }

    // The note built again: the one shown stays anchored to the same media file even when earlier
    // attachments appear or merge and shift itemKeys, or closes when the note no longer holds it.
    fun update(media: List<NoteeLargeEntry>) {
        entries = media
        val at = shownAt ?: return
        val currentIdx = media.indexOfFirst { it.itemKey == at.first && it.index == at.second }
        val expected = shownStableTarget
        if (expected != null) {
            if (currentIdx >= 0 && media[currentIdx].file.name == expected.first) {
                shownStableTarget = stableKeyAt(media, currentIdx)
                return
            }
            val match = media.indices.firstOrNull { stableKeyAt(media, it) == expected }
                ?: media.indexOfFirst { it.file.name == expected.first }.takeIf { it >= 0 }
            if (match != null) {
                shownAt = media[match].itemKey to media[match].index
                shownStableTarget = stableKeyAt(media, match)
            } else {
                close()
            }
            return
        }
        if (currentIdx >= 0) {
            shownStableTarget = stableKeyAt(media, currentIdx)
        } else {
            close()
        }
    }

    private fun stableKeyAt(list: List<NoteeLargeEntry>, index: Int): Pair<String, Int> {
        val targetName = list[index].file.name
        var occurrence = 0
        for (i in 0 until index) {
            if (list[i].file.name == targetName) occurrence++
        }
        return targetName to occurrence
    }
}

// The pane's large view, null outside the pane (an export, a note shown elsewhere) and inside the
// large view itself
val LocalNoteeLargeViewer = staticCompositionLocalOf<NoteeLargeViewer?> { null }

// The pictures, gifs and videos of a note's items in their order, those of its sections and frames too
fun noteeLargeEntriesOf(attachments: List<Pair<String, NoteeAttachmentUiState>>): List<NoteeLargeEntry> =
    attachments.flatMap { (key, uiState) ->
        when (uiState.kind) {
            NoteeAttachmentKind.Gallery -> uiState.files.mapIndexed { index, file ->
                NoteeLargeEntry(key, index, file, if (isNoteeGifName(file.path)) NoteeLargeKind.Gif else NoteeLargeKind.Picture, uiState)
            }
            NoteeAttachmentKind.Video -> uiState.files.mapIndexed { index, file -> NoteeLargeEntry(key, index, file, NoteeLargeKind.Video, uiState) }
            NoteeAttachmentKind.Pdf -> if (uiState.viewsPdfItself) {
                uiState.files.mapIndexed { index, file -> NoteeLargeEntry(key, index, file, NoteeLargeKind.Pdf, uiState) }
            } else {
                emptyList()
            }
            NoteeAttachmentKind.Comic -> if (uiState.viewsComicItself) {
                uiState.files.mapIndexed { index, file -> NoteeLargeEntry(key, index, file, NoteeLargeKind.Comic, uiState) }
            } else {
                emptyList()
            }
            NoteeAttachmentKind.OnlineOnly -> uiState.files.mapIndexedNotNull { index, file ->
                when (FileType.fromExtension(file.name.substringAfterLast('.', ""))) {
                    FileType.VIDEO -> NoteeLargeEntry(key, index, file, NoteeLargeKind.Video, uiState)
                    FileType.COMIC -> if (uiState.viewsComicItself) NoteeLargeEntry(key, index, file, NoteeLargeKind.Comic, uiState) else null
                    else -> null
                }
            }
            else -> emptyList()
        }
    }

// What opens a picture large for a screen reader or a switch, as a click does: the picture lost its
// own click when the large view came, and gets this one instead
internal fun Modifier.noteeOpensLargeForAccessibility(onOpen: (() -> Unit)?): Modifier =
    if (onOpen == null) this else semantics { onClick { onOpen(); true } }

// A click and a double click of a picture, told apart. A click is a press of the main button or a
// finger that lifts where it went down, before a long press, that nothing inside took (the « ··· »,
// a gif's button, a video's mark take theirs). Where a double click means something now
// (isDoubleClickOn), a click waits the platform's double-click time before it counts, so that the
// second click of a double click never opens anything; elsewhere it counts at once. Read in the last
// pass, after what is inside, and taking nothing, so that a drag, a right click or a long press goes
// on as without it
internal fun Modifier.noteeClicks(
    key: Any?,
    onClick: ((Offset) -> Unit)?,
    onDoubleClick: ((Offset) -> Unit)? = null,
    isDoubleClickOn: (Offset) -> Boolean = { onDoubleClick != null },
    isDoubleClickPair: ((first: Offset, second: Offset) -> Boolean)? = null,
): Modifier = if (onClick == null && onDoubleClick == null) this else pointerInput(key) {
    coroutineScope {
        var waiting: Job? = null
        var lastUp = 0L
        var lastAt = Offset.Unspecified
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.type != PointerEventType.Press) continue
                val down = event.changes.firstOrNull { it.pressed } ?: continue
                // Another press while a click waits: the second of a double click, or another gesture
                waiting?.cancel()
                waiting = null
                if (down.type != PointerType.Touch && !event.buttons.isPrimaryPressed) {
                    lastAt = Offset.Unspecified
                    continue
                }
                val up = awaitTap(down)
                if (up == null) {
                    lastAt = Offset.Unspecified
                    continue
                }
                val at = up.position
                val isDouble = lastAt != Offset.Unspecified &&
                    down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis &&
                    (isDoubleClickPair?.invoke(lastAt, at)
                        ?: ((at - lastAt).getDistance() < viewConfiguration.touchSlop))
                if (isDouble && onDoubleClick != null && isDoubleClickOn(at)) {
                    lastAt = Offset.Unspecified
                    onDoubleClick(at)
                    continue
                }
                lastUp = up.uptimeMillis
                lastAt = at
                val click = onClick ?: continue
                if (onDoubleClick != null && isDoubleClickOn(at)) {
                    val wait = viewConfiguration.doubleTapTimeoutMillis
                    waiting = launch {
                        delay(wait)
                        click(at)
                    }
                } else click(at)
            }
        }
    }
}

internal class StationaryRelease(val up: PointerInputChange, val durationMillis: Long)

// The release of a primary press that stayed still, unconsumed and alone until it lifted, with its
// duration; null if anything moved, joined, or consumed it along the way. onMoved hears the moment
// it moves past the slop or is joined, while it is still down
internal suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitStationaryRelease(
    down: PointerInputChange,
    onMoved: (() -> Unit)? = null,
): StationaryRelease? {
    var isStill = !down.isConsumed
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        val wasStill = isStill
        if (event.changes.count { it.pressed } > 1) isStill = false
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) isStill = false
        if (wasStill && !isStill) onMoved?.invoke()
        if (!change.pressed) {
            return if (isStill && !change.isConsumed) StationaryRelease(change, change.uptimeMillis - down.uptimeMillis) else null
        }
    }
}

// The release of a press that is a click: the same pointer up, not moved past the slop, before a
// long press, alone, and taken by nothing on the way. null for anything else
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitTap(down: PointerInputChange): PointerInputChange? =
    awaitStationaryRelease(down)?.takeIf { it.durationMillis <= viewConfiguration.longPressTimeoutMillis }?.up
