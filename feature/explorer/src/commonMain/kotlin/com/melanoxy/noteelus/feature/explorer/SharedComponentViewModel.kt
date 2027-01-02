package com.melanoxy.noteelus.feature.explorer

import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.feature.shell.space.LanWebShareDialog
import com.melanoxy.noteelus.feature.shell.space.LanWebShareContent
import com.melanoxy.noteelus.data.lan.lanSharedFileOf
import com.melanoxy.noteelus.data.lan.StoredFileSources
import com.melanoxy.noteelus.data.lan.LanSharedFile
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.feature.editor.items.noteExport.EmailNoteAttachmentItem
import com.melanoxy.noteelus.feature.editor.items.noteExport.EmailNoteDialogState
import com.melanoxy.noteelus.feature.editor.items.noteExport.NoteExportDialogState
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import com.melanoxy.noteelus.data.notes.services.AutoBackup
import com.melanoxy.noteelus.core.database.model.TRASH_AUTO_EMPTY_DAYS
import kotlinx.coroutines.flow.filter
import kotlin.time.Duration.Companion.days
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.noteCountsOf
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.NoteCounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.drive.AddCollaboratorOutcome
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.melanoxy.noteelus.data.drive.AttachmentTransfer
import com.melanoxy.noteelus.data.drive.ConnectSharedOutcome
import com.melanoxy.noteelus.data.drive.DriveAttachmentInfo
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.ShareOperationProgress
import com.melanoxy.noteelus.data.drive.SharePublicOutcome
import com.melanoxy.noteelus.data.drive.SharedDriveService
import com.melanoxy.noteelus.data.drive.SharedWithMeTree
import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.data.lan.LanDirectTransferEvent
import com.melanoxy.noteelus.data.lan.LanDirectTransferService
import com.melanoxy.noteelus.data.lan.LanIncomingDirectOffer
import com.melanoxy.noteelus.data.lan.LanInvitePrompt
import com.melanoxy.noteelus.data.lan.LanJoinResult
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanRoomAnnouncement
import com.melanoxy.noteelus.data.lan.LanRoomAuthRequired
import com.melanoxy.noteelus.data.lan.LanRoomStatus
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_ACCOUNT_SENTINEL
import com.melanoxy.noteelus.core.database.entities.space.SHARED_WITH_ME_SPACE_UUID
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LanWifi
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_CONTAINER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_FOLDER
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_KIND_NOTE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_READ_WRITE
import com.melanoxy.noteelus.core.database.entities.drive.SHARED_MODE_UNIVERSAL
import com.melanoxy.noteelus.core.database.entities.drive.SharedOutEntity
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Link
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.LinkPlus
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.note.mediaStorageMode
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.BrowserOpener
import com.melanoxy.noteelus.core.filekit.FilePicker
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.InstalledBrowser
import com.melanoxy.noteelus.core.platform.LinkBrowserPreferences
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.platform.EmailAttachment
import com.melanoxy.noteelus.core.platform.EmailComposeResult
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.EmailDraft
import com.melanoxy.noteelus.core.platform.EmailNoteOptions
import com.melanoxy.noteelus.core.platform.EmailPreferences
import com.melanoxy.noteelus.core.platform.NoOpBrowserOpener
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.mimeTypeForFileName
import com.melanoxy.noteelus.core.platform.noteToEmailHtml
import com.melanoxy.noteelus.core.platform.noteToEmailPlainText
import com.melanoxy.noteelus.core.platform.sanitizeEmailFileName
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.notee.formatNoteeBoardFence
import com.melanoxy.noteelus.core.common.randomUUID
import com.melanoxy.noteelus.core.resources.whiteboard_untitled
import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.core.notee.noteeMapEmbedsIn
import com.melanoxy.noteelus.core.notee.noteeTableEmbedsIn
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.data.search.DeepSearchCorpus
import com.melanoxy.noteelus.data.search.DeepSearchCorpusCache
import com.melanoxy.noteelus.data.search.GatedDeepSearchCorpusFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import com.melanoxy.noteelus.core.resources.shared_with_me_title
import com.melanoxy.noteelus.feature.editor.items.noteDetails.NoteAttachmentLocalStatus
import com.melanoxy.noteelus.feature.editor.items.noteDetails.NoteDetailsAttachmentItem
import com.melanoxy.noteelus.feature.editor.items.noteDetails.NoteDetailsUiState
import com.melanoxy.noteelus.feature.editor.items.noteDetails.NoteDetailsVersionItem
import com.melanoxy.noteelus.feature.shell.noteIconPicker.NoteIconPickerUiState
import com.melanoxy.noteelus.core.resources.note_version_restored
import com.melanoxy.noteelus.core.resources.snackbar_media_download_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_downloaded_local
import com.melanoxy.noteelus.core.resources.snackbar_media_export_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_export_saved
import com.melanoxy.noteelus.core.resources.snackbar_media_free_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_freed_local
import com.melanoxy.noteelus.core.resources.snackbar_email_attachment_missing
import com.melanoxy.noteelus.core.resources.snackbar_email_failed
import com.melanoxy.noteelus.core.resources.snackbar_email_no_client
import com.melanoxy.noteelus.core.database.model.DEFAULT_SPLIT_POSITION
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.core.platform.fileNameFor
import com.melanoxy.noteelus.core.platform.noteTextOf
import com.melanoxy.noteelus.data.notes.services.exportFileBaseName
import com.melanoxy.noteelus.core.platform.noteTitleFor
import com.melanoxy.noteelus.data.notes.services.zipEntriesOfContainerWithMedia
import com.melanoxy.noteelus.data.notes.services.zipEntriesOfFolderWithMedia
import com.melanoxy.noteelus.data.notes.services.zipEntriesOfNoteWithMedia
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.feature.pane.ExportTheme
import com.melanoxy.noteelus.feature.pane.NoteExportFormat
import com.melanoxy.noteelus.feature.pane.NoteExportOptions
import com.melanoxy.noteelus.feature.pane.NoteExportPreferences
import com.melanoxy.noteelus.feature.pane.NoteRaster
import com.melanoxy.noteelus.feature.pane.NoteSnapshotter
import com.melanoxy.noteelus.feature.pane.PageRangeResult
import com.melanoxy.noteelus.feature.pane.bandsFor
import com.melanoxy.noteelus.feature.pane.captureSignature
import com.melanoxy.noteelus.feature.pane.jpegOfNote
import com.melanoxy.noteelus.feature.pane.parsePageRange
import com.melanoxy.noteelus.feature.pane.toPdfPageSpec
import com.melanoxy.noteelus.core.designsystem.theme.darkNoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorState
import kotlinx.coroutines.delay
import com.melanoxy.noteelus.core.resources.snackbar_all_notes_exported
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerClipboard
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDrop
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerEvent
import com.melanoxy.noteelus.feature.shell.explorer.FolderElement
import com.melanoxy.noteelus.feature.shell.explorer.ContainerElement
import com.melanoxy.noteelus.feature.shell.explorer.ContainerNameAndColorFields
import com.melanoxy.noteelus.feature.shell.explorer.containerKey
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.SealedFolderSource
import com.melanoxy.noteelus.data.notes.vault.SealedImportOutcome
import com.melanoxy.noteelus.data.notes.vault.SealedImportRefusal
import com.melanoxy.noteelus.data.notes.vault.contents
import com.melanoxy.noteelus.data.notes.services.SpacesZipManifest
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipProblem
import com.melanoxy.noteelus.core.platform.ZipProblemKind
import com.melanoxy.noteelus.feature.shell.actionBar.EncryptionAction
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.core.resources.delete_locked_text
import com.melanoxy.noteelus.core.resources.delete_locked_title
import kotlinx.coroutines.flow.update
import com.melanoxy.noteelus.feature.shell.explorer.folderKey
import com.melanoxy.noteelus.feature.shell.explorer.noteKey
import com.melanoxy.noteelus.feature.shell.explorer.folderLevel
import com.melanoxy.noteelus.feature.shell.explorer.notePlace
import com.melanoxy.noteelus.feature.shell.explorer.explorerElementsOf
import com.melanoxy.noteelus.feature.shell.explorer.canTakeAll
import com.melanoxy.noteelus.feature.shell.explorer.explorerRowsCountOf
import com.melanoxy.noteelus.feature.shell.explorer.moveExplorerRows
import com.melanoxy.noteelus.feature.shell.explorer.explorerRowsPaste
import com.melanoxy.noteelus.feature.shell.vault.ExitQuestion
import com.melanoxy.noteelus.data.notes.vault.ExitPass
import com.melanoxy.noteelus.data.notes.vault.VaultState
import com.melanoxy.noteelus.feature.keychain.KeychainUiTrigger
import com.melanoxy.noteelus.core.resources.keychain_export_blocked
import com.melanoxy.noteelus.core.database.model.BorderCrossing
import com.melanoxy.noteelus.core.database.model.RowsPaste
import com.melanoxy.noteelus.feature.shell.explorer.selectedRowsOf
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_rows
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_rows_notes
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_rows_holding
import com.melanoxy.noteelus.core.resources.snackbar_explorer_move_refused
import com.melanoxy.noteelus.feature.shell.explorer.keysFromTheRoot
import com.melanoxy.noteelus.feature.shell.explorer.noteElement
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BoxPlus
import com.melanoxy.noteelus.core.resources.explorer_tool_new_container
import com.melanoxy.noteelus.core.resources.dialog_box_title_create_new_container
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_container
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_empty_container
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_container
import com.melanoxy.noteelus.core.resources.dialog_box_text_as_it_is
import com.melanoxy.noteelus.core.common.getPluralString
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.localai.LocalTranslatorDialog
import com.melanoxy.noteelus.core.resources.local_ai_saved_as_note
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.shell.actionBar.ActionPanelSlot
import com.melanoxy.noteelus.feature.shell.actionBar.ActionStateItem
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.designsystem.toolbar.ToolbarItem
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneEvent
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.TwoPaneLayoutUiState
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ArrowMoveUp
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDownload
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileSymlink
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypeJpg
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.data.agenda.AgendaMobileMode
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.feature.shell.actionBar.AgendaEntrySign
import com.melanoxy.noteelus.feature.shell.actionBar.FilesEntrySign
import com.melanoxy.noteelus.feature.shell.actionBar.ComicLibraryEntrySign
import com.melanoxy.noteelus.feature.shell.actionBar.NotesMapEntrySign
import com.melanoxy.noteelus.core.resources.action_item_agenda
import com.melanoxy.noteelus.core.resources.action_item_agenda_short
import com.melanoxy.noteelus.core.resources.action_item_comic_library
import com.melanoxy.noteelus.core.resources.action_item_comic_library_short
import com.melanoxy.noteelus.core.resources.action_item_notes_map
import com.melanoxy.noteelus.core.resources.action_item_notes_map_short
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.database.model.MoveDirection
import com.melanoxy.noteelus.core.database.model.PasteOutcome
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Focus2
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Selector
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectorInverted
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Share
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.theme.SteelBlueColor
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CancellationException
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_bookmark_note
import com.melanoxy.noteelus.core.resources.action_item_bookmark_note_short
import com.melanoxy.noteelus.core.resources.snackbar_open_note_to_bookmark
import com.melanoxy.noteelus.core.resources.action_item_download_folder
import com.melanoxy.noteelus.core.resources.action_item_download_folder_short
import com.melanoxy.noteelus.core.resources.action_item_download_note
import com.melanoxy.noteelus.core.resources.action_item_download_note_short
import com.melanoxy.noteelus.core.resources.action_item_export_note_as_image
import com.melanoxy.noteelus.core.resources.action_item_export_note_as_image_short
import com.melanoxy.noteelus.core.resources.action_item_export_note_as_pdf
import com.melanoxy.noteelus.core.resources.action_item_export_note_as_pdf_short
import com.melanoxy.noteelus.core.resources.action_item_import_note
import com.melanoxy.noteelus.core.resources.action_item_import_note_short
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.core.resources.action_item_new_note_short
import com.melanoxy.noteelus.core.resources.action_item_share_note
import com.melanoxy.noteelus.core.resources.action_item_share_note_short
import com.melanoxy.noteelus.core.resources.share_connect_already_connected
import com.melanoxy.noteelus.core.resources.share_connect_confirm
import com.melanoxy.noteelus.core.resources.share_connect_connecting
import com.melanoxy.noteelus.core.resources.share_connect_dialog_hint
import com.melanoxy.noteelus.core.resources.share_connect_dialog_placeholder
import com.melanoxy.noteelus.core.resources.share_connect_dialog_title
import com.melanoxy.noteelus.core.resources.share_connect_downloading_attachments
import com.melanoxy.noteelus.core.resources.share_connect_invalid
import com.melanoxy.noteelus.core.resources.share_connect_not_found_or_private
import com.melanoxy.noteelus.core.resources.share_connect_success
import com.melanoxy.noteelus.core.resources.lan_send_declined
import com.melanoxy.noteelus.core.resources.lan_send_failed
import com.melanoxy.noteelus.core.resources.lan_send_note_keychain_blocked
import com.melanoxy.noteelus.core.resources.lan_send_note_locked_blocked
import com.melanoxy.noteelus.core.resources.lan_send_peer_locked
import com.melanoxy.noteelus.core.resources.lan_send_success
import com.melanoxy.noteelus.core.resources.lan_send_too_large
import com.melanoxy.noteelus.core.resources.lan_receive_no_space
import com.melanoxy.noteelus.core.resources.lan_send_peer_no_space
import com.melanoxy.noteelus.core.resources.lan_send_peer_refuses_size
import com.melanoxy.noteelus.core.resources.lan_receive_failed
import com.melanoxy.noteelus.core.resources.lan_receive_saved_disk
import com.melanoxy.noteelus.core.resources.lan_receive_saved_note
import com.melanoxy.noteelus.core.resources.share_contrib_copy_action
import com.melanoxy.noteelus.core.resources.share_contrib_dialog_hint
import com.melanoxy.noteelus.core.resources.share_contrib_dialog_title
import com.melanoxy.noteelus.core.resources.share_contrib_preparing
import com.melanoxy.noteelus.core.resources.space_change_drive_account_confirm_button
import com.melanoxy.noteelus.core.resources.space_change_drive_account_confirm_message
import com.melanoxy.noteelus.core.resources.space_change_drive_account_confirm_title
import com.melanoxy.noteelus.core.resources.share_contrib_requires_drive
import com.melanoxy.noteelus.core.resources.share_contrib_return_link_copied
import com.melanoxy.noteelus.core.resources.share_drive_add_collaborator_confirm
import com.melanoxy.noteelus.core.resources.share_drive_add_collaborator_hint
import com.melanoxy.noteelus.core.resources.share_drive_add_collaborator_placeholder
import com.melanoxy.noteelus.core.resources.share_drive_add_collaborator_title
import com.melanoxy.noteelus.core.resources.share_drive_adding_collaborator
import com.melanoxy.noteelus.core.resources.share_drive_collaborator_added
import com.melanoxy.noteelus.core.resources.share_drive_collaborator_added_generic
import com.melanoxy.noteelus.core.resources.share_drive_collaborator_already_added
import com.melanoxy.noteelus.core.resources.share_drive_collaborator_wrong_target
import com.melanoxy.noteelus.core.resources.share_drive_copy_link
import com.melanoxy.noteelus.core.resources.share_drive_encrypted_unsupported
import com.melanoxy.noteelus.core.resources.share_drive_failed
import com.melanoxy.noteelus.core.resources.share_drive_in_progress
import com.melanoxy.noteelus.core.resources.share_drive_link_copied
import com.melanoxy.noteelus.core.resources.share_drive_mode_updated_ro
import com.melanoxy.noteelus.core.resources.share_drive_mode_updated_rw
import com.melanoxy.noteelus.core.resources.share_drive_must_reconnect
import com.melanoxy.noteelus.core.resources.share_drive_not_signed_in
import com.melanoxy.noteelus.core.resources.share_drive_not_synced
import com.melanoxy.noteelus.core.resources.share_drive_offline
import com.melanoxy.noteelus.core.resources.share_drive_publishing
import com.melanoxy.noteelus.core.resources.share_drive_stopped
import com.melanoxy.noteelus.core.resources.share_drive_stopping
import com.melanoxy.noteelus.core.resources.share_drive_syncing
import com.melanoxy.noteelus.core.resources.share_drive_universal_link_copied
import com.melanoxy.noteelus.core.resources.share_drive_updating
import com.melanoxy.noteelus.core.resources.share_drive_uploading_attachments
import com.melanoxy.noteelus.core.resources.share_drive_write_link_copied
import com.melanoxy.noteelus.core.resources.lan_space_create_title
import com.melanoxy.noteelus.core.resources.lan_space_created_snackbar
import com.melanoxy.noteelus.core.resources.lan_space_default_name
import com.melanoxy.noteelus.core.resources.lan_space_invite_accept
import com.melanoxy.noteelus.core.resources.lan_space_invite_decline
import com.melanoxy.noteelus.core.resources.lan_space_invite_message
import com.melanoxy.noteelus.core.resources.lan_space_invite_password_message
import com.melanoxy.noteelus.core.resources.lan_space_invite_title
import com.melanoxy.noteelus.core.resources.lan_space_join_password_message
import com.melanoxy.noteelus.core.resources.lan_space_join_password_title
import com.melanoxy.noteelus.core.resources.lan_space_joined_snackbar
import com.melanoxy.noteelus.core.resources.lan_space_password_dialog_title
import com.melanoxy.noteelus.core.resources.lan_space_password_removed_snackbar
import com.melanoxy.noteelus.core.resources.lan_space_password_saved_snackbar
import com.melanoxy.noteelus.core.resources.lan_space_unlock_message
import com.melanoxy.noteelus.core.resources.lan_space_unlock_title
import com.melanoxy.noteelus.core.resources.shared_with_me_copied_to_space
import com.melanoxy.noteelus.core.resources.shared_with_me_disconnected
import com.melanoxy.noteelus.core.resources.action_item_files
import com.melanoxy.noteelus.core.resources.action_item_files_short
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_button
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_delete
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_hint_folder_name
import com.melanoxy.noteelus.core.resources.dialog_box_hint_note_name
import com.melanoxy.noteelus.core.resources.dialog_box_hint_rename_explorer_element
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_folder
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_note
import com.melanoxy.noteelus.core.resources.dialog_box_title_create_new_folder
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_folder
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_note
import com.melanoxy.noteelus.core.resources.dialog_box_title_edit_explorer_element_name
import com.melanoxy.noteelus.core.resources.explorer_tool_collapse_all
import com.melanoxy.noteelus.core.resources.explorer_copy_suffix
import com.melanoxy.noteelus.core.resources.explorer_tool_copy
import com.melanoxy.noteelus.core.resources.explorer_tool_cut
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import com.melanoxy.noteelus.core.resources.explorer_tool_expand_all
import com.melanoxy.noteelus.core.resources.explorer_tool_move_down
import com.melanoxy.noteelus.core.resources.explorer_tool_move_up
import com.melanoxy.noteelus.core.resources.explorer_tool_new_folder
import com.melanoxy.noteelus.core.resources.explorer_tool_paste
import com.melanoxy.noteelus.core.resources.explorer_tool_rename
import com.melanoxy.noteelus.core.resources.explorer_tool_show_open_note
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.snackbar_download_failed
import com.melanoxy.noteelus.core.resources.snackbar_field_empty
import com.melanoxy.noteelus.core.resources.snackbar_folder_downloaded
import com.melanoxy.noteelus.core.resources.snackbar_folder_empty
import com.melanoxy.noteelus.core.resources.snackbar_import_failed
import com.melanoxy.noteelus.core.resources.import_sealed_clash
import com.melanoxy.noteelus.core.resources.import_sealed_done
import com.melanoxy.noteelus.core.resources.import_sealed_here
import com.melanoxy.noteelus.core.resources.import_sealed_incomplete
import com.melanoxy.noteelus.core.resources.import_sealed_key_damaged
import com.melanoxy.noteelus.core.resources.import_sealed_newer
import com.melanoxy.noteelus.core.resources.import_sealed_no_key
import com.melanoxy.noteelus.core.resources.import_sealed_no_room
import com.melanoxy.noteelus.core.resources.import_zip_too_big
import com.melanoxy.noteelus.core.resources.import_zip_too_big_here
import com.melanoxy.noteelus.core.resources.import_zip_working
import com.melanoxy.noteelus.core.platform.memoryForAnImport
import com.melanoxy.noteelus.core.resources.import_zip_unreadable
import com.melanoxy.noteelus.core.resources.import_zip_unsafe
import com.melanoxy.noteelus.core.resources.unlock_unavailable
import com.melanoxy.noteelus.core.resources.snackbar_no_folder_selected
import com.melanoxy.noteelus.core.resources.snackbar_no_item_selected_in_explorer
import com.melanoxy.noteelus.core.resources.snackbar_note_copied
import com.melanoxy.noteelus.core.resources.snackbar_note_downloaded
import com.melanoxy.noteelus.core.resources.snackbar_note_empty
import com.melanoxy.noteelus.core.resources.snackbar_paste_already_there
import com.melanoxy.noteelus.core.resources.snackbar_paste_nothing_copied
import com.melanoxy.noteelus.core.resources.snackbar_paste_source_gone
import com.melanoxy.noteelus.core.resources.snackbar_paste_encrypted
import com.melanoxy.noteelus.core.resources.snackbar_paste_conflicts_first
import com.melanoxy.noteelus.core.resources.snackbar_paste_damaged
import com.melanoxy.noteelus.core.resources.snackbar_paste_files_not_local
import com.melanoxy.noteelus.core.resources.snackbar_paste_no_room
import com.melanoxy.noteelus.core.resources.snackbar_paste_password_first
import com.melanoxy.noteelus.core.resources.snackbar_paste_keychain_boundary
import com.melanoxy.noteelus.core.resources.export_not_encrypted
import com.melanoxy.noteelus.core.resources.snackbar_share_failed
import com.melanoxy.noteelus.core.resources.space_create_title
import com.melanoxy.noteelus.core.resources.space_cross_drive_confirm_button
import com.melanoxy.noteelus.core.resources.space_cross_drive_confirm_message
import com.melanoxy.noteelus.core.resources.space_cross_drive_confirm_title
import com.melanoxy.noteelus.core.resources.space_delete_empty_message
import com.melanoxy.noteelus.core.resources.space_delete_message
import com.melanoxy.noteelus.core.resources.space_delete_title
import com.melanoxy.noteelus.core.resources.space_rename_title
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.PastedRow
import com.melanoxy.noteelus.core.database.model.SpacesTree
import com.melanoxy.noteelus.core.resources.space_name_hint
import com.melanoxy.noteelus.core.database.model.allNotes
import com.melanoxy.noteelus.data.notes.services.zipEntriesOfTreeWithMedia
import com.melanoxy.noteelus.core.notee.noteeLinkedUuidsOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.feature.shell.space.CreateLanSpaceDialog
import com.melanoxy.noteelus.feature.shell.space.LanDirectReceiveDialog
import com.melanoxy.noteelus.feature.shell.space.LanSpacePasswordPromptDialog
import com.melanoxy.noteelus.feature.shell.space.pickDiskFilesForLanSend
import com.melanoxy.noteelus.feature.shell.space.ManageLanSpacePasswordDialog
import com.melanoxy.noteelus.feature.shell.space.SpaceNameAndColorFields
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderDown
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.core.common.getString
import com.melanoxy.noteelus.data.notes.lock.AppLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

// What Importer turns into notes, and the zip it opens: the plain notes in it become notes, the
// encrypted containers in it come back locked (lot K6)
private const val ZIP_EXTENSION = "zip"
// A zip from this size on says that it is being read, as the import can take a few seconds
private const val ZIP_SAID_WORKING_FROM = 8L shl 20

// Components: TWO PANE - DRAWER - ACTION BAR - SPLIT LAYOUT
// isDesktop chooses the first view: both side by side on desktop, one at a time on a phone
class SharedComponentViewModel(private val isDesktop: Boolean = platformIsDesktop()) : ViewModel(), KoinComponent {

    // Whether the Agenda has its side note beside it: always on desktop, and on a tablet while the
    // Agenda is wide enough (setAgendaSplitFits)
    private var hasDesktopSplit = isDesktop

    // ---- DI ----

    private val noteeManager: NoteeManager by inject()
    private val noteRepository: NoteRepository by inject()
    private val userPreferencesRepository: UserPreferencesRepository by inject()
    private val autoBackup: AutoBackup by inject()
    private val fileSaver: FileSaver by inject()
    private val noteSnapshotter: NoteSnapshotter by inject()
    private val filePicker: FilePicker by inject()
    private val noteSharer: NoteSharer by inject()
    private val emailComposer: EmailComposer? by lazy { getKoin().getOrNull() }
    private val emailPreferences: EmailPreferences by lazy {
        getKoin().getOrNull<EmailPreferences>() ?: EmailPreferences(deviceSettings)
    }
    private val whiteboardStorageService: WhiteboardStorageService? by lazy { getKoin().getOrNull() }
    private val deviceSettings: DeviceSettings by lazy { getKoin().getOrNull<DeviceSettings>() ?: InMemoryDeviceSettings() }
    private val exportPreferences by lazy { NoteExportPreferences(deviceSettings) }
    private val browserOpener: BrowserOpener by lazy { getKoin().getOrNull<BrowserOpener>() ?: NoOpBrowserOpener }
    private val linkBrowserPreferences: LinkBrowserPreferences by lazy {
        getKoin().getOrNull<LinkBrowserPreferences>() ?: LinkBrowserPreferences(deviceSettings)
    }
    private val installedBrowsersMutableStateFlow = MutableStateFlow<List<InstalledBrowser>>(emptyList())
    val installedBrowsersStateFlow: StateFlow<List<InstalledBrowser>> = installedBrowsersMutableStateFlow.asStateFlow()
    private val noteEditorSession = noteRepository.noteEditorSession

    // ---- TWO PANE ----

    // ---- SETTINGS ----
    private val isSettingsOpenMutableStateFlow = MutableStateFlow(false)
    val isSettingsOpenStateFlow = isSettingsOpenMutableStateFlow.asStateFlow()

    // ---- AGENDA ----
    private val agendaPreferences: com.melanoxy.noteelus.data.agenda.AgendaPreferences by lazy {
        getKoin().getOrNull<com.melanoxy.noteelus.data.agenda.AgendaPreferences>()
            ?: com.melanoxy.noteelus.data.agenda.AgendaPreferences(deviceSettings)
    }

    private val isAgendaOpenMutableStateFlow = MutableStateFlow(false)
    val isAgendaOpenStateFlow: StateFlow<Boolean> = isAgendaOpenMutableStateFlow.asStateFlow()

    private val mobileAgendaModeMutableStateFlow = MutableStateFlow(AgendaMobileMode.Day)
    val mobileAgendaModeStateFlow: StateFlow<AgendaMobileMode> = mobileAgendaModeMutableStateFlow.asStateFlow()

    private val isAgendaSideNoteOpenMutableStateFlow = MutableStateFlow(false)
    val isAgendaSideNoteOpenStateFlow: StateFlow<Boolean> = isAgendaSideNoteOpenMutableStateFlow.asStateFlow()

    private val isAgendaSideNotePreviewMutableStateFlow = MutableStateFlow(false)
    val isAgendaSideNotePreviewStateFlow: StateFlow<Boolean> = isAgendaSideNotePreviewMutableStateFlow.asStateFlow()

    private val agendaSideNoteSplitRatioMutableStateFlow = MutableStateFlow(0.58f)
    val agendaSideNoteSplitRatioStateFlow: StateFlow<Float> = agendaSideNoteSplitRatioMutableStateFlow.asStateFlow()

