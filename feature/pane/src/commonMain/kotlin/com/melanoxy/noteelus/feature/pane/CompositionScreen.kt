package com.melanoxy.noteelus.feature.pane

import com.melanoxy.noteelus.core.designsystem.theme.paneBand
import com.melanoxy.noteelus.core.designsystem.theme.TouchBandHeight
import com.melanoxy.noteelus.core.designsystem.utils.takeTheLift
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.withTimeoutOrNull
import com.melanoxy.noteelus.feature.pane.items.noteeNoteLink.NoteeNoteLink
import com.melanoxy.noteelus.feature.pane.items.noteeWebClip.NoteeWebClipCard
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.isVideoCard
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import kotlin.math.roundToInt
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Dots
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Files
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.SelectAll
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.X
import com.melanoxy.noteelus.core.designsystem.utils.LocalSuppressDrawerSwipe
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_node_actions
import com.melanoxy.noteelus.core.resources.composition_large_close
import com.melanoxy.noteelus.core.resources.composition_menu_delete
import com.melanoxy.noteelus.core.resources.menu_text_copy
import com.melanoxy.noteelus.core.resources.menu_text_cut
import com.melanoxy.noteelus.core.resources.menu_text_paste
import com.melanoxy.noteelus.core.resources.menu_text_select_all_note
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.size
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.database.model.isFindOrReplaceShortcut
import com.melanoxy.noteelus.core.database.model.isPaneSelectionKey
import com.melanoxy.noteelus.core.database.model.isPasteKey
import com.melanoxy.noteelus.core.database.model.isSelectAllShortcut
import com.melanoxy.noteelus.core.database.model.toShortcut
import com.melanoxy.noteelus.core.filekit.drop.filesDropTarget
import com.melanoxy.noteelus.feature.shell.twoPaneLayout.LocalIsDrawerOpen
import com.melanoxy.noteelus.core.designsystem.utils.LocalIsSoftKeyboardOpen
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.staticCompositionLocalOf
import com.melanoxy.noteelus.feature.pane.searchBar.SearchBarEditor
import com.melanoxy.noteelus.feature.pane.searchBar.isOpenedByTheUser
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.melanoxy.noteelus.feature.pane.items.noteeCode.NoteeCode
import com.melanoxy.noteelus.feature.pane.items.noteeApi.NoteeApi
import com.melanoxy.noteelus.feature.pane.items.noteeKeys.NoteeKeysDialog
import com.melanoxy.noteelus.feature.pane.items.noteeVariable.NoteeVariable
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachment
import com.melanoxy.noteelus.feature.pane.items.noteeBanner.NoteeBanner
import com.melanoxy.noteelus.feature.pane.items.noteeDetails.NoteeDetails
import com.melanoxy.noteelus.feature.pane.items.noteeDivider.NoteeDivider
import com.melanoxy.noteelus.feature.pane.items.noteeFrame.NoteeFrame
import com.melanoxy.noteelus.feature.pane.items.noteeUnknown.NoteeUnknown
import com.melanoxy.noteelus.feature.pane.items.noteeError.NoteeError
import com.melanoxy.noteelus.feature.pane.items.noteeList.NoteeList
import com.melanoxy.noteelus.feature.pane.items.noteeCallout.NoteeCallout
import com.melanoxy.noteelus.feature.pane.items.noteeQuote.NoteeQuote
import com.melanoxy.noteelus.feature.pane.items.noteeTable.NoteeTable
import com.melanoxy.noteelus.feature.pane.items.noteeTitle.NoteeTitle
import com.melanoxy.noteelus.core.designsystem.trafficLightControls.TrafficLightControls
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.utils.KeptScroll
import com.melanoxy.noteelus.core.designsystem.utils.LocalKeptScroll
import com.melanoxy.noteelus.core.designsystem.utils.rememberKeptLazyListState
import com.melanoxy.noteelus.core.designsystem.scroller.DefaultMaterialScrollbarStyle
import com.melanoxy.noteelus.core.designsystem.scroller.VerticalScrollbar
import com.melanoxy.noteelus.core.designsystem.scroller.rememberAutoHideScrollbarAlpha
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.RememberObserver
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.LocalNoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeAttachmentUiState
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeView
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.NoteeLargeViewer
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.PendingPdfJumpBridge
import com.melanoxy.noteelus.feature.pane.items.noteeAttachment.noteeLargeEntriesOf
import androidx.compose.runtime.collectAsState
import com.melanoxy.noteelus.core.database.model.EDITOR_LINE_SPACING_DEFAULT
import com.melanoxy.noteelus.core.database.model.EditorFont
import com.melanoxy.noteelus.core.database.model.PaneFont
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.designsystem.theme.LocalEditorFont
import com.melanoxy.noteelus.core.designsystem.theme.LocalPaneFont
import com.melanoxy.noteelus.core.designsystem.theme.LocalPaneLineSpacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope


class PaneViewport(val scrollState: LazyListState) {
    var listCoordinates: LayoutCoordinates? = null
}

val LocalPaneViewport = staticCompositionLocalOf<PaneViewport?> { null }
internal val LocalPaneTopItemKey = staticCompositionLocalOf<String?> { null }
internal val LocalPaneTopItemIndex = staticCompositionLocalOf<Int> { -1 }

