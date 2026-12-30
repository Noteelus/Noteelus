package com.melanoxy.noteelus.feature.shell.actionBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.theme.Notee

@Composable
fun NotesMapEntryIcon(
    actionStateItems: List<ActionStateItem>,
    modifier: Modifier = Modifier,
    unselectedTint: Color? = null,
    buttonSize: Dp = MobileDrawerHeaderButtonSize,
) {
    val item = actionStateItems.firstOrNull { it.imageVector == NotesMapEntrySign } ?: return
    val bgModifier = if (item.isSelected) {
        modifier.background(Notee.colors.accent.copy(alpha = 0.14f), CircleShape)
    } else {
        modifier
    }
    Box(modifier = bgModifier) {
        NoteeIconButton(
            icon = item.imageVector,
            onClick = { item.onClick?.invoke() },
            tooltip = item.labelResourceId,
            size = buttonSize,
            cornerRadius = buttonSize / 2,
            iconSize = MobileDrawerHeaderIconSize - 1.dp,
            tint = if (item.isSelected) Notee.colors.accent else (unselectedTint ?: Notee.colors.icon.copy(alpha = 0.78f)),
            isSelected = item.isSelected,
        )
    }
}

private fun PathBuilder.circleOutline(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, false, true, cx - r, cy)
    arcTo(r, r, 0f, false, true, cx + r, cy)
    close()
}

// Airy 4-node asymmetric constellation matching Tabler's 24dp outline weight used by Agenda & Files.
// All connecting spokes stop cleanly at the node rims.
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
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            circleOutline(11.5f, 12.0f, 2.6f)
            circleOutline(5.5f, 6.5f, 2.0f)
            circleOutline(18.5f, 6.5f, 2.0f)
            circleOutline(13.0f, 19.0f, 1.8f)

            moveTo(9.58f, 10.24f)
            lineTo(6.97f, 7.85f)

            moveTo(13.54f, 10.39f)
            lineTo(16.93f, 7.74f)

            moveTo(12.04f, 14.54f)
            lineTo(12.62f, 17.24f)
        }
    }.build()
}
