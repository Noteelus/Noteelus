package com.melanoxy.noteelus.feature.editor.composition

import com.melanoxy.noteelus.feature.shell.space.LanWebShareDialog
import com.melanoxy.noteelus.feature.shell.space.LanWebShareContent
import com.melanoxy.noteelus.data.lan.lanSharedFileOf
import com.melanoxy.noteelus.data.lan.StoredFileSources
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.core.resources.snackbar_note_copied
import androidx.compose.ui.graphics.ImageBitmap
import com.melanoxy.noteelus.core.common.FileType
import com.melanoxy.noteelus.feature.pane.CompositionAction
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionUiState
import com.melanoxy.noteelus.feature.pane.NoteeFocusRequest
import com.melanoxy.noteelus.feature.pane.NoteePaneBlock
import com.melanoxy.noteelus.feature.pane.NoteeShownEditing
import com.melanoxy.noteelus.feature.pane.NoteeShownKey
import com.melanoxy.noteelus.feature.pane.NoteeShownToolbar
import com.melanoxy.noteelus.feature.pane.NoteeShownWritten
import com.melanoxy.noteelus.feature.pane.PaneBuiltText
import com.melanoxy.noteelus.feature.pane.PaneInsertKind
import com.melanoxy.noteelus.feature.pane.PaneItemSource
import com.melanoxy.noteelus.feature.pane.PaneLinkOrigin
import com.melanoxy.noteelus.feature.pane.PaneNoteHeaderController
import com.melanoxy.noteelus.feature.pane.PanePiece
import com.melanoxy.noteelus.feature.pane.PanePieceTarget
import com.melanoxy.noteelus.feature.pane.PanePlace
import com.melanoxy.noteelus.feature.pane.toPanePlace
import com.melanoxy.noteelus.feature.pane.PlacedParagraph
import com.melanoxy.noteelus.feature.pane.currentBlockOf
import com.melanoxy.noteelus.feature.pane.isANoteWithNoBlock
import com.melanoxy.noteelus.feature.pane.isAnEmptyLine
import com.melanoxy.noteelus.feature.pane.noteeChipText
import com.melanoxy.noteelus.feature.pane.noteePaneBlockOf
import com.melanoxy.noteelus.feature.pane.noteeStyledText
import com.melanoxy.noteelus.feature.pane.paneBlockOf
import com.melanoxy.noteelus.feature.pane.replaceKeepingSelection
import com.melanoxy.noteelus.feature.pane.resolveBlock
import com.melanoxy.noteelus.feature.pane.toolbarWrite
import com.melanoxy.noteelus.feature.pane.typed
import com.melanoxy.noteelus.feature.pane.writeIntoBlock
import com.melanoxy.noteelus.feature.pane.writeIntoResolvedBlockOfNoteWithVersion
import com.melanoxy.noteelus.feature.pane.writePaneInsert
import com.melanoxy.noteelus.feature.pane.writePaneMove
import com.melanoxy.noteelus.feature.pane.writePanePieceMove
import com.melanoxy.noteelus.feature.editor.openNoteRemoteCursors
import com.melanoxy.noteelus.feature.editor.openNoteReadOnly
import com.melanoxy.noteelus.feature.editor.copyOpenReadOnlyNote
import com.melanoxy.noteelus.feature.editor.syncSharedLinks
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.lan.LanRemoteCursor
import com.melanoxy.noteelus.data.lan.LanDirectOutgoingFile
import com.melanoxy.noteelus.data.lan.LanDirectTransferService
import com.melanoxy.noteelus.data.lan.LanPeer
import com.melanoxy.noteelus.data.lan.LanSpaceService
import com.melanoxy.noteelus.core.common.mapSelectionRangeAcrossDiff
import com.melanoxy.noteelus.core.database.entities.note.mediaStorageMode
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.NoteMediaStorage
import com.melanoxy.noteelus.core.platform.evictedLocalFiles
import com.melanoxy.noteelus.core.resources.snackbar_attachment_open_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_download_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_downloaded_local
import com.melanoxy.noteelus.core.notee.noteeShownCaretIfInBlock
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.core.resources.note_value_locked
import com.melanoxy.noteelus.data.notes.vault.PaneFile
import com.melanoxy.noteelus.data.notes.vault.SealedNoteFiles
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.core.platform.FULL_IMAGE_CROP
import com.melanoxy.noteelus.core.platform.ImageEditSpec
import com.melanoxy.noteelus.core.platform.ImageTextReader
import com.melanoxy.noteelus.core.platform.MediaEditorEngine
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.database.entities.documentFile.DocumentFileEntity
import com.melanoxy.noteelus.data.notes.repository.documentFileRepository.DocumentFileRepository
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.platformIsWeb
import kotlinx.coroutines.flow.update
import com.melanoxy.noteelus.core.database.model.keysName
import com.melanoxy.noteelus.feature.editor.FileDropPlace
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import kotlinx.coroutines.flow.asStateFlow
import com.melanoxy.noteelus.core.notee.noteeParagraphAtTheEndOf
import com.melanoxy.noteelus.core.notee.noteeBlockInsertAfterLineEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertAtEmptyLineEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertBeforeEdit
import com.melanoxy.noteelus.core.notee.noteeKeepsItsBlocks
import com.melanoxy.noteelus.core.notee.noteeParagraphTextSegments
import com.melanoxy.noteelus.core.notee.noteeBlockInsertEdit
import com.melanoxy.noteelus.core.notee.noteeBlockInsertInContainerEdit
import com.melanoxy.noteelus.core.notee.noteeEditBetween
import com.melanoxy.noteelus.core.notee.noteeGalleryWithAdded
import com.melanoxy.noteelus.core.notee.noteeGalleryWithJoined
import com.melanoxy.noteelus.core.notee.noteeGalleryWithTakenOut
import com.melanoxy.noteelus.core.notee.noteeGalleryWithout
import com.melanoxy.noteelus.core.notee.noteeGalleryWithInserted
import com.melanoxy.noteelus.core.notee.noteeGalleryBlockEnd
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeGalleryPlace
import kotlin.concurrent.Volatile
import com.melanoxy.noteelus.core.notee.code.theme.codeThemeOf
import com.melanoxy.noteelus.core.designsystem.theme.lightNoteeColors
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteEditorState
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.EmailAttachment
import com.melanoxy.noteelus.core.platform.EmailComposeResult
import com.melanoxy.noteelus.core.platform.EmailComposer
import com.melanoxy.noteelus.core.platform.NoteSharer
import com.melanoxy.noteelus.core.platform.EmailDraft
import com.melanoxy.noteelus.core.platform.FileOpener
import com.melanoxy.noteelus.core.platform.FileSaver
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.core.platform.mimeTypeForFileName
import com.melanoxy.noteelus.core.platform.sanitizeEmailFileName
import com.melanoxy.noteelus.core.resources.export_not_encrypted
import com.melanoxy.noteelus.core.resources.snackbar_email_failed
import com.melanoxy.noteelus.core.resources.snackbar_email_no_client
import com.melanoxy.noteelus.core.resources.snackbar_media_export_failed
import com.melanoxy.noteelus.core.resources.snackbar_media_export_saved
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.platform.ComicBookOpener
import com.melanoxy.noteelus.core.platform.encodeComicBitmapToJpeg
import com.melanoxy.noteelus.core.platform.PdfDocumentRenderer
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.UnsupportedComicBookOpener
import com.melanoxy.noteelus.core.platform.UnsupportedPdfDocumentRenderer
import com.melanoxy.noteelus.feature.comic.ComicCardProgress
import com.melanoxy.noteelus.feature.comic.ComicReaderPreferences
import com.melanoxy.noteelus.feature.comic.ComicReadingDirection
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.data.notes.repository.comicRepository.decodeComicBookmarks
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.common.NativeText
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.isOnlineVideo
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.isVideoCard
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import com.melanoxy.noteelus.core.notee.NOTEE_CONTAINER_DIRECTIVES
import com.melanoxy.noteelus.core.notee.isNoteeLineEnd
import com.melanoxy.noteelus.core.notee.isNoteeEmptyLineAt
import com.melanoxy.noteelus.core.notee.noteeEmptyLineAdded
import com.melanoxy.noteelus.core.notee.noteeEndBlankLines
import com.melanoxy.noteelus.core.notee.noteeEndBlankStart
import com.melanoxy.noteelus.core.notee.noteeLineEndCount
import com.melanoxy.noteelus.core.notee.noteeEmptyLineRemoved
import com.melanoxy.noteelus.core.notee.noteeLineStartsIn
import com.melanoxy.noteelus.core.notee.noteeShownEmptyLines
import com.melanoxy.noteelus.core.notee.isNoteeLineStart
import com.melanoxy.noteelus.core.notee.isNoteeSpace
import com.melanoxy.noteelus.core.notee.lineEndAt
import com.melanoxy.noteelus.core.notee.NOTEE_INLINE_DIRECTIVES
import com.melanoxy.noteelus.core.notee.NOTEE_LINE_DIRECTIVES
import com.melanoxy.noteelus.core.notee.NOTEE_VERSION
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeApiCard
import com.melanoxy.noteelus.core.notee.NoteeApiFetch
import com.melanoxy.noteelus.core.notee.NoteeApiFetcher
import com.melanoxy.noteelus.core.notee.NoteeApiProblem
import com.melanoxy.noteelus.core.notee.NoteeApiRequest
import com.melanoxy.noteelus.core.notee.NoteeContainerProblem
import com.melanoxy.noteelus.core.notee.NoteeJsonResult
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.notee.NoteeKeyVault
import com.melanoxy.noteelus.core.platform.NoNoteeKeyStore
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.canKeepKeys
import com.melanoxy.noteelus.feature.pane.items.noteeKeys.NoteeKeysUiState
import com.melanoxy.noteelus.core.notee.NoteeNoNetwork
import com.melanoxy.noteelus.core.notee.readNoteeApiRequest
import com.melanoxy.noteelus.core.notee.readNoteeJson
import com.melanoxy.noteelus.feature.pane.items.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.feature.pane.items.noteeApi.NoteeApiUiState
import com.melanoxy.noteelus.core.notee.NoteeData
import com.melanoxy.noteelus.core.notee.NoteeDefinedKind
import com.melanoxy.noteelus.core.notee.NoteeDirectiveProblem
import com.melanoxy.noteelus.core.notee.NoteeEdit
import com.melanoxy.noteelus.core.notee.NoteePiece
import com.melanoxy.noteelus.core.notee.NoteePieceLanding
import com.melanoxy.noteelus.core.notee.noteeLineCountOf
import com.melanoxy.noteelus.core.notee.NoteeCalloutType
import com.melanoxy.noteelus.core.notee.NoteePaneText
import com.melanoxy.noteelus.core.notee.NoteeRawSlices
import com.melanoxy.noteelus.core.notee.noteePaneSelectionCopiedText
import com.melanoxy.noteelus.core.notee.noteePaneSelectionFormatEdit
import com.melanoxy.noteelus.core.notee.noteePaneSelectionHtml
import com.melanoxy.noteelus.core.notee.noteePaneSelectionRawSlices
import com.melanoxy.noteelus.core.notee.noteePaneSelectionReplace
import com.melanoxy.noteelus.core.notee.noteePaneTextRawSlice
import com.melanoxy.noteelus.core.notee.noteePaneTextRawSlices
import com.melanoxy.noteelus.core.notee.noteePaneTextSliceHtml
import com.melanoxy.noteelus.core.notee.noteeShownCaretInBlock
import com.melanoxy.noteelus.core.notee.noteeShownRangeInBlock
import com.melanoxy.noteelus.core.notee.noteeSourceEditOf
import com.melanoxy.noteelus.core.notee.noteePlainTextSource
import com.melanoxy.noteelus.core.notee.noteeParagraphsUnderLineEdit
import com.melanoxy.noteelus.core.notee.noteeSourceOffsetOf
import com.melanoxy.noteelus.core.notee.noteeSourceRangeOf
import com.melanoxy.noteelus.core.notee.isNoteeItemEmpty
import com.melanoxy.noteelus.core.notee.noteeCalloutTypeEdit
import com.melanoxy.noteelus.core.notee.noteeEmbedAltEdit
import com.melanoxy.noteelus.core.notee.noteeEmbedRemovedEdit
import com.melanoxy.noteelus.core.notee.noteeEmbedReplacedEdit
import com.melanoxy.noteelus.core.notee.noteeEmbedSpansOf
import com.melanoxy.noteelus.core.notee.noteePictureKeyEdit
import com.melanoxy.noteelus.core.notee.noteePictureKeyRemoval
import com.melanoxy.noteelus.core.notee.noteePictureReset
import com.melanoxy.noteelus.core.notee.noteeGalleryOrderEdits
import com.melanoxy.noteelus.core.notee.noteeEmptyLineBefore
import com.melanoxy.noteelus.core.notee.noteeEmptyLineBeforeRemoved
import com.melanoxy.noteelus.core.notee.noteeItemAddedAfter
import com.melanoxy.noteelus.core.notee.noteeItemAddedBefore
import com.melanoxy.noteelus.core.notee.noteeItemIndented
import com.melanoxy.noteelus.core.notee.noteeItemJoinedToTheOneAbove
import com.melanoxy.noteelus.core.notee.noteeItemRemoved
import com.melanoxy.noteelus.core.notee.noteeParagraphJoinedToTheOneAbove
import com.melanoxy.noteelus.core.notee.noteeLineEndOf
import com.melanoxy.noteelus.core.notee.noteeLineRemoved
import com.melanoxy.noteelus.core.notee.noteeListOf
import com.melanoxy.noteelus.core.notee.noteeParagraphAfter
import com.melanoxy.noteelus.core.notee.noteeParagraphInPlaceOf
import com.melanoxy.noteelus.core.notee.noteeTitleLevelEdit
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.data.localai.LocalAiBridge
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorDialog
import com.melanoxy.noteelus.feature.editor.items.ImageTextDialog
import com.melanoxy.noteelus.feature.editor.items.ImageTextState
import com.melanoxy.noteelus.feature.editor.items.mediaEditor.MediaEditorSource
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.core.resources.composition_attachment_caption_hint
import com.melanoxy.noteelus.core.resources.composition_attachment_caption_title
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.media_editor_save
import com.melanoxy.noteelus.core.notee.NOTEE_CAPTION_ROW
import com.melanoxy.noteelus.core.notee.NOTEE_HEADER_ROW
import com.melanoxy.noteelus.core.notee.NoteeCellSettings
import com.melanoxy.noteelus.core.notee.NoteeColor
import com.melanoxy.noteelus.core.notee.NoteeTableCell
import com.melanoxy.noteelus.core.notee.NoteeEditorResult
import com.melanoxy.noteelus.core.notee.findNoteeValues
import com.melanoxy.noteelus.core.notee.noteeCaptionRange
import com.melanoxy.noteelus.core.notee.noteeCaptionText
import com.melanoxy.noteelus.core.notee.noteeCaptionWrite
import com.melanoxy.noteelus.core.notee.noteeCellText
import com.melanoxy.noteelus.core.notee.noteeColumnAligned
import com.melanoxy.noteelus.core.notee.noteeColumnDeleted
import com.melanoxy.noteelus.core.notee.noteeColumnInserted
import com.melanoxy.noteelus.core.notee.noteeColumnMoved
import com.melanoxy.noteelus.core.notee.noteeColumnNamesOf
import com.melanoxy.noteelus.core.notee.noteeFormulasReadingColumn
import com.melanoxy.noteelus.core.notee.noteeFormulasReadingTable
import com.melanoxy.noteelus.core.notee.noteeCellsCleared
import com.melanoxy.noteelus.core.notee.noteeCellsColoured
import com.melanoxy.noteelus.core.notee.noteeColumnColoured
import com.melanoxy.noteelus.core.notee.noteeAllColumnsResized
import com.melanoxy.noteelus.core.notee.noteeAllRowsResized
import com.melanoxy.noteelus.core.notee.noteeColumnResized
import com.melanoxy.noteelus.core.notee.noteeRowResized
import com.melanoxy.noteelus.core.notee.noteeRowColoured
import com.melanoxy.noteelus.core.notee.noteeCellsFilledDown
import com.melanoxy.noteelus.core.notee.noteeCellsPasted
import com.melanoxy.noteelus.core.notee.noteeRowAdded
import com.melanoxy.noteelus.core.notee.noteeRowAddedIndex
import com.melanoxy.noteelus.core.notee.noteeRowDeleted
import com.melanoxy.noteelus.core.notee.noteeRowDuplicated
import com.melanoxy.noteelus.core.notee.noteeRowInserted
import com.melanoxy.noteelus.core.notee.noteeRowMoved
import com.melanoxy.noteelus.core.notee.noteeTableCellCheckboxOf
import com.melanoxy.noteelus.core.notee.noteeCellWrite
import com.melanoxy.noteelus.core.notee.readNoteeEmbeds
import com.melanoxy.noteelus.core.notee.tableOf
import com.melanoxy.noteelus.core.notee.trimNoteeSpaces
import com.melanoxy.noteelus.core.notee.NoteeField
import com.melanoxy.noteelus.core.notee.NoteeFieldCard
import com.melanoxy.noteelus.core.notee.NoteeFieldSettings
import com.melanoxy.noteelus.core.notee.noteeFieldSettingsEdits
import com.melanoxy.noteelus.core.notee.noteeFieldSettingsOf
import com.melanoxy.noteelus.core.notee.noteeFormulasReadingField
import com.melanoxy.noteelus.feature.pane.items.noteeVariable.NoteeFieldSettingsUiState
import com.melanoxy.noteelus.core.notee.NoteeFormulaProblem
import com.melanoxy.noteelus.core.notee.NoteeGraphChipKind
import com.melanoxy.noteelus.core.notee.NoteeNoteValues
import com.melanoxy.noteelus.core.notee.NoteeLinkCard
import com.melanoxy.noteelus.core.notee.NoteeLinkProblem
import com.melanoxy.noteelus.core.notee.NoteeLinked
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.noteeLinkedUuidsOf
import com.melanoxy.noteelus.core.notee.noteeLinkedValuesOf
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.feature.pane.items.noteeNoteLink.NoteeNoteLinkState
import com.melanoxy.noteelus.feature.pane.items.noteeNoteLink.NoteeNoteLinkUiState
import com.melanoxy.noteelus.feature.pane.items.noteeNoteLink.NoteeNoteLinkWarning
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import com.melanoxy.noteelus.core.notee.NoteeShownValue
import com.melanoxy.noteelus.core.notee.NoteeValueKind
import com.melanoxy.noteelus.core.notee.isNamedAsASetting
import com.melanoxy.noteelus.core.notee.isNoteeBoxMark
import com.melanoxy.noteelus.core.notee.isNoteeNumber
import com.melanoxy.noteelus.core.notee.isNoteeOfANewerVersion
import com.melanoxy.noteelus.core.notee.noteeBlockAt
import com.melanoxy.noteelus.core.notee.noteeFormatKeepsTheName
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeCellToolbar
import com.melanoxy.noteelus.core.notee.format.TextAndSelection
import com.melanoxy.noteelus.core.notee.format.TextColor
import com.melanoxy.noteelus.core.notee.format.clearFormatting
import com.melanoxy.noteelus.core.notee.format.toggleBold
import com.melanoxy.noteelus.core.notee.format.toggleHighlight
import com.melanoxy.noteelus.core.notee.format.toggleItalic
import com.melanoxy.noteelus.core.notee.format.toggleStrikethrough
import com.melanoxy.noteelus.core.notee.format.toggleTextColor
import com.melanoxy.noteelus.core.notee.format.toggleUnderline
import com.melanoxy.noteelus.feature.pane.PrettyFormatTool
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteePaneFocus
import com.melanoxy.noteelus.data.notes.repository.noteRepository.PaneInsertionTarget
import com.melanoxy.noteelus.core.notee.isUnknownNoteeComponent
import com.melanoxy.noteelus.core.notee.noteeDirectiveAt
import com.melanoxy.noteelus.core.notee.noteeFieldValueOf
import com.melanoxy.noteelus.core.notee.noteeFirstLineStart
import com.melanoxy.noteelus.core.notee.noteeGraphKindOf
import com.melanoxy.noteelus.core.notee.noteeGraphTitleOf
import com.melanoxy.noteelus.core.notee.noteeShownNumber
import com.melanoxy.noteelus.core.notee.noteeValuesOf
import com.melanoxy.noteelus.core.notee.NOTEE_SECTION_OPEN
import com.melanoxy.noteelus.core.notee.noteeVersionOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.noteeSharedBlocksOf
import com.melanoxy.noteelus.core.notee.readNoteeCallout
import com.melanoxy.noteelus.core.notee.readNoteeField
import com.melanoxy.noteelus.core.notee.readNoteeGraph
import com.melanoxy.noteelus.core.notee.NOTEE_GRAPH_COLORS
import com.melanoxy.noteelus.core.notee.noteeGraphColorWrite
import com.melanoxy.noteelus.core.notee.noteeGraphDefaultColorName
import com.melanoxy.noteelus.core.notee.noteeGraphHeightWrite
import com.melanoxy.noteelus.core.notee.noteeGraphKindWrite
import com.melanoxy.noteelus.core.notee.noteeGraphTitleWrite
import com.melanoxy.noteelus.core.notee.readNoteeGraphSettings
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphSeriesColor
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphSettingsUiState
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.noteeGraphDefaultColors
import com.melanoxy.noteelus.core.notee.withoutNoteeSettings
import com.melanoxy.noteelus.core.notee.code.prettify.PrettifyParser
import com.melanoxy.noteelus.core.notee.code.theme.CodeThemeType
import com.melanoxy.noteelus.core.notee.code.utils.parseCodeAsAnnotatedString
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphChipUiState
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphItem
import com.melanoxy.noteelus.feature.pane.items.noteeGraph.NoteeGraphUiState
import com.melanoxy.noteelus.core.notee.MapPlace
import com.melanoxy.noteelus.core.notee.MapPlaceIndex
import com.melanoxy.noteelus.core.notee.NoteeMapPlaces
import com.melanoxy.noteelus.core.notee.NoteeMapWorldData
import com.melanoxy.noteelus.core.notee.WorldAtlas
import com.melanoxy.noteelus.core.notee.noteeMapAddStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapColorWrite
import com.melanoxy.noteelus.core.notee.noteeMapDeleteStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapFlagWrite
import com.melanoxy.noteelus.core.notee.noteeMapViewWrite
import com.melanoxy.noteelus.core.notee.noteeMapHeightWrite
import com.melanoxy.noteelus.core.notee.noteeMapKindOf
import com.melanoxy.noteelus.core.notee.noteeMapKindWrite
import com.melanoxy.noteelus.core.notee.noteeMapReorderStopWrite
import com.melanoxy.noteelus.core.notee.noteeMapStyleWrite
import com.melanoxy.noteelus.core.notee.noteeMapTimelineWrite
import com.melanoxy.noteelus.core.notee.noteeMapTitleOf
import com.melanoxy.noteelus.core.notee.noteeMapTitleWrite
import com.melanoxy.noteelus.core.notee.noteeMapUnitWrite
import com.melanoxy.noteelus.core.notee.noteeMapUpdateStopWrite
import com.melanoxy.noteelus.core.notee.normalizeMapPhotoForDisplay
import com.melanoxy.noteelus.core.filekit.exif.readMapPhotoExif
import com.melanoxy.noteelus.core.notee.readNoteeMap
import com.melanoxy.noteelus.core.notee.readNoteeMapSettings
import com.melanoxy.noteelus.core.notee.searchOnlinePlaces
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapActions
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapPhotoUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapSettingsUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapStepUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.NoteeMapUiState
import com.melanoxy.noteelus.feature.pane.items.noteeMap.StoredMapPhoto
import com.melanoxy.noteelus.feature.pane.items.noteeMap.effectiveMapTimelineMode
import com.melanoxy.noteelus.feature.pane.items.noteeMap.mapAccentColorOf
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeListItemUiState
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeListUiState
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeCellWritten
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableAction
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableCellImage
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableColumnUiState
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableUiState
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTableWarning
import com.melanoxy.noteelus.feature.pane.items.noteeTitle.NoteeTitleSize
import com.melanoxy.noteelus.feature.pane.items.noteeTitle.NoteeTitleUiState
import com.melanoxy.noteelus.feature.pane.items.noteeVariable.NoteeVariableUiState
import com.melanoxy.noteelus.feature.pane.items.noteeVariable.NoteeVariableWarning
import com.melanoxy.noteelus.core.designsystem.trafficLightControls.WindowControlAction
import com.melanoxy.noteelus.core.designsystem.trafficLightControls.WindowControlButtonStateItem
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.CaretRight
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.ExpandTraffic
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.MinimizeTraffic
import com.melanoxy.noteelus.core.designsystem.theme.AmberGoldColor
import com.melanoxy.noteelus.core.designsystem.theme.CoralOrangeColor
import com.melanoxy.noteelus.core.designsystem.theme.ForestGreenColor
import com.melanoxy.noteelus.core.designsystem.theme.TitaniumGrayColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.common.platformIsWeb
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import com.melanoxy.noteelus.core.notee.NoteeEditorResults
import com.melanoxy.noteelus.core.notee.noteeEditorResultsOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.snackbar_select_text_to_format
import com.melanoxy.noteelus.core.resources.composition_banner_newer_version
import com.melanoxy.noteelus.core.resources.composition_error_cannot_show
import com.melanoxy.noteelus.core.resources.composition_error_container_never_closed
import com.melanoxy.noteelus.core.resources.composition_error_container_nothing_to_close
import com.melanoxy.noteelus.core.resources.composition_error_container_too_deep
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_a_name
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_in_a_name
import com.melanoxy.noteelus.core.resources.composition_error_directive_not_in_a_value
import com.melanoxy.noteelus.core.resources.composition_error_directive_text_after
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_attributes
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_label
import com.melanoxy.noteelus.core.resources.composition_error_directive_unclosed_quote
import com.melanoxy.noteelus.core.resources.composition_error_field_quotes_inside_value
import com.melanoxy.noteelus.core.resources.composition_error_field_without_value
import com.melanoxy.noteelus.core.resources.composition_error_unclosed_fence
import com.melanoxy.noteelus.core.resources.composition_graph_chip_decimal_comma
import com.melanoxy.noteelus.core.resources.composition_graph_chip_different_lengths
import com.melanoxy.noteelus.core.resources.composition_graph_chip_formula
import com.melanoxy.noteelus.core.resources.composition_graph_chip_list_expected
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_negative_slice
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_slice
import com.melanoxy.noteelus.core.resources.composition_graph_chip_no_y_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_not_a_number
import com.melanoxy.noteelus.core.resources.composition_graph_chip_other_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_second_x_line
import com.melanoxy.noteelus.core.resources.composition_graph_chip_unclosed_list
import com.melanoxy.noteelus.core.resources.composition_hint_container_directive
import com.melanoxy.noteelus.core.resources.composition_hint_inline_directive
import com.melanoxy.noteelus.core.resources.composition_hint_line_directive
import com.melanoxy.noteelus.core.resources.composition_hint_unknown_component
import com.melanoxy.noteelus.core.resources.composition_warning_setting_first
import com.melanoxy.noteelus.core.resources.composition_warning_table_without_name
import com.melanoxy.noteelus.core.resources.composition_warning_word_ignored
import com.melanoxy.noteelus.core.resources.tab_bar_collapse_editor
import com.melanoxy.noteelus.core.resources.window_control_button_collapse_composition_screen
import com.melanoxy.noteelus.core.resources.window_control_button_maximize_minimize_composition_screen
import com.melanoxy.noteelus.core.resources.composition_value_yes
import com.melanoxy.noteelus.core.resources.composition_value_no
import com.melanoxy.noteelus.core.resources.composition_chip_empty_formula
import com.melanoxy.noteelus.core.resources.composition_chip_unknown_name
import com.melanoxy.noteelus.core.resources.composition_chip_not_a_number
import com.melanoxy.noteelus.core.resources.composition_chip_not_a_number_with_a_unit
import com.melanoxy.noteelus.core.resources.composition_chip_not_yes_or_no
import com.melanoxy.noteelus.core.resources.composition_chip_not_a_list
import com.melanoxy.noteelus.core.resources.composition_chip_decimal_comma
import com.melanoxy.noteelus.core.resources.composition_chip_never_closed
import com.melanoxy.noteelus.core.resources.composition_chip_unreadable
import com.melanoxy.noteelus.core.resources.composition_chip_is_a_note
import com.melanoxy.noteelus.core.resources.composition_chip_other_note_api
import com.melanoxy.noteelus.core.resources.composition_chip_link_not_followed
import com.melanoxy.noteelus.core.resources.composition_chip_note_absent
import com.melanoxy.noteelus.core.resources.composition_link_card_no_link
import com.melanoxy.noteelus.core.resources.composition_link_card_unreadable_uuid
import com.melanoxy.noteelus.core.resources.composition_link_card_itself
import com.melanoxy.noteelus.core.resources.composition_link_card_too_many
import com.melanoxy.noteelus.core.resources.composition_warning_attributes_ignored
import com.melanoxy.noteelus.core.resources.composition_warning_column_without_name
import com.melanoxy.noteelus.core.resources.composition_warning_defined_twice
import com.melanoxy.noteelus.core.resources.composition_warning_edit_ignored
import com.melanoxy.noteelus.core.resources.composition_warning_not_in_options
import com.melanoxy.noteelus.core.resources.composition_api_card_name_expected
import com.melanoxy.noteelus.core.resources.composition_api_card_get_expected
import com.melanoxy.noteelus.core.resources.composition_api_card_https_only
import com.melanoxy.noteelus.core.resources.composition_api_card_header_expected
import com.melanoxy.noteelus.core.resources.composition_api_card_control_in_header
import com.melanoxy.noteelus.core.resources.composition_api_card_no_value
import com.melanoxy.noteelus.core.resources.composition_api_card_key_for_another_host
import com.melanoxy.noteelus.core.resources.composition_api_card_key_missing
import com.melanoxy.noteelus.core.resources.composition_api_answer_too_deep
import com.melanoxy.noteelus.core.resources.composition_api_answer_too_large
import com.melanoxy.noteelus.core.resources.composition_api_answer_unreadable
import com.melanoxy.noteelus.core.resources.composition_api_no_network
import com.melanoxy.noteelus.core.resources.composition_api_no_answer
import com.melanoxy.noteelus.core.resources.composition_api_enter_key
import com.melanoxy.noteelus.core.resources.composition_api_http_error
import com.melanoxy.noteelus.core.platform.UnavailableWebClipRefresher
import com.melanoxy.noteelus.core.platform.WebClipRefreshResult
import com.melanoxy.noteelus.core.platform.WebClipRefresher
import com.melanoxy.noteelus.core.common.DeviceSettings
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.platform.isNameInAFolder
import com.melanoxy.noteelus.core.platform.isWebUrl
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.whiteboard.WHITEBOARD_DEFAULT_HEIGHT_DP
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardGeometry
import com.melanoxy.noteelus.core.notee.collectWebClipContainers
import com.melanoxy.noteelus.core.notee.hasWebClipSnapshot
import com.melanoxy.noteelus.core.notee.isWebClip
import com.melanoxy.noteelus.core.notee.noteeBoardAlignWrite
import com.melanoxy.noteelus.core.notee.noteeBoardHeightWrite
import com.melanoxy.noteelus.core.notee.noteeBoardKindOf
import com.melanoxy.noteelus.core.notee.noteeBoardRewriteBlock
import com.melanoxy.noteelus.core.notee.noteeBoardTitleWrite
import com.melanoxy.noteelus.core.notee.noteeBoardWidthWrite
import com.melanoxy.noteelus.core.notee.parseNoteeBoardFence
import com.melanoxy.noteelus.core.notee.parseWebClipMeta
import com.melanoxy.noteelus.feature.pane.items.noteeWebClip.NoteeWebClipUiState
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardActions
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardSettingsUiState
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.NoteeWhiteboardUiState
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.StoredBoardImage
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardNoteCardDisplay
import com.melanoxy.noteelus.feature.whiteboard.extractWhiteboardCardExcerpt
import com.melanoxy.noteelus.feature.whiteboard.whiteboardPickableNotesOf
import com.melanoxy.noteelus.core.common.randomUUID
import kotlin.math.roundToInt
import com.melanoxy.noteelus.core.resources.whiteboard_label
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.core.common.getString
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class CompositionViewModel(
    // How a note is read into its parts, for a test to slow it down. The editor's hints read each
    // text the editor holds too: they share one reading of it
    private val parseNote: (String) -> List<NoteeBlock> = ::noteeSharedBlocksOf,
    // How an api is asked: this version has no network, a test gives its own
    private val apiFetcher: NoteeApiFetcher = NoteeNoNetwork,
    // The keys of this device, in the store of its platform
    private val keys: NoteeKeyStore = NoNoteeKeyStore,
) : ViewModel(), KoinComponent {

    // ---- DI ----
    private val noteRepository: NoteRepository by inject()
    private val userPreferencesRepository: UserPreferencesRepository? = getKoin().getOrNull()
    private val appearanceState: AppearanceState by inject()

    // The theme the pane colours with, set at the start of each build: links, inline code, code blocks
    @Volatile
    private var paneColors: NoteeColors = lightNoteeColors()

    private fun styled(text: String) = noteeStyledText(text, colors = paneColors)
    private val noteeManager: NoteeManager by inject()
    private val fileStorageManager: FileStorageManager by inject()
    private val fileOpener: FileOpener by inject()
    private val fileSaver: FileSaver? = getKoin().getOrNull()
    private val savingCopyNames = mutableSetOf<String>()
    private val imageTextReader: ImageTextReader? = getKoin().getOrNull()
    private val emailingAttachmentNames = mutableSetOf<String>()
    private val sharingSystemAttachmentNames = mutableSetOf<String>()
    private val emailComposer: EmailComposer? by lazy { getKoin().getOrNull() }
    private val noteSharer: NoteSharer? by lazy { getKoin().getOrNull() }
    private val soundPlayer: SoundPlayer by inject()
    private val videoPlayer: VideoPlayer by inject()
    private val pdfRenderer: PdfDocumentRenderer = getKoin().getOrNull() ?: UnsupportedPdfDocumentRenderer
    private val comicOpener: ComicBookOpener = getKoin().getOrNull() ?: UnsupportedComicBookOpener
    private val comicStateRepository: ComicStateRepository? = getKoin().getOrNull()
    private val webClipRefresher: WebClipRefresher = getKoin().getOrNull() ?: UnavailableWebClipRefresher
    private val deviceSettings: DeviceSettings? = getKoin().getOrNull()
    private val comicReaderPreferences: ComicReaderPreferences? = deviceSettings?.let { ComicReaderPreferences(it) }
    // Brings the files of a note from Drive; none where Drive is not in the graph
    private val driveSync: com.melanoxy.noteelus.data.drive.DriveSync? = getKoin().getOrNull()
    private val driveTransfers = driveSync?.attachments ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
    private val driveTempTransfers = driveSync?.tempTransfers ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
    private val driveLocalMediaVersion = driveSync?.localMediaVersion ?: kotlinx.coroutines.flow.MutableStateFlow(0L)
    @kotlin.concurrent.Volatile
    private var lastNotifiedDriveMediaVersion = driveLocalMediaVersion.value
    private val driveRemoteAttachments = driveSync?.remoteAttachments ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
    private val isDriveConnectedFlow = (driveSync?.state ?: kotlinx.coroutines.flow.MutableStateFlow(DriveSyncState.Off))
        .map { it !is DriveSyncState.Off }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val lanSpaceService = getKoin().getOrNull<LanSpaceService>()
    private val lanDirectTransferService = getKoin().getOrNull<LanDirectTransferService>()
    private val lanWebShare = getKoin().getOrNull<LanWebShare>()?.takeIf { it.isSupported }
    private val storedFileSources: StoredFileSources? by lazy { getKoin().getOrNull() }
    private val lanPeersForMenus = lanDirectTransferService?.availablePeersFlow ?: MutableStateFlow(emptyList())
    @kotlin.concurrent.Volatile
    private var latestLanPeers: List<LanPeer> = emptyList()
    private val lanTransfers = lanSpaceService?.attachmentTransfersFlow ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap())
    private val lanLocalMediaVersion = lanSpaceService?.localMediaVersionFlow ?: kotlinx.coroutines.flow.MutableStateFlow(0L)
    @kotlin.concurrent.Volatile
    private var lastNotifiedLanMediaVersion = lanLocalMediaVersion.value
    private val whiteboardStorageService = getKoin().getOrNull<WhiteboardStorageService>()
    private val whiteboardRefreshVersion = MutableStateFlow(0)
    private val pendingWhiteboardFocus = MutableStateFlow<Pair<Long, String>?>(null)

    fun focusWhiteboardElement(noteId: Long, elementId: String) {
        pendingWhiteboardFocus.value = noteId to elementId
    }

    private val noteEditorSession = noteRepository.noteEditorSession

    @OptIn(ExperimentalCoroutinesApi::class)
    private val openNoteMediaStorageFlow: StateFlow<NoteMediaStorage> = if (platformIsWeb()) {
        MutableStateFlow(NoteMediaStorage.ONLINE_ONLY)
    } else {
        noteEditorSession.editorStateFlow
            .map { it.noteId }
            .distinctUntilChanged()
            .flatMapLatest { noteId ->
                if (noteId == null) flowOf(NoteMediaStorage.LOCAL)
                else noteRepository.getNoteById(noteId).map { it?.mediaStorageMode ?: NoteMediaStorage.LOCAL }
            }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, NoteMediaStorage.LOCAL)
    }

    @Volatile
    private var pendingTempOpenName: String? = null

    private suspend fun onlinePosterPath(file: NoteeAttachedFile): String? {
        val sealedContainerUuid = file.sealedContainerUuid ?: noteEditorSession.editorStateFlow.value.noteId?.let { noteId ->
            vault?.containerOfNote(noteId)?.uuid
        }
        if (sealedContainerUuid != null) {
            return vault?.shownPosterPathOf(sealedContainerUuid, file.name)
                ?: driveSync?.fetchSealedVideoPoster(sealedContainerUuid, file.name)
        }
        if (runCatching { fileStorageManager.posterFileExists(file.name) }.getOrDefault(false)) {
            return fileStorageManager.posterPathOf(file.name)
        }
        return driveSync?.fetchVideoPoster(file.name)
    }

    // The file chips, the sound players and the video players of the pane
    private val attachments = AttachmentActions(
        scope = viewModelScope,
        storage = { fileStorageManager },
        opener = { fileOpener },
        player = { soundPlayer },
        videos = { videoPlayer },
        say = { text -> noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(text)) },
        vault = { vault },
        onSealedPosterSaved = { containerUuid, storedName, replace ->
            driveSync?.let { sync ->
                viewModelScope.launch { sync.uploadSealedVideoPoster(containerUuid, storedName, replace = replace) }
            }
        },
        openStream = { storedName, sealedContainerUuid ->
            driveSync?.openVideoStream(storedName, sealedContainerUuid)
        },
        onStreamFallback = { file ->
            // On Web (RAM-only Wasm heap), never fall back to full in-memory download for very large
            // media (> 64 MiB), which would overflow Wasm linear memory.
            if (platformIsWeb() && (file.sizeBytes ?: 0L) > 64L * 1024L * 1024L) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_attachment_open_failed))
            } else {
                driveSync?.let { sync ->
                    pendingTempOpenName = file.name
                    sync.fetchTempAttachments(setOf(file.name))
                }
            }
        },
        currentSealedContainerUuid = {
            noteEditorSession.editorStateFlow.value.noteId?.let { vault?.containerOfNote(it)?.uuid }
        },
        onActiveMediaChanged = { name -> noteeManager.setActivePlaybackMedia(name) },
        pdfRenderer = { pdfRenderer },
        comicOpener = { comicOpener },
    )

    // An attachment with what its chip or its player does
    // paragraph is the block of the embeds, null when they are read-only
    private fun withActions(
        item: CompositionItem,
        bufferId: Long,
        paragraph: NoteePaneBlock?,
        calls: PaneCalls,
        openNoteId: Long?,
        isLanNote: Boolean,
    ): CompositionItem = when {
        item !is CompositionItem.Attachment -> item
        item.uiState.kind == NoteeAttachmentKind.Importing -> item.copy(
            uiState = item.uiState.copy(
                onCancelImport = if (paragraph == null) null else calls.of1(item.key, "cancelImport") { file ->
                    noteEditorSession.cancelPendingImport(bufferId, file.name)
                },
            ),
        )
        else -> withActions(item, bufferId, paragraph, galleryPlaceOf(item, bufferId, paragraph, calls), calls, openNoteId, isLanNote)
    }

    private fun galleryPlaceOf(item: CompositionItem.Attachment, bufferId: Long, paragraph: NoteePaneBlock?, calls: PaneCalls): NoteeGalleryPlace? {
        if (paragraph == null || item.uiState.kind != NoteeAttachmentKind.Gallery) return null
        val files = item.uiState.files
        return NoteeGalleryPlace(bufferId, calls.of1(item.key, "spans") { note -> gallerySpansIn(note, paragraph, files) })
    }

    private fun withActions(
        item: CompositionItem.Attachment,
        bufferId: Long,
        paragraph: NoteePaneBlock?,
        gallery: NoteeGalleryPlace?,
        calls: PaneCalls,
        openNoteId: Long?,
        isLanNote: Boolean,
    ): CompositionItem {
        val editorEngine = getKoin().getOrNull<MediaEditorEngine>()
        return item.copy(
            uiState = item.uiState.copy(
                playback = attachments.playback,
                audio = attachments.audio,
                // Only a sound or a video asks its player, so that a picture or a chip never needs one
                playsItself = (item.uiState.kind != NoteeAttachmentKind.Audio &&
                    item.uiState.kind != NoteeAttachmentKind.Video &&
                    item.uiState.kind != NoteeAttachmentKind.OnlineOnly) ||
                    item.uiState.files.all { attachments.playsItself(it.name) },
                onOpen = attachments::open,
                onPlayOrPause = attachments::playOrPause,
                onSeek = attachments::seek,
                onVolumeChange = attachments::setVolume,
                onToggleMute = attachments::toggleMute,
                onToggleLoop = attachments::toggleLoop,
                waveformOf = attachments::waveformOf,
                posterOf = attachments::posterOf,
                posterVersion = attachments.posterVersion,
                externalPosterVersion = attachments.externalPosterVersion,
                isPosterUpToDate = attachments::isDiskPosterUpToDate,
                cachedPosterOf = attachments::cachedPosterOf,
                posterAt = attachments::posterAt,
                thumbnailsOf = attachments::thumbnailsOf,
                onCommitPoster = attachments::commitPoster,
                onStopPlayback = attachments::stop,
                onPauseIfPlaying = attachments::pauseIfPlaying,
                onFullWindow = attachments::openFullWindow,
                pdfInfoOf = attachments::pdfInfoOf,
                pdfPageOf = attachments::pdfPageOf,
                viewsPdfItself = attachments.viewsPdfItself(),
                comicInfoOf = attachments::comicInfoOf,
                comicCoverOf = attachments::comicCoverOf,
                comicProgressOf = { file ->
                    comicStateRepository?.currentStateOf(file.name)?.let { s ->
                        ComicCardProgress(
                            currentPage = s.currentPage,
                            pageCount = s.pageCount,
                            isRead = s.isRead,
                            bookmarks = decodeComicBookmarks(s.bookmarksJson),
                            isComicPdf = s.isComicPdf,
                            titleOverride = s.titleOverride,
                            seriesOverride = s.seriesOverride,
                            issueNumberOverride = s.issueNumberOverride,
                            readingDirectionOverride = when (s.readingDirectionOverride) {
                                "RTL" -> ComicReadingDirection.RTL
                                "LTR" -> ComicReadingDirection.LTR
                                else -> null
                            },
                            doublePageOffsetOverride = s.doublePageOffsetOverride,
                        )
                    }
                },
                viewsComicItself = item.uiState.files.firstOrNull()?.let { attachments.viewsComicItself(it.name) } ?: attachments.viewsComicItself(),
                onTogglePdfInComicLibrary = comicStateRepository?.let { repo ->
                    { file ->
                        viewModelScope.launch {
                            val current = repo.currentStateOf(file.name)?.isComicPdf == true
                            val sealedUuid = file.sealedContainerUuid ?: openNoteId?.let { vault?.containerOfNote(it)?.uuid }
                            repo.setPdfInComicLibrary(file.name, included = !current, sealedContainerUuid = sealedUuid)
                        }
                    }
                },
                openComicSession = { file, onDownloadProgress ->
                    val sealedUuid = file.sealedContainerUuid ?: openNoteId?.let { vault?.containerOfNote(it)?.uuid }
                    com.melanoxy.noteelus.data.drive.openDriveAwareComicSession(
                        localPath = file.path,
                        storedName = file.name,
                        sealedContainerUuid = sealedUuid,
                        isOnlineOnly = item.uiState.kind == NoteeAttachmentKind.OnlineOnly,
                        comicOpener = comicOpener,
                        driveSync = driveSync,
                        storage = fileStorageManager,
                        vault = vault,
                        onDownloadProgress = onDownloadProgress,
                    )
                },
                onComicProgressChanged = comicStateRepository?.let { repo ->
                    { file, page, count, isRead, bookmarks, dirOverride, offsetOverride ->
                        viewModelScope.launch {
                            val sealedUuid = file.sealedContainerUuid ?: openNoteId?.let { vault?.containerOfNote(it)?.uuid }
                            repo.updateProgress(
                                storedName = file.name,
                                currentPage = page,
                                pageCount = count,
                                isRead = isRead,
                                bookmarks = bookmarks,
                                directionOverride = dirOverride?.name,
                                offsetOverride = offsetOverride,
                                sealedContainerUuid = sealedUuid,
                            )
                        }
                    }
                },
                onInsertComicImageIntoNote = paragraph?.let { block ->
                    { file, bmp, normCrop -> insertComicImageIntoNote(bufferId, block, file, bmp, normCrop) }
                },
                onSaveComicPageImage = fileSaver?.let { saver ->
                    { bmp, suggestedName ->
                        viewModelScope.launch {
                            val bytes = withContext(Dispatchers.Default) {
                                encodeComicBitmapToJpeg(bmp, normalizedCrop = null, quality = 92)
                            } ?: return@launch
                            val base = suggestedName.substringBeforeLast('.').ifBlank { "comic_page" }
                            saver.saveFile(bytes, base, "jpg")
                        }
                    }
                },
                comicReaderPreferences = comicReaderPreferences,
                onEditCaption = paragraph?.let { block -> calls.of1(item.key, "caption") { file -> openCaptionDialog(bufferId, block, file) } },
                onRenameCaption = paragraph?.let { block ->
                    calls.of2(item.key, "rename caption") { file, caption -> writeEmbedCaption(bufferId, block, file, caption) }
                },
                // In a gallery the next picture keeps its w and align when the first goes
                onDelete = paragraph?.let { block ->
                    calls.of1(item.key, "delete") { file ->
                        val index = item.uiState.files.indexOf(file)
                        if (gallery == null || index < 0) writeEmbedRemoved(bufferId, block, file)
                        else writeGallery(gallery) { note, spans -> noteeGalleryWithout(note, spans, index) }
                    }
                },
                onPictureKey = paragraph?.let { block -> calls.of3(item.key, "picture key") { file, key, value -> writePictureKey(bufferId, block, file, key, value) } },
                onPictureReset = paragraph?.let { block -> calls.of1(item.key, "picture reset") { file -> writePictureReset(bufferId, block, file) } },
                onPictureOrder = paragraph?.let { block -> calls.of2(item.key, "picture order") { from, to -> writePictureOrder(bufferId, block, item.uiState.files, from, to) } },
                isLanSpace = isLanNote,
                transfers = if (isLanNote) lanTransfers else driveTransfers,
                onFetch = if (item.uiState.kind != NoteeAttachmentKind.Missing) null else if (isLanNote) {
                    lanSpaceService?.let { lan ->
                        calls.of1(item.key, "lan fetch") { file ->
                            openNoteId?.let { id -> lan.requestAttachmentForNote(id, file.name, forceRetry = false) }
                        }
                    }
                } else {
                    driveSync?.let { drive ->
                        calls.of1(item.key, "fetch") { file -> drive.fetchAttachments(setOf(file.name)) }
                    }
                },
                onRetry = if (item.uiState.kind != NoteeAttachmentKind.Missing) null else if (isLanNote) {
                    lanSpaceService?.let { lan ->
                        calls.of1(item.key, "lan retry") { file ->
                            openNoteId?.let { id -> lan.requestAttachmentForNote(id, file.name, forceRetry = true) }
                        }
                    }
                } else {
                    driveSync?.let { drive ->
                        calls.of1(item.key, "retry") { file -> drive.retryAttachments(setOf(file.name)) }
                    }
                },
                tempTransfers = driveTempTransfers,
                onFetchTemp = if (isLanNote) null else driveSync?.takeIf { item.uiState.kind == NoteeAttachmentKind.Missing || item.uiState.kind == NoteeAttachmentKind.OnlineOnly }?.let { drive ->
                    calls.of1(item.key, "fetch temp") { file ->
                        if (item.uiState.kind == NoteeAttachmentKind.OnlineOnly) {
                            pendingTempOpenName = file.name
                        }
                        drive.fetchTempAttachments(setOf(file.name))
                    }
                },
                onDownloadLocal = if (isLanNote) null else driveSync?.takeIf { item.uiState.kind == NoteeAttachmentKind.OnlineOnly }?.let { drive ->
                    calls.of1(item.key, "download local") { file ->
                        viewModelScope.launch {
                            val ok = drive.downloadAttachmentLocally(file.name, noteEditorSession.editorStateFlow.value.noteId)
                            noteeManager.triggerNoteeSnackBar(
                                NativeText.ResourceText(if (ok) Res.string.snackbar_media_downloaded_local else Res.string.snackbar_media_download_failed)
                            )
                        }
                    }
                },
                onSaveCopy = fileSaver?.takeIf {
                    item.uiState.kind == NoteeAttachmentKind.Gallery ||
                        item.uiState.kind == NoteeAttachmentKind.Video ||
                        item.uiState.kind == NoteeAttachmentKind.Audio ||
                        item.uiState.kind == NoteeAttachmentKind.Pdf ||
                        item.uiState.kind == NoteeAttachmentKind.Comic ||
                        item.uiState.kind == NoteeAttachmentKind.File ||
                        item.uiState.kind == NoteeAttachmentKind.OnlineOnly
                }?.let {
                    calls.of1(item.key, "save copy") { file -> saveAttachmentCopy(file, openNoteId) }
                },
                onShareSystem = noteSharer?.takeIf {
                    it.supportsFileShare && (
                        item.uiState.kind == NoteeAttachmentKind.Gallery ||
                            item.uiState.kind == NoteeAttachmentKind.Video ||
                            item.uiState.kind == NoteeAttachmentKind.Audio ||
                            item.uiState.kind == NoteeAttachmentKind.Pdf ||
                            item.uiState.kind == NoteeAttachmentKind.Comic ||
                            item.uiState.kind == NoteeAttachmentKind.File ||
                            item.uiState.kind == NoteeAttachmentKind.OnlineOnly
                        )
                }?.let {
                    calls.of1(item.key, "share system") { file -> shareAttachmentSystem(file, openNoteId) }
                },
                onEmailAttachment = emailComposer?.takeIf {
                    item.uiState.kind == NoteeAttachmentKind.Gallery ||
                        item.uiState.kind == NoteeAttachmentKind.Video ||
                        item.uiState.kind == NoteeAttachmentKind.Audio ||
                        item.uiState.kind == NoteeAttachmentKind.Pdf ||
                        item.uiState.kind == NoteeAttachmentKind.Comic ||
                        item.uiState.kind == NoteeAttachmentKind.File ||
                        item.uiState.kind == NoteeAttachmentKind.OnlineOnly
                }?.let {
                    calls.of1(item.key, "email attachment") { file -> emailAttachment(file, openNoteId) }
                },
                onExtractText = if (item.uiState.kind == NoteeAttachmentKind.Gallery && (imageTextReader != null || LocalAiBridge.statusFlow.value.isOcrReady)) {
                    calls.of1(item.key, "extract text") { file -> openImageTextDialog(bufferId, paragraph, file, item.uiState.files, openNoteId) }
                } else {
                    null
                },
                lanPeers = latestLanPeers,
                onSendToLanPeer = lanDirectTransferService?.takeIf {
                    item.uiState.kind == NoteeAttachmentKind.Gallery ||
                        item.uiState.kind == NoteeAttachmentKind.Video ||
                        item.uiState.kind == NoteeAttachmentKind.Audio ||
                        item.uiState.kind == NoteeAttachmentKind.Pdf ||
                        item.uiState.kind == NoteeAttachmentKind.Comic ||
                        item.uiState.kind == NoteeAttachmentKind.File
                }?.let {
                    calls.of2(item.key, "send lan") { file, peer -> sendAttachmentToLanPeer(file, openNoteId, peer) }
                },
                onShareByLink = lanWebShare?.takeIf {
                    item.uiState.kind == NoteeAttachmentKind.Gallery ||
                        item.uiState.kind == NoteeAttachmentKind.Video ||
                        item.uiState.kind == NoteeAttachmentKind.Audio ||
                        item.uiState.kind == NoteeAttachmentKind.Pdf ||
                        item.uiState.kind == NoteeAttachmentKind.Comic ||
                        item.uiState.kind == NoteeAttachmentKind.File ||
                        item.uiState.kind == NoteeAttachmentKind.OnlineOnly
                }?.let {
                    calls.of1(item.key, "share link") { file -> shareAttachmentByLink(file, openNoteId) }
                },
                onPlayStream = if (isLanNote) null else driveSync?.takeIf { item.uiState.kind == NoteeAttachmentKind.OnlineOnly }?.let {
                    calls.of1(item.key, "play stream") { file ->
                        viewModelScope.launch {
                            val containerUuid = file.sealedContainerUuid ?: noteEditorSession.editorStateFlow.value.noteId?.let {
                                vault?.containerOfNote(it)?.uuid
                            }
                            attachments.playOrPauseStream(file, containerUuid)
                        }
                    }
                },
                onlinePosterPathOf = if (!isLanNote && item.uiState.kind == NoteeAttachmentKind.OnlineOnly && driveSync != null) {
                    ::onlinePosterPath
                } else {
                    null
                },
                canChoosePoster = when {
                    item.uiState.kind == NoteeAttachmentKind.Video -> item.uiState.files.all { attachments.playsItself(it.name) }
                    item.uiState.isOnlineVideo -> !isLanNote && item.uiState.files.all { attachments.canStream(it.name) }
                    else -> false
                },
                onClosePosterSession = attachments::closePosterSession,
                onEditVideo = if (paragraph != null &&
                    item.uiState.kind == NoteeAttachmentKind.Video &&
                    editorEngine != null &&
                    item.uiState.files.all { editorEngine.supportsVideoExportFor(it.name) }
                ) {
                    calls.of1(item.key, "edit video") { file -> openVideoEditorDialog(bufferId, paragraph, file) }
                } else {
                    null
                },
                onEditImage = if (paragraph != null &&
                    item.uiState.kind == NoteeAttachmentKind.Gallery &&
                    editorEngine != null &&
                    !isOpenNoteReadOnlyStateFlow.value
                ) {
                    calls.of1(item.key, "edit image") { file -> openImageEditorDialog(bufferId, paragraph, file, openNoteId) }
                } else {
                    null
                },
                gallery = gallery,
                onAddBeside = gallery?.let { place ->
                    calls.of1(item.key, "add beside") { file ->
                        val index = item.uiState.files.indexOf(file)
                        val write: (List<String>) -> Boolean = { embeds -> writeGallery(place) { note, spans -> noteeGalleryWithAdded(note, spans, index, embeds) } }
                        write
                    }
                },
                onTakeOut = gallery?.let { place ->
                    calls.of2(item.key, "take out") { index, above -> writeGallery(place) { note, spans -> noteeGalleryWithTakenOut(note, spans, index, above) } }
                },
                onJoin = gallery?.let { place ->
                    calls.of2(item.key, "join") { picture, at ->
                        writeGallery(place) { note, spans ->
                            picture.spansIn(note)?.singleOrNull()?.let { noteeGalleryWithJoined(note, it, spans, at) }
                        }
                    }
                },
            )
        )
    }

    // Colours the code blocks, off the main thread: the editor keeps its own parser for itself
    private val codeParser by lazy { PrettifyParser() }

    // Colours a code block typed in in the pane, on the main thread, while a parse of the note may
    // be colouring with the other one
    private val keyCodeParser by lazy { PrettifyParser() }

    private val windowControlButtonListInitial = listOf(

        WindowControlButtonStateItem(color = ForestGreenColor.copy(alpha = 0.48f),
            colorHover = ForestGreenColor,
            iconImageVector = NoteeIconPack.CaretLeft,
            contentDescriptionResourceId = Res.string.tab_bar_collapse_editor,
            onClick = { onWindowControlActionClick(WindowControlAction.OnFoldEditorClick) }),

        WindowControlButtonStateItem(color = CoralOrangeColor.copy(alpha = 0.48f),
            colorHover = CoralOrangeColor,
            iconImageVector = NoteeIconPack.CaretRight,
            contentDescriptionResourceId = Res.string.window_control_button_collapse_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnFoldCompositionScreenClick) }),

        WindowControlButtonStateItem(color = AmberGoldColor.copy(alpha = 0.48f),
            colorHover = AmberGoldColor,
            iconImageVector = NoteeIconPack.ExpandTraffic,
            contentDescriptionResourceId = Res.string.window_control_button_maximize_minimize_composition_screen,
            onClick = { onWindowControlActionClick(WindowControlAction.OnToggleCompositionScreenExpansionClick) }),

        )

    private fun onWindowControlActionClick(windowCtrlActionClick: WindowControlAction) {

        when (windowCtrlActionClick) {
            WindowControlAction.OnFoldEditorClick -> {
                noteeManager.toggleIsFirstScreenToFold()
            }

            WindowControlAction.OnToggleCompositionScreenExpansionClick -> {
                noteeManager.toggleIsCompositionScreenMaximized()
            }

            WindowControlAction.OnFoldCompositionScreenClick -> {
                noteeManager.toggleIsSecondScreenToFold()
            }

        }

    }

    private fun windowControlButtonsFor(
        isMaximized: Boolean,
        isEditorFolded: Boolean,
    ): List<WindowControlButtonStateItem> = when {
        isMaximized -> windowControlButtonListInitial.filter {
            it.contentDescriptionResourceId == Res.string.window_control_button_maximize_minimize_composition_screen
        }.map {
            it.copy( // only one remaining
                iconImageVector = NoteeIconPack.MinimizeTraffic,
                color = TitaniumGrayColor,
                colorHover = Color(0xFFFF5F57)
            )
        }
        isEditorFolded -> windowControlButtonListInitial.filterNot {
            it.contentDescriptionResourceId == Res.string.tab_bar_collapse_editor
        }
        else -> windowControlButtonListInitial
    }

    // Esc on the desktop. It only leaves: a second Esc before the screen follows must not come back
    private fun onLeaveFullScreen() {
        if (noteeManager.isCompositionScreenMaximizedStateFlow.value) {
            noteeManager.toggleIsCompositionScreenMaximized()
        }
    }

    fun clearPaneEdit() = noteEditorSession.clearPaneEdit()

    private val noteHeaderController: PaneNoteHeaderController by lazy {
        getKoin().getOrNull() ?: PaneNoteHeaderController(noteRepository, userPreferencesRepository, noteeManager, viewModelScope)
    }

    private val sharedDriveService = getKoin().getOrNull<com.melanoxy.noteelus.data.drive.SharedDriveService>()

    private val openNoteRemoteCursorsStateFlow: StateFlow<List<LanRemoteCursor>> =
        openNoteRemoteCursors(viewModelScope, noteEditorSession, noteRepository, lanSpaceService)

    private val isOpenNoteReadOnlyStateFlow: StateFlow<Boolean> =
        openNoteReadOnly(viewModelScope, noteEditorSession, sharedDriveService)

    // The :::details sections opened or closed in the pane, each by the note it is in and its rank
    // among the sections of that note. Kept on this device only, never written into the note
    private val sectionsOpenedOrClosed = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val webClipsRefreshing = MutableStateFlow<Set<String>>(emptySet())
    private val webClipErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    private val webClipAutoResyncNotes = MutableStateFlow(loadWebClipAutoResyncNotes())
    private val autoFetchedInitialWebClips = MutableStateFlow<Set<String>>(emptySet())

    // Moves on when a paragraph gives back its key, so that the pane is built again without the pin
    private val paragraphPinChanges = MutableStateFlow(0)

    // The note is built on another thread as soon as the block is written, and insertedToFocus is
    // set just after the write: a build that passed the block before that gave it no caret, and
    // nothing built the note again. Each block to focus has the note built once more, which finds it
    private val insertedToFocusChanges = MutableStateFlow(0)

    // The last answer of each api on this device, by note and name, kept across restarts for saved notes
    private val apiAnswers = MutableStateFlow<Map<String, NoteeApiAnswer>>(emptyMap())
    // The encrypted containers' vault, none in the tests that do not need one
    private val vault: ContainerVault? = getKoin().getOrNull()
    private val apiAnswerCache = ApiAnswerCache(fileStorageManager) { noteId -> vault?.containerOfNote(noteId) == null }

    // What the lock of a container takes from the pane: active media stops and the answers of its notes go
    private val stopListeningToLocks = vault?.onLock { locked ->
        pendingTempOpenName = null
        withContext(Dispatchers.Main) {
            attachments.stop()
            attachments.clearPosters()
        }
        driveSync?.clearTempAttachments(clearAll = true)
        if (driveSync == null) runCatching { fileStorageManager.clearTempFiles() }
        apiAnswers.update { answers -> answers.filterKeys { key -> key.substringBefore(':').toLongOrNull() !in locked.noteIds } }
    }

    // The files of the open note when it is of an encrypted container, read again when a container
    // opens, locks or is encrypted
    @Volatile
    private var sealedFilesFor: Pair<Triple<Long?, Set<String>, String?>, SealedNoteFiles?>? = null

    // Its container is read at each build: the open note can cross the border (lot K4), and its files
    // are then where its new side keeps them
    private suspend fun sealedFilesOf(noteId: Long?): SealedNoteFiles? {
        val vault = vault ?: return null
        val open = vault.state.value.open
        val container = noteId?.let { vault.containerOfNote(it) }
        val key = Triple(noteId, open, container?.uuid)
        sealedFilesFor?.takeIf { it.first == key }?.let { return it.second }
        val files = container?.let {
            SealedNoteFiles(
                vault = vault,
                containerUuid = it.uuid,
                opensMediaIntoFiles = platformIsDesktop() || getPlatform().platformOs == PlatformOs.IOS,
                streamsMedia = getPlatform().platformOs == PlatformOs.ANDROID || platformIsWeb(),
            )
        }
        sealedFilesFor = key to files
        return files
    }

    // The name and the host of each key of this device, never a secret: a note is read with them, and
    // the secret of a key is read only when an api is asked. Read again when the keys change
    private val listedKeys = MutableStateFlow<Map<String, String>?>(null)

    init {
        refreshKeys()
        loadSavedApiAnswers()
        observeWebClipAutoResync()
        // A sound stops and temporary online-only media clears when its note is left
        viewModelScope.launch {
            noteEditorSession.editorStateFlow.map { it.bufferId }.distinctUntilChanged().drop(1).collect {
                pinnedBlock = null
                pinnedParagraph = null
                pendingTempOpenName = null
                attachments.stop()
                attachments.clearPosters()
                driveSync?.clearTempAttachments(clearAll = false)
                if (driveSync == null) runCatching { fileStorageManager.clearTempFiles() }
            }
        }
        viewModelScope.launch {
            noteeManager.stopPlaybackRequestedSharedFlow.collect {
                attachments.stop()
            }
        }
        viewModelScope.launch {
            noteeManager.stopVideoPlaybackRequestedSharedFlow.collect {
                attachments.stopVideoOnly()
            }
        }
        viewModelScope.launch {
            noteeManager.pausePlaybackRequestedSharedFlow.collect {
                attachments.pauseVideoOnly()
            }
        }
        viewModelScope.launch {
            driveLocalMediaVersion.drop(1).collect { version ->
                if (!isPaneBuilt.value && version != lastNotifiedDriveMediaVersion) {
                    lastNotifiedDriveMediaVersion = version
                    attachments.notifyExternalPosterChanged()
                }
            }
        }
        viewModelScope.launch {
            lanLocalMediaVersion.drop(1).collect { version ->
                if (!isPaneBuilt.value && version != lastNotifiedLanMediaVersion) {
                    lastNotifiedLanMediaVersion = version
                    attachments.notifyExternalPosterChanged()
                }
            }
        }
    }

    // Reads the saved answers of a note when it becomes the open one, without asking the network or
    // the key store
    private fun loadSavedApiAnswers() {
        viewModelScope.launch(Dispatchers.Default) {
            noteEditorSession.editorStateFlow
                .map { it.noteId }
                .distinctUntilChanged()
                .collect { noteId ->
                    if (noteId != null) {
                        apiAnswerCache.loadInto(noteId, apiAnswers)
                    }
                }
        }
    }

    // Reads the list of the keys again, as when they may have changed outside the app
    fun refreshKeys() {
        viewModelScope.launch(Dispatchers.Default) { listedKeys.value = listedKeysOf() }
    }

    // A store that fails lists nothing, and the note says its keys are missing
    private fun listedKeysOf(): Map<String, String> =
        try { keys.keys().associate { it.name.lowercase() to it.host } } catch (e: Exception) { emptyMap() }

    // The dialog of the keys, while it is open
    private val keysDialog = MutableStateFlow<NoteeKeysUiState?>(null)

    // The uuids the open note links to, and their rows, those of the Corbeille too: a change in one
    // of those notes, an edit, a sync, a rename or a deletion, shows in the open note. A save of
    // the open note itself changes no row of them, and builds nothing again
    private val watchedUuids = MutableStateFlow<List<String>>(emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val linkedRowsFlow = watchedUuids
        .flatMapLatest { uuids ->
            if (uuids.isEmpty()) flowOf(LinkedRows(uuids, emptyMap()))
            // Those of a locked container are not among the rows: they show « verrouillée »
            else noteRepository.getNotesByUuidsFlow(uuids).combine(noteRepository.getLockedUuidsFlow(uuids)) { notes, locked ->
                LinkedRows(uuids, notes.associate { it.uuid to linkedRowOf(it) }, locked)
            }
        }
        .distinctUntilChanged()

    // The rows last read, for the build that the combine below starts
    @Volatile
    private var paneLinkedRows = LinkedRows(emptyList(), emptyMap())

    // Each linked note once parsed, and its values for each name it is read by, by its uuid, its
    // last change and its text: a key in the open note parses no linked note again. Replaced whole
    // by each build, which may run beside another
    @Volatile
    private var linkedBlocks: Map<LinkedKey, List<NoteeBlock>> = emptyMap()
    @Volatile
    private var linkedValues: Map<Pair<LinkedKey, String>, NoteeNoteValues> = emptyMap()

    // Where each item of the pane starts in the text it was built from. Replaced whole by each build
    private class ItemSourceStarts(
        val bufferId: Long,
        val text: String,
        val starts: Map<String, PaneItemSource>,
        val noteId: Long? = null,
        val byHistory: Boolean = false,
        val remoteRevision: Long = 0L,
        val partRanges: Map<String, IntRange> = emptyMap(),
    )

    private val sourceStartsFlow = MutableStateFlow(ItemSourceStarts(bufferId = -1, text = "", starts = emptyMap()))
    private val sourceStarts get() = sourceStartsFlow.value

    private val _compositionItems = MutableStateFlow<List<CompositionItem>>(emptyList())
    private val _builtText = MutableStateFlow<PaneBuiltText?>(null)

    @Volatile
    private var cachedValueWords: Pair<String, NoteeValueWords>? = null

    private suspend fun currentValueWords(): NoteeValueWords {
        val localeTag = Locale.current.toLanguageTag()
        cachedValueWords?.takeIf { it.first == localeTag }?.let { return it.second }
        return noteeValueWords().also { cachedValueWords = localeTag to it }
    }

    private class BuiltPaneItems(val items: List<CompositionItem>, val starts: ItemSourceStarts)

    private class AttachmentResolutionSnapshot(
        val storagePath: String,
        val tempStoragePath: String,
        // The names looked for, those the note embeds, and which of them are in the storage folder
        // and in the temporary one. Any other name is looked for on its own
        val askedNames: Set<String>,
        val existingNames: Pair<Set<String>, Set<String>>?,
    ) {
        fun isStored(name: String): Boolean? = existingNames?.takeIf { name in askedNames }?.let { name in it.first }
        fun isTemporary(name: String): Boolean? = existingNames?.takeIf { name in askedNames }?.let { name in it.second }
    }

    private class TableMemoEntry(
        val table: NoteeBlock.Table,
        val raw: String,
        val colors: NoteeColors,
        val words: NoteeValueWords,
        val sealedUuid: String?,
        val vaultOpen: Set<String>?,
        val vaultCrossings: Int,
        val driveVersion: Long,
        val lanVersion: Long,
        val isDefinedTwice: Boolean,
        val formulaResults: List<Pair<Int, AnnotatedString>>,
        val queriedInlineValues: List<Pair<String, NoteeShownValue>>,
        val hasStaticHeaderAndCaption: Boolean,
        val headerSources: List<String>,
        val columnNames: List<String?>,
        val captionSource: String?,
        val uiState: NoteeTableUiState,
    )

    // The tables of the last build of the pane that came to its end, in the order of the note. An
    // export reads them and leaves them as they are
    @Volatile
    private var tableMemoEntries: List<TableMemoEntry> = emptyList()

    // The empty paragraph opened next to a picture, shown until it loses the focus
    private val placedParagraph = MutableStateFlow<PlacedParagraph?>(null)

    @Volatile
    private var lastPlacedParagraph: PlacedParagraph? = null

    // The items the pane shows, kept from one build of the open note to the next while they show
    // the same: the pane composes nothing again for them
    private val itemsKept = PaneItemsKept()

    // ---- WHAT THE FORMULAS GIVE, FOR THE EDITOR ----

    // The results the pane's last build found, and whether the pane is built now
    private val paneEditorResults = MutableStateFlow<NoteeEditorResults?>(null)
    private val isPaneBuilt = MutableStateFlow(false)

    // What the open note's formulas give, for the editor to show beside them: those of the pane's own
    // build while it is built, never computed again; else (a phone's editor, the pane folded) the
    // editor's own reading of the note, none for a note without a formula
    @OptIn(ExperimentalCoroutinesApi::class)
    val editorResultsStateFlow: StateFlow<NoteeEditorResults?> = isPaneBuilt
        .flatMapLatest { isBuilt ->
            if (isBuilt) paneEditorResults
            else noteEditorSession.editorStateFlow
                .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
                .combine(apiAnswers) { state, answers -> state to answers }
                .mapLatest { (state, answers) -> withContext(Dispatchers.Default) { editorResultsAlone(state, answers) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private suspend fun editorResultsAlone(state: NoteEditorState, answers: Map<String, NoteeApiAnswer>): NoteeEditorResults {
        val text = state.textFieldValue.text
        if ('$' !in text && '=' !in text) return NoteeEditorResults(state.bufferId, text, emptyList())
        val blocks = parseNote(text)
        val note = state.noteId?.toString() ?: "draft ${state.bufferId}"
        val linked = linkedNotesOf(blocks, state.noteId, isWatched = false)
        val values = noteeValuesOf(blocks, answerOf = { name -> answers[apiKeyOf(note, name)]?.data }, linkedOf = linked::of)
        val shown = NoteeShownValues(values, currentValueWords())
        return NoteeEditorResults(state.bufferId, text, compositionEditorResultsOf(text, blocks, values, { shown.shownOf(it).text }, shown::of))
    }

    // The results of a build of the open note, from the values it computed and the $name and
    // ${formula} its texts showed. None for a note without a formula, kept as they were
    private fun publishEditorResults(bufferId: Long, text: String, blocks: List<NoteeBlock>, values: NoteeNoteValues, shown: NoteeShownValues, valueOf: (String) -> NoteeShownValue) {
        val results = compositionEditorResultsOf(text, blocks, values, { shown.shownOf(it).text }, valueOf)
        val last = paneEditorResults.value
        if (results.isEmpty() && last != null && last.bufferId == bufferId && last.results.isEmpty()) return
        paneEditorResults.value = NoteeEditorResults(bufferId, text, results)
    }

    // Bounded equivalent of noteeEditorResultsOf: checks '$' strictly within [start, end) instead of
    // scanning to text.length on every table cell when '$' only appears elsewhere in the note.
    private fun compositionEditorResultsOf(
        text: String,
        blocks: List<NoteeBlock>,
        values: NoteeNoteValues,
        textOf: (NoteeData) -> String,
        inlineOf: (String) -> NoteeShownValue,
    ): List<NoteeEditorResult> {
        if ('$' !in text && '=' !in text) return emptyList()
        val results = ArrayList<NoteeEditorResult>()

        fun resultText(raw: String): String? {
            if (raw.isEmpty()) return null
            val hasControl = raw.any { it == '\n' || it == '\r' || it == '\t' }
            val oneLine = if (!hasControl) raw else buildString(raw.length) {
                for (ch in raw) append(if (ch == '\n' || ch == '\r' || ch == '\t') ' ' else ch)
            }
            return if (oneLine.length <= 40) oneLine else oneLine.take(39) + "…"
        }

        fun add(start: Int, end: Int, value: NoteeData, isOpenAtEnd: Boolean) {
            if (value is NoteeData.Error) results += NoteeEditorResult(start, end, value.problem.code, isError = true, isOpenAtEnd)
            else resultText(textOf(value))?.let { results += NoteeEditorResult(start, end, it, isError = false, isOpenAtEnd) }
        }

        fun hasDollarIn(start: Int, end: Int): Boolean {
            for (i in start until end) if (text[i] == '$') return true
            return false
        }

        fun valuesIn(start: Int, end: Int) {
            if (start >= end || !hasDollarIn(start, end)) return
            for (site in findNoteeValues(text.substring(start, end))) {
                val shown = inlineOf(site.source)
                val siteStart = start + site.start
                val siteEnd = start + site.end
                if (shown.isChip) results += NoteeEditorResult(siteStart, siteEnd, shown.text.substringBefore(' '), isError = true, isOpenAtEnd = !site.isBraced)
                else resultText(shown.text)?.let { results += NoteeEditorResult(siteStart, siteEnd, it, isError = false, isOpenAtEnd = !site.isBraced) }
            }
        }

        val toSee = ArrayDeque<Iterator<NoteeBlock>>()
        toSee.addLast(blocks.iterator())
        while (toSee.isNotEmpty()) {
            val blocksLeft = toSee.last()
            if (!blocksLeft.hasNext()) {
                toSee.removeLast()
                continue
            }
            when (val block = blocksLeft.next()) {
                is NoteeBlock.Container -> toSee.addLast(block.blocks.iterator())
                is NoteeBlock.Table -> block.rows.forEachIndexed { row, cells ->
                    cells.cells.forEachIndexed { column, cell ->
                        if (cell.isFormula) values.valueOfCell(block, row, column)?.let { add(cell.start, cell.end, it, isOpenAtEnd = true) }
                        else valuesIn(cell.start, cell.end)
                    }
                }
                is NoteeBlock.Directive -> {
                    val field = values.valueOfField(block)
                    if (field != null && hasDollarIn(block.start, block.end) && "\${" in text.substring(block.start, block.end)) {
                        add(block.start, block.end, field, isOpenAtEnd = false)
                    }
                }
                is NoteeBlock.Paragraph, is NoteeBlock.Title, is NoteeBlock.Quote, is NoteeBlock.ItemList -> valuesIn(block.start, block.end)
                else -> {}
            }
        }
        results.sortBy { it.start }
        return results
    }

    // The note the open one was reached from by a ::note chip, with the title it has now. None once
    // another note is opened any other way, or once that note is deleted
    @OptIn(ExperimentalCoroutinesApi::class)
    private val linkOrigin: StateFlow<PaneLinkOrigin?> = noteEditorSession.historyStateFlow
        .map { it.linkOrigin }
        .distinctUntilChanged()
        .flatMapLatest { noteId ->
            val keys = if (platformIsDesktop()) KeyShortcut.NAVIGATE_BACK.keysName() else null
            if (noteId == null) flowOf(null) else noteRepository.getNoteById(noteId).map { note -> note?.let { PaneLinkOrigin(it.title, keys) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private val compositionTriggersFlow = sectionsOpenedOrClosed
        .combine(webClipsRefreshing) { sections, _ -> sections }
        .combine(webClipErrors) { sections, _ -> sections }
        .combine(webClipAutoResyncNotes) { sections, _ -> sections }
        .combine(apiAnswers) { sections, answers -> sections to answers }
        .combine(listedKeys) { pair, _ -> pair }
        // A new theme lays the note out again in its colours
        .combine(appearanceState.colorsStateFlow) { pair, colors -> paneColors = colors; pair }
        // A paragraph that leaves the focus gives back the key it kept
        .combine(paragraphPinChanges) { pair, _ -> pair }
        .combine(linkedRowsFlow) { pair, rows -> paneLinkedRows = rows; pair }
        // A file that came from Drive or LAN leaves the transfers: its note is read again to show it
        .combine(driveTransfers.map { it.keys }.distinctUntilChanged()) { pair, _ -> pair }
        .combine(driveTempTransfers.map { it.keys }.distinctUntilChanged()) { pair, _ -> pair }
        .combine(driveLocalMediaVersion) { pair, _ -> pair }
        .combine(lanTransfers.map { it.keys }.distinctUntilChanged()) { pair, _ -> pair }
        .combine(lanLocalMediaVersion) { pair, _ -> pair }
        .combine(lanPeersForMenus) { pair, peers -> latestLanPeers = peers; pair }
        .combine(openNoteMediaStorageFlow) { pair, _ -> pair }
        .combine(isDriveConnectedFlow) { pair, _ -> pair }
        .combine(driveRemoteAttachments) { pair, _ -> pair }
        // Rows crossed the border of an encrypted container (lot K4), the open note or its folder
        // maybe: its files are where its new side keeps them, the old copies deleted
        .combine(vault?.state?.map { it.crossings }?.distinctUntilChanged() ?: flowOf(0)) { pair, _ -> pair }
        .combine(whiteboardRefreshVersion) { pair, _ -> pair }
        .combine(pendingWhiteboardFocus) { pair, _ -> pair }
        // The block the + just wrote waits for its caret: see insertedToFocusChanges
        .combine(insertedToFocusChanges) { pair, _ -> pair }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val compositionItemsPipeline = noteEditorSession.editorStateFlow
        .distinctUntilChangedBy { it.bufferId to it.textFieldValue.text }
        .combine(compositionTriggersFlow) { editorState, (sections, answers) -> Triple(editorState, sections, answers) }
        // Off the main thread, so that the editor never waits for it. A newer text cancels the
        // parse of an older one: a parse that ends late can never replace a newer one
        .mapLatest { (editorState, sections, answers) ->
            val words = currentValueWords()
            val starts = mutableMapOf<String, PaneItemSource>()
            val partRanges = mutableMapOf<String, IntRange>()
            val calls = PaneCalls(itemsKept::generationOf)
            val builtItems = compositionItemsOf(
                bufferId = editorState.bufferId,
                // A draft has no id yet: its sections are known by its buffer
                note = editorState.noteId?.toString() ?: "draft ${editorState.bufferId}",
                openNoteId = editorState.noteId,
                text = editorState.textFieldValue.text,
                sections = sections,
                answers = answers,
                words = words,
                colors = paneColors,
                starts = starts,
                calls = calls,
                buildTextVersion = editorState.textVersion,
                partRanges = partRanges,
            )
            val nextStarts = ItemSourceStarts(
                editorState.bufferId, editorState.textFieldValue.text, starts, editorState.noteId, editorState.byHistory,
                editorState.remoteRevision, partRanges,
            )
            // The parse of a short note never suspends, so it does not see on its own that a newer text
            // cancelled it: without this the pane would show the older text
            currentCoroutineContext().ensureActive()
            // Nothing suspends from here on: a newer text cannot cancel it half way
            val targetTemp = pendingTempOpenName
            if (targetTemp != null) {
                val ready = findReadyTempAttachment(builtItems, targetTemp)
                if (ready != null) {
                    pendingTempOpenName = null
                    val (kind, readyFile) = ready
                    viewModelScope.launch(Dispatchers.Main) {
                        when (kind) {
                            NoteeAttachmentKind.Video, NoteeAttachmentKind.Audio -> attachments.playOrPause(readyFile)
                            NoteeAttachmentKind.Pdf -> if (!attachments.viewsPdfItself()) attachments.open(readyFile)
                            NoteeAttachmentKind.Comic -> if (!attachments.viewsComicItself(readyFile.name)) attachments.open(readyFile)
                            NoteeAttachmentKind.File -> attachments.open(readyFile)
                            else -> Unit
                        }
                    }
                }
            }
            val driveVersion = driveLocalMediaVersion.value
            val lanVersion = lanLocalMediaVersion.value
            if (driveVersion != lastNotifiedDriveMediaVersion || lanVersion != lastNotifiedLanMediaVersion) {
                lastNotifiedDriveMediaVersion = driveVersion
                lastNotifiedLanMediaVersion = lanVersion
                // Notify after compositionItems emits updated attachment paths so evicted
                // sealed files do not trigger poster decoding against stale local paths.
                viewModelScope.launch(Dispatchers.Main) {
                    attachments.notifyExternalPosterChanged()
                }
            }
            BuiltPaneItems(itemsKept.keep(builtItems, calls), nextStarts)
        }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val compositionUiState = CompositionUiState(
        onPaneGone = { attachments.stop() },
        onAppStopped = { attachments.stopVideoOnly() },
        onPaneFiles = { paths -> attachments.stopUnlessIn(paths) },
        linkOriginStateFlow = linkOrigin,
        onBackToLinkOrigin = { viewModelScope.launch { noteEditorSession.navigateBack() } },
        openNoteUuidStateFlow = noteEditorSession.editorStateFlow
            .map { it.noteId }
            .distinctUntilChanged()
            .flatMapLatest { id ->
                if (id == null) flowOf(null) else noteRepository.getNoteById(id).map { it?.uuid }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null),
        onOpenNoteById = { noteId -> viewModelScope.launch { noteRepository.openNoteAcrossSpaces(noteId) } },
        compositionItemListStateFlow = _compositionItems.asStateFlow(),
        windowControlButtonsStateFlow = combine(
            noteeManager.isCompositionScreenMaximizedStateFlow,
            noteeManager.isFirstScreenToFoldStateFlow,
            ::windowControlButtonsFor,
        ).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            windowControlButtonsFor(
                noteeManager.isCompositionScreenMaximizedStateFlow.value,
                noteeManager.isFirstScreenToFoldStateFlow.value,
            ),
        ),
        isFullScreenStateFlow = noteeManager.isCompositionScreenMaximizedStateFlow,
        isEditorFoldedStateFlow = combine(
            noteeManager.isFirstScreenToFoldStateFlow,
            noteeManager.isOnMinimalistVersionStateFlow,
        ) { isEditorFolded, isMinimal -> isEditorFolded && !isMinimal }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false),
        noteHeader = noteHeaderController,
        onLeaveFullScreen = ::onLeaveFullScreen,
        keysStateFlow = keysDialog,
        onEditInEditor = ::moveEditorCursorToItem,
        onMoveBlock = ::moveItem,
        onMovePiece = ::movePiece,
        paneBuiltText = { sourceStarts.text },
        onInsertBlock = ::insertAfterItem,
        onInsertBlockAtCursor = { kind, fallbackItemKey, openEndParagraph ->
            val focused = focusedInsertionPlace()
            if (focused != null) {
                insertAtPlace(focused, kind, focusInPane = kind.startsWithText)
            } else if (kind == PaneInsertKind.Text) {
                openEndParagraph()
            } else {
                insertAfterItem(fallbackItemKey, kind)
            }
        },
        onFormatPaneTool = ::applyPaneFormatTool,
        onFormatPaneSelection = ::applyPaneSelectionFormatTool,
        onDeleteBlock = ::deleteItem,
        isOneBlock = ::isOneBlock,
        canMoveBlocksStateFlow = combine(
            noteEditorSession.editorStateFlow,
            isOpenNoteReadOnlyStateFlow,
        ) { state, isReadOnly ->
            !isReadOnly && !isNoteeOfANewerVersion(state.textFieldValue.text)
        }.distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true),
        newParagraphAtTheEnd = ::newParagraphAtTheEnd,
        onContainerLock = { listener -> vault?.onLock(beforeTheKeyGoes = true) { listener() } ?: {} },
        placedParagraphStateFlow = placedParagraph.asStateFlow(),
        onGapClicked = ::openParagraphInGap,
        onOpenEmptyDetails = ::openParagraphInSection,
        builtTextStateFlow = _builtText.asStateFlow(),
        searchBarEditorUiState = { noteEditorSession.searchBarEditorUiState },
        onCopyPaneSelection = ::copyPaneSelection,
        onCopyPaneSelectionHtml = ::copyPaneSelectionHtml,
        onCopyPaneSelectionSlices = ::copyPaneSelectionSlices,
        onReplacePaneSelection = ::replacePaneSelection,
        onPasteTextInPane = ::pasteTextInPane,
        onUndoPane = { noteEditorSession.undo(noteEditorSession.editorStateFlow.value.bufferId) },
        onRedoPane = { noteEditorSession.redo(noteEditorSession.editorStateFlow.value.bufferId) },
        onPaneScrolledVisibleRange = noteEditorSession::clearPaneEditIfOutside,
        isReadOnlyStateFlow = isOpenNoteReadOnlyStateFlow,
        onCopyReadOnlyToSpace = ::copyOpenReadOnlyNoteToSpace,
        onSyncReadOnly = ::syncOpenReadOnlyNote,
        remoteCursorsStateFlow = openNoteRemoteCursorsStateFlow,
        onPaneCursorChange = noteEditorSession::updatePaneCursor,
        paneCursorPlacementStateFlow = noteEditorSession.paneCursorPlacementFlow,
    )

    init {
        viewModelScope.launch(Dispatchers.Default) {
            _compositionItems.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collectLatest { subscribed ->
                    if (!subscribed) return@collectLatest
                    isPaneBuilt.value = true
                    try {
                        compositionItemsPipeline.collect { built ->
                            _compositionItems.value = built.items
                            sourceStartsFlow.value = built.starts
                            _builtText.value = PaneBuiltText(
                                bufferId = built.starts.bufferId,
                                text = built.starts.text,
                                noteId = built.starts.noteId,
                                byHistory = built.starts.byHistory,
                                rangeOf = { key -> built.starts.starts[key]?.takeIf { it.group == "" }?.range },
                                itemRangeOf = { key -> built.starts.partRanges[key] ?: built.starts.starts[key]?.range },
                                remoteRevision = built.starts.remoteRevision,
                            )
                        }
                    } finally {
                        isPaneBuilt.value = false
                    }
                }
        }
    }

    private fun copyOpenReadOnlyNoteToSpace() =
        copyOpenReadOnlyNote(viewModelScope, noteEditorSession, sharedDriveService, noteeManager)

    private fun syncOpenReadOnlyNote() = syncSharedLinks(viewModelScope, sharedDriveService)

    private fun prettyFormatFunction(tool: PrettyFormatTool): ((TextAndSelection) -> TextAndSelection)? = when (tool) {
        PrettyFormatTool.Bold -> TextAndSelection::toggleBold
        PrettyFormatTool.Italic -> TextAndSelection::toggleItalic
        PrettyFormatTool.Underline -> TextAndSelection::toggleUnderline
        PrettyFormatTool.Strikethrough -> TextAndSelection::toggleStrikethrough
        PrettyFormatTool.Highlight -> TextAndSelection::toggleHighlight
        PrettyFormatTool.ColorRed -> { it -> it.toggleTextColor(TextColor.Red) }
        PrettyFormatTool.ColorGreen -> { it -> it.toggleTextColor(TextColor.Green) }
        PrettyFormatTool.ColorBlue -> { it -> it.toggleTextColor(TextColor.Blue) }
        PrettyFormatTool.Clear -> TextAndSelection::clearFormatting
        PrettyFormatTool.Link -> null
    }

    private fun applyPaneFormatTool(tool: PrettyFormatTool) {
        val state = noteEditorSession.editorStateFlow.value
        val focus = noteEditorSession.paneFocus?.takeIf { it.bufferId == state.bufferId }
        if (focus == null) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_select_text_to_format))
            return
        }
        if (tool == PrettyFormatTool.Link) {
            focus.link()
            return
        }
        val fn = prettyFormatFunction(tool) ?: return
        val before = state.textFieldValue.text
        focus.format(fn)
        if (noteEditorSession.editorStateFlow.value.textFieldValue.text == before && tool != PrettyFormatTool.Clear) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_select_text_to_format))
        }
    }

    private fun applyPaneSelectionFormatTool(
        noteText: String,
        minSource: Int,
        maxSource: Int,
        tool: PrettyFormatTool,
    ): Pair<String, Pair<Int, Int>>? {
        if (isOpenNoteReadOnlyStateFlow.value) return null
        val state = noteEditorSession.editorStateFlow.value
        if (state.textFieldValue.text != noteText || minSource >= maxSource) return null
        val fn = prettyFormatFunction(tool) ?: return null
        val shown = endParagraph?.takeIf { it.bufferId == state.bufferId }?.shown
        val result = noteePaneSelectionFormatEdit(
            note = noteText,
            minSource = minSource,
            maxSource = maxSource,
            format = fn,
            valueOf = shown?.let { it::of },
        ) ?: return null
        val (newNote, newRange) = result
        noteEditorSession.edit(state.bufferId, EditKind.Step) { cur ->
            if (cur.text == noteText) {
                cur.copy(text = newNote, selection = TextRange(newRange.second.coerceIn(0, newNote.length)))
            } else cur
        }
        return newNote to newRange
    }


    // « Modifier dans l'éditeur »: the editor's cursor goes to the start of the item's text, and the
    // editor scrolls to it. Nothing is written. If the note moved on since the pane was built, the
    // offset would point at other text, so the cursor stays where it is
    private fun moveEditorCursorToItem(itemKey: String) {
        noteEditorSession.clearPaneEdit()
        val built = sourceStarts
        val offset = built.starts[itemKey]?.start ?: return
        noteEditorSession.edit(built.bufferId) { current ->
            if (current.text == built.text) current.copy(selection = TextRange(offset)) else current
        }
    }

    // The handle, Monter and Descendre. Up and down are the parts before and after it in its list;
    // nothing moves if the note moved on since the pane was built, or since the drag started: the
    // keys of a newer build may name other parts
    private fun moveItem(itemKey: String, targetKey: String, after: Boolean, seen: String?) {
        val built = sourceStarts
        if (seen != null && seen != built.text) return
        val moved = built.starts[itemKey] ?: return
        val target = built.starts[targetKey] ?: return
        if (moved.group != target.group || moved.start == target.start) return
        noteEditorSession.writePaneMove(built.bufferId, built.text, moved.range, target.range, after)
    }

    // A line or an item handle. The piece is found in the text the pane was built from, which must be
    // the one it was built from when the drag started, and whose part must still have as many lines
    // or items as the pane showed; nothing moves if the note moved on
    private fun movePiece(itemKey: String, piece: PanePiece, target: PanePieceTarget, seen: String?) {
        val built = sourceStarts
        if (seen != null && seen != built.text) return
        val moved = built.starts[itemKey] ?: return
        val place = built.starts[target.key] ?: return
        if (moved.group != place.group) return
        val part = built.text.substring(moved.start, moved.end)
        val rows = if (piece.isItem) parseNoteeBlocks(part).filterIsInstance<NoteeBlock.ItemList>().singleOrNull()?.items?.size else noteeLineCountOf(part)
        if (rows != piece.count) return
        val notePiece = if (piece.isItem) NoteePiece.Item(moved.range, piece.index) else NoteePiece.Line(moved.range, piece.index)
        val landing = when (target) {
            is PanePieceTarget.NextTo -> NoteePieceLanding.NextTo(place.range, target.after)
            is PanePieceTarget.Into -> if (piece.isItem) NoteePieceLanding.IntoList(place.range, target.before, target.level)
            else NoteePieceLanding.IntoParagraph(place.range, target.before)
        }
        noteEditorSession.writePanePieceMove(built.bufferId, built.text, notePiece, landing)
    }

    // The parts of one paragraph share its range
    private fun isOneBlock(itemKey: String, otherKey: String): Boolean {
        val starts = sourceStarts.starts
        return starts[itemKey] != null && starts[itemKey] == starts[otherKey]
    }

    // Where the + under this item writes, in the text the pane was built from. No item is a note with
    // no block yet, where the block is its first
    fun placeAfter(itemKey: String?): PanePlace? {
        val built = sourceStarts
        // Nothing is inserted into a note of a newer Notee, which the pane only reads, whatever asks
        if (isNoteeOfANewerVersion(built.text)) return null
        val open = noteEditorSession.editorStateFlow.value
        if (itemKey == null) {
            return if (built.bufferId == open.bufferId && isANoteWithNoBlock(built.text)) PanePlace(built.bufferId, built.text, IntRange.EMPTY) else null
        }
        built.starts[itemKey]?.let { return resolvedPlaceForSource(built, it) }
        if (built.bufferId == open.bufferId) {
            if (itemKey == lastEndParagraphKey) return placeAtEndOfBuilt(built)
            val placed = placedParagraph.value?.takeIf { it.item.key == itemKey }
                ?: lastPlacedParagraph?.takeIf { it.item.key == itemKey }
            if (placed != null) {
                val anchor = built.starts[placed.anchorKey] ?: return null
                return when {
                    placed.inside -> PanePlace(built.bufferId, built.text, anchor.range, inside = true)
                    !placed.after -> PanePlace(built.bufferId, built.text, anchor.range, before = true)
                    else -> resolvedPlaceForSource(built, anchor)
                }
            }
        }
        return null
    }

    private fun placeAtEndOfBuilt(built: ItemSourceStarts): PanePlace {
        if (isANoteWithNoBlock(built.text)) return PanePlace(built.bufferId, built.text, IntRange.EMPTY)
        val last = parseNoteeBlocks(built.text).lastOrNull { it !is NoteeBlock.Blank }
            ?: return PanePlace(built.bufferId, built.text, IntRange.EMPTY)
        return PanePlace(built.bufferId, built.text, last.start until last.end)
    }

    private fun findBlockExact(blocks: List<NoteeBlock>, start: Int, end: Int): NoteeBlock? =
        blocks.firstOrNull { it !is NoteeBlock.Blank && it.start == start && it.end == end }
            ?: blocks.filterIsInstance<NoteeBlock.Container>().firstNotNullOfOrNull { findBlockExact(it.blocks, start, end) }

    private fun isSingleBlankLineSource(text: String, start: Int, end: Int): Boolean {
        if (start < noteeFirstLineStart(text) || start > text.length || !isNoteeLineStart(text, start)) return false
        val lineEnd = lineEndAt(text, start)
        for (i in start until lineEnd) if (!text[i].isNoteeSpace()) return false
        val expectedEnd = if (lineEnd < text.length) lineEnd + if (text.startsWith("\r\n", lineEnd)) 2 else 1 else lineEnd
        return end == lineEnd || end == expectedEnd
    }

    private fun resolvedPlaceForSource(built: ItemSourceStarts, source: PaneItemSource): PanePlace? {
        val blocks = parseNoteeBlocks(built.text)
        if (findBlockExact(blocks, source.start, source.end) != null) {
            return PanePlace(built.bufferId, built.text, source.range)
        }
        if (isSingleBlankLineSource(built.text, source.start, source.end)) {
            return if (isANoteWithNoBlock(built.text)) {
                PanePlace(built.bufferId, built.text, IntRange.EMPTY)
            } else {
                PanePlace(built.bufferId, built.text, source.range, emptyLineAt = source.start)
            }
        }
        val containerRange = source.group.takeIf { it.isNotEmpty() }?.let { built.starts[it]?.range }
        val container = containerRange?.let { range ->
            findBlockExact(blocks, range.first, range.last + 1) as? NoteeBlock.Container
        }
        val scopeBlocks = container?.blocks ?: blocks
        val nonBlanks = scopeBlocks.filter { it !is NoteeBlock.Blank }
        nonBlanks.lastOrNull { it.start >= source.start && it.end <= source.end }?.let {
            return PanePlace(built.bufferId, built.text, it.start until it.end)
        }
        if (isANoteWithNoBlock(built.text)) return PanePlace(built.bufferId, built.text, IntRange.EMPTY)
        nonBlanks.lastOrNull { it.end <= source.start }?.let {
            return PanePlace(built.bufferId, built.text, it.start until it.end)
        }
        nonBlanks.firstOrNull { it.start >= source.end }?.let {
            return PanePlace(built.bufferId, built.text, it.start until it.end, before = true)
        }
        container?.let {
            return PanePlace(built.bufferId, built.text, it.start until it.end, inside = true)
        }
        return null
    }

    // Where files dropped above this item go, in the text the pane was built from: the start of its
    // part, after the empty lines above it, a section's own block too; under afterKey, the last
    // block of a section; or right under the last block, before the empty lines that end the note
    // and show nothing (4.2), as a block moved there would land
    fun fileDropPlace(beforeKey: String?, afterKey: String? = null): FileDropPlace {
        val built = sourceStarts
        val offset = beforeKey?.let { built.starts[it] }?.start
            ?: afterKey?.let { built.starts[it] }?.end
            ?: parseNoteeBlocks(built.text).lastOrNull { it !is NoteeBlock.Blank }?.end
            ?: built.text.length
        return FileDropPlace(built.bufferId, built.text, offset)
    }

    // Files dropped on a picture or a gallery of the pane: its pictures join it at the rank at, as a
    // picture alone dropped on it does, and the other files go under the block that holds it
    fun fileDropPlaceOn(pictures: NoteeGalleryPlace, at: Int): FileDropPlace {
        val built = sourceStarts
        return FileDropPlace(pictures.bufferId, built.text, built.text.length, intoPictures = { note, embeds ->
            pictures.spansIn(note)?.let { spans ->
                val joined = if (embeds.isEmpty()) note else noteeGalleryWithInserted(note, spans, at.coerceIn(0, spans.size), embeds)
                // Every picture goes before the block's end: it moves by what they add
                joined?.let { it to noteeGalleryBlockEnd(note, spans) + it.length - note.length }
            }
        })
    }

    // Where the active pane cursor writes right now (committing any IME composition first), or null
    // when no text in the pane currently has focus.
    fun focusedInsertionPlace(): PanePlace? {
        val state = noteEditorSession.editorStateFlow.value
        val focus = noteEditorSession.paneFocus?.takeIf { it.bufferId == state.bufferId } ?: return null
        return focus.captureInsertionTarget()?.toPanePlace()
    }

    // The + under an item: what the toolbar writes for this kind, after the item's part. The words
    // to type over are read first, in the app's language. With focusInPane, the new block's text
    // takes the caret in the pane once it is built there, where the editor would select it
    private fun insertAfterItem(itemKey: String?, kind: PaneInsertKind, focusInPane: Boolean = false) {
        val place = placeAfter(itemKey) ?: return
        insertAtPlace(place, kind, focusInPane = focusInPane, clearPlacedKey = itemKey)
    }

    fun insertAtPlace(
        place: PanePlace,
        kind: PaneInsertKind,
        focusInPane: Boolean = false,
        clearPlacedKey: String? = null,
    ) {
        viewModelScope.launch {
            val words = kind.words.map { getString(it) }
            val write = kind.toolbarWrite(words) ?: return@launch
            if (!noteEditorSession.writePaneInsert(place, write)) return@launch
            if (clearPlacedKey == null || placedParagraph.value?.item?.key == clearPlacedKey) {
                placedParagraph.value = null
            }
            if (!focusInPane) return@launch
            val written = noteEditorSession.editorStateFlow.value.takeIf { it.bufferId == place.bufferId }?.textFieldValue ?: return@launch
            var at = written.selection.min
            while (at > 0 && written.text[at - 1] != '\n' && written.text[at - 1] != '\r') at--
            // A title's word is there to be typed over
            insertedToFocus = InsertedToFocus(written.text, at, selectsWord = kind.words.isNotEmpty())
            insertedToFocusChanges.update { it + 1 }
        }
    }

    // The + of a phone: the new block shows in the pane, where its text takes the caret and the
    // keyboard comes up; the editor, out of sight, is left alone. Texte opens a line of its own
    // there, written by its first key, where it can: a line next to a block of a section is written
    // at once, empty
    fun insertInPane(itemKey: String?, kind: PaneInsertKind) {
        if (kind == PaneInsertKind.Text && itemKey != null && openParagraphAt(itemKey, after = true)) return
        insertAfterItem(itemKey, kind, focusInPane = true)
    }

    fun insertInPaneAt(place: PanePlace, kind: PaneInsertKind) {
        insertAtPlace(place, kind, focusInPane = true)
    }

    // The block the + of a phone just wrote: where it starts in the note as written, until the pane
    // builds that note and gives the block's text the caret
    private class InsertedToFocus(val text: String, val at: Int, val selectsWord: Boolean = false)

    @Volatile
    private var insertedToFocus: InsertedToFocus? = null

    private class SelectionCaretToFocus(val text: String, val sourceOffset: Int, val request: NoteeFocusRequest?)

    @Volatile
    private var selectionCaretToFocus: SelectionCaretToFocus? = null

    private fun takeSelectionCaretIn(text: String, block: NoteeBlock, key: String, shown: NoteeShownValues) {
        val target = selectionCaretToFocus ?: return
        if (target.text != text || target.sourceOffset !in block.start..block.end) return
        if (block is NoteeBlock.Container) return
        val raw = text.substring(block.start, block.end)
        val resolved: Pair<String, Int>? = when (block) {
            is NoteeBlock.Paragraph -> noteeShownCaretInBlock(block.start, raw, null, target.sourceOffset, shown::of)?.let { key to it }
            is NoteeBlock.Title -> noteeShownCaretInBlock(block.start, raw, NoteePaneText.Title, target.sourceOffset, shown::of)?.let { key to it }
            is NoteeBlock.Quote -> if (readNoteeCallout(block.text) != null) {
                noteeShownCaretInBlock(block.start, raw, NoteePaneText.CalloutBody, target.sourceOffset, shown::of)?.let { "$key#body" to it }
            } else {
                noteeShownCaretInBlock(block.start, raw, NoteePaneText.Quote, target.sourceOffset, shown::of)?.let { key to it }
            }
            is NoteeBlock.ItemList -> {
                val idx = block.items.indexOfLast { it.start <= target.sourceOffset }.coerceAtLeast(0)
                noteeShownCaretInBlock(block.start, raw, NoteePaneText.ListItem(idx), target.sourceOffset, shown::of)?.let { "$key#$idx" to it }
            }
            is NoteeBlock.Code -> if (!block.language.startsWith("graph") && !block.language.equals("api", ignoreCase = true)) {
                noteeShownCaretInBlock(block.start, raw, NoteePaneText.Code, target.sourceOffset, null)?.let { key to it }
            } else null
            else -> null
        }
        if (resolved != null) {
            selectionCaretToFocus = null
            val nextReq = target.request?.also { it.caret = resolved.second } ?: NoteeFocusRequest(resolved.second)
            pendingFocus = PendingFocus(resolved.first, nextReq)
        }
    }

    private fun copyPaneSelection(noteText: String, minSource: Int, maxSource: Int): String? {
        val state = noteEditorSession.editorStateFlow.value
        val shown = endParagraph?.takeIf { it.bufferId == state.bufferId }?.shown
        return noteePaneSelectionCopiedText(noteText, minSource, maxSource, shown?.let { it::of })
    }

    private fun copyPaneSelectionHtml(noteText: String, minSource: Int, maxSource: Int): String? {
        val state = noteEditorSession.editorStateFlow.value
        val shown = endParagraph?.takeIf { it.bufferId == state.bufferId }?.shown
        return noteePaneSelectionHtml(noteText, minSource, maxSource, shown?.let { it::of })
    }

    private fun copyPaneSelectionSlices(noteText: String, minSource: Int, maxSource: Int): NoteeRawSlices? {
        val state = noteEditorSession.editorStateFlow.value
        val shown = endParagraph?.takeIf { it.bufferId == state.bufferId }?.shown
        return noteePaneSelectionRawSlices(noteText, minSource, maxSource, shown?.let { it::of })
    }

    private fun replacePaneSelection(
        expectedText: String,
        expectedRemoteRevision: Long,
        minSource: Int,
        maxSource: Int,
        replacement: String,
        isRawNotee: Boolean,
        focusRequest: NoteeFocusRequest?,
    ): Boolean {
        if (isOpenNoteReadOnlyStateFlow.value) return false
        val currentState = noteEditorSession.editorStateFlow.value
        val bufferId = currentState.bufferId
        val shown = endParagraph?.takeIf { it.bufferId == bufferId }?.shown
        var didReplace = false
        noteEditorSession.edit(bufferId, EditKind.Step) { value ->
            didReplace = false
            val actualMin: Int
            val actualMax: Int
            if (value.text == expectedText) {
                actualMin = minSource
                actualMax = maxSource
            } else {
                val latestState = noteEditorSession.editorStateFlow.value
                if (latestState.bufferId != bufferId || latestState.remoteRevision <= expectedRemoteRevision) {
                    return@edit value
                }
                val (mappedMin, mappedMax) = mapSelectionRangeAcrossDiff(expectedText, value.text, minSource, maxSource)
                actualMin = mappedMin
                actualMax = mappedMax
                if (actualMin >= actualMax && (value.text.isNotEmpty() || replacement.isEmpty())) {
                    return@edit value
                }
            }
            val (written, caret) = noteePaneSelectionReplace(
                note = value.text,
                minSource = actualMin,
                maxSource = actualMax,
                replacement = replacement,
                isRawNotee = isRawNotee,
                valueOf = shown?.let { it::of },
            ) ?: return@edit value
            didReplace = true
            pinnedParagraph = null
            if (written.isNotEmpty()) {
                selectionCaretToFocus = SelectionCaretToFocus(written, caret, focusRequest)
            }
            TextFieldValue(written, TextRange(caret.coerceIn(0, written.length)))
        }
        return didReplace
    }

    private fun pasteRawIntoEmptyOrNewParagraph(
        bufferId: Long,
        key: String,
        expected: NoteePaneBlock?,
        rawSource: String,
        place: (note: String, source: String) -> Triple<Int, String, Int>?,
    ): Boolean {
        if (isOpenNoteReadOnlyStateFlow.value || rawSource.isEmpty()) return false
        var didPaste = false
        noteEditorSession.edit(bufferId, EditKind.Step) { value ->
            didPaste = false
            val note = value.text
            if (isNoteeOfANewerVersion(note)) return@edit value
            val normalized = rawSource.replace("\r\n", "\n").replace("\r", "\n").replace("\n", noteeLineEndOf(note))
            val (written, caret) = when {
                expected == null -> {
                    val (at, inserted, start) = place(note, normalized) ?: return@edit value
                    note.replaceRange(at, at, inserted) to (start + normalized.length)
                }
                expected.text.isEmpty() -> {
                    val (resolved, _) = noteEditorSession.resolveBlock(bufferId, note, expected, owned = null) ?: return@edit value
                    val (edit, start) = noteeBlockInsertAtEmptyLineEdit(note, resolved.start, normalized) ?: return@edit value
                    note.replaceRange(edit.start, edit.end, edit.text) to (start + normalized.length)
                }
                else -> return@edit value
            }
            didPaste = true
            pinnedParagraph = null
            if (placedParagraph.value?.item?.key == key) placedParagraph.value = null
            if (written.isNotEmpty()) {
                selectionCaretToFocus = SelectionCaretToFocus(written, caret, null)
            }
            TextFieldValue(written, TextRange(caret.coerceIn(0, written.length)))
        }
        return didPaste
    }

    private fun pasteTextInPane(
        text: String,
        isRawNotee: Boolean,
        afterBlockKey: String?,
    ): Boolean {
        if (isOpenNoteReadOnlyStateFlow.value || text.isEmpty()) return false
        val currentState = noteEditorSession.editorStateFlow.value
        val bufferId = currentState.bufferId
        val shown = endParagraph?.takeIf { it.bufferId == bufferId }?.shown
        val built = sourceStarts.takeIf { it.bufferId == bufferId }
        val anchorRange = afterBlockKey?.let { built?.starts?.get(it)?.range }
        var didPaste = false
        noteEditorSession.edit(bufferId, EditKind.Step) { value ->
            didPaste = false
            val note = value.text
            if (isNoteeOfANewerVersion(note)) return@edit value
            val lineEnd = noteeLineEndOf(note)
            val normalized = text.replace("\r\n", "\n").replace("\r", "\n").replace("\n", lineEnd)
            val source = if (isRawNotee) {
                normalized
            } else {
                noteeSourceEditOf("", 0, 0, normalized, shown?.let { it::of })?.text ?: normalized
            }
            val (written, caret) = if (afterBlockKey != null) {
                val baseRange = anchorRange
                if (baseRange == null) {
                    if (note.isEmpty()) {
                        source to source.length
                    } else {
                        val (at, inserted, start) = noteeParagraphAtTheEndOf(note, source)
                        note.replaceRange(at, at, inserted) to (start + source.length)
                    }
                } else {
                    val targetRange = if (built != null && built.text == note) {
                        baseRange
                    } else {
                        val latestState = noteEditorSession.editorStateFlow.value
                        if (built == null || latestState.bufferId != bufferId || latestState.remoteRevision <= built.remoteRevision) {
                            return@edit value
                        }
                        val (mappedStart, mappedEndExclusive) = mapSelectionRangeAcrossDiff(built.text, note, baseRange.first, baseRange.last + 1)
                        if (mappedEndExclusive <= mappedStart) return@edit value
                        mappedStart..(mappedEndExclusive - 1)
                    }
                    val (edit, start) = noteeBlockInsertEdit(note, targetRange, source) ?: return@edit value
                    note.replaceRange(edit.start, edit.end, edit.text) to (start + source.length)
                }
            } else if (note.isEmpty()) {
                source to source.length
            } else {
                val (at, inserted, start) = noteeParagraphAtTheEndOf(note, source)
                note.replaceRange(at, at, inserted) to (start + source.length)
            }
            didPaste = true
            pinnedParagraph = null
            if (written.isNotEmpty()) {
                selectionCaretToFocus = SelectionCaretToFocus(written, caret, null)
            }
            TextFieldValue(written, TextRange(caret.coerceIn(0, written.length)))
        }
        return didPaste
    }

    // Whether the part starting at at, in the note being built, is the block the + just wrote; it is
    // then given the caret once only. A build of the note before the write never matches
    private fun focusInsertedAt(text: String, at: Int): InsertedToFocus? {
        val inserted = insertedToFocus?.takeIf { it.at == at && it.text.length == text.length && it.text == text } ?: return null
        insertedToFocus = null
        return inserted
    }

    // The key of the text of a block the + writes that takes the caret: a title's, a paragraph's, the
    // first item of a list. Null for the others, which have no text to type first
    private fun textKeyOf(block: NoteeBlock, key: String): String? = when (block) {
        is NoteeBlock.Title, is NoteeBlock.Paragraph -> key
        is NoteeBlock.ItemList -> "$key#0"
        else -> null
    }

    // The items of a note as the pane shows them, its sections opened or closed as they are, but in
    // the light colours whatever the theme: an image or a PDF of a note is printed on white
    suspend fun lightItemsOf(open: NoteEditorState): List<CompositionItem> =
        exportItemsOf(open, lightNoteeColors(), expandAllSections = false)

    // The items of a note drawn for a customized export: in the chosen palette, and optionally
    // expanding all collapsed :::details sections
    suspend fun exportItemsOf(
        open: NoteEditorState,
        colors: NoteeColors,
        expandAllSections: Boolean = false,
    ): List<CompositionItem> {
        val words = noteeValueWords()
        return withContext(Dispatchers.Default) {
            compositionItemsOf(
                bufferId = open.bufferId,
                note = open.noteId?.toString() ?: "draft ${open.bufferId}",
                openNoteId = open.noteId,
                text = open.textFieldValue.text,
                sections = sectionsOpenedOrClosed.value,
                answers = apiAnswers.value,
                words = words,
                colors = colors,
                forceOpenSections = expandAllSections,
            )
        }
    }

    // Opens the dialog of the keys, its form filled in with the key a note asks for when there is one.
    // The store is asked off the main thread: a store can take seconds, as a keyring to unlock does
    fun openKeys(name: String = "", host: String = "") {
        viewModelScope.launch(Dispatchers.Default) {
            val listed = try { keys.keys() } catch (e: Exception) { emptyList() }
            listedKeys.value = listed.associate { it.name.lowercase() to it.host }
            keysDialog.value = NoteeKeysUiState(
                canKeepKeys = keys.canKeepKeys,
                keys = listed,
                name = name,
                host = host,
                onSave = { keyName, keyHost, secret ->
                    changeKeys { keys.save(keyName.lowercase(), NoteeKey(keyHost.lowercase(), secret)) }
                },
                onDelete = { keyName -> changeKeys { keys.delete(keyName); true } },
                onDismiss = { keysDialog.value = null },
            )
        }
    }

    // Changes the keys off the main thread; then the list of the dialog shows them as they are, and
    // the note is read again with them. A key that could not be kept says so, its form kept
    private fun changeKeys(change: () -> Boolean) {
        viewModelScope.launch(Dispatchers.Default) {
            val isDone = try { change() } catch (e: Exception) { false }
            val listed = try { keys.keys() } catch (e: Exception) { emptyList() }
            keysDialog.update { dialog ->
                if (isDone) dialog?.copy(keys = listed, name = "", host = "", saveFailed = false)
                else dialog?.copy(keys = listed, saveFailed = true)
            }
            listedKeys.value = listed.associate { it.name.lowercase() to it.host }
        }
    }

    // One item per part of the note, but for a hidden field. A part that fails is shown as an error
    // line, the rest of the note as usual. sections holds the :::details sections opened or closed
    // on this device, by note and rank. The values of the note are computed once, before its items
    private suspend fun compositionItemsOf(
        bufferId: Long, note: String, openNoteId: Long?, text: String, sections: Map<String, Boolean>, answers: Map<String, NoteeApiAnswer>,
        words: NoteeValueWords, colors: NoteeColors, starts: MutableMap<String, PaneItemSource>? = null,
        // The functions of the items, by their keys: an export's are its own
        calls: PaneCalls = PaneCalls(),
        buildTextVersion: Long = 0L,
        forceOpenSections: Boolean = false,
        partRanges: MutableMap<String, IntRange>? = null,
    ): List<CompositionItem> = try {

        val buildRevision = if (starts != null) noteEditorSession.currentRemoteRevision() else 0L
        fun paneBlock(start: Int, end: Int) = noteePaneBlockOf(text, start, end, buildRevision, buildTextVersion)
        val blocks = parseNote(text)
        val sealedIn = sealedFilesOf(openNoteId)
        val storagePath = fileStorageManager.getStoragePath()
        val tempStoragePath = fileStorageManager.getTempStoragePath()
        val embeddedNames = if ("![" in text || "```map" in text) embeddedNamesIn(text) else emptySet()
        val existingNames = if (embeddedNames.isNotEmpty()) {
            try {
                fileStorageManager.existingStorageAndTempFileNames(embeddedNames)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val attachmentSnapshot = AttachmentResolutionSnapshot(storagePath, tempStoragePath, embeddedNames, existingNames)
        val tablesOfThisBuild = ArrayList<TableMemoEntry>()
        val isLanNote = starts != null && openNoteId != null && lanSpaceService?.isNoteInLanSpace(openNoteId) == true
        val noteMediaStorage = if (starts != null) openNoteMediaStorageFlow.value else NoteMediaStorage.LOCAL
        val isDriveConnected = starts != null && isDriveConnectedFlow.value && !isLanNote
        val evictedNames = if (isDriveConnected) fileStorageManager.evictedLocalFiles() else emptySet()
        val knownSizes = if (isDriveConnected) {
            driveRemoteAttachments.value.mapNotNull { (k, v) -> v.sizeBytes?.let { k to it } }.toMap()
        } else emptyMap()
        // The build of the open note watches the notes it links to
        val linked = linkedNotesOf(blocks, openNoteId, isWatched = starts != null)
        val values = noteeValuesOf(blocks, answerOf = { name -> answers[apiKeyOf(note, name)]?.data }, linkedOf = linked::of)
        linked.keep()
        val shown = NoteeShownValues(values, words)
        // Each $name and ${formula} computed once in a build, for the pane and for the editor's results
        val inlineValues = HashMap<String, NoteeShownValue>()
        fun valueOf(source: String): NoteeShownValue = inlineValues.getOrPut(source) { shown.of(source) }
        // A part of the note with its styles, its $name and ${formula} shown as their values
        fun styled(part: String) = noteeStyledText(part, ::valueOf, colors)

        // The key of an item is the n-th part of its kind in this note: typing inside a part, or
        // adding a part of another kind before it, keeps it. The parts inside a container count too
        val partsOfKind = mutableMapOf<String, Int>()
        // The rank among the tables of the one whose cell has the focus, which keeps the key it had:
        // the one of its text, else the one of its rank, as after an undo in it
        val pinned = pinnedTable?.takeIf { it.key.startsWith("$bufferId:table:") }
        val pinnedRank = pinned?.let { pin ->
            tablesOf(blocks).indexOfFirst { text.substring(it.start, it.end) == pin.text }.takeIf { it >= 0 }
                ?: pin.key.substringAfterLast(':').toIntOrNull()
        }
        // A note of a newer version of Notee is read-only in the pane
        val isTooNew = isNoteeOfANewerVersion(text)
        // Any non-paragraph editable block that has focus keeps its key across remote insertions above it
        val pinnedNonPara = pinnedBlock?.takeIf { it.ownerKey.startsWith("$bufferId:") }
        val pinnedNonParaStart = pinnedNonPara?.let { pinnedBlockStart(blocks, text, it, bufferId) }
        // The paragraph that has the focus keeps its key, and the lines it holds, blank lines between
        // two paragraphs typed in it included, stay its own until it loses the focus
        val pinnedText = pinnedParagraph?.takeIf { it.key.startsWith("$bufferId:") }
        val pinnedSpan = pinnedText?.takeIf { !isTooNew && it.text.isNotEmpty() }?.let { findPinnedSpan(blocks, text, it, bufferId) }
        val pinnedAt = if (pinnedSpan != null) null else pinnedText?.let { pinnedParagraphStart(blocks, text, it, bufferId) }
        val pinnedEnd = if (pinnedAt != null && pinnedText != null && text.startsWith(pinnedText.text, pinnedAt)) {
            pinnedAt + pinnedText.text.length
        } else {
            null
        }
        if (starts != null) {
            endParagraph = EndParagraph(bufferId, isTooNew, shown, colors)
        }
        // A paragraph with the focus that was emptied is an empty line: it stays, empty, where it was.
        // So does one whose lines are no longer anywhere and whose place is an empty line again, as
        // after Annuler of what was typed on an empty line: the caret stays on it
        val emptiedAt = if (pinnedSpan != null) null else pinnedText?.takeIf { pin ->
            (pin.text.isEmpty() || pinnedAt == null) && !isTooNew && pin.start <= text.length && isNoteeLineStart(text, pin.start) && isNoteeLineEnd(text, pin.start)
        }?.start
        var isEmptiedShown = false
        var isPinnedShown = false
        // The text above the empty line being built that Backspace on it sends the caret to, if any
        var previousFocus: String? = null
        // The line the pane's keys sent the caret down to under the last block, in the open note
        val endTypedUntil = endTyping?.takeIf { starts != null && it.bufferId == bufferId && !isTooNew }?.until
        // The keys of the empty lines shown there for them
        val endLines = HashSet<String>()
        // An empty line of the note that shows, at at, the rank-th of the note. The emptied paragraph
        // is one, on its own key. An empty line is a part of its own of the list it is shown in, its
        // line and its line end, which the other view follows and no handle moves
        fun emptyLine(at: Int, group: String, rank: Int): CompositionItem.Text {
            val natural = "$bufferId:empty:$rank"
            val key = when {
                at == emptiedAt -> pinnedText!!.key.also { isEmptiedShown = true }
                natural == pinnedText?.key -> "$natural~"
                else -> natural
            }
            var end = at
            while (!isNoteeLineEnd(text, end)) end++
            if (end < text.length) end += if (text.startsWith("\r\n", end)) 2 else 1
            starts?.put(key, PaneItemSource(at, end, group))
            if (!isTooNew && focusInsertedAt(text, at) != null) pendingFocus = PendingFocus(key, NoteeFocusRequest(0))
            if (!isTooNew) {
                val target = selectionCaretToFocus
                if (target != null && target.text == text && target.sourceOffset == at) {
                    selectionCaretToFocus = null
                    val nextReq = target.request?.also { it.caret = 0 } ?: NoteeFocusRequest(0)
                    pendingFocus = PendingFocus(key, nextReq)
                }
            }
            val editing = if (isTooNew) null else paragraphEditing(bufferId, key, NoteePaneBlock(at, "", buildRevision, buildTextVersion), shown, colors, calls)
                .copy(
                    onKey = calls.of5(key, "keys", emptyLineKeys(bufferId, self = key, below = "$bufferId:empty:${rank + 1}", above = previousFocus)),
                    // What is typed before the line Enter or Backspace went to takes the focus goes there
                    focusSentElsewhere = calls.of0(key, "focus sent") { pendingFocus?.takeIf { it.key != key }?.request },
                )
            return CompositionItem.Text(key = key, text = AnnotatedString(""), editing = editing, isEmptyLine = true)
        }
        fun emitEmptyLines(shownLines: List<Int>, group: String, isEndRun: Boolean): List<CompositionItem> =
            shownLines.map { at ->
                val rank = partsOfKind["empty"] ?: 0
                partsOfKind["empty"] = rank + 1
                emptyLine(at, group, rank).also {
                    previousFocus = it.key
                    if (isEndRun) endLines += it.key
                }
            }
        // The empty lines a run of blank lines shows (4.2): the lines the paragraph with the focus
        // holds are its own, and the run goes on under it. The emptied paragraph keeps its line
        fun emptyLinesOf(blank: NoteeBlock.Blank, isFirst: Boolean, isLast: Boolean, isInTheNote: Boolean, group: String): List<CompositionItem> {
            val all = noteeLineStartsIn(text, blank)
            val lines = if (pinnedAt != null && pinnedEnd != null) all.filter { it <= pinnedAt || it > pinnedEnd } else all
            // Under the last block, the lines the pane's keys are typing show down to the caret's
            val typedUntil = endTypedUntil.takeIf { isLast && isInTheNote }
            var shownLines = noteeShownEmptyLines(lines, isFirst = isFirst && lines.size == all.size, isLast = isLast, isInTheNote = isInTheNote, typedUntil = typedUntil)
            if (emptiedAt != null && emptiedAt in lines && emptiedAt !in shownLines) {
                // When the emptied paragraph is the gap's only line, it shows all the same, in its place
                val isTheGap = shownLines.size == lines.size - 1 && emptiedAt == lines.first() && lines.size > 1
                shownLines = if (isTheGap) lines.dropLast(1) else (shownLines + emptiedAt).sorted()
            }
            return emitEmptyLines(shownLines, group, isEndRun = typedUntil != null)
        }
        // A text of a block typed in in the pane, with its styles and the values it shows
        fun editable(source: String) = noteeEditableText(source, ::valueOf, colors)
        fun editing(key: String, kind: NoteePaneText, lines: NoteePaneBlock, onKey: NoteeShownKeys? = null, owner: String = key) =
            if (isTooNew || kind.linesOf(lines.text) == null) null
            else paneTextEditing(bufferId, key, kind, lines, shown, ::editable, calls, owner, onKey)
        fun segmentTextItem(ownerKey: String, lines: NoteePaneBlock): (String, Int, String) -> CompositionItem.Text =
            { itemKey, segIdx, segRaw ->
                if (!isTooNew) {
                    val target = selectionCaretToFocus
                    if (target != null && target.text == text) {
                        val caret = noteeShownCaretIfInBlock(lines.start, lines.text, NoteePaneText.ParagraphSegment(segIdx), target.sourceOffset, shown::of)
                        if (caret != null) {
                            selectionCaretToFocus = null
                            val nextReq = target.request?.also { it.caret = caret } ?: NoteeFocusRequest(caret)
                            pendingFocus = PendingFocus(itemKey, nextReq)
                        }
                    }
                }
                CompositionItem.Text(
                    key = itemKey,
                    text = if (isTooNew) styled(segRaw) else noteeEditableText(segRaw, shown::of, colors),
                    editing = if (isTooNew) null else paragraphSegmentEditing(bufferId, itemKey, ownerKey, segIdx, lines, shown, colors, calls),
                )
            }
        fun recordSplitPartRanges(parts: List<CompositionItem>, lines: NoteePaneBlock) {
            if (partRanges == null) return
            val segments = noteeParagraphTextSegments(lines.text)
            var segIdx = 0
            parts.forEach { part ->
                when (part) {
                    is CompositionItem.Text -> {
                        val seg = segments.getOrNull(segIdx++)
                        if (seg != null && seg.isNotEmpty()) {
                            val rStart = lines.start + seg.first().start
                            val rEnd = (lines.start + seg.last().end - 1).coerceAtLeast(rStart)
                            partRanges[part.key] = rStart..rEnd
                        }
                    }
                    is CompositionItem.Attachment -> {
                        val places = part.uiState.files.mapNotNull { it.place }
                        if (places.isNotEmpty()) {
                            val rStart = lines.start + places.minOf { it.lineStart }
                            val rEnd = (lines.start + places.maxOf { it.lineEnd } - 1).coerceAtLeast(rStart)
                            partRanges[part.key] = rStart..rEnd
                        }
                    }
                    else -> Unit
                }
            }
        }
        suspend fun pinnedSpanItems(span: PinnedSpan, scopeBlocks: List<NoteeBlock>, group: String): List<CompositionItem> {
            isPinnedShown = true
            val key = pinnedText!!.key
            val raw = text.substring(span.start, span.end)
            val source = PaneItemSource(span.start, span.end, group)
            starts?.put(key, source)
            val lines = paneBlock(span.start, span.end)
            val parts = try {
                attachmentItemsOf(
                    key, raw, fileStorageManager, ::styled, sealedIn,
                    noteMediaStorage = noteMediaStorage,
                    isDriveConnected = isDriveConnected,
                    evictedNames = evictedNames,
                    knownSizes = knownSizes,
                    textSegmentItem = segmentTextItem(key, lines),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (parts != null) return parts.map { part ->
                starts?.put(part.key, source)
                withActions(part, bufferId, lines.takeIf { !isTooNew }, calls, openNoteId, isLanNote)
            }.also { items ->
                recordSplitPartRanges(items, lines)
                val last = items.lastOrNull()
                previousFocus = last?.let(::caretKeyOf) ?: previousFocus
            }
            val isExactSingleParagraph = scopeBlocks.any { it is NoteeBlock.Paragraph && it.start == span.start && it.end == span.end }
            val item = CompositionItem.Text(
                key = key,
                text = noteeEditableText(raw, shown::of, colors),
                editing = paragraphEditing(bufferId, key, lines, shown, colors, calls),
                lineCount = if (isExactSingleParagraph) noteeLineCountOf(raw) else 0,
            )
            previousFocus = key
            return listOf(item)
        }
        // The :::details sections read so far
        var sectionRank = 0
        var webClipOrdinal = 0

        // The items of these parts, the empty lines that show among them. A container holds the items
        // of its own parts: the parser puts 8 containers at most one inside the other, so that this
        // calls itself 8 times deep at most
        suspend fun itemsOf(blocks: List<NoteeBlock>, group: String = "", container: NoteeBlock.Container? = null): List<CompositionItem> {

            // The items of one part that is not a run of blank lines
            suspend fun itemsOfBlock(block: NoteeBlock, group: String): List<CompositionItem> {

                val isPinnedParagraph = block is NoteeBlock.Paragraph && block.start == pinnedAt
                val raw = if (isPinnedParagraph) text.substring(block.start, maxOf(block.end, pinnedEnd ?: block.end)) else text.substring(block.start, block.end)
                val kind = kindOf(block)
                val rank = partsOfKind[kind] ?: 0
                val natural = "$bufferId:$kind:$rank"
                partsOfKind[kind] = rank + 1
                // A paragraph typed into the pinned one is shown by it
                if (pinnedAt != null && pinnedEnd != null && block.start > pinnedAt && block.end <= pinnedEnd) return emptyList()
                // Another table or block that comes to the rank of the pinned one takes a key of its own
                val isPinnedNonPara = pinnedNonPara != null && kind == pinnedNonPara.kind && block.start == pinnedNonParaStart
                val key = when {
                    isPinnedParagraph -> pinnedText!!.key
                    isPinnedNonPara -> pinnedNonPara!!.ownerKey
                    pinnedNonPara != null && natural == pinnedNonPara.ownerKey -> "$natural~"
                    kind == "paragraph" && (pinnedSpan != null || pinnedAt != null || emptiedAt != null) && natural == pinnedText?.key -> "$natural~"
                    pinned == null || kind != "table" -> natural
                    rank == pinnedRank -> pinned.key
                    natural == pinned.key -> "$natural~"
                    else -> natural
                }
                val source = PaneItemSource(block.start, block.end, group)
                starts?.put(key, source)
                if (!isTooNew) focusInsertedAt(text, block.start)?.let { inserted -> textKeyOf(block, key)?.let { it to inserted } }?.let { (textKey, inserted) ->
                    // The word a title is written with is selected, as the editor selects it
                    pendingFocus = PendingFocus(textKey, NoteeFocusRequest(Int.MAX_VALUE, selectsAll = inserted.selectsWord))
                }

                // A paragraph with lines of embeds gives the text around them and the attachments
                if (block is NoteeBlock.Paragraph) {
                    val lines = paneBlock(block.start, block.start + raw.length)
                    val parts = try {
                        attachmentItemsOf(
                            key, raw, fileStorageManager, ::styled, sealedIn,
                            noteMediaStorage = noteMediaStorage,
                            isDriveConnected = isDriveConnected,
                            evictedNames = evictedNames,
                            knownSizes = knownSizes,
                            textSegmentItem = segmentTextItem(key, lines),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (parts != null) return parts.map { part ->
                        starts?.put(part.key, source)
                        withActions(part, bufferId, lines.takeIf { !isTooNew }, calls, openNoteId, isLanNote)
                    }.also { items -> recordSplitPartRanges(items, lines) }
                }
                if (!isTooNew) takeSelectionCaretIn(text, block, key, shown)

                return listOfNotNull(compositionItemOrError(key = key, raw = raw) {

                    when (block) {

                        is NoteeBlock.Title -> {
                            val lines = paneBlock(block.start, block.end)
                            val editing = editing(key, NoteePaneText.Title, lines, onKey = titleKeys(bufferId))
                            CompositionItem.Title(
                                key = key, uiState = NoteeTitleUiState(
                                    title = if (editing != null) noteePaneTextOf(NoteePaneText.Title, lines.text, ::editable)!! else styled(block.text),
                                    // #### and more take the smallest size there is
                                    size = NoteeTitleSize.entries.getOrElse(block.level - 1) { NoteeTitleSize.entries.last() },
                                    editing = editing,
                                    level = block.level,
                                    onLevel = if (editing == null) null else calls.of1(key, "level") { level -> writeTitleLevel(bufferId, lines, level) },
                                )
                            )
                        }

                        is NoteeBlock.Divider -> CompositionItem.Divider(
                            key = key,
                            onDelete = if (isTooNew) null else calls.of0(key, "delete") { writeLineRemoved(bufferId, paneBlock(block.start, block.end)) },
                        )

                        // A quote whose first line is [!tip] is a callout
                        is NoteeBlock.Quote -> {
                            val lines = paneBlock(block.start, block.end)
                            readNoteeCallout(block.text)?.let { callout ->
                                val titleEditing = editing("$key#title", NoteePaneText.CalloutTitle, lines, onKey = calloutTitleKeys(bufferId, "$key#body"), owner = key)
                                val textEditing = editing("$key#body", NoteePaneText.CalloutBody, lines, onKey = quoteKeys(bufferId, NoteePaneText.CalloutBody), owner = key)
                                CompositionItem.Callout(
                                    key = key, type = callout.type,
                                    title = if (titleEditing != null) noteePaneTextOf(NoteePaneText.CalloutTitle, lines.text, ::editable)?.takeIf { it.isNotEmpty() }
                                    else callout.title?.let(::styled),
                                    text = if (textEditing != null) noteePaneTextOf(NoteePaneText.CalloutBody, lines.text, ::editable)!! else styled(callout.text),
                                    titleEditing = titleEditing,
                                    textEditing = textEditing,
                                    onType = if (titleEditing == null) null else calls.of1(key, "type") { type -> writeCalloutType(bufferId, lines, type) },
                                )
                            } ?: run {
                                val editing = editing(key, NoteePaneText.Quote, lines, onKey = quoteKeys(bufferId, NoteePaneText.Quote))
                                CompositionItem.Quote(
                                    key = key,
                                    quote = if (editing != null) noteePaneTextOf(NoteePaneText.Quote, lines.text, ::editable)!! else styled(block.text),
                                    editing = editing,
                                )
                            }
                        }

                        is NoteeBlock.Directive -> directiveItemOf(
                            bufferId = bufferId, key = key, directive = block, raw = raw, block = paneBlock(block.start, block.end),
                            isOnTheFirstLine = block.start == noteeFirstLineStart(text), shown = shown, styled = ::styled,
                            note = text, isTooNew = isTooNew, calls = calls,
                        )

                        is NoteeBlock.DirectiveError -> CompositionItem.Error(
                            key = key, raw = raw, reason = problemTextOf(block.problem), reasonArgs = block.args
                        )

                        // A ```api fence is an api, a ```graph fence a graph, a ```map fence a journey map, any other a code block
                        is NoteeBlock.Code -> if (block.language.equals("api", ignoreCase = true)) {
                            apiItemOf(key = key, raw = raw, block = block, note = note, shown = shown, answers = answers, calls = calls)
                        } else noteeGraphKindOf(block.language)?.let { kind ->
                            CompositionItem.Graph(
                                key = key, uiState = graphUiStateOf(
                                    kind, block, shown, settingsWriter = if (isTooNew) null else paneBlock(block.start, block.end).let { lines ->
                                        { kindOfWrite: EditKind, burst: Any?, edits: (String) -> List<NoteeEdit>? -> writeGraphFence(bufferId, lines, kindOfWrite, burst, edits) }
                                    },
                                    calls = calls, key = key,
                                )
                            )
                        } ?: noteeMapKindOf(block.language)?.let { kind ->
                            val editableLines = if (isTooNew || starts == null) null else paneBlock(block.start, block.end)
                            CompositionItem.Map(
                                key = key, uiState = mapUiStateOf(
                                    kind = kind,
                                    block = block,
                                    colors = colors,
                                    sealedIn = sealedIn,
                                    attachmentSnapshot = attachmentSnapshot,
                                    fenceWriter = editableLines?.let { lines ->
                                        { kindOfWrite: EditKind, burst: Any?, edits: (String) -> List<NoteeEdit>? -> writeMapFence(bufferId, lines, kindOfWrite, burst, edits) }
                                    },
                                    bodyWriter = editableLines?.let { lines ->
                                        { edits: (String) -> List<NoteeEdit>? -> writeMapBody(bufferId, lines, edits) }
                                    },
                                    calls = calls,
                                    key = key,
                                )
                            )
                        } ?: noteeBoardKindOf(block.language)?.let { _ ->
                            val editableLines = if (isTooNew || starts == null) null else paneBlock(block.start, block.end)
                            CompositionItem.Whiteboard(
                                key = key,
                                uiState = whiteboardUiStateOf(
                                    bufferId = bufferId,
                                    openNoteId = openNoteId,
                                    block = block,
                                    blockRankInNote = rank,
                                    colors = colors,
                                    sealedIn = sealedIn,
                                    editableLines = editableLines,
                                    calls = calls,
                                    key = key,
                                ),
                            )
                        } ?: run {
                            // A component of a newer version stays as it is: it may mean more than its text
                            val isUnknown = isUnknownNoteeComponent(block.language)
                            val lines = paneBlock(block.start, block.end)
                            val colored = { code: String -> coloredCode(block.language, code, colors) }
                            val editing = if (isTooNew || isUnknown || NoteePaneText.Code.linesOf(lines.text) == null) null
                            else paneTextEditing(
                                bufferId, key, NoteePaneText.Code, lines, shown,
                                styled = { code -> coloredCode(block.language, code, colors, keyCodeParser) }, calls = calls, owner = key, tabText = "    ",
                            )
                            CompositionItem.Code(
                                key = key, language = block.language,
                                code = colored(if (editing != null) NoteePaneText.Code.linesOf(lines.text)!!.textOf(lines.text) else block.code),
                                hint = Res.string.composition_hint_unknown_component.takeIf { isUnknown },
                                editing = editing,
                            )
                        }

                        is NoteeBlock.UnclosedFence -> CompositionItem.Error(
                            key = key, raw = raw, reason = Res.string.composition_error_unclosed_fence
                        )

                        // A :::details section, open or closed as it was left on this device, or open
                        // when its opener says {open}. Any other container is of a newer version
                        is NoteeBlock.Container -> if (block.isWebClip()) {
                            val meta = parseWebClipMeta(block)
                            val ordinal = webClipOrdinal++
                            val refreshKey = webClipRefreshKey(openNoteId, bufferId, ordinal)
                            val refreshing = refreshKey in webClipsRefreshing.value
                            val refreshErr = webClipErrors.value[refreshKey]
                            val isReadOnly = openNoteId != null && isOpenNoteReadOnlyStateFlow.value
                            val canRefreshClip = webClipRefresher.isSupported && isWebUrl(meta.url) && openNoteId != null && !isReadOnly
                            val autoResyncOn = openNoteId != null && openNoteId in webClipAutoResyncNotes.value
                            CompositionItem.WebClip(
                                key = key,
                                uiState = NoteeWebClipUiState(
                                    meta = meta,
                                    isRefreshing = refreshing,
                                    canRefresh = canRefreshClip,
                                    refreshError = refreshErr,
                                    onRefresh = if (canRefreshClip) {
                                        calls.of0(key, "webclip-refresh") {
                                            refreshWebClip(refreshKey, openNoteId, block.start, block.end, meta, ordinal)
                                        }
                                    } else {
                                        null
                                    },
                                    isAutoResyncEnabled = autoResyncOn,
                                    onToggleAutoResync = if (canRefreshClip) {
                                        calls.of0(key, "webclip-auto-resync") {
                                            toggleWebClipAutoResync(openNoteId)
                                        }
                                    } else {
                                        null
                                    },
                                ),
                                items = itemsOf(block.blocks, group = key, container = block),
                            )
                        } else if (block.name.substringBefore('-') in NOTEE_CONTAINER_DIRECTIVES) {
                            val section = "$note:${sectionRank++}"
                            // Its title is on its opener's line: Enter at its start moves the section down, elsewhere it writes nothing
                            val opener = paneBlock(block.start, block.start)
                            val titleEditing = editing(key, NoteePaneText.DetailsLabel, opener, onKey = detailsTitleKeys(bufferId))
                            CompositionItem.Details(
                                key = key,
                                title = if (titleEditing != null) noteePaneTextOf(NoteePaneText.DetailsLabel, opener.text, ::editable)?.takeIf { it.isNotEmpty() }
                                else block.label?.takeIf { it.isNotBlank() }?.let(::styled),
                                titleEditing = titleEditing,
                                isOpen = forceOpenSections || (sections[section] ?: block.attributes.any { it.name.equals(NOTEE_SECTION_OPEN, ignoreCase = true) && it.value == null }),
                                onOpenChange = calls.of1(key, "open") { isOpen -> sectionsOpenedOrClosed.update { it + (section to isOpen) } },
                                items = itemsOf(block.blocks, group = key, container = block)
                            )
                        } else {
                            frameItemOf(key = key, container = block, items = itemsOf(block.blocks, group = key, container = block))
                        }

                        is NoteeBlock.ContainerCard -> CompositionItem.Error(
                            key = key, raw = raw, reason = containerProblemTextOf(block.problem), reasonArgs = listOf(block.mark)
                        )

                        is NoteeBlock.ItemList -> {
                            // Each item writes into the whole list, which its keys may make longer or shorter
                            val list = paneBlock(block.start, block.end)
                            CompositionItem.ItemList(
                                key = key, uiState = NoteeListUiState(
                                    items = block.items.mapIndexed { index, item ->
                                        val lines = paneBlock(item.start, item.end)
                                        val kind = NoteePaneText.ListItem(index)
                                        val editing = editing("$key#$index", kind, list, onKey = itemKeys(bufferId, key, index), owner = key)
                                        NoteeListItemUiState(
                                            level = item.level,
                                            number = item.number,
                                            isChecked = item.isChecked.takeIf { item.box != null },
                                            text = if (editing != null) noteePaneTextOf(kind, list.text, ::editable)!! else styled(item.text),
                                            onCheckedChange = calls.of1(key, "$index/check") { isChecked ->
                                                item.box?.let { box -> writeTaskBox(bufferId, lines, box - item.start, isChecked) }
                                            },
                                            editing = editing,
                                            onIndent = if (editing == null) null else calls.of1(key, "$index/indent") { isDeeper -> writeItemIndent(bufferId, list, index, isDeeper) },
                                            menuKey = "$key item $index",
                                        )
                                    }
                                )
                            )
                        }

                        is NoteeBlock.Paragraph -> if (isTooNew) CompositionItem.Text(key = key, text = styled(raw)) else CompositionItem.Text(
                            key = key,
                            text = noteeEditableText(raw, shown::of, colors),
                            editing = paragraphEditing(bufferId, key, paneBlock(block.start, block.start + raw.length), shown, colors, calls),
                            // A paragraph with the focus that shows more than its part has no line handles
                            lineCount = if (raw.length == block.end - block.start) noteeLineCountOf(raw) else 0,
                        )

                        is NoteeBlock.Table -> {
                            val lines = paneBlock(block.start, block.end)
                            val tableResult = tableUiStateOf(
                                table = block,
                                raw = raw,
                                shown = shown,
                                words = words,
                                colors = colors,
                                valueOf = ::valueOf,
                                styled = ::styled,
                                sealedIn = sealedIn,
                                attachmentSnapshot = attachmentSnapshot,
                            )
                            tablesOfThisBuild += tableResult
                            CompositionItem.Table(
                                key = key, uiState = tableResult.uiState.copy(
                                    onCellChange = if (isTooNew) null else calls.of4(key, "cell") { row, column, expected, typed ->
                                        writeCell(bufferId, key, lines, block, row, column, expected, typed)
                                    },
                                    onCheckboxToggle = if (isTooNew) null else calls.of3(key, "checkbox") { row, column, checked ->
                                        writeTableCheckbox(bufferId, key, lines, block, row, column, checked)
                                    },
                                    onAction = if (isTooNew) null else calls.of1(key, "action") { action -> writeTableAction(bufferId, key, lines, action) },
                                    toolbar = if (isTooNew) null else NoteeCellToolbar(
                                        bufferId = bufferId,
                                        // A header or the Table: line keeps the name formulas read it by
                                        onFormat = calls.of4(key, "format") { row, column, expected, typed ->
                                            if (!noteeFormatKeepsTheName(row, expected, typed)) NoteeCellWritten.Refused
                                            else writeCell(bufferId, key, lines, block, row, column, expected, typed, EditKind.Step)
                                        },
                                        insertAfter = calls.of1(key, "insert after") { function -> insertAfterPart(bufferId, block.start, function) },
                                        onFocus = ::onToolbarFocus,
                                        startOffset = calls.of0(key, "start") { block.start },
                                        cellStartOffset = calls.of2(key, "cell start") { row, column ->
                                            when (row) {
                                                NOTEE_CAPTION_ROW ->
                                                    noteeCaptionRange(raw, block)?.first?.let { block.start + it } ?: block.start
                                                NOTEE_HEADER_ROW -> block.columns.getOrNull(column)?.header?.start ?: block.start
                                                else -> block.rows.getOrNull(row)?.cells?.getOrNull(column)?.start ?: block.start
                                            }
                                        },
                                        captureInsertionTarget = calls.of0(key, "capture insert") {
                                            captureInsertionTargetForPart(bufferId, block.start)
                                        },
                                    ),
                                    menuKey = key,
                                    headerSources = tableResult.headerSources,
                                    captionSource = tableResult.captionSource,
                                    columnNames = tableResult.columnNames,
                                    readers = calls.of2(key, "readers") { row, column -> formulasReadingNameOf(text, block, row, column) },
                                    onUndo = calls.of0(key, "undo") { noteEditorSession.undo(bufferId) },
                                    onRedo = calls.of0(key, "redo") { noteEditorSession.redo(bufferId) },
                                    onFocusChange = calls.of1(key, "focus change") { hasFocus -> onTableFocusChange(key, lines, hasFocus) },
                                )
                            )
                        }

                        // Never here: itemsOf shows a run of blank lines as its empty lines
                        is NoteeBlock.Blank -> CompositionItem.Text(key = key, text = AnnotatedString(""), isEmptyLine = true)

                    }

                })

            }

            previousFocus = null
            val spanHere = pinnedSpan?.takeIf { it.container === container }
            return blocks.withIndex().flatMap { (index, block) ->
                if (block is NoteeBlock.Blank) {
                    if (spanHere != null) {
                        val all = noteeLineStartsIn(text, block)
                        val hasInside = all.any { it in spanHere.start..spanHere.end }
                        if (hasInside) {
                            val before = all.filter { it < spanHere.start }
                            val after = all.filter { it > spanHere.end }
                            val out = ArrayList<CompositionItem>()
                            if (before.isNotEmpty()) {
                                val shownBefore = noteeShownEmptyLines(before, isFirst = index == 0, isLast = false, isInTheNote = group.isEmpty(), typedUntil = null)
                                out += emitEmptyLines(shownBefore, group, isEndRun = false)
                            }
                            if (!isPinnedShown) {
                                out += pinnedSpanItems(spanHere, blocks, group)
                            }
                            if (after.isNotEmpty()) {
                                val typedUntil = endTypedUntil.takeIf { index == blocks.lastIndex && group.isEmpty() }
                                val shownAfter = noteeShownEmptyLines(after, isFirst = false, isLast = index == blocks.lastIndex, isInTheNote = group.isEmpty(), typedUntil = typedUntil)
                                out += emitEmptyLines(shownAfter, group, isEndRun = typedUntil != null)
                            }
                            out
                        } else {
                            emptyLinesOf(block, isFirst = index == 0, isLast = index == blocks.lastIndex, isInTheNote = group.isEmpty(), group)
                        }
                    } else {
                        emptyLinesOf(block, isFirst = index == 0, isLast = index == blocks.lastIndex, isInTheNote = group.isEmpty(), group)
                    }
                } else if (spanHere != null && block is NoteeBlock.Paragraph && block.start >= spanHere.start && block.end <= spanHere.end) {
                    partsOfKind["paragraph"] = (partsOfKind["paragraph"] ?: 0) + 1
                    if (!isPinnedShown) {
                        pinnedSpanItems(spanHere, blocks, group)
                    } else {
                        emptyList()
                    }
                } else {
                    // A table or a picture holds no caret: Backspace under it goes on to the text above
                    // it. Under an open section that is its last text; under a closed one, the text
                    // above the section, since its own are not shown
                    val above = previousFocus
                    itemsOfBlock(block, group).also { items ->
                        val last = items.lastOrNull()
                        previousFocus = last?.let(::caretKeyOf) ?: if (last is CompositionItem.Details && !last.isOpen) above else previousFocus ?: above
                    }
                }
            }
        }

        // An emptied paragraph that no run of blank lines holds, as in a note left empty, comes last
        itemsOf(blocks).let { items ->
            if (emptiedAt == null || isEmptiedShown) items else items + emptyLine(emptiedAt, group = "", rank = partsOfKind["empty"] ?: 0)
        }.let { items -> if (starts == null) items else withArrowsPastPictures(items, starts, calls) }
            .also {
                if (starts != null) {
                    publishEditorResults(bufferId, text, blocks, values, shown, ::valueOf)
                    endLineKeys = endLines
                    tableMemoEntries = tablesOfThisBuild
                }
            }

    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Only a note that cannot be parsed at all gets here: it is shown as one error line
        listOf(CompositionItem.Error(key = "$bufferId:note", raw = text, reason = Res.string.composition_error_cannot_show))
    }

    // How the values of the note reach the notes its ::note lines link to: their rows as last read,
    // or read now for a uuid not read yet, so that the first build already shows them
    private suspend fun linkedNotesOf(blocks: List<NoteeBlock>, openNoteId: Long?, isWatched: Boolean): LinkedNotes {
        val uuids = noteeLinkedUuidsOf(blocks).sorted()
        if (isWatched) watchedUuids.value = uuids
        val known = paneLinkedRows
        val rows = when {
            uuids.isEmpty() -> emptyMap()
            known.uuids.containsAll(uuids) -> known.rows
            else -> noteRepository.getNotesByUuidsFlow(uuids).first().associate { it.uuid to linkedRowOf(it) }
        }
        return LinkedNotes(rows, openNoteId, if (known.uuids.containsAll(uuids)) known.locked else emptySet())
    }

    // The linked notes of one build. A linked note is parsed and computed once per change of it, and
    // the note itself is no linked note
    private inner class LinkedNotes(private val rows: Map<String, LinkedRow>, private val openNoteId: Long?, private val locked: Set<String>) {
        private val cachedBlocks = linkedBlocks
        private val cachedValues = linkedValues
        private val blocksNow = HashMap<LinkedKey, List<NoteeBlock>>()
        private val valuesNow = HashMap<Pair<LinkedKey, String>, NoteeNoteValues>()

        fun of(link: NoteeNoteLink): NoteeLinked {
            val row = rows[link.uuid] ?: return if (link.uuid in locked) NoteeLinked.Locked else NoteeLinked.Absent
            if (row.id == openNoteId) return NoteeLinked.Itself
            val key = LinkedKey(row.uuid, row.updatedMillis, row.content)
            val blocks = blocksNow.getOrPut(key) { cachedBlocks[key] ?: parseNote(row.content) }
            val values = valuesNow.getOrPut(key to link.name) { cachedValues[key to link.name] ?: noteeLinkedValuesOf(blocks, readerName = link.name) }
            return NoteeLinked.Found(row.id, row.title, row.isTrashed, values)
        }

        // What this build read is what the next one finds again. With no link, nothing is kept
        fun keep() {
            linkedBlocks = blocksNow.toMap()
            linkedValues = valuesNow.toMap()
        }
    }

    // A tap on the chip of a ::note line opens that note, in the editor and the pane, as a tab does.
    // The pane then shows the way back to the note the chip is in
    private fun openLinkedNote(noteId: Long) {
        viewModelScope.launch { noteRepository.openNoteAcrossSpaces(noteId, byLink = true) }
    }

    // The chip of a note of a locked container: its container's password, then the note
    private fun openLockedNote(uuid: String) {
        val dialogs = getKoin().getOrNull<ContainerDialogs>() ?: return
        viewModelScope.launch {
            val (noteId, container) = dialogs.vault.lockedNoteOf(uuid) ?: return@launch
            dialogs.unlock(container) { noteRepository.openNoteAcrossSpaces(noteId, byLink = true) }
        }
    }

    // A ::note line: the chip of the other note, or the card that says why the line names none
    private fun noteLinkItemOf(key: String, directive: NoteeBlock.Directive, raw: String, shown: NoteeShownValues, calls: PaneCalls): CompositionItem =
        when (val reading = shown.values.linkOf(directive)) {
            is NoteeLinkCard -> CompositionItem.Error(key = key, raw = raw, reason = linkCardTextOf(reading.problem), reasonArgs = reading.args)
            is NoteeNoteLink -> {
                val linked = shown.values.linkedOf(directive)
                val found = linked as? NoteeLinked.Found
                // Away from this device, the chip says what the line says
                val label = reading.label.ifEmpty { reading.name }
                // Locked: its label, « verrouillée », and a tap asks for the password then opens it
                if (linked == NoteeLinked.Locked) return CompositionItem.NoteLink(
                    key = key, uiState = NoteeNoteLinkUiState(
                        title = label,
                        state = NoteeNoteLinkState.Locked,
                        warnings = emptyList(),
                        onOpen = calls.of0(key, "unlock") { openLockedNote(reading.uuid) },
                    )
                )
                CompositionItem.NoteLink(
                    key = key, uiState = NoteeNoteLinkUiState(
                        title = found?.title?.ifEmpty { label } ?: label,
                        state = when {
                            found == null -> NoteeNoteLinkState.Absent
                            found.isTrashed -> NoteeNoteLinkState.Trashed
                            else -> NoteeNoteLinkState.Found
                        },
                        warnings = listOfNotNull(
                            NoteeNoteLinkWarning(Res.string.composition_warning_defined_twice, listOf(reading.name))
                                .takeIf { directive.start in shown.values.definedTwice },
                            NoteeNoteLinkWarning(Res.string.composition_warning_attributes_ignored).takeIf { reading.hasIgnoredSettings },
                        ),
                        // A note of the Corbeille opens from the Corbeille only
                        onOpen = found?.takeIf { !it.isTrashed }?.let { note -> calls.of0(key, "open") { openLinkedNote(note.noteId) } },
                    )
                )
            }
            null -> CompositionItem.Unknown(key = key, raw = raw)
        }

    // A ``` block coloured by the prettify language its fence names, plain when it names none
    // prettify knows
    private fun coloredCode(language: String, code: String, colors: NoteeColors, parser: PrettifyParser = codeParser): AnnotatedString {
        val name = language.lowercase().let { prettifyNameOf[it] ?: it }
        if (!parser.knowsLanguage(name)) return AnnotatedString(code)
        return parseCodeAsAnnotatedString(
            parser = parser, theme = codeThemeOf(colors), lang = name, code = code
        )
    }

    // A graph, its series in colours of their own, the labels under its points, and a chip for each
    // line it cannot draw. A pie draws its first series alone, in a colour for each slice. A graph that draws nothing still shows its title and its chips
    // Its fence's settings give its height and the colours they name. settingsWriter is null where
    // the graph is read-only, and else writes the changes of its settings panel into its fence line
    private fun graphUiStateOf(
        kind: String, block: NoteeBlock.Code, shown: NoteeShownValues,
        settingsWriter: ((EditKind, Any?, (String) -> List<NoteeEdit>?) -> Unit)? = null,
        calls: PaneCalls = PaneCalls(), key: String = "",
    ): NoteeGraphUiState {
        val graph = readNoteeGraph(block.code, kind) { formula -> shown.values.valueOfFormula(formula) }
        val isPie = kind == "pie"
        val series = if (isPie) graph.series.take(1) else graph.series
        val settings = readNoteeGraphSettings(block.title)
        val count = if (isPie) series.firstOrNull()?.size ?: 0 else series.size
        val colors = noteeGraphDefaultColors(count).mapIndexed { rank, default ->
            settings.colors.getOrNull(rank)?.let(::noteeGraphColorOf) ?: default
        }
        val title = noteeGraphTitleOf(block.title)
        return NoteeGraphUiState(
            title = title,
            height = settings.height,
            settings = settingsWriter?.let { write ->
                NoteeGraphSettingsUiState(
                    kind = kind, title = title, height = settings.height,
                    // A series named by its formula, a slice by its x item; the others by their rank
                    series = (0 until count).map { rank ->
                        NoteeGraphSeriesColor(
                            label = (if (isPie) graph.xLabels?.getOrNull(rank) else graph.seriesNames.getOrNull(rank)).orEmpty(),
                            color = settings.colors.getOrNull(rank) ?: noteeGraphDefaultColorName(rank).takeIf { rank < NOTEE_GRAPH_COLORS.size },
                        )
                    },
                    onKind = calls.of1(key, "kind") { newKind -> write(EditKind.Step, null) { fence -> noteeGraphKindWrite(fence, newKind) } },
                    onTitle = calls.of1(key, "title") { typed -> write(EditKind.FieldKeys, null) { fence -> noteeGraphTitleWrite(fence, typed) } },
                    onHeight = calls.of2(key, "height") { height, burst -> write(EditKind.Step, burst) { fence -> noteeGraphHeightWrite(fence, height) } },
                    onColor = calls.of2(key, "colour") { rank, color -> write(EditKind.Step, null) { fence -> noteeGraphColorWrite(fence, rank, color) } },
                )
            },
            graphType = kind,
            // A series is named after its formula, as total for courses.total. A list has no name:
            // the legend shows its colour alone
            graphItems = series.mapIndexedNotNull { index, yValues ->
                if (yValues == null) null else NoteeGraphItem(
                    label = graph.seriesNames.getOrElse(index) { "" }, color = if (isPie) Color.Unspecified else colors[index], xUnitLabel = "", yUnitLabel = "",
                    xValues = graph.xValues.take(yValues.size), yValues = yValues
                )
            },
            xLabels = graph.xLabels,
            sliceColors = if (isPie) colors else emptyList(),
            chips = graph.chips.map { chip ->
                chip.error?.let { NoteeGraphChipUiState(Res.string.composition_graph_chip_formula, listOf(shown.chipOf(it))) }
                    ?: NoteeGraphChipUiState(chipTextOf(chip.kind), chip.args)
            }
        )
    }

    // The settings panel of a graph writes into its fence line alone: the body must be as the pane saw
    // it, but the fence line may have moved on, as between two moves of the height's slider before
    // the pane reads the note again. edits reads its current text
    private fun writeGraphFence(bufferId: Long, block: NoteePaneBlock, kind: EditKind, burst: Any?, edits: (String) -> List<NoteeEdit>?) {
        var fenceEnd = 0
        while (!isNoteeLineEnd(block.text, fenceEnd)) fenceEnd++
        noteEditorSession.writeIntoBlock(bufferId, block, owned = 0 until fenceEnd, kind = kind, burst = burst, edits = edits)
    }

    // A ```map / ```map-3d / ```map-2d journey map widget. Loads the offline Natural Earth atlas &
    // city index lazily on first map block (cached forever in memory) so hand-typed place names,
    // country ISOs, and PDF/PNG exports resolve cleanly on the very first frame.
    private suspend fun mapUiStateOf(
        kind: String,
        block: NoteeBlock.Code,
        colors: NoteeColors,
        sealedIn: SealedNoteFiles?,
        attachmentSnapshot: AttachmentResolutionSnapshot,
        fenceWriter: ((EditKind, Any?, (String) -> List<NoteeEdit>?) -> Unit)? = null,
        bodyWriter: (((String) -> List<NoteeEdit>?) -> Unit)? = null,
        calls: PaneCalls = PaneCalls(),
        key: String = "",
    ): NoteeMapUiState {
        val atlas = runCatching { NoteeMapWorldData.load() }.getOrElse { WorldAtlas.Empty }
        val places = runCatching { NoteeMapPlaces.load() }.getOrElse { MapPlaceIndex.Empty }
        val parsed = readNoteeMap(
            body = block.code,
            resolvePlace = places::resolveName,
            findCountryIso = { lon, lat -> atlas.findCountryIso(lon.toFloat(), lat.toFloat()) },
        )
        val settings = readNoteeMapSettings(block.title)
        val title = noteeMapTitleOf(block.title)
        val accent = mapAccentColorOf(settings.color, colors.isDark)

        var viewerRank = 0
        val steps = parsed.stops.mapIndexed { idx, stop ->
            val photos = stop.photos.map { ref ->
                val resolvedPath = resolveMapPhotoPath(ref.dest, sealedIn, attachmentSnapshot)
                val rank = if (resolvedPath.isNotEmpty()) viewerRank++ else -1
                NoteeMapPhotoUiState(alt = ref.alt, dest = ref.dest, path = resolvedPath, viewerIndex = rank)
            }
            NoteeMapStepUiState(
                stop = stop,
                cumulativeKm = parsed.stats.cumulativeKm.getOrElse(idx) { 0.0 },
                legKm = parsed.stats.legKm.getOrElse(idx) { 0.0 },
                photos = photos,
            )
        }

        return NoteeMapUiState(
            itemKey = key,
            title = title,
            kind = kind,
            height = settings.height,
            style = settings.style,
            accentColor = accent,
            unit = settings.unit,
            showTimeline = settings.showTimeline,
            timelineMode = settings.timelineMode,
            showRoute = settings.showRoute,
            showVisited = settings.showVisited,
            showGraticule = settings.showGraticule,
            showShadow = settings.showShadow,
            savedView = settings.view,
            steps = steps,
            stats = parsed.stats,
            unresolvedNames = parsed.unresolved.map { it.name },
            settings = fenceWriter?.let { write ->
                NoteeMapSettingsUiState(
                    kind = kind,
                    title = title,
                    height = settings.height,
                    style = settings.style,
                    colorName = settings.color,
                    unit = settings.unit,
                    showTimeline = settings.showTimeline,
                    timelineMode = effectiveMapTimelineMode(settings.timelineMode, steps),
                    showRoute = settings.showRoute,
                    showVisited = settings.showVisited,
                    showGraticule = settings.showGraticule,
                    showShadow = settings.showShadow,
                    onKind = calls.of1(key, "map kind") { newKind -> write(EditKind.Step, null) { fence -> noteeMapKindWrite(fence, newKind) } },
                    onTitle = calls.of1(key, "map title") { typed -> write(EditKind.FieldKeys, null) { fence -> noteeMapTitleWrite(fence, typed) } },
                    onHeight = calls.of2(key, "map height") { height, burst -> write(EditKind.Step, burst) { fence -> noteeMapHeightWrite(fence, height) } },
                    onStyle = calls.of1(key, "map style") { style -> write(EditKind.Step, null) { fence -> noteeMapStyleWrite(fence, style) } },
                    onColor = calls.of1(key, "map color") { color -> write(EditKind.Step, null) { fence -> noteeMapColorWrite(fence, color) } },
                    onUnit = calls.of1(key, "map unit") { unit -> write(EditKind.Step, null) { fence -> noteeMapUnitWrite(fence, unit) } },
                    onToggleTimeline = calls.of1(key, "map timeline") { on -> write(EditKind.Step, null) { fence -> noteeMapFlagWrite(fence, "timeline", on) } },
                    onTimelineMode = calls.of1(key, "map timeline mode") { mode -> write(EditKind.Step, null) { fence -> noteeMapTimelineWrite(fence, mode) } },
                    onToggleRoute = calls.of1(key, "map route") { on -> write(EditKind.Step, null) { fence -> noteeMapFlagWrite(fence, "route", on) } },
                    onToggleVisited = calls.of1(key, "map visited") { on -> write(EditKind.Step, null) { fence -> noteeMapFlagWrite(fence, "visited", on) } },
                    onToggleGraticule = calls.of1(key, "map graticule") { on -> write(EditKind.Step, null) { fence -> noteeMapFlagWrite(fence, "graticule", on) } },
                    onToggleShadow = calls.of1(key, "map shadow") { on -> write(EditKind.Step, null) { fence -> noteeMapFlagWrite(fence, "shadow", on) } },
                    onView = calls.of2(key, "map view") { view, burst -> write(EditKind.Step, burst) { fence -> noteeMapViewWrite(fence, view) } },
                )
            },
            actions = bodyWriter?.let { write ->
                NoteeMapActions(
                    onAddStop = calls.of1(key, "map add") { stop -> write { current -> noteeMapAddStopWrite(current, stop) } },
                    onUpdateStop = calls.of2(key, "map update") { lineIdx, updated -> write { current -> noteeMapUpdateStopWrite(current, lineIdx, updated) } },
                    onDeleteStop = calls.of1(key, "map delete") { lineIdx -> write { current -> noteeMapDeleteStopWrite(current, lineIdx) } },
                    onReorderStop = calls.of2(key, "map reorder") { fromIdx, toIdx -> write { current -> noteeMapReorderStopWrite(current, fromIdx, toIdx) } },
                    onStorePhoto = ::storeMapPhotoForOpenNote,
                    onSearchOnline = ::searchOnlineMapPlaces,
                )
            },
        )
    }

    private suspend fun resolveMapPhotoPath(
        dest: String,
        sealedIn: SealedNoteFiles?,
        attachmentSnapshot: AttachmentResolutionSnapshot? = null,
    ): String {
        if (dest.isBlank() || '/' in dest || '\\' in dest || dest == "." || dest == "..") return ""
        when (val sealed = sealedIn?.fileOf(dest)) {
            is PaneFile.At -> return sealed.path
            PaneFile.Missing -> return ""
            PaneFile.NotSealedYet, null -> Unit
        }
        val storagePath = attachmentSnapshot?.storagePath ?: fileStorageManager.getStoragePath()
        val path = "$storagePath/$dest"
        val exists = attachmentSnapshot?.isStored(dest) ?: try {
            fileStorageManager.fileExists(path)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        return if (exists) path else ""
    }

    private fun writeMapFence(bufferId: Long, block: NoteePaneBlock, kind: EditKind, burst: Any?, edits: (String) -> List<NoteeEdit>?) {
        var fenceEnd = 0
        while (!isNoteeLineEnd(block.text, fenceEnd)) fenceEnd++
        noteEditorSession.writeIntoBlock(bufferId, block, owned = 0 until fenceEnd, kind = kind, burst = burst, edits = edits)
    }

    private fun writeMapBody(bufferId: Long, block: NoteePaneBlock, edits: (String) -> List<NoteeEdit>?) {
        noteEditorSession.writeIntoBlock(bufferId, block, owned = null, kind = EditKind.Step, edits = edits)
    }

    private fun writeBoardFence(bufferId: Long, block: NoteePaneBlock, kind: EditKind, burst: Any?, edits: (String) -> List<NoteeEdit>?) {
        var fenceEnd = 0
        while (!isNoteeLineEnd(block.text, fenceEnd)) fenceEnd++
        noteEditorSession.writeIntoBlock(bufferId, block, owned = 0 until fenceEnd, kind = kind, burst = burst, edits = edits)
    }

    private suspend fun whiteboardUiStateOf(
        bufferId: Long,
        openNoteId: Long?,
        block: NoteeBlock.Code,
        blockRankInNote: Int,
        colors: NoteeColors,
        sealedIn: SealedNoteFiles?,
        editableLines: NoteePaneBlock?,
        calls: PaneCalls,
        key: String,
    ): NoteeWhiteboardUiState {
        val spec = parseNoteeBoardFence(block)
        val linkedUuid = spec.linkedNoteUuid
        val spacesTree = runCatching { noteRepository.getSpacesTreeFlow().first() }.getOrNull()
        val accent = spacesTree?.activeBranch()?.space?.accentColor ?: AccentColor.Coral

        var targetNote: NoteEntity? = null
        var effectiveNoteId = openNoteId
        var effectiveStoredFile = spec.storedFileName
        var effectiveTitle = spec.title
        var effectiveSealedIn = sealedIn
        var sourceLocked = false
        var sourceMissing = false

        if (linkedUuid != null) {
            val lockedPair = vault?.lockedNoteOf(linkedUuid)
            if (lockedPair != null) {
                sourceLocked = true
            } else {
                targetNote = runCatching {
                    noteRepository.getNotesByUuidsFlow(listOf(linkedUuid)).first().firstOrNull()
                }.getOrNull()
                if (targetNote == null || targetNote.deletedAt != null) {
                    sourceMissing = true
                } else {
                    effectiveNoteId = targetNote.id
                    effectiveSealedIn = sealedFilesOf(targetNote.id)
                    val targetBlocks = parseNote(targetNote.content)
                    val targetCode = targetBlocks.filterIsInstance<NoteeBlock.Code>()
                        .firstOrNull { noteeBoardKindOf(it.language) != null }
                    val targetSpec = targetCode?.let(::parseNoteeBoardFence)
                    effectiveStoredFile = targetSpec?.storedFileName
                    if (effectiveTitle.isBlank()) {
                        effectiveTitle = targetNote.title
                    }
                }
            }
        }

        val doc = if (!sourceLocked && !sourceMissing && effectiveStoredFile != null) {
            whiteboardStorageService?.loadBoard(effectiveNoteId, effectiveStoredFile, effectiveSealedIn) ?: WhiteboardDocument()
        } else {
            WhiteboardDocument()
        }

        val transfer = if (doc.elements.isEmpty() && effectiveStoredFile != null && !sourceLocked && !sourceMissing) {
            driveTransfers.value[effectiveStoredFile]
        } else null

        val imagesByStoredName = if (!sourceLocked && !sourceMissing && doc.elements.isNotEmpty()) {
            whiteboardStorageService?.loadCanvasImages(effectiveNoteId, doc, effectiveSealedIn) ?: emptyMap()
        } else {
            emptyMap()
        }

        // Build lookup map for all notes in SpacesTree (carries container color & lock flag)
        val noteIndex = HashMap<String, Pair<NoteEntity, ContainerColor?>>()
        val lockedNoteIds = HashSet<String>()
        if (spacesTree != null) {
            for (spaceBranch in spacesTree.spaces) {
                for (c in spaceBranch.tree.containers) {
                    if (c.container.isKeychain) continue
                    for (f in c.folders) {
                        for (n in f.notes) {
                            noteIndex[n.uuid.lowercase()] = n to c.container.color
                            if (c.isLocked) lockedNoteIds += n.uuid.lowercase()
                        }
                    }
                    for (n in c.notes) {
                        noteIndex[n.uuid.lowercase()] = n to c.container.color
                        if (c.isLocked) lockedNoteIds += n.uuid.lowercase()
                    }
                }
                for (f in spaceBranch.tree.folders) {
                    for (n in f.notes) noteIndex[n.uuid.lowercase()] = n to null
                }
            }
        }

        val cardUuids = doc.elements.filterIsInstance<BoardElement.NoteCard>().map { it.noteUuid.lowercase() }.distinct()
        val missingCardUuids = cardUuids.filter { it !in noteIndex }
        val extraNotes = if (missingCardUuids.isNotEmpty()) {
            runCatching { noteRepository.getNotesByUuidsFlow(missingCardUuids).first() }.getOrElse { emptyList() }
                .associateBy { it.uuid.lowercase() }
        } else emptyMap()

        val noteCardsByUuid = HashMap<String, WhiteboardNoteCardDisplay>(cardUuids.size)
        for (card in doc.elements.filterIsInstance<BoardElement.NoteCard>()) {
            val uuid = card.noteUuid.lowercase()
            if (uuid in noteCardsByUuid) continue
            val lockedElsewhere = vault?.lockedNoteOf(uuid) != null || uuid in lockedNoteIds
            val found = noteIndex[uuid]?.first ?: extraNotes[uuid]
            val cColor = noteIndex[uuid]?.second
            when {
                lockedElsewhere -> noteCardsByUuid[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    noteId = found?.id,
                    title = found?.title ?: card.cachedTitle,
                    excerpt = "",
                    iconRaw = found?.icon,
                    containerColor = cColor,
                    isLocked = true,
                )
                found == null || found.deletedAt != null -> noteCardsByUuid[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    title = card.cachedTitle,
                    excerpt = card.cachedExcerpt,
                    isMissing = true,
                )
                else -> noteCardsByUuid[uuid] = WhiteboardNoteCardDisplay(
                    noteUuid = uuid,
                    noteId = found.id,
                    title = found.title,
                    excerpt = extractWhiteboardCardExcerpt(found.content),
                    iconRaw = found.icon,
                    containerColor = cColor,
                )
            }
        }

        val pickableNotes = if (spacesTree != null && editableLines != null) {
            whiteboardPickableNotesOf(spacesTree, excludeNoteId = effectiveNoteId)
        } else emptyList()

        val isExportMode = editableLines == null && spec.isStandalone
        val computedHeightDp = if (isExportMode) {
            val cb = WhiteboardGeometry.contentBoundsOf(doc.elements)
            if (cb != null && cb.width > 1f && cb.height > 1f) {
                ((560f * (cb.height / cb.width)).roundToInt()).coerceIn(320, 720)
            } else 460
        } else spec.heightDp

        val focusedId = pendingWhiteboardFocus.value?.takeIf { it.first == openNoteId }?.second

        val canEditBody = editableLines != null && !sourceLocked && !sourceMissing
        val settingsUi = editableLines?.let { lines ->
            NoteeWhiteboardSettingsUiState(
                title = spec.title,
                heightDp = spec.heightDp,
                widthFraction = spec.widthFraction,
                align = spec.align,
                isLinkedBoard = linkedUuid != null,
                canPromoteToStandalone = !spec.isStandalone && linkedUuid == null && openNoteId != null,
                onTitle = calls.of1(key, "wb title") { typed ->
                    writeBoardFence(bufferId, lines, EditKind.FieldKeys, null) { fence -> noteeBoardTitleWrite(fence, typed) }
                },
                onHeight = calls.of1(key, "wb height") { h ->
                    writeBoardFence(bufferId, lines, EditKind.Step, null) { fence -> noteeBoardHeightWrite(fence, h) }
                },
                onWidth = calls.of1(key, "wb width") { wPct ->
                    writeBoardFence(bufferId, lines, EditKind.Step, null) { fence -> noteeBoardWidthWrite(fence, wPct) }
                },
                onAlign = calls.of1(key, "wb align") { alignVal ->
                    writeBoardFence(bufferId, lines, EditKind.Step, null) { fence -> noteeBoardAlignWrite(fence, alignVal) }
                },
                onPromoteToStandalone = if (!spec.isStandalone && linkedUuid == null && openNoteId != null) {
                    calls.of0(key, "wb promote") {
                        promoteInlineBoardToStandalone(
                            bufferId = bufferId,
                            blockRankInNote = blockRankInNote,
                            spec = spec,
                            currentDoc = doc,
                            noteCardsByUuid = noteCardsByUuid,
                        )
                    }
                } else null,
            )
        }

        val actionsUi = if (!canEditBody) null else NoteeWhiteboardActions(
            onSaveDocument = { updatedDoc ->
                viewModelScope.launch {
                    val storageSvc = whiteboardStorageService ?: return@launch
                    if (linkedUuid != null && targetNote != null) {
                        val targetId = targetNote.id
                        val latestTarget = runCatching { noteRepository.getNoteById(targetId).first() }.getOrNull() ?: return@launch
                        val targetPlace = placeOfNote(latestTarget)
                        val newStored = storageSvc.saveBoard(
                            noteId = targetId,
                            draftPlace = targetPlace,
                            openText = latestTarget.content,
                            boardTitle = latestTarget.title.ifBlank { effectiveTitle },
                            doc = updatedDoc,
                        )
                        var updatedContent = latestTarget.content
                        noteRepository.transformNoteContent(targetId) { current ->
                            replaceFirstBoardBlock(current, isStandalone = true, title = latestTarget.title, storedFileName = newStored, doc = updatedDoc, cardDisplays = noteCardsByUuid)
                                ?.also { updatedContent = it }
                        }
                        storageSvc.recordVersionSnapshotIfNeeded(
                            noteUuid = latestTarget.uuid,
                            title = latestTarget.title,
                            content = updatedContent,
                            noteUpdatedMillis = Clock.System.now().toEpochMilliseconds(),
                            noteId = targetId,
                        )
                        whiteboardRefreshVersion.update { it + 1 }
                    } else {
                        val open = noteEditorSession.editorStateFlow.value
                        if (open.bufferId != bufferId) return@launch
                        val newStored = storageSvc.saveBoard(
                            noteId = open.noteId,
                            draftPlace = open.place,
                            openText = open.textFieldValue.text,
                            boardTitle = spec.title.ifBlank { getString(Res.string.whiteboard_label) },
                            doc = updatedDoc,
                        )
                        replaceBoardBlockInOpenBuffer(
                            bufferId = bufferId,
                            blockRankInNote = blockRankInNote,
                            spec = spec,
                            newStoredFileName = newStored,
                            doc = updatedDoc,
                            cardDisplays = noteCardsByUuid,
                        )
                        val noteUuid = open.noteId?.let { id -> runCatching { noteRepository.getNoteById(id).first()?.uuid }.getOrNull() }
                        if (noteUuid != null) {
                            val after = noteEditorSession.editorStateFlow.value
                            val noteTitle = runCatching { noteRepository.getNoteById(open.noteId!!).first()?.title }.getOrNull().orEmpty()
                            storageSvc.recordVersionSnapshotIfNeeded(
                                noteUuid = noteUuid,
                                title = noteTitle,
                                content = after.textFieldValue.text,
                                noteUpdatedMillis = Clock.System.now().toEpochMilliseconds(),
                                noteId = open.noteId,
                            )
                        }
                        whiteboardRefreshVersion.update { it + 1 }
                    }
                }
            },
            onStoreImage = { fileName, bytes ->
                val storageSvc = whiteboardStorageService ?: return@NoteeWhiteboardActions null
                val open = noteEditorSession.editorStateFlow.value
                val targetId = if (linkedUuid != null && targetNote != null) targetNote.id else open.noteId
                val draftPlace = if (linkedUuid != null && targetNote != null) placeOfNote(targetNote) else open.place
                val openText = if (linkedUuid != null && targetNote != null) targetNote.content else open.textFieldValue.text
                val res = storageSvc.storeCanvasImage(targetId, draftPlace, openText, fileName, bytes) ?: return@NoteeWhiteboardActions null
                whiteboardRefreshVersion.update { it + 1 }
                StoredBoardImage(storedName = res.first, width = res.second, height = res.third)
            },
            onOpenNoteCard = { cardUuid ->
                viewModelScope.launch {
                    val target = noteRepository.getNotesByUuidsFlow(listOf(cardUuid)).first().firstOrNull()
                    if (target != null && target.deletedAt == null) {
                        noteRepository.openNoteAcrossSpaces(target.id)
                    }
                }
            },
            onOpenSourceBoard = targetNote?.let { src ->
                { viewModelScope.launch { noteRepository.openNoteAcrossSpaces(src.id) } }
            },
            onUpdateLinkedNoteTitle = targetNote?.let { src ->
                { nextTitle ->
                    viewModelScope.launch {
                        noteRepository.renameNote(src.id, nextTitle)
                        whiteboardRefreshVersion.update { it + 1 }
                    }
                }
            },
        )

        return NoteeWhiteboardUiState(
            itemKey = key,
            isStandalone = spec.isStandalone,
            title = effectiveTitle,
            storedFileName = effectiveStoredFile,
            linkedNoteUuid = linkedUuid,
            heightDp = computedHeightDp,
            widthFraction = spec.widthFraction,
            align = spec.align,
            document = doc,
            imagesByStoredName = imagesByStoredName,
            noteCardsByUuid = noteCardsByUuid,
            pickableNotes = pickableNotes,
            transfer = transfer,
            sourceMissing = sourceMissing,
            sourceLocked = sourceLocked,
            accentColor = accent,
            settings = settingsUi,
            actions = actionsUi,
            focusedElementId = focusedId,
        )
    }

    private fun placeOfNote(note: NoteEntity): NotePlace? {
        val folderId = note.folderId
        val containerId = note.containerId
        return when {
            folderId != null -> NotePlace.Folder(folderId)
            containerId != null -> NotePlace.Container(containerId)
            else -> null
        }
    }

    private fun replaceFirstBoardBlock(
        noteContent: String,
        isStandalone: Boolean,
        title: String,
        storedFileName: String,
        doc: WhiteboardDocument,
        cardDisplays: Map<String, WhiteboardNoteCardDisplay>,
    ): String? {
        val blocks = parseNote(noteContent).filterIsInstance<NoteeBlock.Code>()
            .filter { noteeBoardKindOf(it.language) != null }
        val target = blocks.firstOrNull() ?: return null
        val oldSlice = noteContent.substring(target.start, target.end)
        val edits = noteeBoardRewriteBlock(
            fenceBlock = oldSlice,
            isStandalone = isStandalone,
            title = title,
            storedFileName = storedFileName,
            linkedNoteUuid = null,
            heightDp = null,
            widthFraction = null,
            align = null,
            doc = doc,
        )
        return noteContent.substring(0, target.start) + oldSlice.withNoteeEdits(edits) + noteContent.substring(target.end)
    }

    private fun replaceBoardBlockInOpenBuffer(
        bufferId: Long,
        blockRankInNote: Int,
        spec: com.melanoxy.noteelus.core.notee.NoteeBoardSpec,
        newStoredFileName: String,
        doc: WhiteboardDocument,
        cardDisplays: Map<String, WhiteboardNoteCardDisplay>,
    ) {
        noteEditorSession.edit(bufferId, EditKind.Step) { tfv ->
            val currentText = tfv.text
            val boardBlocks = parseNote(currentText).filterIsInstance<NoteeBlock.Code>()
                .filter { noteeBoardKindOf(it.language) != null }
            val target = boardBlocks.firstOrNull { parseNoteeBoardFence(it).storedFileName == spec.storedFileName }
                ?: boardBlocks.getOrNull(blockRankInNote)
                ?: boardBlocks.firstOrNull()
                ?: return@edit tfv
            val currentSpec = parseNoteeBoardFence(target)
            val slice = currentText.substring(target.start, target.end)
            val edits = noteeBoardRewriteBlock(
                fenceBlock = slice,
                isStandalone = currentSpec.isStandalone,
                title = currentSpec.title,
                storedFileName = newStoredFileName,
                linkedNoteUuid = currentSpec.linkedNoteUuid,
                heightDp = if (currentSpec.isStandalone) null else currentSpec.heightDp,
                widthFraction = if (currentSpec.isStandalone) null else currentSpec.widthFraction,
                align = if (currentSpec.isStandalone) null else currentSpec.align,
                doc = doc,
            )
            if (edits.isEmpty()) return@edit tfv
            val rewritten = slice.withNoteeEdits(edits)
            val nextText = currentText.substring(0, target.start) + rewritten + currentText.substring(target.end)
            TextFieldValue(nextText, TextRange(tfv.selection.start.coerceIn(0, nextText.length), tfv.selection.end.coerceIn(0, nextText.length)))
        }
    }

    private fun promoteInlineBoardToStandalone(
        bufferId: Long,
        blockRankInNote: Int,
        spec: com.melanoxy.noteelus.core.notee.NoteeBoardSpec,
        currentDoc: WhiteboardDocument,
        noteCardsByUuid: Map<String, WhiteboardNoteCardDisplay>,
    ) {
        viewModelScope.launch {
            val storageSvc = whiteboardStorageService ?: return@launch
            val open = noteEditorSession.editorStateFlow.value
            val openEntity = open.noteId?.let { runCatching { noteRepository.getNoteById(it).first() }.getOrNull() }
            val targetPlace = openEntity?.let(::placeOfNote)
                ?: open.place
                ?: noteRepository.defaultNotePlaceInActiveSpace(createFolderIfEmpty = true)
                ?: return@launch
            if (noteRepository.isKeychainPlace(targetPlace)) return@launch

            val boardTitle = spec.title.ifBlank { getString(Res.string.whiteboard_label) }
            val newUuid = randomUUID
            val storedFile = storageSvc.saveBoard(
                noteId = null,
                draftPlace = targetPlace,
                openText = null,
                boardTitle = boardTitle,
                doc = currentDoc,
            )
            val standaloneContent = com.melanoxy.noteelus.core.notee.formatNoteeBoardFence(
                isStandalone = true,
                title = boardTitle,
                storedFileName = storedFile,
                linkedNoteUuid = null,
                doc = currentDoc,
            )
            val createdId = noteRepository.createNote(
                place = targetPlace,
                title = boardTitle,
                content = standaloneContent,
                uuid = newUuid,
            )
            noteRepository.setNoteIcon(createdId, NoteIcon.Whiteboard.wireValue, null)

            noteEditorSession.edit(bufferId, EditKind.Step) { tfv ->
                val currentText = tfv.text
                val boardBlocks = parseNote(currentText).filterIsInstance<NoteeBlock.Code>()
                    .filter { noteeBoardKindOf(it.language) != null }
                val target = boardBlocks.firstOrNull { parseNoteeBoardFence(it).storedFileName == spec.storedFileName }
                    ?: boardBlocks.getOrNull(blockRankInNote)
                    ?: return@edit tfv
                val curSpec = parseNoteeBoardFence(target)
                val slice = currentText.substring(target.start, target.end)
                val edits = noteeBoardRewriteBlock(
                    fenceBlock = slice,
                    isStandalone = false,
                    title = curSpec.title.ifBlank { boardTitle },
                    storedFileName = null,
                    linkedNoteUuid = newUuid,
                    heightDp = curSpec.heightDp,
                    widthFraction = curSpec.widthFraction,
                    align = curSpec.align,
                    doc = null,
                )
                val rewritten = slice.withNoteeEdits(edits)
                val nextText = currentText.substring(0, target.start) + rewritten + currentText.substring(target.end)
                TextFieldValue(nextText, TextRange(tfv.selection.start.coerceIn(0, nextText.length), tfv.selection.end.coerceIn(0, nextText.length)))
            }
            whiteboardRefreshVersion.update { it + 1 }
        }
    }

    private suspend fun storeMapPhotoForOpenNote(fileName: String, bytes: ByteArray): StoredMapPhoto? {
        if (getKoin().getOrNull<AppLock>()?.state?.value?.isLocked == true) return null
        val open = noteEditorSession.editorStateFlow.value
        val exif = withContext(Dispatchers.Default) { readMapPhotoExif(bytes) }
        val caption = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
        val (finalName, finalBytes) = normalizeMapPhotoForDisplay(fileName, bytes)
        val ext = finalName.substringAfterLast('.', "jpg").lowercase().ifBlank { "jpg" }
        val noteFiles = getKoin().getOrNull<NoteFiles>()
        if (noteFiles != null) {
            val stored = noteFiles.batch(open.noteId, open.place, open.textFieldValue.text, caption).store(finalName, ext, finalBytes)
            return StoredMapPhoto(storedName = stored.storedName, caption = caption, exif = exif)
        }
        val sealedName = vault?.sealNewFile(open.noteId, finalName, finalBytes, draftPlace = open.place)
        if (sealedName != null) {
            return StoredMapPhoto(storedName = sealedName, caption = caption, exif = exif)
        }
        val filePath = fileStorageManager.saveFile(fileName = finalName, data = finalBytes)
        getKoin().getOrNull<DocumentFileRepository>()?.createDocumentFileEntry(
            DocumentFileEntity(
                filePath = filePath,
                fileName = finalName,
                fileExtension = ext,
                fileSize = finalBytes.size.toLong(),
                fileDescription = caption,
            ),
        )
        val storedName = filePath.substringAfterLast('/').substringAfterLast('\\')
        return StoredMapPhoto(storedName = storedName, caption = caption, exif = exif)
    }

    // Null when the search failed or took too long
    private suspend fun searchOnlineMapPlaces(query: String, french: Boolean): List<MapPlace>? =
        withContext(Dispatchers.Default) {
            withTimeoutOrNull(8_000L) {
                searchOnlinePlaces(query, apiFetcher, lang = if (french) "fr" else "en")
            }
        }

    // An api: the box of its name and host, with ↻, or the card that says why it asks for nothing.
    // Its request is read again with the values of the note at each parse, and the keys it names are
    // checked against the names and hosts of the keys of this device: no secret is read here
    private fun apiItemOf(
        key: String, raw: String, block: NoteeBlock.Code, note: String, shown: NoteeShownValues, answers: Map<String, NoteeApiAnswer>, calls: PaneCalls,
    ): CompositionItem = when (val request = readNoteeApiRequest(block.title, block.code, shown.values::valueOfFormula, listedKeysVault())) {
        // A name already defined names nothing: this api would answer for another's name
        is NoteeApiRequest if block.start in shown.values.definedTwice ->
            CompositionItem.Error(key = key, raw = raw, reason = Res.string.composition_warning_defined_twice, reasonArgs = listOf(request.name))
        // A key this device lacks can be entered here, for the host of this request
        is NoteeApiCard -> CompositionItem.Error(
            key = key, raw = raw, reason = apiCardTextOf(request.problem), reasonArgs = request.args,
            action = if (request.problem == NoteeApiProblem.KeyMissing && keys.canKeepKeys) {
                CompositionAction(Res.string.composition_api_enter_key, calls.of0(key, "enter key") { openKeys(name = request.args[0], host = request.args[1]) })
            } else null
        )
        is NoteeApiRequest -> {
            val answer = answers[apiKeyOf(note, request.name)]
            CompositionItem.Api(
                key = key, uiState = NoteeApiUiState(
                    name = request.name,
                    host = request.host,
                    status = when {
                        answer == null -> NoteeApiStatus.Waiting
                        answer.problem != null -> NoteeApiStatus.Failed(answer.problem, answer.problemArgs)
                        else -> NoteeApiStatus.Answered
                    },
                    onRefresh = calls.of0(key, "refresh") { ask(note, request.name, block, shown.values) },
                    receivedAt = answer?.receivedAt,
                    onKeys = if (keys.canKeepKeys) calls.of0(key, "keys") { openKeys() } else null
                )
            )
        }
    }

    // The keys of this device as a note is read with them: each with its host and no secret
    private fun listedKeysVault(): NoteeKeyVault {
        val listed = listedKeys.value.orEmpty()
        return NoteeKeyVault { name -> listed[name.lowercase()]?.let { host -> NoteeKey(host, "") } }
    }

    // Asks the api off the main thread, 10 s at most, and keeps its answer for this note: the pane
    // then shows the values it gives. An answer that gives none keeps the values of the last one.
    // Only here is the request filled in with its keys, from the store, whose host is the one sealed
    // with the secret: a key that goes elsewhere is the card it gives, and nothing is sent
    private fun ask(note: String, name: String, block: NoteeBlock.Code, values: NoteeNoteValues) {
        viewModelScope.launch(Dispatchers.Default) {
            val read = try {
                when (val request = readNoteeApiRequest(block.title, block.code, values::valueOfFormula, keys)) {
                    is NoteeApiCard -> NoteeApiAnswer(null, apiCardTextOf(request.problem), request.args)
                    is NoteeApiRequest -> answerOf(withTimeoutOrNull(10_000) { apiFetcher.get(request) } ?: NoteeApiFetch.NoAnswer)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NoteeApiAnswer(null, Res.string.composition_api_no_answer)
            }
            apiAnswerCache.recordAnswer(note, name, read, apiAnswers)
        }
    }

    // What asking an api gave, read: its JSON, or why it gives no value
    private fun answerOf(fetch: NoteeApiFetch): NoteeApiAnswer = when (fetch) {
        is NoteeApiFetch.Answer -> when (val json = readNoteeJson(fetch.text)) {
            is NoteeJsonResult.Value -> NoteeApiAnswer(
                data = json.data,
                problem = null,
                json = fetch.text,
                receivedAt = Clock.System.now().toEpochMilliseconds(),
            )
            NoteeJsonResult.TooDeep -> NoteeApiAnswer(null, Res.string.composition_api_answer_too_deep)
            NoteeJsonResult.TooLarge -> NoteeApiAnswer(null, Res.string.composition_api_answer_too_large)
            NoteeJsonResult.Unreadable -> NoteeApiAnswer(null, Res.string.composition_api_answer_unreadable)
        }
        NoteeApiFetch.NoNetwork -> NoteeApiAnswer(null, Res.string.composition_api_no_network)
        NoteeApiFetch.NoAnswer -> NoteeApiAnswer(null, Res.string.composition_api_no_answer)
        is NoteeApiFetch.HttpError -> NoteeApiAnswer(null, Res.string.composition_api_http_error, listOf("${fetch.code}"))
    }

    // A table: its caption, its header without the {settings} that may end a cell of it, and its
    // rows. A cell that starts with = shows what its formula gives, a number as typed with a decimal
    // comma, and any other cell its text read for its marks. A footer, the row of the totals, shows
    // as any other row, computed after the column it totals
    private suspend fun tableUiStateOf(
        table: NoteeBlock.Table,
        raw: String,
        shown: NoteeShownValues,
        words: NoteeValueWords,
        colors: NoteeColors,
        valueOf: (String) -> NoteeShownValue,
        styled: (String) -> AnnotatedString,
        sealedIn: SealedNoteFiles? = null,
        attachmentSnapshot: AttachmentResolutionSnapshot,
    ): TableMemoEntry {
        val vaultState = vault?.state?.value
        val vaultOpen = vaultState?.open
        val vaultCrossings = vaultState?.crossings ?: 0
        val driveVersion = driveLocalMediaVersion.value
        val lanVersion = lanLocalMediaVersion.value
        val isDefinedTwice = table.start in shown.values.definedTwice

        val memoSnapshot = tableMemoEntries
        val exactHit = memoSnapshot.firstOrNull { entry ->
            entry.raw == raw &&
                entry.colors == colors &&
                entry.words == words &&
                entry.isDefinedTwice == isDefinedTwice &&
                entry.sealedUuid == sealedIn?.containerUuid &&
                entry.vaultOpen == vaultOpen &&
                entry.vaultCrossings == vaultCrossings &&
                entry.driveVersion == driveVersion &&
                entry.lanVersion == lanVersion &&
                hasItsPictures(entry, sealedIn, attachmentSnapshot) &&
                entry.formulaResults.all { (pos, cachedStyled) ->
                    val r = pos ushr 16
                    val c = pos and 0xFFFF
                    shown.styledOf(shown.values.valueOfCell(table, r, c) ?: NoteeData.Empty) == cachedStyled
                } &&
                entry.queriedInlineValues.all { (src, cachedVal) -> valueOf(src) == cachedVal }
        }
        if (exactHit != null) {
            return exactHit
        }

        // The table this one was before a key typed in it, for the rows it keeps
        val rowBase = memoSnapshot.filter { entry ->
            entry.colors == colors &&
                entry.words == words &&
                entry.sealedUuid == sealedIn?.containerUuid &&
                entry.vaultOpen == vaultOpen &&
                entry.vaultCrossings == vaultCrossings &&
                entry.driveVersion == driveVersion &&
                entry.lanVersion == lanVersion &&
                entry.table.columns.size == table.columns.size
        }.maxByOrNull { sharedEndsOf(it.raw, raw) }?.takeIf { hasItsPictures(it, sealedIn, attachmentSnapshot) }

        val queriedInlineValues = ArrayList<Pair<String, NoteeShownValue>>()
        val trackedValueOf: (String) -> NoteeShownValue = { src ->
            valueOf(src).also { queriedInlineValues += src to it }
        }
        fun trackedStyled(part: String): AnnotatedString =
            if ('$' !in part) styled(part) else noteeStyledText(part, trackedValueOf, colors)

        val caption = table.caption
        val rawHeaderSources = if (rowBase != null &&
            rowBase.table.columns.size == table.columns.size &&
            rowBase.table.columns.indices.all { c -> table.columns[c].header.text == rowBase.headerSources[c] }
        ) {
            rowBase.headerSources
        } else {
            table.columns.map { it.header.text }
        }
        val headers = rawHeaderSources.map { it.withoutNoteeSettings() }
        val names = if (rowBase != null && rawHeaderSources === rowBase.headerSources) {
            rowBase.columnNames
        } else {
            noteeColumnNamesOf(rawHeaderSources)
        }
        val captionSource = if (rowBase != null && caption == rowBase.table.caption && raw.substringBefore('\n') == rowBase.raw.substringBefore('\n')) {
            rowBase.captionSource
        } else {
            noteeCaptionText(raw, table)
        }
        val viewerFiles = mutableListOf<NoteeAttachedFile>()
        val cellImages = ArrayList<List<NoteeTableCellImage?>>(table.rows.size)
        val cellCheckboxes = ArrayList<List<Boolean?>>(table.rows.size)
        val renderedRows = ArrayList<List<AnnotatedString>>(table.rows.size)
        val sources = ArrayList<List<String>>(table.rows.size)
        val backgrounds = ArrayList<List<NoteeColor?>>(table.rows.size)
        val rowHeights = ArrayList<Int?>(table.rows.size)
        val formulaResults = ArrayList<Pair<Int, AnnotatedString>>()
        var hasAnyImage = false
        var hasAnyCheckbox = false
        var hasAnyRowHeight = false
        val emptyRowBySize = HashMap<Int, List<Nothing?>>()
        fun emptyNullRow(size: Int): List<Nothing?> = emptyRowBySize.getOrPut(size) { List(size) { null } }

        table.rows.forEachIndexed { row, rowBlock ->
            val rowHeight = rowBlock.heightDp
            if (rowHeight != null) hasAnyRowHeight = true
            rowHeights += rowHeight

            val reusableOldRow = rowBase?.table?.rows?.getOrNull(row)
            val canReuseRow = rowBase != null &&
                reusableOldRow != null &&
                reusableOldRow.cells.size == rowBlock.cells.size &&
                rowBlock.cells.indices.all { col ->
                    val oldCell = reusableOldRow.cells[col]
                    val newCell = rowBlock.cells[col]
                    !newCell.isFormula &&
                        '$' !in newCell.text &&
                        oldCell.text == newCell.text &&
                        oldCell.settings?.background == newCell.settings?.background &&
                        oldCell.settings?.hasIgnoredKeys == newCell.settings?.hasIgnoredKeys
                }

            if (canReuseRow) {
                val baseUi = rowBase.uiState
                renderedRows += baseUi.rows[row]
                sources += baseUi.sources[row]
                backgrounds += baseUi.backgrounds[row]
                if (baseUi.cellCheckboxes.isNotEmpty()) {
                    val rowChecks = baseUi.cellCheckboxes[row]
                    if (rowChecks.any { it != null }) hasAnyCheckbox = true
                    cellCheckboxes += rowChecks
                } else {
                    cellCheckboxes += emptyNullRow(rowBlock.cells.size)
                }
                if (baseUi.cellImages.isNotEmpty()) {
                    val baseImgs = baseUi.cellImages[row]
                    if (baseImgs.any { it != null }) {
                        hasAnyImage = true
                        var needsReindex = false
                        var probeRank = viewerFiles.size
                        for (img in baseImgs) {
                            if (img != null && img.viewerIndex >= 0) {
                                if (img.viewerIndex != probeRank) {
                                    needsReindex = true
                                    break
                                }
                                probeRank++
                            }
                        }
                        if (!needsReindex) {
                            for (img in baseImgs) {
                                if (img != null && img.viewerIndex >= 0) viewerFiles += img.file
                            }
                            cellImages += baseImgs
                        } else {
                            cellImages += baseImgs.map { img ->
                                if (img == null) null
                                else if (img.viewerIndex >= 0) {
                                    val nextRank = viewerFiles.size
                                    viewerFiles += img.file
                                    if (img.viewerIndex == nextRank) img else img.copy(viewerIndex = nextRank)
                                } else {
                                    img
                                }
                            }
                        }
                    } else {
                        cellImages += emptyNullRow(rowBlock.cells.size)
                    }
                } else {
                    cellImages += emptyNullRow(rowBlock.cells.size)
                }
                return@forEachIndexed
            }

            val rowImgs = ArrayList<NoteeTableCellImage?>(rowBlock.cells.size)
            val rowChecks = ArrayList<Boolean?>(rowBlock.cells.size)
            val rowTexts = ArrayList<AnnotatedString>(rowBlock.cells.size)
            val rowSources = ArrayList<String>(rowBlock.cells.size)
            val rowBgs = ArrayList<NoteeColor?>(rowBlock.cells.size)
            rowBlock.cells.forEachIndexed { column, cell ->
                rowSources += cell.text
                rowBgs += cell.background

                val checkbox = if (cell.isFormula) null else noteeTableCellCheckboxOf(cell.text)
                if (checkbox != null) hasAnyCheckbox = true
                rowChecks += checkbox

                val embed = if (cell.isFormula || checkbox != null || "![" !in cell.text) {
                    null
                } else {
                    readNoteeEmbeds(cell.text)?.firstOrNull()
                }
                val isWeb = embed != null && (
                    embed.dest.startsWith("https://", ignoreCase = true) ||
                        embed.dest.startsWith("http://", ignoreCase = true)
                    )
                val img = if (embed != null && !isWeb && FileType.fromExtension(embed.dest.substringAfterLast('.', "")) == FileType.PICTURE) {
                    hasAnyImage = true
                    val resolvedPath = resolveTableImagePath(embed.dest, sealedIn, attachmentSnapshot)
                    val attached = NoteeAttachedFile(
                        alt = embed.alt,
                        name = embed.dest,
                        path = resolvedPath,
                        hasIgnoredAttributes = embed.look.hasIgnoredKeys,
                        look = embed.look,
                        sealedContainerUuid = sealedIn?.containerUuid,
                    )
                    val rank = if (resolvedPath.isNotEmpty()) {
                        viewerFiles.size.also { viewerFiles += attached }
                    } else {
                        -1
                    }
                    NoteeTableCellImage(file = attached, viewerIndex = rank)
                } else {
                    null
                }
                rowImgs += img

                rowTexts += when {
                    cell.isFormula -> shown.styledOf(shown.values.valueOfCell(table, row, column) ?: NoteeData.Empty)
                        .also { resultStyled -> formulaResults += ((row shl 16) or column) to resultStyled }
                    embed != null && isWeb -> trackedStyled("[${embed.alt.ifEmpty { embed.dest }.replace("]", "\\]")}](${embed.dest})")
                    isNoteeNumber(cell.text) -> AnnotatedString(cell.text.replace('.', ','))
                    else -> trackedStyled(cell.text)
                }
            }
            cellImages += rowImgs
            cellCheckboxes += rowChecks
            renderedRows += rowTexts
            sources += rowSources
            backgrounds += rowBgs
        }

        val canReuseHeaderAndCaption = rowBase != null &&
            rowBase.hasStaticHeaderAndCaption &&
            caption == rowBase.table.caption &&
            table.columns.size == rowBase.table.columns.size &&
            table.columns.indices.all { c ->
                val a = table.columns[c]
                val b = rowBase.table.columns[c]
                a.alignment == b.alignment &&
                    a.header.text == b.header.text &&
                    '$' !in a.header.text &&
                    a.header.settings?.background == b.header.settings?.background &&
                    a.header.settings?.widthDp == b.header.settings?.widthDp &&
                    a.header.settings?.heightDp == b.header.settings?.heightDp &&
                    a.header.settings?.hasIgnoredKeys == b.header.settings?.hasIgnoredKeys
            }

        val hasStaticHeaderAndCaption = (caption == null || '$' !in caption.text) &&
            table.columns.all { '$' !in it.header.text }

        val uiColumns = if (canReuseHeaderAndCaption) {
            rowBase.uiState.columns
        } else {
            table.columns.mapIndexed { column, it -> NoteeTableColumnUiState(header = trackedStyled(headers[column]), alignment = it.alignment) }
        }
        val uiCaption = if (canReuseHeaderAndCaption) {
            rowBase.uiState.caption
        } else {
            caption?.let { trackedStyled(it.text) }
        }
        val uiHeaderBgs = if (canReuseHeaderAndCaption) {
            rowBase.uiState.headerBackgrounds
        } else {
            table.columns.map { it.header.background }
        }
        val uiColumnWidthsDp = if (canReuseHeaderAndCaption) {
            rowBase.uiState.columnWidthsDp
        } else if (table.columns.any { it.widthDp != null }) {
            table.columns.map { it.widthDp }
        } else {
            emptyList()
        }
        val uiHeaderHeightDp = if (canReuseHeaderAndCaption) {
            rowBase.uiState.headerHeightDp
        } else {
            table.headerHeightDp
        }

        val hasAnyIgnoredCellKeys = table.columns.any { it.header.settings?.hasIgnoredKeys == true } ||
            table.rows.any { r -> r.cells.any { it.settings?.hasIgnoredKeys == true } }

        val uiState = NoteeTableUiState(
            caption = uiCaption,
            name = caption?.name,
            warnings = listOfNotNull(
                // Table: € names nothing
                caption?.takeIf { it.name == null }?.let { NoteeTableWarning(Res.string.composition_warning_table_without_name, listOf(it.text)) },
                caption?.takeIf { isDefinedTwice }?.let { NoteeTableWarning(Res.string.composition_warning_defined_twice, listOf(it.text)) },
            ) + headers.indices.mapNotNull { column ->
                // A second Prix, Or or €: that column has no name
                NoteeTableWarning(Res.string.composition_warning_column_without_name, listOf(headers[column]))
                    .takeIf { names[column] == null && headers[column].isNotBlank() }
            } + listOfNotNull(
                // A {…} of a cell that holds more than a bg it reads: kept and ignored
                NoteeTableWarning(Res.string.composition_warning_attributes_ignored, isDot = true).takeIf { hasAnyIgnoredCellKeys }
            ),
            columns = uiColumns,
            sources = sources,
            backgrounds = backgrounds,
            headerBackgrounds = uiHeaderBgs,
            columnWidthsDp = uiColumnWidthsDp,
            headerHeightDp = uiHeaderHeightDp,
            rowHeightsDp = if (hasAnyRowHeight) rowHeights else emptyList(),
            cellImages = if (hasAnyImage) cellImages else emptyList(),
            cellCheckboxes = if (hasAnyCheckbox) cellCheckboxes else emptyList(),
            allViewerFiles = viewerFiles,
            rows = renderedRows,
        )

        return TableMemoEntry(
            table = table,
            raw = raw,
            colors = colors,
            words = words,
            sealedUuid = sealedIn?.containerUuid,
            vaultOpen = vaultOpen,
            vaultCrossings = vaultCrossings,
            driveVersion = driveVersion,
            lanVersion = lanVersion,
            isDefinedTwice = isDefinedTwice,
            formulaResults = formulaResults,
            queriedInlineValues = queriedInlineValues,
            hasStaticHeaderAndCaption = hasStaticHeaderAndCaption,
            headerSources = rawHeaderSources,
            columnNames = names,
            captionSource = captionSource,
            uiState = uiState,
        )
    }

    // How many characters two texts share at their start and at their end
    private fun sharedEndsOf(a: String, b: String): Int {
        val shorter = minOf(a.length, b.length)
        var start = 0
        while (start < shorter && a[start] == b[start]) start++
        var end = 0
        while (end < shorter - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
        return start + end
    }

    private suspend fun resolveTableImagePath(
        dest: String,
        sealedIn: SealedNoteFiles?,
        attachmentSnapshot: AttachmentResolutionSnapshot,
    ): String {
        val local = resolveMapPhotoPath(dest, sealedIn, attachmentSnapshot)
        if (local.isNotEmpty()) return local
        if (dest.isBlank() || '/' in dest || '\\' in dest || dest == "." || dest == "..") return ""
        val tempPath = "${attachmentSnapshot.tempStoragePath}/$dest"
        val tempExists = attachmentSnapshot.isTemporary(dest) ?: try {
            fileStorageManager.tempFileExists(dest)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        return if (tempExists) tempPath else ""
    }

    // Whether the pictures of a table styled before are still where it shows them: one that came
    // since, or that is gone, makes the table again
    private suspend fun hasItsPictures(entry: TableMemoEntry, sealedIn: SealedNoteFiles?, attachmentSnapshot: AttachmentResolutionSnapshot): Boolean =
        entry.uiState.cellImages.all { row ->
            row.all { it == null || resolveTableImagePath(it.file.name, sealedIn, attachmentSnapshot) == it.file.path }
        }

    // The files a note may embed, by what its ![…](…) and its links hold between their parentheses.
    // One this misses is looked for on its own, and one too many costs one look
    private fun embeddedNamesIn(text: String): Set<String> {
        val names = HashSet<String>()
        var link = text.indexOf("](")
        while (link != -1) {
            val start = link + 2
            var end = start
            var depth = 0
            while (end < text.length && end - start <= LONGEST_FILE_NAME && !text[end].isWhitespace() && !(text[end] == ')' && depth == 0)) {
                if (text[end] == '(') depth++
                if (text[end] == ')') depth--
                end++
            }
            if (text.getOrNull(end) == ')') text.substring(start, end).takeIf(::isNameInAFolder)?.let { names += it }
            link = text.indexOf("](", start)
        }
        return names
    }

    // A directive that does not read yet, or an unclosed fence, is a directive or a code block being
    // typed: it keeps the key it will have once it reads. A graph is a code block too
    private fun kindOf(block: NoteeBlock): String = when (block) {
        is NoteeBlock.Title -> "title"
        is NoteeBlock.Divider -> "divider"
        is NoteeBlock.Quote -> "quote"
        is NoteeBlock.Table -> "table"
        is NoteeBlock.Directive, is NoteeBlock.DirectiveError -> "directive"
        is NoteeBlock.Code, is NoteeBlock.UnclosedFence -> "code"
        is NoteeBlock.Container, is NoteeBlock.ContainerCard -> "section"
        is NoteeBlock.ItemList -> "list"
        is NoteeBlock.Paragraph -> "paragraph"
        is NoteeBlock.Blank -> "blank"
    }

    // A directive by its name: ::var is a field, ::notee on the first line the version of Notee the
    // note is written for, and any other name one of a newer version, shown as typed. A directive
    // Notee 1 writes inside a line says so
    private fun directiveItemOf(
        bufferId: Long, key: String, directive: NoteeBlock.Directive, raw: String, block: NoteePaneBlock, isOnTheFirstLine: Boolean,
        shown: NoteeShownValues, styled: (String) -> AnnotatedString, note: String, isTooNew: Boolean, calls: PaneCalls,
    ): CompositionItem? =
        when (val name = directive.name.substringBefore('-')) {
            "var" -> fieldItemOf(
                bufferId = bufferId, key = key, directive = directive, raw = raw, block = block, shown = shown, styled = styled,
                note = note, isTooNew = isTooNew, calls = calls,
            )
            "notee" -> versionItemOf(key = key, directive = directive, raw = raw, isOnTheFirstLine = isOnTheFirstLine)
            // ::note-x has levels, which v1 keeps for later: a line as typed
            "note" -> if (isNoteeNoteLink(directive)) noteLinkItemOf(key = key, directive = directive, raw = raw, shown = shown, calls = calls) else CompositionItem.Unknown(key = key, raw = raw)
            in NOTEE_INLINE_DIRECTIVES -> CompositionItem.Unknown(
                key = key, raw = raw, hint = Res.string.composition_hint_inline_directive, hintArgs = listOf(name)
            )
            in NOTEE_CONTAINER_DIRECTIVES -> CompositionItem.Unknown(
                key = key, raw = raw, hint = Res.string.composition_hint_container_directive, hintArgs = listOf(name)
            )
            else -> CompositionItem.Unknown(key = key, raw = raw)
        }

    // A container whose name Notee 1 does not write around lines: its items in a frame named after
    // it. A directive Notee 1 writes inside a line or alone on its line says so
    private fun frameItemOf(key: String, container: NoteeBlock.Container, items: List<CompositionItem>): CompositionItem {
        val name = container.name.substringBefore('-')
        val hint = when (name) {
            in NOTEE_INLINE_DIRECTIVES -> Res.string.composition_hint_inline_directive
            in NOTEE_LINE_DIRECTIVES -> Res.string.composition_hint_line_directive
            else -> null
        }
        return CompositionItem.Frame(
            key = key, name = container.name, items = items, hint = hint, hintArgs = listOfNotNull(name.takeIf { hint != null })
        )
    }

    // The version of Notee the note is written for, on its first line: a banner when it is newer than
    // this app, nothing for this one. Anywhere else, or without a version, it is a line as typed
    private fun versionItemOf(key: String, directive: NoteeBlock.Directive, raw: String, isOnTheFirstLine: Boolean): CompositionItem? {
        val version = noteeVersionOf(directive)?.takeIf { isOnTheFirstLine } ?: return CompositionItem.Unknown(key = key, raw = raw)
        return if (version > NOTEE_VERSION) CompositionItem.Banner(key = key, text = Res.string.composition_banner_newer_version) else null
    }

    // A field writes what is typed in it into its ::var line. A line that holds no field is a card
    // that says why, and a hidden field shows nothing
    private fun fieldItemOf(
        bufferId: Long, key: String, directive: NoteeBlock.Directive, raw: String, block: NoteePaneBlock,
        shown: NoteeShownValues, styled: (String) -> AnnotatedString, note: String, isTooNew: Boolean, calls: PaneCalls,
    ): CompositionItem? {
        val field = when (val reading = readNoteeField(directive)) {
            is NoteeFieldCard -> return CompositionItem.Error(
                key = key, raw = raw, reason = problemTextOf(reading.problem), reasonArgs = reading.args
            )
            is NoteeField -> reading
        }
        if (field.mode == "hide") return null
        // Where its value is in its line: the field writes it on its own
        val valueRange = (field.value.start - directive.start) until (field.value.end - directive.start)

        return CompositionItem.Variable(
            key = key, uiState = NoteeVariableUiState(
                editType = field.mode,
                inputType = field.type,
                onValueChange = calls.of1(key, "value") { typed -> writeVariableValue(bufferId, block, valueRange, typed) },
                accepts = calls.of1(key, "accepts") { typed -> noteeFieldValueOf(raw, typed) != null },
                name = field.name,
                label = styled(field.label),
                // A computed value shows what it gives, a chip when it gives none
                value = if (field.value.kind == NoteeValueKind.Computed) shown.of(field.value.text.removePrefix("\${").removeSuffix("}")).text else field.value.text,
                options = field.options,
                // Only a field that is for editing, in a note the pane can write into, takes settings
                settings = if (field.mode != "edit" || isTooNew) null else noteeFieldSettingsOf(raw)?.let { initial ->
                    NoteeFieldSettingsUiState(
                        initial = initial,
                        value = field.value.text,
                        readers = calls.of0(key, "readers") { noteeFormulasReadingField(note, field.name) },
                        accepts = calls.of1(key, "settings accept") { to -> noteeFieldSettingsEdits(raw, to) != null },
                        onValidate = calls.of1(key, "settings") { to -> writeFieldSettings(bufferId, block, to) },
                    )
                },
                warnings = listOfNotNull(
                    // {nom=Jean Paul} is Jean, then a flag Paul
                    NoteeVariableWarning(
                        Res.string.composition_warning_word_ignored,
                        listOf(field.ignoredWords.joinToString(" "), (listOf(field.value.text) + field.ignoredWords).joinToString(" "))
                    ).takeIf { field.ignoredWords.isNotEmpty() },
                    // ::var{options=a,b m=a} is a field named options
                    NoteeVariableWarning(Res.string.composition_warning_setting_first, listOf(field.name))
                        .takeIf { field.isNamedAsASetting() },
                    NoteeVariableWarning(Res.string.composition_warning_edit_ignored).takeIf { field.isEditIgnored },
                    NoteeVariableWarning(Res.string.composition_warning_not_in_options, listOf(field.value.text))
                        .takeIf { field.options.isNotEmpty() && field.value.text !in field.options },
                    NoteeVariableWarning(Res.string.composition_warning_defined_twice, listOf(field.name))
                        .takeIf { directive.start in shown.values.definedTwice },
                )
            )
        )
    }

    // A field writes only its value, as typed: the rest of its line and of the note stays as it is.
    // owned is where its value is in its line
    private fun writeVariableValue(bufferId: Long, block: NoteePaneBlock, owned: IntRange, typed: String) {
        noteEditorSession.writeIntoBlock(bufferId, block, owned, EditKind.FieldKeys) { line ->
            val directive = noteeDirectiveAt(line, 0) ?: return@writeIntoBlock null
            val field = readNoteeField(directive) as? NoteeField ?: return@writeIntoBlock null
            val value = noteeFieldValueOf(line.substring(directive.start, directive.end), typed) ?: return@writeIntoBlock null
            listOf(NoteeEdit(field.value.start, field.value.end, value))
        }
    }

    // The settings dialog of a field writes only what differs in its line, in one step of Annuler:
    // its value stays as it is, and the formulas that read its name are never rewritten
    private fun writeFieldSettings(bufferId: Long, block: NoteePaneBlock, to: NoteeFieldSettings) {
        noteEditorSession.writeIntoBlock(bufferId, block) { line ->
            noteeFieldSettingsEdits(line, to)?.takeIf { it.isNotEmpty() }
        }
    }

    // A box writes only what is between its [ ], box being where it is in its item's lines
    private fun writeTaskBox(bufferId: Long, block: NoteePaneBlock, box: Int, isChecked: Boolean) {
        noteEditorSession.writeIntoBlock(bufferId, block, box..box) { lines ->
            if (lines.getOrNull(box)?.isNoteeBoxMark() != true) null else listOf(NoteeEdit(box, box + 1, if (isChecked) "x" else " "))
        }
    }

    // A checkbox cell toggles between [ ] and [x] directly as one Undo step.
    private fun writeTableCheckbox(
        bufferId: Long,
        key: String,
        block: NoteePaneBlock,
        table: NoteeBlock.Table,
        row: Int,
        column: Int,
        checked: Boolean,
    ) {
        val current = table.rows.getOrNull(row)?.cells?.getOrNull(column)?.text ?: return
        if (noteeTableCellCheckboxOf(current) == null) return
        val target = if (checked) "[x]" else "[ ]"
        writeCell(bufferId, key, block, table, row, column, expected = current, typed = target, kind = EditKind.Step, read = null)
    }

    // A cell writes only its own range, and only while the note's cell still holds expected, the text
    // the cell showed before this key: a row written above it, or an Annuler, must not get what was
    // typed on another text. The table whose cell has the focus follows what it writes, so that it
    // keeps its key. The header is row -1 and the Table: line row -2. read is the table as the
    // block's lines read when the pane was built: while the note holds them so, nothing reads it again
    private fun writeCell(
        bufferId: Long, key: String, block: NoteePaneBlock, table: NoteeBlock.Table, row: Int, column: Int, expected: String, typed: String,
        kind: EditKind = EditKind.FieldKeys, read: NoteeBlock.Table? = null,
    ): NoteeCellWritten {
        val isCaption = row == NOTEE_CAPTION_ROW
        val cell = if (row == NOTEE_HEADER_ROW) table.columns.getOrNull(column)?.header else table.rows.getOrNull(row)?.cells?.getOrNull(column)
        val owned = if (isCaption) noteeCaptionRange(block.text, read ?: table) else cell?.let { (it.start - block.start) until (it.end - block.start) }
        if (owned == null) return NoteeCellWritten.Stale
        // Stale unless the change runs on the block as seen: it may not run at all
        var result: NoteeCellWritten = NoteeCellWritten.Stale
        val written = noteEditorSession.writeIntoBlock(bufferId, block, owned, kind) { lines ->
            // The cell's earlier keys the pane has not read yet: the table is read as the note holds it
            val now = when {
                lines != block.text -> tableOf(lines)
                read != null -> read
                else -> table.shiftedToLocal()
            }
            val held = if (isCaption) noteeCaptionText(lines, now) else now?.let { noteeCellText(it, row, column) }
            if (held != expected.trimNoteeSpaces()) {
                result = NoteeCellWritten.Stale
                return@writeIntoBlock null
            }
            val write = if (isCaption) noteeCaptionWrite(lines, typed) else now?.let { noteeCellWrite(lines, it, row, column, typed) }
            result = write?.let { NoteeCellWritten.Written(it.text) } ?: NoteeCellWritten.Refused
            write?.edits
        }
        if (written == null) return if (result is NoteeCellWritten.Written) NoteeCellWritten.Stale else result
        if (pinnedTable?.key == key) pinnedTable = PinnedTable(key, written)
        return result
    }

    // A row or column action of a table's menus: one step of Annuler, written only if the table is
    // still what the pane showed. Says which cell takes the focus, if the action puts it somewhere
    private fun writeTableAction(bufferId: Long, key: String, block: NoteePaneBlock, action: NoteeTableAction): Pair<Int, Int>? {
        var focus: Pair<Int, Int>? = null
        val written = noteEditorSession.writeIntoBlock(bufferId, block, owned = null, kind = EditKind.Step) { table ->
            val edits = when (action) {
                is NoteeTableAction.InsertRow -> noteeRowInserted(table, action.row, action.below)
                is NoteeTableAction.DuplicateRow -> noteeRowDuplicated(table, action.row)
                is NoteeTableAction.DeleteRow -> noteeRowDeleted(table, action.row)
                is NoteeTableAction.MoveRow -> noteeRowMoved(table, action.row, action.down)
                NoteeTableAction.AddRow -> noteeRowAdded(table)
                is NoteeTableAction.InsertColumn -> noteeColumnInserted(table, action.column, action.right)
                is NoteeTableAction.DeleteColumn -> noteeColumnDeleted(table, action.column)
                is NoteeTableAction.MoveColumn -> noteeColumnMoved(table, action.column, action.right)
                is NoteeTableAction.AlignColumn -> noteeColumnAligned(table, action.column, action.alignment)
                is NoteeTableAction.Paste -> noteeCellsPasted(table, action.row, action.column, action.cells, action.colours)
                is NoteeTableAction.FillDown -> noteeCellsFilledDown(table, action.rect)
                is NoteeTableAction.Clear -> noteeCellsCleared(table, action.rect)
                is NoteeTableAction.ColourCells -> noteeCellsColoured(table, action.rect, action.colour)
                is NoteeTableAction.ColourRow -> noteeRowColoured(table, action.row, action.colour)
                is NoteeTableAction.ColourColumn -> noteeColumnColoured(table, action.column, action.colour)
                is NoteeTableAction.ResizeColumn -> noteeColumnResized(table, action.column, action.widthDp)
                is NoteeTableAction.ResizeRow -> noteeRowResized(table, action.row, action.heightDp)
                is NoteeTableAction.ResizeAllColumns -> noteeAllColumnsResized(table, action.widthDp)
                is NoteeTableAction.ResizeAllRows -> noteeAllRowsResized(table, action.heightDp)
            }
            focus = when (action) {
                is NoteeTableAction.InsertRow -> (if (action.below) action.row + 1 else action.row) to 0
                is NoteeTableAction.DuplicateRow -> action.row + 1 to 0
                NoteeTableAction.AddRow -> noteeRowAddedIndex(table)?.let { it to 0 }
                is NoteeTableAction.InsertColumn -> NOTEE_HEADER_ROW to (if (action.right) action.column + 1 else action.column)
                is NoteeTableAction.Paste -> action.row to action.column
                is NoteeTableAction.FillDown -> action.rect.top to action.rect.left
                is NoteeTableAction.Clear -> action.rect.top to action.rect.left
                is NoteeTableAction.ColourCells -> action.rect.top to action.rect.left
                else -> null
            }
            edits?.takeIf { it.isNotEmpty() }
        }
        if (written == null) return null
        if (pinnedTable?.key == key) pinnedTable = PinnedTable(key, written)
        return focus
    }

    // How many formulas of the note read the name of a header (row -1) or of the Table: line (row -2)
    // A table with no Table: line still has its own cells, which read its columns by their names
    private fun formulasReadingNameOf(note: String, table: NoteeBlock.Table, row: Int, column: Int): Int {
        if (row == NOTEE_CAPTION_ROW) return noteeFormulasReadingTable(note, table.start)
        val columnName = noteeColumnNamesOf(table.columns.map { it.header.text }).getOrNull(column) ?: return 0
        return noteeFormulasReadingColumn(note, table.start, columnName)
    }

    // While a cell of a table has the focus, that table keeps its key whatever is written above it,
    // so that the pane keeps its item, its focus and its cursor
    @Volatile
    private var pinnedTable: PinnedTable? = null

    private fun onTableFocusChange(key: String, block: NoteePaneBlock, hasFocus: Boolean) {
        if (hasFocus) {
            if (pinnedTable?.key != key) pinnedTable = PinnedTable(key, block.text)
        } else if (pinnedTable?.key == key) {
            pinnedTable = null
        }
    }

    // ---- PARAGRAPHS ----

    private val paragraphWriter = NoteeParagraphWriter(noteEditorSession)

    // The paragraph that has the focus: its key, and the lines it holds in the note, from start
    private class PinnedParagraph(val key: String, val start: Int, val text: String, val revision: Long = 0L)

    // Any non-paragraph editable block that has the focus keeps its key across remote edits above it
    private class PinnedBlock(val ownerKey: String, val kind: String, val start: Int, val text: String, val revision: Long = 0L)

    @Volatile
    private var pinnedBlock: PinnedBlock? = null

    private fun ownerKindOf(ownerKey: String): String? {
        val afterBuf = ownerKey.substringAfter(':', "")
        return afterBuf.substringBefore(':', "").takeIf { it.isNotEmpty() && it != "paragraph" && it != "paragraph-new" && it != "empty" }
    }

    private fun pinnedBlockStart(blocks: List<NoteeBlock>, text: String, pin: PinnedBlock, bufferId: Long): Int? {
        val shiftedStart = noteEditorSession.mapOffsetSince(bufferId, pin.revision, pin.start, biasRight = true)
        val matching = ArrayList<NoteeBlock>()
        fun collect(of: List<NoteeBlock>) {
            of.forEach { block ->
                if (kindOf(block) == pin.kind) matching += block
                if (block is NoteeBlock.Container) collect(block.blocks)
            }
        }
        collect(blocks)
        if (matching.isEmpty()) return null
        if (pin.text.isNotEmpty()) {
            matching.firstOrNull { it.start == shiftedStart && text.startsWith(pin.text, it.start) }?.let { return it.start }
            matching.filter { text.startsWith(pin.text, it.start) }
                .minByOrNull { abs(it.start - shiftedStart) }?.let { return it.start }
        }
        matching.firstOrNull { it.start == shiftedStart }?.let { return it.start }
        val rank = pin.ownerKey.substringAfterLast(':').toIntOrNull() ?: return null
        return matching.getOrNull(rank)?.start
    }

    private data class PinnedSpan(val start: Int, val end: Int, val container: NoteeBlock.Container?)

    private data class PinnedScope(
        val container: NoteeBlock.Container?,
        val blocks: List<NoteeBlock>,
        val start: Int,
        val end: Int,
    )

    private fun findPinnedSpan(blocks: List<NoteeBlock>, text: String, pin: PinnedParagraph, bufferId: Long): PinnedSpan? {
        if (pin.text.isEmpty()) return null
        val shiftedStart = noteEditorSession.mapOffsetSince(bufferId, pin.revision, pin.start, biasRight = true)
        val scopes = ArrayList<PinnedScope>()
        scopes += PinnedScope(container = null, blocks = blocks, start = 0, end = text.length)
        fun collectContainers(list: List<NoteeBlock>) {
            list.forEach { block ->
                if (block is NoteeBlock.Container) {
                    if (block.blocks.isNotEmpty()) {
                        scopes += PinnedScope(
                            container = block,
                            blocks = block.blocks,
                            start = block.blocks.first().start,
                            end = block.blocks.last().end,
                        )
                    }
                    collectContainers(block.blocks)
                }
            }
        }
        collectContainers(blocks)

        fun validScopeAt(at: Int): PinnedSpan? {
            if (at < 0 || at + pin.text.length > text.length) return null
            if (currentBlockOf(text, NoteePaneBlock(at, pin.text), owned = null) == null) return null
            val spanEnd = at + pin.text.length
            val scope = scopes
                .filter { at >= it.start && spanEnd <= it.end }
                .minByOrNull { it.end - it.start }
                ?: return null
            for (b in scope.blocks) {
                if (b is NoteeBlock.Blank) continue
                if (b.end > at && b.start < spanEnd) {
                    if (b !is NoteeBlock.Paragraph || b.start < at || b.end > spanEnd) return null
                }
            }
            return PinnedSpan(at, spanEnd, scope.container)
        }

        validScopeAt(shiftedStart)?.let { return it }
        if (shiftedStart != pin.start) validScopeAt(pin.start)?.let { return it }

        var best: PinnedSpan? = null
        var searchFrom = 0
        while (searchFrom <= text.length - pin.text.length) {
            val found = text.indexOf(pin.text, searchFrom)
            if (found < 0) break
            validScopeAt(found)?.let { candidate ->
                if (best == null || abs(candidate.start - shiftedStart) < abs(best!!.start - shiftedStart)) {
                    best = candidate
                }
            }
            searchFrom = found + 1
        }
        return best
    }

    @Volatile
    private var pinnedParagraph: PinnedParagraph? = null

    // What a paragraph opened below the last block writes with: the last build's note and values
    private class EndParagraph(val bufferId: Long, val isTooNew: Boolean, val shown: NoteeShownValues, val colors: NoteeColors)

    @Volatile
    private var endParagraph: EndParagraph? = null

    @Volatile
    private var lastEndParagraphKey: String? = null

    private var newParagraphs = 0

    // Where the pinned paragraph is in this reading of the note: where it was, else where its lines
    // are nearest, else at its rank, as after an undo of its keys
    private fun pinnedParagraphStart(blocks: List<NoteeBlock>, text: String, pin: PinnedParagraph, bufferId: Long): Int? {
        val shiftedStart = noteEditorSession.mapOffsetSince(bufferId, pin.revision, pin.start, biasRight = true)
        val paragraphs = ArrayList<NoteeBlock.Paragraph>()
        fun collect(of: List<NoteeBlock>) {
            of.forEach { block ->
                if (block is NoteeBlock.Paragraph) paragraphs += block
                if (block is NoteeBlock.Container) collect(block.blocks)
            }
        }
        collect(blocks)
        // An emptied paragraph is no paragraph: the one now at its rank is another
        if (pin.text.isEmpty()) return null
        paragraphs.firstOrNull { it.start == shiftedStart && pin.text.startsWith(text.substring(it.start, it.end)) }?.let { return it.start }
        paragraphs.filter { text.startsWith(pin.text, it.start) && pin.text.startsWith(text.substring(it.start, it.end)) }
            .minByOrNull { abs(it.start - shiftedStart) }?.let { return it.start }
        paragraphs.firstOrNull { it.start == shiftedStart }?.let { return it.start }
        paragraphs.firstOrNull { shiftedStart in it.start..it.end }?.let { return it.start }
        val rank = pin.key.substringAfter(":paragraph:", "").toIntOrNull() ?: return null
        return paragraphs.getOrNull(rank)?.start
    }

    // What a paragraph of the pane writes, and how it keeps its key while it has the focus
    private fun paragraphEditing(
        bufferId: Long, key: String, block: NoteePaneBlock?, shown: NoteeShownValues, colors: NoteeColors, calls: PaneCalls,
        place: (note: String, source: String) -> Triple<Int, String, Int>? = ::noteeParagraphAtTheEndOf,
    ) =
        NoteeShownEditing(
            block = block,
            write = calls.of7(key, "write") { expected, base, baseShown, from, to, typed, burst ->
                itemsKept.touched(key)
                val before = noteEditorSession.editorStateFlow.value
                paragraphWriter.write(
                    bufferId, expected, base, baseShown, from, to, typed, burst, shown::of,
                    styled = { source -> noteeEditableText(source, shown::of, colors) },
                    // Only the paragraph with the focus writes. It keeps its key in the parse of
                    // what it writes, which can begin before the write returns
                    writing = { lines -> pinnedParagraph = PinnedParagraph(key, lines.start, lines.text, lines.revision) },
                    place = place,
                ).also { written -> if (written is NoteeShownWritten.Written) typedAtTheEnd(bufferId, key, before) }
            },
            isInNote = isInNoteCall(bufferId, calls, key, "in note"),
            onUndo = calls.of0(key, "undo") { noteEditorSession.undo(bufferId) },
            onRedo = calls.of0(key, "redo") { noteEditorSession.redo(bufferId) },
            onKey = calls.of5(key, "keys", lineAfterKeys(bufferId, key)),
            focus = focusOf(key),
            toolbar = shownToolbar(
                bufferId, kind = null, textKey = key, shown, calls, owner = key, prefix = "",
                format = calls.of5(key, "format") { expected, shownText, selection, writesText, function ->
                    itemsKept.touched(key)
                    paneTextWriter.format(
                        bufferId, kind = null, expected, shownText, selection, function, shown::of,
                        styled = { source -> noteeEditableText(source, shown::of, colors) },
                        writing = { lines -> pinnedParagraph = PinnedParagraph(key, lines.start, lines.text, lines.revision) },
                        writesText = writesText,
                    )
                },
                insertAfterLine = calls.of3(key, "insert after line") { expected, line, asBlock -> insertAfterLine(bufferId, expected, line, asBlock) },
                pasteRaw = calls.of4(key, "paste raw") { expected, shownText, selection, rawSource ->
                    itemsKept.touched(key)
                    paneTextWriter.pasteRaw(
                        bufferId, kind = null, expected, shownText, selection, rawSource, shown::of,
                        styled = { source -> noteeEditableText(source, shown::of, colors) },
                        writing = { lines -> pinnedParagraph = PinnedParagraph(key, lines.start, lines.text, lines.revision) },
                    )
                },
                pasteRawBlock = calls.of2(key, "paste raw block") { expected, rawSource ->
                    itemsKept.touched(key)
                    pasteRawIntoEmptyOrNewParagraph(bufferId, key, expected, rawSource, place)
                },
            ),
            onFocusChange = calls.of2(key, "focus change") { hasFocus, lines ->
                if (hasFocus) {
                    if (pendingFocus?.key == key) pendingFocus = null
                    if (lines != null) pinnedParagraph = PinnedParagraph(key, lines.start, lines.text, lines.revision)
                } else if (pinnedParagraph?.key == key) {
                    pinnedParagraph = null
                    paragraphPinChanges.update { it + 1 }
                }
                paneFocusChanged(key, hasFocus)
            },
            blockNow = calls.of0(key, "block") { block },
        )

    // An empty paragraph below the last block, on a key of its own that it keeps once written
    private fun newParagraphAtTheEnd(onLeave: () -> Unit): CompositionItem.Text? {
        if (isOpenNoteReadOnlyStateFlow.value) return null
        val end = endParagraph?.takeIf { !it.isTooNew && it.bufferId == noteEditorSession.editorStateFlow.value.bufferId } ?: return null
        val key = "${end.bufferId}:paragraph-new:${newParagraphs++}"
        lastEndParagraphKey = key
        val editing = paragraphEditing(end.bufferId, key, block = null, end.shown, end.colors, PaneCalls())
        return CompositionItem.Text(
            key = key,
            text = AnnotatedString(""),
            editing = editing.copy(onFocusChange = { hasFocus, lines ->
                editing.onFocusChange(hasFocus, lines)
                if (!hasFocus) onLeave()
            }),
            isNew = true,
        )
    }

    // ---- A LINE BEFORE AND AFTER A PICTURE ----

    // A picture alone in its block of the pane's own list, or a gallery, or a video
    private fun isPictureBlock(item: CompositionItem?, items: List<CompositionItem>, starts: Map<String, PaneItemSource>): Boolean {
        if (item !is CompositionItem.Attachment) return false
        if (item.uiState.kind != NoteeAttachmentKind.Gallery && !item.uiState.isVideoCard) return false
        val source = starts[item.key] ?: return false
        return source.group == "" && items.count { starts[it.key] == source } == 1
    }

    // A paragraph just over a picture opens a line of its own past it with Down on its last line,
    // one just under a picture with Up on its first, an empty line of the note as a paragraph does.
    // Where the picture has an empty line past it, the caret goes on that line instead (4.2): the
    // arrows take it there as from any text, and no line is opened
    private fun withArrowsPastPictures(items: List<CompositionItem>, starts: Map<String, PaneItemSource>, calls: PaneCalls): List<CompositionItem> =
        items.mapIndexed { index, item ->
            val editing = (item as? CompositionItem.Text)?.editing ?: return@mapIndexed item
            val below = items.getOrNull(index + 1)
                ?.takeIf { isPictureBlock(it, items, starts) && items.getOrNull(index + 2)?.isAnEmptyLine != true }
            val above = items.getOrNull(index - 1)
                ?.takeIf { isPictureBlock(it, items, starts) && items.getOrNull(index - 2)?.isAnEmptyLine != true }
            if (below == null && above == null) item else item.copy(editing = editing.copy(onArrowOut = calls.of1(item.key, "arrow out") { down ->
                val past = if (down) below else above
                past != null && openParagraphAt(past.key, after = down)
            }))
        }

    // A click in a gap between two blocks (top-level, inside :::details, or between adjacent
    // parts of a split paragraph): opens a focused paragraph there when no empty line exists yet.
    private fun findCompositionItemRecursive(items: List<CompositionItem>, key: String?): Pair<List<CompositionItem>, CompositionItem>? {
        if (key == null) return null
        for (item in items) {
            if (item.key == key) return items to item
            if (item is CompositionItem.Details) {
                findCompositionItemRecursive(item.items, key)?.let { return it }
            }
        }
        return null
    }

    private fun openParagraphInGap(aboveKey: String?, belowKey: String?) {
        val rootItems = compositionUiState.compositionItemListStateFlow.value
        val aboveFound = findCompositionItemRecursive(rootItems, aboveKey)
        val belowFound = findCompositionItemRecursive(rootItems, belowKey)
        val above = aboveFound?.second
        val below = belowFound?.second
        val siblings = aboveFound?.first ?: belowFound?.first ?: rootItems
        val next = if (aboveKey == null) siblings.firstOrNull() else above?.let { siblings.getOrNull(siblings.indexOf(it) + 1) }
        if (next?.isAnEmptyLine == true) return
        val built = sourceStarts
        if (above != null && below != null && built.starts[above.key] != null && built.starts[above.key] == built.starts[below.key]) {
            val partRange = built.partRanges[above.key]
            if (partRange != null) {
                openSplitParagraphAfter(above.key, partRange.last + 1, built.starts[above.key]!!)
                return
            }
        }
        when {
            above != null -> openPlacedParagraph(anchorKey = above.key, after = true, inside = false, requireTopLevel = false)
            aboveKey == null && below != null -> openPlacedParagraph(anchorKey = below.key, after = false, inside = false, requireTopLevel = false)
        }
    }

    private fun openSplitParagraphAfter(anchorKey: String, splitLineEnd: Int, source: PaneItemSource): Boolean {
        val end = endParagraph?.takeIf { !it.isTooNew && it.bufferId == noteEditorSession.editorStateFlow.value.bufferId } ?: return false
        val built = sourceStarts
        if (built.bufferId != end.bufferId) return false
        val anchor = built.text.substring(source.start, source.end)
        val place: (String, String) -> Triple<Int, String, Int>? = { note, text ->
            if (!note.startsWith(anchor, source.start)) null
            else noteeBlockInsertAfterLineEdit(note, splitLineEnd, text)?.let { (edit, start) -> Triple(edit.start, edit.text, start) }
        }
        val key = "${end.bufferId}:paragraph-new:${newParagraphs++}"
        val editing = paragraphEditing(end.bufferId, key, block = null, end.shown, end.colors, PaneCalls(), place)
        val created = PlacedParagraph(
            anchorKey = anchorKey,
            after = true,
            inside = false,
            item = CompositionItem.Text(
                key = key,
                text = AnnotatedString(""),
                editing = editing.copy(onFocusChange = { hasFocus, lines ->
                    editing.onFocusChange(hasFocus, lines)
                    if (!hasFocus && placedParagraph.value?.item?.key == key) placedParagraph.value = null
                }),
                isNew = true,
            ),
        )
        lastPlacedParagraph = created
        placedParagraph.value = created
        return true
    }

    // An empty paragraph right after or right before the picture anchorKey, with the focus. Its first
    // key writes it there with a blank line on each side, one step of Annuler; left empty, nothing is
    // written. False when the note was not built as the pane shows it, or is read-only
    private fun openParagraphAt(anchorKey: String, after: Boolean): Boolean =
        openPlacedParagraph(anchorKey = anchorKey, after = after, inside = false, requireTopLevel = true)

    // Clicking inside an open empty :::details section opens a focused paragraph inside it
    private fun openParagraphInSection(detailsKey: String) {
        openPlacedParagraph(anchorKey = detailsKey, after = true, inside = true, requireTopLevel = false)
    }

    private fun openPlacedParagraph(
        anchorKey: String,
        after: Boolean,
        inside: Boolean,
        requireTopLevel: Boolean,
    ): Boolean {
        val end = endParagraph?.takeIf { !it.isTooNew && it.bufferId == noteEditorSession.editorStateFlow.value.bufferId } ?: return false
        val built = sourceStarts
        val source = built.starts[anchorKey]
            ?.takeIf { built.bufferId == end.bufferId && (!requireTopLevel || it.group == "") }
            ?: return false
        if (findBlockExact(parseNoteeBlocks(built.text), source.start, source.end) == null) return false
        val range = source.range
        val anchor = built.text.substring(source.start, source.end)
        val place: (String, String) -> Triple<Int, String, Int>? = { note, text ->
            if (!note.startsWith(anchor, range.first)) null
            else if (inside) noteeBlockInsertInContainerEdit(note, range, text)
            else (if (after) noteeBlockInsertEdit(note, range, text) else noteeBlockInsertBeforeEdit(note, range, text))
                ?.let { (edit, start) -> Triple(edit.start, edit.text, start) }
        }
        val key = "${end.bufferId}:paragraph-new:${newParagraphs++}"
        val opened = paragraphEditing(end.bufferId, key, block = null, end.shown, end.colors, PaneCalls(), place)
        // A block of the toolbar, before the first key, goes in that same place too
        val toolbar = opened.toolbar?.let { toolbar ->
            NoteeShownToolbar(
                bufferId = toolbar.bufferId,
                format = toolbar.format,
                insertAfter = { expected, function ->
                    if (expected != null) toolbar.insertAfter(expected, function)
                    else if (inside) insertInsideSection(end.bufferId, range, anchor, function)
                    else insertNextToPicture(end.bufferId, range, anchor, after, function)
                },
                captureInsertionTarget = { expected, line ->
                    if (expected != null) {
                        toolbar.captureInsertionTarget?.invoke(expected, line)
                    } else {
                        val state = noteEditorSession.editorStateFlow.value
                        val text = state.textFieldValue.text
                        if (state.bufferId == end.bufferId && !isNoteeOfANewerVersion(text) && text.startsWith(anchor, range.first)) {
                            PaneInsertionTarget.Block(
                                bufferId = end.bufferId,
                                text = text,
                                range = range,
                                before = !after && !inside,
                                inside = inside,
                            )
                        } else null
                    }
                },
                onFocus = toolbar.onFocus,
                fieldNames = toolbar.fieldNames,
                sourceOffsetOf = toolbar.sourceOffsetOf,
                sourceRangeOf = toolbar.sourceRangeOf,
                textKey = toolbar.textKey,
                shownRangeOf = toolbar.shownRangeOf,
                copyHtml = toolbar.copyHtml,
                copyRaw = toolbar.copyRaw,
                copySlices = toolbar.copySlices,
                pasteRaw = toolbar.pasteRaw,
                pasteRawBlock = toolbar.pasteRawBlock,
            )
        }
        val editing = opened.copy(toolbar = toolbar)
        val created = PlacedParagraph(
            anchorKey = anchorKey,
            after = after,
            inside = inside,
            item = CompositionItem.Text(
                key = key,
                text = AnnotatedString(""),
                editing = editing.copy(onFocusChange = { hasFocus, lines ->
                    editing.onFocusChange(hasFocus, lines)
                    if (!hasFocus && placedParagraph.value?.item?.key == key) placedParagraph.value = null
                }),
                isNew = true,
            ),
        )
        lastPlacedParagraph = created
        placedParagraph.value = created
        return true
    }

    private fun insertInsideSection(
        bufferId: Long,
        range: IntRange,
        anchor: String,
        write: (TextAndSelection) -> TextAndSelection,
    ) {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId || !text.startsWith(anchor, range.first)) return
        val (block, selection) = paneBlockOf(text, range, write) ?: return
        val (at, inserted, start) = noteeBlockInsertInContainerEdit(text, range, block) ?: return
        noteEditorSession.edit(bufferId) { value ->
            if (value.text != text) value
            else TextFieldValue(
                text.withNoteeEdits(listOf(NoteeEdit(at, at, inserted))),
                TextRange(start + selection.start, start + selection.end),
            )
        }
    }

    // What a toolbar function writes on an empty line, as a block of its own right after or right
    // before the part at range, in one step of Annuler, the editor selecting what the toolbar would.
    // Nothing when the note no longer holds that part there
    private fun insertNextToPicture(bufferId: Long, range: IntRange, anchor: String, after: Boolean, write: (TextAndSelection) -> TextAndSelection) {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId || !text.startsWith(anchor, range.first)) return
        if (after) {
            noteEditorSession.writePaneInsert(PanePlace(bufferId, text, range), write)
            return
        }
        val (block, selection) = paneBlockOf(text, range, write) ?: return
        val (edit, start) = noteeBlockInsertBeforeEdit(text, range, block) ?: return
        noteEditorSession.edit(bufferId) { value ->
            if (value.text != text) value
            else TextFieldValue(text.withNoteeEdits(listOf(edit)), TextRange(start + selection.start, start + selection.end))
        }
    }

    // ---- TITLES, ITEMS, QUOTES, CALLOUTS, SECTION TITLES AND CODE (lot 6f) ----

    private val paneTextWriter = NoteePaneTextWriter(noteEditorSession)

    // The text of the pane that takes the focus once it is built, as the item Enter opened. The same
    // request stays until that text has the focus, so that a parse in between moves no caret
    private class PendingFocus(val key: String, val request: NoteeFocusRequest)

    @Volatile
    private var pendingFocus: PendingFocus? = null

    private fun focusOf(key: String): NoteeFocusRequest? = pendingFocus?.takeIf { it.key == key }?.request

    // What a text of one of these blocks writes, its own keys and the focus asked for it
    // owner is the key of the item the text is in, whose functions these are
    private fun paneTextEditing(
        bufferId: Long, key: String, kind: NoteePaneText, block: NoteePaneBlock, shown: NoteeShownValues,
        styled: (String) -> AnnotatedString, calls: PaneCalls, owner: String, onKey: NoteeShownKeys? = null, tabText: String? = null,
    ) = NoteeShownEditing(
        block = block,
        write = calls.of7(owner, "$key/write") { expected, base, baseShown, from, to, typed, burst ->
            itemsKept.touched(owner)
            paneTextWriter.write(bufferId, kind, expected, base, baseShown, from, to, typed, burst, shown::of, styled).also { res ->
                if (res is NoteeShownWritten.Written) {
                    ownerKindOf(owner)?.let { k ->
                        pinnedBlock = PinnedBlock(owner, k, res.block.start, res.block.text, res.block.revision)
                    }
                }
            }
        },
        isInNote = isInNoteCall(bufferId, calls, owner, "$key/in note"),
        onUndo = calls.of0(owner, "$key/undo") { noteEditorSession.undo(bufferId) },
        onRedo = calls.of0(owner, "$key/redo") { noteEditorSession.redo(bufferId) },
        onFocusChange = calls.of2(owner, "$key/focus change") { hasFocus, lines ->
            if (hasFocus) {
                if (pendingFocus?.key == key) pendingFocus = null
                if (lines != null) {
                    ownerKindOf(owner)?.let { k ->
                        pinnedBlock = PinnedBlock(owner, k, lines.start, lines.text, lines.revision)
                    }
                }
            } else if (pinnedBlock?.ownerKey == owner) {
                pinnedBlock = null
            }
            paneFocusChanged(key, hasFocus)
        },
        onKey = onKey?.let { calls.of5(owner, "$key/keys", it) },
        tabText = tabText,
        focus = focusOf(key),
        focusSentElsewhere = calls.of0(owner, "$key/focus sent") { pendingFocus?.takeIf { it.key != key }?.request },
        toolbar = shownToolbar(
            bufferId, kind, textKey = key, shown, calls, owner, prefix = "$key/",
            format = calls.of5(owner, "$key/format") { expected, shownText, selection, writesText, function ->
                itemsKept.touched(owner)
                paneTextWriter.format(bufferId, kind, expected, shownText, selection, function, shown::of, styled, writesText = writesText)
            },
            // Code is typed as it is: a mark there would be text
            takesMarks = !kind.isPlain,
            pasteRaw = calls.of4(owner, "$key/paste raw") { expected, shownText, selection, rawSource ->
                itemsKept.touched(owner)
                paneTextWriter.pasteRaw(bufferId, kind, expected, shownText, selection, rawSource, shown::of, styled)
            },
        ),
        blockNow = calls.of0(owner, "$key/block") { block },
    )

    // What a text of the pane, paragraph or not, has in common. kind is null for a paragraph;
    // prefix is what the names of its calls start with
    private fun isInNoteCall(bufferId: Long, calls: PaneCalls, owner: String, name: String): (NoteePaneBlock) -> Boolean =
        calls.of1(owner, name) { lines: NoteePaneBlock ->
            val state = noteEditorSession.editorStateFlow.value
            state.bufferId == bufferId && noteEditorSession.resolveBlock(bufferId, state.textFieldValue.text, lines, owned = null) != null
        }

    private fun shownToolbar(
        bufferId: Long, kind: NoteePaneText?, textKey: String, shown: NoteeShownValues, calls: PaneCalls, owner: String, prefix: String,
        format: (NoteePaneBlock, String, TextRange, Boolean, (TextAndSelection) -> TextAndSelection) -> NoteeShownWritten,
        insertAfterLine: ((NoteePaneBlock, Int, (TextAndSelection, Int) -> TextAndSelection) -> Boolean)? = null,
        takesMarks: Boolean = true,
        pasteRaw: (NoteePaneBlock, String, TextRange, String) -> NoteeShownWritten = { _, _, _, _ -> NoteeShownWritten.Refused },
        pasteRawBlock: ((NoteePaneBlock?, String) -> Boolean)? = null,
    ) = NoteeShownToolbar(
        bufferId = bufferId,
        format = format,
        insertAfter = calls.of2(owner, "${prefix}insert after") { expected: NoteePaneBlock?, function: (TextAndSelection) -> TextAndSelection ->
            insertAfterBlock(bufferId, expected, function)
        },
        insertAfterLine = insertAfterLine,
        captureInsertionTarget = calls.of2(owner, "${prefix}capture insert") { expected: NoteePaneBlock?, line: Int ->
            captureInsertionTargetForBlock(bufferId, expected, line, canSplitAtLine = insertAfterLine != null)
        },
        onFocus = ::onToolbarFocus,
        takesMarks = takesMarks,
        fieldNames = calls.of0(owner, "${prefix}field names") { shown.fieldNames() },
        sourceOffsetOf = calls.of2(owner, "${prefix}source offset") { expected: NoteePaneBlock, shownOffset: Int ->
            noteeSourceOffsetOf(expected.start, expected.text, kind, shownOffset, shown::of)
        },
        sourceRangeOf = calls.of2(owner, "${prefix}source range") { expected: NoteePaneBlock, shownRange: TextRange ->
            noteeSourceRangeOf(expected.start, expected.text, kind, shownRange, shown::of)
        },
        textKey = textKey,
        shownRangeOf = calls.of3(owner, "${prefix}shown range") { expected: NoteePaneBlock, minSource: Int, maxSource: Int ->
            noteeShownRangeInBlock(expected.start, expected.text, kind, minSource, maxSource, shown::of)
        },
        shownCaretOf = calls.of2(owner, "${prefix}shown caret") { expected: NoteePaneBlock, sourceOffset: Int ->
            noteeShownCaretIfInBlock(expected.start, expected.text, kind, sourceOffset, shown::of)
        },
        onCursorChange = calls.of2(owner, "${prefix}cursor change") { startSource: Int, endSource: Int ->
            noteEditorSession.updatePaneCursor(bufferId, startSource, endSource)
        },
        copyHtml = calls.of3(owner, "${prefix}copy html") { expected: NoteePaneBlock, shownFrom: Int, shownTo: Int ->
            noteePaneTextSliceHtml(expected.text, kind, shownFrom, shownTo, shown::of)
        },
        copyRaw = calls.of3(owner, "${prefix}copy raw") { expected: NoteePaneBlock, shownFrom: Int, shownTo: Int ->
            noteePaneTextRawSlice(expected.text, kind, shownFrom, shownTo, shown::of)
        },
        copySlices = calls.of3(owner, "${prefix}copy slices") { expected: NoteePaneBlock, shownFrom: Int, shownTo: Int ->
            noteePaneTextRawSlices(expected.text, kind, shownFrom, shownTo, shown::of)
        },
        pasteRaw = pasteRaw,
        pasteRawBlock = pasteRawBlock,
        isSubBlock = kind is NoteePaneText.ParagraphSegment || kind is NoteePaneText.ListItem ||
            kind == NoteePaneText.CalloutTitle || kind == NoteePaneText.CalloutBody,
    )

    // ---- THE TOOLBAR IN THE PANE (lot 6k) ----

    // While a text of the pane has the focus, the toolbar acts on it. A text that lost the focus
    // clears only its own, since the next one can take it first
    private fun onToolbarFocus(focus: NoteePaneFocus, hasFocus: Boolean) {
        val offset = focus.searchStartOffset()
        offset?.let { noteEditorSession.recordPaneEdit(focus.bufferId, it) }
        if (hasFocus) {
            offset?.let { noteEditorSession.reportPaneCursorPlacement(focus.bufferId, it) }
            noteEditorSession.paneFocus = focus
        } else if (noteEditorSession.paneFocus === focus) {
            noteEditorSession.paneFocus = null
        }
    }

    // A block button of the toolbar with the focus in the pane: what it writes on an empty line goes
    // after the block that has the focus, with the blank lines around it, as the pane's + does
    private fun insertAfterBlock(bufferId: Long, block: NoteePaneBlock?, write: (TextAndSelection) -> TextAndSelection) {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId) return
        when {
            // The paragraph below the last block, not written yet: after the last part of the note
            block == null -> {
                val last = parseNoteeBlocks(text).lastOrNull { it !is NoteeBlock.Blank }
                if (last != null) insertAfterPart(bufferId, last.start, write) else writeOnAnEmptyLine(bufferId, text, text.length, write)
            }
            // A paragraph a key opened is an empty line of the note: the block goes on it, as the
            // toolbar writes on an empty line of the editor
            block.text.isEmpty() -> writeOnAnEmptyLine(bufferId, text, block.start, write)
            currentBlockOf(text, block, owned = null) != null -> insertAfterPart(bufferId, block.start, write)
        }
    }

    private fun nonLastParagraphLineEnd(text: String, blockStart: Int, current: String, line: Int): Int? {
        var end = blockStart
        var seen = 0
        while (end < blockStart + current.length) {
            if (text[end] == '\n') {
                if (seen == line) break
                seen++
            }
            end++
        }
        if (end >= blockStart + current.trimEnd('\n', '\r').length) return null
        return if (end > blockStart && text[end - 1] == '\r') end - 1 else end
    }

    private fun captureInsertionTargetForBlock(
        bufferId: Long,
        block: NoteePaneBlock?,
        line: Int,
        canSplitAtLine: Boolean,
    ): PaneInsertionTarget? {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId || isNoteeOfANewerVersion(text)) return null
        return when {
            block == null -> {
                if (isANoteWithNoBlock(text)) PaneInsertionTarget.EmptyNote(bufferId, text)
                else {
                    val last = parseNoteeBlocks(text).lastOrNull { it !is NoteeBlock.Blank }
                        ?: return PaneInsertionTarget.EmptyNote(bufferId, text)
                    PaneInsertionTarget.Block(bufferId, text, last.start until last.end)
                }
            }
            block.text.isEmpty() -> {
                if (isANoteWithNoBlock(text)) PaneInsertionTarget.EmptyNote(bufferId, text)
                else if (block.start in noteeFirstLineStart(text)..text.length &&
                    isNoteeLineStart(text, block.start) &&
                    isNoteeLineEnd(text, block.start)
                ) {
                    PaneInsertionTarget.EmptyLine(bufferId, text, block.start)
                } else null
            }
            else -> {
                val current = currentBlockOf(text, block, owned = null) ?: return null
                val part = noteeBlockAt(parseNoteeBlocks(text), block.start) ?: return null
                if (canSplitAtLine && part is NoteeBlock.Paragraph) {
                    val lineEnd = nonLastParagraphLineEnd(text, block.start, current, line)
                    if (lineEnd != null) return PaneInsertionTarget.AfterLine(bufferId, text, lineEnd)
                }
                PaneInsertionTarget.Block(bufferId, text, part.start until part.end)
            }
        }
    }

    private fun captureInsertionTargetForPart(bufferId: Long, start: Int): PaneInsertionTarget? {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId || isNoteeOfANewerVersion(text)) return null
        val part = noteeBlockAt(parseNoteeBlocks(text), start) ?: return null
        return PaneInsertionTarget.Block(bufferId, text, part.start until part.end)
    }

    // Files pasted with the caret on a line of a paragraph that is not its last: a block of their own
    // right under that line, as one step of Annuler. False when the note no longer holds the
    // paragraph there, or the caret is on its last line, which insertAfterBlock writes after
    private fun insertAfterLine(bufferId: Long, block: NoteePaneBlock, line: Int, asBlock: (TextAndSelection, Int) -> TextAndSelection): Boolean {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId || isNoteeOfANewerVersion(text)) return false
        val current = currentBlockOf(text, block, owned = null) ?: return false
        if (noteeBlockAt(parseNoteeBlocks(text), block.start) !is NoteeBlock.Paragraph) return false
        val lineEnd = nonLastParagraphLineEnd(text, block.start, current, line) ?: return false
        noteEditorSession.edit(bufferId) { value ->
            if (value.text != text) value else asBlock(TextAndSelection(text, TextRange(lineEnd)), lineEnd).let { TextFieldValue(it.text, it.selection) }
        }
        return true
    }

    // What a toolbar function writes with the caret on the empty line at at, as one step of Annuler,
    // if the note is still text and that line is still empty
    private fun writeOnAnEmptyLine(bufferId: Long, text: String, at: Int, write: (TextAndSelection) -> TextAndSelection) {
        if (at > text.length || !isNoteeLineStart(text, at) || !isNoteeLineEnd(text, at)) return
        noteEditorSession.edit(bufferId) { value ->
            if (value.text != text) value else write(TextAndSelection(text, TextRange(at))).let { TextFieldValue(it.text, it.selection) }
        }
    }

    // The same after the part that starts there, the outermost one: a list for one of its items, a
    // section for its title. A table's cells write ahead of the parse, so only its start is known
    private fun insertAfterPart(bufferId: Long, start: Int, write: (TextAndSelection) -> TextAndSelection) {
        val state = noteEditorSession.editorStateFlow.value
        val text = state.textFieldValue.text
        if (state.bufferId != bufferId) return
        val part = noteeBlockAt(parseNoteeBlocks(text), start) ?: return
        noteEditorSession.writePaneInsert(PanePlace(bufferId, text, part.start until part.end), write)
    }

    // Writes one change of the note made from a block as the pane saw it, as one step of Annuler.
    // change gets the note and the block as it holds it, and gives the edit in the note's offsets, or
    // null. Nothing is written when the note no longer holds that block there, or is too new
    private fun writeAtBlock(bufferId: Long, block: NoteePaneBlock, change: (note: String, current: String) -> NoteeEdit?): Long? {
        var didWrite = false
        val version = noteEditorSession.editAndGetTextVersion(bufferId) { value ->
            val current = currentBlockOf(value.text, block, owned = null)
            val edit = current?.let { change(value.text, it) }
            if (edit == null) {
                didWrite = false
                value
            } else {
                didWrite = true
                value.replaceKeepingSelection(edit.start, edit.end, edit.text)
            }
        }
        return if (didWrite) version else null
    }

    // An empty paragraph opened by a key at an empty line of the note: it keeps a key of its own, and
    // takes the focus once the pane reads the note. note is the note before edit, which opens it:
    // under the last block, the keys are typing at the end of the note
    private fun openParagraph(bufferId: Long, key: String, at: Int, note: String, edit: NoteeEdit) {
        pinnedParagraph = PinnedParagraph(key, at, "")
        pendingFocus = PendingFocus(key, NoteeFocusRequest(0))
        if (at >= noteeEndBlankStart(note.replaceRange(edit.start, edit.end, edit.text))) typingAtTheEnd(bufferId, note, until = at, keys = listOf(key))
    }

    private fun newParagraphKey(bufferId: Long) = "$bufferId:paragraph-new:${newParagraphs++}"

    // Enter on an empty line writes one more under it, and the caret goes down onto it; Backspace
    // takes it out, and the caret goes to the end of the text above, when there is one (4.2). A line
    // that holds text by now is a paragraph, whose keys are text. Under the last block of the note,
    // where empty lines push nothing, the lines these keys write show while the caret is on them
    private fun emptyLineKeys(bufferId: Long, self: String, below: String, above: String?): NoteeShownKeys = keys@{ key, block, _, shown, _ ->
        if (block == null || block.text.isNotEmpty() || shown.isNotEmpty()) return@keys false
        when (key) {
            NoteeShownKey.Enter -> writeOnAnEmptyLine(bufferId, block.start) { note ->
                pendingFocus = PendingFocus(below, NoteeFocusRequest(0))
                noteeEmptyLineAdded(note, block.start).also { edit ->
                    if (block.start >= noteeEndBlankStart(note)) typingAtTheEnd(bufferId, note, until = block.start + edit.text.length, keys = listOf(self, below))
                }
            }
            NoteeShownKey.BackspaceAtStart -> writeOnAnEmptyLine(bufferId, block.start) { note ->
                noteeEmptyLineRemoved(note, block.start)?.also { edit ->
                    if (above != null) pendingFocus = PendingFocus(above, NoteeFocusRequest(Int.MAX_VALUE))
                    if (above != null && note.replaceRange(edit.start, edit.end, edit.text).isEmpty()) {
                        pinnedParagraph = PinnedParagraph(above, 0, "")
                    }
                    // Up onto the line above, which is still being typed when it is one of those lines
                    val typing = endTyping?.takeIf { it.bufferId == bufferId && block.start >= noteeEndBlankStart(note) }
                    if (typing != null) endTyping = typing.copy(until = edit.start, keys = if (above != null && above in endLineKeys) typing.keys + above else typing.keys)
                }
            }
            else -> return@keys false
        }
        true
    }

    // ---- TYPING AT THE END OF THE NOTE (docs/design/pane-enter.md) ----

    // Keys of the pane typing under the last block of the note, where empty lines push nothing (4.2):
    // the lines they write show while the caret is on them, down to the caret's, as they will once a
    // text is typed under them. Once the caret has left them, the note ends again with the blank
    // lines it ended with before these keys, as the editor or a sync left them: what the keys typed
    // stays, and the steps of Annuler that only wrote those lines go with them
    private data class EndTyping(
        val bufferId: Long,
        // The blank lines the note ended with before these keys
        val tailBefore: String,
        // How many steps Annuler had before them
        val stepsBefore: Int,
        // The texts of the pane they typed in, or sent the caret to
        val keys: Set<String>,
        // Where the line the caret was sent down to starts, the lowest that shows
        val until: Int,
    )

    @Volatile
    private var endTyping: EndTyping? = null

    // The keys of the empty lines the newest build of the open note shows there
    @Volatile
    private var endLineKeys: Set<String> = emptySet()

    // The key of the text of the pane that has the focus, or null
    private var paneFocusedKey: String? = null

    // A key of the pane wrote under the last block of the note, before as it was: the caret goes to
    // the line that starts at until, and the texts keys belong to these keys
    private fun typingAtTheEnd(bufferId: Long, before: String, until: Int, keys: Collection<String>) {
        val typing = endTyping?.takeIf { it.bufferId == bufferId }
        endTyping = typing?.copy(until = until, keys = typing.keys + keys) ?: EndTyping(
            bufferId = bufferId,
            tailBefore = noteeEndBlankLines(before),
            stepsBefore = noteEditorSession.editorStateFlow.value.undoHistory.undoSteps.size,
            keys = keys.toSet(),
            until = until,
        )
    }

    // A paragraph of the pane wrote, the note before as it was: a line end typed at the end of the
    // last one, or of one opened below it, writes a line the note's end shows nothing of. The
    // paragraph shows it while it has the caret
    private fun typedAtTheEnd(bufferId: Long, key: String, before: NoteEditorState) {
        val typing = endTyping
        if (typing != null && typing.bufferId == bufferId) {
            if (key !in typing.keys && key in endLineKeys) endTyping = typing.copy(keys = typing.keys + key)
            return
        }
        val now = noteEditorSession.editorStateFlow.value
        if (before.bufferId != bufferId || now.bufferId != bufferId) return
        val tailBefore = noteeEndBlankLines(before.textFieldValue.text)
        if (noteeLineEndCount(noteeEndBlankLines(now.textFieldValue.text)) <= noteeLineEndCount(tailBefore)) return
        endTyping = EndTyping(bufferId, tailBefore, before.undoHistory.undoSteps.size, setOf(key), until = -1)
    }

    // A text of the pane took the focus or lost it. Once the caret has left what the keys typed at
    // the end of the note, as the focus settles, the note ends as it did before them
    private fun paneFocusChanged(key: String, hasFocus: Boolean) {
        if (hasFocus) paneFocusedKey = key
        else if (paneFocusedKey == key) paneFocusedKey = null
        if (!hasFocus && endTyping != null) viewModelScope.launch(Dispatchers.Main) { leaveTheEndIfLeft() }
    }

    private fun leaveTheEndIfLeft() {
        val typing = endTyping ?: return
        fun isThere(key: String?) = key != null && (key in typing.keys || key in endLineKeys)
        if (isThere(paneFocusedKey) || isThere(pendingFocus?.key)) return
        endTyping = null
        paragraphPinChanges.update { it + 1 }
    }

    // One change of the note made from the empty line at at, as one step of Annuler, if that line is
    // still empty and the note not of a newer version
    private fun writeOnAnEmptyLine(bufferId: Long, at: Int, change: (note: String) -> NoteeEdit?) {
        noteEditorSession.edit(bufferId) { value ->
            val edit = if (isNoteeOfANewerVersion(value.text) || !isNoteeEmptyLineAt(value.text, at)) null else change(value.text)
            if (edit == null) value else value.replaceKeepingSelection(edit.start, edit.end, edit.text)
        }
    }

    // Enter at the start of a block's title moves the block down a line, and Backspace there takes
    // the empty line above it out
    private fun moveBlockWithEmptyLineAbove(
        bufferId: Long,
        key: NoteeShownKey,
        block: NoteePaneBlock,
        caret: Int,
        shown: String,
        wrote: (NoteePaneBlock) -> Unit,
    ): Boolean = when {
        key == NoteeShownKey.Enter && caret == 0 && shown.isNotEmpty() -> {
            var writtenBlockStart: Int? = null
            var writtenBlockText: String? = null
            val committedVersion = writeAtBlock(bufferId, block) { note, current ->
                noteeEmptyLineBefore(note, block.start).also { edit ->
                    writtenBlockStart = block.start + edit.text.length
                    writtenBlockText = current
                }
            }
            val nextStart = writtenBlockStart
            val nextText = writtenBlockText
            if (committedVersion != null && nextStart != null && nextText != null) {
                wrote(NoteePaneBlock(nextStart, nextText, noteEditorSession.currentRemoteRevision(), committedVersion))
            }
            true
        }
        key == NoteeShownKey.BackspaceAtStart -> {
            val note = noteEditorSession.editorStateFlow.value.textFieldValue.text
            if (currentBlockOf(note, block, owned = null) == null || noteeEmptyLineBeforeRemoved(note, block.start) == null) false
            else {
                var writtenBlockStart: Int? = null
                var writtenBlockText: String? = null
                val committedVersion = writeAtBlock(bufferId, block) { now, current ->
                    noteeEmptyLineBeforeRemoved(now, block.start)?.also { edit ->
                        writtenBlockStart = block.start - (edit.end - edit.start)
                        writtenBlockText = current
                    }
                }
                val nextStart = writtenBlockStart
                val nextText = writtenBlockText
                if (committedVersion != null && nextStart != null && nextText != null) {
                    wrote(NoteePaneBlock(nextStart, nextText, noteEditorSession.currentRemoteRevision(), committedVersion))
                }
                true
            }
        }
        else -> false
    }

    // Enter at the start of a title moves it down a line; elsewhere in a title it ends it: a new
    // paragraph under it, a blank line between them
    private fun titleKeys(bufferId: Long): NoteeShownKeys = keys@{ key, block, caret, shown, wrote ->
        if (block != null && moveBlockWithEmptyLineAbove(bufferId, key, block, caret, shown, wrote)) return@keys true
        if (key != NoteeShownKey.Enter) return@keys false
        if (block == null) return@keys true
        val paragraph = newParagraphKey(bufferId)
        writeAtBlock(bufferId, block) { note, current ->
            val (edit, at) = noteeParagraphAfter(note, block.start + current.length)
            openParagraph(bufferId, paragraph, at, note, edit)
            edit
        }
        true
    }

    private fun detailsTitleKeys(bufferId: Long): NoteeShownKeys = keys@{ key, block, caret, shown, wrote ->
        if (block != null && moveBlockWithEmptyLineAbove(bufferId, key, block, caret, shown, wrote)) return@keys true
        key == NoteeShownKey.Enter
    }

    // Enter on an empty last line of a quote, or of a callout's lines, takes the line out and ends the
    // quote with a new paragraph. Any other Enter writes a new > line, as typed text does
    private fun quoteKeys(bufferId: Long, kind: NoteePaneText): NoteeShownKeys = keys@{ key, block, caret, shown, wrote ->
        if (key == NoteeShownKey.EnterRefused) return@keys lineAfterKeys(bufferId)(key, block, caret, shown, wrote)
        val isOnAnEmptyLastLine = caret == shown.length && (shown.isEmpty() || shown.last() == '\n' || shown.last() == '\r')
        if (key != NoteeShownKey.Enter || block == null || !isOnAnEmptyLastLine) return@keys false
        val paragraph = newParagraphKey(bufferId)
        writeAtBlock(bufferId, block) { note, current ->
            val last = kind.linesOf(current)?.ranges?.last() ?: return@writeAtBlock null
            var lineStart = last.start
            while (lineStart > 0 && current[lineStart - 1] != '\n' && current[lineStart - 1] != '\r') lineStart--
            val (edit, at) = noteeParagraphInPlaceOf(note, block.start + lineStart, block.start + current.length)
            openParagraph(bufferId, paragraph, at, note, edit)
            edit
        }
        true
    }

    // Enter at the start of a callout's title moves the callout down a line; elsewhere in a callout's
    // title it opens a new first line of its text, which takes the focus
    private fun calloutTitleKeys(bufferId: Long, bodyKey: String): NoteeShownKeys = keys@{ key, block, caret, shown, wrote ->
        if (block != null && moveBlockWithEmptyLineAbove(bufferId, key, block, caret, shown, wrote)) return@keys true
        if (key != NoteeShownKey.Enter) return@keys false
        if (block == null) return@keys true
        val bodyLines = NoteePaneText.CalloutBody.linesOf(block.text)
        val firstBodyRange = bodyLines?.ranges?.firstOrNull()
        if (firstBodyRange != null && firstBodyRange.start == firstBodyRange.end) {
            pendingFocus = PendingFocus(bodyKey, NoteeFocusRequest(0))
            paragraphPinChanges.update { it + 1 }
            return@keys true
        }
        writeAtBlock(bufferId, block) { note, current ->
            var lineEnd = 0
            while (!isNoteeLineEnd(current, lineEnd)) lineEnd++
            pendingFocus = PendingFocus(bodyKey, NoteeFocusRequest(0))
            NoteeEdit(block.start + lineEnd, block.start + lineEnd, noteeLineEndOf(note) + "> ")
        }
        true
    }

    // The keys of the item at index of a list: Enter at the start of its text writes an empty item
    // above it so that the whole line follows down; elsewhere it writes a new item under it; on an
    // empty item it leaves one level, as Shift+Tab, or on an item of the first level ends the list;
    // Backspace at the start of an empty item takes its line out; Tab and Shift+Tab indent it. The
    // focus goes to the new item, stays on the one lifted or moved down, or goes to the one above or
    // the paragraph that ends the list
    private fun itemKeys(bufferId: Long, listKey: String, index: Int): NoteeShownKeys = keys@{ key, block, caret, shown, wrote ->
        if (block == null) return@keys key != NoteeShownKey.BackspaceAtStart
        val isEmpty = isNoteeItemEmpty(block.text, index)
        // The item keeps the focus, and its field the list as written
        fun indent(isDeeper: Boolean) = writeItemIndent(bufferId, block, index, isDeeper)?.also { written ->
            wrote(NoteePaneBlock(block.start, written, noteEditorSession.currentRemoteRevision(), noteEditorSession.currentTextVersion()))
        }
        when (key) {
            NoteeShownKey.Tab, NoteeShownKey.ShiftTab -> indent(isDeeper = key == NoteeShownKey.Tab)
            NoteeShownKey.Enter -> if (isEmpty) {
                val isNested = (noteeListOf(block.text)?.items?.getOrNull(index)?.level ?: 0) > 0
                if (!isNested || indent(isDeeper = false) == null) endListAt(bufferId, block, index)
            } else if (caret == 0) writeAtBlock(bufferId, block) { note, current ->
                val edit = noteeItemAddedBefore(current, index, noteeLineEndOf(note)) ?: return@writeAtBlock null
                pendingFocus = PendingFocus("$listKey#${index + 1}", NoteeFocusRequest(0))
                NoteeEdit(block.start + edit.start, block.start + edit.end, edit.text)
            } else writeAtBlock(bufferId, block) { note, current ->
                val (edit, _) = noteeItemAddedAfter(current, index, noteeLineEndOf(note)) ?: return@writeAtBlock null
                pendingFocus = PendingFocus("$listKey#${index + 1}", NoteeFocusRequest(0))
                NoteeEdit(block.start + edit.start, block.start + edit.end, edit.text)
            }
            NoteeShownKey.BackspaceAtStart -> when {
                // An item with text joins the one above, the caret where the two meet; the first one,
                // and one that cannot join, leave the key to the pane, which sends the caret up
                !isEmpty -> {
                    if (noteeItemJoinedToTheOneAbove(block.text, index) == null) return@keys false
                    writeAtBlock(bufferId, block) { _, current ->
                        val edit = noteeItemJoinedToTheOneAbove(current, index) ?: return@writeAtBlock null
                        pendingFocus = PendingFocus("$listKey#${index - 1}", NoteeFocusRequest(shown.length, fromEnd = true))
                        NoteeEdit(block.start + edit.start, block.start + edit.end, edit.text)
                    }
                }
                index == 0 -> endListAt(bufferId, block, index)
                else -> writeAtBlock(bufferId, block) { _, current ->
                    val edit = noteeItemRemoved(current, index) ?: return@writeAtBlock null
                    pendingFocus = PendingFocus("$listKey#${index - 1}", NoteeFocusRequest(Int.MAX_VALUE))
                    NoteeEdit(block.start + edit.start, block.start + edit.end, edit.text)
                }
            }
            // Enter has a rule of its own in an item: it never reaches its text
            NoteeShownKey.EnterRefused -> return@keys false
        }
        true
    }

    private fun paragraphSegmentEditing(
        bufferId: Long,
        itemKey: String,
        owner: String,
        segmentIndex: Int,
        block: NoteePaneBlock,
        shown: NoteeShownValues,
        colors: NoteeColors,
        calls: PaneCalls,
    ): NoteeShownEditing {
        val kind = NoteePaneText.ParagraphSegment(segmentIndex)
        val styled: (String) -> AnnotatedString = { source -> noteeEditableText(source, shown::of, colors) }
        val base = paneTextEditing(
            bufferId = bufferId,
            key = itemKey,
            kind = kind,
            block = block,
            shown = shown,
            styled = styled,
            calls = calls,
            owner = owner,
            onKey = paragraphSegmentKeys(bufferId, segmentIndex, shown),
        )
        val segToolbar = base.toolbar?.let { tb ->
            tb.copy(
                format = calls.of5(owner, "$itemKey/seg-format") { expected, shownText, selection, writesText, function ->
                    itemsKept.touched(owner)
                    tb.format(expected, shownText, selection, writesText, function).also { res ->
                        if (res is NoteeShownWritten.Written) {
                            pinnedParagraph = PinnedParagraph(owner, res.block.start, res.block.text, res.block.revision)
                        }
                    }
                },
                pasteRaw = calls.of4(owner, "$itemKey/seg-paste") { expected, shownText, selection, rawSource ->
                    itemsKept.touched(owner)
                    tb.pasteRaw(expected, shownText, selection, rawSource).also { res ->
                        if (res is NoteeShownWritten.Written) {
                            pinnedParagraph = PinnedParagraph(owner, res.block.start, res.block.text, res.block.revision)
                        }
                    }
                },
                insertAfter = calls.of2(owner, "$itemKey/seg-insert-after") { expected, function ->
                    val state = noteEditorSession.editorStateFlow.value
                    val note = state.textFieldValue.text
                    val segEnd = if (expected != null && state.bufferId == bufferId && currentBlockOf(note, expected, owned = null) != null) {
                        kind.linesOf(expected.text)?.ranges?.lastOrNull()?.end?.let { expected.start + it }
                    } else null
                    if (expected != null && segEnd != null && segEnd < expected.start + expected.text.trimEnd('\n', '\r').length) {
                        val (written, sel) = paneBlockOf(note, expected.start..(expected.start + expected.text.length - 1), function) ?: return@of2
                        val (edit, start) = noteeBlockInsertAfterLineEdit(note, segEnd, written) ?: return@of2
                        noteEditorSession.edit(bufferId, EditKind.Step) { value ->
                            if (value.text != note) value
                            else TextFieldValue(
                                note.withNoteeEdits(listOf(edit)),
                                TextRange(start + sel.start, start + sel.end),
                            )
                        }
                    } else {
                        tb.insertAfter(expected, function)
                    }
                },
                captureInsertionTarget = calls.of2(owner, "$itemKey/seg-capture-insert") { expected, line ->
                    val state = noteEditorSession.editorStateFlow.value
                    val note = state.textFieldValue.text
                    if (expected != null && state.bufferId == bufferId && !isNoteeOfANewerVersion(note) && currentBlockOf(note, expected, owned = null) != null) {
                        val ranges = kind.linesOf(expected.text)?.ranges
                        val targetRange = ranges?.getOrNull(line) ?: ranges?.lastOrNull()
                        val lineEnd = targetRange?.end?.let { expected.start + it }
                        if (lineEnd != null && lineEnd < expected.start + expected.text.trimEnd('\n', '\r').length) {
                            return@of2 PaneInsertionTarget.AfterLine(bufferId, note, lineEnd)
                        }
                    }
                    tb.captureInsertionTarget?.invoke(expected, line)
                },
            )
        }
        return base.copy(
            toolbar = segToolbar,
            write = calls.of7(owner, "$itemKey/seg-write") { expected, baseText, baseShown, from, to, typed, burst ->
                itemsKept.touched(owner)
                val res = paneTextWriter.write(bufferId, kind, expected, baseText, baseShown, from, to, typed, burst, shown::of, styled)
                if (res is NoteeShownWritten.Written) {
                    pinnedParagraph = PinnedParagraph(owner, res.block.start, res.block.text, res.block.revision)
                } else if (res == NoteeShownWritten.Refused && expected != null && typed.isEmpty() && from < to) {
                    if (from == 0 && to == baseShown.length) {
                        val paragraph = newParagraphKey(bufferId)
                        var removed = false
                        writeAtBlock(bufferId, expected) { note, current ->
                            val ranges = kind.linesOf(current)?.ranges ?: return@writeAtBlock null
                            val segStart = expected.start + ranges.first().start
                            val segEnd = expected.start + ranges.last().end
                            val (edit, at) = noteeParagraphInPlaceOf(note, segStart, segEnd)
                            openParagraph(bufferId, paragraph, at, note, edit)
                            removed = true
                            edit
                        }
                        if (removed) return@of7 NoteeShownWritten.Written(expected, AnnotatedString(""), caret = 0)
                    } else {
                        // Deleting the last char of one line inside a multi-line ParagraphSegment
                        var edited = false
                        writeAtBlock(bufferId, expected) { note, current ->
                            val ranges = kind.linesOf(current)?.ranges ?: return@writeAtBlock null
                            val segStart = expected.start + ranges.first().start
                            val segEnd = expected.start + ranges.last().end
                            val segText = current.substring(ranges.first().start, ranges.last().end)
                            val edit = noteeSourceEditOf(segText, from, to, "", shown::of, keepsKind = { true }) ?: return@writeAtBlock null
                            val newSeg = segText.replaceRange(edit.start, edit.end, edit.text)
                            val candidate = note.replaceRange(segStart, segEnd, newSeg)
                            val valid = noteeKeepsItsBlocks(
                                parseNoteeBlocks(note),
                                parseNoteeBlocks(candidate),
                                expected.start,
                                expected.start + current.length,
                                expected.start + current.length - (segEnd - segStart) + newSeg.length,
                            )
                            if (!valid) return@writeAtBlock null
                            pinnedParagraph = null
                            selectionCaretToFocus = SelectionCaretToFocus(candidate, segStart + edit.start, null)
                            edited = true
                            NoteeEdit(segStart, segEnd, newSeg)
                        }
                        if (edited) return@of7 NoteeShownWritten.Stale
                    }
                }
                res
            },
            onFocusChange = calls.of2(owner, "$itemKey/seg-focus") { hasFocus, lines ->
                if (hasFocus) {
                    if (pendingFocus?.key == itemKey) pendingFocus = null
                    if (lines != null) {
                        pinnedParagraph = PinnedParagraph(owner, lines.start, lines.text, lines.revision)
                    }
                } else if (pinnedParagraph?.key == owner && paneFocusedKey == itemKey) {
                    pinnedParagraph = null
                    paragraphPinChanges.update { it + 1 }
                }
                paneFocusChanged(itemKey, hasFocus)
            },
        )
    }

    private fun paragraphSegmentKeys(bufferId: Long, segmentIndex: Int, shownValues: NoteeShownValues): NoteeShownKeys = keys@{ key, block, caret, shown, _ ->
        if (block == null || block.text.isEmpty()) return@keys false
        val kind = NoteePaneText.ParagraphSegment(segmentIndex)
        if (key == NoteeShownKey.BackspaceAtStart && segmentIndex == 0) {
            val note = noteEditorSession.editorStateFlow.value.textFieldValue.text
            val ranges = kind.linesOf(block.text)?.ranges ?: return@keys false
            if (ranges.first().start != 0 || currentBlockOf(note, block, owned = null) == null) return@keys false
            val joinAbove = noteeParagraphJoinedToTheOneAbove(note, block.start) ?: return@keys false
            val joinedText = note.replaceRange(joinAbove.first.start, joinAbove.first.end, joinAbove.first.text)
            writeAtBlock(bufferId, block) { _, _ ->
                pinnedParagraph = null
                selectionCaretToFocus = SelectionCaretToFocus(joinedText, joinAbove.second, null)
                joinAbove.first
            }
            return@keys true
        }
        if (key != NoteeShownKey.EnterRefused) return@keys false
        when {
            caret <= 0 -> {
                var handled = false
                writeAtBlock(bufferId, block) { note, current ->
                    val ranges = kind.linesOf(current)?.ranges ?: return@writeAtBlock null
                    val nl = noteeLineEndOf(note)
                    val edit = if (ranges.first().start == 0) {
                        noteeEmptyLineBefore(note, block.start)
                    } else {
                        val at = block.start + ranges.first().start
                        NoteeEdit(at, at, nl)
                    }
                    val candidate = note.replaceRange(edit.start, edit.end, edit.text)
                    val nextCaret = if (ranges.first().start == 0) block.start + edit.text.length else block.start + ranges.first().start + nl.length
                    pinnedParagraph = null
                    selectionCaretToFocus = SelectionCaretToFocus(candidate, nextCaret, null)
                    handled = true
                    edit
                }
                handled
            }
            caret < shown.length -> {
                var handled = false
                writeAtBlock(bufferId, block) { note, current ->
                    val srcAt = noteeSourceOffsetOf(block.start, current, kind, caret, shownValues::of) ?: return@writeAtBlock null
                    val nl = noteeLineEndOf(note)
                    val edit = NoteeEdit(srcAt, srcAt, nl)
                    val candidate = note.replaceRange(edit.start, edit.end, edit.text)
                    pinnedParagraph = null
                    selectionCaretToFocus = SelectionCaretToFocus(candidate, srcAt + nl.length, null)
                    handled = true
                    edit
                }
                handled
            }
            else -> {
                val paragraph = newParagraphKey(bufferId)
                var opened = false
                writeAtBlock(bufferId, block) { note, current ->
                    val ranges = kind.linesOf(current)?.ranges ?: return@writeAtBlock null
                    val segEnd = block.start + ranges.last().end
                    val (edit, at) = noteeParagraphAfter(note, segEnd)
                    openParagraph(bufferId, paragraph, at, note, edit)
                    opened = true
                    edit
                }
                opened
            }
        }
    }

    // Enter in a paragraph, or in a quote, where its text can take no line end, which the note would
    // read as something else: a new paragraph under the block takes the focus, as after a title, so
    // that Enter always gives a line to type in
    private fun lineAfterKeys(bufferId: Long, self: String? = null): NoteeShownKeys = keys@{ key, block, _, shown, _ ->
        // Backspace at the start of a paragraph joins it to the paragraph above, the caret where the
        // two meet. The joined paragraph keeps this one's key, so that the focus stays in it
        if (key == NoteeShownKey.BackspaceAtStart && self != null && block != null && block.text.isNotEmpty()) {
            val note = noteEditorSession.editorStateFlow.value.textFieldValue.text
            if (currentBlockOf(note, block, owned = null) == null || noteeParagraphJoinedToTheOneAbove(note, block.start) == null) return@keys false
            writeAtBlock(bufferId, block) { now, current ->
                val (edit, start) = noteeParagraphJoinedToTheOneAbove(now, block.start) ?: return@writeAtBlock null
                pinnedParagraph = PinnedParagraph(self, start, now.substring(start, edit.start) + edit.text + now.substring(edit.end, block.start + current.length))
                pendingFocus = PendingFocus(self, NoteeFocusRequest(shown.length, fromEnd = true))
                edit
            }
            return@keys true
        }
        if (key != NoteeShownKey.EnterRefused || block == null || block.text.isEmpty()) return@keys false
        val paragraph = newParagraphKey(bufferId)
        writeAtBlock(bufferId, block) { note, current ->
            val (edit, at) = noteeParagraphAfter(note, block.start + current.trimEnd('\n', '\r').length)
            openParagraph(bufferId, paragraph, at, note, edit)
            edit
        }
        true
    }

    // The empty item at index becomes an empty paragraph, which ends the list there
    private fun endListAt(bufferId: Long, block: NoteePaneBlock, index: Int) {
        val paragraph = newParagraphKey(bufferId)
        writeAtBlock(bufferId, block) { note, current ->
            val item = noteeListOf(current)?.items?.getOrNull(index) ?: return@writeAtBlock null
            val end = NoteePaneText.ListItem(index).linesOf(current)?.ranges?.last()?.end ?: return@writeAtBlock null
            val (edit, at) = noteeParagraphInPlaceOf(note, block.start + item.start, block.start + end)
            openParagraph(bufferId, paragraph, at, note, edit)
            edit
        }
    }

    private fun writeItemIndent(bufferId: Long, list: NoteePaneBlock, index: Int, isDeeper: Boolean): String? =
        noteEditorSession.writeIntoBlock(bufferId, list) { current -> noteeItemIndented(current, index, isDeeper)?.let(::listOf) }

    // The title's menu: its level rewrites only its # run
    private fun writeTitleLevel(bufferId: Long, line: NoteePaneBlock, level: Int) {
        noteEditorSession.writeIntoBlock(bufferId, line) { current -> noteeTitleLevelEdit(current, level)?.let(::listOf) }
    }

    // The callout's menu: its type rewrites only the word of its marker
    private fun writeCalloutType(bufferId: Long, quote: NoteePaneBlock, type: NoteeCalloutType) {
        noteEditorSession.writeIntoBlock(bufferId, quote) { current -> noteeCalloutTypeEdit(current, type)?.let(::listOf) }
    }

    // Supprimer of a divider or widget: its block goes, one blank line staying between the blocks around it
    private fun writeLineRemoved(bufferId: Long, line: NoteePaneBlock) {
        writeAtBlock(bufferId, line) { note, current -> noteeLineRemoved(note, line.start, line.start + current.length) }
    }

    private fun deleteItem(itemKey: String) {
        if (isOpenNoteReadOnlyStateFlow.value) return
        val built = sourceStarts
        if (isNoteeOfANewerVersion(built.text)) return
        val source = built.starts[itemKey] ?: return
        val paragraph = noteePaneBlockOf(built.text, source.start, source.end)
        if (built.starts.values.count { it == source } > 1) {
            val attachment = findAttachmentByKey(compositionUiState.compositionItemListStateFlow.value, itemKey)
            if (attachment != null) {
                val files = attachment.uiState.files
                if (files.size == 1) {
                    attachment.uiState.onDelete?.invoke(files[0])
                    return
                }
                val places = files.mapNotNull { it.place }
                if (places.isNotEmpty()) {
                    val minLineStart = places.minOf { it.lineStart }
                    val maxLineEnd = places.maxOf { it.lineEnd }
                    writeAtBlock(built.bufferId, paragraph) { note, current ->
                        if (maxLineEnd > current.length) return@writeAtBlock null
                        val start = paragraph.start + minLineStart
                        val end = paragraph.start + maxLineEnd
                        if (minLineStart > 0 && maxLineEnd < current.length) {
                            NoteeEdit(start, end + if (note.startsWith("\r\n", end)) 2 else 1, "")
                        } else {
                            noteeLineRemoved(note, start, end)
                        }
                    }
                    return
                }
            }
        }
        writeLineRemoved(built.bufferId, paragraph)
    }

    private fun loadWebClipAutoResyncNotes(): Set<Long> =
        deviceSettings?.string(KEY_WEBCLIP_AUTO_RESYNC_NOTES)
            ?.split(',')
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.toSet()
            .orEmpty()

    private fun toggleWebClipAutoResync(noteId: Long) {
        val next = webClipAutoResyncNotes.updateAndGet { current ->
            if (noteId in current) current - noteId else current + noteId
        }
        deviceSettings?.setString(
            KEY_WEBCLIP_AUTO_RESYNC_NOTES,
            next.sorted().joinToString(","),
        )
    }

    private fun webClipRefreshKey(noteId: Long?, bufferId: Long, ordinal: Int): String =
        if (noteId != null) "$noteId:$ordinal" else "draft-$bufferId:$ordinal"

    private fun observeWebClipAutoResync() {
        viewModelScope.launch(Dispatchers.Default) {
            noteEditorSession.editorStateFlow
                .map { Triple(it.bufferId, it.noteId, it.textFieldValue.text) }
                .distinctUntilChangedBy { it.first to it.second }
                .collectLatest { (bufferId, noteId, text) ->
                    if (!webClipRefresher.isSupported || noteId == null) return@collectLatest
                    if (isOpenNoteReadOnlyStateFlow.value) return@collectLatest
                    val containers = collectWebClipContainers(parseNoteeBlocks(text))
                    if (containers.isEmpty()) return@collectLatest
                    val autoResyncEnabled = noteId in webClipAutoResyncNotes.value
                    containers.forEachIndexed { ordinal, container ->
                        val meta = parseWebClipMeta(container)
                        if (!isWebUrl(meta.url)) return@forEachIndexed
                        val needsInitialSnapshot = !hasWebClipSnapshot(text, container) && meta.updatedIso == null
                        val initialToken = "$noteId:$ordinal:${meta.url}"
                        val isFirstInitialFetch = if (needsInitialSnapshot) {
                            var added = false
                            autoFetchedInitialWebClips.update { current ->
                                if (initialToken in current) {
                                    added = false
                                    current
                                } else {
                                    added = true
                                    current + initialToken
                                }
                            }
                            added
                        } else {
                            false
                        }
                        val shouldRefresh = autoResyncEnabled || isFirstInitialFetch
                        if (!shouldRefresh) return@forEachIndexed
                        val refreshKey = webClipRefreshKey(noteId, bufferId, ordinal)
                        refreshWebClipSuspend(refreshKey, noteId, container.start, container.end, meta, ordinal)
                    }
                }
        }
    }

    private fun refreshWebClip(
        refreshKey: String,
        noteId: Long?,
        blockStart: Int,
        blockEnd: Int,
        meta: com.melanoxy.noteelus.core.notee.NoteeWebClipMeta,
        blockOrdinal: Int,
    ) {
        if (!webClipRefresher.isSupported) return
        if (refreshKey in webClipsRefreshing.value) return
        viewModelScope.launch {
            refreshWebClipSuspend(refreshKey, noteId, blockStart, blockEnd, meta, blockOrdinal)
        }
    }

    private suspend fun refreshWebClipSuspend(
        refreshKey: String,
        noteId: Long?,
        blockStart: Int,
        blockEnd: Int,
        meta: com.melanoxy.noteelus.core.notee.NoteeWebClipMeta,
        blockOrdinal: Int,
    ) {
        if (!webClipRefresher.isSupported) return
        if (refreshKey in webClipsRefreshing.value) return
        webClipsRefreshing.update { it + refreshKey }
        webClipErrors.update { it - refreshKey }
        try {
            when (val result = webClipRefresher.refresh(noteId, blockStart, blockEnd, meta, blockOrdinal = blockOrdinal)) {
                is WebClipRefreshResult.Success -> webClipErrors.update { it - refreshKey }
                is WebClipRefreshResult.Failure -> webClipErrors.update { it + (refreshKey to result.reason) }
            }
        } finally {
            webClipsRefreshing.update { it - refreshKey }
        }
    }

    private fun findReadyTempAttachment(
        items: List<CompositionItem>,
        targetName: String,
    ): Pair<NoteeAttachmentKind, NoteeAttachedFile>? {
        for (item in items) {
            when (item) {
                is CompositionItem.Attachment -> {
                    val file = item.uiState.files.firstOrNull {
                        it.name == targetName && (
                            it.isTemporary || (
                                it.path.isNotEmpty() &&
                                    item.uiState.kind != NoteeAttachmentKind.OnlineOnly &&
                                    item.uiState.kind != NoteeAttachmentKind.Missing &&
                                    item.uiState.kind != NoteeAttachmentKind.Importing
                                )
                            )
                    }
                    if (file != null) return item.uiState.kind to file
                }
                is CompositionItem.Details -> findReadyTempAttachment(item.items, targetName)?.let { return it }
                is CompositionItem.Frame -> findReadyTempAttachment(item.items, targetName)?.let { return it }
                is CompositionItem.WebClip -> findReadyTempAttachment(item.items, targetName)?.let { return it }
                else -> Unit
            }
        }
        return null
    }

    private fun findAttachmentByKey(items: List<CompositionItem>, key: String): CompositionItem.Attachment? {
        for (item in items) {
            when (item) {
                is CompositionItem.Attachment -> if (item.key == key) return item
                is CompositionItem.Details -> findAttachmentByKey(item.items, key)?.let { return it }
                is CompositionItem.Frame -> findAttachmentByKey(item.items, key)?.let { return it }
                is CompositionItem.WebClip -> findAttachmentByKey(item.items, key)?.let { return it }
                else -> Unit
            }
        }
        return null
    }

    // Supprimer of an attachment: its embed goes, and its line when it is alone on it. Inside a
    // paragraph the line goes with its line end, so that the text around it stays one paragraph.
    // The stored file stays on the device
    private fun writeEmbedRemoved(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile) {
        val place = file.place ?: return
        writeAtBlock(bufferId, paragraph) { note, current ->
            if (place.lineEnd > current.length) return@writeAtBlock null
            val line = current.substring(place.lineStart, place.lineEnd)
            if (noteeEmbedSpansOf(line)?.getOrNull(place.index)?.embed?.dest != file.name) return@writeAtBlock null
            val start = paragraph.start + place.lineStart
            val end = paragraph.start + place.lineEnd
            noteeEmbedRemovedEdit(line, place.index)?.let { NoteeEdit(start + it.start, start + it.end, it.text) } ?: when {
                place.lineStart > 0 && place.lineEnd < current.length ->
                    NoteeEdit(start, end + if (note.startsWith("\r\n", end)) 2 else 1, "")
                else -> noteeLineRemoved(note, start, end)
            }
        }
    }

    // Saves a copy of an attached file through the system save dialog, using its caption as default filename
    private fun saveAttachmentCopy(file: NoteeAttachedFile, noteId: Long?) {
        val saver = fileSaver ?: return
        if (!savingCopyNames.add(file.name)) return
        viewModelScope.launch {
            try {
                val place = noteEditorSession.editorStateFlow.value.place
                if (place != null && noteRepository.isKeychainPlace(place)) {
                    return@launch
                }
                val bytes = withContext(IoDispatcher) { readAttachmentBytesForCopy(file, noteId) }
                if (bytes == null) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                    return@launch
                }
                val ext = file.name.substringAfterLast('.', "").ifBlank { "bin" }
                val base = sanitizedCopyBaseName(file, ext)
                try {
                    if (saver.saveFile(bytes, base, ext)) {
                        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_saved))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    AppDiagnostics.recordError(
                        tag = "attach",
                        event = "save_copy_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(file.name)}",
                        throwable = e,
                    )
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                }
            } finally {
                savingCopyNames.remove(file.name)
            }
        }
    }

    private fun shareAttachmentSystem(file: NoteeAttachedFile, noteId: Long?) {
        val sharer = noteSharer?.takeIf { it.supportsFileShare } ?: return
        if (!sharingSystemAttachmentNames.add(file.name)) return
        viewModelScope.launch {
            try {
                val place = noteEditorSession.editorStateFlow.value.place
                if (place != null && noteRepository.isKeychainPlace(place)) {
                    return@launch
                }
                val bytes = withContext(IoDispatcher) { readAttachmentBytesForCopy(file, noteId) }
                if (bytes == null) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                    return@launch
                }
                val ext = file.name.substringAfterLast('.', "").ifBlank { "bin" }
                val base = sanitizedCopyBaseName(file, ext)
                val displayName = sanitizeEmailFileName("$base.$ext")
                val notEncrypted = noteId != null && vault?.containerOfNote(noteId) != null
                sharer.shareFile(
                    fileName = displayName,
                    mimeType = mimeTypeForFileName(displayName),
                    bytes = bytes,
                )
                if (notEncrypted) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.export_not_encrypted))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppDiagnostics.recordError(
                    tag = "attach",
                    event = "share_system_failed",
                    details = "ext=${AppDiagnostics.safeExtensionOf(file.name)}",
                    throwable = e,
                )
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
            } finally {
                sharingSystemAttachmentNames.remove(file.name)
            }
        }
    }

    private fun emailAttachment(file: NoteeAttachedFile, noteId: Long?) {
        val composer = emailComposer ?: return
        if (!emailingAttachmentNames.add(file.name)) return
        viewModelScope.launch {
            try {
                val place = noteEditorSession.editorStateFlow.value.place
                if (place != null && noteRepository.isKeychainPlace(place)) {
                    return@launch
                }
                val bytes = withContext(IoDispatcher) { readAttachmentBytesForCopy(file, noteId) }
                if (bytes == null) {
                    noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_media_export_failed))
                    return@launch
                }
                val ext = file.name.substringAfterLast('.', "").ifBlank { "bin" }
                val base = sanitizedCopyBaseName(file, ext)
                val displayName = sanitizeEmailFileName("$base.$ext")
                val notEncrypted = noteId != null && vault?.containerOfNote(noteId) != null
                when (composer.compose(
                    EmailDraft(
                        subject = base,
                        attachments = listOf(
                            EmailAttachment(
                                fileName = displayName,
                                mimeType = mimeTypeForFileName(displayName),
                                bytes = bytes,
                            )
                        ),
                    )
                )) {
                    is EmailComposeResult.Opened -> {
                        if (notEncrypted) {
                            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.export_not_encrypted))
                        }
                    }
                    is EmailComposeResult.NoEmailClient -> {
                        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_no_client))
                    }
                    is EmailComposeResult.Failed -> {
                        noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_email_failed))
            } finally {
                emailingAttachmentNames.remove(file.name)
            }
        }
    }

    private fun sendAttachmentToLanPeer(file: NoteeAttachedFile, noteId: Long?, peer: LanPeer) {
        val service = lanDirectTransferService ?: return
        val ext = file.name.substringAfterLast('.', "").ifBlank { "bin" }
        val base = sanitizedCopyBaseName(file, ext)
        val displayName = "$base.$ext"
        service.sendFiles(
            peer = peer,
            files = listOf(
                LanDirectOutgoingFile(displayName = displayName, storedName = file.name) {
                    storedFileSources?.open(file.name, noteId, file.path)
                }
            ),
        )
    }

    // Partager par lien / QR code: the window opens at once, and reads the file while it says so
    private fun shareAttachmentByLink(file: NoteeAttachedFile, noteId: Long?) {
        val webShare = lanWebShare ?: return
        val sources = storedFileSources ?: return
        viewModelScope.launch {
            val place = noteEditorSession.editorStateFlow.value.place
            if (place != null && noteRepository.isKeychainPlace(place)) return@launch
            val ext = file.name.substringAfterLast('.', "").ifBlank { "bin" }
            val displayName = "${sanitizedCopyBaseName(file, ext)}.$ext"
            noteeManager.triggerNoteeDialogBox(NoteeDialogBoxStateItem(wholeContent = { steps ->
                LanWebShareDialog(
                    webShare = webShare,
                    load = {
                        LanWebShareContent(
                            title = null,
                            files = listOfNotNull(lanSharedFileOf(displayName) { sources.open(file.name, noteId, file.path) }),
                            isFromEncrypted = noteId != null && vault?.containerOfNote(noteId) != null,
                        )
                    },
                    onClose = { steps.show(null) },
                )
            }))
        }
    }

    private suspend fun readAttachmentBytesForCopy(file: NoteeAttachedFile, noteId: Long?): ByteArray? {
        if (file.path.isNotEmpty()) {
            if (vault?.isSealedPath(file.path) == true) {
                vault.openPicture(file.path)?.let { return it }
            } else if (fileStorageManager.fileExists(file.path)) {
                fileStorageManager.readFile(file.path)?.let { return it }
            }
        }
        driveSync?.readAttachmentBytesForExport(file.name, noteId)?.let { return it }
        val permPath = "${fileStorageManager.getStoragePath()}/${file.name}"
        if (fileStorageManager.fileExists(permPath)) {
            fileStorageManager.readFile(permPath)?.let { return it }
        }
        if (fileStorageManager.tempFileExists(file.name)) {
            fileStorageManager.readFile("${fileStorageManager.getTempStoragePath()}/${file.name}")?.let { return it }
        }
        if (noteId != null) {
            vault?.containerOfNote(noteId)?.uuid?.let { containerUuid ->
                vault.shownPathOf(containerUuid, file.name)?.let { shown ->
                    vault.openPicture(shown)?.let { return it }
                }
            }
        }
        return null
    }

    private fun sanitizedCopyBaseName(file: NoteeAttachedFile, ext: String): String {
        val candidate = file.alt.trim().let { alt ->
            if (alt.endsWith(".$ext", ignoreCase = true)) alt.dropLast(ext.length + 1) else alt
        }
        val cleaned = buildString(candidate.length) {
            for (ch in candidate) {
                append(if (ch in "/\\:*?\"<>|" || ch.code < 32) '_' else ch)
            }
        }.trim().trim('.')
        return cleaned.ifBlank { file.name.substringBeforeLast('.') }
    }

    // Modifier la légende: a dialog with the caption as it is, which rewrites the alt text only
    private fun openCaptionDialog(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile) {
        val caption = MutableStateFlow(file.alt)
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Pencil,
                dialogTitleResourceId = Res.string.composition_attachment_caption_title,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                onConfirmation = { writeEmbedCaption(bufferId, paragraph, file, caption.value) },
                additionalContent = {
                    NoteeOutlinedTextField(
                        textFieldValueMutableStateFlow = caption,
                        labelResourceId = Res.string.composition_attachment_caption_hint,
                    )
                },
            )
        )
    }

    // Extraire le texte: the text of a picture as the note shows it, turned and cut, in a dialog that
    // inserts or copies it. The picture is only held in memory, a sealed one too
    private fun openImageTextDialog(
        bufferId: Long,
        paragraph: NoteePaneBlock?,
        file: NoteeAttachedFile,
        gallery: List<NoteeAttachedFile>,
        noteId: Long?,
    ) {
        val reader = imageTextReader
        val hasLocalOcr = LocalAiBridge.statusFlow.value.isOcrReady
        val canRead = (reader?.isAvailable == true) || hasLocalOcr
        val state = MutableStateFlow<ImageTextState>(if (canRead) ImageTextState.Reading else ImageTextState.NoReader)
        val preview = MutableStateFlow<ImageBitmap?>(null)
        var cachedPictureBytes: ByteArray? = null
        var readingJob: kotlinx.coroutines.Job? = null
        val isSealed = file.sealedContainerUuid != null || (vault?.isSealedPath(file.path) == true)

        fun startExtract(langHint: String) {
            readingJob?.cancel()
            if (!canRead) return
            state.value = ImageTextState.Reading
            readingJob = viewModelScope.launch {
                state.value = try {
                    val picture = cachedPictureBytes ?: withContext(IoDispatcher) { readAttachmentBytesForCopy(file, noteId) }
                        ?.let { pictureAsShown(it, file) }
                        ?.also { cachedPictureBytes = it }
                    if (picture == null) {
                        ImageTextState.Failed
                    } else {
                        if (preview.value == null) {
                            preview.value = getKoin().getOrNull<MediaEditorEngine>()?.decodeImagePreview(picture, IMAGE_TEXT_PREVIEW_SIDE)?.bitmap
                        }
                        val useLocalAi = langHint != "auto" || reader == null || !reader.isAvailable
                        val text = if (useLocalAi && LocalAiBridge.statusFlow.value.isOcrReady) {
                            LocalAiBridge.service.extractTextFromImage(picture, langHint).getOrNull().orEmpty().trim()
                        } else if (reader != null && reader.isAvailable) {
                            reader.read(picture).trim()
                        } else {
                            ""
                        }
                        vault?.rememberTextOfPicture(file.path, text)
                        ImageTextState.Read(text)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    AppDiagnostics.recordError(
                        tag = "attach",
                        event = "extract_text_failed",
                        details = "ext=${AppDiagnostics.safeExtensionOf(file.name)}",
                        throwable = e,
                    )
                    ImageTextState.Failed
                }
            }
        }
        startExtract("auto")

        // Under the last line of its gallery, whose pictures stay side by side
        val lineEnd = (gallery + file).mapNotNull { it.place?.lineEnd }.maxOrNull()
        val canWrite = paragraph != null && lineEnd != null && !isOpenNoteReadOnlyStateFlow.value
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                wholeContent = { steps ->
                    ImageTextDialog(
                        state = state,
                        preview = preview,
                        vaultState = vault?.state,
                        onInsert = if (canWrite) ({ text -> writeTextUnderPicture(bufferId, paragraph, lineEnd, text) }) else null,
                        onCopied = { text ->
                            viewModelScope.launch { vault?.rememberTextOfPicture(file.path, text) }
                            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_note_copied))
                        },
                        onClose = {
                            readingJob?.cancel()
                            steps.show(null)
                        },
                        isSealedContext = isSealed,
                        onReExtractWithLanguage = if (hasLocalOcr) ({ lang -> startExtract(lang) }) else null,
                    )
                },
            )
        )
    }

    private fun openImageEditorDialog(
        bufferId: Long,
        paragraph: NoteePaneBlock,
        file: NoteeAttachedFile,
        noteId: Long?,
    ) {
        val engine = getKoin().getOrNull<MediaEditorEngine>() ?: return
        val ext = file.name.substringAfterLast('.', "png").lowercase().ifBlank { "png" }
        val cleanAlt = file.alt.replace('/', '_').replace('\\', '_').trim()
        val displayName = if (cleanAlt.isNotEmpty()) "$cleanAlt.$ext" else file.name
        val legend = MutableStateFlow(file.alt)
        val source = MediaEditorSource.ExistingImage(
            path = file.path,
            displayName = displayName,
            loadBytes = {
                withContext(IoDispatcher) { readAttachmentBytesForCopy(file, noteId) }
                    ?.let { pictureAsShown(it, file) }
            },
        )
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                wholeContent = { steps ->
                    MediaEditorDialog(
                        source = source,
                        engine = engine,
                        videoPlayer = null,
                        storage = fileStorageManager,
                        legend = legend,
                        vaultState = vault?.state,
                        onBack = null,
                        onClose = { steps.show(null) },
                        onConfirmImage = { edited ->
                            val isLocked = getKoin().getOrNull<AppLock>()?.state?.value?.isLocked == true
                            val open = noteEditorSession.editorStateFlow.value
                            if (isLocked || open.bufferId != bufferId) {
                                steps.show(null)
                                return@MediaEditorDialog
                            }
                            val editedExt = edited.extension.lowercase().ifBlank { "png" }
                            val noteFiles = getKoin().getOrNull<NoteFiles>()
                            val newStoredName = if (noteFiles != null) {
                                noteFiles.batch(open.noteId, open.place, open.textFieldValue.text, legend.value)
                                    .store(edited.fileName, editedExt, edited.bytes)
                                    .storedName
                            } else {
                                val sealedName = vault?.sealNewFile(open.noteId, edited.fileName, edited.bytes, draftPlace = open.place)
                                if (sealedName != null) {
                                    sealedName
                                } else {
                                    val filePath = fileStorageManager.saveFile(fileName = edited.fileName, data = edited.bytes)
                                    getKoin().getOrNull<DocumentFileRepository>()?.createDocumentFileEntry(
                                        DocumentFileEntity(
                                            filePath = filePath,
                                            fileName = edited.fileName,
                                            fileExtension = editedExt,
                                            fileSize = edited.bytes.size.toLong(),
                                            fileDescription = legend.value,
                                        ),
                                    )
                                    filePath.substringAfterLast('/').substringAfterLast('\\')
                                }
                            }
                            writeEmbedReplaced(bufferId, paragraph, file, newStoredName, legend.value, stripGeometry = true)
                            steps.show(null)
                        },
                        onConfirmVideo = { _, _ -> },
                        confirmLabelRes = Res.string.media_editor_save,
                        requireChangesToConfirm = true,
                    )
                },
            ),
        )
    }

    // The picture with the rot and the crop the note gives it, or its bytes as they are
    private suspend fun pictureAsShown(bytes: ByteArray, file: NoteeAttachedFile): ByteArray {
        val spec = ImageEditSpec(crop = file.look.crop ?: FULL_IMAGE_CROP, rotationDegrees = file.look.rotation)
        if (spec.isIdentity) return bytes
        return getKoin().getOrNull<MediaEditorEngine>()?.applyImageEdit(bytes, file.name, spec)?.bytes ?: bytes
    }

    // Writes a text as it is under the line of a picture, as one step of Annuler. False when the
    // picture is no longer there as seen, or the note is read only: nothing is written
    fun writeTextUnderPicture(bufferId: Long, paragraph: NoteePaneBlock, lineEnd: Int, text: String): Boolean {
        if (text.isBlank() || isOpenNoteReadOnlyStateFlow.value) return false
        val shown = endParagraph?.takeIf { it.bufferId == bufferId }?.shown
        val plain = text.trim()
        val source = noteePlainTextSource(plain, shown?.let { it::of }) ?: plain
        return noteEditorSession.writeIntoResolvedBlockOfNoteWithVersion(bufferId, paragraph) { note, block, current ->
            val lines = block.start until block.start + current.length
            val written = source.replace("\n", noteeLineEndOf(note))
            noteeParagraphsUnderLineEdit(note, lines, block.start + lineEnd, written)
                ?.let { listOf(it.copy(start = it.start - block.start, end = it.end - block.start)) }
        } != null
    }

    private fun openVideoEditorDialog(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile) {
        val engine = getKoin().getOrNull<MediaEditorEngine>() ?: return
        attachments.stop()
        val ext = file.name.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
        val cleanAlt = file.alt.replace('/', '_').replace('\\', '_').trim()
        val displayName = if (cleanAlt.isNotEmpty()) "$cleanAlt.$ext" else file.name
        val legend = MutableStateFlow(file.alt)
        val source = MediaEditorSource.ExistingVideo(
            path = file.path,
            displayName = displayName,
            resolveLocalPath = {
                val activeVault = vault
                if (activeVault != null && activeVault.isSealedPath(file.path)) {
                    activeVault.openedCopyOf(file.path)
                } else {
                    file.path
                }
            },
        )
        noteeManager.triggerNoteeDialogBox(
            NoteeDialogBoxStateItem(
                wholeContent = { steps ->
                    MediaEditorDialog(
                        source = source,
                        engine = engine,
                        videoPlayer = videoPlayer,
                        storage = fileStorageManager,
                        legend = legend,
                        vaultState = vault?.state,
                        onBack = null,
                        onClose = { steps.show(null) },
                        onConfirmVideo = { exportedTempPath, editedName ->
                            val isLocked = getKoin().getOrNull<AppLock>()?.state?.value?.isLocked == true
                            val open = noteEditorSession.editorStateFlow.value
                            if (isLocked || open.bufferId != bufferId) {
                                exportedTempPath?.let { path -> runCatching { fileStorageManager.deleteFile(path) } }
                                steps.show(null)
                                return@MediaEditorDialog
                            }
                            if (exportedTempPath == null) {
                                writeEmbedCaption(bufferId, paragraph, file, legend.value)
                                steps.show(null)
                            } else {
                                try {
                                    val editedExt = editedName.substringAfterLast('.', "mp4").lowercase().ifBlank { "mp4" }
                                    val noteFiles = getKoin().getOrNull<NoteFiles>()
                                    val newStoredName = if (noteFiles != null) {
                                        noteFiles.batch(open.noteId, open.place, open.textFieldValue.text, legend.value)
                                            .storeLocalFile(editedName, editedExt, exportedTempPath)
                                            .storedName
                                    } else {
                                        val bytes = fileStorageManager.readFile(exportedTempPath) ?: ByteArray(0)
                                        val sealedName = vault?.sealNewFile(open.noteId, editedName, bytes, draftPlace = open.place)
                                        if (sealedName != null) {
                                            sealedName
                                        } else {
                                            val filePath = fileStorageManager.saveFile(fileName = editedName, data = bytes)
                                            getKoin().getOrNull<DocumentFileRepository>()?.createDocumentFileEntry(
                                                DocumentFileEntity(
                                                    filePath = filePath,
                                                    fileName = editedName,
                                                    fileExtension = editedExt,
                                                    fileSize = bytes.size.toLong(),
                                                    fileDescription = legend.value,
                                                ),
                                            )
                                            filePath.substringAfterLast('/').substringAfterLast('\\')
                                        }
                                    }
                                    writeEmbedReplaced(bufferId, paragraph, file, newStoredName, legend.value, stripGeometry = true)
                                    steps.show(null)
                                } finally {
                                    runCatching { fileStorageManager.deleteFile(exportedTempPath) }
                                }
                            }
                        },
                        confirmLabelRes = Res.string.media_editor_save,
                        requireChangesToConfirm = true,
                    )
                },
            )
        )
    }

    fun writeEmbedCaption(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile, caption: String) {
        val place = file.place ?: return
        noteEditorSession.writeIntoBlock(bufferId, paragraph) { current ->
            if (place.lineEnd > current.length) return@writeIntoBlock null
            val line = current.substring(place.lineStart, place.lineEnd)
            if (noteeEmbedSpansOf(line)?.getOrNull(place.index)?.embed?.dest != file.name) return@writeIntoBlock null
            noteeEmbedAltEdit(line, place.index, caption)?.let { listOf(NoteeEdit(place.lineStart + it.start, place.lineStart + it.end, it.text)) }
        }
    }

    private fun insertComicImageIntoNote(
        bufferId: Long,
        paragraph: NoteePaneBlock,
        comicFile: NoteeAttachedFile,
        bitmap: androidx.compose.ui.graphics.ImageBitmap,
        normalizedCrop: androidx.compose.ui.geometry.Rect?,
    ) {
        val place = comicFile.place ?: return
        val open = noteEditorSession.editorStateFlow.value
        val baseTitle = comicFile.alt.ifBlank { comicFile.name.substringBeforeLast('.') }
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.Default) {
                encodeComicBitmapToJpeg(bitmap, normalizedCrop = normalizedCrop, quality = 90)
            } ?: return@launch
            val fileName = "${baseTitle.take(40).replace(Regex("[^A-Za-z0-9._-]"), "_")}_panel.jpg"
            val storedName = withContext(IoDispatcher) {
                val sealedName = vault?.sealNewFile(open.noteId, fileName, bytes, draftPlace = open.place)
                if (sealedName != null) {
                    sealedName
                } else {
                    val filePath = fileStorageManager.saveFile(fileName = fileName, data = bytes)
                    getKoin().getOrNull<DocumentFileRepository>()?.createDocumentFileEntry(
                        DocumentFileEntity(
                            filePath = filePath,
                            fileName = fileName,
                            fileExtension = "jpg",
                            fileSize = bytes.size.toLong(),
                            fileDescription = baseTitle,
                        ),
                    )
                    filePath.substringAfterLast('/').substringAfterLast('\\')
                }
            }
            val safeLegend = baseTitle.replace("[", "").replace("]", "")
            val embedLine = "\n![$safeLegend]($storedName)"
            noteEditorSession.writeIntoBlock(bufferId, paragraph) { current ->
                val insertAt = place.lineEnd.coerceIn(0, current.length)
                listOf(NoteeEdit(insertAt, insertAt, embedLine))
            }
        }
    }

    internal fun writeEmbedReplaced(
        bufferId: Long,
        paragraph: NoteePaneBlock,
        file: NoteeAttachedFile,
        newDest: String,
        newAlt: String,
        stripGeometry: Boolean = false,
    ) {
        val place = file.place ?: return
        noteEditorSession.writeIntoBlock(bufferId, paragraph) { current ->
            if (place.lineEnd > current.length) return@writeIntoBlock null
            val line = current.substring(place.lineStart, place.lineEnd)
            if (noteeEmbedSpansOf(line)?.getOrNull(place.index)?.embed?.dest != file.name) return@writeIntoBlock null
            noteeEmbedReplacedEdit(line, place.index, newDest, newAlt, stripPoster = true, stripGeometry = stripGeometry)
                ?.let { listOf(NoteeEdit(place.lineStart + it.start, place.lineStart + it.end, it.text)) }
        }
    }

    // A picture's control: key=value written into its {…}, or the key taken out when value is null,
    // the other keys kept as typed. True when the note was written
    internal fun writePictureKey(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile, key: String, value: String?): Boolean =
        writeIntoEmbed(bufferId, paragraph, file) { current, embedStart ->
            if (value == null) noteePictureKeyRemoval(current, embedStart, key) else noteePictureKeyEdit(current, embedStart, key, value)
        }

    // Réinitialiser: the picture as it was added, its whole {…} gone
    internal fun writePictureReset(bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile): Boolean =
        writeIntoEmbed(bufferId, paragraph, file) { current, embedStart -> noteePictureReset(current, embedStart) }

    // A gallery in a new order, its embeds found again where the pane saw them, in one step of Annuler
    internal fun writePictureOrder(bufferId: Long, paragraph: NoteePaneBlock, files: List<NoteeAttachedFile>, from: Int, to: Int): Boolean =
        noteEditorSession.writeIntoBlock(bufferId, paragraph) { current ->
            val spans = files.map { file ->
                val place = file.place ?: return@writeIntoBlock null
                if (place.lineEnd > current.length) return@writeIntoBlock null
                val span = noteeEmbedSpansOf(current.substring(place.lineStart, place.lineEnd))?.getOrNull(place.index)
                if (span?.embed?.dest != file.name) return@writeIntoBlock null
                (place.lineStart + span.start) to (place.lineStart + span.end)
            }
            noteeGalleryOrderEdits(current, spans, from, to)
        } != null

    // The spans of a gallery's embeds in the note, found again where the pane saw them
    private fun gallerySpansIn(note: String, paragraph: NoteePaneBlock, files: List<NoteeAttachedFile>): List<IntRange>? {
        val current = currentBlockOf(note, paragraph, owned = null) ?: return null
        return files.map { file ->
            val place = file.place ?: return null
            if (place.lineEnd > current.length) return null
            val span = noteeEmbedSpansOf(current.substring(place.lineStart, place.lineEnd))?.getOrNull(place.index) ?: return null
            if (span.embed.dest != file.name) return null
            val start = paragraph.start + place.lineStart
            (start + span.start) until (start + span.end)
        }
    }

    // A change of a gallery, made on the note as it is and written as its one smallest edit, so one
    // step of Annuler. Nothing when the note no longer holds the gallery where the pane saw it
    internal fun writeGallery(gallery: NoteeGalleryPlace, change: (note: String, spans: List<IntRange>) -> String?): Boolean {
        var isWritten = false
        noteEditorSession.edit(gallery.bufferId) { value ->
            val note = value.text
            val edit = gallery.spansIn(note)?.let { change(note, it) }?.let { noteeEditBetween(note, it) }
            isWritten = edit != null
            if (edit == null) value else value.replaceKeepingSelection(edit.start, edit.end, edit.text)
        }
        return isWritten
    }

    // One edit of the embed of the file, found again where the pane saw it, in one step of Annuler
    private fun writeIntoEmbed(
        bufferId: Long, paragraph: NoteePaneBlock, file: NoteeAttachedFile, edit: (current: String, embedStart: Int) -> NoteeEdit?,
    ): Boolean {
        val place = file.place ?: return false
        return noteEditorSession.writeIntoBlock(bufferId, paragraph) { current ->
            if (place.lineEnd > current.length) return@writeIntoBlock null
            val span = noteeEmbedSpansOf(current.substring(place.lineStart, place.lineEnd))?.getOrNull(place.index)
            if (span?.embed?.dest != file.name) return@writeIntoBlock null
            edit(current, place.lineStart + span.start)?.let { listOf(it) }
        } != null
    }

    override fun onCleared() {
        attachments.stop()
        stopListeningToLocks?.invoke()
    }
}

// In characters: no system keeps a longer one
private const val LONGEST_FILE_NAME = 255
private const val IMAGE_TEXT_PREVIEW_SIDE = 1200
private const val KEY_WEBCLIP_AUTO_RESYNC_NOTES = "webclip_auto_resync_notes"

// A part of the note that fails to become an item is shown as an error line, with its text as typed,
// so that it does not take the rest of the rendered pane with it
inline fun compositionItemOrError(key: String, raw: String, build: () -> CompositionItem?): CompositionItem? {
    return try {
        build()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CompositionItem.Error(key = key, raw = raw, reason = Res.string.composition_error_cannot_show)
    }
}

// The reason a card gives for a ::name line that does not read
private fun problemTextOf(problem: NoteeDirectiveProblem): StringResource = when (problem) {
    NoteeDirectiveProblem.UnclosedLabel -> Res.string.composition_error_directive_unclosed_label
    NoteeDirectiveProblem.UnclosedAttributes -> Res.string.composition_error_directive_unclosed_attributes
    NoteeDirectiveProblem.UnclosedQuote -> Res.string.composition_error_directive_unclosed_quote
    NoteeDirectiveProblem.TextAfter -> Res.string.composition_error_directive_text_after
    NoteeDirectiveProblem.NotInAName -> Res.string.composition_error_directive_not_in_a_name
    NoteeDirectiveProblem.NotAName -> Res.string.composition_error_directive_not_a_name
    NoteeDirectiveProblem.NotInAValue -> Res.string.composition_error_directive_not_in_a_value
    NoteeDirectiveProblem.QuotesInsideValue -> Res.string.composition_error_field_quotes_inside_value
    NoteeDirectiveProblem.NoField -> Res.string.composition_error_field_without_value
}

// The last answer of an api: the value it gives, why it gives none when it does not, and the JSON
// text and receive time kept for the cache
internal class NoteeApiAnswer(
    val data: NoteeData?,
    val problem: StringResource?,
    val problemArgs: List<String> = emptyList(),
    val json: String? = null,
    val receivedAt: Long? = null,
)

// An api by its note and its name, in any case
internal fun apiKeyOf(note: String, name: String) = "$note:${name.lowercase()}"

// What the card of an api fence that asks for nothing says
private fun apiCardTextOf(problem: NoteeApiProblem): StringResource = when (problem) {
    NoteeApiProblem.NameExpected -> Res.string.composition_api_card_name_expected
    NoteeApiProblem.GetExpected -> Res.string.composition_api_card_get_expected
    NoteeApiProblem.HttpsOnly -> Res.string.composition_api_card_https_only
    NoteeApiProblem.HeaderExpected -> Res.string.composition_api_card_header_expected
    NoteeApiProblem.ControlInHeader -> Res.string.composition_api_card_control_in_header
    NoteeApiProblem.NoValue -> Res.string.composition_api_card_no_value
    NoteeApiProblem.KeyForAnotherHost -> Res.string.composition_api_card_key_for_another_host
    NoteeApiProblem.KeyMissing -> Res.string.composition_api_card_key_missing
}

// The words the values of a note are shown with, in the language of the device: yes and no, and
// the text of each chip, as « %1$s ? » for #NOM?
data class NoteeValueWords(
    val yes: String,
    val no: String,
    val chips: Map<NoteeFormulaProblem, String>,
    val emptyFormula: String,
)

private fun NoteeBlock.Table.shiftedToLocal(): NoteeBlock.Table {
    val base = start
    if (base == 0) return this
    fun shiftSettings(s: NoteeCellSettings?) = s?.copy(start = s.start - base, end = s.end - base)
    fun shiftCell(c: NoteeTableCell) = c.copy(start = c.start - base, end = c.end - base, settings = shiftSettings(c.settings))
    return copy(
        start = 0,
        end = end - base,
        columns = columns.map { it.copy(header = shiftCell(it.header)) },
        rows = rows.map { row ->
            row.copy(
                start = row.start - base,
                end = row.end - base,
                cells = row.cells.map(::shiftCell),
            )
        },
    )
}

suspend fun noteeValueWords() = NoteeValueWords(
    yes = getString(Res.string.composition_value_yes),
    no = getString(Res.string.composition_value_no),
    chips = NoteeFormulaProblem.entries.mapNotNull { problem -> chipTextOf(problem)?.let { problem to getString(it) } }.toMap(),
    emptyFormula = getString(Res.string.composition_chip_empty_formula),
)

// The words of a chip after its code: none for #CYCLE and #DIV/0, whose code says it all
private fun chipTextOf(problem: NoteeFormulaProblem): StringResource? = when (problem) {
    NoteeFormulaProblem.UnknownName, NoteeFormulaProblem.UnknownFunction -> Res.string.composition_chip_unknown_name
    NoteeFormulaProblem.Cycle, NoteeFormulaProblem.DivisionByZero -> null
    NoteeFormulaProblem.NotANumber -> Res.string.composition_chip_not_a_number
    NoteeFormulaProblem.NotANumberWithAUnit -> Res.string.composition_chip_not_a_number_with_a_unit
    NoteeFormulaProblem.NotYesOrNo -> Res.string.composition_chip_not_yes_or_no
    NoteeFormulaProblem.NotAList -> Res.string.composition_chip_not_a_list
    NoteeFormulaProblem.DecimalComma -> Res.string.composition_chip_decimal_comma
    NoteeFormulaProblem.TooDeep -> Res.string.composition_error_container_too_deep
    NoteeFormulaProblem.NeverClosed -> Res.string.composition_chip_never_closed
    NoteeFormulaProblem.Unreadable -> Res.string.composition_chip_unreadable
    NoteeFormulaProblem.IsANote -> Res.string.composition_chip_is_a_note
    NoteeFormulaProblem.OtherNoteApi -> Res.string.composition_chip_other_note_api
    NoteeFormulaProblem.LinkNotFollowed -> Res.string.composition_chip_link_not_followed
    NoteeFormulaProblem.NoteAbsent -> Res.string.composition_chip_note_absent
    NoteeFormulaProblem.NoteLocked -> Res.string.note_value_locked
}

// The reason a card gives for a ::note line that names no note
private fun linkCardTextOf(problem: NoteeLinkProblem): StringResource = when (problem) {
    NoteeLinkProblem.NoLink -> Res.string.composition_link_card_no_link
    NoteeLinkProblem.UnreadableUuid -> Res.string.composition_link_card_unreadable_uuid
    NoteeLinkProblem.ItselfLinked -> Res.string.composition_link_card_itself
    NoteeLinkProblem.TooMany -> Res.string.composition_link_card_too_many
}

// What the pane reads of a linked note: its row, without what only this device keeps
private data class LinkedRow(val id: Long, val uuid: String, val title: String, val content: String, val updatedMillis: Long, val isTrashed: Boolean)

private fun linkedRowOf(note: NoteEntity) =
    LinkedRow(note.id, note.uuid, note.title, note.content, note.updatedInstant.toEpochMilliseconds(), note.deletedAt != null)

// The rows of these uuids, as one read of them gave: a uuid with no row is a note not on this device
private data class LinkedRows(val uuids: List<String>, val rows: Map<String, LinkedRow>, val locked: Set<String> = emptySet())

// A linked note as it is at one change of it
private data class LinkedKey(val uuid: String, val updatedMillis: Long, val content: String)

// What the values of a note show in the pane: a number as 4.7 says, a text as it is, yes or no, a
// list between [ ] with ; between its items, nothing for empty, or a chip, its code then its words
class NoteeShownValues(val values: NoteeNoteValues, private val words: NoteeValueWords) {

    // A $name or a ${formula} of the text, from its source
    fun of(source: String): NoteeShownValue = shownOf(values.valueOfFormula(source))

    // The names of the note's fields, in its order, whose values a text's menu writes at its caret
    fun fieldNames(): List<String> = values.definedNames().filter { it.kind == NoteeDefinedKind.Field }.map { it.name }

    fun shownOf(value: NoteeData): NoteeShownValue =
        if (value is NoteeData.Error) NoteeShownValue(chipOf(value), isChip = true) else NoteeShownValue(textOf(value), isChip = false)

    // As a cell shows it, a chip in red
    fun styledOf(value: NoteeData): AnnotatedString = shownOf(value).let { if (it.isChip) noteeChipText(it.text) else AnnotatedString(it.text) }

    private fun textOf(value: NoteeData): String = when (value) {
        is NoteeData.Number -> noteeShownNumber(value)
        is NoteeData.Text -> value.text
        is NoteeData.Bool -> if (value.value) words.yes else words.no
        is NoteeData.Items -> value.items.joinToString("; ", "[", "]") { textOf(it) }
        is NoteeData.Record -> "{…}"
        NoteeData.Empty -> ""
        NoteeData.Waiting -> "…"
        is NoteeData.Error -> chipOf(value)
    }

    fun chipOf(error: NoteeData.Error): String {
        val pattern = words.chips[error.problem] ?: return error.problem.code
        val first = error.args.firstOrNull().orEmpty()
        val args = if (error.problem == NoteeFormulaProblem.DecimalComma) listOf(first, first.replace(',', '.'), first.replace(",", ", ")) else error.args
        val text = if (error.problem == NoteeFormulaProblem.Unreadable && first.isEmpty()) words.emptyFormula
        else args.foldIndexed(pattern) { index, text, arg -> text.replace("%${index + 1}\$s", arg) }
        return "${error.problem.code} $text"
    }
}

// The reason a card gives for a ::: line that opens or closes nothing
private fun containerProblemTextOf(problem: NoteeContainerProblem): StringResource = when (problem) {
    NoteeContainerProblem.NeverClosed -> Res.string.composition_error_container_never_closed
    NoteeContainerProblem.TooDeep -> Res.string.composition_error_container_too_deep
    NoteeContainerProblem.NothingToClose -> Res.string.composition_error_container_nothing_to_close
}

// The text of each chip of a graph
private fun chipTextOf(kind: NoteeGraphChipKind): StringResource = when (kind) {
    NoteeGraphChipKind.DecimalComma -> Res.string.composition_graph_chip_decimal_comma
    NoteeGraphChipKind.UnclosedList -> Res.string.composition_graph_chip_unclosed_list
    NoteeGraphChipKind.NotANumber -> Res.string.composition_graph_chip_not_a_number
    NoteeGraphChipKind.ListExpected -> Res.string.composition_graph_chip_list_expected
    NoteeGraphChipKind.Formula, NoteeGraphChipKind.Waiting -> Res.string.composition_graph_chip_formula
    NoteeGraphChipKind.DifferentLengths -> Res.string.composition_graph_chip_different_lengths
    NoteeGraphChipKind.SecondXLine -> Res.string.composition_graph_chip_second_x_line
    NoteeGraphChipKind.OtherLine -> Res.string.composition_graph_chip_other_line
    NoteeGraphChipKind.NoXLine -> Res.string.composition_graph_chip_no_x_line
    NoteeGraphChipKind.NoYLine -> Res.string.composition_graph_chip_no_y_line
    NoteeGraphChipKind.NegativeSlice -> Res.string.composition_graph_chip_negative_slice
    NoteeGraphChipKind.NoSlice -> Res.string.composition_graph_chip_no_slice
}

// Kotlin is no language of its own in prettify: its words are in the one it uses by default
internal val prettifyNameOf = mapOf("kotlin" to "default-code", "kt" to "default-code", "kts" to "default-code")

// The tables of these parts, those inside a container too, in the order their keys count them
private fun tablesOf(blocks: List<NoteeBlock>): List<NoteeBlock.Table> = blocks.flatMap { block ->
    when (block) {
        is NoteeBlock.Table -> listOf(block)
        is NoteeBlock.Container -> tablesOf(block.blocks)
        else -> emptyList()
    }
}

// The table a cell of which has the focus: its key, and its text as last seen or written
private class PinnedTable(val key: String, val text: String)

// The text of an item that Backspace on the empty line under it sends the caret to: a paragraph, an
// empty line, a title, a quote or the last item of a list, when it can be typed in. Null otherwise
private fun caretKeyOf(item: CompositionItem): String? = when (item) {
    is CompositionItem.Text -> item.key.takeIf { item.editing != null }
    is CompositionItem.Title -> item.key.takeIf { item.uiState.editing != null }
    is CompositionItem.Quote -> item.key.takeIf { item.editing != null }
    // A callout's lines, or its title when it has none to type in
    is CompositionItem.Callout -> "${item.key}#body".takeIf { item.textEditing != null } ?: "${item.key}#title".takeIf { item.titleEditing != null }
    is CompositionItem.ItemList -> item.uiState.items.lastIndex.takeIf { it >= 0 && item.uiState.items[it].editing != null }?.let { "${item.key}#$it" }
    else -> null
}
