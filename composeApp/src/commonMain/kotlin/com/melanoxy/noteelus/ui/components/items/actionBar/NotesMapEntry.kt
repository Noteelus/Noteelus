package com.melanoxy.noteelus.ui.components.items.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.theme.Notee

@Composable
fun NotesMapEntryIcon(
    actionStateItems: List<ActionStateItem>,
    modifier: Modifier = Modifier,
) {
    val item = actionStateItems.firstOrNull { it.imageVector == NotesMapEntrySign } ?: return
    val bgModifier = if (item.isSelected) {
        modifier.background(Notee.colors.accent.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
    } else {
        modifier
    }
    Box(modifier = bgModifier) {
        NoteeIconButton(
            icon = item.imageVector,
            onClick = { item.onClick?.invoke() },
            tooltip = item.labelResourceId,
            size = MobileDrawerHeaderButtonSize,
            iconSize = MobileDrawerHeaderIconSize - 1.dp,
            tint = if (item.isSelected) Notee.colors.accent else Notee.colors.icon.copy(alpha = 0.78f),
        )
    }
}

private fun PathBuilder.circleOutline(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, false, true, cx - r, cy)
    arcTo(r, r, 0f, false, true, cx + r, cy)
    close()
}

// Constellation / connected notes graph, matching Tabler's 24dp 2f outline weight used across
// AgendaEntrySign and FilesEntrySign. Connecting spokes stop at the circle rims.
val NotesMapEntrySign: ImageVector by lazy {
    ImageVector.Builder(
        name = "NotesMapEntry",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Central hub and four constellation nodes
            circleOutline(11.5f, 11.5f, 2.5f)
            circleOutline(5.5f, 6.0f, 2.0f)
            circleOutline(18.5f, 6.5f, 2.0f)
            circleOutline(10.0f, 19.0f, 2.0f)
            circleOutline(19.0f, 16.5f, 1.6f)

            // Connecting spokes terminating cleanly at node perimeters
            moveTo(9.66f, 9.81f)
            lineTo(6.97f, 7.35f)

            moveTo(13.53f, 10.05f)
            lineTo(16.87f, 7.66f)

            moveTo(11.01f, 13.95f)
            lineTo(10.39f, 17.04f)

            moveTo(13.58f, 12.89f)
            lineTo(17.67f, 15.61f)
        }
    }.build()
}
