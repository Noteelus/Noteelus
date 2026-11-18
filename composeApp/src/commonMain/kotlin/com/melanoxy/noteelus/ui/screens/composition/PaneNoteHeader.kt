package com.melanoxy.noteelus.ui.screens.composition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.entities.note.NoteEntity
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.data.local.domain.model.inExplorerOrder
import com.melanoxy.noteelus.data.local.domain.model.place
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.SmallIconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.snackbar_field_empty
import noteelus.composeapp.generated.resources.tab_bar_next_note
import noteelus.composeapp.generated.resources.tab_bar_previous_note

/** True when a host desktop window title bar displays the note title & navigation while Pretty view is maximized. */
val LocalWindowTitleBarHostsMaximizedNoteHeader = compositionLocalOf { false }

/**
 * Shared state and actions for the current note's title, folder/container sibling navigation, and inline rename.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PaneNoteHeaderController(
    private val noteRepository: NoteRepository,
    userPreferencesRepository: UserPreferencesRepository?,
    private val noteeManager: NoteeManager,
    private val scope: CoroutineScope,
) {
    private val noteEditorSession = noteRepository.noteEditorSession

    val noteTitleStateFlow: StateFlow<String?> = noteEditorSession.editorStateFlow
        .map { it.noteId }
        .distinctUntilChanged()
        .flatMapLatest { noteId ->
            if (noteId == null) flowOf(null)
            else noteRepository.getNoteById(noteId).map { it?.title?.takeIf(String::isNotBlank) }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    private val notesInCurrentPlaceStateFlow: StateFlow<List<NoteEntity>> =
        combine(
            noteEditorSession.editorStateFlow.map { it.place }.distinctUntilChanged(),
            userPreferencesRepository?.userPreferencesFlow?.map { it.sortMode }?.distinctUntilChanged() ?: flowOf(SortMode.Manual),
        ) { place, sortMode -> place to sortMode }
            .flatMapLatest { (place, sortMode) ->
                val notes = when (place) {
                    is NotePlace.Folder -> noteRepository.getNotesAssociatedWithAFolderFlow(place.folderId)
                    is NotePlace.Container -> noteRepository.getNotesDirectlyInContainerFlow(place.containerId)
                    null -> null
                }
                notes?.map { it.inExplorerOrder(sortMode) } ?: flowOf(emptyList())
            }
            .stateIn(scope, SharingStarted.WhileSubscribed(), emptyList())

    val canNavigateNotesStateFlow: StateFlow<Boolean> = notesInCurrentPlaceStateFlow
        .map { it.size > 1 }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), false)

    fun moveCurrentNoteBy(delta: Int) {
        val notes = notesInCurrentPlaceStateFlow.value
        if (notes.size <= 1) return
        val currentId = noteEditorSession.openNoteId ?: return
        val index = notes.indexOfFirst { it.id == currentId }
        if (index == -1) return
        val nextId = notes[(index + delta + notes.size) % notes.size].id
        scope.launch {
            noteEditorSession.openNote(nextId)
        }
    }

    fun renameCurrentNote(newTitle: String) {
        val noteId = noteEditorSession.openNoteId ?: return
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
            return
        }
        scope.launch {
            noteRepository.renameNote(noteId, trimmed)
        }
    }
}

/**
 * Renders the current note's left-aligned title with double-click inline rename and hover sibling navigation chevrons.
 */
@Composable
fun RowScope.PaneNoteHeaderTitleAndNav(
    noteTitle: String?,
    canNavigateNotes: Boolean,
    isBandHovered: Boolean,
    isEditingTitle: Boolean,
    onEditingTitleChange: (Boolean) -> Unit,
    onPreviousNoteClick: () -> Unit,
    onNextNoteClick: () -> Unit,
    onRenameNote: (String) -> Unit,
    leadingContent: @Composable RowScope.() -> Unit = {},
) {
    var draft by remember { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(noteTitle) {
        onEditingTitleChange(false)
    }

    Row(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent()

        val showNavChevrons = noteTitle != null && !isEditingTitle && isBandHovered && canNavigateNotes
        AnimatedVisibility(
            visible = showNavChevrons,
            enter = fadeIn() + expandHorizontally(expandFrom = Alignment.Start),
            exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start),
        ) {
            Row(
                modifier = Modifier.padding(start = SmallPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NoteeIconButton(
                    icon = ActionbarIconPack.ChevronLeft,
                    onClick = onPreviousNoteClick,
                    tooltip = Res.string.tab_bar_previous_note,
                    size = SmallIconSize,
                    iconSize = 14.dp,
                    canFocus = false,
                )
                NoteeIconButton(
                    icon = ActionbarIconPack.ChevronRight,
                    onClick = onNextNoteClick,
                    tooltip = Res.string.tab_bar_next_note,
                    size = SmallIconSize,
                    iconSize = 14.dp,
                    canFocus = false,
                )
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
        ) {
            noteTitle?.let { title ->
                if (isEditingTitle) {
                    val focusRequester = remember { FocusRequester() }
                    var hadFocus by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.text,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .widthIn(min = 100.dp, max = 320.dp)
                            .padding(horizontal = DefaultPadding)
                            .background(Notee.colors.cardBg, RoundedCornerShape(4.dp))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .focusRequester(focusRequester)
                            .semantics { testTag = "pretty_top_bar_note_title_field" }
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    hadFocus = true
                                } else if (hadFocus && isEditingTitle) {
                                    if (draft.text.isNotBlank()) onRenameNote(draft.text)
                                    onEditingTitleChange(false)
                                }
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.Enter, Key.NumPadEnter -> {
                                        onRenameNote(draft.text)
                                        onEditingTitleChange(false)
                                        true
                                    }
                                    Key.Escape -> {
                                        onEditingTitleChange(false)
                                        true
                                    }
                                    else -> false
                                }
                            },
                    )
                } else {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Notee.colors.textMuted,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .semantics { testTag = "pretty_top_bar_note_title" }
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onDoubleClick = {
                                    draft = TextFieldValue(title, TextRange(0, title.length))
                                    onEditingTitleChange(true)
                                },
                                onClick = {},
                            )
                            .padding(
                                start = if (showNavChevrons) SmallPadding else MediumPadding,
                                end = MediumPadding,
                            ),
                    )
                }
            }
        }
    }
}

/**
 * Hover-aware wrapper around [PaneNoteHeaderTitleAndNav] for standalone bars such as [com.melanoxy.noteelus.ui.window.MacTitleBar].
 */
@Composable
fun RowScope.HoverablePaneNoteHeader(
    noteTitle: String?,
    canNavigateNotes: Boolean,
    onPreviousNoteClick: () -> Unit,
    onNextNoteClick: () -> Unit,
    onRenameNote: (String) -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    var isEditingTitle by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.weight(1f).fillMaxHeight().hoverable(hoverSource),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaneNoteHeaderTitleAndNav(
            noteTitle = noteTitle,
            canNavigateNotes = canNavigateNotes,
            isBandHovered = isHovered,
            isEditingTitle = isEditingTitle,
            onEditingTitleChange = { isEditingTitle = it },
            onPreviousNoteClick = onPreviousNoteClick,
            onNextNoteClick = onNextNoteClick,
            onRenameNote = onRenameNote,
        )
    }
}