    fun openAgenda() {
        closeDrawer()
        closeNotesMap()
        closeComicLibrary()
        isAgendaOpenMutableStateFlow.value = true
    }

    fun closeAgenda() {
        isAgendaOpenMutableStateFlow.value = false
    }

    fun toggleAgenda() {
        if (isAgendaOpenMutableStateFlow.value) closeAgenda() else openAgenda()
    }

    // ---- NOTES MAP ----
    private val isNotesMapOpenMutableStateFlow = MutableStateFlow(false)
    val isNotesMapOpenStateFlow: StateFlow<Boolean> = isNotesMapOpenMutableStateFlow.asStateFlow()

    fun openNotesMap() {
        closeDrawer()
        closeAgenda()
        closeComicLibrary()
        isNotesMapOpenMutableStateFlow.value = true
    }

    fun closeNotesMap() {
        isNotesMapOpenMutableStateFlow.value = false
    }

    fun toggleNotesMap() {
        if (isNotesMapOpenMutableStateFlow.value) closeNotesMap() else openNotesMap()
    }

    fun openNoteFromNotesMap(noteId: Long) {
        closeNotesMap()
        viewModelScope.launch {
            noteRepository.openNoteAcrossSpaces(noteId)
        }
    }

    // ---- COMIC LIBRARY ----
    private val isComicLibraryOpenMutableStateFlow = MutableStateFlow(false)
    val isComicLibraryOpenStateFlow: StateFlow<Boolean> = isComicLibraryOpenMutableStateFlow.asStateFlow()

    fun openComicLibrary() {
        closeDrawer()
        closeAgenda()
        closeNotesMap()
        isComicLibraryOpenMutableStateFlow.value = true
    }

    fun closeComicLibrary() {
        isComicLibraryOpenMutableStateFlow.value = false
    }

    fun toggleComicLibrary() {
        if (isComicLibraryOpenMutableStateFlow.value) closeComicLibrary() else openComicLibrary()
    }

    fun openNoteFromComicLibrary(noteId: Long) {
        closeComicLibrary()
        closeAgenda()
        closeNotesMap()
        viewModelScope.launch {
            noteRepository.openNoteAcrossSpaces(noteId)
        }
    }

    fun setMobileAgendaMode(mode: AgendaMobileMode) {
        mobileAgendaModeMutableStateFlow.value = mode
    }

    // Says whether a tablet's Agenda has room for its side note. Without it the side note is hidden,
    // and what the user last chose stays for the next time there is room
    fun setAgendaSplitFits(fits: Boolean) {
        if (isDesktop) return
        hasDesktopSplit = fits
        isAgendaSideNoteOpenMutableStateFlow.value = fits && agendaPreferences.sideNoteOpenFlow.value
    }

    fun setAgendaSideNoteOpen(open: Boolean) {
        if (!hasDesktopSplit) {
            isAgendaSideNoteOpenMutableStateFlow.value = false
            return
        }
        isAgendaSideNoteOpenMutableStateFlow.value = open
        agendaPreferences.setSideNoteOpen(open)
    }

    fun setAgendaSideNotePreview(preview: Boolean) {
        isAgendaSideNotePreviewMutableStateFlow.value = preview
        agendaPreferences.setSideNoteShowPreview(preview)
    }

    fun setAgendaSideNoteSplitRatio(ratio: Float) {
        agendaPreferences.setSideNoteSplitRatio(ratio)
        agendaSideNoteSplitRatioMutableStateFlow.value = agendaPreferences.sideNoteSplitRatioFlow.value
    }

    fun openNoteFromAgenda(noteId: Long) {
        if (hasDesktopSplit) {
            setAgendaSideNoteOpen(true)
        } else {
            closeAgenda()
        }
        viewModelScope.launch {
            noteEditorSession.openNote(noteId)
        }
    }

    private fun closeDrawer() {
        viewModelScope.launch { _twoPaneLayoutEventMutableSharedFlow.emit(TwoPaneEvent.CloseDrawer) }
    }

    fun openSettings() {
        // Réglages live in the explorer's panel, which Minimal and the pane alone hide: Avancé first
        noteeManager.setLayoutMode(LayoutMode.Advanced)
        // On a phone Réglages cover the drawer: closing them must land on the note, not on the drawer
        closeDrawer()
        isSettingsOpenMutableStateFlow.value = true
    }

    fun closeSettings() {
        isSettingsOpenMutableStateFlow.value = false
    }

    // Opens a web link from the currently open note in the browser chosen for that note
    // (or inherited from its folder, container, or space). Returns false to fall back to OS default.
    fun openLinkForCurrentNote(url: String): Boolean {
        if (!isWebUrl(url)) return false
        val tree = spacesTreeStateFlow.value
        val noteId = openNoteIdStateFlow.value
        val ancestry = noteId?.let { tree.ancestryForNoteId(it) }
        val browserId = if (ancestry != null) {
            linkBrowserPreferences.resolveEffectiveBrowserId(
                noteUuid = ancestry.noteUuid,
                folderUuid = ancestry.folderUuid,
                containerUuid = ancestry.containerUuid,
                spaceUuid = ancestry.spaceUuid,
            )
        } else {
            linkBrowserPreferences.resolveEffectiveBrowserId(
                spaceUuid = tree.activeBranch()?.space?.uuid,
            )
        }
        if (browserId == null) return false
        return browserOpener.openInBrowser(url, browserId)
    }

    // Opens a web link from a Keychain entry respecting Note -> Folder -> Container -> Space browser inheritance.
    fun openLinkForKeychain(
        url: String,
        noteId: Long?,
        folderId: Long?,
        containerUuid: String,
    ): Boolean {
        if (!isWebUrl(url)) return false
        val tree = spacesTreeStateFlow.value
        val noteAncestry = noteId?.let { tree.ancestryForNoteId(it) }
        val folderAncestry = if (noteAncestry == null && folderId != null) tree.ancestryForFolderId(folderId) else null
        val spaceUuid = noteAncestry?.spaceUuid
            ?: folderAncestry?.spaceUuid
            ?: tree.spaces.firstOrNull { branch -> branch.tree.containers.any { it.container.uuid == containerUuid } }?.space?.uuid
            ?: tree.activeBranch()?.space?.uuid
        val browserId = linkBrowserPreferences.resolveEffectiveBrowserId(
            noteUuid = noteAncestry?.noteUuid,
            folderUuid = noteAncestry?.folderUuid ?: folderAncestry?.folderUuid,
            containerUuid = noteAncestry?.containerUuid ?: folderAncestry?.containerUuid ?: containerUuid,
            spaceUuid = spaceUuid,
        )
        if (browserId == null) return false
        return browserOpener.openInBrowser(url, browserId)
    }

    private var spaceSwitchJob: Job? = null

    // The open note's words, characters, lines and media, counted off the main thread for the Mac's footer
    private val noteCountsStateFlow = noteEditorSession.editorStateFlow
        .map { it.textFieldValue.text }
        .distinctUntilChanged()
        .map { noteCountsOf(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, NoteCounts(0, 0, 0, 0))

    private val openNoteIdStateFlow: StateFlow<Long?> = noteEditorSession.editorStateFlow
        .map { it.noteId }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, noteEditorSession.editorStateFlow.value.noteId)

    //handle event for this screen
    private val _twoPaneLayoutEventMutableSharedFlow = MutableSharedFlow<TwoPaneEvent>()
    private val twoPaneLayoutEventSharedFlow = _twoPaneLayoutEventMutableSharedFlow.asSharedFlow()

    // A phone starts on the rendered pane (1): the raw markup is the first thing a new user would see
    private val indexTwoPaneViewMutableStateFlow = MutableStateFlow(firstPaneIndex(isDesktop))
    private val indexTwoPaneViewStateFlow = indexTwoPaneViewMutableStateFlow.asStateFlow()

    val twoPaneLayoutUiState = TwoPaneLayoutUiState(
        splitPosition = DEFAULT_SPLIT_POSITION,
        isOnMinimalistVersionStateFlow = noteeManager.isOnMinimalistVersionStateFlow,
        isFirstScreenToFoldStateFlow = noteeManager.isFirstScreenToFoldStateFlow,
        onUnFoldFirstScreen = { noteeManager.setFirstScreenToFold(false) },
        isSecondScreenToFoldStateFlow = noteeManager.isSecondScreenToFoldStateFlow,
        onUnFoldSecondScreen = { noteeManager.toggleIsSecondScreenToFold() },
        splitPositionStateFlow = noteeManager.splitPositionStateFlow,
        onSplitPositionChange = noteeManager::setSplitPosition,
        paneIndexStateFlow = indexTwoPaneViewStateFlow,
        onPaneIndexChange = { index -> indexTwoPaneViewMutableStateFlow.value = index },
        twoPaneLayoutEventSharedFlow = twoPaneLayoutEventSharedFlow,
        noteCountsStateFlow = noteCountsStateFlow,
    )

    // ---- ACTION BAR ----

    private val explorerEventMutableSharedFlow = MutableSharedFlow<ExplorerEvent>()
    private val explorerEventSharedFlow = explorerEventMutableSharedFlow.asSharedFlow()

    private val explorerElementSelectedMutableStateFlow = MutableStateFlow<ExplorerElement?>(null)
    private val explorerElementSelectedStateFlow =
        explorerElementSelectedMutableStateFlow.asStateFlow()

    private val explorerClipboardMutableStateFlow = MutableStateFlow<ExplorerClipboard?>(null)
    val explorerClipboardStateFlow = explorerClipboardMutableStateFlow.asStateFlow()

    // The rows selected together, by their keys: empty, the explorer acts on the highlighted row
    private val explorerSelectionMutableStateFlow = MutableStateFlow<Set<String>>(emptySet())
    val explorerSelectionStateFlow = explorerSelectionMutableStateFlow.asStateFlow()

    // The lock of an encrypted container takes its rows out of the selection, of Copier and Couper,
    // and off the highlighted row: nothing of it answers a key or a click while it is locked (§4)
    private val stopListeningToLocks = getKoin().getOrNull<ContainerVault>()?.onLock { locked ->
        val keys = locked.noteIds.map { "n$it" }.toSet() + locked.folderIds.map(::folderKey) + listOfNotNull(locked.containerId?.let(::containerKey))
        explorerSelectionMutableStateFlow.update { it - keys }
        explorerClipboardMutableStateFlow.update { clipboard -> clipboard?.takeUnless { it.elements.any { element -> element.key in keys } } }
        explorerElementSelectedMutableStateFlow.update { element -> element?.takeUnless { it.key in keys } }
    }

    override fun onCleared() {
        stopListeningToLocks?.invoke()
    }

    // The dialogs of the encrypted containers, none where the app has no vault (a test's graph)
    private val containerDialogs: ContainerDialogs? = getKoin().getOrNull()
    private val driveAuth: com.melanoxy.noteelus.core.drive.DriveAuth? = getKoin().getOrNull()
    private val driveSync: com.melanoxy.noteelus.data.drive.DriveSync? = getKoin().getOrNull()
    private val sharedDriveService: SharedDriveService? = getKoin().getOrNull()
    private val lanSpaceService: LanSpaceService? = getKoin().getOrNull()
    private val lanDirectTransferService: LanDirectTransferService? = getKoin().getOrNull()
    private val fileStorageManager: FileStorageManager? = getKoin().getOrNull()
    private val documentFileRepository: DocumentFileRepository? = getKoin().getOrNull()
    private val vault: ContainerVault? = getKoin().getOrNull()
    private val versionHistory: NoteVersionHistoryStore? = getKoin().getOrNull()

    private val lanPeersStateFlow: StateFlow<List<LanPeer>> = lanSpaceService?.discoveredPeersFlow
        ?: MutableStateFlow(emptyList())

    private val lanRoomStatusStateFlow: StateFlow<Map<String, LanRoomStatus>> = lanSpaceService?.roomStatusByUuidFlow
        ?: MutableStateFlow(emptyMap())

    private val lanProtectedRoomUuidsStateFlow: StateFlow<Set<String>> = lanSpaceService?.protectedRoomUuidsFlow
        ?: MutableStateFlow(emptySet())

    private val lanRoomAuthRequiredStateFlow: StateFlow<Map<String, LanRoomAuthRequired>> = lanSpaceService?.roomAuthRequiredByUuidFlow
        ?: MutableStateFlow(emptyMap())

    private val promptedInviteRoomUuids = mutableSetOf<String>()
    private var activeDirectOfferId: String? = null

