package com.melanoxy.noteelus.ui.components.scroller

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.theme.CloudyGrayColor
import com.melanoxy.noteelus.ui.theme.CoralOrangeColor
import com.melanoxy.noteelus.ui.theme.DustyGrayColor
import com.melanoxy.noteelus.ui.theme.IslandWhiteColor
import com.melanoxy.noteelus.ui.theme.RavenBlackColor
import com.melanoxy.noteelus.ui.theme.SteamyGrayColor
import com.melanoxy.noteelus.ui.theme.TitaniumGrayColor

@Composable
fun DefaultMaterialScrollbarStyle(): ScrollbarStyle {
    return ScrollbarStyle(
        minimalHeight = 52.dp,
        thickness = 8.dp,
        hoverDurationMillis = 300,
        thumbStyle = ThumbStyle(
            shape = RoundedCornerShape(4.dp),
            unhoverColor = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.2f),
            hoverColor = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.5f),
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
            unhoverColor = RavenBlackColor,
            hoverColor = RavenBlackColor,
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
            unhoverColor = RavenBlackColor,
            hoverColor = RavenBlackColor,
        ),
    )

}