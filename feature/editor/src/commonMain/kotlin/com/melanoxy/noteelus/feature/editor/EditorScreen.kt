package com.melanoxy.noteelus.feature.editor

import com.melanoxy.noteelus.feature.shell.noteeTab.LocalTabsInBand
import com.melanoxy.noteelus.core.common.platformIsDesktop
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.utils.keyboardLeavesNoRoom
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import com.melanoxy.noteelus.core.designsystem.utils.rememberKeptScrollState
import com.melanoxy.noteelus.feature.pane.ScrollSync
import com.melanoxy.noteelus.feature.pane.SyncSide
import com.melanoxy.noteelus.feature.pane.SyncedEditor
import com.melanoxy.noteelus.feature.pane.leadsTheScroll
import com.melanoxy.noteelus.feature.pane.leadsTheScrollbar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.core.filekit.LocalAppConfiguration
import com.melanoxy.noteelus.core.database.model.KeyShortcut
import com.melanoxy.noteelus.core.filekit.core.PickerMode
import com.melanoxy.noteelus.core.filekit.core.PickerType
import com.melanoxy.noteelus.core.filekit.rememberFilePickerLauncher
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.dialog_box_edit_before_import
import com.melanoxy.noteelus.feature.pane.searchBar.SearchBarEditor
import com.melanoxy.noteelus.feature.pane.LocalPaneInUseOfTwo
import com.melanoxy.noteelus.feature.pane.LocalPrettyViewFloatingBarState
import com.melanoxy.noteelus.feature.pane.PrettyIslandMode
import com.melanoxy.noteelus.feature.pane.searchBar.isOpenedByTheUser
import com.melanoxy.noteelus.feature.editor.items.TextFieldWithLineCount
import com.melanoxy.noteelus.feature.pane.EditorResultsWay
import com.melanoxy.noteelus.core.notee.NoteeEditorResults
import kotlinx.coroutines.flow.StateFlow
import com.melanoxy.noteelus.feature.editor.items.editorSuggestions.EditorSuggestionChips
import com.melanoxy.noteelus.feature.editor.items.editorSuggestions.rememberEditorSuggestions
import com.melanoxy.noteelus.feature.whiteboard.WhiteboardNotePickerDialog
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.feature.shell.noteeTab.NoteTabMenuAction
import com.melanoxy.noteelus.core.designsystem.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.feature.editor.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallTextSize
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.stringResource

// The file picker of Média and of the pane's pictures. Composed where it stays whichever view a
// phone shows, so that choosing pictures from the pane never takes the user to the editor
@Composable
fun EditorFilePicker(editorUiState: EditorUiState) {
    val multipleFilesPicker = rememberFilePickerLauncher(
        mode = PickerMode.Multiple(),
        title = "Multiple files picker", // todo replace with StringResources
        initialDirectory = null,
        onResult = editorUiState.onSelectedNewFilesToJoin,
        platformSettings = LocalAppConfiguration.current.platformSettings
    )
    val mediaToEditPicker = rememberFilePickerLauncher(
        type = PickerType.ImageAndVideo,
        mode = PickerMode.Single,
        title = stringResource(Res.string.dialog_box_edit_before_import),
        initialDirectory = null,
        onResult = editorUiState.onSelectedMediaToEdit,
        platformSettings = LocalAppConfiguration.current.platformSettings,
    )
    LaunchedEffect(true) {
        editorUiState.editorEventSharedFlow.collectLatest { event ->
            when (event) {
                EditorEvent.OpenPickerFiles -> multipleFilesPicker.launch()
                EditorEvent.OpenPickerMediaToEdit -> mediaToEditPicker.launch()
            }
        }
    }
    val whiteboardPicker by editorUiState.whiteboardPickerRequestFlow.collectAsStateWithLifecycle()
    whiteboardPicker?.let { req ->
        WhiteboardNotePickerDialog(
            boardsOnly = true,
            candidates = req.candidates,
            onPick = req.onPick,
            onDismiss = req.onDismiss,
        )
    }
}

