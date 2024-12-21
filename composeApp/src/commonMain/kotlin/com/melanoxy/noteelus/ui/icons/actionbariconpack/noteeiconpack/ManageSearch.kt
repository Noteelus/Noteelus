package com.melanoxy.noteelus.ui.icons.actionbariconpack.noteeiconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.icons.actionbariconpack.NoteeIconPack

public val NoteeIconPack.ManageSearch: ImageVector
    get() {
        if (_manageSearch != null) {
            return _manageSearch!!
        }
        _manageSearch = Builder(name = "ManageSearch", defaultWidth = 24.0.dp, defaultHeight =
                24.0.dp, viewportWidth = 960.0f, viewportHeight = 960.0f).apply {
            path(fill = SolidColor(Color(0xFF000000)), stroke = null, strokeLineWidth = 0.0f,
                    strokeLineCap = Butt, strokeLineJoin = Miter, strokeLineMiter = 4.0f,
                    pathFillType = NonZero) {
                moveTo(80.0f, 760.0f)
                verticalLineToRelative(-80.0f)
                horizontalLineToRelative(400.0f)
                verticalLineToRelative(80.0f)
                lineTo(80.0f, 760.0f)
                close()
                moveTo(80.0f, 560.0f)
                verticalLineToRelative(-80.0f)
                horizontalLineToRelative(200.0f)
                verticalLineToRelative(80.0f)
                lineTo(80.0f, 560.0f)
                close()
                moveTo(80.0f, 360.0f)
                verticalLineToRelative(-80.0f)
                horizontalLineToRelative(200.0f)
                verticalLineToRelative(80.0f)
                lineTo(80.0f, 360.0f)
                close()
                moveTo(824.0f, 760.0f)
                lineTo(670.0f, 606.0f)
                quadToRelative(-24.0f, 17.0f, -52.5f, 25.5f)
                reflectiveQuadTo(560.0f, 640.0f)
                quadToRelative(-83.0f, 0.0f, -141.5f, -58.5f)
                reflectiveQuadTo(360.0f, 440.0f)
                quadToRelative(0.0f, -83.0f, 58.5f, -141.5f)
                reflectiveQuadTo(560.0f, 240.0f)
                quadToRelative(83.0f, 0.0f, 141.5f, 58.5f)
                reflectiveQuadTo(760.0f, 440.0f)
                quadToRelative(0.0f, 29.0f, -8.5f, 57.5f)
                reflectiveQuadTo(726.0f, 550.0f)
                lineToRelative(154.0f, 154.0f)
                lineToRelative(-56.0f, 56.0f)
                close()
                moveTo(560.0f, 560.0f)
                quadToRelative(50.0f, 0.0f, 85.0f, -35.0f)
                reflectiveQuadToRelative(35.0f, -85.0f)
                quadToRelative(0.0f, -50.0f, -35.0f, -85.0f)
                reflectiveQuadToRelative(-85.0f, -35.0f)
                quadToRelative(-50.0f, 0.0f, -85.0f, 35.0f)
                reflectiveQuadToRelative(-35.0f, 85.0f)
                quadToRelative(0.0f, 50.0f, 35.0f, 85.0f)
                reflectiveQuadToRelative(85.0f, 35.0f)
                close()
            }
        }
        .build()
        return _manageSearch!!
    }

private var _manageSearch: ImageVector? = null
