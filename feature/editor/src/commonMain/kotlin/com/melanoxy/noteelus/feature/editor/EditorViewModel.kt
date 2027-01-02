package com.melanoxy.noteelus.feature.editor

import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.GalleryLinkShare
import com.melanoxy.noteelus.feature.shell.space.pickDiskFiles
import com.melanoxy.noteelus.feature.shell.space.LanWebShareContent
import com.melanoxy.noteelus.data.lan.lanSharedFileOf
import com.melanoxy.noteelus.data.lan.StoredFileSources
import com.melanoxy.noteelus.data.lan.LanWebShare
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitch
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.dialog_box_edit_before_import
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.data.lan.LanDirectOutgoingFile
import com.melanoxy.noteelus.data.lan.LanDirectTransferService
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.feature.shell.space.pickDiskFilesForLanSend
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.inExplorerOrder
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.feature.shell.noteLinkPicker.noteLinkChoicesOf
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorSession
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.openNoteSiblingMetasFlow
import com.melanoxy.noteelus.data.notes.repository.noteRepository.UndoHistory
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.data.notes.services.markFilesGone
import com.melanoxy.noteelus.core.notee.NoteeEditorHint
import com.melanoxy.noteelus.core.notee.NoteeEditorHintKind
import com.melanoxy.noteelus.core.notee.format.StoredAttachment
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.core.notee.format.clearFormatting
import com.melanoxy.noteelus.core.notee.format.hasPendingImports
import com.melanoxy.noteelus.core.notee.format.insertAttachments
import com.melanoxy.noteelus.core.notee.format.insertAttachmentsAsBlock
import com.melanoxy.noteelus.core.notee.format.embed
import com.melanoxy.noteelus.core.notee.format.isAPicture
import com.melanoxy.noteelus.core.notee.format.pendingImportDest
import com.melanoxy.noteelus.core.filekit.drop.ClipboardAttachments
import com.melanoxy.noteelus.core.filekit.drop.ClipboardPaste
import com.melanoxy.noteelus.core.filekit.core.PlatformInputStream
import com.melanoxy.noteelus.core.filekit.core.extension
import com.melanoxy.noteelus.core.platform.EmailAttachment
import com.melanoxy.noteelus.core.platform.EmailComposeResult
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.EmailDraft
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.data.notes.services.GalleryFile
import com.melanoxy.noteelus.core.filekit.core.FileKit
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.core.pickFile
import com.melanoxy.noteelus.core.platform.mimeTypeForFileName
import com.melanoxy.noteelus.core.platform.sanitizeEmailFileName
import com.melanoxy.noteelus.core.resources.export_not_encrypted
import com.melanoxy.noteelus.core.resources.snackbar_email_attachment_missing
import com.melanoxy.noteelus.core.resources.snackbar_email_failed
import com.melanoxy.noteelus.core.resources.snackbar_email_no_client
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.core.common.uuidPartOf
import com.melanoxy.noteelus.core.resources.snackbar_gallery_cleanup_nothing
import com.melanoxy.noteelus.core.resources.snackbar_gallery_duplicates_cleaned
import com.melanoxy.noteelus.core.resources.snackbar_gallery_files_imported
import com.melanoxy.noteelus.core.resources.snackbar_gallery_remnants_deleted
import com.melanoxy.noteelus.core.resources.snackbar_gallery_standalone_deleted
import com.melanoxy.noteelus.core.resources.snackbar_media_export_failed
import com.melanoxy.noteelus.data.notes.services.GallerySide
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedPdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.feature.editor.composition.AttachmentActions
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.core.notee.format.embed
import com.melanoxy.noteelus.core.notee.format.isAPicture
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.GalleryFilter
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.GalleryLibrary
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.GalleryMediaActions
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.NoteFilesGalleryDialog
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.NoteFilesLibraryDialog
import com.melanoxy.noteelus.feature.editor.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.core.notee.format.insertField
import com.melanoxy.noteelus.core.notee.format.insertGraph
import com.melanoxy.noteelus.core.notee.format.insertLinkedWhiteboard
import com.melanoxy.noteelus.core.notee.format.insertMap
import com.melanoxy.noteelus.core.notee.format.insertWhiteboard
import com.melanoxy.noteelus.core.notee.noteeBoardElementIdAtOffset
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.feature.whiteboard.whiteboardPickableNotesOf
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.LocalAiSparklesIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalAutoOrganizeIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalCleanOcrIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalExtractTasksIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalMeetingNotesIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteClearIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteConciseIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalRewriteFormalIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalSpellCheckIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalSummarizeIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateNoteIcon
import com.melanoxy.noteelus.core.designsystem.icons.LocalTranslateSelectionIcon
import com.melanoxy.noteelus.core.designsystem.icons.WhiteboardIcons
import com.melanoxy.noteelus.data.agenda.AgendaRepository
import com.melanoxy.noteelus.data.localai.WritingAssistAction
import com.melanoxy.noteelus.feature.editor.items.localai.EditorAutoOrganizeDialog
import com.melanoxy.noteelus.feature.editor.items.localai.EditorExtractTasksDialog
import com.melanoxy.noteelus.feature.editor.items.localai.EditorTranslateNoteDialog
import com.melanoxy.noteelus.feature.editor.items.localai.EditorTranslateSelectionDialog
import com.melanoxy.noteelus.feature.editor.items.localai.EditorWritingAssistDialog
import com.melanoxy.noteelus.feature.editor.items.localai.applyBilingualInsertion
import com.melanoxy.noteelus.feature.editor.items.localai.applyInsertBelow
import com.melanoxy.noteelus.feature.editor.items.localai.applySnippetReplacement
import com.melanoxy.noteelus.feature.editor.items.localai.currentRangeOrParagraph
import com.melanoxy.noteelus.feature.editor.items.localai.resolveActiveSelectionRange
import com.melanoxy.noteelus.feature.shell.localai.LocalTranslatorDialog
import com.melanoxy.noteelus.core.resources.local_ai_assistant_menu
import com.melanoxy.noteelus.core.resources.local_ai_auto_organize
import com.melanoxy.noteelus.core.resources.local_ai_clean_ocr
import com.melanoxy.noteelus.core.resources.local_ai_extract_tasks
import com.melanoxy.noteelus.core.resources.local_ai_extract_tasks_added
import com.melanoxy.noteelus.core.resources.local_ai_fix_spelling
import com.melanoxy.noteelus.core.resources.local_ai_no_text_selected
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_clear
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_concise
import com.melanoxy.noteelus.core.resources.local_ai_rewrite_formal
import com.melanoxy.noteelus.core.resources.local_ai_saved_as_note
import com.melanoxy.noteelus.core.resources.local_ai_structure_meeting
import com.melanoxy.noteelus.core.resources.local_ai_summarize_note
import com.melanoxy.noteelus.core.resources.local_ai_translate_note
import com.melanoxy.noteelus.core.resources.local_ai_translate_selection
import com.melanoxy.noteelus.core.resources.local_ai_translator_title
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.resources.whiteboard_insert_inline
import com.melanoxy.noteelus.core.resources.whiteboard_insert_link_existing
import com.melanoxy.noteelus.core.resources.whiteboard_insert_toolbar_tooltip
import com.melanoxy.noteelus.core.resources.whiteboard_label
import com.melanoxy.noteelus.core.notee.format.linkEdit
import com.melanoxy.noteelus.core.notee.format.withLinkField
import com.melanoxy.noteelus.core.notee.format.insertTableOrRow
import com.melanoxy.noteelus.core.notee.format.setHeading
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleCheckbox
import com.melanoxy.noteelus.core.notee.format.toggleCode
import com.melanoxy.noteelus.core.notee.format.toggleDetailsSection
import com.melanoxy.noteelus.core.notee.format.toggleHighlight
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleQuote
import com.melanoxy.noteelus.core.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.core.notee.format.toggleTextColor
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import com.melanoxy.noteelus.core.notee.isNoteeOfANewerVersion
import com.melanoxy.noteelus.core.notee.noteeEditorHints
import com.melanoxy.noteelus.core.notee.code.utils.highlightSearchText
import com.melanoxy.noteelus.core.filekit.core.PlatformFiles
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.filekit.core.extension
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.feature.shell.noteeTab.AdditionalTabAction
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.core.notee.code.utils.ActiveNoteSearch
import com.melanoxy.noteelus.core.notee.code.utils.NoteeSearchBarUiState
import com.melanoxy.noteelus.core.notee.code.utils.SearchBarEditorUiState
import com.melanoxy.noteelus.core.notee.code.utils.SearchOption
import com.melanoxy.noteelus.core.notee.code.utils.SearchOptionType
import com.melanoxy.noteelus.core.designsystem.toolbar.DropDownItem
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarItem
import com.melanoxy.noteelus.feature.editor.items.toolbar.ToolbarItemAction
import com.melanoxy.noteelus.feature.pane.PanePlace
import com.melanoxy.noteelus.feature.pane.toPanePlace
import com.melanoxy.noteelus.feature.pane.writePaneInsert
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.NoteLink
import com.melanoxy.noteelus.feature.shell.noteLinkPicker.NoteLinkChoice
import com.melanoxy.noteelus.feature.shell.noteLinkPicker.NoteLinkPicker
import com.melanoxy.noteelus.feature.shell.noteLinkPicker.NoteLinkPickerState
import com.melanoxy.noteelus.core.notee.format.insertNoteLink
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.NoteeDefinedName
import com.melanoxy.noteelus.core.notee.NoteeLinked
import com.melanoxy.noteelus.core.notee.noteeLinkedUuidsOf
import com.melanoxy.noteelus.core.notee.noteeLinkedValuesOf
import com.melanoxy.noteelus.feature.editor.composition.ApiAnswerCache
import com.melanoxy.noteelus.feature.editor.composition.NoteeApiAnswer
import com.melanoxy.noteelus.feature.editor.composition.apiKeyOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import com.melanoxy.noteelus.core.resources.toolbar_note_link
import com.melanoxy.noteelus.core.resources.note_link_picker_title
import com.melanoxy.noteelus.core.resources.note_link_picker_confirm
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.HardDrive
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ArrowBack
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ArrowForward
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Bold
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ChartDots
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorFilter
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.ColorSwatch
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Eraser
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.InnerShadowBottomLeft
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Italic
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Link
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Paperclip
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Polaroid
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Prompt
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.CollapsedSection
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Strikethrough
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.TableRow
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.Variable
import com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack.World
import com.melanoxy.noteelus.core.designsystem.theme.ElectricBlueColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.PhoenixRedColor
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.toIntRange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_field_empty
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_add_new_files
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_add_old_files
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_hint_legend
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_drop
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_supported
import com.melanoxy.noteelus.core.resources.dialog_box_text_file_supported_or_dropped
import com.melanoxy.noteelus.core.resources.dialog_box_title_add_files
import com.melanoxy.noteelus.core.resources.editor_hint_table_caption_after_blank_line
import com.melanoxy.noteelus.core.resources.editor_hint_api_dollar
import com.melanoxy.noteelus.core.resources.editor_hint_table_cell_counts
import com.melanoxy.noteelus.core.resources.editor_hint_table_number_for_a_column
import com.melanoxy.noteelus.core.resources.editor_hint_table_row_after_blank_line
import com.melanoxy.noteelus.core.resources.searchbar_option_contains
import com.melanoxy.noteelus.core.resources.searchbar_option_cycle_search
import com.melanoxy.noteelus.core.resources.searchbar_option_full_word
import com.melanoxy.noteelus.core.resources.searchbar_option_ignore_case
import com.melanoxy.noteelus.core.resources.searchbar_option_start_with
import com.melanoxy.noteelus.core.resources.searchbar_replace_hint
import com.melanoxy.noteelus.core.resources.searchbar_search_hint
import com.melanoxy.noteelus.core.resources.snackbar_drop_failed
import com.melanoxy.noteelus.core.resources.snackbar_editor_replace_failed
import com.melanoxy.noteelus.core.resources.snackbar_join_file_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_editor_unsupported
import com.melanoxy.noteelus.core.resources.snackbar_no_folder_selected
import com.melanoxy.noteelus.core.resources.snackbar_toolbar_newer_version
import com.melanoxy.noteelus.core.resources.toolbar_blockquote
import com.melanoxy.noteelus.core.resources.toolbar_bold
import com.melanoxy.noteelus.core.resources.toolbar_checkbox
import com.melanoxy.noteelus.core.resources.toolbar_code
import com.melanoxy.noteelus.core.resources.toolbar_collapsed_section
import com.melanoxy.noteelus.core.resources.toolbar_field
import com.melanoxy.noteelus.core.resources.toolbar_color_blue
import com.melanoxy.noteelus.core.resources.toolbar_color_green
import com.melanoxy.noteelus.core.resources.toolbar_color_red
import com.melanoxy.noteelus.core.resources.toolbar_graph
import com.melanoxy.noteelus.core.resources.toolbar_map
import com.melanoxy.noteelus.core.resources.toolbar_heading_1
import com.melanoxy.noteelus.core.resources.toolbar_heading_2
import com.melanoxy.noteelus.core.resources.toolbar_heading_3
import com.melanoxy.noteelus.core.resources.toolbar_heading_normal
import com.melanoxy.noteelus.core.resources.toolbar_highlight
import com.melanoxy.noteelus.core.resources.toolbar_italic
import com.melanoxy.noteelus.core.resources.toolbar_join_file
import com.melanoxy.noteelus.core.resources.toolbar_link
import com.melanoxy.noteelus.core.resources.toolbar_media
import com.melanoxy.noteelus.core.resources.toolbar_redo
import com.melanoxy.noteelus.core.resources.toolbar_remove_syntax
import com.melanoxy.noteelus.core.resources.toolbar_strikethrough
import com.melanoxy.noteelus.core.resources.toolbar_table
import com.melanoxy.noteelus.core.resources.toolbar_text_color
import com.melanoxy.noteelus.core.resources.toolbar_text_size
import com.melanoxy.noteelus.core.resources.toolbar_underline
import com.melanoxy.noteelus.core.resources.toolbar_undo
import com.melanoxy.noteelus.core.resources.toolbar_word_column_1
import com.melanoxy.noteelus.core.resources.toolbar_word_column_2
import com.melanoxy.noteelus.core.resources.toolbar_word_field_name
import com.melanoxy.noteelus.core.resources.toolbar_word_label
import com.melanoxy.noteelus.core.resources.toolbar_word_title
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.core.common.getPluralString
import com.melanoxy.noteelus.core.common.getString
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val STREAM_ATTACHMENT_THRESHOLD_BYTES = 16L * 1024L * 1024L

