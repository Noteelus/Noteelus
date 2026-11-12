package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import noteelus.composeapp.generated.resources.action_item_new_note
import com.melanoxy.noteelus.ui.components.items.NoteeIconButtonBox
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.tab_bar_to_advanced
import noteelus.composeapp.generated.resources.tab_bar_to_minimal
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ChevronRight
import noteelus.composeapp.generated.resources.tab_bar_next_note
import noteelus.composeapp.generated.resources.tab_bar_previous_note
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FullWindow
import noteelus.composeapp.generated.resources.tab_bar_to_rendered
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.SmallPadding
import com.melanoxy.noteelus.utils.platformIsDesktop


@Composable
fun AdditionalTabOptionContent(
    modifier: Modifier = Modifier,
    onAdditionalTabAction: (AdditionalTabAction) -> Unit = {},
    isMinimal: Boolean = false,
    // New note, previous note, next note: for a phone, which has no tabs to click and no explorer
    // beside the note. On a desktop the owner finds them needless (12 November): the tabs, the
    // « + » after them and the explorer do it
    showsNoteButtons: Boolean = !platformIsDesktop(),
) {


    var iconIsClicked by remember { mutableStateOf(isMinimal) } // todo remember saveable ?
    // The setting, or the Réglages that open, change the layout without this button
    LaunchedEffect(isMinimal) { iconIsClicked = isMinimal }

    Row(
        // On a desktop the layout button is the last thing before the pane's edge: it keeps clear of it
        modifier = modifier.height(DefaultBarSize).padding(start = SmallPadding, end = if (platformIsDesktop()) TabBarEndGap else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showsNoteButtons) {
            NoteeIconButton(
                icon = NoteeIconPack.FilePlus2,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnNewNoteClicked) },
                tooltip = Res.string.action_item_new_note,
                size = DefaultBarSize,
                iconSize = if (platformIsDesktop()) 18.dp else 24.dp,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Spacer(Modifier.width(DefaultPadding))

            // The note of the tab before or after the open one, round the tabs: two chevrons in the
            // bars' icon buttons, side by side, in place of a stepper's pill
            val chevronSize = if (platformIsDesktop()) 16.dp else 24.dp
            NoteeIconButton(
                icon = ActionbarIconPack.ChevronLeft,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnPreviousNoteClicked) },
                tooltip = Res.string.tab_bar_previous_note,
                size = DefaultBarSize,
                iconSize = chevronSize,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            NoteeIconButton(
                icon = ActionbarIconPack.ChevronRight,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnNextNoteClicked) },
                tooltip = Res.string.tab_bar_next_note,
                size = DefaultBarSize,
                iconSize = chevronSize,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Spacer(Modifier.width(DefaultPadding))
        }

        if(platformIsDesktop()){

            // Minimal has no pane, and so not its light to show it alone: the way there is here
            if (isMinimal) {
                NoteeIconButton(
                    icon = NoteeIconPack.FullWindow,
                    onClick = { onAdditionalTabAction(AdditionalTabAction.OnToRenderedClicked) },
                    tooltip = Res.string.tab_bar_to_rendered,
                    size = DefaultBarSize,
                    iconSize = 18.dp,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            // The bars' icon button around the animation, which takes the click itself
            NoteeIconButtonBox(
                onClick = null,
                size = DefaultBarSize,
                tooltip = if (isMinimal) Res.string.tab_bar_to_advanced else Res.string.tab_bar_to_minimal,
            ) {
                AnimatedIcon(
                    animatedIconAnimation = AnimatedIconAnimation.MAXIMIZE_MINIMIZE,
                    iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    animationType = AnimationType.CLICK,
                    withReverseAnimation = true,
                    active = isMinimal,
                    modifier = Modifier.size(IconSize),
                    onClick = {
                        iconIsClicked = !iconIsClicked
                        onAdditionalTabAction(AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked)
                    }
                )
            }

        } else { // mobile

            Icon(
                imageVector =  if(iconIsClicked) NoteeIconPack.SearchOff else NoteeIconPack.Search ,
                contentDescription = null,
                modifier = Modifier
                    .padding(1.dp)
                    .clickable {
                        iconIsClicked = !iconIsClicked
                        onAdditionalTabAction(AdditionalTabAction.OnToggleSearchBarForEditorClicked)
                               },
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }


    }

}

// Between the tab bar's last button and the edge of its pane
private val TabBarEndGap = 8.dp
