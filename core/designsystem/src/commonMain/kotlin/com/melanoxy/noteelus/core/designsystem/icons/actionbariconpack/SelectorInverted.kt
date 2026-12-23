package com.melanoxy.noteelus.core.designsystem.icons.actionbariconpack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.designsystem.icons.ActionbarIconPack

public val ActionbarIconPack.SelectorInverted: ImageVector
    get() {
        if (_selectorInverted != null) {
            return _selectorInverted!!
        }
        _selectorInverted = Builder(name = "SelectorInverted", defaultWidth = 24.0.dp, defaultHeight
                = 24.0.dp, viewportWidth = 24.0f, viewportHeight = 24.0f).apply {
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.1f, strokeLineCap = Butt, strokeLineJoin = Miter,
                    strokeLineMiter = 4.0f, pathFillType = NonZero) {
                moveTo(15.999f, 4.998f)
                lineTo(12.001f, 9.0f)
                lineTo(7.999f, 5.002f)
            }
            path(fill = SolidColor(Color(0x00000000)), stroke = SolidColor(Color(0xFF000000)),
                    strokeLineWidth = 2.1f, strokeLineCap = Butt, strokeLineJoin = Miter,
                    strokeLineMiter = 4.0f, pathFillType = NonZero) {
                moveTo(8.0007f, 19.0014f)
                lineTo(11.9993f, 15.0f)
                lineTo(16.0007f, 18.9987f)
            }
        }
        .build()
        return _selectorInverted!!
    }

private var _selectorInverted: ImageVector? = null
