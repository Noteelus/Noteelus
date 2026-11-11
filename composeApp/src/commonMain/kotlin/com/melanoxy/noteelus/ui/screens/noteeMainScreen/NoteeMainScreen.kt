package com.melanoxy.noteelus.ui.screens.noteeMainScreen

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.ui.screens.settings.SettingsScreen
import com.melanoxy.noteelus.ui.components.items.LeftRightSide
import com.melanoxy.noteelus.ui.components.items.twoPaneLayout.TwoPaneLayout
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBar
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope
import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.ui.components.items.drive.DriveSyncSign
import com.melanoxy.noteelus.ui.components.fileKit.InitFileKit
import com.melanoxy.noteelus.ui.components.fileTree.Bonsai
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerBonsaiStyle
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerElement
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerEvent
import com.melanoxy.noteelus.ui.components.fileTree.ExplorerTree
import com.melanoxy.noteelus.ui.components.fileTree.FolderElement
import com.melanoxy.noteelus.ui.components.fileTree.NoteElement
import com.melanoxy.noteelus.ui.components.fileTree.filterExplorerFolders
import com.melanoxy.noteelus.ui.components.fileTree.favouriteExplorerFolders
import com.melanoxy.noteelus.ui.components.fileTree.node.BranchNode
import com.melanoxy.noteelus.ui.components.fileTree.node.Node
import com.melanoxy.noteelus.ui.components.fileTree.tree.Tree
import com.melanoxy.noteelus.ui.components.items.LeftRightSelector
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionBarUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.scroller.DefaultToolbarScrollbarStyle
import com.melanoxy.noteelus.ui.components.scroller.ThumbStyle
import com.melanoxy.noteelus.ui.components.scroller.ScrollSyncEffect
import com.melanoxy.noteelus.ui.components.scroller.rememberScrollSync
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderSearch
import com.melanoxy.noteelus.ui.screens.composition.CompositionScreen
import com.melanoxy.noteelus.ui.screens.composition.CompositionViewModel
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotHost
import com.melanoxy.noteelus.ui.screens.composition.NoteSnapshotter
import com.melanoxy.noteelus.ui.screens.composition.PaneInsertKind
import com.melanoxy.noteelus.ui.screens.editor.EditorScreen
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.theme.CornerShapeMinSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.DefaultTextSize
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
import com.melanoxy.noteelus.utils.platformIsDesktop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_search_no_result
import noteelus.composeapp.generated.resources.explorer_no_favourite
import noteelus.composeapp.generated.resources.explorer_favourites_only
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import noteelus.composeapp.generated.resources.explorer_sort_by_date
import noteelus.composeapp.generated.resources.explorer_sort_by_name
import noteelus.composeapp.generated.resources.searchbar_search_hint
import org.jetbrains.compose.resources.stringResource