@Composable
fun CompositionScreen(
    compositionUiState: CompositionUiState,
    // The split's pane scrolls with the editor beside it; the full screen pane has none
    scrollSync: ScrollSync? = null,
    // A finger's pane: the phone's, or a test's that draws it (as a parameter or through LocalPaneIsTouch)
    isTouch: Boolean = LocalPaneIsTouch.current ?: !platformIsDesktop(),
    paneLineSpacing: Float = currentKoinScope().getOrNull<UserPreferencesRepository>()?.paneLineSpacingFlow?.collectAsState()?.value ?: EDITOR_LINE_SPACING_DEFAULT,
    paneFont: PaneFont = currentKoinScope().getOrNull<UserPreferencesRepository>()?.paneFontFlow?.collectAsState()?.value ?: PaneFont.Inter,
    editorFont: EditorFont = currentKoinScope().getOrNull<UserPreferencesRepository>()?.userPreferencesFlow?.collectAsState(null)?.value?.editorFont ?: EditorFont.Mono,
    embeddedUnderTabs: Boolean = false,
    embeddedTopStartRounded: Boolean = false,
) {

    val scrollState = rememberKeptLazyListState("pane")
    // The large view of the note's pictures, gifs and videos: in the pane's composition, under the
    // lock, so that the app lock takes it out with the screens and it never comes back after it
    val paneRemoteCursors = remember { PaneRemoteCursors() }
    LaunchedEffect(compositionUiState.remoteCursorsStateFlow) {
        compositionUiState.remoteCursorsStateFlow.collect { cursors ->
            paneRemoteCursors.cursors = cursors
        }
    }

    val largeViewer = remember { NoteeLargeViewer() }
    LaunchedEffect(largeViewer, compositionUiState) {
        PendingPdfJumpBridge.pending.collectLatest { jump ->
            if (jump == null) return@collectLatest
            val built = compositionUiState.builtTextStateFlow.first { it != null && it.noteId == jump.noteId }
            if (built == null) return@collectLatest
            snapshotFlow { largeViewer.entries }
                .first { entries -> entries.any { it.file.name.equals(jump.storedName, ignoreCase = true) } }
            if (largeViewer.openByStoredName(jump.storedName, initialPdfPage = jump.pageIndexZeroBased)) {
                PendingPdfJumpBridge.consume(jump)
            }
        }
    }
    val paneSelection = remember { PaneNoteSelection() }
    LaunchedEffect(paneSelection.active) {
        val sel = paneSelection.active
        if (sel != null && sel.singleBlockKey == null) {
            compositionUiState.onPaneCursorChange(sel.bufferId, sel.anchor.sourceOffset, sel.end.sourceOffset)
        }
    }
    val clipboardManager = LocalClipboardManager.current
    val systemClipboard = currentKoinScope().getOrNull<SystemClipboard>()
    // Closed at the lock of a container, before its key goes. Remembered rather than an effect, so
    // that the pane composes nothing more for it
    remember(compositionUiState) { LargeViewerLocks(compositionUiState, largeViewer, paneSelection) }
    val interactionSource = remember { MutableInteractionSource() }

    // Another note opens at its top, not where the previous one was scrolled. The first note shown
    // keeps the place kept across the app lock, and so does the same note: its buffer is the same.
    // A note Précédent or Suivant comes back to is the one exception: it is shown where it was left
    val keptScroll = LocalKeptScroll.current
    // Whether the pane's last build is of a note with no text: set as the builds come, so that a note
    // that is still being built is not taken for an empty one, and the pane composes again only when
    // this changes, not for each key
    var isNoteEmpty by remember { mutableStateOf(false) }
    var builtBufferId by remember { mutableStateOf<Long?>(null) }
    val searchBarEditorUiState = compositionUiState.searchBarEditorUiState()
    LaunchedEffect(compositionUiState.builtTextStateFlow) {
        var previous: Long? = null
        launch {
            compositionUiState.builtTextStateFlow.collect { built ->
                isNoteEmpty = built != null && built.text.isEmpty()
                paneSelection.syncWithBuild(built)
            }
        }
        if (searchBarEditorUiState != null) {
            launch {
                snapshotFlow { searchBarEditorUiState.activeSearch }.collectLatest { search ->
                    val match = search?.selectedMatch ?: return@collectLatest
                    val built = compositionUiState.builtTextStateFlow.first {
                        it != null && it.bufferId == search.bufferId && it.text == search.text
                    } ?: return@collectLatest
                    openDetailsHoldingMatch(compositionUiState.compositionItemListStateFlow.value, built, match.start)
                    withFrameNanos { }
                    val items = compositionUiState.compositionItemListStateFlow.value
                    val sources = PaneSources(built.bufferId, built.text, items.map { built.rangeOf(it.key) })
                    scrollState.bringMatchIntoPane(sources, match.start)
                }
            }
        }
        // The place a note comes back to, until the list of its own items is on the screen
        var restoring: Pair<Long, KeptScroll.NoteScroll>? = null

        // Where the note is scrolled, kept as it moves: its first item by its rank among the items of its
        // kind, and how far it is scrolled. Only while the list shown is the one of the note's own build,
        // for the first frames of a note that comes in show the note that leaves
        launch {
            snapshotFlow {
                val first = scrollState.layoutInfo.visibleItemsInfo.firstOrNull()
                Triple(first?.key as? String, first?.index ?: 0, scrollState.firstVisibleItemScrollOffset)
            }.collect { (key, index, offset) ->
                val built = compositionUiState.builtTextStateFlow.value ?: return@collect
                val noteId = built.noteId ?: return@collect
                if (key == null || !key.startsWith("${built.bufferId}:")) return@collect
                keptScroll.keepNote(noteId, KeptScroll.NoteScroll(key.substringAfter(':'), offset, index))
            }
        }
        // The list of the note that comes back: once its items are there, and shown, the pane goes to
        // the item it was at the top of, else to the index it was at. Asked when the note comes and
        // when its items do, whichever is later
        suspend fun restoreIfItsItemsAreThere(items: List<CompositionItem>) {
            val (buffer, target) = restoring ?: return
            if (items.firstOrNull()?.key?.startsWith("$buffer:") != true) return
            restoring = null
            withFrameNanos { }
            withFrameNanos { }
            val at = target.itemSuffix?.let { suffix -> items.indexOfFirst { it.key.substringAfter(':') == suffix } }
                ?.takeIf { it >= 0 } ?: target.index.coerceIn(0, items.lastIndex)
            scrollState.scrollToItem(at, target.offset)
        }
        launch { compositionUiState.compositionItemListStateFlow.collect { items -> restoreIfItsItemsAreThere(items) } }

        compositionUiState.builtTextStateFlow.filterNotNull().distinctUntilChangedBy { it.bufferId }.collect { built ->
            builtBufferId = built.bufferId
            if (previous != null && previous != built.bufferId) {
                largeViewer.close()
                val target = built.noteId?.takeIf { built.byHistory }?.let(keptScroll::noteScroll)
                restoring = target?.let { built.bufferId to it }
                if (target == null) scrollState.scrollToItem(0) else launch { restoreIfItsItemsAreThere(compositionUiState.compositionItemListStateFlow.value) }
            }
            previous = built.bufferId
        }
    }

    val compositionItems by compositionUiState.compositionItemListStateFlow.collectAsStateWithLifecycle()
    // A sound stops when the pane leaves the screen or when its line goes; on app stop only video stops so audio keeps playing
    DisposableEffect(Unit) { onDispose { compositionUiState.onPaneGone() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { compositionUiState.onAppStopped() }
    LaunchedEffect(compositionItems) {
        compositionUiState.onPaneFiles(filesOf(compositionItems, HashSet()))
        largeViewer.update(noteeLargeEntriesOf(attachmentsOf(compositionItems, ArrayList())))
    }
    val keys by compositionUiState.keysStateFlow.collectAsStateWithLifecycle()
    keys?.let { NoteeKeysDialog(uiState = it) }
    // Composed only while it shows one
    if (largeViewer.isOpen) NoteeLargeView(largeViewer, isTouch)
    val fieldDialogs = remember { PaneFieldDialogs() }
    PaneFieldDialogHost(fieldDialogs)
    val isFullScreen by compositionUiState.isFullScreenStateFlow.collectAsStateWithLifecycle()
    val isEditorFolded by compositionUiState.isEditorFoldedStateFlow.collectAsStateWithLifecycle()
    val isStandalonePane = isTouch || isFullScreen || isEditorFolded
    val isDrawerOpen = LocalIsDrawerOpen.current
    val isDesktopChrome = platformIsDesktop() && !isTouch
    val paneBlocks = remember { PaneBlocks(isTouch = isTouch) }
    val floatingBarState = LocalPrettyViewFloatingBarState.current


    var isEditingTopBarTitle by remember { mutableStateOf(false) }
    var isSearchBarFocused by remember { mutableStateOf(false) }

    val embeddedCardShape = RoundedCornerShape(
        topStart = if (embeddedTopStartRounded) 10.dp else 0.dp,
        topEnd = 10.dp,
        bottomEnd = 10.dp,
        bottomStart = 10.dp,
    )

    Card(
        modifier = Modifier.fillMaxSize().leadsTheScroll(scrollSync, SyncSide.Pane)
            // Before any paragraph or cell of the pane: files or a picture copied go in as blocks,
            // and Esc during a drag by a handle moves nothing
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape && paneBlocks.drag?.takesEsc == true) {
                    if (event.type == KeyEventType.KeyDown) paneBlocks.cancelByKey()
                    true
                } else if (!isEditingTopBarTitle && !isSearchBarFocused && paneSelection.onKeyEvent(event)) {
                    true
                } else if (!isEditingTopBarTitle && event.isFindOrReplaceShortcut()) {
                    searchBarEditorUiState?.onToggleSearchBar?.invoke()
                    true
                } else if (!isEditingTopBarTitle && !isSearchBarFocused && paneBlocks.isFallbackFocus && event.isSelectAllShortcut()) {
                    paneSelection.selectAll()
                } else if (!isEditingTopBarTitle && !isSearchBarFocused && paneBlocks.isFallbackFocus && event.toShortcut() == KeyShortcut.UNDO) {
                    compositionUiState.onUndoPane()
                    true
                } else if (!isEditingTopBarTitle && !isSearchBarFocused && paneBlocks.isFallbackFocus && event.toShortcut() == KeyShortcut.REDO) {
                    compositionUiState.onRedoPane()
                    true
                } else if (!isEditingTopBarTitle && !isSearchBarFocused && paneBlocks.isFallbackFocus && event.isPaneSelectionKey(Key.V)) {
                    paneSelection.pasteTextFromClipboard()
                } else !isEditingTopBarTitle && event.isPasteKey() && compositionUiState.onPasteFiles()
            }
            .onFocusChanged { paneBlocks.cardHasFocus = it.hasFocus }
            .padding(top = if (isDesktopChrome && !isFullScreen && !embeddedUnderTabs) DefaultPadding else 0.dp)
            .padding(horizontal = if (isDesktopChrome && !isFullScreen && !embeddedUnderTabs) DefaultPadding else 0.dp),
        shape = if (embeddedUnderTabs) embeddedCardShape else RoundedCornerShape(if (isDesktopChrome && !isFullScreen) 10.dp else 0.dp),
        border = if (isDesktopChrome && !isFullScreen) BorderStroke(1.dp, Notee.colors.cardBorder) else null,
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        ),
        colors = CardDefaults.cardColors(
            containerColor = Notee.colors.cardBg
        )
    ) {

        val headerBandBg = Notee.colors.paneBand
        val hostTitleBarTakesMaximizedHeader = isFullScreen && LocalWindowTitleBarHostsMaximizedNoteHeader.current
        // A tablet's note has the desktop's band, taller, with its layout's dots at the end
        val touchBand = LocalPaneTouchBand.current.takeIf { isTouch && !embeddedUnderTabs }
        if (touchBand != null || (isDesktopChrome && !hostTitleBarTakesMaximizedHeader && !embeddedUnderTabs)) Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (touchBand != null) TouchBandHeight else 32.dp)
                .background(headerBandBg)
                .testTag("composition_desktop_header_band"),
        ) {

            val showNoteHeaderInBand = !isFullScreen || !LocalWindowTitleBarHostsMaximizedNoteHeader.current
            val headerController = compositionUiState.noteHeader?.takeIf { showNoteHeaderInBand }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End

            ) {

                if (headerController != null) {
                    PaneNoteHeader(
                        controller = headerController,
                        onEditingTitleChange = { isEditingTopBarTitle = it },
                        leadingContent = { PaneBackInTheBand(compositionUiState) },
                        isTouch = touchBand != null,
                    )
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PaneBackInTheBand(compositionUiState)
                    }
                }

                if (touchBand != null) touchBand.trailing(this) else TrafficLightControls(
                    modifier = Modifier,
                    windowControlButtonsStateFlow = compositionUiState.windowControlButtonsStateFlow
                )

            }

            HorizontalDivider(
                thickness = 1.dp,
                color = Notee.colors.cardBorder.copy(alpha = 0.85f),
            )

        } else if (isDesktopChrome && hostTitleBarTakesMaximizedHeader && !embeddedUnderTabs) {
            HorizontalDivider(
                thickness = 1.dp,
                color = Notee.colors.cardBorder.copy(alpha = 0.85f),
            )
        }

        // And over the note, on a line of its own, where he chose it there and on every phone
        PaneBackLine(compositionUiState, isTouch = isTouch)

        val isReadOnlyNote by compositionUiState.isReadOnlyStateFlow.collectAsStateWithLifecycle()
        if (isReadOnlyNote) {
            com.melanoxy.noteelus.feature.shell.drive.SharedNoteReadOnlyBanner(
                onCopyToSpace = compositionUiState.onCopyReadOnlyToSpace,
                onSync = compositionUiState.onSyncReadOnly,
            )
        }

        val takesFallbackKeys = isStandalonePane || scrollSync == null
        val hostedInFloatingIsland = isTouch && floatingBarState != null
        val isSearchBarVisible = if (hostedInFloatingIsland) {
            isSearchBarFocused = floatingBarState.islandMode == PrettyIslandMode.Search
            isSearchBarFocused
        } else if (takesFallbackKeys && searchBarEditorUiState != null) {
            val visible by searchBarEditorUiState.isSearchBarEditorVisible.collectAsStateWithLifecycle()
            AnimatedVisibility(visible) {
                SearchBarEditor(
                    modifier = Modifier
                        .padding(SmallPadding)
                        .onFocusChanged { isSearchBarFocused = it.hasFocus },
                    searchBarEditorUiState = searchBarEditorUiState,
                    takesTheFocus = isOpenedByTheUser(),
                )
            }
            if (!visible && isSearchBarFocused) isSearchBarFocused = false
            visible
        } else {
            if (isSearchBarFocused) isSearchBarFocused = false
            false
        }

        /*Box(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopEnd
        ) {*/


        // A link of the note opens through the note's chosen browser if any, otherwise the platform default
        val platformUriHandler = LocalUriHandler.current
        val uriHandler = remember(platformUriHandler, compositionUiState.onOpenLink) {
            NoteeUriHandler(platformUriHandler, compositionUiState.onOpenLink)
        }
        val itemMenuState = remember { ItemMenuState() }
        val graphPanels = remember { PaneGraphPanels() }
        val mapPanels = remember { PaneMapPanels() }
        val whiteboardPanels = remember { PaneWhiteboardPanels() }
        LocalPaneBlocksTaker.current?.invoke(paneBlocks)
        paneBlocks.onMove = compositionUiState.onMoveBlock
        paneBlocks.onMovePiece = compositionUiState.onMovePiece
        paneBlocks.builtText = compositionUiState.paneBuiltText
        paneBlocks.menus = itemMenuState
        PaneInsertLabelsReader(paneBlocks)
        paneBlocks.onAddPicturesBeside = compositionUiState.onAddPicturesBeside
        paneBlocks.isOneBlock = compositionUiState.isOneBlock
        val canMoveBlocks by compositionUiState.canMoveBlocksStateFlow.collectAsStateWithLifecycle()
        PaneBlocksAutoScroll(paneBlocks, scrollState)

        // The empty paragraph a click below the last block opened, until it loses the focus or the
        // note has the paragraph it wrote, on the same key: the item, its focus and its caret stay
        var endParagraph by remember { mutableStateOf<CompositionItem.Text?>(null) }
        var isAutoEndParagraph by remember { mutableStateOf(false) }
        paneBlocks.onDelete = { key ->
            if (graphPanels.openKey == key) graphPanels.openKey = null
            if (mapPanels.openKey == key) mapPanels.openKey = null
            if (whiteboardPanels.openKey == key) whiteboardPanels.openKey = null
            paneSelection.clear()
            compositionUiState.onDeleteBlock(key)
        }
        val activeBufferId = compositionItems.firstOrNull()?.key?.substringBefore(':')?.toLongOrNull() ?: builtBufferId
        val latestActiveBufferId by rememberUpdatedState(activeBufferId)
        LaunchedEffect(activeBufferId, floatingBarState) {
            floatingBarState?.resetForNote()
        }
        PaneDragFocus(
            blocks = paneBlocks,
            takesFallbackKeys = takesFallbackKeys && !isDrawerOpen,
            fallbackBufferId = activeBufferId.takeIf { takesFallbackKeys && !isDrawerOpen },
            isSearchBarVisible = isSearchBarVisible,
            hasMultiSelection = paneSelection.hasAnySelection,
            otherHasFocus = { searchBarEditorUiState?.editorHasFocus == true },
        )
        // The one opened next to a picture, the same way, beside it
        val placed by compositionUiState.placedParagraphStateFlow.collectAsStateWithLifecycle()
        val withPlaced = withPlacedParagraph(compositionItems, placed)
        val shownItems = endParagraph?.takeIf { end ->
            (activeBufferId == null || end.key.startsWith("$activeBufferId:")) &&
                !(isAutoEndParagraph && !isNoteEmpty && compositionItems.isNotEmpty()) &&
                withPlaced.none { it.key == end.key }
        }?.let { withPlaced + it } ?: withPlaced
        // The text a key sent the caret to, as the paragraph Enter opens under a box at the bottom of
        // the pane, or the line under it: an item out of view is not composed, and could not take the
        // focus. The list brings it in, under the last line shown, as an editor does at its bottom
        LaunchedEffect(compositionItems, activeBufferId, isNoteEmpty) {
            val end = endParagraph
            if (end != null && (
                    compositionItems.any { it.key == end.key } ||
                        (activeBufferId != null && !end.key.startsWith("$activeBufferId:")) ||
                        (isAutoEndParagraph && !isNoteEmpty && compositionItems.isNotEmpty())
                    )
            ) {
                endParagraph = null
                isAutoEndParagraph = false
            }
            bringInTheTextSentTheCaret(shownItems, scrollState)
        }
        // The empty paragraph is framed as the blocks of the note are: when the note takes it, on the
        // same key, nothing around it changes and it keeps its focus. Until then its handle moves
        // nothing, since the note has no such block
        val itemKeys = remember(shownItems) { shownItems.filterNot(CompositionItem::isAnEmptyLine).map { it.key } }
        val itemKeyIndices = remember(itemKeys) { itemKeys.withIndex().associate { it.value to it.index } }
        val paneViewport = remember(scrollState) { PaneViewport(scrollState) }
        if (scrollSync != null) {
            val built by compositionUiState.builtTextStateFlow.collectAsStateWithLifecycle()
            val paneCursor by compositionUiState.paneCursorPlacementStateFlow.collectAsStateWithLifecycle()
            val sources = remember(shownItems, built) {
                built?.let { build -> PaneSources(build.bufferId, build.text, shownItems.map { build.rangeOf(it.key) }) }
            }
            SyncedPane(
                sync = scrollSync,
                listState = scrollState,
                sources = sources,
                paneCursor = paneCursor,
                onRevealOffset = { offset -> built?.let { openDetailsHoldingMatch(shownItems, it, offset) } == true },
                onPaneScrolledVisibleRange = compositionUiState.onPaneScrolledVisibleRange,
            )
        }
        val listTopPadding = if (platformIsDesktop() && isFullScreen && !hostTitleBarTakesMaximizedHeader) 0.dp else BigPadding
        val topPadding = with(LocalDensity.current) { listTopPadding.toPx() }
        // Read by the tap above the first block, whose gesture keeps running across builds
        val firstItemKey by rememberUpdatedState(shownItems.firstOrNull()?.key)
        // The last block of the note's own list, which the menu under it writes after: null when the
        // note has none, and that menu writes the note's first
        val lastBlockKey = compositionItems.lastOrNull { !it.isAnEmptyLine }?.key
        paneBlocks.lastBlockKey = lastBlockKey
        // Read by the gestures below the last block, which keep running across builds
        paneBlocks.canInsert = canMoveBlocks
        val carets = remember { PaneCarets() }
        val softwareKeyboardController = LocalSoftwareKeyboardController.current
        // A click below the last block, or Texte from the menu there: an empty paragraph to type in.
        // The same function while the pane's state is, so that the menu there is not composed again
        val openTheEndParagraph = remember(compositionUiState, carets, softwareKeyboardController) {
            {
                val current = endParagraph
                val currentBuffer = latestActiveBufferId
                val isCurrentStale = current != null && currentBuffer != null && !current.key.startsWith("$currentBuffer:")
                if (current == null || isCurrentStale) {
                    isAutoEndParagraph = false
                    var opened: CompositionItem.Text? = null
                    opened = compositionUiState.newParagraphAtTheEnd {
                        if (endParagraph === opened) {
                            endParagraph = null
                            isAutoEndParagraph = false
                        }
                    }
                    endParagraph = opened
                } else {
                    carets.take(current.key, caret = Int.MAX_VALUE)
                    softwareKeyboardController?.show()
                }
                Unit
            }
        }
        if (floatingBarState != null && isTouch) {
            SideEffect {
                floatingBarState.canInsertBlocks = canMoveBlocks
                floatingBarState.searchBarUiState = searchBarEditorUiState
                floatingBarState.onInsertBlock = { kind ->
                    compositionUiState.onInsertBlockAtCursor(kind, lastBlockKey, openTheEndParagraph)
                    if (endParagraph != null && kind != PaneInsertKind.Text) {
                        endParagraph = null
                        isAutoEndParagraph = false
                    }
                }
                floatingBarState.onFormatTool = { tool ->
                    if (paneSelection.hasAnySelection) {
                        if (tool == PrettyFormatTool.Link) {
                            paneSelection.collapseSingleTargetForLink()
                            compositionUiState.onFormatPaneTool(tool)
                        } else if (!paneSelection.formatSelection(tool)) {
                            compositionUiState.onFormatPaneTool(tool)
                        }
                    } else {
                        compositionUiState.onFormatPaneTool(tool)
                    }
                }
            }
        }
        val floatingScrollConnection = remember(floatingBarState, scrollState, isTouch) {
            if (!isTouch || floatingBarState == null) null
            else object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    floatingBarState.onScrollDelta(
                        deltaY = available.y,
                        isAtTop = !scrollState.canScrollBackward,
                        isAtBottom = !scrollState.canScrollForward,
                    )
                    return Offset.Zero
                }
            }
        }
        paneSelection.builtProvider = { compositionUiState.builtTextStateFlow.value }
        paneSelection.blocksProvider = { paneBlocks }
        paneSelection.itemKeysProvider = { shownItems.map { it.key } }
        paneSelection.clipboard = clipboardManager
        paneSelection.systemClipboard = systemClipboard
        paneSelection.onCopyText = compositionUiState.onCopyPaneSelection
        paneSelection.onCopyHtml = compositionUiState.onCopyPaneSelectionHtml
        paneSelection.onCopySlices = compositionUiState.onCopyPaneSelectionSlices
        paneSelection.onReplaceText = compositionUiState.onReplacePaneSelection
        paneSelection.onPasteTextInPane = compositionUiState.onPasteTextInPane
        paneSelection.onFormatSelection = compositionUiState.onFormatPaneSelection
        paneSelection.onDeleteBlock = paneBlocks.onDelete
        paneSelection.onPasteFiles = compositionUiState.onPasteFiles
        paneSelection.onUndo = compositionUiState.onUndoPane
        paneSelection.onRedo = compositionUiState.onRedoPane
        val drawerSwipeSuppression = LocalSuppressDrawerSwipe.current
        val suppressDrawerForPaneSelection = isTouch && paneSelection.hasAnySelection
        DisposableEffect(drawerSwipeSuppression, suppressDrawerForPaneSelection) {
            if (!suppressDrawerForPaneSelection || drawerSwipeSuppression == null) {
                onDispose {}
            } else {
                drawerSwipeSuppression.acquire()
                onDispose { drawerSwipeSuppression.release() }
            }
        }
        Box(
            Modifier
                .size(0.dp)
                .focusProperties { canFocus = paneSelection.hasAnySelection || paneSelection.keepsFocus }
                .focusRequester(paneSelection.focusRequester)
                .onFocusChanged { state ->
                    val wasFocused = paneSelection.isSelectionBoxFocused
                    paneSelection.isSelectionBoxFocused = state.isFocused
                    if (wasFocused && !state.isFocused) {
                        paneSelection.clearSingleBlock()
                    }
                    if (!state.isFocused && !paneSelection.hasAnySelection) {
                        paneSelection.keepsFocus = false
                    }
                }
                .focusTarget()
        )
        LaunchedEffect(paneSelection.active, paneSelection.keepsFocus) {
            if (paneSelection.hasAnySelection) {
                runCatching { paneSelection.focusRequester.requestFocus() }
            }
        }
        // When a blank note opens in the standalone pane (or Pretty view takes over from the editor),
        // focus its first paragraph right away instead of drawing a fake cursor.
        // On a tablet with the editor beside it, only when the user is in the note: the editor
        // being typed in (a note just emptied there) or just touched keeps the caret
        var autoOpenedBlank by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
        val paneInUseOfTwo = LocalPaneInUseOfTwo.current
        LaunchedEffect(builtBufferId, isNoteEmpty, isStandalonePane, canMoveBlocks, compositionItems.isEmpty(), endParagraph, isDrawerOpen, paneInUseOfTwo) {
            val bufferId = builtBufferId?.takeIf { it >= 0 }
            val isTheEditorsTurn = paneInUseOfTwo == PaneInUse.Editor ||
                (paneInUseOfTwo != null && searchBarEditorUiState?.editorHasFocus == true)
            if (isDrawerOpen || !isStandalonePane || isTheEditorsTurn || !isNoteEmpty || !canMoveBlocks || compositionItems.isNotEmpty() || bufferId == null) {
                if (!isStandalonePane || !isNoteEmpty) autoOpenedBlank = null
                return@LaunchedEffect
            }
            val target = bufferId to true
            val hasCurrentEnd = endParagraph?.key?.startsWith("$bufferId:") == true
            if (autoOpenedBlank != target && !hasCurrentEnd) {
                openTheEndParagraph()
                if (endParagraph?.key?.startsWith("$bufferId:") == true) {
                    isAutoEndParagraph = true
                    autoOpenedBlank = target
                }
            }
        }

        paneBlocks.onInsert = { itemKey, kind ->
            if (itemKey != null && itemKey == endParagraph?.key && kind != PaneInsertKind.Text) {
                endParagraph = null
                isAutoEndParagraph = false
            }
            if (kind == PaneInsertKind.Text && itemKey != null && shownItems.any { it.key == itemKey && it.isAnEmptyLine }) {
                carets.take(itemKey, caret = 0)
            }
            compositionUiState.onInsertBlock(itemKey, kind)
        }
        // A click or a tap in a gap between two blocks: where empty lines of the note are there, the
        // caret goes on the one under the gap (4.2); where there are none, a line is opened there,
        // as next to a picture. Typed text then never lands in the paragraph that had the caret
        paneBlocks.onGapClicked = gap@{ aboveKey, belowKey ->
            val above = shownItems.indexOfFirst { it.key == aboveKey }
            // A gap inside a section is in no list of the pane's own: no empty line of the note there
            if (above < 0 && aboveKey != null) return@gap compositionUiState.onGapClicked(aboveKey, belowKey)
            // Under the last block the tap is below the note: the list opens its own line there
            if (aboveKey != null && above == shownItems.lastIndex) return@gap
            val next = shownItems.getOrNull(above + 1)
            val isOnAnEmptyLine = next != null && next.isAnEmptyLine && carets.take(next.key, caret = 0)
            if (!isOnAnEmptyLine) compositionUiState.onGapClicked(aboveKey, belowKey)
        }
        val touchCaretTracker = remember { PaneTouchCaretTracker() }
        val isSoftKeyboardOpen = LocalIsSoftKeyboardOpen.current == true
        LaunchedEffect(activeBufferId) {
            touchCaretTracker.clear()
        }
        LaunchedEffect(isSoftKeyboardOpen, floatingBarState?.islandMode) {
            if (!isSoftKeyboardOpen && (floatingBarState == null || floatingBarState.islandMode == PrettyIslandMode.Compact)) {
                touchCaretTracker.clear()
            }
        }
        KeepsPaneCaretOverKeyboard(
            scrollState = scrollState,
            tracker = touchCaretTracker,
            isTouch = isTouch,
            marginPx = with(LocalDensity.current) { 60.dp.toPx() },
        )

        val haptic = LocalHapticFeedback.current
        CompositionLocalProvider(
            LocalUriHandler provides uriHandler,
            LocalPaneCarets provides carets,
            LocalPaneSelection provides paneSelection,
            LocalPaneRemoteCursors provides paneRemoteCursors,
            LocalPaneBlocks provides paneBlocks.takeIf { canMoveBlocks },
            LocalPaneGraphPanels provides graphPanels,
            LocalPaneMapPanels provides mapPanels,
            LocalPaneWhiteboardPanels provides whiteboardPanels,
            LocalPaneFieldDialogs provides fieldDialogs,
            LocalNoteeLargeViewer provides largeViewer,
            LocalPaneSearch provides searchBarEditorUiState,
            // What the pictures' controls read, in a note that can change as in one that cannot
            LocalPaneIsTouch provides isTouch,
            LocalPaneLineSpacing provides paneLineSpacing,
            LocalPaneFont provides paneFont,
            LocalEditorFont provides editorFont,
            LocalPaneTouchCaretTracker provides touchCaretTracker,
            LocalPaneViewport provides paneViewport,
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                // The menu of the gaps, at the list's top left, which its point of no size leaves where it is.
                // Only once a gap's menu was asked for, and not in a note of a newer Notee
                if (canMoveBlocks && paneBlocks.hasGapMenu) PaneGapMenu(paneBlocks, itemMenuState, lastKey = lastBlockKey, onText = openTheEndParagraph)
                LazyColumn(
                    state = scrollState,
                    modifier = Modifier.fillMaxSize()
                        // One of a tablet's two panes: the note is laid out once for where the pane
                        // is going, and in steps under a finger. Before what reads the list's place
                        .laidOutForWhereThePaneGoes(LocalPaneAhead.current, step = with(LocalDensity.current) { PaneHeldStep.roundToPx() })
                        .onPlaced { paneViewport.listCoordinates = it }
                        .onGloballyPositioned {
                            touchCaretTracker.listCoordinates = it
                            paneViewport.listCoordinates = it
                        }
                        .let { if (floatingScrollConnection != null) it.nestedScroll(floatingScrollConnection) else it }
                        .paneBlocksList(paneBlocks)
                    .then(
                        // Long-lived Initial pass tracker for continuous touch slide right after a
                        // long-press word selection (survives BasicTextField disposal on isEditing=false).
                        if (!isTouch) Modifier else Modifier.pointerInput(paneSelection, paneBlocks) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val ptr = paneSelection.touchDragPointerId ?: continue
                                    val change = event.changes.firstOrNull { it.id == ptr }
                                    if (change == null || !change.pressed) {
                                        change?.consume()
                                        paneSelection.endTouchDrag()
                                    } else if (event.type == PointerEventType.Move) {
                                        change.consume()
                                        val listPos = change.position
                                        val winPos = paneBlocks.listCoordinates?.takeIf { it.isAttached }?.localToWindow(listPos) ?: listPos
                                        if (paneSelection.updateInitialTouchDrag(ptr, winPos, listPos)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                    )
                    .then(
                        // Static Initial-pass handler for dragging teardrop selection handles without
                        // putting any pointerInput on the sibling PaneTouchSelectionOverlay Box (which
                        // would otherwise intercept scroll and tap-to-dismiss events meant for LazyColumn).
                        // Always attached on touch so flipping hasAnySelection never mutates the modifier chain mid-gesture.
                        if (!isTouch) Modifier else Modifier.pointerInput(paneSelection, paneBlocks) {
                            val grabMaxYPx = HandleGrabOffsetMaxY.toPx()
                            val grabMaxXPx = HandleGrabOffsetMaxX.toPx()
                            val anchorInsetYPx = HandleAnchorInsetY.toPx()
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type != PointerEventType.Press) continue
                                    if (!paneSelection.hasAnySelection || paneSelection.touchDragPointerId != null) continue
                                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                                    if (down.type != PointerType.Touch) continue
                                    val cur = paneSelection.touchHandleLayout ?: continue
                                    val hitStart = cur.startRect?.contains(down.position) == true
                                    val hitEnd = cur.endRect?.contains(down.position) == true
                                    if (!hitStart && !hitEnd) continue
                                    val isStart = when {
                                        hitStart && !hitEnd -> true
                                        hitEnd && !hitStart -> false
                                        else -> {
                                            val dStart = cur.startKnob?.let { (down.position - it).getDistance() } ?: Float.MAX_VALUE
                                            val dEnd = cur.endKnob?.let { (down.position - it).getDistance() } ?: Float.MAX_VALUE
                                            dStart <= dEnd
                                        }
                                    }
                                    val geom = (if (isStart) cur.startGeom else cur.endGeom) ?: continue
                                    down.consume()
                                    val anchorY = geom.bottomY - minOf((geom.bottomY - geom.topY) / 2f, anchorInsetYPx)
                                    val grabOffsetY = (anchorY - down.position.y).coerceIn(-grabMaxYPx, 0f)
                                    val grabOffsetX = (geom.x - down.position.x).coerceIn(-grabMaxXPx, grabMaxXPx)
                                    if (!paneSelection.beginTouchHandleDrag(isStart)) continue
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    try {
                                        while (true) {
                                            val next = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = next.changes.firstOrNull { it.id == down.id } ?: break
                                            change.consume()
                                            if (!change.pressed) break
                                            val target = Offset(change.position.x + grabOffsetX, change.position.y + grabOffsetY)
                                            val winPos = paneBlocks.listCoordinates?.takeIf { it.isAttached }?.localToWindow(target) ?: target
                                            if (paneSelection.updateTouchHandleDrag(winPos, target)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    } finally {
                                        paneSelection.endTouchDrag()
                                    }
                                }
                            }
                        }
                    )
                    .then(
                        // While touch selection is active, a clean tap outside handles dismisses it
                        // on Initial pass so the underlying card/header/table does not also activate.
                        // Always attached on touch so flipping hasAnySelection never mutates the modifier chain mid-gesture.
                        if (!isTouch) Modifier else Modifier.pointerInput(paneSelection) {
                            val slop = viewConfiguration.touchSlop
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type != PointerEventType.Press) continue
                                    if (!paneSelection.hasAnySelection || paneSelection.isDraggingTouchHandle || paneSelection.touchDragPointerId != null) continue
                                    if (event.changes.count { it.pressed } != 1) continue
                                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                                    if (down.type != PointerType.Touch) continue
                                    val cur = paneSelection.touchHandleLayout
                                    if (cur?.startRect?.contains(down.position) == true || cur?.endRect?.contains(down.position) == true) continue
                                    val startPos = down.position
                                    val ptrId = down.id
                                    var cleanTap = true
                                    while (true) {
                                        val next = awaitPointerEvent(PointerEventPass.Initial)
                                        if (next.changes.count { it.pressed } > 1) {
                                            cleanTap = false
                                            break
                                        }
                                        val change = next.changes.firstOrNull { it.id == ptrId } ?: break
                                        if ((change.position - startPos).getDistance() >= slop) {
                                            cleanTap = false
                                            break
                                        }
                                        if (!change.pressed) {
                                            if (cleanTap && paneSelection.hasAnySelection &&
                                                !paneSelection.isDraggingTouchHandle &&
                                                paneSelection.touchDragPointerId == null
                                            ) {
                                                paneSelection.clear()
                                                change.consume()
                                            }
                                            break
                                        }
                                    }
                                }
                            }
                        }
                    )
                    .pointerInput(paneSelection) {
                        val slop = viewConfiguration.touchSlop
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val trackedId = paneSelection.pressedPointerId
                                if (trackedId != null && event.type == PointerEventType.Move) {
                                    val change = event.changes.firstOrNull { it.id == trackedId }
                                    if (change != null && change.pressed) {
                                        val winPos = paneBlocks.listCoordinates?.takeIf { it.isAttached }?.localToWindow(change.position) ?: change.position
                                        if (paneSelection.updateMouseDrag(change.id, winPos, slop)) {
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(paneSelection) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val trackedId = paneSelection.pressedPointerId
                                if (trackedId != null) {
                                    val change = event.changes.firstOrNull { it.id == trackedId }
                                    if (change == null || !change.pressed) {
                                        paneSelection.endMousePress(trackedId)
                                    }
                                }
                            }
                        }
                    }
                    // Files from the Finder or the Explorer: the landing line shows between the
                    // blocks, as for a block's drag, and the drop writes them there. Over a picture
                    // or a gallery, they join it where its accent line shows
                    .filesDropTarget(
                        canDrop = { canMoveBlocks && compositionUiState.acceptsFiles() },
                        onMove = { paneBlocks.dragFilesTo(itemKeys, it) },
                        onExit = paneBlocks::endFilesDrag,
                        onDrop = { files, _ ->
                            val landing = paneBlocks.dropFiles()
                            val pictures = landing?.pictures
                            if (pictures != null) compositionUiState.onDropFilesOnPictures(files, pictures, landing.at)
                            else compositionUiState.onDropFiles(files, landing?.beforeKey, landing?.afterKey)
                        },
                    )
                    // A right click below the last block, or on a note with no block, opens the list
                    // of « Insérer », written after the last block
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val down = event.changes.firstOrNull() ?: continue
                                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && paneBlocks.canInsert && isBelowTheLastBlock(scrollState, down.position.y, topPadding)) {
                                    paneBlocks.openGapMenu(PANE_END_MENU_KEY, depth = -1, down.uptimeMillis, down.position)
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                    // A tap below the last block, that no item took. A long press of a finger there
                    // opens the list of « Insérer »
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun isBelowTheLastBlock() = isBelowTheLastBlock(scrollState, down.position.y, topPadding)
                        if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture
                        val isShift = down.type == PointerType.Mouse && currentEvent.keyboardModifiers.isShiftPressed
                        val up = if (!(paneBlocks.isTouch && paneBlocks.canInsert && isBelowTheLastBlock())) waitForUpOrCancellation() else {
                            val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { PaneLift(waitForUpOrCancellation()) }
                            if (lifted == null) {
                                paneBlocks.openGapMenu(PANE_END_MENU_KEY, depth = -1, down.uptimeMillis, down.position)
                                takeTheLift(down)
                                return@awaitEachGesture
                            }
                            lifted.up
                        } ?: return@awaitEachGesture
                        val layout = scrollState.layoutInfo
                        val isBelow = isBelowTheLastBlock()
                        if (isBelow) {
                            if (floatingBarState != null && floatingBarState.islandMode != PrettyIslandMode.Compact) {
                                floatingBarState.collapse()
                            }
                            if (isShift) {
                                paneSelection.builtProvider()?.let { paneSelection.extendTo(PaneSelectionPoint(it.text.length)) }
                            } else {
                                paneSelection.clear()
                                openTheEndParagraph()
                            }
                            up.consume()
                        }
                        // A tap above the first block: over a picture, a line before it
                        val first = layout.visibleItemsInfo.firstOrNull()
                        val isAbove = !isBelow && first != null && first.index == 0 && down.position.y < topPadding + first.offset
                        if (isAbove && !up.isConsumed) {
                            if (floatingBarState != null && floatingBarState.islandMode != PrettyIslandMode.Compact) {
                                floatingBarState.collapse()
                            }
                            if (isShift) {
                                paneSelection.extendTo(PaneSelectionPoint(0))
                            } else {
                                paneSelection.clear()
                                paneBlocks.onGapClicked(null, firstItemKey)
                            }
                        }
                    }
                }
                .let { if (isNoteEmpty && shownItems.isEmpty() && canMoveBlocks) it.pointerHoverIcon(PointerIcon.Text) else it },
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
                contentPadding = PaddingValues(
                    start = if (isTouch) 24.dp else BigPadding,
                    top = listTopPadding,
                    end = if (isTouch) 24.dp else BigPadding,
                    bottom = if (isTouch && floatingBarState != null) 140.dp else BigPadding,
                )
            ) {

                itemsIndexed(items = shownItems, key = { _, item -> item.key }) { itemIndex, item ->
                    val haptic = LocalHapticFeedback.current
        CompositionLocalProvider(
                        LocalPaneTopItemKey provides item.key,
                        LocalPaneTopItemIndex provides itemIndex,
                    ) {
                        PaneBlockFrame(
                            key = item.key, groupId = "", group = itemKeys, index = itemKeyIndices[item.key] ?: -1,
                            isMovable = !item.isAnEmptyLine && !item.isNewParagraph, isTall = item.isTallBlock,
                            isNonTextBlock = item.isNonTextBlock, isTableBlock = item is CompositionItem.Table,
                            isClickSelectableNonTextBlock = item.isClickSelectableNonTextBlock,
                        ) {
                            NoteeCompositionItem(
                                item = item,
                                onEditInEditor = compositionUiState.onEditInEditor,
                                onOpenEmptyDetails = compositionUiState.onOpenEmptyDetails,
                                menus = itemMenuState,
                                depth = 0
                            )
                        }
                    }
                }
                }
                // Nothing is written into a note of a newer Notee

                val scrollbarAlpha = rememberAutoHideScrollbarAlpha(
                    scrollPosition = { scrollState.firstVisibleItemIndex to scrollState.firstVisibleItemScrollOffset },
                    isScrollInProgress = { scrollState.isScrollInProgress },
                    interactionSource = interactionSource,
                    resetKey = activeBufferId,
                )

                VerticalScrollbar(
                    modifier = Modifier
                        .padding(top = DefaultPadding, bottom = DefaultPadding, end = DefaultPadding)
                        .align(Alignment.TopEnd)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = scrollbarAlpha.value }
                        .leadsTheScrollbar(scrollSync, SyncSide.Pane),
                    adapter = rememberPaneScrollbarAdapter(
                        scrollState = scrollState,
                        items = shownItems,
                        bufferId = activeBufferId,
                        lineSpacing = paneLineSpacing,
                    ),
                    interactionSource = interactionSource,
                    style = DefaultMaterialScrollbarStyle(),
                    enablePressToScroll = true,
                )

                if (isTouch) {
                    val showTopFade by remember(scrollState) {
                        derivedStateOf {
                            scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 8
                        }
                    }
                    val fadeAlpha by animateFloatAsState(
                        targetValue = if (showTopFade) 1f else 0f,
                        label = "prettyTopScrollFade",
                    )
                    if (fadeAlpha > 0.01f) {
                        val cardColor = Notee.colors.cardBg
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(20.dp)
                                .graphicsLayer { alpha = fadeAlpha }
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(cardColor, cardColor.copy(alpha = 0f)),
                                    ),
                                ),
                        )
                    }
                    PaneTouchSelectionOverlay(
                        selection = paneSelection,
                        scrollState = scrollState,
                        modifier = Modifier.matchParentSize(),
                    )
                    if (paneSelection.hasAnySelection && !paneSelection.isDraggingTouchHandle) {
                        val blockMenuTarget = paneSelection.blockMenuTargetForActiveSelection()
                        val isReadOnly = isReadOnlyNote || !canMoveBlocks
                        PaneTouchSelectionBar(
                            selection = paneSelection,
                            isReadOnly = isReadOnly,
                            onOpenBlockMenu = if (isReadOnly || blockMenuTarget == null) null else {
                                {
                                    val (menuKey, blockKey) = blockMenuTarget
                                    paneSelection.clear()
                                    paneBlocks.selected = blockKey
                                    itemMenuState.openBlockMenu(menuKey)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp),
                        )
                    }
                }
            }
        }


    }


}