    private val isAnyDriveConnectedStateFlow: StateFlow<Boolean> = (sharedDriveService?.isAnyDriveConnectedFlow
        ?: kotlinx.coroutines.flow.flowOf(false))
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = false)

    private val isDriveSyncAvailableStateFlow: StateFlow<Boolean> = combine(
        isAnyDriveConnectedStateFlow,
        driveSync?.state ?: MutableStateFlow(DriveSyncState.Off),
    ) { sharedConnected, syncState ->
        driveSync != null && (sharedConnected || syncState !is DriveSyncState.Off)
    }.stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = false)

    private val isDriveSyncingStateFlow: StateFlow<Boolean> = (driveSync?.state
        ?.map { it is DriveSyncState.Syncing }
        ?: kotlinx.coroutines.flow.flowOf(false))
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = false)

    val readOnlyNoteIdsStateFlow: StateFlow<Set<Long>> = (sharedDriveService?.readOnlyNoteIdsFlow
        ?: kotlinx.coroutines.flow.flowOf(emptySet()))
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptySet())

    private val sharedOutMapStateFlow: StateFlow<Map<Pair<String, String>, SharedOutEntity>> = (sharedDriveService?.sharedOutFlow
        ?.map { list -> list.associateBy { it.itemKind to it.itemUuid } }
        ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyMap())

    private val sharedWithMeTreeStateFlow: StateFlow<SharedWithMeTree> = (sharedDriveService?.sharedWithMeFlow
        ?: kotlinx.coroutines.flow.flowOf(SharedWithMeTree()))
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = SharedWithMeTree())

    private val isSyncingSharedStateFlow: StateFlow<Boolean> = sharedDriveService?.syncingSharedFlow
        ?: MutableStateFlow(false)

    private val activeShareOperations = MutableStateFlow(0)
    private val isSharingPubliclyStateFlow: StateFlow<Boolean> = activeShareOperations
        .map { it > 0 }
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = false)
    private val sharingExplorerKeyMutableStateFlow = MutableStateFlow<String?>(null)
    @kotlin.concurrent.Volatile
    private var activeBusyToken = 0L
    @kotlin.concurrent.Volatile
    private var activeExplorerKeyToken = 0L

    private val spacesTreeStateFlow = noteRepository.getSpacesMetadataTreeFlow()
        .distinctUntilChanged(::areSpacesTreesExplorerEquivalent)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SpacesTree(),
        )

    init {
        viewModelScope.launch { noteeManager.settingsRequestedSharedFlow.collect { openSettings() } }
        viewModelScope.launch {
            installedBrowsersMutableStateFlow.value = withContext(Dispatchers.Default) {
                runCatching { browserOpener.installedBrowsers() }.getOrDefault(emptyList())
            }
        }
        // Switching to another Space clears any stale explorer highlight/selection from the old Space
        viewModelScope.launch {
            noteRepository.activeSpaceIdFlow.drop(1).collect {
                explorerElementSelectedMutableStateFlow.value = null
                explorerSelectionMutableStateFlow.value = emptySet()
            }
        }
        // Réglages' auto backup: while it is on, a backup whenever one is due, looked at each hour.
        // A failed backup is tried again at the next look; it never stops the app
        viewModelScope.launch {
            userPreferencesRepository.userPreferencesFlow.map { it.autoBackupEnabled to it.autoBackupFolder }
                .distinctUntilChanged()
                .collectLatest { (enabled, _) ->
                    while (enabled) {
                        try {
                            withContext(Dispatchers.Default) { autoBackup.runIfDue() }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            AppDiagnostics.recordError(
                                tag = "backup",
                                event = "auto_backup_failed",
                                throwable = e,
                                reportToTelemetry = true,
                            )
                        }
                        delay(1.hours)
                    }
                }
        }
        // Réglages' automatic emptying of the Corbeille: at launch, and as soon as the switch goes on
        viewModelScope.launch {
            userPreferencesRepository.userPreferencesFlow.map { it.trashAutoEmpty }.distinctUntilChanged()
                .filter { it }
                .collect { noteRepository.emptyTrashDeletedBefore(Clock.System.now() - TRASH_AUTO_EMPTY_DAYS.days) }
        }
        isAgendaSideNoteOpenMutableStateFlow.value = if (hasDesktopSplit) agendaPreferences.sideNoteOpenFlow.value else false
        isAgendaSideNotePreviewMutableStateFlow.value = agendaPreferences.sideNoteShowPreviewFlow.value
        agendaSideNoteSplitRatioMutableStateFlow.value = agendaPreferences.sideNoteSplitRatioFlow.value
        viewModelScope.launch {
            noteEditorSession.editorStateFlow
                .map { it.noteId }
                .distinctUntilChanged()
                .collect { noteId ->
                    if (noteId != null && isAgendaOpenMutableStateFlow.value && !(hasDesktopSplit && isAgendaSideNoteOpenMutableStateFlow.value)) {
                        isAgendaOpenMutableStateFlow.value = false
                    }
                    if (noteId != null && isNotesMapOpenMutableStateFlow.value) {
                        isNotesMapOpenMutableStateFlow.value = false
                    }
                    if (noteId != null && isComicLibraryOpenMutableStateFlow.value) {
                        isComicLibraryOpenMutableStateFlow.value = false
                    }
                }
        }
        viewModelScope.launch {
            lanSpaceService?.pendingInvitesFlow?.collect { invites ->
                val next = invites.firstOrNull { it.roomUuid !in promptedInviteRoomUuids } ?: return@collect
                promptedInviteRoomUuids += next.roomUuid
                showLanInviteDialog(next)
            }
        }
        viewModelScope.launch {
            lanDirectTransferService?.pendingOffersFlow?.collect {
                maybeShowNextDirectOffer()
            }
        }
        viewModelScope.launch {
            lanDirectTransferService?.eventsFlow?.collect { event ->
                handleLanDirectTransferEvent(event)
            }
        }
    }

    private val searchFileNamesStateFlow: Flow<Map<String, String>> = (documentFileRepository?.getAllDocumentFilesFlow()
        ?.map { rows -> rows.associate { it.filePath.substringAfterLast('/').substringAfterLast('\\') to it.fileName } }
        ?.distinctUntilChanged()
        ?: flowOf(emptyMap()))

    private val deepSearchDemandCountFlow = MutableStateFlow(0)

    private val isDeepSearchNeededFlow = combine(
        deepSearchDemandCountFlow.map { it > 0 }.distinctUntilChanged(),
        isNotesMapOpenStateFlow,
    ) { hasUiSearch, mapOpen -> hasUiSearch || mapOpen }.distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val innerDeepSearchCorpusStateFlow: StateFlow<DeepSearchCorpus> = isDeepSearchNeededFlow
        .flatMapLatest { needed ->
            if (!needed) {
                flowOf(DeepSearchCorpus())
            } else {
                val cache = DeepSearchCorpusCache()
                var lastEncSignature: Any? = null
                var lastUnlockedBodies: Map<Long, String> = emptyMap()
                val activeVault = vault
                val vaultTriggerFlow: Flow<Pair<Set<String>, Int>> = activeVault?.state
                    ?.map { it.open to it.keySwaps }
                    ?.distinctUntilChanged()
                    ?: flowOf(emptySet<String>() to 0)
                val activeEditorFlow = run {
                    var lastNoteId: Long? = Long.MIN_VALUE
                    noteEditorSession.editorStateFlow
                        .map { it.noteId to it.textFieldValue.text }
                        .distinctUntilChanged()
                        .transformLatest { value ->
                            if (value.first != lastNoteId) {
                                lastNoteId = value.first
                                emit(value)
                            } else {
                                delay(150)
                                emit(value)
                            }
                        }
                }
                combine(
                    noteRepository.getSpacesTreeFlow(),
                    sharedWithMeTreeStateFlow,
                    searchFileNamesStateFlow,
                    vaultTriggerFlow,
                    activeEditorFlow,
                ) { spacesTree, sharedWithMeTree, fileNames, (openUuids, keySwaps), (activeNoteId, activeText) ->
                    val unlockedBodies = if (activeVault == null || openUuids.isEmpty()) {
                        lastEncSignature = null
                        lastUnlockedBodies = emptyMap()
                        emptyMap()
                    } else {
                        val encSignature = buildList {
                            add(openUuids)
                            add(keySwaps)
                            for (branch in spacesTree.spaces) {
                                for (cb in branch.tree.containers) {
                                    if (cb.container.isEncrypted && !cb.container.isKeychain && !cb.isLocked) {
                                        for (n in cb.notes) add(Triple(n.id, n.updatedInstant, n.title))
                                        for (fb in cb.folders) {
                                            for (n in fb.notes) add(Triple(n.id, n.updatedInstant, n.title))
                                        }
                                    }
                                }
                            }
                        }
                        if (encSignature != lastEncSignature) {
                            lastUnlockedBodies = activeVault.openNonKeychainBodiesForSearch()
                            lastEncSignature = encSignature
                        }
                        lastUnlockedBodies
                    }
                    val sharedWithMeLabel = getString(Res.string.shared_with_me_title)
                    val untitledLabel = getString(Res.string.file_name_untitled)
                    cache.build(
                        spacesTree = spacesTree,
                        sharedWithMeTree = sharedWithMeTree,
                        sharedWithMeLabel = sharedWithMeLabel,
                        untitledLabel = untitledLabel,
                        fileNamesByStoredName = fileNames,
                        unlockedEncryptedBodies = unlockedBodies,
                        activeEditorNoteId = activeNoteId,
                        activeEditorText = activeText,
                    )
                }.flowOn(Dispatchers.Default)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = DeepSearchCorpus(),
        )

    private val deepSearchCorpusStateFlow: StateFlow<DeepSearchCorpus> =
        GatedDeepSearchCorpusFlow(deepSearchDemandCountFlow, innerDeepSearchCorpusStateFlow)

    // Keychain ("Trousseau") active container state for NoteeMainScreen routing
    data class ActiveKeychainState(
        val container: com.melanoxy.noteelus.core.database.entities.container.ContainerEntity,
        val selectedNoteId: Long?,
        val selectedFolderId: Long?,
        val isLocked: Boolean,
    )

    private val keychainUiTriggerMutableStateFlow = MutableStateFlow<KeychainUiTrigger?>(null)
    val keychainUiTriggerStateFlow: StateFlow<KeychainUiTrigger?> = keychainUiTriggerMutableStateFlow.asStateFlow()

    fun consumeKeychainUiTrigger() {
        keychainUiTriggerMutableStateFlow.value = null
    }

    fun openKeychainEntry(noteId: Long) {
        viewModelScope.launch {
            noteEditorSession.openNote(noteId)
        }
    }

    private val canShareCurrentNotePubliclyStateFlow: StateFlow<Boolean> = combine(
        noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged(),
        readOnlyNoteIdsStateFlow,
        isAnyDriveConnectedStateFlow,
        spacesTreeStateFlow,
    ) { noteId, readOnlyIds, driveConnected, spacesTree ->
        if (noteId == null || !driveConnected || noteId in readOnlyIds) return@combine false
        val inLanSpace = spacesTree.spaces.any { branch ->
            branch.space.isLanSpace && branch.tree.allNotes().any { it.id == noteId }
        }
        !inLanSpace
    }.stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = false)

    private val primaryDriveEmailStateFlow: StateFlow<String?> = (driveAuth?.account
        ?: MutableStateFlow<com.melanoxy.noteelus.core.drive.DriveAccount>(com.melanoxy.noteelus.core.drive.DriveAccount.NotSetUp))
        .map { (it as? com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn)?.email }
        .distinctUntilChanged()
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

    private val secondaryDriveEmailsStateFlow: StateFlow<List<String>> = (driveAuth?.secondaryAccounts
        ?: MutableStateFlow<List<com.melanoxy.noteelus.core.drive.SecondaryDriveAccount>>(emptyList()))
        .map { accounts -> accounts.map { it.email } }
        .distinctUntilChanged()
        .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList())

    // A phone's selection mode, entered from a row's menu
    private val explorerPickingMutableStateFlow = MutableStateFlow(false)
    val explorerPickingStateFlow = explorerPickingMutableStateFlow.asStateFlow()

    val activeKeychainStateFlow: StateFlow<ActiveKeychainState?> = combine(
        noteEditorSession.editorStateFlow.map { it.noteId to it.place }.distinctUntilChanged(),
        spacesTreeStateFlow,
        containerDialogs?.vault?.state ?: MutableStateFlow(VaultState()),
    ) { (noteId, place), spacesTree, vaultState ->
        val tree = spacesTree.activeBranch()?.tree ?: NotesTree()
        val branch = when {
            noteId != null -> tree.containers.firstOrNull { b ->
                b.notes.any { it.id == noteId } || b.folders.any { f -> f.notes.any { it.id == noteId } }
            }
            place is NotePlace.Container -> tree.containers.firstOrNull { it.container.id == place.containerId }
            place is NotePlace.Folder -> tree.containers.firstOrNull { b -> b.folders.any { it.folder.id == place.folderId } }
            else -> null
        } ?: return@combine null
        if (!branch.container.isKeychain) return@combine null
        val isLocked = branch.isLocked || (branch.container.uuid !in vaultState.open)
        ActiveKeychainState(
            container = branch.container,
            selectedNoteId = noteId,
            selectedFolderId = (place as? NotePlace.Folder)?.folderId,
            isLocked = isLocked,
        )
    }.stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

    private val currentNoteSharedOutStateFlow: StateFlow<SharedOutEntity?> = combine(
        noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged(),
        sharedOutMapStateFlow,
        spacesTreeStateFlow,
    ) { noteId, outMap, spacesTree ->
        if (noteId == null) return@combine null
        val note = spacesTree.activeBranch()?.tree?.let { explorerElementsOf(it).noteElement(noteId)?.noteEntity }
            ?: spacesTree.spaces.firstNotNullOfOrNull { explorerElementsOf(it.tree).noteElement(noteId)?.noteEntity }
            ?: return@combine null
        outMap[SHARED_KIND_NOTE to note.uuid]
    }.stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

    private val noteDetailsNoteIdMutableStateFlow = MutableStateFlow<Long?>(null)
    private val noteDetailsBusyMutableStateFlow = MutableStateFlow(false)
    private val noteIconPickerMutableStateFlow = MutableStateFlow<NoteIconPickerUiState?>(null)
    val noteIconPickerStateFlow: StateFlow<NoteIconPickerUiState?> = noteIconPickerMutableStateFlow.asStateFlow()

    private data class NoteDetailsBaseSnapshot(
        val note: NoteEntity?,
        val editor: NoteEditorState,
        val spacesTree: SpacesTree,
        val docFiles: List<DocumentFileEntity>,
    )

    private data class NoteDetailsDriveSnapshot(
        val state: DriveSyncState,
        val transfers: Map<String, AttachmentTransfer>,
        val tempTransfers: Map<String, AttachmentTransfer>,
        val remoteAttachments: Map<String, DriveAttachmentInfo>,
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val noteDetailsStateFlow: StateFlow<NoteDetailsUiState?> = noteDetailsNoteIdMutableStateFlow
        .flatMapLatest { noteId ->
            if (noteId == null) flowOf(null)
            else {
                val driveStateFlow = driveSync?.state ?: MutableStateFlow(DriveSyncState.Off)
                val transfersFlow = driveSync?.attachments ?: MutableStateFlow(emptyMap())
                val tempTransfersFlow = driveSync?.tempTransfers ?: MutableStateFlow(emptyMap())
                val remoteAttachmentsFlow = driveSync?.remoteAttachments ?: MutableStateFlow(emptyMap())
                val mediaVersionFlow = combine(
                    driveSync?.localMediaVersion ?: MutableStateFlow(0L),
                    lanSpaceService?.localMediaVersionFlow ?: MutableStateFlow(0L),
                    versionHistory?.versionFlow ?: MutableStateFlow(0L),
                ) { dv, lv, hv -> dv + lv + hv }
                val combinedTransfersFlow = combine(
                    transfersFlow,
                    lanSpaceService?.attachmentTransfersFlow ?: MutableStateFlow(emptyMap()),
                ) { driveMap, lanMap -> driveMap + lanMap }
                val docFilesFlow = documentFileRepository?.getAllDocumentFilesFlow() ?: flowOf(emptyList())
                val noteFlow = combine(
                    noteRepository.getNoteById(noteId),
                    noteEditorSession.editorStateFlow,
                    spacesTreeStateFlow,
                    docFilesFlow,
                ) { note, editor, spacesTree, docFiles ->
                    NoteDetailsBaseSnapshot(note, editor, spacesTree, docFiles)
                }
                val driveInfoFlow = combine(
                    driveStateFlow,
                    combinedTransfersFlow,
                    tempTransfersFlow,
                    remoteAttachmentsFlow,
                    mediaVersionFlow,
                ) { dState, transfers, tempTransfers, remoteMap, _ ->
                    NoteDetailsDriveSnapshot(dState, transfers, tempTransfers, remoteMap)
                }
                combine(
                    noteFlow,
                    driveInfoFlow,
                    isAnyDriveConnectedStateFlow,
                    readOnlyNoteIdsStateFlow,
                    noteDetailsBusyMutableStateFlow,
                ) { base, driveSnap, driveConnected, readOnlyIds, isBusy ->
                    buildNoteDetailsUiState(
                        noteId,
                        base,
                        driveSnap,
                        driveConnected || driveSnap.state !is DriveSyncState.Off,
                        readOnlyIds,
                        isBusy,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun buildNoteDetailsUiState(
        noteId: Long,
        base: NoteDetailsBaseSnapshot,
        driveSnap: NoteDetailsDriveSnapshot,
        driveConnected: Boolean,
        readOnlyIds: Set<Long>,
        isBusy: Boolean,
    ): NoteDetailsUiState? = withContext(Dispatchers.Default) {
        val note = base.note ?: return@withContext null
        val liveText = if (base.editor.noteId == noteId) base.editor.textFieldValue.text else note.content
        val (locationLabel, owningSpace) = resolveNoteLocation(noteId, base.spacesTree)
        val inLanSpace = owningSpace?.isLanSpace == true
        val inSharedSpace = owningSpace?.uuid == SHARED_WITH_ME_SPACE_UUID ||
            owningSpace?.driveAccountEmail == SHARED_WITH_ME_ACCOUNT_SENTINEL
        val owningEmail = owningSpace?.driveAccountEmail
        val isOwningDriveConnected = !inLanSpace && !inSharedSpace && (
            if (driveAuth == null) {
                driveConnected
            } else if (owningEmail.isNullOrBlank()) {
                driveAuth.account.value is com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            } else {
                driveAuth.secondaryAccounts.value.any {
                    it.email.equals(owningEmail, ignoreCase = true) &&
                        it.account is com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
                }
            }
            )
        val wordCount = if (liveText.isBlank()) 0 else liveText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        val charCount = liveText.length
        val lineCount = if (liveText.isEmpty()) 0 else liveText.count { it == '\n' } + 1

        val docByStoredName = base.docFiles.associateBy {
            it.filePath.substringAfterLast('/').substringAfterLast('\\')
        }
        val captionsByStoredName = linkedMapOf<String, String>()
        for (line in liveText.lineSequence()) {
            if ("![" !in line) continue
            readNoteeEmbeds(line.removeSuffix("\r"))?.forEach { embed ->
                if (embed.dest in attachmentNamesOf(line) && embed.dest !in captionsByStoredName && embed.alt.isNotBlank()) {
                    captionsByStoredName[embed.dest] = embed.alt
                }
            }
        }
        noteeMapEmbedsIn(liveText).forEach { embed ->
            if (embed.dest !in captionsByStoredName && embed.alt.isNotBlank()) {
                captionsByStoredName[embed.dest] = embed.alt
            }
        }
        noteeTableEmbedsIn(liveText).forEach { embed ->
            if (embed.dest !in captionsByStoredName && embed.alt.isNotBlank()) {
                captionsByStoredName[embed.dest] = embed.alt
            }
        }

        val orderedNames = linkedSetOf<String>()
        orderedNames += captionsByStoredName.keys
        orderedNames += attachmentNamesOf(liveText)

        val storage = fileStorageManager
        val sealedContainerUuid = vault?.containerOfNote(noteId)?.uuid
        var totalLocal = 0L
        var totalDrive = 0L

        val items = orderedNames.map { storedName ->
            val doc = docByStoredName[storedName]
            val extension = storedName.substringAfterLast('.', doc?.fileExtension ?: "")
            val displayName = captionsByStoredName[storedName]?.takeIf { it.isNotBlank() }
                ?: doc?.fileName?.takeIf { it.isNotBlank() }
                ?: storedName

            val plainPath = storage?.let { "${it.getStoragePath()}/$storedName" }
            val isPlainLocal = plainPath != null && runCatching { storage.fileExists(plainPath) }.getOrDefault(false)
            val sealedShown = if (sealedContainerUuid != null) vault?.shownPathOf(sealedContainerUuid, storedName) else null
            val isSealedLocal = sealedShown != null
            val isLocal = isPlainLocal || isSealedLocal
            val isTemp = !isLocal && storage != null && runCatching { storage.tempFileExists(storedName) }.getOrDefault(false)

            val localSize: Long? = when {
                isPlainLocal -> runCatching { storage?.fileSize(plainPath!!) }.getOrNull()
                isSealedLocal && sealedContainerUuid != null -> {
                    val sf = vault?.sealedFiles
                    val uuid = com.melanoxy.noteelus.core.common.uuidPartOf(storedName)
                    if (sf != null && uuid != null) sf.size(sf.sealedFileOf(sealedContainerUuid, uuid)) else null
                }
                else -> null
            }
            val tempSize: Long? = if (isTemp && storage != null) {
                runCatching { storage.fileSize("${storage.getTempStoragePath()}/$storedName") }.getOrNull()
            } else null

            val driveInfo = driveSnap.remoteAttachments[storedName]
            val isOnDrive = driveInfo != null
            val driveSize = driveInfo?.sizeBytes
            if (localSize != null) totalLocal += localSize
            if (driveSize != null) totalDrive += driveSize
            else if (isOnDrive && localSize != null) totalDrive += localSize

            val isDownloading = driveSnap.transfers[storedName] == AttachmentTransfer.Coming ||
                driveSnap.tempTransfers[storedName] == AttachmentTransfer.Coming

            val status = when {
                isDownloading -> NoteAttachmentLocalStatus.DOWNLOADING
                isLocal -> NoteAttachmentLocalStatus.LOCAL
                isTemp -> NoteAttachmentLocalStatus.TEMPORARY
                isOwningDriveConnected && isOnDrive -> NoteAttachmentLocalStatus.ONLINE_ONLY
                isOwningDriveConnected -> NoteAttachmentLocalStatus.PENDING_UPLOAD
                else -> NoteAttachmentLocalStatus.ONLINE_ONLY
            }

            NoteDetailsAttachmentItem(
                storedName = storedName,
                displayName = displayName,
                extension = extension,
                sizeBytes = localSize ?: tempSize ?: driveSize ?: doc?.fileSize,
                status = status,
                isOnDrive = isOnDrive,
                canDownloadLocally = isOwningDriveConnected && !isLocal && isOnDrive,
                canRemoveLocally = isOwningDriveConnected && isLocal && noteId !in readOnlyIds && !inLanSpace && !inSharedSpace,
                canExport = isLocal || isTemp || (isOwningDriveConnected && isOnDrive),
            )
        }

        val isReadOnly = noteId in readOnlyIds || inLanSpace
        val previousVersions = if (sealedContainerUuid == null && !isReadOnly && versionHistory != null) {
            versionHistory.snapshotsFor(note.uuid).map { snap ->
                val preview = snap.content.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
                NoteDetailsVersionItem(
                    id = snap.id,
                    title = snap.title,
                    savedAt = kotlin.time.Instant.fromEpochMilliseconds(snap.savedAtMillis),
                    reason = snap.reason,
                    lineCount = if (snap.content.isEmpty()) 0 else snap.content.count { it == '\n' } + 1,
                    charCount = snap.content.length,
                    previewLine = preview,
                )
            }
        } else emptyList()

        NoteDetailsUiState(
            noteId = noteId,
            title = note.title,
            locationLabel = locationLabel,
            createdAt = note.creationInstant,
            updatedAt = note.updatedInstant,
            wordCount = wordCount,
            charCount = charCount,
            lineCount = lineCount,
            isDriveConnected = isOwningDriveConnected,
            isNoteSynced = driveSnap.state is DriveSyncState.Synced,
            mediaStorage = note.mediaStorageMode,
            totalLocalBytes = totalLocal,
            totalDriveBytes = totalDrive,
            attachments = items,
            isReadOnly = isReadOnly,
            isBusy = isBusy,
            previousVersions = previousVersions,
        )
    }

    private fun resolveNoteLocation(noteId: Long, spacesTree: SpacesTree): Pair<String, com.melanoxy.noteelus.core.database.entities.space.SpaceEntity?> {
        for (branch in spacesTree.spaces) {
            val loc = findNoteInTree(noteId, branch.tree)
            if (loc != null) {
                val parts = listOfNotNull(branch.space.name.takeIf { spacesTree.spaces.size > 1 }, loc)
                return parts.joinToString(" / ") to branch.space
            }
        }
        return "" to null
    }

    private fun findNoteInTree(noteId: Long, tree: NotesTree): String? {
        for (containerBranch in tree.containers) {
            if (containerBranch.notes.any { it.id == noteId }) return containerBranch.container.name
            for (folderBranch in containerBranch.folders) {
                if (folderBranch.notes.any { it.id == noteId }) {
                    return "${containerBranch.container.name} / ${folderBranch.folder.name}"
                }
            }
        }
        for (folderBranch in tree.folders) {
            if (folderBranch.notes.any { it.id == noteId }) return folderBranch.folder.name
        }
        return null
    }

    fun dismissNoteDetails() {
        noteDetailsNoteIdMutableStateFlow.value = null
    }

    fun openNoteIconPicker(noteIds: List<Long>) {
        val readOnlyIds = readOnlyNoteIdsStateFlow.value
        val editableIds = noteIds.distinct().filter { it !in readOnlyIds }
        if (editableIds.isEmpty()) return
        val allNotes = spacesTreeStateFlow.value.spaces.flatMap { it.tree.allNotes() }
            .associateBy { it.id }
        val notes = editableIds.mapNotNull { allNotes[it] }
        if (notes.isEmpty()) return
        val commonIcon = notes.map { it.icon }.distinct().singleOrNull()
        noteIconPickerMutableStateFlow.value = NoteIconPickerUiState(
            noteIds = notes.map { it.id },
            previewTitle = if (notes.size == 1) notes.first().title else null,
            noteCount = notes.size,
            initialIcon = commonIcon,
        )
    }

    fun applyNoteIcon(noteIds: List<Long>, icon: String?) {
        val readOnlyIds = readOnlyNoteIdsStateFlow.value
        val editableIds = noteIds.distinct().filter { it !in readOnlyIds }
        noteIconPickerMutableStateFlow.value = null
        if (editableIds.isEmpty()) return
        viewModelScope.launch {
            editableIds.forEach { noteId ->
                noteRepository.setNoteIcon(noteId, icon, null)
            }
        }
    }

    fun dismissNoteIconPicker() {
        noteIconPickerMutableStateFlow.value = null
    }

    fun restoreNoteVersion(noteId: Long, snapshotId: String? = null) {
        val store = versionHistory ?: return
        if (noteId in readOnlyNoteIdsStateFlow.value) return
        val (_, space) = resolveNoteLocation(noteId, spacesTreeStateFlow.value)
        if (space?.isLanSpace == true) return
        viewModelScope.launch {
            if (vault?.containerOfNote(noteId) != null) return@launch
            noteDetailsBusyMutableStateFlow.value = true
            try {
                val note = noteRepository.getNoteById(noteId).first() ?: return@launch
                if (note.sealedHead != null || note.deletedAt != null) return@launch
                val snapshots = store.snapshotsFor(note.uuid)
                val target = if (snapshotId != null) snapshots.firstOrNull { it.id == snapshotId } else snapshots.firstOrNull()
                if (target == null) return@launch
                val restored = noteRepository.restoreNoteSnapshot(
                    noteId = noteId,
                    title = target.title,
                    content = target.content,
                ) { current ->
                    store.recordSnapshot(
                        noteUuid = current.uuid,
                        title = current.title,
                        content = current.content,
                        noteUpdatedMillis = current.updatedInstant.toEpochMilliseconds(),
                        savedAtMillis = Clock.System.now().toEpochMilliseconds(),
                        reason = NoteSnapshotReason.BEFORE_RESTORE,
                    )
                }
                if (restored) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.note_version_restored))
                }
            } finally {
                noteDetailsBusyMutableStateFlow.value = false
            }
        }
    }

    fun setNoteMediaStorage(noteId: Long, mode: NoteMediaStorage) {
        viewModelScope.launch {
            noteDetailsBusyMutableStateFlow.value = true
            try {
                if (driveSync != null) {
                    driveSync.applyNoteMediaStorage(noteId, mode)
                } else {
                    noteRepository.setNoteMediaStorage(noteId, mode)
                }
            } finally {
                noteDetailsBusyMutableStateFlow.value = false
            }
        }
    }

    fun downloadAttachmentLocally(noteId: Long, storedName: String) {
        val sync = driveSync ?: return
        viewModelScope.launch {
            noteDetailsBusyMutableStateFlow.value = true
            try {
                val ok = sync.downloadAttachmentLocally(storedName, noteId)
                noteeManager.triggerNoteeSnackBar(
                    NativeText.ResourceText(if (ok) Res.string.snackbar_media_downloaded_local else Res.string.snackbar_media_download_failed)
                )
            } finally {
                noteDetailsBusyMutableStateFlow.value = false
            }
        }
    }

    fun removeAttachmentLocally(noteId: Long, storedName: String) {
        val sync = driveSync ?: return
        viewModelScope.launch {
            noteDetailsBusyMutableStateFlow.value = true
            try {
                val ok = sync.evictAttachmentLocally(storedName, noteId)
                noteeManager.triggerNoteeSnackBar(
                    NativeText.ResourceText(if (ok) Res.string.snackbar_media_freed_local else Res.string.snackbar_media_free_failed)
                )
            } finally {
                noteDetailsBusyMutableStateFlow.value = false
            }
        }
    }

    private suspend fun readAttachmentBytesForDownload(storedName: String, noteId: Long?): ByteArray? =
        withContext(IoDispatcher) {
            if (noteId != null) {
                vault?.let { v ->
                    v.containerOfNote(noteId)?.uuid?.let { cUuid ->
                        v.shownPathOf(cUuid, storedName)?.let { v.openPicture(it) }?.let { return@withContext it }
                    }
                }
            }
            fileStorageManager?.let { storage ->
                val permPath = "${storage.getStoragePath()}/$storedName"
                if (storage.fileExists(permPath)) storage.readFile(permPath)?.let { return@withContext it }
                if (storage.tempFileExists(storedName)) storage.readFile("${storage.getTempStoragePath()}/$storedName")?.let { return@withContext it }
            }
            vault?.let { v ->
                for (cUuid in v.state.value.open) {
                    v.shownPathOf(cUuid, storedName)?.let { v.openPicture(it) }?.let { return@withContext it }
                }
            }
            driveSync?.readAttachmentBytesForExport(storedName, noteId)
        }

    fun saveAttachmentCopy(noteId: Long, item: NoteDetailsAttachmentItem) {
        viewModelScope.launch {
            noteDetailsBusyMutableStateFlow.value = true
            try {
                val bytes = readAttachmentBytesForDownload(item.storedName, noteId)
                if (bytes == null) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                    return@launch
                }
                val ext = item.extension.ifBlank { "bin" }
                val base = item.displayName.substringBeforeLast('.').ifBlank { item.storedName.substringBeforeLast('.') }
                if (fileSaver.saveFile(bytes, base, ext)) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_saved))
                }
            } finally {
                noteDetailsBusyMutableStateFlow.value = false
            }
        }
    }

    private val defaultAccentStateFlow = userPreferencesRepository.userPreferencesFlow
        .map { it.accentColor }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AccentColor.Coral,
        )

    private val defaultDarkBackgroundStateFlow = userPreferencesRepository.userPreferencesFlow
        .map { it.darkBackground }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = DarkBackground.Graphite,
        )

    // The explorer's favourites filter, backed by the stored preference
    val favouritesOnlyStateFlow: StateFlow<Boolean> =
        userPreferencesRepository.userPreferencesFlow
            .map { it.explorerFavouritesOnly }
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = false
            )

    val isOpenNoteFavoriteStateFlow: StateFlow<Boolean> =
        combine(
            noteEditorSession.editorStateFlow.map { it.noteId }.distinctUntilChanged(),
            noteRepository.getFavoriteNotesFlow()
        ) { openNoteId, favorites ->
            openNoteId != null && favorites.any { it.id == openNoteId }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    private val explorerToolItems = listOf(
        ToolbarItem(
            icon = ActionbarIconPack.BoxPlus,
            labelResourceId = Res.string.explorer_tool_new_container,
            action = { onActionClick(ActionBarAction.CreateNewContainer) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.FolderPlus,
            labelResourceId = Res.string.explorer_tool_new_folder,
            action = { onActionClick(ActionBarAction.CreateNewFolder) }
        ),
        // After the container and the folder, the note: the three things the tree holds, made from
        // the same place (the owner, 12 November)
        ToolbarItem(
            icon = NoteeIconPack.FilePlus2,
            labelResourceId = Res.string.action_item_new_note,
            action = { onActionClick(ActionBarAction.CreateNewNote) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Files,
            labelResourceId = Res.string.explorer_tool_copy,
            action = { onActionClick(ActionBarAction.CopyExplorerSelectedItem) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Cut,
            labelResourceId = Res.string.explorer_tool_cut,
            action = { onActionClick(ActionBarAction.CutExplorerSelectedItem) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.ClipboardPaste,
            labelResourceId = Res.string.explorer_tool_paste,
            action = { onActionClick(ActionBarAction.PasteExplorerSelectedItem) }
        ),
        ToolbarItem(
            isSpacer = true,
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Pencil,
            labelResourceId = Res.string.explorer_tool_rename,
            action = { onActionClick(ActionBarAction.EditExplorerSelectedItem) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Trash,
            labelResourceId = Res.string.explorer_tool_delete,
            action = { onActionClick(ActionBarAction.DeleteExplorerSelectedItem) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.ArrowMoveUp,
            labelResourceId = Res.string.explorer_tool_move_up,
            action = { onActionClick(ActionBarAction.MoveExplorerSelectedItemUp) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.ArrowMoveDown,
            labelResourceId = Res.string.explorer_tool_move_down,
            action = { onActionClick(ActionBarAction.MoveExplorerSelectedItemDown) }
        ),
        ToolbarItem(
            isSpacer = true,
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Focus2,
            labelResourceId = Res.string.explorer_tool_show_open_note,
            action = { onActionClick(ActionBarAction.FocusSelectedExplorerElementOnExplorer) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.Selector,
            labelResourceId = Res.string.explorer_tool_expand_all,
            action = { onActionClick(ActionBarAction.ExpandAllExplorerItems) }
        ),
        ToolbarItem(
            icon = ActionbarIconPack.SelectorInverted,
            labelResourceId = Res.string.explorer_tool_collapse_all,
            action = { onActionClick(ActionBarAction.CollapseAllExplorerItems) }
        )
    )

    val actionBarUiState: ActionBarUiState
        get() = ActionBarUiState(
            actionStateItems = actionStateItems(
                isOpenNoteFavorite = isOpenNoteFavoriteStateFlow.value,
                isAgendaOpen = isAgendaOpenStateFlow.value,
                isNotesMapOpen = isNotesMapOpenStateFlow.value,
                isComicLibraryOpen = isComicLibraryOpenStateFlow.value,
                onActionClick = ::onActionClick
            ),
            explorerToolItem = explorerToolItems,
            onActionClick = ::onActionClick,
            explorerEventSharedFlow = explorerEventSharedFlow,
            spacesTreeStateFlow = spacesTreeStateFlow,
            defaultAccentStateFlow = defaultAccentStateFlow,
            primaryDriveEmailStateFlow = primaryDriveEmailStateFlow,
            secondaryDriveEmailsStateFlow = secondaryDriveEmailsStateFlow,
            favouritesOnlyStateFlow = favouritesOnlyStateFlow,
            explorerClipboardStateFlow = explorerClipboardStateFlow,
            explorerSelectionStateFlow = explorerSelectionStateFlow,
            explorerPickingStateFlow = explorerPickingStateFlow,
            isSettingsOpenStateFlow = isSettingsOpenStateFlow,
            onCloseSettings = ::closeSettings,
            isExplorerOpenStateFlow = noteeManager.isExplorerOpenStateFlow,
            onExplorerOpenChange = noteeManager::setExplorerOpen,
            openNoteIdStateFlow = openNoteIdStateFlow,
            noteToRevealStateFlow = noteToRevealMutableStateFlow,
            onNoteRevealed = { noteToRevealMutableStateFlow.value = null },
            isAnyDriveConnectedStateFlow = isAnyDriveConnectedStateFlow,
            isDriveSyncAvailableStateFlow = isDriveSyncAvailableStateFlow,
            isDriveSyncingStateFlow = isDriveSyncingStateFlow,
            canShareCurrentNotePubliclyStateFlow = canShareCurrentNotePubliclyStateFlow,
            currentNoteSharedOutStateFlow = currentNoteSharedOutStateFlow,
            sharedOutMapStateFlow = sharedOutMapStateFlow,
            sharedWithMeTreeStateFlow = sharedWithMeTreeStateFlow,
            isSyncingSharedStateFlow = isSyncingSharedStateFlow,
            isSharingPubliclyStateFlow = isSharingPubliclyStateFlow,
            sharingExplorerKeyStateFlow = sharingExplorerKeyMutableStateFlow.asStateFlow(),
            lanPeersStateFlow = lanPeersStateFlow,
            lanRoomStatusStateFlow = lanRoomStatusStateFlow,
            lanProtectedRoomUuidsStateFlow = lanProtectedRoomUuidsStateFlow,
            lanRoomAuthRequiredStateFlow = lanRoomAuthRequiredStateFlow,
            installedBrowsersStateFlow = installedBrowsersStateFlow,
            linkBrowserOverridesStateFlow = linkBrowserPreferences.overridesFlow,
            deepSearchCorpusStateFlow = deepSearchCorpusStateFlow,
            onToggleFavouritesOnly = {
                viewModelScope.launch {
                    userPreferencesRepository.setExplorerFavouritesOnly(!favouritesOnlyStateFlow.value)
                }
            },
        )

    fun onActionClick(actionBarAction: ActionBarAction) {

        when (actionBarAction) {

            // ---- MOBILE ONLY ----

            ActionBarAction.OnToggleSwitchViewButtonClicked -> {
                if (isAgendaOpenMutableStateFlow.value) {
                    mobileAgendaModeMutableStateFlow.value = when (mobileAgendaModeMutableStateFlow.value) {
                        AgendaMobileMode.Day -> AgendaMobileMode.Week
                        AgendaMobileMode.Week -> AgendaMobileMode.Day
                    }
                } else {
                    togglePane()
                }
            }

            ActionBarAction.OnToggleDrawerButtonClicked -> {

                explorerElementSelectedMutableStateFlow.value = null
                explorerSelectionMutableStateFlow.value = emptySet()
                explorerPickingMutableStateFlow.value = false
                emitExplorerEvent(ExplorerEvent.UnselectNode)

                viewModelScope.launch {
                    _twoPaneLayoutEventMutableSharedFlow.emit(TwoPaneEvent.ToggleDrawerOpening)
                }
            }

            ActionBarAction.CloseDrawer -> closeDrawer()

            // ---- ACTIONS ITEMS ----
            ActionBarAction.OpenNoteeSettings -> openSettings()
            ActionBarAction.OpenFilesLibrary -> noteeManager.requestFilesLibrary()
            ActionBarAction.OpenAgenda -> toggleAgenda()
            ActionBarAction.OpenNotesMap -> toggleNotesMap()
            ActionBarAction.OpenComicLibrary -> toggleComicLibrary()
            ActionBarAction.OpenLocalTranslator -> openLocalTranslator()
            //---
            ActionBarAction.BookmarkCurrentNote -> {
                val openNoteId = noteEditorSession.editorStateFlow.value.noteId
                if (openNoteId != null) {
                    viewModelScope.launch {
                        val currentNote = noteRepository.getNoteById(openNoteId).first()
                        if (currentNote != null) {
                            noteRepository.setFavorite(openNoteId, !currentNote.isFavorite)
                        }
                    }
                } else {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_open_note_to_bookmark))
                }
            }
            ActionBarAction.CreateNewNote -> {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                viewModelScope.launch {
                    spaceSwitchJob?.join()
                    // A container or folder highlighted in the explorer takes the note; otherwise the
                    // open note's place, or the active Space's default folder/container (creating a
                    // "Notes" folder if the Space is still empty).
                    val selected = explorerElementSelectedStateFlow.value
                    val selectedPlace = when (selected) {
                        is ContainerElement -> selected.notePlace.takeUnless { selected.isLocked }
                        is FolderElement -> selected.notePlace
                        is NoteElement -> selected.notePlace
                        null -> null
                    }
                    val place = selectedPlace
                        ?: noteEditorSession.editorStateFlow.value.place
                        ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)

                    if (place != null) {
                        createNewNoteAt(place)
                    } else {
                        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_folder_selected))
                    }
                }
            }
            is ActionBarAction.CreateNewNoteIn -> {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                createNewNoteAt(actionBarAction.place)
            }
            ActionBarAction.CreateNewWhiteboard -> {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                createWhiteboardNote(explicitPlace = null)
            }
            is ActionBarAction.CreateNewWhiteboardIn -> {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                createWhiteboardNote(explicitPlace = actionBarAction.place)
            }
            is ActionBarAction.SetContainerColor -> {
                viewModelScope.launch { noteRepository.setContainerColor(actionBarAction.containerId, actionBarAction.color) }
            }
            is ActionBarAction.ContainerEncryption -> {
                val dialogs = containerDialogs ?: return
                val container = actionBarAction.container
                when (actionBarAction.action) {
                    EncryptionAction.Encrypt -> dialogs.encrypt(container)
                    EncryptionAction.Lock -> dialogs.lock(container)
                    EncryptionAction.Unlock -> dialogs.unlock(container)
                    EncryptionAction.ChangePassword -> dialogs.changePassword(container)
                    EncryptionAction.RemoveEncryption -> dialogs.removeEncryption(container)
                    EncryptionAction.ResumeEncryption -> dialogs.resumeEncryption(container)
                    EncryptionAction.EnableSystemUnlock -> dialogs.enableSystemUnlock(container)
                    EncryptionAction.DisableSystemUnlock -> dialogs.disableSystemUnlock(container)
                }
            }
            is ActionBarAction.CreateKeychainEntryIn -> {
                viewModelScope.launch {
                    if (containerDialogs?.vault?.isKeychain(com.melanoxy.noteelus.core.database.model.NotePlace.Container(actionBarAction.containerId)) != true) return@launch
                    val fid = actionBarAction.folderId
                    if (fid != null) noteEditorSession.selectFolder(fid) else noteEditorSession.selectContainer(actionBarAction.containerId)
                    keychainUiTriggerMutableStateFlow.value = KeychainUiTrigger.CreateNewEntry(actionBarAction.containerId, fid)
                }
                closeDrawer()
            }
            is ActionBarAction.OpenKeychainAudit -> {
                viewModelScope.launch {
                    if (containerDialogs?.vault?.isKeychain(com.melanoxy.noteelus.core.database.model.NotePlace.Container(actionBarAction.containerId)) != true) return@launch
                    noteEditorSession.selectContainer(actionBarAction.containerId)
                    keychainUiTriggerMutableStateFlow.value = KeychainUiTrigger.OpenAudit(actionBarAction.containerId)
                }
                closeDrawer()
            }
            is ActionBarAction.ImportKeychainCsv -> {
                viewModelScope.launch {
                    if (containerDialogs?.vault?.isKeychain(com.melanoxy.noteelus.core.database.model.NotePlace.Container(actionBarAction.containerId)) != true) return@launch
                    noteEditorSession.selectContainer(actionBarAction.containerId)
                    keychainUiTriggerMutableStateFlow.value = KeychainUiTrigger.OpenImportCsv(actionBarAction.containerId)
                }
                closeDrawer()
            }
            is ActionBarAction.OpenKeychainContainer -> {
                if (isSettingsOpenStateFlow.value) closeSettings()
                viewModelScope.launch {
                    val targetSpaceId = actionBarAction.spaceId
                    if (targetSpaceId != null && spacesTreeStateFlow.value.activeSpaceId != targetSpaceId) {
                        noteRepository.selectSpace(targetSpaceId, reopenLastNote = false)
                    }
                    val container = actionBarAction.container
                    if (actionBarAction.isLocked) {
                        containerDialogs?.unlock(container) {
                            viewModelScope.launch { noteEditorSession.selectContainer(container.id) }
                        }
                    } else {
                        noteEditorSession.selectContainer(container.id)
                    }
                }
                closeDrawer()
            }
            ActionBarAction.CreateNewContainer -> createContainer()
            ActionBarAction.DownloadCurrentFolder -> downloadCurrentFolder()
            ActionBarAction.DownloadCurrentNote -> downloadCurrentNote()
            ActionBarAction.ImportNote -> importNotes()
            ActionBarAction.ExportCurrentNoteAsImage -> openNoteExportPreview(NoteExportFormat.Jpg)
            ActionBarAction.ExportCurrentNoteAsPdf -> openNoteExportPreview(NoteExportFormat.Pdf)
            ActionBarAction.ShareCurrentNote -> shareCurrentNote()
            ActionBarAction.EmailCurrentNote -> openEmailCurrentNoteDialog()
            is ActionBarAction.EmailExplorerElement -> emailExplorerElement(actionBarAction.element)
            ActionBarAction.ShareCurrentNoteByLink -> shareNoteByLink { outgoingOpenNote() }
            is ActionBarAction.ShareNoteByLink -> shareNoteByLink { outgoingNoteOf(actionBarAction.element) }

            // ---- PUBLIC GOOGLE DRIVE SHARING ----

            is ActionBarAction.ShareNotePublicly -> {
                val noteId = noteEditorSession.editorStateFlow.value.noteId ?: return
                sharePublicly(SHARED_KIND_NOTE, noteId, actionBarAction.accessMode)
            }
            is ActionBarAction.ShareExplorerElementPublicly -> {
                when (val el = actionBarAction.element) {
                    is NoteElement -> sharePublicly(SHARED_KIND_NOTE, el.id, actionBarAction.accessMode)
                    is FolderElement -> sharePublicly(SHARED_KIND_FOLDER, el.id, actionBarAction.accessMode)
                    is ContainerElement -> sharePublicly(SHARED_KIND_CONTAINER, el.id, actionBarAction.accessMode)
                }
            }
            is ActionBarAction.SetPublicShareMode -> setPublicShareMode(actionBarAction.out, actionBarAction.accessMode)
            is ActionBarAction.OpenAddCollaboratorDialog -> openAddCollaboratorDialog(actionBarAction.out)
            is ActionBarAction.CopyPublicShareUrl -> copyShareUrlAndNotify(actionBarAction.url)
            is ActionBarAction.CopyCollaboratorReturnLink -> copyCollaboratorReturnLink(actionBarAction.linkId)
            is ActionBarAction.StopPublicSharing -> stopPublicSharing(actionBarAction.out)
            ActionBarAction.OpenConnectSharedLinkDialog -> openConnectSharedLinkDialog()
            is ActionBarAction.ConnectSharedLink -> connectSharedLink(actionBarAction.rawUrlOrId)
            ActionBarAction.SyncAllSharedLinks -> {
                viewModelScope.launch { sharedDriveService?.syncAllSharedLinks() }
            }
            ActionBarAction.SyncDriveNow -> {
                viewModelScope.launch { driveSync?.syncNow() }
            }
            is ActionBarAction.SyncSharedLink -> {
                viewModelScope.launch { sharedDriveService?.syncSharedLink(actionBarAction.linkId) }
            }
            is ActionBarAction.DuplicateSharedItemToSpace -> duplicateSharedLinkToSpace(actionBarAction.linkId)
            is ActionBarAction.DuplicateSharedNoteToSpace -> duplicateSharedNoteToSpace(actionBarAction.noteId)
            is ActionBarAction.DisconnectSharedLink -> {
                viewModelScope.launch {
                    sharedDriveService?.disconnectSharedLink(actionBarAction.linkId)
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.shared_with_me_disconnected))
                }
            }
            is ActionBarAction.OpenSharedNote -> {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                viewModelScope.launch {
                    noteRepository.openNoteAcrossSpaces(actionBarAction.noteId)
                    if (!isDesktop) closeDrawer()
                }
            }

            // ---- EXPLORER ----

            is ActionBarAction.SelectExplorerItem -> {

                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                explorerElementSelectedMutableStateFlow.value = actionBarAction.explorerElement

                when (actionBarAction.explorerElement) {
                    // Locked: a click asks for its password, and nothing of it becomes the open place
                    is ContainerElement -> if ((actionBarAction.explorerElement as ContainerElement).isLocked) {
                        val key = actionBarAction.explorerElement.key
                        containerDialogs?.unlock((actionBarAction.explorerElement as ContainerElement).containerEntity) { emitExplorerEvent(ExplorerEvent.ExpandOnceOpen(key)) }
                    } else {
                        viewModelScope.launch {
                            noteEditorSession.selectContainer(actionBarAction.explorerElement.id)
                        }
                    }
                    is FolderElement -> {
                        viewModelScope.launch {
                            noteEditorSession.selectFolder((actionBarAction.explorerElement as FolderElement).folderEntity.id)
                        }
                    }
                    is NoteElement -> {
                        viewModelScope.launch {
                            noteEditorSession.openNote((actionBarAction.explorerElement as NoteElement).noteEntity.id, actionBarAction.withItsCaret)
                        }
                    }
                }
            }

            is ActionBarAction.ExplorerHighlightChanged -> {
                explorerElementSelectedMutableStateFlow.value = actionBarAction.explorerElement
            }

            ActionBarAction.CreateNewFolder -> {

                val folderNameMutableStateFlow = MutableStateFlow("")
                // In the highlighted container, or in the container of the highlighted row
                val containerId = explorerElementSelectedStateFlow.value?.folderLevel

                noteeManager.triggerNoteeDialogBox(
                    noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                        topCenterImageVector = ActionbarIconPack.FolderPlus,
                        dialogTitleResourceId = Res.string.dialog_box_title_create_new_folder,
                        dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                        confirmTextResourceId = Res.string.dialog_box_confirm_button,
                        onConfirmation = {

                            if (folderNameMutableStateFlow.value.isEmpty()) {
                                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
                            } else {
                                noteRepository.createFolder(
                                    FolderEntity(
                                        name = folderNameMutableStateFlow.value,
                                        updatedInstant = Clock.System.now(),
                                        containerId = containerId,
                                    )
                                )

                            }
                        },
                        additionalContent = {
                            NoteeOutlinedTextField(
                                textFieldValueMutableStateFlow = folderNameMutableStateFlow,
                                labelResourceId = Res.string.dialog_box_hint_folder_name
                            )
                        }
                    )
                )
            }

            ActionBarAction.ExpandAllExplorerItems -> {
                emitExplorerEvent(ExplorerEvent.ExpandAllExplorerItems)
            }

            ActionBarAction.CollapseAllExplorerItems -> {
                emitExplorerEvent(ExplorerEvent.CollapseAllExplorerItems)
            }

            ActionBarAction.CopyExplorerSelectedItem -> rememberSelectedExplorerItem(isCut = false)
            ActionBarAction.CutExplorerSelectedItem -> rememberSelectedExplorerItem(isCut = true)
            ActionBarAction.PasteExplorerSelectedItem -> pasteExplorerItem()
            ActionBarAction.MoveExplorerSelectedItemUp -> moveSelectedExplorerItem(MoveDirection.Up)
            ActionBarAction.MoveExplorerSelectedItemDown -> moveSelectedExplorerItem(MoveDirection.Down)
            is ActionBarAction.DropExplorerItems -> dropExplorerRows(actionBarAction.rows, actionBarAction.drop)
            is ActionBarAction.SetExplorerSelection -> explorerSelectionMutableStateFlow.value = actionBarAction.keys
            is ActionBarAction.SetExplorerPicking -> {
                explorerPickingMutableStateFlow.value = actionBarAction.isOn
                if (!actionBarAction.isOn) explorerSelectionMutableStateFlow.value = emptySet()
            }
            is ActionBarAction.SetFavouriteExplorerSelection -> viewModelScope.launch {
                val notes = explorerTargets().filterIsInstance<NoteElement>()
                notes.forEach { noteRepository.setFavorite(it.id, actionBarAction.isFavorite) }
            }
            is ActionBarAction.MoveExplorerSelectionInto -> moveExplorerSelectionInto(actionBarAction.target)
            ActionBarAction.DeleteExplorerSelectedItem -> {
                if (explorerSelectionMutableStateFlow.value.isNotEmpty()) return confirmRowsDeletion()
                confirmDeletionOf(explorerElementSelectedStateFlow.value)
            }

            ActionBarAction.EditExplorerSelectedItem -> {

                val selectedTarget = explorerElementSelectedStateFlow.value
                if(selectedTarget == null) {

                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_item_selected_in_explorer))

                } else {

                    val folderNameMutableStateFlow = MutableStateFlow(selectedTarget.name)

                    noteeManager.triggerNoteeDialogBox(
                        noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                            topCenterImageVector = ActionbarIconPack.Pencil,
                            dialogTitleResourceId = Res.string.dialog_box_title_edit_explorer_element_name,
                            dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                            confirmTextResourceId = Res.string.dialog_box_confirm_button,
                            onConfirmation = {

                                if (folderNameMutableStateFlow.value.isEmpty()) {
                                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
                                } else {

                                    viewModelScope.launch {

                                        when(selectedTarget) {

                                            is ContainerElement -> noteRepository.renameContainer(selectedTarget.id, folderNameMutableStateFlow.value)

                                            is FolderElement -> noteRepository.renameFolder(selectedTarget.id, folderNameMutableStateFlow.value)

                                            is NoteElement -> noteRepository.renameNote(selectedTarget.id, folderNameMutableStateFlow.value)

                                        }

                                    }

                                }

                            },
                            additionalContent = {
                                NoteeOutlinedTextField(
                                    textFieldValueMutableStateFlow = folderNameMutableStateFlow,
                                    labelResourceId = Res.string.dialog_box_hint_rename_explorer_element,
                                    selectAllOnStart = true,
                                )
                            }
                        )
                    )
                }
            }
            ActionBarAction.FocusSelectedExplorerElementOnExplorer -> {
                val keys = explorerKeysOf(noteEditorSession.editorStateFlow.value)
                if (keys.isNotEmpty()) emitExplorerEvent(ExplorerEvent.FocusElement(keys))
            }

            // A tab's note, highlighted as the explorer's menu highlights its row, then the
            // explorer's own dialog
            is ActionBarAction.RenameNote -> withNoteHighlighted(actionBarAction.noteId) {
                onActionClick(ActionBarAction.EditExplorerSelectedItem)
            }
            is ActionBarAction.RenameNoteDirectly -> {
                if (actionBarAction.noteId in readOnlyNoteIdsStateFlow.value) return
                val trimmed = actionBarAction.newTitle.trim()
                if (trimmed.isEmpty()) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
                } else {
                    viewModelScope.launch {
                        noteRepository.renameNote(actionBarAction.noteId, trimmed)
                    }
                }
            }
            is ActionBarAction.DeleteNote -> withNoteHighlighted(actionBarAction.noteId) {
                onActionClick(ActionBarAction.DeleteExplorerSelectedItem)
            }
            is ActionBarAction.ToggleFavouriteNote -> viewModelScope.launch {
                val note = noteRepository.getNoteById(actionBarAction.noteId).first() ?: return@launch
                noteRepository.setFavorite(note.id, !note.isFavorite)
            }
            // The panel or the drawer opens, then the explorer opens the rows down to the note
            is ActionBarAction.RevealNote -> viewModelScope.launch {
                val spacesTree = noteRepository.getSpacesMetadataTreeFlow().first()
                val element = if (spacesTree.spaces.isEmpty()) {
                    explorerElementsOf(noteRepository.getNotesMetadataTreeFlow().first()).noteElement(actionBarAction.noteId) ?: return@launch
                } else {
                    val matchBranch = spacesTree.spaces.firstOrNull { branch ->
                        explorerElementsOf(branch.tree).noteElement(actionBarAction.noteId) != null
                    } ?: return@launch
                    if (matchBranch.space.id != noteRepository.activeSpaceIdFlow.value) {
                        noteRepository.selectSpace(matchBranch.space.id, reopenLastNote = false)
                    }
                    explorerElementsOf(matchBranch.tree).noteElement(actionBarAction.noteId) ?: return@launch
                }
                closeSettings()
                noteToRevealMutableStateFlow.value = element.keysFromTheRoot
                _twoPaneLayoutEventMutableSharedFlow.emit(TwoPaneEvent.OpenDrawer)
            }
            is ActionBarAction.DuplicateNote -> duplicateNote(actionBarAction.noteId)
            is ActionBarAction.OpenNoteDetails -> {
                noteDetailsNoteIdMutableStateFlow.value = actionBarAction.noteId
            }
            is ActionBarAction.OpenNoteIconPicker -> {
                openNoteIconPicker(actionBarAction.noteIds)
            }
            is ActionBarAction.RestorePreviousNoteVersion -> {
                restoreNoteVersion(actionBarAction.noteId)
            }
            is ActionBarAction.SetNoteMediaStorage -> {
                setNoteMediaStorage(actionBarAction.noteId, actionBarAction.mode)
            }
            is ActionBarAction.SetLinkBrowser -> {
                linkBrowserPreferences.setChoice(actionBarAction.scope, actionBarAction.uuid, actionBarAction.choice)
            }

            // ---- SPACES ----
            is ActionBarAction.SelectSpace -> {
                explorerElementSelectedMutableStateFlow.value = null
                explorerSelectionMutableStateFlow.value = emptySet()
                spaceSwitchJob = viewModelScope.launch {
                    val reopen = userPreferencesRepository.userPreferencesFlow.first().reopenLastNoteAtLaunch
                    noteRepository.selectSpace(actionBarAction.spaceId, reopenLastNote = reopen)
                }
            }
            is ActionBarAction.SelectSpaceAndOpenNote -> viewModelScope.launch {
                closeAgenda()
                closeNotesMap()
                closeComicLibrary()
                noteRepository.openNoteAcrossSpaces(actionBarAction.noteId, withItsCaret = actionBarAction.withItsCaret)
            }
            ActionBarAction.CreateNewSpace -> createSpaceDialog()
            is ActionBarAction.RenameSpace -> renameSpaceDialog(actionBarAction.spaceId)
            is ActionBarAction.SetSpaceAccentColor -> viewModelScope.launch {
                noteRepository.setSpaceAccentColor(actionBarAction.spaceId, actionBarAction.color)
            }
            is ActionBarAction.SetSpaceDriveAccount -> viewModelScope.launch {
                switchSpaceDriveAccountWithConfirm(actionBarAction.spaceId, actionBarAction.email)
            }
            is ActionBarAction.AddSecondaryDriveAccountForSpace -> viewModelScope.launch {
                val auth = driveAuth
                if (auth == null || auth.account.value is com.melanoxy.noteelus.core.drive.DriveAccount.NotSetUp) {
                    openSettings()
                    return@launch
                }
                val email = auth.signInSecondary()
                if (!email.isNullOrBlank()) {
                    switchSpaceDriveAccountWithConfirm(actionBarAction.spaceId, email)
                }
            }
            is ActionBarAction.ReorderSpaces -> viewModelScope.launch {
                noteRepository.reorderSpaces(actionBarAction.orderedIds)
            }
            is ActionBarAction.DownloadSpaceZip -> downloadSpaceZip(actionBarAction.spaceId)
            is ActionBarAction.DeleteSpace -> confirmSpaceDeletion(actionBarAction.spaceId)
            is ActionBarAction.MoveElementToSpace -> moveOrCopyRowsToSpace(listOf(actionBarAction.element), actionBarAction.targetSpaceId, isCopy = false)
            is ActionBarAction.CopyElementToSpace -> moveOrCopyRowsToSpace(listOf(actionBarAction.element), actionBarAction.targetSpaceId, isCopy = true)
            is ActionBarAction.DropExplorerItemsOnSpace -> moveOrCopyRowsToSpace(actionBarAction.rows, actionBarAction.targetSpaceId, isCopy = false)
            is ActionBarAction.CreateLanSpace -> createLanSpace(actionBarAction.peer)
            is ActionBarAction.JoinLanRoom -> joinLanRoom(actionBarAction.room, actionBarAction.peer)
            is ActionBarAction.LeaveLanSpace -> leaveLanSpace(actionBarAction.spaceId)
            is ActionBarAction.ManageLanSpacePassword -> manageLanSpacePasswordDialog(actionBarAction.spaceId)
            is ActionBarAction.UnlockLanSpace -> unlockLanSpaceDialog(actionBarAction.spaceId)
            is ActionBarAction.SendNoteToLanPeer -> sendNoteToLanPeer(actionBarAction.noteId, actionBarAction.peer)
            is ActionBarAction.SendDiskFilesToLanPeer -> sendDiskFilesToLanPeer(actionBarAction.peer)
        }

    }

    // Importer and Télécharger, from the click to their message, one at a time: the system shows
    // one dialog at a time, and iOS loses the first one under a second. A click while one is up
    // does nothing. Read and written on the main thread only
    private var fileDialogJob: Job? = null

    private fun launchWithFileDialog(block: suspend () -> Unit) {
        if (fileDialogJob?.isActive == true) return
        fileDialogJob = viewModelScope.launch { block() }
    }

    // The open note as « <titre>.md », its text as it is. The save on the way writes the last
    // keys, and makes a draft with text a note: only an empty draft is « Sans titre.md »
    private fun downloadCurrentNote() {
        if (activeKeychainStateFlow.value != null) {
            showSnackbar(Res.string.keychain_export_blocked)
            return
        }
        launchWithFileDialog {
            noteEditorSession.flush()
            val open = noteEditorSession.editorStateFlow.value // one value: its id goes with its text
            val noteEntity = open.noteId?.let { noteRepository.getNoteById(it).first() }
            val title = noteEntity?.title ?: ""
            val modifiedAt = noteEntity?.updatedInstant ?: Clock.System.now()
            val untitled = getString(Res.string.file_name_untitled)
            val content = open.textFieldValue.text
            val notEncrypted = open.place?.let { noteRepository.isEncryptedPlace(it) } == true
            val zipEntries = zipEntriesOfNoteWithMedia(
                folderName = fileNameFor(title, untitled, "zip"),
                mdFileName = fileNameFor(title, untitled, "md"),
                noteId = open.noteId,
                content = content,
                modifiedAt = modifiedAt,
                readAttachment = ::readAttachmentBytesForDownload,
            )
            if (zipEntries != null) {
                saveFile(
                    bytes = { zipOf(zipEntries) },
                    baseName = fileNameFor(title, untitled, "zip"),
                    extension = "zip",
                    savedMessage = Res.string.snackbar_note_downloaded,
                    notEncrypted = notEncrypted,
                )
            } else {
                saveFile(
                    bytes = { content.encodeToByteArray() },
                    baseName = fileNameFor(title, untitled, "md"),
                    extension = "md",
                    savedMessage = Res.string.snackbar_note_downloaded,
                    notEncrypted = notEncrypted,
                )
            }
        }
    }

    // ---- EXPORT PREVIEW & CUSTOMIZATION ----

    private val exportPreviewMutableStateFlow = MutableStateFlow<NoteExportDialogState?>(null)
    val exportPreviewStateFlow: StateFlow<NoteExportDialogState?> = exportPreviewMutableStateFlow.asStateFlow()

    private var exportPreviewJob: Job? = null
    private var jpgEstimateJob: Job? = null

    private fun exportColorsFor(theme: ExportTheme) =
        if (theme == ExportTheme.Dark) {
            darkNoteeColors(defaultDarkBackgroundStateFlow.value, defaultAccentStateFlow.value)
        } else {
            lightNoteeColors(defaultAccentStateFlow.value)
        }

    // Opens the customizable print-style export preview modal for the open note
    private fun openNoteExportPreview(format: NoteExportFormat) {
        if (activeKeychainStateFlow.value != null) {
            showSnackbar(Res.string.keychain_export_blocked)
            return
        }
        if (fileDialogJob?.isActive == true) return
        viewModelScope.launch {
            noteEditorSession.flush()
            val open = noteEditorSession.editorStateFlow.value
            if (open.textFieldValue.text.isBlank()) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_note_empty))
                return@launch
            }
            val title = open.noteId?.let { noteRepository.getNoteById(it).first()?.title } ?: ""
            val options = withContext(Dispatchers.Default) {
                exportPreferences.load(format).copy(format = format, pageRangeText = "")
            }
            val untitled = getString(Res.string.file_name_untitled)
            val baseName = fileNameFor(title, untitled, format.extension)
            exportPreviewJob?.cancel()
            jpgEstimateJob?.cancel()
            exportPreviewMutableStateFlow.value = NoteExportDialogState(
                open = open,
                noteTitle = title,
                fileBaseName = baseName,
                options = options,
                isRendering = true,
            )
            renderExportPreview(debounceMillis = 0L)
        }
    }

    fun updateNoteExportOptions(transform: (NoteExportOptions) -> NoteExportOptions) {
        val current = exportPreviewMutableStateFlow.value ?: return
        if (current.isExporting) return
        val oldOptions = current.options
        val newOptions = transform(oldOptions)
        if (newOptions == oldOptions) return

        viewModelScope.launch(Dispatchers.Default) { exportPreferences.save(newOptions) }

        val needsNewCapture = newOptions.captureSignature() != oldOptions.captureSignature()
        val formatChanged = newOptions.format != oldOptions.format
        if (needsNewCapture) {
            jpgEstimateJob?.cancel()
            val shouldDebounce = newOptions.format == oldOptions.format &&
                newOptions.copy(
                    textScale = oldOptions.textScale,
                    customPdfWidthMm = oldOptions.customPdfWidthMm,
                    customPdfHeightMm = oldOptions.customPdfHeightMm,
                    customJpgWidthPx = oldOptions.customJpgWidthPx,
                ) == oldOptions
            exportPreviewMutableStateFlow.update { state ->
                if (state == null) return@update null
                state.copy(
                    options = newOptions,
                    isRendering = true,
                    previewFailed = false,
                    cachedJpgBytes = null,
                )
            }
            if (formatChanged) {
                viewModelScope.launch {
                    val untitled = getString(Res.string.file_name_untitled)
                    val newBase = fileNameFor(current.noteTitle, untitled, newOptions.format.extension)
                    exportPreviewMutableStateFlow.update { it?.copy(fileBaseName = newBase) }
                }
            }
            renderExportPreview(debounceMillis = if (shouldDebounce) 200L else 0L)
        } else if (newOptions.format == NoteExportFormat.Pdf) {
            jpgEstimateJob?.cancel()
            exportPreviewMutableStateFlow.update { state ->
                if (state == null) return@update null
                val applied = applyPdfLayout(state.copy(options = newOptions))
                applied
            }
        } else {
            exportPreviewMutableStateFlow.update { state ->
                state?.copy(options = newOptions, cachedJpgBytes = null)
            }
            val raster = current.raster
            if (newOptions.jpgQuality != oldOptions.jpgQuality && raster != null) {
                scheduleJpgSizeEstimate(raster, newOptions.jpgQuality, debounceMillis = 80L)
            }
        }
    }

    fun resetNoteExportOptions() {
        updateNoteExportOptions { it.resetForFormat() }
    }

    fun retryNoteExportPreview() {
        val current = exportPreviewMutableStateFlow.value ?: return
        if (current.isExporting) return
        exportPreviewMutableStateFlow.update { it?.copy(isRendering = true, previewFailed = false) }
        renderExportPreview(debounceMillis = 0L)
    }

    fun dismissNoteExport() {
        val current = exportPreviewMutableStateFlow.value ?: return
        if (current.isExporting) return
        exportPreviewJob?.cancel()
        jpgEstimateJob?.cancel()
        exportPreviewMutableStateFlow.value = null
    }

    // The dialog after an export that gave nothing. The export stopped the preview being drawn: it
    // is drawn again, or the dialog would wait for it for ever
    private fun backToExportPreview() {
        exportPreviewMutableStateFlow.update { it?.copy(isExporting = false) }
        if (exportPreviewMutableStateFlow.value?.isRendering == true) renderExportPreview(debounceMillis = 0L)
    }

    private suspend fun buildExportedNoteBytes(state: NoteExportDialogState): (() -> ByteArray)? {
        val options = state.options
        val noteTitle = state.noteTitle
        val open = state.open
        return when (options.format) {
            NoteExportFormat.Jpg -> {
                val cached = state.cachedJpgBytes
                val raster = state.raster
                when {
                    cached != null -> ({ cached })
                    raster != null && !state.isRendering -> ({ jpegOfNote(raster, options.jpgQuality) })
                    else -> noteSnapshotter.exportJpg(open, options)
                }
            }
            NoteExportFormat.Pdf -> {
                val selectedPages = if (options.pagination == com.melanoxy.noteelus.feature.pane.PdfPagination.Paged && state.totalPdfPages > 0) {
                    when (val parsed = parsePageRange(options.pageRangeText, state.totalPdfPages)) {
                        is PageRangeResult.Valid -> parsed.pages.takeIf { it.size < state.totalPdfPages }
                        PageRangeResult.Invalid -> {
                            exportPreviewMutableStateFlow.update { it?.copy(pageRangeInvalid = true) }
                            backToExportPreview()
                            return null
                        }
                    }
                } else null
                noteSnapshotter.exportPdf(open, options, noteTitle.ifBlank { null }, selectedPages)
            }
        }
    }

    fun confirmNoteExport() {
        val snapshot = exportPreviewMutableStateFlow.value ?: return
        if (snapshot.isExporting || snapshot.pageRangeInvalid) return
        launchWithFileDialog {
            val state = exportPreviewMutableStateFlow.value ?: return@launchWithFileDialog
            if (state.isExporting || state.pageRangeInvalid) return@launchWithFileDialog
            exportPreviewJob?.cancel()
            jpgEstimateJob?.cancel()
            exportPreviewMutableStateFlow.update { it?.copy(isExporting = true) }

            val bytesOf: () -> ByteArray = try {
                buildExportedNoteBytes(state) ?: return@launchWithFileDialog
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                backToExportPreview()
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_download_failed))
                return@launchWithFileDialog
            }

            val options = state.options
            val baseName = fileNameFor(state.noteTitle, getString(Res.string.file_name_untitled), options.format.extension)
            saveFile(
                bytes = bytesOf,
                baseName = baseName,
                extension = options.format.extension,
                savedMessage = Res.string.snackbar_note_downloaded,
                notEncrypted = state.open.place?.let { noteRepository.isEncryptedPlace(it) } == true,
            )
            exportPreviewMutableStateFlow.value = null
        }
    }

    fun emailNoteFromExport() {
        val snapshot = exportPreviewMutableStateFlow.value ?: return
        if (snapshot.isExporting || snapshot.pageRangeInvalid) return
        val composer = emailComposer ?: run {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_no_client))
            return
        }
        viewModelScope.launch {
            val state = exportPreviewMutableStateFlow.value ?: return@launch
            if (state.isExporting || state.pageRangeInvalid) return@launch
            exportPreviewJob?.cancel()
            jpgEstimateJob?.cancel()
            exportPreviewMutableStateFlow.update { it?.copy(isExporting = true) }

            val bytes = try {
                val producer = buildExportedNoteBytes(state) ?: return@launch
                withContext(Dispatchers.Default) { producer() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                backToExportPreview()
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
                return@launch
            }

            val options = state.options
            val untitled = getString(Res.string.file_name_untitled)
            val baseName = fileNameFor(state.noteTitle, untitled, options.format.extension)
            val fileName = "$baseName.${options.format.extension}"
            val notEncrypted = state.open.place?.let { noteRepository.isEncryptedPlace(it) } == true
            val result = composer.compose(
                EmailDraft(
                    subject = state.noteTitle.ifBlank { untitled },
                    attachments = listOf(
                        EmailAttachment(
                            fileName = fileName,
                            mimeType = mimeTypeForFileName(fileName),
                            bytes = bytes,
                        )
                    ),
                )
            )
            if (result is EmailComposeResult.Opened) {
                exportPreviewMutableStateFlow.value = null
            } else {
                exportPreviewMutableStateFlow.value = state
                backToExportPreview()
            }
            reportEmailComposeResult(result, notEncrypted = notEncrypted, missingAttachments = false)
        }
    }

    // ---- NATIVE EMAIL SHARING ----

    private val emailNoteDialogMutableStateFlow = MutableStateFlow<EmailNoteDialogState?>(null)
    val emailNoteDialogStateFlow: StateFlow<EmailNoteDialogState?> = emailNoteDialogMutableStateFlow.asStateFlow()

    // A note on its way out of the app, by email or by link: its text as it is now
    private class OutgoingNote(val open: NoteEditorState, val noteId: Long?, val title: String, val isEncrypted: Boolean)

    // The open note. null for a Trousseau or an empty note, which is said
    private suspend fun outgoingOpenNote(): OutgoingNote? {
        if (activeKeychainStateFlow.value != null) {
            showSnackbar(Res.string.keychain_export_blocked)
            return null
        }
        noteEditorSession.flush()
        val open = noteEditorSession.editorStateFlow.value
        val noteId = open.noteId
        return outgoingNote(open, noteId, noteId?.let { noteRepository.getNoteById(it).first()?.title } ?: "")
    }

    // A note of the explorer, open or not
    private suspend fun outgoingNoteOf(element: NoteElement): OutgoingNote? {
        val place = element.noteEntity.folderId?.let { NotePlace.Folder(it) }
            ?: element.noteEntity.containerId?.let { NotePlace.Container(it) }
        if (place != null && noteRepository.isKeychainPlace(place)) {
            showSnackbar(Res.string.keychain_export_blocked)
            return null
        }
        noteEditorSession.flush()
        val currentOpen = noteEditorSession.editorStateFlow.value
        if (currentOpen.noteId == element.id) {
            return outgoingNote(currentOpen, element.id, noteRepository.getNoteById(element.id).first()?.title ?: element.name)
        }
        val entity = noteRepository.getNoteById(element.id).first() ?: return null
        val resolved = noteRepository.withTheirTexts(listOf(entity)).firstOrNull() ?: return null
        val closed = NoteEditorState(
            folderId = resolved.folderId,
            noteId = resolved.id,
            textFieldValue = TextFieldValue(resolved.content),
            savedText = resolved.content,
            bufferId = -resolved.id,
            containerId = resolved.containerId,
        )
        return outgoingNote(closed, resolved.id, resolved.title)
    }

    private suspend fun outgoingNote(open: NoteEditorState, noteId: Long?, title: String): OutgoingNote? {
        if (open.textFieldValue.text.isBlank()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_note_empty))
            return null
        }
        return OutgoingNote(open, noteId, title, isEncrypted = open.place?.let { noteRepository.isEncryptedPlace(it) } == true)
    }

    private fun openEmailCurrentNoteDialog() {
        viewModelScope.launch {
            val note = outgoingOpenNote() ?: return@launch
            openEmailNoteDialog(open = note.open, noteId = note.noteId, title = note.title, isEncrypted = note.isEncrypted)
        }
    }

    // Partager par lien / QR code: the note as a PDF, then the files it holds. The window opens at
    // once and says that they are being made ready
    private fun shareNoteByLink(outgoing: suspend () -> OutgoingNote?) {
        val webShare = getKoin().getOrNull<LanWebShare>()?.takeIf { it.isSupported } ?: return
        val sources = getKoin().getOrNull<StoredFileSources>() ?: return
        viewModelScope.launch {
            val note = outgoing() ?: return@launch
            noteeManager.triggerNoteeDialogBox(NoteeDialogBoxStateItem(wholeContent = { steps ->
                LanWebShareDialog(
                    webShare = webShare,
                    load = {
                        val pdf = notePdfOf(note.open, note.title)
                        val attached = resolveEmailAttachmentsForNote(note.noteId, note.open.textFieldValue.text, defaultSelected = true)
                            .filter { it.isSelected }
                            .mapNotNull { item -> lanSharedFileOf(item.displayName) { sources.open(item.storedName, note.noteId) } }
                        LanWebShareContent(
                            title = note.title.ifBlank { null },
                            files = listOf(LanSharedFile(pdf.first, pdf.second.size.toLong()) { ByteArrayRandomAccessSource(pdf.second) }) + attached,
                            isFromEncrypted = note.isEncrypted,
                        )
                    },
                    onClose = { steps.show(null) },
                )
            }))
        }
    }

    // A note's PDF as Exporter makes it, with the options last chosen there, and its file name
    private suspend fun notePdfOf(open: NoteEditorState, title: String): Pair<String, ByteArray> = withContext(Dispatchers.Default) {
        val options = exportPreferences.load(NoteExportFormat.Pdf).copy(format = NoteExportFormat.Pdf, pageRangeText = "")
        val bytes = noteSnapshotter.exportPdf(open, options, title.ifBlank { null }, selectedPages = null)()
        "${fileNameFor(title, getString(Res.string.file_name_untitled), "pdf")}.pdf" to bytes
    }

    private suspend fun openEmailNoteDialog(
        open: NoteEditorState,
        noteId: Long?,
        title: String,
        isEncrypted: Boolean,
    ) {
        val prefs = emailPreferences.load()
        val liveText = open.textFieldValue.text
        val attachments = withContext(IoDispatcher) {
            resolveEmailAttachmentsForNote(noteId, liveText, prefs.includeAttachments)
        }
        emailNoteDialogMutableStateFlow.value = EmailNoteDialogState(
            open = open,
            noteId = noteId,
            noteTitle = title,
            subject = title,
            includeBody = prefs.includeBody,
            includePdf = prefs.includePdf,
            attachments = attachments,
            isEncryptedNote = isEncrypted,
            isPreparing = false,
        )
    }

    private fun emailExplorerElement(element: ExplorerElement) {
        when (element) {
            is NoteElement -> viewModelScope.launch {
                val note = outgoingNoteOf(element) ?: return@launch
                openEmailNoteDialog(open = note.open, noteId = note.noteId, title = note.title, isEncrypted = note.isEncrypted)
            }
            is FolderElement -> emailZip(NotePlace.Folder(element.id)) { folderZip(element.id) }
            is ContainerElement -> emailZip(NotePlace.Container(element.id)) { containerZip(element.id) }
        }
    }

    // What the zip of a folder or a container holds, for Télécharger and Envoyer par mail. The
    // entries are made where each of them asks, once the file's name is known
    private class ZipSource(
        val title: String,
        val entries: suspend (name: String, untitled: String) -> List<ZipEntry>,
    )

    // A Trousseau is refused and said so; else the open note is saved, its last keys in the zip
    private suspend fun flushForZip(place: NotePlace): Boolean {
        if (noteRepository.isKeychainPlace(place)) {
            showSnackbar(Res.string.keychain_export_blocked)
            return false
        }
        noteEditorSession.flush()
        return true
    }

    // Null with nothing in it, which is said
    private suspend fun folderZip(folderId: Long): ZipSource? {
        val folder = noteRepository.getFolderById(folderId).first()
        // A sealed note's text is opened for the file the owner asked for
        val notes = noteRepository.withTheirTexts(noteRepository.getNotesAssociatedWithAFolderFlow(folderId).first())
        if (folder == null || notes.isEmpty()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_folder_empty))
            return null
        }
        return ZipSource(folder.name) { name, untitled ->
            zipEntriesOfFolderWithMedia(name, notes, untitled, ::readAttachmentBytesForDownload)
        }
    }

    private suspend fun containerZip(containerId: Long): ZipSource? {
        // The tree holds a sealed note's head alone: its text is opened for the file asked for
        val branch = noteRepository.getNotesTreeFlow().first().containers.firstOrNull { it.container.id == containerId }?.let { shown ->
            shown.copy(notes = noteRepository.withTheirTexts(shown.notes), folders = shown.folders.map { it.copy(notes = noteRepository.withTheirTexts(it.notes)) })
        }
        if (branch == null || (branch.notes.isEmpty() && branch.folders.all { it.notes.isEmpty() })) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_folder_empty))
            return null
        }
        return ZipSource(branch.container.name) { name, untitled ->
            zipEntriesOfContainerWithMedia(name, branch, untitled, ::readAttachmentBytesForDownload)
        }
    }

    private fun emailZip(place: NotePlace, load: suspend () -> ZipSource?) {
        val composer = emailComposer ?: run {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_no_client))
            return
        }
        viewModelScope.launch {
            if (!flushForZip(place)) return@launch
            val source = load() ?: return@launch
            try {
                val untitled = getString(Res.string.file_name_untitled)
                val name = fileNameFor(source.title, untitled, "zip")
                val zipBytes = withContext(IoDispatcher) {
                    val entries = source.entries(name, untitled)
                    zipOf(entries)
                }
                val notEncrypted = noteRepository.isEncryptedPlace(place)
                val result = composer.compose(
                    EmailDraft(
                        subject = source.title,
                        attachments = listOf(
                            EmailAttachment(
                                fileName = "$name.zip",
                                mimeType = "application/zip",
                                bytes = zipBytes,
                            )
                        ),
                    )
                )
                reportEmailComposeResult(result, notEncrypted = notEncrypted, missingAttachments = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
            }
        }
    }

    private suspend fun resolveEmailAttachmentsForNote(
        noteId: Long?,
        liveText: String,
        defaultSelected: Boolean,
    ): List<EmailNoteAttachmentItem> {
        val docs = getKoin().getOrNull<DocumentFileRepository>()?.getAllDocumentFilesFlow()?.first().orEmpty()
        val docByStoredName = docs.associateBy { it.filePath.substringAfterLast('/') }
        val captionsByStoredName = linkedMapOf<String, String>()
        liveText.replace("\r\n", "\n").replace('\r', '\n').lines().forEach { line ->
            readNoteeEmbeds(line)?.forEach { embed ->
                if (embed.dest !in captionsByStoredName) {
                    captionsByStoredName[embed.dest] = embed.alt
                }
            }
        }
        noteeMapEmbedsIn(liveText).forEach { embed ->
            if (embed.dest !in captionsByStoredName && embed.alt.isNotBlank()) {
                captionsByStoredName[embed.dest] = embed.alt
            }
        }
        noteeTableEmbedsIn(liveText).forEach { embed ->
            if (embed.dest !in captionsByStoredName && embed.alt.isNotBlank()) {
                captionsByStoredName[embed.dest] = embed.alt
            }
        }
        val orderedNames = linkedSetOf<String>()
        orderedNames += captionsByStoredName.keys
        orderedNames += attachmentNamesOf(liveText)
        if (orderedNames.isEmpty()) return emptyList()

        val storage = fileStorageManager
        val sealedContainerUuid = noteId?.let { vault?.containerOfNote(it)?.uuid }
        val remoteAttachments = driveSync?.remoteAttachments?.value.orEmpty()

        return orderedNames.map { storedName ->
            val doc = docByStoredName[storedName]
            val ext = storedName.substringAfterLast('.', doc?.fileExtension ?: "")
            val rawLabel = captionsByStoredName[storedName]?.takeIf { it.isNotBlank() }
                ?: doc?.fileName?.takeIf { it.isNotBlank() }
                ?: storedName
            val displayName = if (ext.isNotBlank() && !rawLabel.endsWith(".$ext", ignoreCase = true)) {
                "$rawLabel.$ext"
            } else {
                rawLabel
            }

            val plainPath = storage?.let { "${it.getStoragePath()}/$storedName" }
            val isPlainLocal = plainPath != null && runCatching { storage.fileExists(plainPath) }.getOrDefault(false)
            val sealedShown = if (sealedContainerUuid != null) vault?.shownPathOf(sealedContainerUuid, storedName) else null
            val isSealedLocal = sealedShown != null
            val isLocal = isPlainLocal || isSealedLocal
            val isTemp = !isLocal && storage != null && runCatching { storage.tempFileExists(storedName) }.getOrDefault(false)

            val localSize: Long? = when {
                isPlainLocal -> runCatching { storage?.fileSize(plainPath!!) }.getOrNull()
                isSealedLocal && sealedContainerUuid != null -> {
                    val sf = vault?.sealedFiles
                    val uuid = com.melanoxy.noteelus.core.common.uuidPartOf(storedName)
                    if (sf != null && uuid != null) sf.size(sf.sealedFileOf(sealedContainerUuid, uuid)) else null
                }
                else -> null
            }
            val tempSize: Long? = if (isTemp && storage != null) {
                runCatching { storage.fileSize("${storage.getTempStoragePath()}/$storedName") }.getOrNull()
            } else null

            val remote = remoteAttachments[storedName]
            val isOnlineOnly = !isLocal && !isTemp && remote != null
            val isSelectable = isLocal || isTemp || isOnlineOnly
            val sizeBytes = localSize ?: tempSize ?: remote?.sizeBytes ?: doc?.fileSize

            EmailNoteAttachmentItem(
                storedName = storedName,
                displayName = displayName,
                sizeBytes = sizeBytes,
                isOnlineOnly = isOnlineOnly,
                isSelectable = isSelectable,
                isSelected = defaultSelected && isSelectable,
            )
        }
    }

    fun updateEmailSubject(subject: String) {
        emailNoteDialogMutableStateFlow.update { it?.copy(subject = subject) }
    }

    fun setEmailIncludeBody(include: Boolean) {
        emailNoteDialogMutableStateFlow.update { it?.copy(includeBody = include) }
    }

    fun setEmailIncludePdf(include: Boolean) {
        emailNoteDialogMutableStateFlow.update { it?.copy(includePdf = include) }
    }

    fun toggleEmailAttachment(storedName: String) {
        emailNoteDialogMutableStateFlow.update { state ->
            state?.copy(
                attachments = state.attachments.map { item ->
                    if (item.storedName == storedName && item.isSelectable) {
                        item.copy(isSelected = !item.isSelected)
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun setAllEmailAttachmentsSelected(selected: Boolean) {
        emailNoteDialogMutableStateFlow.update { state ->
            state?.copy(
                attachments = state.attachments.map { item ->
                    if (item.isSelectable) item.copy(isSelected = selected) else item
                }
            )
        }
    }

    fun dismissEmailNoteDialog() {
        val current = emailNoteDialogMutableStateFlow.value ?: return
        if (current.isPreparing) return
        emailNoteDialogMutableStateFlow.value = null
    }

    fun confirmEmailNote() {
        val state = emailNoteDialogMutableStateFlow.value ?: return
        if (state.isPreparing) return
        val selectedAttachments = state.attachments.filter { it.isSelectable && it.isSelected }
        if (!state.includeBody && !state.includePdf && selectedAttachments.isEmpty()) return

        val composer = emailComposer ?: run {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_no_client))
            emailNoteDialogMutableStateFlow.value = null
            return
        }

        val savedPrefs = emailPreferences.load()
        emailPreferences.save(
            EmailNoteOptions(
                includeBody = state.includeBody,
                includePdf = state.includePdf,
                includeAttachments = if (state.attachments.any { it.isSelectable }) {
                    selectedAttachments.isNotEmpty()
                } else {
                    savedPrefs.includeAttachments
                },
            )
        )

        emailNoteDialogMutableStateFlow.value = state.copy(isPreparing = true)
        viewModelScope.launch {
            try {
                val displayNameMap = state.attachments.associate { it.storedName to it.displayName }
                val rawContent = state.open.textFieldValue.text
                val plainBody = if (state.includeBody) {
                    noteToEmailPlainText(state.noteTitle, rawContent, displayNameMap)
                } else null
                val htmlBody = if (state.includeBody) {
                    noteToEmailHtml(state.noteTitle, rawContent, displayNameMap)
                } else null

                val outgoingAttachments = mutableListOf<EmailAttachment>()
                if (state.includePdf) {
                    val (pdfName, pdfBytes) = notePdfOf(state.open, state.subject.ifBlank { state.noteTitle })
                    outgoingAttachments += EmailAttachment(
                        fileName = pdfName,
                        mimeType = "application/pdf",
                        bytes = pdfBytes,
                    )
                }

                var missingAttachments = false
                for (item in selectedAttachments) {
                    val bytes = readAttachmentBytesForDownload(item.storedName, state.noteId)
                    if (bytes == null) {
                        missingAttachments = true
                        continue
                    }
                    val safeName = sanitizeEmailFileName(item.displayName)
                    outgoingAttachments += EmailAttachment(
                        fileName = safeName,
                        mimeType = mimeTypeForFileName(safeName),
                        bytes = bytes,
                    )
                }

                val result = composer.compose(
                    EmailDraft(
                        subject = state.subject,
                        plainBody = plainBody,
                        htmlBody = htmlBody,
                        attachments = outgoingAttachments,
                    )
                )
                emailNoteDialogMutableStateFlow.value = null
                reportEmailComposeResult(result, notEncrypted = state.isEncryptedNote, missingAttachments = missingAttachments)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                emailNoteDialogMutableStateFlow.update { it?.copy(isPreparing = false) }
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
            }
        }
    }

    private suspend fun reportEmailComposeResult(
        result: EmailComposeResult,
        notEncrypted: Boolean,
        missingAttachments: Boolean,
    ) {
        when (result) {
            is EmailComposeResult.Opened -> {
                val parts = mutableListOf<String>()
                if (missingAttachments) parts += getString(Res.string.snackbar_email_attachment_missing)
                if (notEncrypted) parts += getString(Res.string.export_not_encrypted)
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

    private fun renderExportPreview(debounceMillis: Long) {
        exportPreviewJob?.cancel()
        exportPreviewJob = viewModelScope.launch {
            if (debounceMillis > 0L) delay(debounceMillis)
            val state = exportPreviewMutableStateFlow.value ?: return@launch
            val options = state.options
            val capture = try {
                noteSnapshotter.preview(state.open, options, state.noteTitle.ifBlank { null })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                exportPreviewMutableStateFlow.update { current ->
                    if (current == null || current.options != options) current
                    else current.copy(isRendering = false, previewFailed = true)
                }
                return@launch
            }
            exportPreviewMutableStateFlow.update { current ->
                if (current == null) return@update null
                val updated = current.copy(
                    isRendering = false,
                    previewFailed = false,
                    raster = capture.raster,
                    pdfSpec = capture.resolvedSpec,
                )
                if (current.options.format == NoteExportFormat.Pdf) {
                    applyPdfLayout(updated)
                } else {
                    updated.copy(
                        totalPdfPages = 0,
                        resolvedPdfPages = emptyList(),
                        pageRangeInvalid = false,
                    )
                }
            }
            val latest = exportPreviewMutableStateFlow.value
            if (latest != null && latest.options.format == NoteExportFormat.Jpg) {
                scheduleJpgSizeEstimate(capture.raster, latest.options.jpgQuality, debounceMillis = 0L)
            }
        }
    }

    private fun applyPdfLayout(state: NoteExportDialogState): NoteExportDialogState {
        val raster = state.raster ?: return state.copy(
            pdfSpec = state.options.toPdfPageSpec(exportColorsFor(state.options.theme), state.noteTitle.ifBlank { null }),
            resolvedPdfPages = emptyList(),
            pageRangeInvalid = false,
        )
        val baseSpec = state.options.toPdfPageSpec(exportColorsFor(state.options.theme), state.noteTitle.ifBlank { null })
        val allBands = baseSpec.copy(selectedPages = null).bandsFor(raster)
        val totalPages = allBands.size
        if (state.options.pagination != com.melanoxy.noteelus.feature.pane.PdfPagination.Paged) {
            return state.copy(
                pdfSpec = baseSpec,
                totalPdfPages = totalPages,
                resolvedPdfPages = allBands,
                pageRangeInvalid = false,
                estimatedJpgBytes = null,
                cachedJpgBytes = null,
            )
        }
        return when (val parsed = parsePageRange(state.options.pageRangeText, totalPages)) {
            is PageRangeResult.Valid -> {
                val selected = parsed.pages.toSet()
                val filtered = if (selected.size == totalPages) allBands else allBands.filter { it.pageNumber in selected }
                state.copy(
                    pdfSpec = baseSpec.copy(selectedPages = parsed.pages.takeIf { it.size < totalPages }),
                    totalPdfPages = totalPages,
                    resolvedPdfPages = filtered,
                    pageRangeInvalid = false,
                    estimatedJpgBytes = null,
                    cachedJpgBytes = null,
                )
            }
            PageRangeResult.Invalid -> state.copy(
                pdfSpec = baseSpec,
                totalPdfPages = totalPages,
                resolvedPdfPages = allBands,
                pageRangeInvalid = true,
                estimatedJpgBytes = null,
                cachedJpgBytes = null,
            )
        }
    }

    private fun scheduleJpgSizeEstimate(raster: NoteRaster, quality: Int, debounceMillis: Long) {
        jpgEstimateJob?.cancel()
        jpgEstimateJob = viewModelScope.launch {
            if (debounceMillis > 0L) delay(debounceMillis)
            val bytes = withContext(Dispatchers.Default) { jpegOfNote(raster, quality) }
            exportPreviewMutableStateFlow.update { current ->
                if (current == null || current.raster !== raster || current.options.jpgQuality != quality) current
                else current.copy(estimatedJpgBytes = bytes.size.toLong(), cachedJpgBytes = bytes)
            }
        }
    }

    // The open folder as « <dossier>.zip », holding a folder « <dossier> » with one « <titre>.md »
    // per note. The notes are read once the open one is saved, so its last keys are in the zip.
    // With a note open directly in a container, the container, its folders inside
    private fun downloadCurrentFolder() {

        val place = noteEditorSession.editorStateFlow.value.place

        if (place == null) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_folder_selected))
            return
        }
        if (place is NotePlace.Container) return downloadContainer(place.containerId)
        val folderId = (place as NotePlace.Folder).folderId

        downloadZip(place) { folderZip(folderId) }
    }

    private fun downloadContainer(containerId: Long) {
        downloadZip(NotePlace.Container(containerId)) { containerZip(containerId) }
    }

    private fun downloadZip(place: NotePlace, load: suspend () -> ZipSource?) {
        launchWithFileDialog {
            if (!flushForZip(place)) return@launchWithFileDialog
            val source = load() ?: return@launchWithFileDialog
            val untitled = getString(Res.string.file_name_untitled)
            val name = fileNameFor(source.title, untitled, "zip")
            val entries = source.entries(name, untitled)
            saveFile(
                bytes = { zipOf(entries) },
                baseName = name,
                extension = "zip",
                savedMessage = Res.string.snackbar_folder_downloaded,
                notEncrypted = noteRepository.isEncryptedPlace(place),
            )
        }
    }

    private fun createSpaceDialog() {
        val nameFlow = MutableStateFlow("")
        val colorFlow = MutableStateFlow<AccentColor?>(null)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.BoxPlus,
                dialogTitleResourceId = Res.string.space_create_title,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_button,
                onConfirmation = {
                    val trimmed = nameFlow.value.trim()
                    if (trimmed.isEmpty()) {
                        showSnackbar(Res.string.snackbar_field_empty)
                    } else {
                        val id = noteRepository.createSpace(trimmed, accentColor = colorFlow.value)
                        val reopen = userPreferencesRepository.userPreferencesFlow.first().reopenLastNoteAtLaunch
                        noteRepository.selectSpace(id, reopenLastNote = reopen)
                    }
                },
                additionalContent = { SpaceNameAndColorFields(nameFlow, colorFlow) },
            )
        )
    }

    private fun renameSpaceDialog(spaceId: Long) {
        val space = spacesTreeStateFlow.value.spaces.firstOrNull { it.space.id == spaceId }?.space ?: return
        val nameFlow = MutableStateFlow(space.name)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Pencil,
                dialogTitleResourceId = Res.string.space_rename_title,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_button,
                onConfirmation = {
                    val trimmed = nameFlow.value.trim()
                    if (trimmed.isEmpty()) {
                        showSnackbar(Res.string.snackbar_field_empty)
                    } else {
                        noteRepository.renameSpace(spaceId, trimmed)
                    }
                },
                additionalContent = {
                    NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = nameFlow,
                        labelResourceId = Res.string.space_name_hint,
                        selectAllOnStart = true,
                    )
                },
            )
        )
    }

    private suspend fun switchSpaceDriveAccountWithConfirm(spaceId: Long, targetEmail: String?) {
        val spacesTree = noteRepository.getSpacesTreeFlow().first()
        val branch = spacesTree.spaces.firstOrNull { it.space.id == spaceId } ?: return
        val oldKey = branch.space.driveAccountEmail?.trim()?.lowercase().orEmpty()
        val newKey = targetEmail?.trim()?.lowercase().orEmpty()
        if (oldKey == newKey) return
        val oldAccountSignedIn = if (oldKey.isEmpty()) {
            driveAuth?.account?.value is com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
        } else {
            driveAuth?.secondaryAccounts?.value?.any {
                it.email.equals(oldKey, ignoreCase = true) &&
                    it.account is com.melanoxy.noteelus.core.drive.DriveAccount.SignedIn
            } == true
        }

        suspend fun performSwitch() {
            noteEditorSession.flush()
            val freshBranch = noteRepository.getSpacesTreeFlow().first().spaces.firstOrNull { it.space.id == spaceId } ?: return
            val storage = fileStorageManager
            if (storage != null) {
                for (containerBranch in freshBranch.tree.containers) {
                    val c = containerBranch.container
                    if (c.isEncrypted) {
                        val hasMissing = vault?.hasOnlineOnlyFiles(c.uuid) == true ||
                            vault?.missingSealedFileUuids(c.uuid)?.isNotEmpty() == true ||
                            vault?.sealedFiles?.onlineOnlyUuidsOf(c.uuid)?.isNotEmpty() == true
                        if (hasMissing && driveSync?.downloadSealedContainerFiles(c.uuid) != true) {
                            showSnackbar(Res.string.snackbar_paste_files_not_local)
                            return
                        }
                    } else {
                        val plainNotes = containerBranch.notes + containerBranch.folders.flatMap { it.notes }
                        for (note in plainNotes) {
                            for (name in attachmentNamesOf(note.content)) {
                                val exists = runCatching { storage.fileExists("${storage.getStoragePath()}/$name") }.getOrDefault(false)
                                if (!exists && driveSync?.downloadAttachmentLocally(name, note.id) != true) {
                                    showSnackbar(Res.string.snackbar_paste_files_not_local)
                                    return
                                }
                            }
                        }
                    }
                }
                for (folderBranch in freshBranch.tree.folders) {
                    for (note in folderBranch.notes) {
                        for (name in attachmentNamesOf(note.content)) {
                            val exists = runCatching { storage.fileExists("${storage.getStoragePath()}/$name") }.getOrDefault(false)
                            if (!exists && driveSync?.downloadAttachmentLocally(name, note.id) != true) {
                                showSnackbar(Res.string.snackbar_paste_files_not_local)
                                return
                            }
                        }
                    }
                }
            }
            noteRepository.setSpaceDriveAccount(spaceId, targetEmail)
            if (!targetEmail.isNullOrBlank()) {
                driveSync?.syncNow()
            }
        }

        if (!oldAccountSignedIn && oldKey.isEmpty()) {
            performSwitch()
            return
        }

        val message = getString(Res.string.space_change_drive_account_confirm_message, branch.space.name)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Pencil,
                dialogTitleResourceId = Res.string.space_change_drive_account_confirm_title,
                dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
                dialogTextArgument = message,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.space_change_drive_account_confirm_button,
                isConfirmDestructive = false,
                onConfirmation = {
                    performSwitch()
                },
            )
        )
    }

    private fun confirmSpaceDeletion(spaceId: Long) {
        val spacesTree = spacesTreeStateFlow.value
        val branch = spacesTree.spaces.firstOrNull { it.space.id == spaceId } ?: return
        if (spacesTree.spaces.size <= 1) return
        viewModelScope.launch {
            val count = noteRepository.getSpaceNoteCountFlow(spaceId).first()
            val message = if (count == 0) {
                getString(Res.string.space_delete_empty_message)
            } else {
                getString(Res.string.space_delete_message, count)
            }
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    topCenterImageVector = ActionbarIconPack.Trash,
                    dialogTitleResourceId = Res.string.space_delete_title,
                    dialogTitleArgument = branch.space.name,
                    dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
                    dialogTextArgument = message,
                    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                    confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                    isConfirmDestructive = true,
                    onConfirmation = {
                        noteRepository.deleteSpace(spaceId)
                    },
                )
            )
        }
    }

    private fun downloadSpaceZip(spaceId: Long) {
        launchWithFileDialog {
            noteEditorSession.flush()
            val branch = noteRepository.getSpacesTreeFlow().first().spaces.firstOrNull { it.space.id == spaceId }
            val openedTree = branch?.tree?.let { t ->
                t.copy(
                    containers = t.containers.filter { !it.isLocked && !it.container.isKeychain }.map { c ->
                        c.copy(
                            notes = noteRepository.withTheirTexts(c.notes),
                            folders = c.folders.map { f -> f.copy(notes = noteRepository.withTheirTexts(f.notes)) },
                        )
                    },
                    folders = t.folders.map { f -> f.copy(notes = noteRepository.withTheirTexts(f.notes)) },
                )
            }
            val untitled = getString(Res.string.file_name_untitled)
            val entries = openedTree?.let { zipEntriesOfTreeWithMedia(it, untitled, ::readAttachmentBytesForDownload) }.orEmpty()
            if (branch == null || entries.isEmpty()) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_folder_empty))
            } else {
                val name = fileNameFor(branch.space.name, untitled, "zip")
                saveFile(
                    bytes = { zipOf(entries) },
                    baseName = name,
                    extension = "zip",
                    savedMessage = Res.string.snackbar_folder_downloaded,
                    notEncrypted = openedTree?.containers?.any { it.container.isEncrypted } == true,
                )
            }
        }
    }

    private fun moveOrCopyRowsToSpace(rows: List<ExplorerElement>, targetSpaceId: Long, isCopy: Boolean) {
        if (rows.isEmpty()) return
        viewModelScope.launch {
            val spacesTree = noteRepository.getSpacesTreeFlow().first()
            val targetBranch = spacesTree.spaces.firstOrNull { it.space.id == targetSpaceId } ?: return@launch
            val sourceBranch = spacesTree.activeBranch()
            val copySuffix = getString(Res.string.explorer_copy_suffix)

            suspend fun execute(exits: List<ExitPass>, crossing: BorderCrossing) {
                for (row in rows.filterIsInstance<ContainerElement>()) {
                    var outcome = if (isCopy) noteRepository.copyContainerToSpace(row.id, targetSpaceId, copySuffix)
                    else noteRepository.moveContainerToSpace(row.id, targetSpaceId)
                    if (!isCopy && outcome == PasteOutcome.FilesNotLocal) {
                        val containerUuid = spacesTree.spaces.asSequence()
                            .flatMap { it.tree.containers.asSequence() }
                            .firstOrNull { it.container.id == row.id }
                            ?.container
                            ?.uuid
                        if (containerUuid != null && driveSync?.downloadSealedContainerFiles(containerUuid) == true) {
                            outcome = noteRepository.moveContainerToSpace(row.id, targetSpaceId)
                        }
                    }
                    if (outcome != PasteOutcome.Pasted && outcome != PasteOutcome.AlreadyThere) {
                        sayWhyNothingMoved(outcome)
                    }
                }
                val nonContainerRows = rows.filterNot { it is ContainerElement }
                if (nonContainerRows.isEmpty()) return
                if (crossing != BorderCrossing.None) {
                    val notePlace = if (nonContainerRows.any { it is NoteElement }) {
                        noteRepository.defaultNotePlaceInSpace(targetSpaceId, createFolderIfEmpty = true)
                            ?: return sayWhyNothingMoved(PasteOutcome.TargetGone)
                    } else null
                    val batched = RowsPaste(
                        rows = nonContainerRows.mapNotNull {
                            when (it) {
                                is FolderElement -> PastedRow.Folder(it.id)
                                is NoteElement -> PastedRow.Note(it.id)
                                is ContainerElement -> null
                            }
                        },
                        isCut = !isCopy,
                        notePlace = notePlace,
                        folderLevel = null,
                        targetSpaceId = targetSpaceId,
                    )
                    var outcome = noteRepository.pasteAcross(batched, copySuffix, exits)
                    if (outcome == PasteOutcome.FilesNotLocal && crossing is BorderCrossing.Crosses) {
                        val allDownloaded = crossing.exits.all { exit ->
                            driveSync?.downloadSealedContainerFiles(exit.from.uuid) == true
                        }
                        if (allDownloaded) {
                            outcome = noteRepository.pasteAcross(batched, copySuffix, exits)
                        }
                    }
                    if (outcome != PasteOutcome.Pasted && outcome != PasteOutcome.AlreadyThere) {
                        sayWhyNothingMoved(outcome)
                    }
                    return
                }
                for (row in nonContainerRows) {
                    val outcome = when (row) {
                        is FolderElement -> if (isCopy) noteRepository.copyFolderToSpace(row.id, targetSpaceId, copySuffix, exits)
                        else noteRepository.moveFolderToSpace(row.id, targetSpaceId, copySuffix, exits)
                        is NoteElement -> if (isCopy) noteRepository.copyNoteToSpace(row.id, targetSpaceId, copySuffix, exits)
                        else noteRepository.moveNoteToSpace(row.id, targetSpaceId, copySuffix, exits)
                        is ContainerElement -> PasteOutcome.AlreadyThere
                    }
                    if (outcome != PasteOutcome.Pasted && outcome != PasteOutcome.AlreadyThere) {
                        sayWhyNothingMoved(outcome)
                    }
                }
            }

            suspend fun checkBorderAndExecute() {
                val crossingElements = rows.filterNot { it is ContainerElement }
                val paste = RowsPaste(
                    rows = crossingElements.mapNotNull {
                        when (it) {
                            is FolderElement -> PastedRow.Folder(it.id)
                            is NoteElement -> PastedRow.Note(it.id)
                            is ContainerElement -> null
                        }
                    },
                    isCut = !isCopy,
                    notePlace = null,
                    folderLevel = null,
                    targetSpaceId = targetSpaceId,
                )
                val crossing = if (paste.rows.isNotEmpty()) noteRepository.crossingOf(paste) else BorderCrossing.None
                if (crossing != BorderCrossing.None) {
                    collectExitPassesThen(paste, crossing, copySuffix) { exits -> execute(exits, crossing) }
                } else {
                    execute(emptyList(), BorderCrossing.None)
                }
            }

            val crossesDriveAccount = !isCopy &&
                sourceBranch != null &&
                !sourceBranch.space.driveAccountEmail.equals(targetBranch.space.driveAccountEmail, ignoreCase = true)
            if (crossesDriveAccount) {
                val movedNotes = rows.flatMap { row ->
                    when (row) {
                        is NoteElement -> listOf(row.noteEntity)
                        is FolderElement -> sourceBranch.tree.containers.flatMap { it.folders }.plus(sourceBranch.tree.folders)
                            .firstOrNull { it.folder.id == row.id }?.notes.orEmpty()
                        is ContainerElement -> sourceBranch.tree.containers.firstOrNull { it.container.id == row.id }
                            ?.let { c -> c.notes + c.folders.flatMap { it.notes } }.orEmpty()
                    }
                }
                val movedUuids = movedNotes.mapTo(HashSet()) { it.uuid }
                val targetAccount = targetBranch.space.driveAccountEmail
                val uuidToAccount = buildMap {
                    spacesTree.spaces.forEach { branch ->
                        branch.tree.allNotes().forEach { put(it.uuid, branch.space.driveAccountEmail) }
                    }
                }
                val hasExternalCrossAccountLink = movedNotes.any { note ->
                    noteeLinkedUuidsOf(parseNoteeBlocks(note.content)).any { linkedUuid ->
                        linkedUuid !in movedUuids &&
                            uuidToAccount.containsKey(linkedUuid) &&
                            !uuidToAccount[linkedUuid].equals(targetAccount, ignoreCase = true)
                    }
                }
                if (hasExternalCrossAccountLink) {
                    noteeManager.triggerNoteeDialogBox(
                        NoteeDialogBoxStateItem(
                            topCenterImageVector = ActionbarIconPack.FolderDown,
                            dialogTitleResourceId = Res.string.space_cross_drive_confirm_title,
                            dialogTextResourceId = Res.string.space_cross_drive_confirm_message,
                            dialogTextArgument = sourceBranch.space.name,
                            dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                            confirmTextResourceId = Res.string.space_cross_drive_confirm_button,
                            onConfirmation = { checkBorderAndExecute() },
                        )
                    )
                    return@launch
                }
            }
            checkBorderAndExecute()
        }
    }

    fun exportAllNotes() {
        launchWithFileDialog {
            noteEditorSession.flush()
            val untitled = getString(Res.string.file_name_untitled)
            val entries = noteRepository.exportAllEntries(untitled)
            saveFile(
                bytes = { zipOf(entries) },
                baseName = exportFileBaseName(),
                extension = "zip",
                savedMessage = Res.string.snackbar_all_notes_exported,
            )
        }
    }

    // Through the system's save dialog. A dialog closed without saving says nothing. The bytes are
    // made in here, so that a zip that cannot be made says so as a failed save does.
    // notEncrypted: what is saved comes from an encrypted container (§5, the owner's answer 4): the
    // save step says « Ce fichier ne sera pas chiffré. » as the dialog opens, and again with the
    // message once it is saved, for a phone whose save screen covers the app. The bytes go straight
    // to the file chosen, never through a temporary file
    private suspend fun saveFile(
        bytes: () -> ByteArray,
        baseName: String,
        extension: String,
        savedMessage: StringResource,
        notEncrypted: Boolean = false,
    ) {
        if (notEncrypted) noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.export_not_encrypted))
        val message = try {
            val made = withContext(Dispatchers.Default) { bytes() } // a zip or a picture takes a while
            if (fileSaver.saveFile(made, baseName, extension)) savedMessage else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) { // a folder the system will not write to, a full disk, a zip too big
            Res.string.snackbar_download_failed
        }
        message?.let {
            val text = if (it == savedMessage && notEncrypted) NativeText.StringText("${getString(it)}. ${getString(Res.string.export_not_encrypted)}")
                else NativeText.ResourceText(it)
            if (it == savedMessage) noteeManager.triggerNoteeSuccessSnackBar(text) else noteeManager.triggerNoteeSnackBar(text)
        }
    }

    // The open note's text, with its title as the subject: the share sheet on a phone or an iPad,
    // the clipboard on the Mac. The save on the way writes the last keys and gives a draft with
    // text its title, as for Télécharger. A note with nothing in it is not shared, so that the
    // Mac's clipboard keeps what it held
    private fun shareCurrentNote() {
        if (activeKeychainStateFlow.value != null) {
            showSnackbar(Res.string.keychain_export_blocked)
            return
        }
        viewModelScope.launch {
            noteEditorSession.flush()
            val open = noteEditorSession.editorStateFlow.value // one value: its id goes with its text
            val text = open.textFieldValue.text
            if (text.isBlank()) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_note_empty))
                return@launch
            }
            val title = open.noteId?.let { noteRepository.getNoteById(it).first()?.title } ?: ""

            val message = try {
                noteSharer.shareText(subject = title, text = text)
                if (noteSharer.copiesToClipboard) Res.string.snackbar_note_copied else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) { // no window or activity to show it from, a text too big for Android
                Res.string.snackbar_share_failed
            }
            message?.let {
                val text = NativeText.ResourceText(it)
                if (it == Res.string.snackbar_note_copied) noteeManager.triggerNoteeSuccessSnackBar(text) else noteeManager.triggerNoteeSnackBar(text)
            }
        }
    }

    // Each .md or .txt file picked becomes a note of the open folder, or of the container the open
    // note is directly in, named after the file, and the last one opens. A file that cannot be
    // read is left out, and the message names it. A zip is read the same way for the .md and .txt
    // in it (not those of an encrypted container's own folder), and every encrypted container in it
    // comes back locked, which needs no folder (lot K6): the folder is asked for only once the
    // files chosen hold a note
    private fun importNotes() {

        val place = noteEditorSession.editorStateFlow.value.place

        launchWithFileDialog {
            val files = try {
                filePicker.pickFiles(IMPORTED_EXTENSIONS + ZIP_EXTENSION)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_import_failed))
                return@launchWithFileDialog
            }
            if (files.isEmpty()) return@launchWithFileDialog // a dialog closed without a choice says nothing
            // The picker answers on its own time: files chosen under the lock make no notes behind it
            if (getKoin().getOrNull<AppLock>()?.state?.value?.isLocked == true) return@launchWithFileDialog

            // Read here, not in the session's order: a file from the cloud can take a while
            val untitled = getString(Res.string.file_name_untitled)
            val documents = ImportedDocuments(place, getKoin().getOrNull())
            val notes = mutableListOf<Pair<String, String>>()
            val leftOutNames = mutableListOf<String>()
            val containerLines = mutableListOf<String>()
            var containersCameBack = 0
            var multiSpaceImportedNotes = 0
            files.forEach { file ->
                val name = runCatching { file.name }.getOrDefault("?") // Android may not find it
                if (name.substringAfterLast('.', "").lowercase() == ZIP_EXTENSION) {
                    if ((runCatching { file.getSize() }.getOrNull() ?: Long.MAX_VALUE) >= ZIP_SAID_WORKING_FROM) {
                        noteeManager.triggerNoteeSnackBar(NativeText.StringText(getString(Res.string.import_zip_working, name)))
                    }
                    importedZip(file, untitled).use { zip ->
                        leftOutNames += zip.leftOut
                        if (zip.refusal != null) containerLines += getString(zip.refusal, name, *listOfNotNull(zip.most).toTypedArray())
                        if (zip.spacesManifest != null) {
                            val multi = noteRepository.importMultiSpaceZip(zip.spacesManifest, zip.notesWithPaths, zip.folders)
                            multiSpaceImportedNotes += multi.notesCount
                            multi.sealedOutcomes.forEach { outcome ->
                                containerLines += sealedImportLine(outcome)
                                if (outcome is SealedImportOutcome.Imported) containersCameBack++
                            }
                            if (zip.refusal == null && multi.spacesCount == 0 && multi.notesCount == 0 && zip.leftOut.isEmpty() && multi.sealedOutcomes.isEmpty()) {
                                leftOutNames += name
                            }
                        } else {
                            notes += zip.notes
                            val outcomes = if (zip.folders.isEmpty()) emptyList() else noteRepository.importSealedFolders(zip.folders)
                            outcomes.forEach { outcome ->
                                containerLines += sealedImportLine(outcome)
                                if (outcome is SealedImportOutcome.Imported) containersCameBack++
                            }
                            // A zip with nothing to take is said, as a file with nothing in it is
                            if (zip.refusal == null && zip.notes.isEmpty() && zip.leftOut.isEmpty() && zip.folders.isEmpty()) leftOutNames += name
                        }
                    }
                } else {
                    when (val imported = importedNote(file, name, untitled, documents)) {
                        is SingleFileImport.Note -> notes += imported.title to imported.text
                        is SingleFileImport.RefusalLine -> containerLines += imported.message
                        SingleFileImport.LeftOut -> leftOutNames += name
                    }
                }
            }

            val summary = saveAndSummarizeImportedNotes(
                notes = notes,
                place = place,
                noteRepository = noteRepository,
                extraLines = containerLines,
                leftOutNames = leftOutNames,
                initialImportedNotes = multiSpaceImportedNotes,
                containersCameBack = containersCameBack,
            )
            val messageText = summary.message ?: return@launchWithFileDialog

            // Notes imported is good news, even with a file left out; only files left out is not
            val message = NativeText.StringText(messageText)
            if (summary.isSuccess) noteeManager.triggerNoteeSuccessSnackBar(message)
            else noteeManager.triggerNoteeSnackBar(message)
        }
    }

    // What one zip gave: the notes of its plain files, the encrypted containers' folders, the plain
    // files it could not take, or the line that says why the whole zip was refused. Nothing of it is
    // written here
    private class ImportedZip(
        val notes: List<Pair<String, String>>,
        val leftOut: List<String>,
        val folders: List<SealedFolderSource>,
        val refusal: StringResource?,
        // The megabytes this device holds, for the line of a zip too big for it
        val most: String? = null,
        val notesWithPaths: List<Triple<String, String, String>> = emptyList(),
        val spacesManifest: SpacesZipManifest? = null,
        private val archive: ZipArchive? = null,
    ) : AutoCloseable {
        override fun close() {
            runCatching { archive?.close() }
        }
    }

    // A zip too big for this device's memory: its line says how much it holds (the check of K6)
    private fun tooBigHere(most: Long) = ImportedZip(emptyList(), emptyList(), emptyList(), Res.string.import_zip_too_big_here, (most shr 20).toString())

    private suspend fun importedZip(file: PlatformFile, untitled: String): ImportedZip = withContext(Dispatchers.Default) {
        var archive: ZipArchive? = null
        try {
            val source = file.openRandomAccess()
                ?: return@withContext ImportedZip(emptyList(), emptyList(), emptyList(), Res.string.import_zip_unreadable)
            archive = ZipArchive.of(source)
            val contents = archive.contents()
            // The zip itself streams from disk; only the notes read whole into memory and the biggest
            // non-.nfile sealed piece read whole must fit in half of the room left
            val room = memoryForAnImport()
            val notesBytes = contents.notes.sumOf { it.size }
            val biggestPiece = contents.folders.maxOfOrNull { folder -> folder.pieces.filterKeys { !it.endsWith(".nfile") }.values.maxOfOrNull { it.size } ?: 0L } ?: 0L
            if (3 * notesBytes + 4 * biggestPiece > room / 2) {
                runCatching { archive.close() }
                return@withContext tooBigHere(room / 2)
            }
            val notes = mutableListOf<Pair<String, String>>()
            val notesWithPaths = mutableListOf<Triple<String, String, String>>()
            val leftOut = mutableListOf<String>()
            contents.notes.forEach { entry ->
                val entryName = entry.path.substringAfterLast('/')
                val note = try {
                    noteTitleFor(entryName, untitled) to noteTextOf(entry.bytes())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) { // not UTF-8, a CRC-32 that does not hold, too big for memory
                    null
                }
                if (note != null) {
                    notes += note
                    notesWithPaths += Triple(entry.path, note.first, note.second)
                } else {
                    leftOut += entryName
                }
            }
            ImportedZip(notes, leftOut, contents.folders, null, notesWithPaths = notesWithPaths, spacesManifest = contents.spacesManifest, archive = archive)
        } catch (e: CancellationException) {
            runCatching { archive?.close() }
            throw e
        } catch (e: ZipProblem) {
            runCatching { archive?.close() }
            val line = when (e.kind) {
                ZipProblemKind.Unsafe -> Res.string.import_zip_unsafe
                ZipProblemKind.TooBig -> Res.string.import_zip_too_big
                ZipProblemKind.Unreadable -> Res.string.import_zip_unreadable
            }
            ImportedZip(emptyList(), emptyList(), emptyList(), line)
        } catch (e: Throwable) { // gone since it was picked, too big for memory
            runCatching { archive?.close() }
            ImportedZip(emptyList(), emptyList(), emptyList(), Res.string.import_zip_unreadable)
        }
    }

    // One line for one container of a zip: its name, never a note's title
    private suspend fun sealedImportLine(outcome: SealedImportOutcome): String = when (outcome) {
        is SealedImportOutcome.Imported -> getString(Res.string.import_sealed_done, outcome.name)
        is SealedImportOutcome.AlreadyHere -> getString(Res.string.import_sealed_here, outcome.name)
        is SealedImportOutcome.Refused -> when (outcome.reason) {
            SealedImportRefusal.NoKeyFile -> getString(Res.string.import_sealed_no_key, outcome.name)
            SealedImportRefusal.KeyFileDamaged -> getString(Res.string.import_sealed_key_damaged, outcome.name)
            SealedImportRefusal.NewerFormat -> getString(Res.string.import_sealed_newer, outcome.name)
            SealedImportRefusal.Incomplete -> getString(Res.string.import_sealed_incomplete, outcome.name)
            SealedImportRefusal.Clash -> getString(Res.string.import_sealed_clash, outcome.name)
            SealedImportRefusal.NoRoom -> getString(Res.string.import_sealed_no_room, outcome.name)
            SealedImportRefusal.Unavailable -> getString(Res.string.unlock_unavailable)
            SealedImportRefusal.Failed -> getString(Res.string.snackbar_import_failed)
        }
    }

    // Reads one non-zip document (plain text, markdown, html, docx, odt, rtf or pdf).
    private suspend fun importedNote(
        file: PlatformFile,
        name: String,
        untitled: String,
        documents: ImportedDocuments,
    ): SingleFileImport = documents.readOne(file, name, untitled)

    // The rows the explorer's actions act on, in the order of the tree: the selection when there is
    // one, else the highlighted row
    private suspend fun explorerTargets(): List<ExplorerElement> {
        val keys = explorerSelectionMutableStateFlow.value
        if (keys.isEmpty()) return listOfNotNull(explorerElementSelectedStateFlow.value)
        return selectedRowsOf(noteRepository.getNotesTreeFlow().first(), keys)
    }

    // Copier and Couper. A new one takes the place of the one before, so a cut row stops fading.
    // Several rows selected are remembered together
    private fun rememberSelectedExplorerItem(isCut: Boolean) {
        if (explorerSelectionMutableStateFlow.value.isNotEmpty()) {
            viewModelScope.launch {
                val rows = explorerTargets()
                if (rows.isEmpty()) return@launch showSnackbar(Res.string.snackbar_no_item_selected_in_explorer)
                explorerClipboardMutableStateFlow.value = ExplorerClipboard(rows, isCut)
            }
            return
        }
        val selected = explorerElementSelectedStateFlow.value
        if (selected == null) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_item_selected_in_explorer))
            return
        }
        explorerClipboardMutableStateFlow.value = ExplorerClipboard(selected, isCut)
    }

    // Coller: a note goes into the selected folder or container, or the place of the selected note.
    // A folder goes to the level of the selected row: that container, the row's container, or the
    // root. A container is copied beside the others. A copy can be pasted again; a cut is pasted
    // once, as is something deleted since. Several rows remembered are pasted one after the other,
    // in their order; a note with no row to go to refuses them all
    private fun pasteExplorerItem() {
        val clipboard = explorerClipboardMutableStateFlow.value
        if (clipboard == null) return showSnackbar(Res.string.snackbar_paste_nothing_copied)
        val target = explorerElementSelectedStateFlow.value
        if (target == null && clipboard.elements.any { it is NoteElement }) {
            return showSnackbar(Res.string.snackbar_no_item_selected_in_explorer)
        }
        viewModelScope.launch {
            val activeSpaceId = noteRepository.activeSpaceIdFlow.value
            val copySuffix = getString(Res.string.explorer_copy_suffix)
            // Across the border of an encrypted container (lot K4): the question or the password
            // first, then every row in one transaction
            val paste = explorerRowsPaste(clipboard.elements, target, clipboard.isCut, targetSpaceId = activeSpaceId)
            val crossing = noteRepository.crossingOf(paste)
            if (crossing != BorderCrossing.None) {
                return@launch crossBorder(paste, crossing, copySuffix) { outcome -> afterPaste(clipboard, outcome) }
            }
            val outcomes = clipboard.elements.map { copied ->
                when (copied) {
                    is ContainerElement -> noteRepository.pasteContainer(copied.id, clipboard.isCut, copySuffix, targetSpaceId = activeSpaceId)
                    is FolderElement -> noteRepository.pasteFolder(copied.id, clipboard.isCut, copySuffix, containerId = target?.folderLevel, targetSpaceId = activeSpaceId)
                    is NoteElement -> noteRepository.pasteNote(copied.id, target!!.notePlace, clipboard.isCut, copySuffix)
                }
            }
            val outcome = when {
                PasteOutcome.TargetGone in outcomes -> PasteOutcome.TargetGone
                PasteOutcome.SourceGone in outcomes -> PasteOutcome.SourceGone
                PasteOutcome.Encrypted in outcomes -> PasteOutcome.Encrypted
                outcomes.all { it == PasteOutcome.AlreadyThere } -> PasteOutcome.AlreadyThere
                else -> outcomes.firstOrNull { it != PasteOutcome.Pasted && it != PasteOutcome.AlreadyThere } ?: PasteOutcome.Pasted
            }
            afterPaste(clipboard, outcome)
        }
    }

    private fun afterPaste(clipboard: ExplorerClipboard, outcome: PasteOutcome) {
        val isUsedUp = outcome == PasteOutcome.SourceGone || (clipboard.isCut && outcome in listOf(PasteOutcome.Pasted, PasteOutcome.AlreadyThere))
        // Unless Copier or Couper changed it in the meantime
        if (isUsedUp) explorerClipboardMutableStateFlow.compareAndSet(clipboard, null)
        when (outcome) {
            PasteOutcome.Pasted -> Unit
            PasteOutcome.AlreadyThere -> showSnackbar(Res.string.snackbar_paste_already_there)
            else -> sayWhyNothingMoved(outcome)
        }
    }

    // A paste or a move that moved nothing, said in a sentence
    private fun sayWhyNothingMoved(outcome: PasteOutcome) {
        when (outcome) {
            PasteOutcome.Pasted, PasteOutcome.AlreadyThere, PasteOutcome.Locked -> Unit
            PasteOutcome.SourceGone -> showSnackbar(Res.string.snackbar_paste_source_gone)
            PasteOutcome.TargetGone -> showSnackbar(Res.string.snackbar_no_folder_selected)
            PasteOutcome.Encrypted -> showSnackbar(Res.string.snackbar_paste_encrypted)
            PasteOutcome.ConflictsFirst -> showSnackbar(Res.string.snackbar_paste_conflicts_first)
            PasteOutcome.Damaged -> showSnackbar(Res.string.snackbar_paste_damaged)
            PasteOutcome.NoRoom -> showSnackbar(Res.string.snackbar_paste_no_room)
            PasteOutcome.FilesNotLocal -> showSnackbar(Res.string.snackbar_paste_files_not_local)
            PasteOutcome.PasswordFirst -> showSnackbar(Res.string.snackbar_paste_password_first)
            PasteOutcome.KeychainBoundary -> showSnackbar(Res.string.snackbar_paste_keychain_boundary)
        }
    }

    // Rows that cross the border of an encrypted container (docs/design/encrypted-containers.md, §5):
    // a locked container asks for its password first and the paste goes on once it is open
    // (Annuler moves nothing); notes leaving the encryption ask « Sortir de « Coffre » ? » or « Copier
    // hors de « Coffre » ? »; then all the rows go in one transaction. done gets the outcome
    // A row leaving an encrypted container, out or into another one, moved or copied, asks for that
    // container's password even when it is open (the owner's decision of 14 November): one question
    // per container left, one after the other, each giving a pass the border spends. A locked target
    // asks its own password first, as before. passes: those given so far for this action
    private suspend fun crossBorder(
        paste: RowsPaste,
        crossing: BorderCrossing,
        copySuffix: String,
        passes: List<ExitPass> = emptyList(),
        done: suspend (PasteOutcome) -> Unit,
    ) = collectExitPassesThen(paste, crossing, copySuffix, passes) { granted ->
        var outcome = noteRepository.pasteAcross(paste, copySuffix, granted)
        if (outcome == PasteOutcome.FilesNotLocal && crossing is BorderCrossing.Crosses) {
            val allDownloaded = crossing.exits.all { exit ->
                driveSync?.downloadSealedContainerFiles(exit.from.uuid) == true
            }
            if (allDownloaded) {
                outcome = noteRepository.pasteAcross(paste, copySuffix, granted)
            }
        }
        done(outcome)
    }

    private suspend fun collectExitPassesThen(
        paste: RowsPaste,
        crossing: BorderCrossing,
        copySuffix: String,
        passes: List<ExitPass> = emptyList(),
        onPassesReady: suspend (List<ExitPass>) -> Unit,
    ) {
        when (crossing) {
            BorderCrossing.None -> onPassesReady(passes)
            is BorderCrossing.Refused -> sayWhyNothingMoved(crossing.outcome)
            is BorderCrossing.Locked -> {
                val dialogs = containerDialogs ?: return sayWhyNothingMoved(PasteOutcome.Locked)
                dialogs.unlock(crossing.container) {
                    viewModelScope.launch {
                        // Asked again: what is locked, what leaves, may have changed meanwhile
                        val again = noteRepository.crossingOf(paste)
                        if (again is BorderCrossing.Locked && again.container.id == crossing.container.id) {
                            sayWhyNothingMoved(PasteOutcome.Locked)
                        } else {
                            collectExitPassesThen(paste, again, copySuffix, passes, onPassesReady)
                        }
                    }
                }
            }
            is BorderCrossing.Crosses -> {
                val exit = crossing.exits.firstOrNull { exit -> passes.none { it.containerUuid == exit.from.uuid } }
                    ?: return onPassesReady(passes)
                val dialogs = containerDialogs ?: return sayWhyNothingMoved(PasteOutcome.PasswordFirst)
                val question = ExitQuestion.ByHand(paste.isCut, exit.notes, crossing.notes, exit.into, paste.rows.toSet())
                dialogs.askToLeave(exit.from, question) { pass ->
                    viewModelScope.launch {
                        val again = noteRepository.crossingOf(paste)
                        collectExitPassesThen(paste, again, copySuffix, passes + pass, onPassesReady)
                    }
                }
            }
        }
    }

    // A drag of the explorer is Couper and Coller in one go, through the same calls: onto a folder
    // or a container the rows land last there, between two rows beside the neighbour the line
    // showed, in their order. The first is then highlighted where it landed, once the tree shows it
    private fun dropExplorerRows(rows: List<ExplorerElement>, drop: ExplorerDrop) {
        viewModelScope.launch {
            moveRows(rows, drop) { outcome -> afterExplorerMove(rows, drop, outcome) }
        }
    }

    // As before K4 when no row crosses the border; else through it, its questions first
    private suspend fun moveRows(rows: List<ExplorerElement>, drop: ExplorerDrop, done: suspend (PasteOutcome) -> Unit) {
        val copySuffix = getString(Res.string.explorer_copy_suffix)
        val paste = explorerRowsPaste(rows, drop)
        val crossing = paste?.let { noteRepository.crossingOf(it) } ?: BorderCrossing.None
        if (paste == null || crossing == BorderCrossing.None) return done(moveExplorerRows(noteRepository, rows, drop, copySuffix))
        crossBorder(paste, crossing, copySuffix, done = done)
    }

    // Déplacer of a phone's selection bar: every row selected, into the row chosen, or none of them.
    // The selection mode ends with it
    private fun moveExplorerSelectionInto(target: ExplorerElement?) {
        viewModelScope.launch {
            val rows = explorerTargets()
            if (!canTakeAll(target, rows)) return@launch showSnackbar(Res.string.snackbar_explorer_move_refused)
            val drop = ExplorerDrop.Into(target)
            explorerPickingMutableStateFlow.value = false
            explorerSelectionMutableStateFlow.value = emptySet()
            moveRows(rows, drop) { outcome -> afterExplorerMove(rows, drop, outcome) }
        }
    }

    private suspend fun afterExplorerMove(rows: List<ExplorerElement>, drop: ExplorerDrop, outcome: PasteOutcome) {
        when (outcome) {
            PasteOutcome.Pasted -> Unit
            PasteOutcome.AlreadyThere -> return
            else -> return sayWhyNothingMoved(outcome)
        }
        // A cut row moved by hand is no longer waiting for Coller
        explorerClipboardMutableStateFlow.value?.let { clipboard ->
            if (clipboard.isCut && clipboard.elements.any { cut -> rows.any { it.key == cut.key } }) {
                explorerClipboardMutableStateFlow.compareAndSet(clipboard, null)
            }
        }
        val first = rows.firstOrNull() ?: return
        val neighbour = (drop as? ExplorerDrop.Beside)?.neighbour
        val into = (drop as? ExplorerDrop.Into)?.target
        val isThere: (NotesTree) -> Boolean = when (first) {
            is ContainerElement -> { _ -> true }
            is FolderElement -> {
                val containerId = neighbour?.container?.id ?: into?.folderLevel
                { tree -> tree.containerOfFolder(first.id) == containerId }
            }
            is NoteElement -> {
                val place = (neighbour ?: into)?.notePlace
                { tree -> explorerElementsOf(tree).noteElement(first.id)?.notePlace == place }
            }
        }
        val tree = withTimeoutOrNull(2_000) {
            spacesTreeStateFlow.map { it.activeBranch()?.tree ?: NotesTree() }.first(isThere)
        } ?: return
        explorerKeysOfRow(tree, first)?.let { emitExplorerEvent(ExplorerEvent.FocusElement(it, waitsForThePlace = true)) }
    }

    // Supprimer of one row: the question that names it
    private fun confirmDeletionOf(element: ExplorerElement?) {
        when (element) {
            is ContainerElement -> confirmContainerDeletion(element)
            is FolderElement -> confirmExplorerElementDeletion(
                explorerElement = element,
                dialogTitleResourceId = Res.string.dialog_box_title_delete_folder,
                dialogTextResourceId = Res.string.dialog_box_text_delete_folder,
                delete = { noteRepository.deleteFolder(element.id) }
            )
            is NoteElement -> confirmExplorerElementDeletion(
                explorerElement = element,
                dialogTitleResourceId = Res.string.dialog_box_title_delete_note,
                dialogTextResourceId = Res.string.dialog_box_text_delete_note,
                delete = { noteRepository.deleteNote(element.id) }
            )
            null -> noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_item_selected_in_explorer))
        }
    }

    // What a confirmed Supprimer leaves: no row highlighted, none selected, the phone's mode over
    private fun afterDeletion() {
        explorerElementSelectedMutableStateFlow.value = null
        explorerSelectionMutableStateFlow.value = emptySet()
        explorerPickingMutableStateFlow.value = false
    }

    // Supprimer on several rows: the usual question asked once, with how many, then each row as Supprimer
    // deletes it alone. A container's or a folder's notes go to the Corbeille with it
    private fun confirmRowsDeletion() {
        viewModelScope.launch {
            val rows = explorerTargets()
            if (rows.isEmpty()) return@launch showSnackbar(Res.string.snackbar_no_item_selected_in_explorer)
            // One row selected: the question it asks alone, with its name
            if (rows.size == 1) return@launch confirmDeletionOf(rows.single())
            noteeManager.triggerNoteeDialogBox(
                noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                    topCenterImageVector = ActionbarIconPack.Trash,
                    dialogTitleResourceId = Res.string.dialog_box_title_delete_rows,
                    dialogTitleArgument = explorerRowsCountOf(rows),
                    dialogTextResourceId = if (rows.all { it is NoteElement }) Res.string.dialog_box_text_delete_rows_notes
                        else Res.string.dialog_box_text_delete_rows_holding,
                    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                    confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                    isConfirmDestructive = true,
                    onConfirmation = {
                        rows.forEach { row ->
                            when (row) {
                                is ContainerElement -> noteRepository.deleteContainer(row.id)
                                is FolderElement -> noteRepository.deleteFolder(row.id)
                                is NoteElement -> noteRepository.deleteNote(row.id)
                            }
                        }
                        afterDeletion()
                    }
                )
            )
        }
    }

    // The keys from the root down to this row in the tree, null when it is not in it
    private fun explorerKeysOfRow(tree: NotesTree, row: ExplorerElement): List<String>? = when (row) {
        is ContainerElement -> listOf(containerKey(row.id))
        is FolderElement -> {
            val inAContainer = tree.containers.firstOrNull { branch -> branch.folders.any { it.folder.id == row.id } }
            if (inAContainer == null && tree.folders.none { it.folder.id == row.id }) null
            else listOfNotNull(inAContainer?.container?.id?.let(::containerKey), folderKey(row.id))
        }
        is NoteElement -> explorerElementsOf(tree).noteElement(row.id)?.keysFromTheRoot
    }

    private fun NotesTree.containerOfFolder(folderId: Long): Long? =
        containers.firstOrNull { branch -> branch.folders.any { it.folder.id == folderId } }?.container?.id

    private fun showSnackbar(message: StringResource) {
        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(message))
    }

    private suspend fun <T> withBusyShareStatus(
        initial: NativeText,
        explorerKey: String? = null,
        block: suspend (update: suspend (NativeText) -> Unit) -> T,
    ): T {
        val token = ++activeBusyToken
        val keyToken = if (explorerKey != null) ++activeExplorerKeyToken else null
        activeShareOperations.value = activeShareOperations.value + 1
        noteeManager.setBusySnackBar(initial)
        if (explorerKey != null) {
            sharingExplorerKeyMutableStateFlow.value = explorerKey
        }
        return try {
            block { next ->
                if (activeBusyToken == token) {
                    noteeManager.setBusySnackBar(next)
                }
            }
        } finally {
            val remaining = (activeShareOperations.value - 1).coerceAtLeast(0)
            activeShareOperations.value = remaining
            if (remaining == 0 || activeBusyToken == token) {
                noteeManager.setBusySnackBar(null)
            }
            if (keyToken != null && activeExplorerKeyToken == keyToken) {
                sharingExplorerKeyMutableStateFlow.value = null
            }
        }
    }

    private suspend fun shareProgressText(
        progress: ShareOperationProgress,
        defaultPublishingRes: StringResource = Res.string.share_drive_publishing,
        defaultPreparingRes: StringResource = Res.string.share_drive_in_progress,
    ): NativeText = when (progress) {
        ShareOperationProgress.Preparing -> NativeText.ResourceText(defaultPreparingRes)
        ShareOperationProgress.SyncingDrive -> NativeText.ResourceText(Res.string.share_drive_syncing)
        is ShareOperationProgress.UploadingAttachments -> NativeText.StringText(
            com.melanoxy.noteelus.core.common.getString(
                Res.string.share_drive_uploading_attachments,
                progress.current,
                progress.total,
            )
        )
        ShareOperationProgress.PublishingLink -> NativeText.ResourceText(defaultPublishingRes)
        is ShareOperationProgress.DownloadingAttachments -> NativeText.StringText(
            com.melanoxy.noteelus.core.common.getString(
                Res.string.share_connect_downloading_attachments,
                progress.current,
                progress.total,
            )
        )
    }

    private fun shareCopiedMessageForMode(accessMode: String): StringResource = when (accessMode) {
        SHARED_MODE_UNIVERSAL -> Res.string.share_drive_universal_link_copied
        SHARED_MODE_READ_WRITE -> Res.string.share_drive_write_link_copied
        else -> Res.string.share_drive_link_copied
    }

    private fun sharePublicly(itemKind: String, itemId: Long, accessMode: String) {
        val service = sharedDriveService ?: return
        val explorerKey = when (itemKind) {
            SHARED_KIND_NOTE -> noteKey(itemId)
            SHARED_KIND_FOLDER -> folderKey(itemId)
            SHARED_KIND_CONTAINER -> containerKey(itemId)
            else -> null
        }
        viewModelScope.launch {
            val outcome = withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_drive_in_progress),
                explorerKey = explorerKey,
            ) { update ->
                if (itemKind == SHARED_KIND_NOTE && noteEditorSession.editorStateFlow.value.noteId == itemId) {
                    noteEditorSession.flush()
                }
                service.shareItemPublicly(itemKind, itemId, accessMode) { progress ->
                    update(shareProgressText(progress))
                }
            }
            when (outcome) {
                is SharePublicOutcome.Ok -> {
                    copyShareUrlAndNotify(outcome.shareUrl, shareCopiedMessageForMode(outcome.accessMode))
                }
                SharePublicOutcome.EncryptedNotSupported -> showSnackbar(Res.string.share_drive_encrypted_unsupported)
                SharePublicOutcome.NotSignedIn -> showSnackbar(Res.string.share_drive_not_signed_in)
                SharePublicOutcome.NotSyncedYet -> showSnackbar(Res.string.share_drive_not_synced)
                SharePublicOutcome.Offline -> showSnackbar(Res.string.share_drive_offline)
                SharePublicOutcome.MustReconnect -> showSnackbar(Res.string.share_drive_must_reconnect)
                SharePublicOutcome.ItemNotFound, is SharePublicOutcome.Failed -> showSnackbar(Res.string.share_drive_failed)
            }
        }
    }

    private fun setPublicShareMode(out: SharedOutEntity, accessMode: String) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val outcome = withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_drive_updating),
            ) { update ->
                service.setPublicShareMode(out, accessMode) { progress ->
                    update(
                        shareProgressText(
                            progress = progress,
                            defaultPublishingRes = Res.string.share_drive_updating,
                            defaultPreparingRes = Res.string.share_drive_updating,
                        )
                    )
                }
            }
            when (outcome) {
                is SharePublicOutcome.Ok -> {
                    if (outcome.shareUrl != out.shareUrl) {
                        copyShareUrlAndNotify(outcome.shareUrl, shareCopiedMessageForMode(outcome.accessMode))
                    } else {
                        val msg = if (outcome.accessMode == SHARED_MODE_READ_WRITE) {
                            Res.string.share_drive_mode_updated_rw
                        } else {
                            Res.string.share_drive_mode_updated_ro
                        }
                        noteeManager.triggerNoteeSuccessSnackBar(NativeText.ResourceText(msg))
                    }
                }
                SharePublicOutcome.NotSignedIn -> showSnackbar(Res.string.share_drive_not_signed_in)
                SharePublicOutcome.NotSyncedYet -> showSnackbar(Res.string.share_drive_not_synced)
                SharePublicOutcome.Offline -> showSnackbar(Res.string.share_drive_offline)
                SharePublicOutcome.MustReconnect -> showSnackbar(Res.string.share_drive_must_reconnect)
                else -> showSnackbar(Res.string.share_drive_failed)
            }
        }
    }

    private fun openAddCollaboratorDialog(out: SharedOutEntity) {
        val inputState = MutableStateFlow("")
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.LinkPlus,
                dialogTitleResourceId = Res.string.share_drive_add_collaborator_title,
                dialogTextResourceId = Res.string.share_drive_add_collaborator_hint,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.share_drive_add_collaborator_confirm,
                additionalContent = {
                    com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = inputState,
                        labelResourceId = Res.string.share_drive_add_collaborator_placeholder,
                    )
                },
                onConfirmation = { addCollaboratorLink(out, inputState.value) },
            )
        )
    }

    private fun addCollaboratorLink(out: SharedOutEntity, rawUrlOrId: String) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val res = withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_drive_adding_collaborator),
            ) {
                service.addCollaboratorLink(out, rawUrlOrId)
            }
            when (res) {
                is AddCollaboratorOutcome.Ok -> {
                    val addedEmail = res.email
                    val msg = when {
                        res.alreadyAdded -> com.melanoxy.noteelus.core.common.getString(Res.string.share_drive_collaborator_already_added)
                        !addedEmail.isNullOrBlank() -> com.melanoxy.noteelus.core.common.getString(Res.string.share_drive_collaborator_added, addedEmail)
                        else -> com.melanoxy.noteelus.core.common.getString(Res.string.share_drive_collaborator_added_generic)
                    }
                    noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
                }
                AddCollaboratorOutcome.InvalidLink -> showSnackbar(Res.string.share_connect_invalid)
                AddCollaboratorOutcome.WrongTarget -> showSnackbar(Res.string.share_drive_collaborator_wrong_target)
                AddCollaboratorOutcome.NotFoundOrPrivate -> showSnackbar(Res.string.share_connect_not_found_or_private)
                AddCollaboratorOutcome.Offline -> showSnackbar(Res.string.share_drive_offline)
                is AddCollaboratorOutcome.Failed -> showSnackbar(Res.string.share_drive_failed)
            }
        }
    }

    private fun copyCollaboratorReturnLink(linkId: Long) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val url = withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_contrib_preparing),
            ) {
                service.getOrPublishContributorShareUrl(linkId)
            }
            if (url == null) {
                showSnackbar(Res.string.share_contrib_requires_drive)
            } else {
                copyShareUrlAndNotify(url, Res.string.share_contrib_return_link_copied)
            }
        }
    }

    private fun copyShareUrlAndNotify(url: String, message: StringResource = Res.string.share_drive_link_copied) {
        viewModelScope.launch {
            try {
                noteSharer.shareText(subject = "Noteelus", text = url)
                noteeManager.triggerNoteeSuccessSnackBar(NativeText.ResourceText(message))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                showSnackbar(Res.string.snackbar_share_failed)
            }
        }
    }

    private fun stopPublicSharing(out: SharedOutEntity) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_drive_stopping),
            ) {
                service.stopPublicSharing(out)
            }
            showSnackbar(Res.string.share_drive_stopped)
        }
    }

    private fun openConnectSharedLinkDialog() {
        val inputState = MutableStateFlow("")
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.LinkPlus,
                dialogTitleResourceId = Res.string.share_connect_dialog_title,
                dialogTextResourceId = Res.string.share_connect_dialog_hint,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.share_connect_confirm,
                additionalContent = {
                    com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = inputState,
                        labelResourceId = Res.string.share_connect_dialog_placeholder,
                    )
                },
                onConfirmation = { connectSharedLink(inputState.value) },
            )
        )
    }

    private fun connectSharedLink(rawUrlOrId: String) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val res = withBusyShareStatus(
                initial = NativeText.ResourceText(Res.string.share_connect_connecting),
            ) { update ->
                service.connectSharedLink(rawUrlOrId) { progress ->
                    update(
                        shareProgressText(
                            progress = progress,
                            defaultPublishingRes = Res.string.share_connect_connecting,
                            defaultPreparingRes = Res.string.share_connect_connecting,
                        )
                    )
                }
            }
            when (res) {
                is ConnectSharedOutcome.Connected -> {
                    val msg = if (res.alreadyConnected) {
                        com.melanoxy.noteelus.core.common.getString(Res.string.share_connect_already_connected, res.title)
                    } else {
                        com.melanoxy.noteelus.core.common.getString(Res.string.share_connect_success, res.title)
                    }
                    noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
                    if (res.accessMode == SHARED_MODE_READ_WRITE) {
                        val contribUrl = res.contributorShareUrl
                        if (contribUrl != null && !res.alreadyConnected) {
                            showContributorReturnDialog(contribUrl, res.title)
                        } else if (contribUrl == null) {
                            showSnackbar(Res.string.share_contrib_requires_drive)
                        }
                    }
                }
                ConnectSharedOutcome.InvalidLink -> showSnackbar(Res.string.share_connect_invalid)
                ConnectSharedOutcome.NotFoundOrPrivate -> showSnackbar(Res.string.share_connect_not_found_or_private)
                ConnectSharedOutcome.Offline -> showSnackbar(Res.string.share_drive_offline)
                is ConnectSharedOutcome.Failed -> showSnackbar(Res.string.share_drive_failed)
            }
        }
    }

    private fun showContributorReturnDialog(contribUrl: String, title: String) {
        val urlState = MutableStateFlow(contribUrl)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Link,
                dialogTitleResourceId = Res.string.share_contrib_dialog_title,
                dialogTextResourceId = Res.string.share_contrib_dialog_hint,
                dialogTextArgument = title,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.share_contrib_copy_action,
                additionalContent = {
                    com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = urlState,
                        labelResourceId = Res.string.share_drive_copy_link,
                    )
                },
                onConfirmation = {
                    copyShareUrlAndNotify(contribUrl, Res.string.share_contrib_return_link_copied)
                },
            )
        )
    }

    private fun duplicateSharedLinkToSpace(linkId: Long) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val outcome = service.duplicateSharedItemLocally(linkId)
            if (outcome == com.melanoxy.noteelus.core.database.model.PasteOutcome.Pasted) {
                noteeManager.triggerNoteeSuccessSnackBar(NativeText.ResourceText(Res.string.shared_with_me_copied_to_space))
            }
        }
    }

    private fun createLanSpace(peer: LanPeer?) {
        val service = lanSpaceService ?: return
        viewModelScope.launch {
            val baseName = getString(Res.string.lan_space_default_name)
            val initialName = if (peer != null) "LAN · ${peer.deviceName}" else baseName
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    dialogTitleResourceId = Res.string.lan_space_create_title,
                    wholeContent = { steps ->
                        CreateLanSpaceDialog(
                            initialName = initialName,
                            peerName = peer?.deviceName,
                            onDismiss = { steps.show(null) },
                            onCreate = { name, accentColor, password ->
                                val id = service.createLanSpace(
                                    name = name,
                                    accentColor = accentColor,
                                    invitePeer = peer,
                                    password = password,
                                )
                                steps.show(null)
                                noteRepository.selectSpace(id, reopenLastNote = false)
                                val msg = getString(Res.string.lan_space_created_snackbar, name)
                                noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
                            },
                        )
                    },
                )
            )
        }
    }

    private fun joinLanRoom(room: LanRoomAnnouncement, peer: LanPeer) {
        val service = lanSpaceService ?: return
        if (!room.requiresPassword) {
            viewModelScope.launch {
                val id = service.joinLanRoom(room, peer)
                if (id <= 0L) return@launch
                noteRepository.selectSpace(id, reopenLastNote = false)
                val msg = getString(Res.string.lan_space_joined_snackbar, room.roomName)
                noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
            }
            return
        }
        viewModelScope.launch {
            val message = getString(Res.string.lan_space_join_password_message, room.roomName, peer.deviceName)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    dialogTitleResourceId = Res.string.lan_space_join_password_title,
                    wholeContent = { steps ->
                        LanSpacePasswordPromptDialog(
                            titleRes = Res.string.lan_space_join_password_title,
                            message = message,
                            confirmTextRes = Res.string.lan_space_invite_accept,
                            dismissTextRes = Res.string.dialog_box_dismiss_button,
                            icon = ActionbarIconPack.LanWifi,
                            onDismiss = { steps.show(null) },
                            onSubmitPassword = { password ->
                                val result = service.verifyAndJoinLanRoom(room, peer, password)
                                if (result is LanJoinResult.Joined) {
                                    steps.show(null)
                                    noteRepository.selectSpace(result.spaceId, reopenLastNote = false)
                                    val msg = getString(Res.string.lan_space_joined_snackbar, result.roomName)
                                    noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(msg))
                                }
                                result
                            },
                        )
                    },
                )
            )
        }
    }

    private fun manageLanSpacePasswordDialog(spaceId: Long) {
        val service = lanSpaceService ?: return
        val space = spacesTreeStateFlow.value.spaces.firstOrNull { it.space.id == spaceId }?.space ?: return
        if (!space.isLanSpace) return
        val currentlyProtected = service.isRoomProtected(space.uuid)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                dialogTitleResourceId = Res.string.lan_space_password_dialog_title,
                wholeContent = { steps ->
                    ManageLanSpacePasswordDialog(
                        spaceName = space.name,
                        currentlyProtected = currentlyProtected,
                        onDismiss = { steps.show(null) },
                        onSavePassword = { newPassword ->
                            val ok = service.setLanSpacePassword(spaceId, newPassword)
                            if (ok) {
                                steps.show(null)
                                noteeManager.triggerNoteeSuccessSnackBar(
                                    NativeText.ResourceText(Res.string.lan_space_password_saved_snackbar)
                                )
                            }
                            ok
                        },
                        onRemovePassword = {
                            val ok = service.setLanSpacePassword(spaceId, null)
                            if (ok) {
                                steps.show(null)
                                noteeManager.triggerNoteeSuccessSnackBar(
                                    NativeText.ResourceText(Res.string.lan_space_password_removed_snackbar)
                                )
                            }
                            ok
                        },
                    )
                },
            )
        )
    }

    private fun unlockLanSpaceDialog(spaceId: Long) {
        val service = lanSpaceService ?: return
        val space = spacesTreeStateFlow.value.spaces.firstOrNull { it.space.id == spaceId }?.space ?: return
        if (!space.isLanSpace) return
        viewModelScope.launch {
            val message = getString(Res.string.lan_space_unlock_message, space.name)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    dialogTitleResourceId = Res.string.lan_space_unlock_title,
                    wholeContent = { steps ->
                        LanSpacePasswordPromptDialog(
                            titleRes = Res.string.lan_space_unlock_title,
                            message = message,
                            confirmTextRes = Res.string.dialog_box_confirm_button,
                            dismissTextRes = Res.string.dialog_box_dismiss_button,
                            onDismiss = { steps.show(null) },
                            onSubmitPassword = { password ->
                                val result = service.unlockLanRoom(space.uuid, password)
                                if (result is LanJoinResult.Joined) {
                                    steps.show(null)
                                }
                                result
                            },
                        )
                    },
                )
            )
        }
    }

    private fun leaveLanSpace(spaceId: Long) {
        val service = lanSpaceService ?: return
        if (spacesTreeStateFlow.value.spaces.size <= 1) return
        viewModelScope.launch {
            service.leaveLanSpace(spaceId)
        }
    }

    private fun showLanInviteDialog(invite: LanInvitePrompt) {
        val service = lanSpaceService ?: return
        if (!invite.requiresPassword) {
            viewModelScope.launch {
                val message = getString(Res.string.lan_space_invite_message, invite.hostDeviceName, invite.roomName)
                noteeManager.triggerNoteeDialogBox(
                    NoteeDialogBoxStateItem(
                        topCenterImageVector = ActionbarIconPack.LanWifi,
                        dialogTitleResourceId = Res.string.lan_space_invite_title,
                        dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
                        dialogTextArgument = message,
                        dismissTextResourceId = Res.string.lan_space_invite_decline,
                        confirmTextResourceId = Res.string.lan_space_invite_accept,
                        onDismissRequest = { service.dismissInvite(invite.roomUuid) },
                        onConfirmation = {
                            val id = service.acceptInvite(invite)
                            if (id > 0L) {
                                noteRepository.selectSpace(id, reopenLastNote = false)
                                val joinedName = noteRepository.spacesFlow.first().firstOrNull { it.id == id }?.name ?: invite.roomName
                                val joinedMsg = getString(Res.string.lan_space_joined_snackbar, joinedName)
                                noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(joinedMsg))
                            }
                        },
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            val message = getString(Res.string.lan_space_invite_password_message, invite.hostDeviceName, invite.roomName)
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    dialogTitleResourceId = Res.string.lan_space_invite_title,
                    wholeContent = { steps ->
                        LanSpacePasswordPromptDialog(
                            titleRes = Res.string.lan_space_invite_title,
                            message = message,
                            confirmTextRes = Res.string.lan_space_invite_accept,
                            dismissTextRes = Res.string.lan_space_invite_decline,
                            icon = ActionbarIconPack.LanWifi,
                            onDismiss = {
                                service.dismissInvite(invite.roomUuid)
                                steps.show(null)
                            },
                            onSubmitPassword = { password ->
                                val result = service.acceptInviteWithPassword(invite, password)
                                if (result is LanJoinResult.Joined) {
                                    steps.show(null)
                                    noteRepository.selectSpace(result.spaceId, reopenLastNote = false)
                                    val joinedMsg = getString(Res.string.lan_space_joined_snackbar, result.roomName)
                                    noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(joinedMsg))
                                }
                                result
                            },
                        )
                    },
                )
            )
        }
    }

    private fun sendNoteToLanPeer(noteId: Long, peer: LanPeer) {
        val service = lanDirectTransferService ?: return
        service.sendNote(peer, noteId)
    }

    private fun sendDiskFilesToLanPeer(peer: LanPeer) {
        val service = lanDirectTransferService ?: return
        if (fileDialogJob?.isActive == true) return
        fileDialogJob = viewModelScope.launch {
            val outgoing = pickDiskFilesForLanSend()
            if (outgoing.isNotEmpty()) {
                service.sendFiles(peer, outgoing)
            }
        }
    }

    private fun maybeShowNextDirectOffer() {
        val service = lanDirectTransferService ?: return
        if (activeDirectOfferId != null) return
        val next = service.pendingOffersFlow.value.firstOrNull() ?: return
        activeDirectOfferId = next.transferId
        showLanDirectReceiveDialog(next)
    }

    private fun onDirectOfferDialogClosed(transferId: String) {
        if (activeDirectOfferId == transferId) {
            activeDirectOfferId = null
            maybeShowNextDirectOffer()
        }
    }

    private fun showLanDirectReceiveDialog(offer: LanIncomingDirectOffer) {
        val service = lanDirectTransferService ?: return
        viewModelScope.launch {
            val (canAdd, currentTitle) = service.canAddToCurrentNote()
            if (activeDirectOfferId != offer.transferId) return@launch
            if (service.pendingOffersFlow.value.none { it.transferId == offer.transferId }) {
                onDirectOfferDialogClosed(offer.transferId)
                return@launch
            }
            val defaultDest = userPreferencesRepository.lanReceiveDestinationFlow.value
            val diskLabel = service.diskFolderLabel()
            noteeManager.triggerNoteeDialogBox(
                NoteeDialogBoxStateItem(
                    wholeContent = { steps ->
                        val pendingOffers by service.pendingOffersFlow.collectAsState()
                        LaunchedEffect(pendingOffers) {
                            if (pendingOffers.none { it.transferId == offer.transferId }) {
                                steps.show(null)
                                onDirectOfferDialogClosed(offer.transferId)
                            }
                        }
                        LanDirectReceiveDialog(
                            offer = offer,
                            defaultDestination = defaultDest,
                            diskFolderLabel = diskLabel,
                            canAddToCurrentNote = canAdd,
                            currentNoteTitle = currentTitle,
                            onDecline = {
                                service.declineOffer(offer.transferId)
                                steps.show(null)
                                onDirectOfferDialogClosed(offer.transferId)
                            },
                            onAccept = { target ->
                                service.acceptOffer(offer.transferId, target)
                                steps.show(null)
                                onDirectOfferDialogClosed(offer.transferId)
                            },
                        )
                    },
                )
            )
        }
    }

    private suspend fun handleLanDirectTransferEvent(event: LanDirectTransferEvent) {
        when (event) {
            is LanDirectTransferEvent.Sent -> {
                noteeManager.triggerNoteeSuccessSnackBar(NativeText.StringText(getString(Res.string.lan_send_success, event.label, event.peerName)))
            }
            is LanDirectTransferEvent.SendDeclined -> {
                val msg = when (event.reason) {
                    "locked" -> getString(Res.string.lan_send_peer_locked, event.peerName)
                    "no_space" -> getString(Res.string.lan_send_peer_no_space, event.peerName)
                    // A Noteelus of before the files went from disk to disk
                    "too_large" -> getString(Res.string.lan_send_peer_refuses_size, event.peerName)
                    else -> getString(Res.string.lan_send_declined, event.peerName)
                }
                noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
            }
            is LanDirectTransferEvent.SendFailed -> {
                val msg = when (event.reason) {
                    "too_large" -> getString(Res.string.lan_send_too_large)
                    "keychain_blocked" -> getString(Res.string.lan_send_note_keychain_blocked)
                    "vault_locked" -> getString(Res.string.lan_send_note_locked_blocked)
                    else -> getString(Res.string.lan_send_failed, event.peerName)
                }
                noteeManager.triggerNoteeSnackBar(NativeText.StringText(msg))
            }
            is LanDirectTransferEvent.ReceivedToDisk -> {
                noteeManager.triggerNoteeSuccessSnackBar(
                    NativeText.StringText(getString(Res.string.lan_receive_saved_disk, event.savedNames.size, event.senderName, event.locationLabel))
                )
            }
            is LanDirectTransferEvent.ReceivedToNote -> {
                noteeManager.triggerNoteeSuccessSnackBar(
                    NativeText.StringText(getString(Res.string.lan_receive_saved_note, event.senderName, event.noteTitle))
                )
            }
            is LanDirectTransferEvent.ReceiveFailed -> {
                val message = if (event.reason == "no_space") Res.string.lan_receive_no_space else Res.string.lan_receive_failed
                noteeManager.triggerNoteeSnackBar(NativeText.StringText(getString(message, event.senderName)))
            }
        }
    }

    private fun duplicateSharedNoteToSpace(noteId: Long) {
        val service = sharedDriveService ?: return
        viewModelScope.launch {
            val outcome = service.duplicateSharedNoteLocally(noteId)
            if (outcome == com.melanoxy.noteelus.core.database.model.PasteOutcome.Pasted) {
                noteeManager.triggerNoteeSuccessSnackBar(NativeText.ResourceText(Res.string.shared_with_me_copied_to_space))
            }
        }
    }

    private fun moveSelectedExplorerItem(direction: MoveDirection) {
        val selected = explorerElementSelectedStateFlow.value ?: return
        viewModelScope.launch {
            when (selected) {
                is ContainerElement -> noteRepository.moveContainer(selected.id, direction)
                is FolderElement -> noteRepository.moveFolder(selected.id, direction)
                is NoteElement -> noteRepository.moveNote(selected.id, direction)
            }
        }
    }

    // Nouveau conteneur: a name and a colour, grey unless another is chosen. It comes last among
    // the containers
    private fun createContainer() {
        val nameMutableStateFlow = MutableStateFlow("")
        val colorMutableStateFlow = MutableStateFlow<ContainerColor>(ContainerColor.Grey)
        val isKeychainMutableStateFlow = if (containerDialogs?.vault?.isAvailable == true) MutableStateFlow(false) else null
        noteeManager.triggerNoteeDialogBox(
            noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.BoxPlus,
                dialogTitleResourceId = Res.string.dialog_box_title_create_new_container,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_button,
                onConfirmation = {
                    if (nameMutableStateFlow.value.isEmpty()) {
                        showSnackbar(Res.string.snackbar_field_empty)
                    } else if (isKeychainMutableStateFlow?.value == true) {
                        containerDialogs?.startCreateKeychain(
                            name = nameMutableStateFlow.value,
                            color = colorMutableStateFlow.value,
                            spaceId = noteRepository.activeSpaceIdFlow.value,
                        ) { createdId ->
                            viewModelScope.launch {
                                noteEditorSession.selectContainer(createdId)
                                emitExplorerEvent(ExplorerEvent.ExpandOnceOpen(containerKey(createdId)))
                            }
                        }
                    } else {
                        noteRepository.createContainer(nameMutableStateFlow.value, colorMutableStateFlow.value)
                    }
                },
                additionalContent = { ContainerNameAndColorFields(nameMutableStateFlow, colorMutableStateFlow, isKeychainMutableStateFlow) }
            )
        )
    }

    // The question says how many notes go to the Corbeille with the container. A locked one says
    // nothing of what it holds, not even how much, and asks for no password: its password brings
    // it back out of the Corbeille (§5)
    private fun confirmContainerDeletion(container: ContainerElement) {
        if (container.isLocked) {
            noteeManager.triggerNoteeDialogBox(
                noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                    topCenterImageVector = ActionbarIconPack.Trash,
                    dialogTitleResourceId = Res.string.delete_locked_title,
                    dialogTitleArgument = container.name,
                    dialogTextResourceId = Res.string.delete_locked_text,
                    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                    confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                    isConfirmDestructive = true,
                    onConfirmation = {
                        noteRepository.deleteContainer(container.id)
                        afterDeletion()
                    }
                )
            )
            return
        }
        viewModelScope.launch {
            val count = noteRepository.getContainerNoteCountFlow(container.id).first()
            val text = if (count == 0) getString(Res.string.dialog_box_text_delete_empty_container, container.name)
            else getPluralString(Res.plurals.dialog_box_text_delete_container, count, container.name, count)
            noteeManager.triggerNoteeDialogBox(
                noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                    topCenterImageVector = ActionbarIconPack.Trash,
                    dialogTitleResourceId = Res.string.dialog_box_title_delete_container,
                    dialogTextResourceId = Res.string.dialog_box_text_as_it_is,
                    dialogTextArgument = text,
                    dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                    confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                    isConfirmDestructive = true,
                    onConfirmation = {
                        noteRepository.deleteContainer(container.id)
                        afterDeletion()
                    }
                )
            )
        }
    }

    // The keys of the rows from the root to the open note, or to the folder or container chosen
    private fun explorerKeysOf(open: NoteEditorState): List<String> {
        val noteKey = open.noteId?.let { "n$it" }
        return when (val place = open.place) {
            is NotePlace.Container -> listOfNotNull(containerKey(place.containerId), noteKey)
            is NotePlace.Folder -> {
                val activeContainers = (spacesTreeStateFlow.value.activeBranch()?.tree ?: NotesTree()).containers
                val containerId = activeContainers
                    .firstOrNull { branch -> branch.folders.any { it.folder.id == place.folderId } }?.container?.id
                    ?: spacesTreeStateFlow.value.spaces.asSequence()
                        .flatMap { it.tree.containers.asSequence() }
                        .firstOrNull { branch -> branch.folders.any { it.folder.id == place.folderId } }?.container?.id
                listOfNotNull(containerId?.let(::containerKey), folderKey(place.folderId), noteKey)
            }
            null -> emptyList()
        }
    }

    // The element is the one the dialog names, it does not follow the selection after this point
    private fun confirmExplorerElementDeletion(
        explorerElement: ExplorerElement,
        dialogTitleResourceId: StringResource,
        dialogTextResourceId: StringResource,
        delete: suspend () -> Unit,
    ) {
        noteeManager.triggerNoteeDialogBox(
            noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Trash,
                dialogTitleResourceId = dialogTitleResourceId,
                dialogTextResourceId = dialogTextResourceId,
                dialogTextArgument = explorerElement.name,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                isConfirmDestructive = true,
                onConfirmation = {
                    delete()
                    afterDeletion()
                }
            )
        )
    }

    // A phone shows one view at a time: the editor is the first
    fun showEditor() {
        indexTwoPaneViewMutableStateFlow.value = 0
        noteeManager.setFirstScreenToFold(false)
    }

    private fun togglePane() {
        if (indexTwoPaneViewStateFlow.value == 0) indexTwoPaneViewMutableStateFlow.value = 1
        else indexTwoPaneViewMutableStateFlow.value = 0
    }

    // The keys down to the note a tab's menu asked the explorer to show, until it has
    private val noteToRevealMutableStateFlow = MutableStateFlow<List<String>?>(null)

    // Highlights the row of a note, from the tree as it is now, then does what follows
    private fun withNoteHighlighted(noteId: Long, then: () -> Unit) {
        viewModelScope.launch {
            val element = explorerElementsOf(noteRepository.getNotesTreeFlow().first()).noteElement(noteId)
                ?: noteRepository.getSpacesTreeFlow().first().spaces.firstNotNullOfOrNull { branch ->
                    explorerElementsOf(branch.tree).noteElement(noteId)
                }
                ?: return@launch
            explorerElementSelectedMutableStateFlow.value = element
            then()
        }
    }

    // Dupliquer, from a note's row or its tab: the copy opens, as a new note does, and its row is
    // the one highlighted once the tree shows it, so that what the explorer's tools act on is the
    // note on the screen. A note deleted since says so, as Coller does
    private fun duplicateNote(noteId: Long) {
        viewModelScope.launch {
            val copyId = noteRepository.duplicateNote(noteId, getString(Res.string.explorer_copy_suffix))
                ?: return@launch showSnackbar(Res.string.snackbar_paste_source_gone)
            noteEditorSession.openNote(copyId)
            val copy = withTimeoutOrNull(2_000) {
                spacesTreeStateFlow.map { explorerElementsOf(it.activeBranch()?.tree ?: NotesTree()).noteElement(copyId) }.filterNotNull().first()
            } ?: return@launch
            explorerElementSelectedMutableStateFlow.value = copy
        }
    }

    private fun openLocalTranslator(initialText: String = "", autoTranslate: Boolean = false) {
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                wholeContent = { steps ->
                    LocalTranslatorDialog(
                        initialSourceText = initialText,
                        autoTranslateOnOpen = autoTranslate,
                        onSaveAsNote = { title, body ->
                            viewModelScope.launch {
                                val place = noteEditorSession.editorStateFlow.value.place
                                    ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
                                if (place != null) {
                                    noteRepository.importNotes(place, listOf(title to body))
                                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.local_ai_saved_as_note))
                                }
                            }
                        },
                        onDismiss = { steps.show(null) },
                    )
                },
            ),
        )
    }

    private fun createNewNoteAt(place: NotePlace) {
        if (isDesktop) {
            viewModelScope.launch {
                noteRepository.createNewNote(place)
                closeDrawer()
            }
            return
        }
        val noteNameMutableStateFlow = MutableStateFlow("")
        noteeManager.triggerNoteeDialogBox(
            noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                topCenterImageVector = NoteeIconPack.FilePlus2,
                dialogTitleResourceId = Res.string.action_item_new_note,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_button,
                onConfirmation = {
                    val chosenTitle = noteNameMutableStateFlow.value.trim().ifEmpty { null }
                    noteRepository.createNewNote(place, title = chosenTitle)
                    closeDrawer()
                },
                additionalContent = {
                    NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = noteNameMutableStateFlow,
                        labelResourceId = Res.string.dialog_box_hint_note_name,
                    )
                },
            )
        )
    }

    private fun createWhiteboardNote(explicitPlace: NotePlace?) {
        viewModelScope.launch {
            spaceSwitchJob?.join()
            val selected = explorerElementSelectedStateFlow.value
            val selectedPlace = when (selected) {
                is ContainerElement -> selected.notePlace.takeUnless { selected.isLocked }
                is FolderElement -> selected.notePlace
                is NoteElement -> selected.notePlace
                null -> null
            }
            var place = explicitPlace
                ?: selectedPlace
                ?: noteEditorSession.editorStateFlow.value.place
                ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
            if (place != null && noteRepository.isKeychainPlace(place)) {
                place = noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
                    ?.takeUnless { noteRepository.isKeychainPlace(it) }
            }
            if (place == null) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_no_folder_selected))
                return@launch
            }

            val defaultTitle = getString(Res.string.whiteboard_untitled)
            val storedName = whiteboardStorageService?.saveBoard(
                noteId = null,
                draftPlace = place,
                openText = null,
                boardTitle = defaultTitle,
                doc = WhiteboardDocument(),
            ) ?: "${randomUUID}.noteeboard"
            val initialContent = formatNoteeBoardFence(
                isStandalone = true,
                title = defaultTitle,
                storedFileName = storedName,
                linkedNoteUuid = null,
            )
            val noteId = noteRepository.createNote(
                place = place,
                title = defaultTitle,
                content = initialContent,
                uuid = randomUUID,
            )
            noteRepository.setNoteIcon(noteId, NoteIcon.Whiteboard.wireValue, null)
            noteRepository.openNoteAcrossSpaces(noteId)
            closeDrawer()
        }
    }

    private fun emitExplorerEvent(event: ExplorerEvent) {
        viewModelScope.launch {
            explorerEventMutableSharedFlow.emit(event)
        }
    }

}

