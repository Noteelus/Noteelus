package com.melanoxy.noteelus.ui.components.items.noteeTab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.LeftRightCaretSelector
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonal
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonalMinimize2
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.icons.noteeiconpack.SearchOff
import com.melanoxy.noteelus.ui.theme.DefaultBarSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.utils.platformIsDesktop


@Composable
fun AdditionalTabOption(
    modifier: Modifier = Modifier,
    onAdditionalTabAction: (AdditionalTabAction) -> Unit = {}
) {
    //todo handle click

    var iconIsClicked by remember { mutableStateOf(false) }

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
            Icon(
                imageVector =  if(iconIsClicked) NoteeIconPack.ArrowsDiagonalMinimize2 else NoteeIconPack.ArrowsDiagonal,
                contentDescription = null,
                modifier = Modifier
                    .padding(1.dp)
                    .clickable {
                        iconIsClicked = !iconIsClicked
                        onAdditionalTabAction(AdditionalTabAction.OnToggleMaximiseMinimiseEditorClicked)
                               },
                tint = MaterialTheme.colorScheme.onTertiaryContainer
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