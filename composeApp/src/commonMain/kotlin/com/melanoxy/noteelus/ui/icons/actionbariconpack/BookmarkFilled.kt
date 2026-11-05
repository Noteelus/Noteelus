package com.melanoxy.noteelus.ui.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack

public val ActionbarIconPack.BookmarkFilled: ImageVector
    get() {
        if (_bookmarkFilled != null) {
            return _bookmarkFilled!!
        }
        _bookmarkFilled = Builder(name = "BookmarkFilled", defaultWidth = 24.0.dp, defaultHeight = 24.0.dp,
                viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0xFF000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.4f, strokeLineCap = Butt, strokeLineJoin = Miter,
                    strokeLineMiter = 4.0f, pathFillType = NonZero) {
                moveTo(18.8202f, 6.5781f)
                lineTo(18.8202f, 21.8086f)
                lineTo(11.9062f, 17.457f)
                lineTo(4.9922f, 21.8086f)
                lineTo(4.9922f, 6.5781f)
                curveTo(4.9922f, 4.1913f, 7.0733f, 2.2266f, 9.6015f, 2.2266f)
                lineTo(14.2109f, 2.2266f)
                curveTo(16.7391f, 2.2266f, 18.8202f, 4.1913f, 18.8202f, 6.5781f)
                close()
            }
        }
        .build()
        return _bookmarkFilled!!
    }

private var _bookmarkFilled: ImageVector? = null
