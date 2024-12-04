package com.melanoxy.noteelus.ui.components.items

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp

@Composable
fun NoteeIconWithShadow(
    modifier: Modifier,
    imageVector: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .aspectRatio(1f)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable {
                onClick()
            }
    ) {

        Icon(
            imageVector = imageVector,
            contentDescription = "iconShadow",
            modifier = Modifier
                .fillMaxSize()
                .offset(x = 2.dp, y = 0.dp),
            tint = MaterialTheme.colorScheme.background.copy(alpha = 0.1f)
        )

        Icon(
            imageVector = imageVector,
            contentDescription = "icon",
            modifier = Modifier.fillMaxSize(),
            tint = tint
        )

    }

}