// The view a phone shows first: the editor (0) on desktop, where both are side by side, else the rendered pane (1)
fun firstPaneIndex(isDesktop: Boolean): Int = if (isDesktop) 0 else 1

// The actions of the phone drawer's panel and of the desktop bar, in their order. Outside the
// view model so that a test can see what each one sends
fun actionStateItems(
    isOpenNoteFavorite: Boolean = false,
    isAgendaOpen: Boolean = false,
    isNotesMapOpen: Boolean = false,
    isComicLibraryOpen: Boolean = false,
    onActionClick: (ActionBarAction) -> Unit
) = listOf(
    ActionStateItem(imageVector = if (isOpenNoteFavorite) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
        labelResourceId = Res.string.action_item_bookmark_note,
        shortLabelResourceId = Res.string.action_item_bookmark_note_short,
        // Blue only while the note is a favourite, the colour of the other icons otherwise
        iconTint = if (isOpenNoteFavorite) SteelBlueColor else null,
        onClick = { onActionClick(ActionBarAction.BookmarkCurrentNote) }),
    ActionStateItem(imageVector = NoteeIconPack.FilePlus2,
        labelResourceId = Res.string.action_item_new_note,
        shortLabelResourceId = Res.string.action_item_new_note_short,
        panelSlot = ActionPanelSlot.InExplorerToolbar,
        onClick = { onActionClick(ActionBarAction.CreateNewNote) }),
    ActionStateItem(
        imageVector = ActionbarIconPack.Dots,
    ),
    ActionStateItem(imageVector = ActionbarIconPack.FileSymlink,
        labelResourceId = Res.string.action_item_import_note,
        shortLabelResourceId = Res.string.action_item_import_note_short,
        onClick = { onActionClick(ActionBarAction.ImportNote) }),
    ActionStateItem(imageVector = ActionbarIconPack.FileDownload,
        labelResourceId = Res.string.action_item_download_note,
        shortLabelResourceId = Res.string.action_item_download_note_short,
        panelSlot = ActionPanelSlot.ExportMenu,
        onClick = { onActionClick(ActionBarAction.DownloadCurrentNote) }),
    ActionStateItem(imageVector = ActionbarIconPack.FolderDown,
        labelResourceId = Res.string.action_item_download_folder,
        shortLabelResourceId = Res.string.action_item_download_folder_short,
        panelSlot = ActionPanelSlot.ExportMenu,
        onClick = { onActionClick(ActionBarAction.DownloadCurrentFolder) }),
    ActionStateItem(
        imageVector = ActionbarIconPack.Dots,
    ),
    ActionStateItem(imageVector = ActionbarIconPack.FileTypeJpg,
        labelResourceId = Res.string.action_item_export_note_as_image,
        shortLabelResourceId = Res.string.action_item_export_note_as_image_short,
        panelSlot = ActionPanelSlot.ExportMenu,
        onClick = { onActionClick(ActionBarAction.ExportCurrentNoteAsImage) }),
    ActionStateItem(imageVector = ActionbarIconPack.FileTypePdf,
        labelResourceId = Res.string.action_item_export_note_as_pdf,
        shortLabelResourceId = Res.string.action_item_export_note_as_pdf_short,
        panelSlot = ActionPanelSlot.ExportMenu,
        onClick = { onActionClick(ActionBarAction.ExportCurrentNoteAsPdf) }),
    ActionStateItem(imageVector = ActionbarIconPack.Share,
        labelResourceId = Res.string.action_item_share_note,
        shortLabelResourceId = Res.string.action_item_share_note_short,
        panelSlot = ActionPanelSlot.Share,
        onClick = { onActionClick(ActionBarAction.ShareCurrentNote) }),
    ActionStateItem(
        imageVector = ActionbarIconPack.Dots,
    ),
    ActionStateItem(imageVector = AgendaEntrySign,
        labelResourceId = Res.string.action_item_agenda,
        shortLabelResourceId = Res.string.action_item_agenda_short,
        isAPlace = true,
        shortcut = KeyShortcut.AGENDA,
        isSelected = isAgendaOpen,
        onClick = { onActionClick(ActionBarAction.OpenAgenda) }),
    ActionStateItem(imageVector = FilesEntrySign,
        labelResourceId = Res.string.action_item_files,
        shortLabelResourceId = Res.string.action_item_files_short,
        isAPlace = true,
        shortcut = KeyShortcut.FILES,
        onClick = { onActionClick(ActionBarAction.OpenFilesLibrary) }),
    ActionStateItem(imageVector = NotesMapEntrySign,
        labelResourceId = Res.string.action_item_notes_map,
        shortLabelResourceId = Res.string.action_item_notes_map_short,
        isAPlace = true,
        shortcut = KeyShortcut.NOTES_MAP,
        isSelected = isNotesMapOpen,
        onClick = { onActionClick(ActionBarAction.OpenNotesMap) }),
    ActionStateItem(imageVector = ComicLibraryEntrySign,
        labelResourceId = Res.string.action_item_comic_library,
        shortLabelResourceId = Res.string.action_item_comic_library_short,
        isAPlace = true,
        shortcut = KeyShortcut.COMIC_LIBRARY,
        isSelected = isComicLibraryOpen,
        onClick = { onActionClick(ActionBarAction.OpenComicLibrary) }),
)

