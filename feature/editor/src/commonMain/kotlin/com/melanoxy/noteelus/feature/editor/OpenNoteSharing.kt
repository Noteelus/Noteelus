package com.melanoxy.noteelus.feature.editor

import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.shared_with_me_copied_to_space

// What the editor and the pane each need to know of the open note when it is shared

@OptIn(ExperimentalCoroutinesApi::class)
internal fun openNoteRemoteCursors(
    scope: CoroutineScope,
    noteEditorSession: NoteEditorSession,
    noteRepository: NoteRepository,
    lanSpaceService: LanSpaceService?,
): StateFlow<List<LanRemoteCursor>> = combine(
    noteEditorSession.editorStateFlow
        .map { it.noteId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else noteRepository.getNoteById(id).map { it?.uuid }.distinctUntilChanged()
        },
    lanSpaceService?.remoteCursorsFlow ?: flowOf(emptyList()),
) { openUuid, cursors ->
    if (openUuid == null || cursors.isEmpty()) emptyList()
    else cursors.filter { it.noteUuid == openUuid }
}.stateIn(scope, SharingStarted.WhileSubscribed(), emptyList())

internal fun openNoteReadOnly(
    scope: CoroutineScope,
    noteEditorSession: NoteEditorSession,
    sharedDriveService: SharedDriveService?,
): StateFlow<Boolean> = combine(
    noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged(),
    sharedDriveService?.readOnlyNoteIdsFlow ?: flowOf(emptySet()),
) { noteId, ids ->
    noteId != null && noteId in ids
}.stateIn(scope, SharingStarted.Eagerly, false)

internal fun copyOpenReadOnlyNote(
    scope: CoroutineScope,
    noteEditorSession: NoteEditorSession,
    sharedDriveService: SharedDriveService?,
    noteeManager: NoteeManager,
) {
    val noteId = noteEditorSession.editorStateFlow.value.noteId ?: return
    val service = sharedDriveService ?: return
    scope.launch {
        if (service.duplicateSharedNoteLocally(noteId) == PasteOutcome.Pasted) {
            noteeManager.triggerNoteeSuccessSnackBar(NativeText.ResourceText(Res.string.shared_with_me_copied_to_space))
        }
    }
}

internal fun syncSharedLinks(scope: CoroutineScope, sharedDriveService: SharedDriveService?) {
    val service = sharedDriveService ?: return
    scope.launch { service.syncAllSharedLinks() }
}