// Floating pill shown on touch devices when cross-block / whole-note selection is active.
@Composable
private fun PaneTouchSelectionBar(
    selection: PaneNoteSelection,
    isReadOnly: Boolean,
    onOpenBlockMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val iconColor = Notee.colors.text
    val dividerColor = Notee.colors.border
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Notee.colors.menuBg,
        border = BorderStroke(1.dp, dividerColor),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!isReadOnly) {
                PaneTouchBarIconButton(
                    icon = ActionbarIconPack.Cut,
                    description = stringResource(Res.string.menu_text_cut),
                    tint = iconColor,
                    onClick = { selection.cutSelection() },
                )
            }
            PaneTouchBarIconButton(
                icon = ActionbarIconPack.Files,
                description = stringResource(Res.string.menu_text_copy),
                tint = iconColor,
                onClick = {
                    selection.copySelection()
                    selection.clear()
                },
            )
            if (!isReadOnly) {
                PaneTouchBarIconButton(
                    icon = ActionbarIconPack.ClipboardPaste,
                    description = stringResource(Res.string.menu_text_paste),
                    tint = iconColor,
                    onClick = { selection.pasteOverSelection() },
                )
            }
            PaneTouchBarIconButton(
                icon = ActionbarIconPack.SelectAll,
                description = stringResource(Res.string.menu_text_select_all_note),
                tint = iconColor,
                onClick = { selection.selectAll() },
            )
            if (!isReadOnly) {
                PaneTouchBarIconButton(
                    icon = ActionbarIconPack.Trash,
                    description = stringResource(Res.string.composition_menu_delete),
                    tint = Notee.colors.error,
                    onClick = { selection.deleteSelection() },
                )
            }
            Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(18.dp).background(dividerColor))
            if (onOpenBlockMenu != null) {
                PaneTouchBarIconButton(
                    icon = ActionbarIconPack.Dots,
                    description = stringResource(Res.string.a11y_node_actions),
                    tint = iconColor,
                    onClick = onOpenBlockMenu,
                )
            }
            PaneTouchBarIconButton(
                icon = NoteeIconPack.X,
                description = stringResource(Res.string.composition_large_close),
                tint = Notee.colors.textMuted,
                onClick = { selection.clear() },
            )
        }
    }
}