// The zip whole, never more than most bytes: null beyond, before it is all read. Its size is
// asked first; a file that does not say it is read in pieces up to the bound
suspend fun zipBytesAtMost(file: PlatformFile, most: Long): ByteArray? {
    val size = runCatching { file.getSize() }.getOrNull()
    if (size != null && size > most) return null
    return file.getStream().use { stream ->
        var bytes = ByteArray((size ?: (1L shl 20)).coerceAtMost(most).toInt())
        val chunk = ByteArray(64 * 1024)
        var at = 0
        while (true) {
            val count = stream.readInto(chunk, chunk.size)
            if (count <= 0) break
            if (at + count.toLong() > most) return@use null
            if (at + count > bytes.size) bytes = bytes.copyOf(minOf(most, maxOf(at + count.toLong(), bytes.size * 2L)).toInt())
            chunk.copyInto(bytes, at, 0, count)
            at += count
        }
        if (at == bytes.size) bytes else bytes.copyOf(at)
    }
}

private fun areSpacesTreesExplorerEquivalent(old: SpacesTree, new: SpacesTree): Boolean {
    if (old === new) return true
    if (old.activeSpaceId != new.activeSpaceId || old.spaces.size != new.spaces.size) return false
    for (i in old.spaces.indices) {
        val ob = old.spaces[i]
        val nb = new.spaces[i]
        val os = ob.space
        val ns = nb.space
        if (os.id != ns.id ||
            os.name != ns.name ||
            os.accentColor != ns.accentColor ||
            os.driveAccountEmail != ns.driveAccountEmail ||
            os.position != ns.position ||
            os.uuid != ns.uuid ||
            os.deletedAt != ns.deletedAt
        ) return false
        if (!areNotesTreesExplorerEquivalent(ob.tree, nb.tree)) return false
    }
    return true
}