@Composable
fun NoteeMainScreen(
    editorViewModel: EditorViewModel,
    compositionViewModel: CompositionViewModel,
    sharedComponentViewModel: SharedComponentViewModel,
) {


    val isOpenNoteFavorite by sharedComponentViewModel.isOpenNoteFavoriteStateFlow.collectAsStateWithLifecycle()
    val actionBarUiState = sharedComponentViewModel.actionBarUiState
    val paneUiState = compositionViewModel.compositionUiState
    val isFullScreen by paneUiState.isFullScreenStateFlow.collectAsStateWithLifecycle()
    val isSettingsOpen by sharedComponentViewModel.isSettingsOpenStateFlow.collectAsStateWithLifecycle()

    val noteSnapshotter = currentKoinScope().get<NoteSnapshotter>()
    val userPreferencesRepository = currentKoinScope().get<UserPreferencesRepository>()
    val userPreferences by remember(userPreferencesRepository) {
        userPreferencesRepository.userPreferencesFlow
    }.collectAsState(null)
    val textScale = userPreferences?.textScale ?: 1.0f

    // The editor and the pane of the split scroll together, as Réglages say. Full screen shows the pane alone
    val scrollSync = rememberScrollSync(isOn = (userPreferences?.scrollSync ?: true) && !isFullScreen)
    ScrollSyncEffect(scrollSync)

    // Full screen is the rendered pane alone, until its button or Esc on the desktop. The notes stay
    // under it as they are, out of sight: the editor comes back scrolled where the user left it. A
    // note out of sight takes no key, so the focus leaves it
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) focusManager.clearFocus()
    }

    // The save dialog of Télécharger needs it on Android, whichever pane is shown
    InitFileKit()

    // On the Mac a click on a note of the explorer takes the user into it, as in an editor of
    // files. The explorer of a phone never does: the keyboard would open over a note only read
    val editorFocusRequester = remember { FocusRequester() }
    val focusTheEditor: (() -> Unit)? = if (platformIsDesktop()) {
        { editorFocusRequester.requestFocus() }
    } else {
        null
    }

    // « Modifier dans l'éditeur » from the pane: the cursor moves, the editor is shown where only one
    // view is, and it takes the focus once it is on the screen (a phone composes it a frame later)
    var editorFocusRequests by remember { mutableStateOf(0) }
    val compositionUiState = remember(paneUiState) {
        paneUiState.copy(onEditInEditor = { itemKey ->
            paneUiState.onEditInEditor(itemKey)
            sharedComponentViewModel.showEditor()
            paneUiState.onLeaveFullScreen()
            editorFocusRequests++
        }, onInsertBlock = { itemKey, kind ->
            when (kind) {
                // The toolbar's file dialog, and its picker, which the editor holds
                PaneInsertKind.Picture -> compositionViewModel.placeAfter(itemKey)?.let { place ->
                    sharedComponentViewModel.showEditor()
                    editorViewModel.joinFilesAsABlock(place)
                }
                // A text is typed in the editor until the pane writes paragraphs
                PaneInsertKind.Text -> {
                    paneUiState.onInsertBlock(itemKey, kind)
                    sharedComponentViewModel.showEditor()
                    paneUiState.onLeaveFullScreen()
                    editorFocusRequests++
                }
                // The new block shows in the pane, and the editor beside it selects what the toolbar
                // would, ready to be typed over. A phone stays on the pane
                else -> {
                    paneUiState.onInsertBlock(itemKey, kind)
                    if (platformIsDesktop() && !paneUiState.isFullScreenStateFlow.value) editorFocusRequests++
                }
            }
        })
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

    Box(modifier = Modifier.fillMaxSize()) {

        TwoPaneLayout(modifier = Modifier.fillMaxSize().hiddenWhile(isFullScreen),
            twoPaneLayoutUiState = sharedComponentViewModel.twoPaneLayoutUiState,
            actionBarUiState = actionBarUiState.copy(
                explorerContent = {
                    ExplorerContent(actionBarUiState, focusTheEditor = focusTheEditor)
                },
                // On the Mac Réglages take the left panel, in the explorer's place
                settingsContent = {
                    SettingsScreen(
                        onClose = { sharedComponentViewModel.closeSettings() },
                        sharedComponentViewModel = sharedComponentViewModel,
                        background = Color.Transparent,
                    )
                },
            ),
            firstContent = {

                val currentDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = currentDensity.density,
                        fontScale = currentDensity.fontScale * textScale
                    )
                ) {
                    EditorScreen(
                        editorUiState = editorViewModel.editorUiState,
                        onEditorTextFieldValueChange = editorViewModel::onEditorTextFieldValueChange,
                        onKeyShortcutPressed = editorViewModel::onKeyShortcutPressed,
                        focusRequester = editorFocusRequester,
                        scrollSync = scrollSync,
                    )
                }

            },
            secondContent = {

                val currentDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = currentDensity.density,
                        fontScale = currentDensity.fontScale * textScale
                    )
                ) {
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

            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = currentDensity.fontScale * textScale
                )
            ) {
                CompositionScreen(compositionUiState = compositionUiState)
            }
        }

        // Where Exporter en image and en PDF draw the open note, out of sight
        NoteSnapshotHost(snapshotter = noteSnapshotter, itemsOf = compositionViewModel::lightItemsOf)

        // The phones keep Réglages over the whole screen; the Mac shows them in its left panel
        if (isSettingsOpen && !platformIsDesktop()) {
            SettingsScreen(
                onClose = { sharedComponentViewModel.closeSettings() },
                sharedComponentViewModel = sharedComponentViewModel
            )
        }

    }

}