@Composable
private fun PaneTouchBarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

// Whether a point of the pane's list, at y, is under its last block, or the list is empty
private fun isBelowTheLastBlock(state: LazyListState, y: Float, topPadding: Float): Boolean {
    val layout = state.layoutInfo
    val last = layout.visibleItemsInfo.lastOrNull()
    return last == null || last.index == layout.totalItemsCount - 1 && y > topPadding + last.offset + last.size
}

// One item of the rendered pane, as the note shows it
@Composable
fun NoteeCompositionItem(
    item: CompositionItem,
    onEditInEditor: ((String) -> Unit)? = null,
    onOpenEmptyDetails: ((String) -> Unit)? = null,
    menus: ItemMenuState? = null,
    depth: Int = 0,
) {
    if (onEditInEditor != null) {
        val activeMenus = menus ?: remember { ItemMenuState() }
        if (item is CompositionItem.Table) {
            val latestTableState = remember(item.key) { mutableStateOf(item.uiState) }
            latestTableState.value = item.uiState
            val menuItem = remember(item.key) { item }
            NoteeItemMenu(
                item = menuItem,
                onEditInEditor = onEditInEditor,
                menus = activeMenus,
                depth = depth,
            ) {
                NoteeTable(
                    modifier = Modifier,
                    uiState = latestTableState.value,
                )
            }
        } else {
            NoteeItemMenu(
                item = item,
                onEditInEditor = onEditInEditor,
                menus = activeMenus,
                depth = depth,
            ) {
                NoteeCompositionItemContent(
                    item = item,
                    onEditInEditor = onEditInEditor,
                    onOpenEmptyDetails = onOpenEmptyDetails,
                    menus = activeMenus,
                    depth = depth,
                )
            }
        }
    } else {
        NoteeCompositionItemContent(
            item = item,
            onEditInEditor = onEditInEditor,
            onOpenEmptyDetails = onOpenEmptyDetails,
            menus = menus,
            depth = depth,
        )
    }
}

