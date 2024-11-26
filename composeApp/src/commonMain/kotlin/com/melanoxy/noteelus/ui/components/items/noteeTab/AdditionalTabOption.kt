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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.PlatformCategory
import com.melanoxy.noteelus.getPlatform
import com.melanoxy.noteelus.ui.components.items.LeftRightCaretSelector
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ArrowsDiagonal
import com.melanoxy.noteelus.ui.icons.noteeiconpack.Search
import com.melanoxy.noteelus.ui.theme.DefaultPadding


@Composable
fun AdditionalTabOption(
    modifier: Modifier = Modifier,
    onAdditionalTabAction: (AdditionalTabAction) -> Unit = {}
) {

    Row(
        modifier = modifier.height(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        LeftRightCaretSelector(
            onLeftClick = { onAdditionalTabAction(AdditionalTabAction.OnPreviousNoteClicked)},
            onRightClick = { onAdditionalTabAction(AdditionalTabAction.OnNextNoteClicked) }
        )

        Spacer(Modifier.width(DefaultPadding))

        Icon(
            imageVector = if(getPlatform().platformCategory == PlatformCategory.DESKTOP)  NoteeIconPack.ArrowsDiagonal else NoteeIconPack.Search,
            contentDescription = null,
            modifier = Modifier
                .padding(1.dp)
                .clickable { /*TODO handle click*/},
            tint = MaterialTheme.colorScheme.onTertiaryContainer
        )


    }

}