// Measured as when it is shown, so that nothing in it changes, but neither placed, so neither drawn
// nor clicked, nor read out
private fun Modifier.hiddenWhile(isHidden: Boolean): Modifier =
    then(if (isHidden) Modifier.clearAndSetSemantics {} else Modifier)
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { if (!isHidden) placeable.place(0, 0) }
        }

@Composable
fun ExplorerContent(
    actionBarUiState: ActionBarUiState,
    focusTheEditor: (() -> Unit)? = null, // only where a click on a note takes the user into it
    onTreeComposed: (Tree<ExplorerElement>) -> Unit = {},
) {

    val userPreferencesRepository = currentKoinScope().get<UserPreferencesRepository>()
    val userPreferences by remember(userPreferencesRepository) {
        userPreferencesRepository.userPreferencesFlow
    }.collectAsState(null)
    val sortMode = userPreferences?.sortMode ?: SortMode.Manual
    val coroutineScope = rememberCoroutineScope()

    val explorerElements by actionBarUiState.explorerElementsStateFlow.collectAsState()
    val searchFieldValueMutableStateFlow = remember { MutableStateFlow("") }
    val searchQuery by searchFieldValueMutableStateFlow.collectAsState()
    val favouritesOnly by actionBarUiState.favouritesOnlyStateFlow.collectAsState()
    var expandedFoldersBeforeSearch by remember { mutableStateOf<Set<Long>?>(null) }
    var hasRestoredOpenFolders by remember { mutableStateOf(false) }
    val displayedFolders = remember(explorerElements, searchQuery, favouritesOnly) {
        filterExplorerFolders(
            if (favouritesOnly) favouriteExplorerFolders(explorerElements) else explorerElements,
            searchQuery,
        )
    }
    // The search and the favourites filter both narrow the tree
    val isFiltered = searchQuery.isNotEmpty() || favouritesOnly
    val explorerTree = ExplorerTree(displayedFolders, showDates = sortMode == SortMode.Date)
    val listState = rememberLazyListState()
    onTreeComposed(explorerTree)

    // The folders left by a filter open by themselves; once no filter is on, the open/closed state
    // from before comes back
    fun rememberOpenFolders() {
        if (expandedFoldersBeforeSearch == null) {
            expandedFoldersBeforeSearch = explorerTree.nodes
                .filterIsInstance<BranchNode<ExplorerElement>>()
                .filter { it.isExpanded && it.content is FolderElement }
                .map { it.content.id }
                .toSet()
        }
    }
    LaunchedEffect(isFiltered, displayedFolders, userPreferences) {
        val prefs = userPreferences ?: return@LaunchedEffect
        val currentFolderNodes = explorerTree.nodes
            .filterIsInstance<BranchNode<ExplorerElement>>()
            .filter { it.content is FolderElement }

        if (!hasRestoredOpenFolders) {
            val canRestore = currentFolderNodes.isNotEmpty() || (isFiltered && explorerElements.isNotEmpty())
            if (canRestore) {
                val existingFolderIds = explorerElements.map { it.id }.toSet()
                val validStoredIds = prefs.explorerOpenFolderIds
                    .split(",")
                    .mapNotNull { it.trim().toLongOrNull() }
                    .filter { it in existingFolderIds }
                    .toSet()

                if (isFiltered) {
                    expandedFoldersBeforeSearch = validStoredIds
                    explorerTree.expandUntil(0)
                } else {
                    currentFolderNodes.forEach { node ->
                        if (node.content.id in validStoredIds) {
                            explorerTree.expandNode(node)
                        } else {
                            explorerTree.collapseNode(node)
                        }
                    }
                }
                hasRestoredOpenFolders = true
            }
        } else {
            if (isFiltered) {
                explorerTree.expandUntil(0)
            } else if (expandedFoldersBeforeSearch != null) {
                val toExpand = expandedFoldersBeforeSearch!!
                expandedFoldersBeforeSearch = null
                currentFolderNodes.forEach { node ->
                    if (node.content.id in toExpand) {
                        explorerTree.expandNode(node)
                    } else {
                        explorerTree.collapseNode(node)
                    }
                }
            }
        }
    }

    // Write open folders to preferences whenever the user opens or closes a folder, but only while no filter is on
    LaunchedEffect(hasRestoredOpenFolders, isFiltered) {
        if (!hasRestoredOpenFolders || isFiltered) return@LaunchedEffect
        var previousOpenIds: Set<Long>? = null
        snapshotFlow {
            explorerTree.nodes
                .filterIsInstance<BranchNode<ExplorerElement>>()
                .filter { it.content is FolderElement && it.isExpanded }
                .map { it.content.id }
                .toSet()
        }.collect { openIds ->
            if (previousOpenIds == null) {
                previousOpenIds = openIds
            } else if (openIds != previousOpenIds) {
                previousOpenIds = openIds
                userPreferencesRepository.setExplorerOpenFolderIds(openIds)
            }
        }
    }

    LaunchedEffect(true) {

        actionBarUiState.explorerEventSharedFlow.collectLatest { event ->
            when (event) {
                ExplorerEvent.ExpandAllExplorerItems -> explorerTree.expandUntil(0) // the folders, the only rows with something under them
                ExplorerEvent.CollapseAllExplorerItems -> explorerTree.collapseAll()
                ExplorerEvent.UnselectNode -> explorerTree.clearSelection()
                is ExplorerEvent.FocusElement -> {
                    val folderNode = explorerTree.nodes.firstOrNull {
                        it.content is FolderElement && it.content.id == event.folderId
                    } ?: return@collectLatest
                    explorerTree.expandNode(folderNode)
                    val targetNode = if (event.noteId != null &&
                        (folderNode.content as? FolderElement)?.children?.any { it.id == event.noteId } == true
                    ) {
                        snapshotFlow {
                            explorerTree.nodes.firstOrNull {
                                it.content is NoteElement && it.content.id == event.noteId
                            }
                        }.first { it != null }!!
                    } else {
                        folderNode
                    }
                    explorerTree.clearSelection()
                    explorerTree.selectNode(targetNode)
                    val index = explorerTree.nodes.indexOf(targetNode)
                    if (index >= 0) listState.scrollToItem(index)
                }
            }
        }

    }

    // A sync running or failed, or a note to settle: a sign that opens Réglages, where Drive is
    val driveSync = currentKoinScope().getOrNull<DriveSync>()
    val driveState by remember(driveSync) { driveSync?.state ?: MutableStateFlow<DriveSyncState>(DriveSyncState.Off) }.collectAsState()
    val driveConflicts by remember(driveSync) { driveSync?.conflicts ?: flowOf(emptyList()) }.collectAsState(emptyList())
    DriveSyncSign(
        state = driveState,
        conflictCount = driveConflicts.count { !it.mergingByHand },
        onClick = { actionBarUiState.onActionClick(ActionBarAction.OpenNoteeSettings) },
        modifier = Modifier.padding(top = SmallPadding),
    )

    Row(
        modifier = Modifier.height(IntrinsicSize.Min)
            .padding(top = MediumPadding, bottom = DefaultPadding),
    ) {

        NoteeSearchBar(
            modifier = Modifier.weight(1f),
            accentColor = Notee.colors.focus,
            escapeClearsTheField = true,
            noteeSearchBarUiState = NoteeSearchBarUiState(leadingIcon = ActionbarIconPack.FolderSearch,
                leadingIconSearchOptionListStateFlow = null,
                hintResourceId = Res.string.searchbar_search_hint,
                trailingHintStateFlow = null,
                searchFieldValueStateFlow = searchFieldValueMutableStateFlow,
                onSearchBarTextFieldValueChange = { newQuery ->
                    if (newQuery.isNotEmpty()) rememberOpenFolders()
                    searchFieldValueMutableStateFlow.value = newQuery
                }),
        )


        LeftRightSelector(
            modifier = Modifier.padding(SmallPadding),
            leftLabel = stringResource(Res.string.explorer_sort_by_name),
            rightLabel = stringResource(Res.string.explorer_sort_by_date),
            backgroundColor = Notee.colors.controlRestBg,
            activeSide = when (sortMode) {
                SortMode.Name -> LeftRightSide.Left
                SortMode.Date -> LeftRightSide.Right
                SortMode.Manual -> null
            },
            onLeftClick = {
                coroutineScope.launch {
                    userPreferencesRepository.setSortMode(SortMode.Name)
                }
            },
            onRightClick = {
                coroutineScope.launch {
                    userPreferencesRepository.setSortMode(SortMode.Date)
                }
            },
            // The ribbon shows only the favourite notes; Nom or Date stays lit for their order
            endIcon = ActionbarIconPack.Bookmark,
            endLitIcon = ActionbarIconPack.BookmarkFilled,
            endLabel = stringResource(Res.string.explorer_favourites_only),
            isEndLit = favouritesOnly,
            onEndClick = {
                if (!favouritesOnly) rememberOpenFolders()
                actionBarUiState.onToggleFavouritesOnly()
            },
        )

    }

    ResponsiveToolbar(
        modifier = Modifier.fillMaxWidth(),
        responsiveToolbarStyle = ResponsiveToolbarStyle(
            iconSize = if (platformIsDesktop()) SmallIconSize else IconSize,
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
        items = actionBarUiState.explorerToolItem,
    )

    if (platformIsDesktop())
    // The same line as the one beside the Mac bar's icons, the owner's reference
    HorizontalDivider(
        modifier = Modifier.fillMaxWidth().padding(DefaultPadding),
        color = Notee.colors.divider,
        thickness = 2.dp
    )

    Box(
        modifier = Modifier.padding(bottom = MediumPadding)
    ) {

        BonsaiContent(
            modifier = Modifier.padding(top = DefaultPadding).let {
                    if (platformIsDesktop()) it.border(
                        1.dp, Notee.colors.border, RoundedCornerShape(
                            CornerShapeMinSize
                        )
                    ).background(Notee.colors.cardBg, RoundedCornerShape(CornerShapeMinSize)) else it
                }, tree = explorerTree, actionBarUiState = actionBarUiState, listState = listState,
            focusTheEditor = focusTheEditor,
            showDates = sortMode == SortMode.Date,
        )

        if (isFiltered && displayedFolders.isEmpty()) {
            Text(
                text = stringResource(
                    if (searchQuery.isEmpty()) Res.string.explorer_no_favourite else Res.string.explorer_search_no_result
                ),
                modifier = Modifier.padding(top = DefaultPadding).padding(MediumPadding),
                style = NoteeStyle(),
                color = Notee.colors.icon,
                maxLines = 1,
            )
        }

    }

}

@Composable
fun BonsaiContent(
    modifier: Modifier,
    tree: Tree<ExplorerElement>,
    actionBarUiState: ActionBarUiState,
    listState: LazyListState = rememberLazyListState(),
    focusTheEditor: (() -> Unit)? = null,
    showDates: Boolean = false,
) {

    val clipboard by actionBarUiState.explorerClipboardStateFlow.collectAsState()

    // The highlight lives in the tree and the ViewModel follows it, so Trash acts on what is seen.
    // A row that goes away, collapsed or deleted, takes the selection with it
    LaunchedEffect(tree) {
        snapshotFlow { tree.selectedNodes.singleOrNull()?.content }.collect {
            actionBarUiState.onActionClick(ActionBarAction.ExplorerHighlightChanged(it))
        }
    }

    val selectNode: (Node<ExplorerElement>, Boolean) -> Unit = { node, withItsCaret ->
        actionBarUiState.onActionClick(ActionBarAction.SelectExplorerItem(node.content, withItsCaret))
        tree.clearSelection()
        tree.selectNode(node)
    }

    Bonsai(
        tree = tree,
        style = ExplorerBonsaiStyle(showDates, clipboard),
        modifier = modifier,
        listState = listState,
        // No double click: a click on a row acts at once instead of waiting 300 ms for a second one
        onDoubleClick = null,
        onClick = { node ->
            // The note opens with the cursor where the user left it, and the editor takes the
            // focus at once: the field of the note opened takes it over, see TextFieldWithLineCount
            val takesTheUserIn = focusTheEditor != null && node.content is NoteElement
            selectNode(node, takesTheUserIn)
            if (takesTheUserIn) focusTheEditor?.invoke()
            if (node is BranchNode) {
                tree.toggleExpansion(node)
            }
        },
        onLongClick = { selectNode(it, false) }
    )
}
