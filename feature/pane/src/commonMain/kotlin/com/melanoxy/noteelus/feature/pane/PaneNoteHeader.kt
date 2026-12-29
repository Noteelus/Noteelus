package com.melanoxy.noteelus.feature.pane

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.melanoxy.noteelus.core.database.model.SortMode
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.notes.repository.noteRepository.openNoteSiblingMetasFlow
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.NoteeManager
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.core.designsystem.components.NoteeOutlinedTextField
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenu
import com.melanoxy.noteelus.core.designsystem.menu.NoteeMenuEntry
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronDown
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Plus
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.SmallIconSize
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding
import com.melanoxy.noteelus.core.common.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_button
import com.melanoxy.noteelus.core.resources.dialog_box_confirm_delete
import com.melanoxy.noteelus.core.resources.dialog_box_dismiss_button
import com.melanoxy.noteelus.core.resources.dialog_box_hint_note_name
import com.melanoxy.noteelus.core.resources.dialog_box_text_delete_note
import com.melanoxy.noteelus.core.resources.dialog_box_title_delete_note
import com.melanoxy.noteelus.core.resources.explorer_tool_delete
import com.melanoxy.noteelus.core.resources.file_name_untitled
import com.melanoxy.noteelus.core.resources.pane_header_switch_note
import com.melanoxy.noteelus.core.resources.snackbar_field_empty
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** True when a host desktop window title bar displays the note title & navigation while Pretty view is maximized. */
val LocalWindowTitleBarHostsMaximizedNoteHeader = compositionLocalOf { false }

data class PaneNoteHeaderItem(
    val id: Long,
    val title: String,
    val icon: String? = null,
)

/**
 * Shared state and actions for the current note's title, folder/container sibling note list, and inline rename.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PaneNoteHeaderController(
    private val noteRepository: NoteRepository,
    userPreferencesRepository: UserPreferencesRepository?,
    private val noteeManager: NoteeManager,
    private val scope: CoroutineScope,
) {
    private val noteEditorSession = noteRepository.noteEditorSession

    val currentNoteIdStateFlow: StateFlow<Long?> = noteEditorSession.editorStateFlow
        .map { it.noteId }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    val noteTitleStateFlow: StateFlow<String?> = currentNoteIdStateFlow
        .flatMapLatest { noteId ->
            if (noteId == null) flowOf(null)
            else noteRepository.getNoteById(noteId).map { it?.title?.takeIf(String::isNotBlank) }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(), null)

    val notesInCurrentPlaceStateFlow: StateFlow<List<PaneNoteHeaderItem>> =
        noteRepository.openNoteSiblingMetasFlow(
            userPreferencesRepository?.userPreferencesFlow?.map { it.sortMode } ?: flowOf(SortMode.Manual),
        )
            .map { notes -> notes.map { PaneNoteHeaderItem(it.id, it.title, it.icon) } }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.WhileSubscribed(), emptyList())

    val canCreateNoteStateFlow: StateFlow<Boolean> = noteEditorSession.editorStateFlow
        .map { state ->
            state.place != null && (state.noteId == null || state.noteId !in noteEditorSession.readOnlyNoteIds())
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), false)

    val canNavigateNotesStateFlow: StateFlow<Boolean> = combine(
        notesInCurrentPlaceStateFlow,
        canCreateNoteStateFlow,
    ) { notes, canCreate ->
        notes.size > 1 || (notes.isNotEmpty() && canCreate)
    }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), false)

    fun openNote(noteId: Long) {
        if (noteEditorSession.openNoteId == noteId) return
        scope.launch {
            noteEditorSession.openNote(noteId)
        }
    }

    fun createNewNoteInCurrentPlace(promptForTitle: Boolean = false) {
        val state = noteEditorSession.editorStateFlow.value
        val place = state.place ?: return
        val noteId = state.noteId
        if (noteId != null && noteId in noteEditorSession.readOnlyNoteIds()) return
        if (!promptForTitle) {
            scope.launch {
                noteRepository.createNewNote(place)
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

    fun canRenameCurrentNote(): Boolean {
        val noteId = noteEditorSession.editorStateFlow.value.noteId ?: return false
        return noteId !in noteEditorSession.readOnlyNoteIds()
    }

    fun renameCurrentNote(newTitle: String) {
        val noteId = noteEditorSession.openNoteId ?: return
        if (noteId in noteEditorSession.readOnlyNoteIds()) return
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            noteeManager.triggerNoteeSnackBar(NativeText.ResourceText(Res.string.snackbar_field_empty))
            return
        }
        scope.launch {
            noteRepository.renameNote(noteId, trimmed)
        }
    }

    fun canDeleteNote(noteId: Long): Boolean = noteId !in noteEditorSession.readOnlyNoteIds()

    fun confirmDeleteNote(noteId: Long, title: String) {
        if (!canDeleteNote(noteId)) return
        noteeManager.triggerNoteeDialogBox(
            noteeDialogBoxStateItem = NoteeDialogBoxStateItem(
                topCenterImageVector = ActionbarIconPack.Trash,
                dialogTitleResourceId = Res.string.dialog_box_title_delete_note,
                dialogTextResourceId = Res.string.dialog_box_text_delete_note,
                dialogTextArgument = title,
                dismissTextResourceId = Res.string.dialog_box_dismiss_button,
                confirmTextResourceId = Res.string.dialog_box_confirm_delete,
                isConfirmDestructive = true,
                onConfirmation = {
                    noteRepository.deleteNote(noteId)
                },
            )
        )
    }
}

/**
 * Renders the current note's title (with double-click inline rename) and a hover-revealed
 * vertical chevron button on its right that opens a dropdown listing all available sibling notes
 * (each revealing a hover trash button to delete that note) plus an action to add a new note
 * in the current folder/container.
 */