// Draws the visual elements of one item without the edit-in-editor menu wrapper
@Composable
private fun NoteeCompositionItemContent(
    item: CompositionItem,
    onEditInEditor: ((String) -> Unit)? = null,
    onOpenEmptyDetails: ((String) -> Unit)? = null,
    menus: ItemMenuState? = null,
    depth: Int = 0,
) {
    when (item) {

        is CompositionItem.Title -> NoteeTitle(
            modifier = Modifier, uiState = item.uiState, menuKey = item.key
        )

        is CompositionItem.Quote -> NoteeQuote(
            modifier = Modifier, quote = item.quote, editing = item.editing, menuKey = item.key
        )

        is CompositionItem.Callout -> NoteeCallout(
            modifier = Modifier, type = item.type, title = item.title, text = item.text,
            titleEditing = item.titleEditing, textEditing = item.textEditing, menuKey = item.key
        )

        is CompositionItem.Divider -> NoteeDivider(
            modifier = Modifier
        )

        is CompositionItem.Text -> {
            val style = NoteeStyle().copy(fontWeight = FontWeight.Normal)
            // The same field for an empty line and for the paragraph typed on it, in another height
            val modifier = if (item.isEmptyLine) Modifier.asAnEmptyLine(style.lineHeight) else Modifier
            // Each line of the paragraph has a handle of its own, where its block's frame shows them
            val rows = LocalPaneRows.current?.takeIf { !item.isEmptyLine }?.also { it.paragraphLines = item.lineCount }
            if (item.editing != null) NoteeShownTextField(
                text = item.text, style = style, editing = item.editing, modifier = modifier, startsFocused = item.isNew,
                caretKey = item.key.takeIf { item.isEmptyLine },
                isItemMenuOpen = menus?.openMenu?.key == item.key,
                closeItemMenu = { menus?.close() },
                paneRows = rows,
            ) else if (item.text.isNotEmpty()) NoteeInlineText(
                modifier = Modifier, style = style, text = item.text
            ) else if (item.isEmptyLine) Spacer(modifier.fillMaxWidth())
        }

        is CompositionItem.ItemList -> NoteeList(
            modifier = Modifier,
            uiState = item.uiState
        )

        is CompositionItem.Table -> NoteeTable(
            modifier = Modifier,
            uiState = item.uiState
        )

        is CompositionItem.Graph -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            PaneGraph(item = item, onEditInEditor = onEditInEditor)
        }

        is CompositionItem.Map -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            PaneMap(item = item, onEditInEditor = onEditInEditor)
        }

        is CompositionItem.Whiteboard -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            PaneWhiteboard(item = item, onEditInEditor = onEditInEditor)
        }

        is CompositionItem.Variable -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            NoteeVariable(
                modifier = Modifier,
                uiState = item.uiState
            )
        }

        // What a section or a frame holds is shown as the pane shows it
        is CompositionItem.Details -> {
            val emptyBodyClick = if (item.items.isEmpty() && onOpenEmptyDetails != null && onEditInEditor != null && LocalPaneBlocks.current != null) {
                { onOpenEmptyDetails(item.key) }
            } else {
                null
            }
            NoteeDetails(
                modifier = Modifier,
                title = item.title,
                isOpen = item.isOpen,
                onOpenChange = item.onOpenChange,
                titleEditing = item.titleEditing,
                menuKey = item.key,
                onEmptyBodyClick = emptyBodyClick,
            ) {
                if (emptyBodyClick != null) {
                    Text(
                        text = "",
                        style = NoteeStyle().copy(fontWeight = FontWeight.Normal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    NoteeCompositionItems(
                        items = item.items,
                        onEditInEditor = onEditInEditor,
                        onOpenEmptyDetails = onOpenEmptyDetails,
                        menus = menus,
                        depth = depth + 1,
                        groupId = item.key
                    )
                }
            }
        }

        is CompositionItem.Api -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            NoteeApi(
                modifier = Modifier,
                uiState = item.uiState
            )
        }

        is CompositionItem.Frame -> NoteeFrame(
            modifier = Modifier,
            name = item.name,
            hint = item.hint,
            hintArgs = item.hintArgs
        ) {
            NoteeCompositionItems(
                items = item.items,
                onEditInEditor = onEditInEditor,
                onOpenEmptyDetails = onOpenEmptyDetails,
                menus = menus,
                depth = depth + 1,
                groupId = item.key
            )
        }

        is CompositionItem.WebClip -> NoteeWebClipCard(
            modifier = Modifier,
            uiState = item.uiState,
        ) {
            NoteeCompositionItems(
                items = item.items,
                onEditInEditor = onEditInEditor,
                onOpenEmptyDetails = onOpenEmptyDetails,
                menus = menus,
                depth = depth + 1,
                groupId = item.key,
            )
        }

        is CompositionItem.Code -> NoteeCode(
            modifier = Modifier,
            code = item.code,
            hint = item.hint,
            editing = item.editing,
            menuKey = item.key,
        )

        is CompositionItem.Attachment -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            NoteeAttachment(
                modifier = Modifier,
                uiState = item.uiState,
                itemKey = item.key,
            )
        }

        is CompositionItem.NoteLink -> CompositionLocalProvider(
            LocalPaneLineSpacing provides EDITOR_LINE_SPACING_DEFAULT,
            LocalPaneFont provides PaneFont.Inter,
        ) {
            NoteeNoteLink(
                modifier = Modifier,
                uiState = item.uiState
            )
        }

        is CompositionItem.Banner -> NoteeBanner(
            modifier = Modifier,
            text = item.text
        )

        is CompositionItem.Unknown -> NoteeUnknown(
            modifier = Modifier,
            raw = item.raw,
            hint = item.hint,
            hintArgs = item.hintArgs
        )

        is CompositionItem.Error -> NoteeError(
            modifier = Modifier,
            raw = item.raw,
            reason = item.reason,
            reasonArgs = item.reasonArgs,
            action = item.action
        )

    }
}