@Composable
fun EditorScreen(
    editorUiState: EditorUiState,
    onEditorTextFieldValueChange: (Long, TextFieldValue) -> Unit,
    onKeyShortcutPressed: (KeyShortcut) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() }, // gives the note the focus
    scrollSync: ScrollSync? = null, // the split's editor scrolls with the pane beside it
    // What a tab's menu does to its note: the explorer does it (NoteeMainScreen)
    onTabMenuAction: ((noteId: Long, NoteTabMenuAction) -> Unit)? = null,
    // What the note's formulas give, from the pane's computation, for the editor to show beside them
    editorResults: StateFlow<NoteeEditorResults?>? = null,
    resultsWay: EditorResultsWay = EditorResultsWay.After,
    // The names the files were added with, by their stored names: the identifiers folded show them
    fileNames: StateFlow<Map<String, String>>? = null,
    showTabAdditionalOptions: Boolean = true,
    showTabNewNoteButton: Boolean = true,
) {

    // A plain value, not a delegate: a key event must carry the bufferId this field was composed
    // with, not the latest one
    val editorState = editorUiState.editorStateFlow.collectAsState().value
    val toolbarItemList by editorUiState.toolbarItemList.collectAsStateWithLifecycle()
    val isSearchBarForEditorVisible by editorUiState.searchBarEditorUiState.isSearchBarEditorVisible.collectAsStateWithLifecycle()
    val editorHint by editorUiState.editorHintStateFlow.collectAsStateWithLifecycle()
    val linkField by editorUiState.linkFieldStateFlow.collectAsState()
    val isReadOnly by editorUiState.isReadOnlyStateFlow.collectAsStateWithLifecycle()
    val remoteCursors by editorUiState.remoteCursorsStateFlow.collectAsStateWithLifecycle()
    val results = editorResults?.collectAsState()?.value
    val names = fileNames?.collectAsState()?.value.orEmpty()

    DisposableEffect(editorUiState.searchBarEditorUiState) {
        onDispose { editorUiState.searchBarEditorUiState.editorHasFocus = false }
    }

    val textScrollState = rememberKeptScrollState("editor")
    if (scrollSync != null) SyncedEditor(scrollSync, textScrollState, editorState.bufferId, editorState.textFieldValue)
    LaunchedEffect(editorUiState, scrollSync) {
        val target = editorUiState.onSyncCursorFromPaneEdit?.invoke()
        if (target != null) {
            scrollSync?.openEditorAtOffset(target.first, target.second)
        }
    }

    val isDesktop = platformIsDesktop()
    val tabs by editorUiState.noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val selectedTabIndex = tabs.indexOfFirst { it.selected }

    Column(
        modifier = Modifier
            .onFocusChanged { editorUiState.searchBarEditorUiState.editorHasFocus = it.hasFocus }
            .leadsTheScroll(scrollSync, SyncSide.Editor)
            .padding(top = if (isDesktop || LocalTabsInBand.current) 0.dp else SmallPadding)
            .padding(horizontal = if (isDesktop) DefaultPadding else 0.dp)
            .fillMaxSize()
            .background(if (isDesktop) Notee.colors.windowBg else MaterialTheme.colorScheme.primaryContainer)
    ) {

        // ---- TAB NOTE SELECTION (IN THE CURRENT SPACE) ----

        NoteeTabContent(
            modifier = Modifier,
            noteeTabUiState = editorUiState.noteeTabUiState,
            onTabMenuAction = onTabMenuAction,
            showAdditionalOptions = showTabAdditionalOptions,
            showNewNoteButton = showTabNewNoteButton,
        )

        val editorCardShape = RoundedCornerShape(
            topStart = if (selectedTabIndex == 0) 0.dp else 10.dp,
            topEnd = 10.dp,
            bottomEnd = 10.dp,
            bottomStart = 10.dp,
        )
        val editorBodyModifier = if (isDesktop) {
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(editorCardShape)
                .background(Notee.colors.cardBg, editorCardShape)
                .border(1.dp, Notee.colors.cardBorder, editorCardShape)
        } else {
            Modifier.weight(1f).fillMaxWidth()
        }

        Column(modifier = editorBodyModifier) {

        // ---- SEARCH BAR & REPLACE BAR ----

        // On a tablet with the note beside it, the search opened from the note's island shows
        // there: one bar, not two asking for the focus
        val isSearchInTheIsland = LocalPaneInUseOfTwo.current != null &&
            LocalPrettyViewFloatingBarState.current?.islandMode == PrettyIslandMode.Search
        AnimatedVisibility(isSearchBarForEditorVisible && !isSearchInTheIsland) {
            SearchBarEditor(
                modifier = Modifier.padding(SmallPadding),
                searchBarEditorUiState = editorUiState.searchBarEditorUiState,
                takesTheFocus = isOpenedByTheUser()
            )
        }

        if (isReadOnly) {
            com.melanoxy.noteelus.feature.shell.drive.SharedNoteReadOnlyBanner(
                onCopyToSpace = editorUiState.onCopyReadOnlyToSpace,
                onSync = editorUiState.onSyncReadOnly,
            )
        }

        // ---- EDITOR ----

        val suggestions = rememberEditorSuggestions(
            bufferId = editorState.bufferId,
            value = editorState.textFieldValue,
            namesOf = editorUiState.suggestionNamesOf,
            onTake = { change -> editorUiState.onSuggestionTaken(editorState.bufferId, change) },
            noteLinks = editorUiState.noteLinkChoices,
        )

        TextFieldWithLineCount(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = DefaultPadding)
                .padding(start = MediumPadding, end = DefaultPadding),
            bufferId = editorState.bufferId,
            textFieldValue = editorState.textFieldValue,
            onValueChange = { newValue ->
                val baseChange = editorUiState.onFieldValueChange
                if (baseChange != null) {
                    baseChange(editorState.bufferId, editorState.textFieldValue.text, newValue)
                } else {
                    onEditorTextFieldValueChange(editorState.bufferId, newValue)
                }
            },
            onBaseValueChange = editorUiState.onFieldValueChange?.let { baseChange ->
                { baseText, newValue -> baseChange(editorState.bufferId, baseText, newValue) }
            },
            onKeyShortcutPressed = onKeyShortcutPressed,
            focusRequester = focusRequester,
            scrollState = textScrollState,
            onTextLayout = { scrollSync?.onEditorLayout(it) },
            suggestions = suggestions,
            linkField = linkField?.takeIf { it.bufferId == editorState.bufferId },
            onLinkFieldConfirm = editorUiState.onLinkFieldConfirm,
            onLinkFieldDismiss = editorUiState.onLinkFieldDismiss,
            acceptsFiles = editorUiState.acceptsFiles,
            onDropFiles = { files, text, offset -> editorUiState.onDropFiles(files, FileDropPlace(editorState.bufferId, text, offset)) },
            onPasteFiles = editorUiState.onPasteFiles,
            // The session's value of this note now, ahead of the field by the keys of this frame
            newestValue = {
                editorUiState.editorStateFlow.value.takeIf { it.bufferId == editorState.bufferId }?.textFieldValue ?: editorState.textFieldValue
            },
            results = results,
            resultsWay = resultsWay,
            fileNames = names,
            namesOf = editorUiState.suggestionNamesOf,
            onStep = { change -> editorUiState.onSuggestionTaken(editorState.bufferId, change) },
            scrollbarModifier = Modifier.leadsTheScrollbar(scrollSync, SyncSide.Editor),
            onEditorTextPress = remember(scrollSync) { scrollSync?.let { sync -> { sync.onEditorTextPress() } } },
            readOnly = isReadOnly,
            remoteCursors = remoteCursors,
        )

        // ---- THE CHOICES, ON A PHONE: CHIPS ABOVE ITS KEYBOARD ----

        if (!isReadOnly && suggestions != null && suggestions.asChips) EditorSuggestionChips(suggestions)

        // ---- HINT ABOUT THE LINES OF THE CURSOR ----

        editorHint?.let { hint ->
            Text(
                modifier = Modifier.fillMaxWidth().padding(horizontal = MediumPadding, vertical = SmallPadding),
                text = stringResource(hint.text, *hint.args.toTypedArray()),
                style = NoteeStyle().copy(
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    fontSize = SmallTextSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        // ---- TOOLBAR FOR EDITOR ----
        // The buttons work on the note's selection and the user goes on typing after them: the
        // note keeps the focus, and a phone keeps its keyboard as it was
        if (!isReadOnly && !keyboardLeavesNoRoom()) ResponsiveToolbar(
            // On a desktop the bar floats in the editor's card, rounded as the window's corners are: a
            // square slab stuck out of them. A phone keeps it edge to edge over its bottom bar
            modifier = if (isDesktop) {
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            } else Modifier.fillMaxWidth(),
            responsiveToolbarStyle = DefaultResponsiveToolbarStyle(),
            items = toolbarItemList,
            isFocusable = false,
        )

        }

    }

}
