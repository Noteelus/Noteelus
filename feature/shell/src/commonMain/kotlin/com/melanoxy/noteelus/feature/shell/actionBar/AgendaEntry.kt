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
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.components.NoteeIconButton
import com.melanoxy.noteelus.core.designsystem.theme.Notee

@Composable
fun AgendaEntryIcon(
    actionStateItems: List<ActionStateItem>,
    modifier: Modifier = Modifier,
    unselectedTint: Color? = null,
    buttonSize: Dp = MobileDrawerHeaderButtonSize,
) {
    val item = actionStateItems.firstOrNull { it.imageVector == AgendaEntrySign } ?: return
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

val AgendaEntrySign: ImageVector by lazy {
    ImageVector.Builder(
        name = "AgendaEntry",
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
            moveTo(6f, 5f)
            lineTo(18f, 5f)
            arcTo(2f, 2f, 0f, false, true, 20f, 7f)
            lineTo(20f, 19f)
            arcTo(2f, 2f, 0f, false, true, 18f, 21f)
            lineTo(6f, 21f)
            arcTo(2f, 2f, 0f, false, true, 4f, 19f)
            lineTo(4f, 7f)
            arcTo(2f, 2f, 0f, false, true, 6f, 5f)
            close()
            moveTo(16f, 3f)
            lineTo(16f, 7f)
            moveTo(8f, 3f)
            lineTo(8f, 7f)
            moveTo(4f, 11f)
            lineTo(20f, 11f)
            moveTo(8f, 15f)
            lineTo(10f, 15f)
            moveTo(13f, 15f)
            lineTo(16f, 15f)
        }
    }.build()
}
