package com.melanoxy.noteelus.ui.screens.editor

import com.melanoxy.noteelus.utils.platformIsDesktop
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import com.melanoxy.noteelus.ui.components.utils.keyboardLeavesNoRoom
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import com.melanoxy.noteelus.ui.components.items.lock.rememberKeptScrollState
import com.melanoxy.noteelus.ui.components.scroller.ScrollSync
import com.melanoxy.noteelus.ui.components.scroller.SyncSide
import com.melanoxy.noteelus.ui.components.scroller.SyncedEditor
import com.melanoxy.noteelus.ui.components.scroller.leadsTheScroll
import com.melanoxy.noteelus.ui.components.scroller.leadsTheScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.World
import com.melanoxy.noteelus.ui.theme.Notee
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.shared_with_me_read_only_banner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.ui.components.fileKit.core.PickerMode
import com.melanoxy.noteelus.ui.components.fileKit.rememberFilePickerLauncher
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchBarEditor
import com.melanoxy.noteelus.ui.components.items.searchBar.isOpenedByTheUser
import com.melanoxy.noteelus.ui.components.items.TextFieldWithLineCount
import com.melanoxy.noteelus.ui.components.items.EditorResultsWay
import com.melanoxy.noteelus.notee.NoteeEditorResults
import kotlinx.coroutines.flow.StateFlow
import com.melanoxy.noteelus.ui.components.items.editorSuggestions.EditorSuggestionChips
import com.melanoxy.noteelus.ui.components.items.editorSuggestions.rememberEditorSuggestions
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteeTabContent
import com.melanoxy.noteelus.ui.components.items.noteeTab.NoteTabMenuAction
import com.melanoxy.noteelus.ui.components.items.toolbar.DefaultResponsiveToolbarStyle
import com.melanoxy.noteelus.ui.components.items.toolbar.ResponsiveToolbar
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.ui.theme.SmallTextSize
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
    LaunchedEffect(true) {
        editorUiState.editorEventSharedFlow.collectLatest { event ->
            when (event) {
                EditorEvent.OpenPickerFiles -> multipleFilesPicker.launch()
            }
        }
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
) {

    // A plain value, not a delegate: a key event must carry the bufferId this field was composed
    // with, not the latest one
    val editorState = editorUiState.editorStateFlow.collectAsState().value
    val toolbarItemList by editorUiState.toolbarItemList.collectAsStateWithLifecycle()
    val isSearchBarForEditorVisible by editorUiState.searchBarEditorUiState.isSearchBarEditorVisible.collectAsStateWithLifecycle()
    val editorHint by editorUiState.editorHintStateFlow.collectAsStateWithLifecycle()
    val isReadOnly by editorUiState.isReadOnlyStateFlow.collectAsStateWithLifecycle()
    val linkField by editorUiState.linkFieldStateFlow.collectAsState()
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

    Column(
        modifier = Modifier
            .onFocusChanged { editorUiState.searchBarEditorUiState.editorHasFocus = it.hasFocus }
            .leadsTheScroll(scrollSync, SyncSide.Editor)
            .padding(top = SmallPadding)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {

        // ---- TAB NOTE SELECTION (IN THE CURRENT SPACE) ----

        NoteeTabContent(
            modifier = Modifier,
            noteeTabUiState = editorUiState.noteeTabUiState,
            onTabMenuAction = onTabMenuAction,
        )

        // ---- SEARCH BAR & REPLACE BAR ----

        AnimatedVisibility(isSearchBarForEditorVisible) {
            SearchBarEditor(
                modifier = Modifier.padding(SmallPadding),
                searchBarEditorUiState = editorUiState.searchBarEditorUiState,
                takesTheFocus = isOpenedByTheUser()
            )
        }

        // ---- READ-ONLY SHARED BANNER ----

        if (isReadOnly) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MediumPadding, vertical = SmallPadding)
                    .clip(RoundedCornerShape(CornerShapeInSize))
                    .background(Notee.colors.insetBg)
                    .padding(horizontal = DefaultPadding, vertical = SmallPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SmallPadding),
            ) {
                Icon(
                    imageVector = ActionbarIconPack.World,
                    contentDescription = null,
                    tint = Notee.colors.textMuted,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(Res.string.shared_with_me_read_only_banner),
                    style = NoteeStyle().copy(fontSize = SmallTextSize, color = Notee.colors.textMuted),
                )
            }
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
            onValueChange = { onEditorTextFieldValueChange(editorState.bufferId, it) },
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
            readOnly = isReadOnly,
        )

        // ---- THE CHOICES, ON A PHONE: CHIPS ABOVE ITS KEYBOARD ----

        if (suggestions != null && suggestions.asChips) EditorSuggestionChips(suggestions)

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
            modifier = if (platformIsDesktop()) {
                Modifier.fillMaxWidth().padding(start = SmallPadding, end = SmallPadding, bottom = SmallPadding).clip(RoundedCornerShape(CornerShapeInSize))
            } else Modifier.fillMaxWidth(),
            responsiveToolbarStyle = DefaultResponsiveToolbarStyle(),
            items = toolbarItemList,
            isFocusable = false,
        )

    }

}
