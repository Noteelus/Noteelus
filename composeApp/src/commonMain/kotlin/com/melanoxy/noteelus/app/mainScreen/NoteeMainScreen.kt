package com.melanoxy.noteelus.app.mainScreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalViewConfiguration
import com.melanoxy.noteelus.feature.capture.data.DesktopCaptureBridge
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.EditKind
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.feature.shell.explorer.LocalExplorerDrag
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.LocalWhiteboardPeekHost
import com.melanoxy.noteelus.feature.pane.items.noteeWhiteboard.WhiteboardPeekHost
import com.melanoxy.noteelus.feature.editor.whiteboard.StandaloneWhiteboardWorkspace
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardPeekNote
import com.melanoxy.noteelus.feature.settings.SettingsScreen
import com.melanoxy.noteelus.core.designsystem.utils.LocalKeptScroll
import com.melanoxy.noteelus.core.common.window.WindowClass
import com.melanoxy.noteelus.core.designsystem.window.LocalWindowClass
import com.melanoxy.noteelus.core.designsystem.components.LeftRightSide
import com.melanoxy.noteelus.feature.editor.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBar
import com.melanoxy.noteelus.feature.shell.actionBar.DesktopPureTopBar
import com.melanoxy.noteelus.feature.shell.actionBar.LocalDesktopTopBarSlot
import com.melanoxy.noteelus.feature.shell.actionBar.buildDeepSearchHighlightedText
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.DeepSearchOccurrence
import com.melanoxy.noteelus.data.search.DeepSearchResultKind
import com.melanoxy.noteelus.data.search.DeepSearchResults
import com.melanoxy.noteelus.data.search.DeepSearchScope
import com.melanoxy.noteelus.data.search.semantic.DeepSearchHybridMerger
import com.melanoxy.noteelus.data.search.semantic.SemanticModality
import com.melanoxy.noteelus.data.search.semantic.SemanticSearchBridge
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.PendingPdfJumpBridge
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FileTypePdf
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.core.resources.semantic_badge_audio
import com.melanoxy.noteelus.core.resources.semantic_badge_text
import com.melanoxy.noteelus.core.resources.semantic_badge_visual
import com.melanoxy.noteelus.core.resources.top_bar_search_file_in_note
import com.melanoxy.noteelus.core.resources.top_bar_search_locked_many
import com.melanoxy.noteelus.core.resources.top_bar_search_locked_one
import com.melanoxy.noteelus.core.resources.top_bar_search_page_badge
import com.melanoxy.noteelus.feature.explorer.SharedComponentViewModel
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.core.filekit.InitFileKit
import com.melanoxy.noteelus.core.designsystem.tree.Bonsai
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerBonsaiStyle
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerElement
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerEvent
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerSearchAndSortRow
import com.melanoxy.noteelus.feature.shell.explorer.MobileExplorerHeaderAndSearch
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerTree
import com.melanoxy.noteelus.feature.shell.explorer.NoteElement
import com.melanoxy.noteelus.feature.shell.explorer.notePlace
import com.melanoxy.noteelus.feature.shell.explorer.containerKey
import com.melanoxy.noteelus.feature.shell.explorer.explorerElementsOf
import com.melanoxy.noteelus.feature.shell.explorer.explorerMenuEntries
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerEncryption
import com.melanoxy.noteelus.feature.shell.explorer.isLockedContainer
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.keychain.KeychainRepository
import com.melanoxy.noteelus.data.keychain.SecureClipboardController
import com.melanoxy.noteelus.feature.shell.vault.ContainerDialogs
import com.melanoxy.noteelus.data.agenda.AgendaReminderService
import com.melanoxy.noteelus.data.agenda.AgendaWeekSnapshot
import com.melanoxy.noteelus.feature.agenda.AgendaNoteSplitPane
import com.melanoxy.noteelus.feature.agenda.AgendaReminderInAppBanner
import com.melanoxy.noteelus.feature.agenda.AgendaScreen
import com.melanoxy.noteelus.feature.agenda.AgendaSideNotePanel
import com.melanoxy.noteelus.feature.agenda.buildAgendaNoteTabItems
import com.melanoxy.noteelus.feature.comic.ComicExternalLibraryStore
import com.melanoxy.noteelus.feature.comic.ComicLibraryWorkspace
import com.melanoxy.noteelus.feature.comic.searchComicsForQuickPalette
import com.melanoxy.noteelus.data.notes.repository.comicRepository.ComicStateRepository
import com.melanoxy.noteelus.feature.shell.actionBar.QuickPaletteComicHit
import com.melanoxy.noteelus.feature.keychain.KeychainScreen
import com.melanoxy.noteelus.feature.notesmap.NotesMapScreen
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeFullWindow
import com.melanoxy.noteelus.feature.shell.explorer.folderKey
import com.melanoxy.noteelus.feature.shell.explorer.matchesExplorerQuery
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.database.model.NotesTree
import com.melanoxy.noteelus.core.database.model.favouritesOnly
import com.melanoxy.noteelus.core.database.model.matching
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.melanoxy.noteelus.core.designsystem.tree.node.BranchNode
import com.melanoxy.noteelus.core.designsystem.tree.node.Node
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDrag
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDragEffects
import com.melanoxy.noteelus.feature.shell.explorer.ExplorerDragOverlay
import com.melanoxy.noteelus.feature.shell.explorer.explorerDragList
import com.melanoxy.noteelus.feature.shell.explorer.explorerDragRow
import com.melanoxy.noteelus.feature.editor.explorer.ExplorerSelectionBar
import com.melanoxy.noteelus.feature.editor.explorer.ExplorerSelectionBarGap
import com.melanoxy.noteelus.feature.editor.explorer.ExplorerSelectionBarRoom
import com.melanoxy.noteelus.feature.editor.explorer.ExplorerSelectionPruning
import com.melanoxy.noteelus.feature.shell.explorer.explorerSelectionMenuEntries
import com.melanoxy.noteelus.feature.shell.explorer.isCommandPressed
import com.melanoxy.noteelus.feature.shell.explorer.rangeSelection
import com.melanoxy.noteelus.feature.shell.explorer.selectedRowsOf
import com.melanoxy.noteelus.feature.shell.explorer.siblingSelection
import com.melanoxy.noteelus.feature.shell.explorer.toggledSelection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.allNotes
import com.melanoxy.noteelus.core.database.model.isEmpty
import com.melanoxy.noteelus.core.database.model.spaceShortcutTarget
import com.melanoxy.noteelus.feature.shell.space.ExplorerSpaceHeader
import com.melanoxy.noteelus.feature.shell.space.ExplorerSpaceStrip
import com.melanoxy.noteelus.core.database.entities.space.displayDriveAccountEmail
import com.melanoxy.noteelus.core.database.entities.space.isLanSpace
import com.melanoxy.noteelus.feature.shell.space.SpaceDotAndNumber
import com.melanoxy.noteelus.core.designsystem.theme.accentColorOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import com.melanoxy.noteelus.core.designsystem.tree.tree.Tree
import com.melanoxy.noteelus.core.designsystem.components.LeftRightSelector
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.editor.items.noteDetails.NoteDetailsDialog
import com.melanoxy.noteelus.feature.editor.items.noteExport.EmailNoteDialog
import com.melanoxy.noteelus.feature.editor.items.noteExport.NoteExportDialog
import com.melanoxy.noteelus.feature.shell.noteeTab.AdditionalTabAction
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabStateItem
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabUiState
import com.melanoxy.noteelus.feature.shell.noteeTab.forNote
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarUiState
import com.melanoxy.noteelus.feature.pane.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.core.notee.code.utils.NoteeSearchBarUiState
import com.melanoxy.noteelus.feature.editor.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.core.designsystem.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.ThumbStyle
import com.melanoxy.noteelus.feature.pane.ScrollSyncEffect
import com.melanoxy.noteelus.feature.pane.rememberScrollSync
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.core.platform.LinkBrowserScope
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteeUriHandler
import com.melanoxy.noteelus.feature.editor.composition.CompositionViewModel
import com.melanoxy.noteelus.feature.pane.NoteSnapshotHost
import com.melanoxy.noteelus.feature.pane.NoteSnapshotter
import com.melanoxy.noteelus.feature.editor.EditorFilePicker
import com.melanoxy.noteelus.feature.editor.EditorScreen
import com.melanoxy.noteelus.feature.editor.EditorViewModel
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheNavigationBar
import com.melanoxy.noteelus.core.designsystem.theme.BehindTheStatusBar
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeMinSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.DefaultTextSize
import com.melanoxy.noteelus.core.designsystem.theme.IconSize
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.utils.DragKeys
import com.melanoxy.noteelus.core.designsystem.utils.LocalDragKeys
import com.melanoxy.noteelus.core.designsystem.utils.RegisterDragEsc
import com.melanoxy.noteelus.core.designsystem.utils.dragKeysHome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.explorer_search_no_result
import com.melanoxy.noteelus.core.resources.explorer_no_favourite
import com.melanoxy.noteelus.core.resources.explorer_favourites_only
import com.melanoxy.noteelus.feature.shell.noteIconPicker.NoteIconPickerDialog
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.feature.shell.actionBar.noteUuidByNoteId
import com.melanoxy.noteelus.feature.shell.actionBar.rememberGatedDeepSearchCorpus
import com.melanoxy.noteelus.core.resources.explorer_sort_by_date
import com.melanoxy.noteelus.core.resources.explorer_sort_by_name
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.searchbar_search_hint
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel,
    compositionViewModel: CompositionViewModel,
    sharedComponentViewModel: SharedComponentViewModel,
) {


    val isOpenNoteFavorite by sharedComponentViewModel.isOpenNoteFavoriteStateFlow.collectAsStateWithLifecycle()
    val noteDetailsState by sharedComponentViewModel.noteDetailsStateFlow.collectAsStateWithLifecycle()
    val noteIconPickerState by sharedComponentViewModel.noteIconPickerStateFlow.collectAsStateWithLifecycle()
    val exportPreviewState by sharedComponentViewModel.exportPreviewStateFlow.collectAsStateWithLifecycle()
    val emailNoteDialogState by sharedComponentViewModel.emailNoteDialogStateFlow.collectAsStateWithLifecycle()
    val actionBarUiState = sharedComponentViewModel.actionBarUiState
    val paneUiState = compositionViewModel.compositionUiState
    val isFullScreen by paneUiState.isFullScreenStateFlow.collectAsStateWithLifecycle()
    val isSettingsOpen by sharedComponentViewModel.isSettingsOpenStateFlow.collectAsStateWithLifecycle()
    val isAgendaOpen by sharedComponentViewModel.isAgendaOpenStateFlow.collectAsStateWithLifecycle()
    val isNotesMapOpen by sharedComponentViewModel.isNotesMapOpenStateFlow.collectAsStateWithLifecycle()
    val isComicLibraryOpen by sharedComponentViewModel.isComicLibraryOpenStateFlow.collectAsStateWithLifecycle()
    val mobileAgendaMode by sharedComponentViewModel.mobileAgendaModeStateFlow.collectAsStateWithLifecycle()
    val isAgendaSideNoteOpen by sharedComponentViewModel.isAgendaSideNoteOpenStateFlow.collectAsStateWithLifecycle()
    val isAgendaSideNotePreview by sharedComponentViewModel.isAgendaSideNotePreviewStateFlow.collectAsStateWithLifecycle()
    val agendaSideNoteSplitRatio by sharedComponentViewModel.agendaSideNoteSplitRatioStateFlow.collectAsStateWithLifecycle()
    val activeKeychain by sharedComponentViewModel.activeKeychainStateFlow.collectAsStateWithLifecycle()

    LaunchedEffect(activeKeychain, isAgendaOpen, isNotesMapOpen, isComicLibraryOpen) {
        if (activeKeychain != null) {
            if (isAgendaOpen) sharedComponentViewModel.closeAgenda()
            if (isNotesMapOpen) sharedComponentViewModel.closeNotesMap()
            if (isComicLibraryOpen) sharedComponentViewModel.closeComicLibrary()
        }
    }
    val keychainUiTrigger by sharedComponentViewModel.keychainUiTriggerStateFlow.collectAsStateWithLifecycle()
    val keychainRepository = currentKoinScope().getOrNull<KeychainRepository>()
    val containerVault = currentKoinScope().getOrNull<ContainerVault>()
    val containerDialogs = currentKoinScope().getOrNull<ContainerDialogs>()
    val secureClipboardController = currentKoinScope().getOrNull<SecureClipboardController>()
    val agendaReminderService = currentKoinScope().getOrNull<AgendaReminderService>()
    val pendingAgendaReminderNav by remember(agendaReminderService) {
        agendaReminderService?.pendingNavigation ?: MutableStateFlow(null)
    }.collectAsStateWithLifecycle()
    val activeAgendaReminderBanner by remember(agendaReminderService) {
        agendaReminderService?.activeBanner ?: MutableStateFlow(null)
    }.collectAsStateWithLifecycle()

    LaunchedEffect(pendingAgendaReminderNav?.id) {
        if (pendingAgendaReminderNav != null && !isAgendaOpen) {
            sharedComponentViewModel.openAgenda()
        }
    }

    val keychainSinglePane: (@Composable () -> Unit)? = activeKeychain?.let { state ->
        if (keychainRepository != null && containerVault != null) {
            {
                val platformUriHandler = LocalUriHandler.current
                val keychainUriHandler = remember(
                    platformUriHandler,
                    state.container.uuid,
                    state.selectedNoteId,
                    state.selectedFolderId,
                ) {
                    NoteeUriHandler(platformUriHandler) { url ->
                        sharedComponentViewModel.openLinkForKeychain(
                            url = url,
                            noteId = state.selectedNoteId,
                            folderId = state.selectedFolderId,
                            containerUuid = state.container.uuid,
                        )
                    }
                }
                CompositionLocalProvider(LocalUriHandler provides keychainUriHandler) {
                    KeychainScreen(
                        container = state.container,
                        selectedNoteId = state.selectedNoteId,
                        selectedFolderId = state.selectedFolderId,
                        isLocked = state.isLocked,
                        keychainRepository = keychainRepository,
                        vault = containerVault,
                        containerDialogs = containerDialogs,
                        clipboardController = secureClipboardController,
                        uiTrigger = keychainUiTrigger,
                        onConsumeTrigger = { sharedComponentViewModel.consumeKeychainUiTrigger() },
                        onSelectNoteId = { noteId -> sharedComponentViewModel.openKeychainEntry(noteId) },
                        onOpenDrawer = { actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked) },
                    )
                }
            }
        } else null
    }

    val noteSnapshotter = currentKoinScope().get<NoteSnapshotter>()
    val noteRepository = currentKoinScope().get<NoteRepository>()
    val whiteboardStorageService = currentKoinScope().getOrNull<WhiteboardStorageService>()
    val sharedDriveService = currentKoinScope().getOrNull<com.melanoxy.noteelus.data.drive.SharedDriveService>()
    val coroutineScope = rememberCoroutineScope()
    val rootExplorerDrag = remember { ExplorerDrag() }

    val openEditorState by editorViewModel.editorUiState.editorStateFlow.collectAsStateWithLifecycle()
    val openTabs by editorViewModel.editorUiState.noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val isOpenReadOnly by editorViewModel.editorUiState.isReadOnlyStateFlow.collectAsStateWithLifecycle()
    val pendingWhiteboardFocus by editorViewModel.editorUiState.pendingWhiteboardFocusFlow.collectAsStateWithLifecycle()

    val isStandaloneWhiteboard = isStandaloneWhiteboardNote(openEditorState.textFieldValue.text)
    LaunchedEffect(pendingWhiteboardFocus, isStandaloneWhiteboard) {
        val focus = pendingWhiteboardFocus ?: return@LaunchedEffect
        if (!isStandaloneWhiteboard) {
            compositionViewModel.focusWhiteboardElement(focus.first, focus.second)
            editorViewModel.editorUiState.onConsumeWhiteboardFocus()
        }
    }

    val whiteboardPeekHost = remember(noteRepository, containerVault, sharedDriveService, coroutineScope) {
        object : WhiteboardPeekHost {
            override suspend fun loadNote(noteUuid: String): WhiteboardPeekNote? {
                val cleanUuid = noteUuid.lowercase()
                val lockedInfo = containerVault?.lockedNoteOf(cleanUuid)
                val spacesTree = runCatching { noteRepository.getSpacesTreeFlow().first() }.getOrNull()
                var foundNote: com.melanoxy.noteelus.core.database.entities.note.NoteEntity? = null
                var containerColor: com.melanoxy.noteelus.core.database.model.ContainerColor? = null
                var containerLocked = lockedInfo != null
                if (spacesTree != null) {
                    outer@ for (spaceBranch in spacesTree.spaces) {
                        for (c in spaceBranch.tree.containers) {
                            if (c.container.isKeychain) continue
                            for (f in c.folders) {
                                val match = f.notes.firstOrNull { it.uuid.equals(cleanUuid, ignoreCase = true) }
                                if (match != null) {
                                    foundNote = match
                                    containerColor = c.container.color
                                    containerLocked = containerLocked || c.isLocked
                                    break@outer
                                }
                            }
                            val directMatch = c.notes.firstOrNull { it.uuid.equals(cleanUuid, ignoreCase = true) }
                            if (directMatch != null) {
                                foundNote = directMatch
                                containerColor = c.container.color
                                containerLocked = containerLocked || c.isLocked
                                break@outer
                            }
                        }
                        for (f in spaceBranch.tree.folders) {
                            val match = f.notes.firstOrNull { it.uuid.equals(cleanUuid, ignoreCase = true) }
                            if (match != null) {
                                foundNote = match
                                break@outer
                            }
                        }
                    }
                }
                if (foundNote == null) {
                    foundNote = runCatching {
                        noteRepository.getNotesByUuidsFlow(listOf(cleanUuid)).first().firstOrNull()
                    }.getOrNull()
                }
                val note = foundNote ?: return null
                if (note.deletedAt != null) return null
                val roIds = runCatching { sharedDriveService?.readOnlyNoteIdsFlow?.first() }.getOrNull() ?: emptySet()
                return WhiteboardPeekNote(
                    noteId = note.id,
                    noteUuid = note.uuid,
                    title = note.title,
                    content = if (containerLocked) "" else note.content,
                    iconRaw = note.icon,
                    containerColor = containerColor,
                    isLocked = containerLocked,
                    isReadOnly = note.id in roIds,
                )
            }

            override fun saveNoteContent(noteId: Long, content: String) {
                coroutineScope.launch {
                    noteRepository.transformNoteContent(noteId) { content }
                }
            }

            override fun openFullNote(noteUuid: String) {
                coroutineScope.launch {
                    val target = runCatching {
                        noteRepository.getNotesByUuidsFlow(listOf(noteUuid)).first().firstOrNull()
                    }.getOrNull()
                    if (target != null && target.deletedAt == null) {
                        noteRepository.openNoteAcrossSpaces(target.id)
                    }
                }
            }
        }
    }

    val selectedTab = openTabs.firstOrNull { it.selected }
    val openNoteUuid by paneUiState.openNoteUuidStateFlow.collectAsStateWithLifecycle()
    val whiteboardSinglePane: (@Composable () -> Unit)? = if (
        isStandaloneWhiteboard &&
        !isAgendaOpen &&
        !isNotesMapOpen &&
        !isComicLibraryOpen &&
        activeKeychain == null
    ) {
        {
            StandaloneWhiteboardWorkspace(
                noteId = openEditorState.noteId,
                noteUuid = openNoteUuid,
                bufferId = openEditorState.bufferId,
                noteTitle = selectedTab?.title.orEmpty(),
                noteContent = openEditorState.textFieldValue.text,
                openPlace = openEditorState.place,
                isReadOnly = isOpenReadOnly,
                noteeTabUiState = editorViewModel.editorUiState.noteeTabUiState,
                onTabMenuAction = { noteId, action -> actionBarUiState.onActionClick(action.forNote(noteId)) },
                onRenameNote = { noteId, newTitle ->
                    actionBarUiState.onActionClick(ActionBarAction.RenameNoteDirectly(noteId, newTitle))
                },
                onWriteNoteContent = { bufId, newContent ->
                    noteRepository.noteEditorSession.edit(bufId, EditKind.Step) {
                        TextFieldValue(newContent, TextRange(0))
                    }
                },
                storageService = whiteboardStorageService,
                noteRepository = noteRepository,
                vault = containerVault,
                peekHost = whiteboardPeekHost,
                focusedElementId = pendingWhiteboardFocus?.takeIf { it.first == openEditorState.noteId }?.second,
                onConsumeFocusedElement = editorViewModel.editorUiState.onConsumeWhiteboardFocus,
            )
        }
    } else null
    val userPreferencesRepository = currentKoinScope().get<UserPreferencesRepository>()
    val userPreferences by remember(userPreferencesRepository) {
        userPreferencesRepository.userPreferencesFlow
    }.collectAsState(null)
    val paneFont by userPreferencesRepository.paneFontFlow.collectAsState()
    val textScale = userPreferences?.textScale ?: 1.0f

    // The editor and the pane of the split scroll together, as Réglages say. Full screen shows the pane alone
    val scrollSync = rememberScrollSync(isOn = (userPreferences?.scrollSync ?: true) && !isFullScreen && !isAgendaOpen && !isNotesMapOpen && !isComicLibraryOpen)
    ScrollSyncEffect(scrollSync)

    // Full screen (the mode Rendu) is the rendered pane alone, until its buttons or Esc on the
    // desktop. Nothing of the split is composed under it, so the app does less: the editor comes
    // back scrolled where the user left it, as from the lock. A note out of sight takes no key, so
    // the focus leaves it
    LocalKeptScroll.current.isShowingThePaneAlone = isFullScreen
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) {
            focusManager.clearFocus()
            scrollSync.forgetTheHand()
            compositionViewModel.clearPaneEdit()
        }
    }

    // The save dialog of Télécharger needs it on Android, whichever pane is shown
    InitFileKit()
    // The picker of Média and of the pane's pictures, whichever pane is shown
    EditorFilePicker(editorViewModel.editorUiState)

    // On the Mac a click on a note of the explorer takes the user into it, as in an editor of
    // files. When the editor is folded or Pretty view is maximized, the pane holds focus instead.
    // The explorer of a phone never focuses: the keyboard would open over a note only read
    val editorFocusRequester = remember { FocusRequester() }
    val focusTheEditor: (() -> Unit)? = if (platformIsDesktop()) {
        {
            if (isAgendaOpen) {
                if (isAgendaSideNoteOpen && !isAgendaSideNotePreview) {
                    runCatching { editorFocusRequester.requestFocus() }
                }
            } else if (!isNotesMapOpen && !isComicLibraryOpen && !paneUiState.isFullScreenStateFlow.value && !paneUiState.isEditorFoldedStateFlow.value) {
                runCatching { editorFocusRequester.requestFocus() }
            }
        }
    } else {
        null
    }

    // « Modifier dans l'éditeur » from the pane: the cursor moves, the editor is shown where only one
    // view is, and it takes the focus once it is on the screen (a phone composes it a frame later)
    var editorFocusRequests by remember { mutableStateOf(0) }
    val compositionUiState = remember(paneUiState, isAgendaOpen, isAgendaSideNoteOpen) {
        paneUiState.copy(onEditInEditor = { itemKey ->
            paneUiState.onEditInEditor(itemKey)
            val state = editorViewModel.editorUiState.editorStateFlow.value
            scrollSync.openEditorAtOffset(state.bufferId, state.textFieldValue.selection.start)
            if (isAgendaOpen && isAgendaSideNoteOpen) {
                sharedComponentViewModel.setAgendaSideNotePreview(false)
            } else {
                sharedComponentViewModel.showEditor()
                paneUiState.onLeaveFullScreen()
            }
            editorFocusRequests++
        }, onAddPicturesBeside = { write ->
            // The toolbar's file dialog and its picker, which stay on the view the user is in
            editorViewModel.joinFilesBeside(write)
        }, onInsertBlock = { itemKey, kind ->
            insertFromThePane(
                itemKey, kind,
                isThePaneAlone = if (isAgendaOpen && isAgendaSideNoteOpen) {
                    true
                } else {
                    !platformIsDesktop() || paneUiState.isFullScreenStateFlow.value || paneUiState.isEditorFoldedStateFlow.value
                },
                pane = compositionViewModel,
                editor = editorViewModel,
                showTheEditor = {
                    if (isAgendaOpen && isAgendaSideNoteOpen) {
                        sharedComponentViewModel.setAgendaSideNotePreview(false)
                    } else {
                        sharedComponentViewModel.showEditor()
                        paneUiState.onLeaveFullScreen()
                    }
                },
                focusTheEditor = { editorFocusRequests++ },
            )
        }, onInsertBlockAtCursor = { kind, fallbackItemKey, openEndParagraph ->
            insertFromThePaneAtCursor(
                fallbackItemKey = fallbackItemKey,
                kind = kind,
                isThePaneAlone = if (isAgendaOpen && isAgendaSideNoteOpen) {
                    true
                } else {
                    !platformIsDesktop() || paneUiState.isFullScreenStateFlow.value || paneUiState.isEditorFoldedStateFlow.value
                },
                pane = compositionViewModel,
                editor = editorViewModel,
                showTheEditor = {
                    if (isAgendaOpen && isAgendaSideNoteOpen) {
                        sharedComponentViewModel.setAgendaSideNotePreview(false)
                    } else {
                        sharedComponentViewModel.showEditor()
                        paneUiState.onLeaveFullScreen()
                    }
                },
                focusTheEditor = { editorFocusRequests++ },
                openEndParagraph = openEndParagraph,
            )
        },
            // Files from the system go through the editor, which copies them as Média does
            acceptsFiles = editorViewModel.editorUiState.acceptsFiles,
            onDropFiles = { files, beforeKey, afterKey -> editorViewModel.dropFiles(files, compositionViewModel.fileDropPlace(beforeKey, afterKey)) },
            onDropFilesOnPictures = { files, pictures, at -> editorViewModel.dropFiles(files, compositionViewModel.fileDropPlaceOn(pictures, at)) },
            onPasteFiles = editorViewModel.editorUiState.onPasteFiles,
            searchBarEditorUiState = { editorViewModel.editorUiState.searchBarEditorUiState },
            onOpenLink = sharedComponentViewModel::openLinkForCurrentNote,
        )
    }
    // A window that turns from a tablet's into a phone's, or back, moves the two panes, and a field
    // that moves gives up the focus: the editor being typed in takes it again (read while composing,
    // before the panes move)
    val windowClass = LocalWindowClass.current
    val editorHadTheFocus = remember(windowClass) { editorViewModel.editorUiState.searchBarEditorUiState.editorHasFocus }
    LaunchedEffect(windowClass) {
        if (editorHadTheFocus) editorFocusRequests++
    }
    LaunchedEffect(editorFocusRequests) {
        if (editorFocusRequests == 0) return@LaunchedEffect
        repeat(20) {
            try {
                editorFocusRequester.requestFocus()
                return@LaunchedEffect
            } catch (e: IllegalStateException) {
                // The editor is not composed yet
                delay(50)
            }
        }
    }

    val sideCompositionUiState = remember(compositionUiState) {
        compositionUiState.copy(
            windowControlButtonsStateFlow = MutableStateFlow(emptyList()),
        )
    }

    val isMinimal by sharedComponentViewModel.twoPaneLayoutUiState.isOnMinimalistVersionStateFlow.collectAsStateWithLifecycle()

    val agendaSinglePane: (@Composable () -> Unit)? = if (isAgendaOpen) {
        {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { sharedComponentViewModel.closeAgenda() },
            )
            val openCalendarSettings = {
                sharedComponentViewModel.closeAgenda()
                sharedComponentViewModel.openSettings()
            }
            // A tablet shows the side note too, while the Agenda is wide enough for both
            if (platformIsDesktop() || windowClass == WindowClass.Tablet) {
                val agendaScope = rememberCoroutineScope()
                val agendaSnapshotFlow = remember { MutableStateFlow<AgendaWeekSnapshot?>(null) }
                val agendaTabListStateFlow: StateFlow<List<NoteTabStateItem>> = remember(
                    agendaSnapshotFlow,
                    editorViewModel,
                    sharedComponentViewModel,
                    actionBarUiState,
                ) {
                    val editorNoteIdFlow = editorViewModel.editorUiState.editorStateFlow
                        .map { it.noteId }
                        .distinctUntilChanged()
                    val classicTabsFlow = editorViewModel.editorUiState.noteeTabUiState.tabListStateFlow
                    combine(
                        agendaSnapshotFlow,
                        editorNoteIdFlow,
                        classicTabsFlow,
                        actionBarUiState.spacesTreeStateFlow,
                        sharedComponentViewModel.readOnlyNoteIdsStateFlow,
                    ) { snapshot, selectedNoteId, classicTabs, spacesTree, readOnlyIds ->
                        val fallbackSelected = classicTabs.firstOrNull { it.selected }
                            ?: selectedNoteId?.let { id -> classicTabs.firstOrNull { it.noteId == id } }
                        buildAgendaNoteTabItems(
                            snapshot = snapshot,
                            selectedNoteId = selectedNoteId,
                            spacesTree = spacesTree,
                            fallbackSelectedTab = fallbackSelected,
                            readOnlyNoteIds = readOnlyIds,
                        )
                    }.stateIn(
                        scope = agendaScope,
                        started = SharingStarted.WhileSubscribed(),
                        initialValue = buildAgendaNoteTabItems(
                            snapshot = agendaSnapshotFlow.value,
                            selectedNoteId = editorViewModel.editorUiState.editorStateFlow.value.noteId,
                            spacesTree = actionBarUiState.spacesTreeStateFlow.value,
                            fallbackSelectedTab = editorViewModel.editorUiState.noteeTabUiState.tabListStateFlow.value
                                .firstOrNull { it.selected },
                            readOnlyNoteIds = sharedComponentViewModel.readOnlyNoteIdsStateFlow.value,
                        ),
                    )
                }
                val agendaTabUiState = remember(agendaTabListStateFlow, editorViewModel, sharedComponentViewModel) {
                    val baseTabUiState = editorViewModel.editorUiState.noteeTabUiState
                    NoteeTabUiState(
                        tabListStateFlow = agendaTabListStateFlow,
                        onTabClick = { index ->
                            agendaTabListStateFlow.value.getOrNull(index)?.noteId
                                ?.let(sharedComponentViewModel::openNoteFromAgenda)
                        },
                        onAdditionalTabAction = { action ->
                            when (action) {
                                is AdditionalTabAction.OnNextNoteClicked,
                                is AdditionalTabAction.OnPreviousNoteClicked,
                                -> {
                                    val currentTabs = agendaTabListStateFlow.value
                                    if (currentTabs.isNotEmpty()) {
                                        val delta = if (action is AdditionalTabAction.OnNextNoteClicked) 1 else -1
                                        val currentIdx = currentTabs.indexOfFirst { it.selected }
                                        val nextIdx = if (currentIdx != -1) {
                                            (currentIdx + delta + currentTabs.size) % currentTabs.size
                                        } else {
                                            0
                                        }
                                        sharedComponentViewModel.openNoteFromAgenda(currentTabs[nextIdx].noteId)
                                    }
                                }
                                is AdditionalTabAction.OnNewNoteClicked -> Unit
                                else -> baseTabUiState.onAdditionalTabAction(action)
                            }
                        },
                        onRenameTab = baseTabUiState.onRenameTab,
                        isMinimalStateFlow = baseTabUiState.isMinimalStateFlow,
                    )
                }
                val agendaEditorUiState = remember(editorViewModel.editorUiState, agendaTabUiState) {
                    editorViewModel.editorUiState.copy(noteeTabUiState = agendaTabUiState)
                }
                AgendaNoteSplitPane(
                    isSideNoteOpen = isAgendaSideNoteOpen,
                    onOpenSideNote = { sharedComponentViewModel.setAgendaSideNoteOpen(true) },
                    splitRatio = agendaSideNoteSplitRatio,
                    onSplitRatioChange = sharedComponentViewModel::setAgendaSideNoteSplitRatio,
                    minWidthForSideNote = if (platformIsDesktop()) 0.dp else 720.dp,
                    onSideNoteFitsChange = sharedComponentViewModel::setAgendaSplitFits,
                    agendaContent = {
                        AgendaScreen(
                            mobileMode = mobileAgendaMode,
                            onMobileModeChange = sharedComponentViewModel::setMobileAgendaMode,
                            onOpenNote = sharedComponentViewModel::openNoteFromAgenda,
                            onOpenCalendarSettings = openCalendarSettings,
                            onClose = sharedComponentViewModel::closeAgenda,
                            defaultAccent = userPreferences?.accentColor ?: AccentColor.Coral,
                            onSnapshotChanged = { agendaSnapshotFlow.value = it },
                        )
                    },
                    noteContent = {
                        AgendaSideNotePanel(
                            isPreview = isAgendaSideNotePreview,
                            isMinimal = isMinimal,
                            onSetPreview = sharedComponentViewModel::setAgendaSideNotePreview,
                            onToggleMinimalist = {
                                agendaTabUiState.onAdditionalTabAction(
                                    AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked,
                                )
                            },
                            onCloseSideNote = { sharedComponentViewModel.setAgendaSideNoteOpen(false) },
                            editorContent = {
                                WithTextScale(textScale) {
                                    EditorScreen(
                                        editorUiState = agendaEditorUiState,
                                        onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                                        onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed,
                                        focusRequester = editorFocusRequester,
                                        scrollSync = null,
                                        onTabMenuAction = { noteId, action -> actionBarUiState.onActionClick(action.forNote(noteId)) },
                                        editorResults = compositionViewModel.editorResultsStateFlow,
                                        fileNames = editorViewModel.fileNamesStateFlow,
                                        showTabAdditionalOptions = false,
                                        showTabNewNoteButton = false,
                                    )
                                }
                            },
                            previewContent = {
                                val sideTabs by agendaTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
                                val selectedSideTabIndex = sideTabs.indexOfFirst { it.selected }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = DefaultPadding),
                                ) {
                                    NoteeTabContent(
                                        modifier = Modifier,
                                        noteeTabUiState = agendaTabUiState,
                                        onTabMenuAction = { noteId, action -> actionBarUiState.onActionClick(action.forNote(noteId)) },
                                        showAdditionalOptions = false,
                                        showNewNoteButton = false,
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        WithTextScale(textScale) {
                                            CompositionScreen(
                                                compositionUiState = sideCompositionUiState,
                                                scrollSync = null,
                                                embeddedUnderTabs = true,
                                                embeddedTopStartRounded = selectedSideTabIndex != 0,
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    },
                )
            } else {
                AgendaScreen(
                    mobileMode = mobileAgendaMode,
                    onMobileModeChange = sharedComponentViewModel::setMobileAgendaMode,
                    onOpenNote = sharedComponentViewModel::openNoteFromAgenda,
                    onOpenCalendarSettings = openCalendarSettings,
                    onClose = sharedComponentViewModel::closeAgenda,
                    defaultAccent = userPreferences?.accentColor ?: AccentColor.Coral,
                )
            }
        }
    } else null

    val notesMapSinglePane: (@Composable () -> Unit)? = if (isNotesMapOpen) {
        {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { sharedComponentViewModel.closeNotesMap() },
            )
            NotesMapScreen(
                spacesTreeStateFlow = actionBarUiState.spacesTreeStateFlow,
                deepSearchCorpusStateFlow = actionBarUiState.deepSearchCorpusStateFlow,
                openNoteIdStateFlow = actionBarUiState.openNoteIdStateFlow,
                defaultAccent = userPreferences?.accentColor ?: AccentColor.Coral,
                onOpenNote = sharedComponentViewModel::openNoteFromNotesMap,
                onOpenSettings = {
                    sharedComponentViewModel.closeNotesMap()
                    sharedComponentViewModel.openSettings()
                },
                onClose = sharedComponentViewModel::closeNotesMap,
            )
        }
    } else null

    var comicLibrarySearchFocusSignal by remember { mutableIntStateOf(0) }
    var comicLibraryHiddenToggleSignal by remember { mutableIntStateOf(0) }
    var pendingOpenComic by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val comicExternalLibraryStore = currentKoinScope().getOrNull<ComicExternalLibraryStore>()
    val comicStateRepository = currentKoinScope().getOrNull<ComicStateRepository>()
    val comicHiddenStore = currentKoinScope().getOrNull<com.melanoxy.noteelus.feature.comic.ComicHiddenStore>()
    val comicHiddenLock = currentKoinScope().getOrNull<com.melanoxy.noteelus.data.notes.lock.ComicHiddenLock>()
    val comicLibrarySinglePane: (@Composable () -> Unit)? = if (isComicLibraryOpen) {
        {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = { sharedComponentViewModel.closeComicLibrary() },
            )
            ComicLibraryWorkspace(
                onOpenNote = sharedComponentViewModel::openNoteFromComicLibrary,
                onImportComics = editorViewModel::importStandaloneComics,
                onOpenDrawer = { actionBarUiState.onActionClick(ActionBarAction.OnToggleDrawerButtonClicked) },
                onClose = sharedComponentViewModel::closeComicLibrary,
                searchFocusSignal = comicLibrarySearchFocusSignal,
                hiddenToggleSignal = comicLibraryHiddenToggleSignal,
                pendingOpenComicUniqueKey = pendingOpenComic?.first,
                pendingOpenComicSignal = pendingOpenComic?.second ?: 0,
                onConsumePendingOpenComic = { pendingOpenComic = null },
                fullWindow = { onDismiss, fullScreen, keepOn, content ->
                    NoteeFullWindow(
                        onClose = onDismiss,
                        isFullScreen = fullScreen,
                        keepScreenOn = keepOn,
                        content = content,
                    )
                },
            )
        }
    } else null

    val dragKeys = remember { DragKeys() }
    var isQuickPaletteOpen by remember { mutableStateOf(false) }
    var searchBarRootBounds by remember { mutableStateOf<Rect?>(null) }
    val isMacDesktop = getPlatform().platformOs == PlatformOs.MAC
    val topBarSlot = LocalDesktopTopBarSlot.current
    val latestOnOpenDeepSearchResult by rememberUpdatedState<(DeepSearchOccurrence, String) -> Unit> { occ, effectiveQuery ->
        sharedComponentViewModel.closeAgenda()
        sharedComponentViewModel.closeNotesMap()
        sharedComponentViewModel.closeComicLibrary()
        if (occ.kind == DeepSearchResultKind.FILE && occ.fileStoredName != null && occ.filePageNumber != null) {
            PendingPdfJumpBridge.request(occ.noteId, occ.fileStoredName!!, occ.filePageNumber!!)
        } else {
            PendingPdfJumpBridge.clear()
        }
        editorViewModel.openNoteAtSearchMatch(
            noteId = occ.noteId,
            query = effectiveQuery,
            matchOffset = occ.matchOffsetInNote,
            matchLength = occ.matchLengthInNote,
        )
    }
    val latestSearchComics by rememberUpdatedState<suspend (String, Int) -> List<QuickPaletteComicHit>> { rawQuery, limit ->
        searchComicsForQuickPalette(
            externalStore = comicExternalLibraryStore,
            comicStates = comicStateRepository?.states?.value.orEmpty(),
            query = rawQuery,
            limit = limit,
            hiddenMatcher = if (comicHiddenLock?.state?.value?.isUnlocked == true) null else comicHiddenStore?.matcher?.value,
        ).map { hit ->
            QuickPaletteComicHit(
                uniqueKey = hit.uniqueKey,
                title = hit.title,
                subtitle = hit.subtitle,
                formatLabel = hit.formatLabel,
                coverPath = hit.coverPath,
                pageBadge = hit.pageBadge,
                isRead = hit.isRead,
                isOffline = hit.isOffline,
            )
        }
    }
    val latestOnOpenComicHit by rememberUpdatedState<(QuickPaletteComicHit) -> Unit> { hit ->
        sharedComponentViewModel.closeAgenda()
        sharedComponentViewModel.closeNotesMap()
        val nextSeq = (pendingOpenComic?.second ?: 0) + 1
        pendingOpenComic = hit.uniqueKey to nextSeq
        sharedComponentViewModel.openComicLibrary()
    }
    if (topBarSlot != null) {
        val showInTitleBar = platformIsDesktop() && !isFullScreen && !isMinimal && keychainSinglePane == null
        val latestActionBarUiState by rememberUpdatedState(actionBarUiState)
        val latestIsPaletteOpen by rememberUpdatedState(isQuickPaletteOpen)
        val latestOnToggleFindInNote by rememberUpdatedState {
            editorViewModel.editorUiState.searchBarEditorUiState.onToggleSearchBar()
        }
        val latestOnPaletteOpenChange by rememberUpdatedState<(Boolean) -> Unit> { isQuickPaletteOpen = it }
        DisposableEffect(topBarSlot, showInTitleBar) {
            topBarSlot.content = if (showInTitleBar) {
                {
                    DesktopPureTopBar(
                        actionBarUiState = latestActionBarUiState,
                        onToggleFindInNote = latestOnToggleFindInNote,
                        isPaletteOpen = latestIsPaletteOpen,
                        onPaletteOpenChange = latestOnPaletteOpenChange,
                        inTitleBar = true,
                        onOpenDeepSearchResult = latestOnOpenDeepSearchResult,
                        searchComics = latestSearchComics,
                        onOpenComicHit = latestOnOpenComicHit,
                    )
                }
            } else {
                null
            }
            onDispose { topBarSlot.content = null }
        }
    }
    CompositionLocalProvider(
        LocalDragKeys provides dragKeys,
        LocalExplorerDrag provides rootExplorerDrag,
        LocalWhiteboardPeekHost provides whiteboardPeekHost,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .dragKeysHome(dragKeys)
            .pointerInput(isQuickPaletteOpen, topBarSlot) {
                if (!isQuickPaletteOpen) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            val pos = event.changes.firstOrNull()?.position
                            val onInlineTopBar = topBarSlot == null && pos != null && searchBarRootBounds?.contains(pos) == true
                            if (!onInlineTopBar) {
                                isQuickPaletteOpen = false
                                focusManager.clearFocus()
                            }
                        }
                    }
                }
            }
            .onPreviewKeyEvent { event ->
                if (DesktopCaptureBridge.isRecordingShortcut) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    val isCmdMod = if (isMacDesktop) event.isMetaPressed && !event.isCtrlPressed else event.isCtrlPressed && !event.isMetaPressed
                    if (platformIsDesktop() && !isFullScreen && isCmdMod && !event.isShiftPressed && !event.isAltPressed && event.key == Key.P) {
                        isQuickPaletteOpen = !isQuickPaletteOpen
                        return@onPreviewKeyEvent true
                    }
                    if (platformIsDesktop() && isComicLibraryOpen && isCmdMod && !event.isShiftPressed && !event.isAltPressed && event.key == Key.F) {
                        comicLibrarySearchFocusSignal += 1
                        return@onPreviewKeyEvent true
                    }
                    if (platformIsDesktop() && isComicLibraryOpen && isCmdMod && event.isShiftPressed && !event.isAltPressed && event.key == Key.H) {
                        comicLibraryHiddenToggleSignal += 1
                        return@onPreviewKeyEvent true
                    }
                    if (event.toShortcut() == KeyShortcut.AGENDA) {
                        sharedComponentViewModel.toggleAgenda()
                        return@onPreviewKeyEvent true
                    }
                    if (event.toShortcut() == KeyShortcut.NOTES_MAP) {
                        sharedComponentViewModel.toggleNotesMap()
                        return@onPreviewKeyEvent true
                    }
                    if (event.toShortcut() == KeyShortcut.COMIC_LIBRARY) {
                        sharedComponentViewModel.toggleComicLibrary()
                        return@onPreviewKeyEvent true
                    }
                    val spacesTree = actionBarUiState.spacesTreeStateFlow.value
                    val spaces = spacesTree.spaces
                    val currentIndex = spaces.indexOfFirst { it.space.id == spacesTree.activeSpaceId }.coerceAtLeast(0)
                    val targetIdx = spaceShortcutTarget(event, currentIndex = currentIndex, spaceCount = spaces.size)
                    val targetSpaceId = targetIdx?.let { spaces.getOrNull(it)?.space?.id }
                    if (targetSpaceId != null) {
                        actionBarUiState.onActionClick(ActionBarAction.SelectSpace(targetSpaceId))
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        if (!isFullScreen) TwoPaneLayout(modifier = Modifier.fillMaxSize(),
            twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
            actionBarUiState = actionBarUiState.copy(
                explorerContent = {
                    ExplorerContent(
                        actionBarUiState = actionBarUiState,
                        focusTheEditor = focusTheEditor,
                        onOpenDeepSearchResult = latestOnOpenDeepSearchResult,
                    )
                },
                // On the Mac Réglages take the left panel, in the explorer's place
                settingsContent = {
                    SettingsScreen(
                        onClose = { sharedComponentViewModel.closeSettings() },
                        sharedComponentViewModel = sharedComponentViewModel,
                        background = Color.Transparent,
                        inSidePanel = true,
                    )
                },
            ),
            singlePaneContent = agendaSinglePane ?: notesMapSinglePane ?: comicLibrarySinglePane ?: keychainSinglePane ?: whiteboardSinglePane,
            topBar = if (platformIsDesktop() && topBarSlot == null && keychainSinglePane == null) {
                {
                    DesktopPureTopBar(
                        actionBarUiState = actionBarUiState,
                        onToggleFindInNote = {
                            editorViewModel.editorUiState.searchBarEditorUiState.onToggleSearchBar()
                        },
                        isPaletteOpen = isQuickPaletteOpen,
                        onPaletteOpenChange = { isQuickPaletteOpen = it },
                        onSearchBarBoundsChanged = { searchBarRootBounds = it },
                        onOpenDeepSearchResult = latestOnOpenDeepSearchResult,
                        searchComics = latestSearchComics,
                        onOpenComicHit = latestOnOpenComicHit,
                    )
                }
            } else null,
            firstContent = {
                WithTextScale(textScale) {
                    EditorScreen(
                        editorUiState = editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed,
                        focusRequester = editorFocusRequester,
                        scrollSync = scrollSync,
                        onTabMenuAction = { noteId, action -> actionBarUiState.onActionClick(action.forNote(noteId)) },
                        editorResults = compositionViewModel.editorResultsStateFlow,
                        fileNames = editorViewModel.fileNamesStateFlow,
                    )
                }
            },
            secondContent = {
                WithTextScale(textScale) {
                    CompositionScreen(
                        compositionUiState = compositionUiState,
                        scrollSync = scrollSync,
                    )
                }
            },

            actionBar = { actionBarUiState ->

                ActionBar(
                    modifier = Modifier, actionBarUiState = actionBarUiState
                )

            })

        if (isFullScreen) {

            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = compositionUiState.onLeaveFullScreen
            )

            if (agendaSinglePane != null) {
                agendaSinglePane()
            } else if (notesMapSinglePane != null) {
                notesMapSinglePane()
            } else if (comicLibrarySinglePane != null) {
                comicLibrarySinglePane()
            } else if (keychainSinglePane != null) {
                keychainSinglePane()
            } else if (whiteboardSinglePane != null) {
                whiteboardSinglePane()
            } else {
                WithTextScale(textScale) {
                    CompositionScreen(compositionUiState = compositionUiState)
                }
            }
        }

        // Where Exporter en image and en PDF draw the open note, out of sight
        NoteSnapshotHost(
            snapshotter = noteSnapshotter,
            itemsOf = compositionViewModel::lightItemsOf,
            exportItemsOf = compositionViewModel::exportItemsOf,
            darkBackground = userPreferences?.darkBackground ?: DarkBackground.Graphite,
            accent = userPreferences?.accentColor ?: AccentColor.Coral,
            paneFont = paneFont,
            editorFont = userPreferences?.editorFont ?: EditorFont.Mono,
        )

        exportPreviewState?.let { previewState ->
            NoteExportDialog(
                state = previewState,
                onUpdateOptions = sharedComponentViewModel::updateNoteExportOptions,
                onResetOptions = sharedComponentViewModel::resetNoteExportOptions,
                onRetryPreview = sharedComponentViewModel::retryNoteExportPreview,
                onConfirm = sharedComponentViewModel::confirmNoteExport,
                onDismiss = sharedComponentViewModel::dismissNoteExport,
                onEmail = sharedComponentViewModel::emailNoteFromExport,
            )
        }

        emailNoteDialogState?.let { emailState ->
            EmailNoteDialog(
                state = emailState,
                onSubjectChange = sharedComponentViewModel::updateEmailSubject,
                onIncludeBodyChange = sharedComponentViewModel::setEmailIncludeBody,
                onIncludePdfChange = sharedComponentViewModel::setEmailIncludePdf,
                onToggleAttachment = sharedComponentViewModel::toggleEmailAttachment,
                onSetAllAttachmentsSelected = sharedComponentViewModel::setAllEmailAttachmentsSelected,
                onConfirm = sharedComponentViewModel::confirmEmailNote,
                onDismiss = sharedComponentViewModel::dismissEmailNoteDialog,
            )
        }

        noteDetailsState?.let { details ->
            NoteDetailsDialog(
                state = details,
                onDismiss = { sharedComponentViewModel.dismissNoteDetails() },
                onSetMediaStorage = { mode -> sharedComponentViewModel.setNoteMediaStorage(details.noteId, mode) },
                onDownloadAttachmentLocally = { storedName -> sharedComponentViewModel.downloadAttachmentLocally(details.noteId, storedName) },
                onRemoveAttachmentLocally = { storedName -> sharedComponentViewModel.removeAttachmentLocally(details.noteId, storedName) },
                onSaveAttachmentCopy = { item -> sharedComponentViewModel.saveAttachmentCopy(details.noteId, item) },
                onRestoreVersion = { snapshotId -> sharedComponentViewModel.restoreNoteVersion(details.noteId, snapshotId) },
            )
        }

        noteIconPickerState?.let { pickerState ->
            NoteIconPickerDialog(
                state = pickerState,
                onApply = { icon -> sharedComponentViewModel.applyNoteIcon(pickerState.noteIds, icon) },
                onDismiss = { sharedComponentViewModel.dismissNoteIconPicker() },
            )
        }

        // The phones keep Réglages over the whole screen; the Mac shows them in its left panel
        if (isSettingsOpen && !platformIsDesktop()) {
            // They cover the bottom bar: the strip under the navigation bar goes on with their background
            BehindTheNavigationBar(Notee.colors.windowBg, layer = 1)
            BehindTheStatusBar(Notee.colors.windowBg, layer = 1)
            SettingsScreen(
                onClose = { sharedComponentViewModel.closeSettings() },
                sharedComponentViewModel = sharedComponentViewModel
            )
        }

        if (!platformIsDesktop()) {
            activeAgendaReminderBanner?.let { reminderBatch ->
                AgendaReminderInAppBanner(
                    batch = reminderBatch,
                    onOpen = { agendaReminderService?.requestOpenFromBatch(reminderBatch) },
                    onDismiss = { agendaReminderService?.dismissBanner() },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }

    }
    } // LocalDragKeys

}