private fun areNotesTreesExplorerEquivalent(old: NotesTree, new: NotesTree): Boolean {
    if (old === new) return true
    if (old.containers.size != new.containers.size || old.folders.size != new.folders.size) return false
    for (i in old.containers.indices) {
        val oc = old.containers[i]
        val nc = new.containers[i]
        if (oc.isLocked != nc.isLocked) return false
        val oEntity = oc.container
        val nEntity = nc.container
        if (oEntity.id != nEntity.id ||
            oEntity.name != nEntity.name ||
            oEntity.color != nEntity.color ||
            oEntity.position != nEntity.position ||
            oEntity.spaceId != nEntity.spaceId ||
            oEntity.isEncrypted != nEntity.isEncrypted ||
            oEntity.isKeychain != nEntity.isKeychain ||
            oEntity.uuid != nEntity.uuid ||
            oEntity.deletedAt != nEntity.deletedAt
        ) return false
        if (oc.folders.size != nc.folders.size) return false
        for (j in oc.folders.indices) {
            if (!areFolderBranchesExplorerEquivalent(oc.folders[j], nc.folders[j])) return false
        }
        if (!areNoteListsExplorerEquivalent(oc.notes, nc.notes)) return false
    }
    for (i in old.folders.indices) {
        if (!areFolderBranchesExplorerEquivalent(old.folders[i], new.folders[i])) return false
    }
    return true
}

