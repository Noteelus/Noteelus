package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.Notee

@Composable
fun DefaultMaterialScrollbarStyle(): ScrollbarStyle {
    return ScrollbarStyle(
        minimalHeight = 44.dp,
        thickness = 6.dp,
        hitThickness = 12.dp,
        hoverDurationMillis = 200,
        thumbStyle = ThumbStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Notee.colors.text.copy(alpha = 0.22f),
            hoverColor = Notee.colors.text.copy(alpha = 0.50f),
        ),
        trackStyle = TrackStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Color.Transparent,
            hoverColor = Color.Transparent,
        ),
    )
}

@Composable
fun DefaultSpaceExploreScrollbarStyle(): ScrollbarStyle {
    return ScrollbarStyle(
        minimalHeight = 52.dp,
        thickness = 4.dp,
        hoverDurationMillis = 300,
        thumbStyle = ThumbStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Notee.colors.scrollThumb,
            hoverColor = Notee.colors.scrollThumb,
        ),
        trackStyle = TrackStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Color.Transparent,
            hoverColor = Color.Transparent,
        ),
    )
}


@Composable
fun DefaultToolbarScrollbarStyle(): ScrollbarStyle {
    return ScrollbarStyle(
        minimalHeight = 52.dp,
        thickness = 4.dp,
        hoverDurationMillis = 300,
        thumbStyle = ThumbStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = MaterialTheme.colorScheme.primary.copy(
                alpha = 0.7f
            ),
            hoverColor = MaterialTheme.colorScheme.primary.copy(
                alpha = 0.7f
            ),
        ),
        trackStyle = TrackStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Notee.colors.inverseBar,
            hoverColor = Notee.colors.inverseBar,
        ),
    )

}