@Composable
fun RowScope.PaneNoteHeader(
    controller: PaneNoteHeaderController,
    onEditingTitleChange: (Boolean) -> Unit = {},
    leadingContent: @Composable RowScope.() -> Unit = {},
    // A tablet's band: larger text, and the way to the other notes always in sight, since no
    // pointer hovers there to reveal it
    isTouch: Boolean = false,
) {
    val titleSize = if (isTouch) 14.sp else 12.sp
    val noteTitle by controller.noteTitleStateFlow.collectAsState()
    val currentNoteId by controller.currentNoteIdStateFlow.collectAsState()
    val notes by controller.notesInCurrentPlaceStateFlow.collectAsState()
    val canCreateNote by controller.canCreateNoteStateFlow.collectAsState()
    val canNavigateNotes by controller.canNavigateNotesStateFlow.collectAsState()
    val headerHoverSource = remember { MutableInteractionSource() }
    val isHeaderHovered by headerHoverSource.collectIsHoveredAsState()

    var isEditingTitle by remember { mutableStateOf(false) }
    var isNotesMenuOpen by remember { mutableStateOf(false) }
    var lastDismissMark by remember { mutableStateOf<TimeMark?>(null) }
    var draft by remember { mutableStateOf(TextFieldValue("")) }

    fun setEditing(editing: Boolean) {
        isEditingTitle = editing
        onEditingTitleChange(editing)
    }

    LaunchedEffect(noteTitle, currentNoteId) {
        setEditing(false)
        isNotesMenuOpen = false
        lastDismissMark = null
    }
    LaunchedEffect(canNavigateNotes) {
        if (!canNavigateNotes) isNotesMenuOpen = false
    }
    DisposableEffect(Unit) {
        onDispose { onEditingTitleChange(false) }
    }

    Row(
        modifier = Modifier.weight(1f).fillMaxHeight().hoverable(headerHoverSource),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent()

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
                        fontSize = titleSize,
                        fontWeight = FontWeight.Medium,
                        color = Notee.colors.text,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    // The on-screen keyboard has no Enter key event: its Done renames too
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (draft.text.isNotBlank()) controller.renameCurrentNote(draft.text)
                        setEditing(false)
                    }),
                    modifier = Modifier
                        .weight(1f, fill = false)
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
                                if (draft.text.isNotBlank()) controller.renameCurrentNote(draft.text)
                                setEditing(false)
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.Enter, Key.NumPadEnter -> {
                                    controller.renameCurrentNote(draft.text)
                                    setEditing(false)
                                    true
                                }
                                Key.Escape -> {
                                    setEditing(false)
                                    true
                                }
                                else -> false
                            }
                        },
                )
            } else {
                val showSwitcher = canNavigateNotes && (isTouch || isHeaderHovered || isNotesMenuOpen)
                Box(modifier = Modifier.weight(1f, fill = false).padding(start = MediumPadding)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = TextStyle(
                                fontSize = titleSize,
                                fontWeight = FontWeight.Medium,
                                color = if (isTouch || isHeaderHovered || isNotesMenuOpen) Notee.colors.textMuted else Notee.colors.textMuted.copy(alpha = 0.72f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { testTag = "pretty_top_bar_note_title" }
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onDoubleClick = {
                                        if (controller.canRenameCurrentNote()) {
                                            isNotesMenuOpen = false
                                            draft = TextFieldValue(title, TextRange(0, title.length))
                                            setEditing(true)
                                        }
                                    },
                                    onClick = {},
                                )
                                .padding(end = if (canNavigateNotes) 2.dp else MediumPadding),
                        )

                        AnimatedVisibility(
                            visible = showSwitcher,
                            enter = fadeIn(tween(150)) + expandHorizontally(tween(150), expandFrom = Alignment.Start),
                            exit = fadeOut(tween(150)) + shrinkHorizontally(tween(150), shrinkTowards = Alignment.Start),
                        ) {
                            val chevronRotation = animateFloatAsState(
                                targetValue = if (isNotesMenuOpen) 180f else 0f,
                                animationSpec = tween(150),
                                label = "paneNoteHeaderChevronRotation",
                            )
                            val switchNoteLabel = stringResource(Res.string.pane_header_switch_note)

                            NoteeIconButtonBox(
                                onClick = {
                                    val recentlyDismissed = lastDismissMark?.let { it.elapsedNow() < 200.milliseconds } == true
                                    if (!isNotesMenuOpen && !recentlyDismissed) {
                                        isNotesMenuOpen = true
                                    }
                                },
                                modifier = Modifier
                                    .padding(end = SmallPadding)
                                    .semantics { testTag = "pretty_top_bar_note_switcher" },
                                size = if (isTouch) 32.dp else SmallIconSize,
                                backgroundPadding = if (isTouch) 6.dp else 2.dp,
                                label = switchNoteLabel,
                                tooltip = Res.string.pane_header_switch_note,
                                isSelected = isNotesMenuOpen,
                                canFocus = false,
                            ) {
                                Icon(
                                    imageVector = ActionbarIconPack.ChevronDown,
                                    contentDescription = null,
                                    tint = Notee.colors.icon.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .size(14.dp)
                                        .graphicsLayer { rotationZ = chevronRotation.value },
                                )
                            }
                        }
                    }

                    if (canNavigateNotes) {
                        val untitledLabel = stringResource(Res.string.file_name_untitled)
                        val deleteLabel = stringResource(Res.string.explorer_tool_delete)
                        val newNoteLabel = stringResource(Res.string.action_item_new_note)
                        val accentColor = Notee.colors.accent
                        val menuEntries = remember(notes, currentNoteId, canCreateNote, untitledLabel, deleteLabel, newNoteLabel, accentColor, controller) {
                            buildList {
                                notes.forEach { note ->
                                    val isCurrent = note.id == currentNoteId
                                    val displayTitle = note.title.ifBlank { untitledLabel }
                                    val hasCustomIcon = note.icon != null
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = displayTitle,
                                            icon = if (hasCustomIcon) noteIconVector(note.icon) else null,
                                            iconTint = if (hasCustomIcon && isCurrent) accentColor else null,
                                            dotColor = if (!hasCustomIcon && isCurrent) accentColor else null,
                                            trailingAction = if (controller.canDeleteNote(note.id)) {
                                                NoteeMenuEntry.Action.TrailingAction(
                                                    icon = ActionbarIconPack.Trash,
                                                    label = deleteLabel,
                                                    isDestructive = true,
                                                    visibleOnHoverOnly = true,
                                                    dismissOnClick = true,
                                                    testTag = "pretty_top_bar_note_switcher_delete_${note.id}",
                                                    onClick = {
                                                        lastDismissMark = null
                                                        controller.confirmDeleteNote(note.id, displayTitle)
                                                    },
                                                )
                                            } else null,
                                            onClick = {
                                                lastDismissMark = null
                                                controller.openNote(note.id)
                                            },
                                        )
                                    )
                                }
                                if (canCreateNote) {
                                    if (notes.isNotEmpty()) add(NoteeMenuEntry.Divider)
                                    add(
                                        NoteeMenuEntry.Action(
                                            label = newNoteLabel,
                                            icon = ActionbarIconPack.Plus,
                                            onClick = {
                                                lastDismissMark = null
                                                controller.createNewNoteInCurrentPlace(promptForTitle = isTouch)
                                            },
                                        )
                                    )
                                }
                            }
                        }

                        NoteeMenu(
                            expanded = isNotesMenuOpen,
                            onDismissRequest = {
                                lastDismissMark = TimeSource.Monotonic.markNow()
                                isNotesMenuOpen = false
                            },
                            entries = menuEntries,
                        )
                    }
                }
            }
        }
    }
}