private fun areFolderBranchesExplorerEquivalent(
    old: com.melanoxy.noteelus.core.database.model.FolderBranch,
    new: com.melanoxy.noteelus.core.database.model.FolderBranch,
): Boolean {
    val of = old.folder
    val nf = new.folder
    if (of.id != nf.id ||
        of.name != nf.name ||
        of.position != nf.position ||
        of.containerId != nf.containerId ||
        of.spaceId != nf.spaceId ||
        of.creationInstant != nf.creationInstant ||
        of.uuid != nf.uuid ||
        of.deletedAt != nf.deletedAt ||
        of.waitsForSeal != nf.waitsForSeal ||
        (of.sealedHead != null) != (nf.sealedHead != null)
    ) return false
    return areNoteListsExplorerEquivalent(old.notes, new.notes)
}

private fun areNoteListsExplorerEquivalent(old: List<NoteEntity>, new: List<NoteEntity>): Boolean {
    if (old.size != new.size) return false
    for (i in old.indices) {
        val o = old[i]
        val n = new[i]
        if (o.id != n.id ||
            o.folderId != n.folderId ||
            o.containerId != n.containerId ||
            o.title != n.title ||
            o.creationInstant != n.creationInstant ||
            o.uuid != n.uuid ||
            o.deletedAt != n.deletedAt ||
            o.position != n.position ||
            o.isFavorite != n.isFavorite ||
            o.waitsForSeal != n.waitsForSeal ||
            o.mediaStorage != n.mediaStorage ||
            o.icon != n.icon ||
            o.iconColor != n.iconColor ||
            (o.sealedHead != null) != (n.sealedHead != null) ||
            (o.sealedBody != null) != (n.sealedBody != null)
        ) return false
    }
    return true
}
