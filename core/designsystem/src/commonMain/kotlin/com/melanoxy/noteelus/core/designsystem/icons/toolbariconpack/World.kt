package com.melanoxy.noteelus.core.designsystem.icons.toolbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Round
import androidx.compose.ui.graphics.StrokeJoin.Companion.Round as JoinRound
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ToolbarIconPack

public val ToolbarIconPack.World: ImageVector
    get() {
        if (_world != null) {
            return _world!!
        }
        _world = Builder(
            name = "World",
            defaultWidth = 24.0.dp,
            defaultHeight = 24.0.dp,
            viewportWidth = 24.0f,
            viewportHeight = 24.0f,
        ).apply {
            // Outer globe circle (Tabler-style 2px rounded outline)
            path(
                fill = null,
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = 2.0f,
                strokeLineCap = Round,
                strokeLineJoin = JoinRound,
                pathFillType = NonZero,
            ) {
                moveTo(3.0f, 12.0f)
                arcToRelative(9.0f, 9.0f, 0.0f, true, false, 18.0f, 0.0f)
                arcToRelative(9.0f, 9.0f, 0.0f, true, false, -18.0f, 0.0f)
            }
            // Latitude lines
            path(
                fill = null,
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = 2.0f,
                strokeLineCap = Round,
                strokeLineJoin = JoinRound,
            ) {
                moveTo(3.6f, 9.0f)
                horizontalLineToRelative(16.8f)
                moveTo(3.6f, 15.0f)
                horizontalLineToRelative(16.8f)
            }
            // Meridian arcs
            path(
                fill = null,
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = 2.0f,
                strokeLineCap = Round,
                strokeLineJoin = JoinRound,
            ) {
                moveTo(11.5f, 3.0f)
                arcToRelative(17.0f, 17.0f, 0.0f, false, false, 0.0f, 18.0f)
                moveTo(12.5f, 3.0f)
                arcToRelative(17.0f, 17.0f, 0.0f, false, true, 0.0f, 18.0f)
            }
        }.build()
        return _world!!
    }

private var _world: ImageVector? = null
