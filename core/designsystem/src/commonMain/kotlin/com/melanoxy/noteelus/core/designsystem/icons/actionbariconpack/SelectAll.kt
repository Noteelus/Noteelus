package com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Round
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack

// Tout sélectionner: a square inside a dotted frame, drawn as the pack's other icons are
public val ActionbarIconPack.SelectAll: ImageVector
    get() {
        if (_selectAll != null) {
            return _selectAll!!
        }
        _selectAll = Builder(name = "SelectAll", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin =
                    StrokeJoin.Companion.Round, strokeLineMiter = 4.0f, pathFillType = NonZero) {
                moveTo(9.0f, 8.0f)
                horizontalLineToRelative(6.0f)
                arcToRelative(1.0f, 1.0f, 0.0f, false, true, 1.0f, 1.0f)
                verticalLineToRelative(6.0f)
                arcToRelative(1.0f, 1.0f, 0.0f, false, true, -1.0f, 1.0f)
                horizontalLineToRelative(-6.0f)
                arcToRelative(1.0f, 1.0f, 0.0f, false, true, -1.0f, -1.0f)
                verticalLineToRelative(-6.0f)
                arcToRelative(1.0f, 1.0f, 0.0f, false, true, 1.0f, -1.0f)
                close()
            }
            // The dots of the frame, every 4 units around the 16-unit square
            val dots = listOf(4f to 4f, 8f to 4f, 12f to 4f, 16f to 4f, 20f to 4f, 20f to 8f, 20f to 12f,
                20f to 16f, 20f to 20f, 16f to 20f, 12f to 20f, 8f to 20f, 4f to 20f, 4f to 16f, 4f to 12f, 4f to 8f)
            dots.forEach { (x, y) ->
                path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                        strokeLineWidth = 2.0f, strokeLineCap = Round, strokeLineJoin =
                        StrokeJoin.Companion.Round, strokeLineMiter = 4.0f, pathFillType = NonZero) {
                    moveTo(x, y)
                    verticalLineToRelative(0.01f)
                }
            }
        }
        .build()
        return _selectAll!!
    }

private var _selectAll: ImageVector? = null