@Composable
fun ExplorerContent(
    actionBarUiState: ActionBarUiState,
    focusTheEditor: (() -> Unit)? = null, // only where a click on a note takes the user into it
    onOpenDeepSearchResult: ((DeepSearchOccurrence, String) -> Unit)? = null,
    onTreeComposed: (Tree<ExplorerElement>) -> Unit = {},
) {

    val userPreferencesRepository = currentKoinScope().get<UserPreferencesRepository>()
    val userPreferences by remember(userPreferencesRepository) {
        userPreferencesRepository.userPreferencesFlow
    }.collectAsState(null)
    val sortMode = userPreferences?.sortMode ?: SortMode.Manual
    val coroutineScope = rememberCoroutineScope()

    val spacesTree by actionBarUiState.spacesTreeStateFlow.collectAsState()
    val defaultAccent by actionBarUiState.defaultAccentStateFlow.collectAsState()
    val primaryDriveEmail by actionBarUiState.primaryDriveEmailStateFlow.collectAsState()
    val secondaryDriveEmails by actionBarUiState.secondaryDriveEmailsStateFlow.collectAsState()
    val lanPeers by actionBarUiState.lanPeersStateFlow.collectAsState()
    val lanRoomStatusByUuid by actionBarUiState.lanRoomStatusStateFlow.collectAsState()
    val lanProtectedRoomUuids by actionBarUiState.lanProtectedRoomUuidsStateFlow.collectAsState()
    val lanRoomAuthRequiredByUuid by actionBarUiState.lanRoomAuthRequiredStateFlow.collectAsState()
    val spaces = remember(spacesTree) { spacesTree.spaces.map { it.space } }
    val activeSpaceIndex = remember(spaces, spacesTree.activeSpaceId) {
        spaces.indexOfFirst { it.id == spacesTree.activeSpaceId }.coerceAtLeast(0)
    }
    val activeSpace = spaces.getOrNull(activeSpaceIndex)
    // Derive the active Space's tree atomically from spacesTree so header
    // and tree can never diverge across separate StateFlow subscriptions.
    val notesTree = remember(spacesTree) {
        spacesTree.activeBranch()?.tree ?: NotesTree()
    }
    val searchFieldValueMutableStateFlow = remember { MutableStateFlow("") }
    val searchQuery by searchFieldValueMutableStateFlow.collectAsState()
    val favouritesOnly by actionBarUiState.favouritesOnlyStateFlow.collectAsState()
    val isDeepSearchActive = searchQuery.isNotBlank()
    val deepSearchCorpus = rememberGatedDeepSearchCorpus(actionBarUiState.deepSearchCorpusStateFlow, isDeepSearchActive)
    val fileInNoteTemplate = stringResource(Res.string.top_bar_search_file_in_note)
    val noteUuidByNoteId = remember(spacesTree, isDeepSearchActive) {
        if (!isDeepSearchActive) emptyMap() else spacesTree.noteUuidByNoteId()
    }
    var computedLexicalResults by remember { mutableStateOf<DeepSearchResults?>(null) }
    var hybridDeepResults by remember { mutableStateOf<DeepSearchResults?>(null) }
    LaunchedEffect(deepSearchCorpus, noteUuidByNoteId, searchQuery, fileInNoteTemplate) {
        val trimmed = searchQuery.trim()
        if (trimmed.length < 2) hybridDeepResults = null
        if (trimmed.isEmpty()) {
            computedLexicalResults = null
            return@LaunchedEffect
        }
        val formatter: (String) -> String = { noteTitle -> fileInNoteTemplate.replace("%1\$s", noteTitle) }
        // Full-text search over every note: off the UI thread
        val lexical = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            DeepSearchEngine.search(
                corpus = deepSearchCorpus,
                rawQuery = searchQuery,
                scope = DeepSearchScope.ALL_SPACES,
                maxPerNote = 1,
                attachedInNoteFormatter = formatter,
            )
        }
        computedLexicalResults = lexical
        if (trimmed.length >= 2) {
            kotlinx.coroutines.delay(140L)
            val hits = SemanticSearchBridge.searchNotesAndFiles(
                query = trimmed,
                scope = DeepSearchScope.ALL_SPACES,
                corpus = deepSearchCorpus,
                noteUuidByNoteId = noteUuidByNoteId,
                limit = 25,
            )
            hybridDeepResults = if (hits.isEmpty()) {
                null
            } else {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    DeepSearchHybridMerger.merge(
                        lexical = lexical,
                        semanticHits = hits,
                        corpus = deepSearchCorpus,
                        noteUuidByNoteId = noteUuidByNoteId,
                        scope = DeepSearchScope.ALL_SPACES,
                        maxTotal = 60,
                        attachedInNoteFormatter = formatter,
                    )
                }
            }
        }
    }
    // Only results of the query now typed are shown; until they arrive there are none
    val currentLexicalResults = computedLexicalResults?.takeIf { searchQuery.isNotBlank() && it.query == searchQuery }
    val isSearchPending = searchQuery.isNotBlank() && currentLexicalResults == null
    val lexicalDeepResults = currentLexicalResults
        ?: remember(searchQuery, deepSearchCorpus.lockedContainerCountAll) {
            DeepSearchResults(query = searchQuery, lockedContainerCount = deepSearchCorpus.lockedContainerCountAll)
        }
    val explorerDeepResults = remember(lexicalDeepResults, hybridDeepResults, searchQuery) {
        hybridDeepResults?.takeIf { it.query == searchQuery } ?: lexicalDeepResults
    }
    val effectiveMatchingNoteIds = remember(explorerDeepResults, spacesTree, favouritesOnly) {
        if (!favouritesOnly) explorerDeepResults.matchingNoteIds
        else {
            val favIds = spacesTree.favouritesOnly().spaces
                .flatMapTo(HashSet()) { branch -> branch.tree.allNotes().map { it.id } }
            explorerDeepResults.matchingNoteIds intersect favIds
        }
    }
    var expandedFoldersBeforeSearch by remember { mutableStateOf<Set<String>?>(null) }
    var hasRestoredOpenFolders by remember(activeSpace?.id) { mutableStateOf(false) }
    // The search and the favourites filter both narrow each level of the tree
    val displayedElements = remember(notesTree, searchQuery, favouritesOnly, effectiveMatchingNoteIds) {
        explorerElementsOf(
            (if (favouritesOnly) notesTree.favouritesOnly() else notesTree)
                .matching(searchQuery, ::matchesExplorerQuery, effectiveMatchingNoteIds)
        )
    }
    val filteredSpacesTree = remember(spacesTree, searchQuery, favouritesOnly, effectiveMatchingNoteIds) {
        val favFiltered = if (favouritesOnly) spacesTree.favouritesOnly() else spacesTree
        if (searchQuery.isEmpty()) favFiltered
        else favFiltered.matching(searchQuery, ::matchesExplorerQuery, effectiveMatchingNoteIds)
    }
    val matchingSpaceIds = remember(filteredSpacesTree) {
        filteredSpacesTree.nonEmptyBranches().mapTo(HashSet()) { it.space.id }
    }
    val isFiltered = searchQuery.isNotEmpty() || favouritesOnly
    val isPicking by actionBarUiState.explorerPickingStateFlow.collectAsState()
    // A filter that changes leaves no row selected out of sight
    LaunchedEffect(searchQuery, favouritesOnly) {
        if (actionBarUiState.explorerSelectionStateFlow.value.isNotEmpty()) {
            actionBarUiState.onActionClick(ActionBarAction.SetExplorerSelection(emptySet()))
        }
    }
    val explorerTree = ExplorerTree(displayedElements, showDates = sortMode == SortMode.Date)
    val listState = rememberLazyListState()
    onTreeComposed(explorerTree)

    // The containers and folders left by a filter open by themselves; once no filter is on, the
    // open/closed state from before comes back
    fun rememberOpenFolders() {
        if (expandedFoldersBeforeSearch == null) expandedFoldersBeforeSearch = explorerTree.openKeys()
    }
    LaunchedEffect(activeSpace?.id, isFiltered, displayedElements, userPreferences) {
        val prefs = userPreferences ?: return@LaunchedEffect

        if (!hasRestoredOpenFolders) {
            if (notesTree.containers.isNotEmpty() || notesTree.folders.isNotEmpty()) {
                // An id of a container or a folder deleted since is left out
                val validStoredKeys = prefs.explorerOpenFolderIds.split(",").map { it.trim() }.toSet() intersect notesTree.branchKeys()
                hasRestoredOpenFolders = true
                if (isFiltered) {
                    expandedFoldersBeforeSearch = validStoredKeys
                    explorerTree.expandUntil(EXPLORER_BRANCH_DEPTH)
                } else {
                    // Out of this effect, which a new emission restarts: the folders of the
                    // containers open a frame later, and must not be left half done. Every row
                    // starts closed, so none is closed here: one the user opened before the
                    // preferences were read, or before this launch runs, stays open
                    coroutineScope.launch { explorerTree.openOnly(validStoredKeys, closeTheOthers = false) }
                }
            }
        } else {
            if (isFiltered) {
                explorerTree.expandUntil(EXPLORER_BRANCH_DEPTH)
            } else if (expandedFoldersBeforeSearch != null) {
                val toExpand = expandedFoldersBeforeSearch!!
                expandedFoldersBeforeSearch = null
                coroutineScope.launch { explorerTree.openOnly(toExpand) }
            }
        }
    }

    // Write the open containers and folders to the preferences whenever the user opens or closes
    // one, preserving open branches in other Spaces, only while no filter is on
    val latestSpacesTree by rememberUpdatedState(spacesTree)
    val latestNotesTree by rememberUpdatedState(notesTree)
    val latestUserPreferences by rememberUpdatedState(userPreferences)
    LaunchedEffect(activeSpace?.id, hasRestoredOpenFolders, isFiltered) {
        if (!hasRestoredOpenFolders || isFiltered) return@LaunchedEffect
        var previousOpenKeys: Set<String>? = null
        snapshotFlow { explorerTree.openKeys() }.collect { openKeys ->
            if (previousOpenKeys == null) {
                previousOpenKeys = openKeys
            } else if (openKeys != previousOpenKeys) {
                previousOpenKeys = openKeys
                val currentSpaceBranchKeys = latestNotesTree.branchKeys()
                val allKnownBranchKeys = latestSpacesTree.spaces.flatMapTo(HashSet()) { it.tree.branchKeys() }
                val storedKeys = latestUserPreferences?.explorerOpenFolderIds
                    ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()
                val preservedOtherSpaceKeys = if (allKnownBranchKeys.isEmpty()) emptySet()
                else (storedKeys intersect allKnownBranchKeys) - currentSpaceBranchKeys
                val mergedKeys = preservedOtherSpaceKeys + openKeys
                val (containerKeys, folderKeys) = mergedKeys.partition { it.startsWith("c") }
                userPreferencesRepository.setExplorerOpenFolderIds(
                    folderIds = folderKeys.mapNotNull { it.toLongOrNull() }.toSet(),
                    containerIds = containerKeys.mapNotNull { it.drop(1).toLongOrNull() }.toSet(),
                )
            }
        }
    }

    // Read by the events below, which are collected once for all
    val currentElements by rememberUpdatedState(displayedElements)

    // Each row from the root down is opened in turn: what a row holds joins the tree once it is
    // open. A row the filters hide stops the way there. The last row reached is highlighted
    suspend fun focus(keys: List<String>) {
        var target: Node<ExplorerElement>? = null
        for (key in keys) {
            if (!currentElements.holdsKey(key)) break
            val node = snapshotFlow { explorerTree.nodes.firstOrNull { it.content.key == key } }.first { it != null }!!
            explorerTree.expandNode(node)
            target = node
        }
        if (target == null) return
        explorerTree.clearSelection()
        explorerTree.selectNode(target)
        val index = explorerTree.nodes.indexOf(target)
        if (index >= 0) listState.scrollToItem(index)
    }

    LaunchedEffect(true) {

        actionBarUiState.explorerEventSharedFlow.collectLatest { event ->
            when (event) {
                ExplorerEvent.ExpandAllExplorerItems -> explorerTree.expandUntil(EXPLORER_BRANCH_DEPTH)
                ExplorerEvent.CollapseAllExplorerItems -> explorerTree.collapseAll()
                ExplorerEvent.UnselectNode -> explorerTree.clearSelection()
                is ExplorerEvent.FocusElement -> {
                    // Until then the row may still be found at its old place
                    if (event.waitsForThePlace) withTimeoutOrNull(2_000) { snapshotFlow { currentElements }.first { it.holdsPath(event.keys) } }
                    focus(event.keys)
                }
                is ExplorerEvent.ExpandOnceOpen -> withTimeoutOrNull(2_000) {
                    snapshotFlow { explorerTree.nodes.firstOrNull { it.content.key == event.key && it is BranchNode } }.first { it != null }
                }?.let { explorerTree.expandNode(it) }
            }
        }

    }

    // A note a tab's menu asked to show: the explorer may have just opened for it, so its tree
    // is waited for, a moment at most
    val noteToReveal by actionBarUiState.noteToRevealStateFlow.collectAsState()
    LaunchedEffect(noteToReveal) {
        val keys = noteToReveal ?: return@LaunchedEffect
        withTimeoutOrNull(2_000) { snapshotFlow { currentElements }.first { it.holdsKey(keys.first()) } }
        focus(keys)
        actionBarUiState.onNoteRevealed()
    }

    val isTouch = com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch.current ?: !platformIsDesktop()
    val sharedDrag = LocalExplorerDrag.current ?: remember { ExplorerDrag() }

    val explorerInsetShape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (!isTouch) {
                    Modifier
                        .clip(explorerInsetShape)
                        .background(Notee.colors.windowBg, explorerInsetShape)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                } else {
                    Modifier
                }
            ),
    ) {
        if (isTouch) {
            MobileExplorerHeaderAndSearch(
                searchQuery = searchQuery,
                onSearchQueryChange = { newQuery ->
                    if (newQuery.isNotEmpty()) rememberOpenFolders()
                    searchFieldValueMutableStateFlow.value = newQuery
                },
                sortMode = sortMode,
                onSortModeChange = { nextSort ->
                    coroutineScope.launch { userPreferencesRepository.setSortMode(nextSort) }
                },
                favouritesOnly = favouritesOnly,
                onToggleFavouritesOnly = {
                    if (!favouritesOnly) rememberOpenFolders()
                    actionBarUiState.onToggleFavouritesOnly()
                },
            )
        } else {
            ExplorerSearchAndSortRow(
                searchQuery = searchQuery,
                onSearchQueryChange = { newQuery ->
                    if (newQuery.isNotEmpty()) rememberOpenFolders()
                    searchFieldValueMutableStateFlow.value = newQuery
                },
                sortMode = sortMode,
                onSortModeChange = { nextSort ->
                    coroutineScope.launch { userPreferencesRepository.setSortMode(nextSort) }
                },
                favouritesOnly = favouritesOnly,
                onToggleFavouritesOnly = {
                    if (!favouritesOnly) rememberOpenFolders()
                    actionBarUiState.onToggleFavouritesOnly()
                },
                isTouch = false,
            )

            ResponsiveToolbar(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                responsiveToolbarStyle = ResponsiveToolbarStyle(
                    iconSize = SmallIconSize,
                    iconTint = Notee.colors.icon,
                    spacerTint = MaterialTheme.colorScheme.outline,
                    backgroundIconColor = Notee.colors.controlRestBg,
                    iconTintAccent = Notee.colors.accent,
                    backgroundIconAccentColor = Notee.colors.selectedBg,
                    toolbarPadding = SmallPadding,
                    backgroundToolbarColor = Color.Transparent,
                    scrollbarStyle = DefaultToolbarScrollbarStyle().copy(
                        thumbStyle = ThumbStyle(
                            shape = RoundedCornerShape(4.dp),
                            unhoverColor = Notee.colors.accent,
                            hoverColor = Notee.colors.accent,
                        )
                    )
                ),
                contentAlignment = Alignment.CenterEnd,
                isTouch = false,
                items = actionBarUiState.explorerToolItem,
            )
        }

        val spaceCardShape = RoundedCornerShape(10.dp)
        val cardModifier = Modifier
            .fillMaxSize()
            .padding(bottom = if (isPicking) ExplorerSelectionBarRoom else 0.dp)
            .let {
                if (!isTouch) {
                    it.clip(spaceCardShape)
                        .background(Notee.colors.cardBg, spaceCardShape)
                        .border(1.dp, Notee.colors.cardBorder, spaceCardShape)
                } else {
                    it.background(Notee.colors.cardBg)
                }
            }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) {
            if (spaces.isEmpty()) {
                Box(modifier = cardModifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    BonsaiContent(
                        modifier = Modifier,
                        tree = explorerTree,
                        actionBarUiState = actionBarUiState,
                        listState = listState,
                        focusTheEditor = focusTheEditor,
                        showDates = sortMode == SortMode.Date,
                        drag = sharedDrag,
                    )
                    if (isFiltered && displayedElements.isEmpty() && !isSearchPending) {
                        Text(
                            text = stringResource(
                                if (searchQuery.isEmpty()) Res.string.explorer_no_favourite else Res.string.explorer_search_no_result
                            ),
                            modifier = Modifier.padding(MediumPadding),
                            style = NoteeStyle(),
                            color = Notee.colors.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                val activeSpaceEntity = activeSpace!!
                sharedDrag.activeSpaceId = activeSpaceEntity.id
                sharedDrag.onDropToSpace = { rows, targetId ->
                    actionBarUiState.onActionClick(ActionBarAction.DropExplorerItemsOnSpace(rows, targetId))
                }
                var resyncPagerRequest by remember { mutableStateOf(0) }

                val installedBrowsers by actionBarUiState.installedBrowsersStateFlow.collectAsState()
                val linkBrowserOverrides by actionBarUiState.linkBrowserOverridesStateFlow.collectAsState()

                Column(cardModifier) {
                    ExplorerSpaceHeader(
                        space = activeSpaceEntity,
                        spaceIndex = activeSpaceIndex,
                        defaultAccent = defaultAccent,
                        canDelete = spaces.size > 1,
                        primaryDriveEmail = primaryDriveEmail,
                        secondaryDriveEmails = secondaryDriveEmails,
                        onRename = { actionBarUiState.onActionClick(ActionBarAction.RenameSpace(activeSpaceEntity.id)) },
                        onSetAccentColor = { actionBarUiState.onActionClick(ActionBarAction.SetSpaceAccentColor(activeSpaceEntity.id, it)) },
                        onSetDriveAccount = { actionBarUiState.onActionClick(ActionBarAction.SetSpaceDriveAccount(activeSpaceEntity.id, it)) },
                        onAddSecondaryDriveAccount = { actionBarUiState.onActionClick(ActionBarAction.AddSecondaryDriveAccountForSpace(activeSpaceEntity.id)) },
                        onDownloadZip = { actionBarUiState.onActionClick(ActionBarAction.DownloadSpaceZip(activeSpaceEntity.id)) },
                        onDelete = { actionBarUiState.onActionClick(ActionBarAction.DeleteSpace(activeSpaceEntity.id)) },
                        lanStatus = lanRoomStatusByUuid[activeSpaceEntity.uuid],
                        onLeaveLanSpace = { actionBarUiState.onActionClick(ActionBarAction.LeaveLanSpace(activeSpaceEntity.id)) },
                        isLanProtected = activeSpaceEntity.uuid in lanProtectedRoomUuids,
                        lanAuthRequired = lanRoomAuthRequiredByUuid[activeSpaceEntity.uuid],
                        onManageLanPassword = { actionBarUiState.onActionClick(ActionBarAction.ManageLanSpacePassword(activeSpaceEntity.id)) },
                        onUnlockLanSpace = { actionBarUiState.onActionClick(ActionBarAction.UnlockLanSpace(activeSpaceEntity.id)) },
                        installedBrowsers = installedBrowsers,
                        linkBrowserOverrides = linkBrowserOverrides,
                        onSetLinkBrowser = { choice ->
                            actionBarUiState.onActionClick(ActionBarAction.SetLinkBrowser(LinkBrowserScope.SPACE, activeSpaceEntity.uuid, choice))
                        },
                    )
                    val pullToRefreshState = rememberPullToRefreshState()
                    var isPullRefreshing by remember { mutableStateOf(false) }
                    val isDriveSyncAvailable by actionBarUiState.isDriveSyncAvailableStateFlow.collectAsState()
                    val isDriveSyncing by actionBarUiState.isDriveSyncingStateFlow.collectAsState()
                    val canPullToSync = isTouch && isDriveSyncAvailable && !isPicking && sharedDrag.dragged == null

                    LaunchedEffect(isDriveSyncAvailable) {
                        if (!isDriveSyncAvailable) isPullRefreshing = false
                    }
                    LaunchedEffect(isPullRefreshing, isDriveSyncing) {
                        if (!isPullRefreshing) return@LaunchedEffect
                        if (!isDriveSyncing) {
                            delay(350L)
                            if (!actionBarUiState.isDriveSyncingStateFlow.value) {
                                isPullRefreshing = false
                            }
                        }
                    }

                    @OptIn(ExperimentalMaterial3Api::class)
                    fun Modifier.explorerPullToRefresh(enabled: Boolean): Modifier =
                        if (canPullToSync || isPullRefreshing) {
                            this.pullToRefresh(
                                isRefreshing = isPullRefreshing,
                                state = pullToRefreshState,
                                enabled = enabled,
                                onRefresh = {
                                    isPullRefreshing = true
                                    actionBarUiState.onActionClick(ActionBarAction.SyncDriveNow)
                                },
                            )
                        } else {
                            this
                        }

                    @OptIn(ExperimentalMaterial3Api::class)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .clipToBounds(),
                    ) {
                        val hasOtherSpaceMatches = isFiltered && filteredSpacesTree.spaces.any {
                            it.space.id != activeSpaceEntity.id && !it.tree.isEmpty()
                        }
                        val hasSharedMatches = searchQuery.isNotBlank() && !favouritesOnly &&
                            explorerDeepResults.groups.any { it.isSharedWithMe }
                        // While a search runs, the list keeps the layout it had
                        val crossSpaceLayout = remember { booleanArrayOf(false) }
                        if (!isSearchPending) crossSpaceLayout[0] = hasOtherSpaceMatches || hasSharedMatches
                        val showCrossSpaceList = hasOtherSpaceMatches || hasSharedMatches ||
                            (isSearchPending && crossSpaceLayout[0])
                        if (isFiltered && showCrossSpaceList) {
                            Box(Modifier.fillMaxSize().explorerPullToRefresh(canPullToSync)) {
                                UnifiedCrossSpaceMatchesList(
                                    spacesTree = filteredSpacesTree,
                                    activeSpaceId = activeSpaceEntity.id,
                                    defaultAccent = defaultAccent,
                                    searchQuery = searchQuery,
                                    isTouch = isTouch,
                                    deepResults = explorerDeepResults,
                                    includeSharedWithMe = !favouritesOnly,
                                    onSelectNote = { spaceId, noteId ->
                                        actionBarUiState.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(spaceId, noteId))
                                        if (isTouch) actionBarUiState.onActionClick(ActionBarAction.CloseDrawer)
                                    },
                                    onSelectOccurrence = { occ ->
                                        if (onOpenDeepSearchResult != null) {
                                            val effectiveQuery = if (occ.kind == DeepSearchResultKind.FILE) {
                                                occ.fileDisplayName ?: searchQuery
                                            } else {
                                                searchQuery
                                            }
                                            onOpenDeepSearchResult(occ, effectiveQuery)
                                        } else if (occ.spaceId != null) {
                                            actionBarUiState.onActionClick(ActionBarAction.SelectSpaceAndOpenNote(occ.spaceId!!, occ.noteId))
                                        } else {
                                            actionBarUiState.onActionClick(ActionBarAction.OpenSharedNote(occ.noteId))
                                        }
                                        if (isTouch) actionBarUiState.onActionClick(ActionBarAction.CloseDrawer)
                                    },
                                )
                            }
                        } else if (isFiltered) {
                            Box(Modifier.fillMaxSize().explorerPullToRefresh(canPullToSync)) {
                                if (displayedElements.isEmpty() && !isSearchPending) {
                                    Text(
                                        text = stringResource(
                                            if (searchQuery.isEmpty()) Res.string.explorer_no_favourite else Res.string.explorer_search_no_result
                                        ),
                                        modifier = Modifier.padding(MediumPadding),
                                        style = NoteeStyle(),
                                        color = Notee.colors.textMuted,
                                        maxLines = 1,
                                    )
                                } else {
                                    BonsaiContent(
                                        modifier = Modifier,
                                        tree = explorerTree,
                                        actionBarUiState = actionBarUiState,
                                        listState = listState,
                                        focusTheEditor = focusTheEditor,
                                        showDates = sortMode == SortMode.Date,
                                        spaces = spaces,
                                        activeSpaceId = activeSpaceEntity.id,
                                        drag = sharedDrag,
                                    )
                                }
                            }
                        } else if (spaces.size == 1) {
                            // Skip HorizontalPager + pager snapshotFlow effects when a single Space exists.
                            Box(Modifier.fillMaxSize().explorerPullToRefresh(canPullToSync)) {
                                BonsaiContent(
                                    modifier = Modifier,
                                    tree = explorerTree,
                                    actionBarUiState = actionBarUiState,
                                    listState = listState,
                                    focusTheEditor = focusTheEditor,
                                    showDates = sortMode == SortMode.Date,
                                    spaces = spaces,
                                    activeSpaceId = activeSpaceEntity.id,
                                    drag = sharedDrag,
                                    isActivePage = true,
                                )
                            }
                        } else {
                            // Kept inside the unfiltered multi-Space branch so clearing a filter always
                            // re-initializes directly on activeSpaceIndex rather than a detached stale PagerState.
                            val pagerState = rememberPagerState(initialPage = activeSpaceIndex) { spaces.size }
                            val latestSpaces by rememberUpdatedState(spaces)
                            val latestActiveSpaceId by rememberUpdatedState(activeSpaceEntity.id)
                            val latestActiveSpaceIndex by rememberUpdatedState(activeSpaceIndex)
                            var lastSyncedSpaceId by remember { mutableStateOf(activeSpaceEntity.id) }
                            var lastSyncedSpaceIndex by remember { mutableStateOf(activeSpaceIndex) }
                            var pendingProgrammaticPage by remember { mutableStateOf<Int?>(null) }
                            if (activeSpaceEntity.id != lastSyncedSpaceId || activeSpaceIndex != lastSyncedSpaceIndex) {
                                lastSyncedSpaceId = activeSpaceEntity.id
                                lastSyncedSpaceIndex = activeSpaceIndex
                                val pagerAlreadyAtTarget = pagerState.currentPage == activeSpaceIndex &&
                                    pagerState.settledPage == activeSpaceIndex &&
                                    pagerState.currentPageOffsetFraction == 0f
                                pendingProgrammaticPage = if (pagerAlreadyAtTarget) null else activeSpaceIndex
                            }

                            // Programmatic Space changes (pills, shortcuts, collapsed rail, startup, reorder) -> pager
                            LaunchedEffect(activeSpaceIndex, spaces.size, resyncPagerRequest, pagerState) {
                                if (activeSpaceIndex !in spaces.indices) return@LaunchedEffect
                                val pageSize = snapshotFlow { pagerState.layoutInfo.pageSize }.first { it > 0 }
                                val needsMove = pagerState.currentPage != activeSpaceIndex ||
                                    pagerState.settledPage != activeSpaceIndex ||
                                    pagerState.currentPageOffsetFraction != 0f
                                if (!needsMove) {
                                    if (pendingProgrammaticPage == activeSpaceIndex) pendingProgrammaticPage = null
                                    return@LaunchedEffect
                                }
                                pendingProgrammaticPage = activeSpaceIndex
                                try {
                                    // Snap while DesktopActionBar is still expanding from 0.dp so growing
                                    // pageSize cannot leave a fractional scroll offset between Spaces.
                                    if (pageSize < 120) {
                                        pagerState.scrollToPage(activeSpaceIndex)
                                    } else {
                                        pagerState.animateScrollToPage(activeSpaceIndex)
                                    }
                                } catch (cancelled: CancellationException) {
                                    currentCoroutineContext().ensureActive()
                                } finally {
                                    val stillTargeted = currentCoroutineContext().isActive &&
                                        latestActiveSpaceIndex == activeSpaceIndex &&
                                        activeSpaceIndex in latestSpaces.indices
                                    if (stillTargeted && !pagerState.isScrollInProgress &&
                                        (pagerState.settledPage != activeSpaceIndex || pagerState.currentPageOffsetFraction != 0f)
                                    ) {
                                        runCatching { pagerState.scrollToPage(activeSpaceIndex) }
                                    }
                                    if (pendingProgrammaticPage == activeSpaceIndex) {
                                        pendingProgrammaticPage = null
                                    }
                                }
                            }

                            // User swipes / trackpad horizontal scrolls -> active Space, and snap any layout-resize drift
                            LaunchedEffect(pagerState) {
                                snapshotFlow {
                                    PagerSettleSnapshot(
                                        settledPage = pagerState.settledPage,
                                        currentPage = pagerState.currentPage,
                                        isScrollInProgress = pagerState.isScrollInProgress,
                                        offsetFraction = pagerState.currentPageOffsetFraction,
                                        pageSize = pagerState.layoutInfo.pageSize,
                                    )
                                }.collectLatest { snap ->
                                    if (snap.isScrollInProgress || snap.pageSize <= 0) return@collectLatest
                                    val pending = pendingProgrammaticPage
                                    if (pending != null) {
                                        if (snap.settledPage == pending && snap.offsetFraction == 0f) {
                                            pendingProgrammaticPage = null
                                        }
                                        return@collectLatest
                                    }
                                    val target = latestSpaces.getOrNull(snap.settledPage) ?: return@collectLatest
                                    if (target.id != latestActiveSpaceId) {
                                        actionBarUiState.onActionClick(ActionBarAction.SelectSpace(target.id))
                                    } else if (snap.currentPage != snap.settledPage || snap.offsetFraction != 0f) {
                                        delay(120L)
                                        runCatching { pagerState.scrollToPage(snap.settledPage) }
                                    }
                                }
                            }

                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                userScrollEnabled = sharedDrag.dragged == null,
                                key = { spaces.getOrNull(it)?.id ?: it },
                            ) { pageIndex ->
                                val pageBranch = spacesTree.spaces.getOrNull(pageIndex) ?: return@HorizontalPager
                                if (pageBranch.space.id == activeSpaceEntity.id) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .explorerPullToRefresh(canPullToSync && !pagerState.isScrollInProgress),
                                    ) {
                                        BonsaiContent(
                                            modifier = Modifier,
                                            tree = explorerTree,
                                            actionBarUiState = actionBarUiState,
                                            listState = listState,
                                            focusTheEditor = focusTheEditor,
                                            showDates = sortMode == SortMode.Date,
                                            spaces = spaces,
                                            activeSpaceId = activeSpaceEntity.id,
                                            drag = sharedDrag,
                                            isActivePage = true,
                                        )
                                    }
                                } else {
                                    val pageElements = remember(pageBranch.tree) { explorerElementsOf(pageBranch.tree) }
                                    val pageTree = ExplorerTree(pageElements, showDates = sortMode == SortMode.Date)
                                    BonsaiContent(
                                        modifier = Modifier,
                                        tree = pageTree,
                                        actionBarUiState = actionBarUiState,
                                        listState = rememberLazyListState(),
                                        focusTheEditor = focusTheEditor,
                                        showDates = sortMode == SortMode.Date,
                                        spaces = spaces,
                                        activeSpaceId = pageBranch.space.id,
                                        drag = remember { ExplorerDrag() },
                                        isActivePage = false,
                                    )
                                }
                            }
                        }

                        if (canPullToSync || isPullRefreshing) {
                            @OptIn(ExperimentalMaterial3Api::class)
                            PullToRefreshDefaults.Indicator(
                                state = pullToRefreshState,
                                isRefreshing = isPullRefreshing,
                                containerColor = Notee.colors.cardBg,
                                color = Notee.colors.accent,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }

                    ExplorerSpaceStrip(
                        spaces = spaces,
                        activeSpaceId = activeSpaceEntity.id,
                        defaultAccent = defaultAccent,
                        matchingSpaceIds = matchingSpaceIds,
                        isFiltered = isFiltered,
                        isTouch = isTouch,
                        explorerDrag = sharedDrag,
                        primaryDriveEmail = primaryDriveEmail,
                        secondaryDriveEmails = secondaryDriveEmails,
                        onSelectSpace = { spaceId ->
                            if (spaceId == activeSpaceEntity.id) {
                                resyncPagerRequest++
                            } else {
                                actionBarUiState.onActionClick(ActionBarAction.SelectSpace(spaceId))
                            }
                        },
                        onCreateSpace = { actionBarUiState.onActionClick(ActionBarAction.CreateNewSpace) },
                        onReorderSpaces = { actionBarUiState.onActionClick(ActionBarAction.ReorderSpaces(it)) },
                        onRenameSpace = { actionBarUiState.onActionClick(ActionBarAction.RenameSpace(it)) },
                        onSetAccentColor = { id, c -> actionBarUiState.onActionClick(ActionBarAction.SetSpaceAccentColor(id, c)) },
                        onSetDriveAccount = { id, email -> actionBarUiState.onActionClick(ActionBarAction.SetSpaceDriveAccount(id, email)) },
                        onAddSecondaryDriveAccount = { actionBarUiState.onActionClick(ActionBarAction.AddSecondaryDriveAccountForSpace(it)) },
                        onDownloadSpaceZip = { actionBarUiState.onActionClick(ActionBarAction.DownloadSpaceZip(it)) },
                        onDeleteSpace = { actionBarUiState.onActionClick(ActionBarAction.DeleteSpace(it)) },
                        lanPeers = lanPeers,
                        lanRoomStatusByUuid = lanRoomStatusByUuid,
                        lanProtectedRoomUuids = lanProtectedRoomUuids,
                        lanRoomAuthRequiredByUuid = lanRoomAuthRequiredByUuid,
                        onCreateLanSpace = { actionBarUiState.onActionClick(ActionBarAction.CreateLanSpace(it)) },
                        onJoinLanRoom = { room, peer -> actionBarUiState.onActionClick(ActionBarAction.JoinLanRoom(room, peer)) },
                        onLeaveLanSpace = { actionBarUiState.onActionClick(ActionBarAction.LeaveLanSpace(it)) },
                        onManageLanPassword = { actionBarUiState.onActionClick(ActionBarAction.ManageLanSpacePassword(it)) },
                        onUnlockLanSpace = { actionBarUiState.onActionClick(ActionBarAction.UnlockLanSpace(it)) },
                        installedBrowsers = installedBrowsers,
                        linkBrowserOverrides = linkBrowserOverrides,
                        onSetSpaceLinkBrowser = { spaceUuid, choice ->
                            actionBarUiState.onActionClick(ActionBarAction.SetLinkBrowser(LinkBrowserScope.SPACE, spaceUuid, choice))
                        },
                    )
                }
            }

            if (isPicking) {
                ExplorerSelectionBar(
                    actionBarUiState,
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = ExplorerSelectionBarGap).padding(bottom = ExplorerSelectionBarGap),
                )
            }
        }

        val sharedWithMeTree by actionBarUiState.sharedWithMeTreeStateFlow.collectAsState()
        val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
        val isSyncingShared by actionBarUiState.isSyncingSharedStateFlow.collectAsState()
        val openNoteId by actionBarUiState.openNoteIdStateFlow.collectAsState()
        if (!isPicking) {
            com.melanoxy.noteelus.feature.shell.drive.SharedWithMeSection(
                tree = sharedWithMeTree,
                isDriveConnected = isDriveConnected,
                isSyncing = isSyncingShared,
                openNoteId = openNoteId,
                onOpenNote = { noteId ->
                    actionBarUiState.onActionClick(ActionBarAction.OpenSharedNote(noteId))
                },
                onSyncAll = { actionBarUiState.onActionClick(ActionBarAction.SyncAllSharedLinks) },
                onSyncLink = { linkId -> actionBarUiState.onActionClick(ActionBarAction.SyncSharedLink(linkId)) },
                onOpenConnectDialog = { actionBarUiState.onActionClick(ActionBarAction.OpenConnectSharedLinkDialog) },
                onCopyShareUrl = { url -> actionBarUiState.onActionClick(ActionBarAction.CopyPublicShareUrl(url)) },
                onCopyCollaboratorReturnLink = { linkId -> actionBarUiState.onActionClick(ActionBarAction.CopyCollaboratorReturnLink(linkId)) },
                onDuplicateLinkToSpace = { linkId -> actionBarUiState.onActionClick(ActionBarAction.DuplicateSharedItemToSpace(linkId)) },
                onDuplicateNoteToSpace = { noteId -> actionBarUiState.onActionClick(ActionBarAction.DuplicateSharedNoteToSpace(noteId)) },
                onDisconnectLink = { linkId -> actionBarUiState.onActionClick(ActionBarAction.DisconnectSharedLink(linkId)) },
            )
        }
    }

}

