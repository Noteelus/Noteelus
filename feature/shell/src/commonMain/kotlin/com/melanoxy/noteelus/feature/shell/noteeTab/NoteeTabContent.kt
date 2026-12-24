package com.melanoxy.noteelus.feature.shell.noteeTab

import com.melanoxy.noteelus.core.designsystem.theme.paneBand
import com.melanoxy.noteelus.core.designsystem.theme.TouchBandHeight
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import com.melanoxy.noteelus.core.common.platformIsDesktop
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.melanoxy.noteelus.core.common.PlatformOs
import com.melanoxy.noteelus.core.common.getPlatform
import com.melanoxy.noteelus.feature.shell.drive.DriveWarning
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.action_item_new_note
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBarSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.core.designsystem.icons.noteIconVector
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.SmallPadding

// Whether the tabs stand in a band as high as the rendered note's and drawn like it, as a tablet
// shows them, the editor beside the note. A phone keeps its slim strip
val LocalTabsInBand = compositionLocalOf { false }

// Clear of the round corner of the card the band is in
private val BandStartPadding = 12.dp
private val BandEndPadding = 6.dp

@Composable
fun NoteeTabContent(
    modifier: Modifier = Modifier,
    noteeTabUiState: NoteeTabUiState,
    // Windows has no title band of its own to hold Drive's warning; the Mac's holds it beside the pin
    withDriveWarning: Boolean = platformIsDesktop() && getPlatform().platformOs != PlatformOs.MAC,
    // What a tab's menu does to the note of that tab; no menu without it
    onTabMenuAction: ((noteId: Long, NoteTabMenuAction) -> Unit)? = null,
    showAdditionalOptions: Boolean = true,
    showNewNoteButton: Boolean = true,
) {

    val tabs by noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val isMinimal by noteeTabUiState.isMinimalStateFlow.collectAsStateWithLifecycle()

    val selectedTabIndex by remember {
        derivedStateOf {
            tabs.indexOfFirst { it.selected }
        }
    }

    val isDesktop = platformIsDesktop()
    val isBand = !isDesktop && LocalTabsInBand.current
    var editingNoteId by remember { mutableStateOf<Long?>(null) }
    val editingDraftState = remember { mutableStateOf(TextFieldValue("")) }
    var lastTabClick by remember { mutableStateOf<Pair<Long, TimeMark>?>(null) }
    val doubleClickWindowMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis.coerceIn(300L, 500L)

    LaunchedEffect(tabs) {
        if (editingNoteId != null && tabs.none { it.noteId == editingNoteId }) {
            editingNoteId = null
        }
    }

    fun commitInlineRename(noteId: Long, originalTitle: String, newTitle: String, allowEmptySnackbar: Boolean) {
        editingNoteId = null
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            if (allowEmptySnackbar) noteeTabUiState.onRenameTab?.invoke(noteId, trimmed, true)
        } else if (trimmed != originalTitle) {
            noteeTabUiState.onRenameTab?.invoke(noteId, trimmed, allowEmptySnackbar)
        }
    }

    fun commitActiveInlineEdit() {
        val editingId = editingNoteId ?: return
        val tab = tabs.firstOrNull { it.noteId == editingId }
        if (tab != null) {
            commitInlineRename(tab.noteId, tab.title, editingDraftState.value.text, false)
        } else {
            editingNoteId = null
        }
    }

    fun cancelInlineRename() {
        editingNoteId = null
    }

    Column(modifier = modifier) {
    Row(
        modifier = when {
            isDesktop -> Modifier.background(Notee.colors.windowBg)
            isBand -> Modifier
                .height(TouchBandHeight)
                .background(Notee.colors.paneBand)
                .padding(start = BandStartPadding, end = BandEndPadding)
            else -> Modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = SmallPadding)
        },
        verticalAlignment = Alignment.Bottom
    ) {

        NoteeTabRow(
            selectedIndex = selectedTabIndex,
            accentColor = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f),
            // On the Mac a « + » shows when the mouse comes past the last tab: a click adds a note
            trailing = if (isDesktop && showNewNoteButton) {
                { NewNoteAfterTabs { noteeTabUiState.onAdditionalTabAction(AdditionalTabAction.OnNewNoteClicked) } }
            } else null,
        ) {

            tabs.forEachIndexed { index, noteTabStateItem ->
                // Its menu acts on its note, the open one or not
                val onMenuAction = onTabMenuAction?.let { act -> { action: NoteTabMenuAction -> act(noteTabStateItem.noteId, action) } }
                val isSelected = selectedTabIndex == index
                val canRename = noteeTabUiState.onRenameTab != null && !noteTabStateItem.isReadOnly
                val isEditing = editingNoteId == noteTabStateItem.noteId
                key(noteTabStateItem.noteId) {
                    TabWithMenu(
                        tab = noteTabStateItem,
                        onAction = onMenuAction,
                        onMenuOpening = ::commitActiveInlineEdit,
                    ) {
                        NoteeTabItem(
                            selected = isSelected,
                            onClick = {
                                if (editingNoteId != null && editingNoteId != noteTabStateItem.noteId) {
                                    commitActiveInlineEdit()
                                }
                                val nowClick = lastTabClick
                                if (canRename && nowClick != null &&
                                    nowClick.first == noteTabStateItem.noteId &&
                                    nowClick.second.elapsedNow().inWholeMilliseconds <= doubleClickWindowMillis
                                ) {
                                    lastTabClick = null
                                    editingDraftState.value = TextFieldValue(
                                        noteTabStateItem.title,
                                        TextRange(0, noteTabStateItem.title.length),
                                    )
                                    editingNoteId = noteTabStateItem.noteId
                                    return@NoteeTabItem
                                }
                                lastTabClick = if (canRename) {
                                    noteTabStateItem.noteId to TimeSource.Monotonic.markNow()
                                } else null
                                if (!isSelected) {
                                    noteeTabUiState.onTabClick(index)
                                }
                            },
                            selectedTabColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            enableClickWhenSelected = canRename,
                            clickEnabled = !isEditing,
                        ) {
                            Row(
                                modifier = Modifier
                                    .wrapContentSize()
                                    .padding(
                                        top = if (isBand) 7.dp else if (isDesktop) 4.dp else 0.dp,
                                        bottom = if (isBand) 7.dp else if (isDesktop) 4.dp else SmallPadding,
                                    )
                                    // Room around the title: the Mac and the tablet have width to spare, the phone keeps it tight
                                    .padding(horizontal = if (isBand) 12.dp else if (isDesktop) MediumPadding else DefaultPadding),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (noteTabStateItem.icon != null) {
                                    Icon(
                                        imageVector = noteIconVector(noteTabStateItem.icon),
                                        contentDescription = null,
                                        tint = LocalContentColor.current,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                if (isEditing) {
                                    TabInlineNameField(
                                        noteId = noteTabStateItem.noteId,
                                        originalTitle = noteTabStateItem.title,
                                        draftState = editingDraftState,
                                        onCommit = ::commitInlineRename,
                                        onCancel = ::cancelInlineRename,
                                    )
                                } else {
                                    Text(
                                        text = noteTabStateItem.title,
                                        modifier = Modifier.wrapContentSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Before the buttons at the top right
        if (withDriveWarning) {
            DriveWarning(
                modifier = if (isDesktop) {
                    Modifier.align(Alignment.CenterVertically).padding(horizontal = SmallPadding)
                } else {
                    Modifier.padding(start = SmallPadding, end = SmallPadding, bottom = SmallPadding)
                },
                buttonSize = DefaultBarSize,
            )
        }

        if (showAdditionalOptions) {
            AdditionalTabOptionContent(
                modifier = if (isDesktop || isBand) {
                    Modifier.align(Alignment.CenterVertically)
                } else {
                    Modifier.padding(bottom = SmallPadding)
                },
                onAdditionalTabAction = noteeTabUiState.onAdditionalTabAction,
                isMinimal = isMinimal,
                isBand = isBand,
            )
        }

    }
    // The line the note's band ends with
    if (isBand) HorizontalDivider(thickness = 1.dp, color = Notee.colors.cardBorder.copy(alpha = 0.85f))
    }

}

// The « + » after the last tab: shown once the pointer comes past it, as the owner wants, in a
// square of the tab's height lit around the pointer, so that the hand does not hide it
@Composable
private fun NewNoteAfterTabs(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    NoteeIconButtonBox(
        onClick = onClick,
        modifier = Modifier.padding(start = 8.dp),
        size = NewNoteButtonSize,
        // Named once it shows, as before: at rest there is nothing to read
        label = if (isHovered) stringResource(Res.string.action_item_new_note) else null,
        tooltip = Res.string.action_item_new_note,
        // For the mouse only: an invisible stop would catch Tab
        canFocus = false,
        interactionSource = interactionSource,
    ) {
        if (isHovered) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = Notee.colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// As high as a tab
internal val NewNoteButtonSize = 24.dp

@Composable
private fun TabInlineNameField(
    noteId: Long,
    originalTitle: String,
    draftState: MutableState<TextFieldValue>,
    onCommit: (noteId: Long, originalTitle: String, newTitle: String, allowEmptySnackbar: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val textStyle = LocalTextStyle.current.copy(color = LocalContentColor.current)
    val focusRequester = remember(noteId) { FocusRequester() }
    var hadFocus by remember(noteId) { mutableStateOf(false) }
    var finished by remember(noteId) { mutableStateOf(false) }

    LaunchedEffect(noteId) {
        runCatching { focusRequester.requestFocus() }
        withFrameNanos {}
        if (!hadFocus) runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .background(Notee.colors.cardBg, RoundedCornerShape(4.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp)
            .widthIn(min = 64.dp, max = 240.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Invisible sizer keeps the inline field sized to the draft with zero vertical shift
        Text(
            text = (draftState.value.text.ifEmpty { " " }) + " ",
            style = textStyle,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .alpha(0f)
                .clearAndSetSemantics {},
        )
        BasicTextField(
            value = draftState.value,
            onValueChange = { draftState.value = it },
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focusRequester)
                .semantics { testTag = "tab_note_rename_field" }
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        hadFocus = true
                    } else if (hadFocus && !finished) {
                        finished = true
                        onCommit(noteId, originalTitle, draftState.value.text, false)
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            if (!finished) {
                                finished = true
                                onCommit(noteId, originalTitle, draftState.value.text, true)
                            }
                            true
                        }
                        Key.Escape -> {
                            if (!finished) {
                                finished = true
                                onCancel()
                            }
                            true
                        }
                        else -> false
                    }
                },
        )
    }
}
