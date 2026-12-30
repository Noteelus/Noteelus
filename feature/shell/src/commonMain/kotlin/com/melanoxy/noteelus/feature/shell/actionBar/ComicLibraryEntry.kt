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
fun ComicLibraryEntryIcon(
    actionStateItems: List<ActionStateItem>,
    modifier: Modifier = Modifier,
    unselectedTint: Color? = null,
    buttonSize: Dp = MobileDrawerHeaderButtonSize,
) {
    val item = actionStateItems.firstOrNull { it.imageVector == ComicLibraryEntrySign } ?: return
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

// Bookshelf sign matching Tabler's 24dp outline weight used by Agenda, Files & Notes Map.
// Two upright volumes and one leaning volume resting on a shelf baseline.
val ComicLibraryEntrySign: ImageVector by lazy {
    ImageVector.Builder(
        name = "ComicLibraryEntry",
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
            // Shelf baseline
            moveTo(3f, 20f)
            lineTo(21f, 20f)

            // Tall upright Book 1 (x = 4.5..8.5, y = 4..20)
            moveTo(4.5f, 20f)
            lineTo(4.5f, 4.9f)
            arcTo(0.9f, 0.9f, 0f, false, true, 5.4f, 4f)
            lineTo(7.6f, 4f)
            arcTo(0.9f, 0.9f, 0f, false, true, 8.5f, 4.9f)
            lineTo(8.5f, 20f)
            moveTo(4.5f, 8f)
            lineTo(8.5f, 8f)

            // Medium upright Book 2 (x = 8.5..12.5, y = 6..20)
            moveTo(8.5f, 6f)
            lineTo(11.6f, 6f)
            arcTo(0.9f, 0.9f, 0f, false, true, 12.5f, 6.9f)
            lineTo(12.5f, 20f)
            moveTo(8.5f, 15.5f)
            lineTo(12.5f, 15.5f)

            // Leaning Book 3 tilted ~15 deg
            moveTo(13.4f, 6.2f)
            lineTo(16.97f, 5.24f)
            lineTo(20.57f, 18.69f)
            lineTo(17.0f, 19.65f)
            close()
            moveTo(14.4f, 10.0f)
            lineTo(17.9f, 9.05f)
        }
    }.build()
}
