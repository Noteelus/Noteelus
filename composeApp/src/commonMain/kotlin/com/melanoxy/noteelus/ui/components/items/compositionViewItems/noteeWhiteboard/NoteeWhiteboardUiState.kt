package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeWhiteboard

import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_DEFAULT_HEIGHT_DP
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.ui.components.items.whiteboard.WhiteboardPickableNote

data class StoredBoardImage(
    val storedName: String,
    val width: Int,
    val height: Int,
)

data class NoteeWhiteboardSettingsUiState(
    val title: String,
    val heightDp: Int,
    val widthFraction: Float?,
    val align: NoteePictureAlign?,
    val isLinkedBoard: Boolean,
    val canPromoteToStandalone: Boolean,
    val onTitle: (String) -> Unit,
    val onHeight: (Int) -> Unit,
    val onWidth: (Int?) -> Unit,
    val onAlign: (NoteePictureAlign?) -> Unit,
    val onPromoteToStandalone: (() -> Unit)? = null,
)

data class NoteeWhiteboardActions(
    val onSaveDocument: (WhiteboardDocument) -> Unit,
    val onStoreImage: suspend (fileName: String, bytes: ByteArray) -> StoredBoardImage?,
    val onOpenNoteCard: ((noteUuid: String) -> Unit)? = null,
    val onOpenSourceBoard: (() -> Unit)? = null,
    val onUpdateLinkedNoteTitle: ((String) -> Unit)? = null,
)

data class NoteeWhiteboardUiState(
    val itemKey: String,
    val isStandalone: Boolean,
    val title: String,
    val storedFileName: String?,
    val linkedNoteUuid: String?,
    val heightDp: Int = WHITEBOARD_DEFAULT_HEIGHT_DP,
    val widthFraction: Float? = null,
    val align: NoteePictureAlign? = null,
    val document: WhiteboardDocument,
    val imagesByStoredName: Map<String, ImageBitmap> = emptyMap(),
    val noteCardsByUuid: Map<String, WhiteboardNoteCardDisplay> = emptyMap(),
    val pickableNotes: List<WhiteboardPickableNote> = emptyList(),
    val transfer: AttachmentTransfer? = null,
    val sourceMissing: Boolean = false,
    val sourceLocked: Boolean = false,
    val accentColor: AccentColor = AccentColor.Coral,
    val settings: NoteeWhiteboardSettingsUiState? = null,
    val actions: NoteeWhiteboardActions? = null,
    val focusedElementId: String? = null,
)