// The items inside a section or a frame, one under the other as in the pane. The parser puts 8
// containers at most one inside the other, so that this goes 8 times deep at most
@Composable
private fun NoteeCompositionItems(
    items: List<CompositionItem>,
    onEditInEditor: ((String) -> Unit)? = null,
    onOpenEmptyDetails: ((String) -> Unit)? = null,
    menus: ItemMenuState? = null,
    depth: Int = 1,
    groupId: String = "",
) {
    // A block moves inside its own section only: these are its list
    val keys = remember(items) { items.filterNot(CompositionItem::isAnEmptyLine).map { it.key } }
    val keyIndices = remember(keys) { keys.withIndex().associate { it.value to it.index } }
    Column(verticalArrangement = Arrangement.spacedBy(MediumPadding)) {
        items.forEach { item ->
            key(item.key) {
                PaneBlockFrame(
                    key = item.key, groupId = groupId, group = keys, index = keyIndices[item.key] ?: -1,
                    isMovable = !item.isAnEmptyLine && !item.isNewParagraph, isTall = item.isTallBlock,
                    isNonTextBlock = item.isNonTextBlock, isTableBlock = item is CompositionItem.Table,
                    isClickSelectableNonTextBlock = item.isClickSelectableNonTextBlock,
                ) {
                    NoteeCompositionItem(
                        item = item,
                        onEditInEditor = onEditInEditor,
                        onOpenEmptyDetails = onOpenEmptyDetails,
                        menus = menus,
                        depth = depth
                    )
                }
            }
        }
    }
}