class EditorViewModel : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteeManager: NoteeManager by inject()
    private val noteRepository: NoteRepository by inject()
    private val userPreferencesRepository: UserPreferencesRepository by inject()
    private val fileStorageManager: FileStorageManager by inject()
    private val documentFileRepository : DocumentFileRepository by inject()
    private val noteEditorSession = noteRepository.noteEditorSession
    private val sharedDriveService = getKoin().getOrNull<com.melanoxy.noteelus.data.drive.SharedDriveService>()
    private val lanSpaceService = getKoin().getOrNull<LanSpaceService>()
    private val lanDirectTransferService = getKoin().getOrNull<LanDirectTransferService>()
    private var lanDiskSendJob: kotlinx.coroutines.Job? = null
    private val whiteboardStorageService = getKoin().getOrNull<WhiteboardStorageService>()
    private val whiteboardPickerMutableStateFlow = MutableStateFlow<WhiteboardEmbedPickerRequest?>(null)
    private val pendingWhiteboardFocusMutableStateFlow = MutableStateFlow<Pair<Long, String>?>(null)

    private val openNoteRemoteCursorsStateFlow: StateFlow<List<LanRemoteCursor>> =
        openNoteRemoteCursors(viewModelScope, noteEditorSession, noteRepository, lanSpaceService)

    private val isOpenNoteReadOnlyStateFlow: StateFlow<Boolean> =
        openNoteReadOnly(viewModelScope, noteEditorSession, sharedDriveService)

    // ---- PRIVATE MEMBERS ----

    private val filesLegendMutableStateFlow = MutableStateFlow("")

    // « Fichiers » is on screen: asked again meanwhile, nothing more opens
    private var isFilesLibraryShown = false

    init {
        // « Fichiers » of the action bar, of the drawer, or its keys at the window
        viewModelScope.launch { noteeManager.filesLibraryRequestedSharedFlow.collect { openFilesLibrary() } }
    }

    private val editorEventMutableSharedFlow = MutableSharedFlow<EditorEvent>()
    private val editorEventSharedFlow = editorEventMutableSharedFlow.asSharedFlow()

    private fun emitEditorEvent(event: EditorEvent) {
        viewModelScope.launch {
            editorEventMutableSharedFlow.emit(event)
        }
    }

    private val editorTheme get() = noteRepository.provideEditorThemeForNote() // the theme in use, read each time

    val notesAssociatedWithSelectedFolder: StateFlow<List<NoteEntity>> =
        noteRepository.openNoteSiblingMetasFlow(userPreferencesRepository.userPreferencesFlow.map { it.sortMode })
            .distinctUntilChanged { old, new ->
                if (old.size != new.size) return@distinctUntilChanged false

                old.zip(new).all { (oldNote, newNote) ->
                    // noteEntity.content and updatedInstant will not trigger the StateFlow
                    oldNote.id == newNote.id &&
                        oldNote.title == newNote.title &&
                        oldNote.folderId == newNote.folderId &&
                        oldNote.containerId == newNote.containerId &&
                        oldNote.isFavorite == newNote.isFavorite &&
                        oldNote.position == newNote.position &&
                        oldNote.icon == newNote.icon &&
                        oldNote.iconColor == newNote.iconColor
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(),
                initialValue = emptyList()
            )

    // ---- SEARCH ---
    private val isSearchBarForEditorVisibleMutableStateFlow = MutableStateFlow(false)
    private val isSearchBarForEditorVisibleStateFlow =
        isSearchBarForEditorVisibleMutableStateFlow.asStateFlow()
    private var selectionStartWhenOpened: Int? = null

    private val leadingIconSearchOptionListMutableStateFlow = MutableStateFlow(
        listOf(
            SearchOption(
                optionType = SearchOptionType.IGNORE_CASE,
                searchOptionNameResourceId = Res.string.searchbar_option_ignore_case,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.IGNORE_CASE) }
            ),
            SearchOption(
                optionType = SearchOptionType.CYCLE_SEARCH,
                searchOptionNameResourceId = Res.string.searchbar_option_cycle_search,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.CYCLE_SEARCH) }
            ),
            SearchOption(
                optionType = SearchOptionType.CONTAINS,
                searchOptionNameResourceId = Res.string.searchbar_option_contains,
                isChecked = true,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.CONTAINS) }
            ),
            SearchOption(
                optionType = SearchOptionType.START_WITH,
                searchOptionNameResourceId = Res.string.searchbar_option_start_with,
                isChecked = false,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.START_WITH) }
            ),
            SearchOption(
                optionType = SearchOptionType.FULL_WORD,
                searchOptionNameResourceId = Res.string.searchbar_option_full_word,
                isChecked = false,
                onCheckedChange = { onSearchOptionChange(SearchOptionType.FULL_WORD) }
            )
        )
    )

    private fun onSearchOptionChange(searchOptionType: SearchOptionType) {

        leadingIconSearchOptionListMutableStateFlow.value =
            leadingIconSearchOptionListStateFlow.value.map {
                if (it.optionType == searchOptionType) {
                    it.copy(isChecked = !it.isChecked)
                } else {
                    it
                }
            }

        onSearchBarEditorTextFieldValueChange(searchOnEditorStringValueStateFlow.value)
    }

    private val leadingIconSearchOptionListStateFlow =
        leadingIconSearchOptionListMutableStateFlow.asStateFlow()

    private val searchOnEditorStringValueMutableStateFlow = MutableStateFlow("")
    private val searchOnEditorStringValueStateFlow =
        searchOnEditorStringValueMutableStateFlow.asStateFlow()

    private val currentFoundItemSelectedIndexMutableStateFlow = MutableStateFlow(0)
    private val currentFoundItemSelectedIndexStateFlow = currentFoundItemSelectedIndexMutableStateFlow.asStateFlow()

    private val searchOnEditorTextRangeListFoundMutableStateFlow =
        MutableStateFlow(emptyList<TextRange>())
    private val searchOnEditorTextRangeListFoundStateFlow =
        searchOnEditorTextRangeListFoundMutableStateFlow.asStateFlow()

    // The note and the text the last search ran on, with the match it selected: a range is only
    // good for the text it was found in
    private data class ShownSearchResult(val bufferId: Long, val text: String, val selectedMatch: TextRange?)
    private val shownSearchResultMutableStateFlow = MutableStateFlow<ShownSearchResult?>(null)
    private val shownSearchResultStateFlow = shownSearchResultMutableStateFlow.asStateFlow()

    // ---- REPLACE ----
    private val replaceOnEditorStringValueMutableStateFlow = MutableStateFlow("")
    private val replaceOnEditorStringValueStateFlow =
        replaceOnEditorStringValueMutableStateFlow.asStateFlow()

    private val trailingMessageReplaceOnEditorMutableStateFlow = MutableStateFlow("")
    private val trailingMessageReplaceOnEditorStateFlow =
        trailingMessageReplaceOnEditorMutableStateFlow.asStateFlow()

    // ---- EDITOR
    private val editorStateFlow = noteEditorSession.editorStateFlow

    // The link field open on the editor's selection, or null
    private val linkFieldMutableStateFlow = MutableStateFlow<EditorLinkField?>(null)

    // ---- WHAT THE EDITOR SAYS ABOUT A TABLE TYPED NEARLY RIGHT ----

    // The hints of the text the editor shows, found off the main thread. A newer text cancels the
    // search of an older one
    @OptIn(ExperimentalCoroutinesApi::class)
    private val hintsOfTheTextFlow = editorStateFlow
        .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
        .mapLatest { editorState ->
            val text = editorState.textFieldValue.text
            withContext(Dispatchers.Default) { HintsOfAText(editorState.bufferId, text, noteeEditorHints(text)) }
        }

    // The hint of the lines the cursor is on, when it has one. The hints found for an older text
    // would point at other lines: until the ones of the text typed are found, the hint shown stays
    // as it is, so that a key never takes it away to put it back a moment later and the editor does
    // not jump by a line. None in another note
    private val editorHintStateFlow: StateFlow<EditorHintUiState?> =
        combine(hintsOfTheTextFlow, editorStateFlow) { hints, editorState -> hints to editorState }
            .scan(null as EditorHintUiState?) { shown, (hints, editorState) ->
                val cursor = editorState.textFieldValue.selection.start
                when {
                    hints.bufferId != editorState.bufferId -> null
                    hints.text != editorState.textFieldValue.text -> shown
                    else -> hints.hints.firstOrNull { cursor in it.start..it.end }?.let { hint -> EditorHintUiState(hintTextOf(hint.kind), hint.args) }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val tabListStateFlow = combine(
        editorStateFlow.map { it.noteId }.distinctUntilChanged(),
        notesAssociatedWithSelectedFolder,
        sharedDriveService?.readOnlyNoteIdsFlow ?: flowOf(emptySet()),
    ) { selectedNoteId, notesInCurrentFolder, readOnlyIds ->
        notesInCurrentFolder.mapIndexed { index, note ->
            NoteTabStateItem(
                index = index,
                noteId = note.id,
                title = note.title,
                selected = if (selectedNoteId != null) {
                    selectedNoteId == note.id
                } else {
                    index == (notesInCurrentFolder.size - 1)
                },
                isFavorite = note.isFavorite,
                icon = note.icon,
                isReadOnly = note.id in readOnlyIds,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = emptyList()
    )

    private val undoToolbarItem = ToolbarItem(
        icon = ToolbarIconPack.ArrowBack,
        labelResourceId = Res.string.toolbar_undo,
        action = { onToolbarItemAction(ToolbarItemAction.OnUndoButtonClicked) },
        shortcut = KeyShortcut.UNDO
    )

    private val redoToolbarItem = ToolbarItem(
        icon = ToolbarIconPack.ArrowForward,
        labelResourceId = Res.string.toolbar_redo,
        action = { onToolbarItemAction(ToolbarItemAction.OnRedoButtonClicked) },
        shortcut = KeyShortcut.REDO
    )

    // The rest of the toolbar, after Undo and Redo
    private val toolbarItems = listOf(

        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Bold,
            labelResourceId = Res.string.toolbar_bold,
            action = { onToolbarItemAction(ToolbarItemAction.OnBoldButtonClicked) },
            shortcut = KeyShortcut.BOLD
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Italic,
            labelResourceId = Res.string.toolbar_italic,
            action = { onToolbarItemAction(ToolbarItemAction.OnItalicButtonClicked) },
            shortcut = KeyShortcut.ITALIC
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Underline,
            labelResourceId = Res.string.toolbar_underline,
            action = { onToolbarItemAction(ToolbarItemAction.OnUnderlineButtonClicked) },
            shortcut = KeyShortcut.UNDERLINE
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Strikethrough,
            labelResourceId = Res.string.toolbar_strikethrough,
            action = { onToolbarItemAction(ToolbarItemAction.OnStrikethroughButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Eraser,
            labelResourceId = Res.string.toolbar_remove_syntax,
            action = { onToolbarItemAction(ToolbarItemAction.OnRemoveSyntaxClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.ColorFilter,
            labelResourceId = Res.string.toolbar_text_color,
            dropdownItems = listOf(
                DropDownItem(
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
                    iconTint = PhoenixRedColor,
                    labelResourceId = Res.string.toolbar_color_red,
                    action = { onToolbarItemAction(ToolbarItemAction.OnColorTextButtonClicked(TextColor.Red)) }
                ),
                DropDownItem(
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
                    iconTint = ForestGreenColor,
                    labelResourceId = Res.string.toolbar_color_green,
                    action = { onToolbarItemAction(ToolbarItemAction.OnColorTextButtonClicked(TextColor.Green)) }
                ),
                DropDownItem(
                    icon = ToolbarIconPack.InnerShadowBottomLeft,
                    iconTint = ElectricBlueColor,
                    labelResourceId = Res.string.toolbar_color_blue,
                    action = { onToolbarItemAction(ToolbarItemAction.OnColorTextButtonClicked(TextColor.Blue)) }
                )
            ),
            onSelectCustomColorHex = { hex ->
                onToolbarItemAction(ToolbarItemAction.OnColorTextButtonClicked(TextColor.Custom(hex)))
            }
        ),
        // One colour, as Notee 1 writes it: :hl[…]
        ToolbarItem(
            icon = ToolbarIconPack.ColorSwatch,
            labelResourceId = Res.string.toolbar_highlight,
            action = { onToolbarItemAction(ToolbarItemAction.OnHighlightTextButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.TextSize,
            labelResourceId = Res.string.toolbar_text_size,
            dropdownItems = listOf(
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_1,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(1)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_2,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(2)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_3,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(3)) }
                ),
                DropDownItem(
                    labelResourceId = Res.string.toolbar_heading_normal,
                    action = { onToolbarItemAction(ToolbarItemAction.OnHeadingButtonClicked(0)) }
                ),
            )
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Blockquote,
            labelResourceId = Res.string.toolbar_blockquote,
            action = { onToolbarItemAction(ToolbarItemAction.OnBlockquoteButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Checkbox,
            labelResourceId = Res.string.toolbar_checkbox,
            action = { onToolbarItemAction(ToolbarItemAction.OnCheckBoxButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.CollapsedSection,
            labelResourceId = Res.string.toolbar_collapsed_section,
            action = { onToolbarItemAction(ToolbarItemAction.OnCollapsedSectionButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Polaroid,
            labelResourceId = Res.string.toolbar_media,
            action = { onToolbarItemAction(ToolbarItemAction.OnMediaButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Prompt,
            labelResourceId = Res.string.toolbar_code,
            action = { onToolbarItemAction(ToolbarItemAction.OnCodeButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.ChartDots,
            labelResourceId = Res.string.toolbar_graph,
            action = { onToolbarItemAction(ToolbarItemAction.OnGraphButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.World,
            labelResourceId = Res.string.toolbar_map,
            action = { onToolbarItemAction(ToolbarItemAction.OnMapButtonClicked) }
        ),
        ToolbarItem(
            icon = WhiteboardIcons.Whiteboard,
            labelResourceId = Res.string.whiteboard_insert_toolbar_tooltip,
            dropdownItems = listOf(
                DropDownItem(
                    icon = WhiteboardIcons.Whiteboard,
                    labelResourceId = Res.string.whiteboard_insert_inline,
                    action = { onToolbarItemAction(ToolbarItemAction.OnInsertNewWhiteboardClicked) },
                ),
                DropDownItem(
                    icon = ActionbarIconPack.FileSymlink,
                    labelResourceId = Res.string.whiteboard_insert_link_existing,
                    action = { onToolbarItemAction(ToolbarItemAction.OnEmbedExistingWhiteboardClicked) },
                ),
            ),
        ),
        ToolbarItem(
            icon = ToolbarIconPack.TableRow,
            labelResourceId = Res.string.toolbar_table,
            action = { onToolbarItemAction(ToolbarItemAction.OnTableButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Variable,
            labelResourceId = Res.string.toolbar_field,
            action = { onToolbarItemAction(ToolbarItemAction.OnFieldButtonClicked) }
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Link,
            labelResourceId = Res.string.toolbar_link,
            action = { onToolbarItemAction(ToolbarItemAction.OnLinkButtonClicked) },
            shortcut = KeyShortcut.LINK
        ),
        ToolbarItem(
            icon = ToolbarIconPack.NoteLink,
            labelResourceId = Res.string.toolbar_note_link,
            action = { onToolbarItemAction(ToolbarItemAction.OnNoteLinkButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = ToolbarIconPack.Paperclip,
            labelResourceId = Res.string.toolbar_join_file,
            action = { onToolbarItemAction(ToolbarItemAction.OnJoinFileButtonClicked) }
        ),
        ToolbarItem(
            isSpacer = true
        ),
        ToolbarItem(
            icon = LocalAiSparklesIcon,
            labelResourceId = Res.string.local_ai_assistant_menu,
            dropdownItems = listOf(
                DropDownItem(
                    icon = LocalTranslateIcon,
                    labelResourceId = Res.string.local_ai_translator_title,
                    action = { onToolbarItemAction(ToolbarItemAction.OnOpenLocalTranslatorClicked) },
                ),
                DropDownItem(
                    icon = LocalTranslateSelectionIcon,
                    labelResourceId = Res.string.local_ai_translate_selection,
                    action = { onToolbarItemAction(ToolbarItemAction.OnTranslateSelectionClicked) },
                ),
                DropDownItem(
                    icon = LocalTranslateNoteIcon,
                    labelResourceId = Res.string.local_ai_translate_note,
                    action = { onToolbarItemAction(ToolbarItemAction.OnTranslateEntireNoteClicked) },
                ),
                DropDownItem(
                    icon = LocalSpellCheckIcon,
                    labelResourceId = Res.string.local_ai_fix_spelling,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.FIX_SPELLING_GRAMMAR)) },
                ),
                DropDownItem(
                    icon = LocalRewriteConciseIcon,
                    labelResourceId = Res.string.local_ai_rewrite_concise,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.REWRITE_CONCISE)) },
                ),
                DropDownItem(
                    icon = LocalRewriteClearIcon,
                    labelResourceId = Res.string.local_ai_rewrite_clear,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.REWRITE_CLEAR)) },
                ),
                DropDownItem(
                    icon = LocalRewriteFormalIcon,
                    labelResourceId = Res.string.local_ai_rewrite_formal,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.REWRITE_FORMAL)) },
                ),
                DropDownItem(
                    icon = LocalCleanOcrIcon,
                    labelResourceId = Res.string.local_ai_clean_ocr,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.CLEAN_OCR)) },
                ),
                DropDownItem(
                    icon = LocalSummarizeIcon,
                    labelResourceId = Res.string.local_ai_summarize_note,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.SUMMARIZE_KEY_POINTS)) },
                ),
                DropDownItem(
                    icon = LocalMeetingNotesIcon,
                    labelResourceId = Res.string.local_ai_structure_meeting,
                    action = { onToolbarItemAction(ToolbarItemAction.OnWritingAssistClicked(WritingAssistAction.STRUCTURE_MEETING_NOTES)) },
                ),
                DropDownItem(
                    icon = LocalExtractTasksIcon,
                    labelResourceId = Res.string.local_ai_extract_tasks,
                    action = { onToolbarItemAction(ToolbarItemAction.OnExtractTasksToAgendaClicked) },
                ),
                DropDownItem(
                    icon = LocalAutoOrganizeIcon,
                    labelResourceId = Res.string.local_ai_auto_organize,
                    action = { onToolbarItemAction(ToolbarItemAction.OnAutoOrganizeNoteClicked) },
                ),
            ),
        ),
    )


    // Undo and Redo can only be clicked with a step to go back or forward to in the open note
    private fun toolbarItemsFor(undoHistory: UndoHistory): List<ToolbarItem> {
        return listOf(
            undoToolbarItem.copy(isEnabled = undoHistory.canUndo),
            redoToolbarItem.copy(isEnabled = undoHistory.canRedo),
        ) + toolbarItems
    }

    private val toolbarItemListStateFlow = editorStateFlow
        .map { it.undoHistory }
        .distinctUntilChanged { old, new -> old.canUndo == new.canUndo && old.canRedo == new.canRedo }
        .map(::toolbarItemsFor)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = toolbarItemsFor(editorStateFlow.value.undoHistory)
        )

    // ---- SCREEN USE ----
    val editorUiState = EditorUiState(
        editorEventSharedFlow = editorEventSharedFlow,
        noteeTabUiState = NoteeTabUiState(
            tabListStateFlow = tabListStateFlow,
            onTabClick = ::selectNoteTab,
            onAdditionalTabAction = ::onAdditionalTabAction,
            onRenameTab = ::renameNoteTab,
            isMinimalStateFlow = noteeManager.isOnMinimalistVersionStateFlow,
        ),
        searchBarEditorUiState = SearchBarEditorUiState(
            isSearchBarEditorVisible = isSearchBarForEditorVisibleStateFlow,
            searchBarUiState = NoteeSearchBarUiState(
                leadingIcon = NoteeIconPack.ManageSearch,
                leadingIconSearchOptionListStateFlow = leadingIconSearchOptionListStateFlow,
                hintResourceId = Res.string.searchbar_search_hint,
                trailingHintStateFlow = combine(
                    currentFoundItemSelectedIndexStateFlow,
                    searchOnEditorTextRangeListFoundStateFlow,
                    shownSearchResultStateFlow,
                    editorStateFlow
                ) { index, fountList, shownSearchResult, editorState ->
                    // Only for the note it was found in: another note has not been searched yet
                    if (fountList.isEmpty() || shownSearchResult?.bufferId != editorState.bufferId) return@combine ""
                    "${index + 1}/${fountList.size}"
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ""),
                searchFieldValueStateFlow = searchOnEditorStringValueStateFlow,
                onSearchBarTextFieldValueChange = ::onSearchBarEditorTextFieldValueChange
            ),
            replaceBarUiState = NoteeSearchBarUiState(
                leadingIcon = null,
                hintResourceId = Res.string.searchbar_replace_hint,
                trailingHintStateFlow = trailingMessageReplaceOnEditorStateFlow,
                searchFieldValueStateFlow = replaceOnEditorStringValueStateFlow,
                onSearchBarTextFieldValueChange = ::onReplaceBarTextFieldValueChange
            ),
            onNavigateToNextOrPreviousFoundItemClicked = ::onNavigateToNextOrPreviousFoundItemClicked,
            onReplaceClicked = ::onReplaceSelectedItemFoundClicked,
            onReplaceAllClicked = ::onReplaceAllItemFoundClicked,
            onToggleSearchBar = ::toggleSearchBarForEditor,
        ),
        editorStateFlow = editorStateFlow,
        editorHintStateFlow = editorHintStateFlow,
        toolbarItemList = toolbarItemListStateFlow,
        onSelectedNewFilesToJoin = ::addNewFilesToJoinInCurrentNote,
        onSelectedMediaToEdit = ::onSelectedMediaToEdit,
        suggestionNamesOf = ::suggestionNamesOf,
        onSuggestionTaken = ::onSuggestionTaken,
        noteLinkChoices = noteLinkChoicesFlow(),
        linkFieldStateFlow = linkFieldMutableStateFlow.asStateFlow(),
        onLinkFieldConfirm = ::onLinkFieldConfirm,
        onLinkFieldDismiss = { linkFieldMutableStateFlow.value = null },
        acceptsFiles = ::acceptsFiles,
        onDropFiles = ::dropFiles,
        onPasteFiles = ::pasteFromClipboard,
        onSyncCursorFromPaneEdit = noteEditorSession::syncEditorCursorToPaneEdit,
        isReadOnlyStateFlow = isOpenNoteReadOnlyStateFlow,
        onCopyReadOnlyToSpace = ::copyOpenReadOnlyNoteToSpace,
        onSyncReadOnly = ::syncOpenReadOnlyNote,
        onFieldValueChange = ::onEditorFieldValueChange,
        remoteCursorsStateFlow = openNoteRemoteCursorsStateFlow,
        whiteboardPickerRequestFlow = whiteboardPickerMutableStateFlow.asStateFlow(),
        pendingWhiteboardFocusFlow = pendingWhiteboardFocusMutableStateFlow.asStateFlow(),
        onConsumeWhiteboardFocus = { pendingWhiteboardFocusMutableStateFlow.value = null },
        ).also { uiState ->
            noteEditorSession.searchBarEditorUiState = uiState.searchBarEditorUiState
            viewModelScope.launch {
                editorStateFlow.map { it.bufferId }.distinctUntilChanged().collect { bufferId ->
                    if (uiState.searchBarEditorUiState.activeSearch?.bufferId != bufferId) {
                        uiState.searchBarEditorUiState.activeSearch = null
                    }
                }
            }
        }

    private class PendingImportController {
        private val cancelledDests = MutableStateFlow<Set<String>>(emptySet())
        private val activeEntry = MutableStateFlow<Pair<String, Job>?>(null)

        fun isCancelled(dest: String): Boolean = dest in cancelledDests.value

        fun cancel(dest: String) {
            cancelledDests.update { it + dest }
            val active = activeEntry.value
            if (active != null && active.first == dest) {
                active.second.cancel()
            }
        }

        suspend fun <T> runForDest(dest: String, block: suspend () -> T): T? {
            if (isCancelled(dest)) return null
            return try {
                coroutineScope {
                    val child = async { block() }
                    activeEntry.value = dest to child
                    if (isCancelled(dest)) {
                        child.cancel()
                    }
                    try {
                        child.await()
                    } finally {
                        activeEntry.compareAndSet(dest to child, null)
                    }
                }
            } catch (e: CancellationException) {
                if (isCancelled(dest) && currentCoroutineContext().isActive) null else throw e
            }
        }
    }

    private sealed interface ValidatedDropFile<out T> {
        data class Ready<T>(val value: T) : ValidatedDropFile<T>
        data object Cancelled : ValidatedDropFile<Nothing>
        data object Failed : ValidatedDropFile<Nothing>
    }

    private var pendingImportSeq = 0L
    private fun nextPendingImportId(): Long = ++pendingImportSeq
    private var mediaEditReturnStep: NoteeDialogBoxStateItem? = null

    private fun addNewFilesToJoinInCurrentNote(platformFiles: PlatformFiles?) {

        // The system's file picker answers on its own time: files chosen while the app is
        // locked are dropped, never written into the note behind the lock
        if (isLocked()) {
            pictureBlockPlace = null
            picturesBeside = null
            return
        }

        val files = platformFiles?.takeIf { it.isNotEmpty() } ?: run {
            pictureBlockPlace = null
            picturesBeside = null
            return
        }
        val state = editorStateFlow.value
        val bufferId = state.bufferId
        val noteId = state.noteId
        val place = state.place
        val batch = noteFiles()?.batch(noteId, place, state.textFieldValue.text, filesLegendMutableStateFlow.value)

        val canShowPlaceholders = picturesBeside == null &&
            !isOpenNoteReadOnlyStateFlow.value &&
            !isNoteeOfANewerVersion(state.textFieldValue.text)

        if (!canShowPlaceholders) {
            viewModelScope.launch {
                val attachments = mutableListOf<StoredAttachment>()
                var isAFileMissing = false

                files.forEach {
                    try {
                        val size = if (it.supportsStreams()) runCatching { it.getSize() }.getOrNull() else null
                        if (size != null && size >= STREAM_ATTACHMENT_THRESHOLD_BYTES) {
                            attachments.add(
                                storeAttachmentStream(batch, noteId, place, it.name, it.extension, size, it::getStream)
                                    ?: storeAttachment(batch, noteId, place, it.name, it.extension, it.readBytes())
                            )
                        } else {
                            attachments.add(storeAttachment(batch, noteId, place, it.name, it.extension, it.readBytes()))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) { // a file too big for memory is one more failed read
                        AppDiagnostics.recordError(
                            tag = "attach",
                            event = "pick_failed",
                            details = "ext=${AppDiagnostics.safeExtensionOf(it.name)} size=${runCatching { it.getSize() }.getOrNull()}",
                            throwable = e,
                            reportToTelemetry = true,
                        )
                        isAFileMissing = true
                    }
                }

                if (isAFileMissing) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_join_file_failed))
                }

                writeJoinedFiles(bufferId, attachments)
                filesLegendMutableStateFlow.value = ""
            }
            return
        }

        val beforeValue = state.textFieldValue
        val pendingDests = files.map { pendingImportDest(nextPendingImportId(), it.name) }
        val controller = PendingImportController()
        val placeholders = files.mapIndexed { index, file ->
            StoredAttachment(storedName = pendingDests[index], originalName = file.name)
        }
        writeJoinedFiles(bufferId, placeholders)
        val afterState = editorStateFlow.value
        val pendingBatch = if (afterState.bufferId == bufferId && hasPendingImports(afterState.textFieldValue.text)) {
            noteEditorSession.registerPendingImport(
                bufferId = bufferId,
                before = beforeValue,
                afterText = afterState.textFieldValue.text,
                dests = pendingDests,
                onCancel = controller::cancel,
            )
        } else {
            null
        }
        val remaining = pendingDests.toMutableSet()

        viewModelScope.launch {
            var isAFileMissing = false
            try {
                for (index in files.indices) {
                    if (isLocked() || editorStateFlow.value.bufferId != bufferId) break
                    val it = files[index]
                    val dest = pendingDests[index]
                    if (controller.isCancelled(dest)) {
                        remaining.remove(dest)
                        continue
                    }
                    try {
                        val stored = controller.runForDest(dest) {
                            val size = if (it.supportsStreams()) runCatching { it.getSize() }.getOrNull() else null
                            if (size != null && size >= STREAM_ATTACHMENT_THRESHOLD_BYTES) {
                                storeAttachmentStream(batch, noteId, place, it.name, it.extension, size, it::getStream)
                                    ?: storeAttachment(batch, noteId, place, it.name, it.extension, it.readBytes())
                            } else {
                                storeAttachment(batch, noteId, place, it.name, it.extension, it.readBytes())
                            }
                        }
                        if (stored == null) {
                            remaining.remove(dest)
                            continue
                        }
                        if (isLocked() || editorStateFlow.value.bufferId != bufferId) break
                        if (pendingBatch != null && !controller.isCancelled(dest)) {
                            noteEditorSession.replacePendingImportToken(bufferId, dest, stored.storedName)
                        }
                        remaining.remove(dest)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) { // a file too big for memory is one more failed read
                        AppDiagnostics.recordError(
                            tag = "attach",
                            event = "pick_failed",
                            details = "ext=${AppDiagnostics.safeExtensionOf(it.name)} size=${runCatching { it.getSize() }.getOrNull()}",
                            throwable = e,
                            reportToTelemetry = true,
                        )
                        if (pendingBatch != null) {
                            noteEditorSession.removePendingImportTokens(pendingBatch, setOf(dest))
                        }
                        remaining.remove(dest)
                        isAFileMissing = true
                    }
                }
                if (isAFileMissing) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_join_file_failed))
                }
            } finally {
                if (pendingBatch != null) {
                    if (remaining.isNotEmpty()) {
                        noteEditorSession.removePendingImportTokens(pendingBatch, remaining.toSet())
                        remaining.clear()
                    }
                    noteEditorSession.unregisterPendingImport(pendingBatch)
                }
                filesLegendMutableStateFlow.value = ""
            }
        }
    }

    // Where the files of « Joindre des fichiers » go, its picker's and its gallery's alike: pictures
    // asked for beside a picture of the pane go beside it, in its gallery; what is no picture, or
    // what the note no longer has room for, goes on. The lock may have come while the files were
    // read: nothing is written behind it
    private fun writeJoinedFiles(bufferId: Long, attachments: List<StoredAttachment>) {
        val beside = picturesBeside
        picturesBeside = null
        val rest = if (isLocked()) emptyList() else if (beside == null) attachments else {
            val pictures = attachments.filter { it.isAPicture }
            val embeds = pictures.map { it.embed }
            if (pictures.isNotEmpty() && beside(embeds)) attachments.filter { it !in pictures } else attachments
        }
        // A picture the pane's + asked for goes there, with a blank line on each side.
        // If the note moved on since, it goes at the cursor, as from the toolbar
        val place = pictureBlockPlace?.takeIf { it.bufferId == bufferId }
        pictureBlockPlace = null
        if (rest.isNotEmpty() && (place == null || !noteEditorSession.writePaneInsert(place) { it.insertAttachments(rest) })) {
            format(bufferId) { it.insertAttachments(rest) }
        }
    }

    // Copies a file into the app's attachments and registers it, as Média does: what the note's
    // line is written with. For a note of an encrypted container it is sealed at once, never plain
    // first, and its name, extension and legend are not registered in clear
    // A draft has no row yet: its place tells whether its first save will seal it
    // Through the batch of NoteFiles when the app has it: a file whose very bytes the app holds
    // already, on the same side of the border, is not copied again (docs/design/note-files.md)
    private suspend fun storeAttachment(batch: NoteFiles.Batch?, noteId: Long?, place: NotePlace?, name: String, extension: String, bytes: ByteArray): StoredAttachment {
        if (batch != null) return batch.store(name, extension, bytes)
        val vault = getKoin().getOrNull<ContainerVault>()
        val sealedName = vault?.sealNewFile(noteId, name, bytes, draftPlace = place)
        if (sealedName != null) return StoredAttachment(storedName = sealedName, originalName = name)

        // 1. Save file in private app space
        val filePath = fileStorageManager.saveFile(fileName = name, data = bytes)

        // 2. Register the entry in DB
        documentFileRepository.createDocumentFileEntry(
            DocumentFileEntity(
                filePath = filePath,
                fileName = name,
                fileExtension = extension,
                fileSize = bytes.size.toLong(),
                fileDescription = filesLegendMutableStateFlow.value
            )
        )

        // 3. Keep the stored and original names to write the attachment in the note
        val storedName = filePath.substringAfterLast('/').substringAfterLast('\\')
        return StoredAttachment(storedName = storedName, originalName = name)
    }

    private suspend fun storeAttachmentStream(
        batch: NoteFiles.Batch?,
        noteId: Long?,
        place: NotePlace?,
        name: String,
        extension: String,
        size: Long?,
        openStream: () -> PlatformInputStream,
    ): StoredAttachment? {
        if (batch != null) return batch.storeStream(name, extension, size, openStream)
        val vault = getKoin().getOrNull<ContainerVault>() ?: return null
        val added = vault.sealNewFileFromSuspendStream(
            noteId = noteId,
            originalName = name,
            openSource = {
                object : com.melanoxy.noteelus.core.crypto.SuspendByteSource, AutoCloseable {
                    private val input = openStream()
                    override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        if (length <= 0) return 0
                        currentCoroutineContext().ensureActive()
                        val read = if (offset == 0) {
                            input.readInto(buffer, length)
                        } else {
                            val tmp = ByteArray(length)
                            val n = input.readInto(tmp, length)
                            if (n > 0) tmp.copyInto(buffer, offset, 0, n)
                            n
                        }
                        currentCoroutineContext().ensureActive()
                        return if (read <= 0) -1 else read
                    }

                    override fun close() {
                        input.close()
                    }
                }
            },
            draftPlace = place,
        ) ?: return null
        return StoredAttachment(storedName = added.storedName, originalName = name)
    }

    private fun noteFiles(): NoteFiles? = getKoin().getOrNull<NoteFiles>()

    private fun isLocked() = getKoin().getOrNull<AppLock>()?.state?.value?.isLocked == true

    // Whether files may come into the open note now: a note is open, of a Notee this app writes,
    // and the app is not locked. A drag of files anywhere else is refused before it lands
    fun acceptsFiles(): Boolean {
        val open = editorStateFlow.value
        return !isLocked() && !isOpenNoteReadOnlyStateFlow.value && open.noteId != null && !isNoteeOfANewerVersion(open.textFieldValue.text)
    }

    private fun copyOpenReadOnlyNoteToSpace() =
        copyOpenReadOnlyNote(viewModelScope, noteEditorSession, sharedDriveService, noteeManager)

    private fun syncOpenReadOnlyNote() = syncSharedLinks(viewModelScope, sharedDriveService)

    // Files dragged from the Finder or the Explorer and dropped on the editor or the pane: a block
    // of their own at that place, or at the cursor if the note has moved on since. The tests call
    // this with their files, as a real drop does
    fun dropFiles(files: List<PlatformFile>, place: FileDropPlace?) {
        if (!acceptsFiles() || files.isEmpty()) return
        joinTogether(files.map { file -> FileToJoin(file.name, file.extension, platformFile = file) { file.readBytes() } }, place, pane = null)
    }

    // Cmd+V or Ctrl+V: files copied in the Finder, or a picture, go into the note as if dropped,
    // after the pane's block that has the focus or else at the editor's cursor. False when the
    // clipboard holds text or nothing of the kind: the field pastes it as it always does
    fun pasteFromClipboard(): Boolean {
        if (!acceptsFiles()) return false
        val paste = getKoin().getOrNull<ClipboardAttachments>()?.read() ?: return false
        paste(paste)
        return true
    }

    fun paste(paste: ClipboardPaste) {
        if (!acceptsFiles()) return
        val files = when (paste) {
            is ClipboardPaste.Files -> paste.files.map { file -> FileToJoin(file.name, file.extension, platformFile = file) { file.readBytes() } }
            is ClipboardPaste.Picture -> listOf(FileToJoin(paste.fileName, "png") { paste.png })
        }
        if (files.isNotEmpty()) joinTogether(files, place = null, pane = paneFocus())
    }

    private class FileToJoin(
        val name: String,
        val extension: String,
        val platformFile: PlatformFile? = null,
        val read: suspend () -> ByteArray,
    ) {
        fun streamSizeIfEligible(): Long? {
            val pf = platformFile ?: return null
            if (!pf.supportsStreams()) return null
            val size = runCatching { pf.getSize() }.getOrNull() ?: return null
            return size.takeIf { it >= STREAM_ATTACHMENT_THRESHOLD_BYTES }
        }
    }

    // Files that come in at once: every one is checked before any is kept, so that a folder or a file
    // that cannot be read leaves the note and the attachments as they were. Placeholders appear
    // immediately in the note for files from disk and swap in-place as each one finishes storing
    private fun joinTogether(files: List<FileToJoin>, place: FileDropPlace?, pane: NoteePaneFocus?) {
        val state = editorStateFlow.value
        val bufferId = state.bufferId
        val noteId = state.noteId
        val draftPlace = state.place
        val beforeValue = state.textFieldValue
        val batch = noteFiles()?.batch(noteId, draftPlace, beforeValue.text, filesLegendMutableStateFlow.value)
        val usePlaceholders = files.any { it.platformFile != null }
        val pendingDests: List<String>
        val pendingBatch: NoteEditorSession.PendingImportBatch?
        val controller: PendingImportController?
        if (usePlaceholders) {
            pendingDests = files.map { pendingImportDest(nextPendingImportId(), it.name) }
            controller = PendingImportController()
            val placeholders = files.mapIndexed { index, file ->
                StoredAttachment(storedName = pendingDests[index], originalName = file.name)
            }
            insertBatchAttachments(bufferId, placeholders, place, pane)
            val afterState = editorStateFlow.value
            pendingBatch = if (afterState.bufferId == bufferId && hasPendingImports(afterState.textFieldValue.text)) {
                noteEditorSession.registerPendingImport(
                    bufferId = bufferId,
                    before = beforeValue,
                    afterText = afterState.textFieldValue.text,
                    dests = pendingDests,
                    onCancel = controller::cancel,
                )
            } else {
                null
            }
        } else {
            pendingDests = emptyList()
            pendingBatch = null
            controller = null
        }
        val remaining = pendingDests.toMutableSet()

        viewModelScope.launch {
            try {
                val validated = withContext(Dispatchers.Default) {
                    files.mapIndexed { index, file ->
                        val dest = pendingDests.getOrNull(index)
                        if (dest != null && controller?.isCancelled(dest) == true) {
                            return@mapIndexed ValidatedDropFile.Cancelled
                        }
                        try {
                            val readAction: suspend () -> Triple<FileToJoin, ByteArray?, Long?> = {
                                val pf = file.platformFile
                                if (pf != null && pf.supportsStreams()) {
                                    val streamSize = file.streamSizeIfEligible()
                                    pf.getStream().close()
                                    Triple(file, null as ByteArray?, streamSize)
                                } else {
                                    Triple(file, file.read(), null as Long?)
                                }
                            }
                            val result = if (dest != null && controller != null) {
                                controller.runForDest(dest, readAction)
                            } else {
                                readAction()
                            }
                            if (result == null) ValidatedDropFile.Cancelled else ValidatedDropFile.Ready(result)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            AppDiagnostics.recordError(
                                tag = "attach",
                                event = "drop_or_paste_failed",
                                details = "stage=read ext=${AppDiagnostics.safeExtensionOf(file.name)}",
                                throwable = e,
                                reportToTelemetry = true,
                            )
                            ValidatedDropFile.Failed
                        }
                    }
                }
                if (validated.any { it is ValidatedDropFile.Failed }) {
                    if (pendingBatch != null && remaining.isNotEmpty()) {
                        noteEditorSession.removePendingImportTokens(pendingBatch, remaining.toSet())
                        remaining.clear()
                    }
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_drop_failed))
                    return@launch
                }
                // The lock may have come while the files were checked: nothing is kept behind it
                if (isLocked() || editorStateFlow.value.bufferId != bufferId) return@launch
                // A note of an encrypted container may lock, or have its encryption removed, meanwhile:
                // its file is then refused, as a drop that failed, and nothing is written
                val storedList = if (pendingBatch == null) mutableListOf<StoredAttachment>() else null
                try {
                    for (index in validated.indices) {
                        if (isLocked() || editorStateFlow.value.bufferId != bufferId) return@launch
                        val entry = validated[index]
                        val dest = pendingDests.getOrNull(index)
                        if (entry !is ValidatedDropFile.Ready) {
                            if (dest != null) remaining.remove(dest)
                            continue
                        }
                        if (dest != null && controller?.isCancelled(dest) == true) {
                            remaining.remove(dest)
                            continue
                        }
                        val (file, preReadBytes, streamSize) = entry.value
                        val storeAction: suspend () -> StoredAttachment = {
                            if (streamSize != null && file.platformFile != null) {
                                storeAttachmentStream(batch, noteId, draftPlace, file.name, file.extension, streamSize, file.platformFile::getStream)
                                    ?: storeAttachment(batch, noteId, draftPlace, file.name, file.extension, preReadBytes ?: file.read())
                            } else {
                                storeAttachment(batch, noteId, draftPlace, file.name, file.extension, preReadBytes ?: file.read())
                            }
                        }
                        val stored = if (dest != null && controller != null) {
                            controller.runForDest(dest, storeAction)
                        } else {
                            storeAction()
                        }
                        if (stored == null) {
                            if (dest != null) remaining.remove(dest)
                            continue
                        }
                        if (isLocked() || editorStateFlow.value.bufferId != bufferId) return@launch
                        if (pendingBatch != null) {
                            val token = checkNotNull(dest)
                            if (controller?.isCancelled(token) != true) {
                                noteEditorSession.replacePendingImportToken(bufferId, token, stored.storedName)
                            }
                            remaining.remove(token)
                        } else {
                            storedList?.add(stored)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    AppDiagnostics.recordError(
                        tag = "attach",
                        event = "drop_or_paste_failed",
                        details = "stage=store count=${files.size}",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_drop_failed))
                    return@launch
                }
                if (storedList != null && storedList.isNotEmpty() && !isLocked() && editorStateFlow.value.bufferId == bufferId) {
                    insertBatchAttachments(bufferId, storedList, place, pane)
                }
            } finally {
                if (pendingBatch != null) {
                    if (remaining.isNotEmpty()) {
                        noteEditorSession.removePendingImportTokens(pendingBatch, remaining.toSet())
                        remaining.clear()
                    }
                    noteEditorSession.unregisterPendingImport(pendingBatch)
                }
            }
        }
    }

    private fun insertBatchAttachments(
        bufferId: Long,
        attachments: List<StoredAttachment>,
        place: FileDropPlace?,
        pane: NoteePaneFocus?,
    ) {
        val at = place?.takeIf { it.bufferId == bufferId }
        val intoPictures = at?.intoPictures
        if (pane != null && pane.bufferId == bufferId) {
            // At the line of the pane's caret, as a block of its own
            pane.insertAtCaretLine(asBlock = { text, offset -> text.insertAttachmentsAsBlock(attachments, offset) }) {
                it.insertAttachments(attachments)
            }
        } else if (intoPictures != null) {
            // On a picture or a gallery: its pictures join it, the other files go under its block,
            // all in one step. Where the note no longer holds it, they go at the cursor
            val (pictures, others) = attachments.partition { it.isAPicture }
            format(bufferId) { current ->
                val (joined, blockEnd) = intoPictures(current.text, pictures.map { it.embed })
                    ?: return@format current.insertAttachments(attachments)
                val withPictures = TextAndSelection(joined, TextRange(blockEnd, blockEnd))
                if (others.isEmpty()) withPictures else withPictures.insertAttachmentsAsBlock(others, blockEnd)
            }
        } else {
            format(bufferId) { current ->
                if (at != null && current.text == at.text) current.insertAttachmentsAsBlock(attachments, at.offset)
                else current.insertAttachments(attachments)
            }
        }
    }

    private fun onNavigateToNextOrPreviousFoundItemClicked(increment: Int) {

        showSearchResult(
            selectedIndex = resolveFoundItemIndexToSelect(
                count = findMatches(editorStateFlow.value.textFieldValue.text).size,
                increment = increment,
                cycleBetweenItem = isCycleSearchOn()
            )
        )
    }

    private fun isCycleSearchOn(): Boolean {
        return leadingIconSearchOptionListStateFlow.value
            .find { it.optionType == SearchOptionType.CYCLE_SEARCH }?.isChecked ?: true
    }

    private fun resolveFoundItemIndexToSelect(
        count: Int,
        increment: Int,
        cycleBetweenItem: Boolean
    ): Int {
        if (count == 0) return 0

        // A note the search has not run on yet, with no counter, or one with no match selected,
        // starts from its first match, or its last one going back
        val currentIndex = currentFoundItemSelectedIndexStateFlow.value
        if (shownSearchResultStateFlow.value?.bufferId != editorStateFlow.value.bufferId || currentIndex == -1) {
            return if (increment > 0) 0 else count - 1
        }

        return if (cycleBetweenItem) {
            (currentIndex + increment + count) % count
        } else {
            val newIndex = currentIndex + increment
            when {
                newIndex < 0 -> 0
                newIndex >= count -> count - 1
                else -> newIndex
            }
        }
    }

    // A range is only good for the text it came from and the note can have changed since the last
    // search, so what acts on the text looks for the matches again
    private fun findMatches(text: String): List<TextRange> {
        return highlightSearchText(
            baseAnnotatedString = AnnotatedString(text),
            searchOptions = leadingIconSearchOptionListStateFlow.value,
            searchText = searchOnEditorStringValueStateFlow.value,
            theme = editorTheme,
            isHidden = foldedIn(text),
        ).matchPositions
    }

    // The names the files were added with, by the name the app stored them under: what the editor
    // shows in place of a file's identifier
    val fileNamesStateFlow: StateFlow<Map<String, String>> = documentFileRepository.getAllDocumentFilesFlow()
        .map { rows -> rows.associate { it.filePath.substringAfterLast('/').substringAfterLast('\\') to it.fileName } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyMap())

    // Whether a match is in an identifier the editor folds: Rechercher and Remplacer never find
    // one there, unless Réglages show the identifiers. Replacing in a uuid would break its link
    private fun foldedIn(text: String): (Int, Int) -> Boolean {
        if (userPreferencesRepository.showIdentifiersFlow.value) return { _, _ -> false }
        val folds = noteeFoldsOf(text, nameOf = { null }, words = NoteeFoldWords("", "", "", ""))
        if (folds.isEmpty()) return { _, _ -> false }
        return { start, end -> folds.any { start < it.end && end > it.start } }
    }

    private fun showSearchResult(selectedIndex: Int) {

        val editorState = editorStateFlow.value

        val highlightAnnotatedResult = highlightSearchText(
            baseAnnotatedString = noteEditorSession.highlighted(editorState.textFieldValue.text),
            searchOptions = leadingIconSearchOptionListStateFlow.value,
            searchText = searchOnEditorStringValueStateFlow.value,
            theme = editorTheme,
            selectedMatchIndex = selectedIndex,
            isHidden = foldedIn(editorState.textFieldValue.text),
        )

        searchOnEditorTextRangeListFoundMutableStateFlow.value =
            highlightAnnotatedResult.matchPositions
        currentFoundItemSelectedIndexMutableStateFlow.value = selectedIndex
        val selectedMatch = highlightAnnotatedResult.matchPositions.getOrNull(selectedIndex)
        shownSearchResultMutableStateFlow.value = ShownSearchResult(
            bufferId = editorState.bufferId,
            text = editorState.textFieldValue.text,
            selectedMatch = selectedMatch
        )
        val query = searchOnEditorStringValueStateFlow.value
        editorUiState.searchBarEditorUiState.activeSearch = if (query.isBlank()) null else ActiveNoteSearch(
            bufferId = editorState.bufferId,
            text = editorState.textFieldValue.text,
            searchText = query,
            searchOptions = leadingIconSearchOptionListStateFlow.value,
            theme = editorTheme,
            selectedMatch = selectedMatch,
        )

        noteEditorSession.setSearchHighlight(
            bufferId = editorState.bufferId,
            annotatedString = highlightAnnotatedResult.annotatedString,
            selection = highlightAnnotatedResult.matchPositions.getOrElse(selectedIndex) {
                editorState.textFieldValue.selection
            }
        )
    }

    private fun onReplaceAllItemFoundClicked() {

        val editorState = editorStateFlow.value
        val text = editorState.textFieldValue.text
        val matches = findMatches(text)
        val replacement = replaceOnEditorStringValueStateFlow.value

        if (matches.isNotEmpty() && replacement.isNotEmpty()) {

            // Built from the first match to the last, to know where each replacement lands
            val replacements = mutableListOf<TextRange>()
            val newText = buildString {
                var copiedUpTo = 0
                matches.forEach { match ->
                    appendRange(text, copiedUpTo, match.start)
                    replacements += TextRange(length, length + replacement.length)
                    append(replacement)
                    copiedUpTo = match.end
                }
                appendRange(text, copiedUpTo, text.length)
            }

            // The cursor stays after the last replacement when no match is left to select
            if (replaceText(editorState.bufferId, text, newText, caret = replacements.last().end)) {
                showSearchResultAfter(replacements, newText)
                trailingMessageReplaceOnEditorMutableStateFlow.value = "Ok" // todo StringManager ???
            } else {
                onReplaceRefused()
            }
        } else {
            onReplaceRefused()
        }
    }

    // Writes a text built from expected, only while the note still holds it: one another device
    // merged in between, on its own thread, stays. false when nothing was written
    private fun replaceText(bufferId: Long, expected: String, newText: String, caret: Int): Boolean {
        var isApplied = false // set again if the edit is tried again on a newer text
        noteEditorSession.edit(bufferId) { value ->
            isApplied = value.text == expected
            if (isApplied) TextFieldValue(newText, TextRange(caret)) else value
        }
        return isApplied && !isOpenNoteReadOnlyStateFlow.value
    }

    private fun onReplaceSelectedItemFoundClicked() {

        val editorState = editorStateFlow.value
        // The match the user went to or selected, while the note has the text it was found in. A
        // field that loses the focus drops its selection, not the text. A key or another note makes
        // the match stale, and the click is refused so that the user sees what the next one takes
        val match = shownSearchResultStateFlow.value
            ?.takeIf { it.bufferId == editorState.bufferId && it.text == editorState.textFieldValue.text }
            ?.selectedMatch

        if (match != null && replaceOnEditorStringValueStateFlow.value.isNotEmpty()) {

            val newText = editorState.textFieldValue.text.replaceRange(
                match.toIntRange(),
                replaceOnEditorStringValueStateFlow.value
            )

            // The cursor stays after the replacement when no match is left to select
            val replacementEnd = match.start + replaceOnEditorStringValueStateFlow.value.length
            if (replaceText(editorState.bufferId, editorState.textFieldValue.text, newText, caret = replacementEnd)) {
                showSearchResultAfter(listOf(TextRange(match.start, replacementEnd)), newText)
                trailingMessageReplaceOnEditorMutableStateFlow.value = "Ok" // todo StringManager ???
            } else {
                onReplaceRefused()
            }
        } else {
            onReplaceRefused()
        }

    }

    // The query stays for the next click. It goes on from the first match after the replacements.
    // Past the last match it goes back to the first only with Cycle search, as the arrows do, and
    // otherwise stays on the last one. Never on a match inside a replacement, which would replace
    // it again: with nothing else left, none is selected
    private fun showSearchResultAfter(replacements: List<TextRange>, newText: String) {

        val matchesLeft = findMatches(newText)
        val outside = matchesLeft.indices.filter { index -> replacements.none { it.intersects(matchesLeft[index]) } }
        val next = outside.firstOrNull { matchesLeft[it].start >= replacements.last().end }
            ?: if (isCycleSearchOn()) outside.firstOrNull() else outside.lastOrNull()

        showSearchResult(selectedIndex = next ?: -1)
    }

    // Shows what the query finds now, so that a second click has something to act on
    private fun onReplaceRefused() {
        showSearchResult(selectedIndex = 0)
        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_editor_replace_failed))
    }

    private fun onAdditionalTabAction(additionalTabAction: AdditionalTabAction) {

        when (additionalTabAction) {
            is AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked -> noteeManager.toggleIsOnMinimalistVersion()
            is AdditionalTabAction.OnNextNoteClicked -> moveCurrentIndexNoteBy(1)
            is AdditionalTabAction.OnPreviousNoteClicked -> moveCurrentIndexNoteBy(-1)
            is AdditionalTabAction.OnToggleSearchBarForEditorClicked -> toggleSearchBarForEditor()
            is AdditionalTabAction.OnNewNoteClicked -> createNewNoteInCurrentFolder()
        }

    }

    private fun createNewNoteInCurrentFolder() {
        viewModelScope.launch {
            val place = editorStateFlow.value.place
                ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            if (place != null) {
                noteRepository.createNewNote(place)
            } else {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_folder_selected))
            }
        }
    }


    private fun onSearchBarEditorTextFieldValueChange(valueToSearch: String) {

        searchOnEditorStringValueMutableStateFlow.value = valueToSearch
        showSearchResult(selectedIndex = firstMatchFromTheCursor())

    }

    // Like a browser, a query shows the first match at or after the cursor, and goes round to the
    // first one past the end, Cycle search or not. The start of a selection counts: each key typed
    // in the bar keeps the match shown while it still matches
    private fun firstMatchFromTheCursor(): Int {
        val textFieldValue = editorStateFlow.value.textFieldValue
        val cursor = selectionStartWhenOpened ?: textFieldValue.selection.min
        return findMatches(textFieldValue.text).indexOfFirst { it.start >= cursor }.coerceAtLeast(0)
    }

    private fun onReplaceBarTextFieldValueChange(valueUsedForReplacement: String) {
        replaceOnEditorStringValueMutableStateFlow.value = valueUsedForReplacement
        if (trailingMessageReplaceOnEditorStateFlow.value.isNotEmpty()) {
            trailingMessageReplaceOnEditorMutableStateFlow.value = ""
        }
    }

    private fun toggleSearchBarForEditor() {
        val willBeVisible = !isSearchBarForEditorVisibleStateFlow.value
        isSearchBarForEditorVisibleMutableStateFlow.value = willBeVisible
        selectionStartWhenOpened = if (willBeVisible) {
            paneFocus()?.searchStartOffset() ?: editorStateFlow.value.textFieldValue.selection.min
        } else {
            null
        }
    }

    fun openNoteAtSearchMatch(
        noteId: Long,
        query: String,
        matchOffset: Int? = null,
        matchLength: Int? = null,
    ) {
        viewModelScope.launch {
            noteRepository.openNoteAcrossSpaces(noteId, withItsCaret = false)
            val loaded = withTimeoutOrNull(2_000) {
                editorStateFlow.first { it.noteId == noteId }
            } ?: return@launch

            val text = loaded.textFieldValue.text
            if (matchOffset != null) {
                val elemId = noteeBoardElementIdAtOffset(text, matchOffset)
                if (elemId != null) {
                    pendingWhiteboardFocusMutableStateFlow.value = noteId to elemId
                }
            }
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@launch

            searchOnEditorStringValueMutableStateFlow.value = trimmed
            var matches = findMatches(text)

            if (matches.isEmpty() && matchOffset != null && matchLength != null &&
                matchOffset >= 0 && matchOffset + matchLength <= text.length
            ) {
                val exactSlice = text.substring(matchOffset, matchOffset + matchLength).trim()
                if (exactSlice.isNotBlank()) {
                    searchOnEditorStringValueMutableStateFlow.value = exactSlice
                    matches = findMatches(text)
                }
            }

            if (matches.isNotEmpty()) {
                isSearchBarForEditorVisibleMutableStateFlow.value = true
                val targetIndex = if (matchOffset != null) {
                    matches.indices.minByOrNull { abs(matches[it].start - matchOffset) } ?: 0
                } else {
                    0
                }
                showSearchResult(selectedIndex = targetIndex)
            } else if (matchOffset != null && matchOffset in 0..text.length) {
                // Jump caret to the attachment/target line even if the stored filename is folded
                isSearchBarForEditorVisibleMutableStateFlow.value = false
                noteEditorSession.setSearchHighlight(
                    bufferId = loaded.bufferId,
                    annotatedString = noteEditorSession.highlighted(text),
                    selection = TextRange(matchOffset),
                )
            }
        }
    }

    private fun moveCurrentIndexNoteBy(value: Int) {
        val currentNoteIndex = tabListStateFlow.value.indexOfFirst { it.selected }

        if (currentNoteIndex != -1) {
            val nextNoteIndex =
                (currentNoteIndex + value + tabListStateFlow.value.size) % tabListStateFlow.value.size
            selectNoteTab(nextNoteIndex)
        }
    }

    private fun selectNoteTab(indexToSelect: Int) {

        val noteId = tabListStateFlow.value[indexToSelect].noteId

        viewModelScope.launch {
            noteEditorSession.openNote(noteId)
        }

    }

    private fun renameNoteTab(noteId: Long, newTitle: String, allowEmptySnackbar: Boolean) {
        val isTabReadOnly = tabListStateFlow.value.firstOrNull { it.noteId == noteId }?.isReadOnly == true
        if (isTabReadOnly || noteId in noteEditorSession.readOnlyNoteIds()) return
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            if (allowEmptySnackbar) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
            }
            return
        }
        viewModelScope.launch {
            val readOnlyIds = sharedDriveService?.readOnlyNoteIdsFlow?.first() ?: emptySet()
            if (noteId in readOnlyIds || noteId in noteEditorSession.readOnlyNoteIds()) return@launch
            noteRepository.renameNote(noteId, trimmed)
        }
    }


    // ---- THE CHOICES OF A FORMULA ----

    // The last answers of the apis of the open note, as this device saved them: what an api's
    // answer holds is offered after its name and a point
    private val apiAnswerCache = ApiAnswerCache(fileStorageManager)
    private val savedApiAnswers = MutableStateFlow<Map<String, NoteeApiAnswer>>(emptyMap())

    // The text the names were last read of, and what they were: one read for the keys that move
    // the caret without changing the text
    private var lastNames: Pair<String, List<NoteeDefinedName>>? = null

    // The names a note defines, for the editor's choices: its fields, tables, apis and links, with
    // their columns, the keys of the apis' answers and the names of the linked notes. Read off the
    // main thread, and only while the caret is in a formula
    private suspend fun suggestionNamesOf(text: String): List<NoteeDefinedName> = withContext(Dispatchers.Default) {
        lastNames?.takeIf { it.first == text }?.let { return@withContext it.second }
        val noteId = editorStateFlow.value.noteId
        val blocks = parseNoteeBlocks(text)
        val uuids = noteeLinkedUuidsOf(blocks)
        val linkedNotes = if (uuids.isEmpty()) emptyMap() else noteRepository.getNotesByUuidsFlow(uuids).first().associateBy { it.uuid }
        if (noteId != null && "```api" in text) apiAnswerCache.loadInto(noteId, savedApiAnswers)
        val answers = savedApiAnswers.value
        val values = noteeValuesOf(
            blocks,
            linkedOf = { link ->
                val linked = linkedNotes[link.uuid]
                when {
                    linked == null -> NoteeLinked.Absent
                    linked.id == noteId -> NoteeLinked.Itself
                    else -> NoteeLinked.Found(
                        linked.id, linked.title, linked.deletedAt != null,
                        noteeLinkedValuesOf(parseNoteeBlocks(linked.content), readerName = link.name),
                    )
                }
            },
            answerOf = { name -> noteId?.let { answers[apiKeyOf(it.toString(), name)]?.data } },
        )
        values.definedNames().also { lastNames = text to it }
    }

    // The notes a ::note line typed by hand can link to: those « Lier une note » lists (the open note,
    // the Corbeille and a locked container's left out), in the explorer's order, made again off the
    // main thread each time the notes or the open note change. Cold: read only while it is collected
    private fun noteLinkChoicesFlow(): Flow<List<NoteLinkChoice>> =
        combine(
            noteRepository.getSpacesMetadataTreeFlow(),
            noteRepository.getNotesMetadataTreeFlow(),
            editorStateFlow.map { it.noteId }.distinctUntilChanged(),
        ) { spacesTree, notesTree, openNoteId ->
            if (spacesTree.spaces.isEmpty()) noteLinkChoicesOf(notesTree, openNoteId)
            else noteLinkChoicesOf(spacesTree, openNoteId)
        }.flowOn(Dispatchers.Default)

    // A choice of the list writes as a step of its own: Annuler takes it back to what was typed
    private fun onSuggestionTaken(bufferId: Long, change: (TextFieldValue) -> TextFieldValue) {
        noteEditorSession.clearPaneEdit()
        noteEditorSession.edit(bufferId, EditKind.Step, change = change)
    }

    fun onEditorTextFieldValueChange(
        bufferId: Long,
        editorTextFieldValue: TextFieldValue,
    ) {
        if (isOpenNoteReadOnlyStateFlow.value) return
        noteEditorSession.clearPaneEdit()
        noteEditorSession.edit(bufferId, EditKind.EditorKeys) { editorTextFieldValue }
        followAMatchTheUserSelects(bufferId)
    }

    private fun onEditorFieldValueChange(
        bufferId: Long,
        baseText: String,
        editorTextFieldValue: TextFieldValue,
    ) {
        if (isOpenNoteReadOnlyStateFlow.value) return
        noteEditorSession.clearPaneEdit()
        noteEditorSession.editFromEditorField(bufferId, baseText, editorTextFieldValue)
        followAMatchTheUserSelects(bufferId)
    }

    // A match the user selects, with a double-click or a long press, is the one Replace takes and
    // the counter shows. It is kept as he selects it: on desktop the click on Replace takes the
    // focus, and the field drops the selection before the click comes
    private fun followAMatchTheUserSelects(bufferId: Long) {

        val editorState = editorStateFlow.value
        val selection = editorState.textFieldValue.selection
        if (editorState.bufferId != bufferId) return // the edit was dropped, another note is open
        // A key leaves no selection, so typing does not search the note each time, an empty query
        // included, which is as long as no selection
        if (selection.collapsed) return
        if (selection.length != searchOnEditorStringValueStateFlow.value.length) return

        val matches = findMatches(editorState.textFieldValue.text)
        val index = matches.indexOf(TextRange(selection.min, selection.max)) // also selected backwards
        if (index != -1) {
            searchOnEditorTextRangeListFoundMutableStateFlow.value = matches
            currentFoundItemSelectedIndexMutableStateFlow.value = index
            shownSearchResultMutableStateFlow.value = ShownSearchResult(
                bufferId = bufferId,
                text = editorState.textFieldValue.text,
                selectedMatch = matches[index]
            )
            val query = searchOnEditorStringValueStateFlow.value
            editorUiState.searchBarEditorUiState.activeSearch = if (query.isBlank()) null else ActiveNoteSearch(
                bufferId = bufferId,
                text = editorState.textFieldValue.text,
                searchText = query,
                searchOptions = leadingIconSearchOptionListStateFlow.value,
                theme = editorTheme,
                selectedMatch = matches[index],
            )
        }
    }

    private fun onToolbarItemAction(toolbarItemAction: ToolbarItemAction) {

        when (toolbarItemAction) {

            ToolbarItemAction.OnMediaButtonClicked -> {
                pictureBlockPlace = paneFocus()?.captureInsertionTarget()?.toPanePlace()
                picturesBeside = null
                triggerJoinFileDialogBox()
            }

            ToolbarItemAction.OnUndoButtonClicked -> noteEditorSession.undo(editorStateFlow.value.bufferId)

            ToolbarItemAction.OnRedoButtonClicked -> noteEditorSession.redo(editorStateFlow.value.bufferId)

            ToolbarItemAction.OnBoldButtonClicked -> formatMarks { it.toggleBold() }
            ToolbarItemAction.OnItalicButtonClicked -> formatMarks { it.toggleItalic() }
            ToolbarItemAction.OnUnderlineButtonClicked -> formatMarks { it.toggleUnderline() }
            ToolbarItemAction.OnStrikethroughButtonClicked -> formatMarks { it.toggleStrikethrough() }
            is ToolbarItemAction.OnColorTextButtonClicked -> formatMarks { it.toggleTextColor(toolbarItemAction.color) }
            ToolbarItemAction.OnHighlightTextButtonClicked -> formatMarks { it.toggleHighlight() }
            ToolbarItemAction.OnRemoveSyntaxClicked -> formatMarks { it.clearFormatting() }

            // In the pane, a new title after the block that has the focus, its word to type over as
            // the pane's + writes it. Normal text has nothing to insert there
            is ToolbarItemAction.OnHeadingButtonClicked -> when {
                paneFocus() == null -> format { it.setHeading(toolbarItemAction.level) }
                toolbarItemAction.level in 1..3 -> formatWithWords(Res.string.toolbar_word_title) { (title) ->
                    typed(title).setHeading(toolbarItemAction.level)
                }
            }
            ToolbarItemAction.OnBlockquoteButtonClicked -> formatBlock { it.toggleQuote() }
            ToolbarItemAction.OnCheckBoxButtonClicked -> formatBlock { it.toggleCheckbox() }

            ToolbarItemAction.OnCodeButtonClicked -> formatBlock { it.toggleCode() }
            // In the pane, the field opens on the text that has the focus
            ToolbarItemAction.OnLinkButtonClicked -> paneFocus().let { pane -> if (pane != null) pane.link() else openLinkField() }
            ToolbarItemAction.OnNoteLinkButtonClicked -> openNoteLinkPicker(paneFocus()?.captureInsertionTarget()?.toPanePlace())
            ToolbarItemAction.OnGraphButtonClicked ->
                formatWithWords(Res.string.toolbar_word_title) { (title) -> insertGraph(title) }
            ToolbarItemAction.OnMapButtonClicked ->
                formatWithWords(Res.string.toolbar_word_title) { (title) -> insertMap(title) }
            ToolbarItemAction.OnInsertNewWhiteboardClicked -> insertWhiteboardAtCursorOrPaneFocus()
            ToolbarItemAction.OnEmbedExistingWhiteboardClicked -> openEmbedWhiteboardPicker()
            ToolbarItemAction.OnCollapsedSectionButtonClicked ->
                formatWithWords(Res.string.toolbar_word_title) { (title) -> toggleDetailsSection(title) }
            ToolbarItemAction.OnTableButtonClicked ->
                formatWithWords(Res.string.toolbar_word_column_1, Res.string.toolbar_word_column_2) { (column1, column2) ->
                    insertTableOrRow(column1, column2)
                }
            ToolbarItemAction.OnFieldButtonClicked ->
                formatWithWords(Res.string.toolbar_word_label, Res.string.toolbar_word_field_name) { (label, name) ->
                    insertField(label, name)
                }

            // The picker for any file, with no legend to ask: each is written as Média writes its
            // kind, and anything that is no picture, sound or video as an attached file
            ToolbarItemAction.OnJoinFileButtonClicked -> {
                picturesBeside = null
                pictureBlockPlace = paneFocus()?.captureInsertionTarget()?.toPanePlace()
                filesLegendMutableStateFlow.value = ""
                emitEditorEvent(EditorEvent.OpenPickerFiles)
            }

            ToolbarItemAction.OnOpenLocalTranslatorClicked -> openEditorLocalTranslator()
            ToolbarItemAction.OnTranslateSelectionClicked -> openEditorTranslateSelection()
            ToolbarItemAction.OnTranslateEntireNoteClicked -> openEditorTranslateNote()
            is ToolbarItemAction.OnWritingAssistClicked -> openEditorWritingAssist(toolbarItemAction.action)
            ToolbarItemAction.OnExtractTasksToAgendaClicked -> openEditorExtractTasks()
            ToolbarItemAction.OnAutoOrganizeNoteClicked -> openEditorAutoOrganize()
        }

    }

    // ---- LOCAL AI ASSISTANT & TRANSLATION HANDLERS ----

    private fun resolveActiveTextAndSelection(): Pair<NoteEditorState, TextRange> {
        val paneSelection = paneFocus()?.flushAndSelectionRange()
        val open = editorStateFlow.value
        val selection = resolveActiveSelectionRange(
            paneSelection = paneSelection,
            localCursor = noteEditorSession.localCursorFlow.value,
            lastPaneEdit = noteEditorSession.lastPaneEdit,
            bufferId = open.bufferId,
            editorSelection = open.textFieldValue.selection,
            textLength = open.textFieldValue.text.length,
        )
        return open to selection
    }

    private suspend fun isCurrentNoteSealed(open: NoteEditorState): Boolean {
        val id = open.noteId ?: return false
        return getKoin().getOrNull<ContainerVault>()?.containerOfNote(id) != null
    }

    private fun currentNoteTitle(): String =
        tabListStateFlow.value.firstOrNull { it.selected }?.title.orEmpty()

    private fun saveAiTextAsNewNote(title: String, body: String) {
        viewModelScope.launch {
            val place = editorStateFlow.value.place
                ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            if (place != null) {
                noteRepository.importNotes(place, listOf(title to body))
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_saved_as_note))
            }
        }
    }

    private fun openEditorLocalTranslator() {
        val (open, selection) = resolveActiveTextAndSelection()
        val text = open.textFieldValue.text
        val minSel = selection.min.coerceIn(0, text.length)
        val maxSel = selection.max.coerceIn(0, text.length)
        val initial = if (maxSel > minSel) text.substring(minSel, maxSel).trim() else ""
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        LocalTranslatorDialog(
                            initialSourceText = initial,
                            autoTranslateOnOpen = initial.isNotEmpty(),
                            isSealedContext = sealed,
                            onSaveAsNote = ::saveAiTextAsNewNote,
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    private fun openEditorTranslateSelection() {
        val (open, selection) = resolveActiveTextAndSelection()
        val text = open.textFieldValue.text
        val range = currentRangeOrParagraph(text, selection)
        if (range == null) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_no_text_selected))
            return
        }
        val snippet = text.substring(range.first, range.last + 1)
        val bufferId = open.bufferId
        val readOnly = isOpenNoteReadOnlyStateFlow.value
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        EditorTranslateSelectionDialog(
                            sourceText = snippet,
                            isReadOnly = readOnly,
                            isSealedContext = sealed,
                            onReplace = { replacement ->
                                format(bufferId) { cur ->
                                    applySnippetReplacement(cur, range, snippet, replacement)
                                }
                            },
                            onInsertBilingual = { translated ->
                                format(bufferId) { cur ->
                                    applyBilingualInsertion(cur, range, snippet, translated)
                                }
                            },
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    private fun openEditorTranslateNote() {
        paneFocus()?.flushAndOffset()
        val open = editorStateFlow.value
        val text = open.textFieldValue.text
        if (text.isBlank()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_no_text_selected))
            return
        }
        val bufferId = open.bufferId
        val title = currentNoteTitle()
        val readOnly = isOpenNoteReadOnlyStateFlow.value
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        EditorTranslateNoteDialog(
                            noteTitle = title,
                            noteSource = text,
                            isReadOnly = readOnly,
                            isSealedContext = sealed,
                            onReplaceNote = { updated ->
                                format(bufferId) { TextAndSelection(updated, TextRange(0)) }
                            },
                            onCreateCopyNote = ::saveAiTextAsNewNote,
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    private fun openEditorWritingAssist(action: WritingAssistAction) {
        val (open, selection) = resolveActiveTextAndSelection()
        val text = open.textFieldValue.text
        val wholeNotePreferred = action == WritingAssistAction.SUMMARIZE_KEY_POINTS ||
            action == WritingAssistAction.STRUCTURE_MEETING_NOTES
        val minSel = selection.min.coerceIn(0, text.length)
        val maxSel = selection.max.coerceIn(0, text.length)
        val range: IntRange? = when {
            maxSel > minSel && text.substring(minSel, maxSel).isNotBlank() -> minSel until maxSel
            wholeNotePreferred && text.isNotBlank() -> 0 until text.length
            else -> currentRangeOrParagraph(text, selection)
        }
        if (range == null) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_no_text_selected))
            return
        }
        val snippet = text.substring(range.first, range.last + 1)
        val bufferId = open.bufferId
        val readOnly = isOpenNoteReadOnlyStateFlow.value
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        EditorWritingAssistDialog(
                            initialAction = action,
                            sourceText = snippet,
                            isReadOnly = readOnly,
                            isSealedContext = sealed,
                            onReplace = { replacement ->
                                format(bufferId) { cur ->
                                    applySnippetReplacement(cur, range, snippet, replacement)
                                }
                            },
                            onInsertTop = { summary ->
                                format(bufferId) { cur ->
                                    val prefix = "$summary\n\n---\n\n"
                                    TextAndSelection(prefix + cur.text, TextRange(0, summary.length))
                                }
                            },
                            onInsertBelow = { generated ->
                                format(bufferId) { cur ->
                                    applyInsertBelow(cur, range, snippet, generated)
                                }
                            },
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    private fun openEditorExtractTasks() {
        paneFocus()?.flushAndOffset()
        val open = editorStateFlow.value
        val text = open.textFieldValue.text
        if (text.isBlank()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_no_text_selected))
            return
        }
        val noteId = open.noteId
        val title = currentNoteTitle()
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        EditorExtractTasksDialog(
                            noteTitle = title,
                            noteText = text,
                            isSealedContext = sealed,
                            onAddTasksToAgenda = { chosen ->
                                viewModelScope.launch {
                                    val agenda = getKoin().getOrNull<AgendaRepository>() ?: return@launch
                                    val spacesTree = noteRepository.getSpacesTreeFlow().first()
                                    val spaceId = spacesTree.activeSpaceId
                                        ?: spacesTree.spaces.firstOrNull()?.space?.id
                                        ?: return@launch
                                    val noteUuid = noteId?.let { id ->
                                        runCatching { noteRepository.getNoteById(id).first()?.uuid }.getOrNull()
                                    }
                                    var added = 0
                                    for (t in chosen) {
                                        val created = agenda.addBoardTask(
                                            spaceId = spaceId,
                                            title = t.title,
                                            priority = t.priority,
                                            dueDateIso = t.dueDateIso,
                                            linkedNoteUuid = noteUuid,
                                        )
                                        if (created.isNotEmpty()) added++
                                    }
                                    if (added > 0) {
                                        val msg = getString(Res.string.local_ai_extract_tasks_added)
                                            .replace("%1\$d", added.toString())
                                        noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
                                    }
                                }
                            },
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    private fun openEditorAutoOrganize() {
        paneFocus()?.flushAndOffset()
        val open = editorStateFlow.value
        val text = open.textFieldValue.text
        if (text.isBlank()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_no_text_selected))
            return
        }
        val bufferId = open.bufferId
        val noteId = open.noteId
        val title = currentNoteTitle()
        val readOnly = isOpenNoteReadOnlyStateFlow.value
        viewModelScope.launch {
            val sealed = isCurrentNoteSealed(open)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        EditorAutoOrganizeDialog(
                            currentTitle = title,
                            noteText = text,
                            isReadOnly = readOnly,
                            isSealedContext = sealed,
                            onApply = { newTitle, summary, tags ->
                                if (!newTitle.isNullOrBlank() && noteId != null) {
                                    viewModelScope.launch { noteRepository.renameNote(noteId, newTitle) }
                                }
                                if (!summary.isNullOrBlank() || tags.isNotEmpty()) {
                                    val header = buildString {
                                        if (!summary.isNullOrBlank()) appendLine("> $summary")
                                        if (tags.isNotEmpty()) appendLine(tags.joinToString(" ") { "#$it" })
                                        appendLine()
                                    }
                                    format(bufferId) { cur ->
                                        TextAndSelection(header + cur.text, TextRange(0, header.length))
                                    }
                                }
                            },
                            onDismiss = { steps.show(null) },
                        )
                    },
                ),
            )
        }
    }

    // A button of the toolbar, or its keys: the formatting function takes the text of the open note
    // and its selection, its result is one step that Annuler takes back, and the field shows the
    // selection it gives. bufferId is the note the click was on: if another one has opened since,
    // the session drops the edit. This runs on the main thread, where every key lands too, so the
    // function sees the text that was checked
    private fun format(
        bufferId: Long = editorStateFlow.value.bufferId,
        function: (TextAndSelection) -> TextAndSelection,
    ) {
        // What this app does not know of a newer Notee would be lost: the note is left as it is,
        // and typing in it still works
        if (refusesNewerVersion(editorStateFlow.value.textFieldValue.text)) return
        noteEditorSession.edit(bufferId) { textFieldValue ->
            val formatted = function(TextAndSelection(textFieldValue.text, textFieldValue.selection))
            TextFieldValue(formatted.text, formatted.selection)
        }
    }

    // The same for a button that writes words for the user to type over, as the Titre of a graph,
    // in the language of the app. They are read first, for the note the click was on. With the focus
    // in the pane, the block goes after the block that has it
    private fun formatWithWords(
        vararg words: StringResource,
        function: TextAndSelection.(List<String>) -> TextAndSelection,
    ) {
        val bufferId = editorStateFlow.value.bufferId
        val pane = paneFocus()
        viewModelScope.launch {
            val texts = words.map { getString(it) }
            if (pane != null) pane.insertAfter { it.function(texts) } else format(bufferId) { it.function(texts) }
        }
    }

    // The text of the rendered pane that has the focus, in the open note: the toolbar acts there in
    // place of the editor (docs/design/pane-editable.md, lot 6k)
    private fun paneFocus(): NoteePaneFocus? =
        noteEditorSession.paneFocus?.takeIf { it.bufferId == editorStateFlow.value.bufferId }

    // A mark of the toolbar: on the text selected in the pane while the pane has the focus, else on
    // the editor's selection
    private fun formatMarks(function: (TextAndSelection) -> TextAndSelection) {
        val pane = paneFocus()
        if (pane != null) pane.format(function) else format(function = function)
    }

    // A block of the toolbar: after the block that has the focus in the pane, else at the editor's
    // cursor
    private fun formatBlock(function: (TextAndSelection) -> TextAndSelection) {
        val pane = paneFocus()
        if (pane != null) pane.insertAfter(function) else format(function = function)
    }

    // Where the pane's + asked for a picture, until its files are chosen
    private var pictureBlockPlace: PanePlace? = null

    // The link button and Cmd+K in the editor: the link field opens on the selection, or on the link
    // the cursor is in. A selection no link can be made of opens nothing
    private fun openLinkField() {
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        val selection = open.textFieldValue.selection
        val edit = TextAndSelection(open.textFieldValue.text, selection).linkEdit() ?: return
        linkFieldMutableStateFlow.value = EditorLinkField(open.bufferId, open.textFieldValue.text, selection, edit)
    }

    // Enter in the link field: the link is written as one step, into the note it was opened on, the
    // cursor after it. A field whose link would not read as one stays open
    private fun onLinkFieldConfirm(label: String, address: String) {
        val field = linkFieldMutableStateFlow.value ?: return
        var isWritten = false
        noteEditorSession.edit(field.bufferId) { value ->
            // The text it was opened on, else nothing: a sync may have changed it meanwhile
            val written = if (value.text != field.text) null else TextAndSelection(value.text, field.selection).withLinkField(field.edit, label, address)
            isWritten = written != null
            if (written == null) value else TextFieldValue(written.text, written.selection)
        }
        val isUnchanged = field.edit.link != null && label == field.edit.label && address == field.edit.address
        if (isWritten || isUnchanged || editorStateFlow.value.bufferId != field.bufferId) linkFieldMutableStateFlow.value = null
    }

    // « Ajouter une image à côté » of a picture of the pane, until its files are chosen: what writes
    // them beside it
    private var picturesBeside: ((List<String>) -> Boolean)? = null

    // The picture's « Ajouter une image à côté »: the toolbar's file dialog, and the pictures go
    // beside it, in its gallery
    fun joinFilesBeside(write: (embeds: List<String>) -> Boolean) {
        pictureBlockPlace = null
        picturesBeside = write
        triggerJoinFileDialogBox()
    }

    // The pane's + for a picture: the toolbar's file dialog, and the files go at that place
    fun joinFilesAsABlock(place: PanePlace) {
        picturesBeside = null
        pictureBlockPlace = place
        triggerJoinFileDialogBox()
    }

    // « Fichier joint » of the pane's Insérer: the toolbar's picker for any file, with no legend to
    // ask, and the files go at that place
    fun joinAnyFilesAsABlock(place: PanePlace) {
        picturesBeside = null
        pictureBlockPlace = place
        filesLegendMutableStateFlow.value = ""
        emitEditorEvent(EditorEvent.OpenPickerFiles)
    }

    // « Lier une note » of the pane's Insérer: the toolbar's picker, and the line goes at that place
    fun linkNoteAsABlock(place: PanePlace) = openNoteLinkPicker(place)

    fun insertWhiteboardAsABlock(place: PanePlace) = insertNewWhiteboard(place)

    // A note a newer version wrote is left as it is, which is said
    private fun refusesNewerVersion(text: String): Boolean {
        if (!isNoteeOfANewerVersion(text)) return false
        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_toolbar_newer_version))
        return true
    }

    private fun insertWhiteboardAtCursorOrPaneFocus() {
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        val pane = paneFocus()
        saveNewWhiteboard(open) { write ->
            if (pane != null) pane.insertAfter(write) else format(open.bufferId, write)
        }
    }

    private fun insertNewWhiteboard(place: PanePlace) {
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        saveNewWhiteboard(open) { write ->
            if (place.bufferId != open.bufferId || !noteEditorSession.writePaneInsert(place, write)) {
                format(open.bufferId, write)
            }
        }
    }

    private fun saveNewWhiteboard(open: NoteEditorState, insert: (write: (TextAndSelection) -> TextAndSelection) -> Unit) {
        viewModelScope.launch {
            val defaultTitle = getString(Res.string.whiteboard_label)
            val storedName = whiteboardStorageService?.saveBoard(
                noteId = open.noteId,
                draftPlace = open.place,
                openText = open.textFieldValue.text,
                boardTitle = defaultTitle,
                doc = WhiteboardDocument(),
            ) ?: "${randomUUID}.noteeboard"
            insert { it.insertWhiteboard(defaultTitle, storedName) }
        }
    }

    private fun openEmbedWhiteboardPicker(place: PanePlace? = null) {
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        val pane = if (place == null) paneFocus() else null
        viewModelScope.launch {
            val spacesTree = noteRepository.getSpacesTreeFlow().first()
            val candidates = whiteboardPickableNotesOf(spacesTree, excludeNoteId = open.noteId)
            val defaultTitle = getString(Res.string.whiteboard_label)
            whiteboardPickerMutableStateFlow.value = WhiteboardEmbedPickerRequest(
                candidates = candidates,
                onPick = { picked ->
                    whiteboardPickerMutableStateFlow.value = null
                    val title = picked.title.ifBlank { defaultTitle }
                    val write: (TextAndSelection) -> TextAndSelection = { it.insertLinkedWhiteboard(title, picked.noteUuid) }
                    when {
                        place != null && place.bufferId == open.bufferId && noteEditorSession.writePaneInsert(place, write) -> Unit
                        pane != null -> pane.insertAfter(write)
                        else -> format(open.bufferId, write)
                    }
                },
                onDismiss = { whiteboardPickerMutableStateFlow.value = null },
            )
        }
    }

    // « Lier une note »: the notes of this device but the open one, under their folders as in the
    // explorer, those of the Corbeille left out. The note picked is written as one ::note line at
    // the cursor, or at the place the pane chose, one step that Annuler takes back, into the note
    // the click was on
    private fun openNoteLinkPicker(place: PanePlace? = null) {
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        viewModelScope.launch {
            val spacesTree = noteRepository.getSpacesMetadataTreeFlow().first()
            val choices = if (spacesTree.spaces.isEmpty()) {
                noteLinkChoicesOf(noteRepository.getNotesMetadataTreeFlow().first(), open.noteId)
            } else {
                noteLinkChoicesOf(spacesTree, open.noteId)
            }
            val allContainers = if (spacesTree.spaces.isEmpty()) {
                noteRepository.getNotesMetadataTreeFlow().first().containers
            } else {
                spacesTree.spaces.flatMap { it.tree.containers }
            }
            // A locked container is its row, which asks for its password, then the picker again
            val dialogs = getKoin().getOrNull<ContainerDialogs>()
            val picker = NoteLinkPickerState(
                choices,
                lockedContainers = if (dialogs == null) emptyList() else allContainers.filter { it.isLocked }.map { it.container },
                onUnlock = { container -> dialogs?.unlock(container) { openNoteLinkPicker(place) } },
            )
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    topCenterImageVector = ToolbarIconPack.NoteLink,
                    dialogTitleResourceId = Res.string.note_link_picker_title,
                    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                    confirmTextResourceId = Res.string.note_link_picker_confirm,
                    onConfirmation = { picker.chosen()?.let { linkNote(open.bufferId, it, place) } },
                    additionalContent = { NoteLinkPicker(picker) },
                )
            )
        }
    }

    // Writes the ::note line of this note. Its name is one the note does not define yet. At the
    // place the pane chose, with a blank line on each side; if the note moved on since, at the
    // cursor, as from the toolbar
    fun linkNote(bufferId: Long, choice: NoteLinkChoice, place: PanePlace? = null) {
        val write = { selected: TextAndSelection ->
            val values = noteeValuesOf(parseNoteeBlocks(selected.text))
            selected.insertNoteLink(choice.title, choice.uuid, values::defines)
        }
        if (place == null || place.bufferId != bufferId || !noteEditorSession.writePaneInsert(place, write)) format(bufferId, write)
    }

    private fun triggerJoinFileDialogBox() {
        val editBeforeImport = MutableStateFlow(false)
        lateinit var firstStep: NoteeDialogBoxStateItem
        firstStep = NoteeDialogBoxStateItem(
                topCenterImageVector = NoteeIconPack.HardDrive,
                dialogTitleResourceId = Res.string.dialog_box_title_add_files,
                // A desktop's window also takes the files dragged from the Finder or the Explorer
                dialogTextResourceId = if (platformIsDesktop()) Res.string.dialog_box_text_file_supported_or_dropped else Res.string.dialog_box_text_file_supported,
                dismissTextResourceId = null,
                showCloseButton = true,
                maxWidth = 500.dp,
                sideBySideAdditionalButton = true,
                confirmTextResourceId = Res.string.dialog_box_confirm_add_new_files,
                additionalButtonTextResourceId = Res.string.dialog_box_confirm_add_old_files,
                keepsDialogOpenOnConfirm = { editBeforeImport.value },
                onConfirmation = {
                    if (editBeforeImport.value) {
                        requestMediaToEdit(firstStep)
                    } else {
                        emitEditorEvent(EditorEvent.OpenPickerFiles)
                    }
                },
                // What « Ajouter de nouveaux fichiers » gives back, given by the drop instead: the
                // description typed, the place the dialog was opened for, the same refusals. When
                // « Éditer avant l'import » is enabled, a single dropped image/video opens in the editor.
                onFilesDropped = if (platformIsDesktop()) { files ->
                    if (editBeforeImport.value && files.size == 1) {
                        val kind = FileType.fromExtension(files.single().extension)
                        if (kind == FileType.PICTURE || kind == FileType.VIDEO) {
                            openMediaEditorForFile(files.single(), returnStep = firstStep)
                            return@NoteeDialogBoxStateItem
                        }
                    }
                    addNewFilesToJoinInCurrentNote(files)
                } else null,
                dropTextResourceId = Res.string.dialog_box_text_file_drop,
                // « Utiliser d'anciens fichiers »: the gallery, in this dialog's place
                additionalStep = { filesGallery(firstStep) },
                additionalContent = {
                    val isEditEnabled by editBeforeImport.collectAsState()
                    Column(Modifier.fillMaxWidth()) {
                        NoteeOutlinedTextField(
                            textFieldValueMutableStateFlow = filesLegendMutableStateFlow,
                            labelResourceId = Res.string.dialog_box_hint_legend
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(CornerShapeInSize))
                                .toggleable(
                                    value = isEditEnabled,
                                    role = Role.Switch,
                                    onValueChange = { editBeforeImport.value = it },
                                )
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = org.jetbrains.compose.resources.stringResource(Res.string.dialog_box_edit_before_import),
                                style = NoteeStyle().copy(
                                    fontSize = 13.sp,
                                    color = Notee.colors.textDefault,
                                ),
                            )
                            SettingsSwitch(checked = isEditEnabled)
                        }
                    }
                }
            )
        noteeManager.triggerNoteeDialogBox(firstStep)

    }

    // The gallery of the files the notes of this device name already, for the note open now, on its
    // side of the border (docs/design/files-gallery.md). Nothing is read before it shows. Not for a
    // note of a newer Notee, which this app does not write: the first step stays, and says so
    private fun filesGallery(firstStep: NoteeDialogBoxStateItem): NoteeDialogBoxStateItem {
        val open = editorStateFlow.value
        val gallery = noteFiles()?.gallery ?: return firstStep
        if (refusesNewerVersion(open.textFieldValue.text)) return firstStep
        val state = NoteFilesGalleryState(
            load = { gallery.filesFor(open.noteId, open.place, open.textFieldValue.text) },
            legend = filesLegendMutableStateFlow,
            // « Ajouter une image à côté » takes pictures: they show first
            initialFilter = if (picturesBeside != null) GalleryFilter.Pictures else GalleryFilter.All,
            poster = { path, width -> getKoin().getOrNull<VideoPlayer>()?.posterOf(path, width) },
            pdfPreview = { path, width -> getKoin().getOrNull<PdfDocumentRenderer>()?.renderPage(path, 0, width) },
        )
        val media = galleryMediaActions()
        return NoteeDialogBoxStateItem(wholeContent = { steps ->
            NoteFilesGalleryDialog(
                state = state,
                onBack = { steps.show(firstStep) },
                onClose = { steps.show(null) },
                onAdd = { chosen ->
                    val side = state.side
                    if (chosen.isNotEmpty() && side != null) {
                        steps.show(null)
                        joinOldFiles(open.bufferId, open.noteId, open.place, side, chosen)
                    }
                },
                onNewFiles = {
                    steps.show(null)
                    emitEditorEvent(EditorEvent.OpenPickerFiles)
                },
                onFilesDropped = if (platformIsDesktop()) { files ->
                    steps.show(null)
                    addNewFilesToJoinInCurrentNote(files)
                } else null,
                media = media,
            )
        })
    }

    private fun requestMediaToEdit(firstStep: NoteeDialogBoxStateItem) {
        if (isLocked()) return
        val open = editorStateFlow.value
        if (refusesNewerVersion(open.textFieldValue.text)) return
        mediaEditReturnStep = firstStep
        emitEditorEvent(EditorEvent.OpenPickerMediaToEdit)
    }

    private fun onSelectedMediaToEdit(file: PlatformFile?) {
        if (isLocked() || file == null) return
        val kind = FileType.fromExtension(file.extension)
        if (kind != FileType.PICTURE && kind != FileType.VIDEO) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_editor_unsupported))
            return
        }
        val returnStep = mediaEditReturnStep
        mediaEditReturnStep = null
        noteeManager.triggerNoteeDialogBox(mediaEditorStep(returnStep, file))
    }

    internal fun openMediaEditorForFile(file: PlatformFile, returnStep: NoteeDialogBoxStateItem? = null) {
        if (isLocked()) return
        val kind = FileType.fromExtension(file.extension)
        if (kind != FileType.PICTURE && kind != FileType.VIDEO) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_editor_unsupported))
            return
        }
        noteeManager.triggerNoteeDialogBox(mediaEditorStep(returnStep, file))
    }

    private fun mediaEditorStep(
        returnStep: NoteeDialogBoxStateItem?,
        file: PlatformFile,
    ): NoteeDialogBoxStateItem {
        val open = editorStateFlow.value
        val bufferId = open.bufferId
        val noteId = open.noteId
        val place = open.place
        val engine = getKoin().getOrNull<MediaEditorEngine>() ?: return returnStep ?: NoteeDialogBoxStateItem()
        val videoPlayer = getKoin().getOrNull<VideoPlayer>()
        val vaultState = getKoin().getOrNull<ContainerVault>()?.state

        return NoteeDialogBoxStateItem(wholeContent = { steps ->
            MediaEditorDialog(
                file = file,
                engine = engine,
                videoPlayer = videoPlayer,
                storage = fileStorageManager,
                legend = filesLegendMutableStateFlow,
                vaultState = vaultState,
                onBack = {
                    if (returnStep != null) steps.show(returnStep) else steps.show(null)
                },
                onClose = { steps.show(null) },
                onConfirmImage = { edited ->
                    if (!isLocked()) {
                        val currentText = editorStateFlow.value.textFieldValue.text
                        val legendText = filesLegendMutableStateFlow.value
                        val batch = noteFiles()?.batch(noteId, place, currentText, legendText)
                        val stored = storeAttachment(
                            batch = batch,
                            noteId = noteId,
                            place = place,
                            name = edited.fileName,
                            extension = edited.extension,
                            bytes = edited.bytes,
                        )
                        writeJoinedFiles(bufferId, listOf(stored))
                        filesLegendMutableStateFlow.value = ""
                    }
                    steps.show(null)
                },
                onConfirmVideo = { exportedTempPath, originalFile, editedName ->
                    if (exportedTempPath == null) {
                        steps.show(null)
                        addNewFilesToJoinInCurrentNote(listOf(originalFile))
                    } else {
                        try {
                            if (!isLocked()) {
                                val currentText = editorStateFlow.value.textFieldValue.text
                                val legendText = filesLegendMutableStateFlow.value
                                val batch = noteFiles()?.batch(noteId, place, currentText, legendText)
                                val ext = editedName.substringAfterLast('.', "mp4").lowercase()
                                val stored = if (batch != null) {
                                    batch.storeLocalFile(editedName, ext, exportedTempPath)
                                } else {
                                    val bytes = fileStorageManager.readFile(exportedTempPath) ?: ByteArray(0)
                                    storeAttachment(null, noteId, place, editedName, ext, bytes)
                                }
                                writeJoinedFiles(bufferId, listOf(stored))
                                filesLegendMutableStateFlow.value = ""
                            }
                        } finally {
                            runCatching { fileStorageManager.deleteFile(exportedTempPath) }
                        }
                        steps.show(null)
                    }
                },
            )
        })
    }

    // « Fichiers »: the gallery opened as a library, by its own entry and not through « Joindre des
    // fichiers » (docs/design/files-gallery.md, « The library »). Every file the live notes name, the
    // plain ones and those of the encrypted containers open now; nothing is read before it shows.
    // With a note open that this app writes, the files chosen on its side of the border go into it
    // as the picker's do, at the cursor; with none, the library only shows and leads to the notes
    private suspend fun importStandaloneFilesToLibrary(files: List<PlatformFile>): Int =
        importStandaloneFilesWithNames(files).size

    private suspend fun importStandaloneFilesWithNames(files: List<PlatformFile>): List<StoredAttachment> {
        if (isLocked() || files.isEmpty()) return emptyList()
        val filesService = noteFiles() ?: return emptyList()
        val imported = mutableListOf<StoredAttachment>()
        var failedAny = false
        withContext(IoDispatcher) {
            for (file in files) {
                if (isLocked()) break
                try {
                    val size = if (file.supportsStreams()) runCatching { file.getSize() }.getOrNull() else null
                    val stored = if (size != null && size >= STREAM_ATTACHMENT_THRESHOLD_BYTES) {
                        filesService.importStandaloneStream(file.name, file.extension, size, file::getStream)
                    } else {
                        filesService.importStandaloneFile(file.name, file.extension, file.readBytes())
                    }
                    imported += stored
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    AppDiagnostics.recordError(
                        tag = "attach",
                        event = "standalone_import_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(file.name)} size=${runCatching { file.getSize() }.getOrNull()}",
                        throwable = e,
                        reportToTelemetry = true,
                    )
                    failedAny = true
                }
            }
        }
        if (failedAny) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_join_file_failed))
        }
        if (imported.isNotEmpty()) {
            val msg = getPluralString(Res.plurals.snackbar_gallery_files_imported, imported.size, imported.size)
            noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
        }
        return imported
    }

    suspend fun importStandaloneComics(): Int {
        if (isLocked()) return 0
        val picker = getKoin().getOrNull<FilePicker>()
        val picked = if (picker != null) {
            picker.pickFiles(emptyList())
        } else {
            FileKit.pickFile(type = PickerType.File(emptyList()), mode = PickerMode.Multiple()) ?: emptyList()
        }
        val imported = importStandaloneFilesWithNames(picked)
        if (imported.isNotEmpty()) {
            val comicRepo = getKoin().getOrNull<ComicStateRepository>()
            if (comicRepo != null) {
                for (att in imported) {
                    val originalTitle = att.originalName
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                        .substringBeforeLast('.')
                        .trim()
                        .takeIf { it.isNotEmpty() }
                    val prev = comicRepo.states.value[att.storedName]
                    if (originalTitle != null && prev?.titleOverride.isNullOrBlank()) {
                        comicRepo.updateMetadataOverrides(
                            storedName = att.storedName,
                            titleOverride = originalTitle,
                            seriesOverride = prev?.seriesOverride,
                            issueNumberOverride = prev?.issueNumberOverride,
                            readingDirectionOverride = prev?.readingDirectionOverride,
                            sealedContainerUuid = null,
                        )
                    }
                    if (att.storedName.endsWith(".pdf", ignoreCase = true)) {
                        comicRepo.setPdfInComicLibrary(
                            storedName = att.storedName,
                            included = true,
                            sealedContainerUuid = null,
                        )
                    }
                }
            }
        }
        return imported.size
    }

    fun openFilesLibrary() {
        if (isFilesLibraryShown || isLocked()) return
        val gallery = noteFiles()?.gallery ?: return
        val libraryPanePlace = paneFocus()?.captureInsertionTarget()?.toPanePlace()
        val open = editorStateFlow.value
        val text = open.textFieldValue.text
        val takesFiles = open.noteId != null && !isNoteeOfANewerVersion(text)
        var close: () -> Unit = {}
        val directService = lanDirectTransferService
        val emailComposer = getKoin().getOrNull<EmailComposer>()
        val vault = getKoin().getOrNull<ContainerVault>()
        val driveSync = getKoin().getOrNull<DriveSync>()
        val filesService = noteFiles()
        val library = GalleryLibrary(
            onGoToNote = { note ->
                close()
                viewModelScope.launch { if (!isLocked()) noteRepository.openNoteAcrossSpaces(note.id) }
            },
            lanPeers = directService?.availablePeersFlow ?: MutableStateFlow(emptyList()),
            onEmailFiles = emailComposer?.let { composer ->
                { files ->
                    viewModelScope.launch {
                        val outgoing = mutableListOf<EmailAttachment>()
                        var missingAny = false
                        var hasSealed = false
                        withContext(IoDispatcher) {
                            for (file in files) {
                                if (file.isSealed) hasSealed = true
                                val bytes = if (file.isSealed) {
                                    vault?.openPicture(file.path)
                                } else if (fileStorageManager.fileExists(file.path)) {
                                    fileStorageManager.readFile(file.path)
                                } else null
                                if (bytes == null) {
                                    missingAny = true
                                    continue
                                }
                                val displayName = sanitizeEmailFileName(sharedNameOf(file))
                                outgoing += EmailAttachment(
                                    fileName = displayName,
                                    mimeType = mimeTypeForFileName(displayName),
                                    bytes = bytes,
                                )
                            }
                        }
                        if (outgoing.isEmpty()) {
                            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                            return@launch
                        }
                        val subject = if (outgoing.size == 1) outgoing[0].fileName.substringBeforeLast('.') else "Noteelus"
                        when (composer.compose(EmailDraft(subject = subject, attachments = outgoing))) {
                            is EmailComposeResult.Opened -> {
                                val parts = mutableListOf<String>()
                                if (missingAny) parts += getString(Res.string.snackbar_email_attachment_missing)
                                if (hasSealed) parts += getString(Res.string.export_not_encrypted)
                                if (parts.isNotEmpty()) {
                                    noteeManager.triggerNoteeSnackBar(NativeText.StringText(parts.joinToString(". ")))
                                }
                            }
                            is EmailComposeResult.NoEmailClient -> {
                                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_no_client))
                            }
                            is EmailComposeResult.Failed -> {
                                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
                            }
                        }
                    }
                }
            },
            onSendFilesToLanPeer = directService?.let { service ->
                { files, peer ->
                    val sources = getKoin().getOrNull<StoredFileSources>()
                    val outgoing = files.map { file ->
                        LanDirectOutgoingFile(displayName = sharedNameOf(file), storedName = file.storedName) {
                            sources?.openIn(file.containerUuid, file.storedName, file.path)
                        }
                    }
                    service.sendFiles(peer, outgoing)
                }
            },
            onSendDiskFileToLanPeer = directService?.let { service ->
                { peer ->
                    if (lanDiskSendJob?.isActive != true) {
                        lanDiskSendJob = viewModelScope.launch {
                            val outgoing = pickDiskFilesForLanSend(getKoin().getOrNull<FilePicker>())
                            if (outgoing.isNotEmpty()) {
                                service.sendFiles(peer, outgoing)
                            }
                        }
                    }
                }
            },
            linkShare = linkShareOfTheLibrary(),
            onImportFiles = {
                val picker = getKoin().getOrNull<FilePicker>()
                val picked = if (picker != null) {
                    picker.pickFiles(emptyList())
                } else {
                    FileKit.pickFile(type = PickerType.File(emptyList()), mode = PickerMode.Multiple()) ?: emptyList()
                }
                importStandaloneFilesToLibrary(picked)
            },
            onImportDroppedFiles = if (platformIsDesktop()) { dropped ->
                importStandaloneFilesToLibrary(dropped)
            } else null,
            onDeleteStandalone = { targets ->
                val openTextNow = editorStateFlow.value.textFieldValue.text
                val driveConnected = driveSync != null && driveSync.state.value !is DriveSyncState.Off
                var deletedCount = 0
                withContext(IoDispatcher) {
                    for (file in targets) {
                        if (!file.canDeleteStandalone) continue
                        val remoteIds = (file.driveFileIds + file.residualPlainDriveFileIds).distinct()
                        val markGoneOffline = !driveConnected && (remoteIds.isNotEmpty() || file.isLocal)
                        val deleted = filesService?.deleteStandaloneLibraryFile(
                            storedName = file.storedName,
                            openNoteText = openTextNow,
                            markGoneForDrive = markGoneOffline,
                        ) == true
                        if (!deleted) continue
                        val trashedRemote = if (driveConnected && remoteIds.isNotEmpty()) {
                            driveSync.trashRemoteFiles(file.driveAccountKey, remoteIds)
                        } else {
                            0
                        }
                        if (driveConnected && remoteIds.isNotEmpty() && trashedRemote == 0) {
                            runCatching { fileStorageManager.markFilesGone(listOf(file.storedName)) }
                        }
                        deletedCount++
                    }
                }
                if (deletedCount > 0) {
                    val msg = getPluralString(Res.plurals.snackbar_gallery_standalone_deleted, deletedCount, deletedCount)
                    noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
                } else {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_gallery_cleanup_nothing))
                }
                deletedCount
            },
            onDeleteRemnants = { targets ->
                val openTextNow = editorStateFlow.value.textFieldValue.text
                val driveConnected = driveSync != null && driveSync.state.value !is DriveSyncState.Off
                var deletedCount = 0
                withContext(IoDispatcher) {
                    for (file in targets) {
                        if (!file.canDeleteRemnant) continue
                        val remoteIds = (file.driveFileIds + file.residualPlainDriveFileIds).distinct()
                        val markGoneOffline = !driveConnected && (remoteIds.isNotEmpty() || file.isLocal)
                        // Always verify & remove locally first so Drive copies are NEVER trashed
                        // if a live/trashed note, open editor, conflict, or encrypted border holds the file.
                        val verifiedAndCleanedLocal = if (file.isSealed) {
                            val cUuid = file.containerUuid
                            val fUuid = uuidPartOf(file.storedName)
                            if (cUuid != null && fUuid != null && vault != null) {
                                vault.deleteLocalSealedRemnant(
                                    containerUuid = cUuid,
                                    fileUuid = fUuid,
                                    openNoteText = openTextNow,
                                    markGoneForDrive = markGoneOffline,
                                )
                            } else false
                        } else {
                            filesService?.deleteLocalPlainRemnant(
                                storedName = file.storedName,
                                openNoteText = openTextNow,
                                markGoneForDrive = markGoneOffline,
                            ) == true
                        }
                        if (!verifiedAndCleanedLocal) continue
                        val trashedRemote = if (driveConnected && remoteIds.isNotEmpty()) {
                            driveSync.trashRemoteFiles(file.driveAccountKey, remoteIds)
                        } else {
                            0
                        }
                        if (driveConnected && remoteIds.isNotEmpty() && trashedRemote == 0) {
                            // Best-effort offline fallback if Drive trash failed mid-request
                            if (file.isSealed) {
                                val cUuid = file.containerUuid
                                val fUuid = uuidPartOf(file.storedName)
                                if (cUuid != null && fUuid != null) {
                                    runCatching { vault?.sealedFiles?.markGone(cUuid, listOf(fUuid)) }
                                }
                            } else {
                                runCatching { fileStorageManager.markFilesGone(listOf(file.storedName)) }
                            }
                        }
                        if (file.isLocal || trashedRemote > 0 || !driveConnected) deletedCount++
                    }
                }
                if (deletedCount > 0) {
                    val msg = getPluralString(Res.plurals.snackbar_gallery_remnants_deleted, deletedCount, deletedCount)
                    noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
                } else {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_gallery_cleanup_nothing))
                }
                deletedCount
            },
            onCleanDriveDuplicates = driveSync?.let { sync ->
                { targets ->
                    var totalTrashed = 0
                    var repairedAny = false
                    withContext(IoDispatcher) {
                        for (file in targets) {
                            if (!file.canCleanDriveDuplicates) continue
                            val res = sync.cleanAttachmentDuplicates(
                                storedName = file.storedName,
                                sealedContainerUuid = file.containerUuid,
                                accountKey = file.driveAccountKey,
                            )
                            totalTrashed += res.trashedCount
                            if (res.repairedLocal) repairedAny = true
                        }
                    }
                    if (totalTrashed > 0) {
                        val msg = getPluralString(Res.plurals.snackbar_gallery_duplicates_cleaned, totalTrashed, totalTrashed)
                        noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
                    } else if (!repairedAny) {
                        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_gallery_cleanup_nothing))
                    }
                    totalTrashed
                }
            },
        )
        val state = NoteFilesGalleryState(
            load = {
                if (takesFiles) library.openNote = GalleryLibrary.OpenNote(gallery.containerOf(open.noteId, open.place)?.uuid)
                gallery.library(open.noteId, open.place, text)
            },
            legend = MutableStateFlow(""),
            poster = { path, width -> getKoin().getOrNull<VideoPlayer>()?.posterOf(path, width) },
            pdfPreview = { path, width -> getKoin().getOrNull<PdfDocumentRenderer>()?.renderPage(path, 0, width) },
        )
        val media = galleryMediaActions()
        noteeManager.triggerNoteeDialogBox(NoteeDialogBoxStateItem(wholeContent = { steps ->
            close = { steps.show(null) }
            NoteFilesLibraryDialog(
                state = state,
                library = library,
                vaultState = getKoin().getOrNull<ContainerVault>()?.state,
                onShown = { isFilesLibraryShown = it },
                onClose = { steps.show(null) },
                onAdd = { chosen ->
                    val side = state.side
                    if (chosen.isNotEmpty() && side != null) {
                        steps.show(null)
                        // At the cursor: nothing of an earlier « Ajouter une image à côté » is left to place them
                        picturesBeside = null
                        pictureBlockPlace = libraryPanePlace
                        joinOldFiles(open.bufferId, open.noteId, open.place, side, chosen, typedLegend = "")
                    }
                },
                onNewFiles = {
                    steps.show(null)
                    picturesBeside = null
                    pictureBlockPlace = libraryPanePlace
                    triggerJoinFileDialogBox()
                },
                media = media,
            )
        }))
    }

    // The name a file of the library leaves with: its own, else the words written for it
    private fun sharedNameOf(file: GalleryFile): String {
        val ext = file.extension.ifBlank { file.storedName.substringAfterLast('.', "bin") }
        val rawBase = file.name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: file.caption?.takeIf { it.isNotBlank() }
            ?: file.storedName.substringBeforeLast('.')
        return if (rawBase.endsWith(".$ext", ignoreCase = true)) rawBase else "$rawBase.$ext"
    }

    private fun linkShareOfTheLibrary(): GalleryLinkShare? {
        val webShare = getKoin().getOrNull<LanWebShare>()?.takeIf { it.isSupported } ?: return null
        val sources = getKoin().getOrNull<StoredFileSources>() ?: return null
        return GalleryLinkShare(
            webShare = webShare,
            contentOf = { files ->
                LanWebShareContent(
                    title = null,
                    files = files.mapNotNull { file ->
                        lanSharedFileOf(sharedNameOf(file)) { sources.openIn(file.containerUuid, file.storedName, file.path) }
                    },
                    isFromEncrypted = files.any { it.isSealed },
                )
            },
            pickFromDisk = {
                val picked = pickDiskFiles(getKoin().getOrNull<FilePicker>())
                if (picked.isEmpty()) null else LanWebShareContent(
                    title = null,
                    files = picked.mapNotNull { file -> lanSharedFileOf(file.name) { file.openRandomAccess() } },
                    isFromEncrypted = false,
                )
            },
        )
    }

    private fun galleryMediaActions(): GalleryMediaActions? {
        val koin = getKoin()
        val opener = koin.getOrNull<FileOpener>() ?: return null
        val soundPlayer = koin.getOrNull<SoundPlayer>() ?: return null
        val videoPlayer = koin.getOrNull<VideoPlayer>() ?: return null
        val pdfRenderer = koin.getOrNull<PdfDocumentRenderer>() ?: UnsupportedPdfDocumentRenderer
        val comicOpener = koin.getOrNull<ComicBookOpener>() ?: UnsupportedComicBookOpener
        val comicStateRepository = koin.getOrNull<ComicStateRepository>()
        val comicPrefs = koin.getOrNull<com.melanoxy.noteelus.core.common.DeviceSettings>()?.let { ComicReaderPreferences(it) }
        val actions = AttachmentActions(
            scope = viewModelScope,
            storage = { fileStorageManager },
            opener = { opener },
            player = { soundPlayer },
            videos = { videoPlayer },
            say = { noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(it)) },
            vault = { koin.getOrNull<ContainerVault>() },
            pdfRenderer = { pdfRenderer },
            comicOpener = { comicOpener },
        )
        return GalleryMediaActions(
            playback = actions.playback,
            audio = actions.audio,
            playsVideoItself = { name -> videoPlayer.playsItself(name) },
            playsSoundItself = { name -> soundPlayer.playsItself(name) },
            posterOf = { file, width -> actions.posterOf(file, width) },
            waveformOf = { file -> actions.waveformOf(file) },
            onPlayOrPause = actions::playOrPause,
            onSeek = actions::seek,
            onVolumeChange = actions::setVolume,
            onToggleMute = actions::toggleMute,
            onToggleLoop = actions::toggleLoop,
            onPauseIfPlaying = actions::pauseIfPlaying,
            onFullWindow = actions::openFullWindow,
            onOpenFile = actions::open,
            onStop = actions::stop,
            viewsPdfItself = actions.viewsPdfItself(),
            pdfInfoOf = actions::pdfInfoOf,
            pdfPageOf = actions::pdfPageOf,
            viewsComicItself = actions.viewsComicItself(),
            comicOpener = comicOpener,
            comicStateRepository = comicStateRepository,
            comicReaderPreferences = comicPrefs,
            openComicSession = { galleryFile, onDownloadProgress ->
                val driveSync = koin.getOrNull<com.melanoxy.noteelus.data.drive.DriveSync>()
                val vault = koin.getOrNull<ContainerVault>()
                com.melanoxy.noteelus.data.drive.openDriveAwareComicSession(
                    localPath = galleryFile.path,
                    storedName = galleryFile.storedName,
                    sealedContainerUuid = null,
                    isOnlineOnly = galleryFile.isOnlineOnly,
                    comicOpener = comicOpener,
                    driveSync = driveSync,
                    storage = fileStorageManager,
                    vault = vault,
                    onDownloadProgress = onDownloadProgress,
                )
            },
        )
    }

    // The files chosen in the gallery, written as the picker writes its own, in one step, at the
    // place the dialog was opened for, with no copy: each line names the file that is there. Its
    // legend is the description typed, else the file's own (the name it was added with, or the
    // legend a line gives it already). Nothing when the note crossed the border or its container
    // locked meanwhile; a file gone meanwhile is left out and said
    // typedLegend: the library's, which has no description field (each file keeps its own words);
    // null for the picker's, whose field is read and emptied
    private fun joinOldFiles(bufferId: Long, noteId: Long?, place: NotePlace?, side: GallerySide, chosen: List<GalleryFile>, typedLegend: String? = null) {
        val gallery = noteFiles()?.gallery ?: return
        if (isLocked()) return
        val legend = typedLegend ?: filesLegendMutableStateFlow.value.trim()
        viewModelScope.launch {
            val taken = gallery.take(side, noteId, place, chosen)
            if (taken == null || taken.size < chosen.size) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_join_file_failed))
            }
            if (taken.isNullOrEmpty() || isLocked() || editorStateFlow.value.bufferId != bufferId) return@launch
            writeJoinedFiles(bufferId, taken.map { StoredAttachment(it.storedName, it.name ?: it.storedName, label = legend.ifEmpty { it.label }) })
            if (typedLegend == null) filesLegendMutableStateFlow.value = ""
        }
    }

    fun onKeyShortcutPressed(keyShortcut: KeyShortcut) {
        when (keyShortcut) {
            KeyShortcut.FIND -> toggleSearchBarForEditor()
            // A desktop's window takes it first; an iPad's keyboard reaches it here
            KeyShortcut.FILES -> openFilesLibrary()
            KeyShortcut.AGENDA -> Unit
            KeyShortcut.NOTES_MAP -> Unit
            KeyShortcut.COMIC_LIBRARY -> Unit
            KeyShortcut.REPLACE -> toggleSearchBarForEditor()
            KeyShortcut.UNDO -> noteEditorSession.undo(editorStateFlow.value.bufferId)
            KeyShortcut.REDO -> noteEditorSession.redo(editorStateFlow.value.bufferId)
            KeyShortcut.BOLD -> onToolbarItemAction(ToolbarItemAction.OnBoldButtonClicked)
            KeyShortcut.ITALIC -> onToolbarItemAction(ToolbarItemAction.OnItalicButtonClicked)
            KeyShortcut.UNDERLINE -> onToolbarItemAction(ToolbarItemAction.OnUnderlineButtonClicked)
            KeyShortcut.LINK -> onToolbarItemAction(ToolbarItemAction.OnLinkButtonClicked)
            // The window of a desktop takes them first; an iPad's keyboard reaches them here
            KeyShortcut.NAVIGATE_BACK -> viewModelScope.launch { noteEditorSession.navigateBack() }
            KeyShortcut.NAVIGATE_FORWARD -> viewModelScope.launch { noteEditorSession.navigateForward() }
        }
    }
}

// The hints of one text of the editor, for the buffer it was in
private class HintsOfAText(val bufferId: Long, val text: String, val hints: List<NoteeEditorHint>)

// What the editor says for each kind of hint
private fun hintTextOf(kind: NoteeEditorHintKind): StringResource = when (kind) {
    NoteeEditorHintKind.CellCounts -> Res.string.editor_hint_table_cell_counts
    NoteeEditorHintKind.RowAfterBlankLine -> Res.string.editor_hint_table_row_after_blank_line
    NoteeEditorHintKind.CaptionAfterBlankLine -> Res.string.editor_hint_table_caption_after_blank_line
    NoteeEditorHintKind.NumberForAColumn -> Res.string.editor_hint_table_number_for_a_column
    NoteeEditorHintKind.DollarInAnApi -> Res.string.editor_hint_api_dollar
}
