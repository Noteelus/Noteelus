package com.melanoxy.noteelus.ui.components.items.noteeTab

import com.melanoxy.noteelus.utils.platformIsDesktop
import androidx.compose.foundation.background
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.drive.DriveWarning
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_new_note
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonBox
import com.melanoxy.noteelus.ui.icons.noteIconTint
import com.melanoxy.noteelus.ui.icons.noteIconVector
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun NoteeTabContent(
    modifier: Modifier = Modifier,
    noteeTabUiState: NoteeTabUiState,
    // Windows has no title band of its own to hold Drive's warning; the Mac's holds it beside the pin
    withDriveWarning: Boolean = platformIsDesktop() && getPlatform().platformOs != PlatformOs.MAC,
    // What a tab's menu does to the note of that tab; no menu without it
    onTabMenuAction: ((noteId: Long, NoteTabMenuAction) -> Unit)? = null,
) {

    val tabs by noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val isMinimal by noteeTabUiState.isMinimalStateFlow.collectAsStateWithLifecycle()

    val selectedTabIndex by remember {
        derivedStateOf {
            tabs.indexOfFirst { it.selected }
        }
    }

    val isDesktop = platformIsDesktop()

    Row(
        modifier = modifier.background(if (isDesktop) Notee.colors.windowBg else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = if (isDesktop) 0.dp else SmallPadding),
        verticalAlignment = Alignment.Bottom
    ) {

        NoteeTabRow(
            selectedIndex = selectedTabIndex,
            accentColor = MaterialTheme.colorScheme.secondary,
            modifier = modifier.weight(1f),
            // On the Mac a « + » shows when the mouse comes past the last tab: a click adds a note
            trailing = if (isDesktop) {
                { NewNoteAfterTabs { noteeTabUiState.onAdditionalTabAction(AdditionalTabAction.OnNewNoteClicked) } }
            } else null,
        ) {

            tabs.forEachIndexed { index, noteTabStateItem ->
                // Its menu acts on its note, the open one or not
                val onMenuAction = onTabMenuAction?.let { act -> { action: NoteTabMenuAction -> act(noteTabStateItem.noteId, action) } }
                key(noteTabStateItem.noteId) {
                    TabWithMenu(noteTabStateItem, onMenuAction) {
                        NoteeTabItem(
                            selected = selectedTabIndex == index,
                            onClick = { noteeTabUiState.onTabClick(index) },
                            selectedTabColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .wrapContentSize()
                                    .padding(
                                        top = if (isDesktop) 4.dp else 0.dp,
                                        bottom = if (isDesktop) 4.dp else SmallPadding,
                                    )
                                    // Room around the title: the Mac has width to spare, the phone keeps it tight
                                    .padding(horizontal = if (isDesktop) MediumPadding else DefaultPadding),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (noteTabStateItem.icon != null || noteTabStateItem.iconColor != null) {
                                    Icon(
                                        imageVector = noteIconVector(noteTabStateItem.icon),
                                        contentDescription = null,
                                        tint = noteIconTint(noteTabStateItem.iconColor, LocalContentColor.current),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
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

        // Before the buttons at the top right
        if (withDriveWarning) {
            DriveWarning(modifier = Modifier.padding(start = SmallPadding, end = SmallPadding, bottom = SmallPadding), buttonSize = DefaultBarSize)
        }

        AdditionalTabOptionContent(
            modifier = Modifier.padding(bottom = SmallPadding),
            onAdditionalTabAction = noteeTabUiState.onAdditionalTabAction,
            isMinimal = isMinimal,
        )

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