private fun withPlacedParagraph(items: List<CompositionItem>, placed: PlacedParagraph?): List<CompositionItem> {
    if (placed == null) return items
    if (placed.inside) {
        var changed = false
        val mapped = items.map { item ->
            if (item !is CompositionItem.Details) return@map item
            val next = if (item.key == placed.anchorKey && item.items.none { it.key == placed.item.key }) {
                changed = true
                item.copy(items = item.items + placed.item)
            } else {
                val updated = withPlacedParagraph(item.items, placed)
                if (updated !== item.items) {
                    changed = true
                    item.copy(items = updated)
                } else {
                    item
                }
            }
            next
        }
        return if (changed) mapped else items
    }
    if (items.any { it.key == placed.item.key }) return items
    val anchor = items.indexOfFirst { it.key == placed.anchorKey }
    if (anchor >= 0) {
        return items.toMutableList().apply { add(if (placed.after) anchor + 1 else anchor, placed.item) }
    }
    var changed = false
    val mapped = items.map { item ->
        if (item !is CompositionItem.Details) return@map item
        val updated = withPlacedParagraph(item.items, placed)
        if (updated !== item.items) {
            changed = true
            item.copy(items = updated)
        } else item
    }
    return if (changed) mapped else items
}

// Opens the links of the rendered pane through the note's chosen browser (if any) or the platform default.
// Compose catches only some of what the platform throws: an address it cannot read on desktop, or no
// browser on Android, would end the app
class NoteeUriHandler(
    private val platformUriHandler: UriHandler,
    private val openInPreferredBrowser: ((String) -> Boolean)? = null,
) : UriHandler {

    override fun openUri(uri: String) {
        try {
            if (openInPreferredBrowser?.invoke(uri) == true) return
            platformUriHandler.openUri(uri)
        } catch (e: Exception) {
            // Nothing opens, and the note stays as it is
        }
    }

}

