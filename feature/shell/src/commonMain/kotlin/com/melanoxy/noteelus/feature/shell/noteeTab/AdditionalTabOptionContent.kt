package com.melanoxy.noteelus.feature.shell.noteeTab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.resources.action_item_new_note
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButtonBox
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.tab_bar_to_advanced
import com.melanoxy.noteelus.core.resources.tab_bar_to_minimal
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronLeft
import com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack.ChevronRight
import com.melanoxy.noteelus.core.resources.searchbar_search_hint
import com.melanoxy.noteelus.core.resources.tab_bar_next_note
import com.melanoxy.noteelus.core.resources.tab_bar_previous_note
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.core.designsystem.animatedIcon.AnimationType
import com.melanoxy.noteelus.core.designsystem.icons.NoteeIconPack
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.Search
import com.melanoxy.noteelus.core.designsystem.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.core.designsystem.theme.DefaultBarSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.IconSize
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.common.platformIsDesktop


@Composable
fun AdditionalTabOptionContent(
    modifier: Modifier = Modifier,
    onAdditionalTabAction: (AdditionalTabAction) -> Unit = {},
    isMinimal: Boolean = false,
    // New note, previous note, next note: for a phone, which has no tabs to click and no explorer
    // beside the note. On a desktop the owner finds them needless (12 November): the tabs, the
    // « + » after them and the explorer do it
    showsNoteButtons: Boolean = !platformIsDesktop(),
    // In a tablet's band: every button the same square, as wide as a finger, its sign the same size
    isBand: Boolean = false,
) {
    val buttonSize = if (isBand) BandButtonSize else DefaultBarSize
    val buttonTint = if (isBand) Notee.colors.textMuted else MaterialTheme.colorScheme.onTertiaryContainer
    val groupGap = if (isBand) 2.dp else DefaultPadding


    var iconIsClicked by remember { mutableStateOf(isMinimal) } // todo remember saveable ?
    var previousIsMinimal by remember { mutableStateOf(isMinimal) }
    // The setting, or the Réglages that open, change the layout without this button
    if (isMinimal != previousIsMinimal) {
        previousIsMinimal = isMinimal
        iconIsClicked = isMinimal
    }
    LaunchedEffect(isMinimal) { iconIsClicked = isMinimal }

    Row(
        // On a desktop the layout button is the last thing before the pane's edge: it keeps clear of it
        modifier = modifier.height(buttonSize).padding(start = DefaultPadding, end = if (platformIsDesktop()) TabBarEndGap else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showsNoteButtons) {
            NoteeIconButton(
                icon = NoteeIconPack.FilePlus2,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnNewNoteClicked) },
                tooltip = Res.string.action_item_new_note,
                size = buttonSize,
                iconSize = if (isBand) BandIconSize else if (platformIsDesktop()) 18.dp else 24.dp,
                tint = buttonTint,
            )

            Spacer(Modifier.width(groupGap))

            // The note of the tab before or after the open one, round the tabs: two chevrons in the
            // bars' icon buttons, side by side, in place of a stepper's pill
            val chevronSize = if (isBand) BandIconSize else if (platformIsDesktop()) 16.dp else 24.dp
            NoteeIconButton(
                icon = ActionbarIconPack.ChevronLeft,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnPreviousNoteClicked) },
                tooltip = Res.string.tab_bar_previous_note,
                size = buttonSize,
                iconSize = chevronSize,
                tint = buttonTint,
            )
            NoteeIconButton(
                icon = ActionbarIconPack.ChevronRight,
                onClick = { onAdditionalTabAction(AdditionalTabAction.OnNextNoteClicked) },
                tooltip = Res.string.tab_bar_next_note,
                size = buttonSize,
                iconSize = chevronSize,
                tint = buttonTint,
            )

            Spacer(Modifier.width(groupGap))
        }

        if(platformIsDesktop()){

            val interactionSource = remember { MutableInteractionSource() }
            // The bars' icon button around the animation, which takes the click itself
            NoteeIconButtonBox(
                onClick = null,
                size = DefaultBarSize,
                tooltip = if (isMinimal) Res.string.tab_bar_to_advanced else Res.string.tab_bar_to_minimal,
                interactionSource = interactionSource,
            ) {
                AnimatedIcon(
                    animatedIconAnimation = AnimatedIconAnimation.MAXIMIZE_MINIMIZE,
                    iconColor = Notee.colors.textMuted,
                    activeIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    animationType = AnimationType.CLICK,
                    withReverseAnimation = true,
                    active = iconIsClicked,
                    interactionSource = interactionSource,
                    modifier = Modifier.size(IconSize),
                    onClick = {
                        iconIsClicked = !iconIsClicked
                        onAdditionalTabAction(AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked)
                    }
                )
            }

        } else if (isBand) {

            NoteeIconButton(
                icon = if (iconIsClicked) NoteeIconPack.SearchOff else NoteeIconPack.Search,
                onClick = {
                    iconIsClicked = !iconIsClicked
                    onAdditionalTabAction(AdditionalTabAction.OnToggleSearchBarForEditorClicked)
                },
                tooltip = Res.string.searchbar_search_hint,
                size = buttonSize,
                iconSize = BandIconSize,
                tint = buttonTint,
            )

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

// A button of a tablet's band, and its sign
private val BandButtonSize = 36.dp
private val BandIconSize = 20.dp

// Between the tab bar's last button and the edge of its pane
private val TabBarEndGap = 8.dp