@Composable
private fun UnifiedCrossSpaceMatchesList(
    spacesTree: com.melanoxy.noteelus.core.database.model.SpacesTree,
    activeSpaceId: Long,
    defaultAccent: AccentColor,
    searchQuery: String,
    isTouch: Boolean,
    deepResults: DeepSearchResults,
    includeSharedWithMe: Boolean,
    onSelectNote: (spaceId: Long, noteId: Long) -> Unit,
    onSelectOccurrence: (DeepSearchOccurrence) -> Unit,
) {
    val active = spacesTree.spaces.firstOrNull { it.space.id == activeSpaceId && !it.tree.isEmpty() }
    val others = spacesTree.spaces.filter { it.space.id != activeSpaceId && !it.tree.isEmpty() }
    val ordered = listOfNotNull(active) + others
    val spaceIndexMap = spacesTree.spaces.withIndex().associate { (i, b) -> b.space.id to i }
    val highlightColor = Notee.colors.accent
    val highlightBg = Notee.colors.accent.copy(alpha = 0.14f)
    val occByNoteId = remember(deepResults) {
        deepResults.groups.flatMap { it.occurrences }.groupBy { it.noteId }
    }
    val sharedGroup = remember(deepResults, includeSharedWithMe) {
        if (includeSharedWithMe) deepResults.groups.firstOrNull { it.isSharedWithMe } else null
    }
    LazyColumn(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        ordered.forEach { branch ->
            val idx = spaceIndexMap[branch.space.id] ?: 0
            val dotColor = accentColorOf(branch.space.accentColor ?: defaultAccent)
            item(key = "space-hdr-${branch.space.id}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(dotColor.copy(alpha = if (Notee.colors.isDark) 0.12f else 0.08f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpaceDotAndNumber(number = idx + 1, color = dotColor, isActive = true)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = branch.space.name,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (branch.space.isLanSpace) {
                        Text(
                            text = " · LAN",
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else branch.space.displayDriveAccountEmail?.let { email ->
                        Text(
                            text = " · $email",
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val matchedNotes = branch.tree.allNotes()
            items(matchedNotes, key = { "match-${branch.space.id}-${it.id}" }) { note ->
                val placeLabel = buildString {
                    val containerName = branch.tree.containers.firstOrNull { c ->
                        c.notes.any { it.id == note.id } || c.folders.any { f -> f.notes.any { it.id == note.id } }
                    }?.container?.name
                    val folderName = (branch.tree.containers.flatMap { it.folders } + branch.tree.folders)
                        .firstOrNull { f -> f.notes.any { it.id == note.id } }?.folder?.name
                    listOfNotNull(containerName, folderName).joinToString(" / ").let { append(it) }
                }
                val occ = occByNoteId[note.id]?.firstOrNull()
                val rawTitle = note.title.ifBlank { stringResource(Res.string.file_name_untitled) }
                val highlightedTitle = remember(rawTitle, searchQuery, highlightColor, highlightBg) {
                    buildDeepSearchHighlightedText(rawTitle, searchQuery, highlightColor, highlightBg)
                }
                val showSnippet = searchQuery.isNotBlank() && occ != null && occ.snippet.isNotBlank()
                val highlightedSnippet = remember(occ?.snippet, searchQuery, highlightColor, highlightBg) {
                    occ?.snippet?.let { buildDeepSearchHighlightedText(it, searchQuery, highlightColor, highlightBg) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (occ != null && searchQuery.isNotBlank()) onSelectOccurrence(occ)
                            else onSelectNote(branch.space.id, note.id)
                        }
                        .padding(horizontal = 14.dp, vertical = if (isTouch) 10.dp else 5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = noteIconVector(note.icon),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Notee.colors.textMuted,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = highlightedTitle,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (placeLabel.isNotEmpty()) {
                            Text(
                                text = " · $placeLabel",
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    if (showSnippet && highlightedSnippet != null) {
                        Text(
                            text = highlightedSnippet,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 21.dp, top = 1.dp),
                        )
                    }
                }
            }
        }
        if (sharedGroup != null && sharedGroup.occurrences.isNotEmpty()) {
            val sharedDot = accentColorOf(AccentColor.Green)
            item(key = "space-hdr-shared") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(sharedDot.copy(alpha = if (Notee.colors.isDark) 0.12f else 0.08f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).background(sharedDot, CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = sharedGroup.spaceName,
                        style = NoteeStyle().copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            items(sharedGroup.occurrences, key = { "shared-${it.id}" }) { occ ->
                val displayTitle = if (occ.kind == DeepSearchResultKind.FILE) {
                    occ.fileDisplayName ?: occ.noteTitle
                } else {
                    occ.noteTitle
                }
                val highlightedTitle = remember(displayTitle, searchQuery, highlightColor, highlightBg) {
                    buildDeepSearchHighlightedText(displayTitle, searchQuery, highlightColor, highlightBg)
                }
                val highlightedSnippet = remember(occ.snippet, searchQuery, highlightColor, highlightBg) {
                    buildDeepSearchHighlightedText(occ.snippet, searchQuery, highlightColor, highlightBg)
                }
                val icon = when (occ.kind) {
                    DeepSearchResultKind.FILE -> {
                        if (occ.fileDisplayName?.endsWith(".pdf", ignoreCase = true) == true) ActionbarIconPack.FileTypePdf
                        else ActionbarIconPack.FileDescription
                    }
                    DeepSearchResultKind.NOTE -> noteIconVector(occ.noteIcon)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectOccurrence(occ) }
                        .padding(horizontal = 14.dp, vertical = if (isTouch) 10.dp else 5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Notee.colors.textMuted,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = highlightedTitle,
                            style = NoteeStyle().copy(fontSize = 12.5.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (occ.pathLabel.isNotEmpty()) {
                            Text(
                                text = " · ${occ.pathLabel}",
                                style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (occ.kind == DeepSearchResultKind.FILE && occ.filePageNumber != null) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(Res.string.top_bar_search_page_badge, occ.filePageNumber!!),
                                style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.13f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        if (occ.isSemanticOnly) {
                            Spacer(Modifier.width(6.dp))
                            val badgeRes = when (occ.semanticModality) {
                                SemanticModality.IMAGE, SemanticModality.VIDEO -> Res.string.semantic_badge_visual
                                SemanticModality.AUDIO -> Res.string.semantic_badge_audio
                                else -> Res.string.semantic_badge_text
                            }
                            Text(
                                text = stringResource(badgeRes),
                                style = NoteeStyle().copy(fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = Notee.colors.accent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Notee.colors.accent.copy(alpha = 0.13f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (occ.snippet.isNotBlank()) {
                        Text(
                            text = highlightedSnippet,
                            style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 21.dp, top = 1.dp),
                        )
                    }
                }
            }
        }
        if (deepResults.lockedContainerCount > 0 && searchQuery.isNotBlank()) {
            item(key = "locked-containers-notice") {
                val label = if (deepResults.lockedContainerCount == 1) {
                    stringResource(Res.string.top_bar_search_locked_one)
                } else {
                    stringResource(Res.string.top_bar_search_locked_many, deepResults.lockedContainerCount)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = ActionbarIconPack.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                        tint = Notee.colors.textMuted,
                    )
                    Text(
                        text = label,
                        style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class PagerSettleSnapshot(
    val settledPage: Int,
    val currentPage: Int,
    val isScrollInProgress: Boolean,
    val offsetFraction: Float,
    val pageSize: Int,
)

@Composable
fun BonsaiContent(
    modifier: Modifier,
    tree: Tree<ExplorerElement>,
    actionBarUiState: ActionBarUiState,
    listState: LazyListState = rememberLazyListState(),
    focusTheEditor: (() -> Unit)? = null,
    showDates: Boolean = false,
    spaces: List<SpaceEntity> = emptyList(),
    activeSpaceId: Long? = null,
    drag: ExplorerDrag = remember { ExplorerDrag() },
    isActivePage: Boolean = true,
) {

    val clipboard by actionBarUiState.explorerClipboardStateFlow.collectAsState()
    val defaultAccent by actionBarUiState.defaultAccentStateFlow.collectAsState()
    val isDriveConnected by actionBarUiState.isAnyDriveConnectedStateFlow.collectAsState()
    val sharedOutMap by actionBarUiState.sharedOutMapStateFlow.collectAsState()
    val onAction = actionBarUiState.onActionClick

    // The highlight lives in the tree and the ViewModel follows it, so Trash acts on what is seen.
    // A row that goes away, collapsed or deleted, takes the selection with it. Only the active Space
    // page writes highlight/selection back so offscreen pager pages never clear the active selection.
    if (isActivePage) {
        LaunchedEffect(tree) {
            snapshotFlow { tree.selectedNodes.singleOrNull()?.content }.collect {
                actionBarUiState.onActionClick(ActionBarAction.ExplorerHighlightChanged(it))
            }
        }
    }

    // Several rows selected together: read where the rows are drawn, and when a gesture comes from
    // the ViewModel's value, which the last gesture has already set
    val selectionState = actionBarUiState.explorerSelectionStateFlow.collectAsState()
    val selection by selectionState
    // A phone's drawer closes over the note chosen; a test draws a phone through LocalPaneIsTouch
    val isTouch = com.melanoxy.noteelus.feature.pane.LocalPaneIsTouch.current ?: !platformIsDesktop()
    val isPicking by actionBarUiState.explorerPickingStateFlow.collectAsState()
    val currentSelection = { actionBarUiState.explorerSelectionStateFlow.value }
    val setSelection = { keys: Set<String> -> onAction(ActionBarAction.SetExplorerSelection(keys)) }
    // The last row clicked: where Shift+click starts its range and whose level Cmd+A takes
    val anchor = remember { mutableStateOf<String?>(null) }
    val highlightedKey = { tree.selectedNodes.singleOrNull()?.content?.key }
    // The rows as the explorer shows them, each with all it holds
    val shownElements = { tree.nodes.filter { it.depth == 0 }.map { it.content } }
    if (isActivePage) {
        ExplorerSelectionPruning(tree, actionBarUiState)
    }

    val selectNode: (Node<ExplorerElement>, Boolean) -> Unit = { node, withItsCaret ->
        actionBarUiState.onActionClick(ActionBarAction.SelectExplorerItem(node.content, withItsCaret))
        tree.clearSelection()
        tree.selectNode(node)
    }

    // The row whose menu is open, and where; the last one stays drawn while its menu fades out
    var openMenu by remember { mutableStateOf<ExplorerRowMenu?>(null) }
    var shownMenu by remember { mutableStateOf<ExplorerRowMenu?>(null) }
    val showMenu: (ExplorerRowMenu) -> Unit = { openMenu = it; shownMenu = it }

    // Inline note rename state (via double-click on a note row; keeps onDoubleClick = null for 0 ms single-click latency)
    val editingNoteIdState = remember { mutableStateOf<Long?>(null) }
    val editingDraftState = remember { mutableStateOf(TextFieldValue("")) }
    val lastNoteClickState = remember { mutableStateOf<Pair<Long, TimeMark>?>(null) }
    val viewConfiguration = LocalViewConfiguration.current
    val doubleClickWindowMillis = viewConfiguration.doubleTapTimeoutMillis.coerceIn(300L, 500L)

    // A row dragged onto another or between two: a move as Couper and Coller make. A row of the
    // selection carries the whole selection
    drag.tree = tree
    drag.onDrop = { rows, drop -> actionBarUiState.onActionClick(ActionBarAction.DropExplorerItems(rows, drop)) }
    drag.carriedFrom = { node ->
        val keys = currentSelection()
        if (node.content.key in keys && keys.size > 1) selectedRowsOf(shownElements(), keys) else listOf(node.content)
    }
    val takeTheKeys = { runCatching { drag.focus.requestFocus() } }

    fun commitInlineRename(noteId: Long, originalName: String, newName: String, allowEmptySnackbar: Boolean) {
        editingNoteIdState.value = null
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            if (allowEmptySnackbar) onAction(ActionBarAction.RenameNoteDirectly(noteId, trimmed))
        } else if (trimmed != originalName) {
            onAction(ActionBarAction.RenameNoteDirectly(noteId, trimmed))
        }
    }

    fun cancelInlineRename() {
        editingNoteIdState.value = null
        takeTheKeys()
    }

    fun commitActiveInlineEdit() {
        val editingId = editingNoteIdState.value ?: return
        val editingElement = tree.nodes.firstOrNull { (it.content as? NoteElement)?.id == editingId }?.content as? NoteElement
        if (editingElement != null) {
            commitInlineRename(editingElement.id, editingElement.name, editingDraftState.value.text, false)
        } else {
            editingNoteIdState.value = null
        }
    }

    LaunchedEffect(isPicking, activeSpaceId) {
        editingNoteIdState.value = null
        lastNoteClickState.value = null
    }

    // A row's menu: the selection's when the row is one of several selected, else the row's own,
    // the selection then back to that one row
    val openMenuOf = { node: Node<ExplorerElement>, offset: Offset?, byFinger: Boolean ->
        commitActiveInlineEdit()
        val keys = currentSelection()
        val isSeveral = node.content.key in keys && keys.size > 1
        if (!isSeveral) {
            if (keys.isNotEmpty() && !isPicking) setSelection(emptySet())
            if (!isPicking) {
                tree.clearSelection()
                tree.selectNode(node)
            }
        }
        anchor.value = node.content.key
        showMenu(ExplorerRowMenu(node.content.key, offset, isSeveral, byFinger))
    }

    // On a phone a long press starts a drag; one that lifts without moving opens the row's menu
    val onLongPressLifted by rememberUpdatedState { node: Node<ExplorerElement> ->
        if (!isPicking) selectNode(node, false)
        openMenuOf(node, null, true)
    }
    // Cmd+click (Ctrl+click) takes the row or leaves it; Shift+click takes the rows from the last
    // one clicked. Neither opens the row, and the keys then go to the explorer
    val onModifiedPress by rememberUpdatedState { node: Node<ExplorerElement>, modifiers: PointerKeyboardModifiers ->
        commitActiveInlineEdit()
        val key = node.content.key
        if (modifiers.isShiftPressed) {
            setSelection(rangeSelection(tree.nodes, anchor.value ?: highlightedKey(), key))
        } else {
            setSelection(toggledSelection(currentSelection(), key, highlightedKey()))
            anchor.value = key
        }
        openMenu = null
        takeTheKeys()
        true
    }
    val rowModifier: @Composable (Node<ExplorerElement>) -> Modifier = remember(drag) {
        { node ->
            Modifier.explorerDragRow(
                drag, node, LocalPinnableContainer.current,
                onLongPressLifted = { onLongPressLifted(it) },
                selection = selectionState,
                onModifiedPress = { pressed, modifiers -> onModifiedPress(pressed, modifiers) },
                isEditing = { node ->
                    val editingId = editingNoteIdState.value
                    editingId != null && (node.content as? NoteElement)?.id == editingId
                },
            )
        }
    }
    // The keys stay where they were through a drag, the editor's or a paragraph's, and Esc reaches
    // the drag all the same; the explorer takes them only when nothing has them
    val dragKeys = LocalDragKeys.current
    RegisterDragEsc(dragKeys, isGoing = { drag.dragged != null }, cancel = { drag.end() })
    LaunchedEffect(drag.dragged != null) {
        if (drag.dragged != null) {
            openMenu = null
            editingNoteIdState.value = null
            if (dragKeys == null || !dragKeys.hasKeys) takeTheKeys()
        }
    }
    ExplorerDragEffects(drag, tree, listState)

    // With the keys in the explorer: Cmd+A takes the rows of the last one clicked's level, Esc goes
    // back to one row, Suppr or Backspace deletes after the usual question
    val onKey: (KeyEvent) -> Boolean = { event ->
        if (editingNoteIdState.value != null) {
            false
        } else {
            val isDown = event.type == KeyEventType.KeyDown
            val isPlain = !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed && !event.isShiftPressed
            when {
            event.key == Key.Escape && (currentSelection().isNotEmpty() || isPicking) -> {
                if (isDown) onAction(ActionBarAction.SetExplorerPicking(false))
                true
            }
            event.key == Key.A && event.isCommandPressed() && !event.isShiftPressed && !event.isAltPressed -> {
                if (isDown) setSelection(siblingSelection(tree.nodes, anchor.value ?: highlightedKey()))
                true
            }
            (event.key == Key.Delete || event.key == Key.Backspace) && isPlain &&
                (currentSelection().isNotEmpty() || highlightedKey() != null) -> {
                if (isDown) onAction(ActionBarAction.DeleteExplorerSelectedItem)
                true
            }
            (event.key == Key.DirectionUp || event.key == Key.DirectionDown) &&
                event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed && !event.isShiftPressed &&
                highlightedKey() != null -> {
                if (isDown) {
                    onAction(
                        if (event.key == Key.DirectionUp) ActionBarAction.MoveExplorerSelectedItemUp
                        else ActionBarAction.MoveExplorerSelectedItemDown
                    )
                }
                true
            }
            // Enter on a locked container asks for its password, as a click does
            (event.key == Key.Enter || event.key == Key.NumPadEnter) && isPlain &&
                tree.selectedNodes.singleOrNull()?.content?.isLockedContainer() == true -> {
                if (isDown) tree.selectedNodes.singleOrNull()?.let { node -> onAction(ActionBarAction.SelectExplorerItem(node.content)) }
                true
            }
            else -> false
        }
        }
    }

    val latestOpenMenuOf by rememberUpdatedState(openMenuOf)
    val hoverNewNote = remember(onAction) {
        { element: ExplorerElement -> onAction(ActionBarAction.CreateNewNoteIn(element.notePlace)) }
    }
    val hoverMenu = remember {
        { node: Node<ExplorerElement> -> latestOpenMenuOf(node, null, false) }
    }
    val openNoteId by actionBarUiState.openNoteIdStateFlow.collectAsState()
    val sharingExplorerKey by actionBarUiState.sharingExplorerKeyStateFlow.collectAsState()
    val installedBrowsers by actionBarUiState.installedBrowsersStateFlow.collectAsState()
    val linkBrowserOverrides by actionBarUiState.linkBrowserOverridesStateFlow.collectAsState()
    val activeSpaceUuid = remember(spaces, activeSpaceId) {
        spaces.firstOrNull { it.id == activeSpaceId }?.uuid
    }

    Bonsai(
        tree = tree,
        style = ExplorerBonsaiStyle(
            showDates = showDates,
            clipboard = clipboard,
            selection = selection,
            isTouch = isTouch,
            openNoteId = openNoteId,
            onHoverNewNote = hoverNewNote,
            onHoverMenu = hoverMenu,
            editingNoteId = editingNoteIdState.value,
            editingDraftState = editingDraftState,
            onCommitInlineRename = ::commitInlineRename,
            onCancelInlineRename = ::cancelInlineRename,
            sharingExplorerKey = sharingExplorerKey,
            sharedOutMap = sharedOutMap,
        ),
        modifier = modifier.explorerDragList(drag, onKey),
        listState = listState,
        rowModifier = rowModifier,
        overlay = { scope -> ExplorerDragOverlay(drag, scope) },
        // No double click: a click on a row acts at once instead of waiting 300 ms for a second one
        onDoubleClick = null,
        onClick = { node ->
            commitActiveInlineEdit()
            if (isPicking) {
                // The phone's selection mode: a tap takes the row or leaves it, and opens nothing
                setSelection(toggledSelection(currentSelection(), node.content.key, null))
                return@Bonsai
            }
            val noteElement = node.content as? NoteElement
            val nowClick = lastNoteClickState.value
            if (!isTouch && noteElement != null && nowClick != null &&
                nowClick.first == noteElement.id &&
                nowClick.second.elapsedNow().inWholeMilliseconds <= doubleClickWindowMillis
            ) {
                lastNoteClickState.value = null
                if (currentSelection().isNotEmpty()) setSelection(emptySet())
                anchor.value = node.content.key
                selectNode(node, false)
                editingDraftState.value = TextFieldValue(node.name, TextRange(0, node.name.length))
                editingNoteIdState.value = noteElement.id
                return@Bonsai
            }
            lastNoteClickState.value = if (!isTouch && noteElement != null) {
                noteElement.id to TimeSource.Monotonic.markNow()
            } else null
            // A plain click goes back to one row
            if (currentSelection().isNotEmpty()) setSelection(emptySet())
            anchor.value = node.content.key
            // The note opens with the cursor where the user left it, and the editor takes the
            // focus at once: the field of the note opened takes it over, see TextFieldWithLineCount
            val takesTheUserIn = focusTheEditor != null && node.content is NoteElement && node.content.container?.isKeychain != true
            selectNode(node, takesTheUserIn)
            if (takesTheUserIn) focusTheEditor?.invoke() else if (!isTouch) takeTheKeys()
            // On a phone the drawer closes over the note that was chosen
            if (node.content is NoteElement && isTouch) actionBarUiState.onActionClick(ActionBarAction.CloseDrawer)
            if (node is BranchNode) {
                tree.toggleExpansion(node)
            }
        },
        // A long press highlights the row. On a phone, where there is no right click, its menu opens
        // under it once the finger lifts without having moved: a menu open at once would take the
        // drag that may follow
        onLongClick = { node -> if (!isPicking) selectNode(node, false) },
        // A right click highlights the row and opens its menu where the pointer is
        onContextMenu = { node, offset -> openMenuOf(node, offset, false) },
        nodeMenu = { node ->
            val shown = shownMenu
            if (shown != null && shown.nodeKey == node.content.key) {
                NoteeMenu(
                    expanded = openMenu?.nodeKey == node.content.key,
                    onDismissRequest = { openMenu = null },
                    entries = if (shown.isSeveral) {
                        explorerSelectionMenuEntries(selectedRowsOf(shownElements(), selection), onAction)
                    } else {
                        // Read as the menu opens: the encryption's entries, where the app has a vault
                        val vault = currentKoinScope().getOrNull<ContainerVault>()
                        val versionHistory = currentKoinScope().getOrNull<NoteVersionHistoryStore>()
                        val historyVersion by (versionHistory?.versionFlow ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) }).collectAsState()
                        val lanPeers by actionBarUiState.lanPeersStateFlow.collectAsState()
                        val noteEl = node.content as? NoteElement
                        val isSealed = noteEl?.container?.isEncrypted == true
                        val hasPreviousVersion by produceState(
                            initialValue = false,
                            key1 = noteEl?.noteEntity?.uuid,
                            key2 = historyVersion,
                            key3 = isSealed,
                        ) {
                            value = if (noteEl == null || isSealed || versionHistory == null) {
                                false
                            } else {
                                versionHistory.hasSnapshots(noteEl.noteEntity.uuid)
                            }
                        }
                        explorerMenuEntries(
                            node.content, clipboard != null, onAction,
                            // A finger has no Cmd key: Sélectionner takes this row and starts the mode
                            onSelect = if (shown.byFinger && !isPicking && !node.content.isLockedContainer()) {
                                {
                                    onAction(ActionBarAction.SetExplorerPicking(true))
                                    setSelection(setOf(node.content.key))
                                }
                            } else null,
                            encryption = vault?.let {
                                ExplorerEncryption(
                                    canEncrypt = it.isAvailable,
                                    filesPaused = it.state.value.filesPaused,
                                    systemKind = it.systemKind(),
                                    biometricContainers = it.state.value.biometricContainers,
                                )
                            },
                            spaces = spaces,
                            activeSpaceId = activeSpaceId,
                            defaultAccent = defaultAccent,
                            isDriveConnected = isDriveConnected,
                            sharedOutMap = sharedOutMap,
                            installedBrowsers = installedBrowsers,
                            linkBrowserOverrides = linkBrowserOverrides,
                            spaceUuid = activeSpaceUuid,
                            hasPreviousVersion = hasPreviousVersion,
                            lanPeers = lanPeers,
                        )
                    },
                    at = shown.offset,
                )
            }
        },
    )
}

// The menu of the row of this node, at this point of the row, or under the row when null; that of
// the selection when the row is one of several selected; byFinger when a long press opened it
private data class ExplorerRowMenu(val nodeKey: String, val offset: Offset?, val isSeveral: Boolean = false, val byFinger: Boolean = false)

// Containers at depth 0 and the folders they hold at depth 1: Tout déplier and the filters open both
private const val EXPLORER_BRANCH_DEPTH = 1

private fun Tree<ExplorerElement>.openKeys(): Set<String> =
    nodes.filterIsInstance<BranchNode<ExplorerElement>>().filter { it.isExpanded }.map { it.content.key }.toSet()

// Every container and folder, those in a container included, by key
private fun NotesTree.branchKeys(): Set<String> =
    (containers.map { containerKey(it.container.id) } +
        (containers.flatMap { it.folders } + folders).map { folderKey(it.folder.id) }).toSet()

// The rows of these keys, each holding the next
private fun List<ExplorerElement>.holdsPath(keys: List<String>): Boolean {
    var level = this
    for (key in keys) level = (level.firstOrNull { it.key == key } ?: return false).children.orEmpty()
    return true
}

private fun List<ExplorerElement>.holdsKey(key: String): Boolean =
    any { it.key == key || it.children.orEmpty().holdsKey(key) }

// Opens these containers and folders and closes the others, unless told to leave them. The folders
// of a container join the tree only once it is open, so the containers go first, then the folders
// a frame later
private suspend fun Tree<ExplorerElement>.openOnly(open: Set<String>, closeTheOthers: Boolean = true) {
    for (depth in 0..EXPLORER_BRANCH_DEPTH) {
        nodes.toList().filterIsInstance<BranchNode<ExplorerElement>>().filter { it.depth == depth }.forEach { node ->
            if (node.content.key in open) expandNode(node) else if (closeTheOthers) collapseNode(node)
        }
        if (depth < EXPLORER_BRANCH_DEPTH) repeat(2) { withFrameNanos { } }
    }
}

@Composable
private fun WithTextScale(textScale: Float, content: @Composable () -> Unit) {
    val currentDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * textScale,
        ),
        content = content,
    )
}
