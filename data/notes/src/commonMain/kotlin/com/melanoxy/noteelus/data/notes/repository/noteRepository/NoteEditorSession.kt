package com.melanoxy.noteelus.data.notes.repository.noteRepository

import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.containerId
import com.melanoxy.noteelus.core.database.model.folderId
import com.melanoxy.noteelus.core.database.model.place
import com.melanoxy.noteelus.core.database.model.inExplorerOrder
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.common.diffEditSpan
import com.melanoxy.noteelus.core.common.isStaleRemoteSelectionEvent
import com.melanoxy.noteelus.core.common.mapCompositionAcrossDiff
import com.melanoxy.noteelus.core.common.mapOffsetAcrossDiff
import com.melanoxy.noteelus.core.common.mapRangeAcrossDiff
import com.melanoxy.noteelus.core.database.dao.FolderDao
import com.melanoxy.noteelus.core.database.dao.NoteDao
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.holdsItsText
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.hasPendingImports
import com.melanoxy.noteelus.core.notee.format.removePendingImportDests
import com.melanoxy.noteelus.core.notee.format.replacePendingImportDest
import com.melanoxy.noteelus.core.notee.format.stripPendingImportEmbeds
import com.melanoxy.noteelus.core.notee.code.utils.patchHighlightedSpans
import com.melanoxy.noteelus.core.notee.code.utils.SearchBarEditorUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource

private const val DRAFT_FOLDER_NAME = "Notes"
private const val LAUNCH_BUFFER_ID = 0L // the draft the editor starts on
private const val ASYNC_HIGHLIGHT_THRESHOLD = 100_000

// What the editor shows, as one value: a note's id can never meet another note's text
data class NoteEditorState(
    val folderId: Long?,
    val noteId: Long?, // null is a draft: text typed with no note open
    val textFieldValue: TextFieldValue,
    val savedText: String, // what the database holds, so that a save with nothing new is skipped
    val bufferId: Long, // new for each note opened, a draft that becomes a note keeps its own
    val undoHistory: UndoHistory = UndoHistory(), // goes with the text, so an undo stays in its note
    val containerId: Long? = null, // set instead of folderId for a note directly in a container
    // Reached by Précédent or Suivant: the pane shows it where it was left, as a note opened any other
    // way starts at its top
    val byHistory: Boolean = false,
    val remoteRevision: Long = 0L,
    val textVersion: Long = 1L,
    val highlightGeneration: Long = 0L,
) {
    // Where Nouvelle note, Importer and Télécharger go: the open note's folder or container
    val place: NotePlace? get() = folderId?.let { NotePlace.Folder(it) } ?: containerId?.let { NotePlace.Container(it) }
}

// A text of the rendered pane that has the focus, as the toolbar sees it: its buttons act there in
// place of the editor (docs/design/pane-editable.md, lot 6k)
interface NoteePaneFocus {
    val bufferId: Long

    // Formats the text selected there, or the word at its caret, with a toolbar function
    fun format(function: (TextAndSelection) -> TextAndSelection)

    // Writes the block a toolbar function writes on an empty line, after the block that text is in
    fun insertAfter(function: (TextAndSelection) -> TextAndSelection)

    // Writes a block of files at the line of that text the caret is on, as a block of its own under
    // it: after the block when the caret is on its last line. asBlock writes the files at an offset
    // of the note, onAnEmptyLine where insertAfter would write them
    fun insertAtCaretLine(asBlock: (TextAndSelection, Int) -> TextAndSelection, onAnEmptyLine: (TextAndSelection) -> TextAndSelection) =
        insertAfter(onAnEmptyLine)

    // Opens the link field on the selection of that text. A cell of a table has none yet
    fun link() {}

    // Where a search opened with the focus in this text starts in the note
    fun searchStartOffset(): Int? = null

    // Commits any in-progress IME composition and returns the caret's source offset in the note.
    fun flushAndOffset(): Int? = searchStartOffset()

    // Commits any in-progress IME composition and returns the active selection (or collapsed caret)
    // mapped to source offsets in the note.
    fun flushAndSelectionRange(): TextRange? = flushAndOffset()?.let { TextRange(it) }

    // Commits any in-progress IME composition and captures an immutable snapshot of where a newly
    // inserted block or attachment should land once focus leaves the pane (e.g. for a system picker).
    fun captureInsertionTarget(): PaneInsertionTarget? = null
}

sealed interface PaneInsertionTarget {
    val bufferId: Long
    val text: String

    data class Block(
        override val bufferId: Long,
        override val text: String,
        val range: IntRange,
        val before: Boolean = false,
        val inside: Boolean = false,
    ) : PaneInsertionTarget

    data class EmptyLine(
        override val bufferId: Long,
        override val text: String,
        val lineStart: Int,
    ) : PaneInsertionTarget

    data class AfterLine(
        override val bufferId: Long,
        override val text: String,
        val lineEnd: Int,
    ) : PaneInsertionTarget

    data class EmptyNote(
        override val bufferId: Long,
        override val text: String,
    ) : PaneInsertionTarget
}

data class PaneEditLocation(val bufferId: Long, val offset: Int, val selectionStart: Int = offset)

data class PaneCursorPlacement(val bufferId: Long, val offset: Int, val sequence: Long)

// The note the lock of a container left, and the editor's buffer right after it
data class LeftNote(val noteId: Long, val bufferId: Long)

data class LocalCursorLocation(
    val noteId: Long,
    val bufferId: Long,
    val selectionStart: Int,
    val selectionEnd: Int,
    val fromPane: Boolean,
)

data class RemoteTextShift(
    val revision: Long,
    val bufferId: Long,
    val start: Int,
    val oldEnd: Int,
    val newEnd: Int,
)

sealed interface LiveRemoteMergeResult {
    data object NotOpen : LiveRemoteMergeResult
    data class Unchanged(val text: String) : LiveRemoteMergeResult
    data class Applied(
        val previousText: String,
        val mergedText: String,
        val bufferId: Long,
    ) : LiveRemoteMergeResult
}