// Whether an item is an empty line of the note, which no handle moves
const val PANE_DETAILS_EMPTY_BODY_TAG = "pane_details_empty_body"

val CompositionItem.isAnEmptyLine get() = this is CompositionItem.Text && isEmptyLine
private val CompositionItem.isNewParagraph get() = this is CompositionItem.Text && isNew

private val CompositionItem.isNonTextBlock: Boolean
    get() = when (this) {
        is CompositionItem.Divider,
        is CompositionItem.Attachment,
        is CompositionItem.Table,
        is CompositionItem.Graph,
        is CompositionItem.Map,
        is CompositionItem.Whiteboard,
        is CompositionItem.Variable,
        is CompositionItem.NoteLink,
        is CompositionItem.Api,
        is CompositionItem.Banner,
        is CompositionItem.Unknown,
        is CompositionItem.Error -> true
        is CompositionItem.Code -> editing == null
        is CompositionItem.Details -> !isOpen
        else -> false
    }

private val CompositionItem.isClickSelectableNonTextBlock: Boolean
    get() = when (this) {
        is CompositionItem.Divider,
        is CompositionItem.Graph,
        is CompositionItem.Map,
        is CompositionItem.Whiteboard,
        is CompositionItem.Variable,
        is CompositionItem.NoteLink,
        is CompositionItem.Api,
        is CompositionItem.Error -> true
        is CompositionItem.Attachment -> uiState.kind != NoteeAttachmentKind.Gallery && !uiState.isVideoCard
        else -> false
    }

// An empty line of the note: one line of the body text high, the gap the list puts under it taken
// from its own height, so that each one adds exactly a line (4.2). What it holds, a field a line
// high, is drawn over the gaps around it
internal fun Modifier.asAnEmptyLine(lineHeight: TextUnit) = layout { measurable, constraints ->
    val height = (lineHeight.toPx() - MediumPadding.toPx()).roundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
}

// The attachments of the items in their order, with their keys, those inside a section or a frame too
private fun attachmentsOf(items: List<CompositionItem>, into: MutableList<Pair<String, NoteeAttachmentUiState>>): List<Pair<String, NoteeAttachmentUiState>> {
    items.forEach { item ->
        when (item) {
            is CompositionItem.Attachment -> into += item.key to item.uiState
            is CompositionItem.Map -> {
                val files = item.uiState.allViewerFiles
                if (files.isNotEmpty()) into += item.key to NoteeAttachmentUiState(kind = NoteeAttachmentKind.Gallery, files = files)
            }
            is CompositionItem.Table -> {
                val files = item.uiState.allViewerFiles
                if (files.isNotEmpty()) into += item.key to NoteeAttachmentUiState(kind = NoteeAttachmentKind.Gallery, files = files)
            }
            is CompositionItem.Details -> attachmentsOf(item.items, into)
            is CompositionItem.Frame -> attachmentsOf(item.items, into)
            is CompositionItem.WebClip -> attachmentsOf(item.items, into)
            else -> Unit
        }
    }
    return into
}

// Closes the large view and clears any copied/active pane selection at the lock of any container
private class LargeViewerLocks(
    private val uiState: CompositionUiState,
    private val viewer: NoteeLargeViewer,
    private val selection: PaneNoteSelection,
) : RememberObserver {
    private var stop: (() -> Unit)? = null

    override fun onRemembered() {
        stop = uiState.onContainerLock {
            withContext(Dispatchers.Main) {
                viewer.close()
                selection.clear()
                NoteeCopiedPaneSelection.clear()
            }
        }
    }

    override fun onForgotten() {
        stop?.invoke()
        stop = null
    }

    override fun onAbandoned() = onForgotten()
}

// The path and stored name of every file the items show, those inside a section or a frame too
private fun filesOf(items: List<CompositionItem>, into: MutableSet<String>): Set<String> {
    items.forEach { item ->
        when (item) {
            is CompositionItem.Attachment -> item.uiState.files.forEach {
                into += it.playbackKey
                if (it.name.isNotEmpty()) into += it.name
            }
            is CompositionItem.Map -> item.uiState.allViewerFiles.mapTo(into) { it.path }
            is CompositionItem.Table -> item.uiState.allViewerFiles.mapTo(into) { it.path }
            is CompositionItem.Details -> filesOf(item.items, into)
            is CompositionItem.Frame -> filesOf(item.items, into)
            is CompositionItem.WebClip -> filesOf(item.items, into)
            else -> Unit
        }
    }
    return into
}

// Opens any closed :::details section that holds offset so a search match inside it can be seen
private fun openDetailsHoldingMatch(items: List<CompositionItem>, built: PaneBuiltText, offset: Int): Boolean {
    var opened = false
    items.forEach { item ->
        when (item) {
            is CompositionItem.Details -> {
                val range = built.itemRangeOf(item.key)
                if (range != null && offset in range) {
                    if (!item.isOpen) {
                        item.onOpenChange(true)
                        opened = true
                    }
                    if (openDetailsHoldingMatch(item.items, built, offset)) opened = true
                }
            }
            is CompositionItem.Frame -> if (openDetailsHoldingMatch(item.items, built, offset)) opened = true
            is CompositionItem.WebClip -> if (openDetailsHoldingMatch(item.items, built, offset)) opened = true
            else -> Unit
        }
    }
    return opened
}

// Scrolls the list to the text of items a key sent the caret to while it is out of view: one under
// the last item shown comes in at the bottom, one above the first at the top. Once composed, it
// takes the focus, and its field keeps its caret in view as it is typed in
private suspend fun bringInTheTextSentTheCaret(items: List<CompositionItem>, list: LazyListState) {
    val index = items.indexOfFirst { item -> (item as? CompositionItem.Text)?.editing?.focus?.let { !it.isTaken } == true }
    if (index < 0) return
    val visible = list.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return
    when {
        index < visible.first().index -> list.scrollToItem(index)
        index > visible.last().index -> {
            list.scrollToItem(index)
            val info = list.layoutInfo
            val placed = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return
            val room = info.viewportEndOffset - info.afterContentPadding - placed.offset - placed.size
            if (room > 0) list.scrollBy(-room.toFloat())
        }
    }
}
