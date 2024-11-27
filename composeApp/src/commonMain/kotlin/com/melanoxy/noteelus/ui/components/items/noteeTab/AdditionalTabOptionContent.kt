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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.LeftRightCaretSelector
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIcon
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimatedIconAnimation
import com.melanoxy.noteelus.ui.components.items.animatedIcon.AnimationType
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonal
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonalMinimize2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.theme.BigIconSize
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.IconSize
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.utils.platformIsDesktop


@Composable
fun AdditionalTabOptionContent(
    modifier: Modifier = Modifier,
    onAdditionalTabAction: (AdditionalTabAction) -> Unit = {}
) {


    var iconIsClicked by remember { mutableStateOf(false) } //todo remember saveable ?

    Row(
        modifier = modifier.height(DefaultBarSize),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        LeftRightCaretSelector(
            onLeftClick = { onAdditionalTabAction(AdditionalTabAction.OnPreviousNoteClicked)},
            onRightClick = { onAdditionalTabAction(AdditionalTabAction.OnNextNoteClicked) }
        )

        Spacer(Modifier.width(DefaultPadding))

        if(platformIsDesktop()){

            AnimatedIcon(
                animatedIconAnimation = AnimatedIconAnimation.MAXIMIZE_MINIMIZE,
                iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                animationType = AnimationType.CLICK,
                withReverseAnimation = true,
                modifier = Modifier.size(IconSize),//.padding(end = MediumPadding),
                onClick = {
                    iconIsClicked = !iconIsClicked
                    onAdditionalTabAction(AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked)
                }
            )

            /*Icon(
                imageVector =  if(iconIsClicked) NoteeIconPack.ArrowsDiagonalMinimize2 else NoteeIconPack.ArrowsDiagonal,
                contentDescription = null,
                modifier = Modifier
                    .padding(1.dp)
                    .clickable {
                        iconIsClicked = !iconIsClicked
                        onAdditionalTabAction(AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked)
                               },
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )*/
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