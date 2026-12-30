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

val MobileDrawerHeaderButtonSize = 36.dp
val MobileDrawerHeaderIconSize = 20.dp

// « Fichiers », the way into the files of the notes as a library (docs/design/files-gallery.md,
// « The library »). It is a place of the app, as the explorer and Réglages are, not an action on
// the open note: the bars keep it apart from their actions. Where it stands is the owner's choice
// of 15 November, from pictures of two places (« B, au pied »): on a computer its own card last,
// at the foot of the left bar (DesktopActionBar); on a phone an icon in the drawer's header, beside
// the gear

// The icon of the phone drawer's header, beside the gear, in its colour and size. It says its name
// to a screen reader, and under a finger that holds it (the bars' own tooltip)
@Composable
fun FilesEntryIcon(
    actionStateItems: List<ActionStateItem>,
    modifier: Modifier = Modifier,
    unselectedTint: Color? = null,
    buttonSize: Dp = MobileDrawerHeaderButtonSize,
) {
    val item = actionStateItems.firstOrNull { it.imageVector == FilesEntrySign } ?: return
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
            // Its sign fills its square more than the padlock and the gear fill theirs: a little smaller, it weighs the same
            iconSize = MobileDrawerHeaderIconSize - 1.dp,
            tint = if (item.isSelected) Notee.colors.accent else (unselectedTint ?: Notee.colors.icon.copy(alpha = 0.78f)),
            isSelected = item.isSelected,
        )
    }
}

// The sign of « Fichiers »: a picture in its frame over the sheet behind it, a gallery of files.
// Drawn in lines as the bars' icons are (Tabler's), and unlike any of them: the stacked sheets of
// the icon pack read as « copy »
val FilesEntrySign: ImageVector by lazy {
    ImageVector.Builder(name = "FilesEntry", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Transparent), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            // The frame in front
            moveTo(9f, 3f)
            lineTo(19f, 3f)
            arcTo(2f, 2f, 0f, false, true, 21f, 5f)
            lineTo(21f, 15f)
            arcTo(2f, 2f, 0f, false, true, 19f, 17f)
            lineTo(9f, 17f)
            arcTo(2f, 2f, 0f, false, true, 7f, 15f)
            lineTo(7f, 5f)
            arcTo(2f, 2f, 0f, false, true, 9f, 3f)
            close()
            // The sheet behind
            moveTo(3f, 8f)
            lineTo(3f, 19f)
            arcTo(2f, 2f, 0f, false, false, 5f, 21f)
            lineTo(16f, 21f)
            // Its hills, and its sun
            moveTo(7f, 13.5f)
            lineTo(10.5f, 10.5f)
            lineTo(14f, 13.5f)
            lineTo(16.5f, 11.5f)
            lineTo(21f, 15f)
            moveTo(16f, 7f)
            lineTo(16.01f, 7f)
        }
    }.build()
}
