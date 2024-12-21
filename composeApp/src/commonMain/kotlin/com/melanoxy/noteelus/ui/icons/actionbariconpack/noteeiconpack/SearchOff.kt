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

public val NoteeIconPack.SearchOff: ImageVector
    get() {
        if (_searchOff != null) {
            return _searchOff!!
        }
        _searchOff = Builder(name = "SearchOff", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 960.0f, viewportHeight = 960.0f).apply {
            path(fill = SolidColor(Color(0xFF000000)), stroke = null, strokeLineWidth = 0.0f,
                    strokeLineCap = Butt, strokeLineJoin = Miter, strokeLineMiter = 4.0f,
                    pathFillType = NonZero) {
                moveTo(280.0f, 880.0f)
                quadToRelative(-83.0f, 0.0f, -141.5f, -58.5f)
                reflectiveQuadTo(80.0f, 680.0f)
                quadToRelative(0.0f, -83.0f, 58.5f, -141.5f)
                reflectiveQuadTo(280.0f, 480.0f)
                quadToRelative(83.0f, 0.0f, 141.5f, 58.5f)
                reflectiveQuadTo(480.0f, 680.0f)
                quadToRelative(0.0f, 83.0f, -58.5f, 141.5f)
                reflectiveQuadTo(280.0f, 880.0f)
                close()
                moveTo(824.0f, 840.0f)
                lineTo(568.0f, 584.0f)
                quadToRelative(-12.0f, -13.0f, -25.5f, -26.5f)
                reflectiveQuadTo(516.0f, 532.0f)
                quadToRelative(38.0f, -24.0f, 61.0f, -64.0f)
                reflectiveQuadToRelative(23.0f, -88.0f)
                quadToRelative(0.0f, -75.0f, -52.5f, -127.5f)
                reflectiveQuadTo(420.0f, 200.0f)
                quadToRelative(-75.0f, 0.0f, -127.5f, 52.5f)
                reflectiveQuadTo(240.0f, 380.0f)
                quadToRelative(0.0f, 6.0f, 0.5f, 11.5f)
                reflectiveQuadTo(242.0f, 403.0f)
                quadToRelative(-18.0f, 2.0f, -39.5f, 8.0f)
                reflectiveQuadTo(164.0f, 425.0f)
                quadToRelative(-2.0f, -11.0f, -3.0f, -22.0f)
                reflectiveQuadToRelative(-1.0f, -23.0f)
                quadToRelative(0.0f, -109.0f, 75.5f, -184.5f)
                reflectiveQuadTo(420.0f, 120.0f)
                quadToRelative(109.0f, 0.0f, 184.5f, 75.5f)
                reflectiveQuadTo(680.0f, 380.0f)
                quadToRelative(0.0f, 43.0f, -13.5f, 81.5f)
                reflectiveQuadTo(629.0f, 532.0f)
                lineToRelative(251.0f, 252.0f)
                lineToRelative(-56.0f, 56.0f)
                close()
                moveTo(209.0f, 779.0f)
                lineTo(280.0f, 708.0f)
                lineTo(350.0f, 779.0f)
                lineTo(379.0f, 751.0f)
                lineTo(308.0f, 680.0f)
                lineTo(379.0f, 609.0f)
                lineTo(351.0f, 581.0f)
                lineTo(280.0f, 652.0f)
                lineTo(209.0f, 581.0f)
                lineTo(181.0f, 609.0f)
                lineTo(252.0f, 680.0f)
                lineTo(181.0f, 751.0f)
                lineTo(209.0f, 779.0f)
                close()
            }
        }
        .build()
        return _searchOff!!
    }

private var _searchOff: ImageVector? = null
