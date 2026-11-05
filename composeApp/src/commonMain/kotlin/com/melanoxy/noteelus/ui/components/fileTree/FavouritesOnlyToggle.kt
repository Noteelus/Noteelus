package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.NoteeTooltip
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Bookmark
import com.melanoxy.noteelus.ui.icons.actionbariconpack.BookmarkFilled
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.SnowWhiteColor
import com.melanoxy.noteelus.ui.theme.SteelBlueColor
import com.melanoxy.noteelus.ui.theme.StormGrayColor
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.explorer_favourites_only
import org.jetbrains.compose.resources.stringResource

// Beside Nom | Date and drawn like one of its sides: the ribbon, filled and blue while the explorer
// shows only the favourite notes
@Composable
fun FavouritesOnlyToggle(
    isOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    val label = stringResource(Res.string.explorer_favourites_only)
    NoteeTooltip(labelResourceId = Res.string.explorer_favourites_only) {
        Box(
            modifier = modifier
                .fillMaxHeight()
                .clip(shape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = shape)
                .background(if (isOn) SnowWhiteColor else SnowWhiteColor.copy(alpha = 0.4f))
                .pointerHoverIcon(PointerIcon.Hand)
                .semantics { selected = isOn }
                .clickable { onToggle() }
                .padding(horizontal = DefaultPadding),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isOn) ActionbarIconPack.BookmarkFilled else ActionbarIconPack.Bookmark,
                contentDescription = label,
                tint = if (isOn) SteelBlueColor else StormGrayColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
