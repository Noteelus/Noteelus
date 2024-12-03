package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.SteelGrayColor

@Composable
fun DefaultMaterialScrollbarStyle(): ScrollbarStyle {
    return ScrollbarStyle(
        minimalHeight = 52.dp,
        thickness = 8.dp,
        hoverDurationMillis = 300,
        thumbStyle = ThumbStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = MaterialTheme.colorScheme.onTertiary,
            hoverColor = MaterialTheme.colorScheme.onTertiary,
        ),
        trackStyle = TrackStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
            hoverColor = SteelGrayColor.copy(alpha = 0.7f),
        ),
    )
}