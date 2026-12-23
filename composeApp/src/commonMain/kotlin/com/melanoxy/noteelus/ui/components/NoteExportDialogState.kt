package com.melanoxy.noteelus.ui.components

import androidx.compose.runtime.getValue
import com.melanoxy.noteelus.ui.screens.composition.NoteExportOptions
import com.melanoxy.noteelus.ui.screens.composition.NoteRaster
import com.melanoxy.noteelus.ui.screens.composition.PdfPageSpec
import com.melanoxy.noteelus.ui.screens.composition.ResolvedPdfPage
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorState

data class EmailNoteAttachmentItem(
    val storedName: String,
    val displayName: String,
    val sizeBytes: Long? = null,
    val isOnlineOnly: Boolean = false,
    val isSelectable: Boolean = true,
    val isSelected: Boolean = true,
)

data class EmailNoteDialogState(
    val open: NoteEditorState,
    val noteId: Long?,
    val noteTitle: String,
    val subject: String,
    val includeBody: Boolean = true,
    val includePdf: Boolean = true,
    val attachments: List<EmailNoteAttachmentItem> = emptyList(),
    val isEncryptedNote: Boolean = false,
    val isPreparing: Boolean = false,
)

data class NoteExportDialogState(
    val open: NoteEditorState,
    val noteTitle: String,
    val fileBaseName: String,
    val options: NoteExportOptions,
    val isRendering: Boolean = true,
    val isExporting: Boolean = false,
    val previewFailed: Boolean = false,
    val raster: NoteRaster? = null,
    val pdfSpec: PdfPageSpec? = null,
    val totalPdfPages: Int = 0,
    val resolvedPdfPages: List<ResolvedPdfPage> = emptyList(),
    val pageRangeInvalid: Boolean = false,
    val estimatedJpgBytes: Long? = null,
    val cachedJpgBytes: ByteArray? = null,
)