// The open note. All its text goes through here and it alone writes that text to the database
class NoteEditorSession(
    private val noteDao: NoteDao,
    private val folderDao: FolderDao,
    private val scope: CoroutineScope, // must outlive the ViewModels
    debounceMillis: Long,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic, // tells keys close together
    // The explorer's order on this device, which picks the note a folder opens on
    private val sortMode: suspend () -> SortMode = { SortMode.Manual },
    // The notes of encrypted containers: opened and sealed by the vault, the plain ones untouched
    private val sealed: SealedNotes = PlainNotesOnly,
    private val defaultFolderInActiveSpace: suspend (Long?) -> Long? = { null },
    private val defaultMediaStorage: () -> NoteMediaStorage = { NoteMediaStorage.LOCAL },
    private val highlight: (String) -> AnnotatedString, // called on the main thread and off it
) {

    private val editorStateMutableStateFlow = MutableStateFlow(
        NoteEditorState(
            folderId = null,
            noteId = null,
            textFieldValue = TextFieldValue(highlight("")),
            savedText = "",
            bufferId = LAUNCH_BUFFER_ID,
        )
    )
    val editorStateFlow: StateFlow<NoteEditorState> = editorStateMutableStateFlow.asStateFlow()

    private val localCursorMutableStateFlow = MutableStateFlow<LocalCursorLocation?>(null)
    val localCursorFlow: StateFlow<LocalCursorLocation?> = localCursorMutableStateFlow.asStateFlow()

    private class HighlightRequest(
        val bufferId: Long,
        val textVersion: Long,
        val highlightGeneration: Long,
        val text: String,
    )

    private class PendingHighlight(
        val bufferId: Long,
        val highlightGeneration: Long,
        val job: Job,
    )

    @OptIn(ExperimentalAtomicApi::class)
    private val pendingHighlightJob = AtomicReference<PendingHighlight?>(null)

    @OptIn(ExperimentalAtomicApi::class)
    private fun cancelHighlightJob() {
        while (true) {
            val prev = pendingHighlightJob.load() ?: return
            if (pendingHighlightJob.compareAndSet(prev, null)) {
                prev.job.cancel()
                return
            }
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    private fun scheduleAsyncHighlight(request: HighlightRequest?) {
        if (request == null) return
        lateinit var pending: PendingHighlight
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val highlighted = highlight(request.text)
            if (!isActive) return@launch
            editorStateMutableStateFlow.update { current ->
                if (current.bufferId == request.bufferId &&
                    current.textVersion == request.textVersion &&
                    current.highlightGeneration == request.highlightGeneration &&
                    current.textFieldValue.text == request.text
                ) {
                    current.copy(
                        textFieldValue = current.textFieldValue.copy(annotatedString = highlighted)
                    )
                } else {
                    current
                }
            }
            while (true) {
                val cur = pendingHighlightJob.load()
                if (cur !== pending || pendingHighlightJob.compareAndSet(cur, null)) break
            }
        }
        pending = PendingHighlight(request.bufferId, request.highlightGeneration, job)
        while (true) {
            val latest = editorStateMutableStateFlow.value
            if (latest.bufferId != request.bufferId ||
                latest.textVersion != request.textVersion ||
                latest.highlightGeneration != request.highlightGeneration
            ) {
                job.cancel()
                return
            }
            val prev = pendingHighlightJob.load()
            if (prev != null && prev.bufferId == request.bufferId && prev.highlightGeneration >= request.highlightGeneration) {
                job.cancel()
                return
            }
            if (pendingHighlightJob.compareAndSet(prev, pending)) {
                prev?.job?.cancel()
                job.start()
                return
            }
        }
    }

    @kotlin.concurrent.Volatile
    var lastLocalEditMillis: Long = 0L
        private set

    private data class RemoteShiftLog(
        val revision: Long = 0L,
        val bufferId: Long = LAUNCH_BUFFER_ID,
        val shifts: List<RemoteTextShift> = emptyList(),
    )

    private val remoteShiftLog = MutableStateFlow(RemoteShiftLog())

    private val recentRemoteBeforeTexts = MutableStateFlow<Pair<Long, List<String>>>(LAUNCH_BUFFER_ID to emptyList())

    fun currentRemoteRevision(): Long = remoteShiftLog.value.revision

    fun currentTextVersion(): Long = editorStateMutableStateFlow.value.textVersion

    private fun clearRecentRemoteBeforeTexts(bufferId: Long) {
        recentRemoteBeforeTexts.update { (trackedBuffer, list) ->
            if (trackedBuffer == bufferId && list.isEmpty()) trackedBuffer to list else bufferId to emptyList()
        }
    }

    private fun recordRecentRemoteBeforeText(bufferId: Long, previousText: String) {
        recentRemoteBeforeTexts.update { (trackedBuffer, list) ->
            val base = if (trackedBuffer == bufferId) list else emptyList()
            val updated = (base + previousText).let { if (it.size > 8) it.takeLast(8) else it }
            bufferId to updated
        }
    }

    fun mapOffsetSince(bufferId: Long, sinceRevision: Long, offset: Int, biasRight: Boolean = false): Int {
        val log = remoteShiftLog.value
        if (log.bufferId != bufferId) return offset.coerceAtLeast(0)
        var pos = offset.coerceAtLeast(0)
        for (shift in log.shifts) {
            if (shift.bufferId == bufferId && shift.revision > sinceRevision) {
                val delta = shift.newEnd - shift.oldEnd
                pos = when {
                    if (biasRight && shift.start == shift.oldEnd) pos < shift.start else pos <= shift.start -> pos
                    pos >= shift.oldEnd -> (pos + delta).coerceAtLeast(0)
                    else -> shift.newEnd.coerceAtLeast(0)
                }
            }
        }
        return pos
    }

    private var paneCursorSequence = 0L
    private val paneCursorPlacementMutableStateFlow = MutableStateFlow<PaneCursorPlacement?>(null)
    val paneCursorPlacementFlow: StateFlow<PaneCursorPlacement?> = paneCursorPlacementMutableStateFlow.asStateFlow()

    fun reportPaneCursorPlacement(bufferId: Long, offset: Int) {
        val state = editorStateMutableStateFlow.value
        if (state.bufferId != bufferId) return
        val clamped = offset.coerceIn(0, state.textFieldValue.text.length)
        paneCursorPlacementMutableStateFlow.value = PaneCursorPlacement(bufferId, clamped, ++paneCursorSequence)
    }

    fun updatePaneCursor(bufferId: Long, selectionStart: Int, selectionEnd: Int) {
        val state = editorStateMutableStateFlow.value
        if (state.bufferId != bufferId) return
        val len = state.textFieldValue.text.length
        val start = selectionStart.coerceIn(0, len)
        val end = selectionEnd.coerceIn(0, len)
        lastPaneEdit = PaneEditLocation(bufferId, end, start)
        reportPaneCursorPlacement(bufferId, end)
        val noteId = state.noteId ?: return
        localCursorMutableStateFlow.value = LocalCursorLocation(
            noteId = noteId,
            bufferId = bufferId,
            selectionStart = start,
            selectionEnd = end,
            fromPane = true,
        )
    }

    fun markOpenNoteSaved(noteId: Long, savedContent: String) {
        editorStateMutableStateFlow.update { current ->
            if (current.noteId == noteId && current.textFieldValue.text == savedContent && current.savedText != savedContent) {
                current.copy(savedText = savedContent)
            } else {
                current
            }
        }
    }

    // The notes opened in this run, for Précédent and Suivant. Written under the lock, where the
    // open note changes
    private var activeSpaceId: Long? = null
    private val historyBySpace = mutableMapOf<Long?, NoteNavigationHistory>(null to NoteNavigationHistory())
    private val history: NoteNavigationHistory
        get() = historyBySpace.getOrPut(activeSpaceId) { NoteNavigationHistory() }
    private val historyState = MutableStateFlow(NoteNavigationHistory.State())
    val historyStateFlow: StateFlow<NoteNavigationHistory.State> = historyState.asStateFlow()

    private fun syncHistoryState() {
        historyState.value = history.state.value
    }

    private fun forgetEverywhere(noteId: Long) {
        historyBySpace.values.forEach { it.forget(noteId) }
    }

    // The text of the pane that has the focus, null while the editor or nothing has it. Set and read
    // on the main thread, where the focus and the toolbar's clicks are
    var paneFocus: NoteePaneFocus? = null

    // The note offset last edited or focused in the rendered pane, for switching to the editor
    @kotlin.concurrent.Volatile
    var lastPaneEdit: PaneEditLocation? = null

    fun recordPaneEdit(bufferId: Long, offset: Int) {
        if (editorStateFlow.value.bufferId == bufferId) {
            lastPaneEdit = PaneEditLocation(bufferId, offset.coerceAtLeast(0))
        }
    }

    fun clearPaneEdit() {
        lastPaneEdit = null
    }

    fun clearPaneEditIfOutside(bufferId: Long, visibleRange: IntRange) {
        if (lastPaneEdit?.let { it.bufferId == bufferId && it.offset !in visibleRange } == true) {
            lastPaneEdit = null
        }
    }

    fun syncEditorCursorToPaneEdit(): Pair<Long, Int>? {
        val state = editorStateFlow.value
        val liveOffset = paneFocus?.takeIf { it.bufferId == state.bufferId }?.flushAndOffset()
        val target = liveOffset ?: lastPaneEdit?.takeIf { it.bufferId == state.bufferId }?.offset ?: return null
        lastPaneEdit = null
        var appliedOffset = target
        edit(state.bufferId) { current ->
            val clamped = target.coerceIn(0, current.text.length)
            appliedOffset = clamped
            current.copy(selection = TextRange(clamped), composition = null)
        }
        return state.bufferId to appliedOffset
    }

    // The find and replace bar of the open note, shared by the editor and the rendered pane
    var searchBarEditorUiState: SearchBarEditorUiState? = null

    // Only the text changes outside of this lock. Opening a note, saving and deleting each run
    // to the end, one at a time, so a save can never pass a newer one
    private val databaseMutex = Mutex()

    // Where the cursor was in each note left in this run, kept when another note takes its place.
    // Only read and written under the lock
    private val caretOfNotes = mutableMapOf<Long, TextRange>()

    init {
        autosave(debounceMillis)
    }

    @OptIn(FlowPreview::class)
    private fun autosave(debounceMillis: Long) {
        scope.launch {
            editorStateMutableStateFlow
                .map { it.textFieldValue.text }
                .distinctUntilChanged() // a cursor move must not hold the save back
                .debounce(debounceMillis)
                .collect {
                    scope.launch { flush() } // on its own, so a failed save does not end the autosave
                }
        }
    }

    // Read-only shared notes (e.g., incoming Drive links): refuses text edits, tidy, undo/redo, while still allowing selection
    @kotlin.concurrent.Volatile
    var readOnlyNoteIds: () -> Set<Long> = { emptySet() }

    private fun isCurrentNoteReadOnly(state: NoteEditorState): Boolean {
        val noteId = state.noteId ?: return false
        return noteId in readOnlyNoteIds()
    }

    data class PendingImportBatch(
        val bufferId: Long,
        val beforeText: String,
        val beforeSelection: TextRange,
        val afterText: String,
        val dests: List<String>,
    )

    private data class PendingCleanSnapshot(
        val bufferId: Long,
        val beforeText: String,
        val afterText: String,
    )

    private class RegisteredPendingImport(
        val batch: PendingImportBatch,
        val onCancel: (String) -> Unit,
    )

    private data class PendingBatchState(
        val expectedText: String,
        val removedDests: Set<String> = emptySet(),
        val hasReplaced: Boolean = false,
    )

    @kotlin.concurrent.Volatile
    private var pendingCleanSnapshot: PendingCleanSnapshot? = null

    private val pendingImportCancellers = MutableStateFlow<Map<String, RegisteredPendingImport>>(emptyMap())
    private val pendingBatchStates = MutableStateFlow<Map<PendingImportBatch, PendingBatchState>>(emptyMap())

    fun registerPendingImport(
        bufferId: Long,
        before: TextFieldValue,
        afterText: String,
        dests: List<String>,
        onCancel: ((String) -> Unit)? = null,
    ): PendingImportBatch {
        val existing = pendingCleanSnapshot
        val cleanBefore = if (existing != null && existing.bufferId == bufferId && existing.afterText == before.text) {
            existing.beforeText
        } else {
            stripPendingImportEmbeds(before.text)
        }
        pendingCleanSnapshot = PendingCleanSnapshot(bufferId, cleanBefore, afterText)
        val batch = PendingImportBatch(bufferId, before.text, before.selection, afterText, dests)
        pendingBatchStates.update { it + (batch to PendingBatchState(expectedText = afterText)) }
        if (onCancel != null) {
            val entry = RegisteredPendingImport(batch, onCancel)
            pendingImportCancellers.update { map ->
                val next = map.toMutableMap()
                dests.forEach { dest -> next[dest] = entry }
                next
            }
        }
        return batch
    }

    fun cancelPendingImport(bufferId: Long, dest: String) {
        var registered: RegisteredPendingImport? = null
        pendingImportCancellers.update { map ->
            registered = map[dest]
            if (registered == null) map else map - dest
        }
        val entry = registered
        if (entry != null && entry.batch.bufferId == bufferId) {
            removePendingImportTokens(entry.batch, setOf(dest))
            entry.onCancel(dest)
            return
        }
        var changed = false
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId != bufferId) return@update current
            val stripped = removePendingImportDests(current.textFieldValue.text, setOf(dest))
            if (stripped == current.textFieldValue.text) return@update current
            changed = true
            val selStart = current.textFieldValue.selection.start.coerceIn(0, stripped.length)
            val selEnd = current.textFieldValue.selection.end.coerceIn(0, stripped.length)
            fun cleanSteps(steps: List<TextFieldValue>): List<TextFieldValue> = steps.map { step ->
                val cleaned = removePendingImportDests(step.text, setOf(dest))
                if (cleaned == step.text) step
                else TextFieldValue(
                    cleaned,
                    TextRange(
                        step.selection.start.coerceIn(0, cleaned.length),
                        step.selection.end.coerceIn(0, cleaned.length),
                    ),
                )
            }
            var nextUndo = cleanSteps(current.undoHistory.undoSteps)
            if (nextUndo.lastOrNull()?.text == stripped) {
                nextUndo = nextUndo.dropLast(1)
            }
            val nextRedo = cleanSteps(current.undoHistory.redoSteps)
            current.copy(
                textFieldValue = TextFieldValue(highlight(stripped), TextRange(selStart, selEnd)),
                undoHistory = current.undoHistory.copy(undoSteps = nextUndo, redoSteps = nextRedo),
                textVersion = current.textVersion + 1L,
                highlightGeneration = current.highlightGeneration + 1L,
            )
        }
        if (changed) {
            cancelHighlightJob()
            clearRecentRemoteBeforeTexts(bufferId)
        }
    }

    fun unregisterPendingImport(batch: PendingImportBatch) {
        pendingImportCancellers.update { map ->
            if (map.values.none { it.batch == batch }) map
            else map.filterValues { it.batch != batch }
        }
        pendingBatchStates.update { map ->
            if (batch !in map) map else map - batch
        }
    }

    fun replacePendingImportToken(bufferId: Long, oldDest: String, newDest: String) {
        pendingImportCancellers.update { map -> if (oldDest !in map) map else map - oldDest }
        pendingBatchStates.update { map ->
            if (map.keys.none { oldDest in it.dests }) map
            else map.mapValues { (batch, state) ->
                if (oldDest in batch.dests && !state.hasReplaced) state.copy(hasReplaced = true) else state
            }
        }
        var changed = false
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId != bufferId) return@update current
            val currentReplaced = replacePendingImportDest(
                text = current.textFieldValue.text,
                selection = current.textFieldValue.selection,
                oldDest = oldDest,
                newDest = newDest,
            )
            val nextField = if (currentReplaced.text == current.textFieldValue.text) {
                current.textFieldValue
            } else {
                changed = true
                TextFieldValue(highlight(currentReplaced.text), currentReplaced.selection)
            }
            fun mapSteps(steps: List<TextFieldValue>): List<TextFieldValue> = steps.map { step ->
                val mapped = replacePendingImportDest(step.text, step.selection, oldDest, newDest)
                if (mapped.text == step.text) step else TextFieldValue(mapped.text, mapped.selection)
            }
            val nextHistory = current.undoHistory.copy(
                undoSteps = mapSteps(current.undoHistory.undoSteps),
                redoSteps = mapSteps(current.undoHistory.redoSteps),
            )
            current.copy(
                textFieldValue = nextField,
                undoHistory = nextHistory,
                textVersion = if (changed) current.textVersion + 1L else current.textVersion,
                highlightGeneration = if (changed) current.highlightGeneration + 1L else current.highlightGeneration,
            )
        }
        if (pendingCleanSnapshot?.bufferId == bufferId) {
            pendingCleanSnapshot = null
        }
        if (changed) {
            cancelHighlightJob()
            lastLocalEditMillis = now()
            clearRecentRemoteBeforeTexts(bufferId)
        }
    }

    fun removePendingImportTokens(batch: PendingImportBatch, destsToRemove: Set<String>) {
        if (destsToRemove.isEmpty()) return
        pendingImportCancellers.update { map ->
            if (destsToRemove.none { it in map }) map else map - destsToRemove
        }
        val prevState = pendingBatchStates.value[batch] ?: PendingBatchState(expectedText = batch.afterText)
        val allRemoved = prevState.removedDests + destsToRemove
        val allBatchRemoved = allRemoved.containsAll(batch.dests)
        var changed = false
        var stillHasPending = false
        var nextExpectedText: String? = null
        var markReplaced = false
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId != batch.bufferId) return@update current
            if (!prevState.hasReplaced &&
                allBatchRemoved &&
                current.textFieldValue.text == prevState.expectedText &&
                current.undoHistory.undoSteps.lastOrNull()?.text == batch.beforeText
            ) {
                changed = current.textFieldValue.text != batch.beforeText
                stillHasPending = hasPendingImports(batch.beforeText)
                return@update current.copy(
                    textFieldValue = TextFieldValue(highlight(batch.beforeText), batch.beforeSelection),
                    undoHistory = current.undoHistory.copy(
                        undoSteps = current.undoHistory.undoSteps.dropLast(1),
                    ),
                    textVersion = if (changed) current.textVersion + 1L else current.textVersion,
                    highlightGeneration = if (changed) current.highlightGeneration + 1L else current.highlightGeneration,
                )
            }

            val stripped = removePendingImportDests(current.textFieldValue.text, destsToRemove)
            stillHasPending = hasPendingImports(stripped)
            changed = stripped != current.textFieldValue.text
            if (!allBatchRemoved) {
                if (!prevState.hasReplaced && current.textFieldValue.text == prevState.expectedText) {
                    nextExpectedText = stripped
                } else {
                    markReplaced = true
                }
            }
            val nextField = if (changed) {
                val selStart = current.textFieldValue.selection.start.coerceIn(0, stripped.length)
                val selEnd = current.textFieldValue.selection.end.coerceIn(0, stripped.length)
                TextFieldValue(highlight(stripped), TextRange(selStart, selEnd))
            } else {
                current.textFieldValue
            }
            fun cleanSteps(steps: List<TextFieldValue>): List<TextFieldValue> = steps.map { step ->
                val cleaned = removePendingImportDests(step.text, destsToRemove)
                if (cleaned == step.text) step
                else TextFieldValue(
                    cleaned,
                    TextRange(
                        step.selection.start.coerceIn(0, cleaned.length),
                        step.selection.end.coerceIn(0, cleaned.length),
                    ),
                )
            }
            var nextUndo = cleanSteps(current.undoHistory.undoSteps)
            if (nextUndo.lastOrNull()?.text == stripped) {
                nextUndo = nextUndo.dropLast(1)
            }
            val nextRedo = cleanSteps(current.undoHistory.redoSteps)
            current.copy(
                textFieldValue = nextField,
                undoHistory = current.undoHistory.copy(undoSteps = nextUndo, redoSteps = nextRedo),
                textVersion = if (changed) current.textVersion + 1L else current.textVersion,
                highlightGeneration = if (changed) current.highlightGeneration + 1L else current.highlightGeneration,
            )
        }
        if (allBatchRemoved) {
            pendingBatchStates.update { map -> if (batch !in map) map else map - batch }
        } else {
            val expected = nextExpectedText
            pendingBatchStates.update { map ->
                val currentState = map[batch] ?: return@update map
                if (expected != null && !currentState.hasReplaced) {
                    map + (batch to currentState.copy(expectedText = expected, removedDests = allRemoved))
                } else if (markReplaced && !currentState.hasReplaced) {
                    map + (batch to currentState.copy(removedDests = allRemoved, hasReplaced = true))
                } else {
                    map + (batch to currentState.copy(removedDests = allRemoved))
                }
            }
            if (expected != null) {
                val snap = pendingCleanSnapshot
                if (snap != null && snap.bufferId == batch.bufferId && snap.afterText == prevState.expectedText) {
                    pendingCleanSnapshot = snap.copy(afterText = expected)
                }
            }
        }
        if (!stillHasPending && pendingCleanSnapshot?.bufferId == batch.bufferId) {
            pendingCleanSnapshot = null
        }
        if (changed) {
            cancelHighlightJob()
            clearRecentRemoteBeforeTexts(batch.bufferId)
        }
    }

    // ---- EDIT ----

    // Every text change comes here. bufferId is the one the caller read the text from: if another
    // note has been opened since, the edit was meant for that other note and is dropped. kind says
    // what the change is to Annuler: unless it is keys, it is a step of its own. The changes made
    // with one burst token, which the pane keeps while it types at one caret, are one step together
    fun edit(bufferId: Long, kind: EditKind = EditKind.Step, burst: Any? = null, change: (TextFieldValue) -> TextFieldValue) {
        editAndGetTextVersion(bufferId, kind, burst, change)
    }

    // What one change leaves: the state, whether its text changed, and the colouring still to do off
    // the main thread for a long text
    private class EditOutcome(
        val state: NoteEditorState,
        val textChanged: Boolean = false,
        val highlightRequest: HighlightRequest? = null,
    )

    // The state with a changed text or selection in it. patch moves the colours of a long text until
    // the full colouring is done
    private fun NoteEditorState.edited(
        changed: TextFieldValue,
        kind: EditKind,
        now: ComparableTimeMark,
        burst: Any?,
        patch: (AnnotatedString) -> AnnotatedString = { patchHighlightedSpans(it, changed.text) },
    ): EditOutcome {
        val didChangeText = changed.text != textFieldValue.text
        val nextVersion = if (didChangeText) textVersion + 1L else textVersion
        val nextGen = if (didChangeText) highlightGeneration + 1L else highlightGeneration
        val isAsync = didChangeText && changed.text.length >= ASYNC_HIGHLIGHT_THRESHOLD
        val nextAnnotated = when {
            !didChangeText -> textFieldValue.annotatedString
            isAsync -> patch(textFieldValue.annotatedString)
            else -> highlight(changed.text)
        }
        return EditOutcome(
            state = copy(
                textFieldValue = changed.copy(annotatedString = nextAnnotated),
                undoHistory = undoHistory.after(textFieldValue, changed, kind, now, burst),
                textVersion = nextVersion,
                highlightGeneration = nextGen,
            ),
            textChanged = didChangeText,
            highlightRequest = if (isAsync) HighlightRequest(bufferId, nextVersion, nextGen, changed.text) else null,
        )
    }

    // The state with another selection, its text the same
    private fun NoteEditorState.selecting(textFieldValue: TextFieldValue) = EditOutcome(copy(textFieldValue = textFieldValue))

    // Applies a change to the open buffer and does what follows it. null when another note has been
    // opened since
    private fun applyEdit(bufferId: Long, reportsCursor: () -> Boolean, change: (NoteEditorState) -> EditOutcome): NoteEditorState? {
        var applied: EditOutcome? = null
        editorStateMutableStateFlow.update { current ->
            val outcome = if (current.bufferId == bufferId) change(current) else null
            applied = outcome
            outcome?.state ?: current
        }
        val outcome = applied ?: return null
        val state = outcome.state
        if (outcome.textChanged) {
            if (outcome.highlightRequest != null) scheduleAsyncHighlight(outcome.highlightRequest) else cancelHighlightJob()
            lastLocalEditMillis = now()
            clearRecentRemoteBeforeTexts(bufferId)
        }
        val noteId = state.noteId
        if (noteId != null && reportsCursor()) {
            val sel = state.textFieldValue.selection
            localCursorMutableStateFlow.value = LocalCursorLocation(
                noteId = noteId,
                bufferId = state.bufferId,
                selectionStart = sel.start,
                selectionEnd = sel.end,
                fromPane = false,
            )
        }
        return state
    }

    fun editAndGetTextVersion(
        bufferId: Long,
        kind: EditKind = EditKind.Step,
        burst: Any? = null,
        change: (TextFieldValue) -> TextFieldValue,
    ): Long? {
        val now = timeSource.markNow()
        return applyEdit(bufferId, reportsCursor = { kind == EditKind.EditorKeys || paneFocus == null }) { current ->
            val changed = change(current.textFieldValue)
            if (isCurrentNoteReadOnly(current) && changed.text != current.textFieldValue.text) {
                current.selecting(current.textFieldValue.copy(selection = changed.selection))
            } else {
                current.edited(changed, kind, now, burst)
            }
        }?.textVersion
    }

    /**
     * Source-editor `onValueChange` entry point that rebases local typing/selection on top of any
     * concurrent remote edit that landed between the last Compose frame and this input event.
     */
    fun editFromEditorField(bufferId: Long, baseText: String, incoming: TextFieldValue) {
        val now = timeSource.markNow()
        applyEdit(bufferId, reportsCursor = { true }) { current ->
            val currentText = current.textFieldValue.text
            val staleBeforeText = recentRemoteBeforeTexts.value.let { (trackedBuffer, list) ->
                if (trackedBuffer == bufferId && list.isNotEmpty() && incoming.text != currentText) {
                    list.asReversed().firstOrNull { isStaleRemoteSelectionEvent(current.textFieldValue, incoming, it) }
                } else {
                    null
                }
            }
            if (staleBeforeText != null) {
                val mappedSel = mapRangeAcrossDiff(staleBeforeText, currentText, incoming.selection)
                return@applyEdit current.selecting(current.textFieldValue.copy(selection = mappedSel, composition = null))
            }
            if (currentText == baseText) {
                return@applyEdit if (isCurrentNoteReadOnly(current) && incoming.text != currentText) {
                    current.selecting(current.textFieldValue.copy(selection = incoming.selection))
                } else {
                    current.edited(incoming, EditKind.EditorKeys, now, burst = null)
                }
            }

            // A concurrent remote merge changed the note text since this frame was composed: rebase!
            if (isCurrentNoteReadOnly(current) || incoming.text == baseText) {
                val mappedSel = mapRangeAcrossDiff(baseText, currentText, incoming.selection)
                val mappedComp = mapCompositionAcrossDiff(baseText, currentText, incoming.composition)
                return@applyEdit current.selecting(current.textFieldValue.copy(selection = mappedSel, composition = mappedComp))
            }

            val (editStart, editEnd, typed) = editorDiffOf(baseText, incoming.text, incoming.selection.min)
            val mappedStart = mapOffsetAcrossDiff(baseText, currentText, editStart).coerceIn(0, currentText.length)
            val mappedEnd = mapOffsetAcrossDiff(baseText, currentText, editEnd).coerceIn(mappedStart, currentText.length)
            val rebasedText = currentText.replaceRange(mappedStart, mappedEnd, typed)
            val rebasedCaret = (mappedStart + typed.length).coerceIn(0, rebasedText.length)
            val rebasedComposition = incoming.composition?.let { comp ->
                val shift = mappedStart - editStart
                TextRange(
                    (comp.start + shift).coerceIn(0, rebasedText.length),
                    (comp.end + shift).coerceIn(0, rebasedText.length),
                )
            }
            val rebased = TextFieldValue(rebasedText, TextRange(rebasedCaret), rebasedComposition)
            current.edited(rebased, EditKind.EditorKeys, now, burst = null) { annotated ->
                patchHighlightedSpans(annotated, rebasedText, mappedStart, mappedEnd - mappedStart, typed.length)
            }
        }
    }

    // The note tidied, no step of its own: the steps from the from-th on are tidied with it, and one
    // that would show nothing new goes (UndoHistory.tidied). The cursor stays where it was
    fun tidy(bufferId: Long, from: Int, tidy: (String) -> String, showsTheSame: (String, String) -> Boolean) {
        var didChange = false
        editorStateMutableStateFlow.update { current ->
            if (isCurrentNoteReadOnly(current)) {
                didChange = false
                return@update current
            }
            val text = current.textFieldValue.text
            val tidied = tidy(text)
            if (current.bufferId != bufferId || tidied == text) {
                didChange = false
                current
            } else {
                didChange = true
                val selection = current.textFieldValue.selection
                val changed = TextFieldValue(tidied, TextRange(selection.start.coerceAtMost(tidied.length), selection.end.coerceAtMost(tidied.length)))
                current.copy(
                    textFieldValue = changed.copy(annotatedString = highlight(tidied)),
                    undoHistory = current.undoHistory.tidied(from, tidied, tidy, showsTheSame),
                    textVersion = current.textVersion + 1L,
                    highlightGeneration = current.highlightGeneration + 1L,
                )
            }
        }
        if (didChange) cancelHighlightJob()
    }

    // The colours change, the text does not: the theme changed. Annuler and the save see nothing
    // The colouring of a text, for what puts search marks on top of it
    fun highlighted(text: String): AnnotatedString = highlight(text)

    fun restyle() {
        var asyncRequest: HighlightRequest? = null
        editorStateMutableStateFlow.update { current ->
            val nextGen = current.highlightGeneration + 1L
            val text = current.textFieldValue.text
            if (text.length >= ASYNC_HIGHLIGHT_THRESHOLD) {
                asyncRequest = HighlightRequest(current.bufferId, current.textVersion, nextGen, text)
                current.copy(highlightGeneration = nextGen)
            } else {
                asyncRequest = null
                current.copy(
                    textFieldValue = current.textFieldValue.copy(annotatedString = highlight(text)),
                    highlightGeneration = nextGen,
                )
            }
        }
        if (asyncRequest != null) scheduleAsyncHighlight(asyncRequest) else cancelHighlightJob()
    }

    fun insertContentAtCursorPosition(bufferId: Long, content: String) {
        edit(bufferId) { textFieldValue ->
            val position = textFieldValue.selection.start
            textFieldValue.copy(
                text = textFieldValue.text.substring(0, position) + content + textFieldValue.text.substring(position)
            )
        }
    }

    // For search only: colors and selection. A result computed on an older text is dropped
    fun setSearchHighlight(bufferId: Long, annotatedString: AnnotatedString, selection: TextRange) {
        var updated = false
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId == bufferId && current.textFieldValue.text == annotatedString.text) {
                updated = true
                current.copy(
                    textFieldValue = current.textFieldValue.copy(
                        annotatedString = annotatedString,
                        selection = selection,
                    ),
                    highlightGeneration = current.highlightGeneration + 1L,
                )
            } else {
                updated = false
                current
            }
        }
        if (updated) cancelHighlightJob()
    }

    // ---- UNDO ----

    // Annuler: the note goes back to what it was before its latest step, its cursor with it, and
    // is saved as after any edit
    fun undo(bufferId: Long) {
        goThroughHistory(bufferId, UndoHistory::undo)
    }

    // Rétablir: the note goes back to what it was before the latest undo
    fun redo(bufferId: Long) {
        goThroughHistory(bufferId, UndoHistory::redo)
    }

    // Leaves nothing to undo or redo. A note opened starts that way already. Drive does not use it:
    // a text it brings into the open note is one step that Annuler takes back, see replaceOpenText
    fun clearUndoHistory(bufferId: Long) {
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId == bufferId) current.copy(undoHistory = UndoHistory()) else current
        }
    }

    private fun goThroughHistory(
        bufferId: Long,
        move: (UndoHistory, TextFieldValue) -> Pair<TextFieldValue, UndoHistory>?,
    ) {
        var didMove = false
        var didChangeText = false
        var asyncRequest: HighlightRequest? = null
        editorStateMutableStateFlow.update { current ->
            asyncRequest = null
            if (isCurrentNoteReadOnly(current)) {
                didMove = false
                didChangeText = false
                return@update current
            }
            val moved = if (current.bufferId == bufferId) move(current.undoHistory, current.textFieldValue) else null
            if (moved != null) {
                didMove = true
                val (textFieldValue, undoHistory) = moved
                val textChanged = textFieldValue.text != current.textFieldValue.text
                if (textChanged) didChangeText = true
                val nextVersion = if (textChanged) current.textVersion + 1L else current.textVersion
                val nextGen = current.highlightGeneration + 1L
                val annotated = if (textFieldValue.text.length >= ASYNC_HIGHLIGHT_THRESHOLD) {
                    asyncRequest = HighlightRequest(bufferId, nextVersion, nextGen, textFieldValue.text)
                    patchHighlightedSpans(current.textFieldValue.annotatedString, textFieldValue.text)
                } else {
                    highlight(textFieldValue.text)
                }
                current.copy(
                    textFieldValue = textFieldValue.copy(annotatedString = annotated),
                    undoHistory = undoHistory,
                    textVersion = nextVersion,
                    highlightGeneration = nextGen,
                )
            } else {
                didMove = false
                current
            }
        }
        if (asyncRequest != null) scheduleAsyncHighlight(asyncRequest) else if (didMove) cancelHighlightJob()
        if (didChangeText) clearRecentRemoteBeforeTexts(bufferId)
    }

    // ---- OPEN ----

    // A note opens with the cursor at its start, where it shows from its top. withItsCaret puts it
    // back where the user left it in this run, or at the end of a note not opened yet: the Mac's
    // explorer takes the user into the note, where the cursor shows
    // byLink says the note is opened by a tap on its chip in the open note: the pane then shows the
    // arrow that leads back to it
    // A note of a locked container, or one that does not open, changes nothing
    suspend fun openNote(noteId: Long, withItsCaret: Boolean = false, byLink: Boolean = false) {
        inOrder {
            if (noteId != editorStateFlow.value.noteId) {
                opened(noteDao.getNoteById(noteId).first())?.let { note ->
                    val caret = if (withItsCaret) caretOfNotes[note.id] ?: TextRange(note.content.length) else TextRange.Zero
                    saveReplacedOrRestore(swapTo(note.place, note, caret, if (byLink) Arrival.ByLink else Arrival.Opened))
                    syncHistoryState()
                }
            }
        }
    }

    // The note as the editor may hold it: null while its container is locked, or when it does not open
    private suspend fun opened(note: NoteEntity?): NoteEntity? =
        note?.let { (sealed.opening(it) as? NoteOpening.Opened)?.note }

    // ---- PRÉCÉDENT, SUIVANT ----

    // Précédent: the note that was open before this one, with its cursor where it was left. What
    // was typed in the note left is saved, as when any note opens. A note deleted since is passed
    // over. false, with nothing changed, when there is no note to go back to
    suspend fun navigateBack(): Boolean = navigate(Arrival.Back)

    // Suivant: the note Précédent came back from
    suspend fun navigateForward(): Boolean = navigate(Arrival.Forward)

    private suspend fun navigate(arrival: Arrival): Boolean {
        return inOrder {
            var note: NoteEntity? = null
            while (note == null) {
                val target = (if (arrival == Arrival.Back) history.previous else history.next) ?: return@inOrder false
                // Deleted by Drive on another device, which the history was not told of. A note of a
                // container locked meanwhile, or one that no longer opens, is passed over the same way
                note = opened(noteDao.getNoteById(target).first())
                if (note == null) {
                    forgetEverywhere(target)
                    syncHistoryState()
                }
            }
            saveReplacedOrRestore(swapTo(note.place, note, caretOfNotes[note.id] ?: TextRange(note.content.length), arrival))
            syncHistoryState()
            true
        }
    }

    // Switches active Space inside inOrder: saves outgoing note/draft into outgoing Space first,
    // swaps active per-Space navigation history, and opens the incoming Space's last open note.
    suspend fun switchSpace(
        targetSpaceId: Long?,
        incomingNoteId: Long?,
        reopenIncoming: Boolean = true,
        onOutgoingSaved: suspend (outgoingSpaceId: Long?, outgoingNoteId: Long?) -> Unit = { _, _ -> },
    ) {
        inOrder {
            val outgoingSpaceId = activeSpaceId
            if (outgoingSpaceId == targetSpaceId) {
                if (incomingNoteId != null && editorStateFlow.value.noteId != incomingNoteId) {
                    opened(noteDao.getNoteById(incomingNoteId).first())?.let { note ->
                        saveReplacedOrRestore(swapTo(note.place, note, caretOfNotes[note.id] ?: TextRange(note.content.length)))
                        syncHistoryState()
                    }
                }
                return@inOrder
            }
            val currentOpen = editorStateFlow.value
            save(currentOpen)
            val savedOpen = editorStateFlow.value
            onOutgoingSaved(outgoingSpaceId, savedOpen.noteId)

            val incoming = if (reopenIncoming && incomingNoteId != null) {
                opened(noteDao.getNoteById(incomingNoteId).first())
            } else {
                null
            }
            activeSpaceId = targetSpaceId
            val caret = incoming?.let { caretOfNotes[it.id] ?: TextRange(it.content.length) } ?: TextRange.Zero
            saveReplacedOrRestore(swapTo(incoming?.place, incoming, caret))
            syncHistoryState()
        }
    }

    suspend fun spaceDeleted(
        deletedSpaceId: Long,
        fallbackSpaceId: Long?,
        fallbackNoteId: Long?,
        reopenFallback: Boolean = true,
        isItsNote: suspend (Long) -> Boolean,
    ) {
        inOrder {
            historyBySpace.remove(deletedSpaceId)
            historyBySpace.values.forEach { h ->
                h.noteIds.forEach { if (isItsNote(it)) h.forget(it) }
            }
            val openNoteId = editorStateFlow.value.noteId
            if (activeSpaceId == deletedSpaceId || (openNoteId != null && isItsNote(openNoteId))) {
                activeSpaceId = fallbackSpaceId
                val incoming = if (reopenFallback && fallbackNoteId != null) {
                    opened(noteDao.getNoteById(fallbackNoteId).first())
                } else {
                    null
                }
                val caret = incoming?.let { caretOfNotes[it.id] ?: TextRange(it.content.length) } ?: TextRange.Zero
                swapTo(incoming?.place, incoming, caret)
            }
        }
    }

    // The notes of the history that are no longer there, after a deletion that names none of them
    private suspend fun forgetTheNotesDeleted() {
        historyBySpace.values.forEach { h ->
            h.noteIds.forEach { noteId -> if (noteDao.getNoteById(noteId).first() == null) h.forget(noteId) }
        }
        syncHistoryState()
    }

    // The note this device had open last, at launch. Only over the empty draft the editor starts
    // on: a note or a folder the user opened, or text he typed, while the database answered stays
    suspend fun reopenAtLaunch(noteId: Long, spaceId: Long? = null) {
        inOrder {
            if (spaceId != null && activeSpaceId == null) activeSpaceId = spaceId
            val open = editorStateFlow.value
            if (open.bufferId == LAUNCH_BUFFER_ID && open.textFieldValue.text.isEmpty()) {
                // One of an encrypted container is locked at launch: the editor stays empty, nothing asks
                opened(noteDao.getNoteById(noteId).first())?.let { note -> saveReplacedOrRestore(swapTo(note.place, note)) }
            }
        }
    }

    fun initializeSpaceId(spaceId: Long) {
        if (activeSpaceId == spaceId) return
        if (activeSpaceId == null) {
            val initial = historyBySpace.remove(null)
            if (initial != null && !historyBySpace.containsKey(spaceId)) {
                historyBySpace[spaceId] = initial
            }
            activeSpaceId = spaceId
            syncHistoryState()
        }
    }

    suspend fun selectFolder(folderId: Long) = select(NotePlace.Folder(folderId))

    // A container opens as a folder does, on the first of its own notes
    suspend fun selectContainer(containerId: Long) = select(NotePlace.Container(containerId))

    // A locked container is never the open place
    private suspend fun select(place: NotePlace) {
        inOrder {
            if (place != editorStateFlow.value.place && !sealed.isLocked(place)) {
                saveReplacedOrRestore(swapTo(place, firstThatOpens(notesOf(place).inExplorerOrder(sortMode()))))
            }
        }
    }

    // The first of these notes, a list's head-only copies, opened whole: one that does not open is
    // passed over, as never shown in the editor
    private suspend fun firstThatOpens(notes: List<NoteEntity>): NoteEntity? {
        for (note in notes) {
            if (note.holdsItsText) return note
            opened(noteDao.getNoteById(note.id).first())?.let { return it }
        }
        return null
    }

    suspend fun createNewNote(folderId: Long): Long = createNewNote(NotePlace.Folder(folderId))

    // A draft becomes the new note, otherwise the new note starts empty and replaces the open one
    suspend fun createNewNote(place: NotePlace, title: String? = null): Long {
        return inOrder {
            val open = editorStateFlow.value
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            if (sealed.isLocked(place)) {
                // Nothing goes into a locked container: the note open stays
                open.noteId ?: -1L
            } else if (sealed.isKeychain(place)) {
                val entryTitle = cleanTitle ?: "Entry ${notesOf(place).size + 1}"
                val initial = com.melanoxy.noteelus.data.notes.keychain.KeychainCodec.encode(
                    com.melanoxy.noteelus.data.notes.keychain.KeychainEntry(
                        kind = com.melanoxy.noteelus.data.notes.keychain.KeychainEntryKind.LOGIN,
                        title = entryTitle,
                    )
                )
                val note = insertNote(place, content = initial, title = entryTitle)
                saveReplacedOrRestore(swapTo(place, note))
                note.id
            } else if (open.noteId == null) {
                adoptDraft(open, place, title = cleanTitle)
            } else {
                val note = insertNote(place, content = "", title = cleanTitle)
                saveReplacedOrRestore(swapTo(place, note))
                note.id
            }
        }
    }

    // ---- IMPORT ----

    suspend fun importNotes(folderId: Long, notes: List<Pair<String, String>>): Boolean =
        importNotes(NotePlace.Folder(folderId), notes)

    // Each pair, a title and its text, becomes a new note of the folder or the container, and the
    // last one opens. false for a place deleted since the import began, which gets nothing: its
    // notes would be hidden
    suspend fun importNotes(place: NotePlace, notes: List<Pair<String, String>>): Boolean {
        return inOrder {
            val isThere = when (place) {
                is NotePlace.Folder -> folderDao.getFolderById(place.folderId).first() != null
                is NotePlace.Container -> folderDao.isContainerLive(place.containerId)
            } && !sealed.isLocked(place)
            if (isThere) {
                val imported = notes.map { (title, text) -> insertNote(place, text, title) }
                imported.lastOrNull()?.let { saveReplacedOrRestore(swapTo(place, it)) }
            }
            isThere
        }
    }

    // ---- PASTE ----

    // Coller writes after the open note is saved, so that a copy of it has its last keys
    suspend fun <T> afterSavingTheOpenNote(write: suspend () -> T): T {
        return inOrder {
            save(editorStateFlow.value)
            write()
        }
    }

    // A note moved while open stays open, and Nouvelle note then goes to its new place
    fun noteMoved(noteId: Long, place: NotePlace) {
        editorStateMutableStateFlow.update {
            if (it.noteId == noteId) it.copy(folderId = place.folderId, containerId = place.containerId) else it
        }
    }

    // ---- DELETE ----

    // Unsaved text of a deleted note goes with it: it is never saved, so no save can bring it back
    suspend fun deleteNote(noteId: Long) {
        inOrder {
            val open = editorStateFlow.value
            if (noteId == open.noteId) {
                val notes = notesOf(open.place)
                val position = notes.indexOfFirst { it.id == noteId }
                val remainingNotes = notes.filter { it.id != noteId }
                noteDao.softDelete(noteId, now())
                swapTo(open.place, firstThatOpens(listOfNotNull(remainingNotes.getOrNull(position) ?: remainingNotes.lastOrNull())))
            } else {
                noteDao.softDelete(noteId, now())
                save(open)
            }
            forgetEverywhere(noteId)
        }
    }

    suspend fun deleteFolder(folderId: Long) {
        inOrder {
            folderDao.softDelete(folderId, now())
            val open = editorStateFlow.value
            when {
                open.folderId != folderId -> save(open)
                open.noteId != null -> swapTo(place = null, note = null)
                // A draft does not belong to the folder yet, it moves on to the next one
                else -> save(editorStateMutableStateFlow.updateAndGet { it.copy(folderId = null) })
            }
            forgetTheNotesDeleted()
        }
    }

    // As for a folder, when the open note is in the container or in one of its folders
    suspend fun deleteContainer(containerId: Long) {
        inOrder {
            val before = editorStateFlow.value
            val isOpenInIt = before.containerId == containerId ||
                before.folderId?.let { folderDao.getFolderById(it).first()?.containerId == containerId } == true
            folderDao.softDeleteContainer(containerId, now())
            val open = editorStateFlow.value
            when {
                !isOpenInIt -> save(open)
                open.noteId != null -> swapTo(place = null, note = null)
                else -> save(editorStateMutableStateFlow.updateAndGet { it.copy(folderId = null, containerId = null) })
            }
            forgetTheNotesDeleted()
        }
    }

    // ---- DRIVE ----

    // Google Drive writes the notes in block, under the lock: no save, opening or deletion runs
    // meanwhile, and the open note is saved first, so the database holds its text. Keys typed while
    // block runs still reach the editor: replaceOpenText and leaveOpenNote check for them
    suspend fun <T> holdForDrive(block: suspend () -> T): T {
        return inOrder {
            save(editorStateFlow.value)
            block()
        }
    }

    val openNoteId: Long? get() = editorStateFlow.value.noteId

    // Inside holdForDrive only. The open note's text becomes text, as one step that Annuler takes
    // back, and is saved. false, with nothing changed, when noteId is not open or its text is no
    // longer expected: what was typed since wins
    suspend fun replaceOpenText(noteId: Long, expected: String, text: String): Boolean {
        if (noteId in readOnlyNoteIds()) return false
        val replaced = replaceOpenTextOnly(noteId, expected, text, isSaved = false)
        replaced?.let { save(it) }
        return replaced != null
    }

    // Inside holdForDrive only. The same for a sealed note whose bytes Drive brought: the caller
    // writes those very bytes in the same hold, so the text is not saved here. Sealed again, with a
    // new nonce and a new edit date, it would read as an edit and go back to Drive, again and again
    // between two devices that both have it open (lot K5)
    suspend fun replaceOpenTextAsSaved(noteId: Long, expected: String, text: String): Boolean =
        replaceOpenTextOnly(noteId, expected, text, isSaved = true) != null

    /**
     * Atomically computes and applies a live remote merge against the open editor state, preserving
     * caret/selection, active IME composition (when non-overlapping), and recording a revision shift.
     */
    fun applyLiveRemoteMerge(
        noteId: Long,
        markSaved: Boolean = false,
        merge: (currentText: String) -> String,
    ): LiveRemoteMergeResult {
        while (true) {
            val current = editorStateMutableStateFlow.value
            if (current.noteId != noteId) return LiveRemoteMergeResult.NotOpen
            val currentText = current.textFieldValue.text
            val mergedText = merge(currentText)
            if (mergedText == currentText) {
                if (markSaved && current.savedText != mergedText) {
                    val synced = current.copy(savedText = mergedText)
                    if (!editorStateMutableStateFlow.compareAndSet(current, synced)) continue
                }
                return LiveRemoteMergeResult.Unchanged(mergedText)
            }
            val span = diffEditSpan(currentText, mergedText)
            val nextSelection = mapRangeAcrossDiff(currentText, mergedText, current.textFieldValue.selection)
            val nextComposition = mapCompositionAcrossDiff(currentText, mergedText, current.textFieldValue.composition)
            val isHuge = mergedText.length >= ASYNC_HIGHLIGHT_THRESHOLD
            val annotated = if (isHuge) patchHighlightedSpans(current.textFieldValue.annotatedString, mergedText) else highlight(mergedText)
            val next = current.copy(
                textFieldValue = TextFieldValue(annotated, nextSelection, nextComposition),
                savedText = if (markSaved) mergedText else current.savedText,
                remoteRevision = current.remoteRevision + 1L,
                textVersion = current.textVersion + 1L,
                highlightGeneration = current.highlightGeneration + 1L,
            )
            if (editorStateMutableStateFlow.compareAndSet(current, next)) {
                if (isHuge) {
                    scheduleAsyncHighlight(HighlightRequest(next.bufferId, next.textVersion, next.highlightGeneration, mergedText))
                } else {
                    cancelHighlightJob()
                }
                recordRecentRemoteBeforeText(current.bufferId, currentText)
                if (span != null) {
                    remoteShiftLog.update { log ->
                        val nextRev = log.revision + 1L
                        val entry = RemoteTextShift(
                            revision = nextRev,
                            bufferId = current.bufferId,
                            start = span.start,
                            oldEnd = span.oldEnd,
                            newEnd = span.newEnd,
                        )
                        val baseShifts = if (log.bufferId == current.bufferId) log.shifts else emptyList()
                        val updatedShifts = (baseShifts + entry).let { list ->
                            if (list.size > 128) list.takeLast(128) else list
                        }
                        RemoteShiftLog(revision = nextRev, bufferId = current.bufferId, shifts = updatedShifts)
                    }
                }
                localCursorMutableStateFlow.update { cursor ->
                    if (cursor != null && cursor.bufferId == current.bufferId && cursor.fromPane) {
                        val mappedStart = mapOffsetAcrossDiff(currentText, mergedText, cursor.selectionStart)
                        val mappedEnd = mapOffsetAcrossDiff(currentText, mergedText, cursor.selectionEnd)
                        cursor.copy(selectionStart = mappedStart, selectionEnd = mappedEnd)
                    } else {
                        LocalCursorLocation(
                            noteId = noteId,
                            bufferId = current.bufferId,
                            selectionStart = nextSelection.start,
                            selectionEnd = nextSelection.end,
                            fromPane = false,
                        )
                    }
                }
                return LiveRemoteMergeResult.Applied(
                    previousText = currentText,
                    mergedText = mergedText,
                    bufferId = current.bufferId,
                )
            }
        }
    }

    private fun replaceOpenTextOnly(noteId: Long, expected: String, text: String, isSaved: Boolean): NoteEditorState? {
        val now = timeSource.markNow()
        var replaced: NoteEditorState? = null
        editorStateMutableStateFlow.update { current ->
            replaced = null
            if (current.noteId == noteId && current.textFieldValue.text == expected) {
                val selection = current.textFieldValue.selection
                val changed = TextFieldValue(
                    text,
                    TextRange(selection.start.coerceAtMost(text.length), selection.end.coerceAtMost(text.length)),
                )
                current.copy(
                    textFieldValue = changed.copy(annotatedString = highlight(text)),
                    undoHistory = current.undoHistory.after(current.textFieldValue, changed, EditKind.Step, now),
                    savedText = if (isSaved) text else current.savedText,
                    textVersion = if (text != expected) current.textVersion + 1L else current.textVersion,
                    highlightGeneration = current.highlightGeneration + 1L,
                ).also { replaced = it }
            } else {
                current
            }
        }
        if (replaced != null) cancelHighlightJob()
        return replaced
    }

    // Inside holdForDrive only. The editor leaves the open note for the next one of its folder, as
    // after Supprimer, when Drive moved it to the Corbeille. false, with nothing changed, when
    // noteId is not open or its text is no longer expected
    suspend fun leaveOpenNote(noteId: Long, expected: String): Boolean {
        val open = editorStateFlow.value
        if (open.noteId != noteId) return false
        val notes = notesOf(open.place)
        val position = notes.indexOfFirst { it.id == noteId }
        val remainingNotes = notes.filter { it.id != noteId }
        val next = firstThatOpens(listOfNotNull(remainingNotes.getOrNull(position) ?: remainingNotes.lastOrNull()))
        val hasLeft = swapToIf(open.place, next) { it.noteId == noteId && it.textFieldValue.text == expected } != null
        if (hasLeft) forgetEverywhere(noteId)
        return hasLeft
    }

    // ---- ENCRYPTED CONTAINERS ----

    // The lock of one encrypted container (docs/design/encrypted-containers.md, §4, steps 2 and 3),
    // in the session's order, its key still there: the open note or the draft of a place of it is
    // saved, sealed, and the editor leaves it for nothing, every key typed until the swap with it.
    // Its notes leave the history, as deleted ones do. Then wipe runs, still in this order, so that
    // no save can come between the last seal and the key's going: it must not call the session.
    // The note left, to open again at the next unlock, null when none was open there.
    // A save that fails (a full disk) throws before anything is left: the note stays open with its
    // text, wipe does not run, and the lock is not made
    suspend fun leaveContainer(isInIt: suspend (NotePlace) -> Boolean, isItsNote: suspend (Long) -> Boolean, wipe: suspend () -> Unit): LeftNote? =
        leaving({ _, place -> place?.let { isInIt(it) } == true }, isItsNote, wipe).first

    // Google Drive takes a crossing of the border made on another device (a note or a folder moved
    // into, out of or between encrypted containers): the open note that crosses, or a draft of a
    // folder that crosses, is saved and left the same way, its notes leave the history (it may hold
    // their text in clear), then write runs, still in the session's order
    suspend fun <T> leaveForDrive(isLeaving: suspend (noteId: Long?, place: NotePlace?) -> Boolean, isItsNote: suspend (Long) -> Boolean, write: suspend () -> T): T =
        leaving(isLeaving, isItsNote, write).second

    private suspend fun <T> leaving(isLeaving: suspend (Long?, NotePlace?) -> Boolean, isItsNote: suspend (Long) -> Boolean, then: suspend () -> T): Pair<LeftNote?, T> {
        return inOrder {
            // Saved in place first: a draft of the container becomes a note of it, sealed there
            save(editorStateFlow.value)
            val open = editorStateFlow.value
            val left = if (isLeaving(open.noteId, open.place)) {
                // The state replaced, saved again under its own id for the keys typed since. Its
                // undo history goes with it: it holds the text in clear, and the note opened
                // again starts with none, as any note opened
                val replaced = swapTo(place = null, note = null)
                noteIdAdopted = null
                try {
                    save(replaced)
                } catch (failure: Throwable) {
                    // Back in the editor, nothing typed since the swap being there to lose
                    editorStateMutableStateFlow.update { current ->
                        if (current.noteId == null && current.textFieldValue.text.isEmpty()) {
                            replaced.copy(
                                bufferId = current.bufferId + 1,
                                textVersion = current.textVersion + 1L,
                                highlightGeneration = current.highlightGeneration + 1L,
                            )
                        } else {
                            current
                        }
                    }
                    cancelHighlightJob()
                    throw failure
                }
                // A draft saved there just became a note of it
                val noteId = replaced.noteId ?: noteIdAdopted
                noteId?.let { LeftNote(it, editorStateFlow.value.bufferId) }
            } else {
                null
            }
            historyBySpace.values.forEach { h ->
                h.noteIds.forEach { if (isItsNote(it)) h.forget(it) }
            }
            left to then()
        }
    }

    // The note the lock left, opened again only while the editor is as the lock left it: an empty
    // draft, nothing opened or typed since
    suspend fun reopenAfterUnlock(left: LeftNote) {
        inOrder {
            val open = editorStateFlow.value
            if (open.bufferId == left.bufferId && open.noteId == null && open.textFieldValue.text.isEmpty()) {
                opened(noteDao.getNoteById(left.noteId).first())?.let { note ->
                    saveReplacedOrRestore(swapTo(note.place, note, caretOfNotes[note.id] ?: TextRange.Zero))
                }
            }
        }
    }

    // The encryption of a container and its removal write every row of it at once: the open note
    // saved first, and no save, opening or deletion while they run. The open note's text, the same
    // before and after, stays in the editor; its next save goes the new way
    suspend fun <T> holdForSealing(block: suspend () -> T): T {
        return inOrder {
            save(editorStateFlow.value)
            block()
        }
    }

    // ---- SAVE ----

    // Returns once the text is written
    suspend fun flush() {
        inOrder { save(editorStateFlow.value) }
    }

    // Runs in the session's scope so that clearing a ViewModel cannot stop it halfway, with the
    // text of a swapped out note in nothing but a local value. Started undispatched: the lock is
    // queued for before the caller moves on, so calls run in the order they were made
    private suspend fun <T> inOrder(block: suspend () -> T): T {
        return scope.async(start = CoroutineStart.UNDISPATCHED) {
            databaseMutex.withLock {
                try {
                    block()
                } finally {
                    syncHistoryState()
                }
            }
        }.await()
    }

    // Keys typed during the load are in the state until here, so the swap hands them over. It
    // returns the state it replaced, which is saved under its own id
    private fun swapTo(place: NotePlace?, note: NoteEntity?, caret: TextRange = TextRange.Zero, arrival: Arrival = Arrival.Opened): NoteEditorState {
        return swapToIf(place, note, caret, arrival) { true }!!
    }

    // How the editor comes to a note, for the history of Précédent and Suivant
    private enum class Arrival { Opened, ByLink, Back, Forward }

    // The same, only while the state replaced passes the check, which is made again if keys come
    // in between. null, with nothing changed, once it fails
    private fun swapToIf(
        place: NotePlace?,
        note: NoteEntity?,
        caret: TextRange = TextRange.Zero,
        arrival: Arrival = Arrival.Opened,
        check: (NoteEditorState) -> Boolean,
    ): NoteEditorState? {
        // A sealed row as stored, or a copy with its head alone, holds no text to show: saved over,
        // it would replace the note's real text
        check(note?.holdsItsText != false) { "a note of an encrypted container that was not opened" }
        val text = note?.content ?: ""
        val textFieldValue = TextFieldValue(highlight(text), caret)
        while (true) {
            val current = editorStateMutableStateFlow.value
            if (!check(current)) return null
            val next = NoteEditorState(
                folderId = place?.folderId,
                containerId = place?.containerId,
                noteId = note?.id,
                textFieldValue = textFieldValue,
                savedText = text,
                bufferId = current.bufferId + 1,
                undoHistory = UndoHistory(), // one history per note: nothing to undo in the note opened
                byHistory = arrival == Arrival.Back || arrival == Arrival.Forward,
                textVersion = current.textVersion + 1L,
                highlightGeneration = current.highlightGeneration + 1L,
            )
            if (editorStateMutableStateFlow.compareAndSet(current, next)) {
                cancelHighlightJob()
                lastPaneEdit = null
                remoteShiftLog.update { log -> RemoteShiftLog(revision = log.revision + 1L, bufferId = next.bufferId, shifts = emptyList()) }
                recentRemoteBeforeTexts.value = next.bufferId to emptyList()
                localCursorMutableStateFlow.value = note?.let {
                    LocalCursorLocation(
                        noteId = it.id,
                        bufferId = next.bufferId,
                        selectionStart = caret.start,
                        selectionEnd = caret.end,
                        fromPane = false,
                    )
                }
                current.noteId?.let { caretOfNotes[it] = current.textFieldValue.selection }
                // Every way the open note changes comes here: the history never names another note
                when (arrival) {
                    Arrival.Back -> history.wentBack()
                    Arrival.Forward -> history.wentForward()
                    else -> history.opened(note?.id, byLink = arrival == Arrival.ByLink)
                }
                return current
            }
        }
    }

    private suspend fun save(state: NoteEditorState) {
        val rawText = state.textFieldValue.text
        val text = if (hasPendingImports(rawText)) {
            val snap = pendingCleanSnapshot
            if (snap != null && snap.bufferId == state.bufferId && snap.afterText == rawText) snap.beforeText
            else stripPendingImportEmbeds(rawText)
        } else {
            rawText
        }
        if (text == state.savedText) return

        if (state.noteId != null) {
            // A sealed note's text and head go through the vault, never into the clear columns
            if (sealed.writeText(state.noteId, text, now()) == Writing.Plain) noteDao.updateContentNote(state.noteId, text, now())
            editorStateMutableStateFlow.update { current ->
                if (current.bufferId == state.bufferId) current.copy(savedText = text) else current
            }
        } else if (text.isNotBlank()) {
            // A draft never lands in a locked, Keychain, or deleted place: it goes to the first live plain folder instead
            val candidate = state.place?.takeUnless { sealed.isLocked(it) || sealed.isKeychain(it) }
            val place = candidate?.takeIf { isPlaceLive(it) } ?: NotePlace.Folder(firstFolderId())
            adoptDraft(state, place, text)
        }
    }

    private suspend fun isPlaceLive(place: NotePlace): Boolean = when (place) {
        is NotePlace.Folder -> folderDao.isFolderLive(place.folderId)
        is NotePlace.Container -> folderDao.isContainerLive(place.containerId)
    }

    private suspend fun saveReplacedOrRestore(replaced: NoteEditorState) {
        try {
            save(replaced)
        } catch (failure: Throwable) {
            if (replaced.textFieldValue.text != replaced.savedText) {
                editorStateMutableStateFlow.update { current ->
                    replaced.copy(bufferId = current.bufferId + 1, textVersion = current.textVersion + 1L)
                }
            }
            throw failure
        }
    }

    // The note the last draft adopted became, for the lock that saves a draft of its container
    private var noteIdAdopted: Long? = null

    // The buffer takes the new id unless it has moved on to another note in the meantime. Keys
    // typed during the insert stay in it, and the next save writes them
    private suspend fun adoptDraft(draft: NoteEditorState, place: NotePlace, cleanText: String = draft.textFieldValue.text, title: String? = null): Long {
        val text = cleanText
        val note = insertNote(place, text, title = title)
        noteIdAdopted = note.id
        editorStateMutableStateFlow.update { current ->
            if (current.bufferId == draft.bufferId) {
                current.copy(folderId = place.folderId, containerId = place.containerId, noteId = note.id, savedText = text)
            } else {
                current
            }
        }
        // The draft is a note now, one Précédent can come back to
        if (editorStateFlow.value.noteId == note.id) {
            history.opened(note.id)
            syncHistoryState()
        }
        return note.id
    }

    // Never a folder of an encrypted container, open or locked: a draft there would be sealed
    // behind a password the owner may not have typed for it. Such a folder has a sealed head
    private suspend fun firstFolderId(): Long {
        val activeSpaceFolderId = defaultFolderInActiveSpace(activeSpaceId)
        if (activeSpaceFolderId != null) return activeSpaceFolderId
        val folders = folderDao.getAllFoldersFlow().first()
        val matchingSpace = folders.firstOrNull {
            it.sealedHead == null && !sealed.isLocked(NotePlace.Folder(it.id)) &&
                (activeSpaceId == null || (it.containerId == null && it.spaceId == activeSpaceId))
        }
        return matchingSpace?.id
            ?: (if (activeSpaceId == null) folders.firstOrNull { it.sealedHead == null && !sealed.isLocked(NotePlace.Folder(it.id)) }?.id else null)
            ?: folderDao.insertLast(FolderEntity(name = DRAFT_FOLDER_NAME, spaceId = activeSpaceId))
    }

    private suspend fun insertNote(place: NotePlace, content: String, title: String? = null): NoteEntity {
        val note = NoteEntity(
            folderId = place.folderId,
            containerId = place.containerId,
            // "Note", never "Notee": Notee is the name of the language the notes are written in
            title = title ?: "Note ${notesOf(place).size + 1}",
            content = content,
            mediaStorage = defaultMediaStorage().wireValue,
        )
        // Sealed by the vault in an encrypted container; the editor keeps this clear copy
        val id = when (val insertion = sealed.insert(note)) {
            Insertion.Plain -> noteDao.insertLast(note)
            is Insertion.Sealed -> insertion.id
            Insertion.Locked -> throw ContainerLockedException()
        }
        return note.copy(id = id)
    }

    // Head-only copies for a sealed note: enough to count and to order, never a text to open
    private suspend fun notesOf(place: NotePlace?): List<NoteEntity> = when (place) {
        null -> emptyList()
        is NotePlace.Folder -> sealed.headsOf(noteDao.getNotesAssociatedWithAFolderFlow(place.folderId).first())
        is NotePlace.Container -> sealed.headsOf(noteDao.getNotesDirectlyInContainerFlow(place.containerId).first())
    }

    private fun now(): Long = Clock.System.now().toEpochMilliseconds()
}

private fun editorDiffOf(old: String, new: String, caret: Int): Triple<Int, Int, String> {
    val after = new.length - caret
    if (caret in 0..new.length && after <= old.length && old.endsWith(new.substring(caret))) {
        val to = old.length - after
        var from = 0
        while (from < to && from < caret && old[from] == new[from]) from++
        return Triple(from, to, new.substring(from, caret))
    }
    var from = 0
    while (from < old.length && from < new.length && old[from] == new[from]) from++
    var end = 0
    while (end < old.length - from && end < new.length - from && old[old.length - 1 - end] == new[new.length - 1 - end]) end++
    return Triple(from, old.length - end, new.substring(from, new.length - end))
}
