package com.melanoxy.noteelus.ui.components.items.noteeTab

import com.melanoxy.noteelus.utils.platformIsDesktop
import androidx.compose.foundation.background
import com.melanoxy.noteelus.PlatformOs
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.drive.DriveWarning
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerHoverIcon
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.action_item_new_note
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.SmallPadding

@Composable
fun NoteeTabContent(
    modifier: Modifier = Modifier,
    noteeTabUiState: NoteeTabUiState,
    // Windows has no title band of its own to hold Drive's warning; the Mac's holds it beside the pin
    withDriveWarning: Boolean = platformIsDesktop() && getPlatform().platformOs != PlatformOs.MAC,
) {

    val tabs by noteeTabUiState.tabListStateFlow.collectAsStateWithLifecycle()
    val isMinimal by noteeTabUiState.isMinimalStateFlow.collectAsStateWithLifecycle()

    val selectedTabIndex by remember {
        derivedStateOf {
            tabs.indexOfFirst { it.selected }
        }
    }

    Row(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = SmallPadding),
        verticalAlignment = Alignment.Bottom
    ) {

        NoteeTabRow(
            selectedIndex = selectedTabIndex,
            accentColor = MaterialTheme.colorScheme.secondary,
            modifier = modifier.weight(1f),
            // On the Mac a « + » shows when the mouse comes past the last tab: a click adds a note
            trailing = if (platformIsDesktop()) {
                { NewNoteAfterTabs { noteeTabUiState.onAdditionalTabAction(AdditionalTabAction.OnNewNoteClicked) } }
            } else null,
        ) {

            tabs.forEachIndexed { index, noteTabStateItem ->

                NoteeTabItem(
                    selected = selectedTabIndex == index,
                    onClick = { noteeTabUiState.onTabClick(index) },
                    selectedTabColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {

                    Row(
                        modifier = Modifier
                            .wrapContentSize()
                            .padding(bottom = SmallPadding)
                            // Room around the title: the Mac has width to spare, the phone keeps it tight
                            .padding(horizontal = if (platformIsDesktop()) MediumPadding else DefaultPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = noteTabStateItem.title,
                            modifier = Modifier.wrapContentSize()
                        )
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

@Composable
private fun NewNoteAfterTabs(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 24.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            // For the mouse only: an invisible stop would catch Tab
            .focusProperties { canFocus = false }
            .clickable(interactionSource = interactionSource, indication = null) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (isHovered) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(Res.string.action_item_new_note),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
