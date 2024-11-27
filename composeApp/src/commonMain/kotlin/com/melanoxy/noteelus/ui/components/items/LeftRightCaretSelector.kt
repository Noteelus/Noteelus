package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.utils.clickable
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretLeft
import com.melanoxy.noteelus.ui.icons.noteeiconpack.CaretRight

@Composable
fun LeftRightCaretSelector(
    modifier: Modifier = Modifier,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit
) {

    Row(
        modifier = modifier,
    ){

        val startShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)

        Box(
            Modifier
                .clip(startShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = startShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onLeftClick() }
        ) {

            Icon(
                imageVector = NoteeIconPack.CaretLeft,
                contentDescription = null
            )

        }

        val endShape = RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)

        Box(
            Modifier
                .clip(endShape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.surfaceTint, shape = endShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    showRipple = true,
                    role = Role.Button
                ) {  onRightClick() }

        ) {
            Icon(
                imageVector = NoteeIconPack.CaretRight,
                contentDescription = null
            )
        }

    }


}